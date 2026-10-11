# Design review (round 2): Goal 1a (device-test polish)

Reviewed: [requirements.md](requirements.md) and [design.md](design.md), including §11 (responses to round 1). Checked against the code at `2bccbba`, the Goal 1 spec, ROADMAP item 1a, and the bytecode of the published `androidx.credentials:credentials:1.6.0` AAR (`javap`).

**Verdict: APPROVED** (0 HIGH, 0 MEDIUM, 2 NIT)

All four round-1 findings are resolved in the text. On the three focus points:

- **(a) `credProps`:** the design matches how the response JSON is built. `ResponseJson.envelope` is the only place that writes `clientExtensionResults`, and it hard-codes `JSONObject()` today. The design adds a parameter there, fills it only in `registration`, and passes it from `CreationOptions.credPropsRequested` through `Authenticator.completeRegistration`. `{"rk": true}` is emitted only when `extensions.credProps` is JSON `true`. It is a client extension output, so authenticator data is not touched.
- **(b) Sign counter:** it really is stored and incremented as the design says. No Room migration and no new exported schema are needed, and the design correctly asserts that none is required.
- **(c) Entry icon:** `setIcon(android.graphics.drawable.Icon)` is the right builder method on both `PublicKeyCredentialEntry.Builder` and `CreateEntry.Builder` in 1.6.0.

## Findings

### 1. NIT: §11 links to a review document that this round replaces (§11)

§11 says "All four findings from [design-review.md](design-review.md) are addressed". This file now holds the round-2 review, which has different findings. The link and the finding numbers in the §11 table no longer match the linked document.

**Fix:** change the §11 lead-in to "All four findings from the round-1 design review (MEDIUM: credProps diagnosability; NITs: `adx_ic_passkey` name, `CreateEntry` baseline, locale digits) are addressed." Then either drop the link or point it at a git revision of the round-1 file.

### 2. NIT: "Lint keeps `abortOnError = true`" describes a setting that is not in the build file (§8.2)

`app/build.gradle.kts` has no `lint { }` block. `abortOnError = true` holds only because it is the AGP default. Also, `org.json:json:20240303` is not the latest release. Lint's `GradleDependency` check will therefore probably report a "newer version available" **warning** for the new catalog entry. That does not fail the build: `abortOnError` only aborts on errors, and `warningsAsErrors` is not set. An implementer might still be surprised by it, or "fix" it by changing the version the design pins.

**Fix:** in §8.2 write: "Lint runs with the AGP defaults (`abortOnError = true`, no baseline, no `lint { }` block). A `GradleDependency` warning for `org.json` is expected and acceptable. Keep the pinned version."

## Verified assumptions

- **Response JSON path (a):** `ResponseJson.registration` and `assertion` both end in `envelope(id, response)`, and `envelope` is the only writer of `clientExtensionResults` (`.put("clientExtensionResults", JSONObject())`). `registration` has exactly one caller, `Authenticator.completeRegistration`, and that caller has `prepared.options: CreationOptions` in scope. The `CreationOptions` constructor is called only inside `parse`, so adding a last parameter without a default breaks nothing.
- **Parse expression (a):** `parse` ignores `extensions` today. `(root.opt("extensions") as? JSONObject)?.opt("credProps") == true` cannot throw. It gives `false` for JSON `null` (`JSONObject.NULL` fails the `as?`), for non-objects, and for every value except a boolean `true` (a JSON string `"true"` stays a `String`). The decision is lenient on purpose, unlike `JsonInput.optString`/`optArray`, and §4.2 states that explicitly.
- **Log line (a):** the "registered" `Log.i` sits directly above the `ResponseJson.registration` call, as §4.3 says. Both `credentialId` (a String there) and `prepared.options` are in scope.
- **Counter storage (b):** `CredentialEntity.signCount: Long` maps to `sign_count`, which is `INTEGER NOT NULL` in `1.json`. `CredentialDao.incrementSignCount` is the capped atomic `UPDATE … sign_count < 4294967295`. `CredentialRepository.nextSignCount` runs it in `withTransaction` and re-reads the row. `Authenticator.prepareAssertion` calls it before the prompt, and the code comment there confirms that a cancelled prompt leaves a gap. New rows are inserted with `signCount = 0`.
- **No migration (b):** `@Database(version = 1, exportSchema = true)`. The Room plugin is configured with `schemaDirectory("$projectDir/schemas")`. Only `1.json` is tracked in git. The entity and DAO do not change, so no `Migration` and no `2.json` are needed. AC6 and `git diff --exit-code app/schemas` enforce this.
- **List data and refresh (b):** `observeAll()` is `SELECT * FROM credentials …` and returns `Flow<List<CredentialEntity>>`. `CredentialListViewModel` wraps each row in `CredentialItem(entity, hasKey)`. `CredentialCard` has `e = item.entity` and draws "Last used" for broken rows too, so the §5.2 placement satisfies R2.2. `AppContainer.db` is one lazy instance, and the manifest declares no `android:process`, so Room invalidation re-emits the list after `UPDATE` (R2.3).
- **Builder API (c), from 1.6.0 bytecode:**
  - `PublicKeyCredentialEntry$Builder.setIcon(android.graphics.drawable.Icon)`, `setDefaultIconPreferredAsSingleProvider(boolean)` and `CreateEntry$Builder.setIcon(android.graphics.drawable.Icon)` all exist.
  - `PublicKeyCredentialEntry.Builder.build()` falls back to `Icon.createWithResource(context, androidx.credentials.R.drawable.adx_ic_passkey)` when no icon is set.
  - `CreateEntry.Builder` has no such fallback, so its `icon` field stays null unless `setIcon` is called.
  - The constructors match the existing call sites: `PublicKeyCredentialEntry.Builder(Context, CharSequence, PendingIntent, BeginGetPublicKeyCredentialOption)` and `CreateEntry.Builder(CharSequence, PendingIntent)`.
- **Icon resource (c):** `mipmap-anydpi/ic_launcher.xml` is an adaptive icon with background, foreground and monochrome layers. Both manifest `android:icon` attributes are already `@mipmap/ic_launcher`. `KeltKeyCredentialProviderService` does not import `android.graphics.drawable.Icon` yet, so §6 is right to add the import. There is no name clash, because the Compose `Icon` is imported only in `CredentialListScreen.kt`.
- **JVM testability:**
  - `CreationOptions`, `JsonInput`, `RpIdValidator` (`java.util.Locale`), `ResponseJson`, `Base64Url` (`java.util.Base64`; decodes unpadded input such as `"AQ"`), `WebAuthn` and `AuthenticatorException` have no `android.*` imports.
  - The build has no `unitTests.isReturnDefaultValues`, so the `android.jar` stub of `org.json` would throw. The test-only Maven `org.json` is needed.
  - The base test JSON parses on the existing rules: challenge 3 bytes, user.id 1 byte, ES256 present.
- **Scope:** the three ROADMAP 1a bullets map one-to-one to R1–R3. The roadmap says "return the `credProps` extension (`rk: true`)", and returning it only when requested is a justified interpretation of that (§4.1). Nothing beyond 1a is added.
- **Versioning and docs:** `versionCode = 2`, `versionName = "0.1.0"`. The README test comment is on line 40, and the maintainer checks end at 11, so 12–14 is correct. The device test records the counter going from 1 to 2 and the three findings.

## Unverified or wrong assumptions

- **Unverified, external:** Chrome on Android forwards `extensions.credProps` to the provider and passes the provider's `clientExtensionResults.credProps` on to the page. This cannot be checked in the sandbox. The `credProps=<bool>` log field and §8.3 check 1 make a failure diagnosable.
- **Unverified, external:** the Android credential selector loads the resource `Icon` from KeltKey's package and masks the adaptive icon well. This is low risk and covered by maintainer check 3.
- **Unverified (no SDK in the sandbox):** the Maven `org.json` is placed ahead of the `android.jar` stubs on the AGP 9.4.1 unit-test classpath, and lint does not report `DuplicatePlatformClasses` for a `testImplementation`-only dependency. Both are standard behaviour, and the §8.2 build gate catches either problem.
- **Unverified:** the Room plugin regenerates `1.json` byte for byte. The `git diff --exit-code app/schemas` check covers this.
- **Slightly inaccurate (finding 2):** `abortOnError = true` is the AGP default, not an explicit setting in the build file.
