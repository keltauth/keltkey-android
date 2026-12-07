# Tasks: the insecure test build

Related: [requirements](requirements.md) · [design](design.md) · [device test](device-test.md)

Work only in the worktree `/projects/sandbox/.worktrees/insecure-build` on the branch `insecure-build`, with
`git -C /projects/sandbox/.worktrees/insecure-build` for every git command. Every Gradle command runs with the
environment of [`keltkey-build-env.md`](../../steering/keltkey-build-env.md) (`ANDROID_HOME`, `ANDROID_USER_HOME`,
`GRADLE_USER_HOME`, exported in the same command) and with `APPLICATION_ID` unset. Agent artifacts go to
`.agents/tasks/keltkey-android-insecure-build/`, never into the spec folder. Earlier specs are not modified.

No code before the maintainer has approved this spec and answered the open questions Q1–Q13 of design §0.3. The
answers replace §0.3 with decisions; tasks that depend on an answer (marked "Q*n*") follow the decision.

Models: tasks 13 and 14 (every change to user-visible strings, `i18n/TRANSLATION_KEYS.md` and translator contexts) run
on "claude-opus-5.5", following `keltkey-i18n.md` and `i18n/LANGUAGES.md`, never on "auto". The other coding tasks
and the build, test and lint steps run on "auto"; the code review on "claude-opus-5.5".

- [ ] 1. **BuildSecurity and SecurityLevel.** `app/src/hardwareOnly/java/app/keltkey/BuildSecurity.kt` and
  `app/src/insecure/java/app/keltkey/BuildSecurity.kt` per design §3.1–§3.2; `SecurityLevel.SOFTWARE` and
  `secureHardwareLevel` per §3.3 (M2, T1, T2). (R2.2, R4.2)
- [ ] 2. **Gradle.** In `app/build.gradle.kts`: the build type, the unit tests of the insecure variant and the
  dependency per §4.1; the source-set loop per §3.4; `checkInsecureLogging` and the `preInsecureBuild` wiring per §4.2;
  the per-variant values, the key-less warning and `checkInsecureAssets` per §4.3. `AppIds.kt` per §4.3 (T3–T5).
  (R2.1, R2.3–R2.7)
- [ ] 3. **Certificate lists.** `SigningCertificates.kt` and `check-signing-proof.py` per design §4.4 (T16; Q1, Q3).
  (R2.7)
- [ ] 4. **TEE gate without the bypass.** `TeeGateRules.kt`, `TeeGate.kt`, `StrongBoxProbe.kt`, `AppContainer.kt`,
  `MainActivity.kt`, `KeltKeyCredentialProviderService.kt` and `TeeGateCheck.kt` per design §5, with
  `StrongBoxProbe.softwareKinds` (M1, T6). (R1.1, R1.2, R4.1)
- [ ] 5. **Key acceptance.** `HardwareKeyStore.acceptedLevel` and `TotpKeyStore.import` per design §6.1 (T8). (R4.2,
  R4.3)
- [ ] 6. **AAGUID and attestation.** `WebAuthn.aaguidBytes`, `Authenticator`, `AttestationPolicy` and the Settings
  switch per design §6.2 (M4, T9; Q5, Q8). (R5)
- [ ] 7. **The notice.** `InfoRules.kt` per §7.1, the flag in `AppContainer` per §7.2, `MainActivity` per §7.3 and
  `InsecureNoticeScreen.kt` per §7.4 (M3, T7; Q6, Q7). (R3)
- [ ] 8. **"Software" in the UI.** `PillExplanation`, `SoftwarePill.kt`, the two detail screens, `CapabilityRows.kt`,
  `SettingsScreen` and `ic_no_encryption.xml` per design §8 (M5, T10; Q9). (R6)
- [ ] 9. **Unit tests.** Per design §14.1, shared and per build type (T17). (Acceptance criteria 4, 5)
- [ ] 10. **Scripts and run configurations.** Delete `emulator-tee-bypass.sh` and the four *Emulator, …* run
  configurations; `sign-dev-apk.sh`, `sign-dev-apk-test.sh` and `sdk-tools.sh` per design §11 (M1, T14; Q1, Q12).
  (R1.3)
- [ ] 11. **CI.** `build-apk.yml` (the input, `build-insecure`, `sign-insecure`, the named downloads of `combine`),
  `sign.mjs` and `sign.test.mjs` per design §10 (M8, T13; Q2). (R8)
- [ ] 12. **Dependency verification.** `update-verification-metadata.sh` per design §12; run it locally without an option, review and commit
  `gradle/verification-metadata.xml` if it changed (T15; Q4). (N2)
- [ ] 13. **Strings** (claude-opus-5.5). The five keys of design §9 in `values/strings.xml` and in every other
  catalog folder of `i18n/LANGUAGES.md`, translated per `keltkey-i18n.md` (registry row, Terms, form of address,
  button verb form, quotation marks); German as in §9.1 (M6, T11). (R7)
- [ ] 14. **Catalog** (claude-opus-5.5). `i18n/TRANSLATION_KEYS.md`: the section *Insecure build* and the row
  `security_level_software` in *Security levels*, with the contexts of design §9.2. (R7)
- [ ] 15. **Documentation.** `TECHNICAL.md`, `FORKING.md` and `.kiro/steering/keltkey-build-env.md` per design §13
  (R10.2). `README.md` stays unchanged.
- [ ] 16. **Tests log.** `TESTS.md` per design §13: the intro's test commands, the new summary sentence and the
  summary's not-run list, the notes of the table in §13 at checks 7, 281, 282, 284, 285, 287–297, 299–302, 360 and
  361, and checks 400–409 as not run. If `main` has meanwhile used numbers from 400 on, renumber the new checks to
  the next free numbers here, in `device-test.md` and in `requirements.md`. (R10.1; acceptance criterion 9)
- [ ] 17. **Build gate.** The four commands of design §14.2, `aapt2 dump badging` of the insecure APK, the grep of
  acceptance criterion 6 and the three script tests. Record the output in `.agents/tasks/keltkey-android-insecure-build/`.
  (Acceptance criteria 1–3, 6, 7)
- [ ] 18. **Commit, review, pull request.** Commit with specific paths and no `.agents/` files. After the code review
  passed, rebase onto the then-current `origin/main`, rerun task 17, push the branch and open the pull request into
  `main`. Its body lists checks 400–409 as the device and emulator checks the maintainer still has to run. CI must
  be green. (Acceptance criteria 8, 10)
