package app.keltkey.provider

import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.suspendCancellableCoroutine
import app.keltkey.authenticator.AuthenticatorException
import app.keltkey.authenticator.AuthenticatorException.Reason
import java.security.Signature
import javax.crypto.Mac
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Proof that the user just passed [BiometricAuth.confirm] for [credentialId]: a passkey's credential id, a code's
 * id, or an export's collection id (import-confirmation T2, T4). Only `BiometricAuth.confirm` constructs it (by
 * convention; `internal` is module-wide).
 */
class UserConfirmed internal constructor(val credentialId: String)

/**
 * BiometricPrompt, either bound to a key operation through a CryptoObject (design §4: [authenticate]
 * for a passkey's Signature, [authenticateMac] for a TOTP code's Mac, totp-codes T7, T27) or as an
 * auth-only confirmation ([confirm], passkey-trash M5). All share one prompt. Call on the main thread.
 */
object BiometricAuth {
    suspend fun authenticate(
        activity: FragmentActivity,
        crypto: BiometricPrompt.CryptoObject,
        title: String,
        subtitle: String,
        description: String? = null,
    ): Signature = prompt(activity, title, subtitle, crypto, description) { result ->
        result.cryptoObject?.signature ?: throw AuthenticatorException(Reason.Internal, "prompt returned no CryptoObject")
    }

    /** A TOTP code's prompt: [crypto] wraps a `Mac` initialised with the entry's key (totp-codes T7). */
    suspend fun authenticateMac(
        activity: FragmentActivity,
        crypto: BiometricPrompt.CryptoObject,
        title: String,
        subtitle: String,
        description: String? = null,
    ): Mac = prompt(activity, title, subtitle, crypto, description) { result ->
        result.cryptoObject?.mac ?: throw AuthenticatorException(Reason.Internal, "prompt returned no CryptoObject")
    }

    /** Auth-only prompt (no CryptoObject: the key to be deleted cannot be bound). Same authenticators as [authenticate]. */
    suspend fun confirm(activity: FragmentActivity, title: String, subtitle: String, credentialId: String): UserConfirmed =
        prompt(activity, title, subtitle, crypto = null) { UserConfirmed(credentialId) }

    /**
     * The shared prompt; an [AuthenticatorException] thrown by [success] resumes the caller with it.
     * [description] is the extra line of a prompt after a StrongBox failure (strongbox-self-test T8).
     */
    private suspend fun <T> prompt(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        crypto: BiometricPrompt.CryptoObject?,
        description: String? = null,
        success: (BiometricPrompt.AuthenticationResult) -> T,
    ): T = suspendCancellableCoroutine { cont ->
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                if (!cont.isActive) return
                val value = try {
                    success(result)
                } catch (e: AuthenticatorException) {
                    cont.resumeWithException(e)
                    return
                }
                cont.resume(value)
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                if (!cont.isActive) return
                cont.resumeWithException(AuthenticatorException(reasonFor(errorCode), "prompt error $errorCode"))
            }

            // onAuthenticationFailed (non-matching finger) is non-terminal: the prompt stays open.
        }
        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback)
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .apply { description?.let { setDescription(it) } }
            .setAllowedAuthenticators(BIOMETRIC_STRONG or DEVICE_CREDENTIAL) // no negative button with DEVICE_CREDENTIAL
            .build()
        cont.invokeOnCancellation { prompt.cancelAuthentication() }
        if (crypto != null) prompt.authenticate(info, crypto) else prompt.authenticate(info)
    }

    private fun reasonFor(errorCode: Int): Reason = when (errorCode) {
        BiometricPrompt.ERROR_USER_CANCELED,
        BiometricPrompt.ERROR_NEGATIVE_BUTTON,
        BiometricPrompt.ERROR_CANCELED,
        -> Reason.UserCancelled
        BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL -> Reason.NoScreenLock
        BiometricPrompt.ERROR_LOCKOUT,
        BiometricPrompt.ERROR_LOCKOUT_PERMANENT,
        BiometricPrompt.ERROR_TIMEOUT,
        -> Reason.NotAllowed
        else -> Reason.Internal
    }
}
