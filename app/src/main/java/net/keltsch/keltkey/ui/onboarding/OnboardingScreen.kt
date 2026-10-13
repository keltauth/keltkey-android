package net.keltsch.keltkey.ui.onboarding

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import net.keltsch.keltkey.R

/** Whether KeltKey is enabled as a credential provider; [Unknown] if the check failed. */
enum class ProviderState { Enabled, Disabled, Unknown }

/**
 * Setup and warnings (design §14). Coexistence model: the password manager stays the Preferred
 * service, KeltKey is an Additional service. Never links to the autofill service picker.
 */
@Composable
fun OnboardingScreen(
    providerState: ProviderState,
    settingsFallbackShown: Boolean,
    sendAttestation: Boolean,
    onSendAttestationChange: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onContinue: () -> Unit,
) {
    val appName = stringResource(R.string.app_name)
    Scaffold { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Decorative next to the app name, so it is not announced separately (R4.4).
            Image(
                painterResource(R.drawable.ic_logo),
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(156.dp, 96.dp),
            )
            Text(
                appName,
                Modifier.align(Alignment.CenterHorizontally),
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(stringResource(R.string.onboarding_what))

            Text(stringResource(R.string.onboarding_setup_heading), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.onboarding_setup_steps, appName))
            Button(onClick = onOpenSettings) { Text(stringResource(R.string.open_passkey_settings)) }
            if (settingsFallbackShown) Text(stringResource(R.string.settings_fallback))
            Text(
                when (providerState) {
                    ProviderState.Enabled -> stringResource(R.string.status_enabled, appName)
                    ProviderState.Disabled -> stringResource(R.string.status_disabled)
                    ProviderState.Unknown -> stringResource(R.string.status_unknown)
                },
                style = MaterialTheme.typography.titleSmall,
            )
            Text(stringResource(R.string.onboarding_service_limit))
            Text(stringResource(R.string.onboarding_not_preferred, appName))

            Text(stringResource(R.string.onboarding_create_heading), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.onboarding_create, appName))

            Text(stringResource(R.string.attestation_heading), style = MaterialTheme.typography.titleLarge)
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
            Text(stringResource(R.string.attestation_explanation, appName))

            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.warning_heading), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.warning_destroy, appName))
                    Text(stringResource(R.string.warning_no_backup))
                    Text(stringResource(R.string.warning_replace, appName))
                }
            }

            OutlinedButton(onClick = onContinue, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.continue_button))
            }
        }
    }
}
