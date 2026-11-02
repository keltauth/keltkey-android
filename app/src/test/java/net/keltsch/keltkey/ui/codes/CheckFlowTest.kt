package net.keltsch.keltkey.ui.codes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every transition of the check screen (totp-codes M8, M9, T12, §7.6). */
class CheckFlowTest {

    private val code = ShownCode("123456", expiresAt = 60_000, periodMillis = 30_000)

    private fun shown(strongBox: Boolean, at: Long = 31_000) =
        CheckFlow.promptSucceeded(CheckFlow.autoPromptStarted(CheckFlow.enter(strongBox)), code, at)

    @Test
    fun enteringShowsTheStrongBoxKeyIfItsImportSucceeded() {
        assertEquals(CheckKey.STRONGBOX, CheckFlow.enter(strongBoxSucceeded = true).key)
        assertEquals(CheckKey.TEE, CheckFlow.enter(strongBoxSucceeded = false).key)
    }

    @Test
    fun enteringPromptsOnceAutomatically() {
        val s = CheckFlow.enter(true)
        assertNull(s.code)
        assertTrue(CheckFlow.startsAutoPrompt(s))
        assertFalse(CheckFlow.startsAutoPrompt(CheckFlow.autoPromptStarted(s)))
    }

    @Test
    fun autoPromptDoneKeepsASecondAutomaticPromptFromStarting() {
        // A rotation cancels the prompt; the state lives in the view model and stays marked.
        val cancelled = CheckFlow.promptFailed(CheckFlow.autoPromptStarted(CheckFlow.enter(true)))
        assertTrue(cancelled.autoPromptDone)
        assertFalse(CheckFlow.startsAutoPrompt(cancelled))
        assertEquals(PromptButton.SHOW_CODE, CheckFlow.promptButton(cancelled))
    }

    @Test
    fun aSuccessfulPromptShowsTheCodeAndRemembersWhen() {
        val s = shown(strongBox = true, at = 31_000)
        assertEquals(code, s.code)
        assertTrue(s.codeShownForKey)
        assertEquals(31_000L, s.lastShownAt)
        assertNull(CheckFlow.promptButton(s))
    }

    @Test
    fun aCancelledOrFailedPromptLeavesNoCodeAndAShowCodeButton() {
        val s = CheckFlow.promptFailed(CheckFlow.autoPromptStarted(CheckFlow.enter(false)))
        assertNull(s.code)
        assertEquals(PromptButton.SHOW_CODE, CheckFlow.promptButton(s))
    }

    @Test
    fun anExpiredCodeIsHiddenAndOffersShowNewCode() {
        val s = CheckFlow.codeExpired(shown(strongBox = true))
        assertNull(s.code)
        assertTrue(s.expired)
        assertEquals(PromptButton.SHOW_NEW_CODE, CheckFlow.promptButton(s))
        val again = CheckFlow.promptSucceeded(s, code, 61_000)
        assertFalse(again.expired)
        assertEquals(61_000L, again.lastShownAt)
    }

    @Test
    fun expiryWithoutAShownCodeChangesNothing() {
        val s = CheckFlow.autoPromptStarted(CheckFlow.enter(true))
        assertEquals(s, CheckFlow.codeExpired(s))
    }

    @Test
    fun verdictsAreDisabledBeforeACodeOfTheCurrentKeyWasShown() {
        val s = CheckFlow.enter(true)
        assertFalse(CheckFlow.verdictsEnabled(s))
        assertNull(CheckFlow.accepted(s))
        assertNull(CheckFlow.rejectedRetry(s, failures = 0))
    }

    @Test
    fun verdictsAreDisabledAfterACancelledPrompt() {
        val s = CheckFlow.promptFailed(CheckFlow.autoPromptStarted(CheckFlow.enter(true)))
        assertFalse(CheckFlow.verdictsEnabled(s))
        assertNull(CheckFlow.accepted(s))
        assertNull(CheckFlow.rejectedRetry(s, failures = 0))
    }

    @Test
    fun verdictsStayEnabledWithAnExpiredCode() {
        val s = CheckFlow.codeExpired(shown(strongBox = true))
        assertTrue(CheckFlow.verdictsEnabled(s))
        assertNotNull(CheckFlow.accepted(s))
        assertNotNull(CheckFlow.rejectedRetry(s, failures = 0))
    }

    @Test
    fun acceptingAStrongBoxCodeSavesTheStrongBoxKeyAndResetsTheCounter() {
        val save = CheckFlow.accepted(shown(strongBox = true, at = 31_000))!!
        assertEquals(CheckKey.STRONGBOX, save.keep)
        assertTrue(save.resetFailures)
        assertEquals(31_000L, save.lastShownAt)
    }

    @Test
    fun rejectingAStrongBoxCodeSwitchesToTheTeeAndCountsUp() {
        val retry = CheckFlow.rejectedRetry(shown(strongBox = true), failures = 0)!!
        assertEquals(1, retry.failures)
        assertEquals(CheckKey.TEE, retry.state.key)
        assertNull(retry.state.code)
        assertFalse(retry.state.stopOffer)
        assertTrue(CheckFlow.startsAutoPrompt(retry.state))
    }

    @Test
    fun verdictsAreDisabledRightAfterTheSwitchToTheTee() {
        val tee = CheckFlow.rejectedRetry(shown(strongBox = true), failures = 0)!!.state
        assertFalse(CheckFlow.verdictsEnabled(tee))
        assertNull(CheckFlow.accepted(tee))
        // Cancel is always enabled.
        assertEquals(CheckOutcome.Discard, CheckFlow.rejectedCancel(tee))
    }

    @Test
    fun theStopIsOfferedWhenTheCounterReachesThreeAndBeyond() {
        assertFalse(CheckFlow.rejectedRetry(shown(true), failures = 1)!!.state.stopOffer)
        val third = CheckFlow.rejectedRetry(shown(true), failures = 2)!!
        assertEquals(3, third.failures)
        assertTrue(third.state.stopOffer)
        val fourth = CheckFlow.rejectedRetry(shown(true), failures = 3)!!
        assertEquals(4, fourth.failures)
        assertTrue(fourth.state.stopOffer)
    }

    @Test
    fun theStopDialogComesBeforeTheAutomaticPromptOfTheTeeCode() {
        val offered = CheckFlow.rejectedRetry(shown(true), failures = 2)!!.state
        assertFalse(CheckFlow.startsAutoPrompt(offered))
        val answered = CheckFlow.stopOfferAnswered(offered)
        assertFalse(answered.stopOffer)
        assertTrue(CheckFlow.startsAutoPrompt(answered))
    }

    @Test
    fun acceptingATeeCodeSavesTheTeeKeyWithoutResettingTheCounter() {
        val tee = CheckFlow.rejectedRetry(shown(true), failures = 0)!!.state
        val shownTee = CheckFlow.promptSucceeded(CheckFlow.autoPromptStarted(tee), code, 40_000)
        val save = CheckFlow.accepted(shownTee)!!
        assertEquals(CheckKey.TEE, save.keep)
        assertFalse(save.resetFailures)
        assertEquals(40_000L, save.lastShownAt)
        assertFalse(CheckFlow.accepted(shown(strongBox = false))!!.resetFailures)
    }

    @Test
    fun theTeeKeyOffersCancelNotRetry() {
        val s = shown(strongBox = false)
        assertNull(CheckFlow.rejectedRetry(s, failures = 0))
        assertEquals(CheckOutcome.Discard, CheckFlow.rejectedCancel(s))
    }

    @Test
    fun theStrongBoxKeyOffersRetryNotCancel() {
        assertNull(CheckFlow.rejectedCancel(shown(strongBox = true)))
    }

    @Test
    fun backAndBackgroundDiscard() {
        assertEquals(CheckOutcome.Discard, CheckFlow.leave())
    }

    @Test
    fun aResultOfAnOlderGenerationIsStale() {
        assertFalse(CheckFlow.isStale(started = 4, current = 4))
        assertTrue(CheckFlow.isStale(started = 3, current = 4))
    }
}
