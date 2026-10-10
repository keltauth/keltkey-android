package net.keltsch.keltkey.webauthn.json

/**
 * Parsed `PublicKeyCredentialRequestOptions` (design §7). [rpId] is raw-validated or null; it is
 * resolved and verified only by `CallerVerifier`.
 */
class RequestOptions(
    val challenge: ByteArray,
    val rpId: String?,
    val allowCredentialIds: Set<String>,
) {
    companion object {
        fun parse(json: String): RequestOptions {
            val root = JsonInput.parseObject(json)
            val challenge = JsonInput.requiredBase64(root, "challenge", 1..1024)
            val rpId = JsonInput.optString(root, "rpId")?.let(RpIdValidator::validate)
            val allow = JsonInput.canonicalIds(root, "allowCredentials")
            return RequestOptions(challenge, rpId, allow)
        }
    }
}
