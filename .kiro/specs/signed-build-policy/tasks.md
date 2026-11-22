# Tasks: the privacy policy belongs to the signed build

Related: [requirements](requirements.md) · [design](design.md) · [device test](device-test.md)

Every Gradle command runs with the environment of [`keltkey-build-env.md`](../../steering/keltkey-build-env.md):
`ANDROID_HOME=/projects/sandbox/.android-sdk ANDROID_USER_HOME=/projects/sandbox/.android GRADLE_USER_HOME=/projects/sandbox/.gradle`.
Agent artifacts (scripts, logs, notes) go to `.agents/tasks/signed-build-policy/`, never into the spec folder. Earlier
specs are not modified.

- [ ] 0. **Dev fingerprint** — the maintainer provides the dev keystore's SHA-256 fingerprint
  (`keytool -list -v -keystore keltkey-dev.jks -alias keltkey-dev`) for the debug list, or accepts that the first CI
  run of the implementation branch fails and prints it (design §7.2).
- [ ] 1. **Build** — `app/build.gradle.kts`: `buildVariable` and the developer values of design §4.1 (no validation),
  the task `checkReleaseDeveloper` and its wiring of §4.2, the list files of §4.3 with their headers (`debug.txt` with
  the dev fingerprint, `release.txt` empty), the build id of §4.4, `javaString` and the `BuildConfig` fields of §4.5,
  the messages of §4.6 (M1, M6–M11, M19, T1–T5, T16, T18, T19). Verify with the Gradle runs of design §9. (R1.1,
  R1.4, R2.1–R2.3, R2.5, R4.1–R4.5, R7.2, R7.3)
- [x] 2. **Strings** — in `values/strings.xml` and all 34 other catalog folders: `app_privacy_responsible` as the
  template of design §5.1 (name → `%1$s`, link → `%2$s`, no final period, the seven rephrased folders); the new
  `app_privacy_stub` after `info_privacy_heading` with the texts of §5.2; the new `info_build` and `info_build_local`
  of §5.3 before `info_legal_heading`; the new keys translated in the other folders following `keltkey-i18n.md` (M4,
  M14, M18, T14). (R1.2, R3.4, R6.1–R6.3, R7.4)
- [x] 3. **Catalog** — `i18n/TRANSLATION_KEYS.md` per design §5.4: the changed row, the three new rows, the contexts
  of `app_privacy_responsible_heading`, `info_privacy_heading`, `app_privacy_notice_binding_show`, the three
  `app_privacy_notice_binding_*` parts, `app_privacy_notice_ai` and `info_legal_heading`, the count line. (R6.4, R7.4)
- [x] 4. **Decision** — `verification/PolicyAccess.kt` per design §6.1 and its test `PolicyAccessTest` per §9 (T6).
  (R2.4, R3.1, R3.3)
- [x] 5. **Wiring and UI** — `AppContainer.policyAccess`, `TAG` and `logPolicyDecision` (design §6.2, T7, T17);
  `MainActivity` passes `appContainer.policyAccess` to `InfoScreen`; `PrivacyPolicy.kt` per §6.3:
  `PolicyText.developerArgs`, the stub branch of `PrivacyPolicyBody`, `GermanPrivacyScreen(access, …)`, KDoc; the build
  line in `InfoScreen` per §6.4 (M3, M5, M18, T8, T9, T15). (R1.5, R3.2, R3.5–R3.8, R6.5, R7.1)
- [x] 6. **Tests** — `PrivacyPolicyTest` extended and the new `BuildConfigTest` per design §9. (R9.2)
- [x] 7. **Workflow** — `.github/workflows/build-apk.yml` per design §7.1 and the new executable
  `.github/workflows/check-signing.sh` per §7.2; `shellcheck` clean; local runs per §9 (M12, M13, T11–T13, T17).
  (R1.6, R2.5, R5)
- [x] 8. **Documentation** — `TECHNICAL.md`, `README.md`, `TESTS.md` per design §11; the release procedure per §8:
  the upload order and the requirements for the later release change, no build or signing instructions (M16, M20).
  (R4.6, R8; acceptance criterion 17)
- [ ] 9. **Gate** — `./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug` passes once without and once
  with the developer variables; `assembleRelease` without them fails at `checkReleaseDeveloper`; `git diff` shows
  `copyright_holder` and `LICENSE` unchanged; `grep -rn "Joachim\|keltkey\.app" app/src/main/res` finds only
  `copyright_holder` in `values/strings.xml`; `grep -n 'pull_request_target' .github/workflows/build-apk.yml` finds
  only the comment; no `${{` inside a `run:`. After the push, the CI evidence of acceptance criteria 9 and 11–14: the
  pull request's own run, a push or manual run for 11, a `workflow_dispatch` run on a throwaway branch (never `main`)
  for 12, and local runs of `check-signing.sh` (saved under `.agents/tasks/signed-build-policy/`) for 13 and 14 unless
  a fork pull request is available. (R1.3, R9.1)
- [ ] 10. **Device checks** — the maintainer runs `TESTS.md` 279–285 (design §10) with APK A from the pull request's
  run or a `workflow_dispatch` run of the implementation branch (device-test *Prerequisites*). Checks 286 and 287 run
  at step 5 of the release procedure, after the later release change (M20), and are not part of this change's
  acceptance (acceptance criterion 16).
