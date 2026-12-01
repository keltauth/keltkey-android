# App checks on use: device checklist

Checks of the use-time app check, the query-phase cache, the per-app notification and the Check dialog, the
notifications step and the Settings state ([design](design.md)). They are `TESTS.md` checks **318–335** (334 and 335
continue the range). The emulator cannot create passkeys or TOTP keys, so all of them need a real phone with the dev
build with logging: the maintainer's phone for all but 331, and for 331 phones with Android 14 and Android 16
([design §14](design.md#14-open-points-for-the-maintainer)); 331 stays open until such phones are available. Run the
passkey flows on a StrongBox key and a TEE key (327).

**Result:** 318, 328, 329, 330 and 333 passed on 2026-12-01 on the maintainer's phone (318 with one app only: the second-app part was not run). The other checks are still open.

**Prerequisites.**

- The dev build with logging of this change, KeltKey turned on as a passkey provider, notifications allowed (except
  where a check turns them off), the channel *Passkey requests from apps* at its default (with sound and pop-up), and
  `adb logcat -s KeltKey` running.
- A native app that uses passkeys and is named by its site's `assetlinks.json` (for example *DB Navigator*), and a
  passkey for that site.
- Passkeys for at least four different sites (A, B, C, D below; for example webauthn.io and other WebAuthn demo sites,
  registered in Chrome).
- For 319, 320, 321 (b), (c), 322, 324 (c), 334 and 335, the probe test app of
  [design §15.1](design.md#151-the-probe-test-app) (built from `tools/test-apps/probe/`), and for 320 (e), 322 (d)
  and 334 (c) copies of it under other application ids. In these checks "Probe" is its label.
- For the checks that expect a sound, a few seconds between those steps (Android may suppress or soften an alert
  that follows the previous one quickly), and *Notification cooldown* turned off if the phone has it.
- For 325, the slot occupier app of [design §15.2](design.md#152-the-slot-occupier-app) (built from
  `tools/test-apps/slot-occupier/`), installed as several copies with different application ids, and a slow
  `assetlinks.json` server (or a throttled connection) so that the download after the prompt lasts more than 10 s.
- For 321 (a) and 332, a site S whose `assetlinks.json` the tester can change, with a test app it names, and a
  passkey for S.
- For 334 (d), passkeys for at least 65 different sites. Without such a setup, 334 (d) is recorded as not run;
  `AppCheckNotificationsTest` covers the cap.
- To get a StrongBox and a TEE key on a phone with StrongBox: create one passkey normally (StrongBox) and one with
  the StrongBox fault switch of strongbox-self-test T16 (TEE).

- [x] **318 — The cache lists a named app, and a second app of the same site.** Sign in once with the native app so
  KeltKey downloads and caches the site's list, then start a sign-in again. **Expected:** the second time the KeltKey
  entry appears in the system sheet at once. A second app the same site names (if available) is offered the site's
  passkeys without a notification, because the cached list already names it. **Result:** passed 2026-12-01 (maintainer's phone; one app only, the second-app part not run).
- [ ] **319 — The silent probe returns nothing for an unlisted app.** With the probe test app, run
  `prepareGetCredential` with `allowedProviders` = KeltKey and read
  `hasCredentialResults(TYPE_PUBLIC_KEY_CREDENTIAL)`, (a) for an rpId KeltKey holds a passkey for, (b) for an rpId it
  does not hold. **Expected:** `false` in both cases, no system sheet, no visible difference in the answer; after (a)
  KeltKey posts its notification (320), after (b) nothing. **Result:** _pending._
- [ ] **320 — One notification per app, N and the alert.** With the probe test app: (a) ask for A. **Expected:** the
  notification *"Probe" wants to use passkeys for 1 site.* with *Check*, KeltKey's icon as small icon, with the
  channel's sound, popping up over the open app. (b) Ask for A again while the notification is shown.
  **Expected:** still *1 site*, and the channel's sound and the pop-up again. (c) Ask for a site
  KeltKey holds no passkey for. **Expected:** nothing changes. (d) Ask for B. **Expected:** *2 sites*, the same text
  otherwise, the warning symbol as small icon, and the channel's sound and the pop-up again. (e) A copy of the probe test app under
  another application id asks for A. **Expected:** a second notification *"Probe 2" wants to use passkeys for 1 site.*,
  with sound; the first one is unchanged. (f) Set the channel *Passkey requests from apps* to silent (long-press the
  notification), let the first probe ask for C, then restart KeltKey and let it ask for D. **Expected:** *3 sites* and
  then *4 sites* appear without sound and without pop-up; the channel is still silent after the restart. Set it back to its default.
  (g) **Expected:** the log shows `not named by ‹rpId›'s cached list; no entry` for every request in (a)–(f) and never
  the app's label. **Result:** _pending._
- [ ] **321 — The Check dialog, Download for all listed sites.** (a) Change S's `assetlinks.json` so it no longer
  names its test app and sign in with the test app once (refused, the cached list no longer names it); then add the
  app back to S's file and start a sign-in in the test app. **Expected:** the notification *"‹App›" wants to use
  passkeys for 1 site.* Tap *Check*. **Expected:** the notification disappears; the dialog *"‹App›" wants to use
  passkeys* explains the download, lists S, shows no hint, and offers *Download* and *Reject*. *Download* →
  *"‹App›" can now use your passkey for S.*; after *OK* the app gets the KeltKey entry. (b) The probe test app asks for
  A and B; tap the notification's body. **Expected:** the same dialog, listing A and B, with the hint *Apps rarely ask
  for passkeys of more than one site. …*. *Download* → *A does not name "Probe" as its app.* and *B does not name
  "Probe" as its app.*; afterwards the probe asking for A again posts *1 site* with sound (the list was emptied).
  (c) The probe asks for B (2 sites with A from (b)); turn on airplane mode, tap *Check*, *Download*. **Expected:** for
  each site the line *KeltKey could not download the app list of ‹site›. Make sure you are online and try again.*
  Turn airplane mode off and let the probe ask for A. **Expected:** *2 sites*, with sound and the pop-up (both stayed pending).
  (d) While a pending list exists, `adb shell am start -a app.keltkey.action.APP_CHECK --es
  app.keltkey.extra.CHECK_TOKEN 'AAAAAAAAAAAAAAAAAAAAAA' -n ‹package›/app.keltkey.ui.MainActivity` (a made-up token)
  and the same command without `--es`. **Expected:** no dialog; the log shows `no pending list` each time.
  **Result:** _pending._
- [ ] **322 — Swipe, back, Reject and notifications off.** With the probe test app and no pending list for it:
  (a) ask for A, swipe the notification away, ask for A again. **Expected:** the notification comes back with *1 site*,
  with sound and the pop-up. Ask for B. **Expected:** *2 sites*, with sound. (b) Tap *Check*, then back (or tap outside the
  dialog). **Expected:** the dialog closes and nothing else happens; the next request for A brings back *2 sites*,
  with sound. (c) Tap *Check*, then *Reject*. **Expected:** the dialog and the notification are gone; the probe
  asking for A then posts a new notification *1 site*, with sound. (d) With a copy of the probe test app that has not
  asked yet, turn KeltKey's notifications off and let the copy ask for A, B and C; turn them on and let it ask for A.
  **Expected:** nothing is posted while off, and then *1 site* (nothing was counted while off). **Result:** _pending._
- [ ] **323 — Sign-in in an app downloads, then signs.** Sign in with a KeltKey passkey in the native app on a slow
  connection. **Expected:** the biometric prompt reads *Sign in and download current app list for ‹site›*; after the
  fingerprint a waiting state *Downloading the app list of ‹site›…* with *Cancel* shows for several seconds, then the
  sign-in completes; the log shows the download. **Result:** _pending._
- [ ] **324 — Create in an app, listed and not listed.** Create a passkey in an app. **Expected:** the prompt reads
  *Create passkey and download app list for ‹site›*; after the confirmation the list downloads. (a) A listed app gets
  the passkey. (b) An unlisted app is refused with *KeltKey could not verify that the app "‹package›" belongs to
  ‹site›, so it refused the request.*, and the generated key is deleted: the log shows `key of an unfinished
  registration deleted`, and the passkey list has no new row, also not a broken one. (c) With the probe test app (not listed) and `excludeCredentials` naming a passkey KeltKey
  holds, the refusal is the same as in (b), not the "already registered" error. **Result:** _pending._
- [ ] **325 — Pruning detected and re-prompted.** For sign-in and for create, on a StrongBox and on a TEE key, start
  the flow and, after the fingerprint, let the copies of the slot occupier app fill the backend's operation slots as
  described in design §15.2 while the slow download runs. **Expected:** the log shows `operation pruned; prompting
  again`; KeltKey shows the same prompt again, without a "StrongBox failed" line, and after the second fingerprint
  signs or creates without a second download; the *Hardware capabilities* section in Settings shows the same
  StrongBox state as before. If no prune happens, the result is recorded as not producible with the slot counts
  reached. **Result:** _pending._
- [ ] **326 — Download failure and Cancel.** (a) With the site unreachable after the confirmation, the flow refuses
  with the "could not download the app list" error and nothing is signed. (b) Tap *Cancel* during a slow download:
  the request ends as a cancellation at once, nothing is signed, and on a create the generated key is deleted (the log
  shows `key of an unfinished registration deleted`); the server's later response changes nothing. (c) Back during the download behaves as *Cancel*. **Result:** _pending._
- [ ] **327 — StrongBox and TEE.** Repeat 323 and 324 (a), (b) with a StrongBox-backed and a TEE-backed key.
  **Expected:** the use-time check, the refusal and the key deletion behave the same on both. With the StrongBox fault
  switch on, a create in a listed app shows a second prompt with the "StrongBox failed" line and creates a TEE key
  without a second download. **Result:** _pending._
- [x] **328 — The notifications step and the red dot.** After *Clear storage*, go through Welcome and setup.
  **Expected:** the setup step's status row reads *Passkeys turned off. Turn on KeltKey Dev in Android's passkey
  settings.* Right after setup the step *Allow notifications so KeltKey can tell you when an app wants a passkey*
  with *Allow* / *Not now* appears. *Not now* (or back) shows the start view and leaves a red dot on the Settings tab;
  the step does not return on later starts. Settings › *Passkey provider*, collapsed, shows in this order: the
  provider status row *Passkeys turned on.*, then directly the notification status row *Notifications turned off.
  KeltKey cannot tell you when an app wants a passkey.* and *Turn on notifications*. The first tap on *Turn on
  notifications* shows Android's permission dialog; after denying it twice, the next tap opens Android's notification
  settings for KeltKey. Turning notifications on there removes the dot and shows *Notifications turned on.* without a
  button on return; expanded, the explanation ends with *KeltKey needs notifications so it can tell you when an app
  wants a passkey.*, *Open passkey settings* and *Open notification settings*, which opens the same system screen.
  Turning off only the channel *Passkey requests from apps* brings back the dot, the off row and *Turn on
  notifications*, which now opens the system settings. With KeltKey turned off as a passkey provider, the section
  shows *Passkeys turned off. …*, *Open passkey settings*, a gap, then the notification status row. With *Allow* after
  a fresh *Clear storage*, Android's permission dialog appears.
  **Result:** passed 2026-12-01 (maintainer's phone).
- [x] **329 — Six Settings sections.** The Settings tab shows *Passkey provider*, *Attestation*, *Site icons*, *TOTP
  codes*, *Start view*, *Hardware capabilities*, and no *App checks* section. **Result:** passed 2026-12-01 (maintainer's phone).
- [x] **330 — Browser flows download no app list.** In Chrome on webauthn.io, register and sign in with a KeltKey
  passkey. **Expected:** the prompt titles are *Create passkey for ‹site›* / *Sign in to ‹site›*, no waiting state
  and no app-list download appear, and the sheet appears as quickly as before. **Result:** passed 2026-12-01 (maintainer's phone).
- [ ] **331 — Android 14 and Android 16.** Run 319, 323 and 324 on a phone with Android 14 and on one with Android 16.
  **Expected:** the same results as on the maintainer's phone. **Result:** _pending (open until such phones are
  available)._
- [ ] **332 — Stale cache after the site removes the app.** With the test app named by the cached list (so the sheet
  offers the passkey), change the site's `assetlinks.json` so it no longer names the app, then sign in. **Expected:**
  the entry is still offered from the stale cache, but after the fingerprint the download gets the new list and the
  sign-in is refused; the next request from that app gets no entry and, because a passkey exists, the app's
  notification *… for 1 site.* **Result:** _pending._
- [x] **333 — Privacy policy texts.** Info page › *KeltKey* › *Privacy policy*. **Expected:** *Checking an app*
  describes the download after the confirmation, the per-site stored lists, the notification that names the app and
  the number of sites, "Check" and the download of those sites' lists, and the stored package name and certificate
  fingerprint of asking apps; *Settings and other app data* names the notification question, the stored app lists
  and which apps asked for which sites and when, until they are checked or rejected, and no longer the app-check
  permissions; the German binding version (with „Prüfen“) says the same. **Result:** passed 2026-12-01 (maintainer's phone).
- [ ] **334 — The hint, the severe warning, a burst and the cap.** With the probe test app and no pending list for
  it: (a) ask for A, B and C one after another, tap *Check*. **Expected:** the dialog lists A, B, C with the hint
  *Apps rarely ask for passkeys of more than one site. …* and no severe warning. Close it with back. (b) Ask for D,
  tap *Check*. **Expected:** the notification read *4 sites*; the dialog shows, after a warning icon, *"Probe" asked
  for passkeys of 4 sites. It may be probing which accounts you have. If this is unexpected, consider uninstalling
  it.* instead of the hint, and lists A–D; *Download* shows four result lines. (c) With a copy of the probe test app
  that has not asked yet, send A–D as one burst within a second. **Expected:** the notification ends at *4 sites*
  with the warning symbol and stays there (no lower number left on screen). (d) Let the probe ask for 65 sites
  KeltKey holds passkeys for. **Expected:** the notification reads *"Probe" wants to use passkeys for more than 64
  sites.*; the dialog lists 64 sites and its warning reads *… asked for passkeys of more than 64 sites. …*.
  **Result:** _pending._
- [ ] **335 — A site that arrives while the dialog is open.** Let the probe test app ask for A and B, tap *Check*
  (the dialog lists A and B), then start the probe's 15 s delayed request for C and return to KeltKey's dialog before
  it fires. **Expected:** when C arrives, the notification reappears with *3 sites* and with sound, and the open
  dialog still lists only A and B. Tap the notification while the dialog is open. **Expected:** nothing changes, the
  notification stays, and the log shows `a Check dialog is already open`. Tap *Download*. **Expected:** results only
  for A and B; afterwards the notification reads *1 site*, without sound, and its *Check* lists only C. Repeat with
  *Reject* instead of *Download*. **Expected:** the same, C stays pending. If Android refuses the probe's query while
  it is in the background, the log of the probe shows it and the check is recorded as not producible.
  **Result:** _pending._
