package app.keltkey.keystore

import app.keltkey.BuildSecurity
import app.keltkey.totp.TotpKeyCleanup
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first

/**
 * The TEE gate (tee-hardware-gate M3, M4, M5; T7, §3.2, §6; insecure-build M1, T6): joins [teeGateState], the stored
 * TEE successes of [HardwareCapabilities] and the probe's in-memory [StrongBoxProbe.teeFailed] into the state the
 * main activity and the provider read. [BuildSecurity.INSECURE] is fixed per build; no file, setting or intent
 * changes it.
 */
class TeeGate(
    private val capabilities: HardwareCapabilities,
    private val probe: StrongBoxProbe,
    private val cleanup: TotpKeyCleanup,
) {
    /** The current state. */
    fun state(): TeeGateState =
        teeGateState(BuildSecurity.INSECURE, capabilities.teePassed.value, probe.teeFailed.value)

    /** The state as it changes. */
    fun states(): Flow<TeeGateState> =
        combine(capabilities.teePassed, probe.teeFailed) { passed, failed -> teeGateState(BuildSecurity.INSECURE, passed, failed) }
            .distinctUntilChanged()

    /**
     * For the provider (T9): the current state unless it is TESTING; then starts the cleanup and the probe
     * (both idempotent per process) and suspends until the state is OPEN or CLOSED.
     */
    suspend fun awaitDecided(): TeeGateState {
        val now = state()
        if (now != TeeGateState.TESTING) return now
        startProbe()
        return states().first { it != TeeGateState.TESTING }
    }

    /** Starts the cleanup and then the probe; both are idempotent per process. */
    fun startProbe() {
        cleanup.start()
        probe.start()
    }
}
