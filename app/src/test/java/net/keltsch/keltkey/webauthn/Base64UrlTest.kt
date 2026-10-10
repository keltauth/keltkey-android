package net.keltsch.keltkey.webauthn

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class Base64UrlTest {
    @Test
    fun encodeHasNoPadding() {
        assertEquals("AQ", Base64Url.encode(byteArrayOf(1)))
        assertEquals("AQI", Base64Url.encode(byteArrayOf(1, 2)))
        assertEquals("-_8", Base64Url.encode(byteArrayOf(0xFB.toByte(), 0xFF.toByte())))
    }

    @Test
    fun decodeAcceptsPaddedAndUnpadded() {
        assertArrayEquals(byteArrayOf(1), Base64Url.decode("AQ=="))
        assertArrayEquals(byteArrayOf(1), Base64Url.decode("AQ"))
    }

    @Test
    fun decodeRejectsStandardAlphabet() {
        assertThrows(IllegalArgumentException::class.java) { Base64Url.decode("+_8") }
        assertThrows(IllegalArgumentException::class.java) { Base64Url.decode("-/8") }
    }

    @Test
    fun canonicalisation() {
        fun canonical(s: String) = Base64Url.encode(Base64Url.decode(s))
        assertEquals("AQ", canonical("AQ=="))
        assertEquals("AQ", canonical("AQ"))
        assertEquals("AQ", canonical("AR")) // non-zero trailing bits, same byte 0x01
    }
}
