# Requirements: dependency verification for the test apps

Related: [design](design.md) ("M*n*", "T*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md)

## Introduction

The app's build verifies the checksum of every dependency against `gradle/verification-metadata.xml`, and `build-apk`
compares a pull request's changes of that file with the base, builds strictly, and regenerates the file for
Dependabot. The test apps in `tools/test-apps/probe/` and `tools/test-apps/slot-occupier/` read the same version
catalog but are not verified: their README says verification follows when CI builds them. The emulator suite (spec
`emulator-checks`) will build them in CI. After this change they are verified like the app.

The decisions are in the [design's decision log](design.md#0-decision-log-authority), which is the authority.

## Requirements

### Requirement 1: The test apps' files (M1, T1)

1. Each test app SHALL have its own `gradle/verification-metadata.xml` with the app's rules, and its build SHALL fail
   unless verification is strict.
2. `docs/scripts/update-verification-metadata.sh` SHALL write and verify the test apps' files together with the app's.

### Requirement 2: `build-apk` (M1, T2)

1. A pull request with a build-system change SHOULD compare the test apps' files with the base and build both test apps
   strictly.
2. A Dependabot pull request with a build-system change SHOULD get the test apps' regenerated files on its
   `deps-verify` branch, together with the app's.
3. The canary SHOULD also fail for a wrong checksum in each test app's file.

### Requirement 3: Documentation

1. `TECHNICAL.md` (*Dependency verification*) and `tools/test-apps/README.md` SHALL describe the test apps'
   verification; `TESTS.md` SHALL list checks 420–422 as not run.
