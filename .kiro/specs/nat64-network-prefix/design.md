# KeltKey — Design: the active network's NAT64 prefix in the address rule

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [global-addresses-and-unlisted-origins design](../global-addresses-and-unlisted-origins/design.md) · [okhttp design](../okhttp/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M14**, its technical decisions **T1–T8**. Decisions of
earlier specs are always qualified with their spec folder name. In code comments the first citation is qualified
(`nat64-network-prefix M1`).

## 0. Decision log (authority)

### Maintainer decisions

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MUST | **When a download starts and the active network reports a NAT64 prefix, an address inside that prefix is judged by the IPv4 address embedded at the RFC 6052 position for the prefix's length (/32, /40, /48, /56, /64 or /96), and the host is refused when that IPv4 address is refused.** | **global-addresses-and-unlisted-origins M5** and **§3.7**, as far as a NAT64 prefix that a network operator chose itself is not recognised and KeltKey does not read the network's prefix; **global-addresses-and-unlisted-origins Requirement 7.2**, as far as `TECHNICAL.md` states that limit; **global-addresses-and-unlisted-origins** *Out of scope*, as far as reading a network's NAT64 prefix from Android is excluded |
| M2 | MUST | **The documentation describes the new behaviour:** `TECHNICAL.md` *Security model* and *Site icons*, and the code comments that state the old limit. | **global-addresses-and-unlisted-origins M13**, as far as `TECHNICAL.md` carries the limit of its M5 |
| M3 | MUST | **The network's NAT64 prefix is read at the beginning of a download.** | — |
| M4 | MAY | **The prefix is read once, at the beginning of each download, and nothing more.** A network change during a download, or a prefix that appears, changes or disappears during it, changes nothing for that download; the next download reads the prefix again. No download is aborted because of a network change. | — |
| M5 | MAY | **No prefix reported: nothing more to do.** The Well-Known Prefix `64:ff9b::/96` and the other fixed forms are still decoded as today. | — |
| M6 | MAY | **Unit tests are enough; this change has no device check.** | — |
| M7 | MAY | **The reported prefix only adds refusals.** An address in the reported prefix whose embedded IPv4 address is allowed is decided by the existing address rule, so nothing it refuses becomes allowed (for example a reported prefix inside `fc00::/7` or `64:ff9b:1::/48` stays refused). | — |
| M8 | MAY | **Reserved bits are ignored.** The IPv4 address is read at its RFC 6052 position also when byte 8 (bits 64–71) or the suffix after the IPv4 address is not zero. | — |
| M9 | MAY | **Only the active network's prefix counts.** With a VPN on, that is the VPN; a NAT64 prefix that only a VPN's underlying network or a VPN's DNS uses is not recognised, and `TECHNICAL.md` says so. | — |
| M10 | MAY / MUST | **The permission `android.permission.ACCESS_NETWORK_STATE`.** While KeltKey stores none of the network information it reads, it MAY declare the permission and document it in `TECHNICAL.md` only, with no change of the privacy texts. If KeltKey ever stores this information, the privacy texts (`app_privacy_*` in every language) MUST mention it. | — |
| M11 | MUST | **Fail closed.** When the active network's NAT64 prefix cannot be read, or Android reports a NAT64 prefix whose length is not an RFC 6052 length, the download does not start and counts as a failed download. | — |
| M12 | MUST | **Spec `global-addresses-and-unlisted-origins` stays unchanged.** Its statements of the old limit are overruled by M1 and M2 of this spec, not edited. | — |
| M13 | MAY | **A connection opened before a network change may be reused after it** by a download whose client is the same (the same reported prefix or none, or the same proxy); its address was checked when it was opened. | — |
| M14 | MAY | **A prefix that Android reports only after the network has become the active network: the window is accepted and documented** in `TECHNICAL.md` *Site icons*, with no further code. A download that starts before the prefix is reported is decided as without a prefix (M5). | — |

### Open questions for the maintainer

None. The points left open in the task brief are decided: what happens without a reported prefix (M5) and when the
network changes during a download (M3, M4, M13); the device check (M6); and the further points that change risk or
behaviour, which are the permission (M10), the unknown state (M11), the prefix reported after the switch (M14), and
M7–M9.

### Technical decisions

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **`Nat64Prefix` is a pure value type** in `net/`: 16 bytes with every bit beyond the length cleared, and the length, accepted only for the RFC 6052 lengths. It knows whether an address is inside it and where its embedded IPv4 address is. | — | §3.1 |
| T2 | **`AddressPolicy.allowed(address, prefix: Nat64Prefix? = null)`** refuses an address inside `prefix` whose embedded IPv4 address the IPv4 rule refuses, and otherwise applies today's rule; with `prefix = null` it is exactly today's rule, so every existing test and caller is unchanged. | — | §3.2 |
| T3 | **`Nat64PrefixReader` reads the prefix on demand.** The Android implementation `ActiveNetworkPrefixReader` asks `ConnectivityManager` for the active network's `LinkProperties` at each call; it keeps no network information and stores nothing (M4, M10). The mapping of Android's `IpPrefix` values to a `Nat64Prefix` is a pure function. | — | §4 |
| T4 | **A download is a `Download` of `HttpClients`.** `HttpClients.startDownload()` reads the prefix once (M3) and returns a `Download` that holds it; `Download.clientFor(uri)` applies today's proxy rule and returns the direct client of that prefix. `forUri` is removed. | **okhttp T3**, as far as `HttpClients` has exactly one direct client and `forUri(uri)` returns it | §5.1 |
| T5 | **One direct client per reported prefix.** The direct client for a prefix (or none) is built once and cached; its `CheckingDns` applies that prefix. Clients share the base client's pool; OkHttp reuses a pooled connection only for the same `Dns` instance, so a connection opened under one prefix is not reused under another. | **okhttp T3**, as far as there is exactly one direct client | §5.2 |
| T6 | **The favicon pipeline gets one session per run.** `HttpsGetter.open()` returns an `HttpsSession` over one `Download`; `FaviconFetcher` opens it when a `fetch` or `fetchImage` run starts. When the prefix cannot be read, every `get` of the session returns `Error(NETWORK_UNKNOWN)` without a request, and the run ends at that result. | — | §5.3 |
| T7 | **Results and logs of an unknown state:** an icon or picture run returns `NotFound` with one `NetworkUnknown` attempt; an app-list download returns `Failed("network unknown", NetworkUnknownException)`, which the app check shows as a list that cannot be downloaded. No new string. Nothing in `net/` logs except `ActiveNetworkPrefixReader`: one ERROR per process when the read throws, one ERROR per process for an unusable prefix length. The prefix and the network are never logged. | — | §5.3, §5.4, §6.1 |
| T8 | **Unit tests** cover `Nat64Prefix` and the mapping of a reported prefix, `AddressPolicy`, `CheckingDns`, `HttpClients` with a fake reader, `FaviconFetcher`, `OkHttpHttpsGetter` and `downloadAssetLinks`. `ActiveNetworkPrefixReader` depends on Android classes and is covered by the build and lint; there is no device check (M6). | — | §8 |

## 1. Overview

The address rule gets an optional second input: the NAT64 prefix that Android reports for the active network when
the download starts. `HttpClients.startDownload()` reads it once per download through a `Nat64PrefixReader` and
returns a `Download` whose direct client has a `CheckingDns` that applies `AddressPolicy` with that prefix. The
favicon pipeline and the app-list download start one `Download` each. The prefix only adds refusals (M7). With no
reported prefix, every result is the one of today (M5). When the prefix cannot be read or its length is unusable,
the download fails before any lookup (M11). A network change during a download does not affect
it, and the next download reads the prefix again (M4).

**Technology stack (locked):** the app's own: Kotlin, AGP 9.5.3, OkHttp 5.5.1, JVM unit tests with JUnit 4, and the
Android framework's `ConnectivityManager`, `Network`, `LinkProperties` and `IpPrefix` (all public API at KeltKey's
minSdk 34). No new dependency, string, database schema, stored setting or notification channel. One new permission:
`android.permission.ACCESS_NETWORK_STATE` (M10).

## 2. Files

| File | Change |
|---|---|
| `net/Nat64Prefix.kt` | new: `Nat64Prefix` (T1, §3.1) |
| `net/AddressPolicy.kt` | `allowed(address, prefix)` (T2, §3.2); KDoc |
| `net/Nat64PrefixReader.kt` | new: `Nat64PrefixReader`, `NetworkUnknownException`, `reportedNat64Prefix` (T3, §4.2); no Android imports |
| `net/ActiveNetworkPrefixReader.kt` | new: the Android implementation (T3, §4.3) |
| `net/HttpClients.kt` | constructor parameter `prefixes`, `startDownload()`, `Download`, the per-prefix clients (T4, T5, §5.1, §5.2); `forUri` removed; KDoc |
| `net/CheckingDns.kt` | KDoc only |
| `favicon/HttpsGetter.kt` | `HttpsGetter.open()`, `HttpsSession`, `NETWORK_UNKNOWN` (T6) |
| `favicon/OkHttpHttpsGetter.kt` | the session over a `Download` (§5.3); KDoc |
| `favicon/FaviconFetcher.kt` | one session per run; the run ends at `NetworkUnknown` (§5.3) |
| `verification/AssetLinksDownload.kt` | one `Download` per call; `Failed("network unknown", …)` (§5.4); KDoc |
| `verification/DigitalAssetLinks.kt` | KDoc only |
| `AppContainer.kt` | `HttpClients(prefixes = ActiveNetworkPrefixReader(appContext))` |
| `app/src/main/AndroidManifest.xml` | `<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />` |
| tests under `app/src/test/java/app/keltkey/` | §8; `net/TlsTestServer.clients` takes a reader, default `Nat64PrefixReader.NONE` |
| `TECHNICAL.md` | §7 |

Source paths without a prefix are under `app/src/main/java/app/keltkey/`. `UrlPolicy`, `FaviconService`, `AppCheck`,
the activities, every `values*/strings.xml`, the blocks of global-addresses-and-unlisted-origins §3.2–§3.4 and the
spec folder `global-addresses-and-unlisted-origins` (M12) are unchanged.

## 3. The address rule with a reported prefix (M1, M7, M8, T1, T2)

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
    // equals and hashCode over (masked bytes, length), so it can key the client cache (T5)
    companion object {
        val LENGTHS = setOf(32, 40, 48, 56, 64, 96)
        /** Null when [address] is not 16 bytes or [length] is not in [LENGTHS]; the bits beyond [length] are cleared. */
        fun of(address: ByteArray, length: Int): Nat64Prefix?
    }
}
```

`of` copies its input, so a caller cannot change a prefix afterwards; `embeddedIpv4` returns a new array.

### 3.2 `AddressPolicy.allowed(address, prefix)` (T2)

For a 16-byte address and a non-null `prefix` that contains it: the embedded IPv4 address is read; when the IPv4 rule
refuses it, the address is refused (M1). Otherwise the existing IPv6 rule decides (embedded forms first, then the
blocks), M7. For an address the prefix does not contain, a 4-byte address, or `prefix = null`, the existing rule
decides unchanged. `allowed` stays total: it never throws and does no I/O.

Consequences: a reported prefix equal to `64:ff9b::/96` gives the same results as today. A reported prefix shorter
than /96 that contains `64:ff9b::/96` (for example `64:ff9b::/64`) decodes a Well-Known-Prefix address at its own RFC
6052 position (M1) and, under M7, refuses it also when its Well-Known-Prefix reading is allowed: `64:ff9b::808:808`
embeds `0.0.0.8` at the /64 position and is refused, although today's rule allows it. A reported prefix inside
`fc00::/7` or `64:ff9b:1::/48` refuses every address in it, as today. A reported prefix inside 6to4 `2002::/16` or
Teredo `2001::/32` refuses an address when either the RFC 6052 IPv4 address or the form's own embedded addresses are
refused.

## 4. Reading the active network's prefix (M3, M4, M9, M11, T3)

### 4.1 Android API

`ConnectivityManager.getActiveNetwork()` gives the app's default network (null when there is none);
`ConnectivityManager.getLinkProperties(network)` its `LinkProperties` (null when the network is gone), and
`LinkProperties.getNat64Prefix()` its `IpPrefix` or null. `IpPrefix.getRawAddress()` and `getPrefixLength()` give
what `Nat64Prefix.of` takes. These calls are local queries to the system service and make no network request; they
need `ACCESS_NETWORK_STATE`, a normal permission that Android grants at install without asking, and lint's
`MissingPermission` check reports a missing declaration. KeltKey's `Dns.SYSTEM` lookups and OkHttp's sockets use the
default network, because KeltKey binds neither the process nor a socket to another network, so the active network
is the one the download uses at its start. With a VPN on, the default network is the VPN (M9).

### 4.2 `Nat64PrefixReader` and the mapping (pure)

```kotlin
/** Reads the active network's NAT64 prefix (nat64-network-prefix T3). Blocking; no network request. */
fun interface Nat64PrefixReader {
    /** The reported prefix, or null when none is reported. Throws NetworkUnknownException (M11). */
    fun read(): Nat64Prefix?
    companion object { /** Never a prefix. For tests and JVM callers without Android. */ val NONE = Nat64PrefixReader { null } }
}

/** The active network's NAT64 prefix cannot be read or is unusable (nat64-network-prefix M11). */
class NetworkUnknownException(cause: Throwable? = null) : IOException(null, cause)

/**
 * What Android reported, as a prefix: null [rawAddress] gives null; an RFC 6052 [length] the prefix;
 * any other length, or an address that is not 16 bytes, throws NetworkUnknownException (M11).
 */
fun reportedNat64Prefix(rawAddress: ByteArray?, length: Int): Nat64Prefix?
```

### 4.3 `ActiveNetworkPrefixReader` (Android)

```kotlin
class ActiveNetworkPrefixReader(context: Context) : Nat64PrefixReader
```

It takes `context.getSystemService(ConnectivityManager::class.java)` once. `read()`: `getActiveNetwork()` null gives
null; `getLinkProperties(network)` null gives null; `nat64Prefix` null gives null; otherwise
`reportedNat64Prefix(ip.rawAddress, ip.prefixLength)`. A `RuntimeException` from any of these calls (for example a
`SecurityException`) is wrapped in `NetworkUnknownException` and thrown; it is logged once per process at ERROR as
`Net: network state unavailable (‹exception class›)`. A `NetworkUnknownException` from the mapping is logged once
per process at ERROR as `Net: unusable NAT64 prefix length` and thrown. The two "once" flags are `AtomicBoolean`s,
so the class is thread-safe; it holds no other state. The prefix and the network are never logged or stored (M10).

Android learns an IPv6-only network's NAT64 prefix after the network has connected, by a query for `ipv4only.arpa`
(RFC 7050) or from the PREF64 option of a router advertisement (RFC 8781). A download that starts before then reads
no prefix and is decided as without one (M14, M5).

## 5. Downloads (M3, M4, M11, T4–T7)

### 5.1 `HttpClients` and `Download` (T4)

```kotlin
class HttpClients(
    private val prefixes: Nat64PrefixReader,
    lookup: (String) -> List<InetAddress> = Dns.SYSTEM::lookup,
    private val proxies: () -> ProxySelector? = { ProxySelector.getDefault() },
    configure: OkHttpClient.Builder.() -> Unit = {},
) {
    /** Reads the reported prefix once (M3). Throws NetworkUnknownException (M11). */
    fun startDownload(): Download
}

/** One download (nat64-network-prefix T4): the prefix read at its start, for every hop and resend. Thread-safe. */
class Download internal constructor(val prefix: Nat64Prefix?, private val clients: HttpClients) {
    /** The client for [uri] under the proxy rule: the direct client of [prefix], or the proxy's client. */
    fun clientFor(uri: URI): OkHttpClient
}
```

`prefixes` has no default, so a production construction cannot leave the rule out by accident; `AppContainer` passes
`ActiveNetworkPrefixReader(appContext)`. `startDownload` calls `prefixes.read()` and lets its
`NetworkUnknownException` pass; a `RuntimeException` from a reader is wrapped in `NetworkUnknownException` too, so
every reader fails closed. The proxy rule of today's `forUri` (first entry of `ProxySelector.select`,
`IllegalArgumentException` as no proxy) is unchanged and moves into `clientFor`. With a proxy the client and its
`Dns.SYSTEM` are as before; the download still fails when the prefix cannot be read, so every download kind and
every proxy setting behave alike under M11.

### 5.2 Clients per prefix (T5)

`HttpClients` keeps the direct client of today for `prefix = null` (built with `AddressPolicy.allowed(it, null)`) and
a `ConcurrentHashMap<Nat64Prefix, OkHttpClient>` for reported prefixes, filled by `computeIfAbsent` with
`base.newBuilder().proxy(NO_PROXY).dns(CheckingDns(lookup) { AddressPolicy.allowed(it, prefix) }).build()`. All
clients share the base client's pool and dispatcher. OkHttp reuses a pooled connection only when its `Address` is
equal, which includes the `Dns` instance, so a connection opened under one prefix is not reused under another; a
connection is reused across a network change only by a download with the same prefix or none (M13). The map grows
by one entry per distinct prefix seen in the process's lifetime.

### 5.3 Site icons and code pictures (T6, T7)

```kotlin
fun interface HttpsGetter { fun open(): HttpsSession }
fun interface HttpsSession { fun get(url: URI, maxBytes: Int, truncate: Boolean, deadlineMillis: Long): HttpResponse }
const val NETWORK_UNKNOWN = "NetworkUnknown"
```

`OkHttpHttpsGetter.open()` calls `clients.startDownload()`. On success the session's `get` is today's `get` with
`download.clientFor(url)` in place of `clients.forUri(url)`. On `NetworkUnknownException` it returns a session whose
every `get` returns `Error(NETWORK_UNKNOWN)` without a request. `FaviconFetcher`'s `Run` opens the session when it is
created (one per `fetch` and per `fetchImage`); after a `NETWORK_UNKNOWN` result it records that attempt, tries no
further source or hop and returns `NotFound(attempts)`. `FaviconService` logs the outcome as today, and the entry
keeps the icon it had.

### 5.4 The app-list download (T7)

`downloadAssetLinks` calls `clients.startDownload()` before its existing `try`, and creates its call through
`download.clientFor(url.toUri())`; the rest is unchanged:

```kotlin
val download = try { clients.startDownload() } catch (e: NetworkUnknownException) {
    return AssetLinksDownload.Failed("network unknown", e)
}
```

`DigitalAssetLinks` logs this result with its existing WARN line, and the app check shows the error for a list that
cannot be downloaded. A cancel through `onCall` still ends as `Failed("fetch failed", e)`.

## 6. Error handling, validation, invariants, edge cases

### 6.1 Failures

| Operation | Failure | Recoverable? | Caller receives | Log |
|---|---|---|---|---|
| `Nat64Prefix.of` | not 16 bytes, length not RFC 6052 | — | null | none |
| `reportedNat64Prefix` | length not RFC 6052, or not 16 bytes | — | `NetworkUnknownException` | none (the reader logs) |
| `AddressPolicy.allowed` | none (total) | — | true or false | none |
| `ActiveNetworkPrefixReader.read` | a `ConnectivityManager` or `LinkProperties` call throws | yes, the next download reads again | `NetworkUnknownException` (M11) | ERROR `Net: network state unavailable (‹exception class›)`, once per process |
| `ActiveNetworkPrefixReader.read` | reported prefix length not RFC 6052 | yes, once Android reports another or none | `NetworkUnknownException` (M11) | ERROR `Net: unusable NAT64 prefix length`, once per process; the prefix itself is not logged |
| `ActiveNetworkPrefixReader.read` | no active network, or its `LinkProperties` null | — (not a failure) | null; the lookup then fails as today | none |
| `HttpClients.startDownload` | the reader throws | yes, the next download | `NetworkUnknownException` | none |
| `OkHttpHttpsGetter.open` | `NetworkUnknownException` | the next run | a session that returns `Error(NETWORK_UNKNOWN)`; the run returns `NotFound` | `NetworkUnknown` in the favicon outcome line (INFO, as today) |
| `downloadAssetLinks` | `NetworkUnknownException` | the next app check | `Failed("network unknown", e)`; the app check's list-cannot-be-downloaded error | `DAL:` WARN line, as today |
| `CheckingDns.lookup` | refused address | the next download | `PrivateAddressException` | as today (`PrivateAddress`) |

### 6.2 External input

- **The reported prefix** (from Android): optional; 16 raw bytes and a length; accepted only for the RFC 6052
  lengths; bits beyond the length are ignored; any other length makes the download fail (M11).
- **Resolved addresses** (from DNS): validated by `AddressPolicy` as before; with a prefix, per §3.2. Reserved bits
  are not validated (M8).

### 6.3 Invariants and their owners

- *Every lookup of a download uses the prefix read when it started:* `HttpClients` (`Download` holds the prefix and
  selects the client), because only it hands out clients; `FaviconFetcher` uses one session per run, and
  `downloadAssetLinks` one `Download` per call.
- *No production `HttpClients` runs without the reader:* the constructor parameter has no default.
- *No download runs when the prefix cannot be read:* `HttpClients.startDownload` throws before any client exists
  (M11); every reader exception becomes `NetworkUnknownException` there.
- *The network information is never stored or logged:* `ActiveNetworkPrefixReader` reads it per call and keeps only
  the two log flags (M10).
- *The decoding is correct:* `Nat64Prefix`, `reportedNat64Prefix` and `AddressPolicy`, pure and unit-tested.

### 6.4 Edge cases

- The network switches, or its prefix appears, changes or disappears, after the read: the download keeps the prefix
  it read, and its lookups run on the new default network under that prefix (M4). The next download reads again.
- Android reports the prefix only some time after the network became the active network: a download that starts
  before reads no prefix and is decided as today (M14).
- A reported prefix shorter than /96 that contains `64:ff9b::/96` decodes Well-Known-Prefix addresses at its own
  position; some that are allowed today are then refused (§3.2, M1, M7).
- The reported prefix is `64:ff9b::/96`: same results as today.
- The reported prefix is inside `64:ff9b:1::/48` or `fc00::/7`: every address in it stays refused (M7).
- A VPN is on: the VPN's own prefix counts, usually none (M9).
- Several downloads at once (an icon list, an app check): each reads its own prefix.
- An idle pooled connection opened before a network change can be reused by a later download whose client is the
  same (the same prefix or none, or the same proxy); its address was checked when it was opened (M13). On a lost
  network such a connection usually fails and OkHttp opens a new one through the download's client.
- OkHttp's automatic resends of a call stay on its client, so they use the download's prefix.
- A proxy is configured: the prefix is still read, and the download fails when it cannot be read (M11).

## 7. Documentation (M2, M9, M10, M12, M14)

- `TECHNICAL.md` *Security model › Site icons*: after the sentence on the fixed embedded forms, add that when the
  active network reports a NAT64 prefix at the start of a download (Android's `LinkProperties.getNat64Prefix()`), an
  address inside it is refused when the IPv4 address at the RFC 6052 position for its length (/32 to /96) is refused,
  and otherwise decided by the rule above; that the prefix read at the start applies to the whole download, also if
  the network changes during it, and the next download reads it again; that a download which starts before Android
  has found the network's NAT64 prefix, shortly after connecting, does not recognise it; and that downloads fail
  while KeltKey cannot read the network's NAT64 prefix. Replace the sentence "A NAT64 prefix that a network operator
  chose itself is not recognised …" by: a NAT64 prefix that Android does not report for the active network, for
  example one that only a VPN's underlying network or a VPN's DNS uses, is not recognised, and the operator of that
  network or VPN is responsible for DNS rebinding protection there. The `64:ff9b:1::/48` sentences stay.
- `TECHNICAL.md` *Security model*, bullet on browsers and apps: after "a site whose name resolves to an address the
  address rule refuses (see *Site icons*) gets the error for a list that cannot be downloaded", add that a download
  that cannot start because KeltKey cannot read the network's NAT64 prefix gets the same error.
- `TECHNICAL.md` *Security model*: a bullet **Network state permission** after *Camera permission*: KeltKey declares
  `ACCESS_NETWORK_STATE` (granted at install) only to read the active network's NAT64 prefix for the address rule at
  the start of each download; it never stores or logs it.
- `TECHNICAL.md` *Specs*: a row `| — | The active network's NAT64 prefix in the address rule | nat64-network-prefix |`.
- KDoc: `AddressPolicy` (the reported prefix, §3.1, without the old "not recognised (M5)" sentence), `CheckingDns`
  (the prefix comes from the download), `HttpClients` (`Download`, per-prefix clients, the unknown state, and the
  proxy rule now in `clientFor`), `OkHttpHttpsGetter`, `downloadAssetLinks` and `DigitalAssetLinks` (one download
  each, the results).
- The spec folder `global-addresses-and-unlisted-origins` is not edited (M12).

## 8. Testing (T8)

| Test | Cases |
|---|---|
| `net/Nat64PrefixTest` (new) | each RFC 6052 length accepted; 0, 31, 33, 72, 128 and a 4-byte address rejected (null); bits beyond the length cleared (`2a02:db8:64::ffff/96` equals `2a02:db8:64::/96`); `contains` at the first and last address of the prefix and one outside each side; `embeddedIpv4` for each length; changing the input array after `of` changes nothing; `reportedNat64Prefix`: null address gives null, each RFC 6052 length gives the prefix, length 72 and a 4-byte address throw `NetworkUnknownException` |
| `net/AddressPolicyTest`, injected prefixes | the table below; each refused address allowed with `prefix = null`; with the /96 prefix, `2a02:db8:65::a00:1` (outside) allowed; prefix `64:ff9b::/96` gives today's results; every existing case unchanged with `prefix = null`; M7: prefix `fd00:64::/96` with `fd00:64::808:808` refused, prefix `64:ff9b:1::/96` with `64:ff9b:1::808:808` refused; M8: with `2a02:db8:48::/48`, `2a02:db8:48:a00:ff00:100::` (byte 8 = `ff`) refused and `2a02:db8:48:808:ff08:800::` allowed; with `2a02:db8::/32`, `2a02:db8:a00:1::1` (suffix not zero) refused; with `2a02:db8:64::/96`, `2a02:db8:64:0:ff00::a00:1` (byte 8 = `ff`) is outside the prefix and allowed, as without a prefix; prefix `64:ff9b::/64`: `64:ff9b::808:808` refused (embeds `0.0.0.8`), allowed with `prefix = null` |
| `net/CheckingDnsTest` | with the /96 prefix: public A plus `2a02:db8:64::a00:1` refused; public A plus `2a02:db8:64::808:808` returned unchanged |
| `net/HttpClientsTest` | with a fake reader and `TlsTestServer`: a download under `2a02:db8:64::/96` fails with `PrivateAddressException` in the cause chain for a name resolving to `2a02:db8:64::a00:1` and gets a response for one resolving to `2a02:db8:64::808:808`; the reader is called once per `startDownload` and not per `clientFor`; two downloads with the same prefix get the same direct client, with different prefixes different clients sharing one pool; a download started after the fake's prefix changed uses the new one while an earlier `Download` keeps its own; a reader that throws `NetworkUnknownException` or a `RuntimeException` makes `startDownload` throw `NetworkUnknownException` with no lookup; the existing proxy and settings cases rewritten against `Download.clientFor` with the same assertions |
| `favicon/FaviconFetcherTest` | the fakes implement `open()`; a run whose first get returns `NetworkUnknown` makes no further get and returns `NotFound` with that one attempt, for `fetch` and `fetchImage`; `open()` is called once per run |
| `favicon/OkHttpHttpsGetterTest` | a reader that throws gives `NetworkUnknown` for every get with no lookup; the `PrivateAddress` case under the injected /96 prefix |
| `verification/AssetLinksDownloadTest` | an unknown state returns `Failed("network unknown", NetworkUnknownException)` with no lookup; under the injected /96 prefix a name resolving to `2a02:db8:64::a00:1` returns `Failed("fetch failed", …)` with `PrivateAddressException` as the cause; the existing cases unchanged with `Nat64PrefixReader.NONE` |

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
`ActiveNetworkPrefixReader` and `AppContainer` are covered by the build and lint (`MissingPermission`). There is no
device check (M6).
