# Requirements: the network's NAT64 prefix in the address rule

Related: [design](design.md) · [tasks](tasks.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [global-addresses-and-unlisted-origins](../global-addresses-and-unlisted-origins/requirements.md)

## Introduction

Without a proxy, KeltKey resolves the host of every site-icon, code-picture (`image`) and `assetlinks.json` download
and refuses the host if any address it resolves to is refused by the address rule (global-addresses-and-unlisted-origins
M1–M4). The rule already decides an IPv6 address in the NAT64 Well-Known Prefix `64:ff9b::/96`, in 6to4 and in
Teredo by the IPv4 address it embeds. It does not recognise a NAT64 prefix that a network operator chose itself
(a Network-Specific Prefix, RFC 6052 §2.2): on a network with such a prefix, a name whose only A record is
`10.0.0.1` resolves to `‹prefix›::a00:1`, which the rule allows, and the NAT64 gateway forwards the connection to
`10.0.0.1`. TECHNICAL.md documents this as the operator's responsibility.

RFC 6052 §2.2 fixes where the IPv4 address sits for each prefix length, and the network's prefixes can be known.
Android reports the active network's NAT64 prefix (`LinkProperties.getNat64Prefix()`), which is the prefix its own
resolver synthesises addresses with, and a lookup of `ipv4only.arpa` (RFC 7050) shows the prefixes that a DNS64
service synthesises with. After this change, an address inside a prefix from either source is judged by the IPv4
address embedded at the RFC 6052 position for the prefix's length, and the host is refused when that IPv4 address is
refused.

The maintainer's decisions are recorded in the [design's decision log](design.md#0-decision-log-authority), which is
the authority. Three questions are open for the maintainer ([design §0](design.md#open-questions-for-the-maintainer),
Q1–Q3); requirements that depend on them say so.

## Glossary

- **Download:** one site-icon download (one `FaviconFetcher.fetch` run for a site: `favicon.ico`, the start page, its
  icon links, the parent domain's `favicon.ico`, and every redirect hop), one code-picture download (one
  `fetchImage` run with its redirects), or one `assetlinks.json` download of a site.
- **Direct connection:** a download hop for which the system proxy setting names no proxy (okhttp M4).
- **Checking lookup:** the lookup of a direct connection's host name, after which KeltKey connects only to the
  addresses it checked.
- **System resolver:** the name lookup that KeltKey's connections use (`Dns.SYSTEM`, Android's `getaddrinfo`).
- **Reported prefix:** the NAT64 prefix that Android reports for the active network (`LinkProperties.getNat64Prefix()`).
- **Discovery:** one lookup of `ipv4only.arpa` through the system resolver, and the reading of NAT64 prefixes from its
  answer (RFC 7050 §3; design §4).
- **Found prefix:** a NAT64 prefix that a discovery reads from its answer: for an IPv6 address of the answer and an
  RFC 6052 length, the bits before the position of that length, when the 32 bits at that position are `192.0.0.170`
  or `192.0.0.171`.
- **RFC 6052 lengths:** the prefix lengths /32, /40, /48, /56, /64 and /96 (RFC 6052 §2.2).
- **Embedded IPv4 address (of a prefix):** the 32 bits at the RFC 6052 §2.2 position for the prefix's length
  (design §3.1).
- **Refused IPv4 address:** an IPv4 address that the address rule of global-addresses-and-unlisted-origins refuses.
- **Checks without a lookup:** the IANA blocks, the fixed embedded forms and the reported prefix.

## Requirements

### Requirement 1: Addresses in a NAT64 prefix of the network

1. WHEN a download starts and the network has NAT64 prefixes, THE app SHALL judge every address that a checking
   lookup of that download returns and that lies inside any of them by that prefix's embedded IPv4 address, and SHALL
   refuse the host, before any connection, when that IPv4 address is a refused IPv4 address (M1).
2. THE rule of 1 SHALL hold for each RFC 6052 length: /32, /40, /48, /56, /64 and /96, and for every prefix from
   either source (M1).
3. THE app SHALL read the reported prefix at the beginning of each download (M3), and MAY read it only then and use
   it for every checking lookup of that download, its redirect hops and OkHttp's automatic resends included (M4).
4. THE app MAY use as sources both the reported prefix and the found prefixes, decoding an address with every prefix
   from either source (M9), and MAY declare `android.permission.ACCESS_NETWORK_STATE` for the reported prefix,
   documented in `TECHNICAL.md` only, while it stores none of the network information it reads; if it ever stores
   such information, the privacy texts SHALL mention it (M10).
5. THE app MAY first apply the checks without a lookup and refuse the host when they refuse it, without a discovery;
   and only when they allow it run the discovery and check the host's addresses against the found prefixes (M11).
6. THE app MAY run the discovery only within the checking lookup of a direct connection, so that a hop through a
   proxy makes no `ipv4only.arpa` lookup (M12). How often it runs within one download is open (design Q1).
7. THE app MAY keep no cache of its own for the discovery, relying on the system resolver's cache (M13).
8. WHEN the embedded IPv4 address is not refused, THE app MAY decide the address by the existing address rule, so
   that a prefix only adds refusals (M7).
9. THE app MAY read the embedded IPv4 address also when byte 8 or the suffix after it is not zero (M8).
10. An address outside every prefix SHALL be decided exactly as without a prefix.
11. WHEN neither source gives a prefix, THE app MAY do nothing more: the address rule stays as it is, and the
    Well-Known Prefix `64:ff9b::/96` and the other fixed forms are decided as today (M5).
12. A refused host SHALL count as a failed download, exactly as a host refused by the existing rule: an icon or
    picture download logs `PrivateAddress` and shows no message; an app check shows the existing error for a list
    that cannot be downloaded.
13. WHEN an HTTP or SOCKS proxy is configured for the hop, THE app MAY keep the documented behaviour: it neither
    resolves nor checks the target (global-addresses-and-unlisted-origins M6).

### Requirement 2: Network changes and prefixes that cannot be determined

1. WHEN the network changes while a download runs, THE app MAY leave that download as it is: it keeps the reported
   prefix read at its start and is not aborted; the next download reads it again (M4).
2. A connection opened before a network change MAY be reused after it by a later download whose client is the same
   (M18).
3. WHEN the network's NAT64 prefixes cannot be determined, THE app SHALL make no connection for the host whose check
   needed them, SHALL end the download, and SHALL count it as a failed download (M14): an icon or picture download
   tries no further source or hop, the entry keeps the icon it had, and no message is shown; an app check shows the
   existing error for a list that cannot be downloaded. Whether a failed read of the reported prefix also fails a
   download through a proxy is open (design Q2).
4. THE app MAY treat an `UnknownHostException` of the discovery's lookup as "no prefix found", and SHALL then treat
   any other exception of that lookup as prefixes that cannot be determined (M15, M14).

### Requirement 3: Documentation

1. `TECHNICAL.md` *Security model › Site icons* SHALL describe both sources, the rule of Requirement 1 and the failure
   of Requirement 2.3, and SHALL no longer state that a NAT64 prefix chosen by a network operator is not recognised
   (M2). It SHALL state that a prefix which Android does not report and which does not appear in the phone's answer
   for `ipv4only.arpa` is not recognised, without naming a DNS64 operator as responsible where the phone itself
   synthesises the addresses; the wording of the window of design Q3 follows its answer. Its citation of the address
   rule SHALL name global-addresses-and-unlisted-origins M1–M4 and this spec's M1, not
   global-addresses-and-unlisted-origins M5.
2. `TECHNICAL.md` *Security model*, in the bullet on browsers and apps, SHALL say that an app-check download that
   fails because the network's NAT64 prefixes cannot be determined gets the error for a list that cannot be
   downloaded (M2).
3. `TECHNICAL.md` *Security model* SHALL describe the permission `ACCESS_NETWORK_STATE` and what KeltKey reads with
   it, where the implementation declares it (M10).
4. The KDoc of `AddressPolicy`, `CheckingDns`, `HttpClients`, `OkHttpHttpsGetter`, `downloadAssetLinks` and
   `DigitalAssetLinks` SHALL describe the new state, and no code comment SHALL keep the statement that an operator's
   NAT64 prefix is not recognised (M2).
5. `TECHNICAL.md` *Specs* SHALL list this spec (keltkey-docs.md).
6. The spec folder `global-addresses-and-unlisted-origins` SHALL NOT be modified; this spec's M1 and M2 overrule its
   statements of the old limit (M17).
7. The privacy texts (`app_privacy_*`) MAY stay unchanged while KeltKey persists no additional information (no
   stored prefix, lookup result or network information); if it ever stores such information, they SHALL describe it
   (M10, M16).

### Requirement 4: Gate

With `export ANDROID_HOME=/projects/sandbox/.android-sdk ANDROID_USER_HOME=/projects/sandbox/.android
GRADLE_USER_HOME=/projects/sandbox/.gradle; unset APPLICATION_ID`:

1. `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug` SHALL pass.
2. `LOGGING=off ./gradlew --no-daemon assembleDev` SHALL pass.
3. `./gradlew --no-daemon assembleInsecure testInsecureUnitTest lintInsecure` SHALL pass.
4. The unit tests of acceptance criteria 1–6 SHALL be among the tests that pass, with no new lint baseline or
   suppression.
5. CI on the pull request SHALL pass.

## Non-functional requirements

1. The decoding of a prefix, the mapping of a reported prefix, the reading of prefixes from a discovery's answer, and
   the address rule SHALL make no network request and SHALL not depend on Android framework classes, so JVM unit
   tests cover them completely.
2. The discovery SHALL make no request other than the one lookup of `ipv4only.arpa` through the system resolver, and
   SHALL never connect to an address of its answer. Reading the reported prefix SHALL make no network request.
3. No user-visible string, dependency, database schema, stored setting or notification channel SHALL be added. The
   only new permission is `ACCESS_NETWORK_STATE` (M10). The prefixes and the network SHALL not be logged.
4. Unit tests are enough to verify this change; it MAY have no device check (M6).

## Acceptance criteria

1. `AddressPolicyTest` shows, for an injected prefix of each RFC 6052 length, one address embedding `10.0.0.1`
   refused and one embedding `8.8.8.8` allowed (design §8, table *Injected prefixes*), among them, with the prefix
   `2a02:db8:64::/96`, `2a02:db8:64::a00:1` refused and `2a02:db8:64::808:808` allowed.
2. `AddressPolicyTest` shows that each refused address of criterion 1 is allowed without an injected prefix, that an
   address outside the injected prefixes is decided as without one, that every existing case passes unchanged
   without an injected prefix, that with two injected prefixes an address in either is judged by that prefix, and
   that with the injected prefix `64:ff9b::/64` the address `64:ff9b::808:808` is refused; and, where the
   implementation follows M7 and M8, the M7 and M8 cases of design §8.
3. `CheckingDnsTest` shows that, with the prefix `2a02:db8:64::/96` injected as the reported prefix, and separately
   as a found prefix, a name answering one public A record and the AAAA record `2a02:db8:64::a00:1` is refused with
   `PrivateAddressException`, and one answering `2a02:db8:64::808:808` is returned unchanged; where the
   implementation follows M11, that a host refused by the checks without a lookup is refused without a discovery.
4. `Nat64PrefixTest` shows that each RFC 6052 length is accepted, every other length is rejected, and the bits beyond
   the length do not matter. `Nat64SourcesTest` shows that a reported prefix of each RFC 6052 length maps to that
   prefix and any other length fails; that the answer for `ipv4only.arpa` synthesised with each injected prefix of
   design §8 gives exactly that prefix, for `192.0.0.170` and `192.0.0.171`; that an answer with the well-known
   address at two positions gives both prefixes; that IPv4 addresses and IPv6 addresses without a well-known address
   give no prefix; and, where the implementation follows M15, that an `UnknownHostException` gives no prefix and
   another exception fails.
5. `HttpClientsTest` shows: a download with the reported prefix `2a02:db8:64::/96`, and one whose discovery finds it,
   refuses a name resolving to `2a02:db8:64::a00:1` and connects for one resolving to `2a02:db8:64::808:808`; the
   reported prefix is read once per download and used for each of its clients; a failed read makes the download fail
   before any lookup or connection.
6. `FaviconFetcherTest` shows that a run whose session cannot start, or whose prefixes cannot be determined at a hop,
   makes no further request and returns `NotFound`; `OkHttpHttpsGetterTest` shows `Nat64Unknown` when the prefixes
   cannot be determined; `AssetLinksDownloadTest` shows `Failed("nat64 unknown", …)` when the prefixes cannot be
   determined, and a refusal for a name resolving to `‹prefix›::a00:1` under the /96 prefix.
7. The gate of Requirement 4 passes locally and in CI.

## Out of scope

- Validating the answer for `ipv4only.arpa` with DNSSEC (RFC 7050 §3.1).
- Checking the target or the proxy's own address when a proxy is configured.
- IP literals in download addresses, which `UrlPolicy` already refuses.
- Any change to the address blocks of global-addresses-and-unlisted-origins §3.2–§3.4.
