package app.keltkey.favicon

import java.net.URI
import java.net.URISyntaxException

/** The HTTPS and host rules for every favicon hop (favicon-display-name D11, T9), and URL resolution. */
internal object UrlPolicy {

    /**
     * https, no user-info, a host with a dot, no IPv4/IPv6 literal. Applied to EVERY hop. Port 443 only,
     * explicit or implied (favicon-display-name D11, T9).
     */
    fun allowed(uri: URI): Boolean {
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (uri.port != -1 && uri.port != 443) return false
        if (uri.rawUserInfo != null) return false
        val host = uri.host ?: return false // null for hosts that are not valid DNS names
        if (host.contains(':') || host.startsWith('[')) return false // IPv6 literal
        if (!host.contains('.')) return false
        val labels = host.split('.').filter { it.isNotEmpty() }
        return labels.any { label -> !label.all { it in '0'..'9' } } // not an IPv4 literal (as RpIdValidator)
    }

    /**
     * java.net.URI resolution (RFC 2396) with two RFC 3986 corrections (an empty base path is `/`, a
     * query-only ref keeps the base path), fragment dropped. Null if [ref] or the result cannot be parsed.
     */
    fun resolve(base: URI, ref: String): URI? = try {
        val b = if (base.rawPath.isNullOrEmpty() && base.rawAuthority != null) {
            URI("${base.scheme}://${base.rawAuthority}/" + (base.rawQuery?.let { "?$it" } ?: ""))
        } else {
            base
        }
        val resolved = if (ref.startsWith("?")) {
            URI("${b.scheme}://${b.rawAuthority}${b.rawPath}$ref")
        } else {
            b.resolve(URI(ref))
        }
        if (resolved.rawFragment == null) resolved else URI(resolved.toString().substringBefore('#'))
    } catch (e: URISyntaxException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    fun favicon(host: String): URI = URI("https", host, "/favicon.ico", null)

    fun root(host: String): URI = URI("https", host, "/", null)
}
