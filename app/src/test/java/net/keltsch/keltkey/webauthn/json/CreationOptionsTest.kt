package net.keltsch.keltkey.webauthn.json

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CreationOptionsTest {
    private val base = """{"challenge":"AQID","rp":{"id":"example.com","name":"Example"},""" +
        """"user":{"id":"AQ","name":"alice","displayName":"Alice"},""" +
        """"pubKeyCredParams":[{"type":"public-key","alg":-7}]"""

    private fun parse(extensions: String?): CreationOptions =
        CreationOptions.parse(if (extensions == null) "$base}" else """$base,"extensions":$extensions}""")

    @Test
    fun credPropsTrueIsRequested() {
        assertTrue(parse("""{"credProps":true}""").credPropsRequested)
    }

    @Test
    fun credPropsNotRequestedOtherwise() {
        val cases = listOf(
            null, "null", "{}", """{"credProps":false}""", """{"credProps":"true"}""",
            """{"credProps":1}""", """{"credProps":{}}""", """{"prf":{}}""", "\"x\"", "[]",
        )
        for (extensions in cases) {
            assertFalse("extensions=$extensions", parse(extensions).credPropsRequested)
        }
    }

    @Test
    fun existingFieldsStillParse() {
        val options = parse("""{"credProps":true}""")
        assertEquals("example.com", options.rpId)
        assertEquals("alice", options.userName)
        assertTrue(options.excludeCredentialIds.isEmpty())
        assertEquals(AttestationPreference.NONE, options.requestedAttestation)
    }

    /** [attestation] is the raw JSON value of the `attestation` member, or null to omit it. */
    private fun parseAttestation(attestation: String?): AttestationPreference =
        CreationOptions.parse(if (attestation == null) "$base}" else """$base,"attestation":$attestation}""")
            .requestedAttestation

    @Test
    fun attestationNoneAbsentOrUnknownGivesNone() {
        for (raw in listOf(null, "null", "\"none\"", "\"foo\"", "\"Direct\"", "1")) {
            val preference = parseAttestation(raw)
            assertEquals("attestation=$raw", AttestationPreference.NONE, preference)
            assertFalse("attestation=$raw", preference.requestsAttestation)
        }
    }

    @Test
    fun attestationIndirectDirectEnterpriseRequestAttestation() {
        val cases = mapOf(
            "\"indirect\"" to AttestationPreference.INDIRECT,
            "\"direct\"" to AttestationPreference.DIRECT,
            "\"enterprise\"" to AttestationPreference.ENTERPRISE,
        )
        for ((raw, expected) in cases) {
            val preference = parseAttestation(raw)
            assertEquals("attestation=$raw", expected, preference)
            assertTrue("attestation=$raw", preference.requestsAttestation)
        }
    }

    @Test
    fun onlyNoneDoesNotRequestAttestation() {
        for (preference in AttestationPreference.entries) {
            assertEquals(preference.name, preference != AttestationPreference.NONE, preference.requestsAttestation)
        }
    }

    /** The whole parse result for a raw `attestation` member, or for a request without the member. */
    private fun parseWithAttestation(attestation: String?): CreationOptions =
        CreationOptions.parse(if (attestation == null) "$base}" else """$base,"attestation":$attestation}""")

    @Test
    fun missingAttestationMemberIsAbsentWithNoLiteral() {
        val options = parseWithAttestation(null)
        assertEquals(AttestationPresence.ABSENT, options.attestationPresence)
        assertNull(options.attestationLiteral)
        assertEquals(AttestationPreference.NONE, options.requestedAttestation)
    }

    @Test
    fun presentAttestationMemberKeepsItsLiteral() {
        // raw JSON member → expected literal. A string keeps its JSON quotes; anything else does not.
        val cases = listOf(
            "\"none\"" to "\"none\"",
            "\"direct\"" to "\"direct\"",
            "\"bogus\"" to "\"bogus\"",
            "42" to "42",
            "\"42\"" to "\"42\"",
            "{}" to "{}",
            "null" to "null",
        )
        for ((raw, expected) in cases) {
            val options = parseWithAttestation(raw)
            assertEquals("attestation=$raw", AttestationPresence.PRESENT, options.attestationPresence)
            assertEquals("attestation=$raw", expected, options.attestationLiteral)
        }
    }

    @Test
    fun presenceDoesNotChangeTheParsedPreference() {
        val cases = mapOf(
            null to AttestationPreference.NONE,
            "\"none\"" to AttestationPreference.NONE,
            "\"bogus\"" to AttestationPreference.NONE,
            "42" to AttestationPreference.NONE,
            "{}" to AttestationPreference.NONE,
            "null" to AttestationPreference.NONE,
            "\"indirect\"" to AttestationPreference.INDIRECT,
            "\"direct\"" to AttestationPreference.DIRECT,
            "\"enterprise\"" to AttestationPreference.ENTERPRISE,
        )
        for ((raw, expected) in cases) {
            assertEquals("attestation=$raw", expected, parseWithAttestation(raw).requestedAttestation)
        }
    }

    @Test
    fun attestationLiteralIsCleanedAndEscaped() {
        // Control characters are stripped, so a literal can never inject a line break into a log.
        assertEquals("\"ab\"", parseWithAttestation("\"a\\u0001b\"").attestationLiteral)
        // An embedded quote is escaped. Avoid "/" here: Android's JSONObject.quote escapes it, the JVM one does not.
        val literal = parseWithAttestation("\"a\\\"b\"").attestationLiteral
        assertTrue(literal, literal!!.contains("\\\""))
    }
}
