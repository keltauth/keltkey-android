package app.keltkey.provider

import android.util.Log
import androidx.annotation.StringRes
import androidx.credentials.exceptions.CreateCredentialCancellationException
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.CreateCredentialUnknownException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialUnknownException
import androidx.credentials.exceptions.NoCredentialException
import androidx.credentials.exceptions.domerrors.DataError
import androidx.credentials.exceptions.domerrors.InvalidStateError
import androidx.credentials.exceptions.domerrors.NetworkError
import androidx.credentials.exceptions.domerrors.NotAllowedError
import androidx.credentials.exceptions.domerrors.NotSupportedError
import androidx.credentials.exceptions.domerrors.SecurityError
import androidx.credentials.exceptions.publickeycredential.CreatePublicKeyCredentialDomException
import androidx.credentials.exceptions.publickeycredential.GetPublicKeyCredentialDomException
import app.keltkey.R
import app.keltkey.authenticator.AuthenticatorException
import app.keltkey.authenticator.AuthenticatorException.Reason
import app.keltkey.authenticator.Refusal

/** A dialog text and its arguments (network-on-request T18). */
class ErrorText(@StringRes val id: Int, val args: List<String> = emptyList())

/** Maps [AuthenticatorException] reasons to Credential Manager exceptions, texts and log levels (design §12.4). */
object ProviderErrors {
    private const val TAG = "KeltKey"

    fun toCreateException(e: AuthenticatorException): CreateCredentialException = when (e.reason) {
        Reason.UserCancelled -> CreateCredentialCancellationException()
        Reason.InvalidRequest -> CreatePublicKeyCredentialDomException(DataError())
        Reason.UnsupportedAlgorithm -> CreatePublicKeyCredentialDomException(NotSupportedError())
        Reason.CredentialExcluded -> CreatePublicKeyCredentialDomException(InvalidStateError())
        Reason.CallerNotVerified, Reason.OriginMismatch -> CreatePublicKeyCredentialDomException(SecurityError())
        Reason.AssetLinksUnavailable -> CreatePublicKeyCredentialDomException(NetworkError())
        Reason.NoScreenLock, Reason.NotAllowed, Reason.WelcomeNotAccepted,
        Reason.TeeUnavailable -> CreatePublicKeyCredentialDomException(NotAllowedError())
        else -> CreateCredentialUnknownException() // also OperationExpired, the safety net (app-check-on-use §5.2)
    }

    fun toGetException(e: AuthenticatorException): GetCredentialException = when (e.reason) {
        Reason.UserCancelled -> GetCredentialCancellationException()
        Reason.InvalidRequest -> GetPublicKeyCredentialDomException(DataError())
        Reason.CallerNotVerified, Reason.OriginMismatch -> GetPublicKeyCredentialDomException(SecurityError())
        Reason.AssetLinksUnavailable -> GetPublicKeyCredentialDomException(NetworkError())
        Reason.NoScreenLock, Reason.NotAllowed, Reason.KeyInvalidated,
        Reason.TeeUnavailable -> GetPublicKeyCredentialDomException(NotAllowedError())
        Reason.CredentialNotFound -> NoCredentialException()
        else -> GetCredentialUnknownException() // also OperationExpired, the safety net (app-check-on-use §5.2)
    }

    /**
     * The dialog text, or null for [Reason.UserCancelled] (no dialog).
     * A set [AuthenticatorException.refusal] gives its own text with the values it names
     * (network-on-request M13, T18); otherwise the text of the reason.
     */
    fun message(e: AuthenticatorException): ErrorText? {
        if (e.reason == Reason.UserCancelled) return null
        return when (val refusal = e.refusal) {
            is Refusal.UntrustedBrowser -> ErrorText(R.string.error_untrusted_browser, listOf(refusal.packageName))
            is Refusal.OriginOutsideSite ->
                ErrorText(R.string.error_origin_outside_site, listOf(refusal.host, refusal.rpId))
            is Refusal.SeveralSigners -> ErrorText(R.string.error_several_signers, listOf(refusal.packageName))
            is Refusal.AppNotLinked ->
                ErrorText(R.string.error_app_not_linked, listOf(refusal.packageName, refusal.rpId))
            is Refusal.AppListUnavailable -> ErrorText(R.string.error_asset_links_unavailable, listOf(refusal.rpId))
            null -> ErrorText(reasonText(e.reason))
        }
    }

    @StringRes
    private fun reasonText(reason: Reason): Int = when (reason) {
        // Not reached: message(e) returns null for it first.
        Reason.UserCancelled -> R.string.error_internal
        Reason.InvalidRequest -> R.string.error_invalid_request
        Reason.UnsupportedAlgorithm -> R.string.error_unsupported_algorithm
        Reason.CredentialExcluded -> R.string.error_credential_excluded
        // The safety net where no app or site can be named (network-on-request M13).
        Reason.CallerNotVerified, Reason.OriginMismatch -> R.string.error_caller_not_verified
        // Every AssetLinksUnavailable throw carries AppListUnavailable; none without it exists.
        Reason.AssetLinksUnavailable -> R.string.error_internal
        Reason.NoScreenLock -> R.string.error_no_screen_lock
        Reason.NotAllowed -> R.string.error_not_allowed
        // Caught by CreatePasskeyActivity for its second prompt (strongbox-self-test T8); never shown otherwise.
        Reason.StrongBoxFallback -> R.string.error_internal
        // The activities prompt again once and turn a second prune into Internal (app-check-on-use §5.2); a safety net.
        Reason.OperationExpired -> R.string.error_internal
        Reason.KeyInvalidated -> R.string.error_key_invalidated
        Reason.SoftwareKeyRefused -> R.string.error_software_key_refused
        Reason.KeyGenerationFailed -> R.string.error_key_generation_failed
        Reason.CredentialNotFound -> R.string.error_credential_not_found
        Reason.WelcomeNotAccepted -> R.string.error_welcome_not_accepted
        Reason.TeeUnavailable -> R.string.error_tee_unavailable
        Reason.Internal -> R.string.error_internal
    }

    /** Logs [e] at the level from §12.4. Messages never contain secrets or user data. */
    fun log(component: String, e: AuthenticatorException) {
        val msg = "$component: ${e.reason}: ${e.message}"
        when (e.reason) {
            Reason.UserCancelled -> Log.d(TAG, msg)
            Reason.UnsupportedAlgorithm, Reason.CredentialExcluded, Reason.NoScreenLock, Reason.NotAllowed,
            Reason.WelcomeNotAccepted -> Log.i(TAG, msg)
            Reason.SoftwareKeyRefused, Reason.KeyGenerationFailed -> Log.e(TAG, msg)
            Reason.Internal, Reason.StrongBoxFallback -> Log.e(TAG, msg, e)
            else -> Log.w(TAG, msg)
        }
    }
}
