package net.keltsch.keltkey.totp

/**
 * The failure type of TOTP key handling (totp-codes §5.2), separate from `AuthenticatorException`
 * so that the provider's error mapping stays untouched. [message] never contains the secret, a
 * code, the issuer or the username; aliases appear as their first 11 characters at most.
 */
class TotpKeyException(
    val reason: Reason,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {

    enum class Reason {
        /** The key landed in software (or its authentication is not enforced by secure hardware). */
        SOFTWARE,

        /** The StrongBox import failed or did not land in StrongBox; the TEE import goes on. */
        STRONGBOX_FAILED,

        /** The TEE import failed. */
        IMPORT_FAILED,

        /** The key is gone (for example after the screen lock was removed). */
        KEY_MISSING,

        INTERNAL,

        /** The Welcome page has not been accepted (M26). */
        WELCOME_NOT_ACCEPTED,
    }
}
