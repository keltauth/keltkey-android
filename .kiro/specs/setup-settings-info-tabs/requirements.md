# Requirements: setup step, Settings tab and Info tabs

Related: [design](design.md) · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [i18n rules](../../steering/keltkey-i18n.md) · [welcome gate and Info page design](../welcome-gate-info-page/design.md) ("G1g M*n*", "G1g T*n*") · [stored acceptance design](../store-accepted-condition-text/design.md) ("G1h M*n*") · [TOTP codes design](../totp-codes/design.md) ("G7 M*n*", "G7 T*n*")

## Summary

The Welcome page and the Info page were written for a passkey-only app. Since TOTP codes were added (G7), the Info page mixes passkey help, passkey settings and the backup warning, says nothing about codes, and the app opens on the Info page at *Setup* on every start while KeltKey is turned off as a passkey provider.

This change:

- adds a **setup step** after the Welcome page, which stays until KeltKey is turned on as a passkey provider;
- adds a **Settings tab** as the third item of the bottom navigation bar, holding the passkey provider setup, the attestation toggle and *Try StrongBox again*;
- turns the **Info page** into help only, with top tabs *Codes* and *Passkeys*, each ending with the backup warning and the *Show codes* / *Show passkeys* buttons;
- shows a **badge** on the Settings tab and a **dismissible card** on the Codes and Passkeys lists while KeltKey is turned off after the first setup;
- adjusts the Welcome page's intro and sync paragraph to cover codes.

Passkeys are the main use case; codes are secondary. There is no codes-only use. The maintainer's decisions are recorded in the [design's decision log](design.md#0-decision-log), which is the authority.

## Glossary

- **Provider status:** `ProviderState` as read by `MainActivity.readProviderState()` (G1g M11): `Enabled`, `Disabled`, `Unknown`, `NoCredentialManager`.
- **Setup done:** a stored flag in `app_settings`, set the first time the provider status is `Enabled` while a current acceptance exists. It is never cleared by the app.
- **Setup pending:** a current acceptance exists, setup is not done, and the provider status is `Disabled` or `Unknown`.
- **Turned off after setup:** the provider status is `Disabled` and setup is done.
- **Fresh start:** a start of `MainActivity` without saved instance state (G1g M16).
- **Main tabs:** the three items of the bottom navigation bar: *Codes*, *Passkeys*, *Settings*.

## Functional requirements

### R1 Setup step

1. WHILE setup is pending, THE app SHALL show the setup step instead of the Info page and the main tabs, whatever screen was requested.
2. THE setup step SHALL show the logo and app name, the heading *Setup*, a one-sentence intro, the provider status, the setup steps, *Open passkey settings*, the settings fallback hint after a failed attempt, the service-limit hint and the "not Preferred" hint (design §5).
3. THE setup step SHALL offer no way to skip it and no back arrow. System back SHALL leave the app, as on the Welcome page.
4. WHEN the provider status becomes `Enabled` while a current acceptance exists, THE app SHALL store *setup done* before anything else reads it.
5. WHEN setup stops being pending while the setup step is shown (typically on returning from Android's passkey settings), THE app SHALL show the Info page on its *Passkeys* tab without user action.
6. WHILE the provider status is `Unknown` and setup is not done, setup SHALL be pending. After the user has tapped *Open passkey settings* on the setup step and returned, THE setup step SHALL show a *Continue* button while the status is still `Unknown`; tapping it SHALL store *setup done*. After setup is done, an `Unknown` status SHALL NOT bring back the setup step.
7. WHILE setup is pending, a shared picture or a link SHALL be dropped as before acceptance (G7 M26), with an INFO log naming the reason.

### R2 Start and navigation

1. On a fresh start THE app SHALL show: the blocking screen without a Credential Manager; the Welcome page without a current acceptance; the setup step while setup is pending; otherwise the main tabs on *Codes*.
2. Continue on the Welcome page SHALL lead to the setup step while setup is pending, otherwise to the Info page on its *Passkeys* tab.
3. THE app SHALL never open the Info page or the Settings tab on its own after setup is done.
4. THE bottom navigation bar SHALL have three items in this order: *Codes*, *Passkeys*, *Settings*. It SHALL be shown on all three main tabs and on no other screen.
5. Every main tab SHALL have the same top app bar: the logo, the app name and the (i) button. The (i) button SHALL always open the Info page directly, never a menu.
6. (i) SHALL open the Info page on the *Codes* tab from *Codes* and on the *Passkeys* tab from *Passkeys* and from *Settings*.
7. The Info page's back arrow and system back SHALL return to the main tab it was opened from; after Continue or the setup step, to *Codes*.
8. A main tab's search text and trash expansion SHALL survive switching tabs, the Info page and a rotation, as before (G7 M13).

### R3 Info page

1. THE Info page SHALL have the top app bar "← Info" and below it two tabs, *Codes* then *Passkeys*, in the order of the navigation bar. Switching tabs SHALL NOT change the main tab back returns to.
2. THE *Codes* tab SHALL show, in this order: the logo, the app name and the codes intro; *Adding a code*; the collapsed red Warning section with the accepted statement and its date; *Show codes* and *Show passkeys*.
3. THE *Passkeys* tab SHALL show, in this order: the logo, the app name and the intro; *Creating a passkey*; the collapsed *Creating a passkey from a computer* section; the collapsed red Warning section with the accepted statement and its date; *Show codes* and *Show passkeys*.
4. Both Warning sections SHALL show the same content as today (G1g M19, G1h M7, M10): the Welcome page's four paragraphs, then the date line and the stored statement.
5. THE Info page SHALL contain no setting, no status, no Setup section and no Attestation section. It SHALL NOT scroll on its own.
6. *Show codes* and *Show passkeys* SHALL switch to that main tab, as today (G7 M36).
7. Each tab SHALL keep its own scroll position and section expansion while the page is shown and across a rotation.

### R4 Settings tab

1. THE Settings tab SHALL show, in this order, each under a plain heading:
   - *Passkey provider*: the provider status, then the same setup content as the setup step (R1.2) except the logo, the heading and the intro;
   - *Attestation*: `attestation_explanation`, `attestation_explanation_turn_off`, then the *Send attestation when a site asks for it* switch row;
   - *StrongBox*, only while at least one algorithm is stopped (G7 M9): one explanation paragraph, then one *Try StrongBox again for ‹algorithm›* button per stopped algorithm.
2. The attestation switch SHALL behave as today: the next registration reads the new value (G3a).
3. *Try StrongBox again* SHALL behave as the (i) menu item did (G7 M27): it only makes new entries try StrongBox again and resets that algorithm's counter; it touches no key. The button disappears once its algorithm is no longer stopped.
4. THE Settings tab SHALL show no "turned off" card.

### R5 "Turned off" badge and card

1. WHILE KeltKey is turned off after setup, THE *Settings* item of the navigation bar SHALL show a badge, on every main tab. TalkBack SHALL read the item as "Settings" followed by the status text "‹app name› is turned off".
2. WHILE KeltKey is turned off after setup and the card was not dismissed since the last fresh start, THE *Codes* and *Passkeys* tabs SHALL show a card above their list: the text of design §8, a *Show settings* button that switches to the Settings tab, and a close button.
3. Closing the card SHALL hide it on both tabs until the next fresh start. Nothing SHALL be stored. A rotation or a process restore SHALL keep it hidden.
4. WHILE the provider status is `Enabled` or `Unknown`, neither the badge nor the card SHALL be shown.

### R6 Welcome page

1. THE Welcome page's layout and its checkbox statement (`welcome_confirm`) SHALL stay unchanged.
2. Its intro (`onboarding_what`) SHALL keep the passkey text and add one sentence about TOTP codes; its fourth warning paragraph (`welcome_sync`) SHALL also name syncing for codes (design §8).

### R7 Texts and documentation

1. Every added, changed or removed string SHALL follow `keltkey-i18n.md`: the catalog `i18n/TRANSLATION_KEYS.md` and all 34 catalog folders change in the same change, and lint and `TranslationCatalogTest` pass.
2. THE README SHALL describe the setup step, the three tabs, the Settings tab, the Info tabs, the badge and the card, and list this spec's device checks as not run yet.
3. `ROADMAP.md` SHALL record this change as item **1i** after item 1h; earlier items stay as they are.

## Non-functional requirements

1. No database or schema change. *Setup done* lives in the `app_settings` SharedPreferences file and is read and written only through `AppSettings`.
2. JVM unit tests SHALL cover `startScreen`, `shownScreen`, `backTarget`, `infoTabFor` and the badge and card rules of design §3 for every combination of acceptance, provider status and *setup done* that the rules distinguish.
3. THE gate `./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug` SHALL pass.

## Acceptance criteria

1. After a fresh install with KeltKey turned off, the Welcome page, then the setup step with no way past it except turning KeltKey on; after turning it on in Android's settings and returning, the Info page on *Passkeys*.
2. After that, turning KeltKey off and restarting the app opens *Codes* with the card above the list and a badge on *Settings*; *Show settings* opens the Settings tab; closing the card hides it on *Codes* and *Passkeys* until the app is started fresh.
3. The Info page has the two tabs with the content of R3 and none of the items R3.5 excludes.
4. The Settings tab has the sections of R4; the attestation switch and *Try StrongBox again* work as before.
5. `grep -rn "InfoScroll\|infoScrollTarget\|bottomFill\|setupScrollOffset\|setupExpandedByDefault\|attestation_on\|attestation_off" app/src` finds nothing.
6. The device checks of [device-test.md](device-test.md) pass, except those recorded as not producible, and the gate passes.

## Out of scope

- A codes-only mode or any way to finish onboarding without turning KeltKey on.
- Telling apart who turned KeltKey off (the user in Android's settings or anything else).
- Where the system's settings gear next to KeltKey in *Additional services* opens: it starts `MainActivity` as before and follows R2.1.
- Changing `welcome_confirm`, the stored acceptance or its hash.
- Further settings (themes, language, lock options).
