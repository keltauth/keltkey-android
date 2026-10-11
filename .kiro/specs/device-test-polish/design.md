# KeltKey — Goal 1a design: polish from the first device test

Related: [requirements](requirements.md) ("R*n*") · [device-test checklist](device-test.md) · [Goal 1 design](../on-device-passkeys/design.md) ("G1 §*n*") · [Goal 1 device test](../on-device-passkeys/device-test.md) · [roadmap](../../../ROADMAP.md) item 1a

## 1. Overview

Goal 1a makes three small, independent changes to the Goal 1 app, plus tests and docs:

1. **`credProps`.** `CreationOptions.parse` records whether the RP asked for `credProps`. `ResponseJson.registration` then puts `{"credProps": {"rk": true}}` into `clientExtensionResults` (§4).
2. **Sign counter in the list.** The counter is already stored in `credentials.sign_count` and raised atomically on every assertion. `CredentialListScreen` only has to show `CredentialEntity.signCount`. There is no Room schema change and no migration (§5).
3. **Entry icon.** `KeltKeyCredentialProviderService` calls `setIcon(Icon.createWithResource(this, R.mipmap.ic_launcher))` on every `PublicKeyCredentialEntry` and on the `CreateEntry` (§6).

Nothing in the WebAuthn/CBOR codec, key generation, caller verification, the error mapping or the database changes. `versionCode` stays at 2 (§7).

## 2. Technology stack

Unchanged from G1 §2 (locked): Kotlin, Compose/Material 3, AGP 9.4.1, `androidx.credentials:credentials:1.6.0`, Room 2.8.5, platform `org.json` in production code, JUnit 4.13.2.

**One addition, test classpath only:** `org.json:json:20240303` as `testImplementation`. The `org.json` classes in `android.jar` are stubs that throw `RuntimeException("Stub!")` in JVM unit tests. The Maven artifact puts a real implementation of the same API (`JSONObject`, `JSONArray`, `opt`, `put`, `has`, `isNull`, `length`) on the test classpath, ahead of the stub `android.jar`. That lets `CreationOptions` and `ResponseJson` be unit-tested (R4.1). The APK is unchanged: it keeps using the platform `org.json`.

Known differences between the two implementations, which the tests must avoid relying on:
- Android escapes `/` as `\/` in `toString()`. Tests parse the output and compare values, never raw strings.
- The Maven version throws on duplicate keys, while Android keeps the last value. Test inputs have no duplicate keys.

Catalog entries in `gradle/libs.versions.toml`: under `[versions]` add `orgJson = "20240303"`; under `[libraries]` add `json = { group = "org.json", name = "json", version.ref = "orgJson" }`. In `app/build.gradle.kts`, add `testImplementation(libs.json)` next to `testImplementation(libs.junit)`.

## 3. Files to change

| File | Change |
|---|---|
| `app/src/main/java/net/keltsch/keltkey/webauthn/json/CreationOptions.kt` | New field `credPropsRequested: Boolean`, parsed in `parse` (§4.2) |
| `app/src/main/java/net/keltsch/keltkey/webauthn/json/ResponseJson.kt` | `registration(..., credPropsRequested: Boolean)`; `envelope(..., clientExtensionResults: JSONObject)` (§4.3) |
| `app/src/main/java/net/keltsch/keltkey/authenticator/Authenticator.kt` | `completeRegistration` passes `prepared.options.credPropsRequested` to `ResponseJson.registration`, and the existing "registered" INFO line gains `credProps=<bool>` (§4.3, §8) |
| `app/src/main/java/net/keltsch/keltkey/ui/credentials/CredentialListScreen.kt` | One `Text` line in `CredentialCard` (§5.2) |
| `app/src/main/res/values/strings.xml` | New string `sign_count` (§5.2) |
| `app/src/main/java/net/keltsch/keltkey/provider/KeltKeyCredentialProviderService.kt` | `setIcon(...)` on both entry builders (§6) |
| `gradle/libs.versions.toml`, `app/build.gradle.kts` | Test-only `org.json` dependency (§2) |
| `app/src/test/java/net/keltsch/keltkey/webauthn/json/CreationOptionsTest.kt`, `ResponseJsonTest.kt` | New tests (§8.1) |
| `README.md` | Test-command comment and three new device checks (§9) |

Not changed: `CredentialEntity.kt`, `CredentialDao.kt`, `CredentialRepository.kt`, `KeltKeyDatabase.kt`, `app/schemas/net.keltsch.keltkey.data.KeltKeyDatabase/1.json`, `CredentialListViewModel.kt`, everything in `webauthn/` outside `json/`, `CreatePasskeyActivity.kt`, `GetPasskeyActivity.kt`.

## 4. `credProps` (R1)

### 4.1 Decision: return it only when requested

WebAuthn L3 §10.1.3 defines `credProps` as a **client** extension. The browser normally produces its output, and client extension outputs are meant to appear only for extensions the RP requested. On Android, Chrome hands the creation JSON (including `extensions`) to the provider through Credential Manager. Chrome then uses the provider's response JSON, including `clientExtensionResults`, as the credential it returns to the page. This matches the Goal 1 device test: webauthn.io requests `credProps` by default and showed "unknown discoverability" because KeltKey's `clientExtensionResults` was `{}`. So the provider has to produce the output. Neither the Android framework nor androidx.credentials reads it.

Options considered:
- **Always return `credProps: {rk: true}`.** This works with webauthn.io and most RPs, but it is not WebAuthn-correct. Strict RP libraries can reject extension outputs nobody asked for. For example, java-webauthn-server 1.x checks that client extension outputs are a subset of the requested extensions unless `allowUnrequestedExtensions` is set. Rejected.
- **Return it only when `extensions.credProps === true` (chosen).** This is the spec behaviour. It fixes the webauthn.io finding because webauthn.io asks for it, and no RP that did not ask is affected. Chrome and Android do not need the output unconditionally: an RP that did not request `credProps` never reads it.

`rk` is always `true`. Every KeltKey credential is stored and listed as discoverable (G1-R4.4, G1 §12.1), even when the RP sets `residentKey: "discouraged"`. `credProps.rk` must describe what was actually created (R1.3). `authenticatorSelection` is still not parsed.

Assumptions, checked on the device (§8.3): (a) Chrome forwards `extensions.credProps` in the request JSON it hands to the provider, and (b) Chrome forwards the provider's `clientExtensionResults.credProps` to the page unchanged. The registration INFO log line records the parsed flag (§4.3), so a failed device check can be attributed: `credProps=false` means (a) failed, and `credProps=true` means (b) failed. The maintainer records which case occurred in this spec's device-test notes. The code stays as designed, because it is correct per spec. If (b) failed, that does not change this. If (a) failed, it would reopen the rejected "always return" option as a follow-up decision, not as part of 1a.

### 4.2 Parsing (`CreationOptions`)

Add a last constructor parameter `val credPropsRequested: Boolean`, with the KDoc "true when `extensions.credProps` is JSON `true`". In `parse`, after `attestation`:

```kotlin
// Lenient: an extension KeltKey does not otherwise process must never fail a registration.
val credPropsRequested = (root.opt("extensions") as? JSONObject)?.opt("credProps") == true
```

Pass it as the last argument of the `CreationOptions(...)` constructor call. `peekRpId` is unchanged.

Validation rules for `extensions` (external input, untrusted; G1 §7):

| Input | Result |
|---|---|
| `extensions` absent or `null` | `credPropsRequested = false` |
| `extensions` not an object (string, array, number, boolean) | `false`; no error, no log |
| `extensions` object without `credProps`, or with other members only | `false`; other members are ignored, as before |
| `credProps` is JSON `true` | `true` |
| `credProps` is `false`, `null`, a string (`"true"`), a number or an object | `false` |

The overall JSON size limit (64 KiB, `JsonInput.parseObject`) already bounds `extensions`. The decision is lenient on purpose and differs from the strict `optString`/`optArray` helpers. WebAuthn says clients and authenticators ignore extensions they do not understand. Optional, display-only metadata must not turn a working registration into a `DataError`, so `credProps` is optional and failure-free (R1.4). Rejecting a malformed `extensions` would add a failure mode with no security benefit: nothing security-relevant depends on it.

**Ownership:** `CreationOptions` owns the "requested?" decision, because all request-JSON interpretation lives in `webauthn.json`. `ResponseJson` owns the output shape. `Authenticator` only forwards the flag.

### 4.3 Emission (`ResponseJson`, `Authenticator`)

`ResponseJson`:

```kotlin
fun registration(
    credentialId: ByteArray,
    clientDataJson: ByteArray,
    attestationObject: ByteArray,
    authenticatorData: ByteArray,
    publicKey: PublicKey,
    credPropsRequested: Boolean,
): String {
    ... // response object unchanged
    val extensions = JSONObject()
    // All KeltKey credentials are discoverable (requirements R1.3).
    if (credPropsRequested) extensions.put("credProps", JSONObject().put("rk", true))
    return envelope(id, response, extensions).toString()
}

fun assertion(...): String = ... envelope(Base64Url.encode(credentialId), response, JSONObject()).toString()

private fun envelope(id: String, response: JSONObject, clientExtensionResults: JSONObject) = JSONObject()
    ... // id, rawId, type, authenticatorAttachment, response unchanged
    .put("clientExtensionResults", clientExtensionResults)
```

`Authenticator.completeRegistration` changes in two places:
- The existing `ResponseJson.registration(...)` call gets the extra last argument `prepared.options.credPropsRequested`.
- The existing INFO line directly above it gains the flag. This is not a new log line:

```kotlin
Log.i(
    TAG,
    "Authenticator: registered ${credentialId.take(8)} for ${row.rpId} (${key.securityLevel}), " +
        "credProps=${prepared.options.credPropsRequested}",
)
```

Nothing else changes. Authenticator data (and so the signed bytes, the attestation object and the codec) is untouched (R1.5).

## 5. Sign counter in the list (R2)

### 5.1 Storage check: no schema change, no migration

The design was checked against the current code:
- `CredentialEntity.signCount: Long` maps to column `sign_count INTEGER NOT NULL`. It is already in `1.json`.
- `CredentialDao.incrementSignCount` runs `UPDATE … SET sign_count = sign_count + 1 WHERE credential_id = :id AND sign_count < 4294967295`. `CredentialRepository.nextSignCount` runs it in `withTransaction` and re-reads the value.
- `Authenticator.prepareAssertion` calls `nextSignCount` on every sign-in, before the prompt. The device test confirmed 1 → 2.
- `CredentialDao.observeAll()` (`SELECT * FROM credentials …`) already returns full entities, including `signCount`, to `CredentialListViewModel` through `CredentialItem.entity`.

So the UI can read the counter directly. `KeltKeyDatabase` stays at `version = 1`, no `Migration` is added, and `app/schemas/.../1.json` must stay byte-identical. The build regenerates it from the unchanged entity, and `git diff --exit-code app/schemas` checks this (§8.2).

The list updates without a restart (R2.3). The service, both provider activities and `MainActivity` run in the default process and share the one `KeltKeyDatabase` from `AppContainer`. Room's `InvalidationTracker` re-emits `observeAll()` after the `UPDATE`. Also, `stateIn(WhileSubscribed(5_000))` re-queries when the list screen collects again after the app returns to the foreground. No ViewModel change is needed.

Semantics shown: the value is the last counter KeltKey handed out. A sign-in whose biometric prompt was cancelled still raised it (G1 §12.3 step 7.3), so the value can be higher than the number of successful sign-ins. That is why the label is "Sign counter", not "Sign-ins". At the uint32 cap it shows 4294967295.

### 5.2 UI

`strings.xml`, in the *Credential list* group after `last_used_on`:

```xml
<string name="sign_count">Sign counter: %1$s</string>
```

`CredentialCard` (`CredentialListScreen.kt`), directly after the "Last used" `Text`, for every row (including broken ones, R2.2):

```kotlin
Text(
    stringResource(R.string.sign_count, e.signCount.toString()),
    style = MaterialTheme.typography.bodySmall,
)
```

The string uses `%1$s` with `Long.toString()`, not `%1$d`. `String.format` (which `stringResource` uses) formats `%d` with the locale's digits, for example Arabic-Indic digits in `ar-EG`. `Long.toString()` always gives ASCII decimal digits with no grouping separators. So the value matches what RP debug pages show as `signatureCounter` in every locale.

## 6. KeltKey icon on selector entries (R3)

androidx.credentials 1.6.0 has `PublicKeyCredentialEntry.Builder.setIcon(icon: android.graphics.drawable.Icon)` and `CreateEntry.Builder.setIcon(icon: Icon?)`. If `setIcon` is not called, `PublicKeyCredentialEntry.Builder.build()` uses the library's generic `adx_ic_passkey` drawable (`androidx.credentials.R.drawable.adx_ic_passkey`). That is the icon seen on the sign-in entries in the device test. `CreateEntry` has no library default icon: without `setIcon` its icon is null, and the system sheet chooses what to show. The device test did not record what the create entry looked like. Setting the icon makes the logo explicit there too (R3.2).

Icon source: `Icon.createWithResource(this, R.mipmap.ic_launcher)` (`android.graphics.drawable.Icon`; `this` is the service `Context`).
- `R.mipmap.ic_launcher` is the adaptive icon (`#E3E4EE` background, which was chosen to match the Pixel passkey sheet in #9, plus the logo foreground). The system UI loads it from KeltKey's package and masks it like the launcher icon. Because it is created from the `Context`, it resolves inside `net.keltsch.keltkey.dev` in debug builds (R3.3).
- Rejected: `R.drawable.ic_launcher_foreground` on its own. The logo sits inside the 108 dp adaptive canvas with 18 dp padding, so it would look tiny and have no background. Rejected: the monochrome layer, because how the sheet would tint it is unknown. Rejected: a new bitmap, because R3.3 rules out new artwork.

Changes in `KeltKeyCredentialProviderService`:
- `onBeginCreateCredentialRequest`: `CreateEntry.Builder(getString(R.string.app_name), PendingIntents.create(this)).setDescription(...).setIcon(Icon.createWithResource(this, R.mipmap.ic_launcher)).build()`.
- `entriesFor`: create `val icon = Icon.createWithResource(this, R.mipmap.ic_launcher)` once per call, next to `unnamed`. Add `.setIcon(icon)` to the `PublicKeyCredentialEntry.Builder` chain before `.build()`. One `Icon` per request is enough: the library only writes it into each entry's slice.
- Do **not** call `setDefaultIconPreferredAsSingleProvider`. Its default (`false`) keeps the custom icon even when KeltKey is the only provider with entries.
- Add `import android.graphics.drawable.Icon`.

The manifest's service `android:icon` (provider list in settings) is already `@mipmap/ic_launcher`, so it needs no change.

## 7. versionCode decision

The history shows that version bumps are separate `chore` PRs, not part of feature work:
- Goal 1 (#4) introduced `versionCode = 1`.
- The user-visible icon changes #5 and #7 did not bump it.
- #8 (`chore/version-code-2`, commit "chore: bump versionCode to 2") changed only that line.
- The user-visible #9 again did not bump it.

So the established convention is *not* to bump in a feature PR. This change leaves `versionCode = 2` and `versionName = "0.1.0"` as they are (R4.4). `adb install -r` accepts the same versionCode, so test installs still update. The maintainer can bump it in a separate chore PR when releasing.

## 8. Error handling and testability

**New failure modes: none.**
- `CreationOptions.parse`: the `extensions` read uses `as?` and `opt`, which do not throw, so no new exception path exists (§4.2).
- `ResponseJson`: `JSONObject.put` with a non-null key and a `Boolean` or `JSONObject` value cannot throw. Any unexpected exception would surface through the existing `Authenticator.completeRegistration` path as `Internal` → `CreateCredentialUnknownException`, logged at ERROR (G1 §12.4). `ResponseJson.registration` runs after the insert has set `ok = true`, so the key and row would remain as a credential the RP never received. The user can delete it from the list. This is the same behaviour as Goal 1 today, and this change adds no new way to reach it.
- `Icon.createWithResource` only stores the package and resource ID; it loads nothing and cannot fail at build time. If the system UI ever failed to load it, that happens in the system process and does not affect KeltKey's result. No logging is added.
- The counter `Text`: a pure read of a non-null `Long`.

No new log lines. The existing registration INFO line in `Authenticator.completeRegistration` gains `credProps=<bool>` (§4.3), so the `credProps` device check can be diagnosed (§4.1, §8.3). The flag is not sensitive: it only says whether the RP asked for an extension. The logging policy of G1 §12.4 is otherwise unchanged.

### 8.1 JVM unit tests (`app/src/test/java/net/keltsch/keltkey/webauthn/json/`, JUnit 4)

Base creation JSON:
`{"challenge":"AQID","rp":{"id":"example.com","name":"Example"},"user":{"id":"AQ","name":"alice","displayName":"Alice"},"pubKeyCredParams":[{"type":"public-key","alg":-7}]}`. Each case adds or replaces `extensions`.

| Test class | Cases |
|---|---|
| `CreationOptionsTest` | `extensions: {"credProps": true}` → `credPropsRequested == true`. → `false` for each of: no `extensions`; `extensions: null`; `{}`; `{"credProps": false}`; `{"credProps": "true"}`; `{"credProps": 1}`; `{"credProps": {}}`; `{"prf": {}}`; `extensions: "x"`; `extensions: []`. All of these parse without exception. A regression check that the existing fields still parse: `rpId == "example.com"`, `userName == "alice"`, `excludeCredentialIds` empty, `requestedAttestation == NONE`. |
| `ResponseJsonTest` | Use a P-256 key from JCA `KeyPairGenerator("EC")` with `ECGenParameterSpec("secp256r1")` and fixed small byte arrays. `registration(..., credPropsRequested = true)`: parse the output with `JSONObject`; `clientExtensionResults` has exactly one key, `credProps`, which has exactly one key, `rk`, with value `true`. `credPropsRequested = false`: `clientExtensionResults.length() == 0`. `assertion(...)`: `clientExtensionResults.length() == 0`. Both: `id == rawId`, `type == "public-key"`, `authenticatorAttachment == "platform"`. |

`CreationOptions` imports only `org.json`, `authenticator.AuthenticatorException`/`invalidRequest` and `webauthn.*`, and `RpIdValidator` uses only `java.util.Locale`. These have no `android.*` dependencies, so they run on the JVM once the test-only `org.json` is present.

### 8.2 Build verification

Run `./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug`, then `git diff --exit-code app/schemas` (R2.4, acceptance criterion 6). Lint runs with the AGP defaults (`abortOnError = true`, no baseline, no `lint { }` block). A "newer version available" warning for `org.json` is expected and acceptable: keep the pinned `20240303`.

The sandbox has no Android SDK. Install it outside the repo exactly as in Goal 1 tasks.md task 1 (`/projects/android-sdk`, `platforms;android-37.0`, `build-tools;37.0.0`, `platform-tools`) and write a gitignored `local.properties`.

### 8.3 Maintainer device checks (cannot run in the sandbox)

Run these on the Pixel 7 with the dev build, after installing over the Goal 1 build with `adb install -r` (the existing database is kept):
1. Register on https://webauthn.io in Chrome. The result shows the credential as discoverable, not "unknown discoverability" (R1). If webauthn.io still shows "unknown discoverability", run `adb logcat -s KeltKey` during the registration. Record whether the "Authenticator: registered …" line says `credProps=true` (Chrome dropped KeltKey's output) or `credProps=false` (Chrome did not forward the extension, or webauthn.io did not request it).
2. Existing and new passkeys show "Sign counter: N" in KeltKey. After one more sign-in, the value is N+1 when you return to the app (R2).
3. The sign-in sheet shows the KeltKey logo on KeltKey entries instead of the generic passkey icon. The "Save another way" list shows it on the KeltKey create entry, which had no app-set icon before (§6) (R3).

The maintainer records the results in `.kiro/specs/device-test-polish/device-test.md`, in the style of the Goal 1 file.

## 9. README

- Change the line-40 comment to `# runs the JVM unit tests (WebAuthn/CBOR encoding, request/response JSON)`.
- Under *Maintainer-verified checks*, add three items as `⬜ … *Not run yet.*`:
  - 12: webauthn.io shows KeltKey passkeys as discoverable (`credProps`);
  - 13: the KeltKey list shows each passkey's sign counter, and it rises by 1 per sign-in;
  - 14: KeltKey entries in the system passkey sheet show the KeltKey logo.
- Leave check 3's text as is. It still describes how to see the counter on the RP side.

## 10. Deviations and backlog

- **Deviation from G1-R15.2 / G1 §13.1** ("codec only" unit tests): the `webauthn.json` layer gets its first JVM tests, made possible by the test-only `org.json` (§2). The production codec rule (no `org.json` inside `webauthn/` outside `json/`) is unchanged.
- **Backlog:**
  - AAGUID entry in the community AAGUID list (the "Provider name: (Unavailable)" finding);
  - other extensions;
  - a versionCode bump as a separate chore PR.
- ROADMAP 1a is marked ✅ on implementation; the device checklist in [device-test.md](device-test.md) stays open until the maintainer runs it.

## 11. Responses to the design review

All four findings from the round-1 design review (MEDIUM: credProps diagnosability; NITs: `adx_ic_passkey` name, `CreateEntry` baseline, locale digits) are addressed. None is backlogged or ignored.

| # | Severity | Response |
|---|---|---|
| 1 | MEDIUM | **Addressed.** The existing "registered" INFO line in `Authenticator.completeRegistration` now ends with `credProps=${prepared.options.credPropsRequested}` (§4.3). §3, §4.1 and §8 are updated to match. §8.3 check 1 tells the maintainer to read `adb logcat -s KeltKey` and record `credProps=true` or `credProps=false` if the check fails. This does not change the "no new log lines" rule, and the flag is not sensitive. |
| 2 | NIT | **Addressed.** §6 now names the library default `adx_ic_passkey`. |
| 3 | NIT | **Addressed.** §6 now states that `CreateEntry` has no library default icon. §8.3 check 3 describes the baseline for each entry type. |
| 4 | NIT | **Addressed.** §5.2 now uses `Sign counter: %1$s` with `e.signCount.toString()`, so the digits are ASCII in every locale. R2.1 states the ASCII-digit requirement explicitly. |
