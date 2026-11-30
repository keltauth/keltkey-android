package app.keltkey.favicon

import app.keltkey.net.HttpClients
import app.keltkey.net.PrivateAddressException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.net.URI
import java.util.concurrent.TimeUnit

/**
 * One HTTPS GET through OkHttp under the connection rule of [HttpClients] (favicon-display-name T2, T9, T16,
 * T19, FIND-01). favicon-display-name T14 ("no OkHttp", HttpsURLConnection) is superseded by a maintainer
 * decision (FIND-01). Without a proxy the host is resolved once and refused if ANY address is private
 * ([PRIVATE_ADDRESS], no connection made); otherwise OkHttp connects only to the checked addresses. With a
 * system proxy, the proxy gets the host name. The client follows no redirects: [FaviconFetcher] follows them
 * and re-applies [UrlPolicy], and [HttpClients.forUri] re-applies the proxy choice and the checking lookup,
 * to every hop. Size caps hold for the decoded body: OkHttp reports -1 as the length of a body it unzips.
 * The time budget is the call timeout; as before, DNS is not interruptible (T16). Thread-safe (T19); nothing
 * here logs.
 */
class OkHttpHttpsGetter(
    private val clients: HttpClients,
    private val clock: () -> Long = monotonicMillis,
) : HttpsGetter {

    override fun get(url: URI, maxBytes: Int, truncate: Boolean, deadlineMillis: Long): HttpResponse {
        if (deadlineMillis - clock() <= 0) return HttpResponse.Error(TIME_BUDGET)
        if (!UrlPolicy.allowed(url)) return HttpResponse.Error("NotAllowed") // the hop rules; always port 443
        val httpUrl = url.toASCIIString().toHttpUrlOrNull() ?: return HttpResponse.Error("NotAllowed")
        return try {
            val call = clients.forUri(url).newCall(Request.Builder().url(httpUrl).build())
            call.timeout().timeout(deadlineMillis - clock(), TimeUnit.MILLISECONDS)
            call.execute().use { r ->
                when (r.code) {
                    200 -> Unit
                    301, 302, 303, 307, 308 -> return HttpResponse.Redirect(r.header("Location"))
                    else -> return HttpResponse.Status(r.code) // body not read
                }
                if (!truncate && r.body.contentLength() > maxBytes) return HttpResponse.TooLarge
                when (val read = readAtMost(r.body.byteStream(), maxBytes, truncate, deadlineMillis, clock)) {
                    is ReadResult.Bytes -> HttpResponse.Ok(read.bytes)
                    ReadResult.TooLarge -> HttpResponse.TooLarge
                    ReadResult.TimeBudget -> HttpResponse.Error(TIME_BUDGET)
                }
            }
        } catch (e: Exception) {
            HttpResponse.Error(
                when {
                    generateSequence<Throwable>(e) { it.cause }.any { it is PrivateAddressException } -> PRIVATE_ADDRESS
                    clock() >= deadlineMillis -> TIME_BUDGET
                    else -> e.javaClass.simpleName
                },
            )
        }
    }
}
