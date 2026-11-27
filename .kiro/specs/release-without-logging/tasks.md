# Tasks: builds with and without logging

Related: [requirements](requirements.md) · [design](design.md) · [device test](device-test.md)

Every Gradle command runs with the environment of [`keltkey-build-env.md`](../../steering/keltkey-build-env.md).
Release builds need `APPLICATION_ID=app.keltkey`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL` (fork-ready-builds T5) and
`LOGGING` (M23).
Agent artifacts go to `.agents/tasks/release-without-logging/`, never into the spec folder. Earlier specs are not
modified.

- [x] 1. **Verify the facts** of design §4.4 with a throwaway build under `.agents/tasks/release-without-logging/`;
  record each result there. If a fact does not hold, follow that row (T12).
- [x] 2. **Build** — `app/build.gradle.kts` per design §4.1–§4.3, `app/proguard-rules.pro` and
  `app/proguard-no-logging.pro` per §4.2, and the listed dev build's name "KeltKey Dev" (M1–M3, M17, T1–T5). Verify with the Gradle runs of §9. (R1, R2, R5a.1; acceptance
  criteria 1–6, 10)
- [x] 3. **Strings** — all 35 folders per design §5.1–§5.3 (M6–M12, M14, T7). (R3)
- [x] 4. **Catalog** — `i18n/TRANSLATION_KEYS.md` per design §5.4. (R3.3)
- [x] 5. **App** — `PrivacyPolicy.kt` per §6.1, `InfoScreen.kt` per §6.2, the exception messages per §6.3 (M8, M9,
  M13, T6, T9). (R3.1, R4, R5; acceptance criterion 8)
- [x] 6. **Tests** — `PrivacyPolicyTest` and `BuildConfigTest` per design §9 (T8). (acceptance criterion 7)
- [x] 7. **Documentation** — `TECHNICAL.md`, `README.md`, `TESTS.md` per design §8. (R6, R7.1)
- [x] 8. **Gate** — the gate of design §9. (R7.2)
- [x] 9. **Probe** — `KeltKeyApplication.kt` per design §6.4, `InfoScreen.kt` and `MainActivity.kt` per §6.2,
  `TECHNICAL.md` and `TESTS.md` per §8 (M9, M18, T13); then the gate of design §9 again. (R4; acceptance criteria 1, 4,
  7)
- [x] 10. **Emulator checks** — checks 293–297 in a throwaway GitHub Actions workflow on a scratch branch (design
  §10, T10); record the results in `device-test.md` and `TESTS.md`; delete the scratch branch. (acceptance
  criterion 9)
- [x] 11. **Version link and Info icons** — strings (35 folders) and catalog per design §5.1–§5.4 (M10);
  `PrivacyPolicy.kt`, `InfoParts.kt` and `InfoScreen.kt` per §6.1–§6.2 (M19, M20, T14, T15); then the gate of design
  §9. (R3.2, R4.4, R4.5)
- [x] 12. **Dev builds** — `app/build.gradle.kts` per design §4.1, §4.3 and §4.5 (M21–M27, T1, T2, T5, T16–T19), and
  `BuildConfigTest` per §9. (R1, R2.4, R8; acceptance criteria 5, 6, 10, 11)
- [x] 13. **CI** — `build-apk.yml` and `check-signing.sh` per design §7 (M28, T11, T20). (R9)
- [x] 14. **Documentation** — `TECHNICAL.md` (with the table of §2), `README.md`, `TESTS.md`, `FORKING.md`, the two
  steering files and the new `.env.example` per design §8 (M30, M31). (R7.1)
- [x] 15. **Gate** — the gate of design §9 and its Gradle runs, with the `aapt2` and `apksigner` comparison of both dev
  APKs. (R7.2; acceptance criteria 1, 4–6, 10, 11)
- [x] 16. **CI on the branch** — the job `build` passes; one manual run with `LOGGING` set to `off` passes all three
  jobs, and its `keltkey-dev-apks` holds both named APKs. (R9; acceptance criterion 12)
- [x] 17. **Emulator checks** — checks 293–297 from the beginning, with R, D and N (design §10, T10), in a throwaway
  GitHub Actions workflow on a scratch branch; record the results in `device-test.md` and `TESTS.md`; delete the
  scratch branch. Check 298 is the maintainer's, on a real phone. (acceptance criteria 9, 13)
