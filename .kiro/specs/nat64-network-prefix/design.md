# KeltKey — Design: the network's NAT64 prefixes in the address rule

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [okhttp design](../okhttp/design.md) · [global-addresses-and-unlisted-origins design](../global-addresses-and-unlisted-origins/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M21**, its verified facts **F1–F8**, the points it
could not verify **U1–U5**, and the technical decisions of the spec's author **T1–T11**, which are proposals.
Decisions of earlier specs are always qualified with their spec folder name. In code comments the first citation is
qualified (`nat64-network-prefix M1`).

## 0. Decision log (authority)

### Maintainer decisions

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MUST | **An address inside any known NAT64 prefix is judged by the IPv4 address embedded at the RFC 6052 position for that prefix's length** (/32, /40, /48, /56, /64, /96); the host is refused when that IPv4 address is refused. Every prefix found is used. | **global-addresses-and-unlisted-origins M5** and **§3.7**, as far as KeltKey does not recognise a NAT64 prefix that an operator chose itself; **global-addresses-and-unlisted-origins M13** and **Requirement 7.2**, as far as `TECHNICAL.md` states that limit |
| M2 | MUST | **The spec `global-addresses-and-unlisted-origins` stays unchanged;** this spec overrules its stated limit (M1). | — |
| M3 | MAY | **Unit tests are enough;** the spec need not plan a device check and may rely on unit tests only. Device checks are not forbidden. | — |
| M4 | MAY | **How Android reports an empty `ipv4only.arpa` answer (U1) is settled by the existing emulator suite:** after the code step, the orchestrator runs *emulator-checks* with group G3, which downloads webauthn.io's site icon directly, without a proxy, on a GitHub runner's network, on a *build-apk* run of the pull request's branch. A failure of that download goes to the maintainer before the merge. No `TESTS.md` check and no `device-test.md` is added for it. | — |
| M5 | MAY | **A prefix only adds refusals:** an address the address rule refuses stays refused. | — |
| M6 | MAY | **The reserved bits are ignored** (byte 8 and the suffix) when the embedded IPv4 address is read. | — |
| M7 | MAY | **No prefix known: nothing more;** `64:ff9b::/96` and the other fixed forms are decoded as today. | — |
| M8 | MUST | **Both sources, and every check must pass to grant access:** the prefix Android reports for the active network (`LinkProperties.getNat64Prefix()`) and the prefixes of KeltKey's own `ipv4only.arpa` lookup (RFC 7050) through the system resolver. A host is allowed only when every check passes, the lookup's prefixes included. When one check refuses, the others are not needed. | **global-addresses-and-unlisted-origins Non-functional requirement 2**, as far as the address check makes no network request and uses no Android framework class; **okhttp T2**, as far as `CheckingDns` makes one lookup |
| M9 | MAY | **Only the active network's reported prefix** is read, not that of a VPN's underlying networks. | — |
| M10 | MAY | **Order and short cut:** first the checks without a lookup (the IANA blocks, the fixed forms, Android's prefix). When they refuse, the host is refused and the lookup is skipped; otherwise the `ipv4only.arpa` lookup runs and the host is checked against its prefixes. | — |
| M11 | MAY | **The lookup belongs to the host check of a direct connection;** a fully proxied download makes no lookup. Behind a proxy KeltKey does not resolve names; the proxy does. | — |
| M12 | MAY | **No cache in KeltKey;** the system resolver's per-network cache answers repeated lookups. | — |
| M13 | MAY | **At every name resolution of a direct connection** (the first host, each redirect, each resend), KeltKey reads Android's prefix and checks; if that does not refuse, it looks up `ipv4only.arpa` and checks against the prefixes found. The lookup is part of every host check; there is no state per download. | — |
| M14 | MAY | **A network change during a download changes nothing and aborts nothing.** | — |
| M15 | MAY | **A connection opened before a network change may be reused after it.** | — |
| M16 | MUST | **Fail closed:** when the prefixes cannot be determined, no connection is made for that host and the download fails. | — |
| M17 | MAY | **The `ipv4only.arpa` lookup asks for AAAA records with a lookup that returns the DNS result** (Android's `DnsResolver`). AAAA records: their prefixes are taken. NOERROR without an AAAA record (NODATA): no prefix, go on. Anything else (NXDOMAIN, a server failure, a timeout, no answer): the prefixes cannot be determined (M16). | — |
| M18 | MAY / MUST | **`ACCESS_NETWORK_STATE`** is declared and documented in `TECHNICAL.md` only (MAY), while KeltKey stores no network information; if it ever stores it, the privacy texts MUST mention it. | **global-addresses-and-unlisted-origins Non-functional requirement 3**, as far as no permission is added |
| M19 | MAY / MUST | **The privacy texts stay unchanged for the lookup** (MAY), while KeltKey persists no additional information; if it ever does, the privacy texts MUST describe it. | — |
| M20 | MUST | **One resolver:** one function acts as KeltKey's own resolver. It is called for every name KeltKey resolves for a download (site icons, code pictures, app lists) and returns the addresses the HTTPS library connects to. All logic and its order live in it: the name lookup, the address rule, Android's prefix, the `ipv4only.arpa` lookup. Callers only get a failure and do not download when it refuses or cannot decide. This is `CheckingDns`. | — |
| M21 | MAY | **The proxy decision stays in `HttpClients.forUri`;** callers do not look at it, and `CheckingDns` takes no proxy argument and is never called for a proxied connection. | — |

### Facts (verified)

| # | Fact | Source | Where |
|---|---|---|---|
| F1 | **`DnsResolver`'s API returns the DNS result.** `query(Network?, String, nsType, flags, Executor, CancellationSignal?, Callback<? super List<InetAddress>>)` exists since API 29; a `null` network is "the default network". `Callback.onAnswer(answer, rcode)` is "invoked when the answer to a query was successfully parsed", `rcode` being "the response code in the DNS response". `onError(DnsException)` carries `ERROR_PARSE` (the response cannot be parsed) or `ERROR_SYSTEM` ("an error sending the query", cause an `ErrnoException`). `getInstance()` is deprecated since API 37.0 in favour of `DnsResolver(Context, Looper)`, which exists only from API 37.0 or with SDK extension 22; KeltKey's minSdk is 34. | `android-stubs-src.jar` and `data/api-versions.xml` of platform `android-37.1` | §4.3 |
| F2 | **How the framework hands a result over** (Android 14). `query` sends the query; an `ErrnoException` on sending gives `onError(ERROR_SYSTEM)`. An `ErrnoException` when reading the result gives `onError(ERROR_SYSTEM)`. Otherwise the response is parsed, and only records of the asked type are kept: with no address and an rcode other than 0 the callback gets `onAnswer(empty list, rcode)`; with no address and a parse error, `onError(ERROR_PARSE)`; else `onAnswer(addresses, rcode)`. So NODATA arrives as `onAnswer(empty list, 0)` and NXDOMAIN as `onAnswer(empty list, 3)`. The reply is watched on the main looper (`Looper.getMainLooper().getQueue()`), and the callback is passed to the given executor from there; after a cancel through the `CancellationSignal`, no callback runs. `getInstance()` returns one shared instance; a `null` network is the process's DNS network (`NetworkUtils.getDnsNetwork()`). | AOSP `packages/modules/Connectivity` `framework/src/android/net/DnsResolver.java`, as mirrored by LineageOS (`LineageOS/android_packages_modules_Connectivity`, branch `lineage-21.0`, Android 14) | §4.3 |
| F3 | **How the system resolver ends a query** (Android 13). A response with NOERROR or NXDOMAIN is returned with its rcode. A response with SERVFAIL, NOTIMP or REFUSED makes the resolver try the next server; when no server gives another answer, the query ends with an errno (`ETIMEDOUT`), as does a timeout, a network with no DNS server (`ESRCH`) and a failed Private DNS query without fallback. An errno reaches the framework as the `ErrnoException` of F2. A cached response is returned with its rcode; `FLAG_EMPTY` uses the cache. The raw-query path (`ResNSendHandler`) synthesises no AAAA record. | AOSP `packages/modules/DnsResolver` `DnsProxyListener.cpp` (`ResNSendHandler::run`) and `res_send.cpp` (`res_nsend`, `send_dg`), as mirrored by LineageOS (`LineageOS/android_packages_modules_DnsResolver`, branch `lineage-20.0`, Android 13; the mirror has no later branch) | §4.3 |
| F4 | **OkHttp calls `CheckingDns.lookup` synchronously, and the call timeout cannot end it.** A `Dns` that overrides only `lookup` gets the default `newCall`, a `LookupDnsCall`; `RouteSelector` then calls `dns.lookup(host)` directly on the thread that runs the call. The call timeout calls `RealCall.cancel()`, which cancels the exchange and the connect plans and does not interrupt that thread. OkHttp's own `AndroidDns` calls `DnsResolver` with a direct executor (`Executor { it.run() }`) and treats a `SecurityException` thrown by the call itself (no `INTERNET` permission, or network policy) as a failure, because then no callback comes. | OkHttp 5.5.1 sources: `Dns.kt`, `internal/dns/LookupDnsCall.kt`, `internal/connection/RouteSelector.kt`, `internal/connection/RealCall.kt`, `android/AndroidDns.kt` | §4.3, §5.1 |
| F5 | **`ACCESS_NETWORK_STATE` is needed to read the reported prefix and is a normal permission.** `ConnectivityManager.getActiveNetwork()` and `getLinkProperties(Network)` each "Requires `ACCESS_NETWORK_STATE`". `getActiveNetwork()` returns `null` when there is no default network or it is blocked for the caller; `getLinkProperties` returns `null` for an unknown network. `LinkProperties.getNat64Prefix()` (API 30) needs no permission of its own and returns "the NAT64 prefix in use on this link, if any", or `null`; `setNat64Prefix` supports only 96-bit prefixes. `IpPrefix` gives `getRawAddress()` and `getPrefixLength()`. The permission's protection level is `0x1000`, *normal* with the *instant* flag, so Android grants it at install without asking. KeltKey's manifest declares only `INTERNET`, `CAMERA` and `POST_NOTIFICATIONS`. | `android-stubs-src.jar`, `data/annotations.zip` (`RequiresPermission`), `data/api-versions.xml` and the framework `AndroidManifest.xml` in `android.jar` (`aapt2 dump xmltree`) of `android-37.1`; `app/src/main/AndroidManifest.xml` | §4.2 |
| F6 | **No caller treats a refused host differently from another failed download, except for a log label.** `OkHttpHttpsGetter.get` maps a `PrivateAddressException` in the cause chain to `"PrivateAddress"`, a passed deadline to `"TimeBudget"`, and every other exception to its simple class name; `FaviconFetcher` records that label as the attempt's reason and goes on with the next source, as for any failure, and `FaviconService` logs the reasons. `downloadAssetLinks` turns every `IOException` into `Failed("fetch failed", e)`; `DigitalAssetLinks` logs it at WARN with the exception and refuses with `Refusal.AppListUnavailable`. Downloads run on `Dispatchers.IO` (`HttpsGetter`, `FaviconService`, `DigitalAssetLinks.appEntries`). | `favicon/OkHttpHttpsGetter.kt`, `favicon/FaviconFetcher.kt`, `favicon/FaviconService.kt`, `favicon/HttpsGetter.kt`, `verification/AssetLinksDownload.kt`, `verification/DigitalAssetLinks.kt` | §5.3 |
| F7 | **Where the old limit is stated.** `TECHNICAL.md` *Security model › Site icons*: "(global-addresses-and-unlisted-origins M1–M5)", "KeltKey looks the name up once" and "A NAT64 prefix that a network operator chose itself is not recognised, …". The KDoc of `AddressPolicy`: "A NAT64 prefix that an operator chose itself is not recognised (M5)."; the KDoc of `CheckingDns` ("resolves the host once and refuses it …") and the *No proxy* bullet of `HttpClients` describe the rule as `AddressPolicy` alone. The spec `global-addresses-and-unlisted-origins` states the limit in M5, M13, §3.7, Requirement 7.2 and its *Out of scope*, and stays unchanged (M2). `README.md`, `TESTS.md`, `ROADMAP.md`, the other code comments and the tests do not state it. | `grep` over the worktree | §7 |
| F8 | **Group G3 downloads webauthn.io's icon without a proxy.** G3 runs on API 37 only. Its steps 4 and 11 download the icon; step 11 passes only when the log has one line `Favicon refresh: webauthn.io from ‹source›` and the icon appears in the detail header. A failed download logs `Favicon refresh: none for webauthn.io: ‹source›@‹host›: ‹reason›, …`, and step 11 fails. No script of the suite sets a proxy. | `.github/workflows/emulator-checks/g3.py` (`step4`, `step11`), `favicon/FaviconService.kt`, `TECHNICAL.md` *Emulator checks on GitHub* | §8.1 |

### Not verified

| # | Point | Why not, and the source used | Consequence |
|---|---|---|---|
| U1 | That the resolver on a device of API 34 or newer behaves as F2 and F3 say, above all that NODATA arrives as `onAnswer(empty list, 0)`. | The resolver is a Mainline module updated apart from the platform. The sources read are Android 14 (framework part) and Android 13 (native part) of a mirror; no AOSP source of a newer module and no emulator are in this environment. | If NODATA arrived otherwise, every download without a proxy on a network without DNS64 would fail. Settled by the G3 run of M4 (§8.1). |
| U2 | That the DNS a GitHub runner's emulator uses has no DNS64, so it answers the AAAA query for `ipv4only.arpa` with NODATA. | No runner, no DNS tool and no outside DNS in this environment. | If that DNS had DNS64, G3 would pass with a found prefix, and the NODATA path of U1 would not be shown. The pull request names this (task 8). |
| U3 | That the framework's `resNetworkQuery` sends its query through the native raw-query path of F3. | From memory of AOSP `libnetd_client`; not in the mirrors read. | None for the results: every outcome other than `onAnswer` with rcode 0 fails closed (§4.3). |
| U4 | That `ipv4only.arpa` has only the A records `192.0.0.170` and `192.0.0.171` and no AAAA record, so a DNS without DNS64 answers NODATA. | RFC 7050 §2.2 and RFC 8880, from memory; not re-read here. | Background for M17 and U2. |
| U5 | How long Android takes, after joining a network, to report its prefix; and that Android's own name lookup synthesises AAAA records with it. | From memory of AOSP. | A name resolution in that time is checked without the reported prefix; the lookup still covers a network whose DNS64 answers it. |

### Technical decisions (proposals of the spec's author)

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **`Nat64Prefix`** is an immutable, pure type of an RFC 6052 length with `contains` and `embeddedIpv4` at the positions of §3.1. | — | §3 |
| T2 | **Prefixes from an `ipv4only.arpa` answer:** each AAAA record gives a prefix of every length at whose position it holds `192.0.0.170` or `192.0.0.171`; every such prefix is used, since each only adds refusals. An AAAA record that holds neither at any position means the prefixes cannot be determined (M16). | — | §3.3 |
| T3 | **The reported prefix:** a 16-byte address with an RFC 6052 length is a prefix; no prefix (`null`) is none; any other length, no active network, no link properties, or an exception means the prefixes cannot be determined (M16). | — | §4.2 |
| T4 | **The lookup** is `DnsResolver.getInstance().query(null, "ipv4only.arpa", TYPE_AAAA, FLAG_EMPTY, direct executor, CancellationSignal, callback)`. `null` is the DNS network, the one `Dns.SYSTEM` resolves the host on (F2). `query` rather than `rawQuery`, because it already parses the response and keeps the rcode (F2). `getInstance()`, because the constructor needs API 37 (F1). | — | §4.3 |
| T5 | **The wait** for the callback is at most 5 s (`LOOKUP_WAIT_MS`, the clients' connect and read timeout), because OkHttp's call timeout cannot end it (F4); past it the query is cancelled and the prefixes cannot be determined. An interrupt also fails closed and keeps the thread's interrupt flag. | — | §4.1, §4.3 |
| T6 | **`CheckingDns(nat64, lookup, allowed)`** runs the order of §5.1, keeps no state, and judges an embedded IPv4 address with its own `allowed` rule. An exception from a source counts as "cannot be determined". | **okhttp T2**, as far as `CheckingDns` takes `(lookup, allowed)` | §5.1 |
| T7 | **Failures the callers see:** a host refused by a known prefix gets the existing `PrivateAddressException`, so an icon or picture attempt keeps the label `PrivateAddress` (okhttp T6). **`Nat64UnknownException`** extends `UnknownHostException`, as `PrivateAddressException` does, so it fits OkHttp's `Dns` contract and every caller handles it as an ordinary failed download without a code change (F6). | — | §5.2, §5.3 |
| T8 | **`HttpClients` takes a required `nat64: Nat64Sources`**, passed to its `CheckingDns`; `AppContainer` passes `AndroidNat64Sources(appContext)`, tests a fake. No default, so production code cannot leave it out. | — | §5.3 |
| T9 | **Logs and data:** nothing in `net/` logs, as today. A failure's message is the host and a fixed reason with at most an rcode or error code; no prefix, answer or network information is logged or stored. No new dependency, database schema, stored setting, notification channel or user-visible string. | — | §6.1 |
| T10 | **Unit tests for the logic** (M3): the pure parts, `CheckingDns`, `HttpClients` and both downloads run on the JVM with a fake of `Nat64Sources`; `AndroidNat64Sources`, `AppContainer` and the manifest are covered by the build and lint, with no new lint baseline or suppressed lint check. The acceptance criteria check this design's choice of the MAY decisions M5, M10, M11 and M13 and bind nobody beyond it. | — | §8 |
| T11 | **Documentation:** `TECHNICAL.md` *Security model* (*Site icons*, the app-check bullet, a bullet on the permission) and *Specs*; the KDoc of `AddressPolicy`, `CheckingDns` and `HttpClients`. | — | §7 |

## 1. Overview

`CheckingDns`, the OkHttp `Dns` of every direct connection, already resolves the host and refuses it when the
address rule (`AddressPolicy`) refuses any address. It gets two more checks inside its `lookup`: the prefix Android
reports for the active network, and the prefixes that KeltKey's AAAA query for `ipv4only.arpa` shows. An IPv6
address inside a known prefix is refused when its embedded IPv4 address is refused. The checks run in the order of
M10 at every name resolution (M13). When a source cannot give an answer, the lookup throws `Nat64UnknownException`,
so OkHttp gets no address and the download fails (M16). `HttpClients` hands the sources to `CheckingDns`; the proxy
choice in `forUri`, the callers, their errors and their log lines stay as they are (M20, M21, F6).

**Technology stack (locked):** the app's own: Kotlin, OkHttp 5.5.1, Android `ConnectivityManager`, `LinkProperties`
and `DnsResolver` (API 29–30; minSdk 34), JVM unit tests with JUnit 4. No new dependency. One new permission,
`ACCESS_NETWORK_STATE` (M18).

## 2. Files

| File | Change |
|---|---|
| `net/Nat64.kt` (new) | `Nat64Prefix`, `Nat64Answer`, `Nat64Sources`, `Nat64UnknownException`, `reportedAnswer`, `ipv4OnlyAnswer`, `ipv4OnlyError`, `awaitAnswer`, `LOOKUP_WAIT_MS` (§3, §4.1, §5.2); pure, no Android class |
| `net/AndroidNat64Sources.kt` (new) | the Android implementation of `Nat64Sources` (§4.2, §4.3) |
| `net/CheckingDns.kt` | constructor and order (§5.1); KDoc |
| `net/HttpClients.kt` | the parameter `nat64` (§5.3); KDoc |
| `net/AddressPolicy.kt` | KDoc only (§7) |
| `AppContainer.kt` | `HttpClients(AndroidNat64Sources(appContext))` |
| `AndroidManifest.xml` | `<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />` |
| `test/.../net/Nat64PrefixTest.kt`, `Nat64AnswersTest.kt`, `FakeNat64.kt` (new) | §8 |
| `test/.../net/CheckingDnsTest.kt`, `HttpClientsTest.kt`, `TlsTestServer.kt` | the new parameter; the cases of §8 |
| `test/.../favicon/OkHttpHttpsGetterTest.kt`, `test/.../verification/AssetLinksDownloadTest.kt` | the cases of §8 |
| `TECHNICAL.md` | §7 |

`OkHttpHttpsGetter`, `FaviconFetcher`, `FaviconService`, `downloadAssetLinks`, `DigitalAssetLinks`, `TESTS.md`, the
privacy texts and every string stay unchanged.

## 3. Prefixes (M1, M5, M6, T1, T2)

### 3.1 RFC 6052 positions

Bytes count from 0 in the 16-byte address. Byte 8 (bits 64–71) is the reserved "u" octet; it and the suffix are not
read (M6).

| Length | Prefix bytes | Embedded IPv4 address, in order |
|---|---|---|
| /32 | 0–3 | 4, 5, 6, 7 |
| /40 | 0–4 | 5, 6, 7, 9 |
| /48 | 0–5 | 6, 7, 9, 10 |
| /56 | 0–6 | 7, 9, 10, 11 |
| /64 | 0–7 | 9, 10, 11, 12 |
| /96 | 0–11 | 12, 13, 14, 15 |

### 3.2 `Nat64Prefix` (T1)

```kotlin
/** A NAT64 prefix of an RFC 6052 length (nat64-network-prefix T1). Immutable; no I/O. */
class Nat64Prefix private constructor(private val bytes: ByteArray, val length: Int) {
    /** True when [address] is 16 bytes and its first [length] bits equal the prefix's. */
    fun contains(address: ByteArray): Boolean
    /** A new 4-byte array: the bytes of [address] at the positions of §3.1 for [length]. Only for an address [contains] accepts. */
    fun embeddedIpv4(address: ByteArray): ByteArray
    // equals, hashCode and toString over (bytes, length)
    companion object {
        val LENGTHS = listOf(32, 40, 48, 56, 64, 96)
        /** Null when [address] is not 16 bytes or [length] is not in [LENGTHS]. Copies [address] and clears the bits beyond [length]. */
        fun of(address: ByteArray, length: Int): Nat64Prefix?
    }
}
```

### 3.3 Prefixes from an `ipv4only.arpa` answer (T2)

`192.0.0.170` is `c0 00 00 aa` and `192.0.0.171` is `c0 00 00 ab` (RFC 7050 §2.2). For each 16-byte address of the
answer and each length of `LENGTHS`, when the 4 bytes at that length's position (§3.1) are one of the two, the prefix
`Nat64Prefix.of(address, length)` is found. An address with a well-known address at several positions gives a prefix
for each. A 4-byte address is skipped: Java turns an IPv4-mapped AAAA record into an `Inet4Address`, and the address
rule already judges the mapped form. The result is the distinct prefixes, in the order found.

### 3.4 What a prefix does to the rule

For a 16-byte address that a known prefix contains, the embedded IPv4 address (as `InetAddress.getByAddress(bytes)`,
no lookup) is judged by the same rule `CheckingDns` applies to every address (`allowed`, `AddressPolicy::allowed` in
production); refused gives a refused host (M1). The address rule has already been applied to every address, so its
refusals stay (M5), and with no known prefix nothing changes (M7). Consequences:

- A prefix equal to `64:ff9b::/96` gives the same results as the fixed form.
- A prefix shorter than /96 that contains `64:ff9b::/96`, for example `64:ff9b::/64`, also decodes a
  well-known-prefix address at its own position: `64:ff9b::808:808` embeds `0.0.0.8` at the /64 position and is
  refused, although the fixed form allows it (M1).
- A prefix inside `fc00::/7` or `64:ff9b:1::/48` refuses nothing new; the address rule refuses every address in it.

## 4. The sources (M8, M9, M12, M17, T2–T5)

### 4.1 Pure API (`net/Nat64.kt`)

```kotlin
/** What one source says about the network's NAT64 prefixes (nat64-network-prefix M8). */
sealed interface Nat64Answer {
    /** The prefixes; empty when the source knows of none (M7). */
    class Prefixes(val prefixes: List<Nat64Prefix>) : Nat64Answer
    /** The prefixes cannot be determined (M16); [reason] is fixed text with at most an rcode or error code (T9). */
    class Unknown(val reason: String) : Nat64Answer
}

/** The two sources of known prefixes (M8). Each call asks again (M12, M13); implementations keep no state. */
interface Nat64Sources {
    /** The prefix Android reports for the active network (M9). No network request. */
    fun reported(): Nat64Answer
    /** KeltKey's AAAA query for ipv4only.arpa (M17). Blocking, at most LOOKUP_WAIT_MS. */
    fun found(): Nat64Answer
}

/** No prefix ([rawAddress] null) → empty; a 16-byte address with an RFC 6052 [length] → that prefix; else Unknown (T3). */
internal fun reportedAnswer(rawAddress: ByteArray?, length: Int): Nat64Answer

/** One `onAnswer` of the ipv4only.arpa query (M17, T2). */
internal fun ipv4OnlyAnswer(addresses: List<InetAddress>, rcode: Int): Nat64Answer

/** One `onError` of the ipv4only.arpa query: always Unknown, naming [code] (M17). */
internal fun ipv4OnlyError(code: Int): Nat64Answer

/** Starts a query, which delivers at most one answer and returns its cancel action, and waits at most [waitMs] (T5). */
internal fun awaitAnswer(waitMs: Long, start: (deliver: (Nat64Answer) -> Unit) -> () -> Unit): Nat64Answer

internal const val LOOKUP_WAIT_MS = 5_000L
```

`ipv4OnlyAnswer(addresses, rcode)`:

| Input | Result |
|---|---|
| `rcode` ≠ 0 (server failure 2, NXDOMAIN 3, refused 5, any other), with or without addresses | `Unknown("ipv4only.arpa rcode ‹rcode›")` |
| `rcode` 0, no 16-byte address (NODATA) | `Prefixes(empty)` |
| `rcode` 0, every 16-byte address gives at least one prefix (§3.3) | `Prefixes(the distinct prefixes)` |
| `rcode` 0, some 16-byte address gives none | `Unknown("ipv4only.arpa AAAA without a well-known address")` |

`ipv4OnlyError(code)` gives `Unknown("ipv4only.arpa error ‹code›")` for `ERROR_PARSE` (0), `ERROR_SYSTEM` (1) and any
other code. The codes are passed as plain `Int`s, so `Nat64.kt` uses no Android class.

`awaitAnswer` keeps the answer in an `ArrayBlockingQueue` of capacity 1 that `deliver` fills with `offer`, so a
second answer is dropped and `deliver` never blocks the resolver's thread. It waits with `poll(waitMs)`. A
`RuntimeException` from `start` gives `Unknown("ipv4only.arpa ‹simple class name›")`. No answer within `waitMs` calls
the cancel action and gives `Unknown("ipv4only.arpa no answer")`. An `InterruptedException` calls the cancel action,
sets the thread's interrupt flag again and gives `Unknown("ipv4only.arpa interrupted")`. An exception of the cancel
action is ignored. An answer delivered inside `start` is returned at once.

### 4.2 The reported prefix (`AndroidNat64Sources.reported`, T3)

```kotlin
class AndroidNat64Sources(context: Context) : Nat64Sources
```

It takes `context.getSystemService(ConnectivityManager::class.java)` once. `reported()`:

1. no `ConnectivityManager` → `Unknown("no connectivity service")`;
2. `activeNetwork` null → `Unknown("no active network")`;
3. `getLinkProperties(network)` null → `Unknown("no link properties")`;
4. otherwise `reportedAnswer(lp.nat64Prefix?.rawAddress, lp.nat64Prefix?.prefixLength ?: 0)`.

A `RuntimeException` of any of these calls (for example a `SecurityException`) gives
`Unknown("reported prefix ‹simple class name›")`. These are calls to a system service, with no network request (F5).
When a VPN is on, the active network is the VPN's, and no underlying network is read (M9). The class holds only the
`ConnectivityManager` and the `DnsResolver` and stores nothing (M18).

### 4.3 The `ipv4only.arpa` lookup (`AndroidNat64Sources.found`, T4, T5)

```kotlin
override fun found(): Nat64Answer = awaitAnswer(LOOKUP_WAIT_MS) { deliver ->
    val signal = CancellationSignal()
    resolver.query(
        null, "ipv4only.arpa", DnsResolver.TYPE_AAAA, DnsResolver.FLAG_EMPTY, Executor { it.run() }, signal,
        object : DnsResolver.Callback<List<InetAddress>> {
            override fun onAnswer(answer: List<InetAddress>, rcode: Int) = deliver(ipv4OnlyAnswer(answer, rcode))
            override fun onError(error: DnsResolver.DnsException) = deliver(ipv4OnlyError(error.code))
        },
    )
    signal::cancel
}
```

`resolver` is `DnsResolver.getInstance()`, taken once, under `@Suppress("DEPRECATION")` with a comment that the
replacement constructor needs API 37 or SDK extension 22 (F1). `FLAG_EMPTY` keeps the resolver's cache (M12, F3).

How the callback is awaited: OkHttp calls `CheckingDns.lookup` on the thread that runs the call (F4), and that
thread waits in `awaitAnswer`. The resolver watches for the reply on the main looper and runs the callback through
the direct executor from there (F2), where `deliver` only offers to the queue; downloads never run on the main thread
(F6), so the wait never blocks its own reply. The call timeout cannot end the wait (F4), so the wait has its own
limit of 5 s. A download can therefore run up to 5 s past its call timeout per name resolution, as it already can
during the host's own lookup through `Dns.SYSTEM`; when the call was cancelled meanwhile, OkHttp fails it after
`lookup` returns. A `SecurityException` thrown by `query` itself, as OkHttp's `AndroidDns` expects (F4), is a throw
of `start` and fails closed.

The results, by the paths of F2 and F3:

| DNS result | Delivered as | `found()` |
|---|---|---|
| AAAA records (DNS64) | `onAnswer(addresses, 0)` | their prefixes (§3.3) |
| NODATA | `onAnswer(empty, 0)` | no prefix |
| NXDOMAIN | `onAnswer(empty, 3)` | `Unknown` |
| server failure, not implemented, refused | the next server, finally `onError(ERROR_SYSTEM)`; or `onAnswer(…, rcode)` | `Unknown` |
| timeout, no DNS server, failed Private DNS | `onError(ERROR_SYSTEM)` | `Unknown` |
| unparsable response | `onError(ERROR_PARSE)` | `Unknown` |
| no callback within 5 s | — | `Unknown`, query cancelled |

Every outcome other than `onAnswer` with rcode 0 fails closed, whichever of these paths a newer resolver uses (U1,
U3).

## 5. The resolver and its callers (M8, M10, M11, M13, M16, M20, M21, T6–T8)

### 5.1 `CheckingDns` (T6)

```kotlin
class CheckingDns(
    private val nat64: Nat64Sources,
    private val lookup: (String) -> List<InetAddress> = Dns.SYSTEM::lookup,
    private val allowed: (InetAddress) -> Boolean = AddressPolicy::allowed,
) : Dns
```

`lookup(hostname)`, in this order:

1. `addresses = lookup(hostname)`; an empty answer throws `UnknownHostException(hostname)`, as today.
2. When any address fails `allowed`, throw `PrivateAddressException(hostname)`; no source is asked (M8, M10).
3. `nat64.reported()`. `Unknown`, or an exception of the call, throws `Nat64UnknownException(hostname, reason)`, and
   no lookup is made. When an address lies in a reported prefix whose embedded IPv4 address fails `allowed` (§3.4),
   throw `PrivateAddressException(hostname)`; no lookup is made (M10).
4. `nat64.found()`, handled the same way.
5. Return `addresses`, unchanged and in order.

Nothing is kept between calls (M12, M13), so each name resolution asks both sources again, and concurrent calls are
independent. `allowed` stays a constructor argument, with no global switch or shared state (§10).

### 5.2 `Nat64UnknownException` (T7)

```kotlin
/** The network's NAT64 prefixes cannot be determined for [hostname]; no connection was made (nat64-network-prefix M16). */
class Nat64UnknownException(hostname: String, reason: String) : UnknownHostException("$hostname: $reason")
```

It is not a `PrivateAddressException`, so the favicon label `PrivateAddress` stays reserved for a refused host.

### 5.3 `HttpClients`, `AppContainer` and the callers (T8)

```kotlin
class HttpClients(
    nat64: Nat64Sources,
    lookup: (String) -> List<InetAddress> = Dns.SYSTEM::lookup,
    private val proxies: () -> ProxySelector? = { ProxySelector.getDefault() },
    configure: OkHttpClient.Builder.() -> Unit = {},
)
```

The direct client gets `CheckingDns(nat64, lookup)`; everything else in `HttpClients`, `forUri` included, is
unchanged (M21). A proxied client keeps `Dns.SYSTEM`, so KeltKey resolves neither the host nor `ipv4only.arpa` for it
(M11). `AppContainer` builds `HttpClients(AndroidNat64Sources(appContext))`.

The callers are unchanged (F6, M20). A host refused by a known prefix gives `PrivateAddressException`, handled as
today. A `Nat64UnknownException` gives, for an icon or picture, the attempt reason `Nat64UnknownException` (or
`TimeBudget` when the deadline passed meanwhile), and the next source is tried, which resolves and checks again; for
the app list, `Failed("fetch failed", e)`, the existing WARN line of `DigitalAssetLinks` with the exception, and the
error for a list that cannot be downloaded.

## 6. Error handling, validation, invariants, edge cases

### 6.1 Failures

| Operation | Failure | Recoverable? | Caller receives | Log |
|---|---|---|---|---|
| `Nat64Prefix.of` | not 16 bytes, length not RFC 6052 | — | `null` | none |
| `reportedAnswer`, `ipv4OnlyAnswer`, `ipv4OnlyError` | none (total) | — | an answer | none |
| `AndroidNat64Sources.reported` | no service, no active network, no link properties, other length, an exception | yes, at the next name resolution | `Unknown` | none |
| `AndroidNat64Sources.found` | rcode ≠ 0, AAAA without a well-known address, `onError`, a throw of `query`, no answer in 5 s, interrupt | yes, at the next name resolution | `Unknown` | none |
| `CheckingDns.lookup` | the host's lookup fails or is empty | as today | `UnknownHostException` | as today |
| `CheckingDns.lookup` | a check refuses | at the next download | `PrivateAddressException` | as today (`PrivateAddress`; `DAL:` WARN) |
| `CheckingDns.lookup` | a source gives `Unknown` or throws | at the next name resolution | `Nat64UnknownException` | the caller's existing line: the favicon INFO outcome with the class name; the `DAL:` WARN with the exception |

Nothing in `net/` logs (T9). The reasons name no prefix, address or network.

### 6.2 External input

- **The reported prefix** (an `IpPrefix` from the system service): optional. When present, it must have a 16-byte
  raw address and a length in `LENGTHS`; otherwise the prefixes cannot be determined (T3).
- **The `ipv4only.arpa` answer** (from the network's DNS): the rcode must be 0; any number of addresses; each 16-byte
  address must hold a well-known address at an RFC 6052 position, otherwise the prefixes cannot be determined (T2).
  Nothing of it is connected to, stored or logged. A lying DNS server can only add prefixes, and so only refusals
  (M5), or fail the download (M16).
- **The host's addresses** (from DNS): checked by the address rule as before, then against each known prefix.

### 6.3 Invariants and their owners

- *A direct connection goes only to addresses that passed every check:* `CheckingDns`, because OkHttp connects only
  to the addresses its `Dns` returns (okhttp M4) and the direct client is the only client with `CheckingDns`.
- *Fail closed:* `CheckingDns`, which throws before it returns any address whenever a source gives `Unknown` or
  throws, so no implementation of `Nat64Sources` can open a gap by throwing.
- *The order and the short cut (M10):* `CheckingDns.lookup` alone (M20).
- *The proxy choice:* `HttpClients.forUri` alone (M21).
- *Correct decoding:* `Nat64Prefix`, `reportedAnswer` and `ipv4OnlyAnswer`, which are pure and unit-tested.
- *Nothing is stored (M18, M19):* `AndroidNat64Sources` holds no state but its two system objects.

### 6.4 Edge cases

- **A home router whose DNS does not answer the AAAA query properly** (no answer, NXDOMAIN, a server failure): every
  name resolution of a direct connection fails, so every download without a proxy fails (M16, M17). A router that
  forwards the query, or answers NODATA itself, works.
- **A host with only IPv4 addresses:** both sources are still asked (M13), and a failed lookup fails its download.
- **No network:** the host's own lookup fails first, as today, and no source is asked.
- **The network changes between the two sources or during a download:** each source answers for the network active
  when it is asked, and every check must pass; nothing is aborted (M14), and a pooled connection may be reused (M15).
- **A pooled connection** makes no name resolution, so no check runs for it; its addresses were checked when it was
  opened. A redirect or resend on a new connection resolves and checks again (M13).
- **A failed check is not retried by OkHttp:** the direct client has one route choice (`NO_PROXY`), so the call
  fails; the caller's next attempt resolves and checks again.
- **A VPN:** the VPN's reported prefix and the VPN's DNS (M9).
- **Both sources give the same prefix, or a DNS64 uses several:** each known prefix applies (M1).
- **A prefix inside `64:ff9b:1::/48`:** the whole /48 stays refused (global-addresses-and-unlisted-origins M3), so
  the `TECHNICAL.md` sentence on such networks stays true.
- **A /32 or /40 prefix that also covers native IPv6 hosts** (a misconfigured network): such a host is judged by the
  bits at the IPv4 position and may be refused.
- **A prefix neither source shows** (U5, or a DNS64 that does not answer for `ipv4only.arpa`): not recognised;
  documented (§7).
- **The main thread:** downloads never resolve on it (F6); if one did, its own reply could not arrive (F2), and the
  wait limit would end it after 5 s with a failure.

## 7. Documentation (M1, M2, M16, M18, T11)

`TECHNICAL.md` *Security model › Site icons*:

- Replace "(global-addresses-and-unlisted-origins M1–M5)" by "(global-addresses-and-unlisted-origins M1–M4,
  nat64-network-prefix M1)".
- After the sentence ending "a Teredo address (`2001::/32`) is refused when its server or its client address is
  refused.", add: "KeltKey also recognises the network's own NAT64 prefixes, of any RFC 6052 length (/32, /40, /48,
  /56, /64 or /96): the prefix Android reports for the active network, and the prefixes that the network's DNS shows
  in its answer to KeltKey's query for the AAAA records of `ipv4only.arpa` (RFC 7050). An address inside such a prefix
  is refused when the IPv4 address it embeds at the RFC 6052 position for that length is refused. KeltKey checks at
  every lookup of a name, a redirect's included: first the rule above and the prefix Android reports, and only when
  they allow the name, the `ipv4only.arpa` query. When KeltKey cannot determine the prefixes, for example without an
  active network, or when the `ipv4only.arpa` query gets neither AAAA records nor an empty answer within 5 seconds
  (name not found, server failure, no answer), it makes no connection and the download fails. On a network whose DNS
  server, for example a home router's, does not answer that query, every download without a proxy therefore fails."
- Replace "A NAT64 prefix that a network operator chose itself is not recognised, so an address in it is allowed
  whatever IPv4 address it embeds: an operator that uses its own NAT64 prefix runs its own DNS64 service and is
  responsible for DNS rebinding protection there." by "A NAT64 prefix that Android does not report and that the
  `ipv4only.arpa` answer does not show is not recognised."
- In "**With an HTTP or SOCKS proxy**, KeltKey neither looks up nor checks the name", add after "the name": ", and
  makes no `ipv4only.arpa` query".

`TECHNICAL.md` *Security model*, app-check bullet: after "a site whose name resolves to an address the address rule
refuses (see *Site icons*) gets the error for a list that cannot be downloaded", add ", and so does a site for which
KeltKey cannot determine the network's NAT64 prefixes".

`TECHNICAL.md` *Security model*, a bullet after the one on the camera permission: "**Network state permission.**
KeltKey declares `ACCESS_NETWORK_STATE`, which Android grants at install without asking, only to read the NAT64
prefix Android reports for the active network when it checks a name for a download without a proxy (see *Site
icons*). KeltKey stores and logs neither the prefix nor any other network information." (M18)

`TECHNICAL.md` *Specs*: a last row `| — | The network's NAT64 prefixes in the address rule | `nat64-network-prefix` |`.

KDoc: `AddressPolicy` replaces "A NAT64 prefix that an operator chose itself is not recognised (M5)." by "The
network's own NAT64 prefixes are applied by [CheckingDns] (nat64-network-prefix M1)."; `CheckingDns` describes the
order of §5.1 and its failures; the *No proxy* bullet of `HttpClients` names the two sources and
`Nat64UnknownException`.

The privacy texts (`app_privacy_*`, `README.md` *Privacy*) stay unchanged (M18, M19), and so does `TESTS.md` (M4).
The spec folder `global-addresses-and-unlisted-origins` is not edited (M2).

## 8. Testing (M3, M4, T10)

All tests of this change are JVM unit tests. `FakeNat64(reported, found)` answers each call with its current answer
(default `Prefixes(empty)`), may instead throw, and counts the calls of each source; `TlsTestServer.clients` takes it
as a parameter, by default a new `FakeNat64()`.

| Test | Cases |
|---|---|
| `net/Nat64PrefixTest` (new) | each length of `LENGTHS` accepted; 0, 31, 33, 72, 128 and a 4-byte address give `null`; the bits beyond the length are cleared (`2a02:db8:64::ffff` /96 equals `2a02:db8:64::` /96); changing the input array after `of` changes nothing. For each row of *Prefixes per length*: `contains` is true for the prefix's first and last address and false for the address just below the first and just above the last; `embeddedIpv4` gives `10.0.0.1` and `8.8.8.8` for the two columns. M6: with /48, `2a02:db8:48:a00:ff00:100::` (byte 8 = `ff`) gives `10.0.0.1`; with /32, `2a02:db8:a00:1::1` (suffix not zero) gives `10.0.0.1`. |
| `net/Nat64AnswersTest` (new) | `ipv4OnlyAnswer`, rcode 0: each row of *Answers per length*, as the four records `[192.0.0.170, 192.0.0.171, ‹AAAA .170›, ‹AAAA .171›]`, gives exactly that prefix; the records of two rows together give both prefixes; `64:ff9b::c000:aa` gives `64:ff9b::/96`; `2a02:db8:c000:aa::c000:aa` gives the /32 and the /96 prefix; an empty list and a list of only `192.0.0.170` give `Prefixes(empty)`; `2a02:db8:64::1` gives `Unknown`. The rcodes 2, 3, 5 and 4 with an empty list, and rcode 2 with a valid AAAA record, give `Unknown`. `ipv4OnlyError` with 0 (`ERROR_PARSE`), 1 (`ERROR_SYSTEM`) and 7 gives `Unknown`. `reportedAnswer`: `null` gives `Prefixes(empty)`; each RFC 6052 length gives that prefix; 72 and a 4-byte address give `Unknown`. `awaitAnswer` with 100 ms: an answer from another thread after 10 ms is returned; an answer inside `start` is returned; no answer gives `Unknown` and the cancel action ran once; a `start` that throws `SecurityException` gives `Unknown`; an interrupted waiting thread gives `Unknown` with its interrupt flag set; a second answer is dropped and does not block. |
| `net/CheckingDnsTest` | the existing cases, with `FakeNat64()`. For each row of *Prefixes per length*, once as `reported` and once as `found`: the public A record `93.184.215.14` plus the `10.0.0.1` address is refused with `PrivateAddressException`; plus the `8.8.8.8` address, both are returned unchanged and in order. Order and short cut: `10.0.0.1` is refused with both counters at 0; a refusing reported /96 leaves `found` at 0; with both allowing, each counter is 1 after one lookup and 2 after a second. `reported` `Unknown` gives `Nat64UnknownException` with `found` at 0; `found` `Unknown` gives `Nat64UnknownException`; a source that throws `IllegalStateException` gives `Nat64UnknownException`; `Nat64UnknownException` is not a `PrivateAddressException`, and its message starts with the host. `64:ff9b::/64` as `found` refuses `64:ff9b::808:808` (M1). M5: `fd00:64::/96` refuses `fd00:64::808:808`. |
| `net/HttpClientsTest` | the existing cases with `FakeNat64()`; the direct client's `dns` is a `CheckingDns`. With `TlsTestServer`, a `FakeNat64` whose `reported` is `2a02:db8:64::/96`, and a name resolving to `2a02:db8:64::a00:1`: the call fails with `PrivateAddressException` in the cause chain and no endpoint; resolving to `2a02:db8:64::808:808`: a response. |
| `favicon/OkHttpHttpsGetterTest` | with `found` `2a02:db8:64::/96`, an image host resolving to `2a02:db8:64::a00:1` gives the attempt `PrivateAddress` and no endpoint; with `found` `Unknown`, the attempt `Nat64UnknownException` and no endpoint; a redirect from `a.example.com` to `b.example.com` gives two calls of each source; with a system proxy, a request asks neither source. |
| `verification/AssetLinksDownloadTest` | with `reported` `2a02:db8:64::/96` and `rp.example.com` resolving to `2a02:db8:64::a00:1`: `Failed("fetch failed", …)` with `PrivateAddressException` in the cause chain, no endpoint, no request; with `found` `Unknown`: `Failed("fetch failed", …)` with `Nat64UnknownException` in the cause chain, no endpoint, no request. |

`AndroidNat64Sources`, `AppContainer` and the manifest use Android classes, which JVM unit tests cannot run; the
build and lint cover them (lint's `MissingPermission` reports a missing declaration).

**Prefixes per length** (`10.0.0.1` = `0a 00 00 01`, `8.8.8.8` = `08 08 08 08`, at the positions of §3.1; none of
these prefixes lies in a block the address rule refuses):

| Prefix | Embeds `10.0.0.1`: refused | Embeds `8.8.8.8`: allowed |
|---|---|---|
| `2a02:db8::/32` | `2a02:db8:a00:1::` | `2a02:db8:808:808::` |
| `2a02:db8:100::/40` | `2a02:db8:10a:0:1::` | `2a02:db8:108:808:8::` |
| `2a02:db8:48::/48` | `2a02:db8:48:a00:0:100::` | `2a02:db8:48:808:8:800::` |
| `2a02:db8:56:5600::/56` | `2a02:db8:56:560a:0:1::` | `2a02:db8:56:5608:8:808::` |
| `2a02:db8:64:64::/64` | `2a02:db8:64:64:a:0:100:0` | `2a02:db8:64:64:8:808:800:0` |
| `2a02:db8:64::/96` | `2a02:db8:64::a00:1` | `2a02:db8:64::808:808` |

**Answers per length** (the AAAA records a DNS64 with that prefix gives for `ipv4only.arpa`; each holds a
well-known address at the position of its own length only):

| Prefix | With `192.0.0.170` | With `192.0.0.171` |
|---|---|---|
| `2a02:db8::/32` | `2a02:db8:c000:aa::` | `2a02:db8:c000:ab::` |
| `2a02:db8:100::/40` | `2a02:db8:1c0:0:aa::` | `2a02:db8:1c0:0:ab::` |
| `2a02:db8:48::/48` | `2a02:db8:48:c000:0:aa00::` | `2a02:db8:48:c000:0:ab00::` |
| `2a02:db8:56:5600::/56` | `2a02:db8:56:56c0:0:aa::` | `2a02:db8:56:56c0:0:ab::` |
| `2a02:db8:64:64::/64` | `2a02:db8:64:64:c0:0:aa00:0` | `2a02:db8:64:64:c0:0:ab00:0` |
| `2a02:db8:64::/96` | `2a02:db8:64::c000:aa` | `2a02:db8:64::c000:ab` |

### 8.1 How Android reports an empty answer (M4)

The unit tests cannot show how Android's resolver hands over NODATA on a device (U1). M4 settles it with the existing
suite, and nothing is added to it, to `TESTS.md` or to a `device-test.md`:

1. After the code step (tasks 1 to 8), the orchestrator starts a manual *build-apk* run of the pull request's branch
   with the four boxes that *emulator-checks* needs (`TECHNICAL.md` *Emulator checks on GitHub*).
2. The orchestrator then starts *emulator-checks* on that branch with that run's number, with G3 and API 37 ticked
   and the other groups unticked. G3 runs on API 37 only (F8).
3. G3 downloads webauthn.io's icon without a proxy in steps 4 and 11. When NODATA arrives as `onAnswer` with rcode 0
   (U1), or the runner's DNS has DNS64 (U2), the download succeeds and step 11 passes. When Android hands NODATA over
   in another way, `CheckingDns` throws `Nat64UnknownException`, the log has
   `Favicon refresh: none for webauthn.io: …: Nat64UnknownException`, and step 11 fails (F8).
4. A failure of that download goes to the maintainer before the merge (M4); so does a `site unavailable` result,
   which shows nothing about U1 (proposal). Both go with the job's evidence artifact. The change is not merged until the maintainer has decided.

Whether the runner's DNS has DNS64 is not known (U2); the pull request says so.

## 9. Gate

With `export ANDROID_HOME=/projects/sandbox/.android-sdk ANDROID_USER_HOME=/projects/sandbox/.android
GRADLE_USER_HOME=/projects/sandbox/.gradle; unset APPLICATION_ID`:

```sh
./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug
LOGGING=off ./gradlew --no-daemon assembleDev
./gradlew --no-daemon assembleInsecure testInsecureUnitTest lintInsecure
```

## 10. Future extension, not part of this change, no requirement

Local icon and app-list downloads might one day be allowed for one approved name only: only that exact name may
resolve to a local address, and every other host, redirect targets included, stays under the strict rule. Like the
proxy, it would be selected in `HttpClients` and handed to `CheckingDns` as a constructor argument (the rule and the
approved name). The only consequence for this change: the address rule stays a constructor argument of
`CheckingDns` (`allowed`), with no global switch or shared state.
