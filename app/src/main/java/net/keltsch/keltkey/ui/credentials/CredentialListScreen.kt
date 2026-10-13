package net.keltsch.keltkey.ui.credentials

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CredentialListScreen(
    items: List<CredentialItem>?,
    listState: LazyListState,
    onOpen: (CredentialItem) -> Unit,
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
            // Order stays SELECT * ... ORDER BY rp_id, created_at: sorting by the displayed
            // normalized name is out of scope for a presentation-only change (design §9.1).
            else -> LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                state = listState,
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(items, key = { it.entity.credentialId }) { item ->
                    CredentialRow(item, onOpen = { onOpen(item) })
                }
            }
        }
    }
}

/**
 * Two lines and nothing else (R2.1): the shared header with its chevron. `clickable` before
 * `padding`, so the whole padded row is the touch target and the chevron is only the affordance
 * (D7, M12). A broken passkey is recognisable here alone — its name is struck through (§8.5).
 */
@Composable
private fun CredentialRow(item: CredentialItem, onOpen: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        CredentialHeader(
            item,
            HeaderTrailing.Chevron,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}
