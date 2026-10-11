# KeltKey — Goal 2 design: `android-key` attestation

Related: [requirements](requirements.md) ("R*n*") · [device test](device-test.md) · [Goal 1 design](../on-device-passkeys/design.md) ("G1 §*n*") · [Goal 1a design](../device-test-polish/design.md) ("G1a §*n*") · [research report](../../../docs/research/android-credential-provider.md) Q8 · [roadmap](../../../ROADMAP.md) item 2

## 1. Overview

Goal 1 built the create flow so that `android-key` could be added without restructuring (G1 §11). Goal 2 fills in the four extension points and adds one in-app check:

1. **Format decision.** `AttestationPreference.requestsAttestation` is `false` for `none` (and absent/unknown values) and `true` for `indirect`, `direct` and `enterprise` (§4).
2. **Key generation.** When attestation is requested, `Authenticator` passes `client.clientDataHash` as the attestation challenge. `HardwareKeyStore.generateCredentialKey` tries each security level first *with* the challenge, then *without* it. It moves to the next level (TEE) only when that level cannot make a key at all. Attestation therefore never pushes a key out of StrongBox (§5). The attempt order lives in a new pure-Kotlin function `runKeyGenerationAttempts` (`keystore/KeyGenerationAttempts.kt`), so it is unit-tested on the JVM. On success `HardwareKeyStore` reads `KeyStore.getCertificateChain(alias)`.
3. **Chain check.** A new pure-Kotlin `AndroidKeyAttestation.check` checks the chain before it is used: at least 2 certificates, the leaf public key equals the COSE key in `authData`, the key description's `attestationChallenge` equals `clientDataHash`, both security levels are hardware, and `uniqueId` is empty (§6).
4. **Statement.** `completeRegistration` puts the signature it already makes and self-tests into the new `AttestationStatement.AndroidKey(sig, x5c)`. The encoding is `{"alg": -7, "sig": …, "x5c": [...]}` (§7).

Every attestation failure falls back to `none`. Registration still succeeds, and one WARN line names the reason class (§5, §6, §11). Nothing else changes: not the authenticator data, the AAGUID, the response JSON, sign-in, the Room schema (still `version = 1`) or `versionCode` (still 2).

## 2. Technology stack

Unchanged from G1 §2 and G1a §2 (locked). **There are no new dependencies.** The chain check uses JDK APIs only (`java.security.cert.X509Certificate`, `java.security.interfaces.ECPublicKey`), together with a hand-written DER reader limited to the four ASN.1 types it needs (§6.2). BouncyCastle and other ASN.1 libraries are rejected for the same reason the CBOR library was in G1 §8.3: we need fewer than ~80 lines, decoding only, of a fixed structure. Android also no longer offers a public BouncyCastle API.

The `webauthn` package keeps its rule: no `android.*` imports, so the code is unit-testable on the JVM.

## 3. Files to change

| File | Change |
|---|---|
| `webauthn/json/CreationOptions.kt` | `AttestationPreference.requestsAttestation`; KDoc of `requestedAttestation` (§4) |
| `webauthn/AttestationObject.kt` | New `AttestationStatement.AndroidKey`; remove the EXTENSION POINT comment (§7) |
| `webauthn/AndroidKeyAttestation.kt` (**new**) | `AttestationFallback` enum, `KeyDescription` DER parser, `AndroidKeyAttestation.check` (§6) |
| `keystore/KeyGenerationAttempts.kt` (**new**) | Pure-Kotlin `runKeyGenerationAttempts`, `AttemptResult`, `KeyGenerationEvents`: the attempt order of §5.3. No `android.*` and no `R` imports |
| `keystore/HardwareKeyStore.kt` | Calls `runKeyGenerationAttempts` (§5.3); `KeyAttestation` result on `GeneratedKey`; chain read; logging callbacks; remove the EXTENSION POINT comment; rewrite the KDoc of `generateCredentialKey` |
| `authenticator/Authenticator.kt` | Pass the challenge, run the check, carry `x5c` in `PreparedRegistration`, build the statement, log the fallback, the requested preference and the format (§8); replace `selectAttestation` and the EXTENSION POINT comments; rewrite the `sig` comment in `completeRegistration` |
| `app/src/test/.../webauthn/AttestationObjectTest.kt` | New `android-key` vectors; existing `none` tests unchanged (§12.1) |
| `app/src/test/.../webauthn/AndroidKeyAttestationTest.kt` (**new**), `app/src/test/.../webauthn/KeyDescriptionTest.kt` (**new**), `app/src/test/.../keystore/KeyGenerationAttemptsTest.kt` (**new**) | §12.1 |
| `app/src/test/.../webauthn/json/CreationOptionsTest.kt` | Preference mapping cases (§12.1) |
| `README.md` | Security-model bullet, privacy note, maintainer checks 16–19 (§13) |
| `ROADMAP.md`, `.kiro/specs/android-key-attestation/device-test.md` (**new**) | Item 2 marked implemented with the pending device test; device-test checklist (§13) |

**Stale Goal 1 comments (R8.6).** Besides the four `EXTENSION POINT (android-key)` comments (`Authenticator.kt` ~106 and ~211, `HardwareKeyStore.kt` ~160, `AttestationObject.kt` ~14), these comments describe Goal 1 behaviour and are rewritten to describe Goal 2:
- `HardwareKeyStore.generateCredentialKey` KDoc (~47): "[attestationChallenge] is always null in Goal 1 …" → "[attestationChallenge] is the clientDataHash when the RP asked for attestation, otherwise null; see §5.3 for the attempt order."
- `Authenticator.completeRegistration` (~153): "`sig` is exactly the android-key attStmt "sig" that Goal 2 will keep …" → "`sig` is also the android-key attStmt "sig"."
- `Authenticator.selectAttestation` KDoc (~210, "Goal 1 always answers `none`"): removed together with the function.
- `AttestationPreference` KDoc (`CreationOptions.kt` ~8) and `requestedAttestation` KDoc (~24): replaced as in §4.1.
- `AttestationStatement.None` KDoc (`AttestationObject.kt` ~8) → "`none` attestation: empty statement. Used when the RP did not ask for attestation or android-key is unavailable." (round-2 NIT 1).

`grep -rnE "Goal 2|Goal 1 always" app/src` must return nothing (§12.2).

**Not changed:** `SecurityLevel.kt`, `Cbor.kt`, `CoseKey.kt`, `AuthenticatorData.kt`, `ClientDataJson.kt`, `WebAuthn.kt` (AAGUID), `ResponseJson.kt`, `AuthenticatorException.kt` (no new reason), `ProviderErrors.kt`, `CallerVerifier.kt`, `CreatePasskeyActivity.kt`, `GetPasskeyActivity.kt`, `KeltKeyCredentialProviderService.kt`, everything in `data/`, `app/schemas/.../1.json`, the UI, `app/build.gradle.kts` (`versionCode = 2`).

**Precondition, confirmed in the code (R2.2):** `CreatePasskeyActivity.register` calls `callerVerifier.verify(...)` before `authenticator.prepareRegistration(options, client)`. `VerifiedClient.clientDataHash` is a `val` that is computed once: the browser's hash for privileged callers, or `ClientDataJson.hash` of the `clientDataJson` that KeltKey built. Nothing writes to it afterwards. The same array is used as the challenge (§8), signed in `completeRegistration`, and checked in §6, so all three are the same bytes. `KeyGenParameterSpec` copies the challenge in `build()`; nothing writes `clientDataHash` anyway.

## 4. When to emit `android-key` (R1)

### 4.1 Decision: `indirect`, `direct`, `enterprise` → `android-key`; everything else → `none`

```kotlin
/** Attestation conveyance preference requested by the RP. */
enum class AttestationPreference {
    NONE, INDIRECT, DIRECT, ENTERPRISE;

    /** true → try android-key (falls back to none); false → none, and no attestation challenge on the key. */
    val requestsAttestation: Boolean get() = this != NONE
}
```

The KDoc of `CreationOptions.requestedAttestation` becomes "The RP's attestation conveyance preference; [AttestationPreference.requestsAttestation] decides whether android-key is attempted."

`CreationOptions.parse` stays as it is. `"indirect"`, `"direct"` and `"enterprise"` map to their values. Everything else maps to `NONE`: absent, JSON `null`, `"none"`, unknown strings (including different case such as `"Direct"`) and non-strings. This matches WebAuthn, where unknown values are ignored. This parsing is the only validation of the `attestation` input, and it cannot fail.

Options considered for `indirect`:
- **`indirect` → `none`.** This would give the most privacy. But `indirect` means the RP *wants* verifiable attestation and lets the client anonymize it. KeltKey has no anonymization CA. It could only drop the attestation, which leaves an RP that asked for attestation with nothing. The device data revealed is the same for `indirect` and `direct`, so dropping it buys no privacy over what an RP asking `direct` already gets. Rejected.
- **`indirect` → `android-key` (chosen).** An RP gets an attestation exactly when it asked for one, and an RP that sent `none` or nothing gets nothing. Whether Chrome changes `indirect` before it reaches the provider is **UNVERIFIED**. KeltKey follows whatever value it receives.

`enterprise` is handled exactly like `direct` (R1.3). KeltKey never adds anything enterprise-specific or uniquely identifying (§9). The check in §6 even refuses a chain that contains a `uniqueId`.

### 4.2 No user setting (R1.4)

No "never send attestation" setting is added. RPs that do not need attestation already get `none` through the conveyance preference, and that is the WebAuthn default. An RP that asks for attestation may enforce a policy that needs it. A global opt-out would then make registrations fail at that RP, with no explanation for the user. The privacy cost is documented in the README (§9.2, §13). A setting would also need persistent state and UI, and would add a test dimension, for a case nobody has asked for. It goes on the backlog (§14).

### 4.3 `attestationFormats` is ignored (R1.5)

The WebAuthn L3 `attestationFormats` member is not parsed. It is only a preference ordering, and authenticators may ignore it. KeltKey supports exactly one non-`none` format, and an RP that lists only formats other than `android-key` will still validate the `android-key` statement against its policy or ignore it. Honouring the member would add parsing and test surface for no current RP. It goes on the backlog (§14).

## 5. Key generation with an attestation challenge (R2.1, R2.7, R5, R6)

### 5.1 Known StrongBox behaviour on the Pixel 7 / Titan M2 (R6.1)

- **EC P-256 attestation in StrongBox.** StrongBox KeyMint must support key attestation with P-256 (Keystore docs, StrongBox requirements). The Goal 1 device test confirmed that the Pixel 7 makes StrongBox P-256 keys with auth per use (README check 8). StrongBox *attestation* of those keys is **UNVERIFIED** (device check 18, §13).
- **Attestation key source.** The Pixel 7 launched with Android 13, where RKP is mandatory for TEE KeyMint. Whether its StrongBox (Titan M2) uses RKP-provisioned or factory-provisioned attestation keys is **UNVERIFIED**. The app does not depend on the answer.
- **Errors when attestation keys are missing.** On API 33+, Keystore reports an empty or unprovisioned RKP pool as `android.security.KeyStoreException` with `numericErrorCode == ERROR_ATTESTATION_KEYS_UNAVAILABLE` (retry policy `RETRY_WHEN_CONNECTIVITY_AVAILABLE`). `KeyPairGenerator.generateKeyPair()` usually wraps it in a `ProviderException`. **UNVERIFIED:** the exact wrapping, and whether keystore2 first blocks while it tries to fetch RKP keys over the network. `StrongBoxUnavailableException` is the platform mapping of KeyMint `HARDWARE_TYPE_UNAVAILABLE`. It means "no usable StrongBox" and is not specific to attestation. Other KeyMint failures (for example an unsupported tag) arrive as `ProviderException` with a `KeyStoreException` cause.
- **Design consequence.** The code does **not** switch on exception classes or error codes when an attested attempt fails, because they are unverified and differ between devices. *Any* exception from an attempt with a challenge counts as "attestation failed at this level". The exception class and the numeric code are only logged (§11).

### 5.2 Decision: order of attempts (R6.2)

Candidate orders:
- **(a) StrongBox with challenge → StrongBox without challenge (`none`) → [only if StrongBox cannot make a key at all] TEE with challenge → TEE without challenge (chosen).**
- (b) StrongBox with challenge → TEE with challenge → … This would give the RP an attestation more often. But on a device where StrongBox works and only StrongBox attestation fails, it would move the user's key from the stronger StrongBox to the TEE, just because a site asked for attestation. That breaks R5.2 and the user story of R6. Rejected.

The trade-off goes towards protection: the user keeps the strongest key storage the device offers, and an RP that asked for attestation may get `none` on such a device. The `none` result is a valid answer the RP's policy can handle, while weaker key protection would be silent. Reaching TEE-with-challenge does not weaken anything: without attestation, Goal 1 would also have used the TEE in that case.

### 5.3 `HardwareKeyStore` and `KeyGenerationAttempts` changes

```kotlin
/** Outcome of key attestation for one generated key. Never stored. */
sealed interface KeyAttestation {
    /** No challenge was passed (RP asked for none). */
    object NotRequested : KeyAttestation
    /** The key was generated with the challenge; chain as returned by Keystore, leaf first. */
    class Chain(val certificates: List<X509Certificate>) : KeyAttestation
    /** A challenge was requested but no chain is available; the key has full protection anyway. */
    class Unavailable(val reason: AttestationFallback) : KeyAttestation
}

class GeneratedKey(
    val alias: String, val publicKey: ECPublicKey, val securityLevel: SecurityLevel,
    val attestation: KeyAttestation,
)
```

`generateCredentialKey(alias, attestationChallenge: ByteArray?)` keeps its signature. `generate(alias, challenge, strongBox)` is unchanged: the challenge is the only difference between the specs, so R2.7 holds by construction.

**Decision: the attempt order is a pure-Kotlin function.** It is the most intricate new logic (up to four attempts, a delete on every failure path, level-specific catch rules, R5.2 and R5.5). The only `android.*` parts are the `generate` call, the exception classification and the logging, so these are injected and the loop is unit-tested on the JVM (§12.1, acceptance criterion 9). The alternative, keeping the loop inline and relying on design review, was rejected because the test costs one small file. The function uses `Boolean strongBox` instead of `SecurityLevel`, because `SecurityLevel` imports `R`.

`keystore/KeyGenerationAttempts.kt` (no `android.*`, no `R` imports; `AuthenticatorException` is pure Kotlin and may be used):

```kotlin
/** Result of the attempt loop. When it is returned, a key exists under the alias. */
internal class AttemptResult(val strongBox: Boolean, val attested: Boolean)

/** Logging hooks; HardwareKeyStore implements them with android.util.Log. Must not throw. */
internal interface KeyGenerationEvents {
    /** An attempt with the attestation challenge failed at this level; the same level is retried without it. */
    fun attestedAttemptFailed(strongBox: Boolean, e: Exception)
    /** A StrongBox attempt without challenge failed with a level failure; the TEE is tried next. */
    fun strongBoxFallback(e: Exception)
    /** The TEE attempt without challenge failed; registration fails with KeyGenerationFailed. */
    fun teeFailed(e: Exception)
}

/**
 * Generates a key in the order StrongBox+challenge → StrongBox → TEE+challenge → TEE (§5.2).
 * [attempt] generates a key and throws on failure. [delete] removes a partial key and never throws.
 * [isStrongBoxLevelFailure] decides whether a no-challenge StrongBox failure moves on to the TEE.
 * Throws AuthenticatorException(KeyGenerationFailed) if the TEE attempt without challenge fails;
 * rethrows any other exception from a no-challenge StrongBox attempt unchanged (after delete).
 */
internal fun runKeyGenerationAttempts(
    wantStrongBox: Boolean,
    challenge: ByteArray?,
    attempt: (strongBox: Boolean, challenge: ByteArray?) -> Unit,
    delete: () -> Unit,
    isStrongBoxLevelFailure: (Exception) -> Boolean,
    events: KeyGenerationEvents,
): AttemptResult {
    val levels = if (wantStrongBox) listOf(true, false) else listOf(false)
    for (strongBox in levels) {
        if (challenge != null) {
            try {
                attempt(strongBox, challenge)
                return AttemptResult(strongBox, attested = true)
            } catch (e: Exception) {                       // any failure, see §5.1
                events.attestedAttemptFailed(strongBox, e)
                delete()
            }
        }
        try {
            attempt(strongBox, null)
            return AttemptResult(strongBox, attested = false)
        } catch (e: Exception) {
            delete()
            if (strongBox && isStrongBoxLevelFailure(e)) { events.strongBoxFallback(e); continue }
            if (strongBox) throw e
            events.teeFailed(e)
            throw AuthenticatorException(Reason.KeyGenerationFailed, "key generation failed", e)
        }
    }
    error("unreachable")                                   // the TEE iteration always returns or throws
}
```

- **Decision: throw `AuthenticatorException(KeyGenerationFailed)` directly** instead of a new `KeyGenerationExhausted` type (as the review sketched). It is the exception `HardwareKeyStore` already throws for this case, and it is pure Kotlin, so a wrapper would only be translated back.
- **With `challenge == null` the attempt sequence is exactly Goal 1's** (R1.2): StrongBox → (level failure) TEE → `KeyGenerationFailed`; other StrongBox exceptions propagate. The one deliberate change: a non-level StrongBox exception now calls `delete()` before it propagates (Goal 1 did not). `delete` is a no-op when nothing exists and never throws, and R5.6 asks for deletion on every failure path.
- **`HardwareKeyStore` glue:**

  ```kotlin
  val result = runKeyGenerationAttempts(
      wantStrongBox,                                       // computed exactly as today
      attestationChallenge,
      attempt = { sb, ch -> generate(alias, ch, strongBox = sb) },
      delete = { delete(alias) },
      isStrongBoxLevelFailure = { it is StrongBoxUnavailableException || it is ProviderException },
      events = logEvents,                                  // private object in HardwareKeyStore
  )
  ```

  `logEvents` writes:
  - `attestedAttemptFailed`: `Log.w(TAG, "HardwareKeyStore: attested key generation failed in ${if (sb) "StrongBox" else "TEE"} (${e.javaClass.simpleName}, code=${code(e)}); retrying without attestation", e)`, with the stack trace as in §11 and the existing StrongBox WARNs. Keystore exception messages carry no certificate data (R3.2).
  - `strongBoxFallback`: the two existing Goal 1 messages, unchanged ("StrongBox unavailable, falling back to TEE" for `StrongBoxUnavailableException`, otherwise "StrongBox rejected key spec, falling back to TEE"), with `e`.
  - `teeFailed`: the existing `Log.e(TAG, "HardwareKeyStore: TEE key generation failed", e)`.
- `code(e)`: inspect `e`, then `e.cause`, … up to 6 throwables in total, and return the `numericErrorCode` of the first `android.security.KeyStoreException`, or `-` if there is none (round-2 NIT 5). `minSdk = 34`, so no API guard is needed.
- After the loop: `enforceHardware(alias)` and `publicKey(alias)` are unchanged, including their failures (fatal, the key is deleted). A software key is not an attestation failure: the same device would also produce a software key without a challenge. So `SoftwareKeyRefused` stays fatal, as in G1 §10.
- Attestation result:
  - challenge is null → `NotRequested`.
  - `!result.attested` → `Unavailable(GENERATION_FAILED)`.
  - `result.attested` → `keyStore().getCertificateChain(alias)`. If that throws, returns null or an empty array, or contains a certificate that is not an `X509Certificate`, the result is `Unavailable(CHAIN_UNAVAILABLE)`. The key is **kept** (§5.4), and nothing is logged here because `Authenticator` logs the fallback. Otherwise the result is `Chain(list)`, in the order Keystore returned (leaf first).
- R5.5 holds by construction: `runKeyGenerationAttempts` has no access to `disableStrongBox()`, and `logEvents` does not call it. Only the use-time paths in `Authenticator` set that flag, exactly as in Goal 1.
- Worst case: 4 key generations. This only happens on a StrongBox device where StrongBox cannot make the key at all and TEE attestation also fails. The latency (StrongBox key generation takes about a second, **UNVERIFIED**) only affects failure paths. The work runs on `Dispatchers.IO` behind the existing "Working" status.
- Cancellation (back press) during generation: unchanged. `generate` blocks and cannot be interrupted. The existing `prepareRegistration` cancellation handler deletes the key that was produced.

### 5.4 Decision: falling back after generation keeps the attested key (R5.3)

There are two kinds of fallback:
- **Generation failed with the challenge** (`GENERATION_FAILED`). The key that is used was generated *without* a challenge. R5.3 is met directly.
- **Generation succeeded, but the chain is unavailable or fails the §6 check.** KeltKey keeps the key and answers `none`.
  - Regenerating without a challenge was rejected. It would cost a second key generation (about 1 s in StrongBox) and could land on a different security level if StrongBox fails the second time, all to remove a challenge that does no harm.
  - Keeping the key is acceptable. `ATTESTATION_CHALLENGE` is only an input to certificate generation. KeyMint does not store it as a key characteristic, so the key's protection (purpose, digest, auth per use, security level) is identical to a key without a challenge.
  - The only trace is the attestation certificate inside the device's Keystore entry. That certificate contains the non-secret `clientDataHash`. It is never exported (§9) and is deleted together with the key.

## 6. Chain check before answering `android-key` (R2.6)

### 6.1 Decision: also parse the key description

R2.6 requires the leaf-key check. The design adds a check of the key description too. If an RP asks for `direct` and receives an `android-key` statement that fails verification, it usually rejects the whole registration, and the user is locked out. With `none` it can apply its policy instead. Checking in the app turns a broken device chain into a working `none` registration (R5.1).

- **Checked:**
  - the challenge;
  - that both security levels are hardware: a `Software` attestation level is the case most often rejected by RPs and the cheapest to detect;
  - that `uniqueId` is empty: defence in depth for R3.1. It cannot be non-empty unless `setUniqueIdIncluded` is called.
- **Not checked:** the authorization lists (`purpose`, `origin`, `allApplications`). KeltKey sets them in the key spec itself, and parsing them would double the parser.
- **Not done:** chain signatures or the Google root. They are verified by the RP and are out of scope.

On AndroidKeyStore, `getCertificate(alias)` (the source of `GeneratedKey.publicKey`) is the chain's leaf, so the leaf-key check is expected never to fail. It is kept because R2.6 requires it, it costs nothing, and it guards against a vendor Keystore that returns a chain for a different entry.

### 6.2 `webauthn/AndroidKeyAttestation.kt` (pure Kotlin, JDK only)

```kotlin
/** Why android-key was not produced. Logged by name only; never carries certificate data. */
enum class AttestationFallback {
    GENERATION_FAILED, CHAIN_UNAVAILABLE, CHAIN_TOO_SHORT, CERT_ENCODING_FAILED, PUBLIC_KEY_MISMATCH,
    KEY_DESCRIPTION_MISSING, KEY_DESCRIPTION_INVALID, CHALLENGE_MISMATCH, SOFTWARE_ATTESTATION,
    UNIQUE_ID_PRESENT, CHECK_ERROR,
}

/** The first six fields of the Keystore key description (OID 1.3.6.1.4.1.11129.2.1.17). */
class KeyDescription(
    val attestationVersion: Long, val attestationSecurityLevel: Int, val keyMintVersion: Long,
    val keyMintSecurityLevel: Int, val attestationChallenge: ByteArray, val uniqueId: ByteArray,
) {
    companion object {
        const val OID = "1.3.6.1.4.1.11129.2.1.17"
        /** [extensionValue] is X509Certificate.getExtensionValue(OID): an OCTET STRING wrapping the DER. */
        fun parseExtension(extensionValue: ByteArray): KeyDescription?   // null = malformed
        fun parse(der: ByteArray): KeyDescription?                          // null = malformed
    }
}

sealed interface AndroidKeyCheck {
    class Ok(val x5c: List<ByteArray>) : AndroidKeyCheck
    class Failed(val reason: AttestationFallback) : AndroidKeyCheck
}

object AndroidKeyAttestation {
    fun check(chain: List<X509Certificate>, cosePublicKey: ByteArray, clientDataHash: ByteArray): AndroidKeyCheck
}
```

The steps of `check`, in order. The first failing step decides the reason.

1. `chain.size >= 2`, otherwise `CHAIN_TOO_SHORT`. A key without attestation has a single self-made certificate. A real attestation chain always has at least the leaf and the root.
2. `chain[0].publicKey` is an `ECPublicKey`, and `CoseKey.ec2P256(it).contentEquals(cosePublicKey)`, otherwise `PUBLIC_KEY_MISMATCH`. If `ec2P256` throws `IllegalArgumentException` (for example a non-P-256 key), the reason is also `PUBLIC_KEY_MISMATCH`.
3. `chain[0].getExtensionValue(KeyDescription.OID)` is not null, otherwise `KEY_DESCRIPTION_MISSING`.
4. `KeyDescription.parseExtension(...)` is not null, otherwise `KEY_DESCRIPTION_INVALID`.
5. `attestationChallenge.contentEquals(clientDataHash)`, otherwise `CHALLENGE_MISMATCH`. The value is not secret, so a plain comparison is used.
6. `attestationSecurityLevel` and `keyMintSecurityLevel` are both in `{1 (TrustedEnvironment), 2 (StrongBox)}`, otherwise `SOFTWARE_ATTESTATION`. The level is not compared with `KeyInfo`. An RP may accept a TEE attestation of a StrongBox key, and the list in the app already shows the `KeyInfo` level.
7. `uniqueId.isEmpty()`, otherwise `UNIQUE_ID_PRESENT`.
8. `x5c = chain.map { it.encoded }`. A `CertificateEncodingException` gives `CERT_ENCODING_FAILED`.

`check` wraps steps 1–8 in `try { … } catch (e: CertificateEncodingException) { Failed(CERT_ENCODING_FAILED) } catch (e: Exception) { Failed(CHECK_ERROR) }` (round-2 NIT 3). It never throws. Steps 5–7 live in `internal fun checkDescription(kd, clientDataHash): AttestationFallback?` (null = ok), so the tests cover each security-level field with hand-built `KeyDescription` values (round-2 NIT 2). The chain length has **no upper bound**. The chain comes from the device's own Keystore, not from an untrusted party, and a real chain has 2–5 entries (about 0.5–1 KB each). That is well within the Binder and response-JSON sizes Goal 1 already handles.

**DER reader** (private to the file). Supported tags: `0x30` SEQUENCE, `0x02` INTEGER, `0x0A` ENUMERATED, `0x04` OCTET STRING.
- Lengths: the short form (`< 0x80`), or the long form `0x81 n` / `0x82 nn` / `0x83 nnn`.
- Rejected (the parser returns null): the indefinite form `0x80`, more than 3 length bytes, a length that runs past the enclosing element, and an unexpected tag at any of the six positions.

`parse(der)`:
1. The outer element must be a SEQUENCE that spans the whole input. Trailing bytes after it are rejected.
2. Read the six fields in order. **Both INTEGER fields:** 1–8 content bytes, read as an unsigned big-endian value. A leading `00` is allowed (DER INTEGERs are signed, so 200 is `02 02 00 C8`). The values are only stored in `KeyDescription` and never used for decisions, so no sign handling is needed; 0 or more than 8 content bytes returns null.
   - INTEGER `attestationVersion` (versions seen: 3, 4, 100, 200, 300, 400);
   - ENUMERATED `attestationSecurityLevel` (exactly 1 content byte);
   - INTEGER `keyMintVersion`;
   - ENUMERATED `keyMintSecurityLevel`;
   - OCTET STRING `attestationChallenge` (0–128 bytes, the KeyMint limit);
   - OCTET STRING `uniqueId`.
3. The remaining elements of the sequence (`softwareEnforced`, `hardwareEnforced` and anything newer versions add) are skipped without parsing.

`parseExtension` unwraps one OCTET STRING that must span the whole input, then calls `parse`.

`AttestationFallback.GENERATION_FAILED` and `CHAIN_UNAVAILABLE` are set by `HardwareKeyStore` (§5.3). All other values come from `check`. The enum lives in `webauthn`, so both packages and the tests can use it.

## 7. The `android-key` statement and CBOR (R2.3–R2.5)

```kotlin
/** `android-key` (WebAuthn L3 §8.4). [sig] = DER ECDSA over authData || clientDataHash; [x5c] leaf first. */
class AndroidKey(val sig: ByteArray, val x5c: List<ByteArray>) : AttestationStatement {
    init {
        require(sig.isNotEmpty()) { "sig must not be empty" }
        require(x5c.isNotEmpty() && x5c.all { it.isNotEmpty() }) { "x5c must hold at least one certificate" }
    }
    override val fmt = "android-key"
    override fun toCbor(): CborValue = CborValue.CborMap(
        listOf(
            CborValue.TextString("alg") to CborValue.int(WebAuthn.COSE_ALG_ES256.toLong()),
            CborValue.TextString("sig") to CborValue.ByteString(sig),
            CborValue.TextString("x5c") to CborValue.CborArray(x5c.map { CborValue.ByteString(it) }),
        ),
    )
}
```

- A plain `class`, not a `data class`: `ByteArray` has no structural `equals`. This matches `CborValue.ByteString`. It is nested in `AttestationStatement`, next to `None`.
- `alg` is the constant -7. All KeltKey keys are ES256 (R2.3), and a constructor parameter would be dead flexibility. If another key type is added later, it becomes a parameter then.
- **Canonical order.** `Cbor` sorts map keys bytewise by their encoding. The three keys are 3-byte text strings with the same head `0x63`, so the first character decides: `a` (0x61) < `s` (0x73) < `x` (0x78), giving **alg, sig, x5c**. The top-level map keeps the Goal 1 order **fmt, attStmt, authData** (heads 0x63 < 0x67 < 0x68). `CborArray` keeps the item order, so `x5c` stays leaf first. `fmt` `"android-key"` is 11 bytes, encoded as `6B 616E64726F69642D6B6579`.
- **Encoded shape.** `A3 | 63 "fmt" 6B "android-key" | 67 "attStmt" A3 63 "alg" 26 63 "sig" <bstr sig> 63 "x5c" 8n <bstr cert>… | 68 "authData" <bstr authData>`.
- **`sig`.** This is the `sig` that `completeRegistration` already computes after the BiometricPrompt: `authedSignature.update(authData); update(clientDataHash); sign()` with `SHA256withECDSA`, using the credential private key. The result is DER `ECDSA-Sig-Value`, 70–72 bytes. It is self-verified against the public key parsed back out of `authData`. There is no second prompt and no second signature (R2.4).
- A `none` statement and its bytes are unchanged (R8.3).

## 8. Registration flow changes (`Authenticator`)

`PreparedRegistration` gets `internal val x5c: List<ByteArray>?`. It is null when the answer will be `none`. It is held only in memory for the duration of the transaction (R3.3).

In `generateRegistrationKey`:
1. `val challenge = if (options.requestedAttestation.requestsAttestation) client.clientDataHash else null`.
2. `val key = keyStore.generateCredentialKey(alias, attestationChallenge = challenge)`.
3. Inside the existing `try`: `val cose = CoseKey.ec2P256(key.publicKey)`. `authData` is built from `cose` (same bytes as today).
4. The value of `x5c` depends on `key.attestation`:
   - `NotRequested` → `x5c = null`, no log.
   - `Unavailable(reason)` → `x5c = null`, then `fallback(reason)`.
   - `Chain(certs)` → `when (val r = AndroidKeyAttestation.check(certs, cose, client.clientDataHash))`. `Ok` gives `x5c = r.x5c`. `Failed` gives `x5c = null`, then `fallback(r.reason)`.

   `fallback(reason)` logs WARN `"Authenticator: android-key unavailable ($reason) for ${client.rpId}; answering none"`. The user sees nothing (R5.4).
5. The remaining steps are unchanged: `initSignature`, the StrongBox recovery, `ok = true`, and the `PreparedRegistration`.

In `completeRegistration`, `selectAttestation(...)` is removed and replaced, after the self-test, by:

```kotlin
val statement = prepared.x5c?.let { AttestationStatement.AndroidKey(sig, it) } ?: AttestationStatement.None
```

The registration INFO line gains `, requested=${prepared.options.requestedAttestation}, attestation=${statement.fmt}`. For `android-key` it also gains `((statement as? AttestationStatement.AndroidKey)?.let { " (x5c=${it.x5c.size})" } ?: "")` (R3.2, round-2 NIT 6). Example: `Authenticator: registered AbCdEfGh for webauthn.io (STRONGBOX), credProps=true, requested=DIRECT, attestation=android-key (x5c=4)`. `requested` makes requirements assumption 1 visible: `requested=NONE` for an RP that asked for `direct` means the browser or GMS rewrote the preference.

The rest of `completeRegistration` stays as it is: the row uses `aaguid = WebAuthn.AAGUID.toString()`, and `ResponseJson.registration(...)` is called as today, so `credProps`, `authenticatorData`, `publicKey`, `publicKeyAlgorithm` and `transports` do not change (R2.8, R2.9). Its `finally { if (!ok) deleteKey }` continues to own the invariant "no usable credential without both a Keystore key and a row" (R5.6). Every new path either returns normally from `generateCredentialKey` or deletes the key before throwing (§5.3). After generation, the attestation steps cannot throw (`check` never throws, and the `when` is total), so they add no new path that skips the deletion.

**StrongBox use-time recovery is unchanged:** a key generated with a challenge that fails `initSignature`, signing or the self-test is a use-time failure of the key itself. It sets `strongbox_disabled` and gives `StrongBoxRetry` exactly as in Goal 1 (R5.5 applies only to attestation failures). On the retry, the key goes to the TEE with the challenge.

## 9. AAGUID, privacy and existing credentials

### 9.1 Decision: keep KeltKey's fixed AAGUID (R4)

`android-key` registrations carry `a3b129e7-c506-4636-93af-f263c305f1dd` in `authData` and in the `aaguid` column, exactly like `none` registrations. No code changes are needed.

All zeros was rejected:
- WebAuthn `android-key` verification (§8.4) does not check the AAGUID.
- There is no FIDO MDS entry for KeltKey, so an RP that looks up the AAGUID in MDS finds nothing either way. A zero AAGUID does not help such an RP.
- RPs and passkey managers name passkeys through the community AAGUID list. A zero AAGUID would make attested KeltKey passkeys appear nameless, and they would look different from the user's `none` KeltKey passkeys for no gain.
- The AAGUID reveals nothing beyond "KeltKey", which the chain's `attestationApplicationId` reveals anyway. It is the same for every KeltKey user, so it adds nothing to the per-device linkability of RKP chains (§9.2), and a zero AAGUID would not reduce it.

The rule "stored `aaguid` equals the `authData` AAGUID" holds because both come from `WebAuthn.AAGUID` (R4.2).

### 9.2 Privacy (R3)

- **No device ID attestation (R3.1).** `HardwareKeyStore.generate` is the only code that builds a `KeyGenParameterSpec`. Its only attestation call is `setAttestationChallenge`. KeltKey never calls `setDevicePropertiesAttestationIncluded`, `setUniqueIdIncluded`, `setAttestKeyAlias` or any `ATTESTATION_ID_*` / `AttestationUtils` API. Code review and `grep` enforce this (acceptance criterion 4, §12.2). Step 7 of §6.2 enforces it at runtime as defence in depth.
- **No transmission, logging or storage (R3.2, R3.3).** The chain exists only in `GeneratedKey.attestation`, `PreparedRegistration.x5c` and the attestation object of the one response. Only reason names, the format and the chain length are logged. `CredentialEntity` and the schema are unchanged. Keystore keeps the leaf certificate as part of the key entry. KeltKey does not control that, and it is deleted with the key.
- **What the chain still reveals (R3.4).** An RP that asks for attestation receives:
  - the attestation key's issuer chain. With factory-provisioned keys it identifies a batch of at least 100,000 devices. With Remote Key Provisioning (RKP), the default on devices that launched with Android 13 or later, such as the Pixel 7, the attestation key is **unique to this phone** and is rotated every few days to weeks. Until it rotates, RPs that ask for attestation can tell that several passkeys come from the same phone, even across sites (the certificate above KeltKey's leaf, `x5c[1]`, is the same). **UNVERIFIED:** the rotation period on the Pixel 7, and whether its StrongBox attestation key is also RKP (§5.1); device check 16 records whether `x5c[1]` repeats;
  - the security level (StrongBox or TEE);
  - the OS version and the OS, vendor and boot patch levels;
  - the verified-boot state and the device-locked flag (root of trust);
  - the attesting app: package `net.keltsch.keltkey` or `net.keltsch.keltkey.dev`, its `versionCode`, and its signing-certificate digest.

  RPs that ask for `none` (or ask for nothing) receive none of this, and their keys carry no challenge. The RKP linkability is accepted rather than mitigated: the only mitigations would be refusing attestation (the rejected `indirect → none` / user-setting options of §4.1 and §4.2) or an attestation-key rotation that KeltKey cannot control. It is documented for the user in the README (§13).

### 9.3 Decision: no handling for existing credentials (R7)

Credentials created before Goal 2 need no migration, flag or re-attestation:
- Attestation only exists at registration time.
- Sign-in uses `initSignature(row.keystoreAlias)` and never reads a certificate chain.
- Listing and deletion use only row data, `containsAlias` and `deleteEntry`.
- No row field depends on attestation, and keys without a challenge are exactly what Goal 1 produced.

The Room database stays at `version = 1`, with only `1.json` (R7.2). README check 19 confirms this on the device.

## 10. Invariants and their owners

| Invariant | Owner | Why there |
|---|---|---|
| No device-ID or unique-ID attestation | `HardwareKeyStore.generate` (the only spec builder); `AndroidKeyAttestation.check` step 7 as defence in depth | Only place that builds key specs |
| Attestation never weakens the key (same spec + challenge; StrongBox kept when it works) | `runKeyGenerationAttempts` (level order, unit-tested) + `HardwareKeyStore.generate` / `enforceHardware` (spec and hardware check) (§5.3) | The order is pure logic and testable; the spec and the hardware check need Keystore (G1 §10) |
| `android-key` is returned only for a chain that passed `check` | `Authenticator.generateRegistrationKey` (only producer of `x5c`) | Has `cose`, `clientDataHash` and the chain together |
| Challenge = signed hash = returned hash | `VerifiedClient.clientDataHash`, a single value used everywhere | Already settled by `CallerVerifier` (§3) |
| Attestation failure never fails registration and never disables StrongBox | `HardwareKeyStore` (catches) + `Authenticator` (fallback) | StrongBox flag stays owned by the use-time paths |
| No usable credential without key + row | `Authenticator` (unchanged `finally` blocks) | G1 §12.2 step 8 |

## 11. Error handling and logging

| Operation | Failure | Recoverable? | Result for the caller | Log |
|---|---|---|---|---|
| Parse `attestation` | any value | — (cannot fail) | `NONE` for anything unrecognised | none |
| Generate with challenge (per level) | any `Exception` | yes | Same level retried without challenge → `none` | WARN `HardwareKeyStore: attested key generation failed in <level> (<class>, code=<n>)…` with the stack trace; then WARN `Authenticator: android-key unavailable (GENERATION_FAILED)…` |
| Generate without challenge | as Goal 1 | as Goal 1 | StrongBox level failure → TEE; other StrongBox exception → propagates unchanged (now after `delete`, §5.3); TEE failure → `KeyGenerationFailed` → `CreateCredentialUnknownException` | as Goal 1 (WARN / ERROR) |
| `enforceHardware`, `publicKey` | as Goal 1 | no | `SoftwareKeyRefused` / `KeyGenerationFailed` (key deleted) | ERROR (as Goal 1) |
| `getCertificateChain` | throws, null, empty, non-X.509 | yes | `none`, key kept (§5.4) | WARN `… (CHAIN_UNAVAILABLE)…` |
| `AndroidKeyAttestation.check` | any reason of §6.2 | yes | `none`, key kept | WARN `… (<REASON>)…` |
| `initSignature` / sign / self-test of an attested key | as Goal 1 | as Goal 1 | StrongBox recovery / `KeyGenerationFailed` | as Goal 1 |
| `AndroidKey` constructor `require` | empty sig or x5c | not reachable (`check` ensures size ≥ 2, `sign()` output is non-empty) | would surface as `Internal`; the key is deleted by `finally` | ERROR (existing activity path) |
| Build / return response | as Goal 1 | as Goal 1 | as Goal 1 | as Goal 1 |

No new `AuthenticatorException.Reason`, no new user-facing text, no change to `ProviderErrors`. Logs never contain certificate bytes, the challenge, the key description or exception messages built from them. Keystore exception messages contain none of these.

## 12. Testability

### 12.1 JVM unit tests (JUnit 4, `app/src/test/java/net/keltsch/keltkey/webauthn/` and `…/keystore/`)

| Test class | Cases |
|---|---|
| `AttestationObjectTest` (extended) | **Byte-exact vector** (acceptance criterion 1): `authData` = 37 bytes `00..24`, `sig` = `010203`, `x5c` = [`AA`, `BBCC`, `DDEEFF`] → `a3 63666d74 6b616e64726f69642d6b6579 6761747453746d74 a3 63616c67 26 63736967 43010203 63783563 83 41aa 42bbcc 43ddeeff 686175746844617461 5825 <authData>`. **Realistic heads:** a 71-byte sig is encoded as `5847`, a 700-byte certificate as `5902bc`. **x5c order is preserved:** [C3, C1, C2] is encoded in that order. **attStmt on its own:** `Cbor.encode(statement.toCbor())` starts with `a3 63616c67 26 63736967`. **Constructor:** an empty `sig`, an empty `x5c` and an empty certificate each throw `IllegalArgumentException`. The three existing `none` tests stay unchanged. |
| `KeyDescriptionTest` (new) | Hand-built DER: `30 L 02 01 64 0a 01 02 02 01 64 0a 01 02 04 20 <32 B> 04 00 30 00 30 00` parses to version 100, levels 2/2, the challenge and an empty uniqueId. `parseExtension` with the `04 L` wrapper. Version 400 (`02 02 01 90`). Version 200 with a leading zero (`02 02 00 c8`) → 200. Long-form lengths `30 81 xx …` and `30 82 00 xx …` parse; `30 84 …` (4 length bytes) returns null. Extra trailing sequence elements are ignored. Each of these returns **null**: truncated input, wrong outer tag, wrong field tag (e.g. INTEGER where ENUMERATED is expected), indefinite length `0x80`, a length past the end, bytes after the outer SEQUENCE, a 129-byte challenge, an ENUMERATED with 2 content bytes, an INTEGER with 0 or 9 content bytes. |
| `AndroidKeyAttestationTest` (new) | **Fixture:** a self-signed EC P-256 leaf with the key-description extension, and a second, unrelated certificate as the "root". Both are stored as hex constants. The KDoc gives the `keytool` commands that generate them: `keytool -genkeypair -keyalg EC -groupname secp256r1 -ext "1.3.6.1.4.1.11129.2.1.17=<hex KeyDescription>" …` and `-exportcert`. Keytool takes the extension value as hex without the OCTET STRING wrapper. The challenge in the fixture is `00..1f`. **Cases:** `Ok` with the COSE key from the leaf's own public key, where `x5c` equals the two `encoded` arrays in order. A chain of 1 → `CHAIN_TOO_SHORT`. A COSE key from a fresh JCA key → `PUBLIC_KEY_MISMATCH`. The "root" certificate as the leaf (no extension) → `KEY_DESCRIPTION_MISSING`. A wrong `clientDataHash` → `CHALLENGE_MISMATCH`. More fixture variants, each with one changed field: software level → `SOFTWARE_ATTESTATION`; non-empty uniqueId → `UNIQUE_ID_PRESENT`; malformed key description → `KEY_DESCRIPTION_INVALID`. |
| `json/CreationOptionsTest` (extended) | `attestation` absent, `null`, `"none"`, `"foo"`, `"Direct"` and `1` give `NONE` and `requestsAttestation == false`. `"indirect"`, `"direct"` and `"enterprise"` give `INDIRECT`/`DIRECT`/`ENTERPRISE` with `requestsAttestation == true`. There is also a direct test of `requestsAttestation` over all four enum values (acceptance criterion 3). |

| `keystore/KeyGenerationAttemptsTest` (new, `app/src/test/java/net/keltsch/keltkey/keystore/`) | A fake `attempt` scripted by a map `(strongBox, challenge != null) → throw or succeed` records every call; `delete` counts calls; a recording `KeyGenerationEvents`; `isStrongBoxLevelFailure = { it is IllegalStateException }` (a stand-in for `ProviderException`, so no `android.*` class is needed). Cases (acceptance criterion 9): **(a)** challenge null, StrongBox OK → attempts `[(SB,null)]`, `strongBox=true, attested=false`, 0 deletes. **(b)** challenge set, StrongBox attested OK → `[(SB,ch)]`, `strongBox=true, attested=true`. **(c)** StrongBox attested fails, StrongBox plain OK → `[(SB,ch),(SB,null)]`, `strongBox=true, attested=false`, 1 delete, 1 `attestedAttemptFailed(true)`, no `strongBoxFallback` (the key stays in StrongBox, R5.2). **(d)** StrongBox attested fails, StrongBox plain fails with a level failure, TEE attested OK → `[(SB,ch),(SB,null),(TEE,ch)]`, `strongBox=false, attested=true`, 2 deletes. **(e)** all four fail (TEE failure is any exception) → `AuthenticatorException` with `Reason.KeyGenerationFailed` whose cause is the TEE exception, 4 attempts, 4 deletes, 1 `teeFailed`. **(f)** `wantStrongBox=false`, challenge set → only `(TEE,ch)` (and `(TEE,null)` if it fails). **(g)** a non-level exception (e.g. `IllegalArgumentException`) from StrongBox plain propagates as the same instance, after 1 delete; no TEE attempt. **(h)** challenge null: every scripted outcome produces the Goal 1 sequence `[(SB,null)]` / `[(SB,null),(TEE,null)]`, never an attempt with a challenge (R1.2). **(i)** the challenge passed to `attempt` is the same array instance as the input (R2.1). |

Round-2 NIT 2: the software-level, uniqueId and challenge variants of `AndroidKeyAttestationTest` call `checkDescription` with hand-built `KeyDescription` values (`attestationSecurityLevel = 0`, `keyMintSecurityLevel = 0`, levels 1/2 and 2/1, non-empty uniqueId) instead of extra certificate fixtures; the chain-level cases use the keytool fixtures `LEAF`, `LEAF_MALFORMED` and `ROOT`.

**Not unit-testable** (`android.*` Keystore, no Robolectric, G1 §15 #8): the glue in `HardwareKeyStore` (the real `generate`, the exception classifier, the chain read) and the wiring in `Authenticator`. These are small and covered by design review and the device checks:
- the attempt order itself is tested by `KeyGenerationAttemptsTest`;
- the attestation steps in `Authenticator` are a total `when` over values that tested pure code produces;
- every fallback reason except `GENERATION_FAILED` and `CHAIN_UNAVAILABLE` is covered by `AndroidKeyAttestationTest`; those two are produced by one `if` each in `HardwareKeyStore`.

`KeyGenerationAttempts.kt` must not import `android.*`: on the JVM the Android stub jar would make such a call throw "Method … not mocked", so the test also catches a violation. A Robolectric or instrumented test would not exercise real KeyMint attestation anyway.

### 12.2 Build and static checks

- Run `./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug` (R8.4). The SDK setup is as in G1a §8.2.
- `git diff --exit-code app/schemas`, and `versionCode = 2` unchanged.
- `grep -rnE "setDevicePropertiesAttestationIncluded|setUniqueIdIncluded|ATTESTATION_ID_|AttestationUtils|setAttestKeyAlias" app/src` returns no results (acceptance criterion 4).
- `grep -rn "EXTENSION POINT (android-key)" app/src`, `grep -rnE "Goal 2|Goal 1 always" app/src` and `grep -rnE "Goal [0-9]" app/src/main` (round-2 NIT 1) return no results (R8.6, §3).
- `grep -n "^import android\|^import net.keltsch.keltkey.R" app/src/main/java/net/keltsch/keltkey/keystore/KeyGenerationAttempts.kt` returns no results.

## 13. README, ROADMAP, versionCode

The README *Security model and limitations* bullet "Attestation format is `none`. `android-key` attestation is the next goal." is replaced with:
- "Attestation: `none` by default. When a site asks for attestation (`indirect`, `direct` or `enterprise`), KeltKey answers with `android-key`: the Android Keystore certificate chain proves that the key was made in, and cannot leave, the phone's StrongBox or TEE. It does not prove that KeltKey is a FIDO-certified authenticator. If the phone cannot attest the key, KeltKey answers `none` and the registration still works."
- A privacy bullet listing what the chain reveals and that `none` reveals nothing, as in §9.2. It states that no device identifiers (serial, IMEI, model ID attestation) are ever included. The issuer-chain part uses this wording: "With factory-provisioned attestation keys the chain identifies a batch of at least 100,000 devices. With Remote Key Provisioning (RKP), the default on phones that launched with Android 13 or later such as the Pixel 7, the attestation key is unique to your phone and is rotated every few days to weeks. Until it rotates, sites that ask for attestation can tell that several passkeys come from the same phone, even across sites."

New entries under *Maintainer-verified checks*, all marked `⬜ … *Not run yet.*`:
- 16: On webauthn.io in Chrome with attestation **direct**: `fmt` is `android-key`, webauthn.io verifies the registration, and `credProps` still shows "device-bound passkey". Record the security level in the KeltKey list, the `attestationSecurityLevel` from webauthn.io's attestation details if shown, and the `requested=` and `x5c=` values from `adb logcat -s KeltKey`. (Acceptance criteria 5 and 8, R6.3.) Sub-steps:
  - If the result is `none`, record the WARN reason. If logcat shows `requested=NONE`, the browser rewrote the preference (requirements assumption 1), and KeltKey behaved correctly.
  - **Linkability (R3.4):** register twice with `direct` (two usernames) and record whether `x5c[1]` is byte-identical in both, from the raw registration response that webauthn.io shows or from another RP that displays the chain. KeltKey never logs certificates (R3.2), so this comes from the RP side.
  - **Latency and network (requirements assumption 3):** note the time from tapping KeltKey to the biometric prompt for `direct` vs `none`. Repeat `direct` once in airplane mode and record the format and any WARN.
  - **RP-side rejection:** if webauthn.io rejects the registration, record its error text and the subject and issuer of the last `x5c` certificate (`openssl x509 -inform DER -noout -subject -issuer`), then retry with another RP that shows attestation details. This separates a missing root in the RP's trust store from a KeltKey bug.
- 17: With attestation **none**: `fmt` is `none`, and logcat shows `attestation=none` with no WARN line. (Acceptance criterion 6.)
- 18: For the check-16 registration, the leaf certificate key equals the credential key and `attestationChallenge` equals `clientDataHash`. A successful webauthn.io verification implies both, because both are mandatory steps of WebAuthn §8.4. Optionally confirm with a certificate decoder. (Acceptance criterion 7.)
- 19: A passkey created before goal 2 still signs in. (Acceptance criterion 10.)

The README's *Last run* sentence is not changed until the maintainer runs the checks. **ROADMAP item 2 is marked implemented** by this change, with a note that the Pixel 7 device test is still pending (R8.7, as for goal 1a). The maintainer records the results of checks 16–19 in [device-test.md](device-test.md), written in the style of the Goal 1a file. **`versionCode` stays 2** (R8.8, convention of G1a §7).

## 14. Deviations and backlog

- **Deviation from the research report (Q8):** it suggested `android-key` for `direct`/`enterprise`. This design also includes `indirect` (§4.1), as R1.1 recommends.
- **Deviation from the G1 §11 sketch:** `certificateChain(alias): List<ByteArray>` is not added as a separate public function. Instead, the chain is returned with the key as `KeyAttestation.Chain(List<X509Certificate>)`. That way the chain is read once, right after the attested generation, and the check can use the parsed certificates.
- **Backlog:**
  - a user setting "never send attestation" (§4.2);
  - honouring `attestationFormats` (§4.3);
  - checking the authorization lists in the app;
  - AAGUID in the community list (already backlogged in G1a);
  - a `versionCode` bump as a separate chore PR.

## 15. Responses to design review round 1

Responses to the round-1 design review (CHANGES_REQUESTED: 0 HIGH, 2 MEDIUM, 8 NIT). All findings are addressed. None is backlogged or ignored.

Round 2 ([design-review.md](design-review.md)): APPROVED with 7 NITs, all addressed in the implementation as recorded in [tasks.md](tasks.md).

| # | Severity | Response |
|---|---|---|
| 1 | MEDIUM | **Addressed.** §9.2 now states that RKP attestation keys (the default on the Pixel 7) are unique to the phone until they rotate, so attested registrations can be linked across RPs. The rotation period stays **UNVERIFIED**. The README wording is given in §13. §9.1 notes that the AAGUID adds nothing to this. Check 16 gains the `x5c[1]` comparison, taken from the RP side because KeltKey never logs certificates (R3.2). |
| 2 | MEDIUM | **Addressed.** The loop is now the pure-Kotlin `runKeyGenerationAttempts` in `keystore/KeyGenerationAttempts.kt` (§5.3), with injected attempt, delete, classifier and a `KeyGenerationEvents` logging interface. `KeyGenerationAttemptsTest` covers the review's cases (a)–(h) plus (i), challenge identity (§12.1). Two changes from the sketch: the function throws the existing `AuthenticatorException(KeyGenerationFailed)` instead of a new `KeyGenerationExhausted` (it is pure Kotlin, and a wrapper would only be translated back), and the three log callbacks are one interface instead of lambdas. A non-level StrongBox exception now calls `delete` before it propagates (R5.6). The attempt sequence itself is unchanged from Goal 1. |
| 3 | NIT | **Addressed.** §6.1 is reworded: the check is expected never to fail on AndroidKeyStore, and it is kept for R2.6 and vendor quirks. |
| 4 | NIT | **Addressed.** §6.2 has a shared INTEGER rule (1–8 content bytes, unsigned big-endian, leading `00` allowed). The `02 02 00 c8` → 200 test is added, plus 0- and 9-byte rejections. |
| 5 | NIT | **Addressed.** The `KeyDescriptionTest` cases are now `30 81 xx` and `30 82 00 xx` parse, and `30 84` returns null. |
| 6 | NIT | **Addressed.** §3 lists every stale Goal 1 comment with its replacement text. §12.2 adds the `grep -rnE "Goal 2\|Goal 1 always"` check. |
| 7 | NIT | **Addressed.** The §5.3 `logEvents` uses `Log.w(TAG, …, e)`, which matches §11. |
| 8 | NIT | **Addressed.** The registration INFO line adds `requested=` (§8), and check 16 explains how to read it. |
| 9 | NIT | **Addressed.** Check 16 now compares `direct` and `none` latency and repeats `direct` once in airplane mode. |
| 10 | NIT | **Addressed.** Check 16 now records the RP's error text and the subject and issuer of the root certificate, then retries with another RP. |
