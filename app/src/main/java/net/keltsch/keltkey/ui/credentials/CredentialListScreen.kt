package net.keltsch.keltkey.ui.credentials

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import net.keltsch.keltkey.R
import net.keltsch.keltkey.data.scheduledDeletion
import net.keltsch.keltkey.totp.TotpAlgorithm

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CredentialListScreen(
    items: List<CredentialItem>?,
    sections: ListSections,
    query: String,
    onQueryChange: (String) -> Unit,
    listState: LazyListState,
    now: Long,
    trashExpanded: Boolean,
    trashToggles: Boolean,
    onToggleTrash: () -> Unit,
    onOpen: (CredentialItem) -> Unit,
    onAction: (CredentialItem, PasskeyAction) -> Unit,
    awaitDeleteNowEnded: suspend (String) -> Unit,
    onOpenInfo: () -> Unit,
    /** Hash algorithms with StrongBox stopped: the (i) control becomes a menu (totp-codes T23). */
    stoppedAlgorithms: List<TotpAlgorithm>,
    onTryStrongBox: (TotpAlgorithm) -> Unit,
    /** The bottom navigation bar (totp-codes T14): only the two list screens show it. */
    navigationBar: @Composable () -> Unit,
) {
    Scaffold(
        bottomBar = navigationBar,
        topBar = {
            TopAppBar(
                // In the title row rather than navigationIcon, so the logo gets no touch target.
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painterResource(R.drawable.ic_logo),
                            contentDescription = null,
                            modifier = Modifier.size(52.dp, 32.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.app_name))
                    }
                },
                actions = { InfoAction(stoppedAlgorithms, onOpenInfo, onTryStrongBox) },
            )
        },
    ) { padding ->
        when {
            items == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            items.isEmpty() -> Box(Modifier.fillMaxSize().padding(padding).padding(24.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.list_empty, stringResource(R.string.app_name)), style = MaterialTheme.typography.bodyLarge)
            }
            // Order and filter come from CredentialListOrder.kt: [items] is all passkeys, sorted;
            // [sections] (CredentialListSections.kt) is what the query keeps, split into the main list
            // and the Recently deleted section. The search field sits outside the LazyColumn, so it
            // stays pinned under the top bar while the list scrolls.
            else -> Column(Modifier.fillMaxSize().padding(padding)) {
                ListSearchField(
                    query,
                    onQueryChange,
                    placeholder = stringResource(R.string.search_hint),
                    clearText = stringResource(PASSKEY_TEXTS.searchClear),
                    onFocused = {},
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
                )
                if (sections.nothingMatches) {
                    Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.search_no_match, query.trim()), style = MaterialTheme.typography.bodyLarge)
                    }
                } else {
                    LazyColumn(
                        Modifier.weight(1f).fillMaxWidth(),
                        state = listState,
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (sections.noPasskeysOutsideTrash) item(key = EMPTY_KEY) {
                            Text(stringResource(R.string.list_empty, stringResource(R.string.app_name)), style = MaterialTheme.typography.bodyLarge)
                        }
                        items(sections.main, key = ::rowKey) { item ->
                            CredentialRow(item, now, onOpen = { onOpen(item) }, onAction = { onAction(item, it) }, awaitDeleteNowEnded)
                        }
                        if (sections.showsTrash) {
                            item(key = TRASH_HEADER_KEY) {
                                RecentlyDeletedHeader(
                                    stringResource(PASSKEY_TEXTS.recentlyDeletedHeader, sections.trashCount),
                                    trashExpanded,
                                    trashToggles,
                                    onToggleTrash,
                                )
                            }
                            if (trashExpanded) items(sections.recentlyDeleted, key = ::rowKey) { item ->
                                CredentialRow(item, now, onOpen = { onOpen(item) }, onAction = { onAction(item, it) }, awaitDeleteNowEnded)
                            }
                        }
                    }
                }
            }
        }
    }
}

// LazyColumn keys besides the credential ids; `§` never occurs in a base64url id (T21).
private const val EMPTY_KEY = "§empty"
private const val TRASH_HEADER_KEY = "§recently-deleted"

/**
 * Two lines (R2.1): the shared header with no trailing control plus, for a ghost, the full-opacity
 * `auto_delete` marker at the end, while the header is dimmed (passkey-trash M7, T13). `clickable`
 * before `padding`, so the whole padded row is the touch target (D7, M12). A broken passkey is
 * recognisable from the row alone: the prohibition sign over its chip (favicon-manual-refresh M10)
 * and its struck-through name (§8.5). The swipes and the custom accessibility actions come from
 * `PasskeyActions.kt` (T10); no state rule is written here. No swipe springs back before it acts: the
 * swipe that opens the biometric prompt stays swiped out while the prompt is open and goes back to rest
 * only when the view model's *Delete now* mark ends without a deletion (M28, T23); every other swipe's
 * row slides out and stays dismissed until the list's next emission moves or removes it (M27, T14). A
 * ghost's swipe towards the start is Delete now through `MainActivity.perform`, prompt included.
 */
@Composable
private fun CredentialRow(
    item: CredentialItem,
    now: Long,
    onOpen: () -> Unit,
    onAction: (PasskeyAction) -> Unit,
    awaitDeleteNowEnded: suspend (String) -> Unit,
) {
    val countdown = scheduledDeletion(item.entity.deletedAt, now)
    val ghostWords = countdown?.let { stringResource(PASSKEY_TEXTS.ghostRowA11y, countdownText(it, PASSKEY_TEXTS)) }
    val a11yActions = listRowActions(item.state).map { b ->
        CustomAccessibilityAction(stringResource(lookLabel(b.look, PASSKEY_TEXTS))) { onAction(b.action); true }
    }

    // The swipes and the held Delete-now swipe are the shared SwipeRow's (ListParts.kt, T18).
    SwipeRow(item.state, item.hasKey, item.entity.credentialId, onAction, awaitDeleteNowEnded) {
        Card(Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .semantics { customActions = a11yActions }
                    .clickable(onClick = onOpen)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CredentialHeader(
                    item, HeaderTrailing.None, IconAction.None,
                    modifier = Modifier.weight(1f).then(if (countdown != null) Modifier.alpha(GHOST_ALPHA) else Modifier),
                )
                if (ghostWords != null) {
                    Spacer(Modifier.width(8.dp))
                    Icon(painterResource(R.drawable.ic_auto_delete), contentDescription = ghostWords) // full opacity (M7)
                }
            }
        }
    }
}
