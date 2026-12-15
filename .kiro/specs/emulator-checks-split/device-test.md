# Emulator checks in shorter jobs: manual checklist

Checks of `emulator-checks.yml` after this change ([design](design.md)). They are `TESTS.md` checks **425–426** and
run on GitHub, on this change's branch, before the merge, with `build-apk` run 49594637770.

**Result:** not run yet.

- [ ] **425 — A full run in parts.** A dispatch with every box ticked. **Expected:** 27 emulator jobs, listed shortest
  first (GitHub starts the waiting ones in no fixed order, design §4 F1), named G1 … G9 with the parts G3a–G3c, G5a–G5d, G6a, G6b, G9a, G9b; no job longer than about
  35 minutes; the `apks` job builds nothing and takes the test apps from `keltkey-test-apps`; every step of the groups
  runs in exactly one part, and each step's result is reported with its reason where it is not passed; the report has
  one line per job; no job ends in `boot.sh`. **Result:**
- [ ] **426 — A build-apk run without the test apps is refused.** A dispatch naming a `build-apk` run that has the four
  app artifacts but no `keltkey-test-apps` (e.g. 49035374205). **Expected:** `plan` fails with a message that names
  the missing artifact; no emulator job starts. **Result:**
