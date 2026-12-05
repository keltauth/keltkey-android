package app.keltkey.ui.credentials

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.keltkey.ui.ListText

/**
 * How to recover an entry whose key is gone (setup-settings-info-tabs M35, T23): a neutral information box
 * in the copies box's card style, always open, with a heading and one text per paragraph; numbered steps have a
 * hanging indent ([ListText]).
 */
@Composable
fun RecoveryBox(heading: String, paragraphs: List<String>) {
    val colors = MaterialTheme.colorScheme
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = colors.secondaryContainer, contentColor = colors.onSecondaryContainer),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
            // The copies box's header as a plain heading: no chevron, no click action, no state.
            RecentlyDeletedHeader(heading, expanded = true, toggles = false, onToggle = {})
            Column(
                Modifier.padding(start = 4.dp, end = 4.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                paragraphs.forEach { ListText(it, style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}
