package app.keltkey.provider

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import app.keltkey.R

/** What the transparent provider activities show while working. */
sealed interface ProviderStatus {
    data object Working : ProviderStatus
    data class Failed(val message: String) : ProviderStatus

    /** The app-check question (network-on-request M4, T9); [onAnswer] gets true for Allow. */
    data class AskAppCheck(val app: String, val rpId: String, val onAnswer: (Boolean) -> Unit) : ProviderStatus
}

/**
 * Progress indicator, an error dialog, or the app-check question. Dismissing the error dialog behaves
 * exactly like OK; back on the question answers Cancel, an outside tap does nothing (T9).
 */
@Composable
fun ProviderStatusScreen(status: ProviderStatus, onErrorAcknowledged: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when (status) {
            ProviderStatus.Working -> Surface(shape = MaterialTheme.shapes.large) {
                CircularProgressIndicator(Modifier.padding(24.dp))
            }
            is ProviderStatus.Failed -> AlertDialog(
                onDismissRequest = onErrorAcknowledged,
                confirmButton = {
                    TextButton(onClick = onErrorAcknowledged) { Text(stringResource(R.string.ok)) }
                },
                title = { Text(stringResource(R.string.product_name)) },
                text = { Text(status.message) },
            )
            is ProviderStatus.AskAppCheck -> AlertDialog(
                onDismissRequest = { status.onAnswer(false) },
                properties = DialogProperties(dismissOnClickOutside = false),
                confirmButton = {
                    TextButton(onClick = { status.onAnswer(true) }) { Text(stringResource(R.string.allow)) }
                },
                dismissButton = {
                    TextButton(onClick = { status.onAnswer(false) }) { Text(stringResource(R.string.cancel)) }
                },
                title = { Text(stringResource(R.string.app_check_title, status.rpId)) },
                text = {
                    Column {
                        Text(stringResource(R.string.app_check_body, status.app, status.rpId))
                        Spacer(Modifier.height(12.dp))
                        Text(stringResource(R.string.app_check_question))
                    }
                },
            )
        }
    }
}
