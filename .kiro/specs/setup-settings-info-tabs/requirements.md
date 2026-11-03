# Requirements: setup step, Settings tab and Info tabs

Related: [design](design.md) · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [i18n rules](../../steering/keltkey-i18n.md) · [welcome gate and Info page design](../welcome-gate-info-page/design.md) ("G1g M*n*", "G1g T*n*") · [stored acceptance design](../store-accepted-condition-text/design.md) ("G1h M*n*") · [TOTP codes design](../totp-codes/design.md) ("G7 M*n*", "G7 T*n*")

## Summary

The Welcome page and the Info page were written for a passkey-only app. Since TOTP codes were added (G7), the Info page mixes passkey help, passkey settings and the backup warning, the app opens on the Info page at *Setup* on every start while KeltKey is turned off as a passkey provider, a phone without a screen lock gets no explanation why nothing works, and the debug build's name "KeltKey Dev" appears in running text where the product is meant.

This change:

- adds a **screen-lock gate** in front of everything else, and a **setup step** after the Welcome page that stays until KeltKey is turned on as a passkey provider;
- opens the **start view** (*Passkeys* by default, or *Codes*) after the gates, never the Info page or the Settings tab;
- adds a **Settings tab** as the third item of the bottom navigation bar (*Passkeys*, *Codes*, *Settings*), with one look for every section: the passkey provider, attestation, and TOTP codes with an on/off switch, three *Use StrongBox for ‹algorithm›* switches and the start-view control;
- turns the **Info page** into help only, with top tabs *Passkeys* and *Codes* and symmetric intros;
- shows a **badge** on the Settings tab and a **dismissible card** on the Passkeys and Codes lists while KeltKey is turned off after the first setup;
- separates the **product name** "KeltKey" from the **app name** ("KeltKey Dev" in debug builds) in all texts;
- gives the splash screen a black background in the dark theme, and adds **flow graphs** of the screens to the README.

Passkeys are the main use case; codes are secondary. The maintainer's decisions are recorded in the [design's decision log](design.md#0-decision-log), which is the authority.

## Glossary

- **Provider status:** `ProviderState` as read by `MainActivity.readProviderState()` (G1g M11): `Enabled`, `Disabled`, `Unknown`, `NoCredentialManager`.
- **Screen lock set:** `KeyguardManager.isDeviceSecure()` is true.
- **Setup done:** a stored flag in `app_settings`, set the first time the provider status is `Enabled` while a current acceptance exists. It is never cleared by the app.
- **Setup pending:** a current acceptance exists, setup is not done, and the provider status is `Disabled` or `Unknown`.
- **Gates:** in this order, the screen-lock gate, the blocking screen without a Credential Manager, the Welcome page and the setup step (design M2).
- **Turned off after setup:** the provider status is `Disabled` and setup is done.
- **TOTP codes on / off:** the Settings switch *Enable TOTP codes in KeltKey*.
- **Start view:** *Passkeys* or *Codes* as chosen on the Settings tab; *Passkeys* while TOTP codes are off.
- **Fresh start:** a start of `MainActivity` without saved instance state.
- **Main tabs:** the items of the bottom navigation bar: *Passkeys*, *Codes* (while TOTP codes are on), *Settings*.
- **Product name / app name:** `product_name` is "KeltKey" in every build; `app_name` is "KeltKey" in release builds and "KeltKey Dev" in debug builds.

## Functional requirements

### R1 Gates and start

1. THE app SHALL show the first gate that applies, in this order, instead of every later gate and the main tabs: the screen-lock gate while no screen lock is set; the blocking screen without a Credential Manager; the Welcome page without a current acceptance; the setup step while setup is pending.
2. THE app SHALL check whether a screen lock is set on every start and every return to KeltKey.
3. THE screen-lock gate SHALL show the logo and app name, a heading, a text saying that KeltKey stores all keys in the phone's StrongBox or TEE and that they require a screen lock, and a button that opens Android's screen-lock settings (`DevicePolicyManager.ACTION_SET_NEW_PASSWORD`, else `Settings.ACTION_SECURITY_SETTINGS`).
4. WHILE the database holds any passkey or TOTP code entry, trashed ones included, THE screen-lock gate SHALL also show a red note that Android has destroyed all KeltKey keys, so existing passkeys and codes no longer work.
5. WHEN the user returns with a screen lock set, THE app SHALL continue with the next gate or the start view; without one, the gate SHALL stay.
6. Once all gates are passed, THE app SHALL show the start view: on a fresh start, after Welcome *Continue*, when the setup step is finished, and after the screen-lock gate. It SHALL never open the Info page or the Settings tab on its own.
7. System back on every gate screen SHALL leave the app.
8. A shared picture or a link SHALL be dropped while a gate is shown, with an INFO log naming the gate.

### R2 Setup step

1. THE setup step SHALL show the logo and app name, the heading *Setup*, a one-sentence intro, the provider status, the setup steps, *Open passkey settings*, the settings fallback hint after a failed attempt, the service-limit hint and the "not Preferred" hint, all expanded.
2. THE setup step SHALL offer no way to skip it and no back arrow.
3. WHEN the provider status becomes `Enabled` while a current acceptance exists, THE app SHALL store *setup done* before anything else reads it.
4. WHILE the provider status is `Unknown` and setup is not done, setup SHALL be pending. Once the user has tapped *Open passkey settings* on the setup step, THE setup step SHALL show a *Continue* button while the status is still `Unknown`; tapping it SHALL store *setup done*. After setup is done, an `Unknown` status SHALL NOT bring back the setup step.

### R3 Navigation

1. THE bottom navigation bar SHALL have the items *Passkeys*, *Codes* and *Settings* in this order, *Codes* only while TOTP codes are on. It SHALL be shown on the main tabs and on no other screen.
2. Every main tab SHALL have the same top app bar: the logo, the app name and the (i) button. The (i) button SHALL always open the Info page directly.
3. (i) SHALL open the Info page on the *Codes* tab from *Codes* and on the *Passkeys* tab from *Passkeys* and from *Settings*.
4. The Info page's back arrow and system back SHALL return to the main tab it was opened from.
5. A main tab's search text and trash expansion SHALL survive switching tabs, the Info page and a rotation, as before (G7 M13).
6. WHILE TOTP codes are off, THE *Codes* tab SHALL never be shown.

### R4 Info page

1. THE Info page SHALL have the top app bar "← Info" and below it two tabs, *Passkeys* then *Codes*. Switching tabs SHALL NOT change the main tab back returns to. The *Codes* tab SHALL also be there while TOTP codes are off.
2. THE *Passkeys* tab SHALL show, in this order: the logo and app name, the passkeys intro; *Creating a passkey*; the collapsed *Creating a passkey from a computer* section; the collapsed red Warning section with the accepted statement and its date; *Show passkeys*, *Show codes*.
3. THE *Codes* tab SHALL show, in this order: the logo and app name, the codes intro; *Adding a code*; the collapsed red Warning section with the accepted statement and its date; *Show passkeys*, *Show codes*.
4. THE logo and the app name SHALL scroll with each tab's content.
5. THE two intros SHALL be the texts of design §8 (`info_passkeys_intro`, `info_codes_intro`): symmetric, neither saying "also", the passkeys intro not mentioning codes, the codes intro saying that codes work if they are turned on in Settings.
6. Both Warning sections SHALL show the same content as before (G1g M19, G1h M7, M10): the Welcome page's four paragraphs, then the date line and the stored statement.
7. THE Info page SHALL contain no setting, no status, no Setup section and no Attestation section, and SHALL NOT scroll on its own.
8. *Show passkeys* and *Show codes* SHALL switch to that main tab. WHILE TOTP codes are off, *Show codes* SHALL be hidden.
9. Each tab SHALL keep its own scroll position and section expansion while the page is shown and across a rotation.

### R5 Settings tab

1. THE Settings tab SHALL show three sections in this order, each as a heading, then a collapsed explanation that a tap expands, then the control: *Passkey provider*, *Attestation*, *TOTP codes*.
2. *Passkey provider:* the explanation SHALL hold the setup steps and both hints of R2.1. WHILE the provider status is `Enabled`, the control SHALL be a check-circle icon in the theme's primary colour with "KeltKey is turned on"; otherwise the status text and *Open passkey settings*, with the fallback hint after a failed attempt.
3. *Attestation:* the explanation SHALL hold `attestation_explanation` and `attestation_explanation_turn_off`; the control SHALL be the *Send attestation when a site asks for it* switch, which behaves as before: the next registration reads the new value (G3a).
4. *TOTP codes:* a very brief explanation; the *Enable TOTP codes in KeltKey* switch; then a collapsed subsection with an explanation of the StrongBox switches, the three switches *Use StrongBox for SHA-1*, *Use StrongBox for SHA-256*, *Use StrongBox for SHA-512*, and the start-view control, a segmented button *Passkeys | Codes*.
5. WHILE TOTP codes are off, the three StrongBox switches and the start-view control SHALL be shown disabled.
6. Every expansion SHALL survive a tab switch, the Info page and a rotation, and be collapsed after a fresh start.
7. THE Settings tab SHALL show no "turned off" card.

### R6 TOTP codes on and off

1. TOTP codes SHALL be on after installation; the choice SHALL be stored in `app_settings`.
2. WHILE TOTP codes are off: the *Codes* tab is not in the navigation bar; stored codes and their keys are not changed; a shared picture, an `otpauth://` link or an `otpauth-migration://` link is dropped with an INFO log; the Info page's *Show codes* is hidden.
3. Turning TOTP codes on again SHALL show the *Codes* tab with the stored codes unchanged.
4. THE start view SHALL default to *Passkeys*, be stored in `app_settings`, and be *Passkeys* while TOTP codes are off, whatever was chosen.

### R7 StrongBox switches

1. A switch that is on SHALL make new codes of its algorithm try StrongBox; off, they SHALL go into the TEE only. All three switches SHALL be on after installation; an algorithm stopped by an earlier version SHALL read as off.
2. The user SHALL be able to turn any switch on or off at any time. Turning it on SHALL change nothing else.
3. WHEN a StrongBox import of an algorithm fails, THE app SHALL turn that switch off at once.
4. WHEN *Code rejected, retry* on StrongBox keys of an algorithm happens three times in a row, counted as before (up on every such rejection, reset by *Code accepted* on a StrongBox key) and also reset by every change of the switch, THE app SHALL turn that switch off.
5. In both cases THE check screen SHALL tell the user in an inline panel, not in a dialog; the TEE key's code SHALL follow without a further question. The *Stop using StrongBox / Keep trying* dialog SHALL be gone.
6. No switch change SHALL touch an existing key.

### R8 "Turned off" badge and card

1. WHILE KeltKey is turned off after setup, THE *Settings* item of the navigation bar SHALL show a badge, on every main tab. TalkBack SHALL read the item as "Settings" followed by "KeltKey is turned off".
2. WHILE KeltKey is turned off after setup and the card was not dismissed since the last fresh start, THE *Passkeys* and *Codes* tabs SHALL show a card above their list: the text of design §8, a *Show settings* button that switches to the Settings tab, and a close button.
3. Closing the card SHALL hide it on both tabs until the next fresh start. Nothing SHALL be stored. A rotation or a process restore SHALL keep it hidden.
4. WHILE the provider status is `Enabled` or `Unknown`, neither the badge nor the card SHALL be shown.

### R9 Welcome page

1. THE Welcome page's layout and the text of its checkbox statement (`welcome_confirm`) SHALL stay unchanged.
2. Its intro (`onboarding_what`) SHALL keep the passkey text and add one sentence about TOTP codes; its fourth warning paragraph (`welcome_sync`) SHALL also name syncing for codes (design §8).

### R10 Product name and app name

1. A non-translatable `product_name` "KeltKey" SHALL be defined once; `app_name` SHALL be derived from it ("KeltKey" in release builds, `product_name` + " Dev" in debug builds) without writing "KeltKey" a second time.
2. `app_name` SHALL be used only for the launcher and service label, the small and the large logo heading, the texts that quote what Android shows (design §8.1) and KeltKey's entries in the system passkey sheet. Every other text SHALL show the product name "KeltKey": through a `product_name` placeholder, or as the literal "KeltKey" in texts that already write it.
3. Installing the new debug build over the previous debug build SHALL keep every passkey, code, key and setting: the applicationId, the database name, the SharedPreferences file names and the Keystore alias prefixes SHALL NOT change. The debug build SHALL ask for acceptance once more, because its condition text changes.

### R11 Splash screen

1. In the dark theme, THE splash screen SHALL have a black background; in the light theme it SHALL stay as it is.

### R12 Texts and documentation

1. Every added, changed or removed string SHALL follow `keltkey-i18n.md`: the catalog `i18n/TRANSLATION_KEYS.md` and all 34 catalog folders change in the same change, following each registry row's register, button verb form and quotation marks, and lint and `TranslationCatalogTest` pass.
2. THE README SHALL contain a section with Mermaid flow graphs of the screens: start and gates; the main navigation (tabs, (i), Info buttons, the "turned off" card, back); the add-code screens (camera, text, check, result, and the picture, share and link paths).
3. THE README SHALL describe the screen-lock gate, the setup step, the start view, the tabs, the Settings tab, the Info tabs, the badge and the card, and list this spec's device checks as not run yet, consistently with [device-test.md](device-test.md). Every "Since 1i" note under an earlier README check SHALL describe the final behaviour and cite the final check numbers (design §11).
4. `ROADMAP.md` SHALL record this change as item **1i** after item 1h; earlier items stay as they are.

## Non-functional requirements

1. No database schema change. New stored values live in the `app_settings` SharedPreferences file, read and written only through `AppSettings`; the StrongBox switches keep `TotpSettings`' existing keys.
2. JVM unit tests SHALL cover `gateScreen`, `startScreen`, `shownScreen`, `backTarget`, `isGate`, `startView`, `shownView`, `navigationViews`, `infoTabFor`, `setupContinueShown`, the badge and card rules, the StrongBox switch-off rule and the check screen's notice, for every combination of their inputs that the rules distinguish.
3. THE gate `./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug` SHALL pass.

## Acceptance criteria

1. On a phone without a screen lock, a fresh install shows only the screen-lock gate; after setting a lock and returning, the Welcome page follows.
2. After removing the screen lock with passkeys or codes stored, returning to KeltKey shows the gate with the keys-destroyed note.
3. After a fresh install with KeltKey turned off: Welcome, then the setup step with no way past it except turning KeltKey on; after turning it on and returning, the *Passkeys* tab.
4. A later fresh start opens the start view: *Passkeys* by default, *Codes* once chosen, *Passkeys* while TOTP codes are off.
5. The navigation bar reads *Passkeys*, *Codes*, *Settings*; with TOTP codes off it reads *Passkeys*, *Settings*, the Info page has no *Show codes*, and shared pictures and links are ignored.
6. The Info page has the tabs *Passkeys*, *Codes* with the content of R4 and the intros of design §8.
7. The Settings tab has the three sections of R5, each with a collapsed explanation; the StrongBox switches and the start-view control are disabled while TOTP codes are off.
8. Three *Code rejected, retry* on SHA-1 StrongBox keys turn *Use StrongBox for SHA-1* off with a panel on the check screen and no dialog; the next SHA-1 code goes into the TEE only; turning the switch on makes the next one try StrongBox again.
9. Turning KeltKey off after setup shows the badge and the card; closing the card hides it until a fresh start.
10. In the debug build, only the launcher label, the logo headings, the texts quoting Android and the system passkey sheet say "KeltKey Dev"; every other text says "KeltKey". Installing it over the previous debug build keeps all passkeys and codes.
11. In the dark theme the splash screen is black.
12. The README shows the three flow graphs.
13. The grep checks of [tasks.md](tasks.md) pass, the device checks of [device-test.md](device-test.md) pass except those recorded as not producible, and the gate passes.

## Out of scope

- A codes-only mode or any way to finish onboarding without turning KeltKey on.
- Gating the credential provider service and its activities on the screen lock: they keep their own `error_no_screen_lock` handling.
- Telling apart who turned KeltKey off or who removed the screen lock.
- Where the system's settings gear next to KeltKey in *Additional services* opens: it starts `MainActivity` as before and follows R1.
- Deleting codes or keys when TOTP codes are turned off; the 30-day purge of codes already in *Recently deleted* runs as before.
- Changing the text of `welcome_confirm`, the stored acceptance format or the hash function.
- Further settings (themes, language, lock options).
