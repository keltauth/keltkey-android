# Requirements: internet access only on the user's request

Related: [design](design.md) · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [i18n rules](../../steering/keltkey-i18n.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md)

## Introduction

The developer receives no data from KeltKey, so the developer must not decide either that the app contacts a site.
After this change every HTTPS request KeltKey makes results from an explicit user action or from a standing
permission that the user granted in a dialog which states what is contacted and when. The bundled privacy policy
says so, with its network section grouped by purpose, and gains a section *Responsibility under the GDPR* at the
end.

Today KeltKey contacts sites without asking in six places: the favicon fetch after a passkey registration (P1), a
tap on a passkey's or code's icon (P2, C4), the Digital Asset Links check of a native app (P3), and the favicon fetch
after a typed code's domain or an edited domain is saved (C2, C3). The icon offer after saving a code from a QR code
or picture (C1) already asks; it becomes the dialog *Code saved*, and its texts follow the uniform download texts
(Requirement 10).

In the same change the setting *Send attestation when a site asks for it* becomes off by default (Requirement 9).

The maintainer's decisions are recorded in the [design's decision log](design.md#0-decision-log-authority), which is
the authority.

## Glossary

- **Site icon:** the favicon (or a code's QR picture) that KeltKey downloads with `FaviconService` and shows in the
  icon chip of a passkey or TOTP code.
- **List of missing site icons:** the dialog *Missing site icons* with one checkbox per site of the passkeys without
  an icon, from which the user downloads the ticked sites' icons (P1). It is opened by *Show* in the icon Snackbar or
  in the Settings section *Site icons*.
- **Icon Snackbar:** the Snackbar *New passkeys without a site icon* with the action *Show*.
- **Snackbar marker:** the Snackbar is due while passkeys were added since it was last shown. It is the only marker;
  the list stores nothing.
- **Tap confirmation:** the dialog *Confirm download* after a tap on a site icon, and the setting *Confirm before
  downloading a site icon* (on by default) that decides whether it is shown, shared by passkeys and codes (P2/C4).
  Turning it off skips only the confirmation; a download still needs a tap.
- **Code saved:** the dialog after saving a code from a QR code, a picture or a link, with the delete reminder and
  the icon offer of C1.
- **App check:** the Digital Asset Links check of a native (non-browser) caller: a GET of
  `https://<rpId>/.well-known/assetlinks.json` (P3).
- **App-check permission:** the user's standing permission for one rpId and one calling app, identified by package
  name and signing-certificate SHA-256.
- **Eligible passkey:** a passkey that is not in the trash, whose Keystore key exists, and that has no stored icon.
- **Main views:** the Passkeys and Codes lists and the Settings tab, the only screens that show the icon Snackbar.
- **App list:** the file `https://<rpId>/.well-known/assetlinks.json`, the list of apps a site names as its own; the
  term the dialog, Settings, error texts and policy use for it.

## Requirements

### Requirement 1: No icon download after registration; one list behind a Snackbar (P1)

**User Story:** As a user, I want KeltKey to download site icons for new passkeys only after I chose them, to point
me to new passkeys without an icon without interrupting me, and to choose in one list which sites' icons to download.

1. Creating a passkey SHALL NOT contact any site for its icon.
2. Each successful registration SHALL be counted, so that KeltKey knows whether passkeys were added since the icon
   Snackbar was last shown. Counting SHALL never delay or fail the registration.
3. WHEN `MainActivity` resumes (`onResume`, which includes a fresh start), IF passkeys were added since the icon
   Snackbar was last shown AND at least one eligible passkey exists, THEN KeltKey SHALL show the icon Snackbar
   (design §3.4). No other condition SHALL apply. Only the main views SHALL draw it; while another screen is shown,
   it SHALL wait and appear when a main view is shown again.
4. The icon Snackbar SHALL end on time-out, on a swipe and on *Show*; each SHALL set the Snackbar marker, so it
   returns only after more passkeys are added. It SHALL NOT start a download. It SHALL queue with the other
   Snackbars of the main views as Material queues them; no Snackbar SHALL dismiss another.
5. The list SHALL NOT open by itself. *Show* in the icon Snackbar or in Settings (R5.2) SHALL open it, with one
   checkbox row per site of all eligible passkeys, each site once, sorted, and the texts of design §3.4. A row SHALL
   show "(N passkeys)" after the site only when the site has N > 1 eligible passkeys.
6. Passkeys without an icon SHALL NOT by themselves raise the icon Snackbar. After the update, with no passkey added
   yet, the Snackbar SHALL NOT appear.
7. Every row SHALL be ticked when the list opens. With two or more sites, a tri-state checkbox *All* SHALL stand above
   the scrolling rows, show whether all, none or some sites are ticked, and on a tap tick all (from none or some) or
   clear all (from all). With one site there SHALL be no *All*.
8. The confirm button SHALL read *Download (n)*, n the number of ticked sites; at 0 it SHALL be disabled and read
   *Download*. *Download* SHALL download the icon of each ticked site once and store it on every eligible passkey of
   that site, and nothing for an unticked site.
9. *Download*, *Cancel*, back and an outside tap SHALL all close the list. None of them SHALL store anything but the
   downloaded icons; the next *Show* SHALL start with every site ticked again. The Snackbar marker SHALL change only
   when the Snackbar ends.
10. The Snackbar and the list SHALL work independently of the setting of Requirement 2.
11. The red dot on the Settings tab SHALL stay as it is (shown only while KeltKey is not the enabled passkey
    provider); icons SHALL add no dot.
12. TalkBack SHALL read each row of the list, and *All*, as one checkbox with its label and state.

### Requirement 2: Icon taps ask for confirmation unless turned off (P2, C4)

**User Story:** As a user, I want an accidental tap on an icon not to contact a site, and I want to be able to skip
this confirmation for future taps, without anything ever being downloaded without a tap.

1. Settings SHALL have a switch *Confirm before downloading a site icon* (German *Vor dem Herunterladen eines
   Website-Symbols nachfragen*), shared by passkeys and codes, on after installation. Its stored value SHALL be
   `confirm_icon_tap_downloads` (default `true`); the earlier key `icon_tap_downloads` SHALL NOT be read, and nothing
   SHALL be migrated.
2. WHILE it is on, a tap on the site icon on a passkey's or code's details SHALL show the dialog *Confirm download*
   with the line *From ‹site›* (the passkey's site or the code's domain) and the checkbox *Skip this confirmation on
   future icon taps*, unticked each time the dialog opens, with the texts of design §4.2, and SHALL download nothing
   until *Download*.
3. *Download* SHALL download this one icon; with the box ticked it SHALL also turn the setting off. *Cancel*, back
   and an outside tap SHALL download nothing and leave the setting unchanged, also with the box ticked.
4. WHILE it is off, a tap SHALL download the icon at once. Turning it on SHALL bring the dialog back for the next
   tap.
5. The setting SHALL affect only icon taps, not the list of Requirement 1 or the dialogs of Requirement 4.
6. In every language, the checkbox, the switch, its explanation and the policy SHALL keep the tap and present the
   setting as a confirmation step that can be skipped; none SHALL say that icons download automatically.

### Requirement 3: App checks need a permission per site and app (P3)

**User Story:** As a user, I want KeltKey to ask me before it contacts a site to check an app, and to know that it
then contacts the site on every request of that app.

1. BEFORE the first app check for a given rpId and calling app, `CreatePasskeyActivity` and `GetPasskeyActivity`
   SHALL show a dialog with the texts of design §5.4, before any network request and before the biometric prompt.
   Its title SHALL name the site and say "download"; its body SHALL name the app in quotation marks.
2. The permission SHALL be keyed by rpId, package name and signing-certificate SHA-256, so a different app that
   reuses a package name does not inherit it. One permission SHALL cover both creating and using a passkey.
3. *Allow* SHALL store the permission and continue with the app check. *Cancel* (and back) SHALL end the request with
   `NotAllowedError`, without an error dialog, without any network request and without a key being generated or used.
4. WITH a stored permission, KeltKey SHALL NOT ask again and SHALL fetch `assetlinks.json` on every request (no
   cache), as today.
5. Settings SHALL show how many app-check permissions are stored and SHALL offer to reset them all.
6. The app check SHALL send the same fixed, generic User-Agent as the favicon requests.
7. Browser callers (privileged path) SHALL stay unchanged apart from their error texts (R3.9): no dialog, no network
   request.
8. The dialog SHALL name the calling app by its sanitized label where Android lets KeltKey read it, which the
   manifest's `<queries>` entry for launcher apps allows (design §5.5), and by its package name otherwise. The label
   SHALL be shown only, never stored or logged.
9. Each caller refusal SHALL have its own error text (design §5.7), naming apps and browsers by their **package
   name**, never by their label:
   - a browser not on the privileged-browser allowlist (which names each browser by package name and signing
     certificate): the browser (`error_untrusted_browser`);
   - a browser's website outside the passkey's site: the website's host and the site (`error_origin_outside_site`);
   - an app not signed with exactly one certificate: the app (`error_several_signers`);
   - an app list that was downloaded but does not name the calling app (or cannot be parsed): the app and the site
     (`error_app_not_linked`);
   - an app list that cannot be downloaded: the site (`error_asset_links_unavailable`).

   `error_caller_not_verified` SHALL remain only as a safety net where KeltKey can name neither an app nor a site:
   an unreadable browser allowlist or a missing origin, an origin that cannot be parsed or is not HTTPS, and a
   verified site that differs from the chosen passkey's site.

### Requirement 4: No download on entering a domain (C2, C3); the dialog *Code saved* (C1)

**User Story:** As a user, I want typing a domain not to contact the site unless I ask for the icon, and I want the
dialog after saving a code to say what happened and what its button will do.

1. Saving a typed code with *Domain (optional)* SHALL store the domain and SHALL NOT download anything.
2. The *Edit domain* dialog SHALL have a checkbox *Download the icon from ‹domain›* (the existing
   `icon_offer_download_of`), unticked each time the dialog opens. Without a tick, saving SHALL download nothing.
3. The checkbox SHALL be enabled only while the field holds a valid domain; it SHALL name that domain.
4. The *Edit domain* action button SHALL read *Save* while the checkbox is unticked and **Download** while it is
   ticked; while the field holds no valid domain the checkbox SHALL be disabled and the button SHALL read *Save*.
5. Saving the unchanged domain SHALL keep the stored icon; with the tick it SHALL download the icon again.
6. The add-code *Domain (optional)* field SHALL get no checkbox.
7. After a code is saved from a QR code, a picture or a link, the dialog SHALL have the title *Code saved*; for a
   picture it SHALL show the delete reminder `picture_delete_code`; with an icon offer it SHALL then show *Also from
   this code:*, the checkbox *Set the domain to ‹domain›* (when a domain can be set) and then *Download the icon from
   ‹host›*, with the host the download contacts (the picture's host or the site), both unticked. There SHALL be no
   line `icon_offer_image` and no heading *Site icon*.
8. With an icon offer, the dialog SHALL have *Skip* and an action button: nothing ticked → *Apply*, disabled; only
   the domain ticked → *Apply*; the icon ticked, with or without the domain → **Download**. *Skip* and back SHALL
   close it and apply nothing; the code SHALL stay saved. An outside tap SHALL do nothing. What a tick does SHALL
   stay unchanged.
9. Without an icon offer, the dialog SHALL show the title, the reminder and a single *OK*, which alone closes it.

### Requirement 5: Settings tab

1. The Settings tab SHALL get two collapsible sections, *Site icons* (German *Website-Symbole*) and *App checks*
   (German *App-Prüfungen*), between *Attestation* and *TOTP codes*, built like the *Passkey provider* section:
   controls below the header, the explanation collapsed. There SHALL be no section *Internet access* and no general
   explanation of internet access.
2. *Site icons* SHALL show the switch of Requirement 2 below the header. The row *Passkeys without a site icon: N*
   with the button *Show* (opens the list of Requirement 1) SHALL stand at the end of the collapsed explanation,
   after the switch's explanation, and SHALL be hidden while N is 0. N SHALL always be the current number of
   eligible passkeys.
3. *App checks* SHALL show the row *Allowed app checks* with the count of Requirement 3.5 below the header; its
   explanation and the *Reset* button SHALL be in the collapsed part, *Reset* only while the count is above 0.
4. Both sections SHALL be shown whether TOTP codes are on or off.

### Requirement 6: Privacy policy

1. The policy texts SHALL change in every catalog folder as design §8 defines:
   - *The essentials* (`app_privacy_short`) SHALL end with "The developer receives no data from the app.";
   - the section *Responsibility under the GDPR* SHALL stand at the end, directly before *Changes*, with the new
     first paragraph `app_privacy_controller_developer` and then `app_privacy_controller_self` and
     `app_privacy_controller_org`; `app_privacy_controller_scope` SHALL be removed;
   - *Network connections* SHALL be grouped by purpose: the intro with what every request has in common (only on
     request, HTTPS directly from the phone, no third-party service, IP address and time, the server's own privacy
     policy, the generic User-Agent, no cookies), then *Site icons* with the three ways to request a download as a
     list and, as a paragraph of its own after the list that opens with "In each of these cases,", where a download
     goes, then *Checking an app*, which includes the app's name; `app_privacy_network_site`
     and `app_privacy_passkeys_app_name` SHALL be removed;
   - the list of stored states (`app_privacy_phone_settings`) SHALL name the confirmation setting, the app-check
     permissions and whether passkeys were created since the Snackbar was last shown;
   - the date; and, as design §13.2 defines, the *Attestation* paragraph `app_privacy_attestation_chain`.
2. The German (`values-de-rDE`) texts SHALL be exactly those of design §8 and §13.2 (German is binding). The English
   texts SHALL be exactly those of design §8 and §13.2; every other folder SHALL be translated from them following
   the catalog contexts.
3. The catalog context of `app_privacy_short` SHALL say that "third-party" qualifies the services, not the reports,
   and every folder SHALL be checked for this.
4. The list in *Site icons* SHALL be a real list with one key per item (design M8, T20): the lead-in
   `app_privacy_network_icons`, the items `app_privacy_network_icons_tap`, `app_privacy_network_icons_list` and
   `app_privacy_network_icons_code`, and the closing paragraph `app_privacy_network_icons_where`, in every folder.
   The app SHALL draw each item with a bullet and a hanging indent (wrapped lines aligned under the text, not under
   the bullet), and the closing sentence as a normal paragraph. No string SHALL contain a list marker or a line
   break, and no item SHALL end in final punctuation (design §8.3), in any language.
5. The final report SHALL list every changed, new and removed policy text (en and de) against the website's copy
   (`origin/main`), and `.agents/tasks/network-on-request/website-texts.md` SHALL be regenerated with them (design
   §8.5).

### Requirement 7: Translations and docs

1. Every new, changed, renamed, removed or re-used string SHALL be updated in `values/strings.xml`, every catalog
   folder of `i18n/LANGUAGES.md` and `i18n/TRANSLATION_KEYS.md`, per `keltkey-i18n.md`.
2. `README.md`, `TECHNICAL.md` (behaviour reference, security model, *Specs* table), `TESTS.md`, the manifest's
   `INTERNET` comment and the comment of its `<queries>` entry SHALL describe the new behaviour; no code comment
   SHALL describe an icon offer at start (design §9).
3. Every translation SHALL keep the conventions each folder already applies: tab names marked as the folder's
   `settings_totp_explanation` marks the Codes tab, ja オン/オフ in policy texts, de-CH "ss", fr-CA spacing.
4. Earlier specs SHALL NOT be modified.

### Requirement 8: Verification

1. `./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug` SHALL pass.
2. Every call site of `openConnection`, `FaviconService` and `DigitalAssetLinks` SHALL be reachable only from a user
   action or permission of Requirements 1–4 (design §12).
3. `device-test.md` SHALL list checks for P1 (Snackbar, marker, list), P2/C4, P3 (dialog texts, app name,
   download-failed text), C2/C3, *Code saved*, the Settings sections, the texts and the attestation default.

### Requirement 9: Attestation off by default

**User Story:** As a user, I want KeltKey to send attestation only after I turned it on, so that sites cannot link
my passkeys unless I chose to allow it.

1. The setting *Send attestation when a site asks for it* SHALL be off after installation and after a reinstall.
2. An install that never changed the setting SHALL read it as off after the update; a value the user stored SHALL be
   kept. There SHALL be no migration.
3. The Settings explanation of the *Attestation* section and the policy's paragraph `app_privacy_attestation_chain`
   SHALL say that the setting is off after installation, with the texts of design §13.2.
4. `README.md` and `TECHNICAL.md` SHALL state the default as off.

### Requirement 10: Uniform download texts

1. Every control that starts a download SHALL say "download" (its dialog's title, or the checkbox or button that
   starts it); controls that only open a dialog (the icon Snackbar, the Settings *Show*) need not.
2. Dialogs and Settings texts SHALL say "download", never "contacts", and SHALL NOT mention the IP address.
3. A choice that lasts beyond the current request SHALL say so: the app-check dialog, the tap dialog's checkbox
   ("on future icon taps") and the app-check explanation.
4. The English and German texts SHALL be exactly those of design §3.4, §4.2, §5.4, §5.7, §6.2, §6.3 and §7.

## Acceptance criteria

1. Registering a passkey in airplane mode or online logs no `Favicon` line and makes no request for its icon.
2. After a registration, returning to KeltKey (a fresh start or a resume from the background) shows the icon
   Snackbar "New passkeys without a site icon" with "Show" in the main view shown, and no dialog by itself; on a
   detail, add, check, result or import screen it is not shown and appears on returning to a main view. "Show" opens
   "Missing site icons" with one ticked row per eligible site, each once and sorted, "(N passkeys)" only for N > 1;
   neither a passkey in the trash nor a broken passkey nor a passkey with an icon is listed.
3. A Snackbar that timed out, was swiped away or whose "Show" was tapped does not return at a later resume until
   another passkey is created. Closing the list from Settings while a Snackbar is due does not end it.
4. In the list, "All" (shown with two or more sites) ticks all or clears all and shows a partial state for some;
   the button reads "Download (n)" for n ticked sites and is disabled as "Download" at 0; "Download" stores the icons
   of the ticked sites only; "Cancel", back and an outside tap download nothing, and the next "Show" has every site
   ticked again. The Settings row stays at the end of the expanded explanation (or disappears at 0).
5. With *Confirm before downloading a site icon* on (as after installation), a tap on a passkey's or code's icon
   shows "Confirm download" with "From ‹site›" and the unticked box "Skip this confirmation on future icon taps";
   *Cancel* downloads nothing and leaves the switch on, also with the box ticked; *Download* downloads the icon and
   leaves the switch on; *Download* with the box ticked downloads and turns the switch off; with the switch off, a
   tap downloads at once.
6. A native app's first passkey request for an rpId shows the dialog of design §5.4 ("Download the app list of
   ‹site›?", the app named in quotation marks, "PayPal" rather than `com.paypal.android.p2pmobile`) before any
   request; *Cancel* gives the app `NotAllowedError` and logs no `DAL:` line; *Allow* is remembered, and every later
   request fetches `assetlinks.json` without asking.
7. A different app, or the same package name with another signing certificate, for the same rpId is asked again.
8. *Reset* in the expanded *App checks* section sets the count to 0, disappears, and makes every app ask again.
9. The `assetlinks.json` request carries the User-Agent `Dalvik/2.1.0 (Linux; U; Android)`: the audit of task 15
   shows `GENERIC_USER_AGENT` set in both `UrlConnectionHttpsGetter.kt` and `DigitalAssetLinks.kt`.
10. Offline, an allowed app's request shows "KeltKey could not download the app list of ‹site›. Make sure you are
    online and try again."; `ProviderErrorsTest` pins the text and arguments of each refusal of R3.9 and the safety
    net `error_caller_not_verified`.
11. Saving a typed code with a domain downloads nothing; the *Edit domain* dialog downloads only with its tick, its
    checkbox reads "Download the icon from ‹domain›", and its button reads "Save" without the tick and "Download"
    with it.
12. After saving a code from a picture with an `image` parameter, the dialog "Code saved" shows the reminder, "Also
    from this code:", "Set the domain to ‹domain›" before "Download the icon from ‹picture host›", no picture line,
    and "Skip" with a disabled "Apply"; the domain tick gives "Apply", the icon tick "Download"; "Skip" and back apply
    nothing. A code from a picture without an icon offer shows the title, the reminder and "OK".
13. The Settings tab shows *Site icons* and *App checks* between *Attestation* and *TOTP codes* and no *Internet
    access*; the policy shows *The essentials* ending with "The developer receives no data from the app.", *Network
    connections* with the intro, *Site icons* (the lead-in, three bulleted items whose wrapped lines align under
    their text, and then the unindented paragraph "In each of these cases, the download goes to …") and *Checking an
    app*, and *Responsibility
    under the GDPR* before *Changes*, with the texts of design §8, in English and German.
14. `TranslationCatalogTest`, `PrivacyPolicyTest`, `ProviderErrorsTest`, `PasskeyIconOfferTest`, `IconOfferTest` and
    the other unit tests pass; lint reports no missing or extra translation; no catalog folder holds a removed key.
15. The call-site audit of design §12 finds no other network path.
16. With no stored `send_attestation` value, the *Attestation* switch is off, and a registration at a site that asks
    for `direct` attestation logs `decision=SETTING_OFF` and tags the passkey *none*.

## Out of scope

- Caching `assetlinks.json` or any icon.
- Per-entry management of app-check permissions (only *reset all*).
- Raising the icon Snackbar between two resumes of `MainActivity` (without split screen, KeltKey cannot create a
  passkey while `MainActivity` is resumed; in split screen, such a passkey waits for the next resume).
- `QUERY_ALL_PACKAGES` or any package visibility beyond the launcher intent.
- Device checks of the texts `error_app_not_linked`, `error_untrusted_browser`, `error_origin_outside_site` and
  `error_several_signers` (their cases cannot be produced reliably on a test device; unit tests cover them).
- Migrating existing permissions, icons or the values earlier builds of this change stored (`icon_tap_downloads`,
  `icon_offer_answered`): after the update every (site, app) asks once, and the confirmation is on.
- Backup of the new settings: `allowBackup="false"`, so a reinstall resets them.
- Changing the attestation tag of passkeys created before the update.
- The website copy of the policy and keltweb's block list (outside this repo, a later task after this change is
  merged); this change only lists the texts and the blocks the new keys need (design §8.5).
- A new language.

## Assumptions

- "The two new settings" of the brief are *Confirm before downloading a site icon* and the stored app-check
  permissions with their reset entry; the Snackbar marker is app state, not a setting.
- "Each time KeltKey resumes" (R1.3) is `MainActivity.onResume`, whichever screen it shows; the Settings row shows the
  current state at once.
- "Any main view" means the Passkeys and Codes lists and the Settings tab. Every other screen (a detail screen, the
  Codes add, check, result and import screens, the Info page, a gate) draws no host for the icon Snackbar, so a due
  Snackbar waits there, its time-out paused, and appears when the user returns to a main view (design §3.4).
- The brief's texts that read "KeltKey" in Settings explanations keep the existing `%1$s` (`product_name`,
  "KeltKey") placeholder.
- With an icon offer, back on *Code saved* means *Skip*, and an outside tap does nothing, because the dialog opens
  by itself and holds the delete reminder; without an offer the dialog keeps totp-codes M42 (only *OK* closes it).
- The closing paragraph of *Site icons* says that, in each of the three cases, the download goes to the server named where the user asks for it (the dialog, or after a skipped confirmation the site or domain in the
  entry's details); KeltKey may also try the parent domain, its own step; "refers it to" covers redirects and icons
  linked on another host (design §8.3).
