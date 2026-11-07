package app.keltkey.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.keltkey.R
import app.keltkey.keystore.ProbeProgress

/**
 * The probe's banner (strongbox-self-test M9, T15, §9.2): while [progress] is not null, a card with the
 * kind being tested of all kinds of this run and a determinate progress bar, as a polite live region so
 * TalkBack hears it. `MainActivity` passes null once no state is *unknown*. Draws nothing for null.
 */
@Composable
fun StrongBoxBanner(progress: ProbeProgress?, modifier: Modifier = Modifier) {
    if (progress == null) return
    val total = progress.total
    Card(
        modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.strongbox_probe_banner, (progress.done + 1).coerceAtMost(total), total))
            LinearProgressIndicator(
                progress = { if (total > 0) progress.done.toFloat() / total else 0f },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
