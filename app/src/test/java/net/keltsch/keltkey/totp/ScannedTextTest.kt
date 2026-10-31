package net.keltsch.keltkey.totp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/** Classification of a scanned QR text (totp-codes §6.4). */
class ScannedTextTest {

    private val secret = "JBSWY3DPEHPK3PXP"

    @Test
    fun aTotpUriIsTotp() {
        val r = ScannedText.classify("otpauth://totp/Example:alice?secret=$secret")
        assertTrue(r is ScannedText.Totp)
        assertEquals("alice", (r as ScannedText.Totp).source.userName)
    }

    @Test
    fun anHotpUriIsHotp() {
        assertEquals(ScannedText.Hotp, ScannedText.classify("otpauth://hotp/alice?secret=$secret&counter=0"))
    }

    @Test
    fun aBrokenOtpauthUriIsInvalidTotp() {
        assertEquals(ScannedText.InvalidTotp, ScannedText.classify("otpauth://totp/alice?secret=$secret&digits=7"))
        assertEquals(ScannedText.InvalidTotp, ScannedText.classify("otpauth://totp/alice"))
    }

    @Test
    fun anExportIsMigration() {
        // One TOTP account with a 10-byte secret, name "alice".
        val account = byteArrayOf(0x0a, 10) + ByteArray(10) { 1 } + byteArrayOf(0x12, 5) + "alice".toByteArray() +
            byteArrayOf(0x30, 2)
        val payload = byteArrayOf(0x0a, account.size.toByte()) + account
        val text = "otpauth-migration://offline?data=" + Base64.getEncoder().encodeToString(payload).trimEnd('=')
        val r = ScannedText.classify(text)
        assertTrue(r is ScannedText.Migration)
        assertEquals("alice", (r as ScannedText.Migration).part.entries.single().userName)
    }

    @Test
    fun aBrokenExportIsInvalidTotp() {
        assertEquals(ScannedText.InvalidTotp, ScannedText.classify("otpauth-migration://offline?data=A"))
        assertEquals(ScannedText.InvalidTotp, ScannedText.classify("otpauth-migration://offline"))
    }

    @Test
    fun schemesAreCaseInsensitive() {
        assertTrue(ScannedText.classify("OTPAUTH://TOTP/alice?secret=$secret") is ScannedText.Totp)
        assertEquals(ScannedText.InvalidTotp, ScannedText.classify("OTPAUTH-MIGRATION://offline?data=A"))
    }

    @Test
    fun anythingElseIsNotTotp() {
        for (text in listOf("", "https://example.com", "otpauth:/totp/a", "hello", " otpauth://totp/a?secret=$secret")) {
            assertEquals(text, ScannedText.NotTotp, ScannedText.classify(text))
        }
    }
}
