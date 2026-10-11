package net.keltsch.keltkey.webauthn.json

import net.keltsch.keltkey.webauthn.Base64Url
import net.keltsch.keltkey.webauthn.WebAuthn
import org.json.JSONArray
import org.json.JSONObject
import java.security.PublicKey

/** WebAuthn response JSON returned to Credential Manager (design §8.8). */
object ResponseJson {
    fun registration(
        credentialId: ByteArray,
        clientDataJson: ByteArray,
        attestationObject: ByteArray,
        authenticatorData: ByteArray,
        publicKey: PublicKey,
        credPropsRequested: Boolean,
    ): String {
        val id = Base64Url.encode(credentialId)
        val response = JSONObject()
            .put("clientDataJSON", Base64Url.encode(clientDataJson))
            .put("attestationObject", Base64Url.encode(attestationObject))
            .put("authenticatorData", Base64Url.encode(authenticatorData))
            .put("transports", JSONArray().put("internal").put("hybrid"))
            .put("publicKey", Base64Url.encode(publicKey.encoded))
            .put("publicKeyAlgorithm", WebAuthn.COSE_ALG_ES256)
        val extensions = JSONObject()
        // All KeltKey credentials are discoverable (requirements R1.3).
        if (credPropsRequested) extensions.put("credProps", JSONObject().put("rk", true))
        return envelope(id, response, extensions).toString()
    }

    fun assertion(
        credentialId: ByteArray,
        clientDataJson: ByteArray,
        authenticatorData: ByteArray,
        signature: ByteArray,
        userHandle: ByteArray,
    ): String {
        val response = JSONObject()
            .put("clientDataJSON", Base64Url.encode(clientDataJson))
            .put("authenticatorData", Base64Url.encode(authenticatorData))
            .put("signature", Base64Url.encode(signature))
            .put("userHandle", Base64Url.encode(userHandle))
        return envelope(Base64Url.encode(credentialId), response, JSONObject()).toString()
    }

    private fun envelope(id: String, response: JSONObject, clientExtensionResults: JSONObject) = JSONObject()
        .put("id", id)
        .put("rawId", id)
        .put("type", "public-key")
        .put("authenticatorAttachment", "platform")
        .put("response", response)
        .put("clientExtensionResults", clientExtensionResults)
}
