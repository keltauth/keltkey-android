package net.keltsch.keltkey.ui.credentials

/**
 * The split of the passkey list into the main list and the Recently deleted section
 * (passkey-trash T19). Pure, so JVM-tested; the screen only renders [ListSections].
 */

/** The list split by trash state (passkey-trash M21): what the screen shows after the search. */
class ListSections(
    /** Non-ghosts matching the query, in the list order. */
    val main: List<CredentialItem>,
    /** Ghosts matching the query, most recently deleted first (M24). */
    val recentlyDeleted: List<CredentialItem>,
    /** No passkey outside the trash at all, whatever the query: the empty-list text stays on top (M21). */
    val noPasskeysOutsideTrash: Boolean,
) {
    /** The header is shown only with a ghost to show (M21); its count is the rows shown (M22). */
    val showsTrash: Boolean get() = recentlyDeleted.isNotEmpty()
    val trashCount: Int get() = recentlyDeleted.size
    /** The query matches nothing in either part: "No passkeys match". */
    val nothingMatches: Boolean get() = main.isEmpty() && recentlyDeleted.isEmpty()
}

/** [sorted] is `sortForList`'s output; the query is applied to both parts with `filterByQuery`. */
fun listSections(sorted: List<CredentialItem>, query: String): ListSections {
    val (ghosts, live) = sorted.partition { it.state.isGhost }
    return ListSections(
        main = filterByQuery(live, query),
        recentlyDeleted = recentlyDeletedOrder(filterByQuery(ghosts, query)),
        noPasskeysOutsideTrash = live.isEmpty(),
    )
}

/**
 * The row's `LazyColumn` key: the credential id plus its part (T21), so a row moving to the other part
 * is a new item that starts settled, while its old, dismissed row is removed (M27). `§` never occurs
 * in a base64url id.
 */
fun rowKey(item: CredentialItem): String =
    if (item.state.isGhost) "§deleted/${item.entity.credentialId}" else item.entity.credentialId

/** deleted_at descending; the sort is stable, so ties keep the list order (M24). */
fun recentlyDeletedOrder(ghosts: List<CredentialItem>): List<CredentialItem> =
    ghosts.sortedByDescending { it.entity.deletedAt ?: Long.MIN_VALUE }

/** The rule by which `filterByQuery` filters at all (T18). */
fun isSearchActive(query: String): Boolean = searchKey(query.trim()).isNotEmpty()

/** Shown expanded: the user's choice, or forced while a search is active (T18). */
fun trashSectionExpanded(userExpanded: Boolean, query: String): Boolean = userExpanded || isSearchActive(query)

/** The header toggles only while no search forces it open (T18). */
fun trashHeaderToggles(query: String): Boolean = !isSearchActive(query)
