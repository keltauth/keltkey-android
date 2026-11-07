package app.keltkey.totp

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import app.keltkey.keystore.commitEdit

/**
 * Whether KeltKey has asked for the camera permission (totp-codes T21). Its own SharedPreferences file
 * `totp_settings`, not backed up, like `app_settings`. The per-algorithm StrongBox switches and failure
 * counters that this file held are removed at construction, not migrated (strongbox-self-test M11, §6.5).
 *
 * Every write uses `commit()`; a failed write is logged WARN and the in-memory value is used for
 * the rest of this run (§7.5).
 */
class TotpSettings(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val lock = Any()

    private var asked: Boolean

    init {
        asked = readBoolean(KEY_CAMERA_ASKED)
        // M11: the old sb_failures_<ALG> and sb_stopped_<ALG> keys go in one commit, only when one exists.
        val old = TotpAlgorithm.entries.flatMap { listOf("sb_failures_${it.name}", "sb_stopped_${it.name}") }
            .filter(prefs::contains)
        if (old.isNotEmpty()) write("sb_failures_*/sb_stopped_*") { old.forEach { remove(it) } }
    }

    /** Whether KeltKey has requested the camera permission; set just before each request (T21). */
    var cameraAsked: Boolean
        get() = synchronized(lock) { asked }
        set(value) = synchronized(lock) {
            asked = value
            write(KEY_CAMERA_ASKED) { putBoolean(KEY_CAMERA_ASKED, value) }
        }

    private fun write(what: String, block: SharedPreferences.Editor.() -> Unit) {
        prefs.commitEdit("$PREFS/$what", block)
    }

    private fun readBoolean(key: String): Boolean = try {
        prefs.getBoolean(key, false)
    } catch (e: ClassCastException) {
        Log.w(TAG, "TotpSettings: $key unreadable; treating as false", e)
        false
    }

    private companion object {
        const val TAG = "KeltKey"
        const val PREFS = "totp_settings"
        const val KEY_CAMERA_ASKED = "camera_asked"
    }
}
