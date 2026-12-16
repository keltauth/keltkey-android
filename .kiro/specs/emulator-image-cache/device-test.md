# The emulator's image from a cache: manual checklist

Checks of `emulator-checks.yml` after this change ([design](design.md)). They are `TESTS.md` checks **427–428** and
run on GitHub, on this change's branch, before the merge, with `build-apk` run 49594637770.

**Result:** not run yet.

- [ ] **427 — The image from the cache.** A dispatch with every box ticked. **Expected:** the `apks` job fills the
  cache for API 34 and API 37 or finds it filled; then every emulator job restores both packages, the emulator and its
  API level's system image, from the cache and downloads neither; every job passes or has its named reason, as in
  check 425. **Result:**
- [ ] **428 — A failed download is named.** A dispatch with a temporary hook that makes one artifact's download fail.
  **Expected:** `apks` fails with an error that names the artifact, the `build-apk` run and the cause; no emulator job
  starts. **Result:**
