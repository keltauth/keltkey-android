# KeltKey — Design: the insecure test build

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [i18n rules](../../steering/keltkey-i18n.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [workflow scripts](../../steering/keltkey-workflows.md) · [tee-hardware-gate design](../tee-hardware-gate/design.md) · [release-without-logging design](../release-without-logging/design.md) · [post-build-signing design](../post-build-signing/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M10**, its technical decisions **T1–T17**, its open
questions for the maintainer **Q1–Q12**. Decisions of earlier specs are always qualified with their spec folder name.

## 0. Decision log (authority)

### 0.1 Maintainer decisions

| # | Decision | Strength | Overrules |
|---|---|---|---|
| M1 | **The bypass file mechanism is removed from all builds:** `bypass_tee_gate`, `docs/scripts/emulator-tee-bypass.sh`, `docs/scripts/sign-dev-apk.sh --emulator`, the four *Emulator, …* run configurations in `.run/`, and their docs and checks. Without the insecure build, every build runs the TEE test and shows the TEE gate when it fails; there is no way around it. | MUST | **tee-hardware-gate M8, M10, M11, T5, T6** (the bypass file, its reads and its use on emulators); **post-build-signing M11** and **T11**, as far as they name the four *Emulator, …* run configurations and `--emulator`; **post-build-signing T12** (`emulator-tee-bypass.sh`) |
| M2 | **A new Gradle build type `insecure`** (tasks `assembleInsecure`, `testInsecureUnitTest`, `lintInsecure`) is a separate test build that accepts software keys. Its software-key code lives in its own source set, `app/src/insecure/`, so that no other build compiles it. It is always debuggable and always writes log messages; `LOGGING=off` with it fails the build. It has its own app id suffix and its own app name, so it never installs over another build and never shares data with one. | MUST | **release-without-logging M21** (four builds), as far as there are now five; **release-without-logging M24** and **T16**, as far as unit tests and lint also run on the insecure build; **tee-hardware-gate M7** and **fork-ready-builds M17**, as far as the insecure build accepts software keys |
| M3 | **The insecure build shows a fully red full-screen notice at every start**, "TEST VERSION without hardware key protection" (§7, §9), dismissable for that start. Then it runs on emulators and on phones with broken hardware, and creates and uses passkeys and TOTP keys with whatever security level Keystore gives, software included. | MUST | **tee-hardware-gate M4** and **M5**, as far as the insecure build shows the notice first and never the TEE gate, and its provider never refuses because of the TEE test |
| M4 | **The insecure build's passkeys use the all-zero AAGUID and no attestation**, never KeltKey's AAGUID (scope: Q5). The other builds keep KeltKey's AAGUID and their attestation behaviour unchanged. | MUST | **android-key-attestation §4.1** and **ctap2-attestation-state decision 2**, as far as the insecure build never answers `android-key` |
| M5 | **Where the UI shows TEE or StrongBox** (Settings › *Hardware capabilities*, the level pill of a passkey or a code), a key or a capability in software shows "Software" with a red icon. The icon is a Material Symbol the app already draws from; this spec proposes "no_encryption" (T10). | MUST (the icon: MAY) | **strongbox-self-test M10**, as far as a row shows only StrongBox or TEE once its state is known |
| M6 | **All new texts are translated into every language of `i18n/LANGUAGES.md`.** | MUST | — |
| M7 | **The insecure build shows the privacy-policy stub:** no certificate list is compiled into it, whatever folders exist. | MUST | — |
| M8 | **CI builds the insecure build only on demand,** through an input of the manual *Run workflow* of `build-apk.yml`, never on a push or a pull request. The duration of CI runs is otherwise unchanged (see Q4). | MUST | — |
| M9 | **The normal dev build stays as it is**: debuggable, hardware-only, the TEE gate, KeltKey's AAGUID, real attestation. It remains the build for device checks of real behaviour. | MUST | — |
| M10 | **New emulator checks for the insecure build** (the notice, creating and using a passkey and a TOTP code in software, the all-zero AAGUID, the "Software" display); existing emulator checks that relied on the bypass file are retired. The checks are added to `TESTS.md` as not run. | MUST | **tee-hardware-gate M10** (emulator checks need the bypass file) |

### 0.2 Technical decisions

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **One object per side, same name:** `app.keltkey.BuildSecurity` exists twice, in `app/src/hardwareOnly/java/` (compiled into `dev` and `release`) and in `app/src/insecure/java/` (compiled into `insecure` only). It holds `INSECURE`, `AAGUID`, `ATTESTS` and `keyLevel(securityLevel, authInSecureHardware)`. Shared code calls only it; nothing reads a build type at run time. | — | §3 |
| T2 | **`SecurityLevel.SOFTWARE`** joins the enum in `main`; the pure `secureHardwareLevel` maps a Keystore level to StrongBox, TEE or unknown-secure, or null. Only the insecure `BuildSecurity.keyLevel` turns null into `SOFTWARE`. | — | §3.3 |
| T3 | **The build type:** `create("insecure") { initWith(getByName("debug")) … }`, debuggable, not minified, pseudolocales on, unsigned with `APPLICATION_ID` as `dev` is; unit tests enabled for it in `beforeVariants`; `"insecureImplementation"(libs.androidx.compose.ui.tooling)`. | **release-without-logging T16**, as far as unit-test tasks exist only for `testBuildType` | §4.1 |
| T4 | **`checkInsecureLogging`** fails every insecure task that compiles, tests, lints or packages when `LOGGING` is `off`; it is a task, so configuration and other builds never fail for it. | — | §4.2 |
| T5 | **App id, name, file name and BuildConfig per build kind** (§4.3): the dev values plus `.insecure` and the prefix "Insecure "; `POLICY_CERTIFICATES` always empty; `LOGGING` always true; `‹app id›-logging.apk` or `-logging-unsigned.apk` in `app/build/outputs/apk/insecure/`; `checkDevVariables`, the key-less warning and a new `checkInsecureAssets` apply to it. | — | §4.3 |
| T6 | **The TEE gate's rule takes `insecure` instead of `bypass`:** `teeGateState(insecure, passed, failed)`, `OPEN` whenever `insecure`. `TeeGate` loses `bypassed()` and its `Context`. The insecure build's TEE phase tests every kind and does not stop at a failure; the probe keeps the failed kinds as `teeFailedKinds`. | **tee-hardware-gate T1** (the parameter `bypass`), **T3**, as far as the insecure build tests on after a failure, and **T7**, as far as `TeeGate` joins a bypass file | §5 |
| T7 | **The notice is the gate `AppScreen.INSECURE_NOTICE`, first in `gateScreen`,** driven by `Gates.insecureNotice`. The process-wide flag lives in `AppContainer`, starts as `BuildSecurity.INSECURE` and is cleared by the button. | **tee-hardware-gate T8**, as far as `TEE_GATE` is the first gate and `Gates` has five fields | §7 |
| T8 | **`HardwareKeyStore` and `TotpKeyStore` ask `BuildSecurity.keyLevel`** after each key creation; null refuses as today, `SOFTWARE` is accepted with a WARN log line. | — | §6.1 |
| T9 | **`Authenticator` takes the AAGUID from `BuildSecurity.AAGUID`; `AttestationPolicy.decide` gets the parameter `buildAttests`** and returns the new `AttestationDecision.INSECURE_BUILD` (no attempt) when it is false. The Settings switch *Send attestation when a site asks for it* is shown off and disabled in the insecure build (Q8). | — | §6.2 |
| T10 | **"Software" in the UI:** the label `security_level_software`, the pill states `SOFTWARE` and `CODE_SOFTWARE` with their explanations, the icon `ic_no_encryption.xml` (Material Symbols Outlined "no_encryption") tinted `colorScheme.error`, and the pure row rule `capabilityShown` for *Hardware capabilities*. | — | §8 |
| T11 | **New strings:** the section *Insecure build* (`insecure_notice_heading`, `insecure_notice`, `insecure_notice_passkeys`, `insecure_notice_continue`) and `security_level_software`, `explain_software`, `explain_code_software` in their existing sections. | — | §9 |
| T12 | **No build check beyond the source sets:** a dex scan is not added, because the source-set layout of T1 already makes a non-insecure build with the software path impossible to compile (§3.4). | — | §3.4 |
| T13 | **CI:** a boolean input `INSECURE` of `workflow_dispatch`; a job `build-insecure` (only for that input) builds, tests and lints the insecure build and uploads `keltkey-dev-insecure-unsigned`; a job `sign-insecure` signs it with the dev key as `sign` does and uploads `keltkey-dev-insecure-apk` (Q1, Q2). | — | §10 |
| T14 | **Scripts:** `emulator-tee-bypass.sh` and the four *Emulator, …* run configurations are deleted; `sign-dev-apk.sh` loses `--emulator` and gains `--insecure`, and signs `‹id›.dev.insecure-logging-unsigned.apk` against the list of `‹id›.dev` (Q1). | **post-build-signing T9**, as far as `sdk-tools.sh` also serves `emulator-tee-bypass.sh` | §11 |
| T15 | **Dependency verification:** the second task set of `update-verification-metadata.sh` also runs `assembleInsecure testInsecureUnitTest lintInsecure`, in all its modes (Q4). | — | §12 |
| T16 | **Certificate lists:** the insecure developer build needs `app/signing-certificates/‹APPLICATION_ID›.dev/` as the dev build does; a list folder whose name ends in `.insecure` is refused by the build and by *proof of possession* (Q3). | — | §4.4 |
| T17 | **Tests by build type:** shared JVM tests stay in `src/test/`; `src/testDev/` checks the hardware-only `BuildSecurity`, `src/testInsecure/` the insecure one. `BuildConfigTest` reads `BuildConfig.BUILD_TYPE`. | — | §14 |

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
  - *Alternative:* `build-insecure` runs Gradle without `APPLICATION_ID`, so the build is key-less and signed with
    the runner's fresh debug key, and uploads it directly; no signing job, no secret. Each run's APK is then a new app
    (`localhost.keltkey.k‹khash7›.insecure`) that cannot update the previous one.
- **Q3 — Certificate-list folder checks.** *Proposal (followed here, T16):* (a) an insecure developer build fails
  without `app/signing-certificates/‹APPLICATION_ID›.dev/`, as the dev build does, because its signer is checked
  against that list; (b) `readCertificateFolders` and `check-signing-proof.py` refuse a folder whose name ends in
  `.insecure`, so nobody adds a list that the insecure build would ignore anyway (M7). *Alternative for (b):* no
  refusal; such a folder is accepted and has no effect.
- **Q4 — Verification task set and the duration of strict CI runs.** `update-verification-metadata.sh` must cover
  every configuration the builds use, and CI's strict mode (a pull request with a build-system change) runs it with
  `--verify`. *Proposal (followed here, T15):* the insecure tasks join the second task set in every mode, so a
  strict run builds, tests and lints the insecure build too, without uploading it. This lengthens those runs by
  roughly the duration of one more build, test and lint, an estimated 3–5 minutes of the 18 they take now; normal
  push and pull request runs are unchanged. *Alternative:* the insecure tasks run only when the script writes the
  file, not with `--verify`; strict runs keep their duration, and a checksum that only the insecure build needs is
  then first noticed when someone builds it.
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
- **Q9 — "No tap action at all".** The conversation that led to this spec agreed to "no tap action at all" without
  naming what it applied to. *Proposal (followed here):* the red icon and the "Software" value in *Hardware
  capabilities* have no tap action, as the rows there have none today; the level pill "Software" on a detail screen
  opens its explanation like every other level pill. *Alternative:* the "Software" pill is not tappable either, and
  `explain_software` and `explain_code_software` are dropped.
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
| `buildSrc/src/main/kotlin/app/keltkey/buildlogic/SigningCertificates.kt` | Refuse folder names ending in `.insecure` (§4.4) |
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
| `app/src/main/java/app/keltkey/ui/credentials/PillExplanation.kt`, `CredentialDetailScreen.kt`, `ui/codes/CodeDetailScreen.kt` | The "Software" pill (§8.1) |
| `app/src/main/java/app/keltkey/ui/settings/SettingsScreen.kt`, `ui/settings/CapabilityRules.kt` (**new**) | The capability rows, the disabled switch (§8.2, §6.2) |
| `app/src/main/res/drawable/ic_no_encryption.xml` (**new**) | §8.3 |
| `app/src/main/res/values*/strings.xml` (every catalog folder), `i18n/TRANSLATION_KEYS.md` | §9 |
| `app/src/test/…`, `app/src/testDev/…` (**new**), `app/src/testInsecure/…` (**new**) | §14 |
| `docs/scripts/emulator-tee-bypass.sh`, `.run/Emulator, *.run.xml` (4 files) | **deleted** (M1) |
| `docs/scripts/sign-dev-apk.sh`, `sign-dev-apk-test.sh`, `sdk-tools.sh` | §11 |
| `docs/scripts/update-verification-metadata.sh` | §12 |
| `.github/workflows/build-apk.yml`, `.github/actions/sign/sign.mjs`, `sign.test.mjs` | §10 |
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
- `readCertificateFolders`: after `folderNameProblem`, a name ending in `.insecure` throws
  `CertificateListException("$ROOT/$name is the app id of an insecure build, which never shows the privacy policy and has no certificate list (insecure-build M7).")`.
- `check-signing-proof.py`'s `folder_problem` returns the same sentence for such a folder, so *proof of possession*
  fails the pull request that adds it.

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
  `probe.teeFailedKinds.value.isNotEmpty()` to the rule; `states()` combines `capabilities.teePassed` and
  `probe.teeFailedKinds`. `AppContainer` constructs it without `appContext`.
- `StrongBoxProbe`: `teeFailed: StateFlow<Boolean>` becomes `teeFailedKinds: StateFlow<Set<KeyKind>>`, empty at
  process start, never reset. `runTee`:

  ```kotlin
  for (kind in teeKindsToTest(capabilities.teePassed.value)) {
      if (probe(kind, strongBox = false) == Outcome.PASSED) {
          capabilities.recordTeePassed(kind, "probe")
      } else {
          _teeFailedKinds.value = _teeFailedKinds.value + kind
          if (!BuildSecurity.INSECURE) {
              Log.w(TAG, "TeeGate: the TEE test failed for ${kind.name}; the gate is closed until the next start")
              return
          }
          Log.w(TAG, "TeeGate: the TEE test failed for ${kind.name}; the insecure build keeps such keys in software")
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
WARN and returns it. The StrongBox branch is unchanged. Key generation, the StrongBox-first order, the self-test of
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

- `PillExplanation` gets `SOFTWARE(R.string.security_level_software, R.string.explain_software)` and
  `CODE_SOFTWARE(R.string.security_level_software, R.string.explain_code_software)`; `of(SOFTWARE)` and
  `ofCode(SOFTWARE)` return them. The KDoc's count becomes twenty-four, and the sentence that `SecurityLevel.kt` does
  not change goes.
- `CredentialDetailScreen.Pills`: when `e.securityLevel == SecurityLevel.SOFTWARE`, the level `AssistChip` gets
  `leadingIcon = { Icon(painterResource(R.drawable.ic_no_encryption), null, Modifier.size(AssistChipDefaults.IconSize), tint = colorScheme.error) }`.
  Colours, label, TalkBack text and tap action stay as for the other levels (Q9).
- `CodeDetailScreen.Pill` gets a parameter `iconTint: Color = Color.Unspecified`; the level pill of a `SOFTWARE`
  code passes `icon = R.drawable.ic_no_encryption, iconTint = colorScheme.error`.

### 8.2 *Hardware capabilities* (`ui/settings/CapabilityRules.kt`, new, pure)

```kotlin
/** What a row of Hardware capabilities shows (strongbox-self-test M10; insecure-build M5, T10). */
enum class CapabilityShown { STRONGBOX, TEE, SOFTWARE, TESTING, UNKNOWN }

fun capabilityShown(state: StrongBoxState, teeFailed: Boolean, probeRunning: Boolean): CapabilityShown = when (state) {
    StrongBoxState.SUPPORTED -> CapabilityShown.STRONGBOX
    StrongBoxState.NOT_SUPPORTED -> if (teeFailed) CapabilityShown.SOFTWARE else CapabilityShown.TEE
    StrongBoxState.UNKNOWN -> if (probeRunning) CapabilityShown.TESTING else CapabilityShown.UNKNOWN
}
```

- `teeFailed` is `kind in probe.teeFailedKinds`. `MainActivity` collects `teeFailedKinds` and passes it to
  `SettingsScreen` as `softwareKinds: Set<KeyKind>`.
- In every build but `insecure` the set is empty whenever Settings can be shown, because a failed TEE test closes the
  gate, so the rows read as today.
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
| `explain_software` | This passkey's key is kept in software, outside this phone's StrongBox and TEE, because this test version of KeltKey accepts such keys. The phone's hardware does not protect it, so it may be possible to copy it. | Der Schlüssel dieses Passkeys liegt in Software, außerhalb der StrongBox und der TEE dieses Smartphones, weil diese Testversion von KeltKey solche Schlüssel akzeptiert. Die Hardware des Smartphones schützt ihn nicht, deshalb lässt er sich unter Umständen kopieren. |
| `explain_code_software` | This code's key is kept in software, outside this phone's StrongBox and TEE, because this test version of KeltKey accepts such keys. The phone's hardware does not protect it, so it may be possible to copy it. | Der Schlüssel dieses Codes liegt in Software, außerhalb der StrongBox und der TEE dieses Smartphones, weil diese Testversion von KeltKey solche Schlüssel akzeptiert. Die Hardware des Smartphones schützt ihn nicht, deshalb lässt er sich unter Umständen kopieren. |

In `strings.xml`, ASCII apostrophes are escaped as `\'`. `%1$s` is `product_name` ("KeltKey") in every build. The
explanations use the literal "KeltKey" like `explain_tee`. `security_level_software` is translatable, unlike the
non-translatable `security_level_strongbox` and `security_level_tee`, because "Software" is a word; each language
uses the word its Android UI uses for software. The heading keeps the capital letters of "TEST VERSION" (German
"TESTVERSION") in every language that has capital letters.

### 9.2 Placement and catalog

- A new section `<!-- Insecure build (insecure-build §9) -->` at the end of `strings.xml` with the four
  `insecure_notice*` keys, and a new catalog section `### Insecure build` after `### App checks on use`.
- `security_level_software` after `security_level_unknown_secure` (section *Security levels*), `explain_software`
  after `explain_unknown_secure` (*Credential list*), `explain_code_software` after `explain_code_unknown_secure`
  (*TOTP codes*), in `strings.xml`, every catalog folder and the catalog.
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
    the level pill of a passkey or code and as the state of a row in Settings › *Hardware capabilities*, after a red
    crossed-out padlock, in the insecure test build only. A single word or a short noun, as the language's Android UI
    names software; sentence case.
  - `explain_software`, `explain_code_software`: Explanations opened by tapping the "Software" pill of a passkey or a
    TOTP code; built like `explain_tee` and `explain_code_tee`, with the code twin using the folder's word for a
    code's key. They say why the key is in software (this test version accepts such keys) and that it may be
    copied. The literal "KeltKey" is never translated.
- Every catalog folder of `i18n/LANGUAGES.md` gets the seven keys, translated per `keltkey-i18n.md` and its registry
  row, on the model of §9.1's German. No key is removed.

## 10. CI (M8, T13; Q2)

`build-apk.yml`:

- `workflow_dispatch.inputs.INSECURE`: `type: boolean`, `default: false`, description "also build the insecure test
  build (accepts software keys; for emulators and broken phones only)". `LOGGING` is unchanged.
- Job `build-insecure`, `if: github.event_name == 'workflow_dispatch' && inputs.INSECURE`, `timeout-minutes: 30`,
  the env and setup steps of `build-nolog` (checkout without credentials, Java 25, Android SDK, platform and build
  tools, `setup-gradle` with `cache-provider: basic`, *Check the configuration*), then
  `./gradlew --no-daemon assembleInsecure testInsecureUnitTest lintInsecure` with `LOGGING: "on"` and the two
  developer variables. It uploads `keltkey-dev-insecure-unsigned` (`app/build/outputs/apk/insecure/*-unsigned.apk`,
  `retention-days: 1`, `if-no-files-found: error`) when `APPLICATION_ID` is set, and `reports-insecure`
  (`app/build/reports/lint-results-insecure.*`, `app/build/reports/tests/`, `app/build/test-results/`) always.
- Job `sign-insecure`: `needs: build-insecure`, `if: vars.APPLICATION_ID != ''`, `VARIANT: insecure`, the same
  permissions, tool path and `steps: *sign-steps` as `sign`, so it downloads `keltkey-dev-insecure-unsigned` and
  uploads `keltkey-dev-insecure-apk`.
- `.github/actions/sign/sign.mjs`: `VARIANT` `insecure` means the app id `‹APPLICATION_ID›.dev.insecure`, the input
  `‹id›-logging-unsigned.apk` and the output `signed/‹id›-logging.apk`; the signer is still checked against
  `‹APPLICATION_ID›.dev/certificates.txt`. Any other `VARIANT` than `logging`, `nolog` or `insecure` fails.
  `sign.test.mjs` covers the three.
- No other job, trigger, condition or step changes, so a push and a pull request run the same jobs as before
  (`combine` still needs only `sign` and `sign-nolog`).

## 11. Scripts and run configurations (M1, T14; Q1, Q12)

- Deleted: `docs/scripts/emulator-tee-bypass.sh` and `.run/Emulator, with logging, with bypass file.run.xml`,
  `… with logging, without bypass file …`, `… without logging, with bypass file …`,
  `… without logging, without bypass file …`. The two *Phone, …* configurations stay.
- `docs/scripts/sign-dev-apk.sh`:
  - Usage `[--insecure] [--phone]` and `APK...`; `--emulator` is gone and is a usage error (exit 2).
  - `--insecure` takes the APK of `app/build/outputs/apk/insecure/output-metadata.json` instead of the dev folder.
  - A named or found `‹id›.dev.insecure-logging-unsigned.apk` is signed to `‹id›.dev.insecure-logging.apk`, and its
    signer is checked against `app/signing-certificates/‹id›.dev/certificates.txt`. A key-less insecure APK passes
    through unsigned, as a key-less dev APK does.
  - The header comment and `usage` say this; the emulator install step goes.
- `docs/scripts/sign-dev-apk-test.sh`: the stub `emulator-tee-bypass.sh` and its cases go; new cases for
  `--insecure` (developer and key-less) and for `--emulator` as a usage error.
- `docs/scripts/sdk-tools.sh`: the header names only `sign-dev-apk.sh`.

## 12. Dependency verification (T15; Q4)

`docs/scripts/update-verification-metadata.sh`: the second task set becomes
`help assembleDev testDevDebugUnitTest lintDevDebug assembleInsecure testInsecureUnitTest lintInsecure`, in the
write, `--no-compare` and `--verify` modes alike; the header comment and the final message name it. The number of
task sets stays five. After the Gradle change, run the script locally (environment of `keltkey-build-env.md`),
review `git diff gradle/verification-metadata.xml` and commit the file if it changed. On 2026-12-07 the insecure tasks
passed strict verification offline with the current file, which suggests that no new checksum is needed; the
script's run from an empty Gradle home decides.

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
  real key protection or attestation, which needs a real phone with the dev build (M9). *Limitations* keeps the
  emulator facts (fork-ready-builds M21) and says that the insecure build accepts what the dev build refuses.
- **`TECHNICAL.md` › *Dev and release builds*:** five builds; the insecure build's app id, name, signing, stub and
  logging rule; the table gets the row
  `| Insecure (test) | assembleInsecure | yes, always | true | no | on demand: the job build-insecure (unit tests, lint) and sign-insecure |`;
  the paragraph *Tests and lint* names `testInsecureUnitTest` and `lintInsecure`; *Installing over each other* says
  that the insecure build never installs over another build. CI: the jobs `build-insecure` and `sign-insecure` and
  the input *INSECURE*; *Local*: `--insecure`, no `--emulator`.
- **`TECHNICAL.md` › *Security model*:** the TEE-gate bullet loses the bypass file: every build except the insecure
  test build runs the test and shows the gate, with no way around it. A new bullet: the insecure build, its source
  set, its notice, its acceptance of software keys, the all-zero AAGUID and no attestation, its own app id and the
  stub. The AAGUID bullet adds that the insecure build uses `00000000-0000-0000-0000-000000000000`.
- **`TECHNICAL.md` › *Behaviour reference* and *Screen graphs*:** the insecure notice before the TEE gate
  (`open --> insecure{"Insecure build, notice not dismissed?"}`), and the "Software" row and pill.
- **`TECHNICAL.md` › *Specs*:** `| — | The insecure test build | `insecure-build` |`.
- **`TECHNICAL.md` › *Third-party components*:** `ic_no_encryption.xml` joins the Material Symbols list.
- **`FORKING.md`:** the builds table gets rows for the key-less and the developer insecure build (app id, name,
  stub, signing); the run-configuration sentence names only the *Phone, …* configurations.
- **`.kiro/steering/keltkey-build-env.md`:** the gate adds `./gradlew --no-daemon assembleInsecure
  testInsecureUnitTest lintInsecure`; `LOGGING=off` fails the insecure build.
- **`TESTS.md`:**
  - The summary sentence about the bypass file becomes: "Since insecure-build (M1) the bypass file no longer exists:
    on an emulator the dev and Play builds show only the TEE gate. Emulator checks past the start use the insecure
    build, which accepts software keys, so a check that expects a software key to be refused cannot run on an emulator
    any more."
  - Notes on retired checks, without changing their results: 289 *(Retired by insecure-build: the dev build no longer
    gets past the TEE gate on an emulator; the refusal is covered by the unit tests of the dev build's
    `BuildSecurity`.)*; 300 and 301 *(Retired by insecure-build: the bypass file was removed.)*; 360 *(Retired by
    insecure-build: the Emulator run configurations were removed.)*.
  - Checks 400–409 in their short form, each ⬜ *Not run yet*, and the summary names them as not run.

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
- **`PillExplanationTest`:** `of(SOFTWARE)` and `ofCode(SOFTWARE)`.
- **`CapabilityRulesTest` (new):** `capabilityShown` for every state, `teeFailed` and `probeRunning`.
- **`AppIdsTest`:** `insecureApplicationId` and `insecureAppName` for the three build kinds.
- **`SigningCertificatesTest`:** a folder ending in `.insecure` is refused with the message of §4.4.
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
criterion 6 (outside `.kiro/specs/` no `bypass_tee_gate` and no `emulator-tee-bypass`; `--emulator` only in the
helper test's usage-error case), and the script tests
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
| Configuration | a list folder ending in `.insecure` | yes: remove the folder | every build fails with the message of §4.4 | Gradle error |
| `acceptedLevel` / `import` | `keyLevel` returns null (dev, release) | per request | `SoftwareKeyRefused` / `TotpKeyException(SOFTWARE)`, as today | ERROR, as today |
| `acceptedLevel` / `import` | `keyLevel` returns `SOFTWARE` (insecure) | — (accepted) | the key and its level | WARN `… accepting a key outside secure hardware …; insecure build` |
| `acceptedLevel` / `import` | `KeyInfo` cannot be read | per request | `KeyGenerationFailed` / `IMPORT_FAILED`, as today | as today |
| TEE phase (insecure) | a kind fails | yes: next process | the kind joins `teeFailedKinds`; the gate stays open | INFO probe line; WARN `TeeGate: … the insecure build keeps such keys in software` |
| Notice | none: dismissal is an in-memory write | — | — | INFO `InsecureNotice: dismissed for this process` |
| Share or link under the notice | dropped | yes: share again after *Continue* | nothing read | INFO `Receive: dropped (insecure notice)` |
| `sign-dev-apk.sh --emulator` | removed option | yes | usage, exit 2 | — |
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
- **The insecure build never installs over another build.** Its app id always ends in `.insecure`, which no other
  build's id does (`AppIdsTest`).
- **No insecure build without logging.** `checkInsecureLogging` (§4.2).

## 17. Edge cases

- **The insecure build on a working phone.** Keys go to StrongBox or the TEE and show those levels; the TEE test
  passes and is stored; the notice still shows at every start; passkeys still have the all-zero AAGUID and `none`
  (Q5).
- **The insecure build and the dev build on one phone.** Two apps with separate data; both can be turned on as
  passkey services, and the sheet names them "KeltKey Dev" and "Insecure KeltKey".
- **A TEE that fails for some kinds only.** The insecure build shows "Software" for exactly those kinds in *Hardware
  capabilities*; a new key of such a kind gets the level Keystore reports, which the level pill shows.
- **A kind whose StrongBox state is stored as *not supported* while this process's TEE test runs.** The row shows
  "TEE" until the kind fails; then "Software". In the dev build the gate covers this time.
- **Rotation on the notice.** `AppContainer` keeps the flag, so the notice stays until *Continue*; after *Continue*
  a rotation does not bring it back.
- **The provider starts the process.** The insecure build's provider works at once (Q7); the next opening of the
  app shows the notice, because the process has not dismissed it.
- **An existing `bypass_tee_gate` file on a device.** Nothing reads it any more; uninstalling the app or *Clear
  storage* removes it with the directory.
- **Self-test fault switch.** `BuildConfig.DEBUG` is true in the insecure build, so the switch of strongbox-self-test
  T16 works there too.
