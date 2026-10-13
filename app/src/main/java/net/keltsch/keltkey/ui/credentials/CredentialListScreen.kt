package net.keltsch.keltkey.ui.credentials

import androidx.annotation.StringRes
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import net.keltsch.keltkey.R
import net.keltsch.keltkey.data.AttestationTag
import net.keltsch.keltkey.data.CredentialEntity
import net.keltsch.keltkey.data.displayUser
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CredentialListScreen(
    items: List<CredentialItem>?,
    onDelete: (CredentialEntity) -> Unit,
    onOpenSetup: () -> Unit,
) {
    var toDelete by remember { mutableStateOf<CredentialEntity?>(null) }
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
            else -> LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(items, key = { it.entity.credentialId }) { item ->
                    CredentialCard(item, onDelete = { toDelete = item.entity })
                }
            }
        }
    }

    toDelete?.let { entity ->
        val user = entity.displayUser(stringResource(R.string.unnamed_account))
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(stringResource(R.string.delete_confirm, entity.rpId, user)) },
            confirmButton = {
                TextButton(onClick = { onDelete(entity); toDelete = null }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** The display string of a stored tag (design §8.1). Display strings live only in strings.xml. */
@StringRes
private fun AttestationTag.label(): Int = when (this) {
    AttestationTag.ANDROID_KEY -> R.string.attestation_tag_android_key
    AttestationTag.NONE -> R.string.attestation_tag_none
    AttestationTag.ANDROID_KEY_VIA_CLIENT -> R.string.attestation_tag_android_key_via_client
}

@Composable
private fun CredentialCard(item: CredentialItem, onDelete: () -> Unit) {
    val e = item.entity
    val dateFormat = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(e.rpId, style = MaterialTheme.typography.titleMedium)
                Text(e.displayUser(stringResource(R.string.unnamed_account)), style = MaterialTheme.typography.bodyMedium)
                if (item.hasKey) {
                    AssistChip(onClick = {}, label = { Text(stringResource(e.securityLevel.label)) })
                } else {
                    AssistChip(
                        onClick = onDelete,
                        label = { Text(stringResource(R.string.broken_delete)) },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            labelColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                    )
                }
                Text(
                    stringResource(R.string.created_on, dateFormat.format(Date(e.createdAt))),
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    stringResource(
                        R.string.last_used_on,
                        e.lastUsedAt?.let { dateFormat.format(Date(it)) } ?: stringResource(R.string.never),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    stringResource(R.string.sign_count, e.signCount.toString()),
                    style = MaterialTheme.typography.bodySmall,
                )
                // Outside the hasKey branch on purpose, so a broken row shows its tag too (R2.6).
                Text(
                    stringResource(R.string.attestation_label, stringResource(e.attestation.label())),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete))
            }
        }
    }
}
