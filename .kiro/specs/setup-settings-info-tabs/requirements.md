# Requirements: setup step, Settings tab and Info tabs

Related: [design](design.md) · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [i18n rules](../../steering/keltkey-i18n.md) · [welcome gate and Info page design](../welcome-gate-info-page/design.md) ("G1g M*n*", "G1g T*n*") · [stored acceptance design](../store-accepted-condition-text/design.md) ("G1h M*n*") · [passkey trash design](../passkey-trash/design.md) ("G1f M*n*") · [TOTP codes design](../totp-codes/design.md) ("G7 M*n*", "G7 T*n*")

## Summary

The Welcome page and the Info page were written for a passkey-only app. Since TOTP codes were added (G7), the Info page mixes passkey help, passkey settings and the backup warning, the app opens on the Info page at *Setup* on every start while KeltKey is turned off as a passkey provider, a phone without a screen lock gets no explanation why nothing works, and the debug build's name "KeltKey Dev" appears in running text where the product is meant.

This change:

- adds a **screen-lock gate** after the blocking screen without a Credential Manager and before the Welcome page, and a **setup step** after the Welcome page that stays until KeltKey is turned on as a passkey provider;
- opens the **start view** (*Passkeys* by default, or *Codes*) after the gates, never the Info page or the Settings tab;
- adds a **Settings tab** as the third item of the bottom navigation bar (*Passkeys*, *Codes*, *Settings*), with one look for every section (an outlined card holding a collapsible header with the section heading and its controls below): the passkey provider, attestation, TOTP codes with an on/off switch, *Key storage for codes* with a *TEE | StrongBox* choice per algorithm, and *Start view*;
- turns the **Info page** into help only, with top tabs *KeltKey*, *Passkeys* and *Codes*: (i) always opens the *KeltKey* tab, which explains how KeltKey protects the keys and links to the other two; every tab shows the backup warning directly below its intro, the *Passkeys* tab's two how-to blocks are plain text with headings, and the *Show passkeys* / *Show codes* buttons are gone;
- shows KeltKey's **copyright and the open-source licenses** of every part it ships at the bottom of the Info page's *KeltKey* tab, generated at build time without any runtime library;
- shows the passkey provider status as one **status row**, an icon and a line that states the status and how to resolve it, on the setup step and the Settings tab;
- shows a **badge** on the Settings tab and a **dismissible card** on the Passkeys and Codes lists while KeltKey is turned off after the first setup;
- uses one **key-storage vocabulary** in every text: a key is kept in the phone's security chip (StrongBox) or protected by its trusted execution environment (TEE), and it cannot be exported; the Welcome warning gives this as the reason why there is no backup, and stealing a key is described as an attack on the phone's hardware or its TEE;
- names the **trash** as such: *Move to trash*, *Trash (N)* and *In trash* instead of *Delete*, *Recently deleted (N)* and *Deleted*, keeping "delete" only for a deletion for good;
- separates the **product name** "KeltKey" from the **app name** ("KeltKey Beta" in debug builds, formerly "KeltKey Dev") in all texts;
- records a **StrongBox import** of a code's key as StrongBox once Android accepts it, without reading the key's properties, which the Pixel 7's StrongBox cannot report for an imported HMAC key;
- makes "Settings" in the Info *Codes* tab's intro a **link** to the Settings tab;
- shows a **recovery box** with the steps to set up a broken passkey or code again on its detail screen;
- gives the splash screen a black background in the dark theme, and adds **flow graphs** of the screens to the README.

Passkeys are the main use case; codes are secondary. The maintainer's decisions are recorded in the [design's decision log](design.md#0-decision-log), which is the authority.

## Glossary

- **Provider status:** `ProviderState` as read by `MainActivity.readProviderState()` (G1g M11): `Enabled`, `Disabled`, `Unknown`, `NoCredentialManager`.
- **Screen lock set:** `KeyguardManager.isDeviceSecure()` is true.
- **Setup done:** a stored flag in `app_settings`, set the first time the provider status is `Enabled` while a current acceptance exists. It is never cleared by the app.
- **Setup pending:** a current acceptance exists, setup is not done, and the provider status is `Disabled` or `Unknown`.
- **Gates:** in this order, the blocking screen without a Credential Manager, the screen-lock gate, the Welcome page and the setup step (design M2).
- **Key-storage choice:** per algorithm (SHA-1, SHA-256, SHA-512), *TEE* or *StrongBox* for the keys of new codes, stored as `TotpSettings`' per-algorithm `useStrongBox` (*StrongBox* = `true`).
- **Turned off after setup:** the provider status is `Disabled` and setup is done.
- **TOTP codes on / off:** the Settings switch *Enable TOTP codes in KeltKey*.
- **Start view:** *Passkeys* or *Codes* as chosen on the Settings tab; *Passkeys* while TOTP codes are off.
- **Fresh start:** a start of `MainActivity` without saved instance state.
- **Main tabs:** the items of the bottom navigation bar: *Passkeys*, *Codes* (while TOTP codes are on), *Settings*.
- **Info tabs:** the top tabs of the Info page: *KeltKey* (labelled with `product_name`), *Passkeys*, *Codes*.
- **Product name / app name:** `product_name` is "KeltKey" in every build; `app_name` is "KeltKey" in release builds and "KeltKey Beta" in debug builds. The debug build's package stays `net.keltsch.keltkey.dev`.

## Functional requirements

### R1 Gates and start

1. THE app SHALL show the first gate that applies, in this order, instead of every later gate and the main tabs: the blocking screen without a Credential Manager; the screen-lock gate while no screen lock is set; the Welcome page without a current acceptance; the setup step while setup is pending.
2. THE app SHALL check whether a screen lock is set on every start and every return to KeltKey.
3. THE screen-lock gate SHALL show the logo and app name, a heading, a text saying that all KeltKey keys are protected by the phone's StrongBox or TEE and that they require a screen lock, and a button that opens Android's screen-lock settings (`DevicePolicyManager.ACTION_SET_NEW_PASSWORD`, else `Settings.ACTION_SECURITY_SETTINGS`).
4. WHILE the database holds any passkey or TOTP code entry, trashed ones included, THE screen-lock gate SHALL also show a red note that Android has destroyed all KeltKey keys, so existing passkeys and codes no longer work.
5. WHEN the user returns with a screen lock set, THE app SHALL continue with the next gate or the start view; without one, the gate SHALL stay.
6. Once all gates are passed, THE app SHALL show the start view: on a fresh start, after Welcome *Continue*, when the setup step is finished, and after the screen-lock gate. It SHALL never open the Info page or the Settings tab on its own.
7. System back on every gate screen SHALL leave the app.
8. A shared picture or a link SHALL be dropped while a gate is shown, with an INFO log naming the gate.

### R2 Setup step

1. THE setup step SHALL show the logo and app name, the heading *Setup*, a one-sentence intro, the provider status row (R5.10), the setup steps, *Open passkey settings*, the settings fallback hint after a failed attempt, the service-limit hint and the "not Preferred" hint, all expanded.
2. THE setup step SHALL offer no way to skip it and no back arrow.
3. WHEN the provider status becomes `Enabled` while a current acceptance exists, THE app SHALL store *setup done* before anything else reads it.
4. WHILE the provider status is `Unknown` and setup is not done, setup SHALL be pending. Once the user has tapped *Open passkey settings* on the setup step, THE setup step SHALL show a *Continue* button while the status is still `Unknown`; tapping it SHALL store *setup done*. After setup is done, an `Unknown` status SHALL NOT bring back the setup step.

### R3 Navigation

1. THE bottom navigation bar SHALL have the items *Passkeys*, *Codes* and *Settings* in this order, *Codes* only while TOTP codes are on. It SHALL be shown on the main tabs and on no other screen.
2. Every main tab SHALL have the same top app bar: the logo, the app name and the (i) button. The (i) button SHALL always open the Info page directly.
3. (i) SHALL open the Info page on the *KeltKey* tab, from every main tab.
4. The Info page's back arrow and system back SHALL return to the main tab it was opened from.
5. A main tab's search text and trash expansion SHALL survive switching tabs, the Info page and a rotation, as before (G7 M13).
6. WHILE TOTP codes are off, THE *Codes* tab SHALL never be shown.

### R4 Info page

1. THE Info page SHALL have the top app bar "← Info" and below it three tabs, in this order: *KeltKey* (the product name), *Passkeys*, *Codes*. Switching tabs SHALL NOT change the main tab back returns to. All three tabs SHALL also be there while TOTP codes are off.
2. Every Info tab SHALL show, in this order: the logo and app name; the tab's intro; the collapsed red Warning section with the accepted statement and its date; then the tab's further content (R4.3 to R4.5).
3. THE *KeltKey* tab's further content SHALL be the heading *Passkeys* with `info_keltkey_passkeys`, then the heading *Codes* with `info_keltkey_codes`, then the copyright line and the collapsed *Open-source licenses* section (R15). Tapping a heading SHALL switch to the Info tab it names; TalkBack SHALL read each as a heading with a click action. WHILE TOTP codes are off, the *Codes* heading and its text SHALL still be shown, and the heading SHALL still switch to the *Codes* tab.
4. THE *Passkeys* tab's further content SHALL be the heading *Creating a passkey on this phone* with its steps and the webauthn.io tip, then the heading *Creating a passkey from a computer* with its steps. Both SHALL look alike: a heading announced by TalkBack as a heading, then plain text, without a card, a chevron, a summary line or a click action.
5. THE *Codes* tab's further content SHALL be *Adding a code*.
6. THE logo and the app name SHALL scroll with each tab's content.
7. THE three intros SHALL be the texts of design §8 (`info_keltkey_intro`, `info_passkeys_intro`, `info_codes_intro`): the *KeltKey* intro explains StrongBox, the TEE and that a key cannot be exported, not even by KeltKey, and ends with "Stealing it would take an attack on the phone's hardware or its TEE.", with no claim that such an attack would be noticed; `info_keltkey_codes` says the same of a code's key in the same words; the *Passkeys* and *Codes* intros are short, neither says "also", the passkeys intro does not mention codes, and the codes intro says that KeltKey keeps codes if they are turned on in Settings.
8. Every Warning section's header SHALL show only the heading *Warning: there is no backup* and the chevron, without the summary line *Accepted*. Expanded, it SHALL show the same content as before (G1g M19, G1h M7, M10): the Welcome page's four paragraphs, then the date line and the stored statement, read by TalkBack as "Confirmed on …: Accepted, …".
9. THE Info page SHALL contain no setting, no status, no Setup section, no Attestation section and no *Show passkeys* or *Show codes* button, and SHALL NOT scroll on its own.
10. Each tab SHALL keep its own scroll position and section expansion while the page is shown and across a rotation.
11. In the *Codes* tab's intro, the word "Settings" of "… keeps them if they are turned on in Settings." SHALL be a text link. Tapping it SHALL leave the Info page and show KeltKey's *Settings* tab, also while TOTP codes are off; TalkBack SHALL announce it as a link. Every catalog folder SHALL mark the words of its translation that form the link (design M34, T22).

### R5 Settings tab

1. THE Settings tab SHALL show five sections in this order: *Passkey provider*, *Attestation*, *TOTP codes*, *Key storage for codes*, *Start view*. Each section SHALL be one collapsible header row showing the section heading with a chevron, announced as a heading with its expanded or collapsed state and a show / hide action; a tap SHALL expand or collapse the section's explanation below the header. The section's controls SHALL follow below, shown whether the explanation is expanded or not. There SHALL be no separate heading line and no *Explanation* row. Each section SHALL be drawn inside one frame with the look of the Info page's collapsible sections without the Warning's red, as *Open-source licenses* (a full-width outlined card with 16 dp padding), surrounding the header, the explanation while expanded and the controls, also while collapsed; the sections SHALL be separated by the tab's existing spacing.
2. *Passkey provider:* the explanation SHALL hold, in this order, the intro `settings_provider_intro` (design §8), the setup steps and the service-limit hint of R2.1, and SHALL NOT hold the "not Preferred" hint. Below the header, by provider status:
   - `Unknown`: the provider status row (R5.10), then *Open passkey settings* with the fallback hint after a failed attempt;
   - `Disabled`: the provider status row, then *Open passkey settings* with the fallback hint after a failed attempt;
   - `Enabled`: the provider status row and no button; *Open passkey settings* with the fallback hint SHALL be the last item of the explanation, hidden while it is collapsed.
   In the `Unknown` and `Disabled` cases the explanation SHALL hold no button. The setup step (R2.1) SHALL keep its own layout.
3. *Attestation:* the explanation SHALL hold `attestation_explanation` and `attestation_explanation_turn_off`; the control SHALL be the *Send attestation when a site asks for it* switch, which behaves as before: the next registration reads the new value (G3a).
4. *TOTP codes:* a very brief explanation; the control SHALL be the *Enable TOTP codes in KeltKey* switch.
5. *Key storage for codes:* the explanation SHALL say that new codes' keys are kept per algorithm, that with StrongBox KeltKey tries StrongBox first and uses the TEE if it fails, when KeltKey switches an algorithm to TEE by itself (R7.3, R7.4), that the user can switch it back at any time, and that existing codes are not changed. The controls SHALL be, for SHA-1, SHA-256 and SHA-512 in this order, the algorithm name and a two-option segmented button *TEE | StrongBox* showing the key-storage choice.
6. *Start view:* the explanation SHALL say which tab KeltKey shows when it opens; the control SHALL be a segmented button *Passkeys | Codes*.
7. WHILE TOTP codes are off, the controls of *Key storage for codes* and *Start view* SHALL be shown disabled, and both headers SHALL still expand and collapse.
8. Every section's expansion SHALL survive a tab switch, the Info page and a rotation, and be collapsed after a fresh start.
9. THE Settings tab SHALL show no "turned off" card.
10. THE provider status row SHALL be one row, an icon followed by the status line, the same on the setup step and on the Settings tab:
    - `Enabled`: a check-circle icon in the theme's primary colour and "Turned on.";
    - `Disabled`: a warning icon in the error colour and "Turned off. Turn on ‹app name› in Android's passkey settings.";
    - `Unknown`: a question-mark-circle icon in the `onSurfaceVariant` colour and "Status unknown: make sure ‹app name› is turned on in Android's passkey settings."
    The icon SHALL be decorative (TalkBack reads only the text). ‹app name› is `app_name`, the name Android lists in its passkey settings (R10.2). The setup step shows only the `Disabled` and `Unknown` rows, because turning KeltKey on closes it.

### R6 TOTP codes on and off

1. TOTP codes SHALL be on after installation; the choice SHALL be stored in `app_settings`.
2. WHILE TOTP codes are off: the *Codes* tab is not in the navigation bar; stored codes and their keys are not changed; a shared picture, an `otpauth://` link or an `otpauth-migration://` link is dropped with an INFO log; the Info page keeps its *Codes* tab, and the *KeltKey* tab's *Codes* heading still switches to it.
3. Turning TOTP codes on again SHALL show the *Codes* tab with the stored codes unchanged.
4. THE start view SHALL default to *Passkeys*, be stored in `app_settings`, and be *Passkeys* while TOTP codes are off, whatever was chosen.

### R7 Key-storage choice

1. *StrongBox* SHALL make new codes of its algorithm try StrongBox first and use the TEE if it fails; *TEE* SHALL put them into the TEE only. All three algorithms SHALL be on *StrongBox* after installation; an algorithm stopped by an earlier version SHALL read as *TEE*.
2. The user SHALL be able to choose either option for any algorithm at any time. Choosing *StrongBox* SHALL change nothing else. Tapping the option already selected SHALL change nothing.
3. WHEN a StrongBox import of an algorithm fails, THE app SHALL switch that algorithm to *TEE* at once.
4. WHEN *Code rejected, retry* on StrongBox keys of an algorithm happens three times in a row, counted as before (up on every such rejection, reset by *Code accepted* on a StrongBox key) and also reset by every change of the choice, THE app SHALL switch that algorithm to *TEE*.
5. In both cases THE check screen SHALL tell the user in an inline panel, not in a dialog, that they can switch back to StrongBox in Settings; the TEE key's code SHALL follow without a further question. The *Stop using StrongBox / Keep trying* dialog SHALL be gone.
6. No change of the choice SHALL touch an existing key.
7. WHEN Android accepts a StrongBox import of a code's key, THE app SHALL record its security level as StrongBox without reading the key's properties, and log `TOTP: imported kt_… into STRONGBOX`. Only an exception from the import itself SHALL count as a failed StrongBox import (R7.3). A TEE import SHALL still read the key's properties, refuse a key outside secure hardware and record the level read. Passkeys SHALL be unaffected (design M33).

### R8 "Turned off" badge and card

1. WHILE KeltKey is turned off after setup, THE *Settings* item of the navigation bar SHALL show a badge, on every main tab. TalkBack SHALL read the item as "Settings" followed by "KeltKey is turned off".
2. WHILE KeltKey is turned off after setup and the card was not dismissed since the last fresh start, THE *Passkeys* and *Codes* tabs SHALL show a card above their list: the text of design §8, an *Open passkey settings* button that opens Android's passkey settings directly, as *Open passkey settings* on the setup step does (with the same fallback to Android's settings and the fallback hint after a failed attempt), and a close button.
3. Closing the card SHALL hide it on both tabs until the next fresh start. Nothing SHALL be stored. A rotation or a process restore SHALL keep it hidden.
4. WHILE the provider status is `Enabled` or `Unknown`, neither the badge nor the card SHALL be shown.

### R9 Welcome page

1. THE Welcome page's layout and the text of its checkbox statement (`welcome_confirm`) SHALL stay unchanged.
2. Its intro (`onboarding_what`) SHALL keep the passkey text's meaning, in the vocabulary of R13, and add one sentence about TOTP codes; its fourth warning paragraph (`welcome_sync`) SHALL also name syncing for codes (design §8).
3. Its third warning paragraph (`welcome_no_backup`) SHALL start with the reason why there is no backup, "Because the keys are protected by the phone's StrongBox or TEE and cannot be exported, they can be neither synced to other devices nor backed up.", followed by its second sentence, which starts "So make sure you can sign in …", and its third sentence unchanged. The Warning heading (`warning_heading`) SHALL stay unchanged.

### R10 Product name and app name

1. A non-translatable `product_name` "KeltKey" SHALL be defined once; `app_name` SHALL be derived from it ("KeltKey" in release builds, `product_name` + " Beta" in debug builds) without writing "KeltKey" a second time.
2. `app_name` SHALL be used only for the launcher and service label, the small and the large logo heading, the texts that quote what Android shows (design §8.1, among them the status lines of R5.10 for `Disabled` and `Unknown`) and KeltKey's entries in the system passkey sheet. Every other text SHALL show the product name "KeltKey": through a `product_name` placeholder, or as the literal "KeltKey" in texts that already write it.
3. Installing the new debug build (KeltKey Beta) over the previous debug build (KeltKey Dev) SHALL keep every passkey, code, key and setting: the applicationId (`net.keltsch.keltkey.dev` for debug builds), the database name, the SharedPreferences file names and the Keystore alias prefixes SHALL NOT change. The debug build SHALL ask for acceptance once more, because its condition text changes.

### R11 Splash screen

1. In the dark theme, THE splash screen SHALL have a black background; in the light theme it SHALL stay as it is.

### R12 Texts and documentation

1. Every added, changed or removed string SHALL follow `keltkey-i18n.md`: the catalog `i18n/TRANSLATION_KEYS.md` and all 34 catalog folders change in the same change, following each registry row's register, button verb form and quotation marks, and lint and `TranslationCatalogTest` pass.
2. THE README SHALL contain a section with Mermaid flow graphs of the screens: start and gates; the main navigation (tabs, (i), the Info tabs and the *KeltKey* tab's headings, the "turned off" card, back); the add-code screens (camera, text, check, result, and the picture, share and link paths).
3. THE README SHALL describe the screen-lock gate, the setup step, the start view, the tabs, the Settings tab, the Info tabs, the badge and the card, the Settings link and the recovery boxes, and list this spec's device checks with the results recorded in [device-test.md](device-test.md). Every "Since 1i" note under an earlier README check SHALL describe the final behaviour and cite the final check numbers (design §11).
4. `ROADMAP.md` SHALL record this change as item **1i** after item 1h; earlier items stay as they are.
5. In every catalog folder, a text that says a key cannot be backed up or that speaks of a backup SHALL use the localized Android term for a backup, preferably the noun, and never a verb that also means "secure", "protect" or "safeguard"; "synced" SHALL use the localized Android term for sync (design M32).

### R13 Key-storage vocabulary

1. Every user-visible text that says where a KeltKey key lives SHALL say that it is kept in the phone's security chip (StrongBox) or protected by the phone's trusted execution environment (TEE): in the long form "kept in the phone's security chip (StrongBox) or protected by its trusted execution environment (TEE)" where the sentence has room (the intros, the attestation explanation, the unknown-level explanations), and in the short form "protected by the phone's StrongBox or TEE" in short texts (errors, the passkey sheet line, the copies box, the import advice, the screen-lock gate). No text SHALL say that a key is created, stored, kept or imported in the TEE.
2. Every user-visible text that says a KeltKey key cannot leave the phone SHALL say that it cannot be exported ("not even by KeltKey" where the text names who), never "copied out" or "copied".
3. The changed texts SHALL keep their meaning, placeholders and number of sentences (design §8.2), except the StrongBox pill explanations of R13.7. Texts about copies outside KeltKey (site, source, pictures, links, another app's export), the pill labels *StrongBox or TEE* and `settings_totp_explanation` SHALL stay unchanged.
4. THE catalog's *Terms* SHALL state this vocabulary, and each catalog folder SHALL use one fixed phrase for "kept in", "protected by" and "export" in every key that names them.
5. `create_entry_description` SHALL stay within Android's 300-character limit in every catalog folder.
6. THE README texts that repeat the place or leaving wording SHALL use the same vocabulary (design §8.2).
7. THE explanations of the StrongBox pills (`explain_strongbox`, `explain_code_strongbox`) SHALL end with "Getting it out would take something like grinding the chip open and probing it with lasers."; the TEE and unknown-level pill explanations SHALL NOT.

### R14 Trash wording

1. THE TalkBack label of a working entry's trash-can icon and its TalkBack custom action SHALL read *Move to trash*, for passkeys and codes.
2. Each list's trash section header SHALL read *Trash (N)*; the pill of an entry in the trash SHALL read *In trash*; a ghost row's TalkBack note SHALL read "moved to trash, will be removed …"; an open code ghost's warning SHALL start "Moved to trash." (design §8.3).
3. A broken entry's top-bar action and its custom action, which delete it for good, SHALL look and read as *Delete now* on a ghost: the delete-forever icon in the error colour, the TalkBack label and the custom action *Delete now*, for passkeys and codes.
4. Texts about a real deletion or about something else (design §8.3, *Unchanged*) SHALL keep their wording.
5. Every catalog folder SHALL use the localized Android term for the trash in these texts, stated in the catalog's *Terms*.
6. THE README's current-state texts SHALL use the same wording; the entries of earlier specs' checks stay as they are.

### R15 Copyright and open-source licenses

1. Below the *Codes* block of the Info page's *KeltKey* tab, THE app SHALL show the line "© 2026 Joachim Keltsch · MIT License", from non-translatable strings, and below it the collapsed section *Open-source licenses* with the look of the Info page's collapsible sections without the Warning's red; its heading SHALL be translated.
2. Expanded, the section SHALL show, in this order: the license texts, directly below the section header and without a subheading, each once and in full, not collapsible: first KeltKey's `LICENSE` headed "MIT License · KeltKey", then the Apache License 2.0 headed "Apache License 2.0" (one copy for all Apache-licensed parts), then every further license text, each headed "‹license name› · ‹component›" with the one component it belongs to ("BSD 3-Clause License · libyuv (in Camera Core)"); then the subheading *Included components* with one line per third-party part shipped in the APK, with its name, its version where the generator provides one, and its license or licenses, and no line for KeltKey; and, while any shipped part contains a NOTICE file, the subheading *Notices* and the contents of every such file.
3. The shipped parts SHALL be the variant's runtime dependencies, transitive ones included, and the Material Symbols icons copied into `res/drawable` (Apache License 2.0), which have a manually maintained entry. Build-only and test-only artifacts and BOMs SHALL NOT be listed. A component that a dependency includes under a license of its own SHALL have its own line, from a manually maintained mapping: libyuv, included in `androidx.camera:camera-core`, SHALL be listed as "libyuv (in Camera Core) · BSD 3-Clause License", without a version, and the Camera Core line SHALL name only its own license ("Camera Core 1.6.2 · Apache License 2.0").
4. License texts, their headings, NOTICE contents and the component lines SHALL be shown in English in every locale; only the section heading and the subheadings *Included components* and *Notices* SHALL be translated.
5. THE list SHALL be generated at build time by the AboutLibraries Gradle plugin; no AboutLibraries runtime artifact SHALL be in the release runtime classpath. KeltKey SHALL read the generated data with Android's `org.json` and draw the section in Compose.
6. IF the license data cannot be read, THE section SHALL show only the line "MIT License · KeltKey", and the Info page SHALL keep working.
7. THE section's expansion SHALL survive a tab switch on the Info page and a rotation, and be collapsed whenever the Info page is opened.

### R16 Recovery boxes for broken entries

1. WHILE a code's key is gone, outside the trash or in it, its management screen SHALL show the box *Recovering this code* in place of *Where copies of this key may exist*; a code with a key SHALL keep the copies box unchanged.
2. WHILE a passkey's key is gone, outside the trash or in it, its detail screen SHALL show the box *Recovering this passkey* below the detail card.
3. Each box SHALL be a neutral information box in the card style of the copies box, always open, without a chevron or toggle, with its heading (read by TalkBack as a heading) and the texts of design §8: why the entry no longer works, then the numbered recovery steps, of which step 1 (signing in with the other sign-in method) is the same in both boxes.
4. THE pill explanation of a broken passkey (`explain_broken`) SHALL stay unchanged; that of a broken code (`explain_code_broken`) SHALL name the entry and KeltKey without an ambiguous pronoun (design §8.2).

## Non-functional requirements

1. No database schema change. New stored values live in the `app_settings` SharedPreferences file, read and written only through `AppSettings`; the key-storage choices keep `TotpSettings`' existing keys.
2. JVM unit tests SHALL cover `gateScreen`, `startScreen`, `shownScreen`, `backTarget`, `isGate`, `startView`, `shownView`, `navigationViews`, `setupContinueShown`, the badge and card rules, the rule that switches an algorithm to *TEE* and the check screen's notice, for every combination of their inputs that the rules distinguish, the parsing of the license data (design §7.1), and the split of the *Codes* intro around its link (design §7.2).
3. THE gate `./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug` SHALL pass.
4. A unit test SHALL fail the gate if a dependency declared with `implementation(libs.…)` in `app/build.gradle.kts` is missing from the generated license data, if a license named by an entry has no text, if the Apache License 2.0 text or KeltKey's MIT text is missing, if the Material Symbols entry is missing, if a license text other than the Apache License 2.0 does not belong to exactly one component that its heading names, if the BSD 3-Clause License is not credited by `androidx.camera:camera-core` and shown as the libyuv line, if the Camera Core line names it, if KeltKey has a line in the component list, or if an AboutLibraries artifact is listed (design §10).
5. THE build SHALL generate the license data without network access (the plugin's offline mode; the license texts are checked in).

## Acceptance criteria

1. On a phone with a Credential Manager but without a screen lock, a fresh install shows only the screen-lock gate; on a phone without a Credential Manager, only the blocking screen, whether a screen lock is set or not; after setting a lock and returning, the Welcome page follows.
2. After removing the screen lock with passkeys or codes stored, returning to KeltKey shows the gate with the keys-destroyed note.
3. After a fresh install with KeltKey turned off: Welcome, then the setup step with no way past it except turning KeltKey on; after turning it on and returning, the *Passkeys* tab.
4. A later fresh start opens the start view: *Passkeys* by default, *Codes* once chosen, *Passkeys* while TOTP codes are off.
5. The navigation bar reads *Passkeys*, *Codes*, *Settings*; with TOTP codes off it reads *Passkeys*, *Settings*, the Info page still has its *Codes* tab and the *KeltKey* tab's *Codes* heading still opens it, and shared pictures and links are ignored.
6. (i) opens the Info page on the *KeltKey* tab from every main tab; the page has the tabs *KeltKey*, *Passkeys*, *Codes* with the content of R4 and the intros of design §8, the Warning section directly below each intro with only its heading in the header (no "Accepted"), and no *Show passkeys* or *Show codes* button; tapping the *KeltKey* tab's *Passkeys* or *Codes* heading switches to that tab, and back returns to the main tab (i) was tapped on.
7. The Settings tab has the five sections of R5, each an outlined card holding a collapsible header reading its heading (no *Explanation* row) with its controls below, also while collapsed; *Passkey provider* shows the controls of R5.2 for `Enabled` and `Disabled`; the controls of *Key storage for codes* and *Start view* are disabled while TOTP codes are off, and their headers still expand.
8. Three *Code rejected, retry* on SHA-1 StrongBox keys switch SHA-1 to *TEE* with a panel on the check screen and no dialog; the next SHA-1 code goes into the TEE only; switching SHA-1 back to *StrongBox* makes the next one try StrongBox again.
9. Turning KeltKey off after setup shows the badge and the card; the card's *Open passkey settings* opens Android's passkey settings; closing the card hides it until a fresh start.
10. In the debug build, only the launcher label, the logo headings, the texts quoting Android and the system passkey sheet say "KeltKey Beta"; every other text says "KeltKey". Installing it over the previous debug build (KeltKey Dev) keeps all passkeys and codes, and the launcher then reads "KeltKey Beta".
11. In the dark theme the splash screen is black.
12. The README shows the three flow graphs.
13. TalkBack reads a working entry's trash-can icon as "Move to trash"; a broken entry shows the delete-forever icon, read as "Delete now"; the trash section header reads "Trash (N)" and the pill "In trash", in English and in the folder's Android term for the trash.
14. On the Welcome page, in a TEE pill's explanation and in KeltKey's entry of the system passkey sheet, in English and in one other language, the key is "kept in" StrongBox or "protected by" the TEE (or both), and "cannot be exported"; no text says "copied out" or that a key is in the TEE.
15. The Info page's *KeltKey* tab ends with "© 2026 Joachim Keltsch · MIT License" and the collapsed *Open-source licenses* section; expanded, it shows directly below the header "MIT License · KeltKey" with KeltKey's MIT text, the Apache License 2.0 text once and "BSD 3-Clause License · libyuv (in Camera Core)" with libyuv's text, then *Included components* with every shipped part with its version and license, including "Camera Core 1.6.2 · Apache License 2.0", "libyuv (in Camera Core) · BSD 3-Clause License" and "Material Symbols · Apache License 2.0" and no line for KeltKey, then *Notices* with the NOTICE of `jakarta.inject-api`, in English also in German except the translated subheadings; `./gradlew :app:dependencies --configuration releaseRuntimeClasspath` lists no `com.mikepenz` artifact.
16. The Info page's *Passkeys* tab shows *Creating a passkey on this phone* and *Creating a passkey from a computer* as two plain heading blocks, neither collapsible.
17. The Settings tab's expanded *Passkey provider* section starts with "Apps and browsers can use your KeltKey passkeys only while KeltKey is turned on as a passkey provider in Android's settings. …", followed by the steps and the service-limit hint, without the "not Preferred" hint, which the setup step still shows.
18. The setup step with KeltKey Beta turned off shows a warning icon in the error colour with "Turned off. Turn on KeltKey Beta in Android's passkey settings."; the Settings tab shows the same row, then *Open passkey settings*; turned on, it shows a check circle with "Turned on."; with an unknown status (where producible), both screens show a question-mark circle with "Status unknown: make sure KeltKey Beta is turned on in Android's passkey settings.", and the Settings tab shows *Open passkey settings* below it.
19. The Welcome page's third warning paragraph starts "Because the keys are protected by the phone's StrongBox or TEE and cannot be exported, they can be neither synced to other devices nor backed up. So make sure you can sign in …"; the *KeltKey* Info tab's intro and *Codes* text say that stealing a key would take an attack on the phone's hardware or its TEE, and neither says "tampering" or "noticed"; the StrongBox pills of a passkey and of a code end with the grinding-and-lasers sentence, and the TEE pills do not; `grep -n "most likely be noticed\|There is no backup\.\|Status unknown<\|security software" app/src/main/res/values/strings.xml` finds nothing; in German the Welcome page and the *Passkeys* and *Codes* Info tabs speak of a "Sicherung" and never say "gesichert", and in French they speak of a "sauvegarde" and never say "sauvegardé(e)".
20. On a Pixel 7 with SHA-256 on *StrongBox*, a new SHA-256 code is imported into StrongBox: the check screen shows no StrongBox panel, the log shows `TOTP: imported kt_… into STRONGBOX`, SHA-256 stays on *StrongBox*, and the saved code's pill reads *StrongBox*.
21. Tapping "Settings" in the Info *Codes* tab's intro shows the Settings tab; TalkBack announces "Settings" there as a link; in another language the link covers the translated words for the Settings tab.
22. A broken code's management screen shows *Recovering this code* with its four steps and no copies box; a broken passkey's detail screen shows *Recovering this passkey* with its three steps; both boxes share step 1 and end with their last step; both boxes are open, without a chevron, also for a broken entry in the trash; a working code still shows the collapsed copies box.
23. The grep checks of [tasks.md](tasks.md) pass, the device checks of [device-test.md](device-test.md) pass except those recorded as not producible, and the gate passes.

## Out of scope

- A codes-only mode or any way to finish onboarding without turning KeltKey on.
- Gating the credential provider service and its activities on the screen lock: they keep their own `error_no_screen_lock` handling.
- Telling apart who turned KeltKey off or who removed the screen lock.
- Where the system's settings gear next to KeltKey in *Additional services* opens: it starts `MainActivity` as before and follows R1.
- Deleting codes or keys when TOTP codes are turned off; the 30-day purge of codes already in the trash runs as before.
- Changing the text of `welcome_confirm`, the stored acceptance format or the hash function.
- Further settings (themes, language, lock options).
- Rewording texts about copies outside KeltKey, the pill labels, or the entries of earlier specs' device checks in the README.
- Switching an algorithm back to *StrongBox* by itself after a failed StrongBox import of an earlier build: it stays on *TEE* until the user switches it back (R7.2, R7.6).
- Links in other texts that mention Settings (`strongbox_off_import_failed`, `strongbox_off_rejected`), a recovery action or button in the recovery boxes, and any change to passkey key generation.
- An AboutLibraries runtime library or its ready-made screens, links in the license section, translated license or NOTICE texts, and a credit for the KeltKey logo (the maintainer's own work).
