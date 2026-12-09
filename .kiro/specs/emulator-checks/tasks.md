# Tasks: a permanent emulator suite for KeltKey's device checks

Related: [requirements](requirements.md) · [design](design.md) · [manual checks](device-test.md)

Agent artifacts go to `.agents/`, never into the spec folder. Earlier specs are not modified. No secret; every `uses:`
is pinned to a full SHA; no `run:` contains `${{`; scripts in `.github/workflows/emulator-checks/`. Each task that
needs a device is verified by a dispatch of `emulator-checks` on the change's branch with a `build-apk` run of `main`
(all three checkboxes ticked).

- [x] 1. **Stub pull request** — this spec folder and the stub of T10, in their own pull request; the maintainer merges
  it. (M20, T10)
- [x] 2. **Facts to verify** — design §5, F7–F9 first; stop and ask the maintainer where a fact fails or where F8
  would change a decision of an earlier spec. (T12)
- [ ] 3. **Test apps' verification** — design §4.1 (T11, T13): the test apps' metadata files, settings checks and
  strict mode; `update-verification-metadata.sh`, `build-system-change.sh`, the write mode's hand-over in
  `build-apk.yml`, `push-verification-metadata.sh` and the canary, with `build-system-change-test.sh`,
  `push-verification-metadata-test.sh` and `verification-canary-test.sh` covering the test apps; the docs that describe
  them (design §6). (M19, M26; R7.1)
- [ ] 4. **Workflow and scaffolding** — `plan`, `apks`, `run`, `report` (§1, §2), `boot.sh`, the shared setup, the
  helpers, `plan.py` and `report.py` with their unit tests in `tests.yml`; a dispatch with no group ticked and one with
  a wrong run number are refused. (M1–M4, M13–M16, M21, M23, M24, T1–T8; R1, R2, R4, R5, R7.2)
- [ ] 5. **G1 and G2** — design §3; dispatch and fix until every step is `passed` or has a named reason. (R3)
- [ ] 6. **G3 and G4** (R3; M11 for 325)
- [ ] 7. **G5 and G6** (R3)
- [ ] 8. **G7, G8 and G9**, with feasibility points F1–F6 recorded (R3; T9)
- [ ] 9. **App test tags** — collected from tasks 5–8, each with the step that needs it; build, unit tests and lint
  pass. (M18; R7.3)
- [ ] 10. **Documentation** — design §6. (R6)
- [ ] 11. **Checks 416–419** — device-test.md, on the branch; record run URLs and results in `device-test.md` and
  `TESTS.md`, with every feasibility point's outcome.
