package app.keltkey.ui.codes

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import app.keltkey.R
import app.keltkey.totp.DomainCheck
import app.keltkey.totp.EntryText

/**
 * The domain editor of the code management screen (totp-codes §10.3, §10.4, R12.2). *Save* checks the
 * field with [EntryText.domain]: an invalid domain shows `domain_error_invalid` under the field, as on
 * the text screen (§7.4), until the field changes; an empty field removes the domain. Hands the RAW
 * text to [onConfirm]; the view model checks it again. The checkbox *Download the icon from …* starts
 * unticked at every opening and is enabled only for a valid domain; without a tick nothing is
 * downloaded, and the button reads *Save*; with it, *Download* (network-on-request M7, T11).
 */
@Composable
fun DomainDialog(current: String?, onDismiss: () -> Unit, onConfirm: (input: String, download: Boolean) -> Unit) {
    val initial = current.orEmpty()
    var value by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initial, selection = TextRange(0, initial.length))) // all selected
    }
    var invalid by rememberSaveable { mutableStateOf(false) }
    var download by rememberSaveable { mutableStateOf(false) }
    val host = (EntryText.domain(value.text) as? DomainCheck.Valid)?.host
    val save = {
        if (EntryText.domain(value.text) == DomainCheck.Invalid) invalid = true else onConfirm(value.text, download && host != null)
    }
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit_domain_title)) },
        text = {
            // Inside the dialog window's composition, as in DisplayNameDialog.
            LaunchedEffect(Unit) { focus.requestFocus() }
            Column {
                OutlinedTextField(
                    value = value,
                    onValueChange = {
                        if (it.text != value.text) invalid = false
                        value = it
                    },
                    singleLine = true,
                    label = { Text(stringResource(R.string.edit_domain_label)) },
                    isError = invalid,
                    supportingText = if (invalid) {
                        { Text(stringResource(R.string.domain_error_invalid)) }
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                // The whole row toggles the checkbox, as in AfterSaveDialog; TalkBack reads it as one checkbox.
                Row(
                    Modifier.fillMaxWidth().toggleable(
                        value = download && host != null,
                        enabled = host != null,
                        role = Role.Checkbox,
                        onValueChange = { download = it },
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = download && host != null, onCheckedChange = null, enabled = host != null)
                    Text(
                        if (host != null) stringResource(R.string.icon_offer_download_of, host)
                        else stringResource(R.string.icon_offer_download),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        // Material's disabled content alpha.
                        color = if (host != null) Color.Unspecified else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                    )
                }
            }
        },
        confirmButton = {
            // The button follows the checkbox (network-on-request M7, T21): exactly the value save() passes.
            TextButton(onClick = save) {
                Text(stringResource(if (download && host != null) R.string.download else R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
