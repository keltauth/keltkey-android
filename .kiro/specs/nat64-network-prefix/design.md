# KeltKey — Design: the active network's NAT64 prefix in the address rule

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [global-addresses-and-unlisted-origins design](../global-addresses-and-unlisted-origins/design.md) · [okhttp design](../okhttp/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M6**, its open questions **Q1–Q8**, its technical
decisions **T1–T9**. Decisions of earlier specs are always qualified with their spec folder name. In code comments
the first citation is qualified (`nat64-network-prefix M1`).

## 0. Decision log (authority)

### Maintainer decisions

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MUST | **When a download starts and the active network reports a NAT64 prefix, an address inside that prefix is judged by the IPv4 address embedded at the RFC 6052 position for the prefix's length (/32, /40, /48, /56, /64 or /96), and the host is refused when that IPv4 address is refused.** | **global-addresses-and-unlisted-origins M5** and **§3.7**, as far as a NAT64 prefix that a network operator chose itself is not recognised and KeltKey does not read the network's prefix; **global-addresses-and-unlisted-origins Requirement 7.2**, as far as `TECHNICAL.md` states that limit |
| M2 | MUST | **The documentation describes the new behaviour:** `TECHNICAL.md` *Security model* and *Site icons*, and the code comments that state the old limit. | **global-addresses-and-unlisted-origins M13**, as far as `TECHNICAL.md` carries the limit of its M5 |
| M3 | MAY | **The network's NAT64 prefix is read at the beginning of a download.** | — |
| M4 | MAY | **A network change during a download aborts that download.** A retry, by the user or automatic, evaluates the prefix again. | — |
| M5 | MAY | **No prefix reported: nothing more to do.** The Well-Known Prefix `64:ff9b::/96` and the other fixed forms are still decoded as today. | — |
| M6 | MAY | **Unit tests are enough; this change has no device check.** | — |

### Open questions for the maintainer

None of these is decided. Each lists its options and their trade-offs; the design marks where an answer plugs in.

**Q1. An address in the reported prefix whose embedded IPv4 address is allowed.** M1 says when such an address is
refused, not when it is allowed. The question matters when the reported prefix lies in a block the address rule
refuses (an operator may use a Unique-Local prefix in `fc00::/7`, or a prefix inside `64:ff9b:1::/48`), or overlaps
another embedded form (6to4 `2002::/16`, Teredo `2001::/32`).
- *(a) Additive:* the address is refused when the embedded IPv4 address is refused, and otherwise decided by the
  existing rule. Nothing the rule refuses today becomes allowed. On a network whose NAT64 prefix is in `fc00::/7` or
  `64:ff9b:1::/48`, icons, pictures and app checks keep failing for every site without an IPv6 address of its own, as
  today.
- *(b) Decided by the embedded address,* as global-addresses-and-unlisted-origins M2 does for the fixed forms: allowed
  exactly when the embedded IPv4 address is allowed. Downloads work on such networks. It overrules
  global-addresses-and-unlisted-origins M3 for a reported prefix inside `64:ff9b:1::/48`, and it trusts Android's
  report: a wrong or forged prefix (for example from a rogue router advertisement, RFC 8781) could make an internal
  IPv6 address, such as a Unique-Local one, look like a translated public IPv4 address.
- *(c) Like (b), but only for a reported prefix inside `64:ff9b:1::/48`,* and (a) everywhere else: it fixes the
  documented breakage of the local-use prefix, where RFC 8215 reserves the block for NAT64, without trusting the report
  for other blocks.

**Q2. Reserved bits that are not zero.** RFC 6052 §2.2 requires bits 64–71 (byte 8) to be zero for every length and
says the suffix after the IPv4 address should be zero. An address inside the reported prefix can still carry other
bits there; a NAT64 gateway may ignore them and translate anyway.
- *(a) Decode anyway:* read the IPv4 address at its position and ignore byte 8 and the suffix. An address the gateway
  translates is judged by its target either way. Simple; matches gateways that ignore the bits.
- *(b) Refuse:* such an address is not a valid translated address; refuse it. Strictest; can fail a download only on a
  network that synthesises invalid addresses, which DNS64 (RFC 6147) does not do.
- *(c) Treat as outside the prefix* (existing rule). Allows `‹prefix›:…` with a non-zero byte 8 even when a gateway
  that ignores the bits would forward it to a private IPv4 address. Least strict.

**Q3. What counts as a network change** (M4).
- *(a) The active network switches* to another network, or is lost. Covers Wi-Fi ↔ mobile and a VPN going up or down.
  A NAT64 prefix that changes on the same network is not a change, so a running download keeps the prefix it read.
- *(b) As (a), and the reported prefix of the same network changes* (appears, disappears or is replaced). Every case
  in which the rule a download uses no longer matches the network is covered. Aborts slightly more downloads.
- *(c) As (b), and any other change of the active network's link properties* (addresses, DNS servers, routes). Most
  aborts, including ones that do not touch the address rule, such as an IPv6 address renewal.

**Q4. A VPN.** With a VPN on, the active network is the VPN. A VPN usually reports no NAT64 prefix, even when it
sends traffic over a DNS64/NAT64 network.
- *(a) Only the active network,* as M1 words it. A NAT64 prefix that only a VPN's underlying network or the VPN's own
  DNS uses stays the operator's (or the VPN's) responsibility, and `TECHNICAL.md` says so.
- *(b) Also the prefixes of the VPN's underlying networks* (`NetworkCapabilities.getUnderlyingNetworks()`, API 31),
  every one of them decoded. Covers a split-tunnel VPN that leaves DNS to the underlying network; more code, several
  prefixes per download, and more state transitions for Q3.

**Q5. The new permission.** Reading the active network and its link properties needs
`android.permission.ACCESS_NETWORK_STATE`, a normal permission that Android grants at install without asking; app
stores list it as "view network connections".
- *(a) Declare it; document it in `TECHNICAL.md` only* (*Security model*, next to *Camera permission*). No string
  changes.
- *(b) Declare it; also mention it in the privacy texts* (`app_privacy_*`, every language). The privacy policy
  then names everything KeltKey reads about the network. Changes user-visible strings in every language, which needs
  the i18n rules of `keltkey-i18n.md`.
- *(c) Do not declare it; find the prefix with KeltKey's own query for `ipv4only.arpa` (RFC 7050).* No permission,
  but an extra DNS query per download that the resolver learns of, and the prefix is then KeltKey's own discovery, not
  what the network reports as M1 says. This option would change M1.

**Q6. The state cannot be read or watched, or the report cannot be used.** Cases: registering the network callback
fails (Android limits callbacks per app), a `SecurityException` (a build without the permission), and a reported
prefix whose length is not an RFC 6052 length (AOSP's `LinkProperties.setNat64Prefix` accepts only /96 as far as
known, so this would need a changed Android).
- *(a) Fail closed:* the download does not start and fails as a failed download (`NetworkUnknown`; for an app check,
  the error for a list that cannot be downloaded). No download runs under a rule that may miss a prefix; on a broken
  build, every download fails.
- *(b) Fail open:* go on as without a reported prefix (M5) and log an ERROR. Downloads keep working; on such a
  network, an address in the operator's prefix is allowed as before this change.
- *(c) Mixed:* fail closed for an unusable reported prefix (Android said there is one), fail open when the state
  cannot be read or watched.

**Q7. The earlier spec `global-addresses-and-unlisted-origins`.** Its M5, §3.7, Requirement 7.2 and *Out of scope*
state the old limit. The task asks to update the spec where it states the limit; `keltkey-specs.md` says an earlier
spec is never modified and a later spec overrides its decisions in its own decision log (done in M1 and M2).
- *(a) Leave it unchanged;* this spec's M1 and M2 overrule it. Follows `keltkey-specs.md`; a reader of the earlier
  spec must look at the *Specs* table to see that it was overridden.
- *(b) Edit the four places* to state the new behaviour. The earlier spec then reads as current, but no longer records
  what shipped with it, against `keltkey-specs.md`.
- *(c) Add one line at its top* pointing to this spec, and change nothing else. Easiest to find; still an edit of an
  earlier spec, so it needs an exception to `keltkey-specs.md`.

**Q8. The strength of M3–M5.** They were stated without an RFC 2119 keyword and are recorded as MAY, so a reviewer does not enforce them. If the maintainer meant
any of them as MUST (for example "a network change MUST abort the download"), it is checked strictly.

### Technical decisions

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **`Nat64Prefix` is a pure value type** in `net/`: 16 bytes with every bit beyond the length cleared, and the length, accepted only for the RFC 6052 lengths. It knows whether an address is inside it and where its embedded IPv4 address is. | — | §3.1 |
| T2 | **`AddressPolicy.allowed(address, prefix: Nat64Prefix? = null)`** applies the reported prefix as Q1 and Q2 decide; with `prefix = null` it is exactly today's rule, so every existing test and caller is unchanged. | — | §3.2 |
| T3 | **One app-wide network watch.** `ConnectivityNetworkWatch` registers one default-network callback, at the first download, for the process's lifetime, and keeps the active network's state and a generation counter that grows with each network change (Q3). The state transitions are a pure class, `NetworkState`. | — | §4 |
| T4 | **A download is a `Download` of `HttpClients`.** `HttpClients.startDownload()` reads the generation and the reported prefix once (M3); every call of the download is created through it and tracked; a network change marks the download as changed and cancels its calls (M4). | **okhttp T7**, as far as `HttpClients.forUri` is the only way a download gets its client | §5.1 |
| T5 | **One direct client per reported prefix.** The direct client for a prefix (or none) is built once and cached; its `CheckingDns` applies that prefix. OkHttp's pool reuses a connection only for the same `Dns` instance, so a connection never crosses prefixes. On a network change, `HttpClients` evicts all idle pooled connections. | **okhttp**'s single direct client, as far as there is exactly one | §5.2 |
| T6 | **The favicon pipeline gets one session per run.** `HttpsGetter.open()` returns an `HttpsSession` (one `Download`); `FaviconFetcher` opens it when a `fetch` or `fetchImage` run starts and closes it at the end, and ends the run at the first `NetworkChanged` result. | — | §5.3 |
| T7 | **Results of an abort:** an icon or picture try fails with `NetworkChanged`; an app-list download returns `Failed("network changed", NetworkChangedException)`, which the app check shows as a list that cannot be downloaded. No new string. | — | §5.3, §5.4, §6.1 |
| T8 | **Logs:** nothing in `net/` logs, except `ConnectivityNetworkWatch`, which logs one ERROR when the state cannot be read or the callback cannot be registered. The abort shows up in the existing log lines of each download (`NetworkChanged`, `DAL: fetch failed … NetworkChangedException`). The reported prefix is never logged. | — | §6.1 |
| T9 | **Unit tests** cover `Nat64Prefix`, `AddressPolicy`, `CheckingDns`, `NetworkState`, `HttpClients` with a fake watch, `FaviconFetcher`, `OkHttpHttpsGetter` and `downloadAssetLinks`. `ConnectivityNetworkWatch` depends on Android classes and is covered by the build and lint; there is no device check (M6). | — | §8 |

## 1. Overview

The address rule gets an optional second input: the NAT64 prefix that Android reports for the active network when
the download starts. `HttpClients` reads it once per download from an app-wide network watch, builds (or reuses) a
direct OkHttp client whose `CheckingDns` applies `AddressPolicy` with that prefix, and aborts the download's calls
when the watch reports a network change. The favicon pipeline and the app-list download start one `Download` each.
With no reported prefix, every result is the one of today.

**Technology stack (locked):** the app's own: Kotlin, AGP 9.5.3, OkHttp 5.5.1, kotlinx-coroutines, JVM unit tests with
JUnit 4, and the Android framework's `ConnectivityManager`, `ConnectivityManager.NetworkCallback`, `Network`,
`LinkProperties` and `IpPrefix` (all public API at KeltKey's minSdk 34). No new dependency, string, database schema,
stored setting or notification channel. One new permission: `android.permission.ACCESS_NETWORK_STATE` (Q5).

## 2. Files

| File | Change |
|---|---|
| `net/Nat64Prefix.kt` | new: `Nat64Prefix` (T1, §3.1) |
| `net/AddressPolicy.kt` | `allowed(address, prefix)` (T2, §3.2); KDoc |
| `net/NetworkWatch.kt` | new: `NetworkWatch`, `NetworkSnapshot`, `NetworkState` (T3, §4.2) |
| `net/ConnectivityNetworkWatch.kt` | new: the Android implementation (T3, §4.3) |
| `net/HttpClients.kt` | `startDownload()`, `Download`, `NetworkChangedException`, the per-prefix clients, the eviction (T4, T5, §5.1, §5.2); `forUri` removed; KDoc |
| `net/CheckingDns.kt` | KDoc only |
| `favicon/HttpsGetter.kt` | `HttpsGetter.open()`, `HttpsSession`, `NETWORK_CHANGED`, `NETWORK_UNKNOWN` (T6) |
| `favicon/OkHttpHttpsGetter.kt` | the session over a `Download` (§5.3); KDoc |
| `favicon/FaviconFetcher.kt` | one session per run; the run ends at `NetworkChanged` (§5.3) |
| `verification/AssetLinksDownload.kt` | one `Download` per call; `Failed("network changed", …)` (§5.4); KDoc |
| `verification/DigitalAssetLinks.kt` | KDoc only |
| `AppContainer.kt` | `HttpClients(network = ConnectivityNetworkWatch(appContext))` |
| `app/src/main/AndroidManifest.xml` | `<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />` |
| tests under `app/src/test/java/app/keltkey/` | §8 |
| `TECHNICAL.md` | §7 |

Source paths without a prefix are under `app/src/main/java/app/keltkey/`. `UrlPolicy`, `FaviconService`, `AppCheck`,
the activities, every `values*/strings.xml` and the blocks of global-addresses-and-unlisted-origins §3.2–§3.4 are
unchanged (subject to Q1).

## 3. The address rule with a reported prefix (M1, T1, T2)

### 3.1 RFC 6052 positions (T1)

Byte numbers count from 0 in the 16-byte address. Byte 8 (bits 64–71) is the reserved "u" octet.

| Length | Prefix bytes | Embedded IPv4 address, in order | Reserved bits |
|---|---|---|---|
| /32 | 0–3 | 4, 5, 6, 7 | byte 8; suffix 9–15 |
| /40 | 0–4 | 5, 6, 7, 9 | byte 8; suffix 10–15 |
| /48 | 0–5 | 6, 7, 9, 10 | byte 8; suffix 11–15 |
| /56 | 0–6 | 7, 9, 10, 11 | byte 8; suffix 12–15 |
| /64 | 0–7 | 9, 10, 11, 12 | byte 8; suffix 13–15 |
| /96 | 0–11 | 12, 13, 14, 15 | none (byte 8 is part of the prefix) |

```kotlin
/** A NAT64 prefix of an RFC 6052 length (nat64-network-prefix T1). Pure; no I/O. */
class Nat64Prefix private constructor(private val bytes: ByteArray, val length: Int) {
    /** True when the first [length] bits of [address] (16 bytes) equal the prefix. */
    fun contains(address: ByteArray): Boolean
    /** The 4 bytes at the positions of §3.1 for [length]; only for an address that [contains] accepts. */
    fun embeddedIpv4(address: ByteArray): ByteArray
    /** False when byte 8 (for lengths below 96) or the suffix is not zero (Q2). */
    fun reservedBitsZero(address: ByteArray): Boolean
    // equals and hashCode over (masked bytes, length), so it can key the client cache (T5)
    companion object {
        val LENGTHS = setOf(32, 40, 48, 56, 64, 96)
        /** Null when [address] is not 16 bytes or [length] is not in [LENGTHS]; the bits beyond [length] are cleared. */
        fun of(address: ByteArray, length: Int): Nat64Prefix?
    }
}
```

`of` copies its input, so a caller cannot change a prefix afterwards.

### 3.2 `AddressPolicy.allowed(address, prefix)` (T2)

For a 16-byte address and a non-null `prefix` that contains it:

1. Q2 decides an address whose reserved bits are not zero.
2. The embedded IPv4 address is read; when the IPv4 rule refuses it, the address is refused (M1).
3. Otherwise Q1 decides: under (a) the existing IPv6 rule (embedded forms first, then the blocks) decides; under (b)
   the address is allowed; under (c) it is allowed when the prefix is inside `64:ff9b:1::/48`, else (a).

For an address the prefix does not contain, a 4-byte address, or `prefix = null`, the existing rule decides
unchanged. `allowed` stays total: it never throws and does no I/O. Under every answer to Q1, a reported prefix equal to
`64:ff9b::/96` gives the same result as today's Well-Known-Prefix form.

## 4. Reading and watching the active network (M3, M4, M5, T3)

### 4.1 Android API

`ConnectivityManager.getActiveNetwork()` gives the app's default network (null when there is none);
`ConnectivityManager.getLinkProperties(network)` its `LinkProperties` (null when the network is gone), and
`LinkProperties.getNat64Prefix()` its `IpPrefix` or null. `IpPrefix.getRawAddress()` and `getPrefixLength()` give
what `Nat64Prefix.of` takes. `registerDefaultNetworkCallback(callback)` delivers `onAvailable`,
`onLinkPropertiesChanged` and `onLost` for the default network on a thread of `ConnectivityManager`, starting with
the current state right after registration. All of these need `ACCESS_NETWORK_STATE` (normal protection level;
lint's `MissingPermission` check reports a missing declaration). KeltKey's `Dns.SYSTEM` lookups and OkHttp's sockets
use the default network, because KeltKey neither binds the process nor a socket to another network, so the active
network is the one the download uses.

### 4.2 `NetworkWatch` and `NetworkState` (pure)

```kotlin
/** The active network's state for downloads (nat64-network-prefix T3). */
interface NetworkWatch {
    /** The state now. Starts watching on first use. Throws NetworkUnknownException (an IOException) per Q6. */
    fun current(): NetworkSnapshot
    /** [listener] gets the new generation after every network change; called on Android's thread. */
    fun onChange(listener: (Long) -> Unit)
    companion object { /** No network information: prefix null, generation 0, never changes. For tests. */ val NONE: NetworkWatch }
}
class NetworkSnapshot(val generation: Long, val prefix: Nat64Prefix?)

/** The transitions of T3. [network] is an opaque key (Android's Network), compared with equals. Thread-safe. */
class NetworkState {
    /** Records the new state; returns the new generation when it is a network change (Q3), else null. */
    fun update(network: Any?, prefix: Nat64Prefix?, otherLinkPropertiesChanged: Boolean): Long?
    fun snapshot(): NetworkSnapshot
}
```

`NetworkState` compares the new state with the recorded one as Q3 decides; `otherLinkPropertiesChanged` matters only
under Q3 (c). The first `update` records the state and is no change.

### 4.3 `ConnectivityNetworkWatch` (Android)

At the first `current()` (under a lock): register the default-network callback, then read
`getActiveNetwork()` and its NAT64 prefix synchronously and pass them to `NetworkState.update`. Each later
`current()` returns `NetworkState.snapshot()`. The callback passes each event to `update` (`onLost` as network null,
prefix null); a returned generation goes to the listeners. Because the callback starts with the current state, an
event that arrives after the synchronous read and differs from it is counted as a change, so no change between the
read and the registration is missed. A reported prefix that `Nat64Prefix.of` rejects is handled per Q6.

## 5. Downloads (M3, M4, T4–T7)

### 5.1 `HttpClients` and `Download` (T4)

```kotlin
class HttpClients(
    lookup: (String) -> List<InetAddress> = Dns.SYSTEM::lookup,
    private val proxies: () -> ProxySelector? = { ProxySelector.getDefault() },
    private val network: NetworkWatch = NetworkWatch.NONE,
    configure: OkHttpClient.Builder.() -> Unit = {},
) {
    /** Reads the generation and the reported prefix once (M3). Throws NetworkUnknownException per Q6. */
    fun startDownload(): Download
}

class Download : Closeable {
    val prefix: Nat64Prefix?
    /** True once a network change aborted this download. */
    val networkChanged: Boolean
    /** A call for [request] on the client of the proxy rule for [uri]; throws NetworkChangedException when already aborted. */
    fun newCall(uri: URI, request: Request): Call
    override fun close()
}

/** A network change aborted the download (nat64-network-prefix M4). */
class NetworkChangedException : IOException()
```

`startDownload` takes `network.current()`, adds the download to the set of open downloads, and reads
`network.current()` again: when the generation differs, the download is aborted at once. On a change, every open
download whose generation is older is marked and its tracked calls are cancelled (`Call.cancel()`); a call created
later on it throws `NetworkChangedException`. `close` removes the download from the set. The proxy rule of
`forUri` (first entry of `ProxySelector.select`, `IllegalArgumentException` as no proxy) is unchanged and moves into
`newCall`; with a proxy the client and its `Dns.SYSTEM` are as before, and the download is still aborted on a change.

### 5.2 Clients per prefix (T5)

`HttpClients` keeps a map from `Nat64Prefix?` to the direct client
`base.newBuilder().proxy(NO_PROXY).dns(CheckingDns(lookup) { AddressPolicy.allowed(it, prefix) })`, built at first
use. All clients share the base client's pool and dispatcher; OkHttp reuses a pooled connection only when its
`Address` is equal, which includes the `Dns` instance, so a connection opened under one prefix is never reused under
another (R2.6). On a network change `HttpClients` calls `connectionPool.evictAll()`, which closes idle connections;
connections in use belong to aborted downloads and are closed with their cancelled calls (R2.5). The map grows by one
entry per distinct prefix seen in the process's lifetime.

### 5.3 Site icons and code pictures (T6, T7)

```kotlin
fun interface HttpsGetter { fun open(): HttpsSession }
interface HttpsSession : Closeable { fun get(url: URI, maxBytes: Int, truncate: Boolean, deadlineMillis: Long): HttpResponse }
const val NETWORK_CHANGED = "NetworkChanged"
const val NETWORK_UNKNOWN = "NetworkUnknown"
```

`OkHttpHttpsGetter.open()` calls `clients.startDownload()`; when that throws `NetworkUnknownException` it returns a
session whose every `get` returns `Error(NETWORK_UNKNOWN)`. Its `get` keeps today's checks and maps a failure to
`NETWORK_CHANGED` when `download.networkChanged` is true, before the existing `PrivateAddress`, `TimeBudget` and
class-name reasons. `FaviconFetcher`'s `Run` opens the session when `fetch` or `fetchImage` starts and closes it in a
`finally`; after a `NETWORK_CHANGED` or `NETWORK_UNKNOWN` result it tries no further source and returns
`NotFound(attempts)`. `FaviconService` logs the outcome as today.

### 5.4 The app-list download (T7)

`downloadAssetLinks` starts one `Download`, creates its call through `download.newCall`, passes it to `onCall` as
today, and closes the download in a `finally`. `NetworkChangedException` and `NetworkUnknownException` are
`IOException`s and end as `Failed("network changed", e)` or `Failed("network unknown", e)`; `DigitalAssetLinks`
logs them with its existing WARN line and the app check shows the error for a list that cannot be downloaded. A
cancel by the user still ends as the caller's cancellation (`ensureActive`).

## 6. Error handling, validation, invariants, edge cases

### 6.1 Failures

| Operation | Failure | Recoverable? | Caller receives | Log |
|---|---|---|---|---|
| `Nat64Prefix.of` | not 16 bytes, length not RFC 6052 | yes | null (Q6 decides the download) | none |
| `AddressPolicy.allowed` | none (total) | — | true or false | none |
| `ConnectivityNetworkWatch.current` | callback registration throws, `SecurityException`, unusable prefix | per Q6 | per Q6: `NetworkUnknownException`, or a snapshot without prefix | ERROR `Net: network state unavailable (‹exception class›)`, once per process |
| `getActiveNetwork` null, `getLinkProperties` null | no network, network gone | yes | snapshot with prefix null | none |
| `HttpClients.startDownload` | `NetworkUnknownException` | the next download tries again | the exception | none (net logs nothing) |
| `Download.newCall`, a running call | network change | the next download | `NetworkChangedException` / a cancelled call's `IOException` with `networkChanged` true | none in `net`; `NetworkChanged` in the favicon outcome line (INFO), `DAL: fetch failed` (WARN) |
| `CheckingDns.lookup` | refused address | the next download | `PrivateAddressException` | as today (`PrivateAddress`) |

### 6.2 External input

- **The reported prefix** (from Android): optional; 16 raw bytes and a length; accepted only for the RFC 6052
  lengths; bits beyond the length are ignored; anything else per Q6.
- **Resolved addresses** (from DNS): validated by `AddressPolicy` as before; with a prefix, per §3.2.
- **Network callback events:** only compared by `NetworkState`; never logged.

### 6.3 Invariants and their owners

- *Every lookup of a download uses the prefix read when it started:* `HttpClients` (`Download` holds the prefix
  and selects the client), because only it creates the calls.
- *No connection crosses prefixes or a network change:* `HttpClients` (one client per prefix, eviction on change),
  because the pool is shared there.
- *A download aborted by a network change makes no further request:* `Download` (tracked calls cancelled,
  `newCall` throws); `FaviconFetcher` stops the run so the attempts list stays short.
- *The decoding is correct:* `Nat64Prefix` and `AddressPolicy`, pure and unit-tested.

### 6.4 Edge cases

- The network changes after the synchronous read but before the first DNS answer: the callback arrives, the download
  is aborted; until Android delivers the event (milliseconds), a lookup can run under the old prefix. This window is
  inherent in reading the prefix at the start (M3).
- A prefix appears on the same network during a download: a change only under Q3 (b) or (c).
- The reported prefix is `64:ff9b::/96`: same results as today.
- The reported prefix is inside `64:ff9b:1::/48`, `fc00::/7`, `2002::/16` or `2001::/32`: Q1.
- Several downloads at once (an icon list, an app check): each holds its own snapshot; a change aborts all of them.
- A download that started on a network without a prefix and is aborted, then retried on a network with one: the retry
  reads the new prefix (M4).
- With a proxy, the target is not checked; the download still aborts on a change, so every download kind behaves
  alike.
- OkHttp's automatic resends of a call belong to its download: they use its client and prefix, and stop with its
  cancel.

## 7. Documentation (M2)

- `TECHNICAL.md` *Security model › Site icons*: after the sentence on the fixed embedded forms, add that when the
  active network reports a NAT64 prefix at the start of a download (Android's `LinkProperties.getNat64Prefix()`), an
  address inside it is judged by the IPv4 address at the RFC 6052 position for its length (/32 to /96) and refused
  when that address is refused, with the answer to Q1 for an allowed one; that a network change during a download
  aborts it, and the next download reads the prefix again. Replace the sentence "A NAT64 prefix that a network
  operator chose itself is not recognised …" by what stays the operator's responsibility (Q4: a prefix that Android
  does not report for the active network). Keep or change the `64:ff9b:1::/48` sentences per Q1.
- `TECHNICAL.md` *Security model*, bullet on browsers and apps: after "a site whose name resolves to an address the
  address rule refuses (see *Site icons*) gets the error for a list that cannot be downloaded", add that a download a
  network change aborts gets the same error.
- `TECHNICAL.md` *Security model*: the permission per Q5.
- `TECHNICAL.md` *Specs*: a row `| — | The active network's NAT64 prefix in the address rule | nat64-network-prefix |`.
- KDoc: `AddressPolicy` (the reported prefix, §3.1, without the old "not recognised (M5)" sentence),
  `CheckingDns` (the prefix comes from the download), `HttpClients` (`Download`, per-prefix clients, the abort),
  `OkHttpHttpsGetter`, `downloadAssetLinks` and `DigitalAssetLinks` (one download each, the abort result).
- `global-addresses-and-unlisted-origins`: per Q7.

## 8. Testing (T9)

| Test | Cases |
|---|---|
| `net/Nat64PrefixTest` (new) | each RFC 6052 length accepted; 0, 31, 33, 72, 128 and a 4-byte address rejected (null); bits beyond the length cleared (`2a02:db8:64::ffff/96` equals `2a02:db8:64::/96`); `contains` at the first and last address of the prefix and one outside each side; `embeddedIpv4` and `reservedBitsZero` for each length |
| `net/AddressPolicyTest`, injected prefixes | the table below; each refused address allowed with `prefix = null`; with the /96 prefix, `2a02:db8:65::a00:1` (outside) allowed; prefix `64:ff9b::/96` gives today's results; every existing case unchanged with `prefix = null`; the cases of Q1 (a prefix in `fc00::/7` and in `64:ff9b:1::/48`, embedding `8.8.8.8`) and Q2 (byte 8 or the suffix not zero, embedding `8.8.8.8` and `10.0.0.1`) as answered |
| `net/CheckingDnsTest` | with the /96 prefix: public A plus `2a02:db8:64::a00:1` refused; public A plus `2a02:db8:64::808:808` returned unchanged |
| `net/NetworkStateTest` (new) | first update is no change; another network is a change; lost is a change; same network and prefix is no change; prefix change and other link changes as Q3 answers |
| `net/HttpClientsTest` | with a fake `NetworkWatch` and `TlsTestServer`: a download under the /96 prefix refuses a name resolving to `2a02:db8:64::a00:1`; a change during a stalled call fails it with `networkChanged` true; `newCall` after the change throws `NetworkChangedException`; a change between the two reads in `startDownload` aborts at once; a download after the change gets the new prefix; two downloads with different prefixes open two connections; after a change, the next download opens a new connection; the existing proxy cases through `newCall` |
| `favicon/FaviconFetcherTest` | the fakes implement `open()`; a run whose first get returns `NetworkChanged` makes no further get and returns `NotFound`; the session is closed after every run |
| `favicon/OkHttpHttpsGetterTest` | an aborted download maps to `NetworkChanged`; `NetworkUnknown` from `open()` |
| `verification/AssetLinksDownloadTest` | an aborted download returns `Failed("network changed", NetworkChangedException)` |

**Injected prefixes** (`10.0.0.1` = `0a 00 00 01`, `8.8.8.8` = `08 08 08 08`, at the positions of §3.1):

| Prefix | Embeds `10.0.0.1`: refused | Embeds `8.8.8.8`: allowed |
|---|---|---|
| `2a02:db8::/32` | `2a02:db8:a00:1::` | `2a02:db8:808:808::` |
| `2a02:db8:100::/40` | `2a02:db8:10a:0:1::` | `2a02:db8:108:808:8::` |
| `2a02:db8:48::/48` | `2a02:db8:48:a00:0:100::` | `2a02:db8:48:808:8:800::` |
| `2a02:db8:56:5600::/56` | `2a02:db8:56:560a:0:1::` | `2a02:db8:56:5608:8:808::` |
| `2a02:db8:64:64::/64` | `2a02:db8:64:64:a:0:100:0` | `2a02:db8:64:64:8:808:800:0` |
| `2a02:db8:64::/96` | `2a02:db8:64::a00:1` | `2a02:db8:64::808:808` |

None of these prefixes lies in a block that the address rule refuses, so the allowed column holds under every answer
to Q1. `ConnectivityNetworkWatch` and `AppContainer` are covered by the build and lint (`MissingPermission`). There is
no device check (M6).
