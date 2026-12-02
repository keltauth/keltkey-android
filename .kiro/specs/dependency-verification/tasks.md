# Tasks: dependency verification and repository filtering

Related: [requirements](requirements.md) · [design](design.md) · [manual checks](device-test.md)

Every Gradle command runs with the environment of [`keltkey-build-env.md`](../../steering/keltkey-build-env.md).
Agent artifacts go to `.agents/`, never into the spec folder. Earlier specs are not modified. Every new script is
committed executable; no `run:` contains `${{`; every `uses:` stays pinned to a full commit SHA.

- [x] 1. **Facts to verify first** — on the tree rebased onto the current `origin/main`, check F1–F4 and F7 of design
  §11 in the sandbox (F5 and F6 are checks 339 and 340; F7 after tasks 5 and 10) and record the results in
  `.agents/`. Stop and ask the maintainer where §11 says so (F1, F2, F4, F7). (T16)
- [x] 2. **Repository filters and the settings check** — `settings.gradle.kts` per design §3 and §5.5, the new
  `buildSrc/settings.gradle.kts` and both test apps' `settings.gradle.kts` per design §3; from an empty Gradle home,
  `./gradlew --no-daemon help` resolves, with `buildSrc`'s `kotlin("jvm")` from Maven Central, and
  `./gradlew --no-daemon -p tools/test-apps/probe assembleDebug` and the same for `tools/test-apps/slot-occupier` pass
  (M6–M8, M20, M21, T5, T18). (R1.3, R2; acceptance criterion 9)
- [x] 3. **Comparison** — `docs/scripts/compare-verification-metadata.sh` per design §5.3 and its test
  `docs/scripts/verification-metadata-test.sh` per design §10; the test passes on Linux, and with Bash 3.2 and BSD
  tools where available (M5, T4, T14). (R3.2, R3.4, R3.5; acceptance criterion 5)
- [x] 4. **Generation** — `docs/scripts/update-verification-metadata.sh` per design §5.1 and §5.4 and
  `docs/scripts/aapt2-all-os.init.gradle.kts` per design §5.2 (M3, M4, M13, T2, T3, T6). (R3.1–R3.3, R3.6)
- [x] 5. **Metadata file** — the seed of design §4 (schema version 1.4), then the script; `org.gradle.dependency.verification=strict` in
  `gradle.properties`; commit the generated file. Run the script a second time: "unchanged". Then run the commands of
  acceptance criterion 10 (M1, M2, M21, T1, T18). (R1; acceptance criteria 2, 3, 4, 10)
- [x] 6. **Gate from an empty Gradle home** — design §10 with a new `GRADLE_USER_HOME`: the gate, `LOGGING=off
  assembleDev`, and the release command of design §5.1 step 4.4. (R9.2; acceptance criterion 1)
- [x] 7. **Push script** — `.github/workflows/push-verification-metadata.sh` per design §6.3 and its test
  `.github/workflows/push-verification-metadata-test.sh` per design §10; the test passes (M10, M11, T9, T14). (R5.4–R5.9;
  acceptance criterion 5)
- [x] 8. **Workflow `verification-metadata.yml`** — per design §6, with `report-verification-metadata.sh` per §6.1
  (M9, M10, T7, T8). (R4, R5.1–R5.3, R5.6)
- [x] 9. **`build-apk.yml` and its scripts** — per design §7.1 and §7.2: `HAS_DEV_KEY`, the step conditions, secrets
  passed directly, the reports path, the comments; `check-signing.sh`, `check-config.sh` (M15–M18, T10–T12). (R6,
  R7.1; acceptance criterion 6)
- [x] 10. **Canary** — `.github/workflows/verification-canary.sh` per design §5.6, its test
  `.github/workflows/verification-canary-test.sh` per design §10, and the step *Verification canary* in `build-apk.yml`
  per design §7.1; the test passes, and the script passes on the change's tree and leaves it unchanged (M21, T14,
  T19). (R1.6; acceptance criteria 5, 11)
- [x] 11. **Dependabot** — the cooldown of design §8 (M14, T13). (R8)
- [x] 12. **Workflow checks** — `actionlint` and `check-jsonschema --builtin-schema vendor.github-workflows` on both
  workflows when available; the `grep` checks of acceptance criteria 6 and 7. (acceptance criteria 6, 7)
- [x] 13. **Documentation** — `TECHNICAL.md`, `FORKING.md`, `.kiro/steering/keltkey-build-env.md` and
  `tools/test-apps/README.md` per design §9, including the rules of design §7.3 and the settings check and the canary
  of §5.5 and §5.6 (M8, M12, M15, M16, M18, M20, M21, T15, T17). (R2.5, R2.6, R7.2, R7.3, R9.1)
- [x] 14. **Tests log** — checks 336–347 in `TESTS.md` with ⬜ and the summary line (M19). (acceptance criterion 8)
- [ ] 15. **Manual checks before the merge** — the maintainer runs checks 336–338 of `device-test.md` on the Mac on
  this change's branch. If 337 finds an artifact that the generation misses, add the Gradle task that resolves it to
  design §5.1 step 4.2, regenerate, and re-run 336 and 337 before merging. (acceptance criterion 8)
- [ ] 16. **Manual checks after the merge** — the maintainer runs checks 339–347 once the change is on `main` and
  records all results in `device-test.md` and `TESTS.md`. (acceptance criterion 8)
