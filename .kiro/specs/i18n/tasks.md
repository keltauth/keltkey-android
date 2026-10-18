# Implementation Plan: KeltKey internationalization (English and German)

Related: [requirements](requirements.md) ("R*n*.*m*", "AC *n*") · [design](design.md) · [device test](device-test.md) · [i18n steering](../../steering/keltkey-i18n.md). "§N" is a section of design.md.

**Authority.** [Design §0](design.md#0-decision-log-authority) holds the maintainer decisions **M1–M11** and the technical decisions **T1–T14**. Do not reopen a settled decision during implementation.

**Conventions**

- Worktree `/projects/sandbox/keltkey/.worktrees/i18n`, branch `feature/i18n`. Use absolute paths or `git -C /projects/sandbox/keltkey/.worktrees/i18n`; never merge into `main`, never force-push. Stage files by name; never commit `local.properties` or anything under `.agents/`.
- **Gate**, from the worktree root, with the environment of [`keltkey-build-env.md`](../../steering/keltkey-build-env.md): `./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug`. No lint error; no new lint warning; no lint baseline or suppression.
- **No device is available to the implementer.** Checks 84–86 are maintainer-run.

## Tasks

- [x] 1. **Spec** — `requirements.md` and `design.md` of `.kiro/specs/i18n/`, with the decision log M1–M11, T1–T14.
  - _Requirements: all_

- [x] 2. **Non-translatable strings** (§4, T3, M5)
  - `values/strings.xml`: `translatable="false"` on `app_name`, `security_level_strongbox`, `security_level_tee`, `attestation_marker`, `attestation_tag_marked`, `attestation_tag_android_key`; the debug `app_name` override ("KeltKey Dev") marked too.
  - _Requirements: R4.1, R4.2; AC 3_

- [x] 3. **Sweep for user-visible text outside resources** (§5, M9) — none found; the two Credential Manager error messages handed to the caller stay English (M8).
  - _Requirements: R1.2; AC 6_

- [x] 4. **Message catalog and registry** (§6, §8, M3, M10)
  - `i18n/TRANSLATION_KEYS.md`: *Terms*, *Messages* (one `###` section per `strings.xml` comment group, every context starting with the message's purpose) and *Non-translatable keys*; 111 translatable keys (108 `<string>`, 3 `<plurals>`), 6 non-translatable.
  - `i18n/LANGUAGES.md`: rows `values/` (`en-US`) and `values-de-rDE/` (`de-DE`), *Pseudolocales*.
  - _Requirements: R5.1–R5.4, R6.1–R6.3; AC 3, 8_

- [x] 5. **Plural name error and localized sign counter** (T11)
  - `name_error_too_long` is a `<plurals>` (`one`/`other`), read with `pluralStringResource(R.plurals.name_error_too_long, length, length, MAX_DISPLAY_NAME)` in `DisplayNameDialog.kt`.
  - `CredentialDetailScreen.kt` formats the sign counter with `NumberFormat.getIntegerInstance` of the configuration's locale.
  - _Requirements: R1.5, R2.4_

- [x] 6. **German catalog folder** (§2, §10, M1, T8, T9, T12)
  - New `app/src/main/res/values-de-rDE/strings.xml`: all 111 translatable keys in the order and with the section comments of `values/strings.xml`, none of the non-translatable ones; header comment pointing to the catalog and the steering; `values/strings.xml` gets its header comment too.
  - "du", infinitive buttons, „…“, Android German terminology; quoted Android labels from the German AOSP resources (§10); plurals with `one` and `other`; every placeholder kept.
  - _Requirements: R1.1, R1.3–R1.6, R5.5; AC 1, 7_

- [x] 7. **Languages in the picker** (§2, M6, M7)
  - `app/src/main/res/xml/locales_config.xml` lists `en-US`, `de-DE`, `ar-XB` with the new comment; `app/src/debug/res/xml/locales_config.xml` deleted; the pseudolocale comment in `app/build.gradle.kts` updated.
  - _Requirements: R3.1, R3.5; AC 4_

- [x] 8. **Enforcement** (§7, T4, T5)
  - New `app/src/test/java/net/keltsch/keltkey/i18n/TranslationCatalogTest.kt` with the nine tests of §7.2.
  - `app/build.gradle.kts`: the i18n files as inputs of every `Test` task (§7.3).
  - Verify: the gate passes; a key added to or a placeholder dropped from `values-de-rDE/` fails the test; `lintRelease` raises nothing for `locales_config.xml`; `aapt2 dump configurations` shows `ar-rXB` and `en-rXA` in the debug APK and neither in the release APK.
  - _Requirements: R8.1, R8.2; AC 2, 5_

- [x] 9. **Steering and documentation** (§9, T13, T14)
  - New `.kiro/steering/keltkey-i18n.md` (`inclusion: auto`): *Files*, *Adding a New Language*, *Modifying Existing Translation Keys* with the change → action table, *Translation Guidelines* with *Form of Address* and *Button Verb Forms*, *Pseudolocales*, *Validation*.
  - `README.md`: section *Translations* after *Dev and release builds*, linking `i18n/` and the steering; checks 84–86 in *Maintainer-verified checks*.
  - `ROADMAP.md`: item **6. Translations** (✅).
  - _Requirements: R7.1–R7.3; AC 9_

- [x] 10. **Device test** — `device-test.md` with checks 84–86 (§11), for the maintainer to run.
  - _Requirements: R2.1–R2.3, R3.2–R3.4; AC 10–12_

- [x] 11. **Safety-relevant wording** (§15, M11, T11)
  - `values/strings.xml`, `values-de-rDE/strings.xml` and the catalog rows of the keys in §15; `attestation_tag_none` moved from *Non-translatable keys* to the messages; `InfoParts.kt` passes the app name to `welcome_lose_access`.
  - `TranslationCatalogTest.createEntryDescriptionFitsAndroidLimitInEveryFolder`; steering notes on the 300-character limit and on protocol identifiers that read as words.
  - Verify: the gate passes; a German `create_entry_description` above 300 characters fails the test.
  - _Requirements: R1.6, R1.7, R8.2_

