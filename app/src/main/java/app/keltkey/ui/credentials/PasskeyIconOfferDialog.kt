package app.keltkey.ui.credentials

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import app.keltkey.R

/**
 * The list of missing site icons (network-on-request M2, §3.4), opened only by *Show*: one checkbox per site, all
 * ticked, *All* above them with two or more sites; *Download* downloads the ticked sites; *Cancel*, back and an
 * outside tap call [onDismiss].
 */
@Composable
fun PasskeyIconOfferDialog(
    offer: PasskeyIconOffer,
    onToggleSite: (String) -> Unit,
    onToggleAll: () -> Unit,
    onDownload: () -> Unit,
    onDismiss: () -> Unit,
) {
    val ticked = offer.sites.count { it.rpId in offer.selected }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.passkey_icons_offer_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.passkey_icons_offer_body), Modifier.padding(bottom = 4.dp))
                if (offer.sites.size >= 2) {
                    val state = when (allState(offer.sites, offer.selected)) {
                        AllState.ALL -> ToggleableState.On
                        AllState.NONE -> ToggleableState.Off
                        AllState.SOME -> ToggleableState.Indeterminate
                    }
                    Row(
                        Modifier.fillMaxWidth().triStateToggleable(state, role = Role.Checkbox, onClick = onToggleAll),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TriStateCheckbox(state, onClick = null)
                        Text(stringResource(R.string.passkey_icons_offer_all), Modifier.padding(start = 8.dp))
                    }
                }
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    offer.sites.forEach { site ->
                        val checked = site.rpId in offer.selected
                        val n = site.credentialIds.size
                        val label =
                            if (n > 1) pluralStringResource(R.plurals.passkey_icons_offer_site, n, site.rpId, n)
                            else site.rpId
                        Row(
                            Modifier.fillMaxWidth().toggleable(
                                checked,
                                role = Role.Checkbox,
                                onValueChange = { onToggleSite(site.rpId) },
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked, onCheckedChange = null)
                            Text(label, Modifier.padding(start = 8.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDownload, enabled = ticked > 0) {
                Text(
                    if (ticked > 0) stringResource(R.string.download_count, ticked)
                    else stringResource(R.string.download),
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
