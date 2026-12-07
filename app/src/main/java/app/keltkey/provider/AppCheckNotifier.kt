package app.keltkey.provider

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import app.keltkey.R
import app.keltkey.data.CredentialRepository
import app.keltkey.data.inTrash
import app.keltkey.keystore.HardwareKeyStore
import app.keltkey.ui.MainActivity
import app.keltkey.verification.AppCheckNotifications
import app.keltkey.verification.QueuedPost
import app.keltkey.verification.PostQueue
import app.keltkey.verification.notificationsOn
import java.util.UUID

/**
 * One notification per calling app on the channel `app_checks` (app-check-on-use M2, M3, T8): *‹App› wants to use
 * passkeys for N sites.* with the action *Check*, which opens the Check dialog through an immutable intent that carries
 * only the random token of the app's pending list. Every post for an app's request alerts, also when N did not rise
 * or the notification was swiped away; only the update after the Check dialog is silent. While
 * notifications are off nothing is counted, recorded or posted. Every post goes through one poster coroutine on
 * [scope], 250 ms apart, so Android's limit on notification updates never drops the post with the current N.
 * The app's label is shown only, never logged.
 *
 * A second kind of post on the same channel (global-addresses-and-unlisted-origins M8, T8): the untrusted-browser
 * notification, with the text of `error_untrusted_browser`, for a browser not on the trusted-browser list whose
 * request KeltKey holds a usable passkey for. One per request, never merged, posted after every waiting per-app post;
 * it has no button and a tap only dismisses it.
 */
class AppCheckNotifier(
    private val context: Context,
    private val notifications: AppCheckNotifications,
    private val repository: CredentialRepository,
    private val keyStore: HardwareKeyStore,
    private val scope: CoroutineScope,
) {
    /** A site an unnamed native caller asked for, with the request's `allowCredentials` (§4). */
    data class UnnamedRequest(val rpId: String, val allowCredentialIds: Set<String>)

    private val queueLock = Any()
    private val queue = PostQueue()
    private val wake = Channel<Unit>(Channel.CONFLATED)

    init {
        scope.launch { poster() }
    }

    /**
     * Notifications on: `POST_NOTIFICATIONS` granted, the app's notifications enabled and the channel not blocked.
     * Read by the poster, the badge, the Settings status row and the notifications step.
     */
    fun isOn(): Boolean {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        val nm = NotificationManagerCompat.from(context)
        return granted && notificationsOn(nm.areNotificationsEnabled(), nm.getNotificationChannel(CHANNEL_ID)?.importance)
    }

    /**
     * After the query's empty answer was sent (§4, §7.1): adds each site with a passkey the request could use to the
     * app's pending list and queues the app's notification. Returns at once while notifications are off.
     */
    fun afterUnnamedQuery(packageName: String, certSha256: ByteArray, requests: List<UnnamedRequest>) {
        scope.launch {
            try {
                // Nothing counted or recorded while off (M3); the red dot on the Settings tab shows it.
                if (!isOn()) return@launch
                var any = false
                for (request in requests) {
                    if (!holdsUsablePasskey(request)) continue
                    any = true
                    val recorded = notifications.record(packageName, certSha256, request.rpId, System.currentTimeMillis())
                    recorded.dropped?.let { mark(it, alert = false, ifShown = true) } // the 256-app cap
                }
                if (any) {
                    synchronized(queueLock) { queue.request(packageName) }
                    wake.trySend(Unit)
                }
            } catch (e: Exception) {
                Log.w(TAG, "AppCheck: notification failed", e)
            }
        }
    }

    /**
     * After the query's empty answer to a browser not on the trusted-browser list was sent (M8, T8): queues one
     * untrusted-browser post if KeltKey holds a passkey any of [requests] could use. Returns at once while
     * notifications are off; touches no pending list.
     */
    fun afterUntrustedBrowserQuery(packageName: String, requests: List<UnnamedRequest>) {
        scope.launch {
            try {
                if (!isOn()) return@launch
                if (requests.none { holdsUsablePasskey(it) }) return@launch
                synchronized(queueLock) { queue.requestBrowser(packageName) }
                wake.trySend(Unit)
            } catch (e: Exception) {
                Log.w(TAG, "AppCheck: notification failed", e)
            }
        }
    }

    /** The rows the listing would show: not in the trash, Keystore key present, within `allowCredentials`. */
    private suspend fun holdsUsablePasskey(request: UnnamedRequest): Boolean =
        repository.findByRpId(request.rpId)
            .filter { !it.inTrash }
            .filter { keyStore.containsAlias(it.keystoreAlias) }
            .any { request.allowCredentialIds.isEmpty() || it.credentialId in request.allowCredentialIds }

    /** Queues a post of [packageName]'s notification from the state stored when the poster reaches it. */
    fun mark(packageName: String, alert: Boolean, ifShown: Boolean) {
        synchronized(queueLock) { queue.mark(packageName, alert, ifShown) }
        wake.trySend(Unit)
    }

    /** Cancels [packageName]'s notification; the Check dialog does it when it opens (§7.3). */
    fun cancelShown(packageName: String) {
        NotificationManagerCompat.from(context).cancel(tagOf(packageName), APP_CHECK_ID)
    }

    private suspend fun poster() {
        while (true) {
            wake.receive()
            while (true) {
                // A waiting per-app post first; a browser post only when none waits (T8).
                val (next, browser) = synchronized(queueLock) {
                    val app = queue.take()
                    app to (if (app == null) queue.takeBrowser() else null)
                }
                if (next == null && browser == null) break
                try {
                    if (next != null) post(next) else if (browser != null) postBrowser(browser)
                } catch (e: Exception) {
                    Log.w(TAG, "AppCheck: notification failed", e)
                }
                delay(POST_SPACING)
            }
        }
    }

    private fun post(queued: QueuedPost) {
        val packageName = queued.packageName
        val tag = tagOf(packageName)
        val nm = NotificationManagerCompat.from(context)
        val app = notifications.pending(packageName)
        if (app == null) {
            nm.cancel(tag, APP_CHECK_ID)
            return
        }
        if (queued.ifShown) {
            val active = context.getSystemService(NotificationManager::class.java).activeNotifications
            if (active.none { it.tag == tag && it.id == APP_CHECK_ID }) return
        }
        val n = app.sites.size
        val label = appLabel(context, packageName)
        val res = context.resources
        val text = if (app.more) {
            res.getQuantityString(R.plurals.app_check_notification_more, AppCheckNotifications.MAX_SITES, label, AppCheckNotifications.MAX_SITES)
        } else {
            res.getQuantityString(R.plurals.app_check_notification, n, label, n)
        }
        val intent = Intent(context, MainActivity::class.java)
            .setAction(ACTION_APP_CHECK)
            .putExtra(EXTRA_CHECK_TOKEN, app.token)
            .setIdentifier("check:$packageName") // keeps the intents of different apps apart
        val pending = PendingIntent.getActivity(
            context, tag.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(if (n > 1 || app.more) R.drawable.ic_warning else R.drawable.ic_launcher_monochrome)
            .setContentTitle(context.getString(R.string.product_name))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setSilent(!queued.alert) // every app request alerts; only the update after the Check dialog is silent (M3)
            .setAutoCancel(false)     // the Check dialog cancels it when it opens
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(pending)
            .addAction(0, context.getString(R.string.app_check_notification_action), pending)
            .build()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        nm.notify(tag, APP_CHECK_ID, notification)
    }

    /**
     * The untrusted-browser notification (M8, T8): a new notification for every request, with no button; the content
     * intent reaches no component, so a tap only dismisses it.
     */
    private fun postBrowser(packageName: String) {
        val text = context.getString(R.string.error_untrusted_browser, packageName)
        val dismissOnly = PendingIntent.getBroadcast(
            context, 0, Intent(ACTION_DISMISS_ONLY).setPackage(context.packageName), PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_warning)
            .setContentTitle(context.getString(R.string.product_name))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setSilent(false)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(dismissOnly)
            .build()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        NotificationManagerCompat.from(context)
            .notify("browser:$packageName:${UUID.randomUUID()}", BROWSER_POST_ID, notification)
    }

    companion object {
        private const val TAG = "KeltKey"
        const val CHANNEL_ID = "app_checks"
        const val APP_CHECK_ID = 1
        const val BROWSER_POST_ID = 1
        /** No receiver exists for it: the untrusted-browser notification's tap only dismisses it. */
        const val ACTION_DISMISS_ONLY = "app.keltkey.action.DISMISS_ONLY"
        const val ACTION_APP_CHECK = "app.keltkey.action.APP_CHECK"
        const val EXTRA_CHECK_TOKEN = "app.keltkey.extra.CHECK_TOKEN"
        private const val POST_SPACING = 250L

        private fun tagOf(packageName: String) = "app:$packageName"

        /**
         * Creates the channel (M3). Creating it again updates only its name, so the importance, sound and vibration
         * stay the user's: KeltKey never changes them after the first creation.
         */
        fun createChannel(context: Context) {
            val channel = NotificationChannel(
                CHANNEL_ID, context.getString(R.string.app_check_notification_channel), NotificationManager.IMPORTANCE_HIGH,
            )
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
}
