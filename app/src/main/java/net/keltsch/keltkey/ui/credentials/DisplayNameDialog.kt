package net.keltsch.keltkey.ui.credentials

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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import net.keltsch.keltkey.R
import net.keltsch.keltkey.data.DisplayNameCheck
import net.keltsch.keltkey.data.DisplayNameRules
import net.keltsch.keltkey.data.MAX_DISPLAY_NAME

/**
 * The display-name editor (favicon-display-name D6–D8, design §8.4). Edits only the name text (D7);
 * checks it live with [DisplayNameRules] and never rewrites it (D8). Hands the RAW text to [onConfirm];
 * the ViewModel trims it and resolves the Default (T13). Its title, label, *Default* and error texts
 * come from [texts], so a code is renamed in its own words (totp-codes T29); the checks are unchanged.
 */
@Composable
fun DisplayNameDialog(current: String, texts: EntryTexts, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var value by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(current, selection = TextRange(0, current.length))) // all selected
    }
    val check = DisplayNameRules.check(value.text)
    val canConfirm = check is DisplayNameCheck.UseDefault || check is DisplayNameCheck.Valid
    val error = when (check) {
        is DisplayNameCheck.TooLong -> pluralStringResource(texts.nameErrorTooLong, check.length, check.length, MAX_DISPLAY_NAME)
        DisplayNameCheck.ForbiddenCharacter -> stringResource(texts.nameErrorForbidden)
        else -> null
    }
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss, // outside tap, back (R3.5)
        title = { Text(stringResource(texts.editNameTitle)) },
        text = {
            // Inside the dialog window's composition, next to the node that carries focusRequester(focus),
            // so the requester is attached when the effect runs.
            LaunchedEffect(Unit) { focus.requestFocus() }
            OutlinedTextField(
                value = value,
                onValueChange = { value = it }, // never rewritten by the app (D8)
                singleLine = true,
                label = { Text(stringResource(texts.editNameLabel)) },
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (canConfirm) onConfirm(value.text) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(value.text) }, enabled = canConfirm) {
                Text(stringResource(if (check is DisplayNameCheck.UseDefault) texts.nameDefault else R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
