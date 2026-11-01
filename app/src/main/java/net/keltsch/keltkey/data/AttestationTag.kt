package net.keltsch.keltkey.data

/**
 * What a registration actually returned, stored with the passkey (design §8.1).
 *
 * Stored by name in `credentials.attestation`; never rename. Display strings live only in
 * strings.xml and are never stored, so the stored values stay free of punctuation and spaces.
 */
enum class AttestationTag {
    /**
     * An `android-key` statement was returned, and KeltKey has reason to believe it reaches the RP:
     * an app caller forwards the response verbatim.
     */
    ANDROID_KEY,

    /** `none` was returned: not requested, a fallback, or the attestation setting was off. */
    NONE,

    /**
     * An `android-key` statement was created and handed to a WebAuthn client: the remote browser
     * over hybrid, or a local privileged browser. Delivery to the site is unknown.
     */
    ANDROID_KEY_VIA_CLIENT,
}

/** Whether a passkey was registered with an attestation statement — the rule for the `verified` icon after its name (R2.3, totp-codes M43). */
val AttestationTag.isAttested: Boolean
    get() = when (this) {
        AttestationTag.ANDROID_KEY, AttestationTag.ANDROID_KEY_VIA_CLIENT -> true
        AttestationTag.NONE -> false
    }
