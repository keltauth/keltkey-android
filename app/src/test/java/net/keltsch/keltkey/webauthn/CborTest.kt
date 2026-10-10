package net.keltsch.keltkey.webauthn

import net.keltsch.keltkey.webauthn.CborValue.ByteString
import net.keltsch.keltkey.webauthn.CborValue.CborArray
import net.keltsch.keltkey.webauthn.CborValue.CborMap
import net.keltsch.keltkey.webauthn.CborValue.TextString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** RFC 8949 Appendix A vectors plus canonical map ordering. */
class CborTest {
    private fun enc(v: CborValue) = Cbor.encode(v).hex()
    private fun int(v: Long) = enc(CborValue.int(v))

    @Test
    fun unsignedIntegers() {
        assertEquals("00", int(0))
        assertEquals("17", int(23))
        assertEquals("1818", int(24))
        assertEquals("1864", int(100))
        assertEquals("1903e8", int(1000))
        assertEquals("1a000f4240", int(1_000_000))
        assertEquals("1b0000000100000000", int(1L shl 32))
    }

    @Test
    fun negativeIntegers() {
        assertEquals("20", int(-1))
        assertEquals("26", int(-7))
        assertEquals("37", int(-24))
        assertEquals("3818", int(-25))
        assertEquals("3863", int(-100))
        assertEquals("3903e7", int(-1000))
    }

    @Test
    fun byteStrings() {
        assertEquals("40", enc(ByteString(ByteArray(0))))
        assertEquals("4401020304", enc(ByteString(hex("01020304"))))
        assertEquals("5818", enc(ByteString(ByteArray(24))).substring(0, 4))
        assertEquals("590100", enc(ByteString(ByteArray(256))).substring(0, 6))
    }

    @Test
    fun textStrings() {
        assertEquals("60", enc(TextString("")))
        assertEquals("6161", enc(TextString("a")))
        assertEquals("6449455446", enc(TextString("IETF")))
        assertEquals("62c3bc", enc(TextString("\u00fc")))
    }

    @Test
    fun arrays() {
        assertEquals("80", enc(CborArray(emptyList())))
        assertEquals("83010203", enc(CborArray(listOf(1L, 2L, 3L).map { CborValue.int(it) })))
    }

    @Test
    fun mapIntKeysAreSortedCanonically() {
        val m = CborMap(listOf(-3L, -2L, -1L, 3L, 1L).map { CborValue.int(it) to CborValue.int(0) })
        // keys 1, 3, -1, -2, -3 → 01 03 20 21 22
        assertEquals("a5" + "0100" + "0300" + "2000" + "2100" + "2200", enc(m))
    }

    @Test
    fun mapTextKeysAreSortedCanonically() {
        val m = CborMap(listOf("authData", "fmt", "attStmt").map { TextString(it) to CborValue.int(0) })
        val expected = "a3" +
            enc(TextString("fmt")) + "00" +
            enc(TextString("attStmt")) + "00" +
            enc(TextString("authData")) + "00"
        assertEquals(expected, enc(m))
    }

    @Test
    fun duplicateKeyThrows() {
        val m = CborMap(listOf(CborValue.int(1) to CborValue.int(1), CborValue.int(1) to CborValue.int(2)))
        assertThrows(IllegalArgumentException::class.java) { Cbor.encode(m) }
    }
}
