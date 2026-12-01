package app.keltkey.provider

import org.junit.Assert.assertEquals
import org.junit.Test

/** The query-phase decision (app-check-on-use M1, M2, T7, §4): every row of [queryListing]. */
class QueryListingTest {

    private val booleans = listOf(false, true)

    @Test
    fun withoutCallingInfoNothingIsListedOrNotified() {
        for (origin in booleans) for (oneSigner in booleans) for (cached in booleans) {
            assertEquals(Listing.NOTHING, queryListing(false, origin, oneSigner, cached))
        }
    }

    @Test
    fun aPopulatedOriginIsListedAsBeforeAlsoWithoutOneSigner() {
        for (oneSigner in booleans) for (cached in booleans) {
            assertEquals(Listing.LIST, queryListing(true, true, oneSigner, cached))
        }
    }

    @Test
    fun aNativeCallerWithoutExactlyOneSignerGetsNothing() {
        for (cached in booleans) assertEquals(Listing.NOTHING, queryListing(true, false, false, cached))
    }

    @Test
    fun aNativeCallerTheCachedListNamesIsListed() {
        assertEquals(Listing.LIST, queryListing(true, false, true, true))
    }

    @Test
    fun anUnnamedNativeCallerGetsNothingAndMayBeNotified() {
        assertEquals(Listing.NOTHING_NOTIFY_IF_HELD, queryListing(true, false, true, false))
    }
}
