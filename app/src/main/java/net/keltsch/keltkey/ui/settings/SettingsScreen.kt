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
 * status with the shared setup content (M3), the attestation explanation and switch, and the TOTP
 * section with one *Use StrongBox for ‹algorithm›* switch per algorithm (M18).
 * No section is collapsible; no "turned off" card (R4.4).
 */
@Composable
fun SettingsScreen(
    providerState: ProviderState,
    settingsFallbackShown: Boolean,
    onOpenSettings: () -> Unit,
    sendAttestation: Boolean,
    onSendAttestationChange: (Boolean) -> Unit,
    useStrongBox: Map<TotpAlgorithm, Boolean>,
    onUseStrongBoxChange: (TotpAlgorithm, Boolean) -> Unit,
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
            SettingsSection(stringResource(R.string.settings_totp_heading)) {
                Text(stringResource(R.string.settings_strongbox_explanation, productName))
                TotpAlgorithm.entries.forEach { alg ->
                    val on = useStrongBox[alg] ?: true
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = on,
                                role = Role.Switch,
                                onValueChange = { onUseStrongBoxChange(alg, it) },
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.settings_use_strongbox, stringResource(alg.labelRes)),
                            Modifier.weight(1f),
                        )
                        Switch(checked = on, onCheckedChange = null)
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
