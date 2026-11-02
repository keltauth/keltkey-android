package net.keltsch.keltkey.totp

import net.keltsch.keltkey.favicon.UrlPolicy
import java.net.IDN
import java.net.URISyntaxException
import java.util.Locale

/** Result of [EntryText.domain] (totp-codes §10.4). */
sealed interface DomainCheck {
    /** The input is blank: the entry has no domain. */
    data object None : DomainCheck

    /** An ASCII host, lowercase, as stored. */
    data class Valid(val host: String) : DomainCheck

    data object Invalid : DomainCheck
}

/** Cleaning of issuer and username, the default name, and the domain rule (totp-codes T25, §6.2, §10.4). */
object EntryText {
    const val MAX_ISSUER = 64
    const val MAX_USER_NAME = 128
    const val MAX_NAME = 64

    private const val MAX_HOST = 253
    private val CANDIDATES = Regex("[\\p{Cc}\\p{Cf}\\u2028\\u2029]") // the set of DisplayNameRules
    private val ALLOWED_JOINERS = setOf("\u200C", "\u200D") // ZWNJ, ZWJ
    private val LABEL = Regex("[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?")

    /**
     * Removes control and formatting characters (except ZWNJ and ZWJ), collapses each run of
     * `Char.isWhitespace` characters to one space, trims, then cuts at [max] UTF-16 units, one unit
     * less if the cut would leave a lone high surrogate.
     */
    fun clean(text: String, max: Int): String {
        val kept = CANDIDATES.replace(text) { if (it.value in ALLOWED_JOINERS) it.value else "" }
        val collapsed = StringBuilder(kept.length)
        var inSpace = false
        for (c in kept) {
            if (c.isWhitespace()) {
                if (!inSpace) collapsed.append(' ')
                inSpace = true
            } else {
                collapsed.append(c)
                inSpace = false
            }
        }
        return cut(collapsed.toString().trim(), max)
    }

    /** The issuer, else the username, cut to [MAX_NAME]; may be empty (shown as *Unnamed code*). */
    fun defaultCodeName(issuer: String, userName: String): String = cut(issuer.ifEmpty { userName }, MAX_NAME)

    /**
     * Blank → [DomainCheck.None]. Otherwise: trim, drop one trailing `.`, IDN to ASCII, lowercase,
     * at most 253 characters, at least two labels of `[a-z0-9-]` (1–63, no `-` at either end), and
     * the favicon fetch's host rule (no IP literal). A scheme, path, port or user part is invalid.
     */
    fun domain(input: String): DomainCheck {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return DomainCheck.None
        val ascii = try {
            IDN.toASCII(trimmed.removeSuffix("."), 0)
        } catch (e: IllegalArgumentException) {
            return DomainCheck.Invalid
        }
        val host = ascii.lowercase(Locale.ROOT)
        if (host.length > MAX_HOST) return DomainCheck.Invalid
        val labels = host.split('.')
        if (labels.size < 2 || !labels.all { LABEL.matches(it) }) return DomainCheck.Invalid
        val allowed = try {
            UrlPolicy.allowed(UrlPolicy.root(host))
        } catch (e: URISyntaxException) {
            false
        }
        return if (allowed) DomainCheck.Valid(host) else DomainCheck.Invalid
    }

    private fun cut(text: String, max: Int): String {
        if (text.length <= max) return text
        val end = if (text[max - 1].isHighSurrogate()) max - 1 else max
        return text.substring(0, end)
    }
}
