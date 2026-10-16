package net.keltsch.keltkey.ui.credentials

import net.keltsch.keltkey.ui.credentials.ButtonLook.DELETE
import net.keltsch.keltkey.ui.credentials.ButtonLook.DELETE_NOW
import net.keltsch.keltkey.ui.credentials.PasskeyAction.DELETE_FOR_GOOD
import net.keltsch.keltkey.ui.credentials.PasskeyAction.MOVE_TO_TRASH
import net.keltsch.keltkey.ui.credentials.PasskeyAction.RESTORE
import net.keltsch.keltkey.ui.credentials.PasskeyState.BROKEN
import net.keltsch.keltkey.ui.credentials.PasskeyState.BROKEN_GHOST
import net.keltsch.keltkey.ui.credentials.PasskeyState.GHOST
import net.keltsch.keltkey.ui.credentials.PasskeyState.WORKING
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins the per-state trash actions (passkey-trash M3–M6, M9, M14): one table for list, detail and TalkBack. */
class PasskeyActionsTest {

    private fun hasKey(state: PasskeyState) = state == WORKING || state == GHOST

    @Test
    fun stateFollowsKeyAndTrash() {
        assertEquals(WORKING, PasskeyState.of(hasKey = true, deletedAt = null))
        assertEquals(BROKEN, PasskeyState.of(hasKey = false, deletedAt = null))
        assertEquals(GHOST, PasskeyState.of(hasKey = true, deletedAt = 1L))
        assertEquals(BROKEN_GHOST, PasskeyState.of(hasKey = false, deletedAt = 1L))
    }

    @Test
    fun swipeTowardsTheStartTrashesWorkingAndDeletesEveryOtherStateForGood() {
        assertEquals(MOVE_TO_TRASH, swipeEndToStart(WORKING))
        assertEquals(DELETE_FOR_GOOD, swipeEndToStart(BROKEN))
        assertEquals(DELETE_FOR_GOOD, swipeEndToStart(GHOST))
        assertEquals(DELETE_FOR_GOOD, swipeEndToStart(BROKEN_GHOST))
    }

    @Test
    fun swipeTowardsTheEndRestoresOnlyAGhost() {
        assertNull(swipeStartToEnd(WORKING))
        assertNull(swipeStartToEnd(BROKEN))
        assertEquals(RESTORE, swipeStartToEnd(GHOST))
        assertNull(swipeStartToEnd(BROKEN_GHOST))
    }

    @Test
    fun workingCardOffersDeleteThatTrashes() {
        assertEquals(listOf(CardButton(DELETE, MOVE_TO_TRASH)), cardButtons(WORKING))
    }

    @Test
    fun brokenCardOffersDeleteThatDeletesForGood() {
        assertEquals(listOf(CardButton(DELETE, DELETE_FOR_GOOD)), cardButtons(BROKEN))
    }

    @Test
    fun ghostCardOffersRestoreThenDeleteNow() {
        assertEquals(
            listOf(CardButton(ButtonLook.RESTORE, RESTORE), CardButton(DELETE_NOW, DELETE_FOR_GOOD)),
            cardButtons(GHOST),
        )
    }

    @Test
    fun brokenGhostCardOffersOnlyDeleteNow() {
        assertEquals(listOf(CardButton(DELETE_NOW, DELETE_FOR_GOOD)), cardButtons(BROKEN_GHOST))
    }

    @Test
    fun workingRowOffersDelete() {
        assertEquals(listOf(CardButton(DELETE, MOVE_TO_TRASH)), listRowActions(WORKING))
    }

    @Test
    fun brokenRowOffersDelete() {
        assertEquals(listOf(CardButton(DELETE, DELETE_FOR_GOOD)), listRowActions(BROKEN))
    }

    @Test
    fun ghostRowOffersRestoreThenDeleteNow() {
        assertEquals(
            listOf(CardButton(ButtonLook.RESTORE, RESTORE), CardButton(DELETE_NOW, DELETE_FOR_GOOD)),
            listRowActions(GHOST),
        )
    }

    @Test
    fun brokenGhostRowOffersOnlyDeleteNow() {
        assertEquals(listOf(CardButton(DELETE_NOW, DELETE_FOR_GOOD)), listRowActions(BROKEN_GHOST))
    }

    @Test
    fun rowActionsAreExactlyTheSwipes() {
        for (state in PasskeyState.entries) {
            assertEquals("$state", listOfNotNull(swipeStartToEnd(state), swipeEndToStart(state)), listRowActions(state).map { it.action })
        }
    }

    @Test
    fun rowActionsMatchTheCardButtons() {
        for (state in PasskeyState.entries) {
            assertEquals("$state", cardButtons(state), listRowActions(state))
        }
    }

    @Test
    fun onlyDeletingAKeyForGoodRequiresBiometrics() {
        assertTrue(requiresBiometric(DELETE_FOR_GOOD, hasKey = true))
        assertFalse(requiresBiometric(DELETE_FOR_GOOD, hasKey = false))
        assertFalse(requiresBiometric(MOVE_TO_TRASH, hasKey = true))
        assertFalse(requiresBiometric(MOVE_TO_TRASH, hasKey = false))
        assertFalse(requiresBiometric(RESTORE, hasKey = true))
        assertFalse(requiresBiometric(RESTORE, hasKey = false))
    }

    @Test
    fun onlyTheGhostsSwipeTowardsTheStartRequiresBiometrics() {
        for (state in PasskeyState.entries) {
            assertEquals("$state", state == GHOST, requiresBiometric(swipeEndToStart(state), hasKey(state)))
        }
    }

    @Test
    fun brokenGhostsSwipeTowardsTheStartNeedsNoBiometrics() {
        assertFalse(requiresBiometric(swipeEndToStart(BROKEN_GHOST), hasKey(BROKEN_GHOST)))
    }

    @Test
    fun noSwipeTowardsTheEndRequiresBiometrics() {
        for (state in PasskeyState.entries) {
            val action = swipeStartToEnd(state) ?: continue
            assertFalse("$state $action", requiresBiometric(action, hasKey(state)))
        }
    }

    @Test
    fun ghostDeleteNowRequiresBiometricsBrokenGhostDoesNot() {
        val ghost = cardButtons(GHOST).single { it.look == DELETE_NOW }
        val brokenGhost = cardButtons(BROKEN_GHOST).single { it.look == DELETE_NOW }
        assertTrue(requiresBiometric(ghost.action, hasKey(GHOST)))
        assertFalse(requiresBiometric(brokenGhost.action, hasKey(BROKEN_GHOST)))
    }

    @Test
    fun onlyTheGhostsSwipeTowardsTheStartIsHeldDuringThePrompt() {
        for (state in PasskeyState.entries) {
            assertEquals("$state", state == GHOST, swipeHeldDuringPrompt(swipeEndToStart(state), hasKey(state)))
        }
    }

    @Test
    fun noSwipeTowardsTheEndIsHeld() {
        for (state in PasskeyState.entries) {
            val action = swipeStartToEnd(state) ?: continue
            assertFalse("$state $action", swipeHeldDuringPrompt(action, hasKey(state)))
        }
    }

    @Test
    fun aSwipeIsHeldExactlyWhenItOpensThePromptSoNoneSpringsBackBeforeIt() {
        for (action in PasskeyAction.entries) for (key in listOf(true, false)) {
            assertEquals("$action $key", requiresBiometric(action, key), swipeHeldDuringPrompt(action, key))
        }
    }

    @Test
    fun aPromptsOutcomeDecidesTheHeldRow() {
        assertEquals(RowAfterPrompt.REMOVED, rowAfterPrompt(PromptOutcome.SUCCEEDED))
        assertEquals(RowAfterPrompt.BACK_TO_REST, rowAfterPrompt(PromptOutcome.ERROR))
        assertEquals(RowAfterPrompt.STAYS_OUT, rowAfterPrompt(PromptOutcome.FAILED))
    }

    @Test
    fun anErrorClearsTheMarkOfItsPasskeyOnly() {
        assertEquals(setOf("b"), deleteNowMarksAfter(setOf("a", "b"), "a", PromptOutcome.ERROR))
        assertEquals(emptySet<String>(), deleteNowMarksAfter(emptySet(), "a", PromptOutcome.ERROR))
    }

    @Test
    fun anUnrecognisedFingerKeepsTheMark() {
        assertEquals(setOf("a"), deleteNowMarksAfter(setOf("a"), "a", PromptOutcome.FAILED))
    }

    @Test
    fun aConfirmedDeletionKeepsTheMarkUntilThePasskeyIsGone() {
        val confirmed = deleteNowMarksAfter(setOf("a"), "a", PromptOutcome.SUCCEEDED)
        assertEquals(setOf("a"), confirmed)
        assertEquals(setOf("a"), deleteNowMarksListed(confirmed, setOf("a", "b")))
        assertEquals(emptySet<String>(), deleteNowMarksListed(confirmed, setOf("b")))
    }

    @Test
    fun aPasskeyThatDisappearsLosesItsMark() {
        assertEquals(setOf("b"), deleteNowMarksListed(setOf("a", "b"), setOf("b", "c")))
        assertEquals(emptySet<String>(), deleteNowMarksListed(setOf("a"), emptySet()))
    }

    @Test
    fun aDismissalDispatchesItsActionOnce() {
        val dispatch = SwipeDispatch()
        assertTrue(dispatch.claim())
        repeat(3) { assertFalse(dispatch.claim()) }
    }

    @Test
    fun aRowBackAtRestDispatchesItsNextDismissal() {
        val dispatch = SwipeDispatch()
        assertTrue(dispatch.claim())
        dispatch.release()
        assertTrue(dispatch.claim())
        assertFalse(dispatch.claim())
    }

    @Test
    fun eachRowDispatchesIndependently() {
        val main = SwipeDispatch()
        val section = SwipeDispatch()
        assertTrue(main.claim())
        assertTrue(section.claim())
        assertFalse(main.claim())
        assertFalse(section.claim())
    }

    @Test
    fun nameIsEditableExceptOnGhosts() {
        assertTrue(canEditName(WORKING))
        assertTrue(canEditName(BROKEN))
        assertFalse(canEditName(GHOST))
        assertFalse(canEditName(BROKEN_GHOST))
    }
}
