package app.keltkey.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.DnsResolver
import android.os.CancellationSignal
import java.net.InetAddress
import java.util.concurrent.Executor

/**
 * The Android implementation of [Nat64Sources] (nat64-network-prefix §4.2, §4.3). It holds only the
 * [ConnectivityManager] and the [DnsResolver] and stores and logs nothing (M18).
 */
class AndroidNat64Sources(context: Context) : Nat64Sources {
    private val connectivity: ConnectivityManager? = context.getSystemService(ConnectivityManager::class.java)

    // DnsResolver.getInstance() is deprecated; its replacement constructor needs API 37 or SDK extension 22.
    @Suppress("DEPRECATION")
    private val resolver: DnsResolver = DnsResolver.getInstance()

    /** The prefix of the active network's link properties. Only the active network, not a VPN's underlying networks (M9). */
    override fun reported(): Nat64Answer = try {
        val cm = connectivity
        val network = cm?.activeNetwork
        val properties = network?.let(cm::getLinkProperties)
        when {
            cm == null -> Nat64Answer.Unknown("no connectivity service")
            network == null -> Nat64Answer.Unknown("no active network")
            properties == null -> Nat64Answer.Unknown("no link properties")
            else -> reportedAnswer(properties.nat64Prefix?.rawAddress, properties.nat64Prefix?.prefixLength ?: 0)
        }
    } catch (e: RuntimeException) {
        Nat64Answer.Unknown("reported prefix ${e.javaClass.simpleName}")
    }

    /** The AAAA query for `ipv4only.arpa` (RFC 7050) through the system resolver, with its cache (M12). */
    override fun found(): Nat64Answer = awaitAnswer(LOOKUP_WAIT_MS) { deliver ->
        val signal = CancellationSignal()
        resolver.query(
            null, "ipv4only.arpa", DnsResolver.TYPE_AAAA, DnsResolver.FLAG_EMPTY, Executor { it.run() }, signal,
            object : DnsResolver.Callback<List<InetAddress>> {
                override fun onAnswer(answer: List<InetAddress>, rcode: Int) = deliver(ipv4OnlyAnswer(answer, rcode))
                override fun onError(error: DnsResolver.DnsException) = deliver(ipv4OnlyError(error.code))
            },
        )
        signal::cancel
    }
}
