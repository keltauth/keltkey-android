package net.keltsch.keltkey.webauthn.json

import net.keltsch.keltkey.authenticator.invalidRequest
import net.keltsch.keltkey.webauthn.Base64Url
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Shared helpers for parsing untrusted Credential Manager request JSON (design §7). */
internal object JsonInput {
    const val MAX_JSON_LENGTH = 65_536
    const val MAX_DESCRIPTORS = 256
    private const val MAX_STRING = 128
    private val control = Regex("\\p{Cc}")

    fun parseObject(json: String): JSONObject {
        if (json.length > MAX_JSON_LENGTH) invalidRequest("request JSON too large")
        return try {
            JSONObject(json)
        } catch (e: JSONException) {
            invalidRequest("request JSON is malformed", e)
        }
    }

    fun requiredBase64(obj: JSONObject, key: String, sizes: IntRange): ByteArray {
        val raw = obj.opt(key) as? String ?: invalidRequest("$key missing or not a string")
        val bytes = decode(raw, key)
        if (bytes.size !in sizes) invalidRequest("$key has invalid length")
        return bytes
    }

    /** Optional string field; present-but-not-a-string is rejected. */
    fun optString(obj: JSONObject, key: String): String? {
        if (!obj.has(key) || obj.isNull(key)) return null
        return obj.opt(key) as? String ?: invalidRequest("$key is not a string")
    }

    /** Removes control characters and truncates to 128 chars. */
    fun clean(s: String): String = control.replace(s, "").take(MAX_STRING)

    fun optArray(obj: JSONObject, key: String): JSONArray? {
        if (!obj.has(key) || obj.isNull(key)) return null
        return obj.opt(key) as? JSONArray ?: invalidRequest("$key is not an array")
    }

    /** Canonical credential IDs from a descriptor list (`excludeCredentials` / `allowCredentials`). */
    fun canonicalIds(obj: JSONObject, key: String): Set<String> {
        val arr = optArray(obj, key) ?: return emptySet()
        if (arr.length() > MAX_DESCRIPTORS) invalidRequest("$key has too many entries")
        val ids = LinkedHashSet<String>()
        for (i in 0 until arr.length()) {
            val d = arr.opt(i) as? JSONObject ?: invalidRequest("$key entry is not an object")
            val type = if (d.has("type")) d.opt("type") as? String else "public-key"
            if (type != "public-key") continue
            val raw = d.opt("id") as? String ?: invalidRequest("$key entry id missing")
            val bytes = decode(raw, "$key id")
            if (bytes.size !in 1..1023) invalidRequest("$key id has invalid length")
            ids += Base64Url.encode(bytes)
        }
        return ids
    }

    private fun decode(raw: String, what: String): ByteArray = try {
        Base64Url.decode(raw)
    } catch (e: IllegalArgumentException) {
        invalidRequest("$what is not base64url", e)
    }
}
