# Internet access only on the user's request: real-device checklist

Manual checks of the icon Snackbar and the list of missing site icons (P1), the tap confirmation (P2/C4), the app
check per site and app (P3), the domain paths (C2/C3), the dialog *Code saved* (C1), the Settings sections, the texts
and the attestation default ([design](design.md)). They are `TESTS.md` checks **265–278**.

**Result:** 14 of 14 passed on 2026-11-22 (Pixel 7, debug build `ea7be5d`); check 272 was seen on 2026-11-21, when the
passkeys for *PayPal* and *Amazon Shopping* were created.

**Prerequisites.** The debug build `app.keltkey.dev` of this branch, past the Welcome page and setup. Passkeys without a site icon for at least two sites, plus one passkey with
a site icon, and one TOTP code with a domain. A native app that uses passkeys through Digital Asset Links, as in
checks 9 and 23 (*PayPal*, *Amazon Shopping* or *DB Navigator*), with a KeltKey passkey or the option to create one.
`adb`. Keep `adb logcat -s KeltKey AndroidRuntime` running. "Fresh start" means: swipe KeltKey away in the recents
screen, then open it from the launcher. Set the app language with
`adb shell cmd locale set-app-locales app.keltkey.dev --locales <tag>`; `en-US` unless a check says otherwise.

The checks do not cover updating from an earlier build: only one test device runs this change. Before check 265,
Settings › *Site icons*: turn "Confirm before downloading a site icon" on if it is off; Settings › *App checks*: if
"Allowed app checks" is above 0, expand the section and tap "Reset".

Logcat lines named below:

```
KeltKey  I  Passkey icon offer: snackbar ended
KeltKey  I  Passkey icon offer: opened (<n> sites)
KeltKey  I  Passkey icon offer: download (<k> of <n> sites) | Passkey icon offer: closed (<n> sites)
KeltKey  I  Favicon offer: <rpId> from <source>, …  | Favicon offer: none for <rpId>: …
KeltKey  I  Favicon refresh: …                       | Favicon code: …
KeltKey  I  Icon offer: <host> from <source>, …       | Icon offer: image from <host>, …
KeltKey  I  CallerVerifier: asking to check <package> for <rpId>
KeltKey  I  DAL: <package> linked to <rpId>
KeltKey  I  …: AppCheckDeclined: app check declined
KeltKey  I  Settings: icon tap confirmation turned on | … turned off
```

Any deviation from an *Expected* line is a defect of this change. Not defects (settled decisions): the Snackbar is
not drawn on screens other than the main views and waits there, its time-out paused (M2); a Codes message on the
Codes list waits behind a shown icon Snackbar, or the reverse (M2); the list of missing site icons opens with every
site ticked, also after it was closed with some unticked (M2); a failed download shows no message
(favicon-manual-refresh M5); the app check fetches on every request (M4); an app without a launcher icon is named by
its package name (M14). Not
device-checked: the texts `error_app_not_linked`, `error_untrusted_browser`, `error_origin_outside_site` and
`error_several_signers`, whose cases cannot be produced reliably on a test device (design §11).

## Checks

- [x] **265. P1: a registration contacts nothing** — with at least one passkey without a site icon (Prerequisites),
  open Settings › *Site icons*. Then create a passkey at webauthn.io in Chrome, online.
  - Expected: no dialog "Missing site icons" opens by itself. Settings › *Site icons*: below the header only the
    switch "Confirm before downloading a site icon", on; expanded, after the explanation the row "Passkeys without a
    site icon: <n>" with "Show". The registration completes as before; logcat shows no `Favicon` line for webauthn.io; the
    new passkey shows the KeltKey chip in the list (back in KeltKey, the Snackbar of check 266 may appear; leave it).
    Repeat in airplane mode: same, no error. The Settings tab shows a red dot only if KeltKey is not the enabled
    passkey provider.
- [x] **266. P1: the Snackbar and the list** — after check 265, make sure at least one site has two or more passkeys
  without an icon (create a second passkey at webauthn.io if needed), and that, after the next step, passkeys without
  an icon remain for at least two sites (create a passkey at a second test site, for example passkeys.io, if needed);
  then move one passkey without an icon of a third site, or a second passkey of one of these sites, to the trash.
  Switch to Chrome without swiping KeltKey away, create another passkey at webauthn.io, then return to KeltKey from
  the recents screen (a resume, not a fresh start).
  - Expected: no dialog opens by itself. On the view shown a Snackbar "New passkeys without a site icon" with the
    action "Show", above the navigation bar. Switch to *Codes* and *Settings* while it shows: it stays visible in each
    view. Rotate: it is shown again. Settings › *Site icons*, expanded: the row "Passkeys without a site icon: <n>"
    with "Show" at the end of the explanation, <n> counting every passkey without an icon (not trashed, not broken).
    Tap "Show" in the Snackbar: `Passkey icon offer: snackbar ended`, `Passkey icon offer: opened (<n> sites)`, and the
    dialog "Missing site icons" with "Select sites to download from:", a ticked checkbox "All" (two or more sites;
    with one site there is no "All"), and below it one ticked row per site of every passkey without an icon, each site
    once, sorted; "webauthn.io (<N> passkeys)" for a site with N ≥ 2, the bare site for one passkey; the trashed
    passkey's site (unless another eligible passkey has it), a passkey with an icon and a broken passkey (if one exists)
    are not listed; buttons "Cancel" and "Download (<sites>)". No request before "Download" (no `Favicon offer` line).
    With TalkBack, each row is read as one checkbox with its label and "checked". Untick one row, rotate: the dialog
    stays, with that row unticked.
- [x] **267. P1: the Snackbar marker and the list's choices** — (a) In the dialog of check 266 press back:
  `Passkey icon offer: closed`, no `Favicon offer` line. Reopen it from Settings › *Site icons* (expanded) › "Show":
  every row is ticked again; tap outside it: the dialog closes, nothing is downloaded; reopen, untick one row and tap "Cancel": nothing downloaded,
  and the next "Show" has every row ticked again. Fresh start: no Snackbar (it was shown), and the row is still at
  the end of the explanation.
  (b) Settings › "Show" with at least two sites: tap "All": every row is cleared, "All" is empty, and the button
  reads "Download", disabled; tick one row: "All" shows a dash (partly ticked) and the button reads "Download (1)";
  tap "All": every row is ticked and the button reads "Download (<sites>)"; tap "All" again: cleared. Tick only the
  site of check 266 with two or more passkeys and tap "Download (1)": `Passkey icon offer: download (1 of <n>
  sites)`, exactly one `Favicon offer` block, for that site; its passkeys get the icon in the list without a restart,
  the other sites' passkeys do not; the count drops by that site's passkeys. (c) Create another passkey, fresh
  start, let the Snackbar time out (about 10 s): `Passkey icon offer: snackbar ended`. Fresh start: no Snackbar. (d)
  Create another passkey, fresh start, swipe the Snackbar away: as (c). (e) Settings › "Show", leave every site
  ticked, "Download (<n>)": one `Favicon offer` block per site; the row disappears at 0 or shows the passkeys whose
  download failed. (f) Turn "Confirm before downloading a site icon" off, create another passkey, fresh start: the
  Snackbar appears, and its list is the same as with the switch on; turn the switch on again. (g) Create another
  passkey, swipe KeltKey away in the recents screen, then open the link
  `otpauth://totp/Example:me?secret=JBSWY3DPEHPK3PXP&issuer=example.com` (for example from a note app) so that
  KeltKey starts fresh on the code's check screen: no Snackbar over the check screen; after "Cancel" the Snackbar
  appears on the Codes list. (h) Create another passkey, swipe KeltKey away, open the same link again, and tap
  "Confirm": the dialog "Code saved" (check 278) appears over the Codes list, and the Snackbar may show on the list
  below it; tap "Skip": no `Icon offer` line was logged, and the Snackbar shows (or has ended with `Passkey icon
  offer: snackbar ended`). (i) Create another passkey, fresh start, and while the Snackbar shows open *Codes* › "+"
  (the typing or camera screen): the Snackbar is not shown on that screen, and no `Passkey icon offer: snackbar
  ended` line is logged, also after more than 10 s; switch to the other add screen: still none; back to the Codes
  list: the Snackbar appears again. The same on a passkey's details: open one while the Snackbar shows, wait more
  than 10 s, go back: the Snackbar appears. (j) Create another passkey, fresh start, and while the Snackbar shows,
  open Settings › *Site icons* › "Show" and tap "Cancel" within about 10 s: the dialog closes, and the Snackbar is
  still shown and then times out (`Passkey icon offer: snackbar ended`), not ended by closing the list.
  - Expected: as described in (a)–(j).
- [x] **268. P2: a tap asks for confirmation** — Settings › *Site icons*: the switch "Confirm before downloading a
  site icon" is on (Prerequisites). Open a healthy passkey's details for webauthn.io and tap its site icon.
  - Expected: a dialog "Confirm download" with "From webauthn.io", an unticked checkbox "Skip this confirmation on
    future icon taps", buttons "Cancel" and "Download"; no spinner and no `Favicon refresh` line yet. Rotate: the
    dialog stays. "Cancel", back and an outside tap: nothing downloaded. Tap the icon, tick the box, then "Cancel":
    nothing downloaded, and the switch in Settings is still on. Tap the icon again: the box is unticked. "Download"
    without the tick: the spinner runs, one `Favicon refresh` block, and the switch is still on; the next tap asks
    again. Tap the icon, tick the box, "Download": one `Favicon refresh` block, `Settings: icon tap confirmation
    turned off`, and the switch in Settings is off.
- [x] **269. P2/C4: with the confirmation off, and on again** — with the switch off (after check 268), tap a
  passkey's icon and then a code's icon on its details.
  - Expected: both download at once (spinner, one `Favicon refresh` / `Favicon code` block), no dialog. Turn the
    switch on in Settings; tap the code's icon: the dialog of check 268 appears with "From <the code's domain>".
- [x] **270. P3: the first request asks, Cancel refuses** — Settings › *App checks* shows "Allowed app checks 0"
  (Prerequisites);
  expanded, the explanation and no "Reset". In the native app (*PayPal* or *Amazon Shopping*), start a passkey
  sign-in (or creation) with KeltKey.
  - Expected: before any biometric prompt, a dialog "Download the app list of <site>?" with "The app "<App>" wants to
    use a passkey for <site>. To check that this app belongs to <site>, KeltKey downloads the app list of <site>, now
    and each time this app creates or uses a passkey for this site." and "Allow this now and in future?", buttons
    "Cancel" and "Allow". <App> is "PayPal" or "Amazon Shopping", not `com.paypal.android.p2pmobile` or
    `com.amazon.mShop.android.shopping`. Logcat: `CallerVerifier: asking to check …`, and no `DAL:` line. Tapping
    outside the dialog does nothing. "Cancel": the dialog closes without a KeltKey error dialog, the app reports the
    sign-in as not completed, logcat shows `AppCheckDeclined`, and no `DAL:` line. Back instead of "Cancel": the same.
- [x] **271. P3: Allow is remembered, every request fetches** — repeat check 270 and tap "Allow".
  - Expected: `DAL: <package> linked to <site>`, then the biometric prompt, and the sign-in succeeds. Settings shows
    "Allowed app checks 1". Sign in again with the same app: no dialog, and again one `DAL: … linked` line. In airplane
    mode: no dialog, then KeltKey's error dialog "KeltKey could not download the app list of <site>. Make sure you are
    online and try again."; online again, the next request needs no answer.
- [x] **272. P3: one permission for creating and signing in** — after check 271, create a passkey for the same site in
  the same app (or sign in, if check 271 created one).
  - Expected: no dialog; one `DAL: … linked` line. If a second native app for another or the same site is available,
    its first request asks (check 270's dialog, with that app's name).
- [x] **273. P3: Reset** — Settings › *App checks*: expand the section and tap "Reset" (TalkBack label "Reset allowed
  app checks").
  - Expected: "Reset" appears only in the expanded explanation while the count is above 0. After the tap the count
    becomes 0, "Reset" disappears and the explanation stays expanded; the next request of the app of check 271 shows
    the dialog of check 270 again.
- [x] **274. C2: a typed domain downloads nothing** — add a code by typing, with "Domain (optional)" set to
  `github.com`, and confirm it.
  - Expected: no `Favicon code` line; the code shows the KeltKey chip and its details show the domain. The icon then
    comes only from a tap on it (checks 268–269).
- [x] **275. C3: the *Edit domain* checkbox and button** — open a code's details, the pencil of *Domain*.
  - Expected: below the field a checkbox "Download the icon from <domain>", unticked, and the button "Save"; while
    the field holds no valid domain (for example `github`) the checkbox is disabled, reads "Download the icon", and
    the button reads "Save". (a) Change the domain without the tick and save: no `Favicon code` line, the icon becomes
    the KeltKey chip. (b) Open again: unticked, "Save". Tick: the button reads "Download"; tap it: one `Favicon code`
    block, the icon appears. (c) Open again and save the unchanged domain without the tick: no request, the icon
    stays. (d) Tick, rotate: still ticked, "Download". (e) Tick, then change the field to `github`: the checkbox is
    disabled and the button reads "Save".
- [x] **276. Settings sections and texts, English and German** — app language `en-US`, then `de-DE`.
  - Expected: the Settings tab shows *Passkey provider*, *Attestation*, *Site icons* / *Website-Symbole*, *App checks*
    / *App-Prüfungen*, *TOTP codes*, *Start view*, *Hardware capabilities*, in this order, also with TOTP codes off,
    and no *Internet access*; *Site icons* shows the switch "Confirm before downloading a site icon" / „Vor dem
    Herunterladen eines Website-Symbols nachfragen“ below the header, and expanded "When you tap the site icon on a
    passkey's or code's details, KeltKey downloads the current icon from that site. With this switch on, it asks for
    confirmation first." / „Wenn du in den Details eines Passkeys oder Codes auf das Website-Symbol tippst, lädt
    KeltKey das aktuelle Symbol von dieser Website herunter. Ist die Option aktiviert, bittet KeltKey vorher um
    Bestätigung.“, then the row; *App checks* expanded shows the explanation of design §7. Info › *KeltKey* ›
    *Privacy policy*: *The essentials* / *Das Wichtigste* ends with "The developer receives no data from the app." /
    „Der Entwickler erhält keine Daten aus der App.“; *Network connections* / *Netzwerkverbindungen* has the intro
    and then the subheadings *Site icons* and *Checking an app*, in this order; *Site icons* shows the lead-in "KeltKey
    downloads a site icon when you:" / „KeltKey lädt ein Website-Symbol herunter, wenn du:“, then three list items,
    each with a dot drawn before it, indented, and no item ending in a period, comma, semicolon or colon; the wrapped lines
    of the first item start under its text, not under the dot or at the paragraph edge; then, after the normal
    paragraph gap and not indented, the paragraph "In each of these cases, the download goes to the server named …" /
    „In jedem dieser Fälle geht der Download an den Server, …“; with TalkBack, each item is read as its own text
    without a word for the dot; *How KeltKey handles passkeys*
    has no paragraph on the app's name; after *System log* the heading *Responsibility under the GDPR* /
    *Verantwortlichkeit nach der DSGVO* with three paragraphs, then *Changes* with the date of this change; all
    texts as in design §8.2 and §8.3. In German, the Snackbar reads „Neue Passkeys ohne Website-Symbol“ with
    „Anzeigen“, the row „Passkeys ohne Website-Symbol: <n>“ with „Anzeigen“, and the dialogs of checks 266, 268,
    270 and 278 read as in design §3.4, §4.2, §5.4 and §6.3 („Fehlende Website-Symbole“, „Wähle die Websites aus,
    von denen du herunterladen möchtest:“, „Alle“, „webauthn.io (<N> Passkeys)“, „Herunterladen (<n>)“;
    „Herunterladen bestätigen“, „Von webauthn.io“, „Diese Bestätigung beim künftigen Tippen auf ein Symbol
    überspringen“, „Abbrechen“ / „Herunterladen“; „App-Liste von <site> herunterladen?“ with „Die App „<App>“ möchte
    …“ and „Jetzt und in Zukunft erlauben?“, „Abbrechen“ / „Erlauben“; „Code gespeichert“, „Außerdem aus diesem
    Code:“, „Überspringen“ / „Übernehmen“ / „Herunterladen“); the *Edit domain* button reads „Speichern“ /
    „Herunterladen“; the airplane-mode error of check 271 reads „KeltKey konnte die App-Liste von <site> nicht
    herunterladen. Prüfe, ob du online bist, und versuche es noch einmal.“
- [x] **277. Attestation is off by default** — (a) Note the *Attestation* switch's state. (b) `adb shell am force-stop app.keltkey.dev`, then
  `adb shell run-as app.keltkey.dev sed -i '/send_attestation/d' shared_prefs/app_settings.xml` (removes only the
  stored attestation value, as on an install that never touched it), then open KeltKey. (c) Create a passkey at
  webauthn.io in Chrome with *Attestation* set to *Direct*. (d) Turn the switch on, force-stop, open KeltKey again,
  and create another passkey the same way.
  - Expected: (b) Settings › *Attestation* shows the switch off; expanded, the second paragraph begins "Attestation is
    off after installation." (c) Logcat shows `decision=SETTING_OFF` and `tag=NONE`; the passkey's details show
    *Attestation tag:* `none` and no `verified` icon. (d) After the force-stop the switch is still on; the
    registration logs a decision other than `SETTING_OFF` and the tag `ANDROID_KEY` (or `ANDROID_KEY_VIA_CLIENT`).
    Info › *KeltKey* › *Privacy policy*, *Attestation*: the first paragraph says that the switch is off after
    installation, in English and German as in design §13.2. Turn the switch back to the state noted in (a).
- [x] **278. C1: the dialog *Code saved*** — (a) Create a QR code with an `image` parameter and an issuer such as
  `example.com` on [verifyr.com](https://www.verifyr.com/en/otp/check), save it as a picture, and add the code with
  *Codes* › "+" › the gallery (pick the picture) and "Confirm". (b) Repeat (a) with a second picture of the same
  kind. (c) Repeat (a) once more. (d) Add, the same way, a picture of a QR code without `image` parameter whose
  issuer is not a domain (for example `Example`). (e) Open the link
  `otpauth://totp/Example:me?secret=JBSWY3DPEHPK3PXP` (no issuer domain, no image) and tap "Confirm".
  - Expected: (a) after the save a dialog with the title "Code saved", then "Delete the picture of this QR code now:
    it holds the secret key.", then "Also from this code:", the unticked checkboxes "Set the domain to <domain>" and,
    below it, "Download the icon from <picture host>", and the buttons "Skip" and "Apply", "Apply" disabled; no line
    "This code names a picture …" and no heading "Site icon". Tap outside the dialog: nothing happens. Tick the
    domain: "Apply" is enabled; tick the icon too: the button reads "Download"; untick the domain: still "Download";
    untick the icon: "Apply", disabled. Rotate with a tick: the tick and the label stay. Tick only the domain and tap
    "Apply": the code's details show the domain, and no `Icon offer` line is logged. (b) Tick the icon and tap
    "Download": one line `Icon offer: image from <picture host>, …`, and the icon appears. (c) Tick both, then press back:
    the dialog closes, the code is in the list without domain and icon, and no `Icon offer` line is logged. (d) The
    dialog shows only "Code saved", the reminder and "OK"; back and an outside tap do not close it, "OK" does. (e) No
    dialog (no reminder, no offer).
