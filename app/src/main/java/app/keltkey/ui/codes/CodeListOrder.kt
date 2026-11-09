package app.keltkey.ui.codes

import app.keltkey.ui.credentials.searchKey
import java.text.Collator
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Order, duplicate stamps and search of the Codes list (totp-codes M33, §8.1). Pure and in memory,
 * as the passkey list's; [Collator] comes from `listCollator(locale)` (case- and accent-insensitive).
 */

/** The name a row shows: the display name, or [unnamed] ("Unnamed code") when it is blank. */
fun shownName(item: CodeItem, unnamed: String): String = item.entity.displayName.ifBlank { unnamed }

/** Sorted by the shown name with [collator], then creation time ascending. */
fun sortCodes(items: List<CodeItem>, unnamed: String, collator: Collator): List<CodeItem> =
    items.sortedWith(
        compareBy<CodeItem, String>(collator) { shownName(it, unnamed) }
            .thenBy { it.entity.createdAt },
    )

/**
 * The ids of the duplicates, which show their creation stamp in the row and on the details card
 * (overrides totp-codes M33): over all entries, ghosts included, every entry whose shown name **and**
 * username compare equal to another entry's, the oldest included. Both compare with [collator] (case-
 * and accent-insensitive); a blank username equals another blank one. [sorted] is [sortCodes]'s output
 * for every entry (before any search), so equal names are adjacent; usernames within a name are not
 * sorted and are compared pairwise.
 */
fun duplicateStamps(sorted: List<CodeItem>, unnamed: String, collator: Collator): Set<String> {
    val ids = HashSet<String>()
    var run = ArrayList<CodeItem>()
    var runName: String? = null
    fun endRun() {
        for (i in run.indices) for (j in i + 1 until run.size) {
            val a = run[i].entity
            val b = run[j].entity
            if (collator.compare(a.userName.trim(), b.userName.trim()) == 0) {
                ids += a.id
                ids += b.id
            }
        }
    }
    for (item in sorted) {
        val name = shownName(item, unnamed)
        if (runName == null || collator.compare(runName, name) != 0) {
            endRun()
            run = ArrayList()
            runName = name
        }
        run += item
    }
    endRun()
    return ids
}

private val STAMP_FORMAT = DateTimeFormatter.ofPattern("uuuuMMdd'T'HH:mm:ss", Locale.ROOT)

/**
 * The creation stamp of a duplicate, local time to the second (`20261109T22:16:05`): no
 * words, Latin digits in every locale. Two entries of the same second, or of the repeated hour when
 * the clocks go back, share a stamp; that is accepted.
 */
fun creationStamp(createdAt: Long, zone: ZoneId): String =
    STAMP_FORMAT.format(Instant.ofEpochMilli(createdAt).atZone(zone))

/**
 * Substring filter on the display name, the issuer and the domain, never the username (as for
 * passkeys). The query is trimmed; a blank query keeps every item. Case- and diacritic-insensitive
 * via [searchKey].
 */
fun filterCodes(items: List<CodeItem>, query: String): List<CodeItem> {
    val q = searchKey(query.trim())
    if (q.isEmpty()) return items
    return items.filter {
        searchKey(it.entity.displayName).contains(q) ||
            searchKey(it.entity.issuer).contains(q) ||
            it.entity.domain?.let { d -> searchKey(d).contains(q) } == true
    }
}
