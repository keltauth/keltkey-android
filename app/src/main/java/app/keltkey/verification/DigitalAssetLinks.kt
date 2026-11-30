package app.keltkey.verification

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import app.keltkey.authenticator.AuthenticatorException
import app.keltkey.authenticator.AuthenticatorException.Reason
import app.keltkey.authenticator.Refusal
import app.keltkey.net.GENERIC_USER_AGENT
import app.keltkey.net.HttpClients
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.Locale

/**
 * Digital Asset Links check for native callers (design §9): the RP's assetlinks.json must name the
 * caller's package and signing-certificate fingerprint. No cache; fails closed when offline.
 * Called only by [CallerVerifier] after the user allowed the check for this site and app
 * (network-on-request M4). Sends [GENERIC_USER_AGENT] (M6). Downloads through [HttpClients] with the same
 * connection rule as the site icons (FIND-01), see [downloadAssetLinks]; a name that resolves to a private
 * address counts as a list that cannot be downloaded.
 */
class DigitalAssetLinks(private val clients: HttpClients) {

    suspend fun verify(rpId: String, packageName: String, certSha256: ByteArray) {
        val body = withContext(Dispatchers.IO) { fetch(rpId, packageName) }
        val ok = try {
            matches(body, packageName, fingerprint(certSha256))
        } catch (e: JSONException) {
            Log.w(TAG, "DAL: malformed assetlinks.json for rpId=$rpId package=$packageName")
            throw AuthenticatorException(
                Reason.CallerNotVerified, "assetlinks.json malformed", e, Refusal.AppNotLinked(packageName, rpId),
            )
        }
        if (!ok) {
            Log.w(TAG, "DAL: no matching statement for rpId=$rpId package=$packageName")
            throw AuthenticatorException(
                Reason.CallerNotVerified, "app not linked to rpId", refusal = Refusal.AppNotLinked(packageName, rpId),
            )
        }
        Log.i(TAG, "DAL: $packageName linked to $rpId")
    }

    private fun fetch(rpId: String, packageName: String): String =
        when (val download = downloadAssetLinks(clients, rpId)) {
            is AssetLinksDownload.Ok -> download.json
            is AssetLinksDownload.Failed -> {
                val cause = download.cause ?: unavailable(rpId, packageName, download.why)
                Log.w(TAG, "DAL: fetch failed for rpId=$rpId package=$packageName", cause)
                throw AuthenticatorException(
                    Reason.AssetLinksUnavailable, "assetlinks.json unavailable", cause, Refusal.AppListUnavailable(rpId),
                )
            }
        }

    private fun unavailable(rpId: String, packageName: String, why: String): Nothing {
        Log.w(TAG, "DAL: $why for rpId=$rpId package=$packageName")
        throw AuthenticatorException(
            Reason.AssetLinksUnavailable, "assetlinks.json unavailable: $why", refusal = Refusal.AppListUnavailable(rpId),
        )
    }

    companion object {
        private const val TAG = "KeltKey"
        internal const val MAX_BODY = 256 * 1024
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
