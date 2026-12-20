package app.keltkey.totp

import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import javax.imageio.ImageIO

/**
 * Still-picture decoding (totp-codes §6.6, spec picture-reader-second-try) of the committed pictures of emulator checks
 * 154 and 156: valid QR codes that the first try misses, each converted to luminance as `QrImageReader` converts a
 * decoded bitmap, must give their text; a code the first try reads gives its text, and a picture without one `NoQr`.
 */
class QrImageReaderTest {

    @Test
    fun decodesTheValidTotpCodeOfCheck154() {
        assertEquals(
            "otpauth://totp/G5Miss:g5-miss-0036?secret=4QPQ7O7QCMD4LUJB734QBEHLPJDT3CUQ&issuer=G5Miss",
            textOf(picture("qr-zxing-miss-154.png", "5d4d0d8756f761e86f40cd7c03e4de1b25ffbb687f5ef27bd40979cb5ac744b3")),
        )
    }

    @Test
    fun decodesTheUnusableTotpCodeOfCheck156() {
        assertEquals(
            "otpauth://totp/G5Bad:g5-b-2957a0?secret=1",
            textOf(picture("qr-zxing-miss-156.png", "7dac50cf2dc95f293d632ab6e9b4dfd5db03ccd3f4036290e0a9e9f4676dfc1c")),
        )
    }

    @Test
    fun decodesACodeTheFirstTryReads() {
        val text = "otpauth://totp/Test:alice?secret=JBSWY3DPEHPK3PXP&issuer=Test"
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 480, 480)
        val luminance = ByteArray(480 * 480) { if (matrix[it % 480, it / 480]) 0 else 0xFF.toByte() }
        val result = decodeLuminance(luminance, 480, 480)
        assertEquals(text, (result as PictureText.Text).text)
    }

    @Test
    fun aPictureWithoutAQrCodeHasNoQr() {
        assertSame(PictureText.NoQr, decodeLuminance(ByteArray(480 * 480) { 0xFF.toByte() }, 480, 480))
    }

    /** The committed picture [name] of the emulator checks, after checking its SHA-256 against [sha256]. */
    private fun picture(name: String, sha256: String): File {
        val file = File("../.github/workflows/emulator-checks/$name")
        val digest = MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
        assertEquals("SHA-256 of $name", sha256, digest)
        return file
    }

    /** The decoded text of [file], or what was decoded instead, converted pixel by pixel with [QrResults.luminance]. */
    private fun textOf(file: File): String {
        val image = ImageIO.read(file)
        val width = image.width
        val height = image.height
        val pixels = image.getRGB(0, 0, width, height, null, 0, width)
        val luminance = ByteArray(width * height) { QrResults.luminance(pixels[it]) }
        return when (val result = decodeLuminance(luminance, width, height)) {
            is PictureText.Text -> result.text
            else -> result.toString()
        }
    }
}
