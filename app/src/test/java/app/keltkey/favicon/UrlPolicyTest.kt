package app.keltkey.favicon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI

/** The hop policy and URL resolution (favicon-display-name D11, T9, design §6.2). */
class UrlPolicyTest {

    private fun allowed(s: String) = UrlPolicy.allowed(URI(s))
    private fun resolve(base: String, ref: String) = UrlPolicy.resolve(URI(base), ref)?.toString()

    // --- allowed

    @Test
    fun httpsToADnsHostIsAllowed() {
        assertTrue(allowed("https://github.com/favicon.ico"))
        assertTrue(allowed("HTTPS://img6.wsimg.com/x.ico"))
    }

    @Test
    fun otherSchemesAreRejected() {
        assertFalse(allowed("http://github.com/favicon.ico"))
        assertFalse(allowed("data:image/png;base64,AAAA"))
        assertFalse(allowed("ftp://example.com/favicon.ico"))
    }

    @Test
    fun userInfoIsRejected() {
        assertFalse(allowed("https://user:pw@example.com/favicon.ico"))
    }

    @Test
    fun ipLiteralsAndSingleLabelHostsAreRejected() {
        assertFalse(allowed("https://192.168.1.1/favicon.ico"))
        assertFalse(allowed("https://[::1]/favicon.ico"))
        assertFalse(allowed("https://localhost/favicon.ico"))
    }

    @Test
    fun port443IsAllowedAndEveryOtherPortIsRefused() {
        assertTrue(allowed("https://www.bahn.de:443/favicon.ico"))
        for (port in listOf(8443, 80, 444, 1)) assertFalse("$port", allowed("https://www.bahn.de:$port/favicon.ico"))
    }

    @Test
    fun anInvalidDnsHostIsRejected() {
        assertFalse(allowed("https://bad_host.example.com/favicon.ico"))
    }

    // --- resolve

    @Test
    fun aRelativePathResolvesAgainstAnEmptyBasePath() {
        assertEquals("https://a.com/x.png", resolve("https://a.com", "x.png"))
    }

    @Test
    fun aProtocolRelativeRefKeepsTheBaseScheme() {
        assertEquals("https://cdn.b.com/i.ico", resolve("https://a.com/dir/page", "//cdn.b.com/i.ico"))
    }

    @Test
    fun anAbsoluteRefReplacesTheBase() {
        assertEquals("https://other.com/i.png", resolve("https://a.com/dir/page", "https://other.com/i.png"))
    }

    @Test
    fun anAbsolutePathAndDotDotSegmentsResolve() {
        assertEquals("https://a.com/i.png", resolve("https://a.com/dir/page", "/i.png"))
        assertEquals("https://a.com/i.png", resolve("https://a.com/dir/sub/page", "../../i.png"))
        assertEquals("https://a.com/dir/i.png", resolve("https://a.com/dir/page", "i.png"))
    }

    @Test
    fun aQueryOnlyRefKeepsTheBasePath() {
        assertEquals("https://a.com/dir/page?q=1", resolve("https://a.com/dir/page", "?q=1"))
    }

    @Test
    fun theFragmentIsDropped() {
        assertEquals("https://a.com/i.png", resolve("https://a.com/", "/i.png#frag"))
    }

    @Test
    fun anUnparsableRefGivesNull() {
        assertNull(resolve("https://a.com/", "/my icon.png"))
        assertNull(resolve("https://a.com/", "/a|b.png"))
    }

    @Test
    fun theStartUrlsAreBuiltFromAHost() {
        assertEquals("https://bahn.de/favicon.ico", UrlPolicy.favicon("bahn.de").toString())
        assertEquals("https://webauthn.io/", UrlPolicy.root("webauthn.io").toString())
    }
}
