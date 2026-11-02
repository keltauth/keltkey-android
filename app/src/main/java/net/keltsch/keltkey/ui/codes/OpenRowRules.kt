package net.keltsch.keltkey.ui.codes

/**
 * The open row of the Codes list (totp-codes M14, M21, M37, T15, T26, §8.2): at most one, held by
 * `CodesViewModel`.
 */
sealed interface OpenRow { val id: String
    /** A shown code; [ghost] records whether the entry was in the trash when it opened. */
    class Code(override val id: String, val code: String, val expiresAt: Long, val periodMillis: Long, val ghost: Boolean) : OpenRow
    /** A broken entry's row: *Key destroyed*, no code. */
    class Destroyed(override val id: String) : OpenRow }

/** What a tap on a row does. */
sealed interface TapResult { data object Close : TapResult; class Prompt(val id: String) : TapResult; class OpenDestroyed(val id: String) : TapResult }

fun onRowTap(open: OpenRow?, tapped: CodeItem): TapResult = when {
    open?.id == tapped.entity.id -> TapResult.Close
    !tapped.hasKey -> TapResult.OpenDestroyed(tapped.entity.id)
    else -> TapResult.Prompt(tapped.entity.id)
}

/**
 * Whether the open row closes because its entry changed its state or vanished. [items] is the
 * whole list (not the search result, so a search does not close it). A shown code closes when the
 * entry vanished, was trashed or restored, or lost its key; a destroyed row closes when the entry
 * vanished or has a key again.
 */
fun closesOnChange(open: OpenRow?, items: List<CodeItem>): Boolean {
    if (open == null) return false
    val item = items.firstOrNull { it.entity.id == open.id } ?: return true
    return when (open) {
        is OpenRow.Code -> item.state.isGhost != open.ghost || !item.hasKey
        is OpenRow.Destroyed -> item.hasKey
    }
}
