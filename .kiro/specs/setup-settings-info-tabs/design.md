# KeltKey — Design: setup step, Settings tab and Info tabs

Related: [requirements](requirements.md) · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [i18n rules](../../steering/keltkey-i18n.md) · [welcome gate and Info page design](../welcome-gate-info-page/design.md) ("G1g M*n*", "G1g T*n*") · [stored acceptance design](../store-accepted-condition-text/design.md) ("G1h M*n*") · [TOTP codes design](../totp-codes/design.md) ("G7 M*n*", "G7 T*n*")

## 0. Decision log

### 0.1 Maintainer decisions

| # | Decision | Overrules |
|---|---|---|
| M1 | **Passkeys are the main use case; codes are secondary.** There is no codes-only use, so nothing in the app lets the user finish onboarding without turning KeltKey on as a passkey provider. | — |
| M2 | **A setup step follows the Welcome page while KeltKey has never been turned on.** It has no skip, no *Later* and no back arrow; system back leaves the app. The app is not usable before setup is finished. | **G1g M4** (Continue replaces the Welcome page by the Info page) for the case that KeltKey is turned off |
| M3 | **The setup step and the Settings tab share their setup content**, so the texts and the layout cannot drift. | — |
| M4 | **Once setup is done, the app never opens Setup, Settings or Info on its own.** A fresh start opens *Codes*. | **G1g M16** (accepted and turned off → the Info page at Setup); **G1g M14** (every opening of the Info page while turned off scrolls to Setup); **G1g M15** (turning on scrolls the Info page to the top) |
| M5 | **A Settings tab is the third item of the bottom navigation bar:** *Codes*, *Passkeys*, *Settings*. It holds the passkey provider setup, the attestation toggle with its explanation, and *Try StrongBox again*. | **G7 M12** (a navigation bar with *Codes* and *Passkeys*; (i) holds the *Try StrongBox again* entries); **G7 M27** (*Try StrongBox again* in the Info menu); **G1g M10** (Setup is a collapsible section of the Info page); **G1g M17** (Attestation is a collapsible section of the Info page) |
| M6 | **The attestation explanation stands only on the Settings tab**, next to the toggle. | **G1g M7** as far as it places Attestation on the Info page |
| M7 | **Every main tab has the same top app bar: logo, app name and the (i) button.** (i) always opens the Info page directly. | **G7 T23** ((i) becomes a menu while an algorithm is stopped) |
| M8 | **The Info page is help only, with top tabs *Codes* and *Passkeys*, in the order of the navigation bar.** It opens on the tab of the view it was opened from. Each tab ends with the red Warning section and the accepted statement, then the *Show codes* and *Show passkeys* buttons (G7 M36). No settings, no status. | **G1g M7** (one page: intro → Creating a passkey → computer → Setup → Attestation → Warning → buttons) |
| M9 | **While KeltKey is turned off after setup, the *Settings* item shows a badge on every main tab**, and the *Codes* and *Passkeys* tabs show a card whose button opens the Settings tab. The Settings tab shows no card. | — |
| M10 | **The card is dismissible until the next fresh start.** Nothing is stored. | — |
| M11 | **The Welcome page's intro adds one sentence about codes, and its sync paragraph also covers codes.** The layout and the checkbox statement stay as they are. | **G1g M2** (the unchanged intro `onboarding_what`, and the fourth paragraph's wording) |
| M12 | **An unknown provider status before setup is done shows the setup step**, because setup is most likely still needed. Once the user has opened Android's passkey settings from it and returned, a *Continue* button lets them go on while the status stays unknown; that stores *setup done*. | **G1g M13** (an accepted user with an unknown status starts on the passkey list) for the case that setup is not done |

### 0.2 Design decisions

| # | Decision | Overrules | § |
|---|---|---|---|
| T1 | **`setup done` is a stored `Boolean` in `app_settings`** (key `provider_setup_done`), set by `MainActivity` whenever it reads `Enabled` while a current acceptance exists, and by the setup step's *Continue* while the status is `Unknown` (M12). It is never cleared by the app; *Clear storage* clears it. | — | §2 |
| T2 | **`AppScreen` gains `SETUP`; it is only ever shown, never requested.** `shownScreen` maps every request to `SETUP` while setup is pending. While `SETUP` is shown, `MainActivity` sets `requested = INFO` and `infoTab = PASSKEYS`, so the Info page on *Passkeys* follows as soon as setup is done, without a separate transition rule. | **G1g T6** (the destinations and the rules of `startScreen` / `shownScreen`) | §3 |
| T3 | **`MainView` gains `SETTINGS`.** The bottom bar sets `view`; `MAIN` shows `CodesRoute`, `CredentialsRoute` or `SettingsScreen` by `view`. | **G7 T13** (`MainView` has two values) | §3, §6 |
| T4 | **The Info tab is a saveable `InfoTab { CODES, PASSKEYS }` in `MainActivity`**, set from `view` by `infoTabFor(view)` when (i) opens the page, and to `PASSKEYS` after Continue and by the setup step. Switching the tab does not change `view`. | — | §3, §7 |
| T5 | **A share or a link received while setup is pending is dropped** by `mayReceive()`, logged INFO `Receive: dropped (setup not finished)`. It follows from `shownScreen(MAIN, …) == SETUP`. | **G7 T34** (a share or link with an acceptance switches to the Codes result screen at once) for the setup-pending case | §3 |
| T6 | **The card's dismissal is a `rememberSaveable` Boolean in `MainActivity`'s composition**, next to `view`. It survives a rotation and a process restore and is `false` after a fresh start, as `view` and the search texts (G7 T13). | — | §3 |
| T7 | **The scroll machinery of the Info page is removed:** `InfoScroll`, `infoScrollTarget`, `setupScrollOffset`, `bottomFill`, `setupExpandedByDefault`, the `onPlaced` measurements and the bottom fill, with their tests. | **G1g T23**, **G1g T24**, **G1g T25** | §7 |
| T8 | **One `KeltKeyTopBar(onOpenInfo)` composable** replaces the two hand-built list top bars and is used by the Settings tab. `InfoAction` becomes a plain `IconButton`; its `stopped` and `onTryStrongBox` parameters go. | **G7 T23** | §4 |
| T9 | **`status_disabled` reads "%1$s is turned off"**, because after setup is mandatory the status is shown only to someone who has turned KeltKey on before, or on the setup step, where the sentence reads correctly too. | **G1g M10** ("Not turned on yet") | §8 |

## 1. Overview

The navigation stays state-driven (G1g T6): `MainActivity` holds a saveable `requested: AppScreen`, and the pure functions in `ui/onboarding/InfoRules.kt` decide what is shown. This change adds one input to those functions (*setup done*), one shown-only destination (`SETUP`), one main view (`SETTINGS`) and one piece of Info state (`InfoTab`). The setup content moves from `InfoScreen` into a shared `ProviderSetup` composable used by `SetupScreen` and `SettingsScreen`; the attestation block moves to `SettingsScreen`; `InfoScreen` becomes two tabs of plain help.

No data in Room changes. The only new stored value is `provider_setup_done` in `app_settings`.

## 2. `AppSettings`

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

`KEY_PROVIDER_SETUP_DONE = "provider_setup_done"` joins `KEY_SEND_ATTESTATION` in `AppSettings`' `private companion object`. A value of another type, for example from a hand-edited file, reads as *not done*, as `sendAttestation` does, so it cannot crash `onCreate`; the setup step is shown and the next `Enabled` read overwrites the value.

`MainActivity` keeps `setupDone` as a `mutableStateOf` property, read in `onCreate` and `onResume` together with `acceptance` and `providerState`. A helper runs after every read of the provider status and after Continue:

```kotlin
private fun noteSetup() {
    if (!setupDone && acceptance != null && providerState == ProviderState.Enabled) {
        appContainer.settings.providerSetupDone = true
        setupDone = true
        Log.i(TAG, "MainActivity: provider setup done")
    }
}
```

`apply()` is enough: the in-memory value is updated at once, and losing the disk write in a crash only means the flag is set again on the next start, because the status is still `Enabled`.

## 3. Rules (`ui/onboarding/InfoRules.kt`)

```kotlin
enum class AppScreen { NO_CREDENTIAL_MANAGER, WELCOME, SETUP, INFO, MAIN }
enum class MainView { CODES, PASSKEYS, SETTINGS }
enum class InfoTab { CODES, PASSKEYS }   // the order of the Info tabs and the navigation bar

/** Setup is pending while KeltKey is not known to be on and setup was never done after acceptance (R1.1, M12). */
fun setupPending(accepted: Boolean, provider: ProviderState, setupDone: Boolean): Boolean =
    accepted && !setupDone && (provider == ProviderState.Disabled || provider == ProviderState.Unknown)

/** The setup step's Continue: only while the status is unknown and after the user opened the passkey settings (M12). */
fun setupContinueShown(provider: ProviderState, settingsOpened: Boolean): Boolean =
    provider == ProviderState.Unknown && settingsOpened

fun startScreen(accepted: Boolean, provider: ProviderState, setupDone: Boolean): AppScreen = when {
    provider == ProviderState.NoCredentialManager -> AppScreen.NO_CREDENTIAL_MANAGER
    !accepted -> AppScreen.WELCOME
    setupPending(accepted, provider, setupDone) -> AppScreen.INFO   // shown as SETUP until setup is done
    else -> AppScreen.MAIN
}

fun shownScreen(requested: AppScreen, accepted: Boolean, provider: ProviderState, setupDone: Boolean): AppScreen = when {
    provider == ProviderState.NoCredentialManager -> AppScreen.NO_CREDENTIAL_MANAGER
    !accepted -> AppScreen.WELCOME
    setupPending(accepted, provider, setupDone) -> AppScreen.SETUP
    requested == AppScreen.NO_CREDENTIAL_MANAGER -> startScreen(accepted, provider, setupDone)
    requested == AppScreen.WELCOME || requested == AppScreen.SETUP -> AppScreen.INFO
    else -> requested
}

fun backTarget(shown: AppScreen): AppScreen? = when (shown) {
    AppScreen.NO_CREDENTIAL_MANAGER, AppScreen.WELCOME, AppScreen.SETUP -> null   // leave the app
    AppScreen.INFO -> AppScreen.MAIN
    AppScreen.MAIN -> null
}

/** The Info tab (i) opens from [view] (R2.6). */
fun infoTabFor(view: MainView): InfoTab = if (view == MainView.CODES) InfoTab.CODES else InfoTab.PASSKEYS

/** The badge on the Settings item (R5.1); `Disabled` in MAIN implies setup done. */
fun showOffBadge(provider: ProviderState, setupDone: Boolean): Boolean =
    provider == ProviderState.Disabled && setupDone

/** The card above the Codes and Passkeys lists (R5.2, R5.4, R4.4). */
fun showOffCard(provider: ProviderState, setupDone: Boolean, view: MainView, dismissed: Boolean): Boolean =
    showOffBadge(provider, setupDone) && view != MainView.SETTINGS && !dismissed
```

`requested == SETUP` never happens in `MainActivity`, but the rule keeps `shownScreen` total. `acceptanceDate` stays in this file unchanged.

### 3.1 `MainActivity`

Above the `when`, next to `view` and the search texts:

```kotlin
var infoTab by rememberSaveable { mutableStateOf(InfoTab.PASSKEYS) }
var offCardDismissed by rememberSaveable { mutableStateOf(false) }
```

- `requested`'s initial value is `startScreen(current != null, providerState, setupDone)`.
- `screen = shownScreen(requested, current != null, providerState, setupDone)`.
- `LaunchedEffect(screen) { if (screen == AppScreen.SETUP) { requested = AppScreen.INFO; infoTab = InfoTab.PASSKEYS } }` (T2).
- Welcome *Continue*: store the acceptance, call `noteSetup()`, then `infoTab = PASSKEYS; requested = INFO`. While setup is pending, `shownScreen` shows `SETUP` first.
- (i) on any main tab: `infoTab = infoTabFor(view); requested = INFO`.
- Info back and system back: `requested = MAIN`; `view` is unchanged, so back returns to the tab it was opened from, or *Codes* after a fresh start.
- `mayReceive()` gets a `SETUP` branch: `false`, logged INFO `Receive: dropped (setup not finished)` (T5).
- The received-share `LaunchedEffect` (`requested = MAIN; view = CODES`) is unchanged; it cannot fire while setup is pending, because `mayReceive()` dropped the input.
- `FLAG_SECURE` is unchanged (`view == CODES` and a code shown).

### 3.2 Navigation bar

```kotlin
NavigationBar {
    NavigationBarItem(/* Codes, ic_pin, nav_codes */)
    NavigationBarItem(/* Passkeys, ic_passkey, nav_passkeys */)
    NavigationBarItem(
        selected = view == MainView.SETTINGS,
        onClick = { view = MainView.SETTINGS },
        icon = {
            // Visual only: NavigationBarItem clears the icon slot's semantics when it has a label.
            BadgedBox(badge = { if (offBadge) Badge() }) { Icon(Icons.Filled.Settings, contentDescription = null) }
        },
        label = {
            val settings = stringResource(R.string.nav_settings)
            val spoken = stringResource(R.string.nav_settings_off, stringResource(R.string.app_name))
            Text(settings, Modifier.semantics { if (offBadge) contentDescription = spoken })
        },
    )
}
```

with `val offBadge = showOffBadge(providerState, setupDone)` above the `NavigationBar`. `Badge()` without content is the small dot, in the theme's error colour. In material3 1.4.0 (BOM 2026.09.00), `NavigationBarItem` wraps the icon slot in `clearAndSetSemantics {}` whenever the item has a label and `alwaysShowLabel` is `true` (the default), so the badge carries no semantics and the label carries the announcement: TalkBack reads `nav_settings_off`, "Settings, ‹app name› is turned off", while the badge is shown and "Settings" otherwise (R5.1). The item's `selectable(role = Role.Tab)` adds the tab role and the selected state. The announcement is one localizable string because Arabic, Chinese and Japanese use other commas. `Icons.Filled.Settings` comes from `material-icons-core`, already used for `Icons.Filled.Info`.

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

`CodeListScreen` and `CredentialListScreen` use `KeltKeyTopBar` and drop `stoppedAlgorithms` and `onTryStrongBox` from their parameters (and so do `CodesRoute` and `CredentialsRoute`). Both list screens get a slot `offCard: @Composable () -> Unit` and wrap their whole `Scaffold` content in `Column(Modifier.fillMaxSize().padding(padding)) { offCard(); Box(Modifier.weight(1f).fillMaxWidth()) { /* the existing when */ } }`. The branches of the `when` drop their own `.padding(padding)`, and the loading and empty boxes use `fillMaxSize()` inside the `Box`. The card is therefore shown above the search field, also while the list is loading or empty, and it never enters the `LazyColumn`, so the list's indices and `LazyListState` are unaffected. `MainActivity` passes the same lambda to both:

```kotlin
@Composable
fun ProviderOffCard(onShowSettings: () -> Unit, onDismiss: () -> Unit)
```

- Full-width `Card` with `errorContainer` / `onErrorContainer` colours (as `WarningCard`), 16 dp outer padding at the sides and the top.
- A row: the text `provider_off_card` (weight 1), then an `IconButton` with `Icons.Filled.Close` and `contentDescription = provider_off_card_dismiss`.
- Below, a `TextButton` *Show settings* (`provider_off_card_settings`), aligned to the end.
- `onShowSettings = { view = MainView.SETTINGS }`, `onDismiss = { offCardDismissed = true }`.
- The lambda draws the card only while `showOffCard(providerState, setupDone, view, offCardDismissed)`.

## 5. Setup content and setup step (`ui/onboarding/`)

`ProviderSetup.kt` (new):

```kotlin
/** The setup content shared by the setup step and the Settings tab (setup-settings-info-tabs M3). */
@Composable
fun ColumnScope.ProviderSetup(settingsFallbackShown: Boolean, onOpenSettings: () -> Unit) {
    val appName = stringResource(R.string.app_name)
    Text(stringResource(R.string.onboarding_setup_steps, appName))
    Button(onClick = onOpenSettings) { Text(stringResource(R.string.open_passkey_settings)) }
    if (settingsFallbackShown) Text(stringResource(R.string.settings_fallback))
    Text(stringResource(R.string.onboarding_service_limit))
    Text(stringResource(R.string.onboarding_not_preferred, appName))
}

/** The provider status line (G1g M11); NoCredentialManager never reaches these screens. */
@Composable
fun providerStatusText(state: ProviderState): String
```

`providerStatusText` returns `status_enabled`, `status_disabled` (both with `app_name`) or `status_unknown`, as the Setup header did.

`SetupScreen.kt` (new): `SetupScreen(providerState, settingsFallbackShown, onOpenSettings, onContinue)`, a `Scaffold` without a top bar, like `WelcomeScreen`. A scrolling `Column` with 20 dp padding and 16 dp spacing: `AppHeader()`, the heading `onboarding_setup_heading` (`titleLarge`, `heading()` semantics), `setup_step_intro`, `providerStatusText(providerState)` in `bodyMedium`, then `ProviderSetup(...)` inside a `Column` with 12 dp spacing. No `BackHandler`: `backTarget(SETUP) = null` leaves the app.

`SetupScreen` holds `var settingsOpened by rememberSaveable { mutableStateOf(false) }`, set to `true` when *Open passkey settings* is tapped, before `onOpenSettings()`. While `setupContinueShown(providerState, settingsOpened)`, a full-width `Button` *Continue* (`continue_button`) follows the hints. `MainActivity`'s `onContinue` stores `providerSetupDone = true`, sets `setupDone = true` and logs INFO `MainActivity: provider setup done (status unknown, continued by the user)`; `shownScreen` then shows the Info page on *Passkeys* (T2). With `Disabled` the button is never shown; with `Enabled` the step is gone before it could be.

`settingsFallbackShown` and `openProviderSettings()` stay in `MainActivity` as they are.

## 6. Settings tab (`ui/settings/SettingsScreen.kt`, new)

```kotlin
@Composable
fun SettingsScreen(
    providerState: ProviderState,
    settingsFallbackShown: Boolean,
    onOpenSettings: () -> Unit,
    sendAttestation: Boolean,
    onSendAttestationChange: (Boolean) -> Unit,
    stoppedAlgorithms: List<TotpAlgorithm>,
    onTryStrongBox: (TotpAlgorithm) -> Unit,
    onOpenInfo: () -> Unit,
    navigationBar: @Composable () -> Unit,
)
```

A `Scaffold` with `topBar = { KeltKeyTopBar(onOpenInfo) }` and `bottomBar = navigationBar`. The content is a scrolling `Column` with 20 dp padding and 24 dp spacing between the sections. Each section is a `Column` with 12 dp spacing, headed by a `titleLarge` text with `heading()` semantics. No section is collapsible.

1. **Passkey provider** (`settings_provider_heading`): `providerStatusText(providerState)`, then `ProviderSetup(settingsFallbackShown, onOpenSettings)`.
2. **Attestation** (`attestation_heading`): `attestation_explanation`, `attestation_explanation_turn_off`, then the switch row moved unchanged from `InfoScreen` (the whole row `toggleable` with `Role.Switch`, the `Switch` with `onCheckedChange = null`).
3. **StrongBox** (`settings_strongbox_heading`), only while `stoppedAlgorithms` is not empty: `settings_strongbox_stopped`, then one full-width `OutlinedButton` per algorithm with `try_strongbox_again(stringResource(alg.labelRes))`, calling `onTryStrongBox(alg)`.

`MainActivity` passes `container.totpSettings::restart` as `onTryStrongBox` and the existing attestation lambda (`container.settings.sendAttestation = it; sendAttestation = it`).

## 7. Info page (`ui/onboarding/InfoScreen.kt`)

```kotlin
@Composable
fun InfoScreen(
    tab: InfoTab,
    onTabChange: (InfoTab) -> Unit,
    acceptance: Acceptance,
    onBack: () -> Unit,
    onShowCodes: () -> Unit,
    onShowPasskeys: () -> Unit,
)
```

- `Scaffold` with the existing `TopAppBar` "← Info". Below it, inside the content, a `PrimaryTabRow(selectedTabIndex = tab.ordinal)` with two `Tab`s: `nav_codes`, then `nav_passkeys`, the same labels and order as the navigation bar.
- Each tab's content is its own scrolling `Column` (20 dp padding, 16 dp spacing). Its `ScrollState` is `rememberScrollState()` held per tab at the top of `InfoScreen`, so each tab keeps its position. All expansion states are declared at the top of `InfoScreen`, next to the two `ScrollState`s, as `rememberSaveable` Booleans: `codesWarningExpanded`, `computerExpanded` and `passkeysWarningExpanded`, all initially `false`. They are passed into the tab content, so switching tabs keeps them.
- **Both tabs end with** the two full-width `OutlinedButton`s *Show codes* then *Show passkeys*, below the Warning section, as today (G7 M36).
- **Codes tab:** `AppHeader()` and `info_codes_intro`; a plain *Adding a code* block, styled like *Creating a passkey* (heading `info_codes_add_heading` with `heading()` semantics, then `info_codes_add`); the same collapsed red Warning section.
- **Passkeys tab:** `AppIntro()`; the *Creating a passkey* block (heading, `onboarding_create`, `onboarding_create_try`) unchanged; the collapsed `InfoSection` *Creating a passkey from a computer* unchanged; the collapsed red Warning `InfoSection` with `WarningParagraphs()` and `AcceptedStatement(...)` unchanged.
- Removed from the page: the Setup and Attestation sections, every scroll decision, the `onPlaced` measurements and the bottom fill (T7). The parameters `providerState`, `settingsFallbackShown`, `sendAttestation`, `onSendAttestationChange` and `onOpenSettings` go.

`MainActivity` passes `tab = infoTab`, `onTabChange = { infoTab = it }`, `onBack = { requested = AppScreen.MAIN }`, `onShowCodes = { view = MainView.CODES; requested = AppScreen.MAIN }` and `onShowPasskeys = { view = MainView.PASSKEYS; requested = AppScreen.MAIN }`, as today.

## 8. Texts

English texts in `values/strings.xml`. Each change is applied to `i18n/TRANSLATION_KEYS.md` and all 34 catalog folders per `keltkey-i18n.md`.

**Changed**

| Key | New English text |
|---|---|
| `onboarding_what` | KeltKey turns this phone into a security key. Every passkey is created in the phone's StrongBox (security chip) or TEE (trusted execution environment) and can never be copied out — not even by KeltKey. Like a hardware security key, it is not synced and not backed up. KeltKey also keeps TOTP codes, the one-time codes many sites ask for when you sign in, with their keys in the same StrongBox or TEE. |
| `welcome_sync` | If you want your passkeys synced, use your phone's password manager instead, and for synced TOTP codes an authenticator app that syncs. %1$s deliberately never shares keys, aiming for the same level of security as a physical security key. |
| `status_disabled` | %1$s is turned off |

`status_disabled` gains the `%1$s` placeholder (`app_name`); every caller passes it.

**Added**

| Key | English text | Where |
|---|---|---|
| `nav_settings` | Settings | Third navigation bar item |
| `nav_settings_off` | Settings, %1$s is turned off | TalkBack text (contentDescription) of the Settings navigation item while the badge is shown |
| `setup_step_intro` | Turn on %1$s as a passkey provider to finish the setup. Until then, %1$s cannot create passkeys. | Setup step, below the heading |
| `settings_provider_heading` | Passkey provider | Settings tab, first heading |
| `settings_strongbox_heading` | StrongBox | Settings tab, third heading |
| `settings_strongbox_stopped` | %1$s has stopped using StrongBox for the algorithms below and stores their new codes in the TEE only. Trying StrongBox again affects only new codes; existing codes stay as they are. | Settings tab, StrongBox section |
| `provider_off_card` | %1$s is turned off as a passkey provider, so sites cannot use your %1$s passkeys. | Card on the Codes and Passkeys tabs |
| `provider_off_card_settings` | Show settings | The card's button |
| `provider_off_card_dismiss` | Dismiss | TalkBack label (contentDescription) of the card's close icon button; a button label in the language's button verb form, not a click-action label like `explain_dismiss` |
| `info_codes_intro` | %1$s also keeps TOTP codes, the one-time codes many sites ask for when you sign in. Each code's key is imported into the phone's StrongBox (security chip) or TEE (trusted execution environment) and cannot be copied out — not even by %1$s. Every code is shown only after you confirm with your fingerprint, face or screen lock. | Info page, Codes tab, below the app name |
| `info_codes_add_heading` | Adding a code | Info page, Codes tab, heading |
| `info_codes_add` | 1. When a site shows a QR code for an authenticator app, tap + in %1$s's Codes view and scan it.\n2. Instead of scanning, you can tap "Use text instead" to type the secret key, or "Use a picture instead" to pick a picture of the QR code.\n3. To move codes from Google Authenticator, scan its export QR codes the same way. | Info page, Codes tab, below its heading |

The added keys go in a new group `<!-- Setup step, Settings tab and Info tabs (setup-settings-info-tabs §8) -->` at the end of `values/strings.xml` and of every catalog folder, with a matching `### Setup step, Settings tab and Info tabs` section at the end of the catalog's *Messages*. Changed keys stay where they are.

The quoted labels in `info_codes_add` are the keys `use_text_instead` and `use_picture_instead`; translations quote their own translations of those keys, with the language's quotation marks.

**Removed:** `attestation_on`, `attestation_off` (only the collapsed Attestation header used them).

`welcome_confirm` is unchanged, so the reference hash and the pin test stay as they are (G1h M9).

## 9. Tests

`InfoRulesTest` is rewritten for §3:

- `startScreen`: blocking screen without a Credential Manager for every input; Welcome without acceptance; `INFO` while setup is pending (`Disabled` or `Unknown` without setup done); `MAIN` while accepted and `Enabled`, or `Disabled` or `Unknown` with setup done.
- `shownScreen`: `SETUP` for every requested screen while setup is pending; never `SETUP` while `Enabled` or once setup is done; `INFO` for a requested `WELCOME` or `SETUP` after setup; the existing blocking-screen and Welcome rules.
- `backTarget`: `null` for `SETUP`, `MAIN` for `INFO`.
- `setupContinueShown`: only `Unknown` with `settingsOpened`.
- `infoTabFor`: `CODES` → `CODES`; `PASSKEYS` and `SETTINGS` → `PASSKEYS`.
- `showOffBadge` / `showOffCard`: only `Disabled` with setup done; the card never on `SETTINGS` and never once dismissed.
- The scroll, offset and fill tests are deleted with the functions (T7). The `acceptanceDate` tests stay.

## 10. README and ROADMAP

- README: the first-start description (Welcome → setup step), the Info page bullet (two tabs, help only), a Settings tab bullet (provider, attestation, StrongBox), the attestation setting's location ("on the Settings tab"), the badge and card, and the *Maintainer-verified checks* 170–182 of [device-test.md](device-test.md), marked not run.
- ROADMAP: a new item **1i. Setup step, Settings tab and Info tabs** after item 1h, with its device checks not run yet. Item 1g and 1h stay as they are.
