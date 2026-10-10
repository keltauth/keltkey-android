package net.keltsch.keltkey.webauthn

import java.security.MessageDigest
import java.util.Locale

/** clientDataJSON in the WebAuthn L3 §5.8.1.1 limited serialisation. */
object ClientDataJson {
    const val TYPE_CREATE = "webauthn.create"
    const val TYPE_GET = "webauthn.get"

    fun build(type: String, challenge: ByteArray, origin: String, androidPackageName: String?): ByteArray {
        val sb = StringBuilder()
        sb.append("{\"type\":").append(ccdString(type))
        sb.append(",\"challenge\":").append(ccdString(Base64Url.encode(challenge)))
        sb.append(",\"origin\":").append(ccdString(origin))
        sb.append(",\"crossOrigin\":false")
        if (androidPackageName != null) sb.append(",\"androidPackageName\":").append(ccdString(androidPackageName))
        sb.append('}')
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    fun hash(clientDataJson: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(clientDataJson)

    /** CCDToString: quotes the string, escaping `"`, `\` and every code point outside 0x20..0x10FFFF as listed. */
    private fun ccdString(s: String): String {
        val sb = StringBuilder("\"")
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            when {
                cp == 0x22 -> sb.append("\\\"")
                cp == 0x5C -> sb.append("\\\\")
                cp == 0x20 || cp == 0x21 || cp in 0x23..0x5B || cp in 0x5D..0x10FFFF -> sb.appendCodePoint(cp)
                else -> sb.append("\\u").append(String.format(Locale.ROOT, "%04x", cp))
            }
            i += Character.charCount(cp)
        }
        return sb.append('"').toString()
    }
}
