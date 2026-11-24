# Requirements: fork-ready builds

Related: [design](design.md) · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [i18n rules](../../steering/keltkey-i18n.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [signed-build-policy](../signed-build-policy/design.md)

## Introduction

KeltKey is open source, and anyone may build it. Today every debug build is `app.keltkey.dev`, whoever builds it, so
a local build, a fork's build and upstream's beta collide on one phone; a build signed with the default debug key
becomes the same app as the beta; CI builds and uploads an APK without any keys; and the privacy policy stub does not
say why it is there or what a developer must do.

After this change the signing key decides what a debug build is. A build signed with the default debug key
(key-less) gets a reserved app id derived from its key, shows the stub, and prints a warning that it belongs in an
emulator. A build signed with an own key must be on a certificate list kept under its own app id, which comes from
the build variable `APPLICATION_ID`; an unlisted key fails the build. CI requires its configuration, except on fork
and Dependabot pull requests, which build key-less and upload no APK. The privacy policy texts explain the open
source situation, and new documentation explains how to start a fork and how to use the emulator.

The maintainer's decisions are recorded in the [design's decision log](design.md#0-decision-log-authority), which is
the authority.

## Glossary

- **Own key:** a signing key given with the four `KELTKEY_DEV_*` variables, whose alias is not `androiddebugkey`.
- **Key-less build:** a debug build signed with the default debug key: without the `KELTKEY_DEV_*` variables, or
  with a keystore whose alias is `androiddebugkey` (M8).
- **‹khash7› (key hash):** the first 7 lowercase hex characters of the signing certificate's SHA-256 (T3). It is
  the only hash in a key-less build's app id.
- **‹chash7› (commit hash):** the first 7 characters of the built commit, shown by the build line (signed-build-policy
  M19), never part of an app id.
- **List folder:** `app/signing-certificates/‹app id›/` with `debug.txt` and `release.txt` (M10).
- **Listed build:** a debug build with an own key whose certificate is on its list folder's `debug.txt`.
- **External pull request:** a pull request from a fork or by Dependabot (T13).
- **Stub, policy, build line, Play Console format:** as in signed-build-policy's glossary.

## Requirements

### Requirement 1: Policy texts

**User Story:** As a user of someone else's build, I want to understand why I see no privacy policy. As a developer
who built it, I want to know what to do.

1. THE *Developer* section SHALL start with `app_privacy_open_source` and continue with the new
   `app_privacy_responsible` (M1, M2).
2. THE stub SHALL consist of `app_privacy_open_source`, `app_privacy_stub` and `app_privacy_stub_developer`, in this
   order, with the texts of design §5.1 (M1, M3, M4).
3. THE stub SHALL name nobody and hold no link, URL, e-mail address or placeholder (M3).
4. EVERY new and changed text SHALL be translated in all 35 catalog folders and described in the catalog (M5).
5. `app_privacy_updated` SHALL carry the implementation date in every folder (M6).

### Requirement 2: App id and name

**User Story:** As a developer, I want my builds to never collide with upstream's or with builds from another key.

1. A build with an own key and every release build SHALL take its app id from `APPLICATION_ID`, which has no default
   and is validated (M7, T4).
2. A key-less build SHALL get `localhost.keltkey.k‹khash7›`, or `invalid.keltkey.pr‹n›.k‹khash7›` on a GitHub Actions
   pull request, and the name "KeltKey ‹khash7›" or "KeltKey PR #‹n›" (M8).
3. A listed build SHALL get `‹APPLICATION_ID›.dev` and the name "KeltKey Beta" (M9).
4. A key-less build SHALL ignore `APPLICATION_ID` and log one line if it is set (M7).
5. THE namespace SHALL stay `app.keltkey`, and nothing in the app SHALL depend on the app id (T16).

### Requirement 3: Certificate lists

**User Story:** As the maintainer, I want a fork's certificates to have no effect in my builds.

1. THE lists SHALL be `app/signing-certificates/‹app id›/debug.txt` and `release.txt`; upstream's SHALL move to
   `app.keltkey/` (M10).
2. A build SHALL use only the list folder of its own app id; a key-less build SHALL use none (M8, M10).
3. EVERY list folder SHALL be validated in every build (T8).
4. A build with an own key that is not on its `debug.txt` SHALL fail with the certificate's fingerprint in Play Console
   format and the list's path (M9).

### Requirement 4: The first build without a debug keystore

1. WHEN the default debug keystore does not exist, THE build SHALL let only AGP's signing validation create it and
   then stop with "run the build again", without compiling or packaging (M11, T7).
2. `prepareDebugKeystore` SHALL create it the same way and succeed (M11).
3. THE build SHALL never create or write a keystore itself (M11).

### Requirement 5: The warning

1. AFTER every successful key-less build that packaged a debug APK, THE build SHALL print the warning of design §4.7
   (M12).
2. THE warning SHALL NOT be printed for a build that packaged no APK, for a failed build, or for a listed or release
   build.

### Requirement 6: The build line

1. IN a key-less build THE build line SHALL add the key: "Build: local, key ‹khash7›", or the pull request's origin
   with its commit hash followed by ", key ‹khash7›": "Build: ‹owner›/‹repo›#‹n› (‹chash7›), key ‹khash7›" (M13).
2. IN every other build THE build line SHALL stay as it is.

### Requirement 7: CI

**User Story:** As the maintainer, I want every run with access to my configuration to use it, and outside
contributions to still get CI feedback.

1. A run that is not an external pull request SHALL fail before building when a keystore secret, `APPLICATION_ID`,
   `DEVELOPER_NAME` or `DEVELOPER_EMAIL` is missing, naming the missing ones and no value (M14, T14).
2. An external pull request SHALL prepare the debug keystore, build, test and lint key-less, upload the reports and
   SHALL NOT upload an APK (M15).
3. Dependabot SHALL get no keystore secrets (M15).
4. THE workflow SHALL keep the rules of `jk-github-repo` and SHALL NOT use `pull_request_target`.
5. `check-signing.sh` SHALL read the lists of `APPLICATION_ID`'s folder and report a key-less APK without a list check
   (T15).

### Requirement 8: Documentation

1. `FORKING.md` SHALL explain how to start a fork, in the order of design §8 (M20).
2. `TECHNICAL.md` SHALL describe the build kinds, the list folders, the first run, the warning and the CI rules, and
   get an *Emulator* section with the facts of M21 and its limitations (M17, M20, M21).
3. `README.md` SHALL say "developer" instead of "publisher" in *Privacy*.
4. `TESTS.md` and `device-test.md` SHALL carry checks 288–292; the *Specs* table SHALL get a row.

### Requirement 9: Gate

1. `./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug` SHALL pass key-less and as a listed build, with
   no new lint error, baseline or suppression.
2. THE build logic SHALL be verified by Gradle runs with prepared environments (design §9).

## Acceptance criteria

1. Key-less, with an existing debug keystore: `assembleDebug` succeeds; `aapt2 dump badging` shows
   `localhost.keltkey.k‹khash7›` and the label "KeltKey ‹khash7›"; the warning of design §4.7 is printed after the
   last task, directly before `BUILD SUCCESSFUL`; `BuildConfig.POLICY_CERTIFICATES` is empty and `SIGNING_KEY_ID` is ‹khash7›.
2. Key-less with a fresh `ANDROID_USER_HOME`: `assembleDebug` stops within seconds with the message of design §4.5,
   leaves no APK and a new `debug.keystore`; a second `assembleDebug` succeeds as in 1. `prepareDebugKeystore` on a
   fresh `ANDROID_USER_HOME` succeeds.
3. `testDebugUnitTest` alone, key-less, prints no warning.
4. Key-less with `GITHUB_ACTIONS=true`, valid `GITHUB_*` values, `PR_NUMBER=5` and `PR_HEAD_SHA`: the app id is
   `invalid.keltkey.pr5.k‹khash7›`, the label "KeltKey PR #5".
5. Key-less with `APPLICATION_ID` set: the build logs that it is ignored and the app id is as in 1.
6. Own key on `app/signing-certificates/app.keltkey/debug.txt`, `APPLICATION_ID=app.keltkey`: `app.keltkey.dev`,
   "KeltKey Beta", no warning, `POLICY_CERTIFICATES` holds that list.
7. Own key not on the list: the build fails, printing its fingerprint in Play Console format and the list's path.
8. Own key without `APPLICATION_ID`, with `APPLICATION_ID=1app.x`, with `APPLICATION_ID=localhost.x`: each fails with
   the message of design §4.3.
9. `assembleRelease` without `APPLICATION_ID` fails at `checkReleaseVariables` before `preReleaseBuild`.
10. A file directly in `app/signing-certificates/`, a folder named `1bad`, a folder without `release.txt`, and a
    broken line in another app id's folder each fail the build.
11. A keystore with alias `androiddebugkey` given through the `KELTKEY_DEV_*` variables gives a key-less build of
    that key.
12. A CI run on a branch of the repository without the repository variable `APPLICATION_ID` fails at *Check the
    configuration*, naming it (a `workflow_dispatch` run on a throwaway branch with the variable temporarily removed,
    or a local run of `check-config.sh`).
13. An external pull request's run (a fork pull request, or a local reproduction of its steps): *Prepare the debug
    keystore* succeeds, build, test and lint pass, the reports are uploaded, `keltkey-dev-apk` is not, and the job
    summary says "key-less build".
14. A push or manual run with the full configuration passes and uploads `keltkey-dev-apk` with `app.keltkey.dev`.
15. `PrivacyPolicyTest`, `BuildConfigTest` and `TranslationCatalogTest` pass.
16. On the device, checks 288–292 pass.

## Out of scope

- A guard check against pull requests that change upstream's list folder, defaults or policy texts (later, as a
  required workflow from another repository).
- Requiring keys for local builds.
- A configurable product name (M18).
- Accepting software keys in any build (M17).
- The release process (signed-build-policy M20).
