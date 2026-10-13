package net.keltsch.keltkey.data

import java.util.Locale

/** Longest stored rp_name still plausible as a label; longer falls back to the rpId (R3.4). */
private const val MAX_NAME = 64

/**
 * Control (Cc), format (Cf — including the bidi overrides U+202E, U+200F, U+2066–U+2069 and the
 * zero-width U+200B) and the line/paragraph separators are never legitimate label text.
 * Intentionally WIDER than JsonInput.clean's \p{Cc}, which runs at registration: do not "align" them.
 */
private val DISALLOWED = Regex("[\\p{Cc}\\p{Cf}\\u2028\\u2029]")

/**
 * Second-level labels that are public suffixes under a two-letter ccTLD (co.uk, com.au, ac.at, …).
 * A deliberate short list, not a public-suffix list: none is shipped or fetched (R3.4, AC10).
 */
private val SECOND_LEVEL = setOf("co", "com", "org", "net", "gov", "edu", "ac", "gob", "nic")

/** One canonical form for comparison: trimmed, trailing root dot dropped, lower-cased. */
private fun canonicalHost(s: String): String = s.trim().trimEnd('.').lowercase(Locale.ROOT)

/**
 * The display label for a site (R3). The site label computed once at registration and stored as
 * `display_name` (favicon-display-name D2), and the value the name editor's *Default* stores (D8).
 * Never computed live for display, never sent, never used for lookup.
 * Total function — it never throws and returns [rpId] verbatim when nothing better can be derived.
 */
fun normalizedName(rpId: String, rpName: String): String {
    val host = canonicalHost(rpId)
    val name = rpName.trim()
    if (isUsableName(name, host)) return name          // the untouched trimmed name is what is shown
    return registrableDomain(host).ifBlank { host.ifBlank { rpId } }
}

fun CredentialEntity.normalizedName(): String = normalizedName(rpId, rpName)

private fun isUsableName(name: String, host: String): Boolean =
    name.isNotEmpty() &&
        name.length <= MAX_NAME &&
        !DISALLOWED.containsMatchIn(name) &&
        canonicalHost(name) != host                    // not just equals(host, ignoreCase = true)

/**
 * Drops subdomain labels, keeping two labels, or three under a known ccTLD second level.
 * Also step 3 of the favicon fetch (favicon-display-name D10).
 */
internal fun registrableDomain(host: String): String {
    val labels = host.split('.').filter { it.isNotEmpty() }
    if (labels.size < 3) return labels.joinToString(".")
    val keep = if (labels.last().length == 2 && labels[labels.size - 2] in SECOND_LEVEL) 3 else 2
    return labels.takeLast(keep).joinToString(".")
}
