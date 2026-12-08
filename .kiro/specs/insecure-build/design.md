# KeltKey — Design: the insecure test build

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [i18n rules](../../steering/keltkey-i18n.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [workflow scripts](../../steering/keltkey-workflows.md) · [tee-hardware-gate design](../tee-hardware-gate/design.md) · [release-without-logging design](../release-without-logging/design.md) · [post-build-signing design](../post-build-signing/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M27**, its technical decisions **T1–T18**. Decisions
of earlier specs are always qualified with their spec folder name.

## 0. Decision log (authority)

### 0.1 Maintainer decisions

| # | Decision | Strength | Overrules |
|---|---|---|---|
| M1 | **The bypass file mechanism is removed from all builds:** `bypass_tee_gate`, `docs/scripts/emulator-tee-bypass.sh`, `docs/scripts/sign-dev-apk.sh --emulator`, the four *Emulator, …* run configurations in `.run/`, and their docs and checks. Without the insecure build, every build runs the TEE test and shows the TEE gate when it fails; there is no way around it. | MUST | **tee-hardware-gate M8, M10, M11, T5, T6** (the bypass file, its reads and its use on emulators); **post-build-signing M11** and **T11**, as far as they name the four *Emulator, …* run configurations and `--emulator`; **post-build-signing T12** (`emulator-tee-bypass.sh`) |
| M2 | **A new Gradle build type `insecure`** (tasks `assembleInsecure`, `testInsecureUnitTest`, `lintInsecure`) is a separate test build that accepts software keys. Its software-key code lives in its own source set, `app/src/insecure/`, so that no other build compiles it. It is always debuggable and always writes log messages; `LOGGING=off` with it fails the build. It has its own app id suffix and its own app name, so it never installs over another build and never shares data with one. | MUST | **release-without-logging M21** (four builds), as far as there are now five; **release-without-logging M24** and **T16**, as far as unit tests and lint also run on the insecure build; **tee-hardware-gate M7**, **fork-ready-builds M17** and **fork-ready-builds M21**, as far as the insecure build accepts software keys and KeltKey refuses the emulator's keys; **totp-codes M7**, as far as the insecure build keeps a TOTP key that landed in software; **on-device-passkeys Requirement 2.4** (design §10), as far as the insecure build keeps a passkey key outside secure hardware |
| M3 | **The insecure build shows a fully red full-screen notice at every start** (its texts: M25), dismissable for that start; behind the system bars it need not be red (M23). Then it runs on emulators and on phones with broken hardware, and creates and uses passkeys and TOTP keys with whatever security level Keystore gives, software included. | MUST | **tee-hardware-gate M4** and **M5**, as far as the insecure build shows the notice first and never the TEE gate, and its provider never refuses because of the TEE test |
| M4 | **Every passkey of the insecure build uses the all-zero AAGUID**, never KeltKey's AAGUID. The other builds keep KeltKey's AAGUID and their attestation behaviour unchanged. | MUST | **on-device-passkeys §8.1** (KeltKey's AAGUID, never changed), as far as the insecure build's passkeys carry the all-zero AAGUID |
| M5 | **Software passkeys of the insecure build carry no attestation; the attestation code and the setting *Send attestation when a site asks for it* stay as they are.** Keystore's attestation of a software key has a software-only certificate or fails, and the existing chain check answers `none` for it. | MAY | — |
| M6 | **Where the UI shows TEE or StrongBox** (Settings › *Hardware capabilities*, the level pill of a passkey or a code), a key or a capability in software shows "Software" with a red icon. The icon is the Material Symbols Outlined "no_encryption" (a lock with a slash) in the theme's error colour (T10). | MUST (the icon: MAY) | **strongbox-self-test M10**, as far as a row shows only StrongBox or TEE once its state is known |
| M7 | **All new texts are translated into every language of `i18n/LANGUAGES.md`.** | MUST | — |
| M8 | **The insecure build shows the privacy-policy stub:** there is no certificate list for its app id. | MUST | — |
| M9 | **No folder rule for the insecure app id** is added to the certificate-list checks. | MAY | — |
| M10 | **CI builds the insecure build only on demand,** through an input of the manual *Run workflow* of `build-apk.yml`, never on a push or a pull request. The duration of CI runs is otherwise unchanged. | MUST | — |
| M11 | **The normal dev build stays as it is**: debuggable, hardware-only, the TEE gate, KeltKey's AAGUID, real attestation. It remains the build for device checks of real behaviour. | MUST | — |
| M12 | **New emulator checks for the insecure build** (the notice, creating and using a passkey and a TOTP code in software, the all-zero AAGUID, the "Software" display); existing emulator checks that relied on the bypass file are reworked or retired. The checks are added to `TESTS.md` as not run. | MUST | **tee-hardware-gate M10** (emulator checks need the bypass file) |
| M13 | **Local signing as the dev build:** with `APPLICATION_ID`, Gradle writes the insecure build unsigned and `docs/scripts/sign-dev-apk.sh` signs it with the dev key; without `APPLICATION_ID`, Gradle signs it key-less with the default debug key. | MUST | — |
| M14 | **CI signs the insecure build with the dev key**, as it signs the dev build. | MUST | **post-build-signing M15**, as far as `sign-insecure` is a third signing job with the four `KELTKEY_DEV_*` secrets |
| M15 | **The insecure build adds no dependency of its own:** it resolves only libraries the dev build also resolves and differs from it only in its own source set. A dependency of its own would need `update-verification-metadata.sh` extended first. **The insecure tasks join no task set of `update-verification-metadata.sh`, in no mode** (not the local write mode, not `--no-compare`, not `--verify`). The checksums the existing task sets write suffice, and the insecure build is verified against them like every other build. | MUST | **dependency-verification M4**, as far as the generation does not run the insecure build's configurations |
| M16 | **"Every start" of the insecure build is once per app process.** | MAY | — |
| M17 | **The insecure build's passkey provider works before the notice is dismissed.** | MAY | — |
| M18 | **The level pill "Software" on a detail screen opens its explanation like every other level pill**, with the new texts `explain_software` and `explain_code_software`. The rows of *Hardware capabilities* keep having no tap action. | MAY | — |
| M19 | **Texts that say keys are kept in StrongBox or the TEE stay unchanged** in the insecure build. | MAY | — |
| M20 | **The insecure build has a red variant of the launcher icon:** KeltKey's logo on a red disc, as the red background layer of the adaptive icon, in the insecure build's own resources. **The in-app KeltKey chip** (the icon of a passkey without a stored favicon, in the list and in the detail header) **is red too**, as an extra visible sign. | MAY | **favicon-display-name D22**, as far as the insecure build's KeltKey chip is red instead of white |
| M21 | **No new shared run configuration** for the insecure build; the documented command lines (the signing helper, `adb`) are enough. | MAY | — |
| M22 | **The build warning reads "Use it for tests only, never with real accounts."** It is shown for every key-less build (dev and insecure) and for every insecure build, also the one signed with the dev key. | MAY | **fork-ready-builds M12** and **T9**, as far as the warning's second sentence changes and an insecure developer build also ends with a warning |
| M23 | **The notice need not be red behind the status bar and the navigation bar**, on any Android version; nothing is done to colour the system bars or their icons for it. | MAY | — |
| M24 | **The insecure build's app name is the dev build's name with "Insecure" in front:** "Insecure KeltKey" for the build signed with the dev key, "Insecure KeltKey ‹khash7›" for a key-less build (as the key-less dev build is "KeltKey ‹khash7›"), and "Insecure KeltKey PR #‹n›" for a key-less build of a pull request (as the key-less dev build is "KeltKey PR #‹n›"). | MAY | — |
| M25 | **The notice's texts:** the heading "TEST VERSION without hardware key protection", the body of §9.1 (a test version without hardware protection of the keys, what that means, never for real accounts) and the button "Continue", which dismisses it for the process. Back leaves the app without dismissing it. | MAY | — |
| M26 | **No build check beyond the source sets:** no dex scan is added; the source-set layout of T1 already makes a build other than `insecure` with the software path impossible to compile (§3.4). | MAY | — |
| M27 | **The names in CI:** the `workflow_dispatch` input `INSECURE`, and the artifacts `keltkey-dev-insecure-unsigned` (the unsigned insecure developer build) and `keltkey-dev-insecure-apk` (the one signed with the dev key). | MAY | — |

### 0.2 Technical decisions

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **One object per side, same name:** `app.keltkey.BuildSecurity` exists twice, in `app/src/hardwareOnly/java/` (compiled into `dev` and `release`) and in `app/src/insecure/java/` (compiled into `insecure` only). It holds `INSECURE`, `AAGUID` and `keyLevel(securityLevel, authInSecureHardware)`. Shared code calls only it; nothing reads a build type at run time. | — | §3 |
| T2 | **`SecurityLevel.SOFTWARE`** joins the enum in `main`; the pure `secureHardwareLevel` maps a Keystore level to StrongBox, TEE or unknown-secure, or null. Only the insecure `BuildSecurity.keyLevel` turns null into `SOFTWARE`. | — | §3.3 |
| T3 | **The build type:** `create("insecure") { initWith(getByName("debug")) … }`, debuggable, not minified, pseudolocales on, unsigned with `APPLICATION_ID` as `dev` is; unit tests enabled for it in `beforeVariants`; `"insecureImplementation"(libs.androidx.compose.ui.tooling)`. | **release-without-logging T16**, as far as unit-test tasks exist only for `testBuildType` | §4.1 |
| T4 | **`checkInsecureLogging`** fails every insecure task that compiles, tests, lints or packages when `LOGGING` is `off`; it is a task, so configuration and other builds never fail for it. | — | §4.2 |
| T5 | **App id, name, file name and BuildConfig per build kind** (§4.3): the dev values plus `.insecure` and the prefix "Insecure "; `POLICY_CERTIFICATES` always empty, whatever folders exist, so M8 holds without a folder rule (M9); `LOGGING` always true; `‹app id›-logging.apk` or `-logging-unsigned.apk` in `app/build/outputs/apk/insecure/`; `checkDevVariables` and a new `checkInsecureAssets` apply to it. | — | §4.3 |
| T6 | **The TEE gate's rule takes `insecure` instead of `bypass`:** `teeGateState(insecure, passed, failed)`, `OPEN` whenever `insecure`. `TeeGate` loses `bypassed()` and its `Context`. The insecure build's TEE phase tests every kind and does not stop at a failure; the probe keeps, besides `teeFailed`, the kinds whose TEE test key Keystore put into software as `softwareKinds`. | **tee-hardware-gate T1** (the parameter `bypass`), **T3**, as far as the insecure build tests on after a failure, and **T7**, as far as `TeeGate` joins a bypass file | §5 |
| T7 | **The notice is the gate `AppScreen.INSECURE_NOTICE`, first in `gateScreen`,** driven by `Gates.insecureNotice`. The process-wide flag lives in `AppContainer`, starts as `BuildSecurity.INSECURE` and is cleared by the button. | **tee-hardware-gate T8**, as far as `TEE_GATE` is the first gate and `Gates` has five fields | §7 |
| T8 | **`HardwareKeyStore` and `TotpKeyStore` ask `BuildSecurity.keyLevel`** after each key creation; null refuses as today, `SOFTWARE` is accepted with a WARN log line. | — | §6.1 |
| T9 | **`Authenticator` takes the AAGUID from `BuildSecurity.AAGUID`.** The attestation decision, the key challenge and the check of the chain are unchanged; `AndroidKeyAttestation.checkDescription` already turns a software key's attestation into `none`. | — | §6.2 |
| T10 | **"Software" in the UI:** the label `security_level_software`; the pill states `SOFTWARE` and `CODE_SOFTWARE` with the explanations `explain_software` and `explain_code_software`; the level pill "Software" has the leading icon `ic_no_encryption.xml` (Material Symbols Outlined "no_encryption") tinted `colorScheme.error`; and the pure row rule `capabilityShown` in `ui/settings/CapabilityRows.kt` for *Hardware capabilities*. | — | §8 |
| T11 | **New strings:** the section *Insecure build* (`insecure_notice_heading`, `insecure_notice`, `insecure_notice_passkeys`, `insecure_notice_continue`), `security_level_software` in the section *Security levels*, and `explain_software` and `explain_code_software` next to the other level explanations. | — | §9 |
| T12 | **The red launcher icon and chip** come from `app/src/insecure/res/values/colors.xml`, which overrides `ic_launcher_background` with `#C62828`; `KeltKeyIconChip` already fills its disc with that colour (passkey-list-polish D8). | — | §4.6 |
| T13 | **CI:** a boolean input `INSECURE` of `workflow_dispatch`; a job `build-insecure` (only for that input) builds, tests and lints the insecure developer build and uploads `keltkey-dev-insecure-unsigned`; a job `sign-insecure` signs it with the dev key as `sign` does and uploads `keltkey-dev-insecure-apk` (M14). `combine` downloads the two dev APKs by name instead of by pattern, so it never picks up the insecure APK. | **release-without-logging T11** (§7), as far as `combine` downloads by pattern and the workflow has no insecure jobs | §10 |
| T14 | **Scripts:** `emulator-tee-bypass.sh` and the four *Emulator, …* run configurations are deleted; `sign-dev-apk.sh` loses `--emulator` and gains `--insecure`, which selects the insecure build's output folder; for every input whose package ends in `.dev.insecure`, the signer is checked against the list of the package without its final `.insecure` (M13). | **post-build-signing T9**, as far as `sdk-tools.sh` also serves `emulator-tee-bypass.sh` | §11 |
| T15 | **Dependency verification:** `update-verification-metadata.sh` is unchanged. The insecure build declares only `"insecureImplementation"(libs.androidx.compose.ui.tooling)`, the artifact of the existing `devImplementation` line; Gradle's strict verification (dependency-verification M1) fails any insecure task that resolves an artifact without a checksum in the file, so a dependency of its own shows up at its first build. A comment above the `insecureImplementation` line states M15. | — | §12 |
| T16 | **The signer of an insecure developer build is checked against `app/signing-certificates/‹APPLICATION_ID›.dev/`**, the dev build's list, by the signing helper and the sign action; the build needs that folder as the dev build does (`checkDevVariables`). No list folder is read for the insecure app id. | — | §4.4 |
| T17 | **Tests by build type:** shared JVM tests stay in `src/test/`; `src/testDev/` checks the hardware-only `BuildSecurity`, `src/testInsecure/` the insecure one. `BuildConfigTest` reads `BuildConfig.BUILD_TYPE`. | — | §14 |
| T18 | **Two warning texts:** the key-less warning with M22's sentence, for every key-less build that packaged a dev or insecure APK; an insecure warning for an insecure developer build that packaged an APK. | — | §4.5 |

## 1. Overview

```
                    dev, release                                  insecure
 src/main ───────── shared code: TEE gate, notice gate, key stores, Authenticator, UI ─────────
                       │ calls app.keltkey.BuildSecurity                    │
 src/hardwareOnly ── BuildSecurity: INSECURE=false,          src/insecure ── BuildSecurity: INSECURE=true,
                     AAGUID=KeltKey's,                                       AAGUID=0…0,
                     keyLevel: secure hardware or null                       keyLevel: secure hardware or SOFTWARE
                                                              src/insecure/res ── red launcher and chip background
```

The dev and release builds behave as today without the bypass file: the TEE test runs at every start until it has
passed, the TEE gate shows when it fails, and every key outside secure hardware is refused. The insecure build starts
with the red notice; after *Continue* it follows the usual gates (Credential Manager, screen lock, Welcome, setup)
and never the TEE gate. It creates keys in StrongBox, else the TEE, as the other builds do, and accepts a key that
Keystore puts into software. Its passkeys carry the all-zero AAGUID. A software key's attestation fails KeltKey's
existing chain check, so such a passkey answers `none`. A key or a capability in software shows "Software" with a red
icon. The launcher and the in-app KeltKey chip show the logo on a red disc. The insecure build uses exactly the dev
build's dependencies.

**Technology stack.** The existing one, unchanged: Kotlin, Jetpack Compose with Material 3, Android Gradle Plugin
(build types, source sets, the `androidComponents` variant API), the Gradle Kotlin DSL and `buildSrc`, JUnit 4 on the
JVM, POSIX `sh` for the helper, Node.js for the sign action, GitHub Actions. No new dependency.

## 2. Files

| File | Change |
|---|---|
| `app/build.gradle.kts` | The build type, source sets, unit tests, `checkInsecureLogging`, per-variant values, `checkInsecureAssets`, the build warnings, dependency (§4) |
| `buildSrc/src/main/kotlin/app/keltkey/buildlogic/AppIds.kt` | `insecureApplicationId`, `insecureAppName` (§4.3) |
| `app/src/hardwareOnly/java/app/keltkey/BuildSecurity.kt` (**new**) | §3.1 |
| `app/src/insecure/java/app/keltkey/BuildSecurity.kt` (**new**) | §3.2 |
| `app/src/insecure/res/values/colors.xml` (**new**) | The red launcher background (§4.6) |
| `app/src/main/java/app/keltkey/keystore/SecurityLevel.kt` | `SOFTWARE`, `secureHardwareLevel` (§3.3) |
| `app/src/main/java/app/keltkey/keystore/HardwareKeyStore.kt` | `acceptedLevel` replaces `enforceHardware` (§6.1) |
| `app/src/main/java/app/keltkey/totp/TotpKeyStore.kt` | `import` asks `BuildSecurity.keyLevel` (§6.1) |
| `app/src/main/java/app/keltkey/keystore/TeeGateRules.kt`, `TeeGate.kt`, `StrongBoxProbe.kt` | §5 |
| `app/src/main/java/app/keltkey/AppContainer.kt` | `TeeGate` without `Context`; the notice flag (§5.2, §7.2) |
| `app/src/main/java/app/keltkey/provider/KeltKeyCredentialProviderService.kt`, `provider/TeeGateCheck.kt` | Read the gate without the bypass (§5.3) |
| `app/src/main/java/app/keltkey/ui/MainActivity.kt` | No bypass; the notice gate (§5.3, §7.3) |
| `app/src/main/java/app/keltkey/ui/credentials/CredentialHeader.kt` | The KDoc of `KeltKeyIconChip` (§4.6) |
| `app/src/main/java/app/keltkey/ui/onboarding/InfoRules.kt` | `INSECURE_NOTICE`, `Gates.insecureNotice` (§7.1) |
| `app/src/main/java/app/keltkey/ui/onboarding/InsecureNoticeScreen.kt` (**new**) | §7.4 |
| `app/src/main/java/app/keltkey/authenticator/Authenticator.kt`, `webauthn/WebAuthn.kt` | The AAGUID (§6.2) |
| `app/src/main/java/app/keltkey/ui/credentials/PillExplanation.kt`, `CredentialDetailScreen.kt`, `ui/codes/CodeDetailScreen.kt` | The "Software" pill (§8.1) |
| `app/src/main/java/app/keltkey/ui/settings/SettingsScreen.kt`, `ui/settings/CapabilityRows.kt` (**new**) | The capability rows (§8.2) |
| `app/src/main/res/drawable/ic_no_encryption.xml` (**new**) | §8.3 |
| `app/src/main/res/values*/strings.xml` (every catalog folder), `i18n/TRANSLATION_KEYS.md` | §9 |
| `app/src/test/…`, `app/src/testDev/…` (**new**), `app/src/testInsecure/…` (**new**) | §14 |
| `docs/scripts/emulator-tee-bypass.sh`, `.run/Emulator, *.run.xml` (4 files) | **deleted** (M1) |
| `docs/scripts/sign-dev-apk.sh`, `sign-dev-apk-test.sh`, `sdk-tools.sh` | §11 |
| `.github/workflows/build-apk.yml`, `.github/actions/sign/action.yml`, `sign.mjs`, `sign.test.mjs` | §10 (`codeql.yml` unchanged) |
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
 * What this build accepts and claims (insecure-build M1, M4, M11; T1). The dev and release builds compile this file
 * from src/hardwareOnly/; the insecure build compiles its own BuildSecurity from src/insecure/ instead.
 */
object BuildSecurity {
    /** False: the TEE gate applies and the insecure notice never shows. */
    val INSECURE: Boolean = false

    /** KeltKey's AAGUID, the one in FIDO MDS. */
    val AAGUID: UUID = WebAuthn.AAGUID

    /** The level a new key is recorded with, or null: every key outside secure hardware is refused. */
    fun keyLevel(securityLevel: Int, authInSecureHardware: Boolean): SecurityLevel? =
        secureHardwareLevel(securityLevel, authInSecureHardware)
}
```

### 3.2 Insecure (`app/src/insecure/java/app/keltkey/BuildSecurity.kt`)

The same declarations, with `INSECURE = true`, `AAGUID = UUID(0L, 0L)` and:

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

### 3.4 Source sets, and why no extra build check (T1, M26)

In the `android { sourceSets { … } }` block, next to the existing `test` entry:

```kotlin
// insecure-build T1: the hardware-only BuildSecurity for every build but insecure, which has its own in src/insecure/.
for (type in listOf("dev", "release")) {
    getByName(type) { kotlin.directories.add("src/hardwareOnly/java") }
}
```

`src/insecure/java` and `src/insecure/res` are AGP's default source directories of the build type `insecure` and
need no line.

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
    if (applicationIdVariable != null) signingConfig = null      // as dev: a separate step signs it (M13)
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
`dev`. `dependencies` gets, next to the dev line:

```kotlin
// insecure-build M15, T15: the insecure build has no dependency of its own, only artifacts the dev build also
// resolves, so update-verification-metadata.sh does not run it. A dependency of its own needs that script extended first.
"insecureImplementation"(libs.androidx.compose.ui.tooling)
```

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
already fail here. Acceptance criterion 2 checks `assembleInsecure`, `testInsecureUnitTest` and `lintInsecure` each
with `LOGGING=off`, so the wiring is shown for lint's analysis tasks too.

### 4.3 Per-variant values (M24, T5)

In `androidComponents.onVariants`, the branch `variant.buildType == "dev"` becomes `"dev", "insecure"` and the
insecure build takes the dev values with these changes:

| Build kind | App id | `app_name` | Signed by |
|---|---|---|---|
| `KeyLess(khash7)` | `insecureApplicationId(keyLessApplicationId(khash7, pr))` = `localhost.keltkey[.pr‹n›].k‹khash7›.insecure` | `insecureAppName(productName, khash7, pr)` = "Insecure KeltKey ‹khash7›" or "Insecure KeltKey PR #‹n›" | Gradle, default debug key |
| `Developer(id)` | `insecureApplicationId("$id.dev")` = `‹id›.dev.insecure`; `RELEASE_PLACEHOLDER` for an invalid id (`checkDevVariables` fails first) | `insecureAppName(productName, null, null)` = "Insecure KeltKey" | nobody: unsigned; the signing helper or CI's `sign-insecure` signs it with the dev key (M13, M14) |
| `Pending` | `localhost.keltkey.pending.insecure` | as today | — (the build stops after creating the keystore) |

- `buildSrc/…/AppIds.kt` gets two pure functions, tested in `AppIdsTest`:
  `fun insecureApplicationId(devApplicationId: String): String = "$devApplicationId.insecure"` and
  `fun insecureAppName(productName: String, khash7: String?, prNumber: String?): String`, which returns
  "Insecure ‹product›" without a key hash, "Insecure ‹product› PR #‹n›" with a pull request number, and
  "Insecure ‹product› ‹khash7›" otherwise.
- `POLICY_CERTIFICATES` is `""` for every insecure variant (M8, T5): it never reads `certificateLists`, so no folder
  under `app/signing-certificates/` can give it a list. A folder named like an insecure app id therefore has no
  effect on any build, and the certificate-list checks need no rule for it (M9).
- `SIGNING_KEY_ID` is the key hash for a key-less insecure build, as for dev.
- `LOGGING` is `true` (M2).
- File name: `‹app id›-logging.apk`, a developer build `‹app id›-logging-unsigned.apk`, in
  `app/build/outputs/apk/insecure/`. The `-logging` part keeps the helper's and the sign action's name patterns.
- `checkInsecureAssets`, a third `CheckNoPublicSuffixAsset`, checks the insecure APK, and `assembleInsecure` depends
  on it, as `checkDevAssets` for dev.
- The code scans and the lint-vital switch do not apply: the insecure build always logs and is debuggable.

The name begins with "Insecure" because a launcher shortens a long label at its end; "Insecure KeltKey" stays
recognisable as "Insecure Kel…". The name is generated like every `app_name` and is the same in every language, as
"KeltKey Dev" is.

### 4.4 Certificate lists (T16)

- `checkDevVariables` also runs for `preInsecureBuild` (§4.2): an insecure developer build fails, as a dev build
  does, with an invalid `APPLICATION_ID` or without `app/signing-certificates/‹APPLICATION_ID›.dev/`. That folder's
  `certificates.txt` is the list the signing helper (§11) and the sign action (§10) check the insecure build's signer
  against.
- `SigningCertificates.kt`, `AppIds.kt`'s folder and app id rules and `check-signing-proof.py` are unchanged (M9).

### 4.5 The build warnings (M22, T18)

The build service records which APK was packaged, and the dataflow action prints at most one warning, once the build
has succeeded, directly before Gradle's `BUILD SUCCESSFUL` line, at `warn`:

- `KeyLessPackaged` becomes `PackagedApks` with `@Volatile var dev = false` and `@Volatile var insecure = false`;
  `packageDev` sets `dev`, `packageInsecure` sets `insecure`. `KeyLessWarning` becomes `BuildWarning`, its plugin
  `BuildWarningPlugin`; the parameters stay `flag`, `keyLess` and `result`.
- A key-less build that packaged a dev or an insecure APK prints the key-less warning:

  ```
  ==============================================================================
  ==  WARNING: This APK is signed with a debug key of this build environment. ==
  ==  Use it for tests only, never with real accounts. The key can change,    ==
  ==  for example on another computer. Later builds then install as a new     ==
  ==  app, and this one can never be updated again; uninstalling it           ==
  ==  deletes all its passkeys and codes for good.                            ==
  ==============================================================================
  ```

- A developer build (`APPLICATION_ID` set) that packaged an insecure APK prints the insecure warning:

  ```
  ==============================================================================
  ==  WARNING: This is the insecure test build. It accepts keys that the      ==
  ==  phone's hardware does not protect. Use it for tests only, never with    ==
  ==  real accounts.                                                          ==
  ==============================================================================
  ```

- Nothing is printed when no APK of those was packaged (for example `testInsecureUnitTest` or `lintDevDebug` alone),
  when the build failed, for a developer dev build or for a release build. The key-less insecure build gets the
  key-less warning, which already holds M22's sentence; the notice of §7 carries the rest.
- Each line is 78 characters wide, as today. The comment above the classes cites fork-ready-builds M12, T9 and
  insecure-build M22, T18.

### 4.6 The red launcher icon and KeltKey chip (M20, T12)

`app/src/insecure/res/values/colors.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<!-- insecure-build M20, T12: in the insecure build, the launcher icon and the in-app KeltKey chip show KeltKey's
     logo on a red disc. -->
<resources>
    <color name="ic_launcher_background">#C62828</color>
</resources>
```

`mipmap-anydpi/ic_launcher.xml` and `ic_launcher_round.xml` take their background layer from this colour (white in
`main`), and AGP merges a build type's resources over `main`'s, so only the insecure build gets the red layer. The
foreground (the logo) and the monochrome layer are unchanged. `#C62828` is a dark red against which the logo's dark
outline, gold and light blue stay distinct. A launcher that draws themed icons uses the monochrome layer and shows no
red; the name "Insecure KeltKey" tells the builds apart there.

`KeltKeyIconChip` (`ui/credentials/CredentialHeader.kt`) fills its disc with the same colour resource
(passkey-list-polish D8), so in the insecure build a passkey without a stored favicon shows the logo on a red disc in
the passkey list and in its detail header too (M20; favicon-display-name D22 overruled that far). The chip's code is
unchanged; its KDoc ("The KeltKey icon on its white disc") becomes "The KeltKey icon on the launcher icon's
background disc: white, red in the insecure build (insecure-build M20)". In the other builds the chip stays white in
both themes.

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
- The KDoc of `requireSecureLevel` says that it accepts the levels `secureHardwareLevel` maps to secure hardware,
  which `HardwareKeyStore.acceptedLevel` and `TotpKeyStore.import` accept in every build, and that any other level
  throws `SoftwareLevel` before the key is used (tee-hardware-gate T4; insecure-build T2, T8).

### 5.3 Callers

- `MainActivity`: the field `teeBypass` and its KDoc go; `onCreate` sets `teeState = container.teeGate.state()` and
  collects `container.teeGate.states()`.
- `KeltKeyCredentialProviderService.readTeeGate()`: `gate.state().also { if (it == TESTING) gate.startProbe() }`,
  inside the existing `runCatching`.
- `TeeGateCheck.requireTeeGate`: `gate.awaitDecided()`.
- Comments that cite tee-hardware-gate M8, T5 or T6 for the bypass are removed, and comments that name
  `enforceHardware` name `acceptedLevel`; the ones that remain cite decisions and functions that still exist.

## 6. Keys and the AAGUID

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
`TOTP: imported ‹alias› into ‹level›` follows and the level is returned. The StrongBox branch is unchanged. Key
generation, the StrongBox-first order, the self-test of each new key and the use-time prompt are unchanged: a
software key with `setUserAuthenticationRequired(true)` still needs the prompt, which Keystore's software
implementation enforces itself.

### 6.2 The AAGUID, and attestation unchanged (M4, M5, T9)

- `Authenticator.keyedRegistration` builds `AttestedCredentialData(aaguidBytes(BuildSecurity.AAGUID), id, cose)`,
  and `completeRegistration` stores `aaguid = BuildSecurity.AAGUID.toString()`. `WebAuthn` gets
  `fun aaguidBytes(uuid: UUID): ByteArray` (the existing big-endian encoding); `AAGUID_BYTES` becomes
  `aaguidBytes(AAGUID)`. Every passkey of the insecure build, whatever its level, carries the all-zero AAGUID.
- Attestation is unchanged (M5): `AttestationPolicy`, the key challenge, `AndroidKeyAttestation` and the Settings
  switch stay as they are. What follows in the insecure build:
  - A software key with a challenge either fails to generate with attestation (`GENERATION_FAILED`, then retried
    without), returns no chain (`CHAIN_UNAVAILABLE`), or returns a chain whose key description has the security
    level *Software*, which `checkDescription` refuses as `SOFTWARE_ATTESTATION` (on Google Play emulator images the
    chain has level *Software*, fork-ready-builds M21). Each case logs
    `Authenticator: android-key unavailable (‹reason›) for ‹rp›; answering none`, answers `none` and tags the
    passkey `NONE`.
  - A key in StrongBox or the TEE on a working phone attests as in the other builds when a site asks and the setting
    is on: `android-key` with the phone's real chain, the all-zero AAGUID in the authenticator data, and the
    *Attested* pill.

## 7. The notice (M3, M23, M25, T7)

### 7.1 `InfoRules.kt`

- `enum class AppScreen { INSECURE_NOTICE, TEE_GATE, SCREEN_LOCK, NO_CREDENTIAL_MANAGER, WELCOME, SETUP, NOTIFICATIONS, INFO, MAIN }`;
  the KDoc lists it among the gate screens. `isGate(INSECURE_NOTICE)` is true and `backTarget` null by the existing
  rules, so back leaves the app.
- `Gates` gets `val insecureNotice: Boolean` (no default) after `tee`.
- `gateScreen`: first branch `g.insecureNotice -> AppScreen.INSECURE_NOTICE`, then the TEE gate and the rest as
  today. In the insecure build `tee` is always `OPEN`; in the other builds `insecureNotice` is always false.

### 7.2 The flag (`AppContainer`)

```kotlin
/** insecure-build M3, M16, T7: true from process start in the insecure build until Continue; always false elsewhere. */
private val _insecureNotice = MutableStateFlow(BuildSecurity.INSECURE)
val insecureNotice: StateFlow<Boolean> = _insecureNotice.asStateFlow()
fun dismissInsecureNotice() { _insecureNotice.value = false }
```

`AppContainer` lives as long as the process (M16), so a rotation keeps the dismissal and a new process shows the
notice again. Nothing is stored.

### 7.3 `MainActivity`

- `private var insecureNotice by mutableStateOf(false)`; in `onCreate`, before `startScreen` and `handleIncoming`
  read the gates: `insecureNotice = container.insecureNotice.value`, then
  `lifecycleScope.launch { container.insecureNotice.collect { insecureNotice = it } }`. `gates` passes it.
- `INSECURE_NOTICE` is the first branch of `gateScreen`, and `shownScreen` shows the gate screen whenever one
  applies (`InfoRulesTest`, §14.1), so the notice is the shown screen exactly while `insecureNotice` is true.
- The screen switch: `AppScreen.INSECURE_NOTICE -> InsecureNoticeScreen(onContinue = container::dismissInsecureNotice)`.
  The existing `LaunchedEffect(screen)` then moves on to the next gate or the start view.
- `gateName(INSECURE_NOTICE) = "insecure notice"`, so a share or link received while the notice shows is dropped
  with `Receive: dropped (insecure notice)`, like under every gate.
- On *Continue*, an INFO line `InsecureNotice: dismissed for this process`.
- The provider and its activities do not read the flag (M17).

### 7.4 `InsecureNoticeScreen.kt`

- `Scaffold { padding -> … }`, as every other gate screen (for example `TeeGateScreen`), with no top bar. Inside it,
  `Surface(Modifier.fillMaxSize().padding(padding), color = colorScheme.error, contentColor = colorScheme.onError)`:
  the whole screen between the system bars is the theme's error red in light and dark mode; no logo card.
- Behind the status bar and the navigation bar, where the window draws them, the Scaffold's usual background stays,
  so the status-bar icons that `KeltKeyTheme` sets for every screen (status-bar-contrast D1) stay readable and
  neither `KeltKeyTheme` nor the window's bar colours change (M23). On Android 14, where KeltKey's window is not
  edge-to-edge, the bars keep the window's colours, as on every other screen.
- Inside the `Surface`, a `Column` with `verticalScroll`, 20 dp padding and 16 dp spacing:
  - `Icon(painterResource(R.drawable.ic_no_encryption), contentDescription = null, Modifier.size(48.dp))`, tinted
    with the content colour;
  - `Text(insecure_notice_heading, style = headlineSmall)` with `semantics { heading() }`;
  - `Text(insecure_notice, productName)` and `Text(insecure_notice_passkeys, productName)`;
  - `Button(onClick = onContinue, colors = buttonColors(containerColor = onError, contentColor = error))` with
    `insecure_notice_continue`.
- TalkBack reads the heading, the two paragraphs and the button in that order.

## 8. "Software" in the UI (M6, M18, T10)

### 8.1 The level pill

- `PillExplanation` gets two states, twenty-four in all: `SOFTWARE(R.string.security_level_software,
  R.string.explain_software)` after `SECURE_HARDWARE`, and `CODE_SOFTWARE(R.string.security_level_software,
  R.string.explain_code_software)` after `CODE_SECURE_HARDWARE`. `of(SecurityLevel.SOFTWARE)` is `SOFTWARE` and
  `ofCode(SecurityLevel.SOFTWARE)` is `CODE_SOFTWARE`; both stay total and non-null. The class KDoc counts twenty-four
  states and fifteen `CODE_*` states, and its sentence that `SecurityLevel.kt` does not change goes; `of`'s KDoc says
  "Total over the four security levels".
- `CredentialDetailScreen.Pills`: the level `AssistChip` is unchanged (its `onClick` opens
  `PillExplanation.of(e.securityLevel)`, its description is `pill_a11y`) and gets, when
  `e.securityLevel == SecurityLevel.SOFTWARE`, the leading icon
  `Icon(painterResource(R.drawable.ic_no_encryption), contentDescription = null, Modifier.size(AssistChipDefaults.IconSize), tint = MaterialTheme.colorScheme.error)`,
  as the *Attested* pill draws `ic_verified`.
- `CodeDetailScreen`: `Pill` gets `iconTint: Color? = null`, used as `tint = iconTint ?: LocalContentColor.current`.
  The level pill passes, for `CODE_SOFTWARE`, `icon = R.drawable.ic_no_encryption` and
  `iconTint = MaterialTheme.colorScheme.error`; every other pill is unchanged.
- Tapping the pill opens the explanation dialog with the title "Software" and the body `explain_software` or
  `explain_code_software`, as for every other level pill; TalkBack reads "Software. Tap to learn what this means."

### 8.2 *Hardware capabilities* (`ui/settings/CapabilityRows.kt`, new, pure)

```kotlin
/** What a row of Hardware capabilities shows (strongbox-self-test M10; insecure-build M6, T10). */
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
  (M18).

### 8.3 The icon

`app/src/main/res/drawable/ic_no_encryption.xml`: Material Symbols Outlined "no_encryption" (a padlock crossed by a
diagonal bar), weight 400, grade 0, optical size 24, fill 0, as a 24 dp vector with viewport 960 and
`@android:color/white` fill, with the same header comment as the other icons ("Material Symbols Outlined
"no_encryption" by Google (https://fonts.google.com/icons), Apache License 2.0."). It is tinted wherever it is drawn.

## 9. Texts (M7, M25, T11)

### 9.1 English and German (reference)

| Key | English | German (de-DE) |
|---|---|---|
| `insecure_notice_heading` | TEST VERSION without hardware key protection | TESTVERSION ohne Hardware-Schutz der Schlüssel |
| `insecure_notice` | This version of %1$s is for tests only. It also accepts keys that Android keeps in software, outside StrongBox and the TEE, for example on an emulator or on a phone whose TEE does not work. The phone's hardware does not protect such keys: anyone who gains control of the phone may be able to copy them. | Diese Version von %1$s ist nur für Tests gedacht. Sie akzeptiert auch Schlüssel, die Android in Software aufbewahrt, außerhalb der StrongBox und der TEE, zum Beispiel auf einem Emulator oder auf einem Smartphone, dessen TEE nicht funktioniert. Die Hardware des Smartphones schützt solche Schlüssel nicht: Wer die Kontrolle über das Smartphone erlangt, kann sie unter Umständen kopieren. |
| `insecure_notice_passkeys` | Its passkeys have the all-zero AAGUID instead of the one of %1$s, so sites cannot take them for passkeys of %1$s. Use this version only with test accounts, never with real ones. | Ihre Passkeys haben die AAGUID aus lauter Nullen statt der von %1$s, damit Websites sie nicht für Passkeys von %1$s halten. Verwende diese Version nur mit Testkonten, nie mit echten. |
| `insecure_notice_continue` | Continue | Weiter |
| `security_level_software` | Software | Software |
| `explain_software` | This passkey's key is kept in software, outside this phone's StrongBox and TEE, because Android gave this test version no secure hardware for it. The phone's hardware does not protect it: anyone who gains control of the phone may be able to copy it. | Der Schlüssel dieses Passkeys liegt in Software, außerhalb der StrongBox und der TEE dieses Smartphones, weil Android dieser Testversion keine sichere Hardware dafür gegeben hat. Die Hardware des Smartphones schützt ihn nicht: Wer die Kontrolle über das Smartphone erlangt, kann ihn unter Umständen kopieren. |
| `explain_code_software` | This code's key is kept in software, outside this phone's StrongBox and TEE, because Android gave this test version no secure hardware for it. The phone's hardware does not protect it: anyone who gains control of the phone may be able to copy it. | Der Schlüssel dieses Codes liegt in Software, außerhalb der StrongBox und der TEE dieses Smartphones, weil Android dieser Testversion keine sichere Hardware dafür gegeben hat. Die Hardware des Smartphones schützt ihn nicht: Wer die Kontrolle über das Smartphone erlangt, kann ihn unter Umständen kopieren. |

In the heading (M25), "hardware key protection" names what is missing in words a user knows,
where "enforcement" leaves open what is enforced. In `strings.xml`, ASCII apostrophes are escaped as `\'`. `%1$s` is
`product_name` ("KeltKey") in every build. `security_level_software` is translatable, unlike the non-translatable
`security_level_strongbox` and `security_level_tee`, because "Software" is a word; each language uses the word its
Android UI uses for software. The heading keeps the capital letters of "TEST VERSION" (German "TESTVERSION") in every
language that has capital letters. The two explanations follow the pattern of `explain_tee` and `explain_code_tee`
("This passkey's key is kept in …", "This code's key is kept in …") and do not use the term *export*.

### 9.2 Placement and catalog

- A new section `<!-- Insecure build (insecure-build §9) -->` at the end of `strings.xml` with the four
  `insecure_notice*` keys, and a new catalog section `### Insecure build` after `### App checks on use`.
- `security_level_software` after `security_level_unknown_secure` (section *Security levels*);
  `explain_software` after `explain_unknown_secure`; `explain_code_software` after `explain_code_unknown_secure`; in
  `strings.xml`, every catalog folder and the catalog alike.
- Contexts, per the catalog's rules:
  - `insecure_notice_heading`: Heading of the full-screen red notice that the insecure test build of KeltKey shows at
    every start, before any other screen. It warns that this build does not protect keys with the phone's hardware.
    All capitals for "TEST VERSION", as an alarm; the rest in normal case. A heading, short.
  - `insecure_notice`: First paragraph of that notice. Sentence 1: the build is for tests only. Sentence 2: it also
    accepts keys that Android keeps in software, outside StrongBox and the TEE (see Terms: *StrongBox or TEE*), with
    the emulator and a phone with a broken TEE as examples. Sentence 3: the phone's hardware does not protect such
    keys, so whoever controls the phone may copy them. `%1$s` is `product_name`, "KeltKey", never translated.
  - `insecure_notice_passkeys`: Second paragraph. Passkeys of this build have an AAGUID of all zeros instead of
    KeltKey's, so websites do not take them for real KeltKey passkeys; then the instruction to use the build only
    with test accounts, in the folder's form of address. "AAGUID" is a WebAuthn term and stays as it is. `%1$s` as
    above, twice.
  - `insecure_notice_continue`: Button at the end of the notice that closes it until the app is started again. The
    folder's button verb form; the same meaning as `continue_button`.
  - `security_level_software`: Label meaning that a key is kept in software, not in StrongBox or the TEE. Shown on
    the level pill of a passkey or code (tapping it opens `explain_software` or `explain_code_software`) and as the
    state of a row in Settings › *Hardware capabilities*, after a red crossed-out padlock, in the insecure test build
    only. A single word or a short noun, as the language's Android UI names software; sentence case.
  - `explain_software`: Explanation that the passkey's key is kept in software, outside the phone's StrongBox and TEE
    (see Terms: *StrongBox or TEE*), because Android gave the test version no secure hardware for it, and that the
    phone's hardware therefore does not protect it, so whoever controls the phone may copy it. Body of the
    explanation dialog opened by tapping a pill on the passkey detail screen (title: the pill's label). Pill
    "Software", insecure test build only. Same sentence pattern as `explain_tee`.
  - `explain_code_software`: The code twin of `explain_software`, for a TOTP code's key. Body of the explanation
    dialog opened by tapping a pill on the TOTP code management screen. Same sentence pattern as `explain_code_tee`.
- Every catalog folder of `i18n/LANGUAGES.md` gets the seven keys, translated per `keltkey-i18n.md` and its registry
  row, on the model of §9.1's German. No key is removed.

## 10. CI (M10, M14, M27, T13)

`build-apk.yml`:

- `workflow_dispatch.inputs.INSECURE`: `type: boolean`, `default: false`, description "also build the insecure test
  build (accepts software keys; for emulators and broken phones only)". `LOGGING` is unchanged.
- Job `build-insecure`, `if: github.event_name == 'workflow_dispatch' && inputs.INSECURE`, `timeout-minutes: 30`,
  the env and setup steps of `build-nolog` (`APPLICATION_ID: ${{ vars.APPLICATION_ID }}`, checkout without
  credentials, Java 25, Android SDK, platform and build tools, `setup-gradle` with `cache-provider: basic`, *Check
  the configuration*). It references no secret and decodes no keystore, as `build` and `build-nolog`
  (post-build-signing M14). Then `./gradlew --no-daemon assembleInsecure testInsecureUnitTest lintInsecure` with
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
  that `readList` already reads (T16). Every other value is used as today (sign-javascript-action M12).
  `sign.test.mjs` covers `logging`, `nolog` and `insecure`.
- `.github/actions/sign/action.yml`: `VARIANT` is described as "logging, nolog or insecure", and the header names
  both output shapes, `signed/‹APPLICATION_ID›.dev-‹VARIANT›.apk` and, for `insecure`,
  `signed/‹APPLICATION_ID›.dev.insecure-logging.apk`.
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
- The header comment above `build` names `sign`, `sign-nolog` and `sign-insecure` as the only jobs with the four
  `KELTKEY_DEV_*` secrets: "Only the signing jobs sign, sign-nolog and sign-insecure get the four KELTKEY_DEV_*
  secrets (post-build-signing M15; insecure-build M14)." Its other sentences stay; "No build job references a secret
  (post-build-signing M14)" also holds for `build-insecure`.
- The two new jobs get a comment above them, as every job has:
  - above `build-insecure`: "# The insecure test build (insecure-build M2, M10, T13): only on a manual run with
    INSECURE, never on a push or a pull request. No secret, as every build job (post-build-signing M14)."
  - above `sign-insecure`: "# Signs the insecure developer build with the dev key, as sign does (insecure-build M14,
    T13; post-build-signing M15). The list is ‹APPLICATION_ID›.dev/, the package ‹APPLICATION_ID›.dev.insecure
    (insecure-build T16)."
- In the comment above `sign`, "The only jobs with the dev key:" becomes "With sign-nolog and sign-insecure, the only
  jobs with the dev key:". The rest of that comment stays.
- No other job, trigger, condition or step changes, so a push and a pull request run the same jobs and the same
  Gradle tasks as before (M10; the verification script is unchanged, §12).
- `codeql.yml` is unchanged. Its build is `assembleDev`, so CodeQL analyses `src/hardwareOnly/` and not
  `src/insecure/`, whose only code file sets two constants and maps one level.

## 11. Scripts and run configurations (M1, M13, M21, T14)

- Deleted: `docs/scripts/emulator-tee-bypass.sh` and `.run/Emulator, with logging, with bypass file.run.xml`,
  `… with logging, without bypass file …`, `… without logging, with bypass file …`,
  `… without logging, without bypass file …`. The two *Phone, …* configurations stay; no configuration is added
  (M21).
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

## 12. Dependency verification (M15, T15)

- `docs/scripts/update-verification-metadata.sh`, `compare-verification-metadata.sh`, their tests and
  `gradle/verification-metadata.xml` are unchanged. No mode of the script runs an insecure task, so every CI run of
  the job `build`, the write mode `--no-compare` included, keeps its duration (M10).
- The insecure build resolves only what the dev build resolves: its compile and runtime classpaths are `main`'s
  dependencies plus `compose.ui.tooling`, which the dev build also has; its unit tests use the shared
  `testImplementation` dependencies; its lint run uses the same lint and AGP artifacts as `lintDevDebug`. The
  checksums the five existing task sets write therefore cover it.
- Gradle verifies every build strictly (dependency-verification M1), the insecure build included. An artifact without
  a checksum fails the insecure task that resolves it, with Gradle's verification error naming the artifact. That
  failure means the insecure build has gained a dependency of its own, which M15 rules out; the fix is to remove that
  dependency, or, if the maintainer wants it, to extend the script's task sets first in a change of its own. A
  checksum is never added to the file by hand.
- Evidence: on 2026-12-07 `assembleInsecure`, `testInsecureUnitTest` and `lintInsecure` passed strict verification
  offline with the current file in a throwaway copy of `main` in this sandbox. Task 11 repeats this on the
  implemented build with `--refresh-dependencies`, which makes Gradle read every POM, imported BOM and parent POM
  again instead of reusing a warm cache.

## 13. Documentation

- **`TECHNICAL.md` › *Building*:** two shared run configurations (*Phone, with logging*, *Phone, without logging*);
  no bypass file. The command block gets `./gradlew assembleInsecure` (the insecure test build, see *Emulator*) and
  `docs/scripts/sign-dev-apk.sh --insecure`. The sentence "Unit tests and lint run only on the dev build with
  logging" also names the insecure build's `testInsecureUnitTest` and `lintInsecure`.
- **`TECHNICAL.md` › *Getting an APK without building*:** a manual run with *INSECURE* also uploads
  `keltkey-dev-insecure-apk`, signed with the dev key; nothing else does.
- **`TECHNICAL.md` › *Emulator*:** rewritten. The emulator serves UI work and tests with the insecure build. Steps:
  create the AVD; set a screen lock and a fingerprint; build and install the insecure build (key-less:
  `./gradlew assembleInsecure`, then `adb -e install -r app/build/outputs/apk/insecure/‹app id›-logging.apk`, or
  Studio's *Build Variants* `insecure` and *Run ▶*; developer build: `docs/scripts/sign-dev-apk.sh --insecure`
  first, or the CI artifact); dismiss the red notice; turn on "Insecure KeltKey" as a passkey service. A paragraph:
  the dev and Play builds show only the TEE gate on an emulator and have no way around it (insecure-build M1); the
  insecure build accepts the emulator's software keys, shows "Software" for them and uses the all-zero AAGUID, and
  its software passkeys answer `none`, so it cannot check KeltKey's real key protection or attestation, which needs
  a real phone with the dev build (M11). A key-less dev build (`./gradlew assembleDev` without `APPLICATION_ID`)
  still installs on an emulator, but stops at the TEE gate. *Limitations* keeps the emulator facts
  (fork-ready-builds M21) and says that the insecure build accepts what the dev build refuses. The paragraph on the
  key-less warning gives its new second sentence and the insecure warning of §4.5.
- **`TECHNICAL.md` › *Dev and release builds*:** five builds; the insecure build's app id, name, red launcher icon
  and red KeltKey chip,
  signing (M13, M14), stub and logging rule; the table gets the row
  `| Insecure (test) | assembleInsecure | yes, always | true | no | on demand: the job build-insecure (unit tests, lint) and sign-insecure |`;
  the paragraph *Tests and lint* names `testInsecureUnitTest` and `lintInsecure`; *Installing over each other* says
  that the insecure build never installs over another build. CI: `build-apk.yml` has eight jobs, the new
  `build-insecure` and `sign-insecure` for the input *INSECURE*; `combine` downloads the two dev APKs by name;
  *Code scanning* says that CodeQL
  compiles only `src/hardwareOnly/`, not `src/insecure/`. *Local*: `--insecure`, no `--emulator`.
  In the **CI** bullet, the sentence on the secrets becomes: "Only the signing jobs `sign`, `sign-nolog` and
  `sign-insecure` reference the secrets; the build jobs, `build-insecure` included, reference none, so Gradle never
  runs where the dev key is (post-build-signing M14, M15; insecure-build M14)." The rest of the bullet stays, apart
  from the job count and job list above.
- **`TECHNICAL.md` › *Dependency verification*:** the insecure build has no dependency of its own and is in no task
  set of the script, in any mode; it is verified against the checksums the existing task sets write, like every
  build. A dependency of its own would need the script's task sets extended first (insecure-build M15, §12).
- **`TECHNICAL.md` › *Security model*:** the first bullet's "Keys in software are refused." holds for every build but
  the insecure test build. The TEE-gate bullet loses the bypass file: every build except the insecure test build runs
  the test and shows the gate, with no way around it. A new bullet: the insecure build, its source set, its notice,
  its acceptance of software keys, the all-zero AAGUID for every passkey, that its software keys never get an
  `android-key` attestation because KeltKey refuses a *Software* chain, its own app id and the stub. The AAGUID
  bullet adds that the insecure build uses `00000000-0000-0000-0000-000000000000`.
- **`TECHNICAL.md` › *Developer and signed builds*:** the build-kinds list says that the insecure build has the
  same kinds with `.insecure` appended to the app id and "Insecure " before the name, and never compiles a list. The
  table gets three rows after the dev rows:
  - local, no `APPLICATION_ID`, `assembleInsecure` | default debug key, by Gradle | `localhost.keltkey.k‹khash7›.insecure` | Insecure KeltKey ‹khash7› | stub | yes;
  - `APPLICATION_ID` set, `assembleInsecure`: Gradle's output (local; CI's `build-insecure`) | none: `…-unsigned.apk`, not installable | `‹APPLICATION_ID›.dev.insecure` | Insecure KeltKey | — | yes: the insecure warning (§4.5);
  - the same, signed by `docs/scripts/sign-dev-apk.sh --insecure` or CI's `sign-insecure` with a key on `‹APPLICATION_ID›.dev/certificates.txt` | that key | `‹APPLICATION_ID›.dev.insecure` | Insecure KeltKey | stub | yes: the insecure warning (§4.5), at its Gradle build.

  The *Certificate lists* bullet says that the insecure build never reads a list folder, so a folder for its app id
  has no effect.

  In the **CI** bullet, the sentence on the signing jobs becomes: "The signing job `sign`, `sign-nolog` for the build
  without logging, and `sign-insecure` for the insecure build on a manual run with *INSECURE*, then signs the
  developer build with the action `.github/actions/sign` and checks it: the APK's package is `‹APPLICATION_ID›.dev`
  (`‹APPLICATION_ID›.dev.insecure` for `sign-insecure`); the keystore's certificate is on
  `app/signing-certificates/‹APPLICATION_ID›.dev/certificates.txt` before anything is signed; …". The list stays
  `‹APPLICATION_ID›.dev/` for all three jobs (T16). The rest of the bullet stays.
- **`TECHNICAL.md` › *Testing*:** `./gradlew testDevDebugUnitTest` runs the shared tests and `src/testDev/`;
  `./gradlew testInsecureUnitTest` runs the shared tests and `src/testInsecure/`.
- **`TECHNICAL.md` › *Behaviour reference* and *Screen graphs*:** the "Software" row, the "Software" pill with its
  explanation, and the insecure notice before the TEE gate. In the start graph, the edge
  `open["KeltKey opens"] --> tee{"TEE test passed or bypass file?"}` becomes these four lines, and the TEE node's
  other edges stay as they are:

  ```
  open["KeltKey opens"] --> insecure{"Insecure build, notice not dismissed?"}
  insecure -->|"yes"| notice["Insecure notice"]
  insecure -->|"no"| tee{"Insecure build or TEE test passed?"}
  notice -->|"Continue"| tee
  ```
- **`TECHNICAL.md` › *Specs*:** `| — | The insecure test build | `insecure-build` |`.
- **`TECHNICAL.md` › *Third-party components*:** `ic_no_encryption.xml` joins the Material Symbols list.
- **`FORKING.md`:**
  - The paragraph after the introduction (line 5): to try KeltKey on an emulator, build the key-less insecure build
    (`./gradlew assembleInsecure` without configuration; see [Emulator](TECHNICAL.md#emulator)); a key-less dev
    build installs there too, but stops at the TEE gate. Key-less builds need none of the steps below.
  - The builds table gets the three rows of *Developer and signed builds* above.
  - The run-configuration sentence names only the *Phone, …* configurations; the signing paragraph names
    `docs/scripts/sign-dev-apk.sh --insecure` for the developer insecure build.
  - The key-less-warning bullet gives the new second sentence, names `packageDev` and `packageInsecure`, and
    mentions the insecure warning of a developer insecure build.
  - The *Secrets* bullet and the paragraph after it name `sign`, `sign-nolog` and `sign-insecure` as the signing
    jobs: "Only the signing jobs `sign`, `sign-nolog` and `sign-insecure` get them; the build jobs, and so Gradle,
    never do." and "Until the four secrets are set, the signing jobs `sign` and `sign-nolog` fail on pushes and
    manual runs, and `sign-insecure` on manual runs with *INSECURE*, with "Missing repository secrets: ‹names›. See
    FORKING.md."; on pull requests they skip signing with a notice." (`sign-insecure` never runs on a pull request.)
- **`.kiro/steering/keltkey-build-env.md`:** the gate adds `./gradlew --no-daemon assembleInsecure
  testInsecureUnitTest lintInsecure`; `LOGGING=off` fails the insecure build.
- **`TESTS.md`:**
  - The intro's "Automated tests are JVM unit tests only (`./gradlew testDevDebugUnitTest`)" names
    `testInsecureUnitTest` as well.
  - The summary sentence about the bypass file becomes: "Since insecure-build (M1) the bypass file no longer exists:
    on an emulator the dev and Play builds show only the TEE gate. Emulator checks past the start use the insecure
    build; a check of the dev, key-less or Play build past the start runs on a phone, and a check that needs a
    refused software key or a closed gate past the start is retired."
  - The not-run checks 7 and 360 take the existing withdrawn form, which replaces their text and marker as for
    checks 11 and 19:
    - "7. *Withdrawn by insecure-build: on an emulator the dev build shows the TEE gate (checks 299, 410), and the
      insecure build records the emulator's keys as software (checks 406, 408).*"
    - "360. *Withdrawn by insecure-build: the Emulator run configurations were removed.*"
  - Every other check whose procedure goes past the start on an emulator keeps its text and result and gets a note
    (keltkey-specs, *Device tests of earlier specs are historical records*):

    | Check | Outcome | Note |
    |---|---|---|
    | 281, 282, 284, 288, 291, 292 (✅) | reworked: re-run on a phone | *(Since insecure-build, a key-less dev build shows only the TEE gate on an emulator; a re-run uses a phone.)* |
    | 285 (✅), 287 (⬜) | reworked: on a phone with Android 14 or 15 | *(Since insecure-build, the dev and Play builds show only the TEE gate on an emulator; this check runs on a phone with Android 14 or 15.)* |
    | 290 (✅) | reworked: the phone part stands | *(Since insecure-build, the emulator part cannot be re-run: the dev build shows only the TEE gate there.)* |
    | 293, 294, 295, 297 (✅) | reworked: re-run on a phone | *(Since insecure-build, the dev and Play builds show only the TEE gate on an emulator; a re-run uses a phone.)* |
    | 296 (✅) | reworked: re-run on a phone | *(Since insecure-build, the dev builds show only the TEE gate on an emulator; a re-run uses a phone, where the code and the passkey are created in secure hardware as with D.)* |
    | 289 (✅) | retired | *(Retired by insecure-build: on an emulator the dev build no longer gets past the TEE gate, and a phone gives no software keys; the refusal is covered by the unit tests of the dev build's `BuildSecurity`.)* |
    | 299 (✅) | stands | *(Since insecure-build there is no bypass file; check 410 shows that a file of its former name changes nothing.)* |
    | 300, 301 (✅) | retired | *(Retired by insecure-build: the bypass file was removed; the refusal of 301 is that of 289.)* |
    | 302 (✅) | retired | *(Retired by insecure-build: without the bypass file, Welcome cannot be accepted on an emulator, so KeltKey offers no create entry there, and a phone's working TEE never closes the gate; the provider's rule is covered by `CreateOfferTest`.)* |
    | 361 (⬜) | reworked: on a phone | *(Since insecure-build, a stub build shows only the TEE gate on an emulator; this check runs on a phone.)* |

    Checks 281–292 ran before the TEE gate existed; their notes concern a re-run. The summary's not-run list drops
    the withdrawn 7 and 360 and keeps 287 and 361 with their new place.
  - Checks 404–413 in their short form, each ⬜ *Not run yet*, and the summary names them as not run. Check 410's
    short form says "a file of the former bypass file's name" and does not spell the name.

## 14. Testing

### 14.1 Unit tests

Shared (`src/test/`, run on `dev` and `insecure`):

- **`SecurityLevelTest` (new):** `secureHardwareLevel` for StrongBox, TEE, unknown-secure, software (0) and unknown
  (−2), each with authentication in secure hardware or not.
- **`TeeGateRulesTest`:** `insecure` replaces `bypass`: `OPEN` whenever `insecure`; otherwise as today.
- **`InfoRulesTest`:** `allGates` also varies `insecureNotice`; with it true, `gateScreen`, `startScreen` and
  `shownScreen` are `INSECURE_NOTICE` for every other input; the existing expectations hold with it false.
- **`PillExplanationTest`:** `of(SOFTWARE)` is `SOFTWARE` and `ofCode(SOFTWARE)` is `CODE_SOFTWARE`, both with the
  title `security_level_software` and their own body; the other levels map as today; the number of states is
  twenty-four.
- **`CapabilityRowsTest` (new):** `capabilityShown` for every state, `inSoftware` and `probeRunning`.
- **`AppIdsTest`:** `insecureApplicationId` and `insecureAppName` for the three build kinds.
- **`BuildConfigTest`:** with `BuildConfig.BUILD_TYPE == "insecure"`, `POLICY_CERTIFICATES` is `""`; the other tests
  hold in both builds.
- **`AuthenticatorDataTest`:** `aaguidBytes(UUID(0, 0))` is sixteen zero bytes; `AAGUID_BYTES` unchanged.
- **`TranslationCatalogTest`:** unchanged; it covers the seven new keys in every catalog folder.

Per build type:

- **`src/testDev/java/app/keltkey/BuildSecurityTest.kt`:** `INSECURE` false, `AAGUID` equals `WebAuthn.AAGUID`,
  `keyLevel` returns null for software, for unknown and for every level without authentication in secure hardware,
  and the hardware levels otherwise.
- **`src/testInsecure/java/app/keltkey/BuildSecurityTest.kt`:** `INSECURE` true, `AAGUID` is
  `00000000-0000-0000-0000-000000000000`, `keyLevel` returns `SOFTWARE` for every input that `secureHardwareLevel`
  maps to null and the hardware level otherwise.
- **Script and action tests:** `sign-dev-apk-test.sh` (§11), `sign.test.mjs` (§10).

The key stores, the probe, the attestation of a software key, the screens, the build warnings and the provider use
Android APIs or Gradle's build flow and are covered by the build gate and the emulator and phone checks of
`device-test.md` (there is no instrumented-test setup).

### 14.2 Build gate (sandbox)

With the environment of `keltkey-build-env.md`, `APPLICATION_ID` unset:

```sh
./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug
LOGGING=off ./gradlew --no-daemon assembleDev
./gradlew --no-daemon assembleInsecure testInsecureUnitTest lintInsecure   # ends with the key-less warning of §4.5
LOGGING=off ./gradlew --no-daemon assembleInsecure     # must fail with the message of §4.2
LOGGING=off ./gradlew --no-daemon testInsecureUnitTest # the same
LOGGING=off ./gradlew --no-daemon lintInsecure         # the same
```

Then `aapt2 dump badging` of the insecure APK (package, label, `application-debuggable`), `aapt2 dump resources` of
the insecure and the dev APK (`ic_launcher_background`, acceptance criterion 3), the grep of acceptance
criterion 6 (outside `.kiro/specs/` no `bypass_tee_gate` and no `emulator-tee-bypass`; outside `.kiro/specs/` and
`TESTS.md` no "bypass file"; outside `.kiro/specs/`, `--emulator` only in the case of `docs/scripts/sign-dev-apk-test.sh`
that checks it is a usage error), and the script tests (`docs/scripts/sign-dev-apk-test.sh`,
`node --test .github/actions/sign/sign.test.mjs`). Lint must report no new error.

### 14.3 Device checks

Checks 404–411 on emulators and 412–413 on the maintainer's phone, in [device-test.md](device-test.md). They are
recorded as not run; the pull request lists them for the maintainer.

## 15. Error handling

| Operation | Failure | Recoverable? | Caller receives | Log |
|---|---|---|---|---|
| Any insecure task with `LOGGING=off` | `checkInsecureLogging` | yes: unset `LOGGING` | build fails with the message of §4.2 | Gradle error |
| Insecure developer build | invalid `APPLICATION_ID`, or no `‹id›.dev/` | yes: fix the variable or add the folder | build fails with `checkDevVariables`' message | Gradle error |
| `acceptedLevel` / `import` | `keyLevel` returns null (dev, release) | per request | `SoftwareKeyRefused` / `TotpKeyException(SOFTWARE)`, as today | ERROR, as today |
| `acceptedLevel` / `import` | `keyLevel` returns `SOFTWARE` (insecure) | — (accepted) | the key and its level | WARN `… accepting a key outside secure hardware …; insecure build` |
| `acceptedLevel` / `import` | `KeyInfo` cannot be read | per request | `KeyGenerationFailed` / `IMPORT_FAILED`, as today | as today |
| Attestation of a software key (insecure) | no chain, generation with attestation fails, or a *Software* chain | — (answered `none`) | the registration with `none`, tag `NONE` | WARN `Authenticator: android-key unavailable (‹reason›) for ‹rp›; answering none`, as today |
| TEE phase (insecure) | a kind fails | yes: next process | `teeFailed` is set and the gate stays open; a kind whose test key was in software joins `softwareKinds` | INFO probe line; WARN `TeeGate: the TEE test failed for ‹kind›; the insecure build tests on` |
| Notice | none: dismissal is an in-memory write | — | — | INFO `InsecureNotice: dismissed for this process` |
| Share or link under the notice | dropped | yes: share again after *Continue* | nothing read | INFO `Receive: dropped (insecure notice)` |
| `sign-dev-apk.sh --emulator`, or `--insecure` with APK arguments | usage | yes | usage, exit 2 | — |
| `sign-dev-apk.sh --insecure` | no insecure APK, or the signer is not on `‹id›.dev/certificates.txt` | yes | exit 1, the signed file deleted, as for dev | the helper's messages |
| `sign-insecure` | the same checks as `sign` | yes | job fails, nothing uploaded | `::error::` lines, as for `sign` |
| Any insecure task | an artifact without a checksum in `gradle/verification-metadata.xml` | yes: remove the dependency of its own (M15) | build fails with Gradle's verification error | Gradle error naming the artifact |

## 16. Invariants and who enforces them

- **No build but `insecure` accepts a key outside secure hardware.** The build enforces it: only `src/insecure/`
  maps such a key to `SOFTWARE` (T1, §3.4), and the dev unit test checks the dev copy. The build owns it because it
  is a property of the binary, not of any input at run time.
- **No build but `insecure` gets past a failed TEE test.** `teeGateState` (pure, tested) with
  `BuildSecurity.INSECURE`, a value fixed per build; no file, setting or intent changes it (M1).
- **The insecure build never claims KeltKey's AAGUID.** `Authenticator` reads `BuildSecurity.AAGUID`, which the
  insecure unit test checks.
- **A software key never gets an `android-key` attestation.** `AndroidKeyAttestation.checkDescription` refuses a
  chain whose key description is not at the TEE or StrongBox level, in every build; its existing tests cover it.
- **The insecure build never shows a certificate list.** The build script compiles an empty `POLICY_CERTIFICATES`
  into every insecure variant, whatever folders exist (M8, T5); `BuildConfigTest` checks it.
- **The insecure build never installs over another build.** For one `APPLICATION_ID` ‹X›, its id `‹X›.dev.insecure`
  differs from the dev id `‹X›.dev` and the release id `‹X›`, and a key-less insecure id differs from the key-less
  dev id of the same key by its suffix `.insecure`. `insecureApplicationId` alone builds these ids (`AppIdsTest`).
- **No insecure build without logging.** `checkInsecureLogging` (§4.2).
- **The insecure build has no dependency of its own (M15).** Gradle's strict dependency verification enforces it at
  every insecure build, because the script that writes checksums never runs the insecure build (§12); review keeps
  `insecure*` dependency lines limited to artifacts the dev build declares.

## 17. Edge cases

- **The insecure build on a working phone.** Keys go to StrongBox or the TEE and show those levels; the TEE test
  passes and is stored; the notice still shows at every start; passkeys still have the all-zero AAGUID. A site that
  asks for attestation gets `android-key` with the phone's real chain, as from the dev build, and the passkey shows
  the *Attested* pill.
- **The insecure build and the dev build on one phone.** Two apps with separate data; both can be turned on as
  passkey services, and the sheet names them "KeltKey Dev" and "Insecure KeltKey". The launcher shows the insecure
  build's logo on a red disc.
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
- **Dark-mode switch on the notice.** The activity is recreated, the flag in `AppContainer` keeps the notice, and it
  is drawn in the new scheme's error red; the system bars follow the theme as on every screen (M23).
- **The provider starts the process.** The insecure build's provider works at once (M17); the next opening of the
  app shows the notice, because the process has not dismissed it.
- **Themed launcher icons.** The launcher draws the monochrome layer in system colours, without the red; the name
  "Insecure KeltKey" remains.
- **An existing `bypass_tee_gate` file on a device.** Nothing reads it any more; uninstalling the app or *Clear
  storage* removes it with the directory.
- **Self-test fault switch.** `BuildConfig.DEBUG` is true in the insecure build, so the switch of strongbox-self-test
  T16 works there too.
