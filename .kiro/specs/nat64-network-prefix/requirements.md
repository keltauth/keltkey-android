# Requirements: the network's NAT64 prefixes in the address rule

Related: [design](design.md) · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [global-addresses-and-unlisted-origins](../global-addresses-and-unlisted-origins/requirements.md)

## Introduction

Without a proxy, KeltKey checks every address a host name resolves to before it downloads a site icon, a code's
`image` picture or a site's list of allowed apps (`assetlinks.json`), and refuses the host if any address is refused
by the address rule. The rule already decides an IPv6 address in the NAT64 well-known prefix `64:ff9b::/96`, in 6to4
and in Teredo by the IPv4 address it embeds. A NAT64 prefix that a network operator chose itself (RFC 6052: /32, /40,
/48, /56, /64 or /96) is not recognised: on such a network, `‹prefix›::a00:1` reaches `10.0.0.1` and is allowed.

After this change KeltKey also recognises the network's own NAT64 prefixes, from two sources: the prefix Android
reports for the active network, and KeltKey's own lookup of `ipv4only.arpa` (RFC 7050). An address inside such a
prefix is refused when the IPv4 address it embeds is refused. When KeltKey cannot determine the prefixes, it makes no
connection and the download fails.

The maintainer's decisions are recorded in the [design's decision log](design.md#0-decision-log-authority), which is
the authority. A requirement marked *proposal* comes from a technical decision of the spec's author (design §0,
*Technical decisions*) and binds nobody beyond this design.

## Glossary

- **Download:** an HTTPS request for a site icon (including the site's start page and its icon links), for the
  picture of a code's `image` parameter, or for a site's list of allowed apps (`assetlinks.json`), with each of its
  redirects and OkHttp's automatic resends.
- **Direct connection:** a connection for which the system proxy setting names no proxy (okhttp M4).
- **Name resolution:** one resolution of a host name for a direct connection, made whenever OkHttp opens a new
  connection: for the first host, a redirect target, or a resend on a new route. A reused pooled connection makes
  none.
- **Address rule:** the rule of global-addresses-and-unlisted-origins (the IANA blocks, the fixed embedded forms,
  `64:ff9b:1::/48`, Teredo), applied by `AddressPolicy`.
- **Reported prefix:** the NAT64 prefix Android reports for the active network (`LinkProperties.getNat64Prefix()`).
- **Found prefixes:** the NAT64 prefixes that the answer to KeltKey's AAAA query for `ipv4only.arpa` shows
  (RFC 7050 §3).
- **Known prefix:** the reported prefix or a found prefix.
- **Embedded IPv4 address:** the 4 bytes at the RFC 6052 position for a prefix's length (design §3.1).
- **NODATA:** a DNS answer with the response code NOERROR and no AAAA record.

## Requirements

### Requirement 1: Addresses inside a known prefix

1. WHEN an IPv6 address of a name resolution lies inside a known prefix, THE app SHALL read its embedded IPv4 address
   at the RFC 6052 position for that prefix's length (/32, /40, /48, /56, /64 or /96), and SHALL refuse the host when
   the address rule refuses that IPv4 address (M1).
2. THE app SHALL apply every known prefix: the reported prefix and every found prefix (M1, M7).
3. THE app MAY keep every refusal of the address rule: an address the address rule refuses stays refused, whatever a
   known prefix gives (M4).
4. THE app MAY ignore the reserved bits (byte 8 and the suffix) when it reads the embedded IPv4 address (M5).
5. WHEN no prefix is known, THE app MAY do nothing more: `64:ff9b::/96` and the other fixed forms are decided by the
   address rule as today (M6).

### Requirement 2: Every check passes

1. THE app SHALL allow a host only when every check passes: the address rule, the reported prefix and the found
   prefixes. WHEN one check refuses the host, THE app SHALL refuse it, and the other checks are not needed (M7).
2. THE app MAY run the checks that need no lookup first (the address rule, then the reported prefix), and MAY make
   the `ipv4only.arpa` lookup only when they allow the host (M9).
3. THE app MAY use only the active network's reported prefix, not that of a VPN's underlying networks (M8).
4. THE app MAY read the reported prefix and make the `ipv4only.arpa` lookup at every name resolution, with no state
   kept per download (M12).
5. THE app MAY keep no cache of its own for the `ipv4only.arpa` answer; the system resolver's per-network cache
   answers repeated lookups (M11).
6. A network change during a download MAY abort nothing, and a connection opened before a network change MAY be
   reused after it (M13, M14).

### Requirement 3: Fail closed

1. WHEN the prefixes cannot be determined for a name resolution, THE app SHALL make no connection for that host, and
   the download SHALL fail (M15).
2. THE app MAY ask for AAAA records of `ipv4only.arpa` with a lookup that returns the DNS result. AAAA records give
   their prefixes; NODATA gives no prefix; any other result (NXDOMAIN, a server failure, a timeout, no answer, an
   error) means the prefixes cannot be determined (M16, M15).
3. *Proposal (T2, T3):* an AAAA record of `ipv4only.arpa` that holds neither `192.0.0.170` nor `192.0.0.171` at any
   RFC 6052 position, a reported prefix whose length is not an RFC 6052 length, no active network, or no link
   properties for it, means the prefixes cannot be determined.
4. *Proposal (T5):* the app SHALL wait at most 5 s for the answer of one `ipv4only.arpa` lookup; past that, the
   prefixes cannot be determined.

### Requirement 4: One resolver

1. All checks of a name resolution and their order SHALL live in KeltKey's own resolver, `CheckingDns`, and its
   helpers: the name lookup, the address rule, the reported prefix and the `ipv4only.arpa` lookup. It SHALL return
   to OkHttp only addresses that passed every check (M19).
2. A caller (the site-icon and code-picture download, the app-list download) SHALL only receive a failure and not
   download when the resolver refuses the host or cannot determine the prefixes (M19).
3. The proxy choice MAY stay in `HttpClients.forUri`; `CheckingDns` MAY take no proxy argument and MAY never be
   called for a proxied connection (M20).
4. WHEN a proxy is configured for a connection, THE app MAY make neither the host's name resolution nor the
   `ipv4only.arpa` lookup; the proxy resolves the name (M10).
5. A host refused by a known prefix SHALL count as a failed download, exactly as a host the address rule refuses: an
   icon or picture download logs `PrivateAddress` and shows no message; an app check shows the existing error for a
   list that cannot be downloaded (M19, okhttp T6, unchanged).
6. A download whose prefixes cannot be determined SHALL count as a failed download like any other failed connection:
   an icon or picture download shows no message and keeps the icon the entry had; an app check shows the existing
   error for a list that cannot be downloaded (M15, M19).

### Requirement 5: Permission and privacy

1. THE app MAY declare `android.permission.ACCESS_NETWORK_STATE` and document it in `TECHNICAL.md` only, while it
   stores no network information. IF the app ever stores network information, THEN the privacy texts SHALL mention it
   (M17).
2. THE privacy texts (`app_privacy_*` in every language, the README's *Privacy* section) MAY stay unchanged for the
   `ipv4only.arpa` lookup, while the app persists no additional information. IF the app ever persists a prefix, a
   lookup result or network information, THEN the privacy texts SHALL describe it (M18).

### Requirement 6: Documentation and code comments

1. `TECHNICAL.md` *Security model › Site icons* SHALL no longer state that a NAT64 prefix an operator chose itself
   is not recognised (M1, keltkey-docs.md). *Proposal (T11):* it describes the known prefixes, their two sources,
   the order of the checks, and that a download fails when the prefixes cannot be determined, including the
   consequence for a network whose DNS server does not answer the `ipv4only.arpa` query.
2. *Proposal (T11):* `TECHNICAL.md` *Security model*, in the bullet on the app check, states that a download whose
   prefixes cannot be determined gets the error for a list that cannot be downloaded.
3. `TECHNICAL.md` *Specs* SHALL list this spec (keltkey-docs.md).
4. The spec folder `global-addresses-and-unlisted-origins` SHALL stay unchanged (M2).
5. The KDoc of `AddressPolicy` SHALL no longer state that an operator's NAT64 prefix is not recognised (M1,
   keltkey-docs.md). *Proposal (T11):* the KDoc of `AddressPolicy`, `CheckingDns` and `HttpClients` describes the
   new rule.

### Requirement 7: Tests and gate

1. Unit tests MAY be the only tests: the spec need not plan a device check. Device checks are not forbidden; where
   the spec finds one necessary, it MAY plan one, preferably on an emulator (M3).
2. With `export ANDROID_HOME=/projects/sandbox/.android-sdk ANDROID_USER_HOME=/projects/sandbox/.android
   GRADLE_USER_HOME=/projects/sandbox/.gradle; unset APPLICATION_ID`, these SHALL pass, with no new lint baseline or
   suppression of a lint check: `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug`,
   `LOGGING=off ./gradlew --no-daemon assembleDev`, and
   `./gradlew --no-daemon assembleInsecure testInsecureUnitTest lintInsecure`.
3. CI on the pull request SHALL pass.
4. *Proposal (T12):* an emulator check (`TESTS.md` check 432) shows on a network without DNS64 that a picture
   download without a proxy succeeds, so that NODATA for `ipv4only.arpa` gives no prefix and not a failure. It runs
   before the merge; if it fails, the change is not merged and the result goes to the maintainer.

## Non-functional requirements

1. *Proposal (T9):* nothing in `net/` logs. No prefix, lookup answer or network information is logged, stored or
   sent anywhere; a failure's message names only the host and a fixed reason.
2. *Proposal (T6):* `CheckingDns` keeps no state between name resolutions and is safe for concurrent use.
3. *Proposal (T9):* no new dependency, database schema, stored setting, notification channel or user-visible string
   is added. The only new permission is `ACCESS_NETWORK_STATE` (M17).
4. *Proposal (T10):* the decoding of prefixes and answers, the order of the checks and the classification of every
   lookup result are covered by JVM unit tests; the thin Android adapter is covered by the build and lint.

## Acceptance criteria

1. `Nat64PrefixTest` shows, for each RFC 6052 length, with the prefixes of design §8 *Prefixes per length*: the
   address embedding `10.0.0.1` gives `10.0.0.1`, the one embedding `8.8.8.8` gives `8.8.8.8`; the first and last
   address of the prefix are inside and the nearest address on each side outside; any other length and a 4-byte
   address are rejected.
2. `Nat64AnswersTest` shows: each row of design §8 *Answers per length* gives exactly that prefix; two records of
   different prefixes give both; `2a02:db8:c000:aa::c000:aa` gives the /32 and the /96 prefix; NODATA gives no
   prefix; rcode 2, rcode 3 and rcode 5 fail closed; an AAAA record without a well-known address fails closed; an
   error of either code fails closed; a reported prefix of each RFC 6052 length is accepted, none gives no prefix, a
   length of 72 fails closed.
3. `Nat64AnswersTest` shows for the wait: an answer delivered before the limit is returned; no answer within the limit
   fails closed and cancels the query; a start that throws fails closed; an interrupt fails closed and keeps the
   thread's interrupt flag; a second answer is ignored.
4. `CheckingDnsTest` shows, for each RFC 6052 length, once with the prefix as the reported prefix and once as a found
   prefix: public A plus the address embedding `10.0.0.1` refused with `PrivateAddressException`, public A plus the
   address embedding `8.8.8.8` returned unchanged and in order.
5. `CheckingDnsTest` shows the order and the short cut: an address the address rule refuses is refused with neither
   source asked; an address the reported prefix refuses is refused with no `ipv4only.arpa` lookup; the lookup is made
   only after both checks allowed the host; each name resolution asks each source again.
6. `CheckingDnsTest` shows that a source that cannot determine the prefixes, or that throws, gives
   `Nat64UnknownException` before any address is returned, and that after a failed reported prefix no lookup is made.
7. `CheckingDnsTest` shows that a known prefix `64:ff9b::/64` refuses `64:ff9b::808:808`, which embeds `0.0.0.8` at
   the /64 position (M1), and that an address the address rule refuses stays refused inside a known prefix
   (`fd00:64::808:808` with `fd00:64::/96`, M4).
8. `HttpClientsTest`, `OkHttpHttpsGetterTest` and `AssetLinksDownloadTest` show: a host refused by a known prefix
   gets no connection (`PrivateAddress` / `Failed("fetch failed", …)` with `PrivateAddressException` in the cause
   chain); a host whose prefixes cannot be determined gets no connection (an icon or picture attempt fails, the app
   list returns `Failed("fetch failed", …)` with `Nat64UnknownException` in the cause chain); a redirect to a second
   host asks the sources again for it; a proxied request asks neither source.
9. All existing unit tests pass, adapted only to the new constructor parameter.
10. The gate of Requirement 7.2 passes locally and CI passes on the pull request.
11. *Proposal (T12):* check 432 is in `device-test.md` and in `TESTS.md`, and passes on an emulator before the merge.
