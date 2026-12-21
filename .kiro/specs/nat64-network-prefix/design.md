# KeltKey — Design: the network's NAT64 prefix in the address rule

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [global-addresses-and-unlisted-origins design](../global-addresses-and-unlisted-origins/design.md) · [okhttp design](../okhttp/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M18**, its technical decisions **T1–T8**, its open
questions **Q1–Q3**. Decisions of earlier specs are always qualified with their spec folder name. In code comments
the first citation is qualified (`nat64-network-prefix M1`).

## 0. Decision log (authority)

### Maintainer decisions

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MUST | **When a download starts and the network has NAT64 prefixes, an address inside any of them is judged by the IPv4 address embedded at the RFC 6052 position for that prefix's length (/32, /40, /48, /56, /64 or /96), and the host is refused when that IPv4 address is refused.** Every prefix from either source of M9 is used. | **global-addresses-and-unlisted-origins M5** and **§3.7**, as far as a NAT64 prefix that a network operator chose itself is not recognised; **global-addresses-and-unlisted-origins Requirement 7.2**, as far as `TECHNICAL.md` states that limit |
| M2 | MUST | **The documentation describes the new behaviour:** `TECHNICAL.md` *Security model* and *Site icons*, and the code comments that state the old limit. | **global-addresses-and-unlisted-origins M13**, as far as `TECHNICAL.md` carries the limit of its M5 |
| M3 | MUST | **The NAT64 prefix that Android reports for the active network is read at the beginning of a download.** | — |
| M4 | MAY | **The reported prefix is read once, at the beginning of each download, and nothing more.** A network change during a download changes nothing for the prefix read at its start; no download is aborted because of a network change; the next download reads it again. | — |
| M5 | MAY | **No prefix: nothing more to do.** When neither source gives a prefix, the Well-Known Prefix `64:ff9b::/96` and the other fixed forms are still decoded as today. | — |
| M6 | MAY | **Unit tests are enough; this change has no device check.** | — |
| M7 | MAY | **A prefix only adds refusals.** An address in a prefix whose embedded IPv4 address is allowed is decided by the existing address rule, so nothing it refuses becomes allowed (for example a prefix inside `fc00::/7` or `64:ff9b:1::/48` stays refused). | — |
| M8 | MAY | **Reserved bits are ignored.** The IPv4 address is read at its RFC 6052 position also when byte 8 (bits 64–71) or the suffix after the IPv4 address is not zero. | — |
| M9 | MAY | **Both sources.** The prefixes are (1) the prefix Android reports for the active network (`LinkProperties.getNat64Prefix()`, which needs `android.permission.ACCESS_NETWORK_STATE`) and (2) the prefixes that KeltKey's own lookup of `ipv4only.arpa` through the system resolver shows (RFC 7050). An address is decoded with every prefix from either source. | — |
| M10 | MAY / MUST | **The permission `ACCESS_NETWORK_STATE`.** While KeltKey stores none of the network information it reads, it MAY declare the permission and document it in `TECHNICAL.md` only, with no change of the privacy texts. If KeltKey ever stores this information, the privacy texts (`app_privacy_*` in every language) MUST mention it. | — |
| M11 | MAY | **Order and short cut.** First the checks that need no lookup: the IANA blocks, the fixed embedded forms and the prefix Android reports. When they refuse the host, it is refused and the `ipv4only.arpa` lookup is skipped. Only when they allow it does the lookup run, and the host is then also checked against the prefixes it shows. | — |
| M12 | MAY | **The `ipv4only.arpa` lookup belongs to the checking lookup of a direct connection.** A hop that goes through an HTTP or SOCKS proxy makes no `ipv4only.arpa` lookup, so a download whose hops all go through a proxy makes none. | — |
| M13 | MAY | **No cache in KeltKey.** The system resolver's per-network cache answers repeated `ipv4only.arpa` lookups. | — |
| M14 | MUST | **Fail closed.** When the network's NAT64 prefixes cannot be determined, no connection is made for the host whose check needed them, the download ends, and it counts as a failed download. | — |
| M15 | MAY | **Failures of the `ipv4only.arpa` lookup.** An `UnknownHostException` of that lookup means "no prefix found"; any other exception of it fails the download (M14). | — |
| M16 | MAY / MUST | **The privacy texts and the `ipv4only.arpa` lookup.** While KeltKey persists no additional information (no stored prefix, lookup result or network information), the privacy texts MAY stay unchanged, and `TECHNICAL.md` documents the lookup. If KeltKey ever stores such information, the privacy texts (`app_privacy_*` in every language) MUST describe it. | — |
| M17 | MUST | **Spec `global-addresses-and-unlisted-origins` stays unchanged.** Its statements of the old limit are overruled by M1 and M2 of this spec, not edited. | — |
| M18 | MAY | **A connection opened before a network change may be reused after it** by a download whose client is the same (the same reported prefix or none, or the same proxy); its address was checked when it was opened. | — |

### Open questions for the maintainer

**Q1. How often the `ipv4only.arpa` lookup runs within a download.** M11 and M12 put the lookup into the checking
lookup of a direct connection, after the checks that need no lookup. A site-icon download can have several such
lookups (`favicon.ico`, the start page, up to three icon links, the parent domain, and the redirect hops of each),
and OkHttp looks a host up again for a new route after a `408` or `503` resend.

- **(a) In every checking lookup whose first checks pass** (this design, §5.1). No state per download for the lookup,
  so the direct client depends only on the reported prefix, and pooled connections are reused across downloads as
  today. Each host is checked against the prefixes that the resolver shows at the moment of that host's own lookup,
  also after a network change during the download. Cost: one `ipv4only.arpa` lookup per checked host lookup instead
  of one per download; the resolver's cache answers all but the first on a network (M13). A transient failure of
  one of them, which M15 counts as "no prefix found", affects only that host.
- **(b) Once per download, in its first checking lookup whose first checks pass;** later lookups of the download
  reuse that result. At most one `ipv4only.arpa` lookup per download. Cost: a result that M15 counted as "no prefix
  found" holds for the rest of the download, and so do prefixes of a network the phone has left; each download needs
  its own `Dns` instance holding the result, so OkHttp no longer reuses a pooled connection across downloads (OkHttp
  compares the `Dns` instance when it picks a pooled connection), and the per-prefix client cache of T5 is replaced
  by one direct client per download.

**Q2. A failed read of the reported prefix in a download through a proxy.** M3 reads the reported prefix at the
beginning of every download, and M14 ends the download when it cannot be determined. A proxied hop does not use the
prefix (global-addresses-and-unlisted-origins M6), and since M12 a proxied download makes no `ipv4only.arpa` lookup.

- **(a) A failed read fails every download, proxied or not** (this design, §5.1). One rule for every download kind
  and proxy setting; the read fails only when a `ConnectivityManager` call throws or Android reports a length that
  is not an RFC 6052 length (§4.3), which a normal phone with the permission declared does not do. Cost: a proxied
  download that could have run fails in that case.
- **(b) The download starts, and a failed read fails it at its first direct checking lookup;** proxied hops run.
  M3 still holds (the read happens at the beginning). Cost: one more state of `Download` ("prefix unknown"), and a
  download can then end after some of its proxied hops, which makes the results of mixed proxy settings (PAC)
  harder to predict.

**Q3. A prefix that Android's resolver synthesises with before `LinkProperties` reports it.** From memory, and not
checked against an AOSP tag or commit (this spec was written without access to the AOSP sources): Android's
resolver (`packages/modules/DnsResolver`) can find a network's prefix by its own RFC 7050 query
(`Dns64Configuration`), which bypasses Private DNS, and synthesises AAAA records with it on the phone as soon as it
has it; the prefix reaches the network's `LinkProperties` afterwards, through a callback to the Connectivity
service (`ConnectivityService.handleNat64PrefixEvent`). A prefix announced in the router advertisement (PREF64,
RFC 8781) is in `LinkProperties` before the resolver uses it. So there may be a short time, after an IPv6-only
network connects, in which the phone synthesises `‹prefix›::a00:1` while `LinkProperties` reports no prefix. In that
time KeltKey's own lookup finds the prefix when the network's DNS64 answers it (Private DNS off or opportunistic),
but not under Private DNS in strict mode on a network with a DNS64 and no PREF64, because the phone does not
synthesise `ipv4only.arpa` (§4.1). A download that starts in that time is decided without the prefix.

- **(a) Accept the window and document it** in `TECHNICAL.md` *Site icons*: shortly after the phone joins such a
  network, a download may not recognise its NAT64 prefix. No further code; the gap stays open for that time.
- **(b) Also read the reported prefix again in every checking lookup of a direct connection**, in addition to the
  read at the beginning (M3), and decode with both. The window shrinks to the time until Android reports the prefix,
  measured at each host's lookup instead of at the download's start. Cost: one more `ConnectivityManager` query per
  checked host lookup; the direct client can no longer be chosen by the reported prefix alone, so T5 changes; M4
  ("nothing more") is then not followed. The window does not close completely.

### Technical decisions

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **`Nat64Prefix` is a pure value type** in `net/`: 16 bytes with every bit beyond the length cleared, and the length, accepted only for the RFC 6052 lengths. It knows whether an address is inside it and where its embedded IPv4 address is. | — | §3.1 |
| T2 | **`AddressPolicy.allowed(address, prefixes: Set<Nat64Prefix> = emptySet())`** refuses an address inside a prefix of `prefixes` whose embedded IPv4 address the IPv4 rule refuses, and otherwise applies today's rule; with no prefix it is exactly today's rule, so every existing test and caller is unchanged. | — | §3.2 |
| T3 | **Two pure readers and two thin sources.** `reportedNat64Prefix(rawAddress, length)` maps what Android reports; `nat64PrefixesIn(answer)` reads the prefixes of an `ipv4only.arpa` answer. `ActiveNetworkPrefixReader` (Android) asks `ConnectivityManager` at each call and keeps nothing; `discoverNat64Prefixes(lookup)` makes the one lookup through the same `lookup` that the direct clients use. | — | §4 |
| T4 | **A download is a `Download` of `HttpClients`.** `HttpClients.startDownload()` reads the reported prefix once (M3) and returns a `Download` that holds it; `Download.clientFor(uri)` applies today's proxy rule and returns the direct client of that prefix. `forUri` is removed. | **okhttp T3**, as far as `HttpClients` has exactly one direct client and `forUri(uri)` returns it | §5.1 |
| T5 | **One direct client per reported prefix.** The client for "no reported prefix" is built once; a client per reported prefix is built once and cached, at most 16. Each client's `CheckingDns` applies M11: its reported prefix first, then the `ipv4only.arpa` lookup. Clients share the base client's pool. | **okhttp T3**, as far as there is exactly one direct client | §5.2 |
| T6 | **The favicon pipeline gets one session per run.** `HttpsGetter.open()` returns an `HttpsSession` over one `Download`; `FaviconFetcher` opens it when a `fetch` or `fetchImage` run starts. A `get` that ends with `Error(NAT64_UNKNOWN)` ends the run. | — | §5.3 |
| T7 | **Results and logs when the prefixes cannot be determined:** one exception, `Nat64UnknownException`, for both sources. An icon or picture run returns `NotFound` with one `Nat64Unknown` attempt; an app-list download returns `Failed("nat64 unknown", e)`, which the app check shows as a list that cannot be downloaded. No new string and no new log line: the existing favicon outcome line and `DAL:` WARN line carry the result. The prefixes and the network are never logged or stored. | — | §5.3, §5.4, §6.1 |
| T8 | **Unit tests** cover `Nat64Prefix`, both pure readers, the discovery with a fake lookup, `AddressPolicy`, `CheckingDns`, `HttpClients` with a fake reader and a fake discovery, `FaviconFetcher`, `OkHttpHttpsGetter` and `downloadAssetLinks`. `ActiveNetworkPrefixReader` depends on Android classes and is covered by the build and lint; there is no device check (M6). | — | §8 |

## 1. Overview

The address rule gets an optional second input: NAT64 prefixes, from two sources (M9). At the beginning of each
download, `HttpClients.startDownload()` reads the prefix Android reports for the active network (M3) and returns a
`Download` whose direct client has a `CheckingDns` for that prefix. For each host lookup of a direct connection,
`CheckingDns` first applies the IANA blocks, the fixed embedded forms and the reported prefix; when they refuse the
host, it is refused at once. Only when they allow it does `CheckingDns` look up `ipv4only.arpa` through the same
resolver and check the host's addresses against the prefixes that answer shows (M11, M12). A prefix only adds
refusals (M7); with no prefix from either source every result is today's (M5). When the prefixes cannot be
determined, the download ends as a failed download (M14, M15). The favicon pipeline and the app-list download start
one `Download` each.

**Technology stack (locked):** the app's own: Kotlin, AGP 9.5.3, OkHttp 5.5.1 (`Dns.SYSTEM` for every lookup), JVM
unit tests with JUnit 4, and the Android framework's `ConnectivityManager`, `Network`, `LinkProperties` and
`IpPrefix` (public API since API 30; KeltKey's minSdk is 34). One new permission, `ACCESS_NETWORK_STATE` (M10). No
new dependency, string, database schema, stored setting or notification channel.

## 2. Files

| File | Change |
|---|---|
| `net/Nat64Prefix.kt` | new: `Nat64Prefix` (T1, §3.1), `Nat64UnknownException` |
| `net/Nat64Sources.kt` | new: `Nat64PrefixReader`, `reportedNat64Prefix`, `nat64PrefixesIn`, `discoverNat64Prefixes` (T3, §4); no Android imports |
| `net/ActiveNetworkPrefixReader.kt` | new: the Android reader (T3, §4.3) |
| `net/AddressPolicy.kt` | `allowed(address, prefixes)` (T2, §3.2); KDoc |
| `net/CheckingDns.kt` | the order of M11 with a reported prefix and a discovery (§5.2); KDoc |
| `net/HttpClients.kt` | constructor parameters `reported` and `discover`, `startDownload()`, `Download`, the per-prefix clients (T4, T5, §5.1, §5.2); `forUri` removed; KDoc |
| `favicon/HttpsGetter.kt` | `HttpsGetter.open()`, `HttpsSession`, `NAT64_UNKNOWN` (T6) |
| `favicon/OkHttpHttpsGetter.kt` | the session over a `Download`; `Nat64UnknownException` in the cause chain gives `NAT64_UNKNOWN` (§5.3); KDoc |
| `favicon/FaviconFetcher.kt` | one session per run; the run ends at `Nat64Unknown` (§5.3) |
| `verification/AssetLinksDownload.kt` | one `Download` per call; `Failed("nat64 unknown", …)` (§5.4); KDoc |
| `verification/DigitalAssetLinks.kt` | KDoc only |
| `AppContainer.kt` | `HttpClients(reported = ActiveNetworkPrefixReader(appContext))` |
| `app/src/main/AndroidManifest.xml` | `<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />` |
| tests under `app/src/test/java/app/keltkey/` | §8; `net/TlsTestServer.clients` takes `reported` (default `Nat64PrefixReader.NONE`) and `discover` (default `{ emptySet() }`) |
| `TECHNICAL.md` | §7 |

Source paths without a prefix are under `app/src/main/java/app/keltkey/`. `UrlPolicy`, `FaviconService`, `AppCheck`,
the activities, every `values*/strings.xml` (M16), the blocks of global-addresses-and-unlisted-origins §3.2–§3.4 and
the spec folder `global-addresses-and-unlisted-origins` (M17) are unchanged.

## 3. The address rule with prefixes (M1, M7, M8, T1, T2)

### 3.1 RFC 6052 positions (T1)

Byte numbers count from 0 in the 16-byte address. Byte 8 (bits 64–71) is the reserved "u" octet; it and the suffix
are not read (M8).

| Length | Prefix bytes | Embedded IPv4 address, in order |
|---|---|---|
| /32 | 0–3 | 4, 5, 6, 7 |
| /40 | 0–4 | 5, 6, 7, 9 |
| /48 | 0–5 | 6, 7, 9, 10 |
| /56 | 0–6 | 7, 9, 10, 11 |
| /64 | 0–7 | 9, 10, 11, 12 |
| /96 | 0–11 | 12, 13, 14, 15 |

```kotlin
/** A NAT64 prefix of an RFC 6052 length (nat64-network-prefix T1). Pure; no I/O. */
class Nat64Prefix private constructor(private val bytes: ByteArray, val length: Int) {
    /** True when [address] is 16 bytes and its first [length] bits equal the prefix. */
    fun contains(address: ByteArray): Boolean
    /** The 4 bytes at the positions of §3.1 for [length]; only for an address that [contains] accepts. */
    fun embeddedIpv4(address: ByteArray): ByteArray
    // equals and hashCode over (masked bytes, length), so a prefix can key the client cache (T5)
    companion object {
        val LENGTHS = listOf(32, 40, 48, 56, 64, 96)
        /** Null when [address] is not 16 bytes or [length] is not in [LENGTHS]; the bits beyond [length] are cleared. */
        fun of(address: ByteArray, length: Int): Nat64Prefix?
        /** The 4 bytes of [address] at the positions of §3.1 for [length]; [address] is 16 bytes, [length] in [LENGTHS]. */
        fun ipv4At(address: ByteArray, length: Int): ByteArray
    }
}

/** The network's NAT64 prefixes cannot be determined (nat64-network-prefix M14). */
class Nat64UnknownException(cause: Throwable? = null) : IOException(null, cause)
```

`of` copies its input, so a caller cannot change a prefix afterwards; `embeddedIpv4` and `ipv4At` return a new
array. `embeddedIpv4(a)` is `ipv4At(a, length)`. `Nat64UnknownException` is a plain `IOException`, not an
`UnknownHostException`, so no caller mistakes it for a name that does not resolve.

### 3.2 `AddressPolicy.allowed(address, prefixes)` (T2)

For a 16-byte address: for each prefix of `prefixes` that contains it, the embedded IPv4 address is read; when the
IPv4 rule refuses any of them, the address is refused (M1). Otherwise the existing IPv6 rule decides (embedded forms
first, then the blocks), M7. For an address no prefix contains, a 4-byte address, or an empty set, the existing rule
decides unchanged. `allowed` stays total: it never throws and does no I/O.

Consequences: a prefix equal to `64:ff9b::/96` gives the same results as today. A prefix shorter than /96 that
contains `64:ff9b::/96` (for example `64:ff9b::/64`) decodes a Well-Known-Prefix address at its own RFC 6052
position (M1) and refuses it when that reading is refused: `64:ff9b::808:808` embeds `0.0.0.8` at the /64 position
and is refused, although today's rule allows it. A prefix inside `fc00::/7` or `64:ff9b:1::/48` refuses every
address in it, as today (M7). A prefix inside 6to4 `2002::/16` or Teredo `2001::/32` refuses an address when either
the RFC 6052 IPv4 address or the form's own embedded addresses are refused (M7).

## 4. The two sources (M3, M9, M10, M13, M15, T3)

### 4.1 Where the AAAA records of a download come from

`Dns.SYSTEM.lookup` is `InetAddress.getAllByName`, which on Android goes through the system resolver
(`getaddrinfo`) of the app's default network, with that network's DNS servers or Private DNS, and with the
resolver's per-network cache (M13). Synthesised AAAA records reach a download in two ways:

- **From a DNS64 service** (the network's DNS servers, or a Private DNS server that does DNS64). It synthesises
  AAAA records for any IPv4-only name, `ipv4only.arpa` included, so each AAAA record of the answer for
  `ipv4only.arpa` carries `192.0.0.170` or `192.0.0.171` at the RFC 6052 position of the prefix it uses (RFC 7050
  §2.2, §3). Several prefixes are possible. KeltKey's own lookup (source 2 of M9) finds these prefixes, of any
  RFC 6052 length.
- **From Android's resolver on the phone.** When the answer of the network's DNS servers, or of Private DNS, has no
  AAAA record and the network has a NAT64 prefix, the resolver builds the IPv6 addresses itself from the A records
  with that prefix, which is the prefix `LinkProperties.getNat64Prefix()` reports (source 1 of M9). This happens for
  example under Private DNS in strict mode on a NAT64 network, or on a network that announces its prefix in the
  router advertisement (PREF64, RFC 8781) without DNS64. The resolver does not synthesise special-use IPv4
  addresses, `192.0.0.0/24` included, so it never synthesises `ipv4only.arpa`, while it does synthesise `10.0.0.1`.
  KeltKey's own lookup cannot find this prefix; the reported prefix covers it.

The second bullet is from memory of AOSP `packages/modules/DnsResolver` (`DnsProxyListener.cpp`,
`doDns64Synthesis` and `isSpecialUseIPv4Address`; `Dns64Configuration.cpp`) and not checked against an AOSP tag or
commit. No requirement of this spec depends on it: both sources are used whatever the resolver does, and the only
consequence of a difference would be the size of the window in Q3.

On a network without DNS64 and without a reported prefix, the answer for `ipv4only.arpa` holds only the two A
records, or the lookup fails with `UnknownHostException` (for example on an IPv6-only network, where Android asks
for no A record), which M15 counts as "no prefix found". With a VPN on, the default network and its DNS are the
VPN's, for both sources and the downloads alike.

### 4.2 Pure API

```kotlin
/** Reads the NAT64 prefix Android reports for the active network (nat64-network-prefix T3). Blocking; no network request. */
fun interface Nat64PrefixReader {
    /** The reported prefix, or null when none is reported. Throws Nat64UnknownException (M14). */
    fun read(): Nat64Prefix?
    companion object { /** Never a prefix. For tests and JVM callers without Android. */ val NONE = Nat64PrefixReader { null } }
}

/** What Android reported: null [rawAddress] gives null; an RFC 6052 [length] the prefix; anything else throws Nat64UnknownException. */
fun reportedNat64Prefix(rawAddress: ByteArray?, length: Int): Nat64Prefix?

/** The NAT64 prefixes that an answer for ipv4only.arpa shows (RFC 7050 §3). Pure. */
fun nat64PrefixesIn(answer: List<InetAddress>): Set<Nat64Prefix>

/** One lookup of ipv4only.arpa (M9, M15), read by nat64PrefixesIn. Blocking. Throws Nat64UnknownException. */
fun discoverNat64Prefixes(lookup: (String) -> List<InetAddress>): Set<Nat64Prefix>
```

`reportedNat64Prefix`: a 16-byte address and a length of `Nat64Prefix.LENGTHS` give `Nat64Prefix.of(…)`. Any other
length, or an address that is not 16 bytes, cannot be decoded, so the prefixes cannot be determined and it throws
`Nat64UnknownException` (M14). From memory, and not checked against an AOSP tag or commit,
`LinkProperties.setNat64Prefix` accepts only /96, so this throw needs a changed Android; nothing depends on it.

`nat64PrefixesIn`: 4-byte addresses are skipped. For each 16-byte address and each length of `Nat64Prefix.LENGTHS`,
when `Nat64Prefix.ipv4At(address, length)` is `192.0.0.170` or `192.0.0.171`, `Nat64Prefix.of(address, length)` is
added. An address with the well-known address at several positions adds a prefix for each, as M1 uses every prefix
and each only adds refusals (M7). An IPv6 address with neither well-known address at any position adds nothing.
Byte 8 is not checked (M8). An empty answer gives the empty set.

`discoverNat64Prefixes` calls `lookup("ipv4only.arpa")` once:

- an `UnknownHostException` gives the empty set (M15);
- any other exception (for example a `SecurityException` or another `RuntimeException`) is wrapped in
  `Nat64UnknownException` and thrown (M14, M15);
- otherwise `nat64PrefixesIn(answer)`.

### 4.3 `ActiveNetworkPrefixReader` (Android)

```kotlin
class ActiveNetworkPrefixReader(context: Context) : Nat64PrefixReader
```

It takes `context.getSystemService(ConnectivityManager::class.java)` once. `read()`: `getActiveNetwork()` null gives
null; `getLinkProperties(network)` null gives null; `getNat64Prefix()` null gives null; otherwise
`reportedNat64Prefix(ip.rawAddress, ip.prefixLength)`. A `RuntimeException` from any of these calls is wrapped in
`Nat64UnknownException` and thrown. These calls are local queries to the system service and make no network
request; they need `ACCESS_NETWORK_STATE`, a normal permission that Android grants at install without asking, and
lint's `MissingPermission` check reports a missing declaration. KeltKey binds neither the process nor a socket to
another network, so `Dns.SYSTEM` and OkHttp's sockets use the default network, which is the active network. The
reader holds no state besides the `ConnectivityManager`, is thread-safe, and never logs or stores the network or the
prefix (M10).

## 5. Downloads (M3, M4, M11, M12, M14, M18, T4–T7)

### 5.1 `HttpClients` and `Download` (T4)

```kotlin
class HttpClients(
    private val lookup: (String) -> List<InetAddress> = Dns.SYSTEM::lookup,
    private val proxies: () -> ProxySelector? = { ProxySelector.getDefault() },
    private val reported: Nat64PrefixReader = Nat64PrefixReader.NONE,
    private val discover: () -> Set<Nat64Prefix> = { discoverNat64Prefixes(lookup) },
    configure: OkHttpClient.Builder.() -> Unit = {},
) {
    /** Reads the reported prefix once (M3). Throws Nat64UnknownException (M14). */
    fun startDownload(): Download
}

/** One download (nat64-network-prefix T4): the prefix read at its start, for every hop and resend. Thread-safe. */
class Download internal constructor(val reported: Nat64Prefix?, private val clients: HttpClients) {
    /** The client for [uri] under the proxy rule: the direct client of [reported], or the proxy's client. */
    fun clientFor(uri: URI): OkHttpClient
}
```

`AppContainer` passes `reported = ActiveNetworkPrefixReader(appContext)`; the default `NONE` exists for JVM tests.
`discover` defaults to the lookup through the same `lookup` that the direct clients use, so the discovery and the
downloads cannot use different resolvers by accident. `configure` stays last, so `TlsTestServer`'s trailing lambda
still binds to it. `startDownload` calls `reported.read()` and lets its `Nat64UnknownException` pass; a
`RuntimeException` from a reader is wrapped in `Nat64UnknownException`, so every reader fails closed. The proxy rule
of today's `forUri` (first entry of `ProxySelector.select`, `IllegalArgumentException` as no proxy) is unchanged and
moves into `clientFor`. With a proxy the client and its `Dns.SYSTEM` are as before, and no `ipv4only.arpa` lookup
runs (M12). A failed read fails the download whatever the proxy setting (Q2 (a); Q2 (b) would change this).

`startDownload` runs on the caller's thread: `downloadAssetLinks` runs inside `withContext(Dispatchers.IO)`, and
`FaviconFetcher.fetch` / `fetchImage` run on `Dispatchers.IO` from `FaviconService`, so it never blocks the main
thread.

### 5.2 Clients and `CheckingDns` (T5)

```kotlin
class CheckingDns(
    private val lookup: (String) -> List<InetAddress> = Dns.SYSTEM::lookup,
    private val reported: Nat64Prefix? = null,
    private val discover: () -> Set<Nat64Prefix> = { emptySet() },
) : Dns
```

`CheckingDns.lookup(hostname)`, in this order (M11):

1. `addresses = lookup(hostname)`; empty gives `UnknownHostException(hostname)`, as today.
2. When any address fails `AddressPolicy.allowed(it, setOfNotNull(reported))`, throw
   `PrivateAddressException(hostname)`. `discover` is not called.
3. `found = discover()`. A `Nat64UnknownException` passes; any other exception is wrapped in
   `Nat64UnknownException` (M14).
4. When `found` is not empty and any address fails `AddressPolicy.allowed(it, found)`, throw
   `PrivateAddressException(hostname)`.
5. Return `addresses`, unchanged and in order.

`discover` runs once per call of `lookup` whose step 2 passes (Q1 (a); Q1 (b) would make it once per download). The
prefixes of step 4 are not kept after the call (M13).

`HttpClients` keeps today's direct client for `reported = null` (`CheckingDns(lookup, null, discover)`) and a
`ConcurrentHashMap<Nat64Prefix, OkHttpClient>` for reported prefixes, filled by `computeIfAbsent` with
`base.newBuilder().proxy(NO_PROXY).dns(CheckingDns(lookup, prefix, discover)).build()`. While the map holds 16
entries, a new prefix gets a client that is not cached; it is correct, and only loses connection reuse with later
downloads. All clients share the base client's pool and dispatcher. OkHttp reuses a pooled connection only when its
`Address` is equal, which includes the `Dns` instance, so a connection opened under one reported prefix is not reused
under another; a connection is reused across a network change only by a download with the same reported prefix or
none, or the same proxy (M18). A reused connection makes no lookup, so it makes no `ipv4only.arpa` lookup either; its
address was checked when it was opened.

`CheckingDns` runs inside the OkHttp call, as today. The `ipv4only.arpa` lookup is blocking and, like the host's own
lookup, not interruptible by the call timeout or a cancel; it adds at most one resolver round trip per checked host
lookup, and the resolver's cache answers it on a network it has seen. The failure of step 3 ends the call with an
`IOException` whose cause chain contains `Nat64UnknownException`; if OkHttp tries the route planning again, it calls
`CheckingDns` again, which checks again or fails again, so no unchecked address is reached.

### 5.3 Site icons and code pictures (T6, T7)

```kotlin
fun interface HttpsGetter { fun open(): HttpsSession }
fun interface HttpsSession { fun get(url: URI, maxBytes: Int, truncate: Boolean, deadlineMillis: Long): HttpResponse }
const val NAT64_UNKNOWN = "Nat64Unknown"
```

`OkHttpHttpsGetter.open()` calls `clients.startDownload()`. On success the session's `get` is today's `get` with
`download.clientFor(url)` in place of `clients.forUri(url)`; its exception mapping checks the cause chain for
`PrivateAddressException` (→ `PRIVATE_ADDRESS`), then for `Nat64UnknownException` (→ `NAT64_UNKNOWN`), then the
deadline, as today. On `Nat64UnknownException` from `startDownload` it returns a session whose every `get` returns
`Error(NAT64_UNKNOWN)` without a request. `FaviconFetcher`'s `Run` opens the session when it is created (one per
`fetch` and per `fetchImage`); after a `NAT64_UNKNOWN` result it records that attempt, tries no further source or hop
and returns `NotFound(attempts)` (M14). `FaviconService` logs the outcome as today, and the entry keeps the icon it
had. The read of the reported prefix counts against the run's time budget: the first `get` checks the deadline as
today.

### 5.4 The app-list download (T7)

`downloadAssetLinks` calls `clients.startDownload()` before its existing `try`, and creates its call through
`download.clientFor(url.toUri())`:

```kotlin
val download = try { clients.startDownload() } catch (e: Nat64UnknownException) {
    return AssetLinksDownload.Failed("nat64 unknown", e)
}
```

In the existing `catch (e: IOException)`, a cause chain containing `Nat64UnknownException` (and no
`PrivateAddressException`) gives `Failed("nat64 unknown", e)`; every other `IOException` gives
`Failed("fetch failed", e)` as today. `DigitalAssetLinks` logs the result with its existing WARN line, and the app
check shows the error for a list that cannot be downloaded. A cancel through `onCall` still ends as
`Failed("fetch failed", e)`; a cancel during a lookup takes effect when the lookup returns, as today.

## 6. Error handling, validation, invariants, edge cases

### 6.1 Failures

| Operation | Failure | Recoverable? | Caller receives | Log |
|---|---|---|---|---|
| `Nat64Prefix.of` | not 16 bytes, length not RFC 6052 | — | null | none |
| `reportedNat64Prefix` | length not RFC 6052, or not 16 bytes | yes, once Android reports another prefix or none | `Nat64UnknownException` | none |
| `nat64PrefixesIn`, `AddressPolicy.allowed` | none (total) | — | a set / true or false | none |
| `ActiveNetworkPrefixReader.read` | a `ConnectivityManager` or `LinkProperties` call throws | yes, the next download reads again | `Nat64UnknownException` | none |
| `ActiveNetworkPrefixReader.read` | no active network, or its `LinkProperties` null, or no prefix | — (not a failure) | null; a lookup then fails as today or runs without a reported prefix | none |
| `discoverNat64Prefixes` | `UnknownHostException` | — (not a failure, M15) | the empty set | none |
| `discoverNat64Prefixes` | any other exception | yes, the next lookup | `Nat64UnknownException` | none |
| `HttpClients.startDownload` | the reader throws | yes, the next download | `Nat64UnknownException` | none |
| `CheckingDns.lookup` | refused by step 2 or 4 | the next download | `PrivateAddressException` | as today (`PrivateAddress`) |
| `CheckingDns.lookup` | `discover` throws | the next download | `Nat64UnknownException` in the call's cause chain | none |
| `OkHttpHttpsGetter` | `Nat64UnknownException` at `open` or in a `get` | the next run | `Error(NAT64_UNKNOWN)`; the run returns `NotFound` | `Nat64Unknown` in the favicon outcome line (INFO, as today) |
| `downloadAssetLinks` | `Nat64UnknownException` at `startDownload` or in the call | the next app check | `Failed("nat64 unknown", e)`; the app check's list-cannot-be-downloaded error | `DAL:` WARN line, as today |

Nothing in `net/` logs, as today; the prefixes and the network are never logged or stored.

### 6.2 External input

- **The prefix Android reports** (`IpPrefix`, from the system service): optional; when present, its raw address must
  be 16 bytes and its length an RFC 6052 length, otherwise the prefixes cannot be determined (§4.2).
- **The answer for `ipv4only.arpa`** (from the system resolver): optional records; 4-byte addresses ignored; a
  16-byte address gives a prefix only at a position holding `192.0.0.170` or `192.0.0.171`; any number of records
  and prefixes is accepted, and nothing of it outlives the `CheckingDns` call. Nothing of the answer is connected
  to, stored or logged.
- **Resolved addresses of the download** (from DNS): validated by `AddressPolicy` as before, with the prefixes per
  §3.2. Reserved bits are not validated (M8).

### 6.3 Invariants and their owners

- *Every direct host lookup applies the reported prefix read at the download's start, then the `ipv4only.arpa`
  prefixes:* `CheckingDns`, because every direct connection's addresses pass through it and nothing else hands
  addresses to OkHttp; `HttpClients` picks the `CheckingDns` by the `Download`'s reported prefix, since only it
  hands out clients; `FaviconFetcher` uses one session per run, and `downloadAssetLinks` one `Download` per call.
- *The discovery and the downloads use the same resolver:* `HttpClients`, whose default `discover` uses its own
  `lookup`.
- *No connection when the prefixes cannot be determined:* `HttpClients.startDownload` throws before any client
  exists, and `CheckingDns` throws before returning an address (M14); every exception of a reader or of `discover`
  becomes `Nat64UnknownException` there.
- *The decoding is correct:* `Nat64Prefix`, `reportedNat64Prefix`, `nat64PrefixesIn` and `AddressPolicy`, pure and
  unit-tested.

### 6.4 Edge cases

- The network switches, or its prefixes change, after the download started: the reported prefix read at the start
  stays (M4); each later host lookup runs on the new default network and looks up `ipv4only.arpa` there (Q1 (a)).
- The resolver's cache still holds the previous network's answer: Android keeps one cache per network, so a new
  network starts with an empty cache (M13).
- The prefix is `64:ff9b::/96`: same results as today, from either source.
- Both sources give the same prefix: the result is the same as with one.
- The phone synthesises with the reported prefix (Private DNS strict, or PREF64 without DNS64): the `ipv4only.arpa`
  lookup finds nothing, and the reported prefix refuses `‹prefix›::a00:1` in step 2, without that lookup (§4.1).
- A prefix shorter than /96 contains `64:ff9b::/96`: Well-Known-Prefix addresses are decoded at its own position
  too; some that are allowed today are then refused (§3.2, M1).
- A prefix lies inside `64:ff9b:1::/48` or `fc00::/7`: every address in it stays refused (M7).
- A DNS64 uses several prefixes: each found prefix applies (M1).
- A /32 or /40 prefix covers native IPv6 hosts of the operator: RFC 6052 dedicates a Network-Specific Prefix to
  translation, so this happens only on a misconfigured network; such a host is then judged by the bits at the IPv4
  position and may be refused.
- A prefix that neither Android reports nor the `ipv4only.arpa` answer shows (a DNS64 that does not synthesise that
  name, or the window of Q3): not recognised; documented in §7.
- Several downloads at once: each reads the reported prefix; the resolver's cache answers repeated `ipv4only.arpa`
  lookups.
- An idle pooled connection opened before a network change can be reused by a later download whose client is the
  same (M18). On a lost network such a connection usually fails and OkHttp opens a new one through the download's
  client, with a new checking lookup.
- OkHttp's automatic resends stay on the call's client; a resend on a new route looks the host up again through
  `CheckingDns`.
- A proxy is configured: no `ipv4only.arpa` lookup (M12); the reported prefix is still read, and a failed read fails
  the download (Q2).

## 7. Documentation (M2, M10, M16, M17)

- `TECHNICAL.md` *Security model › Site icons*:
  - Replace "(global-addresses-and-unlisted-origins M1–M5)" by "(global-addresses-and-unlisted-origins M1–M4;
    nat64-network-prefix M1)".
  - After the sentence on the fixed embedded forms, add: KeltKey also recognises the network's NAT64 prefixes, of
    any RFC 6052 length (/32, /40, /48, /56, /64 or /96): the prefix Android reports for the active network, read at
    the start of each download, and, when the checks above allow the name, the prefixes that the phone's answer for
    `ipv4only.arpa` shows, looked up right after the name (RFC 7050). An address inside such a prefix is refused when
    the IPv4 address it embeds at the RFC 6052 position for that length is refused, and otherwise decided by the rule
    above. The prefix read at the start applies to the whole download, also if the network changes during it. A
    download fails when KeltKey cannot read the network's prefix, or when the `ipv4only.arpa` lookup fails for a
    reason other than "name not found" (worded per the answers to Q1 and Q2).
  - Replace the sentence "A NAT64 prefix that a network operator chose itself is not recognised …" by: a NAT64 prefix
    that Android does not report for the active network and that does not appear in the phone's answer for
    `ipv4only.arpa` is not recognised, for example the prefix of a DNS64 service that does not synthesise that name,
    which is then responsible for DNS rebinding protection; plus the sentence on the window, if the answer to Q3 is
    (a).
  - In the sentence on proxies, add that with a proxy KeltKey makes no `ipv4only.arpa` lookup.
  - The `64:ff9b:1::/48` sentences stay.
- `TECHNICAL.md` *Security model*, bullet on browsers and apps: after "a site whose name resolves to an address the
  address rule refuses (see *Site icons*) gets the error for a list that cannot be downloaded", add that a download
  that fails because KeltKey cannot determine the network's NAT64 prefixes gets the same error.
- `TECHNICAL.md` *Security model*: a bullet **Network state permission** after *Camera permission*: KeltKey declares
  `ACCESS_NETWORK_STATE` (granted at install) only to read the active network's NAT64 prefix for the address rule at
  the start of each download; it never stores or logs it (M10).
- `TECHNICAL.md` *Specs*: a row `| — | The network's NAT64 prefix in the address rule | nat64-network-prefix |`.
- KDoc: `AddressPolicy` (the prefixes, §3.1, without the old "not recognised (M5)" sentence), `CheckingDns` (the order
  of M11), `HttpClients` (`Download`, the two sources, the per-prefix clients, the failures, and the proxy rule now
  in `clientFor`), `OkHttpHttpsGetter`, `downloadAssetLinks` and `DigitalAssetLinks` (one download each, the
  results).
- The privacy texts are not changed (M10, M16).
- The spec folder `global-addresses-and-unlisted-origins` is not edited (M17).

## 8. Testing (T8)

| Test | Cases |
|---|---|
| `net/Nat64PrefixTest` (new) | each RFC 6052 length accepted; 0, 31, 33, 72, 128 and a 4-byte address rejected (null); bits beyond the length cleared (`2a02:db8:64::ffff/96` equals `2a02:db8:64::/96`); `contains` at the first and last address of the prefix and one outside each side; `embeddedIpv4` for each length; changing the input array after `of` changes nothing |
| `net/Nat64SourcesTest` (new) | `reportedNat64Prefix`: null address gives null, each RFC 6052 length gives the prefix, length 72 and a 4-byte address throw `Nat64UnknownException`. `nat64PrefixesIn`: for each row of the table *Discovery answers*, the answer `[192.0.0.170, 192.0.0.171, ‹AAAA with .170›, ‹AAAA with .171›]` gives exactly that prefix; `64:ff9b::c000:aa` gives `64:ff9b::/96`; two AAAA records of different prefixes give both; `2a02:db8:c000:aa::c000:aa` gives `2a02:db8::/32` and `2a02:db8:c000:aa::/96`; `2a02:db8:64::1` and IPv4-only answers give the empty set; an empty answer gives the empty set. `discoverNat64Prefixes` with a fake lookup: it asks for `ipv4only.arpa` exactly once; an `UnknownHostException` gives the empty set; a `RuntimeException` becomes `Nat64UnknownException` |
| `net/AddressPolicyTest`, injected prefixes | the table *Injected prefixes*; each refused address allowed with no prefix; with the /96 prefix, `2a02:db8:65::a00:1` (outside) allowed; prefix `64:ff9b::/96` gives today's results; every existing case unchanged with no prefix; with the /96 and the /32 prefix injected together, `2a02:db8:64::a00:1` and `2a02:db8:a00:1::` refused; prefix `64:ff9b::/64`: `64:ff9b::808:808` refused (embeds `0.0.0.8`), allowed with no prefix. Where the implementation follows M7 and M8: M7, prefix `fd00:64::/96` with `fd00:64::808:808` refused and prefix `64:ff9b:1::/96` with `64:ff9b:1::808:808` refused; M8, with `2a02:db8:48::/48`, `2a02:db8:48:a00:ff00:100::` (byte 8 = `ff`) refused and `2a02:db8:48:808:ff08:800::` allowed, and with `2a02:db8::/32`, `2a02:db8:a00:1::1` (suffix not zero) refused. With `2a02:db8:64::/96`, `2a02:db8:64:0:ff00::a00:1` (byte 8 = `ff`) is outside the prefix and allowed, as with no prefix |
| `net/CheckingDnsTest` | the existing cases unchanged (defaults: no reported prefix, `discover = { emptySet() }`); with the reported prefix `2a02:db8:64::/96`: public A plus `2a02:db8:64::a00:1` refused and `discover` not called, public A plus `2a02:db8:64::808:808` returned unchanged; with no reported prefix and `discover` returning `2a02:db8:64::/96`: the same two results, `discover` called once per lookup; an address refused by the IANA blocks is refused with `discover` not called; `discover` throwing a `RuntimeException` gives `Nat64UnknownException`; `discover` returning the empty set returns the addresses |
| `net/HttpClientsTest` | with a fake lookup and `TlsTestServer`: a reader reporting `2a02:db8:64::/96` refuses (`PrivateAddressException` in the cause chain) a name resolving to `2a02:db8:64::a00:1` without an `ipv4only.arpa` lookup, and gets a response for one resolving to `2a02:db8:64::808:808`; with `Nat64PrefixReader.NONE` and the default `discover`, the fake lookup answering `ipv4only.arpa` with `2a02:db8:64::c000:aa` gives the same two results; the fake lookup throwing `UnknownHostException` for `ipv4only.arpa` gives today's results; the reader is called once per `startDownload` and not per `clientFor`; two downloads with the same reported prefix get the same direct client, with different prefixes different clients sharing one pool; past 16 cached prefixes a new prefix still gets a correct, uncached client; a reader that throws `Nat64UnknownException` or a `RuntimeException` makes `startDownload` throw `Nat64UnknownException` with no lookup; a proxied download makes no `ipv4only.arpa` lookup; the existing proxy and settings cases rewritten against `Download.clientFor` with the same assertions |
| `favicon/FaviconFetcherTest` | the fakes implement `open()`; a run whose first get returns `Nat64Unknown` makes no further get and returns `NotFound` with that one attempt, for `fetch` and `fetchImage`; a run whose second get returns `Nat64Unknown` makes no third; `open()` is called once per run |
| `favicon/OkHttpHttpsGetterTest` | a reader that throws gives `Nat64Unknown` for every get with no lookup of the host; a `discover` that throws gives `Nat64Unknown`; the `PrivateAddress` case with the reported /96 prefix |
| `verification/AssetLinksDownloadTest` | a reader that throws returns `Failed("nat64 unknown", Nat64UnknownException)` with no lookup; a `discover` that throws returns `Failed("nat64 unknown", …)`; with the reported /96 prefix a name resolving to `2a02:db8:64::a00:1` returns `Failed("fetch failed", …)` with `PrivateAddressException` as the cause; the existing cases unchanged with the defaults |

`ActiveNetworkPrefixReader`, `AppContainer` and the manifest are covered by the build and lint (`MissingPermission`).
There is no device check (M6).

**Injected prefixes** (`10.0.0.1` = `0a 00 00 01`, `8.8.8.8` = `08 08 08 08`, at the positions of §3.1):

| Prefix | Embeds `10.0.0.1`: refused | Embeds `8.8.8.8`: allowed |
|---|---|---|
| `2a02:db8::/32` | `2a02:db8:a00:1::` | `2a02:db8:808:808::` |
| `2a02:db8:100::/40` | `2a02:db8:10a:0:1::` | `2a02:db8:108:808:8::` |
| `2a02:db8:48::/48` | `2a02:db8:48:a00:0:100::` | `2a02:db8:48:808:8:800::` |
| `2a02:db8:56:5600::/56` | `2a02:db8:56:560a:0:1::` | `2a02:db8:56:5608:8:808::` |
| `2a02:db8:64:64::/64` | `2a02:db8:64:64:a:0:100:0` | `2a02:db8:64:64:8:808:800:0` |
| `2a02:db8:64::/96` | `2a02:db8:64::a00:1` | `2a02:db8:64::808:808` |

None of these prefixes lies in a block that the address rule refuses, so the allowed column holds under M7.

**Discovery answers** (the AAAA records a DNS64 with the injected prefix synthesises for `ipv4only.arpa`;
`192.0.0.170` = `c0 00 00 aa`, `192.0.0.171` = `c0 00 00 ab`):

| Prefix | With `192.0.0.170` | With `192.0.0.171` |
|---|---|---|
| `2a02:db8::/32` | `2a02:db8:c000:aa::` | `2a02:db8:c000:ab::` |
| `2a02:db8:100::/40` | `2a02:db8:1c0:0:aa::` | `2a02:db8:1c0:0:ab::` |
| `2a02:db8:48::/48` | `2a02:db8:48:c000:0:aa00::` | `2a02:db8:48:c000:0:ab00::` |
| `2a02:db8:56:5600::/56` | `2a02:db8:56:56c0:0:aa::` | `2a02:db8:56:56c0:0:ab::` |
| `2a02:db8:64:64::/64` | `2a02:db8:64:64:c0:0:aa00:0` | `2a02:db8:64:64:c0:0:ab00:0` |
| `2a02:db8:64::/96` | `2a02:db8:64::c000:aa` | `2a02:db8:64::c000:ab` |

Each of these addresses holds a well-known address at the position of its own length only.
