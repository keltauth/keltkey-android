# KeltKey — Requirements: the insecure test build

Related: [design](design.md) ("M*n*", "T*n*", "Q*n*") · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [tee-hardware-gate design](../tee-hardware-gate/design.md)

## Summary

Today a file `bypass_tee_gate` in the app's external files directory skips the TEE gate in every build, the Play
release build included, and anyone with `adb shell` can create it. On emulators it lets KeltKey start, but no passkey
or TOTP key can be created there, because every build refuses software keys.

This change removes the bypass file from all builds. Every build then runs the TEE test and shows the TEE gate when
it fails, with no way around it. A new, separate Gradle build type `insecure` takes over the emulator use: it accepts
keys at whatever security level Android Keystore gives, software included. It shows a red full-screen notice at
every start, headed "TEST VERSION without hardware key protection" (design T18), uses the all-zero AAGUID and never attests, and shows "Software" with a red icon wherever the UI names
StrongBox or the TEE. Its software-key code lives in its own source set, so no other build compiles it. It has its own
app id and name, shows the privacy-policy stub, and CI builds it only on demand. The dev build, with and without
logging, and both Play builds keep their behaviour.

The open questions of design §0.3 are for the maintainer. The design follows the proposal of each until the
maintainer answers.

## Functional requirements

**R1 — The bypass file is gone (M1)**

1. No build reads `bypass_tee_gate` or any other file, setting or input that skips the TEE gate.
2. In every build except `insecure`, the TEE test runs at start and the TEE gate shows when it fails, as
   tee-hardware-gate specifies without its bypass.
3. `docs/scripts/emulator-tee-bypass.sh`, the `--emulator` option of `docs/scripts/sign-dev-apk.sh` and the four
   *Emulator, …* run configurations in `.run/` are removed, and every instruction to use the bypass file is removed
   from the docs. `TESTS.md` keeps the texts of earlier checks, gets the notes of design §13, and names the former
   bypass file only in its summary sentence, those notes and check 406, never by its file name.

**R2 — The build type `insecure` (M2, M7)**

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

**R3 — The notice (M3)**

1. At every start of the insecure build, a fully red full-screen notice is the first screen, before any other screen.
2. The notice says that this is a test version without hardware protection of the keys, what that means, and that it
   must not be used for real accounts. One button dismisses it for that start.
3. Back on the notice leaves the app without dismissing it.

**R4 — Keys at any security level (M3)**

1. The insecure build never shows the TEE gate. Its passkey provider never refuses a request because of the TEE
   test.
2. It creates and uses passkeys and TOTP keys with the security level Keystore gives, software included, and
   records that level with the key.
3. StrongBox stays the first choice and the TEE the second, as in the other builds; software is accepted only where
   Keystore gives nothing better.

**R5 — AAGUID and attestation (M4)**

1. Every passkey the insecure build creates has the AAGUID `00000000-0000-0000-0000-000000000000`, in the
   authenticator data and in its stored row, and the attestation `none` (Q5).
2. Every other build keeps KeltKey's AAGUID `a3b129e7-c506-4636-93af-f263c305f1dd` and its attestation behaviour.

**R6 — "Software" in the UI (M5)**

1. A passkey or TOTP code whose key is in software shows the level pill "Software" with a red icon on its detail
   screen. The pill has no tap action and no explanation (Q9).
2. In Settings › *Hardware capabilities*, a kind whose TEE test key Keystore put into software on this phone shows
   "Software" with the same red icon, without a tap action.
3. The icon is the Material Symbols Outlined "no_encryption" (a lock with a slash), tinted with the theme's error
   colour.

**R7 — Texts (M6)**

1. Every new text is in `values/strings.xml`, in every catalog folder of `i18n/LANGUAGES.md` and in
   `i18n/TRANSLATION_KEYS.md`, translated per `keltkey-i18n.md`.

**R8 — CI (M8)**

1. The manual *Run workflow* of `build-apk.yml` has an input that also builds the insecure build. No push and no
   pull request builds it.
2. The duration of every run without that input stays the same.

**R9 — The dev build (M9)**

1. The dev build is unchanged apart from the removal of the bypass file: debuggable with logging, hardware keys only,
   the TEE gate, KeltKey's AAGUID and real attestation. It stays the build for device checks of real behaviour.

**R10 — Checks and documentation (M10)**

1. New emulator checks for the insecure build: the notice, creating and using a passkey and a TOTP code in software,
   the all-zero AAGUID, and the "Software" display. Every existing check whose procedure goes past the start on an
   emulator, and so relied on the bypass file since the TEE gate, is reworked (it runs on a phone) or retired in
   `TESTS.md`, as design §13 lists. The new checks are in `device-test.md` and `TESTS.md` as not run.
2. `TECHNICAL.md` (*Building*, *Getting an APK without building*, *Dependency verification*, *Emulator*, *Dev and
   release builds* with its build table and CI, *Security model*, *Developer and signed builds* with its table,
   *Behaviour reference*, *Testing*, *Specs*, *Third-party components*), `FORKING.md` (the emulator paragraph, the
   builds table, run configurations, signing, the key-less warning), `.kiro/steering/keltkey-build-env.md` and
   `TESTS.md` describe the result. `README.md` does not change.

## Non-functional requirements

- **N1:** No build but `insecure` contains code that accepts a key outside secure hardware. The build guarantees this
  without a separate scan (design T12).
- **N2:** `update-verification-metadata.sh` covers every configuration the insecure build resolves, in its local
  write mode (Q4).
- **N3:** The dev builds still pass `checkDevNoLogging` and `checkDevAssets`, the release builds
  `checkReleaseNoLogging` and `checkReleaseAssets`.

## Acceptance criteria

1. With the environment of `keltkey-build-env.md` and `APPLICATION_ID` unset, these reach `BUILD SUCCESSFUL`:
   `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug`, `LOGGING=off ./gradlew --no-daemon
   assembleDev`, and `./gradlew --no-daemon assembleInsecure testInsecureUnitTest lintInsecure`.
2. `LOGGING=off ./gradlew --no-daemon assembleInsecure` fails with "The insecure build always writes log messages; run
   it with LOGGING unset or on." and packages nothing.
3. `aapt2 dump badging` of the key-less insecure APK shows the package `localhost.keltkey.k‹khash7›.insecure`, the
   label "Insecure KeltKey ‹khash7›" and `application-debuggable`.
4. The dev unit tests (`testDevDebugUnitTest`) show that the dev build's `BuildSecurity` refuses every level outside
   secure hardware, uses KeltKey's AAGUID and attests. The insecure unit tests (`testInsecureUnitTest`) show that the
   insecure build's `BuildSecurity` accepts software keys as `SOFTWARE`, uses the all-zero AAGUID and never attests.
5. Unit tests cover: the level mapping of keys, the TEE gate rule with the insecure build, the gate order with the
   notice first, the attestation decision with a build that does not attest, the absence of an explanation for the
   "Software" pill, the capability row rule, the refusal of `.dev.insecure` list folders, and the insecure app ids
   and names.
6. Outside `.kiro/specs/`, no file contains `bypass_tee_gate` or `emulator-tee-bypass`; outside `.kiro/specs/` and
   `TESTS.md`, no file contains "bypass file"; and `--emulator` occurs only in the case of
   `docs/scripts/sign-dev-apk-test.sh` that checks it is a usage error.
7. `TranslationCatalogTest` and lint's translation checks pass with the new keys in every catalog folder.
8. `build-apk.yml` builds the insecure build only on a manual run with its input set. A push and a pull request run
   have the same jobs, steps and Gradle tasks as before; `combine` downloads the two dev APKs by name.
9. Checks 400–409 are in `device-test.md` and `TESTS.md`, all not run. Each check listed in design §13 (7, 281, 282,
   284, 285, 287–297, 299–302, 360, 361) carries its note, and the `TESTS.md` summary no longer says that emulator
   checks need the bypass file.
10. The pull request's CI is green.

## Out of scope

- A different launcher icon for the insecure build (Q11).
- Changing texts that say keys are kept in StrongBox or the TEE, apart from the notice and the "Software" display
  (Q10).
- An instrumented-test setup; UI behaviour is checked on emulators and phones, as today.
- Running the new emulator and phone checks; they are recorded as not run.

## Assumptions

- "Every start" of the insecure build means every new app process, as the TEE gate's "start" does
  (tee-hardware-gate, design §14). A rotation or a return to the app within the same process does not show the notice
  again (Q6).
- The passkey provider of the insecure build works before the notice is dismissed in the current process (Q7).
- The decisions of the open questions in design §0.3 follow the proposal of each until the maintainer answers.
