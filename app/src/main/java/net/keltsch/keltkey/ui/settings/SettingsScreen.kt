package net.keltsch.keltkey.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import net.keltsch.keltkey.R
import net.keltsch.keltkey.data.StartView
import net.keltsch.keltkey.totp.TotpAlgorithm
import net.keltsch.keltkey.ui.credentials.KeltKeyTopBar
import net.keltsch.keltkey.ui.onboarding.OpenPasskeySettings
import net.keltsch.keltkey.ui.onboarding.ProviderServiceLimitHint
import net.keltsch.keltkey.ui.onboarding.ProviderSetupSteps
import net.keltsch.keltkey.ui.onboarding.ProviderState
import net.keltsch.keltkey.ui.onboarding.providerStatusText

/**
 * The Settings tab, the third main tab (setup-settings-info-tabs M7, M16, §6, §6.1). Five sections, each
 * one collapsible header with its heading that expands the explanation, followed by the controls, which
 * are shown whether the explanation is expanded or not. *Passkey provider*: its own intro, the shared setup steps
 * and the service-limit hint (M5) as explanation; below the header the status and *Open passkey settings* by provider status,
 * and while KeltKey is turned on the button is the explanation's last item instead. *Attestation*: the
 * attestation paragraphs (M8) and the switch. *TOTP codes*: a brief explanation and the *Enable TOTP codes*
 * switch (M17). *Key storage for codes*: the *TEE | StrongBox* choice per algorithm (M18). *Start view*:
 * the start-view control (M19). The controls of the last two are disabled while TOTP codes are off. The
 * expansion states are hoisted into MainActivity (R5.8); no "turned off" card (M12).
 */
@Composable
fun SettingsScreen(
    providerState: ProviderState,
    settingsFallbackShown: Boolean,
    onOpenSettings: () -> Unit,
    sendAttestation: Boolean,
    onSendAttestationChange: (Boolean) -> Unit,
    totpEnabled: Boolean,
    onTotpEnabledChange: (Boolean) -> Unit,
    useStrongBox: Map<TotpAlgorithm, Boolean>,
    onUseStrongBoxChange: (TotpAlgorithm, Boolean) -> Unit,
    startView: StartView,
    onStartViewChange: (StartView) -> Unit,
    providerExplained: Boolean,
    onToggleProviderExplained: () -> Unit,
    attestationExplained: Boolean,
    onToggleAttestationExplained: () -> Unit,
    totpExplained: Boolean,
    onToggleTotpExplained: () -> Unit,
    keyStorageExplained: Boolean,
    onToggleKeyStorageExplained: () -> Unit,
    startViewExplained: Boolean,
    onToggleStartViewExplained: () -> Unit,
    onOpenInfo: () -> Unit,
    navigationBar: @Composable () -> Unit,
) {
    val productName = stringResource(R.string.product_name)
    // Material 3's disabled content colour for the algorithm labels while TOTP codes are off (§6.1).
    val disabledLabelColor = if (totpEnabled) Color.Unspecified else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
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
            SettingsSection(
                stringResource(R.string.settings_provider_heading),
                providerExplained,
                onToggleProviderExplained,
                explanation = {
                    // Settings-only intro; no "not Preferred" hint here, it stays on the setup step (M5, M16).
                    Text(stringResource(R.string.settings_provider_intro, productName))
                    ProviderSetupSteps()
                    ProviderServiceLimitHint()
                    // While turned on, the button is hidden in the collapsed explanation (M16).
                    if (providerState == ProviderState.Enabled) OpenPasskeySettings(settingsFallbackShown, onOpenSettings)
                },
            ) {
                when (providerState) {
                    ProviderState.Enabled ->
                        StatusRow(Icons.Filled.CheckCircle, MaterialTheme.colorScheme.primary, providerStatusText(providerState))
                    ProviderState.Disabled -> {
                        StatusRow(Icons.Filled.Warning, MaterialTheme.colorScheme.error, providerStatusText(providerState))
                        OpenPasskeySettings(settingsFallbackShown, onOpenSettings)
                    }
                    // No status text for an unknown status. NoCredentialManager never reaches the Settings tab
                    // (gateScreen); grouped to keep the when total.
                    ProviderState.Unknown, ProviderState.NoCredentialManager ->
                        OpenPasskeySettings(settingsFallbackShown, onOpenSettings)
                }
            }
            SettingsSection(
                stringResource(R.string.attestation_heading),
                attestationExplained,
                onToggleAttestationExplained,
                explanation = {
                    Text(stringResource(R.string.attestation_explanation, productName))
                    Text(stringResource(R.string.attestation_explanation_turn_off, productName))
                },
            ) {
                SwitchRow(stringResource(R.string.attestation_toggle), sendAttestation, onSendAttestationChange)
            }
            SettingsSection(
                stringResource(R.string.settings_totp_heading),
                totpExplained,
                onToggleTotpExplained,
                explanation = { Text(stringResource(R.string.settings_totp_explanation, productName)) },
            ) {
                // Always enabled (M17).
                SwitchRow(stringResource(R.string.settings_totp_toggle, productName), totpEnabled, onTotpEnabledChange)
            }
            // The headers of the last two sections stay expandable while TOTP codes are off; only their
            // controls are disabled (M17, §6.1).
            SettingsSection(
                stringResource(R.string.settings_key_storage_heading),
                keyStorageExplained,
                onToggleKeyStorageExplained,
                explanation = { Text(stringResource(R.string.settings_strongbox_explanation, productName)) },
            ) {
                TotpAlgorithm.entries.forEach { alg ->
                    val on = useStrongBox.getValue(alg)
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(alg.labelRes), color = disabledLabelColor)
                        val options = listOf(false to R.string.security_level_tee, true to R.string.security_level_strongbox)
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            options.forEachIndexed { index, (toStrongBox, label) ->
                                SegmentedButton(
                                    selected = on == toStrongBox,
                                    // Tapping the selected option is no change (T12).
                                    onClick = { if (on != toStrongBox) onUseStrongBoxChange(alg, toStrongBox) },
                                    shape = SegmentedButtonDefaults.itemShape(index, options.size),
                                    enabled = totpEnabled,
                                    label = { Text(stringResource(label)) },
                                )
                            }
                        }
                    }
                }
            }
            SettingsSection(
                stringResource(R.string.settings_start_view_heading),
                startViewExplained,
                onToggleStartViewExplained,
                explanation = { Text(stringResource(R.string.settings_start_view, productName)) },
            ) {
                val options = listOf(StartView.PASSKEYS to R.string.nav_passkeys, StartView.CODES to R.string.nav_codes)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    options.forEachIndexed { index, (option, label) ->
                        SegmentedButton(
                            selected = startView == option,
                            onClick = { onStartViewChange(option) },
                            shape = SegmentedButtonDefaults.itemShape(index, options.size),
                            enabled = totpEnabled,
                            label = { Text(stringResource(label)) },
                        )
                    }
                }
            }
        }
    }
}

/**
 * A Settings section (setup-settings-info-tabs M16, §6.1): the header row [title] with a chevron, a
 * heading with its expansion state and a show / hide click label, as [net.keltsch.keltkey.ui.onboarding.InfoSection]'s
 * header; while [explained], [explanation]; then [controls], shown whether the explanation is expanded
 * or not; all inside one outlined card, the frame of InfoSection without its warning colours, with 16 dp
 * padding on every side (M16, §6.1). No animation.
 */
@Composable
private fun SettingsSection(
    title: String,
    explained: Boolean,
    onToggleExplained: () -> Unit,
    explanation: @Composable ColumnScope.() -> Unit,
    controls: @Composable ColumnScope.() -> Unit,
) {
    val stateWords = stringResource(if (explained) R.string.section_expanded else R.string.section_collapsed)
    val clickLabel = stringResource(if (explained) R.string.section_hide else R.string.section_show)
    OutlinedCard(Modifier.fillMaxWidth(), colors = CardDefaults.outlinedCardColors(), border = CardDefaults.outlinedCardBorder()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(onClickLabel = clickLabel, onClick = onToggleExplained)
                .semantics(mergeDescendants = true) {
                    heading()
                    stateDescription = stateWords
                }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            Icon(if (explained) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null)
        }
        Column(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (explained) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), content = explanation)
            }
            controls()
        }
    }
}

/** The provider status line (§6.1): a decorative [icon] in [tint], because [text] says the status. */
@Composable
private fun StatusRow(icon: ImageVector, tint: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = tint)
        Spacer(Modifier.width(12.dp))
        Text(text)
    }
}

/**
 * A switch row: the whole row is the control (`toggleable` with `Role.Switch`), so the [Switch] itself
 * is not separately clickable.
 */
@Composable
private fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}
