package app.keltkey.verification

import android.util.Log
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.keltkey.authenticator.AuthenticatorException
import app.keltkey.authenticator.AuthenticatorException.Reason
import app.keltkey.authenticator.Refusal
import app.keltkey.net.GENERIC_USER_AGENT
import app.keltkey.net.HttpClients
import okhttp3.Call
import org.json.JSONArray
import org.json.JSONException
import java.util.Locale

/**
 * The [AppListSource] of [AppCheck] (app-check-on-use T2): downloads a site's `assetlinks.json` (Digital Asset
 * Links) and returns every android_app target it names for [RELATION]. Downloads through [HttpClients] with the
 * same connection rule as the site icons and sends [GENERIC_USER_AGENT], see [downloadAssetLinks] (okhttp T7); a
 * name that resolves to a private address counts as a list that cannot be downloaded. A cancelled coroutine
 * cancels the running call (T3).
 */
class DigitalAssetLinks(private val clients: HttpClients) : AppListSource {

    override suspend fun appEntries(rpId: String): Set<String> = withContext(Dispatchers.IO) {
        coroutineScope {
            val holder = CallHolder()
            // Undispatched, so its finally also runs when the scope is cancelled before it would have been dispatched.
            val watcher = launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    awaitCancellation()
                } finally {
                    holder.cancel()
                }
            }
            val download = try {
                downloadAssetLinks(clients, rpId, onCall = holder::set)
            } finally {
                watcher.cancel()
            }
            ensureActive() // a cancelled download ends as the caller's cancellation, not as an unavailable list
            when (download) {
                is AssetLinksDownload.Ok -> try {
                    entriesOf(download.json).also { Log.i(TAG, "DAL: app list of $rpId downloaded (${it.size} entries)") }
                } catch (e: JSONException) {
                    Log.w(TAG, "DAL: malformed assetlinks.json for rpId=$rpId")
                    emptySet()
                }
                is AssetLinksDownload.Failed -> {
                    val cause = download.cause
                    if (cause != null) {
                        Log.w(TAG, "DAL: fetch failed for rpId=$rpId", cause)
                    } else {
                        Log.w(TAG, "DAL: ${download.why} for rpId=$rpId")
                    }
                    throw AuthenticatorException(
                        Reason.AssetLinksUnavailable,
                        if (cause != null) "assetlinks.json unavailable" else "assetlinks.json unavailable: ${download.why}",
                        cause,
                        Refusal.AppListUnavailable(rpId),
                    )
                }
            }
        }
    }

    /** Holds the running [Call]; [set] cancels it at once if the cancellation came first. */
    private class CallHolder {
        private var call: Call? = null
        private var cancelled = false

        @Synchronized
        fun set(c: Call) {
            if (cancelled) c.cancel() else call = c
        }

        @Synchronized
        fun cancel() {
            cancelled = true
            call?.cancel()
        }
    }

    companion object {
        private const val TAG = "KeltKey"
        internal const val MAX_BODY = 256 * 1024
        private const val RELATION = "delegate_permission/common.handle_all_urls"
        private val FINGERPRINT = Regex("^([0-9A-Fa-f]{2}:){31}[0-9A-Fa-f]{2}$")

        /** Colon-separated upper-case hex, as used in assetlinks.json. */
        fun fingerprint(sha256: ByteArray): String = sha256.joinToString(":") { String.format(Locale.ROOT, "%02X", it.toInt() and 0xFF) }

        /**
         * Pure parser (app-check-on-use §3.3): every `‹package›|‹64 lowercase hex›` entry ([AppListCache.entry]'s form)
         * of a statement that grants [RELATION] to an android_app target, for each colon-form SHA-256 fingerprint.
         * Other fingerprint forms and package names [AppListCache.entry] would reject are skipped; `include`
         * statements are not followed.
         * @throws JSONException when [json] is not a JSON array.
         */
        fun entriesOf(json: String): Set<String> {
            val statements = JSONArray(json)
            val out = linkedSetOf<String>()
            for (i in 0 until statements.length()) {
                val s = statements.optJSONObject(i) ?: continue
                val relations = s.optJSONArray("relation") ?: continue
                if ((0 until relations.length()).none { relations.optString(it) == RELATION }) continue
                val target = s.optJSONObject("target") ?: continue
                if (target.optString("namespace") != "android_app") continue
                val packageName = target.optString("package_name")
                val fps = target.optJSONArray("sha256_cert_fingerprints") ?: continue
                for (j in 0 until fps.length()) {
                    val fp = fps.optString(j)
                    if (!FINGERPRINT.matches(fp)) continue
                    val hex = fp.replace(":", "").lowercase(Locale.ROOT)
                    val bytes = ByteArray(32) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
                    AppListCache.entry(packageName, bytes)?.let(out::add)
                }
            }
            return out
        }
    }
}
