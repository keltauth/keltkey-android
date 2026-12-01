# Requirements: check an app against the site's app list when it uses a passkey

Related: [design](design.md) · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [i18n rules](../../steering/keltkey-i18n.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md)

## Introduction

Before this change, a native app that used a KeltKey passkey was checked once per site and app: KeltKey asked
*Download the app list of ‹site›?* before the first `assetlinks.json` download, stored an *allowed app check*
permission per (site, app) and then downloaded the list on every use (network-on-request M4). The query phase did not
look at the caller at all, so KeltKey listed a site's passkeys to **any** app that asked. On API 34+ an app can read
that listing silently, without a system sheet (`prepareGetCredential` with `hasCredentialResults`), and learn which
sites the user holds passkeys for.

After this change, KeltKey checks the app against the site's Digital Asset Links app list at the moment it uses the
passkey, and the query phase no longer reveals a passkey to an app the site does not name. KeltKey keeps each site's
app list on the phone. In the query phase, offline, a native caller is offered a site's passkeys only when the cached
list names it; otherwise KeltKey returns nothing, exactly as if there were no passkey, and afterwards, only when it
does hold a passkey for that site, adds the site to one notification per app, which counts the sites that app asked
for, so the user can let the app through or reject it. When an app uses or
creates a passkey, KeltKey downloads the site's current list right after the biometric confirmation and signs only if
the new list names the app. The per-(site, app) permission and its question are removed; the stored app lists replace
them. Browser flows download no app list. One start-screen step asks for notification permission, and the Settings
tab shows whether notifications are on.

The maintainer's decisions are recorded in the [design's decision log](design.md#0-decision-log-authority), which is
the authority. This spec builds on the [okhttp](../okhttp/design.md) download transport and the
[public-suffix-list](../public-suffix-list/design.md) rpId rule and cites their decisions.

## Glossary

- **App list:** the android_app targets of a site's `https://‹rpId›/.well-known/assetlinks.json` (Digital Asset
  Links, relation `delegate_permission/common.handle_all_urls`): a set of (package name, signing-certificate SHA-256)
  pairs the site names as its own.
- **Cached app list:** the app list KeltKey last downloaded for a site, kept on the phone (M6, T1).
- **App check:** downloading a site's app list and testing whether a given (package, certificate) is in it (T2).
- **Native caller:** a caller whose `CallingAppInfo` has no populated origin (`isOriginPopulated()` is false).
- **Query phase:** `onBeginGetCredentialRequest` / `onBeginCreateCredentialRequest`: offline, no UI, no user
  authentication, answered within the framework's time limit for providers (design §4).
- **Selection phase:** `GetPasskeyActivity` / `CreatePasskeyActivity`, started only after the user taps a KeltKey
  entry in the system sheet.
- **Pending list:** what the notifier keeps per calling app: the caller's signing-certificate SHA-256, a random
  128-bit token, the distinct sites (rpIds) the app asked for under R1.4 (at most 64) and the time of the last change
  (T9). **N** is the number of sites on it. Only the token travels in the notification's intent.

## Requirements

### Requirement 1: Query phase — a native caller sees only what its site names

1. WHEN a caller with a populated origin asks, THE service SHALL list passkeys exactly as before: the allowlist, the
   origin/rpId check and the public-suffix rule of the public-suffix-list spec, with no app-list download (M1, M5;
   design §4).
2. WHEN a native caller asks for a site whose **cached** app list names its package and signing-certificate SHA-256,
   THE service SHALL list that site's passkeys (M1, T1, T7).
3. WHEN a native caller is not named by the cached list, or no list is cached for the site, THE service SHALL return
   no entry, identical to the response for a site with no passkey, and SHALL send that answer before it reads the
   site's passkeys (M1, M2, T7).
4. AFTER answering such a caller, IF KeltKey holds a passkey for that rpId that the request could use (not in the
   trash, Keystore key present, within `allowCredentials`), THE app SHALL add the site to that app's pending list and
   post the app's notification (R4), only while notifications are on (R4.7); otherwise it SHALL post nothing (M2).
5. WHEN a caller has no `CallingAppInfo`, or a native caller has not exactly one signer, THE service SHALL return
   nothing and SHALL post no notification (M2, T7); a caller without `CallingAppInfo` is a documented limitation
   (R8.1).
6. THE service SHALL set neither `isAutoSelectAllowed` nor `BiometricPromptData` on any KeltKey entry, so the
   selection activity always runs and performs the use-time app check (M9).
7. THE create query SHALL be unchanged: an app can only be checked after the passkey is confirmed (R3.2).

### Requirement 2: The per-site app-list cache

1. THE app SHALL keep each site's downloaded app list on the phone, with no expiry (M6, T1).
2. THE cache SHALL be replaced in full after every successful download in an app flow (R3) and on *Check* (R4), so a
   refreshed list that no longer names an app removes it, and a second app of the same site is allowed once the site's
   list is stored (M6). A failed download SHALL leave the cache unchanged; a downloaded body that is not a JSON array
   SHALL count as a list naming no app (T2).
3. THERE SHALL be no stored per-(site, app) permission, and no migration of the dropped `app_checks` permissions
   (M6, T12).
4. A reinstall (`allowBackup="false"`) SHALL reset the cache like every other file (M6).

### Requirement 3: Use-time app check in the selection flows

1. WHEN a native caller uses a passkey, `GetPasskeyActivity` SHALL show the biometric prompt titled *Sign in and
   download current app list for ‹site›*, then download the site's app list, then check the app against the **new**
   list, then sign only if the app is listed; the download updates the cache (M4, T5).
2. WHEN a native caller creates a passkey, `CreatePasskeyActivity` SHALL show the biometric confirmation titled
   *Create passkey and download app list for ‹site›*, then download, then check; if the app is not listed it SHALL
   refuse the request and delete the generated key (M4, T5). The exclusion check SHALL run only after the app is
   found in the list (T5). The former app-check permission question is removed.
3. THE download after the confirmation SHALL have no overall time limit; THE activity SHALL show a visible waiting
   state with *Cancel*. *Cancel* and back during the download SHALL cancel it; after them nothing SHALL be signed, not even on a
   late completion, and on create the generated key SHALL be deleted (M4, T3, T5).
4. WHEN the download fails, THE flow SHALL refuse with the existing "could not download the app list" error so the
   user can retry later (M4; network-on-request M13).
5. WHEN the authorised Keystore operation was pruned (`ERROR_KEY_OPERATION_EXPIRED`), THE flow SHALL re-prompt once
   with a new operation and reuse the result already downloaded in this flow, without a second download; on create it
   SHALL re-prompt on the same key, without the StrongBox-fallback line, and SHALL not change the StrongBox state
   (M4, T6). A second prune in the same flow SHALL end with the internal error, on create after deleting the
   generated key. The prune re-prompt and the StrongBox fallback round MAY each happen once per flow, in either order.
6. A StrongBox fallback round after a successful check SHALL reuse that check and download nothing (T5).
7. THE download SHALL use the clients and connection rule of the okhttp spec and the existing `assetlinks.json` rules
   (no redirect, 256 KiB cap), with OkHttp's resends kept (M4; okhttp M3, M4, M8, T7).
8. Browser flows SHALL download no app list and SHALL keep their prompt titles (M5).

### Requirement 4: The per-app notification and the Check dialog

1. THE app SHALL keep one pending list per calling app and show one notification per app reading *‹App› wants to use
   passkeys for N site(s).* (plural forms) with one action *Check* and no *Block*. A repeated request for a site
   already on the list SHALL NOT change N (M3, T8, T9).
2. THE notification text SHALL be the same for every N; at N > 1 its small icon SHALL be the warning symbol, with no
   other change (M3).
3. Swiping the notification away SHALL NOT reset the pending list; the app's next request, also one for a site already
   on the list, SHALL post the notification again with N unchanged (M3).
4. THE notification SHALL alert (sound and vibration as the channel sets them, and the pop-up) at every request of
   an app that reaches it: when N rises, at a repeat for a site already on the list while the notification is shown,
   and when it is posted again after a swipe. Only the update after *Download* or *Reject*, which answers no app
   request, SHALL be silent. Reason: the maintainer wants the pop-up whenever an app wants a passkey; Android's own
   throttling of rapid repeats is accepted. The channel `app_checks` SHALL be created with `IMPORTANCE_HIGH`, so an alerting post pops up over the
   open app, and KeltKey SHALL never change its settings afterwards, so the user can lower it or make it silent in
   Android's notification settings (M3, T8).
5. THERE SHALL be one channel `app_checks`, no notification group, and `VISIBILITY_PRIVATE` without a public version
   (M3).
6. AT most 64 sites SHALL be stored per app; beyond that the notification and the Check dialog SHALL say "more than
   64". AT most 256 apps SHALL have a pending list; beyond that the list of the app with the oldest change SHALL be
   dropped with its notification (M3, T9).
7. WHILE notifications are off (`POST_NOTIFICATIONS` not granted, or the app's notifications or its channel turned
   off), an unnamed query SHALL change nothing: nothing counted, nothing recorded, nothing posted (M3).
8. THERE SHALL be no in-app list of asking apps and no snackbar (M3).
9. THE pending lists SHALL stay consistent when several queries arrive at once, and the shown N SHALL be the current
   one also after a burst of requests (T8, T9).
10. WHEN the user taps *Check* or the notification, KeltKey SHALL open a dialog that lists every site on the app's
    pending list, explains what an app check downloads, shows a hint that this is unusual at N > 1 and, at N > 3,
    instead of the hint the warning *‹App› asked for passkeys of N sites. It may be probing which accounts you have.
    If this is unexpected, consider uninstalling it.*, and offers *Download* and *Reject* (M12, T10).
11. *Download* SHALL download and store the app lists of all listed sites, with no per-site choice, then show per
    site *‹App› can now use your passkey for ‹site›.*, *‹site› does not name ‹App› as its app.* or the "could not
    download the app list" message. Sites with one of the first two results SHALL leave the pending list; a site
    whose download failed SHALL stay on it (M12).
12. *Reject* SHALL remove the listed sites from the pending list and store no rejection, so the app's next request
    starts a new notification at 1, unless a site arrived while the dialog was open, which stays pending (M12).
13. Back or a tap outside before *Download* or *Reject* SHALL change nothing (M12).
14. *Download* and *Reject* SHALL act only on the sites the dialog listed when it opened. A site that arrives while
    the dialog is open SHALL stay pending and keep or get its notification; the open dialog's list SHALL NOT be
    refreshed (M12).
15. THE dialog SHALL open only for an intent that carries the token of a stored pending list, and SHALL use that
    list's package, certificate and sites; an `ACTION_APP_CHECK` intent from another app, including the app the list
    names, SHALL open nothing (T8, T9, T10).

### Requirement 5: Notifications permission and its status

1. AFTER the gates, once, KeltKey SHALL show a step (not a gate) *Allow notifications so KeltKey can tell you when an
   app wants a passkey* with *Allow* and *Not now*; *Allow* SHALL request `POST_NOTIFICATIONS`; *Not now* and back
   SHALL continue without asking (M7, T11).
2. THE Settings tab SHALL show a red dot permanently while notifications are off, like the provider dot (M7, T11).
   Notifications count as off when the app's notifications are off or KeltKey's notification channel is blocked.
3. THE Settings section *Passkey provider* SHALL show below its header, in this order: the provider status row;
   *Open passkey settings* only while the provider is turned off or its status is unknown; vertical spacing only
   while that button is shown; the notification status row (the pattern of the provider status row), always; *Turn
   on notifications* only while notifications are off. Expanded, its explanation SHALL also say why KeltKey needs
   notifications and SHALL end with *Open passkey settings* while the provider is turned on and *Open notification
   settings* while notifications are on. The notification status row SHALL be on the Settings tab only (M7, T11).
4. THE provider status lines SHALL name what is turned on: *Passkeys turned on.*, *Passkeys turned off. Turn on
   ‹app name› in Android's passkey settings.*, *Passkeys: status unknown. Make sure ‹app name› is turned on in
   Android's passkey settings.*, on the setup step and on the Settings tab; the notification status lines SHALL read
   *Notifications turned on.* and *Notifications turned off. KeltKey cannot tell you when an app wants a passkey.*
   (M7).
5. *Turn on notifications* SHALL show Android's `POST_NOTIFICATIONS` dialog while Android still allows it, and
   otherwise open Android's notification settings for KeltKey (M7, T11).

### Requirement 6: The Settings section *App checks* is removed

1. THE Settings tab SHALL have six sections; the section *App checks* with its count and *Reset* SHALL be removed, and
   README's Settings description SHALL be updated (M8).

### Requirement 7: KeltKey owns the privacy-policy texts

1. KeltKey SHALL be the source of the app privacy-policy texts; keltweb consumes them from the app (M10).
2. THE policy SHALL state the use-time downloads after the confirmation, the downloads behind *Check*, the locally
   stored per-site app lists, the stored record of apps that asked, and the notifications, in English with the German
   binding version; the keltweb-source sentences in `i18n/TRANSLATION_KEYS.md` SHALL be corrected to the current
   ownership (M10).

### Requirement 8: Documentation and the gate

1. `TECHNICAL.md` SHALL state that apps without `CallingAppInfo` cannot use KeltKey, that an app without a passkey
   falls back to its other sign-in, that creating a passkey in an app also checks the app, and that
   `assetlinks.json` comes from the rpId host, which may differ from the app's backend (M10).
2. `README.md` SHALL describe the app check on use and the removed Settings section (M8, M10).
3. Every new or changed user-visible string SHALL be in the catalog with a context and translated into all locales on
   model `claude-opus-5.5` (M10; `keltkey-i18n.md`).
4. The gate `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug` SHALL pass, with no new lint
   baseline or suppression.
5. THE probe test app and the slot occupier app of the device checks SHALL live in `tools/test-apps/`, outside the
   app build, built only on demand (M13; design §15).

## Acceptance criteria

1. `AppListCacheTest`, `AppCheckTest`, `DigitalAssetLinksEntriesTest`, `AssetLinksDownloadTest`,
   `AppCheckNotificationsTest`, `QueryListingTest`, `AppCheckDialogModelTest`, `StrongBoxStatesTest`,
   `ProviderErrorsTest`, `InfoRulesTest`, `CallerVerifierTest`, `PrivacyPolicyTest` and `TranslationCatalogTest` pass,
   without network access other than the local MockWebServer.
2. `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug` passes.
3. The dev APK declares `android.permission.POST_NOTIFICATIONS` and no other new permission; no `app_checks`
   SharedPreferences file is written any more.
4. The Settings tab shows six sections; the *App checks* section, the `settings_app_checks_*` strings and the old
   `app_check_title` / `app_check_body` / `app_check_question` strings are gone.
5. The catalog has 450 translatable keys (430 `<string>`, 20 `<plurals>`) and 12 non-translatable keys.
6. On phones, the device checks of `device-test.md` (`TESTS.md` 318–335) are recorded with their results; check 331
   stays open until phones with Android 14 and Android 16 are available (design §14).

## Out of scope

Deliberately not included (M11): per-(site, app) permissions, the permission question, a toggle, an allowed-sites
list, a bulk download outside the Check dialog, an inventory snackbar, a panel shared with the site-icon list, a
*Block* action, a stored rejection, per-site choices in the Check dialog, a time window or rate limit for
notifications, a separate warning notification, notification grouping, a migration of the dropped permissions, a special message for a duplicate passkey, an overall download time limit, and the "feed
authData" trick against pruning. Later, not in this spec: *Connected apps: N* in a passkey's detail view.

Also out of scope: changes to the okhttp transport and address rule (okhttp), the rpId public-suffix rule
(public-suffix-list), `RpIdValidator`, and browser verification in the selection phase.
