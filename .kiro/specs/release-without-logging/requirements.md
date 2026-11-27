# Requirements: builds with and without logging

Related: [design](design.md) · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [i18n rules](../../steering/keltkey-i18n.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md)

## Introduction

Today every build of KeltKey writes diagnostic messages to Android's system log, and the privacy policy says so.
After this change the version for everyday use, the release from Google Play, writes none: R8 removes every log call
from KeltKey and its libraries at build time, and a code scan proves it. Diagnostic release builds made on purpose
for troubleshooting keep their messages. Dev builds come in the same two kinds: the dev build with logging for
everyday development, testing and lint, and the dev build without logging, built like the release, so that CI and
developers test the release's removal of log calls without a Play build. Both dev builds are the same app and install
over each other. The privacy policy has one text for every build and points to a new "Version" block on the Info page
that states whether the installed build writes messages. A log line at app start is a spot check on the device; the
code scan is the proof.

The maintainer's decisions are recorded in the [design's decision log](design.md#0-decision-log-authority), which is
the authority.

## Glossary

- **Normal version:** a build without logging: a Play build with `LOGGING=off`, or the dev build without logging.
- **Version for testing and troubleshooting:** a build with logging: the dev build with logging, or a Play build with
  `LOGGING=on` (diagnostic build).
- **Dev build with logging:** `assembleDev` with `LOGGING` unset or `on`: debuggable, not minified (M21).
- **Dev build without logging:** `LOGGING=off assembleDev`: not debuggable, minified with R8 like a release without
  logging (M22).
- **Play build:** a release build, `assembleRelease` or `bundleRelease`, with `LOGGING=off` or `LOGGING=on`.
- **Code scan:** the check `checkReleaseNoLogging` over the release APK's and bundle's dex code, and its second
  instance `checkDevNoLogging` over the dev APK's dex code (T5).
- **Probe:** the `Log.i` call of M18 at app start, and its return value (T13).

## Requirements

### Requirement 1: The build switch

1. THE build SHALL read `LOGGING` with the values `on` and `off` for dev and Play builds, unset meaning on for dev
   builds (M1, T1).
2. A release build without `LOGGING` SHALL fail with the release check's message of design §4.1 (M23).
3. Any value other than `on` and `off` SHALL fail every build with the message of design §4.1.
4. `BuildConfig.LOGGING` SHALL tell the app whether the build writes messages (T2).

### Requirement 2: No log calls in the normal version

1. A release build SHALL use R8 with `-dontobfuscate`; a normal version SHALL also apply the rules of design §4.2,
   which remove every `android.util.Log` call from all code in the APK (M2, T3, T4).
2. `assembleRelease` and `bundleRelease` of a normal version SHALL fail when the code scan finds a call to
   `android.util.Log` other than `getStackTraceString`, naming it (M3, T5).
3. A diagnostic build SHALL keep its log calls and skip the scan (M4).
4. THE dev build with logging SHALL NOT be minified. THE dev build without logging SHALL NOT be debuggable, SHALL use
   R8 with `proguard-android-optimize.txt`, `proguard-rules.pro` and `proguard-no-logging.pro`, and `assembleDev`
   SHALL fail when `checkDevNoLogging` finds a call to `android.util.Log` other than `getStackTraceString` (M22, T5).

### Requirement 3: The policy

1. THE section *System log* SHALL consist of the texts of design §5.1, in that order, the same in every build (M6, M8).
2. `app_privacy_log_check` SHALL quote the heading "Version", the label "System log" and both line values verbatim, in
   every folder (M10, M11, T8); it SHALL show the Info icon directly before the page's name, decorative (M10).
3. Every new and changed text SHALL be translated in all 35 catalog folders and described in the catalog, and
   `app_privacy_updated` SHALL carry the implementation date (M14).

### Requirement 4: The Info page

1. THE *KeltKey* tab SHALL show, between *Codes* and *Legal*, the heading "Version", the build line unchanged, and the
   line "System log: no messages (normal version)" when `BuildConfig.LOGGING` is false and the probe returned 0 or
   less, and "System log: with diagnostic messages (version for testing and troubleshooting)" otherwise (M9).
2. THE app SHALL run the probe once per app start, `Log.i` with the tag `KeltKey` and the English message "Build with
   diagnostic messages (version for testing and troubleshooting)", and keep its result for the process's lifetime
   (M18, T13).
3. THE probe SHALL NOT replace `LOGGING` or the code scan (M18).
4. THE quoted "Version" in `app_privacy_log_check` SHALL be a link on the Info page that scrolls the *KeltKey* tab to
   the block *Version* and moves TalkBack's focus to its heading, and SHALL be plain text on the German screen (M19).
5. THE Info page's top bar SHALL show the decorative Info icon before its title (M20).

### Requirement 5: Exception messages

1. No exception message in `app/src/main` SHALL contain a site address, package name, credential id or key alias
   (M13, T9).

### Requirement 5a: The developer build's name

1. A listed dev build SHALL be named "KeltKey Dev" (`product_name` + " Dev"), with its app id unchanged (M17).
2. THE documentation SHALL call it the developer build, per design §8.

### Requirement 6: Requirements for the later release change

1. `TECHNICAL.md` *Release procedure (Google Play)* SHALL list M4 and M5 for the later release change, without
   instructions for building or uploading.

### Requirement 7: Documentation and gate

1. `TECHNICAL.md`, `README.md` and `TESTS.md` SHALL be updated per design §8.
2. The gate of design §9 SHALL pass: `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug`, with no
   new lint baseline or suppression; `LOGGING=off ./gradlew --no-daemon assembleDev` with `checkDevNoLogging`; and
   `assembleRelease` and `bundleRelease` with `LOGGING=off` and `checkReleaseNoLogging`.

### Requirement 8: Dev builds

1. THE build type `debug` SHALL be replaced by the build type `dev`, built with `assembleDev`; AGP's `debug` variant
   SHALL be disabled, and the default debug key SHALL stay the key-less fallback (M21, T16).
2. Both dev builds SHALL have the same application id (`app.keltkey.dev`, `localhost.keltkey.k‹khash7›` or
   `invalid.keltkey.pr‹N›.k‹khash7›`), the same signing key, the same name and the same `versionCode`, so that either
   installs over the other without losing keys or data (M26).
3. THE dev APK SHALL be named `‹application id›-logging.apk` in the dev build with logging and
   `‹application id›-nolog.apk` in the dev build without logging (M27, T17).
4. Unit tests and lint SHALL run only on the dev build with logging, as `testDevDebugUnitTest` and `lintDevDebug`;
   with `LOGGING=off` these tasks and AGP's own dev unit-test and lint tasks SHALL fail with the message of design
   §4.1 before they run (M24, T18).
5. `BuildConfig.DEBUG` SHALL follow the build: `true` in the dev build with logging, `false` in the dev build without
   logging and in Play builds (M25).

### Requirement 9: CI

1. THE job `build` of `build-apk.yml` SHALL build the dev build with logging on every push and pull request, with the
   configuration check, unit tests, lint, the signing certificate check, its own job summary and the artifact
   `keltkey-dev-logging-apk` (M28, T11).
2. THE job `build-nolog` SHALL run in parallel to `build` on pushes to the stable branches, listed once in
   `on.push.branches`, and on manual runs with `LOGGING` set to `off`; it SHALL run the configuration check, the dev
   build without logging with `checkDevNoLogging`, and the signing certificate check, and upload
   `keltkey-dev-nolog-apk` (M28).
3. Whenever both jobs ran, the job `combine` SHALL upload both APKs as the artifact `keltkey-dev-apks` (M28).

## Acceptance criteria

1. `assembleRelease` with `APPLICATION_ID`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL` set and `LOGGING=off` passes
   `checkReleaseNoLogging`; `dexdump -d` of the APK shows no invoke of `Landroid/util/Log;` other than
   `getStackTraceString`.
2. The same with the rule file not applied (a throwaway test copy of the build script) fails the scan, naming a
   method.
3. `LOGGING=on assembleRelease` succeeds without the scan, and its dex contains `Log` calls.
4. `bundleRelease` passes the scan.
5. `LOGGING=maybe assembleDev` fails with the message of design §4.1; `assembleRelease` with the release variables and
   without `LOGGING` fails, naming `LOGGING`; `LOGGING=off testDevDebugUnitTest` and `LOGGING=off lintDevDebug` fail
   with the message of design §4.1; `LOGGING=off assembleRelease` succeeds.
6. The APK of the dev build with logging is not minified (its dex still contains `Log` calls).
7. `PrivacyPolicyTest`, `BuildConfigTest` and `TranslationCatalogTest` pass.
8. The `grep` of design §6.3 finds no exception message with an identifier.
9. On the emulator, checks 293–297 pass.
10. `aapt2 dump badging` of both dev APKs of one build environment shows the same package, label and `versionCode`,
    and `apksigner` the same signer; only the APK of the dev build with logging is debuggable. For a listed build the
    label is "KeltKey Dev" and the package `app.keltkey.dev`.
11. `LOGGING=off assembleDev` passes `checkDevNoLogging`, which reports 0 `android.util.Log` calls.
12. In CI the job `build` passes, and a manual run with `LOGGING` set to `off` gives the artifact `keltkey-dev-apks`
    with `‹application id›-logging.apk` and `‹application id›-nolog.apk`.
13. Check 298 (install over each other, a real phone) is in `device-test.md` and `TESTS.md`, with its result.

## Out of scope

- The release pipeline, Play tracks, `versionCode` (the later release change; M4, M5 are its requirements).
- keltweb's copy of the policy (a later task).
- A switch in the app and log levels (M15).
