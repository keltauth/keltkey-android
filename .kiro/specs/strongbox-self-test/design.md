# KeltKey — Design: StrongBox self-test, countdown on every row, TalkBack after the prompt

Related: [requirements](requirements.md) · [spec conventions](../../steering/keltkey-specs.md) · [TOTP codes design](../totp-codes/design.md) ("G7 M*n*", "G7 T*n*") · [setup step, Settings tab and Info tabs design](../setup-settings-info-tabs/design.md) ("G1i M*n*", "G1i T*n*") · [on-device passkeys design](../on-device-passkeys/design.md) ("G1 §*n*") · [android-key attestation requirements](../android-key-attestation/requirements.md) ("G2 R*n*")

**Citation style.** This spec's maintainer decisions are **M1–M17**, its technical decisions **T1–T16**. Decisions of earlier specs are always qualified (`G7 M8`, `G1i M18`).

## 0. Decision log (authority)

| # | Decision | Overrules |
|---|---|---|
| M1 | **Four StrongBox states**, one per key kind: passkey (EC P-256), HMAC-SHA1, HMAC-SHA256, HMAC-SHA512. Each is *unknown*, *supported* or *not supported*, persisted per device. A new installation starts with all four *unknown*. | **G1 §10** (one `strongbox_disabled` flag for passkeys) |
| M2 | **The first definite result freezes a state.** From *unknown*, a passed self-test sets *supported*; a failed self-test or a final StrongBox error sets *not supported*. *Retest* (M10) sets a frozen state back to *unknown*; an OS change (M8) does so for *not supported* only. Transient errors and attestation failures never change a state. | **G1 §12.2** as far as one failed self-test turns StrongBox off for good |
| M3 | **Transient or final is decided by `isTransientFailure()`.** An error is transient if any `android.security.KeyStoreException` in its cause chain reports `isTransientFailure()`; every other StrongBox error, and every failed self-test, is final. (minSdk 34; the method exists since API 33.) | — |
| M4 | **Every new passkey and every new single code is self-tested, whatever the state.** A passkey: its signature is verified in software against its public key, as today. A code: the hardware HMAC is compared with the software HMAC over the same time step. The state only decides where a key goes first: StrongBox while *unknown* or *supported*, the TEE directly while *not supported*. | **G7 M5** (a single code is imported into StrongBox and the TEE at once) |
| M5 | **A failing StrongBox key falls back to the TEE for that key.** It is deleted, no code is shown and no passkey returned from it; the user is told that StrongBox failed and confirms again for the TEE key, for a passkey within the same registration. While the state is *supported*, the failure is logged at WARN as a hardware defect and the state stays. A failing TEE key is deleted and the passkey or code refused. | **G1 §12.2** (StrongBox recovery asks the user to retry the registration); **G1 §15** item 16 as far as it excludes an in-transaction TEE key after a StrongBox use-time failure |
| M6 | **A single code's secret is kept until a key passed its self-test**, as bytes, then zeroed; also zeroed on a cancelled prompt, on leaving the screen and on any other abandonment, with no timeout while the prompt is open. The TEE import happens only after StrongBox failed. | **G7 M4** as far as the secret is zeroed before the check screen |
| M7 | **A probe at the first start finds the states without the user.** In the background, without user authentication: one EC P-256 key (sign, verify in software) and one imported HMAC key per algorithm with a random secret (HMAC compared with software). Every probe key is deleted afterwards. A transient result leaves the state *unknown* and the probe runs again at the next start. | — |
| M8 | **An OS change retests what was not supported.** When `Build.FINGERPRINT` differs from the stored one at start, every *not supported* state goes back to *unknown* and the probe runs; *supported* stays, because a newer OS is expected to support at least what the older one did. | — |
| M9 | **Keys may run before the probe; a banner shows the probe.** A new passkey or single code does not wait for the probe; its self-test sets an *unknown* state. A later probe result for a frozen state is logged and ignored. While the probe runs and a state is *unknown*, a banner "Testing StrongBox support" shows its progress on the main tabs and blocks nothing. | — |
| M10 | **A Settings section *Hardware capabilities*, the last one, after *Start view*,** shows the four states read-only and a *Retest* button (German *Neu testen*; TalkBack label "Test StrongBox support again"). It is never disabled, whether TOTP codes are on or off. *Retest* sets all four states to *unknown* and starts the probe at once; it touches no key. The section *Key storage for codes* is removed. | **G1i M18** (the *TEE \| StrongBox* choice per algorithm, the automatic switch to *TEE* and the three-rejection rule); **G1i M16** as far as it lists *Key storage for codes* among the sections; **G1i M17** as far as it disables the *Key storage for codes* controls while TOTP codes are off; **G1i T12** |
| M11 | **The old StrongBox controls are removed:** the per-algorithm choice and its counter (`sb_stopped_<ALG>`, `sb_failures_<ALG>`) and the passkey flag `strongbox_disabled`. Their stored values get no handling: the app ID change (app-id M3) makes every installation a new one, so they never exist. | **G7 M9**; **G7 M27** as far as it undoes a stopped algorithm; **G7 T11** |
| M12 | **Exports go where the state says, after the probe.** An entry of a *supported* kind goes into StrongBox, of a *not supported* kind into the TEE, with no self-test and no prompt per entry. An export part starts only when no key kind among its entries is *unknown*; until then the result screen says it is waiting for the StrongBox test, and the part continues on its own. | **G7 M6** (exports go straight into the TEE) |
| M13 | **The check screen asks only whether to save:** **Confirm** saves, **Cancel** deletes the key and saves nothing. No StrongBox panel, no retry. *Show new code* for an expired code and keeping the screen across an app switch stay. | **G7 M8** (*Code accepted* / *Code rejected, retry* / *Code rejected, cancel* and the TEE alias); **G7 M25** as far as it names *Code accepted*; **G1i M18** and **G1i T13** as far as they put a StrongBox panel on the check screen |
| M14 | **A link follows the single-code path without the check screen:** import by the state, confirmation, self-test, save; then the Codes list opens with the new row open, showing the code from the self-test. A cancelled prompt saves nothing. Right after the save, the after-save dialog always appears on top of the open row: the backup reminder under *Keep a backup* (G7 M25) first, the site icon questions (G7 M48) only when the code has an offer. | **G7 M45** (straight into the TEE without a prompt; the management screen opens) |
| M15 | **The countdown bar is on every row with a key**, closed or open, in the trash too: muted on closed rows, today's colour on the open row, no bar on a row whose key is destroyed. It is updated at least once per second. | **G7 M16** (only the open row has the bar) |
| M16 | **TalkBack after the prompt.** The accessibility focus moves to the opened row, which reads the code, the time left (once, when the focus lands) and the name, in this order. Nothing is said on expiry. The check screen moves the focus to the code after its prompt, read the same way. A closed row reads the time left last. A dialog right after the prompt gets the focus first; after it, the focus goes to the row. | — |
| M17 | **`FLAG_SECURE` is unchanged** (G7 M18). | — |

### Technical decisions

| # | Decision | Overrules | Section |
|---|---|---|---|
| T1 | **The rules are pure Kotlin in `keystore/StrongBoxStates.kt`:** `KeyKind`, `StrongBoxState`, `Outcome` and `CapabilityRules` (the transitions of M2, M8, M10). No `android.*` import, JVM-tested. | — | §3.1 |
| T2 | **`HardwareCapabilities` stores the states** in the SharedPreferences file `hardware_capabilities` (keys `state_<KIND>`, `os_build`), written with `commit()`; the OS-change rule runs in its constructor, so it applies in every process entry, also when only `CreatePasskeyActivity` runs. The file is excluded from backup and device transfer by the existing `data_extraction_rules.xml` (all shared preferences). | — | §3.2 |
| T3 | **`isTransient(e)` walks the cause chain up to six levels**, as the existing `code(e)` helpers, and is true when an `android.security.KeyStoreException` on it reports `isTransientFailure()`. The chain walk is a pure function with the test as a parameter, so it is JVM-tested. | — | §3.3 |
| T4 | **Probe aliases start with `kt_probe_`**, so `TotpKeyCleanup` (G7 T10) removes a probe key left by a process death; the probe awaits `TotpKeyCleanup.done` before it creates a key. | — | §4 |
| T5 | **The probe's secret lengths are 20, 32 and 64 bytes** for SHA-1, SHA-256 and SHA-512, the seed lengths of RFC 6238 Appendix B. | — | §4 |
| T6 | **`StrongBoxProbe` runs on the app scope under a `Mutex`.** `start()` is called by `MainActivity.onCreate` and runs once per process; `retest()` resets all states and runs it again. A run probes the kinds that are *unknown* when it starts. Without `FEATURE_STRONGBOX_KEYSTORE` it sets every *unknown* kind to *not supported* without creating a key. Its progress is a `StateFlow<ProbeProgress?>`. | — | §4 |
| T7 | **Every StrongBox generation failure of a passkey falls back to the TEE**, not only `StrongBoxUnavailableException` and `ProviderException`; a failure of the attested attempt still only retries the same level without the challenge (G2 §5.3) and never changes a state. | **G2 §5.3** as far as a non-level StrongBox failure fails the registration | §5.1 |
| T8 | **A passkey's StrongBox fallback happens inside the registration.** `initSignature` failing on a new StrongBox key regenerates the key in the TEE before the prompt. A failed sign or self-test after the prompt throws `Reason.StrongBoxFallback`; `CreatePasskeyActivity` then prepares a TEE key and shows a second prompt with the description `prompt_strongbox_failed`. `Reason.StrongBoxRetry`, `error_strongbox_retry` and `disableStrongBox()` are removed. | **G1 §12.2** (the retry dialog) | §5.2 |
| T9 | **`PendingEntry` holds the secret until the self-test passes.** It has one alias and one level; `TotpImporter.selfTest` decides. The secret is destroyed on a passed self-test, by `discard`, by `AddCodeViewModel.leave()`, and by `onStop` unless a prompt is running (the screen-lock prompt is an activity of its own, so `onStop` runs while it is open). | **G7 T4** as far as the secret is used only inside one `use { }`; **G7 T6** (StrongBox is tried only for a single code whose algorithm is not stopped) | §6.2 |
| T10 | **The self-test compares the full HMAC outputs** with `MessageDigest.isEqual`. The software HMAC uses `Mac.getInstance(jcaName)` initialised with the `TotpSecret` itself, never a `SecretKeySpec` (which copies, G7 T4); AndroidKeyStore's provider accepts only its own keys, so the provider chosen is the platform's software one. Both outputs are zeroed after use. | — | §6.3 |
| T11 | **An export part waits in `AddCodeViewModel`**, through `HardwareCapabilities.awaitKnown(kinds)`, before `TotpImporter.importExported`. The waiting part is held in a field, so `leave()` destroys its secrets at once. | — | §7.4 |
| T12 | **A link code is a `PendingEntry` with `direct = true`.** It shows no check screen: `MainActivity` starts its prompt automatically, a passed self-test saves it, and `AddCodeViewModel.openAfterSave` carries the entry's id with the shown code to `CodesViewModel.openWithCode`. | — | §7.3 |
| T13 | **A closed row's bar is `StepCountdownBar(periodSeconds, color)`**, which follows the current time step of the wall clock and restarts at each step end; the open row keeps `CountdownBar` with its code's expiry. | — | §8.1 |
| T14 | **TalkBack's focus moves through a `FocusRequester`** on the row's clickable `Row` (and on the check screen's code card); the time left is part of the row's semantics and recomputed once per second. Whether TalkBack re-reads a focused row when that text changes is checked on the device (check 223); if it does, the semantics are refreshed only when the focus request fires and every 5 s. | — | §8.2 |
| T15 | **The probe banner is a slot**, composed by `MainActivity` and passed to the Passkeys list, the Codes list and the Settings tab, above the "turned off" card. | — | §9.2 |
| T16 | **A debug-only fault switch makes StrongBox self-tests fail,** so the fallback can be tested on a phone whose StrongBox works: in debug builds only (`BuildConfig.DEBUG`), while the file `files/fault_strongbox_selftest` exists in the app's data, the self-test of a new StrongBox passkey or code (not the probe) counts as failed. Set with `adb shell run-as <package> touch files/fault_strongbox_selftest`. Release builds never read the file. | — | §5.2, §6.3 |

## 1. Overview

```
                ┌──────────────── HardwareCapabilities (4 states, os_build) ────────────────┐
StrongBoxProbe ─┤ record(kind, outcome)            awaitKnown(kinds)          states: Flow   │
 (no auth keys) └───────▲───────────────────────────────▲──────────────────────────▲────────┘
                        │                               │                          │
   HardwareKeyStore / Authenticator          AddCodeViewModel (exports)      Settings section,
   (passkey: generate, self-test)            TotpImporter (codes: import,    probe banner
                                             self-test, export placement)
```

Every new passkey and single code: StrongBox first unless *not supported* → first use after the prompt → self-test → on a StrongBox failure, the TEE key and a second prompt. Exports: wait until their kinds are known, then StrongBox or TEE by the state. The probe fills the states in the background.

## 2. Files

| File | Change |
|---|---|
| `keystore/StrongBoxStates.kt` (**new**) | `KeyKind`, `StrongBoxState`, `Outcome`, `CapabilityRules`, `transientInChain` (§3) |
| `keystore/HardwareCapabilities.kt` (**new**) | Storage, flows, `record`, `awaitKnown`, `resetAll`, `isTransient` (§3) |
| `keystore/StrongBoxProbe.kt` (**new**) | The probe (§4) |
| `keystore/HardwareKeyStore.kt` | `wantStrongBox` from the state; `forceTee`; records generation outcomes; `strongboxDisabled`/`disableStrongBox` removed (§5.1) |
| `keystore/KeyGenerationAttempts.kt` | Every no-challenge StrongBox failure falls back; `strongBoxFallback(e)` carries the exception to the caller (§5.1) |
| `authenticator/Authenticator.kt` | Records self-test outcomes; TEE regeneration before the prompt; `StrongBoxFallback`; `prepareRegistration(…, forceTee)` (§5.2) |
| `authenticator/AuthenticatorException.kt` | `StrongBoxRetry` → `StrongBoxFallback` |
| `provider/CreatePasskeyActivity.kt` | Second round on `StrongBoxFallback` (§5.2) |
| `provider/BiometricAuth.kt` | Optional `description` for `authenticate` and `authenticateMac` |
| `provider/ProviderErrors.kt` | `StrongBoxFallback` maps like `Internal` (it never reaches the user); `error_strongbox_retry` removed |
| `totp/TotpImporter.kt` | `PendingEntry` with secret, one alias, `strongBox`, `direct`; `importForCheck`, `selfTest`, `save`, `discard`; `importExported` by state; `importDirect`, `discardStrongBox`, `KeptKey` removed (§6) |
| `totp/TotpKeyStore.kt` | `import` unchanged; `softwareHmac` (§6.3) |
| `totp/TotpSettings.kt` | Only `cameraAsked` stays; switches, counters and the flow removed (§6.5) |
| `totp/StrongBoxRules.kt`, `test/…/StrongBoxRulesTest.kt` | Deleted |
| `ui/codes/CheckFlow.kt` | Simplified state machine (§7.1) |
| `ui/codes/AddCodeViewModel.kt` | Self-test after the prompt, Confirm/Cancel, link path, export wait (§7) |
| `ui/codes/CheckScreen.kt` | Confirm/Cancel, the StrongBox-failed line, focus on the code (§7.2) |
| `ui/codes/ScanResult.kt`, `ResultScreen.kt`, `CameraScreen.kt` | `ScanState.WaitingForStrongBox` (§7.4) |
| `ui/codes/CodesViewModel.kt` | `openWithCode`, `focusRow` (§8) |
| `ui/codes/CodeRow.kt`, `CountdownBar.kt`, `CodeListScreen.kt` | Bars on closed rows, semantics and focus (§8) |
| `ui/codes/CodesRoute.kt` | Link: no detail screen after save, the list with the open row (§7.3) |
| `ui/settings/SettingsScreen.kt` | *Key storage for codes* removed; *Hardware capabilities* added; banner slot (§9) |
| `ui/StrongBoxBanner.kt` (**new**) | The probe banner (§9.2) |
| `ui/MainActivity.kt` | Probe start, banner slot, link prompt, focus after the dialog, `onStop` rule, Settings wiring (§7, §9) |
| `AppContainer.kt` | `hardwareCapabilities`, `strongBoxProbe`; `TotpImporter` and `HardwareKeyStore` get the capabilities |
| `res/values*/strings.xml`, `i18n/TRANSLATION_KEYS.md` | §10 |
| `README.md` | §11 |

## 3. StrongBox states

### 3.1 Rules (T1)

```kotlin
enum class KeyKind { PASSKEY, HMAC_SHA1, HMAC_SHA256, HMAC_SHA512 }
enum class StrongBoxState { UNKNOWN, SUPPORTED, NOT_SUPPORTED }
enum class Outcome { PASSED, FAILED_FINAL, FAILED_TRANSIENT }

object CapabilityRules {
    /** M2: only an unknown state moves; a transient failure never moves it. */
    fun next(state: StrongBoxState, outcome: Outcome): StrongBoxState = when {
        state != UNKNOWN -> state
        outcome == PASSED -> SUPPORTED
        outcome == FAILED_FINAL -> NOT_SUPPORTED
        else -> UNKNOWN
    }
    /** M8 */ fun afterOsChange(state: StrongBoxState) = if (state == NOT_SUPPORTED) UNKNOWN else state
    /** M10 */ fun afterRetest(state: StrongBoxState) = UNKNOWN
    /** M4: StrongBox is tried while not NOT_SUPPORTED, on a phone with StrongBox. */
    fun triesStrongBox(hasStrongBox: Boolean, state: StrongBoxState) = hasStrongBox && state != NOT_SUPPORTED
    /** R1.4: a StrongBox failure while SUPPORTED is a hardware defect, logged at WARN. */
    fun isDefect(state: StrongBoxState, outcome: Outcome) = state == SUPPORTED && outcome != PASSED
}

fun KeyKind.Companion.of(alg: TotpAlgorithm): KeyKind   // SHA1 → HMAC_SHA1, …
```

`KeyKind.of` maps from `TotpAlgorithm`, which has no `android.*` import either.

### 3.2 `HardwareCapabilities` (T2)

```kotlin
class HardwareCapabilities(context: Context, osBuild: String = Build.FINGERPRINT) {
    val states: StateFlow<Map<KeyKind, StrongBoxState>>
    fun state(kind: KeyKind): StrongBoxState
    fun record(kind: KeyKind, outcome: Outcome, cause: String)   // synchronized; commit(); R1.7 log
    fun resetAll(cause: String)                                   // M10
    suspend fun awaitKnown(kinds: Set<KeyKind>, probeRunning: StateFlow<Boolean>): Boolean
}
```

- **Constructor:** reads the four states (an unreadable or unknown value reads as *unknown*) and `os_build`. If `os_build` differs from `osBuild`, it applies `afterOsChange` to every state, stores them and `osBuild` in one commit, and logs `Capabilities: OS changed; <KIND> not supported -> unknown` for each changed kind. A missing `os_build` (first start) is stored without a log.
- **`record`:** computes `next`; if the state changes, writes it and logs at INFO `Capabilities: <KIND> <old> -> <new> (<cause>)`. If `isDefect`, logs at WARN `Capabilities: StrongBox failed for supported <KIND> (<cause>); state kept`. A transient failure is logged at INFO with the state unchanged. `cause` is one of `probe`, `self-test`, `import`, `generation`.
- **`awaitKnown`** returns `true` as soon as no kind of `kinds` is *unknown*, and `false` when `probeRunning` is `false` and one still is (T11, R6.3). It suspends on the two flows; it never polls.
- A failed `commit()` is logged at WARN and the in-memory value is used for the rest of the run, as `TotpSettings` does.

### 3.3 Transient errors (T3)

```kotlin
internal fun transientInChain(e: Throwable, isTransient: (Throwable) -> Boolean?): Boolean  // pure, 6 levels
fun isTransient(e: Throwable) = transientInChain(e) { (it as? android.security.KeyStoreException)?.isTransientFailure }
fun outcomeOf(e: Throwable) = if (isTransient(e)) Outcome.FAILED_TRANSIENT else Outcome.FAILED_FINAL
```

A failed self-test without an exception is always `FAILED_FINAL` (M3).

## 4. The probe (M7, M8, M9; T4–T6)

`StrongBoxProbe(capabilities, cleanup: TotpKeyCleanup, hasStrongBox, scope)`:

- `start()`: idempotent per process; launches `run()`.
- `retest()`: `capabilities.resetAll("retest")`, then `run()`; while a run is active, the call waits for it under the `Mutex` and runs again.
- `progress: StateFlow<ProbeProgress?>` with `ProbeProgress(done: Int, total: Int)`; `null` while no run is active. `running: StateFlow<Boolean>` derives from it.
- `run()`: under the `Mutex`, `cleanup.done.await()`, takes the kinds that are *unknown* now; none → nothing. Without StrongBox: `record(kind, FAILED_FINAL, "probe")` for each, no key. Otherwise per kind, in enum order, on `Dispatchers.IO`:
  - **PASSKEY:** alias `kt_probe_ec_<random>`; `KeyGenParameterSpec` for P-256 signing, SHA-256, `setIsStrongBoxBacked(true)`, no user authentication; sign 32 random bytes with `SHA256withECDSA`; verify with the key's certificate's public key in software.
  - **HMAC_*:** alias `kt_probe_<alg>_<random>`; a `SecureRandom` secret of T5's length in a `TotpSecret`; `KeyProtection` with the digest, `setIsStrongBoxBacked(true)`, no user authentication; HMAC over 8 random bytes in hardware and in software (§6.3); compare; zero secret and outputs.
  - Pass → `PASSED`; mismatch → `FAILED_FINAL`; exception → `outcomeOf(e)`. Record with cause `probe`, and log the exception class, its `numericErrorCode` and whether it was transient. The alias is deleted in `finally`. `progress` counts up after each kind.
- A cancelled or crashed run leaves the remaining kinds *unknown*; `TotpKeyCleanup` deletes its leftover aliases at the next start.

## 5. Passkeys

### 5.1 Key generation (T7)

- `HardwareKeyStore(context, capabilities)`: `wantStrongBox = CapabilityRules.triesStrongBox(feature, capabilities.state(PASSKEY)) && !forceTee`. `generateCredentialKey(alias, challenge, forceTee = false)`.
- `runKeyGenerationAttempts`: the `isStrongBoxLevelFailure` parameter is removed; every exception of the no-challenge StrongBox attempt deletes the alias, calls `events.strongBoxFallback(e)` and continues with the TEE.
- `logEvents.strongBoxFallback(e)` logs as today and calls `capabilities.record(PASSKEY, outcomeOf(e), "generation")`. `attestedAttemptFailed` records nothing (R1.6).
- `KeyGenerationAttemptsTest` drops the "rethrows a non-level failure" case and gains "any StrongBox failure falls back".

### 5.2 Self-test and the second prompt (T8)

`Authenticator`:

- **Before the prompt:** `initSignature` failing on a new StrongBox key (any exception) → `record(PASSKEY, outcomeOf(e), "self-test")`, delete the key, and generate again with `forceTee = true` within the same `prepareRegistration`. A TEE failure stays `KeyGenerationFailed`.
- **After the prompt:** in `completeRegistration`, a failing `sign()` or a self-test that does not verify:
  - StrongBox key → `record(PASSKEY, FAILED_FINAL or outcomeOf(e), "self-test")`, delete, throw `AuthenticatorException(StrongBoxFallback)`;
  - TEE key → delete, `KeyGenerationFailed` (R2.5).
  A verified self-test of a StrongBox key → `record(PASSKEY, PASSED, "self-test")`.
- `prepareRegistration(options, client, forceTee = false)`; the exclusion check, the Welcome gate and the attestation decision run again for the second key, unchanged.

`CreatePasskeyActivity.register()`:

```
prepared = prepareRegistration(options, client)
loop (at most twice):
    authed = BiometricAuth.authenticate(…, description = if (second) prompt_strongbox_failed else null)
    try { json = completeRegistration(prepared, authed); break }
    catch (StrongBoxFallback) if (!second) { prepared = prepareRegistration(options, client, forceTee = true); second = true }
```

A cancel of the second prompt aborts the registration as any cancel does (the TEE key is deleted by `abortRegistration`). `GetPasskeyActivity` is unchanged.

## 6. TOTP keys

### 6.1 Where a key goes

`TotpImporter(…, capabilities, hasStrongBox)` replaces `totpSettings` and `StrongBoxRules` with `CapabilityRules.triesStrongBox(hasStrongBox, capabilities.state(KeyKind.of(alg)))`.

### 6.2 `PendingEntry` (T9)

```kotlin
class PendingEntry(
    val id: String,
    alias: String, level: SecurityLevel, strongBox: Boolean,   // the current key; var inside
    private var secret: TotpSecret?,                           // null once the self-test passed or it was discarded
    val issuer, userName, algorithm, digits, periodSeconds, channel, domain, imageUrl,
    val direct: Boolean,                                       // a link code (T12)
) {
    val alias: String; val level: SecurityLevel; val strongBox: Boolean
    val secretHeld: Boolean
    fun destroySecret()                                        // idempotent
}
```

- **`importForCheck(source, domain, direct)`**: Welcome gate and cleanup as today. StrongBox if `triesStrongBox`: alias `kt_<id>`; on a `STRONGBOX_FAILED` exception, `record(kind, outcomeOf(cause), "import")` and import into the TEE under the same alias. TEE failure → destroy the secret, delete, rethrow. The secret is **not** destroyed on success; it moves into the `PendingEntry`.
- Aliases: one per entry, `kt_<id>`. `strongBoxAlias`/`teeAlias` are removed; `TotpKeyCleanup` and `newId` use the single alias. Existing rows keep their stored alias, so nothing is migrated.

### 6.3 Self-test (T10)

`TotpImporter.selfTest(pending, hardwareMac: Mac, step: Long): SelfTest`

```kotlin
sealed interface SelfTest {
    class Passed(val code: String) : SelfTest
    data object RetryOnTee : SelfTest      // StrongBox failed; the TEE key exists now, prompt again
    data object Refused : SelfTest         // the TEE key failed; entry discarded
}
```

1. `hw = hardwareMac.doFinal(counterBytes(step))`; an exception is a failure with `outcomeOf(e)`.
2. `sw = TotpKeyStore.softwareHmac(secret, counterBytes(step))`: `Mac.getInstance(algorithm.jcaName).apply { init(secret) }.doFinal(…)`.
3. Equal (`MessageDigest.isEqual`) → on a StrongBox key `record(kind, PASSED, "self-test")`; `code = truncate(hw, digits)`; destroy the secret; `Passed(code)`.
4. Not equal or failed, on StrongBox → `record(kind, …, "self-test")`; delete the alias; import the held secret into the TEE under the same alias (`importForCheck`'s TEE path); `RetryOnTee`. A failing TEE import → `Refused`.
5. Not equal or failed, on the TEE → delete, destroy the secret, `Refused`.

`hw` and `sw` are zeroed in `finally`. Later codes of the same pending entry (after *Show new code*) are computed without a self-test, since the secret is gone.

### 6.4 Exports (M12)

`importExported(part, channel)`: for each TOTP entry, `kind = KeyKind.of(entry.algorithm)`; StrongBox if `capabilities.state(kind) == SUPPORTED && hasStrongBox`, with `kt_<id>`; a StrongBox exception → TEE import of the same secret (state unchanged by R1.4 unless a final error on an *unknown* state, which cannot occur after T11's wait); TEE otherwise. The caller guarantees no kind is *unknown* (§7.4). Logging as today, with the level.

### 6.5 Removed

`TotpSettings`: `failures`, `use`, `useStrongBox`, `usesStrongBox`, `setUseStrongBox`, `strongBoxImportFailed`, `recordRetry`, `recordStrongBoxAccepted`, `setSwitch`; `HardwareKeyStore` loses `keystore_prefs` with `strongbox_disabled`. No stored value is removed or read (M11). `StrongBoxRules`, `KeptKey`, `importDirect`, `discardStrongBox`, `withoutStrongBox` are deleted.

## 7. Adding a code

### 7.1 `CheckFlow`

```kotlin
data class CheckState(
    val code: ShownCode?, val expired: Boolean, val codeShown: Boolean,
    val strongBoxFailed: Boolean,          // R2.6: the line on the check screen and the prompt description
    val autoPromptDone: Boolean, val lastShownAt: Long?,
)
```

- `enter()`; `startsAutoPrompt` as today; `promptSucceeded`, `promptFailed`, `codeExpired`, `promptButton` as today.
- `retryOnTee(s)` → `strongBoxFailed = true, autoPromptDone = false, code = null` (the automatic prompt runs again).
- `confirmEnabled(s) = s.codeShown`; `confirmed(s): Save?`; `cancelled() = Discard`; `leave() = Discard`.
- `CheckKey`, `StrongBoxNotice`, `Retry`, `rejectedRetry`, `rejectedCancel`, `accepted` are removed.

### 7.2 Check screen (M13, R8, R11.4)

- The hint, then (while `strongBoxFailed`) one line `prompt_strongbox_failed` in the secondary container colour, then the code card as today, the backup reminder, **Confirm** (`code_confirm`, enabled by `confirmEnabled`) and **Cancel** (`cancel`, an `OutlinedButton`, always enabled).
- The code card's `Row` has a `FocusRequester`; when `state.code` changes from `null` to a code, the screen requests focus on it (T14). The code's semantics read `code_open_row_a11y` with the code, the time left and the name (§8.2).
- `promptCheck()` in `MainActivity` passes `description = prompt_strongbox_failed` while `strongBoxFailed`.

`AddCodeViewModel.codeShown(alias, generation, mac)`:

```
result = importer.selfTest(p, mac, step)          // on IO
Passed   → as today: shown code, lastShownAt; clipboard cleared by the caller
RetryOnTee → check = retryOnTee(check)            // the screen prompts again
Refused  → error code_error_selftest (toList = true); leave()
```

`accept()` → `confirm()`: `importer.save(p, lastShownAt)` (the single alias). `rejectRetry`, `rejectCancel` → `cancel()` (= `leave()`).

### 7.3 Links (M14, R9; T12)

- `dispatch` for a link `Totp` → `importForCheck(source, null, direct = true)` with the result screen at `ScanState.Importing`; the pending entry does not open the check screen (`CodesRoute` shows `CHECK` only for `!pending.direct`).
- `MainActivity` observes `addVm.pending`; a direct entry whose `CheckFlow.startsAutoPrompt` is true starts `promptCheck()`.
- `Passed` on a direct entry → `importer.save` at once, then `openAfterSave = OpenAfterSave(id, ShownCode)`, `received = null`, and `showAfterSave(id, NONE, offer, backup = true)` as today.
- A cancelled or failed prompt on a direct entry → `leave()` and the result screen `ScanState.Message(link_not_saved)`.
- `CodesRoute`'s `openAfterSave` effect no longer opens the detail screen; `MainActivity` calls `codesVm.openWithCode(id, code)` once the list holds the id, then `openedAfterSave()`. `openWithCode` sets `OpenRow.Code` like `codeShown`, touches the last use, and `MainActivity` calls `clearSoon()` on the clipboard (M17 of G7: a new code was shown).
- The after-save dialog shows on top of the list; `FLAG_SECURE` is on, because the row shows a code.

### 7.4 Exports (M12, R6; T11)

`importPartAwait` (all callers: camera, pictures, links):

```
kinds = part's TOTP entries' kinds
if (!capabilities.statesKnown(kinds)):
    sink(ScanState.WaitingForStrongBox); waiting = part
    known = capabilities.awaitKnown(kinds, probe.running)
    waiting = null
    if stale: destroy secrets; return Stale
    if (!known): destroy secrets; return PartResult.StrongBoxUnfinished
importer.importExported(part, channel)
```

- `leave()` destroys `waiting`'s secrets and clears it; the awaiting coroutine then finds itself stale and returns.
- `PartResult.StrongBoxUnfinished` → `ScanState.Message(export_strongbox_unfinished, reminder)`; the part is unmarked in the batch, so it can be scanned again.
- `ScanState.WaitingForStrongBox` renders a progress indicator with `export_waiting_strongbox`; no buttons; back leaves.

## 8. Codes list

### 8.1 Countdown on every row (M15; T13)

- `StepCountdownBar(periodSeconds, color)`: `var end by remember { stepEnd(now) }`; `LaunchedEffect(end) { delay(end - now); end = stepEnd(now) }`; draws `CountdownBar(end, period, color)`. `CountdownBar`'s linear animation updates every frame, which meets "at least once per second".
- `CodeRow`: with a key and not open → `StepCountdownBar(entity.periodSeconds, scheme.onSurfaceVariant.copy(alpha = 0.38f))`; open with a code → `CountdownBar` as today; destroyed or without a key → nothing. Ghost rows get the bar like any other row with a key.

### 8.2 TalkBack (M16; T14)

- **Time left:** `secondsLeft(expiresAt, now) = ceil((expiresAt − now) / 1000)`, pure in `totp/TotpCode.kt`; plurals `code_time_left`. Each row with a key holds a `secondsLeft` state updated by the same loop at each second boundary.
- **Open row:** `OpenContent` uses `clearAndSetSemantics { contentDescription = code_open_row_a11y(code_a11y(digits), time left, name) }`; the copy and "…" controls keep their own nodes after it. On an open trashed row, `code_ghost_warning` is shown above the code but read last, after the name, by an empty node below the code that carries it; the shown text has no semantics. The warning stays its own string, so no translation combines it with `code_open_row_a11y`.
- **Closed row:** its merged content gains the time left as its last part (`stateDescription` is not used, because TalkBack announces state changes of the focused node).
- **Focus:** `CodesViewModel.focusRow: StateFlow<String?>`; `codeShown` and `openWithCode` set it to the row's id; `CodeRow` with that id requests focus on its clickable `Row` through a `FocusRequester` and calls `focusConsumed()`. While the after-save dialog is shown, the request waits; *OK* in the dialog (`afterSaveAnswered`) sets it again for the saved row, open or closed (R11.6).
- **Expiry:** closing the row announces nothing.

## 9. Settings and banner

### 9.1 *Hardware capabilities* (M10, R7)

- `SettingsScreen` drops `useStrongBox`, `onUseStrongBoxChange`, `keyStorageExplained`, `onToggleKeyStorageExplained`, the *Key storage for codes* section and `disabledLabelColor`; gains `capabilities: Map<KeyKind, StrongBoxState>`, `probeRunning: Boolean`, `onRetest`, `hardwareExplained`, `onToggleHardwareExplained`, `banner`.
- The section, last, after *Start view*: `SettingsSection(settings_hardware_heading, …, explanation = settings_hardware_explanation)`; controls: four rows, label (`nav_passkeys`, then `hardware_kind_codes` with `algorithm_sha1/256/512`) and state: where new keys of that kind go, `security_level_strongbox` (*StrongBox*) for *supported* and `security_level_tee` (*TEE*) for *not supported*, so no state reads as if the kind did not work; `hardware_state_unknown`, or `hardware_state_testing` for an *unknown* kind while the probe runs, each row merged for TalkBack; then an `OutlinedButton` `hardware_retest` with `contentDescription = hardware_retest_a11y`, disabled while the probe runs. Never disabled by `totpEnabled`.
- `MainActivity`: `hardwareExplained` hoisted like the others; `onRetest = { strongBoxProbe.retest() }` on the app scope.

### 9.2 Banner (M9; T15)

`StrongBoxBanner(progress: ProbeProgress?)`: while `progress != null` and any state is *unknown*, a `secondaryContainer` card with `strongbox_probe_banner` (`done + 1`, `total`) and a determinate `LinearProgressIndicator`; a polite live region so TalkBack hears it once. `MainActivity` composes it into the `offCard` slot of the Passkeys and Codes lists (above the card) and passes it to `SettingsScreen` as `banner`.

`MainActivity.onCreate` calls `container.strongBoxProbe.start()` after `totpKeyCleanup.start()`.

## 10. Texts

All changes follow `keltkey-i18n.md`: `values/strings.xml`, `i18n/TRANSLATION_KEYS.md` (English text and context) and all 34 catalog folders in the same change.

| Key | English | Context (summary) |
|---|---|---|
| `prompt_strongbox_failed` | StrongBox failed for this key. Confirm again so that the key is protected by the TEE instead. | Description line of the second biometric prompt (passkey and code) and line on the check screen; StrongBox and TEE untranslated |
| `code_confirm` | Confirm | Check-screen button that saves the code; button verb form |
| `code_error_selftest` | This phone's hardware computed a wrong code, so KeltKey did not add it. | Message after the TEE key failed its self-test |
| `export_waiting_strongbox` | Waiting for the StrongBox test… | Result and camera screen while an export waits for the probe |
| `export_strongbox_unfinished` | The StrongBox test could not finish, so KeltKey added nothing from this QR code. Add it again later. | Result and camera screen when the probe ended without a result |
| `link_not_saved` | The code was not saved. Open the link again to add it. | Result screen after a link code's prompt was cancelled |
| `code_time_left` (plurals) | one: %d second left · other: %d seconds left | TalkBack, after the code on the open row and last on a closed row |
| `code_open_row_a11y` | %1$s, %2$s, %3$s | TalkBack description of the open row: `code_a11y`, `code_time_left`, the name; translators may change the separators |
| `strongbox_probe_banner` | Testing StrongBox support: %1$d of %2$d | Banner text; %1$d the kind being tested, %2$d all kinds of this run |
| `settings_hardware_heading` | Hardware capabilities | Settings section header |
| `settings_hardware_explanation` | %1$s tests which kinds of keys this phone's security chip (StrongBox) can keep. New keys go into StrongBox where it is supported and are otherwise protected by the phone's trusted execution environment (TEE). %1$s also checks every new passkey and code, and tests again after an Android update. Existing keys stay where they are. | Section explanation; `product_name` |
| `hardware_kind_codes` | Codes (%1$s) | Row label; %1$s `algorithm_sha1` etc. |
| `hardware_state_unknown` / `_testing` | Not tested yet / Testing… | Row state while the kind is *unknown*; the known states show the non-translatable `security_level_strongbox` / `security_level_tee` |
| `hardware_retest` | Retest | Button; German *Neu testen* |
| `hardware_retest_a11y` | Test StrongBox support again | TalkBack label of the button |

**Removed:** `error_strongbox_retry`, `code_accepted`, `code_rejected_retry`, `code_rejected_retry_subtext`, `code_rejected_cancel`, `settings_key_storage_heading`, `settings_strongbox_explanation`, `strongbox_off_import_failed`, `strongbox_off_rejected`.

**Context only:** `security_level_strongbox` and `security_level_tee` (also the row states of *Hardware capabilities*), `cancel` (now also the check screen's *Cancel*), `code_a11y` (now inserted into `code_open_row_a11y`), `nav_passkeys` (also a row label of *Hardware capabilities*), `algorithm_sha1/256/512` (also inserted into `hardware_kind_codes`).

## 11. README

- *TOTP codes* and *Security model*: the self-test, the four states, the probe, *Retest*; the secret lives until the self-test passed (replacing "until StrongBox and the TEE have imported it").
- *Screens*: the add-code graph with *Confirm* / *Cancel*, the second prompt, the link path to the open row; the Settings sections.
- *Maintainer-verified checks*: checks 208–226 of this spec's device test; the notes on checks 8, 133, 135, 165, 168, 180, 182, 185–187 and 204 that this change made their wording outdated, per the spec conventions.

## 12. Unit tests

| Test | Covers |
|---|---|
| `StrongBoxStatesTest` (**new**) | `next` for every state × outcome; `afterOsChange`; `afterRetest`; `triesStrongBox`; `isDefect`; `transientInChain` (depth, null, nested) |
| `KeyGenerationAttemptsTest` | Any StrongBox failure falls back; attested failure retries the level; TEE failure throws |
| `CheckFlowTest` | Rewritten for §7.1: auto prompt, `retryOnTee` re-prompts, Confirm enabled only after a code, expiry |
| `TotpCodeTest` | `secondsLeft` at the boundaries |
| `StrongBoxRulesTest` | Deleted with `StrongBoxRules` |
| `TranslationCatalogTest` | Unchanged; it fails on a missing key or folder |

## 13. Verified and unverified assumptions

- **Verified:** minSdk is 34, so `KeyStoreException.isTransientFailure()` (API 33) is always available. StrongBox only has to support HMAC-SHA256 (Android Keystore docs); the Pixel 7 accepts SHA-1 and SHA-256 imports and refuses SHA-512 (G1i device check 187).
- **Unverified, checked on the device:** a second `BiometricPrompt` inside one Credential Manager create request (check 213, with T16); TalkBack following the `FocusRequester` after the prompt and not re-reading the changing time left (checks 222–224); the exception the Titan M2 throws for a refused SHA-512 import, and whether it counts as final (check 210, logcat). If the SHA-512 refusal turns out to be transient, the probe would leave SHA-512 *unknown* at every start and exports of SHA-512 codes would never start; check 210 decides whether the design needs a rule for it.
