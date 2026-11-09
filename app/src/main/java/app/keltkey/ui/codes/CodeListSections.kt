package app.keltkey.ui.codes

/**
 * The split of the Codes list into the main list and its own Recently deleted section
 * (totp-codes M20, M28, §8.1). The twin of `ListSections`, which stays passkey-typed; the
 * expansion rules `trashSectionExpanded` and `trashHeaderToggles` are shared.
 */
class CodeSections(
    /** Non-ghosts matching the query, in the list order. */
    val main: List<CodeItem>,
    /** Ghosts matching the query, most recently deleted first. */
    val recentlyDeleted: List<CodeItem>,
    /** No code outside the trash at all, whatever the query: the empty-list text stays on top. */
    val noCodesOutsideTrash: Boolean,
) {
    /** The header is shown only with a ghost to show; its count is the rows shown. */
    val showsTrash: Boolean get() = recentlyDeleted.isNotEmpty()
    val trashCount: Int get() = recentlyDeleted.size
    /** The query matches nothing in either part: "No codes match". */
    val nothingMatches: Boolean get() = main.isEmpty() && recentlyDeleted.isEmpty()
}

/** [sorted] is `sortCodes`'s output; the query is applied to both parts with `filterCodes`. */
fun codeSections(sorted: List<CodeItem>, query: String): CodeSections {
    val (ghosts, live) = sorted.partition { it.state.isGhost }
    return CodeSections(
        main = filterCodes(live, query),
        recentlyDeleted = filterCodes(ghosts, query).sortedByDescending { it.entity.deletedAt ?: Long.MIN_VALUE },
        noCodesOutsideTrash = live.isEmpty(),
    )
}

/** Where a just saved entry's row is (talkback-focus-after-prompt M15). */
enum class SavedRow { LISTED, HIDDEN_BY_FILTER, NOT_FOUND }

/**
 * [id] in [items], the full list: in the main list that [query] keeps, only in the full list, or in neither
 * (talkback-focus-after-prompt M15, §6.3). After `MainActivity.awaitSavedList` the id is in [items], so
 * NOT_FOUND only follows a defect.
 */
fun savedRowPlace(items: List<CodeItem>, id: String, query: String): SavedRow = when {
    codeSections(items, query).main.any { it.entity.id == id } -> SavedRow.LISTED
    items.any { it.entity.id == id } -> SavedRow.HIDDEN_BY_FILTER
    else -> SavedRow.NOT_FOUND
}

/** `LazyColumn` key of the empty-list text. */
const val CODES_EMPTY_KEY = "§empty"

/** `LazyColumn` key of the Recently deleted header. */
const val CODES_TRASH_HEADER_KEY = "§recently-deleted"

/**
 * A row's `LazyColumn` key: the id plus its part, so a row moving to the other part is a new item
 * that starts settled. `§` never occurs in a base64url id.
 */
fun codeRowKey(item: CodeItem): String =
    if (item.state.isGhost) "§deleted/${item.entity.id}" else item.entity.id
