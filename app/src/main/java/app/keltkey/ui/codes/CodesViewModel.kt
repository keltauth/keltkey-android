package app.keltkey.ui.codes

import android.graphics.BitmapFactory
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.keltkey.data.DisplayNameCheck
import app.keltkey.data.DisplayNameRules
import app.keltkey.data.TotpEntity
import app.keltkey.data.TotpRepository
import app.keltkey.favicon.FaviconService
import app.keltkey.favicon.minSpinRemaining
import app.keltkey.favicon.monotonicMillis
import app.keltkey.provider.UserConfirmed
import app.keltkey.totp.DomainCheck
import app.keltkey.totp.EntryText
import app.keltkey.totp.TotpKeyStore
import app.keltkey.totp.counterBytes
import app.keltkey.totp.expiresAt
import app.keltkey.totp.timeStep
import app.keltkey.totp.truncate
import app.keltkey.ui.credentials.PromptOutcome
import app.keltkey.ui.credentials.deleteNowMarksAfter
import app.keltkey.ui.credentials.deleteNowMarksListed
import javax.crypto.Mac

/**
 * The Codes view's state (totp-codes §8, §10), activity-scoped: `MainActivity` creates it with
 * `by viewModels`, so its prompts and lifecycle callbacks reach the same instance the composition reads.
 */
class CodesViewModel(
    private val repository: TotpRepository,
    private val keyStore: TotpKeyStore,
    private val favicons: FaviconService,
    /** Monotonic clock of the refresh spinner's minimum spin. */
    private val clock: () -> Long = monotonicMillis,
    /** Wall clock for deleted_at, as `CredentialListViewModel`'s (passkey-trash §0.2). */
    private val wallClock: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    /**
     * Ids whose key was found missing or unloadable at use (T26): they show as broken at once and stay
     * broken for the lifetime of this view model, also where `containsAlias` still finds the alias (a key
     * that could not be loaded). Deleting such a code goes through the confirmation ([removeLeftover]).
     */
    private val lostKeys = MutableStateFlow(emptySet<String>())

    /**
     * Ids with a *Delete now* in progress (G1f-M28, T23), as `CredentialListViewModel.deletingNow`: the
     * prompt is open, or it was confirmed and the code is not yet gone from the list. Never saved state.
     */
    private val deletingNow = MutableStateFlow(emptySet<String>())

    private val _refreshing = MutableStateFlow(emptySet<String>())

    /** Ids whose manual icon refresh is in flight: the management header's spinner (§10.4). */
    val refreshing: StateFlow<Set<String>> = _refreshing.asStateFlow()

    /**
     * Every TOTP entry, null while loading: as `CredentialListViewModel.items`, the key check
     * (`containsAlias`) per row and the icon decoding run on IO; `hasKey` also needs the id outside
     * [lostKeys].
     */
    val items: StateFlow<List<CodeItem>?> = repository.observeAll()
        .map { rows -> rows.map { Checked(it, keyStore.containsAlias(it.keystoreAlias), it.icon?.let(::decodeIcon)) } }
        .flowOn(Dispatchers.IO)
        .combine(lostKeys) { rows, lost ->
            rows.map { CodeItem(it.entity, hasKey = it.hasKey && it.entity.id !in lost, icon = it.icon) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _open = MutableStateFlow<OpenRow?>(null)

    /**
     * The one open row (M14, T15), or null. Kept across a configuration change, because this view model
     * is activity-scoped (§8.2); never saved state, so a process death closes it.
     */
    val open: StateFlow<OpenRow?> = _open.asStateFlow()

    private val _focusRow = MutableStateFlow<String?>(null)

    /**
     * The row that takes the focus next (strongbox-self-test M16, T14), or null: set when a row opens with
     * a code and after the after-save dialog's *OK*; reset by [focusConsumed] once the row requested it.
     */
    val focusRow: StateFlow<String?> = _focusRow.asStateFlow()

    /** Moves the focus to [id]'s row (strongbox-self-test R11.6). */
    fun focusRow(id: String) {
        _focusRow.value = id
    }

    /** The row has requested the focus. */
    fun focusConsumed() {
        _focusRow.value = null
    }

    /** Whether a code is shown in the list (T16): an open row with a code; a destroyed row does not count. */
    val showsCode: StateFlow<Boolean> = _open.map { it is OpenRow.Code }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /**
     * Set by a row's click and long click and by the copy and "…" controls (T15); read and reset by
     * [gestureEnded] at the end of every gesture on the Codes list. Main thread only.
     */
    var tapClaimed: Boolean = false

    /**
     * A tap on [item]'s row (§8.2): closes the open row when it is the tapped one, opens a broken row
     * at once as *Key destroyed* (no prompt, no last use, no clipboard change, R14.5), and otherwise
     * returns [TapResult.Prompt] for `MainActivity` to show the prompt.
     */
    fun onRowTap(item: CodeItem): TapResult {
        val result = onRowTap(_open.value, item)
        when (result) {
            TapResult.Close -> closeOpen()
            is TapResult.OpenDestroyed -> openDestroyed(result.id)
            is TapResult.Prompt -> Unit
        }
        return result
    }

    /**
     * The prompt for [item] succeeded with [mac] (T7): reads the wall clock now, after the prompt, computes
     * the code of the current time step, zeroes the HMAC output, opens the row and stores the last use
     * (R7.6). Returns false, with the row closed, when no code could be computed or the entry vanished
     * during the prompt. Main thread.
     */
    suspend fun codeShown(item: CodeItem, mac: Mac): Boolean {
        val id = item.entity.id
        val current = items.value?.firstOrNull { it.entity.id == id } ?: run {
            Log.i(TAG, "TOTP: code ${id.take(8)} gone during its prompt; nothing shown")
            closeOpen()
            return false
        }
        val entity = current.entity
        val now = wallClock()
        val step = timeStep(now, entity.periodSeconds)
        val code = try {
            withContext(Dispatchers.IO) {
                val hmac = mac.doFinal(counterBytes(step))
                try {
                    truncate(hmac, entity.digits)
                } finally {
                    hmac.fill(0)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "TOTP: code computation for ${id.take(8)} failed (${e.javaClass.simpleName})")
            return false
        }
        _open.value = OpenRow.Code(
            id,
            code,
            expiresAt = expiresAt(step, entity.periodSeconds),
            periodMillis = entity.periodSeconds * 1000L,
            ghost = current.state.isGhost,
        )
        _focusRow.value = id
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repository.touch(id, now)
            } catch (e: Exception) {
                Log.w(TAG, "TOTP: last use of ${id.take(8)} not stored", e)     // the code still shows
            }
        }
        return true
    }

    /**
     * A link code was saved after its self-test (strongbox-self-test M14, T12): opens [id]'s row with
     * [code], the code from the self-test, as [codeShown] does, and stores the last use. Ignored when the
     * list no longer holds [id]. Main thread.
     */
    fun openWithCode(id: String, code: ShownCode) {
        val current = items.value?.firstOrNull { it.entity.id == id } ?: return
        _open.value = OpenRow.Code(
            id,
            code.code,
            expiresAt = code.expiresAt,
            periodMillis = code.periodMillis,
            ghost = current.state.isGhost,
        )
        _focusRow.value = id
        val now = wallClock()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repository.touch(id, now)
            } catch (e: Exception) {
                Log.w(TAG, "TOTP: last use of ${id.take(8)} not stored", e)     // the code still shows
            }
        }
    }

    /** Opens [id]'s row as *Key destroyed* (M37): nothing is computed, touched or cleared. */
    fun openDestroyed(id: String) {
        _open.value = OpenRow.Destroyed(id)
    }

    /** `initMac` found no key for [id] (T26): broken at once, and its row opens as destroyed. */
    fun keyMissing(id: String) {
        lostKeys.update { it + id }
        openDestroyed(id)
    }

    /** Closes the open row, if any. */
    fun closeOpen() {
        _open.value = null
    }

    /** The expiry of [expired] (M15): closes it unless another row has opened since. */
    fun closeExpired(expired: OpenRow) {
        if (_open.value === expired) closeOpen()
    }

    /**
     * The end of a gesture on the Codes list (T15): a [tap] (within touch slop) that no control claimed
     * closes the open row. The claim is always reset.
     */
    fun gestureEnded(tap: Boolean) {
        if (tap && !tapClaimed) closeOpen()
        tapClaimed = false
    }

    /** Closes the open row when its entry changed its state or vanished; called with every list emission. */
    fun closeOnChange(items: List<CodeItem>) {
        if (closesOnChange(_open.value, items)) closeOpen()
    }

    /** Makes the code a ghost (M20); its key stays. A ghost keeps its first clock. */
    fun moveToTrash(entity: TotpEntity) {
        val id8 = entity.id.take(8)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (repository.moveToTrash(entity.id, wallClock()) == 0) {
                    Log.i(TAG, "Trash: code $id8 gone or already in the trash")
                } else {
                    Log.i(TAG, "Trash: code $id8 moved to the trash")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Trash: code move to trash of $id8 failed", e)
            }
        }
    }

    /** Takes the code out of the trash. */
    fun restore(entity: TotpEntity) {
        val id8 = entity.id.take(8)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (repository.restore(entity.id) == 0) {
                    Log.i(TAG, "Trash: code $id8 gone")
                } else {
                    Log.i(TAG, "Trash: code $id8 restored")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Trash: code restore of $id8 failed", e)
            }
        }
    }

    /**
     * Removes a broken code's leftover row without a confirmation (M37). Refuses while the key exists:
     * a key is deleted for good only through [deleteForGood] (M22). That happens for a code shown broken
     * by [lostKeys] whose alias is still there (T26); [onKeyPresent] then runs on the main thread, so the
     * caller can ask for the confirmation instead.
     */
    fun removeLeftover(entity: TotpEntity, onKeyPresent: () -> Unit = {}) {
        val id8 = entity.id.take(8)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (keyStore.containsAlias(entity.keystoreAlias)) {
                    Log.i(TAG, "Trash: code $id8 still has its key; deleting it needs the confirmation")
                    withContext(Dispatchers.Main) { onKeyPresent() }
                    return@launch
                }
                if (repository.delete(entity) == 0) {
                    Log.i(TAG, "Trash: code $id8 already gone")
                } else {
                    Log.i(TAG, "Trash: code $id8 leftover removed")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Trash: code leftover removal of $id8 failed", e)
            }
        }
    }

    /** Deletes the key and the row for good, given the user's confirmation for this very code (M22). */
    fun deleteForGood(entity: TotpEntity, confirmed: UserConfirmed) {
        val id8 = entity.id.take(8)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (confirmed.credentialId != entity.id) {
                    Log.e(TAG, "Trash: confirmation for another code; refused")
                    deletingNow.update { it - entity.id }
                    return@launch
                }
                // A code purged during the prompt is gone already; its mark goes with it.
                if (repository.delete(entity) == 0) {
                    Log.i(TAG, "Trash: code $id8 already gone")
                } else {
                    Log.i(TAG, "Trash: code $id8 deleted for good")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Trash: code deletion of $id8 failed", e)
                deletingNow.update { it - entity.id }           // the ghost stays: its row goes back to rest
            }
        }
    }

    /** A *Delete now* prompt for [id] opens (G1f-M28). Main thread, before the prompt. */
    fun deleteNowStarted(id: String) {
        deletingNow.update { it + id }
    }

    /** [id]'s prompt ended; a confirmed deletion keeps its mark until the code is gone. */
    fun deleteNowEnded(id: String, outcome: PromptOutcome) {
        deletingNow.update { deleteNowMarksAfter(it, id, outcome) }
    }

    /** Drops the marks of codes no longer listed (T23); called with every list the screen shows. */
    fun forgetGoneDeleteNows(items: List<CodeItem>) {
        deletingNow.update { marks -> deleteNowMarksListed(marks, items.mapTo(HashSet()) { it.entity.id }) }
    }

    /** Suspends while [id] is marked; returns at once if it is not (G1f-M28). */
    suspend fun awaitDeleteNowEnded(id: String) {
        deletingNow.first { id !in it }
    }

    /**
     * The only write path for a code's user-entered name (M29, §10.3). [input] is the raw field text; it
     * is re-checked here and never logged. An empty name takes the default (`defaultCodeName`).
     */
    fun setDisplayName(entity: TotpEntity, input: String) {
        val id8 = entity.id.take(8)
        viewModelScope.launch(Dispatchers.IO) {
            if (entity.deletedAt != null) {
                Log.w(TAG, "rename refused: code is in the trash")    // R12.3, below the UI
                return@launch
            }
            val name = when (val c = DisplayNameRules.check(input)) {
                DisplayNameCheck.UseDefault -> EntryText.defaultCodeName(entity.issuer, entity.userName)
                is DisplayNameCheck.Valid -> c.name
                else -> {
                    Log.w(TAG, "rename refused: input violates the name rules")
                    return@launch
                }
            }
            try {
                if (repository.setDisplayName(entity.id, name) == 0) {
                    Log.i(TAG, "rename: code $id8 gone")
                }
            } catch (e: Exception) {
                Log.w(TAG, "rename of code $id8 failed", e)
            }
        }
    }

    /**
     * Sets or removes the code's domain (M30, §10.4): re-checked here with [EntryText.domain], refused
     * for a ghost; the write clears the icon, and a remaining domain gets one background favicon fetch.
     * [input] is never logged.
     */
    fun setDomain(entity: TotpEntity, input: String) {
        val id = entity.id
        val id8 = id.take(8)
        viewModelScope.launch(Dispatchers.IO) {
            if (entity.deletedAt != null) {
                Log.w(TAG, "domain refused: code is in the trash")    // R12.3, below the UI
                return@launch
            }
            val host = when (val c = EntryText.domain(input)) {
                DomainCheck.None -> null
                is DomainCheck.Valid -> c.host
                DomainCheck.Invalid -> {
                    Log.w(TAG, "domain refused: input violates the domain rules")
                    return@launch
                }
            }
            try {
                if (repository.setDomain(id, host) == 0) {
                    Log.i(TAG, "domain: code $id8 gone or in the trash")
                    return@launch
                }
            } catch (e: Exception) {
                Log.w(TAG, "domain of code $id8 failed", e)
                return@launch
            }
            host?.let { favicons.fetchOnce(it, id, FAVICON_LABEL) { png -> repository.setIcon(id, png) } }
        }
    }

    /**
     * One manual refresh of a code's icon, as `CredentialListViewModel.refreshIcon` (§10.4), called on the
     * main thread by the management header. Needs a domain; a tap while the same code is in flight is
     * ignored, and the spinner shows at least its minimum time.
     */
    fun refreshIcon(entity: TotpEntity) {
        val id = entity.id
        val host = entity.domain ?: return
        if (id in _refreshing.value) return                    // main thread
        _refreshing.update { it + id }
        viewModelScope.launch(Dispatchers.IO) {
            val started = clock()
            try {
                favicons.refresh(host, id, FAVICON_LABEL) { png -> repository.setIcon(id, png) } // never throws
            } finally {
                delay(minSpinRemaining(clock() - started))
                _refreshing.update { it - id }
            }
        }
    }

    /** One row before [lostKeys] applies. */
    private class Checked(val entity: TotpEntity, val hasKey: Boolean, val icon: ImageBitmap?)

    private companion object {
        const val TAG = "KeltKey"
        const val FAVICON_LABEL = "Favicon code"
    }
}

/** A corrupt blob gives null (KeltKey chip); not logged, because it would repeat on every emission. */
private fun decodeIcon(png: ByteArray): ImageBitmap? =
    try {
        BitmapFactory.decodeByteArray(png, 0, png.size)?.asImageBitmap()
    } catch (e: RuntimeException) {
        null
    }
