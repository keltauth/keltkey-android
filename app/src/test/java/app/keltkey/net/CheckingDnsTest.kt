package app.keltkey.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.net.InetAddress
import java.net.UnknownHostException

/** The checking name lookup of connections without a proxy (favicon-display-name T9). */
class CheckingDnsTest {

    private var calls = 0

    private fun dns(vararg answer: InetAddress) = CheckingDns({ calls++; answer.toList() })

    private fun assertRefused(vararg answer: InetAddress) {
        try {
            dns(*answer).lookup("a.example.com")
            fail("${answer.toList()} was not refused")
        } catch (e: PrivateAddressException) {
            assertEquals("a.example.com", e.message)
        }
    }

    @Test
    fun theAddressesOfTheFindingAreRefused() {
        val refused = listOf("10.0.0.1", "192.168.1.1", "127.0.0.1", "100.64.0.1", "169.254.1.1", "fd00::1", "0.0.0.0")
            .map(InetAddress::getByName) + mapped(192, 168, 1, 1)
        for (a in refused) assertRefused(a)
    }

    @Test
    fun onePrivateAddressAmongPublicOnesRefusesTheName() {
        assertRefused(InetAddress.getByName("93.184.215.14"), InetAddress.getByName("10.0.0.1"))
        assertRefused(InetAddress.getByName("2606:4700:4700::1111"), mapped(127, 0, 0, 1))
    }

    @Test
    fun publicAddressesAreReturnedUnchangedAndInOrder() {
        val v4 = InetAddress.getByName("93.184.215.14")
        val v6 = InetAddress.getByName("2606:4700:4700::1111")
        val result = dns(v4, v6).lookup("a.example.com")
        assertEquals(2, result.size)
        assertSame(v4, result[0])
        assertSame(v6, result[1])
    }

    @Test
    fun aNat64AddressOfAPrivateIpv4AddressRefusesTheName() {
        assertRefused(InetAddress.getByName("93.184.215.14"), InetAddress.getByName("64:ff9b::a00:1"))
    }

    @Test
    fun aNat64AddressOfAPublicIpv4AddressIsReturnedUnchanged() {
        val v4 = InetAddress.getByName("93.184.215.14")
        val v6 = InetAddress.getByName("64:ff9b::808:808")
        val result = dns(v4, v6).lookup("a.example.com")
        assertEquals(2, result.size)
        assertSame(v4, result[0])
        assertSame(v6, result[1])
    }

    @Test
    fun anEmptyAnswerIsAnUnknownHost() {
        try {
            dns().lookup("a.example.com")
            fail("an empty answer was accepted")
        } catch (e: UnknownHostException) {
            assertFalse(e is PrivateAddressException)
        }
    }

    @Test
    fun theNameIsLookedUpOncePerLookup() {
        val d = dns(InetAddress.getByName("93.184.215.14"))
        d.lookup("a.example.com")
        assertEquals(1, calls)
        d.lookup("a.example.com")
        assertEquals(2, calls)
        assertTrue(runCatching { dns(InetAddress.getByName("10.0.0.1")).lookup("b.example.com") }.isFailure)
        assertEquals(3, calls)
    }
}
