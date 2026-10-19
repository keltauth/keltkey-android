# Requirements: store the accepted condition text

Related: [design](design.md) · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [welcome gate requirements](../welcome-gate-info-page/requirements.md) ("G1g-R*n*") · [welcome gate design](../welcome-gate-info-page/design.md) ("G1g M*n*", "G1g T*n*")

## Summary

Today the Welcome gate stores only the moment of acceptance (`welcome_accepted_at`), and the Info page's Warning section shows the **current** `welcome_confirm` string as the confirmed statement. So the statement could never be reworded without misrepresenting what the user accepted, and a reworded statement would not be noticed.

This change stores, with the moment, the exact statement the user saw next to the checkbox and a short hash of its en_US reference text. The gate is passed only while the stored hash equals the hash of the current en_US statement; any change of the en_US statement asks the user to accept again, on a Welcome page that looks exactly like the first one. The Info page shows the stored statement and moment, so a later locale change does not change what it shows.

The maintainer's decisions are recorded in the [design's decision log](design.md#0-decision-log), which is the authority.

## Glossary

- **Condition text:** the checkbox statement of the Welcome page, `welcome_confirm` formatted with `app_name` — only this text, not the page's heading, intro or warning paragraphs.
- **Displayed text:** the condition text exactly as the Welcome page showed it, in the app's locale at that moment.
- **Reference text:** the condition text resolved from `app/src/main/res/values/strings.xml` (en_US) under `Locale.US`, whatever the app's locale, with the build's `app_name`.
- **Reference hash:** SHA-256 over the UTF-8 bytes of a reference text, truncated to 16 lowercase hex characters (64 bits), stored as a `String`.
- **Acceptance record:** the three stored values `acceptedAt` (epoch milliseconds), `acceptedText` (the displayed text) and `acceptedReferenceHash` (the reference hash at acceptance).
- **Current acceptance:** an acceptance record that is complete and whose `acceptedReferenceHash` equals the reference hash of the running build.

## Functional requirements

### R1 Acceptance record

1. WHEN Continue is pressed on the Welcome page while no current acceptance exists, THE app SHALL store `acceptedAt` (the current wall-clock time), `acceptedText` (the displayed text) and `acceptedReferenceHash` (the reference hash of the running build) in one atomic write (R1.4 covers the other case).
2. THE record SHALL stay in the `app_settings` SharedPreferences file, read and written only through `AppSettings`. The Room database and its schema SHALL NOT change.
3. A record SHALL count as complete only if `acceptedAt` is a `Long` greater than 0, `acceptedText` is a non-blank `String` and `acceptedReferenceHash` is a `String` of 16 lowercase hex characters (`^[0-9a-f]{16}$`). Any other record (missing key, other type, 0 or less, blank text, a hash of another form) SHALL count as no acceptance. There SHALL be no other code path for data written by an earlier build: no migration, no backfill.
4. WHEN Continue is pressed while a current acceptance exists (for example from a second activity instance), THE app SHALL keep that record unchanged.
5. WHEN Continue is pressed while no current acceptance exists, THE new record SHALL replace all three stored values. No history of earlier acceptances SHALL be kept.
6. THE app SHALL never remove or alter a stored record on reading it, also not when the hash does not match. Only a new acceptance replaces it.

### R2 Reference hash

1. THE reference text SHALL be resolved from a `Context` whose configuration locale is `Locale.US`, independent of the app's and the system's locale.
2. THE reference hash SHALL be computed over the formatted text exactly as it would be shown in en_US, placeholders filled.
3. Because `welcome_confirm` takes `app_name`, the debug build ("KeltKey Dev") and the release build ("KeltKey") SHALL have different reference hashes. This is accepted: the two builds are separate installs with separate data.
4. A change of any other locale's `welcome_confirm` SHALL NOT change the reference hash.

### R3 Gate

1. THE app SHALL count as *accepted* exactly while a current acceptance exists. Every reader of the acceptance — the start and shown screen of `MainActivity`, the provider's create query and `Authenticator`'s selection-phase refusal — SHALL use this one definition.
2. WHILE a stored record exists but its hash does not match, THE app SHALL behave exactly as with no record: the Welcome page is shown, KeltKey is not offered as a create target, a registration reaching the selection phase is refused.
3. THE Welcome page shown after a text change SHALL look exactly like the first one (unticked checkbox, disabled Continue), with no hint that the condition changed and no new string.

### R4 Info page

1. THE Warning section of the Info page SHALL show the stored `acceptedText` as the confirmed statement and the stored `acceptedAt` as its date — never the current `welcome_confirm` resource.
2. A later change of the app's or system's locale SHALL NOT change the shown statement. The date line keeps its existing formatting in the current locale and time zone (G1g T16).
3. THE date line "Confirmed on {date}:" SHALL stand directly above the confirmed statement, in italics, aligned with the section's start edge (on the right in a right-to-left layout), starting with a capital letter where the language capitalizes and ending with the language's colon; the check icon and the statement SHALL follow below it (M10).
4. A screen reader SHALL read the date line, the check icon and the statement as one element in that order: "Confirmed on {date}: Accepted, {statement}" (T9).

### R5 Strings and documentation

1. No string resource SHALL be added or removed. The only changed text SHALL be `welcome_confirmed_on`, in `values/strings.xml` and in every catalog folder of `i18n/LANGUAGES.md`, each with the capital and the colon of R4.3 in that language's punctuation (design §7).
2. `i18n/TRANSLATION_KEYS.md`'s context of `welcome_confirm` SHALL say that the Info page shows the stored copy of the accepted statement below the date line and that changing the English text asks every user to accept again; the row of `welcome_confirmed_on` SHALL carry the new English text and say that the line stands above the statement and ends with a colon; the TalkBack reading in the contexts SHALL be the one of R4.4.
3. THE README SHALL describe that the Info page shows the statement as accepted, in the language it was accepted in, and that a changed statement must be accepted again; its *Maintainer-verified checks* SHALL list this spec's device checks, marked as not tested.
4. `ROADMAP.md` SHALL record this feature as a new item after item 1g, with its device checks not run yet; item 1g SHALL stay as it is.

## Non-functional requirements

1. Computing the reference hash SHALL happen at most once per process.
2. JVM unit tests SHALL cover: the hash function (known SHA-256 vectors truncated to 16 lowercase hex characters, UTF-8); a pin of the reference hash of the current en_US condition text of both builds, as hex string constants, computed from the resource files so that any edit of the en_US text or of `app_name` fails `testDebugUnitTest` until the constant is updated; and the gate logic (each missing or malformed field → no acceptance; hash mismatch → no acceptance and the record unchanged, nothing written; match → the record; accepting writes all three values in one write, overwrites a mismatched record, keeps a current one).
3. THE gate `./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug` SHALL pass.

## Acceptance criteria

1. After a fresh install the Welcome page is shown; after Continue, `app_settings.xml` holds `welcome_accepted_at`, `welcome_accepted_text` and `welcome_accepted_reference_hash`, and logcat shows `MainActivity: welcome accepted (reference 32abd2443e1880ea)` in the debug build, whatever the app language.
2. The Info page's Warning section shows the line "Confirmed on {date}:" in the current language, start-aligned, and below it the checkmarked statement in the language it was accepted in; after switching the app language, the statement is unchanged. TalkBack reads "Confirmed on {date}: Accepted, {statement}" as one element.
3. After editing the en_US `welcome_confirm` and reinstalling the debug build over the accepted one, the Welcome page reappears identical to the first visit, KeltKey is not offered under "Save another way", and `app_settings.xml` still holds the old three values unchanged.
4. Reinstalling the unedited text without accepting again passes the gate and shows the old statement and date.
5. Accepting after an en_US text change replaces all three values; the Info page shows the new statement and the new date.
6. Editing only `values-de-rDE/strings.xml`'s `welcome_confirm` and reinstalling does not show the Welcome page.
7. `git diff main -- app/src/main/res` changes only the `welcome_confirmed_on` line of each `strings.xml`, `git diff main -- app/schemas` is empty, `KeltKeyDatabase`'s version is unchanged, and no `Migration` exists.
8. The unit tests of NFR 2 exist and pass, and the gate passes.

## Out of scope

- Migrating, backfilling or interpreting an acceptance stored by an earlier build (it lacks two fields, so the gate is shown).
- A "the conditions have changed" hint, a diff of old and new text, or any new string.
- A history of acceptances, or any way to revoke an acceptance in the UI.
- Storing or comparing the heading, intro or warning paragraphs of the Welcome page.
- Moving the acceptance into Room or DataStore.
