package app.keltkey.ui

import android.os.SystemClock
import android.util.Log
import android.view.SurfaceControl
import android.view.WindowManager
import androidx.activity.ComponentActivity

/**
 * Owns FLAG_SECURE (secure-window-on-leave T1). The flag is added at once and cleared only
 * after a committed frame, so no frame of a left secret screen is captured.
 */
class SecureWindow(
    private val setFlag: (Boolean) -> Unit,
    private val afterCommit: (() -> Unit) -> Unit,
) {
    private var ticket = 0
    private var on = false
    private var last: Boolean? = null

    /** Requests the flag; a repeated request does nothing. */
    fun set(secure: Boolean) {
        if (secure == last) return
        last = secure
        val mine = ++ticket
        if (secure) {
            turn(true)
        } else {
            afterCommit { if (ticket == mine) turn(false) }
        }
    }

    /** Adds the flag at once, then runs [then] after a committed frame. */
    fun raise(then: () -> Unit) {
        ticket++
        last = true
        turn(true)
        afterCommit { then() }
    }

    private fun turn(value: Boolean) {
        if (on == value) return
        on = value
        setFlag(value)
    }
}

/** The Android [SecureWindow] of [activity] (T2, T6). */
fun secureWindowOf(activity: ComponentActivity): SecureWindow {
    val window = activity.window
    var on = false
    val setFlag = { value: Boolean ->
        if (value) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (value && !on) Log.d(TAG, "Secure: on")
        on = value
    }
    val afterCommit = { block: () -> Unit ->
        val root = window.rootSurfaceControl
        if (root == null) {
            val was = on
            block()
            if (was && !on) Log.d(TAG, "Secure: off at once (no surface)")
        } else {
            val start = SystemClock.elapsedRealtime()
            val t = SurfaceControl.Transaction()
            t.addTransactionCommittedListener(activity.mainExecutor) {
                val was = on
                block()
                if (was && !on) Log.d(TAG, "Secure: off after a committed frame (${SystemClock.elapsedRealtime() - start} ms)")
            }
            root.applyTransactionOnDraw(t)
            window.decorView.invalidate()
        }
    }
    return SecureWindow(setFlag, afterCommit)
}

private const val TAG = "KeltKey"
