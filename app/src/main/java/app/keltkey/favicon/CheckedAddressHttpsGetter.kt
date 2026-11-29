package app.keltkey.favicon

import java.io.BufferedInputStream
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.Socket
import java.net.SocketAddress
import java.net.URI
import java.net.UnknownHostException
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.net.SocketFactory
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLPeerUnverifiedException
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * One HTTPS GET to an address that passed [AddressPolicy] (favicon-display-name T2, T9, T14, T16, T19).
 * The host is resolved once; if ANY of its addresses is refused, no socket is opened
 * ([PRIVATE_ADDRESS]). Otherwise the socket connects to exactly a checked address, port 443, so a
 * second DNS answer cannot differ; this closes T9's limit for names that resolve to private addresses.
 * TLS uses the platform's default socket factory with the host name as SNI, and the platform's default
 * hostname verifier checks the certificate against the host name. A system HTTP proxy is used through
 * `CONNECT <checked address>:443`. No redirect following, no caches, no cookies, one request per
 * connection ([Http1]). Nothing here logs.
 */
class CheckedAddressHttpsGetter(
    private val clock: () -> Long = monotonicMillis,
    private val resolve: (String) -> List<InetAddress> = { InetAddress.getAllByName(it).toList() },
    private val sockets: SocketFactory = SocketFactory.getDefault(),
    private val tls: SSLSocketFactory = HttpsURLConnection.getDefaultSSLSocketFactory(),
    private val verifier: HostnameVerifier = HttpsURLConnection.getDefaultHostnameVerifier(),
    private val proxies: () -> ProxySelector? = { ProxySelector.getDefault() },
) : HttpsGetter {
    /**
     * Shared by all requests; thread-safe (T19). One daemon thread, so it never keeps the process alive.
     * A cancelled kill task leaves the queue at once instead of holding its socket until the deadline.
     */
    private val watchdog: ScheduledExecutorService =
        ScheduledThreadPoolExecutor(1) { r -> Thread(r, "KeltKey-favicon-watchdog").apply { isDaemon = true } }
            .apply { removeOnCancelPolicy = true }

    override fun get(url: URI, maxBytes: Int, truncate: Boolean, deadlineMillis: Long): HttpResponse {
        if (deadlineMillis - clock() <= 0) return HttpResponse.Error(TIME_BUDGET)
        if (!UrlPolicy.allowed(url)) return HttpResponse.Error("NotAllowed") // the hop rules; always port 443
        val host = url.host
        val addresses = try {
            resolve(host) // not bounded by the deadline (T16)
        } catch (e: Exception) {
            return HttpResponse.Error(e.javaClass.simpleName)
        }
        if (addresses.isEmpty()) return HttpResponse.Error("UnknownHostException")
        if (!addresses.all(AddressPolicy::allowed)) return HttpResponse.Error(PRIVATE_ADDRESS)
        val left = deadlineMillis - clock()
        if (left <= 0) return HttpResponse.Error(TIME_BUDGET)

        val current = AtomicReference<Socket?>()
        // Closes the socket of a blocked connect, handshake, header read or single read() at the deadline.
        val kill = watchdog.schedule({ closeQuietly(current.get()) }, left, TimeUnit.MILLISECONDS)
        var plain: Socket? = null
        try {
            plain = connect(url, addresses, deadlineMillis, current)
            val ssl = tls.createSocket(plain, host, PORT, true) as SSLSocket
            current.set(ssl)
            ssl.soTimeout = timeout(deadlineMillis)
            ssl.startHandshake()
            if (!verifier.verify(host, ssl.session)) throw SSLPeerUnverifiedException(host)
            ssl.outputStream.apply { write(Http1.request(url)); flush() }
            val input = BufferedInputStream(ssl.inputStream)
            val head = Http1.readHead(input)
            when (head.code) {
                200 -> Unit
                301, 302, 303, 307, 308 -> return HttpResponse.Redirect(head.header("Location"))
                else -> return HttpResponse.Status(head.code) // body not read
            }
            if (!truncate && Http1.declaredLength(head) > maxBytes) return HttpResponse.TooLarge
            return when (val r = readAtMost(Http1.body(head, input), maxBytes, truncate, deadlineMillis, clock)) {
                is ReadResult.Bytes -> HttpResponse.Ok(r.bytes)
                ReadResult.TooLarge -> HttpResponse.TooLarge
                ReadResult.TimeBudget -> HttpResponse.Error(TIME_BUDGET)
            }
        } catch (e: Exception) {
            // The watchdog's close surfaces as a SocketException.
            return HttpResponse.Error(if (clock() >= deadlineMillis) TIME_BUDGET else e.javaClass.simpleName)
        } finally {
            kill.cancel(false)
            closeQuietly(current.get())
            closeQuietly(plain)
        }
    }

    /**
     * A connected plain socket to the first checked address that accepts, directly or through the
     * system HTTP proxy. Every address in [addresses] passed [AddressPolicy].
     */
    private fun connect(url: URI, addresses: List<InetAddress>, deadlineMillis: Long, current: AtomicReference<Socket?>): Socket {
        val proxy = proxyFor(url)
        var last: IOException? = null
        for (address in addresses) {
            if (clock() >= deadlineMillis) break
            val socket = sockets.createSocket()
            current.set(socket)
            try {
                val timeout = timeout(deadlineMillis)
                socket.soTimeout = timeout
                if (proxy == null) {
                    socket.connect(InetSocketAddress(address, PORT), timeout) // no lookup: exactly this address
                } else {
                    socket.connect(proxy, timeout)
                    socket.getOutputStream().apply { write(Http1.connect(address)); flush() }
                    val reply = Http1.readHead(socket.getInputStream())
                    if (reply.code != 200) throw IOException("CONNECT ${reply.code}")
                }
                return socket
            } catch (e: IOException) {
                closeQuietly(socket)
                current.set(null)
                last = e
            }
        }
        throw last ?: IOException(TIME_BUDGET)
    }

    /** The system HTTP proxy's address, or null to connect directly. The proxy itself is not policy-checked. */
    private fun proxyFor(url: URI): SocketAddress? {
        val proxy = try {
            proxies()?.select(url)?.firstOrNull()
        } catch (e: IllegalArgumentException) {
            null
        }
        if (proxy == null || proxy.type() != Proxy.Type.HTTP) return null
        val address = proxy.address() as? InetSocketAddress ?: return null
        if (!address.isUnresolved) return address
        val resolved = resolve(address.hostString).firstOrNull() ?: throw UnknownHostException(address.hostString)
        return InetSocketAddress(resolved, address.port)
    }

    private fun timeout(deadlineMillis: Long): Int =
        minOf(TIMEOUT_MS, deadlineMillis - clock()).toInt().coerceAtLeast(1) // 0 would mean "no timeout"

    private fun closeQuietly(socket: Socket?) {
        try {
            socket?.close()
        } catch (e: IOException) {
            // nothing left to release
        }
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
        const val PORT = 443
    }
}
