# KeltKey — Design: welcome gate and Info page

Related: [requirements](requirements.md) · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [on-device passkeys](../on-device-passkeys/design.md) ("G1 §*n*", requirements "G1-R*n*") · [passkey-list polish](../passkey-list-polish/design.md) ("G1b §*n*", decisions "G1b-M*n*"/"G1b-D*n*", requirements "G1b-R*n*") · [passkey trash design](../passkey-trash/design.md) ("G1f-T*n*", decisions "G1f-M*n*") · [goal 2 design](../android-key-attestation/design.md) ("G2 §*n*") · [goal 3a design](../ctap2-attestation-state/design.md) ("G3a §*n*", requirements "G3a-R*n*")

**Citation style.** This spec's maintainer decisions are **M1–M23**, its technical decisions **T1–T26**. Decisions of earlier specs are always qualified.

## 0. Decision log (authority)

### 0.1 Maintainer decisions (settled)

| # | Decision | Overrules |
|---|---|---|
| M1 | **The setup screen is split into a Welcome page and an Info page.** The first start shows the Welcome page, not the setup content. | **G1-R10.1** (the first start shows the setup screen); **G1 §14**'s single onboarding screen ended by "Continue" |
| M2 | **Welcome content:** the unchanged intro (`onboarding_what`), then a red card "Warning: there is no backup" with the four paragraphs of §8.1 (loss like a physical key; the easier resets, naming a reset by the device administrator; no backup — use KeltKey only next to an independent physical security key; for synced passkeys use the phone's password manager). It supersedes `warning_destroy` and `warning_no_backup`. | **G1-R11.1** and **G1-R11.2** (the warning's list of causes, and "register a second authenticator for every account"); **G1 §14** warnings card |
| M3 | **"Device administrator" covers both cases**: a device wipe and a forced lock-screen reset by an administrator or work-profile policy. The in-app text "a reset by your device administrator" stays as in §8.1; the README's *How you can lose your passkeys* list names the two cases as separate items (§12). | **G1-R11.3** (the README's list of ways to lose passkeys) |
| M4 | **An unticked checkbox "I have another security key and do not rely on KeltKey alone" and a Continue button, disabled until ticked.** Continue stores the moment of acceptance in `AppSettings` and replaces the Welcome page by the Info page; the app counts as accepted exactly while that moment is stored. Acceptance cannot be revoked in the UI; Clear storage and reinstalling reset it. | **G1 §14** (`onboarding_done` in `ui_prefs`, set by Continue) |
| M5 | **No passkey is created before acceptance.** KeltKey is not offered as a create target while not accepted (T2); a registration that reaches the selection phase anyway is refused with a message pointing to KeltKey (T4). Sign-in is not gated (T5). | — |
| M6 | **Info top app bar "← Info"** with a back arrow, in the pattern of the passkey detail screen, for every entry (the list's (i) button and right after acceptance). The arrow and system back show the passkey list. | — |
| M7 | **Info page order:** intro → Creating a passkey → Creating a passkey from a computer → Setup → Attestation → Warning → *Show passkeys*. | **G1 §14** (the setup screen's order: intro, setup, creating a passkey, warnings card) |
| M8 | **"Creating a passkey" is always open, not collapsible, and plain:** no card, no tint, styled like the intro, with its heading. It says how to start in three short numbered steps (open a site that supports passkeys and sign in; add a passkey in the account's security settings; "Save another way" → the app), then names webauthn.io as a passkey demo site "for a first try", as **plain text** — no link, no browser intent. | **G1 §14** item 3 (the one-sentence "Creating a passkey" text) |
| M9 | **Section "Creating a passkey from a computer"**, collapsible, **collapsed by default**, directly below "Creating a passkey": on the computer's browser choose to use a phone or another device, scan the QR code with this phone, choose the app. Anything not verified is hedged (§8.2). | — |
| M10 | **Setup is collapsible**, its body the setup steps, the button and the hints; its header shows the provider status even when collapsed: "%1$s is turned on" (no "✓"), "Not turned on yet" or "Status unknown", all in the normal summary style. Collapsed by default while KeltKey is turned on, expanded while it is turned off or the status is unknown; the default is derived each time the page opens and on every status change, never persisted. | **G1 §14** (the Setup part always shown, its status line "KeltKey is turned on ✓") |
| M11 | **The provider status means the same on every Android version:** the query answers `true` → KeltKey is turned on; `false` → KeltKey is turned off; no Credential Manager service (`getSystemService` gives `null`) → KeltKey cannot be used at the moment (M12); the query throws → the status is **unknown** (M13). | **G1 §14** ("Any exception shows 'Status unknown'") for a missing Credential Manager service, which now gets the blocking screen (M12) |
| M12 | **Without a Credential Manager a blocking screen is shown instead of anything else**, even before the Welcome page: logo and app name as on the other pages and a red card "Credential Manager not available" saying that the phone does not provide Android's Credential Manager, which the app needs, so it cannot be used at the moment, and suggesting a restart, an Android update or asking the manufacturer (§8.1). No action but leaving the app. | — |
| M13 | **An unknown status:** a fresh start of an accepted user opens the passkey list, as while turned on; the Setup header reads plain "Status unknown", not error-coloured; Setup is expanded when the Info page opens, but the page does not scroll to it; there is no *Try again* or other action and no extra hint. The status is read again on every return and start. | — |
| M14 | **Whenever the Info page opens while KeltKey is turned off**, it scrolls once, after layout, so that the **top of the Setup section is at the top of the visible area** — right after Continue, on every opening by (i) and on a fresh start on the Info page. Scrolling happens once per opening: not again on recomposition or rotation, and never against the user's own scrolling. | — |
| M15 | **When KeltKey turns on while the Info page is shown** (typically on returning from Android's passkey settings), Setup collapses (M10) and the page **scrolls back to the top**, so "Creating a passkey" is visible. Any other status change keeps the position. | — |
| M16 | **The start screen on a fresh start of the activity:** not accepted → Welcome; accepted and KeltKey **turned off** → the Info page, scrolled to Setup (M14); accepted and turned on, or status unknown → the passkey list. It applies only when the activity starts without saved state, **not** when the user returns to the already open app. Back from the Info page shows the list. | **G1 §14** (a completed onboarding always opens the list) |
| M17 | **Attestation is collapsible and collapsed by default**; its header shows the state (On / Off) even when collapsed; inside, the switch row comes last, after `attestation_explanation` and `attestation_explanation_turn_off`. | **G3a §9** "UI" (heading, switch row and explanation always shown, switch row first); **G3a-R3.1** as far as the switch is only visible once the section is expanded |
| M18 | **New attestation explanation** (§8.1, two paragraphs). The QR / "the browser's request does not say" detail is dropped; linkability is hedged with "may be able to". | **G3a-R3.6** (the explanation must cover the no-preference / QR case and must not claim that the site receives the statement); the `attestation_explanation` wording of **G3a §9** |
| M19 | **The Info page's warning is a red collapsible section at the very bottom**, before *Show passkeys*: the same header as Setup and Attestation (chevron, heading semantics), **collapsed by default**, in the error container colours with a red border, header "Warning: there is no backup" / "Accepted". Expanded, it shows exactly the Welcome page's four paragraphs, from the same string resources; then the Welcome checkbox's label (`welcome_confirm`, with the app name) preceded by a Material check **icon** — not a "✓" character and not a checkbox — and announced as accepted; then, below it, "confirmed on {date}" in **italics**, indented like the statement's text, the day only, in the phone's time zone and formatted for its locale. The heading is not repeated in the body; there is no checkbox. | — |
| M20 | **A "Show passkeys" button at the bottom of the Info page replaces "Continue"** and shows the passkey list. It is always shown. | **G1 §14** Continue button |
| M21 | **New `explain_attested` and `explain_attested_via_client` texts** (§8.1): "attested to the site" and "attested to the browser … The browser may or may not have passed this on to the site." | **G1b-M16** and **G1b-R5.5** (neither attested sentence may claim what the site received; the direct variant only names "the registration KeltKey returned"); **G1b-R5.2** "one short sentence" for the via-client text, which now has two; the two strings of **G1b §13** |
| M22 | **`warning_replace` is deleted** ("Registering the same account again replaces the previous KeltKey passkey for it."), from `strings.xml`, the UI and the README. The registration code is unchanged. | **G1 task 11** (the warnings card's "Registering the same account again replaces the previous KeltKey passkey for it.") and its README repetition under **G1-R11.3** |
| M23 | **Every new or changed text is checked for typos, grammar, style and XML escaping**; the final wording is the one in §8.1. README, ROADMAP and the device checks describe the final state only; KeltKey is not released, so nothing about upgrading from an earlier build is described or checked. | — |

### 0.2 Consequences recorded explicitly

- **No in-sheet hint before acceptance.** KeltKey simply does not appear under "Save another way" (M5). The user learns why only by opening KeltKey. If no provider offers an entry, the site gets the platform's "no create options" error.
- **Turning KeltKey on in the system settings does not bypass the gate.** The provider can be enabled before acceptance (the system settings and the settings gear are outside the app's control); it then answers create queries with no entry.
- **The Welcome warning names a reset by the device administrator** as destroying all passkeys; it covers both a device wipe and a forced lock-screen reset (M3). ROADMAP 1c records that this case is untested on a device; the warning states the conservative outcome.
- **A failed write of the acceptance** (`commit()` false) still updates SharedPreferences' in-memory copy, so the running process treats the user as accepted and shows the moment it tried to store; the next process start shows the Welcome page again.
- **The acceptance date is the phone's wall-clock date at Continue.** A wrong clock at that moment gives a wrong date; the date is never changed afterwards. It is shown in the time zone and locale the phone has when the Info page is composed, so after travelling across the date line it can show the neighbouring day.
- **The start screen depends on the provider status only on a fresh start** (M16). Returning to the open app, or a rotation or process restore, keeps the shown screen; leaving the passkey list for Android's settings and returning without turning KeltKey on leaves the user on the list.
- **An unknown status starts like turned on, but Setup opens expanded** (M13). On Android 14 builds before QPR2 the status is unknown for as long as any provider is enabled (§14.5): an accepted user starts on the passkey list, and the Info page shows "Status unknown" with Setup expanded at its place, not scrolled to. Creating and signing in are not affected.
- **Without a Credential Manager the app is unusable by design** (M12): the blocking screen hides the Welcome page, the Info page and the passkey list, so passkeys cannot be viewed or deleted in the app on such a boot. The Credential Manager service is started only at boot (§14.5), so this cannot change while the app runs; a restart or an Android update may change it, which the screen suggests.
- **The Setup section's status line is in its header** (T10); it is not repeated in the body.
- **The intro keeps its literal "KeltKey"** (`onboarding_what` is unchanged, M2), while the Welcome warning uses the app name, so the debug build reads "KeltKey Dev" there — on the Welcome page and in the Info page's Warning section alike.
- **After acceptance the checkbox is never shown again** (M19): the Info page shows the acceptance as "Accepted" in the Warning header and as the checkmarked statement with its "confirmed on" date at the end of its body, and the Welcome page is unreachable while accepted (`shownScreen`).
- **webauthn.io is not tappable** (M8): Compose `Text` does not linkify, so the name is read and typed by the user; there is no intent code to fail.
- **Blank space below *Show passkeys* while Setup is held at the top** (T25): when the content below Setup's top is shorter than the visible area, the page adds bottom padding so Setup's top can reach the top at all. It lasts while Setup is expanded in an opening that scrolled to it (a collapse suspends it, a re-expansion restores it) and ends when KeltKey turns on or the scroll to Setup is abandoned; scrolling to the very end then shows empty space below the button.
- **A rotation does not re-align Setup** (M14): the scroll position is restored as a pixel value and clamped to the new layout, whose first pass has no bottom padding yet (T25), so after a rotation Setup's top may no longer sit exactly at the top. The page does not scroll again.
- **A status change that does not turn KeltKey on keeps the position** (M15), including turning it off while the page is shown: Setup expands in place.

### 0.3 Design decisions (technical, made here)

| # | Decision | Overrules | § |
|---|---|---|---|
| T1 | **The acceptance moment is `welcome_accepted_at`**, a `Long` of epoch milliseconds in the existing `app_settings` SharedPreferences file. `AppSettings.welcomeAcceptedAt: Long?` is the stored value if it is a `Long` greater than 0, else `null`; `welcomeAccepted: Boolean` is `welcomeAcceptedAt != null`; `acceptWelcome(): Long` keeps an already stored moment, otherwise stores `System.currentTimeMillis()` and returns the stored moment. There is no setter for "not accepted", so irreversibility is a property of the settings API. `app_settings`, not `ui_prefs`, because the provider service and `Authenticator` read it — the reason `send_attestation` lives there (G3a §9). | **G1 §14** (`ui_prefs` key `onboarding_done` decides the first screen; it is no longer read or written) | §4 |
| T2 | **The create gate lives in the provider's create query**: while not accepted it returns `BeginCreateCredentialResponse()` with no create entry, which the platform treats as an empty response and leaves out of the UI (evidence §14.1). The decision is the pure `createOffer(isPasskeyRequest, wellFormed, welcomeAccepted)`. | — | §5.1 |
| T3 | **The create query runs on the service's IO scope**, like the get query, because it reads SharedPreferences; the cancellation signal cancels it. | **G1f-T6**'s "`onBeginCreateCredentialRequest` stays IO-free" | §5.1 |
| T4 | **Defence in depth in `Authenticator`**: the first step of `generateRegistrationKey`, before the exclusion check and any key generation, refuses with `Reason.WelcomeNotAccepted` while not accepted. `ProviderErrors` maps it to `NotAllowedError`, the dialog `error_welcome_not_accepted` and an INFO log. Only a stale or forged selection-phase intent can reach it. | — | §5.2 |
| T5 | **Sign-in is not gated.** Acceptance concerns relying on KeltKey for new accounts; a passkey exists only after an acceptance, so a gate on the get query would add code without a case to act on. The get query, `GetPasskeyActivity` and the trash purge are unchanged. | — | §5.3 |
| T6 | **Navigation is the existing state-driven pattern** (G1b-D11): `MainActivity` keeps a `rememberSaveable` requested `AppScreen` (`NO_CREDENTIAL_MANAGER`, `WELCOME`, `INFO`, `LIST`); the pure functions `startScreen(accepted, provider)`, `shownScreen(requested, accepted, provider)` and `backTarget(shown)` in `ui/onboarding/InfoRules.kt` decide what is shown and where back goes. `shownScreen` enforces "only the blocking screen without a Credential Manager" and "nothing but Welcome while not accepted"; a restored `NO_CREDENTIAL_MANAGER` request on a phone that has one is replaced by `startScreen`. M16's "fresh start only" needs no flag: `startScreen` is the initial value of the `rememberSaveable` request, computed only without saved state. No navigation library. | — | §6 |
| T7 | **`MainActivity` reads acceptance and the provider status in `onCreate` and again in `onResume`** (`readProviderState()`), so the first composition already has both, a second activity instance picks up an acceptance made in the first, and a status that changed while the app was in the background is shown on return. | — | §6.2 |
| T8 | **`ProviderState` is `{ Enabled, Disabled, Unknown, NoCredentialManager }`**, the four outcomes of `readProviderState()` (M11): `getSystemService(CredentialManager::class.java)` is `null` → `NoCredentialManager` (ERROR log); the query returns `true` / `false` → `Enabled` / `Disabled`; it throws → `Unknown` (WARN log with the exception). | — | §6.1, §6.2 |
| T9 | **One collapsible `InfoSection` composable** for Setup, Creating a passkey from a computer, Attestation and the Warning, modelled on the Recently deleted header (`heading()`, `stateDescription`, "show" / "hide" click label, `KeyboardArrowUp` / `KeyboardArrowDown`). Parameters `modifier: Modifier = Modifier` (applied before `fillMaxWidth()`, so Setup can carry `onPlaced`) and `warning: Boolean = false` (error container colours and a 1 dp `colorScheme.error` border). Setup's expansion is a saved nullable user override together with the status it was made under; the override is dropped whenever the current status differs, so the page shows `setupExpandedByDefault(providerState)` each time it is opened and after every status change, also across an activity recreation, and keeps a manual toggle across rotation otherwise; the other three sections' expansions are each `rememberSaveable { false }`. | — | §7.2 |
| T10 | **Setup's status text is the header summary only**; the body is the steps, the button, the fallback text and the two hints, for every status. | — | §7.3 |
| T11 | **`OnboardingScreen.kt` is replaced** by `WelcomeScreen.kt`, `InfoScreen.kt`, `NoCredentialManagerScreen.kt`, `InfoParts.kt` (`AppHeader`, `AppIntro`, `WarningCard`, `WarningParagraphs`, `AcceptedStatement`, `InfoSection`) and the pure `InfoRules.kt`, all in package `ui.onboarding`. `ProviderState` moves to `InfoRules.kt`. | — | §7 |
| T12 | **`NoCredentialManagerScreen()`**: a `Scaffold` without top bar, `AppHeader()` (logo and app name) and the red `WarningCard` headed `no_credential_manager_heading` with `no_credential_manager` and `no_credential_manager_hint`. No button; system back leaves the app (`backTarget` is `null`). The intro is not shown: it describes a function the phone cannot offer. | — | §7.7 |
| T13 | **The Welcome warning is the red card `WarningCard(heading)`** headed "Warning: there is no backup"; the Info page's warning is the red variant of `InfoSection` with the same heading (M19). | — | §7.1, §7.2 |
| T14 | **One `WarningParagraphs()` composable** emits the four warning paragraphs; the Welcome page's `WarningCard` and the Info page's Warning section both call it, so the two texts cannot drift. | — | §7.2 |
| T15 | **`AcceptedStatement(confirmedOn: String)` is a merged `Column`**: a row of the 24 dp check icon (`contentDescription = warning_accepted`), a 12 dp spacer and `welcome_confirm`, and below it the italic `welcome_confirmed_on` line with `padding(start = 36.dp)`, so it starts where the statement's text starts. The `Column` carries `semantics(mergeDescendants = true) {}`, so TalkBack reads one element: "Accepted, I have another security key …, confirmed on …". | — | §7.2 |
| T16 | **The date is formatted by the pure `acceptanceDate(millis, zone, locale)`** in `InfoRules.kt` with `java.time`: `Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()` formatted by `DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)`. The Info page passes `ZoneId.systemDefault()` and the configuration's first locale. The italics are `FontStyle.Italic` on the `Text`, because `stringResource` drops `<i>` spans. | — | §6.1, §7.2 |
| T17 | **The Welcome checkbox is `rememberSaveable { false }`** inside the Welcome page: unticked whenever the page is newly composed, kept across rotation and while the activity is only in the background — including after system back, which on Android 12+ moves the root launcher activity's task to the back without finishing it — never persisted. | — | §7.1 |
| T18 | **"Creating a passkey" is a plain `Column`** (`fillMaxWidth()`, `spacedBy(8.dp)`) on the page background, holding the `titleLarge` heading with `heading()` semantics and the two texts, in the page's content colour like `AppIntro`'s text. | — | §7.3 |
| T19 | **The computer section's header summary is "Scan a QR code with this phone"** (`info_computer_summary`), since `InfoSection` always shows a summary and the summary tells a collapsed reader what the section is about. | — | §7.3 |
| T20 | **"Show passkeys" is always shown** on the Info page: no extra state. | — | §7.3 |
| T21 | **The list's (i) button is labelled "Info"** (`info_title`, shared with the Info top bar); `setup_and_warnings` is removed, and the `onOpenSetup` parameters of `CredentialsRoute` / `CredentialListScreen` are renamed `onOpenInfo`. | **G1 §14** (the list screen's "Setup & warnings" top-bar action) | §7.5 |
| T22 | **`PillExplanation` gains `takesAppName`**, true exactly for `ATTESTED` and `ATTESTED_VIA_CLIENT`; the detail screen formats their bodies with `R.string.app_name`. | — | §7.4 |
| T23 | **The scroll decision is the pure `infoScrollTarget(handled: ProviderState?, current: ProviderState): InfoScroll`** in `InfoRules.kt`, `InfoScroll { SETUP, TOP, NONE }`: `SETUP` for an opening (`handled == null`) while `Disabled`, `TOP` for a change to `Enabled`, `NONE` otherwise. `handled` is the provider status this opening last acted on. An **opening** is `InfoScreen` entering composition without saved state; a rotation or a process restore continues the same opening, because the decision state is `rememberSaveable` and is dropped only when the page leaves composition. | — | §6.1, §7.6 |
| T24 | **Setup's position is measured with `Modifier.onPlaced { positionInParent() }`** on the Setup `InfoSection` (the y offset of its top inside the scrolling `Column`, below the column's 20 dp padding, independent of the scroll value). The scroll target is `setupScrollOffset(topPaddingPx, setupY) = topPaddingPx + setupY`. The page's `ScrollState` is hoisted, and one `LaunchedEffect(pendingScroll)` waits with `snapshotFlow` until the layout can reach the target, then calls `animateScrollTo` once. `BringIntoViewRequester` is not used: it scrolls only as far as needed to make the section visible, not to align its top. | — | §7.6 |
| T25 | **A bottom fill lets Setup's top reach the top**: while the opening scrolled to Setup and Setup is expanded, the column's bottom padding grows by `bottomFill(viewport, setupY, lastBottom, bottomPaddingPx)`, so that the content from Setup's top to the end is at least one viewport high; otherwise `animateScrollTo` would be clamped to `maxValue` whenever the sections below Setup are short. The whole bottom padding, `padPx + fillPx`, is converted from px to dp in one step, so the padding modifier measures exactly that many px. | — | §7.6 |
| T26 | **The scroll to the top on turning on needs no scroll code in `MainActivity`**: `onResume` re-reads `providerState` (T7), a `mutableStateOf` the Info page receives; the page compares it with its saved `scrollHandledFor` during composition, as it does for the Setup override (T9), and a change to `Enabled` yields `TOP`. | — | §7.6 |

### 0.4 Open decisions

None.

## 1. Overview

**State.** `AppSettings` stores the acceptance moment `welcome_accepted_at` in the `app_settings` file it already owns and offers `welcomeAcceptedAt`, `welcomeAccepted` (a moment is stored) and `acceptWelcome()` (M4, T1).

**Gate.** The provider's create query withholds KeltKey's create entry while not accepted; `Authenticator` refuses a registration that arrives anyway. Sign-in is untouched.

**Navigation.** `MainActivity` keeps an `AppScreen`. Pure rules show the blocking screen whenever the Credential Manager is missing, the Welcome page whenever acceptance is missing, start accepted users on the Info page while KeltKey is turned off and on the passkey list while it is turned on or its status is unknown (fresh starts only, M16), and map system back: blocking screen and Welcome → leave the app, Info → list, list → the existing behaviour.

**UI.** The Welcome page shows the intro, the warning card, the checkbox and Continue. The Info page has a "← Info" top bar and, in this order (M7): the intro; the always open "Creating a passkey" text with three steps and webauthn.io for a first try, plain like the intro (M8); a collapsed "Creating a passkey from a computer" section; a collapsible Setup section whose header shows "… is turned on", "Not turned on yet" or "Status unknown" (M10); a collapsed Attestation section with the switch at its end; a red, collapsed Warning section with "Accepted" in its header and, inside, the Welcome page's four paragraphs, the checkmarked statement and the italic "confirmed on {date}" (M19); and "Show passkeys". Opened while KeltKey is turned off, the page scrolls once so Setup's top is at the top; when KeltKey turns on while it is shown, it scrolls back to the top (M14, M15). Without a Credential Manager, a blocking screen with the logo, the app name and an explanation replaces everything (M12).

**Texts.** New Welcome, Info, blocking-screen and attestation strings; reworded attested explanations and `status_enabled`; the strings of the old setup screen removed (§8.1).

## 2. Technology stack (locked)

Unchanged, with **no additions**: Kotlin 2.4.21, Jetpack Compose BOM `2026.09.00` (material3 1.4.0: `TopAppBar`, `Checkbox`, `Card`, `OutlinedCard`, `CardDefaults.outlinedCardColors` / `outlinedCardBorder`; foundation `BorderStroke`, `ScrollState` (`animateScrollTo`, `maxValue`, `viewportSize`); ui `Modifier.onPlaced`, `LayoutCoordinates.positionInParent`; runtime `snapshotFlow`; ui `FontStyle`, `LocalConfiguration`), `java.time` (`Instant`, `ZoneId`, `DateTimeFormatter`, `FormatStyle`; platform API since 26, JDK on the JVM), the platform `android.credentials.CredentialManager` (already used by `MainActivity`), `material-icons-core` (`AutoMirrored.Filled.ArrowBack`, `Filled.KeyboardArrowUp` / `KeyboardArrowDown`, `Filled.Check`), androidx.activity `BackHandler`, androidx.credentials 1.6.0 (`BeginCreateCredentialResponse`), SharedPreferences, kotlinx-coroutines, JUnit 4. No navigation library, no DataStore, no Robolectric, no Compose UI-test or instrumentation dependency. `gradle/libs.versions.toml`, `app/build.gradle.kts`, `versionCode`, the manifest and the database are untouched.

## 3. Files

Paths are under `app/src/main/java/net/keltsch/keltkey/` unless stated otherwise. The table is the feature's whole change against `main`.

| File | Change | § |
|---|---|---|
| `data/AppSettings.kt` | `welcomeAcceptedAt`, `welcomeAccepted`, `acceptWelcome()`, KDoc | 4 |
| `provider/CreateOffer.kt` | **new**, pure: `CreateOffer`, `createOffer` | 5.1 |
| `provider/KeltKeyCredentialProviderService.kt` | create query on the IO scope, gated by `createOffer` | 5.1 |
| `authenticator/AuthenticatorException.kt` | `Reason.WelcomeNotAccepted` | 5.2 |
| `authenticator/Authenticator.kt` | refusal at the start of `generateRegistrationKey` | 5.2 |
| `provider/ProviderErrors.kt` | mapping, message, log level for `WelcomeNotAccepted` | 5.2 |
| `ui/onboarding/InfoRules.kt` | **new**, pure: `ProviderState` (moved, four values), `AppScreen`, `startScreen`, `shownScreen`, `backTarget`, `setupExpandedByDefault`, `InfoScroll`, `infoScrollTarget`, `setupScrollOffset`, `bottomFill`, `acceptanceDate` | 6.1 |
| `ui/MainActivity.kt` | `AppScreen` navigation, acceptance moment, `readProviderState()` with its four outcomes; `prefs` and `KEY_ONBOARDING_DONE` removed; class KDoc | 6.2 |
| `ui/onboarding/NoCredentialManagerScreen.kt` | **new**: `NoCredentialManagerScreen` | 7.7 |
| `ui/onboarding/OnboardingScreen.kt` | **deleted** | 7 |
| `ui/onboarding/WelcomeScreen.kt` | **new**: `WelcomeScreen` | 7.1 |
| `ui/onboarding/InfoScreen.kt` | **new** | 7.3, 7.6 |
| `ui/onboarding/InfoParts.kt` | **new**: `AppHeader`, `AppIntro`, `WarningCard`, `WarningParagraphs`, `AcceptedStatement`, `InfoSection` | 7.2 |
| `ui/credentials/PillExplanation.kt` | `takesAppName` | 7.4 |
| `ui/credentials/CredentialDetailScreen.kt` | explanation body formatted with the app name | 7.4 |
| `ui/credentials/CredentialsRoute.kt`, `ui/credentials/CredentialListScreen.kt` | `onOpenSetup` → `onOpenInfo`; (i) label `info_title` | 7.5 |
| `res/values/strings.xml` | §8.1 | 8 |
| `app/src/test/…/ui/onboarding/InfoRulesTest.kt`, `app/src/test/…/provider/CreateOfferTest.kt` | **new** | 11 |
| `app/src/test/…/ui/credentials/PillExplanationTest.kt` | `takesAppName` cases | 11 |
| `README.md`, `ROADMAP.md` | §12 | 12 |

**Not changed:** `CreatePasskeyActivity.kt` (its existing `fail` path shows the refusal), `GetPasskeyActivity.kt`, `ProviderStatusScreen.kt`, `BiometricAuth.kt`, `AppContainer.kt`, the data layer apart from `AppSettings`, `AndroidManifest.xml`, `data_extraction_rules.xml`, `provider.xml`, every earlier spec folder.

## 4. Acceptance state (T1, M4)

```kotlin
    /**
     * When the user accepted the Welcome page, in epoch milliseconds, or null if not accepted
     * (welcome-gate-info-page M4, T1). Only a stored Long greater than 0 counts; a missing key,
     * a hand-edited non-Long and 0 or less count as not accepted, the safe side.
     */
    val welcomeAcceptedAt: Long?
        get() = try {
            prefs.getLong(KEY_WELCOME_ACCEPTED_AT, 0L).takeIf { it > 0L }
        } catch (e: ClassCastException) {
            Log.w(TAG, "AppSettings: welcome_accepted_at unreadable; treating as not accepted", e)
            null
        }

    /**
     * Whether the Welcome page was accepted: exactly when its moment is stored (M4). Read by
     * MainActivity, the provider's create query and Authenticator. There is no way to revoke it.
     */
    val welcomeAccepted: Boolean
        get() = welcomeAcceptedAt != null

    /**
     * Stores the acceptance for good (until Clear storage or reinstall) and returns its moment. An
     * already stored moment is kept, so the date never changes.
     */
    fun acceptWelcome(): Long {
        welcomeAcceptedAt?.let { return it }
        val now = System.currentTimeMillis()
        if (!prefs.edit().putLong(KEY_WELCOME_ACCEPTED_AT, now).commit()) {
            Log.w(TAG, "AppSettings: cannot save welcome_accepted_at")
        }
        return now
    }
    // companion: const val KEY_WELCOME_ACCEPTED_AT = "welcome_accepted_at"
```

The class KDoc reads "User settings and state that the provider and the registration path read (design §9). Its own SharedPreferences file, `app_settings`, because `Authenticator` reads it once per registration."; its backup paragraph keeps "and the welcome acceptance is reset". The explicit `edit()…commit()` follows the `sendAttestation` setter, which needs the boolean result. `commit()` runs on the main thread when Continue is pressed, as the `sendAttestation` setter already does; the file holds a boolean and a long. `getLong` throws `ClassCastException` for a value of any other type, including an `Int` written by hand. `welcome_accepted_at` is the only acceptance key: no other key is read, written or removed.

**Who reads it.** `MainActivity` reads `welcomeAcceptedAt` (§6.2); the service's create query (§5.1) and `Authenticator` (§5.2) read `welcomeAccepted` — all through `AppContainer.settings` in one process. The manifest declares no `android:process`, so SharedPreferences' in-memory copy is shared and an acceptance is visible to the next create query at once (R4.2). **Who writes it.** Only `MainActivity`'s Continue handler.

**Backup.** `data_extraction_rules.xml` excludes the whole `sharedpref` domain from cloud backup and device transfer, and `allowBackup="false"`; Clear storage and uninstall delete the file.

## 5. Creating and signing in

### 5.1 Create query (T2, T3)

`provider/CreateOffer.kt`:

```kotlin
/** What the create query answers (welcome-gate-info-page T2). Pure, JVM-tested. */
enum class CreateOffer { ENTRY, NOT_PASSKEY, MALFORMED, NOT_ACCEPTED }

fun createOffer(isPasskeyRequest: Boolean, wellFormed: Boolean, welcomeAccepted: Boolean): CreateOffer = when {
    !isPasskeyRequest -> CreateOffer.NOT_PASSKEY
    !wellFormed -> CreateOffer.MALFORMED
    !welcomeAccepted -> CreateOffer.NOT_ACCEPTED
    else -> CreateOffer.ENTRY
}
```

`onBeginCreateCredentialRequest`:

```kotlin
val job = scope.launch {
    try {
        val passkey = request as? BeginCreatePublicKeyCredentialRequest
        val wellFormed = passkey != null && runCatching { CreationOptions.peekRpId(passkey.requestJson) }.isSuccess
        val accepted = passkey != null && wellFormed && readWelcomeAccepted()
        when (createOffer(passkey != null, wellFormed, accepted)) {
            CreateOffer.NOT_PASSKEY -> Log.d(TAG, "Service: ignoring non-passkey create request")
            CreateOffer.MALFORMED -> Log.w(TAG, "Service: malformed create request; no entry")
            CreateOffer.NOT_ACCEPTED -> Log.i(TAG, "Service: welcome not accepted; no create entry")
            CreateOffer.ENTRY -> {
                callback.onResult(BeginCreateCredentialResponse(createEntries = listOf(createEntry())))
                return@launch
            }
        }
        callback.onResult(BeginCreateCredentialResponse())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Service: answering create request failed", e)
        callback.onError(CreateCredentialUnknownException("KeltKey could not answer the create request"))
    }
}
cancellationSignal.setOnCancelListener { job.cancel() }
```

`createEntry()` is the `CreateEntry.Builder(…)` chain of `main`, unchanged. `readWelcomeAccepted()` is `runCatching { appContainer.settings.welcomeAccepted }.getOrElse { Log.w(TAG, "Service: welcome state unreadable; no create entry", it); false }` — fail closed. The log texts for non-passkey and malformed requests are those of `main`. `CreateCredentialUnknownException` is imported from `androidx.credentials.exceptions`. The `peekRpId` call is only short-circuited for non-passkey requests, so a malformed passkey request still logs as before.

**Why this works (evidence §14.1).** The platform's `ProviderCreateSession` marks a provider whose response has no create entries and no remote entry as `Status.EMPTY_RESPONSE`, which is not a UI-invoking status, and prepares no UI data for it; `CreateRequestSession` shows the selector only for providers with entries and otherwise answers the caller with `TYPE_NO_CREATE_OPTIONS`. The Jetpack `BeginCreateCredentialResponse()` defaults to an empty `createEntries` list and no remote entry. KeltKey already relies on this for non-passkey and malformed requests. The QR-code path from a computer reaches the same create query through Google Play services' Credential Manager call on the phone, so it is gated the same way (device check 68).

### 5.2 Selection-phase refusal (T4)

`AuthenticatorException.Reason` gains `WelcomeNotAccepted` (after `CredentialNotFound`). In `Authenticator.generateRegistrationKey`, inside `withContext(Dispatchers.IO)`, before the exclusion check:

```kotlin
// A stale or forged create intent cannot create a passkey before acceptance (welcome-gate M5, T4).
if (!settings.welcomeAccepted) throw AuthenticatorException(Reason.WelcomeNotAccepted, "welcome not accepted")
```

`ProviderErrors`:
- `toCreateException`: `Reason.WelcomeNotAccepted -> CreatePublicKeyCredentialDomException(NotAllowedError())` (joins the `NoScreenLock, NotAllowed` branch);
- `toGetException`: no branch (falls into `else`; never raised on sign-in);
- `message`: `Reason.WelcomeNotAccepted -> R.string.error_welcome_not_accepted` (the `when` is exhaustive, so the compiler enforces the branch);
- `log`: joins the INFO group.

`CreatePasskeyActivity.register()` is unchanged: `prepareRegistration` throws, `fail(e)` logs, shows `ProviderStatus.Failed` with the message and finishes with `NotAllowedError` when the dialog is acknowledged. Caller verification (`callerVerifier.verify`) runs first, as for every registration; no key is generated, so there is nothing to clean up.

### 5.3 Sign-in (T5)

`onBeginGetCredentialRequest`, `GetPasskeyActivity` and `Authenticator`'s assertion path are not touched and do not read `welcomeAccepted`.

## 6. Navigation (T6–T8, T16, T23)

### 6.1 Pure rules — `ui/onboarding/InfoRules.kt`

**Contract per provider status.** "—" marks a combination that never reaches the rule (`shownScreen` never shows the Info page without a Credential Manager); the rule still answers it, to stay total.

| Provider status | `startScreen(false, s)` | `startScreen(true, s)` | `shownScreen(r, a, s)` | `backTarget` | `setupExpandedByDefault(s)` | `infoScrollTarget(null, s)` (opening) | `infoScrollTarget(h, s)`, `h ≠ s` (change while shown) |
|---|---|---|---|---|---|---|---|
| `Enabled` (turned on) | `WELCOME` | `LIST` | rule A | by screen | `false` | `NONE` | `TOP` |
| `Disabled` (turned off) | `WELCOME` | `INFO` | rule A | by screen | `true` | `SETUP` | `NONE` |
| `Unknown` (query threw) | `WELCOME` | `LIST` | rule A | by screen | `true` | `NONE` | `NONE` |
| `NoCredentialManager` | `NO_CREDENTIAL_MANAGER` | `NO_CREDENTIAL_MANAGER` | always `NO_CREDENTIAL_MANAGER` | — (`null` on the blocking screen) | — (`true`) | — (`NONE`) | — (`NONE`) |

*Rule A* (`shownScreen` with a Credential Manager): a requested `NO_CREDENTIAL_MANAGER` (restored from a boot without one) → `startScreen(a, s)`; otherwise not accepted → `WELCOME`; accepted and requested `WELCOME` → `INFO`; otherwise the requested screen. `backTarget`: `NO_CREDENTIAL_MANAGER` → `null`, `WELCOME` → `null`, `INFO` → `LIST`, `LIST` → `null`. `infoScrollTarget(s, s)` is `NONE` for every `s`.

```kotlin
/**
 * What the app knows about whether KeltKey is turned on (welcome-gate-info-page M11, T8): [Unknown]
 * if the query threw, [NoCredentialManager] if the phone has no Credential Manager service at all.
 */
enum class ProviderState { Enabled, Disabled, Unknown, NoCredentialManager }

/** The main activity's destinations (welcome-gate-info-page T6). */
enum class AppScreen { NO_CREDENTIAL_MANAGER, WELCOME, INFO, LIST }

/**
 * Where a fresh start of the activity opens (M16): the blocking screen without a Credential
 * Manager (M12), the Welcome page before acceptance, the Info page while KeltKey is turned off, and
 * the passkey list while it is turned on or its status is unknown (M13).
 */
fun startScreen(accepted: Boolean, provider: ProviderState): AppScreen = when {
    provider == ProviderState.NoCredentialManager -> AppScreen.NO_CREDENTIAL_MANAGER
    !accepted -> AppScreen.WELCOME
    provider == ProviderState.Disabled -> AppScreen.INFO
    else -> AppScreen.LIST
}

/**
 * What is shown for a requested screen (R2.2, T6). Without a Credential Manager only the blocking
 * screen; without acceptance only Welcome. A restored request for the blocking screen on a phone
 * that has a Credential Manager starts afresh.
 */
fun shownScreen(requested: AppScreen, accepted: Boolean, provider: ProviderState): AppScreen = when {
    provider == ProviderState.NoCredentialManager -> AppScreen.NO_CREDENTIAL_MANAGER
    requested == AppScreen.NO_CREDENTIAL_MANAGER -> startScreen(accepted, provider)
    !accepted -> AppScreen.WELCOME
    requested == AppScreen.WELCOME -> AppScreen.INFO      // accepted elsewhere: the page after Continue
    else -> requested
}

/** The target of system back, or null for the default (leave the app / the route's own handler). */
fun backTarget(shown: AppScreen): AppScreen? = when (shown) {
    AppScreen.NO_CREDENTIAL_MANAGER -> null
    AppScreen.WELCOME -> null
    AppScreen.INFO -> AppScreen.LIST
    AppScreen.LIST -> null
}

/** Setup is open unless KeltKey is known to be turned on (M10). */
fun setupExpandedByDefault(state: ProviderState): Boolean = state != ProviderState.Enabled

/** Where the Info page scrolls (welcome-gate-info-page M14, M15, T23). */
enum class InfoScroll { SETUP, TOP, NONE }

/**
 * The scroll for the provider status [current], given the status this opening of the Info page last
 * acted on ([handled], null if none yet): an opening scrolls to Setup exactly while KeltKey is turned
 * off (M14), not while the status is unknown (M13); turning KeltKey on while the page is shown
 * scrolls to the top (M15); anything else keeps the position.
 */
fun infoScrollTarget(handled: ProviderState?, current: ProviderState): InfoScroll = when {
    handled == null -> if (current == ProviderState.Disabled) InfoScroll.SETUP else InfoScroll.NONE
    handled == current -> InfoScroll.NONE
    current == ProviderState.Enabled -> InfoScroll.TOP
    else -> InfoScroll.NONE
}

/**
 * The scroll value that puts Setup's top at the top of the visible area (T24): [setupY] is Setup's
 * offset inside the scrolling column, below its [topPadding]; both in px.
 */
fun setupScrollOffset(topPadding: Int, setupY: Int): Int = topPadding + setupY

/**
 * The extra bottom padding, in px, that lets [setupScrollOffset] be reached (T25): the content from
 * Setup's top ([setupY]) to the end of the column (the last child's bottom [lastBottom] plus
 * [bottomPadding]) must be at least one [viewport] high. Zero when it already is.
 */
fun bottomFill(viewport: Int, setupY: Int, lastBottom: Int, bottomPadding: Int): Int =
    maxOf(0, viewport - (lastBottom + bottomPadding - setupY))

/**
 * The day of the acceptance moment [millis] in [zone], formatted for [locale] without a time
 * (welcome-gate-info-page M19, T16), e.g. "Oct 16, 2026" for Locale.US.
 */
fun acceptanceDate(millis: Long, zone: ZoneId, locale: Locale): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
        .format(Instant.ofEpochMilli(millis).atZone(zone).toLocalDate())
```

Imports: `java.time.Instant`, `java.time.ZoneId`, `java.time.format.DateTimeFormatter`, `java.time.format.FormatStyle`, `java.util.Locale` — no `android.*`.

**Naming.** The outcome of a throwing query is `ProviderState.Unknown`: it says what the app knows (M11, M13), matches the header text "Status unknown" and does not suggest a recoverable error.

`shownScreen` is the owner of "nothing but the blocking screen without a Credential Manager" and of "nothing but Welcome while not accepted": a saved `INFO` restored into a process whose storage was cleared, or any future caller that sets the requested screen, still yields `WELCOME`. `startScreen` is consulted only for the initial request (§6.2) and for a restored blocking-screen request; the blocking screen itself is never left by navigation, because nothing on it sets the request.

`startScreen` names `Disabled` for the Info page instead of "not `Enabled`", so an unknown status starts on the list (M13, M16); `infoScrollTarget` names `Disabled` for the opening scroll for the same reason (M13, M14). `setupExpandedByDefault` keeps "not `Enabled`", so Setup opens expanded for `Unknown` (M10).

### 6.2 `MainActivity`

State: `private var welcomeAcceptedAt by mutableStateOf<Long?>(null)`; `providerState` starts as `mutableStateOf(ProviderState.Disabled)`, overwritten in `onCreate` before the first composition; `settingsFallbackShown`, `sendAttestation`, `now`, the foreground loop and the trash dispatcher are those of `main`. The class KDoc reads "Launcher and provider settings activity: the Welcome gate, the Info page, the credential list, and the blocking screen for phones without a Credential Manager."

```kotlin
override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    val container = appContainer
    welcomeAcceptedAt = container.settings.welcomeAcceptedAt
    sendAttestation = container.settings.sendAttestation
    providerState = readProviderState()
    setContent {
        KeltKeyTheme {
            val acceptedAt = welcomeAcceptedAt
            // Computed only without saved state, i.e. on a fresh start (M16, T6); after a rotation or a
            // process restore the saved request wins, filtered through shownScreen.
            var requested by rememberSaveable { mutableStateOf(startScreen(acceptedAt != null, providerState)) }
            val screen = shownScreen(requested, acceptedAt != null, providerState)
            val back = backTarget(screen)
            BackHandler(enabled = back != null) { back?.let { requested = it } }
            when (screen) {
                AppScreen.NO_CREDENTIAL_MANAGER -> NoCredentialManagerScreen()
                AppScreen.WELCOME -> WelcomeScreen(onContinue = {
                    welcomeAcceptedAt = container.settings.acceptWelcome()
                    Log.i(TAG, "MainActivity: welcome accepted")
                    requested = AppScreen.INFO
                })
                AppScreen.INFO -> InfoScreen(
                    providerState = providerState,
                    settingsFallbackShown = settingsFallbackShown,
                    sendAttestation = sendAttestation,
                    // shownScreen shows INFO only while accepted, i.e. while a moment is stored (T6).
                    acceptedAtMillis = checkNotNull(acceptedAt) { "Info page shown without acceptance" },
                    onSendAttestationChange = { /* unchanged */ },
                    onOpenSettings = ::openProviderSettings,
                    onBack = { requested = AppScreen.LIST },
                    onShowPasskeys = { requested = AppScreen.LIST },
                )
                AppScreen.LIST -> { /* main's list branch, with onOpenInfo = { requested = AppScreen.INFO } */ }
            }
        }
    }
    // foreground loop unchanged
}

override fun onResume() {
    super.onResume()
    welcomeAcceptedAt = appContainer.settings.welcomeAcceptedAt
    providerState = readProviderState()             // never changes `requested` (M16)
}

private fun readProviderState(): ProviderState {
    // Returns null rather than throwing when the service is not registered (design §14.5).
    val cm = getSystemService(CredentialManager::class.java)
    if (cm == null) {
        Log.e(TAG, "MainActivity: this phone has no Credential Manager service")
        return ProviderState.NoCredentialManager
    }
    return try {
        val component = ComponentName(this, KeltKeyCredentialProviderService::class.java)
        if (cm.isEnabledCredentialProviderService(component)) ProviderState.Enabled else ProviderState.Disabled
    } catch (e: Exception) {
        Log.w(TAG, "MainActivity: provider status check failed", e)
        ProviderState.Unknown
    }
}
```

There is no other caller of `readProviderState()` than `onCreate` and `onResume`: no action re-reads the status (M13). The `ui.onboarding` imports are `AppScreen`, `InfoScreen`, `NoCredentialManagerScreen`, `ProviderState`, `WelcomeScreen`, `backTarget`, `shownScreen` and `startScreen`. `getSystemService` stays outside the `try`: for a registered service it returns `null` rather than throwing (§14.5). The `catch` catches `Exception`, because the query's documented failures are unchecked exceptions of several types (§14.5). `AppScreen` is an enum and therefore `Serializable`, which `rememberSaveable`'s default saver stores in the saved-state bundle.

**Back behaviour.** On the blocking screen and the Welcome page no handler is enabled, so system back takes the default path (R2.3, R8.4) without storing acceptance: from the launcher, Android 12+ moves the task to the back without finishing the activity (T17); opened from the system's settings gear, the activity finishes. Right after Continue the shown screen is `INFO`, whose back target is `LIST` — the same as the top bar's arrow (R2.6). On `LIST` this handler is disabled and `CredentialsRoute`'s own `BackHandler` (enabled while a detail screen is open) handles back as before; with no detail open, back leaves the app.

**Start destination (M16, T6).** `startScreen(accepted, providerState)` is the `rememberSaveable` initial value, so it is evaluated exactly when the activity starts without saved state: after a cold start, after the activity was finished (for example by system back from the settings gear's instance), and for a new instance from the settings gear (`provider.xml`'s `settingsActivity`). It is not evaluated when the user returns to the running activity (`onResume` only updates `providerState`) nor after a rotation or a process restore, where the saved request wins. So a user who leaves the list for Android's settings and returns without turning KeltKey on stays on the list.

**Provider status on return.** The `providerState` that `onResume` re-reads is the only input the Info page's scrolling needs from the activity (T26, §7.6); `MainActivity` has no scroll state and no scroll code.

## 7. UI

All new composables use `stringResource(R.string.app_name)` for `%1$s`, padding `20.dp` and `Arrangement.spacedBy(16.dp)` as the old setup screen did, and `@OptIn(ExperimentalMaterial3Api::class)` where a `TopAppBar` is used (as `CredentialDetailScreen`).

### 7.1 `WelcomeScreen.kt` (M2, M4, T13, T17)

```kotlin
@Composable fun WelcomeScreen(onContinue: () -> Unit)              // Scaffold without topBar
```

`WelcomeScreen` is the file's only composable. KDoc: "The Welcome page (welcome-gate-info-page M2, M4): the intro, the backup warning, the checkbox and Continue, enabled only while the box is ticked. The box is never persisted (T17)." It holds `var checked by rememberSaveable { mutableStateOf(false) }` and, inside `Scaffold { padding -> … }`, a `Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp))` with:

1. `AppIntro()` (§7.2): logo, app name, `onboarding_what`.
2. `WarningCard(stringResource(R.string.warning_heading)) { WarningParagraphs() }` (§7.2).
3. The checkbox row: `Row(Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Checkbox, onValueChange = { checked = it }).padding(vertical = 8.dp), verticalAlignment = CenterVertically) { Checkbox(checked, onCheckedChange = null); Spacer(Modifier.width(12.dp)); Text(welcome_confirm(app name), Modifier.weight(1f)) }`. The whole row is the control, so the `Checkbox` itself is not separately clickable (the pattern of the attestation switch row).
4. `Button(onClick = onContinue, enabled = checked, modifier = Modifier.fillMaxWidth()) { Text(continue_button) }`.

Formatted with `appName = stringResource(R.string.app_name)` here: `welcome_confirm`. `onboarding_what` takes no argument; the warning paragraphs format themselves (§7.2).

### 7.2 `InfoParts.kt` (T9, T13–T16)

- `AppHeader()`: `ColumnScope.AppHeader()`, the logo `Image` of the old setup screen (156 × 96 dp, `contentDescription = null`, with its comment) and the app name in `headlineMedium`, both centred. KDoc: "The logo and the app name at the top of the Welcome page, the Info page and the blocking screen (welcome-gate-info-page T11)."
- `AppIntro()`: `AppHeader()`, then `Text(onboarding_what)`.
- `WarningCard(heading: String, content: @Composable ColumnScope.() -> Unit)` (T13): a `Card` with `errorContainer` / `onErrorContainer` colours, a `Column(Modifier.padding(16.dp), spacedBy(8.dp))` starting with `heading` in `titleMedium`, then `content`. Used by the Welcome page (`warning_heading`) and the blocking screen (`no_credential_manager_heading`). KDoc: "A red card; [content] follows [heading]."
- `WarningParagraphs()` (T14): `val appName = stringResource(R.string.app_name)`, then `Text(welcome_lose_access)`, `Text(welcome_reset, appName)`, `Text(welcome_no_backup, appName)`, `Text(welcome_sync, appName)` in this order, emitting into the caller's `Column`. KDoc: "The four backup-warning paragraphs, shared by the Welcome page and the Info page's Warning section so the two cannot drift (welcome-gate-info-page M19, T14)."
- `AcceptedStatement(confirmedOn: String)` (T15), where `confirmedOn` is the formatted date of `acceptanceDate`:
  ```kotlin
  val appName = stringResource(R.string.app_name)
  Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Filled.Check, stringResource(R.string.warning_accepted), Modifier.size(CheckSize))
          Spacer(Modifier.width(CheckGap))
          Text(stringResource(R.string.welcome_confirm, appName), Modifier.weight(1f))
      }
      // Starts where the statement's text starts, after the icon and the gap (M19).
      Text(
          stringResource(R.string.welcome_confirmed_on, confirmedOn),
          Modifier.padding(start = CheckSize + CheckGap),
          fontStyle = FontStyle.Italic,
      )
  }
  // file level: private val CheckSize = 24.dp; private val CheckGap = 12.dp
  ```
  The icon takes the card's content colour (`onErrorContainer` in the Warning section); its size is stated explicitly (24 dp, the `Icon` default), so the indent stays equal to icon plus gap. The line has the body text style and no extra spacing above it. TalkBack reads the merged `Column`'s children in order: the icon's description, the statement and the date line (device check 76 confirms that no "image" is spoken; if it is, the `Column` uses `Modifier.clearAndSetSemantics { contentDescription = "$accepted, $statement, $confirmed" }` with the icon's `contentDescription = null`). KDoc: "The confirmed Welcome statement, checkmarked, and the date it was confirmed on, at the end of the Info page's Warning section (welcome-gate-info-page M19, T15); read as "Accepted, …, confirmed on …"."
- `InfoSection(title: String, summary: String, expanded: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier, warning: Boolean = false, content: @Composable ColumnScope.() -> Unit)` (T9): an `OutlinedCard(modifier.fillMaxWidth(), colors = …, border = …)` — with `warning` the colours are `CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer)` and the border `BorderStroke(1.dp, MaterialTheme.colorScheme.error)`; without it `CardDefaults.outlinedCardColors()` and `CardDefaults.outlinedCardBorder()` — holding a header `Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = show/hide, onClick = onToggle).semantics(mergeDescendants = true) { heading(); stateDescription = expanded/collapsed }.padding(16.dp))` with a `Column(Modifier.weight(1f))` of `Text(title, style = titleLarge)` and `Text(summary, style = bodyMedium)` (no colour argument: the summary always takes the card's content colour), then `Icon(if (expanded) KeyboardArrowUp else KeyboardArrowDown, contentDescription = null)`; below it, only if `expanded`, `Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), spacedBy(12.dp), content)`. The click label and state words are the existing `section_show` / `section_hide` / `section_expanded` / `section_collapsed`. No animation. KDoc: "A collapsible section (welcome-gate-info-page T9); [warning] gives the red Warning variant. The header is one TalkBack heading with [title], [summary] and its expansion state, toggled by "show" / "hide", as the Recently deleted header. No animation." There is no `androidx.compose.ui.graphics.Color` import in the file.

### 7.3 `InfoScreen.kt` (M6–M10, M13, M17, M19, M20, T10, T18–T20)

```kotlin
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InfoScreen(
    providerState: ProviderState,
    settingsFallbackShown: Boolean,
    sendAttestation: Boolean,
    acceptedAtMillis: Long,
    onSendAttestationChange: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit,
    onShowPasskeys: () -> Unit,
)
```

The page, top to bottom (M7):

| # | Element | Shape | Default |
|---|---|---|---|
| 1 | Intro (`AppIntro`) | — | always shown |
| 2 | Creating a passkey | plain `Column`, no card (M8, T18) | always expanded, not collapsible |
| 3 | Creating a passkey from a computer | `InfoSection` | collapsed (M9) |
| 4 | Setup | `InfoSection`, summary in the normal style for every status | collapsed while `Enabled`, expanded while `Disabled` / `Unknown` (M10); the page scrolls to it on opening only while `Disabled` (M14, §7.6) |
| 5 | Attestation | `InfoSection` | collapsed; switch row last (M17) |
| 6 | Warning: there is no backup | `InfoSection(warning = true)` | collapsed; body ends with `AcceptedStatement` (M19) |
| 7 | *Show passkeys* | `OutlinedButton` | always shown (M20) |

**State before the `Scaffold`.** `val appName = stringResource(R.string.app_name)`; the Setup expansion:

```kotlin
// A manual toggle counts only under the status it was made under (M10, T9): any other
// status, also one restored after a recreation, drops it and the default applies again.
var setupOverride by rememberSaveable { mutableStateOf<Boolean?>(null) }
var overrideFor by rememberSaveable { mutableStateOf(providerState) }
if (overrideFor != providerState) { overrideFor = providerState; setupOverride = null }
val setupExpanded = setupOverride ?: setupExpandedByDefault(providerState)
```

then the scroll state of §7.6.

`Scaffold(topBar = { TopAppBar(title = { Text(info_title) }, navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } }) })`, then the scrolling `Column(Modifier.fillMaxSize().padding(padding).verticalScroll(scrollState).padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = bottomPadding), verticalArrangement = Arrangement.spacedBy(16.dp))` (§7.6 defines `bottomPadding`; it is `20.dp` except while T25 applies), with:

1. `AppIntro()`.
2. Creating a passkey (M8, T18): `Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) { Text(onboarding_create_heading, Modifier.semantics { heading() }, style = titleLarge); Text(onboarding_create, appName); Text(onboarding_create_try) }`. The texts take the page's content colour, as `AppIntro`'s text does; there is no inner padding, so they align with the intro. `onboarding_create_try` is a plain `Text` with the comment `// plain text, not a link (M8)`.
3. Creating a passkey from a computer: `var computerExpanded by rememberSaveable { mutableStateOf(false) }`, then `InfoSection(stringResource(R.string.info_computer_heading), stringResource(R.string.info_computer_summary), computerExpanded, { computerExpanded = !computerExpanded }) { Text(stringResource(R.string.info_computer_steps, appName)) }`.
4. Setup: `InfoSection(onboarding_setup_heading, statusText, setupExpanded, { setupOverride = !setupExpanded }, modifier = Modifier.onPlaced { setupY = it.positionInParent().y.roundToInt() }) { Text(onboarding_setup_steps, appName); Button(onOpenSettings) { Text(open_passkey_settings) }; if (settingsFallbackShown) Text(settings_fallback); Text(onboarding_service_limit); Text(onboarding_not_preferred, appName) }`, where `statusText` is
   ```kotlin
   when (providerState) {
       ProviderState.Enabled -> stringResource(R.string.status_enabled, appName)
       ProviderState.Disabled -> stringResource(R.string.status_disabled)
       // NoCredentialManager never reaches the Info page (shownScreen, T6); grouped to keep the when total.
       ProviderState.Unknown, ProviderState.NoCredentialManager -> stringResource(R.string.status_unknown)
   }
   ```
5. Attestation: `var attestationExpanded by rememberSaveable { mutableStateOf(false) }`, then
   ```kotlin
   InfoSection(
       stringResource(R.string.attestation_heading),
       stringResource(if (sendAttestation) R.string.attestation_on else R.string.attestation_off),
       attestationExpanded,
       { attestationExpanded = !attestationExpanded },
   ) {
       Text(stringResource(R.string.attestation_explanation, appName))
       Text(stringResource(R.string.attestation_explanation_turn_off, appName))
       /* the toggleable Switch row of main with its comment, unchanged, last (M17) */
   }
   ```
6. Warning: `var warningExpanded by rememberSaveable { mutableStateOf(false) }`, then
   ```kotlin
   InfoSection(
       stringResource(R.string.warning_heading),
       stringResource(R.string.warning_accepted),
       warningExpanded,
       { warningExpanded = !warningExpanded },
       warning = true,
   ) {
       WarningParagraphs()
       AcceptedStatement(acceptanceDate(acceptedAtMillis, ZoneId.systemDefault(), LocalConfiguration.current.locales[0]))
   }
   ```
   The date is formatted in every composition, not remembered, so a changed locale or time zone shows on the next recomposition; the work is one `DateTimeFormatter` call.
7. `OutlinedButton(onClick = onShowPasskeys, modifier = Modifier.fillMaxWidth().onPlaced { lastBottom = (it.positionInParent().y + it.size.height).roundToInt() }) { Text(show_passkeys) }`. It stays the column's last child, so `lastBottom` is the bottom of the column's content.

Formatted with `appName` in this file: `onboarding_setup_steps`, `status_enabled`, `onboarding_not_preferred`, `onboarding_create`, `info_computer_steps`, `attestation_explanation`, `attestation_explanation_turn_off`. `WarningParagraphs` and `AcceptedStatement` format their own texts. All other texts of the page take no argument.

The class KDoc reads: "The Info page behind "← Info" (welcome-gate-info-page M6–M10, M13–M15, M17, M19, M20): the intro, the "Creating a passkey" steps, the collapsed "Creating a passkey from a computer" section, a collapsible Setup section with the provider status in its header, the collapsed Attestation section, the red collapsed Warning section with the confirmed statement and its date, and "Show passkeys". Opened while KeltKey is turned off, it scrolls Setup's top to the top once; turning KeltKey on scrolls it back to the top. Coexistence model: the password manager stays the Preferred service, KeltKey is an Additional service. Never links to the autofill service picker."

The Setup override is saved together with the status it was made under (`ProviderState` is an enum, so the default saver stores both). Whenever the current status differs from `overrideFor` — after turning KeltKey off in the system settings and returning (R5.5), or after an activity recreation that restored an override made under another status — the override is dropped in the same composition and the default applies. With an unchanged status, a manual toggle survives a rotation. Leaving the Info page (to the list) removes it from composition, so its saved values are dropped and the next opening derives the default again.

### 7.4 Attested explanations (M21, T22)

`PillExplanation` gains a constructor parameter `val takesAppName: Boolean = false`, set to `true` for `ATTESTED` and `ATTESTED_VIA_CLIENT`. The class KDoc's "one-sentence explanations" becomes "short explanations". In `CredentialDetailScreen`:

```kotlin
val body = when {
    state.takesCountdown -> stringResource(state.body, countdownWords!!)
    state.takesAppName -> stringResource(state.body, stringResource(R.string.app_name))
    else -> stringResource(state.body)
}
```

The guard for a countdown that disappeared stays as is.

### 7.5 List entry point (T21)

`CredentialListScreen`'s (i) `IconButton` keeps `Icons.Filled.Info` and takes `contentDescription = stringResource(R.string.info_title)`. The parameter `onOpenSetup` is renamed `onOpenInfo` in `CredentialListScreen` and `CredentialsRoute`.

### 7.6 Scrolling on opening and on turning on (M14, M15, T23–T26)

All in `InfoScreen`, before the `Scaffold`, after the Setup expansion of §7.3:

```kotlin
val scrollState = rememberScrollState()
// Once per opening (M14, M15, T23): the status this opening last acted on, and the scroll it decided.
var scrollHandledFor by rememberSaveable { mutableStateOf<ProviderState?>(null) }
var pendingScroll by rememberSaveable { mutableStateOf(InfoScroll.NONE) }
var keepSetupAtTop by rememberSaveable { mutableStateOf(false) }
if (scrollHandledFor != providerState) {
    val target = infoScrollTarget(scrollHandledFor, providerState)
    scrollHandledFor = providerState
    if (target != InfoScroll.NONE) {
        pendingScroll = target
        keepSetupAtTop = target == InfoScroll.SETUP
    }
}
// Layout values, re-measured after every layout; never saved (T24).
var setupY by remember { mutableIntStateOf(-1) }
var lastBottom by remember { mutableIntStateOf(-1) }
val density = LocalDensity.current
val padPx = with(density) { 20.dp.roundToPx() }
val setupExpandedNow by rememberUpdatedState(setupExpanded)
val fillPx =
    if (keepSetupAtTop && setupExpanded && setupY >= 0 && lastBottom >= 0 && scrollState.viewportSize > 0) {
        bottomFill(scrollState.viewportSize, setupY, lastBottom, padPx)
    } else 0
// The whole bottom padding in one px → dp conversion, so roundToPx() gives exactly padPx + fillPx (T25).
val bottomPadding = if (fillPx > 0) with(density) { (padPx + fillPx).toDp() } else 20.dp
LaunchedEffect(pendingScroll) {
    val target = pendingScroll
    if (target == InfoScroll.NONE) return@LaunchedEffect
    try {
        when (target) {
            InfoScroll.SETUP -> {
                // Wait for a layout that has placed Setup and can scroll that far (T24, T25); give up if the
                // user collapses Setup or scrolls first (R5.12).
                val offset = snapshotFlow {
                    val y = setupY
                    when {
                        !setupExpandedNow || scrollState.isScrollInProgress -> -1
                        y >= 0 && scrollState.viewportSize > 0 && scrollState.maxValue >= setupScrollOffset(padPx, y) ->
                            setupScrollOffset(padPx, y)
                        else -> null
                    }
                }.filterNotNull().first()
                if (offset >= 0) scrollState.animateScrollTo(offset) else keepSetupAtTop = false   // abandoned: no fill either
            }
            InfoScroll.TOP -> scrollState.animateScrollTo(0)
            InfoScroll.NONE -> Unit
        }
    } finally {
        if (pendingScroll == target) pendingScroll = InfoScroll.NONE   // a newer decision stays pending
    }
}
```

**What counts as an opening (T23).** `scrollHandledFor`, `pendingScroll` and `keepSetupAtTop` are `rememberSaveable`, like the Setup override and the page's `ScrollState`. They are created with `null` / `NONE` / `false` when `InfoScreen` enters composition without saved state: after Continue (`requested = INFO`), after (i) (`onOpenInfo`) and on a fresh start on the Info page. Leaving the page for the list removes `InfoScreen` from `MainActivity`'s `when`, which unregisters all of them, so the next opening starts from `null` again and the scroll position from 0.

- **First composition of an opening:** `scrollHandledFor == null`, so `infoScrollTarget` gives `SETUP` while `Disabled` and `NONE` while `Enabled` or `Unknown`; `scrollHandledFor` becomes the current status in the same composition, so the decision is made once.
- **Recomposition:** `scrollHandledFor == providerState`, nothing is decided again.
- **Rotation and process restore:** the three values and the scroll value are restored from the saved-state bundle; with an unchanged status nothing is decided and the page does not scroll. A `pendingScroll` that was saved before its animation finished (the activity was recreated mid-scroll) is restored and runs once more in the new activity, completing the same scroll. If the status changed while the activity was gone (`onCreate` reads it, T7), the change is handled as below.
- **User scrolling:** `animateScrollTo` runs at `MutatePriority.Default`; a drag scrolls at `UserInput` and interrupts it with a `CancellationException`, which ends the effect. During the wait for layout, a collapse of Setup or a scroll by the user ends the wait without scrolling and clears `keepSetupAtTop`, so no bottom fill appears in that opening either. The `finally` clears `pendingScroll` in each of these cases, so the page never scrolls again in this opening for the same decision.
- **A newer decision:** if a new decision replaces a pending one (for example `TOP` while a `SETUP` wait or animation is still active), the old effect is cancelled and leaves `pendingScroll` alone, so the new decision runs.

**Measuring Setup (T24).** The scrolling `Column` is `verticalScroll(scrollState).padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = bottomPadding)`: the padding is inside the scrolled content. `onPlaced` on Setup's `InfoSection` reports `positionInParent()`, its top relative to the `Column`'s inner coordinates — below the 20 dp top padding and independent of the scroll value, because `verticalScroll` offsets the whole content. A `ScrollState.value` of *v* shows the content from *v* px, so Setup's top is at the top of the viewport (directly below the top bar) exactly at `setupScrollOffset(padPx, setupY) = padPx + setupY`. `padPx` is `20.dp.roundToPx()`, the same rounding the padding modifier applies. `ScrollState.viewportSize` and `maxValue` are snapshot state set in the scroll container's measure, before its children are placed, so once `setupY >= 0` both describe the same layout. `maxValue` starts at `Int.MAX_VALUE` until the first measure, which is why the wait also requires `viewportSize > 0`.

**Reaching the top (T25).** `animateScrollTo` clamps to `maxValue`. When the content below Setup's top is shorter than the viewport (a tall phone, the sections below collapsed), Setup could not reach the top. `fillPx` adds exactly the missing height as bottom padding: with content height *H* = `padPx + lastBottom + padPx + fillPx`, `maxValue = H − viewport ≥ padPx + setupY` holds exactly when `fillPx ≥ viewport − (lastBottom + padPx − setupY)`, which is `bottomFill`. `bottomPadding` converts `padPx + fillPx` to dp in one step; `roundToPx` of an integer px value divided by the density returns that integer, so the measured bottom padding is exactly `padPx + fillPx`. Adding `fillPx.toDp()` to `20.dp` first would not be exact: at density 2.625, where 20 dp is the tie 52.5 px, the sum sometimes rounds 1 px short. The fill depends only on positions above it (`setupY`) and on the last child's bottom, not on itself, so applying it does not change its inputs and the layout settles after one extra pass. It applies while `keepSetupAtTop && setupExpanded`: from the opening's `SETUP` decision while Setup is expanded (a collapse, by a tap or because KeltKey turned on, suspends it; a re-expansion restores it), until a `TOP` decision or an abandoned wait clears `keepSetupAtTop`; expanding another section below Setup shrinks it, since `lastBottom` grows. When the content is long enough, `bottomFill` is 0 and the page looks as before. An opening with an unknown status never sets `keepSetupAtTop`, so it gets no fill.

**Scrolling to the top on turning on (T26).** `MainActivity.onResume` re-reads `providerState` into its `mutableStateOf` (§6.2), so on return from Android's passkey settings the Info page recomposes with the new status. In that composition the Setup override is dropped (§7.3) and the decision block sees `scrollHandledFor != providerState`: from `Disabled` or `Unknown` to `Enabled` gives `TOP`, sets `keepSetupAtTop = false` (the fill goes), and the effect animates to 0, where "Creating a passkey" is the first section. Any other change (`Disabled` ↔ `Unknown`, or turned off) gives `NONE`: the page keeps its position, and a Setup that expands because KeltKey was turned off expands in place.

**After Continue.** The Welcome page's `onContinue` sets `requested = INFO`; `InfoScreen` enters composition for the first time with the status read in `onCreate` / `onResume`, so the opening rule applies exactly as for (i).

**A fresh start on the Info page (M16).** When `startScreen` gives `INFO` (status `Disabled`), `InfoScreen` enters composition without saved state in the activity's first composition, so it is an opening like any other: Setup expanded and scrolled to its top. Back and the top bar's arrow show the list (`backTarget(INFO) == LIST`).

### 7.7 `NoCredentialManagerScreen.kt` (M12, T12)

```kotlin
/**
 * The blocking screen for a phone without Android's Credential Manager service (welcome-gate-info-page
 * M12, T12): shown instead of every other screen; nothing to do but leave the app.
 */
@Composable
fun NoCredentialManagerScreen()
```

`Scaffold` without `topBar`, then `Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp))` with `AppHeader()` and `WarningCard(stringResource(R.string.no_credential_manager_heading)) { Text(stringResource(R.string.no_credential_manager, appName)); Text(stringResource(R.string.no_credential_manager_hint)) }`. No button, no top bar, no `BackHandler` (`backTarget` is `null`, so back leaves the app).

## 8. Strings

### 8.1 Final `strings.xml` entries

The `<!-- Onboarding / setup -->` block of `main` is replaced by the block below (order as shown; unchanged entries are listed so the block is complete). `error_welcome_not_accepted` is added to the `<!-- Provider errors -->` block after `error_credential_not_found`. The two `explain_attested*` entries are replaced in place.

```xml
    <string name="error_welcome_not_accepted">Before you create a passkey, open KeltKey and confirm that you have another security key.</string>
```

```xml
    <!-- Welcome and Info pages (welcome-gate-info-page §8.1) -->
    <string name="onboarding_what">KeltKey turns this phone into a security key. Every passkey is created inside the phone\'s secure hardware (StrongBox or TEE) and can never be copied out — not even by KeltKey. Like a hardware security key, it is not synced and not backed up.</string>
    <string name="info_title">Info</string>
    <string name="warning_heading">Warning: there is no backup</string>
    <string name="welcome_lose_access">Like a physical security key: if it is reset or lost, you lose access to every passkey on it.</string>
    <string name="welcome_reset">%1$s is reset more easily than a physical key. Uninstalling %1$s, \"Clear storage\", a factory reset, a reset by your device administrator, or removing the screen lock permanently destroys all %1$s passkeys.</string>
    <string name="welcome_no_backup">There is no backup. Only use %1$s if you also have a physical security key that does not depend on it. %1$s adds convenience on this phone; it does not replace your primary key.</string>
    <string name="welcome_sync">If you want your passkeys synced, use your phone\'s password manager instead. %1$s deliberately never shares keys, aiming for the same level of security as a physical security key.</string>
    <string name="welcome_confirm">I have another security key and do not rely on %1$s alone</string>
    <string name="welcome_confirmed_on">confirmed on %1$s</string>
    <string name="continue_button">Continue</string>
    <string name="warning_accepted">Accepted</string>
    <string name="onboarding_setup_heading">Setup</string>
    <string name="onboarding_setup_steps">1. Keep your password manager as the Preferred service.\n2. Turn on %1$s under Additional services.</string>
    <string name="open_passkey_settings">Open passkey settings</string>
    <string name="settings_fallback">Open Settings › Passwords, passkeys &amp; accounts (Samsung: General management › Passwords, passkeys, and autofill).</string>
    <string name="status_enabled">%1$s is turned on</string>
    <string name="status_disabled">Not turned on yet</string>
    <string name="status_unknown">Status unknown</string>
    <string name="onboarding_service_limit">Android allows only a limited number of enabled services (usually 5, including the Preferred one). If you cannot turn KeltKey on, turn off a service you do not use.</string>
    <string name="onboarding_not_preferred">Don\'t make %1$s your Preferred service: it cannot fill passwords.</string>
    <string name="onboarding_create_heading">Creating a passkey</string>
    <string name="onboarding_create">1. In your browser, open a site that supports passkeys and sign in to your account.\n2. In the account\'s security settings, choose to add a passkey.\n3. Android suggests your Preferred service first. Tap \"Save another way\" → %1$s.</string>
    <string name="onboarding_create_try">For a first try, use the passkey demo site webauthn.io: enter any user name and tap \"Register\".</string>
    <string name="info_computer_heading">Creating a passkey from a computer</string>
    <string name="info_computer_summary">Scan a QR code with this phone</string>
    <string name="info_computer_steps">1. In the computer\'s browser, sign in to the site and choose to add a passkey. When the browser offers to use a phone or another device, pick it; it shows a QR code.\n2. Scan the QR code with this phone\'s camera. Both devices need Bluetooth turned on.\n3. On the phone, choose %1$s (if it is not listed, tap \"Save another way\" first) and confirm with your fingerprint, face or screen lock.</string>
    <string name="attestation_heading">Attestation</string>
    <string name="attestation_on">On</string>
    <string name="attestation_off">Off</string>
    <string name="attestation_toggle">Send attestation when a site asks for it</string>
    <string name="attestation_explanation">When on, %1$s proves to a site that your passkey is stored in your phone\'s secure hardware and cannot be copied out, just like a physical security key does. To do this, your phone signs the registration with its own certificate, as any security chip does. Sites that receive it may be able to tell that several passkeys were registered on the same phone.</string>
    <string name="attestation_explanation_turn_off">If you don\'t want that, turn attestation off before registering with a site. %1$s then no longer offers everything a security key does. If a site rejects the registration, turn attestation on and try again.</string>
    <string name="show_passkeys">Show passkeys</string>
    <string name="no_credential_manager_heading">Credential Manager not available</string>
    <string name="no_credential_manager">This phone does not provide Android\'s Credential Manager, which %1$s needs to work as a passkey provider, so %1$s cannot be used at the moment.</string>
    <string name="no_credential_manager_hint">You can try restarting the phone. If that does not help, check for an Android update or ask the phone\'s manufacturer whether it supports Credential Manager.</string>
```

```xml
    <string name="explain_attested">When this passkey was registered, %1$s attested to the site that its key is stored in this phone\'s secure hardware and cannot be copied out.</string>
    <string name="explain_attested_via_client">When this passkey was registered, %1$s attested to the browser that its key is stored in this phone\'s secure hardware and cannot be copied out. The browser may or may not have passed this on to the site.</string>
```

**Against `main`.** **Removed:** `warning_destroy`, `warning_no_backup`, `warning_replace` (M2, M22) and `setup_and_warnings` from the credential-list block (T21). **New:** `error_welcome_not_accepted`, `info_title`, `welcome_lose_access`, `welcome_reset`, `welcome_no_backup`, `welcome_sync`, `welcome_confirm`, `welcome_confirmed_on`, `warning_accepted`, `onboarding_create_try`, `info_computer_heading`, `info_computer_summary`, `info_computer_steps`, `attestation_on`, `attestation_off`, `attestation_explanation_turn_off`, `show_passkeys`, `no_credential_manager_heading`, `no_credential_manager`, `no_credential_manager_hint`. **Reworded:** `onboarding_create` (M8), `attestation_explanation` (M18), `explain_attested`, `explain_attested_via_client` (M21), `status_enabled` (without "✓", M10). Every other entry in the block, `status_unknown` included, is unchanged; `warning_heading` and `continue_button` only move within it. `warning_accepted` is the Warning section's header summary and the content description of the check icon in front of the statement; the statement itself is `welcome_confirm`.

**Escaping.** Apostrophes are `\'` (`phone\'s`, `account\'s`, `computer\'s`, `Android\'s`, `Don\'t`, `don\'t`), double quotes `\"` (`\"Clear storage\"`, `\"Save another way\"`, `\"Register\"`), line breaks `\n` as in `onboarding_setup_steps`, the ampersand `&amp;` in `settings_fallback`; `→`, `›` and `—` are literal UTF-8, as already in the file. No `✓` is left in `strings.xml`. No `<` or `%` other than `%1$s` occurs in the texts, so nothing else needs escaping.

**Wording.** The Welcome paragraphs and the checkbox name the app with `%1$s` throughout; `error_welcome_not_accepted` keeps the literal "KeltKey", like every sibling error string, and names the app, not the page, because that is what the user can act on from the system dialog. The numbered steps are in the imperative, one action each, "→" for the sheet path; "user name" in two words as on the README's webauthn.io steps; `info_computer_heading` is parallel to "Creating a passkey". Header summaries have no full stop: `info_computer_summary`, `warning_accepted` ("Accepted", like "On" / "Off"), `status_enabled` ("KeltKey Dev is turned on"), `status_disabled`, `status_unknown` ("Status unknown"). `welcome_confirmed_on` starts with a lower-case "confirmed", because it continues the statement above it, and has no full stop, like the statement; TalkBack reads "Accepted, I have another security key and do not rely on KeltKey Dev alone, confirmed on Oct 16, 2026" (the date in the phone's format). `no_credential_manager_heading` names the missing component in Android's own term, capitalised as in Android's documentation; `no_credential_manager` is one sentence that names what the phone lacks, what the app needs it for and the consequence, "at the moment" because a restart or an update may change it; `no_credential_manager_hint` names those two remedies and the manufacturer as the one who can tell, "Credential Manager" without an article as the name of the component.

**Linkability hedge (M18).** "may be able to tell" matches what the platform documents and G2 §9.2 records: with factory-provisioned attestation keys the chain identifies a batch of at least 100,000 devices; with Remote Key Provisioning (the default on phones that launched with Android 13 or later) the attestation key is unique to the phone until it rotates, every few days to weeks. Sources: [Key and ID attestation](https://source.android.com/docs/security/features/keystore/attestation), [Remote key provisioning](https://source.android.com/docs/core/ota/modular-system/remote-key-provisioning), and the README's privacy bullet, which keeps the detail.

### 8.2 The computer flow, checked against the README and earlier specs (M9)

The steps of `info_computer_steps` follow what the repository already documents for the QR-code (hybrid) path, and hedge the one point it does not:

- **Computer side** — "choose to use a phone or another device; it shows a QR code" is the README's *Signing in on a computer* step 1 ("When the browser offers a phone or another device, pick it; it shows a QR code"), applied to registration; G3a device check 24 registered the same way ("choose "use a phone", and scan the QR code with the phone").
- **Scanning and Bluetooth** — the README's step 2: "Scan the QR code with the phone's camera. Bluetooth must be on on both devices." Reworded to "Both devices need Bluetooth turned on." to avoid "on on".
- **The phone's sheet** — on this path the request reaches KeltKey's create query through Google Play services (`caller=com.google.android.gms`, G3a device checks 24–26; with attestation on, the passkey is tagged *android-key (handed to the browser)*), and this spec's gate applies to it as well (§5.1). How the phone's sheet presents the providers there — KeltKey listed directly or behind "Save another way" — is **not recorded** in any device test. The text therefore says "choose %1$s (if it is not listed, tap \"Save another way\" first)", which is correct either way; device check 78 records which one the Pixel 7 shows.
- **Confirmation** — "confirm with your fingerprint, face or screen lock" is the README's step 3 and the wording of *Trying it on webauthn.io*.

Attestation is not mentioned: the section explains how to start, and the attestation outcome on this path is the Attestation section's and the pill's subject.

## 9. Error handling, per operation

| Operation | Failure | Recoverable? | Caller receives | Logged |
|---|---|---|---|---|
| `AppSettings.welcomeAcceptedAt` | key missing, or a value 0 or less | yes (accept) | `null` (not accepted) | — |
| `AppSettings.welcomeAcceptedAt` | non-`Long` value (hand-edited) | yes (accept again) | `null` (not accepted) | WARN `AppSettings: welcome_accepted_at unreadable; treating as not accepted` |
| `AppSettings.acceptWelcome` | `commit()` returns false | yes | the moment it tried to store; the in-memory value holds it for this process, the Welcome page returns at the next start | WARN `AppSettings: cannot save welcome_accepted_at` |
| `MainActivity`, Info page shown | `welcomeAcceptedAt` is `null` (impossible: `shownScreen` shows `INFO` only while accepted) | no — programming error | `IllegalStateException` from `checkNotNull`, the activity crashes | `AndroidRuntime` (platform) |
| Create query: reading acceptance | any exception from the container or settings | yes, next request | empty response (no KeltKey entry) | WARN `Service: welcome state unreadable; no create entry` |
| Create query | not accepted | yes, after acceptance | empty response | INFO `Service: welcome not accepted; no create entry` |
| Create query | non-passkey / malformed request | n/a | empty response (as on `main`) | DEBUG / WARN (texts of `main`) |
| Create query | unexpected exception building the entry | yes, next request | `CreateCredentialUnknownException` via `callback.onError` | ERROR `Service: answering create request failed` with stack trace |
| Create query | cancelled by the platform | n/a | nothing (job cancelled) | — |
| Registration (selection phase) | not accepted | no, for this request | dialog `error_welcome_not_accepted`, then `NotAllowedError` | INFO via `ProviderErrors.log` |
| `readProviderState()` | `getSystemService(CredentialManager)` returns `null` (no Credential Manager service, §14.5) | no — fatal for the app on this boot; a restart or an Android update may help (the screen says so) | `ProviderState.NoCredentialManager`: the blocking screen replaces every screen (M12) | ERROR `MainActivity: this phone has no Credential Manager service`, at every read (the start and every return) |
| `readProviderState()` | `isEnabledCredentialProviderService` throws (any `Exception`; §14.5 lists the known ones) | not by the app: the next start or return reads again; on Android 14 before QPR2 it persists while any provider is enabled (§14.5); a dead system server restarts the app's process | `ProviderState.Unknown`: Setup's header "Status unknown" in the normal style, Setup expanded by default, no scroll on opening, a fresh start opens the list (M13) | WARN `MainActivity: provider status check failed` with the exception, at every failed read |
| Info page scroll (§7.6) | the user drags while `animateScrollTo` runs | yes, by design | the animation stops where the user takes over; `pendingScroll` is cleared, no second attempt | — |
| Info page scroll (§7.6) | Setup collapsed or the user scrolls before the layout allows the scroll | yes, by design | no scroll; `pendingScroll` is cleared | — |
| Info page scroll (§7.6) | a newer decision (`TOP`) replaces a pending `SETUP` | yes, by design | the old effect is cancelled without clearing `pendingScroll`; the new decision runs | — |
| Info page scroll (§7.6) | the page leaves composition (back, *Show passkeys*) before Setup is placed or while animating | n/a | the effect is cancelled; nothing scrolls | — |
| Info page scroll (§7.6) | the activity is recreated mid-scroll | yes | the saved `pendingScroll` runs once in the new activity | — |

## 10. Validation and invariants

**Inputs.** No new user-entered input: the checkbox is a boolean and Continue is enabled only while it is true. The only stored input is `welcome_accepted_at` (`Long` epoch milliseconds, optional; missing, any other type, or 0 or less → not accepted; no upper limit, a future moment from a wrong clock is shown as it is). The provider status is a platform answer, not validated beyond its four outcomes (T8). Create requests are validated exactly as on `main` (`peekRpId`, then `CreationOptions.parse` in the selection phase).

| Invariant | Owner | Why there |
|---|---|---|
| Acceptance is never revoked by the app, and its moment never changes | `AppSettings` API (`val`s + `acceptWelcome()`, which keeps a stored moment) | the only writer of the file |
| Acceptance exists exactly when its moment is stored; a missing, unreadable or non-positive moment counts as not accepted | `AppSettings.welcomeAcceptedAt` / `welcomeAccepted` (T1), and the service's `readWelcomeAccepted` | one definition behind every reader (activity, create query, `Authenticator`); fail closed at both reads |
| The Info page always shows the acceptance date | `shownScreen` (Info only while accepted) + the non-null `acceptedAtMillis` parameter (§6.2) | the type makes a missing date impossible past `checkNotNull` |
| Nothing but the blocking screen is shown without a Credential Manager | `shownScreen` (§6.1, T6) | the same tested rule that owns the Welcome gate, checked first |
| The start screen depends on the provider status only on a fresh start | `startScreen` as the `rememberSaveable` initial value (§6.2, T6) | Compose computes it only without saved state; `onResume` never writes `requested` |
| An unknown status starts like turned on and never scrolls to Setup, but opens Setup | `startScreen`, `infoScrollTarget` and `setupExpandedByDefault` (§6.1) | the three tested rules that decide those three things; no UI code tests the status for it |
| KeltKey is not offered as a create target before acceptance | the create query via `createOffer` (§5.1) | it builds the create entries; tested table |
| No key is generated before acceptance | `Authenticator.generateRegistrationKey` (§5.2) | the last step before key generation; owns the credential invariants (G1f-T8) |
| Nothing but the Welcome page is shown before acceptance | `shownScreen` (§6.1) | one tested rule between any requested screen and the composition |
| Sign-in does not depend on acceptance | absence of any read in the get path (§5.3) | structural |
| Setup is expanded unless KeltKey is known to be turned on, each time the page opens | `setupExpandedByDefault` + the status-tagged override in `InfoScreen` (§7.3) | tested rule; the override is dropped whenever the status differs from the one it was saved under |
| The Info page's warning text equals the Welcome page's | `WarningParagraphs` (§7.2, T14) | the one composable both pages call, over the same four string resources; structural, not testable without Compose UI tests |
| The accepted statement equals the checkbox label | `AcceptedStatement` reads `welcome_confirm` (§7.2, T15) | the same string resource; structural |
| The date line is the local day without a time | `acceptanceDate` (§6.1, T16) | tested rule; the composable passes zone and locale only |
| The Info page scrolls at most once per decision: to Setup on an opening while turned off, to the top when KeltKey turns on, never otherwise | `infoScrollTarget` (§6.1) + the saved `scrollHandledFor` / `pendingScroll` in `InfoScreen` (§7.6) | tested rule; the saved status makes a recomposition or rotation decide nothing, and `pendingScroll` is cleared after its one attempt |
| Setup's top can reach the viewport's top | `bottomFill` (§6.1) applied as bottom padding (§7.6) | tested arithmetic; the composition only feeds it measured px |

## 11. Testability

JVM unit tests, plain JUnit 4 in the style of `PillExplanationTest` and `CredentialListSectionsTest`:

- **`ui/onboarding/InfoRulesTest`**. Class KDoc: "The main activity's navigation rules, the Setup default, the Info page's scroll decision and the acceptance date (welcome-gate-info-page §6.1, T6, T16, T23). What this pins is the gate: without a Credential Manager nothing but the blocking screen is shown (M12), without acceptance nothing but the Welcome page, whatever screen was requested; a fresh start opens the Info page only while KeltKey is turned off (M16), the passkey list while it is turned on or its status is unknown (M13); Setup opens expanded unless KeltKey is known to be turned on (M10); where the Info page scrolls (M14, M15, T24, T25); and the acceptance date (M19)." "Present" below means every `ProviderState` except `NoCredentialManager`. Navigation, one test each:
  - `aNotAcceptedStartOpensTheWelcomePage`: `startScreen(false, p) == WELCOME` for every present `p`;
  - `anAcceptedStartWhileKeltKeyIsOnOpensThePasskeyList`: `startScreen(true, Enabled) == LIST`;
  - `anAcceptedStartWithAnUnknownStatusOpensThePasskeyList`: `startScreen(true, Unknown) == LIST`;
  - `anAcceptedStartWhileKeltKeyIsOffOpensTheInfoPage`: `startScreen(true, Disabled) == INFO`;
  - `withoutACredentialManagerTheStartIsTheBlockingScreen`: `startScreen(a, NoCredentialManager) == NO_CREDENTIAL_MANAGER` for `a` false and true;
  - `withoutAcceptanceEveryRequestedScreenShowsTheWelcomePage`: `shownScreen(s, false, p) == WELCOME` for every `AppScreen` `s` and every present `p`;
  - `withoutACredentialManagerEveryScreenShowsTheBlockingScreen`: `shownScreen(s, a, NoCredentialManager) == NO_CREDENTIAL_MANAGER` for every `s` and both `a`;
  - `aRestoredBlockingScreenWithACredentialManagerStartsAfresh`: `shownScreen(NO_CREDENTIAL_MANAGER, true, Enabled) == LIST`, `shownScreen(NO_CREDENTIAL_MANAGER, true, Unknown) == LIST`, `shownScreen(NO_CREDENTIAL_MANAGER, true, Disabled) == INFO`, `shownScreen(NO_CREDENTIAL_MANAGER, false, Enabled) == WELCOME`;
  - `aWelcomePageRequestedAfterAcceptanceShowsTheInfoPage`: `shownScreen(WELCOME, true, p) == INFO` for every present `p`;
  - `afterAcceptanceEveryOtherScreenIsShownAsRequested`: `shownScreen(s, true, p) == s` for `INFO` and `LIST` and every present `p`;
  - `backOnTheBlockingScreenLeavesTheApp`: `backTarget(NO_CREDENTIAL_MANAGER) == null`;
  - `backOnTheWelcomePageTakesTheDefaultPath`, `backOnTheInfoPageShowsThePasskeyList`, `backOnThePasskeyListIsLeftToTheRoute`: `WELCOME → null`, `INFO → LIST`, `LIST → null`;
  - `setupIsCollapsedByDefaultWhenKeltKeyIsTurnedOn` (`Enabled → false`), `setupIsExpandedByDefaultWhenKeltKeyIsTurnedOff` (`Disabled → true`), `setupIsExpandedByDefaultWhenTheStatusIsUnknown` (`Unknown → true`).

  Scrolling, one test each:
  - `anOpeningWhileKeltKeyIsOffScrollsToSetup`: `infoScrollTarget(null, Disabled) == SETUP`;
  - `anOpeningWhileKeltKeyIsOnDoesNotScroll`: `infoScrollTarget(null, Enabled) == NONE`;
  - `anOpeningWithAnUnknownStatusDoesNotScroll`: `infoScrollTarget(null, Unknown) == NONE`;
  - `anUnchangedStatusNeverScrolls`: `infoScrollTarget(s, s) == NONE` for every `ProviderState`;
  - `turningKeltKeyOnScrollsToTheTop`: `infoScrollTarget(Disabled, Enabled) == TOP` and `infoScrollTarget(Unknown, Enabled) == TOP`;
  - `aChangeBetweenOffAndUnknownKeepsThePosition`: `infoScrollTarget(Disabled, Unknown) == NONE` and `infoScrollTarget(Unknown, Disabled) == NONE`;
  - `turningKeltKeyOffKeepsThePosition`: `infoScrollTarget(Enabled, Disabled) == NONE` and `infoScrollTarget(Enabled, Unknown) == NONE`;
  - `theSetupOffsetIncludesTheTopPadding`: `setupScrollOffset(topPadding = 55, setupY = 900) == 955`;
  - `aShortRestGetsTheMissingHeightAsFill`: `bottomFill(viewport = 2000, setupY = 900, lastBottom = 2200, bottomPadding = 55) == 645` (2000 − (2200 + 55 − 900));
  - `aLongEnoughRestGetsNoFill`: `bottomFill(2000, 900, 3000, 55) == 0`, and `bottomFill(2000, 900, 2845, 55) == 0` (exactly one viewport).

  The acceptance date, one test each, with `val m = Instant.parse("2026-10-16T23:30:00Z").toEpochMilli()`:
  - `theAcceptanceDateIsTheDayInTheGivenZone`: `acceptanceDate(m, ZoneId.of("Europe/Berlin"), Locale.GERMANY)` equals `DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.GERMANY).format(LocalDate.of(2026, 10, 17))`, and `acceptanceDate(m, ZoneOffset.UTC, Locale.GERMANY)` equals the same formatter applied to `LocalDate.of(2026, 10, 16)` — the zone decides the day; the expected values are built with the formatter, so the test does not depend on the JDK's locale data;
  - `theAcceptanceDateFollowsTheLocaleAndHasNoTime`: `acceptanceDate(m, ZoneOffset.UTC, Locale.US) == "Oct 16, 2026"`.
- **`provider/CreateOfferTest`**: all eight combinations of the three booleans; `ENTRY` exactly for (true, true, true); `NOT_PASSKEY` whenever the request is not a passkey request; `NOT_ACCEPTED` exactly for (true, true, false); `MALFORMED` exactly for (true, false, *).
- **`ui/credentials/PillExplanationTest`** (extended): `takesAppName` is true exactly for `ATTESTED` and `ATTESTED_VIA_CLIENT`; no entry has both `takesAppName` and `takesCountdown`.

No unit test of the project tests behaviour carried over from an earlier build; none exists to remove.

Not JVM-testable here (no Robolectric, no Compose UI tests), and covered by device checks instead (§13): `AppSettings` against real SharedPreferences, `readProviderState()` against the platform, the platform's handling of the empty create response, the selection-phase refusal (structural; reachable only by a stale intent), `rememberSaveable` as the fresh-start boundary and `BackHandler`, the section order and default expansion states, the shared warning paragraphs, the accepted statement and its date line, the blocking screen, the measured offsets, the wait for layout and the animation of §7.6, and every visual. The `Unknown` and `NoCredentialManager` outcomes of `readProviderState()` probably cannot be produced on the Pixel 7 (§13, checks 82 and 83); their effect on the screens is pinned by the rules above (`startScreen`, `shownScreen`, `setupExpandedByDefault`, `infoScrollTarget`). The removal of strings is checked by `grep` and by the build (a dangling `R.string` reference does not compile); a string left behind without a reference is reported by lint as `UnusedResources`.

`InfoRulesTest` has 29 tests (17 navigation and Setup tests, 10 scrolling tests, 2 date tests); with it the suite is 31 test classes and 339 tests.

## 12. Documentation

The README and ROADMAP describe the final state only (M23). KeltKey is not released and has no upgrade path, so neither describes upgrading from an earlier build, and no maintainer check tests one.

- **Not in the final state (M23):** `README.md` — the paragraphs "**Upgrading from a build older than goal 1f:** …" and "**Upgrading from goal 1f to 1g** …", the "keeps its passkeys" wording of the `-r` sentence, the "without uninstalling (which would delete the passkeys)" wording of the dev-key bullet, the checks *Upgrade with existing passkeys* and *Confirming again without a date* of this feature, and the earlier features' checks 13, 19, 20, 37 and 52 in their upgrade parts (rewritten below); `ROADMAP.md` 1g — "existing installations are not assumed to have accepted" and "with existing passkeys"; `data/AppSettings.kt` — the key `welcome_accepted` (`KEY_OLD_WELCOME_ACCEPTED`) and its removal in `acceptWelcome()` (§4); `app/src/test` — nothing (no test covers carry-over, §11).

**README.md** (against `main`)
- *Backups*: replace the paragraph by: "Just like with hardware security keys: **if you want a backup, you need two.** Only use KeltKey if you also have a physical security key that does not depend on it, and register that key with every account you care about. KeltKey adds convenience on this phone; it does not replace your primary key. KeltKey asks you to confirm this on its welcome page before it offers to create any passkey."
- *Installing on a Pixel*: remove the paragraphs "**Upgrading from a build older than goal 1f:** …" and "**Upgrading from goal 1f to 1g** …". The install step with `adb install -r app-debug.apk` stays; its sentence "`-r` updates an existing install and keeps its passkeys, but only if the new APK is signed with the same key." becomes exactly "`-r` replaces an existing install; Android accepts it only if the APK is signed with the same key." — it describes the `adb` command, not an upgrade path.
- *Dev and release builds*, the second bullet: "To update test installs from different machines or CI without uninstalling (which would delete the passkeys), create one dev key" becomes exactly "So that builds from different machines and from CI can be installed over each other (`adb install -r` accepts only an APK signed with the same key), create one dev key"; the rest of the bullet and the `keytool` block stay.
- *Turning KeltKey on*, step 1 becomes: "Open KeltKey. Its welcome page explains that there is no backup; tick **I have another security key and do not rely on KeltKey alone** and tap **Continue**. Until you do, KeltKey is not offered for new passkeys. On the Info page that follows, tap **Open passkey settings** in the *Setup* section (or go to *Settings › Passwords, passkeys & accounts*; Samsung: *General management › Passwords, passkeys, and autofill*)."
- *Security model*: "on KeltKey's info page" → "in the *Attestation* section of KeltKey's Info page" (the setting bullet and the privacy bullet). In the passkey-list bullet, "explains, in one sentence, what the state it shows means" → "explains, in a sentence or two, what the state it shows means", and "…or was handed to the browser, which may pass it on or drop it." → "…or was handed to the browser, which may or may not have passed it on to the site." Directly after the *Send attestation when a site asks for it* setting bullet, insert the bullet: "The **Info** page (the (i) button of the passkey list) repeats the intro, then shows the *Creating a passkey* steps with webauthn.io for a first try, a collapsed *Creating a passkey from a computer* section, a *Setup* section that is collapsed while KeltKey is turned on, a collapsed *Attestation* section whose header shows whether the setting is on, and at the bottom the red *Warning: there is no backup* section: collapsed, with *Accepted* in its header and the welcome page's warning inside, ending in the statement you confirmed, with a checkmark and the date you confirmed it on. While KeltKey is turned off, KeltKey starts on this page instead of the passkey list (returning to the open app keeps the screen you left), and the page opens scrolled to *Setup*, expanded; once you have turned KeltKey on and return, it scrolls back to the top. If Android does not tell KeltKey whether it is turned on, the *Setup* header reads *Status unknown* and KeltKey starts on the passkey list. On a phone without Android's Credential Manager, KeltKey shows only a message that it cannot be used at the moment."
- *How you can lose your passkeys*: the list becomes exactly
  ```markdown
  - uninstall KeltKey,
  - use *Clear storage* on it,
  - factory-reset the phone,
  - have the phone wiped by your device administrator,
  - have your screen lock reset by a device administrator or work-profile policy, or
  - **remove the screen lock**.
  ```
  and the closing paragraph becomes "There is no backup. **Only use KeltKey if you also have a physical security key that does not depend on it.**" — the replacement sentence goes (M22). The trash bullet's "Registering the same account again replaces its passkey in the trash." stays: it describes G1f-M12, which this feature does not change.
- *Maintainer-verified checks*, earlier features. Checks that only tested passkeys or data carried over from an earlier build are withdrawn; checks that tested a fresh install after uninstalling an earlier build keep their fresh-install part. Numbers stay, because earlier specs cite them (for example G2 cites README check 19) and GitHub renders an ordered list by position, so a withdrawn check keeps its line:
  - Lines 13, 19, 20, 37 and 52 become exactly:
    ```markdown
    13. ✅ The KeltKey list shows each passkey's sign counter.
    19. *Withdrawn: it checked a passkey created by an earlier build, and KeltKey has no upgrade path.*
    20. ✅ A fresh install opens the list without a crash, and a new registration shows an "Attestation tag: …" line that matches its `tag=` and signs in. *Run 2026-10-12 on a Pixel 7.*
    37. ✅ A fresh install opens the list without a crash, and a new passkey shows the computed name.
    52. ✅ **Fresh install** — a fresh install opens its list without a crash, and a new registration works and signs in.
    ```
  - In the header paragraph, "checks 16–19 for goal 2 (details in the [goal 2 device test](.kiro/specs/android-key-attestation/device-test.md)); checks 20–27 for goal 3a" becomes exactly "checks 16–19 for goal 2 (details in the [goal 2 device test](.kiro/specs/android-key-attestation/device-test.md)), of which 19 is withdrawn; checks 20–27 for goal 3a" (the rest of the paragraph stays).
  - Check 10 (a CI-built APK installs over the previous one) stays: it verifies that every build is signed with the same key, not an upgrade of stored data.
  - Two earlier checks describe UI that this feature changes. They keep their text and result and gain an annotation, in the style of checks 29, 34 and 35:
    - Check 1 gets, appended after "The onboarding screen then shows a green checkmark.", exactly: ` *(Since 1g the gear opens the passkey list, the Info page or the Welcome page by the start rule, and the Setup header reads "KeltKey Dev is turned on" without a checkmark; see checks 71 and 73.)*`
    - Check 32 gets, appended after its closing *Partly verified: …* sentence, exactly: ` *(Since 1g the via-client explanation has two sentences and the direct one says "attested to the site"; see check 74.)*`
- *Maintainer-verified checks*, this feature. These are the texts written before the device test; the maintainer's run then sets each check's mark (✅, or ⬜ with the reason in place of *Not tested.*) and replaces the header sentence and the last paragraph of ROADMAP 1g with the result, as recorded in [device-test.md](device-test.md). Before the run, the header paragraph ends with "Checks 67–83 for the welcome gate and Info page (details in the [welcome gate device test](.kiro/specs/welcome-gate-info-page/device-test.md)) have not been run yet." and checks 67–83 are exactly these lines, mirroring `device-test.md` (same numbers and titles):
  ```markdown
  67. ⬜ **Fresh install and Clear storage** — after a fresh install, and again after *Clear storage*, KeltKey opens on the Welcome page without a top bar: logo, app name, the unchanged intro, the red card with its four paragraphs, an unticked checkbox and a disabled Continue; system back leaves the app without storing the acceptance, and after a force-stop the box is unticked again. *Not tested.*
  68. ⬜ **No create target before acceptance** — before acceptance KeltKey is not listed under *Save another way* on the phone nor on the phone's sheet for a QR-code registration from a computer, and each create request logs `Service: welcome not accepted; no create entry`. *Not tested.*
  69. ⬜ **Accepting** — the box and its label both toggle the checkbox, Continue is enabled exactly while it is ticked, and the tick survives a rotation; Continue opens the Info page with "← Info", whose back arrow and system back show the passkey list; the next start opens the list, and a registration offers KeltKey and succeeds without a restart. *Not tested.*
  70. ⬜ **Warning section and no way back** — at the bottom of the Info page, before *Show passkeys*, the red *Warning: there is no backup* section is collapsed with "Accepted" in its header; expanded, it shows the welcome page's four paragraphs without repeating the heading, then a checkmark and "I have another security key and do not rely on KeltKey Dev alone" with "confirmed on" and the date in italics below it, and no checkbox; no control withdraws the acceptance. *Not tested.*
  71. ⬜ **Setup section default** — Setup is collapsed with "KeltKey Dev is turned on" in its header while KeltKey is on and expanded with "Not turned on yet" while it is off, also after changing the status in the system settings with the Info page open; a tap toggles it and a manual toggle survives a rotation. *Not tested.*
  72. ⬜ **Creating a passkey and Attestation** — *Creating a passkey* is the first section, always open, in plain text like the intro with its heading, its three steps and webauthn.io for a first try as plain text; Attestation, directly below Setup, is collapsed with "On" or "Off" in its header, its switch comes after the two explanation paragraphs and updates the header at once, and the choice survives a force-stop. *Not tested.*
  73. ⬜ **Entry points** — (i) opens the Info page, *Show passkeys* shows the list, and the system's settings gear opens the list while accepted and turned on, the Info page while accepted and turned off, and the Welcome page while not accepted. *Not tested.*
  74. ⬜ **Texts** — every Welcome and Info text and both *Attested* pill explanations read as in design §8.1 with "KeltKey Dev" filled in, the Warning section's paragraphs are word for word the welcome page's, its checkmarked statement is the welcome checkbox's label and its date line reads "confirmed on" and a date, and the claim that registering the same account again replaces an earlier passkey appears nowhere in the app or the README. *Not tested.*
  75. ⬜ **Rotation** — every screen keeps its screen, the checkbox and the section expansion states across a rotation. *Not tested.*
  76. ⬜ **TalkBack** — the (i) button reads "Info", the checkbox row is one element with its state, a disabled Continue is announced as disabled, the Setup, *Creating a passkey from a computer*, Attestation and Warning headers are headings reading their summary and "collapsed" / "expanded", and the Warning section's checkmarked statement with its date is one element read as "Accepted, I have another security key …, confirmed on …". *Not tested.*
  77. ⬜ **Light and dark theme** — the red Welcome card and the red Warning section with its checkmark and date line, the plain *Creating a passkey* text, the outlined sections and the disabled Continue are readable and tone-correct in both themes. *Not tested.*
  78. ⬜ **Creating a passkey from a computer** — between *Creating a passkey* and Setup, the section is collapsed with "Scan a QR code with this phone" in its header; expanded, it shows three steps, and following them for a registration from a computer creates a KeltKey passkey; how the phone's sheet offers KeltKey (directly or under *Save another way*) is recorded. *Not tested.*
  79. ⬜ **Scrolling to Setup and back to the top** — opened while KeltKey is turned off, right after *Continue* and by (i), the Info page shows Setup expanded with its top directly below the top bar, once: neither a rotation nor scrolling by hand brings it back; returning from the system settings with KeltKey turned on collapses Setup and scrolls to the top, returning with it still off keeps the position, and opened while KeltKey is on the page starts at the top. *Not tested.*
  80. ⬜ **Start screen on a fresh start** — accepted, KeltKey starts on the Info page with Setup expanded at the top while KeltKey is turned off and on the passkey list while it is on; back from that Info page shows the list, and returning to the open app from the system settings without turning KeltKey on stays on the list. *Not tested.*
  81. ⬜ **Confirmation date** — the date line is italic, starts where the statement's text starts (not under the checkmark), shows the day of the confirmation without a time in the phone's date format, follows a change of the phone's language, and keeps the same date after a restart on a later day. *Not tested.*
  82. ⬜ **Unknown status** — if Android does not answer whether KeltKey is turned on, Setup's header reads "Status unknown" in the normal colour, Setup is expanded on the Info page without the page scrolling to it and shows no extra button or hint, and a fresh start opens the passkey list; probably not producible on the Pixel 7. *Not tested.*
  83. ⬜ **No Credential Manager** — on a phone without Android's Credential Manager, KeltKey shows only its logo, its name and a red message that it cannot be used at the moment, with a suggestion to restart the phone or check for an update, before any Welcome page, with no action but leaving the app; probably not producible on the Pixel 7. *Not tested.*
  ```

**ROADMAP.md**
- After 1f, in the style of 1e and 1f:
  ```markdown
     - ◩ **1g. Welcome gate and Info page** — the setup screen is split in two (no database or schema change):
       - a **Welcome** page is shown until the user ticks *I have another security key and do not rely on KeltKey alone* and taps *Continue*. Its warning names a reset by the device administrator and asks for an independent physical security key;
       - until then KeltKey is not offered for creating passkeys; signing in is unaffected;
       - an **Info** page behind "← Info" shows the *Creating a passkey* steps with webauthn.io for a first try, a collapsed *Creating a passkey from a computer* section, a *Setup* section collapsed while KeltKey is on (while it is off, KeltKey starts on this page and it opens scrolled to *Setup*), a collapsed *Attestation* section with its state in the header, and at the bottom the red, collapsed backup warning with "Accepted" in its header and the confirmed statement, checkmarked, with the date it was confirmed on;
       - if Android does not tell whether KeltKey is turned on, the *Setup* header reads "Status unknown"; a phone without Android's Credential Manager gets a blocking message instead of the app;
       - the attestation texts are plainer, and the claim that registering the same account again replaces the previous passkey is gone.

       Implemented in code; the Pixel 7 device checks **67–83 have not been run yet** (see the [device-test checklist](.kiro/specs/welcome-gate-info-page/device-test.md)).
  ```
  1d's and 1f's "no migration; earlier builds must be uninstalled" stay: they record those features' schema decisions, which is what "no upgrade path" rests on.
- 1c, the forced lock-screen reset bullet: replace "Untested, acknowledged nowhere in the app, and today it would be reported" by "Untested; since 1g the welcome warning names it as destroying all passkeys, but a passkey it breaks would still be reported"; the rest of the bullet stays.
- 1c, the "two text additions" bullet: append "(The forced reset is named in the welcome warning and in the README since 1g; the positive statement is still open.)"

## 13. Inputs for `device-test.md`

Checks **67–83**, on a Pixel 7 with the debug build, `adb logcat -s KeltKey AndroidRuntime` running, starting from a phone without KeltKey (check 67 installs it). Prerequisites: a computer with a browser for the QR checks, KeltKey turned on as an Additional service from check 68 on. Log lines: `Service: welcome not accepted; no create entry` (INFO), `MainActivity: welcome accepted` (INFO), `CreatePasskeyActivity: WelcomeNotAccepted: …` (only if the selection-phase refusal is ever reached), `MainActivity: provider status check failed` (WARN, check 82) and `MainActivity: this phone has no Credential Manager service` (ERROR, check 83), neither expected on the Pixel 7.

67 fresh install and Clear storage · 68 no create target before acceptance · 69 accepting · 70 Warning section and no way back · 71 Setup section default · 72 Creating a passkey and Attestation · 73 entry points · 74 texts · 75 rotation · 76 TalkBack · 77 light and dark theme · 78 creating a passkey from a computer · 79 scrolling to Setup and back to the top · 80 start screen on a fresh start · 81 confirmation date · 82 unknown status · 83 no Credential Manager. `device-test.md` holds the steps and expectations; its titles equal the README's.

Check 82 needs an Android 14 build older than QPR2 with at least one credential provider enabled (§14.5) and is **probably not producible on the Pixel 7**. Check 83 needs a boot without the Credential Manager service; the possible but **unverified** way is `adb shell device_config put credential enable_credential_manager false` and a reboot (§14.5).

Not defects (settled decisions): no hint in the system sheet before acceptance (M5); acceptance cannot be undone (M4); the intro reads "KeltKey" in the debug build (M2); Show passkeys is always shown (M20); blank space below *Show passkeys* while the page holds Setup at the top (T25); Setup not exactly at the top after a rotation (§0.2); returning to the open app does not switch to the Info page (M16); an unknown status starts on the list and does not scroll to Setup (M13); the blocking screen hides the passkey list (§0.2).

## 14. Verified by evidence

1. **Empty create response hides the provider.** AOSP `frameworks/base`, `services/credentials/java/com/android/server/credentials/ProviderCreateSession.java` (both `android14-release` and `main`): `onSetInitialRemoteResponse` calls `mProviderResponseDataHandler.isEmptyResponse(response)` — `(response.getCreateEntries() == null || response.getCreateEntries().isEmpty()) && response.getRemoteCreateEntry() == null` — and then `updateStatusAndInvokeCallback(Status.EMPTY_RESPONSE, …)`; `prepareUiData` returns UI data only when the response is non-empty. `ProviderSession.isUiInvokingStatus` is true only for `CREDENTIALS_RECEIVED`, `SAVE_ENTRIES_RECEIVED` and `NO_CREDENTIALS_FROM_AUTH_ENTRY`, so `RequestSession.isUiInvocationNeeded` ignores an empty provider, and `CreateRequestSession.onProviderStatusChanged` answers `CreateCredentialException.TYPE_NO_CREATE_OPTIONS` ("No create options available.") when no provider needs UI. Developer documentation of the same contract: [Integrate Credential Manager with your credential provider solution — handle queries for passkey creation](https://developer.android.com/identity/credential-manager/credential-provider-integration). Device check 68 confirms it on the Pixel 7, including the QR path.
2. **Linkability** (M18): §8.1, with G2 §9.2.
3. **Existing code relied on here:** `BeginCreateCredentialResponse()` with no arguments is already returned for non-passkey and malformed requests; `Icons.Filled.KeyboardArrowUp` / `KeyboardArrowDown` and the `heading` / `stateDescription` semantics are verified in G1f §13 (items 6, 2) and used by the Recently deleted header; `Icons.AutoMirrored.Filled.ArrowBack` and `TopAppBar` are used by `CredentialDetailScreen`; `CardDefaults.outlinedCardColors`, `CardDefaults.outlinedCardBorder` and the `OutlinedCard(colors, border)` parameters are public material3 API (`CardDefaults` in material3 1.4.0).
4. **APIs of §7.2 and §7.6 in the resolved artifacts** (checked with `unzip -l` / `javap` on the Gradle cache of this build): `material-icons-core` contains `androidx/compose/material/icons/filled/CheckKt.class` (`Icons.Filled.Check`); `ui` contains `androidx/compose/ui/layout/OnPlacedModifierKt` and `LayoutCoordinatesKt` (`Modifier.onPlaced`, `positionInParent`); foundation's `ScrollState` has `getMaxValue()`, `getViewportSize()`, `animateScrollTo(int, AnimationSpec, …)` and `scrollTo(int, …)`. Its `viewportSize` and `maxValue` are `MutableIntState`s (so `snapshotFlow` observes them), `maxValue` starts at `Int.MAX_VALUE` (2147483647), and `setMaxValue` lowers `value` to the new maximum when it exceeds it — the clamp that makes the bottom fill (T25) necessary and that a rotation applies to the restored position (§0.2). `ScrollState.isScrollInProgress` is public and backed by snapshot state, so the wait of §7.6 observes a user drag. `PaddingNode.measure` calls `roundToPx()` once per side on that side's total, which is why `bottomPadding` converts the whole `padPx + fillPx` and not `20.dp + fillPx.toDp()` (at density 2.625 the latter is 1 px short for some fills); `runtime` has `rememberUpdatedState`, and `kotlinx-coroutines-android`, already a dependency, has `filterNotNull` and `first`. `ui-text` 1.12.1 contains `androidx/compose/ui/text/font/FontStyle` with `FontStyle.Companion.getItalic()`, and `ui` contains `androidx/compose/ui/platform/AndroidCompositionLocals_androidKt` (`LocalConfiguration`). On the JDK 25 of this sandbox, `DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)` gives "Oct 16, 2026" for `Locale.US`, "17.10.2026" for `Locale.GERMANY` (for 2026-10-16T23:30Z in Europe/Berlin) and "16 Oct 2026" for `Locale.UK`; Android formats with its own ICU data, so the phone's output may differ in detail (device check 81).

5. **When the Credential Manager is missing, and when its status query fails** (M11–M13, T8). Sources fetched from `https://android.googlesource.com/platform/frameworks/base/+/refs/heads/<branch>/<path>` for the branches `android14-release`, `android14-qpr1-release`, `android14-qpr2-release`, `android14-qpr3-release`, `android15-release` and `android16-release`, and the CDDs at `https://source.android.com/docs/compatibility/<14|15|16>/android-<n>-cdd`.

   *Startup of the service.* `services/java/com/android/server/SystemServer.java`, `startOtherServices`: the service is started only `if (mPackageManager.hasSystemFeature(PackageManager.FEATURE_CREDENTIALS))` (`"android.software.credentials"`) **and** `DeviceConfig.getBoolean(DeviceConfig.NAMESPACE_CREDENTIAL, CredentialManager.DEVICE_CONFIG_ENABLE_CREDENTIAL_MANAGER, true)` (namespace `credential`, flag `enable_credential_manager`, default `true`) — identical in `android14-release`; from `android15-release` on, additionally not on a watch unless `android.credentials.flags.Flags.wearCredentialManagerEnabled()`. Otherwise it logs `CredentialManager disabled.` (on a watch without the flag, `CredentialManager disabled on wear.`) and starts nothing. There is no separate check for TV or automotive and no `config_*` resource; those device types differ only by whether they declare the feature. The start happens once per boot.

   *Client side.* `core/java/android/app/SystemServiceRegistry.java` registers `Context.CREDENTIAL_SERVICE` with a `CachedServiceFetcher` whose `createService` returns `null` when `ServiceManager.getService(Context.CREDENTIAL_SERVICE)` has no binder — no exception (all three releases). A `null` result is not cached (`STATE_NOT_FOUND` is retried on the next call), but since the service starts only at boot, the answer does not change while the app runs. So `getSystemService(CredentialManager::class.java) == null` means exactly "no Credential Manager on this boot".

   *CDD.* Android 14: section 9.8.14 "Credential Manager" is marked *Removed*, and the CDD names `android.software.credentials` nowhere — a compatible Android 14 handheld **may** lack the Credential Manager. Android 15 and 16, section 2.2.5 (Handheld, Security Model): "Device implementations MUST declare support for `android.software.credentials`" [9/H-0-2, 9/H-0-3] (honour `android.settings.CREDENTIAL_PROVIDER`, support at least two concurrent providers); this is the only mention of the feature, so other device types are not required to have it. On Android 15+ handhelds a missing service therefore means a non-compliant device or the remote `enable_credential_manager` flag set to false.

   *The query.* `core/java/android/credentials/CredentialManager.java`, `isEnabledCredentialProviderService(ComponentName)`: `requireNonNull(componentName)`, then the binder call with `mContext.getOpPackageName()`; a `RemoteException` becomes `rethrowFromSystemServer()`: `DeadSystemRuntimeException` if system_server died (the app's process dies with it), otherwise a `RuntimeException` wrapping it; both are caught by `readProviderState()`'s `catch (e: Exception)`. Server side, `services/credentials/java/com/android/server/credentials/CredentialManagerService.java`:
   - all versions first call `enforceCallingPackage(callingPackage, callingUid)`, which throws `SecurityException` if the package is unknown or does not belong to the calling uid — not the case for KeltKey's own `getOpPackageName()`;
   - `android14-release` and `android14-qpr1-release` then iterate `getServiceListForUserLocked(userId)` and evaluate `s.getServiceComponentName().equals(componentName)`. The service is multi-mode (`SecureSettingsServiceNameResolver(…, CREDENTIAL_SERVICE, isMultipleMode = true)`). Its per-user `CredentialManagerServiceImpl`s are built by `newServiceListLocked`, which leaves out providers that cannot be resolved (`"Unable to add serviceInfo"`) and whose constructor sets only the subclass's `mInfo` (`services/credentials/java/com/android/server/credentials/CredentialManagerServiceImpl.java`). `AbstractPerUserSystemService.mServiceInfo` (`services/core/java/com/android/server/infra/AbstractPerUserSystemService.java`, `private`) is set only through `updateServiceInfoLocked()`, which `updateLocked()` skips in multi-mode ("Should not end up in updateLocked when isConfiguredInMultipleMode is true"). So the `final` `getServiceComponentName()` is `null` for every entry, and the call throws `NullPointerException` (carried to the client as `EX_NULL_POINTER` by `Parcel.writeException`, `core/java/android/os/Parcel.java`) whenever at least one provider is enabled for the user, KeltKey included; with none enabled it returns `false`. On these builds the query therefore never reports `Enabled`. (Read from the source; not reproduced on a device.)
   - from `android14-qpr2-release` on (also qpr3, 15, 16) the method compares against the `Settings.Secure.CREDENTIAL_SERVICE` component list instead, and throws `IllegalArgumentException` only if the component's package differs from the calling package — not the case for `ComponentName(this, KeltKeyCredentialProviderService::class.java)`, whose package is the context's own.
   - The public documentation states the failure itself: absent in `android14-release`, from `android14-qpr2-release` on (with the new implementation) the KDoc says "Usage of this API is discouraged as it is not fully functional, and may throw a NullPointerException on certain devices and/or API versions", and from `android15-release` "Usage of this API is encouraged in API level 35 and above. It may throw a NullPointerException on certain devices running other API versions" ([reference](https://developer.android.com/reference/android/credentials/CredentialManager#isEnabledCredentialProviderService(android.content.ComponentName))).

   *Result for the provider status (M11, M13).* A `null` service means that KeltKey cannot be used on this boot, so it gets the blocking screen (M12). A throwing query does **not** mean that: on Android 14 (minSdk 34) a present, working Credential Manager is not guaranteed to answer — on initial Android 14 and QPR1 builds the query fails deterministically as soon as any provider, KeltKey included, is enabled, and the platform documents that the call may throw on API 34 — so blocking would lock out every user of those builds whose provider works. On Android 15+ no failure path exists for KeltKey's own component except a dying system server, after which the app's process is restarted and the status read again. A throwing query therefore means only that the status is not known: `Unknown` (T8), shown as "Status unknown" in Setup's header, with the start screen of a turned-on KeltKey (M13). Nothing the app can do changes the answer while the cause lasts, so there is no action to repeat the query. On the old Android 14 builds `Unknown` lasts while any provider is enabled; KeltKey's own create and get queries keep working.

   *Not verified.* The commit that replaced the Android 14 implementation could not be identified (the Gitiles log pages require a sign-in), so the fix is dated only by branch (absent in `android14-qpr1-release`, present in `android14-qpr2-release`). Which OEM Android 14 builds still carry the old code is unknown, and the NPE was not reproduced on a device. The mechanism above is read from the source, not reproduced. Both points support treating a throwing query as an unknown status rather than as a missing Credential Manager. Whether `adb shell device_config put credential enable_credential_manager false` is permitted for the shell on a user build was not verified (device check 83).

Still to confirm on the device: checks 67–83, in particular that KeltKey disappears from *Save another way* and from the QR path (68), that the first composition already shows the right Setup default (71), how the phone's sheet offers KeltKey on the QR-code registration path (78, §8.2), that Setup's top lands exactly below the top bar and the page returns to the top on turning KeltKey on (79), that the start screen follows the provider status on a fresh start only (80), and the date line's alignment and format (81). Checks 82 and 83 can probably not be produced on the Pixel 7.
