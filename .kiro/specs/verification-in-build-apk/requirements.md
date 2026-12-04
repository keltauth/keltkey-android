# Requirements: dependency-verification metadata in `build-apk.yml`

Related: [design](design.md) ("M*n*", "T*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [dependency-verification requirements](../dependency-verification/requirements.md)

## Introduction

On `main`, the workflow `verification-metadata.yml` regenerates `gradle/verification-metadata.xml` on every pull
request, five Gradle runs that took about 18 minutes even on a pull request that changed no build file, and pushes the
regenerated file of a Dependabot pull request to a `deps-verify/…` branch.

After this change, `build-apk.yml` holds this work and `verification-metadata.yml` is gone. The job `build` decides
from the pull request's changed files how it builds:

- A pull request without a build-system change, a push and a manual run get today's build: Gradle in strict mode
  checks the committed file, and nothing is regenerated.
- A pull request with a build-system change from a branch of this repository or from a fork must first pass two
  checks. The comparison of the base branch's file with the pull request's file must not refuse it, and the five task
  sets of the generation must pass in strict mode. These runs replace the normal build. They produce both dev APKs,
  which the signing jobs sign on own pull requests.
- A Dependabot pull request with a build-system change regenerates the file. When the comparison accepts the result,
  a separate job, which runs no code of the pull request, pushes it to the `deps-verify/…` branch, and `build` fails
  with a pointer to that branch. The branch is the only result; the run builds no APK.

The tests of the metadata scripts run in `tests.yml`. Nothing changes in the app.

The maintainer's decisions are recorded in the [design's decision log](design.md#0-decision-log-authority), which is
the authority.

## Glossary

- **Build-system change:** a change that can alter which external artifacts the build resolves, or how they are
  verified. A pull request has one when it changes at least one of these paths: `gradle/libs.versions.toml`,
  `gradle/verification-metadata.xml`, `gradle/wrapper/**`, any `*.gradle.kts`, `buildSrc/**`, `gradle.properties`,
  `docs/scripts/update-verification-metadata.sh`, `docs/scripts/compare-verification-metadata.sh`,
  `docs/scripts/aapt2-all-os.init.gradle.kts` (M1). Its counterpart is **a pull request without a build-system
  change**.
- **Metadata file:** `gradle/verification-metadata.xml`.
- **Base file:** the metadata file of the base commit that the pull request's merge commit merges into, which is that
  commit's first parent (T3).
- **Comparison:** `docs/scripts/compare-verification-metadata.sh OLD NEW`, with the results *unchanged* (exit 0),
  *accepted* (exit 10) and *refused* (exit 1), and a usage error (exit 2), which counts as refused (dependency-verification
  T4; M7). CI runs the copy of the base commit (M15).
- **The five task sets:** the Gradle calls of `docs/scripts/update-verification-metadata.sh`, each with
  `--no-daemon --refresh-dependencies`: `prepareDebugKeystore`; `help assembleDev testDevDebugUnitTest lintDevDebug`;
  `LOGGING=off assembleDev`; `LOGGING=off assembleRelease bundleRelease` with placeholder release variables;
  `resolveAapt2AllOs` through `docs/scripts/aapt2-all-os.init.gradle.kts` (dependency-verification T2, T3).
- **Strict runs:** the five task sets without `--write-verification-metadata`, so that Gradle verifies against the
  committed file and fails on a missing or different checksum (M4, T4).
- **Write runs:** the five task sets with `--write-verification-metadata sha256`, as the local script runs them (M5,
  T4).
- **Dependabot pull request:** a pull request whose author is `dependabot[bot]`, whose head branch matches
  `dependabot/` followed by one or more of `A–Z a–z 0–9 . _ / -`, and whose head repository is this repository
  (dependency-verification glossary, T1).
- **Own pull request:** a pull request from a branch of this repository that is not a Dependabot pull request.
- **Mode:** how `build` builds a run: `normal`, `strict` or `write` (T1).
- **Push job:** the job *push verification metadata*, which pushes the regenerated file to
  `deps-verify/‹Dependabot's branch›` (dependency-verification M10, M11; M5).

## Requirements

### Requirement 1: One workflow (M2, M8)

1. `.github/workflows/verification-metadata.yml` SHALL NOT exist. No other workflow SHALL regenerate or compare the
   metadata file.
2. `build-apk.yml` SHALL keep its triggers (`push` to `main`, `pull_request`, `workflow_dispatch` with its one input
   `LOGGING`) and SHALL have no `paths:` or `paths-ignore:` filter.
3. `build-apk.yml` SHALL have the jobs `build`, `build-nolog`, `sign`, `sign-nolog`, `combine` and *push verification
   metadata*.

### Requirement 2: The mode (M1–M5, M11, M12)

1. The job `build` SHALL decide its mode in a step that runs before any Gradle call:
   - `normal` on a `push` and a `workflow_dispatch` run, and on a pull request without a build-system change;
   - `write` on a Dependabot pull request with a build-system change;
   - `strict` on every other pull request with a build-system change.
2. On a pull request, the changed files SHALL be the files that differ between the checked-out merge commit and its
   first parent, with the old and the new path of a rename both counted.
3. WHEN the changed files of a pull request cannot be listed, THE run SHALL treat the pull request as having a
   build-system change and SHALL log a warning.
4. THE step SHALL log each changed path that is a build-system change, and the mode.

### Requirement 3: The normal mode (M3, M11, M12)

1. THE job `build` SHALL run the steps it runs on `main` (the canary, *Check the configuration*, *Prepare the debug
   keystore*, *Build, test and lint*, the upload of `keltkey-dev-logging-unsigned` and of `reports`) with today's
   conditions, and SHALL NOT run the comparison, the strict runs or the write runs.
2. `build-nolog`, `sign`, `sign-nolog` and `combine` SHALL behave as on `main`.

### Requirement 4: The strict mode (M4, M6)

1. THE job `build` SHALL run the canary and *Check the configuration* as in the normal mode, and SHALL NOT run
   *Prepare the debug keystore* or *Build, test and lint*.
2. THE job SHALL run the base commit's comparison with the base file as OLD and the pull request's metadata file as
   NEW before any strict run. WHEN the result is refused, THE step SHALL fail and THE job SHALL run no strict run. A
   pull request that removes an entry or changes the allowed head SHALL be refused (M14, M15).
3. THE job SHALL then run the strict runs, with the configuration variables, `PR_NUMBER` and `PR_HEAD_SHA` that
   *Build, test and lint* gets for the two dev builds. THE `resolveAapt2AllOs` run SHALL resolve the Linux, macOS and
   Windows jars of every aapt2 version that the metadata file lists. A missing or different checksum SHALL fail the
   step.
4. WHEN all runs passed and `APPLICATION_ID` is set, THE job SHALL upload the dev build with logging as
   `keltkey-dev-logging-unsigned` and the dev build without logging as `keltkey-dev-nolog-unsigned`, with the
   retention of today's unsigned uploads.
5. `sign` SHALL sign `keltkey-dev-logging-unsigned`, `sign-nolog` SHALL sign `keltkey-dev-nolog-unsigned`, and
   `combine` SHALL put both signed APKs into `keltkey-dev-apks`, with the checks and names of `main`. A fork pull
   request has no `APPLICATION_ID`, so it uploads no APK and no signing job runs.
6. WHEN all runs passed, THE job SHALL upload `reports`. WHEN the comparison refused or a step failed, THE run SHALL
   upload no artifact.
7. THE job summary SHALL list the comparison's `added …` lines or its `refused: …` reasons.

### Requirement 5: The write mode (M5, M6, M13)

1. THE job `build` SHALL run the canary and *Check the configuration* as in the normal mode, then the write runs
   key-less, with the build variables unset, and SHALL NOT run *Prepare the debug keystore* or *Build, test and lint*.
2. THE job SHALL then run the base commit's comparison with the base file as OLD and the written file as NEW, and
   SHALL expose the result (`unchanged`, `accepted` or `refused`) as a job output.
3. WHEN the result is `unchanged`, THE job SHALL pass and upload nothing.
4. WHEN the result is `accepted`, THE job SHALL upload the written file as the artifact `verification-metadata` and
   then fail with an error that names `deps-verify/‹Dependabot's branch›`, says to merge the pull request from that
   branch instead of the Dependabot pull request, and says "If this branch was edited by hand, comment @dependabot
   recreate." (M16)
5. WHEN the result is `refused`, or a write run fails, THE job SHALL fail and upload nothing.
6. THE run SHALL upload no APK and no `reports`, and no signing job and no `combine` SHALL run.

### Requirement 6: The push job (M5, M13)

1. THE push job SHALL run only WHEN `build`'s comparison result is `accepted` and the run is a `pull_request` run of
   a Dependabot pull request, even when `build` failed; it SHALL NOT run on a cancelled run.
2. THE push job SHALL keep its behaviour: its permissions (`contents: write` and `actions: read`, nothing else), no
   secret, no `uses:`, no Gradle, no code of the pull request, its scripts from the pull request's base commit, the
   artifact treated as data and compared again with the file of Dependabot's head commit, and the push rules of
   dependency-verification R5.4–R5.9.
3. THE push job SHALL take `push-verification-metadata.sh` from `.github/workflows/build-apk/`.

### Requirement 7: Failures (M6)

1. A refused comparison or a failed strict or write run SHALL fail the job `build`, and thereby the run.
2. After such a failure, THE run SHALL upload no artifact, and no `deps-verify/…` branch SHALL be pushed.

### Requirement 8: Scripts and tests (M7, M8)

1. THE comparison SHALL be the only place that decides between unchanged, accepted and refused, in the local script,
   in `build` and in the push job. `build` and the push job SHALL run the base commit's copy of it (M15).
2. `push-verification-metadata.sh` and `push-verification-metadata-test.sh` SHALL lie in `.github/workflows/build-apk/`
   and behave as before. `report-verification-metadata.sh` SHALL be deleted.
3. `docs/scripts/update-verification-metadata.sh` SHALL keep its local behaviour without options and SHALL hold the
   five task sets in one place for its local, write and strict uses (T4).
4. `tests.yml` SHALL run, each in its own job with a block in `.github/workflows/tests/changes.sh`, an output of
   `changes` and an entry in the `needs` of `tests`:
   - `docs/scripts/verification-metadata-test.sh` WHEN `docs/scripts/compare-verification-metadata.sh` or that test
     changed;
   - `.github/workflows/build-apk/push-verification-metadata-test.sh` WHEN the push script, that test or the
     comparison changed;
   - `.github/workflows/build-apk/verification-canary-test.sh` WHEN the canary or that test changed;
   - `.github/workflows/build-apk/build-system-change-test.sh` WHEN `build-system-change.sh`, that test or the
     comparison changed;
   and each also on a manual run and WHEN `tests.yml` or `.github/workflows/tests/` changed.

### Requirement 9: Workflow rules

1. Every `uses:` SHALL be pinned to a full commit SHA; no `run:` SHALL contain `${{`; an inline `run:` SHALL have at
   most 5 lines, and longer logic SHALL be a script file.
2. Event values (the pull request's author, head branch and head repository) SHALL reach scripts only through `env:`.
3. No job SHALL gain a permission or a secret it does not have on `main`.

### Requirement 10: Documentation

1. `TECHNICAL.md` and `FORKING.md` SHALL describe the modes, the push job's place and the tests as design §11 says.
   `TECHNICAL.md` and the comments of `tests.yml` SHALL name `build` and `tests` as the checks to require, and no
   text SHALL still call `tests` the one required check. No file under `.kiro/steering/` SHALL change.
   `TECHNICAL.md` (*Dependency verification*) SHALL describe that the file is append-only and that CI has no pruning
   path (M14), the procedure for a deliberate change of the allowed head (M15), and what to do about a Dependabot
   branch edited by hand (M16).
2. `TESTS.md` SHALL list checks 376–384 with ⬜, SHALL add them to the not-run list of its summary paragraph, and
   SHALL note, in the earlier checks that name the workflow `verification-metadata` or its jobs (339, 341, 342, 343,
   345, 350 and 373), that this change moved their work into `build-apk.yml`; the notes on 339 and 342 SHALL give
   their current expected result (design §11).
3. The GitHub-side rules that `verification-metadata.yml`'s header states SHALL be stated in `build-apk.yml`
   (dependency-verification T17).
4. `TECHNICAL.md`'s *Specs* table SHALL have a row for `verification-in-build-apk`.

## Non-functional requirements

1. `update-verification-metadata.sh` SHALL keep running with Bash 3.2 and the BSD tools of macOS
   (dependency-verification NFR 1).
2. A run in the normal mode SHALL take no longer than the same run on `main`, apart from the decision step (seconds).
3. THE job `build` SHALL have a timeout of 60 minutes, which covers the strict and the write runs (about 18 minutes
   measured for the write runs on `main`).

## Acceptance criteria

1. `.github/workflows/verification-metadata.yml` and `.github/workflows/report-verification-metadata.sh` do not
   exist; `.github/workflows/build-apk/push-verification-metadata.sh` and its test exist and are executable;
   `git grep -n "verification-metadata.yml\|report-verification-metadata"` outside `.kiro/specs/` finds only the notes
   of R10.2 in `TESTS.md`.
2. `build-apk.yml` has no `paths:` key, and every `uses:` in it and in `tests.yml` is pinned to a 40-character SHA;
   no `run:` contains `${{`.
3. `.github/workflows/build-apk/build-system-change-test.sh`, `docs/scripts/verification-metadata-test.sh`,
   `.github/workflows/build-apk/push-verification-metadata-test.sh` and
   `.github/workflows/build-apk/verification-canary-test.sh` pass locally.
4. `docs/scripts/update-verification-metadata.sh --verify` passes on the change's tree in the sandbox and leaves
   `git status --porcelain` empty apart from ignored files; on a scratch branch with one aapt2 `-osx.jar` entry
   removed, it fails in its last Gradle call.
5. `docs/scripts/update-verification-metadata.sh` without options, run twice, reports "unchanged" the second time,
   as before.
6. On this change's pull request, `tests.yml` runs the four jobs of R8.4 and passes (check 376), and `build-apk` runs
   in the strict mode, passes and signs both APKs with
   `19:DB:C6:2D:88:8A:C7:A2:FE:DD:DF:D7:9B:5E:78:BC:89:79:03:E2:E6:C5:A8:4D:AB:2D:5D:44:7E:07:78:6A` (check 377).
7. A throwaway pull request without a build-system change runs in the normal mode (check 378); a throwaway pull
   request that changes one checksum fails `build` in the comparison and uploads no artifact (check 379).
8. Checks 376–384 are in `device-test.md` and `TESTS.md`.

## Out of scope

- CI release builds (M10).
- Any change under `.kiro/steering/` (M9).
- A strict or write run on a push to `main` or on a manual run (M11, M12).
- A diff of the metadata file in a job summary; the pull request shows it.
- Changes to the comparison's rules, the canary, the settings check or the push job's push rules.
- A pruning path in CI, and a workflow path for a change of the allowed head (M14, M15).
- A workflow condition for a Dependabot branch edited by hand (M16).
- The ruleset on `main` and the repository settings themselves (dependency-verification M12, R7.2).

## Assumptions

- `gradle.properties` and `gradle/wrapper/**` count wherever they lie (also under `tools/test-apps/`), and `*.gradle.kts`
  anywhere; the expressions are not anchored at the start, as in `tests/changes.sh`, so a nested match can only add
  strict runs, and they allow a closing quote, so a path that `git` prints quoted still matches (T1).
- The decision runs only on pull requests; a push and a manual run are `normal` without listing files (M11, M12).
