package net.keltsch.keltkey.ui.credentials

import net.keltsch.keltkey.data.AttestationTag
import net.keltsch.keltkey.data.CredentialEntity
import net.keltsch.keltkey.keystore.SecurityLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the Recently deleted section (passkey-trash M21–M24, T18, T19): which part a passkey is
 * shown in, the order inside the section, the search over both parts, the header's visibility and
 * count, and the expansion rule. Inputs are given already in list order (`sortForList`'s output).
 */
class CredentialListSectionsTest {

    @Test
    fun workingAndBrokenGoToTheMainList() {
        val sections = listSections(listOf(item("Working"), item("Broken", hasKey = false)), "")
        assertEquals(listOf("Working", "Broken"), ids(sections.main))
        assertTrue(sections.recentlyDeleted.isEmpty())
    }

    @Test
    fun ghostsAndBrokenGhostsGoToRecentlyDeleted() {
        val sections = listSections(
            listOf(item("Ghost", deletedAt = 20L), item("BrokenGhost", hasKey = false, deletedAt = 10L)),
            "",
        )
        assertTrue(sections.main.isEmpty())
        assertEquals(listOf("Ghost", "BrokenGhost"), ids(sections.recentlyDeleted))
    }

    @Test
    fun mainListKeepsTheGivenOrder() {
        val sections = listSections(listOf(item("Zeta"), item("Ghost", deletedAt = 1L), item("Alpha"), item("Mid")), "")
        assertEquals(listOf("Zeta", "Alpha", "Mid"), ids(sections.main))
    }

    @Test
    fun recentlyDeletedIsMostRecentFirst() {
        val sections = listSections(
            listOf(item("Ten", deletedAt = 10L), item("Thirty", deletedAt = 30L), item("Twenty", deletedAt = 20L)),
            "",
        )
        assertEquals(listOf("Thirty", "Twenty", "Ten"), ids(sections.recentlyDeleted))
    }

    @Test
    fun equalDeletionTimesKeepTheListOrder() {
        val sections = listSections(
            listOf(item("B", deletedAt = 5L), item("Newer", deletedAt = 9L), item("A", deletedAt = 5L), item("C", deletedAt = 5L)),
            "",
        )
        assertEquals(listOf("Newer", "B", "A", "C"), ids(sections.recentlyDeleted))
    }

    @Test
    fun searchFiltersBothParts() {
        val items = listOf(
            item("Bank", rpId = "bank.example"),
            item("Shop", rpId = "shop.example"),
            item("Bankrott", rpId = "other.example", deletedAt = 1L),
            item("Ghost", rpId = "ghost.example", deletedAt = 2L),
            item("Old", rpId = "login.bank.org", deletedAt = 3L),
        )
        val sections = listSections(items, "bank")
        assertEquals(listOf("Bank"), ids(sections.main))
        assertEquals(listOf("Old", "Bankrott"), ids(sections.recentlyDeleted))
    }

    @Test
    fun blankOrWhitespaceQueryKeepsEverything() {
        val items = listOf(item("Alpha"), item("Ghost", deletedAt = 1L))
        for (query in listOf("", "   ")) {
            val sections = listSections(items, query)
            assertEquals(listOf("Alpha"), ids(sections.main))
            assertEquals(listOf("Ghost"), ids(sections.recentlyDeleted))
        }
    }

    @Test
    fun trashIsHiddenWithoutGhosts() {
        val sections = listSections(listOf(item("Alpha"), item("Broken", hasKey = false)), "")
        assertFalse(sections.showsTrash)
        assertEquals(0, sections.trashCount)
    }

    @Test
    fun trashIsHiddenWhenNoGhostMatches() {
        val sections = listSections(listOf(item("Alpha"), item("Ghost", deletedAt = 1L)), "alp")
        assertFalse(sections.showsTrash)
        assertEquals(0, sections.trashCount)
    }

    @Test
    fun countIsTheGhostRowsShown() {
        val items = listOf(
            item("Bank One", deletedAt = 1L),
            item("Bank Two", deletedAt = 2L),
            item("Shop", deletedAt = 3L),
        )
        assertEquals(3, listSections(items, "").trashCount)
        val sections = listSections(items, "bank")
        assertTrue(sections.showsTrash)
        assertEquals(2, sections.trashCount)
    }

    @Test
    fun onlyGhostsMeansNoPasskeysOutsideTrashAlsoUnderAQuery() {
        val items = listOf(item("Ghost", deletedAt = 1L), item("BrokenGhost", hasKey = false, deletedAt = 2L))
        assertTrue(listSections(items, "").noPasskeysOutsideTrash)
        assertTrue(listSections(items, "ghost").noPasskeysOutsideTrash)
        assertTrue(listSections(items, "nothing").noPasskeysOutsideTrash)
    }

    @Test
    fun aWorkingPasskeyMeansPasskeysOutsideTrash() {
        val items = listOf(item("Alpha"), item("Ghost", deletedAt = 1L))
        assertFalse(listSections(items, "").noPasskeysOutsideTrash)
        assertFalse(listSections(items, "ghost").noPasskeysOutsideTrash)
        assertFalse(listSections(listOf(item("Broken", hasKey = false)), "").noPasskeysOutsideTrash)
    }

    @Test
    fun nothingMatchesOnlyWhenBothPartsAreEmpty() {
        val items = listOf(item("Alpha"), item("Ghost", deletedAt = 1L))
        assertFalse(listSections(items, "").nothingMatches)
        assertFalse(listSections(items, "alp").nothingMatches)
        assertFalse(listSections(items, "gho").nothingMatches)
        assertTrue(listSections(items, "xyz").nothingMatches)
    }

    @Test
    fun blankQueryIsNoSearch() {
        assertFalse(isSearchActive(""))
        assertFalse(isSearchActive("   "))
        assertTrue(isSearchActive("a"))
    }

    @Test
    fun sectionFollowsTheUserWithoutSearch() {
        assertFalse(trashSectionExpanded(userExpanded = false, query = ""))
        assertTrue(trashSectionExpanded(userExpanded = true, query = ""))
        assertFalse(trashSectionExpanded(userExpanded = false, query = "  "))
    }

    @Test
    fun searchForcesTheSectionOpen() {
        assertTrue(trashSectionExpanded(userExpanded = false, query = "a"))
        assertTrue(trashSectionExpanded(userExpanded = true, query = "a"))
    }

    @Test
    fun headerTogglesOnlyWithoutSearch() {
        assertTrue(trashHeaderToggles(""))
        assertTrue(trashHeaderToggles("   "))
        assertFalse(trashHeaderToggles("a"))
    }

    @Test
    fun rowKeyDiffersBetweenTheParts() {
        val main = setOf(rowKey(item("A", id = "abc")), rowKey(item("A", id = "abc", hasKey = false)))
        val trash = setOf(
            rowKey(item("A", id = "abc", deletedAt = 1L)),
            rowKey(item("A", id = "abc", hasKey = false, deletedAt = 1L)),
        )
        assertEquals(setOf("abc"), main)
        assertEquals(1, trash.size)
        assertTrue(trash.single() != "abc")
    }

    @Test
    fun rowKeysNeverCollideWithTheOtherListKeys() {
        val keys = listOf(rowKey(item("A", id = "empty")), rowKey(item("A", id = "recently-deleted", deletedAt = 1L)))
        assertFalse("§empty" in keys)
        assertFalse("§recently-deleted" in keys)
    }

    @Test
    fun rowKeysAreUniqueAcrossBothParts() {
        val items = listOf(
            item("A"), item("B", hasKey = false), item("C", deletedAt = 1L), item("D", hasKey = false, deletedAt = 2L),
        )
        val sections = listSections(items, "")
        val keys = (sections.main + sections.recentlyDeleted).map(::rowKey)
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun aPasskeyIsInExactlyOnePartAndTheCountMatchesTheRows() {
        val working = item("X", id = "x")
        val ghost = item("X", id = "x", deletedAt = 5L)
        for ((x, inTrash) in listOf(working to false, ghost to true)) {
            val sections = listSections(listOf(item("Other"), x, item("Old", deletedAt = 1L)), "")
            assertEquals(!inTrash, "x" in ids(sections.main))
            assertEquals(inTrash, "x" in ids(sections.recentlyDeleted))
            assertEquals(sections.recentlyDeleted.size, sections.trashCount)
            assertEquals(if (inTrash) 2 else 1, sections.trashCount)
        }
    }

    private fun ids(items: List<CredentialItem>) = items.map { it.entity.credentialId }

    private fun item(
        displayName: String,
        rpId: String = "site.test",
        userName: String = "user",
        userDisplayName: String = "",
        createdAt: Long = 0L,
        id: String = displayName,
        deletedAt: Long? = null,
        hasKey: Boolean = true,
    ) = CredentialItem(
        CredentialEntity(
            credentialId = id,
            keystoreAlias = "alias-$id",
            rpId = rpId,
            rpName = rpId,
            userHandle = byteArrayOf(1),
            userName = userName,
            userDisplayName = userDisplayName,
            createdAt = createdAt,
            lastUsedAt = null,
            signCount = 0L,
            securityLevel = SecurityLevel.STRONGBOX,
            aaguid = "00000000-0000-0000-0000-000000000000",
            attestation = AttestationTag.NONE,
            displayName = displayName,
            icon = null,
            deletedAt = deletedAt,
        ),
        hasKey = hasKey,
        icon = null,
    )
}
