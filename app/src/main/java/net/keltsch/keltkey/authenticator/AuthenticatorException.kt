package net.keltsch.keltkey.authenticator

/**
 * The single failure type of the authenticator. [reason] decides the Credential Manager
 * exception and the user-facing text (design §12.4). [message] must never contain secrets,
 * challenges, user handles or user names.
 */
class AuthenticatorException(
    val reason: Reason,
    message: String,
    cause: Throwable? = null,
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
        StrongBoxRetry,
        KeyInvalidated,
        SoftwareKeyRefused,
        KeyGenerationFailed,
        CredentialNotFound,
        WelcomeNotAccepted,
        Internal,
    }
}

internal fun invalidRequest(message: String, cause: Throwable? = null): Nothing =
    throw AuthenticatorException(AuthenticatorException.Reason.InvalidRequest, message, cause)
