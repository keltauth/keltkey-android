package app.keltkey.keystore

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.util.Log
import app.keltkey.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import java.io.File

/**
 * The four StrongBox states (strongbox-self-test M1, M2, M8, M10; T2, §3.2), stored in the
 * SharedPreferences file `hardware_capabilities` (keys `state_<KIND>`, `os_build`), which
 * `data_extraction_rules.xml` keeps out of backup and device transfer. The OS-change rule (M8) runs
 * in the constructor, so it applies in every process entry. Every write uses `commit()`; a failed
 * write is logged WARN and the in-memory value is used for the rest of this run. The same file holds the
 * TEE successes (tee-hardware-gate M2, T2, §5; keys `tee_passed_<KIND>`), which neither the OS-change rule
 * nor *Retest* touches; a TEE failure is never stored.
 */
class HardwareCapabilities(private val context: Context, osBuild: String = Build.FINGERPRINT) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _states: MutableStateFlow<Map<KeyKind, StrongBoxState>>

    init {
        val stored = KeyKind.entries.associateWith { read(it) }
        val storedBuild = readOsBuild()
        when {
            storedBuild == null -> {
                _states = MutableStateFlow(stored)
                prefs.commitEdit("$PREFS/$KEY_OS_BUILD") { putString(KEY_OS_BUILD, osBuild) }
            }
            storedBuild != osBuild -> {
                val changed = stored.mapValues { (_, state) -> CapabilityRules.afterOsChange(state) }
                _states = MutableStateFlow(changed)
                prefs.commitEdit("$PREFS states after an OS change") {
                    changed.forEach { (kind, state) -> putString(stateKey(kind), state.name) }
                    putString(KEY_OS_BUILD, osBuild)
                }
                for (kind in KeyKind.entries) {
                    if (changed.getValue(kind) != stored.getValue(kind)) {
                        Log.i(TAG, "Capabilities: OS changed; ${kind.name} ${word(stored.getValue(kind))} -> ${word(changed.getValue(kind))}")
                    }
                }
            }
            else -> _states = MutableStateFlow(stored)
        }
    }

    /** The four states, in enum order of [KeyKind]. */
    val states: StateFlow<Map<KeyKind, StrongBoxState>> = _states.asStateFlow()

    private val _teePassed = MutableStateFlow(KeyKind.entries.filter { readTeePassed(it) }.toSet())

    /** The kinds that passed the probe's TEE test on this phone (tee-hardware-gate M2, T2). */
    val teePassed: StateFlow<Set<KeyKind>> = _teePassed.asStateFlow()

    fun state(kind: KeyKind): StrongBoxState = _states.value.getValue(kind)

    /** True when no kind of [kinds] is unknown. */
    fun statesKnown(kinds: Set<KeyKind>): Boolean = kinds.none { state(it) == StrongBoxState.UNKNOWN }

    /**
     * Applies [outcome] to [kind] (M2) and logs it (R1.7). [cause] is `probe`, `self-test`, `import`
     * or `generation`.
     */
    @Synchronized
    fun record(kind: KeyKind, outcome: Outcome, cause: String) {
        val old = state(kind)
        val new = CapabilityRules.next(old, outcome)
        when {
            CapabilityRules.isDefect(old, outcome) ->
                Log.w(TAG, "Capabilities: StrongBox failed for supported ${kind.name} ($cause); state kept")
            new != old -> {
                _states.value = _states.value + (kind to new)
                prefs.commitEdit("$PREFS/${stateKey(kind)}") { putString(stateKey(kind), new.name) }
                Log.i(TAG, "Capabilities: ${kind.name} ${word(old)} -> ${word(new)} ($cause)")
            }
            outcome == Outcome.FAILED_TRANSIENT ->
                Log.i(TAG, "Capabilities: ${kind.name} transient failure ($cause); state ${word(old)} kept")
        }
    }

    /**
     * tee-hardware-gate M2, T2: stores that [kind] passed the TEE test; [cause] is `probe`. If the commit
     * fails, the success holds in memory for this process.
     */
    @Synchronized
    fun recordTeePassed(kind: KeyKind, cause: String) {
        if (kind in _teePassed.value) return
        _teePassed.value = _teePassed.value + kind
        prefs.commitEdit("$PREFS/${teeKey(kind)}") { putBoolean(teeKey(kind), true) }
        Log.i(TAG, "Capabilities: TEE ${kind.name} passed ($cause)")
    }

    /** M10: every state back to unknown, in one commit; touches no key and no TEE success (tee-hardware-gate M2). */
    @Synchronized
    fun resetAll(cause: String) {
        val old = _states.value
        val new = old.mapValues { (_, state) -> CapabilityRules.afterRetest(state) }
        _states.value = new
        prefs.commitEdit("$PREFS states") { new.forEach { (kind, state) -> putString(stateKey(kind), state.name) } }
        for (kind in KeyKind.entries) {
            if (new.getValue(kind) != old.getValue(kind)) {
                Log.i(TAG, "Capabilities: ${kind.name} ${word(old.getValue(kind))} -> ${word(new.getValue(kind))} ($cause)")
            }
        }
    }

    /**
     * T11, R6.3: true as soon as no kind of [kinds] is unknown; false when [probeRunning] is false
     * while one still is. Suspends on both flows; never polls.
     */
    suspend fun awaitKnown(kinds: Set<KeyKind>, probeRunning: StateFlow<Boolean>): Boolean =
        combine(states, probeRunning) { s, running ->
            when {
                kinds.none { s.getValue(it) == StrongBoxState.UNKNOWN } -> true
                !running -> false
                else -> null
            }
        }.first { it != null }!!

    /** T16: debug builds only; makes the self-test of a new StrongBox passkey or code fail. */
    val selfTestFault: Boolean
        get() = BuildConfig.DEBUG && File(context.filesDir, "fault_strongbox_selftest").exists()

    private fun read(kind: KeyKind): StrongBoxState {
        val name = try {
            prefs.getString(stateKey(kind), null)
        } catch (e: ClassCastException) {
            Log.w(TAG, "Capabilities: ${stateKey(kind)} unreadable; treating as unknown", e)
            null
        }
        return StrongBoxState.entries.firstOrNull { it.name == name } ?: StrongBoxState.UNKNOWN
    }

    private fun readTeePassed(kind: KeyKind): Boolean = try {
        prefs.getBoolean(teeKey(kind), false)
    } catch (e: ClassCastException) {
        Log.w(TAG, "Capabilities: ${teeKey(kind)} unreadable; treating as not passed", e)
        false
    }

    private fun readOsBuild(): String? = try {
        prefs.getString(KEY_OS_BUILD, null)
    } catch (e: ClassCastException) {
        Log.w(TAG, "Capabilities: $KEY_OS_BUILD unreadable; treating as missing", e)
        null
    }

    private companion object {
        const val TAG = "KeltKey"
        const val PREFS = "hardware_capabilities"
        const val KEY_OS_BUILD = "os_build"

        fun stateKey(kind: KeyKind) = "state_${kind.name}"

        fun teeKey(kind: KeyKind) = "tee_passed_${kind.name}"

        /** The state as the §3.2 log lines write it. */
        fun word(state: StrongBoxState) = when (state) {
            StrongBoxState.UNKNOWN -> "unknown"
            StrongBoxState.SUPPORTED -> "supported"
            StrongBoxState.NOT_SUPPORTED -> "not supported"
        }
    }
}

/** T3: true when an `android.security.KeyStoreException` among [e] and its first 5 causes reports a transient failure. */
fun isTransient(e: Throwable): Boolean =
    transientInChain(e) { (it as? android.security.KeyStoreException)?.isTransientFailure }

/** M3: a transient error leaves the state; every other StrongBox error is final. */
fun outcomeOf(e: Throwable): Outcome = if (isTransient(e)) Outcome.FAILED_TRANSIENT else Outcome.FAILED_FINAL

/**
 * Writes [block] with `commit()` and returns whether it was written; a failure is logged WARN with
 * [what], and the caller keeps its in-memory value for the rest of this run.
 */
// Explicit edit() rather than the KTX helper: commit() returns whether it was written.
@SuppressLint("UseKtx")
internal fun SharedPreferences.commitEdit(what: String, block: SharedPreferences.Editor.() -> Unit): Boolean {
    val written = edit().apply(block).commit()
    if (!written) Log.w("KeltKey", "Preferences: cannot save $what; using the in-memory value for this run")
    return written
}
