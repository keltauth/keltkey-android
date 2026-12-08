package app.keltkey.keystore

import android.security.KeyStoreException
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import android.security.keystore.KeyProtection
import android.util.Log
import app.keltkey.BuildSecurity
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
import javax.crypto.SecretKeyFactory

/** Progress of a probe run: [done] of [total] kinds tested. */
data class ProbeProgress(val done: Int, val total: Int)

/**
 * The background StrongBox probe (strongbox-self-test M7, M9; T4–T6; §4), which also runs the TEE test
 * (tee-hardware-gate M1, M3, T3, T4; §4). A run first tests in the TEE every kind without a stored TEE
 * success, stores each success and stops at the first failure, which sets [teeFailed] for the rest of the
 * process; the insecure build tests on after a failure (insecure-build T6). Then it tests in StrongBox every kind that is unknown when the run starts and records the
 * outcomes with cause `probe`. All probe keys need no user authentication and are deleted. Their aliases start with
 * `kt_probe_`, so [TotpKeyCleanup] removes a key left by a process death; a run awaits
 * [TotpKeyCleanup.done] before it creates one. Runs on the app scope under a [Mutex].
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

    private val _teeFailed = MutableStateFlow(false)

    /** True once a TEE test failed in this process (tee-hardware-gate M2, M3); never reset, never stored. */
    val teeFailed: StateFlow<Boolean> = _teeFailed.asStateFlow()

    private val _softwareKinds = MutableStateFlow<Set<KeyKind>>(emptySet())

    /**
     * The kinds whose TEE test key Keystore put outside secure hardware in this process (insecure-build M6, T6);
     * empty at process start, never reset, never stored.
     */
    val softwareKinds: StateFlow<Set<KeyKind>> = _softwareKinds.asStateFlow()

    /** Idempotent per process: only the first call launches a run (T6). */
    fun start() {
        if (!started.compareAndSet(false, true)) return
        launchRun()
    }

    /** M10: every StrongBox state back to unknown at once, then a run; it waits for an active run. */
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
        runTee()                           // tee-hardware-gate T3: before the StrongBox phase and its early returns
        runStrongBox()
    }

    /**
     * tee-hardware-gate M1, M2, M3, T3: the kinds without a stored TEE success; stops at the first failure. The
     * insecure build tests every kind, because *Hardware capabilities* shows each kind's result (insecure-build T6).
     */
    private fun runTee() {
        for (kind in teeKindsToTest(capabilities.teePassed.value)) {
            if (probe(kind, strongBox = false) == Outcome.PASSED) {
                capabilities.recordTeePassed(kind, "probe")
            } else {
                _teeFailed.value = true
                if (!BuildSecurity.INSECURE) {
                    Log.w(TAG, "TeeGate: the TEE test failed for ${kind.name}; the gate is closed until the next start")
                    return
                }
                Log.w(TAG, "TeeGate: the TEE test failed for ${kind.name}; the insecure build tests on")
            }
        }
    }

    private suspend fun runStrongBox() {
        val kinds = KeyKind.entries.filter { capabilities.state(it) == StrongBoxState.UNKNOWN }
        if (kinds.isEmpty()) return
        if (!hasStrongBox) {
            kinds.forEach { capabilities.record(it, Outcome.FAILED_FINAL, "probe") }
            return
        }
        try {
            kinds.forEachIndexed { i, kind ->
                _progress.value = ProbeProgress(i, kinds.size)
                val outcome = withContext(Dispatchers.IO) { probe(kind, strongBox = true) }
                capabilities.record(kind, outcome, "probe")
            }
        } finally {
            _progress.value = null
        }
    }

    /**
     * One kind in StrongBox ([strongBox]) or in the TEE (tee-hardware-gate T4); logs its result even when
     * the state is frozen (R5.2). Never throws.
     */
    private fun probe(kind: KeyKind, strongBox: Boolean): Outcome {
        val algorithm = when (kind) {
            KeyKind.PASSKEY -> null
            KeyKind.HMAC_SHA1 -> TotpAlgorithm.SHA1
            KeyKind.HMAC_SHA256 -> TotpAlgorithm.SHA256
            KeyKind.HMAC_SHA512 -> TotpAlgorithm.SHA512
        }
        val prefix = if (strongBox) ALIAS_PREFIX else TEE_ALIAS_PREFIX
        val alias = if (algorithm == null) {
            "${prefix}ec_${suffix()}"
        } else {
            "${prefix}${algorithm.name.lowercase()}_${suffix()}"
        }
        val label = if (strongBox) kind.name else "TEE ${kind.name}"
        return try {
            val passed = if (algorithm == null) probeEc(alias, strongBox) else probeHmac(alias, algorithm, strongBox)
            if (passed) {
                Log.i(TAG, "Probe: $label ${Outcome.PASSED}")
                Outcome.PASSED
            } else {
                Log.i(TAG, "Probe: $label ${Outcome.FAILED_FINAL} (mismatch)")
                Outcome.FAILED_FINAL
            }
        } catch (e: SoftwareLevel) {
            if (!strongBox) _softwareKinds.value = _softwareKinds.value + kind
            Log.i(TAG, "Probe: $label ${Outcome.FAILED_FINAL} (software key, level=${e.level})")
            Outcome.FAILED_FINAL
        } catch (e: Exception) {
            val outcome = outcomeOf(e)
            Log.i(
                TAG,
                "Probe: $label $outcome (${e.javaClass.simpleName}, code=${code(e)}, transient=${isTransient(e)})",
            )
            outcome
        } finally {
            delete(alias)
        }
    }

    /**
     * An EC P-256 signing key in StrongBox, or in the TEE with its level checked first (tee-hardware-gate T4);
     * the signature is verified in software.
     */
    private fun probeEc(alias: String, strongBox: Boolean): Boolean {
        val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
            .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
            .setDigests(KeyProperties.DIGEST_SHA256)
            .setIsStrongBoxBacked(strongBox)
            .build()
        val pair = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, ANDROID_KEYSTORE).run {
            initialize(spec)
            generateKeyPair()
        }
        if (!strongBox) {
            val private = pair.private
            requireSecureLevel(KeyFactory.getInstance(private.algorithm, ANDROID_KEYSTORE).getKeySpec(private, KeyInfo::class.java))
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

    /**
     * A random secret of T5's length imported into StrongBox, or into the TEE with its level checked first
     * (tee-hardware-gate T4); the HMAC is compared with software (T10).
     */
    private fun probeHmac(alias: String, algorithm: TotpAlgorithm, strongBox: Boolean): Boolean {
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
                .setIsStrongBoxBacked(strongBox)
                .build()
            val ks = keyStore()
            ks.setEntry(alias, KeyStore.SecretKeyEntry(secret), protection)
            val key = ks.getKey(alias, null) as SecretKey
            if (!strongBox) {
                requireSecureLevel(SecretKeyFactory.getInstance(key.algorithm, ANDROID_KEYSTORE).getKeySpec(key, KeyInfo::class.java) as KeyInfo)
            }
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

    /**
     * tee-hardware-gate T4; insecure-build T2, T8: the levels `secureHardwareLevel` maps to secure hardware, which
     * `HardwareKeyStore.acceptedLevel` and `TotpKeyStore.import` accept in every build; any other level throws
     * [SoftwareLevel] before the key is used.
     */
    private fun requireSecureLevel(info: KeyInfo) {
        when (info.securityLevel) {
            KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT,
            KeyProperties.SECURITY_LEVEL_UNKNOWN_SECURE,
            KeyProperties.SECURITY_LEVEL_STRONGBOX -> Unit
            else -> throw SoftwareLevel(info.securityLevel)
        }
    }

    /** A TEE probe key that is not in secure hardware (tee-hardware-gate T4). */
    private class SoftwareLevel(val level: Int) : Exception("key is not in secure hardware")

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
        const val TEE_ALIAS_PREFIX = "kt_probe_tee_"
    }
}
