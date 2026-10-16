package net.keltsch.keltkey.ui.credentials

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxDefaults
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import net.keltsch.keltkey.R
import net.keltsch.keltkey.data.scheduledDeletion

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
    onOpenSetup: () -> Unit,
) {
    Scaffold(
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
                actions = {
                    IconButton(onClick = onOpenSetup) {
                        Icon(Icons.Filled.Info, contentDescription = stringResource(R.string.setup_and_warnings))
                    }
                },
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
                CredentialSearchField(
                    query,
                    onQueryChange,
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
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
                                RecentlyDeletedHeader(sections.trashCount, trashExpanded, trashToggles, onToggleTrash)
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

/** "Recently deleted (N)", one TalkBack heading; toggles unless a search forces it open (M22, M23, T18). */
@Composable
private fun RecentlyDeletedHeader(count: Int, expanded: Boolean, toggles: Boolean, onToggle: () -> Unit) {
    val stateWords = stringResource(if (expanded) R.string.section_expanded else R.string.section_collapsed)
    val clickLabel = stringResource(if (expanded) R.string.section_hide else R.string.section_show)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .then(if (toggles) Modifier.clickable(onClickLabel = clickLabel, onClick = onToggle) else Modifier)
            .semantics(mergeDescendants = true) { heading(); if (toggles) stateDescription = stateWords }
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.recently_deleted_header, count),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f),
        )
        if (toggles) Icon(if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null)
    }
}

/** Always visible, single line; filters from the first character, IME Search only hides the keyboard. */
@Composable
private fun CredentialSearchField(query: String, onQueryChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val keyboardController = LocalSoftwareKeyboardController.current
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier,
        singleLine = true,
        placeholder = { Text(stringResource(R.string.search_hint)) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.search_clear))
                }
            }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
    )
}

private const val GHOST_ALPHA = 0.6f // M7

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
    val endToStart = swipeEndToStart(item.state)
    val startToEnd = swipeStartToEnd(item.state)
    val currentEndToStart by rememberUpdatedState(endToStart)
    val currentStartToEnd by rememberUpdatedState(startToEnd)
    val currentOnAction by rememberUpdatedState(onAction)
    val currentHasKey by rememberUpdatedState(item.hasKey)
    val currentAwaitDeleteNowEnded by rememberUpdatedState(awaitDeleteNowEnded)
    val id = item.entity.credentialId // the item's key (T21): fixed for this row
    // `remember`, not `rememberSwipeToDismissBoxState()` (a `rememberSaveable`): the LazyColumn keeps a
    // removed key's saved state until the next onSaveInstanceState, so a dismissed state would come back
    // with the key — a restored row already dismissed, firing its action again, and the passkey would
    // flap between the two parts (T22). Each (id, part) item starts settled and owns its state alone.
    val threshold = SwipeToDismissBoxDefaults.positionalThreshold
    val swipe = remember { SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled, threshold) }
    val dispatch = remember { SwipeDispatch() }
    val scope = rememberCoroutineScope()
    val countdown = scheduledDeletion(item.entity.deletedAt, now)
    val ghostWords = countdown?.let { stringResource(R.string.ghost_row_a11y, countdownText(it)) }
    val a11yActions = listRowActions(item.state).map { b ->
        CustomAccessibilityAction(stringResource(lookLabel(b.look))) { onAction(b.action); true }
    }

    SwipeToDismissBox(
        state = swipe,
        backgroundContent = { SwipeBackground(swipe.dismissDirection, endToStart, startToEnd) },
        enableDismissFromStartToEnd = startToEnd != null,
        // End-to-start is enabled for every state (M3), so it and gesturesEnabled keep their default `true`.
        onDismiss = { value ->
            val action = when (value) {
                SwipeToDismissBoxValue.EndToStart -> currentEndToStart
                SwipeToDismissBoxValue.StartToEnd -> currentStartToEnd
                SwipeToDismissBoxValue.Settled -> null
            }
            // Called once the row has settled off-screen (T14). No swipe springs back before it acts. The
            // swipe that opens the prompt stays out, red with `delete_forever`, while the prompt is open:
            // `MainActivity.perform` marks the passkey in the view model before it opens the prompt, and
            // the row waits for that mark to end (M28, T23). A confirmed deletion keeps the mark until the
            // passkey is gone, so the row leaves with it; any other end (cancel, error, lockout, the
            // activity stopped or destroyed) clears it and the row goes back to rest. A mark that never
            // started — a second prompt refused — ends at once, so the row cannot stay out. Every other
            // swipe acts at once and its row stays dismissed until its Room emission moves it to the other
            // section (a new key, settled, T21) or removes it. `dispatch`: a repeated call for the same
            // dismissal does nothing (T22).
            when {
                action == null -> scope.launch { swipe.reset() }
                !dispatch.claim() -> Unit
                swipeHeldDuringPrompt(action, currentHasKey) -> {
                    currentOnAction(action)
                    scope.launch {
                        try {
                            currentAwaitDeleteNowEnded(id)
                            swipe.reset()
                        } finally {
                            dispatch.release()
                        }
                    }
                }
                else -> currentOnAction(action)
            }
        },
    ) {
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

/** The words of a custom action; the same strings as the card's top-bar actions (T20). */
@StringRes
private fun lookLabel(look: ButtonLook): Int = when (look) {
    ButtonLook.DELETE -> R.string.delete
    ButtonLook.RESTORE -> R.string.restore
    ButtonLook.DELETE_NOW -> R.string.delete_now
}

/** Drawn only for an enabled direction while dragging; the custom actions carry the words. */
@Composable
private fun RowScope.SwipeBackground(direction: SwipeToDismissBoxValue, endToStart: PasskeyAction?, startToEnd: PasskeyAction?) {
    val action = when (direction) {
        SwipeToDismissBoxValue.EndToStart -> endToStart
        SwipeToDismissBoxValue.StartToEnd -> startToEnd
        SwipeToDismissBoxValue.Settled -> null
    } ?: return
    val restore = action == PasskeyAction.RESTORE
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxSize().clip(CardDefaults.shape)
            .background(if (restore) scheme.secondaryContainer else scheme.errorContainer)
            .padding(horizontal = 20.dp),
        contentAlignment = if (direction == SwipeToDismissBoxValue.EndToStart) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Icon(
            when (action) {
                PasskeyAction.MOVE_TO_TRASH -> rememberVectorPainter(Icons.Filled.Delete)
                PasskeyAction.DELETE_FOR_GOOD -> painterResource(R.drawable.ic_delete_forever)
                PasskeyAction.RESTORE -> painterResource(R.drawable.ic_restore_from_trash)
            },
            contentDescription = null,                                   // the custom actions carry the words
            tint = if (restore) scheme.onSecondaryContainer else scheme.onErrorContainer,
        )
    }
}
