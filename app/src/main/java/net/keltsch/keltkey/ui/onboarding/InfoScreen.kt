package net.keltsch.keltkey.ui.onboarding

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.keltsch.keltkey.R
import net.keltsch.keltkey.data.Acceptance

/**
 * The Info page behind "← Info": help only, with the top tabs *KeltKey*, *Passkeys* and *Codes*, in this
 * order (setup-settings-info-tabs M10, T4, T7, §7); (i) always opens *KeltKey*. Every tab shows the logo
 * and the app name inside its scrolling content, its intro (M11), then the collapsed red Warning section
 * with the confirmed statement and its date (welcome-gate-info-page M19), then the rest of its content.
 * The KeltKey tab: the headings *Passkeys* and *Codes*, each opening its Info tab, with how those keys are
 * kept; both are shown also while TOTP codes are off (M17); then the copyright line and the collapsed
 * *Open-source licenses* section (M27, T19). The Passkeys tab: the plain heading blocks *Creating a passkey
 * on this phone* (steps and the webauthn.io tip) and *Creating a passkey from a computer* (M26). The Codes
 * tab: its intro's "Settings" is a link that shows the Settings tab through [onOpenSettings] (M34, T22), then
 * *Adding a code*. There are no *Show* buttons. Each tab keeps its own scroll position and expansion states; the page
 * never scrolls on its own.
 */
@OptIn(ExperimentalMaterial3Api::class)                                      // TopAppBar, PrimaryTabRow
@Composable
fun InfoScreen(
    tab: InfoTab,
    onTabChange: (InfoTab) -> Unit,
    acceptance: Acceptance,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    // onboarding_create and info_computer_steps quote Android's lists, so they take app_name; the rest takes product_name (setup-settings-info-tabs §8.1).
    val appName = stringResource(R.string.app_name)
    val productName = stringResource(R.string.product_name)
    // Per tab and above the tab switch, so switching tabs keeps each position and expansion (§7).
    val keltKeyScroll = rememberScrollState()
    val passkeysScroll = rememberScrollState()
    val codesScroll = rememberScrollState()
    var keltKeyWarningExpanded by rememberSaveable { mutableStateOf(false) }
    var passkeysWarningExpanded by rememberSaveable { mutableStateOf(false) }
    var licensesExpanded by rememberSaveable { mutableStateOf(false) }
    var codesWarningExpanded by rememberSaveable { mutableStateOf(false) }
    // Read once per visit of the Info page, off the main thread; a failure shows only the KeltKey line (T19).
    val resources = LocalResources.current
    val licenses by produceState<LicensesState>(LicensesState.Loading) {
        value = withContext(Dispatchers.IO) { loadLicenses(resources) }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.info_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            PrimaryTabRow(selectedTabIndex = tab.ordinal) {
                Tab(
                    selected = tab == InfoTab.KELTKEY,
                    onClick = { onTabChange(InfoTab.KELTKEY) },
                    text = { Text(productName) },
                )
                Tab(
                    selected = tab == InfoTab.PASSKEYS,
                    onClick = { onTabChange(InfoTab.PASSKEYS) },
                    text = { Text(stringResource(R.string.nav_passkeys)) },
                )
                Tab(
                    selected = tab == InfoTab.CODES,
                    onClick = { onTabChange(InfoTab.CODES) },
                    text = { Text(stringResource(R.string.nav_codes)) },
                )
            }
            when (tab) {
                InfoTab.KELTKEY -> InfoTabColumn(keltKeyScroll) {
                    AppHeader()
                    Text(stringResource(R.string.info_keltkey_intro, productName))
                    WarningSection(acceptance, keltKeyWarningExpanded) { keltKeyWarningExpanded = !keltKeyWarningExpanded }
                    // Both headings stay while TOTP codes are off, because the Codes tab stays (M10, M17).
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TabLinkHeading(stringResource(R.string.nav_passkeys)) { onTabChange(InfoTab.PASSKEYS) }
                        Text(stringResource(R.string.info_keltkey_passkeys))
                    }
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TabLinkHeading(stringResource(R.string.nav_codes)) { onTabChange(InfoTab.CODES) }
                        Text(stringResource(R.string.info_keltkey_codes))
                    }
                    // Copyright and open-source licenses, the last two items of the tab (M27).
                    Text(
                        stringResource(
                            R.string.license_entry,
                            stringResource(R.string.copyright_holder),
                            stringResource(R.string.mit_license),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    InfoSection(
                        stringResource(R.string.info_licenses_heading),
                        licensesExpanded,
                        { licensesExpanded = !licensesExpanded },
                    ) {
                        LicensesContent(licenses)
                    }
                }
                InfoTab.PASSKEYS -> InfoTabColumn(passkeysScroll) {
                    AppHeader()
                    Text(stringResource(R.string.info_passkeys_intro, productName))
                    WarningSection(acceptance, passkeysWarningExpanded) { passkeysWarningExpanded = !passkeysWarningExpanded }
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            stringResource(R.string.onboarding_create_heading),
                            Modifier.semantics { heading() },
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(stringResource(R.string.onboarding_create, appName))
                        Text(stringResource(R.string.onboarding_create_try))      // plain text, not a link (welcome-gate-info-page M8)
                    }
                    // A plain heading block like the one above: no card, no chevron, no state (M26).
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            stringResource(R.string.info_computer_heading),
                            Modifier.semantics { heading() },
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(stringResource(R.string.info_computer_steps, appName))
                    }
                }
                InfoTab.CODES -> InfoTabColumn(codesScroll) {
                    AppHeader()
                    CodesIntro(productName, onOpenSettings)
                    WarningSection(acceptance, codesWarningExpanded) { codesWarningExpanded = !codesWarningExpanded }
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            stringResource(R.string.info_codes_add_heading),
                            Modifier.semantics { heading() },
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(stringResource(R.string.info_codes_add, productName))
                    }
                }
            }
        }
    }
}

/** Stands in for the link text while the Codes intro is split; a private-use character no translation contains (T22). */
private const val LINK_MARKER = "\uE000"

/**
 * The Codes tab's intro with `info_codes_settings_link` as a link that shows the Settings tab
 * (setup-settings-info-tabs M34, T22, §7.2). Without exactly one placeholder for the link, plain text.
 */
@Composable
private fun CodesIntro(productName: String, onOpenSettings: () -> Unit) {
    val linkText = stringResource(R.string.info_codes_settings_link)
    val parts = splitAtMarker(stringResource(R.string.info_codes_intro, productName, LINK_MARKER), LINK_MARKER)
    if (parts == null) {
        Text(stringResource(R.string.info_codes_intro, productName, linkText))
        return
    }
    val linkStyles = TextLinkStyles(SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline))
    val text = buildAnnotatedString {
        append(parts.first)
        withLink(LinkAnnotation.Clickable(tag = "settings", styles = linkStyles) { onOpenSettings() }) {
            append(linkText)
        }
        append(parts.second)
    }
    Text(text)
}

/** One tab's scrolling content, with its own [scroll] state. */
@Composable
private fun InfoTabColumn(scroll: ScrollState, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content,
    )
}

/**
 * The red collapsed Warning section with the confirmed statement and its date, directly below the intro
 * of every Info tab (setup-settings-info-tabs M10); its header shows only the heading (§7).
 */
@Composable
private fun WarningSection(acceptance: Acceptance, expanded: Boolean, onToggle: () -> Unit) {
    InfoSection(
        stringResource(R.string.warning_heading),
        expanded,
        onToggle,
        warning = true,
    ) {
        WarningParagraphs()
        AcceptedStatement(
            acceptance.acceptedText,
            acceptanceDate(acceptance.acceptedAt, ZoneId.systemDefault(), LocalConfiguration.current.locales[0]),
        )
    }
}

/** A heading on the KeltKey tab that switches to the Info tab it names (setup-settings-info-tabs M10). */
@Composable
private fun TabLinkHeading(title: String, onClick: () -> Unit) {
    val openTab = stringResource(R.string.info_open_tab)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClickLabel = openTab, onClick = onClick)
            .semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    }
}
