package app.keltkey.ui

import android.Manifest
import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.credentials.CredentialManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import app.keltkey.AppContainer
import app.keltkey.KeltKeyApplication
import app.keltkey.R
import app.keltkey.appContainer
import app.keltkey.authenticator.AuthenticatorException
import app.keltkey.authenticator.AuthenticatorException.Reason
import app.keltkey.data.Acceptance
import app.keltkey.data.CredentialEntity
import app.keltkey.data.FOREGROUND_TICK_MILLIS
import app.keltkey.data.StartView
import app.keltkey.data.TotpChannel
import app.keltkey.data.TotpEntity
import app.keltkey.data.displayUser
import app.keltkey.keystore.StrongBoxState
import app.keltkey.keystore.TeeGateState
import app.keltkey.provider.AppCheckNotifier
import app.keltkey.provider.BiometricAuth
import app.keltkey.provider.KeltKeyCredentialProviderService
import app.keltkey.provider.ProviderErrors
import app.keltkey.totp.TotpKeyException
import app.keltkey.ui.codes.AddCodeViewModel
import app.keltkey.ui.codes.CameraPermission
import app.keltkey.ui.codes.CodeItem
import app.keltkey.ui.codes.CodesRoute
import app.keltkey.ui.codes.IconOffer
import app.keltkey.ui.codes.OpenRow
import app.keltkey.ui.codes.SavedJump
import app.keltkey.ui.codes.SavedRow
import app.keltkey.ui.codes.CodesViewModel
import app.keltkey.ui.codes.TapResult
import app.keltkey.ui.codes.cameraPermission
import app.keltkey.ui.codes.pendingName
import app.keltkey.ui.codes.savedRowPlace
import app.keltkey.ui.codes.spokenDigits
import app.keltkey.ui.credentials.CredentialItem
import app.keltkey.ui.credentials.CredentialListViewModel
import app.keltkey.ui.credentials.CredentialsRoute
import app.keltkey.ui.credentials.PasskeyAction
import app.keltkey.ui.credentials.PasskeyIconOfferDialog
import app.keltkey.ui.appcheck.AppCheckDialog
import app.keltkey.ui.appcheck.AppCheckViewModel
import app.keltkey.ui.credentials.PasskeyIconOfferViewModel
import app.keltkey.ui.credentials.missingCount
import app.keltkey.ui.credentials.ProviderOffCard
import app.keltkey.ui.credentials.PromptOutcome
import app.keltkey.ui.credentials.requiresBiometric
import app.keltkey.ui.onboarding.AppScreen
import app.keltkey.ui.onboarding.Gates
import app.keltkey.ui.onboarding.InfoScreen
import app.keltkey.ui.onboarding.InfoTab
import app.keltkey.ui.onboarding.InsecureNoticeScreen
import app.keltkey.ui.onboarding.MainView
import app.keltkey.ui.onboarding.NoCredentialManagerScreen
import app.keltkey.ui.onboarding.NotificationsAction
import app.keltkey.ui.onboarding.NotificationsStepScreen
import app.keltkey.ui.onboarding.ProviderState
import app.keltkey.ui.onboarding.ScreenLockScreen
import app.keltkey.ui.onboarding.SetupScreen
import app.keltkey.ui.onboarding.TeeGateScreen
import app.keltkey.ui.onboarding.WelcomeScreen
import app.keltkey.ui.onboarding.afterGates
import app.keltkey.ui.onboarding.backTarget
import app.keltkey.ui.onboarding.gateScreen
import app.keltkey.ui.onboarding.isGate
import app.keltkey.ui.onboarding.navigationViews
import app.keltkey.ui.onboarding.notificationsAction
import app.keltkey.ui.onboarding.notificationsStepPending
import app.keltkey.ui.onboarding.secureWindow
import app.keltkey.ui.onboarding.showOffBadge
import app.keltkey.ui.onboarding.showOffCard
import app.keltkey.ui.onboarding.showSettingsBadge
import app.keltkey.ui.onboarding.shownScreen
import app.keltkey.ui.onboarding.shownView
import app.keltkey.ui.onboarding.startScreen
import app.keltkey.ui.onboarding.startView
import app.keltkey.ui.settings.SettingsScreen
import app.keltkey.ui.theme.KeltKeyTheme

/**
 * Launcher and provider settings activity: the gates in the order TEE gate (tee-hardware-gate M4), blocking
 * screen for phones without a Credential Manager, screen lock, Welcome, setup step (setup-settings-info-tabs M2, T2), then the
 * one-time notifications step (app-check-on-use T11), then the main screen with its Passkeys, Codes and Settings tabs
 * and their bottom navigation bar, opened on the start view (M6, M7, M19, T3; totp-codes T14), the Info page, and the
 * Check dialog of KeltKey's notification (app-check-on-use T10).
 */
class MainActivity : FragmentActivity() {
    private var acceptance by mutableStateOf<Acceptance?>(null)
    private lateinit var secureWindow: SecureWindow
    private var promptSecure by mutableStateOf(false)      // a code prompt is open (secure-window-on-leave T3)
    private var providerState by mutableStateOf(ProviderState.Disabled)

    /** Whether setup was done (setup-settings-info-tabs T1): read in [onCreate] and [onResume], set by [noteSetup] and the setup step's Continue. */
    private var setupDone by mutableStateOf(false)
    private var settingsFallbackShown by mutableStateOf(false)
    private var sendAttestation by mutableStateOf(false)

    /** *Confirm before downloading a site icon* (network-on-request M3): read in [onCreate], written by [updateConfirmIconTapDownloads]. */
    private var confirmIconTapDownloads by mutableStateOf(true)

    /**
     * Whether KeltKey may show notifications (app-check-on-use M7, T11): read in [onCreate], [onResume] (a return
     * from the system settings) and when the permission result arrives.
     */
    private var notificationsOn by mutableStateOf(false)

    /** Whether the notifications step was answered (app-check-on-use T11): read in [onCreate] and [onResume]. */
    private var notificationsPrompted by mutableStateOf(false)

    /**
     * The one request for `POST_NOTIFICATIONS`, shared by the notifications step and *Turn on notifications*
     * (app-check-on-use T11). The step stays on screen until the result arrives.
     */
    private val notificationsRequest = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsPrompted = appContainer.settings.notificationsPrompted
        notificationsOn = appContainer.appCheckNotifier.isOn()
        if (!granted) Log.i(TAG, "MainActivity: notification permission denied")
    }

    /** Whether the phone has a screen lock (setup-settings-info-tabs M3, §3.1): read in [onCreate], [onResume] and [handleIncoming]. */
    private var deviceSecure by mutableStateOf(true)

    /** Whether any passkey or TOTP code entry is stored, read while [deviceSecure] is false (setup-settings-info-tabs M3, T10). */
    private var entriesExist by mutableStateOf(false)

    /** Whether TOTP codes are turned on (setup-settings-info-tabs M17, T11): read in [onCreate], changed only by the Settings tab. */
    private var totpEnabled by mutableStateOf(true)

    /** The chosen start view (setup-settings-info-tabs M19, T11): read in [onCreate], changed only by the Settings tab. */
    private var startViewChoice by mutableStateOf(StartView.PASSKEYS)

    /** The TEE gate (tee-hardware-gate T8): read in [onCreate], then kept current by the gate's flow. */
    private var teeState by mutableStateOf(TeeGateState.TESTING)

    /** The insecure notice (insecure-build T7): read in [onCreate], then kept current by the container's flow. */
    private var insecureNotice by mutableStateOf(false)

    /** What the gates depend on (setup-settings-info-tabs M2, T2; tee-hardware-gate T8; insecure-build T7). */
    private val gates: Gates
        get() = Gates(deviceSecure, acceptance != null, providerState, setupDone, teeState, insecureNotice)

    /** The foreground loop's wall-clock tick (passkey-trash T5). */
    private var now by mutableLongStateOf(System.currentTimeMillis())
    private var confirming: Job? = null

    /**
     * Whether the window has focus: KeltKey can read the clip description, and so clear its own clip,
     * only then (totp-codes T17, §9). Set in [onWindowFocusChanged] before it calls `tryClear`.
     */
    private var windowFocused by mutableStateOf(false)

    /**
     * Whether TalkBack's touch exploration is on (strongbox-self-test T19): read in [onCreate] and kept
     * current by [touchExplorationListener] until [onDestroy]. The countdown tones play only with it, and
     * only with it KeltKey moves TalkBack's focus early to the row or the code card after a prompt or a
     * save, and announces the code when that move did not land (talkback-focus-after-prompt M3, M4, M5, M14, M17, §4.1, §4.3).
     */
    private var touchExploration by mutableStateOf(false)
    private val touchExplorationListener = AccessibilityManager.TouchExplorationStateChangeListener { touchExploration = it }

    /**
     * TalkBack's focus moves, for the early move's diagnostics ([AccessibilityFocusMoves.lastMoveAt]), and
     * every content change Compose sends, for the timing function of the early move ([onComposeContentChanged],
     * talkback-focus-after-prompt M17, T7, §4.1, §4.2).
     */
    private val focusMoves = AccessibilityFocusMoves(onContentChanged = ::onComposeContentChanged)

    /** The Compose view of the activity's window, for the TalkBack focus move (talkback-focus-after-prompt M14, §5). */
    private var composeRoot: View? = null

    /**
     * Completed with the time of [onWindowFocusChanged]`(true)`, with null by [cancelFocusMoves] or a newer move;
     * null while none waits (talkback-focus-after-prompt T6, §4.1).
     */
    private var windowFocusBack: CompletableDeferred<Long?>? = null

    /**
     * Completed with the time of the first content change Compose sends while armed, with null by
     * [cancelFocusMoves] or a newer move; null while none waits (talkback-focus-after-prompt T7, §4.1).
     */
    private var contentUpdate: CompletableDeferred<Long?>? = null

    /** False until the frame that composes the change has ended: content changes before that do not count (talkback-focus-after-prompt T7, §4.2). */
    private var contentUpdateArmed = false

    private val mainHandler = Handler(Looper.getMainLooper())

    /** The pending wait of [awaitSavedList], or null (talkback-focus-after-prompt M15, §6.3). */
    private var savedRowStop: CompletableDeferred<Unit>? = null

    /** The Codes list's search text, for the check after a save; set in setContent, "" outside it (talkback-focus-after-prompt §6.3). */
    private var codesQueryNow: () -> String = { "" }

    /** Empties the Codes list's search text (saved-code-in-view M2); set in setContent, a no-op outside it. */
    private var codesQueryClear: () -> Unit = {}

    /** `CodesRoute`'s jump check for a saved row while it is composed, else null (saved-code-in-view T1). */
    private var savedRowJump: ((String) -> SavedJump)? = null

    /** Counts saves and [cancelFocusMoves]; a save whose count is no longer current is dropped after its frame wait (saved-code-in-view M7). */
    private var savedRowRun = 0

    /**
     * The camera permission as the camera screen sees it (totp-codes T21): computed at each "+" and
     * *Use camera instead*, in [onResume] (a return from the settings) and when a request's result
     * arrives, so the camera screen never waits for an `onResume` after the dialog.
     */
    private var camera by mutableStateOf(CameraPermission.NOT_GRANTED)

    /** Activity-scoped (totp-codes §11.1), so prompts and lifecycle callbacks reach the instance the composition reads. */
    private val codesVm: CodesViewModel by viewModels {
        viewModelFactory {
            initializer {
                CodesViewModel(
                    appContainer.totpRepository,
                    appContainer.totpKeyStore,
                    appContainer.faviconService,
                    confirmIconTaps = { appContainer.settings.confirmIconTapDownloads },
                )
            }
        }
    }

    /** The icon Snackbar and the list of missing site icons (network-on-request M2, T2): activity-scoped, so a rotation keeps them. */
    private val iconOfferVm: PasskeyIconOfferViewModel by viewModels {
        viewModelFactory {
            initializer {
                val container = appContainer
                PasskeyIconOfferViewModel(container.repository, container.keyStore, container.settings, container.faviconService)
            }
        }
    }

    /** The Check dialog (app-check-on-use T10): activity-scoped, so a rotation keeps it and [handleIncoming] reaches it. */
    private val appCheckVm: AppCheckViewModel by viewModels {
        viewModelFactory {
            initializer {
                val container = appContainer
                AppCheckViewModel(container.appCheckNotifications, container.appCheck, container.appCheckNotifier)
            }
        }
    }

    /** Activity-scoped as [codesVm] (§11.1): `onStop`, the check prompt and `FLAG_SECURE` reach it. */
    private val addVm: AddCodeViewModel by viewModels {
        viewModelFactory {
            initializer {
                // The container, not the activity, so the view model never holds a destroyed activity.
                val container = appContainer
                AddCodeViewModel(
                    container.totpImporter,
                    container.hardwareCapabilities,
                    container.strongBoxProbe.running,
                    readPicture = container.qrImageReader::read,
                    ownPackage = packageName,
                    applyIconOffer = { offer, download, setDomain -> applyIconOffer(container, offer, download, setDomain) },
                )
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = appContainer
        readScreenLock()                                // before the gates are computed (setup-settings-info-tabs M2)
        acceptance = container.settings.welcomeAcceptance
        sendAttestation = container.settings.sendAttestation
        confirmIconTapDownloads = container.settings.confirmIconTapDownloads
        notificationsOn = container.appCheckNotifier.isOn()          // before startScreen reads the step (T11)
        notificationsPrompted = container.settings.notificationsPrompted
        setupDone = container.settings.providerSetupDone
        totpEnabled = container.settings.totpEnabled
        startViewChoice = container.settings.startView
        providerState = readProviderState()
        noteSetup()                                     // before mayReceive and startScreen read it (setup-settings-info-tabs T1)
        teeState = container.teeGate.state()            // before startScreen and handleIncoming read the gates (T8)
        insecureNotice = container.insecureNotice.value // the same (insecure-build T7)
        container.totpKeyCleanup.start()                // once per process (totp-codes T10)
        container.strongBoxProbe.start()                // once per process, after the cleanup it awaits (strongbox-self-test T6)
        lifecycleScope.launch { container.teeGate.states().collect { teeState = it } }
        lifecycleScope.launch { container.insecureNotice.collect { insecureNotice = it } }
        // After the gates' inputs and totpEnabled are read, so a share on a fresh start is not dropped wrongly
        // (setup-settings-info-tabs §3.1); never after a rotation or a process restore, which would read the
        // intent again (totp-codes §7.7).
        if (savedInstanceState == null) handleIncoming(intent)
        val accessibility = getSystemService(AccessibilityManager::class.java)
        touchExploration = accessibility.isTouchExplorationEnabled
        accessibility.addTouchExplorationStateChangeListener(touchExplorationListener)
        secureWindow = secureWindowOf(this).also { if (savedInstanceState != null) it.set(true) }   // T5
        setContent {
            val root = LocalView.current
            DisposableEffect(root) {
                composeRoot = root
                onDispose { if (composeRoot === root) composeRoot = null }
            }
            KeltKeyTheme {
                val current = acceptance
                // Computed only without saved state, i.e. on a fresh start (setup-settings-info-tabs M6, T2);
                // after a rotation or a process restore the saved request wins, filtered through shownScreen.
                // The one-time notifications step follows the gates while it is pending (app-check-on-use T11).
                val stepPending = notificationsStepPending(notificationsPrompted, notificationsOn)
                var requested by rememberSaveable { mutableStateOf(startScreen(gates, stepPending)) }
                // Above the screen switch, so a view switch and the Info round trip keep them; saveable, so a
                // rotation keeps them; never persisted, so a fresh start opens the start view, empty and
                // collapsed (setup-settings-info-tabs M6, M19, T3; totp-codes M13, T13).
                var view by rememberSaveable { mutableStateOf(startView(totpEnabled, startViewChoice)) }
                var codesQuery by rememberSaveable { mutableStateOf("") }
                // build-warnings M17, T8: whether CodesRoute shows the text screen; saveable, so a recreated window is secure at once.
                var textScreenOpen by rememberSaveable { mutableStateOf(false) }
                DisposableEffect(Unit) {
                    codesQueryNow = { codesQuery }              // reads the saveable state at call time (talkback-focus-after-prompt M15)
                    codesQueryClear = { codesQuery = "" }       // saved-code-in-view M2
                    onDispose {
                        codesQueryNow = { "" }
                        codesQueryClear = {}
                    }
                }
                var passkeysQuery by rememberSaveable { mutableStateOf("") }
                var codesTrashExpanded by rememberSaveable { mutableStateOf(false) }
                var passkeysTrashExpanded by rememberSaveable { mutableStateOf(false) }
                // The Info tab (setup-settings-info-tabs T4) and the card's dismissal until the next fresh start (M13, T6).
                var infoTab by rememberSaveable { mutableStateOf(InfoTab.KELTKEY) }
                var offCardDismissed by rememberSaveable { mutableStateOf(false) }
                // The Settings tab's expansions (setup-settings-info-tabs R5.8, §6): above the screen switch, so a
                // tab switch and the Info round trip keep them.
                var providerExplained by rememberSaveable { mutableStateOf(false) }
                var attestationExplained by rememberSaveable { mutableStateOf(false) }
                var totpExplained by rememberSaveable { mutableStateOf(false) }
                var startViewExplained by rememberSaveable { mutableStateOf(false) }
                var hardwareExplained by rememberSaveable { mutableStateOf(false) }
                var iconsExplained by rememberSaveable { mutableStateOf(false) }
                // Received pictures or links show the Codes view's result, check or import screen (§7.7;
                // import-confirmation §5.4). Keyed on pending and the import state as well, for a single code or an
                // export that is ready before CodesRoute is first composed.
                val received by addVm.received.collectAsStateWithLifecycle()
                val pending by addVm.pending.collectAsStateWithLifecycle()
                val importState by addVm.importState.collectAsStateWithLifecycle()
                val iconOffer by iconOfferVm.offer.collectAsStateWithLifecycle()
                val iconSites by iconOfferVm.sites.collectAsStateWithLifecycle()
                // The Check dialog is drawn over the main screen's current tab (app-check-on-use §7.3).
                val appCheckDialog by appCheckVm.state.collectAsStateWithLifecycle()
                LaunchedEffect(appCheckDialog != null) {
                    if (appCheckDialog != null) requested = AppScreen.MAIN
                }
                // One Snackbar state for the three main views (network-on-request T19), above the screen switch;
                // only they draw it, so the icon Snackbar waits on every other screen, its time-out paused.
                val snackbarHostState = remember { SnackbarHostState() }
                val snackbarDue by iconOfferVm.snackbar.collectAsStateWithLifecycle()
                val snackbarText = stringResource(R.string.passkey_icons_snackbar)
                val showLabel = stringResource(R.string.passkey_icons_show)
                LaunchedEffect(snackbarDue) {
                    val added = snackbarDue ?: return@LaunchedEffect
                    val result = snackbarHostState.showSnackbar(snackbarText, actionLabel = showLabel, duration = SnackbarDuration.Long)
                    // Both only launch in viewModelScope, so the effect's cancellation by the cleared snackbar cannot cut them off.
                    if (result == SnackbarResult.ActionPerformed) iconOfferVm.open()
                    iconOfferVm.snackbarEnded(added)
                }
                LaunchedEffect(received != null || pending != null || importState != null) {
                    if (received != null || pending != null || importState != null) {
                        requested = AppScreen.MAIN
                        view = MainView.CODES
                    }
                }
                val screen = shownScreen(requested, gates, stepPending)
                // The only way the main screen reads view: never Codes while TOTP codes are off (setup-settings-info-tabs M17, T3).
                val shown = shownView(view, totpEnabled)
                // While a gate is shown, the start view is what follows the last gate, also when the screen-lock
                // gate interrupts a session (setup-settings-info-tabs M6, T2); the notifications step comes first
                // while it is pending (app-check-on-use T11).
                LaunchedEffect(screen) {
                    if (isGate(screen)) {
                        requested = afterGates(stepPending)
                        view = startView(totpEnabled, startViewChoice)
                        // No add screen outlives the gate (tee-hardware-gate §7.2 for the TEE gate).
                        if (screen == AppScreen.SCREEN_LOCK || screen == AppScreen.TEE_GATE) addVm.leave()
                    }
                }
                val back = backTarget(screen)
                // FLAG_SECURE while a code shows, the text screen or a prompt is open; cleared after a committed
                // frame (secure-window-on-leave T1, T3).
                val codeShows by codesVm.showsCode.collectAsStateWithLifecycle()
                val checkCodeShows by addVm.showsCode.collectAsStateWithLifecycle()
                val secure = secureWindow(screen, shown, codeShows, checkCodeShows, textScreenOpen, promptSecure)
                SideEffect { secureWindow.set(secure) }
                LaunchedEffect(codeShows, checkCodeShows) { if (codeShows || checkCodeShows) promptSecure = false }
                // KeltKey's clip is cleared at its clear time while the window has focus, else at the next
                // focus gain (onWindowFocusChanged), and only if it is still ours (M17, §9).
                val clipPending by container.codeClipboard.pending.collectAsStateWithLifecycle()
                LaunchedEffect(windowFocused, clipPending?.clearAt) {
                    val clearAt = clipPending?.clearAt ?: return@LaunchedEffect
                    if (!windowFocused) return@LaunchedEffect
                    delay(clearAt - System.currentTimeMillis())
                    container.codeClipboard.tryClear(System.currentTimeMillis(), windowFocused)
                }
                BackHandler(enabled = back != null) { back?.let { requested = it } }
                // A slot of the three main tabs only (totp-codes T14); no pager, no swipe between the tabs (totp-codes M12).
                // Its items and their order come from navigationViews (setup-settings-info-tabs M7, M17, §3.2).
                val offBadge = showOffBadge(providerState, setupDone)
                // Also while notifications are off (app-check-on-use M7, T11); the card stays about the provider.
                val settingsBadge = showSettingsBadge(providerState, setupDone, notificationsOn)
                val navigationBar: @Composable () -> Unit = {
                    NavigationBar {
                        navigationViews(totpEnabled).forEach { item ->
                            when (item) {
                                MainView.PASSKEYS -> NavigationBarItem(
                                    selected = shown == MainView.PASSKEYS,
                                    onClick = { view = MainView.PASSKEYS },
                                    icon = { Icon(painterResource(R.drawable.ic_passkey), contentDescription = null) },
                                    label = { Text(stringResource(R.string.nav_passkeys)) },
                                )
                                MainView.CODES -> NavigationBarItem(
                                    selected = shown == MainView.CODES,
                                    onClick = { view = MainView.CODES },
                                    icon = { Icon(painterResource(R.drawable.ic_pin), contentDescription = null) },
                                    label = { Text(stringResource(R.string.nav_codes)) },
                                )
                                MainView.SETTINGS -> NavigationBarItem(
                                    selected = shown == MainView.SETTINGS,
                                    onClick = { view = MainView.SETTINGS },
                                    icon = {
                                        // Visual only: NavigationBarItem clears the icon slot's semantics when it has a label.
                                        BadgedBox(badge = { if (settingsBadge) Badge() }) {
                                            Icon(Icons.Filled.Settings, contentDescription = null)
                                        }
                                    },
                                    label = {
                                        val settings = stringResource(R.string.nav_settings)
                                        val spoken = if (offBadge) {
                                            stringResource(R.string.nav_settings_off, stringResource(R.string.product_name))
                                        } else {
                                            stringResource(R.string.nav_settings_notifications_off)
                                        }
                                        // The badge's announcement (setup-settings-info-tabs M12, §3.2; app-check-on-use M7).
                                        Text(settings, Modifier.semantics { if (settingsBadge) contentDescription = spoken })
                                    },
                                )
                            }
                        }
                    }
                }
                // The probe's banner while a state is unknown (strongbox-self-test M9, T15, §9.2).
                val probeProgress by container.strongBoxProbe.progress.collectAsStateWithLifecycle()
                val probeRunning by container.strongBoxProbe.running.collectAsStateWithLifecycle()
                val softwareKinds by container.strongBoxProbe.softwareKinds.collectAsStateWithLifecycle()
                val capabilities by container.hardwareCapabilities.states.collectAsStateWithLifecycle()
                val probeShown = probeProgress.takeIf { capabilities.values.any { it == StrongBoxState.UNKNOWN } }
                // The card above the Passkeys and Codes lists (setup-settings-info-tabs M12, M13, §4), with the
                // probe's banner above it (strongbox-self-test T15).
                val offCard: @Composable () -> Unit = {
                    StrongBoxBanner(probeShown, Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp))
                    if (showOffCard(providerState, setupDone, shown, offCardDismissed)) {
                        ProviderOffCard(
                            settingsFallbackShown = settingsFallbackShown,
                            onOpenSettings = ::openProviderSettings,
                            onDismiss = { offCardDismissed = true },
                        )
                    }
                }
                // (i) on every main tab always opens the Info page's KeltKey tab (setup-settings-info-tabs M9, M10, T4).
                val openInfo = {
                    infoTab = InfoTab.KELTKEY
                    requested = AppScreen.INFO
                }
                when (screen) {
                    AppScreen.INSECURE_NOTICE -> InsecureNoticeScreen(onContinue = container::dismissInsecureNotice)
                    AppScreen.TEE_GATE -> TeeGateScreen(testing = teeState == TeeGateState.TESTING)
                    AppScreen.SCREEN_LOCK -> ScreenLockScreen(keysDestroyed = entriesExist, onSetScreenLock = ::openScreenLockSettings)
                    AppScreen.NO_CREDENTIAL_MANAGER -> NoCredentialManagerScreen()
                    AppScreen.WELCOME -> WelcomeScreen(onContinue = { statement ->
                        acceptance = container.settings.acceptWelcome(statement)
                        Log.i(TAG, "MainActivity: welcome accepted (reference ${container.settings.welcomeReferenceHash})")
                        // Nothing else: the gate effect already set requested and view, so shownScreen shows the
                        // setup step or the start view next (setup-settings-info-tabs M6, §3.1).
                        noteSetup()
                    })
                    AppScreen.SETUP -> SetupScreen(
                        providerState = providerState,
                        settingsFallbackShown = settingsFallbackShown,
                        onOpenSettings = ::openProviderSettings,
                        onContinue = {
                            // Only offered while the status is unknown (setup-settings-info-tabs M15).
                            container.settings.providerSetupDone = true
                            setupDone = true
                            Log.i(TAG, "MainActivity: provider setup done (status unknown, continued by the user)")
                        },
                    )
                    AppScreen.NOTIFICATIONS -> NotificationsStepScreen(
                        onAllow = {
                            container.settings.notificationsPrompted = true
                            container.settings.notificationsRequested = true
                            // The step stays until the result arrives; its callback re-reads both states.
                            notificationsRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
                        },
                        onNotNow = {
                            container.settings.notificationsPrompted = true
                            notificationsPrompted = true
                            Log.i(TAG, "MainActivity: notifications step answered with Not now")
                        },
                    )
                    AppScreen.INFO -> InfoScreen(
                        tab = infoTab,
                        onTabChange = { infoTab = it },
                        // shownScreen shows INFO only while a current acceptance exists (store-accepted-condition-text M4).
                        acceptance = checkNotNull(current) { "Info page shown without acceptance" },
                        // Back returns to the tab the page was opened from (setup-settings-info-tabs M10, §3.1).
                        onBack = { requested = AppScreen.MAIN },
                        // The Settings link of the Codes intro shows the Settings tab (setup-settings-info-tabs M34, §7.2).
                        onOpenSettings = { view = MainView.SETTINGS; requested = AppScreen.MAIN },
                        // The policy or the stub, decided once per process (signed-build-policy M3, M5, T7).
                        policyAccess = appContainer.policyAccess,
                        // The build line's key hash, once per process (post-build-signing M9, T8).
                        buildLineKey = appContainer.buildLineKey,
                        // The probe of this process (release-without-logging M18, T13).
                        logProbe = (application as KeltKeyApplication).logProbe,
                    )
                    AppScreen.MAIN -> {
                        // Opened only by Show on a main view; modal until closed (network-on-request §3.4).
                        val offerShown = iconOffer
                        if (offerShown != null) {
                            PasskeyIconOfferDialog(
                                offerShown,
                                onToggleSite = iconOfferVm::toggleSite,
                                onToggleAll = iconOfferVm::toggleAll,
                                onDownload = iconOfferVm::download,
                                onDismiss = iconOfferVm::dismiss,
                            )
                        }
                        // Opened only by KeltKey's own notification (app-check-on-use T10).
                        val checkShown = appCheckDialog
                        val checkApp = appCheckVm.snapshot
                        if (checkShown != null && checkApp != null) {
                            AppCheckDialog(
                                checkShown,
                                checkApp.packageName,
                                onDownload = appCheckVm::download,
                                onReject = appCheckVm::reject,
                                onClose = appCheckVm::close,
                            )
                        }
                        when (shown) {
                            MainView.CODES -> {
                                val codeItems by codesVm.items.collectAsStateWithLifecycle()
                                val codesRefreshing by codesVm.refreshing.collectAsStateWithLifecycle()
                                val open by codesVm.open.collectAsStateWithLifecycle()
                                // As for passkeys below: re-read on every list emission, never older than a deleted_at.
                                val shownNow = remember(codeItems, now) { System.currentTimeMillis() }
                                // After the list is shown, so a confirmed row is gone before its mark is (T23).
                                LaunchedEffect(codeItems) { codeItems?.let(codesVm::forgetGoneDeleteNows) }
                                // The open entry trashed, restored, broken or gone closes its row (§8.2).
                                LaunchedEffect(codeItems) { codeItems?.let(codesVm::closeOnChange) }
                                CodesRoute(
                                    codeItems,
                                    now = shownNow,
                                    query = codesQuery,
                                    onQueryChange = { codesQuery = it },
                                    trashExpanded = codesTrashExpanded,
                                    onToggleTrash = { codesTrashExpanded = !codesTrashExpanded },
                                    onAction = { item, action -> performCode(codesVm, item, action) },
                                    open = open,
                                    onTap = ::tapCode,
                                    onCopy = { container.codeClipboard.copy(it.code, it.expiresAt, (it.periodMillis / 1000).toInt()) },
                                    onClaimTap = { codesVm.tapClaimed = true },
                                    onGestureEnded = codesVm::gestureEnded,
                                    onExpired = codesVm::closeExpired,
                                    onCloseOpen = codesVm::closeOpen,
                                    // Every close rule that reacts to the activity ignores a configuration change, so
                                    // a rotation keeps the open row and its countdown (T15, §8.2).
                                    onLeave = {
                                        if (!isChangingConfigurations) {
                                            codesVm.closeOpen()
                                            cancelFocusMoves()
                                        }
                                    },
                                    onSecureFrame = secureWindow::raise,
                                    onTextScreen = { open -> if (open || !isChangingConfigurations) textScreenOpen = open },
                                    awaitDeleteNowEnded = codesVm::awaitDeleteNowEnded,
                                    tonesOn = touchExploration && windowFocused,
                                    onRename = codesVm::setDisplayName,
                                    onSetDomain = codesVm::setDomain,
                                    onRefreshIcon = { e, confirmed -> codesVm.refreshIcon(e, confirmed) },
                                    refreshing = codesRefreshing,
                                    confirmIconTaps = confirmIconTapDownloads,
                                    onSkipIconTapConfirmation = { updateConfirmIconTapDownloads(false) },
                                    onOpenInfo = openInfo,
                                    addVm = addVm,
                                    onCheckPrompt = ::promptCheck,
                                    onImportPrompt = ::promptImport,
                                    onCopyCheck = { container.codeClipboard.copy(it.code, it.expiresAt, (it.periodMillis / 1000).toInt()) },
                                    cameraPermission = camera,
                                    checkCamera = ::readCameraPermission,
                                    // Set just before each request, so a later "never asked" and "permanently denied" differ (T21).
                                    onCameraRequesting = { container.totpSettings.cameraAsked = true },
                                    onOpenCameraSettings = ::openCameraSettings,
                                    offCard = offCard,
                                    navigationBar = navigationBar,
                                    registerSavedRowJump = { savedRowJump = it },
                                    snackbarHostState = snackbarHostState,
                                )
                            }
                            MainView.PASSKEYS -> {
                                val vm = viewModel {
                                    CredentialListViewModel(
                                        container.repository,
                                        container.keyStore,
                                        container.faviconService,
                                        confirmIconTaps = { container.settings.confirmIconTapDownloads },
                                    )
                                }
                                val items by vm.items.collectAsStateWithLifecycle()
                                val refreshing by vm.refreshing.collectAsStateWithLifecycle()
                                // `items` is a StateFlow of new `CredentialItem` instances on every Room re-query
                                // (identity equality), and every committed trash write invalidates `credentials`, so
                                // `shownNow` is re-read. Do not give `CredentialItem` content equality without keeping
                                // this property (passkey-trash §5.2): the shown time is never older than a deleted_at.
                                val shownNow = remember(items, now) { System.currentTimeMillis() }
                                // After the list is shown, so a confirmed row is gone before its mark is (T23).
                                LaunchedEffect(items) { items?.let(vm::forgetGoneDeleteNows) }
                                CredentialsRoute(
                                    items,
                                    now = shownNow,
                                    onAction = { item, action -> perform(vm, item, action) },
                                    awaitDeleteNowEnded = vm::awaitDeleteNowEnded,
                                    onRename = vm::setDisplayName,
                                    onRefreshIcon = { e, confirmed -> vm.refreshIcon(e, confirmed) },
                                    refreshing = refreshing,
                                    confirmIconTaps = confirmIconTapDownloads,
                                    onSkipIconTapConfirmation = { updateConfirmIconTapDownloads(false) },
                                    onOpenInfo = openInfo,
                                    query = passkeysQuery,
                                    onQueryChange = { passkeysQuery = it },
                                    trashExpanded = passkeysTrashExpanded,
                                    onToggleTrash = { passkeysTrashExpanded = !passkeysTrashExpanded },
                                    offCard = offCard,
                                    navigationBar = navigationBar,
                                    snackbarHostState = snackbarHostState,
                                )
                            }
                            MainView.SETTINGS -> SettingsScreen(
                                providerState = providerState,
                                settingsFallbackShown = settingsFallbackShown,
                                onOpenSettings = ::openProviderSettings,
                                notificationsOn = notificationsOn,
                                onTurnOnNotifications = ::turnOnNotifications,
                                onOpenNotificationSettings = ::openNotificationSettings,
                                sendAttestation = sendAttestation,
                                onSendAttestationChange = {
                                    // One process, so the next registration reads the new value (setup-settings-info-tabs R5.3).
                                    container.settings.sendAttestation = it
                                    sendAttestation = it
                                },
                                confirmIconTapDownloads = confirmIconTapDownloads,
                                onConfirmIconTapDownloadsChange = ::updateConfirmIconTapDownloads,
                                iconsMissing = iconSites?.let(::missingCount) ?: 0,
                                onShowIconOffer = iconOfferVm::open,
                                totpEnabled = totpEnabled,
                                onTotpEnabledChange = {
                                    // Neither switch changes view: the user is on the Settings tab (setup-settings-info-tabs M17, §3.1).
                                    container.settings.totpEnabled = it
                                    totpEnabled = it
                                    Log.i(TAG, "Settings: TOTP codes turned ${if (it) "on" else "off"}")
                                },
                                startView = startViewChoice,
                                onStartViewChange = {
                                    container.settings.startView = it
                                    startViewChoice = it
                                    Log.i(TAG, "Settings: start view ${it.name}")
                                },
                                providerExplained = providerExplained,
                                onToggleProviderExplained = { providerExplained = !providerExplained },
                                attestationExplained = attestationExplained,
                                onToggleAttestationExplained = { attestationExplained = !attestationExplained },
                                iconsExplained = iconsExplained,
                                onToggleIconsExplained = { iconsExplained = !iconsExplained },
                                totpExplained = totpExplained,
                                onToggleTotpExplained = { totpExplained = !totpExplained },
                                startViewExplained = startViewExplained,
                                onToggleStartViewExplained = { startViewExplained = !startViewExplained },
                                capabilities = capabilities,
                                probeRunning = probeRunning,
                                softwareKinds = softwareKinds,
                                onRetest = { container.strongBoxProbe.retest() },     // runs on the app scope
                                hardwareExplained = hardwareExplained,
                                onToggleHardwareExplained = { hardwareExplained = !hardwareExplained },
                                banner = { StrongBoxBanner(probeShown) },
                                onOpenInfo = openInfo,
                                navigationBar = navigationBar,
                                snackbarHostState = snackbarHostState,
                            )
                        }
                    }
                }
            }
        }
        // After setContent, on the view that holds the Compose view (strongbox-self-test T18).
        findViewById<ViewGroup>(android.R.id.content).accessibilityDelegate = focusMoves
        // After a save, the new row is brought in view, and TalkBack's focus moves to it (saved-code-in-view M1, M4;
        // talkback-focus-after-prompt M5 (3), §6.3).
        lifecycleScope.launch {
            addVm.saved.filterNotNull().collect { id ->
                addVm.savedSeen()
                val savedAt = SystemClock.elapsedRealtime()
                val savedWall = System.currentTimeMillis()
                lifecycleScope.launch { revealSavedRow(id, savedAt, savedWall) }
            }
        }
        // Purge at start, at every return to the foreground and once a minute while started; the same
        // tick refreshes the countdown texts (passkey-trash M10, T5). No background scheduler.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    now = System.currentTimeMillis()
                    container.trashPurge.run()
                    delay(FOREGROUND_TICK_MILLIS)
                }
            }
        }
    }

    /** The one dispatcher of trash actions from the list and the detail screen (passkey-trash T11). */
    private fun perform(vm: CredentialListViewModel, item: CredentialItem, action: PasskeyAction) {
        when (action) {
            PasskeyAction.MOVE_TO_TRASH -> vm.moveToTrash(item.entity)
            PasskeyAction.RESTORE -> vm.restore(item.entity)
            PasskeyAction.DELETE_FOR_GOOD ->
                if (requiresBiometric(action, item.hasKey)) confirmThenDelete(vm, item.entity)
                else vm.removeLeftover(item.entity)
        }
    }

    private fun confirmThenDelete(vm: CredentialListViewModel, entity: CredentialEntity) {
        if (confirming?.isActive == true) return                        // one prompt at a time
        val id = entity.credentialId
        vm.deleteNowStarted(id)                                         // a swiped row stays out (M28)
        confirming = lifecycleScope.launch {
            val confirmed = try {
                BiometricAuth.confirm(
                    this@MainActivity,
                    title = getString(R.string.prompt_delete_title, entity.displayName),
                    subtitle = entity.displayUser(getString(R.string.unnamed_account)),
                    credentialId = id,
                )
            } catch (e: AuthenticatorException) {
                ProviderErrors.log("MainActivity", e)                    // cancel → DEBUG; the ghost stays
                vm.deleteNowEnded(id, PromptOutcome.ERROR)
                return@launch
            } catch (e: CancellationException) {
                vm.deleteNowEnded(id, PromptOutcome.ERROR)              // the activity is destroyed (rotation)
                throw e
            } catch (e: Exception) {
                // PromptInfo.Builder.build() / BiometricPrompt.authenticate reject an invalid configuration
                // with IllegalArgumentException / IllegalStateException; never let that crash the activity.
                ProviderErrors.log("MainActivity", AuthenticatorException(Reason.Internal, "delete-now prompt failed", e))
                vm.deleteNowEnded(id, PromptOutcome.ERROR)
                return@launch
            }
            vm.deleteNowEnded(id, PromptOutcome.SUCCEEDED)
            vm.deleteForGood(entity, confirmed)
        }
    }

    /**
     * *Import N codes* on the import screen (import-confirmation T2, T10, §5.4): one auth-only prompt for the whole
     * export, under the one-prompt guard [confirming]; its `UserConfirmed` carries the collection id. A cancelled or
     * failed prompt imports nothing; a rotation cancels only this coroutine, so the import screen stays.
     */
    private fun promptImport() {
        if (confirming?.isActive == true) return                        // one prompt at a time
        val request = addVm.importPrompt() ?: return
        confirming = lifecycleScope.launch {
            val confirmed = try {
                BiometricAuth.confirm(
                    this@MainActivity,
                    title = resources.getQuantityString(R.plurals.prompt_import_title, request.count, request.count),
                    subtitle = getString(R.string.prompt_import_subtitle),
                    credentialId = request.id,
                )
            } catch (e: AuthenticatorException) {
                ProviderErrors.log("MainActivity", e)                    // cancel → DEBUG
                addVm.importPromptFailed(request.id)
                return@launch
            } catch (e: CancellationException) {
                throw e                                                  // rotation: the import screen stays (T10)
            } catch (e: Exception) {
                ProviderErrors.log("MainActivity", AuthenticatorException(Reason.Internal, "import prompt failed", e))
                addVm.importPromptFailed(request.id)
                return@launch
            }
            addVm.importConfirmed(confirmed)
        }
    }

    /** The one dispatcher of trash actions on codes, as [perform] (totp-codes §10.1). */
    private fun performCode(vm: CodesViewModel, item: CodeItem, action: PasskeyAction) {
        when (action) {
            PasskeyAction.MOVE_TO_TRASH -> vm.moveToTrash(item.entity)
            PasskeyAction.RESTORE -> vm.restore(item.entity)
            PasskeyAction.DELETE_FOR_GOOD ->
                if (requiresBiometric(action, item.hasKey)) confirmThenDeleteCode(vm, item.entity)
                // A code shown broken whose alias still exists (T26: the key could not be loaded) is
                // deleted for good only after the confirmation, never silently refused.
                else vm.removeLeftover(item.entity, onKeyPresent = { confirmThenDeleteCode(vm, item.entity) })
        }
    }

    /**
     * *Delete now* for a code with a key (M22): under the same single [confirming] guard as the passkey
     * prompt and the code prompts (T27), so only one prompt is ever open.
     */
    private fun confirmThenDeleteCode(vm: CodesViewModel, entity: TotpEntity) {
        if (confirming?.isActive == true) return                        // one prompt at a time
        val id = entity.id
        val name = entity.displayName.ifBlank { getString(R.string.code_unnamed) }
        vm.deleteNowStarted(id)                                         // a swiped row stays out (G1f-M28)
        confirming = lifecycleScope.launch {
            val confirmed = try {
                BiometricAuth.confirm(
                    this@MainActivity,
                    title = getString(R.string.prompt_delete_code_title, name),
                    subtitle = getString(R.string.prompt_delete_code_subtitle, entity.issuer.ifBlank { name }),
                    credentialId = id,
                )
            } catch (e: AuthenticatorException) {
                ProviderErrors.log("MainActivity", e)                    // cancel → DEBUG; the ghost stays
                vm.deleteNowEnded(id, PromptOutcome.ERROR)
                return@launch
            } catch (e: CancellationException) {
                vm.deleteNowEnded(id, PromptOutcome.ERROR)              // the activity is destroyed (rotation)
                throw e
            } catch (e: Exception) {
                ProviderErrors.log("MainActivity", AuthenticatorException(Reason.Internal, "code delete-now prompt failed", e))
                vm.deleteNowEnded(id, PromptOutcome.ERROR)
                return@launch
            }
            vm.deleteNowEnded(id, PromptOutcome.SUCCEEDED)
            vm.deleteForGood(entity, confirmed)
        }
    }

    /**
     * A tap on a code row (§8.2): [CodesViewModel.onRowTap] closes the tapped open row or opens a broken
     * one; otherwise the code's prompt follows.
     */
    private fun tapCode(item: CodeItem) {
        if (codesVm.onRowTap(item) is TapResult.Prompt) promptCode(item)
    }

    /**
     * Shows [item]'s code behind its biometric prompt (M14, T7), under the same single [confirming] guard
     * as the *Delete now* prompts (T27). The open row closes first; the `Mac` is initialised on IO and
     * bound to the prompt; the code is computed only after the prompt succeeded. A missing key makes the
     * entry broken at once and opens its row as destroyed (T26). Cancel or failure leave the row closed.
     * The row opens with its code right after the prompt (talkback-focus-after-prompt M6, T4, §6.1). While
     * TalkBack is on, the opened row is the delivery: [moveFocusEarly] moves TalkBack's focus to it once the
     * timing function allows it ([awaitFocusMoveReady], talkback-focus-after-prompt M14, M17, §4.1, §6.1), without
     * waiting for TalkBack, and announces the code if the move did not land (M4, §4.3).
     */
    private fun promptCode(item: CodeItem) {
        if (confirming?.isActive == true) return                        // one prompt at a time
        val entity = item.entity
        promptSecure = true
        codesVm.closeOpen()
        confirming = lifecycleScope.launch {
            val mac = try {
                withContext(Dispatchers.IO) { appContainer.totpKeyStore.initMac(entity.keystoreAlias) }
            } catch (e: TotpKeyException) {
                // TotpKeyStore logged it (WARN for a missing key, ERROR otherwise).
                promptSecure = false
                if (e.reason == TotpKeyException.Reason.KEY_MISSING) codesVm.keyMissing(entity.id)
                return@launch
            }
            val name = entity.displayName.ifBlank { getString(R.string.code_unnamed) }
            val authorized = try {
                BiometricAuth.authenticateMac(
                    this@MainActivity,
                    BiometricPrompt.CryptoObject(mac),
                    title = getString(R.string.code_prompt_title, name),
                    subtitle = entity.userName.ifBlank { getString(R.string.code_unnamed_account) },
                )
            } catch (e: AuthenticatorException) {
                ProviderErrors.log("MainActivity", e)                    // cancel → DEBUG; the row stays closed
                promptSecure = false
                return@launch
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ProviderErrors.log("MainActivity", AuthenticatorException(Reason.Internal, "code prompt failed", e))
                promptSecure = false
                return@launch
            }
            val successAt = SystemClock.elapsedRealtime()           // for the log lines only; nothing starts here (talkback-focus-after-prompt M17)
            val successWall = System.currentTimeMillis()
            // A new code is shown: an earlier copied code is cleared now (M17, R9.3), once focus is back.
            if (!codesVm.codeShown(item, authorized)) promptSecure = false
            else {                                                  // the row opens with its code at once (M6, T4)
                appContainer.codeClipboard.clearSoon()
                if (touchExploration) {
                    // The delivery (talkback-focus-after-prompt M17, §4.1, §6.1).
                    moveFocusEarly("row", successAt, successWall, { rowCode(entity.id) }) { rowFocusTarget(entity.id) to "row" }
                }
            }
        }
    }

    /** The code the opened row of [id] still shows, for the safety net (talkback-focus-after-prompt M4, §4.3); null once it closed or another row opened. */
    private fun rowCode(id: String): String? = (codesVm.open.value as? OpenRow.Code)?.takeIf { it.id == id }?.code

    /** A content change Compose sent in KeltKey's window, reported by [AccessibilityFocusMoves] before it goes on (talkback-focus-after-prompt T7, §4.1); not `onContentChanged`, which `Activity` has. */
    private fun onComposeContentChanged() {
        if (!contentUpdateArmed) return
        val wait = contentUpdate ?: return
        contentUpdate = null
        contentUpdateArmed = false
        wait.complete(SystemClock.elapsedRealtime())
    }

    /**
     * When TalkBack's focus may move (talkback-focus-after-prompt M17, T6, T7, §4.1, §4.2). Called when the result is
     * delivered, right after the change was handed to Compose. A chain: the frame that composes the change, then
     * Compose's next accessibility update in KeltKey's window, then the window focus, awaited only if [windowFocused]
     * is not set at that update. True when the move may run; false when [cancelFocusMoves] or a newer move ended a
     * wait. No matching, no timer, no timeout. [since]: the prompt's success or the save, for the log. [composed]:
     * the caller runs right after the end of the frame that composed and laid out its change, so that frame is not
     * awaited again and the update wait is armed at once (a save with no jump, saved-code-in-view T4).
     */
    private suspend fun awaitFocusMoveReady(since: Long, composed: Boolean = false): Boolean {
        windowFocusBack?.complete(null)                             // one move at a time; the older one is dropped
        windowFocusBack = null
        contentUpdate?.complete(null)
        val update = CompletableDeferred<Long?>()
        contentUpdate = update
        contentUpdateArmed = false
        try {
            if (!composed) {
                awaitFrame()                                        // the frame that composes the change (§4.2)
                awaitFrameEnd()                                     // ... has ended: its composition, layout and draw
            }
            if (contentUpdate === update) contentUpdateArmed = true // from now on an update counts
            val at = update.await() ?: return false
            Log.d(TAG, "TalkBack: accessibility update after ${at - since} ms")
        } finally {
            if (contentUpdate === update) {
                contentUpdate = null
                contentUpdateArmed = false
            }
        }
        if (windowFocused) {                                        // main thread: no gain can slip between check and wait
            Log.d(TAG, "TalkBack: window focused at the update")
            return true
        }
        val focusBack = CompletableDeferred<Long?>()
        windowFocusBack = focusBack
        try {
            val back = focusBack.await() ?: return false
            Log.d(TAG, "TalkBack: window focus back after ${back - since} ms")
            return true
        } finally {
            if (windowFocusBack === focusBack) windowFocusBack = null
        }
    }

    /**
     * Resumes in the main-thread message right after the one in progress, ahead of every message queued meanwhile
     * (talkback-focus-after-prompt §4.2). Called inside a Choreographer frame callback, it resumes when that frame has ended.
     */
    private suspend fun awaitFrameEnd() = suspendCancellableCoroutine { c ->
        val resume = Runnable { c.resume(Unit) }
        mainHandler.postAtFrontOfQueue(resume)
        c.invokeOnCancellation { mainHandler.removeCallbacks(resume) }
    }

    /**
     * Moves TalkBack's focus early (talkback-focus-after-prompt M4, M14, M16, M17, §4). Called when the result is
     * delivered; waits for [awaitFocusMoveReady], then moves the focus in the first frame in which the target is
     * composed, at most [FOCUS_TARGET_FRAMES] frames. [target] gives the test tag and the log label, or null when the
     * target no longer applies. If the move did not land, announces the code that [shownCode] still gives (the safety
     * net, §4.3; null for the save, whose row shows no code). [since] and [sinceWall]: the prompt's success or the
     * save. [what] names the target in the drop lines. [composed]: as [awaitFocusMoveReady]'s. No touch check (M14).
     */
    private suspend fun moveFocusEarly(
        what: String,
        since: Long,
        sinceWall: Long,
        shownCode: (() -> String?)?,
        composed: Boolean = false,
        target: () -> Pair<String, String>?,
    ) {
        val landed = if (awaitFocusMoveReady(since, composed)) {
            moveInFrames(what, since, sinceWall, target)
        } else {
            Log.d(TAG, "TalkBack: early move to $what dropped (cancelled)")
            false
        }
        if (!landed) announceCode(what, shownCode)                  // the one safety-net decision (M4)
    }

    /** The frame search of [moveFocusEarly]: true only when TalkBack's focus was moved onto the target (talkback-focus-after-prompt §4.1). */
    private suspend fun moveInFrames(what: String, since: Long, sinceWall: Long, target: () -> Pair<String, String>?): Boolean {
        var frames = 0
        while (true) {
            awaitFrame()
            frames++
            if (!touchExploration || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                Log.d(TAG, "TalkBack: early move to $what dropped")
                return false
            }
            val (tag, label) = target() ?: run {
                Log.d(TAG, "TalkBack: early move to $what dropped (target gone)")
                return false
            }
            val at = SystemClock.elapsedRealtime() - since
            val before = (focusMoves.lastMoveAt ?: 0L) >= sinceWall    // read before the move, whose own event sets it
            val move = try {
                composeRoot?.let { moveAccessibilityFocus(it, tag) } ?: FocusMove.UNAVAILABLE
            } catch (e: RuntimeException) {
                Log.w(TAG, "TalkBack: focus move to $label failed (${e.javaClass.simpleName})")
                return false
            }
            if (move == FocusMove.NOT_FOUND && frames < FOCUS_TARGET_FRAMES) continue   // not composed yet
            Log.d(TAG, "TalkBack: early move to $label after $at ms")
            Log.d(TAG, "TalkBack: focus event in KeltKey's window before the early move: ${if (before) "yes" else "no"}")
            when (move) {
                FocusMove.MOVED -> Log.d(TAG, "TalkBack: focus moved to $label")
                FocusMove.ALREADY_THERE -> Log.d(TAG, "TalkBack: focus already on $label")
                FocusMove.NOT_FOUND -> Log.d(TAG, "TalkBack: focus target $label not found")
                FocusMove.REFUSED -> Log.d(TAG, "TalkBack: focus move to $label refused")
                FocusMove.UNAVAILABLE -> Log.w(TAG, "TalkBack: focus move to $label unavailable")
            }
            return move == FocusMove.MOVED
        }
    }

    /**
     * The safety net (talkback-focus-after-prompt M4, T9, §4.3): announces the code that [shownCode] still gives, once,
     * if KeltKey is in front with TalkBack on. Never logs the code.
     */
    @Suppress("DEPRECATION")                                    // TYPE_ANNOUNCEMENT, deprecated since API 36, still spoken (talkback-focus-after-prompt T9)
    private fun announceCode(what: String, shownCode: (() -> String?)?) {
        val code = shownCode?.invoke() ?: return
        if (!touchExploration || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        val root = composeRoot ?: return
        val event = AccessibilityEvent(AccessibilityEvent.TYPE_ANNOUNCEMENT)
        root.onInitializeAccessibilityEvent(event)
        event.text.add(getString(R.string.code_a11y, spokenDigits(code)))
        root.parent?.requestSendAccessibilityEvent(root, event)
        Log.d(TAG, "TalkBack: code announced on $what")
    }

    /**
     * The prompt of the pending entry's key (§7.6, T7), for the check screen (strongbox-self-test
     * §7.2), under the same single [confirming] guard as every other prompt
     * (T27). The `Mac` is initialised on IO and bound to the prompt; after the StrongBox key failed its
     * self-test, the prompt for the TEE key says so (R2.6). The self-test or the code follows after the
     * prompt succeeded, and is dropped if the user left meanwhile. A missing key ends the check with
     * `code_error_import` (§13); cancel or failure offer *Show code*. After every check prompt (the automatic
     * one, [auto], *Show code* and *Show new code*), while TalkBack is on, the shown code is the delivery:
     * [moveFocusEarly] moves TalkBack's focus to the code card once the timing function allows it
     * ([awaitFocusMoveReady]), or to *Show new code* if the code has expired meanwhile, and announces the code if
     * the move did not land (talkback-focus-after-prompt M3, M4, M5, M7, M14, M17, §4.1, §4.3, §6.2).
     */
    private fun promptCheck(auto: Boolean) {
        if (confirming?.isActive == true) return                        // one prompt at a time
        val pending = addVm.pending.value ?: return
        val alias = addVm.checkAlias() ?: return
        val started = addVm.generation
        promptSecure = true
        confirming = lifecycleScope.launch {
            val mac = try {
                withContext(Dispatchers.IO) { appContainer.totpKeyStore.initMac(alias) }
            } catch (e: TotpKeyException) {
                // TotpKeyStore logged it (WARN for a missing key, ERROR otherwise).
                promptSecure = false
                if (addVm.generation != started) return@launch
                if (e.reason == TotpKeyException.Reason.KEY_MISSING) addVm.checkKeyMissing() else addVm.promptFailed()
                return@launch
            }
            val name = pendingName(pending, getString(R.string.code_unnamed))
            val description = getString(R.string.prompt_strongbox_failed).takeIf { addVm.check.value?.strongBoxFailed == true }
            val authorized = try {
                BiometricAuth.authenticateMac(
                    this@MainActivity,
                    BiometricPrompt.CryptoObject(mac),
                    title = getString(R.string.code_prompt_title, name),
                    subtitle = pending.userName.ifBlank { getString(R.string.code_unnamed_account) },
                    description = description,
                )
            } catch (e: AuthenticatorException) {
                ProviderErrors.log("MainActivity", e)                    // cancel → DEBUG; *Show code* follows
                promptSecure = false
                addVm.promptFailed()
                return@launch
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ProviderErrors.log("MainActivity", AuthenticatorException(Reason.Internal, "check prompt failed", e))
                promptSecure = false
                addVm.promptFailed()
                return@launch
            }
            val successAt = SystemClock.elapsedRealtime()           // for the log lines only; nothing starts here (talkback-focus-after-prompt M17)
            val successWall = System.currentTimeMillis()
            // A new code is shown: an earlier copied code is cleared now (M17, R9.3), once focus is back.
            if (!addVm.codeShown(alias, started, authorized)) promptSecure = false
            else {
                appContainer.codeClipboard.clearSoon()
                if (touchExploration && addVm.generation == started) {
                    // The delivery (talkback-focus-after-prompt M17, §4.1, §6.2).
                    moveFocusEarly("card", successAt, successWall, { cardCode(started) }) { cardTarget(started) }
                }
            }
        }
    }

    /**
     * The check screen's target of the early move (talkback-focus-after-prompt M7, §6.2): the card while it
     * shows a code, else the button inside it; null once the check is over.
     */
    private fun cardTarget(started: Int): Pair<String, String>? {
        if (addVm.generation != started) return null
        val check = addVm.check.value ?: return null
        return if (check.code != null) CARD_FOCUS_TARGET to "card" else CARD_BUTTON_FOCUS_TARGET to "card (Show new code)"
    }

    /** The code the check screen still shows for the prompt of [started], for the safety net (talkback-focus-after-prompt M4, §4.3); null otherwise. */
    private fun cardCode(started: Int): String? = if (addVm.generation == started) addVm.check.value?.code?.code else null

    /**
     * After every save (saved-code-in-view M1–M4, T1, T4; talkback-focus-after-prompt M5 (3), M14, M17, §6.3). First
     * the display, for every user: the first state of the Codes list's data that contains [id] ([awaitSavedList]),
     * the search cleared if it hides the row ([savedRowPlace]), the frame that composes and lays out that list and
     * its end, then `CodesRoute`'s jump check ([savedRowJump]), which hands a jump to Compose unless the row is fully
     * visible. Then, while TalkBack is on, the delivery: [moveFocusEarly], whose timing function awaits the frame of
     * the jump, or, with no jump, arms its update wait at once (`composed`). Nothing waits for the window focus
     * before the delivery; with the after-save dialog the timing function's window-focus trigger waits for the gain
     * after *OK* (talkback-focus-after-prompt T6). No timeout and no touch check; [cancelFocusMoves] or a newer save
     * drop it. [savedAt] and [savedWall]: the collector saw the save, for the log lines.
     */
    private suspend fun revealSavedRow(id: String, savedAt: Long, savedWall: Long) {
        val ticket = ++savedRowRun
        val list = awaitSavedList(id) ?: run {
            Log.d(TAG, "Codes: saved row dropped (cancelled)")
            return
        }
        Log.d(TAG, "Codes: list updated after ${SystemClock.elapsedRealtime() - savedAt} ms")
        when (savedRowPlace(list, id, codesQueryNow())) {
            SavedRow.LISTED -> Unit
            SavedRow.HIDDEN_BY_FILTER -> {
                codesQueryClear()                                       // composed with the new list (M2)
                Log.d(TAG, "Codes: saved row hidden by filter, search cleared")
            }
            SavedRow.NOT_FOUND -> {
                Log.d(TAG, "Codes: saved row not found")                // defensive: the wait ensures the id
                return
            }
        }
        awaitFrame()                                                    // the frame that composes the list (talkback-focus-after-prompt §4.2)
        awaitFrameEnd()                                                 // ... has ended: the row is laid out (T2)
        if (ticket != savedRowRun) {
            Log.d(TAG, "Codes: saved row dropped (cancelled)")
            return
        }
        val jump = savedRowJump?.invoke(id) ?: SavedJump.NOT_SHOWN
        when (jump) {
            SavedJump.IN_VIEW -> Log.d(TAG, "Codes: saved row in view")
            SavedJump.JUMP_REQUESTED -> Log.d(TAG, "Codes: jump to saved row")
            SavedJump.NOT_SHOWN -> Log.d(TAG, "Codes: saved row not shown")
        }
        if (touchExploration) {                                         // the delivery (talkback-focus-after-prompt M17, §4.1)
            moveFocusEarly("row (save)", savedAt, savedWall, null, composed = jump != SavedJump.JUMP_REQUESTED) {
                rowFocusTarget(id) to "row (save)"
            }
        }
    }

    /**
     * The first state of the Codes list's full data that contains [id] (talkback-focus-after-prompt M15,
     * §6.3): the current state if it holds the row, otherwise the first later one that does; null if
     * [cancelFocusMoves] or a newer wait ended it. No timeout.
     */
    private suspend fun awaitSavedList(id: String): List<CodeItem>? {
        stopSavedRowWait()                                            // one wait at a time
        val stop = CompletableDeferred<Unit>()
        savedRowStop = stop
        return try {
            coroutineScope {
                val next = async { codesVm.items.filterNotNull().first { l -> l.any { it.entity.id == id } } }
                select<List<CodeItem>?> {
                    next.onAwait { it }
                    stop.onAwait { null }
                }.also { next.cancel() }
            }
        } finally {
            if (savedRowStop === stop) savedRowStop = null
        }
    }

    /** Ends a pending wait of [awaitSavedList] with no move: [cancelFocusMoves] or a newer wait (talkback-focus-after-prompt M15). */
    private fun stopSavedRowWait() {
        savedRowStop?.complete(Unit)
        savedRowStop = null
    }

    /**
     * Background or the Codes list left (talkback-focus-after-prompt M16, §4.1): drops an early move still waiting
     * in [awaitFocusMoveReady] for the window focus or Compose's update, and ends the save's wait for its row
     * ([stopSavedRowWait]) and a save waiting for its frame before the jump check ([savedRowRun], saved-code-in-view M7).
     * Accepted limitation (M16): a cancel between a prompt's success and the delivery finds no wait; that move then
     * runs after the return, at the first update once the window has focus again.
     */
    private fun cancelFocusMoves() {
        windowFocusBack?.complete(null)
        windowFocusBack = null
        contentUpdate?.complete(null)
        contentUpdate = null
        contentUpdateArmed = false
        stopSavedRowWait()
        savedRowRun++
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncoming(intent)
    }

    /**
     * A share of pictures (totp-codes §7.7, T32) or a link handed over by [LinkActivity] through the
     * [ReceivedInbox] (T33): read only when [mayReceive] allows it, i.e. no gate would be shown and TOTP
     * codes are on (setup-settings-info-tabs T5); otherwise it is dropped and nothing is read. A relaunch
     * from the recents screen repeats an old base intent and is ignored. The URIs and the link are never logged.
     */
    private fun handleIncoming(intent: Intent) {
        if ((intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return
        // onNewIntent runs before onResume, so a share right after the lock was removed is dropped (§3.1).
        deviceSecure = readDeviceSecure()
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val uris = sharedUris(intent) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)?.let { listOf(it) }
                }
                if (mayReceive()) addVm.receivePictures(uris, TotpChannel.SHARED_IMAGE)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val uris = sharedUris(intent) { intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java) }
                if (mayReceive()) addVm.receivePictures(uris, TotpChannel.SHARED_IMAGE)
            }
            ACTION_RECEIVED_LINK -> {
                // Only LinkActivity fills the inbox, so this action from another app finds nothing.
                val text = appContainer.receivedInbox.takeLink() ?: return
                if (mayReceive()) addVm.receiveLink(text)
            }
            // KeltKey's notification (app-check-on-use T10): only its random token names a pending list, so this
            // action from another app opens nothing. Not mayReceive: the check does not depend on TOTP codes.
            AppCheckNotifier.ACTION_APP_CHECK -> {
                val gate = gateName(gateScreen(gates))
                if (gate != null) {
                    Log.i(TAG, "AppCheck: Check dropped ($gate)")
                } else {
                    appCheckVm.open(intent.getStringExtra(AppCheckNotifier.EXTRA_CHECK_TOKEN))
                }
            }
        }
    }

    /**
     * The URIs of a share: [stream] (the [Intent.EXTRA_STREAM] read), else the clip data. The share comes
     * from another app and is untrusted: unparcelling its extras can throw (an unknown `Parcelable` gives
     * `BadParcelableException`), and such a share counts as one without pictures instead of crashing KeltKey.
     */
    private fun sharedUris(intent: Intent, stream: () -> List<Uri>?): List<Uri> =
        try {
            stream() ?: clipUris(intent)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Receive: share extras unreadable (${e.javaClass.simpleName})")
            emptyList()
        }

    /** The URIs of [intent]'s clip data, for a share without [Intent.EXTRA_STREAM]. */
    private fun clipUris(intent: Intent): List<Uri> {
        val clip = intent.clipData ?: return emptyList()
        return (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
    }

    /**
     * Whether received input may be read (totp-codes M26): dropped while a gate screen would be shown or
     * TOTP codes are off, each with an INFO log naming the reason (setup-settings-info-tabs T5, §3.1).
     */
    private fun mayReceive(): Boolean {
        val reason = gateName(gateScreen(gates)) ?: if (totpEnabled) null else "TOTP codes turned off"
        if (reason != null) Log.i(TAG, "Receive: dropped ($reason)")
        return reason == null
    }

    /** The log name of a gate screen, null for anything else. */
    private fun gateName(screen: AppScreen?): String? = when (screen) {
        AppScreen.INSECURE_NOTICE -> "insecure notice"
        AppScreen.TEE_GATE -> "TEE gate"
        AppScreen.NO_CREDENTIAL_MANAGER -> "no Credential Manager"
        AppScreen.SCREEN_LOCK -> "no screen lock"
        AppScreen.WELCOME -> "Welcome not accepted"
        AppScreen.SETUP -> "setup not finished"
        else -> null
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        windowFocused = hasFocus
        if (hasFocus) {
            windowFocusBack?.complete(SystemClock.elapsedRealtime())   // the timing function's window-focus trigger (talkback-focus-after-prompt T6, §4.1)
            windowFocusBack = null
        }
        if (hasFocus) appContainer.codeClipboard.tryClear(System.currentTimeMillis(), focused = true)
    }

    override fun onDestroy() {
        getSystemService(AccessibilityManager::class.java).removeTouchExplorationStateChangeListener(touchExplorationListener)
        super.onDestroy()
    }

    override fun onStop() {
        super.onStop()
        // The background closes every open row (M15); a rotation does not (§8.2). The add, check and
        // result screens stay, so the user can enter the code at the site and come back
        // (strongbox-self-test M13), except that an entry still holding its secret is discarded while
        // no prompt runs (strongbox-self-test R3.2, T9).
        if (!isChangingConfigurations) {
            codesVm.closeOpen()
            cancelFocusMoves()                          // talkback-focus-after-prompt §4
            addVm.backgrounded(promptRunning = confirming?.isActive == true)
        }
    }

    override fun onResume() {
        super.onResume()
        readScreenLock()                                // a return from the screen-lock settings (setup-settings-info-tabs M3)
        acceptance = appContainer.settings.welcomeAcceptance
        setupDone = appContainer.settings.providerSetupDone
        providerState = readProviderState()             // never changes `requested` itself; the gate effect does (T2)
        noteSetup()
        readCameraPermission()                          // a return from the settings shows the preview
        notificationsOn = appContainer.appCheckNotifier.isOn()        // a return from the notification settings (T11)
        notificationsPrompted = appContainer.settings.notificationsPrompted
        iconOfferVm.resumed()                           // decides the icon Snackbar at every resume (network-on-request M2, §3.2)
    }

    /** The Settings switch and *Download* with the ticked box in the tap confirmation (network-on-request M3, §4.1). */
    private fun updateConfirmIconTapDownloads(on: Boolean) {
        appContainer.settings.confirmIconTapDownloads = on
        confirmIconTapDownloads = on
        Log.i(TAG, "Settings: icon tap confirmation turned ${if (on) "on" else "off"}")
    }

    /**
     * Reads [deviceSecure] and, only while it is false, whether any entry is stored, for the screen-lock
     * gate's keys-destroyed note (setup-settings-info-tabs M3, T10, §5.1). Trashed entries count, because
     * their keys are destroyed too. A failed read shows no note; the gate still is.
     */
    private fun readScreenLock() {
        deviceSecure = readDeviceSecure()
        if (deviceSecure) return
        val container = appContainer
        lifecycleScope.launch {
            entriesExist = try {
                withContext(Dispatchers.IO) { container.repository.hasAny() || container.totpRepository.hasAny() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "MainActivity: cannot read whether entries exist (${e.javaClass.simpleName})")
                false
            }
        }
    }

    /**
     * Whether the phone has a screen lock (setup-settings-info-tabs M3, §3.1). Without a KeyguardManager
     * it counts as set, so such a phone is not locked out; the Keystore still refuses keys without a lock.
     * A change against [deviceSecure] is logged.
     */
    private fun readDeviceSecure(): Boolean {
        val keyguard = getSystemService(KeyguardManager::class.java)
        val secure = if (keyguard == null) {
            Log.e(TAG, "MainActivity: no KeyguardManager; assuming a screen lock")
            true
        } else {
            keyguard.isDeviceSecure
        }
        if (secure != deviceSecure) Log.i(TAG, if (secure) "MainActivity: screen lock set" else "MainActivity: no screen lock")
        return secure
    }

    /**
     * *Set screen lock* (setup-settings-info-tabs M3, §5.1): Android's screen-lock picker, else the
     * security settings. Both failures are recoverable: the gate stays and its text says what is needed.
     */
    private fun openScreenLockSettings() {
        try {
            startActivity(Intent(DevicePolicyManager.ACTION_SET_NEW_PASSWORD))
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "MainActivity: no screen-lock picker; opening the security settings")
            try {
                startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
            } catch (e2: ActivityNotFoundException) {
                Log.e(TAG, "MainActivity: no security settings either")   // the gate stays; its text says what is needed
            }
        }
    }

    /**
     * Stores *setup done* once KeltKey is seen turned on while a current acceptance exists
     * (setup-settings-info-tabs T1, R2.3); runs after every read of the provider status.
     */
    private fun noteSetup() {
        if (!setupDone && acceptance != null && providerState == ProviderState.Enabled) {
            appContainer.settings.providerSetupDone = true
            setupDone = true
            Log.i(TAG, "MainActivity: provider setup done")
        }
    }

    private fun readCameraPermission(): CameraPermission {
        val state = cameraPermission(
            granted = checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
            asked = appContainer.totpSettings.cameraAsked,
            showRationale = shouldShowRequestPermissionRationale(Manifest.permission.CAMERA),
        )
        camera = state
        return state
    }

    /**
     * *Turn on notifications* (app-check-on-use M7, T11): Android's permission dialog while Android still shows it,
     * else Android's notification settings for KeltKey.
     */
    private fun turnOnNotifications() {
        val action = notificationsAction(
            granted = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
            requested = appContainer.settings.notificationsRequested,
            showRationale = shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS),
        )
        when (action) {
            NotificationsAction.REQUEST -> {
                appContainer.settings.notificationsRequested = true
                notificationsRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            NotificationsAction.OPEN_SETTINGS -> openNotificationSettings()
        }
    }

    /**
     * Android's notification settings for KeltKey, which also show the channel `app_checks` (app-check-on-use §8),
     * else the App info screen; if neither opens, nothing happens and the status row stays.
     */
    private fun openNotificationSettings() {
        try {
            startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
        } catch (e: ActivityNotFoundException) {
            try {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri()))
            } catch (e2: ActivityNotFoundException) {
                Log.w(TAG, "MainActivity: no notification settings to open")
            }
        }
    }

    /** *Open camera settings* (M35): Android's App info screen for KeltKey, else the Settings app. */
    private fun openCameraSettings() {
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri()))
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "MainActivity: no App info screen; opening Settings")
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun readProviderState(): ProviderState {
        // Returns null rather than throwing when the service is not registered (design §14.5).
        val cm = getSystemService(CredentialManager::class.java)
        if (cm == null) {
            Log.e(TAG, "MainActivity: this phone has no Credential Manager service")
            return ProviderState.NoCredentialManager
        }
        return try {
            val component = ComponentName(this, KeltKeyCredentialProviderService::class.java)
            if (cm.isEnabledCredentialProviderService(component)) ProviderState.Enabled else ProviderState.Disabled
        } catch (e: Exception) {
            Log.w(TAG, "MainActivity: provider status check failed", e)
            ProviderState.Unknown
        }
    }

    private fun openProviderSettings() {
        // Literal action string: Settings.ACTION_CREDENTIAL_PROVIDER is public only from API 35,
        // but the screen exists on Android 14 (minSdk 34). The literal avoids an InlinedApi lint error.
        val intent = Intent("android.settings.CREDENTIAL_PROVIDER").setData("package:$packageName".toUri())
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            settingsFallbackShown = true
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private companion object {
        const val TAG = "KeltKey"

        /** The early move looks for its target in at most this many frames (talkback-focus-after-prompt T6, §4.1). */
        const val FOCUS_TARGET_FRAMES = 10

        /** The ticked choices of a code's icon offer (M48): domain first, then the one download. */
        fun applyIconOffer(container: AppContainer, offer: IconOffer, download: Boolean, setDomain: Boolean) {
            val domain = offer.domain?.takeIf { setDomain }
            container.faviconService.applyCodeIconOffer(
                entryId = offer.id,
                imageUrl = offer.imageUrl,
                iconHost = offer.iconHost,
                download = download,
                setDomain = domain?.let { d -> suspend { container.totpRepository.setDomain(offer.id, d) } },
                store = { container.totpRepository.setIcon(offer.id, it) },
            )
        }
    }
}
