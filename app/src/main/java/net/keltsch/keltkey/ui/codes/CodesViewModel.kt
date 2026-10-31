package net.keltsch.keltkey.ui.codes

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import net.keltsch.keltkey.data.TotpEntity
import net.keltsch.keltkey.data.TotpRepository
import net.keltsch.keltkey.totp.TotpKeyStore

/**
 * The Codes view's state (totp-codes §8, §10), activity-scoped: `MainActivity` creates it with
 * `by viewModels`, so its prompts and lifecycle callbacks reach the same instance the composition reads.
 */
class CodesViewModel(
    repository: TotpRepository,
    private val keyStore: TotpKeyStore,
) : ViewModel() {

    /**
     * Ids whose key was found missing at use (T26): they show as broken at once, before the list's next
     * emission re-checks the Keystore.
     */
    private val lostKeys = MutableStateFlow(emptySet<String>())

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

    /** One row before [lostKeys] applies. */
    private class Checked(val entity: TotpEntity, val hasKey: Boolean, val icon: ImageBitmap?)
}

/** A corrupt blob gives null (KeltKey chip); not logged, because it would repeat on every emission. */
private fun decodeIcon(png: ByteArray): ImageBitmap? =
    try {
        BitmapFactory.decodeByteArray(png, 0, png.size)?.asImageBitmap()
    } catch (e: RuntimeException) {
        null
    }
