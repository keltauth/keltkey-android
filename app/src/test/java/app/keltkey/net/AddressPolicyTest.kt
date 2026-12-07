package app.keltkey.net

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.Inet6Address
import java.net.InetAddress

/** ::ffff:a.b.c.d kept as an Inet6Address; InetAddress.getByAddress would turn it into an Inet4Address. */
internal fun mapped(a: Int, b: Int, c: Int, d: Int): Inet6Address {
    val bytes = ByteArray(16)
    bytes[10] = 0xff.toByte()
    bytes[11] = 0xff.toByte()
    listOf(a, b, c, d).forEachIndexed { i, v -> bytes[12 + i] = v.toByte() }
    return Inet6Address.getByAddress(null, bytes, -1)
}

/** The address rules of every favicon and `image` hop (favicon-display-name D11, T9). */
class AddressPolicyTest {

    private fun allowed(literal: String) = AddressPolicy.allowed(InetAddress.getByName(literal))

    @Test
    fun theAddressesOfTheFindingAreRefused() {
        for (a in listOf("10.0.0.1", "192.168.1.1", "127.0.0.1", "100.64.0.1", "169.254.1.1", "fd00::1", "::ffff:192.168.1.1")) {
            assertFalse(a, allowed(a))
        }
        assertFalse(AddressPolicy.allowed(mapped(192, 168, 1, 1)))
    }

    @Test
    fun theRestOfTheListAndItsBoundariesAreRefused() {
        val refused = listOf(
            "0.0.0.0", "0.1.2.3", "172.16.0.1", "172.31.255.255", "100.127.255.255", "224.0.0.1",
            "239.255.255.250", "255.255.255.255", "::", "::1", "fe80::1", "fec0::1", "fc00::1", "ff02::1",
            "::10.0.0.1", "::ffff:127.0.0.1",
        )
        for (a in refused) assertFalse(a, allowed(a))
        assertFalse(AddressPolicy.allowed(mapped(127, 0, 0, 1)))
        assertFalse(AddressPolicy.allowed(mapped(100, 64, 0, 1)))
    }

    @Test
    fun publicAddressesAreAllowed() {
        val public = listOf(
            "93.184.215.14", "1.1.1.1", "172.32.0.1", "100.63.255.255", "100.128.0.0", "11.0.0.1", "192.169.0.1",
            "2606:4700:4700::1111", "::ffff:8.8.8.8",
        )
        for (a in public) assertTrue(a, allowed(a))
        assertTrue(AddressPolicy.allowed(mapped(8, 8, 8, 8)))
    }

    private fun assertRefused(vararg addresses: String) {
        for (a in addresses) assertFalse("$a should be refused", allowed(a))
    }

    private fun assertAllowed(vararg addresses: String) {
        for (a in addresses) assertTrue("$a should be allowed", allowed(a))
    }

    // global-addresses-and-unlisted-origins M1, T1, T2: the blocks of the registries as of 2025-10-09.

    @Test
    fun theFirstAndLastAddressOfEveryRefusedIpv4BlockAreRefused() {
        assertRefused(
            "0.0.0.0", "0.255.255.255",
            "10.0.0.0", "10.255.255.255",
            "100.64.0.0", "100.127.255.255",
            "127.0.0.0", "127.255.255.255",
            "169.254.0.0", "169.254.255.255",
            "172.16.0.0", "172.31.255.255",
            "192.0.0.0", "192.0.0.255",
            "192.0.2.0", "192.0.2.255",
            "192.88.99.2",
            "192.168.0.0", "192.168.255.255",
            "198.18.0.0", "198.19.255.255",
            "198.51.100.0", "198.51.100.255",
            "203.0.113.0", "203.0.113.255",
            "224.0.0.0", "239.255.255.255",
            "240.0.0.0", "255.255.255.255",
        )
        assertRefused("198.18.0.1", "240.0.0.1", "192.0.0.8", "192.0.0.11", "192.0.0.170", "192.0.0.171")
    }

    @Test
    fun theNeighboursOfTheNewIpv4BlocksAreAllowed() {
        assertAllowed(
            "191.255.255.255", "192.0.1.0", "192.0.1.255", "192.0.3.0", "192.88.99.1", "192.88.99.3",
            "198.17.255.255", "198.20.0.0", "198.51.99.255", "198.51.101.0", "203.0.112.255", "203.0.114.0",
        )
    }

    @Test
    fun theGloballyReachableIpv4ExceptionsAreAllowed() {
        assertAllowed("192.0.0.9", "192.0.0.10", "192.31.196.1", "192.52.193.1", "192.175.48.1")
    }

    @Test
    fun theFirstAndLastAddressOfEveryRefusedIpv6BlockAreRefused() {
        assertRefused(
            "64:ff9b:1::", "64:ff9b:1:ffff:ffff:ffff:ffff:ffff",
            "100::", "100::ffff:ffff:ffff:ffff",
            "100:0:0:1::", "100:0:0:1:ffff:ffff:ffff:ffff",
            "2001:2::", "2001:2:0:ffff:ffff:ffff:ffff:ffff",
            "2001:db8::", "2001:db8:ffff:ffff:ffff:ffff:ffff:ffff",
            "3fff::", "3fff:fff:ffff:ffff:ffff:ffff:ffff:ffff",
            "5f00::", "5f00:ffff:ffff:ffff:ffff:ffff:ffff:ffff",
            "fc00::", "fdff:ffff:ffff:ffff:ffff:ffff:ffff:ffff",
            "fe80::", "febf:ffff:ffff:ffff:ffff:ffff:ffff:ffff",
            "fec0::", "feff:ffff:ffff:ffff:ffff:ffff:ffff:ffff",
            "ff00::", "ffff:ffff:ffff:ffff:ffff:ffff:ffff:ffff",
        )
        // 2001::/23 outside Teredo and the exceptions; 2001:10::/28 (deprecated ORCHID) is inside it.
        assertRefused("2001:1::", "2001:1::4", "2001:1:ffff:ffff:ffff:ffff:ffff:ffff", "2001:10::1", "2001:1ff:ffff:ffff:ffff:ffff:ffff:ffff")
        assertRefused("2001:4::", "2001:4:113::1", "2001:40::")
    }

    @Test
    fun theNeighboursOfTheNewIpv6BlocksAreAllowed() {
        assertAllowed(
            "64:ff9b:0:ffff:ffff:ffff:ffff:ffff", "64:ff9b:2::",
            "ff:ffff:ffff:ffff:ffff:ffff:ffff:ffff", "100:0:0:2::",
            "2000:ffff:ffff:ffff:ffff:ffff:ffff:ffff", "2001:200::",
            "2001:db7:ffff:ffff:ffff:ffff:ffff:ffff", "2001:db9::",
            "3ffe:ffff:ffff:ffff:ffff:ffff:ffff:ffff", "3fff:1000::",
            "5eff:ffff:ffff:ffff:ffff:ffff:ffff:ffff", "5f01::",
        )
    }

    @Test
    fun theGloballyReachableIpv6ExceptionsAreAllowed() {
        assertAllowed(
            "2001:1::1", "2001:1::2", "2001:1::3", "2001:3::1", "2001:3:ffff:ffff:ffff:ffff:ffff:ffff",
            "2001:4:112::1", "2001:20::1", "2001:2f:ffff:ffff:ffff:ffff:ffff:ffff", "2001:30::1",
            "2001:3f:ffff:ffff:ffff:ffff:ffff:ffff", "2620:4f:8000::1",
        )
    }

    // M2, T3: embedded forms are decided by their IPv4 address.

    @Test
    fun aNat64WellKnownPrefixAddressIsDecidedByItsIpv4Address() {
        assertRefused("64:ff9b::a00:1", "64:ff9b::c0a8:101", "64:ff9b::c612:1", "64:ff9b::f000:1", "64:ff9b::")
        assertAllowed("64:ff9b::808:808", "64:ff9b:0:0:1::a00:1")
    }

    @Test
    fun anIpv4MappedAddressIsDecidedByItsIpv4Address() {
        assertFalse(AddressPolicy.allowed(mapped(198, 18, 0, 1)))
        assertFalse(AddressPolicy.allowed(mapped(192, 0, 2, 1)))
        assertTrue(AddressPolicy.allowed(mapped(8, 8, 8, 8)))
        assertTrue(AddressPolicy.allowed(mapped(192, 0, 0, 9)))
    }

    @Test
    fun anIpv4CompatibleAddressIsDecidedByItsIpv4Address() {
        assertRefused("::c612:1", "::", "::1")
        assertAllowed("::808:808")
    }

    @Test
    fun a6to4AddressIsDecidedByItsIpv4Address() {
        assertRefused("2002:a00:1::1", "2002:c0a8:101::1", "2002:f000:1::1")
        assertAllowed("2002:808:808::1")
    }

    // M3: the NAT64 local-use prefix as a whole.

    @Test
    fun theWholeNat64LocalUsePrefixIsRefused() {
        assertRefused("64:ff9b:1::", "64:ff9b:1::808:808", "64:ff9b:1:808:8:800::", "64:ff9b:1:ffff:ffff:ffff:ffff:ffff")
    }

    // M4: Teredo, server as is, client inverted.

    @Test
    fun aTeredoAddressIsDecidedByItsServerAndClientAddresses() {
        assertAllowed("2001:0:808:808::f7f7:fbfb", "2001:0:808:808:8000:ffff:f7f7:fbfb", "2001:0:808:808::3fed:fffe")
        assertRefused("2001:0:808:808::f5ff:fffe", "2001:0:a00:1::f7f7:fbfb", "2001:0:808:808::39ed:fffe")
    }
}
