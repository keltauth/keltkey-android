package app.keltkey.totp

/*
 * The pure half of a TOTP code (totp-codes §8.3, T7): the HMAC itself is computed in hardware with
 * a `Mac` bound to the prompt; time step, truncation, formatting, expiry and the clipboard's clear
 * time are computed here.
 */

/** RFC 6238 time step of [nowMillis] (wall clock) for a period of [periodSeconds]. */
fun timeStep(nowMillis: Long, periodSeconds: Int): Long = Math.floorDiv(nowMillis / 1000, periodSeconds.toLong())

/** The 8-byte big-endian counter the HMAC is computed over. */
fun counterBytes(step: Long): ByteArray = ByteArray(8) { i -> (step ushr (8 * (7 - i))).toByte() }

/** RFC 4226 §5.3 dynamic truncation of [hmac] to [digits] decimal digits, zero-padded. */
fun truncate(hmac: ByteArray, digits: Int): String {
    val offset = hmac[hmac.size - 1].toInt() and 0x0f
    val binary = ((hmac[offset].toInt() and 0x7f) shl 24) or
        ((hmac[offset + 1].toInt() and 0xff) shl 16) or
        ((hmac[offset + 2].toInt() and 0xff) shl 8) or
        (hmac[offset + 3].toInt() and 0xff)
    var modulus = 1
    repeat(digits) { modulus *= 10 }
    return (binary % modulus).toString().padStart(digits, '0')
}

/** End of the time step [step], in epoch milliseconds. */
fun expiresAt(step: Long, periodSeconds: Int): Long = (step + 1) * periodSeconds * 1000

/** Whole seconds left until [expiresAt], rounded up and never below 0 (strongbox-self-test §8.2). */
fun secondsLeft(expiresAt: Long, nowMillis: Long): Int {
    val millis = expiresAt - nowMillis
    return if (millis <= 0) 0 else ((millis + 999) / 1000).toInt()
}

/** The code in two halves for display: "123 456", "1234 5678". */
fun grouped(code: String): String = code.substring(0, code.length / 2) + " " + code.substring(code.length / 2)

/** When KeltKey clears its clip: one period after the code expired (M17). */
fun clearAt(expiresAt: Long, periodSeconds: Int): Long = expiresAt + periodSeconds * 1000L
