package net.keltsch.keltkey.totp

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import net.keltsch.keltkey.data.AppSettings
import net.keltsch.keltkey.data.TotpEntity
import net.keltsch.keltkey.data.TotpChannel
import net.keltsch.keltkey.data.TotpRepository
import net.keltsch.keltkey.keystore.SecurityLevel
import net.keltsch.keltkey.totp.TotpKeyException.Reason
import net.keltsch.keltkey.webauthn.Base64Url
import java.security.SecureRandom

/** Which temporary key a checked entry keeps (totp-codes M8). */
enum class KeptKey { STRONGBOX, TEE }

/**
 * A scanned or typed entry between its imports and the user's verdict on the check screen. No
 * secret: only the temporary aliases and the cleaned metadata. [strongBoxAlias] is null when
 * StrongBox was not tried or its import failed.
 */
class PendingEntry(
    val id: String,
    val strongBoxAlias: String?,
    val teeAlias: String,
    val teeLevel: SecurityLevel,
    val issuer: String,
    val userName: String,
    val algorithm: TotpAlgorithm,
    val digits: Int,
    val periodSeconds: Int,
    val channel: TotpChannel,
    val domain: String?,
    /** The checked `image` address of the scanned code (M48), kept in memory only until the icon dialog. */
    val imageUrl: String? = null,
    /** StrongBox was tried and its import failed, so KeltKey turned the switch off (setup-settings-info-tabs M18 a). */
    val strongBoxFailed: Boolean = false,
) {
    val strongBoxSucceeded: Boolean get() = strongBoxAlias != null
}

/** Outcome of one part of an export (§7.3): saved entries, and skipped HOTP and invalid ones. */
class ImportReport(val saved: Int, val hotp: Int, val invalid: Int)

/**
 * The only place that creates TOTP keys (totp-codes §5.3, M5, M6, M7, M9, M26, T6, T9): the
 * Welcome gate, the StrongBox decision, both imports, the zeroing of the secret and the saving.
 */
class TotpImporter(
    private val keyStore: TotpKeyStore,
    private val repository: TotpRepository,
    private val settings: AppSettings,
    private val totpSettings: TotpSettings,
    private val cleanup: TotpKeyCleanup,
    private val hasStrongBox: Boolean,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val random = SecureRandom()

    /**
     * Scanned or typed (M5): imports into StrongBox (unless not tried, T6) and into the TEE under
     * temporary aliases. The whole body runs inside `source.secret.use { }`, so every exit zeroes
     * the secret, and it is zeroed before this returns, before the check screen (R3.2). A StrongBox
     * failure goes on with the TEE only; a TEE failure or a software key deletes both aliases and
     * rethrows. [domain] is a checked host of a typed entry, saved with it.
     */
    suspend fun importForCheck(source: TotpSource, domain: String? = null): PendingEntry = source.secret.use { secret ->
        withContext(Dispatchers.IO) {
            requireWelcome()
            cleanup.done.await()
            val id = newId()
            val sbAlias = TotpKeyStore.strongBoxAlias(id)
            val teeAlias = TotpKeyStore.teeAlias(id)
            var strongBox = false
            var strongBoxFailed = false
            try {
                if (StrongBoxRules.tryStrongBox(hasStrongBox, totpSettings.usesStrongBox(source.algorithm))) {
                    try {
                        keyStore.import(sbAlias, secret, strongBox = true)
                        strongBox = true
                    } catch (e: TotpKeyException) {
                        if (e.reason != Reason.STRONGBOX_FAILED) throw e
                        Log.w(TAG, "TOTP: StrongBox import failed for ${source.algorithm.name}")
                        totpSettings.strongBoxImportFailed(source.algorithm)
                        strongBoxFailed = true
                    }
                }
                val level = keyStore.import(teeAlias, secret, strongBox = false)
                PendingEntry(
                    id = id,
                    strongBoxAlias = if (strongBox) sbAlias else null,
                    teeAlias = teeAlias,
                    teeLevel = level,
                    issuer = source.issuer,
                    userName = source.userName,
                    algorithm = source.algorithm,
                    digits = source.digits,
                    periodSeconds = source.periodSeconds,
                    channel = source.channel,
                    domain = domain,
                    imageUrl = source.imageUrl,
                    strongBoxFailed = strongBoxFailed,
                )
            } catch (e: Throwable) {
                keyStore.delete(sbAlias)
                keyStore.delete(teeAlias)
                throw e
            }
        }
    }

    /**
     * A single code from an `otpauth://` link (M45): no check screen, so it goes into the TEE only and
     * is saved at once, as an export entry (M6), with [TotpSource.channel] and `imported = false`. The
     * whole body runs inside `source.secret.use { }`, so every exit zeroes the secret. Returns the new
     * entry's id; a failure deletes the alias and rethrows.
     */
    suspend fun importDirect(source: TotpSource): String = source.secret.use { secret ->
        withContext(Dispatchers.IO) {
            requireWelcome()
            cleanup.done.await()
            val id = newId()
            val alias = TotpKeyStore.teeAlias(id)
            try {
                val level = keyStore.import(alias, secret, strongBox = false)
                repository.insertImported(
                    entity(id, alias, level, source.issuer, source.userName, source.algorithm, source.digits,
                        source.periodSeconds, source.channel, imported = false, domain = null, lastUsedAt = null),
                )
                Log.i(TAG, "TOTP: saved ${id.take(8)} (${source.channel.name}, direct, ${level.name})")
                id
            } catch (e: Throwable) {
                keyStore.delete(alias)
                throw e
            }
        }
    }

    /**
     * One part of an export (M6, T9): every TOTP account goes into the TEE only and is saved at
     * once with [channel] and `imported = true` (M3). One account's failure does not stop the
     * others; it is counted as invalid. The `finally` zeroes every secret of the part, also when
     * the gate refuses or [channel] is [TotpChannel.TYPED] (a programming error, T35).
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

    private suspend fun importOne(entry: MigrationEntry, secret: TotpSecret, channel: TotpChannel): Boolean {
        val id = newId()
        val alias = TotpKeyStore.teeAlias(id)
        return try {
            val level = secret.use { keyStore.import(alias, it, strongBox = false) }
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
     * *Code accepted* (M8): re-checks the gate, inserts the row with the kept alias and its level,
     * then deletes the other alias. [lastShownAt] is when the last check code was shown (R7.6).
     * A database failure throws and leaves both aliases for the caller to retry or discard.
     */
    suspend fun save(pending: PendingEntry, keep: KeptKey, lastShownAt: Long?): Unit = withContext(Dispatchers.IO) {
        requireWelcome()
        val (alias, level, other) = when (keep) {
            KeptKey.STRONGBOX -> Triple(
                requireNotNull(pending.strongBoxAlias) { "no StrongBox key to keep" },
                SecurityLevel.STRONGBOX,
                pending.teeAlias,
            )
            KeptKey.TEE -> Triple(pending.teeAlias, pending.teeLevel, pending.strongBoxAlias)
        }
        repository.insertChecked(
            entity(pending.id, alias, level, pending.issuer, pending.userName, pending.algorithm, pending.digits,
                pending.periodSeconds, pending.channel, imported = false, pending.domain, lastShownAt),
            discardAlias = other,
        )
        Log.i(TAG, "TOTP: saved ${pending.id.take(8)} (${pending.channel.name}, ${level.name})")
    }

    /** *Code rejected, retry* (M8): deletes the StrongBox alias; the TEE alias stays. Never throws. */
    suspend fun discardStrongBox(pending: PendingEntry) {
        val alias = pending.strongBoxAlias ?: return
        withContext(Dispatchers.IO + NonCancellable) { keyStore.delete(alias) }
    }

    /** Cancel, back, background or a stale result: deletes both aliases. Never throws. */
    suspend fun discard(pending: PendingEntry) {
        withContext(Dispatchers.IO + NonCancellable) {
            pending.strongBoxAlias?.let { keyStore.delete(it) }
            keyStore.delete(pending.teeAlias)
            Log.i(TAG, "TOTP: discarded ${pending.id.take(8)}")
        }
    }

    private fun requireWelcome() {
        if (!settings.welcomeAccepted) {
            Log.e(TAG, "TOTP: import refused; the Welcome page is not accepted")
            throw TotpKeyException(Reason.WELCOME_NOT_ACCEPTED, "welcome not accepted")
        }
    }

    /** A fresh id whose aliases and row do not exist yet (a collision is retried, as for passkeys). */
    private suspend fun newId(): String {
        while (true) {
            val id = Base64Url.encode(ByteArray(ID_LENGTH).also(random::nextBytes))
            val taken = keyStore.containsAlias(TotpKeyStore.strongBoxAlias(id)) ||
                keyStore.containsAlias(TotpKeyStore.teeAlias(id)) ||
                repository.findById(id) != null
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
