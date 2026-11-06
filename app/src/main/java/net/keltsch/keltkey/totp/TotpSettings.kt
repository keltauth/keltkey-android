package net.keltsch.keltkey.totp

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The StrongBox switches and failure counters per algorithm, and whether KeltKey has asked for the
 * camera permission (totp-codes M9, T11, T21; setup-settings-info-tabs M18, T12). Its own SharedPreferences file
 * `totp_settings`, not backed up, like `app_settings`.
 *
 * Every write uses `commit()`; a failed write is logged WARN and the in-memory value is used for
 * the rest of this run (§7.5).
 */
class TotpSettings(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val lock = Any()

    private val failures = HashMap<TotpAlgorithm, Int>()
    private val use = HashMap<TotpAlgorithm, Boolean>()
    private var asked: Boolean

    private val _useStrongBox: MutableStateFlow<Map<TotpAlgorithm, Boolean>>

    init {
        for (alg in TotpAlgorithm.entries) {
            failures[alg] = readInt(failuresKey(alg))
            // Switch on exactly while sb_stopped_<ALG> is false, so an earlier stop reads as off (T12).
            use[alg] = !readBoolean(stoppedKey(alg))
        }
        asked = readBoolean(KEY_CAMERA_ASKED)
        _useStrongBox = MutableStateFlow(currentSwitches())
    }

    /** Per algorithm, whether new codes try StrongBox (M18), in enum order; read by the Settings tab. */
    val useStrongBox: StateFlow<Map<TotpAlgorithm, Boolean>> = _useStrongBox.asStateFlow()

    fun failures(alg: TotpAlgorithm): Int = synchronized(lock) { failures.getValue(alg) }

    fun usesStrongBox(alg: TotpAlgorithm): Boolean = synchronized(lock) { use.getValue(alg) }

    /** The user's switch (M18): writes the switch and counter 0 in one commit; touches no key. */
    fun setUseStrongBox(alg: TotpAlgorithm, on: Boolean): Unit = synchronized(lock) {
        setSwitch(alg, on, "user")
    }

    /** A StrongBox import of [alg] failed (M18 a): switch off, counter 0. */
    fun strongBoxImportFailed(alg: TotpAlgorithm): Unit = synchronized(lock) {
        setSwitch(alg, false, "import failed")
    }

    /** *Code rejected, retry* on a StrongBox key: counts up; at [StrongBoxRules.TURN_OFF_AT] the switch goes off and the counter to 0 (M18 b). */
    fun recordRetry(alg: TotpAlgorithm): Unit = synchronized(lock) {
        val next = StrongBoxRules.afterRetry(failures.getValue(alg))
        if (StrongBoxRules.turnsOff(next)) {
            setSwitch(alg, false, "rejected three times")
        } else {
            failures[alg] = next
            write(failuresKey(alg)) { putInt(failuresKey(alg), next) }
        }
    }

    /** *Code accepted* on a StrongBox key: resets the counter (M9). */
    fun recordStrongBoxAccepted(alg: TotpAlgorithm): Unit = synchronized(lock) {
        val next = StrongBoxRules.afterStrongBoxAccepted()
        failures[alg] = next
        write(failuresKey(alg)) { putInt(failuresKey(alg), next) }
    }

    /** Whether KeltKey has requested the camera permission; set just before each request (T21). */
    var cameraAsked: Boolean
        get() = synchronized(lock) { asked }
        set(value) = synchronized(lock) {
            asked = value
            write(KEY_CAMERA_ASKED) { putBoolean(KEY_CAMERA_ASKED, value) }
        }

    /** Every switch change (T12): the switch and counter 0 in one commit; called under [lock]. */
    private fun setSwitch(alg: TotpAlgorithm, on: Boolean, why: String) {
        use[alg] = on
        failures[alg] = 0
        write(stoppedKey(alg)) {
            putBoolean(stoppedKey(alg), !on)
            putInt(failuresKey(alg), 0)
        }
        _useStrongBox.value = currentSwitches()
        Log.i(TAG, "TotpSettings: StrongBox for ${alg.name} ${if (on) "on" else "off"} ($why)")
    }

    private fun currentSwitches() = TotpAlgorithm.entries.associateWith { use.getValue(it) }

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
