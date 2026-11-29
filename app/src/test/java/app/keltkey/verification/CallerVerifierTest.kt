package app.keltkey.verification

import app.keltkey.authenticator.AuthenticatorException
import app.keltkey.authenticator.AuthenticatorException.Reason
import app.keltkey.authenticator.Refusal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The caller's binding to the rpId (design §9) on the bundled Public Suffix List: a browser may use a public
 * suffix only as its own host, a native app never; the existing origin rules are unchanged.
 */
class CallerVerifierTest {

    private fun browser(origin: String, rpId: String?) = checkBrowserOrigin(origin, rpId, bundledPublicSuffixes)

    private fun refusedBrowser(origin: String, rpId: String?): AuthenticatorException =
        assertThrows(AuthenticatorException::class.java) { browser(origin, rpId) }

    private fun assertOutsideSite(e: AuthenticatorException, host: String, rpId: String) {
        assertEquals(Reason.OriginMismatch, e.reason)
        val refusal = e.refusal as? Refusal.OriginOutsideSite ?: throw AssertionError("refusal is ${e.refusal}")
        assertEquals(host, refusal.host)
        assertEquals(rpId, refusal.rpId)
    }

    @Test
    fun `a website below a public suffix may not use the suffix`() {
        assertOutsideSite(refusedBrowser("https://evil.github.io", "github.io"), "evil.github.io", "github.io")
        assertOutsideSite(refusedBrowser("https://shop.example.co.uk", "co.uk"), "shop.example.co.uk", "co.uk")
        assertOutsideSite(refusedBrowser("https://a.blogspot.com", "blogspot.com"), "a.blogspot.com", "blogspot.com")
        assertOutsideSite(refusedBrowser("https://a.c.kobe.jp", "c.kobe.jp"), "a.c.kobe.jp", "c.kobe.jp") // wildcard *.kobe.jp
    }

    @Test
    fun `a website may use its own host even if it is a public suffix`() {
        assertEquals(BrowserOrigin("https://github.io", "github.io"), browser("https://github.io", "github.io"))
        assertEquals(BrowserOrigin("https://github.io", "github.io"), browser("https://github.io", null))
    }

    @Test
    fun `a website may use a registrable parent`() {
        assertEquals(BrowserOrigin("https://login.example.com", "example.com"), browser("https://login.example.com", "example.com"))
        assertEquals(BrowserOrigin("https://login.example.com", "login.example.com"), browser("https://login.example.com", null))
        assertEquals(BrowserOrigin("https://evil.github.io", "evil.github.io"), browser("https://evil.github.io", "evil.github.io"))
        assertEquals(BrowserOrigin("https://a.www.ck", "www.ck"), browser("https://a.www.ck", "www.ck")) // exception !www.ck
    }

    @Test
    fun `the existing origin rules are unchanged`() {
        assertOutsideSite(refusedBrowser("https://evil.example.net", "example.com"), "evil.example.net", "example.com")
        assertOutsideSite(refusedBrowser("https://badexample.com", "example.com"), "badexample.com", "example.com")
        val http = refusedBrowser("http://login.example.com", "example.com")
        assertEquals(Reason.OriginMismatch, http.reason)
        assertNull(http.refusal)
        assertEquals(Reason.OriginMismatch, refusedBrowser("https://exa mple.com", null).reason)
        assertEquals("https://login.example.com", browser("https://Login.Example.com:443", "example.com").origin)
        assertEquals("https://login.example.com:8443", browser("https://login.example.com:8443", "example.com").origin)
    }

    @Test
    fun `a native app may not use a public suffix`() {
        for (rpId in listOf("github.io", "co.uk", "blogspot.com", "test.ck")) {
            val e = assertThrows(AuthenticatorException::class.java) { checkNativeRpId(rpId, bundledPublicSuffixes) }
            assertEquals(rpId, Reason.InvalidRequest, e.reason)
        }
        assertEquals("example.com", checkNativeRpId("example.com", bundledPublicSuffixes))
        assertEquals("evil.github.io", checkNativeRpId("evil.github.io", bundledPublicSuffixes))
        val missing = assertThrows(AuthenticatorException::class.java) { checkNativeRpId(null, bundledPublicSuffixes) }
        assertEquals(Reason.InvalidRequest, missing.reason)
    }

    @Test
    fun `the query phase applies the same rule`() {
        assertTrue(isRpIdAllowed("github.io", "github.io", bundledPublicSuffixes))
        assertFalse(isRpIdAllowed("github.io", "evil.github.io", bundledPublicSuffixes))
        assertFalse(isRpIdAllowed("github.io", null, bundledPublicSuffixes))
        assertTrue(isRpIdAllowed("example.com", null, bundledPublicSuffixes))
        assertTrue(isRpIdAllowed("example.com", "login.example.com", bundledPublicSuffixes))
    }
}
