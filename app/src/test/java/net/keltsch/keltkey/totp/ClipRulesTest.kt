package net.keltsch.keltkey.totp

import org.junit.Assert.assertEquals
import org.junit.Test

/** The clipboard clearing decision (totp-codes M17, T17, §9). */
class ClipRulesTest {

    private val pending = Pending(marker = "m-1", clearAt = 90_000)

    @Test
    fun nothingPendingIsForget() {
        assertEquals(ClipDecision.Forget, ClipRules.decide(null, now = 0, focused = true))
        assertEquals(ClipDecision.Forget, ClipRules.decide(null, now = 0, focused = false))
    }

    @Test
    fun beforeTheClearTimeItWaits() {
        assertEquals(ClipDecision.Wait, ClipRules.decide(pending, now = 89_999, focused = true))
        assertEquals(ClipDecision.Wait, ClipRules.decide(pending, now = 0, focused = false))
    }

    @Test
    fun withoutFocusItWaitsEvenWhenDue() {
        assertEquals(ClipDecision.Wait, ClipRules.decide(pending, now = 90_000, focused = false))
        assertEquals(ClipDecision.Wait, ClipRules.decide(pending, now = 200_000, focused = false))
    }

    @Test
    fun atTheClearTimeWithFocusItClearsIfOurs() {
        assertEquals(ClipDecision.ClearIfOurs, ClipRules.decide(pending, now = 90_000, focused = true))
        assertEquals(ClipDecision.ClearIfOurs, ClipRules.decide(pending, now = 90_001, focused = true))
    }

    @Test
    fun aPendingClearIsKeptHoweverLateFocusReturns() {
        val muchLater = pending.clearAt + 365L * 24 * 3600 * 1000
        assertEquals(ClipDecision.Wait, ClipRules.decide(pending, now = muchLater, focused = false))
        assertEquals(ClipDecision.ClearIfOurs, ClipRules.decide(pending, now = muchLater, focused = true))
    }

    @Test
    fun clearSoonMeansAClearTimeOfNow() {
        val now = 50_000L
        val soon = pending.copy(clearAt = now)
        assertEquals(ClipDecision.ClearIfOurs, ClipRules.decide(soon, now = now, focused = true))
    }
}
