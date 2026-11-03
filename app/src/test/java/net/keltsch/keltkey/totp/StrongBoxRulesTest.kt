package net.keltsch.keltkey.totp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The StrongBox decision and the failure counter (totp-codes M9, §7.5; setup-settings-info-tabs M18, T12). */
class StrongBoxRulesTest {

    @Test
    fun strongBoxIsTriedOnlyOnAStrongBoxPhoneWhileTheSwitchIsOn() {
        assertTrue(StrongBoxRules.tryStrongBox(hasStrongBox = true, useStrongBox = true))
        assertFalse(StrongBoxRules.tryStrongBox(hasStrongBox = true, useStrongBox = false))
        assertFalse(StrongBoxRules.tryStrongBox(hasStrongBox = false, useStrongBox = true))
        assertFalse(StrongBoxRules.tryStrongBox(hasStrongBox = false, useStrongBox = false))
    }

    @Test
    fun aRetryCountsUpByOne() {
        assertEquals(1, StrongBoxRules.afterRetry(0))
        assertEquals(3, StrongBoxRules.afterRetry(2))
        assertEquals(8, StrongBoxRules.afterRetry(7))
    }

    @Test
    fun theSwitchTurnsOffAtThreeAndBeyond() {
        assertEquals(3, StrongBoxRules.TURN_OFF_AT)
        assertFalse(StrongBoxRules.turnsOff(0))
        assertFalse(StrongBoxRules.turnsOff(2))
        assertTrue(StrongBoxRules.turnsOff(3))
        assertTrue(StrongBoxRules.turnsOff(4))
    }

    @Test
    fun aStrongBoxAcceptResetsTheCounter() {
        assertEquals(0, StrongBoxRules.afterStrongBoxAccepted())
        assertFalse(StrongBoxRules.turnsOff(StrongBoxRules.afterStrongBoxAccepted()))
    }
}
