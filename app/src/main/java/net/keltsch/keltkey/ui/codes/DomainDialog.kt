package net.keltsch.keltkey.ui.codes

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import net.keltsch.keltkey.R
import net.keltsch.keltkey.totp.DomainCheck
import net.keltsch.keltkey.totp.EntryText

/**
 * The domain editor of the code management screen (totp-codes §10.3, §10.4, R12.2). *Save* checks the
 * field with [EntryText.domain]: an invalid domain shows `domain_error_invalid` under the field, as on
 * the text screen (§7.4), until the field changes; an empty field removes the domain. Hands the RAW
 * text to [onConfirm]; the view model checks it again.
 */
@Composable
fun DomainDialog(current: String?, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val initial = current.orEmpty()
    var value by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initial, selection = TextRange(0, initial.length))) // all selected
    }
    var invalid by rememberSaveable { mutableStateOf(false) }
    val save = {
        if (EntryText.domain(value.text) == DomainCheck.Invalid) invalid = true else onConfirm(value.text)
    }
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit_domain_title)) },
        text = {
            // Inside the dialog window's composition, as in DisplayNameDialog.
            LaunchedEffect(Unit) { focus.requestFocus() }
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
        },
        confirmButton = { TextButton(onClick = save) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
