package net.keltsch.keltkey.ui.credentials

import net.keltsch.keltkey.data.AttestationTag
import net.keltsch.keltkey.data.isAttested
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The tag → explanation mapping behind the Attested pill (design §12.1). A plain JVM test: the
 * enum is ordinary Kotlin holding `@StringRes` ints, so no Android or Compose runtime is involved.
 *
 * What this pins is M16: the two attested variants share one pill *label* and differ only in their
 * explanation *text*. Resource ints are compared with `assertTrue(a != b)` rather than
 * `assertNotEquals`, which would bind to the `(long, long)` overload.
 */
class PillExplanationTest {

    @Test
    fun ofAttestedMapsEachTagToItsOwnExplanation() {
        assertEquals(PillExplanation.ATTESTED, PillExplanation.ofAttested(AttestationTag.ANDROID_KEY))
        assertEquals(
            PillExplanation.ATTESTED_VIA_CLIENT,
            PillExplanation.ofAttested(AttestationTag.ANDROID_KEY_VIA_CLIENT),
        )
        assertNull(PillExplanation.ofAttested(AttestationTag.NONE))
    }

    @Test
    fun theTwoAttestedVariantsShareTheirLabelButNotTheirText() {
        val direct = PillExplanation.ATTESTED
        val viaClient = PillExplanation.ATTESTED_VIA_CLIENT
        // One "Attested" pill: the label resource is literally the same one (M16).
        assertEquals(direct.title, viaClient.title)
        assertTrue("the attested variants must not share one explanation", direct.body != viaClient.body)
    }

    @Test
    fun theAttestedPillAppearsExactlyWhereIsAttestedSaysSo() {
        // The presence rule stays tied to the shared predicate that also drives the `🪪` row
        // marker (R2.3), so the pill cannot drift away from the marker.
        for (tag in AttestationTag.entries) {
            assertEquals(tag.toString(), tag.isAttested, PillExplanation.ofAttested(tag) != null)
        }
    }

    @Test
    fun thereAreEightStatesWithEightDistinctTexts() {
        assertEquals(8, PillExplanation.entries.size)
        val bodies = PillExplanation.entries.map { it.body }
        assertEquals("every pill state needs its own text", bodies.size, bodies.distinct().size)
    }

    @Test
    fun ofTrashPicksTheGhostOrTheBrokenGhostSentence() {
        assertEquals(PillExplanation.DELETED, PillExplanation.ofTrash(hasKey = true))
        assertEquals(PillExplanation.DELETED_BROKEN, PillExplanation.ofTrash(hasKey = false))
    }

    @Test
    fun onlyTheDeletedSentencesTakeTheCountdown() {
        assertEquals(
            setOf(PillExplanation.DELETED, PillExplanation.DELETED_BROKEN),
            PillExplanation.entries.filter { it.takesCountdown }.toSet(),
        )
    }

    @Test
    fun onlyTheAttestedSentencesTakeTheAppName() {
        assertEquals(
            setOf(PillExplanation.ATTESTED, PillExplanation.ATTESTED_VIA_CLIENT),
            PillExplanation.entries.filter { it.takesAppName }.toSet(),
        )
    }

    @Test
    fun noSentenceTakesBothTheAppNameAndTheCountdown() {
        // The detail screen formats a body with one argument; two would leave a raw %1$s or a wrong one.
        assertTrue(PillExplanation.entries.none { it.takesAppName && it.takesCountdown })
    }

    @Test
    fun theTwoDeletedVariantsShareTheirLabel() {
        assertEquals(PillExplanation.DELETED.title, PillExplanation.DELETED_BROKEN.title)
    }
}
