package app.keltkey.ui.codes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The opt-in icon offer after a save (totp-codes M48). */
class IconOfferTest {

    @Test
    fun anImageOffersItsHostAndTheRegistrableDomain() {
        val o = iconOffer("id", "https://images.example.com/logo.png", "Example", domain = null)!!
        assertEquals("https://images.example.com/logo.png", o.imageUrl)
        assertEquals("images.example.com", o.iconHost)
        assertEquals("example.com", o.domain)
    }

    @Test
    fun anImageOnACountryCodeSecondLevelKeepsThreeLabels() {
        assertEquals("example.co.uk", iconOffer("id", "https://cdn.example.co.uk/a.png", "", null)!!.domain)
    }

    @Test
    fun anImageWinsOverADomainLikeIssuer() {
        val o = iconOffer("id", "https://img.cdn.net/a.png", "github.com", null)!!
        assertEquals("img.cdn.net", o.iconHost)
        assertEquals("cdn.net", o.domain)
    }

    @Test
    fun aCodeWithADomainGetsNoDomainOffer() {
        assertNull(iconOffer("id", "https://images.example.com/a.png", "", domain = "gitlab.com")!!.domain)
        assertNull(iconOffer("id", null, "github.com", domain = "gitlab.com"))
    }

    @Test
    fun aDomainLikeIssuerIsTheFallback() {
        val o = iconOffer("id", null, "GitHub.com", null)!!
        assertNull(o.imageUrl)
        assertEquals("github.com", o.iconHost)
        assertEquals("github.com", o.domain)
    }

    @Test
    fun aPlainIssuerOffersNothing() {
        assertNull(iconOffer("id", null, "GitHub", null))
        assertNull(iconOffer("id", null, "", null))
        assertNull(iconOffer("id", null, "My Bank", null))
    }

    @Test
    fun theActionButtonOfCodeSavedFollowsTheTicks() {
        // network-on-request M15, T21.
        assertEquals(AfterSaveAction.APPLY_DISABLED, afterSaveAction(download = false, setDomain = false))
        assertEquals(AfterSaveAction.APPLY, afterSaveAction(download = false, setDomain = true))
        assertEquals(AfterSaveAction.DOWNLOAD, afterSaveAction(download = true, setDomain = false))
        assertEquals(AfterSaveAction.DOWNLOAD, afterSaveAction(download = true, setDomain = true))
    }
}
