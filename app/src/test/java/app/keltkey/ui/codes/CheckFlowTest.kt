package app.keltkey.ui.codes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every transition of the check screen (strongbox-self-test §7.1, M13, R2.6, R8; totp-codes T12, §7.6). */
class CheckFlowTest {

    private val code = ShownCode("123456", expiresAt = 60_000, periodMillis = 30_000)

    private fun shown(at: Long = 31_000) =
        CheckFlow.promptSucceeded(CheckFlow.autoPromptStarted(CheckFlow.enter()), code, at)

    @Test
    fun enteringPromptsOnceAutomatically() {
        val s = CheckFlow.enter()
        assertNull(s.code)
        assertFalse(s.strongBoxFailed)
        assertTrue(CheckFlow.startsAutoPrompt(s))
        assertFalse(CheckFlow.startsAutoPrompt(CheckFlow.autoPromptStarted(s)))
    }

    @Test
    fun autoPromptDoneKeepsASecondAutomaticPromptFromStarting() {
        // A rotation cancels the prompt; the state lives in the view model and stays marked.
        val cancelled = CheckFlow.promptFailed(CheckFlow.autoPromptStarted(CheckFlow.enter()))
        assertTrue(cancelled.autoPromptDone)
        assertFalse(CheckFlow.startsAutoPrompt(cancelled))
    }

    @Test
    fun aSuccessfulPromptShowsTheCodeAndRemembersWhen() {
        val s = shown(at = 31_000)
        assertEquals(code, s.code)
        assertTrue(s.codeShown)
        assertEquals(31_000L, s.lastShownAt)
        assertNull(CheckFlow.promptButton(s))
    }

    @Test
    fun aCancelledOrFailedPromptLeavesNoCodeAndAShowCodeButton() {
        val s = CheckFlow.promptFailed(CheckFlow.autoPromptStarted(CheckFlow.enter()))
        assertNull(s.code)
        assertEquals(PromptButton.SHOW_CODE, CheckFlow.promptButton(s))
    }

    @Test
    fun anExpiredCodeIsHiddenAndOffersShowNewCode() {
        val s = CheckFlow.codeExpired(shown())
        assertNull(s.code)
        assertTrue(s.expired)
        assertEquals(PromptButton.SHOW_NEW_CODE, CheckFlow.promptButton(s))
        val again = CheckFlow.promptSucceeded(s, code, 61_000)
        assertFalse(again.expired)
        assertEquals(61_000L, again.lastShownAt)
    }

    @Test
    fun expiryWithoutAShownCodeChangesNothing() {
        val s = CheckFlow.autoPromptStarted(CheckFlow.enter())
        assertEquals(s, CheckFlow.codeExpired(s))
    }

    @Test
    fun confirmStaysEnabledWithAnExpiredCode() {
        val s = CheckFlow.codeExpired(shown())
        assertTrue(CheckFlow.confirmEnabled(s))
        assertNotNull(CheckFlow.confirmed(s))
    }

    @Test
    fun confirmIsDisabledBeforeACode() {
        val s = CheckFlow.enter()
        assertFalse(CheckFlow.confirmEnabled(s))
        assertNull(CheckFlow.confirmed(s))
    }

    @Test
    fun confirmIsDisabledAfterACancelledFirstPrompt() {
        val s = CheckFlow.promptFailed(CheckFlow.autoPromptStarted(CheckFlow.enter()))
        assertFalse(CheckFlow.confirmEnabled(s))
        assertNull(CheckFlow.confirmed(s))
    }

    @Test
    fun confirmCarriesWhenTheLastCodeWasShown() {
        assertEquals(31_000L, CheckFlow.confirmed(shown(at = 31_000))!!.lastShownAt)
        val later = CheckFlow.promptSucceeded(CheckFlow.codeExpired(shown(at = 31_000)), code, 62_000)
        assertEquals(62_000L, CheckFlow.confirmed(later)!!.lastShownAt)
    }

    @Test
    fun retryOnTeeMarksTheStrongBoxFailureAndPromptsAgain() {
        // The self-test runs on the first prompt's result, before any code was shown.
        val first = CheckFlow.autoPromptStarted(CheckFlow.enter())
        val tee = CheckFlow.retryOnTee(first)
        assertTrue(tee.strongBoxFailed)
        assertNull(tee.code)
        assertFalse(tee.expired)
        assertFalse(tee.autoPromptDone)
        assertTrue(CheckFlow.startsAutoPrompt(tee))
        assertFalse(CheckFlow.confirmEnabled(tee))
        assertNull(CheckFlow.confirmed(tee))
    }

    @Test
    fun theStrongBoxFailureStaysWhileTheTeeCodeShows() {
        val tee = CheckFlow.autoPromptStarted(CheckFlow.retryOnTee(CheckFlow.autoPromptStarted(CheckFlow.enter())))
        val s = CheckFlow.promptSucceeded(tee, code, 40_000)
        assertTrue(s.strongBoxFailed)
        assertTrue(CheckFlow.confirmEnabled(s))
        assertEquals(40_000L, CheckFlow.confirmed(s)!!.lastShownAt)
        assertTrue(CheckFlow.codeExpired(s).strongBoxFailed)
    }

    @Test
    fun cancelAndLeaveDiscard() {
        assertEquals(CheckOutcome.Discard, CheckFlow.cancelled())
        assertEquals(CheckOutcome.Discard, CheckFlow.leave())
    }

    @Test
    fun aResultOfAnOlderGenerationIsStale() {
        assertFalse(CheckFlow.isStale(started = 4, current = 4))
        assertTrue(CheckFlow.isStale(started = 3, current = 4))
    }
}
