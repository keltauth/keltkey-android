package app.keltkey.favicon

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.Inet6Address
import java.net.InetAddress

/** The address rules of every favicon and `image` hop (favicon-display-name D11, T9). */
class AddressPolicyTest {

    private fun allowed(literal: String) = AddressPolicy.allowed(InetAddress.getByName(literal))

    /** ::ffff:a.b.c.d kept as an Inet6Address; InetAddress.getByAddress would turn it into an Inet4Address. */
    private fun mapped(a: Int, b: Int, c: Int, d: Int): Inet6Address {
        val bytes = ByteArray(16)
        bytes[10] = 0xff.toByte()
        bytes[11] = 0xff.toByte()
        listOf(a, b, c, d).forEachIndexed { i, v -> bytes[12 + i] = v.toByte() }
        return Inet6Address.getByAddress(null, bytes, -1)
    }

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
}
