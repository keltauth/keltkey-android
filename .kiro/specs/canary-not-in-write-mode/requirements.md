# Requirements: no verification canary in the write mode

Related: [design](design.md) ("M*n*") · [spec conventions](../../steering/keltkey-specs.md)

## Introduction

In the write mode (a Dependabot pull request with a build-system change), the pull request's verification metadata
lacks the checksums of the new versions. The canary builds the pull request's commit with that metadata, so its build
can fail on a missing checksum before it reaches the Android Gradle plugin's jar; the canary then fails, and the job
`build` never regenerates the metadata (seen in #65). The write mode verifies nothing: its result is pushed to
`deps-verify/‹Dependabot's branch›`, whose pull request runs the strict mode, canary included, before it is merged.

## Requirements

1. In the write mode, THE job `build` of `build-apk.yml` MAY skip the canary (M1).
2. In the normal and the strict mode, THE canary SHALL run as before.
