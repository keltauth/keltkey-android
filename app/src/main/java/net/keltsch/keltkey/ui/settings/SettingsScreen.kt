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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import net.keltsch.keltkey.ui.onboarding.InfoSection
import net.keltsch.keltkey.ui.onboarding.OpenPasskeySettings
import net.keltsch.keltkey.ui.onboarding.ProviderSetupHints
import net.keltsch.keltkey.ui.onboarding.ProviderSetupSteps
import net.keltsch.keltkey.ui.onboarding.ProviderState
import net.keltsch.keltkey.ui.onboarding.providerStatusText

/**
 * The Settings tab, the third main tab (setup-settings-info-tabs M7, M16, §6, §6.1). Every section has
 * one look: a heading, a collapsed explanation, then the control. *Passkey provider*: the shared setup
 * steps and hints (M5) as explanation, the status with a check-circle icon while KeltKey is turned on,
 * else the status and *Open passkey settings*. *Attestation*: the attestation paragraphs (M8) and the
 * switch. *TOTP codes*: a brief explanation, the *Enable TOTP codes* switch (M17), and a collapsed
 * subsection with the three StrongBox switches (M18) and the start-view control (M19), disabled while
 * TOTP codes are off. The expansion states are hoisted into MainActivity (R5.6); no "turned off" card (M12).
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
    totpOptionsExpanded: Boolean,
    onToggleTotpOptions: () -> Unit,
    onOpenInfo: () -> Unit,
    navigationBar: @Composable () -> Unit,
) {
    val productName = stringResource(R.string.product_name)
    // Material 3's disabled content colour for the subsection's labels while TOTP codes are off (§6.1).
    val subsectionLabelColor = if (totpEnabled) Color.Unspecified else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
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
                SettingsExplanation(providerExplained, onToggleProviderExplained) {
                    ProviderSetupSteps()
                    ProviderSetupHints()
                }
                if (providerState == ProviderState.Enabled) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Text(providerStatusText(ProviderState.Enabled))
                    }
                } else {
                    Text(providerStatusText(providerState))
                    OpenPasskeySettings(settingsFallbackShown, onOpenSettings)
                }
            }
            SettingsSection(stringResource(R.string.attestation_heading)) {
                SettingsExplanation(attestationExplained, onToggleAttestationExplained) {
                    Text(stringResource(R.string.attestation_explanation, productName))
                    Text(stringResource(R.string.attestation_explanation_turn_off, productName))
                }
                SwitchRow(stringResource(R.string.attestation_toggle), sendAttestation, onSendAttestationChange)
            }
            SettingsSection(stringResource(R.string.settings_totp_heading)) {
                SettingsExplanation(totpExplained, onToggleTotpExplained) {
                    Text(stringResource(R.string.settings_totp_explanation, productName))
                }
                // Always enabled (M17).
                SwitchRow(stringResource(R.string.settings_totp_toggle, productName), totpEnabled, onTotpEnabledChange)
                // Can still be expanded while TOTP codes are off, so the disabled controls stay visible (§6.1).
                InfoSection(
                    stringResource(R.string.settings_totp_options_heading),
                    stringResource(R.string.settings_totp_options_summary),
                    totpOptionsExpanded,
                    onToggleTotpOptions,
                ) {
                    Text(stringResource(R.string.settings_strongbox_explanation, productName))
                    TotpAlgorithm.entries.forEach { alg ->
                        SwitchRow(
                            stringResource(R.string.settings_use_strongbox, stringResource(alg.labelRes)),
                            checked = useStrongBox.getValue(alg),
                            onCheckedChange = { onUseStrongBoxChange(alg, it) },
                            enabled = totpEnabled,
                            labelColor = subsectionLabelColor,
                        )
                    }
                    Text(stringResource(R.string.settings_start_view, productName), color = subsectionLabelColor)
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
}

/** A section of the Settings tab (M16): the heading [title], then [content] (explanation and control). */
@Composable
private fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        content()
    }
}

/**
 * A section's collapsed explanation (setup-settings-info-tabs M16, §6.1): a 48 dp row "Explanation" with
 * a chevron, then [content] while [expanded]. Toggled by "show" / "hide" with its expansion state, as
 * [InfoSection]. No animation.
 */
@Composable
private fun SettingsExplanation(expanded: Boolean, onToggle: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val stateWords = stringResource(if (expanded) R.string.section_expanded else R.string.section_collapsed)
    val clickLabel = stringResource(if (expanded) R.string.section_hide else R.string.section_show)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClickLabel = clickLabel, onClick = onToggle)
            .semantics(mergeDescendants = true) { stateDescription = stateWords },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.settings_explanation),
            Modifier.weight(1f),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelLarge,
        )
        Icon(if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null)
    }
    if (expanded) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

/**
 * A switch row: the whole row is the control (`toggleable` with `Role.Switch`), so the [Switch] itself
 * is not separately clickable. Disabled rows use [labelColor] (§6.1).
 */
@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    labelColor: Color = Color.Unspecified,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), color = labelColor)
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}
