# KeltKey — Design: the build-apk run by its number, or the newest one

Related: [requirements](requirements.md) · [tasks](tasks.md) · [manual checks](device-test.md) · [emulator-checks design](../emulator-checks/design.md)

## Decision log

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MAY | **`BUILD_RUN` takes a `build-apk` run number** (`164` or `#164`), not a run id. | **emulator-checks T1**, as far as `BUILD_RUN` is a run id |
| M2 | MAY | **Empty `BUILD_RUN` selects the newest suitable run on the suite's own branch only**; without one, the start is refused with "No suitable build-apk run on branch ‹branch›", the same on `main` and on any other branch. | — |
| M3 | MAY | **The report warns when the build is older than the code under test:** `app/`, `gradle/`, `build.gradle.kts`, `settings.gradle.kts` or `gradle.properties` differ between the run's commit and the suite's commit. | — |
| T1 | — | **`plan.py`** lists `build-apk`'s runs (`event=workflow_dispatch`, `status=success`, newest first; with M2 also `branch=`) and takes the first that matches the number, or the first with all five artifacts unexpired; it passes the id to `apks` as an output. Unit tests in `plan-test.py`. | — |
| T2 | — | **Documentation:** the input's description, `TECHNICAL.md` (*Emulator checks on GitHub*), `TESTS.md` checks 429–431 as not run. | — |
