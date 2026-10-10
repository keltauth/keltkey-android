# Implementation Plan: KeltKey Goal 1 — on-device passkeys

Related: [requirements](requirements.md) · [design](design.md). "§N" means a section of design.md; follow it literally.

**Conventions**
- `$WT` = the repo root (worktree `/projects/sandbox/keltkey/.worktrees/on-device-passkeys`, branch `feat/on-device-passkeys`). Use absolute paths.
- Baseline gate (from task 3 on; earlier tasks run only the commands in their own *Verify*): `./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug`. Lint keeps the default `abortOnError = true` with no baseline: fix every error; a kept warning needs a justification in the PR body or a targeted `@Suppress`/`tools:ignore` with a comment.
- Commit after each task that passes its verification (Conventional Commits, e.g. `build: add Gradle wrapper and Android project skeleton`). Never commit `local.properties`, the SDK, keystores or `.agents/`.
- No emulator or StrongBox device is available during development. On-device behaviour (§13.3) is maintainer-verified and is never claimed as tested.

## Tasks

- [x] 1. Install the Android SDK outside the repo and point the project at it
  - Download `https://dl.google.com/android/repository/commandlinetools-linux-16111833_latest.zip` and unzip it so that `/projects/android-sdk/cmdline-tools/latest/bin/sdkmanager` exists.
  - `yes | sdkmanager --sdk_root=/projects/android-sdk --licenses`, then `sdkmanager --sdk_root=/projects/android-sdk "platforms;android-37.0" "build-tools;37.0.0" "platform-tools"`.
  - Write `$WT/local.properties` with `sdk.dir=/projects/android-sdk` (gitignored, never committed).
  - Verify: `/projects/android-sdk/platforms/android-37.0/android.jar` exists; `git status --porcelain` does not list `local.properties`.
  - _Requirements: 1.1, 15.2_

- [x] 2. Generate the Gradle 9.8.1 wrapper before any AGP build script exists
  - Create a temporary `settings.gradle.kts` containing only `rootProject.name = "KeltKey"`.
  - Run `gradle wrapper --gradle-version 9.8.1 --distribution-type bin --gradle-distribution-sha256-sum dce76f55f8e251a3a1f130eb120f30b3d271de2b76c9b0729d316b5a1b6dc01f` once with system Gradle; use only `./gradlew` afterwards.
  - `gradlew` is executable; `gradle-wrapper.properties` contains `distributionSha256Sum`.
  - Files: `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.{jar,properties}`, `settings.gradle.kts`.
  - Verify: `./gradlew --no-daemon --version` prints Gradle 9.8.1.
  - _Requirements: 14.2, 16.1_

- [x] 3. Create the Android project skeleton (§2, §3, §5, §16.1, §16.2)
  - `gradle/libs.versions.toml` with exactly the §2 versions (AGP 9.4.1, compose plugin 2.4.21, KSP 2.3.12, Room 2.8.5 incl. plugin, credentials 1.6.0, biometric 1.1.0, fragment-ktx 1.9.1, activity-compose 1.13.0, core-ktx 1.19.1, lifecycle 2.11.0, Compose BOM 2026.09.00, coroutines 1.11.0, junit 4.13.2).
  - `settings.gradle.kts` (`google()`, `mavenCentral()`, `FAIL_ON_PROJECT_REPOS`, `include(":app")`); root `build.gradle.kts` (plugins `apply false`); `gradle.properties` (`-Xmx4g`, `android.useAndroidX=true`, `kotlin.code.style=official`, `android.nonTransitiveRClass=true`).
  - `app/build.gradle.kts`: plugins `com.android.application`, kotlin compose, ksp, `androidx.room` (not `org.jetbrains.kotlin.android`); namespace and applicationId `net.keltsch.keltkey`; minSdk 34, compile/targetSdk 37; versionCode 1, versionName `0.1.0`; Java/JVM target 17; `buildFeatures.compose = true`; `room { schemaDirectory("$projectDir/schemas") }`; debug `applicationIdSuffix = ".dev"`; release without signing config; the §16.2 dev `signingConfigs` block with the partial-env and missing-file `GradleException`s (naming variables, never values).
  - Manifest with the §5 `<application>` attributes (`allowBackup="false"`, `dataExtractionRules`) and exported launcher `.ui.MainActivity`; `data_extraction_rules.xml` and `themes.xml` verbatim from §5; `strings.xml` (`app_name` "KeltKey"), `colors.xml`; `src/debug/res/values/strings.xml` (`app_name` "KeltKey Dev"); adaptive icon (vector key glyph).
  - Minimal `ui/MainActivity.kt` (placeholder `Text`) and `ui/theme/Theme.kt` (`KeltKeyTheme` with dynamic colour schemes).
  - Apply the §2 version contingency only if resolution fails, and record it for the PR body.
  - Verify: `./gradlew --no-daemon assembleDebug lintDebug` succeeds; `aapt2 dump badging` on `app/build/outputs/apk/debug/app-debug.apk` shows `package: name='net.keltsch.keltkey.dev'` and `application-label:'KeltKey Dev'`; `KELTKEY_DEV_KEY_ALIAS=x ./gradlew --no-daemon help` fails naming the three missing variables.
  - _Requirements: 1.1, 9.1, 9.2, 13.1, 13.3, 13.4, 13.5_

- [x] 4. Implement the pure-Kotlin WebAuthn/CBOR codec with JVM unit tests (§8, §13.1)
  - Package `net.keltsch.keltkey.webauthn`, no `android.*` and no `org.json` imports.
  - `WebAuthn.kt` (§8.1, AAGUID `a3b129e7-c506-4636-93af-f263c305f1dd`), `Base64Url.kt` (§8.2), `Cbor.kt` (§8.3: `UnsignedInt`, `NegativeInt`, `ByteString`, `TextString`, `CborArray`, `CborMap`; shortest heads, bytewise-sorted keys, duplicate keys throw), `CoseKey.kt` (§8.4 incl. `internal fun unsigned32`), `AuthenticatorData.kt` (§8.5), `AttestationObject.kt` (§8.6, sealed `AttestationStatement` with `None` and the `// EXTENSION POINT (android-key):` comment), `ClientDataJson.kt` (§8.7, CCDToString escaping with lowercase `\u00xx`).
  - Tests in `app/src/test/java/net/keltsch/keltkey/webauthn/`: `CborTest`, `CoseKeyTest`, `AuthenticatorDataTest`, `AttestationObjectTest`, `ClientDataJsonTest`, `Base64UrlTest`, `WebAuthnRoundTripTest` with every §13.1 case, including `(flags and 0x18) == 0` and the `"AQ=="`/`"AQ"`/`"AR"` canonicalisation case.
  - Verify: `./gradlew --no-daemon testDebugUnitTest` passes with all 7 classes and 0 failures; `grep -rE 'import (android|org\.json)' app/src/main/java/net/keltsch/keltkey/webauthn/*.kt` prints nothing.
  - _Requirements: 4.1, 4.3, 5.2, 5.3, 6.3, 15.1, 15.2, 15.3_

- [x] 5. Implement the error model and the `webauthn.json` layer (§7, §8.8, §12.4)
  - `authenticator/AuthenticatorException.kt`: `enum Reason` with every §12.4 row (UserCancelled, InvalidRequest, UnsupportedAlgorithm, CredentialExcluded, CallerNotVerified, OriginMismatch, AssetLinksUnavailable, NoScreenLock, NotAllowed, StrongBoxRetry, KeyInvalidated, SoftwareKeyRefused, KeyGenerationFailed, CredentialNotFound, Internal) and `class AuthenticatorException(reason, message, cause)`.
  - `webauthn/json/RpIdValidator.kt` (§7, `lowercase(Locale.ROOT)`).
  - `CreationOptions.kt` / `RequestOptions.kt` (§7): raw `rpId: String?`, never resolved here; canonical `excludeCredentialIds` / `allowCredentialIds`; 65,536-char and 256-entry caps; `requestedAttestation`. Also: `rp` must be a JSON object; a descriptor without `type` counts as `public-key`; `alg` read with `optLong("alg", Long.MIN_VALUE)`; `rp.name`, `user.name`, `user.displayName` must be strings when present.
  - `ResponseJson.kt` (§8.8) for registration and assertion JSON.
  - The 32-byte `clientDataHash` check lives only in `CallerVerifier` (task 8), never in the parsers.
  - Verify: `./gradlew --no-daemon assembleDebug testDebugUnitTest` succeeds.
  - _Requirements: 4.2, 5.2, 8.1, 8.2_

- [x] 6. Implement hardware key storage (§10)
  - `keystore/SecurityLevel.kt`: `STRONGBOX`, `TRUSTED_ENVIRONMENT`, `UNKNOWN_SECURE` with labels "StrongBox", "TEE", "Secure hardware" from string resources.
  - `keystore/HardwareKeyStore.kt`: `generateCredentialKey(alias, attestationChallenge)` with auth-per-use (`setUserAuthenticationParameters(0, BIOMETRIC_STRONG or DEVICE_CREDENTIAL)`), StrongBox→TEE fallback on `StrongBoxUnavailableException` or `ProviderException`, `KeyInfo` level mapping plus `isUserAuthenticationRequirementEnforcedBySecureHardware` (SOFTWARE/UNKNOWN → delete key, `SoftwareKeyRefused`); `initSignature` (`KeyPermanentlyInvalidatedException` → KeyInvalidated, missing entry → CredentialNotFound); `publicKey`, `containsAlias`, `delete` (WARN on failure); `strongboxDisabled` / `disableStrongBox()` in `keystore_prefs` written with `commit()`; `// EXTENSION POINT (android-key):` at `attestationChallenge`.
  - Verify: `./gradlew --no-daemon assembleDebug lintDebug` succeeds. Key generation itself is maintainer-verified (§13.3 #7, #8).
  - _Requirements: 2.1, 2.2, 2.3, 2.4, 2.5, 3.1, 3.5, 5.2, 5.3_

- [x] 7. Implement Room persistence and the app container (§6)
  - `data/CredentialEntity.kt` (§6 table and indexes, plain `class`); `data/DisplayUser.kt` with `fun CredentialEntity.displayUser(unnamed: String): String` (name, else displayName, else the passed "Unnamed account" string), the single owner used by service, activities and UI.
  - `data/CredentialDao.kt` with every §6 query incl. the `sign_count < 4294967295` guard; `data/KeltKeyDatabase.kt` (version 1, `exportSchema = true`, `keltkey.db`).
  - `data/CredentialRepository.kt`: `nextSignCount`, `insertReplacing`, `delete` with the §6 ordering in `withTransaction` (Keystore deletes of replaced rows after commit); `observeAll`, `findById`, `findByRpId`, `touch`.
  - `KeltKeyApplication.kt` + `AppContainer.kt` with lazy `db`, `repository`, `keyStore`.
  - Commit the generated `app/schemas/net.keltsch.keltkey.data.KeltKeyDatabase/1.json`.
  - Verify: `./gradlew --no-daemon assembleDebug` succeeds; the schema file contains table `credentials`, the unique `keystore_alias` index and the `(rp_id, user_handle)` index.
  - _Requirements: 4.4, 4.6, 6.4, 6.5, 12.2_

- [x] 8. Implement caller verification (§9)
  - Pinned allowlist: `curl -fsSL -o app/src/main/res/raw/privileged_apps.json https://www.gstatic.com/gpm-passkeys-privileged-apps/apps.json` (verbatim); check with `python3 -m json.tool`; record date and `sha256sum` for README and PR body.
  - `verification/PrivilegedAllowlist.kt` (reads `R.raw.privileged_apps` lazily, once, no refresh).
  - `verification/DigitalAssetLinks.kt`: HttpsURLConnection, 5 s timeouts, no redirects, 200 only, 256 KiB cap, on IO; pure `matches(json, pkg, fp)` (colon-hex, case-insensitive, `include` not followed); AssetLinksUnavailable vs CallerNotVerified mapping.
  - `verification/VerifiedClient.kt` and `verification/CallerVerifier.kt` with the §9 decision tree. Privileged path: normalise origin to `https://host` plus `:port` only if the port is neither -1 nor 443, and use it in `clientDataJson` and `VerifiedClient.origin`; length-check a request `clientDataHash` (exactly 32 bytes, else Internal) on this path only. Native path: ignore a request `clientDataHash` with a WARN, reject multiple signers, origin `android:apk-key-hash:<b64u(sha256(cert))>`.
  - Add `allowlist`, `assetLinks`, `callerVerifier` to `AppContainer`; add `INTERNET` permission (§5).
  - Verify: `./gradlew --no-daemon assembleDebug lintDebug` succeeds.
  - _Requirements: 7.1, 7.2, 7.3, 7.4, 7.5_

- [x] 9. Implement the `Authenticator` core (§12.2, §12.3)
  - `prepareRegistration`, `abortRegistration`, `completeRegistration`, `prepareAssertion`, `completeAssertion` exactly as §12.2 steps 4/6 and §12.3 steps 7/9: exclusion against `client.rpId` before key generation; `canAuthenticate` (NoScreenLock); 32-byte `SecureRandom` ID, alias `kk_<b64u>`; authData built with `client.rpId`; StrongBox recovery (delete key, `disableStrongBox()`, `StrongBoxRetry`); `nextSignCount` before the prompt; `touch` after signing (failure only logged at WARN); `selectAttestation` always `None`.
  - `completeRegistration(prepared, authedSignature)` signs with the `Signature` returned by BiometricPrompt and self-verifies against a public key reconstructed from the COSE x/y inside `authData` (`ECPublicKeySpec`, secp256r1).
  - All key-deletion cleanup (`abortRegistration`, the §12.2 step 8 try/finally) runs in `withContext(NonCancellable + Dispatchers.IO)`.
  - Place the four §11 `// EXTENSION POINT (android-key):` comments; add `authenticator` to `AppContainer`.
  - Verify: baseline gate succeeds.
  - _Requirements: 2.4, 2.5, 2.6, 3.3, 4.1, 4.4, 4.5, 4.6, 5.1, 5.2, 5.3, 6.1, 6.3, 6.4, 6.5_

- [x] 10. Implement the Credential Manager provider (§4, §5, §12)
  - `provider/ProviderErrors.kt`: §12.4 Reason → create/get exception mapping and user-facing strings (incl. StrongBoxRetry and KeyInvalidated dialogs) in `strings.xml`.
  - `provider/PendingIntents.kt` (§12.1): process-wide `AtomicInteger` request code; `setIdentifier("get:"+id)` / `("create:"+requestCode)`; `FLAG_MUTABLE or FLAG_UPDATE_CURRENT`, never ONE_SHOT; `EXTRA_CREDENTIAL_ID = "net.keltsch.keltkey.extra.CREDENTIAL_ID"`.
  - `provider/BiometricAuth.kt` (§4): `suspendCancellableCoroutine`, `BIOMETRIC_STRONG or DEVICE_CREDENTIAL`, no negative button, `onAuthenticationFailed` non-terminal, null cryptoObject → Internal, `invokeOnCancellation { cancelAuthentication() }`, `isActive` guard.
  - `provider/ProviderStatusScreen.kt`: progress indicator and error `AlertDialog`; `onDismissRequest` behaves like OK (returns the mapped exception, `finish()`).
  - `provider/CreatePasskeyActivity.kt` / `GetPasskeyActivity.kt` (`FragmentActivity`): §12.2 / §12.3 in order; recreated activity (`savedInstanceState != null`) returns cancellation and finishes; an `OnBackPressedCallback` cancels the job and returns `Create/GetCredentialCancellationException` with `RESULT_OK`; prompt title/subtitle from `client.rpId` and `displayUser()`.
  - `provider/KeltKeyCredentialProviderService.kt` (§12.1): `SupervisorJob + Dispatchers.IO` scope cancelled in `onDestroy`, per-callback jobs cancelled via `cancellationSignal`; one `CreateEntry` titled `getString(R.string.app_name)` with `setDescription(getString(R.string.create_entry_description))`; a `PublicKeyCredentialEntry` per row after `containsAlias` and allow-set filtering; non-passkey options ignored; DB errors → Unknown exceptions; `onClearCredentialStateRequest` → `onResult(null)`.
  - Manifest: the §5 `<service>` block verbatim; both activities `exported="false"`, `excludeFromRecents="true"`, `Theme.KeltKey.Transparent`, §4 `configChanges`. `res/xml/provider.xml` verbatim from §5 (only `androidx.credentials.TYPE_PUBLIC_KEY_CREDENTIAL`, `settingsActivity="net.keltsch.keltkey.ui.MainActivity"`).
  - Verify: baseline gate succeeds; `aapt2 dump xmltree --file AndroidManifest.xml app/build/outputs/apk/debug/app-debug.apk` shows the service with `BIND_CREDENTIAL_PROVIDER_SERVICE`, the `android.credentials.provider` meta-data, and both activities with `exported=false`.
  - _Requirements: 1.2, 1.3, 1.4, 1.5, 1.6, 3.2, 3.3, 3.4, 3.5, 6.2, 7.3, 12.3_

- [x] 11. Build the Compose app UI (§14)
  - `ui/onboarding/OnboardingScreen.kt`, every §14 section in order:
    - settings button `Intent("android.settings.CREDENTIAL_PROVIDER").setData(Uri.parse("package:" + packageName))` (literal string, with a comment that the constant is public only from API 35, avoiding InlinedApi); `ActivityNotFoundException` → `Settings.ACTION_SETTINGS` with the fallback text;
    - status line via `CredentialManager.isEnabledCredentialProviderService(...)`, refreshed in `onResume`, any exception → "Status unknown"; explain the 5-service limit;
    - "Save another way → KeltKey" hint; never reference `ACTION_REQUEST_SET_AUTOFILL_SERVICE`; tell the user not to make KeltKey the Preferred service;
    - warnings card (uninstall, *Clear storage*, factory reset, removing the screen lock destroy all passkeys; no backup, register a second authenticator) plus "Registering the same account again replaces the previous KeltKey passkey for it."
  - `ui/credentials/CredentialListViewModel.kt`: `observeAll().map { … hasKey = containsAlias … }.flowOn(IO).stateIn(...)`, `delete(entity)` on IO.
  - `ui/credentials/CredentialListScreen.kt`: cards with rpId, `displayUser()`, security-level chip or "Broken – delete", created/last-used dates (medium locale format); empty state; §14 delete confirmation dialog; "Setup & warnings" top-bar action.
  - `ui/MainActivity.kt`: `ComponentActivity` with `KeltKeyTheme`, switching on `ui_prefs`/`onboarding_done`; no navigation library.
  - Verify: baseline gate succeeds with no `InlinedApi`/`NewApi` errors.
  - _Requirements: 10.1, 10.2, 10.3, 10.4, 10.5, 10.6, 11.1, 11.2, 12.1, 12.2, 12.3, 12.4_

- [x] 12. Add the CI workflow (§16.3)
  - `.github/workflows/build-apk.yml`: on push to `main`, `pull_request`, `workflow_dispatch`; `permissions: contents: read` only; concurrency group; steps in order: checkout@v7, setup-java@v6 (temurin 17), setup-android@v4 + `sdkmanager "platforms;android-37.0" "build-tools;37.0.0"` (36 if the contingency was used), setup-gradle@v6, decode keystore, build (`./gradlew assembleDebug testDebugUnitTest lintDebug`, secrets only via `env:`), upload-artifact@v7 `keltkey-dev-apk`, upload-artifact@v7 `reports` (`if: always()`), cleanup. No `${{ }}` inside any `run:`.
  - `.github/workflows/decode-keystore.sh`: `set -euo pipefail`, `umask 077`; empty secret → `::notice::` and exit 0; otherwise decode to `$RUNNER_TEMP/keltkey-dev.jks` and append `KELTKEY_DEV_KEYSTORE_FILE` to `$GITHUB_ENV`; executable in git (`git update-index --chmod=+x`).
  - Verify: `bash -n` on the script; `yaml.safe_load` parses the workflow; `env -i PATH=$PATH KEYSTORE_BASE64= GITHUB_ENV=/tmp/ghenv RUNNER_TEMP=/tmp bash .github/workflows/decode-keystore.sh` prints the notice and exits 0; a base64 round-trip of a dummy file reproduces it and writes `KELTKEY_DEV_KEYSTORE_FILE=` to `/tmp/ghenv`; `git ls-files -s` shows mode 100755.
  - _Requirements: 14.1, 14.2, 14.3, 14.4, 14.5_

- [x] 13. Extend the README (§13.3, §14, §16)
  - Keep the existing sections, licence line and AI-assistance note. Status: "Goal 1 implemented, device testing by maintainer pending".
  - Building: Android Studio or JDK 17+ with the Android SDK; `local.properties` `sdk.dir` or `ANDROID_HOME`; `./gradlew assembleDebug`, `./gradlew testDebugUnitTest`.
  - Phone: enable developer options and USB/wireless debugging on a Pixel, get the CI artifact, `adb install -r`; turn KeltKey on as an Additional service and keep the password manager Preferred; try it on https://webauthn.io.
  - Security model and limitations: StrongBox/TEE, software keys refused (emulators may fail), UV on every use, BE/BS = 0, no sync or backup, `none` attestation (android-key is Goal 2), this phone only (computer use is Goal 3), AAGUID.
  - Data-loss warnings incl. the replacement warning; updating `privileged_apps.json` (curl command, pinned date and SHA-256); dev vs release builds, `keytool` command, the four secrets.
  - "Maintainer-verified checks": the §13.3 checklist, stating that no emulator or StrongBox device was available during development.
  - Verify: Markdown renders (no broken fences); `./gradlew --no-daemon assembleDebug` still passes.
  - _Requirements: 11.3, 16.1, 16.2, 16.3, 16.4, 16.5, 16.6_

- [x] 14. Final verification and audits
  - From `./gradlew --no-daemon clean`, run the baseline gate; `app/build/reports/lint-results-debug.txt` reports 0 errors; justify any kept warning for the PR body.
  - Application-ID audit (§16.1): literal `net.keltsch.keltkey` in `app/src/main` only in `namespace`/`applicationId`, `provider.xml` `settingsActivity`, `EXTRA_CREDENTIAL_ID` and package declarations.
  - All four `EXTENSION POINT (android-key)` comments present; no `TODO` hiding missing design behaviour; no export path for keys or credential data; no `local.properties`, keystore or SDK file staged.
  - Record for the PR body: commands and results, allowlist date and SHA-256, any version contingency, kept lint warnings, and the maintainer-verified on-device items (§13.3 #1–8, `settingsActivity` with `.dev`, `isEnabledCredentialProviderService`, the `android.settings.CREDENTIAL_PROVIDER` `package:` URI, emulator security level, StrongBox retry).
  - Verify: baseline gate exits 0; `git status --porcelain` is clean (`.agents/` is gitignored).
  - _Requirements: 5.3, 9.3, 13.2, 13.5, 14.2, 15.2_
