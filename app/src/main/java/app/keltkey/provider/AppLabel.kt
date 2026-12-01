package app.keltkey.provider

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log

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

/**
 * The calling app's sanitized label, else its package name (network-on-request T8, M14). The manifest's
 * only `<queries>` entry, the launcher intent, makes apps with a launcher activity visible; no
 * `QUERY_ALL_PACKAGES`. An app Android still hides (one without a launcher activity) is shown by its
 * package name. The label is chosen by the caller, so it is shown only, never stored or logged.
 */
fun appLabel(context: Context, packageName: String): String {
    val pm = context.packageManager
    val label = try {
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0))
    } catch (e: PackageManager.NameNotFoundException) {
        Log.d(TAG, "AppCheckPrompt: $packageName not visible; showing the package name")
        null
    }
    return sanitizeAppLabel(label, packageName)
}

private const val TAG = "KeltKey"
