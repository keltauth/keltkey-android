# Tasks: fork-ready builds

Related: [requirements](requirements.md) · [design](design.md) · [device test](device-test.md)

Every Gradle command runs with the environment of [`keltkey-build-env.md`](../../steering/keltkey-build-env.md):
`ANDROID_HOME=/projects/sandbox/.android-sdk ANDROID_USER_HOME=/projects/sandbox/.android GRADLE_USER_HOME=/projects/sandbox/.gradle`.
Runs that need a fresh debug keystore use a throwaway `ANDROID_USER_HOME` under `.agents/tasks/fork-ready-builds/`.
Agent artifacts (scripts, logs, notes) go to `.agents/tasks/fork-ready-builds/`, never into the spec folder. Earlier
specs are not modified.

- [x] 0. **Repository variable** — the maintainer creates the repository variable `APPLICATION_ID=app.keltkey`
  (*Settings › Secrets and variables › Actions › Variables*) before the first CI run of the implementation branch
  (M14).
- [x] 1. **Verify the facts** of design §4.8 with a throwaway build script under `.agents/tasks/fork-ready-builds/`.
  Record each result there. If a fact does not hold, follow that row's fallback, or stop and ask the maintainer
  (T17).
- [x] 2. **Lists** — `git mv app/signing-certificates/{debug,release}.txt app/signing-certificates/app.keltkey/`;
  header comments per design §4.6 (M10).
- [x] 3. **Build** — `app/build.gradle.kts` per design §4.1–§4.7: certificate reading, `BuildKind`, `APPLICATION_ID`
  and `checkReleaseVariables`, per-variant values, the first run with `prepareDebugKeystore` and
  `stopAfterKeystore`, the folder validation, the warning (M7–M12, T1–T10). Grep `app/src` for literals that compare
  or build the app's own package (T16). Verify with the Gradle runs of design §9. (R2, R3, R4, R5; acceptance
  criteria 1–11)
- [x] 4. **Strings** — in `values/strings.xml` and the 34 other catalog folders per design §5.1–§5.3, translated per
  `keltkey-i18n.md` (M1–M6, T11). (R1)
- [x] 5. **Catalog** — `i18n/TRANSLATION_KEYS.md` per design §5.4. (R1.4)
- [x] 6. **App** — `PrivacyPolicy.kt` per design §6.1, `InfoScreen.kt` per §6.2 (M13, T12). (R1.1, R1.2, R6)
- [x] 7. **Tests** — `PrivacyPolicyTest` and `BuildConfigTest` per design §9. (R9; acceptance criterion 15)
- [x] 8. **Workflow** — `build-apk.yml` per design §7.1, the new executable `check-config.sh` per §7.2,
  `decode-keystore.sh` and `check-signing.sh` per §7.2 and §7.3; `shellcheck` clean; local runs per §9 (M14, M15,
  M19, T13–T15). (R7)
- [x] 9. **Documentation** — `FORKING.md`, `TECHNICAL.md`, `README.md`, `TESTS.md` per design §8 (M17, M20, M21).
  (R8)
- [x] 10. **Gate** — `./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug` passes key-less and as a listed
  build; `grep -n 'pull_request_target' .github/workflows/build-apk.yml` finds only the comment; no `${{` inside a
  `run:`. After the push, the CI evidence of acceptance criteria 12–14. (R9)
- [x] 11. **Device checks** — the maintainer runs `TESTS.md` 288–292 (design §10).
