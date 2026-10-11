# Design review (round 2): Goal 2 — `android-key` attestation

Reviewed: the revised [design.md](design.md) (with §15 responses) against [requirements.md](requirements.md) and the source at `aab458a`: `Authenticator.kt`, `HardwareKeyStore.kt`, `AttestationObject.kt`, `Cbor.kt`, `CoseKey.kt`, `CreationOptions.kt`, `AuthenticatorException.kt`, `CallerVerifier.kt`, `VerifiedClient.kt`, `CreatePasskeyActivity.kt`, `AttestationObjectTest.kt`, `app/build.gradle.kts`, `README.md`.

**Verdict: APPROVED** (0 HIGH, 0 MEDIUM, 7 NIT)

All ten round-1 findings are resolved in the text. The two MEDIUMs are fixed properly: the RKP linkability wording is in §9.2 and §13, and the attempt loop is now the pure-Kotlin `runKeyGenerationAttempts` with test cases (a)–(i). Every focus point in the step brief has an explicit, justified answer that matches the code:

| Focus point | Where | Status |
|---|---|---|
| `clientDataHash` known before key generation | §3 precondition, §8 step 1 | Verified in `CreatePasskeyActivity.register` / `CallerVerifier` |
| `setAttestationChallenge(clientDataHash)` binds the right bytes | §3, §8, §10 | Verified: one `val`, same reference used for challenge, signature and check |
| attStmt CBOR shape and canonical order | §7, §12.1 vector | Verified byte by byte against `Cbor.kt` |
| Leaf public key == credential public key | §6.1, §6.2 step 2 | Specified; compares `CoseKey.ec2P256(leaf)` with the exact `authData` COSE bytes |
| Fallback to `none` | §5.3, §5.4, §8, §11 | Fully specified: every path, reason enum, log line, key kept/deleted |
| No device-ID / property attestation | §9.2, §12.2 grep, §6.2 step 7 | Specified, enforced statically and at runtime |
| AAGUID decision | §9.1 | Made and justified (fixed KeltKey AAGUID) |
| Pre-existing keys | §9.3 | Made and justified (no handling, schema v1) |
| StrongBox/TEE quirks | §5.1, §5.2, §6.2 step 6 | Order (a) chosen; catch-all on attested attempts; TEE attestation of a StrongBox key accepted |

The NITs below are small precision fixes. They don't block.

## Findings

### 1. NIT: One stale Goal 1 comment is missed, and the grep doesn't catch it (§3, §12.2, R8.6)

`AttestationObject.kt:8` reads "`none` attestation: empty statement. The only format in Goal 1." §3 lists every other stale comment but not this one. The §12.2 check `grep -rnE "Goal 2|Goal 1 always"` doesn't match it.

**Fix:** Add to the §3 list: "`AttestationStatement.None` KDoc (`AttestationObject.kt` ~8) → "`none` attestation: empty statement. Used when the RP did not ask for attestation, or when android-key fell back."" Widen the check to `grep -rnE "Goal [0-9]" app/src/main` returning nothing.

### 2. NIT: The software-level test doesn't pin down that both fields are checked (§12.1 `AndroidKeyAttestationTest`, §6.2 step 6)

Step 6 requires **both** `attestationSecurityLevel` and `keyMintSecurityLevel` to be in `{1, 2}`. The test plan has a single "software level → `SOFTWARE_ATTESTATION`" variant, and it doesn't say which field changes. An implementation that checks only one field would pass. A chain that is software-attested in the other field would then reach the RP, and §6.1 exists to prevent exactly that.

**Fix:** Two variants: `attestationSecurityLevel = 0` (keyMint 2) and `keyMintSecurityLevel = 0` (attestation 2). Both must give `SOFTWARE_ATTESTATION`. To avoid two more keytool fixtures, steps 5–7 can be split into `internal fun checkDescription(kd: KeyDescription, clientDataHash: ByteArray): AttestationFallback?` and tested with hand-built `KeyDescription` values. `check` calls it after step 4.

### 3. NIT: `check`'s catch-all is narrower than the "never throws" claim (§6.2, §8)

§6.2 says `check` "catches any other `RuntimeException` … It never throws". §8 relies on "`check` never throws". The only checked exception is mapped explicitly (`CertificateEncodingException`, step 8). Even so, `catch (e: RuntimeException)` leaves the guarantee depending on that list being complete.

**Fix:** "`check` wraps steps 1–8 in `try { … } catch (e: CertificateEncodingException) { Failed(CERT_ENCODING_FAILED) } catch (e: Exception) { Failed(CHECK_ERROR) }`."

### 4. NIT: The `setAttestationChallenge` copy claim is imprecise (§3 precondition)

§3 says "`KeyGenParameterSpec.Builder.setAttestationChallenge` copies the array". In AOSP the Builder stores the reference. The copy happens in the `KeyGenParameterSpec` constructor (`Utils.cloneIfNotNull`) during `build()`. This doesn't affect correctness, because `build()` runs right away and nothing writes to `clientDataHash`. Test (i) also expects the *same instance* to reach `attempt`, which is consistent.

**Fix:** "`KeyGenParameterSpec` copies the challenge in `build()`; in any case nothing writes to `clientDataHash`."

### 5. NIT: `code(e)` doesn't say whether `e` itself counts (§5.3)

"the first `android.security.KeyStoreException` in the cause chain (walk `cause` at most 5 levels deep)". It's unclear whether `e` is inspected, and whether the limit is 5 or 6 throwables.

**Fix:** "`code(e)`: inspect `e`, then `e.cause`, … up to 6 throwables in total. Return the `numericErrorCode` of the first `android.security.KeyStoreException`, or `-`."

### 6. NIT: The INFO-line pseudocode doesn't compile as written (§8)

`(x5c=${prepared.x5c.size})` dereferences a nullable `List<ByteArray>?`. The branch condition is `statement` being `AndroidKey`, not a null check on `x5c`, so there is no smart cast.

**Fix:** Write the suffix as `(statement as? AttestationStatement.AndroidKey)?.let { " (x5c=${it.x5c.size})" } ?: ""`.

### 7. NIT: §15 points at a review that this round replaces (§15)

§15 says "Responses to [design-review.md](design-review.md) (CHANGES_REQUESTED: 0 HIGH, 2 MEDIUM, 8 NIT)". That file now holds this round-2 review, so §15's numbering no longer matches the linked document.

**Fix:** Retitle §15 "Responses to design review round 1", and keep each response's one-line finding title (as now) so it reads without the old file. Optionally add "Round 2: APPROVED with 7 NITs" and their responses.

## Verified assumptions

- **`clientDataHash` is settled before key generation (R2.2).** `CreatePasskeyActivity.register` (lines 67–72) calls `callerVerifier.verify(...)` before `authenticator.prepareRegistration(options, client)`. `CallerVerifier` uses the browser's hash after a 32-byte check (line 68–70), or `ClientDataJson.hash(clientDataJson)` (lines 74, 102). `VerifiedClient.clientDataHash` is a constructor `val`, and nothing in `app/src/main` writes into the array.
- **One value for challenge, signature and check.** `completeRegistration` signs `update(authData); update(client.clientDataHash)` (line 145–146). The design passes the same `client.clientDataHash` as the challenge and to `check`.
- **`generate` already applies the challenge and nothing else** (`attestationChallenge?.let { setAttestationChallenge(it) }`). Every other spec property is unchanged, so R2.7 holds by construction. It is the only `KeyGenParameterSpec` builder in the code.
- **Goal 1's attempt order matches `runKeyGenerationAttempts` with a null challenge.** StrongBox catches `StrongBoxUnavailableException`/`ProviderException` → TEE. The TEE catches `Exception` → `KeyGenerationFailed`. Other StrongBox exceptions propagate. The only difference is the added `delete()`, which the design documents.
- **`AuthenticatorException` has no `android.*` imports**, so `KeyGenerationAttempts.kt` can throw it and stay JVM-testable.
- **`disableStrongBox()` is called only from `Authenticator.strongBoxRecovery`**, which is on the use-time paths only (R5.5).
- **Canonical CBOR.** `Cbor.kt:58` sorts map entries with `compareBytes` on the encoded keys. Hand-checking the §12.1 vector: `63666d74`, `6b616e64726f69642d6b6579`, `6761747453746d74`, `63616c67 26`, `63736967`, `63783563`, `83 41aa 42bbcc 43ddeeff`, `686175746844617461`, `5825` (37 bytes) are all correct, as are `5847` (71) and `5902bc` (700). The orders alg < sig < x5c and fmt < attStmt < authData are correct.
- **`CoseKey.ec2P256(ECPublicKey)`** exists and throws `IllegalArgumentException` for out-of-range coordinates (`unsigned32`), as §6.2 step 2 assumes.
- **An `AndroidKey` constructor failure maps to `Internal`.** `CreatePasskeyActivity` maps any non-`AuthenticatorException` to `Reason.Internal`, and `completeRegistration`'s `finally` deletes the key.
- **The key-deletion invariant.** `generateRegistrationKey` and `completeRegistration` each have a `finally { if (!ok) deleteKey }`. The cancellation handler in `prepareRegistration` deletes `created`.
- **`AttestationObjectTest` has exactly three `none` tests**, as §12.1 says.
- **`CreationOptions.parse`** maps only the exact strings `"indirect"`, `"direct"` and `"enterprise"`. Everything else (absent, `null`, non-string, `"Direct"`) becomes `NONE`.
- **`minSdk = 34` and `versionCode = 2`.** `KeyStoreException.getNumericErrorCode` (API 33) needs no guard.
- **README.** The last maintainer check is 15, so 16–19 are the correct numbers. The line "Attestation format is `none`. `android-key` attestation is the next goal." exists (line 93).
- **AAGUID.** The row and `authData` both use `WebAuthn.AAGUID`/`AAGUID_BYTES` (R4.2).
- **`keytool -ext <OID>=<hex>`** takes the extnValue as hex without the OCTET STRING wrapper, as the §12.1 fixture KDoc says. `X509Certificate.getExtensionValue` returns it wrapped, which matches `parseExtension`.
- **WebAuthn §8.4 verification** requires both the leaf-key match and `attestationChallenge == clientDataHash`. So check 18's "webauthn.io success implies both" holds.

## Unverified / wrong assumptions

- **Imprecise (finding 4):** the Builder doesn't copy the challenge; the spec does, in `build()`. This is harmless.
- **UNVERIFIED, accepted in the design and covered by device checks:** StrongBox P-256 attestation on Titan M2, the StrongBox attestation-key source, how `ERROR_ATTESTATION_KEYS_UNAVAILABLE` is wrapped, whether keystore2 blocks on the network for RKP, StrongBox generation latency, the RKP rotation period, and whether Chrome/GMS pass `attestation` through unchanged. The design doesn't depend on any of them (it catches everything on attested attempts and logs `requested=`).
- **Plausible, not checked against KeyMint source here:** that `ATTESTATION_CHALLENGE` is never stored as a key characteristic (§5.4). This matches the KeyMint `Tag` documentation. Even if it were stored, it wouldn't weaken the key's protection, so the R5.3 justification holds either way.
