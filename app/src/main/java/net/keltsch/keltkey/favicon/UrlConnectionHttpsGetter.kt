package net.keltsch.keltkey.favicon

import java.net.URI
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection

/**
 * One HTTPS GET over the platform's HttpsURLConnection, as DigitalAssetLinks does (favicon-display-name
 * T2, T14, T16, design §6.3). No redirect following, no caches, no cookies. Nothing here logs.
 */
class UrlConnectionHttpsGetter(private val clock: () -> Long = monotonicMillis) : HttpsGetter {
    /**
     * Shared by all requests; thread-safe (T19). One daemon thread, so it never keeps the process alive.
     * A cancelled kill task leaves the queue at once instead of holding its connection until the deadline.
     */
    private val watchdog: ScheduledExecutorService =
        ScheduledThreadPoolExecutor(1) { r -> Thread(r, "KeltKey-favicon-watchdog").apply { isDaemon = true } }
            .apply { removeOnCancelPolicy = true }

    override fun get(url: URI, maxBytes: Int, truncate: Boolean, deadlineMillis: Long): HttpResponse {
        val left = deadlineMillis - clock()
        if (left <= 0) return HttpResponse.Error(TIME_BUDGET)
        val conn = try {
            url.toURL().openConnection() as? HttpsURLConnection
        } catch (e: Exception) {
            return HttpResponse.Error(e.javaClass.simpleName)
        } ?: return HttpResponse.Error("NotHttps")
        // Closes the socket of a blocked handshake, header read or single read() at the deadline.
        val kill = watchdog.schedule({ conn.disconnect() }, left, TimeUnit.MILLISECONDS)
        try {
            val timeout = minOf(TIMEOUT_MS, left).toInt().coerceAtLeast(1) // 0 would mean "no timeout"
            conn.connectTimeout = timeout
            conn.readTimeout = timeout
            conn.instanceFollowRedirects = false
            conn.useCaches = false
            conn.setRequestProperty("User-Agent", USER_AGENT)
            when (val code = conn.responseCode) {
                200 -> Unit
                301, 302, 303, 307, 308 -> return HttpResponse.Redirect(conn.getHeaderField("Location"))
                else -> return HttpResponse.Status(code) // body not read
            }
            if (!truncate && conn.contentLengthLong > maxBytes) return HttpResponse.TooLarge
            return conn.inputStream.use { input ->
                when (val r = readAtMost(input, maxBytes, truncate, deadlineMillis, clock)) {
                    is ReadResult.Bytes -> HttpResponse.Ok(r.bytes)
                    ReadResult.TooLarge -> HttpResponse.TooLarge
                    ReadResult.TimeBudget -> HttpResponse.Error(TIME_BUDGET)
                }
            }
        } catch (e: Exception) {
            // The watchdog's disconnect surfaces as a SocketException.
            return HttpResponse.Error(if (clock() >= deadlineMillis) TIME_BUDGET else e.javaClass.simpleName)
        } finally {
            kill.cancel(false)
            conn.disconnect()
        }
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L

        /** The platform's UA format without device model, OS version and build (T2). */
        const val USER_AGENT = "Dalvik/2.1.0 (Linux; U; Android)"
    }
}
