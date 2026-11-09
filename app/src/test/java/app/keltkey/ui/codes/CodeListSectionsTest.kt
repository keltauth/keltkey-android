package app.keltkey.ui.codes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Codes list's own sections and row keys (totp-codes M20, M28, §8.1). */
class CodeListSectionsTest {

    private fun ids(items: List<CodeItem>) = items.map { it.entity.id }

    @Test
    fun ghostsGoToRecentlyDeletedAndTheRestToTheMainList() {
        val s = codeSections(
            listOf(code("A"), code("B", deletedAt = 5), code("C", hasKey = false), code("D", hasKey = false, deletedAt = 7)),
            "",
        )
        assertEquals(listOf("A", "C"), ids(s.main))
        assertEquals(listOf("D", "B"), ids(s.recentlyDeleted))
    }

    @Test
    fun recentlyDeletedIsMostRecentFirstAndStableOnTies() {
        val s = codeSections(
            listOf(code("A", deletedAt = 10), code("B", deletedAt = 30), code("C", deletedAt = 20), code("D", deletedAt = 30)),
            "",
        )
        assertEquals(listOf("B", "D", "C", "A"), ids(s.recentlyDeleted))
    }

    @Test
    fun theQueryAppliesToBothParts() {
        val s = codeSections(listOf(code("Bank"), code("Mail"), code("Bank old", deletedAt = 1), code("Mail old", deletedAt = 2)), "bank")
        assertEquals(listOf("Bank"), ids(s.main))
        assertEquals(listOf("Bank old"), ids(s.recentlyDeleted))
    }

    @Test
    fun theTrashHeaderShowsOnlyWithAGhostAndCountsTheShownRows() {
        val none = codeSections(listOf(code("A")), "")
        assertFalse(none.showsTrash)
        assertEquals(0, none.trashCount)
        val two = codeSections(listOf(code("A"), code("B", deletedAt = 1), code("C", deletedAt = 2)), "")
        assertTrue(two.showsTrash)
        assertEquals(2, two.trashCount)
    }

    @Test
    fun noCodesOutsideTrashIgnoresTheQuery() {
        assertTrue(codeSections(emptyList(), "").noCodesOutsideTrash)
        assertTrue(codeSections(listOf(code("A", deletedAt = 1)), "").noCodesOutsideTrash)
        assertFalse(codeSections(listOf(code("A")), "zzz").noCodesOutsideTrash)
    }

    @Test
    fun nothingMatchesWhenBothPartsAreEmpty() {
        assertTrue(codeSections(listOf(code("A"), code("B", deletedAt = 1)), "zzz").nothingMatches)
        assertFalse(codeSections(listOf(code("A"), code("B", deletedAt = 1)), "b").nothingMatches)
    }

    @Test
    fun aGhostRowKeyCarriesItsPart() {
        assertEquals("abc", codeRowKey(code("A", id = "abc")))
        assertEquals("abc", codeRowKey(code("A", id = "abc", hasKey = false)))
        assertEquals("§deleted/abc", codeRowKey(code("A", id = "abc", deletedAt = 1)))
        assertEquals("§deleted/abc", codeRowKey(code("A", id = "abc", deletedAt = 1, hasKey = false)))
    }

    @Test
    fun aSavedRowTheQueryKeepsIsListed() {
        assertEquals(SavedRow.LISTED, savedRowPlace(listOf(code("Bank"), code("Mail")), "Bank", "ban"))
    }

    @Test
    fun aSavedRowTheQueryDropsIsHiddenByFilter() {
        assertEquals(SavedRow.HIDDEN_BY_FILTER, savedRowPlace(listOf(code("Bank"), code("Mail")), "Mail", "ban"))
    }

    @Test
    fun aSavedIdNotInTheListIsNotFound() {
        assertEquals(SavedRow.NOT_FOUND, savedRowPlace(listOf(code("Bank")), "Mail", ""))
    }

    @Test
    fun theFixedKeysCannotCollideWithRows() {
        assertEquals("§empty", CODES_EMPTY_KEY)
        assertEquals("§recently-deleted", CODES_TRASH_HEADER_KEY)
    }
}
