package app.keltkey.net

import java.net.InetAddress

/**
 * The address rules for every favicon, `image` and `assetlinks.json` connection made without a proxy
 * (favicon-display-name D11, T9, FIND-01; applied by [CheckingDns]): a host name is refused if ANY address
 * it resolves to fails [allowed]. This closes T9's stated limit, DNS names that
 * resolve to private addresses. Works on the raw bytes, because InetAddress's isSiteLocalAddress and
 * similar methods miss CGNAT, fc00::/7 and the IPv4-mapped forms.
 */
internal object AddressPolicy {

    /**
     * False for loopback, unspecified, link-local, private (RFC 1918, site-local fec0::/10, unique-local
     * fc00::/7), CGNAT (100.64.0.0/10), multicast and broadcast addresses, 0.0.0.0/8, and the
     * IPv4-mapped (::ffff:a.b.c.d) or IPv4-compatible (::a.b.c.d) form of a refused IPv4 address.
     */
    fun allowed(address: InetAddress): Boolean {
        val b = address.address.map { it.toInt() and 0xff }
        return when (b.size) {
            4 -> ipv4Allowed(b[0], b[1], b[2], b[3])
            16 -> ipv6Allowed(b)
            else -> false
        }
    }

    private fun ipv4Allowed(b0: Int, b1: Int, b2: Int, b3: Int): Boolean = when {
        b0 == 0 -> false // 0.0.0.0/8, including the unspecified address
        b0 == 10 -> false // 10/8
        b0 == 100 && b1 in 64..127 -> false // 100.64/10, CGNAT
        b0 == 127 -> false // 127/8, loopback
        b0 == 169 && b1 == 254 -> false // 169.254/16, link-local
        b0 == 172 && b1 in 16..31 -> false // 172.16/12
        b0 == 192 && b1 == 168 -> false // 192.168/16
        b0 in 224..239 -> false // 224/4, multicast
        b0 == 255 && b1 == 255 && b2 == 255 && b3 == 255 -> false // broadcast
        else -> true
    }

    private fun ipv6Allowed(b: List<Int>): Boolean {
        val firstTenZero = (0 until 10).all { b[it] == 0 }
        if (firstTenZero && b[10] == 0xff && b[11] == 0xff) return ipv4Allowed(b[12], b[13], b[14], b[15]) // mapped
        // Compatible; :: and ::1 embed 0.0.0.0 and 0.0.0.1, which 0.0.0.0/8 refuses.
        if (firstTenZero && b[10] == 0 && b[11] == 0) return ipv4Allowed(b[12], b[13], b[14], b[15])
        return when {
            b[0] == 0xfe && b[1] and 0xc0 == 0x80 -> false // fe80::/10, link-local
            b[0] == 0xfe && b[1] and 0xc0 == 0xc0 -> false // fec0::/10, site-local
            b[0] and 0xfe == 0xfc -> false // fc00::/7, unique-local
            b[0] == 0xff -> false // ff00::/8, multicast
            else -> true
        }
    }
}
