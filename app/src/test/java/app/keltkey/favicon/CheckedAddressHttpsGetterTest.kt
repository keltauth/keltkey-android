package app.keltkey.favicon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.ConnectException
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.Socket
import java.net.SocketAddress
import java.net.URI
import javax.net.SocketFactory
import javax.net.ssl.HandshakeCompletedListener
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLSession
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * The resolve-once address check, the connection to exactly the checked address, SNI and hostname
 * verification, and the response mapping of [CheckedAddressHttpsGetter] (favicon-display-name T9, T14,
 * T16). Fake resolver, sockets, TLS and clock; no network.
 */
class CheckedAddressHttpsGetterTest {

    private var now = 1_000L
    private val clock = { now }
    private val deadline get() = now + 30_000

    private fun ip(literal: String): InetAddress = InetAddress.getByName(literal)

    /** ::ffff:192.168.1.1 kept as an Inet6Address. */
    private val mappedPrivate: InetAddress = Inet6Address.getByAddress(
        null,
        ByteArray(16).also { b ->
            b[10] = 0xff.toByte(); b[11] = 0xff.toByte()
            b[12] = 192.toByte(); b[13] = 168.toByte(); b[14] = 1; b[15] = 1
        },
        -1,
    )

    private val public = ip("203.0.113.10")

    /** A plain socket: records where it connects; scripted CONNECT reply. */
    private class RecordingSocket(private val fail: Boolean, reply: ByteArray) : Socket() {
        var endpoint: SocketAddress? = null
        val out = ByteArrayOutputStream()
        private val input = ByteArrayInputStream(reply)
        var closed = false

        override fun connect(endpoint: SocketAddress?, timeout: Int) {
            this.endpoint = endpoint
            if (fail) throw ConnectException("refused")
        }

        override fun connect(endpoint: SocketAddress?) = connect(endpoint, 0)
        override fun setSoTimeout(timeout: Int) = Unit
        override fun getInputStream(): InputStream = input
        override fun getOutputStream(): OutputStream = out
        override fun close() {
            closed = true
        }
    }

    private class Sockets(private val failFirst: Int = 0, private val connectReply: String = "") : SocketFactory() {
        val created = ArrayList<RecordingSocket>()

        override fun createSocket(): Socket =
            RecordingSocket(created.size < failFirst, connectReply.toByteArray()).also { created += it }

        override fun createSocket(host: String?, port: Int): Socket = throw UnsupportedOperationException()
        override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket =
            throw UnsupportedOperationException()
        override fun createSocket(host: InetAddress?, port: Int): Socket = throw UnsupportedOperationException()
        override fun createSocket(address: InetAddress?, port: Int, localAddress: InetAddress?, localPort: Int): Socket =
            throw UnsupportedOperationException()
    }

    private class FakeSslSocket(response: ByteArray) : SSLSocket() {
        val out = ByteArrayOutputStream()
        private val input = ByteArrayInputStream(response)
        private val session = java.lang.reflect.Proxy.newProxyInstance(
            SSLSession::class.java.classLoader,
            arrayOf(SSLSession::class.java),
        ) { _, _, _ -> null } as SSLSession

        override fun getInputStream(): InputStream = input
        override fun getOutputStream(): OutputStream = out
        override fun setSoTimeout(timeout: Int) = Unit
        override fun close() = Unit
        override fun startHandshake() = Unit
        override fun getSession(): SSLSession = session
        override fun getSupportedCipherSuites(): Array<String> = emptyArray()
        override fun getEnabledCipherSuites(): Array<String> = emptyArray()
        override fun setEnabledCipherSuites(suites: Array<String>?) = Unit
        override fun getSupportedProtocols(): Array<String> = emptyArray()
        override fun getEnabledProtocols(): Array<String> = emptyArray()
        override fun setEnabledProtocols(protocols: Array<String>?) = Unit
        override fun addHandshakeCompletedListener(listener: HandshakeCompletedListener?) = Unit
        override fun removeHandshakeCompletedListener(listener: HandshakeCompletedListener?) = Unit
        override fun setUseClientMode(mode: Boolean) = Unit
        override fun getUseClientMode(): Boolean = true
        override fun setNeedClientAuth(need: Boolean) = Unit
        override fun getNeedClientAuth(): Boolean = false
        override fun setWantClientAuth(want: Boolean) = Unit
        override fun getWantClientAuth(): Boolean = false
        override fun setEnableSessionCreation(flag: Boolean) = Unit
        override fun getEnableSessionCreation(): Boolean = true
    }

    /** Records (plain socket, host, port); answers with the scripted response of the host. */
    private class FakeTls(private val responses: Map<String, String>) : SSLSocketFactory() {
        class Call(val plain: Socket?, val host: String?, val port: Int)

        val calls = ArrayList<Call>()
        val sockets = ArrayList<FakeSslSocket>()

        override fun createSocket(s: Socket?, host: String?, port: Int, autoClose: Boolean): Socket {
            calls += Call(s, host, port)
            return FakeSslSocket(responses.getValue(host!!).toByteArray()).also { sockets += it }
        }

        override fun getDefaultCipherSuites(): Array<String> = emptyArray()
        override fun getSupportedCipherSuites(): Array<String> = emptyArray()
        override fun createSocket(host: String?, port: Int): Socket = throw UnsupportedOperationException()
        override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket =
            throw UnsupportedOperationException()
        override fun createSocket(host: InetAddress?, port: Int): Socket = throw UnsupportedOperationException()
        override fun createSocket(address: InetAddress?, port: Int, localAddress: InetAddress?, localPort: Int): Socket =
            throw UnsupportedOperationException()
    }

    /** Host → successive answers; the last answer repeats. */
    private class Resolver(private val answers: Map<String, List<List<InetAddress>>>) : (String) -> List<InetAddress> {
        val calls = ArrayList<String>()

        override fun invoke(host: String): List<InetAddress> {
            val n = calls.count { it == host }
            calls += host
            val list = answers.getValue(host)
            return list[minOf(n, list.size - 1)]
        }
    }

    private class Verifier(private val result: Boolean = true) : HostnameVerifier {
        val hosts = ArrayList<String?>()

        override fun verify(hostname: String?, session: SSLSession?): Boolean {
            hosts += hostname
            return result
        }
    }

    private fun ok(body: String) = "HTTP/1.1 200 OK\r\nContent-Length: ${body.length}\r\n\r\n$body"

    private val iconUrl = URI("https://icons.example.com/favicon.ico")

    private fun getter(
        resolver: Resolver,
        sockets: Sockets = Sockets(),
        tls: FakeTls = FakeTls(mapOf("icons.example.com" to ok("IMG:a"))),
        verifier: Verifier = Verifier(),
        proxies: () -> ProxySelector? = { null },
    ) = CheckedAddressHttpsGetter(clock, resolver, sockets, tls, verifier, proxies)

    private fun resolver(vararg answers: InetAddress) = Resolver(mapOf("icons.example.com" to listOf(answers.toList())))

    // --- the address check

    @Test
    fun eachPrivateAnswerIsRefusedBeforeAnySocketExists() {
        val refused = listOf("10.0.0.1", "192.168.1.1", "127.0.0.1", "100.64.0.1", "169.254.1.1", "fd00::1", "::ffff:192.168.1.1")
            .map(::ip) + mappedPrivate
        for (address in refused) {
            val sockets = Sockets()
            val tls = FakeTls(emptyMap())
            val r = getter(resolver(address), sockets, tls).get(iconUrl, 32 * 1024, false, deadline)
            assertEquals("$address", PRIVATE_ADDRESS, (r as HttpResponse.Error).kind)
            assertTrue("$address", sockets.created.isEmpty())
            assertTrue("$address", tls.calls.isEmpty())
        }
    }

    @Test
    fun onePrivateAnswerAmongPublicOnesRefusesTheHost() {
        val sockets = Sockets()
        val r = getter(resolver(public, ip("10.0.0.1")), sockets).get(iconUrl, 32 * 1024, false, deadline)
        assertEquals(PRIVATE_ADDRESS, (r as HttpResponse.Error).kind)
        assertTrue(sockets.created.isEmpty())
    }

    @Test
    fun aPublicAnswerIsConnectedExactlyWithTheHostNameForTlsAndVerification() {
        val sockets = Sockets()
        val tls = FakeTls(mapOf("icons.example.com" to ok("IMG:a")))
        val verifier = Verifier()
        val r = getter(resolver(public), sockets, tls, verifier).get(iconUrl, 32 * 1024, false, deadline)

        assertEquals("IMG:a", String((r as HttpResponse.Ok).body))
        val endpoint = sockets.created.single().endpoint as InetSocketAddress
        assertEquals(InetSocketAddress(public, 443), endpoint)
        assertSame(public, endpoint.address)
        assertFalse(endpoint.isUnresolved)
        val call = tls.calls.single()
        assertSame(sockets.created.single(), call.plain)
        assertEquals("icons.example.com", call.host)
        assertEquals(443, call.port)
        assertEquals(listOf<String?>("icons.example.com"), verifier.hosts)
        assertTrue(String(tls.sockets.single().out.toByteArray()).startsWith("GET /favicon.ico HTTP/1.1\r\nHost: icons.example.com\r\n"))
    }

    @Test
    fun aSecondDnsAnswerIsNeverUsed() {
        val resolver = Resolver(mapOf("icons.example.com" to listOf(listOf(public), listOf(ip("192.168.1.1")))))
        val sockets = Sockets()
        val g = getter(resolver, sockets)

        assertTrue(g.get(iconUrl, 32 * 1024, false, deadline) is HttpResponse.Ok)
        assertEquals(1, resolver.calls.size)
        assertEquals(InetSocketAddress(public, 443), sockets.created.single().endpoint)

        val second = g.get(iconUrl, 32 * 1024, false, deadline)
        assertEquals(PRIVATE_ADDRESS, (second as HttpResponse.Error).kind)
        assertEquals(2, resolver.calls.size)
        assertEquals(1, sockets.created.size)
    }

    @Test
    fun aFailedHostnameVerificationSendsNoRequest() {
        val tls = FakeTls(mapOf("icons.example.com" to ok("IMG:a")))
        val r = getter(resolver(public), tls = tls, verifier = Verifier(false)).get(iconUrl, 32 * 1024, false, deadline)
        assertEquals("SSLPeerUnverifiedException", (r as HttpResponse.Error).kind)
        assertEquals(0, tls.sockets.single().out.size())
    }

    @Test
    fun aPortOtherThan443IsRefusedWithoutALookup() {
        val resolver = resolver(public)
        val r = getter(resolver).get(URI("https://icons.example.com:8443/x"), 32 * 1024, false, deadline)
        assertEquals("NotAllowed", (r as HttpResponse.Error).kind)
        assertTrue(resolver.calls.isEmpty())
    }

    @Test
    fun aFailedConnectMovesToTheNextCheckedAddress() {
        val second = ip("203.0.113.11")
        val sockets = Sockets(failFirst = 1)
        val r = getter(resolver(public, second), sockets).get(iconUrl, 32 * 1024, false, deadline)
        assertTrue(r is HttpResponse.Ok)
        assertEquals(listOf(InetSocketAddress(public, 443), InetSocketAddress(second, 443)), sockets.created.map { it.endpoint })
        assertTrue(sockets.created[0].closed)
    }

    @Test
    fun anHttpProxyIsAskedForExactlyTheCheckedAddress() {
        val proxyIp = ip("192.168.1.10") // user-configured, not checked
        val resolver = Resolver(mapOf("icons.example.com" to listOf(listOf(public)), "proxy.lan" to listOf(listOf(proxyIp))))
        val sockets = Sockets(connectReply = "HTTP/1.1 200 Connection established\r\n\r\n")
        val tls = FakeTls(mapOf("icons.example.com" to ok("IMG:a")))
        val selector = object : ProxySelector() {
            override fun select(uri: URI?): List<Proxy> =
                listOf(Proxy(Proxy.Type.HTTP, InetSocketAddress.createUnresolved("proxy.lan", 3128)))

            override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) = Unit
        }
        val r = getter(resolver, sockets, tls, proxies = { selector }).get(iconUrl, 32 * 1024, false, deadline)

        assertTrue(r is HttpResponse.Ok)
        val plain = sockets.created.single()
        assertEquals(InetSocketAddress(proxyIp, 3128), plain.endpoint)
        assertTrue(String(plain.out.toByteArray()).startsWith("CONNECT 203.0.113.10:443 HTTP/1.1\r\n"))
        assertEquals("icons.example.com", tls.calls.single().host)
        assertSame(plain, tls.calls.single().plain)
    }

    // --- the response mapping

    @Test
    fun redirectsStatusesAndOversizedBodiesAreMapped() {
        fun get(response: String) =
            getter(resolver(public), tls = FakeTls(mapOf("icons.example.com" to response))).get(iconUrl, 32 * 1024, false, deadline)

        val redirect = get("HTTP/1.1 302 Found\r\nLocation: https://b.example.com/i.ico\r\n\r\n")
        assertEquals("https://b.example.com/i.ico", (redirect as HttpResponse.Redirect).location)
        assertEquals(404, (get("HTTP/1.1 404 Not Found\r\nContent-Length: 3\r\n\r\nno!") as HttpResponse.Status).code)
        assertEquals(HttpResponse.TooLarge, get("HTTP/1.1 200 OK\r\nContent-Length: 40000\r\n\r\n"))
    }

    @Test
    fun aPassedDeadlineMakesNoLookup() {
        val resolver = resolver(public)
        val r = getter(resolver).get(iconUrl, 32 * 1024, false, now)
        assertEquals(TIME_BUDGET, (r as HttpResponse.Error).kind)
        assertTrue(resolver.calls.isEmpty())
    }

    // --- with the fetcher

    @Test
    fun aRedirectToAPrivateHostIsRefusedInTheFetcher() {
        val resolver = Resolver(
            mapOf("cdn.example.com" to listOf(listOf(public)), "router.example" to listOf(listOf(ip("192.168.1.1")))),
        )
        val sockets = Sockets()
        val tls = FakeTls(mapOf("cdn.example.com" to "HTTP/1.1 302 Found\r\nLocation: https://router.example/a.png\r\n\r\n"))
        val decoder = IconDecoder { bytes -> if (String(bytes).startsWith("IMG")) DecodedIcon(bytes, 16, 16) else null }
        val fetcher = FaviconFetcher(getter(resolver, sockets, tls), decoder, clock)

        val o = fetcher.fetchImage(URI("https://cdn.example.com/a.png")) as FaviconOutcome.NotFound
        assertEquals(listOf("IMAGE_URL@cdn.example.com: PrivateAddress"), o.attempts.map { "${it.source}@${it.host}: ${it.reason}" })
        assertEquals(listOf("cdn.example.com", "router.example"), resolver.calls)
        assertEquals(listOf<SocketAddress?>(InetSocketAddress(public, 443)), sockets.created.map { it.endpoint })
    }
}
