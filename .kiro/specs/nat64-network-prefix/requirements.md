# Requirements: the active network's NAT64 prefix in the address rule

Related: [design](design.md) · [tasks](tasks.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [global-addresses-and-unlisted-origins](../global-addresses-and-unlisted-origins/requirements.md)

## Introduction

Without a proxy, KeltKey resolves the host of every site-icon, code-picture (`image`) and `assetlinks.json` download
and refuses the host if any address it resolves to is refused by the address rule (global-addresses-and-unlisted-origins
M1–M4). The rule already decides an IPv6 address in the NAT64 Well-Known Prefix `64:ff9b::/96`, in 6to4 and in
Teredo by the IPv4 address it embeds. It does not recognise a NAT64 prefix that a network operator chose itself
(a Network-Specific Prefix, RFC 6052 §2.2): on a network whose DNS64 uses such a prefix, a name whose only A record
is `10.0.0.1` resolves to `‹prefix›::a00:1`, which the rule allows, and the network's NAT64 gateway forwards the
connection to `10.0.0.1`. TECHNICAL.md documents this as the operator's responsibility.

Android reports the NAT64 prefix of a network (`LinkProperties.getNat64Prefix()`, API 30; KeltKey's minSdk is 34),
and RFC 6052 §2.2 fixes where the IPv4 address sits for each prefix length. After this change, when a download
starts and the active network reports a NAT64 prefix, an address inside that prefix is judged by the IPv4 address
embedded at the RFC 6052 position for the prefix's length, and the host is refused when that IPv4 address is refused.

The maintainer's decisions are recorded in the [design's decision log](design.md#0-decision-log-authority), which is
the authority. No question is open.

## Glossary

- **Download:** one site-icon download (one `FaviconFetcher.fetch` run for a site: `favicon.ico`, the start page, its
  icon links, the parent domain's `favicon.ico`, and every redirect hop), one code-picture download (one
  `fetchImage` run with its redirects), or one `assetlinks.json` download of a site.
- **Direct connection:** a download hop for which the system proxy setting names no proxy (okhttp M4).
- **Active network:** the network Android reports as the app's default network (`ConnectivityManager.getActiveNetwork()`);
  with a VPN on, the VPN.
- **Reported prefix:** the NAT64 prefix that Android reports for the active network (`LinkProperties.getNat64Prefix()`).
- **RFC 6052 lengths:** the prefix lengths /32, /40, /48, /56, /64 and /96 (RFC 6052 §2.2).
- **Embedded IPv4 address (of a reported prefix):** the 32 bits at the RFC 6052 §2.2 position for the prefix's length
  (design §3.1).
- **Refused IPv4 address:** an IPv4 address that the address rule of global-addresses-and-unlisted-origins refuses.
- **Unknown network state:** the active network or its NAT64 prefix cannot be read, or Android reports a NAT64 prefix
  whose length is not an RFC 6052 length (M11).

## Requirements

### Requirement 1: Addresses in the reported prefix

1. WHEN a download starts and the active network reports a NAT64 prefix of one of the RFC 6052 lengths, THE app
   SHALL judge every address that a direct connection of that download resolves to and that lies inside the
   reported prefix by its embedded IPv4 address, and SHALL refuse the host, before any connection, when that IPv4
   address is a refused IPv4 address (M1).
2. THE rule of 1 SHALL hold for each RFC 6052 length: /32, /40, /48, /56, /64 and /96 (M1).
3. WHEN the embedded IPv4 address is not refused, THE app MAY decide the address by the existing address rule, so
   that the reported prefix only adds refusals (M7).
4. THE app MAY read the embedded IPv4 address also when byte 8 or the suffix after it is not zero (M8).
5. An address outside the reported prefix SHALL be decided exactly as without a reported prefix.
6. THE app SHALL read the reported prefix at the beginning of each download (M3), and SHALL use the prefix it read
   for every lookup of that download, its redirect hops and OkHttp's automatic resends included.
7. WHEN the active network reports no NAT64 prefix, THE app MAY do nothing more: the address rule stays as it is,
   and the Well-Known Prefix `64:ff9b::/96` and the other fixed forms are decided as today (M5).
8. THE app MAY take only the active network's prefix into account; with a VPN on, that is the VPN's (M9).
9. A refused host SHALL count as a failed download, exactly as a host refused by the existing rule: an icon or
   picture download logs `PrivateAddress` and shows no message; an app check shows the existing error for a list
   that cannot be downloaded.
10. WHEN an HTTP or SOCKS proxy is configured for the hop, THE app MAY keep the documented behaviour: it neither
    resolves nor checks the target (global-addresses-and-unlisted-origins M6).

### Requirement 2: Network changes, a late prefix and an unknown state

1. WHEN the active network changes, or its reported prefix appears, changes or disappears, while a download runs,
   THE app MAY leave that download as it is: it keeps the prefix it read at its start, and the next download reads
   the prefix again (M4).
2. A connection opened before a network change MAY be reused after it by a later download whose client is the same
   (M13).
3. A download that starts before Android reports the active network's NAT64 prefix MAY be decided as without a
   reported prefix (M14).
4. WHILE the network state is unknown, a download SHALL NOT start and SHALL count as a failed download (M11): an icon
   or picture download tries no source, the entry keeps the icon it had, and no message is shown; an app check
   shows the existing error for a list that cannot be downloaded.

### Requirement 3: Network information and the permission

1. THE app MAY declare `android.permission.ACCESS_NETWORK_STATE` and document it in `TECHNICAL.md` only, without a
   change of the privacy texts, while it stores none of the network information it reads (M10).
2. IF the app ever stores that network information, THE privacy texts (`app_privacy_*` in every language) SHALL
   mention it (M10).

### Requirement 4: Documentation

1. `TECHNICAL.md` *Security model › Site icons* SHALL describe the rule of Requirement 1 and the failure while the
   network state is unknown, and SHALL no longer state that a NAT64 prefix chosen by a network operator is not
   recognised. It SHALL state that a NAT64 prefix that Android does not report for the active network (for example
   one that only a VPN's underlying network or a VPN's DNS uses) is not recognised (M2, M9), and that a download
   which starts before Android has reported the network's NAT64 prefix does not recognise it (M14).
2. `TECHNICAL.md` *Security model*, in the bullet on browsers and apps, SHALL say that an app-check download that
   cannot start because the network state is unknown gets the error for a list that cannot be downloaded (M2).
3. `TECHNICAL.md` *Security model* SHALL document the permission of Requirement 3 (M10).
4. The KDoc of `AddressPolicy`, `CheckingDns`, `HttpClients`, `OkHttpHttpsGetter`, `downloadAssetLinks` and
   `DigitalAssetLinks` SHALL describe the new state, and no code comment SHALL keep the statement that an operator's
   NAT64 prefix is not recognised (M2).
5. `TECHNICAL.md` *Specs* SHALL list this spec (keltkey-docs.md).
6. The spec folder `global-addresses-and-unlisted-origins` SHALL NOT be modified; this spec's M1 and M2 overrule its
   statements of the old limit (M12).

### Requirement 5: Gate

With `export ANDROID_HOME=/projects/sandbox/.android-sdk ANDROID_USER_HOME=/projects/sandbox/.android
GRADLE_USER_HOME=/projects/sandbox/.gradle; unset APPLICATION_ID`:

1. `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug` SHALL pass.
2. `LOGGING=off ./gradlew --no-daemon assembleDev` SHALL pass.
3. `./gradlew --no-daemon assembleInsecure testInsecureUnitTest lintInsecure` SHALL pass.
4. The unit tests of acceptance criteria 1–6 SHALL be among the tests that pass, with no new lint baseline or
   suppression.
5. CI on the pull request SHALL pass.

## Non-functional requirements

1. The decoding of a reported prefix, the mapping of what Android reports to a prefix, and the address rule SHALL
   make no network request and SHALL not depend on Android framework classes, so JVM unit tests cover them
   completely.
2. Reading the prefix SHALL make no network request.
3. No user-visible string, dependency, database schema, stored setting or notification channel SHALL be added. The
   only new permission is `android.permission.ACCESS_NETWORK_STATE`.
4. Unit tests are enough to verify this change; it MAY have no device check (M6).

## Acceptance criteria

1. `AddressPolicyTest` shows, for an injected prefix of each RFC 6052 length, one address embedding `10.0.0.1`
   refused and one embedding `8.8.8.8` allowed (design §8, table *Injected prefixes*), among them, with the prefix
   `2a02:db8:64::/96`, `2a02:db8:64::a00:1` refused and `2a02:db8:64::808:808` allowed.
2. `AddressPolicyTest` shows that each refused address of criterion 1 is allowed without an injected prefix, that an
   address outside the injected prefix is decided as without one, that every existing case passes unchanged without
   an injected prefix, the M7 and M8 cases of design §8, and that with the injected prefix `64:ff9b::/64` the
   address `64:ff9b::808:808` is refused.
3. `CheckingDnsTest` shows that, with the injected prefix `2a02:db8:64::/96`, a name answering one public A record
   and the AAAA record `2a02:db8:64::a00:1` is refused with `PrivateAddressException`, and one answering
   `2a02:db8:64::808:808` is returned unchanged.
4. `Nat64PrefixTest` shows that each RFC 6052 length is accepted, every other length is rejected, and the bits beyond
   the length do not matter; and that the mapping of a reported prefix gives no prefix for none reported, the prefix
   for an RFC 6052 length, and `NetworkUnknownException` for any other length.
5. `HttpClientsTest` shows: a download started under an injected `2a02:db8:64::/96` refuses a name resolving to
   `2a02:db8:64::a00:1` and connects for one resolving to `2a02:db8:64::808:808`; the prefix is read once per
   download and used for each of its clients; a download started after the injected prefix changed uses the new
   one; a reader that throws makes the download fail before any lookup or connection.
6. `FaviconFetcherTest` shows that a run whose session cannot start makes no request and returns `NotFound`;
   `OkHttpHttpsGetterTest` shows `NetworkUnknown` when the prefix cannot be read; `AssetLinksDownloadTest` shows
   `Failed("network unknown", NetworkUnknownException)` for an unknown state and a refusal for a name resolving to
   `‹prefix›::a00:1` under the injected /96 prefix.
7. The gate of Requirement 5 passes locally and in CI.

## Out of scope

- NAT64 prefixes of networks other than the active network, for example a VPN's underlying networks.
- Discovering a NAT64 prefix by KeltKey's own DNS queries (RFC 7050).
- Checking the target or the proxy's own address when a proxy is configured.
- IP literals in download addresses, which `UrlPolicy` already refuses.
- Any change to the address blocks of global-addresses-and-unlisted-origins §3.2–§3.4.
