package net.keltsch.keltkey.totp

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The StrongBox failure counters and stops per algorithm, and whether KeltKey has asked for the
 * camera permission (totp-codes M9, M27, T11, T21). Its own SharedPreferences file
 * `totp_settings`, not backed up, like `app_settings`.
 *
 * Every write uses `commit()`; a failed write is logged WARN and the in-memory value is used for
 * the rest of this run (§7.5).
 */
class TotpSettings(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val lock = Any()

    private val failures = HashMap<TotpAlgorithm, Int>()
    private val stops = HashMap<TotpAlgorithm, Boolean>()
    private var asked: Boolean

    private val _stopped: MutableStateFlow<List<TotpAlgorithm>>

    init {
        for (alg in TotpAlgorithm.entries) {
            failures[alg] = readInt(failuresKey(alg))
            stops[alg] = readBoolean(stoppedKey(alg))
        }
        asked = readBoolean(KEY_CAMERA_ASKED)
        _stopped = MutableStateFlow(currentStops())
    }

    /** The algorithms new entries import into the TEE only (M9), in enum order; read by the Settings tab (setup-settings-info-tabs M5). */
    val stopped: StateFlow<List<TotpAlgorithm>> = _stopped.asStateFlow()

    fun failures(alg: TotpAlgorithm): Int = synchronized(lock) { failures.getValue(alg) }

    fun isStopped(alg: TotpAlgorithm): Boolean = synchronized(lock) { stops.getValue(alg) }

    /** *Code rejected, retry* on a StrongBox key: counts up and returns the new count. */
    fun recordRetry(alg: TotpAlgorithm): Int = synchronized(lock) {
        val next = StrongBoxRules.afterRetry(failures.getValue(alg))
        failures[alg] = next
        write(failuresKey(alg)) { putInt(failuresKey(alg), next) }
        next
    }

    /** *Code accepted* on a StrongBox key: the only reset of the counter (M9). */
    fun recordStrongBoxAccepted(alg: TotpAlgorithm): Unit = synchronized(lock) {
        val next = StrongBoxRules.afterStrongBoxAccepted()
        failures[alg] = next
        write(failuresKey(alg)) { putInt(failuresKey(alg), next) }
    }

    /** *Stop using StrongBox for ‹algorithm›*. */
    fun stop(alg: TotpAlgorithm): Unit = synchronized(lock) {
        stops[alg] = true
        write(stoppedKey(alg)) { putBoolean(stoppedKey(alg), true) }
        _stopped.value = currentStops()
    }

    /** *Try StrongBox again for ‹algorithm›* (M27): not stopped, counter 0, nothing else; touches no key. */
    fun restart(alg: TotpAlgorithm): Unit = synchronized(lock) {
        stops[alg] = false
        failures[alg] = 0
        write(stoppedKey(alg)) {
            putBoolean(stoppedKey(alg), false)
            putInt(failuresKey(alg), 0)
        }
        _stopped.value = currentStops()
    }

    /** Whether KeltKey has requested the camera permission; set just before each request (T21). */
    var cameraAsked: Boolean
        get() = synchronized(lock) { asked }
        set(value) = synchronized(lock) {
            asked = value
            write(KEY_CAMERA_ASKED) { putBoolean(KEY_CAMERA_ASKED, value) }
        }

    private fun currentStops() = TotpAlgorithm.entries.filter { stops.getValue(it) }

    // Explicit edit() rather than the KTX helper: commit() returns whether it was written (§7.5).
    @SuppressLint("UseKtx")
    private fun write(what: String, block: SharedPreferences.Editor.() -> Unit) {
        if (!prefs.edit().apply(block).commit()) {
            Log.w(TAG, "TotpSettings: cannot save $what; using the in-memory value for this run")
        }
    }

    private fun readInt(key: String): Int = try {
        prefs.getInt(key, 0)
    } catch (e: ClassCastException) {
        Log.w(TAG, "TotpSettings: $key unreadable; treating as 0", e)
        0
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

        fun failuresKey(alg: TotpAlgorithm) = "sb_failures_${alg.name}"

        fun stoppedKey(alg: TotpAlgorithm) = "sb_stopped_${alg.name}"
    }
}
