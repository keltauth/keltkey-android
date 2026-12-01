package app.keltkey.verification

/** The result of caller verification. [rpId] is the ONLY rpId used after verification. */
class VerifiedClient(
    val rpId: String,
    val origin: String,
    val packageName: String,
    val clientDataJson: ByteArray,
    val clientDataHash: ByteArray,
    val isPrivileged: Boolean,
    /**
     * true iff KeltKey signs the caller's own clientDataHash, i.e. the caller is the WebAuthn client
     * (design §3). Such a caller applies the RP's attestation preference itself.
     */
    val callerIsWebAuthnClient: Boolean,
    /**
     * The native caller's signing-certificate SHA-256, checked against the site's app list after the biometric
     * confirmation (app-check-on-use T4, T5); null for a browser.
     */
    val certSha256: ByteArray? = null,
)
