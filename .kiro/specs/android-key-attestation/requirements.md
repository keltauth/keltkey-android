# Requirements: KeltKey Goal 2 — `android-key` attestation

Related: [design](design.md) · [device test](device-test.md) · [roadmap](../../../ROADMAP.md) item 2 · [research report](../../../docs/research/android-credential-provider.md) Q8 · [Goal 1 requirements](../on-device-passkeys/requirements.md) ("G1-R*n*") · [Goal 1a requirements](../device-test-polish/requirements.md) ("G1a-R*n*")

## Introduction

Goal 1 ships `none` attestation for every registration (G1-R5.1) and prepared the code for this goal (G1-R5.2, `EXTENSION POINT (android-key)` comments in `Authenticator`, `HardwareKeyStore` and `AttestationObject`). Goal 2 lets KeltKey answer with the WebAuthn [`android-key` attestation format (WebAuthn L3 §8.4)](https://www.w3.org/TR/webauthn-3/#sctn-android-key-attestation): the Android Keystore certificate chain proves to the relying party that the credential key was generated in, and cannot leave, the phone's StrongBox or TEE.

The attestation proves only where the key lives. It does not prove that KeltKey is a FIDO-certified authenticator, and authenticator data (including the UP/UV flags) is still produced outside secure hardware (research Q8, caveats a–c).

Everything else stays as it is: key type and protection (G1-R2, G1-R3), flags, AAGUID, caller verification, `credProps` (G1a-R1) and sign-in.

Criteria marked *[design]* are technical choices or recommendations to be confirmed or changed in [design.md](design.md). Criteria marked *[decide in design]* are open decision points that the design MUST settle explicitly, with reasoning; the recommendation given here is the starting point, not a decision.

## Glossary

- **Attestation conveyance preference:** the `attestation` member of the creation options: `none` (default), `indirect`, `direct` or `enterprise`. Parsed today as `AttestationPreference`.
- **`clientDataHash`:** SHA-256 of `clientDataJSON`. Privileged browsers pass it in the request; for native apps KeltKey builds `clientDataJSON` and hashes it. `CallerVerifier` settles it before key generation.
- **Key attestation:** the Android Keystore feature that issues an X.509 certificate chain for a newly generated key. The leaf certificate holds the key's public key and the *key description* extension (OID `1.3.6.1.4.1.11129.2.1.17`) with the attestation challenge, security level and key properties. The chain ends at a Google attestation root.
- **Attestation challenge:** the bytes set with `KeyGenParameterSpec.Builder.setAttestationChallenge`. They appear as `attestationChallenge` in the key description.
- **`x5c`:** the certificate chain in the attestation statement, as DER-encoded certificates, leaf (credential certificate) first.
- **Device ID attestation:** optional Keystore features that add device identifiers (serial, IMEI, MEID, brand/model/manufacturer) or a unique ID to the attestation certificate (`setDevicePropertiesAttestationIncluded`, `setUniqueIdIncluded`, the `ATTESTATION_ID_*` mechanisms).
- **RKP:** Remote Key Provisioning, through which recent devices (such as the Pixel 7) get their Keystore attestation keys.

Other terms as in the [Goal 1 glossary](../on-device-passkeys/requirements.md#glossary).

## Requirements

### Requirement 1: When to emit `android-key`

**User Story:** As a relying party that asks for attestation, I want proof that the passkey lives in the phone's secure hardware, so that I can apply my policy for hardware-bound keys; as a user, I want no device information sent to sites that did not ask for it.

1. *[decide in design]* THE design SHALL define which attestation conveyance preferences produce `android-key` and which produce `none`. Recommended: `none` (and an absent or unknown value, as parsed today) → `none`; `indirect`, `direct` and `enterprise` → `android-key`.
2. WHEN the RP's preference is `none`, absent or unknown, THE KeltKey app SHALL return `none` attestation exactly as in Goal 1 and SHALL NOT set an attestation challenge on the key.
3. THE KeltKey app SHALL treat `enterprise` like `direct`: it SHALL NOT produce any enterprise-specific or uniquely identifying attestation (see R3).
4. *[decide in design]* THE design SHALL decide whether a user setting (for example "never send attestation") is added. Recommended: no setting, because the conveyance preference already lets RPs that do not need attestation get `none`, and the privacy cost is documented (R3.4). If a setting is added, its default SHALL be the behaviour of R1.1.
5. *[design]* THE KeltKey app SHALL ignore the WebAuthn L3 `attestationFormats` request member in this goal, unless the design chooses to honour it.

### Requirement 2: `android-key` attestation statement

**User Story:** As a relying party, I want a standard `android-key` statement that my WebAuthn library can verify, so that I need no KeltKey-specific code.

1. WHEN `android-key` is chosen, THE KeltKey app SHALL generate the credential key with `setAttestationChallenge(clientDataHash)`, using the same `clientDataHash` that is returned to the caller and signed in R2.3.
2. THE KeltKey app SHALL have `clientDataHash` settled before key generation for both privileged browsers (hash taken from the request) and native apps (hash of the `clientDataJSON` that KeltKey builds); the create flow SHALL NOT change the hash after key generation.
3. THE KeltKey app SHALL return `fmt` = `"android-key"` and `attStmt` = `{ "alg": <COSE alg of the credential key>, "sig": <bytes>, "x5c": [credCert, …chain] }`, where `alg` is `-7` (ES256) for the current EC P-256 keys, `sig` is the DER ECDSA signature over `authenticatorData || clientDataHash` made with the credential private key, and `x5c` is the Keystore certificate chain of the credential key as DER byte strings, leaf first.
4. THE `sig` SHALL be the signature that registration already makes after user verification (the self-tested signature in `completeRegistration`); registration SHALL NOT need a second biometric prompt.
5. THE `attStmt` map and the attestation object SHALL be encoded as canonical CBOR by the existing `Cbor` encoder (keys sorted bytewise by their encoding, so `alg`, `sig`, `x5c`), with `x5c` as an array of byte strings.
6. BEFORE returning `android-key`, THE KeltKey app SHALL check that the leaf certificate's public key equals the credential public key encoded in `authData`. *[design: whether to also parse the key description and check `attestationChallenge == clientDataHash` in the app]*
7. THE key generated for `android-key` SHALL keep every property required by G1-R2 and G1-R3 (EC P-256, `PURPOSE_SIGN` only, SHA-256, auth per use with strong biometric or device credential, StrongBox or TEE, software keys refused). Attestation SHALL NOT weaken any of them.
8. THE authenticator data SHALL be unchanged from Goal 1: UP=1, UV=1, BE=0, BS=0, AT=1, signCount 0, no ED flag.
9. THE registration response JSON SHALL be unchanged except for the attestation object: `credProps` handling (G1a-R1), `authenticatorData`, `publicKey`, `publicKeyAlgorithm` and `transports` stay as they are.

### Requirement 3: Privacy of the attestation chain

**User Story:** As a user, I want attestation to reveal as little about my phone as possible, so that sites cannot identify or track my device through my passkeys.

1. THE KeltKey app SHALL NOT use device ID attestation: no `setDevicePropertiesAttestationIncluded(true)`, no `setUniqueIdIncluded(true)`, no `ATTESTATION_ID_*` or other device-identifier attestation API.
2. THE KeltKey app SHALL NOT send the attestation chain, or any data from it, anywhere except in the registration response to the requesting RP; it SHALL NOT log certificate contents (logging the chain length and the chosen format is allowed).
3. THE KeltKey app SHALL NOT store the certificate chain after registration. *[design: no Room schema change is expected]*
4. THE README and the design SHALL document what the chain still reveals to an RP that asks for attestation: the attestation key's issuer chain (device family / attestation key batch or RKP), the security level (StrongBox or TEE), OS version and patch level, verified-boot state, and the attesting app (package `net.keltsch.keltkey` or `.dev` and its signing-certificate digest); and that RPs asking for `none` receive none of this.

### Requirement 4: AAGUID

**User Story:** As the maintainer, I want a clear rule for the AAGUID in attested registrations, so that RPs and metadata lookups behave predictably.

1. *[decide in design]* THE design SHALL decide which AAGUID `android-key` registrations carry in `authData`: KeltKey's fixed AAGUID `a3b129e7-c506-4636-93af-f263c305f1dd` (G1-R4.3), or all zeros. The decision SHALL consider that WebAuthn `android-key` verification does not check the AAGUID, that there is no FIDO MDS entry for KeltKey, and that passkey-provider name lists (community AAGUID list) use the AAGUID for display.
2. WHATEVER the decision, THE stored `aaguid` column and the `authData` AAGUID of a credential SHALL agree, and `none` registrations SHALL keep the fixed KeltKey AAGUID.

### Requirement 5: Graceful fallback

**User Story:** As a user, I want registration to work on every phone that runs KeltKey today, so that a site asking for attestation never locks me out.

1. *[decide in design]* IF `android-key` attestation cannot be produced (for example key generation with an attestation challenge fails, attestation keys are not provisioned, the chain is missing or empty, or the R2.6 check fails), THEN THE KeltKey app SHALL fall back to `none` attestation and complete the registration. Recommended: fall back to `none`; the design SHALL justify any case where registration fails instead.
2. A fallback SHALL NOT produce a key with a weaker protection than without attestation: no software key, and the key SHALL still be in StrongBox when StrongBox would have been used without attestation, unless the design justifies otherwise (R6).
3. WHEN the app falls back, THE KeltKey app SHALL use a key generated without an attestation challenge, or the design SHALL explain why returning `none` for a key that has one is acceptable.
4. A fallback SHALL be logged at WARN with the reason class (no certificate contents), and SHALL NOT be shown to the user as an error.
5. An attestation-only failure SHALL NOT disable StrongBox for future keys (the `strongbox_disabled` flag of G1-R2.5 is only for use-time failures of the key itself).
6. Every failure path SHALL keep the Goal 1 invariant "no usable credential without both a Keystore key and a row": failed or abandoned keys are deleted.

### Requirement 6: StrongBox attestation and TEE fallback

**User Story:** As a user with a StrongBox phone, I want attestation not to push my keys out of StrongBox, so that I keep the strongest protection my phone offers.

1. *[decide in design]* THE design SHALL describe the known StrongBox attestation behaviour on the reference device (Pixel 7 / Titan M2): EC P-256 attestation support, availability of the StrongBox attestation key (factory or RKP), and the errors seen when it is missing (`StrongBoxUnavailableException`, `ProviderException`, `KeyStoreException` and their error codes), marking anything not verified on the device as **UNVERIFIED**.
2. *[decide in design]* THE design SHALL define the order of attempts when StrongBox key generation with an attestation challenge fails. Candidate orders: (a) StrongBox with challenge → StrongBox without challenge (`none`); (b) StrongBox with challenge → TEE with challenge (`android-key` from the TEE) → …; the design SHALL choose one and justify the trade-off between security level and attestation.
3. THE device-test checklist SHALL include checking which security level and which format a Pixel 7 actually produces for a `direct` request.

### Requirement 7: Existing credentials

**User Story:** As a user with passkeys from Goal 1, I want them to keep working unchanged, so that the update does not cost me any account.

1. THE KeltKey app SHALL keep sign-in, listing and deletion of credentials created before this goal (without an attestation challenge) unchanged; attestation matters only at registration. *[decide in design: confirm that no handling is needed]*
2. THE change SHALL NOT change the Room schema or the database version, unless the design requires it (R3.3, R4.2).

### Requirement 8: Tests, documentation and versioning

**User Story:** As the maintainer, I want the new byte encoding and decision logic checked automatically and the on-device checks listed, so that I know what to verify on the phone.

1. THE project SHALL have JVM unit tests for the `android-key` attestation statement and attestation object encoding, comparing against expected bytes (canonical key order `alg`, `sig`, `x5c`; `alg` as CBOR negative integer `-7`; `x5c` as an array of byte strings, order preserved; `fmt` text `"android-key"`).
2. THE project SHALL have JVM unit tests for the format decision of R1.1 for every `AttestationPreference` value. *[design: the decision logic is placed in pure Kotlin so it can be unit tested]*
3. The existing `none` attestation tests SHALL still pass unchanged.
4. `./gradlew assembleDebug testDebugUnitTest lintDebug` SHALL succeed.
5. THE README SHALL replace "Attestation format is `none`. `android-key` attestation is the next goal." with the new behaviour and the privacy note of R3.4, and SHALL list the new on-device checks under *Maintainer-verified checks*, marked as not run yet.
6. THE `EXTENSION POINT (android-key)` comments SHALL be removed or replaced by the real code.
7. THE ROADMAP item 2 SHALL be marked implemented by this change, noting that the Pixel 7 device test is still pending.
8. THE change SHALL NOT bump `versionCode` (separate `chore` PR, as in Goal 1a).

## Acceptance criteria

1. Encoding `AttestationStatement` `android-key` with `sig = S` and `x5c = [C1, C2, C3]` in an attestation object yields canonical CBOR `{"fmt": "android-key", "attStmt": {"alg": -7, "sig": h'S', "x5c": [h'C1', h'C2', h'C3']}, "authData": h'…'}` with maps in canonical key order, byte-exact against a hand-checked hex vector (unit test).
2. The `none` attestation object bytes are identical to Goal 1 (existing unit tests pass unchanged).
3. For `attestation` = `none`, absent and an unknown string, the format decision is `none`; for `indirect`, `direct` and `enterprise` it follows R1.1 as decided in the design (unit test).
4. No code path calls `setDevicePropertiesAttestationIncluded`, `setUniqueIdIncluded` or any `ATTESTATION_ID_*` API (code review / `grep`).
5. On a Pixel 7, registering on webauthn.io in Chrome with attestation "direct" returns `fmt` `android-key`, and webauthn.io verifies the registration successfully (maintainer check).
6. On a Pixel 7, registering with attestation "none" still returns `fmt` `none` (maintainer check).
7. For an `android-key` registration, the leaf certificate's public key equals the COSE key in `authData`, and its key description has `attestationChallenge` equal to `clientDataHash` (maintainer check with an RP or a decoder; in-app check as decided for R2.6).
8. `credProps` output for an `android-key` registration is the same as for `none` (`{"credProps": {"rk": true}}` when requested).
9. When attestation generation fails (simulated in a unit test where the decision/fallback logic allows it, otherwise by design review), registration still succeeds with `fmt` `none`, the key is in secure hardware, StrongBox is not disabled, and a WARN log names the reason.
10. Passkeys created before this change still sign in (maintainer check).
11. `./gradlew assembleDebug testDebugUnitTest lintDebug` succeeds; `versionCode` is unchanged; the Room database is still `version = 1` with only `1.json`.
12. The README states the new attestation behaviour and the privacy note, and lists the new maintainer checks (criteria 5, 6, 7, 10 and R6.3) as ⬜.

## Assumptions

- Chrome and Google Play services pass the RP's `attestation` value through to the provider in the creation request JSON. If a browser rewrites it (for example to `none`), KeltKey follows what it receives. **UNVERIFIED** on the device.
- The Pixel 7 can produce Keystore attestation for EC P-256 keys at least in the TEE; StrongBox attestation is **UNVERIFIED** until the design or the device test confirms it.
- Attestation needs no network access at registration time (attestation keys are already provisioned on the device).

## Out of scope

- Other attestation formats (`packed`, `tpm`, `android-safetynet`, `apple`, `fido-u2f`) and self attestation.
- Device ID attestation and enterprise attestation with unique identifiers (forbidden by R3.1).
- Verifying the Google attestation root or revocation status inside the app.
- A FIDO MDS entry or FIDO certification; submitting the AAGUID to the community list.
- Re-attesting or re-generating existing credentials.
- Attestation for assertions (sign-in), and Play Integrity or similar app attestation.
- Changes to key type (RSA, other curves), flags, sync or backup.
- A `versionCode` bump.
