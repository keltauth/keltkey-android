# Requirements: KeltKey welcome gate and Info page

Related: [design](design.md) · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [on-device passkeys requirements](../on-device-passkeys/requirements.md) ("G1-R*n*") · [passkey-list polish requirements](../passkey-list-polish/requirements.md) ("G1b-R*n*", decisions "G1b-M*n*") · [goal 3a requirements](../ctap2-attestation-state/requirements.md) ("G3a-R*n*") · [passkey trash design](../passkey-trash/design.md) ("G1f-T*n*")

## Introduction

KeltKey's one setup screen ("Setup & warnings", reached on first start and from the (i) button of the passkey list) mixes a one-time warning, setup steps and settings, and ends in a "Continue" button that only matters once. Its data-loss warning advises a "second authenticator" but does not require the user to acknowledge that KeltKey must not be their only key.

This spec splits that screen in two:

- A **Welcome** page, shown on every start until the user accepts it. It repeats the unchanged intro and a rewritten backup warning, and ends in a checkbox "I have another security key and do not rely on KeltKey alone" and a **Continue** button that is enabled only while the box is ticked. Pressing Continue stores the moment of acceptance for good (until Clear storage or reinstall) and opens the Info page. **Until then KeltKey is not offered as a target for creating passkeys.** Signing in is not affected.
- An **Info** page, the destination of the list's (i) button, with a "← Info" top bar. It shows the intro, an always open **Creating a passkey** section in plain text like the intro, with the first steps and a demo site for a first try, a collapsed **Creating a passkey from a computer** section, a **Setup** section that collapses once KeltKey is turned on and shows the provider status in its header, a collapsed **Attestation** section with its state in the header, a red, collapsed **Warning: there is no backup** section with "Accepted" in its header and, inside, the Welcome page's warning and the confirmed statement with a checkmark and the date it was confirmed on, and a **Show passkeys** button. Opened while KeltKey is turned off, the page scrolls once so that Setup's top is at the top of the screen; when KeltKey is turned on while the page is shown, it scrolls back to the top. An accepted user whose KeltKey is turned off starts on this page instead of the passkey list.
- A **blocking screen** for phones without Android's Credential Manager, shown instead of everything else.

It also rewrites the attestation explanation and the two *Attested* pill explanations in plainer words, and deletes the claim that registering the same account again replaces the previous KeltKey passkey.

The maintainer's decisions **M1–M23** are recorded in the [design's decision log](design.md#0-decision-log-authority), which is the authority. Where this document and the log differ, the log wins. Requirements marked *[design]* are technical choices the design makes.

## Glossary

- **Acceptance:** the stored moment at which the user, with the Welcome checkbox ticked, pressed Continue. Stored as `welcome_accepted_at` (epoch milliseconds) in the `app_settings` SharedPreferences file; *accepted* means that this moment is stored.
- **Welcome page:** the gate page with the intro, the backup warning, the checkbox and Continue.
- **Info page:** the page with the "← Info" top bar that replaces the old setup screen.
- **Warning section:** the red collapsible section at the bottom of the Info page that repeats the Welcome page's backup warning, the confirmed statement and the date of the acceptance.
- **Fresh start:** the main activity starting without saved state — after a cold start, after it was finished, or as a new instance. Returning to the running activity, a rotation and a process restore are not fresh starts.
- **Blocking screen:** the screen shown instead of every other screen when the phone has no Credential Manager service.
- **Opening (of the Info page):** the Info page entering the screen anew — after Continue on the Welcome page or after the list's (i) button. A rotation or a process restore while it is shown continues the same opening; leaving it for the passkey list ends it.
- **Passkey list:** the existing credentials area (list and detail screen, `CredentialsRoute`).
- **Create query:** the Credential Manager's `onBeginCreateCredentialRequest` call to KeltKey's provider service, which decides whether KeltKey appears as a target for a new passkey (for example under "Save another way").
- **Provider status:** what the app knows about whether KeltKey is turned on as a credential provider (R8.1): `Enabled` (turned on), `Disabled` (turned off), `Unknown` (the query threw) or `NoCredentialManager` (no Credential Manager service).

## Requirements

### Requirement 1: Acceptance state (M4)

1. THE app SHALL store the acceptance as the moment of acceptance, `welcome_accepted_at` (a `Long` of epoch milliseconds), in the existing `app_settings` SharedPreferences file, read and written only through `AppSettings`. Its default SHALL be *not accepted*; the app SHALL count as *accepted* exactly while a moment is stored.
2. A missing or unreadable value (a non-`Long` in a hand-edited file) or a value of 0 or less SHALL count as *not accepted*.
3. `AppSettings` SHALL offer no way to store *not accepted*: acceptance can only be written, never revoked, by the app. Once stored, the moment SHALL NOT change.
4. THE acceptance SHALL NOT be backed up or transferred (the existing `allowBackup="false"` and data extraction rules); Clear storage and reinstalling SHALL reset it.

### Requirement 2: Start destination and navigation (M1, M6, M16, M20)

1. ON a fresh start of the main activity, THE app SHALL show the Welcome page while *not accepted*; while *accepted*, the Info page if the provider status is `Disabled`, and the passkey list if it is `Enabled` or `Unknown`. (Without a Credential Manager, R8.2 applies first.)
2. WHILE *not accepted*, THE app SHALL show nothing but the Welcome page, whatever screen was saved before (rotation, process restore, a second activity instance).
3. ON the Welcome page system back SHALL leave the app (the default activity behaviour) without storing acceptance.
4. WHEN Continue is pressed, THE app SHALL store acceptance and replace the Welcome page with the Info page.
5. THE list's (i) button SHALL open the Info page. *[design]* Its accessible label SHALL be "Info".
6. ON the Info page, both the top bar's back arrow and system back SHALL show the passkey list — also right after acceptance.
7. THE Info page's **Show passkeys** button SHALL show the passkey list. It SHALL always be shown on the Info page.
8. *[design]* THE shown screen SHALL survive rotation. The Info page's section expansion states, its scroll position (as far as the rotated layout allows) and the Welcome checkbox SHALL survive rotation but SHALL NOT be persisted.
9. THE start rule of R2.1 SHALL apply only on a fresh start: WHEN the user returns to the running activity (for example from Android's settings), or after a rotation or a process restore, THE app SHALL keep the screen that was shown, whatever the provider status is now.

### Requirement 3: Welcome page (M2, M4)

1. THE Welcome page SHALL show, top to bottom: the logo, the app name, the unchanged intro (`onboarding_what`), a red card headed "Warning: there is no backup" holding the four paragraphs of design §8.1 (`welcome_lose_access`, `welcome_reset`, `welcome_no_backup`, `welcome_sync`), the checkbox labelled "I have another security key and do not rely on %1$s alone", and a Continue button. It SHALL have no top app bar.
2. THE checkbox SHALL be unticked whenever the Welcome page is newly composed (app start, process restore, a new activity instance). It SHALL keep its state across rotation and while the activity is only in the background; since Android 12 keeps a root launcher activity alive on system back, the state also survives that. The whole row (box and label) SHALL toggle it.
3. THE Continue button SHALL be disabled while the box is unticked and enabled while it is ticked.
4. THE checkbox and Continue SHALL appear on the Welcome page only; after acceptance the app SHALL show the acceptance only in the Warning section: as "Accepted" in its header and as the checkmarked statement and its date line at the end of its body (M19).

### Requirement 4: Creating a passkey before acceptance (M5)

1. WHILE *not accepted*, THE provider's create query SHALL return a response without create entries, so that KeltKey is not offered as a target for a new passkey; this SHALL hold for registrations on the phone and for registrations from a computer by QR code.
2. WHEN acceptance is stored, THE next create query SHALL offer KeltKey's entry as today, without an app restart.
3. *[design]* AS defence in depth, IF a registration reaches KeltKey's selection phase while *not accepted*, THEN `Authenticator` SHALL refuse it before any key is generated, and the user SHALL see the dialog "Before you create a passkey, open KeltKey and confirm that you have another security key."; the caller SHALL receive `NotAllowedError`.
4. THE create query SHALL log at INFO when it withholds the entry because acceptance is missing.
5. THE feature SHALL NOT change sign-in: the get query and the sign-in flow SHALL NOT read the acceptance.

### Requirement 5: Info page (M6–M10, M13–M15, M17, M19, M20)

1. THE Info page SHALL have a top app bar titled "Info" with a back arrow at the start, in the pattern of the passkey detail screen.
2. BELOW it, top to bottom: the logo, the app name and the intro (`onboarding_what`); the Creating a passkey section; the Creating a passkey from a computer section; the Setup section; the Attestation section; the Warning section; the Show passkeys button.
3. THE Warning section SHALL be collapsible and collapsed by default, with the same header shape and accessibility semantics as Setup and Attestation, in the error container colours with a red border. Its header SHALL show "Warning: there is no backup" and "Accepted" whether collapsed or expanded. Expanded, it SHALL show exactly the Welcome page's four paragraphs, from the same string resources, followed by the confirmed statement — the Welcome checkbox's label from the same string resource, with the app name — preceded by a Material check icon (not a text character and not a checkbox); it SHALL NOT repeat the heading and SHALL NOT show a checkbox. Directly below the statement THE section SHALL show the line "confirmed on {date}" in italics, starting where the statement's text starts (after the icon, not under it); {date} SHALL be the day of the acceptance moment in the phone's time zone, without a time, in the medium date format of the phone's locale. The line SHALL always be shown. A screen reader SHALL read the icon, the statement and the date line as one element that starts with "Accepted".
4. THE Setup section SHALL be collapsible. Its header SHALL show "Setup" and, as its summary in the normal summary style, the provider status text: "%1$s is turned on" (`Enabled`), "Not turned on yet" (`Disabled`) or "Status unknown" (`Unknown`), whether collapsed or expanded. Expanded, it SHALL show the setup steps, the *Open passkey settings* button, the settings fallback text when it applies, the service-limit hint and the not-preferred hint, and nothing else, whatever the provider status.
5. THE Setup section SHALL be collapsed by default when the provider status is `Enabled` and expanded by default when it is `Disabled` or `Unknown`. The default SHALL be derived each time the Info page is opened and again whenever the provider status changes while it is shown; it SHALL NOT be persisted.
6. THE Creating a passkey section SHALL always be expanded and SHALL be shown without a card or tint, as plain text on the page background like the intro, with its heading. It SHALL show three numbered steps — open a site that supports passkeys and sign in; choose to add a passkey in the account's security settings; "Save another way" → the app — and then name webauthn.io as a passkey demo site for a first try, as plain text that is not a link (design §8.1).
7. THE Attestation section SHALL be collapsible and collapsed by default. Its header SHALL show "Attestation" and the setting's state ("On" / "Off") whether collapsed or expanded. Expanded, it SHALL show the two-paragraph explanation of design §8.1 and, after it, the switch "Send attestation when a site asks for it".
8. EACH collapsible header (Setup, Creating a passkey from a computer, Attestation, Warning) SHALL be one TalkBack heading that announces its title, its summary and whether it is expanded or collapsed, and SHALL announce its toggle as "show" / "hide", as the Recently deleted header does.
9. THE switch SHALL keep its existing behaviour: default on, effective for the next registration without restart (G3a-R3.1–R3.5).
10. THE Creating a passkey from a computer section SHALL be collapsible and collapsed by default, directly below Creating a passkey and above Setup. Its header SHALL show its title and the summary "Scan a QR code with this phone"; expanded, it SHALL show the three steps of design §8.1: choose a phone or another device in the computer's browser, scan the QR code with this phone (Bluetooth on both devices), choose the app on the phone.
11. ON every opening of the Info page while the provider status is `Disabled`, THE page SHALL, once its layout is complete, scroll so that the top of the Setup section is at the top of the visible area, directly below the top bar — also when the sections below Setup are too short to allow it otherwise. This SHALL apply right after Continue, on every later opening by (i) and on a fresh start on the Info page (R2.1). ON an opening while the status is `Enabled` or `Unknown`, THE page SHALL start at the top and SHALL NOT scroll.
12. THE scroll of R5.11 SHALL happen at most once per opening: not again on recomposition, rotation or process restore — only a scroll that an activity recreation interrupted before it finished is completed once in the new activity — and a scroll by the user SHALL stop it and SHALL NOT be undone. IF the user collapses Setup or scrolls before the scroll has started, THEN the page SHALL NOT scroll to Setup in that opening.
13. WHEN the provider status changes from `Disabled` or `Unknown` to `Enabled` while the Info page is shown (typically on returning from Android's passkey settings), THE Setup section SHALL collapse (R5.5) and THE page SHALL scroll to the top, so that Creating a passkey is visible. ON any other status change, or when the status is unchanged on return, THE page SHALL keep its scroll position.

### Requirement 6: Texts (M2, M10, M12, M18, M21–M23)

1. THE strings of design §8.1 SHALL be added, reworded or removed exactly as listed there, with correct XML escaping (`\'`, `\"`), the app name as `%1$s` where the list shows it, and no other wording change.
2. `explain_attested` and `explain_attested_via_client` SHALL take the app name as `%1$s`, and the detail screen SHALL format them with it.
3. `warning_replace`, `warning_destroy`, `warning_no_backup` and `setup_and_warnings` SHALL be removed from `strings.xml`; no source file SHALL reference them. No string SHALL be left without a reference.
4. THE claim that registering the same account again replaces the previous KeltKey passkey for it (the `warning_replace` sentence and the README's *How you can lose your passkeys* sentence) SHALL NOT appear in the app or the README. The README trash bullet's "Registering the same account again replaces its passkey in the trash." SHALL stay, since it describes passkey-trash behaviour this feature does not change. The registration behaviour itself SHALL NOT change.

### Requirement 7: Tests and documentation (M23)

1. JVM unit tests SHALL cover: the start screen for both acceptance states and every provider status, including the blocking screen; that nothing but the blocking screen is shown without a Credential Manager, for every requested screen; that a restored request for the blocking screen on a phone with a Credential Manager starts afresh; that nothing but the Welcome page is shown while *not accepted*, for every requested screen; that a Welcome page requested while *accepted* is shown as the Info page; the back target of every screen (blocking screen, Welcome, Info, list); the Setup default for each provider status the Info page can show (`Enabled`, `Disabled`, `Unknown`); the Info page's scroll decision for an opening under each of those statuses, for an unchanged status and for every status change; the scroll offset of Setup; the bottom fill for a short and a long enough rest of the page; the acceptance date's day in a given time zone and its locale format; the create-query decision for every combination of passkey request, well-formed request and acceptance; and that exactly the two attested pill explanations take the app name and none takes both the app name and the countdown. No instrumented or Compose UI test infrastructure SHALL be added.
2. THE README SHALL describe the Welcome page and its effect on creating passkeys, repeat the new warning (naming both a device wipe and a forced screen-lock reset by a device administrator or work-profile policy (M3), and the requirement of an independent physical security key), drop the replacement claim, update the passkey-list bullet for the pill explanations' new length ("in a sentence or two") and the reworded via-client text, call the setting's location the Attestation section of the Info page, describe the Info page in its final order with its scrolling (design §12), say that an accepted user whose KeltKey is turned off starts on the Info page, mention the date line, the "Status unknown" header and the blocking screen, list device checks 67–83, marked as not tested, and annotate the earlier checks 1 and 32, whose UI this feature changes. It SHALL contain no text about upgrading from an earlier build and no maintainer check that tests one (design §12); check 10, which verifies that CI and local builds share one signing key, is not an upgrade check.
3. ROADMAP SHALL describe item 1g in the style of the existing entries — the Info page in its final order, the provider-status handling and device checks 67–83, not claimed as verified — without text about upgrading (earlier items keep their own schema notes), and item 1c SHALL note that the forced reset is now named in the in-app warning and the README, and SHALL no longer say it is acknowledged nowhere in the app.
4. `device-test.md` SHALL cover: the fresh install and Clear storage; system back on the Welcome page; KeltKey's absence as a create target before acceptance, on the phone and by QR code, with the log line; acceptance and the navigation that follows; the Warning section (position, colour, collapsed default, "Accepted", the four paragraphs, the checkmarked statement, no checkbox); the Setup default for each provider status, including turning KeltKey off and on while the Info page is open; the Creating a passkey steps and the plain-text webauthn.io line; the computer section and a registration that follows it; the Attestation header state and the switch after the explanation; the scroll to Setup on opening and to the top on turning KeltKey on (R5.11–R5.13); Show passkeys and the (i) button; the texts; rotation; TalkBack; light and dark theme; the start screen on a fresh start versus a return (R2.1, R2.9); the date line (R5.3); the unknown status (R8.5) and the blocking screen (R8.2), each stating honestly whether it can be produced on the test phone. It SHALL contain no check that installs over an earlier build.
5. THE gate `./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug` SHALL pass.

### Requirement 8: Provider status and Credential Manager availability (M11–M13)

1. THE app SHALL derive the provider status from the platform, the same way on every supported Android version: `getSystemService(CredentialManager)` returns `null` → `NoCredentialManager` (KeltKey cannot be used at the moment); otherwise `isEnabledCredentialProviderService` for KeltKey's provider service returns `true` → `Enabled` (KeltKey is turned on), `false` → `Disabled` (KeltKey is turned off), throws → `Unknown`. It SHALL read it on every start of the activity and on every return to it.
2. IF the provider status is `NoCredentialManager`, THEN THE app SHALL show the blocking screen instead of every other screen, before and instead of the Welcome page, whatever screen was requested or saved.
3. THE blocking screen SHALL show the logo and the app name as the other pages do, and a red card headed "Credential Manager not available" with the two paragraphs "This phone does not provide Android's Credential Manager, which %1$s needs to work as a passkey provider, so %1$s cannot be used at the moment." and "You can try restarting the phone. If that does not help, check for an Android update or ask the phone's manufacturer whether it supports Credential Manager." (design §8.1). It SHALL have no top bar and no button.
4. ON the blocking screen system back SHALL leave the app.
5. WHILE the provider status is `Unknown`: a fresh start of an accepted user SHALL open the passkey list (R2.1); the Setup header SHALL show "Status unknown" in the normal summary style, not in the error colour (R5.4); Setup SHALL be expanded by default (R5.5) but the page SHALL NOT scroll to it on opening (R5.11); THE app SHALL offer no action to repeat the query and no extra hint. The status read on the next return or start (R8.1) SHALL replace it.
6. THE app SHALL log a missing Credential Manager at ERROR, and a query that throws at WARN with the exception, at every read.
7. THE provider service's create and get queries SHALL NOT change for this requirement.
8. *[design]* THE meaning of a throwing query as `Unknown` rather than as a missing Credential Manager SHALL rest on the platform-source verification recorded in design §14.5.

## Acceptance criteria

1. After a fresh install the app opens on the Welcome page: logo, app name, the unchanged intro, the red card with the four §8.1 paragraphs, an unticked checkbox and a disabled Continue button, and no top bar.
2. Ticking the checkbox (by the box or its label) enables Continue; unticking disables it again; the ticked state survives a rotation.
3. System back on the Welcome page leaves the app without storing acceptance; reopening it shows the Welcome page again (after a force-stop or on a fresh start the box is unticked).
4. Before acceptance, with KeltKey turned on as an Additional service, registering on https://webauthn.io in Chrome on the phone does not list KeltKey under "Save another way", a QR-code registration from a computer does not list KeltKey on the phone, and logcat shows `Service: welcome not accepted; no create entry`.
5. Pressing Continue opens the Info page with "← Info"; from there the back arrow and system back each show the passkey list; the next app start (KeltKey turned on) opens the passkey list; and a registration now offers KeltKey and succeeds without an app restart.
6. On the Info page the last section before Show passkeys is the red Warning section, collapsed, with "Warning: there is no backup" and "Accepted" in its header; a tap expands it and shows the Welcome page's four paragraphs word for word and then a check icon followed by "I have another security key and do not rely on KeltKey Dev alone" and, below it in italics and aligned with the statement's text, "confirmed on" and the date of the acceptance, without a repeated heading and without a checkbox; TalkBack reads the icon, the statement and the date line as one element, "Accepted, I have another security key …, confirmed on …".
7. With KeltKey turned on, the Setup section is collapsed and its header reads "Setup" with "<app name> is turned on"; after turning KeltKey off in the system settings and returning, it is expanded with "Not turned on yet"; its content is the steps, button and hints; a tap on its header toggles it.
8. The Creating a passkey section is always expanded, without a card or tint, in plain text like the intro, and shows the three steps and the webauthn.io line of design §8.1, which is not tappable; the Attestation section is collapsed with "On" (or "Off") in its header; expanded, its two paragraphs come first and the switch last; toggling the switch updates the header and is still in effect after a force-stop.
9. Show passkeys and the list's (i) button navigate as R2.5 and R2.7 require; TalkBack reads the (i) button as "Info".
10. `strings.xml` contains exactly the §8.1 entries for the keys listed there; `grep -rn "warning_replace\|warning_destroy\|warning_no_backup\|setup_and_warnings" app/src` finds nothing; lint reports no `UnusedResources`; the README contains no "replaces the previous" claim.
11. The *Attested* pill opens "When this passkey was registered, <app name> attested to the site …" for an `android-key` passkey and the browser variant for an `android-key (handed to the browser)` passkey, with the app name filled in.
12. The JVM tests of R7.1 exist and pass; the gate passes.
13. README, ROADMAP and `device-test.md` are updated as R7.2–R7.4 require; none of them describes or checks upgrading from an earlier build — the only remaining mentions are the notes of design §12 that a check was withdrawn because KeltKey has no upgrade path, the `adb install -r` command (the install step and the dev-key bullet of *Dev and release builds*), check 10, and the earlier goals' ROADMAP notes that record their own schema decisions (1d and 1f: "no migration; earlier builds must be uninstalled"; 3a: "No backfill is needed").
14. Directly below Creating a passkey and above Setup, the Creating a passkey from a computer section is collapsed with "Scan a QR code with this phone" in its header; expanded it shows the three steps of design §8.1 with "KeltKey Dev" filled in, and following them for a registration from a computer creates a KeltKey passkey.
15. The Info page's sections appear in the order intro, Creating a passkey, Creating a passkey from a computer, Setup, Attestation, Warning, then Show passkeys, each in the default state of R5.3, R5.5, R5.6, R5.7 and R5.10.
16. With KeltKey turned off, the Info page — right after Continue and when opened by (i) — shows Setup expanded with its top directly below the top bar; a rotation or a manual scroll afterwards does not bring it back; with KeltKey on, the page opens at the top without scrolling.
17. With the Info page open and KeltKey turned off, going to Android's passkey settings, turning KeltKey on and returning collapses Setup and scrolls the page to the top; returning without turning it on leaves the page where it was.
18. Accepted, with KeltKey turned off, a force-stop and a new start open the Info page with Setup expanded at the top, and back shows the list; with KeltKey turned on they open the list; returning to the running app from Android's settings without turning KeltKey on keeps the passkey list.
19. The date line shows the day without a time in the phone's medium date format (for example "Oct 16, 2026" in English (United States)), changes format with the phone's language, and keeps its date on later days.
20. `grep -rn "CheckFailed\|status_check_failed\|status_try_again\|onRetryStatus\|summaryIsError\|KEY_OLD_WELCOME_ACCEPTED\|welcome_accepted\"\|✓" app/src` finds nothing; lint reports no `UnusedResources`.
21. With an unknown status, Setup's header reads "Status unknown" in the normal summary colour, Setup is expanded when the Info page opens, the page does not scroll to it, there is no extra button or other element in Setup, and a fresh start opens the passkey list (R8.5). On a phone without a Credential Manager only the blocking screen of R8.3 is shown, and system back leaves the app (R8.2, R8.4). Both are pinned by the JVM tests of R7.1 and described in device checks 82 and 83, which state whether they can be produced on the test phone.

## Assumptions

- A missing Credential Manager service does not change while the app runs: the platform starts it once at boot (design §14.5). Restarting the phone or an Android update may bring it, which is why the blocking screen says "at the moment".
- On Android 14 builds before QPR2 the status query throws whenever any credential provider, KeltKey included, is enabled (design §14.5), so those builds always show "Status unknown"; on Android 15+ it cannot fail for KeltKey's own component except with a dying system server, which restarts the app's process anyway (design §14.5). Neither case can probably be produced on the maintainer's Pixel 7.
- The Credential Manager hides a provider whose create query returns no create entry and no remote entry (verified against the platform source, design §14.1). If every provider is hidden, the calling site receives the platform's "no create options" error, which is the platform's behaviour, not KeltKey's.
- The provider service and `MainActivity` run in one process (the manifest declares no `android:process`), so the service sees a stored acceptance at once.
- The Welcome warning's paragraphs name the app with `%1$s`, so the debug build reads "KeltKey Dev"; the unchanged intro keeps its literal "KeltKey", as today.
- Turning KeltKey off while the Info page is shown is "any other status change" (R5.13): Setup expands where it is, without scrolling.
- On the QR-code registration path the phone's sheet may list KeltKey directly or only under "Save another way"; no device test has recorded which, so the computer section's step 3 covers both (design §8.2) and device check 78 records it.

## Out of scope

- Showing a time with the acceptance date.
- Any action on the blocking screen; any action to repeat the status query or any hint for an unknown status; a blocking screen for an unknown status; any change to the provider service for a missing Credential Manager.
- Revoking acceptance in the UI, or any reminder after acceptance.
- Blocking or changing sign-in.
- Any change to the registration logic, `insertReplacing`, the attestation policy or the setting's behaviour.
- Any upgrade path from an earlier build: KeltKey is not released, so nothing stored by an earlier build is read, migrated or cleaned up.
- Translations (only the `values` resource folder exists).
- A navigation library, animations for the collapsible sections, or persisting their state or the scroll position.
- Scrolling on any status change other than turning KeltKey on, or re-aligning Setup after a rotation.
- A clickable link to webauthn.io or any browser intent; a note about sites that call passkeys by other names.
