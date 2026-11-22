package app.keltkey.ui.codes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import app.keltkey.ui.KeltKeySnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.keltkey.R

/**
 * The import screen (`CodesScreen.IMPORT`, import-confirmation M1, T1, §5.1): the list of an export's codes to
 * import and of its entries that are not imported, then *Import N codes* (which starts the prompt) and *Cancel*;
 * a spinner while the confirmed import runs; the report after it. One layout for all four channels; a
 * `LazyColumn`, so a list of any length scrolls. No focus move and no live region after the prompt (§5.1).
 */
@OptIn(ExperimentalMaterial3Api::class)                 // TopAppBar
@Composable
fun ImportScreen(
    state: ImportState,
    busy: Boolean,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    /** *Import N codes*: the prompt for the whole export (T2). */
    onImport: () -> Unit,
    /** *Cancel*: `leave()`, then the list. */
    onCancel: () -> Unit,
    /** *Done*: `leave()`, then the list. */
    onDone: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.import_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
            )
        },
        snackbarHost = { KeltKeySnackbarHost(snackbarHostState) },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (state) {
                is ImportState.Confirm -> {
                    item { Text(stringResource(R.string.import_confirm_intro), style = MaterialTheme.typography.bodyLarge) }
                    if (state.toImport.isNotEmpty()) {
                        item { Heading(pluralStringResource(R.plurals.import_list_heading, state.toImport.size, state.toImport.size)) }
                        items(state.toImport) { Entry(it.name, it.userName, reason = null) }
                    } else {
                        item { Text(stringResource(R.string.import_nothing), style = MaterialTheme.typography.bodyLarge) }
                    }
                    if (state.ignored.isNotEmpty()) {
                        item { Heading(pluralStringResource(R.plurals.import_ignored_heading, state.ignored.size, state.ignored.size)) }
                        items(state.ignored) { Entry(it.name, it.userName, stringResource(reasonText(it.reason))) }
                    }
                    if (state.skippedSingle > 0) item {
                        Text(
                            pluralStringResource(R.plurals.pictures_skipped_single, state.skippedSingle, state.skippedSingle),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    if (state.skippedOther > 0) item {
                        Text(
                            pluralStringResource(R.plurals.pictures_skipped_other, state.skippedOther, state.skippedOther),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    item { PictureReminder(state.reminder) }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (state.toImport.isNotEmpty()) {
                                Button(onClick = onImport, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                                    Text(pluralStringResource(R.plurals.import_confirm_button, state.toImport.size, state.toImport.size))
                                }
                                OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) {
                                    Text(stringResource(R.string.cancel))
                                }
                            } else {
                                Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.done)) }
                            }
                        }
                    }
                }
                // No buttons while the keys are created; back leaves and the import runs to its end (§4.5).
                is ImportState.Importing -> {
                    item {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                    item { PictureReminder(state.reminder) }
                }
                is ImportState.Done -> {
                    item {
                        Card(Modifier.fillMaxWidth()) {
                            val lines = buildList {
                                add(pluralStringResource(R.plurals.import_done, state.saved, state.saved))
                                if (state.failed > 0) add(pluralStringResource(R.plurals.import_failed, state.failed, state.failed))
                            }
                            Notice(lines.joinToString("\n"))
                        }
                    }
                    // The advice after the report (totp-codes M49).
                    item { Text(stringResource(R.string.code_import_description), style = MaterialTheme.typography.bodyMedium) }
                    item { PictureReminder(state.reminder) }
                    item {
                        Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.done)) }
                    }
                }
            }
        }
    }
}

/** A list heading, read by TalkBack as a heading. */
@Composable
private fun Heading(text: String) {
    Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
}

/**
 * One entry: its name (or `code_unnamed`), its username only when not blank and different from the name
 * (§4.1), and the [reason] it is not imported on its own line.
 */
@Composable
private fun Entry(name: String, userName: String, reason: String?) {
    val showUser = userName.isNotBlank() && userName != name
    ListItem(
        headlineContent = { Text(name.ifEmpty { stringResource(R.string.code_unnamed) }) },
        supportingContent = if (showUser || reason != null) {
            {
                Column {
                    if (showUser) Text(userName)
                    if (reason != null) Text(reason)
                }
            }
        } else null,
    )
}

private fun reasonText(reason: IgnoreReason): Int = when (reason) {
    IgnoreReason.HOTP -> R.string.import_ignored_hotp
    IgnoreReason.UNKNOWN_TYPE -> R.string.import_ignored_type
    IgnoreReason.ALGORITHM -> R.string.import_ignored_algorithm
    IgnoreReason.DIGITS -> R.string.import_ignored_digits
    IgnoreReason.SECRET -> R.string.import_ignored_secret
}
