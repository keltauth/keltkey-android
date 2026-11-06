package net.keltsch.keltkey.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import net.keltsch.keltkey.R

/**
 * The setup step after the Welcome page (setup-settings-info-tabs M2, M4, M5, M15, §5.2): the logo and
 * app name, the heading, the intro, the provider status and the shared setup content. No skip, no back
 * arrow; system back leaves the app (`backTarget(SETUP)` is null). *Continue* appears only while the
 * status is unknown and after the user opened the passkey settings from here.
 */
@Composable
fun SetupScreen(
    providerState: ProviderState,
    settingsFallbackShown: Boolean,
    onOpenSettings: () -> Unit,
    onContinue: () -> Unit,
) {
    var settingsOpened by rememberSaveable { mutableStateOf(false) }
    val productName = stringResource(R.string.product_name)
    Scaffold { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AppHeader()
            Text(
                stringResource(R.string.onboarding_setup_heading),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            Text(stringResource(R.string.setup_step_intro, productName))
            Text(providerStatusText(providerState), style = MaterialTheme.typography.bodyMedium)
            // The shared setup content, expanded (setup-settings-info-tabs M5, §5.2).
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ProviderSetupSteps()
                OpenPasskeySettings(settingsFallbackShown) {
                    settingsOpened = true
                    onOpenSettings()
                }
                ProviderServiceLimitHint()
                ProviderNotPreferredHint()
            }
            if (setupContinueShown(providerState, settingsOpened)) {
                Button(onClick = onContinue, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.continue_button))
                }
            }
        }
    }
}
