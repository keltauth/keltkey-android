package net.keltsch.keltkey.favicon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI

/** HTML icon-link extraction and ranking (favicon-display-name D10 step 2, T8, design §6.6, AC 13). */
class IconLinksTest {

    private val base = URI("https://a.com/dir/page")

    private fun extract(html: String, base: URI = this.base) = IconLinks.extract(html, base).map { it.toString() }

    // --- rel tokens

    @Test
    fun iconShortcutIconAndAlternateIconAreFound() {
        val html = """
            <link rel="icon" href="/1.png">
            <link rel="shortcut icon" href="/2.ico">
            <link rel="alternate icon" href="/3.png">
        """
        assertEquals(listOf("https://a.com/1.png", "https://a.com/2.ico", "https://a.com/3.png"), extract(html))
    }

    @Test
    fun otherIconLikeRelsAreNotFound() {
        val html = """
            <link rel="apple-touch-icon" href="/a.png">
            <link rel="mask-icon" href="/m.png">
            <link rel="fluid-icon" href="/f.png">
            <link rel="stylesheet" href="/s.css">
        """
        assertEquals(emptyList<String>(), extract(html))
    }

    @Test
    fun relIsCaseInsensitiveAndTheTagNameToo() {
        assertEquals(listOf("https://a.com/i.png"), extract("""<LINK REL="Shortcut ICON" HREF="/i.png">"""))
    }

    // --- attributes

    @Test
    fun attributeOrderDoesNotMatter() {
        assertEquals(listOf("https://a.com/i.png"), extract("""<link href="/i.png" type="image/png" rel="icon">"""))
    }

    @Test
    fun allThreeQuotingStylesAreParsed() {
        val html = """<link rel="icon" href="/d.png"><link rel='icon' href='/s.png'><link rel=icon href=/u.png >"""
        assertEquals(listOf("https://a.com/d.png", "https://a.com/s.png", "https://a.com/u.png"), extract(html))
    }

    @Test
    fun theFirstOccurrenceOfAnAttributeWins() {
        assertEquals(listOf("https://a.com/first.png"), extract("""<link rel="icon" href="/first.png" href="/second.png">"""))
    }

    @Test
    fun entitiesInHrefAreDecodedInOnePass() {
        assertEquals(listOf("https://a.com/i.png?a=1&b=2"), extract("""<link rel="icon" href="/i.png?a=1&amp;b=2">"""))
        assertEquals(listOf("https://a.com/i.png?x=&amp;"), extract("""<link rel="icon" href="/i.png?x=&amp;amp;">"""))
    }

    @Test
    fun anEmptyHrefIsSkipped() {
        assertEquals(emptyList<String>(), extract("""<link rel="icon" href="  "><link rel="icon">"""))
    }

    // --- SVG, schemes, parse errors

    @Test
    fun svgIsSkippedByTypeAndByExtension() {
        val html = """
            <link rel="icon" type="image/svg+xml" href="/logo">
            <link rel="icon" href="/logo.SVG">
            <link rel="icon" href="/ok.png">
        """
        assertEquals(listOf("https://a.com/ok.png"), extract(html))
    }

    @Test
    fun dataAndHttpHrefsAreDropped() {
        val html = """
            <link rel="icon" href="data:image/png;base64,AAAA">
            <link rel="icon" href="http://a.com/i.png">
            <link rel="icon" href="https://10.0.0.1/i.png">
        """
        assertEquals(emptyList<String>(), extract(html))
    }

    @Test
    fun anUnparsableHrefIsDropped() {
        assertEquals(listOf("https://a.com/ok.png"), extract("""<link rel="icon" href="/my icon.png"><link rel="icon" href="/ok.png">"""))
    }

    @Test
    fun linksInsideHtmlCommentsAreIgnored() {
        val html = """<!-- <link rel="icon" href="/old.png"> --><link rel="icon" href="/new.png">"""
        assertEquals(listOf("https://a.com/new.png"), extract(html))
    }

    @Test
    fun anUnterminatedCommentDropsTheRest() {
        val html = """<link rel="icon" href="/a.png"><!-- <link rel="icon" href="/b.png">"""
        assertEquals(listOf("https://a.com/a.png"), extract(html))
    }

    @Test
    fun aLinkTagWithoutClosingBracketEndsTheScan() {
        assertEquals(listOf("https://a.com/a.png"), extract("""<link rel="icon" href="/a.png"><link rel="icon" href="/b.png""""))
    }

    @Test
    fun linkMustBeAWholeTagName() {
        assertEquals(listOf("https://a.com/b.png"), extract("""<linkx rel="icon" href="/a.png"><link rel="icon" href="/b.png">"""))
    }

    // --- adversarial input: the scans are linear (a quadratic scan of 64 KB takes seconds)

    @Test
    fun unterminatedCommentOpenersAreLinear() {
        assertLinear("<!--".repeat(64 * 1024 / 4))
    }

    @Test
    fun unterminatedLinkOpenersAreLinear() {
        assertLinear("<link".repeat(64 * 1024 / 5))
    }

    private fun assertLinear(html: String) {
        extract(html) // warm-up
        val start = System.nanoTime()
        assertEquals(emptyList<String>(), extract(html))
        val ms = (System.nanoTime() - start) / 1_000_000
        assertTrue("took $ms ms", ms < 500)
    }

    @Test
    fun relativeHrefsResolveAgainstTheRedirectedBase() {
        val finalUrl = URI("https://login.microsoftonline.com/common/oauth2/authorize")
        assertEquals(
            listOf("https://login.microsoftonline.com/common/oauth2/fav.ico"),
            extract("""<link rel="icon" href="fav.ico">""", finalUrl),
        )
    }

    // --- sizes and ranking

    @Test
    fun theLargestWholeTokenSizeCounts() {
        // 32x32 16x16 → 32 (group 2) ranks below an unknown size, which ranks below 128.
        val html = """
            <link rel="icon" href="/multi.png" sizes="32x32 16x16">
            <link rel="icon" href="/unknown.ico">
            <link rel="icon" href="/big.png" sizes="128x128">
        """
        assertEquals(listOf("https://a.com/big.png", "https://a.com/unknown.ico", "https://a.com/multi.png"), extract(html))
    }

    @Test
    fun malformedSizeTokensMeanUnknown() {
        // Unknown sizes keep document order, and both rank above a declared small size.
        val html = """
            <link rel="icon" href="/small.png" sizes="16x16">
            <link rel="icon" href="/a.png" sizes="16x16x">
            <link rel="icon" href="/b.png" sizes="x32">
            <link rel="icon" href="/c.png" sizes="any">
        """
        assertEquals(
            listOf("https://a.com/a.png", "https://a.com/b.png", "https://a.com/c.png", "https://a.com/small.png"),
            extract(html),
        )
    }

    @Test
    fun theRankingGroupsAreOrderedAsSpecified() {
        val html = """
            <link rel="icon" href="/s16.png" sizes="16x16">
            <link rel="icon" href="/l256.png" sizes="256x256">
            <link rel="icon" href="/u1.ico">
            <link rel="icon" href="/s32.png" sizes="32x32">
            <link rel="icon" href="/l128.png" sizes="128x128">
            <link rel="icon" href="/u2.ico">
        """
        assertEquals(
            listOf("/l128.png", "/l256.png", "/u1.ico", "/u2.ico", "/s32.png", "/s16.png").map { "https://a.com$it" },
            extract(html),
        )
    }

    @Test
    fun duplicatesAreRemovedKeepingTheFirst() {
        val html = """<link rel="icon" href="/i.png"><link rel="shortcut icon" href="https://a.com/i.png">"""
        assertEquals(listOf("https://a.com/i.png"), extract(html))
    }

    @Test
    fun theFullListIsReturnedWithoutACap() {
        val html = (1..6).joinToString("") { """<link rel="icon" href="/$it.png">""" }
        assertEquals(6, extract(html).size)
    }

    // --- real snippets (design §6.9)

    @Test
    fun webauthnIo() {
        val html = """<link rel="icon" type="image/x-icon" href="/static/images/favicon.png">"""
        assertEquals(listOf("https://webauthn.io/static/images/favicon.png"), extract(html, URI("https://webauthn.io/")))
    }

    @Test
    fun loginMicrosoftOnline() {
        val html = """<link rel="shortcut icon" href="https://aadcdn.msftauth.net/shared/1.0/content/images/favicon_a_eupayfgghqiai7k9sol6lg2.ico" />"""
        assertEquals(
            listOf("https://aadcdn.msftauth.net/shared/1.0/content/images/favicon_a_eupayfgghqiai7k9sol6lg2.ico"),
            extract(html, URI("https://login.microsoftonline.com/common/oauth2/v2.0/authorize")),
        )
    }

    @Test
    fun github() {
        val html = """
            <link rel="fluid-icon" href="https://github.com/fluidicon.png" title="GitHub">
            <link rel="mask-icon" href="https://github.githubassets.com/assets/pinned-octocat-093da3e6fa40.svg" color="#000000">
            <link rel="alternate icon" class="js-site-favicon" type="image/png" href="https://github.githubassets.com/favicons/favicon.png">
            <link rel="icon" class="js-site-favicon" type="image/svg+xml" href="https://github.githubassets.com/favicons/favicon.svg" data-base-href="https://github.githubassets.com/favicons/favicon">
        """
        assertEquals(listOf("https://github.githubassets.com/favicons/favicon.png"), extract(html, URI("https://github.com/")))
    }

    @Test
    fun oracleCloud() {
        val html = """
            <link rel="icon" href="https://www.oracle.com/asset/web/favicons/favicon-32.png" sizes="32x32">
            <link rel="icon" href="https://www.oracle.com/asset/web/favicons/favicon-128.png" sizes="128x128">
            <link rel="icon" href="https://www.oracle.com/asset/web/favicons/favicon-192.png" sizes="192x192">
            <link rel="apple-touch-icon" href="https://www.oracle.com/asset/web/favicons/favicon-120.png" sizes="120x120">
        """
        assertEquals(
            listOf("favicon-128.png", "favicon-192.png", "favicon-32.png").map { "https://www.oracle.com/asset/web/favicons/$it" },
            extract(html, URI("https://www.oracle.com/cloud/")),
        )
    }
}
