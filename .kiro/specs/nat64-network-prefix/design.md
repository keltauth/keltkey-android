# KeltKey — Design: the network's NAT64 prefix in the address rule

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [global-addresses-and-unlisted-origins design](../global-addresses-and-unlisted-origins/design.md) · [okhttp design](../okhttp/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M13**, its technical decisions **T1–T8**, its open
questions **Q1–Q3**. Decisions of earlier specs are always qualified with their spec folder name. In code comments
the first citation is qualified (`nat64-network-prefix M1`).

## 0. Decision log (authority)

### Maintainer decisions

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MUST | **When a download starts and NAT64 prefixes are found for the network, an address inside any found prefix is judged by the IPv4 address embedded at the RFC 6052 position for that prefix's length (/32, /40, /48, /56, /64 or /96), and the host is refused when that IPv4 address is refused.** Every prefix that the discovery finds is used. | **global-addresses-and-unlisted-origins M5** and **§3.7**, as far as a NAT64 prefix that a network operator chose itself is not recognised; **global-addresses-and-unlisted-origins Requirement 7.2**, as far as `TECHNICAL.md` states that limit |
| M2 | MUST | **The documentation describes the new behaviour:** `TECHNICAL.md` *Security model* and *Site icons*, and the code comments that state the old limit. | **global-addresses-and-unlisted-origins M13**, as far as `TECHNICAL.md` carries the limit of its M5 |
| M3 | MUST | **The network's NAT64 prefix is determined at the beginning of a download.** | — |
| M4 | MAY | **The prefixes are determined once, at the beginning of each download, and nothing more.** A network change during a download, or a change of the prefixes during it, changes nothing for that download; the next download determines them again. No download is aborted because of a network change. | — |
| M5 | MAY | **No prefix found: nothing more to do.** The Well-Known Prefix `64:ff9b::/96` and the other fixed forms are still decoded as today. | — |
| M6 | MAY | **Unit tests are enough; this change has no device check.** | — |
| M7 | MAY | **A found prefix only adds refusals.** An address in a found prefix whose embedded IPv4 address is allowed is decided by the existing address rule, so nothing it refuses becomes allowed (for example a found prefix inside `fc00::/7` or `64:ff9b:1::/48` stays refused). | — |
| M8 | MAY | **Reserved bits are ignored.** The IPv4 address is read at its RFC 6052 position also when byte 8 (bits 64–71) or the suffix after the IPv4 address is not zero. | — |
| M9 | MAY | **Discovery by KeltKey's own lookup:** the prefixes are found by a lookup of `ipv4only.arpa` through the system resolver at the start of each download (RFC 7050). KeltKey uses no Android network API for it (`ConnectivityManager`, `LinkProperties`) and declares no `android.permission.ACCESS_NETWORK_STATE`. | — |
| M10 | MAY | **No cache in KeltKey:** one lookup per download; the system resolver's per-network cache answers repeated lookups. | — |
| M11 | MUST | **Fail closed.** When the network's NAT64 prefixes cannot be determined, the download does not start and counts as a failed download. | — |
| M12 | MUST | **Spec `global-addresses-and-unlisted-origins` stays unchanged.** Its statements of the old limit are overruled by M1 and M2 of this spec, not edited. | — |
| M13 | MAY | **A connection opened before a network change may be reused after it** by a download whose client is the same (the same found prefixes or none, or the same proxy); its address was checked when it was opened. | — |

### Open questions for the maintainer

**Q1. Which lookup failures count as "cannot be determined" (M11)?** `Dns.SYSTEM` reports every failure of a
lookup as `UnknownHostException`: no network, a timeout, a server failure, a name that does not exist, and a name
with no address of a family the phone can use. These cases cannot be told apart through it.

- **(a) Every exception of the discovery's lookup fails the download.** Strictest reading of M11; no download runs
  without a known answer. Cost: on a network where `ipv4only.arpa` does not resolve but other names do, every
  download fails. Known cases are an IPv6-only network without DNS64 (Android's lookup asks only for the address
  families the network can reach, so it asks for no A record, and the name has no AAAA record; the lookup fails
  although IPv6-only sites are reachable) and a resolver that filters or
  does not forward `.arpa` names. Offline, the download fails as it does today. A transient failure fails that one
  download; the user tries again.
- **(b) `UnknownHostException` means "no prefix found"** (the download runs under M5); any other exception (for
  example a `RuntimeException` of the lookup) fails the download. Downloads keep working on the networks of (a).
  Cost: when the discovery fails transiently on a DNS64 network with an operator prefix while the download's own
  lookup then succeeds, that one download is decided without the prefix, which is the gap this change closes. An
  attacker who controls only a name's authoritative server cannot cause the discovery to fail, because the network's
  DNS64 answers `ipv4only.arpa` itself. This reading needs M11 restated, since such a download runs although the
  prefixes were not determined.

**Q2. Downloads whose hops go through a proxy.** M3 places the discovery at the beginning of every download. Today
a download whose hops all go through an HTTP or SOCKS proxy makes no DNS lookup on the phone at all.

- **(a) Discover at the start of every download**, also when the proxy setting names a proxy (as M3 says; this
  design, §5.1). Simple: one place, before the first hop. Cost: with a proxy configured, the local network's
  resolver sees one `ipv4only.arpa` lookup per download (repeats within the cache lifetime are answered on the
  phone), which reveals when KeltKey downloads something but no site name; under Q1 (a), a failed discovery also
  fails a download that the proxy could have made.
- **(b) Discover only when the download makes its first direct connection**: inside the checking lookup of its first
  direct hop, once per download, before that hop's own lookup. No lookup and no failure for proxied downloads; the
  discovery runs inside the OkHttp call, so the call's cancel and timeout cover it exactly as the hop's own lookup.
  Cost: the prefixes are determined at the first direct lookup instead of at the beginning, so M3 needs restating
  ("before the first direct connection of a download"); each download needs its own `Dns` instance, so OkHttp no
  longer reuses a pooled connection across downloads (T5 goes away); one more state per download (found or not yet).

**Q3. The privacy texts.** The discovery is a DNS lookup that a download did not make before. The privacy texts
(`app_privacy_network_*`, 36 languages, the German version legally binding) mention no DNS lookup today, not even
the lookup of the site's own name.

- **(a) No change of the privacy texts;** `TECHNICAL.md` *Site icons* documents the lookup. The lookup carries no site
  name and happens only within a download the user asked for, and the resolver already sees the site's name.
  Cost: under Q2 (a) with a proxy, the lookup is a contact the privacy texts do not describe.
- **(b) A sentence in `app_privacy_network_intro`** that each download first asks the phone's DNS resolver for the
  name `ipv4only.arpa`, to recognise the network's NAT64 prefix. Complete; cost: a change of the legally binding text
  and of every translation, for a lookup without personal data.

### Technical decisions

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **`Nat64Prefix` is a pure value type** in `net/`: 16 bytes with every bit beyond the length cleared, and the length, accepted only for the RFC 6052 lengths. It knows whether an address is inside it and where its embedded IPv4 address is. | — | §3.1 |
| T2 | **`AddressPolicy.allowed(address, prefixes: Set<Nat64Prefix> = emptySet())`** refuses an address inside a prefix of `prefixes` whose embedded IPv4 address the IPv4 rule refuses, and otherwise applies today's rule; with no prefix it is exactly today's rule, so every existing test and caller is unchanged. | — | §3.2 |
| T3 | **The discovery is a pure reading of a lookup's answer.** `nat64PrefixesIn(answer)` takes every IPv6 address of the answer and every RFC 6052 length at whose position `192.0.0.170` or `192.0.0.171` stands, and returns the set of those prefixes. `discoverNat64Prefixes(lookup)` calls `lookup("ipv4only.arpa")` and reads its answer. The lookup is the same function that the direct clients' `CheckingDns` uses, so the discovery sees what the downloads' own lookups see. | — | §4 |
| T4 | **A download is a `Download` of `HttpClients`.** `HttpClients.startDownload()` runs the discovery once (M3) and returns a `Download` that holds the found prefixes; `Download.clientFor(uri)` applies today's proxy rule and returns the direct client of those prefixes. `forUri` is removed. | **okhttp T3**, as far as `HttpClients` has exactly one direct client and `forUri(uri)` returns it | §5.1 |
| T5 | **One direct client per set of found prefixes.** The direct client for a set (the empty set included) is built once and cached, at most 16 sets; its `CheckingDns` applies that set. Clients share the base client's pool; OkHttp reuses a pooled connection only for the same `Dns` instance, so a connection opened under one set is not reused under another. | **okhttp T3**, as far as there is exactly one direct client | §5.2 |
| T6 | **The favicon pipeline gets one session per run.** `HttpsGetter.open()` returns an `HttpsSession` over one `Download`; `FaviconFetcher` opens it when a `fetch` or `fetchImage` run starts. When the discovery fails, every `get` of the session returns `Error(NAT64_UNKNOWN)` without a request, and the run ends at that result. | — | §5.3 |
| T7 | **Results and logs of a failed discovery:** an icon or picture run returns `NotFound` with one `Nat64Unknown` attempt; an app-list download returns `Failed("nat64 unknown", Nat64DiscoveryException)`, which the app check shows as a list that cannot be downloaded. No new string and no new log line: the existing favicon outcome line and `DAL:` WARN line carry the result. The found prefixes are never logged or stored. | — | §5.3, §5.4, §6.1 |
| T8 | **Unit tests** cover `Nat64Prefix`, the discovery with a fake lookup, `AddressPolicy`, `CheckingDns`, `HttpClients`, `FaviconFetcher`, `OkHttpHttpsGetter` and `downloadAssetLinks`. Everything runs on the JVM; there is no device check (M6). | — | §8 |

## 1. Overview

The address rule gets an optional second input: the NAT64 prefixes that a lookup of `ipv4only.arpa` through the
system resolver shows when the download starts (RFC 7050). `HttpClients.startDownload()` runs that discovery once
per download and returns a `Download` whose direct client has a `CheckingDns` that applies `AddressPolicy` with the
found prefixes. The favicon pipeline and the app-list download start one `Download` each. A found prefix only adds
refusals (M7). With no found prefix, every result is the one of today (M5). When the discovery fails, the download
fails before any lookup of its host (M11; which failures count is Q1). A network change during a download does not
affect it, and the next download runs the discovery again (M4).

**Technology stack (locked):** the app's own: Kotlin, AGP 9.5.3, OkHttp 5.5.1 (`Dns.SYSTEM` for the lookup), JVM unit
tests with JUnit 4. No Android framework class, new dependency, permission, string, database schema, stored setting
or notification channel.

## 2. Files

| File | Change |
|---|---|
| `net/Nat64Prefix.kt` | new: `Nat64Prefix` (T1, §3.1) |
| `net/Nat64Discovery.kt` | new: `nat64PrefixesIn`, `discoverNat64Prefixes`, `Nat64DiscoveryException` (T3, §4) |
| `net/AddressPolicy.kt` | `allowed(address, prefixes)` (T2, §3.2); KDoc |
| `net/HttpClients.kt` | constructor parameter `discover`, `startDownload()`, `Download`, the per-set clients (T4, T5, §5.1, §5.2); `forUri` removed; KDoc |
| `net/CheckingDns.kt` | KDoc only |
| `favicon/HttpsGetter.kt` | `HttpsGetter.open()`, `HttpsSession`, `NAT64_UNKNOWN` (T6) |
| `favicon/OkHttpHttpsGetter.kt` | the session over a `Download` (§5.3); KDoc |
| `favicon/FaviconFetcher.kt` | one session per run; the run ends at `Nat64Unknown` (§5.3) |
| `verification/AssetLinksDownload.kt` | one `Download` per call; `Failed("nat64 unknown", …)` (§5.4); KDoc |
| `verification/DigitalAssetLinks.kt` | KDoc only |
| tests under `app/src/test/java/app/keltkey/` | §8; `net/TlsTestServer.clients` takes a `discover`, default `{ emptySet() }` |
| `TECHNICAL.md` | §7 |

Source paths without a prefix are under `app/src/main/java/app/keltkey/`. `AppContainer` (`HttpClients()` keeps its
defaults), the manifest, `UrlPolicy`, `FaviconService`, `AppCheck`, the activities, every `values*/strings.xml`
(unless Q3 (b)), the blocks of global-addresses-and-unlisted-origins §3.2–§3.4 and the spec folder
`global-addresses-and-unlisted-origins` (M12) are unchanged.

## 3. The address rule with found prefixes (M1, M7, M8, T1, T2)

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
    // equals and hashCode over (masked bytes, length), so a set of prefixes can key the client cache (T5)
    companion object {
        val LENGTHS = listOf(32, 40, 48, 56, 64, 96)
        /** Null when [address] is not 16 bytes or [length] is not in [LENGTHS]; the bits beyond [length] are cleared. */
        fun of(address: ByteArray, length: Int): Nat64Prefix?
        /** The 4 bytes of [address] at the positions of §3.1 for [length]; [address] is 16 bytes, [length] in [LENGTHS]. */
        fun ipv4At(address: ByteArray, length: Int): ByteArray
    }
}
```

`of` copies its input, so a caller cannot change a prefix afterwards; `embeddedIpv4` and `ipv4At` return a new
array. `embeddedIpv4(a)` is `ipv4At(a, length)`.

### 3.2 `AddressPolicy.allowed(address, prefixes)` (T2)

For a 16-byte address: for each prefix of `prefixes` that contains it, the embedded IPv4 address is read; when the
IPv4 rule refuses any of them, the address is refused (M1). Otherwise the existing IPv6 rule decides (embedded forms
first, then the blocks), M7. For an address no prefix contains, a 4-byte address, or an empty set, the existing rule
decides unchanged. `allowed` stays total: it never throws and does no I/O. `CheckingDns`' default `allowed`
(`AddressPolicy::allowed`) keeps compiling with the defaulted second parameter.

Consequences: a found prefix equal to `64:ff9b::/96` gives the same results as today. A found prefix shorter than
/96 that contains `64:ff9b::/96` (for example `64:ff9b::/64`) decodes a Well-Known-Prefix address at its own RFC 6052
position (M1) and refuses it when that reading is refused: `64:ff9b::808:808` embeds `0.0.0.8` at the /64 position
and is refused, although today's rule allows it. A found prefix inside `fc00::/7` or `64:ff9b:1::/48` refuses every
address in it, as today (M7). A found prefix inside 6to4 `2002::/16` or Teredo `2001::/32` refuses an address when
either the RFC 6052 IPv4 address or the form's own embedded addresses are refused (M7).

## 4. The discovery (M3, M9, M10, M11, T3)

### 4.1 What the lookup returns

RFC 7050 §2.2 reserves `ipv4only.arpa`, whose only records are the A records `192.0.0.170` and `192.0.0.171`. A
DNS64 service synthesises AAAA records for it as for any IPv4-only name, so each AAAA record of the answer carries
one of the two addresses at the RFC 6052 position of the prefix the service uses (RFC 7050 §3). Several AAAA records
with different prefixes are possible when the DNS64 service uses several prefixes.

`Dns.SYSTEM.lookup` is `InetAddress.getAllByName`, which on Android goes through the system resolver
(`getaddrinfo`) of the app's default network, with that network's DNS servers, Private DNS and Android's own DNS64
synthesis, and with the resolver's per-network cache (M10). The download's own lookups take the same path, through
the same `lookup` function of `HttpClients`. So the discovery sees the prefix that synthesises the addresses the
download's lookups get, provided that this path synthesises `ipv4only.arpa` as RFC 7050 requires of a DNS64; a path
that does not is the limit documented in §7. On a network without DNS64 the answer holds only the two A records, or
the lookup fails (Q1). With a VPN on, the default network and its DNS are the VPN's, for the discovery and the
downloads alike. The lookup is blocking and goes to the resolver only; KeltKey never connects to an address of its
answer.

### 4.2 API

```kotlin
/** The NAT64 prefixes that an answer for ipv4only.arpa shows (nat64-network-prefix T3, RFC 7050 §3). Pure. */
fun nat64PrefixesIn(answer: List<InetAddress>): Set<Nat64Prefix>

/** One discovery (M3, M9): lookup("ipv4only.arpa"), read by nat64PrefixesIn. Blocking. Throws Nat64DiscoveryException (M11, Q1). */
fun discoverNat64Prefixes(lookup: (String) -> List<InetAddress>): Set<Nat64Prefix>

/** The network's NAT64 prefixes cannot be determined (nat64-network-prefix M11). */
class Nat64DiscoveryException(cause: Throwable) : IOException(null, cause)
```

`nat64PrefixesIn`: 4-byte addresses are skipped. For each 16-byte address and each length of `Nat64Prefix.LENGTHS`,
when `Nat64Prefix.ipv4At(address, length)` is `192.0.0.170` or `192.0.0.171`, `Nat64Prefix.of(address, length)` is
added. An address with the well-known address at several positions adds a prefix for each, as M1 uses every found
prefix and each only adds refusals (M7). An IPv6 address with neither well-known address at any position adds
nothing: its prefix cannot be read, and the address rule decides the download's own addresses as without it. Byte 8
is not checked (M8). An empty answer gives the empty set.

`discoverNat64Prefixes`: calls `lookup("ipv4only.arpa")` once.

- An `UnknownHostException`: under Q1 (a) it is wrapped in `Nat64DiscoveryException` and thrown; under Q1 (b) the
  result is the empty set.
- Any other exception (a `RuntimeException` of a lookup, for example a `SecurityException`): wrapped in
  `Nat64DiscoveryException` and thrown, under either answer.
- Otherwise `nat64PrefixesIn(answer)`.

## 5. Downloads (M3, M4, M11, M13, T4–T7)

### 5.1 `HttpClients` and `Download` (T4)

```kotlin
class HttpClients(
    lookup: (String) -> List<InetAddress> = Dns.SYSTEM::lookup,
    private val proxies: () -> ProxySelector? = { ProxySelector.getDefault() },
    private val discover: () -> Set<Nat64Prefix> = { discoverNat64Prefixes(lookup) },
    configure: OkHttpClient.Builder.() -> Unit = {},
) {
    /** Runs the discovery once (M3). Throws Nat64DiscoveryException (M11). */
    fun startDownload(): Download
}

/** One download (nat64-network-prefix T4): the prefixes found at its start, for every hop and resend. Thread-safe. */
class Download internal constructor(val prefixes: Set<Nat64Prefix>, private val clients: HttpClients) {
    /** The client for [uri] under the proxy rule: the direct client of [prefixes], or the proxy's client. */
    fun clientFor(uri: URI): OkHttpClient
}
```

`discover` defaults to the discovery through the same `lookup` that the direct clients use, so `AppContainer`'s
`HttpClients()` needs no change and the discovery and the downloads cannot use different resolvers by accident.
`configure` stays last, so `TlsTestServer`'s trailing lambda still binds to it. `startDownload` calls `discover()` and
lets its `Nat64DiscoveryException` pass; a `RuntimeException` from `discover` is wrapped in `Nat64DiscoveryException`
too, so every injected discovery fails closed. The proxy rule of today's `forUri` (first entry of
`ProxySelector.select`, `IllegalArgumentException` as no proxy) is unchanged and moves into `clientFor`. With a proxy
the client and its `Dns.SYSTEM` are as before. Under Q2 (a) the discovery runs also when every hop of the download
goes through a proxy, and a failed discovery fails that download as well. Q2 (b) would replace this section and §5.2
(see Q2).

The discovery runs on the caller's thread: `downloadAssetLinks` runs inside `withContext(Dispatchers.IO)`, and
`FaviconFetcher.fetch` / `fetchImage` run on `Dispatchers.IO` from `FaviconService`, so it never blocks the main
thread.

### 5.2 Clients per set of prefixes (T5)

`HttpClients` keeps the direct client of today for the empty set (built with `AddressPolicy.allowed(it, emptySet())`)
and a `ConcurrentHashMap<Set<Nat64Prefix>, OkHttpClient>` for non-empty sets, filled by `computeIfAbsent` with
`base.newBuilder().proxy(NO_PROXY).dns(CheckingDns(lookup) { AddressPolicy.allowed(it, prefixes) }).build()`. The
key is an immutable copy of the set. While the map holds 16 entries, a new set gets a client that is not cached; it
is correct, and only loses connection reuse with later downloads. This bounds the memory if a resolver keeps
changing its answer. All clients share the base client's pool and dispatcher. OkHttp reuses a pooled connection only
when its `Address` is equal, which includes the `Dns` instance, so a connection opened under one set is not reused
under another; a connection is reused across a network change only by a download with the same set, or the same
proxy (M13).

### 5.3 Site icons and code pictures (T6, T7)

```kotlin
fun interface HttpsGetter { fun open(): HttpsSession }
fun interface HttpsSession { fun get(url: URI, maxBytes: Int, truncate: Boolean, deadlineMillis: Long): HttpResponse }
const val NAT64_UNKNOWN = "Nat64Unknown"
```

`OkHttpHttpsGetter.open()` calls `clients.startDownload()`. On success the session's `get` is today's `get` with
`download.clientFor(url)` in place of `clients.forUri(url)`. On `Nat64DiscoveryException` it returns a session whose
every `get` returns `Error(NAT64_UNKNOWN)` without a request. `FaviconFetcher`'s `Run` opens the session when it is
created (one per `fetch` and per `fetchImage`); after a `NAT64_UNKNOWN` result it records that attempt, tries no
further source or hop and returns `NotFound(attempts)`. `FaviconService` logs the outcome as today, and the entry
keeps the icon it had. The discovery's time counts against the run's time budget: the first `get` checks the
deadline as today.

### 5.4 The app-list download (T7)

`downloadAssetLinks` calls `clients.startDownload()` before its existing `try`, and creates its call through
`download.clientFor(url.toUri())`; the rest is unchanged:

```kotlin
val download = try { clients.startDownload() } catch (e: Nat64DiscoveryException) {
    return AssetLinksDownload.Failed("nat64 unknown", e)
}
```

`DigitalAssetLinks` logs this result with its existing WARN line, and the app check shows the error for a list that
cannot be downloaded. A cancel during the discovery takes effect when the lookup returns: the call then reaches
`onCall`, whose holder cancels it at once, and `ensureActive()` ends the download as the caller's cancellation. This
is the behaviour of today's lookup inside the call, which is not interruptible either. A cancel through `onCall`
still ends as `Failed("fetch failed", e)`.

## 6. Error handling, validation, invariants, edge cases

### 6.1 Failures

| Operation | Failure | Recoverable? | Caller receives | Log |
|---|---|---|---|---|
| `Nat64Prefix.of` | not 16 bytes, length not RFC 6052 | — | null | none |
| `nat64PrefixesIn` | none (total) | — | a set, possibly empty | none |
| `AddressPolicy.allowed` | none (total) | — | true or false | none |
| `discoverNat64Prefixes` | `UnknownHostException` | yes, the next download looks up again | Q1 (a): `Nat64DiscoveryException`; Q1 (b): the empty set | none |
| `discoverNat64Prefixes` | any other exception of the lookup | yes, the next download | `Nat64DiscoveryException` (M11) | none |
| `HttpClients.startDownload` | `discover` throws | yes, the next download | `Nat64DiscoveryException` | none |
| `OkHttpHttpsGetter.open` | `Nat64DiscoveryException` | the next run | a session that returns `Error(NAT64_UNKNOWN)`; the run returns `NotFound` | `Nat64Unknown` in the favicon outcome line (INFO, as today) |
| `downloadAssetLinks` | `Nat64DiscoveryException` | the next app check | `Failed("nat64 unknown", e)`; the app check's list-cannot-be-downloaded error | `DAL:` WARN line, as today |
| `CheckingDns.lookup` | refused address | the next download | `PrivateAddressException` | as today (`PrivateAddress`) |

Nothing in `net/` logs, as today; the found prefixes are never logged.

### 6.2 External input

- **The answer for `ipv4only.arpa`** (from the system resolver): optional records; 4-byte addresses ignored; a
  16-byte address gives a prefix only at a position holding `192.0.0.170` or `192.0.0.171`; any number of records
  and prefixes is accepted, and the client cache bounds what it keeps (§5.2). Nothing of the answer is connected to,
  stored or logged.
- **Resolved addresses of the download** (from DNS): validated by `AddressPolicy` as before; with found prefixes, per
  §3.2. Reserved bits are not validated (M8).

### 6.3 Invariants and their owners

- *Every lookup of a download uses the prefixes found when it started:* `HttpClients` (`Download` holds the prefixes
  and selects the client), because only it hands out clients; `FaviconFetcher` uses one session per run, and
  `downloadAssetLinks` one `Download` per call.
- *The discovery and the downloads use the same resolver:* `HttpClients`, whose default `discover` uses its own
  `lookup`.
- *No download runs when the discovery fails:* `HttpClients.startDownload` throws before any client exists (M11);
  every exception of `discover` becomes `Nat64DiscoveryException` there.
- *The decoding is correct:* `Nat64Prefix`, `nat64PrefixesIn` and `AddressPolicy`, pure and unit-tested.

### 6.4 Edge cases

- The network switches, or its DNS64 prefixes change, after the discovery: the download keeps its prefixes, and its
  lookups run on the new default network under them (M4). The next download runs the discovery again.
- The resolver's cache still holds the answer of the previous network: Android keeps one cache per network, so a
  new network starts with an empty cache (M10).
- The DNS64 service uses `64:ff9b::/96`: same results as today.
- A found prefix shorter than /96 contains `64:ff9b::/96`: Well-Known-Prefix addresses are decoded at its own
  position too; some that are allowed today are then refused (§3.2, M1).
- A found prefix lies inside `64:ff9b:1::/48` or `fc00::/7`: every address in it stays refused (M7).
- The DNS64 service uses several prefixes: each found prefix applies (M1).
- A found /32 or /40 prefix covers native IPv6 hosts of the operator: RFC 6052 dedicates a Network-Specific Prefix to
  translation, so this happens only on a misconfigured network; such a host is then judged by the bits at the
  IPv4 position and may be refused.
- Android has the network's prefix (for example from a router advertisement) but no DNS64 synthesises
  `ipv4only.arpa` on the system resolver's path: no prefix is found, and neither are the download's addresses in it
  synthesised on that path, so the download is decided as today.
- Several downloads at once (an icon list, an app check): each runs its own discovery; the resolver's cache answers
  the repeats.
- An idle pooled connection opened before a network change can be reused by a later download whose client is the
  same (M13). On a lost network such a connection usually fails and OkHttp opens a new one through the download's
  client.
- OkHttp's automatic resends of a call stay on its client, so they use the download's prefixes.
- A proxy is configured: under Q2 (a) the discovery still runs, and a failed discovery fails the download (M11).

## 7. Documentation (M2, M12)

- `TECHNICAL.md` *Security model › Site icons*:
  - Replace "(global-addresses-and-unlisted-origins M1–M5)" by "(global-addresses-and-unlisted-origins M1–M4;
    nat64-network-prefix M1)".
  - After the sentence on the fixed embedded forms, add: at the start of each download KeltKey looks up
    `ipv4only.arpa` through the phone's resolver (RFC 7050); for each NAT64 prefix that the answer shows, of any
    RFC 6052 length (/32, /40, /48, /56, /64 or /96), an address inside it is refused when the IPv4 address it embeds
    at the RFC 6052 position for that length is refused, and otherwise decided by the rule above; the prefixes found
    at the start apply to the whole download, also if the network changes during it, and the next download looks
    them up again; a download fails when that lookup fails (worded per the answer to Q1, and per Q2 for proxied
    downloads).
  - Replace the sentence "A NAT64 prefix that a network operator chose itself is not recognised …" by: a NAT64 prefix
    that does not appear in the phone's answer for `ipv4only.arpa` is not recognised, for example when a DNS64
    service does not synthesise that name; the operator of that DNS64 service is responsible for DNS rebinding
    protection there.
  - The `64:ff9b:1::/48` sentences stay.
- `TECHNICAL.md` *Security model*, bullet on browsers and apps: after "a site whose name resolves to an address the
  address rule refuses (see *Site icons*) gets the error for a list that cannot be downloaded", add that a download
  that cannot start because KeltKey cannot determine the network's NAT64 prefixes gets the same error.
- `TECHNICAL.md` *Specs*: a row `| — | The network's NAT64 prefix in the address rule | nat64-network-prefix |`.
- KDoc: `AddressPolicy` (the found prefixes, §3.1, without the old "not recognised (M5)" sentence), `CheckingDns`
  (the prefixes come from the download), `HttpClients` (the discovery, `Download`, the per-set clients, the failed
  discovery, and the proxy rule now in `clientFor`), `OkHttpHttpsGetter`, `downloadAssetLinks` and
  `DigitalAssetLinks` (one download each, the results).
- Privacy texts: per the answer to Q3.
- The spec folder `global-addresses-and-unlisted-origins` is not edited (M12).

## 8. Testing (T8)

| Test | Cases |
|---|---|
| `net/Nat64PrefixTest` (new) | each RFC 6052 length accepted; 0, 31, 33, 72, 128 and a 4-byte address rejected (null); bits beyond the length cleared (`2a02:db8:64::ffff/96` equals `2a02:db8:64::/96`); `contains` at the first and last address of the prefix and one outside each side; `embeddedIpv4` for each length; changing the input array after `of` changes nothing |
| `net/Nat64DiscoveryTest` (new) | `nat64PrefixesIn`: for each row of the table *Discovery answers*, the answer `[192.0.0.170, 192.0.0.171, ‹AAAA with .170›, ‹AAAA with .171›]` gives exactly that prefix; `64:ff9b::c000:aa` gives `64:ff9b::/96`; two AAAA records of different prefixes give both; `2a02:db8:c000:aa::c000:aa` gives `2a02:db8::/32` and `2a02:db8:c000:aa::/96`; `2a02:db8:64::1` and IPv4-only answers give the empty set; an empty answer gives the empty set. `discoverNat64Prefixes` with a fake lookup: it asks for `ipv4only.arpa` exactly once; a `RuntimeException` becomes `Nat64DiscoveryException`; an `UnknownHostException` gives the Q1 result |
| `net/AddressPolicyTest`, injected prefixes | the table *Injected prefixes*; each refused address allowed with no prefix; with the /96 prefix, `2a02:db8:65::a00:1` (outside) allowed; prefix `64:ff9b::/96` gives today's results; every existing case unchanged with no prefix; with the /96 and the /32 prefix injected together, `2a02:db8:64::a00:1` and `2a02:db8:a00:1::` refused; prefix `64:ff9b::/64`: `64:ff9b::808:808` refused (embeds `0.0.0.8`), allowed with no prefix. Where the implementation follows M7 and M8: M7, prefix `fd00:64::/96` with `fd00:64::808:808` refused and prefix `64:ff9b:1::/96` with `64:ff9b:1::808:808` refused; M8, with `2a02:db8:48::/48`, `2a02:db8:48:a00:ff00:100::` (byte 8 = `ff`) refused and `2a02:db8:48:808:ff08:800::` allowed, and with `2a02:db8::/32`, `2a02:db8:a00:1::1` (suffix not zero) refused. With `2a02:db8:64::/96`, `2a02:db8:64:0:ff00::a00:1` (byte 8 = `ff`) is outside the prefix and allowed, as with no prefix |
| `net/CheckingDnsTest` | with the /96 prefix: public A plus `2a02:db8:64::a00:1` refused; public A plus `2a02:db8:64::808:808` returned unchanged |
| `net/HttpClientsTest` | with a fake lookup and `TlsTestServer`: when the lookup answers `ipv4only.arpa` with `2a02:db8:64::c000:aa`, a download fails with `PrivateAddressException` in the cause chain for a name resolving to `2a02:db8:64::a00:1` and gets a response for one resolving to `2a02:db8:64::808:808`; `ipv4only.arpa` is looked up once per `startDownload` and not per `clientFor`; two downloads with the same prefixes get the same direct client, with different prefixes different clients sharing one pool; past 16 cached sets a new set still gets a correct, uncached client; a download started after the fake's answer changed uses the new prefixes while an earlier `Download` keeps its own; a `discover` that throws `Nat64DiscoveryException` or a `RuntimeException` makes `startDownload` throw `Nat64DiscoveryException` with no lookup of the download's host; the existing proxy and settings cases rewritten against `Download.clientFor` with `discover = { emptySet() }` and the same assertions |
| `favicon/FaviconFetcherTest` | the fakes implement `open()`; a run whose first get returns `Nat64Unknown` makes no further get and returns `NotFound` with that one attempt, for `fetch` and `fetchImage`; `open()` is called once per run |
| `favicon/OkHttpHttpsGetterTest` | a failed discovery gives `Nat64Unknown` for every get with no lookup of the host; the `PrivateAddress` case with the found /96 prefix |
| `verification/AssetLinksDownloadTest` | a failed discovery returns `Failed("nat64 unknown", Nat64DiscoveryException)` with no lookup of the host; with the found /96 prefix a name resolving to `2a02:db8:64::a00:1` returns `Failed("fetch failed", …)` with `PrivateAddressException` as the cause; the existing cases unchanged with `discover = { emptySet() }` |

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
