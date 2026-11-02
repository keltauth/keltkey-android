package net.keltsch.keltkey.ui.codes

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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import net.keltsch.keltkey.R

/**
 * The dialog after a code was saved (totp-codes M42, M48): the delete-the-picture reminder for a code
 * from a picture, and the icon offer with two opt-in checkboxes, both unticked. Only *OK* closes it;
 * it applies what is ticked. The hosts are shown so that the user sees where a download would go and
 * what the domain would become.
 */
@Composable
fun AfterSaveDialog(afterSave: AfterSave, onOk: (download: Boolean, setDomain: Boolean) -> Unit) {
    val offer = afterSave.offer
    var download by rememberSaveable(afterSave.id) { mutableStateOf(false) }
    var setDomain by rememberSaveable(afterSave.id) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = {},
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Each part has its own heading (M48, M49); the delete reminder starts with its instruction.
                if (afterSave.backup) {
                    SectionHeading(stringResource(R.string.backup_heading))
                    BackupReminder()
                }
                if (afterSave.reminder != Reminder.NONE) {
                    Text(stringResource(R.string.picture_delete_code), style = MaterialTheme.typography.bodyMedium)
                }
                if (offer != null) {
                    SectionHeading(stringResource(R.string.icon_offer_title))
                    if (offer.imageUrl != null) {
                        Text(stringResource(R.string.icon_offer_image, offer.iconHost), style = MaterialTheme.typography.bodyMedium)
                    }
                    OptIn(
                        if (offer.imageUrl != null) stringResource(R.string.icon_offer_download)
                        else stringResource(R.string.icon_offer_download_of, offer.iconHost),
                        download,
                    ) { download = it }
                    offer.domain?.let { d ->
                        OptIn(stringResource(R.string.icon_offer_set_domain, d), setDomain) { setDomain = it }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onOk(download, setDomain) }) { Text(stringResource(R.string.picture_reminder_ok)) }
        },
    )
}

/** A part's heading inside the dialog; a heading for TalkBack. */
@Composable
private fun SectionHeading(text: String) {
    Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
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
