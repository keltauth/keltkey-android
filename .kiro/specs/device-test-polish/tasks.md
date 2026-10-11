# Implementation Plan: KeltKey Goal 1a — polish from the first device test

Related: [requirements](requirements.md) ("R*n*") · [design](design.md) · [design review](design-review.md). "§N" means a section of design.md; follow it literally.

**Conventions**
- `$WT` = the repo root (worktree `/projects/sandbox/keltkey/.worktrees/roadmap-1a-polish`, branch `feat/roadmap-1a-polish`). Use absolute paths; relative paths can land in the parent workspace.
- Every git command is `git -C /projects/sandbox/keltkey/.worktrees/roadmap-1a-polish …`. Commit locally after each task that names a commit; never push. Stage files by name. Never commit `local.properties`, the SDK, keystores or `.agents/`.
- Baseline gate (from task 2 on): `cd $WT && ./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug`, then `git -C $WT diff --exit-code app/schemas`. Lint runs with the AGP defaults (`abortOnError = true`, no baseline, no `lint { }` block). A `GradleDependency` "newer version" warning for `org.json` is expected and acceptable: keep the pinned `20240303`.
- Out of bounds (§3 "Not changed"): `CredentialEntity.kt`, `CredentialDao.kt`, `CredentialRepository.kt`, `KeltKeyDatabase.kt` (stays `version = 1`), `app/schemas/…/1.json`, `CredentialListViewModel.kt`, `webauthn/` outside `json/`, both provider activities. No Room migration, no `2.json`.
- `versionCode` stays `2` and `versionName` stays `"0.1.0"` in `app/build.gradle.kts` (§7: bumps are separate `chore` PRs).
- No device is available here. The three on-device checks (§8.3) are maintainer-verified and are never claimed as tested.

## Tasks

- [ ] 1. Commit the spec and set up the Android SDK (outside the repo)
  - `git -C $WT add .kiro/specs/device-test-polish/requirements.md .kiro/specs/device-test-polish/design.md .kiro/specs/device-test-polish/design-review.md .kiro/specs/device-test-polish/design-review.json .kiro/specs/device-test-polish/tasks.md`; commit `docs: add goal 1a spec (device-test polish)`.
  - SDK exactly as Goal 1 tasks.md task 1: unzip `https://dl.google.com/android/repository/commandlinetools-linux-16111833_latest.zip` so `/projects/android-sdk/cmdline-tools/latest/bin/sdkmanager` exists; `yes | sdkmanager --sdk_root=/projects/android-sdk --licenses`; `sdkmanager --sdk_root=/projects/android-sdk "platforms;android-37.0" "build-tools;37.0.0" "platform-tools"`. Write `$WT/local.properties` with `sdk.dir=/projects/android-sdk` (gitignored).
  - Verify: `cd $WT && ./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug` passes on the unchanged code (establishes the green baseline; the 7 existing test classes pass); `git -C $WT status --porcelain` does not list `local.properties`.

- [ ] 2. `credProps` output plus JVM tests (§2, §4, §8.1; R1, R4.1)
  - `gradle/libs.versions.toml`: `[versions]` add `orgJson = "20240303"`; `[libraries]` add `json = { group = "org.json", name = "json", version.ref = "orgJson" }`. `app/build.gradle.kts`: add `testImplementation(libs.json)` directly after `testImplementation(libs.junit)`. Touch nothing else in that file (versionCode stays 2).
  - `app/src/main/java/net/keltsch/keltkey/webauthn/json/CreationOptions.kt`: add last constructor parameter `val credPropsRequested: Boolean` with KDoc "true when `extensions.credProps` is JSON `true`"; in `parse`, after the `attestation` `when`, add the §4.2 line with its comment: `val credPropsRequested = (root.opt("extensions") as? JSONObject)?.opt("credProps") == true`; pass it as the last constructor argument. `peekRpId` unchanged.
  - `app/src/main/java/net/keltsch/keltkey/webauthn/json/ResponseJson.kt`: `registration(...)` gains last parameter `credPropsRequested: Boolean`; build `val extensions = JSONObject()` and, with the comment `// All KeltKey credentials are discoverable (requirements R1.3).`, `if (credPropsRequested) extensions.put("credProps", JSONObject().put("rk", true))`; `envelope(id, response, clientExtensionResults: JSONObject)` writes that object; `assertion` passes `JSONObject()`.
  - `app/src/main/java/net/keltsch/keltkey/authenticator/Authenticator.kt` (`completeRegistration`, ~line 195): the existing `Log.i` becomes the two-line §4.3 message ending `", credProps=${prepared.options.credPropsRequested}"`; the `ResponseJson.registration(...)` call gets `prepared.options.credPropsRequested` as last argument. No other change.
  - New tests in `app/src/test/java/net/keltsch/keltkey/webauthn/json/` (JUnit 4, style of `app/src/test/java/net/keltsch/keltkey/webauthn/*Test.kt`), parsing outputs and comparing values, never raw strings, no duplicate keys in inputs:
    - `CreationOptionsTest.kt`: base JSON from §8.1; `{"credProps": true}` → `true`; `false` (and no exception) for: no `extensions`, `extensions: null`, `{}`, `{"credProps": false}`, `{"credProps": "true"}`, `{"credProps": 1}`, `{"credProps": {}}`, `{"prf": {}}`, `extensions: "x"`, `extensions: []`; regression: `rpId == "example.com"`, `userName == "alice"`, `excludeCredentialIds` empty, `requestedAttestation == AttestationPreference.NONE`.
    - `ResponseJsonTest.kt`: P-256 key via `KeyPairGenerator.getInstance("EC")` + `ECGenParameterSpec("secp256r1")`, small fixed byte arrays; `registration(..., credPropsRequested = true)` → `clientExtensionResults` has exactly key `credProps`, which has exactly key `rk` = `true`; `= false` → `clientExtensionResults.length() == 0`; `assertion(...)` → `clientExtensionResults.length() == 0`; for both registration and assertion: `id == rawId`, `type == "public-key"`, `authenticatorAttachment == "platform"`.
  - Verify: baseline gate passes; the test report (`app/build/reports/tests/testDebugUnitTest/`) lists `CreationOptionsTest` and `ResponseJsonTest` with 0 failures. If `org.json` stubs still throw `Stub!`, the Maven artifact is not ahead of `android.jar` — fix the classpath, do not add `isReturnDefaultValues`.
  - Commit: `feat: return credProps rk=true when the RP requests it`.
  - _Requirements: 1.1–1.5, 4.1, 4.2; acceptance criteria 1–3_

- [ ] 3. Sign counter in the passkey list (§5; R2)
  - `app/src/main/res/values/strings.xml`: after `last_used_on` (line ~55) add `<string name="sign_count">Sign counter: %1$s</string>`.
  - `app/src/main/java/net/keltsch/keltkey/ui/credentials/CredentialListScreen.kt` (`CredentialCard`): directly after the "Last used" `Text` (~line 128), for every row incl. broken ones, add `Text(stringResource(R.string.sign_count, e.signCount.toString()), style = MaterialTheme.typography.bodySmall)`. Use `toString()` with `%1$s` (ASCII digits in every locale), not `%1$d`.
  - No schema/DAO/ViewModel change, no migration.
  - Verify: baseline gate passes, including `git diff --exit-code app/schemas` (1.json byte-identical, no `2.json`); `KeltKeyDatabase.kt` still says `version = 1`.
  - Commit: `feat: show each passkey's sign counter in the list`.
  - _Requirements: 2.1–2.4; acceptance criterion 6_

- [ ] 4. KeltKey icon on Credential Manager entries (§6; R3)
  - `app/src/main/java/net/keltsch/keltkey/provider/KeltKeyCredentialProviderService.kt`: add `import android.graphics.drawable.Icon`.
    - `onBeginCreateCredentialRequest`: insert `.setIcon(Icon.createWithResource(this, R.mipmap.ic_launcher))` after `.setDescription(...)` in the `CreateEntry.Builder` chain.
    - `entriesFor`: next to `val unnamed = …`, add `val icon = Icon.createWithResource(this, R.mipmap.ic_launcher)`; add `.setIcon(icon)` to the `PublicKeyCredentialEntry.Builder` chain before `.build()`.
    - Do not call `setDefaultIconPreferredAsSingleProvider`. No manifest change, no new artwork, no logging.
  - Verify: baseline gate passes (lint reports no new errors).
  - Commit: `feat: show the KeltKey icon on Credential Manager entries`.
  - _Requirements: 3.1–3.3; acceptance criterion 7 (device part is task 5's checklist)_

- [ ] 5. Docs, roadmap and device re-verification checklist (§9, §8.3; R4.3)
  - `README.md`:
    - line 40 comment → `# runs the JVM unit tests (WebAuthn/CBOR encoding, request/response JSON)`;
    - under *Maintainer-verified checks*, after item 11, add `12. ⬜ … *Not run yet.*` (webauthn.io shows KeltKey passkeys as discoverable — `credProps`), `13. ⬜` (the KeltKey list shows each passkey's sign counter, rising by 1 per sign-in), `14. ⬜` (KeltKey entries in the system passkey sheet and the KeltKey create entry show the KeltKey logo). Link the new goal-1a device-test file in the intro sentence or the new items. Leave check 3's text unchanged.
  - New `.kiro/specs/device-test-polish/device-test.md`, styled like `.kiro/specs/on-device-passkeys/device-test.md` but all items unchecked (`- [ ]`) with "Not run yet": header naming the dev build `net.keltsch.keltkey.dev`, install via `adb install -r` over the Goal 1 build (passkeys kept); the three §8.3 checks verbatim in substance: (1) webauthn.io registration shows discoverable — if not, record the `adb logcat -s KeltKey` "Authenticator: registered …" line's `credProps=true` (Chrome dropped the output) vs `credProps=false` (extension not forwarded/requested); (2) "Sign counter: N" on existing and new passkeys, N+1 after one more sign-in on returning to the app; (3) KeltKey logo on sign-in sheet entries and on the "Save another way" create entry instead of the generic passkey icon. Link it from requirements.md/design.md "Related" lines.
  - `ROADMAP.md`: mark 1a done in item 0's style: `   - ✅ **1a. Polish from the first device test** — …` (keep the bullet text; do not mark item 1 or 2). This follows the task brief; it overrides the spec's "after the device check" note, so update requirements.md *Out of scope* (drop "Marking 1a done in ROADMAP.md (done after the maintainer's device test)," leaving the versionCode bump and Goal 2) and design.md §10 backlog (drop the "marking ROADMAP 1a ✅" bullet; add one sentence that the roadmap is marked on implementation and the device checklist in device-test.md stays open).
  - Design-review NITs: design.md §11 lead-in → "All four findings from the round-1 design review (MEDIUM: credProps diagnosability; NITs: `adx_ic_passkey` name, `CreateEntry` baseline, locale digits) are addressed." (drop the link); design.md §8.2 lint sentence → the Conventions wording above (AGP defaults, expected `GradleDependency` warning, keep pinned version).
  - Do not touch `versionCode` (§7).
  - Verify: Markdown renders (balanced fences, list numbering 1–14 in README); baseline gate still passes; `grep -n versionCode $WT/app/build.gradle.kts` shows `versionCode = 2`.
  - Commit: `docs: document goal 1a, add device re-verification checklist, mark roadmap 1a done`.
  - _Requirements: 4.3, 4.4; acceptance criteria 8, 9_

- [ ] 6. Final verification
  - From `./gradlew --no-daemon clean`, run the baseline gate; `app/build/reports/lint-results-debug.txt` has 0 errors (the `org.json` `GradleDependency` warning is the only expected new warning).
  - Check: `app/schemas/net.keltsch.keltkey.data.KeltKeyDatabase/` contains only `1.json`, unchanged vs `2bccbba`; `git -C $WT diff 2bccbba --stat` touches only the files listed in tasks 1–5; `versionCode = 2`; no `local.properties`/SDK/keystore staged.
  - Record for the PR body: commands and results, the expected lint warning, the deviation from G1-R15.2 (first `webauthn.json` JVM tests, §10), the roadmap-marking decision, and that the three device checks are open in device-test.md / README 12–14.
  - Verify: baseline gate exits 0; `git -C $WT status --porcelain` is clean.
