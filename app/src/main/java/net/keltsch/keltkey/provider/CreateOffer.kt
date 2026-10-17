package net.keltsch.keltkey.provider

/** What the create query answers (welcome-gate-info-page T2). Pure, JVM-tested. */
enum class CreateOffer { ENTRY, NOT_PASSKEY, MALFORMED, NOT_ACCEPTED }

fun createOffer(isPasskeyRequest: Boolean, wellFormed: Boolean, welcomeAccepted: Boolean): CreateOffer = when {
    !isPasskeyRequest -> CreateOffer.NOT_PASSKEY
    !wellFormed -> CreateOffer.MALFORMED
    !welcomeAccepted -> CreateOffer.NOT_ACCEPTED
    else -> CreateOffer.ENTRY
}
