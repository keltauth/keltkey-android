# Implementation Plan: KeltKey welcome gate and Info page

Related: [requirements](requirements.md) ("R*n*", "AC *n*") · [design](design.md) · [device test](device-test.md). "§N" is a section of design.md. Follow it literally: it prints the settings API, the create-query code, the refusal, the pure rules, the activity, the composables, the strings, the test list and the documentation.

**Authority.** [Design §0](design.md#0-decision-log-authority) holds the settled maintainer decisions **M1–M23** and the technical decisions **T1–T26**. It is the authority, and there is no open decision (§0.4). Do not reopen a settled decision during implementation. Earlier specs are cited qualified (`G1-R10.1`, `G3a §9`, `G1f-T6`). A bare id in a source comment that this feature did not write (for example `M28`, `T23` in `MainActivity`'s trash code, `R4.4` in `AppHeader`, `R3.5` in `AppSettings`) belongs to the spec that wrote it; leave it alone. "T*n*" always means a **design** decision, never a task.

Tasks 1–9 built the feature. Tasks 10–14 bring the code, the tests and the documentation to the final state of the design: the provider status of M11–M13, the removal of everything about upgrading from an earlier build (M23), and this spec's decision ids in the code. When task 14 is ticked, every task describes the shipped state.

**Conventions**

- Worktree `/projects/sandbox/keltkey/.worktrees/welcome-gate-info-page`, branch `welcome-gate-info-page`, already checked out. Do not switch branches, do not merge into `main`, never force-push. Use absolute paths or `git -C /projects/sandbox/keltkey/.worktrees/welcome-gate-info-page`; a relative path from the parent workspace lands in the main checkout. Stage files by name. Never commit `local.properties`, the SDK, `build/` or anything under `.agents/`.
- **Gate.** Run it after every task, from the worktree root. The environment comes from [`keltkey-build-env.md`](../../steering/keltkey-build-env.md). If `/projects/sandbox/.android-sdk` is missing, install it per that file, and write `sdk.dir=/projects/sandbox/.android-sdk` to **the worktree's** `local.properties`. Do not report the build as unverifiable.

  ```sh
  export ANDROID_HOME=/projects/sandbox/.android-sdk ANDROID_USER_HOME=/projects/sandbox/.android GRADLE_USER_HOME=/projects/sandbox/.gradle
  ./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug
  ```

  A single test class runs with `./gradlew --no-daemon testDebugUnitTest --tests 'net.keltsch.keltkey.ui.onboarding.InfoRulesTest'`. The lint report is `app/build/reports/lint-results-debug.*`.
- **Lint and warnings.** No lint errors, lint stays at 13 warnings (no `UnusedResources`: a string is added in the task that first references it and removed in the task that removes its last reference), 0 Kotlin warnings; every import a change leaves unused is removed.
- **Paths.** Main code is under `app/src/main/java/net/keltsch/keltkey/`, tests under `app/src/test/java/net/keltsch/keltkey/`, strings in `app/src/main/res/values/strings.xml`. Tests are plain JUnit 4 in the style of `ui/credentials/PillExplanationTest.kt`: one behaviour per test, descriptive names, a class KDoc saying what it pins. A class under test must not import `android.*`.
- **No new dependency (§2).** `gradle/libs.versions.toml`, `app/build.gradle.kts`, `versionCode`, the manifest and the database stay unchanged. No navigation library, DataStore, Robolectric or UI-test infrastructure.
- **Not changed (§3).** These keep an empty diff against `main`: `provider/CreatePasskeyActivity.kt`, `provider/GetPasskeyActivity.kt`, `provider/ProviderStatusScreen.kt`, `provider/BiometricAuth.kt`, `AppContainer.kt`, every file under `data/` except `AppSettings.kt`, `AndroidManifest.xml`, `res/xml/data_extraction_rules.xml`, `res/xml/provider.xml`, `app/src/debug/`, and every earlier spec folder under `.kiro/specs/`.
- **No device is available.** Checks 67–83 are maintainer-run. Never claim one as tested or tick it ✅.
- Commit messages follow the existing history (`feat: …`, `docs: …`, `test: …`). One commit per task.

## Tasks

- [x] 1. **Spec and green baseline** (no production change)
  - The gate passes on `main`'s code; the four files of `.kiro/specs/welcome-gate-info-page/` are committed, and only those.
  - _Requirements: R7.5_

- [x] 2. **The acceptance in `AppSettings`** (§4, T1, M4)
  - `data/AppSettings.kt`: `welcomeAcceptedAt: Long?` (a stored `Long` > 0, `ClassCastException` → `null` with its WARN log), `welcomeAccepted` (`welcomeAcceptedAt != null`) and `acceptWelcome(): Long` (keeps a stored moment, else commits `System.currentTimeMillis()`, WARN `AppSettings: cannot save welcome_accepted_at` on failure); `KEY_WELCOME_ACCEPTED_AT = "welcome_accepted_at"`. No setter for "not accepted".
  - _Requirements: R1.1–R1.4_

- [x] 3. **Create query gated by `createOffer`** (§5.1, T2, T3, M5)
  - New `provider/CreateOffer.kt`; `onBeginCreateCredentialRequest` on the IO scope with the cancellation signal, `readWelcomeAccepted()` failing closed, INFO `Service: welcome not accepted; no create entry`, `createEntry()` extracted unchanged; the service's class KDoc ends "Both queries run on the IO scope: the create query reads the welcome acceptance (welcome-gate-info-page T3)."
  - New `provider/CreateOfferTest.kt` with §11's cases.
  - _Requirements: R4.1, R4.2, R4.4, R4.5, R7.1_

- [x] 4. **Selection-phase refusal** (§5.2, T4, M5)
  - `Reason.WelcomeNotAccepted`; the refusal as the first statement of `generateRegistrationKey`'s IO block; `ProviderErrors` mapping, message and INFO level; `error_welcome_not_accepted` in `strings.xml`.
  - _Requirements: R4.3, R4.5_

- [x] 5. **Pure rules** (§6.1, T6, T16, T23–T25)
  - New `ui/onboarding/InfoRules.kt`: `ProviderState`, `AppScreen`, `startScreen`, `shownScreen`, `backTarget`, `setupExpandedByDefault`, `InfoScroll`, `infoScrollTarget`, `setupScrollOffset`, `bottomFill`, `acceptanceDate`; no `android.*` import.
  - New `ui/onboarding/InfoRulesTest.kt` with navigation, Setup-default, scrolling and date tests.
  - _Requirements: R2.1–R2.3, R2.6, R5.5, R5.11–R5.13, R7.1_

- [x] 6. **Composables and their strings** (§7.1–§7.3, §7.6, §7.7, §8.1, T9–T20, M2, M4, M6–M10, M12, M14, M15, M17, M19, M20)
  - New `WelcomeScreen.kt`, `InfoParts.kt` (`AppHeader`, `AppIntro`, `WarningCard(heading)`, `WarningParagraphs`, `AcceptedStatement`, `InfoSection` with `modifier` and `warning`), `InfoScreen.kt` (sections in M7's order, the status-tagged Setup override, the scroll state of §7.6) and `NoCredentialManagerScreen.kt`; the Welcome and Info strings of §8.1.
  - _Requirements: R2.8, R3.1–R3.4, R5.1–R5.13, R6.1, R8.2_

- [x] 7. **Navigation in `MainActivity`; the old screen and strings removed** (§6.2, §7.5, T6–T8, T21, M1, M6, M16, M20, M22)
  - `MainActivity`: `welcomeAcceptedAt` state, the `rememberSaveable` request with `startScreen` / `shownScreen` / `backTarget`, `BackHandler`, the `when` over the four screens, `readProviderState()` in `onCreate` and `onResume`; `prefs`, `showOnboarding` and `KEY_ONBOARDING_DONE` removed.
  - `CredentialsRoute` / `CredentialListScreen`: `onOpenSetup` → `onOpenInfo`, (i) labelled `info_title`.
  - `OnboardingScreen.kt` deleted; `warning_destroy`, `warning_no_backup`, `warning_replace` and `setup_and_warnings` removed.
  - _Requirements: R2.1–R2.9, R4.2, R6.3, R6.4 (app part)_

- [x] 8. **The attested pill explanations take the app name** (§7.4, §8.1, T22, M21)
  - `PillExplanation.takesAppName`, the three-branch `when` in `CredentialDetailScreen`, the two reworded strings, two new `PillExplanationTest` cases.
  - _Requirements: R6.1, R6.2, R7.1_

- [x] 9. **README and ROADMAP** (§12, M3, M22)
  - *Backups*, *Turning KeltKey on*, *Security model* (setting, privacy and passkey-list bullets, the **Info** page bullet), *How you can lose your passkeys*, the ROADMAP 1g entry and the two 1c edits; maintainer checks for this feature.
  - _Requirements: R6.4 (README), R7.2, R7.3_

- [x] 10. **Commit the amended spec** (no production change)
  - Run the gate on HEAD: **31 test classes, 337 tests**, all green; lint 0 errors, 13 warnings; 0 Kotlin warnings.
  - Commit the four files of `.kiro/specs/welcome-gate-info-page/`, and only those (`docs: …`).
  - Verify: `git ls-files .kiro/specs/welcome-gate-info-page` lists exactly the four spec files; nothing under `.agents/` is tracked.
  - _Requirements: R7.5_

- [x] 11. **Provider status: `Unknown` instead of a failed check** (§6.1, §6.2, §7.2, §7.3, §8.1, §11, T8, T9, M10–M13). Depends on task 10.
  - `ui/onboarding/InfoRules.kt`: rename `ProviderState.CheckFailed` → `Unknown`; `startScreen` gives `INFO` only for `Disabled` (`provider == ProviderState.Disabled -> AppScreen.INFO; else -> AppScreen.LIST`); `infoScrollTarget`'s opening branch gives `SETUP` only for `Disabled`; `setupExpandedByDefault` unchanged. KDocs exactly as §6.1 prints them.
  - `ui/MainActivity.kt`: `readProviderState()`'s `catch` returns `ProviderState.Unknown` (log unchanged); delete the `onRetryStatus = { … }` argument.
  - `ui/onboarding/InfoScreen.kt`: delete the `onRetryStatus` parameter, `val checkFailed`, the `summaryIsError = checkFailed` argument and the *Try again* `OutlinedButton` with its comment; `statusText` as §7.3 prints it (`Unknown, NoCredentialManager -> stringResource(R.string.status_unknown)`). `OutlinedButton` stays imported (*Show passkeys*).
  - `ui/onboarding/InfoParts.kt`: delete `InfoSection`'s `summaryIsError` parameter and the summary's `color` argument; delete the import `androidx.compose.ui.graphics.Color`; KDoc as §7.2.
  - `ui/onboarding/NoCredentialManagerScreen.kt`: add `Text(stringResource(R.string.no_credential_manager_hint))` after the existing `Text` inside the `WarningCard`.
  - `strings.xml`: delete `status_check_failed` and `status_try_again`; add `status_unknown` ("Status unknown") after `status_disabled`; replace `no_credential_manager` and add `no_credential_manager_hint` after it, exactly as §8.1 prints them.
  - `ui/onboarding/InfoRulesTest.kt`: exactly §11's list — rename `anAcceptedStartOpensThePasskeyList` → `anAcceptedStartWhileKeltKeyIsOnOpensThePasskeyList`, `anAcceptedStartWhileKeltKeyIsNotOnOpensTheInfoPage` → `anAcceptedStartWhileKeltKeyIsOffOpensTheInfoPage` (only `Disabled`), `setupIsExpandedByDefaultWhenTheStatusCheckFailed` → `setupIsExpandedByDefaultWhenTheStatusIsUnknown`, `anOpeningWhileKeltKeyIsNotOnScrollsToSetup` → `anOpeningWhileKeltKeyIsOffScrollsToSetup` (only `Disabled`), `aStatusThatIsStillNotOnKeepsThePosition` → `aChangeBetweenOffAndUnknownKeepsThePosition`; add `anAcceptedStartWithAnUnknownStatusOpensThePasskeyList` and `anOpeningWithAnUnknownStatusDoesNotScroll`; add the `Unknown → LIST` case to `aRestoredBlockingScreenWithACredentialManagerStartsAfresh`; every other `CheckFailed` becomes `Unknown`.
  - Verify: the gate passes; **31 test classes, 339 tests**; lint 0 errors, 13 warnings; `grep -rn "CheckFailed\|status_check_failed\|status_try_again\|onRetryStatus\|summaryIsError\|checkFailed" app/src` finds nothing.
  - Commit `feat: show an unknown provider status plainly and start on the list`.
  - _Requirements: R2.1, R5.4, R5.5, R5.11, R5.13, R7.1, R8.1–R8.6; AC 20, 21_

- [x] 12. **Nothing about upgrading from an earlier build** (§4, §12, M23). Depends on task 10; independent of task 11.
  - `data/AppSettings.kt`: `acceptWelcome()` commits only `putLong(KEY_WELCOME_ACCEPTED_AT, now)` (the `.remove(KEY_OLD_WELCOME_ACCEPTED)` goes); delete `KEY_OLD_WELCOME_ACCEPTED`; the KDocs and the class KDoc exactly as §4 prints them.
  - `README.md`: delete the paragraphs "**Upgrading from a build older than goal 1f:** …" and "**Upgrading from goal 1f to 1g** …"; lines 13, 19, 20, 37 and 52 of *Maintainer-verified checks* and the goal 2 sentence of its header paragraph exactly as §12 prints them; the sentence after the `adb install -r` command becomes exactly "`-r` replaces an existing install; Android accepts it only if the APK is signed with the same key." (§12); in *Dev and release builds* the dev-key sentence becomes exactly "So that builds from different machines and from CI can be installed over each other (`adb install -r` accepts only an APK signed with the same key), create one dev key …" (§12; the rest of the bullet and the `keytool` block stay). Check 10 and the install step stay.
  - `ROADMAP.md`, item 1g: drop "; existing installations are not assumed to have accepted" from the Welcome bullet (the sentence then ends after *Continue*) and use "signing in is unaffected" (§12). 1d and 1f stay.
  - No unit test is removed: none tests carry-over from an earlier build (§11).
  - Verify: the gate passes; 31 classes, 339 tests (or 337 if task 11 is not done yet); `grep -rn "KEY_OLD_WELCOME_ACCEPTED\|welcome_accepted\"" app/src` finds nothing; `grep -n "Upgrading" README.md` finds nothing; `grep -n "which would delete the passkeys" README.md` finds nothing.
  - Commit `chore: drop the upgrade handling and upgrade checks; KeltKey has no upgrade path` (the body lists each removal with its reason, and states that no unit test was removed and why).
  - _Requirements: R1.1, R7.2, R7.3; AC 13, 20_

- [x] 13. **Decision ids in the code, and the final docs** (§0, §12). Depends on tasks 11 and 12.
  - Code comments and KDocs written by this feature cite the ids of §0 and nothing else. After tasks 11 and 12 (whose KDocs already follow §4, §6.1, §7.2, §7.3), the remaining comments cite exactly (the inventory in `.agents/spec-amend-5-inventory.md` lists the current text of each):
    - `ui/MainActivity.kt`: the fresh-start comment in `setContent` "(M16, T6)"; the `checkNotNull` comment "(T6)"; the `onResume` comment "(M16)".
    - `ui/onboarding/InfoRules.kt`: every KDoc as §6.1 prints it (`ProviderState` M11, T8; `AppScreen` T6; `startScreen` M16, M12, M13; `shownScreen` R2.2, T6; `setupExpandedByDefault` M10; `InfoScroll` M14, M15, T23; `infoScrollTarget` M14, M13, M15; `setupScrollOffset` T24; `bottomFill` T25; `acceptanceDate` M19, T16).
    - `ui/onboarding/InfoScreen.kt`: class KDoc as §7.3; the Setup-override comment "(M10, T9)"; the once-per-opening comment "(M14, M15, T23)"; the layout-values comment "(T24)"; the bottom-padding comment "(T25)"; the wait comment "(T24, T25)" and "(R5.12)"; the webauthn.io comment "(M8)"; the `NoCredentialManager` grouping comment "(shownScreen, T6)".
    - `ui/onboarding/InfoParts.kt`: `AppHeader` KDoc "T11"; `WarningParagraphs` KDoc "M19, T14"; `AcceptedStatement` KDoc "M19, T15" and its inline alignment comment "(M19)"; `InfoSection` KDoc as §7.2.
    - `ui/onboarding/NoCredentialManagerScreen.kt`: KDoc as §7.7 ("M12, T12").
    - `ui/onboarding/WelcomeScreen.kt`: KDoc as §7.1 ("M2, M4", "(T17)").
    - `ui/onboarding/InfoRulesTest.kt`: class KDoc as §11.
    - Unchanged: `Authenticator.kt` (M5, T4), `CreateOffer.kt` and `CreateOfferTest.kt` (T2, M5), the service (T3), `strings.xml` (§8.1).
  - `README.md`: the **Info** page bullet as §12 prints it; in *Maintainer-verified checks* "Checks 67–85" → "Checks 67–83" and the lines 67–83 exactly as §12 prints them (old lines 69 and 82 go; 84 and 85 become 82 and 83); the annotations of checks 1 and 32 exactly as §12 prints them.
  - `ROADMAP.md`, item 1g: the error-handling bullet as §12 prints it ("if Android does not tell whether KeltKey is turned on, …"), the **Info** bullet's "(while it is not, …)" → "(while it is off, …)", and "67–85" → "67–83".
  - Verify: the gate passes; `grep -rnE "\b(M2[4-9]|M3[0-9]|T2[7-9]|T3[0-9])\b" app/src/main/java/net/keltsch/keltkey/ui/onboarding app/src/test/java/net/keltsch/keltkey/ui/onboarding` finds nothing; `grep -nE '\b(M29|M3[0-9]|T2[7-9]|T3[0-9])\b' app/src/main/java/net/keltsch/keltkey/ui/MainActivity.kt app/src/main/java/net/keltsch/keltkey/data/AppSettings.kt` finds nothing (M28 and T23 are left out on purpose: in `MainActivity` they are passkey-trash ids); every id that `grep -rn "welcome-gate" app/src` shows exists in §0; README checks run 1–83 without gaps, 67–83 are all ⬜ *Not tested.* and their titles equal `device-test.md`'s; `grep -n "Try again\|Could not check\|67–85" README.md ROADMAP.md` finds nothing; `grep -n "onboarding screen" README.md` finds only check 1's annotated line, and check 32 ends with the annotation of §12.
  - Commit `docs: final-state decision ids, README and ROADMAP; device checks 67-83`.
  - _Requirements: R7.2, R7.3; AC 13_

- [x] 14. **Final gate and diff review** (no code change). Depends on tasks 11–13.
  - Run the gate from clean (`./gradlew --no-daemon clean assembleDebug testDebugUnitTest lintDebug`, same exports): **31 test classes, 339 tests**, 0 failures; lint 0 errors, 13 warnings; 0 Kotlin warnings.
  - Review `git diff main...HEAD` against §3: the "Not changed" files and the earlier spec folders have an empty diff; `strings.xml` matches §8.1 for every listed key and nothing else in it changed; the get path reads no `welcomeAccepted` (R4.5); AC 10 and AC 20 greps are empty; `.kiro/specs/welcome-gate-info-page/` holds exactly the four files; nothing under `.agents/` is tracked.
  - Tick tasks 10–14 in this file and commit it (`docs: tick the welcome gate tasks`).
  - Hand over to the maintainer with [device-test.md](device-test.md) for checks 67–83, and claim nothing as device-verified.
  - _Requirements: R4.5, R6.3, R7.1, R7.4, R7.5; AC 10, 12, 13, 20_
