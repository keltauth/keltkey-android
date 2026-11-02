# Tasks: setup step, Settings tab and Info tabs

Related: [requirements](requirements.md) · [design](design.md) · [device test](device-test.md)

Every Gradle command runs with `ANDROID_HOME=/projects/sandbox/.android-sdk ANDROID_USER_HOME=/projects/sandbox/.android GRADLE_USER_HOME=/projects/sandbox/.gradle` (steering `keltkey-build-env.md`).

- [ ] 1. **Rules** — in `ui/onboarding/InfoRules.kt`: `AppScreen.SETUP`, `MainView.SETTINGS`, `InfoTab`, `setupPending`, the new `startScreen` / `shownScreen` / `backTarget`, `setupContinueShown`, `infoTabFor`, `showOffBadge`, `showOffCard`, exactly as design §3; delete `InfoScroll`, `infoScrollTarget`, `setupScrollOffset`, `bottomFill`, `setupExpandedByDefault`; update the KDocs to this spec's ids. (M2, M4, M9, M10; T2, T3, T4, T7)
- [ ] 2. **Rule tests** — rewrite `InfoRulesTest` as design §9; keep the `acceptanceDate` tests. (NFR 2)
- [ ] 3. **Setup flag** — `AppSettings.providerSetupDone` (design §2); in `MainActivity` the `setupDone` state, `noteSetup()` after every provider-status read and after Continue. (T1)
- [ ] 4. **Shared setup content and setup step** — `ProviderSetup.kt` (`ProviderSetup`, `providerStatusText`) and `SetupScreen.kt` with its *Continue* for an unknown status, as design §5. (M2, M3, M12; R1)
- [ ] 5. **Top bar, (i) and card** — `KeltKeyTopBar`, the plain `InfoAction`, `ProviderOffCard` in `ListParts.kt`; both list screens and routes use the top bar, lose `stoppedAlgorithms` / `onTryStrongBox`, and get the `offCard` slot above the list content, outside the `LazyColumn` (design §4). (M7, M9; T8)
- [ ] 6. **Settings tab** — `ui/settings/SettingsScreen.kt` as design §6, with the attestation row moved from `InfoScreen` unchanged. (M5, M6; R4)
- [ ] 7. **Info page** — `InfoScreen(tab, onTabChange, acceptance, onBack)` with the `PrimaryTabRow` and the two tabs of design §7; remove the Setup and Attestation sections, the buttons and the scroll logic. (M8; T7; R3)
- [ ] 8. **`MainActivity` wiring** — `infoTab`, `offCardDismissed`, the `SETUP` effect, Continue, (i), back, `mayReceive()`'s `SETUP` branch, the three-item navigation bar with the badge, `MAIN` by `view` including `SettingsScreen` (design §3.1, §3.2). (T2–T6; R1, R2, R5)
- [ ] 9. **Texts** — the changed, added and removed keys of design §8 in `values/strings.xml`, `i18n/TRANSLATION_KEYS.md` (English text and a full context for each, per `keltkey-i18n.md`) and all 34 catalog folders, following each registry row's register, button verb form and quotation marks. Update the contexts of `onboarding_setup_heading`, `onboarding_setup_steps`, `open_passkey_settings`, `settings_fallback`, `onboarding_service_limit`, `onboarding_not_preferred`, `status_enabled`, `status_unknown`, `attestation_*`, `try_strongbox_again`, `nav_codes`, `nav_passkeys`, `info_title` and the Warning keys to their new places. (M11; T9; R6, R7.1)
- [ ] 10. **README and ROADMAP** — as design §10. (R7.2, R7.3)
- [ ] 11. **Gate** — `./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug` passes. Then confirm: `grep -rn "InfoScroll\|infoScrollTarget\|bottomFill\|setupScrollOffset\|setupExpandedByDefault\|show_codes\|show_passkeys\|attestation_on\|attestation_off" app/src` finds nothing; `git diff main -- app/schemas` is empty; `KeltKeyDatabase.kt` is unchanged; `welcome_confirm` is unchanged in every `strings.xml`.
