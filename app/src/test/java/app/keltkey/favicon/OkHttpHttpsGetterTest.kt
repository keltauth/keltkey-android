package app.keltkey.favicon

import app.keltkey.net.FakeLookup
import app.keltkey.net.FakeNat64
import app.keltkey.net.GENERIC_USER_AGENT
import app.keltkey.net.Nat64Answer
import app.keltkey.net.Nat64Sources
import app.keltkey.net.prefixAnswer
import app.keltkey.net.TlsTestServer
import mockwebserver3.MockResponse
import mockwebserver3.SocketEffect
import okio.Buffer
import okio.GzipSink
import okio.buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.util.concurrent.TimeUnit

/**
 * The connection rule, the response mapping, the caps and the headers of [OkHttpHttpsGetter] against a local
 * HTTPS MockWebServer (favicon-display-name T2, T9, T16). The lookup and the sockets are injected
 * (see [TlsTestServer]); no network.
 */
class OkHttpHttpsGetterTest {

    private val servers = ArrayList<TlsTestServer>()
    private fun tls(hosts: List<String> = listOf("a.example.com", "b.example.com")) = TlsTestServer(hosts).also { servers += it }
    private val t = tls()
    private val server get() = t.server

    @After
    fun close() = servers.forEach { it.close() }

    private val deadline get() = monotonicMillis() + 30_000
    /** Not /favicon.ico: MockWebServer's QueueDispatcher answers that path with 404 itself. */
    private val iconUrl = URI("https://a.example.com/icon.ico")
    private val publicA = mapOf("a.example.com" to listOf(listOf("93.184.215.14")))

    private class RecordingSelector(private val proxy: Proxy?) : ProxySelector() {
        val uris = ArrayList<URI?>()
        override fun select(uri: URI?): List<Proxy> {
            uris += uri
            return listOfNotNull(proxy)
        }

        override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) = Unit
    }

    private fun getter(
        lookup: FakeLookup,
        selector: ProxySelector? = null,
        server: TlsTestServer = t,
        nat64: Nat64Sources = FakeNat64(),
    ) = OkHttpHttpsGetter(server.clients(lookup, { selector }, nat64))

    private fun ok(body: String) = MockResponse.Builder().body(body).build()

    private fun takeRequest() = server.takeRequest(1, TimeUnit.SECONDS)!!

    // --- the address check

    @Test
    fun eachPrivateAnswerIsRefusedBeforeAnyConnection() {
        val refused = listOf(
            listOf("10.0.0.1"), listOf("192.168.1.1"), listOf("127.0.0.1"), listOf("100.64.0.1"), listOf("169.254.1.1"),
            listOf("fd00::1"), listOf("::ffff:192.168.1.1"), listOf("0.0.0.0"), listOf("93.184.215.14", "10.0.0.1"),
        )
        for (answer in refused) {
            val r = getter(FakeLookup(mapOf("a.example.com" to listOf(answer)))).get(iconUrl, 32 * 1024, false, deadline)
            assertEquals("$answer", PRIVATE_ADDRESS, (r as HttpResponse.Error).kind)
        }
        // ::ffff:192.168.1.1 as an Inet6Address, as a resolver may return it.
        val mapped = app.keltkey.net.mapped(192, 168, 1, 1)
        val r = OkHttpHttpsGetter(t.clients({ listOf<InetAddress>(mapped) })).get(iconUrl, 32 * 1024, false, deadline)
        assertEquals(PRIVATE_ADDRESS, (r as HttpResponse.Error).kind)
        assertTrue(t.endpoints.isEmpty())
        assertEquals(0, server.requestCount)
    }

    @Test
    fun onlyTheCheckedAddressesAreConnectedAndTheNameIsLookedUpOnce() {
        val lookup = FakeLookup(mapOf("a.example.com" to listOf(listOf("93.184.215.14", "93.184.215.15"), listOf("192.168.1.1"))))
        t.refusing += InetAddress.getByName("93.184.215.14")
        server.enqueue(ok("IMG:a"))
        val r = getter(lookup).get(iconUrl, 32 * 1024, false, deadline)

        assertEquals("IMG:a", String((r as HttpResponse.Ok).body))
        assertEquals(listOf("a.example.com"), lookup.calls)
        val checked = setOf<SocketAddress>(
            InetSocketAddress(InetAddress.getByName("93.184.215.14"), 443),
            InetSocketAddress(InetAddress.getByName("93.184.215.15"), 443),
        )
        assertTrue("${t.endpoints}", t.endpoints.isNotEmpty() && checked.containsAll(t.endpoints))
        assertTrue(t.endpoints.contains(InetSocketAddress(InetAddress.getByName("93.184.215.15"), 443)))
    }

    @Test
    fun theCertificateIsCheckedAgainstTheHostName() {
        val other = tls(listOf("other.example.com"))
        other.server.enqueue(ok("IMG:a"))
        val r = getter(FakeLookup(publicA), server = other).get(iconUrl, 32 * 1024, false, deadline)
        assertEquals("SSLPeerUnverifiedException", (r as HttpResponse.Error).kind)
        assertEquals(0, other.server.requestCount)
    }

    @Test
    fun theRequestCarriesTheGenericUserAgentAndNoCookies() {
        server.enqueue(MockResponse.Builder().addHeader("Set-Cookie", "id=1; Path=/").body("IMG:a").build())
        server.enqueue(ok("IMG:b"))
        val g = getter(FakeLookup(publicA))
        assertTrue(g.get(iconUrl, 32 * 1024, false, deadline) is HttpResponse.Ok)
        assertTrue(g.get(iconUrl, 32 * 1024, false, deadline) is HttpResponse.Ok)
        for (i in 1..2) {
            val request = takeRequest()
            assertEquals("GET /icon.ico HTTP/1.1", request.requestLine)
            assertEquals(GENERIC_USER_AGENT, request.headers["User-Agent"])
            assertEquals("gzip", request.headers["Accept-Encoding"])
            assertNull(request.headers["Cookie"])
        }
    }

    // --- the response mapping and the caps

    private fun gzip(size: Int): Buffer {
        val out = Buffer()
        GzipSink(out).buffer().use { it.write(ByteArray(size) { 'A'.code.toByte() }) }
        return out
    }

    @Test
    fun theSizeCapHoldsForTheDecodedBodyOfAGzipResponse() {
        val compressed = gzip(40 * 1024)
        assertTrue(compressed.size < 1024)
        fun gzipResponse() = MockResponse.Builder().addHeader("Content-Encoding", "gzip").body(gzip(40 * 1024)).build()
        server.enqueue(gzipResponse())
        server.enqueue(gzipResponse())
        val g = getter(FakeLookup(publicA))

        assertEquals(HttpResponse.TooLarge, g.get(iconUrl, 32 * 1024, false, deadline))
        val truncated = g.get(iconUrl, 32 * 1024, true, deadline) as HttpResponse.Ok
        assertEquals(32 * 1024, truncated.body.size)
        assertTrue(truncated.body.all { it == 'A'.code.toByte() })
    }

    @Test
    fun redirectsStatusesAndOversizedBodiesAreMapped() {
        server.enqueue(MockResponse.Builder().code(302).addHeader("Location", "https://b.example.com/i.ico").build())
        server.enqueue(MockResponse.Builder().code(404).body("no!").build())
        server.enqueue(ok("x".repeat(40_000)))
        val g = getter(FakeLookup(publicA))

        val redirect = g.get(iconUrl, 32 * 1024, false, deadline)
        assertEquals("https://b.example.com/i.ico", (redirect as HttpResponse.Redirect).location)
        assertEquals(1, server.requestCount) // not followed
        assertEquals(404, (g.get(iconUrl, 32 * 1024, false, deadline) as HttpResponse.Status).code)
        assertEquals(HttpResponse.TooLarge, g.get(iconUrl, 32 * 1024, false, deadline))
    }

    @Test
    fun aPortOtherThan443OrAPassedDeadlineMakesNoLookup() {
        val lookup = FakeLookup(publicA)
        val g = getter(lookup)
        assertEquals("NotAllowed", (g.get(URI("https://a.example.com:8443/x"), 32 * 1024, false, deadline) as HttpResponse.Error).kind)
        assertEquals(TIME_BUDGET, (g.get(iconUrl, 32 * 1024, false, monotonicMillis() - 1) as HttpResponse.Error).kind)
        assertTrue(lookup.calls.isEmpty())
        assertEquals(0, server.requestCount)
    }

    // --- OkHttp's automatic resends (kept by maintainer decision)

    private val checkedA = InetSocketAddress(InetAddress.getByName("93.184.215.14"), 443)

    private fun assertOnlyCheckedEndpoints() =
        assertTrue("${t.endpoints}", t.endpoints.isNotEmpty() && t.endpoints.all { it == checkedA })

    @Test
    fun a408And503RetryAfter0AreResentOnceToTheCheckedAddress() {
        val lookup = FakeLookup(publicA)
        server.enqueue(MockResponse.Builder().code(408).build())
        server.enqueue(ok("IMG:a"))
        server.enqueue(MockResponse.Builder().code(503).addHeader("Retry-After", "0").build())
        server.enqueue(MockResponse.Builder().code(503).addHeader("Retry-After", "0").build())
        val g = getter(lookup)

        assertEquals("IMG:a", String((g.get(iconUrl, 32 * 1024, false, deadline) as HttpResponse.Ok).body))
        assertEquals(503, (g.get(iconUrl, 32 * 1024, false, deadline) as HttpResponse.Status).code) // not a second time
        assertEquals(4, server.requestCount)
        assertTrue(lookup.calls.all { it == "a.example.com" })
        assertOnlyCheckedEndpoints()
    }

    @Test
    fun aResendOnANewConnectionIsCheckedAgain() {
        // The 408 closes its connection, so the resend needs a new one and OkHttp looks the name up again.
        val lookup = FakeLookup(mapOf("a.example.com" to listOf(listOf("93.184.215.14"), listOf("192.168.1.1"))))
        server.enqueue(MockResponse.Builder().code(408).addHeader("Connection", "close").build())
        server.enqueue(ok("IMG:a"))
        val r = getter(lookup).get(iconUrl, 32 * 1024, false, deadline)

        assertEquals(PRIVATE_ADDRESS, (r as HttpResponse.Error).kind)
        assertEquals(listOf("a.example.com", "a.example.com"), lookup.calls)
        assertEquals(1, server.requestCount)
        assertOnlyCheckedEndpoints()
    }

    @Test
    fun aResendAfterAStalePooledConnectionGoesOnlyToTheCheckedAddress() {
        val lookup = FakeLookup(publicA)
        server.enqueue(ok("IMG:a"))
        // The server closes the pooled connection after reading the second request.
        server.enqueue(MockResponse.Builder().onResponseStart(SocketEffect.CloseSocket()).build())
        server.enqueue(ok("IMG:b"))
        val g = getter(lookup)

        assertEquals("IMG:a", String((g.get(iconUrl, 32 * 1024, false, deadline) as HttpResponse.Ok).body))
        assertEquals("IMG:b", String((g.get(iconUrl, 32 * 1024, false, deadline) as HttpResponse.Ok).body))
        assertEquals(3, server.requestCount)
        assertEquals(listOf("a.example.com"), lookup.calls)
        assertEquals(2, t.endpoints.size)
        assertOnlyCheckedEndpoints()
    }

    @Test
    fun aRedirectAfterAResendIsStillFollowedByTheFetcherUnderItsRules() {
        val lookup = FakeLookup(publicA + ("b.example.com" to listOf(listOf("192.168.1.1"))))
        server.enqueue(MockResponse.Builder().code(503).addHeader("Retry-After", "0").build())
        server.enqueue(MockResponse.Builder().code(302).addHeader("Location", "https://b.example.com/x").build())
        val o = FaviconFetcher(getter(lookup), decoder).fetchImage(URI("https://a.example.com/a.png"))

        assertEquals(listOf("IMAGE_URL@a.example.com: PrivateAddress"), attempts(o))
        assertEquals(listOf("a.example.com", "b.example.com"), lookup.calls)
        assertEquals(2, server.requestCount)
        assertOnlyCheckedEndpoints()
    }

    // --- with a system proxy

    @Test
    fun throughAnHttpProxyTheHostNameIsSentAndNothingIsResolvedOrChecked() {
        val lookup = FakeLookup(emptyMap())
        // A loopback proxy, which the address policy would refuse: the proxy's address is not checked.
        val selector = RecordingSelector(Proxy(Proxy.Type.HTTP, InetSocketAddress(InetAddress.getByName("127.0.0.1"), server.port)))
        server.enqueue(MockResponse.Builder().inTunnel().build())
        server.enqueue(ok("IMG:a"))
        val r = getter(lookup, selector).get(iconUrl, 32 * 1024, false, deadline)

        assertEquals("IMG:a", String((r as HttpResponse.Ok).body))
        val connect = takeRequest()
        assertEquals("CONNECT a.example.com:443 HTTP/1.1", connect.requestLine)
        assertEquals(GENERIC_USER_AGENT, connect.headers["User-Agent"])
        assertEquals(GENERIC_USER_AGENT, takeRequest().headers["User-Agent"])
        assertTrue(lookup.calls.isEmpty())
        assertEquals(listOf<URI?>(iconUrl), selector.uris)
    }

    // --- with the fetcher

    private val decoder = IconDecoder { bytes -> if (String(bytes).startsWith("IMG")) DecodedIcon(bytes, 16, 16) else null }

    private fun attempts(o: FaviconOutcome) = (o as FaviconOutcome.NotFound).attempts.map { "${it.source}@${it.host}: ${it.reason}" }

    @Test
    fun aRedirectToAPrivateHostIsRefusedInTheFetcher() {
        val lookup = FakeLookup(publicA + ("b.example.com" to listOf(listOf("192.168.1.1"))))
        server.enqueue(MockResponse.Builder().code(302).addHeader("Location", "https://b.example.com/x").build())
        val fetcher = FaviconFetcher(getter(lookup), decoder)

        val o = fetcher.fetchImage(URI("https://a.example.com/a.png"))
        assertEquals(listOf("IMAGE_URL@a.example.com: PrivateAddress"), attempts(o))
        assertEquals(listOf("a.example.com", "b.example.com"), lookup.calls)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun aRedirectToAnotherPortIsRefusedInTheFetcher() {
        server.enqueue(MockResponse.Builder().code(302).addHeader("Location", "https://a.example.com:8443/x").build())
        val o = FaviconFetcher(getter(FakeLookup(publicA)), decoder).fetchImage(URI("https://a.example.com/a.png"))
        assertEquals(listOf("IMAGE_URL@a.example.com: not allowed"), attempts(o))
        assertEquals(1, server.requestCount)
    }

    @Test
    fun theProxyChoiceIsMadeForEveryHop() {
        val lookup = FakeLookup(publicA + ("b.example.com" to listOf(listOf("93.184.215.15"))))
        val selector = RecordingSelector(null)
        server.enqueue(MockResponse.Builder().code(302).addHeader("Location", "https://b.example.com/x").build())
        server.enqueue(ok("IMG:b"))
        val o = FaviconFetcher(getter(lookup, selector), decoder).fetchImage(URI("https://a.example.com/a.png"))

        assertTrue(o is FaviconOutcome.Found)
        assertEquals(listOf<URI?>(URI("https://a.example.com/a.png"), URI("https://b.example.com/x")), selector.uris)
        assertEquals(listOf("a.example.com", "b.example.com"), lookup.calls)
    }

    // --- the network's NAT64 prefixes

    @Test
    fun aHostInAFoundPrefixThatEmbedsAPrivateAddressIsRefusedBeforeAnyConnection() {
        val nat64 = FakeNat64(found = prefixAnswer("2a02:db8:64::", 96))
        val lookup = FakeLookup(mapOf("a.example.com" to listOf(listOf("2a02:db8:64::a00:1"))))
        val r = getter(lookup, nat64 = nat64).get(iconUrl, 32 * 1024, false, deadline)
        assertEquals(PRIVATE_ADDRESS, (r as HttpResponse.Error).kind)
        assertTrue(t.endpoints.isEmpty())
        assertEquals(0, server.requestCount)
    }

    @Test
    fun aHostWhosePrefixesCannotBeDeterminedGetsNoConnection() {
        val nat64 = FakeNat64(found = Nat64Answer.Unknown("ipv4only.arpa rcode 3"))
        val r = getter(FakeLookup(publicA), nat64 = nat64).get(iconUrl, 32 * 1024, false, deadline)
        assertEquals("Nat64UnknownException", (r as HttpResponse.Error).kind)
        assertTrue(t.endpoints.isEmpty())
        assertEquals(0, server.requestCount)
    }

    @Test
    fun aRedirectToASecondHostAsksBothSourcesAgain() {
        val nat64 = FakeNat64()
        val lookup = FakeLookup(publicA + ("b.example.com" to listOf(listOf("93.184.215.15"))))
        server.enqueue(MockResponse.Builder().code(302).addHeader("Location", "https://b.example.com/x").build())
        server.enqueue(ok("IMG:b"))
        val o = FaviconFetcher(getter(lookup, nat64 = nat64), decoder).fetchImage(URI("https://a.example.com/a.png"))
        assertTrue(o is FaviconOutcome.Found)
        assertEquals(2, nat64.reportedCalls.get())
        assertEquals(2, nat64.foundCalls.get())
    }

    @Test
    fun aProxiedRequestAsksNeitherSource() {
        val nat64 = FakeNat64()
        val selector = RecordingSelector(Proxy(Proxy.Type.HTTP, InetSocketAddress(InetAddress.getByName("127.0.0.1"), server.port)))
        server.enqueue(MockResponse.Builder().inTunnel().build())
        server.enqueue(ok("IMG:a"))
        assertTrue(getter(FakeLookup(emptyMap()), selector, nat64 = nat64).get(iconUrl, 32 * 1024, false, deadline) is HttpResponse.Ok)
        assertEquals(0, nat64.reportedCalls.get())
        assertEquals(0, nat64.foundCalls.get())
    }
}
