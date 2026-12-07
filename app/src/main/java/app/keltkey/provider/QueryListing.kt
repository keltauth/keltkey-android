package app.keltkey.provider

/** What the query phase does for one option (app-check-on-use M1, M2, T7). */
enum class Listing {
    /** Read the rows and list them as before. */
    LIST,

    /** No entry and no notification. */
    NOTHING,

    /** No entry; after the answer, the notifier adds the site to the app's pending list if KeltKey holds a passkey. */
    NOTHING_NOTIFY_IF_HELD,

    /** No entry; after the answer, the notifier posts the untrusted-browser notification if KeltKey holds a passkey. */
    NOTHING_NOTIFY_BROWSER_IF_HELD,
}

/** The query phase's view of a caller's origin (global-addresses-and-unlisted-origins T5). */
sealed interface OriginCheck {
    /** No origin populated: a native app. */
    data object NoOrigin : OriginCheck

    /** A browser on the trusted-browser list; [origin] is what Android reported. */
    class Listed(val origin: String) : OriginCheck

    /** A browser not on the list (M7). */
    data object Unlisted : OriginCheck

    /** An origin is populated, and the list cannot be read (T7). */
    data object Unreadable : OriginCheck
}

/**
 * Whether a caller is a native app, a listed browser, an unlisted browser or a browser whose list cannot be read
 * (T5). [origin] wraps `CallingAppInfo.getOrigin(list)` and is called only when [originPopulated]; it throws
 * `IllegalStateException` for a caller not on the list and `IllegalArgumentException` for a list it cannot read.
 * Any other exception propagates.
 */
fun originCheck(originPopulated: Boolean, origin: () -> String?): OriginCheck {
    if (!originPopulated) return OriginCheck.NoOrigin
    return try {
        origin()?.let(OriginCheck::Listed) ?: OriginCheck.Unreadable
    } catch (e: IllegalStateException) {
        OriginCheck.Unlisted
    } catch (e: IllegalArgumentException) {
        OriginCheck.Unreadable
    }
}

/**
 * The query-phase decision (T6; app-check-on-use T7 for native callers): a listed browser is listed as before; an
 * unlisted browser gets nothing and, after the answer, the untrusted-browser notification if KeltKey holds a passkey
 * (M7, M8); a browser whose list cannot be read and a request without `CallingAppInfo` get nothing; a native caller
 * is listed only when it has exactly one signer and the site's cached app list names it.
 * [origin] is null without `CallingAppInfo`.
 */
fun queryListing(origin: OriginCheck?, oneSigner: Boolean, cachedAllows: Boolean): Listing = when (origin) {
    null -> Listing.NOTHING                                   // no CallingAppInfo
    is OriginCheck.Listed -> Listing.LIST                     // a listed browser: unchanged
    OriginCheck.Unlisted -> Listing.NOTHING_NOTIFY_BROWSER_IF_HELD
    OriginCheck.Unreadable -> Listing.NOTHING                 // T7
    OriginCheck.NoOrigin -> when {                            // a native app: unchanged
        !oneSigner -> Listing.NOTHING                         // could never be verified
        cachedAllows -> Listing.LIST
        else -> Listing.NOTHING_NOTIFY_IF_HELD
    }
}
