# Requirements: a permanent emulator suite for KeltKey's device checks

Related: [design](design.md) ("M*n*", "T*n*") · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [workflow scripts](../../steering/keltkey-workflows.md)

## Introduction

KeltKey's device checks are run by hand on a phone, or on emulators in GitHub Actions from throw-away branches whose
workflow and scripts were written anew each time. After this change, one workflow on `main`,
`.github/workflows/emulator-checks.yml`, runs a fixed suite of 152 checks of `TESTS.md` on emulators. It is started by
hand, runs the groups and Android versions ticked at the start, each group in its own job, and ends with one combined
report.

The suite checks only the app's current target state. Real key protection, attestation, QR sign-in from a computer,
real third-party apps and signed builds stay with the phone checks.

The decisions are in the [design's decision log](design.md#0-decision-log-authority), which is the authority.

## Glossary

- **Builds:** D (dev build with logging), N (dev build without logging), R (release build with a throwaway key,
  `‹APPLICATION_ID›.fakerelease`), I (insecure test build); from one `build-apk` run.
- **Probe, Occupier:** the test apps `tools/test-apps/probe/` and `tools/test-apps/slot-occupier/`.
- **Group:** one of G1–G9 (design §3), a fixed sequence of steps that run on one emulator.
- **Job:** one group on one API level, with its own emulator.
- **Setup:** the steps that bring a fresh emulator into a group's start state, without assertions.
- **Step result:** `passed`, `failed`, `blocked` (an earlier step it depends on failed), `not feasible` (a feasibility
  point of design §5 failed), `site unavailable` (webauthn.io or another test site did not answer), `not on this API`.

## Requirements

### Requirement 1: Starting a run (M1–M3, M14)

1. The workflow SHALL start only by hand (`workflow_dispatch`), never on a push, pull request or schedule.
2. The start form SHALL ask for the number of a `build-apk` run and offer one checkbox per group and one per API level
   (34, 37); both API levels SHALL be ticked by default.
3. A run SHALL refuse to start the emulator jobs, naming the reason, when the `build-apk` run is not of this
   repository's `build-apk.yml`, did not succeed, or lacks one of the artifacts of D, N, R and I, or when no group or
   no API level is ticked.

### Requirement 2: Jobs and setup (M13, M16)

1. The run SHALL start one job per ticked group and ticked API level, all in parallel, except the combinations design
   §3 marks as API 37 only.
2. Every job SHALL boot a fresh emulator and run the shared setup with its group's options, whatever else is ticked.
3. A failed setup SHALL end the job with the result *setup failed* and no step results.

### Requirement 3: The checks (M4–M12)

1. Each group SHALL run its steps of design §3 in order; a failed step SHALL not stop the group, and steps that
   depend on it SHALL be `blocked`.
2. Each step SHALL name the `TESTS.md` checks it covers.
3. Texts SHALL be checked in English, except the RTL pass and check 122; each screen a group visits SHALL also be
   checked once in a right-to-left language for the positions of menus and controls.
4. A step that needs a test site SHALL report `site unavailable` instead of `failed` when the site does not answer.
5. TalkBack's spoken text SHALL be read from logcat; if feasibility point F1 fails, the TalkBack steps SHALL be
   `not feasible`.
6. Each job SHALL check at its end that its process logs hold none of the account names, issuers, secrets and links
   the job used (check 252).

### Requirement 4: Results (M15)

1. Each job SHALL upload its evidence: its report, screenshots, UI dumps and logs.
2. A last job SHALL run also after failed jobs and write one summary of the run: the `build-apk` run and its commit,
   one line per job with its counts per result, then every step that is not `passed` with its checks and reason.

### Requirement 5: Security

1. The workflow SHALL reference no secret; its token SHALL have no permission at workflow level and per job only what
   design §2 lists.
2. Every action SHALL be pinned to a full commit SHA, and no `run:` SHALL contain `${{`.

### Requirement 6: Documentation

1. `TECHNICAL.md` SHALL describe the workflow, its start form and its results; `TESTS.md` SHALL say which checks the
   suite covers and list the suite's own checks as not run.

### Requirement 7: Test apps, script tests and app changes (M18, M19, M21, M26)

1. The test apps SHALL be built in CI with strict dependency verification, each with its own metadata file under the
   app's rules. `build-apk` SHOULD check the test apps' files as it checks the app's: a pull request with a
   build-system change compares them with the base and builds both test apps strictly, and a Dependabot pull request
   gets them regenerated and pushed to its `deps-verify` branch with the root file.
2. The parts of the scripts that need no device SHALL have unit tests that run in `tests.yml`.
3. An app change for the suite SHALL only add test tags and SHALL change nothing a user sees or hears.
