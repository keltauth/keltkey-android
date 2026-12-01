package app.keltkey.verification

import app.keltkey.authenticator.AuthenticatorException
import app.keltkey.authenticator.AuthenticatorException.Reason
import app.keltkey.authenticator.Refusal
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The app check over a fake source and an in-memory cache (app-check-on-use T2, §3.2). */
class AppCheckTest {

    private val cert = ByteArray(32) { it.toByte() }
    private val otherCert = ByteArray(32) { 7 }
    private val caller = AppListCache.entry("com.example.app", cert)!!
    private val second = AppListCache.entry("com.example.second", otherCert)!!

    private val storage = AppListCacheTest.MemoryAppListStorage()
    private val cache = AppListCache(storage)

    private fun check(source: AppListSource) = AppCheck(source, cache)

    @Test
    fun aListNamingTheCallerIsLinkedAndCachedInFull() = runBlocking {
        val outcome = check { setOf(caller, second) }.refresh("example.com", "com.example.app", cert)
        assertSame(AppCheckOutcome.Linked, outcome)
        assertEquals(setOf(caller, second), storage.lists["example.com"])
    }

    @Test
    fun aListWithoutTheCallerIsNotLinkedAndStillReplacesTheCache() = runBlocking {
        storage.lists["example.com"] = setOf(caller)
        val appCheck = check { setOf(second) }
        assertSame(AppCheckOutcome.NotLinked, appCheck.refresh("example.com", "com.example.app", cert))
        assertEquals(setOf(second), storage.lists["example.com"])
        assertFalse(appCheck.cachedAllows("example.com", "com.example.app", cert))
        // A second app of that list now passes from the cache.
        assertTrue(appCheck.cachedAllows("example.com", "com.example.second", otherCert))
    }

    @Test
    fun anUnavailableListLeavesTheCacheUnchanged() = runBlocking {
        storage.lists["example.com"] = setOf(caller)
        val error = AuthenticatorException(
            Reason.AssetLinksUnavailable, "unavailable", refusal = Refusal.AppListUnavailable("example.com"),
        )
        val outcome = check { throw error }.refresh("example.com", "com.example.app", cert)
        assertTrue(outcome is AppCheckOutcome.Unavailable)
        assertSame(error, (outcome as AppCheckOutcome.Unavailable).error)
        assertEquals(setOf(caller), storage.lists["example.com"])
    }

    @Test
    fun anEmptyListIsNotLinkedAndCachedEmpty() = runBlocking {
        assertSame(AppCheckOutcome.NotLinked, check { emptySet() }.refresh("example.com", "com.example.app", cert))
        assertEquals(emptySet<String>(), storage.lists["example.com"])
    }

    @Test
    fun appNotLinkedNamesPackageAndSite() {
        val e = appNotLinked("com.example.app", "example.com")
        assertEquals(Reason.CallerNotVerified, e.reason)
        val refusal = e.refusal as Refusal.AppNotLinked
        assertEquals("com.example.app", refusal.packageName)
        assertEquals("example.com", refusal.rpId)
    }
}
