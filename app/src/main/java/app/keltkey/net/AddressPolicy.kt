package app.keltkey.net

import java.net.InetAddress

/**
 * The address rule for every favicon, `image` and `assetlinks.json` connection made without a proxy
 * (favicon-display-name D11, T9; applied by [CheckingDns]): a host name is refused if ANY address
 * it resolves to fails [allowed]. Works on the raw bytes, because InetAddress's isSiteLocalAddress and
 * similar methods miss most of the blocks below.
 *
 * Source (global-addresses-and-unlisted-origins M1, T4): the IANA IPv4 Special-Purpose Address Registry and the
 * IANA IPv6 Special-Purpose Address Registry, both as last updated on 2025-10-09. Nothing reads them at build or
 * run time; the blocks are the constants below. The most specific registry entry decides (T1): an address is refused
 * when it is in a block of [REFUSED_V4] or [REFUSED_V6] (entries with *Globally Reachable* = False) and in no block
 * of [GLOBAL_V4] or [GLOBAL_V6] (the globally reachable entries nested in them). Kept beyond the registries (T2):
 * multicast `224.0.0.0/4` and `ff00::/8`, site-local `fec0::/10`, and the IPv4-compatible form.
 *
 * IPv6 forms that embed an IPv4 address at a fixed position are decided by that address (M2, M4, T3), before the
 * IPv6 blocks: IPv4-mapped `::ffff:a.b.c.d`, IPv4-compatible `::a.b.c.d` (so `::` and `::1` are refused as
 * `0.0.0.0` and `0.0.0.1`), NAT64 `64:ff9b::/96`, 6to4 `2002::/16` (IPv4 at bytes 2–5), and Teredo `2001::/32`
 * (server at bytes 4–7 as is, client at bytes 12–15 with every bit inverted; refused when either is refused).
 * The NAT64 local-use prefix `64:ff9b:1::/48` is refused as a whole (M3): an operator may use the /48 or any
 * longer prefix inside it, and the IPv4 address sits at different bytes for each length, so it cannot be read
 * from the address alone. The network's own NAT64 prefixes are applied by [CheckingDns] (nat64-network-prefix M1).
 */
internal object AddressPolicy {

    /** False for every refused address of the rule above, and for any address that is not 4 or 16 bytes. Total, no I/O. */
    fun allowed(address: InetAddress): Boolean {
        val b = address.address
        return when (b.size) {
            4 -> ipv4Allowed(b)
            16 -> ipv6Allowed(b)
            else -> false
        }
    }

    private fun ipv4Allowed(b: ByteArray): Boolean =
        REFUSED_V4.none { it.contains(b) } || GLOBAL_V4.any { it.contains(b) }

    private fun ipv6Allowed(b: ByteArray): Boolean {
        val embedded = embeddedIpv4(b)
        if (embedded != null) return embedded.all(::ipv4Allowed)
        return REFUSED_V6.none { it.contains(b) } || GLOBAL_V6.any { it.contains(b) }
    }

    /** The IPv4 addresses an embedded form carries, in the order of the forms above; null for no such form. */
    private fun embeddedIpv4(b: ByteArray): List<ByteArray>? {
        fun u(i: Int) = b[i].toInt() and 0xff
        fun zero(from: Int, to: Int) = (from..to).all { b[it].toInt() == 0 }
        return when {
            zero(0, 9) && u(10) == 0xff && u(11) == 0xff -> listOf(b.copyOfRange(12, 16)) // mapped
            zero(0, 11) -> listOf(b.copyOfRange(12, 16)) // compatible
            u(0) == 0x00 && u(1) == 0x64 && u(2) == 0xff && u(3) == 0x9b && zero(4, 11) ->
                listOf(b.copyOfRange(12, 16)) // NAT64 64:ff9b::/96
            u(0) == 0x20 && u(1) == 0x02 -> listOf(b.copyOfRange(2, 6)) // 6to4
            u(0) == 0x20 && u(1) == 0x01 && u(2) == 0 && u(3) == 0 -> listOf( // Teredo
                b.copyOfRange(4, 8),
                ByteArray(4) { (b[12 + it].toInt() xor 0xff).toByte() },
            )
            else -> null
        }
    }

    /** A prefix of [prefix]'s first [bits] bits. */
    private class Block(private val prefix: ByteArray, private val bits: Int) {
        fun contains(address: ByteArray): Boolean {
            if (address.size != prefix.size) return false
            val full = bits / 8
            for (i in 0 until full) if (address[i] != prefix[i]) return false
            val rest = bits % 8
            if (rest == 0) return true
            val mask = (0xff shl (8 - rest)) and 0xff
            return (address[full].toInt() and mask) == (prefix[full].toInt() and mask)
        }
    }

    private fun v4(a: Int, b: Int, c: Int, d: Int, bits: Int) =
        Block(byteArrayOf(a.toByte(), b.toByte(), c.toByte(), d.toByte()), bits)

    /** [hextets] are the leading hextets; the rest are zero. */
    private fun v6(vararg hextets: Int, bits: Int): Block {
        val bytes = ByteArray(16)
        hextets.forEachIndexed { i, h ->
            bytes[2 * i] = (h shr 8).toByte()
            bytes[2 * i + 1] = h.toByte()
        }
        return Block(bytes, bits)
    }

    private val REFUSED_V4 = listOf(
        v4(0, 0, 0, 0, 8), // "This network"
        v4(10, 0, 0, 0, 8), // Private-Use
        v4(100, 64, 0, 0, 10), // Shared Address Space (CGNAT)
        v4(127, 0, 0, 0, 8), // Loopback
        v4(169, 254, 0, 0, 16), // Link Local
        v4(172, 16, 0, 0, 12), // Private-Use
        v4(192, 0, 0, 0, 24), // IETF Protocol Assignments
        v4(192, 0, 2, 0, 24), // Documentation (TEST-NET-1)
        v4(192, 88, 99, 2, 32), // 6a44-relay anycast
        v4(192, 168, 0, 0, 16), // Private-Use
        v4(198, 18, 0, 0, 15), // Benchmarking
        v4(198, 51, 100, 0, 24), // Documentation (TEST-NET-2)
        v4(203, 0, 113, 0, 24), // Documentation (TEST-NET-3)
        v4(224, 0, 0, 0, 4), // multicast (kept, T2)
        v4(240, 0, 0, 0, 4), // Reserved, including the limited broadcast
    )

    private val GLOBAL_V4 = listOf(
        v4(192, 0, 0, 9, 32), // Port Control Protocol Anycast
        v4(192, 0, 0, 10, 32), // Traversal Using Relays around NAT Anycast
    )

    private val REFUSED_V6 = listOf(
        v6(0x64, 0xff9b, 0x1, bits = 48), // IPv4-IPv6 Translat. (local use), as a whole (M3)
        v6(0x100, bits = 64), // Discard-Only Address Block
        v6(0x100, 0, 0, 0x1, bits = 64), // Dummy IPv6 Prefix
        v6(0x2001, bits = 23), // IETF Protocol Assignments
        v6(0x2001, 0x2, bits = 48), // Benchmarking
        v6(0x2001, 0xdb8, bits = 32), // Documentation
        v6(0x3fff, bits = 20), // Documentation
        v6(0x5f00, bits = 16), // Segment Routing (SRv6) SIDs
        v6(0xfc00, bits = 7), // Unique-Local
        v6(0xfe80, bits = 10), // Link-Local Unicast
        v6(0xfec0, bits = 10), // site-local (kept, T2)
        v6(0xff00, bits = 8), // multicast (kept, T2)
    )

    private val GLOBAL_V6 = listOf(
        v6(0x2001, 0x1, 0, 0, 0, 0, 0, 0x1, bits = 128), // PCP Anycast
        v6(0x2001, 0x1, 0, 0, 0, 0, 0, 0x2, bits = 128), // TURN Anycast
        v6(0x2001, 0x1, 0, 0, 0, 0, 0, 0x3, bits = 128), // DNS-SD Service Registration Protocol Anycast
        v6(0x2001, 0x3, bits = 32), // AMT
        v6(0x2001, 0x4, 0x112, bits = 48), // AS112-v6
        v6(0x2001, 0x20, bits = 28), // ORCHIDv2
        v6(0x2001, 0x30, bits = 28), // Drone Remote ID Protocol Entity Tags
    )
}
