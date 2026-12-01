package app.keltkey.authenticator

/**
 * The single failure type of the authenticator. [reason] decides the Credential Manager
 * exception and the user-facing text (design §12.4). [message] must never contain secrets,
 * challenges, user handles or user names.
 */
class AuthenticatorException(
    val reason: Reason,
    message: String,
    cause: Throwable? = null,
    /** What the error dialog names (network-on-request T18); null where nothing can be named. */
    val refusal: Refusal? = null,
) : Exception(message, cause) {

    enum class Reason {
        UserCancelled,
        InvalidRequest,
        UnsupportedAlgorithm,
        CredentialExcluded,
        CallerNotVerified,
        OriginMismatch,
        AssetLinksUnavailable,
        NoScreenLock,
        NotAllowed,
        StrongBoxFallback,
        KeyInvalidated,
        SoftwareKeyRefused,
        KeyGenerationFailed,
        CredentialNotFound,
        WelcomeNotAccepted,
        /**
         * keystore2 pruned the authorised operation (`ERROR_KEY_OPERATION_EXPIRED`); the activity prompts once more
         * with a new operation (app-check-on-use T6).
         */
        OperationExpired,
        /** The TEE gate is closed: a TEE test failed in this process (tee-hardware-gate M5, T9). */
        TeeUnavailable,
        Internal,
    }
}

/**
 * A caller refusal with the values its error text names (network-on-request M13). Each class belongs to
 * the one [AuthenticatorException.Reason] named beside it; the throw site of the failed check sets it.
 */
sealed interface Refusal {
    /** With [AuthenticatorException.Reason.CallerNotVerified]. */
    class UntrustedBrowser(val packageName: String) : Refusal

    /** With [AuthenticatorException.Reason.CallerNotVerified]. */
    class SeveralSigners(val packageName: String) : Refusal

    /** With [AuthenticatorException.Reason.OriginMismatch]. */
    class OriginOutsideSite(val host: String, val rpId: String) : Refusal

    /** With [AuthenticatorException.Reason.CallerNotVerified]. */
    class AppNotLinked(val packageName: String, val rpId: String) : Refusal

    /** With [AuthenticatorException.Reason.AssetLinksUnavailable]. */
    class AppListUnavailable(val rpId: String) : Refusal
}

internal fun invalidRequest(message: String, cause: Throwable? = null): Nothing =
    throw AuthenticatorException(AuthenticatorException.Reason.InvalidRequest, message, cause)
