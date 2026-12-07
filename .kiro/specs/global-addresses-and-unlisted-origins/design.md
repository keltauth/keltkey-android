# KeltKey — Design: globally reachable addresses only; no passkeys for browsers not on the list

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [i18n rules](../../steering/keltkey-i18n.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [okhttp design](../okhttp/design.md) · [app-check-on-use design](../app-check-on-use/design.md) · [network-on-request design](../network-on-request/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M13**, its fact **F1**, its technical decisions
**T1–T14**. Decisions of earlier specs are always qualified with their spec folder name. In code comments the first
citation is qualified (`global-addresses-and-unlisted-origins M2`).

## 0. Decision log (authority)

### Maintainer decisions

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MUST | **Downloads without a proxy refuse every block that the IANA IPv4 and IPv6 Special-Purpose Address Registries mark as not globally reachable.** The registries as last updated on 2025-10-09 are the source; the resulting blocks are listed in §3.2 and §3.3. This applies to site icons, code pictures and the list of allowed apps (`assetlinks.json`), wherever okhttp M1 applies. | **okhttp M1** and **okhttp §3.1**, as far as their list is the complete list of refused addresses; **okhttp T1**, as far as `AddressPolicy` decides only okhttp M1's list |
| M2 | MUST | **An IPv6 address in a form that embeds an IPv4 address is decided by that IPv4 address:** refused exactly when the IPv4 address is refused, allowed otherwise. Such a form is never refused as a whole block because it embeds an address. The forms are IPv4-mapped, IPv4-compatible, NAT64 `64:ff9b::/96` and 6to4 `2002::/16` (§3.4); `64:ff9b:1::/48` (M3) and Teredo (M4) are decided as their own entries say. | **okhttp M1** and **okhttp §3.1**, as far as only the IPv4-mapped and IPv4-compatible forms are decided by their embedded IPv4 address and every other IPv6 address that embeds one is allowed |
| M3 | MUST | **The whole NAT64 local-use prefix `64:ff9b:1::/48` is refused**, whatever IPv4 address an address in it may embed, because the position of the embedded address inside it is not fixed. This is an exception to M2. | **okhttp M1** and **okhttp §3.1**, as far as addresses in `64:ff9b:1::/48` are allowed |
| M4 | MUST | **A Teredo address (`2001::/32`) is refused when either its Teredo server address or its client address is refused**, and allowed otherwise. | **okhttp M1** and **okhttp §3.1**, as far as a Teredo address is allowed whatever it embeds |
| M5 | MUST | **`TECHNICAL.md` documents the limit for NAT64 prefixes that a network operator chose itself:** KeltKey does not recognise them, and an operator that uses its own NAT64 prefix runs its own DNS64 service and is responsible for DNS rebinding protection there. | — |
| M6 | MAY | **With a system proxy, downloads stay as documented:** KeltKey neither resolves nor checks the target; resolving the name and protecting internal hosts are the proxy's job (okhttp M4, unchanged). | — |
| M7 | MUST | **A caller that sets an origin is a browser. In the query phase a browser that is not on the pinned privileged-browser list gets no entries at all:** KeltKey answers exactly as for a site without a passkey, before it looks at any passkey row, so the answer's content and timing do not depend on whether a passkey exists. | **app-check-on-use Requirement 1.1**, as far as every caller with a populated origin is listed as before; **app-check-on-use §4**, as far as a caller whose origin `getOrigin(allowlist)` rejects is listed for the request's rpId; **app-check-on-use T7**, as far as `queryListing` lists every caller with a populated origin; **on-device-passkeys §9**, as far as the query phase does not check a caller that sets an origin |
| M8 | MUST | **The untrusted-browser notification.** After that answer, only if KeltKey holds a passkey the request could use (the condition of app-check-on-use M2), KeltKey posts a notification whose text is exactly the existing `error_untrusted_browser` message for that browser's package. One notification per request, not one per browser. It alerts like the app notification of app-check-on-use M3 (sound and pop-up), uses that notification's channel *Passkey requests from apps*, has no button, and a tap on it does nothing beyond dismissing it. | **app-check-on-use M11**, as far as a separate warning notification is not included; **app-check-on-use M3** and **Requirement 4.1**, as far as KeltKey shows only one notification per calling app |
| M9 | MUST | **The selection phase is unchanged:** an unlisted browser is refused with `Refusal.UntrustedBrowser` and `error_untrusted_browser`, also on a create request. The error and its string stay in all languages. | — |
| M10 | MUST | **Browsers on the list and native apps without an origin keep today's behaviour** in both phases. | — |
| M11 | MUST | **The privacy texts do not change:** `app_privacy_*` in every language and the README's privacy bullet. | — |
| M12 | MUST | **A device check on a real phone covers the rule.** The probe test app in `tools/test-apps/probe/` declares `CREDENTIAL_MANAGER_SET_ORIGIN` and calls `setOrigin()`; with a KeltKey passkey for the probe's rpId, the sheet shows no KeltKey entry and the notification appears. The check is added to `TESTS.md` with the status *not run*; where an existing check fits, it is reopened or extended instead of duplicated (T12). | — |
| M13 | MUST | **`TECHNICAL.md`** (*Security model*: the bullet on browsers and apps, and the address rule in *Site icons*, with the limit of M5) **and the other consumer documents describe the new state; `TESTS.md` has the entries of the new device checks.** | — |

### Facts

| # | Fact | Overrules | Where |
|---|---|---|---|
| F1 | **`android.permission.CREDENTIAL_MANAGER_SET_ORIGIN` has the protection level *normal*.** Android grants it at install to every app that declares it, so any installed app can set an origin; the origin proves nothing unless the caller is on the trusted-browser list. | **app-check-on-use §4**, as far as it says that setting an origin needs a privileged permission and so is not a path for ordinary apps | §4.1 |

### Technical decisions

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **The most specific registry entry decides.** An address is refused when the most specific registry entry that contains it has *Globally Reachable* = False; an entry without a value takes the value of the entry that contains it, and an address in no entry, or whose entry has no value and is in no other entry, is not refused by M1. Both registries say so for their nested entries ("Not useable unless by virtue of a more specific reservation", "Unless allowed by a more specific allocation"). So the deprecated `192.88.99.0/24` (former 6to4 relay anycast) stays allowed, and the deprecated `2001:10::/28` (former ORCHID) is refused because `2001::/23` contains it. `AddressPolicy` implements it as refused blocks minus globally reachable exceptions, which is exact because no exception contains a refused entry. | — | §3.1–§3.3 |
| T2 | **The blocks of okhttp M1 that the registries do not list stay refused:** multicast `224.0.0.0/4` and `ff00::/8` (no TCP connection is possible to them), site-local `fec0::/10` (deprecated), and the IPv4-compatible form `::a.b.c.d` decided by its IPv4 address. | — | §3.2–§3.4 |
| T3 | **Embedded forms and Teredo are recognised before the IPv6 blocks,** at the fixed positions of §3.4, so the embedded IPv4 addresses decide also where the form's block has *Globally Reachable* = False (`::ffff:0:0/96`) or N/A (6to4, Teredo inside the refused `2001::/23`). `64:ff9b:1::/48` is not an embedded form; it is a refused block of §3.3 (M3). | — | §3.4 |
| T4 | **The blocks are constants in `AddressPolicy`**, with a comment naming the registries and their date 2025-10-09. Nothing reads or updates a registry at build or run time. | — | §3.5 |
| T5 | **`originCheck(originPopulated, origin)`** in `provider/QueryListing.kt` is the query phase's only decision whether a caller is a native app, a listed browser, an unlisted browser, or a browser whose list cannot be read. It is pure: `origin` is a lambda around `CallingAppInfo.getOrigin(allowlist)`, which it calls only when an origin is populated. The service computes it once per request. | — | §4.2 |
| T6 | **`queryListing(origin, oneSigner, cachedAllows)`** takes the `OriginCheck` (null without `CallingAppInfo`) instead of `hasCallingInfo` and `originPopulated`, and has a fourth outcome `NOTHING_NOTIFY_BROWSER_IF_HELD`. | **app-check-on-use T7** and **§4**, as far as `queryListing` takes `hasCallingInfo` and `originPopulated` and has three outcomes | §4.3 |
| T7 | **A browser with an unreadable trusted-browser list** (`getOrigin` throws `IllegalArgumentException`, or returns null although an origin is populated) gets no entry and no notification in the query phase. The selection phase keeps its safety-net refusal `error_caller_not_verified` for it (unchanged). The list is a bundled resource that the pinned-list workflow checks, so this happens only with a broken build. | **app-check-on-use §4**, as far as such a caller is listed | §4.2, §4.3 |
| T8 | **The notification goes through the existing poster of `AppCheckNotifier`.** `afterUntrustedBrowserQuery(packageName, requests)` runs on the application scope after the answer, returns at once while notifications are off, checks "holds a usable passkey" with the same row filter as `afterUnnamedQuery`, and queues one browser post. `PostQueue` keeps browser posts in their own FIFO, never merged; the poster takes a waiting per-app post first and a browser post only when none waits, and keeps 250 ms between all posts, so a burst of browser posts neither delays nor sheds a per-app notification. Each browser post is a new notification (tag `browser:‹package›:‹random UUID›`, id 1), so no post replaces another, also after a process restart. It has `setAutoCancel(true)` and a content intent that reaches no component, so a tap only dismisses it. | **app-check-on-use T8**, as far as every post of the poster is a per-app notification merged per app | §4.4 |
| T9 | **Logs:** an unlisted browser logs one INFO line per query request, naming only its package; its origin is never returned by `getOrigin`, so it is never logged. An unreadable list logs one ERROR line per query request. Posting the notification logs nothing; a failure logs WARN `AppCheck: notification failed`. | — | §4.3, §4.4, §5.1 |
| T10 | **The create query is unchanged.** A create request is decided in the selection phase (M9), so an unlisted browser still gets KeltKey's create entry and is refused after it taps it; the create query keeps `originHost` and its public-suffix rule. | — | §4.5 |
| T11 | **The probe test app** declares `CREDENTIAL_MANAGER_SET_ORIGIN` and gets an *Origin* field used by every request, a *Sign in with the sheet* button, and a create request whose `excludeCredentials` is left out when the id field is empty. | — | §8.2 |
| T12 | **Device checks 400–403** are new checks in this spec's `device-test.md`, because a merged check's procedure is never rewritten (keltkey-specs.md). Check 401 extends merged check 319 with an origin set and does not repeat 319 without one: the tester runs 319 first in the same session and records its result under 319 (app-check-on-use `device-test.md` and `TESTS.md`). `TESTS.md` check 319 gets a note pointing to 401, and 319 itself stays open until it is run. | — | §8 |
| T13 | **Unit tests** cover `AddressPolicy`, `CheckingDns`, `originCheck`, `queryListing` and `PostQueue`; the service, `AppCheckNotifier` and the activities depend on Android classes and are covered by the build, lint and the device checks. | — | §7 |
| T14 | **The catalog follows the new usage without a text change.** The contexts of `error_untrusted_browser` and `app_check_notification_channel` in `i18n/TRANSLATION_KEYS.md` say that the error text is also the untrusted-browser notification on that channel; every catalog folder's translation of both keys is checked to fit. Every edit of `values*/strings.xml` or `i18n/TRANSLATION_KEYS.md` in this change, contexts included, is done on model `claude-opus-5.5`. | — | §4.6 |

## 1. Overview

Two independent fixes in one change.

**Addresses (M1–M6).** `AddressPolicy`, which `CheckingDns` applies to every address of a direct connection, gets
the full list of blocks that are not globally reachable according to the IANA registries, keeps the extra blocks of
okhttp M1, decides the IPv6 forms that embed an IPv4 address at a fixed position by that address, refuses the whole
`64:ff9b:1::/48`, and decides a Teredo address by both of its IPv4 addresses. `CheckingDns`, `HttpClients`, the
downloads, their errors and their logs are unchanged: a refused host still fails the download as `PrivateAddress`.

**Browsers not on the list (M7–M11, F1).** The query phase computes once per request whether the caller is a native
app, a listed browser, an unlisted browser or a browser whose list cannot be read (`originCheck`). An unlisted
browser gets no entry, and no passkey row is read before the answer. After the answer, `AppCheckNotifier` checks
whether KeltKey holds a passkey the request could use and, if so, posts one notification with the text of
`error_untrusted_browser` on the existing channel. The selection phase, the create query, listed browsers, native
apps, the list cache, the per-app notification and the Check dialog are unchanged.

**Technology stack (locked):** the app's own (Kotlin, AGP 9.5.3, androidx.credentials 1.6.0, androidx.core
`NotificationCompat`, OkHttp 5.5.1, JVM unit tests with JUnit 4). The probe test app keeps its stack
(androidx.credentials, kotlinx-coroutines). No new dependency, permission (in the app), database schema, stored
setting, notification channel or string.

## 2. Files

| File | Change |
|---|---|
| `net/AddressPolicy.kt` | the blocks of §3.2 and §3.3 and the forms of §3.4 (M1–M4, T1–T4); KDoc |
| `net/CheckingDns.kt` | KDoc only: "refused address (`AddressPolicy`)" instead of the old list |
| `provider/QueryListing.kt` | `OriginCheck`, `originCheck` (T5); `Listing.NOTHING_NOTIFY_BROWSER_IF_HELD`; `queryListing(origin, oneSigner, cachedAllows)` (T6) |
| `provider/KeltKeyCredentialProviderService.kt` | `entriesFor` per §4.3; the call of `afterUntrustedBrowserQuery` after the answer; KDoc |
| `provider/AppCheckNotifier.kt` | `afterUntrustedBrowserQuery`, the poster's order, `postBrowser` (T8); KDoc |
| `verification/AppCheckNotifications.kt` | `PostQueue.requestBrowser`, `PostQueue.takeBrowser` (T8) |
| `i18n/TRANSLATION_KEYS.md` | the contexts of `error_untrusted_browser` and `app_check_notification_channel` (T14) |
| tests under `app/src/test/java/app/keltkey/` | §7 |
| `tools/test-apps/probe/app/src/main/AndroidManifest.xml`, `…/MainActivity.kt`, `…/Probe.kt`, `…/DelayedProbeService.kt` | §8.2 (T11) |
| `tools/test-apps/README.md` | §8.2 |
| `TECHNICAL.md`, `README.md`, `TESTS.md` | §6 |

Source paths without a prefix are under `app/src/main/java/app/keltkey/`. `HttpClients`, `UrlPolicy`, the
downloads, `CallerVerifier`, `ProviderErrors`, `AppCheck`, the activities, `RegistrationDiagnostics`, every
`values*/strings.xml` and `KeltKeyApplication` (the channel) are unchanged.

## 3. The address rule (M1–M6)

### 3.1 Source

The source is the IANA IPv4 Special-Purpose Address Registry
(<https://www.iana.org/assignments/iana-ipv4-special-registry/>) and the IANA IPv6 Special-Purpose Address Registry
(<https://www.iana.org/assignments/iana-ipv6-special-registry/>), both last updated on 2025-10-09. Each entry has a
column *Globally Reachable* with the value True, False or N/A, or no value for a deprecated entry. T1 says how
nested entries are read. Rows marked "kept" are okhttp M1 blocks that the registries do not list (T2).

### 3.2 IPv4

| Block | Registry name | Globally Reachable | Rule |
|---|---|---|---|
| `0.0.0.0/8` (incl. `0.0.0.0/32`) | "This network" | False | refused |
| `10.0.0.0/8` | Private-Use | False | refused |
| `100.64.0.0/10` | Shared Address Space | False | refused |
| `127.0.0.0/8` | Loopback | False | refused |
| `169.254.0.0/16` | Link Local | False | refused |
| `172.16.0.0/12` | Private-Use | False | refused |
| `192.0.0.0/24` (incl. `192.0.0.0/29`, `192.0.0.8/32`, `192.0.0.170/32`, `192.0.0.171/32`) | IETF Protocol Assignments | False | refused, **new** |
| `192.0.0.9/32` | Port Control Protocol Anycast | True | allowed (exception) |
| `192.0.0.10/32` | Traversal Using Relays around NAT Anycast | True | allowed (exception) |
| `192.0.2.0/24` | Documentation (TEST-NET-1) | False | refused, **new** |
| `192.88.99.0/24` | Deprecated (6to4 Relay Anycast) | no value | allowed (T1) |
| `192.88.99.2/32` | 6a44-relay anycast address | False | refused, **new** |
| `192.168.0.0/16` | Private-Use | False | refused |
| `198.18.0.0/15` | Benchmarking | False | refused, **new** |
| `198.51.100.0/24` | Documentation (TEST-NET-2) | False | refused, **new** |
| `203.0.113.0/24` | Documentation (TEST-NET-3) | False | refused, **new** |
| `224.0.0.0/4` | — (multicast, not in the registry) | — | refused, kept (T2) |
| `240.0.0.0/4` | Reserved | False | refused, **new** |
| `255.255.255.255/32` | Limited Broadcast | False | refused (inside `240.0.0.0/4`) |

The registry's globally reachable entries `192.31.196.0/24` (AS112-v4), `192.52.193.0/24` (AMT) and
`192.175.48.0/24` (Direct Delegation AS112 Service) are in no refused block and stay allowed.

### 3.3 IPv6

| Block | Registry name | Globally Reachable | Rule |
|---|---|---|---|
| `::/128`, `::1/128` | Unspecified, Loopback | False | refused (as the IPv4-compatible forms of `0.0.0.0` and `0.0.0.1`, §3.4) |
| `::ffff:0:0/96` | IPv4-mapped Address | False | embedded form (§3.4, M2) |
| `64:ff9b::/96` | IPv4-IPv6 Translat. | True | embedded form (§3.4, M2) |
| `64:ff9b:1::/48` | IPv4-IPv6 Translat. (local use) | False | refused as a whole, **new** (M3) |
| `100::/64` | Discard-Only Address Block | False | refused, **new** |
| `100:0:0:1::/64` | Dummy IPv6 Prefix | False | refused, **new** |
| `2001::/23` | IETF Protocol Assignments | False | refused, **new**, except the entries below |
| `2001::/32` | TEREDO | N/A | decided by its two IPv4 addresses (§3.4, M4) |
| `2001:1::1/128`, `2001:1::2/128`, `2001:1::3/128` | PCP, TURN and DNS-SD SRP anycast | True | allowed (exceptions) |
| `2001:2::/48` | Benchmarking | False | refused, **new** |
| `2001:3::/32` | AMT | True | allowed (exception) |
| `2001:4:112::/48` | AS112-v6 | True | allowed (exception) |
| `2001:10::/28` | Deprecated (previously ORCHID) | no value | refused (inside `2001::/23`, T1) |
| `2001:20::/28` | ORCHIDv2 | True | allowed (exception) |
| `2001:30::/28` | Drone Remote ID Protocol Entity Tags | True | allowed (exception) |
| `2001:db8::/32` | Documentation | False | refused, **new** |
| `2002::/16` | 6to4 | N/A | embedded form (§3.4, M2) |
| `3fff::/20` | Documentation | False | refused, **new** |
| `5f00::/16` | Segment Routing (SRv6) SIDs | False | refused, **new** |
| `fc00::/7` | Unique-Local | False | refused |
| `fe80::/10` | Link-Local Unicast | False | refused |
| `fec0::/10` | — (site-local, deprecated, not in the registry) | — | refused, kept (T2) |
| `ff00::/8` | — (multicast, not in the registry) | — | refused, kept (T2) |

The registry's globally reachable entry `2620:4f:8000::/48` (Direct Delegation AS112 Service) is in no refused block
and stays allowed.

### 3.4 IPv6 forms that embed an IPv4 address (M2–M4, T2, T3)

Byte numbers count from 0 in the 16-byte address.

| Form | Recognised by | Embedded IPv4 address | Rule |
|---|---|---|---|
| IPv4-mapped `::ffff:a.b.c.d` (RFC 4291) | bytes 0–9 zero, bytes 10–11 `ff ff` | bytes 12–15 | refused exactly when the IPv4 address is refused (M2) |
| IPv4-compatible `::a.b.c.d` (RFC 4291, deprecated) | bytes 0–11 zero | bytes 12–15 | refused exactly when the IPv4 address is refused (M2, T2) |
| NAT64 Well-Known Prefix `64:ff9b::/96` (RFC 6052 allows only /96 for it) | bytes 0–3 `00 64 ff 9b`, bytes 4–11 zero | bytes 12–15 | refused exactly when the IPv4 address is refused (M2), **new** |
| 6to4 `2002::/16` (RFC 3056) | bytes 0–1 `20 02` | bytes 2–5 | refused exactly when the IPv4 address is refused (M2), **new** |
| Teredo `2001::/32` (RFC 4380 §4) | bytes 0–3 `20 01 00 00` | two: the Teredo server at bytes 4–7, **as is**; the client at bytes 12–15, **every bit inverted**; bytes 8–11 (flags, port) are ignored | refused when the server address or the client address is refused (M4), **new** |

`64:ff9b:1::/48` is not in this table: RFC 8215 lets an operator use the /48 itself or any longer prefix inside it,
and RFC 6052 puts the IPv4 address at different bytes for each prefix length, so the address cannot be read from the
address alone. The whole /48 is refused (M3, §3.3). On a network whose DNS64 uses a prefix inside it, every site
without its own IPv6 address is therefore refused, so its icons and app checks fail there.

The 6to4 relay anycast block `192.88.99.0/24` and the 6a44 relay `192.88.99.2/32` are IPv4 blocks of §3.2, not
embedded forms. The registries list no other translation or tunnelling form. A form whose IPv4 addresses are all
allowed is allowed, also where its block has *Globally Reachable* = False (`::ffff:0:0/96`): the address reaches that
IPv4 address, which is globally reachable.

### 3.5 `AddressPolicy` (T1–T4)

`internal object AddressPolicy { fun allowed(address: InetAddress): Boolean }` keeps its signature, so `CheckingDns`
and its tests are unchanged.

- **IPv4 (4 bytes):** refused when the address is in a block of `REFUSED_V4` and in none of `GLOBAL_V4`
  (`192.0.0.9/32`, `192.0.0.10/32`). `REFUSED_V4` holds the refused rows of §3.2.
- **IPv6 (16 bytes):** first `embeddedIpv4(bytes)` returns the IPv4 addresses of the form of §3.4 that the address
  is in, in the table's order (mapped before compatible, so `::ffff:…` is never read as compatible), or null for no
  such form: one address for mapped, compatible, NAT64 `/96` and 6to4, two for Teredo (server as is, client with
  every bit inverted). With embedded addresses, the address is allowed exactly when every embedded address passes
  the IPv4 rule. Without, it is refused when it is in a block of `REFUSED_V6` and in none of `GLOBAL_V6`.
  `REFUSED_V6` holds the refused rows of §3.3, `64:ff9b:1::/48` among them; `GLOBAL_V6` the exceptions.
- **Any other length:** refused (unchanged).

A block is a prefix of bytes and a length in bits; the match compares the first `length` bits. The tables are written
as integer octets for IPv4 and as hextets for IPv6, so nothing is parsed at start and nothing can fail at run time.
The KDoc names the registries, their date and T1, lists the forms of §3.4 and says why `64:ff9b:1::/48` is refused as
a whole. `allowed` is total: it never throws and does no I/O.

### 3.6 What does not change

`CheckingDns` still resolves once, refuses the name if any address is refused, and returns the checked addresses
unchanged and in order; `HttpClients`' proxy rule (M6), `UrlPolicy`'s refusal of IP literals, the
`PrivateAddressException` name, the `PrivateAddress` log token and the existing error for an app list that cannot be
downloaded stay as they are.

### 3.7 The documented limit (M5)

A NAT64 network-specific prefix of a network operator (RFC 6052) is an ordinary global unicast prefix that no registry
lists, so an address in it cannot be recognised from the address alone: `‹operator prefix›::a00:1` is allowed.
KeltKey does not read the network's prefix from Android. `TECHNICAL.md` states the limit and its reason (§6).

## 4. Browsers not on the trusted-browser list (M7–M11, F1)

### 4.1 Setting an origin is open to every app (F1)

`aapt2 dump xmltree --file AndroidManifest.xml` of `platforms/android-37.1/android.jar` shows the framework's
declaration of `android.permission.CREDENTIAL_MANAGER_SET_ORIGIN` with `protectionLevel` `0x00000000` (*normal*),
the same level as `CREDENTIAL_MANAGER_QUERY_CANDIDATE_CREDENTIALS`. Android grants a normal permission at install to
every app that declares it.

`CallingAppInfo.getOrigin(privilegedAllowlist)` in androidx.credentials 1.6.0 throws `IllegalArgumentException`
when the list is not valid JSON or cannot be read as a list of browsers, returns null when no origin is populated,
returns the origin when the caller's package and signing certificate are on the list, and throws
`IllegalStateException` otherwise. Its other accessor of the origin is library-internal, so an unlisted caller's
origin cannot be read through the public API.

### 4.2 `OriginCheck` (T5, T7)

In `provider/QueryListing.kt`:

```kotlin
/** The query phase's view of a caller's origin (global-addresses-and-unlisted-origins T5). */
sealed interface OriginCheck {
    /** No origin populated: a native app. */
    data object NoOrigin : OriginCheck
    /** A browser on the trusted-browser list; [origin] is what Android reported. */
    class Listed(val origin: String) : OriginCheck
    /** A browser not on the list (M7). */
    data object Unlisted : OriginCheck
    /** An origin is populated, and the list cannot be read (T7). */
    data object Unreadable : OriginCheck
}

fun originCheck(originPopulated: Boolean, origin: () -> String?): OriginCheck
```

| `originPopulated` | `origin()` | Result |
|---|---|---|
| false | not called | `NoOrigin` |
| true | returns a string | `Listed(it)` |
| true | throws `IllegalStateException` | `Unlisted` |
| true | throws `IllegalArgumentException` | `Unreadable` |
| true | returns null | `Unreadable` |

The service passes `info.isOriginPopulated()` and `{ info.getOrigin(container.allowlist.json) }`. Other exceptions are
not caught: `getOrigin` declares none, and an unexpected one fails the query through the existing handler
(`Service: listing credentials failed`, `GetCredentialUnknownException`).

### 4.3 Query phase (M7, M10, T6, T7, T9)

```kotlin
enum class Listing {
    LIST,
    NOTHING,
    NOTHING_NOTIFY_IF_HELD,
    /** No entry; after the answer, the notifier posts the untrusted-browser notification if KeltKey holds a passkey. */
    NOTHING_NOTIFY_BROWSER_IF_HELD,
}

fun queryListing(origin: OriginCheck?, oneSigner: Boolean, cachedAllows: Boolean): Listing = when (origin) {
    null -> Listing.NOTHING                                   // no CallingAppInfo
    is OriginCheck.Listed -> Listing.LIST                     // a listed browser: unchanged
    OriginCheck.Unlisted -> Listing.NOTHING_NOTIFY_BROWSER_IF_HELD
    OriginCheck.Unreadable -> Listing.NOTHING                 // T7
    OriginCheck.NoOrigin -> when {                            // a native app: unchanged
        !oneSigner -> Listing.NOTHING
        cachedAllows -> Listing.LIST
        else -> Listing.NOTHING_NOTIFY_IF_HELD
    }
}
```

`entriesFor` computes once per request: `info = request.callingAppInfo`;
`origin = info?.let { originCheck(it.isOriginPopulated()) { it.getOrigin(container.allowlist.json) } }`;
`browserHost` = the validated host of `(origin as? OriginCheck.Listed)?.origin` (today's `originHost` logic:
`URI(origin).host` through `RpIdValidator.validate`, null when that fails); `certSha256 = if (origin ==
OriginCheck.NoOrigin) singleSignerSha256(info) else null`. Then, once per request, `Unlisted` logs INFO
`Service: ‹package› set an origin but is not on the trusted-browser list; no entries`, and `Unreadable` logs ERROR
`Service: trusted-browser list unreadable; no entries for ‹package›`.

Per option, as today: `RequestOptions.parse`; the lenient rpId `parsed.rpId ?: browserHost` (so an unlisted browser,
like an app, must name the rpId, or the option is skipped); the public-suffix rule with `browserHost`;
`cachedAllows` only for `NoOrigin` with one signer; then `queryListing(origin, certSha256 != null, cachedAllows)`:

- `LIST`: the rows are read and built into entries exactly as today.
- `NOTHING`: no rows are read. Without `CallingAppInfo` the existing once-per-request INFO line; for `NoOrigin` the
  existing line `Service: ‹package› has not exactly one signer; no entry`; for `Unreadable` nothing more (its ERROR
  line is logged once per request).
- `NOTHING_NOTIFY_IF_HELD`: unchanged (app-check-on-use §4).
- `NOTHING_NOTIFY_BROWSER_IF_HELD`: no rows are read. The rpId and the option's `allowCredentialIds` are collected as
  an `AppCheckNotifier.UnnamedRequest` into the request's browser list; nothing more is logged.

`QueryResult` gets a third field, `untrustedBrowser: UntrustedBrowser?` (`packageName`, `requests`), set when the
browser list is not empty. In `onBeginGetCredentialRequest`, after `callback.onResult(…)` and next to the existing
`afterUnnamedQuery` call, a set `untrustedBrowser` calls
`appContainer.appCheckNotifier.afterUntrustedBrowserQuery(packageName, requests)` inside `runCatching`, with the
existing WARN line `AppCheck: notification failed` on failure. The answer for an unlisted browser is the empty
`BeginGetCredentialResponse`, the same as for a site without a passkey; every row read, Keystore lookup and post
happens after it.

The service's KDoc says that an unlisted browser gets nothing and, after the answer, the untrusted-browser
notification if KeltKey holds a passkey the request could use (M7, M8).

### 4.4 The untrusted-browser notification (M8, T8)

**`AppCheckNotifier.afterUntrustedBrowserQuery(packageName: String, requests: List<UnnamedRequest>)`** launches on
the application scope and, inside one `try`:

1. returns at once when `isOn()` is false (nothing read, nothing posted, nothing logged), as `afterUnnamedQuery` does;
2. returns when `holdsUsablePasskey(request)` (the existing filter: not in the trash, Keystore key present, within
   `allowCredentialIds`) is false for every request;
3. otherwise calls `queue.requestBrowser(packageName)` under `queueLock` and wakes the poster.

An exception is logged at WARN `AppCheck: notification failed` and nothing is posted. It touches no pending list.

**`PostQueue`** (in `verification/AppCheckNotifications.kt`, still pure and guarded by the notifier's lock) gets an
`ArrayDeque<String>` of browser posts:

```kotlin
/** An unlisted browser's request (global-addresses-and-unlisted-origins M8): one post per request, never merged. */
fun requestBrowser(packageName: String)

/** The oldest browser post, removed, while no per-app post waits; null otherwise. */
fun takeBrowser(): String?
```

`take()` and `mark()` are unchanged. The poster loop takes `queue.take()` first and, only when it returns null,
`queue.takeBrowser()`; it stops when both are null, and waits `POST_SPACING` (250 ms) after every post of either kind.
So a per-app post never waits behind browser posts, and the package's enqueue rate stays below Android's limit of 5
per second, which would otherwise shed an update of a per-app notification. The FIFO has no cap: each entry is one
request the browser made, and the user sees each.

**`postBrowser(packageName)`** builds and posts one notification:

- `text = context.getString(R.string.error_untrusted_browser, packageName)`;
- `NotificationCompat.Builder(context, CHANNEL_ID)` (`app_checks`), `setSmallIcon(R.drawable.ic_warning)`,
  `setContentTitle(getString(R.string.product_name))`, `setContentText(text)`,
  `setStyle(NotificationCompat.BigTextStyle().bigText(text))`, `setSilent(false)` (it alerts as the channel says, like
  every app request's post), `setAutoCancel(true)`, `setVisibility(VISIBILITY_PRIVATE)` without a public version, no
  `setGroup`, no action;
- the content intent is `PendingIntent.getBroadcast(context, 0, Intent(ACTION_DISMISS_ONLY)
  .setPackage(context.packageName), FLAG_IMMUTABLE)` with `ACTION_DISMISS_ONLY = "app.keltkey.action.DISMISS_ONLY"`.
  No receiver for it exists in KeltKey, so a tap delivers the broadcast to nobody and the system dismisses the
  notification because of `setAutoCancel(true)`. Without a content intent a tap would not dismiss it;
- after the `POST_NOTIFICATIONS` check (as in `post`),
  `NotificationManagerCompat.notify("browser:$packageName:${UUID.randomUUID()}", BROWSER_POST_ID, notification)` with
  `BROWSER_POST_ID = 1`. The tag prefix `browser:` keeps these notifications apart from the per-app ones
  (`app:‹package›`, id 1), the only tag that `post` and `cancelShown` touch; the random part makes each post a new
  notification, also after a process restart, so no post replaces another (R3.3). Nothing in KeltKey cancels a browser
  notification; the user dismisses it.

A failed post is logged at WARN `AppCheck: notification failed` and the poster continues. The class KDoc names the
second kind of post.

### 4.5 Create query and selection phase (M9, T10)

`onBeginCreateCredentialRequest` is unchanged: it keeps `originHost` (which yields null for an unlisted browser, so
the native public-suffix rule applies) and offers KeltKey's create entry. `CallerVerifier`, both activities and
`ProviderErrors` are unchanged: in the selection phase an unlisted browser's `getOrigin` throws
`IllegalStateException`, and `verifyPrivileged` refuses with `Refusal.UntrustedBrowser`, shown as
`error_untrusted_browser`, before any prompt.

### 4.6 What each caller gets

| Caller | Query phase | Notification after the query | Selection phase |
|---|---|---|---|
| Listed browser | listed (unchanged) | none (unchanged) | origin and rpId checks, no download (unchanged) |
| Native app | the cached list decides (unchanged) | per-app notification if not named and a passkey is held (unchanged) | app check (unchanged) |
| Unlisted browser: an app that declared the permission, a browser not on the list, or a listed package re-signed with another certificate | nothing | the untrusted-browser notification if a passkey is held, one per request | `error_untrusted_browser` (unchanged) |
| Browser, list unreadable | nothing | none | `error_caller_not_verified` (unchanged) |
| No `CallingAppInfo` | nothing (unchanged) | none (unchanged) | — |

Signing in on a computer is unchanged: Android's caller there is `com.google.android.gms`, which is on the list.

**Catalog (T14).** No string is added, removed or changed. Two contexts in `i18n/TRANSLATION_KEYS.md` change,
because the usage of the texts changes (keltkey-i18n.md: "Change only where or how a text is used"):

- `error_untrusted_browser`: after the sentence on the error dialog, add "The same text is also the body of a
  notification (title: the product name "KeltKey" (`product_name`), no button) that KeltKey posts on the channel
  `app_check_notification_channel` when such a browser asked which passkeys KeltKey has for a site and KeltKey holds
  one; one notification per request. It must read as a complete message both over the browser and in the
  notification shade."
- `app_check_notification_channel`: add "The channel carries the per-app notification (`app_check_notification`) and
  the notification for a browser that is not on KeltKey's list of trusted browsers (`error_untrusted_browser`); a
  browser is an app here."

On model `claude-opus-5.5`, every catalog folder's translation of both keys is checked against the new contexts.
Both English texts already fit (a complete sentence; a noun phrase about requests from apps), so no change is
expected; a translation that does not fit is put to the maintainer before it is changed.

## 5. Error handling and validation

### 5.1 Failures

| Operation | Failure | Recoverable? | Caller / user receives | Log |
|---|---|---|---|---|
| `AddressPolicy.allowed` | — (total, pure) | — | — | none |
| `CheckingDns.lookup` | an answer with a refused address | no (for this name) | `PrivateAddressException`; the download fails as today: icon or picture `PrivateAddress`, no message; app check `error_asset_links_unavailable` | as today: `Favicon…: none for …: PrivateAddress`, `DAL:` WARN |
| query, `originCheck` | `IllegalStateException` from `getOrigin` | — (expected path) | the empty answer; the notification afterwards if a passkey is held | INFO (T9) |
| query, `originCheck` | `IllegalArgumentException` or null origin | no | the empty answer, no notification | ERROR (T9) |
| query, `originCheck` | any other exception | no | `GetCredentialUnknownException` (existing handler) | ERROR (existing) |
| query, the call of `afterUntrustedBrowserQuery` | throws | — | nothing; the answer was already sent | WARN `AppCheck: notification failed` |
| `afterUntrustedBrowserQuery` | notifications off | — (expected path) | nothing posted | none |
| `afterUntrustedBrowserQuery` | a row read or Keystore lookup throws | no (for this request) | nothing posted | WARN `AppCheck: notification failed` |
| `postBrowser` | `POST_NOTIFICATIONS` revoked meanwhile | — | nothing posted | none |
| `postBrowser` | `notify` throws, or Android drops the post | no (for this request) | nothing posted; the poster continues | WARN when it throws; Android logs a drop itself |
| selection phase | unlisted browser | no | `error_untrusted_browser`, `SecurityError` (unchanged) | WARN (unchanged) |

### 5.2 External input

| Input | Rules | On failure |
|---|---|---|
| DNS answer (addresses) | every address passes §3.2–§3.4; 4 or 16 bytes | the name is refused (`PrivateAddressException`) |
| `CallingAppInfo` origin (any app can set it, F1) | read only through `getOrigin` with the pinned list; its value is used only for a listed browser and never logged | an unlisted browser gets nothing (§4.3) |
| package name of an unlisted browser | from `CallingAppInfo`, set by Android, not by the caller; shown verbatim as `%1$s` of `error_untrusted_browser` and in the notification tag, logged as today | — |
| rpId and `allowCredentials` of an unlisted browser's option | parsed leniently as for every caller (`RequestOptions.parse`); the rpId must be present and must not be a public suffix; used only to look up rows after the answer | the option is skipped: no notification for it |
| rpId, signing certificates, `assetlinks.json`, cached lists of native apps | unchanged (app-check-on-use §11.2) | unchanged |

### 5.3 Invariants and their owners

- **No direct connection to a refused address:** `CheckingDns`, the only `Dns` of the direct client, with
  `AddressPolicy` as its predicate. One place, pure, so it is unit-tested completely.
- **No query entry for an unlisted browser:** the service, through `originCheck` and `queryListing`, which are pure
  and unit-tested; the service is the only code that builds query entries.
- **An unlisted browser's answer does not depend on its passkeys:** the service, which reads no row for
  `NOTHING_NOTIFY_BROWSER_IF_HELD` and hands the rows to the notifier only after `onResult`.
- **A browser post never delays a per-app post, and no post makes Android shed a per-app update:** the poster,
  through `PostQueue`'s order (unit-tested) and the 250 ms spacing. Android's cap on active notifications is outside
  this invariant (§5.4).
- **No sign or create for an unlisted browser:** `CallerVerifier.verifyPrivileged` in the selection phase,
  unchanged; it is the only layer that binds a caller to an rpId (on-device-passkeys §9).

### 5.4 Edge cases

- **A request with several options:** one notification at most, if a passkey is held for at least one option.
- **A repeated request:** each request gets its own notification, with an alert each time. Android bundles the
  notifications of one app after a few and caps the active notifications of one package (50 in AOSP); beyond the cap
  Android drops new posts, also KeltKey's per-app notification for an app that has none shown yet, until the user
  dismisses some. KeltKey does not track this.
- **An option without an rpId:** skipped, as for a native app; KeltKey cannot read the unlisted browser's origin
  (§4.1), so no rpId is derived from it.
- **A passkey only in the trash, or without its Keystore key, or not in `allowCredentials`:** no notification, as for
  a native app.
- **A listed browser's package re-signed with another certificate:** unlisted; it gets the notification with the
  listed browser's package name, which is true: KeltKey does not accept that package's requests.
- **An app that sets an origin although a site's `assetlinks.json` names it:** it is a browser; it gets nothing in
  the query phase and `error_untrusted_browser` in the selection phase.

## 6. Documentation (M5, M13)

- `TECHNICAL.md` *Security model*, the bullet that begins "Browsers are trusted only if …": add that a caller that
  sets a web origin is a browser and is trusted only if its package and signing certificate are on the pinned
  privileged-browser list; that any app can set an origin, because `CREDENTIAL_MANAGER_SET_ORIGIN` is a normal
  permission; that in the query phase a browser not on the list gets no entry, exactly as for a site without a
  passkey, answered before KeltKey looks at the site's passkeys, and that afterwards, only if KeltKey holds a passkey
  the request could use, KeltKey posts a notification with the text of the untrusted-browser error, one per request,
  on the channel of the app notifications, without a button. The existing sentence that such a browser gets its own
  error stays; it now names the selection phase. In the same bullet, "a site whose name resolves to a private
  address" becomes "a site whose name resolves to an address the address rule refuses (see *Site icons*)".
- `TECHNICAL.md` *Site icons*: the sentence "Without a proxy, KeltKey looks the name up once and refuses it if any of
  its addresses is a loopback, …" becomes the new rule in words: every block the IANA Special-Purpose Address
  Registries mark as not globally reachable (examples: private, loopback, link-local, CGNAT, documentation,
  benchmarking `198.18.0.0/15`, reserved `240.0.0.0/4`, `192.0.0.0/24` except its two anycast addresses), multicast
  and site-local; an IPv6 address that embeds an IPv4 address at a fixed position (IPv4-mapped, IPv4-compatible, NAT64
  `64:ff9b::/96`, 6to4) is decided by that address; the whole `64:ff9b:1::/48` is refused; a Teredo address is refused
  when its server or client address is refused. Then the consequence of refusing the whole /48: on a network whose
  DNS64 uses a prefix inside `64:ff9b:1::/48`, icons, code pictures and app checks fail for every site that has no
  IPv6 address of its own. Then the limit: a NAT64 prefix that a network operator chose itself is not recognised; an
  operator that uses its own NAT64 prefix runs its own DNS64 service and is responsible for DNS rebinding protection
  there.
- `TECHNICAL.md` *Behaviour reference › Passkeys in apps*: after the bullet on the per-app notification, a new bullet:
  "A browser that is not on the trusted-browser list is offered nothing. If KeltKey holds a passkey the request could
  use, it shows a notification with the text of the untrusted-browser error (*KeltKey does not accept passkey
  requests from the browser "‹package›", …*): one per request, alerting like the per-app notification, with no
  button; a tap only dismisses it. While notifications are off, nothing is shown." The channel bullet ("The
  notification channel *Passkey requests from apps* belongs to the user …") says that the channel carries both
  notifications, so lowering, silencing or turning it off applies to both.
- `TECHNICAL.md` *Specs*: a row "— | Globally reachable addresses only; no passkeys for browsers not on the list |
  `global-addresses-and-unlisted-origins`".
- `README.md` *Using a passkey in an app*, after the paragraph on the per-app notification: "A browser that is not on
  KeltKey's list of trusted browsers is offered nothing. If you have a passkey for the site, KeltKey shows a
  notification that it does not accept passkey requests from that browser." The privacy bullet *App checks* stays
  (M11).
- `TESTS.md`: checks 400–403 (not run) at the end of the list; the summary's list of not-run checks gets "and 400–403
  (globally reachable addresses and browsers not on the list, not run yet; on the maintainer's phone, 401 right after
  319)"; check 319 gets the note "*(With an origin set, the probe counts as a browser since
  global-addresses-and-unlisted-origins; see check 401.)*".
- `tools/test-apps/README.md`: §8.2.

## 7. Testing (T13)

| Class | What it covers |
|---|---|
| `net/AddressPolicyTest` | every row of §3.2 and §3.3: first and last address of each refused block refused; for each new block, the nearest address on each side that lies in no refused block, where one exists, allowed: `191.255.255.255`, `192.0.1.0`, `192.0.1.255`, `192.0.3.0`, `192.88.99.1`, `192.88.99.3`, `198.17.255.255`, `198.20.0.0`, `198.51.99.255`, `198.51.101.0`, `203.0.112.255`, `203.0.114.0`, `64:ff9b:0:ffff:ffff:ffff:ffff:ffff`, `64:ff9b:2::`, `ff:ffff:ffff:ffff:ffff:ffff:ffff:ffff`, `100:0:0:2::`, `2000:ffff:ffff:ffff:ffff:ffff:ffff:ffff`, `2001:200::`, `2001:db7:ffff:ffff:ffff:ffff:ffff:ffff`, `2001:db9::`, `3ffe:ffff:ffff:ffff:ffff:ffff:ffff:ffff`, `3fff:1000::`, `5eff:ffff:ffff:ffff:ffff:ffff:ffff:ffff`, `5f01::` (`240.0.0.0/4` and the blocks nested in `192.0.0.0/24` or `2001::/23` have no such neighbour; the exceptions' neighbours cover them); each exception allowed (`192.0.0.9`, `192.0.0.10`, `2001:1::1`–`2001:1::3`, `2001:3::1`, `2001:4:112::1`, `2001:20::1`, `2001:30::1`) and its neighbours inside the block refused (`192.0.0.8`, `192.0.0.11`, `2001:1::4`, `2001:4:113::1`); `198.18.0.1` and `240.0.0.1` refused; `192.88.99.1` allowed, `192.88.99.2` refused; the existing cases kept |
| `net/AddressPolicyTest`, embedded forms | `64:ff9b::a00:1`, `64:ff9b::c0a8:101`, `64:ff9b::c612:1` (198.18.0.1) and `64:ff9b::f000:1` refused, `64:ff9b::808:808` allowed; `64:ff9b:0:0:1::a00:1` (outside both NAT64 prefixes) allowed; `::ffff:198.18.0.1` and `::ffff:192.0.2.1` refused, `::ffff:8.8.8.8` and `::ffff:192.0.0.9` allowed (as `Inet6Address`, `mapped(…)`); `::c612:1` refused, `::808:808` allowed; `2002:a00:1::1`, `2002:c0a8:101::1` and `2002:f000:1::1` refused, `2002:808:808::1` allowed |
| `net/AddressPolicyTest`, `64:ff9b:1::/48` | `64:ff9b:1::`, `64:ff9b:1::808:808` (public IPv4 at the /96 position), `64:ff9b:1:808:8:800::` (8.8.8.8 at the /48 position) and `64:ff9b:1:ffff:ffff:ffff:ffff:ffff` refused |
| `net/AddressPolicyTest`, Teredo | `2001:0:808:808::f7f7:fbfb` (server 8.8.8.8 as is, client 8.8.4.4 inverted) allowed, which fails if the server is read inverted or the client is not; `2001:0:808:808:8000:ffff:f7f7:fbfb` (other flags and port) allowed; `2001:0:808:808::f5ff:fffe` (client 10.0.0.1) refused; `2001:0:a00:1::f7f7:fbfb` (server 10.0.0.1, client 8.8.4.4) refused; `2001:0:808:808::3fed:fffe` (client 192.18.0.1, public) allowed and `2001:0:808:808::39ed:fffe` (client 198.18.0.1) refused |
| `net/CheckingDnsTest` | a public A answer plus `64:ff9b::a00:1` is refused; a public A answer plus `64:ff9b::808:808` is returned unchanged |
| `provider/QueryListingTest` | `originCheck`: every row of the table in §4.2, the lambda not called without an origin, another exception propagated; `queryListing`: null and `Unreadable` → `NOTHING`; `Listed` → `LIST` and `Unlisted` → `NOTHING_NOTIFY_BROWSER_IF_HELD` for every `oneSigner` and `cachedAllows`; `NoOrigin`: several signers → `NOTHING`, cached → `LIST`, else `NOTHING_NOTIFY_IF_HELD` |
| `verification/AppCheckNotificationsTest` | `PostQueue`: two `requestBrowser` calls for one package give two `takeBrowser` results in order; `takeBrowser` returns null while a per-app post waits and the browser post after `take()` has emptied it; a browser post leaves `take()`'s per-app posts unchanged; the existing cases kept |
| `provider/ProviderErrorsTest`, `i18n/TranslationCatalogTest` | unchanged, and pass |

Teredo client bytes are the bitwise inverse of the IPv4 address: 8.8.4.4 → `f7 f7 fb fb`, 10.0.0.1 → `f5 ff ff fe`,
192.18.0.1 → `3f ed ff fe`, 198.18.0.1 → `39 ed ff fe`.

The gate: `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug` (no new lint baseline or
suppression) and `LOGGING=off ./gradlew --no-daemon assembleDev`, plus `./gradlew -p tools/test-apps/probe
assembleDebug`, which CI does not build.

## 8. Device checks and the probe test app (M12, T11, T12)

### 8.1 Checks

The emulator cannot create or use passkeys or TOTP keys, so the checks of [device-test.md](device-test.md)
(`TESTS.md` 400–403) run on the maintainer's phone with the dev build with logging. 400 checks the address rule end
to end (the unit tests cover every block; 400 shows that the new blocks reach the existing failure path). It uses a
code's `image` picture, as merged okhttp check 308 does, because `FaviconFetcher.fetchImage` makes one fetch with no
fallback: a site icon would also try `https://sslip.io/favicon.ico` (the registrable domain), which no rule refuses,
so an icon tap could not tell the cases apart. 401 is
merged check 319's probe with an origin set, plus a sign-in through `getCredential` and the notification; it runs
right after 319 in the same session, whose result is recorded under 319. 402 covers the unchanged selection phase through a create request. 403
is a regression check for a listed browser.

### 8.2 The probe test app (T11)

- **Manifest:** `<uses-permission android:name="android.permission.CREDENTIAL_MANAGER_SET_ORIGIN" />` with a
  comment that it is a normal permission, so the probe can act as a browser that is not on the list.
- **Origin field** (`Origin, for example https://example.org; empty: none`), saved like the other fields. When it is
  not empty, every request sets it as typed: `GetCredentialRequest.Builder().setOrigin(origin)` for *One after
  another*, *Burst*, *After 15 s* and *Sign in with the sheet*;
  `CreatePublicKeyCredentialRequest(json, clientDataHash = null, preferImmediatelyAvailableCredentials = false,
  origin = origin)` for the create request. The framework or KeltKey decides what an invalid value means.
- **Plumbing:** `Probe.ask(context, keltkeyPackage, rpId, origin: String?)` (null or empty: no origin) sets the
  origin on the request builder. `DelayedProbeService.start(context, keltkeyPackage, rpIds, origin)` puts it into the
  intent as `EXTRA_ORIGIN`, and `onStartCommand` passes it to every `Probe.ask` call.
- **Sign in with the sheet:** `CredentialManager.getCredential(activity, request)` for the first rpId of the list,
  with `allowedProviders` = KeltKey, so only KeltKey's entries can appear. Android shows the system sheet only when
  KeltKey offers an entry; without one, `getCredential` ends with an error and no sheet appears. Success adds
  `sign-in ‹rpId›: ok`; an error adds `sign-in ‹rpId›: error ‹type›: ‹message›`.
- **Create with excludeCredentials:** the button keeps its label; an empty id field sends no `excludeCredentials`.
  The result lines stay `create ‹rpId›: ok` and `create ‹rpId›: error …`.
- **README:** the permission, the *Origin* field, *Sign in with the sheet*, the create request without
  `excludeCredentials`, and checks 401 and 402 in the table's *Device checks* column of the probe.
