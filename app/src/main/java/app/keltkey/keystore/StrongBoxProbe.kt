package app.keltkey.keystore

import android.security.KeyStoreException
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.KeyProtection
import android.util.Log
import app.keltkey.totp.TotpAlgorithm
import app.keltkey.totp.TotpKeyCleanup
import app.keltkey.totp.TotpKeyStore
import app.keltkey.totp.TotpSecret
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.concurrent.atomic.AtomicBoolean
import javax.crypto.Mac
import javax.crypto.SecretKey

/** Progress of a probe run: [done] of [total] kinds tested. */
data class ProbeProgress(val done: Int, val total: Int)

/**
 * The background StrongBox probe (strongbox-self-test M7, M9; T4–T6; §4). Tests every kind that is
 * unknown when a run starts with keys that need no user authentication, records the outcomes with
 * cause `probe` and deletes every probe key. Its aliases start with `kt_probe_`, so
 * [TotpKeyCleanup] removes a key left by a process death; a run awaits [TotpKeyCleanup.done] before
 * it creates one. Runs on the app scope under a [Mutex].
 */
class StrongBoxProbe(
    private val capabilities: HardwareCapabilities,
    private val cleanup: TotpKeyCleanup,
    private val hasStrongBox: Boolean,
    private val scope: CoroutineScope,
) {
    private val started = AtomicBoolean(false)
    private val mutex = Mutex()
    private val random = SecureRandom()

    private val lock = Any()
    private var pendingRuns = 0

    private val _progress = MutableStateFlow<ProbeProgress?>(null)

    /** The active run's progress; null while no run is active. */
    val progress: StateFlow<ProbeProgress?> = _progress.asStateFlow()

    private val _running = MutableStateFlow(false)

    /** True from the call of [start] or [retest] until its run ended, so `awaitKnown` never sees a gap. */
    val running: StateFlow<Boolean> = _running.asStateFlow()

    /** Idempotent per process: only the first call launches a run (T6). */
    fun start() {
        if (!started.compareAndSet(false, true)) return
        launchRun()
    }

    /** M10: every state back to unknown at once, then a run; it waits for an active run. */
    fun retest() {
        capabilities.resetAll("retest")
        launchRun()
    }

    private fun launchRun() {
        synchronized(lock) {
            pendingRuns++
            _running.value = true
        }
        scope.launch(Dispatchers.IO) {
            try {
                mutex.withLock { run() }
            } finally {
                synchronized(lock) {
                    pendingRuns--
                    if (pendingRuns == 0) _running.value = false
                }
            }
        }
    }

    private suspend fun run() {
        cleanup.done.await()
        val kinds = KeyKind.entries.filter { capabilities.state(it) == StrongBoxState.UNKNOWN }
        if (kinds.isEmpty()) return
        if (!hasStrongBox) {
            kinds.forEach { capabilities.record(it, Outcome.FAILED_FINAL, "probe") }
            return
        }
        try {
            kinds.forEachIndexed { i, kind ->
                _progress.value = ProbeProgress(i, kinds.size)
                val outcome = withContext(Dispatchers.IO) { probe(kind) }
                capabilities.record(kind, outcome, "probe")
            }
        } finally {
            _progress.value = null
        }
    }

    /** One kind; logs its result even when the state is frozen (R5.2). Never throws. */
    private fun probe(kind: KeyKind): Outcome {
        val algorithm = when (kind) {
            KeyKind.PASSKEY -> null
            KeyKind.HMAC_SHA1 -> TotpAlgorithm.SHA1
            KeyKind.HMAC_SHA256 -> TotpAlgorithm.SHA256
            KeyKind.HMAC_SHA512 -> TotpAlgorithm.SHA512
        }
        val alias = if (algorithm == null) {
            "${ALIAS_PREFIX}ec_${suffix()}"
        } else {
            "${ALIAS_PREFIX}${algorithm.name.lowercase()}_${suffix()}"
        }
        return try {
            val passed = if (algorithm == null) probeEc(alias) else probeHmac(alias, algorithm)
            if (passed) {
                Log.i(TAG, "Probe: ${kind.name} ${Outcome.PASSED}")
                Outcome.PASSED
            } else {
                Log.i(TAG, "Probe: ${kind.name} ${Outcome.FAILED_FINAL} (mismatch)")
                Outcome.FAILED_FINAL
            }
        } catch (e: Exception) {
            val outcome = outcomeOf(e)
            Log.i(
                TAG,
                "Probe: ${kind.name} $outcome (${e.javaClass.simpleName}, code=${code(e)}, transient=${isTransient(e)})",
            )
            outcome
        } finally {
            delete(alias)
        }
    }

    /** An EC P-256 signing key in StrongBox; the signature is verified in software. */
    private fun probeEc(alias: String): Boolean {
        val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
            .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
            .setDigests(KeyProperties.DIGEST_SHA256)
            .setIsStrongBoxBacked(true)
            .build()
        val pair = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, ANDROID_KEYSTORE).run {
            initialize(spec)
            generateKeyPair()
        }
        val message = ByteArray(32).also(random::nextBytes)
        val signature = Signature.getInstance(HardwareKeyStore.SIGNATURE_ALGORITHM).run {
            initSign(pair.private)
            update(message)
            sign()
        }
        val certificate = keyStore().getCertificate(alias) ?: error("no certificate")
        // Rebuilt outside AndroidKeyStore, so the software provider verifies.
        val publicKey = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(certificate.publicKey.encoded))
        return Signature.getInstance(HardwareKeyStore.SIGNATURE_ALGORITHM).run {
            initVerify(publicKey)
            update(message)
            verify(signature)
        }
    }

    /** A random secret of T5's length imported into StrongBox; the HMAC is compared with software (T10). */
    private fun probeHmac(alias: String, algorithm: TotpAlgorithm): Boolean {
        val length = when (algorithm) {
            TotpAlgorithm.SHA1 -> 20
            TotpAlgorithm.SHA256 -> 32
            TotpAlgorithm.SHA512 -> 64
        }
        val secret = TotpSecret(ByteArray(length).also(random::nextBytes), algorithm)
        var hardware: ByteArray? = null
        var software: ByteArray? = null
        try {
            val protection = KeyProtection.Builder(KeyProperties.PURPOSE_SIGN)
                .setDigests(algorithm.digest)
                .setIsStrongBoxBacked(true)
                .build()
            val ks = keyStore()
            ks.setEntry(alias, KeyStore.SecretKeyEntry(secret), protection)
            val key = ks.getKey(alias, null) as SecretKey
            val message = ByteArray(8).also(random::nextBytes)
            hardware = Mac.getInstance(algorithm.jcaName).apply { init(key) }.doFinal(message)
            software = TotpKeyStore.softwareHmac(secret, message)
            return MessageDigest.isEqual(hardware, software)
        } finally {
            secret.destroy()
            hardware?.fill(0)
            software?.fill(0)
        }
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    /** Deletes a probe key. Failures are logged at WARN and never thrown. */
    private fun delete(alias: String) {
        try {
            val ks = keyStore()
            if (ks.containsAlias(alias)) ks.deleteEntry(alias)
        } catch (e: Exception) {
            Log.w(TAG, "Probe: key delete failed for ${alias.take(11)}", e)
        }
    }

    private fun suffix(): String = java.lang.Long.toHexString(random.nextLong())

    /** numericErrorCode of the first android.security.KeyStoreException among [e] and up to 5 causes, else "-". */
    private fun code(e: Throwable): String {
        var t: Throwable? = e
        repeat(6) {
            val current = t ?: return "-"
            if (current is KeyStoreException) return current.numericErrorCode.toString()
            t = current.cause
        }
        return "-"
    }

    private companion object {
        const val TAG = "KeltKey"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val ALIAS_PREFIX = "kt_probe_"
    }
}
