package net.keltsch.keltkey.webauthn.json

import net.keltsch.keltkey.authenticator.AuthenticatorException
import net.keltsch.keltkey.authenticator.invalidRequest
import net.keltsch.keltkey.webauthn.WebAuthn
import org.json.JSONObject

/** Attestation conveyance preference requested by the RP. */
enum class AttestationPreference {
    NONE, INDIRECT, DIRECT, ENTERPRISE;

    /** true → try android-key (falls back to none); false → none, and no attestation challenge on the key. */
    val requestsAttestation: Boolean get() = this != NONE
}

/** Whether `attestation` is a member of the request JSON; an explicit JSON null counts as PRESENT. */
enum class AttestationPresence { PRESENT, ABSENT }

/**
 * Parsed `PublicKeyCredentialCreationOptions` (design §7). [rpId] is the raw, validated value or
 * null; it is resolved and verified only by `CallerVerifier`.
 */
class CreationOptions(
    val challenge: ByteArray,
    val rpId: String?,
    /** rp.name, or null when absent (the caller falls back to the verified rpId). */
    val rpName: String?,
    val userId: ByteArray,
    val userName: String,
    val userDisplayName: String,
    val excludeCredentialIds: Set<String>,
    /**
     * The RP's attestation conveyance preference; [AttestationPreference.requestsAttestation] decides
     * whether android-key is attempted. An absent member and `"none"` both parse to
     * [AttestationPreference.NONE]; use [attestationPresence] to tell them apart.
     */
    val requestedAttestation: AttestationPreference,
    /** true when `extensions.credProps` is JSON `true`. */
    val credPropsRequested: Boolean,
    /** Whether the `attestation` member was there at all; the unreadable-preference signal. */
    val attestationPresence: AttestationPresence,
    /**
     * Diagnostics only, never used in a decision: the JSON-quoted cleaned string, or the cleaned
     * JSON text of a non-string; null when absent. PRESENT implies this is non-null.
     */
    val attestationLiteral: String?,
) {
    companion object {
        fun parse(json: String): CreationOptions {
            val root = JsonInput.parseObject(json)

            // Algorithm check first, so an unsupported request gets NotSupportedError.
            JsonInput.optArray(root, "pubKeyCredParams")?.let { params ->
                val hasEs256 = (0 until params.length()).any { i ->
                    val p = params.opt(i) as? JSONObject
                    p != null && p.opt("type") == "public-key" &&
                        p.optLong("alg", Long.MIN_VALUE) == WebAuthn.COSE_ALG_ES256.toLong()
                }
                if (params.length() > 0 && !hasEs256) {
                    throw AuthenticatorException(
                        AuthenticatorException.Reason.UnsupportedAlgorithm,
                        "ES256 not in pubKeyCredParams",
                    )
                }
            }

            val challenge = JsonInput.requiredBase64(root, "challenge", 1..1024)
            val rp = root.opt("rp") as? JSONObject ?: invalidRequest("rp missing or not an object")
            val rpId = JsonInput.optString(rp, "id")?.let(RpIdValidator::validate)
            val rpName = JsonInput.optString(rp, "name")?.let(JsonInput::clean)

            val user = root.opt("user") as? JSONObject ?: invalidRequest("user missing or not an object")
            val userId = JsonInput.requiredBase64(user, "id", 1..64)
            if (!user.has("name")) invalidRequest("user.name missing")
            val userName = JsonInput.clean(JsonInput.optString(user, "name") ?: "")
            val displayName = JsonInput.clean(JsonInput.optString(user, "displayName") ?: "")

            val exclude = JsonInput.canonicalIds(root, "excludeCredentials")
            val attestation = when (root.opt("attestation") as? String) {
                "indirect" -> AttestationPreference.INDIRECT
                "direct" -> AttestationPreference.DIRECT
                "enterprise" -> AttestationPreference.ENTERPRISE
                else -> AttestationPreference.NONE
            }
            // Absence is legal and is the unreadable-preference signal, so this never fails the parse.
            val presence =
                if (root.has("attestation")) AttestationPresence.PRESENT else AttestationPresence.ABSENT
            val literal = when (val raw = root.opt("attestation")) {
                null -> null // the member is absent
                is String -> JSONObject.quote(JsonInput.clean(raw))
                else -> JsonInput.clean(raw.toString()) // 42, {}, or JSONObject.NULL → "null"
            }
            // Lenient: an extension KeltKey does not otherwise process must never fail a registration.
            val credPropsRequested = (root.opt("extensions") as? JSONObject)?.opt("credProps") == true
            return CreationOptions(
                challenge, rpId, rpName, userId, userName, displayName, exclude, attestation, credPropsRequested,
                presence, literal,
            )
        }

        /**
         * Query-phase helper: returns the validated `rp.id` or null when absent.
         * Throws InvalidRequest when the JSON or the value is malformed.
         */
        fun peekRpId(json: String): String? {
            val rp = JsonInput.parseObject(json).opt("rp") as? JSONObject ?: return null
            return JsonInput.optString(rp, "id")?.let(RpIdValidator::validate)
        }
    }
}
