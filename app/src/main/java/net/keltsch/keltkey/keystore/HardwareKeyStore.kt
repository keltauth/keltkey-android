package net.keltsch.keltkey.keystore

import android.content.Context
import android.content.pm.PackageManager
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import android.util.Log
import androidx.core.content.edit
import net.keltsch.keltkey.authenticator.AuthenticatorException
import net.keltsch.keltkey.authenticator.AuthenticatorException.Reason
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.ProviderException
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec

class GeneratedKey(val alias: String, val publicKey: ECPublicKey, val securityLevel: SecurityLevel)

/**
 * Non-extractable EC P-256 credential keys in Android Keystore (design §10).
 * Keys live in StrongBox when available, otherwise in the TEE; software keys are refused.
 * All functions block and must be called off the main thread.
 */
class HardwareKeyStore(private val context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun keyStore(): KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    /** True after a StrongBox use-time failure; new keys then go to the TEE. */
    val strongboxDisabled: Boolean
        get() = prefs.getBoolean(KEY_STRONGBOX_DISABLED, false)

    fun disableStrongBox() {
        prefs.edit(commit = true) { putBoolean(KEY_STRONGBOX_DISABLED, true) }
        Log.w(TAG, "HardwareKeyStore: StrongBox disabled after use-time failure")
    }

    /**
     * Generates the key for one credential.
     *
     * [attestationChallenge] is always null in Goal 1; Goal 2 (android-key) passes the clientDataHash
     * so the Keystore certificate chain attests this key (see the extension point in Authenticator).
     */
    fun generateCredentialKey(alias: String, attestationChallenge: ByteArray?): GeneratedKey {
        val wantStrongBox = context.packageManager.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE) &&
            !strongboxDisabled
        var generated = false
        if (wantStrongBox) {
            try {
                generate(alias, attestationChallenge, strongBox = true)
                generated = true
            } catch (e: StrongBoxUnavailableException) {
                Log.w(TAG, "HardwareKeyStore: StrongBox unavailable, falling back to TEE", e)
                delete(alias)
            } catch (e: ProviderException) {
                Log.w(TAG, "HardwareKeyStore: StrongBox rejected key spec, falling back to TEE", e)
                delete(alias)
            }
        }
        if (!generated) {
            try {
                generate(alias, attestationChallenge, strongBox = false)
            } catch (e: Exception) {
                Log.e(TAG, "HardwareKeyStore: TEE key generation failed", e)
                delete(alias)
                throw AuthenticatorException(Reason.KeyGenerationFailed, "key generation failed", e)
            }
        }

        val level = try {
            enforceHardware(alias)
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
        return GeneratedKey(alias, pub, level)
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

    /** Maps the KeyInfo security level; throws SoftwareKeyRefused for anything not in secure hardware. */
    private fun enforceHardware(alias: String): SecurityLevel {
        val key = keyStore().getKey(alias, null) as PrivateKey
        val info = KeyFactory.getInstance(key.algorithm, ANDROID_KEYSTORE).getKeySpec(key, KeyInfo::class.java)
        val level = when (info.securityLevel) {
            KeyProperties.SECURITY_LEVEL_STRONGBOX -> SecurityLevel.STRONGBOX
            KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT -> SecurityLevel.TRUSTED_ENVIRONMENT
            KeyProperties.SECURITY_LEVEL_UNKNOWN_SECURE -> SecurityLevel.UNKNOWN_SECURE
            else -> null
        }
        if (level == null || !info.isUserAuthenticationRequirementEnforcedBySecureHardware) {
            Log.e(TAG, "HardwareKeyStore: refusing key that is not in secure hardware (level=${info.securityLevel})")
            throw AuthenticatorException(Reason.SoftwareKeyRefused, "key is not hardware-backed")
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

    // EXTENSION POINT (android-key): Goal 2 adds certificateChain(alias): List<ByteArray>
    // (keyStore.getCertificateChain(alias), leaf first) for the attStmt x5c.

    companion object {
        const val SIGNATURE_ALGORITHM = "SHA256withECDSA"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val PREFS = "keystore_prefs"
        private const val KEY_STRONGBOX_DISABLED = "strongbox_disabled"
        private const val TAG = "KeltKey"
    }
}
