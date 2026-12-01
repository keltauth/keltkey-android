package app.keltkey.provider

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.keltkey.R

/** What the transparent provider activities show while working. */
sealed interface ProviderStatus {
    data object Working : ProviderStatus
    data class Failed(val message: String) : ProviderStatus

    /**
     * The download of [site]'s app list after the biometric confirmation (app-check-on-use M4, §5.1); [onCancel]
     * cancels the request, as the back press does.
     */
    data class Downloading(val site: String, val onCancel: () -> Unit) : ProviderStatus
}

/**
 * Progress indicator, an error dialog, or the waiting state of the app-list download with *Cancel*. Dismissing
 * the error dialog behaves exactly like OK.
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
            is ProviderStatus.Downloading -> Surface(shape = MaterialTheme.shapes.large, modifier = Modifier.padding(24.dp)) {
                Column(
                    Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    CircularProgressIndicator()
                    Text(
                        stringResource(R.string.app_check_downloading, status.site),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    TextButton(onClick = status.onCancel) { Text(stringResource(R.string.cancel)) }
                }
            }
        }
    }
}
