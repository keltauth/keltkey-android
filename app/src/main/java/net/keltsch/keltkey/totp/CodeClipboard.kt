package net.keltsch.keltkey.totp

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.SharedPreferences
import android.os.PersistableBundle
import android.util.Log
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import net.keltsch.keltkey.R
import java.util.UUID

/**
 * Copies a code as a sensitive clip with a marker of its own and clears it one period after the
 * code expired, or as soon as a new code is shown (totp-codes M17, T17, §9). It clears only
 * through [tryClear], only while the window has focus (reading the clip description needs focus),
 * and only a clip that still carries the pending marker. The pending clear survives process death
 * in [prefs] (`clipboard`). Neither the code nor the marker is logged.
 */
class CodeClipboard(
    private val context: Context,
    private val prefs: SharedPreferences,
) {
    private val clipboard = context.getSystemService(ClipboardManager::class.java)
    private val _pending = MutableStateFlow(load())

    /** The pending clear; collected by `MainActivity` to schedule [tryClear]. */
    val pending: StateFlow<Pending?> = _pending.asStateFlow()

    /** Puts [code] (digits only) on the clipboard and schedules its clear, replacing any earlier one. */
    fun copy(code: String, expiresAt: Long, periodSeconds: Int) {
        val marker = UUID.randomUUID().toString()
        val clip = ClipData.newPlainText(context.getString(R.string.product_name), code)
        clip.description.extras = PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            putString(CLIP_MARKER, marker)
        }
        try {
            clipboard.setPrimaryClip(clip)
        } catch (e: Exception) {
            Log.w(TAG, "Clipboard: copy failed (${e.javaClass.simpleName})")
            return
        }
        store(Pending(marker, clearAt(expiresAt, periodSeconds)))
    }

    /** A new code was shown (R9.3): the pending clip is due now. Nothing pending, nothing happens. */
    fun clearSoon(now: Long = System.currentTimeMillis()) {
        val p = _pending.value ?: return
        if (p.clearAt > now) store(p.copy(clearAt = now))
    }

    /** Clears KeltKey's clip if [ClipRules.decide] says so and the clip still carries the marker. */
    fun tryClear(now: Long, focused: Boolean) {
        when (ClipRules.decide(_pending.value, now, focused)) {
            ClipDecision.Wait, ClipDecision.Forget -> return
            ClipDecision.ClearIfOurs -> {
                val marker = _pending.value?.marker ?: return
                val current = try {
                    clipboard.primaryClipDescription?.extras?.getString(CLIP_MARKER)
                } catch (e: Exception) {
                    null
                }
                if (current != null && current == marker) {
                    clipboard.clearPrimaryClip()
                    Log.i(TAG, "Clipboard: cleared")
                } else {
                    Log.i(TAG, "Clipboard: not ours; left alone")
                }
                store(null)
            }
        }
    }

    private fun store(p: Pending?) {
        _pending.value = p
        prefs.edit(commit = true) {
            if (p == null) {
                remove(KEY_MARKER)
                remove(KEY_CLEAR_AT)
            } else {
                putString(KEY_MARKER, p.marker)
                putLong(KEY_CLEAR_AT, p.clearAt)
            }
        }
    }

    private fun load(): Pending? = try {
        val marker = prefs.getString(KEY_MARKER, null)
        if (marker == null || !prefs.contains(KEY_CLEAR_AT)) null else Pending(marker, prefs.getLong(KEY_CLEAR_AT, 0))
    } catch (e: ClassCastException) {
        Log.w(TAG, "Clipboard: pending clear unreadable; dropped", e)
        null
    }

    companion object {
        /** The extra of KeltKey's clip description that carries the per-copy marker. */
        const val CLIP_MARKER = "net.keltsch.keltkey.CLIP_MARKER"

        private const val TAG = "KeltKey"
        private const val KEY_MARKER = "marker"
        private const val KEY_CLEAR_AT = "clear_at"
    }
}
