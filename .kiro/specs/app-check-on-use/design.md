# KeltKey — Design: check an app against the site's app list when it uses a passkey

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [i18n rules](../../steering/keltkey-i18n.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [okhttp design](../okhttp/design.md) · [public-suffix-list design](../public-suffix-list/design.md) · [network-on-request design](../network-on-request/design.md) · [setup-settings-info-tabs design](../setup-settings-info-tabs/design.md) · [welcome-gate-info-page design](../welcome-gate-info-page/design.md) · [app-privacy-policy design](../app-privacy-policy/design.md) · [strongbox-self-test design](../strongbox-self-test/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M11**, its technical decisions **T1–T12**. Decisions of
earlier specs are always qualified with their spec folder name (for example `okhttp M4`).

## 0. Decision log (authority)

### Maintainer decisions

| # | Decision | Overrules |
|---|---|---|
| M1 | **The query phase decides a native caller from a per-site cached app list, offline.** An allowlisted browser is unchanged (allowlist, origin/rpId check, the public-suffix rule of public-suffix-list). A native caller with a populated `CallingAppInfo` is offered a site's passkeys only when the site's **cached** app list names its package and signing-certificate SHA-256 (matched as Digital Asset Links, DAL); otherwise the service returns nothing, identical to "no passkey". The query makes no network request. | **on-device-passkeys §12.1** and **§9**, as far as the query phase lists a native caller's passkeys without checking the caller; **network-on-request M4**, as far as a native caller is admitted by a stored per-(site, app) permission asked before the fetch |
| M2 | **No match → nothing, and a notification only if a passkey exists.** A native caller not named by the cached list, or for a site with no cached list, gets no entry; **if and only if** KeltKey holds a passkey for that rpId, KeltKey posts a notification (M3). A caller without `CallingAppInfo` gets nothing and no notification; this is a documented limitation. A stale cache may still name an app the site has removed: the caller sees entries but is refused after the fingerprint (M4). | — |
| M3 | **Notification and Check.** The notification reads *‹App› wants to use your passkey for ‹site›.* with the single action *Check* and no *Block*. *Check* opens a KeltKey dialog that explains what an app check downloads and lets the user download the site's app list, which KeltKey stores; the result is *‹App› can now use your passkey. Please try again.* or *‹site› does not name ‹App› as its app. KeltKey will not give it the passkey.* Notifications are rate-limited per app; repeated requests from one app across many sites become the warning *‹App› asked for passkeys of N sites. It may be probing which accounts you have. If this is unexpected, consider uninstalling it.* While notifications are off (`POST_NOTIFICATIONS` not granted, or the app's notifications or its channel turned off), an unnamed query changes nothing: no counting, no rate-limit window, no warning threshold consumed, no pending check; the permanent red dot (M7) shows that this safety net is off. A swiped-away notification is gone: no in-app list, no snackbar. | **network-on-request M14**, as far as the app's label is shown in the app-check question (it is now shown in the notification and the Check dialog) |
| M4 | **The app flows download the current list after the biometric confirmation and check against the new list.** Using a passkey: prompt *Sign in and download current app list for ‹site›* → fingerprint/screen lock → download → check → sign or refuse; the cache is updated. Creating a passkey: prompt *Create passkey and download app list for ‹site›* → confirmation → download → check → if not listed, refuse and delete the generated key. The former app-check question is removed (the title informs; the confirmation is the consent). The download has no overall time limit and shows a waiting state with *Cancel*; after *Cancel* nothing is signed, also not on a late completion. A download failure refuses (the user retries later). A pruned operation (`ERROR_KEY_OPERATION_EXPIRED`) is detected and re-prompted with a new operation, reusing the list already downloaded in this flow (in memory, no new download). No "feed authData" trick against pruning. The download uses okhttp's clients and connection rule (okhttp M3, M4, M8) and the existing `assetlinks.json` rules (no redirect, size cap). | **network-on-request M4**, as far as the app list is fetched before the biometric prompt behind a stored per-(site, app) permission and its question; **on-device-passkeys §9**, **§12.2** and **§12.3**, as far as `DigitalAssetLinks.verify` runs inside `CallerVerifier` before the prompt |
| M5 | **Browser flows download no app list and keep their prompt titles.** | — |
| M6 | **Per-site cache, no permissions.** KeltKey keeps each site's app list (from its `assetlinks.json`) on the phone, with no expiry, replaced in full on every app use and on every *Check*; a refreshed list that no longer names an app removes it, and a second app of the same site passes once the site's list is stored. There are no stored per-(site, app) permissions (the `AppCheckPermissions` are dropped) and no migration (only one device exists). | **network-on-request M4** and **T5**, as far as app checks are gated by stored `AppCheckPermissions`; **network-on-request M9**, as far as a reinstall resets the app-check permissions (it now resets the cache) |
| M7 | **Notifications onboarding and status.** A start-screen step (not a gate) *Allow notifications so KeltKey can tell you when an app wants a passkey* with *Allow* / *Not now* requests `POST_NOTIFICATIONS`. A red dot on the Settings tab stays permanently while notifications are off, like the provider dot. The notification status row (the pattern of the provider status row) stands in the Settings section *Passkey provider*, on the Settings tab only (the start screen has its own step). *Passkey provider*, always visible below the header, in this order: (1) the provider status row, whose lines now name what is turned on: *Passkeys turned on.* (check icon), *Passkeys turned off. Turn on ‹app name› in Android's passkey settings.* (warning icon), *Passkeys: status unknown. Make sure ‹app name› is turned on in Android's passkey settings.* (question-mark icon); the row is the one the setup step shows, so the change applies there too, and the developer build keeps saying *KeltKey Dev* where today's lines do; (2) *Open passkey settings*, only while the provider is turned off or its status is unknown; (3) vertical spacing, only while (2) is shown; (4) the notification status row, always: *Notifications turned on.* (check icon) or *Notifications turned off. KeltKey cannot tell you when an app wants a passkey.* (warning icon); (5) *Turn on notifications*, only while notifications are off: one button for both cases, which shows Android's `POST_NOTIFICATIONS` dialog while Android still allows it and otherwise opens Android's notification settings for KeltKey. Only when expanded, in this order: (1) the explanation, which now also says why KeltKey needs notifications (so it can tell you when an app wants a passkey); (2) *Open passkey settings*, while the provider is turned on; (3) *Open notification settings*, while notifications are on (Android's notification settings for KeltKey). | **setup-settings-info-tabs M6**, as far as the app opens the start view directly after the gates (a one-time notifications step precedes it); **setup-settings-info-tabs M16**, as far as the *Passkey provider* controls are the provider status row and *Open passkey settings* and its explanation holds only the intro, the steps, the service-limit hint and, while turned on, *Open passkey settings*; **setup-settings-info-tabs M28**, as far as the status lines read "Turned on.", "Turned off. …" and "Status unknown: make sure …"; **setup-settings-info-tabs M29**, as far as *Passkey provider* shows only the provider status row below its header; **setup-settings-info-tabs M12**, as far as the Settings badge shows only while the provider is off |
| M8 | **The Settings section *App checks* is removed; the tab has six sections.** README's Settings description is updated. | **network-on-request M5**, as far as Settings has the section *App checks* with its *Allowed app checks* count and *Reset*; **network-on-request T13**, as far as `appChecksExplained` exists |
| M9 | **KeltKey enables neither `isAutoSelectAllowed` nor the single-tap biometric flow (`BiometricPromptData`) on its entries**, so the selection activity starts only after the user taps the entry in the system sheet and always performs the use-time app check. If this changes, the use-time check must be re-evaluated. | — |
| M10 | **Texts and documentation.** KeltKey owns the privacy-policy texts; keltweb consumes them from the app. The policy states the use-time downloads after the confirmation, the downloads behind *Check*, the locally stored per-site app lists, the stored record of apps that asked, and the notifications (English, with the German binding version). The keltweb-source sentences in `i18n/TRANSLATION_KEYS.md` are corrected to the current ownership. The spec lists every new or changed user-visible string with its English text and translator note; the implementation writes them and translates them into all locales on model `claude-opus-5.5`. `TECHNICAL.md` states: apps without `CallingAppInfo` cannot use KeltKey; an app without a passkey falls back to its other sign-in; creating a passkey in an app also checks the app; `assetlinks.json` comes from the rpId host, which may differ from the app's backend. | **app-privacy-policy M2**, as far as the policy texts are keltweb `cb450d9`'s, copied; **network-on-request M8** and **M10**, as far as the website is the source of the policy texts and the maintainer copies them to the app; **network-on-request T14**, as far as `app_privacy_phone_settings` names the app-check permissions |
| M11 | **Deliberately not included:** per-(site, app) permissions, the permission question, a toggle, an allowed-sites list, a bulk download, an inventory snackbar, a panel shared with the site-icon list, *Block*, a migration, a special message for duplicate passkeys, an overall download time limit, the "feed authData" trick. Later, not in this spec: *Connected apps: N* in a passkey's detail view. | — |

### Technical decisions

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **`AppListCache`** over its own SharedPreferences file `app_lists`: one entry per rpId, a string set of `‹packageName›\|‹64 lowercase hex›` for the android_app targets the site names. `put(rpId, entries)` replaces the whole set (so a removed app disappears); `contains(rpId, packageName, certSha256)` is the query-phase lookup; a missing or unreadable entry counts as "no list". Not backed up (`allowBackup="false"`). | — | §3 |
| T2 | **`AppCheck`** (pure) over an `AppListSource` and the cache: `cachedAllows` reads the cache only; `refresh` gets the site's entries from the source, replaces the cache for the rpId and returns `Linked`, `NotLinked` or `Unavailable(error)`. `DigitalAssetLinks(clients)` is the `AppListSource`: `appEntries(rpId)` downloads with okhttp T7's `downloadAssetLinks`, maps `Failed` to its existing `AssetLinksUnavailable` exception and `DAL:` log lines, and parses every android_app target. A failed download leaves the cache unchanged; a 200 body that does not parse counts as a list naming no app. A `NotLinked` outcome becomes `CallerNotVerified` with `Refusal.AppNotLinked`, built by `appNotLinked(packageName, rpId)` in `AppCheck.kt`. | **network-on-request T18**, as far as `DigitalAssetLinks` sets `Refusal.AppNotLinked` | §3 |
| T3 | **The app-list download is cancellable.** `downloadAssetLinks` (okhttp T7) gets an optional parameter `onCall: (Call) -> Unit = {}` that receives the OkHttp `Call` before `execute()`; its results, rules and other callers are unchanged. `DigitalAssetLinks.appEntries` cancels that `Call` when its coroutine is cancelled, so *Cancel* closes the connection at once. | **okhttp T7**, as far as the signature is `downloadAssetLinks(clients, rpId)` (an optional `onCall` is added; results and rules unchanged) | §3 |
| T4 | **`VerifiedClient` gains `certSha256: ByteArray?`** (the native caller's signing-certificate SHA-256, null for a browser). `CallerVerifier.verify` no longer downloads or matches `assetlinks.json` and no longer takes a consent; for a native caller it resolves the rpId (public-suffix-list T6), checks exactly one signer and returns the client with `certSha256`. `singleSignerSha256(info)` in `CallerVerifier.kt` is shared with the query phase. | **network-on-request T6**, as far as `CallerVerifier` owns a pre-prompt permission gate and is the only caller of `DigitalAssetLinks.verify` | §6 |
| T5 | **Post-prompt order in both activities** for a native caller: operation (`initSignature`) → `BiometricPrompt` → download (`AppCheck.refresh`, the `Downloading` state with *Cancel*) → check → sign/store. On create, the exclusion check of a native caller runs after a `Linked` outcome, and every refusal, *Cancel* or back press after key generation deletes the key. A StrongBox fallback round and a prune re-prompt reuse the `Linked` outcome and download nothing. | **network-on-request T7**, as far as `Reason.AppCheckDeclined` exists for a declined pre-prompt question; **on-device-passkeys §12.2** step 4.1, as far as the exclusion check of a native caller runs before any key is generated | §5 |
| T6 | **A pruned operation is `Reason.OperationExpired`.** `HardwareKeyStore.isOperationExpired(e)` is true when the cause chain holds an `android.security.KeyStoreException` whose `numericErrorCode` equals `KeyStoreException.ERROR_KEY_OPERATION_EXPIRED`; the chain walk is the pure `expiredInChain(e, expected, codeOf)` beside `transientInChain`. `completeAssertion` and `completeRegistration` test it before the StrongBox-fallback branch and throw `OperationExpired`; `completeRegistration` then keeps the key. `Authenticator.reopenRegistration(prepared)` opens a new operation on the same key. The activity re-prompts at most once per flow; a second prune is `Internal`, and on create the key is deleted first (§5.1). This holds in every flow, browser flows included, because the detection sits in `Authenticator`; there the operation's idle time is only the prompt. | — | §5.2 |
| T7 | **The query-phase decision is the pure `queryListing(…)`** in `provider/QueryListing.kt` (`LIST`, `NOTHING`, `NOTHING_NOTIFY_IF_HELD`). The service answers a caller the cache does not name before it reads that site's rows, and hands the notification decision to the notifier on the application scope. A native caller without exactly one signer gets `NOTHING` and no notification, because the selection phase would refuse it anyway (`Refusal.SeveralSigners`). | — | §4 |
| T8 | **`AppCheckNotifier`** posts the notification on the channel `app_checks`, created in `KeltKeyApplication.onCreate`. *Check* is an immutable `PendingIntent` into `MainActivity` that carries only the random 128-bit token of a pending check the notifier recorded (with the caller's certificate taken from `CallingAppInfo`), so no other app can name a pending check. While notifications are off, `afterUnnamedQuery` returns before it reads rows or touches the notification state (M3). "Notifications on" means the app's notifications are enabled **and** the channel is not blocked. The app's label comes from `appLabel` (the `<queries>` entry of network-on-request M14, kept). | **network-on-request T8**, as far as the label is shown in the app-check dialog | §7.1 |
| T9 | **`AppCheckNotifications`** (pure logic over `NotificationStateStorage`, stored in SharedPreferences `app_check_notifications`; every public method runs under one `synchronized(lock)`, because parallel queries call it): per package (at most 256 packages), the set of rpIds it asked for (capped at 64, with no expiry), the time of its last notification and whether it was warned; and the pending checks (capped at 32), each with a random token. `decide(package, rpId, now)` returns `Silent`, `Notify` or `Warn(n)`; the first warning ignores the window. The window, the warning threshold and whether the site count expires are **open points** (§14); the implementation uses the proposed defaults until the maintainer sets them. | — | §7.2 |
| T10 | **The Check dialog** is shown by `MainActivity` over the main screen, driven by `AppCheckViewModel` and the pure `AppCheckDialogModel` (`Explain` → `Working` → `Ok` / `Refused` / `Unavailable`). It opens only for a stored pending check. | — | §7.3 |
| T11 | **The notifications step** is `AppScreen.NOTIFICATIONS`, not a gate: shown after the gates while `notificationsStepPending(prompted, notificationsOn)`; *Allow*, *Not now* and back set `notifications_prompted`. While a gate is shown, `MainActivity` sets `requested` to the step while it is pending, else to `MAIN`. The Settings badge shows while the provider is off after setup **or** notifications are off. *Passkey provider* gets the layout of M7; *Turn on notifications* chooses between the permission dialog and the system settings with the pure `notificationsAction(granted, requested, showRationale)`, the pattern of `cameraPermission`, over the new flag `notifications_requested`. | **setup-settings-info-tabs T2**, as far as the destinations are the gates, `INFO` and `MAIN`, and `MainActivity` sets `requested = MAIN` while a gate screen is shown | §7.4, §8 |
| T12 | **Removals.** `AppCheckPermissions.kt` and `AppCheckStore.kt` with every class in them, `AppCheckConsent`, `provider/AppCheckPrompt.kt` (`askAppCheck`; `appLabel` moves to `provider/AppLabel.kt`), `ProviderStatus.AskAppCheck`, `Reason.AppCheckDeclined`, `DigitalAssetLinks.verify`, `fetch`, `unavailable` and `matches`, the Settings *App checks* section with its strings, and `app_check_title` / `app_check_body` / `app_check_question`. The `app_checks` SharedPreferences file is no longer read or written; nothing migrates. | **network-on-request T9**, as far as `ProviderStatusScreen` has the `AskAppCheck` state | §13 |

## 1. Overview

KeltKey moves the app check from a one-time, pre-fetch permission to a check that runs each time an app uses a
passkey, and stops the query phase from telling an unverified app which sites the user has passkeys for. On API 34+
any app can ask Credential Manager which providers have results for an rpId (`prepareGetCredential` with
`hasCredentialResults`) without showing a sheet, because the permissions it needs
(`CREDENTIAL_MANAGER_QUERY_CANDIDATE_CREDENTIALS`, `CREDENTIAL_MANAGER_SET_ALLOWED_PROVIDERS`) have protection level
*normal* (AOSP `frameworks/base/core/res/AndroidManifest.xml`). Today KeltKey answers such a query with its entries
for any caller.

In the **query phase** the service keeps the browser path unchanged and, for a native caller, consults a per-site
cache of the app lists it has downloaded before (§3). It lists a site's passkeys only when the cached list names the
caller's package and signing certificate. Otherwise it returns nothing, exactly as for a site with no passkey, and
afterwards, if it does hold a passkey for that site, posts a notification so the user can let the app through (§7).
The query makes no network request and shows no UI, as before.

In the **selection phase**, which starts only after the user taps a KeltKey entry (M9), the native flows create the
Keystore operation, show the biometric prompt with a title that says a download follows, download the site's current
app list, check the caller against the new list and only then sign (§5). The download replaces the cache, so the next
query is up to date and a second app of the same site is covered. Browser flows download no app list and keep their
titles; they share only the handling of a pruned operation (§5.2).

The per-(site, app) permission, its question dialog and the `app_checks` store are removed; the cache replaces them.
A start-screen step asks for notification permission, and the Settings tab shows and reminds about the notification
state (§8).

**Technology stack (locked):** the app's own: Kotlin, Jetpack Compose with Material 3 (Compose BOM `2026.09.00`),
`androidx.credentials` provider APIs, `androidx.biometric` 1.1.0, Room (unchanged schema), SharedPreferences for the
cache and the notification state, `androidx.core` `NotificationCompat` / `NotificationManagerCompat`,
kotlinx.coroutines, AGP 9.4.1, JVM unit tests with JUnit 4, and the OkHttp transport of the okhttp spec. The one new
permission is `android.permission.POST_NOTIFICATIONS`. No new dependency, no schema change, no migration.

## 2. Files

| File | Change |
|---|---|
| `verification/AppListCache.kt` (new) | the cache, `AppListStorage`, `SharedPreferencesAppListStorage` (T1) |
| `verification/AppCheck.kt` (new) | `AppListSource`, `AppCheck`, `AppCheckOutcome`, `appNotLinked` (T2) |
| `verification/DigitalAssetLinks.kt` | implements `AppListSource`: `appEntries(rpId)`, companion `entriesOf(json)`; `verify`, `fetch`, `unavailable` and `matches` removed (T2, T3, T12) |
| `verification/AssetLinksDownload.kt` | the optional `onCall` parameter of `downloadAssetLinks` (T3) |
| `verification/CallerVerifier.kt` | no download, no consent; `singleSignerSha256`; `AppCheckConsent` removed (T4) |
| `verification/VerifiedClient.kt` | `certSha256: ByteArray?` (T4) |
| `verification/AppCheckNotifications.kt` (new, pure) | `PendingCheck`, `AppAsks`, `NotificationStateStorage`, `NotifyDecision`, `AppCheckNotifications`, `notificationsOn` (T9) |
| `verification/NotificationStateStorage.kt` (new) | `SharedPreferencesNotificationStateStorage` over `app_check_notifications` (T9, §7.2) |
| `verification/AppCheckPermissions.kt`, `verification/AppCheckStore.kt` | removed (T12) |
| `authenticator/AuthenticatorException.kt` | `Reason.OperationExpired`; `Reason.AppCheckDeclined` removed (T6, T12) |
| `authenticator/Authenticator.kt` | `OperationExpired` detection in `completeAssertion` / `completeRegistration`; `keepKey` in `completeRegistration`; `reopenRegistration`; `checkExclusion`; `prepareRegistration(…, checkExclusion)` (§5) |
| `keystore/HardwareKeyStore.kt` | `isOperationExpired(e)` (T6) |
| `keystore/StrongBoxStates.kt` | the pure `expiredInChain(e, expected, codeOf)` beside `transientInChain` (T6) |
| `provider/QueryListing.kt` (new, pure) | `Listing`, `queryListing` (T7) |
| `provider/KeltKeyCredentialProviderService.kt` | the query-phase decision, the hand-off to the notifier, the M9 invariant (§4) |
| `provider/GetPasskeyActivity.kt`, `provider/CreatePasskeyActivity.kt` | the post-prompt order, the `Downloading` state, the prune re-prompt, native titles (§5) |
| `provider/ProviderStatusScreen.kt` | `ProviderStatus.Downloading(site, onCancel)` and its rendering; `AskAppCheck` removed (§5.1, T12) |
| `provider/ProviderErrors.kt` | `AppCheckDeclined` removed; `OperationExpired` as a safety net (§5.2) |
| `provider/AppLabel.kt` | receives `appLabel` from the removed `AppCheckPrompt.kt` (T12) |
| `provider/AppCheckNotifier.kt` (new) | the channel, the posting, the hand-off from the service (T8) |
| `KeltKeyApplication.kt` | creates the channel in `onCreate` (T8) |
| `ui/appcheck/AppCheckDialogModel.kt` (new, pure), `ui/appcheck/AppCheckViewModel.kt` (new), `ui/appcheck/AppCheckDialog.kt` (new) | the Check dialog (T10) |
| `ui/onboarding/NotificationsStepScreen.kt` (new) | the start-screen step (T11) |
| `ui/onboarding/InfoRules.kt` | `AppScreen.NOTIFICATIONS`, `notificationsStepPending`, `afterGates`, the new `isGate`, `startScreen`, `shownScreen`, `showSettingsBadge`, `NotificationsAction`, `notificationsAction` (T11) |
| `ui/MainActivity.kt` | the step and its permission request, the Check routing, the notification state, the badge, Settings wiring, *Turn on notifications* and *Open notification settings* (§7, §8) |
| `ui/settings/SettingsScreen.kt` | the *Passkey provider* layout of M7 with the private `NotificationStatusRow`; the *App checks* section removed (§8) |
| `ui/onboarding/ProviderSetup.kt` | KDoc of `ProviderStatusRow` / `providerStatusText` cites app-check-on-use M7 for the changed lines; no code change (the keys stay) (§8) |
| `data/AppSettings.kt` | `notificationsPrompted` (key `notifications_prompted`) and `notificationsRequested` (key `notifications_requested`) (§7.4, §8) |
| `AppContainer.kt` | `appListCache`, `appCheck`, `appCheckNotifications`, `appCheckNotifier`; `CallerVerifier(allowlist, publicSuffixes)`; `appCheckPermissions` removed; `appScope` readable by the notifier (§3, §6, §7) |
| `AndroidManifest.xml` | `POST_NOTIFICATIONS`; the `INTERNET` and `<queries>` comments (§10) |
| `res/values/strings.xml`, every `values-*/strings.xml`, `i18n/*` | §9 |
| `README.md`, `TECHNICAL.md` | §10 |
| tests under `app/src/test/java/app/keltkey/` | §12 |

Source paths without a prefix are under `app/src/main/java/app/keltkey/`.

## 3. The cache and the app check (M6, T1, T2, T3)

### 3.1 `AppListCache`

```kotlin
class AppListCache(private val storage: AppListStorage) {
    /** True iff the cached list for [rpId] names (packageName, certSha256). No network. */
    fun contains(rpId: String, packageName: String, certSha256: ByteArray): Boolean
    /** Replaces the cached list for [rpId] with [entries] (the whole app list). False if the write failed. */
    fun put(rpId: String, entries: Set<String>): Boolean

    companion object {
        /** "‹packageName›|‹64 lowercase hex›"; null if the package name or the hash is invalid. */
        fun entry(packageName: String, certSha256: ByteArray): String?
    }
}
interface AppListStorage {
    fun read(rpId: String): Set<String>?   // null: no list
    fun write(rpId: String, entries: Set<String>): Boolean
}
```

`entry` accepts a package name matching `[A-Za-z0-9_.]{1,255}` and a 32-byte hash, as `AppCheckKey.encode` did; for
anything else it returns null, and `contains` is then false. The rpId is the preference key; it is already
`RpIdValidator`-checked and public-suffix-checked where it comes from. `SharedPreferencesAppListStorage` stores one
`putStringSet` per rpId with `commit()`; it logs a failed commit at WARN, and an unreadable value
(`ClassCastException`) at WARN and returns null. Replacing the whole set on each download is what makes a removed app
disappear and a second app of the same site pass at once (M6).

### 3.2 `AppCheck`

```kotlin
fun interface AppListSource {
    /** The site's app-list entries. @throws AuthenticatorException AssetLinksUnavailable with AppListUnavailable. */
    suspend fun appEntries(rpId: String): Set<String>
}

class AppCheck(private val source: AppListSource, private val cache: AppListCache) {
    fun cachedAllows(rpId: String, packageName: String, certSha256: ByteArray): Boolean =
        cache.contains(rpId, packageName, certSha256)

    suspend fun refresh(rpId: String, packageName: String, certSha256: ByteArray): AppCheckOutcome {
        val entries = try { source.appEntries(rpId) } catch (e: AuthenticatorException) { return AppCheckOutcome.Unavailable(e) }
        cache.put(rpId, entries)                       // a failed write is logged by the storage; the outcome stands
        return if (AppListCache.entry(packageName, certSha256) in entries) AppCheckOutcome.Linked else AppCheckOutcome.NotLinked
    }
}

sealed interface AppCheckOutcome {
    data object Linked : AppCheckOutcome
    data object NotLinked : AppCheckOutcome
    class Unavailable(val error: AuthenticatorException) : AppCheckOutcome
}

/** CallerNotVerified with Refusal.AppNotLinked: the text "could not verify that the app … belongs to …". */
fun appNotLinked(packageName: String, rpId: String): AuthenticatorException
```

`AppCheck` has no Android dependency and no logging, so it is JVM-tested with a fake source and an in-memory storage.
It is the only writer of `AppListCache`. Cancellation (`CancellationException`) passes through `refresh` untouched.

### 3.3 `DigitalAssetLinks` as the source

`DigitalAssetLinks(clients: HttpClients)` keeps its constructor (okhttp T7) and implements `AppListSource`:

- `appEntries(rpId)` runs `downloadAssetLinks(clients, rpId, onCall = …)` on `Dispatchers.IO` inside a
  `coroutineScope`, together with a watcher coroutine
  (`launch(start = CoroutineStart.UNDISPATCHED) { try { awaitCancellation() } finally { call.cancel() } }`, started
  undispatched so its `finally` also runs when the scope is cancelled before the watcher would have been dispatched)
  that cancels the recorded `Call` when the scope is cancelled. The `Call` is held by a small private class whose
  `set(call)` cancels the call at once if cancellation came first. The watcher is cancelled when the download returns.
- On `Failed` it logs and throws exactly as `fetch` and `unavailable` do today (`DAL: fetch failed for rpId=… package=…`
  or `DAL: ‹why› for rpId=…`, `AssetLinksUnavailable` with `Refusal.AppListUnavailable(rpId)`); the package is no
  longer part of the line, because `appEntries` has none.
- On `Ok(json)` it returns `entriesOf(json)`. If `entriesOf` throws `JSONException`, it logs
  `DAL: malformed assetlinks.json for rpId=…` at WARN and returns `emptySet()`.

`entriesOf(json): Set<String>` (companion, pure) collects, for every statement whose `relation` contains
`delegate_permission/common.handle_all_urls` and whose `target.namespace == "android_app"`, the entry
`"‹target.package_name›|‹fingerprint›"` for each `sha256_cert_fingerprints` element that matches
`^([0-9A-Fa-f]{2}:){31}[0-9A-Fa-f]{2}$` (the colon form that today's `matches` accepts, case-insensitively); the
fingerprint is that element with colons removed and lower-cased. Any other element (colon-less, colons in other
places, wrong length) and a package name `AppListCache.entry` would reject are skipped. `include` statements are not followed (unchanged). It throws
`JSONException` when the body is not a JSON array. `fingerprint(sha256)` stays.

`downloadAssetLinks` (okhttp T7) gets the parameter `onCall: (Call) -> Unit = {}`, called with the `Call` right before
`execute()`. A cancelled call fails with an `IOException` inside `execute()` or the read loop, which the function
already returns as `Failed("fetch failed", e)`; the caller's coroutine then throws its `CancellationException`.

## 4. Query phase (`KeltKeyCredentialProviderService`, M1, M2, M9, T7)

`onBeginGetCredentialRequest` is unchanged up to the TEE gate and the trash purge. `entriesFor` changes as follows.
The framework waits about 3 s for a provider's answer, so the query reads only the cache and, for an unnamed caller,
answers before any row read.

**The caller's facts are computed once per request; the listing is decided per option.** With
`info = request.callingAppInfo`, `hasCallingInfo`, `originPopulated` and `singleSignerSha256(info)` are computed once
per request; `queryListing(…)` is evaluated per option, with that option's `cachedAllows`:

```kotlin
enum class Listing { LIST, NOTHING, NOTHING_NOTIFY_IF_HELD }

fun queryListing(hasCallingInfo: Boolean, originPopulated: Boolean, oneSigner: Boolean, cachedAllows: Boolean): Listing = when {
    !hasCallingInfo -> Listing.NOTHING
    originPopulated -> Listing.LIST              // a browser path: unchanged
    !oneSigner -> Listing.NOTHING                // could never be verified
    cachedAllows -> Listing.LIST
    else -> Listing.NOTHING_NOTIFY_IF_HELD
}
```

- `originPopulated` is `info.isOriginPopulated()`. Such a caller is listed as today: an allowlisted browser through
  `originHost` and the public-suffix rule (public-suffix-list T7); a privileged caller whose origin
  `getOrigin(allowlist)` rejects is listed for `parsed.rpId` as today and refused in the selection phase with
  `UntrustedBrowser` (network-on-request M13). Setting an origin needs the privileged permission
  `CREDENTIAL_MANAGER_SET_ORIGIN`, so this is not a path for ordinary apps.
- `oneSigner` and the hash come from `singleSignerSha256(info)` (T4). Not exactly one signer gives `NOTHING` (T7).
- `cachedAllows` is `appCheck.cachedAllows(rpId, info.packageName, certSha256)`, per option's rpId.

**Per option.** The rpId is resolved leniently as today (`RequestOptions.parse`, the browser host, the public-suffix
rule); an option that fails is skipped. Then:

- `LIST`: the rows are read and built into entries exactly as today (`findByRpId`, not in the trash, Keystore key
  present, `allowCredentialIds` filter).
- `NOTHING`: no rows are read. A missing `CallingAppInfo` logs once per request at INFO
  `Service: no callingAppInfo; native caller cannot be checked`; not exactly one signer logs
  `Service: ‹package› has not exactly one signer; no entry` at INFO.
- `NOTHING_NOTIFY_IF_HELD`: no rows are read before the answer. The rpId and the option's `allowCredentialIds` are
  collected for the notifier, and `Service: ‹package› not named by ‹rpId›'s cached list; no entry` is logged at INFO.

After `callback.onResult(…)`, if anything was collected, the service calls
`appCheckNotifier.afterUnnamedQuery(packageName, certSha256, requests)`. The notifier launches on the container's
application scope (not the service's scope, which `onDestroy` cancels), returns at once while notifications are off
(§7.1, M3) and otherwise, per rpId, reads the rows as `LIST` would
(not in the trash, key present, the option's `allowCredentialIds`). If at least one row exists, KeltKey holds a passkey
this request could use, and the notifier runs the rate limit and posts (§7). The `allowCredentialIds` filter is part
of "holds a passkey": a notification for a site where none of the requested credentials exists would lead to a *Check*
that still offers nothing.

**Why after the answer.** The response for an unnamed native caller is an empty entry list, byte for byte the response
for a site with no passkey, whether reached through the sheet or through `prepareGetCredential` +
`hasCredentialResults`. Reading the rows, the Keystore lookups, the label lookup, the store writes and the posting all
happen after the answer, so the answer's timing does not depend on whether a passkey exists either. The only signal is
the notification, which goes to the user, not to the app.

**Entries.** Each listed entry is built with `PublicKeyCredentialEntry.Builder(…).setDisplayName(…)
.setLastUsedTime(…).setIcon(…)` and **neither** `setIsAutoSelectAllowed(true)` **nor** `setBiometricPromptData(…)`
(M9). The service's KDoc and a code comment at the builder state the invariant and that the use-time check in the
selection activity depends on it.

The create query (`onBeginCreateCredentialRequest`) is unchanged: an app can only be checked after the passkey is
confirmed (§5).

## 5. Selection flows (M4, M9, T5, T6)

Both activities start only after the user taps a KeltKey entry; with M9 there is no path that signs without them.

### 5.1 Order and the waiting state

For a native caller (`client.certSha256 != null`) the order is **operation → prompt → download → check → sign**.
It is the only order that gives one prompt with the download after it for per-use keys, because the prompt
authorises a `Signature` created before it (`initSign`), and the Keystore keeps that authorisation without a time
limit until `sign()`.

Both activities first call `callerVerifier.verify(...)` (no network, T4), set `native = client.certSha256 != null`
and choose the title of §5.3. *Cancel* in the waiting state and the back press both call the activity's private
`cancelRequest()`, which is today's back path moved into one function: `job?.cancel()`, then
`finishWith(…CancellationException())`.

**Sign-in (`GetPasskeyActivity`).** Each round opens a new operation, so a prune re-prompt needs nothing else. The
`Linked` outcome is kept in `linked`, so a second round downloads nothing:

```kotlin
var linked = !native            // a browser needs no app check
var reprompted = false          // prune re-prompt used (T6)
var json: String
while (true) {
    val prepared = authenticator.prepareAssertion(row, client)        // a new operation each round
    val authed = BiometricAuth.authenticate(
        this, BiometricPrompt.CryptoObject(prepared.signature),
        title = title, subtitle = row.displayUser(getString(R.string.unnamed_account)),
    )
    if (!linked) {
        status = ProviderStatus.Downloading(client.rpId, onCancel = ::cancelRequest)
        when (val o = container.appCheck.refresh(client.rpId, client.packageName, client.certSha256!!)) {
            AppCheckOutcome.Linked -> Unit
            AppCheckOutcome.NotLinked -> throw appNotLinked(client.packageName, client.rpId)
            is AppCheckOutcome.Unavailable -> throw o.error
        }
        status = ProviderStatus.Working
        linked = true
    }
    currentCoroutineContext().ensureActive()
    try {
        json = authenticator.completeAssertion(prepared, authed)
        break
    } catch (e: AuthenticatorException) {
        if (e.reason != Reason.OperationExpired) throw e
        if (reprompted) throw AuthenticatorException(Reason.Internal, "operation pruned twice", e)
        Log.w(TAG, "GetPasskeyActivity: operation pruned; prompting again")
        reprompted = true
    }
}
```

On sign-in nothing needs undoing after a failure: an operation that is never signed is dropped, and the sign-count gap
of a second `prepareAssertion` is harmless (existing comment in `prepareAssertion`).

**Create (`CreatePasskeyActivity`).** One loop owns every round. Two retries exist, each at most once per flow and in
either order: the prune re-prompt (T6) on the same key, and the StrongBox fallback round (strongbox-self-test T8) on a
new TEE key. A flow thus shows at most three prompts. Every other outcome deletes the generated key, except a cancellation that
arrives after `completeRegistration` has committed the row:

```kotlin
var prepared = authenticator.prepareRegistration(options, client, checkExclusion = !native)
var linked = !native            // a browser needs no app check
var teeRound = false            // StrongBox fallback used (strongbox-self-test T8)
var reprompted = false          // prune re-prompt used (T6)
var strongBoxLine = false       // prompt_strongbox_failed shown in this round
var completing = false          // completeRegistration started: its finally owns the key
var json: String
while (true) {
    val authed = try {
        BiometricAuth.authenticate(
            this, BiometricPrompt.CryptoObject(prepared.signature),
            title = title,
            subtitle = displayUser(options.userName, options.userDisplayName, getString(R.string.unnamed_account)),
            description = if (strongBoxLine) getString(R.string.prompt_strongbox_failed) else null,
        )
    } catch (t: Throwable) { authenticator.abortRegistration(prepared); throw t }
    try {
        if (!linked) {
            status = ProviderStatus.Downloading(client.rpId, onCancel = ::cancelRequest)
            when (val o = container.appCheck.refresh(client.rpId, client.packageName, client.certSha256!!)) {
                AppCheckOutcome.Linked -> Unit
                AppCheckOutcome.NotLinked -> throw appNotLinked(client.packageName, client.rpId)
                is AppCheckOutcome.Unavailable -> throw o.error
            }
            status = ProviderStatus.Working
            authenticator.checkExclusion(options, client)                 // throws CredentialExcluded
            linked = true
        }
        currentCoroutineContext().ensureActive()
        completing = true
        json = authenticator.completeRegistration(prepared, authed)
        break
    } catch (e: AuthenticatorException) {
        completing = false
        if (e.reason == Reason.OperationExpired && !reprompted) {          // completeRegistration kept the key
            Log.w(TAG, "CreatePasskeyActivity: operation pruned; prompting again")
            reprompted = true; strongBoxLine = false
            prepared = authenticator.reopenRegistration(prepared)            // deletes the key itself on failure
            continue
        }
        if (e.reason == Reason.StrongBoxFallback && !teeRound) {            // completeRegistration deleted the key
            teeRound = true; strongBoxLine = true
            prepared = authenticator.prepareRegistration(options, client, forceTee = true, checkExclusion = false)
            continue
        }
        authenticator.abortRegistration(prepared)                            // also after a second prune
        throw if (e.reason == Reason.OperationExpired)
            AuthenticatorException(Reason.Internal, "operation pruned twice", e) else e
    } catch (t: Throwable) {                                                 // Cancel, back, unexpected
        // From completeRegistration on, its finally owns the key: it deletes it unless the row committed.
        if (!completing) authenticator.abortRegistration(prepared)
        throw t
    }
}
```

An exception thrown inside the `AuthenticatorException` handler (by `reopenRegistration` or the TEE round's
`prepareRegistration`) does not reach the `Throwable` handler of the same `try`; neither leaves a key behind, because
`reopenRegistration` deletes the key on failure and the StrongBox key was already deleted by `completeRegistration`.
`completing` keeps the `Throwable` handler away from a key that `completeRegistration` owns. Once its transaction has
committed the row (and `insertReplacing` has removed the account's older rows), a cancellation that arrives before
`withContext` returns still throws `CancellationException`; the stored passkey keeps its key, as today (the
account's replaced passkey is already gone: known limitation, §11.4), where
`completeRegistration` also runs outside any abort handler. Before the commit, `completeRegistration`'s `finally`
deletes the key. It sits outside its `withContext`, so it also runs when a cancellation arrives before the IO block
starts (§5.2). The `AuthenticatorException` handler resets `completing`, because a prune (key kept by `keepKey`)
or a StrongBox fallback (key already deleted) hands the key back to the loop.
`abortRegistration` deletes in `NonCancellable`, so *Cancel* and back press before `completeRegistration` delete the
key too, and it may run for a key `completeRegistration` already deleted, which `HardwareKeyStore.delete` ignores. It logs
`Authenticator: key of an unfinished registration deleted` at INFO, so a device check can see the deletion.

For a native caller, the exclusion check thus runs only after the site's list names the app. An app the site does not
name gets the "not linked" refusal and never learns whether one of its `excludeCredentials` ids exists in KeltKey.
WebAuthn also asks the authenticator to collect the user's gesture before it answers `InvalidStateError` for an
excluded credential, so the extra prompt matches the standard. The TEE round and the re-prompt neither download nor
repeat the exclusion check, because `linked` is already true.

**The waiting state.** In `ProviderStatusScreen.kt`:

```kotlin
data class Downloading(val site: String, val onCancel: () -> Unit) : ProviderStatus
```

`ProviderStatusScreen` renders it as a spinner, the line `app_check_downloading` (`%1$s` = `site`, a polite live
region so TalkBack reads it) and a `TextButton(onClick = onCancel)` labelled `cancel`, the layout of the removed
`AskAppCheck`. There is **no overall deadline**; only the clients' 5 s connect and read timeouts (okhttp M3) end a
stalled connection, and a server that keeps sending bytes is ended only by the user's *Cancel* or back press (M4). The
job's cancellation stops the download (T3) and prevents the sign (`ensureActive` and the cancellable `withContext` of
`complete…`); `done` prevents a second result. The activity's existing rules for a recreation
(`savedInstanceState != null` → cancellation) are unchanged; the activity's destruction cancels `lifecycleScope`,
which takes the same path as *Cancel*.

**Failures after the prompt.** `NotLinked` → `CallerNotVerified` with `Refusal.AppNotLinked` → `error_app_not_linked`.
`Unavailable` → `AssetLinksUnavailable` with `Refusal.AppListUnavailable` → `error_asset_links_unavailable`; the user
retries later. Both texts and their exception mappings are unchanged (network-on-request M13).

### 5.2 Pruned operation (`ERROR_KEY_OPERATION_EXPIRED`)

keystore2 prunes an operation only when KeyMint's `begin()` returns `TOO_MANY_OPERATIONS` for another caller on the
same backend; the victim is chosen by a malus of its owner's operation count plus `floor(log6(idle seconds + 1))`, so
KeltKey's single operation becomes eligible after 5 s idle (AOSP `system/security/keystore2/src/security_level.rs`,
`OperationDb::prune` in `operation.rs`). The next `update()` or `sign()` fails with a `SignatureException` whose cause
is an `android.security.KeyStoreException` with `numericErrorCode == KeyStoreException.ERROR_KEY_OPERATION_EXPIRED`
(`isTransientFailure() == true`). StrongBox has far fewer operation slots than the TEE (the AOSP reference KeyMint has
4 against 16), so it is the more exposed backend. Only a new operation and a new prompt recover.

**Detection (T6).** The pure `expiredInChain(e: Throwable, expected: Int, codeOf: (Throwable) -> Int?): Boolean` in
`StrongBoxStates.kt` walks `e` and its first five causes, like `transientInChain`, and is true when `codeOf` returns
`expected` for one of them. `HardwareKeyStore.isOperationExpired(e)` calls it with the framework constant:
`expiredInChain(e, KeyStoreException.ERROR_KEY_OPERATION_EXPIRED) { (it as? KeyStoreException)?.numericErrorCode }`
(`android.security.KeyStoreException`). `StrongBoxStatesTest` passes 15, the constant's value, with a comment naming
it. Only this code counts: another transient failure of a new StrongBox key keeps the existing TEE fallback of
strongbox-self-test T8.

- `completeAssertion`: in its sign `catch`, `isOperationExpired(e)` → `AuthenticatorException(OperationExpired,
  "operation pruned", e)`; otherwise `Internal` as today.
- `completeRegistration`: in its sign `catch`, before `useTimeFailure`: `isOperationExpired(e)` → set
  `keepKey = true` and throw `OperationExpired`. No StrongBox outcome is recorded. The key-ownership `finally` moves
  out of the `withContext(Dispatchers.IO)` block. Today `var ok` and its `try`/`finally` sit inside that block, and a
  block whose job is cancelled before the IO thread starts it never runs, so the `finally` would not run and the key
  would stay in the Keystore with no row pointing to it. The function becomes:

  ```kotlin
  suspend fun completeRegistration(prepared: PreparedRegistration, authedSignature: Signature): String {
      val key = prepared.key
      var ok = false        // set inside NonCancellable right after insertReplacing commits (unchanged)
      var keepKey = false   // set by the OperationExpired branch (T6)
      try {
          return withContext(Dispatchers.IO) {
              … // today's body without its own ok/try/finally; the prune branch sets keepKey = true
          }
      } finally {
          // Runs also when the job was cancelled before the IO block started.
          if (!ok && !keepKey) deleteKey(key.alias)
      }
  }
  ```

  `deleteKey` already runs in `NonCancellable + Dispatchers.IO`, so it completes inside this `finally` during a
  cancellation.
- `suspend fun reopenRegistration(prepared: PreparedRegistration): PreparedRegistration` calls
  `keyStore.initSignature(prepared.key.alias)` on `Dispatchers.IO` and returns a copy with the new `signature`; alias,
  credential id, authData, x5c and decision stay. On failure it deletes the key and throws `KeyGenerationFailed`.

**Re-prompt (at most once per flow).** The loops of §5.1 own it: the same title, **without**
`prompt_strongbox_failed`, a new operation (sign-in: `prepareAssertion`; create: `reopenRegistration` on the same
key), no second download and no second exclusion check. A second `OperationExpired` in the same flow becomes
`AuthenticatorException(Reason.Internal, "operation pruned twice", e)`; on create the key is deleted first. So
`ProviderErrors` normally never sees `OperationExpired`. As a safety net it lists `OperationExpired` with `Internal`
in `toCreateException` (`CreateCredentialUnknownException`), `toGetException` (`GetCredentialUnknownException`) and
`reasonText` (`error_internal`), and `log` logs it at WARN.

This holds in every flow, browser flows included, because the detection sits in `Authenticator`; there the
operation's idle time is only the prompt.

### 5.3 Titles (M4, M5)

| Flow | Native caller | Browser / privileged |
|---|---|---|
| sign-in | `prompt_get_app_title` "Sign in and download current app list for %1$s" | `prompt_get_title` "Sign in to %1$s" (unchanged) |
| create | `prompt_create_app_title` "Create passkey and download app list for %1$s" | `prompt_create_title` "Create passkey for %1$s" (unchanged) |

`%1$s` is the site (`client.rpId`). The activities choose the native title when `native` is true. The translator note
keeps the site at the end where the grammar allows (§9).

## 6. `CallerVerifier` (T4)

`CallerVerifier(allowlist, publicSuffixes)`: the `assetLinks`, `permissions` and `consent` parameters are gone.
`verify(info, rawRpId, type, challenge, requestClientDataHash)`:

- **Browser:** unchanged. `certSha256` is null.
- **Native:** `checkNativeRpId` (public-suffix-list T6), then `singleSignerSha256(info)`; null throws
  `CallerNotVerified` with `Refusal.SeveralSigners` as today. It returns the `VerifiedClient` with `certSha256` set,
  `isPrivileged = false`, `callerIsWebAuthnClient = false`, and the same `android:apk-key-hash` origin and client data
  as today.

`internal fun singleSignerSha256(info: CallingAppInfo): ByteArray?` returns the SHA-256 of `apkContentsSigners[0]` when
`!hasMultipleSigners()` and there is exactly one signer, else null; `verifyNative` and the service share it.

The invariant "no sign or create for a native app without a passing check against the site's current list" moves to
the activities (§5, §11.3).

## 7. Notifications and the Check dialog (M2, M3, M7, T8, T9, T10, T11)

### 7.1 The notifier (T8)

**Channel.** `KeltKeyApplication.onCreate` calls `AppCheckNotifier.createChannel(context)`: one `NotificationChannel`
(id `app_checks`, name `app_check_notification_channel`, `IMPORTANCE_DEFAULT`). Creating it again updates its name,
nothing else: the user's importance and other channel settings stay, and the name follows a language change at the
next start. So the channel exists in the system settings before the first notification.

**"Notifications on"** is `notificationsOn(nm.areNotificationsEnabled(), nm.getNotificationChannel("app_checks")?.importance)`,
with the pure `fun notificationsOn(appEnabled: Boolean, channelImportance: Int?): Boolean = appEnabled &&
channelImportance != 0` (0 is `IMPORTANCE_NONE`). The poster, the badge, the status row and the step all use it.

**`afterUnnamedQuery(packageName, certSha256, requests)`** runs on the application scope (§4), in this order:

1. If `notificationsOn(…)` is false or `POST_NOTIFICATIONS` is not granted (`ContextCompat.checkSelfPermission`,
   which also keeps lint's `MissingPermission` check satisfied without a suppression), it returns at once: no row is
   read, `decide` and `recordPending` are not called, no state changes and nothing is posted (M3). The permanent red
   dot (§8) shows that this safety net is off. Nothing is logged for this case.
2. Per rpId, it reads the rows as §4 describes; an rpId without a usable row is skipped.
3. For each remaining rpId, `decision = notifications.decide(packageName, rpId, now)`. For `Notify` it calls
   `notifications.recordPending(packageName, rpId, certSha256, now)`, which returns the record with its new token,
   and posts the per-site notification. For `Warn(n)` it posts the warning, then cancels that package's per-site
   notifications (the ids of `sitesOf(packageName)`) and calls `removePendingOf(packageName)`.

The whole function is in one `try`; an exception is logged at WARN (`AppCheck: notification failed`, with the
exception) and nothing more is posted. The notifier never logs the label (network-on-request M14).

**Per-site notification (`Notify`).**

- key `‹packageName›|‹rpId›`, notification id `key.hashCode()`;
- `NotificationCompat.Builder(context, "app_checks")`, small icon `R.drawable.ic_launcher_monochrome`,
  `setContentTitle(getString(R.string.product_name))`, `setContentText(text)`,
  `setStyle(NotificationCompat.BigTextStyle().bigText(text))` with `text = app_check_notification`
  (`%1$s` = `appLabel(context, packageName)`, `%2$s` = rpId), `setAutoCancel(true)`, `setOnlyAlertOnce(true)`,
  `setVisibility(VISIBILITY_PRIVATE)` (the proposal of open point 2);
- the intent: `Intent(context, MainActivity::class.java).setAction(ACTION_APP_CHECK)
  .putExtra(EXTRA_CHECK_TOKEN, check.token).setIdentifier("check:${check.key}")`, wrapped as
  `PendingIntent.getActivity(context, requestCode = id, intent, FLAG_IMMUTABLE or FLAG_UPDATE_CURRENT)`. It is the
  content intent and the action *Check* (`app_check_notification_action`). The identifier keeps the intents of
  different keys distinct even if their ids collide.

A repeat for the same key replaces the notification and its pending check (with a new token, so the old intent finds
nothing). `ACTION_APP_CHECK = "app.keltkey.action.APP_CHECK"`, `EXTRA_CHECK_TOKEN = "app.keltkey.extra.CHECK_TOKEN"`.

**Warning (`Warn(n)`).** Id `("warn:" + packageName).hashCode()`, the same builder with
`text = app_check_probe_warning` (`%1$s` = label, `%2$d` = n), no action, and as content intent
`PendingIntent.getActivity(context, id, Intent(context, MainActivity::class.java), FLAG_IMMUTABLE or
FLAG_UPDATE_CURRENT)`, which opens KeltKey's main screen.

### 7.2 The rate limit and the pending checks (T9)

`verification/AppCheckNotifications.kt` (pure, no Android dependency):

```kotlin
/** A check the notifier posted. certSha256 is 64 lowercase hex; token is 16 random bytes, base64url without padding. */
data class PendingCheck(
    val token: String, val packageName: String, val rpId: String, val certSha256: String, val postedAt: Long,
) { val key: String get() = "$packageName|$rpId" }

/** What one package asked for: the rpIds (at most MAX_SITES), the time of its last notification, whether it was warned. */
data class AppAsks(val sites: Set<String>, val last: Long?, val warned: Boolean)

interface NotificationStateStorage {
    fun packages(): Set<String>                              // packages with stored AppAsks
    fun readAsks(packageName: String): AppAsks?              // null: none or unreadable
    fun writeAsks(packageName: String, asks: AppAsks): Boolean
    fun removeAsks(packageName: String): Boolean
    fun readPending(): List<PendingCheck>                    // unreadable elements skipped
    fun writePending(checks: List<PendingCheck>): Boolean
}

sealed interface NotifyDecision {
    data object Silent : NotifyDecision
    data object Notify : NotifyDecision
    data class Warn(val sites: Int) : NotifyDecision
}

class AppCheckNotifications(
    private val storage: NotificationStateStorage,
    private val newToken: () -> String = ::randomToken,     // SecureRandom, 16 bytes, base64url
) {
    private val lock = Any()                                 // every public method runs under synchronized(lock)
    fun decide(packageName: String, rpId: String, now: Long): NotifyDecision
    fun recordPending(packageName: String, rpId: String, certSha256: ByteArray, now: Long): PendingCheck
    fun pendingByToken(token: String): PendingCheck?
    fun removePending(key: String)
    fun removePendingOf(packageName: String)
    fun sitesOf(packageName: String): Set<String>
}
```

**Concurrency.** Every public method is one read-modify-write under `synchronized(lock)`: parallel
`afterUnnamedQuery` launches (a probing app sends many queries at once) and the Check dialog's view model call it, and
without the lock they could lose rpIds or post two `Notify` inside one window. `AppCheckPermissions`, which this
replaces, used the same pattern. The container creates one instance.

**`decide`:**

```
asks = readAsks(packageName) ?: AppAsks(emptySet(), null, false)
add rpId to asks.sites unless it already holds MAX_SITES = 64 rpIds; count = sites.size
if count >= WARN_SITES && !warned        -> warned = true; last = now; Warn(count)     // at once, ignores the window
else if last != null && now in last until last + WINDOW -> Silent
else                                     -> last = now; if (warned) Warn(count) else Notify
writeAsks(packageName, asks)
if packages().size > MAX_PACKAGES = 256  -> removeAsks(the other package with the oldest last; null counts as oldest)
```

An app that asks for five sites in one minute thus gets one `Notify` and, at the fifth site, the warning. After its
warning an app gets at most one warning per window and no further per-site notifications. A clock set back (`now <
last`) counts as outside the window. **Proposed defaults, open (§14):** `WINDOW = 24 h`, `WARN_SITES = 5`. Dropping
the package with the oldest notification beyond 256 keeps the file small (at most about 256 × 64 rpIds); a dropped
package that asks again starts with a fresh count, which only delays its warning. The site set has no expiry; only
the 256-package cap drops it. The warning thus counts every site with a passkey that an app has asked for over its
whole time on the phone, so a normal app that asks for five such sites over many months is warned too; whether the
count should expire is part of open point 1.

**Pending checks.** `recordPending` replaces a record with the same `key`, adds the new one with `newToken()` and,
beyond `MAX_PENDING = 32`, drops the oldest by `postedAt`. `pendingByToken` compares the given token with every
record's token in constant time (`MessageDigest.isEqual` over the UTF-8 bytes) and returns the match or null.
`removePending(key)`, `removePendingOf(packageName)` and `sitesOf(packageName)` (for the ids to cancel) work on the
same data.

**Storage.** `verification/NotificationStateStorage.kt` holds `SharedPreferencesNotificationStateStorage` over the
file `app_check_notifications`, writing with `commit()`:

| Key | Type | Value |
|---|---|---|
| `asks:‹package›` | string set | the rpIds the package asked for |
| `last:‹package›` | long | time of its last notification (epoch ms); absent while none |
| `warned:‹package›` | boolean | whether it was warned |
| `pending` | string set | one element per pending check: `‹token›\|‹package›\|‹rpId›\|‹64 hex›\|‹postedAt›` |

`packages()` is the set of `asks:` keys without the prefix. `removeAsks` removes the three keys of a package in one
`commit()`. None of the fields can contain `|` (token: base64url; package: `[A-Za-z0-9_.]`; rpId: an
`RpIdValidator`-checked host; hex; digits). A failed `commit()` is logged at WARN and the decision stands; an
unreadable value (`ClassCastException`) or a malformed `pending` element is logged at WARN and treated as absent. Not
backed up (`allowBackup="false"`).

### 7.3 The Check dialog (T10)

**Routing.** `MainActivity.handleIncoming` gets a branch for `ACTION_APP_CHECK`. Its existing first line drops a
relaunch from history. The branch does not use `mayReceive` (the check does not depend on TOTP
codes): if `gateScreen(gates) != null` it logs `AppCheck: Check dropped (‹gate›)` at INFO and does nothing.
Otherwise it reads `EXTRA_CHECK_TOKEN` and calls `appCheckVm.open(token)`. `open` looks the token up with
`notifications.pendingByToken(token)`; a missing extra or no matching record logs
`AppCheck: no pending check for the intent` at INFO and opens nothing. The token exists only in KeltKey's own
`PendingIntent` and in its private storage, so an `ACTION_APP_CHECK` intent from another app, including the app the
check names, finds nothing. With a record, the view model cancels the notification
(`NotificationManagerCompat.cancel(record.key.hashCode())`, which also covers a tap on the action) and shows the
dialog. A `LaunchedEffect` on the dialog's presence sets `requested = MAIN`; the dialog is drawn in the `MAIN`
branch, over the current tab.

**State.** `AppCheckViewModel` holds `state: StateFlow<AppCheckDialogModel?>` and survives a rotation.
`AppCheckDialogModel` (pure) has the states `Explain(app, rpId)`, `Working`, `Ok`, `Refused`, `Unavailable` and
`fun next(event)` for `Download`, `Outcome(AppCheckOutcome)` and `Close`. *Download* starts
`appCheck.refresh(rpId, packageName, certSha256)` in `viewModelScope` with the record's certificate (its hex decoded to
32 bytes). The certificate
therefore comes from the `CallingAppInfo` that the system gave the query phase; KeltKey does not read the app's
signature through `PackageManager`, which package visibility would hide for apps without a launcher activity.

**Texts.**

- `Explain`: title `app_check_dialog_title` (`%1$s` = label), body `app_check_dialog_body` (`%1$s` = label,
  `%2$s` = rpId, `%3$s` = `product_name`), buttons *Download* (`download`) and *Cancel* (`cancel`).
- `Working`: a spinner; back or an outside tap cancels the download job and closes the dialog.
- `Ok`: `app_check_result_ok` (`%1$s` = label) and `ok`.
- `Refused`: `app_check_result_refused` (`%1$s` = rpId, `%2$s` = label, `%3$s` = `product_name`) and `ok`.
- `Unavailable`: `error_asset_links_unavailable` (`%1$s` = rpId) and `ok`.

The label is `appLabel(context, packageName)`, resolved when the dialog opens. Closing the dialog in any state
removes the pending check (`removePending(record.key)`), so its token opens nothing any more. A swiped-away notification leaves nothing the user can see: no in-app list, no snackbar
(M3); its pending check stays invisible until it is replaced or dropped by the cap. A successful *Download* replaces
the cache for the rpId, so the next query lists the passkey; the result text asks the user to try again in the app.

### 7.4 The onboarding step (T11)

In `InfoRules.kt`:

```kotlin
enum class AppScreen { TEE_GATE, SCREEN_LOCK, NO_CREDENTIAL_MANAGER, WELCOME, SETUP, NOTIFICATIONS, INFO, MAIN }

fun isGate(screen: AppScreen): Boolean = screen !in setOf(AppScreen.INFO, AppScreen.MAIN, AppScreen.NOTIFICATIONS)
fun notificationsStepPending(prompted: Boolean, notificationsOn: Boolean): Boolean = !prompted && !notificationsOn
fun afterGates(stepPending: Boolean): AppScreen = if (stepPending) AppScreen.NOTIFICATIONS else AppScreen.MAIN
fun startScreen(g: Gates, stepPending: Boolean): AppScreen = gateScreen(g) ?: afterGates(stepPending)
fun shownScreen(requested: AppScreen, g: Gates, stepPending: Boolean): AppScreen = gateScreen(g) ?: when {
    requested == AppScreen.NOTIFICATIONS -> afterGates(stepPending)
    isGate(requested) -> AppScreen.MAIN
    else -> requested
}
```

`gateScreen` is unchanged and never returns `NOTIFICATIONS`. In `MainActivity`, the gate effect sets
`requested = afterGates(stepPending)` (instead of `MAIN`) while a gate screen is shown. So the step follows the last
gate on a fresh start, after Welcome *Continue* and after setup finishes, in the same session; with no gate, a fresh
start opens it through `startScreen`. `stepPending` is read from `settings.notificationsPrompted` and the
notification state, which `MainActivity` reads in `onCreate` and `onResume`.

`NotificationsStepScreen` shows the header, the heading `notifications_step_heading`, the line
`notifications_step_text` (`%1$s` = `product_name`), and the buttons *Allow* (`allow`) and *Not now* (`not_now`).
*Allow* sets `notificationsPrompted = true` and `notificationsRequested = true` and launches the `ActivityResultContracts.RequestPermission` for
`POST_NOTIFICATIONS`; when the result arrives (granted or not) the app re-reads the notification state and shows the
start view. *Not now* and system back (the screen's own `BackHandler`) set the flag and show the start view. Once the
flag is set the step never returns; the Settings red dot is the lasting reminder. A share or link received while the
step is pending shows the Codes screens as today (`requested = MAIN`) and leaves the step for the next fresh start.

## 8. Settings and the badge (M7, M8, T11)

**Sections (M8).** `SettingsScreen` loses the *App checks* section and its `appChecksExplained`, `appChecksAllowed`
and `onResetAppChecks` wiring. The tab has six sections: *Passkey provider*, *Attestation*, *Site icons*,
*TOTP codes*, *Start view*, *Hardware capabilities*.

**Passkey provider (M7).** The section keeps its header and explanation frame (setup-settings-info-tabs M16); its
content becomes, on the Settings tab only (the setup step keeps its layout and shows only the provider status row
with its changed lines):

```kotlin
// always visible, below the header (controls)
ProviderStatusRow(providerState)                                   // 1. the changed lines of §9.1
val providerButton = providerState != ProviderState.Enabled         //    Disabled, Unknown (NoCredentialManager never here)
if (providerButton) OpenPasskeySettings(settingsFallbackShown, onOpenSettings)   // 2.
if (providerButton) Spacer(Modifier.height(12.dp))                  // 3. on top of the column's 12 dp spacing
NotificationStatusRow(notificationsOn)                              // 4. always
if (!notificationsOn) Button(onClick = onTurnOnNotifications) { Text(stringResource(R.string.settings_notifications_enable)) } // 5.

// only when expanded (explanation)
Text(stringResource(R.string.settings_provider_intro, productName))
ProviderSetupSteps()
ProviderServiceLimitHint()
Text(stringResource(R.string.settings_notifications_explanation, productName))   // 1. ends the explanation text
if (!providerButton) OpenPasskeySettings(settingsFallbackShown, onOpenSettings) // 2. while turned on
if (notificationsOn) OutlinedButton(onClick = onOpenNotificationSettings) {      // 3. while notifications are on
    Text(stringResource(R.string.settings_open_notification_settings))
}
```

The spacer separates the provider block from the notification block while the provider button stands between them;
without it the two status rows follow each other at the column's normal spacing. `NotificationStatusRow(on)` is a
private composable in `SettingsScreen.kt` with the shape of `ProviderStatusRow` (top-aligned `Row`, decorative icon,
12 dp gap, the line with `weight(1f)`): on → `Icons.Filled.CheckCircle` in `colorScheme.primary` and
`settings_notifications_on`; off → `Icons.Filled.Warning` in `colorScheme.error` and `settings_notifications_off`
(`%1$s` = `product_name`). *Turn on notifications* is a filled `Button`, as *Open passkey settings* is below the
provider row; *Open notification settings* in the explanation is an `OutlinedButton`, so the explanation's two
buttons differ in weight when both show.

**Turn on notifications.** One button for both cases. `MainActivity` decides with the pure

```kotlin
enum class NotificationsAction { REQUEST, OPEN_SETTINGS }
fun notificationsAction(granted: Boolean, requested: Boolean, showRationale: Boolean): NotificationsAction =
    if (!granted && (!requested || showRationale)) NotificationsAction.REQUEST else NotificationsAction.OPEN_SETTINGS
```

in `InfoRules.kt`, with `granted` = `checkSelfPermission(POST_NOTIFICATIONS)`, `requested` =
`settings.notificationsRequested` and `showRationale` = `shouldShowRequestPermissionRationale(POST_NOTIFICATIONS)`,
the pattern of `cameraPermission`. `REQUEST` sets `notificationsRequested = true` and launches the same
`RequestPermission` launcher as the step; its result re-reads the notification state. `OPEN_SETTINGS` covers a
permission Android no longer asks for (denied twice, or "don't ask again") and a granted permission with the app's
notifications or the `app_checks` channel turned off; it opens Android's notification settings for KeltKey. A
dismissed dialog without an answer can leave `showRationale` false after the first request, so the next tap opens the
settings, which also work.

**Opening Android's notification settings** (*Turn on notifications* with `OPEN_SETTINGS`, and *Open notification
settings*): `Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)`;
on `ActivityNotFoundException` the fallback `Settings.ACTION_APPLICATION_DETAILS_SETTINGS` for `package:‹packageName›`,
as `openCameraSettings` does; a failure of both is logged at WARN and nothing opens. The screen also shows the
`app_checks` channel.

`SettingsScreen` gets `notificationsOn: Boolean`, `onTurnOnNotifications` and `onOpenNotificationSettings`.

**The badge (M7).** `showSettingsBadge(provider, setupDone, notificationsOn) = showOffBadge(provider, setupDone) ||
!notificationsOn`. Its TalkBack label is `nav_settings_off` while `showOffBadge` is true, else
`nav_settings_notifications_off`. `showOffCard` keeps using `showOffBadge` only (the card is about the provider).
`MainActivity` reads the notification state in `onCreate`, `onResume` (a return from the system settings) and after
the permission result.

## 9. Strings and the privacy policy (M10)

### 9.1 New and changed UI keys

A new group at the end of `values/strings.xml` and every catalog folder,
`<!-- App checks on use (app-check-on-use §9) -->`, after the *TEE gate* group, in this order (19 `<string>`,
1 `<plurals>`). The app's label is
quoted in every key that names it, as `error_app_not_linked` and the removed `app_check_body` do; the site and
`product_name` are not quoted. The *English* column is the exact `values/` text, with Android escaping.

| Key | English (`values/`) | Translator note |
|---|---|---|
| `prompt_get_app_title` | `Sign in and download current app list for %1$s` | Biometric prompt title when a native app signs in with a passkey; `%1$s` = the site (rpId, e.g. `example.com`), unquoted. Keep the site at the end where the grammar allows. "App list" = the apps the site names as its own (same term as `error_asset_links_unavailable`). |
| `prompt_create_app_title` | `Create passkey and download app list for %1$s` | Biometric prompt title when a native app creates a passkey; `%1$s` = the site, unquoted. Keep the site at the end where the grammar allows. Same "app list" term. |
| `app_check_downloading` | `Downloading the app list of %1$s…` | The waiting line after the biometric prompt while KeltKey downloads; `%1$s` = the site. A *Cancel* button is below it. Ends with an ellipsis character. |
| `app_check_notification_channel` | `Passkey requests from apps` | Android notification-channel name, shown in the system notification settings of KeltKey. A short noun phrase, no final period. |
| `app_check_notification` | `\"%1$s\" wants to use your passkey for %2$s.` | Notification text when an app the site's stored list does not name asks for a passkey the user has; `%1$s` = the app's name (may be a package name), quoted in the folder's quotation marks; `%2$s` = the site. One sentence. |
| `app_check_notification_action` | `Check` | The notification's only action; opens the Check dialog. Button verb form. German (`values-de-rDE`): „Prüfen“, which the binding policy text quotes. |
| `app_check_dialog_title` | `\"%1$s\" wants to use your passkey` | Title of the Check dialog; `%1$s` = the app's name, quoted. No final period. |
| `app_check_dialog_body` | `To let \"%1$s\" use your passkey for %2$s, %3$s downloads the app list of %2$s and checks that it names \"%1$s\". %3$s keeps the list on your phone and downloads it again each time an app uses a passkey for %2$s. The list is the file https://%2$s/.well-known/assetlinks.json.` | The explanation of what an app check downloads, above *Download* and *Cancel*; `%1$s` = the app's name (quoted), `%2$s` = the site, `%3$s` = `product_name`. Keep the URL unchanged. |
| `app_check_result_ok` | `\"%1$s\" can now use your passkey. Please try again.` | Result after a successful *Check*; `%1$s` = the app's name, quoted. "Try again" means: in that app. |
| `app_check_result_refused` | `%1$s does not name \"%2$s\" as its app. %3$s will not give it the passkey.` | Result when the site's list does not name the app; `%1$s` = the site, `%2$s` = the app's name (quoted), `%3$s` = `product_name`. "It" is the app. |
| `notifications_step_heading` | `Notifications` | Heading of the start-screen step that asks for notification permission. |
| `notifications_step_text` | `Allow notifications so %1$s can tell you when an app wants a passkey.` | The step's one line, above *Allow* and *Not now*; `%1$s` = `product_name`. |
| `not_now` | `Not now` | The step's second button; continues without asking Android for notification permission. Button verb form. |
| `settings_notifications_on` | `Notifications turned on.` | The notification status line in Settings › *Passkey provider*, after a check-circle icon, while KeltKey may show notifications. Counterpart of `status_enabled` ("Passkeys turned on."): what is turned on first, then the state, worded as there. A full sentence with a final full stop, no placeholder. |
| `settings_notifications_off` | `Notifications turned off. %1$s cannot tell you when an app wants a passkey.` | The notification status line, after a warning icon, while notifications (or KeltKey's channel *Passkey requests from apps*) are off; *Turn on notifications* follows below it. Sentence 1 states the state, worded as `status_disabled` ("Passkeys turned off."); sentence 2 says what the user misses. `%1$s` = `product_name`. |
| `settings_notifications_enable` | `Turn on notifications` | Filled button below the off line. Shows Android's notification-permission dialog while Android still allows it, otherwise opens Android's notification settings for KeltKey. Button verb form; "turn on" as in `status_disabled`. |
| `settings_notifications_explanation` | `%1$s needs notifications so it can tell you when an app wants a passkey.` | Last paragraph of the expanded explanation of Settings › *Passkey provider*, after `onboarding_service_limit` and before the buttons; says why KeltKey asks for notifications. `%1$s` = `product_name`. Same wording as `notifications_step_text` where the language allows. |
| `settings_open_notification_settings` | `Open notification settings` | Outlined button at the end of the expanded *Passkey provider* explanation while notifications are on; opens Android's notification settings for KeltKey (for example to change the channel). Imperative verb phrase like `open_passkey_settings`; "settings" = Android's settings screen. |
| `nav_settings_notifications_off` | `Settings, notifications turned off` | TalkBack label of the badged Settings item when only notifications are off; `nav_settings_off` is read when the provider is off. Begins with exactly the text of `nav_settings`, then the language's list comma, then the clause worded as `settings_notifications_off`'s first sentence. |
| `app_check_probe_warning` (plurals) | `one: \"%1$s\" asked for passkeys of %2$d site. It may be probing which accounts you have. If this is unexpected, consider uninstalling it.<br>other: \"%1$s\" asked for passkeys of %2$d sites. It may be probing which accounts you have. If this is unexpected, consider uninstalling it.` | The notification when one app has asked for passkeys of many sites; `%1$s` = the app's name (quoted), `%2$d` = the number of sites (at least the warning threshold). "It" is the app. All CLDR categories per folder; keep `%2$d` in each. |

`allow` ("Allow"), `download` ("Download"), `cancel` ("Cancel"), `ok` ("OK") and `product_name` are reused. Removed
keys: `app_check_title`, `app_check_body`, `app_check_question`, `settings_app_checks_heading`,
`settings_app_checks_explanation`, `settings_app_checks_label`, `settings_app_checks_reset`,
`settings_app_checks_reset_a11y`.

**Changed keys (M7).** The provider status lines keep their keys and their group; their texts now name what is turned
on. They are shown on the setup step and on the Settings tab, so the change applies to both. `%1$s` stays `app_name`
("KeltKey", or "KeltKey Dev" in the developer build), as today.

| Key | English (`values/`) now | Translator note (replaces the current context's first sentence and its wording rules) |
|---|---|---|
| `status_enabled` | `Passkeys turned on.` | Status line saying that KeltKey is turned on as a passkey service. What is turned on first ("Passkeys"), then the state, worded as Android's "turned on" (see `keltkey-aosp-references.md`); a full sentence with a final full stop, no subject beyond "Passkeys", no instruction, no placeholder. Counterpart of `status_disabled`, `status_unknown` and `settings_notifications_on`. |
| `status_disabled` | `Passkeys turned off. Turn on %1$s in Android\'s passkey settings.` | Sentence 1 states the current state, "Passkeys" first, as in `status_enabled`; it must read correctly before the first setup and after KeltKey was turned off again. Sentence 2 unchanged. |
| `status_unknown` | `Passkeys: status unknown. Make sure %1$s is turned on in Android\'s passkey settings.` | "Passkeys" first, then a colon and "status unknown" as its own short sentence, then the instruction (imperative, form of address per `LANGUAGES.md`) as a new sentence. The rest unchanged. |

The final wording of these three lines in each language is settled in the translation review; the English texts above
are the maintainer's.

Net against the current catalog (434 translatable: 418 `<string>`, 16 `<plurals>`): −8 `<string>`, +19 `<string>`,
+1 `<plurals>` → 446 translatable keys (429 `<string>`, 17 `<plurals>`) and 12 non-translatable keys. The three
changed keys do not change the count. `TranslationCatalogTest` confirms the count.

### 9.2 The privacy policy (M10)

`POLICY_SECTIONS` keeps its structure; three texts change. Quoted labels follow app-privacy-policy T15 (the folder's
quotation marks). In `values/` the quotes and apostrophes are escaped as Android requires; the table shows them
unescaped.

| Key | English | German (`values-de-rDE`, binding) |
|---|---|---|
| `app_privacy_network_assetlinks` | When an app (not a browser) wants to create or use a passkey, KeltKey downloads the site's app list after you confirm with your fingerprint, face or screen lock, to check that the app belongs to the site; if the new list does not name the app, KeltKey does not create or use the passkey. KeltKey keeps each site's app list on your phone, replaces it on every download, and uses it to decide which apps it offers a site's passkeys to. When an app that the stored list does not name asks for a passkey you have, KeltKey offers it nothing and can show you a notification; only if you tap "Check" and then "Download" does KeltKey download the site's app list. The list is the file https://&lt;site&gt;/.well-known/assetlinks.json (Digital Asset Links); redirects are not followed. To show you the app's name, KeltKey gets it from Android; it does not store the name. It stores the package name and signing-certificate fingerprint of an app that asked for a passkey you have, as described under "Settings and other app data", and it stores and sends nothing about your other apps. | Wenn eine App (kein Browser) einen Passkey erstellen oder verwenden möchte, lädt KeltKey die App-Liste der Website herunter, nachdem du mit Fingerabdruck, Gesicht oder Displaysperre bestätigt hast, um zu prüfen, ob die App zu der Website gehört; nennt die neue Liste die App nicht, erstellt oder verwendet KeltKey den Passkey nicht. KeltKey bewahrt die App-Liste jeder Website auf deinem Smartphone auf, ersetzt sie bei jedem Download und entscheidet mit ihr, welchen Apps es die Passkeys einer Website anbietet. Fragt eine App, die die gespeicherte Liste nicht nennt, nach einem Passkey, den du hast, bietet KeltKey ihr nichts an und kann dir eine Benachrichtigung zeigen; nur wenn du auf „Prüfen“ und dann auf „Herunterladen“ tippst, lädt KeltKey die App-Liste der Website herunter. Die Liste ist die Datei https://&lt;site&gt;/.well-known/assetlinks.json (Digital Asset Links); Weiterleitungen folgt KeltKey dabei nicht. Um dir den Namen der App zu zeigen, ruft KeltKey ihn von Android ab; den Namen speichert KeltKey nicht. KeltKey speichert den Paketnamen und den Fingerabdruck des Signaturzertifikats einer App, die nach einem Passkey gefragt hat, den du hast, wie unter „Einstellungen und weitere App-Daten“ beschrieben, und speichert oder sendet nichts über deine anderen Apps. |
| `app_privacy_phone_settings` | KeltKey also stores your settings and a few states of its own: the text you confirmed when setting up KeltKey and when, whether it has already asked for camera access and for permission to show notifications, your phone's Android build, whether StrongBox works on your phone, when to clear a copied code from the clipboard, whether it asks for confirmation before downloading a site icon, the app list it last downloaded for each site, which apps asked for passkeys you have, for which sites and when (so it can limit its notifications, let you check such an app and warn you about an app that asks for many sites), and whether passkeys were created since it last pointed out new passkeys without a site icon. | Außerdem speichert KeltKey deine Einstellungen und einige eigene Zustände: welchen Text du bei der Einrichtung von KeltKey bestätigt hast und wann, ob es schon um Zugriff auf die Kamera und um die Erlaubnis für Benachrichtigungen gebeten hat, den Android-Build deines Smartphones, ob StrongBox auf deinem Smartphone funktioniert, wann ein kopierter Code aus der Zwischenablage entfernt werden soll, ob es vor dem Herunterladen eines Website-Symbols um Bestätigung bittet, die zuletzt heruntergeladene App-Liste jeder Website, welche Apps wann und für welche Websites nach Passkeys gefragt haben, die du hast (damit es seine Benachrichtigungen begrenzen, dich eine solche App prüfen lassen und dich vor einer App warnen kann, die nach vielen Websites fragt), und ob Passkeys erstellt wurden, seit es zuletzt auf neue Passkeys ohne Website-Symbol hingewiesen hat. |
| `app_privacy_updated` | Last updated: ‹date of the implementation commit›, in the format of the current text ("November 26, 2026") | Zuletzt aktualisiert: ‹same date›, format „26. November 2026“ |

The quoted labels are the folder's `app_check_notification_action`, `download` and
`app_privacy_phone_settings_heading`. The heading `app_privacy_network_assetlinks_heading` ("Checking an app") and
every other policy text are unchanged. No policy key is added or removed, so `POLICY_SECTIONS`, `POLICY_TEXT_IDS`
and the German-comparison test keep their shape.

### 9.3 Catalog and ownership (M10)

`i18n/TRANSLATION_KEYS.md`:

- a new section *App checks on use* after *TEE gate* (the last section before *Non-translatable keys*, matching the
  position of the `strings.xml` group), with the §9.1 rows; the removed keys' rows deleted;
- in *Provider*, the rows `status_enabled`, `status_disabled` and `status_unknown`: the new English texts and the
  translator notes of §9.1 *Changed keys*; their placement sentences add that on the Settings tab the notification
  status row follows (after *Open passkey settings* while that is shown);
- in *Setup step, Settings tab and Info tabs*, the `settings_provider_heading` context lists the controls and the
  explanation in the order of §8 (with `settings_notifications_on` / `settings_notifications_off`,
  `settings_notifications_enable`, `settings_notifications_explanation` and `settings_open_notification_settings`),
  and the `open_passkey_settings` context's Settings placement says it is followed by the notification status row;
- the three policy rows' English text and context updated: the `app_privacy_network_assetlinks` context describes the
  download after the confirmation, the per-site stored lists, the notification with „Prüfen“/"Check" and the stored
  record of asking apps, and names `app_check_notification_action`, `download` and
  `app_privacy_phone_settings_heading` as the quoted labels; the `app_privacy_phone_settings` context names the new
  stored states;
- the count line: "Currently 446 translatable keys (429 `<string>`, 17 `<plurals>`) and 12 non-translatable keys.";
- **ownership** in the lead-in of *Legal block and app privacy policy*: the first sentence ("The texts of the reviewed
  app privacy policy, copied from keltweb (`texts/values*.json` at commit `cb450d9`). keltweb will generate its page
  `/<url>/app-privacy/` from them, …") becomes "The texts of KeltKey's app privacy policy. KeltKey owns them; keltweb
  reads them from the app's resources and generates its page `/<url>/app-privacy/` from them, so the `<a href>`
  markup stays in the resources; the app does not show links." The sentence "The contexts are copied from keltweb's
  `i18n/WEBSITE_TEXTS.md`;" becomes "The contexts are maintained here; keltweb reads texts and contexts from the
  app;". The *App wording* clause and the rest of the paragraph stay.

The per-folder translations of the new keys, the three changed status lines and the three changed policy texts are
produced on model `claude-opus-5.5` in
the implementation step, following the contexts and each folder's registry row.

## 10. Documentation (M10, T12)

- `AndroidManifest.xml`:
  - add `<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />` with the comment "Used only to
    tell you when an app that the site does not yet name asks for a passkey you have (app-check-on-use M2, M3), and
    to warn you about an app that asks for many sites. Nothing is posted while notifications are off.";
  - the `INTERNET` comment's item (1) becomes "the Digital Asset Links check of a native app: when it creates or uses
    a passkey, after the biometric confirmation, and when you tap Check in KeltKey's notification and then Download
    (app-check-on-use M3, M4)"; item (2) and the rest stay;
  - the `<queries>` comment becomes "Only so that the notification and the Check dialog can name the asking app by its
    label instead of its package name (network-on-request M14, app-check-on-use M3). KeltKey reads only the label of
    the app that asks, and shows it only: never stored or logged."
- `TECHNICAL.md` *Security model*, the Digital Asset Links bullet rewritten: a native app is checked against the
  site's app list **when it uses or creates a passkey**: KeltKey downloads the current list right after the biometric
  confirmation and signs only if it names the app (on create a refusal deletes the generated key, and the exclusion
  check follows the app check). In the query phase KeltKey lists a site's passkeys to a native app only when the
  site's **cached** list names its package and signing certificate; otherwise it returns nothing, answers before it
  looks at the site's passkeys, and only if it holds one posts a notification whose *Check* downloads the list. The
  list is cached per site with no expiry and refreshed on every use and on *Check*; a download failure refuses (retry
  later); the download follows okhttp's proxy and address rule and no redirect. The bullet states the four facts of
  M10: **an app without `CallingAppInfo` cannot use KeltKey** (no entry, no notification); **an app without a passkey
  for the site falls back to its other sign-in** (KeltKey offers nothing); **creating a passkey in an app also checks
  the app**; **`assetlinks.json` comes from the rpId host, which may differ from the app's backend**. It also records
  M9's condition (no auto-select, no single-tap) and that the per-(site, app) permission and the Settings *App checks*
  section are gone.
- `TECHNICAL.md` *Behaviour reference*:
  - *Start and gates*: after the setup step (and on a fresh start with no gate while it is pending), the one-time
    notifications step *Allow notifications so KeltKey can tell you when an app wants a passkey.* with **Allow** and
    **Not now**; *Not now* or back continues without asking, and the step does not return.
  - *Main screens*, the badge bullet: "While KeltKey is turned off as a passkey provider after the setup, **and while
    KeltKey's notifications are off** (no card for that), the *Settings* item of the navigation bar carries a red
    badge"; the card sentences stay about the provider only.
  - *Main screens*, the Settings bullet: six sections (*App checks* and its description removed). *Passkey provider*
    described in the order of §8: the provider status row with *Passkeys turned on.*, *Passkeys turned off. Turn on
    KeltKey in Android's passkey settings.* or *Passkeys: status unknown. Make sure KeltKey is turned on in Android's
    passkey settings.* (the developer build says *KeltKey Dev* in the last two), **Open passkey settings** below it
    while turned off or unknown, then the notification status row *Notifications turned on.* or *Notifications turned
    off. KeltKey cannot tell you when an app wants a passkey.* with **Turn on notifications** while off; the
    explanation adds why KeltKey needs notifications and ends with **Open passkey settings** while turned on and
    **Open notification settings** while notifications are on.
  - the app sign-in text: the use-time check, the waiting state with *Cancel*, and the notification with *Check*.
  - *Screen graphs*, the *Start and gates* `flowchart TD`: the two exits of `setupStep` and the `setup -->|"yes"|`
    edge lead to a new decision `notif` instead of `start`:

    ```
    setup -->|"no"| setupStep["Setup step"]
    setupStep -->|"turned on"| notif
    setupStep -->|"Continue, status unknown"| notif
    setup -->|"yes"| notif{"Notifications step answered or notifications on?"}
    notif -->|"no"| notifStep["Notifications step"]
    notifStep -->|"Allow / Not now / back"| start
    notif -->|"yes"| start{"Start view"}
    ```
- `TECHNICAL.md` *Specs*: the row `` | — | App checks on use | `app-check-on-use` | `` was added with this spec; the
  implementation leaves it.
- `TESTS.md`, notes on earlier checks whose wording this change makes outdated, written by the implementation (`keltkey-specs.md`, *Device tests of
  earlier specs are historical records*). Only the note is appended to each check's line; the check itself stays:
  - 270, 271, 272, 273 and 309: "*(Since app-check-on-use, KeltKey no longer asks before the app check: it downloads
    the site's app list after the biometric confirmation, and the Settings section *App checks* is gone; see checks
    323 and 324.)*"
  - 276: "*(Since app-check-on-use, Settings has six sections; see check 329.)*"
  - 174, 180, 190, 192, 200 and 202: "*(Since app-check-on-use, the status lines read "Passkeys turned on.",
    "Passkeys turned off. Turn on … in Android's passkey settings." and "Passkeys: status unknown. Make sure … is
    turned on in Android's passkey settings.", and on the Settings tab the notification status row follows; see check
    328.)*" (180 keeps its existing note and gets this one after it); for 190 the note continues "…the
    notification status row follows, and the badge also stays while notifications are off; see check 328.)*"
  - 176 and 177: "*(Since app-check-on-use, while notifications are off the one-time notifications step comes first,
    until it is answered; see check 328.)*"
  - 310: "*(Since app-check-on-use, the app check of 309 runs after the fingerprint; see check 323.)*"
- `README.md`: *Using a passkey in an app*: KeltKey checks that the app belongs to the site by downloading the site's
  app list when you sign in or create a passkey; if the app is not listed, KeltKey does not hand over the passkey; an
  app the site does not yet name gets a notification whose *Check* downloads the list. The privacy bullet *App checks*
  reflects the stored per-site lists and the notifications. The *Settings* description drops *App checks* and says
  that *Passkey provider* also shows whether notifications are on. *Setting up*: step 4 becomes "**Return to KeltKey.** If
  notifications are off, KeltKey asks for them once: tap **Allow** so KeltKey can tell you when an app wants a
  passkey (or **Not now**).", and a new step 5 reads "KeltKey then opens on the **Passkeys** tab."; the sentence
  after the steps ("If you later turn KeltKey off …") gets "…, and the badge also shows while KeltKey's notifications
  are off".

## 11. Error handling and validation

### 11.1 Failures

| Operation | Failure | Recoverable? | Caller / user receives | Log |
|---|---|---|---|---|
| query `cachedAllows` | unreadable `app_lists` value | yes | "no list": no entry; the notifier may post | WARN (storage) |
| query, unnamed caller | notifications off or `POST_NOTIFICATIONS` missing | yes | the query's empty answer is already sent; the notifier returns before reading rows or calling `decide` / `recordPending`: no count, no window, no pending check, no notification | none |
| query, unnamed caller | the notifier throws | yes | the query's empty answer is already sent; nothing more is posted | WARN |
| notification state | failed `commit()`, unreadable value or malformed `pending` element | yes | the decision stands (failed write) / the value counts as absent | WARN (storage) |
| `DigitalAssetLinks.appEntries` | `Failed` (IOException, non-200, 3xx, body over the cap, private address, bad URL) | yes | `Unavailable` → sign/create refused with `error_asset_links_unavailable`; the cache unchanged | WARN (`DAL:` line) |
| `DigitalAssetLinks.appEntries` | 200 body that is not a JSON array | no (for this request) | empty entries → the cache entry becomes empty → `NotLinked` | WARN |
| `AppCheck.refresh` | `NotLinked` | no (for this request) | `CallerNotVerified` with `AppNotLinked` → `error_app_not_linked`; on create the key is deleted | WARN (`ProviderErrors.log`) |
| `AppListCache.put` | failed commit | yes | the outcome stands; the next use downloads again | WARN |
| create, native | `CredentialExcluded` after `Linked` | no | `InvalidStateError`, `error_credential_excluded`; the key is deleted | INFO |
| sign / create | `OperationExpired` (first) | yes | a second prompt with a new operation, no new download | WARN |
| sign / create | `OperationExpired` (second) | no | `Internal` → `error_internal` and the unknown exception; on create `abortRegistration` deletes the key before the rethrow (§5.1) | ERROR |
| `reopenRegistration` | `initSignature` fails | no | `KeyGenerationFailed`; the key is deleted | ERROR |
| create | genuine StrongBox self-test failure | yes | the existing TEE round with `prompt_strongbox_failed`, no new download | WARN |
| download | *Cancel* or back | fatal for the request | cancellation exception; the call is cancelled; nothing signed; on create the key is deleted | DEBUG |
| create, after the commit | back or the activity's destruction after `completeRegistration` has committed the row | — | cancellation exception; the new passkey stays stored with its key and the account's older passkey is already removed, so the site gets neither (known limitation, §11.4) | DEBUG |
| Check dialog | `Unavailable` | yes | `error_asset_links_unavailable`; the user can tap *Check* in a later notification or retry from the app | WARN (`DAL:` line) |
| Check intent | gate shown / no `EXTRA_CHECK_TOKEN` / no pending check with that token | — | nothing opens | INFO |
| *Turn on notifications* / *Open notification settings* | no activity for the settings intent nor its fallback | yes | nothing opens; the row stays | WARN |
| notifications step | permission denied | yes | the start view; the red dot stays | INFO |

For a native app the biometric confirmation is the consent, so a cancelled prompt is `UserCancelled` as for any
prompt; the old `AppCheckDeclined` path is gone.

### 11.2 External input

| Input | Rules | On failure |
|---|---|---|
| rpId (request JSON) | `RpIdValidator` and the public-suffix rule (public-suffix-list), unchanged; the `app_lists` key | option skipped (query) / `InvalidRequest` (selection), unchanged |
| package name (`CallingAppInfo`, from the system) | `[A-Za-z0-9_.]{1,255}` for a cache entry | `entry` is null, so `contains` is false and the caller is not listed |
| signing certificates (`CallingAppInfo`) | exactly one signer, SHA-256 of 32 bytes | query: `NOTHING`; selection: `CallerNotVerified` with `SeveralSigners` (unchanged) |
| `assetlinks.json` body | okhttp's app-list rules (no redirect, 256 KiB); a JSON array; android_app targets, valid package names, 64-hex fingerprints | `Unavailable`; a body that is not an array → empty list; invalid elements skipped |
| cached `app_lists` values | string set of `package\|hex` | unreadable → "no list"; a malformed element never matches |
| `ACTION_APP_CHECK` intent (any app can send it to the exported `MainActivity`) | only `EXTRA_CHECK_TOKEN`, a string compared in constant time with the tokens of the notifier's pending checks; rpId, package and certificate come from the record. The token is 128 random bits and exists only in KeltKey's `PendingIntent` and private storage, so no other app can name a pending check | missing extra or no match → nothing opens |
| `POST_NOTIFICATIONS` grant, channel state | read anew in `onCreate`, `onResume`, after the request and before each post | off → nothing posted, red dot and the off row |

### 11.3 Invariants and their owners

- **No sign or create for a native app without a passing check against the site's current list:** the activities
  (§5). They are the only callers of `AppCheck.refresh` in the passkey flows and call `complete…` only after a
  `Linked` outcome of the same flow; `CallerVerifier` no longer checks a native app's list.
- **No query entry for a native caller the cached list does not name:** the service, through `queryListing` (§4).
- **No existence signal to the app:** the service answers an unnamed native caller before it reads that site's rows;
  the notifier, which runs afterwards, only reaches the user (§4, §7.1).
- **The selection activity always runs:** the service sets neither `isAutoSelectAllowed` nor `BiometricPromptData`
  (M9), stated at the builder.
- **No generated key outlives a refused or cancelled create:** `CreatePasskeyActivity`'s loop (§5.1). Its handlers
  call `abortRegistration` for every outcome except the two retries, the prune re-prompt (the key is kept for it) and
  the TEE round (`completeRegistration` already deleted the StrongBox key); a second prune also ends in
  `abortRegistration`. From the call of `completeRegistration` on, the `Throwable` handler leaves the key to it
  (`completing`): its `finally`, which sits outside its `withContext` (§5.2), deletes the key on every failure and
  every cancellation before the commit, also one that arrives before the IO block starts, and `reopenRegistration` deletes
  it when the new operation cannot be opened. The one exception: a cancellation that arrives after
  `completeRegistration` has committed the row keeps the key, because the passkey is stored (as today).
- **A pruned operation never changes the StrongBox state:** `isOperationExpired` is tested before `useTimeFailure`,
  which alone records outcomes (§5.2).
- **The cache reflects the last 200 response:** `AppCheck.refresh` is the only writer of `AppListCache`; it writes
  after every 200 response within the cap, replacing the whole set, and never after a failed download (§3).
- **The Check dialog acts only on data KeltKey recorded:** `AppCheckNotifications` owns it. The pending checks are
  written only by the notifier, and the dialog opens only for an intent whose token matches one of them (§7.2, §7.3).
- **Nothing is counted while notifications are off:** `AppCheckNotifier.afterUnnamedQuery`, which checks the state
  before it calls `decide` (§7.1).
- **The notification state stays consistent under parallel queries:** `AppCheckNotifications`, whose public methods
  run under one lock (§7.2).

### 11.4 Known limitation (unchanged by this spec)

**A replaced passkey is lost when a create is interrupted after the commit.** This concerns sites that do not send
`excludeCredentials` (a site that lists the existing passkey there gets the exclusion refusal and nothing is
replaced). `completeRegistration` stores the new passkey with `insertReplacing`, which in one transaction inserts the
new row and removes the older rows for the same (rpId, userHandle). It then deletes their Keystore keys, before the result is handed to the caller. If the flow is
interrupted between that commit and the result (a back press during the final step, the activity destroyed), the
site never receives the new passkey and the old one is already gone. The new passkey stays stored with its key
(today's rule that the key of a committed row survives a late cancellation is kept). This is today's behaviour, and
this spec does not change it: no trash instead of delete, no deferred removal, no disabled back. The waiting state
with *Cancel* (§5.1) adds one more moment at which the user may press back or *Cancel*, so the window is slightly
easier to reach than before. The maintainer accepted it as pre-existing behaviour; it does not block this spec. A
later, separate change after publication will address it.

## 12. Testing (JVM, JUnit 4, no network, fakes in the test file)

- `verification/AppListCacheTest` (in-memory storage): `put` then `contains` true for the named pair and false for
  another package, certificate or rpId; `put` replaces (a removed app disappears); a second app in the stored set
  matches; no list and an unreadable list (storage returns null) are false; `entry` rejects an invalid package name
  and a hash that is not 32 bytes.
- `verification/AppCheckTest` (fake `AppListSource`, in-memory cache): entries naming the caller → `Linked` and the
  cache holds every entry; entries without the caller → `NotLinked` and the cache is still replaced; a second app in
  that list is then `cachedAllows`; the source throwing `AssetLinksUnavailable` → `Unavailable` with that error and
  the cache unchanged; an empty set → `NotLinked` and an empty cache entry.
- `verification/DigitalAssetLinksEntriesTest`: `entriesOf` collects all (package, fingerprint) pairs from colon-form
  fingerprints in upper and lower case, lower-cases and strips colons, skips a colon-less 64-hex value, colons in
  other places, wrong lengths, non-android_app targets, wrong relations and invalid package names, ignores
  `include`, and throws `JSONException` for a body that is not an array.
- `verification/AssetLinksDownloadTest` (existing, MockWebServer): a call cancelled through `onCall` while the server
  delays the body returns `Failed` with an `IOException` cause.
- `verification/AppCheckNotificationsTest`: `Notify` first, `Silent` within the window, `Notify` after it; the
  warning at the `WARN_SITES`-th distinct site even within the window, once; after it only `Warn` (one per window);
  the site set saturates at 64; a clock set back is outside the window; two packages are independent; pending checks
  are recorded with a fresh token (a repeat for the same key replaces the record and its token), found only by their
  exact token (a wrong, empty or old token gives null), removed per key and per package, and capped at 32 (oldest
  dropped); beyond 256 packages the one with the oldest `last` is removed; 8 threads calling `decide` in parallel for
  distinct rpIds of one package all count (the set holds every rpId and exactly one `Warn` is returned at the
  threshold); `notificationsOn` is false when the app's notifications are off or the channel importance is 0. The
  storage fake is in memory; `SharedPreferencesNotificationStateStorage` is covered by the device checks.
- `provider/QueryListingTest`: every row of `queryListing` (no calling info, origin populated, several signers,
  cached allows, unnamed).
- `ui/appcheck/AppCheckDialogModelTest`: `Explain` → `Working` → `Ok` / `Refused` / `Unavailable` for the three
  outcomes; `Close` from every state.
- `keystore/StrongBoxStatesTest` (existing file): `expiredInChain(e, 15, …)` (15 is
  `KeyStoreException.ERROR_KEY_OPERATION_EXPIRED`) true at depth 0 and 5, false at depth 6, false for other codes and
  for `null`.
- `provider/ProviderErrorsTest`: `AppCheckDeclined` is gone; `OperationExpired` gives `error_internal`;
  `AppNotLinked` and `AppListUnavailable` keep their texts (network-on-request T18).
- `ui/onboarding/InfoRulesTest`: `isGate(NOTIFICATIONS)` is false; `notificationsStepPending` only when not prompted
  and off; `startScreen` gives a gate first, then the step while pending, else `MAIN`; `shownScreen` maps
  `NOTIFICATIONS` to `MAIN` when not pending and to the gate while one applies; `showSettingsBadge` is true while the
  provider is off after setup or notifications are off; `notificationsAction` gives `REQUEST` when not granted and
  never requested or the rationale is shown, else `OPEN_SETTINGS` (also when granted).
- `PrivacyPolicyTest` and `TranslationCatalogTest`: the three changed texts in every folder; the removed keys absent;
  the new keys in every folder; the count.
- `verification/CallerVerifierTest` is unchanged: it covers the pure origin and rpId functions, which this change does
  not touch.

The activities, the service, the notifier, the dialog, Settings and the step are Android framework or UI code; the
build, lint and `device-test.md` cover them.

The gate: `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug`, with no new lint baseline or
suppression.

## 13. Removals (T12)

Deleted: `verification/AppCheckPermissions.kt` and `verification/AppCheckStore.kt` with every class in them
(`AppCheckPermissions`, `AppCheckKey`, `AppCheckStorage`, `SharedPreferencesAppCheckStorage`); `AppCheckConsent`
(in `CallerVerifier.kt`); `provider/AppCheckPrompt.kt` (`askAppCheck`; `appLabel` moves unchanged to
`provider/AppLabel.kt`); `ProviderStatus.AskAppCheck`; `Reason.AppCheckDeclined`; `DigitalAssetLinks.verify`,
`fetch`, `unavailable` and `matches` (replaced by `appEntries` and `entriesOf`); the Settings *App checks* section with
`appChecksExplained`, `appChecksAllowed` and `onResetAppChecks`; the strings of §9.1's removed list. The `app_checks`
SharedPreferences file is no longer opened; a stored file stays on disk unused (no migration, M6).
`AppCheckPermissionsTest` is removed; `ProviderErrorsTest` is updated.

## 14. Open points for the maintainer

1. **Rate-limit numbers and the warning threshold** (T9): the per-app window and the number of distinct sites that
   turns notifications into the probing warning. Proposed: `WINDOW = 24 h`, `WARN_SITES = 5`. With these, a warned
   app gets no more per-site notifications, so the user cannot *Check* it from a notification any more. Also open:
   the counting horizon, meaning whether an app's site count should expire (proposed: no expiry, so the count covers
   the app's whole time on the phone). Open; the implementation uses the proposal until set.
2. **Lock-screen visibility of the notification** (T8): whether the app and site names may show on the lock screen
   (`VISIBILITY_PUBLIC`) or only after unlock. Proposed: `VISIBILITY_PRIVATE` without a public version, so the lock
   screen shows only that KeltKey has a notification. Open.
3. **Notification grouping and channels** (T8): one channel `app_checks` for the per-site notification and the
   warning (proposed), or a second channel for the warning, and whether one app's notifications are grouped (proposed:
   no group; the warning replaces that app's per-site notifications). Open.
4. **How the silent probe is verified on a phone** (device check 319): it needs a small test app, not part of this
   spec, that
   - declares `CREDENTIAL_MANAGER_QUERY_CANDIDATE_CREDENTIALS` and `CREDENTIAL_MANAGER_SET_ALLOWED_PROVIDERS`;
   - calls `CredentialManager.prepareGetCredential` with a `GetPublicKeyCredentialOption` for a given rpId and
     `allowedProviders` = KeltKey's provider service component, and shows
     `hasCredentialResults(PublicKeyCredential.TYPE_PUBLIC_KEY_CREDENTIAL)`, for an rpId KeltKey holds a passkey for
     and one it does not;
   - can send a create request with `excludeCredentials` set to a credential id KeltKey holds (check 324 (c));
   - can ask for a list of rpIds one after another (check 322) and be installed under a second application id
     (check 322 (b));
   - is not named by any site's `assetlinks.json`.

   Device check 325 also needs a small helper app (§15) that occupies Keystore operation slots. Open: who builds the
   two test apps and where they live.
5. **Phones for Android 14 and Android 16** (device check 331): the emulator cannot create or use passkeys and the
   maintainer's phone runs Android 17. Open: which phones run 331.

## 15. Device checks

The emulator cannot create passkeys or TOTP keys, so the checks of [device-test.md](device-test.md)
(`TESTS.md` 318–333) need real phones with the dev build with logging: the maintainer's phone for all but 331, and
for 331 phones with Android 14 and Android 16 (open point 5). Check 319 needs the probe test app and check 325 the
prune helper app (open point 4).

The prune helper app opens Keystore operations that need no user authentication: it creates its own EC P-256 signing
keys without `setUserAuthenticationRequired`, on StrongBox (`setIsStrongBoxBacked(true)`) or in the TEE, and calls
`Signature.initSign` on them without finishing, holding each operation. Because keystore2 prunes the operation with
the highest malus (owner's operation count + age step), KeltKey's single operation is chosen only when the other slots
are held by several different apps with one young operation each. The helper is therefore installed as several copies
with different application ids (at least the backend's slot count plus one; StrongBox typically 3–4, the TEE 15–16).
More than 5 s after KeltKey's prompt succeeded, while KeltKey's download is still running (a slow `assetlinks.json`
server keeps it running for more than 10 s), the copies start their operations one after another within a few
seconds, each holding one, until a copy's `initSign` succeeds after all slots were busy or KeltKey's sign fails.
