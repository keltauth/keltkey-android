package net.keltsch.keltkey.ui.credentials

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
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import net.keltsch.keltkey.data.CredentialEntity
import net.keltsch.keltkey.data.CredentialRepository
import net.keltsch.keltkey.data.DisplayNameRules
import net.keltsch.keltkey.favicon.FaviconService
import net.keltsch.keltkey.favicon.minSpinRemaining
import net.keltsch.keltkey.favicon.monotonicMillis
import net.keltsch.keltkey.keystore.HardwareKeyStore

/**
 * A credential row, whether its Keystore key still exists (shown as broken if not), and its stored
 * favicon decoded off the main thread (null = none or undecodable: the KeltKey chip is shown).
 */
class CredentialItem(val entity: CredentialEntity, val hasKey: Boolean, val icon: ImageBitmap?)

class CredentialListViewModel(
    private val repository: CredentialRepository,
    private val keyStore: HardwareKeyStore,
    private val favicons: FaviconService,
    private val clock: () -> Long = monotonicMillis,
) : ViewModel() {

    private val _refreshing = MutableStateFlow(emptySet<String>())

    /** Credential ids whose manual icon refresh is in flight: the detail header's spinner (T5). */
    val refreshing: StateFlow<Set<String>> = _refreshing.asStateFlow()

    /** null while loading. */
    val items: StateFlow<List<CredentialItem>?> = repository.observeAll()
        .map { rows ->
            rows.map {
                CredentialItem(it, hasKey = keyStore.containsAlias(it.keystoreAlias), icon = it.icon?.let(::decodeIcon))
            }
        }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Deletes the Keystore key and the row. */
    fun delete(entity: CredentialEntity) {
        viewModelScope.launch(Dispatchers.IO) { repository.delete(entity) }
    }

    /**
     * The only write path for user-entered names (favicon-display-name T13). [input] is the raw field
     * text; it is re-checked here and never logged.
     */
    fun setDisplayName(entity: CredentialEntity, input: String) {
        viewModelScope.launch(Dispatchers.IO) {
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
    fun refreshIcon(entity: CredentialEntity) {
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
