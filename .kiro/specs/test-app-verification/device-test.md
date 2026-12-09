# Dependency verification for the test apps: manual checklist

Checks of the test apps' dependency verification ([design](design.md)). They are `TESTS.md` checks **420–422** and run
on GitHub: 420 and 421 before the merge, 422 after it.

**Result:** not run yet.

## Before the merge

- [ ] **420 — This change's pull request.** Its run of *build-apk*. **Expected:** `mode=strict`; the comparison with
  the base reports the root file unchanged and the two test apps' files as new files that only add entries, and
  accepts them; the strict runs build the app's five task sets and both test apps; the canary fails as required for the
  root build and for each test app; `sign` and `sign-nolog` pass. Its run of *tests* passes. **Result:**
- [ ] **421 — A changed checksum in a test app's file is refused.** A throwaway pull request that changes one digit of
  a checksum in `tools/test-apps/probe/gradle/verification-metadata.xml`. **Expected:** `build` fails in *Compare the
  verification metadata with the base*, names that file and the changed checksum, runs no strict build and uploads no
  artifact. **Result:**

## After the merge

- [ ] **422 — A Dependabot Gradle pull request.** The first one after the merge that changes the version catalog.
  **Expected:** `mode=write`; the artifact `verification-metadata` holds the three files; the push job pushes one commit
  to `deps-verify/dependabot/…` that changes those three files; the pull request from that branch passes in the strict
  mode. **Result:**
