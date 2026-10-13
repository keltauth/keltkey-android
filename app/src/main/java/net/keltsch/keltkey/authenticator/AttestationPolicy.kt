package net.keltsch.keltkey.authenticator

import net.keltsch.keltkey.data.AttestationTag
import net.keltsch.keltkey.webauthn.json.AttestationPreference
import net.keltsch.keltkey.webauthn.json.AttestationPresence

/**
 * Who applies the RP's `attestation` preference (design §3). [WEBAUTHN_CLIENT] means KeltKey signs
 * the caller's own clientDataHash, so that caller built the client data and filters the response
 * itself. [APP] forwards KeltKey's response to the site verbatim.
 */
enum class CallerRole {
    APP,
    WEBAUTHN_CLIENT,
    ;

    companion object {
        fun of(isClient: Boolean) = if (isClient) WEBAUTHN_CLIENT else APP
    }
}

/** Why a registration does or does not attempt android-key; [attempts] drives the key challenge. */
enum class AttestationDecision(val attempts: Boolean) {
    /** The user turned attestation off, so nothing is attested. */
    SETTING_OFF(false),

    /** The RP asked for `indirect`, `direct` or `enterprise`. */
    RP_REQUESTED(true),

    /** The `attestation` member is absent and the caller is the WebAuthn client (the QR case). */
    UNREADABLE_PREFERENCE(true),

    /** A readable preference that does not ask for attestation, or an app caller with no preference. */
    NONE_REQUESTED(false),
}

/**
 * The attestation decision and the stored tag (design §5.1). Pure and total: no origin parameter,
 * no Android types, so the whole table is covered by JVM unit tests.
 */
object AttestationPolicy {
    /**
     * The setting gates everything; then a readable preference wins; only an absent member from a
     * WebAuthn client reaches the new case (option B, narrow).
     */
    fun decide(
        preference: AttestationPreference,
        presence: AttestationPresence,
        caller: CallerRole,
        sendAttestation: Boolean,
    ) = when {
        !sendAttestation -> AttestationDecision.SETTING_OFF
        preference.requestsAttestation -> AttestationDecision.RP_REQUESTED
        presence == AttestationPresence.ABSENT && caller == CallerRole.WEBAUTHN_CLIENT ->
            AttestationDecision.UNREADABLE_PREFERENCE
        else -> AttestationDecision.NONE_REQUESTED
    }

    /**
     * The tag follows the caller role, not the decision: a local browser that asked for `direct`
     * still decides what the site receives, so its registration is tagged via-client.
     * [androidKey] is whether the statement actually returned was `android-key`.
     */
    fun tag(caller: CallerRole, androidKey: Boolean) = when {
        !androidKey -> AttestationTag.NONE
        caller == CallerRole.WEBAUTHN_CLIENT -> AttestationTag.ANDROID_KEY_VIA_CLIENT
        else -> AttestationTag.ANDROID_KEY
    }
}
