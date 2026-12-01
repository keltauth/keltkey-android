# App checks on use: device checklist

Checks of the use-time app check, the query-phase cache, the notification and the Check dialog, the notifications
step and the Settings state ([design](design.md)). They are `TESTS.md` checks **318–333**. The emulator cannot
create passkeys or TOTP keys, so all of them need a real phone with the dev build with logging: the maintainer's
phone for all but 331, and for 331 phones with Android 14 and Android 16
([design §14](design.md#14-open-points-for-the-maintainer), point 5). Run the passkey flows on a StrongBox key and a
TEE key (327).

**Result:** not run yet.

**Prerequisites.**

- The dev build with logging of this change, KeltKey turned on as a passkey provider, notifications allowed (except
  where a check turns them off), and `adb logcat -s KeltKey` running.
- A native app that uses passkeys and is named by its site's `assetlinks.json` (for example *DB Navigator*), and a
  passkey for that site.
- For 319 and 324 (c), the probe test app of [design §14](design.md#14-open-points-for-the-maintainer), point 4.
- For 325, the prune helper app of [design §15](design.md#15-device-checks), installed as several copies with
  different application ids, and a slow `assetlinks.json` server (or a throttled connection) so that the download
  after the prompt lasts more than 10 s.
- For 332, a site whose `assetlinks.json` the tester can change, with a test app it names.
- To get a StrongBox and a TEE key on a phone with StrongBox: create one passkey normally (StrongBox) and one with
  the StrongBox fault switch of strongbox-self-test T16 (TEE).

- [ ] **318 — The cache lists a named app, and a second app of the same site.** Sign in once with the native app so
  KeltKey downloads and caches the site's list, then start a sign-in again. **Expected:** the second time the KeltKey
  entry appears in the system sheet at once. A second app the same site names (if available) is offered the site's
  passkeys without a notification, because the cached list already names it. **Result:** _pending._
- [ ] **319 — The silent probe returns nothing for an unlisted app.** With the probe test app, run
  `prepareGetCredential` with `allowedProviders` = KeltKey and read
  `hasCredentialResults(TYPE_PUBLIC_KEY_CREDENTIAL)`, (a) for an rpId KeltKey holds a passkey for, (b) for an rpId it
  does not hold. **Expected:** `false` in both cases, no system sheet, no visible difference in the answer; after (a)
  KeltKey posts its notification (320), after (b) nothing. **Result:** _pending._
- [ ] **320 — Notification only with a passkey.** From an app the cached list does not name: (a) for a site KeltKey
  holds a passkey for, the notification *"‹App›" wants to use your passkey for ‹site›.* with *Check* appears; (b) for a
  site with no passkey, no notification; (c) the log never shows the app's label. **Expected:** as stated; the log
  shows `not named by ‹rpId›'s cached list; no entry` in (a) and (b). **Result:** _pending._
- [ ] **321 — The Check dialog, both results.** Tap *Check*. **Expected:** the dialog *"‹App›" wants to use your
  passkey* explains the download and offers *Download* and *Cancel*. (a) For a site that names the app, *Download* →
  *"‹App›" can now use your passkey. Please try again.*, and the app then gets the entry. (b) For a site that does
  not name the app, *Download* → *‹site› does not name "‹App›" as its app. KeltKey will not give it the passkey.*
  (c) Offline, *Download* → the "could not download the app list" message. (d) Tapping the notification's body opens
  the same dialog. (e) While a pending check exists (a notification is shown),
  `adb shell am start -a app.keltkey.action.APP_CHECK --es app.keltkey.extra.CHECK_TOKEN 'AAAAAAAAAAAAAAAAAAAAAA'
  -n ‹package›/app.keltkey.ui.MainActivity` (a made-up token) and the same command without `--es` open no dialog;
  the log shows `no pending check` each time. (f) After the dialog was closed, tapping an older notification of the
  same app and site (if one is still shown) opens nothing.
  **Result:** _pending._
- [ ] **322 — The probing warning and the rate limit.** Make one app (the probe test app) ask for passkeys of the
  threshold's number of sites KeltKey holds, one after another within a minute. **Expected:** the first request posts
  a per-site notification, the next ones post nothing, and at the threshold the notification *"‹App›" asked for
  passkeys of N sites. It may be probing which accounts you have. If this is unexpected, consider uninstalling it.*
  appears without *Check* and replaces the app's per-site notification; tapping it opens KeltKey's main screen.
  (b) With a copy of the probe test app under another application id that has not asked yet, turn KeltKey's
  notifications off and let that copy ask for the threshold's number of sites KeltKey holds; then turn notifications on and let it ask for one more site.
  **Expected:** nothing is posted while off, and the first request after turning them on posts a per-site
  notification, not the warning (nothing was counted while off). **Result:** _pending._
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
  the flow and, after the fingerprint, let the prune helper copies fill the backend's operation slots as described in
  design §15 while the slow download runs. **Expected:** the log shows `operation pruned; prompting again`; KeltKey
  shows the same prompt again, without a "StrongBox failed" line, and after the second fingerprint signs or creates
  without a second download; the *Hardware capabilities* section in Settings shows the same StrongBox state as before.
  If no prune happens, the result is recorded as not producible with the slot counts reached. **Result:** _pending._
- [ ] **326 — Download failure and Cancel.** (a) With the site unreachable after the confirmation, the flow refuses
  with the "could not download the app list" error and nothing is signed. (b) Tap *Cancel* during a slow download:
  the request ends as a cancellation at once, nothing is signed, and on a create the generated key is deleted (the log
  shows `key of an unfinished registration deleted`); the server's later response changes nothing. (c) Back during the download behaves as *Cancel*. **Result:** _pending._
- [ ] **327 — StrongBox and TEE.** Repeat 323 and 324 (a), (b) with a StrongBox-backed and a TEE-backed key.
  **Expected:** the use-time check, the refusal and the key deletion behave the same on both. With the StrongBox fault
  switch on, a create in a listed app shows a second prompt with the "StrongBox failed" line and creates a TEE key
  without a second download. **Result:** _pending._
- [ ] **328 — The notifications step and the red dot.** After *Clear storage*, go through Welcome and setup.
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
  **Result:** _pending._
- [ ] **329 — Six Settings sections.** The Settings tab shows *Passkey provider*, *Attestation*, *Site icons*, *TOTP
  codes*, *Start view*, *Hardware capabilities*, and no *App checks* section. **Result:** _pending._
- [ ] **330 — Browser flows download no app list.** In Chrome on webauthn.io, register and sign in with a KeltKey
  passkey. **Expected:** the prompt titles are *Create passkey for ‹site›* / *Sign in to ‹site›*, no waiting state
  and no app-list download appear, and the sheet appears as quickly as before. **Result:** _pending._
- [ ] **331 — Android 14 and Android 16.** Run 319, 323 and 324 on a phone with Android 14 and on one with Android 16.
  **Expected:** the same results as on the maintainer's phone. **Result:** _pending._
- [ ] **332 — Stale cache after the site removes the app.** With the test app named by the cached list (so the sheet
  offers the passkey), change the site's `assetlinks.json` so it no longer names the app, then sign in. **Expected:**
  the entry is still offered from the stale cache, but after the fingerprint the download gets the new list and the
  sign-in is refused; the next request from that app gets no entry and, because a passkey exists, a notification.
  **Result:** _pending._
- [ ] **333 — Privacy policy texts.** Info page › *KeltKey* › *Privacy policy*. **Expected:** *Checking an app*
  describes the download after the confirmation, the per-site stored lists, the notification with "Check", and the
  stored package name and certificate fingerprint of asking apps; *Settings and other app data* names the notification
  question, the stored app lists and which apps asked for which sites and when, and no longer the app-check
  permissions; the German binding version (with „Prüfen“) says the same. **Result:** _pending._
