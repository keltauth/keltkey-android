# KeltKey — Design: site icon and persisted, editable display name

Related: [requirements](requirements.md) · [passkey-list polish design](../passkey-list-polish/design.md) ("G1b §*n*") · [spec conventions](../../steering/keltkey-specs.md)

## 0. Decision log (authority)

**Standing note.** This log amends the task brief. Where the two conflict, the log wins. The brief is `.agents/tasks/favicon-display-name/brief.md` and is not committed. A reviewer must not re-litigate a settled maintainer decision, and must not cite an instruction that the log supersedes. A reviewer who disagrees with one may record a single observation, marked as non-blocking (see [spec conventions](../../steering/keltkey-specs.md)).

### 0.1 Maintainer decisions (settled)

D1–D16 are the brief's numbers. D17 and D18 number two decisions that the brief relays without a number. Quotes are verbatim from the maintainer's messages in this workflow, numbered 1–8 oldest first; typos are kept. "Brief" means that the decision reached this design through the brief's wording.

| # | Decision | Provenance and maintainer words | Supersedes |
|---|---|---|---|
| D1 | The **display name** is the top line, i.e. the site label from `normalizedName(rpId, rpName)`. It is not the account line. | Message 1: *"on registrattion, determine a displayname using the same algorithm as today when displaying a passkey and persist it in the database"*. Message 3: *"1 (a)"*, which the brief records as this choice. | — |
| D2 | At registration the name is computed with today's algorithm **unchanged**, including the rule that an `rp_name` equal to the rpId host falls back to the registrable domain (`accounts.bahn.de` → `bahn.de`). The result is stored. | Message 1 (as above). Message 8: *"2. (i)"*, "(i) keep today's rule at registration". | The **"Display only: never stored"** KDoc of `normalizedName` in `data/NormalizedName.kt`, and G1b R3 / G1b §6.5 / ROADMAP 1b's *"derived at render time from stored values, never stored"*. "Never sent" and "never used for lookup" still hold. See also the note on message 7's 5.d in §0.2. |
| D3 | `display_name` is **NOT NULL**. | Message 5: *"7 name: not null, icon: nullable"* | — |
| D4 | The list row and the detail header show the **stored** name. Nothing computes the label live for display. The picker keeps what it uses today, unless it turns out to use `normalizedName`. | Message 1: *"in a table row and in the details view, replace the computed displayname by the perissted dispplay name"*. The rule about the picker comes from the brief. **Verified:** the picker (`KeltKeyCredentialProviderService.entriesFor`) uses `displayUser`, `userDisplayName` and `mipmap/ic_launcher`, never `normalizedName`. So it stays untouched (T11). | Every live `normalizedName()` call for display: `CredentialHeader` and the detail top-bar title of G1b M17 (T10). |
| D5 | A **pencil** at the end of the detail header's two-line component, where the chevron sits in list rows. Detail view only. | Message 1: *"add an "edit" control to the two-line component, similar to the > in the table view"*. Message 4: *"6 pencil...: yes"*. | G1b *Out of scope*: "Editing a passkey's stored data (renaming a site …)". |
| D6 | Tapping it opens a **dialog** with one single-line text field and *Cancel* / *Save*. | Message 4: *"tapping opens...: yes"* | — |
| D7 | The field edits **only the name text**: never the `🪪` marker, never the broken strike-through. Both keep rendering around the stored name. | Message 4: *"No, the edit field ONLY edits the text, no markers"* | — |
| D8 | **Editor rules.** Trim the ends and keep inner whitespace. If the result is empty, *Save* reads **"Default"** and stores `normalizedName(rpId, rpName)`; there is no separate reset. At most 64 `String.length` units. `\p{Cc}`, `\p{Cf}`, U+2028 and U+2029 are forbidden, **except** U+200C and U+200D. An invalid value shows an inline error and disables Save, and the input is never silently stripped. A name equal to the rpId or a domain is allowed, and so are duplicates, any script, digits and punctuation. The registration algorithm keeps its own rules; the two are not aligned. | Message 4: *"Rules: yes"*, *"clear: save button becomes reset to default, maybe shorter "default""*, *"reset: see above"*. Message 7: *"5. a (i)"* (length in UTF-16 units), *"5. b (ii)"* (ZWNJ and ZWJ allowed), *"5. c (i)"* (inline error, Save disabled), *"5. d - allow it in all cases, even at registration. Why should it be disalowed?"*, *"5. e - OK"*. | — |
| D9 | The favicon is fetched **in the background** after the passkey is saved. It never slows, blocks or fails registration. On failure no icon is stored, the KeltKey chip shows and no error appears. There is one attempt and no retries. | Message 1: *"on registration, try to retriev a favicon and persist it in the database"*. Message 3: *"3 background - failed download: display the KeltKey icon, as today."* | — |
| D10 | The **sources**, in order: (1) `https://<rpId>/favicon.ico`; (2) `https://<rpId>/`, of which at most 64 KB is read, then the icons named by `<link rel="icon">` or `rel="shortcut icon"`, relative URLs resolved; (3) `https://<registrable domain>/favicon.ico`, skipped if it equals the rpId. No third-party services. | Message 3: *"I assume that property that today is displayed as URL in the details page. Please check before we decide for accounts.bahn.de, account.rewe.de, …"*. Message 7's results: *"https://accounts.bahn.de/favicon.ico fails"*, *"https://bahn.de/favicon.ico works"*, *"https://account.rewe.de/favicon.ico fails"*, *"https://rewe.de/favicon.ico works"*, *"https://oraclecloud.com/favicon.ico redirects"*, *"https://login.microsoft.com/favicon.ico fails"*, *"https://microsoft.com/favicon.ico works"*, *"https://webauthn.io/favicon.ico fails"*. | — |
| D11 | **HTTPS only**: any `http` hop is rejected. At most **5 redirects**. Redirects and icon links **may go cross-site** (godaddy.com → img6.wsimg.com, login.microsoft.com → aadcdn.msftauth.net). Short timeouts. | Brief, from the empirical matrix. | — |
| D12 | The icon download is capped at **32 KB**. ICO and PNG must decode, and whether Android's decoder handles ICO must be verified (T1). The image is scaled **down** to fit within **128×128**, keeping its aspect and never upscaling, and stored as **PNG**. Anything that does not decode means no icon. No SVG. | Brief. It answers message 4: *"4 isn't 64 KB rather large? 96×96 sounds reasonable. How large is today's icon in the list view?"* — today's chip is 44 dp, which is 115.5 px on a Pixel 7 at density 2.625 and more at larger font scales. | The tentative *"96×96"*, and the 64 KB limit that message 4 questioned. |
| D13 | The `icon` column is **nullable**. | Message 5: *"7 name: not null, icon: nullable"* | — |
| D14 | The favicon is shown only in the **list row and the detail header**, at the KeltKey chip's size and position, with sensible clipping and background. **Not** in the system passkey picker. | Message 1: *"in a table row and in the details view, replace the white KeltKey icon by the persisted faviocon, if one is available"*. Message 4: *"5 it should appear in tghe list view and the details page, not in the system passkey picker"*. | G1b R2.2/R4.6 ("the KeltKey icon … shown in the row and detail header"), where a favicon exists. G1b *Out of scope*: "Per-site favicons or icons fetched from the relying party". |
| D15 | **Expand the privacy text**: the INTERNET-permission comment and the README. Registering contacts the site, and possibly redirect and icon hosts, from the device, which exposes the IP address and the timing. | Message 3: *"Is it OK to expand the internet-permission comment and any privacy/README text: yes."* | The manifest comment *"Only for the Digital Asset Links check of native-app callers."* |
| D16 | `device-test.md` **only if genuinely needed**. | Message 5: *"device-test.md: only if necessary"* | — |
| D17 | **The schema changes in place.** Version 1 stays, `1.json` is regenerated, and there is no migration. The app is uninstalled and reinstalled. | Message 1: *"This requires a change to the database schema. Adjust the existing directly, do not create a migration. The application is still not used anywhere in production, so it will simply be uninstalled from the one existing testdevice and reinstalled thereafter."* | `KeltKeyDatabase`'s KDoc *"Every later schema change needs a version bump and a migration."* G1b M18's *"a future spec introducing a user-editable Display Name column … which carries its own migration"* (this is that spec, without the migration). |
| D18 | Work on the new branch `feature/favicon-display-name` and run the full pipeline. | Message 5: *"8 pipeline: yes please"*, *"new branch: yes please"* | — |

#### 0.1.1 Amendment after merge: the favicon at full chip size (PR #19)

After PR #17 was merged, the maintainer asked for a cosmetic change to the favicon chip. It was tried on the device first, and the spec is amended only because the result was accepted (D23). Quotes are verbatim from that follow-up discussion, numbered F1–F7 oldest first; typos are kept.

| # | Decision | Provenance and maintainer words | Supersedes |
|---|---|---|---|
| D19 | The favicon is drawn at the **full chip size** (`headerIconSize()`, 44 dp at font scale 1), **unclipped**: the icon's own transparency decides its shape. A square icon hides whatever is behind it; an odd shape may reach past the circle, which is acceptable. Non-square icons are fitted and centred, never stretched. Display only: the stored PNG is unchanged (D12, never upscaled), and scaling stays smooth (`FilterQuality.Medium`). Built-in transparent padding is kept. | F1: *"place the square 128x128 png at full 44 dp square, leaving the decision of a shape to transparency of the ico"*. F2: *"i did not mean to enlarge them in the db, so only to display them at 44dp, whatever size up to 128×128 they have."*, *"scaling as it is today is ok (smooth)"*, *"Non-square icons: agreed"*, *"Icons with built-in padding: keep it"*, *"oddly shaped icons might have edges that peek out of the circle, which I consider acceptable."* | T7's 0.70 scale and `CircleShape` clip; D14's *"with sensible clipping"*. |
| D20 | **Light theme: no disc** behind the favicon. It sits directly on the card. | F4: *"The disk could become completely invisible if it had the same colour as the surroundings in light mode."* — the card's colour is wallpaper-dependent (Material You), and a disc in it is the same as no disc. F5: *"Agreed, light: no disc, dark: white disk"*. | T7's white disc, in the light theme. |
| D21 | **Dark theme: a disc in the card's text colour** (`LocalContentColor` inside the `Card`, i.e. `onSurface`) sits behind the favicon, so dark icons stay visible. | F5 (as above), then F6: *"I'd prefer the disc in dark mode to be the same color as the foreground color of text (to match the i in a circle in the heading)."* F7: *"I am happy! Now it's perfect!"* | F5's *"white disk"*; T7's `R.color.ic_launcher_background` for the favicon. |
| D22 | **The KeltKey chip is unchanged**: its white disc stays in both themes, and no new KeltKey drawable is generated. | F3: *"The KeltKey vector: (a)"* (keep the current chip), and *"KeltKey: (a)"* (keep the white disc in both themes) in F5. | F2's *"Problem 3: vector is it"* (a vector KeltKey icon that contains its disc), which F3 withdrew once the disc stayed. |
| D23 | Implement first, verify on the device, and **amend the spec only if the result is liked**. | F3: *"This is a very small change. Please implement it directly in one go, so I can validate the results. Only if I like it in reality, adjust the spec."* Then F7: *"Please update the spec and create the PR"*. | — |

### 0.2 Provenance notes

- **Message 7's 5.d, "even at registration".** This answer allows a user-entered name equal to the domain. Its words *"even at registration"* raised the question of whether the registration algorithm should change too. That follow-up question was asked, and message 8's *"2. (i)"* answered it: keep today's rule (D2). D2 is the later decision. A reading of 5.d that changes the registration algorithm is superseded. Nothing in today's algorithm *forbids* a domain-equal result anyway: when `rp_name` equals the host, it stores the registrable domain.
- **G1b M18** deferred "all normalization work" to "a future spec introducing a user-editable Display Name column, populated with today's computed value". This spec is that future spec, and it fulfils M18: the value is populated unchanged and is editable. The only part of M18 that it supersedes is the migration (D17).
- **G1b M1** (no border or outline for the white disc) is kept for the KeltKey chip. The favicon gets no border either; since D19–D21 it has no white disc at all (T7).
- **D11's example host.** Microsoft serves login.microsoft.com's icon from either `aadcdn.msftauth.net` (the brief's example) or `aadcdn.msauth.net`, with the same path; both were observed in successive requests. D11's rule, that cross-site icon hosts are allowed, does not depend on the host.

### 0.3 Design decisions (technical, made here)

| # | Decision | Section |
|---|---|---|
| T1 | **ICO is decoded by the platform: verified, no custom ICO parser.** AOSP `external/skia` builds `src/codec/SkIcoCodec.cpp` into `libskia`. `android/include/config/SkUserConfig.h` defines `SK_CODEC_DECODES_ICO`, and `SkCodec.cpp` then registers `SkIcoDecoder`. `SkIcoCodec` reports the **largest** embedded image as its dimensions, and it decodes both BMP and PNG entries. `BitmapFactory` decodes through this codec stack, so the fallback that D12 allows ("pick the largest ICO entry another way") is not needed. Device check 38 will confirm it on the Pixel 7 with real ICOs (github, amazon, microsoft: 6 entries, 128×128 max). If it does not, the contingency of §6.7 applies. | §6.7 |
| T2 | **A fixed User-Agent** `Dalvik/2.1.0 (Linux; U; Android)`. This is the platform's own UA format with the device model, OS version and build removed. Evidence from the sandbox: www.oracle.com answers `403` to `KeltKey` and to `Mozilla/5.0 KeltKey`, but `200` to a `Dalvik/…` UA, and every other site in the matrix behaves the same with either. The fixed UA exposes less than the default UA, which names the phone model and build. | §6.3 |
| T3 | **An application-lifetime `CoroutineScope(SupervisorJob() + Dispatchers.IO)`** in `AppContainer`, not WorkManager. It needs no new dependency. D9 asks for one best-effort attempt, and the accepted cost is that a process death mid-fetch leaves no icon. | §6.8 |
| T4 | **Column-targeted `UPDATE` queries** (`display_name`, `icon`), not `@Update` of the whole entity. A rename and a concurrently finishing icon fetch therefore cannot overwrite each other. | §4.2 |
| T5 | **The stored PNG is decoded in the ViewModel**, on `Dispatchers.IO`, into `CredentialItem.icon: ImageBitmap?`. Composables receive a ready bitmap and never decode on the main thread. | §8.1 |
| T6 | **`HeaderTrailing`** is a sealed type (`Chevron` or `Edit(onClick)`) that replaces `showChevron: Boolean`. A header has exactly one trailing control, so "both" and "a pencil in a list row" cannot be expressed. | §8.3 |
| T7 | **The favicon fills the chip, unclipped** (D19), `ContentScale.Fit`, `FilterQuality.Medium`. In the light theme nothing is drawn behind it (D20); in the dark theme a disc in `LocalContentColor` is drawn behind it with `drawBehind` (D21). The disc's radius is **0.5 dp** smaller than half the chip, so a round icon that exactly fills the square covers the disc's anti-aliased rim and no light hairline shows. Light or dark is `isSystemInDarkTheme()`, the same signal `KeltKeyTheme` uses. *(Amended; it was: the same white disc, the icon at 0.70 of the chip, `CircleShape` clip.)* | §8.2 |
| T8 | **HTML icon links:** match the `rel` token `icon`, which is how HTML defines an icon link: `rel` is a set of tokens. This covers both of D10's forms, `icon` and `shortcut icon`, and also github's `alternate icon`. Skip SVG, require HTTPS, de-duplicate, rank, and try **at most 3**. The ranking puts declared sizes ≥ 128 first (smallest first), then undeclared sizes, then declared sizes < 128 (largest first). | §6.6 |
| T9 | **A host policy for every hop:** `https`, no user-info, a host that contains a dot, and no IP literal. This is cheap hygiene against a site steering the phone to LAN addresses. Its limit: DNS that resolves to private addresses is not covered. The residual risk is accepted, because no response leaves the device. | §6.2 |
| T10 | **The detail top-bar title uses the stored name.** G1b M17's rules are otherwise unchanged: one line, ellipsized, never struck through. This follows from D4. | §8.4 |
| T11 | **The picker is untouched**, verified for D4. `KeltKeyCredentialProviderService.kt` and `CreatePasskeyActivity.kt` have no diff. | — |
| T12 | **Trim first, then check.** `String.trim()` is Kotlin's Unicode-aware trim, so U+00A0, U+2028 and U+2029 at the *ends* are trimmed as whitespace. *Inside* the name they are checked, and U+2028/U+2029 are rejected. U+200B and U+FEFF are not whitespace, so they are rejected anywhere. A pasted trailing newline is trimmed. The trim set is exactly Kotlin `Char.isWhitespace`. At the ends this includes the C0 whitespace controls U+0009–U+000D and U+001C–U+001F. U+0085 is not whitespace and is rejected anywhere. | §7 |
| T13 | **`DisplayNameRules` owns the editor rules.** The ViewModel's `setDisplayName` is the only write path for user names, and it re-checks before writing. The repository does not enforce D8, because registration legitimately stores names that D8 would reject (D2, D8 note). | §7, §9.3 |
| T14 | **The transport is `HttpsURLConnection`**, as `verification/DigitalAssetLinks.kt` already uses: manual redirects, no new dependency. | §6.3 |
| T15 | **Decode guards:** reject a source image whose longest side is under 16 px or whose sides exceed 4096 px. Use a power-of-two `inSampleSize` so the decoded bitmap stays under 256 px per side before the exact scale. This bounds the memory a crafted 32 KB image can cost. | §6.7 |
| T16 | **Budgets:** 30 s in total for one fetch, as an absolute monotonic deadline that is passed down to every request. Each request gets connect and read timeouts of `min(5 s, time left)`; 5 s is what `DigitalAssetLinks` uses. The deadline is enforced in three places: (a) before each request, (b) after every body chunk in `readAtMost`, and (c) by a watchdog that calls `disconnect()` on the connection when the deadline passes. (c) also covers a slow TLS handshake and slowly sent headers, which (b) cannot see. DNS resolution is the one part the app cannot bound. That residual is accepted because the fetch is background-only (D9). | §6.3, §6.5 |
| T17 | **`registrableDomain` in `NormalizedName.kt` becomes `internal`.** Its body is unchanged, so step 3 uses exactly the same logic (D10). | §4.4 |
| T18 | **`device-test.md` is needed** (D16). A JVM test cannot exercise the platform ICO decoder, the real network, the WAF behaviour per site, or the dialog's keyboard and rotation behaviour. | §11 |
| T19 | **`FaviconFetcher` is stateless and thread-safe.** The only instance is shared: `AppContainer` holds one, and two registrations a few seconds apart run `fetch` concurrently on `Dispatchers.IO`. All per-call state (the deadline, `tried`, `attempts`) therefore lives in a private per-call `Run` object that is created by `fetch` and never escapes it. `FaviconFetcher` has only `val` constructor properties, and `UrlConnectionHttpsGetter`'s one shared member is its thread-safe watchdog executor. | §6.5 |

## 1. Overview

The change has three parts.

**Data.** `CredentialEntity` gains `displayName: String` (`display_name TEXT NOT NULL`) and `icon: ByteArray?` (`icon BLOB`). `Authenticator.completeRegistration` fills `displayName` with `normalizedName(rpId, rpName)` and `icon` with `null`. After the response JSON is built, it hands `(credentialId, rpId)` to a `FaviconService`. The service runs a pure `FaviconFetcher` on an app-lifetime scope and writes the result with a single-column `UPDATE`.

**Favicon pipeline.** The new package `net.keltsch.keltkey.favicon` is split so that everything except the socket and the bitmap codec is plain Kotlin:

- `UrlPolicy`: the HTTPS and host rules, and URL resolution;
- `IconLinks`: HTML `<link>` extraction and ranking;
- `IconScaling`: the size arithmetic;
- `readAtMost`: the capped, deadline-checked body read;
- `FaviconFetcher`: the source order, the redirect loop, the caps and the budget. It is stateless (T19) and written against two interfaces, `HttpsGetter` and `IconDecoder`;
- `UrlConnectionHttpsGetter` and `BitmapIconDecoder`: the two Android-facing implementations of those interfaces.

**UI.** The ViewModel decodes stored PNGs into `CredentialItem.icon`. `CredentialHeader` reads `entity.displayName`, shows `CredentialIconChip`, and takes a `HeaderTrailing` (a chevron in the list, a pencil in the detail). The detail screen opens `DisplayNameDialog`, which checks the input live with `DisplayNameRules` and hands the raw text to `CredentialListViewModel.setDisplayName`. The ViewModel resolves it, applying the Default when the text is empty, and writes it.

## 2. Technology stack (locked)

Kotlin 2.4.21, Jetpack Compose (BOM 2026.09.00, Material 3, `material-icons-core`), Room 2.8.5 with KSP and schema export, kotlinx-coroutines 1.11.0, `java.net.HttpsURLConnection` and `java.net.URI`, `android.graphics.BitmapFactory` and `Bitmap.compress(PNG)`, and `java.util.regex` through Kotlin `Regex`. Tests run with JUnit 4.13.2 on the JVM. **No new dependencies:** no OkHttp, Coil, jsoup, WorkManager or Robolectric.

## 3. Files

| File | Change | § |
|---|---|---|
| `data/CredentialEntity.kt` | adds `displayName` and `icon` | 4.1 |
| `data/CredentialDao.kt` | adds `updateDisplayName` and `updateIcon` | 4.2 |
| `data/CredentialRepository.kt` | adds `setDisplayName` and `setIcon` | 4.2 |
| `data/KeltKeyDatabase.kt` | KDoc only | 4.3 |
| `app/schemas/net.keltsch.keltkey.data.KeltKeyDatabase/1.json` | regenerated by the build, never hand-edited | 4.3 |
| `data/NormalizedName.kt` | KDoc; `registrableDomain` becomes `internal` | 4.4 |
| `data/DisplayNameRules.kt` | **new** | 7 |
| `authenticator/Authenticator.kt` | `displayName`/`icon` in the row; starts the fetch; new constructor parameter | 5 |
| `AppContainer.kt` | app scope, favicon wiring | 5, 6.8 |
| `favicon/UrlPolicy.kt`, `IconLinks.kt`, `IconScaling.kt`, `ReadAtMost.kt`, `FaviconFetcher.kt`, `HttpsGetter.kt`, `IconDecoder.kt` | **new**, pure | 6 |
| `favicon/UrlConnectionHttpsGetter.kt`, `BitmapIconDecoder.kt`, `FaviconService.kt` | **new**, Android | 6 |
| `ui/credentials/CredentialListViewModel.kt` | `CredentialItem.icon`, `setDisplayName` | 8.1 |
| `ui/credentials/CredentialHeader.kt` | `CredentialIconChip`, `HeaderTrailing`, the stored name | 8.2, 8.3 |
| `ui/credentials/CredentialDetailScreen.kt` | title, pencil, dialog hosting, `onRename` | 8.4 |
| `ui/credentials/DisplayNameDialog.kt` | **new** | 8.4 |
| `ui/credentials/CredentialListScreen.kt` | `HeaderTrailing.Chevron` | 8.3 |
| `ui/credentials/CredentialsRoute.kt`, `ui/MainActivity.kt` | pass `onRename` through | 8.5 |
| `res/values/strings.xml` | new strings | 8.6 |
| `AndroidManifest.xml` | permission comment | 11 |
| `README.md`, `ROADMAP.md` | text, checks 37–43 | 11 |
| tests (see §10) | new tests; `NormalizedNameTest` helper | 10 |
| `.kiro/specs/favicon-display-name/device-test.md` | written with `tasks.md` | 11 |

These files are **not** changed: `provider/*`, `webauthn/*`, `verification/*`, `keystore/*`, and `PillExplanation.kt`.

## 4. Data layer

### 4.1 Entity

The two fields are appended after `attestation`, so the `createSql` column order is the old order plus two:

```kotlin
    /** Attestation tag computed at registration (design §8.1). */
    @ColumnInfo(name = "attestation") val attestation: AttestationTag,
    /**
     * The site label shown as the header's top line (favicon-display-name D1). Set at registration
     * to normalizedName(rpId, rpName) (D2); changed only by the detail screen's editor (D8).
     * Not WebAuthn's user.displayName, which is [userDisplayName].
     */
    @ColumnInfo(name = "display_name") val displayName: String,
    /** Site favicon as PNG bytes, at most 128×128 px (D12); null = none, show the KeltKey chip. */
    @ColumnInfo(name = "icon") val icon: ByteArray?,
```

There are no default values. Every construction site names both fields: `Authenticator` and the `NormalizedNameTest` helper.

### 4.2 DAO and repository (T4)

```kotlin
@Query("UPDATE credentials SET display_name = :name WHERE credential_id = :id")
suspend fun updateDisplayName(id: String, name: String): Int

@Query("UPDATE credentials SET icon = :png WHERE credential_id = :id")
suspend fun updateIcon(id: String, png: ByteArray): Int
```

`CredentialRepository` gains `suspend fun setDisplayName(id: String, name: String): Int` and `suspend fun setIcon(id: String, png: ByteArray): Int`, which delegate directly. Each returns the number of updated rows, where 0 means the row is gone. Neither validates (T13). `observeAll()` emits again after either update, so the list and the detail screen refresh without further code. `insertReplacing`, `delete`, the queries and the sort order are unchanged.

### 4.3 Database and schema (D17)

`@Database(version = 1, exportSchema = true)` is unchanged. The KDoc becomes:

> Version 1 was redefined without a version bump, by maintainer decision, in goal 3a (`credentials.attestation`) and again in favicon-display-name (`display_name`, `icon`). Builds before the latter must be uninstalled first.

The implementer runs `./gradlew assembleDebug`, and Room's Gradle plugin rewrites `1.json` in place. It keeps `"version": 1`, gains `` `display_name` TEXT NOT NULL `` and a nullable `` `icon` BLOB ``, and gets a new identity hash, different from `47a016a4bf02cf97efcee96f52f28117`. `git status --porcelain app/schemas` must show only ` M …/1.json`.

Installing over an older build is not supported. Room then throws `IllegalStateException` (identity-hash mismatch) on the first database access, the same consequence the 3a design documented. The crash is deliberately not caught: nothing could recover the old rows, and uninstalling first is the procedure (README note, device-test prerequisite).

### 4.4 `NormalizedName.kt`

The algorithm is byte-for-byte unchanged (D2). There are two edits:

- The KDoc of `normalizedName` changes from "Display only: never stored, never sent, never used for lookup" to: "The site label computed once at registration and stored as `display_name` (favicon-display-name D2), and the value the name editor's *Default* stores (D8). Never computed live for display, never sent, never used for lookup."
- `private fun registrableDomain` becomes `internal fun registrableDomain`, with a KDoc line: "Also step 3 of the favicon fetch (favicon-display-name D10)." (T17)

`fun CredentialEntity.normalizedName()` stays. `DisplayNameRules.resolve` uses the two-argument form.

## 5. Registration hook (`Authenticator.kt`)

The constructor gains `private val favicons: FaviconService`, and `AppContainer` passes `faviconService`. In `completeRegistration`:

```kotlin
val rpName = prepared.options.rpName ?: prepared.client.rpId
val row = CredentialEntity(
    …,
    rpId = prepared.client.rpId,
    rpName = rpName,
    …,
    attestation = tag,
    displayName = normalizedName(prepared.client.rpId, rpName),   // D2: the exact stored rp_id/rp_name
    icon = null,                                                   // filled in later, maybe (D9)
)
… insertReplacing inside NonCancellable, as today …
Log.i(TAG, "Authenticator: registered …")                         // unchanged
val json = ResponseJson.registration(…)                           // unchanged arguments
startFaviconFetch(credentialId, row.rpId)                         // after commit and JSON (D9)
json
```

```kotlin
/** Fire-and-forget (D9): never throws into registration, never awaited. */
private fun startFaviconFetch(credentialId: String, rpId: String) {
    try {
        favicons.fetchAfterRegistration(credentialId, rpId)
    } catch (e: Exception) {
        Log.w(TAG, "Authenticator: could not start favicon fetch for $rpId", e)
    }
}
```

The fetch starts only after a successful commit, because an earlier failure throws past it. It also starts only after the response JSON exists, so it can affect neither the stored row (beyond the later `UPDATE`) nor the response. `fetchAfterRegistration` only calls `scope.launch`, which returns at once, so no work is added to the registration path. `rpId` has already passed `RpIdValidator`: lower-case, at least two labels, not IPv4.

## 6. Favicon pipeline (`net.keltsch.keltkey.favicon`)

### 6.1 Interfaces and result types (pure)

```kotlin
/** The one clock of the favicon pipeline: monotonic milliseconds. Deadlines are values of this clock. */
internal val monotonicMillis: () -> Long = { System.nanoTime() / 1_000_000 }

/** One HTTPS GET, no redirect following. Blocking; called on Dispatchers.IO. Must be thread-safe. */
fun interface HttpsGetter {
    /**
     * [truncate]: true → return at most the first [maxBytes]; false → a larger body is [HttpResponse.TooLarge].
     * [deadlineMillis]: absolute, in [monotonicMillis]. Past it the request is abandoned with
     * HttpResponse.Error(TIME_BUDGET) (T16).
     */
    fun get(url: URI, maxBytes: Int, truncate: Boolean, deadlineMillis: Long): HttpResponse
}

const val TIME_BUDGET = "TimeBudget"

sealed interface HttpResponse {
    class Ok(val body: ByteArray) : HttpResponse
    class Redirect(val location: String?) : HttpResponse          // 301, 302, 303, 307, 308
    class Status(val code: Int) : HttpResponse                     // every other non-200
    data object TooLarge : HttpResponse
    class Error(val kind: String) : HttpResponse                   // TIME_BUDGET, or exception simple name, e.g. "UnknownHostException"
}

/** Raw image bytes → PNG at most 128×128, or null if not decodable / not acceptable. */
fun interface IconDecoder { fun decode(bytes: ByteArray): DecodedIcon? }
class DecodedIcon(val png: ByteArray, val width: Int, val height: Int)

enum class Source { FAVICON_ICO, HTML_LINK, REGISTRABLE_ICO }
class Attempt(val source: Source, val host: String, val reason: String)   // hosts only, never paths or queries
sealed interface FaviconOutcome {
    class Found(val icon: DecodedIcon, val source: Source) : FaviconOutcome
    class NotFound(val attempts: List<Attempt>) : FaviconOutcome
}
```

### 6.2 `UrlPolicy` (D11, T9)

```kotlin
internal object UrlPolicy {
    /** https, no user-info, a host with a dot, no IPv4/IPv6 literal. Applied to EVERY hop. */
    fun allowed(uri: URI): Boolean
    /** java.net.URI resolution (RFC 2396) with two RFC 3986 corrections, fragment dropped.
     *  Null if ref or the result cannot be parsed. See the rules below. */
    fun resolve(base: URI, ref: String): URI?
    fun favicon(host: String): URI = URI("https", host, "/favicon.ico", null)
    fun root(host: String): URI = URI("https", host, "/", null)
}
```

The host rules:

- `uri.host` must be non-null. `java.net.URI` gives `null` for hosts that are not valid DNS names, such as hosts with underscores, and those are rejected.
- The host must not contain `:` and must not start with `[` (IPv6).
- At least one label must contain something other than digits (IPv4). This is the same test `RpIdValidator` applies.
- The host must contain a `.`.
- Any port is allowed: `www.bahn.de:443` is a real redirect target.
- Scheme comparison ignores case.

The `resolve` rules, in order:

1. **Empty base path.** If `base.rawPath` is empty, the base is first rebuilt with path `/`. Some `java.net.URI` versions would otherwise glue `x.png` onto the host. JDK 25 already gives `https://a.com/x.png`, but Android's libcore is not guaranteed to.
2. **Query-only ref.** A ref that starts with `?` resolves as RFC 3986 says: scheme, authority and path of the base, plus the ref's query. It is built as the string `"${scheme}://${rawAuthority}${rawPath}$ref"` and then parsed. `java.net.URI.resolve` would follow RFC 2396 and drop the last path segment: `https://a.com/dir/page` + `?q=1` would become `https://a.com/dir/?q=1`, where RFC 3986 gives `https://a.com/dir/page?q=1`.
3. **Every other ref** goes through `base.resolve(URI(ref))`. This covers absolute and protocol-relative (`//cdn…`) refs, absolute and relative paths, and `..` segments.
4. **The fragment is dropped** from the result, which is rebuilt without it. A fragment is never sent, and this way `tried` (§6.5) compares the URLs that are actually requested.
5. **Parse errors give `null`.** A ref or `Location` that cannot be parsed returns `null`, for example one with an unescaped space or `|`. `URI(String)` throws `URISyntaxException` and `URI.resolve(String)` throws `IllegalArgumentException`, and both are caught. For a `Location`, `null` makes that source fail with "bad Location" (§6.4). For a `<link href>`, `null` drops that candidate (§6.6). Nothing is percent-encoded or repaired.

### 6.3 `UrlConnectionHttpsGetter` (T2, T14)

```kotlin
class UrlConnectionHttpsGetter(private val clock: () -> Long = monotonicMillis) : HttpsGetter {
    /** Shared by all requests; thread-safe (T19). One daemon thread, so it never keeps the process alive. */
    private val watchdog: ScheduledExecutorService =
        ScheduledThreadPoolExecutor(1) { r -> Thread(r, "KeltKey-favicon-watchdog").apply { isDaemon = true } }
            .apply { removeOnCancelPolicy = true } // a cancelled kill task does not hold its connection until the deadline

    override fun get(url: URI, maxBytes: Int, truncate: Boolean, deadlineMillis: Long): HttpResponse
}
```

`get` mirrors `DigitalAssetLinks.fetch`:

1. `val left = deadlineMillis - clock()`. If `left <= 0`, return `Error(TIME_BUDGET)` without connecting.
2. `url.toURL().openConnection() as? HttpsURLConnection`. Any other connection type gives `Error("NotHttps")`.
3. `connectTimeout = readTimeout = min(5_000, left).toInt().coerceAtLeast(1)`. The `coerceAtLeast(1)` matters because 0 would mean "no timeout". Also set `instanceFollowRedirects = false` and `useCaches = false`.
4. `setRequestProperty("User-Agent", "Dalvik/2.1.0 (Linux; U; Android)")`. The app installs no `CookieHandler`, so no cookies are sent or stored.
5. **Watchdog:** `val kill = watchdog.schedule({ conn.disconnect() }, left, MILLISECONDS)`. Android's `HttpURLConnection` is OkHttp-backed, and there `disconnect()` from another thread closes the socket. A blocked TLS handshake, header read or body read then throws an `IOException`. `disconnect()` before the socket exists has no effect, which is why DNS is not bounded (T16).
6. Status 301/302/303/307/308 gives `Redirect(getHeaderField("Location"))`. A status other than 200 gives `Status(code)`, and the body is not read. This matters for account.rewe.de, whose 403 page is 251 KB.
7. When `!truncate && contentLengthLong > maxBytes`, the result is `TooLarge` before anything is read. This is only an early exit: with transparent gzip the length is unknown (-1), so the read cap is the authority.
8. The body is read with `readAtMost(input, maxBytes, truncate, deadlineMillis, clock)` (below). `Bytes` becomes `Ok`, `TooLarge` becomes `TooLarge`, and `TimeBudget` becomes `Error(TIME_BUDGET)`.
9. `catch (e: Exception)`: if `clock() >= deadlineMillis`, the result is `Error(TIME_BUDGET)`, because the watchdog's disconnect surfaces as a `SocketException`. Otherwise it is `Error(e.javaClass.simpleName)`.
10. `finally`: `kill.cancel(false)`, then `conn.disconnect()`.

Nothing in this class logs. `FaviconService` logs the outcome once. Certificate validation is the platform default. Cleartext is already blocked for targetSdk 37, and `UrlPolicy` rejects `http` before any connection is opened.

**`favicon/ReadAtMost.kt`** is pure and has no `android.*` imports:

```kotlin
internal sealed interface ReadResult {
    class Bytes(val bytes: ByteArray) : ReadResult
    data object TooLarge : ReadResult
    data object TimeBudget : ReadResult
}

/**
 * Reads [input] in chunks of up to 8 KB, as DigitalAssetLinks does.
 * truncate = true:  never requests more than [maxBytes] in total; at [maxBytes] it stops and returns Bytes.
 * truncate = false: reads up to maxBytes + 1 bytes; byte maxBytes + 1 arriving → TooLarge.
 * After every read() call, including one that returned 0 bytes: clock() >= deadlineMillis → TimeBudget.
 * End of stream → Bytes (possibly empty). IOException propagates to the caller.
 */
internal fun readAtMost(input: InputStream, maxBytes: Int, truncate: Boolean,
                        deadlineMillis: Long, clock: () -> Long): ReadResult
```

With `truncate`, each `read(buf, 0, n)` asks for `n = min(8192, maxBytes - total)`, so the 64 KB HTML read (D10) never consumes a byte past 64 KB. When `truncate` is off, the one extra byte is the only way to tell "exactly 32 KB" from "more" without trusting `Content-Length`. The deadline check after each chunk is what the JVM test can cover. The watchdog (step 5) is the hard bound for a single `read()` that blocks.

### 6.4 Redirect loop (`FaviconFetcher.Run.follow`)

```kotlin
private sealed interface Fetched { class Body(val bytes: ByteArray, val url: URI) : Fetched; class Failed(val reason: String) : Fetched }

// member of the per-call Run (§6.5): `deadline` is Run's, `http`/`clock` are the outer FaviconFetcher's
fun follow(start: URI, maxBytes: Int, truncate: Boolean): Fetched {
    var url = start
    var redirects = 0
    while (true) {
        if (!UrlPolicy.allowed(url)) return Failed(if (url.scheme.equals("https", true)) "not allowed" else "not https")
        if (clock() >= deadline) return Failed("time budget")
        when (val r = http.get(url, maxBytes, truncate, deadline)) {
            is HttpResponse.Ok -> return Body(r.body, url)            // url = final URL, the base for links
            is HttpResponse.Redirect -> {
                if (redirects == MAX_REDIRECTS) return Failed("too many redirects")   // MAX_REDIRECTS = 5
                url = r.location?.trim()?.takeIf { it.isNotEmpty() }?.let { UrlPolicy.resolve(url, it) } ?: return Failed("bad Location")
                redirects++
            }
            is HttpResponse.Status -> return Failed("HTTP ${r.code}")
            HttpResponse.TooLarge -> return Failed("too large")
            is HttpResponse.Error -> return Failed(r.kind)
        }
    }
}
```

At most 5 redirects means at most 6 requests per chain, and the 6th `Redirect` fails. The policy check runs on every hop, before its request, so an `http:` Location is never connected to. A relative `Location` resolves against the current URL, and an unparsable one gives "bad Location" (§6.2 rule 5). `Error(TIME_BUDGET)` from the getter is recorded as "TimeBudget", and every later `follow` of the same run then stops at the `clock() >= deadline` check without a request.

### 6.5 `FaviconFetcher.fetch(rpId)`: order, stop rule, budget, per-call state (D10, T16, T19)

```kotlin
/** Thread-safe: holds no mutable state; every call gets its own [Run] (T19). */
class FaviconFetcher(
    private val http: HttpsGetter,
    private val decoder: IconDecoder,
    private val clock: () -> Long = monotonicMillis,
) {
    /** Blocking. Never throws for network or content reasons. */
    fun fetch(rpId: String): FaviconOutcome = Run(clock() + BUDGET_MS).fetch(rpId)

    /** One fetch's state. Created per call, never stored, never shared. */
    private inner class Run(val deadline: Long) {
        val tried = HashSet<String>()          // start URLs of tryIcon calls only (not redirect hops, not the HTML root)
        val attempts = ArrayList<Attempt>()
        fun fetch(rpId: String): FaviconOutcome { /* steps 1–3 below */ }
        fun tryIcon(source: Source, url: URI): DecodedIcon? { /* below */ }
        fun follow(start: URI, maxBytes: Int, truncate: Boolean): Fetched { /* §6.4 */ }
    }

    companion object {
        const val BUDGET_MS = 30_000L; const val MAX_REDIRECTS = 5
        const val HTML_MAX = 64 * 1024; const val ICON_MAX = 32 * 1024; const val MAX_LINK_CANDIDATES = 3
    }
}
```

`Run.fetch(rpId)`:

1. `tryIcon(FAVICON_ICO, UrlPolicy.favicon(rpId))`.
2. `follow(UrlPolicy.root(rpId), HTML_MAX, truncate = true)`. On `Body`, the candidates are `IconLinks.extract(String(bytes, UTF_8), body.url).filter { it.toString() !in tried }.take(MAX_LINK_CANDIDATES)`, and `tryIcon(HTML_LINK, it)` runs for each in rank order (T8). Filtering *before* `take` means that a `<link href="/favicon.ico">` which step 1 already tried does not use up one of the three slots. On `Failed`, the reason is recorded under `HTML_LINK`.
3. `val reg = registrableDomain(rpId)`; `if (reg != rpId) tryIcon(REGISTRABLE_ICO, UrlPolicy.favicon(reg))`.

It returns `Found` from the first `tryIcon` that decodes, and `NotFound(attempts)` after all three steps. `tryIcon(source, url)`:

- If `url.toString()` is already in `tried`, it records "already tried" and returns `null` without a request. After the step 2 filter, this can still happen in step 3, when a page linked `https://<registrable domain>/favicon.ico`.
- Otherwise it adds the URL to `tried` and runs `follow(url, ICON_MAX, truncate = false)`.
- On `Body`, it calls `decoder.decode(bytes)`, and `null` records "undecodable". On `Failed`, it records the reason.

The HTML is decoded as UTF-8 with replacement, so malformed bytes and a character cut by the 64 KB truncation are harmless. The content type is ignored: webauthn.io declares `type="image/x-icon"` for a PNG, and the decoder decides.

**The time bound (T16).** A fetch starts no request after its 30 s deadline (§6.4). A request in flight is abandoned at the deadline: a body read stops at its next chunk (`readAtMost`), and the watchdog's `disconnect()` ends a blocked handshake, header read or single `read()`. With timeouts clamped to the time left, each request also ends by itself by the deadline. So a fetch ends about 30 s after it starts, plus a little scheduling slack. The exception is DNS resolution, which neither `connectTimeout` nor `disconnect()` covers and which the platform resolver bounds. This residual is accepted because the fetch is background-only and never awaited (D9). `fetch` never throws for network or content reasons; a bug would surface as an exception, which `FaviconService` catches.

### 6.6 `IconLinks.extract(html, base): List<URI>` (D10 step 2, T8)

1. Remove HTML comments: each `<!--` up to the first `-->` after it. An unterminated `<!--` drops the rest of the input. This is a linear `indexOf` loop, not the regex `<!--[\s\S]*?-->`, which is quadratic on input with many unclosed openers (code review).
2. Find tags as `<link\b[^>]*>` would, ignoring ASCII case, with a linear `indexOf` scan that stops at the first `<link` with no closing `>`. Parse attributes with `([^\s"'=<>/]+)(?:\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+)))?`. Names are compared lower-case, and the first occurrence of a name wins.
3. Keep a tag iff its `rel` value, split on ASCII whitespace and lower-cased, contains the token **`icon`**. This accepts `icon`, `shortcut icon` and `alternate icon` (github), and rejects `apple-touch-icon`, `mask-icon` and `fluid-icon`.
4. `href`: entity-decode `&amp; &quot; &#39; &#x27; &apos; &lt; &gt;` in **one pass** with `Regex("&(amp|quot|#39|#x27|apos|lt|gt);")`, so `&amp;amp;` becomes `&amp;` (no double decode), trim ASCII whitespace, and skip the tag if the result is empty. **SVG skip:** `type` (trimmed, lower-case) is `image/svg+xml`, or the path of the resolved URI ends in `.svg` (ignoring case).
5. Resolve with `UrlPolicy.resolve(base, href)`, then keep only URIs that pass `UrlPolicy.allowed`. This drops `data:`, `http:` and IP literals before they use up a candidate slot.
6. `sizes`: the value is split on ASCII whitespace, and each token is tested with `Regex("(\\d{1,5})[xX](\\d{1,5})").matchEntire(token)`, a whole-token match. Each matching token contributes `max(w, h)`, and the declared size is the largest of these. `any`, a missing attribute, or a value with no matching token means *unknown*. `16x16x` and `x32` do not match.
7. Rank with a stable sort: group 0 is known sizes ≥ 128 in ascending order; group 1 is unknown sizes in document order; group 2 is known sizes < 128 in descending order. An unknown size ranks above a declared small one, because it is typically a multi-size `.ico` or a site's main icon. De-duplicate by `toString()`, keeping the first. The **full** ranked, de-duplicated list is returned. The cap of 3 is applied by `FaviconFetcher` after it filters out URLs already tried (§6.5).

`<base href>` is not honoured; links resolve against the final URL after redirects, which is required for login.microsoft.com, which ends on login.microsoftonline.com. Web app manifests are not read. This tag parsing has two known limits, both accepted because no site in §6.9 hits them:

- A `>` inside a quoted attribute value cuts the tag. A real `<link rel=icon>` has no such value.
- In an *unquoted* value directly followed by a self-closing `/>`, as in `href=/favicon.ico/>`, the slash becomes part of the value (`/favicon.ico/`). That candidate then most likely fails with a 404 and the next one is tried. Quoted values, and unquoted ones followed by a space, are unaffected.

### 6.7 Decoding and scaling (D12, T1, T15)

`IconScaling`, pure:

```kotlin
internal object IconScaling {
    const val MAX_STORED = 128; const val MIN_LONGEST = 16; const val MAX_SOURCE = 4096
    fun acceptable(w: Int, h: Int): Boolean = w > 0 && h > 0 && maxOf(w, h) >= MIN_LONGEST && w <= MAX_SOURCE && h <= MAX_SOURCE
    /** Largest power of two s with maxOf(w, h) / s ≥ MAX_STORED (1 if the image is smaller), so the decoded longest side is in [128, 256). */
    fun sampleSize(w: Int, h: Int): Int
    /** Fit within 128×128, aspect kept, never upscaled; each side ≥ 1, rounded half-up. */
    fun targetSize(w: Int, h: Int): Pair<Int, Int>
}
```

Examples: 256×256 → sample 2 → 128×128; 200×100 → sample 1 → 128×64; 16×16 → 16×16; 4096×4096 → sample 32 → 128×128.

`BitmapIconDecoder : IconDecoder`, Android:

1. `BitmapFactory.decodeByteArray(bytes, 0, n, Options().apply { inJustDecodeBounds = true })`. For an ICO, `outWidth`/`outHeight` are those of the largest entry (T1). If `!IconScaling.acceptable(...)`, return `null`.
2. Decode with `inSampleSize = sampleSize(w, h)` and `inPreferredConfig = ARGB_8888`. A `null` result means `null`.
3. `targetSize` of the decoded bitmap. If it differs, apply `Bitmap.createScaledBitmap(decoded, tw, th, /*filter=*/true)`.
4. `compress(Bitmap.CompressFormat.PNG, 100, out)`. A `false` result means `null`. Recycle the intermediate bitmaps.
5. `catch (e: RuntimeException)` gives `null`. Nothing here logs.

Whatever `BitmapFactory` decodes is accepted: PNG and ICO as required, and GIF, JPEG, WebP and BMP as well. SVG never decodes, which is why `IconLinks` skips it up front.

**Contingency, specified in advance, used only if device check 38 shows that the platform does not decode ICO** (T1 makes this unlikely). A pure `IcoDirectory.largestEntry(bytes)` would handle the ICO case:

- It recognises an ICO by the header `00 00 01 00` and reads the 16-byte directory entries, where a size byte of 0 means 256.
- It picks the entry with the largest width × height, then the highest bit count, and checks that the offset and length fall inside the buffer.
- A PNG entry (signature `89 50 4E 47`) passes its bytes to step 1 above.
- A BMP/DIB entry is wrapped into a BMP file for `BitmapFactory`'s BMP codec: a 14-byte `BITMAPFILEHEADER` is prepended, and `biHeight` is halved to drop the AND mask. 32-bpp alpha survives this; the 1-bpp AND-mask transparency of older ICOs is lost.

`BitmapIconDecoder` would call it only when the direct decode of an ICO-signature buffer returns `null`. The parser would get a JVM unit test with handcrafted ICO bytes. This is a fully specified fallback, not an open design choice. `IcoDirectory` is not implemented in this spec's tasks. If check 38 fails, a follow-up task adds it, and `BitmapIconDecoder` falls back to it.

### 6.8 `FaviconService` and wiring (T3)

```kotlin
class FaviconService(
    private val fetcher: FaviconFetcher,
    private val repository: CredentialRepository,
    private val scope: CoroutineScope,
) {
    fun fetchAfterRegistration(credentialId: String, rpId: String) {
        scope.launch {
            try {
                when (val o = fetcher.fetch(rpId)) {
                    is FaviconOutcome.Found ->
                        if (repository.setIcon(credentialId, o.icon.png) == 0) {
                            Log.i(TAG, "Favicon: ${credentialId.take(8)} gone; icon for $rpId discarded")
                        } else {
                            Log.i(TAG, "Favicon: $rpId from ${o.source}, ${o.icon.width}x${o.icon.height}, ${o.icon.png.size} B")
                        }
                    is FaviconOutcome.NotFound ->
                        Log.i(TAG, "Favicon: none for $rpId: " + o.attempts.joinToString { "${it.source}@${it.host}: ${it.reason}" })
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Favicon: fetch for $rpId failed", e)
            }
        }
    }
}
```

`AppContainer` wires it:

```kotlin
/** App-lifetime background work (favicon fetch). Never cancelled; dies with the process. */
private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
val faviconService: FaviconService by lazy {
    FaviconService(FaviconFetcher(UrlConnectionHttpsGetter(), BitmapIconDecoder()), repository, appScope)
}
val authenticator: Authenticator by lazy { Authenticator(appContext, keyStore, repository, settings, faviconService) }
```

Logging is at INFO for both outcomes, because a missing favicon is expected and is not a fault. WARN is used only for an unexpected exception. Hosts are logged, never paths or queries: Microsoft's redirect URL carries a nonce and request IDs. The rpId is already logged by the registration line.

### 6.9 Expected outcomes for the maintainer's sites

These were measured from the sandbox with the T2 user agent. The device check (AC15) re-runs them on the phone.

| rpId | Step 1 | Step 2 | Step 3 | Expected |
|---|---|---|---|---|
| amazon.de, github.com, google.com, www.paypal.com | 200 ICO (5–15 KB; some after 1 redirect) | — | — | icon, step 1 |
| godaddy.com | 2 redirects, cross-site to img6.wsimg.com, 15 KB ICO | — | — | icon, step 1 |
| accounts.bahn.de / account.rewe.de | 403 | 403 | bahn.de / rewe.de → www.…:443 or www.…, 5.4 KB ICO | icon, step 3 |
| login.microsoft.com | 404 | 2 redirects to login.microsoftonline.com; `shortcut icon` → aadcdn.msftauth.net / aadcdn.msauth.net ICO, 17 KB, 6 entries, max 128; link at ≈57 KB of the 64 KB read; if the page grows, step 3 (microsoft.com) is the expected fallback | (microsoft.com would work) | icon, step 2 (or step 3) |
| webauthn.io | 404 | `/static/images/favicon.png`, 128×128, 9.7 KB | skipped (= rpId) | icon, step 2 |
| oraclecloud.com | redirects to www.oracle.com/cloud/ HTML, 85 KB → too large | 2 redirects; links 32, 128, 192 → **128** first, 5.4 KB PNG | skipped (= rpId) | icon, step 2 (UA-dependent, T2) |

All the expected icons are under the 32 KB cap.

## 7. Display-name rules (`data/DisplayNameRules.kt`, D8, T12, T13)

```kotlin
const val MAX_DISPLAY_NAME = 64

sealed interface DisplayNameCheck {
    data object UseDefault : DisplayNameCheck                    // trimmed input empty → button "Default"
    data class Valid(val name: String) : DisplayNameCheck        // the trimmed name
    data class TooLong(val length: Int) : DisplayNameCheck
    data object ForbiddenCharacter : DisplayNameCheck
}

/**
 * The editor's rules (favicon-display-name D8). Deliberately separate from NormalizedName's
 * registration-time rules: do not "align" them (D2, D8 note).
 */
object DisplayNameRules {
    private val CANDIDATES = Regex("[\\p{Cc}\\p{Cf}\\u2028\\u2029]")   // same idiom as NormalizedName
    private val ALLOWED_JOINERS = setOf("\u200C", "\u200D")           // ZWNJ, ZWJ (5.b (ii))

    fun check(input: String): DisplayNameCheck {
        val name = input.trim()                                         // Kotlin Unicode trim (T12)
        if (name.isEmpty()) return DisplayNameCheck.UseDefault
        if (CANDIDATES.findAll(name).any { it.value !in ALLOWED_JOINERS }) return DisplayNameCheck.ForbiddenCharacter
        if (name.length > MAX_DISPLAY_NAME) return DisplayNameCheck.TooLong(name.length)
        return DisplayNameCheck.Valid(name)
    }

    /** The value to store, or null if invalid. Empty → the Default, normalizedName(rpId, rpName). */
    fun resolve(input: String, rpId: String, rpName: String): String? = when (val c = check(input)) {
        DisplayNameCheck.UseDefault -> normalizedName(rpId, rpName)
        is DisplayNameCheck.Valid -> c.name
        else -> null
    }
}
```

The character test avoids regex set intersection (`&&`). It uses the same `Regex` idiom as `NormalizedName`, which behaves identically on the JVM and in Android's ICU regex, and it matches code points, so a supplementary `\p{Cf}` such as U+E0001 is found. The order is trim, then forbidden characters, then length. When an input is both too long and contains a forbidden character, the forbidden character is reported, because it is the invisible problem. A stored Default may be longer than 64 units (a long registrable domain). That is legitimate (D2): the editor then shows *TooLong* for the prefilled text until the user shortens it or cancels.

## 8. UI

### 8.1 `CredentialItem` and the ViewModel (T5)

```kotlin
class CredentialItem(val entity: CredentialEntity, val hasKey: Boolean, val icon: ImageBitmap?)
```

In `items`, inside the existing `map` on `Dispatchers.IO`: `icon = entity.icon?.let(::decodeIcon)`, with

```kotlin
private fun decodeIcon(png: ByteArray): ImageBitmap? =
    try { BitmapFactory.decodeByteArray(png, 0, png.size)?.asImageBitmap() } catch (e: RuntimeException) { null }
```

A corrupt blob gives `null`, which shows the KeltKey chip. It is not logged, because it would repeat on every emission. Re-decoding on each emission is cheap: each blob is at most 128×128 and the list holds a few dozen rows.

```kotlin
/** The only write path for user-entered names (T13). [input] is the raw field text. */
fun setDisplayName(entity: CredentialEntity, input: String) {
    viewModelScope.launch(Dispatchers.IO) {
        val name = DisplayNameRules.resolve(input, entity.rpId, entity.rpName)
        if (name == null) { Log.w(TAG, "rename refused: input violates the name rules"); return@launch }
        try {
            if (repository.setDisplayName(entity.credentialId, name) == 0) Log.i(TAG, "rename: ${entity.credentialId.take(8)} gone")
        } catch (e: Exception) {
            Log.w(TAG, "rename of ${entity.credentialId.take(8)} failed", e)
        }
    }
}
```

The text the user typed is never logged.

### 8.2 `CredentialIconChip` (D14, D19–D22, T7)

In `CredentialHeader.kt`, next to `KeltKeyIconChip`, which stays unchanged (D22):

```kotlin
/** The dark-theme disc's radius is this much smaller than the icon's half-size (no light hairline). */
private val DISC_INSET = 0.5.dp

@Composable
fun CredentialIconChip(icon: ImageBitmap?, size: Dp, modifier: Modifier = Modifier) {
    if (icon == null) return KeltKeyIconChip(size, modifier)
    // The card's text colour (Card sets LocalContentColor to onSurface), so the disc matches the name.
    val disc = if (isSystemInDarkTheme()) LocalContentColor.current else null
    Image(
        icon,
        contentDescription = null,
        modifier = modifier
            .size(size)
            .then(
                if (disc == null) Modifier
                else Modifier.drawBehind {
                    drawCircle(disc, radius = this.size.minDimension / 2 - DISC_INSET.toPx())
                },
            ),
        contentScale = ContentScale.Fit,
        filterQuality = FilterQuality.Medium,
    )
}
```

The chip has the same size (`headerIconSize()`) and position as the KeltKey chip, so rows with and without a favicon line up. The icon is not clipped: a square icon covers the dark-theme disc completely (the disc only touches the square at the middle of each side), a round one covers it as far as it reaches, and an odd shape may reach past it (D19). The stored PNG is never upscaled; a 16–48 px icon is enlarged for display only. Known limits, both observations rather than defects: an icon that is entirely light on a transparent background is weak on the light card (light theme) and on the light disc (dark theme); and a mid-tone icon's parts outside the disc meet the dark card directly.

### 8.3 `CredentialHeader` (D4, D5, D7, T6)

```kotlin
sealed interface HeaderTrailing {
    data object Chevron : HeaderTrailing
    class Edit(val onClick: () -> Unit) : HeaderTrailing
}

@Composable
fun CredentialHeader(item: CredentialItem, trailing: HeaderTrailing, modifier: Modifier = Modifier)
```

- `val name = entity.displayName` replaces `entity.normalizedName()`, and the `normalizedName` import goes. `brokenCue`, `nameA11y`, the markers, ellipsizing and the account line are unchanged, so they now wrap the stored name (D7).
- `KeltKeyIconChip(headerIconSize())` becomes `CredentialIconChip(item.icon, headerIconSize())`.
- The trailing slot:
  - `Chevron` is today's `Icon(KeyboardArrowRight, open_details, Modifier.align(CenterVertically))`, unchanged.
  - `Edit` is `IconButton(onClick, Modifier.align(Alignment.CenterVertically)) { Icon(Icons.Filled.Edit, stringResource(R.string.edit_name)) }`. It sits in the same slot as the chevron (D5). It has a 48 dp touch target, so at font scale 1 the detail header row is 48 dp tall instead of 44; the chip and the text stay top-aligned. That affects only the detail card.

`CredentialListScreen.CredentialRow` passes `HeaderTrailing.Chevron`. Its row is still wholly clickable, as G1b M12 requires.

### 8.4 Detail screen and dialog (D5–D8, T10)

`CredentialDetailScreen` gains the parameter `onRename: (String) -> Unit`. The changes:

- The title is `Text(item.entity.displayName, maxLines = 1, overflow = Ellipsis)`, still with no style override, so it is not struck through (G1b M17).
- `var editing by rememberSaveable { mutableStateOf(false) }`.
- The header is `CredentialHeader(item, HeaderTrailing.Edit { editing = true })`.
- `if (editing) DisplayNameDialog(current = item.entity.displayName, onDismiss = { editing = false }, onConfirm = { onRename(it); editing = false })`.

The new file `DisplayNameDialog.kt`:

```kotlin
@Composable
fun DisplayNameDialog(current: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var value by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(current, selection = TextRange(0, current.length)))   // all selected
    }
    val check = DisplayNameRules.check(value.text)
    val canConfirm = check is DisplayNameCheck.UseDefault || check is DisplayNameCheck.Valid
    val error = when (check) {
        is DisplayNameCheck.TooLong -> stringResource(R.string.name_error_too_long, check.length, MAX_DISPLAY_NAME)
        DisplayNameCheck.ForbiddenCharacter -> stringResource(R.string.name_error_forbidden)
        else -> null
    }
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,                                   // outside tap, back (R3.5)
        title = { Text(stringResource(R.string.edit_name_title)) },
        text = {
            // Inside the dialog window's composition, next to the node that carries focusRequester(focus),
            // so the requester is attached when the effect runs.
            LaunchedEffect(Unit) { focus.requestFocus() }
            OutlinedTextField(
                value = value, onValueChange = { value = it },          // never rewritten by the app (D8)
                singleLine = true,
                label = { Text(stringResource(R.string.edit_name_label)) },
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (canConfirm) onConfirm(value.text) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(value.text) }, enabled = canConfirm) {
                Text(stringResource(if (check is DisplayNameCheck.UseDefault) R.string.name_default else R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
```

The focus effect is in the `text` slot, not in `DisplayNameDialog`'s own body. `AlertDialog` composes its slots in a separate dialog window, and an effect in the outer composition could run before `Modifier.focusRequester(focus)` is attached. Depending on the Compose version, `requestFocus()` would then throw "FocusRequester is not initialized" or do nothing. Device check 41 verifies that the keyboard opens with the whole name selected.

The dialog hands over the **raw** text, and the ViewModel resolves it, so the trim and the Default are decided in one place (T13). The dialog's open state and its text survive rotation (`rememberSaveable`). If the passkey disappears while the dialog is open, `CredentialsRoute`'s existing effect closes the detail screen and the dialog with it. A newline pasted *inside* the name is not filtered by the field; the rules reject it with the forbidden-character error, which is what D8's "never silently strip" asks for.

### 8.5 Wiring

- `CredentialsRoute` gains the parameter `onRename: (CredentialEntity, String) -> Unit` and passes `onRename = { onRename(selected.entity, it) }`.
- `MainActivity` passes `onRename = vm::setDisplayName`.

### 8.6 Strings (`values/strings.xml`, "Credential list" block)

```xml
<string name="edit_name">Edit name</string>
<string name="edit_name_title">Edit name</string>
<string name="edit_name_label">Name</string>
<string name="save">Save</string>
<string name="name_default">Default</string>
<string name="name_error_too_long">Too long: %1$d characters, at most %2$d.</string>
<string name="name_error_forbidden">Contains a control or invisible formatting character.</string>
```

## 9. Failure behaviour, validation, invariants

### 9.1 External inputs

| Input | Rules | On failure |
|---|---|---|
| rpId (fetch start) | already validated by `RpIdValidator` at registration | — |
| Every URL / hop | `UrlPolicy.allowed`: https, a host with a dot, not an IP literal, no user-info | that source fails; next step |
| `Location` header | required on 3xx; resolved against the current URL; ≤ 5 redirects | that source fails |
| HTTP status | 200 for a body; 3xx for a redirect; anything else fails, body not read | that source fails |
| Icon body | ≤ 32 KB, no truncation (`Content-Length` early exit, read cap authoritative) | `TooLarge`, that source fails |
| HTML body | first ≤ 64 KB kept, the rest not read; decoded as UTF-8 with replacement | never fails for size |
| `<link>` attributes | `rel` contains the token `icon`; `href` non-empty after decoding; not SVG; https after resolving; ≤ 3 candidates | the tag is ignored |
| Image bytes | decodable by `BitmapFactory`; longest side ≥ 16; each side ≤ 4096 | `null`, that candidate fails |
| Stored `icon` blob | decodable PNG | KeltKey chip shown, not logged |
| User name input | D8 via `DisplayNameRules.check` | inline error, Save disabled; in the ViewModel: no write, WARN |

### 9.2 Operations

| Operation | Failure | Recoverable? | Caller receives | Log |
|---|---|---|---|---|
| Start the fetch (`Authenticator`) | `launch` throws (not expected) | yes: the registration proceeds | nothing; the registration result is unchanged | WARN |
| One HTTP request | DNS, TLS, timeout, I/O, status | yes: next candidate or step | `HttpResponse.Error` / `Status` | none (summarised by the service) |
| One HTTP request | the deadline passes before or during it (chunk check, or the watchdog's disconnect) | final for this fetch: no later request is started | `Error(TIME_BUDGET)`, then `Failed("time budget")` for each remaining candidate | none (summarised by the service) |
| The whole fetch | every source fails, or the 30 s budget runs out | final: no icon | `NotFound(attempts)` | INFO, one line with the reason per attempt |
| Decode / scale / compress | `null` or `RuntimeException` | yes: next candidate | `null` | none (part of the summary) |
| `setIcon` | 0 rows (row deleted or replaced) | final | — | INFO "discarded" |
| `setIcon` / fetch | unexpected exception, including SQLite | final: no icon | — | WARN with the stack |
| Process death during the fetch | — | final: no icon (D9, one attempt) | — | — |
| `setDisplayName` | invalid input (UI bypassed) | final | no write | WARN, without the text |
| `setDisplayName` | 0 rows | final | — | INFO |
| `setDisplayName` | SQLite exception | final: the old name stays visible | — | WARN with the stack |
| Decode the stored icon (ViewModel) | corrupt | yes: chip fallback | `icon = null` | none |
| Open the DB from an older build | identity-hash mismatch | no: uninstall | `IllegalStateException`, crash | FATAL; deliberately not caught (§4.3) |

No failure in this feature shows an error to the user (D9), apart from the editor's inline validation.

### 9.3 Invariants and their owners

| Invariant | Owner | Why there |
|---|---|---|
| `display_name` is never null | Room schema (`NOT NULL`) and the non-null Kotlin type | enforced at both compile time and the storage boundary |
| The registration name equals `normalizedName(rp_id, rp_name)` of the same row | `Authenticator.completeRegistration`, which computes it from the same `rpName` value it stores | the only insert path |
| User names satisfy D8 | `DisplayNameRules`, called by `CredentialListViewModel.setDisplayName` (the only rename path); the dialog mirrors it for feedback | the repository cannot own it, because registration names may violate D8 (T13) |
| A stored icon is a PNG ≤ 128×128 | `BitmapIconDecoder`, the only producer of `DecodedIcon` | the reader tolerates anything (chip fallback), so the producer owns the rule |
| Every network hop is HTTPS to a DNS host | `FaviconFetcher.Run.follow`, which checks `UrlPolicy` before every request; the platform's cleartext ban as a second layer | one choke point that a unit test can cover |
| Concurrent fetches do not share state | `FaviconFetcher`, by structure: all per-call state is in a `Run` created by `fetch` (T19); `UrlConnectionHttpsGetter` holds only its thread-safe watchdog | the one instance is shared by every registration |
| A fetch ends by its deadline (DNS excepted) | `Run.follow` (no new request), `readAtMost` (body chunks), `UrlConnectionHttpsGetter` (clamped timeouts and the watchdog) | the first two can be unit tested; the watchdog is the only layer that can interrupt a blocked socket |
| Registration is never delayed or failed by the fetch | `Authenticator.startFaviconFetch` (after commit and JSON; non-blocking; catches) and `FaviconService` (catches all) | the boundary between the two flows |
| A rename and an icon update do not overwrite each other | column-targeted `UPDATE`s (T4) | SQL-level, so no read-modify-write window |
| The picker is unchanged | no diff in `provider/` | diff review (AC17) |

## 10. Testability

The tests are JVM unit tests under `app/src/test/java/net/keltsch/keltkey/…`, JUnit 4, in the style of `NormalizedNameTest`: one behaviour per test and descriptive names. Classes under test do not touch `android.*`. `android.util.Log` is used only in `FaviconService`, the ViewModel and `Authenticator`, because the unit-test `android.jar` stubs throw and `isReturnDefaultValues` is not enabled.

| Test | Covers |
|---|---|
| `data/DisplayNameRulesTest` | AC6: trim, inner spaces kept, whitespace-only → `UseDefault`, 64/65 units, an emoji counts 2, a leading/trailing `\u2028` is trimmed while an inner one is forbidden, `\u0007` `\u202E` `\u200B` `\uFEFF` U+E0001 forbidden, ZWJ family emoji and a ZWNJ word valid, rpId-equal name valid, forbidden reported before too-long, `"\u001FName"` → `Valid("Name")` and `"Na\u001Fme"` → `ForbiddenCharacter`; `resolve` → the Default, the trimmed name, or `null` |
| `data/NormalizedNameTest` | existing cases unchanged (AC3); the `entity()` helper gains `displayName`/`icon` |
| `favicon/UrlPolicyTest` | https only (`http`, `data`, `ftp` rejected), user-info rejected, IPv4/IPv6/single-label rejected, port allowed. `resolve`: an empty base path, protocol-relative and absolute refs, `../` refs, a query-only ref (`https://a.com/dir/page` + `?q=1` → `https://a.com/dir/page?q=1`), a fragment dropped, and an unescaped space or `\|` → `null` |
| `favicon/IconLinksTest` | AC13: rel tokens, attribute order, quoting styles, entities (one pass: `&amp;amp;` → `&amp;`), SVG by type and by extension, comment removal, `data:`/`http:` dropped, an unparsable href dropped, resolution against a redirected base, `sizes` whole-token matching (`32x32 16x16` → 32; `16x16x` → unknown), ranking groups, de-duplication, and the full list returned with no cap; real snippets from webauthn.io, login.microsoft.com, github.com and oraclecloud.com (§6.9) |
| `favicon/FaviconFetcherTest` | a fake `HttpsGetter` (URL → scripted responses, with a request log), a fake `IconDecoder` (decodes marked bytes) and a fake clock. AC10–AC12: order and stop rule, no requests after the first success, step 3 skipped when equal, `tried` de-duplication, 5 redirects followed and the 6th failing, an empty or missing `Location` → "bad Location", an `http` hop never requested, cross-site redirects followed, an icon `TooLarge`, HTML requested with `truncate = true` at 64 KB, the budget stopping further requests, every request receiving the run's absolute deadline, an undecodable body going to the next candidate, and the §6.9 matrix replayed as scripted scenarios. Step 2: a page whose first link is the already tried `/favicon.ico` still gets three *new* candidates requested, and a fourth is never requested. **State isolation (T19):** (a) two sequential `fetch` calls on one instance, with the fake clock advanced past the first deadline between them: the second gets a full budget, and it requests `https://<rpId>/favicon.ico` again, because it has its own `tried`; (b) interleaving: the fake getter starts a second `fetch` (another rpId) from inside the first fetch's first request. Both outcomes and both attempt lists are then exactly what each fetch gives on its own. |
| `favicon/ReadAtMostTest` | exactly the limit; limit + 1 without truncation → `TooLarge`; limit + 1 with truncation → the first `maxBytes`, and the stream still holds the extra byte (nothing read past the limit); an empty stream; a stream that yields one byte per `read()` while the fake clock advances past the deadline → `TimeBudget`; a deadline already passed → `TimeBudget` after the first chunk |
| `favicon/IconScalingTest` | AC14: `acceptable`, `sampleSize` and `targetSize` examples, including extreme aspects (300×7 → 128×3) |

`UrlConnectionHttpsGetter`'s clamped timeouts, watchdog and `TIME_BUDGET` mapping are not unit tested, because that would need a local TLS server, which the repo does not have. They are covered by code review against §6.3, and the logic around them (`readAtMost`, `follow`'s budget check) is unit tested.

Device checks cover what remains (§11): `BitmapIconDecoder` against real ICO and PNG files (T1), `UrlConnectionHttpsGetter` against real sites, the Compose rendering, the dialog's keyboard, focus and rotation behaviour, and the schema regeneration.

## 11. Documentation, roadmap, device test

- **`AndroidManifest.xml`** (D15): `<!-- Used for (1) the Digital Asset Links check of native-app callers and (2) one favicon fetch after each registration: the phone contacts the site over HTTPS (and any redirect or icon host it names), which reveals the phone's IP address and the time of the registration to those hosts. No third-party service. -->`
- **README.md**, *Security model and limitations*, a new bullet after the Digital Asset Links bullet. It covers:
  - the one-time HTTPS fetch after a registration, in the order of D10;
  - that the hosts contacted learn the phone's IP address and the time of the registration;
  - the fixed generic User-Agent, and that no cookies are sent;
  - that no third-party favicon service is used;
  - that there is no retry, and that a failure only means the KeltKey icon is shown;
  - that icons appear only in KeltKey's own list, not in the system passkey sheet.

  The passkey-list bullet changes from "the site's normalized name" to: the display name, computed once at registration with the same rule (`login.example.com` → `example.com`, or the site's own name), stored, and editable with the pencil on the detail screen, where an empty name restores the default; and the site's icon, or the KeltKey icon where none was found. The upgrade note at line 59 is generalised to "older than goal 1d".
- **ROADMAP.md**: a new item **1d. Site icon and editable display name**, under goal 1 after 1c, in the style of 1b. It has no marker until it is implemented, and ◩ once it is implemented. Item 1b's *"Display only: derived at render time from stored values, never stored, never sent, and never used for lookup"* gets the appended note *"(Since 1d the name is computed once at registration, stored, and editable.)"*.
- **Maintainer-verified checks** appended to README.md, all ⬜:
  - **37.** After uninstalling the old build, a fresh install opens the list without a crash, and a new passkey shows the computed name.
  - **38.** Favicons appear for the §6.9 sites (AC15), with logcat `Favicon:` lines naming the source.
  - **39.** A registration in airplane mode is as fast as before and shows the KeltKey chip (AC9).
  - **40.** The favicon chip matches the KeltKey chip's size and position in the list and the detail header, in light and dark theme (AC16).
  - **41.** The pencil and the dialog: the keyboard opens with the whole name selected; rename, whitespace → "Default", both error texts, Cancel, outside tap, back, and rotation keeping the text (AC5, AC7, AC8).
  - **42.** The picker is unchanged (AC17).
  - **43.** A broken passkey with a custom name is struck through around the stored name with `🪪` intact, and it can be renamed. TalkBack reads the pencil as "Edit name".
- **`device-test.md`** (T18, written with `tasks.md`) details checks 37–43, with:
  - the prerequisite: uninstall the old build and delete its passkeys at the sites;
  - the site list with expected sources;
  - `adb logcat -s KeltKey` filters;
  - a defined outcome for every way a check can fail.
- `versionCode` stays 2.

## 12. Responses to design review

Review of revision 1 (verdict CHANGES_REQUESTED: 2 MEDIUM, 6 NIT). Every finding was addressed. None of them touched a settled decision.

| # | Sev. | Finding | Response |
|---|---|---|---|
| 1 | MEDIUM | `FaviconFetcher`'s per-call state is unspecified, and one instance is shared by concurrent fetches | **Addressed.** New T19. §6.5 now gives the structure: a stateless `FaviconFetcher` whose `fetch` creates a private inner `Run(deadline)` holding `tried` and `attempts`, with `fetch`, `tryIcon` and `follow` as `Run` members (§6.4). §9.3 has a new invariant row. `FaviconFetcherTest` has new cases for a full budget and a fresh `tried` on a second call, and for deterministic interleaving through a re-entrant fake getter. |
| 2 | MEDIUM | The time bound "30 s plus 10 s" is wrong: `readTimeout` applies per `read()`, and DNS is unbounded | **Addressed, beyond the suggested fix.** T16 is rewritten. The absolute deadline is passed through `HttpsGetter.get(…, deadlineMillis)` into `readAtMost`, which checks it after every chunk, as the review suggested. The suggested fix alone would still have left a slow TLS handshake or slowly sent *headers* unbounded, because `getResponseCode()` reads before `readAtMost` runs. So `UrlConnectionHttpsGetter` also clamps its timeouts to `min(5 s, time left)` and schedules a watchdog `disconnect()` at the deadline (§6.3). The bound sentence in §6.5 is replaced: about 30 s, with DNS as the stated, accepted residual (D9). `ReadAtMostTest` has the one-byte-per-call case with an advancing fake clock, and §9.2 has a time-budget row. |
| 3 | NIT | T1 reads as if device check 38 had run | **Addressed:** "will confirm", with a pointer to the §6.7 contingency. |
| 4 | NIT | The requirements glossary says `registrableDomain()` is `private`, which contradicts T17 | **Addressed** in `requirements.md`. |
| 5 | NIT | `readAtMost` has no file, and it reads one byte too many when truncating | **Addressed:** it is in `favicon/ReadAtMost.kt` (§3, §6.3). With `truncate` it never requests more than `maxBytes`, and only without `truncate` does it read `maxBytes + 1`. A test asserts that the extra byte stays unread. |
| 6 | NIT | `resolve` is not RFC 3986 for query-only refs, and unparsable refs are not mentioned | **Addressed:** query-only refs are special-cased to RFC 3986 behaviour, the KDoc now names java.net.URI/RFC 2396 semantics with the corrections, the fragment is dropped, and an unparsable ref or `Location` gives `null`, which makes that candidate or source fail (§6.2 rules 1–5). The behaviour was checked on JDK 25. New `UrlPolicyTest` cases cover it. |
| 7 | NIT | `sizes` matching, what `tried` holds, `take(3)` before de-duplication, and unquoted `/>` | **Addressed:** (a) `matchEntire` on whitespace-split tokens (§6.6 step 6); (b) `tried` holds the start URLs of `tryIcon` calls only. `IconLinks` returns the full list, and the fetcher filters out tried URLs before taking 3 (§6.5 step 2, §6.6 step 7); (c) documented as a known, accepted limit. |
| 8 | NIT | The dialog's autofocus effect runs outside the dialog window's composition | **Addressed:** `LaunchedEffect` moved into the `text` slot, next to the field (§8.4). Device check 41 now starts with "the keyboard opens with the whole name selected". |
| — | obs. | The brief's D11 names `aadcdn.msftauth.net`, but the observed host is `aadcdn.msauth.net` | **Recorded** as a provenance note (§0.2). The decision itself is unchanged. |
