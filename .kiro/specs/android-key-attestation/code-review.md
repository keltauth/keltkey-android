# android-key attestation for KeltKey registrations

KeltKey now answers WebAuthn registrations with an `android-key` attestation statement when the RP asks for `indirect`, `direct` or `enterprise`, and with `none` otherwise. When attestation is requested, the credential key is generated with `setAttestationChallenge(clientDataHash)`. The app checks the Keystore chain (leaf key equals the authData COSE key, challenge matches, both security levels are hardware, `uniqueId` is empty). It then wraps the chain and the signature `completeRegistration` already produces into `{alg: -7, sig, x5c}`. Any failure falls back to `none` without failing the registration and without moving the key out of StrongBox. The code follows the approved design closely. It uses no device-ID attestation API and leaves AAGUID, credProps, the Room schema and sign-in unchanged.

Watch for: only compilation, lint and design review cover the `HardwareKeyStore` glue and the `Authenticator` wiring. Real Keystore behaviour (StrongBox attestation on the Titan M2, RKP latency or offline failure, the actual chain shape) waits on device checks 16–19 (**confirmed** gap, acknowledged in the design, not blocking).

**Verdict**: APPROVED

## High-level view

The format decision is one enum property: `requestsAttestation` is true for every preference except `NONE`, and unknown or missing values parse to `NONE`. The same flag decides whether the key gets a challenge, so keys for `none` registrations are identical to Goal 1 keys.

Key generation runs through a pure-Kotlin attempt loop: StrongBox+challenge → StrongBox → TEE+challenge → TEE. A failed attested attempt is retried at the same level without the challenge, so attestation never pushes a key from StrongBox to the TEE. Without a challenge the loop repeats the Goal 1 sequence, with one deliberate addition: `delete()` now runs before a non-level StrongBox exception propagates. JVM tests cover the loop well, including call order, delete counts, events and that the challenge array is passed through unchanged.

`CallerVerifier` settles `client.clientDataHash` before key generation. That one array is the Keystore challenge, is compared against the key description, and is signed with `authData` in `completeRegistration`. The resulting credential-key signature, already self-verified, becomes `attStmt.sig`, so no second prompt is needed.

The chain check uses a hand-written DER reader limited to the first six KeyDescription fields. It never throws, and each failure maps to an `AttestationFallback` reason that is logged by name only. If a key was generated with a challenge but its chain is unreadable or fails the check, the key is kept and the answer is `none`. The design accepts this because the challenge does not change key protection.

The CBOR encoding matches the spec byte for byte. Top-level keys are fmt, attStmt, authData, and attStmt keys are alg, sig, x5c. `alg` encodes as `26` (-7), and `x5c` stays leaf first. Tests pin the full vector, the realistic length heads (`5847`, `5902bc`), the x5c order and the constructor guards. The three existing `none` vectors are untouched.

<details>
<summary>Issues (1)</summary>

1. **Device-only paths unverified** — the `HardwareKeyStore` chain read, the `GENERATION_FAILED`/`CHAIN_UNAVAILABLE` fallbacks and the `Authenticator` wiring have no automated test and no device run (confirmed). Run README checks 16–19 (device-test.md) on the Pixel 7 before calling the feature shipped. Not blocking for merge.

</details>

<details>
<summary>Details</summary>

### Challenge binding across the three consumers

```
CallerVerifier ──► VerifiedClient.clientDataHash (val, computed once)
                        │
       ┌────────────────┼──────────────────────┐
       ▼                ▼                      ▼
setAttestationChallenge  AndroidKeyAttestation  authedSignature.update(authData, hash)
 (HardwareKeyStore)      .check(kd.challenge)    (completeRegistration → attStmt.sig)
```

The leaf-key check compares `CoseKey.ec2P256(leaf.publicKey)` with the exact `cose` bytes written into `authData`. That is the same comparison the RP makes. On AndroidKeyStore, `GeneratedKey.publicKey` already comes from `getCertificate(alias)`, which is the leaf, so this check should never fire there. The design keeps it as a guard against vendor Keystores that might return a chain for a different entry.

### Privacy posture and fail-open fallback

`generate` is still the only `KeyGenParameterSpec` builder, and its only attestation call is `setAttestationChallenge`. A grep for the device-ID attestation APIs finds nothing, and `checkDescription` also refuses a non-empty `uniqueId`. The remaining privacy cost is documented in the README rather than mitigated. Under RKP, the certificate above the leaf (`x5c[1]`) is unique to the phone until the attestation key rotates. Any RP that asks for attestation can therefore link that phone's passkeys, even across sites. This matches the design's rejection of `indirect → none` and of a user opt-out.

Every attestation failure fails open to `none`, never to a failed registration. `certificateChain` swallows any exception, a null or empty result, and non-X.509 entries without logging the exception class. On the device, the WARN line will say only `CHAIN_UNAVAILABLE`, which is all the design specifies. The `when` over `KeyAttestation` is total and sits inside the existing `ok`/`finally` delete block, so no new path can leave an orphaned key.

### Test coverage

`KeyDescriptionTest` and `AndroidKeyAttestationTest` are substantive. The chain-level reasons run against real keytool-generated P-256 certificates that carry the extension, and hand-built descriptions cover both security-level fields and `uniqueId`.

Not tested: the `HardwareKeyStore` glue (the `code(e)` cause walk, the exception classifier, the `getCertificateChain` read), the `GENERATION_FAILED` and `CHAIN_UNAVAILABLE` branches, and the `Authenticator` wiring from `PreparedRegistration.x5c` to the final statement. The design accepts this gap because the project has no Robolectric and Keystore attestation cannot be emulated. These paths stay unverified until device checks 16–19 run, including the airplane-mode RKP case.

</details>

<details>
<summary>File map</summary>

- `webauthn/json/CreationOptions.kt`: `AttestationPreference.requestsAttestation`, KDoc.
- `webauthn/AttestationObject.kt`: `AttestationStatement.AndroidKey`, `None` KDoc.
- `webauthn/AndroidKeyAttestation.kt` (new): `AttestationFallback`, `KeyDescription` DER parser, `AndroidKeyAttestation.check`/`checkDescription`.
- `keystore/KeyGenerationAttempts.kt` (new): pure-Kotlin attempt loop.
- `keystore/HardwareKeyStore.kt`: `KeyAttestation` on `GeneratedKey`, loop call, chain read, log events, `code(e)`.
- `authenticator/Authenticator.kt`: challenge passing, chain check, `x5c` on `PreparedRegistration`, statement selection, fallback/INFO logging; `selectAttestation` removed.
- Tests: `AttestationObjectTest`, `CreationOptionsTest` (extended); `AndroidKeyAttestationTest`, `KeyDescriptionTest`, `KeyGenerationAttemptsTest` (new).
- `README.md`, `ROADMAP.md`, `.kiro/specs/android-key-attestation/*`: docs, privacy note, device checks 16–19, spec.

Full diff: `git -C /projects/sandbox/keltkey diff main...feat/roadmap-2-android-key-attestation`

</details>
