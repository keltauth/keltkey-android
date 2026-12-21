package app.keltkey.net

import okhttp3.Authenticator
import okhttp3.ConnectionSpec
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Protocol
import java.net.InetAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.URI
import java.util.concurrent.TimeUnit

/**
 * The OkHttp clients of every HTTPS download KeltKey makes: site icons, code pictures and `assetlinks.json`
 * (favicon-display-name T2, T9, network-on-request M6). favicon-display-name T14 ("no OkHttp",
 * HttpsURLConnection) is superseded by a maintainer decision: HttpsURLConnection cannot be made to
 * connect to an address KeltKey checked, OkHttp can, through its [Dns].
 *
 * The connection rule, chosen by [forUri] for every request and every redirect hop from the system's proxy
 * setting (`ProxySelector.getDefault().select(uri)`; Wi-Fi proxy, PAC, VPN, work profile). Only the first
 * entry is used; an empty answer or an IllegalArgumentException means no proxy.
 * - **No proxy:** [Proxy.NO_PROXY] and [CheckingDns]. The host is resolved once and refused if ANY address
 *   fails [AddressPolicy], or is inside a NAT64 prefix of the network and embeds an IPv4 address that fails it.
 *   The two sources of those prefixes, the prefix Android reports for the active network and KeltKey's
 *   `ipv4only.arpa` query, are [nat64]; they are asked at every name resolution, in that order, and the query only
 *   when everything before it allowed the host. When they cannot determine the prefixes, [Nat64UnknownException]
 *   fails the download (nat64-network-prefix M8, M10, M16). OkHttp connects only to the checked addresses, so DNS
 *   rebinding cannot change the target.
 * - **HTTP or SOCKS proxy:** that proxy and OkHttp's normal lookup ([Dns.SYSTEM]). The target is neither
 *   resolved nor checked locally; OkHttp sends `CONNECT <host>:443` (SOCKS: the host name). Resolving the name
 *   and protecting internal hosts are the proxy's job. The proxy's own address is not checked either (proxies
 *   usually sit in the LAN): an HTTP proxy's host name goes through this client's [Dns], which is why this
 *   client does not use [CheckingDns].
 *
 * Settings of every client:
 * - HTTP/1.1 only, and the platform's TLS versions and cipher suites, so the ClientHello is the one
 *   HttpsURLConnection sent. No cleartext spec, so an `http:` URL fails. TLS SNI and the certificate check
 *   use the host name (OkHttp's default).
 * - Happy Eyeballs ([OkHttpClient.Builder.fastFallback]) on: IPv4 and IPv6 are tried in parallel, but only
 *   checked addresses. The app-list download must not wait out a 5 s connect timeout on broken IPv6, and one
 *   configuration serves both downloads.
 * - Connections are reused (one shared pool); a pooled connection goes only to an address that was checked
 *   when it was opened, and a direct and a proxied connection are never mixed.
 * - No redirect following (callers follow them and re-apply their rules per hop), no cookies, no cache.
 * - OkHttp's automatic resends are kept (maintainer decision: with connection reuse, they recover a
 *   pooled connection the server has closed). OkHttp sends the same GET again:
 *   - once after a `408`, unless it carries a `Retry-After` above 0;
 *   - once after a `503` with `Retry-After: 0`;
 *   - after an I/O failure it can recover from (for example a stale pooled connection or a reset), even if
 *     the request may already have been sent, on a new connection while a route is left. It does not resend
 *     after a certificate or TLS-peer error, a protocol error, a timeout once the request was sent, or a cancel.
 *
 *   The same status never triggers two resends in a row, OkHttp stops after 20 follow-ups, and the call
 *   timeout covers every resend. A resend stays on the same client and URL. Without a proxy it goes only to
 *   checked addresses: a reused or retried connection was opened to a checked address, and a new route
 *   planner (after a `408` or `503`) looks the name up again through [CheckingDns]. Redirects are still
 *   returned to the caller.
 * - [GENERIC_USER_AGENT] on every request (never OkHttp's default), also on the proxy's CONNECT request.
 * - 5 s connect, read and write timeouts; a caller sets the call timeout for its overall budget.
 *
 * [nat64] gives the network's NAT64 prefixes to [CheckingDns]. [lookup] and [proxies] are injectable for tests;
 * [configure] is for tests only (socket and TLS factories).
 * Nothing here logs.
 */
class HttpClients(
    nat64: Nat64Sources,
    lookup: (String) -> List<InetAddress> = Dns.SYSTEM::lookup,
    private val proxies: () -> ProxySelector? = { ProxySelector.getDefault() },
    configure: OkHttpClient.Builder.() -> Unit = {},
) {
    private val base: OkHttpClient = OkHttpClient.Builder()
        .protocols(listOf(Protocol.HTTP_1_1))
        .connectionSpecs(
            listOf(ConnectionSpec.Builder(ConnectionSpec.MODERN_TLS).allEnabledTlsVersions().allEnabledCipherSuites().build()),
        )
        .followRedirects(false)
        .followSslRedirects(false)
        .fastFallback(true)
        .connectTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .readTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .writeTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .proxyAuthenticator(connectUserAgent)
        .addInterceptor { chain -> chain.proceed(chain.request().newBuilder().header("User-Agent", GENERIC_USER_AGENT).build()) }
        .apply(configure)
        .build()

    private val direct: OkHttpClient = base.newBuilder().proxy(Proxy.NO_PROXY).dns(CheckingDns(nat64, lookup)).build()

    /** The client for [uri] under the connection rule above. Call it again for every redirect hop. */
    fun forUri(uri: URI): OkHttpClient {
        val proxy = try {
            proxies()?.select(uri)?.firstOrNull()
        } catch (e: IllegalArgumentException) {
            null
        }
        if (proxy == null || proxy.type() == Proxy.Type.DIRECT) return direct
        return base.newBuilder().proxy(proxy).dns(Dns.SYSTEM).build() // shares the pool and the dispatcher
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L

        /**
         * Gives OkHttp's CONNECT request [GENERIC_USER_AGENT] instead of `okhttp/x`. OkHttp asks with a fake
         * `Proxy-Authenticate: OkHttp-Preemptive` challenge before every CONNECT; a real 407 gets null and fails.
         */
        val connectUserAgent = Authenticator { _, response ->
            if (response.challenges().any { it.scheme.equals("OkHttp-Preemptive", ignoreCase = true) }) {
                response.request.newBuilder().header("User-Agent", GENERIC_USER_AGENT).build()
            } else {
                null
            }
        }
    }
}
