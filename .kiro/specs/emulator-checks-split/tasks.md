# Tasks: emulator checks in shorter jobs, with the test apps from build-apk

Related: [requirements](requirements.md) · [design](design.md) · [manual checks](device-test.md)

Agent artifacts go to `.agents/`, never into the spec folder. Earlier specs are not modified. Every `uses:` is pinned
to a full SHA; no `run:` contains `${{`. Every dispatch uses `build-apk` run 49594637770 (main a3ef403, all four
checkboxes) unless the app code changes.

- [x] 1. **Facts to verify** — design §4; F1 from GitHub's documentation or a short dispatch, F2 and F3 with the runs
  of tasks 3 and 4. Stop and ask the maintainer if one fails. (T6)
- [x] 2. **Test apps from build-apk** — T1: `apks.sh`, the `apks` job, `plan`'s refusal, the copies from 1 in the
  harness; G2 and G4 on both API levels pass, check 325 included. (M1, M2; R1)
- [x] 3. **Boot** — T4 in `boot.sh`; one dispatch with a temporary hook that empties a read while the device is
  offline proves the retry; the hook is removed again. (M3; R4)
- [x] 4. **Parts and order** — T2, T3, T5: the parts table, `plan.py`, `run.py`, each part's setup, the report, their
  unit tests; the final boundaries recorded in design §2. Run each split group on its API levels until every part
  passes or has its named reason. (M4–M9; R2, R3)
- [x] 5. **Documentation** — design §5. (R5)
- [x] 6. **Checks 425 and 426** — device-test.md; record the run URLs and outcomes in `device-test.md` and
  `TESTS.md`.
