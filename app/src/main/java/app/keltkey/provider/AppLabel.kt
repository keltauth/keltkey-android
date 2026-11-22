package app.keltkey.provider

private const val MAX_CODE_POINTS = 60

/**
 * Makes an app label, untrusted text chosen by the app, safe to show (network-on-request §5.5): control,
 * format and line or paragraph separator characters become spaces, whitespace runs collapse to one space,
 * the result is trimmed and cut after 60 code points with "…". Empty or null gives [fallback].
 */
fun sanitizeAppLabel(raw: CharSequence?, fallback: String): String {
    if (raw == null) return fallback
    val replaced = StringBuilder()
    var i = 0
    val text = raw.toString()
    while (i < text.length) {
        val cp = text.codePointAt(i)
        when (Character.getType(cp)) {
            Character.CONTROL.toInt(), Character.FORMAT.toInt(),
            Character.LINE_SEPARATOR.toInt(), Character.PARAGRAPH_SEPARATOR.toInt() -> replaced.append(' ')
            else -> replaced.appendCodePoint(cp)
        }
        i += Character.charCount(cp)
    }
    val collapsed = replaced.toString().replace(WHITESPACE, " ").trim()
    if (collapsed.isEmpty()) return fallback
    if (collapsed.codePointCount(0, collapsed.length) <= MAX_CODE_POINTS) return collapsed
    val end = collapsed.offsetByCodePoints(0, MAX_CODE_POINTS)
    return collapsed.substring(0, end).trimEnd() + "…"
}

private val WHITESPACE = Regex("\\s+")
