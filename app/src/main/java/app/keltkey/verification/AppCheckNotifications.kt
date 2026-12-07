package app.keltkey.verification

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale

/** One app's pending list. certSha256 is 64 lowercase hex; token is 16 random bytes, base64url without padding. */
data class PendingApp(
    val packageName: String,
    val certSha256: String,
    val token: String,
    /** Distinct rpIds in the order first asked, at most [AppCheckNotifications.MAX_SITES]. */
    val sites: List<String>,
    /** A further distinct rpId was asked for while [sites] was full. */
    val more: Boolean,
    /** Epoch ms of the last change. */
    val changedAt: Long,
)

/** The result of [AppCheckNotifications.record]: the list after the request, whether N rose, and a package the app cap dropped. */
data class Recorded(val app: PendingApp, val rose: Boolean, val dropped: String?)

/** Where the pending lists are kept (app-check-on-use T9). */
interface NotificationStateStorage {
    /** Packages with a stored list. */
    fun packages(): Set<String>

    /** null: none or unreadable. */
    fun read(packageName: String): PendingApp?

    fun write(app: PendingApp): Boolean

    fun remove(packageName: String): Boolean
}

/**
 * The pending list per calling app (app-check-on-use M3, M12, T9): the distinct sites an app asked for while the
 * sites' cached lists did not name it and KeltKey holds a passkey there. N is the number of sites; only a new site, a
 * new list or the first site beyond the cap makes N rise. Every public method is one read-modify-write under one lock,
 * because parallel queries and the Check dialog call it. Pure: no Android dependency and no logging.
 */
class AppCheckNotifications(
    private val storage: NotificationStateStorage,
    private val newToken: () -> String = ::randomToken,
) {
    private val lock = Any()

    /** Adds [rpId] to the list of [packageName]; a list for another certificate is replaced by a new one. */
    fun record(packageName: String, certSha256: ByteArray, rpId: String, now: Long): Recorded = synchronized(lock) {
        val cur = storage.read(packageName)
        val cert = hex(certSha256)
        val app: PendingApp
        val rose: Boolean
        when {
            cur == null || cur.certSha256 != cert -> {
                app = PendingApp(packageName, cert, newToken(), listOf(rpId), more = false, changedAt = now)
                rose = true
            }
            rpId in cur.sites -> {
                app = cur
                rose = false
            }
            cur.sites.size < MAX_SITES -> {
                app = cur.copy(sites = cur.sites + rpId, changedAt = now)
                rose = true
            }
            !cur.more -> {
                app = cur.copy(more = true, changedAt = now)
                rose = true
            }
            else -> {
                app = cur
                rose = false
            }
        }
        if (rose) storage.write(app)
        val dropped = if (storage.packages().size > MAX_APPS) dropOldest(except = packageName) else null
        Recorded(app, rose, dropped)
    }

    fun pending(packageName: String): PendingApp? = synchronized(lock) { storage.read(packageName) }

    /** The list whose token is [token] (compared in constant time), or null. */
    fun pendingByToken(token: String): PendingApp? = synchronized(lock) {
        val given = token.toByteArray(Charsets.UTF_8)
        storage.packages().firstNotNullOfOrNull { pkg ->
            storage.read(pkg)?.takeIf { MessageDigest.isEqual(it.token.toByteArray(Charsets.UTF_8), given) }
        }
    }

    /**
     * Removes [sites] from the list of [packageName] and clears `more` if [clearMore], only while the list still has
     * [token]; sites recorded after the dialog's snapshot stay (M12). Returns the rest, or null when nothing is left
     * or nothing matched.
     */
    fun resolve(packageName: String, token: String, sites: Set<String>, clearMore: Boolean): PendingApp? = synchronized(lock) {
        val cur = storage.read(packageName) ?: return@synchronized null
        if (!MessageDigest.isEqual(cur.token.toByteArray(Charsets.UTF_8), token.toByteArray(Charsets.UTF_8))) {
            return@synchronized null
        }
        val rest = cur.copy(sites = cur.sites.filter { it !in sites }, more = cur.more && !clearMore)
        if (rest.sites.isEmpty()) {
            storage.remove(packageName)
            null
        } else {
            storage.write(rest)
            rest
        }
    }

    private fun dropOldest(except: String): String? {
        val oldest = storage.packages().filter { it != except }
            .map { pkg -> pkg to (storage.read(pkg)?.changedAt ?: Long.MIN_VALUE) } // an unreadable list goes first
            .minByOrNull { it.second }?.first ?: return null
        storage.remove(oldest)
        return oldest
    }

    companion object {
        const val MAX_SITES = 64
        const val MAX_APPS = 256
    }
}

/** 16 SecureRandom bytes, base64url without padding (app-check-on-use T8). */
fun randomToken(): String {
    val bytes = ByteArray(16).also(SecureRandom()::nextBytes)
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
}

private fun hex(bytes: ByteArray): String =
    bytes.joinToString("") { String.format(Locale.ROOT, "%02x", it.toInt() and 0xFF) }

/**
 * Packages waiting for a post, merged per package (alert OR-ed, ifShown AND-ed), and a FIFO of untrusted-browser
 * posts, one per request and never merged (global-addresses-and-unlisted-origins T8). A browser post is handed out
 * only while no per-app post waits. Not synchronized: the notifier locks it.
 */
class PostQueue {
    private val waiting = LinkedHashMap<String, QueuedPost>()
    private val browsers = ArrayDeque<String>()

    /**
     * An app's request reached the notification logic (M3): its post alerts whether or not N rose, and it is posted
     * also when no notification is shown, so a swiped-away one comes back with an alert.
     */
    fun request(packageName: String) = mark(packageName, alert = true, ifShown = false)

    fun mark(packageName: String, alert: Boolean, ifShown: Boolean) {
        val cur = waiting[packageName]
        waiting[packageName] = if (cur == null) {
            QueuedPost(packageName, alert, ifShown)
        } else {
            QueuedPost(packageName, cur.alert || alert, cur.ifShown && ifShown)
        }
    }

    /** The oldest waiting package, removed; null if none. */
    fun take(): QueuedPost? {
        val first = waiting.keys.firstOrNull() ?: return null
        return waiting.remove(first)
    }

    /** An unlisted browser's request (M8): one post per request, never merged. */
    fun requestBrowser(packageName: String) {
        browsers.addLast(packageName)
    }

    /** The oldest browser post, removed, while no per-app post waits; null otherwise. */
    fun takeBrowser(): String? = if (waiting.isNotEmpty()) null else browsers.removeFirstOrNull()
}

data class QueuedPost(val packageName: String, val alert: Boolean, val ifShown: Boolean)

/** "Notifications on" (app-check-on-use T8): the app's notifications are enabled and the channel is not blocked (0 is `IMPORTANCE_NONE`). */
fun notificationsOn(appEnabled: Boolean, channelImportance: Int?): Boolean = appEnabled && channelImportance != 0
