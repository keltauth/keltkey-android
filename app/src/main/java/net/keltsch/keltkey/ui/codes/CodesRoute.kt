package net.keltsch.keltkey.ui.codes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.rememberLazyListState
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
import net.keltsch.keltkey.R
import net.keltsch.keltkey.data.TotpEntity
import net.keltsch.keltkey.totp.TotpAlgorithm
import net.keltsch.keltkey.ui.credentials.PasskeyAction
import net.keltsch.keltkey.ui.credentials.listCollator
import net.keltsch.keltkey.ui.credentials.trashHeaderToggles
import net.keltsch.keltkey.ui.credentials.trashSectionExpanded

/**
 * The Codes area (totp-codes §7.1, §8, §10.3): the Codes list and the management screen of the
 * selected code. No navigation library, as `CredentialsRoute`: the state-driven composition shows one
 * [CodesScreen] at a time ([CodesScreen.LIST], [CodesScreen.DETAIL]); the selected id is kept here
 * (G1). The search text and the trash expansion come from `MainActivity` (M13, T13), the open row from
 * `CodesViewModel` (§8.2).
 */
@Composable
fun CodesRoute(
    items: List<CodeItem>?,
    now: Long,
    query: String,
    onQueryChange: (String) -> Unit,
    trashExpanded: Boolean,
    onToggleTrash: () -> Unit,
    onAction: (CodeItem, PasskeyAction) -> Unit,
    /** The one open row of the Codes list (M14), or null. */
    open: OpenRow?,
    /** A tap on a row (§8.2); the row has claimed the tap already. */
    onTap: (CodeItem) -> Unit,
    /** The open row's copy control (§9). */
    onCopy: (OpenRow.Code) -> Unit,
    onClaimTap: () -> Unit,
    onGestureEnded: (tap: Boolean) -> Unit,
    onExpired: (OpenRow) -> Unit,
    /** Closes the open row: focusing the search field (§8.2). */
    onCloseOpen: () -> Unit,
    /** The Codes list leaves the composition (§8.2); `MainActivity` ignores a configuration change. */
    onLeave: () -> Unit,
    /** Returns once the entry's *Delete now* is no longer in progress (G1f-M28). */
    awaitDeleteNowEnded: suspend (String) -> Unit,
    onRename: (TotpEntity, String) -> Unit,
    onSetDomain: (TotpEntity, String) -> Unit,
    onRefreshIcon: (TotpEntity) -> Unit,
    refreshing: Set<String>,
    onOpenInfo: () -> Unit,
    stoppedAlgorithms: List<TotpAlgorithm>,
    onTryStrongBox: (TotpAlgorithm) -> Unit,
    navigationBar: @Composable () -> Unit,
) {
    val listState = rememberLazyListState()
    val unnamed = stringResource(R.string.code_unnamed)
    val locale = LocalConfiguration.current.locales[0]
    val collator = remember(locale) { listCollator(locale) }
    val sorted = remember(items, unnamed, collator) { items?.let { sortCodes(it, unnamed, collator) } }
    val dates = remember(sorted, unnamed, collator) { sameNameDates(sorted.orEmpty(), unnamed, collator) }
    val sections = remember(sorted, query) { codeSections(sorted.orEmpty(), query) }
    val scope = rememberCoroutineScope()
    var screen by rememberSaveable { mutableStateOf(CodesScreen.LIST) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = items?.firstOrNull { it.entity.id == selectedId }

    // As CredentialsRoute's: the shown code vanishes when it is deleted for good (Delete on a broken
    // code, Delete now) or purged; moving to the trash and restoring keep the row. A vanished Keystore
    // key is not one of them: the row stays with hasKey = false and the screen re-renders as broken.
    LaunchedEffect(items, selectedId) {
        if (selectedId != null && items != null && selected == null) {
            selectedId = null
            screen = CodesScreen.LIST
        }
    }
    val shown = selected?.takeIf { screen == CodesScreen.DETAIL }
    BackHandler(enabled = shown != null) { screen = CodesScreen.LIST; selectedId = null }

    if (shown != null) {
        CodeDetailScreen(
            shown,
            now,
            onBack = { screen = CodesScreen.LIST; selectedId = null },
            onAction = { onAction(shown, it) },
            onRename = { onRename(shown.entity, it) },
            onSetDomain = { onSetDomain(shown.entity, it) },
            refreshing = shown.entity.id in refreshing,
            onRefreshIcon = { onRefreshIcon(shown.entity) },
        )
    } else {
        CodeListScreen(
            sorted,
            sections,
            dates,
            query,
            onQueryChange = {
                onQueryChange(it)
                scope.launch { listState.scrollToItem(0) }
            },
            onSearchFocused = onCloseOpen,
            listState = listState,
            now = now,
            trashExpanded = trashSectionExpanded(trashExpanded, query),
            trashToggles = trashHeaderToggles(query),
            onToggleTrash = onToggleTrash,
            open = open,
            onTap = onTap,
            onCopy = onCopy,
            onManage = { selectedId = it.entity.id; screen = CodesScreen.DETAIL },
            onClaimTap = onClaimTap,
            onGestureEnded = onGestureEnded,
            onExpired = onExpired,
            onLeave = onLeave,
            onAction = onAction,
            awaitDeleteNowEnded = awaitDeleteNowEnded,
            onOpenInfo = onOpenInfo,
            stoppedAlgorithms = stoppedAlgorithms,
            onTryStrongBox = onTryStrongBox,
            navigationBar = navigationBar,
        )
    }
}
