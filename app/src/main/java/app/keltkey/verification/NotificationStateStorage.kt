package app.keltkey.verification

import android.content.Context
import android.util.Log

/**
 * [NotificationStateStorage] over its own SharedPreferences file `app_check_notifications` (app-check-on-use §7.2):
 * one string per app under `app:‹package›`, `‹token›|‹64 hex›|‹changedAt›|‹more: 0 or 1›|‹rpId›,‹rpId›,…` with the
 * rpIds in the order first asked. None of the fields can contain `|` or `,`. Written with `commit()`; an unreadable
 * or malformed value counts as absent. Not backed up (`allowBackup="false"`).
 */
class SharedPreferencesNotificationStateStorage(context: Context) : NotificationStateStorage {
    private val prefs = context.applicationContext.getSharedPreferences("app_check_notifications", Context.MODE_PRIVATE)

    override fun packages(): Set<String> =
        prefs.all.keys.filter { it.startsWith(PREFIX) }.map { it.removePrefix(PREFIX) }.toSet()

    override fun read(packageName: String): PendingApp? {
        val raw = try {
            prefs.getString(PREFIX + packageName, null)
        } catch (e: ClassCastException) {
            Log.w(TAG, "AppCheck: pending list of $packageName unreadable; treating as none", e)
            return null
        } ?: return null
        val parsed = parse(packageName, raw)
        if (parsed == null) Log.w(TAG, "AppCheck: pending list of $packageName malformed; treating as none")
        return parsed
    }

    override fun write(app: PendingApp): Boolean {
        val value = listOf(
            app.token, app.certSha256, app.changedAt.toString(), if (app.more) "1" else "0", app.sites.joinToString(","),
        ).joinToString("|")
        val ok = prefs.edit().putString(PREFIX + app.packageName, value).commit()
        if (!ok) Log.w(TAG, "AppCheck: cannot save the pending list of ${app.packageName}")
        return ok
    }

    override fun remove(packageName: String): Boolean {
        val ok = prefs.edit().remove(PREFIX + packageName).commit()
        if (!ok) Log.w(TAG, "AppCheck: cannot remove the pending list of $packageName")
        return ok
    }

    private fun parse(packageName: String, raw: String): PendingApp? {
        val parts = raw.split('|')
        if (parts.size != 5) return null
        val (token, cert, changedAt, more, sites) = parts
        if (!TOKEN.matches(token) || !HEX.matches(cert)) return null
        val time = changedAt.toLongOrNull() ?: return null
        if (more != "0" && more != "1") return null
        val list = sites.split(',')
        if (list.any { it.isEmpty() } || list.size > AppCheckNotifications.MAX_SITES) return null
        return PendingApp(packageName, cert, token, list, more == "1", time)
    }

    private companion object {
        const val TAG = "KeltKey"
        const val PREFIX = "app:"
        val TOKEN = Regex("[A-Za-z0-9_-]{22}")
        val HEX = Regex("[0-9a-f]{64}")
    }
}
