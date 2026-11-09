package app.keltkey.ui.codes

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.keltkey.R

/**
 * The content of a scan result (totp-codes §7.3, §7.7; import-confirmation T5, §5.3), shared by the camera screen
 * and the result screen: the progress indicator, the wait for the StrongBox probe, a message, the too-many
 * notice, a duplicate, an export's progress while parts are missing (with `import_collect_note`), or the
 * skip lines of several pictures. The caller passes the batch-progress text ([batchProgress]: the camera
 * `import_batch_progress`, the result screen `received_batch_progress`) and its [buttons], shown below
 * the text. The skip lines, [ScanState.Skipped] and [ScanState.TooMany] occur only for received pictures.
 */
@Composable
fun ScanResult(scan: ScanState, @StringRes batchProgress: Int, buttons: @Composable () -> Unit = {}) {
    when (scan) {
        ScanState.Importing -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        // A complete export waits for the StrongBox probe (import-confirmation T7); no buttons.
        ScanState.WaitingForStrongBox -> Column(
            Modifier.fillMaxWidth().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CircularProgressIndicator()
            Text(stringResource(R.string.export_waiting_strongbox), style = MaterialTheme.typography.bodyLarge)
        }
        is ScanState.Message -> Notice(stringResource(scan.text), buttons)
        is ScanState.TooMany -> Notice(pluralStringResource(R.plurals.received_too_many, scan.max, scan.max), buttons)
        is ScanState.Duplicate -> Notice(
            listOf(
                stringResource(R.string.import_batch_duplicate),
                stringResource(batchProgress, scan.done, scan.size),
                stringResource(R.string.import_collect_note),
            ).joinToString("\n"),
            buttons,
        )
        is ScanState.Collected -> Notice(
            (skipLines(scan.skippedSingle, scan.skippedOther) +
                stringResource(batchProgress, scan.done, scan.size) +
                stringResource(R.string.import_collect_note)).joinToString("\n"),
            buttons,
        )
        is ScanState.Skipped -> Notice(skipLines(scan.skippedSingle, scan.skippedOther).joinToString("\n"), buttons)
    }
}

/** The skip lines of several pictures, each only when non-zero. */
@Composable
private fun skipLines(skippedSingle: Int, skippedOther: Int): List<String> = buildList {
    if (skippedSingle > 0) add(pluralStringResource(R.plurals.pictures_skipped_single, skippedSingle, skippedSingle))
    if (skippedOther > 0) add(pluralStringResource(R.plurals.pictures_skipped_other, skippedOther, skippedOther))
}

/** A text and, optionally, its button, centred. */
@Composable
internal fun Notice(text: String, button: @Composable () -> Unit = {}) {
    Column(
        Modifier.fillMaxWidth().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge)
        button()
    }
}
