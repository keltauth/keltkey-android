package net.keltsch.keltkey.data

import java.security.MessageDigest
import java.util.Locale

/** One acceptance of the Welcome condition (store-accepted-condition-text M1). */
data class Acceptance(val acceptedAt: Long, val acceptedText: String, val acceptedReferenceHash: String)

/** Where the record is kept; one implementation over SharedPreferences in AppSettings, a map in tests. */
interface AcceptanceStorage {
    /** A consistent copy of every stored value (SharedPreferences.getAll). */
    fun snapshot(): Map<String, *>

    /** Replaces all three values in one atomic write; false if it was not persisted. */
    fun write(acceptance: Acceptance): Boolean
}

const val KEY_ACCEPTED_AT = "welcome_accepted_at"
const val KEY_ACCEPTED_TEXT = "welcome_accepted_text"
const val KEY_ACCEPTED_REFERENCE_HASH = "welcome_accepted_reference_hash"

private val REFERENCE_HASH = Regex("^[0-9a-f]{16}$")

/** First 8 bytes of SHA-256 over the UTF-8 bytes of [text], as 16 lowercase hex chars (store-accepted-condition-text M3). */
fun conditionReferenceHash(text: String): String =
    MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        .take(8).joinToString("") { String.format(Locale.ROOT, "%02x", it.toInt() and 0xFF) }

/** The complete record in [values], or null if any value is missing or malformed (store-accepted-condition-text M8). */
fun acceptanceOf(values: Map<String, *>): Acceptance? {
    val at = (values[KEY_ACCEPTED_AT] as? Long)?.takeIf { it > 0L } ?: return null
    val text = (values[KEY_ACCEPTED_TEXT] as? String)?.takeIf { it.isNotBlank() } ?: return null
    val hash = (values[KEY_ACCEPTED_REFERENCE_HASH] as? String)?.takeIf { REFERENCE_HASH.matches(it) } ?: return null
    return Acceptance(at, text, hash)
}

/**
 * The Welcome gate (store-accepted-condition-text M4, M6). [referenceHash] is the reference hash of the
 * running build.
 */
class WelcomeAcceptance(private val storage: AcceptanceStorage, private val referenceHash: () -> String) {
    /** The stored record as it is, also when it no longer matches; reading never changes it (M6). */
    val stored: Acceptance? get() = acceptanceOf(storage.snapshot())

    /** The stored record if it is complete and matches the current en_US condition text, else null (M4). */
    val current: Acceptance? get() = stored?.takeIf { it.acceptedReferenceHash == referenceHash() }

    /**
     * Records an acceptance of [displayedText] at [now]. A current acceptance is kept as it is;
     * otherwise all three values are replaced in one write (M1, M6). Returns the acceptance in effect and
     * whether a write failed.
     */
    fun accept(displayedText: String, now: Long): AcceptResult {
        current?.let { return AcceptResult(it, writeFailed = false) }
        val acceptance = Acceptance(now, displayedText, referenceHash())
        return AcceptResult(acceptance, writeFailed = !storage.write(acceptance))
    }
}

/** The outcome of [WelcomeAcceptance.accept]. */
data class AcceptResult(val acceptance: Acceptance, val writeFailed: Boolean)
