package app.keltkey.favicon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI

/**
 * Source order, stop rule, redirects, caps, budget and per-call state of [FaviconFetcher]
 * (favicon-display-name D10–D12, T16, T19, design §6.4, §6.5, AC 10–12). Fake transport, decoder and clock.
 */
class FaviconFetcherTest {

    private class Request(val url: String, val maxBytes: Int, val truncate: Boolean, val deadline: Long)

    /** URL → scripted response; anything unscripted is a 404. */
    private class FakeHttps(private val routes: Map<String, HttpResponse>) : HttpsGetter {
        val log = ArrayList<Request>()
        var onGet: (URI) -> Unit = {}

        override fun get(url: URI, maxBytes: Int, truncate: Boolean, deadlineMillis: Long): HttpResponse {
            synchronized(log) { log += Request(url.toString(), maxBytes, truncate, deadlineMillis) }
            onGet(url)
            return routes[url.toString()] ?: HttpResponse.Status(404)
        }

        val urls: List<String> get() = log.map { it.url }
    }

    /** "Decodes" bodies that start with IMG; anything else is undecodable. */
    private val decoder = IconDecoder { bytes ->
        val s = String(bytes, Charsets.UTF_8)
        if (s.startsWith("IMG")) DecodedIcon(bytes, 16, 16) else null
    }

    private var now = 1_000L
    private val clock = { now }

    private fun img(tag: String) = HttpResponse.Ok("IMG:$tag".toByteArray())
    private fun html(body: String) = HttpResponse.Ok(body.toByteArray())
    private fun redirect(to: String?) = HttpResponse.Redirect(to)

    private fun fetcher(http: HttpsGetter) = FaviconFetcher(http, decoder, clock)

    private fun FaviconOutcome.foundTag(): String = String((this as FaviconOutcome.Found).icon.png, Charsets.UTF_8)

    private fun describe(o: FaviconOutcome): String = when (o) {
        is FaviconOutcome.Found -> "found ${o.source} ${String(o.icon.png, Charsets.UTF_8)}"
        is FaviconOutcome.NotFound -> "none " + o.attempts.joinToString { "${it.source}@${it.host}: ${it.reason}" }
    }

    // --- order and stop rule (AC 10)

    @Test
    fun step1SuccessMakesNoFurtherRequest() {
        val http = FakeHttps(mapOf("https://github.com/favicon.ico" to img("gh")))
        val o = fetcher(http).fetch("github.com")
        assertEquals(Source.FAVICON_ICO, (o as FaviconOutcome.Found).source)
        assertEquals(listOf("https://github.com/favicon.ico"), http.urls)
    }

    @Test
    fun accountsBahnDeFallsBackToTheRegistrableDomain() {
        val http = FakeHttps(
            mapOf(
                "https://accounts.bahn.de/favicon.ico" to HttpResponse.Status(403),
                "https://accounts.bahn.de/" to HttpResponse.Status(403),
                "https://bahn.de/favicon.ico" to redirect("https://www.bahn.de:443/favicon.ico"),
                "https://www.bahn.de:443/favicon.ico" to img("bahn"),
            ),
        )
        val o = fetcher(http).fetch("accounts.bahn.de")
        assertEquals(Source.REGISTRABLE_ICO, (o as FaviconOutcome.Found).source)
        assertEquals(
            listOf(
                "https://accounts.bahn.de/favicon.ico", "https://accounts.bahn.de/",
                "https://bahn.de/favicon.ico", "https://www.bahn.de:443/favicon.ico",
            ),
            http.urls,
        )
    }

    @Test
    fun step3IsSkippedWhenTheRegistrableDomainIsTheRpId() {
        for (rpId in listOf("webauthn.io", "oraclecloud.com")) {
            val http = FakeHttps(mapOf("https://$rpId/" to html("<html></html>")))
            val o = fetcher(http).fetch(rpId)
            assertTrue(o is FaviconOutcome.NotFound)
            assertEquals(listOf("https://$rpId/favicon.ico", "https://$rpId/"), http.urls)
        }
    }

    @Test
    fun aPageLinkingTheTriedFaviconStillGetsThreeNewCandidates() {
        val page = """
            <link rel="icon" href="/favicon.ico">
            <link rel="icon" href="/a.png"><link rel="icon" href="/b.png">
            <link rel="icon" href="/c.png"><link rel="icon" href="/d.png">
        """
        val http = FakeHttps(mapOf("https://webauthn.io/" to html(page)))
        fetcher(http).fetch("webauthn.io")
        assertEquals(
            listOf("favicon.ico", "", "a.png", "b.png", "c.png").map { "https://webauthn.io/$it" },
            http.urls,
        )
    }

    @Test
    fun aUrlAlreadyTriedIsNotRequestedAgainInStep3() {
        val http = FakeHttps(mapOf("https://login.example.com/" to html("""<link rel="icon" href="https://example.com/favicon.ico">""")))
        val o = fetcher(http).fetch("login.example.com") as FaviconOutcome.NotFound
        assertEquals(1, http.urls.count { it == "https://example.com/favicon.ico" })
        assertEquals("already tried", o.attempts.last().reason)
        assertEquals(Source.REGISTRABLE_ICO, o.attempts.last().source)
    }

    // --- redirects (AC 11)

    private fun chain(hops: Int): Map<String, HttpResponse> {
        val m = HashMap<String, HttpResponse>()
        m["https://a.com/favicon.ico"] = redirect("https://a.com/r1")
        for (i in 1 until hops) m["https://a.com/r$i"] = redirect("https://a.com/r${i + 1}")
        m["https://a.com/r$hops"] = img("end")
        return m
    }

    @Test
    fun fiveRedirectsAreFollowed() {
        val o = fetcher(FakeHttps(chain(5))).fetch("a.com")
        assertEquals("IMG:end", o.foundTag())
    }

    @Test
    fun aSixthRedirectFails() {
        val http = FakeHttps(chain(6))
        val o = fetcher(http).fetch("a.com") as FaviconOutcome.NotFound
        assertEquals("too many redirects", o.attempts.first().reason)
        assertTrue("https://a.com/r6" !in http.urls)
    }

    @Test
    fun anHttpHopIsNeverRequested() {
        val http = FakeHttps(mapOf("https://a.com/favicon.ico" to redirect("http://a.com/favicon.ico")))
        val o = fetcher(http).fetch("a.com") as FaviconOutcome.NotFound
        assertEquals("not https", o.attempts.first().reason)
        assertTrue(http.urls.none { it.startsWith("http:") })
    }

    @Test
    fun aRedirectToAnotherPortIsNeverRequested() {
        val http = FakeHttps(mapOf("https://a.com/favicon.ico" to redirect("https://a.com:8443/favicon.ico")))
        val o = fetcher(http).fetch("a.com") as FaviconOutcome.NotFound
        assertEquals("not allowed", o.attempts.first().reason)
        assertTrue(http.urls.none { it.contains(":8443") })
    }

    @Test
    fun aCrossSiteHttpsRedirectIsFollowed() {
        val http = FakeHttps(
            mapOf(
                "https://godaddy.com/favicon.ico" to redirect("https://www.godaddy.com/favicon.ico"),
                "https://www.godaddy.com/favicon.ico" to redirect("https://img6.wsimg.com/ux/favicon/favicon.ico"),
                "https://img6.wsimg.com/ux/favicon/favicon.ico" to img("gd"),
            ),
        )
        val o = fetcher(http).fetch("godaddy.com")
        assertEquals(Source.FAVICON_ICO, (o as FaviconOutcome.Found).source)
        assertEquals("IMG:gd", o.foundTag())
    }

    @Test
    fun aRelativeLocationResolvesAgainstTheCurrentUrl() {
        val http = FakeHttps(
            mapOf(
                "https://a.com/favicon.ico" to redirect("https://b.com/x/y"),
                "https://b.com/x/y" to redirect("z.ico"),
                "https://b.com/x/z.ico" to img("rel"),
            ),
        )
        assertEquals("IMG:rel", fetcher(http).fetch("a.com").foundTag())
    }

    @Test
    fun anEmptyOrMissingLocationIsABadLocation() {
        for (loc in listOf("", "   ", null)) {
            val http = FakeHttps(mapOf("https://a.com/favicon.ico" to redirect(loc)))
            val o = fetcher(http).fetch("a.com") as FaviconOutcome.NotFound
            assertEquals("bad Location", o.attempts.first().reason)
            assertEquals(listOf("https://a.com/favicon.ico", "https://a.com/"), http.urls)
        }
    }

    // --- caps and decoding (AC 12)

    @Test
    fun anIconTooLargeFailsThatCandidate() {
        val http = FakeHttps(mapOf("https://a.com/favicon.ico" to HttpResponse.TooLarge))
        val o = fetcher(http).fetch("a.com") as FaviconOutcome.NotFound
        assertEquals("too large", o.attempts.first().reason)
    }

    @Test
    fun htmlIsTruncatedAt64KbAndIconsAreCappedAt32Kb() {
        val http = FakeHttps(mapOf("https://a.com/" to html("""<link rel="icon" href="/i.png">""")))
        fetcher(http).fetch("a.com")
        val byUrl = http.log.associateBy { it.url }
        byUrl.getValue("https://a.com/").let { assertEquals(64 * 1024, it.maxBytes); assertTrue(it.truncate) }
        for (u in listOf("https://a.com/favicon.ico", "https://a.com/i.png")) {
            byUrl.getValue(u).let { assertEquals(32 * 1024, it.maxBytes); assertTrue(!it.truncate) }
        }
    }

    @Test
    fun anUndecodableBodyMovesToTheNextCandidate() {
        val http = FakeHttps(
            mapOf(
                "https://a.com/favicon.ico" to HttpResponse.Ok("<html>not an icon".toByteArray()),
                "https://a.com/" to html("""<link rel="icon" href="/bad.png"><link rel="icon" href="/good.png">"""),
                "https://a.com/bad.png" to HttpResponse.Ok("GIF?".toByteArray()),
                "https://a.com/good.png" to img("good"),
            ),
        )
        val o = fetcher(http).fetch("a.com")
        assertEquals(Source.HTML_LINK, (o as FaviconOutcome.Found).source)
        assertEquals("IMG:good", o.foundTag())
    }

    // --- time budget (T16)

    @Test
    fun theBudgetStopsFurtherRequests() {
        val http = FakeHttps(emptyMap())
        http.onGet = { now += 31_000 } // the first request eats the whole budget
        val o = fetcher(http).fetch("accounts.bahn.de") as FaviconOutcome.NotFound
        assertEquals(1, http.log.size)
        assertEquals(listOf("HTTP 404", "time budget", "time budget"), o.attempts.map { it.reason })
    }

    @Test
    fun everyRequestCarriesTheRunsAbsoluteDeadline() {
        val http = FakeHttps(emptyMap())
        http.onGet = { now += 1_000 }
        fetcher(http).fetch("accounts.bahn.de")
        assertEquals(3, http.log.size)
        assertTrue(http.log.all { it.deadline == 1_000L + FaviconFetcher.BUDGET_MS })
    }

    // --- the sandbox matrix (design §6.9)

    @Test
    fun loginMicrosoftComViaStep2() {
        val icon = "https://aadcdn.msftauth.net/shared/1.0/content/images/favicon_a_eupayfgghqiai7k9sol6lg2.ico"
        val http = FakeHttps(
            mapOf(
                "https://login.microsoft.com/" to redirect("https://login.microsoftonline.com/"),
                "https://login.microsoftonline.com/" to redirect("/common/oauth2/authorize?client_id=x&nonce=y"),
                "https://login.microsoftonline.com/common/oauth2/authorize?client_id=x&nonce=y" to
                    html("""<html>${"x".repeat(1000)}<link rel="shortcut icon" href="$icon" /></html>"""),
                icon to img("ms"),
            ),
        )
        val o = fetcher(http).fetch("login.microsoft.com")
        assertEquals(Source.HTML_LINK, (o as FaviconOutcome.Found).source)
        assertTrue("https://microsoft.com/favicon.ico" !in http.urls)
    }

    @Test
    fun loginMicrosoftComFallsToStep3WhenTheLinkIsMissing() {
        val http = FakeHttps(
            mapOf(
                "https://login.microsoft.com/" to html("<html>no link within the first 64 KB</html>"),
                "https://microsoft.com/favicon.ico" to img("ms3"),
            ),
        )
        assertEquals(Source.REGISTRABLE_ICO, (fetcher(http).fetch("login.microsoft.com") as FaviconOutcome.Found).source)
    }

    @Test
    fun oracleCloudViaStep2After85KbHtmlIsTooLarge() {
        val page = """
            <link rel="icon" href="https://www.oracle.com/asset/web/favicons/favicon-32.png" sizes="32x32">
            <link rel="icon" href="https://www.oracle.com/asset/web/favicons/favicon-128.png" sizes="128x128">
            <link rel="icon" href="https://www.oracle.com/asset/web/favicons/favicon-192.png" sizes="192x192">
        """
        val http = FakeHttps(
            mapOf(
                "https://oraclecloud.com/favicon.ico" to redirect("https://www.oracle.com/cloud/"),
                "https://www.oracle.com/cloud/" to HttpResponse.TooLarge, // as an icon request
                "https://oraclecloud.com/" to redirect("https://www.oraclecloud.com/"),
                "https://www.oraclecloud.com/" to redirect("https://www.oracle.com/cloud/?html"),
                "https://www.oracle.com/cloud/?html" to html(page),
                "https://www.oracle.com/asset/web/favicons/favicon-128.png" to img("o128"),
            ),
        )
        val o = fetcher(http).fetch("oraclecloud.com")
        assertEquals("IMG:o128", o.foundTag())
        assertTrue(http.urls.none { it.endsWith("favicon-32.png") || it.endsWith("favicon-192.png") })
    }

    // --- per-call state (T19)

    @Test
    fun aSecondSequentialFetchGetsAFullBudgetAndItsOwnTriedSet() {
        val http = FakeHttps(emptyMap())
        val f = fetcher(http)
        f.fetch("webauthn.io")
        now += 60_000 // well past the first run's deadline
        val o = f.fetch("webauthn.io") as FaviconOutcome.NotFound
        assertEquals(4, http.log.size)
        assertEquals(2, http.urls.count { it == "https://webauthn.io/favicon.ico" })
        assertTrue(o.attempts.none { it.reason == "time budget" || it.reason == "already tried" })
        assertEquals(now + FaviconFetcher.BUDGET_MS, http.log.last().deadline)
    }

    @Test
    fun interleavedFetchesDoNotAffectEachOther() {
        val routes = mapOf(
            "https://accounts.bahn.de/favicon.ico" to HttpResponse.Status(403),
            "https://accounts.bahn.de/" to html("""<link rel="icon" href="/x.png">"""),
            "https://bahn.de/favicon.ico" to img("bahn"),
            "https://webauthn.io/" to html("""<link rel="icon" href="/static/images/favicon.png">"""),
            "https://webauthn.io/static/images/favicon.png" to img("wa"),
        )
        val soloBahn = describe(fetcher(FakeHttps(routes)).fetch("accounts.bahn.de"))
        val soloWa = describe(fetcher(FakeHttps(routes)).fetch("webauthn.io"))

        val http = FakeHttps(routes)
        val f = fetcher(http)
        var inner: FaviconOutcome? = null
        http.onGet = {
            if (inner == null) {
                inner = FaviconOutcome.NotFound(emptyList()) // guard against recursion
                inner = f.fetch("webauthn.io")
            }
        }
        val outer = f.fetch("accounts.bahn.de")
        assertEquals(soloBahn, describe(outer))
        assertEquals(soloWa, describe(inner!!))
    }
}
