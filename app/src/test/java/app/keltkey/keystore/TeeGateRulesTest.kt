package app.keltkey.keystore

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The TEE gate's rules (tee-hardware-gate §3.1, §13.1, T1). What this pins is M3, M4, M8: the gate is open
 * with the bypass file or once all four kinds passed in the TEE, closed only after a failure in this
 * process without the bypass file and without all four passed, and testing otherwise; and M2, T3: a TEE
 * phase tests the kinds without a stored success, in KeyKind order.
 */
class TeeGateRulesTest {

    /** Every subset of the four kinds. */
    private val subsets: List<Set<KeyKind>> = (0 until (1 shl KeyKind.entries.size)).map { mask ->
        KeyKind.entries.filterIndexed { i, _ -> mask and (1 shl i) != 0 }.toSet()
    }

    private val booleans = listOf(false, true)

    @Test
    fun everyCombinationHasItsState() {
        assertEquals(16, subsets.size)
        for (bypass in booleans) for (passed in subsets) for (failed in booleans) {
            val all = passed.size == KeyKind.entries.size
            val expected = when {
                bypass || all -> TeeGateState.OPEN
                failed -> TeeGateState.CLOSED
                else -> TeeGateState.TESTING
            }
            assertEquals("($bypass, $passed, $failed)", expected, teeGateState(bypass, passed, failed))
        }
    }

    @Test
    fun theBypassFileAlwaysOpensTheGate() {
        for (passed in subsets) for (failed in booleans) {
            assertEquals("($passed, $failed)", TeeGateState.OPEN, teeGateState(true, passed, failed))
        }
    }

    @Test
    fun aTeePhaseTestsTheMissingKindsInKeyKindOrder() {
        for (passed in subsets) {
            assertEquals(passed.toString(), KeyKind.entries.filter { it !in passed }, teeKindsToTest(passed))
        }
        assertEquals(KeyKind.entries, teeKindsToTest(emptySet()))
        assertEquals(emptyList<KeyKind>(), teeKindsToTest(KeyKind.entries.toSet()))
        assertEquals(
            listOf(KeyKind.HMAC_SHA1, KeyKind.HMAC_SHA512),
            teeKindsToTest(setOf(KeyKind.PASSKEY, KeyKind.HMAC_SHA256)),
        )
    }
}
