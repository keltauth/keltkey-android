package app.keltkey.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.keltkey.BuildConfig
import app.keltkey.R
import app.keltkey.data.Acceptance
import app.keltkey.verification.PolicyAccess

/**
 * The Info page behind "← Info": help only, with the top tabs *KeltKey*, *Passkeys* and *Codes*, in this
 * order (setup-settings-info-tabs M10, T4, T7, §7); (i) always opens *KeltKey*. Every tab shows the logo
 * and the app name inside its scrolling content, its intro (M11), then the collapsed red Warning section
 * with the confirmed statement and its date (welcome-gate-info-page M19), then the rest of its content.
 * The KeltKey tab's intro is the tagline and the *Why* section, as on the Welcome page. After the Warning
 * section come the plain heading *How* (`info_how_intro`, `info_how_points`; not on the Welcome page), then
 * the plain headings *Passkeys* and *Codes*, each with how those keys are kept and a link to
 * its Info tab; both are shown also while TOTP codes are off (M17); then the build line (signed-build-policy M18, M19;
 * fork-ready-builds M13), with the key hash [buildLineKey] when it is not null (post-build-signing M9);
 * then the Legal block: the plain heading *Legal*, the copyright line, the collapsed *Privacy policy* section, whose
 * *Show German version* shows the German policy on its own screen in place of this one, and the collapsed
 * *Open-source licenses* section (M27, T19; app-privacy-policy M5, M9). The *Privacy policy* section and the German
 * screen show [policyAccess]: the policy, or only the stub in a build not signed with a listed certificate
 * (signed-build-policy M3, M5, T8). The Passkeys tab: the plain heading blocks *Creating a passkey
 * on this phone* (steps and the webauthn.io tip) and *Creating a passkey from a computer* (M26). The Codes
 * tab: its intro's "Settings" is a link that shows the Settings tab through [onOpenSettings] (M34, T22), then
 * *Adding a code*. There are no *Show* buttons. Each tab keeps its own scroll position and expansion states; the page
 * scrolls on its own only when the policy's *Version* link is tapped, to the block *Version* (release-without-logging
 * M19). The *Version* block's log line comes from `BuildConfig.LOGGING` and [logProbe] (release-without-logging M9,
 * M18). The top bar shows the Info icon before the title (M20).
 */
@OptIn(ExperimentalMaterial3Api::class)                                      // TopAppBar, PrimaryTabRow
@Composable
fun InfoScreen(
    tab: InfoTab,
    onTabChange: (InfoTab) -> Unit,
    acceptance: Acceptance,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    policyAccess: PolicyAccess,
    buildLineKey: String?,
    logProbe: Int,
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
    var privacyExpanded by rememberSaveable { mutableStateOf(false) }
    var germanShown by rememberSaveable { mutableStateOf(false) }
    var codesWarningExpanded by rememberSaveable { mutableStateOf(false) }
    // The policy's Version link scrolls to the block Version and focuses its heading (release-without-logging M19, T14).
    val versionView = remember { BringIntoViewRequester() }
    val versionFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    // Read once per visit of the Info page, off the main thread; a failure shows only the KeltKey line (T19).
    val resources = LocalResources.current
    val licenses by produceState<LicensesState>(LicensesState.Loading) {
        value = withContext(Dispatchers.IO) { loadLicenses(resources) }
    }
    // The German policy is a state of this screen, so every scroll position and expansion above survives it
    // (app-privacy-policy T9, §3.5). Composed after MainActivity's handler, so back closes it first.
    BackHandler(enabled = germanShown) { germanShown = false }
    if (germanShown) {
        GermanPrivacyScreen(policyAccess, onBack = { germanShown = false })
        return
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    // The Info button's icon before the title, decorative (release-without-logging M20).
                    val title = stringResource(R.string.info_title)
                    Text(
                        buildAnnotatedString {
                            appendInlineContent(INFO_ICON_ID, INFO_ICON_ALT)
                            append(" ")
                            append(title)
                        },
                        inlineContent = INFO_ICON_CONTENT,
                    )
                },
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
                    KeltKeyIntro()
                    WarningSection(acceptance, keltKeyWarningExpanded) { keltKeyWarningExpanded = !keltKeyWarningExpanded }
                    // How KeltKey protects the keys: on this tab only, not on the Welcome page.
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        InfoHeading(stringResource(R.string.info_how_heading))
                        Text(stringResource(R.string.info_how_intro, productName))
                        Text(stringResource(R.string.info_how_points))
                    }
                    // Both sections stay while TOTP codes are off, because the Codes tab stays (M10, M17). The
                    // headings are plain; the link at the end of each text opens that Info tab.
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        InfoHeading(stringResource(R.string.nav_passkeys))
                        LinkedText(R.string.info_keltkey_passkeys, stringResource(R.string.nav_passkeys)) {
                            onTabChange(InfoTab.PASSKEYS)
                        }
                    }
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        InfoHeading(stringResource(R.string.nav_codes))
                        LinkedText(R.string.info_keltkey_codes, stringResource(R.string.nav_codes)) {
                            onTabChange(InfoTab.CODES)
                        }
                    }
                    Column(
                        Modifier.fillMaxWidth().bringIntoViewRequester(versionView),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        InfoHeading(
                            stringResource(R.string.info_version_heading),
                            Modifier.focusRequester(versionFocus).focusable(),
                        )
                        // The build line (signed-build-policy M18, M19; fork-ready-builds M13), inside the block
                        // *Version* (release-without-logging M9): the origin with the commit hash (‹chash7›), then, in
                        // a build that shows the stub, the key hash (‹khash7›) of the certificate that signed it
                        // (post-build-signing M9).
                        val origin = BuildConfig.BUILD_ID.ifEmpty { stringResource(R.string.info_build_local) }
                        val build = buildLineKey?.let { stringResource(R.string.info_build_key, origin, it) } ?: origin
                        Text(
                            stringResource(R.string.info_build, build),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        // The log line (release-without-logging M9, M18): both cases named explicitly.
                        Text(
                            stringResource(
                                R.string.info_log,
                                stringResource(
                                    if (BuildConfig.LOGGING || logProbe > 0) R.string.info_log_diagnostic else R.string.info_log_none,
                                ),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    // The Legal block, the end of the tab (app-privacy-policy M5).
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        InfoHeading(stringResource(R.string.info_legal_heading))
                        Text(
                            stringResource(
                                R.string.license_entry,
                                stringResource(R.string.copyright_holder),
                                stringResource(R.string.mit_license),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        InfoSection(
                            stringResource(R.string.info_privacy_heading),
                            privacyExpanded,
                            { privacyExpanded = !privacyExpanded },
                        ) {
                            // The policy's quoted Version jumps to the block and gives its heading focus, so TalkBack
                            // follows (M19, T14); the section stays expanded.
                            PrivacyPolicyBody(
                                policyAccess,
                                onShowGerman = { germanShown = true },
                                onShowVersion = {
                                    scope.launch {
                                        versionView.bringIntoView()
                                        versionFocus.requestFocus()
                                    }
                                },
                            )
                        }
                        InfoSection(
                            stringResource(R.string.info_licenses_heading),
                            licensesExpanded,
                            { licensesExpanded = !licensesExpanded },
                        ) {
                            LicensesContent(licenses)
                        }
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
                    LinkedText(R.string.info_codes_intro, stringResource(R.string.info_codes_settings_link), productName) {
                        onOpenSettings()
                    }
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

/** Stands in for the link text while a text is split; a private-use character no translation contains (T22). */
private const val LINK_MARKER = "\uE000"

/**
 * The string [textRes] with [linkText] as a link that runs [onClick]: the Codes tab's intro links to the
 * Settings tab (setup-settings-info-tabs M34, T22, §7.2), the KeltKey tab's *Passkeys* and *Codes* texts
 * to those Info tabs. The link fills the last placeholder; [productName], if given, fills the first.
 * Without exactly one place for the link, plain text.
 */
@Composable
private fun LinkedText(textRes: Int, linkText: String, productName: String? = null, onClick: () -> Unit) {
    val parts = splitAtMarker(stringResource(textRes, *listOfNotNull(productName, LINK_MARKER).toTypedArray()), LINK_MARKER)
    if (parts == null) {
        Text(stringResource(textRes, *listOfNotNull(productName, linkText).toTypedArray()))
        return
    }
    val linkStyles = TextLinkStyles(SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline))
    val text = buildAnnotatedString {
        append(parts.first)
        withLink(LinkAnnotation.Clickable(tag = "link", styles = linkStyles) { onClick() }) {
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
