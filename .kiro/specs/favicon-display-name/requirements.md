# Requirements: KeltKey site icon and persisted, editable display name

Related: [design](design.md) · [roadmap](../../../ROADMAP.md) · [passkey-list polish requirements](../passkey-list-polish/requirements.md) ("G1b-R*n*") · [passkey-list polish design](../passkey-list-polish/design.md) ("G1b §*n*")

## Introduction

Today every passkey row and the detail header show the white KeltKey icon chip and a site label that `normalizedName(rpId, rpName)` recomputes on every render. This spec makes both a property of the stored passkey:

1. At registration, KeltKey computes the site label once, with today's unchanged algorithm, and stores it as the passkey's **display name**.
2. After registration, in the background, KeltKey tries once to download the site's **favicon**. When it gets one, it stores a scaled PNG with the passkey.
3. The list row and the detail screen show the stored display name, and the stored favicon where there is one. Where there is none, they show the KeltKey icon chip as today.
4. In the detail view, a pencil control lets the user edit the display name.

The database schema changes **in place**: version 1, no migration. The app is not in production. It will be uninstalled from the single test device and reinstalled.

The maintainer settled decisions **D1–D16**, which the task brief (`.agents/tasks/favicon-display-name/brief.md`, not committed) relays. The brief also relays two unnumbered decisions, which the design numbers **D17** (schema changed in place) and **D18** (branch and pipeline). The [design's decision log](design.md#0-decision-log-authority) records all of them verbatim with what each supersedes. Where this document and the log differ, the log wins. Reviewers must not re-litigate them (see [spec conventions](../../steering/keltkey-specs.md)). Requirements marked *[design]* are technical choices made in the design, not maintainer decisions.

## Glossary

- **Display name:** the top line of the two-line header, i.e. the site label (D1). It is not the account line, and it is not WebAuthn's `user.displayName`, which is stored as `user_display_name`.
- **Computed name:** `normalizedName(rpId, rpName)` from `data/NormalizedName.kt`, unchanged.
- **Default:** the computed name for a passkey's stored `rp_id` and `rp_name`. The editor's *Default* button stores it.
- **Favicon / icon:** the image stored in the nullable `icon` column. It is always PNG bytes, at most 128×128 px.
- **Icon chip:** the circular element at the left of the two-line header. It shows either the favicon or the KeltKey icon (G1b §5).
- **Registrable domain:** the result of the `registrableDomain()` logic in `NormalizedName.kt`, e.g. `accounts.bahn.de` → `bahn.de`. Design T17 makes the function `internal` and leaves its body unchanged.
- **Picker:** the system passkey selector, whose entries `provider/KeltKeyCredentialProviderService.kt` builds.

## Requirements

### Requirement 1: Display name computed and stored at registration (D1, D2, D3)

**User Story:** As a user, I want each passkey to keep the name it got at registration, so that I can later change it to something better.

1. THE `credentials` table SHALL gain a column `display_name`, `TEXT NOT NULL` (D3).
2. WHEN a registration stores its row, THE row's display name SHALL be `normalizedName(rpId, rpName)`, computed from exactly the `rp_id` and `rp_name` values stored in the same row (D2).
3. THE algorithm in `normalizedName` SHALL NOT change. This includes the rule that an `rp_name` equal to the rpId host falls back to the registrable domain (`accounts.bahn.de` → `bahn.de`, maintainer choice "2. (i)"). The registration-time value SHALL NOT be checked against the editor rules of Requirement 3 (D8 note).
4. THE KDoc of `normalizedName` SHALL no longer say "never stored". It SHALL say that the value is computed once at registration and is the editor's default.

### Requirement 2: Stored name and icon replace the computed ones in the app (D4, D14)

**User Story:** As a user, I want to recognise each site at a glance by its own icon and by the name I chose.

1. THE list row and the detail header SHALL show the stored display name as the top line. They SHALL NOT call `normalizedName` for display (D4).
2. THE detail screen's top-bar title SHALL show the stored display name too, under the rules G1b M17 set: one line, ellipsized, not struck through when the passkey is broken. *[design: D4 "nothing should compute the label live for display"]*
3. THE attestation marker `🪪` and the broken strike-through SHALL keep rendering around the stored name exactly as today (D7, G1b R2.3/R2.8). The accessibility labels SHALL use the stored name.
4. WHERE a passkey has a stored icon that can be decoded, THE icon chip in the list row and in the detail header SHALL show that icon instead of the KeltKey icon. It SHALL keep the chip's size and position and fill the chip, unclipped, so that the icon's own transparency decides its shape. In the light theme nothing SHALL be drawn behind it; in the dark theme a disc in the card's text colour SHALL be drawn behind it (D14, D19–D21).
5. WHERE a passkey has no stored icon, or the stored icon cannot be decoded, THE chip SHALL show the KeltKey icon chip exactly as today (D9).
6. THE picker SHALL NOT change: same title, subtitle and icon (D14). `KeltKeyCredentialProviderService.kt` SHALL NOT be modified.
7. THE icon SHALL be decorative for accessibility, as the KeltKey chip is today.

### Requirement 3: Editing the display name in the detail view (D5–D8)

**User Story:** As a user, I want to rename a passkey's site label, for example "Keycloak" to "Deutsche Bahn".

1. THE detail header SHALL show a pencil icon at the end of the two-line component, where the chevron sits in list rows (D5). It SHALL have a ≥ 48 dp touch target and a content description. List rows SHALL NOT get a pencil.
2. TAPPING the pencil SHALL open a dialog with one single-line text field, prefilled with the current display name, and the buttons *Cancel* and *Save* (D6).
3. THE text field SHALL edit only the name text. It SHALL never contain or edit the `🪪` marker or the strike-through (D7).
4. THE entered value SHALL be checked as follows (D8):
   1. Leading and trailing whitespace is trimmed. Inner whitespace is kept as typed. All later rules apply to the trimmed value.
   2. If the trimmed value is empty (this includes whitespace-only input), the *Save* button's label becomes **"Default"**. Pressing it stores the Default, i.e. the computed name. There is no separate reset control.
   3. The trimmed value may have at most 64 characters, counted as Kotlin `String.length` (UTF-16 code units).
   4. The trimmed value must not contain characters of category `\p{Cc}` or `\p{Cf}`, or U+2028 or U+2029. U+200C (ZWNJ) and U+200D (ZWJ) are allowed. All other `\p{Cf}`, including bidi overrides, stay forbidden.
   5. If the value is invalid, an inline error appears under the field and *Save* is disabled until the value is fixed. The input is never silently stripped or truncated.
   6. A name equal to the rpId or to a domain is allowed. So are duplicates of other passkeys' names, any script, digits and punctuation.
5. *Cancel*, a tap outside the dialog, or system back SHALL close the dialog without writing.
6. A successful *Save* or *Default* SHALL write only the `display_name` of that passkey. The list and the detail screen SHALL then show the new name without restarting the app.
7. A broken passkey's display name SHALL be editable on the same terms as a healthy one. *[design]*

### Requirement 4: Background favicon retrieval at registration (D9)

**User Story:** As a user, I want site icons without registration becoming slower or less reliable.

1. THE favicon fetch SHALL start only after the passkey row has been committed. It SHALL run in the background, and it SHALL never delay, block or fail the registration or change its response.
2. THERE SHALL be exactly one attempt per registration. It is not retried later, at app start or when the list opens.
3. ANY failure SHALL mean that no icon is stored and that the KeltKey icon chip is shown. No error SHALL be shown to the user.
4. IF the passkey row no longer exists when the fetch finishes (for example because it was deleted or replaced), THE result SHALL be discarded.

### Requirement 5: Favicon sources and network rules (D10, D11)

1. THE sources SHALL be tried in this order. The fetch SHALL stop at the first one that yields a valid image that can be decoded:
   1. `https://<rpId>/favicon.ico`;
   2. `https://<rpId>/`, of which at most 64 KB is read, then the icons referenced by `<link rel="icon">` or `rel="shortcut icon"`, with relative URLs resolved;
   3. `https://<registrable domain of rpId>/favicon.ico`, using the same registrable-domain logic as `NormalizedName.kt`. This step is skipped when the registrable domain equals the rpId.
2. NO third-party favicon service SHALL be contacted.
3. EVERY request, including every redirect hop and every icon link, SHALL use HTTPS. A hop to any other scheme ends that source.
4. AT most 5 redirects SHALL be followed per request chain. Redirects and icon links MAY go to other sites (D11).
5. TIMEOUTS SHALL be short. One fetch SHALL have a bounded total duration, which also covers a server that sends data very slowly. The one exception is DNS resolution, which the app cannot bound. *[design: 5 s per request and 30 s in total, T16]*
6. CONCURRENT fetches, from registrations shortly after one another, SHALL NOT affect each other's sources, budget or result. *[design: T19]*
7. SVG icons are not supported (D12). Links declared as SVG SHALL be skipped.

### Requirement 6: Icon processing and storage (D12, D13)

1. THE `credentials` table SHALL gain a nullable column `icon` (`BLOB`) (D13). A null value means "no icon".
2. AN icon download SHALL be capped at 32 KB. Larger responses SHALL be rejected, not truncated.
3. ICO and PNG favicons SHALL decode. Whether Android's platform decoder handles ICO SHALL be verified, and the design SHALL record the result. If the decoder does not handle ICO, the largest ICO entry SHALL be picked by other means.
4. THE decoded image SHALL be scaled down to fit within 128×128 px, keeping its aspect ratio. It SHALL never be upscaled. It SHALL be stored as PNG bytes.
5. ANYTHING that fails to download, to decode or to scale SHALL result in no icon.

### Requirement 7: Schema changed in place (D17: brief Feature 6, message 1)

1. `KeltKeyDatabase` SHALL stay at `version = 1`. There SHALL be no `Migration`, no `AutoMigration`, no `2.json` and no destructive fallback.
2. `app/schemas/net.keltsch.keltkey.data.KeltKeyDatabase/1.json` SHALL be regenerated in place by the build. It SHALL be the only schema file.
3. THE `KeltKeyDatabase` KDoc and the README's upgrade note SHALL state that this build must be installed after uninstalling any earlier build.

### Requirement 8: Privacy text (D15)

1. THE comment on the `INTERNET` permission in `AndroidManifest.xml` SHALL name both uses: the Digital Asset Links check, and the one-time favicon fetch after each registration.
2. README.md (Security model and limitations) SHALL state that registering a passkey makes the phone contact the site, and possibly redirect and icon hosts the site names. This exposes the phone's IP address and the time of the registration to those hosts. The README SHALL also state that no third-party service is used, that this happens once per registration, and that a failure only means the KeltKey icon is shown.
3. README.md's passkey-list passage SHALL describe the stored, editable display name and the site icon, and it SHALL no longer say that the name is derived at render time. ROADMAP.md SHALL gain an item for this feature. The 1b item's statement "never stored" SHALL carry a note that this feature supersedes it; 1b's history is not rewritten.

### Requirement 9: Tests and verification (D16)

1. THE logic that does not need Android SHALL have JVM unit tests (JUnit 4, as the repo does today): the name rules, the HTML link extraction and ranking, the URL and redirect policy, the order of the sources, the size caps, and the scaling arithmetic.
2. THE behaviour that only a device can show SHALL be listed as maintainer-verified checks in README.md and detailed in `device-test.md`. It is genuinely needed here (D16) because a JVM test cannot exercise the platform ICO decoder, the real network fetch or the dialog. *[design]*
3. `versionCode` SHALL stay 2.

## Acceptance criteria

1. `1.json` keeps `"version": 1`. It contains `` `display_name` TEXT NOT NULL `` and `` `icon` BLOB `` (nullable), and its identity hash differs from `47a016a4bf02cf97efcee96f52f28117`. `app/schemas` holds only `1.json`. No `Migration` or `AutoMigration` class exists (build check and diff review).
2. A new registration stores `display_name == normalizedName(rp_id, rp_name)`. For example, an rpId `accounts.bahn.de` whose `rp_name` equals the rpId stores `bahn.de` (code review plus device check).
3. `normalizedName`'s algorithm is unchanged: the existing `NormalizedNameTest` cases pass, changing only the test entity helper (unit test).
4. After a rename, the list row, the detail header and the detail top bar all show the new name. `normalizedName` is called only by the registration path and by the editor's Default resolution, never by a composable (grep and device check).
5. The pencil appears only in the detail header, vertically centred at the end of the two lines. Tapping it opens a dialog prefilled with the current name (device check).
6. Name rules (unit tests): `"  Deutsche  Bahn "` stores `"Deutsche  Bahn"`. Whitespace-only input makes the button read "Default", and pressing it stores the computed name. 64 UTF-16 units are accepted and 65 are rejected, where an emoji counts as 2. `\u0007`, `\u202E`, `\u200B`, `\uFEFF`, U+E0001 and an inner `\u2028` are rejected. A ZWJ emoji sequence and a ZWNJ word are accepted. A name equal to the rpId is accepted.
7. An invalid value shows an inline error and disables Save. Correcting it re-enables Save. The text is never altered by the app (device check plus a unit test of the rule result).
8. Cancel, an outside tap and back leave the stored name unchanged (device check).
9. A registration in airplane mode succeeds and takes no longer than before. Its row shows the KeltKey chip and no error appears (device check).
10. Source order and stop rule (unit tests with a fake transport): when step 1 succeeds, no further request is made. For `accounts.bahn.de`, if steps 1 and 2 fail, step 3 requests `https://bahn.de/favicon.ico`. For `webauthn.io` and `oraclecloud.com`, step 3 is skipped. A URL already tried is not requested again.
11. Redirects (unit tests): a chain of 5 redirects is followed and a 6th fails. An `http:` hop fails that source. A cross-site `https:` redirect is followed. Relative `Location` values resolve against the current URL.
12. Size caps and time bound (unit tests):
    - An icon body over 32 KB is rejected and nothing is decoded.
    - An HTML body is read only up to 64 KB, with no byte read past it, and link tags within that range are still found.
    - A body that arrives one byte at a time stops when the fetch's deadline passes.
    - No request is started after the deadline.
    - Two fetches on the same fetcher each get their own full budget and their own record of tried URLs.
13. Link extraction (unit tests): `rel="icon"`, `rel="shortcut icon"` and `rel="alternate icon"` are found, and `apple-touch-icon`, `mask-icon` and `fluid-icon` are not. SVG links are skipped. Relative hrefs resolve against the final HTML URL after redirects. `data:` and `http:` hrefs are ignored. HTML comments are ignored. The real snippets from webauthn.io, login.microsoft.com, github.com and oraclecloud.com give the expected first candidate.
14. Scaling (unit tests): 256×256 becomes 128×128, 200×100 becomes 128×64, and 16×16 stays 16×16. A side over 4096 px or a longest side under 16 px is rejected.
15. On the Pixel 7, after a fresh install, registering on the brief's sites gives icons where the brief's matrix predicts one: amazon.de, github.com, google.com, godaddy.com and www.paypal.com via step 1; accounts.bahn.de and account.rewe.de via step 3; webauthn.io via step 2; login.microsoft.com via step 2 or step 3. The outcome for oraclecloud.com is recorded (device check).
16. Favicons fill the chip, unclipped, at the same size and position as the KeltKey icon: directly on the card in the light theme, over a disc in the text colour in the dark theme. A dark transparent icon (github's) is legible in both themes (device check).
17. The picker still shows the KeltKey icon and the username for every passkey. `KeltKeyCredentialProviderService.kt` is unchanged (diff review and device check).
18. The manifest comment, README and ROADMAP contain the privacy text and the updated description of Requirement 8 (doc review).
19. `./gradlew assembleDebug testDebugUnitTest lintDebug` passes (CI).

## Assumptions

- The rpId is the host the fetch starts from. It is what the detail screen's `URL:` row shows today, and it is the maintainer's own assumption (message 3: *"I assume that property that today is displayed as URL in the details page"*).
- A passkey that a re-registration replaces (`insertReplacing`) is a new row. It gets a fresh computed name and its own fetch, and a custom name on the replaced row is not carried over.
- A process death soon after registration may cut the background fetch short. That passkey then has no icon, which is acceptable under D9's one-attempt rule.

## Out of scope

- Changing the registration-time algorithm, or aligning it with the editor rules (D2, D8 note).
- Any change to the picker (D14) or to the create prompt's title.
- Retrying, refreshing or re-fetching icons later, letting the user choose or clear an icon, and third-party favicon services.
- SVG icons, `<base href>`, and icons declared in a web app manifest or as `apple-touch-icon`.
- Editing the account line, the markers or any other stored field. Editing from the list row.
- Sorting the list by display name. The order stays `rp_id, created_at`.
- A Room migration or a version bump (D17).
