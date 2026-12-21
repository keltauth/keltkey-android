# Tasks: the network's NAT64 prefixes in the address rule

Related: [requirements](requirements.md) · [design](design.md) · [device test](device-test.md)

Every Gradle command runs with the environment of [`keltkey-build-env.md`](../../steering/keltkey-build-env.md) and
`unset APPLICATION_ID`. Agent artifacts go to `.agents/`, never into the spec folder. Earlier specs are not modified
(M2). No task starts before the maintainer has approved the spec. The automated tests are JVM unit tests (M3, T10);
the one device check is emulator check 432 (T12).

- [ ] 1. **Pure NAT64 code** — `net/Nat64.kt` per design §3 and §4.1: `Nat64Prefix`, `Nat64Answer`,
  `Nat64Sources`, `Nat64UnknownException`, `reportedAnswer`, `ipv4OnlyAnswer`, `ipv4OnlyError`, `awaitAnswer`,
  `LOOKUP_WAIT_MS` (M1, M5, M6, M16, T1–T3, T5). Tests: `Nat64PrefixTest` with every row of *Prefixes per length*
  (each RFC 6052 length: containment at both ends and both sides, the embedded `10.0.0.1` and `8.8.8.8`, the
  reserved bits of M5, rejected lengths); `Nat64AnswersTest` with every row of *Answers per length*, several
  prefixes, a well-known address at two positions, NODATA, rcode 2, 3 and 5, an AAAA record without a well-known
  address, `ERROR_PARSE` and `ERROR_SYSTEM`, the reported prefix at each length, none and length 72, and the wait:
  answer in time, answer inside `start`, no answer (cancelled), a `start` that throws, an interrupt (flag kept), a
  second answer. (R1.1, R1.4, R3.2–R3.4; acceptance criteria 1–3)
- [ ] 2. **The resolver** — `net/CheckingDns.kt` per design §5.1 and §5.2, `net/HttpClients.kt` per §5.3 (M7, M9,
  M12, M15, M19, M20, T6–T8); `test/.../net/FakeNat64.kt`; `TlsTestServer.clients` and the existing tests adapted to
  the new parameter only. Tests in `CheckingDnsTest`: each row of *Prefixes per length* once as the reported prefix
  and once as a found prefix (refused and allowed address); the order and short cut (address rule refuses: no source
  asked; reported prefix refuses: no lookup; both allow: one call of each source per lookup, asked again at the next
  lookup); `Unknown` or a throw of either source gives `Nat64UnknownException` with no address returned, and no
  lookup after a failed reported prefix; `64:ff9b::/64` refuses `64:ff9b::808:808`; `fd00:64::808:808` stays
  refused (M4). `HttpClientsTest` per design §8. (R1.2, R1.3, R1.5, R2, R3.1, R4.1, R4.3, R4.4;
  acceptance criteria 4–7, 9)
- [ ] 3. **The downloads** — no production change (F4). Tests in `OkHttpHttpsGetterTest` and
  `AssetLinksDownloadTest` per design §8: a host refused by a known prefix and a host whose prefixes cannot be
  determined get no connection and the existing failure; a redirect to a second host asks both sources again; a
  proxied request asks neither. (R4.2, R4.5, R4.6; acceptance criterion 8)
- [ ] 4. **Android adapter** — `net/AndroidNat64Sources.kt` per design §4.2 and §4.3 (`ConnectivityManager`,
  `LinkProperties.getNat64Prefix()`, `DnsResolver.getInstance().query` with `TYPE_AAAA`, `FLAG_EMPTY`, a direct
  executor and a `CancellationSignal`, `@Suppress("DEPRECATION")` with its comment); `ACCESS_NETWORK_STATE` in
  `AndroidManifest.xml`; `HttpClients(AndroidNat64Sources(appContext))` in `AppContainer` (M7, M8, M11, M16, M17,
  T3–T5). Covered by the build and lint. (R2.3, R5.1)
- [ ] 5. **KDoc** — `AddressPolicy`, `CheckingDns` and `HttpClients` per design §7, without the sentence that an
  operator's NAT64 prefix is not recognised (M1, T11). (R6.5)
- [ ] 6. **Documentation** — `TECHNICAL.md` per design §7: *Security model › Site icons* (citation, the known
  prefixes and their order, the failure and the home-router consequence, the sentence on unrecognised prefixes, the
  proxy sentence), the app-check bullet, the bullet *Network state permission*, and the *Specs* row. Privacy texts
  and `global-addresses-and-unlisted-origins` unchanged (M2, M17, M18). `TESTS.md` check 432 as not run and the
  summary per design §7 (T12). (R5, R6.1–R6.4, R7.4; acceptance criterion 11)
- [ ] 7. **Gate** — `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug`,
  `LOGGING=off ./gradlew --no-daemon assembleDev`, and
  `./gradlew --no-daemon assembleInsecure testInsecureUnitTest lintInsecure`, with no new lint baseline or
  suppression of a lint check; CI on the pull request. (R7; acceptance criterion 10)
- [ ] 8. **Pull request** — its body lists check 432 as the emulator check still to run before the merge, and the
  points the spec could not verify (design §0, U1–U6), U2 first, with check 432 as the check of U2.
- [ ] 9. **Emulator check** — check 432 per [`device-test.md`](device-test.md) on an emulator, before the merge;
  record the result in `device-test.md` and `TESTS.md`. If it fails, stop and put the result to the maintainer
  (T12). (R7.4; acceptance criterion 11)
