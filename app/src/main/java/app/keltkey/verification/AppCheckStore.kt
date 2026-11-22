package app.keltkey.verification

import android.content.Context
import android.util.Log

/**
 * [AppCheckStorage] over its own SharedPreferences file `app_checks`, key `allowed` (network-on-request T5).
 * Not backed up (`allowBackup="false"`), so a reinstall asks again (M9).
 */
class SharedPreferencesAppCheckStorage(context: Context) : AppCheckStorage {
    private val prefs = context.applicationContext.getSharedPreferences("app_checks", Context.MODE_PRIVATE)

    override fun read(): Set<String>? = try {
        prefs.getStringSet(KEY_ALLOWED, emptySet())?.toSet() ?: emptySet()
    } catch (e: ClassCastException) {
        Log.w(TAG, "AppCheckStore: allowed unreadable; treating as empty", e)
        null
    }

    override fun write(entries: Set<String>): Boolean {
        val ok = prefs.edit().putStringSet(KEY_ALLOWED, HashSet(entries)).commit()
        if (!ok) Log.w(TAG, "AppCheckStore: cannot save allowed")
        return ok
    }

    private companion object {
        const val TAG = "KeltKey"
        const val KEY_ALLOWED = "allowed"
    }
}
