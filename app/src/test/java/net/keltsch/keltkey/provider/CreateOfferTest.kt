package net.keltsch.keltkey.provider

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The create query's decision (welcome-gate-info-page §5.1, T2). What this pins is M5: KeltKey
 * offers a create entry only for a well-formed passkey request after the welcome was accepted,
 * and a non-passkey or malformed request keeps its own answer whatever the acceptance.
 */
class CreateOfferTest {

    private val booleans = listOf(false, true)

    private fun forEachCombination(check: (passkey: Boolean, wellFormed: Boolean, accepted: Boolean) -> Unit) {
        for (passkey in booleans) for (wellFormed in booleans) for (accepted in booleans) {
            check(passkey, wellFormed, accepted)
        }
    }

    @Test
    fun everyCombinationHasItsAnswer() {
        val expected = mapOf(
            Triple(false, false, false) to CreateOffer.NOT_PASSKEY,
            Triple(false, false, true) to CreateOffer.NOT_PASSKEY,
            Triple(false, true, false) to CreateOffer.NOT_PASSKEY,
            Triple(false, true, true) to CreateOffer.NOT_PASSKEY,
            Triple(true, false, false) to CreateOffer.MALFORMED,
            Triple(true, false, true) to CreateOffer.MALFORMED,
            Triple(true, true, false) to CreateOffer.NOT_ACCEPTED,
            Triple(true, true, true) to CreateOffer.ENTRY,
        )
        assertEquals(8, expected.size)
        for ((input, offer) in expected) {
            assertEquals(input.toString(), offer, createOffer(input.first, input.second, input.third))
        }
    }

    @Test
    fun anEntryIsOfferedOnlyForAnAcceptedWellFormedPasskeyRequest() {
        forEachCombination { passkey, wellFormed, accepted ->
            assertEquals(
                "($passkey, $wellFormed, $accepted)",
                passkey && wellFormed && accepted,
                createOffer(passkey, wellFormed, accepted) == CreateOffer.ENTRY,
            )
        }
    }

    @Test
    fun aNonPasskeyRequestIsAlwaysIgnored() {
        forEachCombination { passkey, wellFormed, accepted ->
            assertEquals(
                "($passkey, $wellFormed, $accepted)",
                !passkey,
                createOffer(passkey, wellFormed, accepted) == CreateOffer.NOT_PASSKEY,
            )
        }
    }

    @Test
    fun aMalformedPasskeyRequestIsMalformedWhateverTheAcceptance() {
        forEachCombination { passkey, wellFormed, accepted ->
            assertEquals(
                "($passkey, $wellFormed, $accepted)",
                passkey && !wellFormed,
                createOffer(passkey, wellFormed, accepted) == CreateOffer.MALFORMED,
            )
        }
    }

    @Test
    fun aWellFormedPasskeyRequestBeforeAcceptanceGetsNoEntry() {
        forEachCombination { passkey, wellFormed, accepted ->
            assertEquals(
                "($passkey, $wellFormed, $accepted)",
                passkey && wellFormed && !accepted,
                createOffer(passkey, wellFormed, accepted) == CreateOffer.NOT_ACCEPTED,
            )
        }
    }
}
