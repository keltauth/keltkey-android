package net.keltsch.keltkey.ui.codes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Opening and closing rows of the Codes list (totp-codes M14, M21, M37, T26, §8.2). */
class OpenRowRulesTest {

    private fun shown(id: String, ghost: Boolean = false) =
        OpenRow.Code(id, code = "123456", expiresAt = 60_000, periodMillis = 30_000, ghost = ghost)

    @Test
    fun aTapOnTheOpenRowClosesIt() {
        assertEquals(TapResult.Close, onRowTap(shown("a"), code("A", id = "a")))
        assertEquals(TapResult.Close, onRowTap(OpenRow.Destroyed("b"), code("B", id = "b", hasKey = false)))
    }

    @Test
    fun aTapOnAClosedWorkingRowPrompts() {
        val r = onRowTap(null, code("A", id = "a"))
        assertTrue(r is TapResult.Prompt)
        assertEquals("a", (r as TapResult.Prompt).id)
    }

    @Test
    fun aTapOnAnotherRowPromptsForThatRow() {
        val r = onRowTap(shown("a"), code("B", id = "b"))
        assertTrue(r is TapResult.Prompt)
        assertEquals("b", (r as TapResult.Prompt).id)
    }

    @Test
    fun aTapOnAGhostPromptsLikeAnyRow() {
        val r = onRowTap(null, code("G", id = "g", deletedAt = 1))
        assertTrue(r is TapResult.Prompt)
    }

    @Test
    fun aTapOnABrokenRowOpensItDestroyedWithoutAPrompt() {
        val r = onRowTap(shown("a"), code("B", id = "b", hasKey = false))
        assertTrue(r is TapResult.OpenDestroyed)
        assertEquals("b", (r as TapResult.OpenDestroyed).id)
    }

    @Test
    fun aTapOnABrokenGhostOpensItDestroyedToo() {
        val r = onRowTap(null, code("B", id = "b", hasKey = false, deletedAt = 1))
        assertTrue(r is TapResult.OpenDestroyed)
    }

    @Test
    fun nothingOpenNeverCloses() {
        assertFalse(closesOnChange(null, emptyList()))
    }

    @Test
    fun anUnchangedEntryKeepsItsRowOpen() {
        assertFalse(closesOnChange(shown("a"), listOf(code("A", id = "a"))))
        assertFalse(closesOnChange(shown("g", ghost = true), listOf(code("G", id = "g", deletedAt = 1))))
        assertFalse(closesOnChange(OpenRow.Destroyed("b"), listOf(code("B", id = "b", hasKey = false))))
    }

    @Test
    fun aVanishedEntryClosesItsRow() {
        assertTrue(closesOnChange(shown("a"), listOf(code("Other", id = "x"))))
        assertTrue(closesOnChange(OpenRow.Destroyed("b"), emptyList()))
    }

    @Test
    fun trashingOrRestoringTheEntryClosesItsRow() {
        assertTrue(closesOnChange(shown("a"), listOf(code("A", id = "a", deletedAt = 1))))
        assertTrue(closesOnChange(shown("g", ghost = true), listOf(code("G", id = "g"))))
    }

    @Test
    fun losingTheKeyClosesAShownCode() {
        assertTrue(closesOnChange(shown("a"), listOf(code("A", id = "a", hasKey = false))))
    }

    @Test
    fun aDestroyedRowClosesWhenTheEntryHasAKeyAgain() {
        assertTrue(closesOnChange(OpenRow.Destroyed("b"), listOf(code("B", id = "b"))))
    }
}
