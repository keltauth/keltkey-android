package net.keltsch.keltkey.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import net.keltsch.keltkey.R

/**
 * The blocking screen for a phone without Android's Credential Manager service (welcome-gate-info-page
 * M12, T12): shown instead of every other screen; nothing to do but leave the app.
 */
@Composable
fun NoCredentialManagerScreen() {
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
            WarningCard(stringResource(R.string.no_credential_manager_heading)) {
                Text(stringResource(R.string.no_credential_manager, productName))
                Text(stringResource(R.string.no_credential_manager_hint))
            }
        }
    }
}
