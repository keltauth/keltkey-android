package app.keltkey.ui.onboarding

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.keltkey.R
import app.keltkey.ui.ListText

// The setup content shared by the setup step and the Settings tab (setup-settings-info-tabs M5, §5.2), so
// the texts cannot drift. Coexistence model: the password manager stays the Preferred service, KeltKey is
// an Additional service. Never links to the autofill service picker.

/** The two setup steps (setup-settings-info-tabs M5); the second quotes Android's list, so it names app_name (§8.1). */
@Composable
fun ProviderSetupSteps() {
    ListText(stringResource(R.string.onboarding_setup_steps, stringResource(R.string.app_name)))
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
 * The provider status row of the setup step and the Settings tab (setup-settings-info-tabs M28, M29, T9):
 * a decorative icon, because the text says the status, then the status line, which names what is turned on
 * ("Passkeys turned on.", app-check-on-use M7). Top-aligned, so the icon
 * stays with the first line when the text wraps.
 */
@Composable
fun ProviderStatusRow(state: ProviderState) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        when (state) {
            ProviderState.Enabled ->
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            ProviderState.Disabled ->
                Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            // NoCredentialManager never reaches these screens (gateScreen); grouped to keep the when total.
            ProviderState.Unknown, ProviderState.NoCredentialManager ->
                Icon(
                    painterResource(R.drawable.ic_help),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
        }
        Spacer(Modifier.width(12.dp))
        Text(providerStatusText(state), Modifier.weight(1f))
    }
}

/**
 * The provider status line (setup-settings-info-tabs M28; the wording of app-check-on-use M7): the two
 * instructions quote Android's list, so they name app_name (§8.1).
 */
@Composable
private fun providerStatusText(state: ProviderState): String {
    val appName = stringResource(R.string.app_name)
    return when (state) {
        ProviderState.Enabled -> stringResource(R.string.status_enabled)
        ProviderState.Disabled -> stringResource(R.string.status_disabled, appName)
        // NoCredentialManager never reaches these screens (gateScreen); grouped to keep the when total.
        ProviderState.Unknown, ProviderState.NoCredentialManager -> stringResource(R.string.status_unknown, appName)
    }
}
