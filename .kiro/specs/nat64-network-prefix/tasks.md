# Tasks: the network's NAT64 prefix in the address rule

Related: [requirements](requirements.md) · [design](design.md)

Every Gradle command runs with `export ANDROID_HOME=/projects/sandbox/.android-sdk ANDROID_USER_HOME=/projects/sandbox/.android
GRADLE_USER_HOME=/projects/sandbox/.gradle; unset APPLICATION_ID` (see [`keltkey-build-env.md`](../../steering/keltkey-build-env.md)).
Agent artifacts go to `.agents/`, never into the spec folder. Earlier specs are not modified, also not
`global-addresses-and-unlisted-origins` (M17). No task starts before the maintainer has approved the spec and
answered design Q1–Q3.

- [ ] 1. **Prefix and address rule** — `net/Nat64Prefix.kt` (`Nat64Prefix`, `Nat64UnknownException`) per design §3.1
  (T1) and `AddressPolicy.allowed(address, prefixes)` per §3.2 (M1, M7, M8, T2); `Nat64PrefixTest` (new) and
  `AddressPolicyTest` per §8: for an injected prefix at each RFC 6052 length (/32, /40, /48, /56, /64, /96) the
  address embedding `10.0.0.1` refused and the one embedding `8.8.8.8` allowed (table *Injected prefixes*), among
  them `2a02:db8:64::a00:1` refused and `2a02:db8:64::808:808` allowed with `2a02:db8:64::/96`; the same addresses
  allowed without a prefix; an address outside the prefixes unchanged; two prefixes at once; every existing case
  unchanged with no prefix; with the injected prefix `64:ff9b::/64`, `64:ff9b::808:808` refused; where the
  implementation follows M7 and M8, the M7 and M8 cases. (R1.1, R1.2, R1.8–R1.10; acceptance criteria 1, 2)
- [ ] 2. **Sources** — `net/Nat64Sources.kt` (`Nat64PrefixReader`, `reportedNat64Prefix`, `nat64PrefixesIn`,
  `discoverNat64Prefixes`) per design §4.2 (M9, M13, M15, T3), and `net/ActiveNetworkPrefixReader.kt` per §4.3 with
  `ACCESS_NETWORK_STATE` in the manifest (M10); `Nat64SourcesTest` (new) per §8, with the table *Discovery answers*
  for each RFC 6052 length. Nothing of the network, the reported prefix or the answer is stored or logged.
  (R1.4, R1.7, R2.4; acceptance criterion 4)
- [ ] 3. **Checking lookup and downloads** — `CheckingDns` in the order of design §5.2 (M11, M12), with the discovery
  per call or per download as the answer to Q1 decides; `HttpClients` with `reported`, `discover`, `startDownload()`,
  `Download` and the per-prefix clients per §5.1 and §5.2 (M3, M4, M14, M18, T4, T5), and the proxy case per the
  answer to Q2; `forUri` replaced by `Download.clientFor`; `AppContainer` passes `ActiveNetworkPrefixReader`;
  `TlsTestServer.clients` takes `reported` and `discover`; `CheckingDnsTest` and `HttpClientsTest` per §8, the
  existing proxy and settings cases against `clientFor`. (R1.3, R1.5, R1.6, R2.1–R2.3; acceptance criteria 3, 5)
- [ ] 4. **Icons, pictures and app lists** — `HttpsGetter.open()`, `HttpsSession`, `NAT64_UNKNOWN`,
  `OkHttpHttpsGetter` and `FaviconFetcher` per design §5.3; `downloadAssetLinks` per §5.4 (T6, T7);
  `FaviconFetcherTest`, `OkHttpHttpsGetterTest` and `AssetLinksDownloadTest` per §8. (R1.12, R2.3; acceptance
  criterion 6)
- [ ] 5. **Code comments** — the KDoc of `AddressPolicy` (the prefixes and the RFC 6052 positions; the sentence that
  an operator's NAT64 prefix is not recognised removed), `CheckingDns`, `HttpClients`, `OkHttpHttpsGetter`,
  `downloadAssetLinks` and `DigitalAssetLinks` per design §7; `grep -rn "not recognised" app/src` finds no statement
  of the old limit, and no comment still names `forUri`. (M2; R3.4)
- [ ] 6. **`TECHNICAL.md`** — *Security model › Site icons*: the citation "(global-addresses-and-unlisted-origins
  M1–M5)" replaced by "(global-addresses-and-unlisted-origins M1–M4; nat64-network-prefix M1)", both sources and the
  new rule, the reported prefix kept for the whole download, the `ipv4only.arpa` lookup after the name and none with
  a proxy, the failure when the prefixes cannot be determined (worded per Q1 and Q2), and the prefixes that stay
  unrecognised (worded per Q3); the `64:ff9b:1::/48` sentences stay. The bullet on browsers and apps, the bullet
  *Network state permission* and the *Specs* row, per design §7. The privacy texts stay unchanged (M16). The spec
  folder `global-addresses-and-unlisted-origins` keeps its text; this spec's M1 and M2 overrule its statements of
  the old limit (M17). (M2; R3.1–R3.3, R3.5–R3.7)
- [ ] 7. **Gate** — `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug`,
  `LOGGING=off ./gradlew --no-daemon assembleDev` and
  `./gradlew --no-daemon assembleInsecure testInsecureUnitTest lintInsecure` pass, including the new unit tests for the
  injected prefix at each RFC 6052 length; no new lint baseline or suppression; CI on the pull request passes. (R4;
  acceptance criterion 7)
- [ ] 8. **Pull request** — its body states that this change has no device check (M6).
