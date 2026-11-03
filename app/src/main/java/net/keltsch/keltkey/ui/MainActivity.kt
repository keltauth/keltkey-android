package net.keltsch.keltkey.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.credentials.CredentialManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.biometric.BiometricPrompt
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.keltsch.keltkey.AppContainer
import net.keltsch.keltkey.R
import net.keltsch.keltkey.appContainer
import net.keltsch.keltkey.authenticator.AuthenticatorException
import net.keltsch.keltkey.authenticator.AuthenticatorException.Reason
import net.keltsch.keltkey.data.Acceptance
import net.keltsch.keltkey.data.CredentialEntity
import net.keltsch.keltkey.data.FOREGROUND_TICK_MILLIS
import net.keltsch.keltkey.data.TotpChannel
import net.keltsch.keltkey.data.TotpEntity
import net.keltsch.keltkey.data.displayUser
import net.keltsch.keltkey.provider.BiometricAuth
import net.keltsch.keltkey.provider.KeltKeyCredentialProviderService
import net.keltsch.keltkey.provider.ProviderErrors
import net.keltsch.keltkey.totp.PendingEntry
import net.keltsch.keltkey.totp.TotpKeyException
import net.keltsch.keltkey.ui.codes.AddCodeViewModel
import net.keltsch.keltkey.ui.codes.CameraPermission
import net.keltsch.keltkey.ui.codes.CodeItem
import net.keltsch.keltkey.ui.codes.CodesRoute
import net.keltsch.keltkey.ui.codes.IconOffer
import net.keltsch.keltkey.ui.codes.CodesViewModel
import net.keltsch.keltkey.ui.codes.TapResult
import net.keltsch.keltkey.ui.codes.cameraPermission
import net.keltsch.keltkey.ui.codes.pendingName
import net.keltsch.keltkey.ui.credentials.CredentialItem
import net.keltsch.keltkey.ui.credentials.CredentialListViewModel
import net.keltsch.keltkey.ui.credentials.CredentialsRoute
import net.keltsch.keltkey.ui.credentials.PasskeyAction
import net.keltsch.keltkey.ui.credentials.ProviderOffCard
import net.keltsch.keltkey.ui.credentials.PromptOutcome
import net.keltsch.keltkey.ui.credentials.requiresBiometric
import net.keltsch.keltkey.ui.onboarding.AppScreen
import net.keltsch.keltkey.ui.onboarding.InfoScreen
import net.keltsch.keltkey.ui.onboarding.InfoTab
import net.keltsch.keltkey.ui.onboarding.MainView
import net.keltsch.keltkey.ui.onboarding.NoCredentialManagerScreen
import net.keltsch.keltkey.ui.onboarding.ProviderState
import net.keltsch.keltkey.ui.onboarding.SetupScreen
import net.keltsch.keltkey.ui.onboarding.WelcomeScreen
import net.keltsch.keltkey.ui.onboarding.backTarget
import net.keltsch.keltkey.ui.onboarding.infoTabFor
import net.keltsch.keltkey.ui.onboarding.showOffBadge
import net.keltsch.keltkey.ui.onboarding.showOffCard
import net.keltsch.keltkey.ui.onboarding.shownScreen
import net.keltsch.keltkey.ui.onboarding.startScreen
import net.keltsch.keltkey.ui.settings.SettingsScreen
import net.keltsch.keltkey.ui.theme.KeltKeyTheme

/**
 * Launcher and provider settings activity: the Welcome gate, the setup step, the Info page, the main
 * screen with its Codes, Passkeys and Settings tabs and their bottom navigation bar
 * (setup-settings-info-tabs M2, M5, T3; totp-codes T14), and the blocking screen for phones without a
 * Credential Manager.
 */
class MainActivity : FragmentActivity() {
    private var acceptance by mutableStateOf<Acceptance?>(null)
    private var providerState by mutableStateOf(ProviderState.Disabled)

    /** Whether setup was done (setup-settings-info-tabs T1): read in [onCreate] and [onResume], set by [noteSetup] and the setup step's Continue. */
    private var setupDone by mutableStateOf(false)
    private var settingsFallbackShown by mutableStateOf(false)
    private var sendAttestation by mutableStateOf(true)

    /** The foreground loop's wall-clock tick (passkey-trash T5). */
    private var now by mutableLongStateOf(System.currentTimeMillis())
    private var confirming: Job? = null

    /**
     * Whether the window has focus: KeltKey can read the clip description, and so clear its own clip,
     * only then (totp-codes T17, §9). Set in [onWindowFocusChanged] before it calls `tryClear`.
     */
    private var windowFocused by mutableStateOf(false)

    /**
     * The camera permission as the camera screen sees it (totp-codes T21): computed at each "+" and
     * *Use camera instead*, in [onResume] (a return from the settings) and when a request's result
     * arrives, so the camera screen never waits for an `onResume` after the dialog.
     */
    private var camera by mutableStateOf(CameraPermission.NOT_GRANTED)

    /** Activity-scoped (totp-codes §11.1), so prompts and lifecycle callbacks reach the instance the composition reads. */
    private val codesVm: CodesViewModel by viewModels {
        viewModelFactory { initializer { CodesViewModel(appContainer.totpRepository, appContainer.totpKeyStore, appContainer.faviconService) } }
    }

    /** Activity-scoped as [codesVm] (§11.1): `onStop`, the check prompt and `FLAG_SECURE` reach it. */
    private val addVm: AddCodeViewModel by viewModels {
        viewModelFactory {
            initializer {
                // The container, not the activity, so the view model never holds a destroyed activity.
                val container = appContainer
                AddCodeViewModel(
                    container.totpImporter,
                    container.totpSettings,
                    readPicture = container.qrImageReader::read,
                    ownPackage = packageName,
                    onSaved = { fetchTypedIcon(container, it) },
                    applyIconOffer = { offer, download, setDomain -> applyIconOffer(container, offer, download, setDomain) },
                )
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = appContainer
        acceptance = container.settings.welcomeAcceptance
        sendAttestation = container.settings.sendAttestation
        setupDone = container.settings.providerSetupDone
        providerState = readProviderState()
        noteSetup()                                     // before mayReceive and startScreen read it (setup-settings-info-tabs R1.4)
        container.totpKeyCleanup.start()                // once per process (totp-codes T10)
        // After acceptance and providerState are read, so a share on a fresh start is not dropped as "Welcome
        // not accepted"; never after a rotation or a process restore, which would read the intent again (§7.7).
        if (savedInstanceState == null) handleIncoming(intent)
        setContent {
            KeltKeyTheme {
                val current = acceptance
                // Computed only without saved state, i.e. on a fresh start (setup-settings-info-tabs M4, T2);
                // after a rotation or a process restore the saved request wins, filtered through shownScreen.
                var requested by rememberSaveable { mutableStateOf(startScreen(current != null, providerState, setupDone)) }
                // Above the screen switch, so a view switch and the Info round trip keep them; saveable, so a
                // rotation keeps them; never persisted, so a fresh start opens Codes, empty and collapsed
                // (totp-codes M13, M36, T13).
                var view by rememberSaveable { mutableStateOf(MainView.CODES) }
                var codesQuery by rememberSaveable { mutableStateOf("") }
                var passkeysQuery by rememberSaveable { mutableStateOf("") }
                var codesTrashExpanded by rememberSaveable { mutableStateOf(false) }
                var passkeysTrashExpanded by rememberSaveable { mutableStateOf(false) }
                // The Info tab (setup-settings-info-tabs T4) and the card's dismissal until the next fresh start (M10, T6).
                var infoTab by rememberSaveable { mutableStateOf(InfoTab.PASSKEYS) }
                var offCardDismissed by rememberSaveable { mutableStateOf(false) }
                // Received pictures or links show the Codes view's result or check screen (§7.7). Keyed on
                // pending as well, for a single code whose import ends before CodesRoute is first composed.
                val received by addVm.received.collectAsStateWithLifecycle()
                val pending by addVm.pending.collectAsStateWithLifecycle()
                val openAfterSave by addVm.openAfterSave.collectAsStateWithLifecycle()
                LaunchedEffect(received != null || pending != null || openAfterSave != null) {
                    if (received != null || pending != null || openAfterSave != null) {
                        requested = AppScreen.MAIN
                        view = MainView.CODES
                    }
                }
                val useStrongBox by container.totpSettings.useStrongBox.collectAsStateWithLifecycle()
                val screen = shownScreen(requested, current != null, providerState, setupDone)
                // While the setup step is shown, the Info page on Passkeys is what follows it (setup-settings-info-tabs T2, R1.5).
                LaunchedEffect(screen) {
                    if (screen == AppScreen.SETUP) {
                        requested = AppScreen.INFO
                        infoTab = InfoTab.PASSKEYS
                    }
                }
                val back = backTarget(screen)
                // FLAG_SECURE exactly while a code is shown (M18, T16): one derived boolean.
                val codeShows by codesVm.showsCode.collectAsStateWithLifecycle()
                val checkCodeShows by addVm.showsCode.collectAsStateWithLifecycle()
                val secure = (screen == AppScreen.MAIN && view == MainView.CODES && codeShows) || checkCodeShows
                DisposableEffect(secure) {
                    if (secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    onDispose { if (secure) window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
                }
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
                // A slot of the three main tabs only (T14); no pager, no swipe between the tabs (totp-codes M12).
                val offBadge = showOffBadge(providerState, setupDone)
                val navigationBar: @Composable () -> Unit = {
                    NavigationBar {
                        NavigationBarItem(
                            selected = view == MainView.CODES,
                            onClick = { view = MainView.CODES },
                            icon = { Icon(painterResource(R.drawable.ic_pin), contentDescription = null) },
                            label = { Text(stringResource(R.string.nav_codes)) },
                        )
                        NavigationBarItem(
                            selected = view == MainView.PASSKEYS,
                            onClick = { view = MainView.PASSKEYS },
                            icon = { Icon(painterResource(R.drawable.ic_passkey), contentDescription = null) },
                            label = { Text(stringResource(R.string.nav_passkeys)) },
                        )
                        NavigationBarItem(
                            selected = view == MainView.SETTINGS,
                            onClick = { view = MainView.SETTINGS },
                            icon = {
                                // Visual only: NavigationBarItem clears the icon slot's semantics when it has a label.
                                BadgedBox(badge = { if (offBadge) Badge() }) {
                                    Icon(Icons.Filled.Settings, contentDescription = null)
                                }
                            },
                            label = {
                                val settings = stringResource(R.string.nav_settings)
                                val spoken = stringResource(R.string.nav_settings_off, stringResource(R.string.product_name))
                                // The badge's announcement (setup-settings-info-tabs M9, R5.1).
                                Text(settings, Modifier.semantics { if (offBadge) contentDescription = spoken })
                            },
                        )
                    }
                }
                // The card above the Codes and Passkeys lists (setup-settings-info-tabs M9, M10, §4).
                val offCard: @Composable () -> Unit = {
                    if (showOffCard(providerState, setupDone, view, offCardDismissed)) {
                        ProviderOffCard(onShowSettings = { view = MainView.SETTINGS }, onDismiss = { offCardDismissed = true })
                    }
                }
                // (i) on every main tab opens the Info tab of the view (setup-settings-info-tabs T4, R2.6).
                val openInfo = {
                    infoTab = infoTabFor(view)
                    requested = AppScreen.INFO
                }
                when (screen) {
                    AppScreen.NO_CREDENTIAL_MANAGER -> NoCredentialManagerScreen()
                    AppScreen.WELCOME -> WelcomeScreen(onContinue = { statement ->
                        acceptance = container.settings.acceptWelcome(statement)
                        Log.i(TAG, "MainActivity: welcome accepted (reference ${container.settings.welcomeReferenceHash})")
                        noteSetup()
                        // While setup is pending, shownScreen shows the setup step first (setup-settings-info-tabs R2.2).
                        infoTab = InfoTab.PASSKEYS
                        requested = AppScreen.INFO
                    })
                    AppScreen.SETUP -> SetupScreen(
                        providerState = providerState,
                        settingsFallbackShown = settingsFallbackShown,
                        onOpenSettings = ::openProviderSettings,
                        onContinue = {
                            // Only offered while the status is unknown (setup-settings-info-tabs M12).
                            container.settings.providerSetupDone = true
                            setupDone = true
                            Log.i(TAG, "MainActivity: provider setup done (status unknown, continued by the user)")
                        },
                    )
                    AppScreen.INFO -> InfoScreen(
                        tab = infoTab,
                        onTabChange = { infoTab = it },
                        // shownScreen shows INFO only while a current acceptance exists (store-accepted-condition-text M4).
                        acceptance = checkNotNull(current) { "Info page shown without acceptance" },
                        // Back returns to the view the page was opened from, or Codes after a fresh start (M36).
                        onBack = { requested = AppScreen.MAIN },
                        onShowCodes = { view = MainView.CODES; requested = AppScreen.MAIN },
                        onShowPasskeys = { view = MainView.PASSKEYS; requested = AppScreen.MAIN },
                    )
                    AppScreen.MAIN -> when (view) {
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
                                onLeave = { if (!isChangingConfigurations) codesVm.closeOpen() },
                                awaitDeleteNowEnded = codesVm::awaitDeleteNowEnded,
                                onRename = codesVm::setDisplayName,
                                onSetDomain = codesVm::setDomain,
                                onRefreshIcon = codesVm::refreshIcon,
                                refreshing = codesRefreshing,
                                onOpenInfo = openInfo,
                                addVm = addVm,
                                onCheckPrompt = ::promptCheck,
                                onCopyCheck = { container.codeClipboard.copy(it.code, it.expiresAt, (it.periodMillis / 1000).toInt()) },
                                cameraPermission = camera,
                                checkCamera = ::readCameraPermission,
                                // Set just before each request, so a later "never asked" and "permanently denied" differ (T21).
                                onCameraRequesting = { container.totpSettings.cameraAsked = true },
                                onOpenCameraSettings = ::openCameraSettings,
                                offCard = offCard,
                                navigationBar = navigationBar,
                            )
                        }
                        MainView.PASSKEYS -> {
                            val vm = viewModel {
                                CredentialListViewModel(container.repository, container.keyStore, container.faviconService)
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
                                onRefreshIcon = vm::refreshIcon,
                                refreshing = refreshing,
                                onOpenInfo = openInfo,
                                query = passkeysQuery,
                                onQueryChange = { passkeysQuery = it },
                                trashExpanded = passkeysTrashExpanded,
                                onToggleTrash = { passkeysTrashExpanded = !passkeysTrashExpanded },
                                offCard = offCard,
                                navigationBar = navigationBar,
                            )
                        }
                        MainView.SETTINGS -> SettingsScreen(
                            providerState = providerState,
                            settingsFallbackShown = settingsFallbackShown,
                            onOpenSettings = ::openProviderSettings,
                            sendAttestation = sendAttestation,
                            onSendAttestationChange = {
                                // One process, so the next registration reads the new value (setup-settings-info-tabs R4.2).
                                container.settings.sendAttestation = it
                                sendAttestation = it
                            },
                            useStrongBox = useStrongBox,
                            onUseStrongBoxChange = { alg, on -> container.totpSettings.setUseStrongBox(alg, on) },
                            onOpenInfo = openInfo,
                            navigationBar = navigationBar,
                        )
                    }
                }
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
     */
    private fun promptCode(item: CodeItem) {
        if (confirming?.isActive == true) return                        // one prompt at a time
        val entity = item.entity
        codesVm.closeOpen()
        confirming = lifecycleScope.launch {
            val mac = try {
                withContext(Dispatchers.IO) { appContainer.totpKeyStore.initMac(entity.keystoreAlias) }
            } catch (e: TotpKeyException) {
                // TotpKeyStore logged it (WARN for a missing key, ERROR otherwise).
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
                return@launch
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ProviderErrors.log("MainActivity", AuthenticatorException(Reason.Internal, "code prompt failed", e))
                return@launch
            }
            // A new code is shown: an earlier copied code is cleared now (M17, R9.3), once focus is back.
            if (codesVm.codeShown(item, authorized)) appContainer.codeClipboard.clearSoon()
        }
    }

    /**
     * The check screen's prompt for its current key (§7.6, T7), under the same single [confirming] guard
     * as every other prompt (T27). The `Mac` is initialised on IO and bound to the prompt; the code is
     * computed after the prompt succeeded, and is dropped if the user left the check screen meanwhile. A
     * missing key ends the check with `code_error_import` (§13); cancel or failure offer *Show code*.
     */
    private fun promptCheck() {
        if (confirming?.isActive == true) return                        // one prompt at a time
        val pending = addVm.pending.value ?: return
        val alias = addVm.checkAlias() ?: return
        val started = addVm.generation
        confirming = lifecycleScope.launch {
            val mac = try {
                withContext(Dispatchers.IO) { appContainer.totpKeyStore.initMac(alias) }
            } catch (e: TotpKeyException) {
                // TotpKeyStore logged it (WARN for a missing key, ERROR otherwise).
                if (addVm.generation != started) return@launch
                if (e.reason == TotpKeyException.Reason.KEY_MISSING) addVm.checkKeyMissing() else addVm.promptFailed()
                return@launch
            }
            val name = pendingName(pending, getString(R.string.code_unnamed))
            val authorized = try {
                BiometricAuth.authenticateMac(
                    this@MainActivity,
                    BiometricPrompt.CryptoObject(mac),
                    title = getString(R.string.code_prompt_title, name),
                    subtitle = pending.userName.ifBlank { getString(R.string.code_unnamed_account) },
                )
            } catch (e: AuthenticatorException) {
                ProviderErrors.log("MainActivity", e)                    // cancel → DEBUG; *Show code* follows
                addVm.promptFailed()
                return@launch
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ProviderErrors.log("MainActivity", AuthenticatorException(Reason.Internal, "check prompt failed", e))
                addVm.promptFailed()
                return@launch
            }
            // A new code is shown: an earlier copied code is cleared now (M17, R9.3), once focus is back.
            if (addVm.codeShown(alias, started, authorized)) appContainer.codeClipboard.clearSoon()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncoming(intent)
    }

    /**
     * A share of pictures (§7.7, T32) or a link handed over by [LinkActivity] through the [ReceivedInbox]
     * (T33): read only when the main screen may show, i.e. the Welcome is accepted and the phone has a
     * Credential Manager (M26); otherwise it is dropped and nothing is read. A relaunch from the recents
     * screen repeats an old base intent and is ignored. The URIs and the link are never logged.
     */
    private fun handleIncoming(intent: Intent) {
        if ((intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return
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
     * Whether received input may be read (totp-codes M26): only when [shownScreen] would show the main screen; while
     * setup is pending it is dropped (setup-settings-info-tabs T5).
     */
    private fun mayReceive(): Boolean = when (shownScreen(AppScreen.MAIN, acceptance != null, providerState, setupDone)) {
        AppScreen.MAIN -> true
        AppScreen.NO_CREDENTIAL_MANAGER -> {
            Log.i(TAG, "Receive: dropped (no Credential Manager)")
            false
        }
        AppScreen.SETUP -> {
            Log.i(TAG, "Receive: dropped (setup not finished)")
            false
        }
        else -> {
            Log.i(TAG, "Receive: dropped (Welcome not accepted)")
            false
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        windowFocused = hasFocus
        if (hasFocus) appContainer.codeClipboard.tryClear(System.currentTimeMillis(), focused = true)
    }

    override fun onStop() {
        super.onStop()
        // The background closes every open row (M15); a rotation does not (§8.2). The add, check and
        // result screens stay, so the user can enter the code at the site and come back (M8).
        if (!isChangingConfigurations) codesVm.closeOpen()
    }

    override fun onResume() {
        super.onResume()
        acceptance = appContainer.settings.welcomeAcceptance
        setupDone = appContainer.settings.providerSetupDone
        providerState = readProviderState()             // never changes `requested` (setup-settings-info-tabs M4)
        noteSetup()
        readCameraPermission()                          // a return from the settings shows the preview
    }

    /**
     * Stores *setup done* once KeltKey is seen turned on while a current acceptance exists
     * (setup-settings-info-tabs T1, R1.4); runs after every read of the provider status.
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

        /** A saved typed entry with a domain gets its site icon fetched once (§7.4, §10.4). */
        fun fetchTypedIcon(container: AppContainer, saved: PendingEntry) {
            val host = saved.domain ?: return
            container.faviconService.fetchOnce(host, saved.id, "Favicon code") { container.totpRepository.setIcon(saved.id, it) }
        }
    }
}
