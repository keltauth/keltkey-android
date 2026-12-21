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
the authority. Points the maintainer has not decided yet are listed in
[design §0, *Open questions*](design.md#open-questions-for-the-maintainer); requirements that depend on them say so.

## Glossary

- **Download:** one site-icon download (one `FaviconFetcher.fetch` run for a site: `favicon.ico`, the start page, its
  icon links, the parent domain's `favicon.ico`, and every redirect hop), one code-picture download (one
  `fetchImage` run with its redirects), or one `assetlinks.json` download of a site.
- **Direct connection:** a download hop for which the system proxy setting names no proxy (okhttp M4).
- **Active network:** the network Android reports as the app's default network (`ConnectivityManager.getActiveNetwork()`);
  with a VPN on, the VPN. KeltKey's lookups and sockets use this network, because KeltKey binds nothing to another one.
- **Reported prefix:** the NAT64 prefix that Android reports for the active network (`LinkProperties.getNat64Prefix()`),
  read when a download starts.
- **RFC 6052 lengths:** the prefix lengths /32, /40, /48, /56, /64 and /96 (RFC 6052 §2.2).
- **Embedded IPv4 address (of a reported prefix):** the 32 bits at the RFC 6052 §2.2 position for the prefix's length
  (design §3.1).
- **Refused IPv4 address:** an IPv4 address that the address rule of global-addresses-and-unlisted-origins refuses.
- **Network change:** what design §0 Q3 decides; until then, at least a switch of the active network to another
  network.

## Requirements

### Requirement 1: Addresses in the reported prefix

1. WHEN a download starts and the active network reports a NAT64 prefix of one of the RFC 6052 lengths, THE app
   SHALL judge every address that a direct connection of that download resolves to and that lies inside the
   reported prefix by its embedded IPv4 address, and SHALL refuse the host, before any connection, when that IPv4
   address is a refused IPv4 address (M1).
2. THE rule of 1 SHALL hold for each RFC 6052 length: /32, /40, /48, /56, /64 and /96 (M1).
3. WHEN the embedded IPv4 address is not refused, THE app SHALL decide the address as design §0 Q1 answers (M1
   leaves this open).
4. An address inside the reported prefix whose bits that RFC 6052 reserves (bits 64–71, and the suffix after the IPv4
   address) are not zero SHALL be decided as design §0 Q2 answers.
5. An address outside the reported prefix SHALL be decided exactly as without a reported prefix.
6. THE app SHALL read the reported prefix at the beginning of each download, and use it for every lookup of that
   download, its redirect hops and OkHttp's automatic resends included (M3).
7. WHEN the active network reports no NAT64 prefix, THE app MAY do nothing more: the address rule stays as it is,
   and the Well-Known Prefix `64:ff9b::/96` and the other fixed forms are decided as today (M5).
8. A refused host SHALL count as a failed download, exactly as a host refused by the existing rule: an icon or
   picture download logs `PrivateAddress` and shows no message; an app check shows the existing error for a list
   that cannot be downloaded.
9. WHEN an HTTP or SOCKS proxy is configured for the hop, THE app MAY keep the documented behaviour: it neither
   resolves nor checks the target (global-addresses-and-unlisted-origins M6).

### Requirement 2: Network changes during a download

1. WHEN a network change happens while a download runs, THE app SHALL abort that download (M4).
2. An aborted icon or picture download SHALL count as a failed download: it tries no further source, the entry keeps
   the icon it had, and no message is shown.
3. An aborted app-check download SHALL show the existing error for a list that cannot be downloaded.
4. A download that starts after the network change, by the user or by any automatic path, SHALL read the reported
   prefix again (M3, M4).
5. A connection opened before a network change SHALL NOT be reused by a download that started after it.
6. A connection opened by a download with one reported prefix (or none) SHALL NOT be reused by a download with a
   different reported prefix (or none).
7. WHEN the app cannot read or watch the active network's state, a download SHALL behave as design §0 Q6 answers.

### Requirement 3: Documentation

1. `TECHNICAL.md` *Security model › Site icons* SHALL describe the rule of Requirement 1 and the abort of
   Requirement 2, and SHALL no longer state that a NAT64 prefix chosen by a network operator is not recognised. It
   SHALL state what remains the operator's responsibility (a NAT64 prefix that Android does not report for the
   active network, for example one that a VPN's DNS uses) (M2).
2. `TECHNICAL.md` *Security model*, in the bullet on browsers and apps, SHALL say that an app-check download that a
   network change aborts gets the error for a list that cannot be downloaded (M2).
3. The KDoc of `AddressPolicy`, `CheckingDns`, `HttpClients`, `OkHttpHttpsGetter`, `downloadAssetLinks` and
   `DigitalAssetLinks` SHALL describe the new state, and no code comment SHALL keep the statement that an operator's
   NAT64 prefix is not recognised (M2).
4. `TECHNICAL.md` *Specs* SHALL list this spec (keltkey-docs.md).
5. The places in spec `global-addresses-and-unlisted-origins` that state the old limit SHALL be handled as design §0
   Q7 answers.
6. The declaration of `android.permission.ACCESS_NETWORK_STATE` SHALL be documented where design §0 Q5 answers.

### Requirement 4: Gate

With `export ANDROID_HOME=/projects/sandbox/.android-sdk ANDROID_USER_HOME=/projects/sandbox/.android
GRADLE_USER_HOME=/projects/sandbox/.gradle; unset APPLICATION_ID`:

1. `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug` SHALL pass.
2. `LOGGING=off ./gradlew --no-daemon assembleDev` SHALL pass.
3. `./gradlew --no-daemon assembleInsecure testInsecureUnitTest lintInsecure` SHALL pass.
4. The unit tests of acceptance criteria 1–3 SHALL be among the tests that pass, with no new lint baseline or
   suppression.
5. CI on the pull request SHALL pass.

## Non-functional requirements

1. The decoding of a reported prefix and the address rule SHALL make no network request and SHALL not depend on
   Android framework classes, so JVM unit tests cover them completely.
2. Reading the prefix SHALL make no network request.
3. No user-visible string, dependency, database schema, stored setting or notification channel SHALL be added. The
   only new permission is `android.permission.ACCESS_NETWORK_STATE` (a normal permission, design §4.1).
4. Unit tests are enough to verify this change; it MAY have no device check (M6).

## Acceptance criteria

1. `AddressPolicyTest` shows, for an injected prefix of each RFC 6052 length, one address embedding `10.0.0.1`
   refused and one embedding `8.8.8.8` allowed (design §8, table *Injected prefixes*), among them, with the prefix
   `2a02:db8:64::/96`, `2a02:db8:64::a00:1` refused and `2a02:db8:64::808:808` allowed.
2. `AddressPolicyTest` shows that each refused address of criterion 1 is allowed without an injected prefix, that an
   address outside the injected prefix is decided as without one, and that every existing case passes unchanged
   without an injected prefix.
3. `CheckingDnsTest` shows that, with the injected prefix `2a02:db8:64::/96`, a name answering one public A record
   and the AAAA record `2a02:db8:64::a00:1` is refused with `PrivateAddressException`, and one answering
   `2a02:db8:64::808:808` is returned unchanged.
4. `Nat64PrefixTest` shows that each RFC 6052 length is accepted, that the bits beyond the length do not matter, and
   that every other length is handled as design §0 Q6 answers.
5. `NetworkStateTest` shows which state transitions count as a network change, per design §0 Q3.
6. `HttpClientsTest` shows: a download started under an injected prefix refuses `‹prefix›::a00:1`; a network change
   during a running call aborts it with `NetworkChangedException`; a download started after the change reads the new
   prefix; a pooled connection is not reused across a network change or across different prefixes.
7. `FaviconFetcherTest` shows that a run ends after the first `NetworkChanged` result without trying a further
   source; `AssetLinksDownloadTest` shows that an aborted download returns `Failed("network changed", …)`.
8. The gate of Requirement 4 passes locally and in CI.

## Out of scope

- NAT64 prefixes of networks other than the active network, for example a VPN's underlying networks, unless design
  §0 Q4 brings them in.
- Discovering a NAT64 prefix by KeltKey's own DNS queries (RFC 7050).
- Checking the target or the proxy's own address when a proxy is configured.
- IP literals in download addresses, which `UrlPolicy` already refuses.
- Any change to the address blocks of global-addresses-and-unlisted-origins §3.2–§3.4 other than what design §0 Q1
  answers.
