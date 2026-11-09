# Requirements: confirm every import of a Google Authenticator export

## Introduction

A single `otpauth://` code is saved only after the check screen and its fingerprint, face or screen-lock prompt. A Google Authenticator export (`otpauth-migration://`, possibly spread over several QR codes) is saved today with no confirmation at all. Android hands every `otpauth-migration://` link (through `LinkActivity`) and every shared image to KeltKey, so any app or web page can add entries to the Codes list without the user noticing.

From now on, no entry of an export is stored before the user has seen what will be imported and has confirmed it with one prompt for the whole export.

The maintainer's decisions are in the design's decision log, which is the authority.

## Glossary

- **Export:** a Google Authenticator export, one or more QR codes (`otpauth-migration://offline?data=…`) that share a `batch_id` and a `batch_size`.
- **Part:** one QR code (or link) of an export.
- **Collection:** the parts of one export read so far, held in memory with their secrets.
- **Complete:** every part of the export has been read.
- **Entry to import:** an account of the export that the parser accepts as a valid TOTP account (M2).
- **Entry not imported:** any other account of the export, with its reason.
- **Import screen:** the new screen that lists both kinds of entries and asks for the confirmation.
- **Channel:** camera, gallery, shared image or shared link (totp-codes glossary).

## Requirement 1: Confirmation before any key is created (M1, M4)

**User story:** As a user, I want to see and confirm what an export adds before anything is stored, so no app or web page can fill my Codes list behind my back.

1. WHEN the last part of an export has been read, through any channel, THE app SHALL show the import screen. THE app SHALL NOT create any key or row of the export before R1.4 is met.
2. THE import screen SHALL list every entry to import with the name it will be saved with and its username, and every entry not imported with its name, its username and its reason (R2.2).
3. THE import screen SHALL say that any app or web page can pass an export to KeltKey, and that the user should import only codes from their own export.
4. THE app SHALL create the keys and save the entries only after the user tapped *Import* and one fingerprint, face or screen-lock prompt for the whole export succeeded. The prompt SHALL name the number of codes.
5. THE app SHALL import exactly the entries the import screen listed when *Import* was tapped, and nothing else.
6. IF the export holds no entry to import, THE import screen SHALL say so and offer only *Done*, with no prompt.
7. *Cancel*, back, and a cancelled or failed prompt SHALL store nothing and SHALL zero every secret of the export. After a cancelled or failed prompt the app SHALL return to the Codes list and say "Nothing was imported."
8. A rotation while the prompt is open SHALL keep the import screen with its list, import nothing and zero nothing; *Import* then prompts again.
9. Camera, gallery, shared image and shared link SHALL all go through this flow, with no exception.

## Requirement 2: What passes (M2)

1. AN entry SHALL be an entry to import when the export parser accepts it: type TOTP, algorithm SHA-1, SHA-256 or SHA-512, 6 or 8 digits, and a secret of 8 to 64 bytes. THE app SHALL NOT self-test an imported key.
2. EVERY other entry SHALL be listed as not imported with exactly one reason, checked in this order: counter-based (HOTP); unknown type; unsupported algorithm; unsupported number of digits; invalid secret key.

## Requirement 3: Collecting an export (M3, T5, T6)

1. THE app SHALL collect every part of an export in memory, across the camera, pictures, shares and links, and SHALL show the import screen once, for the whole export.
2. WHILE parts are missing, THE camera screen and the result screen SHALL show how many parts have been read, and SHALL say that nothing is added until every QR code has been read and the import confirmed.
3. A part read a second time SHALL show that it was already read; its secrets SHALL be zeroed at once.
4. A part of another export SHALL replace the collection; the replaced collection's secrets SHALL be zeroed.
5. Switching between the add screens (*Use camera instead*, *Use text instead*, *Use a picture instead*, *Scan next code*, a new share or link) SHALL keep an incomplete collection. KeltKey going to the background while no prompt is open SHALL keep it (an open prompt is cancelled by the system, R1.7).
6. Going back to the Codes list from any add screen, a single code reaching the check screen, the screen-lock gate, and a process death SHALL end the collection; its secrets SHALL be zeroed (process death frees them with the process).
7. A complete collection SHALL leave memory through the import screen only: switching to another add screen, or a new share or link while the import screen shows, SHALL zero it.
8. WHEN several pictures arrive at once, THE app SHALL collect the parts of all of them and then show the import screen if the export is complete, or the progress otherwise, together with the counts of skipped pictures.

## Requirement 4: Where the keys go (M5)

1. AN imported entry SHALL go into StrongBox while the StrongBox state of its key kind is *supported*, otherwise into the TEE (strongbox-self-test M12, unchanged).
2. WHILE the state of a key kind among the entries to import is *unknown*, THE app SHALL show that it waits for the StrongBox test before it shows the import screen (strongbox-self-test R6.2, applied to the whole export).
3. IF the StrongBox test ends while such a state is still *unknown*, THE app SHALL zero the collection, import nothing and say that the StrongBox test could not finish and the export can be added again later.

## Requirement 5: After the import

1. AFTER the import, THE import screen SHALL show the number of codes imported and, if any, the number that could not be imported, followed by the import advice (totp-codes M49), and *Done*.
2. FOR an export read from pictures, THE import screen SHALL show the red reminder to delete every picture of the export (totp-codes M42), before and after the import.
3. Leaving during the import SHALL NOT undo it: the entries saved stay, and no report is shown.

## Requirement 6: Untrusted input

1. THE names on the import screen SHALL be the cleaned issuer and username of the export (control and formatting characters removed, length-limited, totp-codes T25).
2. Logs SHALL NOT contain names, secrets, picture URIs or link texts; only counts, part numbers and the collection id.
3. A confirmation SHALL apply only to the collection it was asked for: a prompt that succeeds after its collection was replaced or ended SHALL import nothing.

## Requirement 7: Texts and documentation

1. EVERY new or changed text SHALL be in every catalog folder and in `i18n/TRANSLATION_KEYS.md` (`keltkey-i18n.md`).
2. THE README SHALL describe the import screen and the confirmation; ROADMAP goal 7 SHALL get the sub-item 7a.

## Requirement 8: Verification

1. `./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug` SHALL pass, including `TranslationCatalogTest`, with no new lint warning.
2. JVM tests SHALL cover the collection rules, the import screen's state rules, the reasons, the several-pictures ending, every channel's classification of an export, and that no public `TotpImporter` function creates an imported key without a `UserConfirmed`.
3. THE maintainer SHALL run device checks 245–252 and record their results.

## Out of scope

- Choosing single entries to import or skip: the import is all or nothing.
- Detecting duplicates against stored entries (duplicates are still added, totp-codes check 138).
- Editing names before the import.
- Any change to the single-code flow, the check screen or the StrongBox rules.
- The Info page's *Adding a code* text.
- Changing where imported keys are stored (strongbox-self-test M12 stays as it is).
