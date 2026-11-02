package net.keltsch.keltkey.totp

import org.junit.Assert.assertEquals
import org.junit.Test

/** Cleaning of issuer and username, the default name and the domain rule (totp-codes T25, §10.4). */
class EntryTextTest {

    @Test
    fun cleaningKeepsOrdinarySpaces() {
        assertEquals("Example Corp", EntryText.clean("Example Corp", 64))
    }

    @Test
    fun cleaningKeepsZeroWidthJoinerAndNonJoiner() {
        assertEquals("a\u200Db", EntryText.clean("a\u200Db", 64))
        assertEquals("a\u200Cb", EntryText.clean("a\u200Cb", 64))
    }

    @Test
    fun cleaningRemovesControlAndFormattingCharacters() {
        assertEquals("ab", EntryText.clean("a\u2028b", 64))
        assertEquals("ab", EntryText.clean("a\u2029b", 64))
        assertEquals("ab", EntryText.clean("a\u0007b", 64))
        assertEquals("ab", EntryText.clean("a\u200Bb", 64))
        assertEquals("ab", EntryText.clean("a\u202Eb", 64))
    }

    @Test
    fun cleaningCollapsesWhitespaceRunsAndTrims() {
        assertEquals("a b", EntryText.clean("a \t\n  b", 64))
        assertEquals("a b", EntryText.clean("  a   b  ", 64))
        assertEquals("", EntryText.clean(" \t ", 64))
    }

    @Test
    fun cleaningCutsAtTheLimit() {
        assertEquals("a".repeat(64), EntryText.clean("a".repeat(70), 64))
        assertEquals("u".repeat(128), EntryText.clean("u".repeat(200), 128))
    }

    @Test
    fun aCutThatWouldSplitASurrogatePairBacksOffOneUnit() {
        val text = "a".repeat(63) + "\uD83D\uDE00" // 65 units, the emoji at 63..64
        assertEquals("a".repeat(63), EntryText.clean(text, 64))
        assertEquals("a".repeat(62) + "\uD83D\uDE00", EntryText.clean("a".repeat(62) + "\uD83D\uDE00b", 64))
    }

    @Test
    fun defaultNameIsTheIssuerElseTheUsername() {
        assertEquals("Example", EntryText.defaultCodeName("Example", "alice"))
        assertEquals("alice", EntryText.defaultCodeName("", "alice"))
        assertEquals("", EntryText.defaultCodeName("", ""))
    }

    @Test
    fun defaultNameIsCutTo64() {
        assertEquals("u".repeat(64), EntryText.defaultCodeName("", "u".repeat(128)))
        assertEquals("u".repeat(63), EntryText.defaultCodeName("", "u".repeat(63) + "\uD83D\uDE00"))
    }

    @Test
    fun blankDomainIsNone() {
        assertEquals(DomainCheck.None, EntryText.domain(""))
        assertEquals(DomainCheck.None, EntryText.domain("   "))
    }

    @Test
    fun domainIsTrimmedLowercasedAndLosesOneTrailingDot() {
        assertEquals(DomainCheck.Valid("example.com"), EntryText.domain("example.com"))
        assertEquals(DomainCheck.Valid("example.com"), EntryText.domain("  Example.COM. "))
        assertEquals(DomainCheck.Valid("login.example.co.uk"), EntryText.domain("login.example.co.uk"))
        assertEquals(DomainCheck.Invalid, EntryText.domain("example.com.."))
    }

    @Test
    fun internationalDomainsBecomeAscii() {
        assertEquals(DomainCheck.Valid("xn--mnchen-3ya.de"), EntryText.domain("münchen.de"))
        assertEquals(DomainCheck.Valid("xn--mnchen-3ya.de"), EntryText.domain("MÜNCHEN.de"))
    }

    @Test
    fun ipLiteralsAreInvalid() {
        assertEquals(DomainCheck.Invalid, EntryText.domain("192.168.1.1"))
        assertEquals(DomainCheck.Invalid, EntryText.domain("[::1]"))
        assertEquals(DomainCheck.Invalid, EntryText.domain("::1"))
    }

    @Test
    fun schemesPortsPathsAndUserPartsAreInvalid() {
        assertEquals(DomainCheck.Invalid, EntryText.domain("https://example.com"))
        assertEquals(DomainCheck.Invalid, EntryText.domain("example.com:443"))
        assertEquals(DomainCheck.Invalid, EntryText.domain("example.com/login"))
        assertEquals(DomainCheck.Invalid, EntryText.domain("alice@example.com"))
        assertEquals(DomainCheck.Invalid, EntryText.domain("example.com?x"))
        assertEquals(DomainCheck.Invalid, EntryText.domain("exa mple.com"))
    }

    @Test
    fun aSingleLabelIsInvalid() {
        assertEquals(DomainCheck.Invalid, EntryText.domain("localhost"))
        assertEquals(DomainCheck.Invalid, EntryText.domain("."))
    }

    @Test
    fun labelRules() {
        assertEquals(DomainCheck.Invalid, EntryText.domain("-a.com"))
        assertEquals(DomainCheck.Invalid, EntryText.domain("a-.com"))
        assertEquals(DomainCheck.Invalid, EntryText.domain("a..com"))
        assertEquals(DomainCheck.Invalid, EntryText.domain("a_b.com"))
        assertEquals(DomainCheck.Valid("a-b.com"), EntryText.domain("a-b.com"))
        assertEquals(DomainCheck.Valid("1password.com"), EntryText.domain("1password.com"))
        assertEquals(DomainCheck.Valid("a".repeat(63) + ".com"), EntryText.domain("a".repeat(63) + ".com"))
        assertEquals(DomainCheck.Invalid, EntryText.domain("a".repeat(64) + ".com"))
    }

    @Test
    fun aHostOver253CharactersIsInvalid() {
        val label = "a".repeat(49) // 50 with its dot
        val ok = List(5) { label }.joinToString(".") + ".com" // 249 + 4 = 253
        assertEquals(253, ok.length)
        assertEquals(DomainCheck.Valid(ok), EntryText.domain(ok))
        assertEquals(DomainCheck.Invalid, EntryText.domain("a$ok"))
    }
}
