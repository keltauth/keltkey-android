# Requirements: emulator checks in shorter jobs, with the test apps from build-apk

Related: [design](design.md) ("M*n*", "T*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md)

## Introduction

A full run of `.github/workflows/emulator-checks.yml` takes about 1 hour 55 minutes: the job of G5 alone runs about
105 minutes, G3's about 76. The `apks` job builds the test apps anew in every run (about 7 minutes), and a job
sometimes ends in `boot.sh` when `adb` loses the emulator for a moment right after its boot. After this change, the
suite takes the test apps from the `build-apk` run it is started with, no job runs longer than about 35 minutes, the
short jobs start first, and a brief loss of the emulator at boot no longer ends a job. The start form does not change.

The decisions are in the [design's decision log](design.md#0-decision-log-authority), which is the authority.

## Requirements

### Requirement 1: The test apps (M1, M2)

1. The suite SHALL take the test apps from the artifact `keltkey-test-apps` of the `build-apk` run it is started with,
   and SHALL build none itself.
2. A start SHALL be refused, naming the reason, when that run has no `keltkey-test-apps` or the artifact lacks one of
   the copies the suite uses.
3. The suite SHALL use the copies numbered from 1 (`….probe.copy1` to `copy3`, `….slots.copy1` to `copy17`).

### Requirement 2: Shorter jobs (M4–M7, M9)

1. No emulator job SHALL be expected to run longer than about 35 minutes, setup and steps together.
2. G3 SHALL run as 3 parts, G5 as 4, G6 and G9 as 2 each; G1, G2, G4, G7 and G8 SHALL run whole.
3. Each part SHALL be its own job, named after its group and part (G3a, G3b, …), with its own setup, evidence, log
   privacy check (252) and report line; a part's setup SHALL create the state that the group's earlier steps would
   have created.
4. The checks a group covers and their steps SHALL stay the same; a split SHALL move steps, not drop them.
5. The start form SHALL stay as it is: one checkbox per group; a ticked group SHALL run all its parts.

### Requirement 3: Order (M8)

1. The jobs SHALL be listed shortest first, by their expected run time.

### Requirement 4: Boot (M3)

1. A brief loss of the emulator's `adb` connection after its boot SHALL NOT end the job; a real failure SHALL still
   end it with its error.

### Requirement 5: Documentation

1. `TECHNICAL.md` (*Emulator checks on GitHub*) SHALL describe the `build-apk` run with the test apps, the parts and
   the order; `TESTS.md` SHALL list checks 425 and 426 as not run.
