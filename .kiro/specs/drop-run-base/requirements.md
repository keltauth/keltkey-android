# Requirements: drop-run-base, the Play version from the run number alone

Related: [design](design.md) · [tasks](tasks.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md)

## Summary

`prepare-play-hsm` adds the repository variable `PLAY_UPLOAD_HSM_RUN_BASE` (upstream 10) to its run number, for
`versionCode` and for n of the `versionName`. The base kept the workflow's numbers above those of `prepare-play.yml`,
which cloud-hsm-cleanup deleted. Nothing needs the base any more. No bundle of `prepare-play-hsm` has been uploaded to
Google Play, Play has seen `versionCode` 10002 at most, and the repository's only tags are `v0.0.1`, `v0.1.0` and
`v2026.12.22.2`. After this change:

- `versionCode` = `PLAY_VERSION_CODE_OFFSET` + the run number
- n = the run number − `VERSION_RUN_OFFSET`

The values stay as they are: `PLAY_VERSION_CODE_OFFSET` is 10000 and `VERSION_RUN_OFFSET` is unset. The next run, #6,
gets `versionCode` 10006 and n 6. The runs created before the merge computed `versionCode` up to 10015 with the
run base; runs #13–#15 compute 10013–10015 again, with other version names. Play never received those bundles.

**Terms.** *Run number*: `GITHUB_RUN_NUMBER` of a run of `prepare-play-hsm`. *n*: the last part of the `versionName`
(`‹date›.‹n›`). *The run base*: the repository variable `PLAY_UPLOAD_HSM_RUN_BASE`.

## Requirement 1: The version

1. (M1, MAY) For a release and for a diagnostic build, `versionCode` is `PLAY_VERSION_CODE_OFFSET` + the run number,
   and n is the run number − `VERSION_RUN_OFFSET`.
2. (M1, MAY) The workflow does not pass the run base to the version script, and the script does not read it. If the
   variable is set, it has no effect on any output, summary or message.
3. (M1, MAY) The summary of the job `version` has no row *Run base*. Its rows *versionCode* and *n*, and the messages
   for an out-of-range `versionCode` or n, name only `PLAY_VERSION_CODE_OFFSET`, `VERSION_RUN_OFFSET` and the run
   number.
4. (prepare-play M10, M12, M14, MUST, kept) Everything else about these two variables stays the same. An unset variable
   counts as 0, without a warning. A set value must be decimal digits only. `versionCode` must be from 1 to
   2100000000, and n must be 1 or more. Each of these failures stops the run before the build, with one error
   annotation and no output.
5. (prepare-play M5, MUST, kept) Before the build, a run fails when the tag it computed already exists.

## Requirement 2: The values

1. (M2, MAY) `PLAY_VERSION_CODE_OFFSET` stays 10000 and `VERSION_RUN_OFFSET` stays unset. Run #6 gets `versionCode`
   10006 and n 6.
2. (M3, MAY) The maintainer deletes the repository variable `PLAY_UPLOAD_HSM_RUN_BASE` after the merge.
3. (M7, MAY) The maintainer may delete the runs of `prepare-play-hsm` created before the merge, with their artifacts.

## Requirement 3: Documentation

1. (M1, MAY) `TECHNICAL.md`, `FORKING.md` and `.env.example` give the two formulas of R1.1 and no longer document the
   run base: its formula parts, the row *Run base*, its entry in the list and table of variables, its setup step and
   its failure.
2. (cloud-hsm-cleanup M9, MAY, kept) Those texts describe only the current state, with no reference to the run base
   or to any earlier numbering. Acceptance criteria 2 and 3 enforce it for this change.
3. (steering `keltkey-docs`, kept; the steering states no strength) `TECHNICAL.md`'s *Specs* table gets a row for
   `drop-run-base`, and the spec lists of `prepare-play-hsm.yml` in `TECHNICAL.md` name `drop-run-base`.
4. (steering `keltkey-docs`, kept; the steering states no strength) Every `TESTS.md` entry that this change adds or
   edits states the date and time and the result. It does not link to a workflow run and gives no run id or run
   number. Acceptance criterion 8 enforces it for this change.

## Requirement 4: Checks

1. (M4, MAY) The texts of checks 448 and 455 stay as they are.
2. (M5, MAY) Check 455 is recorded as passed, from the run created 2026-12-26 14:06 UTC on `diagnostic/hsm-trial3`,
   with its observed `versionCode` and certificate SHA-256. Check 454, whose remainder that run shows, is recorded as
   passed with it.
3. (M6, MAY) A new check 456 covers the first run after the merge and after the maintainer's steps: the summary of
   `version` has the rows *Kind*, *Commit*, *versionCode*, *versionName*, *Tag*, *Date*, *n* and *LOGGING*,
   `versionCode` is 10000 + the run number, n is the run number, `sign` signs, and nothing is uploaded. It stays *Not
   run yet* until the maintainer has run it.

## Acceptance criteria

1. `python3 .github/workflows/prepare-play-hsm/version-test.py` passes. Its expectations follow R1. For example, with
   `PLAY_VERSION_CODE_OFFSET` 10000, run 7 on `main` on 2027-01-05 gives `versionCode` 10007, `versionName`
   `2027.01.05.7` and tag `v2027.01.05.7`. With `VERSION_RUN_OFFSET` 5, run 9 gives `versionCode` 10009 and n 4.
2. `git grep -n PLAY_UPLOAD_HSM_RUN_BASE -- ':!.kiro/specs/'` prints nothing.
3. `git grep -n -i 'run base' -- ':!.kiro/specs/' ':!TESTS.md'` prints nothing.
4. `git diff --stat main...` lists no file under `.kiro/specs/` other than `.kiro/specs/drop-run-base/`.
5. The Gradle gate passes:
   `export ANDROID_HOME=/projects/sandbox/.android-sdk ANDROID_USER_HOME=/projects/sandbox/.android GRADLE_USER_HOME=/projects/sandbox/.gradle; unset APPLICATION_ID; ./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug`.
6. The `run:` command of every job of `tests.yml` except `changes`, `play-hsm-version`, `play-signing-infra` and
   `tests` passes locally where its tool is installed (design §7 lists them).
7. `prepare-play-hsm.yml` parses as YAML. Its step *Compute the version* passes exactly `GITHUB_TOKEN`,
   `PLAY_VERSION_CODE_OFFSET` and `VERSION_RUN_OFFSET` in its `env`.
8. In `TESTS.md`, checks 454 and 455 are ✅ with the results of design §6, and their texts before the result are
   unchanged. Check 456 exists as ⬜. The text of 448 is unchanged. The Summary lists 454 and 455 among the checks that
   ran, 456 among those not run, and 454 no longer among the partly verified ones. The lines that
   `git diff main... -- TESTS.md` adds contain no `actions/runs/`, no `run #` and no run id (a number of ten or more
   digits).

## Out of scope

- Changing `PLAY_VERSION_CODE_OFFSET` or `VERSION_RUN_OFFSET`, and deleting the GitHub variable. These are the
  maintainer's settings (R2).
- Any change to merged specs, including `cloud-hsm-signing` and `cloud-hsm-cleanup`.
- Any change to the jobs `build`, `sign` and `release-link`, to their permissions, or to `infra/`.
