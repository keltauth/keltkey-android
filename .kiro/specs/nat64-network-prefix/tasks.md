# Tasks: the network's NAT64 prefixes in the address rule

Related: [requirements](requirements.md) · [design](design.md)

Every Gradle command runs with the environment of [`keltkey-build-env.md`](../../steering/keltkey-build-env.md) and
`unset APPLICATION_ID`. Agent artifacts go to `.agents/`, never into the spec folder. Earlier specs are not modified
(M2). No task starts before the maintainer has approved the spec. All tests are JVM unit tests (M3, T10); there is
no device check. The G3 run of design §8.1 (M4) is the orchestrator's, after task 8; it is not a task of this list.

- [ ] 1. **Pure NAT64 code** — `net/Nat64.kt` per design §3, §4.1 and §5.2: `Nat64Prefix`, `Nat64Answer`,
  `Nat64Sources`, `Nat64UnknownException`, `reportedAnswer`, `ipv4OnlyAnswer`, `ipv4OnlyError`, `awaitAnswer`,
  `LOOKUP_WAIT_MS` (M1, M6, M7, M17, T1–T3, T5, T7). Tests per design §8:
  - `Nat64PrefixTest`: each RFC 6052 length (/32, /40, /48, /56, /64, /96) with its row of *Prefixes per length*:
    containment at the first and last address and just outside on each side, the embedded `10.0.0.1` and `8.8.8.8`;
    the reserved bits of M6; the rejected lengths and the 4-byte address.
  - `Nat64AnswersTest`, the `ipv4only.arpa` answer: each RFC 6052 length with its row of *Answers per length*;
    several prefixes; a well-known address at two positions; NODATA; every failure class: rcode 2 (server failure),
    3 (NXDOMAIN), 5 (refused) and 4, also with an AAAA record; an AAAA record without a well-known address;
    `ERROR_SYSTEM` (send error, timeout), `ERROR_PARSE` and an unknown code.
  - `Nat64AnswersTest`, the reported prefix: none, each RFC 6052 length, the length 72, a 4-byte address.
  - `Nat64AnswersTest`, the wait: an answer in time, an answer inside `start`, no answer (cancelled), a `start` that
    throws, an interrupt (flag kept), a second answer.

  (R1.1, R1.4, R3.2–R3.4; acceptance criteria 1–4)
- [ ] 2. **The resolver** — `net/CheckingDns.kt` per design §5.1, `net/HttpClients.kt` per §5.3 (M8, M10, M13, M16,
  M20, M21, T6, T8); `test/.../net/FakeNat64.kt`; `TlsTestServer.clients` and the existing tests changed only where
  they construct `HttpClients` or `CheckingDns`. Tests in `CheckingDnsTest`:
  - both prefix sources at each RFC 6052 length: each row of *Prefixes per length* once as `reported` and once as
    `found`, with the refused and the allowed address;
  - the order and the short cut: the address rule refuses, no source asked; the reported prefix refuses, no lookup;
    both allow, one call of each source per lookup, both asked again at the next lookup;
  - the failures: `Unknown` or a throw of either source gives `Nat64UnknownException` and no address, with no lookup
    after a reported prefix that cannot be determined;
  - `64:ff9b::/64` refuses `64:ff9b::808:808`; `fd00:64::808:808` stays refused (M5).

  `HttpClientsTest` per design §8. (R1.2, R1.3, R1.5, R2, R3.1, R4.1, R4.3, R4.4; acceptance criteria 5–8, 10)
- [ ] 3. **The downloads** — no production change (F6). Tests in `OkHttpHttpsGetterTest` and
  `AssetLinksDownloadTest` per design §8: a host refused by a known prefix and a host whose prefixes cannot be
  determined get no connection and the existing failure; a redirect to a second host asks both sources again; a
  proxied request asks neither. (R4.2, R4.5, R4.6; acceptance criterion 9)
- [ ] 4. **Android adapter** — `net/AndroidNat64Sources.kt` per design §4.2 and §4.3 (`ConnectivityManager`,
  `LinkProperties.getNat64Prefix()`, `DnsResolver.getInstance().query` with `TYPE_AAAA`, `FLAG_EMPTY`, a direct
  executor and a `CancellationSignal`, `@Suppress("DEPRECATION")` with its comment);
  `ACCESS_NETWORK_STATE` in `AndroidManifest.xml`; `HttpClients(AndroidNat64Sources(appContext))` in `AppContainer`
  (M8, M9, M12, M17, M18, T3–T5). No unit test (Android classes); covered by the build and lint. (R2.3, R5.1)
- [ ] 5. **KDoc** — `AddressPolicy`, `CheckingDns` and `HttpClients` per design §7, without the sentence that an
  operator's own NAT64 prefix is not recognised (M1, T11). (R6.5)
- [ ] 6. **Documentation** — `TECHNICAL.md` per design §7: *Security model › Site icons*, the app-check bullet, the
  bullet *Network state permission*, and the *Specs* row. The privacy texts, `TESTS.md` and
  `global-addresses-and-unlisted-origins` stay unchanged (M2, M4, M18, M19). (R5, R6.1–R6.4)
- [ ] 7. **Gate** — `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug`,
  `LOGGING=off ./gradlew --no-daemon assembleDev`, and
  `./gradlew --no-daemon assembleInsecure testInsecureUnitTest lintInsecure` pass, with no new lint baseline or
  suppressed lint check (T10); then CI on the pull request. (R7.3, R7.4; acceptance criterion 11)
- [ ] 8. **Pull request** — its body lists the points the spec could not verify (design §0, U1–U5), U1 first, and
  says that the G3 run of design §8.1 follows before the merge, and that it shows U1 only if the runner's DNS has no
  DNS64 (U2). (R7.2)
