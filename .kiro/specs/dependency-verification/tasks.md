# Tasks: dependency verification and repository filtering

Related: [requirements](requirements.md) · [design](design.md) · [manual checks](device-test.md)

Every Gradle command runs with the environment of [`keltkey-build-env.md`](../../steering/keltkey-build-env.md).
Agent artifacts go to `.agents/`, never into the spec folder. Earlier specs are not modified. Every new script is
committed executable; no `run:` contains `${{`; every `uses:` stays pinned to a full commit SHA.

- [ ] 1. **Facts to verify first** — check F1–F5 of design §11 in the sandbox (F6 is check 336) and record the results
  in `.agents/`. Stop and ask the maintainer where §11 says so (F1, F3, F5). (T16)
- [ ] 2. **Repository filters** — `settings.gradle.kts` and the new `buildSrc/settings.gradle.kts` per design §3;
  `./gradlew --no-daemon help` from an empty Gradle home resolves, with `buildSrc`'s `kotlin("jvm")` from Maven
  Central (M6–M8, T5). (R2)
- [ ] 3. **Comparison** — `docs/scripts/compare-verification-metadata.sh` per design §5.3 and its test
  `docs/scripts/compare-verification-metadata-test.sh` per design §10; the test passes on Linux, and with Bash 3.2
  where available (M5, T4, T14). (R3.4, R3.5; acceptance criterion 5)
- [ ] 4. **Generation** — `docs/scripts/update-verification-metadata.sh` per design §5.1 and §5.4 and
  `docs/scripts/aapt2-all-os.init.gradle.kts` per design §5.2 (M3, M4, M13, T2, T3, T6). (R3.1–R3.3, R3.6)
- [ ] 5. **Metadata file** — the seed of design §4, the one Gradle call of design §4, then the script; `org.gradle.dependency.verification=strict` in
  `gradle.properties`; commit the generated file. Run the script a second time: "unchanged" (M1, M2, T1). (R1;
  acceptance criteria 2, 3, 4)
- [ ] 6. **Gate from an empty Gradle home** — design §10 with a new `GRADLE_USER_HOME`: the gate, `LOGGING=off
  assembleDev`, and the release command of design §5.1 step 4.4. (R9.2; acceptance criterion 1)
- [ ] 7. **Push script** — `.github/workflows/push-verification-metadata.sh` per design §6.3 and its test
  `.github/workflows/push-verification-metadata-test.sh` per design §10; the test passes (M10, M11, T9, T14). (R5.4–R5.9;
  acceptance criterion 5)
- [ ] 8. **Workflow `verification-metadata.yml`** — per design §6, with `report-verification-metadata.sh` per §6.1
  (M9, M10, T7, T8). (R4, R5.1–R5.3, R5.6)
- [ ] 9. **`build-apk.yml` and its scripts** — per design §7.1 and §7.2: `HAS_DEV_KEY`, the step conditions, secrets
  passed directly, the reports path, the comments; `check-signing.sh`, `check-config.sh` (M15–M18, T10–T12). (R6,
  R7.1; acceptance criterion 6)
- [ ] 10. **Dependabot** — the cooldown of design §8 (M14, T13). (R8)
- [ ] 11. **Workflow checks** — `actionlint` and `check-jsonschema --builtin-schema vendor.github-workflows` on both
  workflows when available; the `grep` checks of acceptance criteria 6 and 7. (acceptance criteria 6, 7)
- [ ] 12. **Documentation** — `TECHNICAL.md`, `FORKING.md`, `.kiro/steering/keltkey-build-env.md` per design §9,
  including the rules of design §7.3 (M8, M12, M15, M16, M18, T15, T17). (R2.5, R7.2, R7.3, R9.1)
- [ ] 13. **Tests log** — checks 336–346 in `TESTS.md` with ⬜ and the summary line (M19). (acceptance criterion 8)
- [ ] 14. **Manual checks** — the maintainer runs checks 336–346 of `device-test.md` after the merge to `main` and
  records the results in `device-test.md` and `TESTS.md`. (acceptance criterion 8)
