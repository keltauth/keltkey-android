package net.keltsch.keltkey.ui.credentials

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
import net.keltsch.keltkey.keystore.HardwareKeyStore

/** A credential row plus whether its Keystore key still exists ("Broken – delete" if not). */
class CredentialItem(val entity: CredentialEntity, val hasKey: Boolean)

class CredentialListViewModel(
    private val repository: CredentialRepository,
    private val keyStore: HardwareKeyStore,
) : ViewModel() {

    /** null while loading. */
    val items: StateFlow<List<CredentialItem>?> = repository.observeAll()
        .map { rows -> rows.map { CredentialItem(it, hasKey = keyStore.containsAlias(it.keystoreAlias)) } }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Deletes the Keystore key and the row. */
    fun delete(entity: CredentialEntity) {
        viewModelScope.launch(Dispatchers.IO) { repository.delete(entity) }
    }
}
