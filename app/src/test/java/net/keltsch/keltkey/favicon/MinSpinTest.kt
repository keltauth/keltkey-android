package net.keltsch.keltkey.favicon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The minimum visible spin of a manual icon refresh (favicon-manual-refresh M6, T6, design §6.2, AC 13). */
class MinSpinTest {

    @Test
    fun anInstantAttemptKeepsTheFullMinimum() {
        assertEquals(450L, minSpinRemaining(0))
        assertEquals(MIN_SPIN_MS, minSpinRemaining(0))
    }

    @Test
    fun aPartialAttemptKeepsTheRemainder() {
        assertEquals(250L, minSpinRemaining(200))
        assertEquals(1L, minSpinRemaining(449))
    }

    @Test
    fun anAttemptOfExactlyTheMinimumNeedsNoMore() {
        assertEquals(0L, minSpinRemaining(450))
    }

    @Test
    fun aLongAttemptNeedsNoMore() {
        assertEquals(0L, minSpinRemaining(10_000))
    }

    @Test
    fun aBackwardsClockYieldsTheFullMinimumNeverMore() {
        assertEquals(450L, minSpinRemaining(-5))
    }

    @Test
    fun theResultIsNeverNegativeAndNeverAboveTheMinimum() {
        // Long.MIN_VALUE is left out: 450 - Long.MIN_VALUE overflows, and a difference of two
        // monotonic-clock readings can never reach it.
        for (elapsed in listOf(-1_000_000L, -5L, -1L, 0L, 1L, 449L, 450L, 451L, 1_000_000L, Long.MAX_VALUE)) {
            val remaining = minSpinRemaining(elapsed)
            assertTrue("elapsed $elapsed → $remaining", remaining in 0L..MIN_SPIN_MS)
        }
    }
}
