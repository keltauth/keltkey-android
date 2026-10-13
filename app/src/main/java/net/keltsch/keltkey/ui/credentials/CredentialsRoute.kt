package net.keltsch.keltkey.ui.credentials

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import net.keltsch.keltkey.data.CredentialEntity

/**
 * The credentials area: the list, and the detail screen of the selected passkey (design §10.1).
 * No navigation library — the existing state-driven composition is extended by one destination.
 */
@Composable
fun CredentialsRoute(
    items: List<CredentialItem>?,
    onDelete: (CredentialEntity) -> Unit,
    onRename: (CredentialEntity, String) -> Unit,
    onOpenSetup: () -> Unit,
) {
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val selected = items?.firstOrNull { it.entity.credentialId == selectedId }

    // The shown passkey can vanish by exactly two routes: deleted from the detail screen's top
    // bar, or replaced by insertReplacing on re-registration. A vanished Keystore key is NOT one
    // of them — that row stays, with hasKey = false, and the card re-renders as broken, so this
    // effect must never gain a hasKey clause.
    LaunchedEffect(items, selectedId) {
        if (selectedId != null && items != null && selected == null) selectedId = null
    }
    BackHandler(enabled = selected != null) { selectedId = null }

    if (selected != null) {
        CredentialDetailScreen(
            selected,
            onBack = { selectedId = null },
            onDelete = onDelete,
            onRename = { onRename(selected.entity, it) },
        )
    } else {
        CredentialListScreen(
            items,
            listState,
            onOpen = { selectedId = it.entity.credentialId },
            onOpenSetup = onOpenSetup,
        )
    }
}
