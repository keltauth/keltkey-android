package net.keltsch.keltkey.webauthn

import java.util.Base64

/** base64url (RFC 4648 §5). Encodes without padding; decodes with or without padding. */
object Base64Url {
    private val encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder = Base64.getUrlDecoder()

    fun encode(bytes: ByteArray): String = encoder.encodeToString(bytes)

    /** @throws IllegalArgumentException on characters outside the URL alphabet (e.g. `+`, `/`) or bad length. */
    fun decode(value: String): ByteArray = decoder.decode(value)
}
