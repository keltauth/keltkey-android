package app.keltkey.ui.onboarding

import app.keltkey.data.StartView
import app.keltkey.keystore.TeeGateState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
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
 * gate order TEE gate (tee-hardware-gate M4, T8) → blocking screen without a Credential Manager → screen lock → Welcome →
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
                    TeeGateState.entries.map { tee -> Gates(deviceSecure, accepted, provider, setupDone, tee) }
                }
            }
        }
    }

    /** Every combination with the TEE gate open: the other gates' expectations hold for these. */
    private val allGates = everyGates.filter { it.tee == TeeGateState.OPEN }

    /** The gates' inputs once all gates are passed. */
    private val passed = allGates.filter { gateScreen(it) == null }

    @Test
    fun whileTheTeeGateIsNotOpenItComesBeforeEveryOtherGate() {
        for (g in everyGates.filter { it.tee != TeeGateState.OPEN }) {
            assertEquals(g.toString(), AppScreen.TEE_GATE, gateScreen(g))
            assertEquals(g.toString(), AppScreen.TEE_GATE, startScreen(g))
            for (requested in AppScreen.entries) {
                assertEquals("$requested $g", AppScreen.TEE_GATE, shownScreen(requested, g))
            }
        }
    }

    @Test
    fun withoutACredentialManagerTheGateIsTheBlockingScreen() {
        for (g in allGates.filter { it.provider == ProviderState.NoCredentialManager }) {
            assertEquals(g.toString(), AppScreen.NO_CREDENTIAL_MANAGER, gateScreen(g))
            assertEquals(g.toString(), AppScreen.NO_CREDENTIAL_MANAGER, startScreen(g))
        }
    }

    @Test
    fun withACredentialManagerButNoScreenLockTheGateIsTheScreenLockGate() {
        for (g in allGates.filter { !it.deviceSecure && it.provider != ProviderState.NoCredentialManager }) {
            assertEquals(g.toString(), AppScreen.SCREEN_LOCK, gateScreen(g))
            assertEquals(g.toString(), AppScreen.SCREEN_LOCK, startScreen(g))
        }
    }

    @Test
    fun withACredentialManagerButNoAcceptanceTheGateIsTheWelcomePage() {
        for (provider in present) {
            for (setupDone in booleans) {
                val g = Gates(deviceSecure = true, accepted = false, provider, setupDone, TeeGateState.OPEN)
                assertEquals(g.toString(), AppScreen.WELCOME, gateScreen(g))
                assertEquals(g.toString(), AppScreen.WELCOME, startScreen(g))
            }
        }
    }

    @Test
    fun afterAcceptanceWhileSetupIsPendingTheGateIsTheSetupStep() {
        for (provider in notOn) {
            val g = Gates(deviceSecure = true, accepted = true, provider, setupDone = false, TeeGateState.OPEN)
            assertEquals(g.toString(), AppScreen.SETUP, gateScreen(g))
            assertEquals(g.toString(), AppScreen.SETUP, startScreen(g))
        }
    }

    @Test
    fun onceAllGatesArePassedTheStartIsTheMainScreen() {
        for (setupDone in booleans) {
            val g = Gates(deviceSecure = true, accepted = true, ProviderState.Enabled, setupDone, TeeGateState.OPEN)
            assertNull(g.toString(), gateScreen(g))
            assertEquals(g.toString(), AppScreen.MAIN, startScreen(g))
        }
        for (provider in notOn) {
            val g = Gates(deviceSecure = true, accepted = true, provider, setupDone = true, TeeGateState.OPEN)
            assertNull(g.toString(), gateScreen(g))
            assertEquals(g.toString(), AppScreen.MAIN, startScreen(g))
        }
    }

    @Test
    fun aFreshStartNeverOpensTheInfoPage() {
        for (g in everyGates) assertNotEquals(g.toString(), AppScreen.INFO, startScreen(g))
    }

    @Test
    fun whileAGateAppliesEveryRequestedScreenShowsTheGate() {
        for (g in allGates) {
            val gate = gateScreen(g) ?: continue
            for (requested in AppScreen.entries) {
                assertEquals("$requested $g", gate, shownScreen(requested, g))
            }
        }
    }

    @Test
    fun aRequestedGateScreenOnceAllArePassedShowsTheMainScreen() {
        for (g in passed) {
            for (requested in AppScreen.entries.filter(::isGate)) {
                assertEquals("$requested $g", AppScreen.MAIN, shownScreen(requested, g))
            }
        }
    }

    @Test
    fun onceAllGatesArePassedTheInfoPageAndTheMainScreenAreShownAsRequested() {
        for (g in passed) {
            for (requested in listOf(AppScreen.INFO, AppScreen.MAIN)) {
                assertEquals("$requested $g", requested, shownScreen(requested, g))
            }
        }
    }

    @Test
    fun everyScreenButInfoAndMainIsAGate() {
        for (screen in AppScreen.entries) {
            assertEquals(screen.toString(), screen != AppScreen.INFO && screen != AppScreen.MAIN, isGate(screen))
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
