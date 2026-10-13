package net.keltsch.keltkey.data

/** Longest user-entered display name, in String.length (UTF-16) units (favicon-display-name D8). */
const val MAX_DISPLAY_NAME = 64

/** Result of checking the editor's input against [DisplayNameRules]. */
sealed interface DisplayNameCheck {
    /** Trimmed input is empty: the confirm button reads "Default" and stores the computed name. */
    data object UseDefault : DisplayNameCheck

    /** The trimmed name, ready to store. */
    data class Valid(val name: String) : DisplayNameCheck

    data class TooLong(val length: Int) : DisplayNameCheck

    data object ForbiddenCharacter : DisplayNameCheck
}

/**
 * The editor's rules (favicon-display-name D8). Deliberately separate from NormalizedName's
 * registration-time rules: do not "align" them (D2, D8 note).
 */
object DisplayNameRules {
    private val CANDIDATES = Regex("[\\p{Cc}\\p{Cf}\\u2028\\u2029]") // same idiom as NormalizedName
    private val ALLOWED_JOINERS = setOf("\u200C", "\u200D") // ZWNJ, ZWJ (5.b (ii))

    fun check(input: String): DisplayNameCheck {
        val name = input.trim() // Kotlin Unicode trim, Char.isWhitespace (T12)
        if (name.isEmpty()) return DisplayNameCheck.UseDefault
        if (CANDIDATES.findAll(name).any { it.value !in ALLOWED_JOINERS }) return DisplayNameCheck.ForbiddenCharacter
        if (name.length > MAX_DISPLAY_NAME) return DisplayNameCheck.TooLong(name.length)
        return DisplayNameCheck.Valid(name)
    }

    /** The value to store, or null if invalid. Empty → the Default, normalizedName(rpId, rpName). */
    fun resolve(input: String, rpId: String, rpName: String): String? = when (val c = check(input)) {
        DisplayNameCheck.UseDefault -> normalizedName(rpId, rpName)
        is DisplayNameCheck.Valid -> c.name
        else -> null
    }
}
