package net.keltsch.keltkey.ui.credentials

import android.graphics.BitmapFactory
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import net.keltsch.keltkey.data.CredentialEntity
import net.keltsch.keltkey.data.CredentialRepository
import net.keltsch.keltkey.data.DisplayNameRules
import net.keltsch.keltkey.keystore.HardwareKeyStore

/**
 * A credential row, whether its Keystore key still exists (shown as broken if not), and its stored
 * favicon decoded off the main thread (null = none or undecodable: the KeltKey chip is shown).
 */
class CredentialItem(val entity: CredentialEntity, val hasKey: Boolean, val icon: ImageBitmap?)

class CredentialListViewModel(
    private val repository: CredentialRepository,
    private val keyStore: HardwareKeyStore,
) : ViewModel() {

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
