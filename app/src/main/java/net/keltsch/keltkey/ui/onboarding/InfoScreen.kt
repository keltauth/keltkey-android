package net.keltsch.keltkey.ui.onboarding

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.ZoneId
import net.keltsch.keltkey.R
import net.keltsch.keltkey.data.Acceptance

/**
 * The Info page behind "← Info": help only, with the top tabs *Passkeys* and *Codes*, in this order
 * (setup-settings-info-tabs M10, T4, T7, §7). Each tab starts with the logo and the app name inside its
 * scrolling content. The Passkeys tab: its intro (M11), the "Creating a passkey" steps and the collapsed
 * "Creating a passkey from a computer" section. The Codes tab: its intro (M11) and *Adding a code*. Both
 * tabs end with the red collapsed Warning section with the confirmed statement and its date
 * (welcome-gate-info-page M19), then *Show passkeys* and, while [showCodesButton] (TOTP codes on, M17),
 * *Show codes*. Each tab keeps its own scroll position and expansion states; the page never scrolls
 * on its own.
 */
@OptIn(ExperimentalMaterial3Api::class)                                      // TopAppBar, PrimaryTabRow
@Composable
fun InfoScreen(
    tab: InfoTab,
    onTabChange: (InfoTab) -> Unit,
    acceptance: Acceptance,
    showCodesButton: Boolean,
    onBack: () -> Unit,
    onShowPasskeys: () -> Unit,
    onShowCodes: () -> Unit,
) {
    // onboarding_create and info_computer_steps quote Android's lists, so they take app_name; the rest takes product_name (setup-settings-info-tabs §8.1).
    val appName = stringResource(R.string.app_name)
    val productName = stringResource(R.string.product_name)
    // Per tab and above the tab switch, so switching tabs keeps each position and expansion (§7).
    val passkeysScroll = rememberScrollState()
    val codesScroll = rememberScrollState()
    var passkeysWarningExpanded by rememberSaveable { mutableStateOf(false) }
    var computerExpanded by rememberSaveable { mutableStateOf(false) }
    var codesWarningExpanded by rememberSaveable { mutableStateOf(false) }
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
                InfoTab.PASSKEYS -> InfoTabColumn(passkeysScroll) {
                    AppHeader()
                    Text(stringResource(R.string.info_passkeys_intro, productName))
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            stringResource(R.string.onboarding_create_heading),
                            Modifier.semantics { heading() },
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(stringResource(R.string.onboarding_create, appName))
                        Text(stringResource(R.string.onboarding_create_try))      // plain text, not a link (welcome-gate-info-page M8)
                    }
                    InfoSection(
                        stringResource(R.string.info_computer_heading),
                        stringResource(R.string.info_computer_summary),
                        computerExpanded,
                        { computerExpanded = !computerExpanded },
                    ) {
                        Text(stringResource(R.string.info_computer_steps, appName))
                    }
                    WarningSection(acceptance, passkeysWarningExpanded) { passkeysWarningExpanded = !passkeysWarningExpanded }
                    ShowButtons(onShowPasskeys, onShowCodes, showCodesButton)
                }
                InfoTab.CODES -> InfoTabColumn(codesScroll) {
                    AppHeader()
                    Text(stringResource(R.string.info_codes_intro, productName))
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            stringResource(R.string.info_codes_add_heading),
                            Modifier.semantics { heading() },
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(stringResource(R.string.info_codes_add, productName))
                    }
                    WarningSection(acceptance, codesWarningExpanded) { codesWarningExpanded = !codesWarningExpanded }
                    ShowButtons(onShowPasskeys, onShowCodes, showCodesButton)
                }
            }
        }
    }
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

/** The red collapsed Warning section with the confirmed statement and its date, at the end of both tabs (setup-settings-info-tabs M10). */
@Composable
private fun WarningSection(acceptance: Acceptance, expanded: Boolean, onToggle: () -> Unit) {
    InfoSection(
        stringResource(R.string.warning_heading),
        stringResource(R.string.warning_accepted),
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

/** "Show passkeys" then, while [showCodesButton], "Show codes", in the order of the tabs (setup-settings-info-tabs M10). */
@Composable
private fun ShowButtons(onShowPasskeys: () -> Unit, onShowCodes: () -> Unit, showCodesButton: Boolean) {
    OutlinedButton(onClick = onShowPasskeys, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.show_passkeys))
    }
    if (showCodesButton) {
        OutlinedButton(onClick = onShowCodes, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.show_codes))
        }
    }
}
