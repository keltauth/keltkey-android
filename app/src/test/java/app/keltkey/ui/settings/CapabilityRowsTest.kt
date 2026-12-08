package app.keltkey.ui.settings

import app.keltkey.keystore.StrongBoxState
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The rows of Hardware capabilities (strongbox-self-test M10; insecure-build M6, T10): StrongBox, else the TEE, or
 * Software when the kind's TEE test key was put into software; testing or unknown while the state is unknown.
 */
class CapabilityRowsTest {

    private val booleans = listOf(false, true)

    @Test
    fun everyCombinationHasItsRow() {
        for (state in StrongBoxState.entries) for (inSoftware in booleans) for (probeRunning in booleans) {
            val expected = when (state) {
                StrongBoxState.SUPPORTED -> CapabilityShown.STRONGBOX
                StrongBoxState.NOT_SUPPORTED -> if (inSoftware) CapabilityShown.SOFTWARE else CapabilityShown.TEE
                StrongBoxState.UNKNOWN -> if (probeRunning) CapabilityShown.TESTING else CapabilityShown.UNKNOWN
            }
            assertEquals("($state, $inSoftware, $probeRunning)", expected, capabilityShown(state, inSoftware, probeRunning))
        }
    }

    @Test
    fun softwareShowsOnlyForAKindWithoutStrongBox() {
        assertEquals(CapabilityShown.SOFTWARE, capabilityShown(StrongBoxState.NOT_SUPPORTED, inSoftware = true, probeRunning = false))
        assertEquals(CapabilityShown.TEE, capabilityShown(StrongBoxState.NOT_SUPPORTED, inSoftware = false, probeRunning = true))
        assertEquals(CapabilityShown.STRONGBOX, capabilityShown(StrongBoxState.SUPPORTED, inSoftware = true, probeRunning = false))
        assertEquals(CapabilityShown.TESTING, capabilityShown(StrongBoxState.UNKNOWN, inSoftware = true, probeRunning = true))
    }
}
