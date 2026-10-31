package net.keltsch.keltkey.ui.codes

import net.keltsch.keltkey.ui.credentials.listCollator
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

/** Order, same-name dates and search of the Codes list (totp-codes M33, §8.1). */
class CodeListOrderTest {

    private val collator = listCollator(Locale.GERMAN)

    private fun sorted(vararg items: CodeItem) = sortCodes(items.toList(), UNNAMED_CODE, collator)

    private fun ids(items: List<CodeItem>) = items.map { it.entity.id }

    @Test
    fun sortsByNameIgnoringCase() {
        assertEquals(listOf("Alpha", "beta", "gamma"), ids(sorted(code("beta"), code("Alpha"), code("gamma"))))
    }

    @Test
    fun umlautsSortWithTheirBaseLetter() {
        assertEquals(
            listOf("Apfel", "Ärzte", "Bank", "Zeta"),
            ids(sorted(code("Zeta"), code("Ärzte"), code("Apfel"), code("Bank"))),
        )
    }

    @Test
    fun aBlankNameSortsAsUnnamedCode() {
        assertEquals(
            listOf("t", "blank", "v"),
            ids(sorted(code("Vault", id = "v"), code("", id = "blank"), code("Tresor", id = "t"))),
        )
    }

    @Test
    fun tiesBreakOnCreationTimeAscending() {
        assertEquals(
            listOf("early", "mid", "late"),
            ids(sorted(code("Site", id = "late", createdAt = 30), code("site", id = "early", createdAt = 10), code("SITE", id = "mid", createdAt = 20))),
        )
    }

    @Test
    fun theUsernameDoesNotBreakTies() {
        assertEquals(
            listOf("b-first", "a-second"),
            ids(sorted(code("Site", id = "a-second", userName = "alice", createdAt = 2), code("Site", id = "b-first", userName = "zed", createdAt = 1))),
        )
    }

    @Test
    fun everySameNameEntryButTheOldestShowsItsDate() {
        val list = sorted(
            code("GitHub", id = "g1", createdAt = 10),
            code("github", id = "g2", createdAt = 20),
            code("Gitlab", id = "l1", createdAt = 5),
            code("GITHUB", id = "g3", createdAt = 30),
        )
        assertEquals(setOf("g2", "g3"), sameNameDates(list, UNNAMED_CODE, collator))
    }

    @Test
    fun sameNameDatesCountGhosts() {
        // The older entry is in the trash: the newer one still shows its date (M33, ghosts included).
        val list = sorted(code("Bank", id = "ghost", createdAt = 1, deletedAt = 100), code("Bank", id = "live", createdAt = 2))
        assertEquals(setOf("live"), sameNameDates(list, UNNAMED_CODE, collator))
        val ghostNewer = sorted(code("Bank", id = "live", createdAt = 1), code("Bank", id = "ghost", createdAt = 2, deletedAt = 100))
        assertEquals(setOf("ghost"), sameNameDates(ghostNewer, UNNAMED_CODE, collator))
    }

    @Test
    fun accentsAndCaseCountAsTheSameName() {
        val list = sorted(code("Café", id = "a", createdAt = 1), code("cafe", id = "b", createdAt = 2))
        assertEquals(setOf("b"), sameNameDates(list, UNNAMED_CODE, collator))
    }

    @Test
    fun blankNamesShareTheUnnamedName() {
        val list = sorted(code("", id = "a", createdAt = 1), code(" ", id = "b", createdAt = 2), code("Unnamed code", id = "c", createdAt = 3))
        assertEquals(setOf("b", "c"), sameNameDates(list, UNNAMED_CODE, collator))
    }

    @Test
    fun uniqueNamesShowNoDate() {
        assertEquals(emptySet<String>(), sameNameDates(sorted(code("A"), code("B"), code("C")), UNNAMED_CODE, collator))
    }

    @Test
    fun searchMatchesNameIssuerAndDomain() {
        val items = listOf(
            code("Work mail", id = "name"),
            code("x", id = "issuer", issuer = "Example Corp"),
            code("y", id = "domain", domain = "login.example.org"),
            code("z", id = "none"),
        )
        assertEquals(listOf("name"), ids(filterCodes(items, "mail")))
        assertEquals(listOf("issuer"), ids(filterCodes(items, "corp")))
        assertEquals(listOf("domain"), ids(filterCodes(items, "example.org")))
        assertEquals(listOf("issuer", "domain"), ids(filterCodes(items, "example")))
    }

    @Test
    fun searchNeverMatchesTheUsername() {
        assertEquals(emptyList<String>(), ids(filterCodes(listOf(code("Bank", userName = "alice@example.com")), "alice")))
    }

    @Test
    fun searchIsTrimmedAndCaseAndDiacriticInsensitive() {
        val items = listOf(code("Ärzte", id = "a"), code("Bank", id = "b"))
        assertEquals(listOf("a"), ids(filterCodes(items, "  arzte ")))
        assertEquals(listOf("b"), ids(filterCodes(items, "BANK")))
    }

    @Test
    fun aBlankQueryKeepsEveryItem() {
        val items = listOf(code("A"), code("B"))
        assertEquals(ids(items), ids(filterCodes(items, "")))
        assertEquals(ids(items), ids(filterCodes(items, "   ")))
    }
}
