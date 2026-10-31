package net.keltsch.keltkey.totp

/** Result of [Base32.decode]. */
sealed interface Base32Result {
    /** The decoded bytes; the caller owns them and must zero them. */
    class Ok(val bytes: ByteArray) : Base32Result

    /** A character outside `A–Z2–7`, space, `-` and trailing `=`. */
    data object BadCharacter : Base32Result

    /** A number of significant characters that is 1, 3 or 6 modulo 8. */
    data object BadLength : Base32Result
}

/**
 * RFC 4648 Base32 (totp-codes §6.1): case-insensitive `A–Z2–7`, spaces and `-` skipped (typed
 * input), trailing `=` allowed, leftover bits dropped. Works on an index range, so the secret never
 * becomes a `String` of its own. It decodes straight into the result array, so there is no
 * intermediate buffer to zero; at most 12 bits of the secret pass through a local `Int`.
 */
object Base32 {

    fun decode(text: CharSequence, start: Int = 0, end: Int = text.length): Base32Result {
        var significant = 0
        var padding = false
        for (i in start until end) {
            val c = text[i]
            when {
                c == ' ' || c == '-' -> Unit
                c == '=' -> padding = true
                padding -> return Base32Result.BadCharacter
                value(c) < 0 -> return Base32Result.BadCharacter
                else -> significant++
            }
        }
        when (significant % 8) {
            1, 3, 6 -> return Base32Result.BadLength
        }
        val out = ByteArray(significant * 5 / 8)
        var buffer = 0
        var bits = 0
        var n = 0
        for (i in start until end) {
            val v = value(text[i])
            if (v < 0) continue
            buffer = (buffer shl 5) or v
            bits += 5
            if (bits >= 8) {
                bits -= 8
                out[n++] = (buffer shr bits).toByte()
                buffer = buffer and ((1 shl bits) - 1)
            }
        }
        return Base32Result.Ok(out)
    }

    private fun value(c: Char): Int = when (c) {
        in 'A'..'Z' -> c - 'A'
        in 'a'..'z' -> c - 'a'
        in '2'..'7' -> c - '2' + 26
        else -> -1
    }
}
