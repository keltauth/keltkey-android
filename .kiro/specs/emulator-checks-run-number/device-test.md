# The build-apk run by its number: manual checklist

`TESTS.md` checks **429–431**, on GitHub, on this change's branch, with G1 ticked only.

**Result:** run on GitHub on 2026-12-20 at the branch's commit `70d63fe`; 429, 430 and 431 passed.

- [x] **429 — By number.** `BUILD_RUN` = `#‹number›` of a manual `build-apk` run on `main` with all four boxes.
  **Expected:** `plan` passes, the report names that run by its number, its branch `main` and commit, and warns that
  the build is older than the code under test if `app/` or the build files differ. **Result:** ✅ 2026-12-20 — passed
  with run [50602580065](https://github.com/keltauth/keltkey-android/actions/runs/50602580065) and `BUILD_RUN` = `#178`, build-apk run
  [#178](https://github.com/keltauth/keltkey-android/actions/runs/50601578701) on `main` at `20110fa`, dispatched for this check with NOLOG, INSECURE, FAKERELEASE and
  TEST_APPS ticked: `plan` passed; the report names "build-apk run #178, branch `main`, commit `20110fa`"; G1 API 34
  (passed 5, not on this API 1) and G1 API 37 (passed 6) finished. The report shows no warning, and none is due:
  `app/`, `gradle/`, `build.gradle.kts`, `settings.gradle.kts` and `gradle.properties` are the same at `20110fa` and
  `70d63fe` (`differs` is empty in the report's data), so the warning itself was not exercised on GitHub. Build-apk run
  #164 (49594637770) was deleted by the operator before this check; the first dispatch with `#164`,
  [50599444021](https://github.com/keltauth/keltkey-android/actions/runs/50599444021), was refused in `plan` with "build-apk run #164 is not a successful manual run of
  build-apk in this repository." and is not counted.
- [x] **430 — Empty.** `BUILD_RUN` empty, after a manual `build-apk` run with all four boxes on this branch.
  **Expected:** the report names that run. **Result:** ✅ 2026-12-20 — passed with run
  [50601601495](https://github.com/keltauth/keltkey-android/actions/runs/50601601495), after build-apk run [#177](https://github.com/keltauth/keltkey-android/actions/runs/50599682406) on `emulator-checks-run-number` at
  `70d63fe` with NOLOG, INSECURE, FAKERELEASE and TEST_APPS ticked: `plan` passed; the report names "build-apk run
  #177, branch `emulator-checks-run-number`, commit `70d63fe`" and no warning; G1 API 34 (passed 5, not on this API
  1) and G1 API 37 (passed 6) finished.
- [x] **431 — Refused.** `BUILD_RUN` = `#1`, and `BUILD_RUN` empty on a branch without a suitable run. **Expected:**
  `plan` fails with "build-apk run #1 …" and "No suitable build-apk run on branch ‹branch›"; no emulator job starts.
  **Result:** ✅ 2026-12-20 — passed. Run [50599450826](https://github.com/keltauth/keltkey-android/actions/runs/50599450826) (`#1`): `plan` failed with "build-apk run #1
  is not a successful manual run of build-apk in this repository."; run [50599458088](https://github.com/keltauth/keltkey-android/actions/runs/50599458088) (empty, before
  `emulator-checks-run-number` had any build-apk run): `plan` failed with "No suitable build-apk run on branch
  emulator-checks-run-number. A suitable run is a successful manual run of build-apk with NOLOG, INSECURE, FAKERELEASE
  and TEST_APPS ticked whose artifacts have not expired."; in both, `apks` and the emulator jobs were skipped.
