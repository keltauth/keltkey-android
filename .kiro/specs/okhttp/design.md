# KeltKey — Design: downloads through OkHttp, no private-network hosts

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [i18n rules](../../steering/keltkey-i18n.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [favicon-display-name design](../favicon-display-name/design.md) · [network-on-request design](../network-on-request/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M10**, its technical decisions **T1–T11**. Decisions of
earlier specs are always qualified with their spec folder name.

## 0. Decision log (authority)

### Maintainer decisions

| # | Decision | Overrules |
|---|---|---|
| M1 | **Site-icon, code-picture and app-list (`assetlinks.json`) downloads never reach a private-network host.** Without a proxy (M4), a host name is refused if **any** address it resolves to is loopback, unspecified, link-local, private (RFC 1918 `10/8`, `172.16/12`, `192.168/16`; IPv6 site-local `fec0::/10` and unique-local `fc00::/7`), CGNAT (`100.64/10`), multicast (`224/4`, `ff00::/8`), the broadcast address `255.255.255.255`, in `0.0.0.0/8`, or the IPv4-mapped (`::ffff:a.b.c.d`) or IPv4-compatible (`::a.b.c.d`) form of a refused IPv4 address. A refused host is not contacted, and the download counts as failed. | **favicon-display-name T9**, as far as names that resolve to private addresses are not covered and that risk is accepted |
| M2 | **Icon and code-picture addresses use port 443 only**, explicit or implied, for the first address and for every redirect; an address with another port is refused like an address that breaks the other URL rules. The app-list address is always `https://‹rpId›/.well-known/assetlinks.json`, so port 443. | **favicon-display-name §6.2**, as far as any port is allowed |
| M3 | **The other download rules are unchanged:** HTTPS only; a host name, no IP literal and no user-info; at most 5 redirects for an icon or picture, each hop checked again, and no redirect for the app list; the size caps on the **decoded** body (icon 32 KB, start page 64 KB, code picture and app list 256 KiB); 5 s connect and read timeouts and 30 s per icon or picture download; the generic User-Agent `Dalvik/2.1.0 (Linux; U; Android)`; no cookies, no cache; downloads only on the user's request, with today's confirmations. No new strings: a refused host takes the existing path of a failed download. | — |
| M4 | **The connection rule is chosen for every request and every redirect hop from the system proxy setting** (`ProxySelector`: Wi-Fi proxy, PAC, VPN, work profile). **No proxy (DIRECT):** KeltKey's checking lookup resolves the name once and refuses it as M1 says; OkHttp connects only to the checked addresses, so DNS rebinding cannot change the target; TLS SNI and the certificate check use the host name. **A proxy is configured (HTTP or SOCKS):** OkHttp connects through that proxy and sends the host name (`CONNECT ‹host›:443`, or the name over SOCKS); KeltKey neither resolves nor checks the target, and does not check the proxy's own address. Resolving the name and protecting internal hosts are then the proxy's job, so a network that reaches the internet only through a secure proxy, which resolves names itself, keeps working. | — |
| M5 | **Downloads use OkHttp with KeltKey's checking lookup (`Dns`)** instead of `HttpsURLConnection` or an HTTP client of KeltKey's own, for site icons, code pictures and the app list. OkHttp connects to the addresses its `Dns` returns, which M4's direct rule needs; `HttpsURLConnection` cannot be made to connect to an address KeltKey checked. | **favicon-display-name T14** (the transport is `HttpsURLConnection`, no new dependency) and its §6.3; **favicon-display-name §2**, as far as its locked stack has no OkHttp; **network-on-request §1**, as far as its technology stack keeps `HttpsURLConnection` as the transport; **network-on-request T10** and §5.6, as far as `DigitalAssetLinks` sets `useCaches = false` on an `HttpsURLConnection`; **on-device-passkeys §2**, as far as its locked stack lists OkHttp as not used; **on-device-passkeys §9**, as far as `DigitalAssetLinks.verify` sends an `HttpsURLConnection` GET |
| M6 | **HTTP/1.1 only, with the platform's TLS versions and cipher suites**, so the TLS ClientHello is the one `HttpsURLConnection` sent, not that of OkHttp's `MODERN_TLS` selection. No cleartext connection. | — |
| M7 | **Happy Eyeballs (OkHttp's fast fallback) is on for every download:** IPv4 and IPv6 addresses are tried in parallel, only checked ones. An app-list download in the passkey flow, also one that a later change places after the biometric prompt, must not wait out a 5 s connect timeout on broken IPv6, and one configuration serves icons, pictures and app lists. | — |
| M8 | **OkHttp's automatic resends are kept** for every download. OkHttp sends the same GET again once after a `408` without a `Retry-After` above 0, once after a `503` with `Retry-After: 0`, and after a connection failure it can recover from, on a new connection. Connection reuse is kept (M10), and the resends recover a pooled connection the server has closed. A resend stays on the same URL under the same rule (M4): without a proxy it reaches only checked addresses. It stays within the call's time limit. KeltKey itself does not retry. | **favicon-display-name D9**, as far as "no retries" excludes a resend of the same request by the HTTP client; KeltKey's own single attempt per source stays; **favicon-manual-refresh M1** and its R4.5, as far as "no automatic retry, anywhere" excludes a resend of the same request by the HTTP client; no fetch is retried, and the user's tap stays the only new entry point |
| M9 | **OkHttp's bundled Public Suffix List (`PublicSuffixDatabase.list`) is left out of the APK**, because KeltKey uses no OkHttp feature that reads it (cookies, `HttpUrl.topPrivateDomain`). The build checks `checkDevAssets` and `checkReleaseAssets` fail a build that packages it, for every `LOGGING` value, and the unit test `OkHttpUsageTest` fails when app code uses such a feature. | — |
| M10 | **Connection reuse and OkHttp's start-up initializer are kept.** All downloads share one connection pool; a pooled connection goes only to an address that was checked when it was opened, and direct and proxied connections are never mixed. OkHttp's `androidx.startup` entry `okhttp3.internal.platform.PlatformInitializer` stays in the merged manifest. | — |

### Technical decisions

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **`AddressPolicy.allowed(InetAddress)`** in `net/` decides M1's list on the raw address bytes, because `InetAddress.isSiteLocalAddress` and similar methods miss CGNAT, `fc00::/7` and the IPv4-mapped forms. `::` and `::1` are refused as the IPv4-compatible forms of `0.0.0.0` and `0.0.0.1`. | — | §4.1 |
| T2 | **`CheckingDns`** implements only `Dns.lookup`: one lookup; an empty answer is an `UnknownHostException`; a refused address anywhere in the answer is a `PrivateAddressException` (a subclass of `UnknownHostException`); otherwise the answer is returned unchanged and in order. OkHttp skips `Dns` for IP literals, so the URL rules refuse literals first (`UrlPolicy` for icons and pictures, `RpIdValidator` for an rpId). | — | §4.2 |
| T3 | **`HttpClients`** builds one base `OkHttpClient` with every setting of M3, M6–M8 and M10, a **direct** client from it (`Proxy.NO_PROXY`, `CheckingDns`) and, per proxied request, a client with that proxy and `Dns.SYSTEM` (`newBuilder()`, so pool and dispatcher are shared). `forUri(uri)` takes the first entry of `ProxySelector.getDefault().select(uri)`; no selector, an empty answer, an `IllegalArgumentException` or `DIRECT` give the direct client. No `Cache` is set, so nothing is cached. | **favicon-manual-refresh T1**, as far as `conn.useCaches = false` per connection is the mechanism that keeps the fetch path free of a cache | §4.3 |
| T4 | **The User-Agent** is set by an interceptor on every request. OkHttp's CONNECT request gets it from a `proxyAuthenticator` that answers only OkHttp's preemptive challenge (`OkHttp-Preemptive`); a real `407` gets `null` and fails. | — | §4.3 |
| T5 | **`OkHttpHttpsGetter`** replaces `UrlConnectionHttpsGetter` behind the unchanged `HttpsGetter` interface. It checks `UrlPolicy` again, sets the call timeout to the time left of the 30 s budget, and keeps the 5 s connect, read and write timeouts of the clients; DNS is still not bounded. The size cap is enforced while reading (`readAtMost`), because OkHttp reports `-1` as the length of a body it unzips. | **favicon-display-name T16**, as far as each request gets timeouts of `min(5 s, time left)` and a watchdog disconnects it at the deadline; **favicon-display-name T19**, as far as the getter's only shared member is the watchdog executor (now the thread-safe `HttpClients`) | §4.4 |
| T6 | **A refused host** is `HttpResponse.Error(PRIVATE_ADDRESS)` (`"PrivateAddress"`), found as a `PrivateAddressException` anywhere in the exception's cause chain; `FaviconService` logs it like any other failed download and shows no message. In the app check it is an `IOException` like any other failed download: `AssetLinksUnavailable` with `Refusal.AppListUnavailable`, the existing "could not download the app list" error. | — | §4.4, §4.5 |
| T7 | **The app-list download is `downloadAssetLinks(clients, rpId)`** in the new `verification/AssetLinksDownload.kt`, which does not log, so it runs in JVM tests. It returns `Ok(json)` or `Failed(why, cause)`; a status other than 200, including a 3xx, is `Failed("HTTP ‹code›")`. `DigitalAssetLinks` takes `HttpClients` in its constructor and maps `Failed` to its existing exceptions and log lines. | — | §4.5 |
| T8 | **The asset exclusion** is `androidResources.ignoreAssetsPatterns += "!PublicSuffixDatabase.list"`. One task class `CheckNoPublicSuffixAsset`, two instances: `checkDevAssets` (the dev APK; `assembleDev` depends on it) and `checkReleaseAssets` (the release APK and the bundle's `base/` entry; `assembleRelease` and `bundleRelease` depend on it). Each writes `app/build/reports/‹task›.txt`. `OkHttpUsageTest` scans `src/main/java` for cookie and `topPrivateDomain` use. | — | §5.2 |
| T9 | **The dependency** is `com.squareup.okhttp3:okhttp` 5.5.1 in `gradle/libs.versions.toml`, so Dependabot updates it; `mockwebserver3` and `okhttp-tls` are test-only. The license list picks up `okhttp` and `okio` through AboutLibraries and their NOTICE files through the existing mechanism. No R8 rule is added. | — | §5.1, §5.3 |
| T10 | **The unit tests use no network:** the lookup and the proxy selector are injected into `HttpClients`, `configure` sets test socket and TLS factories, and the HTTPS tests run against a local MockWebServer with a test certificate (`TlsTestServer`). | — | §7 |
| T11 | **Documentation:** `TECHNICAL.md` *Security model* (the app-check bullet and *Site icons*) and *Third-party components* (OkHttp, Okio and why KeltKey uses OkHttp). README and the privacy texts are unchanged: KeltKey makes the same network accesses as before. | — | §6 |

## 1. Overview

KeltKey downloads three things, each only on the user's request: site icons, the picture named by a code's `image`
parameter, and the app list `assetlinks.json` of a site for the app check. All three go through OkHttp. For every
request and every redirect hop, the system proxy setting decides the connection rule (M4). Without a proxy, KeltKey
resolves the name itself, refuses it if any address is private (M1), and OkHttp connects only to the addresses
KeltKey checked. With a proxy, the proxy gets the host name. Icon and picture addresses must use port 443 (M2). The
other rules stay as they were (M3), and no text changes.

**Technology stack (locked):** the app's own (Kotlin, AGP 9.4.1, JVM unit tests with JUnit 4), plus OkHttp 5.5.1
with Okio, and MockWebServer 3 and `okhttp-tls` for the tests. No new permission, no schema change, no new string.

## 2. Files

| File | Change |
|---|---|
| `net/AddressPolicy.kt` (new) | M1's list (T1) |
| `net/CheckingDns.kt` (new) | `CheckingDns`, `PrivateAddressException` (T2) |
| `net/HttpClients.kt` (new) | the clients and the connection rule (T3, T4) |
| `favicon/OkHttpHttpsGetter.kt` (new) | one GET for the fetcher (T5, T6) |
| `favicon/UrlConnectionHttpsGetter.kt` | removed |
| `favicon/HttpsGetter.kt` | `PRIVATE_ADDRESS` (T6) |
| `favicon/UrlPolicy.kt` | port 443 only (M2) |
| `verification/AssetLinksDownload.kt` (new) | `downloadAssetLinks` (T7) |
| `verification/DigitalAssetLinks.kt` | downloads through `HttpClients`; `MAX_BODY` becomes `internal` (T7) |
| `AppContainer.kt` | one `HttpClients` for `OkHttpHttpsGetter` and `DigitalAssetLinks` |
| `app/build.gradle.kts` | the dependency, the asset exclusion and the two asset checks (T8, T9) |
| `gradle/libs.versions.toml` | `okhttp`, `okhttp-mockwebserver3`, `okhttp-tls` (T9) |
| tests under `app/src/test/java/app/keltkey/` | §7 |
| `TECHNICAL.md` | §6 |

Source paths without a prefix are under `app/src/main/java/app/keltkey/`.

## 3. The rules

### 3.1 Refused addresses (M1, T1)

| Family | Refused |
|---|---|
| IPv4 | `0.0.0.0/8`, `10/8`, `100.64/10` (CGNAT), `127/8`, `169.254/16`, `172.16/12`, `192.168/16`, `224/4` (multicast), `255.255.255.255` |
| IPv6 | `::`, `::1`, `fe80::/10`, `fec0::/10`, `fc00::/7`, `ff00::/8` |
| IPv4 in IPv6 | `::ffff:a.b.c.d` (mapped) and `::a.b.c.d` (compatible), when `a.b.c.d` is refused |

Every other address is allowed. One refused address among public ones refuses the name.

### 3.2 URL rules (M2, M3)

`UrlPolicy.allowed` applies to the first address and to every redirect hop of an icon or picture, and to every
icon link of a start page: `https`, no user-info, a host with a dot and no IP literal, and port 443 or no port.
`OtpAuthUri` ignores an `image` address that fails it, so *Code saved* offers no picture download for it. The
app-list URL is built from the rpId, which `RpIdValidator` has checked (a DNS name, not an IP address).

### 3.3 The connection rule (M4, T3)

| System proxy for the URI | Client | Name lookup | Target sent |
|---|---|---|---|
| none, `DIRECT`, an empty answer or an `IllegalArgumentException` | direct (`Proxy.NO_PROXY`) | `CheckingDns`: once, M1's check | the checked addresses only |
| HTTP proxy | that proxy | `Dns.SYSTEM`, for the proxy's own host name only | `CONNECT ‹host›:443` |
| SOCKS proxy | that proxy | none for the target | the host name |

The rule is chosen again for every redirect hop, because the next host can have another proxy setting.

## 4. Code

### 4.1 `AddressPolicy` (T1)

`internal object AddressPolicy { fun allowed(address: InetAddress): Boolean }` reads `address.address`: 4 bytes are
checked against the IPv4 rows of §3.1, 16 bytes against the IPv6 rows, where the first ten bytes zero and bytes 10–11
`ff ff` (mapped) or `00 00` (compatible) send the last four bytes to the IPv4 check. Any other length is refused.

### 4.2 `CheckingDns` (T2)

```kotlin
class CheckingDns(
    private val lookup: (String) -> List<InetAddress> = Dns.SYSTEM::lookup,
    private val allowed: (InetAddress) -> Boolean = AddressPolicy::allowed,
) : Dns
class PrivateAddressException(hostname: String) : UnknownHostException(hostname)
```

`lookup(hostname)` calls `lookup` once, throws `UnknownHostException` for an empty answer and
`PrivateAddressException` if any address is not allowed, and otherwise returns the answer. Only `lookup` is
overridden, so OkHttp's default `Dns.newCall` calls it synchronously. OkHttp builds its routes from exactly these
addresses on port 443; there is no second lookup for the same connection.

### 4.3 `HttpClients` (T3, T4)

```kotlin
class HttpClients(
    lookup: (String) -> List<InetAddress> = Dns.SYSTEM::lookup,
    private val proxies: () -> ProxySelector? = { ProxySelector.getDefault() },
    configure: OkHttpClient.Builder.() -> Unit = {},   // tests only
) {
    fun forUri(uri: URI): OkHttpClient
}
```

The base client:

| Setting | Value | Decision |
|---|---|---|
| `protocols` | `HTTP_1_1` only | M6 |
| `connectionSpecs` | one spec from `MODERN_TLS` with `allEnabledTlsVersions()` and `allEnabledCipherSuites()`: the platform's defaults; no `CLEARTEXT`, so an `http:` URL fails | M6 |
| `followRedirects`, `followSslRedirects` | `false`: the fetcher follows redirects and applies its rules to each hop; the app list follows none | M3 |
| `fastFallback` | `true` | M7 |
| `retryOnConnectionFailure` | OkHttp's default, `true`; OkHttp's `408` and `503` handling unchanged | M8 |
| connect, read, write timeouts | 5 s each | M3 |
| cookie jar, cache | OkHttp's defaults: no cookies, no cache | M3 |
| User-Agent | `GENERIC_USER_AGENT` by an interceptor on every request, and on CONNECT through the `proxyAuthenticator` | M3, T4 |
| connection pool, dispatcher | one each, shared by every client | M10 |

`AppContainer` creates one `HttpClients` and passes it to `OkHttpHttpsGetter` and `DigitalAssetLinks`. Nothing in
`net/` logs. The KDoc of `HttpClients` states the connection rule, every setting, and when OkHttp resends a request
and when it does not (M8).

### 4.4 `OkHttpHttpsGetter` (T5, T6)

`get(url, maxBytes, truncate, deadlineMillis)`:

1. If the deadline has passed, `Error(TIME_BUDGET)`.
2. If `UrlPolicy.allowed(url)` fails, or the URL cannot become an `HttpUrl`, `Error("NotAllowed")`.
3. `clients.forUri(url).newCall(GET url)`, with the call timeout set to the time left.
4. `200` reads on; `301`, `302`, `303`, `307`, `308` give `Redirect(Location)`; any other status gives
   `Status(code)` without reading the body.
5. Without `truncate`, a known `Content-Length` above `maxBytes` gives `TooLarge` before reading.
6. `readAtMost` reads the decoded body with the cap and the deadline: `Ok`, `TooLarge` or `Error(TIME_BUDGET)`.
7. An exception gives `Error(PRIVATE_ADDRESS)` if a `PrivateAddressException` is in its cause chain, else
   `Error(TIME_BUDGET)` once the deadline has passed, else `Error(‹simple class name›)`.

`FaviconFetcher` and `FaviconService` are unchanged: the fetcher still applies `UrlPolicy` and the redirect limit,
and asks the getter for every hop, so every hop gets the proxy choice and the address check again.

### 4.5 The app-list download (T6, T7)

`downloadAssetLinks(clients, rpId)` sends a GET for `https://‹rpId›/.well-known/assetlinks.json` through
`clients.forUri(…)`, without a call timeout of its own (the clients' 5 s timeouts apply). A status other than 200 is
`Failed("HTTP ‹code›", null)`. The body is read in 8 KiB chunks and is `Failed("body too large", null)` above
`DigitalAssetLinks.MAX_BODY` (256 KiB) of decoded bytes. An `IOException`, including `PrivateAddressException`, is
`Failed("fetch failed", e)`.

`DigitalAssetLinks.fetch` maps `Failed` without a cause to its existing `unavailable(…)` path and with a cause to
`AuthenticatorException(AssetLinksUnavailable, …, Refusal.AppListUnavailable(rpId))` after the existing WARN line.
Matching, the permission flow in `CallerVerifier` and the INFO line `DAL: ‹package› linked to ‹rpId›` are unchanged.

## 5. Build

### 5.1 Dependency (T9)

`gradle/libs.versions.toml`: `okhttp = "5.5.1"` and the libraries `okhttp`, `okhttp-mockwebserver3`, `okhttp-tls`.
`app/build.gradle.kts`: `implementation(libs.okhttp)`, `testImplementation(libs.okhttp.mockwebserver3)`,
`testImplementation(libs.okhttp.tls)`. OkHttp's Android artifact brings its `PlatformInitializer` through
`androidx.startup`; the app's manifest does not remove it (M10).

### 5.2 The Public Suffix List (M9, T8)

`androidResources { ignoreAssetsPatterns += "!PublicSuffixDatabase.list" }` leaves the asset out.
`CheckNoPublicSuffixAsset` opens every APK of its directory and, for `checkReleaseAssets`, the bundle, and fails with
"‹archive› contains ‹entry›: OkHttp's Public Suffix List must not be packaged." if `assets/PublicSuffixDatabase.list`
(in the bundle `base/assets/PublicSuffixDatabase.list`) is present; otherwise it reports "‹n› archives checked, none
contains assets/PublicSuffixDatabase.list". Unlike the no-logging scan, both checks run for every `LOGGING` value.

### 5.3 Licenses and R8 (T9)

AboutLibraries lists `com.squareup.okhttp3:okhttp` and `com.squareup.okio:okio` (Apache License 2.0), and their
NOTICE files are collected as before. The dev build without logging builds with R8 and passes `checkDevNoLogging`
without a new keep rule.

## 6. Documentation (T11)

- `TECHNICAL.md` *Security model*, *Site icons*: the URL rules with port 443, the connection rule with and without a
  proxy, M1's list in words, HTTP/1.1 and the platform's TLS settings, the certificate check against the host name,
  that a refused address counts as a failed download, and when OkHttp resends a request (M8). "There is no automatic
  retry" becomes "KeltKey itself does not retry".
- `TECHNICAL.md` *Security model*, the app-check bullet: the download follows the same proxy and address rule, with
  the same resends, and no redirect; a site whose name resolves to a private address gets the error for a list that
  cannot be downloaded.
- `TECHNICAL.md` *Third-party components*: OkHttp and Okio, their license, why KeltKey uses OkHttp (address pinning,
  against DNS rebinding), and that the Public Suffix List is left out and checked.

## 7. Testing (T10)

| Class | What it covers |
|---|---|
| `net/AddressPolicyTest` | every range of §3.1 and its boundaries, the mapped and compatible forms; public addresses allowed |
| `net/CheckingDnsTest` | private answers refused; one private address among public ones refuses the name; public answers unchanged and in order; an empty answer is an unknown host; one lookup per call |
| `net/HttpClientsTest` | no proxy, an empty answer or an `IllegalArgumentException` give the direct client with `CheckingDns`; a proxy gets the normal lookup, so the proxy host is not checked; the choice is made per request; every setting of §4.3; CONNECT carries the generic User-Agent, and a real `407` fails |
| `favicon/OkHttpHttpsGetterTest` | a private answer refused before any connection; only checked addresses connected, one lookup; the certificate checked against the host name; the User-Agent and no cookies; the decoded-size cap with gzip; the response mapping; `408` and `503` resent only to the checked address, a resend on a new connection checked again, a stale pooled connection retried only to the checked address; through an HTTP proxy the host name is sent and nothing is resolved; with `FaviconFetcher`, a redirect to a private host and to another port refused, and the proxy choice made per hop |
| `verification/AssetLinksDownloadTest` | the download with the generic User-Agent; a private site not contacted; no redirect followed, also after a resend; the size cap for plain and gzip bodies; through an HTTP proxy the host name is sent |
| `net/OkHttpUsageTest` | no app code uses cookies or `topPrivateDomain` (M9) |
| `favicon/UrlPolicyTest`, `favicon/FaviconFetcherTest`, `totp/OtpAuthUriTest` | port 443 only; a redirect to another port is never requested; an `image` address on `:8443` is ignored |

The gate: `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug` (no new lint baseline or
suppression) and `LOGGING=off ./gradlew --no-daemon assembleDev`, which runs `checkDevNoLogging` and `checkDevAssets`.

## 8. Device checks

The emulator cannot create passkeys or TOTP keys, so the checks of [device-test.md](device-test.md) (`TESTS.md`
checks 305–311) run on the maintainer's phone with the dev build with logging.
