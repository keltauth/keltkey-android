package app.keltkey.verification

import app.keltkey.net.HttpClients
import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.IOException

/** The result of one `assetlinks.json` download. */
internal sealed interface AssetLinksDownload {
    class Ok(val json: String) : AssetLinksDownload

    /** [why] goes into the log only; [cause] is set for a failed connection or read. */
    class Failed(val why: String, val cause: IOException?) : AssetLinksDownload
}

/**
 * Downloads `https://<rpId>/.well-known/assetlinks.json` through [HttpClients] (network-on-request M6):
 * the same proxy and address rule as the site icons, no redirect (a 3xx is a failed download), at most
 * [DigitalAssetLinks.MAX_BODY] decoded bytes, read in 8 KiB chunks, and the clients' 5 s connect and read
 * timeouts. A name that resolves to a private address fails with its PrivateAddressException as the cause.
 * Blocking; nothing here logs, so it runs in JVM tests.
 *
 * [onCall] receives the OkHttp [Call] right before `execute()`, so the caller can cancel it (okhttp T7,
 * app-check-on-use T3); a cancelled call fails with an IOException, which is returned as `Failed("fetch failed", e)`.
 */
internal fun downloadAssetLinks(clients: HttpClients, rpId: String, onCall: (Call) -> Unit = {}): AssetLinksDownload {
    val url = "https://$rpId/.well-known/assetlinks.json".toHttpUrlOrNull() ?: return AssetLinksDownload.Failed("bad URL", null)
    return try {
        val call = clients.forUri(url.toUri()).newCall(Request.Builder().url(url).build())
        onCall(call)
        call.execute().use { r ->
            if (r.code != 200) return AssetLinksDownload.Failed("HTTP ${r.code}", null)
            val out = ByteArrayOutputStream()
            r.body.byteStream().use { input ->
                val buf = ByteArray(8192)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > DigitalAssetLinks.MAX_BODY) return AssetLinksDownload.Failed("body too large", null)
                }
            }
            AssetLinksDownload.Ok(out.toString(Charsets.UTF_8.name()))
        }
    } catch (e: IOException) {
        AssetLinksDownload.Failed("fetch failed", e)
    }
}
