package app.keltkey.net

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.net.InetAddress

/** The RFC 6052 positions and containment of [Nat64Prefix] (nat64-network-prefix M1, M6, T1). */
class Nat64PrefixTest {

    /** The test prefix, the address embedding `10.0.0.1` and the address embedding `8.8.8.8` of each RFC 6052 length. */
    internal class Row(val prefix: String, val length: Int, val refused: String, val allowed: String)

    internal companion object {
        val ROWS = listOf(
            Row("2a02:db8::", 32, "2a02:db8:a00:1::", "2a02:db8:808:808::"),
            Row("2a02:db8:100::", 40, "2a02:db8:10a:0:1::", "2a02:db8:108:808:8::"),
            Row("2a02:db8:48::", 48, "2a02:db8:48:a00:0:100::", "2a02:db8:48:808:8:800::"),
            Row("2a02:db8:56:5600::", 56, "2a02:db8:56:560a:0:1::", "2a02:db8:56:5608:8:808::"),
            Row("2a02:db8:64:64::", 64, "2a02:db8:64:64:a:0:100:0", "2a02:db8:64:64:8:808:800:0"),
            Row("2a02:db8:64::", 96, "2a02:db8:64::a00:1", "2a02:db8:64::808:808"),
        )

        fun bytes(literal: String): ByteArray = InetAddress.getByName(literal).address

        fun prefix(row: Row): Nat64Prefix = Nat64Prefix.of(bytes(row.prefix), row.length)!!
    }

    private fun toBytes(n: BigInteger): ByteArray {
        val raw = n.toByteArray()
        return ByteArray(16) { i -> raw.getOrElse(raw.size - 16 + i) { 0 } }
    }

    private fun plus(address: ByteArray, delta: Long): ByteArray = toBytes(BigInteger(1, address).add(BigInteger.valueOf(delta)))

    @Test
    fun everyRfc6052LengthIsAccepted() {
        for (row in ROWS) assertNotNull(row.length.toString(), Nat64Prefix.of(bytes(row.prefix), row.length))
        assertEquals(ROWS.map { it.length }, Nat64Prefix.LENGTHS)
    }

    @Test
    fun otherLengthsAndA4ByteAddressAreRejected() {
        for (length in listOf(0, 31, 33, 72, 128)) assertNull("$length", Nat64Prefix.of(bytes("2a02:db8::"), length))
        assertNull(Nat64Prefix.of(byteArrayOf(10, 0, 0, 1), 96))
    }

    @Test
    fun theBitsBeyondTheLengthAreCleared() {
        assertEquals(Nat64Prefix.of(bytes("2a02:db8:64::"), 96), Nat64Prefix.of(bytes("2a02:db8:64::ffff"), 96))
        assertEquals(Nat64Prefix.of(bytes("2a02:db8:64::"), 96).hashCode(), Nat64Prefix.of(bytes("2a02:db8:64::ffff"), 96).hashCode())
        assertFalse(Nat64Prefix.of(bytes("2a02:db8:64::"), 96) == Nat64Prefix.of(bytes("2a02:db8:64::"), 64))
    }

    @Test
    fun changingTheInputAfterOfChangesNothing() {
        val input = bytes("2a02:db8:64::")
        val prefix = Nat64Prefix.of(input, 96)!!
        input[0] = 0
        assertTrue(prefix.contains(bytes("2a02:db8:64::1")))
    }

    @Test
    fun containmentHoldsAtTheEdgesOfEachPrefixAndNotJustOutside() {
        for (row in ROWS) {
            val prefix = prefix(row)
            val first = bytes(row.prefix)
            val mask = BigInteger.ONE.shiftLeft(128 - row.length).subtract(BigInteger.ONE)
            val lastAddress = toBytes(BigInteger(1, first).or(mask))
            assertTrue("${row.length} first", prefix.contains(first))
            assertTrue("${row.length} last", prefix.contains(lastAddress))
            assertFalse("${row.length} below", prefix.contains(plus(first, -1)))
            assertFalse("${row.length} above", prefix.contains(plus(lastAddress, 1)))
        }
    }

    @Test
    fun aNon16ByteAddressIsNotContained() {
        assertFalse(prefix(ROWS.last()).contains(byteArrayOf(10, 0, 0, 1)))
    }

    @Test
    fun theEmbeddedIpv4AddressIsReadAtTheRfc6052Position() {
        for (row in ROWS) {
            val prefix = prefix(row)
            assertArrayEquals("${row.length} refused", byteArrayOf(10, 0, 0, 1), prefix.embeddedIpv4(bytes(row.refused)))
            assertArrayEquals("${row.length} allowed", byteArrayOf(8, 8, 8, 8), prefix.embeddedIpv4(bytes(row.allowed)))
            assertTrue(prefix.contains(bytes(row.refused)))
            assertTrue(prefix.contains(bytes(row.allowed)))
        }
    }

    @Test
    fun theReservedBitsAreIgnored() {
        val p48 = Nat64Prefix.of(bytes("2a02:db8:48::"), 48)!!
        assertArrayEquals(byteArrayOf(10, 0, 0, 1), p48.embeddedIpv4(bytes("2a02:db8:48:a00:ff00:100::")))
        val p32 = Nat64Prefix.of(bytes("2a02:db8::"), 32)!!
        assertArrayEquals(byteArrayOf(10, 0, 0, 1), p32.embeddedIpv4(bytes("2a02:db8:a00:1::1")))
    }
}
