package app.keltkey.verification

import app.keltkey.net.FakeLookup
import app.keltkey.net.FakeNat64
import app.keltkey.net.Nat64Answer
import app.keltkey.net.Nat64UnknownException
import app.keltkey.net.prefixAnswer
import app.keltkey.net.GENERIC_USER_AGENT
import app.keltkey.net.PrivateAddressException
import app.keltkey.net.TlsTestServer
import mockwebserver3.MockResponse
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
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * The `assetlinks.json` download on the shared clients (network-on-request M6): the connection rule,
 * no redirect, the decoded-size cap and the User-Agent, against a local HTTPS MockWebServer. No network.
 */
class AssetLinksDownloadTest {

    private val t = TlsTestServer(listOf("rp.example.com"))
    private val server get() = t.server
    private val publicRp = FakeLookup(mapOf("rp.example.com" to listOf(listOf("93.184.215.14"))))

    @After
    fun close() = t.close()

    private fun download(lookup: FakeLookup = publicRp, selector: ProxySelector? = null, nat64: FakeNat64 = FakeNat64()) =
        downloadAssetLinks(t.clients(lookup, { selector }, nat64), "rp.example.com")

    private fun failed(r: AssetLinksDownload) = r as AssetLinksDownload.Failed

    @Test
    fun aListIsDownloadedWithTheGenericUserAgent() {
        server.enqueue(MockResponse.Builder().body("[]").build())
        assertEquals("[]", (download() as AssetLinksDownload.Ok).json)
        val request = server.takeRequest(1, TimeUnit.SECONDS)!!
        assertEquals("GET /.well-known/assetlinks.json HTTP/1.1", request.requestLine)
        assertEquals(GENERIC_USER_AGENT, request.headers["User-Agent"])
        assertNull(request.headers["Cookie"])
    }

    @Test
    fun aSiteThatResolvesToAPrivateAddressIsNotContacted() {
        val r = failed(download(FakeLookup(mapOf("rp.example.com" to listOf(listOf("10.0.0.1"))))))
        assertEquals("fetch failed", r.why)
        assertTrue("${r.cause}", generateSequence<Throwable>(r.cause) { it.cause }.any { it is PrivateAddressException })
        assertTrue(t.endpoints.isEmpty())
        assertEquals(0, server.requestCount)
    }

    @Test
    fun aSiteInAReportedPrefixThatEmbedsAPrivateAddressIsNotContacted() {
        val lookup = FakeLookup(mapOf("rp.example.com" to listOf(listOf("2a02:db8:64::a00:1"))))
        val r = failed(download(lookup, nat64 = FakeNat64(reported = prefixAnswer("2a02:db8:64::", 96))))
        assertEquals("fetch failed", r.why)
        assertTrue("${r.cause}", generateSequence<Throwable>(r.cause) { it.cause }.any { it is PrivateAddressException })
        assertTrue(t.endpoints.isEmpty())
        assertEquals(0, server.requestCount)
    }

    @Test
    fun aSiteWhosePrefixesCannotBeDeterminedIsNotContacted() {
        val r = failed(download(nat64 = FakeNat64(found = Nat64Answer.Unknown("ipv4only.arpa rcode 3"))))
        assertEquals("fetch failed", r.why)
        assertTrue("${r.cause}", generateSequence<Throwable>(r.cause) { it.cause }.any { it is Nat64UnknownException })
        assertTrue(t.endpoints.isEmpty())
        assertEquals(0, server.requestCount)
    }

    @Test
    fun aRedirectIsNotFollowed() {
        server.enqueue(MockResponse.Builder().code(301).addHeader("Location", "https://rp.example.com/other.json").build())
        val r = failed(download())
        assertEquals("HTTP 301", r.why)
        assertNull(r.cause)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun aResendGoesOnlyToTheCheckedAddressAndARedirectIsStillNotFollowed() {
        // OkHttp's automatic resends are kept (maintainer decision).
        server.enqueue(MockResponse.Builder().code(503).addHeader("Retry-After", "0").build())
        server.enqueue(MockResponse.Builder().code(301).addHeader("Location", "https://rp.example.com/other.json").build())
        assertEquals("HTTP 301", failed(download()).why)
        assertEquals(2, server.requestCount)
        assertEquals(listOf("rp.example.com"), publicRp.calls)
        val checked = InetSocketAddress(InetAddress.getByName("93.184.215.14"), 443)
        assertTrue("${t.endpoints}", t.endpoints.isNotEmpty() && t.endpoints.all { it == checked })
    }

    @Test
    fun theSizeCapHoldsForPlainAndGzipBodies() {
        val max = DigitalAssetLinks.MAX_BODY
        server.enqueue(MockResponse.Builder().body("x".repeat(max + 1)).build())
        val gzip = Buffer().also { out -> GzipSink(out).buffer().use { it.write(ByteArray(max + 1) { ' '.code.toByte() }) } }
        assertTrue(gzip.size < max / 16)
        server.enqueue(MockResponse.Builder().addHeader("Content-Encoding", "gzip").body(gzip).build())

        assertEquals("body too large", failed(download()).why)
        assertEquals("body too large", failed(download()).why)
    }

    @Test
    fun throughAnHttpProxyTheHostNameIsSentAndNothingIsResolved() {
        val lookup = FakeLookup(emptyMap())
        val proxy = Proxy(Proxy.Type.HTTP, InetSocketAddress(InetAddress.getByName("127.0.0.1"), server.port))
        val selector = object : ProxySelector() {
            override fun select(uri: URI?): List<Proxy> = listOf(proxy)
            override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) = Unit
        }
        server.enqueue(MockResponse.Builder().inTunnel().build())
        server.enqueue(MockResponse.Builder().body("[]").build())

        assertEquals("[]", (download(lookup, selector) as AssetLinksDownload.Ok).json)
        val connect = server.takeRequest(1, TimeUnit.SECONDS)!!
        assertEquals("CONNECT rp.example.com:443 HTTP/1.1", connect.requestLine)
        assertEquals(GENERIC_USER_AGENT, connect.headers["User-Agent"])
        assertTrue(lookup.calls.isEmpty())
    }

    @Test
    fun aCallCancelledThroughOnCallFailsAtOnce() {
        // app-check-on-use T3: Cancel closes the connection while the server still delays the body.
        server.enqueue(MockResponse.Builder().body("[]").bodyDelay(4, TimeUnit.SECONDS).build())
        val canceller = Executors.newSingleThreadScheduledExecutor()
        try {
            val start = System.nanoTime()
            val r = downloadAssetLinks(t.clients(publicRp, { null }), "rp.example.com", onCall = { call ->
                canceller.schedule({ call.cancel() }, 200, TimeUnit.MILLISECONDS)
            })
            val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)
            val failed = failed(r)
            assertEquals("fetch failed", failed.why)
            assertTrue("${failed.cause}", failed.cause is IOException)
            assertTrue("took $elapsedMs ms", elapsedMs < 3000)
        } finally {
            canceller.shutdownNow()
        }
    }
}
