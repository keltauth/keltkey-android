package net.keltsch.keltkey.ui.codes

import net.keltsch.keltkey.ui.credentials.searchKey
import java.text.Collator

/**
 * Order, same-name dates and search of the Codes list (totp-codes M33, §8.1). Pure and in memory,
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
 * The ids of the rows that show their creation date after the name (M33): over all entries, ghosts
 * included, every entry whose shown name compares equal to an older one's. [sorted] is
 * [sortCodes]'s output for every entry (before any search), so equal names are adjacent and the
 * oldest of each run comes first.
 */
fun sameNameDates(sorted: List<CodeItem>, unnamed: String, collator: Collator): Set<String> {
    val ids = HashSet<String>()
    var runName: String? = null
    for (item in sorted) {
        val name = shownName(item, unnamed)
        if (runName != null && collator.compare(runName, name) == 0) {
            ids += item.entity.id
        } else {
            runName = name
        }
    }
    return ids
}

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
