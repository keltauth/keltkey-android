package app.keltkey.net

import okhttp3.Dns
import java.net.InetAddress
import java.net.UnknownHostException

/**
 * The name lookup of every connection KeltKey makes without a proxy (favicon-display-name T9;
 * used by [HttpClients]). It resolves the host once and refuses it with [PrivateAddressException] if ANY
 * address is a refused address ([AddressPolicy], global-addresses-and-unlisted-origins M1); otherwise it returns
 * exactly the checked addresses, unchanged and in order.
 * OkHttp connects only to the returned addresses (`InetSocketAddress(address, 443)`, no second lookup), so
 * DNS rebinding cannot change the target. OkHttp skips [Dns] for IP literals, which is why
 * [app.keltkey.favicon.UrlPolicy] refuses them first. Only [lookup] is overridden, so OkHttp's default
 * [Dns.newCall] calls it synchronously. Nothing here logs.
 */
class CheckingDns(
    private val lookup: (String) -> List<InetAddress> = Dns.SYSTEM::lookup,
    private val allowed: (InetAddress) -> Boolean = AddressPolicy::allowed,
) : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val addresses = lookup.invoke(hostname)
        if (addresses.isEmpty()) throw UnknownHostException(hostname)
        if (!addresses.all(allowed)) throw PrivateAddressException(hostname)
        return addresses
    }
}

/** [hostname] resolves to at least one address [AddressPolicy] refuses; no connection was made (T9). */
class PrivateAddressException(hostname: String) : UnknownHostException(hostname)
