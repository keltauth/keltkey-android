# A permanent emulator suite for KeltKey's device checks: manual checklist

Checks of the workflow `emulator-checks` ([design](design.md)). They are `TESTS.md` checks **416–419** and run on
GitHub, on this change's branch, before the merge, with a `build-apk` run of this branch's head that has all
three checkboxes ticked.

**Result:** not run yet.

- [ ] **416 — Every group on both API levels.** A dispatch with every box ticked. **Expected:** 16 emulator jobs (G3
  and G9 only on API 37) and the report run; every step is `passed` or has a named reason (`not on this API`,
  `not feasible` with its feasibility point, `site unavailable`); the report names the `build-apk` run, its branch and
  commit, has one line per job and lists every step that is not `passed`; each job uploads its evidence. **Result:**
- [x] **417 — One group.** A dispatch with only G6 and only API 34 ticked. **Expected:** one emulator job, which runs
  the shared setup and G6's steps, and the report. **Result:** passed on 2026-12-12,
  [run 49040205530](https://github.com/keltauth/keltkey-android/actions/runs/49040205530) (harness `0b0e9a3`, [build-apk run 49035374205](https://github.com/keltauth/keltkey-android/actions/runs/49035374205) (`emulator-checks` at `0b0e9a3`)):
  `plan` gave one job, *G6 API 34*; it ran the shared setup and G6's steps (passed 5: 1, 2, 4, 5, 252; known
  behaviour 1: step 3, Android 14 reads a turned-on KeltKey's status as unknown); the report listed that one job. The
  run before it, [49035965572](https://github.com/keltauth/keltkey-android/actions/runs/49035965572), had the same
  shape but failed step 3 once, because a tap on a section header did not arrive; G6's header taps now repeat a tap
  without effect once.
- [x] **418 — Refused starts.** Three dispatches: no group ticked; no API level ticked; the number of a run of another
  workflow, or of a `build-apk` run without `keltkey-fakerelease-apk`. **Expected:** `plan` fails each with a message
  that names the reason; no emulator job starts. **Result:** passed on 2026-12-12 (harness `0b0e9a3`): no group,
  [run 49035891591](https://github.com/keltauth/keltkey-android/actions/runs/49035891591): "No group is ticked: tick at
  least one of G1 to G9."; no API level, [run 49035913945](https://github.com/keltauth/keltkey-android/actions/runs/49035913945):
  "No API level is ticked: tick API 34, API 37 or both."; another workflow's run (emulator-checks run 49025664674; no
  `tests.yml` run and no `build-apk` run without `keltkey-fakerelease-apk` exists any more),
  [run 49035937085](https://github.com/keltauth/keltkey-android/actions/runs/49035937085): "Run 49025664674 is a run of
  .github/workflows/emulator-checks.yml, not of .github/workflows/build-apk.yml.". In each, `apks` and every emulator
  job were skipped and the report said that `plan` refused the start.
- [x] **419 — The report after a failed job.** A dispatch in which one job fails (for example one cancelled by hand
  while it runs). **Expected:** the report still runs and shows that job as failed or cancelled, with the other jobs'
  results. **Result:** passed on 2026-12-12,
  [run 49040152601](https://github.com/keltauth/keltkey-android/actions/runs/49040152601) (harness `0b0e9a3`, [build-apk run 49035374205](https://github.com/keltauth/keltkey-android/actions/runs/49035374205) (`emulator-checks` at `0b0e9a3`)):
  G1 and G6 on API 34; the run was cancelled by hand once *G1 API 34* had finished. *G6 API 34* ended cancelled; the
  `report` job still ran and showed *G1 API 34* finished (passed 5, not on this API 1) and *G6 API 34* "did not finish
  (failed or cancelled)".
