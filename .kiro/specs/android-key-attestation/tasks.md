# Implementation Plan: KeltKey Goal 2 — `android-key` attestation

Related: [requirements](requirements.md) ("R*n*") · [design](design.md) · [design review](design-review.md) (round 2, APPROVED, 7 NITs). "§N" means a section of design.md; follow it literally. Where this plan adopts a round-2 NIT, it says so ("NIT *n*") and the NIT wins over the §-text.

**Conventions**
- `$WT` = the repo root `/projects/sandbox/keltkey` (no separate worktree; branch `feat/roadmap-2-android-key-attestation`, already checked out). Use absolute paths.
- Every git command is `git -C /projects/sandbox/keltkey …`. Commit locally after each task that names a commit; never push. Stage files by name. Never commit `local.properties`, the SDK, keystores (`*.jks`, `*.p12`) or `.agents/`.
- Baseline gate (from task 2 on): `cd $WT && ./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug`, then `git -C $WT diff --exit-code app/schemas`. Lint runs with the AGP defaults (`abortOnError = true`, no baseline). The `org.json` `GradleDependency` "newer version" warning is expected; keep the pinned version.
- Package paths: main code under `$WT/app/src/main/java/net/keltsch/keltkey/`, tests under `$WT/app/src/test/java/net/keltsch/keltkey/` (JUnit 4, hex helpers `hex()`/`ByteArray.hex()` in `webauthn/TestHex.kt`, `internal` — usable from `webauthn` test package only; the `keystore` test needs none).
- Out of bounds (§3 "Not changed"): `SecurityLevel.kt`, `Cbor.kt`, `CoseKey.kt`, `AuthenticatorData.kt`, `ClientDataJson.kt`, `WebAuthn.kt`, `ResponseJson.kt`, `AuthenticatorException.kt`, `ProviderErrors.kt`, `CallerVerifier.kt`, `CreatePasskeyActivity.kt`, `GetPasskeyActivity.kt`, `KeltKeyCredentialProviderService.kt`, everything in `data/`, `app/schemas/…/1.json`, the UI, `app/build.gradle.kts`. No new dependencies. `versionCode` stays `2`.
- `webauthn/` and `keystore/KeyGenerationAttempts.kt` must not import `android.*` (or `net.keltsch.keltkey.R`).
- No device is available. The on-device checks (§13, README 16–19) are maintainer-verified and are never claimed as tested.

## Tasks

- [x] 1. Commit the spec and set up the Android SDK (outside the repo)
  - `git -C $WT add .kiro/specs/android-key-attestation/requirements.md .kiro/specs/android-key-attestation/design.md .kiro/specs/android-key-attestation/design-review.md .kiro/specs/android-key-attestation/design-review.json .kiro/specs/android-key-attestation/tasks.md`; commit `docs: add goal 2 spec (android-key attestation)`.
  - SDK (not present yet): unzip `https://dl.google.com/android/repository/commandlinetools-linux-16111833_latest.zip` so `/projects/android-sdk/cmdline-tools/latest/bin/sdkmanager` exists; `yes | sdkmanager --sdk_root=/projects/android-sdk --licenses`; `sdkmanager --sdk_root=/projects/android-sdk "platforms;android-37.0" "build-tools;37.0.0" "platform-tools"`. Write `$WT/local.properties` with `sdk.dir=/projects/android-sdk` (gitignored).
  - Verify: the baseline gate passes on the unchanged code (green baseline, the 9 existing test classes pass); `git -C $WT status --porcelain` lists neither `local.properties` nor `.agents/`.

- [x] 2. Format decision `requestsAttestation` plus tests (§4; R1, acceptance criterion 3)
  - `webauthn/json/CreationOptions.kt`: replace the enum with the §4.1 code (`NONE, INDIRECT, DIRECT, ENTERPRISE;` + `val requestsAttestation: Boolean get() = this != NONE` with its KDoc; enum KDoc "Attestation conveyance preference requested by the RP."). Replace the `requestedAttestation` KDoc with "The RP's attestation conveyance preference; [AttestationPreference.requestsAttestation] decides whether android-key is attempted." `parse` stays byte-for-byte as is.
  - `webauthn/json/CreationOptionsTest.kt`: add a helper that builds `base` + `"attestation":<raw JSON>` (or no member). Cases: absent, `null`, `"none"`, `"foo"`, `"Direct"`, `1` → `NONE` and `requestsAttestation == false`; `"indirect"`, `"direct"`, `"enterprise"` → `INDIRECT`/`DIRECT`/`ENTERPRISE` with `requestsAttestation == true`; a direct test over `AttestationPreference.entries` (only `NONE` is false). Existing tests unchanged.
  - Verify: baseline gate passes; `app/build/reports/tests/testDebugUnitTest/` shows `CreationOptionsTest` with the new tests and 0 failures.
  - Commit: `feat: decide android-key from the attestation conveyance preference`.
  - _Requirements: 1.1–1.3, 8.2_

- [x] 3. `AttestationStatement.AndroidKey` and its CBOR tests (§7; R2.3–R2.5, acceptance criteria 1–2)
  - `webauthn/AttestationObject.kt`: add the §7 `class AndroidKey(sig, x5c)` nested in `AttestationStatement` next to `None` (plain class, `init` `require`s, `fmt = "android-key"`, `toCbor()` map `alg`→`CborValue.int(WebAuthn.COSE_ALG_ES256.toLong())`, `sig`→`ByteString`, `x5c`→`CborArray` of `ByteString`). Delete the `EXTENSION POINT (android-key)` comment. NIT 1: `None` KDoc → "`none` attestation: empty statement. Used when the RP did not ask for attestation or android-key is unavailable." `AttestationObject.build` unchanged (Cbor sorts keys canonically).
  - `webauthn/AttestationObjectTest.kt`: keep the three `none` tests unchanged; add the §12.1 cases: byte-exact vector (authData `00..24`, sig `010203`, x5c [`aa`, `bbcc`, `ddeeff`] → `a3 63666d74 6b616e64726f69642d6b6579 6761747453746d74 a3 63616c67 26 63736967 43010203 63783563 83 41aa 42bbcc 43ddeeff 686175746844617461 5825 <authData>`); 71-byte sig encoded with head `5847`, 700-byte cert with head `5902bc`; x5c order [C3, C1, C2] preserved; `Cbor.encode(statement.toCbor())` starts with `a363616c672663736967`; empty sig, empty x5c list, and an empty certificate each throw `IllegalArgumentException`.
  - Verify: baseline gate passes; `AttestationObjectTest` 0 failures, the three old tests still present and green.
  - Commit: `feat: add the android-key attestation statement`.
  - _Requirements: 2.3–2.5, 8.1, 8.3_

- [x] 4. Chain check `AndroidKeyAttestation` with DER key-description parser plus tests (§6; R2.6, R3.1)
  - New `webauthn/AndroidKeyAttestation.kt` (JDK only): `AttestationFallback` enum (exactly the 11 values of §6.2), `class KeyDescription` with `OID`, `parseExtension`, `parse` (private DER reader: tags 0x30/0x02/0x0A/0x04, short and long form up to 3 length bytes, all §6.2 rejections; INTEGER 1–8 content bytes unsigned big-endian, leading `00` allowed; ENUMERATED exactly 1 byte; challenge 0–128 bytes; trailing sequence elements skipped; bytes after the outer SEQUENCE rejected), `sealed interface AndroidKeyCheck { Ok(x5c); Failed(reason) }`, `object AndroidKeyAttestation { fun check(chain, cosePublicKey, clientDataHash) }` implementing steps 1–8 in order.
    - **Decision (NIT 2):** steps 5–7 live in `internal fun checkDescription(kd: KeyDescription, clientDataHash: ByteArray): AttestationFallback?` (null = ok), called by `check`. This lets the tests cover each security-level field and `uniqueId` with hand-built `KeyDescription` values instead of extra certificate fixtures.
    - **Decision (NIT 3):** step 8 catches `CertificateEncodingException` → `CERT_ENCODING_FAILED`; the whole `check` body is wrapped in `catch (e: Exception)` → `CHECK_ERROR` (not only `RuntimeException`), so `check` never throws.
  - New `webauthn/KeyDescriptionTest.kt`: every §12.1 `KeyDescriptionTest` case (valid vector `30 34 020164 0a0102 020164 0a0102 0420<32 B> 0400 3000 3000`, `parseExtension` with `04 36` wrapper, version 400, `02 02 00 c8` → 200, `30 81 xx`/`30 82 00 xx` parse, `30 84` null, trailing elements ignored, and all listed null cases incl. 0- and 9-byte INTEGERs).
  - New `webauthn/AndroidKeyAttestationTest.kt`: fixtures as hex constants, generated once with the JDK `keytool` **in `/tmp`** (never in the repo), commands recorded in the class KDoc:
    `keytool -genkeypair -keystore /tmp/kk.p12 -storetype PKCS12 -storepass changeit -alias leaf -keyalg EC -groupname secp256r1 -dname CN=leaf -validity 36500 -ext "1.3.6.1.4.1.11129.2.1.17=<KeyDescription hex>"`, then `keytool -exportcert -keystore /tmp/kk.p12 -storepass changeit -alias leaf | od -An -tx1 | tr -d ' \n'` (no `xxd` on this machine). Fixtures: `LEAF` (valid description, challenge `00..1f`, levels 2/2, empty uniqueId), `LEAF_MALFORMED` (extension `3003020164`), `ROOT` (`-alias root -dname CN=root`, no extension). Parse with `CertificateFactory.getInstance("X.509")`. Delete `/tmp/kk.p12` afterwards.
    Cases: `Ok` for [LEAF, ROOT] with `CoseKey.ec2P256(leaf.publicKey as ECPublicKey)`, `x5c` equal to both `encoded` arrays in order; [LEAF] → `CHAIN_TOO_SHORT`; fresh JCA P-256 COSE key → `PUBLIC_KEY_MISMATCH`; [ROOT, LEAF] with ROOT's own COSE key (so step 2 passes) → `KEY_DESCRIPTION_MISSING`; [LEAF_MALFORMED, ROOT] with its own key → `KEY_DESCRIPTION_INVALID`; wrong `clientDataHash` → `CHALLENGE_MISMATCH`. `checkDescription`: attestationSecurityLevel 0 → `SOFTWARE_ATTESTATION`; keyMintSecurityLevel 0 → `SOFTWARE_ATTESTATION`; levels 1/2 and 2/1 → null; non-empty uniqueId → `UNIQUE_ID_PRESENT`; wrong challenge → `CHALLENGE_MISMATCH`.
  - Verify: baseline gate passes; `KeyDescriptionTest` and `AndroidKeyAttestationTest` listed with 0 failures; `git -C $WT status --porcelain` shows no `.p12`/`.jks`.
  - Commit: `feat: check the Keystore attestation chain before answering android-key`.
  - _Requirements: 2.6, 3.1, 3.2; acceptance criteria 7 (in-app part), 9 (fallback reasons)_

- [x] 5. Pure-Kotlin attempt order `runKeyGenerationAttempts` plus tests (§5.2, §5.3; R5.2, R5.5, R5.6, R1.2)
  - New `keystore/KeyGenerationAttempts.kt`: `internal class AttemptResult`, `internal interface KeyGenerationEvents` and `internal fun runKeyGenerationAttempts(...)` exactly as the §5.3 code block (imports only `net.keltsch.keltkey.authenticator.AuthenticatorException` and its `Reason`).
  - New `keystore/KeyGenerationAttemptsTest.kt` in `$WT/app/src/test/java/net/keltsch/keltkey/keystore/`: scripted fake `attempt` keyed by `(strongBox, challenge != null)` recording calls, counting `delete`, recording `KeyGenerationEvents`, `isStrongBoxLevelFailure = { it is IllegalStateException }`. Cases (a)–(i) of §12.1, each asserting the recorded attempt list, the result (or thrown exception, reason and `cause`), delete count and events; (i) asserts `assertSame` on the challenge array.
  - Verify: baseline gate passes; `KeyGenerationAttemptsTest` with 0 failures; `grep -n "^import android\|^import net.keltsch.keltkey.R" $WT/app/src/main/java/net/keltsch/keltkey/keystore/KeyGenerationAttempts.kt` prints nothing.
  - Commit: `feat: add the key generation attempt order for attestation`.
  - _Requirements: 1.2, 2.1, 5.2, 5.5, 5.6, 6.2; acceptance criterion 9_

- [x] 6. `HardwareKeyStore`: attested generation and chain read (§5.3, §5.4; R2.1, R2.7, R5) — depends on tasks 4 and 5
  - `keystore/HardwareKeyStore.kt`:
    - Add `sealed interface KeyAttestation { object NotRequested; class Chain(val certificates: List<X509Certificate>); class Unavailable(val reason: AttestationFallback) }` and the `attestation: KeyAttestation` last parameter of `GeneratedKey` (§5.3 code).
    - Replace the `wantStrongBox`/`generated` block in `generateCredentialKey` with the §5.3 glue call of `runKeyGenerationAttempts` (`wantStrongBox` computed exactly as today; `isStrongBoxLevelFailure = { it is StrongBoxUnavailableException || it is ProviderException }`). `generate(...)` stays unchanged (it already calls `setAttestationChallenge` when non-null — the only attestation API used).
    - Private `logEvents: KeyGenerationEvents` with the three §5.3 messages (`Log.w(..., e)` for the attested failure incl. `${e.javaClass.simpleName}` and `code=`; the two existing StrongBox WARN texts unchanged, chosen by `e is StrongBoxUnavailableException`; existing TEE `Log.e`).
    - Private `code(e)` (NIT 5): inspect `e`, then `e.cause`, … up to 6 throwables in total; return the `numericErrorCode` of the first `android.security.KeyStoreException` (import it as `android.security.KeyStoreException`; there is no clash, the file imports `java.security.KeyStore` only), else `"-"`.
    - After `enforceHardware`/`publicKey` (unchanged): compute `attestation` — `challenge == null` → `NotRequested`; `!result.attested` → `Unavailable(GENERATION_FAILED)`; else `getCertificateChain(alias)` inside `try`; throws/null/empty/any non-`X509Certificate` → `Unavailable(CHAIN_UNAVAILABLE)` (key kept, no log), otherwise `Chain(list)` leaf first.
    - Rewrite the `generateCredentialKey` KDoc per §3 ("[attestationChallenge] is the clientDataHash when the RP asked for attestation, otherwise null; see design §5.3 for the attempt order."); delete the `EXTENSION POINT (android-key)` comment at the end of the class. `disableStrongBox()` is not called from any new path.
  - `Authenticator.kt` still compiles unchanged (it only reads `GeneratedKey`), so this task builds on its own.
  - Verify: baseline gate passes (lint: no new errors, e.g. no `NewApi` since `minSdk = 34`); `grep -rnE "setDevicePropertiesAttestationIncluded|setUniqueIdIncluded|ATTESTATION_ID_|AttestationUtils|setAttestKeyAlias" $WT/app/src` prints nothing.
  - Commit: `feat: generate attested credential keys and read their certificate chain`.
  - _Requirements: 2.1, 2.7, 3.1, 3.3, 5.1–5.6, 6.2_

- [x] 7. `Authenticator`: wire challenge, check, statement and logging (§8; R1.2, R2.1, R2.4, R2.8, R2.9, R5.4) — depends on tasks 2, 3, 4 and 6
  - `authenticator/Authenticator.kt`:
    - `PreparedRegistration` gains `internal val x5c: List<ByteArray>?` (null → `none`), passed in `generateRegistrationKey`.
    - `generateRegistrationKey`: replace the EXTENSION POINT comment and call with `val challenge = if (options.requestedAttestation.requestsAttestation) client.clientDataHash else null` and `keyStore.generateCredentialKey(alias, attestationChallenge = challenge)`. Inside the existing `try`: `val cose = CoseKey.ec2P256(key.publicKey)` used for `AttestedCredentialData`; then the total `when (val att = key.attestation)` of §8 step 4 producing `x5c` and calling a private `fallback(reason, rpId)` that logs `Log.w(TAG, "Authenticator: android-key unavailable ($reason) for ${client.rpId}; answering none")`. `initSignature`, StrongBox recovery, `ok`/`finally` unchanged.
    - `completeRegistration`: comment at line ~153 → "`sig` is also the android-key attStmt "sig"."; replace `selectAttestation(...)` with `val statement = prepared.x5c?.let { AttestationStatement.AndroidKey(sig, it) } ?: AttestationStatement.None`; the INFO log appends `", requested=${prepared.options.requestedAttestation}, attestation=${statement.fmt}"` + (NIT 6) `((statement as? AttestationStatement.AndroidKey)?.let { " (x5c=${it.x5c.size})" } ?: "")`. Row (`aaguid = WebAuthn.AAGUID.toString()`) and `ResponseJson.registration(...)` call (incl. `credPropsRequested`) unchanged.
    - Delete `selectAttestation` with its KDoc and `@Suppress`; remove the now-unused `AttestationPreference` import; add imports `AndroidKeyAttestation`, `AndroidKeyCheck`, `AttestationFallback`, `KeyAttestation`.
  - Verify: baseline gate passes (all unit tests incl. `WebAuthnRoundTripTest` green); `grep -rn "EXTENSION POINT (android-key)" $WT/app/src` and `grep -rnE "Goal [0-9]" $WT/app/src/main` (NIT 1) print nothing.
  - Commit: `feat: answer android-key attestation when the RP asks for it`.
  - _Requirements: 1.2, 2.1, 2.2, 2.4, 2.8, 2.9, 3.2, 4.1, 4.2, 5.4, 8.6; acceptance criteria 8, 9_

- [x] 8. Docs: README, ROADMAP, device-test checklist, spec touch-ups (§13; R3.4, R8.5, R8.7)
  - `README.md`:
    - *Security model and limitations*: replace "Attestation format is `none`. `android-key` attestation is the next goal." with the §13 attestation bullet and the §13 privacy bullet (incl. the given RKP wording and "no device identifiers (serial, IMEI, model ID attestation) are ever included"; `none` reveals nothing).
    - *Maintainer-verified checks*: after 15 add `16.`–`19.` as `⬜ … *Not run yet.*` with the §13 content (16 incl. its four sub-steps as a nested list, 17, 18, 19), linking [goal 2 device test](.kiro/specs/android-key-attestation/device-test.md). Leave the *Last run* sentence unchanged.
    - Line 40 comment → `# runs the JVM unit tests (WebAuthn/CBOR encoding, attestation checks, request/response JSON)`.
  - New `.kiro/specs/android-key-attestation/device-test.md` in the style of `.kiro/specs/device-test-polish/device-test.md`, all items `- [ ]`: header (manual checks for goal 2, [requirements](requirements.md), [design](design.md) §13; Pixel 7, debug build `net.keltsch.keltkey.dev` installed with `adb install -r` over the goal 1a build so existing passkeys are kept; *Not run yet*), then one item per README check 16–19 with the same sub-steps (record security level, `requested=`/`x5c=` from `adb logcat -s KeltKey`, WARN reason if `none`, `x5c[1]` linkability, `direct` vs `none` latency and airplane-mode run, RP-side rejection procedure with `openssl x509 -inform DER -noout -subject -issuer`). Add it to the "Related" lines of requirements.md and design.md.
  - `ROADMAP.md` item 2, in the style of item 3: `2. ✅ **Android key attestation** — support the WebAuthn \`android-key\` attestation format. This comes directly after 1a, before any other goal.` followed by an indented line: `   Implemented: KeltKey answers \`android-key\` when a site asks for attestation (\`indirect\`, \`direct\` or \`enterprise\`) and \`none\` otherwise; if the phone cannot attest the key it falls back to \`none\`. The Pixel 7 device test is still pending (see the [device-test checklist](.kiro/specs/android-key-attestation/device-test.md)).` **Decision:** this follows the task brief, which overrides R8.7 / design §13 "not marked done by this change" (same precedent as goal 1a). Therefore update requirements.md (R8.7 → "THE ROADMAP item 2 SHALL be marked implemented by this change, noting that the Pixel 7 device test is still pending."; *Out of scope*: drop "and marking ROADMAP item 2 done") and design.md (§13 sentence "ROADMAP item 2 is not marked done…" → marked implemented with the pending-device-test note, results recorded in device-test.md; remove `ROADMAP.md` from §3 "Not changed" and add a `ROADMAP.md`, `device-test.md` row to the §3 table).
  - Design-review round-2 NITs in design.md: NIT 4 (§3 precondition → "`KeyGenParameterSpec` copies the challenge in `build()`; nothing writes `clientDataHash` anyway."), NIT 7 (retitle §15 "Responses to design review round 1"; add a one-line note that round 2 approved with 7 NITs, addressed in implementation as recorded in tasks.md). Also align §6.2/§8/§12 with NITs 2, 3, 5, 6 in one sentence each.
  - Verify: Markdown renders (balanced fences, README list numbering 1–19); baseline gate still passes; `grep -n versionCode $WT/app/build.gradle.kts` shows `versionCode = 2`.
  - Commit: `docs: document android-key attestation, add device-test checklist, mark roadmap 2 implemented`.
  - _Requirements: 3.4, 8.5, 8.7, 8.8; acceptance criterion 12_

- [x] 9. Final verification
  - From `./gradlew --no-daemon clean`, run the baseline gate; `app/build/reports/lint-results-debug.txt` has 0 errors.
  - Static checks (§12.2): the attestation-ID grep of task 6, the EXTENSION POINT and `Goal [0-9]` greps of task 7, and the `KeyGenerationAttempts.kt` import grep of task 5 all print nothing; `app/schemas/net.keltsch.keltkey.data.KeltKeyDatabase/` contains only `1.json`, unchanged vs `main`; `KeltKeyDatabase.kt` still `version = 1`; `versionCode = 2`; `git -C $WT diff main --stat` touches only files named in tasks 1–8.
  - Record for the PR body: commands and results, test classes added (`KeyDescriptionTest`, `AndroidKeyAttestationTest`, `KeyGenerationAttemptsTest`) and extended (`AttestationObjectTest`, `CreationOptionsTest`), the adopted NITs, the roadmap-marking decision, and that device checks 16–19 are open in device-test.md.
  - Verify: baseline gate exits 0; `git -C $WT status --porcelain` is clean (ignoring gitignored files).

## Verification record (implementation, iteration 1)

Environment: Android SDK installed outside the repo at `/projects/android-sdk` (cmdline-tools 16111833, `platforms;android-37.0`, `build-tools;37.0.0`, `platform-tools`), `local.properties` with `sdk.dir` (gitignored, not committed), OpenJDK 25.0.2, Gradle 9.8.1 (wrapper). No device or emulator.

- **Task 1 note:** the first baseline run on the unchanged code was cut off by the tool's command time limit before it finished (it got as far as `assembleDebug` and `testDebugUnitTest`). The first complete gate run includes the task 2 and 3 changes: BUILD SUCCESSFUL, the 9 existing test classes green.
- **Gate after every task (2–8):** `./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug` gave BUILD SUCCESSFUL and lint `0 errors, 6 warnings` every time. The warnings are unchanged from main: 1 `NewerVersionAvailable` (org.json, pinned on purpose) and 5 `VectorPath`. `git diff --exit-code app/schemas` was clean each time.
- **Final (task 9):** `./gradlew --no-daemon clean`, then the gate: BUILD SUCCESSFUL in 49 s. `app/build/reports/lint-results-debug.txt`: 0 errors, 6 warnings. 12 test classes, 74 tests, 0 failures, 0 errors:
  - **New:** `KeyGenerationAttemptsTest` 9 (cases a–i), `AndroidKeyAttestationTest` 11, `KeyDescriptionTest` 10.
  - **Extended:** `AttestationObjectTest` 8 (the 3 `none` tests are unchanged, plus 5 android-key tests: the byte-exact vector, length heads `5847`/`5902bc`, x5c order, attStmt prefix `a363616c672663736967`, constructor rejections) and `CreationOptionsTest` 6 (+3).
  - **Unchanged:** `AuthenticatorDataTest` 5, `Base64UrlTest` 4, `CborTest` 8, `ClientDataJsonTest` 4, `CoseKeyTest` 5, `WebAuthnRoundTripTest` 1, `ResponseJsonTest` 3.
- **Static checks** (all print nothing):
  - the device-ID attestation grep (`setDevicePropertiesAttestationIncluded|setUniqueIdIncluded|ATTESTATION_ID_|AttestationUtils|setAttestKeyAlias`);
  - `EXTENSION POINT (android-key)`;
  - `Goal [0-9]` in `app/src/main`;
  - `Goal 2|Goal 1 always`;
  - `^import android|^import net.keltsch.keltkey.R` in `KeyGenerationAttempts.kt`;
  - `^import android` in `webauthn/`.
- **Schema and version:** `app/schemas/net.keltsch.keltkey.data.KeltKeyDatabase/` contains only `1.json`, identical to `main`. `KeltKeyDatabase` is still `version = 1`. `versionCode = 2`.
- **Diff and status:** `git diff main --stat` touches only the files named in tasks 1–8. `git status --porcelain` is clean, with no `local.properties`, `.agents/`, `.p12` or `.jks`.
- **Fixtures:** `AndroidKeyAttestationTest` certificates were generated with `keytool` in `/tmp` (commands in the class KDoc). `/tmp/kk.p12` was deleted. The joined hex constants were checked byte for byte against the exported DER.
- **Adopted round-2 NITs:**
  - 1: `None` KDoc, `Goal [0-9]` grep.
  - 2: `checkDescription`, both security-level fields tested.
  - 3: `catch (e: Exception)` gives `CHECK_ERROR`.
  - 4: §3 wording.
  - 5: `code(e)` inspects `e` plus up to 5 causes.
  - 6: INFO-line `x5c=` suffix via `as? AndroidKey`.
  - 7: §15 retitled, round-2 note.
- **Roadmap decision:** item 2 is marked ✅ "Implemented" with the pending Pixel 7 device test, per the task brief. R8.7 and design §13 were updated to match.
- **Not tested (no device):** README checks 16–19 / [device-test.md](device-test.md) are open (⬜). The `HardwareKeyStore` glue and the `Authenticator` wiring are covered by compilation, lint and design review only (design §12.1).
