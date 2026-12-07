package app.keltkey.totp

import android.security.KeyStoreException
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import android.security.keystore.KeyProtection
import android.util.Log
import app.keltkey.BuildSecurity
import app.keltkey.keystore.SecurityLevel
import app.keltkey.totp.TotpKeyException.Reason
import java.security.KeyStore
import java.security.UnrecoverableKeyException
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory

/**
 * HMAC keys of TOTP entries in Android Keystore (totp-codes §5.2, T5, M7, M10; strongbox-self-test M4). Imports a
 * secret into StrongBox or the TEE with the passkeys' authentication parameters. A StrongBox import
 * reads no `KeyInfo`, because Android imports a StrongBox-backed key into StrongBox or throws; a TEE
 * import reads the actual level and refuses software keys (setup-settings-info-tabs M33), except in the insecure
 * build, which accepts them (insecure-build T8). All
 * functions block and run on `Dispatchers.IO`.
 */
class TotpKeyStore {

    private fun keyStore(): KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    /**
     * Imports [secret] under [alias] and returns the level it landed in. On any failure the alias is
     * deleted and a [TotpKeyException] thrown: [Reason.STRONGBOX_FAILED] when Android refused the
     * StrongBox import, [Reason.IMPORT_FAILED] for a failed TEE import or `KeyInfo` read,
     * [Reason.SOFTWARE] for a TEE import outside secure hardware. The caller zeroes the secret.
     *
     * A StrongBox import reads no `KeyInfo` (setup-settings-info-tabs M33, §6.4): Android imports a
     * StrongBox-backed key into StrongBox or throws from `setEntry`, and the Titan M2 StrongBox reports
     * no key size for an imported HMAC key, so reading `KeyInfo` throws although the key is in StrongBox.
     * A TEE import reads `KeyInfo` and refuses software keys and keys whose authentication is not
     * enforced by secure hardware.
     */
    fun import(alias: String, secret: TotpSecret, strongBox: Boolean): SecurityLevel {
        val algorithm = TotpAlgorithm.entries.first { it.jcaName == secret.algorithm }
        val where = if (strongBox) "StrongBox" else "TEE"
        val key = try {
            val protection = KeyProtection.Builder(KeyProperties.PURPOSE_SIGN)
                .setDigests(algorithm.digest)
                .setUserAuthenticationRequired(true)
                .setUserAuthenticationParameters(
                    0, // auth for every single use
                    KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL,
                )
                .setInvalidatedByBiometricEnrollment(false)
                .setIsStrongBoxBacked(strongBox)
                .build()
            val ks = keyStore()
            ks.setEntry(alias, KeyStore.SecretKeyEntry(secret), protection)
            ks.getKey(alias, null) as SecretKey
        } catch (e: Exception) {
            val message = "TotpKeyStore: import into $where failed for ${alias.take(11)} " +
                "(${e.javaClass.simpleName}, code=${code(e)})"
            if (strongBox) Log.w(TAG, message, e) else Log.e(TAG, message, e)
            delete(alias)
            throw TotpKeyException(if (strongBox) Reason.STRONGBOX_FAILED else Reason.IMPORT_FAILED, "import failed", e)
        }
        if (strongBox) {
            // Android imports a StrongBox-backed key into StrongBox or throws above (setup-settings-info-tabs M33, §6.4).
            Log.i(TAG, "TOTP: imported ${alias.take(11)} into ${SecurityLevel.STRONGBOX.name}")
            return SecurityLevel.STRONGBOX
        }
        val info = try {
            SecretKeyFactory.getInstance(key.algorithm, ANDROID_KEYSTORE).getKeySpec(key, KeyInfo::class.java) as KeyInfo
        } catch (e: Exception) {
            Log.e(TAG, "TotpKeyStore: import into $where failed for ${alias.take(11)} (${e.javaClass.simpleName}, code=${code(e)})", e)
            delete(alias)
            throw TotpKeyException(Reason.IMPORT_FAILED, "import failed", e)
        }
        // insecure-build T8: BuildSecurity.keyLevel decides; null refuses, SOFTWARE is accepted only by the insecure build.
        val inHardware = info.isUserAuthenticationRequirementEnforcedBySecureHardware
        val level = BuildSecurity.keyLevel(info.securityLevel, inHardware)
        if (level == null) {
            Log.e(TAG, "TotpKeyStore: refusing key that is not in secure hardware (level=${info.securityLevel})")
            delete(alias)
            throw TotpKeyException(Reason.SOFTWARE, "key is not hardware-backed")
        }
        if (level == SecurityLevel.SOFTWARE) {
            Log.w(TAG, "TotpKeyStore: accepting a key outside secure hardware (level=${info.securityLevel}, " +
                "auth in secure hardware=$inHardware); insecure build")
        }
        Log.i(TAG, "TOTP: imported ${alias.take(11)} into ${level.name}")
        return level
    }

    /**
     * A `Mac` initialised with the key of [alias]; use it as the prompt's CryptoObject (T7).
     * A missing key throws [Reason.KEY_MISSING], anything else [Reason.INTERNAL].
     */
    fun initMac(alias: String): Mac {
        val key = try {
            keyStore().getKey(alias, null) as? SecretKey
        } catch (e: UnrecoverableKeyException) {
            Log.w(TAG, "TotpKeyStore: key ${alias.take(11)} unrecoverable", e)
            throw TotpKeyException(Reason.KEY_MISSING, "key unrecoverable", e)
        } catch (e: Exception) {
            Log.e(TAG, "TotpKeyStore: cannot load key ${alias.take(11)} (${e.javaClass.simpleName}, code=${code(e)})", e)
            throw TotpKeyException(Reason.INTERNAL, "cannot load key", e)
        }
        if (key == null) {
            Log.w(TAG, "TotpKeyStore: key ${alias.take(11)} missing")
            throw TotpKeyException(Reason.KEY_MISSING, "key not found")
        }
        return try {
            Mac.getInstance(key.algorithm).apply { init(key) }
        } catch (e: Exception) {
            Log.e(TAG, "TotpKeyStore: cannot init Mac for ${alias.take(11)} (${e.javaClass.simpleName}, code=${code(e)})", e)
            throw TotpKeyException(Reason.INTERNAL, "cannot init Mac", e)
        }
    }

    fun containsAlias(alias: String): Boolean = keyStore().containsAlias(alias)

    /** Deletes the key. Failures are logged at WARN and never thrown. */
    fun delete(alias: String) {
        try {
            val ks = keyStore()
            if (ks.containsAlias(alias)) ks.deleteEntry(alias)
        } catch (e: Exception) {
            Log.w(TAG, "TotpKeyStore: key delete failed for ${alias.take(11)}", e)
        }
    }

    /** Every Keystore alias starting with [prefix]; passkey aliases (`kk_`) are never TOTP aliases. */
    fun aliases(prefix: String = ALIAS_PREFIX): List<String> = keyStore().aliases().toList().filter { it.startsWith(prefix) }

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

    companion object {
        const val ALIAS_PREFIX = "kt_"

        /** The one alias of entry [id] (strongbox-self-test §6.2); rows saved earlier keep their stored alias. */
        fun alias(id: String) = "${ALIAS_PREFIX}$id"

        /**
         * The HMAC of [message] in software (strongbox-self-test T10): `Mac` initialised with the
         * [TotpSecret] itself, never a copying `SecretKeySpec`. The caller zeroes the result.
         */
        fun softwareHmac(secret: TotpSecret, message: ByteArray): ByteArray =
            Mac.getInstance(secret.algorithm).apply { init(secret) }.doFinal(message)

        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TAG = "KeltKey"
    }
}
