# Requirements: reviewed versions of okhttp and CameraX

Related: [design](design.md) ("M*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [test workflow](../ci-test-workflow/requirements.md)

## Introduction

Two libraries can change what KeltKey promises outside its own code:

- **okhttp and export rules.** KeltKey is published software. Under 15 CFR 742.15(b)(1), publicly available encryption
  source code is not subject to the EAR once it is publicly available, unless it implements non-standard cryptography;
  then the notification of 15 CFR 742.15(b)(2) is needed for it to be free of the EAR. KeltKey uses only standard
  cryptography through Android's APIs (signatures, HMAC, hashes, and TLS from the platform). okhttp is the one library
  in the app that touches cryptography: it uses the platform's TLS and has no cryptography of its own. A new okhttp
  version must therefore be checked for non-standard cryptography, and if it brings some, a notification is needed.
- **CameraX and the privacy policy.** The privacy policy says that the builds without logging write no log messages.
  CameraX ships native libraries that R8 and the code scan cannot change; the *Native code* check in `TECHNICAL.md`
  confirms them per version. A new CameraX version must be checked again.

## Requirement 1: a change of either version is noticed

1. The test workflow SHALL fail its required check `tests` when `gradle/libs.versions.toml` names another okhttp
   version than the one reviewed, and SHALL say that the new version must be checked for non-standard cryptography.
2. It SHALL do the same for CameraX, naming the *Native code* check in `TECHNICAL.md`.
3. The check SHALL run when `gradle/libs.versions.toml` changes, when the test workflow's own files change, and on a
   manual run.

## Out of scope

- Versions raised only transitively by another library: today no other library pulls in okhttp or CameraX.
- Doing the reviews themselves; the check only makes sure they are not skipped.
