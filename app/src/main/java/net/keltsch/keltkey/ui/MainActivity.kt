package net.keltsch.keltkey.ui

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.credentials.CredentialManager
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import net.keltsch.keltkey.appContainer
import net.keltsch.keltkey.provider.KeltKeyCredentialProviderService
import net.keltsch.keltkey.ui.credentials.CredentialListViewModel
import net.keltsch.keltkey.ui.credentials.CredentialsRoute
import net.keltsch.keltkey.ui.onboarding.OnboardingScreen
import net.keltsch.keltkey.ui.onboarding.ProviderState
import net.keltsch.keltkey.ui.theme.KeltKeyTheme

/** Launcher and provider settings activity: setup/warnings screen and credential list. */
class MainActivity : ComponentActivity() {
    private val prefs by lazy { getSharedPreferences("ui_prefs", MODE_PRIVATE) }
    private var showOnboarding by mutableStateOf(true)
    private var providerState by mutableStateOf(ProviderState.Unknown)
    private var settingsFallbackShown by mutableStateOf(false)
    private var sendAttestation by mutableStateOf(true)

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
                    CredentialsRoute(
                        items,
                        onDelete = vm::delete,
                        onRename = vm::setDisplayName,
                        onRefreshIcon = vm::refreshIcon,
                        refreshing = refreshing,
                        onOpenSetup = { showOnboarding = true },
                    )
                }
            }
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
