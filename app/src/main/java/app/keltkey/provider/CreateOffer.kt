package app.keltkey.provider

/** What the create query answers (welcome-gate-info-page T2; tee-hardware-gate T9). Pure, JVM-tested. */
enum class CreateOffer { ENTRY, NOT_PASSKEY, MALFORMED, TEE_GATE_CLOSED, NOT_ACCEPTED }

fun createOffer(isPasskeyRequest: Boolean, wellFormed: Boolean, teeGateClosed: Boolean, welcomeAccepted: Boolean): CreateOffer = when {
    !isPasskeyRequest -> CreateOffer.NOT_PASSKEY
    !wellFormed -> CreateOffer.MALFORMED
    teeGateClosed -> CreateOffer.TEE_GATE_CLOSED
    !welcomeAccepted -> CreateOffer.NOT_ACCEPTED
    else -> CreateOffer.ENTRY
}
