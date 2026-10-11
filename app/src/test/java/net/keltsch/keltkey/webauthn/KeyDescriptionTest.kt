package net.keltsch.keltkey.webauthn

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class KeyDescriptionTest {
    private val challenge = ByteArray(32) { it.toByte() }

    /** The six fields: version 100, levels 2/2, the 32-byte challenge, empty uniqueId. */
    private val fields = "020164" + "0a0102" + "020164" + "0a0102" + "0420" + challenge.hex() + "0400"

    /** Fields plus empty softwareEnforced / hardwareEnforced, as `30 34 …`. */
    private val valid = "3034" + fields + "3000" + "3000"

    private fun seq(content: String): String {
        val len = content.length / 2
        require(len < 0x80)
        return "30" + "%02x".format(len) + content
    }

    @Test
    fun parsesValidDescription() {
        val kd = KeyDescription.parse(hex(valid))
        assertNotNull(kd)
        kd!!
        assertEquals(100L, kd.attestationVersion)
        assertEquals(2, kd.attestationSecurityLevel)
        assertEquals(100L, kd.keyMintVersion)
        assertEquals(2, kd.keyMintSecurityLevel)
        assertArrayEquals(challenge, kd.attestationChallenge)
        assertEquals(0, kd.uniqueId.size)
    }

    @Test
    fun parseExtensionUnwrapsOctetString() {
        val kd = KeyDescription.parseExtension(hex("0436$valid"))
        assertNotNull(kd)
        assertArrayEquals(challenge, kd!!.attestationChallenge)
    }

    @Test
    fun parseExtensionRejectsTrailingBytesAndWrongWrapper() {
        assertNull(KeyDescription.parseExtension(hex("0436${valid}00")))
        assertNull(KeyDescription.parseExtension(hex("0336$valid")))
        assertNull(KeyDescription.parse(hex("0436$valid")))
    }

    @Test
    fun parsesVersion400() {
        val kd = KeyDescription.parse(hex(seq("02020190" + fields.substring(6) + "3000" + "3000")))
        assertEquals(400L, kd!!.attestationVersion)
    }

    @Test
    fun parsesIntegerWithLeadingZero() {
        val kd = KeyDescription.parse(hex(seq("020200c8" + fields.substring(6) + "3000" + "3000")))
        assertEquals(200L, kd!!.attestationVersion)
    }

    @Test
    fun parsesLongFormLengths() {
        val content = fields + "3000" + "3000"
        val len = "%02x".format(content.length / 2)
        assertNotNull(KeyDescription.parse(hex("3081$len$content")))
        assertNotNull(KeyDescription.parse(hex("308200$len$content")))
        assertNotNull(KeyDescription.parse(hex("30830000$len$content")))
        assertNull(KeyDescription.parse(hex("3084000000$len$content")))
    }

    @Test
    fun ignoresTrailingSequenceElements() {
        val kd = KeyDescription.parse(hex(seq(fields + "3003020101" + "3000" + "020107" + "0400")))
        assertNotNull(kd)
        assertEquals(2, kd!!.keyMintSecurityLevel)
    }

    @Test
    fun parsesWithoutAuthorizationLists() {
        assertNotNull(KeyDescription.parse(hex(seq(fields))))
    }

    @Test
    fun rejectsMalformedInput() {
        val cases = mapOf(
            "empty" to "",
            "truncated" to valid.substring(0, valid.length - 2),
            "missing fields" to "3003020164",
            "wrong outer tag" to "31" + valid.substring(2),
            "INTEGER where ENUMERATED is expected" to seq("020164" + "020102" + fields.substring(12)),
            "indefinite length" to "3080" + fields + "3000" + "3000" + "0000",
            "length past the end" to "3040" + fields + "3000" + "3000",
            "inner length past the enclosing element" to seq("020164" + "0a0102" + "020164" + "0a0102" + "0430" + challenge.hex()),
            "bytes after the outer SEQUENCE" to valid + "00",
            "129-byte challenge" to "3081" + "%02x".format(12 + 3 + 129 + 2) +
                "020164" + "0a0102" + "020164" + "0a0102" + "048181" + "00".repeat(129) + "0400",
            "2-byte ENUMERATED" to seq("020164" + "0a020002" + fields.substring(12)),
            "0-byte INTEGER" to seq("0200" + fields.substring(6)),
            "9-byte INTEGER" to seq("0209" + "00".repeat(8) + "64" + fields.substring(6)),
        )
        for ((name, der) in cases) {
            assertNull(name, KeyDescription.parse(hex(der)))
        }
    }

    @Test
    fun acceptsMaximumChallengeLength() {
        val content = "020164" + "0a0102" + "020164" + "0a0102" + "048180" + "00".repeat(128) + "0400"
        val kd = KeyDescription.parse(hex("3081" + "%02x".format(content.length / 2) + content))
        assertEquals(128, kd!!.attestationChallenge.size)
    }
}
