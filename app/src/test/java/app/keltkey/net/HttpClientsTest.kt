package app.keltkey.net

import mockwebserver3.MockResponse
import okhttp3.CookieJar
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI

/** The connection rule and the settings of the download clients (favicon-display-name T2, T9). No network. */
class HttpClientsTest {

    private val uri = URI("https://a.example.com/favicon.ico")

    private fun selector(answer: () -> List<Proxy>) = object : ProxySelector() {
        override fun select(uri: URI?): List<Proxy> = answer()
        override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) = Unit
    }

    private fun clientsWith(answer: () -> List<Proxy>) = HttpClients(FakeNat64(), { error("no lookup expected") }, { selector(answer) })

    private fun assertDirect(client: OkHttpClient) {
        assertTrue(client.dns is CheckingDns)
        assertSame(Proxy.NO_PROXY, client.proxy)
    }

    @Test
    fun noProxyAnEmptyAnswerOrAnIllegalArgumentGiveTheDirectClient() {
        assertDirect(clientsWith { listOf(Proxy.NO_PROXY) }.forUri(uri))
        assertDirect(clientsWith { emptyList() }.forUri(uri))
        assertDirect(clientsWith { throw IllegalArgumentException("bad uri") }.forUri(uri))
        assertDirect(HttpClients(FakeNat64(), proxies = { null }).forUri(uri))
    }

    @Test
    fun aConfiguredProxyIsUsedWithTheNormalLookup() {
        for (type in listOf(Proxy.Type.HTTP, Proxy.Type.SOCKS)) {
            val proxy = Proxy(type, InetSocketAddress("127.0.0.1", 8080))
            val client = clientsWith { listOf(proxy) }.forUri(uri)
            assertSame(proxy, client.proxy)
            assertSame(Dns.SYSTEM, client.dns)
        }
    }

    @Test
    fun theProxyChoiceIsMadePerRequest() {
        var answer = listOf(Proxy.NO_PROXY)
        val clients = clientsWith { answer }
        val direct = clients.forUri(uri)
        assertSame(direct, clients.forUri(URI("https://b.example.com/")))
        answer = listOf(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", 8080)))
        assertSame(Dns.SYSTEM, clients.forUri(uri).dns)
        answer = listOf(Proxy.NO_PROXY)
        assertSame(direct, clients.forUri(uri))
    }

    @Test
    fun everyClientHasTheSameSettings() {
        var answer = emptyList<Proxy>()
        val all = clientsWith { answer }
        val direct = all.forUri(uri)
        answer = listOf(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", 8080)))
        val clients = listOf(direct, all.forUri(uri))
        for (client in clients) {
            assertEquals(listOf(Protocol.HTTP_1_1), client.protocols)
            assertEquals(1, client.connectionSpecs.size)
            val spec = client.connectionSpecs.single()
            assertTrue(spec.isTls)
            assertNull(spec.cipherSuites)
            assertNull(spec.tlsVersions)
            assertFalse(client.followRedirects)
            assertFalse(client.followSslRedirects)
            assertTrue(client.fastFallback)
            assertTrue(client.retryOnConnectionFailure) // OkHttp's resends kept (maintainer decision)
            assertNull(client.cache)
            assertSame(CookieJar.NO_COOKIES, client.cookieJar)
            assertEquals(5_000, client.connectTimeoutMillis)
            assertEquals(5_000, client.readTimeoutMillis)
            assertEquals(5_000, client.writeTimeoutMillis)
            assertEquals(1, client.interceptors.size)
        }
        assertSame(clients[0].connectionPool, clients[1].connectionPool)
    }

    private fun proxyChallenge(challenge: String): Response {
        val connect = Request.Builder().url("https://a.example.com/").method("CONNECT", null)
            .header("User-Agent", "okhttp/5.5.1").build()
        return Response.Builder().request(connect).protocol(Protocol.HTTP_1_1).code(407).message("Proxy Authentication Required")
            .header("Proxy-Authenticate", challenge).build()
    }

    @Test
    fun theConnectRequestGetsTheGenericUserAgentAndARealChallengeFails() {
        val client = clientsWith { emptyList() }.forUri(uri)
        val connect = client.proxyAuthenticator.authenticate(null, proxyChallenge("OkHttp-Preemptive"))
        assertEquals("CONNECT", connect?.method)
        assertEquals(GENERIC_USER_AGENT, connect?.header("User-Agent"))
        assertNull(client.proxyAuthenticator.authenticate(null, proxyChallenge("Basic realm=\"proxy\"")))
    }

    @Test
    fun theDirectClientAsksTheSourcesAndAProxiedOneAsksNeither() {
        val nat64 = FakeNat64()
        val clients = HttpClients(nat64, { listOf(java.net.InetAddress.getByName("93.184.215.14")) }, { selector { emptyList() } })
        clients.forUri(uri).dns.lookup("a.example.com")
        assertEquals(1, nat64.reportedCalls.get())
        assertEquals(1, nat64.foundCalls.get())
        val proxied = HttpClients(nat64, { error("no lookup expected") }, {
            selector { listOf(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", 8080))) }
        }).forUri(uri)
        assertSame(Dns.SYSTEM, proxied.dns)
        assertEquals(1, nat64.reportedCalls.get())
        assertEquals(1, nat64.foundCalls.get())
    }

    private fun inReportedPrefix(t: TlsTestServer, address: String) = t.clients(
        FakeLookup(mapOf("a.example.com" to listOf(listOf(address)))),
        nat64 = FakeNat64(reported = prefixAnswer("2a02:db8:64::", 96)),
    ).forUri(uri)

    @Test
    fun anAddressInAReportedPrefixThatEmbedsAPrivateAddressGetsNoConnection() {
        TlsTestServer().use { t ->
            val call = inReportedPrefix(t, "2a02:db8:64::a00:1").newCall(Request.Builder().url("https://a.example.com/").build())
            val e = assertThrows(IOException::class.java) { call.execute().close() }
            assertTrue("$e", generateSequence<Throwable>(e) { it.cause }.any { it is PrivateAddressException })
            assertTrue(t.endpoints.isEmpty())
            assertEquals(0, t.server.requestCount)
        }
    }

    @Test
    fun anAddressInAReportedPrefixThatEmbedsAPublicAddressGetsAResponse() {
        TlsTestServer().use { t ->
            t.server.enqueue(MockResponse.Builder().body("ok").build())
            val call = inReportedPrefix(t, "2a02:db8:64::808:808").newCall(Request.Builder().url("https://a.example.com/").build())
            call.execute().use { response ->
                assertEquals(200, response.code)
                assertEquals("ok", response.body.string())
            }
            assertEquals(listOf<SocketAddress>(InetSocketAddress(InetAddress.getByName("2a02:db8:64::808:808"), 443)), t.endpoints.toList())
            assertEquals(1, t.server.requestCount)
        }
    }
}
