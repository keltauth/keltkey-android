package app.keltkey.ui.appcheck

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.keltkey.R
import app.keltkey.provider.appLabel
import app.keltkey.verification.AppCheckNotifications

/**
 * The Check dialog (app-check-on-use M12, §7.3): the app's pending sites with the explanation of what an app check
 * downloads, the hint from 2 sites or the severe warning from 4, *Download* and *Reject*; then a spinner; then one
 * result line per site with *OK*. Back or a tap outside calls [onClose] in every state.
 */
@Composable
fun AppCheckDialog(
    state: AppCheckDialogModel,
    packageName: String,
    onDownload: () -> Unit,
    onReject: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    // Resolved when the dialog opens; shown only, never stored or logged (network-on-request M14).
    val label = remember(packageName) { appLabel(context, packageName) }
    val productName = stringResource(R.string.product_name)
    val title: @Composable () -> Unit = { Text(stringResource(R.string.app_check_dialog_title, label)) }
    when (state) {
        is AppCheckDialogModel.Explain -> AlertDialog(
            onDismissRequest = onClose,
            confirmButton = { TextButton(onClick = onDownload) { Text(stringResource(R.string.download)) } },
            dismissButton = { TextButton(onClick = onReject) { Text(stringResource(R.string.reject)) } },
            title = title,
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (warningFor(state.sites.size, state.more)) {
                        DialogWarning.SEVERE -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                            Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(12.dp))
                            val warning = if (state.more) {
                                val cap = AppCheckNotifications.MAX_SITES
                                pluralStringResource(R.plurals.app_check_dialog_warning_more, cap, label, cap)
                            } else {
                                pluralStringResource(R.plurals.app_check_dialog_warning, state.sites.size, label, state.sites.size)
                            }
                            Text(warning, Modifier.weight(1f))
                        }
                        DialogWarning.HINT -> Text(stringResource(R.string.app_check_dialog_hint, label))
                        DialogWarning.NONE -> Unit
                    }
                    Text(stringResource(R.string.app_check_dialog_body, label, productName))
                    Column {
                        state.sites.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
                    }
                }
            },
        )
        is AppCheckDialogModel.Working -> AlertDialog(
            onDismissRequest = onClose,
            confirmButton = {},
            title = title,
            text = {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            },
        )
        is AppCheckDialogModel.Results -> AlertDialog(
            onDismissRequest = onClose,
            confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.ok)) } },
            title = title,
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.results.forEach { (site, result) ->
                        val line = when (result) {
                            SiteResult.LINKED -> stringResource(R.string.app_check_result_ok, label, site)
                            SiteResult.NOT_LINKED -> stringResource(R.string.app_check_result_refused, site, label)
                            SiteResult.UNAVAILABLE -> stringResource(R.string.error_asset_links_unavailable, site)
                        }
                        Text(line)
                    }
                }
            },
        )
    }
}
