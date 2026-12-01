package app.keltkey.keystore

import app.keltkey.keystore.StrongBoxState.NOT_SUPPORTED
import app.keltkey.keystore.StrongBoxState.SUPPORTED
import app.keltkey.keystore.StrongBoxState.UNKNOWN
import app.keltkey.totp.TotpAlgorithm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StrongBoxStatesTest {

    @Test
    fun next_fromUnknown() {
        assertEquals(SUPPORTED, CapabilityRules.next(UNKNOWN, Outcome.PASSED))
        assertEquals(NOT_SUPPORTED, CapabilityRules.next(UNKNOWN, Outcome.FAILED_FINAL))
        assertEquals(UNKNOWN, CapabilityRules.next(UNKNOWN, Outcome.FAILED_TRANSIENT))
    }

    @Test
    fun next_supportedIsFrozen() {
        for (outcome in Outcome.entries) assertEquals(SUPPORTED, CapabilityRules.next(SUPPORTED, outcome))
    }

    @Test
    fun next_notSupportedIsFrozen() {
        for (outcome in Outcome.entries) assertEquals(NOT_SUPPORTED, CapabilityRules.next(NOT_SUPPORTED, outcome))
    }

    @Test
    fun afterOsChange_onlyNotSupportedGoesBack() {
        assertEquals(UNKNOWN, CapabilityRules.afterOsChange(UNKNOWN))
        assertEquals(SUPPORTED, CapabilityRules.afterOsChange(SUPPORTED))
        assertEquals(UNKNOWN, CapabilityRules.afterOsChange(NOT_SUPPORTED))
    }

    @Test
    fun afterRetest_everyStateGoesBack() {
        for (state in StrongBoxState.entries) assertEquals(UNKNOWN, CapabilityRules.afterRetest(state))
    }

    @Test
    fun triesStrongBox() {
        assertTrue(CapabilityRules.triesStrongBox(true, UNKNOWN))
        assertTrue(CapabilityRules.triesStrongBox(true, SUPPORTED))
        assertFalse(CapabilityRules.triesStrongBox(true, NOT_SUPPORTED))
        for (state in StrongBoxState.entries) assertFalse(CapabilityRules.triesStrongBox(false, state))
    }

    @Test
    fun isDefect_onlyAFailureWhileSupported() {
        assertTrue(CapabilityRules.isDefect(SUPPORTED, Outcome.FAILED_FINAL))
        assertTrue(CapabilityRules.isDefect(SUPPORTED, Outcome.FAILED_TRANSIENT))
        assertFalse(CapabilityRules.isDefect(SUPPORTED, Outcome.PASSED))
        for (state in listOf(UNKNOWN, NOT_SUPPORTED)) {
            for (outcome in Outcome.entries) assertFalse(CapabilityRules.isDefect(state, outcome))
        }
    }

    @Test
    fun keyKindOfAlgorithm() {
        assertEquals(KeyKind.HMAC_SHA1, KeyKind.of(TotpAlgorithm.SHA1))
        assertEquals(KeyKind.HMAC_SHA256, KeyKind.of(TotpAlgorithm.SHA256))
        assertEquals(KeyKind.HMAC_SHA512, KeyKind.of(TotpAlgorithm.SHA512))
    }

    private class Marked : Exception()

    /** [depth] levels in all; the innermost (level [depth]) is the [Marked] one. */
    private fun chain(depth: Int): Throwable {
        var t: Throwable = Marked()
        repeat(depth - 1) { t = RuntimeException(t) }
        return t
    }

    private val marked: (Throwable) -> Boolean? = { if (it is Marked) true else null }

    @Test
    fun transientInChain_depth1() {
        assertTrue(transientInChain(Marked(), marked))
    }

    @Test
    fun transientInChain_depth6() {
        assertTrue(transientInChain(chain(6), marked))
    }

    @Test
    fun transientInChain_notDepth7() {
        assertFalse(transientInChain(chain(7), marked))
    }

    @Test
    fun transientInChain_nullAndFalseAnswers() {
        assertFalse(transientInChain(RuntimeException(IllegalStateException()), { null }))
        assertFalse(transientInChain(Marked(), { false }))
    }

    @Test
    fun transientInChain_nested() {
        // A non-transient answer on an outer level does not hide a transient one further in.
        val e = IllegalStateException(RuntimeException(Marked()))
        val answers: (Throwable) -> Boolean? = {
            when (it) {
                is Marked -> true
                is IllegalStateException -> false
                else -> null
            }
        }
        assertTrue(transientInChain(e, answers))
    }

    // --- expiredInChain (app-check-on-use T6)

    /** `KeyStoreException.ERROR_KEY_OPERATION_EXPIRED`; the framework class is not available in JVM tests. */
    private val operationExpired = 15

    private class Coded(val code: Int, cause: Throwable? = null) : Exception(cause)

    /** [depth] levels in all; the innermost carries [code]. */
    private fun codedChain(depth: Int, code: Int): Throwable {
        var t: Throwable = Coded(code)
        repeat(depth - 1) { t = RuntimeException(t) }
        return t
    }

    private val codeOf: (Throwable) -> Int? = { (it as? Coded)?.code }

    @Test
    fun expiredInChain_depth0And5() {
        assertTrue(expiredInChain(Coded(operationExpired), operationExpired, codeOf))
        assertTrue(expiredInChain(codedChain(6, operationExpired), operationExpired, codeOf))
    }

    @Test
    fun expiredInChain_notAtDepth6() {
        assertFalse(expiredInChain(codedChain(7, operationExpired), operationExpired, codeOf))
    }

    @Test
    fun expiredInChain_otherCodesAndNull() {
        assertFalse(expiredInChain(Coded(4), operationExpired, codeOf))
        assertFalse(expiredInChain(RuntimeException(IllegalStateException()), operationExpired, codeOf))
        assertFalse(expiredInChain(Coded(operationExpired), operationExpired) { null })
    }
}
