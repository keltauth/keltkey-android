package net.keltsch.keltkey.ui.onboarding

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import net.keltsch.keltkey.R

/**
 * The setup content shared by the setup step and the Settings tab (setup-settings-info-tabs M3): the
 * steps, *Open passkey settings*, the settings fallback hint after a failed attempt, the service-limit
 * hint and the "not Preferred" hint. Coexistence model: the password manager stays the Preferred
 * service, KeltKey is an Additional service. Never links to the autofill service picker.
 */
@Composable
fun ColumnScope.ProviderSetup(settingsFallbackShown: Boolean, onOpenSettings: () -> Unit) {
    val appName = stringResource(R.string.app_name)
    Text(stringResource(R.string.onboarding_setup_steps, appName))
    Button(onClick = onOpenSettings) { Text(stringResource(R.string.open_passkey_settings)) }
    if (settingsFallbackShown) Text(stringResource(R.string.settings_fallback))
    Text(stringResource(R.string.onboarding_service_limit))
    Text(stringResource(R.string.onboarding_not_preferred, stringResource(R.string.product_name)))
}

/** The provider status line of the setup step and the Settings tab (welcome-gate-info-page M11). */
@Composable
fun providerStatusText(state: ProviderState): String {
    val productName = stringResource(R.string.product_name)
    return when (state) {
        ProviderState.Enabled -> stringResource(R.string.status_enabled, productName)
        ProviderState.Disabled -> stringResource(R.string.status_disabled, productName)
        // NoCredentialManager never reaches these screens (shownScreen); grouped to keep the when total.
        ProviderState.Unknown, ProviderState.NoCredentialManager -> stringResource(R.string.status_unknown)
    }
}
