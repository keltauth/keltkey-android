package app.keltkey.ui.credentials

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.keltkey.R

/**
 * The confirmation after a tap on a site icon while *Confirm before downloading a site icon* is on
 * (network-on-request M3, §4.2), on the passkey and the code details. *Download* downloads this icon and, with
 * the box ticked, turns the setting off; *Cancel*, back and an outside tap download nothing and change nothing.
 * [host] is the passkey's rpId or the code's domain.
 */
@Composable
fun IconTapDialog(host: String, onDownload: (skipConfirmation: Boolean) -> Unit, onDismiss: () -> Unit) {
    // Unticked at every opening: the state leaves the composition with the dialog; a rotation keeps it.
    var skip by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.icon_tap_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.icon_tap_body, host))
                // The whole row toggles the checkbox, as in AfterSaveDialog; TalkBack reads it as one checkbox.
                Row(
                    Modifier.fillMaxWidth().toggleable(value = skip, role = Role.Checkbox, onValueChange = { skip = it }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = skip, onCheckedChange = null)
                    Text(
                        stringResource(R.string.icon_tap_skip_confirmation),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onDownload(skip) }) { Text(stringResource(R.string.download)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
