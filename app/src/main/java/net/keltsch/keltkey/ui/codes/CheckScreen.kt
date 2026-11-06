package net.keltsch.keltkey.ui.codes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import net.keltsch.keltkey.R
import net.keltsch.keltkey.totp.PendingEntry
import net.keltsch.keltkey.totp.grouped

/**
 * The check screen (totp-codes §7.6, M8, R4): the hint, then the code with its countdown bar and copy
 * control as on an open row (§8.3), or *Show code* / *Show new code* in its place, then the verdicts.
 * *Code accepted* and *Code rejected, retry* are enabled only once a code of the current key was shown;
 * *Code rejected, cancel* and back always are. The automatic prompt starts once per key. When KeltKey
 * turned the algorithm's StrongBox switch off, an inline panel below the hint says so, never a dialog
 * (setup-settings-info-tabs M18, T13).
 * Every rule is [CheckFlow]'s; this screen only renders [state] and reports the taps. A code read from
 * a picture shows the `picture_delete_code` card above the hint for the whole check (M42).
 */
@OptIn(ExperimentalMaterial3Api::class)                 // TopAppBar
@Composable
fun CheckScreen(
    pending: PendingEntry,
    state: CheckState,
    busy: Boolean,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    /** The automatic prompt of the current key starts now. */
    onAutoPrompt: () -> Unit,
    /** *Show code* / *Show new code*. */
    onPrompt: () -> Unit,
    onCopy: (ShownCode) -> Unit,
    onExpired: (ShownCode) -> Unit,
    onAccept: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
) {
    val currentOnAutoPrompt by rememberUpdatedState(onAutoPrompt)
    val currentOnExpired by rememberUpdatedState(onExpired)
    LaunchedEffect(state) {
        if (CheckFlow.startsAutoPrompt(state)) currentOnAutoPrompt()
    }
    val code = state.code
    LaunchedEffect(code) {
        if (code == null) return@LaunchedEffect
        delay(code.expiresAt - System.currentTimeMillis())       // wall clock, as the code's time step
        currentOnExpired(code)
    }
    val unnamed = stringResource(R.string.code_unnamed)
    val name = pendingName(pending, unnamed)
    val algorithm = stringResource(pending.algorithm.labelRes)
    val verdicts = CheckFlow.verdictsEnabled(state) && !busy

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.check_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                stringResource(R.string.check_hint, pending.issuer.ifBlank { name }),
                style = MaterialTheme.typography.bodyLarge,
            )
            state.strongBoxNotice?.let { notice ->
                val text = when (notice) {
                    StrongBoxNotice.IMPORT_FAILED -> R.string.strongbox_off_import_failed
                    StrongBoxNotice.REJECTED -> R.string.strongbox_off_rejected
                }
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                ) {
                    Text(
                        stringResource(text, algorithm, stringResource(R.string.product_name)),
                        Modifier.padding(16.dp),
                    )
                }
            }
            Card(Modifier.fillMaxWidth()) {
                if (code != null) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val spoken = stringResource(R.string.code_a11y, code.code.toList().joinToString(" "))
                            Text(
                                grouped(code.code),
                                Modifier.semantics { contentDescription = spoken },
                                style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Monospace),
                                maxLines = 1,
                            )
                        }
                        IconButton(onClick = { onCopy(code) }) {
                            Icon(painterResource(R.drawable.ic_content_copy), contentDescription = stringResource(R.string.copy_code))
                        }
                    }
                    CountdownBar(code.expiresAt, code.periodMillis, MaterialTheme.colorScheme.primary)
                } else {
                    Column(
                        Modifier.fillMaxWidth().heightIn(min = 88.dp).padding(16.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val label = when (CheckFlow.promptButton(state)) {
                            PromptButton.SHOW_NEW_CODE -> R.string.show_new_code
                            else -> R.string.show_code
                        }
                        Button(onClick = onPrompt) { Text(stringResource(label)) }
                    }
                }
            }
            // In the reading path to the button, while the site usually still shows the QR code (M49).
            BackupReminder()
            Button(onClick = onAccept, enabled = verdicts, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.code_accepted))
            }
            when (state.key) {
                CheckKey.STRONGBOX -> OutlinedButton(onClick = onRetry, enabled = verdicts, modifier = Modifier.fillMaxWidth()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.code_rejected_retry))
                        Text(stringResource(R.string.code_rejected_retry_subtext), style = MaterialTheme.typography.bodySmall)
                    }
                }
                CheckKey.TEE -> OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.code_rejected_cancel))
                }
            }
        }
    }
}

/**
 * The backup reminder (totp-codes M49): a warning sign and one sentence, directly above *Code accepted*
 * and at the top of a link's after-save dialog. The sign is decorative; the sentence says it.
 */
@Composable
internal fun BackupReminder() {
    val style = MaterialTheme.typography.bodyMedium
    // The sign sits in a box one text line high, so it is centred on the first line in every script and
    // at every font scale; wrapped lines keep their indent.
    val lineHeight = with(LocalDensity.current) { style.lineHeight.toDp() }
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.height(lineHeight), contentAlignment = Alignment.Center) {
            Icon(
                painterResource(R.drawable.ic_warning),
                contentDescription = null,
                modifier = Modifier.size(minOf(lineHeight, 24.dp)),
                tint = MaterialTheme.colorScheme.error,
            )
        }
        Text(stringResource(R.string.code_backup_reminder), Modifier.weight(1f), style = style)
    }
}
