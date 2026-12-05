package app.keltkey.ui.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import app.keltkey.R
import app.keltkey.ui.ListText

/**
 * The logo and the app name at the top of the Welcome page, the setup step, the Info page and the
 * blocking screen (welcome-gate-info-page T11; setup-settings-info-tabs R2.1).
 */
@Composable
fun ColumnScope.AppHeader() {
    // Decorative next to the app name, so it is not announced separately (R4.4).
    Image(
        painterResource(R.drawable.ic_logo),
        contentDescription = null,
        modifier = Modifier
            .align(Alignment.CenterHorizontally)
            .size(156.dp, 96.dp),
    )
    Text(
        stringResource(R.string.app_name),
        Modifier.align(Alignment.CenterHorizontally),
        style = MaterialTheme.typography.headlineMedium,
    )
}

/**
 * The logo, the app name, the tagline and the *Why* section (`info_why_heading`, `info_why_intro`,
 * `info_why_price`), shared by the Welcome page and the Info page's KeltKey tab so the two cannot drift.
 */
@Composable
fun ColumnScope.KeltKeyIntro() {
    val productName = stringResource(R.string.product_name)
    AppHeader()
    Text(stringResource(R.string.info_tagline, productName))
    InfoHeading(stringResource(R.string.info_why_heading))
    Text(stringResource(R.string.info_why_intro, productName))
    Text(stringResource(R.string.info_why_price))
}

/** A plain heading of the Welcome and Info pages: TalkBack reads it as a heading, it does nothing on a tap. */
@Composable
fun InfoHeading(title: String, modifier: Modifier = Modifier) {
    Text(title, modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
}

/** A red card; [content] follows [heading]. */
@Composable
fun WarningCard(heading: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(heading, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

/**
 * The backup-warning paragraphs, shared by the Welcome page and the Info page's Warning section so the
 * two cannot drift (welcome-gate-info-page M19, T14): no backup, what destroys the keys, what is safe,
 * and where to go for syncing.
 */
@Composable
fun WarningParagraphs() {
    val productName = stringResource(R.string.product_name)
    Text(stringResource(R.string.welcome_no_backup, productName))
    ListText(stringResource(R.string.welcome_reset, productName))
    Text(stringResource(R.string.welcome_safe))
    Text(stringResource(R.string.welcome_sync, productName))
}

private val CheckSize = 24.dp
private val CheckGap = 12.dp

/**
 * The date the Welcome statement was confirmed on, then the confirmed statement, checkmarked, at the
 * end of the Warning section of each Info tab (store-accepted-condition-text M10, T9; setup-settings-info-tabs
 * §7); one TalkBack element read as "Confirmed on …: Accepted, …", the only place `warning_accepted` is used. [statement] is the stored text as accepted, never the current
 * resource (store-accepted-condition-text M7).
 */
@Composable
fun AcceptedStatement(statement: String, confirmedOn: String) {
    val confirmed = stringResource(R.string.welcome_confirmed_on, confirmedOn)
    val accepted = stringResource(R.string.warning_accepted)
    Column(
        Modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = "$confirmed $accepted, $statement" },
    ) {
        // Flush with the section's start edge, above the statement, which may be in another language (M10).
        Text(confirmed, fontStyle = FontStyle.Italic)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(CheckSize))
            Spacer(Modifier.width(CheckGap))
            Text(statement, Modifier.weight(1f))
        }
    }
}

/**
 * A collapsible section of the Info page (welcome-gate-info-page T9); [warning] gives the red Warning
 * variant. Its uses are the Warning section of every Info tab and, in the Legal block of the KeltKey tab,
 * *Privacy policy* and *Open-source licenses* (setup-settings-info-tabs M26, M27, §7;
 * app-privacy-policy M5). The header is one TalkBack heading with [title] and
 * its expansion state, toggled by "show" / "hide", as the trash header; no summary line. No animation.
 */
@Composable
fun InfoSection(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    warning: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val stateWords = stringResource(if (expanded) R.string.section_expanded else R.string.section_collapsed)
    val clickLabel = stringResource(if (expanded) R.string.section_hide else R.string.section_show)
    OutlinedCard(
        modifier.fillMaxWidth(),
        colors = if (warning) {
            CardDefaults.outlinedCardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            )
        } else {
            CardDefaults.outlinedCardColors()
        },
        border = if (warning) BorderStroke(1.dp, MaterialTheme.colorScheme.error) else CardDefaults.outlinedCardBorder(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(onClickLabel = clickLabel, onClick = onToggle)
                .semantics(mergeDescendants = true) { heading(); stateDescription = stateWords }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            Icon(if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null)
        }
        if (expanded) {
            Column(
                Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
        }
    }
}
