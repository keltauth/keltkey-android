# Tasks: internet access only on the user's request

Related: [requirements](requirements.md) · [design](design.md) · [device test](device-test.md)

Every Gradle command runs with the environment of [`keltkey-build-env.md`](../../steering/keltkey-build-env.md):
`ANDROID_HOME=/projects/sandbox/.android-sdk ANDROID_USER_HOME=/projects/sandbox/.android GRADLE_USER_HOME=/projects/sandbox/.gradle`.
Agent artifacts (audit output, notes) go to `.agents/tasks/network-on-request/`, never into the spec folder. Earlier
specs are not modified.

- [x] 1. **Shared User-Agent and the app check's request** — new `net/UserAgent.kt`; `UrlConnectionHttpsGetter` uses
  it; `DigitalAssetLinks.fetch` sets it and `useCaches = false` (design §5.6, M6, T10). (R3.6)
- [x] 2. **App-check permissions** — `verification/AppCheckPermissions.kt` (pure) and `verification/AppCheckStore.kt`;
  `AppContainer.appCheckPermissions` (design §5.1, T5). Unit test `AppCheckPermissionsTest` (design §11). (R3.2, R3.4)
- [x] 3. **Permission gate and error texts** — `AppCheckConsent` and the gate in `CallerVerifier.verifyNative`;
  `Reason.AppCheckDeclined` and its `ProviderErrors` mapping (design §5.2, §5.3, T6, T7). `AuthenticatorException`
  gets the sealed `Refusal` and `refusal`; `CallerVerifier` (`notVerified` for the `IllegalStateException` of
  `getOrigin`, `originMismatch` "origin not within rpId", the several-signers throw) and `DigitalAssetLinks` (its
  four throws in `verify`, `fetch`, `unavailable`) set them per the throw-site table of design §5.7, every other
  throw sets none; `ProviderErrors.message(e)` returns an `ErrorText` per the `message` table of design §5.7; both
  activities format it. Unit test `ProviderErrorsTest` (design §5.7,
  §11, M13, T18). (R3.1–R3.3, R3.7, R3.9)
- [x] 4. **Dialog in the provider activities** — `ProviderStatus.AskAppCheck` in `ProviderStatusScreen` with the
  placeholders of design §5.4 (title: rpId; body: app, rpId; question: none); `provider/AppCheckPrompt.kt` with
  `askAppCheck` and `appLabel` and its KDoc; `provider/AppLabel.kt` with `sanitizeAppLabel` and its test
  `AppLabelTest`; both activities pass the consent; the `<queries>` entry with its comment in `AndroidManifest.xml`
  (design §5.4, §5.5, M14, T8, T9). (R3.1, R3.3, R3.8)
- [x] 5. **No fetch after registration; the Snackbar marker** — `AppSettings.passkeysAdded`, `iconSnackbarShown`,
  `notePasskeyAdded`, and `iconOfferAnswered` with its key `icon_offer_answered` removed; `Authenticator` drops
  `favicons`, calls `notePasskeyAdded`, and its `icon = null` comment reads as design §9; `FaviconService` drops
  `fetchAfterRegistration`, and its KDoc reads as design §9; `AppContainer` wiring (design §3.1, M1, T1). (R1.1, R1.2)
- [x] 6. **The icon Snackbar and the list of missing site icons** — `ui/credentials/PasskeyIconOffer.kt`
  (`snackbarDue`, `iconOfferSites`, `missingCount`, `AllState`, `allState`, `toggleAll`, `toggleSite`; `iconsPending`
  removed) with `PasskeyIconOfferTest`; `PasskeyIconOfferViewModel` with `sites`, `snackbar`, `offer` (sites and
  ticked rpIds), `resumed`, `snackbarEnded`, `open` (every site ticked), `toggleSite`, `toggleAll`, `download` (the
  ticked sites only) and `dismiss`, and its KDoc; `pending`, `accept`, `decline` and `answer` removed;
  `PasskeyIconOfferDialog` with the body, *All* (two or more sites, tri-state, fixed above the scrolling rows), one
  toggleable checkbox row per site with `passkey_icons_offer_site` for N > 1, *Cancel* and *Download (n)* / disabled
  *Download*, and its KDoc; the new `ui/KeltKeySnackbarHost.kt`; `MainActivity` creates the shared
  `SnackbarHostState`, calls `resumed()` in `onResume` (nothing in `onCreate`), runs the Snackbar's effect in
  `setContent` outside the screen switch and shows the dialog in `AppScreen.MAIN` while `offer != null` only (no
  condition on `received`, `pending`, `importState` or `afterSave`), and its KDoc of `iconOfferVm` reads as design
  §9; the shared state goes to `CredentialListScreen`, `CodeListScreen` and `SettingsScreen` only; `CodesRoute`
  keeps its own state as `addSnackbarHostState` for its add, check, result and import screens, posts through
  `showMessage` to the state of the screen shown (add-screen jobs launched in the route's `scope`), and cancels them
  in `LaunchedEffect(inAdd)` only when `!inAdd`; every Snackbar host uses `KeltKeySnackbarHost` (design §3.2–§3.4,
  M2, T2, T3, T19). (R1.3–R1.12)
- [x] 7. **Tap confirmation** — `AppSettings.confirmIconTapDownloads` (key `confirm_icon_tap_downloads`, default
  `true`, unreadable = on) replaces `iconTapDownloads` and its key; `IconTapDialog(host, onDownload(skip), onDismiss)`
  with *From ‹site›*, the checkbox and *Download*, and its KDoc; in the detail screens and routes `confirmIconTaps` and
  `onSkipIconTapConfirmation` replace `iconTapDownloads` and `onAllowIconTaps`, with `onRefreshIcon(confirmed)`;
  `MainActivity` wiring (`updateConfirmIconTapDownloads`); in both view models `confirmIconTaps` replaces
  `iconTapsAllowed`, and `refreshIcon(entity, confirmed)` with its new refusal replaces the old one (design
  §4, M3, T4). (R2)
- [x] 8. **Domains and *Code saved*** — remove `fetchTypedIcon` and `AddCodeViewModel.onSaved`; the checkbox in
  `DomainDialog` and its action button *Save* / *Download*, and its KDoc; `CodesViewModel.setDomain(entity, input,
  download)` with the unchanged-domain rule; `AfterSaveAction` and `afterSaveAction` in `ui/codes/IconOffer.kt` with
  their test in `IconOfferTest`; `AfterSaveDialog` with the title `after_save_title`, the reminder,
  `after_save_also`, the domain checkbox before `icon_offer_download_of` with `offer.iconHost`, *Skip* and the action
  button with an offer (back = *Skip*, no outside dismissal), *OK* alone without one, `SectionHeading` and
  `icon_offer_title` removed, and its KDoc (design §6, §9, M7, M12, M15, T11, T12, T21). (R4)
- [x] 9. **Settings sections *Site icons* and *App checks*** — `SettingsScreen` (the two sections, the switch
  *Confirm before downloading a site icon*, `IconsMissingRow` at the end of the *Site icons* explanation while the
  count is above 0, *Reset* in the explanation while the count is above 0, `KeltKeySnackbarHost`, KDoc; no
  `iconsPending`) and `MainActivity` state (`iconsExplained`, `appChecksExplained`, `iconsMissing`,
  `onShowIconOffer`, `confirmIconTapDownloads`, `appChecksAllowed` read in `onCreate` and `onResume`, reset) (design
  §7, M5, T13). (R5, R3.5)
- [x] 10. **Attestation off by default** — `AppSettings.sendAttestation` reads `getBoolean(KEY_SEND_ATTESTATION,
  false)`; the class and property KDoc; `MainActivity`'s mirror starts as `false`; nothing writes the setting at start
  (design §13.1, M11, T17). (R9.1, R9.2)
- [x] 11. **Strings, all folders** — in `values/strings.xml` and every catalog folder of `i18n/LANGUAGES.md`: the
  group *Internet access on request* in the order of design §8.1; the new keys `download`, `download_count`,
  `icon_tap_skip_confirmation`, `passkey_icons_offer_all`, the plurals `passkey_icons_offer_site` (every quantity the
  language needs), `after_save_title`, `after_save_also`, `after_save_apply`, `app_privacy_controller_developer`,
  `app_privacy_network_icons_tap`, `app_privacy_network_icons_list`, `app_privacy_network_icons_code` and
  `app_privacy_network_icons_where`;
  `passkey_icons_offer_skip` renamed `after_save_skip`; the removed keys `passkey_icons_offer_hint`,
  `passkey_icons_offer_download`, `icon_offer_title`, `app_privacy_controller_scope`, `app_privacy_network_site` and
  `app_privacy_passkeys_app_name` deleted (the round-2 removals `icon_offer_image`, `settings_network_heading` and
  `settings_network_explanation` stay absent); the changed texts (`icon_tap_title`, `icon_tap_body`, `passkey_icons_offer_title`,
  `passkey_icons_offer_body`, `settings_icon_taps_toggle`, `settings_icon_taps_explanation`, `app_privacy_short`,
  `app_privacy_controller_heading`, `app_privacy_network_intro`, `app_privacy_network_icons`,
  `app_privacy_network_assetlinks`, `app_privacy_phone_settings`, `app_privacy_updated`) and the texts already set
  by this change (`error_*` of design §5.7, `icon_offer_download_of`, `app_check_*`,
  `settings_app_checks_explanation`, `attestation_explanation_turn_off`, `app_privacy_attestation_chain`); the
  privacy group in display order (design §8.1). English and German exactly as design §3.4, §4.2, §5.4, §5.7, §6.2,
  §6.3, §7, §8.2, §8.3 and §13.2; `app_privacy_network_icons` only the lead-in, the three item keys without marker,
  line break or final punctuation, and `app_privacy_network_icons_where` opening with the folder's "In each of these
  cases," in every folder (T20); `icon_tap_skip_confirmation`, `settings_icon_taps_toggle` and
  `app_privacy_network_icons_tap` keep the tap and never say
  "automatically"; the other 33 folders translated from the English text and the catalog contexts, following each
  registry row (form of address, button verb form, quotation marks for the quoted app name and the quoted labels)
  and the conventions of R7.3 (tab names, ja オン/オフ, de-CH "ss", fr-CA spacing); every folder's
  `app_privacy_short` checked for "third-party" qualifying the services. `POLICY_SECTIONS` per design §8.2 and §8.3;
  `PolicyStyle.LIST_ITEM` and `PolicyListItem` in `PrivacyPolicy.kt` (design §8.3, T20); `PrivacyPolicyTest`
  follows, with 54 shown texts, the `LIST_ITEM` assertion and the new `iconListItemsInEveryFolder`
  (§8.3's final-punctuation set); remove `iconListLinesInEveryFolder` (design §8.1–§8.3, §11, M8, M12, T14, T15, T20).
  (R6.1–R6.4, R7.1, R7.3, R9.3, R10)
- [x] 12. **Catalog** — `i18n/TRANSLATION_KEYS.md` per design §8.4: the new, renamed and deleted rows, the moved
  policy rows, the term *confirmation*, the changed texts and contexts, the context-only updates, the error rows
  (the allowlist by package name and signing certificate, the safety net with a browser that reports no website),
  the rows of the lead-in, the three list items (no final punctuation in any language) and the closing paragraph,
  and the contexts and the term that now name an item key instead of `app_privacy_network_icons`; the count line
  "Currently 415 translatable keys (399 `<string>`, 16 `<plurals>`) and 12 non-translatable keys." (R6.3, R6.4,
  R7.1)
- [x] 13. **Docs** — manifest `INTERNET` comment; `README.md` (privacy bullets *Site icons*, *App checks* and
  *Attestation*, passkey details list, *Showing a code*, *Settings* list); `TECHNICAL.md` (security model with the
  Digital Asset Links, *Site icons*, *Site icons for TOTP codes* and attestation-setting bullets, the behaviour
  reference's passkey-list, TOTP-codes and Settings bullets, *Specs* row); the KDoc of `iconOffer` and
  `afterSaveAction` in `ui/codes/IconOffer.kt` and of `setDomain` in `ui/codes/CodesViewModel.kt`; `TESTS.md`
  (checks 265–278 as ⬜ with the summaries of design §9, the tally, the notes on checks 38, 39, 45, 46, 50, 137,
  147, 167, 259; the note on 259 names "a list of three items") per design §9. (R7.2, R9.4)
- [x] 14. **Gate** — `./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug` passes; no lint baseline or
  suppression added. (R8.1)
- [x] 15. **Call-site audit** — run both greps of design §12 (the network surface and `GENERIC_USER_AGENT`), compare
  with its table, save the output as `.agents/tasks/network-on-request/call-sites.txt`. Any extra call site is fixed
  in code, not explained. (R8.2, R3.6, acceptance criterion 9)
- [x] 16. **Final report and website texts** — every changed, new and removed policy text in English and German
  against `origin/main` and the new order (design §8.5), also written to
  `.agents/tasks/network-on-request/website-texts.md`; the keltweb checklist of design §8.5 (lead-in `p`, `ul` with
  three `li`, closing `p`, the stale keys of the block list); the audit result, the test count, and the device checks
  265–278 left for the maintainer. (R6.5)
