package app.keltkey.totp

import app.keltkey.data.TotpChannel
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Every row of the `otpauth://` table (totp-codes §6.2). */
class OtpAuthUriTest {

    private val secret = "JBSWY3DPEHPK3PXP" // "Hello!" 0xDE 0xAD 0xBE 0xEF
    private val secretBytes = byteArrayOf(0x48, 0x65, 0x6c, 0x6c, 0x6f, 0x21, 0xde.toByte(), 0xad.toByte(), 0xbe.toByte(), 0xef.toByte())

    private fun totp(uri: String): TotpSource {
        val r = OtpAuthUri.parse(uri, TotpChannel.CAMERA)
        if (r !is ParsedUri.Totp) fail("expected Totp for $uri, got $r")
        return (r as ParsedUri.Totp).source
    }

    private fun assertInvalid(uri: String) {
        val r = OtpAuthUri.parse(uri, TotpChannel.CAMERA)
        assertTrue("expected Invalid for $uri, got $r", r is ParsedUri.Invalid)
    }

    @Test
    fun parsesAFullUri() {
        val s = totp("otpauth://totp/Example:alice@google.com?secret=$secret&issuer=Example&algorithm=SHA256&digits=8&period=60")
        assertArrayEquals(secretBytes, s.secret.encoded)
        assertEquals("Example", s.issuer)
        assertEquals("alice@google.com", s.userName)
        assertEquals(TotpAlgorithm.SHA256, s.algorithm)
        assertEquals("HmacSHA256", s.secret.algorithm)
        assertEquals(8, s.digits)
        assertEquals(60, s.periodSeconds)
        assertEquals(TotpChannel.CAMERA, s.channel)
    }

    @Test
    fun theGivenChannelReachesTheSource() {
        for (channel in listOf(TotpChannel.CAMERA, TotpChannel.GALLERY, TotpChannel.SHARED_IMAGE, TotpChannel.SHARED_LINK)) {
            val r = OtpAuthUri.parse("otpauth://totp/alice?secret=$secret", channel)
            assertEquals(channel, (r as ParsedUri.Totp).source.channel)
        }
    }

    @Test
    fun appliesTheRfcDefaults() {
        val s = totp("otpauth://totp/alice?secret=$secret")
        assertEquals(TotpAlgorithm.SHA1, s.algorithm)
        assertEquals(6, s.digits)
        assertEquals(30, s.periodSeconds)
    }

    @Test
    fun schemeAndTypeAreCaseInsensitive() {
        assertEquals("alice", totp("OTPAUTH://TOTP/alice?secret=$secret").userName)
        assertEquals("alice", totp("otpauth://ToTp/alice?secret=$secret").userName)
    }

    @Test
    fun anUnknownOrMissingTypeIsInvalid() {
        assertInvalid("otpauth://motp/alice?secret=$secret")
        assertInvalid("otpauth://totp")
        assertInvalid("otpauth://")
    }

    @Test
    fun hotpIsReportedBeforeTheSecretIsDecoded() {
        assertEquals(ParsedUri.Hotp, OtpAuthUri.parse("otpauth://hotp/alice?secret=$secret&counter=1", TotpChannel.CAMERA))
        assertEquals(ParsedUri.Hotp, OtpAuthUri.parse("otpauth://HOTP/alice?secret=not*base32", TotpChannel.CAMERA))
        assertEquals(ParsedUri.Hotp, OtpAuthUri.parse("otpauth://hotp/alice", TotpChannel.CAMERA))
    }

    @Test
    fun aLabelWithoutColonIsTheUsername() {
        val s = totp("otpauth://totp/alice@example.com?secret=$secret")
        assertEquals("", s.issuer)
        assertEquals("alice@example.com", s.userName)
    }

    @Test
    fun theLabelIsSplitAtTheFirstColonAlsoWhenEncoded() {
        val s = totp("otpauth://totp/Example%3Aalice:b?secret=$secret")
        assertEquals("Example", s.issuer)
        assertEquals("alice:b", s.userName)
    }

    @Test
    fun theUsernameAfterTheColonIsTrimmed() {
        assertEquals("alice", totp("otpauth://totp/Example:%20alice?secret=$secret").userName)
    }

    @Test
    fun theLabelIsPercentDecodedAsUtf8AndKeepsPlus() {
        val s = totp("otpauth://totp/M%C3%BCller:a+b?secret=$secret")
        assertEquals("Müller", s.issuer)
        assertEquals("a+b", s.userName)
    }

    @Test
    fun aBadPercentSequenceInTheLabelIsInvalid() {
        assertInvalid("otpauth://totp/a%zzb?secret=$secret")
        assertInvalid("otpauth://totp/ab%4?secret=$secret")
        assertInvalid("otpauth://totp/a%C3?secret=$secret") // truncated UTF-8
    }

    @Test
    fun theIssuerParameterWinsOverTheLabelPrefix() {
        assertEquals("Real", totp("otpauth://totp/Prefix:alice?secret=$secret&issuer=Real").issuer)
    }

    @Test
    fun anEmptyIssuerParameterLeavesTheLabelPrefix() {
        assertEquals("Prefix", totp("otpauth://totp/Prefix:alice?secret=$secret&issuer=").issuer)
    }

    @Test
    fun theIssuerParameterIsPercentDecodedWithPlusAsSpace() {
        assertEquals("Example Corp", totp("otpauth://totp/alice?secret=$secret&issuer=Example+Corp").issuer)
        assertEquals("Example Corp", totp("otpauth://totp/alice?secret=$secret&issuer=Example%20Corp").issuer)
        assertEquals("A+B", totp("otpauth://totp/alice?secret=$secret&issuer=A%2BB").issuer)
        assertInvalid("otpauth://totp/alice?secret=$secret&issuer=A%2")
    }

    @Test
    fun issuerAndUsernameAreCleaned() {
        // U+2028 and the control character TAB are removed; a space run (here with NBSP) becomes one space.
        val s = totp("otpauth://totp/Ex%E2%80%A8ample:al%09ice%20%C2%A0b?secret=$secret")
        assertEquals("Example", s.issuer)
        assertEquals("alice b", s.userName)
        assertEquals(64, totp("otpauth://totp/alice?secret=$secret&issuer=${"i".repeat(80)}").issuer.length)
        assertEquals(128, totp("otpauth://totp/${"u".repeat(200)}?secret=$secret").userName.length)
    }

    @Test
    fun aMissingOrUndecodableSecretIsInvalid() {
        assertInvalid("otpauth://totp/alice")
        assertInvalid("otpauth://totp/alice?issuer=Example")
        assertInvalid("otpauth://totp/alice?secret=JBSWY3DP1HPK3PXP")
        assertInvalid("otpauth://totp/alice?secret=JBSWY3DPE") // 9 characters: bad length
        assertInvalid("otpauth://totp/alice?secret=")
        assertInvalid("otpauth://totp/alice?secret=JBSW%Y3DPEHPK3PXP")
    }

    @Test
    fun aPercentEncodedSecretIsDecoded() {
        assertArrayEquals(secretBytes, totp("otpauth://totp/alice?secret=JBSWY%33DPEHPK3PXP").secret.encoded)
        assertArrayEquals(secretBytes, totp("otpauth://totp/alice?secret=JBSW%20Y3DP%20EHPK%203PXP").secret.encoded)
    }

    @Test
    fun secretLengthLimitsAre8To64Bytes() {
        assertInvalid("otpauth://totp/alice?secret=${base32(7)}")
        assertEquals(8, totp("otpauth://totp/alice?secret=${base32(8)}").secret.encoded.size)
        assertEquals(64, totp("otpauth://totp/alice?secret=${base32(64)}").secret.encoded.size)
        assertInvalid("otpauth://totp/alice?secret=${base32(65)}")
    }

    @Test
    fun algorithmIsCaseInsensitiveAndLimitedToTheThree() {
        assertEquals(TotpAlgorithm.SHA1, totp("otpauth://totp/a?secret=$secret&algorithm=sha1").algorithm)
        assertEquals(TotpAlgorithm.SHA256, totp("otpauth://totp/a?secret=$secret&algorithm=Sha256").algorithm)
        assertEquals(TotpAlgorithm.SHA512, totp("otpauth://totp/a?secret=$secret&algorithm=SHA512").algorithm)
        assertInvalid("otpauth://totp/a?secret=$secret&algorithm=MD5")
        assertInvalid("otpauth://totp/a?secret=$secret&algorithm=SHA-256")
    }

    @Test
    fun anHttpsImageAddressIsKept() {
        assertEquals(
            "https://images.example.com/logo.png",
            totp("otpauth://totp/a?secret=$secret&image=https%3A%2F%2Fimages.example.com%2Flogo.png").imageUrl,
        )
    }

    @Test
    fun anUnusableImageAddressIsIgnoredNotRefused() {
        for (image in listOf("x", "http%3A%2F%2Fexample.com%2Fa.png", "https%3A%2F%2F10.0.0.1%2Fa.png", "https%3A%2F%2Flocalhost%2Fa.png", "https%3A%2F%2Fimages.example.com%3A8443%2Fa.png", "")) {
            assertNull(image, totp("otpauth://totp/a?secret=$secret&image=$image").imageUrl)
        }
        assertNull(totp("otpauth://totp/a?secret=$secret").imageUrl)
    }

    @Test
    fun digitsAreSixSevenOrEight() {
        assertInvalid("otpauth://totp/a?secret=$secret&digits=5")
        assertEquals(6, totp("otpauth://totp/a?secret=$secret&digits=6").digits)
        assertEquals(7, totp("otpauth://totp/a?secret=$secret&digits=7").digits)
        assertEquals(8, totp("otpauth://totp/a?secret=$secret&digits=8").digits)
        assertInvalid("otpauth://totp/a?secret=$secret&digits=9")
        assertInvalid("otpauth://totp/a?secret=$secret&digits=")
    }

    @Test
    fun periodIs10To300() {
        assertInvalid("otpauth://totp/a?secret=$secret&period=9")
        assertEquals(10, totp("otpauth://totp/a?secret=$secret&period=10").periodSeconds)
        assertEquals(300, totp("otpauth://totp/a?secret=$secret&period=300").periodSeconds)
        assertInvalid("otpauth://totp/a?secret=$secret&period=301")
        assertInvalid("otpauth://totp/a?secret=$secret&period=thirty")
    }

    @Test
    fun otherParametersAreIgnoredAndTheFirstOccurrenceWins() {
        val s = totp("otpauth://totp/a?image=x&secret=$secret&digits=8&digits=7&issuer=One&issuer=Two&flag")
        assertEquals(8, s.digits)
        assertEquals("One", s.issuer)
    }

    @Test
    fun aSecretUsedInABlockThatThrowsIsDestroyedAfterwards() {
        val s = totp("otpauth://totp/a?secret=$secret").secret
        assertFalse(s.isDestroyed)
        try {
            s.use { throw IllegalStateException("import failed") }
        } catch (e: IllegalStateException) {
            // expected
        }
        assertTrue(s.isDestroyed)
        assertTrue(s.encoded.all { it == 0.toByte() })
    }

    /** Base32 text of [n] non-zero bytes. */
    private fun base32(n: Int): String {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        val bytes = ByteArray(n) { (it + 1).toByte() }
        val sb = StringBuilder()
        var buffer = 0
        var bits = 0
        for (b in bytes) {
            buffer = (buffer shl 8) or (b.toInt() and 0xff)
            bits += 8
            while (bits >= 5) {
                bits -= 5
                sb.append(alphabet[(buffer shr bits) and 31])
            }
        }
        if (bits > 0) sb.append(alphabet[(buffer shl (5 - bits)) and 31])
        return sb.toString()
    }
}
