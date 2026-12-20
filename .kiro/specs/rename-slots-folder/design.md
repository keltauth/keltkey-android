# KeltKey — Design: the slot occupier's folder is `tools/test-apps/slots`

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [spec conventions](../../steering/keltkey-specs.md) · [dependency-verification design](../dependency-verification/design.md) · [test-app-verification design](../test-app-verification/design.md) · [app-check-on-use design](../app-check-on-use/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M2**. Decisions of earlier specs are qualified with
their spec folder name.

## 0. Decision log (authority)

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MAY | **The slot occupier's folder is renamed from `tools/test-apps/slot-occupier` to `tools/test-apps/slots`** with `git mv`; its content, application id (`app.keltkey.testapp.slots`) and label (*Slots*) stay. | **app-check-on-use** §15 and the file table for M13, **dependency-verification M20**, **test-app-verification T1**, as far as they name the folder `slot-occupier` |
| M2 | MAY | **The rename is merged in its own pull request by bypassing the required check `build`.** CI compares the test apps' metadata files with the base commit's `build-system-change.sh` (verification-in-build-apk M15, test-app-verification T2), which lists the old path and so refuses the moved file as missing. The maintainer checks that the move is pure and merges by bypass, as verification-in-build-apk M15 foresees for a deliberate change. | — |

## 1. What changes

- The folder, with `git mv` (every file 100 % similar).
- The path in: `.github/workflows/build-apk.yml`; `build-apk/build-system-change.sh`,
  `build-apk/push-verification-metadata.sh`, `build-apk/verification-canary.sh` and their tests (including two test
  case names of the canary test); `docs/scripts/update-verification-metadata.sh`; the comment in
  `settings.gradle.kts`; `.github/workflows/emulator-checks/test-apps.sh`; `TECHNICAL.md`; `tools/test-apps/README.md`.
- Not changed: merged specs; `TESTS.md` check 420's result, which quotes a past run's output.

## 2. Verification

- The three script tests pass locally and in `tests.yml`.
- The pull request's `build-apk` run fails only in *Compare the verification metadata with the base*, naming
  `tools/test-apps/slot-occupier/gradle/verification-metadata.xml` as missing (M2); every other check passes.
- After the merge, the first strict `build-apk` run on a pull request with a build-system change builds both test
  apps from the new folder (the strict mode of verification-in-build-apk M4); no own check number, since nothing else
  changes.
