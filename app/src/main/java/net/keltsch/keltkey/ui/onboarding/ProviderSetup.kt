package net.keltsch.keltkey.ui.onboarding

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import net.keltsch.keltkey.R

// The setup content shared by the setup step and the Settings tab (setup-settings-info-tabs M5, §5.2), so
// the texts cannot drift. Coexistence model: the password manager stays the Preferred service, KeltKey is
// an Additional service. Never links to the autofill service picker.

/** The two setup steps (setup-settings-info-tabs M5); the second quotes Android's list, so it names app_name (§8.1). */
@Composable
fun ProviderSetupSteps() {
    Text(stringResource(R.string.onboarding_setup_steps, stringResource(R.string.app_name)))
}

/** The service-limit hint (setup-settings-info-tabs M5), on the setup step and in the Settings tab's Passkey provider explanation. */
@Composable
fun ProviderServiceLimitHint() {
    Text(stringResource(R.string.onboarding_service_limit))
}

/** The "not Preferred" hint (setup-settings-info-tabs M5), on the setup step only. */
@Composable
fun ProviderNotPreferredHint() {
    Text(stringResource(R.string.onboarding_not_preferred, stringResource(R.string.product_name)))
}

/** *Open passkey settings*, and the fallback hint after a failed attempt (setup-settings-info-tabs M5, M16). */
@Composable
fun OpenPasskeySettings(settingsFallbackShown: Boolean, onOpenSettings: () -> Unit) {
    Button(onClick = onOpenSettings) { Text(stringResource(R.string.open_passkey_settings)) }
    if (settingsFallbackShown) Text(stringResource(R.string.settings_fallback))
}

/**
 * The provider status line of the setup step and the Settings tab (welcome-gate-info-page M11), with
 * product_name (setup-settings-info-tabs §8.1).
 */
@Composable
fun providerStatusText(state: ProviderState): String {
    val productName = stringResource(R.string.product_name)
    return when (state) {
        ProviderState.Enabled -> stringResource(R.string.status_enabled, productName)
        ProviderState.Disabled -> stringResource(R.string.status_disabled, productName)
        // NoCredentialManager never reaches these screens (gateScreen); grouped to keep the when total.
        ProviderState.Unknown, ProviderState.NoCredentialManager -> stringResource(R.string.status_unknown)
    }
}
