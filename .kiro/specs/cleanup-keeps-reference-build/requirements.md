# Requirements: cleanup-runs keeps the build-apk runs that emulator-checks can use

Related: [design](design.md) ("M*n*", "T*n*", "§*n*") · [tasks](tasks.md) · [spec conventions](../../steering/keltkey-specs.md) · [workflow rules](../../steering/keltkey-workflows.md) · [docs rules](../../steering/keltkey-docs.md) · [emulator-checks-run-number design](../emulator-checks-run-number/design.md)

## Summary

`cleanup-runs` is started by hand and deletes the finished runs of every workflow that have a selected outcome and
are at least `min_age_days` old. With *Delete succeeded runs* ticked it also deletes the `build-apk` runs that
`emulator-checks` needs, so a later `emulator-checks` run finds no `build-apk` run to check.

After this change *Delete succeeded runs* is a dropdown with three options. *No*, the default, deletes no succeeded
run. *Yes, keep the reference builds* deletes the succeeded runs except the reference builds and lists the reference
builds it kept. *Yes, including the reference builds* deletes every succeeded run. `cleanup-runs` and
`emulator-checks` decide what a reference build is with the same code.

**Terms.**
- *Reference build*: a `build-apk` run that `emulator-checks` can use, that is a suitable run.
- *Suitable run*: a successful manual (`workflow_dispatch`) run of `build-apk` of this repository that has the five
  artifacts an `emulator-checks` run downloads (`keltkey-dev-logging-apk`, `keltkey-dev-nolog-apk`,
  `keltkey-fakerelease-apk`, `keltkey-dev-insecure-apk`, `keltkey-test-apps`), none of them expired. This is the
  definition `emulator-checks` uses today (emulator-checks T3, emulator-checks-split M1, emulator-checks-run-number
  T1); a run of another event never has the last three artifacts.
- *Old enough*: created before the cutoff, `min_age_days` days before the moment `cleanup-runs.sh` computes it, as
  shown in the summary's *Created before* line.

## Requirement 1: The form

1. (M3, MAY) The input *Delete succeeded runs* is a dropdown with the options *No*, *Yes, keep the reference builds*
   and *Yes, including the reference builds*, in this order.
2. (M4, MAY) Its default is *No*.
3. (T4) Its description tells what a reference build is. The inputs *aborted*, *failed* and *min_age_days* do not
   change.

## Requirement 2: Which succeeded runs are deleted

1. (M3, MAY) *No*: no succeeded run is deleted.
2. (M1, MAY; T1) *Yes, keep the reference builds*: every succeeded run that is old enough is deleted, except the
   reference builds. Every reference build is kept, on any branch and of any age.
3. (M3, MAY) *Yes, including the reference builds*: every succeeded run that is old enough is deleted, the reference
   builds included.
4. (M1, MAY) A `build-apk` run whose needed artifacts have expired or are missing is not a reference build and is
   deleted like any other succeeded run.
5. (T3) When the reference builds cannot be listed, the run deletes nothing and fails with an annotation that says so.
6. Aborted and failed runs are deleted as before, independent of the dropdown.

## Requirement 3: The summary

1. (M7, MAY) With *Yes, keep the reference builds*, the summary lists as skipped the reference builds that were old
   enough to be deleted and were kept.
2. (T4) Each listed run shows its workflow, run number (linked to the run), branch and creation time. When no run was
   kept, the summary says so.
3. (M7, MAY) With *No* and with *Yes, including the reference builds*, the summary does not mention reference
   builds.

## Requirement 4: One definition for both workflows

1. (M2, MAY; T2) `cleanup-runs` and `emulator-checks` decide which `build-apk` runs are suitable with the same code,
   from one shared script.
2. (M5, MAY) The shared definition is the one in *Terms*.
3. (M6, MUST NOT) `emulator-checks` changes in its results: for every start form and every state of the
   `build-apk` runs, its job `plan` picks the same run, writes the same outputs and summary, and refuses with the
   same messages as emulator-checks-run-number M1, M2 and emulator-checks-split M1 specify.

## Requirement 5: Security (kept)

1. `cleanup-runs.yml` keeps `permissions: {}` at the top and the job's `contents: read` and `actions: write`, and
   gets no other permission. It uses no secret and no variable.
2. Every `uses:` stays pinned to a full commit SHA; no `run:` contains `${{`; inputs reach the scripts through
   `env:` only (as `cleanup-runs.yml` has today).

## Requirement 6: Tests and documentation

1. (T5) The shared script and `cleanup-runs.sh` get tests next to them, each run in its own job of `tests.yml` when
   its files change (steering `keltkey-workflows`). `emulator-checks`' existing tests also run when the shared
   script changes.
2. (T6) `TECHNICAL.md` describes `cleanup-runs` as it is now, with no reference to an earlier state, and gets a row
   in its *Specs* table.
3. (T6) `TESTS.md` gets checks 460–463 as not run. The entries this change adds or edits carry no link to a
   workflow run, no run id and no run number (steering `keltkey-docs`).

## Acceptance criteria

1. `python3 .github/scripts/reference-builds-test.py` passes, with the cases of design §8.1.
2. `python3 .github/workflows/emulator-checks/plan-test.py` and `python3 .github/workflows/emulator-checks/report-test.py`
   pass, and `git diff main... -- .github/workflows/emulator-checks/plan-test.py .github/workflows/emulator-checks/report-test.py`
   prints nothing.
3. `.github/workflows/cleanup-runs/cleanup-runs-test.sh` passes, with the cases of design §8.2.
4. In `cleanup-runs.yml`: the input `succeeded` has `type: choice`, the options *No*, *Yes, keep the reference
   builds* and *Yes, including the reference builds* in this order, and `default: "No"`; `permissions: {}` at the top;
   the job's permissions are exactly `contents: read` and `actions: write`; there is no `secrets.` and no `vars.`;
   every `uses:` is pinned to a 40-character SHA; no `run:` contains `${{`; the job has `timeout-minutes`.
5. `tests.yml` has the jobs `reference-builds` and `cleanup-runs` of design §7, both in the `needs` of `tests`;
   `changes.sh` writes `reference-builds=` and `cleanup-runs=`, and its expressions give the outputs of the table in
   design §7.2 for the paths listed there.
6. `actionlint`, if available, reports nothing on `cleanup-runs.yml`, `tests.yml` and `emulator-checks.yml`.
7. The other tests of `tests.yml` pass locally where their tool is installed.
8. The Gradle gate passes: `export ANDROID_HOME=/projects/sandbox/.android-sdk ANDROID_USER_HOME=/projects/sandbox/.android GRADLE_USER_HOME=/projects/sandbox/.gradle; unset APPLICATION_ID; ./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug`.
9. In `TESTS.md`, checks 460–463 exist as ⬜ and the Summary lists them among the checks not run. The lines that
   `git diff main... -- TESTS.md` adds contain no `actions/runs/`, no `run #` and no number of ten or more digits.
10. The lines that `git diff main... -- TECHNICAL.md` adds contain none of `before this change`, `previously`,
    `formerly`, `used to`, `checkbox *Delete succeeded runs*`.
11. `git diff --stat main...` lists only the files of design §2.
12. `git grep -nE 'FIND-[0-9]+|threat.?model'` prints nothing.

## Out of scope

- Running `cleanup-runs` or `emulator-checks` on GitHub. These are the maintainer's checks 460–463.
- Any change to what `emulator-checks` checks, to `build-apk.yml`, its artifacts or their retention, and to merged
  specs.
