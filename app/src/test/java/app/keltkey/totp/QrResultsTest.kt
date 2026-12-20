package app.keltkey.totp

import com.google.zxing.BarcodeFormat
import com.google.zxing.Result
import com.google.zxing.ResultMetadataType
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The shared handling of a ZXing decode: the luminance of a pixel and the zeroed result (totp-codes §6.6, T22, T30). */
class QrResultsTest {

    @Test
    fun blackHasLuminanceZero() {
        assertEquals(0.toByte(), QrResults.luminance(0xFF000000.toInt()))
    }

    @Test
    fun whiteHasLuminance255() {
        assertEquals(255.toByte(), QrResults.luminance(0xFFFFFFFF.toInt()))
    }

    @Test
    fun transparentPixelsReadAsWhite() {
        assertEquals(255.toByte(), QrResults.luminance(0x00000000))
        assertEquals(255.toByte(), QrResults.luminance(0x00FFFFFF))
    }

    @Test
    fun halfTransparentBlackIsMidGrey() {
        assertEquals(127.toByte(), QrResults.luminance(0x80000000.toInt()))
    }

    @Test
    fun pureRedCountsOnce() {
        assertEquals((255 / 4).toByte(), QrResults.luminance(0xFFFF0000.toInt()))
    }

    @Test
    fun pureGreenCountsTwice() {
        assertEquals((2 * 255 / 4).toByte(), QrResults.luminance(0xFF00FF00.toInt()))
    }

    @Test
    fun pureBlueCountsOnce() {
        assertEquals((255 / 4).toByte(), QrResults.luminance(0xFF0000FF.toInt()))
    }

    @Test
    fun takeTextReturnsTheText() {
        val result = Result("otpauth://totp/x?secret=AAAA", byteArrayOf(1, 2), null, BarcodeFormat.QR_CODE)
        assertEquals("otpauth://totp/x?secret=AAAA", QrResults.takeText(result))
    }

    @Test
    fun takeTextZeroesTheRawBytes() {
        val raw = byteArrayOf(1, 2, 3, 4)
        val result = Result("text", raw, null, BarcodeFormat.QR_CODE)
        QrResults.takeText(result)
        assertArrayEquals(ByteArray(4), raw)
    }

    @Test
    fun takeTextZeroesEveryByteSegment() {
        val first = byteArrayOf(5, 6, 7)
        val second = byteArrayOf(8, 9)
        val result = Result("text", null, null, BarcodeFormat.QR_CODE)
        result.putMetadata(ResultMetadataType.BYTE_SEGMENTS, listOf(first, second))
        QrResults.takeText(result)
        assertArrayEquals(ByteArray(3), first)
        assertArrayEquals(ByteArray(2), second)
    }

    @Test
    fun takeFirstTextReturnsTheFirstTextAndZeroesEveryResult() {
        val firstRaw = byteArrayOf(1, 2, 3)
        val secondRaw = byteArrayOf(4, 5)
        val firstSegment = byteArrayOf(6, 7)
        val secondSegment = byteArrayOf(8, 9, 10)
        val first = Result("first", firstRaw, null, BarcodeFormat.QR_CODE)
        first.putMetadata(ResultMetadataType.BYTE_SEGMENTS, listOf(firstSegment))
        val second = Result("second", secondRaw, null, BarcodeFormat.QR_CODE)
        second.putMetadata(ResultMetadataType.BYTE_SEGMENTS, listOf(secondSegment))
        assertEquals("first", QrResults.takeFirstText(arrayOf(first, second)))
        assertArrayEquals(ByteArray(3), firstRaw)
        assertArrayEquals(ByteArray(2), secondRaw)
        assertArrayEquals(ByteArray(2), firstSegment)
        assertArrayEquals(ByteArray(3), secondSegment)
    }

    @Test
    fun takeFirstTextOfNoResultsIsNull() {
        assertNull(QrResults.takeFirstText(emptyArray()))
    }
}
