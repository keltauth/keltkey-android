package app.keltkey.favicon

import java.net.URI

/** The one clock of the favicon pipeline: monotonic milliseconds. Deadlines are values of this clock. */
internal val monotonicMillis: () -> Long = { System.nanoTime() / 1_000_000 }

/** One HTTPS GET, no redirect following. Blocking; called on Dispatchers.IO. Must be thread-safe. */
fun interface HttpsGetter {
    /**
     * [truncate]: true → return at most the first [maxBytes]; false → a larger body is [HttpResponse.TooLarge].
     * [deadlineMillis]: absolute, in [monotonicMillis]. Past it the request is abandoned with
     * HttpResponse.Error(TIME_BUDGET) (T16).
     */
    fun get(url: URI, maxBytes: Int, truncate: Boolean, deadlineMillis: Long): HttpResponse
}

const val TIME_BUDGET = "TimeBudget"

/** A host name that resolves to at least one address [app.keltkey.net.CheckingDns] refuses; no connection was made (T9). */
const val PRIVATE_ADDRESS = "PrivateAddress"

sealed interface HttpResponse {
    class Ok(val body: ByteArray) : HttpResponse

    /** 301, 302, 303, 307, 308. */
    class Redirect(val location: String?) : HttpResponse

    /** Every other non-200 status; the body is not read. */
    class Status(val code: Int) : HttpResponse

    data object TooLarge : HttpResponse

    /** [TIME_BUDGET], [PRIVATE_ADDRESS], or the exception's simple name, e.g. "UnknownHostException". */
    class Error(val kind: String) : HttpResponse
}
