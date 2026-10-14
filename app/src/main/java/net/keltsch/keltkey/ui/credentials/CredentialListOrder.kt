package net.keltsch.keltkey.ui.credentials

import net.keltsch.keltkey.data.displayUser
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

/**
 * Order and search of the passkey list. Pure and in memory: the list is small and complete, so
 * neither needs SQL or an index — the DAO's ORDER BY is simply overridden here.
 */

/** Case- and accent-insensitive collator for the list order (PRIMARY ignores both). */
fun listCollator(locale: Locale): Collator =
    Collator.getInstance(locale).apply { strength = Collator.PRIMARY }

/**
 * Sorted by the display name (the site label), then the shown user label (same [collator]),
 * then creation time ascending. [unnamed] is the localized "Unnamed account" placeholder.
 */
fun sortForList(items: List<CredentialItem>, unnamed: String, collator: Collator): List<CredentialItem> =
    items.sortedWith(
        compareBy<CredentialItem, String>(collator) { it.entity.displayName }
            .thenBy(collator) { it.entity.displayUser(unnamed) }
            .thenBy { it.entity.createdAt },
    )

/**
 * Substring filter on the display name and the rpId (domain) only — never the user name or user
 * display name, which are often the same on every site and would match everything. The query is
 * trimmed; a blank query keeps every item. Case- and diacritic-insensitive via [searchKey].
 */
fun filterByQuery(items: List<CredentialItem>, query: String): List<CredentialItem> {
    val q = searchKey(query.trim())
    if (q.isEmpty()) return items
    return items.filter { searchKey(it.entity.displayName).contains(q) || searchKey(it.entity.rpId).contains(q) }
}

private val combiningMarks = Regex("\\p{Mn}+")

/** NFD-normalized, combining marks stripped, lower-cased with [Locale.ROOT]. */
internal fun searchKey(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(combiningMarks, "").lowercase(Locale.ROOT)
