# Tasks: post-build signing

Related: [requirements](requirements.md) · [design](design.md) · [manual checks](device-test.md)

Agent artifacts go to `.agents/`, never into the spec folder. Earlier specs are not modified. Every new script is
committed executable; no `run:` contains `${{`; every `uses:` is pinned to a full SHA. No throwaway key, keystore or
scratch list folder is committed. Every Gradle call uses the environment of `keltkey-build-env.md` and `--no-daemon`.

- [x] 1. **Facts to verify first** — read design §13; F3 is checked during task 3, F4, F8 and F9 during task 12, F5–F7
  on the pull request (task 14). Stop and ask the maintainer where §13 says so. (T22)
- [x] 2. **Build logic in `buildSrc`** — `AppIds.kt` and `SigningCertificates.kt` per design §3.1 and §3.4, with
  `AppIdsTest` and `SigningCertificatesTest` (§10.1). (T1, T4; R2.1–R2.3, R6; acceptance criterion 1)
- [x] 3. **`app/build.gradle.kts`** — remove the dev-key path; the build kind, `checkDevVariables`, the release check's
  folder, the first run, the warning level and the per-variant values of design §3.2–§3.6; the APK checks' input of
  §3.7; then F3. (M1–M4, M12, M13, M24, T2, T3, T5–T7, T23; R1, R2.4, R2.5, R6)
- [x] 4. **The lists** — `app.keltkey.dev/certificates.txt` and `app.keltkey/certificates.txt` per design §3.4; delete
  `debug.txt` and `release.txt`; update `BuildConfigTest` (§10.1). (M7; R2.7)
- [x] 5. **The build line** — `BuildKey.kt`, `AppContainer.buildLineKey`, the `InfoScreen` parameter and the
  `MainActivity` call per design §4, with `BuildKeyTest` (§10.2); no string changes. (M9, T8; R3; acceptance
  criterion 2)
- [x] 6. **The helper** — `docs/scripts/sdk-tools.sh`, `docs/scripts/sign-dev-apk.sh` per design §5 and its test
  `docs/scripts/sign-dev-apk-test.sh` per §10.3. (M10, M24, T9, T10, T15; R4; acceptance criterion 4)
- [x] 7. **Run configurations and the emulator script** — the six `.run/*.run.xml` per design §6.1 and
  `emulator-tee-bypass.sh` per §6.2. (M11, T11, T12; R5.1, R5.2, R10.2)
- [x] 8. **`build-apk.yml` and its scripts** — the build jobs (§7.1), the signing jobs (§7.2), `combine` (§7.3),
  `check-config.sh`, the deletion of `check-signing.sh` and `decode-keystore.sh`, `update-verification-metadata.sh`
  (§7.4); `actionlint` where available; the `grep` checks of acceptance criterion 7. (M14–M17, M24, T13, T14, T16; R7, R8,
  R10.1)
- [x] 9. **The proof check** — `signing-certificates.yml` (§8.1), `check-signing-proof.py` (§8.2–§8.6) and
  `check-signing-proof-test.py` (§10.4). (M18, M19, M23, T17–T20; R9.1–R9.5; acceptance criterion 3)
- [x] 10. **Documentation** — `FORKING.md` (the text of design §11.2 with the table of §11.1), `TECHNICAL.md` (§11.3),
  `.env.example` and `keltkey-build-env.md` (§11.5), `i18n/TRANSLATION_KEYS.md` and `tools/test-apps/README.md`
  (§11.6), and the comments of §11.7; `README.md` stays unchanged. Afterwards:
  - the search of design §11.9, run on the branch (with `HEAD` instead of `origin/main`), prints only lines that
    §11 gives as new text or lists as staying;
  - `git grep -n 'invalid\.keltkey\|HAS_DEV_KEY' -- ':!.kiro/specs' ':!TESTS.md'` prints nothing (TESTS.md keeps
    check 344's historical wording next to its note);
  - `git grep -nE 'KELTKEY_DEV_(KEYSTORE_PASSWORD|KEY_PASSWORD|KEYSTORE_BASE64)' -- ':!.kiro/specs' ':!TESTS.md'`
    matches only the jobs `sign` and `sign-nolog` of `.github/workflows/build-apk.yml`, the lists of repository
    secrets in FORKING.md step 7 and TECHNICAL.md, and the `base64` comment of TECHNICAL.md's keytool block (M24); TESTS.md keeps the historical wording of its earlier checks;
  - `.env.example` has no password line, and TECHNICAL.md's *Local* bullet and FORKING.md step 4 have the passphrase
    sentence of design §11.2 and §11.3; no migration note is added (M24).

  (M9, M21, M24, T21; R3.6, R5.3, R9.6, R10.3, R10.5)
- [x] 11. **Tests log** — design §11.4: checks 353–362 in `TESTS.md` with ⬜, the *Summary* sentence, and the notes
  for checks 281, 282, 284, 285, 341 and 344. (M22; R10.3, R10.4)
- [x] 12. **Local gate** — design §10.5: the key-less gate, the developer build with a throwaway key and scratch list
  (F4, F8), the helper's rejection with a second key, the APK checks with a foreign file in the dev folder (F9), `docs/scripts/sign-dev-apk-test.sh`,
  `python3 .github/workflows/check-signing-proof-test.py`; then delete the scratch folder and keys;
  `git grep -nE 'FIND-[0-9]+|threat.?model'` prints nothing. (acceptance criteria 1–7, 9)
- [ ] 13. **The pull request's own proof** — once the pull request is open and *proof of possession* has run (and
  failed for the missing record), send the maintainer the TXT content of design §8.7 and wait for the confirmation
  that it is published. (M20)
- [ ] 14. **Checks on GitHub before the merge** — checks 353–356 (one `workflow_dispatch` with *LOGGING* `off` for
  355; the re-run of *proof of possession* after task 13 for 356); record the run URLs and outcomes in
  `device-test.md` and `TESTS.md`. (acceptance criterion 8)
- [ ] 15. **The maintainer's checks** — 357–361 on his phone, an emulator and Android Studio, when he chooses.
- [ ] 16. **After the merge** — check 362 on the first fork and Dependabot pull requests.
