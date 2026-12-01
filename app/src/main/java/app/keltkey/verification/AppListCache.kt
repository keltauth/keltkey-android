package app.keltkey.verification

import android.content.Context
import android.util.Log
import java.util.Locale

/**
 * Each site's app list as KeltKey last downloaded it (app-check-on-use M6, T1): per rpId the set of
 * `‹packageName›|‹64 lowercase hex›` entries for the android_app targets the site names. No expiry; a missing or
 * unreadable entry counts as "no list". The query phase reads it ([contains]); only [AppCheck.refresh] writes it.
 */
class AppListCache(private val storage: AppListStorage) {
    /** True iff the cached list for [rpId] names (packageName, certSha256). No network. */
    fun contains(rpId: String, packageName: String, certSha256: ByteArray): Boolean {
        val entry = entry(packageName, certSha256) ?: return false
        return storage.read(rpId)?.contains(entry) == true
    }

    /** Replaces the cached list for [rpId] with [entries] (the whole app list). False if the write failed. */
    fun put(rpId: String, entries: Set<String>): Boolean = storage.write(rpId, entries)

    companion object {
        private val PACKAGE = Regex("[A-Za-z0-9_.]{1,255}")

        /** "‹packageName›|‹64 lowercase hex›"; null if the package name or the hash is invalid. */
        fun entry(packageName: String, certSha256: ByteArray): String? {
            if (!PACKAGE.matches(packageName) || certSha256.size != 32) return null
            val hex = certSha256.joinToString("") { String.format(Locale.ROOT, "%02x", it.toInt() and 0xFF) }
            return "$packageName|$hex"
        }
    }
}

/** Where the cached app lists are kept (T1). */
interface AppListStorage {
    /** The stored entries for [rpId]; null if there is no list or it is unreadable. */
    fun read(rpId: String): Set<String>?

    /** Replaces the stored entries for [rpId]; false if the write failed. */
    fun write(rpId: String, entries: Set<String>): Boolean
}

/**
 * [AppListStorage] over its own SharedPreferences file `app_lists`, one string set per rpId (app-check-on-use T1).
 * Not backed up (`allowBackup="false"`), so a reinstall resets the cache (M6).
 */
class SharedPreferencesAppListStorage(context: Context) : AppListStorage {
    private val prefs = context.applicationContext.getSharedPreferences("app_lists", Context.MODE_PRIVATE)

    override fun read(rpId: String): Set<String>? = try {
        prefs.getStringSet(rpId, null)?.toSet()
    } catch (e: ClassCastException) {
        Log.w(TAG, "AppListCache: list of $rpId unreadable; treating as no list", e)
        null
    }

    override fun write(rpId: String, entries: Set<String>): Boolean {
        val ok = prefs.edit().putStringSet(rpId, HashSet(entries)).commit()
        if (!ok) Log.w(TAG, "AppListCache: cannot save the list of $rpId")
        return ok
    }

    private companion object {
        const val TAG = "KeltKey"
    }
}
