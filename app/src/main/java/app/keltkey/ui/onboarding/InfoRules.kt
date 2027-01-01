package app.keltkey.ui.onboarding

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import app.keltkey.data.StartView
import app.keltkey.keystore.TeeGateState

/**
 * What the app knows about whether KeltKey is turned on (welcome-gate-info-page M11, T8): [Unknown]
 * if the query threw, [NoCredentialManager] if the phone has no Credential Manager service at all.
 */
enum class ProviderState { Enabled, Disabled, Unknown, NoCredentialManager }

/**
 * The main activity's destinations (setup-settings-info-tabs T2; app-check-on-use T11; insecure-build T7). The gate
 * screens [INSECURE_NOTICE], [TEE_GATE], [SCREEN_LOCK], [NO_CREDENTIAL_MANAGER], [WELCOME] and [SETUP] are shown,
 * never requested for their own sake.
 * [NOTIFICATIONS] is the one-time notifications step after the gates, not a gate. [MAIN] is the Passkeys, the Codes
 * or the Settings tab, chosen by a separate [MainView].
 */
enum class AppScreen { INSECURE_NOTICE, TEE_GATE, SCREEN_LOCK, NO_CREDENTIAL_MANAGER, WELCOME, SETUP, NOTIFICATIONS, INFO, MAIN }

/** The tabs of [AppScreen.MAIN], in the order of the navigation bar (setup-settings-info-tabs M7, T3). */
enum class MainView { PASSKEYS, CODES, SETTINGS }

/** The tabs of the Info page, in their order (setup-settings-info-tabs M10, T4). */
enum class InfoTab { KELTKEY, PASSKEYS, CODES }

/**
 * What the gates depend on (setup-settings-info-tabs M2, T2; tee-hardware-gate T8; insecure-build T7).
 * [insecureNotice] is true in the insecure build until its notice is dismissed for the process, always false
 * elsewhere.
 */
data class Gates(
    val deviceSecure: Boolean,
    val accepted: Boolean,
    val provider: ProviderState,
    val setupDone: Boolean,
    val tee: TeeGateState,
    val insecureNotice: Boolean,
)

/**
 * Setup is pending while KeltKey is not known to be on and setup was never done after acceptance
 * (setup-settings-info-tabs M4, M15).
 */
fun setupPending(g: Gates): Boolean =
    g.accepted && !g.setupDone && (g.provider == ProviderState.Disabled || g.provider == ProviderState.Unknown)

/**
 * The first gate that applies, in the order of insecure-build M3, T7 (the insecure notice first),
 * tee-hardware-gate M4 (then the TEE gate) and setup-settings-info-tabs M2 (Credential Manager, screen
 * lock, Welcome, setup), or null once all are passed (T2).
 */
fun gateScreen(g: Gates): AppScreen? = when {
    g.insecureNotice -> AppScreen.INSECURE_NOTICE
    g.tee != TeeGateState.OPEN -> AppScreen.TEE_GATE
    g.provider == ProviderState.NoCredentialManager -> AppScreen.NO_CREDENTIAL_MANAGER
    !g.deviceSecure -> AppScreen.SCREEN_LOCK
    !g.accepted -> AppScreen.WELCOME
    setupPending(g) -> AppScreen.SETUP
    else -> null
}

/**
 * Whether [screen] is a gate screen (setup-settings-info-tabs T2; app-check-on-use T11): everything but
 * [AppScreen.INFO], [AppScreen.MAIN] and the notifications step [AppScreen.NOTIFICATIONS].
 */
fun isGate(screen: AppScreen): Boolean = screen !in setOf(AppScreen.INFO, AppScreen.MAIN, AppScreen.NOTIFICATIONS)

/** The notifications step is pending until it was answered once, and only while notifications are off (app-check-on-use M7, T11). */
fun notificationsStepPending(prompted: Boolean, notificationsOn: Boolean): Boolean = !prompted && !notificationsOn

/** What follows the gates (app-check-on-use T11, overruling setup-settings-info-tabs M6): the step while pending, else MAIN. */
fun afterGates(stepPending: Boolean): AppScreen = if (stepPending) AppScreen.NOTIFICATIONS else AppScreen.MAIN

/**
 * Where a fresh start opens (setup-settings-info-tabs M6, T2; app-check-on-use T11): the first gate, else the
 * notifications step while it is pending, else the main screen. Never INFO.
 */
fun startScreen(g: Gates, stepPending: Boolean): AppScreen = gateScreen(g) ?: afterGates(stepPending)

/**
 * What is shown for [requested] (setup-settings-info-tabs M2, M6, T2; app-check-on-use T11): a gate while one
 * applies; the notifications step only while it is pending; a requested gate screen once all gates are passed
 * shows MAIN.
 */
fun shownScreen(requested: AppScreen, g: Gates, stepPending: Boolean): AppScreen = gateScreen(g) ?: when {
    requested == AppScreen.NOTIFICATIONS -> afterGates(stepPending)
    isGate(requested) -> AppScreen.MAIN
    else -> requested
}

/** The target of system back, or null for the default (leave the app / the route's own handler). */
fun backTarget(shown: AppScreen): AppScreen? = when (shown) {
    AppScreen.INFO -> AppScreen.MAIN                 // the tab it was opened from (setup-settings-info-tabs M10)
    else -> null                                     // a gate or MAIN: leave the app (M4)
}

/** The view after the gates (setup-settings-info-tabs M6, M19): Codes only while TOTP codes are on and chosen. */
fun startView(totpEnabled: Boolean, choice: StartView): MainView =
    if (totpEnabled && choice == StartView.CODES) MainView.CODES else MainView.PASSKEYS

/** The view the main screen shows for [view] (setup-settings-info-tabs M17, T3): never CODES while TOTP codes are off. */
fun shownView(view: MainView, totpEnabled: Boolean): MainView =
    if (!totpEnabled && view == MainView.CODES) MainView.PASSKEYS else view

/** Whether KeltKey's window is secure (totp-codes M18, T16; build-warnings M17, T8). */
fun secureWindow(screen: AppScreen, view: MainView, codeShows: Boolean, checkCodeShows: Boolean, textScreenOpen: Boolean, promptOpen: Boolean) =
    (screen == AppScreen.MAIN && view == MainView.CODES && (codeShows || textScreenOpen)) || checkCodeShows || promptOpen

/** The navigation bar's items, in order (setup-settings-info-tabs M7, M17): Codes only while TOTP codes are on. */
fun navigationViews(totpEnabled: Boolean): List<MainView> =
    listOfNotNull(MainView.PASSKEYS, MainView.CODES.takeIf { totpEnabled }, MainView.SETTINGS)

/**
 * The setup step's Continue: only while the status is unknown and after the user opened the passkey
 * settings from it (setup-settings-info-tabs M15).
 */
fun setupContinueShown(provider: ProviderState, settingsOpened: Boolean): Boolean =
    provider == ProviderState.Unknown && settingsOpened

/** The badge on the Settings item (setup-settings-info-tabs M12); `Disabled` in MAIN implies setup done. */
fun showOffBadge(provider: ProviderState, setupDone: Boolean): Boolean =
    provider == ProviderState.Disabled && setupDone

/**
 * The badge on the Settings item (app-check-on-use M7, T11, overruling setup-settings-info-tabs M12): while the
 * provider is off after setup, or while notifications are off.
 */
fun showSettingsBadge(provider: ProviderState, setupDone: Boolean, notificationsOn: Boolean): Boolean =
    showOffBadge(provider, setupDone) || !notificationsOn

/** What *Turn on notifications* does (app-check-on-use M7, T11). */
enum class NotificationsAction { REQUEST, OPEN_SETTINGS }

/**
 * Android's permission dialog while Android still shows it (never requested, or the rationale is due), else
 * Android's notification settings for KeltKey, also for a granted permission with the app's notifications or the
 * channel turned off (app-check-on-use T11; the pattern of the camera permission).
 */
fun notificationsAction(granted: Boolean, requested: Boolean, showRationale: Boolean): NotificationsAction =
    if (!granted && (!requested || showRationale)) NotificationsAction.REQUEST else NotificationsAction.OPEN_SETTINGS

/** The card above the Passkeys and Codes lists (setup-settings-info-tabs M12, M13, T6). */
fun showOffCard(provider: ProviderState, setupDone: Boolean, view: MainView, dismissed: Boolean): Boolean =
    showOffBadge(provider, setupDone) && view != MainView.SETTINGS && !dismissed

/**
 * [text] split around its only [marker]: the parts before and after it, or null if [marker] is missing or
 * occurs more than once (setup-settings-info-tabs T22). Splits the Codes intro around its Settings link.
 */
fun splitAtMarker(text: String, marker: String): Pair<String, String>? {
    val at = text.indexOf(marker)
    if (at < 0 || text.indexOf(marker, at + marker.length) >= 0) return null
    return text.substring(0, at) to text.substring(at + marker.length)
}

/**
 * The day of the acceptance moment [millis] in [zone], formatted for [locale] without a time
 * (welcome-gate-info-page M19, T16), e.g. "Oct 16, 2026" for Locale.US.
 */
fun acceptanceDate(millis: Long, zone: ZoneId, locale: Locale): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
        .format(Instant.ofEpochMilli(millis).atZone(zone).toLocalDate())
