package net.keltsch.keltkey.totp

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** RFC 4648 Base32 decoding as the text screen and the URI parser use it (totp-codes §6.1). */
class Base32Test {

    private fun ok(text: CharSequence, start: Int = 0, end: Int = text.length): ByteArray {
        val r = Base32.decode(text, start, end)
        assertTrue("expected Ok for '$text', got $r", r is Base32Result.Ok)
        return (r as Base32Result.Ok).bytes
    }

    @Test
    fun decodesTheRfc4648Vectors() {
        assertArrayEquals(ByteArray(0), ok(""))
        assertArrayEquals("f".toByteArray(), ok("MY======"))
        assertArrayEquals("fo".toByteArray(), ok("MZXQ===="))
        assertArrayEquals("foo".toByteArray(), ok("MZXW6==="))
        assertArrayEquals("foob".toByteArray(), ok("MZXW6YQ="))
        assertArrayEquals("fooba".toByteArray(), ok("MZXW6YTB"))
        assertArrayEquals("foobar".toByteArray(), ok("MZXW6YTBOI======"))
    }

    @Test
    fun paddingIsOptional() {
        assertArrayEquals("foobar".toByteArray(), ok("MZXW6YTBOI"))
        assertArrayEquals("f".toByteArray(), ok("MY"))
    }

    @Test
    fun lowerCaseIsAccepted() {
        assertArrayEquals("foobar".toByteArray(), ok("mzxw6ytboi"))
        assertArrayEquals("foobar".toByteArray(), ok("MzXw6YtBoI"))
    }

    @Test
    fun spacesAndHyphensAreSkipped() {
        assertArrayEquals("foobar".toByteArray(), ok("MZXW 6YTB OI"))
        assertArrayEquals("foobar".toByteArray(), ok("MZXW-6YTB-OI"))
        assertArrayEquals("foobar".toByteArray(), ok(" mzxw - 6ytb oi== "))
    }

    @Test
    fun decodesOnlyTheGivenIndexRange() {
        assertArrayEquals("foobar".toByteArray(), ok("secret=MZXW6YTBOI&x=1", 7, 17))
    }

    @Test
    fun charactersOutsideTheAlphabetAreBadCharacters() {
        for (text in listOf("MZXW6YT1", "MZXW6YT0", "MZXW6YT8", "MZXW6YT!", "MZXW_6YT", "MZXW\t6YT", "MZÄW6YTB")) {
            assertEquals(text, Base32Result.BadCharacter, Base32.decode(text))
        }
    }

    @Test
    fun aCharacterAfterPaddingIsABadCharacter() {
        assertEquals(Base32Result.BadCharacter, Base32.decode("MY==MY=="))
    }

    @Test
    fun lengthsOfOneThreeOrSixModuloEightAreBadLength() {
        for (n in listOf(1, 3, 6, 9, 11, 14)) {
            assertEquals("length $n", Base32Result.BadLength, Base32.decode("A".repeat(n)))
        }
        for (n in listOf(2, 4, 5, 7, 8, 10)) {
            assertTrue("length $n", Base32.decode("A".repeat(n)) is Base32Result.Ok)
        }
    }

    @Test
    fun leftoverBitsAreDropped() {
        // "MZ" carries 10 bits: one byte 'f' (0x66) and two leftover bits.
        assertArrayEquals(byteArrayOf(0x66), ok("MZ"))
    }
}
