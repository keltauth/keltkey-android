# Dependency verification for the test apps: manual checklist

Checks of the test apps' dependency verification ([design](design.md)). They are `TESTS.md` checks **420–422** and run
on GitHub: 420 and 421 before the merge, 422 after it.

**Result:** 420 and 421 passed on GitHub on 2026-12-09; 422 not run yet (after the merge).

## Before the merge

- [x] **420 — This change's pull request.** Its run of *build-apk*. **Expected:** `mode=strict`; the comparison with
  the base reports the root file unchanged and the two test apps' files as new files that only add entries, and
  accepts them; the strict runs build the app's five task sets and both test apps; the canary fails as required for the
  root build and for each test app; `sign` and `sign-nolog` pass. Its run of *tests* passes. **Result:** passed on 2026-12-09 ([build-apk run 48370186782](https://github.com/keltauth/keltkey-android/actions/runs/48370186782), pull request #49 at `e916256`): `mode=strict`; the comparison reported `gradle/verification-metadata.xml` unchanged and each test
  app's file as new, compared against the allowed head with an empty `<components>` (probe +459 checksums,
  slot-occupier +350), and accepted them; `update-verification-metadata.sh --verify` built the five task sets, then
  `-p tools/test-apps/probe` and `-p tools/test-apps/slot-occupier` `assembleDebug` and `resolveAapt2AllOs`, all
  successful; the canary builds of the app, the probe and the slot occupier each failed as required ("Gradle refused
  the wrong checksum"); `sign`, `sign-nolog` and `combine` passed. Its
  [tests run 48370186825](https://github.com/keltauth/keltkey-android/actions/runs/48370186825) passed
  (`build-system-change`, `metadata-push`, `verification-canary`).
- [x] **421 — A changed checksum in a test app's file is refused.** A throwaway pull request that changes one digit of
  a checksum in `tools/test-apps/probe/gradle/verification-metadata.xml`. **Expected:** `build` fails in *Compare the
  verification metadata with the base*, names that file and the changed checksum, runs no strict build and uploads no
  artifact. **Result:** passed on 2026-12-09 (throwaway pull request #50 from `throwaway/check-421` at `3dbaebd` into
  `test-app-verification`, so that the base has the probe's file;
  [build-apk run 48370354312](https://github.com/keltauth/keltkey-android/actions/runs/48370354312)): `build` failed in
  *Compare the verification metadata with the base* with "tools/test-apps/probe/gradle/verification-metadata.xml:
  refused" and "refused: changed checksum androidx.activity:activity:1.1.0 activity-1.1.0.aar"; the other two files
  were unchanged; the strict runs and every later job were skipped and the run has no artifact. The pull request was
  closed unmerged and its branch deleted.

## After the merge

- [ ] **422 — A Dependabot Gradle pull request.** The first one after the merge that changes the version catalog.
  **Expected:** `mode=write`; the artifact `verification-metadata` holds the three files; the push job pushes one commit
  to `deps-verify/dependabot/…` that changes those three files; the pull request from that branch passes in the strict
  mode. **Result:**
