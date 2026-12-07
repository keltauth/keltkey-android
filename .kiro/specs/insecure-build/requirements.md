# KeltKey — Requirements: the insecure test build

Related: [design](design.md) ("M*n*", "T*n*") · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [tee-hardware-gate design](../tee-hardware-gate/design.md)

## Summary

Today a file `bypass_tee_gate` in the app's external files directory skips the TEE gate in every build, the Play
release build included, and anyone with `adb shell` can create it. On emulators it lets KeltKey start, but no passkey
or TOTP key can be created there, because every build refuses software keys.

This change removes the bypass file from all builds. Every build then runs the TEE test and shows the TEE gate when
it fails, with no way around it. A new, separate Gradle build type `insecure` takes over the emulator use: it accepts
keys at whatever security level Android Keystore gives, software included. It shows a red full-screen notice at
every start, headed "TEST VERSION without hardware key protection" (design M25), gives every passkey the all-zero
AAGUID, and shows "Software" with a red icon wherever the UI names StrongBox or the TEE. Its software-key code lives
in its own source set, so no other build compiles it, and it uses exactly the dev build's dependencies. It has its
own app id, name and red launcher icon, shows the privacy-policy stub, is signed like the dev build, and CI builds it
only on demand. The dev build, with and without logging, and both Play builds keep their behaviour.

## Functional requirements

**R1 — The bypass file is gone (M1)**

1. No build reads `bypass_tee_gate` or any other file, setting or input that skips the TEE gate.
2. In every build except `insecure`, the TEE test runs at start and the TEE gate shows when it fails, as
   tee-hardware-gate specifies without its bypass.
3. `docs/scripts/emulator-tee-bypass.sh`, the `--emulator` option of `docs/scripts/sign-dev-apk.sh` and the four
   *Emulator, …* run configurations in `.run/` are removed, and every instruction to use the bypass file is removed
   from the docs. `TESTS.md` keeps the texts of earlier checks except the two it withdraws (design §13), and every
   new text in `TESTS.md` names the former bypass file only in the summary sentence, the notes of design §13 and
   check 406, never by its file name.

**R2 — The build type `insecure` (M2, M8, M13, M15, M20, M24)**

1. A Gradle build type `insecure`, with the tasks `assembleInsecure`, `testInsecureUnitTest` and `lintInsecure`.
2. Its software-key code is in `app/src/insecure/` and is compiled into no other build.
3. It is always debuggable, not minified, and writes log messages. With `LOGGING=off`, every task that compiles,
   tests, lints or packages it fails with a message. `LOGGING=off ./gradlew assembleDev` still works.
4. Its app id is the dev app id with `.insecure` appended: `‹APPLICATION_ID›.dev.insecure` for a developer build,
   `localhost.keltkey.k‹khash7›.insecure` for a key-less build, `localhost.keltkey.pr‹n›.k‹khash7›.insecure` for a
   key-less build of a pull request in CI.
5. Its name on the phone starts with "Insecure": "Insecure KeltKey" for a developer build, "Insecure KeltKey
   ‹khash7›" or "Insecure KeltKey PR #‹n›" for a key-less build.
6. It never installs over another build and shares no data with one: its app id differs from every other build's.
7. It shows the privacy-policy stub: no certificate list is compiled into it.
8. It is signed as the dev build is: a developer build is written unsigned and signed with the dev key by
   `docs/scripts/sign-dev-apk.sh --insecure`, the signer checked against `‹APPLICATION_ID›.dev/certificates.txt`; a
   key-less build is signed by Gradle with the default debug key.
9. Its launcher icon is KeltKey's logo on a red disc, and so is the in-app KeltKey chip that a passkey without a
   stored favicon shows in the passkey list and in its detail header. In every other build both stay white.
10. Every key-less build that packaged an APK, and every insecure developer build that packaged one, ends with a
    warning that says "Use it for tests only, never with real accounts." (M22).
11. It adds no dependency of its own: it resolves only libraries the dev build also resolves. Its tasks run in no
    task set of `update-verification-metadata.sh`, in any mode, and it is verified against the checksums the existing
    task sets write. A dependency of its own would need the script extended first.

**R3 — The notice (M3, M16, M23, M25)**

1. At every start of the insecure build (once per app process), a red full-screen notice is the first screen, before
   any other screen. It need not be red behind the status bar and the navigation bar, on any Android version.
2. The notice says that this is a test version without hardware protection of the keys, what that means, and that it
   must not be used for real accounts. One button dismisses it for that process.
3. Back on the notice leaves the app without dismissing it.

**R4 — Keys at any security level (M3, M17)**

1. The insecure build never shows the TEE gate. Its passkey provider never refuses a request because of the TEE
   test, also before the notice was dismissed in the current process.
2. It creates and uses passkeys and TOTP keys with the security level Keystore gives, software included, and
   records that level with the key.
3. StrongBox stays the first choice and the TEE the second, as in the other builds; software is accepted only where
   Keystore gives nothing better.

**R5 — AAGUID and attestation (M4, M5)**

1. Every passkey the insecure build creates has the AAGUID `00000000-0000-0000-0000-000000000000`, in the
   authenticator data and in its stored row, whatever its security level.
2. Every other build keeps KeltKey's AAGUID `a3b129e7-c506-4636-93af-f263c305f1dd` and its attestation behaviour.
3. Attestation code and the attestation setting are unchanged; a passkey whose key is in software carries no
   attestation (`none`).

**R6 — "Software" in the UI (M6, M18)**

1. A passkey or TOTP code whose key is in software shows the level pill "Software" with a red icon on its detail
   screen. Tapping it opens its explanation, as for every other level pill.
2. In Settings › *Hardware capabilities*, a kind whose TEE test key Keystore put into software on this phone shows
   "Software" with the same red icon, without a tap action.
3. The icon is the Material Symbols Outlined "no_encryption" (a lock with a slash), tinted with the theme's error
   colour.

**R7 — Texts (M7, M19)**

1. Every new text is in `values/strings.xml`, in every catalog folder of `i18n/LANGUAGES.md` and in
   `i18n/TRANSLATION_KEYS.md`, translated per `keltkey-i18n.md`.
2. Existing texts that say keys are kept in StrongBox or the TEE stay unchanged.

**R8 — CI (M10, M14, M27)**

1. The manual *Run workflow* of `build-apk.yml` has an input that also builds the insecure build and signs it with
   the dev key. No push and no pull request builds it.
2. The duration of every run without that input stays the same, the write and strict runs of dependency verification
   included.

**R9 — The dev build (M11)**

1. The dev build is unchanged apart from the removal of the bypass file: debuggable with logging, hardware keys only,
   the TEE gate, KeltKey's AAGUID and real attestation. It stays the build for device checks of real behaviour.

**R10 — Checks and documentation (M12, M21)**

1. New emulator checks for the insecure build: the notice, creating and using a passkey and a TOTP code in software,
   the all-zero AAGUID, and the "Software" display. Every existing check whose procedure goes past the start on an
   emulator, and so relied on the bypass file since the TEE gate, is reworked (it runs on a phone) or retired in
   `TESTS.md`, as design §13 lists. The new checks are in `device-test.md` and `TESTS.md` as not run.
2. `TECHNICAL.md` (*Building*, *Getting an APK without building*, *Dependency verification*, *Emulator*, *Dev and
   release builds* with its build table and CI, *Security model*, *Developer and signed builds* with its table,
   *Behaviour reference*, *Testing*, *Specs*, *Third-party components*), `FORKING.md` (the emulator paragraph, the
   builds table, run configurations, signing, the key-less warning), `.kiro/steering/keltkey-build-env.md` and
   `TESTS.md` describe the result, with command lines instead of a run configuration for the insecure build.
   `README.md` does not change.

## Non-functional requirements

- **N1:** No build but `insecure` contains code that accepts a key outside secure hardware. The build guarantees this
  without a separate scan (design M26).
- **N2:** The insecure build passes Gradle's strict dependency verification with `gradle/verification-metadata.xml` as
  the unchanged `update-verification-metadata.sh` writes it (M15).
- **N3:** The dev builds still pass `checkDevNoLogging` and `checkDevAssets`, the release builds
  `checkReleaseNoLogging` and `checkReleaseAssets`.

## Acceptance criteria

1. With the environment of `keltkey-build-env.md` and `APPLICATION_ID` unset, these reach `BUILD SUCCESSFUL`:
   `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug`, `LOGGING=off ./gradlew --no-daemon
   assembleDev`, and `./gradlew --no-daemon assembleInsecure testInsecureUnitTest lintInsecure`. The last ends with
   the key-less warning, whose second sentence is "Use it for tests only, never with real accounts."
2. `LOGGING=off ./gradlew --no-daemon assembleInsecure`, `… testInsecureUnitTest` and `… lintInsecure` each fail
   with "The insecure build always writes log messages; run it with LOGGING unset or on." and package nothing.
3. `aapt2 dump badging` of the key-less insecure APK shows the package `localhost.keltkey.k‹khash7›.insecure`, the
   label "Insecure KeltKey ‹khash7›" and `application-debuggable`; `aapt2 dump resources` shows the colour
   `ic_launcher_background` as `#ffc62828` in the insecure APK and as `#ffffffff` in the dev APK.
4. The dev unit tests (`testDevDebugUnitTest`) show that the dev build's `BuildSecurity` refuses every level outside
   secure hardware and uses KeltKey's AAGUID. The insecure unit tests (`testInsecureUnitTest`) show that the
   insecure build's `BuildSecurity` accepts software keys as `SOFTWARE` and uses the all-zero AAGUID.
5. Unit tests cover: the level mapping of keys, the TEE gate rule with the insecure build, the gate order with the
   notice first, the explanations of the "Software" pill, the capability row rule, the empty certificate list of the
   insecure build, and the insecure app ids and names.
6. Outside `.kiro/specs/`, no file contains `bypass_tee_gate` or `emulator-tee-bypass`; outside `.kiro/specs/` and
   `TESTS.md`, no file contains "bypass file"; and outside `.kiro/specs/`, `--emulator` occurs only in the case of
   `docs/scripts/sign-dev-apk-test.sh` that checks it is a usage error.
7. `TranslationCatalogTest` and lint's translation checks pass with the seven new keys in every catalog folder.
8. `build-apk.yml` builds the insecure build only on a manual run with its input set. A push and a pull request run
   have the same jobs and steps as before; `combine` downloads the two dev APKs by name.
9. Checks 400–409 are in `device-test.md` and `TESTS.md`, all not run. Checks 7 and 360 are withdrawn; each other
   check listed in design §13 (281, 282, 284, 285, 287–297, 299–302, 361) carries its note; and the `TESTS.md`
   summary no longer says that emulator checks need the bypass file.
10. The pull request's CI is green.
11. The pull request changes neither `docs/scripts/update-verification-metadata.sh` nor
    `gradle/verification-metadata.xml`, and `./gradlew --no-daemon --refresh-dependencies assembleInsecure
    testInsecureUnitTest lintInsecure` passes strict dependency verification with the file of `main`.

## Out of scope

- An instrumented-test setup; UI behaviour is checked on emulators and phones, as today.
- Running the new emulator and phone checks; they are recorded as not run.
