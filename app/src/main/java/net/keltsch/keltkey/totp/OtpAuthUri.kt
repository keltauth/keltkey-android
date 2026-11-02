package net.keltsch.keltkey.totp

import net.keltsch.keltkey.data.TotpChannel
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/** A decoded TOTP entry on its way to the hardware import. Issuer and username are cleaned (T25). */
class TotpSource(
    val secret: TotpSecret,
    val issuer: String,
    val userName: String,
    val algorithm: TotpAlgorithm,
    val digits: Int,
    val periodSeconds: Int,
    val channel: TotpChannel,
    /**
     * The FreeOTP `image` parameter (totp-codes M48): an HTTPS address that passes the favicon URL
     * rules, else null. Never fetched without the user's consent, never stored.
     */
    val imageUrl: String? = null,
)

/** Result of [OtpAuthUri.parse]. */
sealed interface ParsedUri {
    class Totp(val source: TotpSource) : ParsedUri

    /** A valid `otpauth://hotp/…` URI; its secret is never decoded (M1). */
    data object Hotp : ParsedUri

    /** [reason] is a fixed English phrase for diagnostics; it never contains a part of the URI. */
    class Invalid(val reason: String) : ParsedUri
}

/**
 * Parser of `otpauth://` key URIs (totp-codes §6.2). The secret is Base32-decoded straight from the
 * URI's index range (or, if it contains `%`, from a `CharArray` that is zeroed afterwards), and only
 * after every other parameter was found valid, so a refused URI leaves no decoded secret behind.
 */
object OtpAuthUri {
    const val MIN_SECRET_BYTES = 8
    const val MAX_SECRET_BYTES = 64
    const val MIN_PERIOD = 10
    const val MAX_PERIOD = 300
    const val DEFAULT_PERIOD = 30
    const val DEFAULT_DIGITS = 6

    private const val SCHEME = "otpauth://"

    /** [text] must start with `otpauth://` (case-insensitive); the result's channel is [channel]. */
    fun parse(text: String, channel: TotpChannel): ParsedUri {
        if (!text.startsWith(SCHEME, ignoreCase = true)) return ParsedUri.Invalid("not otpauth")
        val typeEnd = text.indexOf('/', SCHEME.length)
        if (typeEnd < 0) return ParsedUri.Invalid("no type")
        val type = text.substring(SCHEME.length, typeEnd)
        when {
            type.equals("hotp", ignoreCase = true) -> return ParsedUri.Hotp
            !type.equals("totp", ignoreCase = true) -> return ParsedUri.Invalid("type")
        }
        val queryStart = text.indexOf('?', typeEnd).let { if (it < 0) text.length else it }
        val label = percentDecode(text, typeEnd + 1, queryStart, plusIsSpace = false)
            ?: return ParsedUri.Invalid("label")
        val colon = label.indexOf(':')
        val labelIssuer = if (colon < 0) "" else label.substring(0, colon)
        val labelUser = if (colon < 0) label else label.substring(colon + 1)

        val params = parameters(text, queryStart + 1)
        val secretRange = params["secret"] ?: return ParsedUri.Invalid("no secret")
        val issuerParam = params["issuer"]?.let {
            percentDecode(text, it.first, it.last + 1, plusIsSpace = true) ?: return ParsedUri.Invalid("issuer")
        }
        val algorithm = when (val a = params["algorithm"]?.let { text.substring(it) }) {
            null -> TotpAlgorithm.SHA1
            else -> TotpAlgorithm.entries.firstOrNull { it.name.equals(a, ignoreCase = true) }
                ?: return ParsedUri.Invalid("algorithm")
        }
        val digits = when (val d = params["digits"]?.let { text.substring(it) }) {
            null -> DEFAULT_DIGITS
            "6" -> 6
            "7" -> 7
            "8" -> 8
            else -> return ParsedUri.Invalid("digits")
        }
        val period = when (val p = params["period"]?.let { text.substring(it) }) {
            null -> DEFAULT_PERIOD
            else -> p.toIntOrNull()?.takeIf { it in MIN_PERIOD..MAX_PERIOD } ?: return ParsedUri.Invalid("period")
        }
        val issuer = EntryText.clean(issuerParam ?: "", EntryText.MAX_ISSUER)
            .ifEmpty { EntryText.clean(labelIssuer, EntryText.MAX_ISSUER) }
        val userName = EntryText.clean(labelUser, EntryText.MAX_USER_NAME)
        // An unusable image address is ignored, never a reason to refuse the code (M48).
        val imageUrl = params["image"]?.let { percentDecode(text, it.first, it.last + 1, plusIsSpace = false) }
            ?.trim()?.let(::imageAddress)

        val bytes = decodeSecret(text, secretRange.first, secretRange.last + 1) ?: return ParsedUri.Invalid("secret")
        if (bytes.size !in MIN_SECRET_BYTES..MAX_SECRET_BYTES) {
            bytes.fill(0)
            return ParsedUri.Invalid("secret length")
        }
        return ParsedUri.Totp(
            TotpSource(TotpSecret(bytes, algorithm), issuer, userName, algorithm, digits, period, channel, imageUrl),
        )
    }

    /** At most this long; a longer `image` value is ignored. */
    const val MAX_IMAGE_URL = 2048

    /** [value] if it is an address the favicon fetcher may open (HTTPS, a DNS host, §10.4), else null. */
    internal fun imageAddress(value: String): String? {
        if (value.isEmpty() || value.length > MAX_IMAGE_URL) return null
        val uri = try {
            java.net.URI(value)
        } catch (e: java.net.URISyntaxException) {
            return null
        }
        return if (net.keltsch.keltkey.favicon.UrlPolicy.allowed(uri)) uri.toString() else null
    }

    /** First occurrence of each parameter name, as the index range of its raw value. */
    private fun parameters(text: String, start: Int): Map<String, IntRange> {
        val result = HashMap<String, IntRange>()
        var i = start
        while (i < text.length) {
            val end = text.indexOf('&', i).let { if (it < 0) text.length else it }
            val eq = text.indexOf('=', i)
            if (eq in i until end) {
                result.putIfAbsent(text.substring(i, eq), eq + 1 until end)
            }
            i = end + 1
        }
        return result
    }

    private fun decodeSecret(text: String, start: Int, end: Int): ByteArray? {
        if (text.indexOf('%', start).let { it < 0 || it >= end }) {
            return (Base32.decode(text, start, end) as? Base32Result.Ok)?.bytes
        }
        val chars = CharArray(end - start)
        try {
            var n = 0
            var i = start
            while (i < end) {
                if (text[i] == '%') {
                    val b = hexByte(text, i + 1, end) ?: return null
                    chars[n++] = b.toChar()
                    i += 3
                } else {
                    chars[n++] = text[i++]
                }
            }
            return (Base32.decode(CharBuffer.wrap(chars), 0, n) as? Base32Result.Ok)?.bytes
        } finally {
            chars.fill('\u0000')
        }
    }

    /** UTF-8 percent-decoding; `null` on a bad `%` sequence or invalid UTF-8. */
    private fun percentDecode(text: String, start: Int, end: Int, plusIsSpace: Boolean): String? {
        val out = ByteArrayOutputStream(end - start)
        var i = start
        while (i < end) {
            val c = text[i]
            when {
                c == '%' -> {
                    out.write(hexByte(text, i + 1, end) ?: return null)
                    i += 3
                }
                c == '+' && plusIsSpace -> {
                    out.write(' '.code)
                    i++
                }
                else -> {
                    val chunkEnd = (i until end).firstOrNull { text[it] == '%' || (plusIsSpace && text[it] == '+') } ?: end
                    out.write(text.substring(i, chunkEnd).toByteArray(Charsets.UTF_8))
                    i = chunkEnd
                }
            }
        }
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(out.toByteArray()))
                .toString()
        } catch (e: CharacterCodingException) {
            null
        }
    }

    /** The byte of the two hex digits at [i], or `null`. */
    internal fun hexByte(text: CharSequence, i: Int, end: Int): Int? {
        if (i + 2 > end) return null
        val hi = Character.digit(text[i], 16)
        val lo = Character.digit(text[i + 1], 16)
        return if (hi < 0 || lo < 0) null else (hi shl 4) or lo
    }
}
