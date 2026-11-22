# KeltKey — Design: internet access only on the user's request

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [i18n rules](../../steering/keltkey-i18n.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md)

**Citation style.** This spec's maintainer decisions are **M1–M15**, its technical decisions **T1–T21**. Decisions
of earlier specs are always qualified with their spec folder name. P1–P3 and C1–C4 name the network triggers of the
brief (§1).

## 0. Decision log (authority)

### Maintainer decisions

| # | Decision | Overrules |
|---|---|---|
| M1 | **No icon download after a registration.** `Authenticator.completeRegistration` no longer starts a favicon fetch. | **favicon-display-name D9** (the background fetch after each registration); **favicon-manual-refresh M1** as far as the registration path keeps its fire-and-forget attempt; **favicon-display-name D15** as far as it states that registering contacts the site |
| M2 | **One list of missing site icons (P1), opened from a Snackbar or from Settings.** No dialog opens by itself. Each time `MainActivity` resumes (`onResume`, which includes a fresh start), while passkeys were added since the Snackbar was last shown and at least one eligible passkey (not in the trash, Keystore key present, no icon) exists, a Snackbar *New passkeys without a site icon* with the one action *Show* is shown. Only the main views (the Passkeys and Codes lists and the Settings tab) draw it; on every other screen it waits. Timing out, swiping it away and *Show* all end it until more passkeys are added (the *Snackbar marker*, the only marker of the list). It queues with the other Snackbars of the main views as Material queues them. *Show*, here and in the Settings section *Site icons* (M5), opens the dialog *Missing site icons*: one checkbox row per site of the eligible passkeys, sorted, with "(N passkeys)" after the site only when N > 1; every row is ticked when the dialog opens, because the user opened it on purpose and nothing downloads before *Download*. With two or more sites a tri-state checkbox *All* stands above the scrolling rows: it shows all, none or some, and a tap ticks all (from none or some) or clears all (from all). The buttons are *Cancel* and *Download (n)*, n the number of ticked sites (one download per site, T3); at 0 it is disabled and reads *Download*. *Download* downloads the icons of the ticked sites. *Download*, *Cancel*, back and an outside tap all close the dialog, and none of them stores anything else: there is no pending state. Passkeys without an icon do not raise the Snackbar by themselves. The list works whatever M3's setting is. The red dot on the Settings tab stays as it is (only while KeltKey is not the enabled passkey provider); icons add no dot. Texts: §3.4. | — |
| M3 | **A tap on a site icon asks for confirmation unless the user turned that off (P2, C4).** The setting *Confirm before downloading a site icon* (German *Vor dem Herunterladen eines Website-Symbols nachfragen*), shared by passkeys and codes, is on by default. On: a tap on the site icon on a passkey's or code's details shows the dialog *Confirm download* with the line *From ‹site›* (the passkey's rpId or the code's domain) and the checkbox *Skip this confirmation on future icon taps*, unticked each time; *Download* downloads this one icon and, if the box is ticked, also turns the setting off; *Cancel*, back and an outside tap download nothing and leave the setting unchanged, even with the box ticked. Off: a tap downloads at once. Nothing is ever downloaded without a tap: turning the setting off removes only the confirmation step. The setting affects only taps. The stored value is the key `confirm_icon_tap_downloads` (property `confirmIconTapDownloads`, default `true`); the key `icon_tap_downloads` of earlier builds of this change is no longer read, and nothing is migrated. Texts: §4.2, §7. | **favicon-manual-refresh M2** as far as the plain click on the chip alone starts the download |
| M4 | **App checks need one permission per (site, app) (P3).** Before the first `assetlinks.json` fetch for an rpId and a calling app, `CreatePasskeyActivity` / `GetPasskeyActivity` ask, before the fetch and before the biometric prompt. The permission is keyed by rpId + package name + signing-certificate SHA-256 and covers creating and signing in. *Cancel* ends the request as a user cancellation with `NotAllowedError`, fail closed. Every request still fetches (no cache). Dialog texts: §5.4. No migration: every (site, app) asks once after the update. | **on-device-passkeys R7.2** as far as every native caller is checked without asking |
| M5 | **Settings has two collapsible sections, *Site icons* and *App checks*,** between *Attestation* and *TOTP codes*, built like the *Passkey provider* section: the controls stand below the header, the explanation is collapsed. *Site icons*: the switch *Confirm before downloading a site icon* always visible below the header; the row *Passkeys without a site icon: N* with the button *Show* (opens the dialog of M2) always at the end of the collapsed explanation, after `settings_icon_taps_explanation`, and hidden while N is 0. N is always the current number of eligible passkeys, and the dialog lists exactly their sites. *App checks*: the row *Allowed app checks* with the count always visible; the explanation and *Reset*, which removes all stored app-check permissions, in the collapsed part, *Reset* only while the count is above 0. There is no section *Internet access* and no general internet text in Settings. Details: §7. | — |
| M6 | **The app check sends the favicon requests' fixed, generic User-Agent** `Dalvik/2.1.0 (Linux; U; Android)`, one shared constant. | **on-device-passkeys §9** (`DigitalAssetLinks.verify` sends Android's default User-Agent) |
| M7 | **No download on entering a domain (C2, C3).** A typed code's domain is only stored. The *Edit domain* dialog gets the checkbox *Download the icon from %1$s* (`icon_offer_download_of`); no tick, no download. Its action button follows the checkbox: *Save* while it is unticked, **Download** while it is ticked; while the field holds no valid domain the checkbox is disabled and the button reads *Save*. No checkbox in the add-code *Domain (optional)* field. C1 is M15's. | **totp-codes M30** and **R11.1** as far as setting or changing a domain fetches the icon; **totp-codes R18.5** ("A domain set by hand later SHALL replace the icon with its favicon"); **totp-codes §10.4** (a fetch after a typed entry with a domain is saved and after every domain change) |
| M8 | **The privacy policy's final texts** are those of §8.2 and §8.3, in English and German (`values-de-rDE` binding). *The essentials* (`app_privacy_short`) ends with "The developer receives no data from the app.", and its catalog context says that "third-party" qualifies the services. The GDPR section stands at the end, directly before *Changes*, with the heading *Responsibility under the GDPR*: first `app_privacy_controller_developer` (the developer receives no data from the app, does not decide how it is used, and is not a GDPR controller for it), then `app_privacy_controller_self` and `app_privacy_controller_org`. *Network connections* is grouped by purpose: the intro `app_privacy_network_intro` states what every request has in common (only on request, HTTPS directly from the phone, no third-party service, the server learns the IP address and the time and its own privacy policy applies, the generic User-Agent, no cookies); then *Site icons*: the lead-in `app_privacy_network_icons`, the three ways to request a download as a real list with one key per item (`app_privacy_network_icons_tap`, `app_privacy_network_icons_list`, `app_privacy_network_icons_code`), drawn as list items with a bullet and a hanging indent (T20), and then, as a paragraph of its own (`app_privacy_network_icons_where`), where a download goes, opening with its scope "In each of these cases, …" (the server named where the user asks for it, possibly its parent domain, and any server that site refers KeltKey to); then *Checking an app*, which also says that KeltKey reads the asking app's name from Android only to show it, and stores and sends nothing about other apps. The keys `app_privacy_controller_scope`, `app_privacy_network_site` and `app_privacy_passkeys_app_name` are removed. `app_privacy_phone_settings` names the stored states (T14); `app_privacy_updated` is the change date. | **app-privacy-policy M13** as far as it fixes the wording of `app_privacy_short`, `app_privacy_network_icons` and `app_privacy_updated`; **app-privacy-policy M12** as far as it lists the policy's sections and the network items (*Responsibility under the GDPR* is added before *Changes*; *Site icons* comes before *Checking an app*); **app-privacy-policy M2** as far as the policy's texts are keltweb `cb450d9`'s; **app-privacy-policy §3.2** as far as `PolicyStyle` has only `PARAGRAPH`, `SUBHEADING` and `UPDATED` |
| M9 | **Reinstall resets everything new** (`allowBackup="false"`): the confirmation setting, the app-check permissions and the Snackbar marker. | — |
| M10 | **The website copy is updated by the maintainer** from the list of changed texts in the final report (§8.5). | — |
| M11 | **Attestation is off by default.** The setting *Send attestation when a site asks for it* is off after installation and after a reinstall. An install that never touched the setting has no stored value and is off after the update; a value the user stored is kept. No migration. The Settings explanation and the policy's *Attestation* paragraph say that it is off after installation. Details: §13. | **ctap2-attestation-state R3.1** ("Its default SHALL be on"); **ctap2-attestation-state R3.5** ("After a reinstall it is on again"); **ctap2-attestation-state §9** (getter `getBoolean(…, true)`, "a missing or corrupt file gives the default, on"); **welcome-gate-info-page R5.9** ("default on"); **app-privacy-policy M13** as far as `app_privacy_attestation_chain` names no default |
| M12 | **Uniform texts for every download.** Every control that starts a download says "download": the dialog's title, or the checkbox or button that starts it. Controls that only open a dialog (the Snackbar and the Settings *Show*, M2, M5) need not. Dialogs and Settings texts say "download", never "contacts", and do not mention the IP address; the policy keeps that explanation (`app_privacy_network_intro`). A choice that lasts says so (the app-check dialog, the tap dialog's checkbox "on future icon taps"); a one-off download needs no such mention. The after-save dialog (C1) has no line `icon_offer_image`, and its download checkbox always reads *Download the icon from %1$s* with the host the download contacts (the picture's host or the site). The texts are those of §3.4, §4.2, §5.4, §6.2, §6.3 and §7. | **totp-codes M48** as far as the dialog shows the image's host in a line of its own and labels the checkbox *Download the icon* (with an image) or *Download the icon of ‹issuer›* (without) |
| M13 | **Each caller refusal has its own error text, naming what was refused.** A browser that is not on the privileged-browser allowlist: *KeltKey does not accept passkey requests from the browser "‹package name›", because it is not on KeltKey's list of trusted browsers.* A browser's website outside the passkey's site: *The website ‹host› may not use a passkey for ‹site›, so KeltKey refused the request.* An app signed with several certificates: *KeltKey does not accept passkey requests from the app "‹package name›", because it is signed with several certificates, which KeltKey does not support.* (No standard defines which signer's hash goes into the `android:apk-key-hash` origin, so the site cannot know what to expect.) An app the downloaded app list does not name: *KeltKey could not verify that the app "‹package name›" belongs to ‹site›, so it refused the request.* An app list that cannot be downloaded: *KeltKey could not download the app list of ‹site›. Make sure you are online and try again.* The apps are always named by their package name (the identity that was checked), never by the label. `error_caller_not_verified` stays unchanged, only as a safety net where no app or site can be named. The split: T18. Texts: §5.7. | — |
| M14 | **The app-check dialog shows the app's name.** `AndroidManifest.xml` declares one `<queries>` entry for the launcher intent (`MAIN` / `LAUNCHER`), with a comment that names its only purpose, so Android lets KeltKey read the label of an app that has a launcher icon ("PayPal", "Amazon Shopping" instead of `com.paypal.android.p2pmobile`, `com.amazon.mShop.android.shopping`). An app Android still hides is shown by its package name. The label is shown only, never stored or logged. Details: §5.5, T8. | — |
| M15 | **The dialog after saving a code is *Code saved* (C1).** After a code is saved from a QR code, a picture or a link, the dialog has the title *Code saved*. Then, for a picture, the delete reminder `picture_delete_code`; then, with an icon offer, the line *Also from this code:* and two checkboxes, both unticked because the dialog opens by itself: *Set the domain to ‹domain›* first (only when a domain can be set), then *Download the icon from ‹host›* (the picture's host or the site, unchanged). With an offer the buttons are *Skip* and an action button that follows the ticks: nothing ticked → *Apply*, disabled; only the domain → *Apply*; the icon ticked, with or without the domain → **Download**. *Skip* and back close the dialog and apply nothing; the code stays saved. An outside tap does nothing. Without an offer: the title, the reminder and a single *OK*, which alone closes it. What a tick does is unchanged. Texts: §6.3. | **totp-codes M48** as far as the dialog has no title, shows the heading *Site icon*, lists the download before the domain and has one *OK*; **totp-codes M42** as far as only *OK* closes the dialog (with an icon offer, *Skip* and back close it too) |

### Technical decisions

| # | Decision | Where |
|---|---|---|
| T1 | **The Snackbar marker is a counter in `app_settings`, compared with a registration counter:** `passkeys_added` (incremented by every registration) and `icon_snackbar_shown` (the `passkeys_added` value of the last Snackbar that ended). The Snackbar is due while `passkeys_added > icon_snackbar_shown`. Both absent = 0, so the update shows no Snackbar until a passkey is added. Counters, not a timestamp: no clock jumps, and a registration while the Snackbar is shown keeps it due. The key `icon_offer_answered` of earlier builds of this change is no longer read or written; a stored value stays unused in the file (no migration). | §3.1 |
| T2 | **The list lives in an activity-scoped `PasskeyIconOfferViewModel`**, so a rotation keeps a due Snackbar, an open dialog and its ticks. It observes the eligible passkeys (the live count and site list), holds the Snackbar's state, decides the Snackbar at every resume of `MainActivity`, opens the dialog only on *Show*, and holds the ticked sites while the dialog is open. Every way of closing the dialog drops it; only *Download* downloads. | §3.2 |
| T3 | **One download per ticked site in the list**, stored on every eligible passkey of that site. | §3.3 |
| T4 | **The confirmation of a tap lives in the detail screens; the view models refuse an unconfirmed refresh while the setting is on.** The detail screen owns the dialog state and its checkbox (`rememberSaveable`) and passes `confirmed` to the view model's `refreshIcon(entity, confirmed)`: `true` only from *Download* in the dialog. `refreshIcon` re-checks below the UI: while `confirmIconTapDownloads` is on, `confirmed = false` is refused and logged. | §4 |
| T5 | **The app-check permissions are a string set in their own SharedPreferences file `app_checks`**, one entry `<rpId>|<packageName>|<sha256 hex>` per permission, read and written by the pure `AppCheckPermissions` through a small storage interface. Reset clears the set. | §5.1 |
| T6 | **`CallerVerifier` owns the permission gate.** It is the only caller of `DigitalAssetLinks.verify`; `verifyNative` asks through an `AppCheckConsent` passed in by the activity, after the signer check and before the fetch. | §5.2 |
| T7 | **A declined app check is the new reason `AppCheckDeclined`**, mapped to `…DomException(NotAllowedError())` for create and get, with no error dialog and an INFO log line. `UserCancelled` keeps its mapping to the cancellation exceptions. | §5.3 |
| T8 | **The app name in the dialog is the sanitized application label, else the package name.** The manifest's only `<queries>` entry is the launcher intent of M14; no `QUERY_ALL_PACKAGES`. Android can still hide an app without a launcher activity, and then the package name is shown. | §5.5 |
| T9 | **The P3 dialog is a state of `ProviderStatusScreen`** (`ProviderStatus.AskAppCheck`), answered through a `CompletableDeferred<Boolean>`. Outside taps do not dismiss it; back answers *Cancel*. | §5.4 |
| T10 | **The shared User-Agent is `GENERIC_USER_AGENT` in the new file `net/UserAgent.kt`**; `DigitalAssetLinks` also sets `useCaches = false`. | §5.6 |
| T11 | **The *Edit domain* checkbox starts unticked each time the dialog opens** (`rememberSaveable`, so a rotation keeps it). No stored state, so no policy entry for it. | §6.2 |
| T12 | **Saving the unchanged domain writes nothing**, so the icon stays; a tick then downloads it again. | §6.2 |
| T13 | **The two Settings sections of M5 have their own expansion flags.** `iconsExplained` and `appChecksExplained` replace `networkExplained`; the row *Passkeys without a site icon* is one private composable `IconsMissingRow` at the end of the *Site icons* explanation. *Reset* needs no confirmation (it only makes apps ask again). | §7 |
| T14 | **`app_privacy_phone_settings` names the new stored states** (the confirmation setting, the app-check permissions and the Snackbar marker), so the policy's list of stored data stays complete. | §8.3 |
| T15 | **New UI keys form one group at the end of every `strings.xml`**; the policy keys stand in display order in the privacy group: the four `app_privacy_controller_*` keys directly before `app_privacy_changes_heading`, and `app_privacy_network_icons_heading`, `app_privacy_network_icons`, `app_privacy_network_icons_tap`, `app_privacy_network_icons_list`, `app_privacy_network_icons_code` and `app_privacy_network_icons_where` before `app_privacy_network_assetlinks_heading`; the four new error texts go into the error group after `error_caller_not_verified`. | §8.1 |
| T16 | **Unit tests only for pure logic:** the Snackbar marker, the site list and the count, the *All* state and its toggle, the action button of *Code saved*, the permission keying and storage, the label sanitizing, the choice of the error text; `PrivacyPolicyTest` follows the new order, pins the `LIST_ITEM` texts and checks the list's five keys in every folder. | §11 |
| T17 | **The attestation default is only the getter's default value:** `getBoolean(KEY_SEND_ATTESTATION, false)`. An absent key reads off, a stored value is read as stored, and nothing is written at start. No unit test for it (`AppSettings` is framework code); device check 277 pins it. | §13 |
| T18 | **The error text follows from a `Refusal` the exception carries.** `AuthenticatorException` gets one optional value `refusal: Refusal?`, a sealed interface with one class per refusal of M13, each holding exactly what its text names: `UntrustedBrowser(packageName)` and `SeveralSigners(packageName)` (both with `CallerNotVerified`), `OriginOutsideSite(host, rpId)` (`OriginMismatch`), `AppNotLinked(packageName, rpId)` (`CallerNotVerified`) and `AppListUnavailable(rpId)` (`AssetLinksUnavailable`). `CallerVerifier` sets the first three, `DigitalAssetLinks` the last two. `ProviderErrors.message(e)` returns the refusal's text when one is set, and `error_caller_not_verified` for `CallerNotVerified` and `OriginMismatch` without one: an allowlist that Android cannot read, an origin that cannot be parsed or is not HTTPS (no reliable host to name), and a verified site that differs from the chosen passkey's site. No new `Reason`, so the Credential Manager mapping and the log levels stay as they are. | §5.7 |
| T19 | **One `SnackbarHostState` in `MainActivity` for the three main views.** It is created above the screen switch and passed to `CredentialsRoute`, `CodesRoute` and `SettingsScreen`, and only the three main views draw it: `CredentialListScreen`, `CodeListScreen` and `SettingsScreen`, with the new `KeltKeySnackbarHost`, which adds swipe-to-dismiss. The icon Snackbar and the Codes list's messages queue in it as Material queues them. `CodesRoute` keeps its own state for its add, check, result and import screens; a Codes message goes to the state of the screen shown when it is posted. No other screen draws the shared state, so the icon Snackbar waits there, its time-out paused, without any wiring. | §3.4 |
| T20 | **The policy's list is one key per item, drawn by a new `PolicyStyle.LIST_ITEM`.** `PolicyStyle` becomes `PARAGRAPH, SUBHEADING, LIST_ITEM, UPDATED`; a `LIST_ITEM` is a `Row`: a filled dot (a `Box` with `CircleShape`, no text and no semantics) in a fixed marker column, then the text with `Modifier.weight(1f)`, so wrapped lines align under the text (hanging indent) and the row mirrors on right-to-left locales. The marker is drawn by the renderer only; no string holds a marker or a `\n`, and nothing parses a string. **Items end without final punctuation** (§8.3's character set) in every language, also on the last item; an item starts as its folder's grammar needs (in English and German lowercase, continuing the lead-in). The closing sentence is a `PARAGRAPH` of its own, so the list needs no closing punctuation. On the website these keys map to keltweb's existing blocks (`gen/pages.mjs`): a `p` for the lead-in, its `ul` helper with one `li` per item key, and a `p` for the closing sentence; its `checkFragment` allows no list markup inside a text, so a single string could only become `<br>` lines. `PrivacyPolicyTest` checks the items in every folder. | §8.3 |
| T21 | **The action button of *Code saved* follows one pure rule,** `afterSaveAction(download, setDomain)` in `ui/codes/IconOffer.kt`, returning `APPLY_DISABLED`, `APPLY` or `DOWNLOAD` (M15), so the rule is unit-tested; *Edit domain* reads *Download* exactly while `download && host != null`, the value its *Save* already passes. | §6.2, §6.3 |

## 1. Overview

KeltKey makes HTTPS requests in two classes only: the Digital Asset Links check of a native caller
(`verification/DigitalAssetLinks.kt`) and site icons (`favicon/UrlConnectionHttpsGetter.kt`, driven by
`FaviconService`). These are the only two `openConnection` calls in the app. The triggers before this change:

| # | Trigger | Contacted | After this change |
|---|---|---|---|
| P1 | Passkey created (`Authenticator.completeRegistration` → `FaviconService.fetchAfterRegistration`) | site favicon | removed; one list of missing site icons behind a Snackbar when `MainActivity` resumes and in Settings (M1, M2, M5) |
| P2 | Tap on a passkey's icon on its details (`CredentialListViewModel.refreshIcon`) | site favicon | after *Download* in the confirmation dialog, or at once while *Confirm before downloading a site icon* is off (M3) |
| P3 | Native caller (`CallerVerifier.verifyNative` → `DigitalAssetLinks.verify`) | `https://<rpId>/.well-known/assetlinks.json` | needs a permission per (site, app) (M4) |
| C1 | `AfterSaveDialog` ticks (`FaviconService.applyCodeIconOffer`) | favicon or QR picture host | unchanged trigger; the dialog becomes *Code saved* (M12, M15) |
| C2 | Typed code saved with a domain (`MainActivity.fetchTypedIcon`) | domain favicon | removed (M7) |
| C3 | *Edit domain* saved (`CodesViewModel.setDomain` → `fetchOnce`) | domain favicon | only with the dialog's tick, whose button then reads *Download* (M7) |
| C4 | Tap on a code's icon on its details (`CodesViewModel.refreshIcon`) | domain favicon | as P2 (M3) |

The same change turns the default of *Send attestation when a site asks for it* to off (M11, §13); it makes no
request itself, but decides what a site receives without the user's choice.

**Technology stack (locked):** the app's own. Kotlin, Jetpack Compose with Material 3 (Compose BOM `2026.09.00`),
`androidx.credentials` provider APIs, Room (unchanged schema), SharedPreferences for the new state,
`HttpsURLConnection` (unchanged transport), kotlinx.coroutines, AGP 9.4.1, JVM unit tests with JUnit 4. No new
dependency, no new permission, no schema change, no migration.

## 2. Files

| File | Change |
|---|---|
| `authenticator/Authenticator.kt` | `favicons` parameter and `startFaviconFetch` removed; `settings.notePasskeyAdded()` after the commit (§3.1); the comment on `icon = null` (§9) |
| `favicon/FaviconService.kt` | `fetchAfterRegistration` and the label `REGISTRATION` removed; KDoc names the remaining triggers (§9) |
| `favicon/UrlConnectionHttpsGetter.kt` | uses `GENERIC_USER_AGENT`; its private `USER_AGENT` removed |
| `net/UserAgent.kt` (new) | `const val GENERIC_USER_AGENT = "Dalvik/2.1.0 (Linux; U; Android)"` (T10) |
| `verification/DigitalAssetLinks.kt` | User-Agent, `useCaches = false`, an INFO line on success (§5.6); `AppNotLinked` / `AppListUnavailable` on its exceptions (§5.7, T18) |
| `verification/AppCheckPermissions.kt` (new, pure) | `AppCheckKey`, `AppCheckStorage`, `AppCheckPermissions` (§5.1) |
| `verification/AppCheckStore.kt` (new) | `SharedPreferencesAppCheckStorage` over the file `app_checks` |
| `verification/CallerVerifier.kt` | `AppCheckConsent`; permission gate in `verifyNative` (§5.2); `UntrustedBrowser`, `SeveralSigners` and `OriginOutsideSite` on its refusals (§5.7, T18) |
| `authenticator/AuthenticatorException.kt` | `Reason.AppCheckDeclined` (T7); the sealed `Refusal` and the optional `refusal` (T18) |
| `provider/ProviderErrors.kt` | mapping, message and log level of `AppCheckDeclined`; `message(e)` returns an `ErrorText` with its arguments (§5.7) |
| `provider/ProviderStatusScreen.kt` | `ProviderStatus.AskAppCheck` and its dialog with the placeholders of §5.4 |
| `provider/AppCheckPrompt.kt` (new) | `askAppCheck(...)` and `appLabel(context, packageName)`, shared by both activities; KDoc of `appLabel` names the `<queries>` entry (§5.4, §5.5) |
| `provider/AppLabel.kt` (new, pure) | `sanitizeAppLabel(raw, fallback)` (§5.5) |
| `provider/CreatePasskeyActivity.kt`, `provider/GetPasskeyActivity.kt` | pass the consent to `callerVerifier.verify`; format the error text with its arguments (§5.7) |
| `AppContainer.kt` | `appCheckPermissions`; `CallerVerifier(allowlist, assetLinks, appCheckPermissions)`; `Authenticator(…)` without `faviconService` |
| `data/AppSettings.kt` | `confirmIconTapDownloads`, `passkeysAdded`, `iconSnackbarShown`, `notePasskeyAdded()` (§3.1, §4.1); `sendAttestation` defaults to off, class and property KDoc (§13) |
| `ui/credentials/PasskeyIconOffer.kt` (new, pure) | `OfferCandidate`, `OfferSite`, `AllState`, `snackbarDue`, `iconOfferSites`, `missingCount`, `allState`, `toggleAll`, `toggleSite` (§3.3) |
| `ui/credentials/PasskeyIconOfferViewModel.kt` (new) | the eligible passkeys, the Snackbar, the dialog with its ticked sites, the download (§3.2) |
| `ui/credentials/PasskeyIconOfferDialog.kt` (new) | the P1 dialog *Missing site icons* (§3.4) |
| `ui/KeltKeySnackbarHost.kt` (new) | `KeltKeySnackbarHost(state)`: `SnackbarHost` with swipe-to-dismiss (§3.4, T19) |
| `ui/credentials/IconTapDialog.kt` (new) | the P2/C4 dialog *Confirm download* with its checkbox, used by both detail screens (§4.2) |
| `ui/credentials/CredentialDetailScreen.kt`, `ui/credentials/CredentialsRoute.kt` | `confirmIconTaps` and `onSkipIconTapConfirmation` replace `iconTapDownloads` and `onAllowIconTaps`; `onRefreshIcon(confirmed)`; the dialog (§4.3); `CredentialsRoute` passes `snackbarHostState` to the list (T19) |
| `ui/credentials/CredentialListScreen.kt` | `snackbarHostState` parameter, drawn with `KeltKeySnackbarHost` (T19) |
| `ui/codes/CodeDetailScreen.kt`, `ui/codes/CodesRoute.kt` | the same, and the domain dialog's `download` flag (§4.3, §6.2); `CodesRoute` takes the shared `snackbarHostState` for the list, keeps its own state as `addSnackbarHostState` for the add, check, result and import screens, and posts each message through `showMessage` (§3.4, T19) |
| `ui/codes/CodeListScreen.kt`, `CheckScreen.kt`, `TextScreen.kt`, `CameraScreen.kt`, `ImportScreen.kt`, `ResultScreen.kt` | `SnackbarHost(…)` becomes `KeltKeySnackbarHost(…)`; `CodeListScreen` gets the shared state, the others the route's own (T19) |
| `ui/codes/AfterSaveDialog.kt` | the dialog *Code saved*: title, the line *Also from this code:*, the domain checkbox before the download checkbox (always `icon_offer_download_of` with `offer.iconHost`), *Skip* and the action button; its KDoc (§6.3) |
| `ui/credentials/CredentialListViewModel.kt`, `ui/codes/CodesViewModel.kt` | `confirmIconTaps: () -> Boolean` replaces `iconTapsAllowed`; `refreshIcon(entity, confirmed)` with its refusal; `setDomain(entity, input, download)` (§4.4, §6.2) |
| `ui/codes/DomainDialog.kt` | the checkbox and the action button that follows it; its KDoc (§6.2) |
| `ui/codes/AddCodeViewModel.kt` | `onSaved` parameter removed (§6.1) |
| `ui/codes/IconOffer.kt` | `AfterSaveAction` and `afterSaveAction` (§6.3, T21); KDoc of `iconOffer` (§9) |
| `ui/MainActivity.kt` | `fetchTypedIcon` removed; the list's view model and its KDoc, the shared `SnackbarHostState`, the Snackbar and the dialog; the new state and Settings wiring (§3, §4, §7); the `sendAttestation` mirror starts as `false` (§13) |
| `ui/settings/SettingsScreen.kt` | sections *Site icons* and *App checks*; `snackbarHostState` drawn with `KeltKeySnackbarHost` (§7, T19) |
| `ui/onboarding/PrivacyPolicy.kt` | `POLICY_SECTIONS`: *Network connections* with *Site icons* (lead-in, three `LIST_ITEM` texts, closing paragraph) before *Checking an app* and without `app_privacy_network_site`; *How KeltKey handles passkeys* without `app_privacy_passkeys_app_name`; the section *Responsibility under the GDPR* before *Changes* (§8.2, §8.3); `PolicyStyle.LIST_ITEM` and the private `PolicyListItem` (§8.3, T20) |
| `AndroidManifest.xml` | the `INTERNET` comment (§9); the `<queries>` entry with its comment (§5.5, M14) |
| `res/values*/strings.xml` (35 folders + default) | §8 |
| `i18n/TRANSLATION_KEYS.md` | §8.4 |
| tests | §11 |
| `README.md`, `TECHNICAL.md`, `TESTS.md` | §9 |

## 3. P1: no fetch after registration; the list of missing site icons

### 3.1 Marker (`AppSettings`, T1)

```kotlin
/** Every successful registration (network-on-request T1). Default 0; an unreadable value counts as 0. */
val passkeysAdded: Long
/** The Snackbar marker (T1): the passkeysAdded value of the last Snackbar that ended. Default 0; unreadable counts as 0. */
var iconSnackbarShown: Long
/** Increments passkeysAdded under a lock, written with apply(). Never throws. */
fun notePasskeyAdded()
```

Keys `passkeys_added` and `icon_snackbar_shown` in the existing file `app_settings` (the provider and the app share
one process, so `Authenticator` and `MainActivity` see the same `SharedPreferences` instance). `notePasskeyAdded`
reads and writes inside `synchronized(lock)` and writes with `apply()`: the in-memory value changes at once, so two
registrations on different threads both count, and the disk write happens in the background without delaying the
registration. A `ClassCastException` on read is logged at WARN and counts as 0. The marker is written with
`commit()` (on `Dispatchers.IO`, §3.2); a failed commit is logged at WARN ("AppSettings: cannot save
icon_snackbar_shown") and is not retried. `iconOfferAnswered` and its key `icon_offer_answered` are removed from
`AppSettings`; nothing reads, writes or deletes a value an earlier build stored (T1).

`Authenticator.completeRegistration` calls `settings.notePasskeyAdded()` where it called `startFaviconFetch`: after
the row's transaction committed and the JSON was built. The call is wrapped in `try { … } catch (e: Exception)`
with a WARN log, so it can never fail or delay a registration (R1.2). The row's `icon = null` comment points to M2
(§9). `Authenticator` loses its `favicons` constructor parameter; `AppContainer` stops passing it.

### 3.2 `PasskeyIconOfferViewModel` (T2)

Activity-scoped (`by viewModels` in `MainActivity`, as `codesVm`), constructed with `repository`, `keyStore`,
`settings`, `faviconService`.

```kotlin
/** An open list: its sites, fixed when it opened, and the rpIds ticked now. */
class PasskeyIconOffer(val sites: List<OfferSite>, val selected: Set<String>)
val sites: StateFlow<List<OfferSite>?>   // the eligible passkeys' sites; null until first read
val snackbar: StateFlow<Long?>           // the passkeysAdded value of a due Snackbar
val offer: StateFlow<PasskeyIconOffer?>  // the open dialog
fun resumed()                            // every MainActivity.onResume
fun snackbarEnded(added: Long)           // time-out, swipe or Show
fun open()                               // Show (Snackbar or Settings)
fun toggleSite(rpId: String)             // a site's row
fun toggleAll()                          // the row All
fun download()                           // Download (n)
fun dismiss()                            // Cancel, back or an outside tap
```

- `sites`: `combine(repository.observeAll(), refreshes) { rows, _ -> iconOfferSites(rows.map(::candidate)) }`
  with `flowOn(Dispatchers.IO)`, `catch { Log.w(TAG, "Passkey icon offer: cannot read passkeys", it);
  emit(emptyList()) }` and `stateIn(viewModelScope, SharingStarted.Eagerly, null)`. `candidate` maps a row to
  `OfferCandidate(credentialId, rpId, hasIcon = icon != null, inTrash = deletedAt != null, hasKey =
  keyStore.containsAlias(keystoreAlias))`. `refreshes` is a `MutableStateFlow(0)` that `resumed()` increments, so a
  Keystore key lost while KeltKey was in the background is noticed at the next `onResume`. Every Room emission
  (a new passkey, a stored icon, a trash move) recomputes the list, so the Settings count is always current.
- `resumed()`: on `Dispatchers.IO`. Increments `refreshes`. Returns if `snackbar.value != null` (a Snackbar is
  already shown or waiting, for example after a rotation). Reads `added = settings.passkeysAdded`; returns unless
  `snackbarDue(added, settings.iconSnackbarShown)`. Awaits `sites.filterNotNull().first()`; an empty list sets
  nothing and writes nothing, so the Snackbar stays due for a later resume. Otherwise `snackbar.value = added`. Any
  exception is logged at WARN ("Passkey icon offer: check failed") and shows nothing.
- `snackbarEnded(added)`: `snackbar.value = null`, then on `Dispatchers.IO`, if `settings.iconSnackbarShown <
  added`, writes `settings.iconSnackbarShown = added`. Logs INFO "Passkey icon offer: snackbar ended".
- `open()`: on `Dispatchers.IO`. Returns if a dialog is open. Awaits `sites.filterNotNull().first()`. An empty list
  logs INFO "Passkey icon offer: nothing to show" and opens nothing. Otherwise `offer.value =
  PasskeyIconOffer(sites, sites.map { it.rpId }.toSet())`: every site ticked (M2). Logs INFO "Passkey icon offer:
  opened (n sites)". Any exception is logged at WARN ("Passkey icon offer: open failed").
- `toggleSite(rpId)` and `toggleAll()`: on the main thread, `offer.update { it?.let { o ->
  PasskeyIconOffer(o.sites, toggleSite(o.selected, rpId)) } }`, and with `toggleAll(o.sites, o.selected)`
  likewise (§3.3). `toggleSite` first checks that `rpId` is one of `o.sites`; any other rpId changes nothing.
- `download()`: takes the offer (returns if none) and sets `offer.value = null`; returns if `selected` is empty (the
  button is disabled then, so this only guards). Logs INFO "Passkey icon offer: download (k of n sites)". Then in
  `viewModelScope` on `Dispatchers.IO`, for each site of `sites` whose rpId is in `selected`, in list order,
  `faviconService.fetchOnce(site.rpId, site.credentialIds.first(), "Favicon offer") { png ->
  site.credentialIds.sumOf { repository.setIcon(it, png) } }` (T3). `fetchOnce` returns at once and logs each
  outcome as today; a failed download stores nothing and shows nothing (favicon-manual-refresh M5 holds for this
  path too), so such a passkey stays in `sites` and in the Settings count.
- `dismiss()`: `offer.value = null`, nothing written. Logs INFO "Passkey icon offer: closed (n sites)".

Nothing in the dialog writes a preference: the ticks live only in `offer`, and every closing drops them, so the
next *Show* starts with every site ticked again. The dialog leaves the Snackbar and its marker alone (M2): a Snackbar
that is still shown or waiting stays until it ends, and its *Show* then opens the list of whatever passkeys still
have no icon, or nothing. `MainActivity.onResume` calls `iconOfferVm.resumed()`; `onCreate` calls nothing of the
list, because `onResume` follows it. A rotation keeps the view model, a due Snackbar, an open dialog and its ticks;
a process death drops them, and the Snackbar is due again at the next resume.

### 3.3 Pure rules (`ui/credentials/PasskeyIconOffer.kt`)

```kotlin
class OfferCandidate(val credentialId: String, val rpId: String, val hasIcon: Boolean, val inTrash: Boolean, val hasKey: Boolean)
class OfferSite(val rpId: String, val credentialIds: List<String>)
/** The state of the row All: every site ticked, none, or some (M2). */
enum class AllState { ALL, NONE, SOME }
fun snackbarDue(added: Long, snackbarShown: Long): Boolean = added > snackbarShown
/** Eligible = !inTrash && hasKey && !hasIcon; one OfferSite per rpId, sorted by rpId; ids in input order. */
fun iconOfferSites(candidates: List<OfferCandidate>): List<OfferSite>
/** The number of eligible passkeys: the Settings count (M5). */
fun missingCount(sites: List<OfferSite>): Int = sites.sumOf { it.credentialIds.size }
/** ALL if every rpId of [sites] is in [selected], NONE if none is, else SOME. Only the rpIds of [sites] count. */
fun allState(sites: List<OfferSite>, selected: Set<String>): AllState
/** A tap on All: from ALL every site is cleared (empty set); from NONE or SOME every site of [sites] is ticked. */
fun toggleAll(sites: List<OfferSite>, selected: Set<String>): Set<String>
/** A tap on a site's row: [rpId] removed if ticked, added if not. */
fun toggleSite(selected: Set<String>, rpId: String): Set<String>
```

No `android.*` import. The rpIds are stored, validated values (on-device-passkeys §7), so they are shown and
contacted as they are.

### 3.4 Snackbar and dialog (T19)

**Host.** `MainActivity` creates `val snackbarHostState = remember { SnackbarHostState() }` in `setContent`, above
the screen switch, and passes it to `CredentialsRoute` (on to `CredentialListScreen`), `CodesRoute` (on to
`CodeListScreen`) and `SettingsScreen`. Only these three main views draw it. Every `Scaffold` that has a
`snackbarHost` draws `KeltKeySnackbarHost(state)` (`ui/KeltKeySnackbarHost.kt`) with its state:

```kotlin
@Composable
fun KeltKeySnackbarHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(state, modifier) { data ->
        key(data) {
            SwipeToDismissBox(rememberSwipeToDismissBoxState(), backgroundContent = {}, onDismiss = { data.dismiss() }) {
                Snackbar(data)
            }
        }
    }
}
```

(`SwipeToDismissBox` with `onDismiss`, Material 3 1.4.0 of the locked BOM.) No other screen draws the shared state:
the detail screens draw no host, the Info page, the gates and the setup step have none, and the Codes add, check,
result and import screens draw the route's own state (below). A Snackbar of the shared state therefore stays
invisible there. Material's `SnackbarHost` runs the time-out, so the time-out is paused while no host draws the
Snackbar and starts again when a main view shows it.

**Codes messages.** `CodesRoute` keeps its own state, renamed `addSnackbarHostState = remember { SnackbarHostState() }`,
for `TextScreen`, `CameraScreen`, `CheckScreen`, `ImportScreen` and `ResultScreen`, and passes the shared state to
`CodeListScreen`. Its two `showSnackbar` calls go through one local `showMessage(text)`, which reads `screen` when it
posts: on an add screen (`screen in ADD_SCREENS`) it shows the text in `addSnackbarHostState` in a job of the route's
`scope` that it adds to `addMessages = remember { mutableListOf<Job>() }`; otherwise it shows it in the shared state.
Neither dismisses anything, so a Codes message on the list queues behind a shown icon Snackbar, and the reverse, as
Material queues them. A message that ends the adding (`toList`) sets `screen = CodesScreen.LIST` before
`showMessage`, so it goes to the list as today. The add-screen messages are cancelled when the add screens are left:

```kotlin
val inAdd = screen in ADD_SCREENS
LaunchedEffect(inAdd) {
    // Runs on entering and on leaving (and at the first composition); only leaving cancels.
    if (!inAdd) { addMessages.forEach { it.cancel() }; addMessages.clear() }
}
// in showMessage, on an add screen:
addMessages += scope.launch { addSnackbarHostState.showSnackbar(text, duration = SnackbarDuration.Long) }
```

A cancelled `showSnackbar` removes its Snackbar, so no add-screen message waits, undrawn, in a state no screen shows.
Leaving the Codes tab cancels the route's scope, and with it every Codes message, as today.

**Snackbar.** In `setContent`, beside `snackbarHostState` and outside the screen switch:

```kotlin
val snackbarDue by iconOfferVm.snackbar.collectAsStateWithLifecycle()
val snackbarText = stringResource(R.string.passkey_icons_snackbar)
val showLabel = stringResource(R.string.passkey_icons_show)
LaunchedEffect(snackbarDue) {
    val added = snackbarDue ?: return@LaunchedEffect
    val result = snackbarHostState.showSnackbar(snackbarText, actionLabel = showLabel, duration = SnackbarDuration.Long)
    // Both only launch in viewModelScope, so the effect's cancellation by the cleared snackbar cannot cut them off.
    if (result == SnackbarResult.ActionPerformed) iconOfferVm.open()
    iconOfferVm.snackbarEnded(added)
}
```

`resumed()` sets `snackbar` at a resume (§3.2), so the Snackbar is decided at every resume of `MainActivity` and
needs only the two conditions of M2. `showSnackbar` returns on time-out, swipe (`data.dismiss()`) and the action;
each ends the Snackbar (M2). Only the activity's destruction cancels the effect: after a rotation the new activity
shows the Snackbar again because `snackbar` is still set; after the activity finishes (for example with back), the
view model is cleared and the Snackbar is due again at the next resume. Neither calls `snackbarEnded`. The Snackbar
has no dismiss icon (`withDismissAction = false`); with TalkBack, `SnackbarHost` stretches the time-out to Android's
recommended accessibility time-out. The Settings tab's red dot is untouched (M2).

**Dialog (`PasskeyIconOfferDialog(offer, onToggleSite, onToggleAll, onDownload, onDismiss)`).** Composed in
`AppScreen.MAIN`, above the `when (shown)` switch, while `offer != null` only: no other condition (no wait for a
received code, an import or the after-save dialog). Only *Show* opens it, which the user taps on a main view, so it
opens over a main view; it is modal and stays until closed, also if a received code opens a Codes screen behind it.
An `AlertDialog` like the other dialogs of the app (title slot, text slot, two `TextButton`s):

- title `passkey_icons_offer_title`;
- text: a `Column` with `passkey_icons_offer_body`; then, only with two or more sites, the row *All*; then the site
  rows in a `Column` with `heightIn(max = 320.dp)` and `verticalScroll`, so *All* stays above the scrolling rows;
- the row *All*: `Modifier.fillMaxWidth().triStateToggleable(state, role = Role.Checkbox, onClick = onToggleAll)`
  holding `TriStateCheckbox(state, onClick = null)` and `Text(passkey_icons_offer_all)`, with `state` mapped from
  `allState(offer.sites, offer.selected)` (`ALL` → `On`, `NONE` → `Off`, `SOME` → `Indeterminate`);
- a site row: `Modifier.fillMaxWidth().toggleable(rpId in selected, role = Role.Checkbox, onValueChange = {
  onToggleSite(rpId) })` holding `Checkbox(checked, onCheckedChange = null)` and the label: `site.rpId` for one
  passkey, else `pluralStringResource(R.plurals.passkey_icons_offer_site, n, site.rpId, n)` with `n =
  site.credentialIds.size`. The row is one toggleable element, so TalkBack reads it as one checkbox with its label
  and state ("webauthn.io (4 passkeys), checkbox, checked"); there is no separate content description;
- `confirmButton`: `TextButton(onClick = onDownload, enabled = k > 0)` with `download_count` (`%d` = k, the number
  of ticked sites) while k > 0, else `download`;
- `dismissButton`: `TextButton` `cancel` → `onDismiss`; `onDismissRequest` (back, outside tap) → `onDismiss`.

`MainActivity` passes `iconOfferVm::toggleSite`, `::toggleAll`, `::download` and `::dismiss`.

| Key | English | German |
|---|---|---|
| `passkey_icons_snackbar` | New passkeys without a site icon | Neue Passkeys ohne Website-Symbol |
| `passkey_icons_show` | Show | Anzeigen |
| `passkey_icons_offer_title` (changed) | Missing site icons | Fehlende Website-Symbole |
| `passkey_icons_offer_body` (changed) | Select sites to download from: | Wähle die Websites aus, von denen du herunterladen möchtest: |
| `passkey_icons_offer_all` (new) | All | Alle |
| `passkey_icons_offer_site` (new, plurals) | one: %1$s (%2$d passkey) · other: %1$s (%2$d passkeys) | one: %1$s (%2$d Passkey) · other: %1$s (%2$d Passkeys) |
| `download` (new) | Download | Herunterladen |
| `download_count` (new) | Download (%d) | Herunterladen (%d) |
| `cancel` | Cancel | Abbrechen |

`passkey_icons_show` is both the Snackbar's action and the Settings button (§7). `download` and `download_count` are
shared: `download` is the button of this dialog at 0, of the tap dialog (§4.2), of *Code saved* and of *Edit domain*
(§6); `download_count` is this dialog's only. `passkey_icons_offer_site` is shown only with two or more passkeys,
but every folder gives every quantity its language needs, because a language's `one` can cover numbers above 1. The
keys `passkey_icons_offer_hint` and `passkey_icons_offer_download` are removed from every folder;
`passkey_icons_offer_skip` is renamed `after_save_skip` (§6.3).

## 4. P2/C4: icon taps

### 4.1 Setting (`AppSettings`)

```kotlin
/** Confirm before downloading a site icon (network-on-request M3). Default on; an unreadable value counts as on. */
var confirmIconTapDownloads: Boolean
```

Key `confirm_icon_tap_downloads` in `app_settings`, default `true`, written with `commit()`; a failed write is logged
at WARN. A `ClassCastException` on read counts as on (the side that asks) with a WARN log. `iconTapDownloads` and its
key `icon_tap_downloads` are removed from `AppSettings`; a value an earlier build stored is never read (M3).
`MainActivity` mirrors the setting in `private var confirmIconTapDownloads by mutableStateOf(true)`, read in
`onCreate`, like `sendAttestation`. Two writers update both the preference and the mirror: the Settings switch (§7)
and *Download* with the ticked box (§4.3), through one `updateConfirmIconTapDownloads(on)` in `MainActivity` that
also logs "Settings: icon tap confirmation turned on/off" at INFO.

### 4.2 Dialog (`IconTapDialog(host, onDownload, onDismiss)`)

`onDownload: (skipConfirmation: Boolean) -> Unit`. An `AlertDialog` like the other dialogs:

- title `icon_tap_title`;
- text: a `Column` with `icon_tap_body` (`%1$s` = `host`) and, 12 dp below, the checkbox row: `var skip by
  rememberSaveable { mutableStateOf(false) }`, `Modifier.fillMaxWidth().toggleable(skip, role = Role.Checkbox,
  onValueChange = { skip = it })` holding `Checkbox(skip, onCheckedChange = null)` and `Text(icon_tap_skip_confirmation)`,
  as the checkbox rows of `AfterSaveDialog`, so TalkBack reads one checkbox;
- `confirmButton` `download` → `onDownload(skip)`; `dismissButton` `cancel` → `onDismiss`; `onDismissRequest` (back,
  outside tap) → `onDismiss`.

The checkbox is unticked each time the dialog opens: the dialog leaves the composition when it closes, and its
`rememberSaveable` state with it; a rotation keeps the tick.

| Key | English | German |
|---|---|---|
| `icon_tap_title` (changed) | Confirm download | Herunterladen bestätigen |
| `icon_tap_body` (changed) | From %1$s | Von %1$s |
| `icon_tap_skip_confirmation` (new) | Skip this confirmation on future icon taps | Diese Bestätigung beim künftigen Tippen auf ein Symbol überspringen |
| `download` | Download | Herunterladen |
| `cancel` | Cancel | Abbrechen |

`%1$s` of `icon_tap_body` is a domain (`webauthn.io`), unquoted. `allow` stays for the app-check dialog (§5.4) only.

### 4.3 Detail screens (T4)

In `CredentialDetailScreen`, `CodeDetailScreen`, `CredentialsRoute` and `CodesRoute`, `confirmIconTaps: Boolean` and
`onSkipIconTapConfirmation: () -> Unit` replace the existing `iconTapDownloads` and `onAllowIconTaps` (no parameter of
the old names remains), and `onRefreshIcon` becomes `(confirmed: Boolean) -> Unit`, passed through `CredentialsRoute`
and `CodesRoute` from `MainActivity` (`confirmIconTapDownloads`, `{ updateConfirmIconTapDownloads(false) }`, and
`{ e, confirmed -> vm.refreshIcon(e, confirmed) }`). Each screen holds
`var askIconTap by rememberSaveable { mutableStateOf(false) }` and builds its `IconAction.Refresh` with

```kotlin
onClick = { if (confirmIconTaps) askIconTap = true else onRefreshIcon(false) }
```

While `askIconTap`, it shows `IconTapDialog(host, onDownload = { skip -> askIconTap = false; if (skip)
onSkipIconTapConfirmation(); onRefreshIcon(true) }, onDismiss = { askIconTap = false })`. `host` is the passkey's
`rpId` or the code's `domain`: the host `refreshIcon` contacts. Where `IconAction.None` applies today (broken entry,
code without domain) nothing changes: there is no tap.

### 4.4 View models (T4)

In `CredentialListViewModel` and `CodesViewModel`, the constructor parameter `confirmIconTaps: () -> Boolean` replaces
the existing `iconTapsAllowed: () -> Boolean` (`MainActivity` passes `{ container.settings.confirmIconTapDownloads }`).
`refreshIcon(entity, confirmed: Boolean)` starts with

```kotlin
if (confirmIconTaps() && !confirmed) { Log.w(TAG, "icon refresh refused: not confirmed"); return }
```

before it touches `_refreshing`; this line replaces the old refusal ("downloads by tap are off"). This is the layer
that owns "no tap download without a confirmation while the setting is on", because it is the only caller of `FaviconService.refresh`; the UI decides whether to ask, and every
caller has to state whether the user confirmed.

## 5. P3: app checks

### 5.1 Permissions (`verification/AppCheckPermissions.kt`, T5)

```kotlin
class AppCheckKey(val rpId: String, val packageName: String, val certSha256: ByteArray) {
    /** "<rpId>|<packageName>|<64 lowercase hex>", or null if a part is unusable (see below). */
    fun encode(): String?
}
interface AppCheckStorage {
    /** The stored entries; null if unreadable. */
    fun read(): Set<String>?
    /** Replaces the stored entries; false if the write failed. */
    fun write(entries: Set<String>): Boolean
}
class AppCheckPermissions(private val storage: AppCheckStorage) {
    fun isAllowed(key: AppCheckKey): Boolean
    /** Returns false if not stored (unusable key or failed write). */
    fun allow(key: AppCheckKey): Boolean
    fun count(): Int
    fun reset(): Boolean
}
```

Validation inside `encode`: `rpId` matches `[a-z0-9.-]{1,253}` (it is already `RpIdValidator`-checked; this is a
second, local guard for the separator); `packageName` matches `[A-Za-z0-9_.]{1,255}` (Android's package-name
alphabet); `certSha256.size == 32`. Anything else gives null: `isAllowed` is false and `allow` stores nothing, so such
a caller is asked on every request (fail closed). Every method runs under one `synchronized` lock and copies the set
before changing it. `read() == null` (a `ClassCastException` in the adapter) counts as empty: `isAllowed` false,
`count` 0, with a WARN log in the adapter.

`SharedPreferencesAppCheckStorage` (`verification/AppCheckStore.kt`) uses the file `app_checks`, key `allowed`
(`getStringSet`, `putStringSet` with a new `HashSet`, `commit()`); `reset` writes the empty set. The file is
excluded from backup like every file (`allowBackup="false"`). `AppContainer` exposes
`val appCheckPermissions: AppCheckPermissions by lazy { … }`.

### 5.2 Gate in `CallerVerifier` (T6)

```kotlin
/** Asks the user whether KeltKey may check [packageName] with [rpId] (network-on-request M4). */
fun interface AppCheckConsent { suspend fun ask(rpId: String, packageName: String): Boolean }

class CallerVerifier(allowlist, assetLinks, private val permissions: AppCheckPermissions)
suspend fun verify(info, rawRpId, type, challenge, requestClientDataHash, consent: AppCheckConsent): VerifiedClient
```

`verifyNative`, in this order: rpId required (unchanged) → exactly one signer (unchanged) → `certSha256` (unchanged)
→ `key = AppCheckKey(rpId, info.packageName, certSha256)`; if `!permissions.isAllowed(key)`:

1. log INFO "CallerVerifier: asking to check <package> for <rpId>",
2. `if (!consent.ask(rpId, info.packageName)) throw AuthenticatorException(Reason.AppCheckDeclined, "app check declined")`,
3. `if (!permissions.allow(key)) Log.w(TAG, "CallerVerifier: app check permission not saved")` and continue: the
   user allowed this request. After a failed commit the permission holds in memory until the process ends, then the
   user is asked again; with an unusable key the user is asked every time,

→ `assetLinks.verify(rpId, info.packageName, certSha256)` (unchanged, every time). The permission is stored before
the fetch, so an offline failure does not make the user answer again on the retry. The privileged path does not
take part. `CallerVerifier` stays the only caller of `DigitalAssetLinks.verify`, so the invariant "no app check
without a permission" has one owner.

### 5.3 Declined (T7)

`Reason.AppCheckDeclined` is added to `AuthenticatorException.Reason`. `ProviderErrors`:

- `toCreateException` → `CreatePublicKeyCredentialDomException(NotAllowedError())`,
- `toGetException` → `GetPublicKeyCredentialDomException(NotAllowedError())`,
- `message` → `null` (no error dialog; the activity finishes at once, as for `UserCancelled`),
- `log` → INFO.

### 5.4 Dialog in the provider activities (T9)

`ProviderStatus` gains

```kotlin
data class AskAppCheck(val app: String, val rpId: String, val onAnswer: (Boolean) -> Unit) : ProviderStatus
```

and `ProviderStatusScreen` draws it as an `AlertDialog` with `properties = DialogProperties(dismissOnClickOutside =
false)`: title `app_check_title` (`%1$s` = rpId); text a `Column` with `app_check_body` (`%1$s` = app, `%2$s` =
rpId) and, 12 dp below, `app_check_question` (no placeholder); `confirmButton` `allow` → `onAnswer(true)`;
`dismissButton` `cancel` → `onAnswer(false)`; `onDismissRequest` (back) → `onAnswer(false)`.

`provider/AppCheckPrompt.kt`:

```kotlin
suspend fun askAppCheck(activity: Activity, rpId: String, packageName: String, show: (ProviderStatus) -> Unit): Boolean {
    val answer = CompletableDeferred<Boolean>()
    show(ProviderStatus.AskAppCheck(appLabel(activity, packageName), rpId) { answer.complete(it) })
    return try { answer.await() } finally { show(ProviderStatus.Working) }
}
```

Both activities pass `consent = { rpId, pkg -> askAppCheck(this, rpId, pkg) { status = it } }` to
`callerVerifier.verify`. `verify` is called from `lifecycleScope` on the main thread, so `show` runs on it. If the
activity is destroyed while asking, the job is cancelled, `await` throws `CancellationException`, and the existing
handling applies (a recreated activity finishes with the cancellation exception).

| Key | English | German |
|---|---|---|
| `app_check_title` | Download the app list of %1$s? | App-Liste von %1$s herunterladen? |
| `app_check_body` | The app "%1$s" wants to use a passkey for %2$s. To check that this app belongs to %2$s, KeltKey downloads the app list of %2$s, now and each time this app creates or uses a passkey for this site. | Die App „%1$s“ möchte einen Passkey für %2$s verwenden. Um zu prüfen, ob diese App zu %2$s gehört, lädt KeltKey die App-Liste von %2$s herunter, jetzt und jedes Mal, wenn diese App einen Passkey für diese Website erstellt oder verwendet. |
| `app_check_question` | Allow this now and in future? | Jetzt und in Zukunft erlauben? |

The app name is quoted with each folder's quotation marks (`i18n/LANGUAGES.md`), because labels contain spaces
("Amazon Shopping"); in `values/strings.xml` the quotes are escaped (`\"%1$s\"`). "App list" is the list of apps the
site names as its own (Digital Asset Links); `%1$s` of the body may be a readable name or a package name (§5.5).

### 5.5 App name (T8)

`appLabel(context, packageName)` in `provider/AppCheckPrompt.kt` calls `packageManager.getApplicationInfo(packageName, 0)` and
`packageManager.getApplicationLabel(info)`. Since Android 11, package visibility hides other apps from KeltKey unless
the manifest declares them; `AndroidManifest.xml` therefore declares, directly in `<manifest>` after the permissions:

```xml
<!-- Only so that the app-check question can name the asking app by its label instead of its package name
     (network-on-request M14). KeltKey reads only the label of the app that asks, and shows it only: never stored or logged. -->
<queries>
    <intent>
        <action android:name="android.intent.action.MAIN" />
        <category android:name="android.intent.category.LAUNCHER" />
    </intent>
</queries>
```

This makes every app with a launcher activity visible (the device test showed "PayPal" and "Amazon Shopping"). No
`QUERY_ALL_PACKAGES`. `NameNotFoundException` (an app without a launcher activity, still hidden) gives the package
name, logged at DEBUG. The KDoc of `appLabel` names the `<queries>` entry and the package-name fallback. It returns
`sanitizeAppLabel(label, packageName)`. The pure `sanitizeAppLabel(raw: CharSequence?, fallback: String): String` in `provider/AppLabel.kt` (no `android.*` import) replaces
every character of category Cc, Cf, Zl or Zp by a space, collapses whitespace runs to one space, trims, cuts after 60
code points with "…", and returns `fallback` if the result is empty. A label is chosen by the calling app, so it is
untrusted text; it is shown only, never stored or logged.

### 5.6 Request (`DigitalAssetLinks.fetch`, T10)

Adds `conn.useCaches = false` and `conn.setRequestProperty("User-Agent", GENERIC_USER_AGENT)` before
`conn.responseCode`. After a matching statement, `verify` logs INFO "DAL: <package> linked to <rpId>", so every
request's fetch is visible in logcat (device checks 271, 272). Timeouts, the redirect rule, the 256 KiB limit, the
matching and the failure classes (on-device-passkeys §9) are unchanged; their exceptions carry a `Refusal`
(§5.7).

### 5.7 Error texts (M13, T18)

In `authenticator/AuthenticatorException.kt` (pure, no `android.*` import):

```kotlin
class AuthenticatorException(
    val reason: Reason, message: String, cause: Throwable? = null,
    /** What the error dialog names (network-on-request T18); null where nothing can be named. */
    val refusal: Refusal? = null,
) : Exception(message, cause)

/** A caller refusal with the values its text names (network-on-request M13). */
sealed interface Refusal {
    class UntrustedBrowser(val packageName: String) : Refusal        // with CallerNotVerified
    class SeveralSigners(val packageName: String) : Refusal          // with CallerNotVerified
    class OriginOutsideSite(val host: String, val rpId: String) : Refusal  // with OriginMismatch
    class AppNotLinked(val packageName: String, val rpId: String) : Refusal // with CallerNotVerified
    class AppListUnavailable(val rpId: String) : Refusal             // with AssetLinksUnavailable
}
```

The values are only for the error dialog. They are not user data in the sense of the class's KDoc (on-device-passkeys
§12.4 already logs rpId and package), and `ProviderErrors.log` does not add them to its line. Each class belongs to
the one `Reason` named beside it; the throw sites own that pairing, because only they know which check failed.
The throw sites:

| Throw site | Today's `Reason` and message (unchanged) | `refusal` |
|---|---|---|
| `CallerVerifier.notVerified`, from the `IllegalStateException` of `info.getOrigin(allowlist.json)` (the browser is not on the allowlist) | `CallerNotVerified`, "caller is not an allowlisted browser" | `UntrustedBrowser(info.packageName)` |
| `CallerVerifier.notVerified`, from the `IllegalArgumentException` (the allowlist JSON is unusable) or a `null` origin | the same | none (safety net) |
| `CallerVerifier.originMismatch` "origin unparsable" and "origin is not https" | `OriginMismatch` | none (safety net: no reliable host to name) |
| `CallerVerifier.originMismatch` "origin not within rpId …" | `OriginMismatch` | `OriginOutsideSite(host, rpId)` |
| `CallerVerifier.verifyNative`, not exactly one signer | `CallerNotVerified`, "caller must have exactly one signer" | `SeveralSigners(info.packageName)` |
| `DigitalAssetLinks.verify`, malformed `assetlinks.json` and no matching statement | `CallerNotVerified` | `AppNotLinked(packageName, rpId)` |
| `DigitalAssetLinks.fetch` (the `IOException` catch) and `unavailable(...)` | `AssetLinksUnavailable` | `AppListUnavailable(rpId)` |
| `GetPasskeyActivity`, the verified rpId differs from the chosen passkey's | `OriginMismatch` | none (safety net) |

`notVerified` gets a parameter `refusal: Refusal?` and `originMismatch` one as well; the two catch branches of
`getOrigin` pass their own value. A malformed app list counts as "names no such app": the site published a list,
and it does not name this app in a form KeltKey can read. Several signers are refused because no standard defines
which signer's hash goes into the `android:apk-key-hash` origin, so the site cannot know what to expect (M13).
The allowlist names each browser by package name and signing certificate, so a listed package with another
certificate (a re-signed copy of `com.android.chrome`, say) is not on it and gets `error_untrusted_browser`, and so
does any other caller that reports an origin. A caller with no signer at all, which Android does not install, falls
under `SeveralSigners` (the check is "exactly one signer").

```kotlin
/** A dialog text and its arguments (network-on-request T18). */
class ErrorText(@StringRes val id: Int, val args: List<String> = emptyList())
/** The dialog text, or null for UserCancelled and AppCheckDeclined (no dialog). */
fun message(e: AuthenticatorException): ErrorText?
```

`message(e)` returns null for `UserCancelled` and `AppCheckDeclined`; otherwise the text of `e.refusal` if one is set,
else the text of `e.reason`:

| `refusal` | Text and arguments |
|---|---|
| `UntrustedBrowser` | `error_untrusted_browser`, `[packageName]` |
| `OriginOutsideSite` | `error_origin_outside_site`, `[host, rpId]` |
| `SeveralSigners` | `error_several_signers`, `[packageName]` |
| `AppNotLinked` | `error_app_not_linked`, `[packageName, rpId]` |
| `AppListUnavailable` | `error_asset_links_unavailable`, `[rpId]` |
| none, `CallerNotVerified` or `OriginMismatch` | `error_caller_not_verified` (the safety net) |
| none, `AssetLinksUnavailable` (no such throw exists) | `error_internal` |
| none, every other reason | unchanged, without arguments |

Both activities replace `getString(message)` by `getString(text.id, *text.args.toTypedArray())`. The package names
come from `CallingAppInfo` (Android's package-name alphabet), the host from `java.net.URI.getHost` of the origin an
allowlisted browser reported (lower-cased; letters, digits, `-` and `.`, or a bracketed IPv6 literal), and the rpId
passed `RpIdValidator` when the request was parsed; none needs sanitizing. The label of §5.5 is never used in an
error text, because a forged label would then hide which app was refused.

| Key | English | German |
|---|---|---|
| `error_untrusted_browser` (new) | KeltKey does not accept passkey requests from the browser "%1$s", because it is not on KeltKey's list of trusted browsers. | KeltKey nimmt keine Passkey-Anfragen vom Browser „%1$s“ an, weil er nicht auf der Liste vertrauenswürdiger Browser von KeltKey steht. |
| `error_origin_outside_site` (new) | The website %1$s may not use a passkey for %2$s, so KeltKey refused the request. | Die Website %1$s darf keinen Passkey für %2$s verwenden, daher hat KeltKey die Anfrage abgelehnt. |
| `error_several_signers` (new) | KeltKey does not accept passkey requests from the app "%1$s", because it is signed with several certificates, which KeltKey does not support. | KeltKey nimmt keine Passkey-Anfragen von der App „%1$s“ an, weil sie mit mehreren Zertifikaten signiert ist. Das unterstützt KeltKey nicht. |
| `error_app_not_linked` (new) | KeltKey could not verify that the app "%1$s" belongs to %2$s, so it refused the request. | KeltKey konnte nicht überprüfen, ob die App „%1$s“ zu %2$s gehört, und hat die Anfrage deshalb abgelehnt. |
| `error_asset_links_unavailable` (changed) | KeltKey could not download the app list of %1$s. Make sure you are online and try again. | KeltKey konnte die App-Liste von %1$s nicht herunterladen. Prüfe, ob du online bist, und versuche es noch einmal. |

In `values/strings.xml` the English quotes and apostrophes are escaped (`\"%1$s\"`, `KeltKey\'s`). `error_caller_not_verified`
keeps its text. The package name `%1$s` of `error_untrusted_browser`, `error_several_signers` and
`error_app_not_linked` is quoted with the folder's quotation marks, as in `app_check_body`; the host and the rpId
are not quoted.

## 6. C2/C3: domains, and the dialog after saving a code

### 6.1 Typed code (C2)

`MainActivity.fetchTypedIcon` and `AddCodeViewModel`'s `onSaved` parameter are removed; the save path keeps storing
`PendingEntry.domain`. The text screen is unchanged. The context of `domain_optional_label` changes (§8.4).

### 6.2 *Edit domain* (C3, T11, T12)

`DomainDialog(current, onDismiss, onConfirm: (input: String, download: Boolean) -> Unit)`. Below the text field, a
row with `Checkbox` and label, the whole row `toggleable(role = Role.Checkbox)`:

- `var download by rememberSaveable { mutableStateOf(false) }`: unticked at every opening (T11).
- `val host = (EntryText.domain(value.text) as? DomainCheck.Valid)?.host`.
- With `host != null`: enabled, label `icon_offer_download_of` with `host`. Otherwise disabled, label
  `icon_offer_download`.
- The action button runs the existing `save` (an invalid domain shows `domain_error_invalid`; otherwise
  `onConfirm(value.text, download && host != null)`). Its label follows the checkbox (M7, T21): `download` while
  `download && host != null`, otherwise `save`. So an invalid or empty field, which disables the checkbox, reads
  *Save*, and a tick that a later edit made invalid no longer counts. The IME action *Done* runs the same `save`.

`CodesViewModel.setDomain(entity, input, download)`: the existing checks (ghost, `EntryText.domain`), then:

- `host == entity.domain`: no write (the icon stays, T12); if `download && host != null`, one
  `favicons.fetchOnce(host, id, FAVICON_LABEL) { … }`.
- otherwise: `repository.setDomain(id, host)` as today (clears the icon); on success and `download && host != null`,
  one `fetchOnce`.

`CodeDetailScreen` passes `onSetDomain(input, download)`; `CodesRoute` and `MainActivity` pass
`codesVm::setDomain`. The KDoc of `DomainDialog` names the checkbox *Download the icon from …* and the button that
follows it (network-on-request M7).

| Key | English | German |
|---|---|---|
| `save` | Save | Speichern |
| `download` | Download | Herunterladen |

### 6.3 *Code saved* (C1, M12, M15, T21)

In `ui/codes/IconOffer.kt` (pure):

```kotlin
/** The action button of Code saved (network-on-request M15). */
enum class AfterSaveAction { APPLY_DISABLED, APPLY, DOWNLOAD }
fun afterSaveAction(download: Boolean, setDomain: Boolean): AfterSaveAction = when {
    download -> AfterSaveAction.DOWNLOAD
    setDomain -> AfterSaveAction.APPLY
    else -> AfterSaveAction.APPLY_DISABLED
}
```

`AfterSaveDialog(afterSave, onAnswer: (download: Boolean, setDomain: Boolean) -> Unit)` (renamed from `onOk`;
`CodesRoute` still calls `addVm.afterSaveAnswered(download, setDomain)`, which applies only what is ticked and
closes the dialog):

- `title`: `after_save_title`, always.
- `text`: a `Column` with 12 dp spacing: `picture_delete_code` if `afterSave.reminder != Reminder.NONE`; then, if
  `offer != null`, `Text(after_save_also)`, the domain checkbox `OptIn(icon_offer_set_domain, offer.domain)` if
  `offer.domain != null`, then the download checkbox `OptIn(icon_offer_download_of, offer.iconHost)`. Both start
  unticked (`rememberSaveable(afterSave.id)`, as today). The heading composable `SectionHeading` and
  `icon_offer_title` are removed.
- With `offer != null`: `confirmButton` is a `TextButton(enabled = action != APPLY_DISABLED, onClick = {
  onAnswer(download, setDomain && offer.domain != null) })` with the label `download` for `DOWNLOAD`, else
  `after_save_apply`, where `action = afterSaveAction(download, setDomain && offer.domain != null)`;
  `dismissButton` is `after_save_skip` → `onAnswer(false, false)`; `onDismissRequest` → `onAnswer(false, false)`, with
  `properties = DialogProperties(dismissOnClickOutside = false)`, so back skips and an outside tap does nothing.
- With `offer == null` (reminder only): `confirmButton` `picture_reminder_ok` → `onAnswer(false, false)`, no
  `dismissButton`, `onDismissRequest = {}` as today, so only *OK* closes it (totp-codes M42).

`iconHost` is already the host the download contacts: the picture's host with an image, the issuer's domain without
(`ui/codes/IconOffer.kt`). What a tick does is unchanged: both ticked, the domain is written first, then the icon is
downloaded (totp-codes M48). The dialog's KDoc: "The dialog *Code saved* after a code was saved (totp-codes M42,
network-on-request M15): the delete-the-picture reminder for a code from a picture, and the icon offer with two
opt-in checkboxes, both unticked, the domain first. The download checkbox names the host the download contacts (the
picture's host or the issuer's domain, network-on-request M12). With an offer, *Skip* and back apply nothing and the
action button follows the ticks; without one, only *OK* closes it."

| Key | English | German |
|---|---|---|
| `after_save_title` (new) | Code saved | Code gespeichert |
| `picture_delete_code` | Delete the picture of this QR code now: it holds the secret key. | (unchanged) |
| `after_save_also` (new) | Also from this code: | Außerdem aus diesem Code: |
| `icon_offer_set_domain` | Set the domain to %1$s | (unchanged) |
| `icon_offer_download_of` (changed in this change) | Download the icon from %1$s | Symbol von %1$s herunterladen |
| `after_save_skip` (renamed from `passkey_icons_offer_skip`) | Skip | Überspringen |
| `after_save_apply` (new) | Apply | Übernehmen |
| `download` | Download | Herunterladen |
| `picture_reminder_ok` | OK | (unchanged) |
| `icon_offer_download` | Download the icon | Symbol herunterladen |

`icon_offer_title` and `icon_offer_image` are removed from every folder; `icon_offer_download` stays for the disabled
checkbox of *Edit domain* (§6.2). `after_save_skip` keeps the translations of `passkey_icons_offer_skip`, re-checked
against its new context (§8.4).

## 7. Settings tab (M5, T13)

`SettingsScreen` gets `confirmIconTapDownloads`, `onConfirmIconTapDownloadsChange`, `iconsMissing: Int`,
`onShowIconOffer`, `appChecksAllowed: Int`, `onResetAppChecks`, `iconsExplained`, `onToggleIconsExplained`,
`appChecksExplained`, `onToggleAppChecksExplained`, `snackbarHostState` (T19). Two `SettingsSection`s stand after
*Attestation*, before *TOTP codes*:

1. **Site icons** — title `settings_icons_heading`.
   - explanation: `settings_icon_taps_explanation` (with `productName`); then, if `iconsMissing > 0`,
     `IconsMissingRow`.
   - controls: `SwitchRow(settings_icon_taps_toggle, confirmIconTapDownloads, onConfirmIconTapDownloadsChange)`.
   - `IconsMissingRow`: a `Row` with `Text(settings_icons_missing, iconsMissing)` (weight 1, vertically centred) and
     an `OutlinedButton` `passkey_icons_show` → `onShowIconOffer`. Not merged, so TalkBack reads the count and then
     the button. No further explanation for the button (M5).
2. **App checks** — title `settings_app_checks_heading`.
   - explanation: `settings_app_checks_explanation` (with `productName`); then, if `appChecksAllowed > 0`, an
     `OutlinedButton` `settings_app_checks_reset` with the TalkBack label `settings_app_checks_reset_a11y`.
   - controls: the merged row `settings_app_checks_label` | count (formatted with
     `NumberFormat.getIntegerInstance(locale)` of `LocalConfiguration.current.locales[0]`), as the *Hardware
     capabilities* rows.

`%d` of `settings_icons_missing` is formatted by `getString` with the configuration's locale. While `sites` is
still `null` (§3.2), `iconsMissing` is 0 and the row is hidden.

`MainActivity`: `var iconsExplained` and `var appChecksExplained by rememberSaveable { mutableStateOf(false) }`
beside the other expansion flags (they replace `networkExplained`); `iconsMissing` from `iconOfferVm.sites` through
`missingCount` (0 while `null`); `onShowIconOffer = iconOfferVm::open`; `confirmIconTapDownloads` and
`::updateConfirmIconTapDownloads` (§4.1). `private var appChecksAllowed by mutableIntStateOf(0)`, read from
`container.appCheckPermissions.count()` in `onCreate` and `onResume` (a provider activity may have added one while
the main screen was stopped). `onResetAppChecks`: `reset()`, re-read the count, log "Settings: app checks reset" at
INFO; a failed reset is logged at WARN by the adapter and the count shows what is stored. With the count at 0 the
*Reset* button disappears from the expanded explanation; the explanation stays expanded.

| Key | English | German |
|---|---|---|
| `settings_icons_heading` | Site icons | Website-Symbole |
| `settings_icon_taps_explanation` (changed) | When you tap the site icon on a passkey\'s or code\'s details, %1$s downloads the current icon from that site. With this switch on, it asks for confirmation first. | Wenn du in den Details eines Passkeys oder Codes auf das Website-Symbol tippst, lädt %1$s das aktuelle Symbol von dieser Website herunter. Ist die Option aktiviert, bittet %1$s vorher um Bestätigung. |
| `settings_icon_taps_toggle` (changed) | Confirm before downloading a site icon | Vor dem Herunterladen eines Website-Symbols nachfragen |
| `settings_icons_missing` | Passkeys without a site icon: %d | Passkeys ohne Website-Symbol: %d |
| `settings_app_checks_heading` | App checks | App-Prüfungen |
| `settings_app_checks_explanation` | When an app (not a browser) wants to use a passkey, %1$s asks once per site and app whether it may download that site\'s app list. It then downloads the list each time that app creates or uses a passkey for the site. \"Reset\" makes %1$s ask again for every app. | Möchte eine App (kein Browser) einen Passkey verwenden, fragt %1$s einmal pro Website und App, ob es die App-Liste dieser Website herunterladen darf. Danach lädt %1$s die Liste jedes Mal herunter, wenn diese App einen Passkey für die Website erstellt oder verwendet. „Zurücksetzen“ lässt %1$s bei jeder App wieder fragen. |
| `settings_app_checks_label` | Allowed app checks | Erlaubte App-Prüfungen |
| `settings_app_checks_reset` | Reset | Zurücksetzen |
| `settings_app_checks_reset_a11y` | Reset allowed app checks | Erlaubte App-Prüfungen zurücksetzen |

(English texts are shown with their `strings.xml` escaping; `%1$s` is `product_name`, "KeltKey".) The keys
`settings_network_heading` and `settings_network_explanation` are removed from every folder. The *Show* button
is `passkey_icons_show` (§3.4).

## 8. Strings and the privacy policy

### 8.1 Groups and count (T15)

The UI keys of §3.4, §4.2, §5.4, §6.3 and §7 form one group at the end of `values/strings.xml` and every catalog
folder, after the privacy group, with the comment `<!-- Internet access on request (network-on-request §8) -->`, in
this order: `allow`, `download`, `download_count`, `icon_tap_title`, `icon_tap_body`, `icon_tap_skip_confirmation`,
`passkey_icons_snackbar`, `passkey_icons_show`, `passkey_icons_offer_title`, `passkey_icons_offer_body`,
`passkey_icons_offer_all`, the plurals `passkey_icons_offer_site`, `after_save_title`, `after_save_also`,
`after_save_skip`, `after_save_apply`, `app_check_title`, `app_check_body`, `app_check_question`,
`settings_icons_heading`, `settings_icon_taps_explanation`, `settings_icon_taps_toggle`, `settings_icons_missing`,
`settings_app_checks_heading`, `settings_app_checks_explanation`, `settings_app_checks_label`,
`settings_app_checks_reset`, `settings_app_checks_reset_a11y` (27 `<string>` and one `<plurals>`).

The privacy group holds its keys in display order (§8.2, §8.3): `app_privacy_network_icons_heading` and
`app_privacy_network_icons` move before `app_privacy_network_assetlinks_heading`, followed directly by the new
`app_privacy_network_icons_tap`, `app_privacy_network_icons_list`, `app_privacy_network_icons_code` and
`app_privacy_network_icons_where`, in this order; and `app_privacy_controller_heading`,
`app_privacy_controller_developer`, `app_privacy_controller_self` and `app_privacy_controller_org` move to directly
before `app_privacy_changes_heading`. The four new error keys of §5.7 stand in the error group directly after
`error_caller_not_verified`, in this order: `error_untrusted_browser`, `error_origin_outside_site`,
`error_several_signers`, `error_app_not_linked`.

Against the keys at `6b66a66` (408 translatable: 393 `<string>`, 15 `<plurals>`):

- new `<string>` (12): `download`, `download_count`, `icon_tap_skip_confirmation`, `passkey_icons_offer_all`,
  `after_save_title`, `after_save_also`, `after_save_apply`, `app_privacy_controller_developer`,
  `app_privacy_network_icons_tap`, `app_privacy_network_icons_list`, `app_privacy_network_icons_code`,
  `app_privacy_network_icons_where`;
- new `<plurals>` (1): `passkey_icons_offer_site`;
- renamed (1): `passkey_icons_offer_skip` → `after_save_skip`;
- removed (6): `passkey_icons_offer_hint`, `passkey_icons_offer_download`, `icon_offer_title`,
  `app_privacy_controller_scope`, `app_privacy_network_site`, `app_privacy_passkeys_app_name`.

All are translatable. The catalog then holds **415 translatable keys (399 `<string>`, 16 `<plurals>`)** and 12
non-translatable keys.

### 8.2 *The essentials* and *Responsibility under the GDPR*

`POLICY_SECTIONS` ends with

```kotlin
PolicySection(
    R.string.app_privacy_controller_heading,
    listOf(
        PolicyText(R.string.app_privacy_controller_developer),
        PolicyText(R.string.app_privacy_controller_self),
        PolicyText(R.string.app_privacy_controller_org),
    ),
),
PolicySection(R.string.app_privacy_changes_heading, listOf(PolicyText(R.string.app_privacy_updated, PolicyStyle.UPDATED)), muted = true),
```

so the GDPR section follows *System log*, and *Changes* stays last and muted. *The essentials* follows *Developer*
as before, now followed directly by *Data on your phone*. Its comment cites network-on-request M8.

| Key | English | German (`values-de-rDE`, binding) |
|---|---|---|
| `app_privacy_short` (changed) | KeltKey uses no server of its own, so there are no KeltKey accounts either. The app contains no analytics, no advertising and no third-party services for tracking or crash reporting. The developer receives no data from the app. | KeltKey nutzt keinen eigenen Server, daher gibt es auch keine KeltKey-Konten. Die App enthält keine Nutzungsanalyse, keine Werbung und keine Drittanbieterdienste für Tracking oder Absturzberichte. Der Entwickler erhält keine Daten aus der App. |
| `app_privacy_controller_heading` (new) | Responsibility under the GDPR | Verantwortlichkeit nach der DSGVO |
| `app_privacy_controller_developer` (new) | The developer receives no data from the app, does not decide how it is used, and is not a controller under the GDPR for the data the app processes. | Der Entwickler erhält keine Daten aus der App, entscheidet nicht, wie sie genutzt wird, und ist für die Daten, die die App verarbeitet, nicht Verantwortlicher im Sinne der DSGVO. |
| `app_privacy_controller_self` (new) | If you install and use KeltKey yourself, privately or for your own business, you alone decide how it is used. For private use, the GDPR does not apply; for your own business, you are the controller. | Installierst und nutzt du KeltKey selbst, privat oder für deine eigene selbstständige Tätigkeit, entscheidest allein du, wie die App genutzt wird. Für die private Nutzung gilt die DSGVO nicht; für deine selbstständige Tätigkeit bist du selbst nach der DSGVO verantwortlich. |
| `app_privacy_controller_org` (new) | If you use KeltKey for an organisation, for example your employer, that organisation is responsible under the GDPR for that use. Ask it for its privacy information. | Nutzt du KeltKey für eine Organisation, zum Beispiel für deinen Arbeitgeber, ist diese Organisation für diese Nutzung nach der DSGVO verantwortlich. Frag sie nach ihren Datenschutzhinweisen. |

"New" and "changed" are relative to `origin/main` (`e92235a`), whose texts are the website's (§8.5). The English
texts are taken verbatim, "organisation" included, in `values/`; `values-en-rGB` and `values-en-rCA` follow their
registry rows. `app_privacy_controller_self` and `app_privacy_controller_org` keep the texts every folder already
has.

### 8.3 Network connections, stored states, date (M8, T14, T20)

`POLICY_SECTIONS`' *Network connections* becomes

```kotlin
PolicySection(
    R.string.app_privacy_network_heading,
    listOf(
        PolicyText(R.string.app_privacy_network_intro),
        PolicyText(R.string.app_privacy_network_icons_heading, PolicyStyle.SUBHEADING),
        PolicyText(R.string.app_privacy_network_icons),
        PolicyText(R.string.app_privacy_network_icons_tap, PolicyStyle.LIST_ITEM),
        PolicyText(R.string.app_privacy_network_icons_list, PolicyStyle.LIST_ITEM),
        PolicyText(R.string.app_privacy_network_icons_code, PolicyStyle.LIST_ITEM),
        PolicyText(R.string.app_privacy_network_icons_where),
        PolicyText(R.string.app_privacy_network_assetlinks_heading, PolicyStyle.SUBHEADING),
        PolicyText(R.string.app_privacy_network_assetlinks),
    ),
),
```

and *How KeltKey handles passkeys* loses `app_privacy_passkeys_app_name` (its content is now part of
`app_privacy_network_assetlinks`). The headings `app_privacy_network_heading` ("Network connections"),
`app_privacy_network_icons_heading` ("Site icons") and `app_privacy_network_assetlinks_heading` ("Checking an app")
keep their texts.

| Key | English | German (`values-de-rDE`, binding) |
|---|---|---|
| `app_privacy_network_intro` (changed) | KeltKey connects to the internet only when you ask it to: to download a site icon, or a site\'s app list. It connects over HTTPS directly from your phone, with no third-party service in between. Each server it contacts learns your phone\'s IP address and the time, and that server\'s own privacy policy applies. Every request carries a fixed, generic User-Agent that names no Android version or phone model, and no cookies. | KeltKey verbindet sich nur dann mit dem Internet, wenn du es darum bittest: um ein Website-Symbol oder die App-Liste einer Website herunterzuladen. Die Verbindung läuft über HTTPS direkt von deinem Smartphone aus, ohne einen Drittanbieterdienst dazwischen. Jeder Server, den KeltKey kontaktiert, erfährt die IP-Adresse deines Smartphones und den Zeitpunkt; dafür gilt die Datenschutzerklärung dieses Servers. Jede Anfrage enthält einen festen, allgemeinen User-Agent, der weder eine Android-Version noch ein Smartphone-Modell nennt, und keine Cookies. |
| `app_privacy_network_icons` (changed) | KeltKey downloads a site icon when you: | KeltKey lädt ein Website-Symbol herunter, wenn du: |
| `app_privacy_network_icons_tap` (new) | tap the icon on a passkey\'s or code\'s details and confirm the download (no confirmation is asked if you turned off \"Confirm before downloading a site icon\" in KeltKey\'s Settings tab) | in den Details eines Passkeys oder Codes auf das Symbol tippst und das Herunterladen bestätigst (ohne Bestätigung, wenn du „Vor dem Herunterladen eines Website-Symbols nachfragen“ im Tab „Einstellungen“ von KeltKey deaktiviert hast) |
| `app_privacy_network_icons_list` (new) | tap \"Download\" in the list of missing site icons (available from the message about new passkeys or from KeltKey\'s Settings tab) | in der Liste der fehlenden Website-Symbole auf „Herunterladen“ tippst (erreichbar über die Meldung zu neuen Passkeys oder über den Tab „Einstellungen“ von KeltKey) |
| `app_privacy_network_icons_code` (new) | tick the download box after saving a code or while editing its domain | nach dem Speichern eines Codes oder beim Bearbeiten seiner Domain das Kästchen zum Herunterladen ankreuzt |
| `app_privacy_network_icons_where` (new) | In each of these cases, the download goes to the server named where you ask for it: in the dialog or, if you skipped the confirmation, the site or domain shown in the entry\'s details. KeltKey may also try its parent domain (example.com for login.example.com) and, as a browser would, any server that site refers it to. | In jedem dieser Fälle geht der Download an den Server, der dort genannt ist, wo du ihn anforderst: im Dialog oder, wenn du die Bestätigung überspringst, die Website oder Domain in den Details des Eintrags. KeltKey kann zusätzlich die übergeordnete Domain versuchen (example.com für login.example.com) und, wie ein Browser, jeden Server, an den diese Website weiterverweist. |
| `app_privacy_network_assetlinks` (changed) | When an app (not a browser) wants to create or use a passkey, KeltKey asks whether it may download the site\'s app list to check that the app belongs to the site. If you tap \"Allow\", KeltKey downloads the list now and each time this app creates or uses a passkey for this site, until you reset the allowed app checks in KeltKey\'s Settings tab. The list is the file https://&lt;site&gt;/.well-known/assetlinks.json (Digital Asset Links); redirects are not followed. To show you the app\'s name in the question, KeltKey gets it from Android; it does not store the name, and it stores and sends nothing about your other apps. | Wenn eine App (kein Browser) einen Passkey erstellen oder verwenden möchte, fragt KeltKey, ob es die App-Liste der Website herunterladen darf, um zu prüfen, ob die App zu der Website gehört. Tippst du auf „Erlauben“, lädt KeltKey die Liste jetzt herunter und jedes Mal, wenn diese App einen Passkey für diese Website erstellt oder verwendet, bis du die erlaubten App-Prüfungen im Tab „Einstellungen“ von KeltKey zurücksetzt. Die Liste ist die Datei https://&lt;site&gt;/.well-known/assetlinks.json (Digital Asset Links); Weiterleitungen folgt KeltKey dabei nicht. Um dir in der Frage den Namen der App zu zeigen, ruft KeltKey ihn von Android ab; KeltKey speichert den Namen nicht und speichert oder sendet nichts über deine anderen Apps. |
| `app_privacy_phone_settings` (changed) | KeltKey also stores your settings and a few states of its own: the text you confirmed when setting up KeltKey and when, whether it has already asked for camera access, your phone\'s Android build, whether StrongBox works on your phone, when to clear a copied code from the clipboard, whether it asks for confirmation before downloading a site icon, for which sites and apps you allowed KeltKey to download the site\'s app list, and whether passkeys were created since it last pointed out new passkeys without a site icon. | Außerdem speichert KeltKey deine Einstellungen und einige eigene Zustände: welchen Text du bei der Einrichtung von KeltKey bestätigt hast und wann, ob es schon um Zugriff auf die Kamera gebeten hat, den Android-Build deines Smartphones, ob StrongBox auf deinem Smartphone funktioniert, wann ein kopierter Code aus der Zwischenablage entfernt werden soll, ob es vor dem Herunterladen eines Website-Symbols um Bestätigung bittet, für welche Websites und Apps du KeltKey erlaubt hast, die App-Liste der Website herunterzuladen, und ob Passkeys erstellt wurden, seit es zuletzt auf neue Passkeys ohne Website-Symbol hingewiesen hat. |
| `app_privacy_updated` (changed) | Last updated: ‹date of the implementation commit›, in the format of the current text ("November 22, 2026") | Zuletzt aktualisiert: ‹same date›, format „22. November 2026“ |

The English texts are shown with their `strings.xml` escaping. *Site icons* is five keys in every folder (T20): the
lead-in `app_privacy_network_icons`, ending in a colon (or the folder's equivalent); the three items, in the order of
the English text, each one way to request a download; and the closing paragraph `app_privacy_network_icons_where`.
No key holds a `\n` or a list marker. The items continue the lead-in grammatically where the language allows,
otherwise each item is a short clause of its own, and the English and German items start lowercase.

**An item ends without final punctuation**, in every language and also on the last item: its last character after
trimming is none of `.` `,` `;` `:` `!` `?` `…` `。` `、` `，` `；` `：` `．` `！` `？` `،` `؛` `۔` `·` (U+00B7) `·`
(U+0387, the Greek ano teleia). A closing bracket or closing quotation mark that belongs to the item's text (the ")"
ending `app_privacy_network_icons_tap` and `app_privacy_network_icons_list` in English and German) is not final punctuation. This is the one definition
of the rule; T20, R6.4, the catalog contexts (§8.4), `iconListItemsInEveryFolder` (§11) and device check 276 use it.

The closing paragraph opens with its scope, "In each of these cases," / „In jedem dieser Fälle“, in every folder, so
it reads as applying to all three items. The policy names no dialog title. The closing sentence relies on every
trigger naming its source: the list names the sites, the tap dialog "From ‹site›",
*Code saved* and *Edit domain* "from ‹host›" (a QR picture's host included), and a tap without confirmation the
site or domain shown in the entry's details. So the policy makes no distinction between a site's icon and a code's
picture and does not mention the icon's own address; an icon the site links on another host is covered by "refers
it to". The parent-domain fallback is KeltKey's own step, which browsers do not take, so it is stated explicitly;
"may" covers the QR-picture download, for which it is not tried.

**The list item style (T20).** In `PrivacyPolicy.kt`:

```kotlin
/** How a policy text is drawn (app-privacy-policy §3.2; LIST_ITEM: network-on-request T20). */
internal enum class PolicyStyle { PARAGRAPH, SUBHEADING, LIST_ITEM, UPDATED }
```

and `PrivacyPolicyBody`'s `when` gets the branch `PolicyStyle.LIST_ITEM -> PolicyListItem(value, textLocale,
bodyStyle)`, with

```kotlin
/**
 * One item of a list in the policy (network-on-request T20): a dot in a marker column, then [text], so wrapped
 * lines align under the text. The dot is drawn, not text, and has no semantics, so TalkBack reads only the item.
 */
@Composable
private fun PolicyListItem(text: String, textLocale: LocaleList?, style: TextStyle) {
    // The dot is centred on the first line; 20 sp is bodyMedium's line height, for a style without one.
    val firstLine = with(LocalDensity.current) { (if (style.lineHeight.isSp) style.lineHeight else 20.sp).toDp() }
    Row(Modifier.fillMaxWidth().padding(start = 8.dp)) {
        Box(Modifier.width(16.dp).height(firstLine), contentAlignment = Alignment.Center) {
            Box(Modifier.size(5.dp).background(LocalContentColor.current, CircleShape))
        }
        PolicyTextLine(text, textLocale, Modifier.weight(1f), style = style)
    }
}
```

`LocalContentColor` is `androidx.compose.material3.LocalContentColor`, the colour `Text` uses for
`Color.Unspecified`, so the dot matches the item's text. `style` is `bodyStyle` (`typography.bodyMedium`, line height 20 sp in the app's default Material 3 typography), so
`toDp()` follows the font scale and the dot stays centred on the first line at every font size. `toDp()` of a
`TextUnit` that is not in sp throws; the `isSp` check means an unspecified line height falls back to 20 sp instead of
crashing the policy screen. The text starts
24 dp from the column's start edge; `Row` mirrors on right-to-left locales, and the German screen stays left to right
(app-privacy-policy §3.5). Items keep the section column's 8 dp spacing; the indent and the dot set them apart from
the lead-in and the closing paragraph. `POLICY_TEXT_IDS` takes the item keys from `POLICY_SECTIONS` as before, so the
German comparison (app-privacy-policy T6) covers them. On the website the same five keys become a `p`, a `ul` with
three `li` and a `p` (T20); that keltweb change is not part of this change (§8.5).

The quoted labels follow app-privacy-policy T15 (the folder's quotation marks, tab names as the app marks them, as
the folder's `settings_totp_explanation` marks the Codes tab); in `strings.xml` the English ASCII quotes and
apostrophes are escaped. Each folder quotes its own translations of *Confirm before downloading a site icon*,
*Download* and *Allow* exactly as its `settings_icon_taps_toggle`, `download` and `allow` read; "the list of missing
site icons" uses the words of its `passkey_icons_offer_title`, and "the message about new passkeys" refers to the
Snackbar `passkey_icons_snackbar` without quoting it. Folders keep their existing regional rules in these texts (ja
オン/オフ, de-CH "ss", fr-CA spacing). `app_privacy_attestation_chain` changes for M11 (§13). Every other policy
text is unchanged.

### 8.4 Catalog (`i18n/TRANSLATION_KEYS.md`)

- Section *Internet access on request*, after *Legal block and app privacy policy*: its rows in the order of §8.1.
  New rows `download`, `download_count`, `icon_tap_skip_confirmation`, `passkey_icons_offer_all`,
  `passkey_icons_offer_site` (plurals, `one: … <br>other: …`), `after_save_title`, `after_save_also`,
  `after_save_apply`; the row `passkey_icons_offer_skip` becomes `after_save_skip` (key column and context); the
  rows `passkey_icons_offer_hint` and `passkey_icons_offer_download` are deleted. In *TOTP codes* the row
  `icon_offer_title` is deleted. In *Legal block and app privacy policy* the rows follow the order of §8.1: the new
  row `app_privacy_controller_developer` after `app_privacy_controller_heading`, the four controller rows before
  `app_privacy_changes_heading`, the icon rows before the app-check rows, with the new rows
  `app_privacy_network_icons_tap`, `app_privacy_network_icons_list`, `app_privacy_network_icons_code` and
  `app_privacy_network_icons_where` directly after `app_privacy_network_icons`; the rows
  `app_privacy_controller_scope`, `app_privacy_network_site` and `app_privacy_passkeys_app_name` are deleted. Each
  new or changed row gets a context per `keltkey-i18n.md`. Every context or term that names
  `app_privacy_network_icons` for a text that is now an item or the closing paragraph names that key instead (the
  term *confirmation* and `settings_icon_taps_toggle`: `app_privacy_network_icons_tap`; `download` and
  `passkey_icons_offer_title`: `app_privacy_network_icons_list`); `app_privacy_network_assetlinks_heading` follows
  `app_privacy_network_icons_where`.
- The *Terms* keep **app list**; they get **confirmation** for the tap dialog: the step before a download that the
  user can skip on future taps; it never means a standing permission, and nothing is ever downloaded without a tap
  (German „Bestätigung“).
- New and changed contexts:
  - `download`: button that starts a download, base verb in the folder's button verb form; used by the list of
    missing site icons while no site is ticked (disabled), the tap confirmation (`icon_tap_title`), *Code saved*
    while the icon is ticked, and *Edit domain* while its download box is ticked; quoted by
    `app_privacy_network_icons_list`. "Download" means a network request from the phone.
  - `download_count`: the same button of the list of missing site icons with `%d` = the number of ticked sites
    (e.g. 2), in parentheses; counts sites, not passkeys; no plural form, because the number stands alone.
  - `icon_tap_title`: title of the confirmation after a tap on the site icon on a passkey's or code's details, shown
    on every tap while `settings_icon_taps_toggle` is on; a noun or verb phrase in title case of the folder, no
    question mark.
  - `icon_tap_body`: the only line of the confirmation: `%1$s` = the domain the icon is downloaded from (the
    passkey's site or the code's domain, e.g. `webauthn.io`), unquoted; "from" names the source of the download.
  - `icon_tap_skip_confirmation`: checkbox label below `icon_tap_body`, unticked each time; ticked, *Download* also
    turns `settings_icon_taps_toggle` off, so later taps download at once. The translation must keep the **tap** and
    say that only this confirmation is skipped: never "download automatically" or "always download", because nothing
    is downloaded without a tap (German „Diese Bestätigung beim künftigen Tippen auf ein Symbol überspringen“).
  - `passkey_icons_offer_title`: title of the list of missing site icons, opened by *Show* in the Snackbar
    `passkey_icons_snackbar` or after `settings_icons_missing`, never by itself; a noun phrase.
  - `passkey_icons_offer_body`: the line above the checkboxes, ending in a colon; the user ticks the sites whose
    icons KeltKey downloads, all ticked when the dialog opens.
  - `passkey_icons_offer_all`: label of the tri-state checkbox above the site rows that ticks or clears every site,
    shown only with two or more sites; one word.
  - `passkey_icons_offer_site`: a site row's label when the site has two or more passkeys without an icon:
    `%1$s` = the site's domain (`webauthn.io`), `%2$d` = the number of its passkeys (≥ 2); the folder's plural
    categories, all of them given although `one` may never show in English.
  - `after_save_title`: title of the dialog after a code was saved from a QR code, a picture or a link; past
    participle or the folder's usual "saved" notice.
  - `after_save_also`: line before the two checkboxes of *Code saved* (`icon_offer_set_domain`,
    `icon_offer_download_of`), ending in a colon; "this code" is the code just saved.
  - `after_save_skip`: dismiss button of *Code saved* with an icon offer: applies nothing, the code stays saved;
    button verb form.
  - `after_save_apply`: action button of *Code saved* while only the domain checkbox is ticked (disabled while
    nothing is ticked); applies the ticked choice; button verb form.
  - `settings_icon_taps_toggle`: label of the switch, on after installation, that makes a tap on a site icon ask
    for confirmation first; the first control of *Site icons*, always visible below its header; quoted by
    `app_privacy_network_icons_tap`. As for `icon_tap_skip_confirmation`, the translation keeps that only the
    confirmation is asked or skipped, never that downloads become automatic.
  - `settings_icon_taps_explanation`: the first paragraph of the collapsed explanation of *Site icons*, followed by
    the row `settings_icons_missing` with `passkey_icons_show` while passkeys lack an icon; `%1$s` = `product_name`.
  - `settings_icons_missing`: always in the collapsed explanation of *Site icons*, after
    `settings_icon_taps_explanation`, hidden at 0 (no "below the switch").
  - `passkey_icons_show`: opens `passkey_icons_offer_title` (the list of missing site icons) and downloads nothing.
  - `allow`: now the confirm button of the app-list question (`app_check_title`) only; quoted by
    `app_privacy_network_assetlinks`.
  - `cancel`: also the dismiss button of the list of missing site icons and of the tap confirmation.
  - `save`: also the action button of *Edit domain* while its download box is unticked (`download` while ticked).
  - `picture_delete_code`: now below the title `after_save_title` in *Code saved*, before `after_save_also`.
  - `picture_reminder_ok`: only the button of *Code saved* without an icon offer.
  - `icon_offer_set_domain`: the first checkbox of *Code saved*, after `after_save_also`, unticked.
  - `icon_offer_download_of`: the second checkbox of *Code saved* and the checkbox of *Edit domain*; ticked, the
    action button reads `download`; `%1$s` = the host the download contacts (the picture's host or the site's
    domain); "from" names the source of the download, not its owner.
  - `icon_offer_download`: only the disabled checkbox of *Edit domain* while the field holds no valid domain.
  - `edit_domain_title`: the dialog has the download checkbox, and its action button follows it.
  - `refresh_icon`, `code_refresh_icon`: a tap asks for confirmation first unless `settings_icon_taps_toggle` is
    off (§4).
  - `domain_optional_label`: the domain is only stored; the icon comes from a tap on the code's icon.
- Policy rows:
  - `app_privacy_short`: English text and context replaced; the context says: "'Third-party' qualifies the
    **services** (third-party services for tracking or crash reporting), not the reports: German „keine
    Drittanbieterdienste für Tracking oder Absturzberichte“, never „Absturzberichte von Drittanbietern“. Check this
    in every language." The developer's role under the GDPR is in `app_privacy_controller_developer`.
  - `app_privacy_controller_heading`: English text and context replaced ("Who is responsible" becomes "Responsibility
    under the GDPR"): heading of the last section before *Changes*, for users in the EU: who is
    responsible under the GDPR; a noun phrase with the folder's name of the regulation (German „DSGVO“, French
    « RGPD »).
  - `app_privacy_controller_developer`: first paragraph of that section; "controller" is the GDPR's term (Art. 4(7)),
    in the folder's official wording of the regulation (German „Verantwortlicher“).
  - `app_privacy_controller_self`, `app_privacy_controller_org`: context only, now after
    `app_privacy_controller_developer` in the section before *Changes*.
  - `app_privacy_network_intro`: English text and context replaced: what every request has in common; "a site's
    app list" is the term *app list*.
  - `app_privacy_network_icons`: English text and context replaced: the lead-in of the list under *Site icons*,
    ending in a colon (French with a no-break space before it, per `LANGUAGES.md`) or the language's equivalent; it
    is followed by the three list items `app_privacy_network_icons_tap`,
    `app_privacy_network_icons_list` and `app_privacy_network_icons_code`, which the app draws with a bullet (no
    marker and no line break in any of these texts), and then the paragraph `app_privacy_network_icons_where`;
    "you" is the subject that the items continue where the language allows.
  - `app_privacy_network_icons_tap`, `app_privacy_network_icons_list`, `app_privacy_network_icons_code` (new rows):
    one list item each, in this order, after the lead-in `app_privacy_network_icons`; each says one way to request a
    site icon download. Common to the three: the item continues the lead-in grammatically where the language
    allows (English and German: lowercase verb phrase), otherwise a short clause of its own; each item is one
    action, optionally followed by its detail in parentheses; outside the parentheses the item has no second main
    clause (no ", which …" or "; …" continuation); the detail in parentheses may be a phrase or a short clause, as
    in the English and German `_tap`; **no final
    punctuation** (no period, comma, semicolon, colon, question or exclamation mark, ellipsis, or the script's
    equivalents; a
    closing parenthesis or quotation mark of the text itself is fine), in every language and also on the last item,
    because the closing sentence is a paragraph of its own; no list marker and no line break, since the app draws the bullet. `_tap`: keeps the **tap** and that only
    the confirmation can be turned off, tap first, then confirmation; quotes `settings_icon_taps_toggle` and names
    the Settings tab as the folder marks it. `_list`: built like `_tap`, the action (tap the quoted `download` in
    the list) and then, in parentheses, where the list is available, with no main clause of its own; "the list of
    missing site icons" as `passkey_icons_offer_title`; "the message about new passkeys" is the Snackbar
    `passkey_icons_snackbar`, not quoted. `_code`: "the download box" is `icon_offer_download_of` in *Code saved* (`after_save_title`) and in *Edit
    domain*.
  - `app_privacy_network_icons_where` (new row): the paragraph after the three items, not part of the list;
    "In each of these cases" refers to all three items and opens the sentence in every language; "the server named
    where you ask for it" is the site or host the dialog names, or, after a skipped confirmation, the site or domain
    shown in the entry's details; "parent domain" is the registrable domain (`example.com` for
    `login.example.com`), and "may" stays because KeltKey does not always try it; "refers it to" covers redirects
    and icons the site links on another host (keep one verb that covers both, not "redirect" alone).
  - `app_privacy_network_assetlinks`: English text and context replaced: the quoted label `allow`, "app list" as in
    the dialog; the last sentence on the app's name (read from Android only to show it, never stored, nothing about
    other apps stored or sent).
  - `app_privacy_network_icons_heading`, `app_privacy_network_assetlinks_heading`: context only, *Site icons* now
    comes first.
  - `app_privacy_phone_settings`: English text and context replaced: the stored states are the confirmation setting,
    the app-check permissions and the Snackbar marker (the last pointer to new passkeys without a site icon).
  - `app_privacy_updated`: English text replaced.
- Error rows (unchanged texts): `error_untrusted_browser` (`%1$s` = the browser's package name, e.g.
  `com.example.browser`, quoted with the folder's quotation marks; a browser that reports a website but is not on
  KeltKey's built-in list of trusted browsers, which names each browser by package name and signing certificate;
  "trusted browsers" = that list); `error_origin_outside_site` (`%1$s` = the host of the website the browser shows,
  e.g. `login.example.net`, `%2$s` = the site the passkey is for, e.g. `example.com`, both unquoted domains; the
  website may not use a passkey of that site); `error_several_signers` (`%1$s` = the app's package name, quoted; the
  app is signed with more than one certificate, which KeltKey does not support; in German two sentences, as in
  §5.7); `error_app_not_linked` (`%1$s` = the calling app's package name, e.g. `com.paypal.android.p2pmobile`, never a
  readable name, quoted with the folder's quotation marks; `%2$s` = the site's domain; the app list was downloaded
  but does not name this app); `error_asset_links_unavailable` (`%1$s` = the site's domain; the app list could not be
  downloaded, usually offline); `error_caller_not_verified`: only a safety net where KeltKey can name neither an app
  nor a site (an unreadable browser list, a browser that reports no website, a website address that is not HTTPS or
  cannot be read, a passkey of another site than the verified one). All six keep the dialog description "title: the
  product name "KeltKey" (`product_name`, in every build), single button `ok`" and "Literal "KeltKey"".
- `attestation_explanation_turn_off` and `app_privacy_attestation_chain`: English text and context as §13. The
  chain's context says that the text names the default, off after installation. `attestation_toggle`: context only,
  "off after installation".
- The count line becomes "Currently 415 translatable keys (399 `<string>`, 16 `<plurals>`) and 12 non-translatable
  keys."

### 8.5 Final report and `website-texts.md`

The website copies the policy from the texts at `origin/main` (`e92235a`, keltweb `cb450d9` with #4's conventions).
The implementation's final report, and `.agents/tasks/network-on-request/website-texts.md` regenerated from the
final `strings.xml`, list against that state, in English (`values/`) and German (`values-de-rDE`):

- changed (7): `app_privacy_short`, `app_privacy_phone_settings`, `app_privacy_network_intro`,
  `app_privacy_network_icons`, `app_privacy_network_assetlinks`, `app_privacy_attestation_chain`,
  `app_privacy_updated`;
- new (8): `app_privacy_controller_heading`, `app_privacy_controller_developer`, `app_privacy_controller_self`,
  `app_privacy_controller_org`, `app_privacy_network_icons_tap`, `app_privacy_network_icons_list`,
  `app_privacy_network_icons_code`, `app_privacy_network_icons_where`;
- removed (1): `app_privacy_network_site`;
- the new order: *Network connections* with *Site icons* before *Checking an app*, and *Responsibility under the
  GDPR* as the section before *Changes*;
- the keltweb checklist for the later website task (T20), in `gen/pages.mjs`'s app-privacy block list: under the
  subheading `app_privacy_network_icons_heading`, a `p` with `app_privacy_network_icons` (the lead-in), the `ul`
  helper with three `li`, `app_privacy_network_icons_tap`, `app_privacy_network_icons_list` and
  `app_privacy_network_icons_code`, then a `p` with `app_privacy_network_icons_where`; the block list's removed keys
  (`app_privacy_network_site`, `app_privacy_passkeys_app_name`, `app_privacy_controller_scope`) dropped; the new
  keys and the new order added; no policy text holds a `\n` any more, so the page needs no `<br>`;
- that `app_privacy_controller_scope` and `app_privacy_passkeys_app_name`, which earlier lists of this change named,
  no longer exist;
- that the other 33 folders were re-translated.

## 9. Documentation

- `AndroidManifest.xml`, the `INTERNET` comment: "Used only at the user's request: (1) the Digital Asset Links check
  of a native app, after the user allowed it for that site and app (network-on-request M4), and (2) site icons, when
  the user taps an icon and confirms (no confirmation if it is turned off), taps Download in the list of
  missing site icons, ticks the download box of the Edit domain dialog, or ticks the download box after saving a
  code. Each contacted host learns the phone's IP address and the time. No third-party service." The `<queries>`
  entry and its comment: §5.5.
- Code comments and KDoc of the list and the tap confirmation:
  - `authenticator/Authenticator.kt`, the comment on `icon = null`: "only on the user's request: the list of missing
    site icons or a tap (network-on-request M2, M3)";
  - `favicon/FaviconService.kt`, class KDoc: "… a tap on an icon, confirmed or with the confirmation turned off
    ([refresh]), *Download* in the list of missing site icons and the *Edit domain* tick ([fetchOnce]), and the
    ticks after saving a code ([applyCodeIconOffer]). …";
  - `ui/MainActivity.kt`, KDoc of `iconOfferVm`: "The icon Snackbar and the list of missing site icons
    (network-on-request M2, T2): activity-scoped, so a rotation keeps them.";
  - the KDoc of `PasskeyIconOfferViewModel`: "[resumed] decides the Snackbar at every resume of `MainActivity`; only
    [open] (*Show*) opens the dialog; [snackbarEnded] is the only writer of [AppSettings.iconSnackbarShown]; the
    dialog's ticks are never stored, and every closing drops them.";
  - the KDoc of `PasskeyIconOfferDialog`: "The list of missing site icons (network-on-request M2, §3.4), opened only
    by *Show*: one checkbox per site, all ticked, *All* above them with two or more sites; *Download* downloads the
    ticked sites; *Cancel*, back and an outside tap call [onDismiss].";
  - the KDoc of `IconTapDialog`: "The confirmation after a tap on a site icon while *Confirm before downloading a
    site icon* is on (network-on-request M3, §4.2), on the passkey and the code details. *Download* downloads this
    icon and, with the box ticked, turns the setting off; *Cancel*, back and an outside tap download nothing and
    change nothing.";
  - the KDoc of `confirmIconTapDownloads` in `AppSettings` and of the mirror in `MainActivity` cite M3.
- `README.md`:
  - the privacy bullet *Site icons*: "KeltKey downloads a site's icon directly from the site, and only when you ask:
    when you tap the icon on a passkey's or code's details (KeltKey asks for confirmation first unless you turned
    *Confirm before downloading a site icon* off in the Settings tab), when you tap *Download* in the list of missing
    site icons (KeltKey points out new passkeys without one, and *Show* in the Settings section *Site icons* opens the
    list too), or when you tick the download box of a code's domain dialog or of the dialog *Code saved*. …" (the
    rest unchanged);
  - the privacy bullet *App checks*: unchanged;
  - the passkey details list: "**fetch the site's icon again** by tapping the icon (KeltKey asks for confirmation
    first unless *Confirm before downloading a site icon* is off);";
  - *Showing a code*: "Long-press a row, or tap "…", to rename the code or give it a website domain. Tap its icon on
    the code's details to download the site's icon, or tick *Download the icon from …* in the domain dialog.";
  - *Settings*: "- **Site icons:** *Confirm before downloading a site icon*, on by default, and how many passkeys
    have no site icon, with *Show*." and "- **App checks:** how many apps you allowed KeltKey to check, with
    *Reset*."; the *Attestation* line reads "*Send attestation when a site asks for it*, off by default." (M11);
  - the privacy bullet *Attestation*: "… KeltKey then sends a certificate chain from Android." becomes "If *Send
    attestation when a site asks for it* is on in the Settings tab (it is off by default), KeltKey then sends a
    certificate chain from Android." (M11).
- `TECHNICAL.md`:
  - *Security model*, the Digital Asset Links bullet: "… Before the first check of an app for a site, KeltKey asks
    *Download the app list of ‹site›?* in the passkey flow, naming the app by its label (a `<queries>` entry for
    launcher apps makes it visible; otherwise the package name), before the fetch and before the biometric prompt;
    … If the downloaded list does not name the app, the error names its package name and the site; if the list
    cannot be downloaded, the error names the site. A browser not on the allowlist (which names each browser by
    package name and signing certificate), a browser's website outside the passkey's site and an app with several
    signers each get their own error, naming the browser or app by package name or the website and the site; several
    signers are refused because no standard defines which signer's hash goes into the `android:apk-key-hash` origin.
    … The Settings section *App checks* shows how many checks are allowed and resets them (network-on-request M4,
    M5, M6, M13, M14).";
  - *Security model*, *Site icons*: "KeltKey downloads a site's icon only on the user's request (network-on-request):
    never after a registration. A **tap on the site icon** on a passkey's detail screen asks *Confirm download*,
    naming the site, while *Confirm before downloading a site icon* (Settings, *Site icons*, on by default) is on:
    *Download* downloads this icon, and with *Skip this confirmation on future icon taps* ticked also turns the
    setting off; with the setting off, the tap downloads at once. After passkeys were created, a Snackbar *New
    passkeys without a site icon* when KeltKey next resumes, and the row *Passkeys without a site icon* in the
    expanded Settings section *Site icons*, open with *Show* the list *Missing site icons*: one checkbox per site of
    the passkeys without an icon (not in the trash, key present), all ticked, *All* above them; *Download (n)*
    downloads the icons of the ticked sites, *Cancel* nothing. …" (the rest of the bullet unchanged);
  - *Security model*, *Site icons for TOTP codes*: "… by a tap on the icon on its management screen, under the same
    confirmation rule as a passkey's, by the *Download the icon from …* tick of the *Edit domain* dialog (unticked
    each time it opens; its button then reads *Download*), or by the ticks of the dialog *Code saved*; …";
  - behaviour reference, passkey list bullet: "On the detail screen a **tap on the site icon** downloads it again,
    after a confirmation unless *Confirm before downloading a site icon* is off (network-on-request M3); after
    passkeys were created, a Snackbar when KeltKey next resumes opens the list of missing site icons (M2), and a
    broken passkey …";
  - behaviour reference, TOTP codes: "… and an optional domain; its site icon is downloaded only by a tap on the
    icon (M3) or with the *Edit domain* dialog's *Download the icon from …* tick (M7)"; where it describes the dialog
    after a save, it names the title *Code saved*, the domain checkbox before the download checkbox, and *Skip* with
    the action button *Apply* / *Download* (M15);
  - the Settings bullet of the behaviour reference names seven sections, *Passkey provider*, *Attestation*, *Site
    icons*, *App checks*, *TOTP codes*, *Start view* and *Hardware capabilities*, with the controls of §7: "*Site
    icons*: the explanation says what the *Confirm before downloading a site icon* switch does, followed by the row
    *Passkeys without a site icon* with their number and **Show**, hidden while no passkey lacks an icon; the control
    is that switch.";
  - *Security model*, the setting bullet: "The setting **Send attestation when a site asks for it** on the Settings
    tab is off by default (network-on-request M11). When it is off, …" (the rest unchanged);
  - a row `— | Internet access only on request | network-on-request` at the end of the *Specs* table.
- `ui/codes/IconOffer.kt`, KDoc of `iconOffer`: "… A code that already has a domain (typed with one) gets no domain
  offer, and without an image no offer at all: its icon comes from a tap on it or the *Edit domain* checkbox
  (network-on-request M7)."; KDoc of `afterSaveAction`: §6.3.
- `ui/codes/AfterSaveDialog.kt`, KDoc: §6.3.
- `ui/codes/DomainDialog.kt`, KDoc: "… The checkbox *Download the icon from …* starts unticked at every opening and
  is enabled only for a valid domain; without a tick nothing is downloaded, and the button reads *Save*; with it,
  *Download* (network-on-request M7, T11)."
- `ui/codes/CodesViewModel.kt`, KDoc of `setDomain`: "Sets or removes the code's domain: re-checked here with
  [EntryText.domain], refused for a ghost; an unchanged domain writes nothing (network-on-request T12), a changed one
  clears the icon; only with [download] is the icon fetched once (network-on-request M7). [input] is never logged."
- `ui/settings/SettingsScreen.kt`, KDoc: seven sections, *Site icons* and *App checks* after *Attestation* (M5).
- `TESTS.md`: checks 265–278 of `device-test.md` listed as ⬜ with these summaries:
  - 265 "**No Snackbar after the update, no fetch on registration** — the first start after the update shows
    no Snackbar and no dialog; a new passkey logs no `Favicon` line and shows the KeltKey chip, also in airplane
    mode.";
  - 266 "**The Snackbar and the list** — after a new passkey, returning to KeltKey shows "New passkeys without a
    site icon" with "Show" in the main views only; "Show" opens "Missing site icons" with one ticked row per site of
    the passkeys without an icon, sorted, without trashed or broken ones, "All" above them and "Download (n)", and
    nothing is fetched before "Download".";
  - 267 "**The Snackbar marker and the list's choices** — time-out, swipe and "Show" end the Snackbar until the
    next passkey; "Cancel", back and an outside tap download nothing and store nothing; unticking sites and "All"
    change the count, at 0 "Download" is disabled; "Download" fetches one icon per ticked site; the Snackbar waits,
    its time-out paused, on a received code's check screen, the typing and camera screens and a passkey's details,
    and appears on the list after them; closing the list from Settings leaves a shown Snackbar until it ends.";
  - 268 "**A tap asks for confirmation** — a tap on a passkey's icon asks "Confirm download" "From ‹site›" with the
    unticked box "Skip this confirmation on future icon taps"; "Cancel" downloads nothing and changes nothing, also
    with the box ticked; "Download" downloads this icon, and with the box ticked turns the confirmation off.";
  - 269 "**The confirmation off, and on again** — with *Confirm before downloading a site icon* off, passkey and
    code icons download at once; turned on, the confirmation comes back, for a code with its domain.";
  - 270 "**The first app check asks, Cancel refuses** — a native app's first passkey request shows "Download the app
    list of ‹site›?" with the app's name before any prompt and fetch; "Cancel" or back ends the request without an
    error dialog and without a `DAL:` line.";
  - 271 "**Allow is remembered, every request fetches** — after "Allow" the request succeeds and the count is 1;
    later requests do not ask but still fetch `assetlinks.json`; offline gives "KeltKey could not download the app
    list of ‹site›."";
  - 272 unchanged;
  - 273 "**Reset of the app checks** — Settings › *App checks*, expanded, › "Reset" sets the count to 0, disappears,
    and the next request asks again.";
  - 274 unchanged;
  - 275 "**The Edit domain checkbox** — "Download the icon from ‹domain›", unticked at every opening, disabled
    without a valid domain; the button reads "Save" without the tick and "Download" with it; only a tick downloads;
    an unchanged domain without the tick keeps the icon.";
  - 276 "**Settings sections and texts** — the seven Settings sections in order, the *Site icons* row in the
    explanation, the dialogs' texts, and the policy texts and order, in English and German.";
  - 277 unchanged;
  - 278 "**Code saved** — after saving a code from a picture with an `image` parameter, the dialog "Code saved"
    shows the reminder, "Also from this code:", the domain box before the icon box, and "Skip" with a disabled
    "Apply"; the domain alone gives "Apply", the icon "Download"; "Skip" and back apply nothing; a picture without an
    icon offer shows only the title, the reminder and "OK", which alone closes it."

  The summary line's tally lists 265–278 as not run. Notes appended (nothing else changed) to checks whose wording
  this change makes outdated: 38, 39 and 50 ("*(Since network-on-request, a registration no longer fetches the icon;
  see check 265.)*"), 45 and 46 ("*(Since network-on-request, the tap asks for confirmation first unless "Confirm
  before downloading a site icon" is off; see check 268.)*"), 137 and 147 ("*(Since network-on-request, a domain
  alone downloads nothing; see checks 274–275.)*"), 259 ("*(Since network-on-request, nine headings, with
  Responsibility under the GDPR before Changes; the network items are "Site icons", with a list of three items, and
  then "Checking an app", and they quote "Confirm before downloading a site icon", "Download" and "Allow" instead of
  "Download the icon"; see check 276.)*"), and 167 ("*(Since network-on-request, the dialog is "Code saved": the
  domain box comes first, the download box reads "Download the icon from ‹host›", also with a picture, there is no
  picture line, and "Skip" and "Apply" / "Download" replace "OK"; see checks 276 and 278.)*"). Where an earlier build
  of this change already appended a note to one of these checks, that note is replaced by the text above.

## 10. Error handling and validation

### 10.1 Failures

| Operation | Failure | Recoverable? | Caller receives | Log |
|---|---|---|---|---|
| `notePasskeyAdded` | unreadable value, any exception (an `apply()` disk failure is not reported) | yes | nothing; registration continues | WARN |
| `sites` flow | DB or Keystore exception | yes | empty list: no Snackbar, Settings row hidden, *Show* opens nothing | WARN |
| list `resumed()` | any exception | yes | no Snackbar at this resume; the marker stays | WARN |
| list `open()` | no eligible passkey left | — | no dialog | INFO |
| list `open()` | any exception | yes | no dialog | WARN |
| Snackbar marker write | failed commit | yes | the marker holds in memory for this process; the Snackbar is due again at the first resume after the process ends | WARN |
| list `download()` with no site ticked | refused (the button is disabled, so only a guard) | — | dialog closed, nothing downloaded | none |
| list download | any fetch failure | yes | no icon stored, no UI; the passkey stays in the list and the count | INFO / WARN (`FaviconService`, as today) |
| `confirmIconTapDownloads` read | `ClassCastException` | yes | on (asks) | WARN |
| `confirmIconTapDownloads` write | failed commit | yes | the in-memory preference and mirror hold the new value for this process | WARN |
| `refreshIcon(entity, false)` while the setting is on | refused | — | nothing happens | WARN |
| *Code saved* action with nothing ticked | not reachable (the button is disabled) | — | — | — |
| permission read | `ClassCastException` | yes | treated as empty: the user is asked | WARN |
| permission write (`allow`) | failed commit or unusable key | yes | this request continues; the permission holds in memory until the process ends, then the user is asked again (an unusable key: asked every time) | WARN |
| app label | `NameNotFoundException` (an app without a launcher activity, still hidden) | yes | package name shown | DEBUG |
| app check declined | *Cancel* or back | fatal for the request | `NotAllowedError`, no dialog, no fetch, no key | INFO |
| activity destroyed while asking | cancellation | fatal for the request | existing cancellation result | DEBUG |
| `DigitalAssetLinks.verify` | unchanged classes (on-device-passkeys §9) | unchanged | `NetworkError` / `SecurityError` with the dialog texts of §5.7 (`error_asset_links_unavailable` with the site; `error_app_not_linked` with package and site) | WARN |
| other caller check | browser not on the allowlist, several signers, website outside the site | no | `SecurityError` with `error_untrusted_browser`, `error_several_signers` or `error_origin_outside_site` and their values (§5.7) | WARN |
| other caller check | unreadable allowlist or no origin, origin not parsable or not HTTPS, verified site differs from the passkey's | no | `SecurityError` with `error_caller_not_verified` (safety net) | WARN |
| permissions `reset` | failed commit | yes | count shows what is stored | WARN |
| `setDomain` | unchanged; fetch failures as `FaviconService` | yes | — | as today |

### 10.2 External input

| Input | Rules | On failure |
|---|---|---|
| rpId (request JSON) | required for native callers; `RpIdValidator` (unchanged); second guard `[a-z0-9.-]{1,253}` in `AppCheckKey.encode` | `InvalidRequest` (unchanged); an unusable key is never stored and asks every time |
| package name (`CallingAppInfo`, system) | `[A-Za-z0-9_.]{1,255}` in `encode` | as above |
| signing certificate (`CallingAppInfo`) | exactly one signer (unchanged); SHA-256 is 32 bytes | `CallerNotVerified` (unchanged) |
| app label (`PackageManager`, chosen by the caller) | optional; sanitized (§5.5), at most 60 code points; shown only in the app-check question, never in an error text, never stored or logged | package name |
| stored permission entries (file) | string set; malformed entries never match | unreadable set counts as empty |
| *Edit domain* field | `EntryText.domain` (unchanged) | checkbox disabled, the button reads *Save*; *Save* shows `domain_error_invalid` |
| ticked sites of the list (UI state) | a subset of the open list's rpIds; an unknown rpId changes nothing (§3.2) | — |

### 10.3 Invariants and their owners

- **No `assetlinks.json` fetch without a permission for (rpId, package, certificate):** `CallerVerifier`, the only
  caller of `DigitalAssetLinks.verify` (T6); the activities cannot reach `DigitalAssetLinks` otherwise.
- **No icon download by tap without a confirmation while the setting is on:** the two view models'
  `refreshIcon(entity, confirmed)`, the only callers of `FaviconService.refresh` (T4).
- **No other icon download without a user answer:** each remaining `FaviconService` call site is inside a handler of
  a user answer (§12). `FaviconService` itself has no knowledge of the answer, so the call sites own this, and the
  audit of §12 checks it.
- **A permission is never shared across apps:** `AppCheckKey.encode` includes the certificate (T5).
- **The Snackbar marker only moves forward, and only on the Snackbar's end; the list stores nothing:**
  `PasskeyIconOfferViewModel.snackbarEnded` is the only writer of `iconSnackbarShown`, and only raises it;
  `notePasskeyAdded` is the only writer of `passkeysAdded`; the dialog's ticks live only in the view model's `offer`.
  The view model owns this because it is the only class that sees the Snackbar's end and the dialog.
- **An error text names only the package, host and site the refused check tested:** each `Refusal` is created only
  at the throw site of that check (§5.7: `CallerVerifier` and `DigitalAssetLinks`), with the values it tested, never
  the label (T18); `ProviderErrors.message` is the only place that turns a `Refusal` into a text.
- **The policy's list marker is drawn, never written:** `PolicyListItem` in `PrivacyPolicy.kt` is the only place a
  list marker exists (T20), so the app and the website (its `ul`) each draw their own; `PrivacyPolicyTest`
  (`iconListItemsInEveryFolder`) owns the guard that no folder's item text carries a marker, a line break or final
  punctuation, because translations are the layer where those slip in.

## 11. Testing

JVM unit tests, JUnit 4, in the existing style (no mocking library; fakes in the test file):

- `app/src/test/java/app/keltkey/ui/credentials/PasskeyIconOfferTest.kt`: `snackbarDue` (0/0 false, 1/0 true,
  equal false); `iconOfferSites` excludes trash, broken and with-icon candidates, groups two passkeys of one rpId
  into one site with both ids, sorts by rpId, gives an empty list for no eligible candidate; `missingCount` counts
  passkeys, not sites (two passkeys of one site and one of another: 3); `allState` gives ALL, NONE and SOME and
  ignores an rpId that is not in the list; `toggleAll` from ALL gives the empty set, from NONE and from SOME every
  rpId; `toggleSite` removes a ticked and adds an unticked rpId. The tests of `iconsPending` are removed.
- `app/src/test/java/app/keltkey/ui/codes/IconOfferTest.kt`: `afterSaveAction` for the four tick combinations
  (none → `APPLY_DISABLED`, domain → `APPLY`, icon → `DOWNLOAD`, both → `DOWNLOAD`).
- `app/src/test/java/app/keltkey/verification/AppCheckPermissionsTest.kt` with an in-memory `AppCheckStorage`:
  `encode` format (lowercase hex, separators); allow then `isAllowed` true; another certificate, package or rpId false;
  `count` and `reset`; an unusable key (`|` in the package, 31-byte certificate) is not stored; `read() == null`
  counts as empty; a failing `write` makes `allow` return false.
- `app/src/test/java/app/keltkey/provider/AppLabelTest.kt`: control and line-separator characters, whitespace runs,
  the 60-code-point cut with "…", empty → fallback, null → fallback.
- `app/src/test/java/app/keltkey/provider/ProviderErrorsTest.kt` (new): `message(e)` for each row of §5.7's
  `message` table: `UntrustedBrowser("com.example.browser")` gives `error_untrusted_browser` with
  `["com.example.browser"]`; `OriginOutsideSite("login.example.net", "example.com")` gives
  `error_origin_outside_site` with `["login.example.net", "example.com"]`; `SeveralSigners` gives
  `error_several_signers` with the package; `AppNotLinked` gives `error_app_not_linked` with `[package, rpId]`;
  `AppListUnavailable` gives `error_asset_links_unavailable` with `[rpId]`; `CallerNotVerified` and `OriginMismatch`
  without a refusal give `error_caller_not_verified` without arguments; `AssetLinksUnavailable` without one gives
  `error_internal`; `UserCancelled` and `AppCheckDeclined` give null, also with a refusal set. Only `message` is
  called (`log` needs `android.util.Log`).
- `PrivacyPolicyTest`: `shownKeys` follows §8.2 and §8.3 (no `app_privacy_controller_scope`,
  `app_privacy_network_site` or `app_privacy_passkeys_app_name`; `app_privacy_network_icons_heading`,
  `app_privacy_network_icons`, `app_privacy_network_icons_tap`, `app_privacy_network_icons_list`,
  `app_privacy_network_icons_code` and `app_privacy_network_icons_where` before
  `app_privacy_network_assetlinks_heading`; the four `app_privacy_controller_*` keys after `app_privacy_log`, before
  `app_privacy_changes_heading`); the subheading list puts `app_privacy_network_icons_heading` before
  `app_privacy_network_assetlinks_heading`; a new assertion in `sectionsFollowTheWebsiteOrder` pins the `LIST_ITEM`
  texts to exactly `app_privacy_network_icons_tap`, `app_privacy_network_icons_list` and
  `app_privacy_network_icons_code`, in this order; the KDoc and the size assertion read 54.
  A new test `iconListItemsInEveryFolder` (KDoc citing T20) reads, in
  `values/` and every registered folder, the five keys `app_privacy_network_icons`, `_tap`, `_list`, `_code` and
  `_where` and asserts, with the folder and key in each message: each is present and not blank; none contains the
  `\n` escape; none of the three items starts with a list marker (`–`, `-`, `•`, `·`, `*`, `・`) after trimming, or
  ends, after trimming, in final punctuation, exactly §8.3's set (`.` `,` `;` `:` `!` `?` `…` `。` `、` `，` `；` `：`
  `．` `！` `？` `،` `؛` `۔` U+00B7 U+0387); a closing bracket or quotation mark is allowed.
  The scope phrase is not checked mechanically in other folders (it is a translation); in `values/` and
  `values-de-rDE` the closing paragraph starts with "In each of these cases," and „In jedem dieser Fälle“.
- `TranslationCatalogTest` covers the new and changed keys in all folders.

`AttestationPolicyTest` already covers both values of the attestation setting and stays unchanged; the default
itself (M11) is `AppSettings` code and is pinned by device check 277 (T17).

Not unit tested (Android framework or UI): `AppSettings`, `SharedPreferencesAppCheckStorage`, the view models, the
Snackbar host, the dialogs, the Settings sections, the policy's list item layout (`PolicyListItem`, device check
276), the activities, the `<queries>` entry and `DigitalAssetLinks`;
they are covered by the gate's build and lint and by `device-test.md`. `CallerVerifier`'s throw sites need
`CallingAppInfo` (framework) and are checked by review against the throw-site table of §5.7. The texts
`error_app_not_linked`, `error_untrusted_browser`, `error_origin_outside_site` and `error_several_signers` need an
app whose site's app list does not name it, a browser outside the allowlist that uses KeltKey, a website outside its
passkey's site, or an app signed with several certificates; none of these can be produced reliably on a test
device, so `ProviderErrorsTest` and the catalog cover them.

## 12. Network call-site audit (expected final state)

`grep -rnE "openConnection|URLConnection|FaviconFetcher|HttpsGetter|FaviconService|faviconService|favicons\.|DigitalAssetLinks|assetLinks" app/src/main/java`
must show only these uses:

| Call site | Reached from |
|---|---|
| `FaviconFetcher`, `UrlConnectionHttpsGetter` (construction) | only in `AppContainer`, passed into `FaviconService` |
| `UrlConnectionHttpsGetter.get` → `openConnection` | `FaviconFetcher`, only through `FaviconService` |
| `DigitalAssetLinks.fetch` → `openConnection` | `DigitalAssetLinks.verify`, only from `CallerVerifier.verifyNative` after the permission gate (§5.2) |
| `FaviconService.refresh(credentialId, rpId)` | `CredentialListViewModel.refreshIcon`, guarded (§4.4), from *Download* in the tap confirmation or from a tap while the confirmation is off |
| `FaviconService.refresh(host, …)` | `CodesViewModel.refreshIcon`, guarded likewise |
| `FaviconService.fetchOnce` | `CodesViewModel.setDomain` only with the tick (§6.2); `PasskeyIconOfferViewModel.download`, only from *Download* in the dialog that *Show* opened, for the ticked sites (§3.2) |
| `FaviconService.applyCodeIconOffer` | `MainActivity.applyIconOffer` ← `AddCodeViewModel.afterSaveAnswered` ← the action button of *Code saved* (C1; downloads only when the icon is ticked, §6.3) |
| construction | `AppContainer` (`faviconService`, `assetLinks`, `callerVerifier`), and the view model factories in `MainActivity` |

Imports, KDoc and comments, the declarations of these types, and constructor parameters or fields that only hold them
are not call sites; every other line must match a row.

`Authenticator` and `AddCodeViewModel` no longer reference `FaviconService`. In addition,
`grep -rn GENERIC_USER_AGENT app/src/main/java` must show its definition in `net/UserAgent.kt` and its use in both
`UrlConnectionHttpsGetter.kt` and `DigitalAssetLinks.kt` (M6). Both outputs are recorded in
`.agents/tasks/network-on-request/`.

## 13. Attestation off by default (M11, T17)

### 13.1 Setting

`AppSettings.sendAttestation` reads `prefs.getBoolean(KEY_SEND_ATTESTATION, false)`. Everything else stays: the
`ClassCastException` branch (off, WARN), the setter with `commit()` and its WARN, the key `send_attestation`, and
`AttestationPolicy` (off gives `SETTING_OFF`, tag *none*). Nothing writes the setting at start or after the update.

- An install that never touched the switch has no `send_attestation` value, so it reads off after the update and
  every later registration sends no attestation. Passkeys created before keep their stored tag.
- An install whose user turned the switch on or off at least once keeps that stored value.
- A new install and a reinstall start off (`allowBackup="false"`, M9).

KDoc of the `AppSettings` class: "… so after a reinstall attestation is off again (network-on-request M11) and the
welcome acceptance is reset." KDoc of `sendAttestation`: "Whether a site that asks for attestation gets it. Default
off (network-on-request M11): an absent value counts as off, and so does a hand-edited file that holds a
non-boolean." `MainActivity`'s mirror becomes `private var sendAttestation by mutableStateOf(false)`; it is still
read in `onCreate` before `setContent`. The Settings screen shows no default of its own: the switch shows the stored
value, and the section's second paragraph states the default (§13.2).

### 13.2 Texts

| Key | English | German (`values-de-rDE`, binding) |
|---|---|---|
| `attestation_explanation_turn_off` (changed) | Attestation is off after installation. While it is off, %1$s does not behave exactly like a physical security key, because it does not offer attestation. If a site rejects a registration because of this, turn attestation on and try again. | Nach der Installation ist die Attestierung deaktiviert. Solange sie deaktiviert ist, verhält sich %1$s nicht genau wie ein physischer Sicherheitsschlüssel, weil es keine Attestierung anbietet. Lehnt eine Website deshalb eine Registrierung ab, aktiviere die Attestierung und versuche es noch einmal. |
| `app_privacy_attestation_chain` (changed) | Some sites ask for proof that a passkey's key is kept in secure hardware. The switch "Send attestation when a site asks for it" in KeltKey's Settings tab is off after installation. If it is on, KeltKey sends a certificate chain from Android when the passkey is created; otherwise it sends none. The chain contains no serial number or other device identifier. It shows the site the key's security level (StrongBox or TEE), the Android version and patch level, whether the phone's software is verified, and that the key belongs to KeltKey. | Manche Websites verlangen einen Nachweis, dass der Schlüssel eines Passkeys in sicherer Hardware liegt. Die Option „Attestierung senden, wenn eine Website danach fragt“ im Tab „Einstellungen“ von KeltKey ist nach der Installation deaktiviert. Ist sie aktiviert, sendet KeltKey beim Erstellen des Passkeys eine Zertifikatskette von Android, sonst nicht. Die Kette enthält weder eine Seriennummer noch eine andere Gerätekennung. Sie zeigt der Website die Sicherheitsstufe des Schlüssels (StrongBox oder TEE), die Android-Version und den Stand der Sicherheitsupdates, ob die Software des Smartphones verifiziert ist und dass der Schlüssel zu KeltKey gehört. |

`attestation_explanation` ("When on, …") and `app_privacy_attestation_linkable` ("Turning the setting off stops
this for new passkeys.") stay as they are: both are true for either default. The two changed keys are translated in
every catalog folder from the English text; each folder quotes its own `attestation_toggle` as today. The catalog
changes are listed in §8.4. The attestation change adds no key (count: §8.1).

### 13.3 Errors

| Operation | Failure | Recoverable? | Caller receives | Log |
|---|---|---|---|---|
| `sendAttestation` read | absent value | — | off | none |
| `sendAttestation` read | `ClassCastException` (unchanged) | yes | off | WARN |
| `sendAttestation` write | failed commit (unchanged) | yes | the switch shows the new value for this process | WARN |
