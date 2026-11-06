package net.keltsch.keltkey.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import net.keltsch.keltkey.R

/**
 * The Welcome page (welcome-gate-info-page M2, M4): the intro, the backup warning, the checkbox and
 * Continue, enabled only while the box is ticked. The box is never persisted (T17). Continue passes the
 * checkbox statement as shown; a repeated visit looks exactly like the first (store-accepted-condition-text M5).
 */
@Composable
fun WelcomeScreen(onContinue: (String) -> Unit) {
    var checked by rememberSaveable { mutableStateOf(false) }
    val productName = stringResource(R.string.product_name)
    // Resolved once: the label shown is exactly the text stored on Continue (store-accepted-condition-text T5).
    val statement = stringResource(R.string.welcome_confirm, productName)
    Scaffold { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AppIntro()
            WarningCard(stringResource(R.string.warning_heading)) { WarningParagraphs() }
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = checked,
                        role = Role.Checkbox,
                        onValueChange = { checked = it },
                    )
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // The whole row is the control, so the Checkbox itself must not be separately clickable.
                Checkbox(checked = checked, onCheckedChange = null)
                Spacer(Modifier.width(12.dp))
                Text(statement, Modifier.weight(1f))
            }
            Button(onClick = { onContinue(statement) }, enabled = checked, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.continue_button))
            }
        }
    }
}
