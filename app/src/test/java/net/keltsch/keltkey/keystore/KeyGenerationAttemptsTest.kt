package net.keltsch.keltkey.keystore

import net.keltsch.keltkey.authenticator.AuthenticatorException
import net.keltsch.keltkey.authenticator.AuthenticatorException.Reason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class KeyGenerationAttemptsTest {
    /** One attempt: (strongBox, challenge != null). */
    private data class Call(val strongBox: Boolean, val attested: Boolean)

    private val sbCh = Call(strongBox = true, attested = true)
    private val sb = Call(strongBox = true, attested = false)
    private val teeCh = Call(strongBox = false, attested = true)
    private val tee = Call(strongBox = false, attested = false)

    /** A level failure (stand-in for ProviderException, see isStrongBoxLevelFailure). */
    private fun levelFailure() = IllegalStateException("level")

    private inner class Harness(private val failures: Map<Call, Exception>) : KeyGenerationEvents {
        val calls = mutableListOf<Call>()
        val challenges = mutableListOf<ByteArray?>()
        var deletes = 0
        val attestedFailed = mutableListOf<Boolean>()
        val strongBoxFallbacks = mutableListOf<Exception>()
        val teeFailures = mutableListOf<Exception>()

        override fun attestedAttemptFailed(strongBox: Boolean, e: Exception) { attestedFailed += strongBox }
        override fun strongBoxFallback(e: Exception) { strongBoxFallbacks += e }
        override fun teeFailed(e: Exception) { teeFailures += e }

        fun run(wantStrongBox: Boolean, challenge: ByteArray?): AttemptResult = runKeyGenerationAttempts(
            wantStrongBox,
            challenge,
            attempt = { strongBox, ch ->
                val call = Call(strongBox, ch != null)
                calls += call
                challenges += ch
                failures[call]?.let { throw it }
            },
            delete = { deletes++ },
            isStrongBoxLevelFailure = { it is IllegalStateException },
            events = this,
        )
    }

    private val challenge = ByteArray(32) { it.toByte() }

    @Test
    fun a_noChallengeStrongBoxOk() {
        val h = Harness(emptyMap())
        val r = h.run(wantStrongBox = true, challenge = null)
        assertEquals(listOf(sb), h.calls)
        assertTrue(r.strongBox)
        assertFalse(r.attested)
        assertEquals(0, h.deletes)
    }

    @Test
    fun b_challengeStrongBoxAttestedOk() {
        val h = Harness(emptyMap())
        val r = h.run(wantStrongBox = true, challenge = challenge)
        assertEquals(listOf(sbCh), h.calls)
        assertTrue(r.strongBox)
        assertTrue(r.attested)
        assertEquals(0, h.deletes)
        assertTrue(h.attestedFailed.isEmpty())
    }

    @Test
    fun c_strongBoxAttestationFailsKeyStaysInStrongBox() {
        val h = Harness(mapOf(sbCh to RuntimeException("attest")))
        val r = h.run(wantStrongBox = true, challenge = challenge)
        assertEquals(listOf(sbCh, sb), h.calls)
        assertTrue(r.strongBox)
        assertFalse(r.attested)
        assertEquals(1, h.deletes)
        assertEquals(listOf(true), h.attestedFailed)
        assertTrue(h.strongBoxFallbacks.isEmpty())
        assertTrue(h.teeFailures.isEmpty())
    }

    @Test
    fun d_strongBoxUnusableTeeAttestedOk() {
        val h = Harness(mapOf(sbCh to RuntimeException("attest"), sb to levelFailure()))
        val r = h.run(wantStrongBox = true, challenge = challenge)
        assertEquals(listOf(sbCh, sb, teeCh), h.calls)
        assertFalse(r.strongBox)
        assertTrue(r.attested)
        assertEquals(2, h.deletes)
        assertEquals(listOf(true), h.attestedFailed)
        assertEquals(1, h.strongBoxFallbacks.size)
    }

    @Test
    fun e_allFourFail() {
        val teeError = IllegalArgumentException("tee")
        val h = Harness(
            mapOf(
                sbCh to RuntimeException("attest"), sb to levelFailure(),
                teeCh to RuntimeException("tee attest"), tee to teeError,
            ),
        )
        try {
            h.run(wantStrongBox = true, challenge = challenge)
            fail("expected AuthenticatorException")
        } catch (e: AuthenticatorException) {
            assertEquals(Reason.KeyGenerationFailed, e.reason)
            assertSame(teeError, e.cause)
        }
        assertEquals(listOf(sbCh, sb, teeCh, tee), h.calls)
        assertEquals(4, h.deletes)
        assertEquals(listOf(true, false), h.attestedFailed)
        assertEquals(1, h.strongBoxFallbacks.size)
        assertEquals(listOf<Exception>(teeError), h.teeFailures)
    }

    @Test
    fun f_noStrongBoxOnlyTee() {
        val ok = Harness(emptyMap())
        val r = ok.run(wantStrongBox = false, challenge = challenge)
        assertEquals(listOf(teeCh), ok.calls)
        assertFalse(r.strongBox)
        assertTrue(r.attested)

        val fallback = Harness(mapOf(teeCh to RuntimeException("tee attest")))
        val r2 = fallback.run(wantStrongBox = false, challenge = challenge)
        assertEquals(listOf(teeCh, tee), fallback.calls)
        assertFalse(r2.strongBox)
        assertFalse(r2.attested)
        assertEquals(1, fallback.deletes)
        assertEquals(listOf(false), fallback.attestedFailed)
    }

    @Test
    fun g_nonLevelStrongBoxExceptionPropagates() {
        val other = IllegalArgumentException("other")
        val h = Harness(mapOf(sb to other))
        try {
            h.run(wantStrongBox = true, challenge = null)
            fail("expected IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            assertSame(other, e)
        }
        assertEquals(listOf(sb), h.calls)
        assertEquals(1, h.deletes)
        assertTrue(h.strongBoxFallbacks.isEmpty())
        assertTrue(h.teeFailures.isEmpty())
    }

    @Test
    fun h_noChallengeKeepsGoal1Sequence() {
        val scripts = listOf(
            emptyMap<Call, Exception>() to listOf(sb),
            mapOf<Call, Exception>(sb to levelFailure()) to listOf(sb, tee),
            mapOf(sb to levelFailure(), tee to RuntimeException("tee")) to listOf(sb, tee),
        )
        for ((failures, expected) in scripts) {
            val h = Harness(failures)
            try {
                val r = h.run(wantStrongBox = true, challenge = null)
                assertFalse(r.attested)
            } catch (e: AuthenticatorException) {
                assertEquals(Reason.KeyGenerationFailed, e.reason)
            }
            assertEquals(expected, h.calls)
            assertTrue(h.challenges.all { it == null })
            assertTrue(h.attestedFailed.isEmpty())
        }
        val teeOnly = Harness(emptyMap())
        teeOnly.run(wantStrongBox = false, challenge = null)
        assertEquals(listOf(tee), teeOnly.calls)
    }

    @Test
    fun i_challengeIsPassedAsTheSameInstance() {
        val h = Harness(mapOf(sbCh to RuntimeException("attest"), sb to levelFailure()))
        h.run(wantStrongBox = true, challenge = challenge)
        val passed = h.challenges.filterNotNull()
        assertEquals(2, passed.size)
        passed.forEach { assertSame(challenge, it) }
    }
}
