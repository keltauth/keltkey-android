package net.keltsch.keltkey.totp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The StrongBox decision and the failure counter (totp-codes M9, T6, §7.5). */
class StrongBoxRulesTest {

    @Test
    fun strongBoxIsTriedOnlyOnAStrongBoxPhoneForAnAlgorithmThatIsNotStopped() {
        assertTrue(StrongBoxRules.tryStrongBox(hasStrongBox = true, stopped = false))
        assertFalse(StrongBoxRules.tryStrongBox(hasStrongBox = true, stopped = true))
        assertFalse(StrongBoxRules.tryStrongBox(hasStrongBox = false, stopped = false))
        assertFalse(StrongBoxRules.tryStrongBox(hasStrongBox = false, stopped = true))
    }

    @Test
    fun aRetryCountsUpByOne() {
        assertEquals(1, StrongBoxRules.afterRetry(0))
        assertEquals(3, StrongBoxRules.afterRetry(2))
        assertEquals(8, StrongBoxRules.afterRetry(7))
    }

    @Test
    fun theStopIsOfferedAtThreeAndBeyond() {
        assertEquals(3, StrongBoxRules.STOP_OFFER_AT)
        assertFalse(StrongBoxRules.offersStop(0))
        assertFalse(StrongBoxRules.offersStop(2))
        assertTrue(StrongBoxRules.offersStop(3))
        assertTrue(StrongBoxRules.offersStop(4))
        assertTrue(StrongBoxRules.offersStop(10))
    }

    @Test
    fun aStrongBoxAcceptResetsTheCounter() {
        assertEquals(0, StrongBoxRules.afterStrongBoxAccepted())
        assertFalse(StrongBoxRules.offersStop(StrongBoxRules.afterStrongBoxAccepted()))
    }
}
