package net.keltsch.keltkey.ui.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
 * The main activity's navigation rules, the Setup default, the Info page's scroll decision and the
 * acceptance date (welcome-gate-info-page §6.1, T6, T16, T23). What this pins is the gate: without a
 * Credential Manager nothing but the blocking screen is shown (M12), without acceptance nothing but
 * the Welcome page, whatever screen was requested; a fresh start opens the Info page only while
 * KeltKey is turned off (M16), the passkey list while it is turned on or its status is unknown (M13);
 * Setup opens expanded unless KeltKey is known to be turned on (M10); where the Info page scrolls
 * (M14, M15, T24, T25); and the acceptance date (M19).
 */
class InfoRulesTest {

    /** Every provider status that comes with a Credential Manager. */
    private val present = ProviderState.entries - ProviderState.NoCredentialManager

    @Test
    fun aNotAcceptedStartOpensTheWelcomePage() {
        for (provider in present) {
            assertEquals(provider.toString(), AppScreen.WELCOME, startScreen(accepted = false, provider))
        }
    }

    @Test
    fun anAcceptedStartWhileKeltKeyIsOnOpensThePasskeyList() {
        assertEquals(AppScreen.LIST, startScreen(accepted = true, ProviderState.Enabled))
    }

    @Test
    fun anAcceptedStartWithAnUnknownStatusOpensThePasskeyList() {
        assertEquals(AppScreen.LIST, startScreen(accepted = true, ProviderState.Unknown))
    }

    @Test
    fun anAcceptedStartWhileKeltKeyIsOffOpensTheInfoPage() {
        assertEquals(AppScreen.INFO, startScreen(accepted = true, ProviderState.Disabled))
    }

    @Test
    fun withoutACredentialManagerTheStartIsTheBlockingScreen() {
        for (accepted in listOf(false, true)) {
            assertEquals(
                accepted.toString(),
                AppScreen.NO_CREDENTIAL_MANAGER,
                startScreen(accepted, ProviderState.NoCredentialManager),
            )
        }
    }

    @Test
    fun withoutAcceptanceEveryRequestedScreenShowsTheWelcomePage() {
        for (requested in AppScreen.entries) {
            for (provider in present) {
                assertEquals("$requested $provider", AppScreen.WELCOME, shownScreen(requested, accepted = false, provider))
            }
        }
    }

    @Test
    fun withoutACredentialManagerEveryScreenShowsTheBlockingScreen() {
        for (requested in AppScreen.entries) {
            for (accepted in listOf(false, true)) {
                assertEquals(
                    "$requested $accepted",
                    AppScreen.NO_CREDENTIAL_MANAGER,
                    shownScreen(requested, accepted, ProviderState.NoCredentialManager),
                )
            }
        }
    }

    @Test
    fun aRestoredBlockingScreenWithACredentialManagerStartsAfresh() {
        assertEquals(AppScreen.LIST, shownScreen(AppScreen.NO_CREDENTIAL_MANAGER, accepted = true, ProviderState.Enabled))
        assertEquals(AppScreen.LIST, shownScreen(AppScreen.NO_CREDENTIAL_MANAGER, accepted = true, ProviderState.Unknown))
        assertEquals(AppScreen.INFO, shownScreen(AppScreen.NO_CREDENTIAL_MANAGER, accepted = true, ProviderState.Disabled))
        assertEquals(AppScreen.WELCOME, shownScreen(AppScreen.NO_CREDENTIAL_MANAGER, accepted = false, ProviderState.Enabled))
    }

    @Test
    fun aWelcomePageRequestedAfterAcceptanceShowsTheInfoPage() {
        for (provider in present) {
            assertEquals(provider.toString(), AppScreen.INFO, shownScreen(AppScreen.WELCOME, accepted = true, provider))
        }
    }

    @Test
    fun afterAcceptanceEveryOtherScreenIsShownAsRequested() {
        for (requested in listOf(AppScreen.INFO, AppScreen.LIST)) {
            for (provider in present) {
                assertEquals("$requested $provider", requested, shownScreen(requested, accepted = true, provider))
            }
        }
    }

    @Test
    fun backOnTheBlockingScreenLeavesTheApp() {
        assertNull(backTarget(AppScreen.NO_CREDENTIAL_MANAGER))
    }

    @Test
    fun backOnTheWelcomePageTakesTheDefaultPath() {
        assertNull(backTarget(AppScreen.WELCOME))
    }

    @Test
    fun backOnTheInfoPageShowsThePasskeyList() {
        assertEquals(AppScreen.LIST, backTarget(AppScreen.INFO))
    }

    @Test
    fun backOnThePasskeyListIsLeftToTheRoute() {
        assertNull(backTarget(AppScreen.LIST))
    }

    @Test
    fun setupIsCollapsedByDefaultWhenKeltKeyIsTurnedOn() {
        assertFalse(setupExpandedByDefault(ProviderState.Enabled))
    }

    @Test
    fun setupIsExpandedByDefaultWhenKeltKeyIsTurnedOff() {
        assertTrue(setupExpandedByDefault(ProviderState.Disabled))
    }

    @Test
    fun setupIsExpandedByDefaultWhenTheStatusIsUnknown() {
        assertTrue(setupExpandedByDefault(ProviderState.Unknown))
    }

    @Test
    fun anOpeningWhileKeltKeyIsOffScrollsToSetup() {
        assertEquals(InfoScroll.SETUP, infoScrollTarget(null, ProviderState.Disabled))
    }

    @Test
    fun anOpeningWhileKeltKeyIsOnDoesNotScroll() {
        assertEquals(InfoScroll.NONE, infoScrollTarget(null, ProviderState.Enabled))
    }

    @Test
    fun anOpeningWithAnUnknownStatusDoesNotScroll() {
        assertEquals(InfoScroll.NONE, infoScrollTarget(null, ProviderState.Unknown))
    }

    @Test
    fun anUnchangedStatusNeverScrolls() {
        for (state in ProviderState.entries) {
            assertEquals(state.toString(), InfoScroll.NONE, infoScrollTarget(state, state))
        }
    }

    @Test
    fun turningKeltKeyOnScrollsToTheTop() {
        assertEquals(InfoScroll.TOP, infoScrollTarget(ProviderState.Disabled, ProviderState.Enabled))
        assertEquals(InfoScroll.TOP, infoScrollTarget(ProviderState.Unknown, ProviderState.Enabled))
    }

    @Test
    fun aChangeBetweenOffAndUnknownKeepsThePosition() {
        assertEquals(InfoScroll.NONE, infoScrollTarget(ProviderState.Disabled, ProviderState.Unknown))
        assertEquals(InfoScroll.NONE, infoScrollTarget(ProviderState.Unknown, ProviderState.Disabled))
    }

    @Test
    fun turningKeltKeyOffKeepsThePosition() {
        assertEquals(InfoScroll.NONE, infoScrollTarget(ProviderState.Enabled, ProviderState.Disabled))
        assertEquals(InfoScroll.NONE, infoScrollTarget(ProviderState.Enabled, ProviderState.Unknown))
    }

    @Test
    fun theSetupOffsetIncludesTheTopPadding() {
        assertEquals(955, setupScrollOffset(topPadding = 55, setupY = 900))
    }

    @Test
    fun aShortRestGetsTheMissingHeightAsFill() {
        // 2000 − (2200 + 55 − 900)
        assertEquals(645, bottomFill(viewport = 2000, setupY = 900, lastBottom = 2200, bottomPadding = 55))
    }

    @Test
    fun aLongEnoughRestGetsNoFill() {
        assertEquals(0, bottomFill(viewport = 2000, setupY = 900, lastBottom = 3000, bottomPadding = 55))
        assertEquals(0, bottomFill(viewport = 2000, setupY = 900, lastBottom = 2845, bottomPadding = 55))  // exactly one viewport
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
}
