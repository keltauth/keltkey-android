# Requirements: the test apps from build-apk

Related: [design](design.md) ("M*n*", "T*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md)

## Introduction

The emulator suite (spec `emulator-checks`) installs the test apps `tools/test-apps/probe` and
`tools/test-apps/slots` in several copies, and its `apks` job builds them anew in every run: 20 Gradle builds,
about 7 minutes, and the only place where Maven Central's rate limit (HTTP 429) has hit the suite. After this change,
a manual run of `.github/workflows/build-apk.yml` builds them once, under a checkbox, like the app builds, and keeps
them as an artifact, every copy numbered from 1. The suite switches to the artifact in a later change.

The decisions are in the [design's decision log](design.md#0-decision-log-authority), which is the authority.

## Requirements

### Requirement 1: The checkbox (M1, T1)

1. A manual run of `build-apk` SHALL offer the checkbox *Also build the test apps*, unticked by default. Only a manual
   run with it ticked SHALL build the test apps.
2. The job SHALL reference no secret.

### Requirement 2: What is built (M2–M4, T2, T3)

1. The run SHALL build the probe as copies 1 to 3 and the slot occupier as copies 1 to 17, with the application ids
   `app.keltkey.testapp.probe.copy‹n›` and `app.keltkey.testapp.slots.copy‹n›` and the labels *Probe ‹n›* and
   *Slots ‹n›*, each with strict dependency verification.
2. It SHALL upload them as one artifact `keltkey-test-apps`, each APK named `‹application id›.apk`, signed with the
   job's debug key, with the repository's default retention.

### Requirement 3: Documentation (T4)

1. `TECHNICAL.md` and `tools/test-apps/README.md` SHALL describe the checkbox, the artifact and the copies;
   `TESTS.md` SHALL list checks 423 and 424 as not run.
