package app.keltkey.net

import okhttp3.Dns
import java.net.InetAddress
import java.net.UnknownHostException

/**
 * The name lookup of every connection KeltKey makes without a proxy (favicon-display-name T9;
 * used by [HttpClients]). All checks of a name resolution and their order live here. For every host name, in this
 * order (nat64-network-prefix M8, M10, M13):
 * 1. It resolves the host once through [lookup]; an empty answer is an [UnknownHostException].
 * 2. It refuses the host with [PrivateAddressException] if ANY address is refused by [allowed] ([AddressPolicy],
 *    global-addresses-and-unlisted-origins M1). No source below is asked.
 * 3. It asks [Nat64Sources.reported], the prefix Android reports for the active network, and refuses the host with
 *    [PrivateAddressException] if an address inside it embeds an IPv4 address [allowed] refuses. No `ipv4only.arpa`
 *    query is made then.
 * 4. It asks [Nat64Sources.found], the prefixes of KeltKey's `ipv4only.arpa` query, and checks the same way.
 * 5. It returns exactly the checked addresses, unchanged and in order.
 *
 * When a source cannot determine the prefixes, or throws, no address is returned and the lookup throws
 * [Nat64UnknownException] (M16). Nothing is kept between lookups, so each name resolution asks both sources again,
 * and concurrent lookups are independent. [allowed] stays a constructor argument, with no global switch or shared
 * state.
 * OkHttp connects only to the returned addresses (`InetSocketAddress(address, 443)`, no second lookup), so
 * DNS rebinding cannot change the target. OkHttp skips [Dns] for IP literals, which is why
 * [app.keltkey.favicon.UrlPolicy] refuses them first. Only [lookup] is overridden, so OkHttp's default
 * [Dns.newCall] calls it synchronously. Nothing here logs.
 */
class CheckingDns(
    private val nat64: Nat64Sources,
    private val lookup: (String) -> List<InetAddress> = Dns.SYSTEM::lookup,
    private val allowed: (InetAddress) -> Boolean = AddressPolicy::allowed,
) : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val addresses = lookup.invoke(hostname)
        if (addresses.isEmpty()) throw UnknownHostException(hostname)
        if (!addresses.all(allowed)) throw PrivateAddressException(hostname)
        check(hostname, addresses) { nat64.reported() }
        check(hostname, addresses) { nat64.found() }
        return addresses
    }

    private fun check(hostname: String, addresses: List<InetAddress>, source: () -> Nat64Answer) {
        val answer = try {
            source()
        } catch (e: RuntimeException) {
            throw Nat64UnknownException(hostname, "prefix source ${e.javaClass.simpleName}")
        }
        when (answer) {
            is Nat64Answer.Unknown -> throw Nat64UnknownException(hostname, answer.reason)
            is Nat64Answer.Prefixes -> for (prefix in answer.prefixes) for (a in addresses) {
                val raw = a.address
                if (prefix.contains(raw) && !allowed(InetAddress.getByAddress(prefix.embeddedIpv4(raw)))) {
                    throw PrivateAddressException(hostname)
                }
            }
        }
    }
}

/** [hostname] resolves to at least one address [AddressPolicy] refuses, or one a known NAT64 prefix embeds a refused address in; no connection was made (T9). */
class PrivateAddressException(hostname: String) : UnknownHostException(hostname)
