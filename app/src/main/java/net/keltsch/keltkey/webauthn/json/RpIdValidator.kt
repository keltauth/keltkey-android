package net.keltsch.keltkey.webauthn.json

import net.keltsch.keltkey.authenticator.invalidRequest
import java.util.Locale

/**
 * Validates an RP ID (design §7): lower-cased DNS name, 1–253 chars, at least two labels,
 * not an IPv4 literal. Returns the lower-cased value or throws InvalidRequest.
 */
object RpIdValidator {
    private val label = Regex("[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?")
    private val digits = Regex("[0-9]+")

    fun validate(raw: String): String {
        val rpId = raw.lowercase(Locale.ROOT)
        if (rpId.length !in 1..253) invalidRequest("rpId length out of range")
        val labels = rpId.split('.')
        if (labels.size < 2) invalidRequest("rpId must contain a dot")
        if (!labels.all { label.matches(it) }) invalidRequest("rpId is not a valid DNS name")
        if (labels.all { digits.matches(it) }) invalidRequest("rpId must not be an IP address")
        return rpId
    }
}
