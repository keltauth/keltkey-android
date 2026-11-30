# Requirements: downloads through OkHttp, no private-network hosts

Related: [design](design.md) · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [i18n rules](../../steering/keltkey-i18n.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md)

## Introduction

Before this change, KeltKey's site-icon, code-picture and app-list (`assetlinks.json`) downloads could reach hosts in
the local network: a host name that resolves to a private address was contacted, and icon and picture addresses
could name any port. After this change, all three downloads go through OkHttp. Without a proxy, KeltKey resolves the
name once, refuses it if any of its addresses is private, and connects only to the addresses it checked. With a
system proxy, the proxy receives the host name. Icon and picture addresses must use port 443. The other download
rules, the confirmations and every text stay as they were.

The maintainer's decisions are recorded in the [design's decision log](design.md#0-decision-log-authority), which is
the authority.

## Glossary

- **Download:** an HTTPS request for a site icon (including the site's start page and its icon links), for the
  picture of a code's `image` parameter, or for a site's app list `assetlinks.json` in the app check.
- **Hop:** the first address of a download or one of its redirects.
- **Private address:** an address in the list of design §3.1 (M1).
- **Checking lookup:** `CheckingDns`, KeltKey's name lookup for connections without a proxy (T2).
- **Direct connection:** a hop for which the system proxy setting names no proxy (M4).

## Requirements

### Requirement 1: No private-network hosts

1. WHEN a download makes a direct connection, THE app SHALL resolve the host name once and SHALL refuse it, before
   any connection, if any resolved address is a private address (M1, T1, T2).
2. WHEN the name is not refused, THE app SHALL connect only to the addresses it checked, with no second lookup for
   that connection, and SHALL check the certificate and send TLS SNI for the host name (M4).
3. A refused host SHALL count as a failed download: an icon or picture download logs `PrivateAddress` and shows no
   message; an app check shows the existing error for an app list that cannot be downloaded (M3, T6).
4. No new string SHALL be added (M3).

### Requirement 2: Ports

1. Every hop of an icon or picture download SHALL use port 443, explicit or implied; another port SHALL be refused
   like an address that breaks the other URL rules, and a redirect to it SHALL never be requested (M2).
2. An `image` address with another port SHALL be ignored, so *Code saved* offers no picture download for it (M2).

### Requirement 3: The connection rule

1. THE app SHALL choose the connection rule for every request and every redirect hop from the system proxy setting
   (`ProxySelector`) (M4, T3).
2. WHEN no proxy is configured for the hop, THE app SHALL use the checking lookup (R1).
3. WHEN an HTTP or SOCKS proxy is configured for the hop, THE app SHALL connect through it and send the host name, and
   SHALL neither resolve nor check the target, nor check the proxy's own address (M4).

### Requirement 4: OkHttp

1. Every download SHALL go through OkHttp with the settings of design §4.3: HTTP/1.1 only, the platform's TLS versions
   and cipher suites, no cleartext, no automatic redirects, Happy Eyeballs, OkHttp's automatic resends, one shared
   connection pool, no cookies, no cache, 5 s connect, read and write timeouts, and the generic User-Agent on every
   request and on CONNECT (M5–M8, M10, T3, T4).
2. A resend SHALL go to the same URL under the same connection rule, and without a proxy only to checked addresses
   (M8).
3. THE icon and picture downloads SHALL keep their 30 s budget as OkHttp's call timeout and their size caps on the
   decoded body (M3, T5).
4. THE app-list download SHALL follow no redirect and SHALL read at most 256 KiB of decoded body (M3, T7).
5. OkHttp's `androidx.startup` initializer SHALL stay in the merged manifest (M10).

### Requirement 5: The Public Suffix List

1. THE APK and the bundle SHALL NOT contain OkHttp's `PublicSuffixDatabase.list` (M9, T8).
2. `checkDevAssets` (with `assembleDev`) and `checkReleaseAssets` (with `assembleRelease` and `bundleRelease`) SHALL
   fail a build that packages it, for every `LOGGING` value (M9, T8).
3. `OkHttpUsageTest` SHALL fail when app code uses cookies or `topPrivateDomain` (M9).

### Requirement 6: Dependencies and licenses

1. OkHttp SHALL be declared in `gradle/libs.versions.toml`; its test artifacts SHALL be test-only (T9).
2. THE license list SHALL include `com.squareup.okhttp3:okhttp` and `com.squareup.okio:okio` (T9).

### Requirement 7: Documentation and gate

1. `TECHNICAL.md` SHALL be updated per design §6; README and the privacy texts SHALL stay unchanged (T11).
2. The gate of design §7 SHALL pass, with no new lint baseline or suppression.

## Acceptance criteria

1. `AddressPolicyTest`, `CheckingDnsTest`, `HttpClientsTest`, `OkHttpHttpsGetterTest`, `AssetLinksDownloadTest`,
   `OkHttpUsageTest`, `UrlPolicyTest`, `FaviconFetcherTest`, `OtpAuthUriTest`, `LicenseDataTest` and `LicensesTest`
   pass, without network access.
2. `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug` passes.
3. `LOGGING=off ./gradlew --no-daemon assembleDev` passes; `checkDevNoLogging` reports 0 `android.util.Log` calls,
   and `checkDevAssets` passes.
4. The dev APK contains no `PublicSuffixDatabase` entry.
5. On the phone, checks 305–309 and 311 pass; check 310 (behind an HTTP proxy) is in `device-test.md` and `TESTS.md`
   with its result.

## Out of scope

- Address ranges outside M1's list, for example `240.0.0.0/4`, `198.18.0.0/15`, `192.0.0.0/24` and NAT64
  `64:ff9b::/96`.
- Checking the target or the proxy's own address when a proxy is configured (M4).
- HTTP/2 and OkHttp's `MODERN_TLS` selection (M6).
- Any change to when a download happens, its confirmations, the privacy policy or other texts (M3).
