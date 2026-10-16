package net.keltsch.keltkey.ui

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.credentials.CredentialManager
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.edit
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
import net.keltsch.keltkey.ui.onboarding.OnboardingScreen
import net.keltsch.keltkey.ui.onboarding.ProviderState
import net.keltsch.keltkey.ui.theme.KeltKeyTheme

/** Launcher and provider settings activity: setup/warnings screen and credential list. */
class MainActivity : FragmentActivity() {
    private val prefs by lazy { getSharedPreferences("ui_prefs", MODE_PRIVATE) }
    private var showOnboarding by mutableStateOf(true)
    private var providerState by mutableStateOf(ProviderState.Unknown)
    private var settingsFallbackShown by mutableStateOf(false)
    private var sendAttestation by mutableStateOf(true)

    /** The foreground loop's wall-clock tick (passkey-trash T5). */
    private var now by mutableLongStateOf(System.currentTimeMillis())
    private var confirming: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOnboarding = !prefs.getBoolean(KEY_ONBOARDING_DONE, false)
        val container = appContainer
        sendAttestation = container.settings.sendAttestation
        setContent {
            KeltKeyTheme {
                if (showOnboarding) {
                    OnboardingScreen(
                        providerState = providerState,
                        settingsFallbackShown = settingsFallbackShown,
                        sendAttestation = sendAttestation,
                        onSendAttestationChange = {
                            // One process, so the next registration reads the new value (R3.4).
                            container.settings.sendAttestation = it
                            sendAttestation = it
                        },
                        onOpenSettings = ::openProviderSettings,
                        onContinue = {
                            prefs.edit { putBoolean(KEY_ONBOARDING_DONE, true) }
                            showOnboarding = false
                        },
                    )
                } else {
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
                        onOpenSetup = { showOnboarding = true },
                    )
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
        providerState = try {
            val cm = getSystemService(CredentialManager::class.java)
            val component = ComponentName(this, KeltKeyCredentialProviderService::class.java)
            when (cm?.isEnabledCredentialProviderService(component)) {
                true -> ProviderState.Enabled
                false -> ProviderState.Disabled
                null -> ProviderState.Unknown
            }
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
        const val KEY_ONBOARDING_DONE = "onboarding_done"
    }
}
