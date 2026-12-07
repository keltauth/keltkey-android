package app.keltkey.keystore

import android.content.Context
import android.content.pm.PackageManager
import android.security.KeyStoreException
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import android.util.Log
import app.keltkey.BuildSecurity
import app.keltkey.authenticator.AuthenticatorException
import app.keltkey.authenticator.AuthenticatorException.Reason
import app.keltkey.webauthn.AttestationFallback
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec

/** Outcome of key attestation for one generated key. Never stored. */
sealed interface KeyAttestation {
    /** No challenge was passed (RP asked for none). */
    object NotRequested : KeyAttestation

    /** The key was generated with the challenge; chain as returned by Keystore, leaf first. */
    class Chain(val certificates: List<X509Certificate>) : KeyAttestation

    /** A challenge was requested but no chain is available; the key has full protection anyway. */
    class Unavailable(val reason: AttestationFallback) : KeyAttestation
}

class GeneratedKey(
    val alias: String,
    val publicKey: ECPublicKey,
    val securityLevel: SecurityLevel,
    val attestation: KeyAttestation,
)

/**
 * Non-extractable EC P-256 credential keys in Android Keystore. A new key goes into StrongBox
 * unless the passkey state of [capabilities] is *not supported*, otherwise into the TEE
 * (strongbox-self-test M4, §5.1); software keys are refused. All functions block and must be
 * called off the main thread.
 */
class HardwareKeyStore(private val context: Context, val capabilities: HardwareCapabilities) {
    private fun keyStore(): KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    /**
     * Generates the key for one credential.
     *
     * [attestationChallenge] is the clientDataHash when the attestation decision attempts
     * android-key (`AttestationDecision.attempts`), otherwise null; see design §5.3 of the goal 2
     * spec for the attempt order. [forceTee] skips StrongBox: the second key of a registration whose
     * StrongBox key failed (strongbox-self-test T8).
     */
    fun generateCredentialKey(alias: String, attestationChallenge: ByteArray?, forceTee: Boolean = false): GeneratedKey {
        val wantStrongBox = CapabilityRules.triesStrongBox(
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE),
            capabilities.state(KeyKind.PASSKEY),
        ) && !forceTee
        val result = runKeyGenerationAttempts(
            wantStrongBox,
            attestationChallenge,
            attempt = { sb, ch -> generate(alias, ch, strongBox = sb) },
            delete = { delete(alias) },
            events = logEvents,
        )

        val level = try {
            acceptedLevel(alias)
        } catch (e: AuthenticatorException) {
            delete(alias)
            throw e
        } catch (e: Exception) {
            delete(alias)
            throw AuthenticatorException(Reason.KeyGenerationFailed, "cannot read key info", e)
        }
        val pub = try {
            publicKey(alias)
        } catch (e: Exception) {
            delete(alias)
            throw AuthenticatorException(Reason.KeyGenerationFailed, "cannot read public key", e)
        }
        val attestation = when {
            attestationChallenge == null -> KeyAttestation.NotRequested
            !result.attested -> KeyAttestation.Unavailable(AttestationFallback.GENERATION_FAILED)
            else -> certificateChain(alias)
        }
        return GeneratedKey(alias, pub, level, attestation)
    }

    /** The attestation chain, leaf first; the key is kept when it is unavailable (design §5.4). Never throws. */
    private fun certificateChain(alias: String): KeyAttestation {
        val chain = try {
            keyStore().getCertificateChain(alias)
        } catch (e: Exception) {
            null
        }
        if (chain.isNullOrEmpty()) return KeyAttestation.Unavailable(AttestationFallback.CHAIN_UNAVAILABLE)
        val certificates = chain.map {
            it as? X509Certificate ?: return KeyAttestation.Unavailable(AttestationFallback.CHAIN_UNAVAILABLE)
        }
        return KeyAttestation.Chain(certificates)
    }

    private val logEvents = object : KeyGenerationEvents {
        override fun attestedAttemptFailed(strongBox: Boolean, e: Exception) {
            Log.w(
                TAG,
                "HardwareKeyStore: attested key generation failed in ${if (strongBox) "StrongBox" else "TEE"} " +
                    "(${e.javaClass.simpleName}, code=${code(e)}); retrying without attestation",
                e,
            )
        }

        override fun strongBoxFallback(e: Exception) {
            if (e is StrongBoxUnavailableException) {
                Log.w(TAG, "HardwareKeyStore: StrongBox unavailable, falling back to TEE", e)
            } else {
                Log.w(TAG, "HardwareKeyStore: StrongBox rejected key spec, falling back to TEE", e)
            }
            // A failed attested attempt records nothing (R1.6); only this no-challenge failure does.
            capabilities.record(KeyKind.PASSKEY, outcomeOf(e), "generation")
        }

        override fun teeFailed(e: Exception) {
            Log.e(TAG, "HardwareKeyStore: TEE key generation failed", e)
        }
    }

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

    private fun generate(alias: String, attestationChallenge: ByteArray?, strongBox: Boolean) {
        val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
            .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
            .setDigests(KeyProperties.DIGEST_SHA256)
            .setUserAuthenticationRequired(true)
            .setUserAuthenticationParameters(
                0, // auth for every single use
                KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL,
            )
            .setInvalidatedByBiometricEnrollment(false)
            .setIsStrongBoxBacked(strongBox)
            .apply { attestationChallenge?.let { setAttestationChallenge(it) } }
            .build()
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, ANDROID_KEYSTORE).run {
            initialize(spec)
            generateKeyPair()
        }
    }

    /** The level of the new key per BuildSecurity.keyLevel (insecure-build T8); throws SoftwareKeyRefused when it is null. */
    private fun acceptedLevel(alias: String): SecurityLevel {
        val key = keyStore().getKey(alias, null) as PrivateKey
        val info = KeyFactory.getInstance(key.algorithm, ANDROID_KEYSTORE).getKeySpec(key, KeyInfo::class.java)
        val inHardware = info.isUserAuthenticationRequirementEnforcedBySecureHardware
        val level = BuildSecurity.keyLevel(info.securityLevel, inHardware)
        if (level == null) {
            Log.e(TAG, "HardwareKeyStore: refusing key that is not in secure hardware (level=${info.securityLevel})")
            throw AuthenticatorException(Reason.SoftwareKeyRefused, "key is not hardware-backed")
        }
        if (level == SecurityLevel.SOFTWARE) {
            Log.w(TAG, "HardwareKeyStore: accepting a key outside secure hardware (level=${info.securityLevel}, " +
                "auth in secure hardware=$inHardware); insecure build")
        }
        return level
    }

    /** A Signature initialised for signing; use it as the BiometricPrompt CryptoObject. */
    fun initSignature(alias: String): Signature {
        val key = try {
            keyStore().getKey(alias, null) as? PrivateKey
        } catch (e: Exception) {
            throw AuthenticatorException(Reason.Internal, "cannot load key", e)
        } ?: throw AuthenticatorException(Reason.CredentialNotFound, "key not found")
        return try {
            Signature.getInstance(SIGNATURE_ALGORITHM).apply { initSign(key) }
        } catch (e: KeyPermanentlyInvalidatedException) {
            throw AuthenticatorException(Reason.KeyInvalidated, "key permanently invalidated", e)
        }
    }

    /**
     * True when keystore2 pruned the operation behind [e] (app-check-on-use T6): the cause chain holds a
     * KeyStoreException with `ERROR_KEY_OPERATION_EXPIRED`. Only a new operation and a new prompt recover.
     */
    fun isOperationExpired(e: Throwable): Boolean =
        expiredInChain(e, KeyStoreException.ERROR_KEY_OPERATION_EXPIRED) { (it as? KeyStoreException)?.numericErrorCode }

    fun publicKey(alias: String): ECPublicKey =
        keyStore().getCertificate(alias)?.publicKey as? ECPublicKey
            ?: throw AuthenticatorException(Reason.CredentialNotFound, "key not found")

    fun containsAlias(alias: String): Boolean = keyStore().containsAlias(alias)

    /** Deletes the key. Failures are logged at WARN and never thrown. */
    fun delete(alias: String) {
        try {
            val ks = keyStore()
            if (ks.containsAlias(alias)) ks.deleteEntry(alias)
        } catch (e: Exception) {
            Log.w(TAG, "HardwareKeyStore: key delete failed for ${alias.take(11)}", e)
        }
    }

    companion object {
        const val SIGNATURE_ALGORITHM = "SHA256withECDSA"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TAG = "KeltKey"
    }
}
