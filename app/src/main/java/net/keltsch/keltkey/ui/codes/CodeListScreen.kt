package net.keltsch.keltkey.ui.codes

import androidx.compose.foundation.Image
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import net.keltsch.keltkey.R
import net.keltsch.keltkey.totp.TotpAlgorithm
import net.keltsch.keltkey.ui.credentials.CODE_TEXTS
import net.keltsch.keltkey.ui.credentials.InfoAction
import net.keltsch.keltkey.ui.credentials.ListSearchField
import net.keltsch.keltkey.ui.credentials.PasskeyAction
import net.keltsch.keltkey.ui.credentials.RecentlyDeletedHeader

/**
 * The Codes view (totp-codes §8.1, M12, M13, M28): the passkey list's layout with the code texts. [items]
 * is every entry in `sortCodes` order (null while loading); [sections] is what the query keeps, split
 * into the main list and the Recently deleted section; [sameNameDates] are the rows that show their
 * creation date. The search field sits outside the `LazyColumn`, pinned under the top bar. The bottom
 * navigation bar is this `Scaffold`'s slot (T14).
 */
@OptIn(ExperimentalMaterial3Api::class)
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
    onTap: (CodeItem) -> Unit,
    onManage: (CodeItem) -> Unit,
    onAction: (CodeItem, PasskeyAction) -> Unit,
    awaitDeleteNowEnded: suspend (String) -> Unit,
    onOpenInfo: () -> Unit,
    stoppedAlgorithms: List<TotpAlgorithm>,
    onTryStrongBox: (TotpAlgorithm) -> Unit,
    navigationBar: @Composable () -> Unit,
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
                actions = { InfoAction(stoppedAlgorithms, onOpenInfo, onTryStrongBox) },
            )
        },
        bottomBar = navigationBar,
    ) { padding ->
        when {
            items == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            items.isEmpty() -> Box(Modifier.fillMaxSize().padding(padding).padding(24.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.codes_empty), style = MaterialTheme.typography.bodyLarge)
            }
            else -> Column(Modifier.fillMaxSize().padding(padding)) {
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
                                onTap = { onTap(it) },
                                onManage = { onManage(it) },
                                onAction = { action -> onAction(it, action) },
                                awaitDeleteNowEnded = awaitDeleteNowEnded,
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
                                    onTap = { onTap(it) },
                                    onManage = { onManage(it) },
                                    onAction = { action -> onAction(it, action) },
                                    awaitDeleteNowEnded = awaitDeleteNowEnded,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
