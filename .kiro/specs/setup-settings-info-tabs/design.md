# KeltKey — Design: setup step, Settings tab and Info tabs

Related: [requirements](requirements.md) · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [i18n rules](../../steering/keltkey-i18n.md) · [welcome gate and Info page design](../welcome-gate-info-page/design.md) ("G1g M*n*", "G1g T*n*") · [stored acceptance design](../store-accepted-condition-text/design.md) ("G1h M*n*", "G1h T*n*") · [passkey trash design](../passkey-trash/design.md) ("G1f M*n*", "G1f T*n*") · [TOTP codes design](../totp-codes/design.md) ("G7 M*n*", "G7 T*n*") · [i18n design](../i18n/design.md) ("I18n M*n*", "I18n T*n*")

## 0. Decision log

### 0.1 Maintainer decisions

| # | Decision | Overrules |
|---|---|---|
| M1 | **Passkeys are the main use case; codes are secondary.** There is no codes-only use, so nothing in the app lets the user finish onboarding without turning KeltKey on as a passkey provider. TOTP codes can be turned off (M17); passkeys cannot. | — |
| M2 | **The gates come in this order: blocking screen without a Credential Manager → screen-lock gate → Welcome page → setup step → main tabs.** Each gate is shown instead of everything after it. | — |
| M3 | **A screen-lock gate is shown while the phone has no screen lock** (`KeyguardManager.isDeviceSecure()` is false), checked on every start and every return to KeltKey (`onResume`). Its layout is the large header (logo and app name, `AppHeader`), a heading and a text saying that all KeltKey keys are protected by the phone's StrongBox or TEE and that they require a screen lock (M24), and a button that opens Android's screen-lock settings (`DevicePolicyManager.ACTION_SET_NEW_PASSWORD`, else `Settings.ACTION_SECURITY_SETTINGS`). On return with a lock set, startup continues with the next gate; without one, the gate stays. While the database holds any passkey or TOTP code entry, the gate adds a red note that Android has destroyed all KeltKey keys, so existing passkeys and codes no longer work. No stored flag is involved. | — |
| M4 | **A setup step follows the Welcome page while KeltKey has never been turned on.** It has no skip, no *Later* and no back arrow; system back leaves the app. The app is not usable before setup is finished. | — |
| M5 | **The setup step and the Settings tab share their setup content**, so the texts cannot drift: the provider status row (M29), the setup steps, the service-limit hint and *Open passkey settings* with its fallback hint. The setup step shows them expanded, after its own intro (`setup_step_intro`), and adds the "not Preferred" hint. The Settings tab's collapsed explanation (M16) starts with its own intro (`settings_provider_intro`: apps and browsers can use KeltKey's passkeys only while KeltKey is turned on as a passkey provider in Android's settings, and KeltKey works alongside the password manager, which keeps filling passwords), then the steps and the service-limit hint; it has no "not Preferred" hint. | — |
| M6 | **After all gates, the app opens the start view** (M19): *Passkeys* or *Codes* as chosen on the Settings tab, *Passkeys* while TOTP codes are off. This applies to every fresh start, after Welcome *Continue* and when the setup step is finished. The app never opens the setup step after setup, the Settings tab or the Info page on its own. | **G1g M4** (Continue replaces the Welcome page by the Info page); **G1g M16** (accepted and turned off → the Info page at Setup); **G1g M14** (opening the Info page while turned off scrolls to Setup); **G1g M15** (turning on scrolls the Info page to the top); **G7 M12** as far as the app opens on Codes; **G7 M36** as far as back after a fresh start goes to Codes |
| M7 | **The bottom navigation bar has *Passkeys*, *Codes* (only while TOTP codes are on) and *Settings*, in this order.** The Settings tab holds the passkey provider setup, the attestation switch and the TOTP code settings. | **G7 M12** (a bar with *Codes* and *Passkeys*; (i) holds the *Try StrongBox again* entries); **G7 M27** as far as it puts *Try StrongBox again* in the Info menu; **G1g M10** (Setup is a collapsible section of the Info page); **G1g M17** (Attestation is a collapsible section of the Info page) |
| M8 | **The attestation explanation stands only on the Settings tab**, in the Attestation section's collapsed explanation. | **G1g M7** as far as it places Attestation on the Info page |
| M9 | **Every main tab has the same top app bar: logo, app name and the (i) button.** (i) always opens the Info page directly. | **G7 T23** ((i) becomes a menu while an algorithm is stopped) |
| M10 | **The Info page is help only, with top tabs *KeltKey*, *Passkeys* and *Codes*, in this order.** The first tab's label is the product name (`product_name`). (i) always opens the *KeltKey* tab, from every main tab; back returns to the main tab (i) was tapped on. Every tab shows, in this order, the logo and the app name (inside its scrolling content), its intro, the collapsed red Warning section with the accepted statement, then the rest of its content. The Warning section's header shows only the heading *Warning: there is no backup*, without the summary line *Accepted*; its expanded content is unchanged. The *KeltKey* tab's rest is a heading *Passkeys* with its text and a heading *Codes* with its text; each heading is tappable, switches to the Info tab it names, and is announced as a heading with a click action. Below them, at the bottom of the *KeltKey* tab, stand the copyright line and the collapsed *Open-source licenses* section (M27). The *Passkeys* tab's rest is the heading *Creating a passkey on this phone* with its steps and the webauthn.io tip, then the heading *Creating a passkey from a computer* with its steps (M26). The *Codes* heading and the *Codes* tab stay while TOTP codes are off. The Info page has no *Show passkeys* and no *Show codes* button. No settings, no status. | **G1g M7** (one page: intro → Creating a passkey → computer → Setup → Attestation → Warning → buttons); **G1g M19** as far as it puts the Warning section at the very bottom before *Show passkeys* and shows "Accepted" in its header; **G1g M20** (a *Show passkeys* button at the bottom of the Info page); **G7 M36** as far as it adds the buttons *Show codes* and *Show passkeys* |
| M11 | **The Info intros.** The *KeltKey* tab's intro (`info_keltkey_intro`) says that KeltKey keeps the secret keys of passkeys and, optionally, of TOTP codes in the phone's StrongBox where possible and otherwise protected by the TEE, that a key cannot be exported, not even by KeltKey, and that stealing it would take an attack on the phone's hardware or its TEE; it makes no claim that such an attack would be noticed, because an attack on the TEE need not leave a trace. Under its *Passkeys* heading, `info_keltkey_passkeys` says that a passkey's key is protected by the phone's StrongBox or TEE from the moment it is created and never existed anywhere else, and that, because it cannot be exported, it is as safe as the phone's hardware allows; under its *Codes* heading, `info_keltkey_codes` says that a code's key is imported from outside and then protected by the phone's StrongBox or TEE, cannot be exported from the phone either, and that stealing it would take the same attack on the phone's hardware or its TEE, but that the site and possibly the source still hold copies. All three follow the vocabulary of M24. The *Passkeys* intro (`info_passkeys_intro`) and the *Codes* intro (`info_codes_intro`) are short: what passkeys or TOTP codes are, and that a KeltKey key cannot be exported, so, like a hardware security key or token, it can be neither synced nor backed up; the codes intro also says that KeltKey keeps codes if they are turned on in Settings, with "Settings" as a link to the Settings tab (M34), and shows each only after a confirmation. The passkeys intro does not mention codes, and neither intro says "also". The Welcome page keeps `onboarding_what`. The texts are in §8. | — |
| M12 | **While KeltKey is turned off after setup, the *Settings* item shows a badge on every main tab**, and the *Passkeys* and *Codes* tabs show a card whose button *Open passkey settings* opens Android's passkey settings directly, the same action as *Open passkey settings* on the setup step and the Settings tab, with the same fallback to Android's settings and the same fallback hint. The Settings tab shows no card. | — |
| M13 | **The card is dismissible until the next fresh start.** Nothing is stored. | — |
| M14 | **The Welcome page's intro adds one sentence about codes, and its sync paragraph also covers codes.** The intro's passkey sentences keep their meaning in the vocabulary of M24. The layout and the checkbox statement's text stay as they are. | **G1g M2** (the unchanged intro `onboarding_what`, and the fourth paragraph's wording) |
| M15 | **An unknown provider status before setup is done shows the setup step**, because setup is most likely still needed. Once the user has opened Android's passkey settings from it and returned, a *Continue* button lets them go on while the status stays unknown; that stores *setup done*. | **G1g M13** (an accepted user with an unknown status starts on the passkey list) for the case that setup is not done |
| M16 | **Every Settings section is one collapsible header followed by its controls, all inside one frame.** The frame is the look of the Info page's collapsible sections without the Warning's red (`InfoSection`, as the *KeltKey* tab's *Open-source licenses* section): a full-width outlined card with 16 dp padding, around the whole section: the header, the explanation while expanded and the controls, which stay visible while the explanation is collapsed. Sections are separated by the tab's existing spacing. The header row shows the section heading (for example *Passkey provider*) with a chevron; it is a heading, reads its expanded or collapsed state and has a show / hide click label. Expanded, the explanation follows the header; the section's controls always follow below, whether the explanation is collapsed or not. There is no separate heading line and no *Explanation* row. The sections, in order: *Passkey provider*, *Attestation*, *TOTP codes*, *Key storage for codes*, *Start view*. *Passkey provider*: the explanation holds `settings_provider_intro`, the setup steps and the service-limit hint (M5), without the "not Preferred" hint; below the header, the provider status row (M29), then by provider status: `Unknown` and `Disabled`, *Open passkey settings* (with the fallback hint) below the row and no button in the explanation; `Enabled`, no button below the row, and *Open passkey settings* (with the fallback hint) as the last item of the explanation, so it is hidden while collapsed. *Attestation*: the explanation holds the two attestation paragraphs; the control is the *Send attestation when a site asks for it* switch. *TOTP codes*: a very brief explanation; the *Enable TOTP codes in KeltKey* switch. *Key storage for codes*: the explanation of the key-storage choice; the controls are the three key-storage choices (M18). *Start view*: the explanation of the start view; the control is the start-view choice (M19). The setup step keeps its own layout: it shows its intro, the provider status row, steps, both hints and button expanded (M5). | — |
| M17 | **A Settings switch *Enable TOTP codes in KeltKey*, on after installation, stored in `app_settings`.** While it is off: the *Codes* tab is not in the navigation bar; stored codes and their keys stay untouched; shared pictures and `otpauth://` / `otpauth-migration://` links are dropped with an INFO log; the Info page's *Codes* tab stays, and the *KeltKey* tab's *Codes* heading still switches to it; the controls of *Key storage for codes* and *Start view* are shown disabled, and their headers can still be expanded. The "turned off" card needs no change of its own: it is never seen on a hidden tab. | **G7 T34** (a share or link with an acceptance switches to the Codes result screen at once) while TOTP codes are off |
| M18 | **A key-storage choice per algorithm, *TEE \| StrongBox*, for SHA-1, SHA-256 and SHA-512, always all three shown.** *StrongBox* means that new codes of that algorithm try StrongBox first and use the TEE if it fails; *TEE* means they go into the TEE only. A stopped algorithm of an earlier version reads as *TEE*. The user can switch any algorithm to either option at any time; switching to *StrongBox* changes nothing else, and the same rules switch it to *TEE* again. KeltKey switches an algorithm to *TEE* by itself (a) at once when a StrongBox import of that algorithm fails, that is, when Android throws on the import (M33), and (b) after three consecutive *Code rejected, retry* on StrongBox keys of that algorithm, counted as before. In both cases the check screen tells the user with an inline panel, never a dialog; the *Stop using StrongBox / Keep trying* dialog is removed. No choice ever touches an existing key. | **G7 M9** (at three, offer *Stop using StrongBox* / *Keep trying*); **G7 M27** as far as a stop is undone by *Try StrongBox again for ‹algorithm›* (no control destroys keys in bulk still holds); **G7 T6** (StrongBox is tried while the algorithm is not stopped) |
| M19 | **A start-view control, a two-option segmented button *Passkeys \| Codes*, default *Passkeys*,** in the Settings section *Start view*. | — |
| M20 | **The product name and the app name are separate.** A non-translatable `product_name` "KeltKey" is defined once; `app_name` is derived from it: "KeltKey" in release builds and `product_name` + " Beta" ("KeltKey Beta") in debug builds, without writing the literal twice. The debug build's package stays `net.keltsch.keltkey.dev`; only its displayed name changes from "KeltKey Dev" to "KeltKey Beta". `app_name` is used only for the launcher and service label, the small and the large logo heading, texts that quote what Android itself shows ("Save another way → KeltKey Beta", "Turn on KeltKey Beta under Additional services", "choose KeltKey Beta", and the status lines' "Turn on KeltKey Beta in Android's passkey settings" of M28), and KeltKey's entries in the system passkey sheet. Every other text passes `product_name`. The debug reference hash of `welcome_confirm` changes, so the debug build asks for acceptance once more. | **G1h M2** (the condition text is `welcome_confirm` with `app_name`); **G1g T22** (the attested explanations are formatted with `app_name`); **I18n M5** as far as the debug build overrides `app_name` in a `strings.xml` |
| M21 | **Installing the new debug build (KeltKey Beta) over the previous KeltKey Dev keeps all its data.** The applicationId (`net.keltsch.keltkey` with `applicationIdSuffix = ".dev"`), the database name, the SharedPreferences file names and the Keystore alias prefixes do not change; after the update the launcher label reads "KeltKey Beta" instead of "KeltKey Dev". This is checked in `tasks.md` and on the device. | — |
| M22 | **The platform splash screen has a black background in the dark theme**, set by a `values-night` theme (`windowSplashScreenBackground`). The light theme is unchanged. | — |
| M23 | **The README gets a section with Mermaid flow graphs of the screens:** start and gates; the main navigation (tabs, (i), the Info tabs and the *KeltKey* tab's headings, the "turned off" card, back); the add-code screens (camera, text, check, result, and the picture, share and link paths). | — |
| M24 | **One key-storage vocabulary in every user-visible text.** Place: a key is *kept in* the phone's security chip (StrongBox), or *protected by* the phone's trusted execution environment (TEE); no text says a key is created, stored, kept or imported "in" the TEE. Texts with room (the intros, the attestation explanation, the unknown-level explanations) use the long form "kept in the phone's security chip (StrongBox) or protected by its trusted execution environment (TEE)"; short texts (errors, the passkey sheet line, the copies box, the import advice, the screen-lock gate, the attested and broken explanations) use the short form "protected by the phone's StrongBox or TEE". Leaving: a KeltKey key "cannot be exported" ("not even by KeltKey" where the text names who), never "copied out" or "copied". Texts about copies that exist outside KeltKey (the site, the source, pictures, links, another app's export) keep their wording. The pill labels (`security_level_unknown_secure`, `code_security_level_unknown_secure`: *StrongBox or TEE*) and `settings_totp_explanation` are unchanged. The texts are in §8.2. | **G7 M50** (every text says "in the phone's StrongBox or TEE", with the long forms "StrongBox (security chip) or TEE (trusted execution environment)"); **I18n M11** as far as `create_entry_description` says the passkey "cannot be copied" and `explain_strongbox`, `explain_tee`, `explain_unknown_secure` say "cannot be copied out" (I18n §15); **G1b §12** (the explanation texts of the StrongBox, TEE and Broken pills); **G1g M18** as far as `attestation_explanation` says "cannot be copied out"; **G1g M21** as far as the attested explanations say "cannot be copied out"; **G7 M47** as far as `copies_keltkey` says the key "cannot be copied out of KeltKey" |
| M25 | **Moving to the trash is named as such; only a real deletion says "delete".** A working entry's red trash-can icon in the detail screen's top bar (a TalkBack label only) and its TalkBack custom action read *Move to trash* (`delete`, `code_delete`). Each list's trash section header reads *Trash (N)* (`recently_deleted_header`, `codes_recently_deleted_header`); the pill of an entry in the trash reads *In trash* (`deleted_pill`, `code_deleted_pill`); a ghost row's TalkBack note reads "moved to trash, will be removed …" (`ghost_row_a11y`, `code_ghost_row_a11y`); an open code ghost's warning starts "Moved to trash." (`code_ghost_warning`). A broken entry's top-bar action and its custom action delete it for good without the trash, so they look and read as *Delete now* on a ghost: the delete-forever icon in the error colour, labelled *Delete now* (`delete_now`, `code_delete_now`), for passkeys and codes. Texts that really delete or are about something else keep their wording: `delete_now`, `code_delete_now`, `prompt_delete_title`, `prompt_delete_code_title`, `label_scheduled_deletion`, `code_label_scheduled_deletion`, `explain_deleted`, `explain_code_deleted`, `error_key_invalidated`, `picture_delete_code`, `picture_delete_export` and the `copies_*` texts. Translations use the localized Android term for the trash. The texts are in §8.3. | **G1f M6** as far as the working entry's top-bar action reads *Delete* and the broken entry's is *Delete* with the red `Icons.Filled.Delete`; **G1f M8** (the *Deleted* pill); **G1f M20** as far as a ghost row reads "deleted, will be removed …" and the custom action of working and broken rows reads "Delete"; **G1f M21** as far as it names the section *Recently deleted*; **G1f M22** (the header `Recently deleted (N)`); **G7 M20** as far as it names the header *Recently deleted (N)*; **G7 M21** as far as the warning starts "Deleted." |
| M26 | **The Info page's *Passkeys* tab has two plain heading blocks.** *Creating a passkey from a computer* is no longer a collapsible section: it is a heading with its steps below, styled exactly like the block before it (a heading with heading semantics, no card, no chevron, not tappable). The block before it is headed *Creating a passkey on this phone* (`onboarding_create_heading`), to pair with *from a computer*. Order of the tab: logo and app name, intro, Warning section, *Creating a passkey on this phone* (steps and the webauthn.io tip), *Creating a passkey from a computer* (steps). The header summary `info_computer_summary` and the section's expansion state are removed. | **G1g M9** (the computer section is collapsible and collapsed by default); **G1g T19** (its header summary "Scan a QR code with this phone"); **G1g T9** as far as the computer section is an `InfoSection`; **G1g M8** as far as its heading reads "Creating a passkey" |
| M27 | **Copyright and open-source licenses at the bottom of the Info page's *KeltKey* tab.** Below the *Codes* block: the line "© 2026 Joachim Keltsch · MIT License", from non-translatable strings (the holder and the year are fixed, "MIT License" is the license's name); the KeltKey logo is the maintainer's own work and gets no credit. Below the line, a collapsed section *Open-source licenses* (translatable heading) with the look of the Info page's collapsible `InfoSection` (without the Warning's red). Expanded, it shows first the license texts, directly below the section header without a subheading, each once, in full and not collapsible (the length is accepted: the texts are a legal requirement): KeltKey's `LICENSE` headed "MIT License · KeltKey", one full copy of the Apache License 2.0 headed "Apache License 2.0", which every Apache-licensed part refers to, then the text of every further license a part names, each headed "‹license name› · ‹component›" with the one component it belongs to ("BSD 3-Clause License · libyuv (in Camera Core)"). Then the subheading *Included components* with one line per third-party part shipped in the APK: its name, its version where the generator provides one, and its license or licenses. KeltKey has no line there: the copyright line above the section and the heading of its MIT text name it. libyuv, which CameraX's `camera-core` includes under the BSD 3-Clause License, has its own line "libyuv (in Camera Core) · BSD 3-Clause License" (no version: the generator gives none), and the Camera Core line names only its own license, "Camera Core 1.6.2 · Apache License 2.0" (T21). Then the subheading *Notices* with the contents of every NOTICE file a shipped library contains (Apache License 2.0 §4(d)). License and NOTICE texts, their headings and the component lines are shown in English in every locale; only the section heading and the subheadings *Included components* and *Notices* are translated. The shipped parts are those of the variant's runtime classpath (the AndroidX libraries, Jetpack Compose, kotlinx-coroutines, the Kotlin standard library, ZXing core and their transitive dependencies) plus the Material Symbols icons copied into `res/drawable` (Apache License 2.0, Google), which are no Gradle dependency and have a manually maintained entry. Build-only and test-only artifacts (KSP, the Room compiler, Gradle plugins, JUnit, the org.json test dependency) and BOMs are not listed. The list is generated at build time by the AboutLibraries Gradle plugin, used at build time only: no AboutLibraries runtime library is shipped; KeltKey reads the generated JSON with Android's built-in `org.json` and draws the section itself in Compose (T17–T20). A unit test fails if a shipped `implementation` dependency, the Apache License 2.0 text, the MIT text, the Material Symbols entry or the libyuv line is missing, or if a license text other than the Apache License 2.0 is not labelled with exactly one component (T20). | **I18n T3** as far as a string with a natural-language word is never non-translatable (`mit_license` "MIT License", `copyright_holder`) |
| M28 | **The provider status lines state the status first and then tell the user how to resolve it.** `status_enabled`: "Turned on."; `status_disabled`: "Turned off. Turn on ‹app name› in Android's passkey settings."; `status_unknown`: "Status unknown: make sure ‹app name› is turned on in Android's passkey settings." The two instructions name the instance as Android lists it in its passkey settings, so they take `app_name` ("KeltKey Beta" in debug builds), not `product_name` (M20); "Turned on." has no name. The same lines are shown on the setup step and on the Settings tab. The TalkBack text of the badged Settings item (`nav_settings_off`, "Settings, KeltKey is turned off") is unchanged. | **G1g M10** (the status texts "%1$s is turned on", "Not turned on yet" and "Status unknown"); **G1g M13** as far as an unknown status reads plain "Status unknown" with no hint |
| M29 | **One provider status row, an icon followed by the status line (M28), on the setup step and on the Settings tab.** Turned on: a check-circle icon in the theme's primary colour. Turned off: a warning icon in the error colour. Unknown: a question-mark-circle icon in the `onSurfaceVariant` colour. The setup step shows this row in place of its plain status text; it only ever shows the turned-off and the unknown row, because turning KeltKey on closes it. On the Settings tab, *Passkey provider* with an unknown status shows the row below the section header, then *Open passkey settings* below it, and no button in the explanation; the turned-off and turned-on layouts are unchanged (M16). | — |
| M30 | **The Welcome warning's backup paragraph gives the reason first.** `welcome_no_backup`'s first sentence "There is no backup." becomes "Because the keys are protected by the phone's StrongBox or TEE and cannot be exported, they can be neither synced to other devices nor backed up.", and the second sentence states the consequence: it starts "So make sure you can sign in …"; the rest of the paragraph, the heading `warning_heading` ("Warning: there is no backup") and `welcome_confirm` stay as they are, so no new acceptance is asked for. | **G7 §12** as far as `welcome_no_backup` starts "There is no backup." and its second sentence starts "Make sure" |
| M31 | **The StrongBox pills add a concrete image of what extracting the key would take.** `explain_strongbox` and `explain_code_strongbox` end with the sentence "Getting it out would take something like grinding the chip open and probing it with lasers." The TEE pills (`explain_tee`, `explain_code_tee`) and the unknown-level pills (`explain_unknown_secure`, `explain_code_unknown_secure`) do not get it, because a TEE key can also be attacked through software. | — |
| M32 | **"Backed up" means making a backup copy, in every language.** Every translation of a text that says a key cannot be backed up, or that speaks of a backup, uses the localized Android term for a backup (as in Settings › System › Backup), preferably the noun ("a backup"), and never a verb that also means "secure", "protect" or "safeguard" (German "sichern"/"gesichert", a bare French "sauvegarder"), because the texts are about keys that stay protected and only cannot be copied for a backup. Established backup nouns that contain the word for security (Spanish and Portuguese "copia/cópia de segurança/seguridad", Hungarian "biztonsági mentés") are fine. "Synced" uses the localized Android term for sync. The catalog records this as the *backup, backed up, synced* term and cites it in the context of every key that mentions a backup; the English texts stay as they are. | — |
| M33 | **A StrongBox import that Android accepts is kept in StrongBox; KeltKey reads no key properties after it.** `TotpKeyStore.import` with `setIsStrongBoxBacked(true)` records `STRONGBOX` once `KeyStore.setEntry` and `KeyStore.getKey` have returned, without reading `KeyInfo`: Android imports a StrongBox-backed key into StrongBox or throws, and never falls back to the TEE or to software (§6.4). Only an exception from `setEntry` or `getKey` is a failed StrongBox import (M18 a); it deletes the alias, switches the algorithm to *TEE* and goes on with the TEE key as before. The log line is `TOTP: imported kt_… into STRONGBOX`, as for every import. A TEE import is unchanged: KeltKey reads `KeyInfo`, refuses a software key and a key whose authentication is not enforced by secure hardware, and records the level it read. Passkeys (`HardwareKeyStore`, generated EC keys) are unchanged. | **G7 M7** as far as the level of a StrongBox import is read from `KeyInfo.securityLevel`; **G7 T5** as far as `getKeySpec(key, KeyInfo::class.java)` reads the level of a StrongBox import |
| M34 | **"Settings" in the Info *Codes* tab's intro is a link to KeltKey's Settings tab.** In `info_codes_intro` ("… keeps them if they are turned on in Settings."), the word "Settings" is a text link: tapping it leaves the Info page and shows the *Settings* tab, as a tap on *Settings* in the navigation bar does; back from there leaves the app, as on every main tab. TalkBack announces it as a link. Every translation marks which of its words are the link (T22). The rest of the intro stays plain text. | — |
| M35 | **A broken entry's detail screen shows a recovery box.** For an entry whose key is gone, outside the trash or in it, a neutral information box in the card style of the copies box (G7 M47: `secondaryContainer`), always open, without a chevron and without a toggle, with the heading and the recovery steps of §8 (*Recovering this code*, *Recovering this passkey*). On a broken code's management screen it replaces *Where copies of this key may exist*; a code with a key keeps the copies box unchanged. On a broken passkey's detail screen it stands below the detail card, where the code screen has its box. `explain_broken` keeps its text; `explain_code_broken` names the entry and KeltKey instead of an ambiguous "it" (§8.2). | **G7 M47** as far as the copies box is shown on every code's management screen |

### 0.2 Design decisions

| # | Decision | Overrules | § |
|---|---|---|---|
| T1 | **`setup done` is a stored `Boolean` in `app_settings`** (key `provider_setup_done`), set by `MainActivity` whenever it reads `Enabled` while a current acceptance exists, and by the setup step's *Continue* while the status is `Unknown` (M15). It is never cleared by the app; *Clear storage* clears it. | — | §2 |
| T2 | **The gates are one pure function, `gateScreen(gates)`,** over `Gates(deviceSecure, accepted, provider, setupDone)`. `AppScreen` gains `SCREEN_LOCK` and `SETUP`; gate screens are shown, never requested for their own sake. While a gate screen is shown, `MainActivity` sets `requested = MAIN` and `view = startView(…)`, so the start view follows once the last gate is passed, also when the screen-lock gate interrupts a session. | **G1g T6** (the destinations and the rules of `startScreen` / `shownScreen`) | §3 |
| T3 | **`MainView` is `PASSKEYS, CODES, SETTINGS`,** initially `startView(totpEnabled, startView)`. `shownView(view, totpEnabled)` is the only way the main screen reads `view`, so *Codes* is never shown while TOTP codes are off. | **G7 T13** (`MainView` is `CODES, PASSKEYS`, initially `CODES`) | §3 |
| T4 | **The Info tab is a saveable `InfoTab { KELTKEY, PASSKEYS, CODES }` in `MainActivity`**, initially `KELTKEY` and set to `KELTKEY` whenever (i) opens the page; the tab row and the *KeltKey* tab's headings change it. There is no rule function for it, because the tab (i) opens on depends on no input. Switching the tab does not change `view`. | — | §3, §7 |
| T5 | **`mayReceive()` drops a share or a link while a gate screen would be shown or TOTP codes are off,** each with an INFO log naming the reason. It is the only entry point for received input. | **G7 T34** for the gate and TOTP-off cases | §3.1 |
| T6 | **The card's dismissal is a `rememberSaveable` Boolean in `MainActivity`'s composition**, next to `view`. It survives a rotation and a process restore and is `false` after a fresh start. | — | §3.1 |
| T7 | **The scroll machinery of the Info page is removed:** `InfoScroll`, `infoScrollTarget`, `setupScrollOffset`, `bottomFill`, `setupExpandedByDefault`, the `onPlaced` measurements and the bottom fill, with their tests. | **G1g T23**, **G1g T24**, **G1g T25** | §7 |
| T8 | **One `KeltKeyTopBar(onOpenInfo)` composable** is the top bar of all three main tabs. `InfoAction` is a plain `IconButton`. | **G7 T23** | §4 |
| T9 | **`ProviderStatusRow(state)` in `ProviderSetup.kt` draws the whole status row (M29) and is the only caller of `providerStatusText`,** which becomes private: it fills `status_disabled` and `status_unknown` with `app_name` and reads `status_enabled` without an argument (M28). One composable owning icon, tint and text is chosen over a `StatusRow(icon, tint, text)` that each screen fills, because the two screens cannot then pair a text with the wrong icon. The question-mark icon is the Material Symbols "help" icon (filled) copied into `res/drawable/ic_help.xml`, because `material-icons-core` has no `Help` icon and `material-icons-extended` is not added for one icon. | — | §5.2 |
| T10 | **The keys-destroyed note reads two `EXISTS` queries**, one on `credentials` and one on `totp_entries`, trashed rows included, on `Dispatchers.IO` whenever the screen-lock gate is shown. New DAO queries, no schema change. | — | §5.1 |
| T11 | **`totp_enabled` (Boolean, default `true`) and `start_view` (`"PASSKEYS"` or `"CODES"`, default `"PASSKEYS"`) live in `AppSettings`**, written with `commit()`. | — | §2 |
| T12 | **The key-storage choices keep `TotpSettings`' existing keys:** an algorithm is on *StrongBox* (`useStrongBox` is `true`) exactly while `sb_stopped_<ALG>` is `false`, so existing stops read as *TEE* and nothing is migrated. Every change of the choice, by the user or by KeltKey, sets `sb_failures_<ALG>` to 0 in the same commit; tapping the option that is already selected is no change and writes nothing. The rules are in `StrongBoxRules`; `TotpImporter` switches an algorithm to *TEE* on a failed StrongBox import, `TotpSettings.recordRetry` at the third rejection. | **G7 M9** as far as the counter is reset only by *Code accepted* on a StrongBox key | §6.2 |
| T13 | **The check screen's StrongBox message is an inline panel,** chosen over a snackbar because the automatic fingerprint prompt covers the screen right after the check screen opens, and a snackbar would time out under it. It is `CheckState.strongBoxNotice` and stays while that entry's check screen is shown. The TEE key's automatic prompt follows a third rejection without waiting for an answer. | — | §6.3 |
| T14 | **`app_name` is generated by Gradle (`resValue`) from `product_name`,** which `app/build.gradle.kts` reads from `values/strings.xml`. `app/src/debug/res/values/strings.xml` is deleted. The pin test pins one reference hash, because release and debug now format `welcome_confirm` with the same `product_name`. | **G1h T8** (one pinned constant per build); **I18n T3** as far as `app_name` is a key of `values/strings.xml` | §9.1 |
| T15 | **`Theme.KeltKey` gets a parent `Base.Theme.KeltKey`** holding the splash icon; `values-night/themes.xml` redefines only `Theme.KeltKey` with the black splash background. | — | §9.2 |
| T16 | **Every `DELETE_FOR_GOOD` looks `ButtonLook.DELETE_NOW`** (M25): in `PasskeyActions.kt`, `cardButtons(BROKEN)` is `CardButton(DELETE_NOW, DELETE_FOR_GOOD)`, and `lookOf` maps `DELETE_FOR_GOOD` to `DELETE_NOW` in every state, so `listRowActions(BROKEN)` follows. Icon, colour and words all follow from the look: `TopBarIcon` draws `ic_delete_forever` in the error colour with `texts.deleteNow`, `lookLabel` gives `texts.deleteNow`, and the swipe background already draws `ic_delete_forever` for `DELETE_FOR_GOOD`. `ButtonLook.DELETE` remains only for `MOVE_TO_TRASH`. `PasskeyActionsTest` expects `DELETE_NOW` for the broken state in `cardButtons` and `listRowActions`. | **G1f T20** as far as only a ghost's `DELETE_FOR_GOOD` looks `DELETE_NOW` | §8.3 |
| T17 | **The license list comes from the AboutLibraries Android Gradle plugin 15.3.0** (`com.mikepenz.aboutlibraries.plugin.android`, from the artifact `com.mikepenz.aboutlibraries.plugin:aboutlibraries-plugin`, whose general plugin is `com.mikepenz.aboutlibraries.plugin`; Apache License 2.0), applied to `:app` only, in `offlineMode` with `includePlatform = false`, the config folder `app/aboutlibraries/` and only the fields KeltKey shows. For each variant it writes `raw/aboutlibraries.json` into a generated resource folder, read as `R.raw.aboutlibraries`. The Android plugin is chosen over the general plugin with a checked-in JSON exported by hand, because it regenerates the list from the variant's resolved dependencies on every build, so the list cannot go stale. Offline mode is chosen because online mode downloads license texts from spdx.org during the build, silently leaves a text out when the download fails, and returns SPDX template markup (`<<var;name=copyright;…>>`); the texts are checked in instead (§9.3). | — | §9.3 |
| T18 | **KeltKey's own task `collect<Variant>LicenseTexts` writes `raw/keltkey_license.txt` and `raw/third_party_notices.json`** into a second generated resource folder of each variant: a copy of the repository's `LICENSE`, and the contents of every NOTICE file in the variant's runtime artifacts, because the plugin collects no NOTICE files. Collecting them in the build is chosen over a checked-in resource, because a dependency change brings its NOTICE file along without anyone having to notice it. An artifact that cannot be read fails the build. | — | §9.3 |
| T19 | **KeltKey parses the three raw resources with Android's `org.json` and draws the section in Compose** (`ui/onboarding/Licenses.kt`): a pure `parseLicenseInfo` that the unit tests run on the JVM with the existing `org.json` test dependency, and an `InfoScreen` that reads the resources once on `Dispatchers.IO`. If reading or parsing fails, the section shows only the line "MIT License · KeltKey" and the failure is logged; the Info page never crashes on it. | — | §7.1 |
| T20 | **`LicenseDataTest` guards the generated data of the release variant:** every `implementation(libs.…)` dependency of `app/build.gradle.kts` is listed, every license an entry names has its text, the Apache License 2.0 text and the Material Symbols entry are there, `keltkey_license.txt` equals `LICENSE`, every license text other than the Apache License 2.0 belongs to exactly one component and its heading names it (the BSD 3-Clause License credited by `androidx.camera:camera-core` in the generated data and shown as the libyuv line, Camera Core without it), KeltKey has no line in the component list, and no entry is an AboutLibraries (`com.mikepenz`) artifact. A new dependency that brings a license of its own fails it until `COMPONENT_LICENSES` labels that license (T21). The unit test tasks depend on the two generating tasks of the release variant. | — | §10 |
| T21 | **A license that belongs to one component is labelled by a hand-written mapping, `COMPONENT_LICENSES` in `Licenses.kt`,** as Material Symbols has a hand-written entry (§9.3). Each `ComponentLicense(hostUniqueId, licenseId, uniqueId, name)` moves the license `licenseId` from the generated part `hostUniqueId` to a part of its own, `name` without a version, and heads that license's text "‹license name› · ‹name›". The only entry is `ComponentLicense("androidx.camera:camera-core", "BSD-3-Clause", "libyuv", "libyuv (in Camera Core)")`. The mapping is applied when parsing, not in the checked-in build configuration, so the generated `aboutlibraries.json` stays what the plugin read from the POMs (BSD-3-Clause on `camera-core`) and `LicenseDataTest` can check that the mapping still matches it. `GENERIC_LICENSE_IDS = setOf("Apache-2.0")` is the only license whose text is headed by its name alone; every other license without a mapping entry is shown unlabelled, and `LicenseDataTest` fails on it. The label "libyuv (in Camera Core)" is non-translatable data like the generated part names: a Kotlin constant, not a string resource, shown in English in every locale. "in Camera Core" is not composed from a translatable "in %1$s" pattern, because the line around it (the component name, the host part's name and the license name) stays English in every locale too (R15.4); `keltkey-i18n.md` names it with the other license data. | — | §7.1 |
| T22 | **The link text is a key of its own, `info_codes_settings_link`, inserted into `info_codes_intro` through `%2$s`.** Each translation writes the linked words in the form its sentence needs (Polish "Ustawieniach", Finnish "Asetuksissa", Turkish "Ayarlar’da", Japanese "「設定」") and puts `%2$s` where its grammar needs it, so the link fits every language's case, word order and script; lint (`StringFormatMatches`) and `TranslationCatalogTest` already fail a folder that drops `%2$s`. Chosen over marking the span inside one string, because an `<annotation>` span read with `getText()` is lost when the placeholders are formatted, and `<a>` markup in a resource needs escaping that translators get wrong; and over filling `%2$s` with `nav_settings`, because the nominative tab label breaks the languages that inflect it. `InfoScreen` formats `info_codes_intro` with `product_name` and a marker character, splits the result at the marker with the pure `splitAtMarker`, and builds an `AnnotatedString` whose middle part, the text of `info_codes_settings_link`, carries a `LinkAnnotation.Clickable`. | — | §7.2 |
| T23 | **Each recovery box is a heading, an intro paragraph, the shared step 1 and the box's own numbered steps as one string with `\n`** (`recovery_*` for passkeys, `code_recovery_*` for codes, `recovery_step_sign_in` in both), as `onboarding_create` and `info_codes_add`; each box ends with its last step. Step 1, signing in with the other sign-in method, is the same for a passkey and a code, so it is one key that both boxes show as a paragraph between the intro and their own steps, which start with "2.". One string for a box's own steps keeps their numbering and order with the translator, as in every other step list of KeltKey; the intro is a separate key because the box shows each paragraph on its own with the copies box's spacing. One `RecoveryBox(heading, paragraphs)` in `ui/credentials/RecoveryBox.kt` draws both boxes, so they cannot drift apart. A screen shows its box exactly while `!item.hasKey`, the condition of its *Broken* pill. | — | §12 |

## 1. Overview

The navigation stays state-driven (G1g T6): `MainActivity` holds a saveable `requested: AppScreen` and a saveable `view: MainView`, and the pure functions in `ui/onboarding/InfoRules.kt` decide what is shown. This change adds a gate (the screen lock) after the blocking screen without a Credential Manager and before the Welcome page, puts all gates into one function, replaces the fixed start on *Codes* by a configurable start view, lets TOTP codes be turned off, turns the stopped-algorithm concept into a *TEE \| StrongBox* choice per algorithm, splits the product name from the app name, darkens the splash screen in the dark theme, and shows the copyright and the open-source licenses of every shipped part on the Info page, generated at build time. It also records a StrongBox import of a TOTP key as StrongBox without reading the key's properties (M33), makes "Settings" in the Info *Codes* tab's intro a link to the Settings tab (M34), and shows a recovery box on the detail screen of a broken passkey or code (M35).

The stack is unchanged and locked: Kotlin, Jetpack Compose with Material 3 (BOM 2026.09.00, material3 1.4.0), `material-icons-core`, Room, SharedPreferences through `AppSettings` and `TotpSettings`, AGP 9.4.1 with the Gradle Kotlin DSL. One new build-time Gradle plugin, AboutLibraries 15.3.0 (`com.mikepenz.aboutlibraries.plugin.android`, T17), which adds nothing to the APK's code; no new runtime or test dependency (the license data is parsed with Android's built-in `org.json`, and the unit tests use the existing `org.json:json` test dependency).

No database schema change: the two new DAO queries (§5.1) are reads. The only new stored values are `totp_enabled` and `start_view` in `app_settings`; `provider_setup_done` is in `app_settings` too.

## 2. `AppSettings`

`providerSetupDone` (T1):

```kotlin
/** Set once KeltKey was seen turned on after acceptance (setup-settings-info-tabs T1); never cleared by the app. */
var providerSetupDone: Boolean
    get() = try {
        prefs.getBoolean(KEY_PROVIDER_SETUP_DONE, false)
    } catch (e: ClassCastException) {
        Log.w(TAG, "AppSettings: provider_setup_done unreadable; treating as not done", e)
        false
    }
    set(value) { prefs.edit().putBoolean(KEY_PROVIDER_SETUP_DONE, value).apply() }
```

A value of another type reads as *not done*, so it cannot crash `onCreate`; the next `Enabled` read overwrites it. `apply()` is enough: losing the disk write in a crash only means the flag is set again on the next start, because the status is still `Enabled`.

The TOTP settings (T11), in `data/AppSettings.kt`, with the enum next to the class:

```kotlin
/** The view the main screen opens on after the gates (setup-settings-info-tabs M19). */
enum class StartView { PASSKEYS, CODES }

/** Whether TOTP codes are turned on (M17). Default on; an unreadable value counts as on. */
var totpEnabled: Boolean
    get() = try {
        prefs.getBoolean(KEY_TOTP_ENABLED, true)
    } catch (e: ClassCastException) {
        Log.w(TAG, "AppSettings: totp_enabled unreadable; treating as on", e)
        true
    }
    set(value) {
        if (!prefs.edit().putBoolean(KEY_TOTP_ENABLED, value).commit()) Log.w(TAG, "AppSettings: cannot save totp_enabled")
    }

/** The chosen start view (M19). Default Passkeys; a missing, unknown or unreadable value counts as Passkeys. */
var startView: StartView
    get() {
        val raw = try {
            prefs.getString(KEY_START_VIEW, null)
        } catch (e: ClassCastException) {
            Log.w(TAG, "AppSettings: start_view unreadable; treating as PASSKEYS", e)
            null
        } ?: return StartView.PASSKEYS
        return StartView.entries.firstOrNull { it.name == raw }
            ?: StartView.PASSKEYS.also { Log.w(TAG, "AppSettings: start_view unknown; treating as PASSKEYS") }
    }
    set(value) {
        if (!prefs.edit().putString(KEY_START_VIEW, value.name).commit()) Log.w(TAG, "AppSettings: cannot save start_view")
    }
```

`KEY_TOTP_ENABLED = "totp_enabled"` and `KEY_START_VIEW = "start_view"` join the `private companion object`. A failed `commit()` is recoverable: `MainActivity` keeps the new value in its state for the rest of the run, and the next start reads the old one. The value is never logged beyond the key name.

`referenceConditionText()` formats `welcome_confirm` with `R.string.product_name` (M20).

`MainActivity` keeps `setupDone`, `totpEnabled` and `startViewChoice` as `mutableStateOf` properties. `setupDone` is read in `onCreate` and `onResume` with `acceptance` and `providerState`; `totpEnabled` and `startViewChoice` are read in `onCreate` only, because only the Settings tab changes them. `noteSetup()` runs after every read of the provider status and after Continue:

```kotlin
private fun noteSetup() {
    if (!setupDone && acceptance != null && providerState == ProviderState.Enabled) {
        appContainer.settings.providerSetupDone = true
        setupDone = true
        Log.i(TAG, "MainActivity: provider setup done")
    }
}
```

## 3. Rules (`ui/onboarding/InfoRules.kt`)

```kotlin
enum class AppScreen { SCREEN_LOCK, NO_CREDENTIAL_MANAGER, WELCOME, SETUP, INFO, MAIN }
enum class MainView { PASSKEYS, CODES, SETTINGS }    // the order of the navigation bar (M7)
enum class InfoTab { KELTKEY, PASSKEYS, CODES }      // the order of the Info tabs (M10)

/** What the gates depend on (M2). */
data class Gates(val deviceSecure: Boolean, val accepted: Boolean, val provider: ProviderState, val setupDone: Boolean)

/** Setup is pending while KeltKey is not known to be on and setup was never done after acceptance (M4, M15). */
fun setupPending(g: Gates): Boolean =
    g.accepted && !g.setupDone && (g.provider == ProviderState.Disabled || g.provider == ProviderState.Unknown)

/** The first gate that applies, in the order of M2, or null once all are passed. */
fun gateScreen(g: Gates): AppScreen? = when {
    g.provider == ProviderState.NoCredentialManager -> AppScreen.NO_CREDENTIAL_MANAGER
    !g.deviceSecure -> AppScreen.SCREEN_LOCK
    !g.accepted -> AppScreen.WELCOME
    setupPending(g) -> AppScreen.SETUP
    else -> null
}

fun isGate(screen: AppScreen): Boolean = screen != AppScreen.INFO && screen != AppScreen.MAIN

/** Where a fresh start opens (M6): the first gate, else the main screen. Never INFO. */
fun startScreen(g: Gates): AppScreen = gateScreen(g) ?: AppScreen.MAIN

/** What is shown for [requested] (M2, M6): a gate while one applies; a requested gate once passed shows MAIN. */
fun shownScreen(requested: AppScreen, g: Gates): AppScreen =
    gateScreen(g) ?: if (isGate(requested)) AppScreen.MAIN else requested

fun backTarget(shown: AppScreen): AppScreen? = when (shown) {
    AppScreen.INFO -> AppScreen.MAIN                 // the tab it was opened from
    else -> null                                     // a gate or MAIN: leave the app
}

/** The view after the gates (M6, M19). */
fun startView(totpEnabled: Boolean, choice: StartView): MainView =
    if (totpEnabled && choice == StartView.CODES) MainView.CODES else MainView.PASSKEYS

/** The view the main screen shows for [view] (M17): never CODES while TOTP codes are off. */
fun shownView(view: MainView, totpEnabled: Boolean): MainView =
    if (!totpEnabled && view == MainView.CODES) MainView.PASSKEYS else view

/** The navigation bar's items, in order (M7). */
fun navigationViews(totpEnabled: Boolean): List<MainView> =
    listOfNotNull(MainView.PASSKEYS, MainView.CODES.takeIf { totpEnabled }, MainView.SETTINGS)

/** The setup step's Continue: only while the status is unknown and after the user opened the passkey settings (M15). */
fun setupContinueShown(provider: ProviderState, settingsOpened: Boolean): Boolean =
    provider == ProviderState.Unknown && settingsOpened

/** The badge on the Settings item (M12); `Disabled` in MAIN implies setup done. */
fun showOffBadge(provider: ProviderState, setupDone: Boolean): Boolean =
    provider == ProviderState.Disabled && setupDone

/** The card above the Passkeys and Codes lists (M12, M13). */
fun showOffCard(provider: ProviderState, setupDone: Boolean, view: MainView, dismissed: Boolean): Boolean =
    showOffBadge(provider, setupDone) && view != MainView.SETTINGS && !dismissed
```

`StartView` is imported from `net.keltsch.keltkey.data`. `acceptanceDate` stays in this file unchanged. The gate order, the never-Info start and the never-Codes-while-off rule are owned by these functions, because they are pure and unit-tested; `MainActivity` only feeds them and applies their results.

### 3.1 `MainActivity`

State, besides the existing ones: `deviceSecure`, `entriesExist`, `totpEnabled` and `startViewChoice` as `mutableStateOf` properties, and `gates` as a computed property `Gates(deviceSecure, acceptance != null, providerState, setupDone)`.

- `deviceSecure` is read in `onCreate` and `onResume`, before `providerState`, by `readDeviceSecure()`: `getSystemService(KeyguardManager::class.java)?.isDeviceSecure`. A `null` manager is logged ERROR `MainActivity: no KeyguardManager; assuming a screen lock` and counts as secure, so a phone without the service is not locked out; the Keystore still refuses keys without a lock (`error_no_screen_lock`). A change of the value is logged INFO `MainActivity: screen lock set` / `MainActivity: no screen lock`.
- In the composition, above the `when` and next to the search texts:

  ```kotlin
  var requested by rememberSaveable { mutableStateOf(startScreen(gates)) }
  var view by rememberSaveable { mutableStateOf(startView(totpEnabled, startViewChoice)) }
  var infoTab by rememberSaveable { mutableStateOf(InfoTab.KELTKEY) }
  var offCardDismissed by rememberSaveable { mutableStateOf(false) }
  // The Settings tab's expansions (R5.8): above the screen switch, so a tab switch and the Info round trip keep them.
  var providerExplained by rememberSaveable { mutableStateOf(false) }
  var attestationExplained by rememberSaveable { mutableStateOf(false) }
  var totpExplained by rememberSaveable { mutableStateOf(false) }
  var keyStorageExplained by rememberSaveable { mutableStateOf(false) }
  var startViewExplained by rememberSaveable { mutableStateOf(false) }
  val screen = shownScreen(requested, gates)
  val shown = shownView(view, totpEnabled)
  LaunchedEffect(screen) {
      if (isGate(screen)) {
          requested = AppScreen.MAIN
          view = startView(totpEnabled, startViewChoice)
          if (screen == AppScreen.SCREEN_LOCK) addVm.leave()   // no add screen outlives the gate
      }
  }
  ```

- Welcome *Continue*: store the acceptance, log it as today, call `noteSetup()`. Nothing else: the effect above already set `requested` and `view`, and `shownScreen` shows the setup step or the start view next.
- The setup step's *Continue* (M15): `providerSetupDone = true`, `setupDone = true`, INFO `MainActivity: provider setup done (status unknown, continued by the user)`.
- (i) on any main tab: `infoTab = InfoTab.KELTKEY; requested = INFO` (M10, T4).
- Info back and system back: `requested = MAIN`; `view` is unchanged, so back returns to the tab (i) was tapped on.
- `MAIN` shows `CredentialsRoute`, `CodesRoute` or `SettingsScreen` by `shown`. `FLAG_SECURE` uses `screen == MAIN && shown == CODES && codeShows || checkCodeShows`.
- The received-share `LaunchedEffect` (`requested = MAIN; view = CODES`) stays; it cannot fire while TOTP codes are off, because `mayReceive()` dropped the input, and `shownView` would show *Passkeys* even if it did.
- The Settings tab's TOTP switch: `container.settings.totpEnabled = it; totpEnabled = it`, INFO `Settings: TOTP codes turned on` / `… off`. The start-view control: `container.settings.startView = it; startViewChoice = it`, INFO `Settings: start view ${it.name}`. Neither changes `view`: the user is on the Settings tab.
- `mayReceive()` (T5):

  ```kotlin
  private fun mayReceive(): Boolean {
      val reason = when (gateScreen(gates)) {
          AppScreen.NO_CREDENTIAL_MANAGER -> "no Credential Manager"
          AppScreen.SCREEN_LOCK -> "no screen lock"
          AppScreen.WELCOME -> "Welcome not accepted"
          AppScreen.SETUP -> "setup not finished"
          else -> if (totpEnabled) null else "TOTP codes turned off"
      }
      if (reason != null) Log.i(TAG, "Receive: dropped ($reason)")
      return reason == null
  }
  ```

  In `onCreate`, `deviceSecure`, `acceptance`, `providerState`, `setupDone` and `totpEnabled` are all read before `handleIncoming(intent)`. `onNewIntent` runs before `onResume`, so `handleIncoming` itself sets `deviceSecure = readDeviceSecure()` before it calls `mayReceive()`; a share that arrives right after the lock was removed is dropped as "no screen lock".

### 3.2 Navigation bar

```kotlin
val offBadge = showOffBadge(providerState, setupDone)
NavigationBar {
    navigationViews(totpEnabled).forEach { item ->
        when (item) {
            MainView.PASSKEYS -> NavigationBarItem(/* selected = shown == PASSKEYS, ic_passkey, nav_passkeys */)
            MainView.CODES -> NavigationBarItem(/* selected = shown == CODES, ic_pin, nav_codes */)
            MainView.SETTINGS -> NavigationBarItem(
                selected = shown == MainView.SETTINGS,
                onClick = { view = MainView.SETTINGS },
                icon = {
                    // Visual only: NavigationBarItem clears the icon slot's semantics when it has a label.
                    BadgedBox(badge = { if (offBadge) Badge() }) { Icon(Icons.Filled.Settings, contentDescription = null) }
                },
                label = {
                    val settings = stringResource(R.string.nav_settings)
                    val spoken = stringResource(R.string.nav_settings_off, stringResource(R.string.product_name))
                    Text(settings, Modifier.semantics { if (offBadge) contentDescription = spoken })
                },
            )
        }
    }
}
```

`Badge()` without content is the small dot in the theme's error colour. In material3 1.4.0, `NavigationBarItem` wraps the icon slot in `clearAndSetSemantics {}` whenever the item has a label and `alwaysShowLabel` is `true` (the default), so the label carries the announcement: TalkBack reads `nav_settings_off`, "Settings, KeltKey is turned off", while the badge is shown and "Settings" otherwise. The item's `selectable(role = Role.Tab)` adds the role and the selected state.

## 4. Top bar and card (`ui/credentials/ListParts.kt`)

```kotlin
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KeltKeyTopBar(onOpenInfo: () -> Unit) {
    TopAppBar(
        // In the title row rather than navigationIcon, so the logo gets no touch target.
        title = { Row(verticalAlignment = Alignment.CenterVertically) { /* ic_logo 52×32 dp, 12 dp gap, app_name */ } },
        actions = { InfoAction(onOpenInfo) },
    )
}

@Composable
fun InfoAction(onOpenInfo: () -> Unit) {
    IconButton(onClick = onOpenInfo) { Icon(Icons.Filled.Info, contentDescription = stringResource(R.string.info_title)) }
}
```

The top bar's title is the small logo heading and keeps `app_name` (M20). `CodeListScreen`, `CredentialListScreen` and `SettingsScreen` use it. Both list screens have the slot `offCard: @Composable () -> Unit` and wrap their whole `Scaffold` content in `Column(Modifier.fillMaxSize().padding(padding)) { offCard(); Box(Modifier.weight(1f).fillMaxWidth()) { /* the list's when */ } }`, so the card is above the search field in every state, including loading and empty, and never enters the `LazyColumn`.

```kotlin
@Composable
fun ProviderOffCard(settingsFallbackShown: Boolean, onOpenSettings: () -> Unit, onDismiss: () -> Unit)
```

- Full-width `Card` with `errorContainer` / `onErrorContainer` colours (as `WarningCard`), 16 dp outer padding at the sides and the top.
- A row: the text `provider_off_card` with `product_name` (weight 1), then an `IconButton` with `Icons.Filled.Close` and `contentDescription = provider_off_card_dismiss`.
- Below, a `TextButton` *Open passkey settings* (`open_passkey_settings`), aligned to the end; while `settingsFallbackShown`, the hint `settings_fallback` follows below it. The card keeps a `TextButton` rather than `OpenPasskeySettings`' filled `Button`, so the card's action stays secondary to the list.
- `MainActivity` passes `settingsFallbackShown` (the activity's existing state, shared with the setup step and the Settings tab), `onOpenSettings = ::openProviderSettings`, `onDismiss = { offCardDismissed = true }`, and draws the card only while `showOffCard(providerState, setupDone, shown, offCardDismissed)`.
- `openProviderSettings()` is unchanged: it opens `android.settings.CREDENTIAL_PROVIDER` for KeltKey's package, and on `ActivityNotFoundException` sets `settingsFallbackShown = true` and opens `Settings.ACTION_SETTINGS`. Both outcomes are recoverable; the card stays while the provider status is `Disabled`. When the user turns KeltKey on and returns, `onResume` reads `Enabled`, and badge and card disappear (`showOffBadge`).

## 5. Gate screens (`ui/onboarding/`)

### 5.1 Screen-lock gate (`ScreenLockScreen.kt`, new)

```kotlin
@Composable
fun ScreenLockScreen(keysDestroyed: Boolean, onSetScreenLock: () -> Unit)
```

A `Scaffold` without a top bar, like `NoCredentialManagerScreen`. A scrolling `Column` with 20 dp padding and 16 dp spacing: `AppHeader()`; the heading `screen_lock_heading` (`titleLarge`, `heading()` semantics); `screen_lock_text` with `product_name`; while `keysDestroyed`, a `WarningCard(screen_lock_destroyed_heading)` with `screen_lock_destroyed` (`product_name`); a full-width `Button` `screen_lock_button`. No `BackHandler`: `backTarget(SCREEN_LOCK) = null` leaves the app.

`MainActivity.openScreenLockSettings()`:

```kotlin
private fun openScreenLockSettings() {
    try {
        startActivity(Intent(DevicePolicyManager.ACTION_SET_NEW_PASSWORD))
    } catch (e: ActivityNotFoundException) {
        Log.w(TAG, "MainActivity: no screen-lock picker; opening the security settings")
        try {
            startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
        } catch (e2: ActivityNotFoundException) {
            Log.e(TAG, "MainActivity: no security settings either")   // the gate stays; its text says what is needed
        }
    }
}
```

Both failures are recoverable: the gate stays and nothing crashes. A `SecurityException` is not expected for these public actions and is not caught.

The keys-destroyed note (T10): `CredentialDao` gets `@Query("SELECT EXISTS(SELECT 1 FROM credentials)") suspend fun any(): Boolean`, `TotpDao` the same on `totp_entries`; `CredentialRepository.hasAny()` and `TotpRepository.hasAny()` call them. In `onCreate` and `onResume`, after `deviceSecure` is read and only while it is `false`, `MainActivity` launches in `lifecycleScope`:

```kotlin
entriesExist = try {
    withContext(Dispatchers.IO) { container.repository.hasAny() || container.totpRepository.hasAny() }
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Log.w(TAG, "MainActivity: cannot read whether entries exist (${e.javaClass.simpleName})")
    false
}
```

A failed read is recoverable: the note is not shown, the gate still is. Trashed entries count, because their keys are destroyed too. The gate passes `keysDestroyed = entriesExist`.

### 5.2 Setup step (`SetupScreen.kt`) and the shared setup content (`ProviderSetup.kt`)

`ProviderSetup.kt` holds the content shared with the Settings tab (M5):

```kotlin
/** The two setup steps (setup-settings-info-tabs M5); the second quotes Android's list, so it names app_name. */
@Composable
fun ProviderSetupSteps() { Text(stringResource(R.string.onboarding_setup_steps, stringResource(R.string.app_name))) }

/** The service-limit hint (M5), on the setup step and in the Settings tab's Passkey provider explanation. */
@Composable
fun ProviderServiceLimitHint() { Text(stringResource(R.string.onboarding_service_limit)) }

/** The "not Preferred" hint (M5), on the setup step only. */
@Composable
fun ProviderNotPreferredHint() {
    Text(stringResource(R.string.onboarding_not_preferred, stringResource(R.string.product_name)))
}

/** *Open passkey settings*, and the fallback hint after a failed attempt. */
@Composable
fun OpenPasskeySettings(settingsFallbackShown: Boolean, onOpenSettings: () -> Unit) {
    Button(onClick = onOpenSettings) { Text(stringResource(R.string.open_passkey_settings)) }
    if (settingsFallbackShown) Text(stringResource(R.string.settings_fallback))
}

/**
 * The provider status row of the setup step and the Settings tab (M28, M29, T9): a decorative icon, because
 * the text says the status, then the status line.
 */
@Composable
fun ProviderStatusRow(state: ProviderState)

/** The status line (M28); the two instructions quote Android's list, so they name app_name (§8.1). */
@Composable
private fun providerStatusText(state: ProviderState): String
```

`ProviderStatusRow(state)` is a `Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top)` with the icon, a 12 dp `Spacer` and `Text(providerStatusText(state), Modifier.weight(1f))` in the default text style. The icon, always `contentDescription = null`, by `state`:

| `state` | Icon | Tint | Text |
|---|---|---|---|
| `Enabled` | `Icon(Icons.Filled.CheckCircle, …)` | `colorScheme.primary` | `status_enabled` |
| `Disabled` | `Icon(Icons.Filled.Warning, …)` | `colorScheme.error` | `status_disabled` with `app_name` |
| `Unknown`, `NoCredentialManager` | `Icon(painterResource(R.drawable.ic_help), …)` | `colorScheme.onSurfaceVariant` | `status_unknown` with `app_name` |

`NoCredentialManager` never reaches these screens (`gateScreen`); it is grouped with `Unknown` to keep the `when` total. The row is top-aligned rather than centred, because the turned-off and unknown lines wrap to two or three lines and the icon then belongs to the first one; with a one-line text both alignments look the same, because the 24 dp icon matches the body text's 24 sp line height at the default font size. `Icons.Filled.Warning` is in `material-icons-core` (no new dependency) and, in the error colour, reads as "not working"; `Icons.Filled.Error` and `Icons.Filled.Help` exist only in `material-icons-extended`. The row has no semantics of its own: TalkBack reads only its text.

`res/drawable/ic_help.xml` is the Android vector XML published for Material Symbols Outlined "help" with fill 1 (weight 400, grade 0, 24 dp; the filled question-mark circle, like `Icons.Filled.CheckCircle` and `Icons.Filled.Warning`), downloaded from `https://fonts.gstatic.com/s/i/short-term/release/materialsymbolsoutlined/help/fill1/24px.xml`. It is kept verbatim (`viewportWidth/Height="960"`, the `pathData`, `android:autoMirrored="true"`, so the question mark follows a right-to-left layout) except that `android:tint="?attr/colorControlNormal"` is removed, as for the other copied icons (G1f §8.4); the file starts with `<!-- Material Symbols Outlined "help" (fill 1) by Google (https://fonts.google.com/icons), Apache License 2.0. -->`. The license section's Material Symbols entry already covers it (§9.3).

`SetupScreen(providerState, settingsFallbackShown, onOpenSettings, onContinue)`: a `Scaffold` without a top bar. A scrolling `Column` with 20 dp padding and 16 dp spacing: `AppHeader()`, the heading `onboarding_setup_heading`, `setup_step_intro` (`product_name`), `ProviderStatusRow(providerState)`, then a `Column` with 12 dp spacing holding `ProviderSetupSteps()`, `OpenPasskeySettings(…)`, `ProviderServiceLimitHint()` and `ProviderNotPreferredHint()`, in this order. `ProviderSetupHints` no longer exists: the two hints are separate composables because the Settings tab shows only the first (M5). `settingsOpened` is a `rememberSaveable` Boolean set before `onOpenSettings()`; while `setupContinueShown(providerState, settingsOpened)`, a full-width *Continue* (`continue_button`) follows. No `BackHandler`.

`NoCredentialManagerScreen` and `WelcomeScreen` are unchanged except that their texts pass `product_name` (§8.1).

## 6. Settings tab (`ui/settings/SettingsScreen.kt`)

```kotlin
@Composable
fun SettingsScreen(
    providerState: ProviderState,
    settingsFallbackShown: Boolean,
    onOpenSettings: () -> Unit,
    sendAttestation: Boolean,
    onSendAttestationChange: (Boolean) -> Unit,
    totpEnabled: Boolean,
    onTotpEnabledChange: (Boolean) -> Unit,
    useStrongBox: Map<TotpAlgorithm, Boolean>,
    onUseStrongBoxChange: (TotpAlgorithm, Boolean) -> Unit,
    startView: StartView,
    onStartViewChange: (StartView) -> Unit,
    providerExplained: Boolean,
    onToggleProviderExplained: () -> Unit,
    attestationExplained: Boolean,
    onToggleAttestationExplained: () -> Unit,
    totpExplained: Boolean,
    onToggleTotpExplained: () -> Unit,
    keyStorageExplained: Boolean,
    onToggleKeyStorageExplained: () -> Unit,
    startViewExplained: Boolean,
    onToggleStartViewExplained: () -> Unit,
    onOpenInfo: () -> Unit,
    navigationBar: @Composable () -> Unit,
)
```

A `Scaffold` with `topBar = { KeltKeyTopBar(onOpenInfo) }` and `bottomBar = navigationBar`. The content is a scrolling `Column` with 20 dp padding and 24 dp spacing between the sections, each a `SettingsSection` (§6.1). The expansion states `providerExplained`, `attestationExplained`, `totpExplained`, `keyStorageExplained` and `startViewExplained` are `rememberSaveable` Booleans in `MainActivity`'s composition, above the screen switch (§3.1), all `false` initially, so a tab switch, the Info round trip and a rotation keep them and a fresh start collapses them. `SettingsScreen` holds no expansion state of its own; each toggle lambda flips its Boolean in `MainActivity`.

### 6.1 Sections

```kotlin
/**
 * A Settings section (M16): the header row [title] with a chevron, which expands [explanation]; then
 * [controls], shown whether the explanation is expanded or not.
 */
@Composable
private fun SettingsSection(
    title: String,
    explained: Boolean,
    onToggleExplained: () -> Unit,
    explanation: @Composable ColumnScope.() -> Unit,
    controls: @Composable ColumnScope.() -> Unit,
)
```

`SettingsSection` replaces the former heading-plus-`SettingsExplanation` pair; `SettingsExplanation` is deleted. Layout: the frame of `InfoSection` (`ui/onboarding/InfoParts.kt`) without its warning colours, an `OutlinedCard(Modifier.fillMaxWidth(), colors = CardDefaults.outlinedCardColors(), border = CardDefaults.outlinedCardBorder())`, holding, in this order:

- the header `Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = section_show / section_hide, onClick = onToggleExplained).semantics(mergeDescendants = true) { heading(); stateDescription = section_expanded / section_collapsed }.padding(16.dp), verticalAlignment = CenterVertically)` with `Text(title, Modifier.weight(1f), style = titleLarge)` and `Icon(KeyboardArrowDown / KeyboardArrowUp, contentDescription = null)`. This is `InfoSection`'s header, modifiers in the same order (the padding inside `clickable`, so the touch ripple fills the card's width), without its summary line. The header is always enabled;
- a `Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp))` with 12 dp spacing holding, while `explained`, a `Column(Modifier.fillMaxWidth())` with 12 dp spacing holding `explanation`, and then `controls()`. The padding is that of `InfoSection`'s content, so the header's 16 dp and this column's 16 dp give the section 16 dp padding on every side, collapsed or expanded.

`SettingsSection` stays private in `SettingsScreen.kt` rather than reusing `InfoSection`, because `InfoSection` has no slot for content that stays visible while collapsed; the shared look is the `OutlinedCard` with its default colours and border and the 16 dp padding. The card has no semantics of its own: TalkBack reads the header, the explanation and the controls as before. The disabled look of sections 4 and 5 while TOTP codes are off is unchanged (below). The content `Column` of `SettingsScreen` keeps its 20 dp padding and 24 dp spacing between the cards.

No animation, as `InfoSection`. TalkBack reads the header as one element, for example "Passkey provider, heading, collapsed, double-tap to show".

1. **Passkey provider** (`settings_provider_heading`, `providerExplained`).
   - Explanation: `Text(stringResource(R.string.settings_provider_intro, productName))`, `ProviderSetupSteps()`, `ProviderServiceLimitHint()`; while `providerState == Enabled`, followed by `OpenPasskeySettings(settingsFallbackShown, onOpenSettings)` as the last item. No `ProviderNotPreferredHint()` (M5). The intro ends with a colon and leads into the steps; it is Settings-only, so it stays in `SettingsScreen.kt` rather than `ProviderSetup.kt`.
   - Controls: `ProviderStatusRow(providerState)` (§5.2) for every status, then by `providerState`:
     - `Enabled`: nothing else.
     - `Disabled`, `Unknown`: `OpenPasskeySettings(settingsFallbackShown, onOpenSettings)`.
     - `NoCredentialManager` never reaches the Settings tab (`gateScreen`); it is grouped with `Unknown` to keep the `when` total.
   - `SettingsScreen.kt` has no status row of its own: the private `StatusRow` is deleted, and the imports of `Icons.Filled.CheckCircle`, `Icons.Filled.Warning`, `ImageVector`, `Color`, `Spacer`, `width` and `providerStatusText` go where nothing else in the file uses them.
   - The setup step (§5.2) shows the same `ProviderStatusRow`, inside its own layout.
2. **Attestation** (`attestation_heading`, `attestationExplained`). Explanation: `attestation_explanation`, `attestation_explanation_turn_off` (both `product_name`). Control: the switch row (the whole row `toggleable` with `Role.Switch`, the label `attestation_toggle` with weight 1, the `Switch` with `onCheckedChange = null`).
3. **TOTP codes** (`settings_totp_heading`, `totpExplained`). Explanation: `settings_totp_explanation` (`product_name`). Control: the switch row `settings_totp_toggle` (`product_name`) for `totpEnabled`, always enabled.
4. **Key storage for codes** (`settings_key_storage_heading`, `keyStorageExplained`). Explanation: `settings_strongbox_explanation` (`product_name`). Controls: for each of `TotpAlgorithm.entries` (SHA-1, SHA-256, SHA-512), in that order, a `Column(Modifier.fillMaxWidth())` with 8 dp spacing holding
   - the label `Text(stringResource(alg.labelRes))`;
   - a full-width `SingleChoiceSegmentedButtonRow` with two `SegmentedButton`s: `security_level_tee` (`selected = !on`), then `security_level_strongbox` (`selected = on`), where `on = useStrongBox.getValue(alg)`; `onClick = { if (on != toStrongBox) onUseStrongBoxChange(alg, toStrongBox) }` with `toStrongBox = false` for *TEE* and `true` for *StrongBox*; `shape = SegmentedButtonDefaults.itemShape(index, 2)`; `enabled = totpEnabled`.

   The label stands above its segmented row, as the start-view label did, so it keeps its width at large font sizes; `SegmentedButton` gives both options equal weight in the row. The guard in `onClick` keeps a tap on the selected option from counting as a change (T12). TalkBack reads the label, then each option with its selection state.
5. **Start view** (`settings_start_view_heading`, `startViewExplained`). Explanation: `settings_start_view` (`product_name`). Control: a full-width `SingleChoiceSegmentedButtonRow` with two `SegmentedButton`s, `nav_passkeys` then `nav_codes`, `selected = startView == …`, `onClick = { onStartViewChange(…) }`, `shape = SegmentedButtonDefaults.itemShape(index, 2)`, `enabled = totpEnabled`.

While `!totpEnabled`, every `SegmentedButton` of sections 4 and 5 is `enabled = false` (Material 3's disabled look), and the three algorithm labels use `MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)`, Material 3's disabled content colour. The headers and the explanations of sections 4 and 5 keep their normal colour and stay expandable, because they explain the disabled controls. The ownership of "disabled while off" is `SettingsScreen`'s, from its `totpEnabled` parameter; `TotpSettings` and `AppSettings` accept writes regardless, but none can arrive through a disabled control.

`SwitchRow` loses its `enabled` and `labelColor` parameters: its two remaining uses (attestation, TOTP codes) are always enabled.

The Settings tab shows no "turned off" card.

`MainActivity` passes the existing attestation lambda, the TOTP lambdas of §3.1, `useStrongBox` collected from `container.totpSettings.useStrongBox`, `onUseStrongBoxChange = { alg, on -> container.totpSettings.setUseStrongBox(alg, on) }`, and the five expansion Booleans of §3.1 with toggles such as `onToggleKeyStorageExplained = { keyStorageExplained = !keyStorageExplained }`.

### 6.2 `TotpSettings` and `StrongBoxRules` (T12)

```kotlin
object StrongBoxRules {
    const val TURN_OFF_AT = 3
    fun tryStrongBox(hasStrongBox: Boolean, useStrongBox: Boolean) = hasStrongBox && useStrongBox
    fun afterRetry(failures: Int) = failures + 1
    fun turnsOff(failures: Int) = failures >= TURN_OFF_AT
    fun afterStrongBoxAccepted() = 0
}
```

`TotpSettings` replaces `stops`, `stopped`, `isStopped`, `stop` and `restart` by:

```kotlin
/** Per algorithm, whether new codes try StrongBox (M18), in enum order; read by the Settings tab. */
val useStrongBox: StateFlow<Map<TotpAlgorithm, Boolean>>

fun usesStrongBox(alg: TotpAlgorithm): Boolean

/** The user's switch (M18): writes the switch and counter 0 in one commit; touches no key. */
fun setUseStrongBox(alg: TotpAlgorithm, on: Boolean)

/** A StrongBox import of [alg] failed (M18 a): switch off, counter 0. */
fun strongBoxImportFailed(alg: TotpAlgorithm)

/** *Code rejected, retry* on a StrongBox key: counts up; at [StrongBoxRules.TURN_OFF_AT] the switch goes off and the counter to 0 (M18 b). */
fun recordRetry(alg: TotpAlgorithm)
```

`failures(alg)` and `recordStrongBoxAccepted(alg)` stay. All of them run under the existing `lock` and write with `commit()`; a failed write is logged WARN and the in-memory value holds for the run (G7 §7.5). Each switch change is logged INFO `TotpSettings: StrongBox for ${alg.name} on|off (user|import failed|rejected three times)`. The storage keys stay `sb_stopped_<ALG>` (switch on ⇔ `false`) and `sb_failures_<ALG>`, so an earlier stop reads as off, a counter at three or more with the switch on turns it off at the next rejection, and no data is migrated. Nothing in `TotpSettings` touches the Keystore.

`TotpImporter.importForCheck` tries StrongBox when `StrongBoxRules.tryStrongBox(hasStrongBox, totpSettings.usesStrongBox(source.algorithm))`. On `Reason.STRONGBOX_FAILED` it logs WARN as today, calls `totpSettings.strongBoxImportFailed(source.algorithm)` and goes on with the TEE; the returned `PendingEntry` gets the new field `strongBoxFailed = true`. Every other `PendingEntry` has `false`. On a phone without StrongBox the key-storage choices are shown and stored, but StrongBox is never tried. `Reason.STRONGBOX_FAILED` comes only from an exception of the StrongBox import itself (§6.4). In this section, "switch" names the stored per-algorithm Boolean behind the *TEE \| StrongBox* choice: on is *StrongBox*, off is *TEE*.

### 6.3 Check screen notice (T13)

`CheckState.stopOffer` is replaced by `strongBoxNotice: StrongBoxNotice?`, with `enum class StrongBoxNotice { IMPORT_FAILED, REJECTED }` in `CheckFlow.kt`:

- `CheckFlow.enter(strongBoxSucceeded, strongBoxFailed)`: `strongBoxNotice = if (strongBoxFailed) IMPORT_FAILED else null`.
- `CheckFlow.rejectedRetry(s, failures)`: `strongBoxNotice = if (StrongBoxRules.turnsOff(next)) REJECTED else s.strongBoxNotice`.
- `startsAutoPrompt(s) = !s.autoPromptDone && s.code == null`; `stopOfferAnswered` is deleted.

`AddCodeViewModel.rejectRetry` passes `totpSettings.failures(p.algorithm)` to `CheckFlow.rejectedRetry`, which decides the panel, and then calls `totpSettings.recordRetry(p.algorithm)` on `Dispatchers.IO`, which decides the switch; both apply `StrongBoxRules.afterRetry` and `StrongBoxRules.turnsOff` to the same stored count, so the panel shows exactly when the switch goes off. `recordRetry` returns nothing. `stopOfferAnswered` is deleted. `withoutStrongBox(p)` copies `strongBoxFailed`. `CheckScreen` loses `onStopAnswered` and the `AlertDialog`, and the prompt button is always enabled. While `state.strongBoxNotice != null`, a full-width `Card` with `secondaryContainer` / `onSecondaryContainer` colours and 16 dp padding stands directly below the `check_hint` text: `strongbox_off_import_failed` or `strongbox_off_rejected`, each with the algorithm label and `product_name`. It is plain text in the reading order, so TalkBack reads it after the hint.

### 6.4 `TotpKeyStore.import` (M33)

**Evidence.** On the maintainer's Pixel 7 (Titan M2 StrongBox), in the device-test run of 2026-11-06, no TOTP key was ever recorded as StrongBox. The log showed that each StrongBox import succeeded and the following property read failed: `ks.setEntry(alias, SecretKeyEntry(secret), protection)` with `setIsStrongBoxBacked(true)` and `ks.getKey(alias, null)` returned, and `SecretKeyFactory.getInstance(key.algorithm, "AndroidKeyStore").getKeySpec(key, KeyInfo::class.java)` threw:

```
java.security.ProviderException: Key size not available
    at android.security.keystore2.AndroidKeyStoreSecretKeyFactorySpi.getKeyInfo(AndroidKeyStoreSecretKeyFactorySpi.java)
    at android.security.keystore2.AndroidKeyStoreSecretKeyFactorySpi.engineGetKeySpec(AndroidKeyStoreSecretKeyFactorySpi.java)
    at javax.crypto.SecretKeyFactory.getKeySpec(SecretKeyFactory.java)
    at net.keltsch.keltkey.totp.TotpKeyStore.import(TotpKeyStore.kt)
```

`getKeyInfo` builds `KeyInfo` from the key's authorizations and throws when they carry no key size (`KM_TAG_KEY_SIZE`); the Titan M2 StrongBox does not report one for an imported HMAC key. KeltKey's catch block then logged `TotpKeyStore: import into StrongBox failed for kt_… (ProviderException, …)` at WARN, deleted the alias and threw `STRONGBOX_FAILED`, so `TotpImporter` switched the algorithm to *TEE* and the check screen showed the panel `strongbox_off_import_failed` (device checks 185 and 187). The key had been in StrongBox; only the reading of its properties failed.

**Why the level needs no reading.** `setIsStrongBoxBacked(true)` makes AndroidKeyStore import the key at the StrongBox security level. A phone without StrongBox throws `StrongBoxUnavailableException` from `setEntry`, and a StrongBox that refuses the key (an unsupported digest or size) throws from `setEntry` too; there is no path that puts a StrongBox-backed import into the TEE or into software. A successful `setEntry` therefore means StrongBox, and StrongBox enforces the key's user authentication itself. A StrongBox key that imports but later fails to compute a code is handled as before: `initMac` throws `INTERNAL` or `KEY_MISSING` on the check screen, and a wrong code is answered with *Code rejected, retry*, which switches to the TEE key and counts towards M18 (b).

**Code.** The import is split into the import itself and, for the TEE only, the property read:

```kotlin
fun import(alias: String, secret: TotpSecret, strongBox: Boolean): SecurityLevel {
    val algorithm = TotpAlgorithm.entries.first { it.jcaName == secret.algorithm }
    val where = if (strongBox) "StrongBox" else "TEE"
    val key = try {
        val protection = …                                   // unchanged
        val ks = keyStore()
        ks.setEntry(alias, KeyStore.SecretKeyEntry(secret), protection)
        ks.getKey(alias, null) as SecretKey
    } catch (e: Exception) {
        // unchanged: WARN (StrongBox) or ERROR (TEE) with the class and code, delete(alias),
        // throw STRONGBOX_FAILED (StrongBox) or IMPORT_FAILED (TEE)
    }
    if (strongBox) {
        // Android imports a StrongBox-backed key into StrongBox or throws above (setup-settings-info-tabs M33, §6.4).
        Log.i(TAG, "TOTP: imported ${alias.take(11)} into ${SecurityLevel.STRONGBOX.name}")
        return SecurityLevel.STRONGBOX
    }
    val info = try {
        SecretKeyFactory.getInstance(key.algorithm, ANDROID_KEYSTORE).getKeySpec(key, KeyInfo::class.java) as KeyInfo
    } catch (e: Exception) {
        Log.e(TAG, "TotpKeyStore: import into $where failed for ${alias.take(11)} (${e.javaClass.simpleName}, code=${code(e)})", e)
        delete(alias)
        throw TotpKeyException(Reason.IMPORT_FAILED, "import failed", e)
    }
    // level mapping, SOFTWARE refusal and the INFO line unchanged
}
```

The branch "StrongBox import landed elsewhere" is deleted: it could only follow a StrongBox import, which no longer reads a level. The KDoc says that `STRONGBOX_FAILED` means Android refused the StrongBox import, that a StrongBox import reads no `KeyInfo` and why, and that a TEE import reads it and refuses software keys; it cites M33. `HardwareKeyStore` (passkeys) and every caller of `import` stay unchanged.

| Operation | Failure | Recoverable | Caller receives | Log |
|---|---|---|---|---|
| StrongBox `setEntry` / `getKey` | any `Exception` | yes: `TotpImporter` switches the algorithm to *TEE* and imports the TEE key (M18 a) | `TotpKeyException(STRONGBOX_FAILED)` | WARN with the throwable, as before |
| TEE `setEntry` / `getKey` | any `Exception` | no, for this add: the add fails with `code_error_import`, as before | `TotpKeyException(IMPORT_FAILED)` | ERROR with the throwable |
| TEE `KeyInfo` read | any `Exception` | as the line above | `TotpKeyException(IMPORT_FAILED)` | ERROR with the throwable |
| TEE level | software, or authentication not enforced by secure hardware | no: the add fails with `code_error_software`, as before | `TotpKeyException(SOFTWARE)` | ERROR |

**Invariant.** No software TOTP key is saved. `TotpKeyStore.import` owns it: for a TEE import by reading `KeyInfo` right after the import; for a StrongBox import through Android's StrongBox security level, which has no fallback. Both live in the one function that creates TOTP keys.

**Testing.** No JVM unit test: the change is the order of three Keystore calls, which need the Android Keystore; a function extracted from it would only test `if (strongBox) STRONGBOX`. Device check 204 proves the fix on the Pixel 7, and checks 185–187 are re-run with it.

## 7. Info page (`ui/onboarding/InfoScreen.kt`)

```kotlin
@Composable
fun InfoScreen(
    tab: InfoTab,
    onTabChange: (InfoTab) -> Unit,
    acceptance: Acceptance,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
)
```

- `Scaffold` with the `TopAppBar` "← Info". Below it, a `PrimaryTabRow(selectedTabIndex = tab.ordinal)` with three `Tab`s: `product_name`, `nav_passkeys`, `nav_codes`. The tab row is fixed, not scrollable: the three labels are short.
- Each tab's content is its own scrolling `Column` (20 dp padding, 16 dp spacing) with its own `rememberScrollState()` held at the top of `InfoScreen`. The expansion states `keltKeyWarningExpanded`, `licensesExpanded`, `passkeysWarningExpanded` and `codesWarningExpanded` are `rememberSaveable` Booleans next to them, all `false` initially. There is no `computerExpanded`: the computer block is not collapsible (M26). The logo and the app name (`AppHeader()`) are the first item of each tab's content and scroll with it.
- **KeltKey tab:** `AppHeader()`, `info_keltkey_intro` (`product_name`); the collapsed red Warning section; then two blocks, each a `Column(Modifier.fillMaxWidth())` with 8 dp spacing: `TabLinkHeading(nav_passkeys) { onTabChange(InfoTab.PASSKEYS) }` with `info_keltkey_passkeys`, then `TabLinkHeading(nav_codes) { onTabChange(InfoTab.CODES) }` with `info_keltkey_codes`. Both blocks are shown whatever `totpEnabled` is, because the *Codes* tab stays while TOTP codes are off (M10, M17). Then, as the last two items of the tab (M27): the copyright line `Text(stringResource(R.string.license_entry, stringResource(R.string.copyright_holder), stringResource(R.string.mit_license)), style = bodyMedium)`, read by TalkBack as plain text; and `InfoSection(stringResource(R.string.info_licenses_heading), licensesExpanded, { licensesExpanded = !licensesExpanded })` holding `LicensesContent` (§7.1). The section uses `InfoSection`'s default colours (`warning = false`), so it has the outlined card, the heading semantics, the state description and the show / hide click label of every `InfoSection`.
- **Passkeys tab:** `AppHeader()`, `info_passkeys_intro` (`product_name`); the collapsed red Warning section; the block *Creating a passkey on this phone* (heading `onboarding_create_heading`, `onboarding_create` with `app_name`, `onboarding_create_try`); then the block *Creating a passkey from a computer* (heading `info_computer_heading`, `info_computer_steps` with `app_name`) (M26). Both blocks are the same `Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp))` holding `Text(heading, Modifier.semantics { heading() }, style = titleLarge)` and the texts in the page's content colour: no card, no chevron, no click action. TalkBack's heading navigation finds both headings; neither reads a state.
- **Codes tab:** `AppHeader()`, `info_codes_intro` (`product_name`, and `info_codes_settings_link` as a link to the Settings tab, §7.2); the collapsed red Warning section; the *Adding a code* block (heading `info_codes_add_heading`, `info_codes_add` with `product_name`).
- The Warning section is `InfoSection(warning_heading, …, warning = true)` with `WarningParagraphs()` and `AcceptedStatement(…)`. `InfoSection` (`InfoParts.kt`) has no `summary` parameter: its header holds only the title and the chevron, because none of its two callers (the Warning section and *Open-source licenses*) shows a summary since the computer section is no longer one (M26). TalkBack reads "Warning: there is no backup, heading, collapsed, double-tap to show". Its KDoc names the two callers. `AcceptedStatement` is unchanged and keeps `warning_accepted` in its TalkBack text "Confirmed on …: Accepted, …".
- There are no *Show passkeys* and *Show codes* buttons: `ShowButtons` is deleted, with the parameters `showCodesButton`, `onShowPasskeys` and `onShowCodes`.
- `AppIntro()` stays for the Welcome page only.

`TabLinkHeading` is a private composable in `InfoScreen.kt`:

```kotlin
/** A heading on the KeltKey tab that switches to the Info tab it names (setup-settings-info-tabs M10). */
@Composable
private fun TabLinkHeading(title: String, onClick: () -> Unit) {
    val openTab = stringResource(R.string.info_open_tab)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClickLabel = openTab, onClick = onClick)
            .semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    }
}
```

The heading keeps the `titleLarge` style of the other Info headings; the primary colour and the trailing chevron (in `material-icons-core`, mirrored in right-to-left layouts) show that it can be tapped. This follows the header pattern of `InfoSection` and `SettingsSection` (`clickable` with a click label, then `semantics(mergeDescendants = true) { heading() }`), so TalkBack reads one element, "Passkeys, heading, double-tap to open tab", and heading navigation finds it. It gets no `Role`: `Role.Button` would add "button" to a heading, and `Role.Tab` would claim a place in the tab row it does not have. The click label `info_open_tab` is a click-action label like `section_show`.

`MainActivity` passes `tab = infoTab`, `onTabChange = { infoTab = it }`, `acceptance` as today, `onBack = { requested = AppScreen.MAIN }` and `onOpenSettings = { view = MainView.SETTINGS; requested = AppScreen.MAIN }`; the Settings link (§7.2) is the only way the Info page changes `view`.

Only the license data can fail to load (§7.1); everything else on the Info page reads string resources and the stored acceptance, which `shownScreen` guarantees (store-accepted-condition-text M4). Edge cases: (i) from any main tab, also from *Codes* after the Info page was last left on its *Codes* tab, opens *KeltKey*; a rotation or a process restore while the page is shown keeps the selected Info tab (`infoTab` is saveable), and each tab's scroll position and expansions as before; tapping a heading of the *KeltKey* tab opens the target tab at that tab's own scroll position; at large font sizes the heading text wraps beside the chevron.

### 7.1 Open-source licenses (M27, T19)

`ui/onboarding/Licenses.kt` (new) holds the data model, the parser, the loader and the section's content:

```kotlin
/** One shipped part (M27): its name, its version if the generator provides one, and the names of its licenses. */
data class LicensedPart(val uniqueId: String, val name: String, val version: String?, val licenseNames: List<String>)

/** A license text, shown once however many parts name it; [component] is the one part it belongs to (T21), null for a generic license. */
data class LicenseText(val name: String, val content: String, val component: String? = null)

/** A license that the generated part [hostUniqueId] names for a component it includes (T21). */
data class ComponentLicense(val hostUniqueId: String, val licenseId: String, val uniqueId: String, val name: String)

/** License ids whose single text serves many parts and is headed by its name alone (T21). */
val GENERIC_LICENSE_IDS: Set<String> = setOf("Apache-2.0")

/** The hand-written component labels (T21). */
val COMPONENT_LICENSES: List<ComponentLicense> = listOf(
    ComponentLicense("androidx.camera:camera-core", "BSD-3-Clause", "libyuv", "libyuv (in Camera Core)"),
)

/** The contents of one NOTICE file of a shipped part (Apache License 2.0 §4(d)). */
data class Notice(val partName: String, val version: String?, val content: String)

data class LicenseInfo(val parts: List<LicensedPart>, val texts: List<LicenseText>, val notices: List<Notice>)

/** Parses the generated `aboutlibraries.json` (T17) and `third_party_notices.json` (T18) and applies [components] (T21); throws JSONException on malformed input. */
fun parseLicenseInfo(aboutLibrariesJson: String, noticesJson: String, components: List<ComponentLicense> = COMPONENT_LICENSES): LicenseInfo

sealed interface LicensesState {
    data object Loading : LicensesState
    data class Loaded(val keltKeyLicense: String, val info: LicenseInfo) : LicensesState
    data object Failed : LicensesState
}

/** Reads R.raw.keltkey_license, R.raw.aboutlibraries and R.raw.third_party_notices (UTF-8) and parses them; never throws. */
fun loadLicenses(resources: Resources): LicensesState

@Composable
fun LicensesContent(state: LicensesState)
```

**Parsing rules** (`parseLicenseInfo`, pure Kotlin on `org.json`). The input is a build output (T17, T18), guarded by `LicenseDataTest`, so the rules aim at a readable result rather than at hostile input; there are no size limits.

- `aboutlibraries.json` is an object with the array `libraries` and the object `licenses`, both required. Each library needs a string `uniqueId`; `name` is optional (missing or blank: the `uniqueId`); `artifactVersion` is optional (missing or blank: no version); `licenses` is an optional array of license ids (missing: an entry without a license). Each id is looked up in `licenses`: its `name`, or the id itself when the id is missing there or its name is blank.
- **Components** (T21): for each `ComponentLicense` whose `hostUniqueId` is a library that names `licenseId`, the id is removed from that library's licenses, and a part `LicensedPart(uniqueId, name, null, [the license's name])` is added. A mapping entry whose host is missing or does not name the license changes nothing.
- `parts` are sorted by `name` with `String.CASE_INSENSITIVE_ORDER`, then by `uniqueId`.
- `texts` holds every license named by at least one part whose `content` is not blank, once. A license moved by a mapping entry gets that entry's `name` as `component`; every other license has none. Order: first the licenses of `GENERIC_LICENSE_IDS`, by name; then all others, by name and then by `component`. A named license without a text appears only in the component lines; `LicenseDataTest` keeps such data from shipping, and also a license outside `GENERIC_LICENSE_IDS` without a `component`.
- `third_party_notices.json` is an object with the required array `notices`; each notice needs the strings `uniqueId` and `content`; `version` is optional and `path` is not shown. A blank `content` is skipped; the same content twice for one `uniqueId` is kept once. `partName` is the `name` of the part with that `uniqueId`; else of the part whose `uniqueId` is the notice's without a trailing `-android` or `-jvm` (the plugin reports Kotlin Multiplatform artifacts under their root coordinate); else the `uniqueId`. Notices are sorted by `partName`, then by `uniqueId`.
- A missing required field or a wrong type throws `JSONException`.

**Loading.** `InfoScreen` holds `val licenses by produceState<LicensesState>(LicensesState.Loading) { value = withContext(Dispatchers.IO) { loadLicenses(resources) } }` with `resources = LocalResources.current` (configuration-aware, unlike `LocalContext.current.resources`, which lint's `LocalContextResourcesRead` flags), so the files are read once per visit of the Info page, off the main thread. `loadLicenses` catches `Resources.NotFoundException`, `IOException` and `JSONException`, logs ERROR `Info: cannot read the open-source licenses (${e.javaClass.simpleName})` and returns `Failed`; the failure is recoverable and the rest of the Info page is unaffected. A cancellation (the page left while loading) is not caught.

**Content** (`LicensesContent`, inside the section's 12 dp column), for `Loaded`:

1. The license texts, directly below the section header, with no subheading: `license_entry(mit_license, product_name)` ("MIT License · KeltKey") as a `titleSmall` heading with the `keltKeyLicense` text; then for each of `texts`, in their order, a `titleSmall` heading, its name, or `license_entry(name, component)` where it has a component ("BSD 3-Clause License · libyuv (in Camera Core)"), and its content. Every text is shown in full; nothing inside the section collapses.
2. The heading `info_components_heading` (`titleMedium`, `heading()` semantics), then a `Column` with 4 dp spacing with one `Text` per part in `bodyMedium`: the part's name, `license_name_version(name, version)` where it has a version, followed by each license name joined with `license_entry` ("Camera Core 1.6.2 · Apache License 2.0"; "libyuv (in Camera Core) · BSD 3-Clause License"; "Material Symbols · Apache License 2.0"). There is no line for KeltKey.
3. Only while `notices` is not empty: the heading `info_notices_heading` (`titleMedium`, `heading()`), then for each notice `partName` (with `license_name_version` where it has a version) as a `titleSmall` heading and its content.

With the current data the headings read, in this order: "MIT License · KeltKey", "Apache License 2.0", "BSD 3-Clause License · libyuv (in Camera Core)", *Included components*, *Notices*, "Jakarta Dependency Injection 2.0.1".

License texts and notice contents are `bodySmall`, in the card's content colour. For `Loading` and `Failed`, the content is only the line "MIT License · KeltKey". The data lives in `res/raw` without locale qualifiers, the component label of T21 is data in `Licenses.kt`, and the headings of the texts and the component lines use non-translatable strings, so every locale shows them in English; only `info_licenses_heading`, `info_components_heading` and `info_notices_heading` are translated. In right-to-left locales the lines are start-aligned and the Latin text keeps its own direction. TalkBack reads each line and each text as one element and finds the subheadings by heading navigation.

### 7.2 Settings link in the Codes intro (M34, T22)

`info_codes_intro` takes `%1$s` (`product_name`, twice) and `%2$s`, the text of `info_codes_settings_link` (English "Settings"), which is the link. In `InfoRules.kt`, next to the other pure rules:

```kotlin
/**
 * [text] split around its only [marker]: the parts before and after it, or null if [marker] is missing or
 * occurs more than once (setup-settings-info-tabs T22).
 */
fun splitAtMarker(text: String, marker: String): Pair<String, String>?
```

In `InfoScreen.kt`, the private composable `CodesIntro(productName: String, onOpenSettings: () -> Unit)` replaces the plain `Text(stringResource(R.string.info_codes_intro, productName))`:

- `val linkText = stringResource(R.string.info_codes_settings_link)` and `val template = stringResource(R.string.info_codes_intro, productName, LINK_MARKER)`, with `private const val LINK_MARKER = "\uE000"` (a private-use character, which no translation contains).
- `splitAtMarker(template, LINK_MARKER)` gives `(before, after)`; the text is `buildAnnotatedString { append(before); withLink(LinkAnnotation.Clickable(tag = "settings", styles = TextLinkStyles(SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline))) { onOpenSettings() }) { append(linkText) }; append(after) }`, drawn with `Text(annotated)` in the page's default style like the other intros.
- If `splitAtMarker` returns null, the intro is drawn as plain text, `stringResource(R.string.info_codes_intro, productName, linkText)`, without a link. This cannot happen with a passing gate, because lint and `TranslationCatalogTest` require exactly the English placeholders in every folder, and `%2$s` occurs once; it is not logged.

`LinkAnnotation.Clickable` is Compose's text-link API (in `androidx.compose.ui.text`, part of the Compose BOM already used; no new dependency). Compose exposes each link of a `Text` as its own accessibility node with the link role, so TalkBack reads the intro and announces "Settings" as a link, which a double tap opens; the rest of the intro stays one plain text. The link is tappable only on its own words; the surrounding text has no click action.

`onOpenSettings` comes from `InfoScreen`'s new parameter (§7): `MainActivity` sets `view = MainView.SETTINGS` and `requested = AppScreen.MAIN`, so the Settings tab is shown and selected in the navigation bar; `infoTab` stays as it was and (i) still opens *KeltKey* (T4). The Settings item is always in the navigation bar, also while TOTP codes are off, so the link works then too; it is where codes are turned on. Back on the Settings tab leaves the app, as on every main tab (`backTarget` is null for `MAIN`, §3). Nothing can fail: the link only changes two saveable values.

## 8. Texts

English texts in `values/strings.xml`. Each change is applied to `i18n/TRANSLATION_KEYS.md` and all 34 catalog folders per `keltkey-i18n.md`, following each registry row's register, button verb form and quotation marks. "Settings" inside a text means the app's Settings tab: translations use their own `nav_settings`.

**Changed** (compared with `main`)

| Key | New English text |
|---|---|
| `onboarding_what` | KeltKey turns this phone into a security key. Every passkey is kept in the phone's security chip (StrongBox) or protected by its trusted execution environment (TEE) and can never be exported — not even by KeltKey. Like a hardware security key, it is not synced and not backed up. KeltKey also keeps TOTP codes, the one-time codes many sites ask for when you sign in, with their keys protected by the same StrongBox or TEE. |
| the further keys of §8.2 | as in §8.2 |
| the keys of §8.3 | as in §8.3 |
| `welcome_sync` | If you want your passkeys synced, use your phone's password manager instead, and for synced TOTP codes an authenticator app that syncs. %1$s deliberately never shares keys, aiming for the same level of security as a physical security key. |
| `welcome_no_backup` | Because the keys are protected by the phone's StrongBox or TEE and cannot be exported, they can be neither synced to other devices nor backed up. So make sure you can sign in to every account you use with %1$s even without this phone, for example with a passkey or TOTP code on another device or with recovery codes kept in a safe place. %1$s adds convenience on this phone, but it must never be your only way to sign in. |
| `status_enabled` | Turned on. |
| `status_disabled` | Turned off. Turn on %1$s in Android's passkey settings. |
| `status_unknown` | Status unknown: make sure %1$s is turned on in Android's passkey settings. |
| `onboarding_create_heading` | Creating a passkey on this phone |

`status_enabled` loses its `%1$s` placeholder; `status_disabled` and `status_unknown` take one, `app_name` (M28, §8.1). All three are full sentences with a final full stop, the status first.

**Added**

| Key | English text | Where |
|---|---|---|
| `product_name` | KeltKey | Non-translatable (`translatable="false"`), first entry of `values/strings.xml` (§9.1) |
| `nav_settings` | Settings | Third navigation bar item |
| `nav_settings_off` | Settings, %1$s is turned off | TalkBack text of the Settings item while the badge is shown |
| `screen_lock_heading` | Screen lock needed | Screen-lock gate, heading |
| `screen_lock_text` | All %1$s keys are protected by the phone's StrongBox or TEE, and they require a screen lock. Set a screen lock to use %1$s. | Screen-lock gate, below the heading |
| `screen_lock_destroyed_heading` | Keys destroyed | Screen-lock gate, heading of the red note |
| `screen_lock_destroyed` | When the screen lock was removed, Android destroyed all %1$s keys. Your existing %1$s passkeys and TOTP codes no longer work. | Screen-lock gate, red note |
| `screen_lock_button` | Set screen lock | Screen-lock gate, button |
| `setup_step_intro` | Turn on %1$s as a passkey provider to finish the setup. Until then, %1$s cannot create passkeys. | Setup step, below the heading |
| `settings_provider_heading` | Passkey provider | Settings tab, header of the first section; expands `settings_provider_intro`, the setup steps and the service-limit hint |
| `settings_totp_heading` | TOTP codes | Settings tab, header of the third section; expands `settings_totp_explanation` |
| `settings_totp_explanation` | %1$s can also keep TOTP codes, the one-time codes many sites ask for when you sign in. Turned off, the Codes tab is hidden and your codes stay stored. | Settings tab, TOTP codes explanation |
| `settings_totp_toggle` | Enable TOTP codes in %1$s | Settings tab, switch label |
| `settings_key_storage_heading` | Key storage for codes | Settings tab, header of the fourth section; expands `settings_strongbox_explanation`. A noun phrase in sentence case, like the other section headers; "codes" is the folder's word for TOTP codes as in its other texts (see *Terms*) |
| `settings_strongbox_explanation` | Choose per algorithm where %1$s keeps the keys of new codes. With StrongBox, %1$s tries StrongBox first and uses the TEE if that fails. %1$s switches an algorithm to TEE by itself when StrongBox fails for it: when StrongBox refuses a key, or when codes from StrongBox are rejected three times in a row. You can switch it back at any time. Existing codes are not changed. | Settings tab, explanation of *Key storage for codes*; "TEE" and "StrongBox" are the two options of each algorithm's segmented button (`security_level_tee`, `security_level_strongbox`) |
| `settings_start_view_heading` | Start view | Settings tab, header of the fifth section; expands `settings_start_view` |
| `settings_start_view` | The tab %1$s shows when it opens. While TOTP codes are turned off, %1$s always opens on Passkeys. | Settings tab, explanation of *Start view*; "Passkeys" is the tab `nav_passkeys`, and translations use their own `nav_passkeys` |
| `strongbox_off_import_failed` | StrongBox failed for %1$s, so this code uses the TEE. %2$s no longer tries StrongBox for new %1$s codes; you can switch back to StrongBox in Settings. | Check screen panel; `%1$s` algorithm label, `%2$s` `product_name` |
| `strongbox_off_rejected` | Codes from StrongBox were rejected three times in a row for %1$s, so this code uses the TEE. %2$s no longer tries StrongBox for new %1$s codes; you can switch back to StrongBox in Settings. | Check screen panel; placeholders as above |
| `provider_off_card` | %1$s is turned off as a passkey provider, so sites cannot use your %1$s passkeys. | Card on the Passkeys and Codes tabs |
| `provider_off_card_dismiss` | Dismiss | TalkBack label of the card's close icon button; a button label in the language's button verb form, not a click-action label like `explain_dismiss` |
| `info_keltkey_intro` | %1$s keeps the secret keys of your passkeys, and optionally of TOTP codes, protected by your phone's hardware. Where possible, a key is kept in the phone's security chip (StrongBox); otherwise it is protected by the phone's trusted execution environment (TEE). Either way, the key cannot be exported from the phone, not even by %1$s. Stealing it would take an attack on the phone's hardware or its TEE. | Info page, KeltKey tab, below the app name; `%1$s` `product_name` (twice). "Kept in", "protected by" and "exported" are the terms of §8.2 (see *Terms*); "its TEE" uses the abbreviation the second sentence introduces (M11) |
| `info_keltkey_passkeys` | A passkey's key is protected by the phone's StrongBox or TEE from the moment it is created, so it has never existed anywhere else. Because it cannot be exported, it is as safe as your phone's hardware allows. | Info page, KeltKey tab, below the tappable heading `nav_passkeys`; no placeholder. "as safe as your phone's hardware allows": the hardware sets the limit of the protection |
| `info_keltkey_codes` | A TOTP code's key comes from outside, for example from the site's QR code, a typed secret or another authenticator app, and is imported so that it is protected by the phone's StrongBox or TEE. From then on it cannot be exported from your phone either, and stealing it would take an attack on the phone's hardware or its TEE. But copies exist elsewhere: the site must know the key too, because it is a shared secret, and the source it came from may still hold it. Your phone can only guarantee that the key cannot be stolen from the phone itself. | Info page, KeltKey tab, below the tappable heading `nav_codes`; no placeholder; "an attack on the phone's hardware or its TEE" in the words of `info_keltkey_intro` |
| `info_open_tab` | open tab | TalkBack click-action label of the two tappable headings of the KeltKey tab, spoken as "Double-tap to open tab"; lowercase, in the click-action form of the folder's registry row, like `section_show` |
| `info_passkeys_intro` | Passkeys let you sign in to sites without a password. A %1$s passkey cannot be exported from your phone's hardware, so, like a hardware security key, it can be neither synced nor backed up. | Info page, Passkeys tab, below the app name; `%1$s` `product_name` (once) |
| `info_codes_intro` | TOTP codes are the one-time codes many sites ask for when you sign in. %1$s keeps them if they are turned on in %2$s. Every code is shown only after you confirm with your fingerprint, face or screen lock. Like a hardware security token, a %1$s code's secret cannot be exported from your phone's hardware, so it can be neither synced nor backed up. | Info page, Codes tab, below the app name; `%1$s` `product_name` (twice); `%2$s` the link text `info_codes_settings_link` (M34, T22); "hardware security token" = a physical device that shows one-time codes, not the security key of the passkeys intro |
| `info_codes_settings_link` | Settings | The link inside `info_codes_intro`, inserted through its `%2$s`; tapping it opens KeltKey's Settings tab (M34). The words of the link in the form the sentence of `info_codes_intro` needs (case, article, quotation marks), naming the tab `nav_settings` |
| `info_codes_add_heading` | Adding a code | Info page, Codes tab, heading |
| `info_codes_add` | 1. When a site shows a QR code for an authenticator app, tap + in %1$s's Codes view and scan it.\n2. Instead of scanning, you can tap "Use text instead" to type the secret key, or "Use a picture instead" to pick a picture of the QR code.\n3. To move codes from Google Authenticator, scan its export QR codes the same way. | Info page, Codes tab, below its heading |
| `settings_provider_intro` | Apps and browsers can use your %1$s passkeys only while %1$s is turned on as a passkey provider in Android's settings. %1$s works alongside your password manager, which keeps filling your passwords: | Settings tab, first paragraph of the expanded *Passkey provider* section; `%1$s` `product_name` (three times). Ends with a colon because the two numbered setup steps (`onboarding_setup_steps`) follow it directly; "passkey provider" as in `setup_step_intro`, "password manager" as in *Terms*; "Android's settings" names the system settings in general, not a quoted label |
| `info_licenses_heading` | Open-source licenses | Info page, KeltKey tab, header of the last, collapsible section, below the copyright line; read by TalkBack as a heading with `section_expanded` / `section_collapsed` and `section_show` / `section_hide`. A noun phrase in sentence case; "licenses" in the spelling of the folder (en-GB "licences") |
| `info_components_heading` | Included components | Subheading inside the expanded *Open-source licenses* section, below the full license texts and above the list of the open-source software parts included in the app, one line per part with its name, version and license (the lines are shown in English in every language). A noun phrase in sentence case; "components" = software parts the app contains, not settings or screen elements |
| `info_notices_heading` | Notices | Subheading inside the expanded *Open-source licenses* section, below *Included components* (`info_components_heading`), above the contents of the NOTICE files that open-source parts ship under the Apache License 2.0 (shown in English); the legal notices, not notifications |
| `copyright_holder` | © 2026 Joachim Keltsch | Non-translatable: the copyright notice of KeltKey, fixed holder and year (M27) |
| `mit_license` | MIT License | Non-translatable: the license's name, as in `LICENSE` (M27) |
| `license_entry` | %1$s · %2$s | Non-translatable: a component line, a part and its license ("Camera Core 1.6.2 · Apache License 2.0"); the heading of a component's license text, the license and its component ("MIT License · KeltKey"); and the copyright line `copyright_holder` · `mit_license` (M27) |
| `license_name_version` | %1$s %2$s | Non-translatable: a part's name and version, for example "ZXing Core 3.5.4" (M27) |
| `recovery_heading` | Recovering this passkey | Heading of the recovery box on a broken passkey's detail screen (M35, §12) |
| `recovery_intro` | The key of this passkey is gone, so it can no longer sign in. To recover: | Recovery box, first paragraph; no placeholder |
| `recovery_step_sign_in` | 1. Sign in to the site with the other sign-in method you set up for it: %1$s on another device, a physical security key, an authenticator app on another device, or a recovery code you saved in a safe place. | Both recovery boxes, step 1, after the intro; `%1$s` `product_name` |
| `recovery_steps` | 2. In the account's security settings, remove this phone's old passkey from the site's list of passkeys, if it is listed, and add a new one with %1$s. Be careful not to remove the entries of your other devices or security keys from that list by mistake: those passkeys still work, but sites often name the entries only by the vendor that stores them.\n3. Delete this broken entry from %1$s. | Passkey recovery box, steps 2 and 3, the last paragraph; `%1$s` `product_name` |
| `code_recovery_heading` | Recovering this code | Heading of the recovery box on a broken code's management screen, in place of `copies_title` (M35, §12) |
| `code_recovery_intro` | The key of this code is gone, so %1$s can no longer show its codes. To recover: | Recovery box, first paragraph; `%1$s` `product_name` |
| `code_recovery_steps` | 2. In the account's security settings, set up an authenticator app again. This creates a new key.\n3. Be sure to scan the new QR code with %1$s and with every other device or app that showed codes for this account until now: the new key makes their old codes useless.\n4. Delete this broken entry from %1$s. | Code recovery box, steps 2 to 4, the last paragraph; `%1$s` `product_name` |

The added translatable keys go in the group `<!-- Setup step, Settings tab and Info tabs (setup-settings-info-tabs §8) -->` at the end of `values/strings.xml` and of every catalog folder, with the matching `### Setup step, Settings tab and Info tabs` section at the end of the catalog's *Messages*. `product_name` replaces `app_name` as the first entry and in the catalog's *Non-translatable keys*. The four non-translatable keys of the table (`copyright_holder`, `mit_license`, `license_entry`, `license_name_version`) go into the same group of `values/strings.xml` with `translatable="false"`, into the catalog's *Non-translatable keys* and into no catalog folder. The quoted labels in `info_codes_add` are `use_text_instead` and `use_picture_instead`; translations quote their own translations of those keys.

The card's button reuses `open_passkey_settings` and, after a failed attempt, `settings_fallback` (§4); both keys exist on `main`, so only their contexts change.

**Removed** (compared with `main`): `attestation_on`, `attestation_off`, `try_strongbox_again`, `strongbox_stop_title`, `strongbox_stop_body`, `strongbox_stop`, `strongbox_keep`, `show_passkeys`, `show_codes` (the Info page has no *Show* buttons, M10), `info_computer_summary` (the computer block has no collapsible header, M26), and `app_name` from `values/strings.xml` and `src/debug/res/values/strings.xml` (it is generated, §9.1).

**Relative to the branch** `spec/setup-settings-info-tabs` at `038e74b` (task 12), which already holds an earlier state of this change, these steps follow from the tables above, each in `values/strings.xml`, the catalog and all 34 folders:

- **Remove** `settings_explanation`, `settings_use_strongbox`, `settings_totp_options_heading`, `settings_totp_options_summary` and `provider_off_card_settings` (rows and every folder entry).
- **Add** `settings_key_storage_heading` and `settings_start_view_heading` to the group of this change, after `settings_totp_toggle`, in the order of the *Added* table. `settings_key_storage_heading` uses the folder's established word for TOTP codes, as in its `settings_totp_heading` and its other code texts.
- **Re-translate** `settings_strongbox_explanation`, `settings_start_view`, `strongbox_off_import_failed` and `strongbox_off_rejected`, whose English texts above are new, and rewrite their contexts.
- **Rewrite the contexts** listed in [tasks.md](tasks.md) task 12 for the new places of the texts; their translations are checked and kept where they still fit.

Every other key of the *Added* table keeps its branch translations.

**Relative to the branch at `cd20eb2`** (task 16, the Info page's *KeltKey* tab), each in `values/strings.xml`, the catalog and all 34 folders:

- **Add** `info_keltkey_intro`, `info_keltkey_passkeys`, `info_keltkey_codes` and `info_open_tab`, in this order, at the end of the group of this change, after `info_passkeys_intro`. `info_open_tab` uses the click-action form of each folder's registry row (the lowercase form that completes TalkBack's localized "Double-tap to …" where the row records that exception, as for `section_show`).
- **Change** the English text of `info_passkeys_intro` (now one `%1$s`) and `info_codes_intro` (still two `%1$s`) and re-translate both; rewrite their contexts: each is the short intro below the logo and the app name of its Info tab, directly above the red Warning section; the details on StrongBox and the TEE are on the *KeltKey* tab (`info_keltkey_intro`); "exported" is the *export* term (§8.2); "like a hardware security key" / "like a hardware security token" compare with a physical authenticator (security key, see *Terms*) and a physical one-time-code token; "neither synced nor backed up" as in `onboarding_what`; in `info_codes_intro`, "them" = the TOTP codes, "Settings" is the folder's `nav_settings`, sentence 1 keeps the wording of `onboarding_what` and `settings_totp_explanation` for "the one-time codes many sites ask for when you sign in".
- **Remove** `show_passkeys` and `show_codes` (rows and every folder entry).
- **Rewrite the contexts** for the new layout: `info_title` (the help screen with the three tabs *KeltKey*, *Passkeys*, *Codes*; (i) opens it on *KeltKey*); `warning_heading` (the only text of the collapsed Warning section's header, directly below the intro of each of the three Info tabs; no summary line below it); `warning_accepted` (now only the word TalkBack speaks for the checkmark before the confirmed statement inside the expanded Warning section, read as "Confirmed on <date>: Accepted, <statement>"; it is no longer shown in the section header; never shown on screen); `welcome_lose_access`, `welcome_reset`, `welcome_no_backup`, `welcome_sync`, `welcome_confirmed_on` ("the Warning section of all three Info tabs" instead of "both Info tabs"); `nav_passkeys` and `nav_codes` (also the second and third Info tab, and the tappable headings on the *KeltKey* tab that open those tabs, read by TalkBack as headings with `info_open_tab`); and in *Non-translatable keys* `product_name` (also the label of the first Info tab).
- **Terms:** the *export* row of §8.2 lists `info_keltkey_intro`, `info_keltkey_passkeys`, `info_keltkey_codes`, `info_passkeys_intro` and `info_codes_intro`, whose English says "exported"; the folder uses its one fixed phrase. The *click-action label* row lists `info_open_tab` with `explain_dismiss`, `section_show` and `section_hide`, and "all four keys". Right-to-left folders: `info_keltkey_intro` and `info_codes_intro` may start with the placeholder or a Latin word; apply the *right-to-left text* term.
- The catalog header's counts become 297 translatable keys (285 `<string>`, 12 `<plurals>`) and 8 non-translatable keys.
- Outside the catalog: every `i18n/LANGUAGES.md` row that names the click actions `explain_dismiss`, `section_show`, `section_hide` adds `info_open_tab` with its form, and `keltkey-i18n.md` (*Button Verb Forms*: the exception sentence and the table rows that list the click actions) names `info_open_tab` too.

**Relative to the branch at `ba5792e`** (task 19), each in `values/strings.xml`, the catalog and all 34 folders, following each registry row's register, quotation marks and spelling:

- **Change** the English text of `info_keltkey_passkeys` (its last sentence now ends "it is as safe as your phone's hardware allows") and of `onboarding_create_heading` ("Creating a passkey on this phone"), and re-translate both. `onboarding_create_heading` pairs with the folder's `info_computer_heading`: the same grammatical form, "on this phone" against "from a computer", and stays distinguishable from it.
- **Add** `settings_provider_intro`, `info_licenses_heading`, `info_license_texts_heading` ("License texts", a subheading above the license texts, which task 20 removes again) and `info_notices_heading`, in this order, at the end of the group of this change, after `info_open_tab`, with the texts and contexts of the *Added* table; `settings_provider_intro` uses the folder's words of `setup_step_intro` for "passkey provider" and of *Terms* for "password manager"; `info_licenses_heading` uses the folder's spelling and its usual term for open-source licenses (en-GB "Open-source licences"; en-CA as `values/`).
- **Add** the non-translatable `copyright_holder`, `mit_license`, `license_entry` and `license_name_version` to the same group of `values/strings.xml` and to the catalog's *Non-translatable keys*, each with its value and the reason of the *Added* table. The catalog's rule paragraph of *Non-translatable keys* adds the exception of M27: fixed legal names and notices (the copyright line and the license name "MIT License") are non-translatable although they contain words; `keltkey-i18n.md` (*Translation Guidelines*, the bullet on non-translatable strings) says the same.
- **Remove** `info_computer_summary` (row and every folder entry).
- **Rewrite the contexts:** `onboarding_create_heading` (the heading of the first how-to block of the Info page's *Passkeys* tab, "on this phone", paired with `info_computer_heading`); `info_computer_heading` (the heading of the second plain how-to block of the *Passkeys* tab, styled like `onboarding_create_heading`: a heading, not a collapsible section header; no summary line); `info_computer_steps` (the steps below `info_computer_heading`); `onboarding_setup_steps` (on the Settings tab, the steps follow `settings_provider_intro`, which ends with a colon); `onboarding_service_limit` (on the Settings tab, the last paragraph of the explanation, followed only by `open_passkey_settings` while KeltKey is turned on); `onboarding_not_preferred` (on the setup step only, its last paragraph; not on the Settings tab); `settings_provider_heading` (it expands `settings_provider_intro`, `onboarding_setup_steps` and `onboarding_service_limit`); `section_expanded`, `section_collapsed`, `section_show`, `section_hide` (the Info page's collapsible sections are the Warning section and *Open-source licenses*; the example "Creating a passkey from a computer, Scan a QR code with this phone, collapsed" becomes "Open-source licenses, collapsed"); `info_keltkey_passkeys` (the new last sentence).
- The catalog header's counts become 300 translatable keys (288 `<string>`, 12 `<plurals>`) and 12 non-translatable keys.
- The license texts, the NOTICE contents and the part names are data in `res/raw` (§7.1, §9.3), not string resources; they are not in the catalog and not translated.

**Relative to the branch at `a9541dc`** (task 20), each in `values/strings.xml`, the catalog and all 34 folders, following each registry row's register and spelling:

- **Remove** `info_license_texts_heading` (row and every folder entry): the license texts follow the section header directly.
- **Add** `info_components_heading` at the end of the group of this change, after `info_notices_heading`, with the text and context of the *Added* table, in each folder's usual term for the parts of a software product.
- **Rewrite the contexts:** `info_notices_heading` (below *Included components*), and in *Non-translatable keys* `license_entry` (also the heading of a component's license text, "MIT License · KeltKey").
- The catalog header's counts stay 300 translatable keys (288 `<string>`, 12 `<plurals>`) and 12 non-translatable keys.
- The component label "libyuv (in Camera Core)" is data in `Licenses.kt` (T21), not a string resource; it is not in the catalog.

**Relative to the branch at `8cdd23f`** (task 21), each in `values/strings.xml`, the catalog and all 34 folders, following each registry row's register, verb forms, quotation marks and spelling:

- **Change** the English text of the eight keys `status_enabled`, `status_disabled`, `status_unknown`, `welcome_no_backup` (*Changed* table), `info_keltkey_intro`, `info_keltkey_codes` (*Added* table), `explain_strongbox` and `explain_code_strongbox` (§8.2), and re-translate each in every folder:
  - the status lines (M28): the status first, as a short statement ("Turned on." / "Turned off." / "Status unknown:"), then the instruction as an imperative addressed to the user in the folder's register, with the verb the folder uses for turning KeltKey on in `onboarding_setup_steps` and `setup_step_intro`; "Android's passkey settings" in the words the folder uses for the screen `open_passkey_settings` opens; the `%1$s` of `status_disabled` and `status_unknown` is `app_name`, the name Android lists there. `status_enabled` drops its placeholder in every folder;
  - `welcome_no_backup` (M30): only the first sentence is re-translated, with the folder's fixed phrases for "protected by" and "cannot be exported" (§8.2) and its word for a backup (M32); the other two sentences keep their translation;
  - `info_keltkey_intro` and `info_keltkey_codes` (M11): only the sentence on stealing the key changes, in both with the same words for the attack;
  - `explain_strongbox` and `explain_code_strongbox` (M31): the first sentence keeps its translation; the new second sentence is a light, concrete image in the folder's ordinary words for grinding a chip open and for lasers, with no pun or idiom, the same in both keys; "it" is the key, and "getting it out" is a physical extraction by an attacker, not the *export* term.
- **Rewrite the contexts** of the eight keys: each status line's context says it is shown, after an icon (check circle, warning, question-mark circle), on the setup step below `setup_step_intro` and on the Settings tab directly below the *Passkey provider* header, that it states the status and then tells the user how to resolve it, and that `%1$s` is `app_name`, the instance name Android shows in its passkey settings ("KeltKey" or "KeltKey Beta"; never translated); the context of `status_unknown` no longer says the Settings tab shows no text for it. The contexts of `welcome_no_backup`, `info_keltkey_intro`, `info_keltkey_codes`, `explain_strongbox` and `explain_code_strongbox` describe their new sentence as above.
- **Rewrite further contexts** that describe the status lines: `open_passkey_settings` (on the Settings tab directly below `status_disabled` or `status_unknown`), `onboarding_setup_heading` (the status row below `setup_step_intro`), `continue_button` (unchanged in meaning; check its reference to `status_unknown`), `provider_off_card` and `nav_settings_off` (they keep "KeltKey is turned off" in their own wording; neither quotes `status_disabled` any more).
- **Placeholders and Terms:** the catalog's *Placeholders* paragraph and the *app name vs. KeltKey* term name six texts that quote the name Android lists: `onboarding_setup_steps`, `onboarding_create`, `info_computer_steps`, `list_empty`, `status_disabled` and `status_unknown`. The *export* term's guidance adds `welcome_no_backup` to its list of keys; the *StrongBox or TEE* term needs no change (the short form).
- The catalog header's counts stay 300 translatable keys (288 `<string>`, 12 `<plurals>`) and 12 non-translatable keys.
- `warning_heading`, `welcome_confirm` and `nav_settings_off` keep their text.

**Relative to the branch at `7a652e3`** (task 22), each in `values/strings.xml`, the catalog and all 34 folders, following each registry row's register and spelling:

- **Change** the English text of `info_keltkey_intro` and `info_keltkey_codes` (M11): "or its security software" becomes "or its TEE", in both with the same words; "TEE" is the abbreviation the intro's second sentence already introduces, untranslated and with the folder's usual article or ending for it.
- **Change** the English text of `welcome_no_backup` (M30): its second sentence starts with "So" ("So make sure you can sign in …"); each folder adds its plain connector for a consequence, not a formal "therefore", and keeps the rest of the paragraph.
- **Rewrite the contexts** of the three keys for these words.
- The catalog header's counts stay 300 translatable keys (288 `<string>`, 12 `<plurals>`) and 12 non-translatable keys. `warning_heading` and `welcome_confirm` keep their text.

**Relative to the branch at `69437f6`** (task 23), each in `values/strings.xml`, the catalog and all 34 folders, following each registry row's register and spelling:

- **Change** the English text of `welcome_no_backup` (M30): its first sentence ends "they can be neither synced to other devices nor backed up."; each folder re-translates only that clause, with its Android terms for sync and for a backup (M32), and keeps the rest of the paragraph.
- **Add the term** *backup, backed up, synced* to the catalog's *Terms* (M32), with the folder's Android word for a backup, and cite it in the contexts of `welcome_no_backup`, `warning_heading`, `onboarding_what`, `create_entry_description`, `info_passkeys_intro`, `info_codes_intro`, `backup_heading`, `code_import_description`, `copies_gallery` and `copies_imported_gallery`; their English texts stay.
- **Correct the translations that break M32:** de-DE and de-CH say "Sicherung" instead of "gesichert"/"sichern" in `welcome_no_backup`, `onboarding_what`, `info_passkeys_intro`, `info_codes_intro` and `create_entry_description` (whose second sentence becomes the noun list "Export, Synchronisierung und Sicherung sind nicht möglich." to stay within 300 characters), and "Sicherungen" instead of "Backups" in `copies_gallery` and `copies_imported_gallery`; fr-FR and fr-CA say "incluse(s) dans une sauvegarde" instead of "sauvegardé(e)(s)" in the same five keys. Every other folder already uses its Android backup noun or a verb that only means making a backup.
- The catalog header's counts stay 300 translatable keys (288 `<string>`, 12 `<plurals>`) and 12 non-translatable keys. `warning_heading` and `welcome_confirm` keep their text.

**Relative to the branch at `4ce674e`** (task 24), each in `values/strings.xml`, the catalog and all 34 folders, following each registry row's register, quotation marks and spelling:

- **Change** `info_codes_intro` (M34, T22): its word "Settings" becomes `%2$s`. Each folder replaces its words for "in Settings" by `%2$s` plus whatever the sentence keeps outside the link (a preposition or particle the folder does not want underlined), and keeps the rest of its translation.
- **Add** `info_codes_settings_link` at the end of the group of this change, after `info_components_heading`: the words the folder took out of `info_codes_intro`, in the form that sentence needs (Polish "Ustawieniach", Finnish "Asetuksissa", Hungarian "Beállításokban", Turkish "Ayarlar’da", Japanese "「設定」", Arabic "الإعدادات" after its "في"), naming the folder's `nav_settings`. Together the two keys read exactly as the folder's current `info_codes_intro`.
- **Add** the seven recovery keys of the *Added* table after it, in this order: `recovery_heading`, `recovery_intro`, `recovery_step_sign_in`, `recovery_steps`, `code_recovery_heading`, `code_recovery_intro`, `code_recovery_steps` (M35, T23). Each folder keeps the numbering "1." … of its `onboarding_create` and `info_codes_add` and the `\n` between the steps; "site" as in `check_hint`; "recovery code" as the *recovery codes* term; "the account's security settings" in the words of the folder's `onboarding_create` step 2; "authenticator app" as in the folder's `code_import_description` and `copies_imported_*`; "Delete this broken entry from %1$s." means deleting it for good with the *Delete now* action of the top bar (`delete_now`, `code_delete_now`), not moving it to the trash, in the folder's instruction form (not its button verb form), "broken" as the box's *Broken* pill (`broken_pill`, `code_broken_pill`); "the new key makes their old codes useless" in the words of `copies_remedy`. The hints of `recovery_step_sign_in` and the step texts are those of task 26 below.
- **Catalog:** the English text and context of `info_codes_intro` (the `%2$s` link; "Settings" is no longer a literal word of this key) and of each new key, written per `keltkey-i18n.md`: `info_codes_settings_link`'s context says it is the link text inside `info_codes_intro`, composed with it (*Composed texts*), in the form that sentence needs, and that TalkBack announces it as a link; each recovery key's context says where it appears (the box below the detail card of a broken passkey, or on a broken code's management screen in place of the box "Where copies of this key may exist"), that the box is always open and shown for a broken entry also in the trash, and gives the meaning of the hints above. The context of `nav_settings` lists `info_codes_settings_link` instead of `info_codes_intro` among the texts that point to the tab; those of `copies_title` and `copies_keltkey` say the copies box is shown only for a code with a key; those of `explain_broken` and `explain_code_broken` name the recovery box below. The catalog header's counts become 308 translatable keys (296 `<string>`, 12 `<plurals>`) and 12 non-translatable keys.
- `warning_heading` and `welcome_confirm` keep their text.

**Relative to the branch at `e297492`** (task 25), each in `values/strings.xml`, the catalog and all 34 folders, following each registry row's register and spelling:

- **Stress** the warning in the passkey box's step 2 ("Be careful not to … by mistake") and "Be sure to" in the code box's step 3 (M35, T23). Each folder renders both in its own natural emphasis, not word for word and not in capital letters, and keeps the numbering and the `\n` separators.
- **Catalog:** in the contexts of `recovery_steps` and `code_recovery_steps`, the hints on that emphasis. The key counts stay.

**Relative to the branch at `d715d64`** (task 26), each in `values/strings.xml`, the catalog and all 34 folders, following each registry row's register, quotation marks and spelling:

- **Add** `recovery_step_sign_in` between `recovery_intro` and `recovery_steps`: step 1 of both boxes, shared (T23). It replaces step 1 of `recovery_steps` and of `code_recovery_steps`. "The other sign-in method you set up for it" refers back, definitely, to the second sign-in method the user confirmed on the Welcome page to keep (`welcome_confirm`), not to "any other way"; "it" is the site. The past tense of "you set up" and "you saved" stays. "A physical security key" in the words of the folder's `welcome_lose_access`; "an authenticator app" as in `code_import_description`; "a recovery code" as the *recovery codes* term.
- **Change** `recovery_steps` to steps 2 and 3 and `code_recovery_steps` to steps 2 to 4 of the *Added* table; each folder re-translates them. In the passkey box's step 2, both the removal and the warning are about entries in the site's list of the account's passkeys, not about the passkeys stored on the other devices; "vendor" is the language's common word for the maker or provider of a product (German "Hersteller" or "Anbieter"), paraphrased only where the language has none. In the code box's step 3, "every other device or app that showed codes for this account until now" is every other authenticator of the account, and "makes their old codes useless" means that the old codes of each of them stop working.
- **Remove** `recovery_other_devices`; both boxes end with their last step.
- **Catalog:** the row of `recovery_step_sign_in` after `recovery_intro`, the English texts and contexts of `recovery_steps` and `code_recovery_steps` with the hints above, the contexts of `recovery_intro` and `code_recovery_intro` naming the steps that follow, and no row of `recovery_other_devices`. The key counts stay 308 translatable keys (296 `<string>`, 12 `<plurals>`) and 12 non-translatable keys.

`welcome_confirm`'s text is unchanged.

**Relative to the branch at `20f040a`** (task 27), each in `values/strings.xml`, the catalog and all 34 folders, following each registry row's register and spelling:

- **Change** `explain_code_broken` to the text of §8.2 (M35): "This entry" is the code entry, in the folder's word for "entry" of the last step of `code_recovery_steps` and `recovery_steps`; both "its" refer to the entry, never to KeltKey, and every possessive agrees with the folder's noun for the entry; where the folder's possessive could also be read as KeltKey's, the folder uses a form that cannot ("for it", "of this entry"); "codes" are the one-time codes; "KeltKey" stays literal.
- **Check** `explain_broken`, whose English text stays: in every folder, "it" in "so it can no longer sign in" refers to the passkey, not to its key or to KeltKey.
- **Catalog:** the English text and context of `explain_code_broken` with the hints above, and in the context of `explain_broken` the hint that "it" is the passkey. The key counts stay.

### 8.1 Which name each text gets (M20)

| Filled with `app_name` | Filled with `product_name` |
|---|---|
| launcher label and the credential provider service label (`AndroidManifest.xml`); `KeltKeyTopBar`'s title; `AppHeader`'s title; `CreateEntry` in `KeltKeyCredentialProviderService`; `onboarding_setup_steps`; `onboarding_create`; `info_computer_steps`; `list_empty`; `status_disabled`; `status_unknown` | `welcome_lose_access`, `welcome_reset`, `welcome_no_backup`, `welcome_sync`, `welcome_confirm` (Welcome page and `AppSettings.referenceConditionText`), `setup_step_intro`, `onboarding_not_preferred`, `attestation_explanation`, `attestation_explanation_turn_off`, `no_credential_manager`, `explain_attested`, `explain_attested_via_client` (`PillExplanation.takesAppName` is renamed `takesProductName`), `nav_settings_off`, `provider_off_card`, `info_keltkey_intro`, `info_passkeys_intro`, `info_codes_intro`, `info_codes_add`, every new key of §8 with a name; the label of the Info page's first tab (`product_name` itself); the `ProviderStatusScreen` error dialog's title; the `CodeClipboard` clip label |

The catalog's *Placeholders* paragraph and the *app name vs. KeltKey* term say that a name placeholder is `product_name` ("KeltKey" in every build) except in the six texts that quote Android's lists (`onboarding_setup_steps`, `onboarding_create`, `info_computer_steps`, `list_empty`, `status_disabled`, `status_unknown`), where it is `app_name` ("KeltKey" or "KeltKey Beta"). Every catalog context that gives "KeltKey Dev" as the debug value of `app_name` says "KeltKey Beta". Each key's context names the key that fills its placeholder. The contexts of `ok` and of the 14 keys `error_invalid_request`, `error_unsupported_algorithm`, `error_credential_excluded`, `error_caller_not_verified`, `error_asset_links_unavailable`, `error_no_screen_lock`, `error_not_allowed`, `error_strongbox_retry`, `error_key_invalidated`, `error_software_key_refused`, `error_key_generation_failed`, `error_credential_not_found`, `error_welcome_not_accepted` and `error_internal` describe the `ProviderStatusScreen` error dialog with "title: the app name"; that phrase becomes "title: the product name "KeltKey" (`product_name`, in every build)".

### 8.2 Key-storage vocabulary (M24)

Every text below states where a KeltKey key lives or that it cannot leave the phone. Each keeps its meaning, its placeholders and its number of sentences; only the place and leaving wording changes. The exceptions are `explain_strongbox` and `explain_code_strongbox`, which add the sentence of M31. `welcome_no_backup` (M30, §8 *Changed*) uses the short form too: "protected by the phone's StrongBox or TEE" and "cannot be exported". The place is "kept in … security chip (StrongBox)" or "protected by … trusted execution environment (TEE)" (long form), or "protected by the phone's StrongBox or TEE" (short form, also with "this phone's" or "your phone's" where the text already said so); leaving is "cannot be exported".

| Key | New English text | Form |
|---|---|---|
| `onboarding_what` | KeltKey turns this phone into a security key. Every passkey is kept in the phone's security chip (StrongBox) or protected by its trusted execution environment (TEE) and can never be exported — not even by KeltKey. Like a hardware security key, it is not synced and not backed up. KeltKey also keeps TOTP codes, the one-time codes many sites ask for when you sign in, with their keys protected by the same StrongBox or TEE. | long |
| `attestation_explanation` | When on, %1$s proves to a site that your passkey is kept in your phone's security chip (StrongBox) or protected by its trusted execution environment (TEE) and cannot be exported, just like a physical security key does. To do this, your phone signs the registration with its own certificate, as any security chip does. Sites that receive it may be able to tell that several passkeys were registered on the same phone. | long |
| `explain_strongbox` | This passkey's key is kept in this phone's separate security chip (StrongBox) and cannot be exported, not even by KeltKey. Getting it out would take something like grinding the chip open and probing it with lasers. | StrongBox; the second sentence is M31's |
| `explain_tee` | This passkey's key is protected by this phone's trusted execution environment (TEE) and cannot be exported, not even by KeltKey. | TEE |
| `explain_unknown_secure` | This passkey's key is kept in this phone's security chip (StrongBox) or protected by its trusted execution environment (TEE) and cannot be exported, not even by KeltKey. KeltKey could not tell which one. | long |
| `explain_attested` | When this passkey was registered, %1$s attested to the site that its key is protected by this phone's StrongBox or TEE and cannot be exported. | short |
| `explain_attested_via_client` | When this passkey was registered, %1$s attested to the browser that its key is protected by this phone's StrongBox or TEE and cannot be exported. The browser may or may not have passed this on to the site. | short |
| `explain_broken` | This passkey is still listed in KeltKey, but its key, which was protected by the phone's StrongBox or TEE, is gone, so it can no longer sign in. | short |
| `explain_code_strongbox` | This code's key is kept in this phone's separate security chip (StrongBox) and cannot be exported, not even by KeltKey. Getting it out would take something like grinding the chip open and probing it with lasers. | StrongBox; the second sentence is M31's |
| `explain_code_tee` | This code's key is protected by this phone's trusted execution environment (TEE) and cannot be exported, not even by KeltKey. | TEE |
| `explain_code_unknown_secure` | This code's key is kept in this phone's security chip (StrongBox) or protected by its trusted execution environment (TEE) and cannot be exported, not even by KeltKey. KeltKey could not tell which one. | long |
| `explain_code_broken` | This entry is still listed in KeltKey, but its key, which was protected by the phone's StrongBox or TEE, is gone, so KeltKey can no longer show its codes. | short |
| `create_entry_description` | KeltKey keeps the passkey protected by this phone's StrongBox or TEE. It cannot be exported, synced or backed up. Make sure you can sign in to this account even without this phone, for example with a passkey on another device. | short; 226 characters |
| `copies_keltkey` | KeltKey keeps this key protected by the phone's StrongBox or TEE. It cannot be exported, not even by KeltKey. | short |
| `code_import_description` | KeltKey keeps the imported codes protected by your phone's StrongBox or TEE. They cannot be exported again later. To keep a backup, leave them in your other authenticator app, add them to another device running KeltKey, or save the sites' recovery codes. | short |
| `screen_lock_text` | All %1$s keys are protected by the phone's StrongBox or TEE, and they require a screen lock. Set a screen lock to use %1$s. | short |
| `error_strongbox_retry` | Security chip (StrongBox) storage failed on this device. Please try again; KeltKey will now use the phone's trusted execution environment (TEE). | StrongBox, TEE |
| `error_software_key_refused` | The key could not be protected by the phone's StrongBox or TEE, so KeltKey refused to create the passkey. | short |
| `error_key_generation_failed` | KeltKey could not create a key protected by the phone's StrongBox or TEE. Please try again. | short |
| `code_error_software` | The key could not be protected by the phone's StrongBox or TEE, so KeltKey refused the code. | short |
| `code_error_import` | KeltKey could not import the key so that it is protected by the phone's StrongBox or TEE. Please try again. | short |
| `info_keltkey_passkeys` | A passkey's key is protected by the phone's StrongBox or TEE from the moment it is created, so it has never existed anywhere else. Because it cannot be exported, it is as safe as your phone's hardware allows. | short (task 16 adds it; task 19 sets its last sentence) |
| `info_keltkey_codes` | A TOTP code's key comes from outside, for example from the site's QR code, a typed secret or another authenticator app, and is imported so that it is protected by the phone's StrongBox or TEE. From then on it cannot be exported from your phone either, and stealing it would take an attack on the phone's hardware or its TEE. But copies exist elsewhere: the site must know the key too, because it is a shared secret, and the source it came from may still hold it. Your phone can only guarantee that the key cannot be stolen from the phone itself. | short (task 16 adds it; tasks 21 and 22 set its sentence on stealing) |

Already in the vocabulary and unchanged: `info_keltkey_intro`, `info_passkeys_intro`, `info_codes_intro` (§8 *Added*). Unchanged by M24: `settings_totp_explanation`; the pill labels `security_level_unknown_secure` and `code_security_level_unknown_secure` (*StrongBox or TEE*); `settings_strongbox_explanation`, `strongbox_off_import_failed`, `strongbox_off_rejected` and `code_rejected_retry_subtext`, which describe the key-storage choice without saying a key is "in" the TEE; and every text about copies or exports outside KeltKey: `copies_however`, `copies_imported_camera`, `copies_imported_gallery`, `copies_imported_shared_image`, `copies_imported_shared_link`, `copies_camera`, `copies_gallery`, `copies_shared_image`, `copies_shared_link`, `copies_typed`, `copies_typed_clipboard`, `copies_site`, `copies_remedy`, `explain_origin_imported`, and the texts naming another app's export QR codes.

**`create_entry_description` length.** `TranslationCatalogTest` fails any folder above 300 characters. The longest current translations are el-GR (298), de-DE and de-CH (294), pt-PT (292) and pt-BR (291); each new translation keeps the three sentences and, if it exceeds 300, uses the shortest natural wording of the third sentence's example ("for example with a passkey on another device") rather than dropping a sentence. The gate (task 17) proves the limit in every folder.

**Catalog (`i18n/TRANSLATION_KEYS.md`).**

- **English text and context** of every key of the table: the English text column as above; each context names the *StrongBox or TEE* term and, where the text says "exported", the *export* term, and no context quotes "copied out" or "in the phone's StrongBox or TEE" any more. Every context that cites the term by its old name ("see Terms: secure hardware", the *copy out* term) cites *StrongBox or TEE* or *export*. Contexts of other keys that use "secure hardware" as a translator's description (for example of the pill label `security_level_unknown_secure`) stay. The contexts of the error keys keep "title: the product name …" (§8.1).
- **Terms**, final rows:
  - *StrongBox or TEE* (replaces *secure hardware, StrongBox or TEE*). Meaning: "The two places that protect KeltKey's keys: a key is kept in the phone's security chip (StrongBox), or protected by the phone's trusted execution environment (TEE) on the main processor. A TEE key is used inside the TEE but stored encrypted outside it, so no text says a key is in, stored in, created in or imported into the TEE. Long form where the sentence has room (`onboarding_what`, `attestation_explanation`, `explain_unknown_secure`, `explain_code_unknown_secure`, `info_keltkey_intro`): "kept in the phone's security chip (StrongBox) or protected by its trusted execution environment (TEE)"; short form in short texts: "protected by the phone's StrongBox or TEE"." Guidance: "Keep "StrongBox" and "TEE" untranslated. Use one fixed verb for "kept in" and one for "protected by" per folder, in every key that names the place, and translate the long forms with the terms of `explain_strongbox` and `explain_tee`. Do not write "in secure hardware" or "in the TEE"."
  - *export* (replaces *copy out*). Meaning: "Getting a key out of StrongBox or the TEE. KeltKey's keys cannot be exported, not even by KeltKey." Guidance: "One fixed phrase per language, used identically in `onboarding_what`, `attestation_explanation`, `explain_strongbox`, `explain_tee`, `explain_unknown_secure`, `explain_attested`, `explain_attested_via_client`, `explain_code_strongbox`, `explain_code_tee`, `explain_code_unknown_secure`, `create_entry_description`, `copies_keltkey`, `code_import_description`, `info_keltkey_intro`, `info_keltkey_passkeys`, `info_keltkey_codes`, `info_passkeys_intro`, `info_codes_intro` and `welcome_no_backup`. Never "copy out". Another authenticator app's export function (`copies_imported_*`, `explain_origin_imported`, the export QR codes) is that app's feature, not this term, and keeps the folder's word for it."
  - *TOTP code*: "keeps each code's secret key in the phone's secure hardware" becomes "keeps each code's secret key protected by the phone's StrongBox or TEE". *attestation, attested*: "created by the phone's secure hardware with a factory certificate, telling a website (or browser) that the passkey's key is stored in secure hardware" becomes "created by the phone's StrongBox or TEE with a factory certificate, telling a website (or browser) that the passkey's key is protected by StrongBox or the TEE". *the passkey's key*: "which never leaves the secure hardware" becomes "which cannot be exported from StrongBox or the TEE". The other rows stay.
- The key counts stay.

**Catalog folders.** All 34 re-translate every key of the table with the folder's fixed phrases of the two rows above, following the registry row's register and quotation marks; a folder whose existing `explain_strongbox` / `explain_tee` words for the security chip and the trusted execution environment fit keeps them. `info_keltkey_passkeys` and `info_keltkey_codes` are translated by task 16; task 19 re-translates `info_keltkey_passkeys` for its last sentence, with the same fixed phrases.

**README.** The current-state texts that repeat the place or leaving wording, outside *Maintainer-verified checks*:

- the tagline: "passkeys and TOTP keys that are kept in your phone's security chip (StrongBox) or protected by its trusted execution environment (TEE), and cannot be exported.";
- the first bullet of the introduction: "Passkey keys are kept in the phone's security chip (**StrongBox**) where available, otherwise protected by its trusted execution environment (**TEE**), through Android Keystore.";
- the TOTP sentence below it: "the secret key of each code is protected by the same StrongBox or TEE and cannot be exported.";
- *Turning KeltKey on*, step 1, the screen-lock gate: "all KeltKey keys are protected by the phone's StrongBox or TEE, and they require a screen lock.";
- *Security model and limitations*: "Each passkey is a new **EC P-256 (ES256)** key, kept in StrongBox or protected by the TEE."; the attestation bullet: "proves that the key is kept in the phone's StrongBox or protected by its TEE and cannot be exported"; the passkey-list bullet: "A passkey whose key, protected by the phone's StrongBox or TEE, is gone"; the *TOTP secrets* bullet: "from decoding until StrongBox and the TEE have imported it" and "Each code is computed by StrongBox or the TEE after a fingerprint, face or screen-lock confirmation"; the Info bullet of §11.

The roadmap goal name "TOTP codes in secure hardware" in *Status* stays, as in `ROADMAP.md`. The entries of *Maintainer-verified checks* keep their wording (for example check 8's "Secure-chip storage failed" dialog and check 32's *Secure hardware* pill): they record what earlier specs verified, and no "Since 1i" note is added for them. `ROADMAP.md` keeps its earlier items; item 1i names the vocabulary (§11).

### 8.3 Trash wording (M25)

Every text below names moving an entry to the trash, or an entry lying in it. Each keeps its placeholders; the passkey key and its code twin keep the same English text.

| Key | New English text | Where |
|---|---|---|
| `delete` | Move to trash | TalkBack label of the red trash-can icon in a working passkey's detail top bar, and the TalkBack custom action of a working passkey row (the swipe towards the start); never shown on screen. A button label in the folder's button verb form |
| `code_delete` | Move to trash | The same on a working code's management screen and row |
| `recently_deleted_header` | Trash (%1$d) | Header of the collapsible trash section below the passkey list; `%1$d` the number of entries shown in it |
| `codes_recently_deleted_header` | Trash (%1$d) | The same below the Codes list |
| `deleted_pill` | In trash | Pill on the detail card of a passkey in the trash; a state, not an action |
| `code_deleted_pill` | In trash | The same on a code's management screen |
| `ghost_row_a11y` | moved to trash, will be removed %1$s | TalkBack note of a passkey row in the trash, lowercase, after the row's name; `%1$s` the countdown (`in 29 days`, …) |
| `code_ghost_row_a11y` | moved to trash, will be removed %1$s | The same for a code row |
| `code_ghost_warning` | Moved to trash. Turn off 2FA at %1$s now, or you may lose access. | Red warning above the code of an open code row in the trash; `%1$s` the issuer |

A broken entry's top-bar action is the delete-forever icon read as `delete_now` / `code_delete_now`, and its custom action reads the same (T16). Unchanged: `delete_now`, `code_delete_now`, `prompt_delete_title`, `prompt_delete_code_title`, `label_scheduled_deletion`, `code_label_scheduled_deletion`, `explain_deleted`, `explain_code_deleted`, `error_key_invalidated`, `picture_delete_code`, `picture_delete_export` and the `copies_*` texts.

**Catalog (`i18n/TRANSLATION_KEYS.md`).** The English text and context of each key above. The contexts of `delete` and `code_delete` say that the label is spoken for a working entry only, and those of `delete_now` and `code_delete_now` add the broken entry's delete-forever icon and custom action (deleted for good, without the trash). Every other context that names the section "Recently deleted" (for example `restore`, `section_expanded`, `section_collapsed`, `section_show`, `section_hide`) names it the *Trash* section. The *Terms* row *trash, Recently deleted* is replaced by:

- *trash, Move to trash*. Meaning: "An entry moved to the trash stays restorable for 30 days in the *Trash* section of its list, then is deleted for good. "Move to trash" puts it there; "In trash" and "moved to trash" describe an entry there; "Delete now" and "deleted for good" mean destroyed." Guidance: "Use the localized Android term for the trash and for moving to it, as Files by Google and Google Photos show them, one word per folder in all nine keys of this term (`delete`, `code_delete`, `recently_deleted_header`, `codes_recently_deleted_header`, `deleted_pill`, `code_deleted_pill`, `ghost_row_a11y`, `code_ghost_row_a11y`, `code_ghost_warning`): for example en-GB "Bin" / "Move to bin", German "Papierkorb" / "In den Papierkorb verschieben". Never the word for "delete" in these keys."

Examples in the *TOTP code* row and in `i18n/LANGUAGES.md` that quote a translation of the old pill text ("Supprimé", "Eliminado", "διαγραμμένοι", "Supprimée") are replaced by examples of texts that still exist. The key counts stay.

**Catalog folders.** All 34 re-translate the nine keys with the folder's trash term, following the registry row's register, button verb form (`delete`, `code_delete`) and quotation marks; a code twin agrees with the folder's word for "code" where its grammar needs it.

**README.** Current-state texts only: *TOTP codes* ("Codes moved to the trash go to the Codes view's own *Trash* section …"), and the trash bullet of *Security model and limitations* ("Moving a passkey to the **trash** — by the red *Move to trash* icon in the detail screen's top bar or by swiping its row towards the start — …", "a **Trash (N)** section", "an *In trash* pill"). The entries of *Maintainer-verified checks* of earlier specs keep "Recently deleted", "Delete" and "Deleted"; this spec's entry 178 says *Trash*.

## 9. Build

### 9.1 `product_name` and `app_name` (T14)

`values/strings.xml` starts with `<string name="product_name" translatable="false">KeltKey</string>`. `app/build.gradle.kts`, above `android { }`:

```kotlin
// The product name is defined once, in values/strings.xml; app_name derives from it (setup-settings-info-tabs M20, T14).
val productName: String = providers
    .fileContents(layout.projectDirectory.file("src/main/res/values/strings.xml")).asText.get()
    .let { Regex("""<string name="product_name" translatable="false">([A-Za-z0-9 ]+)</string>""").find(it)?.groupValues?.get(1) }
    ?: throw GradleException("values/strings.xml needs <string name=\"product_name\" translatable=\"false\"> with letters, digits and spaces only.")
```

Inside `android { }`: `buildFeatures { compose = true; resValues = true }`; `buildTypes { debug { resValue("string", "app_name", "$productName Beta"); … } release { resValue("string", "app_name", productName) } }`. AGP 9.4.1's `ResValueGenerator` writes `translatable="false"` on every generated string, so lint's `MissingTranslation` does not apply. The value is a build input; anything but letters, digits and spaces fails the build at configuration, so no XML escaping question arises. `app/src/debug/res/values/strings.xml` is deleted; the manifest keeps `@string/app_name`.

`ConditionReferenceHashPinTest` formats the en_US `welcome_confirm` with `product_name` from `values/strings.xml` and pins one constant, `REFERENCE_HASH = "c8c7d88c47f2e750"` (the release value, unchanged). The debug test and `DEBUG_STRINGS` go. The debug build's hash changes from `2f36899581e63419` to this value, so a debug install asks once for acceptance again (G1h M4).

Data retention (M21): `applicationId = "net.keltsch.keltkey"` and `applicationIdSuffix = ".dev"`, the database name `keltkey.db`, the SharedPreferences files `app_settings`, `totp_settings`, `clipboard` and `keystore_prefs`, and the Keystore alias prefixes `kk_` (passkeys) and `kt_` (TOTP) stay exactly as they are. `tasks.md` verifies this on the diff and on the built APK.

### 9.2 Splash screen (T15)

`values/themes.xml`:

```xml
<style name="Base.Theme.KeltKey" parent="android:Theme.Material.Light.NoActionBar">
  <!-- Splash screen: the logo without the icon's white background. -->
  <item name="android:windowSplashScreenAnimatedIcon">@drawable/ic_launcher_foreground</item>
</style>
<style name="Theme.KeltKey" parent="Base.Theme.KeltKey"/>
<style name="Theme.KeltKey.Transparent" parent="android:Theme.Translucent.NoTitleBar"/>
```

`values-night/themes.xml` (new): `<style name="Theme.KeltKey" parent="Base.Theme.KeltKey"><item name="android:windowSplashScreenBackground">@android:color/black</item></style>`. The platform splash screen (minSdk 34) reads the attribute from the launch activity's theme; the light theme keeps the default background.

### 9.3 License data (T17, T18)

**AboutLibraries 15.3.0, verified.** Sources: the Gradle Plugin Portal's `maven-metadata.xml` for `com.mikepenz.aboutlibraries.plugin` (latest and release `15.3.0`; GitHub release `15.3.0` published 2026-10-13); the plugin's source at tag `15.3.0` (`plugin-build/plugin/src/main/kotlin/com/mikepenz/aboutlibraries/plugin/`); and a trial run on a copy of this branch with AGP 9.4.1 and Gradle 9.8.1.

- **Plugins.** The artifact `com.mikepenz.aboutlibraries.plugin:aboutlibraries-plugin` provides two plugin ids. `com.mikepenz.aboutlibraries.plugin` (`AboutLibrariesPlugin`) only registers tasks such as `exportLibraryDefinitions`, which writes to the configured `export.outputFile`, meant to be checked in. `com.mikepenz.aboutlibraries.plugin.android` (`AboutLibrariesPluginAndroid`, `AboutLibrariesPluginAndroidExtension.kt`) registers, for every variant, `prepareLibraryDefinitions<Variant>`, which writes `build/generated/aboutLibraries/<variant>/res/raw/aboutlibraries.json`, and adds `build/generated/aboutLibraries/<variant>/res/` with `variant.sources.res.addGeneratedSourceDirectory`, so every build has `R.raw.aboutlibraries` (confirmed in the trial run: `raw_aboutlibraries.json.flat` in the merged debug resources). It needs Gradle 8.8 and AGP 8.13 or later.
- **What it lists.** The variant's `…RuntimeClasspath` and `…CompileClasspath` configurations, runtime first; never test, KSP or annotation-processor configurations. Kotlin Multiplatform platform artifacts are reported under their root coordinate (`mergePlatformArtifacts`, default on: `androidx.compose.ui:ui`, not `ui-android`). With the defaults, `release` lists 107 entries, including three BOMs (`includePlatform` is on by default); `debug` adds `androidx.compose.ui:ui-tooling` and `ui-tooling-data` (`debugImplementation`).
- **Output.** `{"libraries": [{"uniqueId", "artifactVersion", "name", "description", "website", "developers", "organization", "scm", "licenses": [ids], "funding"}], "licenses": {id: {"name", "url", "spdxId", "hash", "content"}}}`. With `mapLicensesToSpdx` (default on) a license is keyed by its SPDX id and listed once, and every library refers to it by that id, so all Apache-licensed libraries share one Apache License 2.0 entry. `export.excludeFields` drops fields from the output.
- **License texts.** `content` is filled only by a download from `https://spdx.org/licenses/<id>.txt` (fallback: the `spdx/license-list-data` text on GitHub) during the build (`LicenseUtil.loadSpdxLicense`). A failed download is swallowed: the text is missing and the build passes. The SPDX text of BSD-3-Clause carries the template markup `Copyright (c) <<var;name=copyright;original= <year> <owner>;match=.+>>` instead of a copyright line. With `offlineMode = true` nothing is downloaded and every license without a text logs a WARN, unless a JSON file in `<configPath>/licenses/` with the same `hash` provides its `content`, which is merged (`LicenseReader`, `License.merge`; confirmed in the trial run: Apache-2.0 with 11358 characters).
- **NOTICE files.** Not collected: the plugin's source handles no NOTICE file, and its output has no field for one.
- **Manual entries.** A JSON file in `<configPath>/libraries/` whose `uniqueId` matches no dependency is added as its own entry (`LibraryReader`; confirmed in the trial run).
- **Runtime.** Applying the plugin adds nothing to the app: `./gradlew :app:dependencies --configuration releaseRuntimeClasspath` lists no `com.mikepenz` artifact in the trial run.

**NOTICE files and second licenses of the current dependencies**, found by scanning every jar, every AAR's root and every jar inside an AAR of `releaseRuntimeClasspath`: the only NOTICE file is `META-INF/NOTICE.md` of `jakarta.inject:jakarta.inject-api:2.0.1` (pulled in through CameraX's `camera-camera2-pipe` and Dagger). The AndroidX AARs carry only `META-INF/androidx/…/LICENSE.txt`. `androidx.camera:camera-core:1.6.2` names a second license, BSD-3-Clause, in its POM, for the libyuv code it includes (its `build.gradle`: "This library includes code from libyuv, which is licensed under the BSD-3-Clause license"); libyuv's `LICENSE` starts "Copyright 2011 The LibYuv Project Authors. All rights reserved."

**Configuration.** `gradle/libs.versions.toml`: `aboutlibraries = "15.3.0"` under `[versions]` and `aboutlibraries-android = { id = "com.mikepenz.aboutlibraries.plugin.android", version.ref = "aboutlibraries" }` under `[plugins]`; the root `build.gradle.kts` adds `alias(libs.plugins.aboutlibraries.android) apply false`, `app/build.gradle.kts` `alias(libs.plugins.aboutlibraries.android)`. `settings.gradle.kts` already resolves plugins from the Gradle Plugin Portal. In `app/build.gradle.kts`:

```kotlin
// The open-source license list (setup-settings-info-tabs M27, T17): generated at build time; no AboutLibraries runtime library.
aboutLibraries {
    offlineMode = true                    // no download during the build; the texts are in aboutlibraries/licenses
    collect {
        configPath = file("aboutlibraries")
        includePlatform = false           // BOMs are not shipped code
    }
    export {
        excludeFields.addAll("description", "website", "developers", "organization", "scm", "funding")
    }
}
```

The checked-in folder `app/aboutlibraries/` holds:

- `licenses/Apache-2.0.json`: `hash` and `spdxId` `Apache-2.0`, `name` "Apache License 2.0", `url` `https://www.apache.org/licenses/LICENSE-2.0`, `content` the file `https://www.apache.org/licenses/LICENSE-2.0.txt` verbatim (11358 bytes, SHA-256 `cfc7749b96f63bd31c3c42b5c471bf756814053e847c10f3eb003417bc523d30`, from "Apache License" to the end of the appendix);
- `licenses/BSD-3-Clause.json`: `hash` and `spdxId` `BSD-3-Clause`, `name` "BSD 3-Clause License", `url` `https://opensource.org/licenses/BSD-3-Clause`, `content` libyuv's `LICENSE` verbatim (`https://chromium.googlesource.com/libyuv/libyuv/+/refs/heads/main/LICENSE`), so the copyright line names its holder;
- `libraries/material-symbols.json`: `{"uniqueId": "material-symbols", "name": "Material Symbols", "licenses": ["Apache-2.0"]}`, without a version, because the icons are copied files. It stands for every file in `app/src/main/res/drawable` whose header comment names Material Symbols.

With this configuration the trial run lists 105 entries for `release` (104 dependencies and Material Symbols), the licenses `Apache-2.0` (every entry) and `BSD-3-Clause` (`camera-core` only), each with its text, in about 37 KB. The generated data keeps BSD-3-Clause on `camera-core`; `parseLicenseInfo` moves it to the line "libyuv (in Camera Core)" (T21).

**`collect<Variant>LicenseTexts`** (T18), in `app/build.gradle.kts`:

```kotlin
/** LICENSE and the NOTICE files of a variant's runtime artifacts, as raw resources (setup-settings-info-tabs M27, T18). */
abstract class CollectLicenseTexts : DefaultTask() {
    @get:Input abstract val artifactIds: ListProperty<String>               // "group:name:version", in the order of artifactFiles
    @get:InputFiles @get:PathSensitive(PathSensitivity.NONE) abstract val artifactFiles: ConfigurableFileCollection
    @get:Internal abstract val artifactList: ListProperty<File>             // the same files as a list, paired by index with artifactIds
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val keltKeyLicense: RegularFileProperty
    @get:OutputDirectory abstract val outputDirectory: DirectoryProperty
    @TaskAction fun collect() { /* below */ }
}

androidComponents {
    onVariants { variant ->
        val name = variant.name.replaceFirstChar(Char::uppercase)
        val task = tasks.register<CollectLicenseTexts>("collect${name}LicenseTexts") {
            val artifacts = variant.runtimeConfiguration.incoming.artifacts.resolvedArtifacts
            artifactIds.set(artifacts.map { all -> all.map { it.id.componentIdentifier.displayName } })
            artifactList.set(artifacts.map { all -> all.map { it.file } })
            artifactFiles.from(artifactList)
            keltKeyLicense.set(rootProject.layout.projectDirectory.file("LICENSE"))
            outputDirectory.set(layout.buildDirectory.dir("generated/licenseTexts/${variant.name}/res"))
        }
        variant.sources.res?.addGeneratedSourceDirectory(task, CollectLicenseTexts::outputDirectory)
    }
}
```

`variant.runtimeConfiguration.incoming.artifacts` yields the `.aar` and `.jar` files of the variant's runtime classpath with their module ids (confirmed in the trial run for `releaseRuntimeClasspath`: `camera-core-1.6.2.aar`, `kotlin-stdlib-2.4.21.jar`, `jakarta.inject-api-2.0.1.jar`, …). `artifactIds` and `artifactList` come from the same `resolvedArtifacts` provider and are paired by index; a different count fails the task. The pairing uses the list, not `artifactFiles`, because a file collection drops duplicates: `releaseRuntimeClasspath` resolves `androidx.core:core:1.19.1` and `androidx.lifecycle:lifecycle-livedata:2.11.0` twice each with the same file (106 artifacts, 104 files); repeated id-and-file pairs are scanned once. `artifactFiles` only fingerprints the files for up-to-date checks. The action:

1. clears `outputDirectory` and copies `keltKeyLicense` byte for byte to `raw/keltkey_license.txt`;
2. opens each artifact as a zip: a `.jar` with its entries, an `.aar` with its root entries and the entries of every `.jar` inside it (`classes.jar`, `libs/*.jar`); other files are skipped with an INFO log. An entry is a NOTICE file when its last path segment matches `(?i)NOTICE(\.(txt|md))?`;
3. writes `raw/third_party_notices.json` with `groovy.json.JsonOutput`: `{"notices": [{"uniqueId": "group:name", "version": "…", "path": "META-INF/NOTICE.md" (inside a nested jar "classes.jar!/…"), "content": UTF-8 text}]}`, sorted by `uniqueId` and `path`; an empty list when no artifact has one.

An artifact that cannot be opened (`IOException`, `ZipException`) fails the build with `GradleException("collect…LicenseTexts: cannot read <id> for NOTICE files")`: fatal, because a list without an existing NOTICE file would break Apache License 2.0 §4(d). A missing `LICENSE` fails Gradle's input validation.

**Ownership.** Completeness of the list belongs to the build: the plugin lists what the variant resolves, `collect<Variant>LicenseTexts` what its artifacts contain, and `LicenseDataTest` (§10) fails the gate where neither can notice a gap: a dependency missing from the list, a license without a text, a missing Material Symbols entry or an AboutLibraries runtime artifact. The app trusts the data and only guards against a crash (§7.1). Adding a dependency with a new license fails `LicenseDataTest` until `app/aboutlibraries/licenses/` has its text and, unless it is the Apache License 2.0, until `COMPONENT_LICENSES` labels it with its component (T21); adding a Material Symbols icon needs no change.

**Unit-test wiring.** In the existing `tasks.withType<Test>().configureEach { … }` block: `dependsOn("prepareLibraryDefinitionsRelease", "collectReleaseLicenseTexts")`; `systemProperty("keltkey.aboutLibrariesJson", …)` with the path `build/generated/aboutLibraries/release/res/raw/aboutlibraries.json` and `systemProperty("keltkey.licenseTextsDir", …)` with `build/generated/licenseTexts/release/res/raw`; both files and `gradle/libs.versions.toml` and `app/build.gradle.kts` declared as inputs (`withPropertyName("licenseData")`, `PathSensitivity.RELATIVE`), so a dependency change re-runs the tests. The release variant is checked because it is what ships; the debug build's list differs only by its `debugImplementation` parts.

## 10. Tests

`InfoRulesTest` covers §3:

- `gateScreen` / `startScreen`: `NO_CREDENTIAL_MANAGER` without a Credential Manager for every other input, a missing screen lock included; then `SCREEN_LOCK`, Welcome and `SETUP` in the order of M2; `MAIN` once all are passed; `startScreen` never returns `INFO`.
- `shownScreen`: the gate for every requested screen while one applies; `MAIN` for a requested gate screen once all are passed; `INFO` and `MAIN` as requested otherwise.
- `isGate` for every `AppScreen`; `backTarget`: `MAIN` for `INFO`, `null` for every other screen.
- `startView`: `CODES` only with TOTP codes on and the choice `CODES`. `shownView`: `CODES` becomes `PASSKEYS` while off, nothing else changes. `navigationViews`: the order *Passkeys*, *Codes*, *Settings*, without *Codes* while off.
- `setupContinueShown`, `showOffBadge` / `showOffCard` as before; the `acceptanceDate` tests stay. There is no `infoTabFor` and no test for it: (i) always opens `InfoTab.KELTKEY` (T4), which device check 179 covers.
- `splitAtMarker` (§7.2): the marker in the middle, at the start and at the end (empty parts), missing (null) and twice (null).

`TotpKeyStore.import` (§6.4), the Settings link's annotation and navigation (§7.2) and the recovery boxes (§12) need Android; device checks 204 to 207 cover them.

`StrongBoxRulesTest` covers `tryStrongBox` with the key-storage choice and `turnsOff` at 0, 2, 3, 4. `CheckFlowTest` covers the notice on `enter` with a failed import, on the third `rejectedRetry` (and its absence before), and that `startsAutoPrompt` holds right after the third retry. `ConditionReferenceHashPinTest` pins the one constant. `TranslationCatalogTest` checks the catalog and the folders.

`LicensesTest` (`ui/onboarding/`) covers `parseLicenseInfo` (§7.1) on small JSON strings: the sort order of parts (case-insensitive by name, then `uniqueId`); a missing or blank `name` (the `uniqueId`) and `artifactVersion` (no version); a library without `licenses`; a license id missing from `licenses` (shown by its id, no text); two parts naming one license (one text); two licenses on one part; a notice titled by its part, by its part without `-android`, and by its `uniqueId`; a blank notice skipped and the same notice text twice kept once; a missing `libraries`, `licenses`, `notices` or `uniqueId` throwing `JSONException`; and the components of T21 with a test mapping: the license moved from its host to a part of its own without a version, the host keeping its other licenses, the moved text carrying the component, the text order (generic licenses first, then the others), and a mapping entry whose host is missing or does not name the license changing nothing.

`LicenseDataTest` (T20) reads the release variant's generated files through the system properties of §9.3 and fails with a message naming the property or file when one is missing. It asserts:

1. every line of `app/build.gradle.kts` matching `^\s*implementation\(libs\.([A-Za-z0-9.]+)\)` names an alias of the `[libraries]` table of `gradle/libs.versions.toml` (the alias with `.` read as `-`), whose `group:name` is the `uniqueId` of a library in `aboutlibraries.json`; and that at least 15 such lines are found, so the pattern cannot silently match none;
2. `licenses` has `Apache-2.0` with a `content` containing "Apache License", "Version 2.0, January 2004" and "END OF TERMS AND CONDITIONS";
3. every license id named by a library is in `licenses` with a non-blank `content`;
4. a library `material-symbols` named "Material Symbols" names `Apache-2.0`;
5. `keltkey_license.txt` equals the repository's `LICENSE` byte for byte, starts with "MIT License" and contains "Copyright (c) 2026 Joachim Keltsch";
6. the component labels (T21), on `parseLicenseInfo` of the generated data with `COMPONENT_LICENSES`: every text whose license is not in `GENERIC_LICENSE_IDS` has a `component`, exactly one part has that name, and that part names the license and no other part does; in the generated `aboutlibraries.json`, `BSD-3-Clause` is named only by `androidx.camera:camera-core`, because its checked-in text carries libyuv's copyright line; the parsed parts hold "libyuv (in Camera Core)" without a version naming only "BSD 3-Clause License", the `androidx.camera:camera-core` part does not name it, a part "Material Symbols" exists, and no part is named "KeltKey"; so a new library with a license of its own fails here until it is labelled;
7. no `uniqueId` starts with `com.mikepenz`;
8. `third_party_notices.json` parses with `parseLicenseInfo` together with `aboutlibraries.json`, and every notice has a `uniqueId` that is a library of the list (after the `-android` / `-jvm` rule of §7.1) and a non-blank `content`.

`TotpSettings`, `AppSettings`, `MainActivity` and the composables need Android and have no unit tests (no Robolectric, no instrumented tests); the device checks of [device-test.md](device-test.md) cover them.

## 11. README and ROADMAP

- **README, new section `## Screens`**, after *TOTP codes*, with three Mermaid `flowchart TD` graphs, each with a one-sentence lead. Node and edge labels are quoted strings. The graphs show:
  1. *Start and gates:* KeltKey opens → "Credential Manager?" (no → blocking screen) → "Screen lock set?" (no → screen-lock gate, which returns to the check after *Set screen lock*) → "Welcome accepted?" (no → Welcome page → *Continue*) → "Setup done or turned on?" (no → setup step → turned on, or *Continue* with an unknown status) → "Start view" → *Passkeys* tab (also while TOTP codes are off) or *Codes* tab. A note node: back on a gate screen leaves the app.
  2. *Main navigation*, with the lead "The navigation bar switches between the main tabs; (i) opens the Info page, and the "turned off" card leads to Android's passkey settings:": the bar *Passkeys* · *Codes* (only while TOTP codes are on) · *Settings*; (i) from every main tab → Info *KeltKey* tab; the Info page as a subgraph with the tabs *KeltKey*, *Passkeys*, *Codes*, which the tab row switches between; the *KeltKey* tab's headings *Passkeys* → Info *Passkeys* tab and *Codes* → Info *Codes* tab (also while TOTP codes are off); Info back → the tab (i) was tapped on; no *Show passkeys* or *Show codes* edge; the "turned off" card on *Passkeys* and *Codes*: *Open passkey settings* → Android's passkey settings (a node outside KeltKey; returning with KeltKey turned on removes the card and the badge), close → hidden until the next fresh start; a passkey row → passkey detail → back; a code's long press or "…" → code management → back; back on a tab → leave the app.
  3. *Adding a code:* Codes list "+" → camera screen ("+" → text screen while the camera is permanently denied); camera ↔ text (*Use text instead* / *Use camera instead*); *Use a picture instead* → Android's photo picker; a scanned or typed single code → check screen; a scanned export part → saved at once, next part or *Done* → list; picked or shared pictures (*Share* › KeltKey) and an `otpauth-migration://` link → result screen (a single code from one picture → check screen); an `otpauth://` link → saved at once into the TEE → code management; check screen: *Code accepted* → reminder or icon offer → list; *Code rejected, retry* on the StrongBox key → check screen with the TEE key; *Code rejected, cancel* → list; back on any add screen → list. A note node: shares and links are dropped while a gate is shown or TOTP codes are off.
- **README text:** *Turning KeltKey on* (on a phone without Credential Manager only the blocking screen, then the screen-lock gate; after setup the start view opens, not the Info page); *TOTP codes* (the bar *Passkeys*, *Codes*, *Settings*; the start view in the Settings section *Start view*; turning TOTP codes off; the *TEE \| StrongBox* choice per algorithm in the Settings section *Key storage for codes* and KeltKey's automatic switch to *TEE* with the check screen's panel instead of the stop offer); *Security model and limitations* (the Info bullet: the tabs *KeltKey*, *Passkeys*, *Codes*; (i) always opens *KeltKey*, and back returns to the main tab it was tapped on; *KeltKey* explains how KeltKey's keys are kept in StrongBox or protected by the TEE and cannot be exported, with the headings *Passkeys* and *Codes* leading to those tabs; every tab shows the logo, its intro, then the collapsed red Warning section with only its heading in the header, then the rest of its content; *Codes* and the *Codes* heading stay while TOTP codes are off; no *Show passkeys* or *Show codes* buttons; *Passkeys* goes on with *Creating a passkey on this phone* (steps and webauthn.io for a first try) and *Creating a passkey from a computer*, both plain text with a heading; *KeltKey* ends with the copyright line "© 2026 Joachim Keltsch · MIT License" and the collapsed *Open-source licenses* section; the Settings bullet: the five sections of M16, each an outlined card holding a collapsible header with its controls below, the *Passkey provider* explanation (a short introduction, the setup steps and the service-limit hint), the *Passkey provider* controls by status (the provider status row of M29 with its icon and the status line of M28 for every status, and *Open passkey settings* below it while turned off or unknown), and the controls of *Key storage for codes* and *Start view* disabled while TOTP codes are off; the badge-and-card bullet: the card's *Open passkey settings* opens Android's passkey settings; the screen-lock gate); *Dev and release builds* (`app_name` derives from `product_name`; the debug build is shown as "KeltKey Beta" and keeps the package `net.keltsch.keltkey.dev`, so every `adb` command keeps `.dev`; texts say "KeltKey" also in the debug build except where they quote Android; installing KeltKey Beta over an older KeltKey Dev keeps its data, changes the launcher label and asks for acceptance once). Every other current-state README text that means the debug build's displayed name says "KeltKey Beta" (for example *Turning KeltKey on*, step 3: "debug builds: **KeltKey Beta**"). The trash texts of *TOTP codes* and *Security model and limitations* follow §8.3. *License*: after the Material Symbols paragraph, which also names `ic_warning.xml` and the question-mark icon `ic_help.xml`, and the ZXing and CameraX paragraph, which adds that CameraX's `camera-core` includes libyuv under the BSD 3-Clause License, one paragraph: "The Info page's *KeltKey* tab shows, under *Open-source licenses*, the license texts, every open-source component the app ships with its license (libyuv in its own line), and the contents of their NOTICE files. The list is generated at build time by the [AboutLibraries](https://github.com/mikepenz/AboutLibraries) Gradle plugin; the app contains no AboutLibraries library." In *Maintainer-verified checks*, the entries of earlier specs keep "KeltKey Dev"; the summary paragraph gets one sentence: "*(Since 1i, the debug build is shown as "KeltKey Beta"; its package is still `net.keltsch.keltkey.dev`.)*"
- **README *Maintainer-verified checks*:** the summary paragraph names checks 170–207 of [device-test.md](device-test.md) with the results recorded there (the run of 2026-11-06 on the Pixel 7: 170–191 and 193–206 pass, 170 without its no-Credential-Manager case, 202 without its unknown-status row, 185–187 on the re-run after the StrongBox fix of M33; 192 not producible; 207 not run yet); the list holds the entries 170–207 with the titles of device-test.md, ✅ for a ticked check and ⬜ otherwise. Every "Since 1i" note under an earlier check is replaced by the text below (each check keeps its other notes; only the 1i note changes):
  - 1: "*(Since 1i, the gear opens the setup step until setup is done and the start view after it, and the status line is on the Settings tab; see checks 174, 177 and 180.)*"
  - 69: "*(Since 1i, Continue leads to the setup step while KeltKey is turned off and to the start view otherwise; see checks 174 and 176.)*"
  - 70: "*(Since 1i, every Info tab shows the Warning section directly below its intro, its header shows only the heading, without "Accepted", and the Info page has no *Show* buttons; see check 179.)*"
  - 71: "*(Since 1i, the Info page has no Setup section; the status and the setup content are on the setup step and the Settings tab, and the off status reads "Turned off. Turn on KeltKey Beta in Android's passkey settings."; see checks 174 and 180.)*"
  - 72: "*(Since 1i, Attestation is a section of the Settings tab with a collapsed explanation and its switch, and *Creating a passkey*, now headed *Creating a passkey on this phone*, is on the Info page's Passkeys tab; see checks 179, 181 and 199.)*"
  - 73: "*(Since 1i, the gear opens the setup step while setup is pending and the start view once it is done, also while KeltKey is turned off, and the Info page has no *Show passkeys* button; see checks 175, 177 and 179.)*"
  - 76: "*(Since 1i, the Info page has no Setup and no Attestation header, *Creating a passkey from a computer* is a plain heading without a state, and the Warning header reads only its heading, without "Accepted"; see checks 191 and 199.)*"
  - 78: "*(Since 1i, *Creating a passkey from a computer* is no longer collapsible: it is plain text with its heading, the last item of the Info page's Passkeys tab, below the Warning section and *Creating a passkey on this phone*; see checks 179 and 199.)*"
  - 79: "*(Since 1i, the Info page never scrolls on its own; see check 179.)*"
  - 80: "*(Since 1i, an accepted start opens the setup step until setup is done and the start view after it, also while KeltKey is turned off; see checks 175 and 177.)*"
  - 82: "*(Since 1i, an unknown status before setup is done shows the setup step; see check 192.)*"
  - 129: "*(Since 1i, the bar reads *Passkeys*, *Codes*, *Settings*, KeltKey opens on the start view, *Passkeys* by default, and with KeltKey turned off a fresh start opens the setup step until setup is done; see checks 176, 177 and 178.)*"
  - 131: "*(Since 1i, back returns to the main tab (i) was tapped on, and the Info page has no *Show* buttons; see check 179.)*"
  - 135: "*(Since 1i, there is no stop offer: the third rejection switches SHA-1 to *TEE* in the Settings section *Key storage for codes* and the check screen says so; see checks 185 and 186.)*"

  After the change, `grep -n "Since 1i" README.md` lists exactly these 14 notes and the summary paragraph's sentence on "KeltKey Beta", and no note cites a check number outside 170–207.
- **README text for M33–M35:** *TOTP codes*: a code whose key is gone shows, on its management screen, the box *Recovering this code* with the recovery steps instead of *Where copies of this key may exist*; *Security model and limitations*: the Info bullet says that "Settings" in the *Codes* intro opens the Settings tab, and the passkey-list bullet that a broken passkey's detail screen shows the box *Recovering this passkey* with the recovery steps. M33 changes no README text: a StrongBox import still lands in StrongBox where the phone has it.
- **ROADMAP:** item **1i** describes the final state (screen-lock gate, setup step, start view, Settings tab whose five sections are each a framed card with a collapsible header and its controls, with a short introduction in *Passkey provider*, TOTP codes on/off, the *TEE \| StrongBox* choice per algorithm in *Key storage for codes*, the *Start view* section, Info tabs *KeltKey* / *Passkeys* / *Codes* with (i) always opening *KeltKey*, the Warning section below each intro, no *Show* buttons and the two plain how-to blocks of the *Passkeys* tab, the copyright line and the build-generated *Open-source licenses* section at the bottom of the *KeltKey* tab, the provider status row with its icon and an instruction on the setup step and the Settings tab, badge and card with *Open passkey settings*, the Welcome warning's reason why there is no backup, one key-storage vocabulary in every text (kept in StrongBox or protected by the TEE, cannot be exported; stealing a key would take an attack on the phone's hardware or its TEE, and the StrongBox pills' image of grinding the chip open), the trash named *Trash* (*Move to trash*, *Trash (N)*, *In trash*, with *Delete now* only for a deletion for good), the debug build shown as "KeltKey Beta" with its package and data unchanged, product name, dark splash screen, screen graphs, the StrongBox import recorded without reading the key's properties, the Settings link in the *Codes* intro, the recovery boxes of broken entries) with the results of device checks 170–206 as in the README summary paragraph. Items 1g and 1h stay as they are.

## 12. Recovery boxes for broken entries (M35, T23)

`ui/credentials/RecoveryBox.kt` (new):

```kotlin
/**
 * How to recover an entry whose key is gone (setup-settings-info-tabs M35, T23): a neutral information box
 * in the copies box's card style, always open, with a heading and one text per paragraph.
 */
@Composable
fun RecoveryBox(heading: String, paragraphs: List<String>)
```

It draws exactly the frame of `CopiesBox` (`CodeDetailScreen.kt`): `Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = secondaryContainer, contentColor = onSecondaryContainer))` around a `Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp))` holding `RecentlyDeletedHeader(heading, expanded = true, toggles = false, onToggle = {})`, which draws the copies box's header text with heading semantics and no chevron, no click action and no state; then a `Column(Modifier.padding(start = 4.dp, end = 4.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp))` with one `Text(it, style = bodyMedium)` per paragraph. There is no expansion state.

- **Code management screen** (`CodeDetailScreen`): below the card and its 16 dp spacer, `if (item.hasKey) CopiesBox(entity.channel, entity.imported) else RecoveryBox(stringResource(R.string.code_recovery_heading), listOf(stringResource(R.string.code_recovery_intro, productName), stringResource(R.string.recovery_step_sign_in, productName), stringResource(R.string.code_recovery_steps, productName)))`. `CopiesBox` and its KDoc stay; the KDoc says it is shown for a code with a key. The KDoc of `CodeDetailScreen` names both boxes.
- **Passkey detail screen** (`CredentialDetailScreen`): below the card, `if (!item.hasKey) { Spacer(Modifier.height(16.dp)); RecoveryBox(stringResource(R.string.recovery_heading), listOf(stringResource(R.string.recovery_intro), stringResource(R.string.recovery_step_sign_in, productName), stringResource(R.string.recovery_steps, productName))) }`. A passkey with a key shows nothing new. The KDoc names the box.
- `productName` is `stringResource(R.string.product_name)` (§8.1).

Both conditions are `item.hasKey`, the one that already chooses the *Broken* pill, so the box appears exactly with that pill: for a broken entry in the list and for a broken entry in the trash (its card then also shows *In trash*). An entry that becomes broken or is restored while the screen is open recomposes with the new `item` and switches its box with its pill. Nothing in the box can fail; it reads string resources only. TalkBack reads the heading as a heading, then each paragraph; heading navigation finds it. In right-to-left locales the box mirrors like the copies box, and each paragraph takes its direction from its first strong character (*right-to-left text* term).
