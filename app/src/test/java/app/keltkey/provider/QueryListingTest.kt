package app.keltkey.provider

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The query-phase decision (global-addresses-and-unlisted-origins T5, T6; app-check-on-use M1, M2, T7, §4): every row
 * of [originCheck] and [queryListing].
 */
class QueryListingTest {

    private val booleans = listOf(false, true)

    @Test
    fun withoutAnOriginTheCallerIsANativeAppAndTheOriginIsNotRead() {
        var read = false
        assertSame(OriginCheck.NoOrigin, originCheck(false) { read = true; "https://a.example" })
        assertFalse(read)
    }

    @Test
    fun anOriginTheListAcceptsIsAListedBrowser() {
        val check = originCheck(true) { "https://a.example" }
        assertTrue(check is OriginCheck.Listed)
        assertEquals("https://a.example", (check as OriginCheck.Listed).origin)
    }

    @Test
    fun anOriginTheListRejectsIsAnUnlistedBrowser() {
        assertSame(OriginCheck.Unlisted, originCheck(true) { throw IllegalStateException("not on the list") })
    }

    @Test
    fun aListThatCannotBeReadOrANullOriginIsUnreadable() {
        assertSame(OriginCheck.Unreadable, originCheck(true) { throw IllegalArgumentException("bad list") })
        assertSame(OriginCheck.Unreadable, originCheck(true) { null })
    }

    @Test(expected = UnsupportedOperationException::class)
    fun anyOtherExceptionPropagates() {
        originCheck(true) { throw UnsupportedOperationException() }
    }

    @Test
    fun withoutCallingInfoNothingIsListedOrNotified() {
        for (oneSigner in booleans) for (cached in booleans) {
            assertEquals(Listing.NOTHING, queryListing(null, oneSigner, cached))
        }
    }

    @Test
    fun aBrowserWithAnUnreadableListGetsNothing() {
        for (oneSigner in booleans) for (cached in booleans) {
            assertEquals(Listing.NOTHING, queryListing(OriginCheck.Unreadable, oneSigner, cached))
        }
    }

    @Test
    fun aListedBrowserIsListedAsBeforeAlsoWithoutOneSigner() {
        for (oneSigner in booleans) for (cached in booleans) {
            assertEquals(Listing.LIST, queryListing(OriginCheck.Listed("https://a.example"), oneSigner, cached))
        }
    }

    @Test
    fun anOriginPopulatedCallerNotOnTheListGetsNoEntriesAndMayBeNotified() {
        for (oneSigner in booleans) for (cached in booleans) {
            assertEquals(Listing.NOTHING_NOTIFY_BROWSER_IF_HELD, queryListing(OriginCheck.Unlisted, oneSigner, cached))
        }
    }

    @Test
    fun aNativeCallerWithoutExactlyOneSignerGetsNothing() {
        for (cached in booleans) assertEquals(Listing.NOTHING, queryListing(OriginCheck.NoOrigin, false, cached))
    }

    @Test
    fun aNativeCallerTheCachedListNamesIsListed() {
        assertEquals(Listing.LIST, queryListing(OriginCheck.NoOrigin, true, true))
    }

    @Test
    fun anUnnamedNativeCallerGetsNothingAndMayBeNotified() {
        assertEquals(Listing.NOTHING_NOTIFY_IF_HELD, queryListing(OriginCheck.NoOrigin, true, false))
    }
}
