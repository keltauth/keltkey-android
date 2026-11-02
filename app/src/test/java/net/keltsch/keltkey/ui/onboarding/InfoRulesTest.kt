package net.keltsch.keltkey.ui.onboarding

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
 * badge and card, and the acceptance date (setup-settings-info-tabs §3, §9). What this pins is the
 * gate: without a Credential Manager nothing but the blocking screen is shown (welcome-gate-info-page
 * M12), without acceptance nothing but the Welcome page, while setup is pending nothing but the setup
 * step, whatever screen was requested (M2, M12, T2); once setup is done a fresh start opens the main
 * screen (M4); (i) opens the Info tab of the view it came from (T4); the badge and the card show only
 * while KeltKey is turned off after setup, the card never on Settings and never once dismissed (M9,
 * M10); and the acceptance date (welcome-gate-info-page M19).
 */
class InfoRulesTest {

    /** Every provider status that comes with a Credential Manager. */
    private val present = ProviderState.entries - ProviderState.NoCredentialManager

    /** The statuses under which setup is pending until it is done (M12). */
    private val notOn = listOf(ProviderState.Disabled, ProviderState.Unknown)

    private val booleans = listOf(false, true)

    @Test
    fun withoutACredentialManagerTheStartIsTheBlockingScreen() {
        for (accepted in booleans) {
            for (setupDone in booleans) {
                assertEquals(
                    "$accepted $setupDone",
                    AppScreen.NO_CREDENTIAL_MANAGER,
                    startScreen(accepted, ProviderState.NoCredentialManager, setupDone),
                )
            }
        }
    }

    @Test
    fun aNotAcceptedStartOpensTheWelcomePage() {
        for (provider in present) {
            for (setupDone in booleans) {
                assertEquals("$provider $setupDone", AppScreen.WELCOME, startScreen(accepted = false, provider, setupDone))
            }
        }
    }

    @Test
    fun anAcceptedStartWhileSetupIsPendingOpensTheInfoPage() {
        for (provider in notOn) {
            assertEquals(provider.toString(), AppScreen.INFO, startScreen(accepted = true, provider, setupDone = false))
        }
    }

    @Test
    fun anAcceptedStartWhileKeltKeyIsOnOpensTheMainScreen() {
        for (setupDone in booleans) {
            assertEquals(setupDone.toString(), AppScreen.MAIN, startScreen(accepted = true, ProviderState.Enabled, setupDone))
        }
    }

    @Test
    fun anAcceptedStartAfterSetupOpensTheMainScreen() {
        for (provider in notOn) {
            assertEquals(provider.toString(), AppScreen.MAIN, startScreen(accepted = true, provider, setupDone = true))
        }
    }

    @Test
    fun withoutACredentialManagerEveryScreenShowsTheBlockingScreen() {
        for (requested in AppScreen.entries) {
            for (accepted in booleans) {
                for (setupDone in booleans) {
                    assertEquals(
                        "$requested $accepted $setupDone",
                        AppScreen.NO_CREDENTIAL_MANAGER,
                        shownScreen(requested, accepted, ProviderState.NoCredentialManager, setupDone),
                    )
                }
            }
        }
    }

    @Test
    fun withoutAcceptanceEveryRequestedScreenShowsTheWelcomePage() {
        for (requested in AppScreen.entries) {
            for (provider in present) {
                for (setupDone in booleans) {
                    assertEquals(
                        "$requested $provider $setupDone",
                        AppScreen.WELCOME,
                        shownScreen(requested, accepted = false, provider, setupDone),
                    )
                }
            }
        }
    }

    @Test
    fun whileSetupIsPendingEveryRequestedScreenShowsTheSetupStep() {
        for (requested in AppScreen.entries) {
            for (provider in notOn) {
                assertEquals(
                    "$requested $provider",
                    AppScreen.SETUP,
                    shownScreen(requested, accepted = true, provider, setupDone = false),
                )
            }
        }
    }

    @Test
    fun theSetupStepIsNeverShownWhileKeltKeyIsOnOrOnceSetupIsDone() {
        for (requested in AppScreen.entries) {
            for (provider in present) {
                for (setupDone in booleans) {
                    if (provider != ProviderState.Enabled && !setupDone) continue
                    assertNotEquals(
                        "$requested $provider $setupDone",
                        AppScreen.SETUP,
                        shownScreen(requested, accepted = true, provider, setupDone),
                    )
                }
            }
        }
    }

    @Test
    fun aWelcomePageOrSetupStepRequestedAfterSetupShowsTheInfoPage() {
        for (requested in listOf(AppScreen.WELCOME, AppScreen.SETUP)) {
            for (provider in present) {
                assertEquals("$requested $provider", AppScreen.INFO, shownScreen(requested, accepted = true, provider, setupDone = true))
            }
            assertEquals(requested.toString(), AppScreen.INFO, shownScreen(requested, accepted = true, ProviderState.Enabled, setupDone = false))
        }
    }

    @Test
    fun aRestoredBlockingScreenWithACredentialManagerStartsAfresh() {
        for (setupDone in booleans) {
            assertEquals(AppScreen.MAIN, shownScreen(AppScreen.NO_CREDENTIAL_MANAGER, accepted = true, ProviderState.Enabled, setupDone))
            assertEquals(AppScreen.WELCOME, shownScreen(AppScreen.NO_CREDENTIAL_MANAGER, accepted = false, ProviderState.Enabled, setupDone))
        }
        for (provider in notOn) {
            assertEquals(AppScreen.MAIN, shownScreen(AppScreen.NO_CREDENTIAL_MANAGER, accepted = true, provider, setupDone = true))
        }
    }

    @Test
    fun afterSetupTheInfoPageAndTheMainScreenAreShownAsRequested() {
        for (requested in listOf(AppScreen.INFO, AppScreen.MAIN)) {
            for (provider in present) {
                for (setupDone in booleans) {
                    if (provider != ProviderState.Enabled && !setupDone) continue
                    assertEquals(
                        "$requested $provider $setupDone",
                        requested,
                        shownScreen(requested, accepted = true, provider, setupDone),
                    )
                }
            }
        }
    }

    @Test
    fun backOnTheBlockingScreenTheWelcomePageAndTheSetupStepLeavesTheApp() {
        assertNull(backTarget(AppScreen.NO_CREDENTIAL_MANAGER))
        assertNull(backTarget(AppScreen.WELCOME))
        assertNull(backTarget(AppScreen.SETUP))
    }

    @Test
    fun backOnTheInfoPageShowsTheMainScreen() {
        assertEquals(AppScreen.MAIN, backTarget(AppScreen.INFO))
    }

    @Test
    fun backOnTheMainScreenIsLeftToTheRoute() {
        assertNull(backTarget(AppScreen.MAIN))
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
    fun infoOpensOnTheTabOfTheView() {
        assertEquals(InfoTab.CODES, infoTabFor(MainView.CODES))
        assertEquals(InfoTab.PASSKEYS, infoTabFor(MainView.PASSKEYS))
        assertEquals(InfoTab.PASSKEYS, infoTabFor(MainView.SETTINGS))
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
}
