package net.keltsch.keltkey.ui.onboarding

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * What the app knows about whether KeltKey is turned on (welcome-gate-info-page M11, T8): [Unknown]
 * if the query threw, [NoCredentialManager] if the phone has no Credential Manager service at all.
 */
enum class ProviderState { Enabled, Disabled, Unknown, NoCredentialManager }

/**
 * The main activity's destinations (setup-settings-info-tabs T2). [SETUP] is only ever shown, never
 * requested. [MAIN] is the Codes, the Passkeys or the Settings tab, chosen by a separate [MainView].
 */
enum class AppScreen { NO_CREDENTIAL_MANAGER, WELCOME, SETUP, INFO, MAIN }

/** The three tabs of [AppScreen.MAIN], switched by the navigation bar (setup-settings-info-tabs M5, T3); initially [CODES]. */
enum class MainView { CODES, PASSKEYS, SETTINGS }

/** The tabs of the Info page (setup-settings-info-tabs M8, T4), in the order of the navigation bar. */
enum class InfoTab { CODES, PASSKEYS }

/**
 * Setup is pending while KeltKey is not known to be on and setup was never done after acceptance
 * (setup-settings-info-tabs M2, M12, R1.1).
 */
fun setupPending(accepted: Boolean, provider: ProviderState, setupDone: Boolean): Boolean =
    accepted && !setupDone && (provider == ProviderState.Disabled || provider == ProviderState.Unknown)

/**
 * The setup step's Continue: only while the status is unknown and after the user opened the passkey
 * settings from it (setup-settings-info-tabs M12).
 */
fun setupContinueShown(provider: ProviderState, settingsOpened: Boolean): Boolean =
    provider == ProviderState.Unknown && settingsOpened

/**
 * Where a fresh start of the activity opens (setup-settings-info-tabs M2, M4, M12, T2): the blocking
 * screen without a Credential Manager (welcome-gate-info-page M12), the Welcome page before acceptance
 * (store-accepted-condition-text M4), the Info page while setup is pending (shown as the setup step
 * until setup is done), and the main screen, its Codes tab, otherwise.
 */
fun startScreen(accepted: Boolean, provider: ProviderState, setupDone: Boolean): AppScreen = when {
    provider == ProviderState.NoCredentialManager -> AppScreen.NO_CREDENTIAL_MANAGER
    !accepted -> AppScreen.WELCOME
    setupPending(accepted, provider, setupDone) -> AppScreen.INFO   // shown as SETUP until setup is done
    else -> AppScreen.MAIN
}

/**
 * What is shown for a requested screen (setup-settings-info-tabs M2, M4, M12, T2). Without a Credential
 * Manager only the blocking screen (welcome-gate-info-page M12); without acceptance only Welcome
 * (store-accepted-condition-text M4); while setup is pending only the setup step. A restored request
 * for the blocking screen on a phone that has a Credential Manager starts afresh; a requested Welcome
 * page or setup step after setup shows the Info page.
 */
fun shownScreen(requested: AppScreen, accepted: Boolean, provider: ProviderState, setupDone: Boolean): AppScreen = when {
    provider == ProviderState.NoCredentialManager -> AppScreen.NO_CREDENTIAL_MANAGER
    !accepted -> AppScreen.WELCOME
    setupPending(accepted, provider, setupDone) -> AppScreen.SETUP
    requested == AppScreen.NO_CREDENTIAL_MANAGER -> startScreen(accepted, provider, setupDone)
    requested == AppScreen.WELCOME || requested == AppScreen.SETUP -> AppScreen.INFO
    else -> requested
}

/** The target of system back, or null for the default (leave the app / the route's own handler). */
fun backTarget(shown: AppScreen): AppScreen? = when (shown) {
    AppScreen.NO_CREDENTIAL_MANAGER, AppScreen.WELCOME, AppScreen.SETUP -> null   // leave the app (setup-settings-info-tabs M2)
    AppScreen.INFO -> AppScreen.MAIN                      // the tab it was opened from (totp-codes M36)
    AppScreen.MAIN -> null
}

/** The Info tab (i) opens on from [view] (setup-settings-info-tabs M8, T4, R2.6). */
fun infoTabFor(view: MainView): InfoTab = if (view == MainView.CODES) InfoTab.CODES else InfoTab.PASSKEYS

/** The badge on the Settings item (setup-settings-info-tabs M9, R5.1); `Disabled` in MAIN implies setup done. */
fun showOffBadge(provider: ProviderState, setupDone: Boolean): Boolean =
    provider == ProviderState.Disabled && setupDone

/** The card above the Codes and Passkeys lists (setup-settings-info-tabs M9, M10, R5.2, R5.4, R4.4). */
fun showOffCard(provider: ProviderState, setupDone: Boolean, view: MainView, dismissed: Boolean): Boolean =
    showOffBadge(provider, setupDone) && view != MainView.SETTINGS && !dismissed

/**
 * The day of the acceptance moment [millis] in [zone], formatted for [locale] without a time
 * (welcome-gate-info-page M19, T16), e.g. "Oct 16, 2026" for Locale.US.
 */
fun acceptanceDate(millis: Long, zone: ZoneId, locale: Locale): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
        .format(Instant.ofEpochMilli(millis).atZone(zone).toLocalDate())
