package app.keltkey.ui.codes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import app.keltkey.ui.KeltKeySnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.keltkey.R

/**
 * The result screen after received pictures or a link (totp-codes §7.7, T34, M42): the M25 message, the
 * result's content ([ScanResult]), the delete-the-picture reminder ([Reminder.EXPORT] in a red card,
 * [Reminder.CODE] in a secondary one), then the buttons of the state. A complete export goes to the import
 * screen instead (import-confirmation T1, §5.3). The reminder stays until the
 * screen is left. A rotation keeps [received] (view model) and so the whole screen.
 */
@OptIn(ExperimentalMaterial3Api::class)                 // TopAppBar
@Composable
fun ResultScreen(
    received: Received,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    /** *Done* after a message, too many pictures or skipped pictures: `leave()`, then the list. */
    onDone: () -> Unit,
    /** *Scan next code*: `changeAddScreen()` (an incomplete collection stays, import-confirmation T6), then the camera screen. */
    onScanNext: () -> Unit,
    /** *Use a picture instead*: the photo picker (§7.1, T31). */
    onUsePicture: () -> Unit,
) {
    val state = received.state
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.received_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
            )
        },
        snackbarHost = { KeltKeySnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // The result first; the import advice follows the import on the import screen (import-confirmation T5).
            Card(Modifier.fillMaxWidth()) {
                ScanResult(state, R.string.received_batch_progress)
            }
            PictureReminder(reminderOf(state))
            when (state) {
                ScanState.Importing, ScanState.WaitingForStrongBox -> Unit    // back leaves (§7.3)
                is ScanState.Message, is ScanState.TooMany, is ScanState.Skipped ->
                    Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.done)) }
                is ScanState.Collected, is ScanState.Duplicate -> NextButtons(onScanNext, onUsePicture)
            }
        }
    }
}

/** *Scan next code* and *Use a picture instead*, while parts of the export are missing. */
@Composable
private fun NextButtons(onScanNext: () -> Unit, onUsePicture: () -> Unit) {
    Button(onClick = onScanNext, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.scan_next)) }
    OutlinedButton(onClick = onUsePicture, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.use_picture_instead))
    }
}

/**
 * The delete-the-picture reminder (M42): [Reminder.EXPORT] in an `errorContainer` card with
 * `picture_delete_export`, [Reminder.CODE] in a `secondaryContainer` card with `picture_delete_code`,
 * nothing for [Reminder.NONE]. Also on the check screen (§7.6).
 */
@Composable
internal fun PictureReminder(reminder: Reminder) {
    val colors = MaterialTheme.colorScheme
    val (text, cardColors) = when (reminder) {
        Reminder.EXPORT -> R.string.picture_delete_export to
            CardDefaults.cardColors(containerColor = colors.errorContainer, contentColor = colors.onErrorContainer)
        Reminder.CODE -> R.string.picture_delete_code to
            CardDefaults.cardColors(containerColor = colors.secondaryContainer, contentColor = colors.onSecondaryContainer)
        Reminder.NONE -> return
    }
    Card(Modifier.fillMaxWidth(), colors = cardColors) {
        Text(stringResource(text), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

private fun reminderOf(state: ScanState): Reminder = when (state) {
    is ScanState.Message -> state.reminder
    is ScanState.Duplicate -> state.reminder
    is ScanState.Collected -> state.reminder
    ScanState.Importing, ScanState.WaitingForStrongBox, is ScanState.TooMany, is ScanState.Skipped -> Reminder.NONE
}
