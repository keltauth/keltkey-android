# The build-apk run by its number: manual checklist

`TESTS.md` checks **429–431**, on GitHub, on this change's branch, with G1 ticked only.

**Result:** not run yet.

- [ ] **429 — By number.** `BUILD_RUN` = `#164` (run 49594637770 on `main`). **Expected:** `plan` passes, the report
  names build-apk run #164, its branch `main` and commit, and warns that the build is older than the code under test
  if `app/` or the build files differ. **Result:**
- [ ] **430 — Empty.** `BUILD_RUN` empty, after a manual `build-apk` run with all four boxes on this branch.
  **Expected:** the report names that run. **Result:**
- [ ] **431 — Refused.** `BUILD_RUN` = `#1`, and `BUILD_RUN` empty on a branch without a suitable run. **Expected:**
  `plan` fails with "build-apk run #1 …" and "No suitable build-apk run on branch ‹branch›"; no emulator job starts.
  **Result:**
