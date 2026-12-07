package app.keltkey.verification

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** The pending list per calling app, the post queue and "notifications on" (app-check-on-use M3, M12, T8, T9, §7.2). */
class AppCheckNotificationsTest {

    /** In memory, counting writes. Not synchronized: [AppCheckNotifications] locks around it. */
    private class MemoryStorage : NotificationStateStorage {
        val apps = linkedMapOf<String, PendingApp>()
        var writes = 0
        override fun packages(): Set<String> = apps.keys.toSet()
        override fun read(packageName: String): PendingApp? = apps[packageName]
        override fun write(app: PendingApp): Boolean {
            writes++
            apps[app.packageName] = app
            return true
        }
        override fun remove(packageName: String): Boolean = apps.remove(packageName) != null
    }

    private val storage = MemoryStorage()
    private var tokens = 0
    private val notifications = AppCheckNotifications(storage) { "token-${++tokens}" }
    private val cert = ByteArray(32) { it.toByte() }
    private val otherCert = ByteArray(32) { 9 }
    private val pkg = "com.example.prober"

    private fun record(rpId: String, packageName: String = pkg, certSha256: ByteArray = cert, now: Long = 1000L) =
        notifications.record(packageName, certSha256, rpId, now)

    @Test
    fun theFirstRequestStartsAListWithAFreshTokenAndRises() {
        val r = record("a.example")
        assertTrue(r.rose)
        assertNull(r.dropped)
        assertEquals(listOf("a.example"), r.app.sites)
        assertEquals("token-1", r.app.token)
        assertEquals((0 until 32).joinToString("") { "%02x".format(it) }, r.app.certSha256)
        assertFalse(r.app.more)
        assertEquals(r.app, notifications.pending(pkg))
    }

    @Test
    fun aRepeatForTheSameSiteChangesNothing() {
        val first = record("a.example", now = 1000L)
        val writes = storage.writes
        val repeat = record("a.example", now = 2000L)
        assertFalse(repeat.rose)
        assertEquals(first.app, repeat.app)
        assertEquals(writes, storage.writes)
    }

    @Test
    fun aSecondSiteRisesAndTheSitesKeepTheirOrder() {
        record("b.example")
        val r = record("a.example", now = 2000L)
        assertTrue(r.rose)
        assertEquals(listOf("b.example", "a.example"), r.app.sites)
        assertEquals("token-1", r.app.token)
        assertEquals(2000L, r.app.changedAt)
        record("b.example")
        assertEquals(listOf("b.example", "a.example"), notifications.pending(pkg)!!.sites)
    }

    @Test
    fun beyondSixtyFourSitesMoreIsSetOnceAndNothingElseIsStored() {
        for (i in 1..64) assertTrue(record("s$i.example").rose)
        val beyond = record("s65.example")
        assertTrue(beyond.rose)
        assertTrue(beyond.app.more)
        assertEquals(64, beyond.app.sites.size)
        val later = record("s66.example")
        assertFalse(later.rose)
        assertEquals(64, notifications.pending(pkg)!!.sites.size)
        assertFalse("s65.example" in notifications.pending(pkg)!!.sites)
    }

    @Test
    fun anotherCertificateStartsANewList() {
        record("a.example")
        record("b.example")
        val r = record("c.example", certSha256 = otherCert)
        assertTrue(r.rose)
        assertEquals(listOf("c.example"), r.app.sites)
        assertEquals("token-2", r.app.token)
        assertNull(notifications.pendingByToken("token-1"))
    }

    @Test
    fun pendingByTokenFindsAListOnlyByItsExactCurrentToken() {
        record("a.example")
        record("a.example", packageName = "com.example.other")
        assertEquals(pkg, notifications.pendingByToken("token-1")!!.packageName)
        assertEquals("com.example.other", notifications.pendingByToken("token-2")!!.packageName)
        assertNull(notifications.pendingByToken("token-3"))
        assertNull(notifications.pendingByToken("token-"))
        assertNull(notifications.pendingByToken(""))
    }

    @Test
    fun resolveRemovesOnlyTheGivenSitesAndKeepsTheToken() {
        record("a.example")
        record("b.example")
        record("c.example")
        val rest = notifications.resolve(pkg, "token-1", setOf("a.example", "c.example"), clearMore = false)
        assertEquals(listOf("b.example"), rest!!.sites)
        assertEquals("token-1", rest.token)
        assertEquals(rest, notifications.pendingByToken("token-1"))
    }

    @Test
    fun resolveClearsMoreOnlyWhenAsked() {
        for (i in 1..65) record("s$i.example")
        val kept = notifications.resolve(pkg, "token-1", setOf("s1.example"), clearMore = false)!!
        assertTrue(kept.more)
        val cleared = notifications.resolve(pkg, "token-1", setOf("s2.example"), clearMore = true)!!
        assertFalse(cleared.more)
        assertEquals(62, cleared.sites.size)
    }

    @Test
    fun resolveRemovesTheListWhenNoSiteIsLeft() {
        record("a.example")
        assertNull(notifications.resolve(pkg, "token-1", setOf("a.example"), clearMore = false))
        assertNull(notifications.pending(pkg))
        // Nothing is stored about the rejection: the next request starts at 1 with a new token.
        val again = record("a.example")
        assertTrue(again.rose)
        assertEquals(1, again.app.sites.size)
        assertEquals("token-2", again.app.token)
    }

    @Test
    fun resolveWithATokenThatNoLongerMatchesChangesNothing() {
        record("a.example")
        record("b.example", certSha256 = otherCert)         // a new list with token-2
        val before = notifications.pending(pkg)
        assertNull(notifications.resolve(pkg, "token-1", setOf("b.example"), clearMore = true))
        assertEquals(before, notifications.pending(pkg))
        assertNull(notifications.resolve("com.example.unknown", "token-2", setOf("b.example"), clearMore = true))
    }

    @Test
    fun aSiteRecordedAfterTheSnapshotStays() {
        record("a.example")
        val snapshot = notifications.pendingByToken("token-1")!!
        record("late.example")                                 // arrives while the dialog is open
        val rest = notifications.resolve(pkg, snapshot.token, snapshot.sites.toSet(), clearMore = snapshot.more)
        assertEquals(listOf("late.example"), rest!!.sites)
    }

    @Test
    fun beyondTwoHundredFiftySixAppsTheOldestChangeIsDropped() {
        for (i in 1..256) assertNull(record("a.example", packageName = "com.example.app$i", now = 1000L + i).dropped)
        notifications.record("com.example.app1", cert, "b.example", 5000L)      // app1 is now the newest
        val r = record("a.example", packageName = "com.example.app257", now = 6000L)
        assertEquals("com.example.app2", r.dropped)
        assertNull(notifications.pending("com.example.app2"))
        assertNotNull(notifications.pending("com.example.app1"))
        assertEquals(256, storage.apps.size)
    }

    @Test
    fun twoPackagesAreIndependent() {
        record("a.example")
        record("b.example", packageName = "com.example.other")
        record("c.example", packageName = "com.example.other")
        assertEquals(listOf("a.example"), notifications.pending(pkg)!!.sites)
        assertEquals(listOf("b.example", "c.example"), notifications.pending("com.example.other")!!.sites)
        assertNotEquals(notifications.pending(pkg)!!.token, notifications.pending("com.example.other")!!.token)
    }

    @Test
    fun parallelRecordsOfOnePackageAllCount() {
        val pool = Executors.newFixedThreadPool(8)
        val start = CountDownLatch(1)
        val rose = Collections.synchronizedList(mutableListOf<Boolean>())
        try {
            val futures = (1..8).map { i ->
                pool.submit {
                    start.await()
                    rose += record("site$i.example").rose
                }
            }
            start.countDown()
            futures.forEach { it.get(10, TimeUnit.SECONDS) }
        } finally {
            pool.shutdownNow()
        }
        assertEquals(List(8) { true }, rose.toList())
        assertEquals(8, notifications.pending(pkg)!!.sites.toSet().size)
        assertEquals(1, tokens)
    }

    @Test
    fun theTokenIsSixteenRandomBytesInBase64Url() {
        val a = randomToken()
        val b = randomToken()
        assertTrue(a, Regex("[A-Za-z0-9_-]{22}").matches(a))
        assertNotEquals(a, b)
    }

    @Test
    fun thePostQueueHoldsAPackageOnceMergesAndHandsOutTheOldestFirst() {
        val queue = PostQueue()
        queue.mark("a", alert = false, ifShown = true)
        queue.mark("b", alert = true, ifShown = false)
        queue.mark("a", alert = true, ifShown = false)
        queue.mark("a", alert = false, ifShown = true)
        assertEquals(QueuedPost("a", alert = true, ifShown = false), queue.take())
        assertEquals(QueuedPost("b", alert = true, ifShown = false), queue.take())
        assertNull(queue.take())
        queue.mark("c", alert = false, ifShown = true)
        queue.mark("c", alert = false, ifShown = true)
        assertEquals(QueuedPost("c", alert = false, ifShown = true), queue.take())
        assertNull(queue.take())
    }

    @Test
    fun everyRequestQueuesAnAlertingPostAlsoForARepeatAndAfterASwipe() {
        val queue = PostQueue()
        val alerting = QueuedPost(pkg, alert = true, ifShown = false)
        assertTrue(record("a.example").rose)
        queue.request(pkg)
        assertEquals(alerting, queue.take())
        // A repeat while the notification is shown: N stays, the post still alerts.
        assertFalse(record("a.example").rose)
        queue.request(pkg)
        assertEquals(alerting, queue.take())
        // After a swipe the list stays; the next request is posted although none is shown (ifShown = false), and alerts.
        assertFalse(record("a.example").rose)
        queue.request(pkg)
        assertEquals(alerting, queue.take())
        assertEquals(listOf("a.example"), notifications.pending(pkg)!!.sites)
        // A request merged with the silent update after the Check dialog still alerts and is posted.
        queue.mark(pkg, alert = false, ifShown = true)
        queue.request(pkg)
        assertEquals(alerting, queue.take())
        assertNull(queue.take())
    }

    // global-addresses-and-unlisted-origins T8: untrusted-browser posts.

    @Test
    fun twoBrowserPostsOfOnePackageStayTwoPostsInOrder() {
        val queue = PostQueue()
        queue.requestBrowser("b.browser")
        queue.requestBrowser("b.browser")
        queue.requestBrowser("c.browser")
        assertEquals("b.browser", queue.takeBrowser())
        assertEquals("b.browser", queue.takeBrowser())
        assertEquals("c.browser", queue.takeBrowser())
        assertNull(queue.takeBrowser())
    }

    @Test
    fun aBrowserPostWaitsWhileAPerAppPostWaits() {
        val queue = PostQueue()
        queue.requestBrowser("b.browser")
        queue.request(pkg)
        assertNull(queue.takeBrowser())
        assertEquals(QueuedPost(pkg, alert = true, ifShown = false), queue.take())
        assertEquals("b.browser", queue.takeBrowser())
        assertNull(queue.takeBrowser())
    }

    @Test
    fun aBrowserPostLeavesThePerAppPostsUnchanged() {
        val queue = PostQueue()
        queue.mark("a", alert = false, ifShown = true)
        queue.requestBrowser("a")
        queue.mark("b", alert = true, ifShown = false)
        assertEquals(QueuedPost("a", alert = false, ifShown = true), queue.take())
        assertEquals(QueuedPost("b", alert = true, ifShown = false), queue.take())
        assertNull(queue.take())
        assertEquals("a", queue.takeBrowser())
    }

    @Test
    fun notificationsAreOffWhenTheAppsNotificationsAreOffOrTheChannelIsBlocked() {
        assertTrue(notificationsOn(appEnabled = true, channelImportance = 3))
        assertFalse(notificationsOn(appEnabled = false, channelImportance = 3))
        assertFalse(notificationsOn(appEnabled = true, channelImportance = 0))
        assertFalse(notificationsOn(appEnabled = false, channelImportance = 0))
    }
}
