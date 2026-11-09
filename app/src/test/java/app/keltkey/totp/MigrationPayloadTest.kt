package app.keltkey.totp

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.util.Base64

/**
 * Google Authenticator exports (totp-codes §6.3). The payloads are built by the small protobuf
 * writer at the end of this class.
 */
class MigrationPayloadTest {

    private val secretA = ByteArray(10) { (it + 1).toByte() }
    private val secretB = ByteArray(20) { (0x40 + it).toByte() }

    @Test
    fun parsesTwoAccounts() {
        val part = parse(
            payload(
                account(secretA, name = "Example:alice", issuer = "Example", algorithm = 1, digits = 1, type = 2),
                account(secretB, name = "bob", issuer = "", algorithm = 3, digits = 2, type = 2),
            ),
        )
        assertEquals(2, part.entries.size)
        val (a, b) = part.entries
        assertEquals(MigrationEntry.Kind.TOTP, a.kind)
        assertArrayEquals(secretA, a.secret!!.encoded)
        assertEquals("Example", a.issuer)
        assertEquals("alice", a.userName)
        assertEquals(TotpAlgorithm.SHA1, a.algorithm)
        assertEquals(6, a.digits)
        assertEquals(30, a.periodSeconds)
        assertArrayEquals(secretB, b.secret!!.encoded)
        assertEquals("", b.issuer)
        assertEquals("bob", b.userName)
        assertEquals(TotpAlgorithm.SHA512, b.algorithm)
        assertEquals("HmacSHA512", b.secret.algorithm)
        assertEquals(8, b.digits)
    }

    @Test
    fun aSingleCodeHasSizeOneAndIndexZero() {
        val part = parse(payload(account(secretA)))
        assertEquals(1L, part.batchSize)
        assertEquals(0L, part.batchIndex)
    }

    @Test
    fun hotpAccountsCarryNoSecret() {
        val part = parse(payload(account(secretA, type = 1), account(secretB)))
        assertEquals(MigrationEntry.Kind.HOTP, part.entries[0].kind)
        assertNull(part.entries[0].secret)
        assertEquals(MigrationEntry.Kind.TOTP, part.entries[1].kind)
    }

    @Test
    fun md5AndUnknownAlgorithmsAreUnsupportedAlgorithms() {
        val part = parse(payload(account(secretA, algorithm = 4), account(secretA, algorithm = 7)))
        assertEquals(listOf(MigrationEntry.Kind.UNSUPPORTED_ALGORITHM, MigrationEntry.Kind.UNSUPPORTED_ALGORITHM), part.entries.map { it.kind })
        assertTrue(part.entries.all { it.secret == null })
    }

    @Test
    fun unspecifiedAlgorithmAndDigitsMeanSha1AndSix() {
        val e = parse(payload(account(secretA, algorithm = 0, digits = 0))).entries.single()
        assertEquals(MigrationEntry.Kind.TOTP, e.kind)
        assertEquals(TotpAlgorithm.SHA1, e.algorithm)
        assertEquals(6, e.digits)
        assertEquals(TotpAlgorithm.SHA256, parse(payload(account(secretA, algorithm = 2))).entries.single().algorithm)
    }

    @Test
    fun otherDigitValuesAreUnsupportedDigits() {
        assertEquals(MigrationEntry.Kind.UNSUPPORTED_DIGITS, parse(payload(account(secretA, digits = 3))).entries.single().kind)
    }

    @Test
    fun unspecifiedOrUnknownTypesAreUnknownTypes() {
        assertEquals(MigrationEntry.Kind.UNKNOWN_TYPE, parse(payload(account(secretA, type = 0))).entries.single().kind)
        assertEquals(MigrationEntry.Kind.UNKNOWN_TYPE, parse(payload(account(secretA, type = 3))).entries.single().kind)
    }

    @Test
    fun unknownFieldsOfEveryWireTypeAreSkipped() {
        val acc = account(secretA, name = "alice") + varintField(7, 5) + fixed64Field(9) + fixed32Field(10) +
            bytesField(11, "x".toByteArray())
        val bytes = message(1, acc) + varintField(2, 1) + fixed64Field(20) + fixed32Field(21) + bytesField(22, byteArrayOf(1, 2))
        val e = parse(bytes).entries.single()
        assertEquals(MigrationEntry.Kind.TOTP, e.kind)
        assertEquals("alice", e.userName)
        assertArrayEquals(secretA, e.secret!!.encoded)
    }

    @Test
    fun aTruncatedOrMalformedPayloadIsNull() {
        val full = payload(account(secretA, name = "alice"))
        assertNull(MigrationPayload.parse(text(full.copyOf(full.size - 3))))
        assertNull(MigrationPayload.parse(text(byteArrayOf(0x0a)))) // tag without its length
        assertNull(MigrationPayload.parse(text(byteArrayOf(0x0b)))) // wire type 3 (group)
        assertNull(MigrationPayload.parse(text(ByteArray(11) { 0xff.toByte() }))) // varint over 64 bits
    }

    @Test
    fun batchFieldsAreRead() {
        val part = parse(payload(account(secretA), batchSize = 3, batchIndex = 1, batchId = -123456))
        assertEquals(3L, part.batchSize)
        assertEquals(1L, part.batchIndex)
        assertEquals(-123456L, part.batchId)
    }

    @Test
    fun anImpossibleBatchMakesASingleCode() {
        val zero = parse(payload(account(secretA), batchSize = 0, batchIndex = 0, batchId = 9))
        assertEquals(1L, zero.batchSize)
        assertEquals(0L, zero.batchIndex)
        val outside = parse(payload(account(secretA), batchSize = 3, batchIndex = 3, batchId = 9))
        assertEquals(1L, outside.batchSize)
        assertEquals(0L, outside.batchIndex)
    }

    /** The batch fields stay 64-bit on purpose: a value beyond `int32` is not narrowed into range (see `MigrationPart`). */
    @Test
    fun batchFieldsBeyondInt32AreNotNarrowed() {
        val big = 4294967298L // 2^32 + 2; narrowed to Int it would read as 2
        val part = parse(payload(account(secretA), batchSize = big, batchIndex = 5, batchId = big))
        assertEquals(big, part.batchSize)
        assertEquals(5L, part.batchIndex)
        assertEquals(big, part.batchId)
        // A batch id that differs from another only above bit 31 stays distinct.
        assertEquals(2L, parse(payload(account(secretA), batchSize = 3, batchIndex = 0, batchId = 2)).batchId)
        // An index beyond int32 is checked against the size as read, so it makes a single code.
        val outside = parse(payload(account(secretA), batchSize = 2, batchIndex = big, batchId = 9))
        assertEquals(1L, outside.batchSize)
        assertEquals(0L, outside.batchIndex)
    }

    @Test
    fun onlyAPartWithABatchIdOrSeveralCodesIsTrackable() {
        assertFalse(parse(payload(account(secretA), batchSize = 1, batchIndex = 0, batchId = 0)).isTrackable)
        assertTrue(parse(payload(account(secretA), batchSize = 1, batchIndex = 0, batchId = 9)).isTrackable)
        assertTrue(parse(payload(account(secretA), batchSize = 2, batchIndex = 1, batchId = 0)).isTrackable)
        assertFalse(parse(payload(account(secretA), batchSize = 0, batchIndex = 0, batchId = 0)).isTrackable)
    }

    @Test
    fun theIssuerPrefixIsRemovedFromTheName() {
        assertEquals("alice", parse(payload(account(secretA, name = "Example:alice", issuer = "Example"))).entries.single().userName)
        assertEquals("Other:alice", parse(payload(account(secretA, name = "Other:alice", issuer = "Example"))).entries.single().userName)
        assertEquals("alice", parse(payload(account(secretA, name = "Example: alice", issuer = "Example"))).entries.single().userName)
    }

    @Test
    fun namesAreCleaned() {
        val e = parse(payload(account(secretA, name = "al\u2028ice", issuer = "Ex  ample"))).entries.single()
        assertEquals("alice", e.userName)
        assertEquals("Ex ample", e.issuer)
    }

    @Test
    fun base64WithSpacesAndWithoutPaddingIsAccepted() {
        // A secret of 0xF8 bytes puts '+' into the base64 text at any alignment.
        var bytes = payload(account(ByteArray(12) { 0xf8.toByte() }, name = "alice"))
        if (bytes.size % 3 == 0) bytes += varintField(2, 1) // two more bytes: the text gets padding
        val b64 = Base64.getEncoder().encodeToString(bytes)
        assertTrue(b64.contains('+'))
        assertTrue(b64.endsWith("="))
        val text = "otpauth-migration://offline?data=" + b64.replace('+', ' ').trimEnd('=')
        val e = MigrationPayload.parse(text)!!.entries.single()
        assertArrayEquals(ByteArray(12) { 0xf8.toByte() }, e.secret!!.encoded)
    }

    @Test
    fun badBase64IsNull() {
        assertNull(MigrationPayload.parse("otpauth-migration://offline?data=%%%"))
        assertNull(MigrationPayload.parse("otpauth-migration://offline?data=A"))
        assertNull(MigrationPayload.parse("otpauth-migration://offline?data=ab*d"))
        assertNull(MigrationPayload.parse("otpauth-migration://offline?other=1"))
        assertNull(MigrationPayload.parse("otpauth-migration://online?data=AAAA"))
    }

    @Test
    fun anAccountRejectedForItsSecretLengthGetsNoSecretAndTheOthersGoOn() {
        // The rejected account's bytes are never copied out of the payload (which is zeroed
        // when parsing ends), so nothing of it outlives the parse.
        val part = parse(
            payload(
                account(ByteArray(7) { 1 }),
                account(ByteArray(65) { 2 }),
                account(ByteArray(0)),
                account(secretA),
            ),
        )
        assertEquals(
            listOf(MigrationEntry.Kind.BAD_SECRET, MigrationEntry.Kind.BAD_SECRET, MigrationEntry.Kind.BAD_SECRET, MigrationEntry.Kind.TOTP),
            part.entries.map { it.kind },
        )
        assertTrue(part.entries.take(3).all { it.secret == null })
        assertArrayEquals(secretA, part.entries[3].secret!!.encoded)
    }

    @Test
    fun anAccountWithoutSecretHasABadSecret() {
        val acc = bytesField(2, "alice".toByteArray()) + varintField(6, 2)
        assertEquals(MigrationEntry.Kind.BAD_SECRET, parse(message(1, acc)).entries.single().kind)
    }

    @Test
    fun aMalformedLaterAccountMakesThePayloadNull() {
        // The first account parses; the second account's length runs past the end. The secret
        // already copied for the first account is destroyed before parse returns null.
        val good = message(1, account(secretA))
        val bad = byteArrayOf(0x0a, 0x05, 0x0a, 0x7f)
        assertNull(MigrationPayload.parse(text(good + bad)))
    }

    private fun parse(bytes: ByteArray): MigrationPart {
        val part = MigrationPayload.parse(text(bytes))
        assertNotNull("payload did not parse", part)
        return part!!
    }

    private fun text(bytes: ByteArray) =
        "otpauth-migration://offline?data=" + URLEncoder.encode(Base64.getEncoder().encodeToString(bytes), "UTF-8")

    // A minimal protobuf writer.

    private fun payload(vararg accounts: ByteArray, batchSize: Long = 1, batchIndex: Long = 0, batchId: Long = 0): ByteArray {
        var out = ByteArray(0)
        for (a in accounts) out += message(1, a)
        return out + varintField(2, 1) + varintField(3, batchSize) + varintField(4, batchIndex) + varintField(5, batchId)
    }

    private fun account(
        secret: ByteArray,
        name: String = "alice",
        issuer: String = "",
        algorithm: Long = 1,
        digits: Long = 1,
        type: Long = 2,
    ): ByteArray = bytesField(1, secret) + bytesField(2, name.toByteArray()) + bytesField(3, issuer.toByteArray()) +
        varintField(4, algorithm) + varintField(5, digits) + varintField(6, type)

    private fun message(field: Int, content: ByteArray) = bytesField(field, content)

    private fun bytesField(field: Int, content: ByteArray) = varint((field shl 3 or 2).toLong()) + varint(content.size.toLong()) + content

    private fun varintField(field: Int, value: Long) = varint((field shl 3).toLong()) + varint(value)

    private fun fixed64Field(field: Int) = varint((field shl 3 or 1).toLong()) + ByteArray(8) { 7 }

    private fun fixed32Field(field: Int) = varint((field shl 3 or 5).toLong()) + ByteArray(4) { 7 }

    private fun varint(value: Long): ByteArray {
        val out = ByteArrayOutputStream()
        var v = value
        while (true) {
            if (v and 0x7fL.inv() == 0L) {
                out.write(v.toInt())
                return out.toByteArray()
            }
            out.write(((v and 0x7f) or 0x80).toInt())
            v = v ushr 7
        }
    }
}
