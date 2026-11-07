package app.keltkey.ui.codes

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import app.keltkey.R
import app.keltkey.ui.credentials.CODE_TEXTS
import app.keltkey.ui.credentials.KeltKeyTopBar
import app.keltkey.ui.credentials.ListSearchField
import app.keltkey.ui.credentials.PasskeyAction
import app.keltkey.ui.credentials.RecentlyDeletedHeader

/**
 * The Codes view (totp-codes §8.1, M12, M13, M28): the passkey list's layout with the code texts. [items]
 * is every entry in `sortCodes` order (null while loading); [sections] is what the query keeps, split
 * into the main list and the Recently deleted section; [sameNameDates] are the rows that show their
 * creation date. The search field sits outside the `LazyColumn`, pinned under the top bar. The bottom
 * navigation bar is this `Scaffold`'s slot (T14), and so is the "+" button that opens the add screens
 * (M35). The open row closes on an unclaimed tap anywhere on
 * this screen, at its expiry and when this screen leaves the composition (§8.2).
 */
@Composable
fun CodeListScreen(
    items: List<CodeItem>?,
    sections: CodeSections,
    sameNameDates: Set<String>,
    query: String,
    onQueryChange: (String) -> Unit,
    onSearchFocused: () -> Unit,
    listState: LazyListState,
    now: Long,
    trashExpanded: Boolean,
    trashToggles: Boolean,
    onToggleTrash: () -> Unit,
    /** The one open row (M14), or null. */
    open: OpenRow?,
    onTap: (CodeItem) -> Unit,
    onManage: (CodeItem) -> Unit,
    /** The copy control of the open row (M14, §9). */
    onCopy: (OpenRow.Code) -> Unit,
    /** A row or one of its controls claims the current tap (T15). */
    onClaimTap: () -> Unit,
    /** Every gesture's end anywhere on this screen; [tap] when it stayed within touch slop (T15). */
    onGestureEnded: (tap: Boolean) -> Unit,
    /** [open]'s code expired (M15). */
    onExpired: (OpenRow) -> Unit,
    /** This screen leaves the composition (§8.2); the caller ignores a configuration change. */
    onLeave: () -> Unit,
    onAction: (CodeItem, PasskeyAction) -> Unit,
    awaitDeleteNowEnded: suspend (String) -> Unit,
    /** The row that takes the focus (strongbox-self-test T14), or null. */
    focusRow: String?,
    /** KeltKey's window has the focus (no prompt in front); the focus request waits for it (T14). */
    windowFocused: Boolean,
    onFocusConsumed: () -> Unit,
    onOpenInfo: () -> Unit,
    /** The "+" button (M35). */
    onAdd: () -> Unit,
    /** Messages of the add screens that end on this list (§13). */
    snackbarHostState: SnackbarHostState,
    /** The "turned off" card above the search field (setup-settings-info-tabs §4); draws nothing while hidden. */
    offCard: @Composable () -> Unit,
    navigationBar: @Composable () -> Unit,
) {
    val currentOnLeave by rememberUpdatedState(onLeave)
    val currentOnGestureEnded by rememberUpdatedState(onGestureEnded)
    DisposableEffect(Unit) { onDispose { currentOnLeave() } }
    LaunchedEffect(open) {
        val code = open as? OpenRow.Code ?: return@LaunchedEffect
        delay(code.expiresAt - System.currentTimeMillis())       // wall clock, as the code's time step
        onExpired(code)
    }
    Scaffold(
        // Around the whole Scaffold (top bar, search field, list, navigation bar): an unclaimed tap
        // anywhere closes the open row (M14, T15). It observes in the Final pass and never consumes.
        modifier = Modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
                var tap = true
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Final)
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change == null) { tap = false; break }
                    if (!change.pressed) break
                    if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) tap = false
                }
                currentOnGestureEnded(tap)
            }
        },
        topBar = { KeltKeyTopBar(onOpenInfo) },
        bottomBar = navigationBar,
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add_code))
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            offCard()
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    items == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    items.isEmpty() -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.codes_empty), style = MaterialTheme.typography.bodyLarge)
                    }
                    else -> Column(Modifier.fillMaxSize()) {
                        ListSearchField(
                            query,
                            onQueryChange,
                            placeholder = stringResource(R.string.codes_search_hint),
                            clearText = stringResource(CODE_TEXTS.searchClear),
                            onFocused = onSearchFocused,
                            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
                        )
                        if (sections.nothingMatches) {
                            Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                                Text(stringResource(R.string.codes_search_no_match, query.trim()), style = MaterialTheme.typography.bodyLarge)
                            }
                        } else {
                            LazyColumn(
                                Modifier.weight(1f).fillMaxWidth(),
                                state = listState,
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                if (sections.noCodesOutsideTrash) item(key = CODES_EMPTY_KEY) {
                                    Text(stringResource(R.string.codes_empty), style = MaterialTheme.typography.bodyLarge)
                                }
                                items(sections.main, key = ::codeRowKey) {
                                    CodeRow(
                                        it,
                                        showsDate = it.entity.id in sameNameDates,
                                        now = now,
                                        open = open?.takeIf { o -> o.id == it.entity.id },
                                        onCopy = { (open as? OpenRow.Code)?.let(onCopy) },
                                        onTap = { onTap(it) },
                                        onManage = { onManage(it) },
                                        onClaim = onClaimTap,
                                        onAction = { action -> onAction(it, action) },
                                        awaitDeleteNowEnded = awaitDeleteNowEnded,
                                        requestFocus = focusRow == it.entity.id,
                                        windowFocused = windowFocused,
                                        onFocusConsumed = onFocusConsumed,
                                    )
                                }
                                if (sections.showsTrash) {
                                    item(key = CODES_TRASH_HEADER_KEY) {
                                        RecentlyDeletedHeader(
                                            stringResource(CODE_TEXTS.recentlyDeletedHeader, sections.trashCount),
                                            trashExpanded,
                                            trashToggles,
                                            onToggleTrash,
                                        )
                                    }
                                    if (trashExpanded) items(sections.recentlyDeleted, key = ::codeRowKey) {
                                        CodeRow(
                                            it,
                                            showsDate = it.entity.id in sameNameDates,
                                            now = now,
                                            open = open?.takeIf { o -> o.id == it.entity.id },
                                            onCopy = { (open as? OpenRow.Code)?.let(onCopy) },
                                            onTap = { onTap(it) },
                                            onManage = { onManage(it) },
                                            onClaim = onClaimTap,
                                            onAction = { action -> onAction(it, action) },
                                            awaitDeleteNowEnded = awaitDeleteNowEnded,
                                            requestFocus = focusRow == it.entity.id,
                                            windowFocused = windowFocused,
                                            onFocusConsumed = onFocusConsumed,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
