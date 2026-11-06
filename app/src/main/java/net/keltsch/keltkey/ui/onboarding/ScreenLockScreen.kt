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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import net.keltsch.keltkey.R

/**
 * The screen-lock gate, after the blocking screen without a Credential Manager (setup-settings-info-tabs
 * M2, M3, §5.1): shown while the phone has no screen lock. The large header, the heading, the text that KeltKey's keys require a screen
 * lock, the red keys-destroyed note while [keysDestroyed] (any passkey or TOTP code entry is stored,
 * T10), and *Set screen lock*. No back arrow; system back leaves the app (`backTarget(SCREEN_LOCK)` is null).
 */
@Composable
fun ScreenLockScreen(keysDestroyed: Boolean, onSetScreenLock: () -> Unit) {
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
                stringResource(R.string.screen_lock_heading),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            Text(stringResource(R.string.screen_lock_text, productName))
            if (keysDestroyed) {
                WarningCard(stringResource(R.string.screen_lock_destroyed_heading)) {
                    Text(stringResource(R.string.screen_lock_destroyed, productName))
                }
            }
            Button(onClick = onSetScreenLock, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.screen_lock_button))
            }
        }
    }
}
