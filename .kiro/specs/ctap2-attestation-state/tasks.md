# Implementation Plan: KeltKey Goal 3a — attestation for a computer, and attestation state per passkey

Related: [requirements](requirements.md) ("R*n*", "AC *n*") · [design](design.md) · [device test](device-test.md). "§N" means a section of design.md; follow it literally.

**Authority.** The contract is the task brief **as amended by** [design §0](design.md#0-decision-log-authority), which records the six settled maintainer decisions. Where they conflict, §0 wins. The following are settled and were not reopened during implementation:

- `KeltKeyDatabase` stays at `version = 1`, and `credentials.attestation` is part of the v1 schema. No migration code, no `AutoMigration`, no `2.json`, no `fallbackToDestructiveMigration()`. The build regenerates `1.json` in place, and that modified file is committed.
- Stored tags are `ANDROID_KEY` / `NONE` / `ANDROID_KEY_VIA_CLIENT`; display strings are `android-key` / `none` / `android-key (handed to the browser)`.
- The attestation gate is a caller-supplied `clientDataHash` **alone**. `getOrigin` is logged only, never gating. The format stays `android-key`.
- Option B (narrow): attest when the hash is supplied AND the `attestation` key is ABSENT. The setting gates everything. Option A is follow-up work only.

**Conventions**

- Branch `roadmap-3a-attestation-ctap2`, worktree `/projects/sandbox/keltkey/.worktrees/roadmap-3a`, base `main` at `4770044`. Use absolute paths or `git -C`.
- Commit locally after each task that names a commit; never push. Stage files by name. Never commit `local.properties`, the SDK, keystores, the logo venv or `.agents/`.
- **Gate** (from task 1 on): `./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug`. Lint uses the AGP defaults (`abortOnError`, no baseline). Errors are not allowed; new warnings are recorded.
- Main code under `app/src/main/java/net/keltsch/keltkey/`, tests under `app/src/test/java/net/keltsch/keltkey/` (JUnit 4, org.json on the JVM test classpath).
- The three pure files (`authenticator/AttestationPolicy.kt`, `authenticator/RegistrationDiagnostics.kt`, `data/AttestationTag.kt`) must not import `android.*` or `net.keltsch.keltkey.R`, and must not call `Log`. `data/AppSettings.kt` is the non-pure fourth new file.
- No new dependencies, no Gradle or manifest changes, `versionCode` stays 2. Do not write `Goal N` (capital G plus a digit) in `app/src/main` (goal 2 grep).
- **Not changed:** `GetPasskeyActivity.kt`, `KeltKeyCredentialProviderService.kt`, `ProviderStatusScreen.kt`, `ProviderErrors.kt`, `webauthn/AndroidKeyAttestation.kt`, `AttestationObject.kt`, `ClientDataJson.kt`, `PrivilegedAllowlist.kt`, `CredentialDao.kt` (its `SELECT *` picks up the column), `CredentialRepository.kt`, `CredentialListViewModel.kt`, `app/build.gradle.kts`, the manifest, the backup rules, the launcher icons and `app/src/debug/res/values/strings.xml`.
- No device is available. Device checks 20–27 are maintainer-run and are never claimed as tested.

## Tasks

- [x] 1. **Android SDK and green baseline** (outside the repo, no commit)
  - Install the SDK as goal 2 did: cmdline-tools `16111833`, then `platforms;android-37.0`, `build-tools;37.0.0`, `platform-tools` under `/projects/android-sdk`. Write `local.properties` with `sdk.dir` (gitignored).
  - Verify: the gate passes on unchanged code with 12 test classes and 74 tests green; `./gradlew --no-daemon lint` passes and is recorded as the task 10 baseline; `git diff --exit-code app/schemas` is clean; `git status --porcelain` shows only the untracked spec folder.
  - _Requirements: 5.3_

- [x] 2. **Apply the final design-verification fixes to the spec, write tasks.md, commit the spec**
  - **M1** (unverified caBLE forwarding stated as fact, R3.6): rewrite `attestation_explanation` in §9 to the final string of task 8, and replace the §12 README *Security model* bullet with "KeltKey includes `android-key` in its answer when a WebAuthn client's request carries no attestation preference. This is expected for QR registration but not yet confirmed. KeltKey cannot tell whether the site then receives it."
    - **Superseded after device check 24** (and sharpened after check 25). The hedge quoted here was correct when the task ran, but the device test then confirmed caBLE forwarding, so the shipped README bullet and `attestation_explanation` no longer say "expected … but not yet confirmed". This entry is kept as the record of the task as it was done; see `device-test.md` *Text correction* for the wording that shipped.
    - **Decision:** the explanation keeps "a **browser's** request". The policy attests for WebAuthn-client callers only — an app caller with no preference gets `none` (§5.2 row 2) — so dropping "browser's" would describe KeltKey's behaviour wrongly. R3.6 words it the same way.
  - **M2** (a stale round-7 review in the spec folder): **not applicable any more.** See the deviation note below.
  - **N3** (implicit wiring): record in §2 the type homes (`AttestationPresence` in `CreationOptions.kt`; `CallerRole`, `AttestationDecision` in `AttestationPolicy.kt`; `OriginProbe` in `RegistrationDiagnostics.kt`); in §1 name the three pure files and `AppSettings.kt`; in §3 place `callerIsWebAuthnClient` last in `VerifiedClient` and pass it by name at both construction sites; in §6 recompute `val role = CallerRole.of(prepared.client.callerIsWebAuthnClient)` inside `completeRegistration`.
  - **N4:** §9 setter becomes `if (!prefs.edit().putBoolean(KEY_SEND_ATTESTATION, value).commit()) Log.w(...)`; drop "as `disableStrongBox()` does", whose KTX helper returns `Unit`.
  - **N5:** §7.2 partial-sequence rule names `CreatePasskeyActivity: <Reason>: …` (WARN **or INFO**) instead of "a WARN", and notes that a back-press cancel adds no line. Mirrored in device-test.md.
  - **N6:** requirements *Assumptions* "(design §4.1)" → "(design §3)"; §10 gains "Poor contrast of the dark ribbon edge in the dark theme is accepted for 3a; a dark-mode variant is backlog (§12)", which makes check 27's reference true.
  - **N7:** check 23 expects "`origin=null` (or `origin=threw(<Class>)`; record which. The origin never gates, design §3)".
  - **N8:** the §11 stale-name grep gains `attestation/CTAP2`.
  - **N9:** §7.1 and device-test.md gain "When line 1 shows `rpId=-`, pair it with the next decision line by order"; the requirements *Introduction* sentence about the computer's browser is prefixed with "WebAuthn requires that …".
  - **Spec-gap decisions** recorded in the design: §4 states the parser invariant PRESENT ⇒ literal ≠ null; §7.3 states that `OriginProbe.Present(o)` renders with `JsonInput.clean(o)` and **not** `JSONObject.quote` (Android's `quote` escapes `/`, which would break check 24's expected `origin="https://webauthn.io"`), and that `present()` for a null literal is unreachable but kept so that `line` stays total.
  - **Deviation from the plan (M2).** The plan asked for `design-review.md` and `design-review.json` in the spec folder. HEAD commit `e3db9b2` ("docs: stop persisting agent review artifacts in spec folders") and `.kiro/steering/keltkey-specs.md` now rule that a spec folder holds **only** requirements.md, design.md, tasks.md and device-test.md, that review artifacts belong in gitignored `.agents/`, and that they must not be reintroduced. `.gitignore` also matches `.kiro/specs/*/design-review.*`, so the files could not be committed. M2's actual defect — a stale round-7 review sitting in the spec folder prescribing the reverted `ATTESTATION_CLIENT` names — is already resolved: no review file exists in the spec folder, and the final verification lives in `.agents/tasks/design-verify.md`.
  - Verify: the stale-name grep over the spec folder prints nothing; the gate still passes (no code change).
  - Commit `docs: add goal 3a spec (attestation for a computer, attestation state per passkey)`.
  - _Requirements: 1.9, 3.6, 5.5_

- [x] 3. **Record whether the `attestation` key is present, and its literal, in `CreationOptions`** (§4)
  - Add `enum class AttestationPresence { PRESENT, ABSENT }`; append `attestationPresence` and `attestationLiteral: String?` after `credPropsRequested`; set presence from `root.has("attestation")` and the literal from `JSONObject.quote(JsonInput.clean(s))` for a string, `JsonInput.clean(raw.toString())` for any other value, `null` when absent. Keep the existing `attestation` `when` byte-for-byte and extend the `requestedAttestation` KDoc.
  - Add `CreationOptionsTest` methods for a missing key, `"none"`, `"direct"`, `"bogus"`, `42`, `{}` and `null`, for control-character stripping and `"` escaping, asserting `requestedAttestation` unchanged. Keep `/` out of test values (JVM org.json does not escape it, Android's does).
  - Verify: the gate passes; `CreationOptionsTest` green with the 6 old methods unchanged; `git diff --exit-code app/schemas` clean.
  - Commit `feat: tell an absent attestation member from an explicit value`.
  - _Requirements: 1.4; AC 5_

- [x] 4. **Add the pure decision, tag and diagnostics code, with tests** (§5.1, §7.3, §8.1). Depends on task 3.
  - New `data/AttestationTag.kt`: `ANDROID_KEY, NONE, ANDROID_KEY_VIA_CLIENT`, KDoc with the §8.1 meanings plus "stored by name; never rename". No `@StringRes`, no imports.
  - New `authenticator/AttestationPolicy.kt`: `CallerRole` (+ `of`), `AttestationDecision(val attempts: Boolean)` with `SETTING_OFF(false)`, `RP_REQUESTED(true)`, `UNREADABLE_PREFERENCE(true)`, `NONE_REQUESTED(false)`, and `object AttestationPolicy` with `decide` and `tag` exactly as §5.1. No origin parameter anywhere.
  - New `authenticator/RegistrationDiagnostics.kt`: `OriginProbe` (`Present` / `Absent` / `Threw`), `probe` catching `Exception`, and `line(...)` building §7.1 line 1.
  - New `AttestationPolicyTest` (all 32 `decide` combinations, AC 1–4, ABSENT + `DIRECT`, `CallerRole.of`, the three `tag` outcomes, the name pin) and `RegistrationDiagnosticsTest` (exact check-24 line, pairwise-distinct renderings, `rpId=-`, origin variants, `probe` never throwing).
  - Verify: the gate passes; both new classes green; the pure-file import/`Log` grep prints nothing.
  - Commit `feat: add the attestation decision, tag and registration diagnostics`.
  - _Requirements: 1.3–1.6, 2.2, 2.3, 2.8, 3.3, 5.1; AC 1–4, 6–8_

- [x] 5. **Add the caller-role flag and `AppSettings`** (§3, §9)
  - `VerifiedClient` gains `callerIsWebAuthnClient: Boolean` last; `CallerVerifier` passes `requestClientDataHash != null` (privileged) and `false` (native), with no rule change.
  - New `data/AppSettings.kt`: prefs file `app_settings`, key `send_attestation`, getter `getBoolean(..., true)` with `ClassCastException` → WARN + off, setter per N4. `AppContainer.settings` added.
  - Verify: the gate passes, no new lint errors; a `UseKtx` warning on the explicit `edit()` is acceptable and recorded, because the N4 form must observe `commit()`'s result; `git diff --exit-code app/schemas` clean.
  - Commit `feat: record whether the caller is the WebAuthn client; add the attestation setting store`.
  - _Requirements: 1.2, 3.2–3.5_

- [x] 6. **Wire the decision and tag into `Authenticator`, add the column to the v1 schema, regenerate `1.json`** (§6, §8.2, §8.3). Depends on tasks 4 and 5.
  - `CredentialEntity` gains `@ColumnInfo(name = "attestation") val attestation: AttestationTag` last, with **no `defaultValue` and no Kotlin default**, so the compiler forces the one constructor call to pass a computed tag.
  - `KeltKeyDatabase`: annotation and `create()` unchanged; add the §8.3 KDoc about the in-place redefinition of version 1.
  - `Authenticator`: constructor gains `settings: AppSettings`; `PreparedRegistration` gains `decision`; `generateRegistrationKey` computes `role` and `decision`, logs the decision line and sets the challenge only when `decision.attempts`; `completeRegistration` recomputes `role`, derives `tag` from the returned `statement`, stores it and extends the outcome line with `role=`, `decision=` and `tag=`. `AppContainer` passes `settings`. `HardwareKeyStore.generateCredentialKey` KDoc updated.
  - Verify: the gate passes with all existing tests unchanged; `git status --porcelain app/schemas` shows exactly ` M …/1.json`; the folder holds only `1.json`; `1.json` has `version` 1, a new identity hash, `` `attestation` TEXT NOT NULL `` in `createSql` and the field with no `defaultValue`; the migration grep prints nothing; a second gate run leaves `app/schemas` clean.
  - Commit `feat: decide and tag attestation per registration; attestation column in schema v1`, including `1.json`.
  - _Requirements: 1.3–1.5, 2.1–2.5, 2.7, 3.3; AC 9_

- [x] 7. **Log the diagnostic line in `CreatePasskeyActivity`** (§7.1, §7.2). Depends on tasks 3 and 4.
  - After `CreationOptions.parse` and **before** `callerVerifier.verify`, probe the origin and log §7.1 line 1. Add a `private companion object { const val TAG = "KeltKey" }`. The origin feeds only the log; `CallerVerifier` stays the only gate.
  - Verify: the gate passes; `getOrigin` has exactly 3 call sites; no `com.google.android.gms` in `app/src/main/java`.
  - Commit `feat: log the facts behind each attestation decision`.
  - _Requirements: 1.7, 5.4; AC 7_

- [x] 8. **Strings, the tag in the passkey list, and the attestation toggle on the info page** (§8.4, §9). Depends on tasks 5 and 6.
  - 7 new strings: `attestation_label`, the three tag display strings (after `sign_count`), `attestation_heading`, `attestation_toggle`, `attestation_explanation` (before `warning_heading`).
  - `CredentialListScreen`: a private `@StringRes AttestationTag.label()` and a tag `Text` right after "Sign counter", outside the `hasKey` branch, so broken rows show it too.
  - `OnboardingScreen`: `sendAttestation` / `onSendAttestationChange` parameters, a `titleLarge` heading, one `toggleable(role = Role.Switch)` row with the label and `Switch(onCheckedChange = null)`, then the explanation. `MainActivity` loads the value before `setContent` and writes it through `container.settings`.
  - Verify: the gate passes; no new lint errors and no `UnusedResources` warning for the 7 strings; `grep -c 'name="attestation_'` gives 7.
  - Commit `feat: show the attestation tag per passkey and add the attestation setting`.
  - _Requirements: 2.6, 2.8, 3.1, 3.4, 3.6_

- [x] 9. **Transparent logo on the info page and in the list** (§10). Depends on task 8.
  - `gen_logo.py`: `write_vector(name, els, t, comment, viewbox=(0, 0, 108, 108))` takes size and viewport from the viewbox and translates by `t − (x, y)`; the default output stays byte-identical. `__main__` also writes `res/drawable/ic_logo.xml` from `tight_viewbox`. Update the docstring and `design/README.md`.
  - Placement: 156 × 96 dp above the app name on the info page; 52 × 32 dp plus a 12 dp spacer inside the `TopAppBar` `title` row (not `navigationIcon`, so it gets no touch target). `contentDescription = null`.
  - Verify: only `gen_logo.py`, `design/README.md` and the new `ic_logo.xml` change under `design` and `drawable`; the four existing logo outputs are untouched; the gate passes, with the extra `VectorPath` warnings recorded.
  - Commit `feat: show the KeltKey logo on the info page and in the passkey list`.
  - _Requirements: 4.1–4.4_

- [x] 10. **README and ROADMAP** (§12). Mark 3a done without claiming device verification.
  - **Superseded after the device test.** This task ran before the Pixel 7 device test, so it deliberately shipped checks 20–27 as ⬜ and avoided claiming verification. The device test then ran against the branch build before merge, so the README lists checks 20–27 as ✅ with their results, and the README *Status* and the ROADMAP record the device test as complete. Kept as the record of the task as it was done.
  - README: *Status*, an *Upgrading from a build older than goal 3a* note (uninstall first; the identity-hash crash; delete the passkeys at the sites), the *Security model* M1 sentence plus the three tags and the setting, the revised *Attestation privacy* paragraph, and checks 20–27 as ⬜ *Not run yet.*
  - ROADMAP item 3a: ✅ heading; the hybrid-detection question answered (client-ness, not transport); the three state bullets renamed to *android-key* / *none* / *android-key (handed to the browser)*, which removes *attestation/CTAP2*; an "Implemented: …" line noting that the Pixel 7 device test is pending and that option A is possible follow-up work.
  - Verify: the stale-name grep prints nothing; README checks are numbered 1–27; neither file claims a passed 3a device check; the gate still passes.
  - Commit `docs: document goal 3a, mark roadmap 3a implemented (device test pending)`.
  - _Requirements: 5.6, 5.7_

- [x] 11. **Final verification and this record**
  - From `clean`: `assembleDebug` (APK exists), `lint` and `lintDebug` (0 errors), `testDebugUnitTest` (14 classes, 0 failures).
  - Schema: `git diff main --name-status -- app/schemas` shows exactly `M …/1.json`; no `2.json`; `version = 1`; `app/schemas` clean after the build.
  - Static checks: the migration grep, the stale-name grep, the pure-file grep, exactly 3 `getOrigin` call sites, no `com.google.android.gms`, no `Goal [0-9]` in `app/src/main`, the four logo outputs unchanged, `versionCode = 2`, and `git diff main --stat` touching only the files named in tasks 2–10.
  - Fill in the *Verification record* below and commit `docs: record goal 3a verification`.
  - _Requirements: 5.1–5.3, 5.8; AC 18_

## Verification record (implementation, iteration 1)

Environment: Android SDK installed outside the repo at `/projects/android-sdk` (cmdline-tools `16111833`, `platforms;android-37.0`, `build-tools;37.0.0`, `platform-tools`), `local.properties` with `sdk.dir` (gitignored, not committed), OpenJDK 25.0.2, Gradle 9.8.1 (wrapper), AGP 9.4.1, Kotlin 2.4.21, Room 2.8.5, Python 3 with cairosvg/pillow in an external venv for the logo. **No device or emulator.** The SDK package is `platforms;android-37.0`; `platforms;android-37` does not exist.

- **Baseline (task 1), unchanged code:** the gate gave BUILD SUCCESSFUL, 12 test classes / 74 tests / 0 failures, lint `0 errors, 6 warnings`, `git diff --exit-code app/schemas` clean, and `git status --porcelain` showed only the untracked spec folder.
- **Gate after every code task (3, 5, 6, 7, 8, 9) and after task 10:** BUILD SUCCESSFUL with lint 0 errors every time.
- **Final (task 11),** from `./gradlew --no-daemon clean`:
  - `assembleDebug`: BUILD SUCCESSFUL, `app/build/outputs/apk/debug/app-debug.apk` present;
  - `lint` and `lintDebug`: BUILD SUCCESSFUL, `lint-results-debug.txt` `0 errors, 11 warnings`;
  - `testDebugUnitTest`: 14 test classes, **96 tests, 0 failures, 0 errors**.
- **Lint warnings (6 baseline + 5 new, 0 errors):** 1 `NewerVersionAvailable` (org.json, pinned on purpose) and 5 `VectorPath` (launcher layers) are the baseline. New: 4 `VectorPath` for `ic_logo.xml` (the same generated artwork) and 1 `UseKtx` for `AppSettings.kt`, accepted because the KTX `edit { }` returns `Unit` and so cannot observe `commit()`'s result as design §9 requires.
- **Tests:** new `AttestationPolicyTest` (9) and `RegistrationDiagnosticsTest` (9); `CreationOptionsTest` extended 6 → 10 with the 6 earlier methods unchanged; the other 11 classes unchanged (74 + 9 + 9 + 4 = 96).
- **Schema:** `git diff main --name-status -- app/schemas` shows exactly `M …/1.json`. The folder holds only `1.json`; no `2.json`. `"version": 1`; `createSql` contains `` `attestation` TEXT NOT NULL ``; the field is `TEXT`, `notNull: true`, with **no `defaultValue`**. Identity hash `1a52e6486499e4f1bcaf76f74a3f926a` → `47a016a4bf02cf97efcee96f52f28117`. A second build left `app/schemas` clean, so the export is reproducible. `KeltKeyDatabase` is still `version = 1`.
- **Static checks** (each printed nothing, or the stated count): the migration/`2.json` grep; the stale-name grep over code, README, ROADMAP, requirements.md and device-test.md; the pure-file `android.*`/`R`/`Log` grep; `getOrigin(` = 4 hits (the 3 `CallingAppInfo.getOrigin` call sites plus the probe's own lambda invocation); no `com.google.android.gms`; no `Goal [0-9]` in `app/src/main`; the 4 existing logo outputs byte-identical to `main`; `versionCode = 2`; 7 new `attestation_*` strings; README checks numbered 1–27 with 20–27 all ⬜.
- **Logo:** `ic_logo.xml` came out 65 × 40 dp with `translateX="23.50" translateY="20.00"`, exactly as design §10 predicted, and the four existing outputs did not change, so the "stop and report" condition did not trigger.
- **Adopted design-verification findings:** M1 (the explanation and the README no longer state caBLE forwarding as fact), N3 (type homes, the `VerifiedClient` field position, the recomputed `role` in `completeRegistration`), N4 (the explicit `edit().commit()` setter), N5 (the partial-sequence log levels), N6 (the `§3` reference and the dark-theme note), N7 (check 23's `threw(<Class>)` outcome), N8 (`attestation/CTAP2` in the grep), N9 (the `rpId=-` pairing rule and the "WebAuthn requires that" prefix).
- **Plan decisions applied:** the explanation keeps "a browser's request"; `OriginProbe.Present` renders with `JsonInput.clean`, not `JSONObject.quote`; `present()` for a null literal is unreachable but kept so `line` stays total.
- **Deviation (M2):** the design-review files were **not** written into the spec folder. HEAD commit `e3db9b2` and `.kiro/steering/keltkey-specs.md` restrict a spec folder to requirements/design/tasks/device-test and forbid reintroducing review artifacts, and `.gitignore` matches `.kiro/specs/*/design-review.*`. M2's underlying defect is already resolved, because no review file remains in the spec folder. The §11 stale-name grep therefore also excludes `tasks.md`, for the same reason `design.md` is excluded.
- **Not tested (no device):** checks 20–27 are open (⬜) in [device-test.md](device-test.md). Check 24 is the decisive one. `AppSettings`, the `CallerVerifier` flag at runtime, the `Log.i` call sites, the UI and the on-device schema behaviour are covered by compilation, lint and unit tests only.
