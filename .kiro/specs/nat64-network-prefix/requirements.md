# Requirements: the network's NAT64 prefix in the address rule

Related: [design](design.md) · [tasks](tasks.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [global-addresses-and-unlisted-origins](../global-addresses-and-unlisted-origins/requirements.md)

## Introduction

Without a proxy, KeltKey resolves the host of every site-icon, code-picture (`image`) and `assetlinks.json` download
and refuses the host if any address it resolves to is refused by the address rule (global-addresses-and-unlisted-origins
M1–M4). The rule already decides an IPv6 address in the NAT64 Well-Known Prefix `64:ff9b::/96`, in 6to4 and in
Teredo by the IPv4 address it embeds. It does not recognise a NAT64 prefix that a network operator chose itself
(a Network-Specific Prefix, RFC 6052 §2.2): on a network whose DNS64 uses such a prefix, a name whose only A record
is `10.0.0.1` resolves to `‹prefix›::a00:1`, which the rule allows, and the network's NAT64 gateway forwards the
connection to `10.0.0.1`. TECHNICAL.md documents this as the operator's responsibility.

RFC 6052 §2.2 fixes where the IPv4 address sits for each prefix length, and RFC 7050 lets a host find the prefixes
its DNS64 uses: the answer for `ipv4only.arpa` carries the well-known IPv4 addresses `192.0.0.170` and `192.0.0.171`
synthesised into the prefix. After this change, KeltKey looks up `ipv4only.arpa` through the system resolver when a
download starts; an address inside a prefix found that way is judged by the IPv4 address embedded at the RFC 6052
position for the prefix's length, and the host is refused when that IPv4 address is refused.

The maintainer's decisions are recorded in the [design's decision log](design.md#0-decision-log-authority), which is
the authority. Three questions are open for the maintainer ([design §0](design.md#open-questions-for-the-maintainer),
Q1–Q3); requirements that depend on them say so.

## Glossary

- **Download:** one site-icon download (one `FaviconFetcher.fetch` run for a site: `favicon.ico`, the start page, its
  icon links, the parent domain's `favicon.ico`, and every redirect hop), one code-picture download (one
  `fetchImage` run with its redirects), or one `assetlinks.json` download of a site.
- **Direct connection:** a download hop for which the system proxy setting names no proxy (okhttp M4).
- **System resolver:** the name lookup that KeltKey's direct connections use (`Dns.SYSTEM`, Android's `getaddrinfo`).
- **Discovery:** one lookup of `ipv4only.arpa` through the system resolver, and the reading of NAT64 prefixes from its
  answer (RFC 7050 §3; design §4).
- **Found prefix:** a NAT64 prefix that a discovery reads from its answer: for an IPv6 address of the answer and an
  RFC 6052 length, the bits before the position of that length, when the 32 bits at that position are `192.0.0.170`
  or `192.0.0.171`.
- **RFC 6052 lengths:** the prefix lengths /32, /40, /48, /56, /64 and /96 (RFC 6052 §2.2).
- **Embedded IPv4 address (of a found prefix):** the 32 bits at the RFC 6052 §2.2 position for the prefix's length
  (design §3.1).
- **Refused IPv4 address:** an IPv4 address that the address rule of global-addresses-and-unlisted-origins refuses.
- **Failed discovery:** a discovery whose lookup throws; which failures count is open (design Q1).

## Requirements

### Requirement 1: Addresses in a found prefix

1. WHEN a download starts and its discovery finds one or more NAT64 prefixes, THE app SHALL judge every address that
   a direct connection of that download resolves to and that lies inside any found prefix by that prefix's embedded
   IPv4 address, and SHALL refuse the host, before any connection, when that IPv4 address is a refused IPv4 address
   (M1).
2. THE rule of 1 SHALL hold for each RFC 6052 length: /32, /40, /48, /56, /64 and /96, and for every prefix the
   discovery finds (M1).
3. WHEN the embedded IPv4 address is not refused, THE app MAY decide the address by the existing address rule, so
   that a found prefix only adds refusals (M7).
4. THE app MAY read the embedded IPv4 address also when byte 8 or the suffix after it is not zero (M8).
5. An address outside every found prefix SHALL be decided exactly as without a found prefix.
6. THE app SHALL determine the NAT64 prefixes at the beginning of each download (M3), and SHALL use the prefixes it
   found for every lookup of that download, its redirect hops and OkHttp's automatic resends included. Whether a
   download whose hops all go through a proxy runs the discovery is open (design Q2).
7. THE app MAY find the prefixes by its own lookup of `ipv4only.arpa` through the system resolver, and MAY then use
   no Android network API (`ConnectivityManager`, `LinkProperties`) and declare no
   `android.permission.ACCESS_NETWORK_STATE` (M9).
8. THE app MAY run one discovery per download with no cache of its own, relying on the system resolver's cache (M10).
9. WHEN the discovery finds no prefix, THE app MAY do nothing more: the address rule stays as it is, and the
   Well-Known Prefix `64:ff9b::/96` and the other fixed forms are decided as today (M5).
10. A refused host SHALL count as a failed download, exactly as a host refused by the existing rule: an icon or
    picture download logs `PrivateAddress` and shows no message; an app check shows the existing error for a list
    that cannot be downloaded.
11. WHEN an HTTP or SOCKS proxy is configured for the hop, THE app MAY keep the documented behaviour: it neither
    resolves nor checks the target (global-addresses-and-unlisted-origins M6).

### Requirement 2: Network changes and failed discoveries

1. WHEN the network changes, or the NAT64 prefixes of its DNS64 change, while a download runs, THE app MAY leave that
   download as it is: it keeps the prefixes found at its start, and the next download runs a discovery again (M4).
2. A connection opened before a network change MAY be reused after it by a later download whose client is the same
   (M13).
3. WHEN a discovery fails, THE download SHALL NOT start and SHALL count as a failed download (M11): an icon or picture
   download tries no source, the entry keeps the icon it had, and no message is shown; an app check shows the
   existing error for a list that cannot be downloaded. Which lookup failures count as a failed discovery is open
   (design Q1).

### Requirement 3: Documentation

1. `TECHNICAL.md` *Security model › Site icons* SHALL describe the discovery, the rule of Requirement 1 and the
   failure of Requirement 2.3, SHALL no longer state that a NAT64 prefix chosen by a network operator is not
   recognised, and SHALL state that a NAT64 prefix that does not appear in the system resolver's answer for
   `ipv4only.arpa` is not recognised and that the operator of that DNS64 service is responsible for DNS rebinding
   protection there (M2). Its citation of the address rule SHALL name global-addresses-and-unlisted-origins M1–M4
   and this spec's M1, not global-addresses-and-unlisted-origins M5.
2. `TECHNICAL.md` *Security model*, in the bullet on browsers and apps, SHALL say that an app-check download that
   cannot start because its discovery failed gets the error for a list that cannot be downloaded (M2).
3. The KDoc of `AddressPolicy`, `CheckingDns`, `HttpClients`, `OkHttpHttpsGetter`, `downloadAssetLinks` and
   `DigitalAssetLinks` SHALL describe the new state, and no code comment SHALL keep the statement that an operator's
   NAT64 prefix is not recognised (M2).
4. `TECHNICAL.md` *Specs* SHALL list this spec (keltkey-docs.md).
5. The spec folder `global-addresses-and-unlisted-origins` SHALL NOT be modified; this spec's M1 and M2 overrule its
   statements of the old limit (M12).
6. The privacy texts (`app_privacy_*`) change only as the answer to design Q3 decides.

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

1. The decoding of a prefix, the reading of prefixes from a discovery's answer, and the address rule SHALL make no
   network request and SHALL not depend on Android framework classes, so JVM unit tests cover them completely.
2. The discovery SHALL make no request other than the one lookup of `ipv4only.arpa` through the system resolver, and
   SHALL never connect to an address of its answer.
3. No user-visible string, dependency, permission, database schema, stored setting or notification channel SHALL be
   added.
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
3. `CheckingDnsTest` shows that, with the injected prefix `2a02:db8:64::/96`, a name answering one public A record
   and the AAAA record `2a02:db8:64::a00:1` is refused with `PrivateAddressException`, and one answering
   `2a02:db8:64::808:808` is returned unchanged.
4. `Nat64PrefixTest` shows that each RFC 6052 length is accepted, every other length is rejected, and the bits beyond
   the length do not matter. `Nat64DiscoveryTest` shows that the answer for `ipv4only.arpa` synthesised with each
   injected prefix of design §8 gives exactly that prefix, for `192.0.0.170` and `192.0.0.171`; that an answer with
   the well-known address at two positions gives both prefixes; that IPv4 addresses and IPv6 addresses without a
   well-known address give no prefix; and that a lookup failure gives the result that the answer to design Q1
   decides.
5. `HttpClientsTest` shows: a download whose discovery finds `2a02:db8:64::/96` refuses a name resolving to
   `2a02:db8:64::a00:1` and connects for one resolving to `2a02:db8:64::808:808`; the discovery runs once per
   download and its prefixes are used for each of its clients; a download started after the discovery's answer
   changed uses the new prefixes; a failed discovery makes the download fail before any lookup of the download's
   host or any connection.
6. `FaviconFetcherTest` shows that a run whose session cannot start makes no request and returns `NotFound`;
   `OkHttpHttpsGetterTest` shows `Nat64Unknown` for a failed discovery; `AssetLinksDownloadTest` shows
   `Failed("nat64 unknown", Nat64DiscoveryException)` for a failed discovery and a refusal for a name resolving to
   `‹prefix›::a00:1` when the discovery finds the /96 prefix.
7. The gate of Requirement 4 passes locally and in CI.

## Out of scope

- Validating the answer for `ipv4only.arpa` with DNSSEC (RFC 7050 §3.1).
- Checking the target or the proxy's own address when a proxy is configured.
- IP literals in download addresses, which `UrlPolicy` already refuses.
- Any change to the address blocks of global-addresses-and-unlisted-origins §3.2–§3.4.
