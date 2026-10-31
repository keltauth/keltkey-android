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
 * The main activity's destinations (welcome-gate-info-page T6). [MAIN] is the Codes or the Passkeys
 * view, chosen by a separate [MainView] (totp-codes T13).
 */
enum class AppScreen { NO_CREDENTIAL_MANAGER, WELCOME, INFO, MAIN }

/** The two views of [AppScreen.MAIN], switched by the navigation bar (totp-codes M12, T13); initially [CODES]. */
enum class MainView { CODES, PASSKEYS }

/**
 * Where a fresh start of the activity opens (M16): the blocking screen without a Credential
 * Manager (M12), the Welcome page before acceptance, the Info page while KeltKey is turned off, and
 * the main screen (its Codes view, totp-codes M12) while it is turned on or its status is unknown (M13).
 */
fun startScreen(accepted: Boolean, provider: ProviderState): AppScreen = when {
    provider == ProviderState.NoCredentialManager -> AppScreen.NO_CREDENTIAL_MANAGER
    !accepted -> AppScreen.WELCOME
    provider == ProviderState.Disabled -> AppScreen.INFO
    else -> AppScreen.MAIN
}

/**
 * What is shown for a requested screen (R2.2, T6). Without a Credential Manager only the blocking
 * screen; without acceptance only Welcome. A restored request for the blocking screen on a phone
 * that has a Credential Manager starts afresh.
 */
fun shownScreen(requested: AppScreen, accepted: Boolean, provider: ProviderState): AppScreen = when {
    provider == ProviderState.NoCredentialManager -> AppScreen.NO_CREDENTIAL_MANAGER
    requested == AppScreen.NO_CREDENTIAL_MANAGER -> startScreen(accepted, provider)
    !accepted -> AppScreen.WELCOME
    requested == AppScreen.WELCOME -> AppScreen.INFO      // accepted elsewhere: the page after Continue
    else -> requested
}

/** The target of system back, or null for the default (leave the app / the route's own handler). */
fun backTarget(shown: AppScreen): AppScreen? = when (shown) {
    AppScreen.NO_CREDENTIAL_MANAGER -> null
    AppScreen.WELCOME -> null
    AppScreen.INFO -> AppScreen.MAIN                      // the view it was opened from (totp-codes M36)
    AppScreen.MAIN -> null
}

/** Setup is open unless KeltKey is known to be turned on (M10). */
fun setupExpandedByDefault(state: ProviderState): Boolean = state != ProviderState.Enabled

/** Where the Info page scrolls (welcome-gate-info-page M14, M15, T23). */
enum class InfoScroll { SETUP, TOP, NONE }

/**
 * The scroll for the provider status [current], given the status this opening of the Info page last
 * acted on ([handled], null if none yet): an opening scrolls to Setup exactly while KeltKey is turned
 * off (M14), not while the status is unknown (M13); turning KeltKey on while the page is shown
 * scrolls to the top (M15); anything else keeps the position.
 */
fun infoScrollTarget(handled: ProviderState?, current: ProviderState): InfoScroll = when {
    handled == null -> if (current == ProviderState.Disabled) InfoScroll.SETUP else InfoScroll.NONE
    handled == current -> InfoScroll.NONE
    current == ProviderState.Enabled -> InfoScroll.TOP
    else -> InfoScroll.NONE
}

/**
 * The scroll value that puts Setup's top at the top of the visible area (T24): [setupY] is Setup's
 * offset inside the scrolling column, below its [topPadding]; both in px.
 */
fun setupScrollOffset(topPadding: Int, setupY: Int): Int = topPadding + setupY

/**
 * The extra bottom padding, in px, that lets [setupScrollOffset] be reached (T25): the content from
 * Setup's top ([setupY]) to the end of the column (the last child's bottom [lastBottom] plus
 * [bottomPadding]) must be at least one [viewport] high. Zero when it already is.
 */
fun bottomFill(viewport: Int, setupY: Int, lastBottom: Int, bottomPadding: Int): Int =
    maxOf(0, viewport - (lastBottom + bottomPadding - setupY))

/**
 * The day of the acceptance moment [millis] in [zone], formatted for [locale] without a time
 * (welcome-gate-info-page M19, T16), e.g. "Oct 16, 2026" for Locale.US.
 */
fun acceptanceDate(millis: Long, zone: ZoneId, locale: Locale): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
        .format(Instant.ofEpochMilli(millis).atZone(zone).toLocalDate())
