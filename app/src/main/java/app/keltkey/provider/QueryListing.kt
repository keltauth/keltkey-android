package app.keltkey.provider

/** What the query phase does for one option (app-check-on-use M1, M2, T7). */
enum class Listing {
    /** Read the rows and list them as before. */
    LIST,

    /** No entry and no notification. */
    NOTHING,

    /** No entry; after the answer, the notifier adds the site to the app's pending list if KeltKey holds a passkey. */
    NOTHING_NOTIFY_IF_HELD,
}

/**
 * The query-phase decision (app-check-on-use T7): a caller with a populated origin is listed as before (the browser
 * path); a native caller only when it has exactly one signer and the site's cached app list names it.
 */
fun queryListing(hasCallingInfo: Boolean, originPopulated: Boolean, oneSigner: Boolean, cachedAllows: Boolean): Listing = when {
    !hasCallingInfo -> Listing.NOTHING
    originPopulated -> Listing.LIST              // a browser path: unchanged
    !oneSigner -> Listing.NOTHING                // could never be verified
    cachedAllows -> Listing.LIST
    else -> Listing.NOTHING_NOTIFY_IF_HELD
}
