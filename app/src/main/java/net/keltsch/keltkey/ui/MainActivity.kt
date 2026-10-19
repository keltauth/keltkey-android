package net.keltsch.keltkey.ui

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.credentials.CredentialManager
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import net.keltsch.keltkey.R
import net.keltsch.keltkey.appContainer
import net.keltsch.keltkey.authenticator.AuthenticatorException
import net.keltsch.keltkey.authenticator.AuthenticatorException.Reason
import net.keltsch.keltkey.data.Acceptance
import net.keltsch.keltkey.data.CredentialEntity
import net.keltsch.keltkey.data.FOREGROUND_TICK_MILLIS
import net.keltsch.keltkey.data.displayUser
import net.keltsch.keltkey.provider.BiometricAuth
import net.keltsch.keltkey.provider.KeltKeyCredentialProviderService
import net.keltsch.keltkey.provider.ProviderErrors
import net.keltsch.keltkey.ui.credentials.CredentialItem
import net.keltsch.keltkey.ui.credentials.CredentialListViewModel
import net.keltsch.keltkey.ui.credentials.CredentialsRoute
import net.keltsch.keltkey.ui.credentials.PasskeyAction
import net.keltsch.keltkey.ui.credentials.PromptOutcome
import net.keltsch.keltkey.ui.credentials.requiresBiometric
import net.keltsch.keltkey.ui.onboarding.AppScreen
import net.keltsch.keltkey.ui.onboarding.InfoScreen
import net.keltsch.keltkey.ui.onboarding.NoCredentialManagerScreen
import net.keltsch.keltkey.ui.onboarding.ProviderState
import net.keltsch.keltkey.ui.onboarding.WelcomeScreen
import net.keltsch.keltkey.ui.onboarding.backTarget
import net.keltsch.keltkey.ui.onboarding.shownScreen
import net.keltsch.keltkey.ui.onboarding.startScreen
import net.keltsch.keltkey.ui.theme.KeltKeyTheme

/**
 * Launcher and provider settings activity: the Welcome gate, the Info page, the credential list, and the
 * blocking screen for phones without a Credential Manager.
 */
class MainActivity : FragmentActivity() {
    private var acceptance by mutableStateOf<Acceptance?>(null)
    private var providerState by mutableStateOf(ProviderState.Disabled)
    private var settingsFallbackShown by mutableStateOf(false)
    private var sendAttestation by mutableStateOf(true)

    /** The foreground loop's wall-clock tick (passkey-trash T5). */
    private var now by mutableLongStateOf(System.currentTimeMillis())
    private var confirming: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = appContainer
        acceptance = container.settings.welcomeAcceptance
        sendAttestation = container.settings.sendAttestation
        providerState = readProviderState()
        setContent {
            KeltKeyTheme {
                val current = acceptance
                // Computed only without saved state, i.e. on a fresh start (M16, T6); after a rotation or a
                // process restore the saved request wins, filtered through shownScreen.
                var requested by rememberSaveable { mutableStateOf(startScreen(current != null, providerState)) }
                val screen = shownScreen(requested, current != null, providerState)
                val back = backTarget(screen)
                BackHandler(enabled = back != null) { back?.let { requested = it } }
                when (screen) {
                    AppScreen.NO_CREDENTIAL_MANAGER -> NoCredentialManagerScreen()
                    AppScreen.WELCOME -> WelcomeScreen(onContinue = { statement ->
                        acceptance = container.settings.acceptWelcome(statement)
                        Log.i(TAG, "MainActivity: welcome accepted (reference ${container.settings.welcomeReferenceHash})")
                        requested = AppScreen.INFO
                    })
                    AppScreen.INFO -> InfoScreen(
                        providerState = providerState,
                        settingsFallbackShown = settingsFallbackShown,
                        sendAttestation = sendAttestation,
                        // shownScreen shows INFO only while a current acceptance exists (store-accepted-condition-text M4).
                        acceptance = checkNotNull(current) { "Info page shown without acceptance" },
                        onSendAttestationChange = {
                            // One process, so the next registration reads the new value (R3.4).
                            container.settings.sendAttestation = it
                            sendAttestation = it
                        },
                        onOpenSettings = ::openProviderSettings,
                        onBack = { requested = AppScreen.LIST },
                        onShowPasskeys = { requested = AppScreen.LIST },
                    )
                    AppScreen.LIST -> {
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
                            onOpenInfo = { requested = AppScreen.INFO },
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

    override fun onResume() {
        super.onResume()
        acceptance = appContainer.settings.welcomeAcceptance
        providerState = readProviderState()             // never changes `requested` (M16)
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
    }
}
