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

    private val nat64 = FakeNat64()

    private fun dns(vararg answer: InetAddress) = CheckingDns(nat64, { calls++; answer.toList() })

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

    // --- the network's NAT64 prefixes (nat64-network-prefix)

    private val publicV4 = InetAddress.getByName("93.184.215.14")

    private fun ip(literal: String) = InetAddress.getByName(literal)

    @Test
    fun aKnownPrefixRefusesTheAddressThatEmbedsAPrivateIpv4AddressAtEveryLength() {
        for (viaFound in listOf(false, true)) for (row in Nat64PrefixTest.ROWS) {
            val label = "${row.length} found=$viaFound"
            val answer = prefixAnswer(row.prefix, row.length)
            nat64.reported = if (viaFound) Nat64Answer.Prefixes(emptyList()) else answer
            nat64.found = if (viaFound) answer else Nat64Answer.Prefixes(emptyList())
            try {
                dns(publicV4, ip(row.refused)).lookup("a.example.com")
                fail("$label was not refused")
            } catch (e: PrivateAddressException) {
                assertEquals(label, "a.example.com", e.message)
            }
            val v6 = ip(row.allowed)
            val result = dns(publicV4, v6).lookup("a.example.com")
            assertEquals(label, 2, result.size)
            assertSame(label, publicV4, result[0])
            assertSame(label, v6, result[1])
        }
    }

    @Test
    fun anAddressTheRuleRefusesIsRefusedWithNeitherSourceAsked() {
        assertRefused(ip("10.0.0.1"))
        assertEquals(0, nat64.reportedCalls.get())
        assertEquals(0, nat64.foundCalls.get())
    }

    @Test
    fun anAddressTheReportedPrefixRefusesIsRefusedWithoutTheLookup() {
        nat64.reported = prefixAnswer("2a02:db8:64::", 96)
        assertRefused(publicV4, ip("2a02:db8:64::a00:1"))
        assertEquals(1, nat64.reportedCalls.get())
        assertEquals(0, nat64.foundCalls.get())
    }

    @Test
    fun theLookupIsMadeOnceAfterTheReportedPrefixAllowedAndEveryNameResolutionAsksAgain() {
        val d = dns(publicV4)
        d.lookup("a.example.com")
        assertEquals(1, nat64.reportedCalls.get())
        assertEquals(1, nat64.foundCalls.get())
        d.lookup("a.example.com")
        assertEquals(2, nat64.reportedCalls.get())
        assertEquals(2, nat64.foundCalls.get())
    }

    @Test
    fun aFoundPrefixRefusesAfterTheReportedPrefixAllowed() {
        nat64.reported = prefixAnswer("2a02:db9::", 32)
        nat64.found = prefixAnswer("2a02:db8:64::", 96)
        assertRefused(ip("2a02:db8:64::a00:1"))
        assertEquals(1, nat64.foundCalls.get())
    }

    private fun assertUnknown(vararg answer: InetAddress) {
        try {
            dns(*answer).lookup("a.example.com")
            fail("no failure")
        } catch (e: Nat64UnknownException) {
            assertTrue(e.message!!, e.message!!.startsWith("a.example.com"))
        }
    }

    @Test
    fun aReportedPrefixThatCannotBeDeterminedFailsWithoutTheLookup() {
        nat64.reported = Nat64Answer.Unknown("no active network")
        assertUnknown(publicV4)
        assertEquals(0, nat64.foundCalls.get())
    }

    @Test
    fun aFoundPrefixThatCannotBeDeterminedFails() {
        nat64.found = Nat64Answer.Unknown("ipv4only.arpa rcode 3")
        assertUnknown(publicV4)
        assertEquals(1, nat64.foundCalls.get())
    }

    @Test
    fun aSourceThatThrowsFailsClosed() {
        nat64.reportedThrows = IllegalStateException("x")
        assertUnknown(publicV4)
        assertEquals(0, nat64.foundCalls.get())
        nat64.reportedThrows = null
        nat64.foundThrows = IllegalStateException("x")
        assertUnknown(publicV4)
    }

    @Test
    fun aFoundPrefixOf64ff9bSlash64RefusesTheWellKnownFormThatEmbedsZeroZeroZeroEight() {
        val wellKnown = ip("64:ff9b::808:808")
        assertEquals(1, dns(wellKnown).lookup("a.example.com").size) // the fixed form alone allows it
        nat64.found = prefixAnswer("64:ff9b::", 64)
        assertRefused(wellKnown)
    }

    @Test
    fun anAddressTheRuleRefusesStaysRefusedWithAKnownPrefix() {
        nat64.reported = prefixAnswer("fd00:64::", 96)
        assertRefused(ip("fd00:64::808:808"))
        nat64.reported = Nat64Answer.Prefixes(emptyList())
        nat64.found = prefixAnswer("fd00:64::", 96)
        assertRefused(ip("fd00:64::808:808"))
    }
}
