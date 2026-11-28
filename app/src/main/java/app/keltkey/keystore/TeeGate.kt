package app.keltkey.keystore

import android.content.Context
import android.util.Log
import app.keltkey.totp.TotpKeyCleanup
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import java.io.File

/**
 * The TEE gate (tee-hardware-gate M3, M4, M5, M8; T5–T7, §3.2, §6): joins [teeGateState], the stored TEE
 * successes of [HardwareCapabilities], the probe's in-memory [StrongBoxProbe.teeFailed] and the bypass
 * file into the state the main activity and the provider read.
 */
class TeeGate(
    private val context: Context,
    private val capabilities: HardwareCapabilities,
    private val probe: StrongBoxProbe,
    private val cleanup: TotpKeyCleanup,
) {
    /**
     * T5, T6: whether `bypass_tee_gate` exists in the external files directory; read anew on every call.
     * Only its presence counts: the app never opens, reads, writes or creates it (N2). Never throws.
     */
    fun bypassed(): Boolean {
        val present = try {
            val dir = context.getExternalFilesDir(null)
            if (dir == null) {
                Log.w(TAG, "TeeGate: external files directory unavailable; no bypass")
                false
            } else {
                File(dir, BYPASS_FILE).exists()
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "TeeGate: bypass file unreadable; no bypass", e)
            false
        }
        if (present) Log.w(TAG, "TeeGate: bypass file found; the TEE gate is skipped")
        return present
    }

    /** The current state for [bypass]. */
    fun state(bypass: Boolean): TeeGateState =
        teeGateState(bypass, capabilities.teePassed.value, probe.teeFailed.value)

    /** The state for [bypass] as it changes. */
    fun states(bypass: Boolean): Flow<TeeGateState> =
        if (bypass) {
            flowOf(TeeGateState.OPEN)
        } else {
            combine(capabilities.teePassed, probe.teeFailed) { passed, failed -> teeGateState(false, passed, failed) }
                .distinctUntilChanged()
        }

    /**
     * For the provider (T9): the current state unless it is TESTING; then starts the cleanup and the probe
     * (both idempotent per process) and suspends until the state is OPEN or CLOSED.
     */
    suspend fun awaitDecided(bypass: Boolean): TeeGateState {
        val now = state(bypass)
        if (now != TeeGateState.TESTING) return now
        startProbe()
        return states(bypass).first { it != TeeGateState.TESTING }
    }

    /** Starts the cleanup and then the probe; both are idempotent per process. */
    fun startProbe() {
        cleanup.start()
        probe.start()
    }

    private companion object {
        const val TAG = "KeltKey"
        const val BYPASS_FILE = "bypass_tee_gate"
    }
}
