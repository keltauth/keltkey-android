package app.keltkey.provider

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The create query's decision (welcome-gate-info-page §5.1, T2; tee-hardware-gate T9). What this pins is
 * M5: KeltKey offers a create entry only for a well-formed passkey request after the welcome was accepted
 * and while the TEE gate is not closed, and a non-passkey or malformed request keeps its own answer
 * whatever the gate and the acceptance; a closed TEE gate comes before the acceptance (tee-hardware-gate
 * M5, §8.1).
 */
class CreateOfferTest {

    private val booleans = listOf(false, true)

    private fun forEachCombination(check: (passkey: Boolean, wellFormed: Boolean, closed: Boolean, accepted: Boolean) -> Unit) {
        for (passkey in booleans) for (wellFormed in booleans) for (closed in booleans) for (accepted in booleans) {
            check(passkey, wellFormed, closed, accepted)
        }
    }

    private fun expected(passkey: Boolean, wellFormed: Boolean, closed: Boolean, accepted: Boolean): CreateOffer = when {
        !passkey -> CreateOffer.NOT_PASSKEY
        !wellFormed -> CreateOffer.MALFORMED
        closed -> CreateOffer.TEE_GATE_CLOSED
        !accepted -> CreateOffer.NOT_ACCEPTED
        else -> CreateOffer.ENTRY
    }

    @Test
    fun everyCombinationHasItsAnswer() {
        var count = 0
        forEachCombination { passkey, wellFormed, closed, accepted ->
            count++
            assertEquals(
                "($passkey, $wellFormed, $closed, $accepted)",
                expected(passkey, wellFormed, closed, accepted),
                createOffer(passkey, wellFormed, closed, accepted),
            )
        }
        assertEquals(16, count)
    }

    @Test
    fun anEntryIsOfferedOnlyForAnAcceptedWellFormedPasskeyRequestWithTheGateNotClosed() {
        forEachCombination { passkey, wellFormed, closed, accepted ->
            assertEquals(
                "($passkey, $wellFormed, $closed, $accepted)",
                passkey && wellFormed && !closed && accepted,
                createOffer(passkey, wellFormed, closed, accepted) == CreateOffer.ENTRY,
            )
        }
    }

    @Test
    fun aNonPasskeyRequestIsAlwaysIgnored() {
        forEachCombination { passkey, wellFormed, closed, accepted ->
            assertEquals(
                "($passkey, $wellFormed, $closed, $accepted)",
                !passkey,
                createOffer(passkey, wellFormed, closed, accepted) == CreateOffer.NOT_PASSKEY,
            )
        }
    }

    @Test
    fun aMalformedPasskeyRequestIsMalformedWhateverTheGateAndTheAcceptance() {
        forEachCombination { passkey, wellFormed, closed, accepted ->
            assertEquals(
                "($passkey, $wellFormed, $closed, $accepted)",
                passkey && !wellFormed,
                createOffer(passkey, wellFormed, closed, accepted) == CreateOffer.MALFORMED,
            )
        }
    }

    @Test
    fun aClosedTeeGateGetsNoEntryWhateverTheAcceptance() {
        forEachCombination { passkey, wellFormed, closed, accepted ->
            assertEquals(
                "($passkey, $wellFormed, $closed, $accepted)",
                passkey && wellFormed && closed,
                createOffer(passkey, wellFormed, closed, accepted) == CreateOffer.TEE_GATE_CLOSED,
            )
        }
    }

    @Test
    fun aWellFormedPasskeyRequestBeforeAcceptanceGetsNoEntry() {
        forEachCombination { passkey, wellFormed, closed, accepted ->
            assertEquals(
                "($passkey, $wellFormed, $closed, $accepted)",
                passkey && wellFormed && !closed && !accepted,
                createOffer(passkey, wellFormed, closed, accepted) == CreateOffer.NOT_ACCEPTED,
            )
        }
    }
}
