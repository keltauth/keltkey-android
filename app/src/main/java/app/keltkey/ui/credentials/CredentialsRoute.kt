package app.keltkey.ui.credentials

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch
import app.keltkey.R
import app.keltkey.data.CredentialEntity

/**
 * The credentials area: the list, and the detail screen of the selected passkey (design §10.1).
 * No navigation library — the existing state-driven composition is extended by one destination.
 */
@Composable
fun CredentialsRoute(
    items: List<CredentialItem>?,
    now: Long,
    onAction: (CredentialItem, PasskeyAction) -> Unit,
    /** Returns once the credential's *Delete now* is no longer in progress (M28). */
    awaitDeleteNowEnded: suspend (String) -> Unit,
    onRename: (CredentialEntity, String) -> Unit,
    onRefreshIcon: (CredentialEntity, confirmed: Boolean) -> Unit,
    refreshing: Set<String>,
    /** *Confirm before downloading a site icon* and its turning off by the ticked box (network-on-request M3, §4.3). */
    confirmIconTaps: Boolean,
    onSkipIconTapConfirmation: () -> Unit,
    onOpenInfo: () -> Unit,
    /**
     * The search text and the trash section's expansion, hoisted into `MainActivity` above its screen
     * switch, so a view switch and the Info page keep them; saveable there, never persisted, so a fresh
     * app start is empty and collapsed (M23, T19; totp-codes M13, T13).
     */
    query: String,
    onQueryChange: (String) -> Unit,
    trashExpanded: Boolean,
    onToggleTrash: () -> Unit,
    /** The "turned off" card of the list (setup-settings-info-tabs §4). */
    offCard: @Composable () -> Unit,
    navigationBar: @Composable () -> Unit,
    /** The main views' shared Snackbar state (network-on-request T19), drawn by the list only. */
    snackbarHostState: SnackbarHostState,
) {
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val unnamed = stringResource(R.string.unnamed_account)
    val locale = LocalConfiguration.current.locales[0]
    val collator = remember(locale) { listCollator(locale) }
    val sorted = remember(items, unnamed, collator) { items?.let { sortForList(it, unnamed, collator) } }
    val sections = remember(sorted, query) { listSections(sorted.orEmpty(), query) }
    val scope = rememberCoroutineScope()
    val selected = items?.firstOrNull { it.entity.credentialId == selectedId }

    // The shown passkey can vanish by three routes: deleted for good (*Delete* on a broken
    // passkey, *Delete now*), purged after its 30 days, or replaced by insertReplacing on
    // re-registration. Moving to the trash and restoring keep the row. A vanished Keystore key is
    // NOT one of them — that row stays, with hasKey = false, and the card re-renders as broken, so this
    // effect must never gain a hasKey clause.
    LaunchedEffect(items, selectedId) {
        if (selectedId != null && items != null && selected == null) selectedId = null
    }
    BackHandler(enabled = selected != null) { selectedId = null }

    if (selected != null) {
        CredentialDetailScreen(
            selected,
            now,
            onBack = { selectedId = null },
            onAction = { onAction(selected, it) },
            onRename = { onRename(selected.entity, it) },
            refreshing = selected.entity.credentialId in refreshing,
            onRefreshIcon = { confirmed -> onRefreshIcon(selected.entity, confirmed) },
            confirmIconTaps = confirmIconTaps,
            onSkipIconTapConfirmation = onSkipIconTapConfirmation,
        )
    } else {
        CredentialListScreen(
            sorted,
            sections,
            query,
            onQueryChange = {
                onQueryChange(it)
                scope.launch { listState.scrollToItem(0) }
            },
            listState = listState,
            now = now,
            trashExpanded = trashSectionExpanded(trashExpanded, query),
            trashToggles = trashHeaderToggles(query),
            onToggleTrash = onToggleTrash,
            onOpen = { selectedId = it.entity.credentialId },
            onAction = onAction,
            awaitDeleteNowEnded = awaitDeleteNowEnded,
            onOpenInfo = onOpenInfo,
            offCard = offCard,
            navigationBar = navigationBar,
            snackbarHostState = snackbarHostState,
        )
    }
}
