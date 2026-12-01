package app.keltkey.verification

import app.keltkey.authenticator.AuthenticatorException
import app.keltkey.authenticator.AuthenticatorException.Reason
import app.keltkey.authenticator.Refusal

/** Where a site's app list comes from (app-check-on-use T2). */
fun interface AppListSource {
    /** The site's app-list entries. @throws AuthenticatorException AssetLinksUnavailable with AppListUnavailable. */
    suspend fun appEntries(rpId: String): Set<String>
}

/**
 * The app check (app-check-on-use T2): [cachedAllows] reads only the cache (the query phase, M1); [refresh]
 * downloads the site's current list, replaces the cache for the rpId and checks the app against the new list (M4,
 * M6). The only writer of [AppListCache]. No Android dependency and no logging; a cancellation passes through.
 */
class AppCheck(private val source: AppListSource, private val cache: AppListCache) {
    fun cachedAllows(rpId: String, packageName: String, certSha256: ByteArray): Boolean =
        cache.contains(rpId, packageName, certSha256)

    suspend fun refresh(rpId: String, packageName: String, certSha256: ByteArray): AppCheckOutcome {
        val entries = try {
            source.appEntries(rpId)
        } catch (e: AuthenticatorException) {
            return AppCheckOutcome.Unavailable(e)
        }
        cache.put(rpId, entries) // a failed write is logged by the storage; the outcome stands
        return if (AppListCache.entry(packageName, certSha256) in entries) AppCheckOutcome.Linked else AppCheckOutcome.NotLinked
    }
}

/** The result of [AppCheck.refresh]. */
sealed interface AppCheckOutcome {
    data object Linked : AppCheckOutcome
    data object NotLinked : AppCheckOutcome

    /** The list could not be downloaded; [error] is AssetLinksUnavailable with [Refusal.AppListUnavailable]. */
    class Unavailable(val error: AuthenticatorException) : AppCheckOutcome
}

/** CallerNotVerified with [Refusal.AppNotLinked]: the text "could not verify that the app … belongs to …". */
fun appNotLinked(packageName: String, rpId: String): AuthenticatorException =
    AuthenticatorException(
        Reason.CallerNotVerified, "app not linked to rpId", refusal = Refusal.AppNotLinked(packageName, rpId),
    )
