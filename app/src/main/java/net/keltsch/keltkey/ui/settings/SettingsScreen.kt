package net.keltsch.keltkey.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import net.keltsch.keltkey.R
import net.keltsch.keltkey.totp.TotpAlgorithm
import net.keltsch.keltkey.ui.credentials.KeltKeyTopBar
import net.keltsch.keltkey.ui.onboarding.ProviderSetup
import net.keltsch.keltkey.ui.onboarding.ProviderState
import net.keltsch.keltkey.ui.onboarding.providerStatusText

/**
 * The Settings tab, the third main tab (setup-settings-info-tabs M5, M6, §6): the passkey provider
 * status with the shared setup content (M3), the attestation explanation and switch, and, while a hash
 * algorithm has StrongBox stopped, one *Try StrongBox again* button per algorithm (totp-codes M27).
 * No section is collapsible; no "turned off" card (R4.4).
 */
@Composable
fun SettingsScreen(
    providerState: ProviderState,
    settingsFallbackShown: Boolean,
    onOpenSettings: () -> Unit,
    sendAttestation: Boolean,
    onSendAttestationChange: (Boolean) -> Unit,
    stoppedAlgorithms: List<TotpAlgorithm>,
    onTryStrongBox: (TotpAlgorithm) -> Unit,
    onOpenInfo: () -> Unit,
    navigationBar: @Composable () -> Unit,
) {
    val productName = stringResource(R.string.product_name)
    Scaffold(
        topBar = { KeltKeyTopBar(onOpenInfo) },
        bottomBar = navigationBar,
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            SettingsSection(stringResource(R.string.settings_provider_heading)) {
                Text(providerStatusText(providerState))
                ProviderSetup(settingsFallbackShown, onOpenSettings)
            }
            SettingsSection(stringResource(R.string.attestation_heading)) {
                Text(stringResource(R.string.attestation_explanation, productName))
                Text(stringResource(R.string.attestation_explanation_turn_off, productName))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = sendAttestation,
                            role = Role.Switch,
                            onValueChange = onSendAttestationChange,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // The whole row is the control, so the Switch itself must not be separately clickable.
                    Text(stringResource(R.string.attestation_toggle), Modifier.weight(1f))
                    Switch(checked = sendAttestation, onCheckedChange = null)
                }
            }
            if (stoppedAlgorithms.isNotEmpty()) {
                SettingsSection(stringResource(R.string.settings_strongbox_heading)) {
                    Text(stringResource(R.string.settings_strongbox_stopped, productName))
                    stoppedAlgorithms.forEach { alg ->
                        OutlinedButton(onClick = { onTryStrongBox(alg) }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.try_strongbox_again, stringResource(alg.labelRes)))
                        }
                    }
                }
            }
        }
    }
}

/** A section of the Settings tab: the plain heading [title], then [content]. */
@Composable
private fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        content()
    }
}
