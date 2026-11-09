package app.keltkey.ui.codes

import app.keltkey.ui.credentials.listCollator
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

/** Order, duplicate stamps and search of the Codes list (totp-codes §8.1; the stamps override M33). */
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
    fun everyDuplicateShowsItsStampTheOldestIncluded() {
        val list = sorted(
            code("GitHub", id = "g1", createdAt = 10),
            code("github", id = "g2", createdAt = 20),
            code("Gitlab", id = "l1", createdAt = 5),
            code("GITHUB", id = "g3", createdAt = 30),
        )
        assertEquals(setOf("g1", "g2", "g3"), duplicateStamps(list, UNNAMED_CODE, collator))
    }

    @Test
    fun duplicateStampsCountGhosts() {
        // One duplicate is in the trash: both still show their stamps (ghosts included).
        val list = sorted(code("Bank", id = "ghost", createdAt = 1, deletedAt = 100), code("Bank", id = "live", createdAt = 2))
        assertEquals(setOf("ghost", "live"), duplicateStamps(list, UNNAMED_CODE, collator))
    }

    @Test
    fun theLastEntryOfANameShowsNoStamp() {
        // Once the oldest is gone for good, the remaining one is no longer a duplicate.
        assertEquals(emptySet<String>(), duplicateStamps(sorted(code("Bank", id = "live", createdAt = 2)), UNNAMED_CODE, collator))
    }

    @Test
    fun accentsAndCaseCountAsTheSameName() {
        val list = sorted(code("Café", id = "a", createdAt = 1), code("cafe", id = "b", createdAt = 2))
        assertEquals(setOf("a", "b"), duplicateStamps(list, UNNAMED_CODE, collator))
    }

    @Test
    fun blankNamesShareTheUnnamedName() {
        val list = sorted(code("", id = "a", createdAt = 1), code(" ", id = "b", createdAt = 2), code("Unnamed code", id = "c", createdAt = 3))
        assertEquals(setOf("a", "b", "c"), duplicateStamps(list, UNNAMED_CODE, collator))
    }

    @Test
    fun uniqueNamesShowNoStamp() {
        assertEquals(emptySet<String>(), duplicateStamps(sorted(code("A"), code("B"), code("C")), UNNAMED_CODE, collator))
    }

    @Test
    fun aDifferentUsernameIsNoDuplicate() {
        val list = sorted(code("GitHub", id = "a", userName = "alice", createdAt = 1), code("GitHub", id = "b", userName = "bob", createdAt = 2))
        assertEquals(emptySet<String>(), duplicateStamps(list, UNNAMED_CODE, collator))
    }

    @Test
    fun duplicatesNeedNotBeAdjacentWithinAName() {
        // Sorted by creation time within the name: alice, bob, alice. Only the two alices are duplicates.
        val list = sorted(
            code("GitHub", id = "a1", userName = "alice", createdAt = 1),
            code("GitHub", id = "b", userName = "bob", createdAt = 2),
            code("github", id = "a2", userName = "Alice ", createdAt = 3),   // case and outer spaces do not count
        )
        assertEquals(setOf("a1", "a2"), duplicateStamps(list, UNNAMED_CODE, collator))
    }

    @Test
    fun aRunAtTheEndOfTheListIsStamped() {
        val list = sorted(code("A", id = "a"), code("Z", id = "z1", createdAt = 1), code("z", id = "z2", createdAt = 2))
        assertEquals(setOf("z1", "z2"), duplicateStamps(list, UNNAMED_CODE, collator))
    }

    @Test
    fun theStampIsLocalTimeToTheSecond() {
        val at = 1_794_234_779_000L                                                     // 2026-11-09T14:32:59Z
        assertEquals("20261109T14:32:59", creationStamp(at, ZoneOffset.UTC))
        assertEquals("20261109T15:32:59", creationStamp(at, ZoneId.of("Europe/Berlin")))
        assertEquals("20261110T03:32:59", creationStamp(at, ZoneId.of("Pacific/Auckland")))
    }

    @Test
    fun theStampUsesLatinDigitsInEveryLocale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"))
            assertEquals("20261109T14:32:59", creationStamp(1_794_234_779_000L, ZoneOffset.UTC))
        } finally {
            Locale.setDefault(previous)
        }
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
