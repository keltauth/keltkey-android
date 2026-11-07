package app.keltkey.ui.codes

import androidx.compose.foundation.focusable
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import app.keltkey.R
import app.keltkey.totp.PendingEntry
import app.keltkey.totp.grouped

/**
 * The check screen (strongbox-self-test §7.2, M13, R8; totp-codes §7.6, R4): the hint, then, while the
 * StrongBox key failed its self-test, the `prompt_strongbox_failed` line (R2.6), then the code with its
 * countdown bar and copy control as on an open row (totp-codes §8.3), or *Show code* / *Show new code* in
 * its place, then the backup reminder, *Confirm* and *Cancel*. *Confirm* is enabled once a code was
 * shown; *Cancel* and back always are. The automatic prompt starts once per key. When a code appears,
 * the focus moves to it once KeltKey's window has the focus again after the prompt, and TalkBack reads
 * only the code (R11.3, T14).
 * Every rule is [CheckFlow]'s; this screen only renders [state] and reports the taps.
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
    /** *Confirm*: saves the entry. */
    onConfirm: () -> Unit,
    /** *Cancel*: deletes the key, saves nothing. */
    onCancel: () -> Unit,
    /** KeltKey's window has the focus (no prompt in front): only then does a new code take the focus. */
    windowFocused: Boolean,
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
    val confirmEnabled = CheckFlow.confirmEnabled(state) && !busy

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
            if (state.strongBoxFailed) {
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                ) {
                    Text(stringResource(R.string.prompt_strongbox_failed), Modifier.padding(16.dp))
                }
            }
            Card(Modifier.fillMaxWidth()) {
                if (code != null) {
                    val focus = remember { FocusRequester() }
                    val spoken = stringResource(R.string.code_a11y, code.code.toList().joinToString(" "))
                    Row(
                        Modifier.fillMaxWidth().padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // The node TalkBack reads (only the code) takes the focus; the copy control
                        // stays a node of its own after it (T14).
                        Column(
                            Modifier
                                .weight(1f)
                                .focusRequester(focus)
                                .focusable()
                                .clearAndSetSemantics { contentDescription = spoken },
                        ) {
                            Text(name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                grouped(code.code),
                                style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Monospace),
                                maxLines = 1,
                            )
                        }
                        IconButton(onClick = { onCopy(code) }) {
                            Icon(painterResource(R.drawable.ic_content_copy), contentDescription = stringResource(R.string.copy_code))
                        }
                    }
                    CountdownBar(code.expiresAt, code.periodMillis, MaterialTheme.colorScheme.primary)
                    // Each new code after a prompt (the code goes from none to one) takes the focus, once
                    // the prompt's window is gone and KeltKey's window has the focus again.
                    var focusPending by remember(code) { mutableStateOf(true) }
                    LaunchedEffect(code, windowFocused) {
                        if (focusPending && windowFocused) {
                            focus.requestFocus()
                            focusPending = false
                        }
                    }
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
            Button(onClick = onConfirm, enabled = confirmEnabled, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.code_confirm))
            }
            OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.cancel))
            }
        }
    }
}

/**
 * The backup reminder (totp-codes M49): a warning sign and one sentence, directly above *Confirm*.
 * The sign is decorative; the sentence says it.
 */
@Composable
private fun BackupReminder() {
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
