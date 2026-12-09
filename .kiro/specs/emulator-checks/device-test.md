# A permanent emulator suite for KeltKey's device checks: manual checklist

Checks of the workflow `emulator-checks` ([design](design.md)). They are `TESTS.md` checks **416–419** and run on
GitHub, on this change's branch, before the merge, with a `build-apk` run of this branch's head that has all
three checkboxes ticked.

**Result:** not run yet.

- [ ] **416 — Every group on both API levels.** A dispatch with every box ticked. **Expected:** 16 emulator jobs (G3
  and G9 only on API 37) and the report run; every step is `passed` or has a named reason (`not on this API`,
  `not feasible` with its feasibility point, `site unavailable`); the report names the `build-apk` run, its branch and
  commit, has one line per job and lists every step that is not `passed`; each job uploads its evidence. **Result:**
- [ ] **417 — One group.** A dispatch with only G6 and only API 34 ticked. **Expected:** one emulator job, which runs
  the shared setup and G6's steps, and the report. **Result:**
- [ ] **418 — Refused starts.** Three dispatches: no group ticked; no API level ticked; the number of a run of another
  workflow, or of a `build-apk` run without `keltkey-fakerelease-apk`. **Expected:** `plan` fails each with a message
  that names the reason; no emulator job starts. **Result:**
- [ ] **419 — The report after a failed job.** A dispatch in which one job fails (for example one cancelled by hand
  while it runs). **Expected:** the report still runs and shows that job as failed or cancelled, with the other jobs'
  results. **Result:**
