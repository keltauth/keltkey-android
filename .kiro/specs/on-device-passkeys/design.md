# KeltKey — Goal 1 design: on-device passkey provider

Related: [requirements](requirements.md) · [tasks](tasks.md) · [research report](../../../docs/research/android-credential-provider.md) ("research"; Q and risk numbers below refer to it). Deviations from the research are listed in §15. "R*n*" references point to requirements in requirements.md.

Roadmap numbering: Goal 0 = coexistence pre-investigation (done), **Goal 1 = on-device passkeys (this design)**, Goal 2 = `android-key` attestation (immediately next), Goal 3 = security key for a computer, Goal 4 = password provider.

## 1. Overview

KeltKey becomes a Credential Manager **passkey-only provider** for Android 14+ (minSdk 34). When a website (via a privileged browser such as Chrome) or a native app asks to create or use a passkey, Android binds `KeltKeyCredentialProviderService` for the fast query phase. If the user picks KeltKey in the system sheet, one of two short-lived activities runs the selection phase:

1. verify the caller and settle `clientDataHash`,
2. generate or load a non-extractable EC P-256 key in Android Keystore (StrongBox, falling back to TEE; software keys are refused),
3. show a BiometricPrompt bound to that key through a `CryptoObject`,
4. sign,
5. return WebAuthn JSON.

Credential metadata lives in a Room database. It is never backed up and never encrypted with an auth-bound key, so the query phase can list credentials without UI. A small Compose app handles onboarding (enable KeltKey as an *Additional service*, data-loss warnings) and lists and deletes credentials.

The WebAuthn/CBOR codec is pure Kotlin with no `android.*` imports. It is the only part covered by JVM unit tests. Goal 1 emits `none` attestation only, but the create flow is built so that `android-key` attestation can be added next without restructuring (§11).

**Goal 1 acceptance criteria** (summary of requirements.md; tests are listed in §13):
1. `./gradlew :app:assembleDebug` and `./gradlew :app:testDebugUnitTest` succeed from a clean checkout once the Android SDK is installed (R15).
2. On an Android 14+ device with a screen lock, KeltKey appears under *Additional services*. A passkey can be registered and used at https://webauthn.io in Chrome (R1, R10).
3. Registered credentials report flags UP=1, UV=1, BE=0, BS=0, `fmt: "none"`, alg -7, and the AAGUID from §8.1. The sign counter increases on every assertion (R4, R5, R6).
4. The app lists credentials with rpId, user, security level, created and last-used dates, and can delete them after a confirmation. Deleting removes both the database row and the Keystore key (R12).
5. The app never produces a SOFTWARE-level credential. It does not handle password requests and has no backup (R1, R2, R9).
6. The debug APK has the applicationId `net.keltsch.keltkey.dev` and the label "KeltKey Dev". It is signed with the dev key when all four `KELTKEY_DEV_*` env vars are set, otherwise with the default debug key. If only some of them are set, the build fails (R13).
7. `.github/workflows/build-apk.yml` runs `assembleDebug testDebugUnitTest lintDebug` on push to main, on pull requests and on manual dispatch, with `contents: read` only. It uploads the debug APK and the reports, and contains no `${{ }}` inside `run:` blocks (R14).

## 2. Technology stack (locked)

| Item | Choice |
|---|---|
| Language / UI | Kotlin, Jetpack Compose, Material 3 |
| Build | Gradle **9.8.1** wrapper (committed: `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.{jar,properties}` with `distributionSha256Sum`), Kotlin DSL, version catalog `gradle/libs.versions.toml` |
| Android Gradle Plugin | **9.4.1** (min Gradle 9.6.0, supports API ≤ 37). AGP 9 has **built-in Kotlin**: do **not** apply `org.jetbrains.kotlin.android` |
| Kotlin | **2.4.21**. Version is pinned by applying `org.jetbrains.kotlin.plugin.compose` 2.4.21 |
| KSP (Room compiler) | `com.google.devtools.ksp` **2.3.12** |
| SDK levels | `minSdk = 34`, `compileSdk = 37`, `targetSdk = 37` |
| JVM target | Java/Kotlin target 17 (`compileOptions` + `kotlin { compilerOptions { jvmTarget = JVM_17 } }`). No toolchain auto-provisioning. The sandbox runs Gradle on JDK 25; this works with Gradle 9.8 |
| Libraries | `androidx.credentials:credentials:1.6.0`; `androidx.biometric:biometric:1.1.0`; `androidx.room:room-runtime`/`room-ktx`/`room-compiler` **2.8.5** plus the Room Gradle plugin 2.8.5 (schema export); `androidx.fragment:fragment-ktx:1.9.1`; `androidx.activity:activity-compose:1.13.0`; `androidx.core:core-ktx:1.19.1`; `androidx.lifecycle:lifecycle-viewmodel-compose` and `lifecycle-runtime-compose` **2.11.0**; Compose BOM **2026.09.00** (`ui`, `ui-tooling-preview`, `material3`, `material-icons-core`; `ui-tooling` as debugImplementation); `org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0` |
| Test | `junit:junit:4.13.2` (`testImplementation` only) |
| JSON | `org.json` from the Android platform (no dependency), used **only** outside the codec package |
| Not used | Hilt/Dagger, navigation-compose, OkHttp, any CBOR library, `credentials-play-services-auth`, Credentials 1.7 alpha, kotlinx-serialization |

**Version contingency (the only allowed one).** If AGP 9.4.1 cannot resolve `compileSdk = 37` (the SDK package is `platforms;android-37.0`), use 36/36 and record the change in the PR body. If KSP 2.3.12 rejects Kotlin 2.4.21, drop the explicit Kotlin pin and use the KGP version that AGP 9.4.1 bundles, with the matching compose-compiler plugin version. Record that too.

**Sandbox build note for the implementer.** No Android SDK is installed. Install the command-line tools from `https://dl.google.com/android/repository/commandlinetools-linux-16111833_latest.zip` into a directory **outside the repo** (for example `/opt/android-sdk`). Then run `sdkmanager "platforms;android-37.0" "build-tools;37.0.0" "platform-tools"` and accept the licences. Point `local.properties` (gitignored) at that directory, or export `ANDROID_HOME`. Generate the wrapper with the installed Gradle 8.14: `gradle wrapper --gradle-version 9.8.1 --gradle-distribution-sha256-sum <sha from services.gradle.org>`.

No release signing config, no keystore files, no secrets. `buildTypes.release` keeps the defaults (no `signingConfig`).

## 3. Module and package layout

Single `:app` module. Files to create, all under the worktree root:

```
settings.gradle.kts, build.gradle.kts, gradle.properties, gradle/libs.versions.toml, gradlew, gradlew.bat, gradle/wrapper/*
app/build.gradle.kts
app/schemas/net.keltsch.keltkey.data.KeltKeyDatabase/1.json         (Room export, committed)
app/src/main/AndroidManifest.xml
app/src/main/res/xml/provider.xml
app/src/main/res/xml/data_extraction_rules.xml
app/src/main/res/raw/privileged_apps.json                            (pinned gstatic copy)
app/src/main/res/values/{strings.xml,themes.xml,colors.xml}
app/src/main/res/drawable/ic_launcher_foreground.xml, res/mipmap-anydpi/ic_launcher.xml (+ _round)  (vector key glyph, adaptive icon)
app/src/main/java/net/keltsch/keltkey/
  KeltKeyApplication.kt          Application; owns AppContainer
  AppContainer.kt                manual DI: lazy singletons (db, repository, keyStore, allowlist, assetLinks, callerVerifier, authenticator)
  webauthn/                      PURE KOTLIN — no android.*, no org.json (unit-tested)
    Base64Url.kt  Cbor.kt  CoseKey.kt  AuthenticatorData.kt  AttestationObject.kt  ClientDataJson.kt  WebAuthn.kt (constants: AAGUID, COSE_ALG_ES256, flags)
  webauthn/json/                 org.json-based parsing/serialization of the Credential Manager JSON (not unit-tested)
    CreationOptions.kt  RequestOptions.kt  ResponseJson.kt  RpIdValidator.kt
  keystore/
    HardwareKeyStore.kt  SecurityLevel.kt
  data/
    CredentialEntity.kt  CredentialDao.kt  KeltKeyDatabase.kt  CredentialRepository.kt
  verification/
    CallerVerifier.kt  PrivilegedAllowlist.kt  DigitalAssetLinks.kt  VerifiedClient.kt
  authenticator/
    Authenticator.kt  AuthenticatorException.kt
  provider/
    KeltKeyCredentialProviderService.kt  CreatePasskeyActivity.kt  GetPasskeyActivity.kt
    PendingIntents.kt  BiometricAuth.kt  ProviderErrors.kt  ProviderStatusScreen.kt
  ui/
    MainActivity.kt  theme/Theme.kt
    onboarding/OnboardingScreen.kt
    credentials/CredentialListScreen.kt  credentials/CredentialListViewModel.kt
app/src/test/java/net/keltsch/keltkey/webauthn/   (JVM tests, §13)
app/src/debug/res/values/strings.xml              (app_name "KeltKey Dev", §16.1)
.github/workflows/build-apk.yml, .github/workflows/decode-keystore.sh (executable, §16.3)
```

Root `README.md` is extended (§14). `.gitignore` already covers `local.properties`, `build/`, `*.jks`/`*.keystore`, `.gradle/`, and keeps `gradle-wrapper.jar`. No change is needed.

## 4. Components and responsibilities

| Component | Responsibility | Must NOT |
|---|---|---|
| `KeltKeyCredentialProviderService` | Query phase. Create: parses only `rp.id` (exclusion is enforced in the selection phase, §12.2 step 4.1). Get: parses `rpId` and `allowCredentials` from `requestJson`, reads the repository, filters out rows whose Keystore alias no longer exists, and returns a `CreateEntry` or `PublicKeyCredentialEntry` list with PendingIntents. Unknown option types are ignored. `onClearCredentialStateRequest` is a no-op that returns `onResult(null)`. | crypto, network, UI, user auth |
| `CreatePasskeyActivity` / `GetPasskeyActivity` (`FragmentActivity`, because androidx BiometricPrompt requires it) | Selection phase orchestration: read the request with `PendingIntentHandler`, call `CallerVerifier`, call `Authenticator.prepare*`, run `BiometricAuth`, call `Authenticator.complete*`, set the result, `finish()`. Shows `ProviderStatusScreen` (progress / error dialog). | WebAuthn byte layout, SQL |
| `BiometricAuth` | `suspend fun authenticate(activity, crypto: CryptoObject, title, subtitle): Signature`, implemented with `suspendCancellableCoroutine`. Wraps androidx `BiometricPrompt` with `setAllowedAuthenticators(BIOMETRIC_STRONG or DEVICE_CREDENTIAL)` and no negative button. Callback rules: `onAuthenticationSucceeded` resumes with `result.cryptoObject?.signature`; if that is null, it throws `AuthenticatorException(Internal)`. `onAuthenticationFailed` (a non-matching finger) is **non-terminal**: it is ignored and the prompt stays open. `onAuthenticationError` throws the reason mapped in §12.4. `invokeOnCancellation { prompt.cancelAuthentication() }`. Each continuation resumes at most once (guard with `isActive`). | |
| `CallerVerifier` | Implements the decision tree in §9 and returns `VerifiedClient` (§9). It is the **only** place where a missing rpId is resolved. | |
| `PrivilegedAllowlist` | Lazily reads `R.raw.privileged_apps` once and keeps the JSON string. No refresh. | network |
| `DigitalAssetLinks` | `suspend fun verify(rpId, packageName, certSha256: ByteArray)`: HTTPS fetch plus matching (§9). Contains a pure `matches(json, pkg, fp)` function so it can be tested later. | caching |
| `HardwareKeyStore` | Key generation with the StrongBox→TEE fallback, security-level enforcement (§10), `initSignature(alias): Signature`, `publicKey(alias)`, `containsAlias`, `delete(alias)`, and the persisted `strongboxDisabled` flag (§10). | storing credential metadata |
| `Authenticator` | makeCredential / getAssertion logic: exclude and allow checks, credential ID generation, authData and attestation building through the codec, sign counter, row insert, replacement of an existing (rpId, userHandle) credential, response JSON. | Android UI |
| `CredentialRepository` (Room) | Metadata CRUD, atomic counter increment, `Flow` for the UI. Deletes delete the key and then the row. | |
| `webauthn` codec | Pure byte-level WebAuthn/CBOR/COSE/clientDataJSON (§8). | `android.*`, `org.json` |
| `webauthn.json` | Parses and validates options JSON (§7) and serialises response JSON. | |
| `MainActivity` + Compose UI | Onboarding / setup, credential list with deletion. Rows without a Keystore key are marked broken (§14). Also the `settingsActivity` named in `provider.xml`. | |
| `AppContainer` | Manual dependency wiring, reached through `(applicationContext as KeltKeyApplication).container`. There is no DI framework, which keeps it beginner-readable. | |

Threading: every repository, Keystore and network call runs on `Dispatchers.IO`. The service owns `CoroutineScope(SupervisorJob() + Dispatchers.IO)` and cancels it in `onDestroy`. Each callback starts a job and registers `cancellationSignal.setOnCancelListener { job.cancel() }`. Activities use `lifecycleScope`.

Transient activities declare `android:exported="false"`, `android:excludeFromRecents="true"`, `android:theme="@style/Theme.KeltKey.Transparent"` (§5), and `android:configChanges="orientation|screenSize|screenLayout|smallestScreenSize|keyboardHidden|keyboard|uiMode|density"`. With these, a rotation does not recreate the activity mid-transaction. If the activity is still recreated (`savedInstanceState != null`, for example after process death), it returns the cancellation exception and finishes. A key generated before such a recreation is left behind as a leftover (see the invariant in §12.2 step 8).

## 5. Manifest and resources (R1, R9)

- `<application android:name=".KeltKeyApplication" android:allowBackup="false" android:dataExtractionRules="@xml/data_extraction_rules" android:label="@string/app_name" android:icon="@mipmap/ic_launcher" android:roundIcon="@mipmap/ic_launcher_round" android:theme="@style/Theme.KeltKey">`. Because minSdk is 34, `fullBackupContent` is not needed.
- `data_extraction_rules.xml` (literal content):
  ```xml
  <?xml version="1.0" encoding="utf-8"?>
  <data-extraction-rules>
    <cloud-backup>
      <exclude domain="root" path="."/>
      <exclude domain="file" path="."/>
      <exclude domain="database" path="."/>
      <exclude domain="sharedpref" path="."/>
      <exclude domain="external" path="."/>
    </cloud-backup>
    <device-transfer>
      <exclude domain="root" path="."/>
      <exclude domain="file" path="."/>
      <exclude domain="database" path="."/>
      <exclude domain="sharedpref" path="."/>
      <exclude domain="external" path="."/>
    </device-transfer>
  </data-extraction-rules>
  ```
  This covers the DB and both SharedPreferences files (`ui_prefs`, `keystore_prefs`). Keystore keys are never part of a backup anyway.
- `themes.xml` (literal; Compose Material 3 provides no XML themes and no `com.google.android.material` dependency is added):
  ```xml
  <resources>
    <style name="Theme.KeltKey" parent="android:Theme.Material.Light.NoActionBar"/>
    <style name="Theme.KeltKey.Transparent" parent="android:Theme.Translucent.NoTitleBar"/>
  </resources>
  ```
  `MainActivity` uses `Theme.KeltKey` (via the application theme). Both provider activities use `Theme.KeltKey.Transparent`. Compose colours come from `KeltKeyTheme` (`MaterialTheme` with `dynamicColorScheme` on API 31+, which always holds with minSdk 34).
- `<uses-permission android:name="android.permission.INTERNET"/>` is used only for the DAL fetch. `USE_BIOMETRIC` comes from the androidx.biometric manifest merge.
- Service (class names relative to the namespace):
  ```xml
  <service android:name=".provider.KeltKeyCredentialProviderService" android:exported="true"
      android:label="@string/app_name" android:icon="@mipmap/ic_launcher"
      android:permission="android.permission.BIND_CREDENTIAL_PROVIDER_SERVICE">
    <intent-filter><action android:name="android.service.credentials.CredentialProviderService"/></intent-filter>
    <meta-data android:name="android.credentials.provider" android:resource="@xml/provider"/>
  </service>
  ```
- `provider.xml`:
  ```xml
  <credential-provider xmlns:android="http://schemas.android.com/apk/res/android"
      android:settingsActivity="net.keltsch.keltkey.ui.MainActivity">
    <capabilities><capability name="androidx.credentials.TYPE_PUBLIC_KEY_CREDENTIAL"/></capabilities>
  </credential-provider>
  ```
  The value is the fully qualified **class** name. It stays valid with the `.dev` suffix because class names follow the namespace, not the applicationId (§16). Whether Settings combines it with the provider's package is **UNVERIFIED**, and is a manual check in §13.3.
- `MainActivity`: exported launcher activity.
- `privileged_apps.json`: a verbatim copy of `https://www.gstatic.com/gpm-passkeys-privileged-apps/apps.json`, downloaded during implementation. The PR body and README record the download date and SHA-256, and the README explains how to update it (`curl -o app/src/main/res/raw/privileged_apps.json <url>`, then commit).

## 6. Room schema

`KeltKeyDatabase`: version 1, `exportSchema = true`. Room Gradle plugin: `room { schemaDirectory("$projectDir/schemas") }`. File name `keltkey.db`.

Entity `CredentialEntity`, table `credentials`:

| Column | Kotlin type | SQL | Notes |
|---|---|---|---|
| `credential_id` | `String` | TEXT **PK** | `Base64Url.encode` (canonical, no padding) of the 32 raw bytes; the same form as the §7 canonical exclude/allow sets. TEXT keeps intent extras and queries simple |
| `keystore_alias` | `String` | TEXT NOT NULL, **unique index** | `"kk_" + credential_id` |
| `rp_id` | `String` | TEXT NOT NULL | index `(rp_id, user_handle)` |
| `rp_name` | `String` | TEXT NOT NULL | defaults to rpId |
| `user_handle` | `ByteArray` | BLOB NOT NULL | 1–64 bytes |
| `user_name` | `String` | TEXT NOT NULL | may be empty |
| `user_display_name` | `String` | TEXT NOT NULL | may be empty |
| `created_at` | `Long` | INTEGER NOT NULL | epoch ms |
| `last_used_at` | `Long?` | INTEGER | null = never used |
| `sign_count` | `Long` | INTEGER NOT NULL | 0 at creation; uint32 range |
| `security_level` | `SecurityLevel` enum | TEXT NOT NULL | Room's built-in enum-by-name: `STRONGBOX`, `TRUSTED_ENVIRONMENT`, `UNKNOWN_SECURE` |
| `aaguid` | `String` | TEXT NOT NULL | UUID string, for future AAGUID changes |

`ByteArray` in a data class: override `equals`/`hashCode`, or make the entity a plain `class`. Choice: plain `class` with `val`s, never compared.

`CredentialDao`, all functions `suspend` except `observeAll`:
- `findById(id): CredentialEntity?`
- `findByRpId(rpId): List<CredentialEntity>` with `ORDER BY last_used_at IS NULL, last_used_at DESC, created_at DESC`
- `findByRpIdAndUserHandle(rpId, userHandle: ByteArray): List<CredentialEntity>`
- `insert(e)` with `OnConflictStrategy.ABORT`
- `deleteById(id): Int`
- `incrementSignCount(id): Int`, implemented as `UPDATE credentials SET sign_count = sign_count + 1 WHERE credential_id = :id AND sign_count < 4294967295`
- `touch(id, ts)`
- `observeAll(): Flow<List<CredentialEntity>>`, ordered by `rp_id, created_at`

`CredentialRepository`:
- `@Transaction`-style `nextSignCount(id): Long`, run inside `db.withTransaction`: increment, then re-read. A missing row throws `CredentialNotFound`. At the uint32 cap the row is not updated, and the method returns the current value 4294967295. That is acceptable: the spec only requires that the counter never goes backwards.
- `insertReplacing(new)`, run inside `withTransaction`: find rows with the same rpId and userHandle, insert the new row, delete the old rows, and **after** the commit delete the old Keystore aliases. If a Keystore delete fails, log a warning. That leaves an orphan key with no row: it is unreachable (no entry is ever built for it) and harmless.
- `delete(entity)`: Keystore delete, then row delete. A Keystore delete failure is logged at WARN and the row is still deleted. A crash between the two leaves a row without a key, which the query phase hides and the list marks as broken (§14); deleting it again completes the cleanup.

## 7. External input validation (`webauthn.json`, R8)

All `requestJson` input is untrusted. Any violation throws `AuthenticatorException(InvalidRequest, msg)` (Create: `DataError`; Get: `DataError`; logged at WARN without the payload) unless the table says otherwise. The JSON is parsed with `org.json.JSONObject`. Before parsing, the request is rejected if `requestJson.length > 65_536` (UTF-16 chars). base64url fields use `Base64Url.decode`, which accepts input with or without padding and rejects the `+` and `/` characters.

**rpId is never resolved here.** `CreationOptions.rpId: String?` and `RequestOptions.rpId: String?` hold the **raw** JSON value. When it is present, it goes through `RpIdValidator` (lower-cased result stored); when it is absent, the field is `null`. Only `CallerVerifier` (§9) turns it into the verified `VerifiedClient.rpId`, and every later step uses `client.rpId`, never `options.rpId`.

**Credential-ID canonicalisation** (owned by `webauthn.json`, so every consumer sees the same form). Each `excludeCredentials[].id` and `allowCredentials[].id` is decoded with `Base64Url.decode` and re-encoded with `Base64Url.encode`. Decoded lengths outside 1..1023 bytes, or an undecodable value, reject the request (InvalidRequest). The results are `CreationOptions.excludeCredentialIds: Set<String>` and `RequestOptions.allowCredentialIds: Set<String>`, holding only canonical strings. These are compared with `credential_id` (which is stored in the same canonical form, §6) by string equality. The raw strings are never compared. This stops padded or non-canonical-trailing-bit IDs from bypassing exclusion or missing an allow match.

**Creation options** (`CreationOptions.parse(json)`):

| Field | Rule |
|---|---|
| `challenge` | required, base64url, 1–1024 bytes |
| `rp.id` | optional string; stored raw-validated in `rpId: String?` (resolution happens in §9). Validated by `RpIdValidator`: lower-cased, 1–253 chars, DNS labels `[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?` joined by `.`, must contain at least one dot (single-label names such as `localhost` are rejected). Names in which **every** label matches `[0-9]+` (IPv4 literals) are rejected |
| `rp.name` | optional string, defaults to rpId |
| `user.id` | required, base64url, 1–64 bytes |
| `user.name` | required key, string (may be empty) |
| `user.displayName` | optional string, default `""` |
| strings (rp.name, user.name, user.displayName) | control chars (`\p{Cc}`) removed, truncated to 128 chars |
| `pubKeyCredParams` | optional array. Absent or empty is accepted (the spec default includes ES256). Otherwise there must be an entry `{type:"public-key", alg:-7}`, else reject as `UnsupportedAlgorithm` (NotSupportedError) |
| `excludeCredentials` | optional array. More than 256 entries rejects the request (InvalidRequest). Entries with `type` ≠ `"public-key"` are skipped. `id` is required and canonicalised as described above → `excludeCredentialIds` |
| `attestation` | optional, one of `none`/`indirect`/`direct`/`enterprise` (unknown → `none`). Stored as `requestedAttestation`. Always produces `none` in Goal 1 |
| `authenticatorSelection`, `timeout`, `hints`, `extensions` | ignored. All credentials are resident and UV is always performed. `clientExtensionResults` is always `{}` |

**Request options** (`RequestOptions.parse(json)`): `challenge` as above. `rpId` is raw-validated like `rp.id` (`String?`). `allowCredentials` follows the same rules as `excludeCredentials` → `allowCredentialIds`. `userVerification` and `extensions` are ignored.

**Other inputs.**
- The browser-supplied `clientDataHash` must be exactly 32 bytes or the request is rejected (Internal).
- The intent extra `EXTRA_CREDENTIAL_ID` (`"net.keltsch.keltkey.extra.CREDENTIAL_ID"`, a constant string that does not depend on the applicationId) is required. If it is missing, or no row exists for it, the result is `CredentialNotFound`.

## 8. WebAuthn / CBOR codec (`net.keltsch.keltkey.webauthn`, pure Kotlin)

Dependencies: only `java.util.Base64`, `java.security.MessageDigest`, `java.security.interfaces.ECPublicKey`, `java.math.BigInteger` and `java.util.UUID`. All of these exist on both Android and the JVM, so `app/src/test` runs the codec without Robolectric or `android.jar` stubs.

### 8.1 Constants (`WebAuthn.kt`)
```kotlin
object WebAuthn {
    /** KeltKey AAGUID. Generated once (random UUIDv4) on 2026-10-10. NEVER change it: RPs may use it to name the authenticator. */
    val AAGUID: UUID = UUID.fromString("a3b129e7-c506-4636-93af-f263c305f1dd")
    val AAGUID_BYTES: ByteArray            // 16 bytes, big-endian msb||lsb
    const val COSE_ALG_ES256 = -7
    const val CREDENTIAL_ID_LENGTH = 32
}
object AuthenticatorFlags { const val UP = 0x01; const val UV = 0x04; const val BE = 0x08; const val BS = 0x10; const val AT = 0x40; const val ED = 0x80 }
```
KeltKey sets **BE and BS to 0 at all times**. No code path sets them; the constants exist only so the tests can check they are 0.

### 8.2 `Base64Url`
`encode(ByteArray): String` (URL alphabet, no padding). `decode(String): ByteArray` throws `IllegalArgumentException` on invalid input, which callers map to InvalidRequest.

### 8.3 `Cbor` — hand-written canonical encoder
```kotlin
sealed interface CborValue {
    data class UnsignedInt(val value: Long) : CborValue   // value >= 0
    data class NegativeInt(val value: Long) : CborValue   // value < 0, encoded as major 1 with (-1 - value)
    class ByteString(val value: ByteArray) : CborValue
    data class TextString(val value: String) : CborValue  // UTF-8
    data class CborArray(val items: List<CborValue>) : CborValue
    data class CborMap(val entries: List<Pair<CborValue, CborValue>>) : CborValue
    companion object { fun int(v: Long): CborValue = if (v >= 0) UnsignedInt(v) else NegativeInt(v) }
}
object Cbor { fun encode(value: CborValue): ByteArray }
```
- **Heads** use the shortest form: an argument < 24 goes inline, then 1, 2, 4 or 8 bytes (additional info 24, 25, 26, 27), big-endian.
- **Maps** are canonical: keys are encoded, then sorted by their encoded bytes, bytewise lexicographic (RFC 8949 §4.2.1). For the key types KeltKey uses (small ints, short text) this order is the same as CTAP2 canonical "length first". A duplicate encoded key throws `IllegalArgumentException`.
- The names deliberately avoid shadowing `kotlin.UInt`, `kotlin.Array` and `kotlin.collections.Map`.
- No floats, tags, indefinite lengths, bools or null. `CborArray` is included now because `android-key` needs `x5c` (§11).

**Why hand-written, not a library.** We need fewer than ~100 lines covering five types, and encoding only. Libraries such as `com.upokecenter:cbor`, Jackson CBOR or `kotlinx-serialization-cbor` add hundreds of KB plus a plugin or reflection. They also do not guarantee CTAP2 canonical map ordering by default, and the canonical bytes are exactly what the tests pin down. A small encoder whose output bytes are verified against RFC 8949 Appendix A vectors is easier to audit for a security-relevant app.

### 8.4 `CoseKey`
`fun ec2P256(x: ByteArray, y: ByteArray): ByteArray` requires exactly 32 bytes each. `fun ec2P256(pub: ECPublicKey): ByteArray` converts `pub.w.affineX/affineY` with `internal fun unsigned32(v: BigInteger): ByteArray`. That helper requires `v.signum() >= 0` and `v.bitLength() <= 256` (else `IllegalArgumentException`), takes `v.toByteArray()`, strips a leading 0x00 sign byte, and left-pads with zeros to exactly 32 bytes. It is `internal` so the tests can call it directly (§13.1). Output is the canonical map `{1: 2, 3: -7, -1: 1, -2: x, -3: y}`, encoded as `A5 01 02 03 26 20 01 21 58 20 <x> 22 58 20 <y>` (77 bytes).

### 8.5 `AuthenticatorData`
```kotlin
class AttestedCredentialData(val aaguid: ByteArray, val credentialId: ByteArray, val cosePublicKey: ByteArray)
object AuthenticatorData {
    fun rpIdHash(rpId: String): ByteArray   // SHA-256(UTF-8)
    fun build(rpId: String, userPresent: Boolean, userVerified: Boolean, signCount: Long,
              attested: AttestedCredentialData?): ByteArray
}
```
- **Layout:** `rpIdHash[32] || flags[1] || signCount[4, big-endian uint32] || (aaguid[16] || credIdLen[2, big-endian] || credId || coseKey)?`
- **Flags:** `UP` if userPresent, `UV` if userVerified, `AT` iff `attested != null`. BE, BS and ED are always 0. KeltKey always passes `true`/`true`, which gives 0x45 on create and 0x05 on get.
- **Checks** (`IllegalArgumentException`): signCount must be in 0..0xFFFFFFFF; aaguid must be 16 bytes; credentialId must be 16..1023 bytes.

### 8.6 `AttestationObject`
```kotlin
sealed interface AttestationStatement {
    val fmt: String
    fun toCbor(): CborValue
    object None : AttestationStatement { override val fmt = "none"; override fun toCbor() = CborValue.CborMap(emptyList()) }
    // GOAL 2 (android-key): data class AndroidKey(val sig: ByteArray, val x5c: List<ByteArray>) — fmt "android-key",
    //   attStmt {"alg": -7, "sig": sig, "x5c": [leaf, ..., root]}. See design §11.
}
object AttestationObject { fun build(authData: ByteArray, statement: AttestationStatement): ByteArray }
```
Output is the canonical map `{"fmt": tstr, "attStmt": map, "authData": bstr}`. In encoded key order this is fmt, attStmt, authData. For `none` it begins `A3 63 66 6D 74 64 6E 6F 6E 65 67 61 74 74 53 74 6D 74 A0 68 61 75 74 68 44 61 74 61`.

### 8.7 `ClientDataJson`
```kotlin
object ClientDataJson {
    const val TYPE_CREATE = "webauthn.create"; const val TYPE_GET = "webauthn.get"
    fun build(type: String, challenge: ByteArray, origin: String, androidPackageName: String?): ByteArray  // UTF-8
    fun hash(clientDataJson: ByteArray): ByteArray                                                    // SHA-256
}
```
- **Serialisation** follows the WebAuthn L3 §5.8.1.1 limited serialisation. The fixed key order is `{"type":…,"challenge":…,"origin":…,"crossOrigin":false` and then, if non-null, `,"androidPackageName":…`, followed by `}`. `challenge` is base64url without padding.
- **String escaping** follows CCDToString. Code points 0x20, 0x21, 0x23–0x5B and 0x5D–0x10FFFF are written as-is in UTF-8. `"` becomes `\"`, `\` becomes `\\`, and every other code point (controls) becomes `\u` plus four **lowercase** hex digits.

### 8.8 Response JSON (`webauthn.json.ResponseJson`, org.json, not unit-tested)
- **Registration:** `{"id","rawId": b64u(credId), "type":"public-key", "authenticatorAttachment":"platform", "response":{"clientDataJSON","attestationObject","authenticatorData": b64u, "transports":["internal","hybrid"], "publicKey": b64u(SubjectPublicKeyInfo DER = pub.encoded), "publicKeyAlgorithm": -7}, "clientExtensionResults":{}}`.
- **Assertion:** `{"id","rawId","type":"public-key","authenticatorAttachment":"platform","response":{"clientDataJSON","authenticatorData","signature": b64u(DER ECDSA from Signature.sign()),"userHandle": b64u},"clientExtensionResults":{}}`.

The signature bytes need no conversion, because Android `SHA256withECDSA` already outputs the ASN.1 DER format that ES256 in WebAuthn expects.

## 9. Caller verification (`CallerVerifier.verify`, R7)

```kotlin
data class VerifiedClient(
    val rpId: String,            // verified, lower-cased; the ONLY rpId used after verification
    val origin: String,
    val packageName: String,
    val clientDataJson: ByteArray,
    val clientDataHash: ByteArray,
    val isPrivileged: Boolean,
)
suspend fun verify(info: CallingAppInfo, rawRpId: String?, type: String, challenge: ByteArray,
                   requestClientDataHash: ByteArray?): VerifiedClient
```
`rawRpId` is `options.rpId` (already `RpIdValidator`-checked when non-null, §7). `CallerVerifier` is the only code that resolves a missing rpId: origin host for privileged callers, `InvalidRequest` for native ones. `Authenticator` and the activities use `client.rpId` for the exclude check, the row binding, `rpIdHash`, the new row's `rp_id` and the prompt title, and never `options.rpId`. This check is the **only** layer that enforces the caller↔rpId binding, and it runs in the selection-phase activities before any key is generated or used. The query phase does not verify the caller, because it has no network access and must be fast. Listing entries reveals only that KeltKey holds credentials for that rpId, which the system sheet shows anyway.

```
info.isOriginPopulated()?
├── YES → privileged path
│     origin = info.getOrigin(PrivilegedAllowlist.json)
│        throws IllegalStateException/IllegalArgumentException, or returns null
│            → REJECT CallerNotVerified ("app supplied an origin but is not an allowlisted browser")
│     parse origin with java.net.URI: scheme must be "https", host non-null (lower-cased)
│        else → REJECT OriginMismatch
│     rpId = rawRpId ?: RpIdValidator(host)      (a host that fails validation → REJECT InvalidRequest)
│     host == rpId || host.endsWith(".$rpId")  else → REJECT OriginMismatch (SecurityError)
│        (no public-suffix check: allowlisted browsers already enforce WebAuthn RP-ID rules; this is defence in depth)
│     clientDataJson = ClientDataJson.build(type, challenge, origin, androidPackageName = null)
│     requestClientDataHash != null ?
│        YES → require 32 bytes; clientDataHash = requestClientDataHash   (browser's own clientDataJSON is authoritative;
│               our clientDataJson is only a well-formed placeholder in the response, the browser replaces it)
│        NO  → clientDataHash = SHA-256(clientDataJson)
└── NO → native-app path
      rpId = rawRpId ?: REJECT InvalidRequest   (native callers must name the RP; already validated in §7)
      signers = info.signingInfo.apkContentsSigners
         info.signingInfo.hasMultipleSigners() || signers.size != 1 → REJECT CallerNotVerified (fail closed; rare in practice)
      certSha256 = SHA-256(signers[0].toByteArray())
      DigitalAssetLinks.verify(rpId, info.packageName, certSha256)      // may throw AssetLinksUnavailable / CallerNotVerified
      origin = "android:apk-key-hash:" + Base64Url.encode(certSha256)
      clientDataJson = ClientDataJson.build(type, challenge, origin, androidPackageName = info.packageName)
      clientDataHash = SHA-256(clientDataJson)        // a requestClientDataHash from a non-privileged caller is ignored (logged WARN)
return VerifiedClient(rpId, origin, packageName = info.packageName, clientDataJson, clientDataHash, isPrivileged)
```

**`DigitalAssetLinks.verify`:**
- **Request:** `HttpsURLConnection` GET `https://$rpId/.well-known/assetlinks.json` with connect and read timeouts of 5,000 ms each and `instanceFollowRedirects = false`.
- **Response:** status must be 200, and the body is read as UTF-8 up to 256 KiB.
- **Matching:** parse it as a JSON array. A statement matches when all of these hold:
  - `relation` contains `"delegate_permission/common.handle_all_urls"`,
  - `target.namespace == "android_app"`,
  - `target.package_name == packageName`,
  - `target.sha256_cert_fingerprints` contains the fingerprint, formatted as colon-separated hex and compared case-insensitively.
- **Not supported:** `include` statements are not followed.

Failure classes:

| Condition | Class | Recoverable? |
|---|---|---|
| `IOException`, timeout, non-200, a 3xx redirect, body over 256 KiB | `AssetLinksUnavailable` (NetworkError) | yes. The user can retry when online. Fail closed, no cache |
| Malformed JSON or no matching statement | `CallerNotVerified` (SecurityError) | no |

Both are logged at WARN with the rpId, package and reason.

## 10. Key generation and security-level enforcement (`HardwareKeyStore`, R2, R3)

```kotlin
data class GeneratedKey(val alias: String, val publicKey: ECPublicKey, val securityLevel: SecurityLevel)
fun generateCredentialKey(alias: String, attestationChallenge: ByteArray? /* always null in Goal 1, see §11 */): GeneratedKey
```
Sequence:
1. Build `KeyGenParameterSpec.Builder(alias, PURPOSE_SIGN)` with the following settings:
   - `setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))`
   - `setDigests(DIGEST_SHA256)`
   - `setUserAuthenticationRequired(true)`
   - `setUserAuthenticationParameters(0, AUTH_BIOMETRIC_STRONG or AUTH_DEVICE_CREDENTIAL)`
   - `setInvalidatedByBiometricEnrollment(false)`
   - `attestationChallenge?.let { setAttestationChallenge(it) }`

   Do **not** use `setUnlockedDeviceRequired`; auth per use already covers it.
2. If `packageManager.hasSystemFeature(FEATURE_STRONGBOX_KEYSTORE)` **and** `!strongboxDisabled` (see below), set `setIsStrongBoxBacked(true)` and generate with `KeyPairGenerator.getInstance(KEY_ALGORITHM_EC, "AndroidKeyStore")`.
   - On `StrongBoxUnavailableException`, **or** on a `ProviderException` raised while StrongBox was requested (some StrongBox chips reject auth-per-use; research risk 4): delete the alias if it exists, log WARN, and continue with step 3.
3. Generate the same spec without StrongBox (TEE). Any exception here becomes `KeyGenerationFailed` (fatal for this request, logged at ERROR).
4. `KeyInfo` comes from `KeyFactory.getInstance(EC, "AndroidKeyStore").getKeySpec(privateKey, KeyInfo::class.java)`. Map `keyInfo.securityLevel`:

   | KeyInfo value | Result |
   |---|---|
   | `SECURITY_LEVEL_STRONGBOX` | `STRONGBOX` |
   | `SECURITY_LEVEL_TRUSTED_ENVIRONMENT` | `TRUSTED_ENVIRONMENT` |
   | `SECURITY_LEVEL_UNKNOWN_SECURE` | `UNKNOWN_SECURE` (still secure hardware; shown as "Secure hardware") |
   | `SECURITY_LEVEL_SOFTWARE`, `SECURITY_LEVEL_UNKNOWN`, anything else | **delete the key**, throw `SoftwareKeyRefused` |

   Also require `keyInfo.isUserAuthenticationRequirementEnforcedBySecureHardware`. If it is false, delete the key and throw `SoftwareKeyRefused`.
5. Return the public key from `keyStore.getCertificate(alias).publicKey as ECPublicKey`.

`HardwareKeyStore` owns this invariant ("no SOFTWARE credential ever exists"), because it is the only code that creates keys. `Authenticator` adds a second check: it creates no DB row unless `generateCredentialKey` returned normally.

**StrongBox use-time failure recovery** (research Q7 / open risk 4: a StrongBox chip may accept the spec but fail the auth-bound operation).
- `val strongboxDisabled: Boolean` reads `SharedPreferences` file `keystore_prefs`, key `strongbox_disabled` (default `false`). The file is excluded from backup and device transfer (§5), so the flag is per-device.
- `fun disableStrongBox()` writes `strongbox_disabled = true` with `commit()` (synchronous, so the retry sees it) and logs WARN `"StrongBox disabled after use-time failure"`.
- There is no UI to re-enable it in Goal 1; *Clear storage* or reinstall resets it (and also destroys all passkeys, which the warnings already state). It only affects **new** credentials; existing StrongBox credentials keep working or fail individually.
- Trigger and handling are owned by `Authenticator.completeRegistration` / `prepareRegistration` (§12.2 step 4.6 and step 6). The flag is never set by the get flow: a get-time failure of an existing credential cannot be fixed by moving future keys, and it is reported as `Internal`.

Other functions:
- `initSignature(alias)` returns `Signature.getInstance("SHA256withECDSA").apply { initSign(privateKey) }`. `KeyPermanentlyInvalidatedException` (the screen lock was removed) becomes `KeyInvalidated`. A missing entry becomes `CredentialNotFound`.
- `delete(alias)` calls `keyStore.deleteEntry` and logs WARN on failure.
- `containsAlias(alias)`.

CORRECTED (goal 3b device test, 2026-10-13). The bullet above parenthesises `KeyPermanentlyInvalidatedException` as "the screen lock was removed", which presupposes that an invalidated key's **alias survives** — the entry has to be loadable for `initSign` to be the thing that fails. **Device evidence disproves that for this event.** Removing the screen lock **removes the Keystore entry**: `containsAlias` returns false, so `CredentialItem.hasKey` is false and the credential presents as a **broken row** — struck-through name, red *Broken* pill — and the query-phase filter stops offering it in the system sheet. Observed in both procedures of the [3b device test](../passkey-list-polish/device-test.md), where the rows were struck through the moment the lock was removed and stayed so after a new lock was set.

So for lock-screen removal the reachable branch is `CredentialNotFound`, not `KeyInvalidated`. The mapping itself is unchanged and still correct — `KeyPermanentlyInvalidatedException` is mapped where it is thrown; only the example event named in the parenthesis is wrong. Whether any *other* event (a device-administrator or work-profile forced lock-screen reset) leaves the alias in place and so reaches `KeyInvalidated` is untested.

UNVERIFIED: whether emulator KeyMint reports TEE or SOFTWARE. If it reports SOFTWARE, creation fails on the emulator by design, and the README says to use a real device.

## 11. android-key extension point (not implemented in Goal 1; R5)

The create flow already has these properties:
- (a) `clientDataHash` is fixed by `CallerVerifier` **before** `generateCredentialKey` runs.
- (b) `generateCredentialKey` takes `attestationChallenge`. Goal 1 passes `null`.
- (c) After BiometricPrompt, the credential key signs `authData || clientDataHash`. That is exactly the android-key `sig`. In Goal 1 the signature is only verified against the public key (a self-test that proves the key works after user auth) and then discarded.
- (d) `AttestationStatement` is a sealed interface, and `Cbor` supports arrays.
- (e) `CreationOptions.requestedAttestation` is parsed.

Goal 2 will only:
1. add `AttestationStatement.AndroidKey`,
2. add `HardwareKeyStore.certificateChain(alias): List<ByteArray>`,
3. change `Authenticator.selectAttestation(requested)`, which currently always returns `NONE`, to choose `ANDROID_KEY` for `direct`/`enterprise`,
4. pass `clientDataHash` as the challenge.

Code comments containing `// EXTENSION POINT (android-key):` mark these four places. The PR body repeats them.

## 12. End-to-end data flows and error handling

### 12.1 Query phase (service)

**`onBeginCreateCredentialRequest`**
- If the request `is BeginCreatePublicKeyCredentialRequest`, parse `rp.id` leniently. A missing `rp.id` is allowed here; a malformed value gives an empty response. Return `BeginCreateCredentialResponse(createEntries = listOf(CreateEntry.Builder(getString(R.string.app_name), pi).setDescription(getString(R.string.create_entry_description)).build()))` (`setDescription` takes a `CharSequence?`, not a resource ID). The description reads: "Stored only in this phone's secure hardware. Not synced, not backed up."
- Otherwise return an empty `BeginCreateCredentialResponse()` and log DEBUG.
- Do not set `lastUsedTime`.

**`onBeginGetCredentialRequest`**
- For each `BeginGetPublicKeyCredentialOption`:
  1. Parse `rpId` and `allowCredentials`. If `rpId` is absent, try `request.callingAppInfo?.getOrigin(allowlist)` and use its host. Any exception here skips the option.
  2. `repository.findByRpId(rpId)`. Keep rows whose alias exists; log WARN for orphans. If `allowCredentialIds` (canonical, §7) is non-empty, keep only rows whose `credential_id` is in that set.

  This query-phase rpId resolution is lenient and only decides which entries to *show*. It is not a security decision: the selection phase re-resolves and verifies the rpId through `CallerVerifier` (§12.3).
  3. For each row, add `PublicKeyCredentialEntry.Builder(context, displayUser(row), pi(row.credentialId), option).setDisplayName(row.userDisplayName.ifBlank { null }).setLastUsedTime(row.lastUsedAt?.let(Instant::ofEpochMilli)).build()`.
  4. Other option types are ignored.
- Return `BeginGetCredentialResponse(credentialEntries = …)`.
- Error handling:
  - An exception from the DB is logged at ERROR and returned as `callback.onError(GetCredentialUnknownException(...))`. For create, it becomes `CreateCredentialUnknownException`.
  - Cancellation ends the job without a callback.

**PendingIntents (`PendingIntents.kt`)**
- Build an explicit `Intent(context, Create|GetPasskeyActivity::class.java)`.
- For get entries, also call `setIdentifier("get:" + credentialId)` and put the extra `EXTRA_CREDENTIAL_ID`. For create, use `setIdentifier("create:" + requestCode)`, where `requestCode` is the same `AtomicInteger` value passed to `getActivity`.
- Call `PendingIntent.getActivity(context, requestCode = nextRequestCode.getAndIncrement(), intent, FLAG_MUTABLE or FLAG_UPDATE_CURRENT)`, where `nextRequestCode` is a process-wide `AtomicInteger`. Never use `FLAG_ONE_SHOT`.
- The identifier makes every PendingIntent distinct even if a request code repeats after process restart.
- The intent never contains the package name; it uses the `Context`-based component, so the `.dev` suffix works.

### 12.2 Registration (CreatePasskeyActivity, R3, R4)

1. `PendingIntentHandler.retrieveProviderCreateCredentialRequest(intent)`. If it returns null, or `callingRequest !is CreatePublicKeyCredentialRequest`, fail with Internal.
2. Parse with `CreationOptions.parse(callingRequest.requestJson)` (§7). The pubKeyCredParams check comes first.
3. Call `CallerVerifier.verify(callingAppInfo, options.rpId /* raw, may be null */, TYPE_CREATE, options.challenge, callingRequest.clientDataHash)` to get a `VerifiedClient` with the verified `rpId` and `clientDataHash`. This is the ordering requirement from §11(a). From here on, **only `client.rpId` is used**.
4. `Authenticator.prepareRegistration(options, client)`:
   1. Exclusion: if any ID in `options.excludeCredentialIds` (canonical, §7) has a row whose `rp_id == client.rpId`, fail with `CredentialExcluded`. This happens before any key is generated.
   2. Check `BiometricManager.from(ctx).canAuthenticate(BIOMETRIC_STRONG or DEVICE_CREDENTIAL)`. Anything other than `BIOMETRIC_SUCCESS` fails with `NoScreenLock`.
   3. Generate the credential ID: 32 bytes from `SecureRandom`. Alias = `"kk_" + b64u(id)`. Regenerate if the alias already exists (practically never).
   4. `generateCredentialKey(alias, attestationChallenge = null)`. **EXTENSION POINT**.
   5. `authData = AuthenticatorData.build(client.rpId, true, true, 0, AttestedCredentialData(AAGUID_BYTES, id, CoseKey.ec2P256(pub)))`.
   6. `signature = initSignature(alias)`. If this throws anything other than `KeyPermanentlyInvalidatedException` and `key.securityLevel == STRONGBOX`, apply the **StrongBox recovery** below.
   7. Return `PreparedRegistration(options, client, id, key, authData, signature)`.
5. `BiometricAuth.authenticate(activity, CryptoObject(signature), title = "Create passkey for ${client.rpId}", subtitle = displayUser)`. If it fails or is cancelled, call `Authenticator.abortRegistration(prepared)`, which deletes the key.
6. `Authenticator.completeRegistration(prepared, authedSignature)`:
   1. `sig = signature.run { update(authData); update(client.clientDataHash); sign() }`.
   2. Self-test: verify `sig` with the public key using `Signature.getInstance("SHA256withECDSA")` (software verify).
   3. If 6.1 throws (`ProviderException`, `SignatureException`, `KeyStoreException`) or 6.2 returns false:
      - `key.securityLevel == STRONGBOX` → **StrongBox recovery** below.
      - otherwise → delete the key, fail with `KeyGenerationFailed`.
   4. `statement = AttestationStatement.None` (`selectAttestation`; **EXTENSION POINT**).
   5. `attObj = AttestationObject.build(authData, statement)`.
   6. `repository.insertReplacing(row)` with `rp_id = client.rpId`. On failure, delete the key; the error is Internal.
   7. Return the registration JSON.

   **StrongBox recovery** (no second prompt within the same transaction): delete the key, call `HardwareKeyStore.disableStrongBox()` (§10), log WARN, and fail with `StrongBoxRetry`. The dialog says "Secure-chip (StrongBox) storage failed on this device. Please try again; KeltKey will now use the phone's trusted execution environment (TEE)." The next attempt skips StrongBox because of the flag.
7. `PendingIntentHandler.setCreateCredentialResponse(result, CreatePublicKeyCredentialResponse(json))`, then `setResult(RESULT_OK, result)` and `finish()`.
8. If any step after step 4.4 fails, the generated key is deleted (try/finally in `Authenticator`). **Invariant: no *usable* credential exists without both a Keystore key and a row.** `Authenticator` owns the create half (a row is inserted only after a working, hardware-level key exists); `CredentialRepository` owns the delete half. Leftovers are possible only after a crash, an activity recreation mid-transaction (§4), or a failed Keystore delete:
   - a key without a row is unreachable and harmless;
   - a row without a key is hidden from the system sheet (query-phase `containsAlias` filter) and shown as "Broken – delete" in the app list (§14).

### 12.3 Sign-in (GetPasskeyActivity, R3, R6)

1. Call `retrieveProviderGetCredentialRequest(intent)`. If it is null, or `credentialOptions` contains no `GetPublicKeyCredentialOption`, fail with Internal.
2. Read `credentialId` from the extra and load the row with `repository.findById`. If it is missing, fail with `CredentialNotFound`.
3. Option choice and parsing: choose the first `GetPublicKeyCredentialOption` whose raw `rpId` (read leniently; options that fail to parse are skipped for matching) equals `row.rpId`. If none matches, use the first `GetPublicKeyCredentialOption` (an absent rpId is resolved in step 4; a mismatch fails in step 5). Parse the chosen option strictly with `RequestOptions.parse(option.requestJson)` (§7).
4. `client = CallerVerifier.verify(callingAppInfo, options.rpId /* raw, may be null */, TYPE_GET, options.challenge, option.clientDataHash)`.
5. `require(client.rpId == row.rpId)`, otherwise `OriginMismatch`. This is the caller↔credential binding and it uses only the **verified** rpId.
6. If `options.allowCredentialIds` (canonical, §7) is non-empty, it must contain `row.credentialId`, otherwise `CredentialNotFound`.
7. `Authenticator.prepareAssertion(row, client)`:
   1. Check `canAuthenticate` (`NoScreenLock`).
   2. `signature = initSignature(row.keystoreAlias)`. This can fail with `KeyInvalidated`.
   3. `n = repository.nextSignCount(id)`. The counter is incremented **before** the prompt so that no read-modify-write race can happen. A cancelled prompt only leaves a gap in the count, which the spec allows.
   4. `authData = AuthenticatorData.build(client.rpId, true, true, n, null)`.
8. `BiometricAuth.authenticate(..., title = "Sign in to ${client.rpId}", subtitle = displayUser(row))`.
9. `completeAssertion`:
   1. `der = signature.run { update(authData); update(client.clientDataHash); sign() }`. A `ProviderException`/`SignatureException` here is `Internal` (no StrongBox flag change, §10).
   2. `repository.touch(id, now)`. A failure here is logged at WARN and does not block the result.
   3. Build the assertion JSON with `userHandle`.
10. `PendingIntentHandler.setGetCredentialResponse(result, GetCredentialResponse(PublicKeyCredential(json)))`, then `RESULT_OK` and `finish()`.

### 12.4 Error mapping (`ProviderErrors.kt`)

All failures are `AuthenticatorException(reason, message)`. Unexpected exceptions are wrapped as `Internal`. The activity writes the exception into the result intent with `PendingIntentHandler.setCreateCredentialException` / `setGetCredentialException`, then calls `setResult(RESULT_OK, result)`. For every reason except `UserCancelled`, it first shows a Compose `AlertDialog` (`ProviderStatusScreen`) with a human-readable string and an "OK" button that finishes the activity.

| Reason | Create exception | Get exception | Log |
|---|---|---|---|
| `UserCancelled` (BiometricPrompt `ERROR_USER_CANCELED`, `ERROR_NEGATIVE_BUTTON`, `ERROR_CANCELED`) | `CreateCredentialCancellationException` | `GetCredentialCancellationException` | DEBUG |
| `InvalidRequest` | `CreatePublicKeyCredentialDomException(DataError())` | `GetPublicKeyCredentialDomException(DataError())` | WARN |
| `UnsupportedAlgorithm` | `…DomException(NotSupportedError())` | — | INFO |
| `CredentialExcluded` | `…DomException(InvalidStateError())` | — | INFO |
| `CallerNotVerified`, `OriginMismatch` | `…DomException(SecurityError())` | `…DomException(SecurityError())` | WARN |
| `AssetLinksUnavailable` | `…DomException(NetworkError())` | `…DomException(NetworkError())` | WARN |
| `NoScreenLock` (also `ERROR_NO_DEVICE_CREDENTIAL`), `NotAllowed` (lockout `ERROR_LOCKOUT*`, timeout `ERROR_TIMEOUT`) | `…DomException(NotAllowedError())` | same | INFO |
| `StrongBoxRetry` (§12.2 StrongBox recovery) | `CreateCredentialUnknownException`, with the retry dialog | — | WARN |
| `KeyInvalidated` | — | `…DomException(NotAllowedError())`, with a dialog: "This passkey was destroyed when the screen lock was removed. Delete it in KeltKey and register a new one." | WARN |
| `SoftwareKeyRefused`, `KeyGenerationFailed` | `CreateCredentialUnknownException` | — | ERROR |
| `CredentialNotFound` | — | `NoCredentialException` | WARN |
| `Internal` / other BiometricPrompt errors / success with a null `cryptoObject` | `CreateCredentialUnknownException` | `GetCredentialUnknownException` | ERROR, with stack trace |

`BiometricPrompt.onAuthenticationFailed` never reaches this table: it is non-terminal (§4).

**Logging policy:** use `android.util.Log`, tag `"KeltKey"`, and put the component in the message. Never log challenges, hashes, signatures, user handles, user names or display names. rpId, caller package, credential-ID prefix (first 8 chars) and security level may be logged.

## 13. Test plan (R15)

### 13.1 JVM unit tests (`app/src/test/java/net/keltsch/keltkey/webauthn/`, JUnit 4, run with `./gradlew :app:testDebugUnitTest`)

Only the pure codec is unit-tested. It is also the only logic that cannot be checked any other way in the sandbox.

| Test class | Cases |
|---|---|
| `CborTest` | RFC 8949 Appendix A vectors: 0→`00`, 23→`17`, 24→`1818`, 100→`1864`, 1000→`1903e8`, 1000000→`1a000f4240`, 2^32→`1b0000000100000000`, -1→`20`, -7→`26`, -24→`37`, -25→`3818`, -100→`3863`, -1000→`3903e7`. Byte strings: h''→`40`, h'01020304'→`4401020304`, 24 bytes → head `5818`, 256 bytes → head `590100`. Text: ""→`60`, "a"→`6161`, "IETF"→`6449455446`, "ü"→`62c3bc`. Arrays: []→`80`, [1,2,3]→`83010203`. Map canonical ordering: entries inserted as -3,-2,-1,3,1 encode as 1,3,-1,-2,-3; text keys "authData","fmt","attStmt" encode as fmt, attStmt, authData. A duplicate key throws. |
| `CoseKeyTest` | Fixed x = 0x01..0x20, y = 0x21..0x40 give the exact 77-byte expected hex. From `ECPublicKey`: a key generated with JCA `KeyPairGenerator("EC")` / `secp256r1` round-trips x/y. `unsigned32` directly: `BigInteger.ONE` → 31 zero bytes then `01`; `BigInteger(1, ByteArray(32){0xFF.toByte()})` (whose `toByteArray()` has 33 bytes) → 32 × `FF`; `BigInteger.TWO.pow(256)` and a negative value throw. `ec2P256(x, y)` with 31- or 33-byte inputs throws. |
| `AuthenticatorDataTest` | `rpIdHash("webauthn.io")` equals SHA-256 computed independently. Get: length 37, flags byte `0x05`, BE/BS bits are 0, signCount 0x01020304 is written big-endian at offset 33. Create: flags `0x45`; aaguid at bytes 37–52 equals `WebAuthn.AAGUID_BYTES`; credIdLen at 53–54 is big-endian 32; credId follows; COSE key last; total = 37+16+2+32+77. signCount -1 or 2^32 throws. |
| `AttestationObjectTest` | `none` with a 37-byte authData gives the exact bytes `A3 63'fmt' 64'none' 67'attStmt' A0 68'authData' 58 25 <authData>`. With a 164-byte create authData the head is `58 A4`. A 300-byte input uses `59 01 2C`. |
| `ClientDataJsonTest` | The exact string for create without a package (`{"type":"webauthn.create","challenge":"AQID","origin":"https://example.com","crossOrigin":false}`) and for get with `androidPackageName`. Escaping: `"`→`\"`, `\`→`\\`, U+000A→`\u000a`, U+001F→`\u001f`, `é` and `🔑` written as UTF-8. `hash` = SHA-256 of the bytes. |
| `Base64UrlTest` | No padding on encode. Decode accepts padded and unpadded input. Decode rejects `+` and `/`. Canonicalisation (the §7 rule `encode(decode(s))`): `"AQ=="`, `"AQ"` and `"AR"` (same byte `01`; `"AR"` has non-zero trailing bits, which the JDK decoder accepts) all canonicalise to `"AQ"`. |
| `WebAuthnRoundTripTest` | End-to-end on the JVM: generate a P-256 key with JCA, build create authData plus the attestation object, then sign `authData||SHA-256(clientDataJSON)` with `SHA256withECDSA`. Verify the signature with a public key **reconstructed from the COSE x/y bytes** (`ECPublicKeySpec`). This proves the COSE encoding and the DER signature path line up. |

`AuthenticatorFlags.BE`/`BS` must never be set. `AuthenticatorDataTest` asserts `(flags and 0x18) == 0` for both create and get.

### 13.2 Build verification (sandbox and CI)
Run `./gradlew assembleDebug testDebugUnitTest lintDebug`. Lint uses the default `abortOnError = true`, with no baseline. Room schema export must produce `app/schemas/.../1.json`, which is committed.

### 13.3 Manual device checklist (README and PR body; cannot run in the sandbox)
Pixel or Samsung on Android 14+, with a screen lock set:
1. Install the dev APK, enable "KeltKey Dev" under *Additional services*, and open its settings gear. It must open KeltKey (checks the `settingsActivity` UNVERIFIED item).
2. On https://webauthn.io in Chrome, register: "Save another way → KeltKey Dev", then the biometric prompt.
3. Authenticate: the KeltKey entry appears and the sign counter increases on a second sign-in.
4. Registering the same user again with exclude set must be refused.
5. Delete the credential in the app; it must disappear from the sheet.
6. Optional: if webauthn.io shows the authenticator data, confirm BE/BS = 0.
7. Emulator (API 34+ Google APIs image with a PIN set): note which security level is reported, or whether creation is refused as SOFTWARE.
8. Security level shown in the list matches the device: "StrongBox" on a Pixel 3+ / StrongBox-capable device, otherwise "TEE". If a StrongBox device showed the "Secure-chip storage failed" dialog, the retry must succeed and show "TEE"; record the device model in the PR.

Instrumented tests are **not** part of Goal 1 (§15).

## 14. UI and README (R10, R11, R12, R16)

**`MainActivity`** is a `ComponentActivity` with `setContent { KeltKeyTheme { … } }`. It has two screens, switched by simple state. There is no navigation library. Whether onboarding was completed is stored in a non-backed-up `SharedPreferences` file (`ui_prefs`, key `onboarding_done`). The list screen's top bar has a "Setup & warnings" action that reopens onboarding.

**Onboarding / setup screen** (scrollable):
1. **What KeltKey is.** One paragraph, hardware-key model.
2. **Setup.**
   - Steps: "Keep your password manager as *Preferred service*. Turn on **<app label>** under *Additional services*."
   - Button "Open passkey settings": `Intent(Settings.ACTION_CREDENTIAL_PROVIDER).setData(Uri.parse("package:" + packageName))`. On `ActivityNotFoundException`, fall back to `Settings.ACTION_SETTINGS` with the text "Open Settings › Passwords, passkeys & accounts (Samsung: General management › Passwords, passkeys, and autofill)".
   - The status line uses the framework `getSystemService(android.credentials.CredentialManager::class.java).isEnabledCredentialProviderService(ComponentName(this, KeltKeyCredentialProviderService::class.java))`. It shows "KeltKey is turned on ✓" or "Not turned on yet" and refreshes in `onResume`. Any exception shows "Status unknown".
   - The 5-service limit is explained.
   - **Never** link to `ACTION_REQUEST_SET_AUTOFILL_SERVICE`, and say "don't make KeltKey your Preferred service: it cannot fill passwords".
3. **Creating a passkey.** "Android suggests your preferred service first. Tap *Save another way* → KeltKey."
4. **Warnings card**, error-container colour:
   - Uninstalling KeltKey, *Clear storage*, factory reset, or **removing the screen lock** permanently destroys all KeltKey passkeys.
   - There is no backup: register a second authenticator for every account.
5. Button "Continue". It sets `onboarding_done`.

**Credential list** (`CredentialListViewModel` exposes `repository.observeAll().map { rows -> rows.map { CredentialItem(it, hasKey = keyStore.containsAlias(it.keystoreAlias)) } }.flowOn(Dispatchers.IO)` via `stateIn`). Rows with `hasKey == false` show a "Broken – delete" chip (error colour) instead of the security-level chip; deleting them runs the same `repository.delete`. Each card shows:
- the rpId (title),
- the user, via `displayUser`: name, or displayName, or "Unnamed account",
- a security level chip: "StrongBox" / "TEE" / "Secure hardware",
- "Created <date>" and "Last used <date | never>", in the locale's medium date format.

The empty state explains how to create the first passkey. Delete icon → `AlertDialog`: "Delete passkey for <rpId> (<user>)? You will no longer be able to sign in with it. Also remove it from the account's security settings on <rpId>." Confirm calls `repository.delete` on IO. A Keystore delete failure is still followed by the row delete, with a WARN log.

**README additions** (beginner-friendly):
- Requirements: Android Studio (latest stable) **or** JDK 17+ with the Android SDK.
- Open, build and run; `./gradlew assembleDebug`, `./gradlew testDebugUnitTest`.
- Enabling the provider on the phone. A security model summary: StrongBox/TEE, no backup, BE/BS = 0, attestation `none`, AAGUID.
- Data-loss warnings.
- Updating `privileged_apps.json`.
- Dev vs release builds, the dev signing key, and CI APK download / `adb install -r` (§16).

## 15. Deviations from the research report

| # | Research says | Design | Justification |
|---|---|---|---|
| 1 | Package `de.keltsch.keltkey` | `net.keltsch.keltkey` (debug `net.keltsch.keltkey.dev`) | Maintainer decision (R1.1) |
| 2 | Allowlist "with optional refresh" | Pinned copy only | Maintainer decision (R7.5). Refresh is backlogged |
| 3 | Onboarding detects the current Preferred service via `Settings.Secure.AUTOFILL_SERVICE` | Not detected. The app shows whether KeltKey itself is enabled (`isEnabledCredentialProviderService`, public API 34) | `AUTOFILL_SERVICE` is not a documented public key, and reading hidden secure settings is restricted for modern targetSdk. The research marked it UNVERIFIED |
| 4 | Registration step 6: "for none attestation no signature is needed" | BiometricPrompt with a CryptoObject at **creation** too, signing `authData‖clientDataHash` and self-verifying | Makes UV=1 hardware-enforced at creation. Proves the new StrongBox/TEE key works under auth-per-use (risk 4). Produces exactly the android-key `sig`, so Goal 2 needs no restructuring |
| 5 | Sign-in: increment the counter after signing | Atomic increment **before** the prompt | authData (which contains the counter) must exist before signing. A DB-side atomic increment avoids races between concurrent requests |
| 6 | Fallback to TEE on `StrongBoxUnavailableException` | Also on `ProviderException` during StrongBox generation | Research open risk 4 (StrongBox chips that reject auth-per-use) |
| 7 | Refuse SOFTWARE | Refuse SOFTWARE **and** UNKNOWN. Accept UNKNOWN_SECURE. Also require hardware-enforced user authentication | UNKNOWN_SECURE is documented as secure hardware of an unknown level. UNKNOWN gives no guarantee |
| 8 | Test strategy includes instrumented `HardwareKeyStore` tests | JVM codec tests + a manual device checklist only | Maintainer decision (R15: JVM unit tests only for the codec). No device or emulator is available in the sandbox |
| 9 | CBOR "hand-written or vetted library" | Hand-written | §8.3 |
| 10 | — | An existing credential with the same (rpId, userHandle) is replaced after a successful create | WebAuthn/CTAP2 authenticatorMakeCredential semantics for discoverable credentials. Avoids duplicate entries in the sheet |
| 11 | Privileged path: "placeholder clientDataJSON" | Well-formed clientDataJSON built from the verified origin. If a privileged caller sends no hash, it is hashed and used | Concrete choice. The browser replaces the field when it supplied the hash (UNVERIFIED on device, see §13.3) |
| 12 | — | Callers with multiple signers are rejected. Only the current signer is matched against DAL | Fail closed. Keeps the `apk-key-hash` origin well defined |
| 13 | DAL: "decide whether to cache" | No cache, fail closed offline (NetworkError) | Simplest secure choice. Caching is backlogged |
| 14 | Android 15 single-tap `BiometricPromptData` | Not used. The activity shows its own prompt on all versions | Keeps one code path for Android 14+. Backlogged |
| 15 | `transports` not discussed | `["internal","hybrid"]` | Lets desktop browsers offer the phone through system hybrid (Goal 3 expects this to work unchanged) |
| 16 | Q7 / risk 4: plan a TEE fallback also when a StrongBox key fails at use time | Implemented as a **persisted, retry-based** fallback: on a sign / self-test / `initSignature` failure of a new StrongBox key, delete it, set `strongbox_disabled`, and ask the user to retry (§10, §12.2). No automatic in-transaction regeneration | A second key would need a second BiometricPrompt within one transaction (auth-per-use). The flag guarantees the retry succeeds instead of failing the same way forever. Get-time failures do not set the flag |

## 16. Build variants, dev signing and CI (maintainer decisions: R13, R14)

### 16.1 Application IDs and labels (R13.1–R13.2)
- `android { namespace = "net.keltsch.keltkey"; defaultConfig { applicationId = "net.keltsch.keltkey" … } }`, with `buildTypes.debug { applicationIdSuffix = ".dev" }`.
- Labels: `src/main/res/values/strings.xml` has `app_name = "KeltKey"`. `src/debug/res/values/strings.xml` overrides it with `app_name = "KeltKey Dev"`. The application, service and launcher all use `@string/app_name`, so the Credential Manager settings show "KeltKey Dev" for debug installs.
- **Package-name audit:** no code or resource may hard-code the applicationId. Manifest class names are relative (`.provider.…`), and so are the intents (Context-based components) and `"package:" + packageName`. The only literal is the `provider.xml` `settingsActivity` value, a fully qualified **class** name that follows the namespace and is valid for both IDs. Extra keys are namespaced constant strings with no applicationId meaning.
- Dev and release are **separate apps**. They have separate Keystore keys, separate DB, and appear separately in the system sheet. Dev passkeys are throwaway test credentials. The README states this, and repeats that uninstalling or switching signing keys deletes all passkeys.

### 16.2 Dev signing config (R13.3–R13.5)
In `app/build.gradle.kts`:
```kotlin
val devKeystore = listOf("KELTKEY_DEV_KEYSTORE_FILE", "KELTKEY_DEV_KEYSTORE_PASSWORD", "KELTKEY_DEV_KEY_ALIAS", "KELTKEY_DEV_KEY_PASSWORD")
    .associateWith { providers.environmentVariable(it).orNull?.takeIf(String::isNotBlank) }
android {
    signingConfigs {
        if (devKeystore.values.all { it != null }) create("dev") {
            storeFile = file(devKeystore.getValue("KELTKEY_DEV_KEYSTORE_FILE")!!)
            storePassword = devKeystore.getValue("KELTKEY_DEV_KEYSTORE_PASSWORD")
            keyAlias = devKeystore.getValue("KELTKEY_DEV_KEY_ALIAS")
            keyPassword = devKeystore.getValue("KELTKEY_DEV_KEY_PASSWORD")
        }
    }
    buildTypes { debug { applicationIdSuffix = ".dev"; signingConfigs.findByName("dev")?.let { signingConfig = it } } }
}
```
- **Rules:**
  - All four variables set means the dev key is used.
  - None set means the default Android debug key.
  - Some but not all set is a **build failure**: `GradleException` naming the missing variables (never their values). Partial configuration is always a mistake and would silently produce an incompatibly signed APK.
  - If the keystore file is set but missing, the build fails the same way (checked with `file(...).exists()`).
- **Release:** no signing config is defined; release builds remain unsigned.
- **Repo hygiene:** no keystore or password is committed (`*.jks`/`*.keystore` are already ignored).
- **README:** a one-time `keytool -genkeypair -v -keystore keltkey-dev.jks -alias keltkey-dev -keyalg EC -groupname secp256r1 -validity 10000 -storetype PKCS12` (for PKCS12 the key password is the store password). Then `base64 -w0 keltkey-dev.jks`. Store four GitHub Actions secrets:
  - `KELTKEY_DEV_KEYSTORE_BASE64`
  - `KELTKEY_DEV_KEYSTORE_PASSWORD`
  - `KELTKEY_DEV_KEY_ALIAS`
  - `KELTKEY_DEV_KEY_PASSWORD`

  For local builds, export the env vars. Keep the `.jks` outside the repo, backed up privately: losing it means dev installs can no longer update in place.

### 16.3 GitHub Actions workflow (R14)
`.github/workflows/build-apk.yml`:
- **Triggers:** `on: push: branches: [main]`, `pull_request`, `workflow_dispatch`.
- **Settings:** `permissions: contents: read` at workflow level and nothing else. `concurrency: { group: build-apk-${{ github.ref }}, cancel-in-progress: true }`.
- **Job `build`** runs on `ubuntu-latest`, `timeout-minutes: 30`. Steps:
  1. `actions/checkout@v7`
  2. `actions/setup-java@v6` with `distribution: temurin`, `java-version: 17` (the AGP 9.4 minimum and default)
  3. `android-actions/setup-android@v4`, then a one-line run step `sdkmanager "platforms;android-37.0" "build-tools;37.0.0"` (pins the platform instead of relying on the runner image)
  4. `gradle/actions/setup-gradle@v6` for caching and wrapper validation
  5. **Decode dev keystore**: `env: KEYSTORE_BASE64: ${{ secrets.KELTKEY_DEV_KEYSTORE_BASE64 }}`, `run: .github/workflows/decode-keystore.sh`. The script uses `set -euo pipefail`. If `$KEYSTORE_BASE64` is empty (fork PRs, secrets not configured), it prints a `::notice::` saying the default debug key is used and exits 0. Otherwise it decodes into `$RUNNER_TEMP/keltkey-dev.jks` (`umask 077`) and appends `KELTKEY_DEV_KEYSTORE_FILE=<path>` to `$GITHUB_ENV`.
  6. **Build**: `env: KELTKEY_DEV_KEYSTORE_PASSWORD: ${{ secrets.KELTKEY_DEV_KEYSTORE_PASSWORD }}`, plus `…_KEY_ALIAS` and `…_KEY_PASSWORD` the same way. `run: ./gradlew assembleDebug testDebugUnitTest lintDebug`. Missing secrets become empty strings, which Gradle treats as unset (blank), so fork builds fall back cleanly. A configured keystore with a missing password fails loudly (§16.2).
  7. `actions/upload-artifact@v7` with name `keltkey-dev-apk`, path `app/build/outputs/apk/debug/*.apk`, `if-no-files-found: error`.
  8. `actions/upload-artifact@v7` with `if: always()`, name `reports`, paths `app/build/reports/lint-results-debug.*`, `app/build/reports/tests/` and `app/build/test-results/`, `if-no-files-found: ignore`.
  9. Cleanup step `if: always()`: `rm -f "$RUNNER_TEMP/keltkey-dev.jks"`.
- **Workflow rules:** no `${{ }}` inside any `run:`; values go through step `env:`. Inline runs are at most 1–2 lines. No container/GHCR steps: the container-publishing parts of the repo CI conventions do not apply to an Android APK, and the maintainer explicitly ruled them out.
- **Secrets:** storing the signing keystore as Actions secrets is the maintainer's explicit choice. The only alternative would be committing it, which is ruled out.
- **README:**
  - **Get the APK:** Actions tab → run → *Artifacts* → `keltkey-dev-apk`, then unzip.
  - **Enable debugging on a Pixel:** Settings › About phone, tap *Build number* 7 times; then Settings › System › Developer options, turn on *USB debugging* (or *Wireless debugging* and `adb pair`).
  - **Install:** `adb install -r app-debug.apk`. `-r` updates in place and keeps passkeys, but only if the APK is signed with the same dev key.

## 17. Out of scope / backlog

android-key attestation (Goal 2, §11); allowlist refresh; DAL caching and `include` statements; `get_login_creds`-only asset links; `http://localhost` RPs; Android 15 single-tap; `credProps` extension output; in-transaction (no-retry) TEE regeneration after a StrongBox use-time failure and a UI to re-enable StrongBox; instrumented Keystore tests and unit tests for `DigitalAssetLinks.matches`/options parsing; release signing / Play publishing; Goal 0 follow-ups (a proxy is ruled out; the coexistence UX is included here), Goals 3 and 4.
