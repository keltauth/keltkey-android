package app.keltkey.keystore

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The TEE gate's rules (tee-hardware-gate §3.1, §13.1, T1; insecure-build M1, M3, T6). What this pins is
 * tee-hardware-gate M3, M4 and insecure-build M3: the gate is open in the insecure build or once all four kinds
 * passed in the TEE, closed only after a failure in this process outside the insecure build and without all four
 * passed, and testing otherwise; and tee-hardware-gate M2, T3: a TEE phase tests the kinds without a stored
 * success, in KeyKind order.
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
        for (insecure in booleans) for (passed in subsets) for (failed in booleans) {
            val all = passed.size == KeyKind.entries.size
            val expected = when {
                insecure || all -> TeeGateState.OPEN
                failed -> TeeGateState.CLOSED
                else -> TeeGateState.TESTING
            }
            assertEquals("($insecure, $passed, $failed)", expected, teeGateState(insecure, passed, failed))
        }
    }

    @Test
    fun theInsecureBuildAlwaysOpensTheGate() {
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
