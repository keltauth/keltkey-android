package net.keltsch.keltkey.ui.codes

import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.keltsch.keltkey.R
import net.keltsch.keltkey.totp.EntryText
import net.keltsch.keltkey.totp.KeptKey
import net.keltsch.keltkey.totp.PendingEntry
import net.keltsch.keltkey.totp.TotpImporter
import net.keltsch.keltkey.totp.TotpKeyException
import net.keltsch.keltkey.totp.TotpSettings
import net.keltsch.keltkey.totp.TotpSource
import net.keltsch.keltkey.totp.counterBytes
import net.keltsch.keltkey.totp.expiresAt
import net.keltsch.keltkey.totp.timeStep
import net.keltsch.keltkey.totp.truncate
import javax.crypto.Mac

/**
 * A message of the add and check screens (totp-codes §13). [toList] leaves the add screens for the
 * Codes list (the Welcome gate refused, or the check key vanished).
 */
class AddError(@param:StringRes val text: Int, val toList: Boolean)

/**
 * Adding a code (totp-codes §7): the import of a scanned or typed entry, the pending entry between the
 * imports and the verdict, and the check screen's [CheckFlow] state (T12). Activity-scoped:
 * `MainActivity` creates it with `by viewModels`, so a rotation keeps the pending entry and the check
 * state, and `onStop`, the check prompt and the `FLAG_SECURE` expression reach this instance. Never
 * saved state: a process death loses the pending entry, and the next start removes its aliases (M11).
 *
 * **Leaving while an import runs (§7.3, R4.7).** Each import is its own [viewModelScope] job. Back and
 * [onBackground] increment [generation] and never cancel a running import, because cancelling would
 * leave the Keystore call half done. An import that returns under an older generation is stale: its
 * pending entry goes straight to `discard` and never becomes [pending].
 */
class AddCodeViewModel(
    private val importer: TotpImporter,
    private val totpSettings: TotpSettings,
    /** After *Code accepted* saved [PendingEntry]: `MainActivity` fetches a typed entry's site icon (§10.4). */
    private val onSaved: (PendingEntry) -> Unit,
    private val wallClock: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    /** Incremented by back and [onBackground]; an import started under an older value is stale. Main thread. */
    var generation: Int = 0
        private set

    private val _pending = MutableStateFlow<PendingEntry?>(null)

    /** The entry between its imports and the verdict; the check screen shows only while it is set (§7.1). */
    val pending: StateFlow<PendingEntry?> = _pending.asStateFlow()

    private val _check = MutableStateFlow<CheckState?>(null)

    /** The check screen's state (§7.6), set together with [pending]. */
    val check: StateFlow<CheckState?> = _check.asStateFlow()

    /** Whether the check screen shows a code (T16); an expired check code does not count. */
    val showsCode: StateFlow<Boolean> = _check.map { it?.code != null }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _busy = MutableStateFlow(false)

    /** An import or a save is running: the progress indicator, and the buttons that would start another. */
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    /** A *Code accepted* save is running; [leave] then leaves its aliases to it. Main thread. */
    private var saving = false

    private val _error = MutableStateFlow<AddError?>(null)

    /** The message to show once (§13); [errorShown] clears it. */
    val error: StateFlow<AddError?> = _error.asStateFlow()

    /**
     * The text screen's secret field. Held here rather than in saved state, so a rotation keeps it
     * without the secret ever entering a `Bundle`; cleared after the import and when the text screen is
     * left (§5.1, §7.4).
     */
    var secretText by mutableStateOf("")

    fun errorShown() {
        _error.value = null
    }

    /**
     * *Continue* on the text screen (§7.4): imports [source] for the check screen. The secret is zeroed
     * by `importForCheck` on every path; the start is undispatched, so its `use { }` is entered before
     * anything can cancel this job. The secret field is cleared once the import started.
     */
    fun startTyped(source: TotpSource, domain: String?) {
        if (_busy.value) {
            source.secret.destroy()
            return
        }
        val started = generation
        _busy.value = true
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            val result = try {
                importer.importForCheck(source, domain)
            } catch (e: TotpKeyException) {
                // TotpKeyStore and TotpImporter logged the cause.
                if (!CheckFlow.isStale(started, generation)) {
                    _busy.value = false
                    _error.value = importError(e.reason)
                }
                return@launch
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "TOTP: import for the check screen failed (${e.javaClass.simpleName})")
                if (!CheckFlow.isStale(started, generation)) {
                    _busy.value = false
                    _error.value = AddError(R.string.code_error_import, toList = false)
                }
                return@launch
            }
            if (CheckFlow.isStale(started, generation)) {
                Log.i(TAG, "TOTP: import finished after the user left; discarding it")
                importer.discard(result)
                return@launch
            }
            _busy.value = false
            _pending.value = result
            _check.value = CheckFlow.enter(result.strongBoxSucceeded)
        }
        secretText = ""
    }

    private fun importError(reason: TotpKeyException.Reason) = when (reason) {
        TotpKeyException.Reason.SOFTWARE -> AddError(R.string.code_error_software, toList = false)
        TotpKeyException.Reason.WELCOME_NOT_ACCEPTED -> AddError(R.string.code_error_internal, toList = true)
        else -> AddError(R.string.code_error_import, toList = false)
    }

    /** The alias whose code the check screen shows now, or null without a pending entry. */
    fun checkAlias(): String? {
        val p = _pending.value ?: return null
        return when (_check.value?.key) {
            CheckKey.STRONGBOX -> p.strongBoxAlias
            CheckKey.TEE -> p.teeAlias
            null -> null
        }
    }

    /** The check screen's automatic prompt starts (one per key, §7.6); a rotation does not repeat it. */
    fun autoPromptStarted() {
        _check.value = _check.value?.let(CheckFlow::autoPromptStarted)
    }

    /**
     * The check prompt for [alias] succeeded with [mac] (T7): reads the wall clock now, computes the code,
     * zeroes the HMAC output and shows the code. Returns false when the result no longer applies (the
     * user left or the key changed during the prompt) or no code could be computed. Main thread.
     */
    suspend fun codeShown(alias: String, startedGeneration: Int, mac: Mac): Boolean {
        val p = _pending.value ?: return false
        if (CheckFlow.isStale(startedGeneration, generation) || checkAlias() != alias) return false
        val now = wallClock()
        val step = timeStep(now, p.periodSeconds)
        val code = try {
            withContext(Dispatchers.IO) {
                val hmac = mac.doFinal(counterBytes(step))
                try {
                    truncate(hmac, p.digits)
                } finally {
                    hmac.fill(0)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "TOTP: check code for ${p.id.take(8)} failed (${e.javaClass.simpleName})")
            promptFailed()
            return false
        }
        if (CheckFlow.isStale(startedGeneration, generation) || checkAlias() != alias) return false
        val shown = ShownCode(code, expiresAt(step, p.periodSeconds), p.periodSeconds * 1000L)
        _check.value = _check.value?.let { CheckFlow.promptSucceeded(it, shown, now) }
        return true
    }

    /** The check prompt was cancelled or failed: *Show code*. */
    fun promptFailed() {
        _check.value = _check.value?.let(CheckFlow::promptFailed)
    }

    /** The check code [code] expired: *Show new code* (R4.6). Ignored when another code shows by now. */
    fun codeExpired(code: ShownCode) {
        val s = _check.value ?: return
        if (s.code === code) _check.value = CheckFlow.codeExpired(s)
    }

    /** The check key vanished before its prompt (§13): the message, then both aliases go and the list shows. */
    fun checkKeyMissing() {
        _error.value = AddError(R.string.code_error_import, toList = true)
        leave()
    }

    /**
     * *Code accepted* (M8): saves with the shown key, deletes the other alias, resets the algorithm's
     * counter after a StrongBox success (M9). A failed save shows `code_error_save` and keeps the check
     * screen with its aliases (§13).
     */
    fun accept() {
        val s = _check.value ?: return
        val p = _pending.value ?: return
        if (_busy.value) return
        val outcome = CheckFlow.accepted(s) ?: return
        val started = generation
        _busy.value = true
        saving = true
        viewModelScope.launch {
            val keep = if (outcome.keep == CheckKey.STRONGBOX) KeptKey.STRONGBOX else KeptKey.TEE
            try {
                importer.save(p, keep, outcome.lastShownAt)
                if (outcome.resetFailures) withContext(Dispatchers.IO) { totpSettings.recordStrongBoxAccepted(p.algorithm) }
            } catch (e: CancellationException) {
                saving = false
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "TOTP: saving ${p.id.take(8)} failed (${e.javaClass.simpleName})")
                saving = false
                if (CheckFlow.isStale(started, generation)) {
                    importer.discard(p)                         // the user left during the save
                } else {
                    _busy.value = false
                    _error.value = AddError(R.string.code_error_save, toList = false)
                }
                return@launch
            }
            saving = false
            if (!CheckFlow.isStale(started, generation)) _busy.value = false
            if (_pending.value === p) {
                _pending.value = null
                _check.value = null
            }
            onSaved(p)
        }
    }

    /**
     * *Code rejected, retry* on the StrongBox key (M8, M9): the StrongBox alias goes, the algorithm's
     * counter counts up, and the TEE key's code follows after a new prompt; at three the stop dialog
     * comes first (`CheckState.stopOffer`).
     */
    fun rejectRetry() {
        val s = _check.value ?: return
        val p = _pending.value ?: return
        if (_busy.value) return
        val retry = CheckFlow.rejectedRetry(s, totpSettings.failures(p.algorithm)) ?: return
        _pending.value = withoutStrongBox(p)
        _check.value = retry.state
        viewModelScope.launch {
            importer.discardStrongBox(p)
            withContext(Dispatchers.IO) { totpSettings.recordRetry(p.algorithm) }
        }
    }

    /** The stop dialog was answered: [stop] stops StrongBox for the entry's algorithm (M9); the TEE code follows. */
    fun stopOfferAnswered(stop: Boolean) {
        val s = _check.value ?: return
        val p = _pending.value ?: return
        if (stop) viewModelScope.launch(Dispatchers.IO) { totpSettings.stop(p.algorithm) }
        _check.value = CheckFlow.stopOfferAnswered(s)
    }

    /** *Code rejected, cancel* on the TEE key: both aliases go, nothing is saved (R4.5). */
    fun rejectCancel() {
        val s = _check.value ?: return
        if (_busy.value) return
        if (CheckFlow.rejectedCancel(s) != null) leave()
    }

    /**
     * Back on an add or check screen (§7.1, §7.3): a running import becomes stale (it is not cancelled),
     * a pending entry is discarded, and the secret field is cleared.
     */
    fun leave() {
        generation++
        _busy.value = false
        secretText = ""
        val p = _pending.value
        _pending.value = null
        _check.value = null
        // A running save is not undone: it keeps its key, or discards both aliases itself if it fails.
        if (p != null && !saving) viewModelScope.launch { importer.discard(p) }
    }

    /**
     * The app went to the background (`onStop`, not a configuration change; M8, T12): as back, but the
     * secret field keeps its text, so the user can fetch the next value from another app.
     */
    fun onBackground() {
        val secret = secretText
        leave()
        secretText = secret
    }

    private fun withoutStrongBox(p: PendingEntry) = PendingEntry(
        id = p.id,
        strongBoxAlias = null,
        teeAlias = p.teeAlias,
        teeLevel = p.teeLevel,
        issuer = p.issuer,
        userName = p.userName,
        algorithm = p.algorithm,
        digits = p.digits,
        periodSeconds = p.periodSeconds,
        origin = p.origin,
        domain = p.domain,
    )

    private companion object {
        const val TAG = "KeltKey"
    }
}

/** The shown name of a pending entry: its default name (T25), or [unnamed]. */
fun pendingName(p: PendingEntry, unnamed: String): String = EntryText.defaultCodeName(p.issuer, p.userName).ifBlank { unnamed }
