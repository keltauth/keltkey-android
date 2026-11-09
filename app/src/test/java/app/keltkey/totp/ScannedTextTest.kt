package app.keltkey.totp

import app.keltkey.data.TotpChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/** Classification of a scanned QR text (totp-codes §6.4). */
class ScannedTextTest {

    private val secret = "JBSWY3DPEHPK3PXP"

    @Test
    fun aTotpUriIsTotp() {
        val r = ScannedText.classify("otpauth://totp/Example:alice?secret=$secret", TotpChannel.CAMERA)
        assertTrue(r is ScannedText.Totp)
        assertEquals("alice", (r as ScannedText.Totp).source.userName)
    }

    @Test
    fun theGivenChannelReachesTheSource() {
        for (channel in listOf(TotpChannel.CAMERA, TotpChannel.GALLERY, TotpChannel.SHARED_IMAGE, TotpChannel.SHARED_LINK)) {
            val r = ScannedText.classify("otpauth://totp/Example:alice?secret=$secret", channel)
            assertEquals(channel, (r as ScannedText.Totp).source.channel)
        }
    }

    @Test
    fun anHotpUriIsHotp() {
        assertEquals(ScannedText.Hotp, ScannedText.classify("otpauth://hotp/alice?secret=$secret&counter=0", TotpChannel.CAMERA))
    }

    @Test
    fun aBrokenOtpauthUriIsInvalidTotp() {
        assertEquals(ScannedText.InvalidTotp, ScannedText.classify("otpauth://totp/alice?secret=$secret&digits=9", TotpChannel.CAMERA))
        assertEquals(ScannedText.InvalidTotp, ScannedText.classify("otpauth://totp/alice", TotpChannel.CAMERA))
    }

    @Test
    fun anExportIsMigration() {
        // One TOTP account with a 10-byte secret, name "alice".
        val account = byteArrayOf(0x0a, 10) + ByteArray(10) { 1 } + byteArrayOf(0x12, 5) + "alice".toByteArray() +
            byteArrayOf(0x30, 2)
        val payload = byteArrayOf(0x0a, account.size.toByte()) + account
        val text = "otpauth-migration://offline?data=" + Base64.getEncoder().encodeToString(payload).trimEnd('=')
        val r = ScannedText.classify(text, TotpChannel.CAMERA)
        assertTrue(r is ScannedText.Migration)
        assertEquals("alice", (r as ScannedText.Migration).part.entries.single().userName)
    }

    @Test
    fun anExportIsMigrationOnEveryChannel() {
        // import-confirmation M4: camera, pictures, shares and links all reach the same collection.
        val account = byteArrayOf(0x0a, 10) + ByteArray(10) { 1 } + byteArrayOf(0x12, 5) + "alice".toByteArray() +
            byteArrayOf(0x30, 2)
        val payload = byteArrayOf(0x0a, account.size.toByte()) + account
        val text = "otpauth-migration://offline?data=" + Base64.getEncoder().encodeToString(payload).trimEnd('=')
        for (channel in listOf(TotpChannel.CAMERA, TotpChannel.GALLERY, TotpChannel.SHARED_IMAGE, TotpChannel.SHARED_LINK)) {
            assertTrue(channel.name, ScannedText.classify(text, channel) is ScannedText.Migration)
        }
    }

    @Test
    fun aBrokenExportIsInvalidTotp() {
        assertEquals(ScannedText.InvalidTotp, ScannedText.classify("otpauth-migration://offline?data=A", TotpChannel.CAMERA))
        assertEquals(ScannedText.InvalidTotp, ScannedText.classify("otpauth-migration://offline", TotpChannel.CAMERA))
    }

    @Test
    fun schemesAreCaseInsensitive() {
        assertTrue(ScannedText.classify("OTPAUTH://TOTP/alice?secret=$secret", TotpChannel.CAMERA) is ScannedText.Totp)
        assertEquals(ScannedText.InvalidTotp, ScannedText.classify("OTPAUTH-MIGRATION://offline?data=A", TotpChannel.CAMERA))
    }

    @Test
    fun anythingElseIsNotTotp() {
        for (text in listOf("", "https://example.com", "otpauth:/totp/a", "hello", " otpauth://totp/a?secret=$secret")) {
            assertEquals(text, ScannedText.NotTotp, ScannedText.classify(text, TotpChannel.CAMERA))
        }
    }
}
