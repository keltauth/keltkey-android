package app.keltkey.ui.credentials

import android.graphics.BitmapFactory
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import app.keltkey.data.CredentialEntity
import app.keltkey.data.CredentialRepository
import app.keltkey.data.DisplayNameRules
import app.keltkey.data.inTrash
import app.keltkey.favicon.FaviconService
import app.keltkey.favicon.minSpinRemaining
import app.keltkey.favicon.monotonicMillis
import app.keltkey.keystore.HardwareKeyStore
import app.keltkey.provider.UserConfirmed

/**
 * A credential row, whether its Keystore key still exists (shown as broken if not), and its stored
 * favicon decoded off the main thread (null = none or undecodable: the KeltKey chip is shown).
 */
class CredentialItem(val entity: CredentialEntity, val hasKey: Boolean, val icon: ImageBitmap?) {
    /** Working, broken, ghost or broken ghost (passkey-trash T10). */
    val state: PasskeyState get() = PasskeyState.of(hasKey, entity.deletedAt)
}

class CredentialListViewModel(
    private val repository: CredentialRepository,
    private val keyStore: HardwareKeyStore,
    private val favicons: FaviconService,
    /** Whether *Confirm before downloading a site icon* is on (network-on-request M3, T4). */
    private val confirmIconTaps: () -> Boolean,
    private val clock: () -> Long = monotonicMillis,
    /** Wall clock for deleted_at (passkey-trash §0.2); [clock] is the monotonic spinner clock. */
    private val wallClock: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val _refreshing = MutableStateFlow(emptySet<String>())

    /** Credential ids whose manual icon refresh is in flight: the detail header's spinner (T5). */
    val refreshing: StateFlow<Set<String>> = _refreshing.asStateFlow()

    /**
     * Credential ids with a *Delete now* in progress (passkey-trash M28, T23): the prompt is open, or it
     * was confirmed and the passkey is not yet gone from the list. The one source of a held row, kept
     * here and never in saved state (T22): it outlives a rotation, not the process.
     */
    private val deletingNow = MutableStateFlow(emptySet<String>())

    /** null while loading. */
    val items: StateFlow<List<CredentialItem>?> = repository.observeAll()
        .map { rows ->
            rows.map {
                CredentialItem(it, hasKey = keyStore.containsAlias(it.keystoreAlias), icon = it.icon?.let(::decodeIcon))
            }
        }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Makes the passkey a ghost (passkey-trash M1); its key stays. A ghost keeps its first clock (T3). */
    fun moveToTrash(entity: CredentialEntity) {
        val id8 = entity.credentialId.take(8)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (repository.moveToTrash(entity.credentialId, wallClock()) == 0) {
                    Log.i(TAG, "Trash: $id8 gone or already in the trash")
                } else {
                    Log.i(TAG, "Trash: $id8 moved to the trash")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Trash: move to trash of $id8 failed", e)
            }
        }
    }

    /** Takes the passkey out of the trash (M13). */
    fun restore(entity: CredentialEntity) {
        val id8 = entity.credentialId.take(8)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (repository.restore(entity.credentialId) == 0) {
                    Log.i(TAG, "Trash: $id8 gone")
                } else {
                    Log.i(TAG, "Trash: $id8 restored")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Trash: restore of $id8 failed", e)
            }
        }
    }

    /**
     * Removes a broken passkey's leftover row without a confirmation (M5). Refuses while the key
     * exists: a working key is deleted for good only through [deleteForGood] (T12).
     */
    fun removeLeftover(entity: CredentialEntity) {
        val id8 = entity.credentialId.take(8)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (keyStore.containsAlias(entity.keystoreAlias)) {
                    Log.w(TAG, "Trash: $id8 still has its key; not deleted without confirmation")
                    return@launch
                }
                if (repository.delete(entity) == 0) {
                    Log.i(TAG, "Trash: $id8 already gone")
                } else {
                    Log.i(TAG, "Trash: $id8 leftover removed")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Trash: leftover removal of $id8 failed", e)
            }
        }
    }

    /** Deletes the key and the row for good, given the user's confirmation for this very passkey (M5, T12). */
    fun deleteForGood(entity: CredentialEntity, confirmed: UserConfirmed) {
        val id8 = entity.credentialId.take(8)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (confirmed.credentialId != entity.credentialId) {
                    Log.e(TAG, "Trash: confirmation for another passkey; refused")
                    deletingNow.update { it - entity.credentialId }
                    return@launch
                }
                // A passkey purged or replaced during the prompt is gone already; its mark goes with it.
                if (repository.delete(entity) == 0) {
                    Log.i(TAG, "Trash: $id8 already gone")
                } else {
                    Log.i(TAG, "Trash: $id8 deleted for good")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Trash: deletion of $id8 failed", e)
                deletingNow.update { it - entity.credentialId } // the ghost stays: its row goes back to rest
            }
        }
    }

    /** A *Delete now* prompt for [id] opens (M28). Main thread, before the prompt. */
    fun deleteNowStarted(id: String) {
        deletingNow.update { it + id }
    }

    /** [id]'s prompt ended (M28); a confirmed deletion keeps its mark until the passkey is gone. */
    fun deleteNowEnded(id: String, outcome: PromptOutcome) {
        deletingNow.update { deleteNowMarksAfter(it, id, outcome) }
    }

    /** Drops the marks of passkeys no longer listed (T23); called with every list the screen shows. */
    fun forgetGoneDeleteNows(items: List<CredentialItem>) {
        deletingNow.update { marks -> deleteNowMarksListed(marks, items.mapTo(HashSet()) { it.entity.credentialId }) }
    }

    /** Suspends while [id] is marked; returns at once if it is not (M28). */
    suspend fun awaitDeleteNowEnded(id: String) {
        deletingNow.first { id !in it }
    }

    /**
     * The only write path for user-entered names (favicon-display-name T13). [input] is the raw field
     * text; it is re-checked here and never logged.
     */
    fun setDisplayName(entity: CredentialEntity, input: String) {
        viewModelScope.launch(Dispatchers.IO) {
            if (entity.inTrash) {
                Log.w(TAG, "rename refused: passkey is in the trash") // M14, below the UI
                return@launch
            }
            val name = DisplayNameRules.resolve(input, entity.rpId, entity.rpName)
            if (name == null) {
                Log.w(TAG, "rename refused: input violates the name rules")
                return@launch
            }
            try {
                if (repository.setDisplayName(entity.credentialId, name) == 0) {
                    Log.i(TAG, "rename: ${entity.credentialId.take(8)} gone")
                }
            } catch (e: Exception) {
                Log.w(TAG, "rename of ${entity.credentialId.take(8)} failed", e)
            }
        }
    }

    /**
     * One manual refresh (M1, M2), called on the main thread by the detail header's chip. A tap while
     * the same credential is in flight is ignored — the spinner is that state (M4). Different
     * credentials refresh independently; the fetcher is stateless and thread-safe (G1d-T19).
     */
    fun refreshIcon(entity: CredentialEntity, confirmed: Boolean) {
        // The owner of "no tap download without a confirmation while the setting is on" (network-on-request T4);
        // the UI only asks, and every caller states whether the user confirmed.
        if (confirmIconTaps() && !confirmed) { Log.w(TAG, "icon refresh refused: not confirmed"); return }
        val id = entity.credentialId
        if (id in _refreshing.value) return                    // main thread; see below
        _refreshing.update { it + id }
        viewModelScope.launch(Dispatchers.IO) {
            val started = clock()
            try {
                favicons.refresh(id, entity.rpId)              // never throws; logs the outcome
            } finally {
                delay(minSpinRemaining(clock() - started))     // the spinner must have been seen (M6)
                _refreshing.update { it - id }                 // atomic: see below
            }
        }
    }

    private companion object {
        const val TAG = "KeltKey"
    }
}

/** A corrupt blob gives null (KeltKey chip); not logged, because it would repeat on every emission. */
private fun decodeIcon(png: ByteArray): ImageBitmap? =
    try {
        BitmapFactory.decodeByteArray(png, 0, png.size)?.asImageBitmap()
    } catch (e: RuntimeException) {
        null
    }
