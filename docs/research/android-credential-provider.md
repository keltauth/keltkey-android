# KeltKey: Android passkey provider research

Research only, no code changes. Sources checked October 2026. The newest dev-doc pages are dated 2026; AOSP sources come from the `android14-release`, `android15-release`, `android16-release` and `main` branches. Items marked **UNVERIFIED** could not be confirmed from an authoritative source and need a test on a real device.

Goal numbers are the former roadmap goals, listed under *Specs* in [TECHNICAL.md](../../TECHNICAL.md#specs). Question numbers (Q1–Q12) are the original research questions.

## Executive summary

KeltKey can be built as a **passkey-only** Credential Manager provider on Android 14+. Android does **not** require a provider to handle passwords. Each provider declares its capabilities in `provider.xml`, and the framework only contacts a provider for request types it declared. Up to **5** credential services can be on at once: one **Preferred service** and up to four **Additional services**. That limit is the same in Android 14, 15 and 16. The Preferred service slot also controls the single **Autofill service**. KeltKey has no autofill service, so making it the Preferred service would switch off classic password autofill for most apps.

**Recommendation for Goal 0: coexistence, not proxy.** Keep the user's password manager (Google Password Manager, Bitwarden, Samsung Pass, …) as the **Preferred service** and turn KeltKey on as an **Additional service**.

- **Sign-in:** Android shows passkeys and passwords from all enabled providers in one merged sheet.
- **Creating a passkey:** the sheet defaults to the Preferred provider. To store the passkey in KeltKey, the user taps "Save another way" and picks KeltKey. That is one extra tap, and it is a deliberate "use my hardware key" choice.

A proxy is not possible. There is no API that lets one provider query another, and it isn't needed anyway. KeltKey's onboarding should guide users to this setup and warn them never to make KeltKey the Preferred service.

Goal 1 is fully feasible:
- EC P-256 keys generated in StrongBox (TEE as fallback) can produce ES256 signatures.
- Keys can require user authentication on every use, enforced by the hardware.
- BE/BS flags set to 0 mark the credentials as device-bound.
- Attestation `none` by default, with `android-key` attestation as an option.

---

## Goal 0: coexistence with password managers

### Q1. Does Android expect a provider to handle passwords too?

**No.** A provider lists what it supports in `res/xml/provider.xml` using `<capability>` entries. The official example lists both types, but the settings-page example in the same guide lists **only** `TYPE_PUBLIC_KEY_CREDENTIAL` ([credential-provider guide](https://developer.android.com/identity/sign-in/credential-provider)).

The framework enforces this. In `CredentialManagerServiceImpl.initiateProviderSessionForRequestLocked`, a provider session is only created when `isServiceCapableLocked(requestOptions)` finds a matching capability. Otherwise it logs "Service does not have the required capabilities" and skips the provider (AOSP `frameworks/base/services/credentials/.../CredentialManagerServiceImpl.java`, android14-release).

**Effect on password requests:** KeltKey is never bound for them. Other enabled providers answer them. If a request asks for both a password and a passkey, KeltKey only gets the passkey option (`BeginGetPublicKeyCredentialOption`). The service should still ignore any option type it doesn't recognise, as the guide's sample does with its `else -> Log.i(TAG, "Request not supported")` branch.

Recommended `provider.xml`:
```xml
<credential-provider xmlns:android="http://schemas.android.com/apk/res/android"
    android:settingsActivity="de.keltsch.keltkey.SettingsActivity">
  <capabilities>
    <capability name="androidx.credentials.TYPE_PUBLIC_KEY_CREDENTIAL" />
  </capabilities>
</credential-provider>
```
Note: the guide's first example uses the `androidx.credentials.` prefix for `TYPE_PUBLIC_KEY_CREDENTIAL`, but its settings example uses `android.credentials.`. The constant `PublicKeyCredential.TYPE_PUBLIC_KEY_CREDENTIAL` is `"androidx.credentials.TYPE_PUBLIC_KEY_CREDENTIAL"`, so use that value. **UNVERIFIED** whether the `android.` form also works; test it once.

### Q2. How many providers can be on, and what are Preferred vs Additional services?

**Five in total, the same on Android 14, 15 and 16.** AOSP Settings sets `MAX_SELECTABLE_PROVIDERS = 5` in `CredentialManagerPreferenceController.java` on all three release branches and on `main`. The method `hasProviderLimitBeenReached` keeps one slot for the primary provider, so the result is **1 Preferred + up to 4 Additional**. The user-facing error reads "You can only have 5 services on" / "You can have up to 5 passwords, passkeys, and data services active at the same time" (Settings `strings.xml`: `credman_limit_error_msg_title`, `credman_error_message`).

The settings screen, *Settings › Passwords, passkeys & accounts* (Samsung: *General management › Passwords, passkeys, and autofill*), has two parts:
- **Preferred service** (`credman_chosen_app_title`), described in Settings as the "Preferred service for passwords, passkeys & autofill". The confirmation dialog says new passwords and passkeys will be saved there from now on (`credman_autofill_confirmation_message`).
- **Additional services** (`credman_credentials`): turn on others "if you'd like them to provide suggestions too" (`credman_main_settings_intro_text`).

**How this ties to the single Autofill slot.** When the user picks a Preferred service, `DefaultCombinedPicker.setDefaultKey` does two things:
- It writes that app's **AutofillService** into `Settings.Secure.AUTOFILL_SERVICE`.
- If the app has no AutofillService, it writes the placeholder `"credential-provider"` instead. On Android 15+, when the `autofillCredmanDevIntegration` flag is on, it writes the system's `CredentialAutofillService` instead.

That system `CredentialAutofillService` has an **empty `onFillRequest`**. It only serves fields where the calling app explicitly attached a Credential Manager request (`onFillCredentialRequest`) (AOSP `packages/CredentialManager/.../autofill/CredentialAutofillService.kt`).

Developers can also open these screens with intents: `android.settings.CREDENTIAL_PROVIDER` for the overview, `ACTION_REQUEST_SET_AUTOFILL_SERVICE` for the Preferred picker ([guide, "Settings intents"](https://developer.android.com/identity/sign-in/credential-provider)).

**So, if a user picks KeltKey as Preferred:**
- **Classic autofill breaks.** Password managers fill fields in ordinary apps (and in Chrome's third-party autofill mode, [Chrome blog](https://developers.googleblog.com/en/chrome-3p-autofill-services/)) through the AutofillService. KeltKey has none, so that autofill is lost. Google Password Manager inside Chrome uses Chrome's own built-in filling and is probably unaffected (**UNVERIFIED**).
- **Credential Manager passwords still work.** GPM or Bitwarden can stay on as Additional services, and apps that call Credential Manager's `getCredential` still get their passwords.
- **New passwords have no place to go.** KeltKey would become the default save target, but it cannot store passwords. Where the user lands then is **UNVERIFIED** (see Q3).

**Conclusion:** the password manager should be Preferred, and KeltKey should be Additional.

### Q3. What does the system sheet show, and can the user choose where a new passkey goes?

- **Sign-in:** the system "aggregates credentials from all credential providers" that are enabled ([guide](https://developer.android.com/identity/sign-in/credential-provider)). It shows one merged list with titles such as "Choose a saved passkey for …" and a "Sign in another way" entry. The hybrid option "From another device" is also offered (AOSP `packages/CredentialManager/res/values/strings.xml`). Since Android 14, Chrome uses Credential Manager, so passkeys from third-party providers also show up on websites ([Chrome blog](https://developer.chrome.com/blog/passkeys-on-credential-manager)).
- **Creation:** the user can choose. The UI picks the starting entry in `DataConverter.toActiveEntry` in this order:
  1. a provider the calling app asked for via `preferDefaultProvider`, which only works for callers with the override permission;
  2. otherwise the user's **Preferred (primary) provider**;
  3. otherwise the create entry with the most recent `lastUsedTime` across providers.

  The framework fills the default from `Settings.Secure.CREDENTIAL_SERVICE_PRIMARY` (`CreateRequestSession` → `defaultProviderId`). The user can always switch with **"Save another way"** / "Choose where to save your passkeys" (`string_more_options`, `choose_provider_title`).

  Consequence: if KeltKey is Additional and the Preferred provider also supports passkeys, every new passkey needs "Save another way → KeltKey". If the Preferred provider is passwords-only, KeltKey can win step 3 by setting a recent `lastUsedTime` on its `CreateEntry` (**UNVERIFIED** in practice).
- **Android 15 single tap:** when a provider adds `BiometricPromptData` to its entry, the default entry can show the biometric prompt directly in the sheet, with a link to more options. This is single-account only and is skipped when the device requires PIN-only authentication ([single-tap guide](https://developer.android.com/identity/sign-in/single-tap-biometric)).

### Q4. Proxy: can KeltKey forward password requests to another manager?

**Not feasible, and not needed.**
- There is no API for one `CredentialProviderService` to call another. Only the system binds providers (`BIND_CREDENTIAL_PROVIDER_SERVICE`, [guide](https://developer.android.com/identity/sign-in/credential-provider)).
- If KeltKey called `CredentialManager.getCredential()` itself, it would do so as a normal client app. Android would identify the request as coming from KeltKey's own package, not the app the user is signing in to. Password managers match passwords to that calling package or its Digital Asset Links, so it would return the wrong credentials, or none. It would also need an Activity and would open a second system sheet.
- Implementing `AutofillService` and relaying to another manager has the same problems. It would also put plaintext passwords inside KeltKey, which goes against the project's security goal.

Android's own merge of up to 5 providers already does what the proxy idea wanted.

**Recommendation:** coexistence. Concrete product requirements:
1. Declare only `TYPE_PUBLIC_KEY_CREDENTIAL`.
2. In onboarding, detect the current Preferred service. Read `Settings.Secure.AUTOFILL_SERVICE`, or use `CredentialManager`'s provider list if it's accessible (**UNVERIFIED**). Then deep-link with `android.settings.CREDENTIAL_PROVIDER` and tell the user to "turn KeltKey on under *Additional services*; keep your password manager as Preferred".
3. Never send the user to `ACTION_REQUEST_SET_AUTOFILL_SERVICE`, the Preferred picker.
4. Explain the "Save another way → KeltKey" step for new passkeys.
5. Handle the 5-provider limit: if KeltKey can't be enabled, explain why.

### Q5. OEM differences

- **Samsung One UI 6+ (Android 14+):** same model with different menu paths: *Settings › General management › Passwords, passkeys, and autofill › Preferred service*, with Samsung Pass as the usual default ([Samsung support](https://www.samsung.com/us/support/answer/ANS00082282/)). Other providers are turned on with per-provider toggles ([Corbado FAQ](https://www.corbado.com/faq/how-to-create-passkey-samsung-device-without-samsung-pass)). Samsung Internet (`com.sec.android.app.sbrowser`) is on Google's privileged-browser allowlist (see Q6). One UI 7 has user reports of autofill-detection bugs ([Samsung community](https://eu.community.samsung.com/t5/galaxy-s25-series/one-ui-7-android-autofill-password-managers-not-recognising-they/td-p/11632374)).
- **Other OEMs:** "some Android devices from a small number of OEMs do not support third party passkey providers in Android 14" ([passkeys.dev](https://passkeys.dev/docs/reference/android/)). Some Xiaomi HyperOS builds hide the settings page; a third-party app exists to work around that ([CredentialProviderManager](https://github.com/dingwen07/CredentialProviderManager)).
- **Managed devices:** Android Enterprise can restrict which apps may be credential providers on Android 14+ ([Intune discussion](https://techcommunity.microsoft.com/discussions/microsoft-intune/android-15---credentialproviderpolicy-not-surfaced-by-intune/4276373/replies/4517867)).

---

## Goal 1: on-device passkey provider

### Q6. Minimal components and origin validation

**Libraries.** The provider classes (`androidx.credentials.provider.*`, such as `CredentialProviderService`, `PendingIntentHandler` and `CallingAppInfo`) ship in the main `androidx.credentials:credentials` artifact. There is no separate "credentials-provider" artifact in the release notes. Latest stable is **1.6.0** (8 Apr 2026); latest alpha is 1.7.0-alpha03 (29 Jul 2026) ([release notes](https://developer.android.com/jetpack/androidx/releases/credentials)). Use 1.6.0. KeltKey does not need `credentials-play-services-auth`, which is for client apps on older Android versions. Also add `androidx.biometric`.

**Components:**
1. **Manifest `<service>`** extending `CredentialProviderService`, with:
   - `android:exported="true"`
   - `android:permission="android.permission.BIND_CREDENTIAL_PROVIDER_SERVICE"`, so only the system can bind
   - intent filter `android.service.credentials.CredentialProviderService`
   - `<meta-data android:name="android.credentials.provider" android:resource="@xml/provider"/>`

   ([guide](https://developer.android.com/identity/sign-in/credential-provider))
2. **Service callbacks** (the query phase: fast, no UI, every entry carries a `PendingIntent`):
   - `onBeginCreateCredentialRequest`: for `BeginCreatePublicKeyCredentialRequest`, return one `CreateEntry` (the account label "KeltKey").
   - `onBeginGetCredentialRequest`: for each `BeginGetPublicKeyCredentialOption`, parse `requestJson` (rpId, allowCredentials) and return one `PublicKeyCredentialEntry` per matching stored credential.
   - `onClearCredentialStateRequest`: no-op or clear any stored "last selected" state.
3. **PendingIntent rules:** use `FLAG_MUTABLE`, never `FLAG_ONE_SHOT`, and a unique request code per entry. Put the credential ID in the extras ([guide](https://developer.android.com/identity/sign-in/credential-provider)).
4. **Two activities** (the selection phase):
   - **Create:** `PendingIntentHandler.retrieveProviderCreateCredentialRequest(intent)` → validate the caller → BiometricPrompt → generate the key → build the attestation response JSON → `PendingIntentHandler.setCreateCredentialResponse` → `setResult(RESULT_OK)` → `finish()`.
   - **Get:** the same flow with `retrieveProviderGetCredentialRequest` → sign → `setGetCredentialResponse`.
5. Optionally, a **settings activity** referenced from `provider.xml`.

**Checking who is calling (`CallingAppInfo`):**
- **Browsers and other privileged callers** (they set an origin):
  - Call `callingAppInfo.getOrigin(privilegedAllowlistJson)`. It returns the web origin only if the caller's package name and signing certificate match the allowlist. It throws `IllegalStateException` if an origin is set but the caller isn't on the list ([CallingAppInfo ref](https://developer.android.com/reference/androidx/credentials/provider/CallingAppInfo)).
  - For privileged calls, use the browser-supplied `clientDataHash` and put a placeholder in `clientDataJSON` ([guide, "Obtain an allowlist of privileged apps"](https://developer.android.com/identity/sign-in/credential-provider)).
  - Google publishes the allowlist GPM uses: [`gpm-passkeys-privileged-apps/apps.json`](https://www.gstatic.com/gpm-passkeys-privileged-apps/apps.json). On 2026-10 it had 73 entries, including Chrome, Firefox, Edge, Brave, Vivaldi, Samsung Internet, DuckDuckGo, Opera and **`com.google.android.gms`**.
  - Ship a pinned copy in the APK. Optionally refresh it, but only from that HTTPS URL.
- **Native apps** (no origin):
  - The origin is `android:apk-key-hash:<base64url(SHA-256 of signing cert)>`.
  - KeltKey must check that the calling package and certificate are linked to the `rpId` through **Digital Asset Links**: fetch `https://<rpId>/.well-known/assetlinks.json` and look for the `delegate_permission/common.handle_all_urls` relation ([credential sharing codelab](https://codelabs.developers.google.com/seamless-credential-sharing)). The guide tells providers to check the asset link for native callers.
  - KeltKey must build and hash `clientDataJSON` itself.
  - The platform does not enforce this for third-party providers (**UNVERIFIED** that nothing upstream does). Without the check, a malicious app could request assertions for any rpId.
  - The DAL check needs network access at create/get time. Decide whether to cache results, and handle offline failures.

### Q7. StrongBox keys, fallback, limits, user verification

- **Key type:** StrongBox supports "ECDSA, ECDH P-256", RSA 2048, AES 128/256, HMAC-SHA256 and 3DES. It also supports key attestation ([Keystore doc](https://developer.android.com/privacy-and-security/keystore)). That matches WebAuthn **ES256** (COSE alg −7). Generate with:
  - `KeyPairGenerator.getInstance(EC, "AndroidKeyStore")`
  - `KeyGenParameterSpec.Builder(alias, PURPOSE_SIGN)`
  - `.setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))`
  - `.setDigests(DIGEST_SHA256)`
  - `.setIsStrongBoxBacked(true)`

  Use `PURPOSE_SIGN` **only**, because `android-key` attestation checks that the key's purpose is exactly SIGN (Q8).
- **Fallback:** check `FEATURE_STRONGBOX_KEYSTORE` first. If key generation still throws `StrongBoxUnavailableException`, regenerate without StrongBox, i.e. in the TEE ([Keystore doc](https://developer.android.com/privacy-and-security/keystore)). Afterwards, read `KeyInfo.getSecurityLevel()` (`STRONGBOX` / `TRUSTED_ENVIRONMENT` / `SOFTWARE`), store it, and show it in the UI. **Refuse `SOFTWARE`** keys, since a software key is not a hardware key.
- **Limits:** Google says StrongBox is "slower, more resource-constrained, and supports fewer concurrent operations" ([Keystore doc](https://developer.android.com/privacy-and-security/keystore)). It publishes no per-device limit on the number of keys. Keystore stores key material as encrypted blobs outside the chip, so the number of keys is probably limited only by storage (**UNVERIFIED** per device). Key generation may take about a second or more and signing hundreds of milliseconds (**UNVERIFIED**; measure on real devices). Run all of it off the main thread.
- **User authentication on every use:**
  - Set `setUserAuthenticationRequired(true)` and `setUserAuthenticationParameters(0, AUTH_BIOMETRIC_STRONG or AUTH_DEVICE_CREDENTIAL)`. Timeout 0 means authentication is needed for every single use (API 30+).
  - At sign time, initialise a `Signature` object, wrap it in `BiometricPrompt.CryptoObject`, and only sign after the prompt succeeds ([CryptoObject ref](https://developer.android.com/reference/kotlin/android/hardware/biometrics/BiometricPrompt.CryptoObject)). The secure hardware then enforces user verification, so setting **UV=1** is honest.
  - Android 15+: the same `CryptoObject` can go into `BiometricPromptData` so the system sheet shows the prompt (single tap). On Android 14, or when single tap is unavailable, show the prompt yourself in the activity.
  - **Important trap:** with timeout 0, the key "is also irreversibly invalidated once a new biometric is enrolled" unless you call `setInvalidatedByBiometricEnrollment(false)`. Every auth-bound key is also "irreversibly invalidated once the secure lock screen is disabled" ([KeyGenParameterSpec.Builder](https://developer.android.com/reference/android/security/keystore/KeyGenParameterSpec.Builder)).

  **Decision:** use `setInvalidatedByBiometricEnrollment(false)`, and warn users clearly that removing the screen lock destroys all KeltKey passkeys. That fits the hardware-key model: "lose it, lose the keys".
  - User presence: every signature requires user interaction, so **UP=1** always.

### Q8. Flags, AAGUID, attestation

- **BE/BS:** in the WebAuthn authenticator data, set **BE=0 and BS=0**. BE cannot change for the lifetime of a credential, and BS must be 0 when BE is 0 ([WebAuthn L3 §6.1 flags](https://www.w3.org/TR/webauthn-3/#sctn-authenticator-data)). The Android sample code sets `be = true, bs = true` ([guide](https://developer.android.com/identity/sign-in/credential-provider)), so don't copy that line. No Android-side rule forces BE=1 (**UNVERIFIED** that no relying party rejects BE=0; it's a valid value under the spec).
- **AAGUID:** generate one random UUIDv4 for KeltKey and keep it fixed forever. Optionally register it in the community [passkey-authenticator-aaguids](https://github.com/passkeydeveloper/passkey-authenticator-aaguids) list so relying parties show "KeltKey" as the passkey's name. That list is for display only; for security metadata the FIDO Metadata Service (MDS) is the authority.
- **Attestation:**
  - **Default `none`.** It's the most widely accepted, reveals nothing about the device, and almost all relying parties ask for none or ignore attestation.
  - **Optional `android-key`** when the request says `attestation: "direct"` or `"enterprise"`. A third-party provider *can* produce it. Per [WebAuthn L3 §8.4](https://www.w3.org/TR/webauthn-3/):
    - generate the credential key with `setAttestationChallenge(clientDataHash)`
    - `x5c` is the Keystore certificate chain for that key
    - `sig` signs `authenticatorData || clientDataHash` with the credential key

    The relying party checks that `attestationChallenge == clientDataHash`, that `allApplications` is absent, `origin == GENERATED` and `purpose == SIGN`. This works because `clientDataHash` is known before the key is created: browsers pass it in, and for native apps KeltKey computes it. Caveats:
    - (a) the spec says authenticator data, including the flags, is produced outside the secure hardware, so attestation proves only that the key lives in TEE/StrongBox;
    - (b) the chain shows the attesting app is KeltKey, not a FIDO-certified authenticator;
    - (c) there is no FIDO MDS entry, so enterprise relying parties that require certified authenticators will reject it anyway.

    Treat it as a phase-2 feature.

### Q9. Credential metadata storage

- **Credential ID:** 16 to 32 random bytes from `SecureRandom`. Keystore alias = `"kk_" + base64url(credentialId)`, so the ID maps straight to its key. Don't encode the rpId or user data in the ID.
- **Metadata DB:** Room/SQLite in app-private storage, one row per credential. Columns:
  - `credentialId`
  - `keystoreAlias`
  - `rpId`
  - `rpName`
  - `userHandle` (bytes)
  - `userName`
  - `userDisplayName`
  - `createdAt`
  - `lastUsedAt`
  - `signCount`
  - `securityLevel`
  - `aaguid`
- **Discoverable credentials:** all KeltKey credentials are discoverable (resident). `onBeginGetCredentialRequest` must be able to list them by rpId **without user authentication**, because the query phase has no UI. So don't encrypt the DB with an auth-bound key. Android's file-based encryption protects it at rest. On create, honour `excludeCredentials`: if a listed ID exists for this rpId, refuse. Return the `userHandle` in assertions.
- **Sign counter:** increment it on every assertion and store it in the DB. A device-bound authenticator benefits from a real counter. It isn't kept in hardware, but because backups are disabled it can't be rolled back by restoring the DB.
- **Backups:** set `android:allowBackup="false"` and add `dataExtractionRules` that exclude everything. A restored DB without its keys would show "ghost" passkeys that can't work.

### Q10. Do keys survive updates, uninstall, reset?

- **App updates:** keys survive, because the app keeps its UID and signing lineage, including APK signature v3 key rotation.
- **Uninstall:** keys are **deleted**. Keystore entries belong to the app's UID ([SO 48322042](https://stackoverflow.com/questions/48322042/are-keystore-entries-lost-when-the-application-is-uninstalled), [SO 31709308](https://stackoverflow.com/questions/31709308/android-key-store-entries-cleaning); not in official docs, so treat as practically confirmed).
- **"Clear storage":** expected to delete the keys too (AOSP PackageManager clears keystore data on clear-data; **UNVERIFIED** on Android 14+; test it).
- **Factory reset:** keys are deleted.
- **Removing the screen lock:** auth-bound keys are invalidated (Q7).
- **Different package name or signing key:** the keys are gone.

**Product implications:**
- Show an "uninstalling = losing all passkeys" warning in onboarding and settings.
- Recommend registering a second authenticator for every account, which the README already says.
- Keep a per-credential list in the app so users know which accounts need re-enrolment.
- Never change the applicationId or lose the signing key. If you use Play App Signing, that key is held by Google.

---

## Goals 3 & 4: feasibility only

### Q11. Goal 3: phone as security key for a computer

- **Hybrid (QR code + BLE + tunnel server), done by the system:** on Android, hybrid is handled by Google Play Services, not by apps. A FIDO dev-list answer says hybrid "is implemented by the mobile platform and not something you implement in your application", and that a passkey-provider app is the right integration point ([fido-dev thread](https://groups.google.com/a/fidoalliance.org/g/fido-dev/c/Oie50-logIc)). Supporting evidence that Play Services forwards to third-party providers:
  - `com.google.android.gms` is on the privileged allowlist (Q6), so it can make origin-bearing Credential Manager calls for a remote website.
  - Bitwarden support describes scanning a QR code and using a passkey stored in Bitwarden on the phone ([Bitwarden community](https://community.bitwarden.com/t/apps-and-games-on-consoles-and-other-unavailable-devices-that-offer-external-logins/60817)).

  **Result: once Goal 1 works, scanning a desktop's passkey QR code with the phone's camera offers KeltKey passkeys with no extra code.** Verified after Goal 1 on a Pixel 7: sign-in on a computer worked with demo.yubico.com, bahn.de, github.com and webauthn.io. Persistent linking, which skips the QR code, is a Google/Windows feature ([passkeys.dev](https://passkeys.dev/docs/reference/android/)). Whether it works with third-party providers is **UNVERIFIED**.
- **Hybrid built by KeltKey itself:** possible in principle, since CTAP 2.2 hybrid is an open spec. KeltKey would need its own QR scanner for `FIDO:/` URIs, BLE advertising (third-party apps can do that) and a WebSocket connection to a tunnel server. The known tunnel servers are run by Google and Apple, and whether they may be used is **UNVERIFIED**. This is a lot of work for little gain if the system path works.
- **NFC through Host Card Emulation (HCE):** an app can emulate an NFC card using AID `A0000006472F0001` ([HCE overview](https://developer.android.com/develop/connectivity/nfc/hce/)). No reservation or block on the FIDO AID was found (**UNVERIFIED**). Main limitation: most computers have no NFC reader, and desktop browser support for NFC readers varies.
- **Bluetooth HID device profile** (`BluetoothHidDevice`, API 28+): the phone shows up as a FIDO HID authenticator to Windows, macOS or Linux over Bluetooth, no root needed. This has already been shown to work: [WIOsense rauth-android / WioKey](https://github.com/WIOsense/rauth-android). It's a good fallback for computers that can't use hybrid. OEM and OS compatibility is **UNVERIFIED**.
- **USB HID gadget mode:** needs root or system privileges, so it isn't realistic.

**Realistic order:** (1) test the system hybrid path (done, see above; Goal 3 is complete); (2) Bluetooth HID; (3) NFC HCE as a niche option. Both (2) and (3) are optional and moved to roadmap goal 5, potentially after Goal 4.

### Q12. Goal 4: password provider with hardware envelope keys

- **Crypto is feasible.** StrongBox supports ECDH P-256 (`PURPOSE_AGREE_KEY`, API 31+) and RSA-2048 ([Keystore doc](https://developer.android.com/privacy-and-security/keystore)).
  - **Preferred:** each device has a StrongBox ECDH key. Wrap the vault's data key with an HPKE-style scheme: a throwaway (ephemeral) ECDH key → HKDF → AES-GCM.
  - RSA-OAEP also works, but StrongBox only does SHA-256, and support for the MGF1 digest on StrongBox (`setMgf1Digests`, API 34) is **UNVERIFIED**.
  - The ECDH step runs inside the chip, while the HKDF and AES-GCM steps run in the app. Unwrapping can require user authentication on every use.
- **Enrolment:**
  1. The new device generates its key and shows its public key, with an attestation chain, as a QR code.
  2. An existing device checks the attestation and a short fingerprint the user compares on both screens, then adds a wrapped copy of the data key for the new device.
- **Main risks:**
  - (a) Anyone who can write to the cloud folder (e.g. OneDrive) can slip in their own envelope key. Every envelope must therefore be signed by an already-enrolled device key, and enrolment must be confirmed out of band.
  - (b) Rollback or deletion of the vault on the backend: needs version counters and signatures.
  - (c) If all devices are lost, all passwords are lost. That's acceptable for passkeys but harsh for passwords, so consider a hardware security key or an offline recovery envelope.
  - (d) To actually fill passwords, KeltKey would also need an `AutofillService` and would have to become the **Preferred** service. That reverses the Goal 0 recommendation, so make it a deliberate opt-in mode.
  - (e) Syncing, conflict resolution and OneDrive authentication are a large amount of work in their own right.

---

## Open risks and unknowns

1. Whether the system hybrid flow (Play Services) offers KeltKey passkeys when a desktop QR code is scanned (Q11). This decides Goal 3. Verified on a Pixel 7; a Samsung is not tested yet.
2. The `capability` name prefix (`androidx.` vs `android.`) for `TYPE_PUBLIC_KEY_CREDENTIAL` (Q1).
3. How often relying parties or browsers reject `BE=0`, or `android-key` attestation from a non-certified authenticator.
4. StrongBox speed and quirks across devices, including whether auth-per-use keys work in StrongBox on every StrongBox device. Plan a TEE fallback for that case too.
5. Whether "Clear storage" deletes Keystore keys on Android 14+ (Q10).
6. Whether a DAL check is required for native callers, how to cache it, and how to behave offline (Q6).
7. OEM builds without the provider settings page, and the 5-provider limit when users already have several managers.
8. Library churn: 1.7.0 is alpha. Stay on 1.6.x stable and review `BiometricPromptData` / single tap when upgrading.

## Suggested minimal architecture for Goal 1

**Platform:** minSdk 34, Kotlin, Jetpack Compose, `androidx.credentials:credentials:1.6.0`, `androidx.biometric`, Room. A CBOR encoder is needed for `attestationObject` and the COSE public key; a small hand-written encoder or a vetted library will do.

**Modules / classes (single `:app` module to start):**

| Component | Responsibility |
|---|---|
| `KeltKeyCredentialProviderService` (`CredentialProviderService`) | Query phase only. Parse rpId and allowCredentials from `requestJson`, look up `CredentialRepository`, return `CreateEntry` / `PublicKeyCredentialEntry` with `PendingIntent`s. No crypto, no UI. |
| `CreatePasskeyActivity` / `GetPasskeyActivity` | Selection phase. Read the request from `PendingIntentHandler`, run `CallerVerifier`, show BiometricPrompt with a CryptoObject, call `Authenticator`, set the response, finish. |
| `CallerVerifier` | Privileged path: `getOrigin(allowlist)` plus the browser-supplied `clientDataHash`. Native path: build the `android:apk-key-hash` origin and run the DAL check against the rpId. Rejects mismatches. |
| `PrivilegedAllowlist` | Bundled copy of `apps.json`, with optional refresh. |
| `HardwareKeyStore` | Generate the P-256 SIGN key (StrongBox → TEE fallback, refuse SOFTWARE), auth-per-use, `setInvalidatedByBiometricEnrollment(false)`, optional attestation challenge. Provide a `Signature` for the CryptoObject, export the public key, delete keys. |
| `WebAuthnCodec` | Parse creation/request options JSON. Build `clientDataJSON` (native callers), `authenticatorData` (rpIdHash, flags UP=1, UV=1, BE=0, BS=0, AT on create, signCount, AAGUID, credentialId, COSE key), `attestationObject` (`none`, later `android-key`), the registration/assertion response JSON, and DER ECDSA signatures (WebAuthn ES256 uses DER, which Android `Signature` already outputs). |
| `Authenticator` | Coordinates makeCredential and getAssertion: checks excludeCredentials, increments signCount, ties `HardwareKeyStore`, `WebAuthnCodec` and the repository together. |
| `CredentialRepository` (Room) | Metadata from Q9. No backup. |
| Compose UI | Onboarding (enable as **Additional service** through `android.settings.CREDENTIAL_PROVIDER`; warnings about loss and the screen lock), credential list (rpId, user, security level, delete), settings activity referenced in `provider.xml`. |

**Data flow, registration:**
1. The relying party's app or browser calls `createCredential`.
2. The system calls `onBeginCreateCredentialRequest`; KeltKey returns a `CreateEntry`.
3. The user picks KeltKey ("Save another way" if it isn't the default).
4. `CreatePasskeyActivity` starts and `CallerVerifier` returns the origin and `clientDataHash`.
5. KeltKey checks excludeCredentials.
6. `HardwareKeyStore` generates the key; the user authenticates (for `none` attestation no signature is needed at creation, but UV still shows user consent).
7. `WebAuthnCodec` builds `authenticatorData` and `attestationObject`.
8. The repository inserts the row.
9. KeltKey returns `CreatePublicKeyCredentialResponse(json)`.

**Data flow, sign-in:**
1. The relying party calls `getCredential`.
2. The system calls `onBeginGetCredentialRequest`; the repository looks up credentials by rpId (filtered by allowCredentials); KeltKey returns the entries.
3. The user picks a KeltKey entry.
4. `GetPasskeyActivity` starts and `CallerVerifier` runs.
5. `Signature.initSign(key)` → BiometricPrompt(CryptoObject) → sign `authenticatorData || clientDataHash`.
6. KeltKey increments signCount and returns `PublicKeyCredential(json)` with the `userHandle`.

**Test strategy for the later plan:**
- JVM unit tests for `WebAuthnCodec`: CBOR/COSE encoding and authenticatorData layout, checked against WebAuthn spec examples.
- Instrumented tests on a device or emulator for `HardwareKeyStore`. Emulators have no StrongBox, so they exercise the fallback.
- End-to-end manual tests against [webauthn.io](https://webauthn.io) in Chrome, and with a sample relying-party app.
