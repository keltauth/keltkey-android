# Tasks: the insecure test build

Related: [requirements](requirements.md) · [design](design.md) · [device test](device-test.md)

Work only in the worktree `/projects/sandbox/.worktrees/insecure-build` on the branch `insecure-build`, with
`git -C /projects/sandbox/.worktrees/insecure-build` for every git command. Every Gradle command runs with the
environment of [`keltkey-build-env.md`](../../steering/keltkey-build-env.md) (`ANDROID_HOME`, `ANDROID_USER_HOME`,
`GRADLE_USER_HOME`, exported in the same command) and with `APPLICATION_ID` unset. Agent artifacts go to
`.agents/tasks/keltkey-android-insecure-build/`, never into the spec folder. Earlier specs are not modified.

No code before the maintainer has approved this spec and answered the open question Q1 of design §0.3. The answer
replaces §0.3 with a decision; task 11 follows it.

Models: tasks 12 and 13 (every change to user-visible strings, `i18n/TRANSLATION_KEYS.md` and translator contexts) run
on "claude-opus-5.5", following `keltkey-i18n.md` and `i18n/LANGUAGES.md`, never on "auto". The other coding tasks
and the build, test and lint steps run on "auto"; the code review on "claude-opus-5.5".

- [ ] 1. **BuildSecurity and SecurityLevel.** `app/src/hardwareOnly/java/app/keltkey/BuildSecurity.kt` and
  `app/src/insecure/java/app/keltkey/BuildSecurity.kt` per design §3.1–§3.2; `SecurityLevel.SOFTWARE` and
  `secureHardwareLevel` per §3.3 (M2, T1, T2). (R2.2, R4.2)
- [ ] 2. **Gradle.** In `app/build.gradle.kts`: the build type, the unit tests of the insecure variant and the
  dependency per §4.1; the source-set loop per §3.4; `checkInsecureLogging` and the `preInsecureBuild` wiring per §4.2;
  the per-variant values and `checkInsecureAssets` per §4.3; the build warnings per §4.5. `AppIds.kt` per §4.3. The red
  launcher background `app/src/insecure/res/values/colors.xml` per §4.6 (T3–T5, T16, T20, T21; M8, M9, M13, M20, M22).
  (R2.1, R2.3–R2.10)
- [ ] 3. **TEE gate without the bypass.** `TeeGateRules.kt`, `TeeGate.kt`, `StrongBoxProbe.kt` (with `softwareKinds`
  and the KDoc of `requireSecureLevel`), `AppContainer.kt`, `MainActivity.kt`, `KeltKeyCredentialProviderService.kt`
  and `TeeGateCheck.kt` per design §5 (M1, T6). (R1.1, R1.2, R4.1)
- [ ] 4. **Key acceptance.** `HardwareKeyStore.acceptedLevel` and `TotpKeyStore.import` per design §6.1 (T8). (R4.2,
  R4.3)
- [ ] 5. **AAGUID.** `WebAuthn.aaguidBytes` and `Authenticator` per design §6.2; attestation code and the Settings
  switch unchanged (M4, M5, T9). (R5)
- [ ] 6. **The notice.** `InfoRules.kt` per §7.1, the flag in `AppContainer` per §7.2, `MainActivity` per §7.3,
  `InsecureNoticeScreen.kt` and `KeltKeyTheme(errorSurface)` per §7.4 (M3, M16, M17, T7, T19). (R3)
- [ ] 7. **"Software" in the UI.** `PillExplanation` (`SOFTWARE`, `CODE_SOFTWARE`), the level pills of the two detail
  screens, `CapabilityRows.kt`, `SettingsScreen` and `ic_no_encryption.xml` per design §8 (M6, M18, T10). (R6)
- [ ] 8. **Unit tests.** Per design §14.1, shared and per build type (T17). (Acceptance criteria 4, 5)
- [ ] 9. **Scripts and run configurations.** Delete `emulator-tee-bypass.sh` and the four *Emulator, …* run
  configurations; `sign-dev-apk.sh`, `sign-dev-apk-test.sh` and `sdk-tools.sh` per design §11 (M1, M13, M21, T14).
  (R1.3, R2.8)
- [ ] 10. **CI.** `build-apk.yml` (the input, `build-insecure`, `sign-insecure`, the named downloads of `combine`),
  `action.yml`, `sign.mjs` and `sign.test.mjs` per design §10 (M10, M14, T13). (R8)
- [ ] 11. **Dependency verification.** `update-verification-metadata.sh` per design §12, with the condition the answer
  to Q1 decides; run it locally without an option, review and commit `gradle/verification-metadata.xml` if it changed
  (M15, T15). (N2)
- [ ] 12. **Strings** (claude-opus-5.5). The seven keys of design §9 in `values/strings.xml` and in every other
  catalog folder of `i18n/LANGUAGES.md`, translated per `keltkey-i18n.md` (registry row, Terms, form of address,
  button verb form, quotation marks); German as in §9.1 (M7, T11). (R7)
- [ ] 13. **Catalog** (claude-opus-5.5). `i18n/TRANSLATION_KEYS.md`: the section *Insecure build*, the row
  `security_level_software` in *Security levels* and the rows `explain_software` and `explain_code_software`, with the
  contexts of design §9.2. (R7)
- [ ] 14. **Documentation.** `TECHNICAL.md`, `FORKING.md` and `.kiro/steering/keltkey-build-env.md` per design §13
  (R10.2). `README.md` stays unchanged.
- [ ] 15. **Tests log.** `TESTS.md` per design §13: the intro's test commands, the new summary sentence and the
  summary's not-run list, checks 7 and 360 withdrawn, the notes of the table in §13 at checks 281, 282, 284, 285,
  287–297, 299–302 and 361, and checks 400–409 as not run. If `main` has meanwhile used numbers from 400 on, renumber
  the new checks to the next free numbers here, in `device-test.md`, in `requirements.md` and in design §13–§14.
  (R10.1; acceptance criterion 9)
- [ ] 16. **Build gate.** The six commands of design §14.2, `aapt2 dump badging` and `aapt2 dump resources` of the
  APKs, the grep of acceptance criterion 6 and the two script tests. Record the output in
  `.agents/tasks/keltkey-android-insecure-build/`. (Acceptance criteria 1–3, 6, 7)
- [ ] 17. **Commit, review, pull request.** Commit with specific paths and no `.agents/` files. After the code review
  passed, rebase onto the then-current `origin/main`, rerun task 16, push the branch and open the pull request into
  `main`. Its body lists checks 400–409 as the device and emulator checks the maintainer still has to run. CI must
  be green. (Acceptance criteria 8, 10)
