# A test workflow that runs each test when its files change: manual checklist

Checks of the test workflow `.github/workflows/tests.yml` ([design](design.md)). They are `TESTS.md` checks
**367–370**. None needs a phone: they run on GitHub.

- **Before the merge, 367:** run by the implementer on this change's pull request.
- **After the merge, 368–370:** one manual run of `tests` on `main` (368, because GitHub starts a manual run only for
  a workflow on the default branch), the first pull request that changes no test path, and the merge's push to
  `main`.

**Result:** not run yet.

## Before the merge

- [ ] **367 — The test workflow on its pull request.** The pull request's run of *tests*. **Expected:** the jobs
  `changes`, `sign-action`, `sign-helper` and `tests` run and pass. `changes` has the steps checkout and *List the
  changed files*; the latter logs one line "changed: ‹path›" per file of the pull request's *Files changed* tab, among
  them `.github/workflows/tests.yml`, and then "sign-action=true" and "sign-helper=true". `sign-action` prints a Node.js
  version and `node --test` reports every test passed; `sign-helper` reports every case passed. `tests` prints one
  line per job with its result. In the same pull request's run of *build-apk*, `build` runs neither
  `docs/scripts/sign-dev-apk-test.sh` nor `node --test`. **Result:**

## After the merge

- [ ] **368 — A manual run of the test workflow.** One `workflow_dispatch` of *tests* on `main`.
  **Expected:** `changes` logs "Every test runs.", no "changed:" line, and "sign-action=true" and "sign-helper=true";
  `sign-action`, `sign-helper` and `tests` pass. **Result:**
- [ ] **369 — A pull request without test files.** The first pull request after the merge whose files match no path
  of design §4.2 (for example one that changes only a document or app code). **Expected:** `changes` logs one
  "changed:" line per file of the pull request and "sign-action=false" and "sign-helper=false"; both jobs show as
  skipped; `tests` prints them as `skipped` and passes. **Result:**
- [ ] **370 — A push to main.** The merge's push to `main`. **Expected:** `changes` logs one "changed:" line per file
  changed between the push's `before` and `after` and runs the tests whose paths changed (both, since the merge brings
  `tests.yml`); `tests` passes. **Result:**
