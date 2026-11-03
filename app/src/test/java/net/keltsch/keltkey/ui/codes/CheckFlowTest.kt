package net.keltsch.keltkey.ui.codes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every transition of the check screen (totp-codes M8, M9, T12, §7.6; setup-settings-info-tabs M18, T13). */
class CheckFlowTest {

    private val code = ShownCode("123456", expiresAt = 60_000, periodMillis = 30_000)

    private fun shown(strongBox: Boolean, at: Long = 31_000) =
        CheckFlow.promptSucceeded(CheckFlow.autoPromptStarted(CheckFlow.enter(strongBox, false)), code, at)

    @Test
    fun enteringShowsTheStrongBoxKeyIfItsImportSucceeded() {
        assertEquals(CheckKey.STRONGBOX, CheckFlow.enter(strongBoxSucceeded = true, strongBoxFailed = false).key)
        assertEquals(CheckKey.TEE, CheckFlow.enter(strongBoxSucceeded = false, strongBoxFailed = false).key)
    }

    @Test
    fun enteringAfterAFailedStrongBoxImportShowsTheImportFailedNotice() {
        assertEquals(StrongBoxNotice.IMPORT_FAILED, CheckFlow.enter(strongBoxSucceeded = false, strongBoxFailed = true).strongBoxNotice)
        assertNull(CheckFlow.enter(strongBoxSucceeded = true, strongBoxFailed = false).strongBoxNotice)
        assertNull(CheckFlow.enter(strongBoxSucceeded = false, strongBoxFailed = false).strongBoxNotice)
        assertTrue(CheckFlow.startsAutoPrompt(CheckFlow.enter(strongBoxSucceeded = false, strongBoxFailed = true)))
    }

    @Test
    fun enteringPromptsOnceAutomatically() {
        val s = CheckFlow.enter(true, false)
        assertNull(s.code)
        assertTrue(CheckFlow.startsAutoPrompt(s))
        assertFalse(CheckFlow.startsAutoPrompt(CheckFlow.autoPromptStarted(s)))
    }

    @Test
    fun autoPromptDoneKeepsASecondAutomaticPromptFromStarting() {
        // A rotation cancels the prompt; the state lives in the view model and stays marked.
        val cancelled = CheckFlow.promptFailed(CheckFlow.autoPromptStarted(CheckFlow.enter(true, false)))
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
        val s = CheckFlow.promptFailed(CheckFlow.autoPromptStarted(CheckFlow.enter(false, false)))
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
        val s = CheckFlow.autoPromptStarted(CheckFlow.enter(true, false))
        assertEquals(s, CheckFlow.codeExpired(s))
    }

    @Test
    fun verdictsAreDisabledBeforeACodeOfTheCurrentKeyWasShown() {
        val s = CheckFlow.enter(true, false)
        assertFalse(CheckFlow.verdictsEnabled(s))
        assertNull(CheckFlow.accepted(s))
        assertNull(CheckFlow.rejectedRetry(s, failures = 0))
    }

    @Test
    fun verdictsAreDisabledAfterACancelledPrompt() {
        val s = CheckFlow.promptFailed(CheckFlow.autoPromptStarted(CheckFlow.enter(true, false)))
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
        assertNull(retry.state.strongBoxNotice)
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
    fun theRejectedNoticeShowsWhenTheCounterReachesThree() {
        assertNull(CheckFlow.rejectedRetry(shown(true), failures = 0)!!.state.strongBoxNotice)
        assertNull(CheckFlow.rejectedRetry(shown(true), failures = 1)!!.state.strongBoxNotice)
        val third = CheckFlow.rejectedRetry(shown(true), failures = 2)!!
        assertEquals(3, third.failures)
        assertEquals(StrongBoxNotice.REJECTED, third.state.strongBoxNotice)
    }

    @Test
    fun theTeeCodesAutomaticPromptFollowsAThirdRejectionAtOnce() {
        val third = CheckFlow.rejectedRetry(shown(true), failures = 2)!!
        assertTrue(CheckFlow.startsAutoPrompt(third.state))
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
