package app.keltkey.net

import mockwebserver3.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import java.io.Closeable
import java.net.ConnectException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketAddress
import java.util.Collections
import javax.net.SocketFactory

/**
 * A local HTTPS [MockWebServer] whose certificate covers [hosts], and the test-only wiring that makes it
 * reachable through [HttpClients]: a socket factory that records every `connect` endpoint and connects to
 * `127.0.0.1:<port>` instead, and a TLS client that trusts only the test root. The address policy is not
 * relaxed; a test reaches the server only through the injected lookup and sockets. No network.
 */
class TlsTestServer(hosts: List<String> = listOf("a.example.com", "b.example.com")) : Closeable {
    private val root = HeldCertificate.Builder().certificateAuthority(0).build()
    private val serverCert = HeldCertificate.Builder().signedBy(root).apply { hosts.forEach(::addSubjectAlternativeName) }.build()

    val server = MockWebServer().apply {
        useHttps(HandshakeCertificates.Builder().heldCertificate(serverCert, root.certificate).build().sslSocketFactory())
        start(InetAddress.getByName("127.0.0.1"), 0)
    }

    private val trust = HandshakeCertificates.Builder().addTrustedCertificate(root.certificate).build()

    /** Every endpoint a socket was asked to connect to, in order. */
    val endpoints: MutableList<SocketAddress> = Collections.synchronizedList(ArrayList())

    /** Addresses whose connect fails with ConnectException. */
    val refusing: MutableSet<InetAddress> = Collections.synchronizedSet(HashSet())

    private inner class RedirectingSocket : Socket() {
        override fun connect(endpoint: SocketAddress, timeout: Int) {
            endpoints += endpoint
            if ((endpoint as? InetSocketAddress)?.address in refusing) throw ConnectException("refused: $endpoint")
            super.connect(InetSocketAddress(InetAddress.getByName("127.0.0.1"), server.port), timeout)
        }
    }

    private val sockets = object : SocketFactory() {
        override fun createSocket(): Socket = RedirectingSocket()
        override fun createSocket(host: String?, port: Int): Socket = throw UnsupportedOperationException()
        override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket =
            throw UnsupportedOperationException()
        override fun createSocket(host: InetAddress?, port: Int): Socket = throw UnsupportedOperationException()
        override fun createSocket(address: InetAddress?, port: Int, localAddress: InetAddress?, localPort: Int): Socket =
            throw UnsupportedOperationException()
    }

    /** [HttpClients] with this server's sockets and trust; [lookup], [proxies] and [nat64] as given. */
    fun clients(
        lookup: (String) -> List<InetAddress>,
        proxies: () -> java.net.ProxySelector? = { null },
        nat64: Nat64Sources = FakeNat64(),
    ) = HttpClients(nat64, lookup, proxies) {
        socketFactory(sockets)
        sslSocketFactory(trust.sslSocketFactory(), trust.trustManager)
    }

    override fun close() = server.close()
}

/** Host → successive answers (the last one repeats); records every call. */
class FakeLookup(private val answers: Map<String, List<List<String>>>) : (String) -> List<InetAddress> {
    val calls: MutableList<String> = Collections.synchronizedList(ArrayList())

    override fun invoke(host: String): List<InetAddress> {
        val n = calls.count { it == host }
        calls += host
        val list = answers[host] ?: throw java.net.UnknownHostException(host)
        return list[minOf(n, list.size - 1)].map(InetAddress::getByName)
    }
}

/** Both prefix sources of [CheckingDns], each answering with its current answer (default: no prefix); counts the calls. */
class FakeNat64(
    @Volatile var reported: Nat64Answer = Nat64Answer.Prefixes(emptyList()),
    @Volatile var found: Nat64Answer = Nat64Answer.Prefixes(emptyList()),
) : Nat64Sources {
    @Volatile var reportedThrows: RuntimeException? = null
    @Volatile var foundThrows: RuntimeException? = null
    val reportedCalls = java.util.concurrent.atomic.AtomicInteger()
    val foundCalls = java.util.concurrent.atomic.AtomicInteger()

    override fun reported(): Nat64Answer {
        reportedCalls.incrementAndGet()
        reportedThrows?.let { throw it }
        return reported
    }

    override fun found(): Nat64Answer {
        foundCalls.incrementAndGet()
        foundThrows?.let { throw it }
        return found
    }
}

/** The prefix [address]/[length] as an answer. */
fun prefixAnswer(address: String, length: Int): Nat64Answer =
    Nat64Answer.Prefixes(listOf(Nat64Prefix.of(InetAddress.getByName(address).address, length)!!))
