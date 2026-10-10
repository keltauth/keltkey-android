package net.keltsch.keltkey.provider

import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.suspendCancellableCoroutine
import net.keltsch.keltkey.authenticator.AuthenticatorException
import net.keltsch.keltkey.authenticator.AuthenticatorException.Reason
import java.security.Signature
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** BiometricPrompt bound to a key operation through a CryptoObject (design §4). Call on the main thread. */
object BiometricAuth {
    suspend fun authenticate(
        activity: FragmentActivity,
        crypto: BiometricPrompt.CryptoObject,
        title: String,
        subtitle: String,
    ): Signature = suspendCancellableCoroutine { cont ->
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                if (!cont.isActive) return
                val signature = result.cryptoObject?.signature
                if (signature == null) {
                    cont.resumeWithException(AuthenticatorException(Reason.Internal, "prompt returned no CryptoObject"))
                } else {
                    cont.resume(signature)
                }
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
            .setAllowedAuthenticators(BIOMETRIC_STRONG or DEVICE_CREDENTIAL) // no negative button with DEVICE_CREDENTIAL
            .build()
        cont.invokeOnCancellation { prompt.cancelAuthentication() }
        prompt.authenticate(info, crypto)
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
