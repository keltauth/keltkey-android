package app.keltkey.ui.onboarding

import app.keltkey.data.StartView
import app.keltkey.keystore.TeeGateState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * The main activity's navigation rules, the setup step's Continue, the Info tab, the "turned off"
 * badge and card, and the acceptance date (setup-settings-info-tabs §3, §10). What this pins is the
 * gate order insecure notice (insecure-build M3, T7) → TEE gate (tee-hardware-gate M4, T8) → blocking screen without a Credential Manager → screen lock → Welcome →
 * setup step, each shown instead of everything after it whatever screen was requested (M2, T2); a fresh start never opens the Info page (M6); the
 * start view is Codes only while TOTP codes are on and chosen, and Codes is never shown or in the
 * navigation bar while they are off (M7, M17, M19, T3); (i) opens the Info tab of the view it came
 * from (M10, T4); the badge and the card show only while KeltKey is turned off after setup, the card
 * never on Settings and never once dismissed (M12, M13); and the acceptance date
 * (welcome-gate-info-page M19); and the split of the Codes intro around its Settings link (T22).
 */
class InfoRulesTest {

    /** Every provider status that comes with a Credential Manager. */
    private val present = ProviderState.entries - ProviderState.NoCredentialManager

    /** The statuses under which setup is pending until it is done (M15). */
    private val notOn = listOf(ProviderState.Disabled, ProviderState.Unknown)

    private val booleans = listOf(false, true)

    /** Every combination of the gates' inputs. */
    private val everyGates = booleans.flatMap { deviceSecure ->
        booleans.flatMap { accepted ->
            ProviderState.entries.flatMap { provider ->
                booleans.flatMap { setupDone ->
                    TeeGateState.entries.flatMap { tee ->
                        booleans.map { notice -> Gates(deviceSecure, accepted, provider, setupDone, tee, notice) }
                    }
                }
            }
        }
    }

    /** Every combination with the insecure notice dismissed and the TEE gate open: the other gates' expectations hold for these. */
    private val allGates = everyGates.filter { !it.insecureNotice && it.tee == TeeGateState.OPEN }

    /** The gates' inputs once all gates are passed. */
    private val passed = allGates.filter { gateScreen(it) == null }

    @Test
    fun whileTheInsecureNoticeIsNotDismissedItComesBeforeEveryOtherGate() {
        for (g in everyGates.filter { it.insecureNotice }) {
            assertEquals(g.toString(), AppScreen.INSECURE_NOTICE, gateScreen(g))
            assertEquals(g.toString(), AppScreen.INSECURE_NOTICE, startScreen(g, false))
            assertEquals(g.toString(), AppScreen.INSECURE_NOTICE, startScreen(g, true))
            for (requested in AppScreen.entries) {
                assertEquals("$requested $g", AppScreen.INSECURE_NOTICE, shownScreen(requested, g, false))
                assertEquals("$requested $g", AppScreen.INSECURE_NOTICE, shownScreen(requested, g, true))
            }
        }
    }

    @Test
    fun whileTheTeeGateIsNotOpenItComesBeforeEveryOtherGate() {
        for (g in everyGates.filter { !it.insecureNotice && it.tee != TeeGateState.OPEN }) {
            assertEquals(g.toString(), AppScreen.TEE_GATE, gateScreen(g))
            assertEquals(g.toString(), AppScreen.TEE_GATE, startScreen(g, false))
            for (requested in AppScreen.entries) {
                assertEquals("$requested $g", AppScreen.TEE_GATE, shownScreen(requested, g, false))
            }
        }
    }

    @Test
    fun withoutACredentialManagerTheGateIsTheBlockingScreen() {
        for (g in allGates.filter { it.provider == ProviderState.NoCredentialManager }) {
            assertEquals(g.toString(), AppScreen.NO_CREDENTIAL_MANAGER, gateScreen(g))
            assertEquals(g.toString(), AppScreen.NO_CREDENTIAL_MANAGER, startScreen(g, false))
        }
    }

    @Test
    fun withACredentialManagerButNoScreenLockTheGateIsTheScreenLockGate() {
        for (g in allGates.filter { !it.deviceSecure && it.provider != ProviderState.NoCredentialManager }) {
            assertEquals(g.toString(), AppScreen.SCREEN_LOCK, gateScreen(g))
            assertEquals(g.toString(), AppScreen.SCREEN_LOCK, startScreen(g, false))
        }
    }

    @Test
    fun withACredentialManagerButNoAcceptanceTheGateIsTheWelcomePage() {
        for (provider in present) {
            for (setupDone in booleans) {
                val g = Gates(deviceSecure = true, accepted = false, provider, setupDone, TeeGateState.OPEN, insecureNotice = false)
                assertEquals(g.toString(), AppScreen.WELCOME, gateScreen(g))
                assertEquals(g.toString(), AppScreen.WELCOME, startScreen(g, false))
            }
        }
    }

    @Test
    fun afterAcceptanceWhileSetupIsPendingTheGateIsTheSetupStep() {
        for (provider in notOn) {
            val g = Gates(deviceSecure = true, accepted = true, provider, setupDone = false, TeeGateState.OPEN, insecureNotice = false)
            assertEquals(g.toString(), AppScreen.SETUP, gateScreen(g))
            assertEquals(g.toString(), AppScreen.SETUP, startScreen(g, false))
        }
    }

    @Test
    fun onceAllGatesArePassedTheStartIsTheMainScreen() {
        for (setupDone in booleans) {
            val g = Gates(deviceSecure = true, accepted = true, ProviderState.Enabled, setupDone, TeeGateState.OPEN, insecureNotice = false)
            assertNull(g.toString(), gateScreen(g))
            assertEquals(g.toString(), AppScreen.MAIN, startScreen(g, false))
        }
        for (provider in notOn) {
            val g = Gates(deviceSecure = true, accepted = true, provider, setupDone = true, TeeGateState.OPEN, insecureNotice = false)
            assertNull(g.toString(), gateScreen(g))
            assertEquals(g.toString(), AppScreen.MAIN, startScreen(g, false))
        }
    }

    @Test
    fun aFreshStartNeverOpensTheInfoPage() {
        for (g in everyGates) assertNotEquals(g.toString(), AppScreen.INFO, startScreen(g, false))
    }

    @Test
    fun whileAGateAppliesEveryRequestedScreenShowsTheGate() {
        for (g in allGates) {
            val gate = gateScreen(g) ?: continue
            for (requested in AppScreen.entries) {
                assertEquals("$requested $g", gate, shownScreen(requested, g, false))
            }
        }
    }

    @Test
    fun aRequestedGateScreenOnceAllArePassedShowsTheMainScreen() {
        for (g in passed) {
            for (requested in AppScreen.entries.filter(::isGate)) {
                assertEquals("$requested $g", AppScreen.MAIN, shownScreen(requested, g, false))
            }
        }
    }

    @Test
    fun onceAllGatesArePassedTheInfoPageAndTheMainScreenAreShownAsRequested() {
        for (g in passed) {
            for (requested in listOf(AppScreen.INFO, AppScreen.MAIN)) {
                assertEquals("$requested $g", requested, shownScreen(requested, g, false))
            }
        }
    }

    @Test
    fun everyScreenButInfoMainAndTheNotificationsStepIsAGate() {
        val notGates = setOf(AppScreen.INFO, AppScreen.MAIN, AppScreen.NOTIFICATIONS)
        for (screen in AppScreen.entries) {
            assertEquals(screen.toString(), screen !in notGates, isGate(screen))
        }
        assertFalse(isGate(AppScreen.NOTIFICATIONS))
    }

    // --- The notifications step and the badge (app-check-on-use T11)

    @Test
    fun theNotificationsStepIsPendingOnlyWhenNotPromptedAndOff() {
        assertTrue(notificationsStepPending(prompted = false, notificationsOn = false))
        assertFalse(notificationsStepPending(prompted = true, notificationsOn = false))
        assertFalse(notificationsStepPending(prompted = false, notificationsOn = true))
        assertFalse(notificationsStepPending(prompted = true, notificationsOn = true))
    }

    @Test
    fun aFreshStartOpensAGateFirstThenTheStepWhilePendingElseMain() {
        for (g in everyGates) {
            val gate = gateScreen(g)
            assertEquals(g.toString(), gate ?: AppScreen.NOTIFICATIONS, startScreen(g, true))
            assertEquals(g.toString(), gate ?: AppScreen.MAIN, startScreen(g, false))
        }
        assertEquals(AppScreen.NOTIFICATIONS, afterGates(true))
        assertEquals(AppScreen.MAIN, afterGates(false))
    }

    @Test
    fun theRequestedStepShowsWhilePendingElseMainAndAGateWhileOneApplies() {
        for (g in everyGates) {
            val gate = gateScreen(g)
            assertEquals(g.toString(), gate ?: AppScreen.NOTIFICATIONS, shownScreen(AppScreen.NOTIFICATIONS, g, true))
            assertEquals(g.toString(), gate ?: AppScreen.MAIN, shownScreen(AppScreen.NOTIFICATIONS, g, false))
        }
        for (g in passed) {
            for (requested in listOf(AppScreen.INFO, AppScreen.MAIN)) {
                assertEquals("$requested $g", requested, shownScreen(requested, g, true))
            }
        }
    }

    @Test
    fun theSettingsBadgeShowsWhileTheProviderIsOffAfterSetupOrNotificationsAreOff() {
        for (provider in ProviderState.entries) {
            for (setupDone in booleans) {
                assertTrue("$provider $setupDone", showSettingsBadge(provider, setupDone, notificationsOn = false))
                assertEquals(
                    "$provider $setupDone",
                    showOffBadge(provider, setupDone),
                    showSettingsBadge(provider, setupDone, notificationsOn = true),
                )
            }
        }
        assertTrue(showSettingsBadge(ProviderState.Disabled, setupDone = true, notificationsOn = true))
        assertFalse(showSettingsBadge(ProviderState.Enabled, setupDone = true, notificationsOn = true))
    }

    @Test
    fun turnOnNotificationsRequestsWhileAndroidStillAsksElseOpensTheSettings() {
        assertEquals(NotificationsAction.REQUEST, notificationsAction(granted = false, requested = false, showRationale = false))
        assertEquals(NotificationsAction.REQUEST, notificationsAction(granted = false, requested = false, showRationale = true))
        assertEquals(NotificationsAction.REQUEST, notificationsAction(granted = false, requested = true, showRationale = true))
        assertEquals(NotificationsAction.OPEN_SETTINGS, notificationsAction(granted = false, requested = true, showRationale = false))
        for (requested in booleans) {
            for (rationale in booleans) {
                assertEquals(NotificationsAction.OPEN_SETTINGS, notificationsAction(granted = true, requested, rationale))
            }
        }
    }

    @Test
    fun backOnTheInfoPageShowsTheMainScreenAndElsewhereLeavesTheApp() {
        for (screen in AppScreen.entries) {
            if (screen == AppScreen.INFO) assertEquals(AppScreen.MAIN, backTarget(screen))
            else assertNull(screen.toString(), backTarget(screen))
        }
    }

    @Test
    fun theStartViewIsCodesOnlyWithTotpCodesOnAndChosen() {
        assertEquals(MainView.CODES, startView(totpEnabled = true, StartView.CODES))
        assertEquals(MainView.PASSKEYS, startView(totpEnabled = true, StartView.PASSKEYS))
        assertEquals(MainView.PASSKEYS, startView(totpEnabled = false, StartView.CODES))
        assertEquals(MainView.PASSKEYS, startView(totpEnabled = false, StartView.PASSKEYS))
    }

    @Test
    fun whileTotpCodesAreOffCodesIsShownAsPasskeysAndNothingElseChanges() {
        for (view in MainView.entries) {
            assertEquals(view.toString(), view, shownView(view, totpEnabled = true))
            val off = if (view == MainView.CODES) MainView.PASSKEYS else view
            assertEquals(view.toString(), off, shownView(view, totpEnabled = false))
        }
    }

    @Test
    fun theNavigationBarIsPasskeysCodesSettingsWithoutCodesWhileOff() {
        assertEquals(listOf(MainView.PASSKEYS, MainView.CODES, MainView.SETTINGS), navigationViews(totpEnabled = true))
        assertEquals(listOf(MainView.PASSKEYS, MainView.SETTINGS), navigationViews(totpEnabled = false))
    }

    @Test
    fun continueIsShownOnlyForAnUnknownStatusAfterTheSettingsWereOpened() {
        for (provider in ProviderState.entries) {
            for (settingsOpened in booleans) {
                assertEquals(
                    "$provider $settingsOpened",
                    provider == ProviderState.Unknown && settingsOpened,
                    setupContinueShown(provider, settingsOpened),
                )
            }
        }
    }

    @Test
    fun theBadgeShowsOnlyWhileKeltKeyIsOffAfterSetup() {
        for (provider in ProviderState.entries) {
            for (setupDone in booleans) {
                assertEquals(
                    "$provider $setupDone",
                    provider == ProviderState.Disabled && setupDone,
                    showOffBadge(provider, setupDone),
                )
            }
        }
    }

    @Test
    fun theCardShowsOnlyWhileKeltKeyIsOffAfterSetupOffSettingsAndNotDismissed() {
        for (provider in ProviderState.entries) {
            for (setupDone in booleans) {
                for (view in MainView.entries) {
                    for (dismissed in booleans) {
                        assertEquals(
                            "$provider $setupDone $view $dismissed",
                            provider == ProviderState.Disabled && setupDone && view != MainView.SETTINGS && !dismissed,
                            showOffCard(provider, setupDone, view, dismissed),
                        )
                    }
                }
            }
        }
    }

    @Test
    fun theAcceptanceDateIsTheDayInTheGivenZone() {
        val m = Instant.parse("2026-10-16T23:30:00Z").toEpochMilli()
        // Built with the same formatter, so the test does not depend on the JDK's locale data.
        val german = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.GERMANY)
        assertEquals(german.format(LocalDate.of(2026, 10, 17)), acceptanceDate(m, ZoneId.of("Europe/Berlin"), Locale.GERMANY))
        assertEquals(german.format(LocalDate.of(2026, 10, 16)), acceptanceDate(m, ZoneOffset.UTC, Locale.GERMANY))
    }

    @Test
    fun theWindowIsSecureOnTheCodesViewWhileACodeShowsOrTheTextScreenIsOpen() {
        assertTrue(secureWindow(AppScreen.MAIN, MainView.CODES, codeShows = true, checkCodeShows = false, textScreenOpen = false, promptOpen = false))
        assertTrue(secureWindow(AppScreen.MAIN, MainView.CODES, codeShows = false, checkCodeShows = false, textScreenOpen = true, promptOpen = false))
    }

    @Test
    fun theWindowIsSecureWhileACheckCodeShowsOnAnyScreenAndView() {
        for (screen in AppScreen.entries) for (view in MainView.entries) {
            assertTrue(secureWindow(screen, view, codeShows = false, checkCodeShows = true, textScreenOpen = false, promptOpen = false))
        }
    }

    @Test
    fun theTextScreenAloneDoesNotSecureOtherViewsOrScreens() {
        assertFalse(secureWindow(AppScreen.MAIN, MainView.PASSKEYS, codeShows = false, checkCodeShows = false, textScreenOpen = true, promptOpen = false))
        assertFalse(secureWindow(AppScreen.INFO, MainView.CODES, codeShows = false, checkCodeShows = false, textScreenOpen = true, promptOpen = false))
        assertFalse(secureWindow(AppScreen.SCREEN_LOCK, MainView.CODES, codeShows = false, checkCodeShows = false, textScreenOpen = true, promptOpen = false))
    }

    @Test
    fun theWindowIsNotSecureWithNothingShown() {
        for (screen in AppScreen.entries) for (view in MainView.entries) {
            assertFalse(secureWindow(screen, view, codeShows = false, checkCodeShows = false, textScreenOpen = false, promptOpen = false))
        }
    }

    @Test
    fun theWindowIsSecureWhileAPromptIsOpenOnAnyScreenAndView() {
        for (screen in AppScreen.entries) for (view in MainView.entries) {
            assertTrue(secureWindow(screen, view, codeShows = false, checkCodeShows = false, textScreenOpen = false, promptOpen = true))
        }
    }

    @Test
    fun theAcceptanceDateFollowsTheLocaleAndHasNoTime() {
        val m = Instant.parse("2026-10-16T23:30:00Z").toEpochMilli()
        assertEquals("Oct 16, 2026", acceptanceDate(m, ZoneOffset.UTC, Locale.US))
    }

    @Test
    fun splitAtMarkerSplitsAroundTheOnlyMarker() {
        assertEquals("on in " to ".", splitAtMarker("on in \uE000.", "\uE000"))
        assertEquals("" to " rest", splitAtMarker("\uE000 rest", "\uE000"))
        assertEquals("text " to "", splitAtMarker("text \uE000", "\uE000"))
    }

    @Test
    fun splitAtMarkerIsNullWithoutOrWithTwoMarkers() {
        assertNull(splitAtMarker("no marker", "\uE000"))
        assertNull(splitAtMarker("a \uE000 b \uE000 c", "\uE000"))
    }
}
