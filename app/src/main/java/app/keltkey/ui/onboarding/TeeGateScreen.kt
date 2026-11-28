package app.keltkey.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.keltkey.R

/**
 * The TEE gate (tee-hardware-gate M3, M4, M6, T8, §7.3): shown instead of every other screen while the
 * TEE test runs ([testing]) or after it failed in this process. No button, no link, no Info button; back
 * leaves the app.
 */
@Composable
fun TeeGateScreen(testing: Boolean) {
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
            if (testing) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                    Text(stringResource(R.string.tee_gate_testing))
                }
            } else {
                WarningCard(stringResource(R.string.tee_gate_heading)) {
                    Text(stringResource(R.string.tee_gate, productName))
                    Text(stringResource(R.string.tee_gate_hint, productName))
                }
            }
        }
    }
}
