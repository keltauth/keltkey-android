package app.keltkey.ui.codes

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
import androidx.compose.ui.window.DialogProperties
import app.keltkey.R

/**
 * The dialog *Code saved* after a code was saved (totp-codes M42, network-on-request M15): the delete-the-picture
 * reminder for a code from a picture, and the icon offer with two opt-in checkboxes, both unticked, the domain first.
 * The download checkbox names the host the download contacts (the picture's host or the issuer's domain,
 * network-on-request M12). With an offer, *Skip* and back apply nothing and the action button follows the ticks;
 * without one, only *OK* closes it.
 */
@Composable
fun AfterSaveDialog(afterSave: AfterSave, onAnswer: (download: Boolean, setDomain: Boolean) -> Unit) {
    val offer = afterSave.offer
    var download by rememberSaveable(afterSave.id) { mutableStateOf(false) }
    var setDomain by rememberSaveable(afterSave.id) { mutableStateOf(false) }
    val text: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (afterSave.reminder != Reminder.NONE) {
                Text(stringResource(R.string.picture_delete_code), style = MaterialTheme.typography.bodyMedium)
            }
            if (offer != null) {
                Text(stringResource(R.string.after_save_also), style = MaterialTheme.typography.bodyMedium)
                offer.domain?.let { d ->
                    OptIn(stringResource(R.string.icon_offer_set_domain, d), setDomain) { setDomain = it }
                }
                // The host the download contacts, with or without a picture (network-on-request M12).
                OptIn(stringResource(R.string.icon_offer_download_of, offer.iconHost), download) { download = it }
            }
        }
    }
    val title: @Composable () -> Unit = { Text(stringResource(R.string.after_save_title)) }
    if (offer == null) {
        // Reminder only: only OK closes it (totp-codes M42).
        AlertDialog(
            onDismissRequest = {},
            title = title,
            text = text,
            confirmButton = {
                TextButton(onClick = { onAnswer(false, false) }) { Text(stringResource(R.string.picture_reminder_ok)) }
            },
        )
        return
    }
    val domainTicked = setDomain && offer.domain != null
    val action = afterSaveAction(download, domainTicked)
    AlertDialog(
        // Back skips; an outside tap does nothing, because the dialog opens by itself (network-on-request M15).
        onDismissRequest = { onAnswer(false, false) },
        properties = DialogProperties(dismissOnClickOutside = false),
        title = title,
        text = text,
        confirmButton = {
            TextButton(enabled = action != AfterSaveAction.APPLY_DISABLED, onClick = { onAnswer(download, domainTicked) }) {
                Text(
                    stringResource(
                        if (action == AfterSaveAction.DOWNLOAD) R.string.download else R.string.after_save_apply,
                    ),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = { onAnswer(false, false) }) { Text(stringResource(R.string.after_save_skip)) }
        },
    )
}

/** One opt-in line: the whole row toggles the checkbox, and TalkBack reads it as one checkbox. */
@Composable
private fun OptIn(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    }
}
