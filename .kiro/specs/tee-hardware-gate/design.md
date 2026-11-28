# KeltKey — Design: TEE hardware gate

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [i18n rules](../../steering/keltkey-i18n.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [strongbox-self-test design](../strongbox-self-test/design.md) · [setup-settings-info-tabs design](../setup-settings-info-tabs/design.md) · [welcome-gate-info-page design](../welcome-gate-info-page/design.md) · [fork-ready-builds design](../fork-ready-builds/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M11**, its technical decisions **T1–T11**. Decisions of
earlier specs are always qualified with their spec folder name.

## 0. Decision log (authority)

### Maintainer decisions

| # | Decision | Overrules |
|---|---|---|
| M1 | **The startup probe also tests the TEE**, for all four key kinds (passkey, HMAC-SHA1, HMAC-SHA256, HMAC-SHA512), with keys that need no user authentication, like the StrongBox probe. All four must work in the TEE; otherwise the phone counts as broken. | **strongbox-self-test M7** and **T6**, as far as the probe tests StrongBox only |
| M2 | **A TEE success is persisted per phone** and behaves like a StrongBox success: it stays across OS changes. StrongBox success and failure are persisted as today. A TEE failure, transient or final, is never persisted. | — |
| M3 | **The first failed TEE test leads directly to the gate.** The next app start tests again automatically. The gate has no *Test again* button. | — |
| M4 | **The gate is the first screen**, before any other screen, the Welcome page included. | **setup-settings-info-tabs M2**, as far as the blocking screen without a Credential Manager comes first; **welcome-gate-info-page M12**, as far as that screen is shown instead of anything else; **strongbox-self-test M9**, as far as a new single code does not wait for the probe (it waits for the probe's TEE test, never for its StrongBox test) |
| M5 | **While the gate is closed, the passkey provider refuses requests**, sign-in included. | **welcome-gate-info-page M5** and **T5**, as far as sign-in is never gated; **strongbox-self-test M9**, as far as a new passkey does not wait for the probe (it waits for the probe's TEE test, never for its StrongBox test) |
| M6 | **The gate page does not link to Info.** | — |
| M7 | **Software keys are not accepted**, in any build and with any flag. fork-ready-builds M17 stays valid; there is no new security level. | — |
| M8 | **Bypass: a flag file in the app's external files directory** (`/sdcard/Android/data/‹package›/files/`), checked at every app start. If it exists, the gate is skipped and the provider works as today. Nothing is remembered: no file, no skip. The bypass is not tied to `BuildConfig.DEBUG`; the gate's trigger is TEE unavailability. | — |
| M9 | **The manifest requires `android.hardware.hardware_keystore`**: `<uses-feature android:name="android.hardware.hardware_keystore" android:required="true" />` (a Keystore backed by an isolated execution environment, i.e. a TEE; StrongBox is the separate `android.hardware.strongbox_keystore`). Google Play then hides some phones that launched before Android 12 and were upgraded to Android 14; that is accepted. minSdk 34 is already in `app/build.gradle.kts` and merged into the manifest. Android does not enforce `uses-feature` at a sideload install, so the gate is still needed. | — |
| M10 | **Emulator checks need the bypass file from now on**, check 289 (software keys are refused) included. `TECHNICAL.md`'s *Emulator* section explains it. | — |
| M11 | **The bypass file works in every build**: the dev build with logging, the dev build without logging, and the Play builds with and without logging. | — |

### Technical decisions

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **The gate's rules are pure Kotlin in `keystore/TeeGateRules.kt`:** `TeeGateState` (`OPEN`, `TESTING`, `CLOSED`), `teeGateState(bypass, passed, failed)` and `teeKindsToTest(passed)`. No `android.*` import; JVM-tested. | — | §3 |
| T2 | **A TEE success is stored as `tee_passed_<KIND>` = `true`** in the SharedPreferences file `hardware_capabilities` (excluded from backup and device transfer by `data_extraction_rules.xml`), written with `commit()`. The OS-change rule and *Retest* do not touch these keys. There is no key for a failure. | — | §5 |
| T3 | **One probe run tests the TEE first, then StrongBox.** After `TotpKeyCleanup.done`, the TEE phase tests the kinds without a stored success in `KeyKind` order and stops at the first failure, which sets the in-memory `teeFailed` for the rest of the process. Then the StrongBox phase runs unchanged, whatever the TEE result. The probe stays `StrongBoxProbe`, started once per process. | — | §4 |
| T4 | **A TEE test passes when the key's `KeyInfo.securityLevel` is `TRUSTED_ENVIRONMENT`, `UNKNOWN_SECURE` or `STRONGBOX` and the key works** (the EC signature verifies in software; the HMAC equals the software HMAC). These are the levels `HardwareKeyStore.enforceHardware` and `TotpKeyStore.import` accept. Any exception, a software level or a mismatch is a failure; transient and final count alike. Aliases start with `kt_probe_tee_`. | — | §4 |
| T5 | **The bypass file is `bypass_tee_gate`** in `Context.getExternalFilesDir(null)`, and only `File.exists()` is checked. The app never opens, reads, writes or creates it. | — | §6 |
| T6 | **The bypass is read without caching:** in every `MainActivity.onCreate`, in every get query, in every create query for a well-formed passkey request, and at the start of every provider selection activity. Any failure to read it counts as "no file". | — | §6 |
| T7 | **`keystore/TeeGate.kt` joins the rules, the stored successes, the probe's `teeFailed` and the bypass file** into the gate state for the UI and the provider. It is a lazy singleton of `AppContainer`. | — | §3 |
| T8 | **`AppScreen.TEE_GATE` is the first gate of `gateScreen`**, shown while the state is `TESTING` or `CLOSED`. The new `TeeGateScreen` shows a progress line while `TESTING` and the red card while `CLOSED`. `Gates` gets the field `tee: TeeGateState`. | **setup-settings-info-tabs T2**, as far as `Gates` has the four fields `deviceSecure, accepted, provider, setupDone` | §7 |
| T9 | **The provider:** a query answers nothing while the state is `CLOSED`. While it is `TESTING`, the query starts the probe and answers as today. Each selection activity waits for a decided state before it reads the request, and throws `AuthenticatorException(Reason.TeeUnavailable)` when the state is `CLOSED`. | **totp-codes T10** and **strongbox-self-test T6**, as far as only `MainActivity.onCreate` starts the cleanup and the probe (a provider request starts them too, through `TeeGate.startProbe`); **welcome-gate-info-page T2**, as far as `createOffer` has three inputs | §8 |
| T10 | **New strings** `tee_gate_testing`, `tee_gate_heading`, `tee_gate`, `tee_gate_hint` (section *TEE gate*) and `error_tee_unavailable` (section *Provider errors*). | — | §10 |
| T11 | **Emulator checks 299–302 run in a throwaway GitHub Actions workflow on the scratch branch `scratch/tee-gate-emulator-checks`**, on Google Play x86_64 images of API 34 and API 37, with D (`LOGGING=on assembleDev`) and N (`LOGGING=off assembleDev`) built with the dev keystore, as in release-without-logging T10. The branch is left on origin for the maintainer to delete. | — | §13 |

## 1. Overview

```
             MainActivity.onCreate ──► TotpKeyCleanup.start ──► StrongBoxProbe.start (once per process)
                                                                    │ run(): cleanup.done
                                                                    │   1. TEE phase   ──► capabilities.recordTeePassed(kind)
                                                                    │                   └► teeFailed = true (first failure; run's TEE phase ends)
                                                                    │   2. StrongBox phase (unchanged)
                                                                    ▼
 bypass_tee_gate exists? ──► TeeGate.state(bypass) = teeGateState(bypass, capabilities.teePassed, probe.teeFailed)
                                 │                                       │
                     MainActivity: Gates.tee ──► gateScreen():   Provider: query (CLOSED → nothing),
                     TEE_GATE first while TESTING/CLOSED         selection activities (await decided; CLOSED → TeeUnavailable)
```

On a phone whose TEE works, the first start after installation, or after the update to this version, shows the gate
screen with a progress line while the four TEE tests run (a few key operations). Then the gate opens for good and the
next gate (Credential Manager, screen lock, Welcome, setup) or the start view follows. On a phone whose TEE fails, or
on an emulator, the gate's red card replaces the progress line as soon as one TEE test fails, and it stays until the
process ends. With the bypass file the gate state is `OPEN` from the start, and the app behaves as today, refusing
software keys at creation.

## 2. Files

| File | Change |
|---|---|
| `app/src/main/java/app/keltkey/keystore/TeeGateRules.kt` (**new**) | `TeeGateState`, `teeGateState`, `teeKindsToTest` (§3) |
| `app/src/main/java/app/keltkey/keystore/TeeGate.kt` (**new**) | `TeeGate`: bypass file, state, flow, `awaitDecided` (§3, §6) |
| `app/src/main/java/app/keltkey/keystore/HardwareCapabilities.kt` | `teePassed` flow, `recordTeePassed`, reading `tee_passed_<KIND>` (§5) |
| `app/src/main/java/app/keltkey/keystore/StrongBoxProbe.kt` | TEE phase before the StrongBox phase, `teeFailed` flow, `probe(kind, strongBox)` (§4) |
| `app/src/main/java/app/keltkey/AppContainer.kt` | `val teeGate: TeeGate by lazy { … }` (§3) |
| `app/src/main/java/app/keltkey/totp/TotpKeyCleanup.kt` | KDoc only: also started by `TeeGate.startProbe` (provider queries and selection activities, §8) |
| `app/src/main/java/app/keltkey/ui/onboarding/InfoRules.kt` | `AppScreen.TEE_GATE` first; `Gates.tee`; `gateScreen` (§7.1) |
| `app/src/main/java/app/keltkey/ui/onboarding/TeeGateScreen.kt` (**new**) | The gate screen (§7.3) |
| `app/src/main/java/app/keltkey/ui/MainActivity.kt` | `teeState`, bypass read, flow collection, `TEE_GATE` branch, `mayReceive` reason (§7.2) |
| `app/src/main/java/app/keltkey/provider/KeltKeyCredentialProviderService.kt` | Both queries read the gate (§8.1) |
| `app/src/main/java/app/keltkey/provider/CreateOffer.kt` | `CreateOffer.TEE_GATE_CLOSED`; `createOffer(…, teeGateClosed, …)` (§8.1) |
| `app/src/main/java/app/keltkey/provider/TeeGateCheck.kt` (**new**) | `requireTeeGate` (§8.2) |
| `app/src/main/java/app/keltkey/provider/CreatePasskeyActivity.kt`, `GetPasskeyActivity.kt` | `requireTeeGate` as the first step (§8.2) |
| `app/src/main/java/app/keltkey/authenticator/AuthenticatorException.kt` | `Reason.TeeUnavailable` (§8.3) |
| `app/src/main/java/app/keltkey/provider/ProviderErrors.kt` | Mapping of `TeeUnavailable` (§8.3) |
| `app/src/main/AndroidManifest.xml` | `uses-feature` `android.hardware.hardware_keystore` (§9) |
| `app/src/main/res/values*/strings.xml` (35 folders) | New keys of §10 |
| `i18n/TRANSLATION_KEYS.md` | New rows and section of §10 |
| `app/src/test/java/app/keltkey/keystore/TeeGateRulesTest.kt` (**new**), `ui/onboarding/InfoRulesTest.kt`, `provider/CreateOfferTest.kt`, `provider/ProviderErrorsTest.kt` | §13.1 |
| `TECHNICAL.md`, `README.md`, `TESTS.md` | §12 |

`HardwareKeyStore.kt`, `TotpKeyStore.kt`, `Authenticator.kt`, `TotpImporter.kt` and the debug fault switch
`fault_strongbox_selftest` stay unchanged (M7).

## 3. Gate state

### 3.1 Rules (`TeeGateRules.kt`, pure)

```kotlin
package app.keltkey.keystore

/** The TEE gate (tee-hardware-gate M3, M4, M8, T1). */
enum class TeeGateState { OPEN, TESTING, CLOSED }

/** OPEN with the bypass file or once all four kinds passed in the TEE; CLOSED after a failure in this process; else TESTING. */
fun teeGateState(bypass: Boolean, passed: Set<KeyKind>, failed: Boolean): TeeGateState = when {
    bypass -> TeeGateState.OPEN
    passed.containsAll(KeyKind.entries) -> TeeGateState.OPEN
    failed -> TeeGateState.CLOSED
    else -> TeeGateState.TESTING
}

/** The kinds a TEE phase tests, in KeyKind order: every kind without a stored success (M2, T3). */
fun teeKindsToTest(passed: Set<KeyKind>): List<KeyKind> = KeyKind.entries.filter { it !in passed }
```

A stored success wins over `failed`. Both can never be true together, because a TEE phase stops at its first failure
and tests only kinds without a success. The rule still has one defined answer for every input.

### 3.2 `TeeGate` (`TeeGate.kt`)

```kotlin
class TeeGate(
    private val context: Context,
    private val capabilities: HardwareCapabilities,
    private val probe: StrongBoxProbe,
    private val cleanup: TotpKeyCleanup,
) {
    /** T5, T6: whether `bypass_tee_gate` exists in the external files directory. Never throws. */
    fun bypassed(): Boolean

    /** The current state for [bypass]. */
    fun state(bypass: Boolean): TeeGateState =
        teeGateState(bypass, capabilities.teePassed.value, probe.teeFailed.value)

    /** The state for [bypass] as it changes: flowOf(OPEN) with the bypass, else combine(teePassed, teeFailed), distinctUntilChanged. */
    fun states(bypass: Boolean): Flow<TeeGateState>

    /**
     * For the provider (T9): the current state unless it is TESTING; then starts the cleanup and the probe (both
     * idempotent per process) and suspends until the state is OPEN or CLOSED.
     */
    suspend fun awaitDecided(bypass: Boolean): TeeGateState

    /** Starts the cleanup and then the probe; both are idempotent per process. */
    fun startProbe()
}
```

`AppContainer` adds `val teeGate: TeeGate by lazy { TeeGate(appContext, hardwareCapabilities, strongBoxProbe,
totpKeyCleanup) }`.

**Who enforces what.**

- *No screen but the gate while the gate is not open.* `gateScreen` enforces this (pure, §7.1), and `shownScreen`
  applies it at every recomposition. It is the single place that already orders all gates.
- *No passkey is created or used while the gate is not open.* The two selection activities enforce this (§8.2). They
  are the only callers of `Authenticator`. The queries only keep KeltKey out of the system sheet. They are not the
  barrier, because a query cannot wait for the probe.
- *No TOTP code is added while the gate is not open.* The main activity's gate enforces this: every add path (camera,
  text, picture, share, link) runs from `MainActivity` screens, and `mayReceive` drops shares and links while any
  gate applies.
- *A TEE failure is never persisted.* `StrongBoxProbe` holds it only in a `StateFlow`, and `HardwareCapabilities` has
  no API to store one.
- *Software keys are refused.* `HardwareKeyStore.enforceHardware` and `TotpKeyStore.import` enforce this, as today.

## 4. The TEE probe (`StrongBoxProbe.kt`)

`run()` becomes:

```kotlin
private suspend fun run() {
    cleanup.done.await()
    runTee()                           // T3: before the StrongBox phase, and before its early returns
    runStrongBox()                     // today's body after cleanup.done.await(), unchanged
}

private fun runTee() {
    for (kind in teeKindsToTest(capabilities.teePassed.value)) {
        if (probe(kind, strongBox = false) == Outcome.PASSED) {
            capabilities.recordTeePassed(kind, "probe")
        } else {
            _teeFailed.value = true
            Log.w(TAG, "TeeGate: the TEE test failed for ${kind.name}; the gate is closed until the next start")
            return
        }
    }
}
```

- `val teeFailed: StateFlow<Boolean>`, false at process start, set only by `runTee`. Nothing resets it: a re-test
  needs a new process (M3). `retest()` resets the StrongBox states only. Its run's TEE phase tests nothing once all
  kinds have passed, and it cannot be reached while the gate is closed, because the Settings tab is behind the gate.
- `_progress` is set only by the StrongBox phase, so the banner *Testing StrongBox support* never counts TEE tests.
  `running` covers the whole run, as today.
- `probe(kind, strongBox: Boolean): Outcome` takes the place of today's `probe(kind)`. With `strongBox = true` it
  is exactly today's code, log lines included (`Probe: PASSKEY PASSED`). With `strongBox = false`:
  - Alias `kt_probe_tee_ec_<hex>` or `kt_probe_tee_<sha1|sha256|sha512>_<hex>`, deleted in `finally` as today. The
    prefix `kt_probe_` keeps `TotpKeyCleanup`'s cleanup after a process death (strongbox-self-test T4).
  - EC: the same `KeyGenParameterSpec` with `setIsStrongBoxBacked(false)`. Then
    `KeyFactory.getInstance(private.algorithm, "AndroidKeyStore").getKeySpec(private, KeyInfo::class.java)`. Then the
    level check, then sign and verify in software as today.
  - HMAC: the same `KeyProtection` with `setIsStrongBoxBacked(false)`, a random secret of 20, 32 or 64 bytes
    (strongbox-self-test T5), and
    `SecretKeyFactory.getInstance(key.algorithm, "AndroidKeyStore").getKeySpec(key, KeyInfo::class.java)`. Then the
    level check, then the HMAC comparison with `TotpKeyStore.softwareHmac` and `MessageDigest.isEqual`. The secret and
    both outputs are zeroed in `finally`, as today.
  - The level check (T4) passes for `SECURITY_LEVEL_TRUSTED_ENVIRONMENT`, `SECURITY_LEVEL_UNKNOWN_SECURE` and
    `SECURITY_LEVEL_STRONGBOX`. Any other level returns `FAILED_FINAL` without using the key.
  - Log lines, all INFO: `Probe: TEE ${kind} PASSED`; `Probe: TEE ${kind} FAILED_FINAL (software key, level=${level})`;
    `Probe: TEE ${kind} FAILED_FINAL (mismatch)`; `Probe: TEE ${kind} ${outcome} (${class}, code=${code}, transient=${t})`
    for an exception.
- The probe keys need no user authentication (M1). So `isUserAuthenticationRequirementEnforcedBySecureHardware` is
  false for them and is not checked. It stays checked when a real key is created.
- The HMAC kinds are tested also while TOTP codes are turned off (M1: all four).
- No timeout. A Keystore call that hangs leaves the state at `TESTING`, so the gate screen keeps its progress line
  until the process ends. The StrongBox probe already works like this. A Keystore call cannot be cancelled, so a
  timeout could only abandon a running key operation.

## 5. Persistence (`HardwareCapabilities.kt`)

- `val teePassed: StateFlow<Set<KeyKind>>`, read in the constructor from `tee_passed_<KIND>` (Boolean). A
  `ClassCastException` while reading counts as not passed and is logged at WARN:
  `Capabilities: tee_passed_<KIND> unreadable; treating as not passed`. The OS-change rule leaves these keys alone
  (M2).
- `@Synchronized fun recordTeePassed(kind: KeyKind, cause: String)`: if `kind` is not in the set yet, it is added
  to the flow and written with `commitEdit("hardware_capabilities/tee_passed_<KIND>") { putBoolean(…, true) }`. Then
  INFO `Capabilities: TEE ${kind} passed (${cause})`. If the commit fails, `commitEdit` logs at WARN and the in-memory
  success holds for this process. The next process tests that kind again.
- `resetAll` (*Retest*) is unchanged and does not touch `tee_passed_*`.
- The file is excluded from backup and device transfer, so a stored success never moves to another phone. Uninstalling
  the app and *Clear storage* delete it, and the next start tests again.

## 6. The bypass file

- **Name and place (T5):** `File(context.getExternalFilesDir(null), "bypass_tee_gate")`, which is
  `/sdcard/Android/data/‹package›/files/bypass_tee_gate` for Android user 0. The package is the installed one, for
  example `app.keltkey.dev`, `localhost.keltkey.k‹khash7›` or `app.keltkey`.
- **Set it** before or after the first start, in every build (M11), with no `run-as`:

  ```sh
  adb shell "mkdir -p /sdcard/Android/data/‹package›/files && touch /sdcard/Android/data/‹package›/files/bypass_tee_gate"
  adb shell am force-stop ‹package›   # the next start reads it
  ```

  Remove it with `adb shell rm /sdcard/Android/data/‹package›/files/bypass_tee_gate`. Uninstalling the app and
  *Clear storage* delete the directory with the file.
- **Evidence** (2026-11-27, emulator-checks run 46060962336 on `scratch/tee-gate-bypass-check`, Google Play x86_64 API
  34 and API 37, D and N, package `app.keltkey.dev`, file name `tee-gate-bypass` for the test):
  - `adb shell` created the directory and the file before the app's first start, and the file alone (`touch`) in the
    directory the app had created.
  - The app's `File.exists()` was true with the file and false after `adb shell rm`, on all four combinations,
    including N, which is not debuggable.
  - The shell creates the file as uid 2000 (shell), gid 1078 (`ext_data_rw`), mode 0660. The app's uid is neither, so
    opening the file fails with `EACCES (Permission denied)`, and `canRead()` is false. `stat` and listing the
    directory work, because the directory belongs to the app.

  So the gate checks only `exists()`. **Never add code that opens or reads the file**: without a `chmod 644` it fails
  for every shell-created file, and the documented command has no `chmod`.
- **Read (T6):** `TeeGate.bypassed()`:

  ```kotlin
  fun bypassed(): Boolean {
      val present = try {
          val dir = context.getExternalFilesDir(null)
          if (dir == null) {
              Log.w(TAG, "TeeGate: external files directory unavailable; no bypass")
              false
          } else {
              File(dir, BYPASS_FILE).exists()
          }
      } catch (e: SecurityException) {
          Log.w(TAG, "TeeGate: bypass file unreadable; no bypass", e)
          false
      }
      if (present) Log.w(TAG, "TeeGate: bypass file found; the TEE gate is skipped")
      return present
  }
  ```

  `exists()` is true for a directory of that name too. That is accepted, because the check is about presence only.
  `getExternalFilesDir` creates the directory if needed, which is harmless and makes a later `touch` simpler.
- **Who can set it:** since Android 11, other apps cannot reach `Android/data/‹package›`. Only the shell user
  (`adb`), root and KeltKey itself can, and KeltKey never creates the file. Even with the file present, software keys
  stay refused (M7), so the bypass weakens no key.
- **Reads:** `MainActivity.onCreate` (every call, rotations included), the create query for a well-formed passkey
  request, the get query and the start of both selection activities. Nothing is cached or stored (M8). A file removed while the process runs takes effect
  at the next such read. A file added while the gate is closed takes effect at the next `onCreate` or request.

## 7. Main activity and the gate screen

### 7.1 `InfoRules.kt`

- `enum class AppScreen { TEE_GATE, SCREEN_LOCK, NO_CREDENTIAL_MANAGER, WELCOME, SETUP, INFO, MAIN }`.
  `isGate(TEE_GATE)` is true by the existing rule, and `backTarget(TEE_GATE)` is null (back leaves the app).
- `data class Gates(val deviceSecure: Boolean, val accepted: Boolean, val provider: ProviderState, val setupDone:
  Boolean, val tee: TeeGateState)`. There is no default value, so every construction names the state.
- `gateScreen`: first branch `g.tee != TeeGateState.OPEN -> AppScreen.TEE_GATE`, then the existing order (Credential
  Manager, screen lock, Welcome, setup). The KDoc names tee-hardware-gate M4 and the new order.
- The KDoc of `AppScreen` lists `TEE_GATE` among the gate screens ("The gate screens [TEE_GATE], [SCREEN_LOCK],
  [NO_CREDENTIAL_MANAGER], [WELCOME] and [SETUP] …"), and the KDoc of `Gates` adds tee-hardware-gate T8
  ("(setup-settings-info-tabs M2, T2; tee-hardware-gate T8)").

### 7.2 `MainActivity.kt`

- `private var teeBypass = false` and `private var teeState by mutableStateOf(TeeGateState.TESTING)`. `gates` passes
  `teeState`.
- `onCreate`, before `container.totpKeyCleanup.start()`: `teeBypass = container.teeGate.bypassed()`, then
  `teeState = container.teeGate.state(teeBypass)`. So `startScreen(gates)` and `handleIncoming` see the state from
  the first frame on. After `container.strongBoxProbe.start()`:
  `lifecycleScope.launch { container.teeGate.states(teeBypass).collect { teeState = it } }`.
- `setContent`: the branch `AppScreen.TEE_GATE -> TeeGateScreen(testing = teeState == TeeGateState.TESTING)`. The
  gate effect `LaunchedEffect(screen)` also calls `addVm.leave()` for `TEE_GATE`, as for `SCREEN_LOCK`, so no add
  screen outlives the gate (it can only close mid-session when the bypass file is removed before a rotation).
- `mayReceive`: `AppScreen.TEE_GATE -> "TEE gate"`, giving `Receive: dropped (TEE gate)`.
- `onResume` does not re-read the gate. The flow keeps `teeState` current, and the bypass is read per `onCreate`
  (T6).

### 7.3 `TeeGateScreen.kt`

Built like `NoCredentialManagerScreen`: `Scaffold`, then a scrolling `Column` with 20 dp padding and 16 dp spacing,
then `AppHeader()`, then:

- `testing = true`: a `Row` with a 24 dp `CircularProgressIndicator` and `Text(stringResource(R.string.tee_gate_testing))`,
  vertically centred, with 12 dp between them.
- `testing = false`: `WarningCard(stringResource(R.string.tee_gate_heading)) { Text(tee_gate, productName);
  Text(tee_gate_hint, productName) }`.

The screen has no button, no link, no top bar and no Info button (M3, M6). Back uses the default (leave the app).

## 8. Passkey provider

### 8.1 Queries (`KeltKeyCredentialProviderService.kt`)

`private fun readTeeGate(): TeeGateState`:

```kotlin
runCatching {
    val gate = appContainer.teeGate
    val bypass = gate.bypassed()
    gate.state(bypass).also { if (it == TeeGateState.TESTING) gate.startProbe() }
}.getOrElse { Log.w(TAG, "Service: TEE gate unreadable; treating it as closed", it); TeeGateState.CLOSED }
```

`TeeGate.startProbe()` calls `cleanup.start()` and then `probe.start()`. Both are idempotent per process.
`awaitDecided` uses it too. A query never waits for the probe.

- **Create query:** `createOffer(isPasskeyRequest, wellFormed, teeGateClosed, welcomeAccepted)`, with
  `teeGateClosed = readTeeGate() == CLOSED` read only for a well-formed passkey request:

  ```kotlin
  enum class CreateOffer { ENTRY, NOT_PASSKEY, MALFORMED, TEE_GATE_CLOSED, NOT_ACCEPTED }

  fun createOffer(isPasskeyRequest: Boolean, wellFormed: Boolean, teeGateClosed: Boolean, welcomeAccepted: Boolean) = when {
      !isPasskeyRequest -> CreateOffer.NOT_PASSKEY
      !wellFormed -> CreateOffer.MALFORMED
      teeGateClosed -> CreateOffer.TEE_GATE_CLOSED
      !welcomeAccepted -> CreateOffer.NOT_ACCEPTED
      else -> CreateOffer.ENTRY
  }
  ```

  `TEE_GATE_CLOSED` answers `BeginCreateCredentialResponse()` with INFO `Service: TEE gate closed; no create entry`.
  The welcome acceptance is not read when the gate is closed.
- **Get query:** `readTeeGate()` first. `CLOSED` answers `BeginGetCredentialResponse()` with INFO
  `Service: TEE gate closed; no sign-in entries`, before the trash purge and before any database or Keystore read.
  Otherwise the query is today's.
- `TESTING` answers as today. The selection phase then waits for the result (§8.2). This keeps sign-in working on a
  phone that updated to this version and uses the system sheet before it opens KeltKey. On a phone whose TEE
  fails, only queries that arrive before the probe's first TEE failure see `TESTING`. Any query, a get query
  included, starts the probe, which fails within milliseconds on an emulator, so later queries in that process see
  `CLOSED` and offer no entry. A query that sees `TESTING` writes no `Service:` line, so the only sign of this in the
  log is the later query's own `Service: TEE gate closed; …` line (check 302 step 3 accounts for this).

### 8.2 Selection activities

In `CreatePasskeyActivity.register()` and `GetPasskeyActivity.signIn()`, move the existing
`val container = appContainer` to the first line of the `try` block and follow it with
`requireTeeGate(container.teeGate)`:

```kotlin
val container = appContainer
requireTeeGate(container.teeGate)
```

with, in `provider/` next to `ProviderErrors` (file `TeeGateCheck.kt`):

```kotlin
/** tee-hardware-gate M5, T9: waits for a decided TEE gate; throws TeeUnavailable while it is closed. */
suspend fun requireTeeGate(gate: TeeGate) {
    val state = withContext(Dispatchers.IO) { gate.awaitDecided(gate.bypassed()) }
    if (state == TeeGateState.CLOSED) throw AuthenticatorException(Reason.TeeUnavailable, "TEE gate closed")
}
```

- This runs before the request is read and before `CallerVerifier`, so a closed gate costs no network fetch and no
  app-check question.
- The activities already show `ProviderStatus.Working` (the progress indicator) while they wait.
- Back cancels the job, as today. The `CancellationException` from `awaitDecided` propagates and the activity
  finishes with a cancellation.
- The existing `catch (e: AuthenticatorException) { fail(e) }` logs the refusal, maps it and shows the dialog.

### 8.3 `Reason.TeeUnavailable`

- `AuthenticatorException.Reason` gets `TeeUnavailable` (before `Internal`).
- `ProviderErrors.toCreateException`: `TeeUnavailable` joins the `NotAllowedError` group. `toGetException`: the same.
- `reasonText`: `Reason.TeeUnavailable -> R.string.error_tee_unavailable`.
- `log`: `TeeUnavailable` is logged at WARN by the existing `else` branch:
  `CreatePasskeyActivity: TeeUnavailable: TEE gate closed`.

## 9. Manifest

After the camera's `uses-feature`, with a comment:

```xml
<!-- Required (tee-hardware-gate M9): a Keystore backed by an isolated execution environment (TEE). Google Play shows
     KeltKey only to phones that declare it; a sideload install is not checked, so the TEE gate stays. -->
<uses-feature
    android:name="android.hardware.hardware_keystore"
    android:required="true" />
```

There is no `android:version`, so any feature version matches. The gate's build check (§13.2) confirms that
`aapt2 dump badging` of both dev APKs lists `uses-feature: name='android.hardware.hardware_keystore'`. `adb install`
ignores `uses-feature`, so the emulator checks install as before.

## 10. Texts

### 10.1 English (`values/strings.xml`) and German (`values-de-rDE`, reference)

A new section `<!-- TEE gate (tee-hardware-gate §10) -->` at the end of `strings.xml`, and `error_tee_unavailable` in
*Provider errors* after `error_welcome_not_accepted` and before `error_internal`, in `strings.xml`, in every catalog
folder and in the catalog's *Provider errors* table. This matches the enum order of §8.3 (`TeeUnavailable` before
`Internal`).

| Key | English | German (de-DE) |
|---|---|---|
| `tee_gate_testing` | Testing this phone's trusted execution environment (TEE)… | Die vertrauenswürdige Ausführungsumgebung (TEE) dieses Smartphones wird getestet… |
| `tee_gate_heading` | TEE not available | TEE nicht verfügbar |
| `tee_gate` | %1$s needs this phone's trusted execution environment (TEE) to keep the keys of passkeys and TOTP codes safe. On this phone the TEE did not pass the test that %1$s runs when it starts, so %1$s cannot be used. | %1$s braucht die vertrauenswürdige Ausführungsumgebung (TEE) dieses Smartphones, um die Schlüssel von Passkeys und TOTP-Codes sicher aufzubewahren. Auf diesem Smartphone hat die TEE den Test nicht bestanden, den %1$s beim Start ausführt. Deshalb kann %1$s nicht verwendet werden. |
| `tee_gate_hint` | %1$s runs the test again the next time it starts, for example after you restart the phone. If the test keeps failing, check for an Android update or ask the phone's manufacturer whether its TEE works as Android requires. | %1$s wiederholt den Test beim nächsten Start, zum Beispiel nachdem du das Smartphone neu gestartet hast. Wenn er weiterhin fehlschlägt, suche nach einem Android-Update oder frage den Hersteller des Smartphones, ob die TEE des Smartphones so funktioniert, wie Android es verlangt. |
| `error_tee_unavailable` | This phone's trusted execution environment (TEE) did not pass KeltKey's test, so KeltKey cannot create or use passkeys on this phone. Open KeltKey for details. | Die vertrauenswürdige Ausführungsumgebung (TEE) dieses Smartphones hat den Test von KeltKey nicht bestanden. Deshalb kann KeltKey auf diesem Smartphone keine Passkeys erstellen oder verwenden. Öffne KeltKey, um mehr zu erfahren. |

The table shows the texts as they read. In `strings.xml`, ASCII apostrophes are escaped as `\'` (Android rules).

`tee_gate_testing` ends in "…" (U+2026), like the existing *Testing…* state label. `%1$s` is `product_name` in every
build, as on the blocking screen. The provider error uses the literal "KeltKey", as the other provider errors do.

### 10.2 Catalog (`i18n/TRANSLATION_KEYS.md`)

A new section `### TEE gate` after the last section of *Messages* (before *Non-translatable keys*), and one row in
`### Provider errors`, after `error_welcome_not_accepted` and before `error_internal`. The contexts, written per the catalog's rules:

- `tee_gate_testing`: Progress line saying that KeltKey is testing the phone's TEE. It is shown next to a spinning
  progress indicator, below the logo and the app name, on the first screen of the app while KeltKey's start-up test
  of the TEE runs. On a working phone this happens once, for a second or two, after installation or an update. A
  present-progressive statement with no subject, ending in "…". It uses the long form of the term *trusted execution
  environment, TEE* (see Terms), in the term the folder uses everywhere else, followed by "(TEE)". "This phone" as in
  the folder's other texts.
- `tee_gate_heading`: Heading saying that the phone's TEE cannot be used by KeltKey. It is the heading of the red
  card on the gate screen, which is shown instead of the whole app when the TEE test failed. It parallels
  `no_credential_manager_heading` ("… not available") and should use the same construction. A short heading. "TEE" is
  never translated.
- `tee_gate`: Explanation of why KeltKey cannot be used. It is the first paragraph of the gate screen's red card,
  below `tee_gate_heading`. Sentence 1 says what KeltKey needs the TEE for (to keep the keys of passkeys and TOTP
  codes safe), using the folder's fixed verb for "keep in" (see Terms: *StrongBox or TEE*). Sentence 2 says that the
  TEE did not pass KeltKey's start-up test on this phone, so the app cannot be used. `%1$s` is the product name from
  `product_name`: "KeltKey" in every build, never translated. It appears three times.
- `tee_gate_hint`: What the user can do. It is the second paragraph of the gate screen's red card. Sentence 1 says
  that KeltKey repeats the test at its next start, for example after a restart of the phone. Sentence 2 says to
  check for an Android update or to ask the manufacturer, phrased as in `no_credential_manager_hint`. There is no
  button on this screen, so do not tell the user to tap anything. `%1$s` is the product name, as in `tee_gate`.
- `error_tee_unavailable`: Error message saying that KeltKey cannot create or use passkeys because the phone's TEE
  failed KeltKey's test. It is the text of the error dialog KeltKey shows over the calling app or browser when a
  passkey registration or sign-in is refused for this reason (title: the product name "KeltKey" (`product_name`, in
  every build); single button `ok`). The long form of the term *trusted execution environment, TEE* (see Terms).
  "Open KeltKey for details": opening the app shows the gate screen with the explanation. The imperative is
  addressed to the user in the folder's form of address. The literal "KeltKey" is never translated.

All 34 other catalog folders get the five keys, translated per `keltkey-i18n.md` and the registry row: form of
address, the folder's long form of the TEE term, "this phone", and the fixed verb for "kept in". The 300-character
limit of `TranslationCatalogTest` applies only to `create_entry_description`. Even so, the gate texts are kept short
enough to fit a phone screen without scrolling at the default font size.

## 11. Error handling

| Operation | Failure | Recoverable? | Caller receives | Log |
|---|---|---|---|---|
| `TeeGate.bypassed()` | `getExternalFilesDir` returns null (shared storage not mounted) | yes: next read | `false` (no bypass) | WARN `TeeGate: external files directory unavailable; no bypass` |
| `TeeGate.bypassed()` | `SecurityException` from `exists()` | yes | `false` | WARN with the exception |
| TEE test of a kind | an exception from Keystore (transient or final) | yes: next process | `Outcome` ≠ PASSED → `teeFailed = true` → `CLOSED` | INFO probe line with class, code, transient; WARN `TeeGate: the TEE test failed for <KIND>; …` |
| TEE test of a kind | the key's level is `SECURITY_LEVEL_SOFTWARE` (0) or `SECURITY_LEVEL_UNKNOWN` (-2), i.e. not one of the three levels of T4 | yes: next process | as above | INFO `… FAILED_FINAL (software key, level=n)`; the WARN line |
| TEE test of a kind | the signature does not verify, or the HMACs differ | yes: next process | as above | INFO `… FAILED_FINAL (mismatch)`; the WARN line |
| Probe key delete | any exception | yes (`TotpKeyCleanup` at the next start) | nothing | WARN, as today |
| `recordTeePassed` commit | `commit()` returns false | yes: in memory for this process | success holds in memory | WARN by `commitEdit` |
| Reading `tee_passed_<KIND>` | `ClassCastException` | yes | not passed (tested again) | WARN |
| Query reads the gate | any exception | yes: next query | treated as `CLOSED`: no entries | WARN `Service: TEE gate unreadable; treating it as closed` |
| `requireTeeGate` | the state is `CLOSED` | yes: next process | `AuthenticatorException(TeeUnavailable)` → error dialog, `NotAllowedError` | WARN via `ProviderErrors.log` |
| `requireTeeGate` | back pressed while waiting | — | `CancellationException` → cancellation result | none (as today) |
| TEE test hangs | a Keystore call does not return | yes: next process | the state stays `TESTING`; the gate shows its progress line; a selection activity keeps waiting until back | none |

## 12. Documentation

- **`TECHNICAL.md` › *Emulator*.** After step 3 (install), a new step: "Create the TEE gate's bypass file, then
  start KeltKey" with the `adb shell "mkdir -p … && touch …/bypass_tee_gate"` command of §6, for the installed
  package. Then a paragraph:
  - Without the file, the emulator shows only the TEE gate, because its keys are software keys (spec
    `tee-hardware-gate` M10).
  - The file skips the gate only. Software keys stay refused (fork-ready-builds M17).
  - KeltKey checks only that the file exists, at every start. Removing it brings the gate back at the next start.
  - It works in every build, also in the dev build without logging, where `run-as` does not work.
  - The shell creates it with mode 0660, so KeltKey cannot read its content, and never tries to.

  In *Limitations*, add that the TEE test fails on these images for the same reason.
- **`TECHNICAL.md` › *Security model*.** A new bullet after the first: the startup probe tests the TEE for all four
  key kinds. A stored success per phone ends the tests. A failure shows the TEE gate and makes the provider refuse
  requests until the next start. The bypass file and why it does not weaken any key. The manifest's required
  `android.hardware.hardware_keystore` and the Play filtering it causes.
- **`TECHNICAL.md` › *Behaviour reference* › *Start and gates* and *Main screens*.**
  - The TEE gate comes first: its progress line while the test runs, its red card after a failure, no button and no
    Info link, and back leaves the app.
  - The blocking screen and the other gates follow as today.
  - The sentence "On a phone without Android's Credential Manager, KeltKey shows only a blocking screen" becomes
    "Otherwise, on a phone without …". The *Hardware capabilities* text says that *Retest* does not repeat the TEE
    test.
  - In *Main screens*, the screen-lock bullet's parenthesis "(on a phone without Android's Credential Manager, the
    blocking screen comes first)" becomes "(the TEE gate comes first, then, on a phone without Android's Credential
    Manager, the blocking screen)".
- **`TECHNICAL.md` › *Screen graphs*.** The first flowchart starts with `open --> tee{"TEE test passed or bypass
  file?"}`, `tee -->|"testing"| teeTesting["TEE gate: testing"]`, `teeTesting -->|"passed"| cm`,
  `teeTesting -->|"failed"| teeGate["TEE gate"]`, `tee -->|"failed in this process"| teeGate`, `tee -->|"yes"| cm`.
- **`TECHNICAL.md` › *Specs*.** The row `| — | TEE hardware gate | `tee-hardware-gate` |` after
  `release-without-logging`.
- **`README.md` › *What you need*.** After the StrongBox line: "A phone whose trusted execution environment (TEE)
  works as Android requires. On other phones KeltKey shows only a screen saying that it cannot be used." The existing
  line "A real phone. Emulators usually only offer keys in software, and KeltKey refuses those." stays as it is.
- **`TESTS.md`.**
  - Checks 299–304 in their short form, with their results: ✅ or the outcome for 299–302, and ⬜ for 303–304 until
    the maintainer runs them.
  - The summary names 299–302 (emulators in GitHub Actions, API 34 and 37, with the date) and 303–304 as not run.
  - The summary gets one sentence: since tee-hardware-gate (M10), every emulator check that goes past the start
    needs the bypass file (see `TECHNICAL.md` *Emulator*).
  - Check 289 gets the note *(Since tee-hardware-gate the emulator needs the TEE gate's bypass file first; see check
    301.)*

## 13. Testing

### 13.1 Unit tests (JVM)

- **`TeeGateRulesTest` (new):**
  - `teeGateState` for every combination of `bypass`, every subset of `passed` and `failed`: `OPEN` with the bypass
    or all four passed; `CLOSED` only with `failed`, no bypass and not all passed; otherwise `TESTING`.
  - `teeKindsToTest` returns the missing kinds in `KeyKind` order, and none when all four passed.
- **`InfoRulesTest`:**
  - `allGates` also varies `tee`. For every gates value with `tee != OPEN`, `gateScreen` and `startScreen` are
    `TEE_GATE`, and `shownScreen` is `TEE_GATE` for every requested screen.
  - The existing expectations hold for `tee = OPEN`. `isGate(TEE_GATE)` is true, and `backTarget(TEE_GATE)` is null.
- **`CreateOfferTest`:** the new parameter. `TEE_GATE_CLOSED` comes after `NOT_PASSKEY` and `MALFORMED` and before
  `NOT_ACCEPTED`. `ENTRY` only with the gate not closed.
- **`ProviderErrorsTest`:** `TeeUnavailable` maps to the text `error_tee_unavailable` with no arguments.
- **`TranslationCatalogTest`** covers the new keys in all folders without change.

The probe, `HardwareCapabilities`, `TeeGate` and the screens use Android APIs and are covered by the emulator and
phone checks below (there is no instrumented-test setup, `keltkey-build-env.md`).

### 13.2 Build gate (sandbox)

With the environment of `keltkey-build-env.md`:

```sh
./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug
LOGGING=off ./gradlew --no-daemon assembleDev
```

Both reach `BUILD SUCCESSFUL`. The second includes `checkDevNoLogging`. After each, run `aapt2 dump badging`
(build-tools 37.0.0) on the APK and check that it lists `uses-feature: name='android.hardware.hardware_keystore'`.
Lint must report no new error. There is no suppression for the new `uses-feature`.

### 13.3 Emulator checks (T11)

Checks 299–302 in [device-test.md](device-test.md), on Google Play x86_64 emulators of API 34 and API 37 in GitHub
Actions (`reactivecircus/android-emulator-runner@v2`, profile pixel_6, as in release-without-logging and the decision
M8 check). The checks run against a local, unpushed commit on `small-fixes` that holds the implementation, strings,
docs and spec (tasks.md task 11a). The branch `scratch/tee-gate-emulator-checks` is branched from that commit; its
only extra change is the throwaway workflow and its scripts. `device-test.md`'s **Result** records that `small-fixes`
commit. If the code review then changes anything under `app/src/main/`, the build gate and these checks run again on
the new commit before the push. D and N are built in the run with the dev keystore. Passkey steps run
on API 37 only, because API 34's Chrome 113 does not offer KeltKey (check 289). Results go into `device-test.md` and
`TESTS.md`.

### 13.4 Real phone (maintainer)

Checks 303–304 on the maintainer's Pixel 7: the gate never shows, sign-in works on the update path, and a TEE success
is persisted.

## 14. Edge cases

- **Update from an earlier version.**
  - No `tee_passed_*` is stored. The first open of KeltKey shows the gate's progress line once, then the usual
    screens.
  - A sign-in from the system sheet before KeltKey is opened gets its entries (state `TESTING`), and the selection
    activity waits for the test, which the query has already started.
- **Phone with StrongBox.** `setIsStrongBoxBacked(false)` puts the probe key into the TEE. The StrongBox phase then
  runs as today.
- **TEE passes, StrongBox missing.** The gate opens, and the StrongBox states become *not supported* as today.
- **Shares and links while the gate applies.** They are dropped with `Receive: dropped (TEE gate)`. On a working phone
  this happens only if the very first action after installation or the update is a share, during the test.
- **Rotation while the gate shows.** `onCreate` reads the bypass again and the state again. The probe is not started
  again, and `teeFailed` stays.
- **Process kept alive after the gate.** Leaving the gate with back and reopening KeltKey shows the gate again
  without a new test, until the process ends (M3). The hint names a phone restart, which always ends the process.
- **Bypass file and the probe.** With the file, the probe still runs its TEE phase. On an emulator it fails and logs
  it, but the gate stays open, because the bypass wins.
- **Secondary Android users and work profiles.** `getExternalFilesDir` is per user. For user ‹n›, the file goes to
  `/storage/emulated/‹n›/Android/data/‹package›/files/`. The documentation names user 0 only.
- **`StrongBoxProbe` named for StrongBox.** The class keeps its name, so no unrelated code changes. Its KDoc says that
  it also runs the TEE test (tee-hardware-gate M1, T3).
