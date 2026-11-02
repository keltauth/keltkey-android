package net.keltsch.keltkey.favicon

import net.keltsch.keltkey.data.registrableDomain
import java.net.URI

enum class Source { FAVICON_ICO, HTML_LINK, REGISTRABLE_ICO, IMAGE_URL }

/** One failed try. Hosts only, never paths or queries (they may carry nonces). */
class Attempt(val source: Source, val host: String, val reason: String)

sealed interface FaviconOutcome {
    class Found(val icon: DecodedIcon, val source: Source) : FaviconOutcome

    class NotFound(val attempts: List<Attempt>) : FaviconOutcome
}

/**
 * The favicon source order, redirect loop, caps and time budget (favicon-display-name D10–D12, T16,
 * design §6.4, §6.5). Thread-safe: holds no mutable state; every call gets its own [Run] (T19).
 */
class FaviconFetcher(
    private val http: HttpsGetter,
    private val decoder: IconDecoder,
    private val clock: () -> Long = monotonicMillis,
) {
    /** Blocking. Never throws for network or content reasons. */
    fun fetch(rpId: String): FaviconOutcome = Run(clock() + BUDGET_MS).fetch(rpId)

    /**
     * One picture at [url], the `image` address of a TOTP code (totp-codes M48): the same URL rules,
     * redirect loop, time budget and decoder as a favicon, with a larger byte cap. Blocking; never throws
     * for network or content reasons.
     */
    fun fetchImage(url: URI): FaviconOutcome {
        val run = Run(clock() + BUDGET_MS)
        return run.tryIcon(Source.IMAGE_URL, url, IMAGE_MAX)?.let { FaviconOutcome.Found(it, Source.IMAGE_URL) }
            ?: FaviconOutcome.NotFound(run.attempts.toList())
    }

    private sealed interface Fetched {
        /** [url] is the final URL after redirects: the base for links. */
        class Body(val bytes: ByteArray, val url: URI) : Fetched

        class Failed(val reason: String) : Fetched
    }

    /** One fetch's state. Created per call, never stored, never shared. */
    private inner class Run(val deadline: Long) {
        /** Start URLs of tryIcon calls only (not redirect hops, not the HTML root). */
        val tried = HashSet<String>()
        val attempts = ArrayList<Attempt>()

        fun fetch(rpId: String): FaviconOutcome {
            tryIcon(Source.FAVICON_ICO, UrlPolicy.favicon(rpId))?.let { return FaviconOutcome.Found(it, Source.FAVICON_ICO) }

            when (val page = follow(UrlPolicy.root(rpId), HTML_MAX, truncate = true)) {
                is Fetched.Body -> {
                    val links = IconLinks.extract(String(page.bytes, Charsets.UTF_8), page.url)
                        .filter { it.toString() !in tried }
                        .take(MAX_LINK_CANDIDATES)
                    if (links.isEmpty()) attempts += Attempt(Source.HTML_LINK, page.url.host.orEmpty(), "no icon link")
                    for (link in links) {
                        tryIcon(Source.HTML_LINK, link)?.let { return FaviconOutcome.Found(it, Source.HTML_LINK) }
                    }
                }
                is Fetched.Failed -> attempts += Attempt(Source.HTML_LINK, rpId, page.reason)
            }

            val reg = registrableDomain(rpId)
            if (reg != rpId) {
                tryIcon(Source.REGISTRABLE_ICO, UrlPolicy.favicon(reg))?.let { return FaviconOutcome.Found(it, Source.REGISTRABLE_ICO) }
            }
            return FaviconOutcome.NotFound(attempts.toList())
        }

        fun tryIcon(source: Source, url: URI, maxBytes: Int = ICON_MAX): DecodedIcon? {
            val host = url.host.orEmpty()
            if (!tried.add(url.toString())) {
                attempts += Attempt(source, host, "already tried")
                return null
            }
            return when (val r = follow(url, maxBytes, truncate = false)) {
                is Fetched.Body -> decoder.decode(r.bytes).also { if (it == null) attempts += Attempt(source, host, "undecodable") }
                is Fetched.Failed -> {
                    attempts += Attempt(source, host, r.reason)
                    null
                }
            }
        }

        fun follow(start: URI, maxBytes: Int, truncate: Boolean): Fetched {
            var url = start
            var redirects = 0
            while (true) {
                if (!UrlPolicy.allowed(url)) {
                    return Fetched.Failed(if (url.scheme.equals("https", true)) "not allowed" else "not https")
                }
                if (clock() >= deadline) return Fetched.Failed("time budget")
                when (val r = http.get(url, maxBytes, truncate, deadline)) {
                    is HttpResponse.Ok -> return Fetched.Body(r.body, url)
                    is HttpResponse.Redirect -> {
                        if (redirects == MAX_REDIRECTS) return Fetched.Failed("too many redirects")
                        url = r.location?.trim()?.takeIf { it.isNotEmpty() }?.let { UrlPolicy.resolve(url, it) }
                            ?: return Fetched.Failed("bad Location")
                        redirects++
                    }
                    is HttpResponse.Status -> return Fetched.Failed("HTTP ${r.code}")
                    HttpResponse.TooLarge -> return Fetched.Failed("too large")
                    is HttpResponse.Error -> return Fetched.Failed(r.kind)
                }
            }
        }
    }

    companion object {
        const val BUDGET_MS = 30_000L
        const val MAX_REDIRECTS = 5
        const val HTML_MAX = 64 * 1024
        const val ICON_MAX = 32 * 1024
        const val IMAGE_MAX = 256 * 1024
        const val MAX_LINK_CANDIDATES = 3
    }
}
