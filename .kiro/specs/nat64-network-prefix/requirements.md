# Requirements: the network's NAT64 prefixes in the address rule

Related: [design](design.md) · [tasks](tasks.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [global-addresses-and-unlisted-origins](../global-addresses-and-unlisted-origins/requirements.md)

## Introduction

Without a proxy, KeltKey checks every address a host name resolves to before it downloads a site icon, a code's
`image` picture or a site's list of allowed apps (`assetlinks.json`). It refuses the host when the address rule
refuses any of these addresses. The rule already judges an IPv6 address in the NAT64 well-known prefix
`64:ff9b::/96`, in 6to4 and in Teredo by the IPv4 address it embeds. A NAT64 prefix that a network operator chose
itself (RFC 6052: /32, /40, /48, /56, /64 or /96) is not recognised, so on such a network `‹prefix›::a00:1` reaches
`10.0.0.1` and is allowed.

After this change KeltKey also recognises the network's own NAT64 prefixes. It learns them from two sources: the
prefix Android reports for the active network, and KeltKey's own query for the AAAA records of `ipv4only.arpa`
(RFC 7050). An address inside such a prefix is refused when the IPv4 address it embeds is refused. When KeltKey
cannot determine the prefixes, it makes no connection and the download fails.

The maintainer's decisions (M*n*) are in the [design's decision log](design.md#0-decision-log-authority), which is
the authority. A requirement marked *Proposal* comes from a technical decision of the spec's author (T*n*, design
§0) and binds nobody beyond this design.

## Glossary

- **Download:** an HTTPS request for a site icon (including the site's start page and its icon links), for the
  picture of a code's `image` parameter, or for a site's list of allowed apps (`assetlinks.json`), with each of its
  redirects and each of OkHttp's automatic resends.
- **Direct connection:** a connection for which the system proxy setting names no proxy (okhttp M4).
- **Name resolution:** one resolution of a host name for a direct connection. OkHttp makes one whenever it opens a
  new connection: for the first host, for a redirect target, or for a resend on a new connection. A reused pooled
  connection needs none.
- **Address rule:** the rule of global-addresses-and-unlisted-origins (the IANA blocks, the fixed embedded forms,
  `64:ff9b:1::/48`, Teredo), applied by `AddressPolicy`.
- **Reported prefix:** the NAT64 prefix Android reports for the active network (`LinkProperties.getNat64Prefix()`).
- **Found prefixes:** the NAT64 prefixes shown by the answer to KeltKey's AAAA query for `ipv4only.arpa`.
- **Known prefix:** the reported prefix or a found prefix.
- **Embedded IPv4 address:** the 4 bytes at the RFC 6052 position for a prefix's length (design §3.1).
- **NODATA:** a DNS answer with the response code NOERROR and no AAAA record.
- **The prefixes cannot be determined:** a source gives neither a prefix nor a definite "no prefix" (Requirement 3).

## Requirements

### Requirement 1: Addresses inside a known prefix

1. WHEN an IPv6 address of a name resolution lies inside a known prefix, THE app SHALL read its embedded IPv4 address
   at the RFC 6052 position for that prefix's length (/32, /40, /48, /56, /64 or /96), and SHALL refuse the host when
   the address rule refuses that IPv4 address (M1).
2. THE app SHALL apply every known prefix (M1).
3. THE app MAY keep every refusal of the address rule: an address the address rule refuses stays refused, whatever a
   known prefix gives (M5).
4. THE app MAY ignore the reserved bits (byte 8 and the suffix) when it reads the embedded IPv4 address (M6).
5. WHEN no prefix is known, THE app MAY do nothing more: `64:ff9b::/96` and the other fixed forms are judged by the
   address rule as today (M7).

### Requirement 2: Every check passes

1. THE app SHALL use both sources, the reported prefix and the found prefixes. It SHALL allow a host only when every
   check passes: the address rule, the reported prefix and the found prefixes. WHEN one check refuses the host, THE
   app SHALL refuse it; the other checks are then not needed (M8).
2. THE app MAY run the checks that need no lookup first (the address rule, then the reported prefix), refuse the host
   without the `ipv4only.arpa` lookup when one of them refuses it, and otherwise make the lookup and check the host
   against the found prefixes (M10).
3. THE app MAY use only the active network's reported prefix, not that of a VPN's underlying networks (M9).
4. THE app MAY read the reported prefix and make the `ipv4only.arpa` lookup at every name resolution of a direct
   connection, with no state kept per download (M13).
5. THE app MAY keep no cache of its own for the `ipv4only.arpa` answer; the system resolver's per-network cache
   answers repeated lookups (M12).
6. A network change during a download MAY abort nothing, and a connection opened before a network change MAY be
   reused after it (M14, M15).

### Requirement 3: Fail closed

1. WHEN the prefixes cannot be determined for a name resolution, THE app SHALL make no connection for that host, and
   the download SHALL fail (M16).
2. THE app MAY ask for the AAAA records of `ipv4only.arpa` with a lookup that returns the DNS result (Android's
   `DnsResolver`). AAAA records give their prefixes; NODATA gives no prefix; any other result (NXDOMAIN, a server
   failure, a timeout, no answer) means the prefixes cannot be determined (M17).
3. *Proposal (T2, T3):* the prefixes also cannot be determined when an AAAA record of `ipv4only.arpa` holds neither
   `192.0.0.170` nor `192.0.0.171` at any RFC 6052 position, when the reported prefix has a length that is not an
   RFC 6052 length, when there is no active network or no link properties for it, or when reading the reported
   prefix throws.
4. *Proposal (T5):* the app waits at most 5 s for the answer of one `ipv4only.arpa` lookup; past that, the prefixes
   cannot be determined.

### Requirement 4: One resolver

1. All checks of a name resolution and their order SHALL live in KeltKey's own resolver, `CheckingDns`, and its
   helpers: the name lookup, the address rule, the reported prefix and the `ipv4only.arpa` lookup. The resolver SHALL
   return to OkHttp only addresses that passed every check (M20).
2. A caller (the site-icon and code-picture download, the app-list download) SHALL only receive a failure, and not
   download, when the resolver refuses the host or cannot determine the prefixes (M20).
3. The proxy choice MAY stay in `HttpClients.forUri`; `CheckingDns` MAY take no proxy argument and MAY never be
   called for a proxied connection (M21).
4. WHEN a proxy is configured for a connection, THE app MAY make neither the host's name resolution nor the
   `ipv4only.arpa` lookup; the proxy resolves the name (M11).
5. A host refused by a known prefix SHALL count as a failed download, exactly as a host the address rule refuses
   (M20). *Proposal (T7):* an icon or picture attempt keeps the label `PrivateAddress` (okhttp T6).
6. A download whose prefixes cannot be determined SHALL count as a failed download like any other failed connection:
   an icon or picture download shows no message and keeps the icon the entry had; an app check shows the existing
   error for a list that cannot be downloaded (M16, M20).

### Requirement 5: Permission and privacy

1. THE app MAY declare `android.permission.ACCESS_NETWORK_STATE` and document it in `TECHNICAL.md` only, while it
   stores no network information. IF the app ever stores network information, THEN the privacy texts SHALL mention it
   (M18).
2. The privacy texts (`app_privacy_*` in every language, the README's *Privacy* section) MAY stay unchanged for the
   `ipv4only.arpa` lookup, while the app persists no additional information. IF the app ever persists additional
   information, THEN the privacy texts SHALL describe it (M19).

### Requirement 6: Documentation and code comments

1. `TECHNICAL.md` *Security model › Site icons* SHALL no longer state that a NAT64 prefix a network operator chose
   itself is not recognised (M1, keltkey-docs.md). *Proposal (T11):* it describes the known prefixes, their two
   sources, the order of the checks, and that a download fails when the prefixes cannot be determined, with the
   consequence for a network whose DNS server does not answer the `ipv4only.arpa` query.
2. *Proposal (T11):* `TECHNICAL.md` *Security model*, in the bullet on the app check, states that a site for which
   KeltKey cannot determine the prefixes gets the error for a list that cannot be downloaded, and a new bullet
   documents `ACCESS_NETWORK_STATE` (M18).
3. `TECHNICAL.md` *Specs* SHALL list this spec (keltkey-docs.md).
4. The spec folder `global-addresses-and-unlisted-origins` SHALL stay unchanged (M2).
5. The KDoc of `AddressPolicy` SHALL no longer state that an operator's own NAT64 prefix is not recognised (M1).
   *Proposal (T11):* the KDoc of `CheckingDns` and `HttpClients` describes the new checks and their order.

### Requirement 7: Tests and gate

1. Unit tests MAY be the only tests of this change; the spec need not plan a device check (M3).
2. How Android reports an empty `ipv4only.arpa` answer on a device MAY be settled by the existing emulator group G3
   on a *build-apk* run of the pull request's branch, run after the code step; a failure of its icon download goes
   to the maintainer before the merge. No `TESTS.md` check and no `device-test.md` is added for it (M4).
3. With `export ANDROID_HOME=/projects/sandbox/.android-sdk ANDROID_USER_HOME=/projects/sandbox/.android
   GRADLE_USER_HOME=/projects/sandbox/.gradle; unset APPLICATION_ID`, these SHALL pass:
   `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug`,
   `LOGGING=off ./gradlew --no-daemon assembleDev`, and
   `./gradlew --no-daemon assembleInsecure testInsecureUnitTest lintInsecure`. *Proposal (T10):* with no new lint
   baseline and no suppressed lint check.
4. CI on the pull request SHALL pass.

## Non-functional requirements

1. *Proposal (T9):* nothing in `net/` logs. No prefix, lookup answer or network information is logged, stored or
   sent anywhere; a failure's message names only the host and a fixed reason.
2. *Proposal (T6):* `CheckingDns` keeps no state between name resolutions and is safe for concurrent use.
3. *Proposal (T9):* no new dependency, database schema, stored setting, notification channel or user-visible string
   is added; the only new permission is `ACCESS_NETWORK_STATE` (M18).

## Acceptance criteria

*Proposal (T10):* these criteria check this design. Where they test a MAY decision (M5, M10, M11, M13), they check
the design's choice, which binds nobody beyond this design.

1. `Nat64PrefixTest` shows, for each RFC 6052 length, with the prefixes of design §8 *Prefixes per length*: the
   address embedding `10.0.0.1` gives `10.0.0.1` and the one embedding `8.8.8.8` gives `8.8.8.8`; the first and last
   address of the prefix are inside it and the nearest address on each side is outside; the reserved bits are
   ignored; any other length and a 4-byte address are rejected.
2. `Nat64AnswersTest` shows for the `ipv4only.arpa` answer: each row of design §8 *Answers per length* gives exactly
   that prefix; records of two prefixes give both; a record with a well-known address at two positions gives both
   prefixes; NODATA gives no prefix; the rcodes 2 (server failure), 3 (NXDOMAIN), 5 (refused) and any other non-zero
   rcode give "cannot be determined", also with an AAAA record; an AAAA record without a well-known address gives
   "cannot be determined"; `onError` with `ERROR_SYSTEM` (send error or timeout), `ERROR_PARSE` and an unknown code
   give "cannot be determined".
3. `Nat64AnswersTest` shows for the reported prefix: none gives no prefix, each RFC 6052 length gives that prefix,
   the length 72 and a 4-byte address give "cannot be determined".
4. `Nat64AnswersTest` shows for the wait: an answer delivered in time, or inside the start of the query, is returned;
   no answer within the limit gives "cannot be determined" and cancels the query; a start that throws gives "cannot
   be determined"; an interrupt gives "cannot be determined" and keeps the thread's interrupt flag; a second answer
   is ignored.
5. `CheckingDnsTest` shows, for each RFC 6052 length, once with the prefix as the reported prefix and once as a found
   prefix: a public A record plus the address embedding `10.0.0.1` is refused with `PrivateAddressException`; a
   public A record plus the address embedding `8.8.8.8` is returned unchanged and in order.
6. `CheckingDnsTest` shows the order and the short cut: an address the address rule refuses is refused with neither
   source asked; an address the reported prefix refuses is refused without the `ipv4only.arpa` lookup; the lookup is
   made once after both checks allowed the host; a second name resolution asks both sources again.
7. `CheckingDnsTest` shows that a source that cannot determine the prefixes, or that throws, gives
   `Nat64UnknownException` and no address; after a reported prefix that cannot be determined, no lookup is made.
8. `CheckingDnsTest` shows that a found prefix `64:ff9b::/64` refuses `64:ff9b::808:808`, which embeds `0.0.0.8` at
   the /64 position (M1), and that `fd00:64::808:808` stays refused with the known prefix `fd00:64::/96` (M5).
9. `HttpClientsTest`, `OkHttpHttpsGetterTest` and `AssetLinksDownloadTest` show: a host refused by a known prefix gets
   no connection (`PrivateAddress`, or `Failed("fetch failed", …)` with `PrivateAddressException` in the cause
   chain); a host whose prefixes cannot be determined gets no connection (the icon or picture attempt fails, the app
   list gives `Failed("fetch failed", …)` with `Nat64UnknownException` in the cause chain); a redirect to a second
   host asks both sources again; a proxied request asks neither source.
10. All existing unit tests pass, changed only where they construct `HttpClients` or `CheckingDns`.
11. The gate of Requirement 7.3 passes locally, and CI passes on the pull request.
