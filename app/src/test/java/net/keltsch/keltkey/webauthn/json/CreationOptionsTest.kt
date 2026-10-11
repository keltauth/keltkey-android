package net.keltsch.keltkey.webauthn.json

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
