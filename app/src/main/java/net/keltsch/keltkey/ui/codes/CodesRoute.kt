package net.keltsch.keltkey.ui.codes

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch
import net.keltsch.keltkey.R
import net.keltsch.keltkey.totp.TotpAlgorithm
import net.keltsch.keltkey.ui.credentials.PasskeyAction
import net.keltsch.keltkey.ui.credentials.listCollator
import net.keltsch.keltkey.ui.credentials.trashHeaderToggles
import net.keltsch.keltkey.ui.credentials.trashSectionExpanded

/**
 * The Codes area (totp-codes §7.1, §8): the Codes list. No navigation library, as `CredentialsRoute`:
 * the state-driven composition shows one [CodesScreen] at a time; this one has [CodesScreen.LIST].
 * The search text and the trash expansion come from `MainActivity` (M13, T13).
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
    /** Returns once the entry's *Delete now* is no longer in progress (G1f-M28). */
    awaitDeleteNowEnded: suspend (String) -> Unit,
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

    CodeListScreen(
        sorted,
        sections,
        dates,
        query,
        onQueryChange = {
            onQueryChange(it)
            scope.launch { listState.scrollToItem(0) }
        },
        onSearchFocused = {},
        listState = listState,
        now = now,
        trashExpanded = trashSectionExpanded(trashExpanded, query),
        trashToggles = trashHeaderToggles(query),
        onToggleTrash = onToggleTrash,
        onTap = {},                                          // a row tap shows nothing yet (G5)
        onManage = {},
        onAction = onAction,
        awaitDeleteNowEnded = awaitDeleteNowEnded,
        onOpenInfo = onOpenInfo,
        stoppedAlgorithms = stoppedAlgorithms,
        onTryStrongBox = onTryStrongBox,
        navigationBar = navigationBar,
    )
}
