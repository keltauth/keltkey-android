package net.keltsch.keltkey.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The editor's rules (favicon-display-name D8, T12, design §7, AC 6). Pure JVM tests. */
class DisplayNameRulesTest {

    private fun check(s: String) = DisplayNameRules.check(s)

    // --- Trimming

    @Test
    fun theEndsAreTrimmedAndInnerWhitespaceIsKept() {
        assertEquals(DisplayNameCheck.Valid("Deutsche  Bahn"), check("  Deutsche  Bahn "))
    }

    @Test
    fun emptyInputUsesTheDefault() {
        assertEquals(DisplayNameCheck.UseDefault, check(""))
    }

    @Test
    fun whitespaceOnlyInputUsesTheDefault() {
        assertEquals(DisplayNameCheck.UseDefault, check(" \t\u00A0 \n"))
    }

    @Test
    fun aLineSeparatorAtTheEndsIsTrimmed() {
        assertEquals(DisplayNameCheck.Valid("Bahn"), check("\u2028Bahn\u2029"))
    }

    @Test
    fun aLineSeparatorInsideTheNameIsForbidden() {
        assertEquals(DisplayNameCheck.ForbiddenCharacter, check("Deutsche\u2028Bahn"))
    }

    @Test
    fun aC0WhitespaceControlAtTheEndsIsTrimmed() {
        assertEquals(DisplayNameCheck.Valid("Name"), check("\u001FName"))
    }

    @Test
    fun aC0WhitespaceControlInsideTheNameIsForbidden() {
        assertEquals(DisplayNameCheck.ForbiddenCharacter, check("Na\u001Fme"))
    }

    // --- Length in UTF-16 units

    @Test
    fun sixtyFourUnitsAreAccepted() {
        val name = "a".repeat(64)
        assertEquals(DisplayNameCheck.Valid(name), check(name))
    }

    @Test
    fun sixtyFiveUnitsAreRejected() {
        assertEquals(DisplayNameCheck.TooLong(65), check("a".repeat(65)))
    }

    @Test
    fun anEmojiCountsAsTwoUnits() {
        val emoji = "\uD83D\uDE00" // 😀
        assertEquals(DisplayNameCheck.Valid(emoji.repeat(32)), check(emoji.repeat(32)))
        assertEquals(DisplayNameCheck.TooLong(66), check(emoji.repeat(33)))
    }

    // --- Forbidden characters

    @Test
    fun controlAndFormatCharactersAreForbidden() {
        for (c in listOf("\u0007", "\u202E", "\u200B", "\uFEFF", "\uDB40\uDC01", "\u0085")) {
            assertEquals("U+" + c.codePointAt(0).toString(16), DisplayNameCheck.ForbiddenCharacter, check("Na${c}me"))
        }
    }

    @Test
    fun aZeroWidthNoBreakSpaceAtTheEndIsForbiddenNotTrimmed() {
        assertEquals(DisplayNameCheck.ForbiddenCharacter, check("Name\uFEFF"))
    }

    @Test
    fun aZwjEmojiSequenceIsAccepted() {
        val family = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67" // 👨‍👩‍👧
        assertEquals(DisplayNameCheck.Valid(family), check(family))
    }

    @Test
    fun aZwnjWordIsAccepted() {
        val word = "\u0645\u06CC\u200C\u062E\u0648\u0627\u0647\u0645" // می‌خواهم
        assertEquals(DisplayNameCheck.Valid(word), check(word))
    }

    @Test
    fun aForbiddenCharacterIsReportedBeforeTooLong() {
        assertEquals(DisplayNameCheck.ForbiddenCharacter, check("a".repeat(70) + "\u202E"))
    }

    // --- Allowed content

    @Test
    fun aNameEqualToTheRpIdIsAccepted() {
        assertEquals(DisplayNameCheck.Valid("accounts.bahn.de"), check("accounts.bahn.de"))
    }

    @Test
    fun anyScriptDigitsAndPunctuationAreAccepted() {
        assertEquals(DisplayNameCheck.Valid("Банк #1 (EU) — 東京!"), check("Банк #1 (EU) — 東京!"))
    }

    // --- resolve

    @Test
    fun resolveOfEmptyInputGivesTheComputedName() {
        assertEquals("bahn.de", DisplayNameRules.resolve("   ", "accounts.bahn.de", "accounts.bahn.de"))
    }

    @Test
    fun resolveOfAValidInputGivesTheTrimmedName() {
        assertEquals("Deutsche Bahn", DisplayNameRules.resolve(" Deutsche Bahn ", "accounts.bahn.de", "Keycloak"))
    }

    @Test
    fun resolveOfAnInvalidInputGivesNull() {
        assertNull(DisplayNameRules.resolve("Bad\u202EName", "accounts.bahn.de", "Keycloak"))
        assertNull(DisplayNameRules.resolve("a".repeat(65), "accounts.bahn.de", "Keycloak"))
    }
}
