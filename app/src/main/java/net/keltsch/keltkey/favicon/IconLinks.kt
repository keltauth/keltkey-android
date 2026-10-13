package net.keltsch.keltkey.favicon

import java.net.URI

/**
 * Icon links from a page's HTML (favicon-display-name D10 step 2, T8, design §6.6). No HTML parser
 * dependency on purpose: comments and `<link>` tags are found with linear `indexOf` scans, attributes
 * with a regex. `<base href>` and web app manifests are not honoured.
 */
internal object IconLinks {
    private val ATTR = Regex("""([^\s"'=<>/]+)(?:\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+)))?""")
    private val ENTITY = Regex("&(amp|quot|#39|#x27|apos|lt|gt);")
    private val ASCII_WS = Regex("[\\t\\n\\u000C\\r ]+")
    private val SIZE = Regex("(\\d{1,5})[xX](\\d{1,5})")
    private const val ASCII_WS_CHARS = "\t\n\u000C\r "

    private class Candidate(val uri: URI, val size: Int?)

    /** The ranked, de-duplicated icon URLs, all passing [UrlPolicy.allowed]. No cap: the fetcher applies it. */
    fun extract(html: String, base: URI): List<URI> {
        val candidates = linkTags(stripComments(html)).mapNotNull { candidate(it, base) }
        val ranked = candidates.sortedWith(
            compareBy<Candidate>({ group(it.size) }, { rankKey(it.size) }),
        )
        return ranked.map { it.uri }.distinctBy { it.toString() }
    }

    /**
     * Removes `<!-- … -->` (the first `-->` after the opener closes it). An unterminated `<!--` makes
     * the rest of the input a comment, which is dropped. Linear: each scan resumes past the last match.
     */
    private fun stripComments(html: String): String {
        val out = StringBuilder(html.length)
        var from = 0
        while (true) {
            val open = html.indexOf("<!--", from)
            if (open < 0) return out.append(html, from, html.length).toString()
            out.append(html, from, open)
            val close = html.indexOf("-->", open + 4)
            if (close < 0) return out.toString()
            from = close + 3
        }
    }

    /**
     * Each `<link` (ASCII case-insensitive, not followed by a word character) up to and including the
     * next `>`. A tag with no closing `>` ends the scan, as nothing after it can close a tag. Linear.
     */
    private fun linkTags(html: String): List<String> {
        val tags = ArrayList<String>()
        var from = 0
        while (true) {
            val lt = html.indexOf('<', from)
            if (lt < 0) return tags
            if (!isLinkOpener(html, lt)) {
                from = lt + 1
                continue
            }
            val gt = html.indexOf('>', lt + "<link".length)
            if (gt < 0) return tags
            tags += html.substring(lt, gt + 1)
            from = gt + 1
        }
    }

    /** `<link` at [at], ASCII case-insensitive, followed by the end or a non-word character (`\b`). */
    private fun isLinkOpener(s: String, at: Int): Boolean {
        val end = at + "<link".length
        if (end > s.length) return false
        for (k in 0 until 4) {
            val c = s[at + 1 + k]
            if ((if (c in 'A'..'Z') c + ('a' - 'A') else c) != "link"[k]) return false
        }
        return end == s.length || !(s[end].isLetterOrDigit() || s[end] == '_')
    }

    private fun candidate(tag: String, base: URI): Candidate? {
        val attrs = attributes(tag.substring("<link".length, tag.length - 1))
        val rel = attrs["rel"] ?: return null
        if ("icon" !in rel.split(ASCII_WS).map { it.lowercase() }) return null
        val href = decodeEntities(attrs["href"] ?: return null).trim { it in ASCII_WS_CHARS }
        if (href.isEmpty()) return null
        if (attrs["type"]?.trim()?.lowercase() == "image/svg+xml") return null
        val uri = UrlPolicy.resolve(base, href) ?: return null
        if (uri.path?.endsWith(".svg", ignoreCase = true) == true) return null
        if (!UrlPolicy.allowed(uri)) return null
        return Candidate(uri, declaredSize(attrs["sizes"]))
    }

    /** Lower-case names; the first occurrence of a name wins. */
    private fun attributes(body: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (m in ATTR.findAll(body)) {
            val name = m.groupValues[1].lowercase()
            if (name in out) continue
            val g = m.groups
            out[name] = g[2]?.value ?: g[3]?.value ?: g[4]?.value ?: ""
        }
        return out
    }

    /** One pass, so `&amp;amp;` → `&amp;` (no double decode). */
    private fun decodeEntities(s: String): String = ENTITY.replace(s) {
        when (it.groupValues[1]) {
            "amp" -> "&"
            "quot" -> "\""
            "lt" -> "<"
            "gt" -> ">"
            else -> "'" // #39, #x27, apos
        }
    }

    /** The largest max(w, h) of the whole-token WxH entries, or null (unknown). */
    private fun declaredSize(sizes: String?): Int? =
        sizes?.split(ASCII_WS)
            ?.mapNotNull { SIZE.matchEntire(it) }
            ?.maxOfOrNull { maxOf(it.groupValues[1].toInt(), it.groupValues[2].toInt()) }

    /** 0: known ≥ 128; 1: unknown; 2: known < 128. */
    private fun group(size: Int?): Int = when {
        size == null -> 1
        size >= 128 -> 0
        else -> 2
    }

    /** Ascending in group 0, document order in group 1 (stable sort), descending in group 2. */
    private fun rankKey(size: Int?): Int = when {
        size == null -> 0
        size >= 128 -> size
        else -> -size
    }
}
