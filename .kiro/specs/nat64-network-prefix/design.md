# KeltKey — Design: the active network's NAT64 prefix in the address rule

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [global-addresses-and-unlisted-origins design](../global-addresses-and-unlisted-origins/design.md) · [okhttp design](../okhttp/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M13**, its technical decisions **T1–T9**, its open
question **Q1**. Decisions of earlier specs are always qualified with their spec folder name. In code comments the
first citation is qualified (`nat64-network-prefix M1`).

## 0. Decision log (authority)

### Maintainer decisions

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MUST | **When a download starts and the active network reports a NAT64 prefix, an address inside that prefix is judged by the IPv4 address embedded at the RFC 6052 position for the prefix's length (/32, /40, /48, /56, /64 or /96), and the host is refused when that IPv4 address is refused.** | **global-addresses-and-unlisted-origins M5** and **§3.7**, as far as a NAT64 prefix that a network operator chose itself is not recognised and KeltKey does not read the network's prefix; **global-addresses-and-unlisted-origins Requirement 7.2**, as far as `TECHNICAL.md` states that limit; **global-addresses-and-unlisted-origins** *Out of scope*, as far as reading a network's NAT64 prefix from Android is excluded |
| M2 | MUST | **The documentation describes the new behaviour:** `TECHNICAL.md` *Security model* and *Site icons*, and the code comments that state the old limit. | **global-addresses-and-unlisted-origins M13**, as far as `TECHNICAL.md` carries the limit of its M5 |
| M3 | MUST | **The network's NAT64 prefix is read at the beginning of a download.** | — |
| M4 | MUST | **A network change during a download aborts that download.** A retry, by the user or automatic, evaluates the prefix again. | — |
| M5 | MAY | **No prefix reported: nothing more to do.** The Well-Known Prefix `64:ff9b::/96` and the other fixed forms are still decoded as today. | — |
| M6 | MAY | **Unit tests are enough; this change has no device check.** | — |
| M7 | MAY | **The reported prefix only adds refusals.** An address in the reported prefix whose embedded IPv4 address is allowed is decided by the existing address rule, so nothing it refuses becomes allowed (for example a reported prefix inside `fc00::/7` or `64:ff9b:1::/48` stays refused). | — |
| M8 | MAY | **Reserved bits are ignored.** The IPv4 address is read at its RFC 6052 position also when byte 8 (bits 64–71) or the suffix after the IPv4 address is not zero. | — |
| M9 | MAY | **A network change is a switch of the active network to another network, or its loss.** A change of the NAT64 prefix on the same network is not a network change; a running download keeps the prefix it read. | — |
| M10 | MAY | **Only the active network's prefix counts.** With a VPN on, that is the VPN; a NAT64 prefix that only a VPN's underlying network or a VPN's DNS uses is not recognised, and `TECHNICAL.md` says so. | — |
| M11 | MAY / MUST | **The permission `android.permission.ACCESS_NETWORK_STATE`.** While KeltKey stores none of the network information it reads, it MAY declare the permission and document it in `TECHNICAL.md` only, with no change of the privacy texts. If KeltKey ever stores this information, the privacy texts (`app_privacy_*` in every language) MUST mention it. | — |
| M12 | MUST | **Fail closed.** When the active network's state cannot be read or watched, or Android reports a NAT64 prefix whose length is not an RFC 6052 length, the download does not start and counts as a failed download. | — |
| M13 | MUST | **Spec `global-addresses-and-unlisted-origins` stays unchanged.** Its statements of the old limit are overruled by M1 and M2 of this spec, not edited. | — |

### Open questions for the maintainer

This question is not decided. The design marks where its answer plugs in (§4.3, §6.4, §7).

**Q1. A NAT64 prefix that Android reports only after the network has become the active network.** Android learns an
IPv6-only network's NAT64 prefix after the network has connected: by its own query for `ipv4only.arpa` (RFC 7050) or
from the PREF64 option of a router advertisement (RFC 8781). It sets the prefix in the network's `LinkProperties`
when the result arrives, and the default-network callback then delivers `onLinkPropertiesChanged`. This description
of Android's sources (the discovery started by `Nat464Xlat` in the Connectivity module, the prefix set by
`ConnectivityService.handleNat64PrefixEvent`) is from memory and not checked against an AOSP tag or commit. The
network's DNS64 synthesises `‹prefix›::a00:1` from its first answer on. No API documentation orders the prefix's arrival after the switch of the
active network, and this spec has not measured the gap; it may be short or, when the discovery query is lost or
retried, last longer. A download that starts in this window reads no prefix (M3) and is decided as today (M5), so an
address in the operator's prefix is allowed. Under M9 the download keeps "no prefix" until it ends, also after the
prefix arrives. A network that never reports a prefix is M5 and not part of this question.
- *(a) Accept the window and document it.* No further code. `TECHNICAL.md` *Site icons* says that until Android has
  found the network's NAT64 prefix, addresses in it are not recognised. The protection right after connecting to such
  a network is that of today.
- *(b) A prefix that appears or is replaced on the same network counts as a network change* and aborts the running
  downloads (revises M9). Closes the window for downloads that are still running when the prefix arrives; a download
  that ended inside the window is not covered. Aborts more downloads, also on a network whose prefix is renewed.
- *(c) Fail closed while an IPv6-only active network has reported no prefix yet:* for a fixed time after the switch
  (to be chosen, for example 10 s), a download on an active network without an IPv4 address and without a reported
  prefix fails as in M12 (revises M5 for that time). Closes the window for every download in it; first icons, pictures
  and app checks after connecting fail, and on an IPv6-only network without NAT64 every download in that time fails.
  Needs the network's addresses from `LinkProperties` as a further input.

### Technical decisions

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **`Nat64Prefix` is a pure value type** in `net/`: 16 bytes with every bit beyond the length cleared, and the length, accepted only for the RFC 6052 lengths. It knows whether an address is inside it and where its embedded IPv4 address is. | — | §3.1 |
| T2 | **`AddressPolicy.allowed(address, prefix: Nat64Prefix? = null)`** refuses an address inside `prefix` whose embedded IPv4 address the IPv4 rule refuses, and otherwise applies today's rule; with `prefix = null` it is exactly today's rule, so every existing test and caller is unchanged. | — | §3.2 |
| T3 | **One app-wide network watch.** `ConnectivityNetworkWatch` registers one default-network callback, at the first download, for the process's lifetime, and keeps the active network's state in memory and a generation counter that grows with each network change (M9). The state transitions are a pure class, `NetworkState`. Nothing of the state is stored or logged (M11). | — | §4 |
| T4 | **A download is a `Download` of `HttpClients`.** `HttpClients.startDownload()` reads the generation and the reported prefix once (M3); every call of the download is created through it and tracked; a network change marks the download as changed and cancels its calls (M4). | **okhttp T7**, as far as `HttpClients.forUri` is the only way a download gets its client | §5.1 |
| T5 | **One direct client per reported prefix.** The direct client for a prefix (or none) is built once and cached; its `CheckingDns` applies that prefix. OkHttp's pool reuses a connection only for the same `Dns` instance, so a connection never crosses prefixes. | **okhttp**'s single direct client, as far as there is exactly one | §5.2 |
| T6 | **The favicon pipeline gets one session per run.** `HttpsGetter.open()` returns an `HttpsSession` (one `Download`); `FaviconFetcher` opens it when a `fetch` or `fetchImage` run starts and closes it at the end, and ends the run at the first `NetworkChanged` or `NetworkUnknown` result. | — | §5.3 |
| T7 | **Results of an abort or an unknown state:** an icon or picture try fails with `NetworkChanged` or `NetworkUnknown`; an app-list download returns `Failed("network changed", NetworkChangedException)` or `Failed("network unknown", NetworkUnknownException)`, which the app check shows as a list that cannot be downloaded. No new string. | — | §5.3, §5.4, §6.1 |
| T8 | **Logs:** nothing in `net/` logs, except `ConnectivityNetworkWatch`, which logs one ERROR per process when the state cannot be read (also inside a callback) or the callback cannot be registered, and one ERROR per process for an unusable reported prefix length. The abort shows up in the existing log lines of each download. The reported prefix and the network are never logged. | — | §6.1 |
| T9 | **Unit tests** cover `Nat64Prefix`, `AddressPolicy`, `CheckingDns`, `NetworkState`, `HttpClients` with a fake watch, `FaviconFetcher`, `OkHttpHttpsGetter` and `downloadAssetLinks`. `ConnectivityNetworkWatch` depends on Android classes and is covered by the build and lint; there is no device check (M6). | — | §8 |

## 1. Overview

The address rule gets an optional second input: the NAT64 prefix that Android reports for the active network when
the download starts. `HttpClients` reads it once per download from an app-wide network watch, builds (or reuses) a
direct OkHttp client whose `CheckingDns` applies `AddressPolicy` with that prefix, and aborts the download's calls
when the watch reports a network change. The favicon pipeline and the app-list download start one `Download` each.
The prefix only adds refusals (M7). With no reported prefix, every result is the one of today (M5). When the
network state cannot be read or watched, or the reported prefix is unusable, downloads fail (M12).

**Technology stack (locked):** the app's own: Kotlin, AGP 9.5.3, OkHttp 5.5.1, kotlinx-coroutines, JVM unit tests with
JUnit 4, and the Android framework's `ConnectivityManager`, `ConnectivityManager.NetworkCallback`, `Network`,
`LinkProperties` and `IpPrefix` (all public API at KeltKey's minSdk 34). No new dependency, string, database schema,
stored setting or notification channel. One new permission: `android.permission.ACCESS_NETWORK_STATE` (M11).

## 2. Files

| File | Change |
|---|---|
| `net/Nat64Prefix.kt` | new: `Nat64Prefix` (T1, §3.1) |
| `net/AddressPolicy.kt` | `allowed(address, prefix)` (T2, §3.2); KDoc |
| `net/NetworkWatch.kt` | new: `NetworkWatch`, `NetworkSnapshot`, `NetworkState`, `NetworkUnknownException` (T3, §4.2) |
| `net/ConnectivityNetworkWatch.kt` | new: the Android implementation (T3, §4.3) |
| `net/HttpClients.kt` | `startDownload()`, `Download`, `NetworkChangedException`, the per-prefix clients (T4, T5, §5.1, §5.2); `forUri` removed; KDoc |
| `net/CheckingDns.kt` | KDoc only |
| `favicon/HttpsGetter.kt` | `HttpsGetter.open()`, `HttpsSession`, `NETWORK_CHANGED`, `NETWORK_UNKNOWN` (T6) |
| `favicon/OkHttpHttpsGetter.kt` | the session over a `Download` (§5.3); KDoc |
| `favicon/FaviconFetcher.kt` | one session per run; the run ends at `NetworkChanged` or `NetworkUnknown` (§5.3) |
| `verification/AssetLinksDownload.kt` | one `Download` per call; `Failed("network changed", …)`, `Failed("network unknown", …)` (§5.4); KDoc |
| `verification/DigitalAssetLinks.kt` | KDoc only |
| `AppContainer.kt` | `HttpClients(network = ConnectivityNetworkWatch(appContext))` |
| `app/src/main/AndroidManifest.xml` | `<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />` |
| tests under `app/src/test/java/app/keltkey/` | §8 |
| `TECHNICAL.md` | §7 |

Source paths without a prefix are under `app/src/main/java/app/keltkey/`. `UrlPolicy`, `FaviconService`, `AppCheck`,
the activities, every `values*/strings.xml`, the blocks of global-addresses-and-unlisted-origins §3.2–§3.4 and the
spec folder `global-addresses-and-unlisted-origins` (M13) are unchanged.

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

## 4. Reading and watching the active network (M3, M4, M9, M10, M12, T3)

### 4.1 Android API

`ConnectivityManager.getActiveNetwork()` gives the app's default network (null when there is none);
`ConnectivityManager.getLinkProperties(network)` its `LinkProperties` (null when the network is gone), and
`LinkProperties.getNat64Prefix()` its `IpPrefix` or null. `IpPrefix.getRawAddress()` and `getPrefixLength()` give
what `Nat64Prefix.of` takes. `registerDefaultNetworkCallback(callback)` delivers `onAvailable`,
`onLinkPropertiesChanged` and `onLost` for the default network on a thread of `ConnectivityManager`, starting with
the current state right after registration. All of these need `ACCESS_NETWORK_STATE`, a normal permission that
Android grants at install without asking; lint's `MissingPermission` check reports a missing declaration. KeltKey's
`Dns.SYSTEM` lookups and OkHttp's sockets use the default network, because KeltKey binds neither the process nor a
socket to another network, so the active network is the one the download uses. With a VPN on, the default network
is the VPN (M10).

### 4.2 `NetworkWatch` and `NetworkState` (pure)

```kotlin
/** The active network's state for downloads (nat64-network-prefix T3). Held in memory only (M11). */
interface NetworkWatch {
    /** The state now. Starts watching on first use. Throws NetworkUnknownException (M12). */
    fun current(): NetworkSnapshot
    /** [listener] gets the new generation after every network change; called on Android's thread. */
    fun onChange(listener: (Long) -> Unit)
    companion object { /** No network information: prefix null, generation 0, never changes. For tests. */ val NONE: NetworkWatch }
}
class NetworkSnapshot(val generation: Long, val prefix: Nat64Prefix?)

/** The state cannot be read or watched, or the reported prefix is unusable (nat64-network-prefix M12). */
class NetworkUnknownException : IOException()

/** The transitions of T3. [network] is an opaque key (Android's Network), compared with equals. Thread-safe. */
class NetworkState {
    /**
     * Records the new state. [prefixUsable] is false when Android reported a prefix that [Nat64Prefix.of] rejected.
     * Returns the new generation when [network] differs from the recorded one (M9), else null.
     */
    fun update(network: Any?, prefix: Nat64Prefix?, prefixUsable: Boolean): Long?
    /** The recorded state; throws NetworkUnknownException while the recorded prefix is unusable (M12). */
    fun snapshot(): NetworkSnapshot
}
```

The first `update` records the state and is no network change. A later `update` with another network key, including
a switch to or from null (lost, or no network), is a network change. The same key with another prefix (or none)
replaces the recorded prefix without a network change (M9), so the next download reads the new prefix and a running
one keeps its own.

### 4.3 `ConnectivityNetworkWatch` (Android)

At each `current()` while the callback is not registered (under a lock): register the default-network callback, then
read `getActiveNetwork()` and its NAT64 prefix synchronously and pass them to `NetworkState.update`. When the
registration or the read throws (for example `SecurityException`, or the per-app callback limit), the callback is
unregistered if it was registered, and `current()` throws `NetworkUnknownException` (M12); the next download tries
again. Once registered, `current()` returns `NetworkState.snapshot()`. The callback passes each event to `update`:
`onAvailable(network)` reads `cm.getLinkProperties(network)` and calls `update` with `network` and the prefix of
those properties, because `onAvailable` carries no `LinkProperties` and a download may start before the following
`onLinkPropertiesChanged`; `onLinkPropertiesChanged(network, lp)` calls `update` with `network` and the prefix of
`lp`; `onLost` calls `update(null, null, true)`. The prefix of a `LinkProperties` (null properties give no prefix)
is `lp.nat64Prefix` mapped through `Nat64Prefix.of(rawAddress, prefixLength)`, with `prefixUsable = true`; a
non-null `IpPrefix` that `of` rejects gives prefix null and `prefixUsable = false`. A returned generation goes to the
listeners. Each callback catches `RuntimeException` around its reads (for example a `SecurityException` from
`getLinkProperties` in `onAvailable`) and then records the state as unknown, `update(network, null, prefixUsable =
false)`, so the event's network is still recorded (a switch still counts as a network change and reaches the
listeners) and downloads fail (M12) until the next event records a usable prefix or none; the failure is logged as
the ERROR `Net: network state unavailable (‹exception class›)` of §6.1, once per process. Each listener is called in
its own `try`; a `RuntimeException` from one is logged at ERROR (`Net: network change listener failed (‹exception
class›)`, once per process) and the remaining listeners still run, so no exception leaves Android's callback thread.
Because the callback starts
with the current state, an event that arrives after the synchronous read and names another network is counted as a
change, so no switch between the read and the registration is missed. A reported prefix that `Nat64Prefix.of`
rejects is recorded as unusable, so `snapshot()` throws until Android reports a usable prefix or none (M12). From
memory, and not checked against an AOSP tag or commit, AOSP's `LinkProperties.setNat64Prefix` accepts only /96, so an
unusable length would need a changed Android; M12 does not depend on it.
A prefix that Android reports only after the switch is recorded when its `onLinkPropertiesChanged` arrives; whether
it then also affects running downloads is Q1.

## 5. Downloads (M3, M4, M12, T4–T7)

### 5.1 `HttpClients` and `Download` (T4)

```kotlin
class HttpClients(
    lookup: (String) -> List<InetAddress> = Dns.SYSTEM::lookup,
    private val proxies: () -> ProxySelector? = { ProxySelector.getDefault() },
    private val network: NetworkWatch = NetworkWatch.NONE,
    configure: OkHttpClient.Builder.() -> Unit = {},
) {
    /** Reads the generation and the reported prefix once (M3). Throws NetworkUnknownException (M12). */
    fun startDownload(): Download
}

class Download : Closeable {
    val prefix: Nat64Prefix?
    /** True once a network change aborted this download. */
    val networkChanged: Boolean
    /** The client of the proxy rule for [uri]: the direct client of [prefix], or the proxy's client. */
    internal fun clientFor(uri: URI): OkHttpClient
    /** A tracked call for [request] on [clientFor] ([uri]); throws NetworkChangedException when already aborted. */
    fun newCall(uri: URI, request: Request): Call
    override fun close()
}

/** A network change aborted the download (nat64-network-prefix M4); [cause] is the cancelled call's exception. */
class NetworkChangedException(cause: IOException? = null) : IOException(null, cause)
```

`startDownload` takes `network.current()`, adds the download to the set of open downloads, and reads
`network.current()` again: when the generation differs, the download is aborted at once. On a change, every open
download whose generation is older is marked and its tracked calls are cancelled (`Call.cancel()`); a call created
later on it throws `NetworkChangedException`. `close` removes the download from the set. The proxy rule of today's
`forUri` (first entry of `ProxySelector.select`, `IllegalArgumentException` as no proxy) is unchanged and moves into
`clientFor`, which `newCall` uses; with a proxy the client and its `Dns.SYSTEM` are as before, and the download is
still aborted on a change and still fails when the state is unknown, so every download kind behaves alike.

### 5.2 Clients per prefix (T5)

`HttpClients` keeps a map from `Nat64Prefix?` to the direct client
`base.newBuilder().proxy(NO_PROXY).dns(CheckingDns(lookup) { AddressPolicy.allowed(it, prefix) })`, built at first
use. All clients share the base client's pool and dispatcher; OkHttp reuses a pooled connection only when its
`Address` is equal, which includes the `Dns` instance, so a connection opened under one prefix is never reused under
another (R2.5). The map grows by one entry per distinct prefix seen in the process's lifetime.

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
`NotFound(attempts)`. `FaviconService` logs the outcome as today, and the entry keeps the icon it had.

### 5.4 The app-list download (T7)

`downloadAssetLinks` starts one `Download`, creates its call through `download.newCall`, passes it to `onCall` as
today, and closes the download in a `finally`. `startDownload()` throws before a `Download` exists, so its
`NetworkUnknownException` is caught around it on its own. A call that a network change cancels while it runs throws
OkHttp's plain `IOException("Canceled")`, so the result is chosen by `download.networkChanged`, not by the
exception's class:

```kotlin
val download = try { clients.startDownload() } catch (e: NetworkUnknownException) {
    return AssetLinksDownload.Failed("network unknown", e)
}
download.use {
    try {
        // newCall, onCall, execute and the body read as today
    } catch (e: IOException) {
        when {
            download.networkChanged -> AssetLinksDownload.Failed(
                "network changed", e as? NetworkChangedException ?: NetworkChangedException(e))
            else -> AssetLinksDownload.Failed("fetch failed", e)
        }
    }
}
```

`DigitalAssetLinks` logs these results with its existing WARN line and the app check shows the error for a list that
cannot be downloaded. A cancel by the user does not set `networkChanged`; it still ends as `Failed("fetch failed",
e)` and then as the caller's cancellation (`ensureActive`).

## 6. Error handling, validation, invariants, edge cases

### 6.1 Failures

| Operation | Failure | Recoverable? | Caller receives | Log |
|---|---|---|---|---|
| `Nat64Prefix.of` | not 16 bytes, length not RFC 6052 | — | null | none |
| `AddressPolicy.allowed` | none (total) | — | true or false | none |
| `ConnectivityNetworkWatch.current` | callback registration or the read throws | yes, the next download registers again | `NetworkUnknownException` (M12) | ERROR `Net: network state unavailable (‹exception class›)`, once per process |
| `ConnectivityNetworkWatch` callback | a read inside the callback throws (for example `getLinkProperties` in `onAvailable`) | yes, at the next event that records a usable prefix or none | nothing on Android's thread; `current()` then throws `NetworkUnknownException` (M12); a switch still aborts running downloads | ERROR `Net: network state unavailable (‹exception class›)`, once per process |
| `ConnectivityNetworkWatch` callback | a change listener throws | yes, the other listeners still run | nothing on Android's thread | ERROR `Net: network change listener failed (‹exception class›)`, once per process |
| `ConnectivityNetworkWatch.current` | reported prefix with a length that is not RFC 6052 | yes, once Android reports another | `NetworkUnknownException` (M12) | ERROR `Net: unusable NAT64 prefix length`, once per process; the prefix itself is not logged |
| `getActiveNetwork` null, `getLinkProperties` null | no network, network gone | yes | snapshot with prefix null; the lookup then fails as today | none |
| `HttpClients.startDownload` | `NetworkUnknownException` | the next download tries again | the exception | none |
| `Download.newCall`, a running call | network change | the next download | `NetworkChangedException` / a cancelled call's `IOException` with `networkChanged` true | none in `net`; `NetworkChanged` in the favicon outcome line (INFO), `DAL: fetch failed` (WARN) |
| `CheckingDns.lookup` | refused address | the next download | `PrivateAddressException` | as today (`PrivateAddress`) |

### 6.2 External input

- **The reported prefix** (from Android): optional; 16 raw bytes and a length; accepted only for the RFC 6052
  lengths; bits beyond the length are ignored; any other length makes downloads fail (M12).
- **Resolved addresses** (from DNS): validated by `AddressPolicy` as before; with a prefix, per §3.2. Reserved bits
  are not validated (M8).
- **Network callback events:** only compared by `NetworkState`; never stored or logged (M11).

### 6.3 Invariants and their owners

- *Every lookup of a download uses the prefix read when it started:* `HttpClients` (`Download` holds the prefix
  and selects the client), because only it creates the calls.
- *No connection crosses prefixes:* `HttpClients` (one client, and so one `Dns` instance, per prefix), because the
  pool is shared there.
- *No exception leaves Android's callback thread:* `ConnectivityNetworkWatch`, because an uncaught exception there
  ends the process.
- *A download aborted by a network change makes no further request:* `Download` (tracked calls cancelled,
  `newCall` throws); `FaviconFetcher` stops the run so the attempts list stays short.
- *No download runs without a known state:* `ConnectivityNetworkWatch` throws, `HttpClients.startDownload` passes it
  on before any call exists (M12).
- *The network information is never stored:* `ConnectivityNetworkWatch` and `NetworkState` hold it in fields only
  (M11).
- *The decoding is correct:* `Nat64Prefix` and `AddressPolicy`, pure and unit-tested.

### 6.4 Edge cases

- The network switches after the synchronous read but before the first DNS answer: the callback arrives, the download
  is aborted; until Android delivers the event, a lookup can run under the old prefix. This spec has not measured how
  long the delivery takes. The window is inherent in reading the prefix at the start (M3).
- Android reports the prefix only some time after the network became the active network (§0 Q1): a download that
  starts before the prefix arrives reads no prefix; whether a running one is aborted when it arrives is Q1.
- A reported prefix shorter than /96 that contains `64:ff9b::/96` decodes Well-Known-Prefix addresses at its own
  position; some that are allowed today are then refused (§3.2, M1, M7).
- The prefix appears, disappears or changes on the same network during a download: no network change (M9); the
  running download keeps the prefix it read, the next one reads the new one.
- The reported prefix is `64:ff9b::/96`: same results as today.
- The reported prefix is inside `64:ff9b:1::/48` or `fc00::/7`: every address in it stays refused (M7).
- A VPN is on: the VPN's own prefix counts, usually none (M10).
- Several downloads at once (an icon list, an app check): each holds its own snapshot; a change aborts all of them.
- A download aborted on a network without a prefix, then retried on a network with one: the retry reads the new
  prefix (M4).
- An idle pooled connection opened before a network change can be reused by a later download whose client is the
  same (the same prefix or none on both networks, or the same proxy); its address was checked when it was opened.
  On a lost network such a connection usually fails and OkHttp opens a new one through the download's client.
- A read inside the network callback throws: the state is unknown and downloads fail until the next event (M12);
  when no further event comes for that network, downloads fail until the next network change.
- OkHttp's automatic resends of a call belong to its download: they use its client and prefix, and stop with its
  cancel.

## 7. Documentation (M2, M10, M11, M13)

- `TECHNICAL.md` *Security model › Site icons*: after the sentence on the fixed embedded forms, add that when the
  active network reports a NAT64 prefix at the start of a download (Android's `LinkProperties.getNat64Prefix()`), an
  address inside it is refused when the IPv4 address at the RFC 6052 position for its length (/32 to /96) is refused,
  and otherwise decided by the rule above; that a switch to another network during a download, or its loss, aborts
  it, and the next download reads the prefix again; and that downloads fail while KeltKey cannot read the network's
  state. Replace the sentence "A NAT64 prefix that a network operator chose itself is not recognised …" by: a NAT64
  prefix that Android does not report for the active network, for example one that only a VPN's underlying network
  or a VPN's DNS uses, is not recognised, and the operator of that network or VPN is responsible for DNS rebinding
  protection there. The `64:ff9b:1::/48` sentences stay. What the section says about a prefix that Android reports
  only after connecting follows the answer to Q1.
- `TECHNICAL.md` *Security model*, bullet on browsers and apps: after "a site whose name resolves to an address the
  address rule refuses (see *Site icons*) gets the error for a list that cannot be downloaded", add that a download
  that a network change aborts, or that cannot start because the network's state is unknown, gets the same error.
- `TECHNICAL.md` *Security model*: a bullet **Network state permission** after *Camera permission*: KeltKey declares
  `ACCESS_NETWORK_STATE` (granted at install) only to read the active network and its NAT64 prefix for the address
  rule; it keeps them in memory, never stores or logs them.
- `TECHNICAL.md` *Specs*: a row `| — | The active network's NAT64 prefix in the address rule | nat64-network-prefix |`.
- KDoc: `AddressPolicy` (the reported prefix, §3.1, without the old "not recognised (M5)" sentence),
  `CheckingDns` (the prefix comes from the download), `HttpClients` (`Download`, per-prefix clients, the abort, the
  unknown state), `OkHttpHttpsGetter`, `downloadAssetLinks` and `DigitalAssetLinks` (one download each, the results).
- The spec folder `global-addresses-and-unlisted-origins` is not edited (M13).

## 8. Testing (T9)

| Test | Cases |
|---|---|
| `net/Nat64PrefixTest` (new) | each RFC 6052 length accepted; 0, 31, 33, 72, 128 and a 4-byte address rejected (null); bits beyond the length cleared (`2a02:db8:64::ffff/96` equals `2a02:db8:64::/96`); `contains` at the first and last address of the prefix and one outside each side; `embeddedIpv4` for each length; changing the input array after `of` changes nothing |
| `net/AddressPolicyTest`, injected prefixes | the table below; each refused address allowed with `prefix = null`; with the /96 prefix, `2a02:db8:65::a00:1` (outside) allowed; prefix `64:ff9b::/96` gives today's results; every existing case unchanged with `prefix = null`; M7: prefix `fd00:64::/96` with `fd00:64::808:808` refused, prefix `64:ff9b:1::/96` with `64:ff9b:1::808:808` refused; M8: with `2a02:db8:48::/48`, `2a02:db8:48:a00:ff00:100::` (byte 8 = `ff`) refused and `2a02:db8:48:808:ff08:800::` allowed; with `2a02:db8::/32`, `2a02:db8:a00:1::1` (suffix not zero) refused; with `2a02:db8:64::/96`, `2a02:db8:64:0:ff00::a00:1` (byte 8 = `ff`) is outside the prefix and allowed, as without a prefix; prefix `64:ff9b::/64`: `64:ff9b::808:808` refused (embeds `0.0.0.8`), allowed with `prefix = null` |
| `net/CheckingDnsTest` | with the /96 prefix: public A plus `2a02:db8:64::a00:1` refused; public A plus `2a02:db8:64::808:808` returned unchanged |
| `net/NetworkStateTest` (new) | first update is no change; another network is a change; lost (null) is a change; null to a network is a change; same network and prefix is no change; same network with a new, removed or added prefix is no change and the snapshot has the new prefix; an unusable prefix makes `snapshot()` throw `NetworkUnknownException` until a usable prefix or none is recorded; a switch whose first update (the one `onAvailable` makes) already carries a prefix gives a snapshot with that prefix and the new generation, before any further update; a switch recorded as unknown (`update(other, null, false)`, as after a failed read in a callback) returns the new generation and makes `snapshot()` throw until the next usable update |
| `net/HttpClientsTest` | with a fake `NetworkWatch` and `TlsTestServer`: a download under the /96 prefix refuses a name resolving to `2a02:db8:64::a00:1`; a change during a stalled call fails it with `networkChanged` true; `newCall` after the change throws `NetworkChangedException`; a change between the two reads in `startDownload` aborts at once; a download after the change gets the new prefix; two downloads with different prefixes open two connections; a watch that throws makes `startDownload` throw `NetworkUnknownException` and opens no connection; the existing proxy cases rewritten against `Download.clientFor` with the same assertions |
| `favicon/FaviconFetcherTest` | the fakes implement `open()`; a run whose first get returns `NetworkChanged` makes no further get and returns `NotFound`; the same for `NetworkUnknown`; the session is closed after every run |
| `favicon/OkHttpHttpsGetterTest` | an aborted download maps to `NetworkChanged`; `NetworkUnknown` from `open()` |
| `verification/AssetLinksDownloadTest` | a change while the call is stalled (an in-flight abort) returns `Failed("network changed", NetworkChangedException)`; a change before the call is created returns the same; an unknown state returns `Failed("network unknown", NetworkUnknownException)`; a cancel through `onCall` without a network change still returns `Failed("fetch failed", …)` |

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
`ConnectivityNetworkWatch` and `AppContainer` are covered by the build and lint (`MissingPermission`). There is no
device check (M6).
