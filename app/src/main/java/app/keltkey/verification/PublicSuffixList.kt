package app.keltkey.verification

import java.net.IDN
import java.util.Locale

/**
 * The [Public Suffix List](https://publicsuffix.org/list/public_suffix_list.dat), its ICANN and private
 * sections, from the pinned copy in `res/raw/public_suffix_list.dat` (see TECHNICAL.md, *Updating the Public
 * Suffix List*). Matching follows the list's formal algorithm
 * (https://github.com/publicsuffix/list/wiki/Format#formal-algorithm): normal rules, wildcard `*.` rules,
 * exception `!` rules and the implicit rule `*`. [read] returns the list's text; it is called once, at the
 * first [isPublicSuffix], so the list is parsed once per instance and never on construction.
 *
 * Rules are compared in their ASCII form: every label is converted with [IDN.toASCII] and lower-cased, so
 * `公司.cn` matches the A-labels `xn--55qx5d.cn` that [app.keltkey.webauthn.json.RpIdValidator] accepts.
 */
class PublicSuffixList(private val read: () -> String) {
    private class Rules(val rules: Set<String>, val exceptions: Set<String>, val skipped: List<String>)

    private val parsed by lazy { parseRules(read()) }

    /** The rule lines that could not be read and are therefore ignored; empty for a sound list. */
    internal val skippedRules: List<String> get() = parsed.skipped

    /** Whether [domain], a lower-case ASCII DNS name as `RpIdValidator` returns it, is a public suffix. */
    fun isPublicSuffix(domain: String): Boolean {
        val name = domain.lowercase(Locale.ROOT)
        val rules = parsed
        // An exception rule always prevails; the public suffix is then shorter than the name.
        var suffix: String? = name
        while (suffix != null) {
            if (suffix in rules.exceptions) return false
            suffix = suffix.substringAfter('.', "").ifEmpty { null }
        }
        val parent = name.substringAfter('.', "")
        if (parent.isEmpty()) return true // the implicit rule "*"
        return name in rules.rules || "*.$parent" in rules.rules
    }

    private fun parseRules(text: String): Rules {
        val rules = HashSet<String>()
        val exceptions = HashSet<String>()
        val skipped = ArrayList<String>()
        for (line in text.lineSequence()) {
            val rule = line.trim().substringBefore(' ').substringBefore('\t')
            if (rule.isEmpty() || rule.startsWith("//")) continue
            val exception = rule.startsWith("!")
            val labels = rule.removePrefix("!").split('.')
            // A wildcard is supported only as the whole leftmost label of a normal rule.
            val wildcards = labels.indices.filter { "*" in labels[it] }
            val readable = wildcards.isEmpty() || (!exception && wildcards == listOf(0) && labels[0] == "*")
            val ascii = if (readable) toAscii(labels) else null
            when {
                ascii == null -> skipped += rule
                exception -> exceptions += ascii
                else -> rules += ascii
            }
        }
        return Rules(rules, exceptions, skipped)
    }

    private fun toAscii(labels: List<String>): String? = try {
        labels.joinToString(".") { label ->
            if (label == "*") label else IDN.toASCII(label, IDN.ALLOW_UNASSIGNED).lowercase(Locale.ROOT)
                .also { require(it.isNotEmpty()) }
        }
    } catch (e: IllegalArgumentException) {
        null
    }
}
