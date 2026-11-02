package net.keltsch.keltkey.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import net.keltsch.keltkey.R
import net.keltsch.keltkey.data.Acceptance

/**
 * The Info page behind "← Info" (welcome-gate-info-page M6–M10, M13–M15, M17, M19, M20): the intro,
 * the "Creating a passkey" steps, the collapsed "Creating a passkey from a computer" section, a
 * collapsible Setup section with the provider status in its header, the collapsed Attestation section,
 * the red collapsed Warning section with the confirmed statement and its date, and "Show codes" and
 * "Show passkeys" (totp-codes M36, in the order of the navigation bar).
 * Opened while KeltKey is turned off, it scrolls Setup's top to the top once; turning KeltKey on
 * scrolls it back to the top. Coexistence model: the password manager stays the Preferred service,
 * KeltKey is an Additional service. Never links to the autofill service picker.
 */
@OptIn(ExperimentalMaterial3Api::class)                                      // TopAppBar
@Composable
fun InfoScreen(
    providerState: ProviderState,
    settingsFallbackShown: Boolean,
    sendAttestation: Boolean,
    acceptance: Acceptance,
    onSendAttestationChange: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit,
    onShowCodes: () -> Unit,
    onShowPasskeys: () -> Unit,
) {
    val appName = stringResource(R.string.app_name)
    // A manual toggle counts only under the status it was made under (M10, T9): any other
    // status, also one restored after a recreation, drops it and the default applies again.
    var setupOverride by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var overrideFor by rememberSaveable { mutableStateOf(providerState) }
    if (overrideFor != providerState) {
        overrideFor = providerState
        setupOverride = null
    }
    val setupExpanded = setupOverride ?: setupExpandedByDefault(providerState)
    val scrollState = rememberScrollState()
    // Once per opening (M14, M15, T23): the status this opening last acted on, and the scroll it decided.
    var scrollHandledFor by rememberSaveable { mutableStateOf<ProviderState?>(null) }
    var pendingScroll by rememberSaveable { mutableStateOf(InfoScroll.NONE) }
    var keepSetupAtTop by rememberSaveable { mutableStateOf(false) }
    if (scrollHandledFor != providerState) {
        val target = infoScrollTarget(scrollHandledFor, providerState)
        scrollHandledFor = providerState
        if (target != InfoScroll.NONE) {
            pendingScroll = target
            keepSetupAtTop = target == InfoScroll.SETUP
        }
    }
    // Layout values, re-measured after every layout; never saved (T24).
    var setupY by remember { mutableIntStateOf(-1) }
    var lastBottom by remember { mutableIntStateOf(-1) }
    val density = LocalDensity.current
    val padPx = with(density) { 20.dp.roundToPx() }
    val setupExpandedNow by rememberUpdatedState(setupExpanded)
    val fillPx =
        if (keepSetupAtTop && setupExpanded && setupY >= 0 && lastBottom >= 0 && scrollState.viewportSize > 0) {
            bottomFill(scrollState.viewportSize, setupY, lastBottom, padPx)
        } else 0
    // The whole bottom padding in one px → dp conversion, so roundToPx() gives exactly padPx + fillPx (T25).
    val bottomPadding = if (fillPx > 0) with(density) { (padPx + fillPx).toDp() } else 20.dp
    LaunchedEffect(pendingScroll) {
        val target = pendingScroll
        if (target == InfoScroll.NONE) return@LaunchedEffect
        try {
            when (target) {
                InfoScroll.SETUP -> {
                    // Wait for a layout that has placed Setup and can scroll that far (T24, T25); give up if the
                    // user collapses Setup or scrolls first (R5.12).
                    val offset = snapshotFlow {
                        val y = setupY
                        when {
                            !setupExpandedNow || scrollState.isScrollInProgress -> -1
                            y >= 0 && scrollState.viewportSize > 0 && scrollState.maxValue >= setupScrollOffset(padPx, y) ->
                                setupScrollOffset(padPx, y)
                            else -> null
                        }
                    }.filterNotNull().first()
                    if (offset >= 0) scrollState.animateScrollTo(offset) else keepSetupAtTop = false   // abandoned: no fill either
                }
                InfoScroll.TOP -> scrollState.animateScrollTo(0)
                InfoScroll.NONE -> Unit
            }
        } finally {
            if (pendingScroll == target) pendingScroll = InfoScroll.NONE   // a newer decision stays pending
        }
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
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
                .padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AppIntro()

            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.onboarding_create_heading),
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(stringResource(R.string.onboarding_create, appName))
                Text(stringResource(R.string.onboarding_create_try))      // plain text, not a link (M8)
            }

            var computerExpanded by rememberSaveable { mutableStateOf(false) }
            InfoSection(
                stringResource(R.string.info_computer_heading),
                stringResource(R.string.info_computer_summary),
                computerExpanded,
                { computerExpanded = !computerExpanded },
            ) {
                Text(stringResource(R.string.info_computer_steps, appName))
            }

            InfoSection(
                stringResource(R.string.onboarding_setup_heading),
                when (providerState) {
                    ProviderState.Enabled -> stringResource(R.string.status_enabled, appName)
                    ProviderState.Disabled -> stringResource(R.string.status_disabled, appName)
                    // NoCredentialManager never reaches the Info page (shownScreen, T6); grouped to keep the when total.
                    ProviderState.Unknown, ProviderState.NoCredentialManager -> stringResource(R.string.status_unknown)
                },
                setupExpanded,
                { setupOverride = !setupExpanded },
                modifier = Modifier.onPlaced { setupY = it.positionInParent().y.roundToInt() },
            ) {
                Text(stringResource(R.string.onboarding_setup_steps, appName))
                Button(onClick = onOpenSettings) { Text(stringResource(R.string.open_passkey_settings)) }
                if (settingsFallbackShown) Text(stringResource(R.string.settings_fallback))
                Text(stringResource(R.string.onboarding_service_limit))
                Text(stringResource(R.string.onboarding_not_preferred, appName))
            }

            var attestationExpanded by rememberSaveable { mutableStateOf(false) }
            InfoSection(
                stringResource(R.string.attestation_heading),
                stringResource(if (sendAttestation) R.string.attestation_on else R.string.attestation_off),
                attestationExpanded,
                { attestationExpanded = !attestationExpanded },
            ) {
                Text(stringResource(R.string.attestation_explanation, appName))
                Text(stringResource(R.string.attestation_explanation_turn_off, appName))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = sendAttestation,
                            role = Role.Switch,
                            onValueChange = onSendAttestationChange,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // The whole row is the control, so the Switch itself must not be separately clickable.
                    Text(stringResource(R.string.attestation_toggle), Modifier.weight(1f))
                    Switch(checked = sendAttestation, onCheckedChange = null)
                }
            }

            var warningExpanded by rememberSaveable { mutableStateOf(false) }
            InfoSection(
                stringResource(R.string.warning_heading),
                stringResource(R.string.warning_accepted),
                warningExpanded,
                { warningExpanded = !warningExpanded },
                warning = true,
            ) {
                WarningParagraphs()
                AcceptedStatement(
                    acceptance.acceptedText,
                    acceptanceDate(acceptance.acceptedAt, ZoneId.systemDefault(), LocalConfiguration.current.locales[0]),
                )
            }

            OutlinedButton(onClick = onShowCodes, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.show_codes))
            }
            OutlinedButton(
                onClick = onShowPasskeys,
                modifier = Modifier
                    .fillMaxWidth()
                    .onPlaced { lastBottom = (it.positionInParent().y + it.size.height).roundToInt() },
            ) {
                Text(stringResource(R.string.show_passkeys))
            }
        }
    }
}
