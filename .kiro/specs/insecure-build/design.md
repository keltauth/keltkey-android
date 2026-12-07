# KeltKey — Design: the insecure test build

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [i18n rules](../../steering/keltkey-i18n.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [workflow scripts](../../steering/keltkey-workflows.md) · [tee-hardware-gate design](../tee-hardware-gate/design.md) · [release-without-logging design](../release-without-logging/design.md) · [post-build-signing design](../post-build-signing/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M10**, its technical decisions **T1–T18**, its open
questions for the maintainer **Q1–Q13**. Decisions of earlier specs are always qualified with their spec folder name.

## 0. Decision log (authority)

### 0.1 Maintainer decisions

| # | Decision | Strength | Overrules |
|---|---|---|---|
| M1 | **The bypass file mechanism is removed from all builds:** `bypass_tee_gate`, `docs/scripts/emulator-tee-bypass.sh`, `docs/scripts/sign-dev-apk.sh --emulator`, the four *Emulator, …* run configurations in `.run/`, and their docs and checks. Without the insecure build, every build runs the TEE test and shows the TEE gate when it fails; there is no way around it. | MUST | **tee-hardware-gate M8, M10, M11, T5, T6** (the bypass file, its reads and its use on emulators); **post-build-signing M11** and **T11**, as far as they name the four *Emulator, …* run configurations and `--emulator`; **post-build-signing T12** (`emulator-tee-bypass.sh`) |
| M2 | **A new Gradle build type `insecure`** (tasks `assembleInsecure`, `testInsecureUnitTest`, `lintInsecure`) is a separate test build that accepts software keys. Its software-key code lives in its own source set, `app/src/insecure/`, so that no other build compiles it. It is always debuggable and always writes log messages; `LOGGING=off` with it fails the build. It has its own app id suffix and its own app name, so it never installs over another build and never shares data with one. | MUST | **release-without-logging M21** (four builds), as far as there are now five; **release-without-logging M24** and **T16**, as far as unit tests and lint also run on the insecure build; **tee-hardware-gate M7**, **fork-ready-builds M17** and **fork-ready-builds M21**, as far as the insecure build accepts software keys and KeltKey refuses the emulator's keys |
| M3 | **The insecure build shows a fully red full-screen notice at every start**, "TEST VERSION without hardware enforcement" (the spec refines the wording, T18), dismissable for that start. Then it runs on emulators and on phones with broken hardware, and creates and uses passkeys and TOTP keys with whatever security level Keystore gives, software included. | MUST | **tee-hardware-gate M4** and **M5**, as far as the insecure build shows the notice first and never the TEE gate, and its provider never refuses because of the TEE test |
| M4 | **The insecure build's passkeys use the all-zero AAGUID and no attestation**, never KeltKey's AAGUID (scope: Q5). The other builds keep KeltKey's AAGUID and their attestation behaviour unchanged. | MUST | **android-key-attestation §4.1** and **ctap2-attestation-state decision 2**, as far as the insecure build never answers `android-key` |
| M5 | **Where the UI shows TEE or StrongBox** (Settings › *Hardware capabilities*, the level pill of a passkey or a code), a key or a capability in software shows "Software" with a red icon. The icon is a Material Symbol the app already draws from; this spec proposes "no_encryption" (T10). | MUST (the icon: MAY) | **strongbox-self-test M10**, as far as a row shows only StrongBox or TEE once its state is known |
| M6 | **All new texts are translated into every language of `i18n/LANGUAGES.md`.** | MUST | — |
| M7 | **The insecure build shows the privacy-policy stub:** no certificate list is compiled into it, whatever folders exist. | MUST | — |
| M8 | **CI builds the insecure build only on demand,** through an input of the manual *Run workflow* of `build-apk.yml`, never on a push or a pull request. The duration of CI runs is otherwise unchanged (see Q4). | MUST | — |
| M9 | **The normal dev build stays as it is**: debuggable, hardware-only, the TEE gate, KeltKey's AAGUID, real attestation. It remains the build for device checks of real behaviour. | MUST | — |
| M10 | **New emulator checks for the insecure build** (the notice, creating and using a passkey and a TOTP code in software, the all-zero AAGUID, the "Software" display); existing emulator checks that relied on the bypass file are reworked or retired. The checks are added to `TESTS.md` as not run. | MUST | **tee-hardware-gate M10** (emulator checks need the bypass file) |

### 0.2 Technical decisions

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **One object per side, same name:** `app.keltkey.BuildSecurity` exists twice, in `app/src/hardwareOnly/java/` (compiled into `dev` and `release`) and in `app/src/insecure/java/` (compiled into `insecure` only). It holds `INSECURE`, `AAGUID`, `ATTESTS` and `keyLevel(securityLevel, authInSecureHardware)`. Shared code calls only it; nothing reads a build type at run time. | — | §3 |
| T2 | **`SecurityLevel.SOFTWARE`** joins the enum in `main`; the pure `secureHardwareLevel` maps a Keystore level to StrongBox, TEE or unknown-secure, or null. Only the insecure `BuildSecurity.keyLevel` turns null into `SOFTWARE`. | — | §3.3 |
| T3 | **The build type:** `create("insecure") { initWith(getByName("debug")) … }`, debuggable, not minified, pseudolocales on, unsigned with `APPLICATION_ID` as `dev` is; unit tests enabled for it in `beforeVariants`; `"insecureImplementation"(libs.androidx.compose.ui.tooling)`. | **release-without-logging T16**, as far as unit-test tasks exist only for `testBuildType` | §4.1 |
| T4 | **`checkInsecureLogging`** fails every insecure task that compiles, tests, lints or packages when `LOGGING` is `off`; it is a task, so configuration and other builds never fail for it. | — | §4.2 |
| T5 | **App id, name, file name and BuildConfig per build kind** (§4.3): the dev values plus `.insecure` and the prefix "Insecure "; `POLICY_CERTIFICATES` always empty; `LOGGING` always true; `‹app id›-logging.apk` or `-logging-unsigned.apk` in `app/build/outputs/apk/insecure/`; `checkDevVariables`, the key-less warning and a new `checkInsecureAssets` apply to it. | — | §4.3 |
| T6 | **The TEE gate's rule takes `insecure` instead of `bypass`:** `teeGateState(insecure, passed, failed)`, `OPEN` whenever `insecure`. `TeeGate` loses `bypassed()` and its `Context`. The insecure build's TEE phase tests every kind and does not stop at a failure; the probe keeps, besides `teeFailed`, the kinds whose TEE test key Keystore put into software as `softwareKinds`. | **tee-hardware-gate T1** (the parameter `bypass`), **T3**, as far as the insecure build tests on after a failure, and **T7**, as far as `TeeGate` joins a bypass file | §5 |
| T7 | **The notice is the gate `AppScreen.INSECURE_NOTICE`, first in `gateScreen`,** driven by `Gates.insecureNotice`. The process-wide flag lives in `AppContainer`, starts as `BuildSecurity.INSECURE` and is cleared by the button. | **tee-hardware-gate T8**, as far as `TEE_GATE` is the first gate and `Gates` has five fields | §7 |
| T8 | **`HardwareKeyStore` and `TotpKeyStore` ask `BuildSecurity.keyLevel`** after each key creation; null refuses as today, `SOFTWARE` is accepted with a WARN log line. | — | §6.1 |
| T9 | **`Authenticator` takes the AAGUID from `BuildSecurity.AAGUID`; `AttestationPolicy.decide` gets the parameter `buildAttests`** and returns the new `AttestationDecision.INSECURE_BUILD` (no attempt) when it is false. The Settings switch *Send attestation when a site asks for it* is shown off and disabled in the insecure build (Q8). | — | §6.2 |
| T10 | **"Software" in the UI:** the label `security_level_software`; a level pill "Software" without a tap action (`SoftwarePill`; `PillExplanation.of` and `ofCode` return null for `SOFTWARE`); the icon `ic_no_encryption.xml` (Material Symbols Outlined "no_encryption") tinted `colorScheme.error`; and the pure row rule `capabilityShown` in `ui/settings/CapabilityRows.kt` for *Hardware capabilities*. | — | §8 |
| T11 | **New strings:** the section *Insecure build* (`insecure_notice_heading`, `insecure_notice`, `insecure_notice_passkeys`, `insecure_notice_continue`) and `security_level_software` in the section *Security levels*. | — | §9 |
| T12 | **No build check beyond the source sets:** a dex scan is not added, because the source-set layout of T1 already makes a non-insecure build with the software path impossible to compile (§3.4). | — | §3.4 |
| T13 | **CI:** a boolean input `INSECURE` of `workflow_dispatch`; a job `build-insecure` (only for that input) builds, tests and lints the insecure build and uploads `keltkey-dev-insecure-unsigned`; a job `sign-insecure` signs it with the dev key as `sign` does and uploads `keltkey-dev-insecure-apk` (Q1, Q2). `combine` downloads the two dev APKs by name instead of by pattern, so it never picks up the insecure APK. | — | §10 |
| T14 | **Scripts:** `emulator-tee-bypass.sh` and the four *Emulator, …* run configurations are deleted; `sign-dev-apk.sh` loses `--emulator` and gains `--insecure`, which selects the insecure build's output folder; for every input whose package ends in `.dev.insecure`, the signer is checked against the list of the package without its final `.insecure` (Q1). | **post-build-signing T9**, as far as `sdk-tools.sh` also serves `emulator-tee-bypass.sh` | §11 |
| T15 | **Dependency verification:** the second task set of `update-verification-metadata.sh` also runs `assembleInsecure testInsecureUnitTest lintInsecure` in its local write mode (no option), not with `--verify` or `--no-compare`, so the CI runs of `build` keep their duration (M8, Q4). | **dependency-verification M4**, as far as its task list does not name the insecure tasks; **verification-in-build-apk M4** and **T4**, as far as the strict mode and CI's write mode run the same task sets as the local write mode | §12 |
| T16 | **Certificate lists:** the insecure developer build needs `app/signing-certificates/‹APPLICATION_ID›.dev/` as the dev build does; a list folder whose name ends in `.dev.insecure` is refused by the build and by *proof of possession* (Q3). | **post-build-signing M13**, as far as folder names ending in `.dev.insecure` are also refused | §4.4 |
| T17 | **Tests by build type:** shared JVM tests stay in `src/test/`; `src/testDev/` checks the hardware-only `BuildSecurity`, `src/testInsecure/` the insecure one. `BuildConfigTest` reads `BuildConfig.BUILD_TYPE`. | — | §14 |
| T18 | **The notice's heading is "TEST VERSION without hardware key protection"** (§9). | — | §9 |

### 0.3 Open questions for the maintainer

Each question names the proposal the rest of this design follows until the maintainer answers, and what changes
with the other answer. The answers replace this section with decisions.

- **Q1 — Signing of the insecure build, locally: dev key or key-less only?**
  - *Proposal (followed here):* as the dev build. With `APPLICATION_ID`, Gradle writes the unsigned
    `‹APPLICATION_ID›.dev.insecure-logging-unsigned.apk`, and `docs/scripts/sign-dev-apk.sh --insecure` signs it with
    the dev key, which must be on `‹APPLICATION_ID›.dev/certificates.txt`. Without `APPLICATION_ID` it is key-less,
    signed by Gradle with the default debug key. *For:* the app id shape `‹APPLICATION_ID›.dev.insecure` of M2's
    example; a build on a phone can be updated by later builds. *Against:* the dev key then also signs a build that
    accepts software keys. Its app id differs from the dev build's, so no Digital Asset Links entry, no certificate
    list and no update path of the dev build applies to it (M7).
  - *Alternative (key-less only):* the insecure build is always signed by Gradle with the default debug key, never
    with the dev key. Then either every insecure task fails while `APPLICATION_ID` is set (a Studio started with
    `APPLICATION_ID` cannot build it), or Gradle reads the default debug keystore for the insecure build also while
    `APPLICATION_ID` is set (an exception to post-build-signing M1's "only for a key-less build" wording; the app id is
    then always `localhost.keltkey.k‹khash7›.insecure`). `sign-dev-apk.sh` needs no `--insecure`, T16's first half
    goes, and Q3 becomes moot, because `localhost.` folder names are refused already.
- **Q2 — Signing in CI: dev key or key-less?**
  - *Proposal (followed here):* `build-insecure` builds the developer build, and `sign-insecure` signs it with the dev
    key in the same way as `sign` (T13). The artifact `keltkey-dev-insecure-apk` then updates the previous one.
  - *Alternative:* `build-insecure` builds key-less and uploads the APK directly; no signing job, no secret. The job
    then sets no `APPLICATION_ID`, skips *Check the configuration* and runs `./gradlew --no-daemon
    prepareDebugKeystore` before the build, as `build` does for a key-less run. The APK is signed with the runner's
    fresh debug key, so each run's APK is a new app (`localhost.keltkey.k‹khash7›.insecure`) that cannot update the
    previous one.
- **Q3 — Certificate-list folder checks.** *Proposal (followed here, T16):* (a) an insecure developer build fails
  without `app/signing-certificates/‹APPLICATION_ID›.dev/`, as the dev build does, because its signer is checked
  against that list; (b) `readCertificateFolders` and `check-signing-proof.py` refuse a folder whose name ends in
  `.dev.insecure`, the app id of an insecure developer build, so nobody adds a list that the insecure build would
  ignore anyway (M7). A release folder such as `org.example.insecure/` stays valid. This reserves a second name
  shape besides `localhost.` (overrules post-build-signing M13 that far). *Alternative for (b):* no refusal; such a
  folder is accepted and has no effect.
- **Q4 — Verification task set and the duration of CI runs.** `update-verification-metadata.sh` must cover every
  configuration the builds use, and CI's `build` runs it in two modes: `--verify` for an own or fork pull request with
  a build-system change (strict), `--no-compare` for a Dependabot pull request with one (write). Both take about 18
  minutes now. *Proposal (followed here, T15):* the insecure tasks join the second task set only in the local write
  mode (the script without an option), so every CI run keeps its duration (M8). The insecure build resolves the same
  artifacts as the dev build with logging (the same libraries, `ui-tooling` included, and the same lint and test
  jars); on 2026-12-07 its tasks passed strict verification offline with the current file. A checksum that only the
  insecure build needs, if one ever appears, is then first noticed by a manual run with *INSECURE* or a local build,
  and the local script adds it. This overrules verification-in-build-apk M4 and T4, as far as the strict mode and
  CI's write mode run the same task sets as the local write mode. *Alternative:* the insecure tasks join the second
  task set in every mode. A strict or a Dependabot write run then also builds, tests and lints the insecure build,
  without uploading it, which lengthens those runs by an estimated 3–5 minutes; M8 would then need an exception for
  them.
- **Q5 — Scope of the all-zero AAGUID and of no attestation.** *Proposal (followed here):* every passkey of the
  insecure build, also one whose key Keystore puts into the TEE or StrongBox on a working phone, because the build
  itself is not KeltKey's released code (debuggable, software path compiled in). *Alternative:* only passkeys whose
  key is in software; a hardware passkey of the insecure build would then carry KeltKey's AAGUID and could attest.
- **Q6 — "Every start".** *Proposal (followed here):* once per app process. A rotation, or leaving the app and
  returning while its process lives, does not show the notice again; a force-stop, a process death or a phone
  restart does. *Alternative:* every time the main activity is created; then a rotation would show it again unless
  the activity keeps the dismissal in its saved state.
- **Q7 — The passkey provider before the notice is dismissed.** *Proposal (followed here):* the provider of the
  insecure build works whether or not the notice was dismissed in this process; the passkey sheet shows the name
  "Insecure KeltKey". *Alternative:* the provider refuses (like a closed TEE gate) until the notice was dismissed in
  the current process, so a tester must open the app after every process death before a sign-in.
- **Q8 — The attestation switch in the insecure build.** *Proposal (followed here, T9):* *Send attestation when a
  site asks for it* is shown off and disabled; its explanation is unchanged and the notice says that the build never
  attests. *Alternative:* the switch is hidden, or shown as it is and ignored.
- **Q9 — "No tap action at all".** The conversation that led to this spec agreed to "no tap action at all".
  *Proposal (followed here, T10):* nothing of the "Software" display has a tap action: not the red icon, not the
  "Software" value in *Hardware capabilities* (whose rows have none today), and not the level pill "Software" on a
  detail screen, which therefore differs from the other level pills, which open an explanation. No explanation text
  is added. *Alternative:* the "Software" pill opens an explanation like the other level pills, with two new
  translated keys `explain_software` and `explain_code_software`.
- **Q10 — Texts that promise StrongBox or the TEE.** Some texts say that keys are kept in StrongBox or the TEE, for
  example `create_entry_description` in the system passkey sheet, the Info pages and the privacy texts. *Proposal
  (followed here):* they stay unchanged in the insecure build; the notice, the "Software" display and the name
  "Insecure KeltKey" carry the warning. *Alternative:* the insecure build gets its own `create_entry_description`
  (a new translated key) that says the key may be kept in software.
- **Q11 — Launcher icon.** *Proposal (followed here):* the insecure build keeps KeltKey's launcher icon; the name
  "Insecure KeltKey" tells it apart (the launcher shortens it from the end, so "Insecure" stays visible).
  *Alternative:* a red variant of the icon in `app/src/insecure/res/`.
- **Q12 — Android Studio run configuration.** *Proposal (followed here):* no new shared run configuration. A key-less
  insecure build is installed with Studio's *Build Variants* set to `insecure` and plain *Run ▶*, which installs on
  the selected device only; a developer build with `docs/scripts/sign-dev-apk.sh --insecure` and `adb -e install -r`.
  *Alternative:* a shared run configuration *Emulator, insecure* (before launch `assembleInsecure`, then the helper
  and an install on the emulator only).
- **Q13 — The key-less warning.** Every key-less build that packaged an APK ends with the warning of
  fork-ready-builds M12, whose text says "Use it in an emulator only, never on a real phone." After M1, a key-less
  dev build shows only the TEE gate on an emulator; only the key-less insecure build runs there. *Proposal (followed
  here):* the text stays exactly as fork-ready-builds M12 fixes it, for the key-less dev and the key-less insecure
  build alike; its point is that the key can change and the app then cannot be updated. `TECHNICAL.md` › *Emulator*
  says that the key-less dev build stops at the TEE gate there. *Alternative:* the line becomes "Use it for tests
  only, never with real accounts." (overrules fork-ready-builds M12 that far).

## 1. Overview

```
                    dev, release                                  insecure
 src/main ───────── shared code: TEE gate, notice gate, key stores, Authenticator, UI ─────────
                       │ calls app.keltkey.BuildSecurity                    │
 src/hardwareOnly ── BuildSecurity: INSECURE=false,          src/insecure ── BuildSecurity: INSECURE=true,
                     AAGUID=KeltKey's, ATTESTS=true,                         AAGUID=0…0, ATTESTS=false,
                     keyLevel: secure hardware or null                       keyLevel: secure hardware or SOFTWARE
```

The dev and release builds behave as today without the bypass file: the TEE test runs at every start until it has
passed, the TEE gate shows when it fails, and every key outside secure hardware is refused. The insecure build starts
with the red notice; after *Continue* it follows the usual gates (Credential Manager, screen lock, Welcome, setup)
and never the TEE gate. It creates keys in StrongBox, else the TEE, as the other builds do, and accepts a key that
Keystore puts into software. Its passkeys carry the all-zero AAGUID and the attestation `none`. A key or a
capability in software shows "Software" with a red icon.

**Technology stack.** The existing one, unchanged: Kotlin, Jetpack Compose with Material 3, Android Gradle Plugin
(build types, source sets, the `androidComponents` variant API), the Gradle Kotlin DSL and `buildSrc`, JUnit 4 on the
JVM, POSIX `sh` for the helper, Node.js for the sign action, Python for the proof check, GitHub Actions. No new
dependency.

## 2. Files

| File | Change |
|---|---|
| `app/build.gradle.kts` | The build type, source sets, unit tests, `checkInsecureLogging`, per-variant values, `checkInsecureAssets`, key-less warning, dependency (§4) |
| `buildSrc/src/main/kotlin/app/keltkey/buildlogic/AppIds.kt` | `insecureApplicationId`, `insecureAppName` (§4.3) |
| `buildSrc/src/main/kotlin/app/keltkey/buildlogic/SigningCertificates.kt` | Refuse folder names ending in `.dev.insecure` (§4.4) |
| `app/src/hardwareOnly/java/app/keltkey/BuildSecurity.kt` (**new**) | §3.1 |
| `app/src/insecure/java/app/keltkey/BuildSecurity.kt` (**new**) | §3.2 |
| `app/src/main/java/app/keltkey/keystore/SecurityLevel.kt` | `SOFTWARE`, `secureHardwareLevel` (§3.3) |
| `app/src/main/java/app/keltkey/keystore/HardwareKeyStore.kt` | `acceptedLevel` replaces `enforceHardware` (§6.1) |
| `app/src/main/java/app/keltkey/totp/TotpKeyStore.kt` | `import` asks `BuildSecurity.keyLevel` (§6.1) |
| `app/src/main/java/app/keltkey/keystore/TeeGateRules.kt`, `TeeGate.kt`, `StrongBoxProbe.kt` | §5 |
| `app/src/main/java/app/keltkey/AppContainer.kt` | `TeeGate` without `Context`; the notice flag (§5.2, §7.2) |
| `app/src/main/java/app/keltkey/provider/KeltKeyCredentialProviderService.kt`, `provider/TeeGateCheck.kt` | Read the gate without the bypass (§5.3) |
| `app/src/main/java/app/keltkey/ui/MainActivity.kt` | No bypass; the notice gate (§5.3, §7.3) |
| `app/src/main/java/app/keltkey/ui/onboarding/InfoRules.kt` | `INSECURE_NOTICE`, `Gates.insecureNotice` (§7.1) |
| `app/src/main/java/app/keltkey/ui/onboarding/InsecureNoticeScreen.kt` (**new**) | §7.4 |
| `app/src/main/java/app/keltkey/authenticator/Authenticator.kt`, `AttestationPolicy.kt` | §6.2 |
| `app/src/main/java/app/keltkey/ui/credentials/PillExplanation.kt`, `ui/credentials/SoftwarePill.kt` (**new**), `CredentialDetailScreen.kt`, `ui/codes/CodeDetailScreen.kt` | The "Software" pill (§8.1) |
| `app/src/main/java/app/keltkey/ui/settings/SettingsScreen.kt`, `ui/settings/CapabilityRows.kt` (**new**) | The capability rows, the disabled switch (§8.2, §6.2) |
| `app/src/main/res/drawable/ic_no_encryption.xml` (**new**) | §8.3 |
| `app/src/main/res/values*/strings.xml` (every catalog folder), `i18n/TRANSLATION_KEYS.md` | §9 |
| `app/src/test/…`, `app/src/testDev/…` (**new**), `app/src/testInsecure/…` (**new**) | §14 |
| `docs/scripts/emulator-tee-bypass.sh`, `.run/Emulator, *.run.xml` (4 files) | **deleted** (M1) |
| `docs/scripts/sign-dev-apk.sh`, `sign-dev-apk-test.sh`, `sdk-tools.sh` | §11 |
| `docs/scripts/update-verification-metadata.sh` | §12 |
| `.github/workflows/build-apk.yml`, `.github/actions/sign/sign.mjs`, `sign.test.mjs` | §10 (`codeql.yml` unchanged) |
| `.github/workflows/signing-certificates/check-signing-proof.py`, `check-signing-proof-test.py` | §4.4 |
| `TECHNICAL.md`, `FORKING.md`, `TESTS.md`, `.kiro/steering/keltkey-build-env.md` | §13 |

## 3. `BuildSecurity` and the source sets

### 3.1 Dev and release (`app/src/hardwareOnly/java/app/keltkey/BuildSecurity.kt`)

```kotlin
package app.keltkey

import app.keltkey.keystore.SecurityLevel
import app.keltkey.keystore.secureHardwareLevel
import app.keltkey.webauthn.WebAuthn
import java.util.UUID

/**
 * What this build accepts and claims (insecure-build M1, M4, M9; T1). The dev and release builds compile this file
 * from src/hardwareOnly/; the insecure build compiles its own BuildSecurity from src/insecure/ instead.
 */
object BuildSecurity {
    /** False: the TEE gate applies and the insecure notice never shows. */
    val INSECURE: Boolean = false

    /** KeltKey's AAGUID, the one in FIDO MDS. */
    val AAGUID: UUID = WebAuthn.AAGUID

    /** Registrations may attest with android-key. */
    val ATTESTS: Boolean = true

    /** The level a new key is recorded with, or null: every key outside secure hardware is refused. */
    fun keyLevel(securityLevel: Int, authInSecureHardware: Boolean): SecurityLevel? =
        secureHardwareLevel(securityLevel, authInSecureHardware)
}
```

### 3.2 Insecure (`app/src/insecure/java/app/keltkey/BuildSecurity.kt`)

The same declarations, with `INSECURE = true`, `AAGUID = UUID(0L, 0L)`, `ATTESTS = false`, and:

```kotlin
    /** The level a new key is recorded with: secure hardware as Keystore reports it, anything else SOFTWARE (M3). */
    fun keyLevel(securityLevel: Int, authInSecureHardware: Boolean): SecurityLevel? =
        secureHardwareLevel(securityLevel, authInSecureHardware) ?: SecurityLevel.SOFTWARE
```

The KDoc says that only the insecure build compiles the file (M2) and that it is the build's only software-key path.
The fields are plain `val`, not `const val`: the compiler then keeps the branches of shared code for both values and
reports no constant condition, and both copies have identical signatures, so shared code compiles against either.
`keyLevel` returns `SecurityLevel?` in both copies for the same reason.

### 3.3 `SecurityLevel.kt` (`main`)

```kotlin
/** Security level of a key (insecure-build T2). Only the insecure build records SOFTWARE (BuildSecurity.keyLevel). */
enum class SecurityLevel(@param:StringRes val label: Int) {
    STRONGBOX(R.string.security_level_strongbox),
    TRUSTED_ENVIRONMENT(R.string.security_level_tee),
    UNKNOWN_SECURE(R.string.security_level_unknown_secure),
    SOFTWARE(R.string.security_level_software),
}

/** The secure-hardware level of a Keystore [securityLevel] (KeyProperties.SECURITY_LEVEL_*), or null for any other
 *  level or when user authentication is not enforced by secure hardware. Pure. */
fun secureHardwareLevel(securityLevel: Int, authInSecureHardware: Boolean): SecurityLevel? = when {
    !authInSecureHardware -> null
    securityLevel == KeyProperties.SECURITY_LEVEL_STRONGBOX -> SecurityLevel.STRONGBOX
    securityLevel == KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT -> SecurityLevel.TRUSTED_ENVIRONMENT
    securityLevel == KeyProperties.SECURITY_LEVEL_UNKNOWN_SECURE -> SecurityLevel.UNKNOWN_SECURE
    else -> null
}
```

This is the rule `HardwareKeyStore.enforceHardware` and `TotpKeyStore.import` apply today, moved so that both and
the JVM tests share it. The `KeyProperties` constants are compile-time constants of `android.jar`, so the JVM tests
can use them. The database stores the level by name in the text column `security_level`, so the new entry needs no
schema change and no migration; only the insecure build's database can hold `SOFTWARE`.

### 3.4 Source sets, and why no extra build check (T1, T12)

In the `android { sourceSets { … } }` block, next to the existing `test` entry:

```kotlin
// insecure-build T1: the hardware-only BuildSecurity for every build but insecure, which has its own in src/insecure/.
for (type in listOf("dev", "release")) {
    getByName(type) { kotlin.directories.add("src/hardwareOnly/java") }
}
```

`src/insecure/java` is AGP's default source directory of the build type `insecure` and needs no line.

Verified on 2026-12-07 in a throwaway copy of `main` in this sandbox (AGP 9.4.1): with these lines and a stub
`BuildSecurity` in each folder, `compileReleaseKotlin`, `assembleInsecure` and `lintInsecure` succeed, and
`testInsecureUnitTest` compiles and runs the shared tests.

The guarantee of M2 and N1 needs no dex scan:

- AGP compiles a build type's source set only into that build type's variants, so `src/insecure/` reaches no other
  build.
- Every variant needs exactly one `app.keltkey.BuildSecurity`. A variant that got both folders fails to compile with
  a redeclaration error, and one that got neither fails with an unresolved reference. A mistake in the source-set
  lines therefore cannot produce a dev or release build that silently contains the software path.
- `src/testDev/` checks the compiled dev copy (§14). `release` compiles the same folder as `dev`, from the same loop.
- A scan could only look for a class name, and both copies have the same one. It would need an artificial marker and
  would still test AGP's source sets rather than KeltKey's code. What no scan can catch, new software-accepting code
  written into `main`, stays a matter of review: shared code reaches `SOFTWARE` only through `BuildSecurity.keyLevel`.

## 4. Gradle

### 4.1 The build type (T3)

```kotlin
// insecure-build M2, T3: the test build that accepts software keys. Always debuggable with logging, never minified.
create("insecure") {
    initWith(getByName("debug"))
    if (applicationIdVariable != null) signingConfig = null      // as dev: a separate step signs it (Q1)
    isPseudoLocalesEnabled = true
    isDebuggable = true
    isMinifyEnabled = false
}
```

Unit tests (AGP 9 creates unit-test tasks only for `testBuildType` unless a variant enables them; verified on
2026-12-07: without this, `testInsecureUnitTest` does not exist):

```kotlin
androidComponents.beforeVariants(androidComponents.selector().withBuildType("insecure")) {
    (it as HasHostTestsBuilder).hostTests[HostTestBuilder.UNIT_TEST_TYPE]?.enable = true
}
```

with `import com.android.build.api.variant.HasHostTestsBuilder` and `…HostTestBuilder`. `testBuildType` stays
`dev`. `dependencies` gets `"insecureImplementation"(libs.androidx.compose.ui.tooling)` next to the dev line.

### 4.2 `checkInsecureLogging` (T4)

```kotlin
// insecure-build M2, T4: the insecure build always writes log messages.
val checkInsecureLogging = tasks.register("checkInsecureLogging") {
    group = "verification"
    description = "Fails every task of the insecure build with LOGGING=off (insecure-build M2, T4)."
    val off = loggingVariable == "off"
    doLast { if (off) throw GradleException("The insecure build always writes log messages; run it with LOGGING unset or on.") }
}
tasks.named { it == "preInsecureBuild" }.configureEach { dependsOn(checkInsecureLogging, checkDevVariables) }
```

`preInsecureBuild` precedes every task that compiles, tests, lints or packages the variant, as `preDevBuild` does
for `checkDevVariables`. The check is a task, so `LOGGING=off ./gradlew assembleDev`, a Studio sync and `help` never
fail for it. The guard `checkDevTestLogging` is not extended; with `LOGGING=off` the insecure test and lint tasks
already fail here.

### 4.3 Per-variant values (T5)

In `androidComponents.onVariants`, the branch `variant.buildType == "dev"` becomes `"dev", "insecure"` and the
insecure build takes the dev values with these changes:

| Build kind | App id | `app_name` | Signed by |
|---|---|---|---|
| `KeyLess(khash7)` | `insecureApplicationId(keyLessApplicationId(khash7, pr))` = `localhost.keltkey[.pr‹n›].k‹khash7›.insecure` | `insecureAppName(productName, khash7, pr)` = "Insecure KeltKey ‹khash7›" or "Insecure KeltKey PR #‹n›" | Gradle, default debug key |
| `Developer(id)` | `insecureApplicationId("$id.dev")` = `‹id›.dev.insecure`; `RELEASE_PLACEHOLDER` for an invalid id (`checkDevVariables` fails first) | `insecureAppName(productName, null, null)` = "Insecure KeltKey" | nobody: unsigned (Q1) |
| `Pending` | `localhost.keltkey.pending.insecure` | as today | — (the build stops after creating the keystore) |

- `buildSrc/…/AppIds.kt` gets two pure functions, tested in `AppIdsTest`:
  `fun insecureApplicationId(devApplicationId: String): String = "$devApplicationId.insecure"` and
  `fun insecureAppName(productName: String, khash7: String?, prNumber: String?): String`, which returns
  "Insecure ‹product›" without a key hash, "Insecure ‹product› PR #‹n›" with a pull request number, and
  "Insecure ‹product› ‹khash7›" otherwise.
- `POLICY_CERTIFICATES` is `""` for every insecure variant (M7): it never reads `certificateLists`.
- `SIGNING_KEY_ID` is the key hash for a key-less insecure build, as for dev.
- `LOGGING` is `true` (M2).
- File name: `‹app id›-logging.apk`, a developer build `‹app id›-logging-unsigned.apk`, in
  `app/build/outputs/apk/insecure/`. The `-logging` part keeps the helper's and the sign action's name patterns.
- The key-less warning (fork-ready-builds M12) is also recorded by `packageInsecure`: the `tasks.named` of
  `KeyLessPackaged` matches `packageDev` and `packageInsecure`.
- `checkInsecureAssets`, a third `CheckNoPublicSuffixAsset`, checks the insecure APK, and `assembleInsecure` depends
  on it, as `checkDevAssets` for dev.
- The code scans and the lint-vital switch do not apply: the insecure build always logs and is debuggable.

The name begins with "Insecure" because a launcher shortens a long label at its end; "Insecure KeltKey" stays
recognisable as "Insecure Kel…". The name is generated like every `app_name` and is the same in every language, as
"KeltKey Dev" is.

### 4.4 Certificate lists (T16, Q3)

- `checkDevVariables` also runs for `preInsecureBuild` (§4.2): an insecure developer build fails, as a dev build
  does, with an invalid `APPLICATION_ID` or without `app/signing-certificates/‹APPLICATION_ID›.dev/`.
- `readCertificateFolders`: after `folderNameProblem`, a name ending in `.dev.insecure` (`name.endsWith(".dev.insecure")`)
  throws
  `CertificateListException("$ROOT/$name is the app id of an insecure build, which never shows the privacy policy and has no certificate list (insecure-build M7).")`.
  Every other valid name is accepted as today, also one ending in `.insecure` without `.dev` before it, such as the
  release folder `org.example.insecure/` of a fork with that `APPLICATION_ID`.
- `check-signing-proof.py`'s `folder_problem` returns the same sentence for a folder whose name ends in
  `.dev.insecure` (`folder.endswith(".dev.insecure")`), so *proof of possession* fails the pull request that adds it.

## 5. The TEE gate without the bypass (M1, T6)

### 5.1 Rules (`TeeGateRules.kt`)

```kotlin
/** OPEN in the insecure build or once all four kinds passed in the TEE; CLOSED after a failure in this process; else TESTING. */
fun teeGateState(insecure: Boolean, passed: Set<KeyKind>, failed: Boolean): TeeGateState = when {
    insecure -> TeeGateState.OPEN
    passed.containsAll(KeyKind.entries) -> TeeGateState.OPEN
    failed -> TeeGateState.CLOSED
    else -> TeeGateState.TESTING
}
```

The KDoc names tee-hardware-gate M3, M4 and insecure-build M1, M3. `teeKindsToTest` is unchanged.

### 5.2 `TeeGate.kt` and `StrongBoxProbe.kt`

- `class TeeGate(capabilities, probe, cleanup)`: no `Context`, no `bypassed()`, no `BYPASS_FILE`.
  `state()`, `states()` and `awaitDecided()` lose their parameter and pass `BuildSecurity.INSECURE` and
  `probe.teeFailed.value` to the rule; `states()` combines `capabilities.teePassed` and `probe.teeFailed` as today.
  `AppContainer` constructs it without `appContext`.
- `StrongBoxProbe`: `teeFailed: StateFlow<Boolean>` stays as it is. New:
  `softwareKinds: StateFlow<Set<KeyKind>>`, empty at process start, never reset, holding the kinds whose TEE test key
  Keystore put outside secure hardware. `probe`'s `catch (e: SoftwareLevel)` adds the kind when `!strongBox`
  (`_softwareKinds.value = _softwareKinds.value + kind`) before it logs and returns `FAILED_FINAL` as today; a
  mismatch or another failure does not add it. `runTee`:

  ```kotlin
  for (kind in teeKindsToTest(capabilities.teePassed.value)) {
      if (probe(kind, strongBox = false) == Outcome.PASSED) {
          capabilities.recordTeePassed(kind, "probe")
      } else {
          _teeFailed.value = true
          if (!BuildSecurity.INSECURE) {
              Log.w(TAG, "TeeGate: the TEE test failed for ${kind.name}; the gate is closed until the next start")
              return
          }
          Log.w(TAG, "TeeGate: the TEE test failed for ${kind.name}; the insecure build tests on")
      }
  }
  ```

  In every build but `insecure` the phase still stops at the first failure (tee-hardware-gate T3). The insecure build
  tests all four kinds, because *Hardware capabilities* shows each kind's result (§8.2). A TEE success is stored in
  the insecure build too; its preferences file belongs to its own app id.

### 5.3 Callers

- `MainActivity`: the field `teeBypass` and its KDoc go; `onCreate` sets `teeState = container.teeGate.state()` and
  collects `container.teeGate.states()`.
- `KeltKeyCredentialProviderService.readTeeGate()`: `gate.state().also { if (it == TESTING) gate.startProbe() }`,
  inside the existing `runCatching`.
- `TeeGateCheck.requireTeeGate`: `gate.awaitDecided()`.
- Comments that cite tee-hardware-gate M8, T5 or T6 for the bypass are removed; the ones that remain cite decisions
  that still exist.

## 6. Keys, AAGUID and attestation

### 6.1 Accepting the level (T8)

`HardwareKeyStore.enforceHardware` becomes `acceptedLevel(alias)`:

```kotlin
/** The level of the new key per BuildSecurity.keyLevel (insecure-build T8); throws SoftwareKeyRefused when it is null. */
private fun acceptedLevel(alias: String): SecurityLevel {
    val key = keyStore().getKey(alias, null) as PrivateKey
    val info = KeyFactory.getInstance(key.algorithm, ANDROID_KEYSTORE).getKeySpec(key, KeyInfo::class.java)
    val inHardware = info.isUserAuthenticationRequirementEnforcedBySecureHardware
    val level = BuildSecurity.keyLevel(info.securityLevel, inHardware)
    if (level == null) {
        Log.e(TAG, "HardwareKeyStore: refusing key that is not in secure hardware (level=${info.securityLevel})")
        throw AuthenticatorException(Reason.SoftwareKeyRefused, "key is not hardware-backed")
    }
    if (level == SecurityLevel.SOFTWARE) {
        Log.w(TAG, "HardwareKeyStore: accepting a key outside secure hardware (level=${info.securityLevel}, " +
            "auth in secure hardware=$inHardware); insecure build")
    }
    return level
}
```

`TotpKeyStore.import`'s TEE branch does the same with its `KeyInfo`: null deletes the alias and throws
`TotpKeyException(Reason.SOFTWARE)` as today; `SOFTWARE` logs
`TotpKeyStore: accepting a key outside secure hardware (level=…, auth in secure hardware=…); insecure build` at
WARN. Then, for every accepted level, `SOFTWARE` included, the existing INFO line
`TOTP: imported ‹alias› into ‹level›` follows and the level is returned. The StrongBox branch is unchanged. Key generation, the StrongBox-first order, the self-test of
each new key and the use-time prompt are unchanged: a software key with `setUserAuthenticationRequired(true)` still
needs the prompt, which Keystore's software implementation enforces itself.

### 6.2 AAGUID and attestation (M4, T9)

- `Authenticator.keyedRegistration` builds `AttestedCredentialData(aaguidBytes(BuildSecurity.AAGUID), id, cose)`,
  and `completeRegistration` stores `aaguid = BuildSecurity.AAGUID.toString()`. `WebAuthn` gets
  `fun aaguidBytes(uuid: UUID): ByteArray` (the existing big-endian encoding); `AAGUID_BYTES` becomes
  `aaguidBytes(AAGUID)`.
- `AttestationPolicy.decide(preference, presence, caller, sendAttestation, buildAttests)`:

  ```kotlin
  !buildAttests -> AttestationDecision.INSECURE_BUILD          // new entry, attempts = false
  !sendAttestation -> AttestationDecision.SETTING_OFF
  …                                                            // unchanged
  ```

  `Authenticator` passes `BuildSecurity.ATTESTS`. No challenge goes to Keystore, so the key has no attestation
  chain, the statement is `none`, the tag `NONE`, and the log line reads `decision=INSECURE_BUILD`.
- Settings (Q8): `SwitchRow` gets `enabled: Boolean = true`, passed to `toggleable` and the `Switch`. The attestation
  row passes `checked = sendAttestation && BuildSecurity.ATTESTS` and `enabled = BuildSecurity.ATTESTS`. The stored
  setting is untouched.

## 7. The notice (M3, T7)

### 7.1 `InfoRules.kt`

- `enum class AppScreen { INSECURE_NOTICE, TEE_GATE, SCREEN_LOCK, NO_CREDENTIAL_MANAGER, WELCOME, SETUP, NOTIFICATIONS, INFO, MAIN }`;
  the KDoc lists it among the gate screens. `isGate(INSECURE_NOTICE)` is true and `backTarget` null by the existing
  rules, so back leaves the app.
- `Gates` gets `val insecureNotice: Boolean` (no default) after `tee`.
- `gateScreen`: first branch `g.insecureNotice -> AppScreen.INSECURE_NOTICE`, then the TEE gate and the rest as
  today. In the insecure build `tee` is always `OPEN`; in the other builds `insecureNotice` is always false.

### 7.2 The flag (`AppContainer`)

```kotlin
/** insecure-build M3, T7: true from process start in the insecure build until Continue; always false elsewhere. */
private val _insecureNotice = MutableStateFlow(BuildSecurity.INSECURE)
val insecureNotice: StateFlow<Boolean> = _insecureNotice.asStateFlow()
fun dismissInsecureNotice() { _insecureNotice.value = false }
```

`AppContainer` lives as long as the process (Q6), so a rotation keeps the dismissal and a new process shows the
notice again. Nothing is stored.

### 7.3 `MainActivity`

- `private var insecureNotice by mutableStateOf(false)`; in `onCreate`, before `startScreen` and `handleIncoming`
  read the gates: `insecureNotice = container.insecureNotice.value`, then
  `lifecycleScope.launch { container.insecureNotice.collect { insecureNotice = it } }`. `gates` passes it.
- `setContent`: `AppScreen.INSECURE_NOTICE -> InsecureNoticeScreen(onContinue = container::dismissInsecureNotice)`.
  The existing `LaunchedEffect(screen)` then moves on to the next gate or the start view.
- `gateName(INSECURE_NOTICE) = "insecure notice"`, so a share or link received while the notice shows is dropped
  with `Receive: dropped (insecure notice)`, like under every gate.
- On *Continue*, an INFO line `InsecureNotice: dismissed for this process`.
- The provider and its activities do not read the flag (Q7).

### 7.4 `InsecureNoticeScreen.kt`

- `Surface(Modifier.fillMaxSize(), color = colorScheme.error, contentColor = colorScheme.onError)`, so the whole
  screen, system-bar areas included, is the theme's error red in light and dark mode; no top bar, no logo card.
- Inside, a `Column` with `safeDrawingPadding()`, `verticalScroll`, 20 dp padding and 16 dp spacing:
  - `Icon(painterResource(R.drawable.ic_no_encryption), contentDescription = null, Modifier.size(48.dp))`, tinted
    with the content colour;
  - `Text(insecure_notice_heading, style = headlineSmall)` with `semantics { heading() }`;
  - `Text(insecure_notice, productName)` and `Text(insecure_notice_passkeys, productName)`;
  - `Button(onClick = onContinue, colors = buttonColors(containerColor = onError, contentColor = error))` with
    `insecure_notice_continue`.
- Status-bar icons: a `DisposableEffect` sets `isAppearanceLightStatusBars` to `onError.luminance() < 0.5f` (dark
  icons on a light red, light icons on a dark red) and restores `!isSystemInDarkTheme()` on dispose, which is the
  value `KeltKeyTheme` sets.
- TalkBack reads the heading, the two paragraphs and the button in that order.

## 8. "Software" in the UI (M5, T10)

### 8.1 The level pill

The "Software" pill has no tap action (Q9), so it has no explanation.

- `PillExplanation` keeps its twenty-two states. `of(level)` and `ofCode(level)` return `PillExplanation?`:
  `SecurityLevel.SOFTWARE -> null`, the other levels as today. Their KDoc says that null means the pill "Software",
  which has no explanation and no tap action (insecure-build T10, Q9). The class KDoc's sentence that
  `SecurityLevel.kt` does not change goes.
- `ui/credentials/SoftwarePill.kt` (**new**), `@Composable fun SoftwarePill()`: a pill that looks like the
  `AssistChip` of the other level pills and cannot be tapped. A `Surface` with `AssistChipDefaults.shape`, the
  border of `AssistChipDefaults.assistChipBorder(enabled = true)` and the default colours, height
  `AssistChipDefaults.Height`, holding a `Row` with 8 dp horizontal padding: `Icon(painterResource(R.drawable.ic_no_encryption), contentDescription = null, Modifier.size(AssistChipDefaults.IconSize), tint = colorScheme.error)`,
  8 dp, then `Text(stringResource(R.string.security_level_software), style = MaterialTheme.typography.labelLarge)`.
  It has no `clickable`, no `minimumInteractiveComponentSize` and no role; `semantics(mergeDescendants = true)`
  makes TalkBack read it as the one text "Software", without the "Tap to learn what this means." of `pill_a11y`.
- `CredentialDetailScreen.Pills`: when `item.hasKey`, `PillExplanation.of(e.securityLevel)` decides: null draws
  `SoftwarePill()`, any other value the `AssistChip` of today with that value in `onClick`.
- `CodeDetailScreen.Pills`: when `item.hasKey`,
  `PillExplanation.ofCode(item.entity.securityLevel)?.let { Pill(it, error = false, onExplain) } ?: SoftwarePill()`.

### 8.2 *Hardware capabilities* (`ui/settings/CapabilityRows.kt`, new, pure)

```kotlin
/** What a row of Hardware capabilities shows (strongbox-self-test M10; insecure-build M5, T10). */
enum class CapabilityShown { STRONGBOX, TEE, SOFTWARE, TESTING, UNKNOWN }

fun capabilityShown(state: StrongBoxState, inSoftware: Boolean, probeRunning: Boolean): CapabilityShown = when (state) {
    StrongBoxState.SUPPORTED -> CapabilityShown.STRONGBOX
    StrongBoxState.NOT_SUPPORTED -> if (inSoftware) CapabilityShown.SOFTWARE else CapabilityShown.TEE
    StrongBoxState.UNKNOWN -> if (probeRunning) CapabilityShown.TESTING else CapabilityShown.UNKNOWN
}
```

- `inSoftware` is `kind in probe.softwareKinds`: Keystore put this process's TEE test key of that kind into
  software. A kind whose TEE test failed in another way (a mismatch, a Keystore error) keeps "TEE", because Keystore
  may still put its keys into the TEE; the level pill of each key shows where it actually is. `MainActivity`
  collects `softwareKinds` and passes it to `SettingsScreen` as `softwareKinds: Set<KeyKind>`.
- In every build but `insecure` Settings cannot be shown after a failed TEE test, because the gate closes, so the
  rows read as today.
- The row: `SOFTWARE` shows `Icon(ic_no_encryption, null, size 18 dp, tint = colorScheme.error)`, 4 dp, then
  `Text(security_level_software)`; the other values as today. The row keeps `mergeDescendants` and has no tap action
  (Q9).

### 8.3 The icon

`app/src/main/res/drawable/ic_no_encryption.xml`: Material Symbols Outlined "no_encryption" (a padlock crossed by a
diagonal bar), weight 400, grade 0, optical size 24, fill 0, as a 24 dp vector with viewport 960 and
`@android:color/white` fill, with the same header comment as the other icons ("Material Symbols Outlined
"no_encryption" by Google (https://fonts.google.com/icons), Apache License 2.0."). It is tinted wherever it is drawn.

## 9. Texts (M6, T11)

### 9.1 English and German (reference)

| Key | English | German (de-DE) |
|---|---|---|
| `insecure_notice_heading` | TEST VERSION without hardware key protection | TESTVERSION ohne Hardware-Schutz der Schlüssel |
| `insecure_notice` | This version of %1$s is for tests only. It also accepts keys that Android keeps in software, outside StrongBox and the TEE, for example on an emulator or on a phone whose TEE does not work. The phone's hardware does not protect such keys: anyone who gains control of the phone may be able to copy them. | Diese Version von %1$s ist nur für Tests gedacht. Sie akzeptiert auch Schlüssel, die Android in Software aufbewahrt, außerhalb der StrongBox und der TEE, zum Beispiel auf einem Emulator oder auf einem Smartphone, dessen TEE nicht funktioniert. Die Hardware des Smartphones schützt solche Schlüssel nicht: Wer die Kontrolle über das Smartphone erlangt, kann sie unter Umständen kopieren. |
| `insecure_notice_passkeys` | Its passkeys never carry an attestation and have the all-zero AAGUID instead of the one of %1$s, so sites cannot take them for passkeys of %1$s. Use this version only with test accounts, never with real ones. | Ihre Passkeys enthalten nie eine Attestierung und haben die AAGUID aus lauter Nullen statt der von %1$s, damit Websites sie nicht für Passkeys von %1$s halten. Verwende diese Version nur mit Testkonten, nie mit echten. |
| `insecure_notice_continue` | Continue | Weiter |
| `security_level_software` | Software | Software |

The heading refines the wording of M3 (T18): "hardware key protection" names what is missing in words a user knows,
where "enforcement" leaves open what is enforced. In `strings.xml`, ASCII
apostrophes are escaped as `\'`. `%1$s` is `product_name` ("KeltKey") in every build.
`security_level_software` is translatable, unlike the
non-translatable `security_level_strongbox` and `security_level_tee`, because "Software" is a word; each language
uses the word its Android UI uses for software. The heading keeps the capital letters of "TEST VERSION" (German
"TESTVERSION") in every language that has capital letters.

### 9.2 Placement and catalog

- A new section `<!-- Insecure build (insecure-build §9) -->` at the end of `strings.xml` with the four
  `insecure_notice*` keys, and a new catalog section `### Insecure build` after `### App checks on use`.
- `security_level_software` after `security_level_unknown_secure` (section *Security levels*), in `strings.xml`,
  every catalog folder and the catalog.
- Contexts, per the catalog's rules:
  - `insecure_notice_heading`: Heading of the full-screen red notice that the insecure test build of KeltKey shows at
    every start, before any other screen. It warns that this build does not protect keys with the phone's hardware.
    All capitals for "TEST VERSION", as an alarm; the rest in normal case. A heading, short.
  - `insecure_notice`: First paragraph of that notice. Sentence 1: the build is for tests only. Sentence 2: it also
    accepts keys that Android keeps in software, outside StrongBox and the TEE (see Terms: *StrongBox or TEE*), with
    the emulator and a phone with a broken TEE as examples. Sentence 3: the phone's hardware does not protect such
    keys, so whoever controls the phone may copy them. `%1$s` is `product_name`, "KeltKey", never translated.
  - `insecure_notice_passkeys`: Second paragraph. Passkeys of this build never carry an attestation (see Terms:
    *attestation*) and have an AAGUID of all zeros instead of KeltKey's, so websites do not take them for real
    KeltKey passkeys; then the instruction to use the build only with test accounts, in the folder's form of
    address. "AAGUID" is a WebAuthn term and stays as it is. `%1$s` as above, twice.
  - `insecure_notice_continue`: Button at the end of the notice that closes it until the app is started again. The
    folder's button verb form; the same meaning as `continue_button`.
  - `security_level_software`: Label meaning that a key is kept in software, not in StrongBox or the TEE. Shown on
    the level pill of a passkey or code (a pill that cannot be tapped) and as the state of a row in Settings ›
    *Hardware capabilities*, after a red crossed-out padlock, in the insecure test build only. A single word or a
    short noun, as the language's Android UI names software; sentence case.
- Every catalog folder of `i18n/LANGUAGES.md` gets the five keys, translated per `keltkey-i18n.md` and its registry
  row, on the model of §9.1's German. No key is removed.

## 10. CI (M8, T13; Q2)

`build-apk.yml`:

- `workflow_dispatch.inputs.INSECURE`: `type: boolean`, `default: false`, description "also build the insecure test
  build (accepts software keys; for emulators and broken phones only)". `LOGGING` is unchanged.
- Job `build-insecure`, `if: github.event_name == 'workflow_dispatch' && inputs.INSECURE`, `timeout-minutes: 30`,
  the env and setup steps of `build-nolog` (`APPLICATION_ID: ${{ vars.APPLICATION_ID }}`, checkout without
  credentials, Java 25, Android SDK, platform and build tools, `setup-gradle` with `cache-provider: basic`, *Check
  the configuration*), then `./gradlew --no-daemon assembleInsecure testInsecureUnitTest lintInsecure` with
  `LOGGING: "on"` and the two developer variables. *Check the configuration* fails every manual run without
  `APPLICATION_ID`, so the job always builds the developer build. It uploads `keltkey-dev-insecure-unsigned`
  (`app/build/outputs/apk/insecure/*-unsigned.apk`, `retention-days: 1`, `if-no-files-found: error`) without a
  condition, and `reports-insecure` (`app/build/reports/lint-results-insecure.*`, `app/build/reports/tests/`,
  `app/build/test-results/`) with `if: always()`.
- Job `sign-insecure`: `needs: build-insecure`, no further condition (it runs when `build-insecure` succeeded),
  `VARIANT: insecure`, the same permissions, tool path and `steps: *sign-steps` as `sign`, so it downloads
  `keltkey-dev-insecure-unsigned` and uploads `keltkey-dev-insecure-apk`.
- `.github/actions/sign/sign.mjs`: `VARIANT` `insecure` gives the app id `‹APPLICATION_ID›.dev.insecure` (passed to
  `checks` as `id`, so the APK's package must be that id), the input `‹that id›-logging-unsigned.apk` and the output
  `signed/‹that id›-logging.apk`, with the signer checked against `‹APPLICATION_ID›.dev/certificates.txt`, the list
  that `readList` already reads. Every other value is used as today (sign-javascript-action M12). `sign.test.mjs`
  covers `logging`, `nolog` and `insecure`.
- `combine`: the download by `pattern: keltkey-dev-*-apk` with `merge-multiple: true`, which would also match
  `keltkey-dev-insecure-apk` on a manual run with *LOGGING* `off` and *INSECURE*, becomes two downloads by name into
  `apks`:

  ```yaml
      - uses: actions/download-artifact@9000827ccba6bdab643e8b6fd33ac0654aef8333 # v8
        with: { name: keltkey-dev-logging-apk, path: apks }
      - uses: actions/download-artifact@9000827ccba6bdab643e8b6fd33ac0654aef8333 # v8
        with: { name: keltkey-dev-nolog-apk, path: apks }
  ```

  Its `needs`, its condition, the step *Check both APKs* and the upload of `keltkey-dev-apks` stay as they are.
- No other job, trigger, condition or step changes, so a push and a pull request run the same jobs as before with
  the same Gradle tasks (§12).
- `codeql.yml` is unchanged. Its build is `assembleDev`, so CodeQL analyses `src/hardwareOnly/` and not
  `src/insecure/`, whose only file sets three constants and maps one level.

## 11. Scripts and run configurations (M1, T14; Q1, Q12)

- Deleted: `docs/scripts/emulator-tee-bypass.sh` and `.run/Emulator, with logging, with bypass file.run.xml`,
  `… with logging, without bypass file …`, `… without logging, with bypass file …`,
  `… without logging, without bypass file …`. The two *Phone, …* configurations stay.
- `docs/scripts/sign-dev-apk.sh`:
  - Usage `[--insecure] [--phone]` (in this order, each at most once) and `APK...`. `--emulator` is gone and, like
    any other option, is a usage error (exit 2).
  - `--insecure` only selects the build folder: without APK arguments the helper takes the APK of
    `app/build/outputs/apk/insecure/output-metadata.json` instead of `app/build/outputs/apk/dev/`, with the same
    clean-up of other files in that folder and the same messages with `insecure` and `assembleInsecure` in place of
    `dev` and `assembleDev`. `--insecure` with APK arguments is a usage error (exit 2), as `--phone` with APK
    arguments is today.
  - The list folder follows from the package, for every input, with or without `--insecure`: a package ending in
    `.dev.insecure` is checked against `app/signing-certificates/‹package without its final .insecure›/certificates.txt`;
    every other package against `app/signing-certificates/‹package›/certificates.txt`, as today. So a named
    `‹id›.dev.insecure-logging-unsigned.apk` is signed to `‹id›.dev.insecure-logging.apk` and checked against
    `‹id›.dev/`, also without `--insecure`. The messages name the list actually used.
  - A key-less insecure APK (`localhost.keltkey.*.insecure-logging.apk`) passes through unsigned, as a key-less dev
    APK does; the existing `localhost.keltkey.*-logging.apk` pattern already matches it.
  - The header comment and `usage` say this; the emulator install step goes.
- `docs/scripts/sign-dev-apk-test.sh`: the stub `emulator-tee-bypass.sh` and its cases go; new cases for
  `--insecure` (developer and key-less), for a named insecure APK without `--insecure` (checked against the
  `.dev` list), for `--insecure` with an APK argument and for `--emulator`, both usage errors.
- `docs/scripts/sdk-tools.sh`: the header names only `sign-dev-apk.sh`.

## 12. Dependency verification (T15; Q4)

`docs/scripts/update-verification-metadata.sh`: in the local write mode (no option), the second task set becomes
`help assembleDev testDevDebugUnitTest lintDevDebug assembleInsecure testInsecureUnitTest lintInsecure`. With
`--verify` (CI's strict mode) and `--no-compare` (CI's write mode) it stays
`help assembleDev testDevDebugUnitTest lintDevDebug`, so `build` runs the same Gradle tasks as today and keeps its
duration (M8). The number of task sets stays five. The header comment says which mode runs which tasks and why, and
the local write mode's final message names the insecure tasks.

After the Gradle change, run the script locally without an option (environment of `keltkey-build-env.md`), review
`git diff gradle/verification-metadata.xml` and commit the file if it changed. On 2026-12-07 the insecure tasks
passed strict verification offline with the current file, which suggests that no new checksum is needed; the
script's run from an empty Gradle home decides. A checksum that only the insecure build needs would otherwise first
fail a manual CI run with *INSECURE* or a local insecure build, with Gradle's verification error naming the
artifact; the fix is the same local run of the script.

## 13. Documentation

- **`TECHNICAL.md` › *Building*:** two shared run configurations (*Phone, with logging*, *Phone, without logging*);
  no bypass file. The command block gets `./gradlew assembleInsecure` (the insecure test build, see *Emulator*) and
  `docs/scripts/sign-dev-apk.sh --insecure`.
- **`TECHNICAL.md` › *Getting an APK without building*:** a manual run with *INSECURE* also uploads
  `keltkey-dev-insecure-apk`; nothing else does.
- **`TECHNICAL.md` › *Emulator*:** rewritten. The emulator serves UI work and tests with the insecure build. Steps:
  create the AVD; set a screen lock and a fingerprint; build and install the insecure build (key-less:
  `./gradlew assembleInsecure`, then `adb -e install -r app/build/outputs/apk/insecure/‹app id›-logging.apk`, or
  Studio's *Build Variants* `insecure` and *Run ▶*; developer build: sign with `--insecure` first); dismiss the red
  notice; turn on "Insecure KeltKey" as a passkey service. A paragraph: the dev and Play builds show only the TEE
  gate on an emulator and have no way around it (insecure-build M1); the insecure build accepts the emulator's
  software keys, shows "Software" for them, uses the all-zero AAGUID and never attests, so it cannot check KeltKey's
  real key protection or attestation, which needs a real phone with the dev build (M9). A key-less dev build
  (`./gradlew assembleDev` without `APPLICATION_ID`) still installs on an emulator, but stops at the TEE gate.
  *Limitations* keeps the emulator facts (fork-ready-builds M21) and says that the insecure build accepts what the
  dev build refuses. The paragraph on the key-less warning says that `packageInsecure` ends with it too, with the
  text unchanged (Q13).
- **`TECHNICAL.md` › *Dev and release builds*:** five builds; the insecure build's app id, name, signing, stub and
  logging rule; the table gets the row
  `| Insecure (test) | assembleInsecure | yes, always | true | no | on demand: the job build-insecure (unit tests, lint) and sign-insecure |`;
  the paragraph *Tests and lint* names `testInsecureUnitTest` and `lintInsecure`; *Installing over each other* says
  that the insecure build never installs over another build. CI: `build-apk.yml` has eight jobs, the new
  `build-insecure` and `sign-insecure` for the input *INSECURE*; `combine` downloads the two dev APKs by name; the
  strict and write modes run the task sets without the insecure tasks (§12); *Code scanning* says that CodeQL
  compiles only `src/hardwareOnly/`, not `src/insecure/`. *Local*: `--insecure`, no `--emulator`.
- **`TECHNICAL.md` › *Dependency verification*:** the local run of the script also runs the insecure tasks; CI's
  strict and write modes do not (§12).
- **`TECHNICAL.md` › *Security model*:** the first bullet's "Keys in software are refused." holds for every build but
  the insecure test build. The TEE-gate bullet loses the bypass file: every build except the insecure test build runs
  the test and shows the gate, with no way around it. A new bullet: the insecure build, its source set, its notice,
  its acceptance of software keys, the all-zero AAGUID and no attestation, its own app id and the stub. The AAGUID
  bullet adds that the insecure build uses `00000000-0000-0000-0000-000000000000`.
- **`TECHNICAL.md` › *Developer and signed builds*:** the build-kinds list says that the insecure build has the
  same kinds with `.insecure` appended to the app id and "Insecure " before the name, and never compiles a list. The
  table gets four rows after the dev rows:
  - local, no `APPLICATION_ID`, `assembleInsecure` | default debug key, by Gradle | `localhost.keltkey.k‹khash7›.insecure` | Insecure KeltKey ‹khash7› | stub | yes;
  - `APPLICATION_ID` set, `assembleInsecure`: Gradle's output (local; CI's `build-insecure`) | none: `…-unsigned.apk`, not installable | `‹APPLICATION_ID›.dev.insecure` | Insecure KeltKey | — | no;
  - the same, signed by `docs/scripts/sign-dev-apk.sh --insecure` or CI's `sign-insecure` with a key on `‹APPLICATION_ID›.dev/certificates.txt` (Q1) | that key | `‹APPLICATION_ID›.dev.insecure` | Insecure KeltKey | stub | no;
  - a folder `app/signing-certificates/‹…›.dev.insecure/` | — | — | — | every build fails (§4.4) | —.

  The *Certificate lists* bullet says that a folder ending in `.dev.insecure` is refused, with the message of §4.4.
- **`TECHNICAL.md` › *Testing*:** `./gradlew testDevDebugUnitTest` runs the shared tests and `src/testDev/`;
  `./gradlew testInsecureUnitTest` runs the shared tests and `src/testInsecure/`.
- **`TECHNICAL.md` › *Behaviour reference* and *Screen graphs*:** the insecure notice before the TEE gate
  (`open --> insecure{"Insecure build, notice not dismissed?"}`), and the "Software" row and pill.
- **`TECHNICAL.md` › *Specs*:** `| — | The insecure test build | `insecure-build` |`.
- **`TECHNICAL.md` › *Third-party components*:** `ic_no_encryption.xml` joins the Material Symbols list.
- **`FORKING.md`:**
  - The paragraph after the introduction (line 5): to try KeltKey on an emulator, build the key-less insecure build
    (`./gradlew assembleInsecure` without configuration; see [Emulator](TECHNICAL.md#emulator)); a key-less dev
    build installs there too, but stops at the TEE gate. Key-less builds need none of the steps below.
  - The builds table gets the four rows of *Developer and signed builds* above.
  - The run-configuration sentence names only the *Phone, …* configurations; the signing paragraph names
    `docs/scripts/sign-dev-apk.sh --insecure` for the developer insecure build.
  - The key-less-warning bullet names `packageDev` and `packageInsecure`.
- **`.kiro/steering/keltkey-build-env.md`:** the gate adds `./gradlew --no-daemon assembleInsecure
  testInsecureUnitTest lintInsecure`; `LOGGING=off` fails the insecure build.
- **`TESTS.md`:**
  - The intro's "Automated tests are JVM unit tests only (`./gradlew testDevDebugUnitTest`)" names
    `testInsecureUnitTest` as well.
  - The summary sentence about the bypass file becomes: "Since insecure-build (M1) the bypass file no longer exists:
    on an emulator the dev and Play builds show only the TEE gate. Emulator checks past the start use the insecure
    build; a check of the dev, key-less or Play build past the start runs on a phone, and a check that needs a
    refused software key or a closed gate past the start is retired."
  - Every check whose procedure goes past the start on an emulator gets a note, without a change to its text or
    result (keltkey-specs, *Device tests of earlier specs are historical records*):

    | Check | Outcome | Note |
    |---|---|---|
    | 7 (⬜) | retired | *(Retired by insecure-build: on an emulator the dev build shows the TEE gate (checks 299, 406), and the insecure build records the emulator's keys as software (checks 402, 404).)* |
    | 281, 282, 284, 288, 291, 292 (✅) | reworked: re-run on a phone | *(Since insecure-build, a key-less dev build shows only the TEE gate on an emulator; a re-run uses a phone.)* |
    | 285 (✅), 287 (⬜) | reworked: on a phone with Android 14 or 15 | *(Since insecure-build, the dev and Play builds show only the TEE gate on an emulator; this check runs on a phone with Android 14 or 15.)* |
    | 290 (✅) | reworked: the phone part stands | *(Since insecure-build, the emulator part cannot be re-run: the dev build shows only the TEE gate there.)* |
    | 293, 294, 295, 297 (✅) | reworked: re-run on a phone | *(Since insecure-build, the dev and Play builds show only the TEE gate on an emulator; a re-run uses a phone.)* |
    | 296 (✅) | reworked: re-run on a phone | *(Since insecure-build, the dev builds show only the TEE gate on an emulator; a re-run uses a phone, where the code and the passkey are created in secure hardware as with D.)* |
    | 289 (✅) | retired | *(Retired by insecure-build: on an emulator the dev build no longer gets past the TEE gate, and a phone gives no software keys; the refusal is covered by the unit tests of the dev build's `BuildSecurity`.)* |
    | 299 (✅) | stands | *(Since insecure-build there is no bypass file; check 406 shows that a file of its former name changes nothing.)* |
    | 300, 301 (✅) | retired | *(Retired by insecure-build: the bypass file was removed; the refusal of 301 is that of 289.)* |
    | 302 (✅) | retired | *(Retired by insecure-build: without the bypass file, Welcome cannot be accepted on an emulator, so KeltKey offers no create entry there, and a phone's working TEE never closes the gate; the provider's rule is covered by `CreateOfferTest`.)* |
    | 360 (⬜) | retired | *(Retired by insecure-build: the Emulator run configurations were removed.)* |
    | 361 (⬜) | reworked: on a phone | *(Since insecure-build, a stub build shows only the TEE gate on an emulator; this check runs on a phone.)* |

    Checks 281–292 ran before the TEE gate existed; their notes concern a re-run. 7, 287, 360 and 361 are not run;
    the summary's not-run list drops 7 and 360 as retired and keeps 287 and 361 with their new place.
  - Checks 400–409 in their short form, each ⬜ *Not run yet*, and the summary names them as not run. Check 406's
    short form says "a file of the former bypass file's name" and does not spell the name.

## 14. Testing

### 14.1 Unit tests

Shared (`src/test/`, run on `dev` and `insecure`):

- **`SecurityLevelTest` (new):** `secureHardwareLevel` for StrongBox, TEE, unknown-secure, software (0) and unknown
  (−2), each with authentication in secure hardware or not.
- **`TeeGateRulesTest`:** `insecure` replaces `bypass`: `OPEN` whenever `insecure`; otherwise as today.
- **`InfoRulesTest`:** `allGates` also varies `insecureNotice`; with it true, `gateScreen`, `startScreen` and
  `shownScreen` are `INSECURE_NOTICE` for every other input; the existing expectations hold with it false.
- **`AttestationPolicyTest`:** with `buildAttests = false`, `INSECURE_BUILD` for every input, and `attempts` false;
  the existing table with `true`.
- **`PillExplanationTest`:** `of(SOFTWARE)` and `ofCode(SOFTWARE)` are null, the other levels map as today; the
  number of states stays twenty-two.
- **`CapabilityRowsTest` (new):** `capabilityShown` for every state, `inSoftware` and `probeRunning`.
- **`AppIdsTest`:** `insecureApplicationId` and `insecureAppName` for the three build kinds.
- **`SigningCertificatesTest`:** a folder ending in `.dev.insecure` is refused with the message of §4.4; a folder
  `org.example.insecure` is accepted.
- **`BuildConfigTest`:** with `BuildConfig.BUILD_TYPE == "insecure"`, `POLICY_CERTIFICATES` is `""`; the other tests
  hold in both builds.
- **`AuthenticatorDataTest`:** `aaguidBytes(UUID(0, 0))` is sixteen zero bytes; `AAGUID_BYTES` unchanged.

Per build type:

- **`src/testDev/java/app/keltkey/BuildSecurityTest.kt`:** `INSECURE` false, `ATTESTS` true, `AAGUID` equals
  `WebAuthn.AAGUID`, `keyLevel` returns null for software, for unknown and for every level without authentication in
  secure hardware, and the hardware levels otherwise.
- **`src/testInsecure/java/app/keltkey/BuildSecurityTest.kt`:** `INSECURE` true, `ATTESTS` false, `AAGUID` is
  `00000000-0000-0000-0000-000000000000`, `keyLevel` returns `SOFTWARE` for every input that `secureHardwareLevel`
  maps to null and the hardware level otherwise.
- **Script and action tests:** `sign-dev-apk-test.sh` (§11), `sign.test.mjs` (§10), `check-signing-proof-test.py`
  (§4.4).

The key stores, the probe, the screens and the provider use Android APIs and are covered by the emulator and phone
checks of `device-test.md` (there is no instrumented-test setup).

### 14.2 Build gate (sandbox)

With the environment of `keltkey-build-env.md`, `APPLICATION_ID` unset:

```sh
./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug
LOGGING=off ./gradlew --no-daemon assembleDev
./gradlew --no-daemon assembleInsecure testInsecureUnitTest lintInsecure
LOGGING=off ./gradlew --no-daemon assembleInsecure     # must fail with the message of §4.2
```

Then `aapt2 dump badging` of the insecure APK (package, label, `application-debuggable`), the grep of acceptance
criterion 6 (outside `.kiro/specs/` no `bypass_tee_gate` and no `emulator-tee-bypass`; outside `.kiro/specs/` and
`TESTS.md` no "bypass file"; `--emulator` only in the helper test's usage-error case), and the script tests
(`docs/scripts/sign-dev-apk-test.sh`, `node --test .github/actions/sign/sign.test.mjs`,
`python3 .github/workflows/signing-certificates/check-signing-proof-test.py`). Lint must report no new error.

### 14.3 Device checks

Checks 400–407 on emulators and 408–409 on the maintainer's phone, in [device-test.md](device-test.md). They are
recorded as not run; the pull request lists them for the maintainer.

## 15. Error handling

| Operation | Failure | Recoverable? | Caller receives | Log |
|---|---|---|---|---|
| Any insecure task with `LOGGING=off` | `checkInsecureLogging` | yes: unset `LOGGING` | build fails with the message of §4.2 | Gradle error |
| Insecure developer build | invalid `APPLICATION_ID`, or no `‹id›.dev/` | yes: fix the variable or add the folder | build fails with `checkDevVariables`' message | Gradle error |
| Configuration | a list folder ending in `.dev.insecure` | yes: remove the folder | every build fails with the message of §4.4 | Gradle error |
| `acceptedLevel` / `import` | `keyLevel` returns null (dev, release) | per request | `SoftwareKeyRefused` / `TotpKeyException(SOFTWARE)`, as today | ERROR, as today |
| `acceptedLevel` / `import` | `keyLevel` returns `SOFTWARE` (insecure) | — (accepted) | the key and its level | WARN `… accepting a key outside secure hardware …; insecure build` |
| `acceptedLevel` / `import` | `KeyInfo` cannot be read | per request | `KeyGenerationFailed` / `IMPORT_FAILED`, as today | as today |
| TEE phase (insecure) | a kind fails | yes: next process | `teeFailed` is set and the gate stays open; a kind whose test key was in software joins `softwareKinds` | INFO probe line; WARN `TeeGate: the TEE test failed for ‹kind›; the insecure build tests on` |
| Notice | none: dismissal is an in-memory write | — | — | INFO `InsecureNotice: dismissed for this process` |
| Share or link under the notice | dropped | yes: share again after *Continue* | nothing read | INFO `Receive: dropped (insecure notice)` |
| `sign-dev-apk.sh --emulator`, or `--insecure` with APK arguments | usage | yes | usage, exit 2 | — |
| `sign-dev-apk.sh --insecure` | no insecure APK, or the signer is not on `‹id›.dev/certificates.txt` | yes | exit 1, the signed file deleted, as for dev | the helper's messages |
| `sign-insecure` | the same checks as `sign` | yes | job fails, nothing uploaded | `::error::` lines, as for `sign` |

## 16. Invariants and who enforces them

- **No build but `insecure` accepts a key outside secure hardware.** The build enforces it: only `src/insecure/`
  maps such a key to `SOFTWARE` (T1, §3.4), and the dev unit test checks the dev copy. The build owns it because it
  is a property of the binary, not of any input at run time.
- **No build but `insecure` gets past a failed TEE test.** `teeGateState` (pure, tested) with
  `BuildSecurity.INSECURE`, a value fixed per build; no file, setting or intent changes it (M1).
- **The insecure build never claims KeltKey's AAGUID or attests.** `Authenticator` reads `BuildSecurity.AAGUID`;
  `AttestationPolicy.decide` refuses every attempt while `ATTESTS` is false; both are tested per build type.
- **The insecure build never shows a certificate list.** The build script compiles an empty `POLICY_CERTIFICATES`
  into every insecure variant (M7); the folder refusal of §4.4 keeps the repository consistent with it.
- **The insecure build never installs over another build.** For one `APPLICATION_ID` ‹X›, its id `‹X›.dev.insecure`
  differs from the dev id `‹X›.dev` and the release id `‹X›`, and a key-less insecure id differs from the key-less
  dev id of the same key by its suffix `.insecure`. `insecureApplicationId` alone builds these ids (`AppIdsTest`).
- **No insecure build without logging.** `checkInsecureLogging` (§4.2).

## 17. Edge cases

- **The insecure build on a working phone.** Keys go to StrongBox or the TEE and show those levels; the TEE test
  passes and is stored; the notice still shows at every start; passkeys still have the all-zero AAGUID and `none`
  (Q5).
- **The insecure build and the dev build on one phone.** Two apps with separate data; both can be turned on as
  passkey services, and the sheet names them "KeltKey Dev" and "Insecure KeltKey".
- **A TEE that puts the keys of some kinds only into software.** The insecure build shows "Software" for exactly
  those kinds in *Hardware capabilities*; a new key of such a kind gets the level Keystore reports, which the level
  pill shows.
- **A TEE test that fails in another way** (a mismatch, a Keystore error, a transient failure). The insecure build
  tests on, the kind does not join `softwareKinds`, and its row keeps "TEE", because Keystore may still put its keys
  into the TEE. The level pill of each new key shows where Keystore actually put it.
- **A kind whose StrongBox state is stored as *not supported* while this process's TEE test runs.** The row shows
  "TEE" until the kind's test key turns out to be in software; then "Software". In the dev build the gate covers
  this time.
- **Rotation on the notice.** `AppContainer` keeps the flag, so the notice stays until *Continue*; after *Continue*
  a rotation does not bring it back.
- **The provider starts the process.** The insecure build's provider works at once (Q7); the next opening of the
  app shows the notice, because the process has not dismissed it.
- **An existing `bypass_tee_gate` file on a device.** Nothing reads it any more; uninstalling the app or *Clear
  storage* removes it with the directory.
- **Self-test fault switch.** `BuildConfig.DEBUG` is true in the insecure build, so the switch of strongbox-self-test
  T16 works there too.
