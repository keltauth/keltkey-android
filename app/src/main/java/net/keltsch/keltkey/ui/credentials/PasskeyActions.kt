package net.keltsch.keltkey.ui.credentials

/**
 * The per-state trash actions (passkey-trash T10): which swipe and which top-bar button does what.
 * Every UI surface reads this table; nothing re-derives a state rule inline. Pure, so JVM-tested.
 */
enum class PasskeyState {
    WORKING, BROKEN, GHOST, BROKEN_GHOST;

    val isGhost: Boolean get() = this == GHOST || this == BROKEN_GHOST

    companion object {
        fun of(hasKey: Boolean, deletedAt: Long?): PasskeyState = when {
            deletedAt == null -> if (hasKey) WORKING else BROKEN
            hasKey -> GHOST
            else -> BROKEN_GHOST
        }
    }
}

enum class PasskeyAction { MOVE_TO_TRASH, RESTORE, DELETE_FOR_GOOD }

/**
 * What a top-bar button looks like; the action is separate because two looks share it. Every deletion
 * for good looks [DELETE_NOW], also on a broken entry outside the trash, so its icon, colour and words
 * follow from the look (setup-settings-info-tabs M25, T16).
 */
enum class ButtonLook { DELETE, RESTORE, DELETE_NOW }

data class CardButton(val look: ButtonLook, val action: PasskeyAction)

/** Swipe towards the start ("left" in LTR). On a ghost it is Delete now (M3, M25); requiresBiometric decides the prompt. */
fun swipeEndToStart(state: PasskeyState): PasskeyAction = when (state) {
    PasskeyState.WORKING -> PasskeyAction.MOVE_TO_TRASH
    PasskeyState.BROKEN, PasskeyState.GHOST, PasskeyState.BROKEN_GHOST -> PasskeyAction.DELETE_FOR_GOOD
}

/** Swipe towards the end ("right" in LTR). */
fun swipeStartToEnd(state: PasskeyState): PasskeyAction? =
    if (state == PasskeyState.GHOST) PasskeyAction.RESTORE else null

/**
 * The row's TalkBack custom actions (M20, T20): exactly its swipes, start-to-end first, each with the
 * look the card uses for the same action. Equals [cardButtons] for every state (M3's symmetry); every
 * deletion for good looks Delete now (setup-settings-info-tabs M25, T16).
 */
fun listRowActions(state: PasskeyState): List<CardButton> =
    listOfNotNull(swipeStartToEnd(state), swipeEndToStart(state)).map { CardButton(lookOf(it), it) }

private fun lookOf(action: PasskeyAction): ButtonLook = when (action) {
    PasskeyAction.MOVE_TO_TRASH -> ButtonLook.DELETE
    PasskeyAction.RESTORE -> ButtonLook.RESTORE
    PasskeyAction.DELETE_FOR_GOOD -> ButtonLook.DELETE_NOW
}

/**
 * The detail top bar's actions, in display order (the last one sits at the end). Every deletion for
 * good looks Delete now, also on a broken entry outside the trash (setup-settings-info-tabs M25, T16).
 */
fun cardButtons(state: PasskeyState): List<CardButton> = when (state) {
    PasskeyState.WORKING -> listOf(CardButton(ButtonLook.DELETE, PasskeyAction.MOVE_TO_TRASH))
    PasskeyState.BROKEN -> listOf(CardButton(ButtonLook.DELETE_NOW, PasskeyAction.DELETE_FOR_GOOD))
    PasskeyState.GHOST -> listOf(
        CardButton(ButtonLook.RESTORE, PasskeyAction.RESTORE),
        CardButton(ButtonLook.DELETE_NOW, PasskeyAction.DELETE_FOR_GOOD),
    )
    PasskeyState.BROKEN_GHOST -> listOf(CardButton(ButtonLook.DELETE_NOW, PasskeyAction.DELETE_FOR_GOOD))
}

/** M5: deleting a key for good needs a confirmation; removing a leftover row does not. */
fun requiresBiometric(action: PasskeyAction, hasKey: Boolean): Boolean =
    action == PasskeyAction.DELETE_FOR_GOOD && hasKey

/**
 * M28: the swipe that opens the biometric prompt keeps its row swiped out while the prompt is open,
 * the mark of a pending deletion; it never goes back to rest before the prompt. Every other swipe's row
 * stays dismissed until its emission moves it or removes it (M27). Either way no row springs back
 * before it acts.
 */
fun swipeHeldDuringPrompt(action: PasskeyAction, hasKey: Boolean): Boolean = requiresBiometric(action, hasKey)

/** How a *Delete now* prompt ended (M28). */
enum class PromptOutcome {
    /** Confirmed: the passkey is deleted for good. */
    SUCCEEDED,

    /** Any terminal error: cancel, back, touch outside, lockout, the activity stopped or destroyed, no hardware, … */
    ERROR,

    /** One unrecognised finger (`onAuthenticationFailed`): not an end, the prompt stays open. */
    FAILED,
}

/** What a held row does on a prompt's outcome (M28). */
enum class RowAfterPrompt { REMOVED, BACK_TO_REST, STAYS_OUT }

fun rowAfterPrompt(outcome: PromptOutcome): RowAfterPrompt = when (outcome) {
    PromptOutcome.SUCCEEDED -> RowAfterPrompt.REMOVED
    PromptOutcome.ERROR -> RowAfterPrompt.BACK_TO_REST
    PromptOutcome.FAILED -> RowAfterPrompt.STAYS_OUT
}

/**
 * The *Delete now* marks (credential ids) after [id]'s prompt ended with [outcome] (M28, T23). Only a
 * row going back to rest loses its mark here; a confirmed one keeps it until the deletion has removed
 * the passkey from the list ([deleteNowMarksListed]), so its row never slides back first.
 */
fun deleteNowMarksAfter(marks: Set<String>, id: String, outcome: PromptOutcome): Set<String> =
    if (rowAfterPrompt(outcome) == RowAfterPrompt.BACK_TO_REST) marks - id else marks

/** The marks of passkeys still listed: a passkey that is gone (deleted, purged, replaced) loses its mark (T23). */
fun deleteNowMarksListed(marks: Set<String>, listedIds: Set<String>): Set<String> = marks intersect listedIds

/**
 * One row's dispatch of its swipe action (T22): at most once per dismissal. `SwipeToDismissBox` calls
 * `onDismiss` from an effect keyed on the settled value *and* the callback, so it can be called again
 * for the same dismissal. Main thread only.
 */
class SwipeDispatch {
    private var claimed = false

    /** True for the first call of a dismissal, false for every repeat until [release]. */
    fun claim(): Boolean {
        if (claimed) return false
        claimed = true
        return true
    }

    /** The row is back at rest (the held biometric swipe, after its prompt): its next dismissal acts again. */
    fun release() {
        claimed = false
    }
}

/** M14. */
fun canEditName(state: PasskeyState): Boolean = !state.isGhost
