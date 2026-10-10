package net.keltsch.keltkey.verification

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.keltsch.keltkey.authenticator.AuthenticatorException
import net.keltsch.keltkey.authenticator.AuthenticatorException.Reason
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URL
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

/**
 * Digital Asset Links check for native callers (design §9): the RP's assetlinks.json must name the
 * caller's package and signing-certificate fingerprint. No cache; fails closed when offline.
 */
class DigitalAssetLinks {

    suspend fun verify(rpId: String, packageName: String, certSha256: ByteArray) {
        val body = withContext(Dispatchers.IO) { fetch(rpId, packageName) }
        val ok = try {
            matches(body, packageName, fingerprint(certSha256))
        } catch (e: JSONException) {
            Log.w(TAG, "DAL: malformed assetlinks.json for rpId=$rpId package=$packageName")
            throw AuthenticatorException(Reason.CallerNotVerified, "assetlinks.json malformed", e)
        }
        if (!ok) {
            Log.w(TAG, "DAL: no matching statement for rpId=$rpId package=$packageName")
            throw AuthenticatorException(Reason.CallerNotVerified, "app not linked to rpId")
        }
    }

    private fun fetch(rpId: String, packageName: String): String {
        val conn = URL("https://$rpId/.well-known/assetlinks.json").openConnection() as HttpsURLConnection
        try {
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            conn.instanceFollowRedirects = false
            val status = conn.responseCode
            if (status != 200) unavailable(rpId, packageName, "HTTP $status")
            conn.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > MAX_BODY) unavailable(rpId, packageName, "body too large")
                }
                return out.toString(Charsets.UTF_8.name())
            }
        } catch (e: IOException) {
            Log.w(TAG, "DAL: fetch failed for rpId=$rpId package=$packageName", e)
            throw AuthenticatorException(Reason.AssetLinksUnavailable, "assetlinks.json unavailable", e)
        } finally {
            conn.disconnect()
        }
    }

    private fun unavailable(rpId: String, packageName: String, why: String): Nothing {
        Log.w(TAG, "DAL: $why for rpId=$rpId package=$packageName")
        throw AuthenticatorException(Reason.AssetLinksUnavailable, "assetlinks.json unavailable: $why")
    }

    companion object {
        private const val TAG = "KeltKey"
        private const val TIMEOUT_MS = 5_000
        private const val MAX_BODY = 256 * 1024
        private const val RELATION = "delegate_permission/common.handle_all_urls"

        /** Colon-separated upper-case hex, as used in assetlinks.json. */
        fun fingerprint(sha256: ByteArray): String = sha256.joinToString(":") { String.format(Locale.ROOT, "%02X", it.toInt() and 0xFF) }

        /**
         * Pure matcher: true if any statement grants [RELATION] to android_app [packageName] with
         * [fingerprint] (case-insensitive). `include` statements are not followed.
         * @throws JSONException on malformed JSON.
         */
        fun matches(json: String, packageName: String, fingerprint: String): Boolean {
            val statements = JSONArray(json)
            for (i in 0 until statements.length()) {
                val s = statements.optJSONObject(i) ?: continue
                val relations = s.optJSONArray("relation") ?: continue
                if ((0 until relations.length()).none { relations.optString(it) == RELATION }) continue
                val target: JSONObject = s.optJSONObject("target") ?: continue
                if (target.optString("namespace") != "android_app") continue
                if (target.optString("package_name") != packageName) continue
                val fps = target.optJSONArray("sha256_cert_fingerprints") ?: continue
                if ((0 until fps.length()).any { fps.optString(it).equals(fingerprint, ignoreCase = true) }) return true
            }
            return false
        }
    }
}
