# Tasks: the network's NAT64 prefix in the address rule

Related: [requirements](requirements.md) · [design](design.md)

Every Gradle command runs with `export ANDROID_HOME=/projects/sandbox/.android-sdk ANDROID_USER_HOME=/projects/sandbox/.android
GRADLE_USER_HOME=/projects/sandbox/.gradle; unset APPLICATION_ID` (see [`keltkey-build-env.md`](../../steering/keltkey-build-env.md)).
Agent artifacts go to `.agents/`, never into the spec folder. Earlier specs are not modified, also not
`global-addresses-and-unlisted-origins` (M12). No task starts before the maintainer has approved the spec and
answered design Q1–Q3.

- [ ] 1. **Prefix and address rule** — `net/Nat64Prefix.kt` per design §3.1 (T1) and `AddressPolicy.allowed(address,
  prefixes)` per §3.2 (M1, M7, M8, T2); `Nat64PrefixTest` (new) and `AddressPolicyTest` per §8: for an injected prefix
  at each RFC 6052 length (/32, /40, /48, /56, /64, /96) the address embedding `10.0.0.1` refused and the one
  embedding `8.8.8.8` allowed (table *Injected prefixes*), among them `2a02:db8:64::a00:1` refused and
  `2a02:db8:64::808:808` allowed with `2a02:db8:64::/96`; the same addresses allowed without a prefix; an address
  outside the prefixes unchanged; two prefixes at once; every existing case unchanged with no prefix; with the
  injected prefix `64:ff9b::/64`, `64:ff9b::808:808` refused; where the implementation follows M7 and M8, the M7 and
  M8 cases. `CheckingDnsTest` with the injected /96 prefix. (R1.1–R1.5, R1.10; acceptance criteria 1–3)
- [ ] 2. **Discovery** — `net/Nat64Discovery.kt` (`nat64PrefixesIn`, `discoverNat64Prefixes`,
  `Nat64DiscoveryException`) per design §4 (M9, M10, M11, T3), with the handling of `UnknownHostException` that the
  answer to Q1 decides; `Nat64DiscoveryTest` (new) per §8, with the table *Discovery answers* for each RFC 6052
  length. Nothing of the answer is connected to, stored or logged. (R1.2, R1.7–R1.9, R2.3; acceptance criterion 4)
- [ ] 3. **Downloads in `HttpClients`** — the `discover` parameter, `startDownload()`, `Download` and the per-set
  direct clients per design §5.1 and §5.2 (M3, M4, M11, M13, T4, T5), or what the answer to Q2 decides; `forUri`
  replaced by `Download.clientFor`; `TlsTestServer.clients` takes a `discover`; `HttpClientsTest` per §8, its proxy
  and settings cases against `clientFor`. (R1.6, R2.1–R2.3; acceptance criterion 5)
- [ ] 4. **Icons, pictures and app lists** — `HttpsGetter.open()`, `HttpsSession`, `NAT64_UNKNOWN`,
  `OkHttpHttpsGetter` and `FaviconFetcher` per design §5.3; `downloadAssetLinks` per §5.4 (T6, T7);
  `FaviconFetcherTest`, `OkHttpHttpsGetterTest` and `AssetLinksDownloadTest` per §8. (R1.6, R1.10, R2.3; acceptance
  criterion 6)
- [ ] 5. **Code comments** — the KDoc of `AddressPolicy` (the found prefixes and the RFC 6052 positions; the sentence
  that an operator's NAT64 prefix is not recognised removed), `CheckingDns`, `HttpClients`, `OkHttpHttpsGetter`,
  `downloadAssetLinks` and `DigitalAssetLinks` per design §7; `grep -rn "not recognised" app/src` finds no statement
  of the old limit, and no comment still names `forUri`. (M2; R3.3)
- [ ] 6. **`TECHNICAL.md`** — *Security model › Site icons*: the citation "(global-addresses-and-unlisted-origins
  M1–M5)" replaced by "(global-addresses-and-unlisted-origins M1–M4; nat64-network-prefix M1)", the discovery and the
  new rule, the prefixes kept for the whole download, the failure of a download whose discovery fails (worded per
  Q1 and Q2), and the prefixes that stay unrecognised; the `64:ff9b:1::/48` sentences stay. The bullet on browsers
  and apps (the app-list download that cannot start), and the *Specs* row, per design §7. The privacy texts only if
  the answer to Q3 is (b), then in every language. The spec folder `global-addresses-and-unlisted-origins` keeps its
  text; this spec's M1 and M2 overrule its statements of the old limit (M12). (M2; R3.1, R3.2, R3.4–R3.6)
- [ ] 7. **Gate** — `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug`,
  `LOGGING=off ./gradlew --no-daemon assembleDev` and
  `./gradlew --no-daemon assembleInsecure testInsecureUnitTest lintInsecure` pass, including the new unit tests for the
  injected prefix at each RFC 6052 length; no new lint baseline or suppression; CI on the pull request passes. (R4;
  acceptance criterion 7)
- [ ] 8. **Pull request** — its body states that this change has no device check (M6).
