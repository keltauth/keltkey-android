package app.keltkey.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.keltkey.R
import app.keltkey.data.StartView
import app.keltkey.keystore.KeyKind
import app.keltkey.keystore.StrongBoxState
import app.keltkey.ui.KeltKeySnackbarHost
import app.keltkey.ui.credentials.KeltKeyTopBar
import app.keltkey.ui.onboarding.OpenPasskeySettings
import app.keltkey.ui.onboarding.ProviderServiceLimitHint
import app.keltkey.ui.onboarding.ProviderSetupSteps
import app.keltkey.ui.onboarding.ProviderState
import app.keltkey.ui.onboarding.ProviderStatusRow

/**
 * The Settings tab, the third main tab (setup-settings-info-tabs M7, §6, §6.1). Six sections in the
 * order of strongbox-self-test R7.3, with *Site icons* after *Attestation* (network-on-request M5, T13; the
 * section *App checks* is gone, app-check-on-use M8), each one collapsible header with its heading that expands the
 * explanation, followed by the controls, which are shown whether the explanation is expanded or not.
 * *Passkey provider* (app-check-on-use M7, §8): below the header the provider status row (M29), *Open passkey
 * settings* and a gap while turned off or unknown, the notification status row and, while notifications are off,
 * *Turn on notifications*; as explanation its own intro, the shared setup steps, the service-limit hint (M5) and
 * why KeltKey needs notifications, then *Open passkey settings* while turned on and *Open notification settings*
 * while notifications are on.
 * *Attestation*: the attestation paragraphs (M8) and the switch. *Site icons* (network-on-request M3, M5,
 * T13): the switch's explanation, ending with the row *Passkeys without a site icon* with *Show*, hidden while
 * no such passkey exists; below the header the *Confirm before downloading a site icon* switch. *TOTP codes*: a brief explanation and
 * the *Enable TOTP codes* switch (M17). *Start view*: the start-view control (M19), the only control
 * disabled while TOTP codes are off. *Hardware capabilities* (strongbox-self-test M10, §9.1): the
 * StrongBox state of each key kind and *Retest*, disabled only while the probe runs. The probe's
 * [banner] comes first (T15). The expansion states are hoisted into MainActivity (R5.8); no "turned off"
 * card (M12).
 */
@Composable
fun SettingsScreen(
    providerState: ProviderState,
    settingsFallbackShown: Boolean,
    onOpenSettings: () -> Unit,
    /** Whether KeltKey may show notifications (app-check-on-use M7). */
    notificationsOn: Boolean,
    /** *Turn on notifications*: Android's permission dialog or its notification settings (T11). */
    onTurnOnNotifications: () -> Unit,
    /** *Open notification settings*: Android's notification settings for KeltKey. */
    onOpenNotificationSettings: () -> Unit,
    sendAttestation: Boolean,
    onSendAttestationChange: (Boolean) -> Unit,
    /** *Confirm before downloading a site icon* (network-on-request M3). */
    confirmIconTapDownloads: Boolean,
    onConfirmIconTapDownloadsChange: (Boolean) -> Unit,
    /** The current number of passkeys without a site icon (network-on-request M5); 0 hides the row. */
    iconsMissing: Int,
    /** *Show*: opens the list of missing site icons (network-on-request M2). */
    onShowIconOffer: () -> Unit,
    totpEnabled: Boolean,
    onTotpEnabledChange: (Boolean) -> Unit,
    startView: StartView,
    onStartViewChange: (StartView) -> Unit,
    providerExplained: Boolean,
    onToggleProviderExplained: () -> Unit,
    attestationExplained: Boolean,
    onToggleAttestationExplained: () -> Unit,
    iconsExplained: Boolean,
    onToggleIconsExplained: () -> Unit,
    totpExplained: Boolean,
    onToggleTotpExplained: () -> Unit,
    startViewExplained: Boolean,
    onToggleStartViewExplained: () -> Unit,
    /** The StrongBox state of each key kind (strongbox-self-test R7.1). */
    capabilities: Map<KeyKind, StrongBoxState>,
    probeRunning: Boolean,
    /** The kinds whose TEE test key Keystore put into software in this process (insecure-build M6, T10). */
    softwareKinds: Set<KeyKind>,
    onRetest: () -> Unit,
    hardwareExplained: Boolean,
    onToggleHardwareExplained: () -> Unit,
    /** The probe's banner (strongbox-self-test T15), composed first. */
    banner: @Composable () -> Unit,
    onOpenInfo: () -> Unit,
    navigationBar: @Composable () -> Unit,
    /** The main views' shared Snackbar state (network-on-request T19). */
    snackbarHostState: SnackbarHostState,
) {
    val productName = stringResource(R.string.product_name)
    Scaffold(
        topBar = { KeltKeyTopBar(onOpenInfo) },
        bottomBar = navigationBar,
        snackbarHost = { KeltKeySnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            banner()
            SettingsSection(
                stringResource(R.string.settings_provider_heading),
                providerExplained,
                onToggleProviderExplained,
                explanation = {
                    // Settings-only intro; no "not Preferred" hint here, it stays on the setup step (M5, M16).
                    Text(stringResource(R.string.settings_provider_intro, productName))
                    ProviderSetupSteps()
                    ProviderServiceLimitHint()
                    Text(stringResource(R.string.settings_notifications_explanation, productName))
                    // While turned on, the button is hidden in the collapsed explanation (M16).
                    if (providerState == ProviderState.Enabled) OpenPasskeySettings(settingsFallbackShown, onOpenSettings)
                    if (notificationsOn) {
                        OutlinedButton(onClick = onOpenNotificationSettings) {
                            Text(stringResource(R.string.settings_open_notification_settings))
                        }
                    }
                },
            ) {
                // The status row for every status, as on the setup step (M29); the order of app-check-on-use M7.
                ProviderStatusRow(providerState)
                // Disabled and Unknown; NoCredentialManager never reaches the Settings tab (gateScreen).
                val providerButton = providerState != ProviderState.Enabled
                if (providerButton) {
                    OpenPasskeySettings(settingsFallbackShown, onOpenSettings)
                    Spacer(Modifier.height(12.dp)) // on top of the column's 12 dp, between the two blocks
                }
                NotificationStatusRow(notificationsOn)
                if (!notificationsOn) {
                    Button(onClick = onTurnOnNotifications) {
                        Text(stringResource(R.string.settings_notifications_enable))
                    }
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
                stringResource(R.string.settings_icons_heading),
                iconsExplained,
                onToggleIconsExplained,
                explanation = {
                    Text(stringResource(R.string.settings_icon_taps_explanation, productName))
                    // The row ends the explanation while passkeys lack an icon (M5, T13).
                    if (iconsMissing > 0) IconsMissingRow(iconsMissing, onShowIconOffer)
                },
            ) {
                SwitchRow(
                    stringResource(R.string.settings_icon_taps_toggle),
                    confirmIconTapDownloads,
                    onConfirmIconTapDownloadsChange,
                )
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
            // The header of *Start view* stays expandable while TOTP codes are off; only its control is
            // disabled (setup-settings-info-tabs M17, §6.1).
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
            // Hardware capabilities, never disabled by totpEnabled (strongbox-self-test M10, §9.1).
            SettingsSection(
                stringResource(R.string.settings_hardware_heading),
                hardwareExplained,
                onToggleHardwareExplained,
                explanation = { Text(stringResource(R.string.settings_hardware_explanation, productName)) },
            ) {
                val kinds = listOf(
                    KeyKind.PASSKEY to stringResource(R.string.nav_passkeys),
                    KeyKind.HMAC_SHA1 to stringResource(R.string.hardware_kind_codes, stringResource(R.string.algorithm_sha1)),
                    KeyKind.HMAC_SHA256 to stringResource(R.string.hardware_kind_codes, stringResource(R.string.algorithm_sha256)),
                    KeyKind.HMAC_SHA512 to stringResource(R.string.hardware_kind_codes, stringResource(R.string.algorithm_sha512)),
                )
                kinds.forEach { (kind, label) ->
                    // Where new keys of this kind go, so no state reads as if the kind did not work.
                    val shown = capabilityShown(capabilities[kind] ?: StrongBoxState.UNKNOWN, kind in softwareKinds, probeRunning)
                    val state = when (shown) {
                        CapabilityShown.STRONGBOX -> R.string.security_level_strongbox
                        CapabilityShown.TEE -> R.string.security_level_tee
                        CapabilityShown.SOFTWARE -> R.string.security_level_software
                        CapabilityShown.TESTING -> R.string.hardware_state_testing
                        CapabilityShown.UNKNOWN -> R.string.hardware_state_unknown
                    }
                    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
                        Text(label, Modifier.weight(1f))
                        if (shown == CapabilityShown.SOFTWARE) {
                            // insecure-build M6, T10: the crossed-out padlock in the error colour; no tap action (M18).
                            Icon(
                                painterResource(R.drawable.ic_no_encryption),
                                contentDescription = null,
                                Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.error,
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(stringResource(state))
                    }
                }
                val retestLabel = stringResource(R.string.hardware_retest_a11y)
                OutlinedButton(
                    onClick = onRetest,
                    modifier = Modifier.semantics { contentDescription = retestLabel },
                    enabled = !probeRunning,
                ) {
                    Text(stringResource(R.string.hardware_retest))
                }
            }
        }
    }
}

/**
 * A Settings section (setup-settings-info-tabs M16, §6.1): the header row [title] with a chevron, a
 * heading with its expansion state and a show / hide click label, as [app.keltkey.ui.onboarding.InfoSection]'s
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

/**
 * The notification status row (app-check-on-use M7, §8), on the Settings tab only, with the shape of
 * [ProviderStatusRow]: a decorative icon, then the line; top-aligned.
 */
@Composable
private fun NotificationStatusRow(on: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        if (on) {
            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        } else {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.width(12.dp))
        val text = if (on) {
            stringResource(R.string.settings_notifications_on)
        } else {
            stringResource(R.string.settings_notifications_off, stringResource(R.string.product_name))
        }
        Text(text, Modifier.weight(1f))
    }
}

/**
 * The row *Passkeys without a site icon: N* with *Show* (network-on-request M5, T13), composed either below
 * the switch or in the explanation, never both. Not merged, so TalkBack reads the count and then the button.
 */
@Composable
private fun IconsMissingRow(count: Int, onShow: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.settings_icons_missing, count), Modifier.weight(1f))
        OutlinedButton(onClick = onShow) { Text(stringResource(R.string.passkey_icons_show)) }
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
