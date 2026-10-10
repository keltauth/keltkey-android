# Requirements: KeltKey Goal 1 — on-device passkeys

Related: [design](design.md) · [tasks](tasks.md) · [research report](../../../docs/research/android-credential-provider.md) · [roadmap](../../../ROADMAP.md)

## Introduction

KeltKey turns an Android phone into something that behaves like a hardware security key. Goal 1 makes KeltKey a Credential Manager passkey provider for apps and browsers **on the same phone**. Keys are generated in secure hardware and can never leave it. Goal 0 (coexistence with password managers) is done, and its onboarding guidance is part of this goal. Goal 2 (`android-key` attestation) comes straight after this goal, before any other work.

Most criteria below come from maintainer decisions. Criteria marked *[design]* are technical choices made in [design.md](design.md), not maintainer decisions.

## Glossary

- **Relying Party (RP):** the website or app that a passkey signs in to.
- **rpId:** the RP's domain (for example `webauthn.io`). A credential is bound to exactly one rpId.
- **Credential Manager:** the Android 14+ framework that shows the system sheet and routes passkey requests to providers.
- **Preferred service / Additional service:** Android settings roles for providers. The Preferred service gets the default "save" slot (and autofill). Additional services are also offered, and a new passkey goes to them via "Save another way".
- **StrongBox:** a dedicated secure chip that backs Android Keystore on some devices.
- **TEE:** Trusted Execution Environment, the isolated secure area of the main processor that backs Android Keystore on all supported devices.
- **Privileged browser:** a browser app on Google's privileged-apps allowlist, which Android trusts to report the web origin.
- **DAL:** Digital Asset Links, the `https://<rpId>/.well-known/assetlinks.json` file in which a website names the Android apps allowed to act for it.
- **UP / UV / BE / BS flags:** WebAuthn authenticator-data flags: User Present, User Verified, Backup Eligible, Backup State.
- **AAGUID:** a fixed 16-byte ID that identifies the authenticator model to RPs.
- **Attestation:** a statement in which the authenticator proves what kind of device holds the key. `none` means no statement; `android-key` uses the Keystore certificate chain.
- **Discoverable credential:** a passkey that the authenticator can list for an rpId without the RP naming its credential ID.

## Requirements

### Requirement 1: Passkey-only Credential Manager provider

**User Story:** As a phone owner, I want KeltKey to offer passkeys in the Android system sheet, so that apps and websites on my phone can use keys from my phone's secure hardware.

1. THE KeltKey app SHALL use the application ID `net.keltsch.keltkey` and `minSdk = 34` (Android 14), the first version that supports Credential Manager providers.
2. THE KeltKey app SHALL register a Credential Manager provider service that declares only the public-key credential (passkey) capability.
3. WHEN a request contains no passkey option (for example a password request), THE KeltKey app SHALL return no entries for it.
4. WHEN a passkey creation request arrives, THE KeltKey app SHALL offer one create entry labelled with the app name and described as stored only in this phone's secure hardware, not synced and not backed up.
5. WHEN a passkey sign-in request arrives, THE KeltKey app SHALL list one entry per stored credential for the request's rpId whose Keystore key still exists, without user interaction or network access.
6. WHEN the user opens KeltKey's settings from the system provider settings, THE KeltKey app SHALL open its main screen.

### Requirement 2: Non-extractable hardware keys

**User Story:** As a security-conscious user, I want every passkey to live in secure hardware and never be extractable, so that nobody can copy my keys off the phone.

1. WHEN a passkey is created, THE KeltKey app SHALL generate a new non-extractable EC P-256 signing key in Android Keystore for that credential alone.
2. WHERE the device has StrongBox, THE KeltKey app SHALL request a StrongBox-backed key.
3. IF StrongBox is unavailable or rejects the key specification, THEN THE KeltKey app SHALL generate the key in the TEE instead.
4. IF the generated key is not backed by secure hardware (software or unknown security level), or user authentication is not enforced by secure hardware, THEN THE KeltKey app SHALL delete the key and refuse the registration.
5. IF a new StrongBox key fails at its first use during registration, THEN THE KeltKey app SHALL delete it, use the TEE for all future keys on this device, and ask the user to retry. *[design]*
6. THE KeltKey app SHALL generate each credential ID from 32 cryptographically random bytes.

### Requirement 3: User verification on every use

**User Story:** As a phone owner, I want to confirm every passkey operation with my biometrics or screen lock, so that someone holding my unlocked phone cannot use my passkeys silently.

1. THE KeltKey app SHALL bind every key to user authentication for each single use, accepting a strong biometric or the device credential (PIN, pattern, password).
2. WHEN a passkey is created or used, THE KeltKey app SHALL show the system biometric prompt bound to that key operation before signing.
3. IF the device has no screen lock, THEN THE KeltKey app SHALL refuse the operation with a `NotAllowedError` and explain why.
4. IF the user cancels the prompt, THEN THE KeltKey app SHALL return a cancellation result and create or sign nothing.
5. IF a key was invalidated because the screen lock was removed, THEN THE KeltKey app SHALL refuse sign-in and tell the user to delete the passkey in KeltKey and register a new one.

### Requirement 4: Passkey registration

**User Story:** As a user, I want to register a KeltKey passkey with a website or app, so that I can later sign in with it.

1. WHEN a registration succeeds, THE KeltKey app SHALL return authenticator data with UP=1, UV=1, BE=0 and BS=0.
2. THE KeltKey app SHALL use algorithm ES256 (COSE -7); IF the request lists algorithms and ES256 is not among them, THEN THE KeltKey app SHALL fail with `NotSupportedError`.
3. THE KeltKey app SHALL report one fixed AAGUID (`a3b129e7-c506-4636-93af-f263c305f1dd`) that never changes.
4. THE KeltKey app SHALL store every credential as a discoverable credential, keeping rpId, user handle, user name and display name.
5. IF `excludeCredentials` names a credential that KeltKey holds for the same rpId, THEN THE KeltKey app SHALL fail with `InvalidStateError` before generating any key.
6. WHEN a registration succeeds for an rpId and user handle that already have a KeltKey credential, THE KeltKey app SHALL replace the old credential. *[design]*

### Requirement 5: `none` attestation now, `android-key` next

**User Story:** As the maintainer, I want this goal to ship with `none` attestation while keeping `android-key` attestation easy to add, so that Goal 2 can follow immediately without restructuring.

1. THE KeltKey app SHALL return attestation format `none` with an empty statement for every registration, whatever attestation the RP requests.
2. THE KeltKey app SHALL settle `clientDataHash` before generating the key, let key generation accept an attestation challenge, model attestation statements as an extensible type, and keep parsing the requested attestation, so that Goal 2 can add `android-key` without restructuring.
3. THE KeltKey app SHALL mark each place that Goal 2 changes with an `EXTENSION POINT (android-key)` comment.

### Requirement 6: Passkey sign-in

**User Story:** As a user, I want to sign in with a KeltKey passkey, so that I do not need a password for that account.

1. WHEN the user picks a KeltKey entry, THE KeltKey app SHALL sign the authenticator data and `clientDataHash` with that credential's key and return an assertion that includes the user handle.
2. WHEN the request contains a non-empty `allowCredentials` list, THE KeltKey app SHALL offer and use only credentials in that list.
3. WHEN an assertion is produced, THE KeltKey app SHALL return authenticator data with UP=1, UV=1, BE=0 and BS=0.
4. THE KeltKey app SHALL start each credential's sign counter at 0 and increase it atomically for every assertion, so that it never goes backwards.
5. WHEN a sign-in succeeds, THE KeltKey app SHALL record the time as the credential's last use.

### Requirement 7: Caller verification

**User Story:** As a user, I want KeltKey to check which app is asking for a passkey, so that a malicious app cannot use my passkey for a site it does not belong to.

1. WHEN a caller reports a web origin, THE KeltKey app SHALL accept it only if the caller is on the privileged-browser allowlist pinned in the app, the origin is `https`, and its host equals the rpId or is a subdomain of it.
2. WHEN a caller is a native app, THE KeltKey app SHALL require an explicit rpId and SHALL verify through DAL that `https://<rpId>/.well-known/assetlinks.json` lists the caller's package and signing-certificate SHA-256 fingerprint.
3. IF any verification step fails or cannot be completed (including when the DAL file cannot be fetched), THEN THE KeltKey app SHALL refuse the request (fail closed) without generating or using a key.
4. WHEN a credential is used for sign-in, THE KeltKey app SHALL require that the verified rpId equals the credential's rpId.
5. THE KeltKey app SHALL ship the allowlist as a pinned copy of Google's privileged-apps list and SHALL NOT download it at runtime.

### Requirement 8: Untrusted request input

**User Story:** As a user, I want KeltKey to reject malformed requests, so that a hostile caller cannot confuse it into a wrong decision.

1. THE KeltKey app SHALL treat all request JSON as untrusted and SHALL reject requests that break the size and field rules in design §7 with `DataError`.
2. THE KeltKey app SHALL compare credential IDs only in one canonical base64url form, so that differently encoded IDs cannot bypass `excludeCredentials` or miss an `allowCredentials` match.

### Requirement 9: No backup

**User Story:** As a security-conscious user, I want KeltKey data never to leave the phone through backup or device transfer, so that my passkeys stay device-bound.

1. THE KeltKey app SHALL set `android:allowBackup="false"`.
2. THE KeltKey app SHALL declare data extraction rules that exclude all app data from cloud backup and device transfer.
3. THE KeltKey app SHALL offer no export of keys or credential data.

### Requirement 10: Coexistence with the password manager

**User Story:** As a user with a password manager, I want to add KeltKey without losing password autofill, so that I never have to fall back to remembering passwords.

1. WHEN the app is first opened, THE KeltKey app SHALL show a setup screen that tells the user to keep their password manager as the Preferred service and turn KeltKey on as an Additional service.
2. THE KeltKey app SHALL offer a button that opens the system credential provider settings, with a fallback to the main Settings app and written directions if that screen does not exist.
3. THE KeltKey app SHALL NOT link to the autofill service picker and SHALL NOT suggest making KeltKey the Preferred service.
4. THE KeltKey app SHALL explain that new passkeys go to KeltKey via "Save another way → KeltKey".
5. THE KeltKey app SHALL show whether KeltKey is currently turned on as a provider and explain the limit on the number of enabled services.
6. THE KeltKey app SHALL let the user reopen the setup screen from the credential list.

### Requirement 11: Data-loss warnings

**User Story:** As a user, I want to be told clearly how I can lose my passkeys, so that I keep a second way into my accounts.

1. THE KeltKey app SHALL warn on the setup screen that uninstalling KeltKey, clearing its storage, a factory reset, or removing the screen lock permanently destroys all KeltKey passkeys.
2. THE KeltKey app SHALL state that there is no backup and advise registering a second authenticator for every account.
3. THE README SHALL repeat these warnings.

### Requirement 12: Credential list with delete

**User Story:** As a user, I want to see and delete my KeltKey passkeys, so that I can manage which accounts use this phone.

1. THE KeltKey app SHALL list every credential with rpId, user, security level (StrongBox, TEE or secure hardware), creation date and last-used date.
2. WHEN the user deletes a credential and confirms, THE KeltKey app SHALL delete both its Keystore key and its stored metadata.
3. IF a stored credential has no Keystore key, THEN THE KeltKey app SHALL hide it from the system sheet and mark it as broken in the list, where it can be deleted. *[design]*
4. WHILE no credentials exist, THE KeltKey app SHALL explain how to create the first passkey.

### Requirement 13: Debug build and dev signing

**User Story:** As the maintainer, I want a debug build that installs next to a release build and can be signed with a stable key, so that I can update test installs on my phone without losing test passkeys.

1. WHEN the debug variant is built, THE build SHALL use the application ID suffix `.dev` and the label "KeltKey Dev".
2. THE KeltKey app SHALL NOT hard-code its application ID in code or resources, so that both IDs work.
3. WHEN all four `KELTKEY_DEV_*` environment variables are set, THE build SHALL sign the debug APK with that dev key; WHEN none are set, THE build SHALL use the default Android debug key.
4. IF only some of the variables are set, or the keystore file is missing, THEN THE build SHALL fail with a message that names the missing variables but never their values.
5. THE repository SHALL contain no keystore, password or other secret, and the release build SHALL have no signing configuration.

### Requirement 14: CI workflow

**User Story:** As the maintainer, I want every change built and tested on GitHub with a downloadable APK, so that I can install a build without a local Android setup.

1. THE repository SHALL contain `.github/workflows/build-apk.yml`, triggered on push to `main`, on pull requests and on manual dispatch.
2. THE workflow SHALL run `assembleDebug`, `testDebugUnitTest` and `lintDebug`, and upload the debug APK as an artifact (plus lint and test reports).
3. THE workflow SHALL use only `permissions: contents: read`.
4. THE workflow SHALL NOT use `${{ }}` expressions inside `run:` blocks; values reach scripts only through `env:`.
5. IF the dev keystore secrets are not available (for example on fork pull requests), THEN THE workflow SHALL build with the default debug key and still succeed.

### Requirement 15: Codec unit tests

**User Story:** As the maintainer, I want the byte-level WebAuthn encoding covered by fast JVM tests, so that the part that cannot be checked by eye is checked automatically.

1. THE WebAuthn/CBOR codec SHALL be pure Kotlin without Android or `org.json` imports, so that it runs in JVM unit tests.
2. THE project SHALL have JVM unit tests (run with `./gradlew testDebugUnitTest`) for the codec only: CBOR, COSE key, authenticator data (including BE=0 and BS=0), attestation object, clientDataJSON, base64url and a sign/verify round trip.
3. THE project SHALL NOT include instrumented tests in this goal; on-device behaviour is checked manually by the maintainer.

### Requirement 16: Beginner-friendly README

**User Story:** As a newcomer to Android development, I want step-by-step instructions, so that I can build KeltKey, put it on my Pixel and try it.

1. THE README SHALL explain how to build the app and run the tests (Android Studio, or JDK 17+ with the Android SDK).
2. THE README SHALL explain how to install the APK on a non-rooted Pixel with `adb install` (developer options, USB or wireless debugging, CI artifact download).
3. THE README SHALL explain how to turn KeltKey on as an Additional service.
4. THE README SHALL explain how to try registration and sign-in on https://webauthn.io.
5. THE README SHALL list the limitations: `none` attestation, no sync or backup, BE=0, this phone only (no computer use before Goal 3), software keys refused (emulators may fail), and on-device checks done manually by the maintainer.
6. THE README SHALL explain the dev signing setup and how to update the pinned privileged-browser allowlist.
