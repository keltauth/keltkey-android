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
}
