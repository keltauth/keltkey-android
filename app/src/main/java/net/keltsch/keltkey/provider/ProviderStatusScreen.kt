package net.keltsch.keltkey.provider

import androidx.compose.foundation.layout.Box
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
import net.keltsch.keltkey.R

/** What the transparent provider activities show while working. */
sealed interface ProviderStatus {
    data object Working : ProviderStatus
    data class Failed(val message: String) : ProviderStatus
}

/** Progress indicator, or an error dialog. Dismissing the dialog behaves exactly like OK. */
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
        }
    }
}
