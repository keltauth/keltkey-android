# KeltKey — Design: builds with and without logging

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [i18n rules](../../steering/keltkey-i18n.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [signed-build-policy design](../signed-build-policy/design.md) · [fork-ready-builds design](../fork-ready-builds/design.md) · [app-privacy-policy design](../app-privacy-policy/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M31**, its technical decisions **T1–T20**. Decisions of
earlier specs are always qualified with their spec folder name.

## 0. Decision log (authority)

### Maintainer decisions

| # | Decision | Overrules |
|---|---|---|
| M1 | **A build switch `LOGGING` decides whether a build writes log messages**, for dev and Play builds alike: `on` or `off`. Unset is on for dev builds; a release build needs it (M23). There is no setting in the app and no log level: a build either writes its messages or it does not. | — |
| M2 | **A build without logging removes every `android.util.Log` call with R8**, from KeltKey's code and from every library in the APK, at build time. R8 is turned on for release builds and for the dev build without logging (M22). | — |
| M3 | **A check proves the removal:** after a build without logging, the build scans the code of its APK, and of a release's bundle, and fails if any call to `android.util.Log` is left. | — |
| M4 | **A diagnostic build** is a release build of the same commit with `LOGGING=on`: same app id, same signing, delivered only through a Google Play testing track of its own, never to production. How it is built and uploaded belongs to the later release change (signed-build-policy M20), which must meet M5. | — |
| M5 | **Requirements for the later release change:** (a) a diagnostic build has a higher `versionCode` than the release it is built from and a lower one than the next release; a proposal is `versionCode = version × 100 + n`, release `n = 0`, its diagnostic builds and re-uploads `n ≥ 1`, and both share the `versionName`; (b) diagnostic builds go to their own testing track with their own tester list; (c) the closed test before production (12 testers, 14 days) uses the normal release build, and its testers are never on the diagnostic track, because a user on several tracks gets the highest `versionCode`. | — |
| M6 | **One privacy policy text for every build**, in the app and on the website, because Google Play takes one privacy policy link per app, for every track. The section *System log* describes both kinds of version and tells the reader how to see which one is installed. | **app-privacy-policy M2**, as far as `app_privacy_log` is keltweb's text |
| M7 | **The two kinds of version are named "the normal version" and "versions for testing and troubleshooting"** ("die normale Version", "Versionen zum Testen und zur Fehlersuche"), in the policy and on the Info page. | — |
| M8 | **The section *System log*** consists of the texts of §5.1, in this order: intro, two list items, the check paragraph, the Android paragraph. | — |
| M9 | **A block "Version" on the Info page's *KeltKey* tab**, between *Codes* and *Legal*: the heading "Version", the build line unchanged, and the new line "System log: with diagnostic messages (version for testing and troubleshooting)" when `LOGGING` says the build writes messages or the probe (M18) returned more than 0, and "System log: no messages (normal version)" only when `LOGGING` says it does not and the probe returned 0 or less. Both cases are named explicitly. | **signed-build-policy M18**, as far as the build line stands directly above the heading *Legal* without a heading of its own |
| M10 | **The policy finds the block from anywhere it is read:** "on the ⟨Info icon⟩ Info page, in the section "Version" above the privacy policy" ("auf der ⟨Info icon⟩ Info-Seite im Abschnitt „Version“ über der Datenschutzerklärung"). The (i) is the Info button's icon (`Icons.Filled.Info`), drawn inline in place of `{info_icon}`, in every language directly before the page's name in reading order, and decorative: TalkBack reads only the page's name next to it. | — |
| M11 | **The policy quotes the line's two values verbatim**, so a reader can match the line to the policy. | — |
| M12 | **Android's own messages are named briefly:** Android writes messages about apps, for example when an app starts, uses the camera or crashes; KeltKey cannot prevent or delete them. | — |
| M13 | **Exception messages hold no site address, package name or identifier**, because a crash report shows them in the system log of every build. | — |
| M14 | **Every new and changed text is translated into all 35 catalog folders**; the binding German text changes, so `app_privacy_updated` gets the implementation date. | — |
| M15 | **Rejected: a switch in the app** to turn log messages on, and **build-specific policy texts**. The switch would have kept every log call in the release; build-specific texts cannot match the single policy link of Google Play. | — |
| M16 | **Out of scope:** the release pipeline, Play tracks and `versionCode` (the later release change, M4, M5); keltweb, which takes its texts from the app (signed-build-policy M15) and gets the new section in a later task. | — |
| M17 | **A listed dev build is named "KeltKey Dev" again**, `product_name` + " Dev": it is a developer build that never interferes with the passkeys and codes of a production install, not a beta published on Google Play. The app id `‹APPLICATION_ID›.dev` is unchanged, so an installed build keeps its data and stays turned on as a passkey service. The documentation calls it the developer build; README's "KeltKey is in beta" becomes "in development". | **setup-settings-info-tabs M20**, as far as the debug build's name is "‹product› Beta"; **fork-ready-builds M9**, as far as a listed build is named "KeltKey Beta" |
| M18 | **Besides `LOGGING`, the app runs a probe once per app start**, `Log.i("KeltKey", "Build with diagnostic messages (version for testing and troubleshooting)")`, and keeps its return value for the process's lifetime. The message is English and not translated. The probe is a spot check: `LOGGING` and the code scan stay, and the scan (M3) is the guarantee. | — |
| M19 | **The quoted "Version" of `app_privacy_log_check` is a link on the Info page:** a tap scrolls the *KeltKey* tab to the block *Version* and moves TalkBack's focus to its heading; the section *Privacy policy* stays expanded. TalkBack reads it as a link. The German version opened with *Show German version* shows the sentence without a link. keltweb is unchanged (M16). | — |
| M20 | **The Info page's top bar shows the Info icon before its title**, "← ⓘ Info", mirrored in right-to-left languages: decorative (TalkBack reads "Info"), in the title's colour and size, not clickable. Not on the German policy screen and not on the main tabs; `info_title` is unchanged. | — |
| M21 | **Four builds** (§2): the dev build with logging, the dev build without logging, and the Play build without and with logging. The build type `debug` is renamed `dev` (`initWith(debug)`; AGP's `debug` variant is disabled; the default debug key stays the key-less fallback); `assembleDev` builds either dev build. | **fork-ready-builds T7** and **T9**, as far as they name `validateSigningDebug` and `packageDebug` (now `validateSigningDev`, `packageDev`) |
| M22 | **The dev build without logging is built like a release without logging:** not debuggable, R8 with `proguard-android-optimize.txt`, `proguard-rules.pro` and `proguard-no-logging.pro`, and the code scan `checkDevNoLogging`. Since AGP 8.4 R8 only shrinks a debuggable build and skips its optimizations, so `-assumenosideeffects` would leave every `Log` call. The dev build with logging is debuggable and not minified. | — |
| M23 | **`LOGGING` is required for release builds only:** `checkReleaseVariables` names it with `APPLICATION_ID`, `DEVELOPER_NAME` and `DEVELOPER_EMAIL`, so a Play build never takes its logging from a default. | **fork-ready-builds T5**, as far as its check names three variables |
| M24 | **Unit tests and lint run only on the dev build with logging**, as `testDevDebugUnitTest` and `lintDevDebug`, aliases of AGP's `testDevUnitTest` and `lintDev`. With `LOGGING=off` the aliases and AGP's dev unit-test and lint tasks fail with a clear message before they run. | — |
| M25 | **`BuildConfig.DEBUG` can stay and follows the build:** `true` in the dev build with logging, `false` in the dev build without logging and in Play builds, where R8 removes the self-test fault switch it guards (strongbox-self-test T16). It is not forced. | — |
| M26 | **Both dev builds are the same app:** the same application id (`app.keltkey.dev`, `localhost.keltkey.k‹khash7›` or `invalid.keltkey.pr‹N›.k‹khash7›`), signing key, name and `versionCode`, so either installs over the other without losing keys or data. Check 298 verifies it by hand on a real phone. | — |
| M27 | **The dev APKs are named `‹application id›-logging.apk` and `‹application id›-nolog.apk`.** | — |
| M28 | **CI** (§7): the job `build` builds, tests and lints the dev build with logging on every push and pull request, with its own summary and artifact, as fast as before. The job `build-nolog` builds the dev build without logging in parallel, on pushes to the stable branches (`on.push.branches`, the only list) and on manual runs with `LOGGING` set to `off` on any branch. Whenever both ran, the job `combine` puts both APKs into one artifact. CI builds no release (out of scope). | — |
| M29 | **The Info line is unchanged:** the dev build without logging shows "System log: no messages (normal version)" like the Play build without logging. | — |
| M30 | **The build table of §2** is also in `TECHNICAL.md`. | — |
| M31 | **`.env.example` lists `LOGGING` only commented out**, with the note that a release build sets it on the command line, so a dev setting in `.env` never turns a release into one with logging. | — |

### Technical decisions

| # | Decision | Where |
|---|---|---|
| T1 | **`LOGGING`** is read with `buildVariable` (trimmed, blank = unset). Values `on` and `off`; anything else fails every build at configuration. Unset: on for dev builds; `checkReleaseVariables` fails a release build (M23). With `off`, the guard of T18 refuses unit tests and lint. | §4.1 |
| T2 | **`BuildConfig.LOGGING`** (boolean) per variant: the dev build's or the release's logging (T1); the Info line uses it together with the probe (T13). | §4.1 |
| T3 | **R8 for release:** `isMinifyEnabled = true`, `proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")`, plus `"proguard-no-logging.pro"` when logging is off. `proguard-rules.pro` holds `-dontobfuscate` (stack traces stay readable; the source is open anyway) and only the keep rules the release build is shown to need. No resource shrinking. | §4.2 |
| T4 | **`proguard-no-logging.pro`** marks `Log.v`, `d`, `i`, `w`, `e`, `wtf` and `println` as without side effects and returning `0`, and `Log.isLoggable` as without side effects and returning `false`, in one `-assumenosideeffects` block. A separate `-assumevalues` for `isLoggable` and rules without return values left calls whose result is used (task 1; maintainer decision on §4.4 fact 2). | §4.2 |
| T5 | **One scan class, two instances:** `checkReleaseNoLogging` (release APK and bundle) and `checkDevNoLogging` (dev APK; the bundle input is optional) run `dexdump -d` from the configured build-tools over every `classes*.dex`, and fail, naming the build, the class and the method, on any `invoke` of a method of `Landroid/util/Log;` other than `getStackTraceString`. `assembleRelease` and `bundleRelease` depend on the first, `assembleDev` on the second, when their logging is off. | §4.3 |
| T6 | **The Info block** uses `InfoHeading(stringResource(R.string.info_version_heading))` and two `Text`s in `bodyMedium` / `onSurfaceVariant`, in one `Column` like the other blocks. | §6.2 |
| T7 | **New strings** `info_version_heading`, `info_log`, `info_log_none`, `info_log_diagnostic`, `app_privacy_log_intro`, `app_privacy_log_normal`, `app_privacy_log_testing`, `app_privacy_log_check`, `app_privacy_log_android`; removed `app_privacy_log`; changed `app_privacy_updated`. | §5 |
| T8 | **`PrivacyPolicyTest` checks the quotes:** in every folder, `app_privacy_log_check` contains `info_version_heading`, the label of `info_log` (its text before `%1$s`, without the colon and spaces), `info_log_none` and `info_log_diagnostic`. | §9 |
| T9 | **The four exception messages with an identifier** become fixed texts: `Authenticator.kt` "credential excluded", "credential is in the trash", "credential deleted or trashed during the prompt"; `GetPasskeyActivity.kt` "no row for the credential id". A log line that needs the identifier for diagnosis logs it itself. | §6.3 |
| T10 | **Each emulator check uses the build it is about** (§10): the Play-version checks (app name "KeltKey", release certificate list, not debuggable) use **R**, a release APK built with `LOGGING=off` and signed with a throwaway key for installing; the checks of the build with logging use **D**, the dev build with logging; every other check uses **N**, the dev build without logging. | §10 |
| T11 | **CI** as §7: `build-apk.yml` with the jobs `build`, `build-nolog` and `combine`; no release builds (the later release change). | §7 |
| T12 | **Facts to verify first** (task 1): §4.4. | §4.4 |
| T13 | **The probe** runs in `KeltKeyApplication.onCreate()` after `super.onCreate()` and stores the `Int` in `KeltKeyApplication.logProbe` (0 until set, `private set`); `MainActivity` passes it to `InfoScreen`, which shows the diagnostic value when `BuildConfig.LOGGING || logProbe > 0`. In a normal version T4's `return 0` removes the call and puts 0 there; in a diagnostic build the call writes and returns the bytes written; a failed write in a debug build is covered by `BuildConfig.LOGGING`. | §6.4 |
| T14 | **The link** is found as the first occurrence of `info_version_heading` in the text between quotation marks (`quotedAt`, spaces and no-break spaces allowed inside the marks), without a placeholder; without one the text has no link. `PolicyText.versionLink` marks the text; `PrivacyPolicyBody` takes `onShowVersion`, which only `InfoScreen` passes. The tap calls `BringIntoViewRequester.bringIntoView()` on the block's `Column`, then `FocusRequester.requestFocus()` on its heading, made `focusable()`. | §6.1, §6.2 |
| T15 | **The Info icon** is one `InlineTextContent` (`Placeholder(1.2.em, 1.2.em, TextCenter)`, `Icon(Icons.Filled.Info, contentDescription = null)`) with the alternate text `" "`, because an empty alternate text is not allowed. The policy text and the Info page's title use it. | §6.1, §6.2 |
| T16 | **The dev build type:** `buildTypes { create("dev") { initWith(getByName("debug")) … } }`, `testBuildType = "dev"` (AGP creates unit-test tasks only for `testBuildType`), `androidComponents.beforeVariants(selector().withBuildType("debug")) { enable = false }`; `"devImplementation"` replaces `debugImplementation`; the keystore tasks use `validateSigningDev`, the warning `packageDev`. | §4.5 |
| T17 | **The file names** are set with `VariantOutput.outputFileName`: the variant's `applicationId` + `-logging.apk` or `-nolog.apk`. | §4.5 |
| T18 | **The guard `checkDevTestLogging`** fails with `LOGGING=off`; `testDevUnitTest`, `lintDev`, AGP's other dev lint tasks, `preDevUnitTestBuild` and the aliases `testDevDebugUnitTest` (→ `testDevUnitTest`) and `lintDevDebug` (→ `lintDev`) depend on it. | §4.5 |
| T19 | **No lint in the dev build without logging:** AGP adds lint vital to the assemble chain of a non-debuggable build; the `lintVital*Dev` tasks and `generateDevLintVitalReportModel` are disabled when logging is off. | §4.5 |
| T20 | **`check-signing.sh`** reads `app/build/outputs/apk/dev/*.apk` and names the APK's file in its summary heading. | §7 |

## 1. Overview

A build switch decides whether a build writes log messages. Builds without logging, the Play build and the dev build
alike, lose every `Log` call through R8, proven by a code scan. The two dev builds are one app built two ways, so
developers and CI test the removal of log calls without a Play build. The privacy policy has one text for every build and points to a new "Version"
block on the Info page, which states for each build whether it writes messages. A log line at app start, which R8
removes like every other, is a spot check on the device and also decides the Info line. A diagnostic build is the release
with logging on; how it reaches a tester is a requirement for the later release change.

**Technology stack (locked):** as fork-ready-builds §1, plus R8 from AGP 9.4.1 and `dexdump` from the build-tools AGP uses (`android.buildToolsVersion`, 36.0.0 for AGP 9.4.1; task 1).

## 2. Who gets what

| Build | Command | Logging | Debug build (DEBUG, debuggable) | R8 | Automated CI checks |
|---|---|---|---|---|---|
| Dev with logging | `assembleDev` | yes | true | no | configuration check (check-config.sh); unit tests (`testDevDebugUnitTest`); lint (`lintDevDebug`); signing certificate check (check-signing.sh) |
| Dev without logging | `LOGGING=off assembleDev` | no | false | yes, with proguard-no-logging.pro | configuration check; `checkDevNoLogging` scan (part of the build); signing certificate check |
| Play without logging | `LOGGING=off assembleRelease` / `bundleRelease` | no | false | yes, with proguard-no-logging.pro | none: CI doesn't build releases (out of scope) |
| Play with logging | `LOGGING=on assembleRelease` / `bundleRelease` | yes | false | yes, without proguard-no-logging.pro | none: CI doesn't build releases (out of scope) |

The Info line "System log:" reads "no messages (normal version)" in the two builds without logging and "with
diagnostic messages (version for testing and troubleshooting)" in the two with logging (M9, M29). Android's own
messages (M12) are written in every build.

The Info line follows M9. A release built without logging whose probe call was not removed would show the diagnostic
line, and the code scan fails such a build (M3).

## 3. Files

| File | Change |
|---|---|
| `app/build.gradle.kts` | §4; the listed dev build's `app_name` becomes `"$productName Dev"` (M17) |
| `app/proguard-rules.pro`, `app/proguard-no-logging.pro` (new) | §4.2 |
| `app/src/main/res/values*/strings.xml` (35) | §5 |
| `i18n/TRANSLATION_KEYS.md` | §5.4 |
| `app/src/main/java/app/keltkey/ui/onboarding/PrivacyPolicy.kt`, `InfoScreen.kt`, `InfoParts.kt` | §6.1, §6.2 |
| `app/src/main/java/app/keltkey/KeltKeyApplication.kt`, `ui/MainActivity.kt` | §6.4, §6.2 |
| `app/src/main/java/app/keltkey/authenticator/Authenticator.kt`, `provider/GetPasskeyActivity.kt` | §6.3 |
| `app/src/test/java/app/keltkey/ui/onboarding/PrivacyPolicyTest.kt`, `app/src/test/java/app/keltkey/BuildConfigTest.kt` | §9 |
| `TECHNICAL.md`, `README.md`, `TESTS.md`, `FORKING.md`, `.env.example` (new) | §8 |
| `.kiro/steering/keltkey-build-env.md`, `.kiro/steering/keltkey-i18n.md` | §8 (the gate) |
| `.github/workflows/build-apk.yml`, `.github/workflows/check-signing.sh` | §7 |

## 4. Build

### 4.1 `LOGGING` (M1, M23, M24, T1, T2, T18)

| Condition | Message |
|---|---|
| value other than `on` / `off` | "LOGGING must be on or off." |
| `assembleRelease` or `bundleRelease` without `LOGGING` (or another release variable, or with an invalid `APPLICATION_ID`) | "A release build needs APPLICATION_ID, DEVELOPER_NAME, DEVELOPER_EMAIL and LOGGING. Not set: ‹names›. ‹app id problem› See TECHNICAL.md, Developer and signed builds." |
| `LOGGING=off` with a unit-test or lint task of the dev build (`testDevDebugUnitTest`, `lintDevDebug`, `testDevUnitTest`, `lintDev`, …) | "Unit tests and lint run only on the dev build with logging; run them with LOGGING unset or on." |

The first check runs at configuration. The release check is `checkReleaseVariables` (fork-ready-builds T5), the third
the guard of §4.5. `BuildConfig.LOGGING` is set per variant with `buildConfigField`: `LOGGING != off` for `dev`,
`LOGGING == on` for `release`.

### 4.2 R8 (M2, T3, T4)

`release { isMinifyEnabled = true; proguardFiles(…) }` as T3; the logging file is added when logging is off.
`proguard-no-logging.pro`:

```proguard
# release-without-logging M2, T4: every android.util.Log call is removed from a release build without logging.
-assumenosideeffects class android.util.Log {
    public static int v(...) return 0;
    public static int d(...) return 0;
    public static int i(...) return 0;
    public static int w(...) return 0;
    public static int e(...) return 0;
    public static int wtf(...) return 0;
    public static int println(...) return 0;
    public static boolean isLoggable(java.lang.String, int) return false;
}
```

The return values matter: R8 keeps a call whose result is used (a Kotlin `when` branch or lambda whose value is the
`Log` call, CameraX's `Logger.isLogLevelEnabled`) unless the rule says what it returns. Task 1 found such calls
left by rules without return values and by a separate `-assumevalues` for `isLoggable`. They also make the probe
(M18) read 0 in a normal version: R8 removes its call and uses 0 as its value.

`proguard-rules.pro` starts with `-dontobfuscate` and a comment naming T3. Keep rules are added only for a failure
seen in the release build or on the emulator (§10), each with a comment naming the class and the failure.

### 4.3 The code scan (M3, M22, T5)

One task class, two instances. `checkReleaseNoLogging` takes the release APK (`app/build/outputs/apk/release/*.apk`)
and the bundle's dex files as inputs; `checkDevNoLogging` takes the dev APK (`app/build/outputs/apk/dev/*.apk`) and no
bundle. Each unpacks every `classes*.dex` to its own build directory, runs `$sdk/build-tools/$version/dexdump -d` on
each, writes `app/build/reports/‹task›.txt` ("‹n› dex files scanned, ‹m› android.util.Log calls found") and fails with
"android.util.Log is still called in a release build without logging: ‹class›.‹method› (‹n› more). See
release-without-logging M2." (`checkDevNoLogging`: "… in a dev build without logging: …"). The build-tools version is
the one AGP uses (`android.buildToolsVersion`).

### 4.4 Facts to verify first (T12)

| Fact | If it does not hold |
|---|---|
| a release build with R8 (T3) builds, and the app starts and runs the walkthrough of §10 check 296 | add the minimal keep rules (§4.2); if more than a few are needed, stop and ask the maintainer |
| `-assumenosideeffects` removes the `Log` calls of library code too (CameraX, Room, AndroidX), and `isLoggable` calls are removed | stop and ask the maintainer (task 1: they were not with rules without return values and a separate `-assumevalues`; decided: §4.2's rules with return values) |
| the build-tools AGP uses (36.0.0; task 1) contain `dexdump`, and its `-d` output names the invoked methods | use `apkanalyzer dex code` or another SDK tool that lists invoked methods; if none, stop and ask |
| the dev build with logging is unchanged by T3 (no minification) | stop and ask the maintainer |

### 4.5 Dev builds (M21, M22, M24, M25, M27, T16–T19)

```kotlin
android {
    testBuildType = "dev"                                       // T16
    buildTypes {
        create("dev") {
            initWith(getByName("debug"))                        // the default debug key stays the key-less fallback
            signingConfigs.findByName("dev")?.let { signingConfig = it }
            isPseudoLocalesEnabled = true
            isDebuggable = devLogging                           // M22, M25: BuildConfig.DEBUG follows it
            isMinifyEnabled = !devLogging
            if (!devLogging) proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro", "proguard-no-logging.pro")
        }
    }
}
androidComponents.beforeVariants(androidComponents.selector().withBuildType("debug")) { it.enable = false }
```

`devLogging` is `LOGGING != off`. The per-variant code that set the debug variant's app id, name and certificate list
(fork-ready-builds §4.4) does so for `dev`, for both dev builds alike (M26). It also sets each dev output's
`outputFileName` to the app id + `-logging.apk` or `-nolog.apk` (T17). With logging off, `assembleDev` depends on
`checkDevNoLogging` (§4.3), and the `lintVital*Dev` tasks and `generateDevLintVitalReportModel` are disabled (T19).

The guard `checkDevTestLogging` (group *verification*) fails with §4.1's third message when `LOGGING=off`. The aliases
`testDevDebugUnitTest` → `testDevUnitTest` and `lintDevDebug` → `lintDev` (group *verification*) are the names in CI,
the docs and the gate; Android Studio's test runner keeps calling AGP's own names. Reports keep AGP's names
(`lint-results-dev.*`, `reports/tests/testDevUnitTest/`).

## 5. Strings

### 5.1 Texts

| Key | English (`values/`, `values-en-rCA/`, `values-en-rGB/`) | German (`values-de-rDE/`, binding, `values-de-rCH/`) |
|---|---|---|
| `info_version_heading` | Version | Version |
| `info_log` | System log: %1$s | Systemprotokoll: %1$s |
| `info_log_none` | no messages (normal version) | keine Meldungen (normale Version) |
| `info_log_diagnostic` | with diagnostic messages (version for testing and troubleshooting) | mit Diagnosemeldungen (Version zum Testen und zur Fehlersuche) |
| `app_privacy_log_intro` | Whether KeltKey writes messages to Android's system log depends on the version you have: | Ob KeltKey Meldungen in das Systemprotokoll von Android schreibt, hängt von deiner Version ab: |
| `app_privacy_log_normal` (list item) | The normal version, as installed from Google Play, writes no messages to the system log. | Die normale Version, wie sie aus Google Play installiert wird, schreibt keine Meldungen in das Systemprotokoll. |
| `app_privacy_log_testing` (list item) | Versions for testing and troubleshooting write diagnostic messages. You only have one if you installed it on purpose for testing. Its messages can contain site addresses, the package names of apps that ask KeltKey for a passkey, shortened identifiers of your passkeys and TOTP codes, and error details, which can themselves contain an address and other details but never secret keys. Components that KeltKey contains, such as the camera library, can write messages there too. KeltKey does not send any of them anywhere. | Versionen zum Testen und zur Fehlersuche schreiben Diagnosemeldungen. Eine solche Version hast du nur, wenn du sie bewusst zum Testen installiert hast. Ihre Meldungen können Adressen von Websites enthalten, die Paketnamen von Apps, die KeltKey um einen Passkey bitten, gekürzte Kennungen deiner Passkeys und TOTP-Codes sowie Fehlerdetails, die ihrerseits eine Adresse und andere Details enthalten können, aber nie geheime Schlüssel. Auch Komponenten, die KeltKey enthält, etwa die Kamerabibliothek, können dort Meldungen schreiben. KeltKey sendet keine dieser Meldungen irgendwohin. |
| `app_privacy_log_check` | You can see which version you have on the {info_icon} Info page, in the section "Version" above the privacy policy: the line "System log:" reads either "no messages (normal version)" or "with diagnostic messages (version for testing and troubleshooting)". | Welche Version du hast, siehst du auf der {info_icon} Info-Seite im Abschnitt „Version“ über der Datenschutzerklärung: Die Zeile „Systemprotokoll:“ lautet entweder „keine Meldungen (normale Version)“ oder „mit Diagnosemeldungen (Version zum Testen und zur Fehlersuche)“. |
| `app_privacy_log_android` | Android itself also writes messages about apps to the system log, for example when an app starts, uses the camera or crashes. KeltKey cannot prevent this or delete them; restarting your phone deletes them. | Android selbst schreibt ebenfalls Meldungen über Apps in das Systemprotokoll, zum Beispiel wenn eine App startet, die Kamera nutzt oder abstürzt. KeltKey kann das nicht verhindern und diese Meldungen nicht löschen; ein Neustart deines Smartphones löscht sie. |
| `app_privacy_updated` | Last updated: ‹implementation date› | Zuletzt aktualisiert: ‹implementation date› |

`app_privacy_log` is removed from every folder and the catalog. `values-de-rCH` writes „ss“ for „ß“ as everywhere
in that folder. The other 30 folders translate per `keltkey-i18n.md` (M14), with the folder's quotation marks; the
terms of M7 are translated once per folder and used identically in the policy and on the Info page (T8). `{info_icon}`
stands directly before the page's name in reading order (not before the word for "page"; before an inflected name too)
and is drawn as the Info button's icon (§6.1); the phrase "in the section" is translated in every folder, the quote of
`info_version_heading` stays exact. The binding German text is the table's.

### 5.2 Positions

`info_version_heading`, `info_log`, `info_log_none`, `info_log_diagnostic` stand after `info_build_key`; the five
`app_privacy_log_*` texts replace `app_privacy_log` after `app_privacy_log_heading`.

### 5.3 Constraints

`info_log` holds `%1$s` once. `info_log_none` and `info_log_diagnostic` hold no placeholder. The policy texts hold no
`%`, no link and no name. `app_privacy_log_check` holds `{info_icon}` once; it is not a format placeholder. Its quoted `info_version_heading` is
the link of M19.

### 5.4 Catalog (`i18n/TRANSLATION_KEYS.md`)

- `info_version_heading` (new): "Heading of the Info page's block that names this build, above *Legal* on the
  *KeltKey* tab. Section heading (TalkBack: heading). Quoted by `app_privacy_log_check`: keep both identical."
- `info_log` (new): "Second line of the block *Version*, below the build line `info_build`: whether this build writes
  messages to Android's system log. A label with a colon like 'Build:'; `%1$s` is `info_log_none` or
  `info_log_diagnostic`. Its label is quoted by `app_privacy_log_check`: keep both identical."
- `info_log_none` (new): "Fills `%1$s` of `info_log` in the normal version, which writes no messages to the system log.
  'normal version' is the term of `app_privacy_log_normal`. Quoted verbatim by `app_privacy_log_check`."
- `info_log_diagnostic` (new): "Fills `%1$s` of `info_log` in a version for testing and troubleshooting, which writes
  diagnostic messages. The term in brackets is that of `app_privacy_log_testing`. Quoted verbatim by
  `app_privacy_log_check`."
- `app_privacy_log_intro` (new): "First paragraph of the policy's *System log* section, introducing the two list
  items `app_privacy_log_normal` and `app_privacy_log_testing`; ends with a colon."
- `app_privacy_log_normal` (new): "List item: the normal version, as Google Play installs it, writes no messages to the
  system log. 'normal version' = the version for everyday use, the same term as in `info_log_none`."
- `app_privacy_log_testing` (new): "List item: versions for testing and troubleshooting, which a user only has after
  installing one on purpose, write diagnostic messages; what they can contain; components of the app can write there
  too; nothing is sent anywhere. The term is the same as in `info_log_diagnostic`. No gendered word for the tester."
- `app_privacy_log_check` (new): "Paragraph after the two list items: where on the Info page (named by its Info button)
  the user sees which version is installed. Quotes `info_version_heading`, the label of `info_log` and both values
  `info_log_none` and `info_log_diagnostic` verbatim, in the folder's quotation marks. 'in the section' names the block
  *Version*; on the Info page the quoted `info_version_heading` is a link to that block, so keep it in quotation marks.
  `{info_icon}` is not a text placeholder: the app draws the Info button's (i) icon there, decorative (TalkBack reads
  nothing for it, the page's name follows). Keep it once, directly before the page's name in reading order ('on the
  {info_icon} Info page', German 'auf der {info_icon} Info-Seite', French 'la page {info_icon} Infos'), not before the
  word for 'page'; where the name is inflected or joined to the word for 'page', still directly before the name."
  `info_version_heading` adds "The quoted heading in `app_privacy_log_check` is a link to this block."; `info_title`'s
  use (1) adds "after the Info button's (i) icon (decorative)"; the *Placeholders* paragraph says to keep `{info_icon}`
  directly before the page's name.
- `app_privacy_log_android` (new): "Last paragraph of *System log*: Android itself writes messages about apps, which
  KeltKey cannot prevent or delete; a restart deletes them."
- `app_privacy_log`: removed. `app_privacy_updated`: unchanged context.
- The count line follows the change (eight more translatable keys).

## 6. App

### 6.1 `PrivacyPolicy.kt` (M8)

The *System log* section's texts become `app_privacy_log_intro`, `app_privacy_log_normal` (`LIST_ITEM`),
`app_privacy_log_testing` (`LIST_ITEM`), `app_privacy_log_check`, `app_privacy_log_android`. `POLICY_TEXT_IDS`
follows from `POLICY_SECTIONS`.

`PolicyTextLine`, which draws every policy text, replaces the first `{info_icon}` (`INFO_ICON_TOKEN`) of a text with
`appendInlineContent`, alternate text `INFO_ICON_ALT = " "`: the icon is decorative, TalkBack reads the paragraph with
nothing at the icon, and the page's name follows it (M10, T15; an empty alternate text is not allowed). The inline
content `INFO_ICON_CONTENT` is a `Placeholder(1.2.em, 1.2.em, PlaceholderVerticalAlign.TextCenter)` drawing
`Icon(Icons.Filled.Info, contentDescription = null)`, sized to the text line. Texts without the token are drawn as
before; only `app_privacy_log_check` holds it.

The link (M19, T14): `PolicyText(R.string.app_privacy_log_check, versionLink = true)` marks the text.
`PrivacyPolicyBody` takes `onShowVersion: (() -> Unit)? = null` (last parameter) and, for a `versionLink` text when
`onShowVersion` is given, passes `info_version_heading` as `linkText` to `PolicyTextLine`. `quotedAt(text, word)` finds
the first occurrence of the word whose nearest characters before and after, skipping spaces, U+00A0 and U+202F, are
quotation marks (`"'«»‹›„“”‚‘’「」『』`, every folder's marks); that occurrence becomes a `LinkAnnotation.Clickable`
styled like `LinkedText` (primary colour, underline), which TalkBack reads as a link. Without a quoted occurrence the
text is drawn without a link. `GermanPrivacyScreen` passes no `onShowVersion`, so the German version has no link.

### 6.2 `InfoScreen.kt` (M9, T6)

The build line's `Text` moves into a new `Column(Modifier.fillMaxWidth(), verticalArrangement =
Arrangement.spacedBy(8.dp))` with `InfoHeading(stringResource(R.string.info_version_heading))` first and, after the
build line,

```kotlin
// The log line (release-without-logging M9, M18): both cases named explicitly.
Text(
    stringResource(R.string.info_log, stringResource(if (BuildConfig.LOGGING || logProbe > 0) R.string.info_log_diagnostic else R.string.info_log_none)),
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)
```

The build line's comment gains "inside the block *Version* (release-without-logging M9)". `InfoScreen` takes a new
parameter `logProbe: Int` (last, after `policyAccess`), passed by `MainActivity`.

The jump (M19, T14): `InfoScreen` remembers a `BringIntoViewRequester` and a `FocusRequester`. The block's `Column`
gets `.bringIntoViewRequester(versionView)`; its heading is `InfoHeading(…, Modifier.focusRequester(versionFocus)
.focusable())`, for which `InfoHeading` (`InfoParts.kt`) takes an optional `modifier`. `PrivacyPolicyBody` gets
`onShowVersion = { scope.launch { versionView.bringIntoView(); versionFocus.requestFocus() } }`: the *KeltKey* tab
scrolls the least distance until the block is in view, and the heading's input focus moves TalkBack's focus there.
`privacyExpanded` is not touched. The heading is also a keyboard focus stop.

The title (M20, T15): the `TopAppBar` title is one `Text` of `appendInlineContent(INFO_ICON_ID, INFO_ICON_ALT)`, a
space and `info_title`, with `inlineContent = INFO_ICON_CONTENT`: the icon in the title's colour (`LocalContentColor`)
and size, not clickable, TalkBack reads "Info"; in right-to-left languages it stands to the right of the title.

### 6.3 Exception messages (M13, T9)

The four messages of T9 lose their identifier. `grep` for `Exception(` and `error(` with a `$` in their message in
`app/src/main` then finds only messages without a site address, package name, credential id or alias (`Licenses.kt`'s
JSON key names and a screen lock status number are not personal data).

### 6.4 The probe (M18, T13)

```kotlin
class KeltKeyApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }

    var logProbe: Int = 0
        private set

    override fun onCreate() {
        super.onCreate()
        logProbe = Log.i(TAG, "Build with diagnostic messages (version for testing and troubleshooting)")
    }
}

private const val TAG = "KeltKey"
```

The code scan (§4.3) stays the guarantee; the probe only shows on the device what the build did.

## 7. Workflow (M28, T11, T20)

`.github/workflows/build-apk.yml`:

- **Triggers:** `push` to `on.push.branches` (`[main]`, the list of stable branches, kept only there), `pull_request`,
  and `workflow_dispatch` with the input `LOGGING`, `type: choice`, options `"on"` and `"off"` (quoted, because YAML 1.1
  reads bare on and off as booleans), default `"on"`.
- **`build`** (job id unchanged): as before, with `LOGGING: "on"` and
  `./gradlew assembleDev testDevDebugUnitTest lintDevDebug`; then `check-signing.sh`, the artifact
  `keltkey-dev-logging-apk` from `app/build/outputs/apk/dev/*.apk`, and `reports` with `lint-results-dev.*`, `tests/`
  and `test-results/`. Its job summary and artifact appear when it finishes, independent of the other jobs.
- **`build-nolog`**, `if: github.event_name == 'push' || (github.event_name == 'workflow_dispatch' && inputs.LOGGING == 'off')`:
  the same setup steps as `build`, the configuration check (`check-config.sh`), *Decode dev keystore*,
  `LOGGING: "off"` and `./gradlew assembleDev` (which runs `checkDevNoLogging`), `check-signing.sh`, the artifact
  `keltkey-dev-nolog-apk`, the report `reports-nolog` (`checkDevNoLogging.txt`) and *Remove dev keystore*. It never runs
  on pull requests, so it has no `EXTERNAL_PR` conditions.
- **`combine`**, `needs: [build, build-nolog]` (skipped when `build-nolog` is skipped): `actions/download-artifact` with
  `pattern: keltkey-dev-*-apk` and `merge-multiple: true`, a one-line check that there are two APKs, and the artifact
  `keltkey-dev-apks` with both.
- `check-signing.sh` reads `app/build/outputs/apk/dev/*.apk` (one APK per job) and writes the heading "Signing
  certificate of ‹file name›".

No `${{ }}` inside `run:`; every script over 5 lines is a file next to the workflow.

## 8. Documentation

- `TECHNICAL.md`:
  - *Dev and release builds*: `LOGGING` and the table of §2; R8 in release builds with `-dontobfuscate`; the code scan;
    the probe (M18) and the rule of M9.
  - *Release procedure (Google Play)*: the requirements of M4 and M5 for the later release change.
  - *Behaviour reference › Main screens*: the block *Version* with the two lines, the policy's *Version* link to it
    (M19) and the Info icon before the Info page's title (M20).
  - *Specs* table: `` | — | Builds with and without logging | `release-without-logging` | ``.
  - *Building*, *Getting an APK*, *Emulator*, *Testing* and *Developer and signed builds*: the task names of §2 and
    §4.5, the APK names (M27), the three CI artifacts (§7), `LOGGING` in the release check (M23), and that release
    builds set `LOGGING` on the command line; *Dev and release builds*: the table of §2 (M30), M22–M26.
- `README.md`, *Getting KeltKey*: the artifact `keltkey-dev-logging-apk` and `adb install -r app.keltkey.dev-logging.apk`;
  runs on `main` also offer `keltkey-dev-apks` with the dev build without logging, which installs over the other.
- `FORKING.md`, `.kiro/steering/keltkey-build-env.md`, `.kiro/steering/keltkey-i18n.md`: the new task names and the
  gate of §9.
- `.env.example` (new, M31): every build variable commented out, grouped (dev signing key, app id and developer,
  `LOGGING`), for `dotenvx run -- ./gradlew assembleDev`.
- **The name "KeltKey Dev" (M17):** `README.md`, `TECHNICAL.md` and `FORKING.md` name the listed dev build
  "KeltKey Dev" and call it the developer build; README's "KeltKey is in beta" becomes "KeltKey is in development",
  and "the beta build" becomes "the developer build". `i18n/TRANSLATION_KEYS.md`: the two contexts that name "KeltKey
  Beta" name "KeltKey Dev". `TESTS.md`: the note on older names reads that older checks call the debug build "KeltKey
  Dev" or "KeltKey Beta" and that it is "KeltKey Dev" again since release-without-logging; the checks themselves are
  not rewritten. `docs/research/` is a dated record and stays.
- `README.md`, *Privacy*: one bullet: the version from Google Play writes no messages to Android's system log;
  versions for testing write diagnostic messages; the Info page shows which one you have.
- `TESTS.md`: the summary and the short forms of checks 293–298; the short forms of 293 and 295 name the probe line;
  the unit-test task `testDevDebugUnitTest`.
- README *Privacy* is unchanged by the probe (its bullet stays true).

## 9. Tests

| What | Kind | How |
|---|---|---|
| strings | unit, `PrivacyPolicyTest` | T8 in every folder; `info_log` holds `%1$s` once; `shownKeys` follows the section's new texts; the quoted heading is the link's anchor (T14); no new unit test |
| `BuildConfig` | unit, `BuildConfigTest` | `BuildConfig.LOGGING` is `true` in the dev unit tests |
| catalog | unit, `TranslationCatalogTest` | unchanged; covers the new and the removed keys |
| build logic | Gradle runs | under `.agents/`: `LOGGING=off assembleRelease` (with `APPLICATION_ID` and the developer variables) passes `checkReleaseNoLogging`; the same with a deliberate `Log.d` left in a test copy of the rule file removed fails it, naming the method; `LOGGING=on assembleRelease` skips the scan and its dex still contains `Log` calls; `assembleRelease` without `LOGGING`, `LOGGING=off testDevDebugUnitTest`, `LOGGING=off lintDevDebug`, `LOGGING=off testDevUnitTest` and `LOGGING=maybe assembleDev` fail with §4.1's messages; `bundleRelease` passes the scan; `LOGGING=off assembleDev` passes `checkDevNoLogging` with 0 calls and skips lint vital; the APK of the dev build with logging is not minified; `aapt2 dump badging` and `apksigner verify --print-certs` show both dev APKs with the same package, `versionCode`, label and signer, and `application-debuggable` only for `-logging.apk` |
| probe | emulator | §10 checks 293 and 295; no unit test (JVM tests do not run `Application.onCreate`) |
| emulator | CI, throwaway workflow | §10, checks 293–297; 295 and 297 cover M19 and M20 |
| install over each other | real phone, by hand | §10, check 298 (M26) |

**The gate:** `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug`; then
`LOGGING=off ./gradlew --no-daemon assembleDev` (with `checkDevNoLogging`); then `assembleRelease bundleRelease` with
`APPLICATION_ID`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL` and `LOGGING=off` (with `checkReleaseNoLogging`). The second
dev build deletes the first one's APK from `app/build/outputs/apk/dev/`, so a comparison copies it out first.

## 10. Device checks

`TESTS.md` checks **293–298**, written out in [device-test.md](device-test.md), with the builds of T10: **R** (the
Play build without logging, `LOGGING=off assembleRelease`, signed with a throwaway key), **D** (the dev build with
logging, `‹application id›-logging.apk`) and **N** (the dev build without logging, `‹application id›-nolog.apk`).
The build without logging writes no messages (293, N; D for comparison), the Info block in the builds without logging
and the Play version's name, stub and non-debuggable app (294, N and R), the probe line and the diagnostic Info line
(295, D) and the Info block, the policy, the name "KeltKey Dev", the link and the icons (295, N), the build without
logging works (296, N), German and right to left (297, D and N). 293–297 run on emulators in CI. **298**, the two
dev builds install over each other in both directions and keep passkeys, codes and data (M26), needs a real phone and
is the maintainer's: the emulator cannot create TOTP codes, and KeltKey refuses the software passkeys of API 37.
