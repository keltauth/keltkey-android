# Tasks: TEE hardware gate

Related: [requirements](requirements.md) · [design](design.md) · [device test](device-test.md)

Work on `small-fixes` in `/projects/sandbox/keltkey-android`. Every Gradle command runs with the environment of
[`keltkey-build-env.md`](../../steering/keltkey-build-env.md) (`ANDROID_HOME`, `ANDROID_USER_HOME`,
`GRADLE_USER_HOME`, exported in the same command). Agent artifacts go to `.agents/tasks/tee-gate/`, never into the
spec folder. Earlier specs are not modified.

- [x] 0. **Verify the bypass file** (M8) on GitHub Actions emulators, API 34 and API 37, with D and N: the shell
  creates the file, and the app sees it exist and sees it gone. Passed 2026-11-27, run 46060962336; the findings are in
  design §6.
- [x] 1. **Rules.** `keystore/TeeGateRules.kt` per design §3.1 (T1) and `TeeGateRulesTest` per §13.1. (R3.1)
- [x] 2. **Persistence.** `HardwareCapabilities.kt`: `teePassed`, `recordTeePassed` and reading `tee_passed_<KIND>`
  per design §5 (M2, T2). (R2)
- [x] 3. **Probe.** `StrongBoxProbe.kt`: `teeFailed`, `runTee` before the StrongBox phase, and
  `probe(kind, strongBox)` with the TEE level check, aliases and log lines of design §4 (M1, M3, T3, T4). Update the
  KDoc of `StrongBoxProbe` and `TotpKeyCleanup`. (R1)
- [x] 4. **Gate.** `keystore/TeeGate.kt` per design §3.2 and §6 (`bypassed`, `state`, `states`, `awaitDecided`,
  `startProbe`; T5–T7), and `AppContainer.teeGate`. (R3.1, R5)
- [x] 5. **Main activity and screen.** `InfoRules.kt` per design §7.1, `TeeGateScreen.kt` per §7.3, and
  `MainActivity.kt` per §7.2 (M4, M6, T8). Update `InfoRulesTest` per §13.1. (R3.2–R3.5)
- [x] 6. **Provider.** `Reason.TeeUnavailable` and `ProviderErrors` per design §8.3, `CreateOffer.kt` and both
  queries of `KeltKeyCredentialProviderService.kt` per §8.1, `provider/TeeGateCheck.kt` and the first step of
  `CreatePasskeyActivity.register()` and `GetPasskeyActivity.signIn()` per §8.2 (M5, T9). Update `CreateOfferTest`
  and `ProviderErrorsTest` per §13.1. (R4)
- [x] 7. **Manifest.** The `uses-feature` and its comment of design §9 in `app/src/main/AndroidManifest.xml` (M9).
  (R6)
- [x] 8. **Strings.** The five keys of design §10.1 in `values/strings.xml` and in all 34 other catalog folders listed in
  `i18n/LANGUAGES.md`, which makes 35 folders. Translate each per `keltkey-i18n.md` (registry row, Terms, form of
  address, "…" and the folder's quotation marks); German as in §10.1 (T10). (R7.1)
- [x] 9. **Catalog.** `i18n/TRANSLATION_KEYS.md`: the section *TEE gate* and the row in *Provider errors* with the
  contexts of design §10.2. (R7.1)
- [x] 10. **Documentation.** `TECHNICAL.md` (*Emulator*, *Security model*, *Behaviour reference*, *Screen graphs*,
  *Specs* row) and `README.md` (*What you need*) per design §12 (M10). `TESTS.md` follows in task 13. (R7.2, R7.3)
- [x] 11. **Build gate.** In the sandbox, both commands of design §13.2 reach `BUILD SUCCESSFUL`:
  `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug` and
  `LOGGING=off ./gradlew --no-daemon assembleDev`. After each, `aapt2 dump badging` of the APK lists
  `uses-feature: name='android.hardware.hardware_keystore'`. Record the output in `.agents/tasks/tee-gate/`.
  (Acceptance criteria 1–3, 9)
- [x] 11a. **Local commit.** Commit the implementation, strings, docs and spec on `small-fixes`, with specific paths
  and no `.agents/` files. Do not push yet. Record the commit hash in `.agents/tasks/tee-gate/`.
- [x] 12. **Emulator checks.** Checks 299–302 of `device-test.md` in a throwaway GitHub Actions workflow (design
  §13.3, T11), on API 34 and API 37 with D and N of the same run. Branch `scratch/tee-gate-emulator-checks` from the
  commit of task 11a; its only extra change is the workflow file and its scripts. Fill in each check's **Result** line
  and tick it if it passed, and fill in the file's **Result** summary (date, run id, scratch branch head, and the
  `small-fixes` commit it was branched from). Leave the scratch branch on origin for the maintainer. If a check fails
  because of the app, fix it in a new commit on `small-fixes`, then rerun task 11 and this task on that commit.
  (Acceptance criteria 4–8)
- [x] 13. **Tests log.** `TESTS.md` per design §12: checks 299–304 with their results (303–304 ⬜), the summary, the
  bypass-file sentence and the note at check 289. Checks 303–304 stay unticked in `device-test.md` for the
  maintainer. (R7.4; acceptance criterion 8)
- [x] 14. **Commit and push.** After the code review passed, commit the remaining changes (the results of tasks 12
  and 13, and any review fixes) on `small-fixes` as new commits, with specific paths and no `.agents/` files; no
  amend. If the code review changed anything under `app/src/main/`, rerun tasks 11 and 12 on the new commit first.
  Then push to `origin small-fixes`. `main` stays untouched.
