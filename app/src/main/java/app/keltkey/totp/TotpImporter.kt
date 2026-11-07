package app.keltkey.totp

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import app.keltkey.data.AppSettings
import app.keltkey.data.TotpEntity
import app.keltkey.data.TotpChannel
import app.keltkey.data.TotpRepository
import app.keltkey.keystore.CapabilityRules
import app.keltkey.keystore.HardwareCapabilities
import app.keltkey.keystore.KeyKind
import app.keltkey.keystore.Outcome
import app.keltkey.keystore.SecurityLevel
import app.keltkey.keystore.StrongBoxState
import app.keltkey.keystore.of
import app.keltkey.keystore.outcomeOf
import app.keltkey.totp.TotpKeyException.Reason
import app.keltkey.webauthn.Base64Url
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac

/**
 * A scanned, typed or linked entry between its import and its save (strongbox-self-test §6.2, T9): one
 * key under one alias `kt_<id>`, its level, whether it is a StrongBox key, the cleaned metadata, and the
 * secret until a key passed its self-test (M6). [alias], [level] and [strongBox] change only when the
 * importer moves the key into the TEE after a failed StrongBox self-test. The importer reads and
 * destroys the secret under this object's lock.
 */
class PendingEntry(
    val id: String,
    alias: String,
    level: SecurityLevel,
    strongBox: Boolean,
    /** Null once the self-test passed or the entry was discarded (R3.1, R3.2). */
    private var secret: TotpSecret?,
    val issuer: String,
    val userName: String,
    val algorithm: TotpAlgorithm,
    val digits: Int,
    val periodSeconds: Int,
    val channel: TotpChannel,
    val domain: String?,
    /** The checked `image` address of the scanned code (totp-codes M48), kept in memory only until the icon dialog. */
    val imageUrl: String? = null,
    /** A link code (strongbox-self-test T12): no check screen; saved as soon as its self-test passed. */
    val direct: Boolean = false,
) {
    var alias: String = alias
        private set
    var level: SecurityLevel = level
        private set
    var strongBox: Boolean = strongBox
        private set

    /** The secret is still held, so the next code is the self-test. */
    val secretHeld: Boolean
        @Synchronized get() = secret != null

    /** Zeroes and drops the secret; idempotent. */
    @Synchronized
    fun destroySecret() {
        secret?.destroy()
        secret = null
    }

    /** The held secret, for the importer; read under this object's lock. */
    internal fun heldSecret(): TotpSecret? = secret

    /** The key moved into the TEE under the same alias (§6.3 step 4). */
    internal fun movedToTee(level: SecurityLevel) {
        this.level = level
        strongBox = false
    }
}

/** What a single code's self-test decided (strongbox-self-test §6.3, T10). */
sealed interface SelfTest {
    /** The hardware HMAC equals the software HMAC: [code] is the first code to show. */
    class Passed(val code: String) : SelfTest

    /** StrongBox failed; the TEE key exists now under the same alias, so the prompt runs again. */
    data object RetryOnTee : SelfTest

    /** The TEE key failed or could not be created; the key is deleted and the secret destroyed. */
    data object Refused : SelfTest
}

/** Outcome of one part of an export (§7.3): saved entries, and skipped HOTP and invalid ones. */
class ImportReport(val saved: Int, val hotp: Int, val invalid: Int)

/**
 * The only place that creates TOTP keys (totp-codes §5.3, M7, M26, T9; strongbox-self-test §6, M4, M6,
 * M12): the Welcome gate, where a key goes by its StrongBox state, the import, the self-test of a single
 * code, the zeroing of the secret and the saving.
 */
class TotpImporter(
    private val keyStore: TotpKeyStore,
    private val repository: TotpRepository,
    private val settings: AppSettings,
    private val capabilities: HardwareCapabilities,
    private val cleanup: TotpKeyCleanup,
    private val hasStrongBox: Boolean,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val random = SecureRandom()

    /**
     * Scanned, typed or linked (strongbox-self-test §6.2, M4, M6): imports into StrongBox while the
     * algorithm's state allows it (R2.1), else into the TEE, under the alias `kt_<id>`. A StrongBox
     * failure is recorded for the state and the TEE import follows under the same alias (R2.3, R3.3).
     * On success the secret is **not** zeroed: it moves into the [PendingEntry] for the self-test. Any
     * failure, and a cancellation, deletes the alias, zeroes the secret and rethrows. [domain] is a
     * checked host of a typed entry, saved with it; [direct] marks a link code (strongbox-self-test T12).
     */
    suspend fun importForCheck(source: TotpSource, domain: String? = null, direct: Boolean = false): PendingEntry {
        val secret = source.secret
        try {
            return withContext(Dispatchers.IO) {
                requireWelcome()
                cleanup.done.await()
                val id = newId()
                val alias = TotpKeyStore.alias(id)
                val kind = KeyKind.of(source.algorithm)
                try {
                    var level: SecurityLevel? = null
                    if (CapabilityRules.triesStrongBox(hasStrongBox, capabilities.state(kind))) {
                        try {
                            level = keyStore.import(alias, secret, strongBox = true)
                        } catch (e: TotpKeyException) {
                            if (e.reason != Reason.STRONGBOX_FAILED) throw e
                            Log.w(TAG, "TOTP: StrongBox import failed for ${source.algorithm.name}; using the TEE")
                            capabilities.record(kind, outcomeOf(e.cause ?: e), "import")
                        }
                    }
                    val strongBox = level != null
                    PendingEntry(
                        id = id,
                        alias = alias,
                        level = level ?: keyStore.import(alias, secret, strongBox = false),
                        strongBox = strongBox,
                        secret = secret,
                        issuer = source.issuer,
                        userName = source.userName,
                        algorithm = source.algorithm,
                        digits = source.digits,
                        periodSeconds = source.periodSeconds,
                        channel = source.channel,
                        domain = domain,
                        imageUrl = source.imageUrl,
                        direct = direct,
                    )
                } catch (e: Throwable) {
                    keyStore.delete(alias)
                    throw e
                }
            }
        } catch (e: Throwable) {
            secret.destroy()
            throw e
        }
    }

    /**
     * The self-test of [pending]'s key after its prompt (strongbox-self-test §6.3, M4, T10, T16): the
     * hardware HMAC from [hardwareMac] and the software HMAC from the held secret over the counter of
     * [step], compared with `MessageDigest.isEqual`; both outputs are zeroed. A pass zeroes the secret.
     * A failed StrongBox key is recorded, deleted and replaced by a TEE key of the held secret under the
     * same alias ([SelfTest.RetryOnTee]); a failed TEE key, or a failed TEE import, is deleted and the
     * secret zeroed ([SelfTest.Refused]). Runs under [pending]'s lock, so a concurrent [discard] waits.
     */
    suspend fun selfTest(pending: PendingEntry, hardwareMac: Mac, step: Long): SelfTest = withContext(Dispatchers.IO) {
        synchronized(pending) {
            // Discarded meanwhile: nothing is created any more.
            val secret = pending.heldSecret() ?: return@withContext SelfTest.Refused
            val kind = KeyKind.of(pending.algorithm)
            val message = counterBytes(step)
            var hw: ByteArray? = null
            var sw: ByteArray? = null
            try {
                var failure: Exception? = null
                hw = try {
                    hardwareMac.doFinal(message)
                } catch (e: Exception) {
                    failure = e
                    null
                }
                sw = TotpKeyStore.softwareHmac(secret, message)
                val fault = pending.strongBox && capabilities.selfTestFault
                val hwOut = hw
                if (hwOut != null && !fault && MessageDigest.isEqual(hwOut, sw)) {
                    if (pending.strongBox) capabilities.record(kind, Outcome.PASSED, "self-test")
                    val code = truncate(hwOut, pending.digits)
                    pending.destroySecret()
                    Log.i(TAG, "TOTP: self-test of ${pending.id.take(8)} passed (${pending.level.name})")
                    return@withContext SelfTest.Passed(code)
                }
                val why = failure?.javaClass?.simpleName ?: if (fault) "fault switch" else "mismatch"
                if (!pending.strongBox) {
                    Log.e(TAG, "TOTP: self-test of ${pending.id.take(8)} failed on ${pending.level.name} ($why); refused")
                    keyStore.delete(pending.alias)
                    pending.destroySecret()
                    return@withContext SelfTest.Refused
                }
                Log.w(TAG, "TOTP: self-test of ${pending.id.take(8)} failed on STRONGBOX ($why); importing into the TEE")
                capabilities.record(kind, failure?.let(::outcomeOf) ?: Outcome.FAILED_FINAL, "self-test")
                keyStore.delete(pending.alias)
                try {
                    pending.movedToTee(keyStore.import(pending.alias, secret, strongBox = false))
                    SelfTest.RetryOnTee
                } catch (e: TotpKeyException) {
                    // TotpKeyStore logged the cause and deleted the alias.
                    pending.destroySecret()
                    SelfTest.Refused
                }
            } finally {
                hw?.fill(0)
                sw?.fill(0)
            }
        }
    }

    /**
     * One part of an export (strongbox-self-test M12, §6.4; totp-codes T9): every TOTP account goes into
     * StrongBox while its algorithm's state is *supported*, else into the TEE, with no self-test, and is
     * saved at once with [channel] and `imported = true`. The caller has waited until no algorithm of
     * the part is *unknown* (§7.4). One account's failure does not stop the others; it is counted as
     * invalid. The `finally` zeroes every secret of the part, also when the gate refuses or [channel] is
     * [TotpChannel.TYPED] (a programming error, totp-codes T35).
     */
    suspend fun importExported(part: MigrationPart, channel: TotpChannel): ImportReport {
        try {
            require(channel != TotpChannel.TYPED) { "an export is never typed" }
            return withContext(Dispatchers.IO) {
                requireWelcome()
                cleanup.done.await()
                var saved = 0
                var hotp = 0
                var invalid = 0
                for (entry in part.entries) {
                    val secret = entry.secret
                    when {
                        entry.kind == MigrationEntry.Kind.HOTP -> hotp++
                        entry.kind != MigrationEntry.Kind.TOTP || secret == null -> invalid++
                        importOne(entry, secret, channel) -> saved++
                        else -> invalid++
                    }
                }
                Log.i(TAG, "TOTP: export part ${part.batchIndex + 1}/${part.batchSize}: $saved saved, $hotp HOTP, $invalid invalid")
                ImportReport(saved, hotp, invalid)
            }
        } finally {
            part.entries.forEach { it.secret?.destroy() }
        }
    }

    /**
     * One export account (§6.4): StrongBox when the phone has it and the state is *supported*; a
     * StrongBox failure is recorded (a *supported* state stays, R6.5) and the same secret goes into the
     * TEE; inside one `secret.use { }`.
     */
    private suspend fun importOne(entry: MigrationEntry, secret: TotpSecret, channel: TotpChannel): Boolean {
        val id = newId()
        val alias = TotpKeyStore.alias(id)
        val kind = KeyKind.of(entry.algorithm)
        return try {
            val level = secret.use {
                if (hasStrongBox && capabilities.state(kind) == StrongBoxState.SUPPORTED) {
                    try {
                        keyStore.import(alias, it, strongBox = true)
                    } catch (e: TotpKeyException) {
                        if (e.reason != Reason.STRONGBOX_FAILED) throw e
                        capabilities.record(kind, outcomeOf(e.cause ?: e), "import")
                        keyStore.import(alias, it, strongBox = false)
                    }
                } else {
                    keyStore.import(alias, it, strongBox = false)
                }
            }
            repository.insertImported(
                entity(id, alias, level, entry.issuer, entry.userName, entry.algorithm, entry.digits,
                    entry.periodSeconds, channel, imported = true, domain = null, lastUsedAt = null),
            )
            Log.i(TAG, "TOTP: saved ${id.take(8)} (${channel.name}, IMPORTED, ${level.name})")
            true
        } catch (e: CancellationException) {
            keyStore.delete(alias)
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "TOTP: export entry failed (${e.javaClass.simpleName})")
            keyStore.delete(alias)
            false
        }
    }

    /**
     * *Confirm*, or a link code's passed self-test (strongbox-self-test M13, M14): re-checks the gate
     * and inserts the row with the entry's alias and level. [lastShownAt] is when the last code was
     * shown (totp-codes R7.6). A database failure throws and leaves the key for the caller to retry or
     * discard.
     */
    suspend fun save(pending: PendingEntry, lastShownAt: Long?): Unit = withContext(Dispatchers.IO) {
        requireWelcome()
        repository.insertChecked(
            entity(pending.id, pending.alias, pending.level, pending.issuer, pending.userName, pending.algorithm,
                pending.digits, pending.periodSeconds, pending.channel, imported = false, pending.domain, lastShownAt),
            discardAlias = null,
        )
        val direct = if (pending.direct) ", direct" else ""
        Log.i(TAG, "TOTP: saved ${pending.id.take(8)} (${pending.channel.name}$direct, ${pending.level.name})")
    }

    /** *Cancel*, back, background, a cancelled link prompt or a stale result: zeroes the secret and deletes the key. Never throws. */
    suspend fun discard(pending: PendingEntry) {
        withContext(Dispatchers.IO + NonCancellable) {
            synchronized(pending) {
                pending.destroySecret()
                keyStore.delete(pending.alias)
            }
            Log.i(TAG, "TOTP: discarded ${pending.id.take(8)}")
        }
    }

    private fun requireWelcome() {
        if (!settings.welcomeAccepted) {
            Log.e(TAG, "TOTP: import refused; the Welcome page is not accepted")
            throw TotpKeyException(Reason.WELCOME_NOT_ACCEPTED, "welcome not accepted")
        }
    }

    /** A fresh id whose alias and row do not exist yet (a collision is retried, as for passkeys). */
    private suspend fun newId(): String {
        while (true) {
            val id = Base64Url.encode(ByteArray(ID_LENGTH).also(random::nextBytes))
            val taken = keyStore.containsAlias(TotpKeyStore.alias(id)) || repository.findById(id) != null
            if (!taken) return id
        }
    }

    private fun entity(
        id: String,
        alias: String,
        level: SecurityLevel,
        issuer: String,
        userName: String,
        algorithm: TotpAlgorithm,
        digits: Int,
        periodSeconds: Int,
        channel: TotpChannel,
        imported: Boolean,
        domain: String?,
        lastUsedAt: Long?,
    ) = TotpEntity(
        id = id,
        keystoreAlias = alias,
        issuer = issuer,
        userName = userName,
        displayName = EntryText.defaultCodeName(issuer, userName),
        algorithm = algorithm,
        digits = digits,
        periodSeconds = periodSeconds,
        channel = channel,
        imported = imported,
        securityLevel = level,
        domain = domain,
        icon = null,
        createdAt = clock(),
        lastUsedAt = lastUsedAt,
    )

    private companion object {
        const val TAG = "KeltKey"
        const val ID_LENGTH = 16
    }
}
