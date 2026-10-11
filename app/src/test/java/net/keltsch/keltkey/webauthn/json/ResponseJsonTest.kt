package net.keltsch.keltkey.webauthn.json

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

class ResponseJsonTest {
    private val publicKey = KeyPairGenerator.getInstance("EC")
        .apply { initialize(ECGenParameterSpec("secp256r1")) }
        .generateKeyPair().public

    private fun registration(credPropsRequested: Boolean) = JSONObject(
        ResponseJson.registration(
            byteArrayOf(1, 2, 3), byteArrayOf(4, 5), byteArrayOf(6), byteArrayOf(7, 8), publicKey,
            credPropsRequested,
        ),
    )

    private fun assertEnvelope(json: JSONObject) {
        assertEquals(json.getString("id"), json.getString("rawId"))
        assertEquals("public-key", json.getString("type"))
        assertEquals("platform", json.getString("authenticatorAttachment"))
    }

    @Test
    fun registrationWithCredPropsReportsDiscoverable() {
        val json = registration(credPropsRequested = true)
        assertEnvelope(json)
        val results = json.getJSONObject("clientExtensionResults")
        assertEquals(1, results.length())
        val credProps = results.getJSONObject("credProps")
        assertEquals(1, credProps.length())
        assertTrue(credProps.get("rk") == true)
    }

    @Test
    fun registrationWithoutCredPropsHasNoExtensionResults() {
        val json = registration(credPropsRequested = false)
        assertEnvelope(json)
        assertEquals(0, json.getJSONObject("clientExtensionResults").length())
    }

    @Test
    fun assertionHasNoExtensionResults() {
        val json = JSONObject(
            ResponseJson.assertion(byteArrayOf(1, 2, 3), byteArrayOf(4), byteArrayOf(5), byteArrayOf(6), byteArrayOf(7)),
        )
        assertEnvelope(json)
        assertEquals(0, json.getJSONObject("clientExtensionResults").length())
    }
}
