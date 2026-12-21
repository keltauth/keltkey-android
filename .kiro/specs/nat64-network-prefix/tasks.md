# Tasks: the active network's NAT64 prefix in the address rule

Related: [requirements](requirements.md) · [design](design.md)

Every Gradle command runs with `export ANDROID_HOME=/projects/sandbox/.android-sdk ANDROID_USER_HOME=/projects/sandbox/.android
GRADLE_USER_HOME=/projects/sandbox/.gradle; unset APPLICATION_ID` (see [`keltkey-build-env.md`](../../steering/keltkey-build-env.md)).
Agent artifacts go to `.agents/`, never into the spec folder. Earlier specs are not modified, also not
`global-addresses-and-unlisted-origins` (M13). No task starts before the maintainer has approved the spec and
answered design Q1; the tasks that Q1 touches (2, 3 and 6) follow that answer.

- [ ] 1. **Prefix and address rule** — `net/Nat64Prefix.kt` per design §3.1 (T1) and `AddressPolicy.allowed(address,
  prefix)` per §3.2 (M1, M7, M8, T2); `Nat64PrefixTest` (new) and `AddressPolicyTest` per §8: for an injected prefix
  at each RFC 6052 length (/32, /40, /48, /56, /64, /96) the address embedding `10.0.0.1` refused and the one
  embedding `8.8.8.8` allowed (table *Injected prefixes*), among them `2a02:db8:64::a00:1` refused and
  `2a02:db8:64::808:808` allowed with `2a02:db8:64::/96`; the same addresses allowed without a prefix; an address
  outside the prefix unchanged; every existing case unchanged with `prefix = null`; the M7 and M8 cases; with the
  injected prefix `64:ff9b::/64`, `64:ff9b::808:808` refused.
  `CheckingDnsTest` with the injected /96 prefix. (R1.1–R1.5, R1.9; acceptance criteria 1–4)
- [ ] 2. **Network watch** — `net/NetworkWatch.kt` (`NetworkWatch`, `NetworkSnapshot`, `NetworkState`,
  `NetworkUnknownException`) per design §4.2 and `net/ConnectivityNetworkWatch.kt` per §4.3 (M9, M10, M12, T3, T8);
  `ACCESS_NETWORK_STATE` in `app/src/main/AndroidManifest.xml` (M11); the wiring in `AppContainer.kt`;
  `onAvailable` records the prefix of `getLinkProperties(network)`; each callback catches `RuntimeException` and
  records the state as unknown (§4.3); `NetworkStateTest` (new) per §8. Nothing of the
  network state is stored or logged. (R1.6–R1.8, R2.1, R2.6, R2.7, R3; acceptance criterion 5)
- [ ] 3. **Downloads in `HttpClients`** — `startDownload()`, `Download`, `NetworkChangedException` and the per-prefix
  direct clients, per design §5.1 and §5.2
  (M3, M4, M12, T4, T5); `forUri` replaced by `Download.clientFor` and `Download.newCall`; `HttpClientsTest` per §8,
  its proxy cases against `clientFor`. (R1.6, R2.1, R2.4–R2.6; acceptance criterion 6)
- [ ] 4. **Icons, pictures and app lists** — `HttpsGetter.open()`, `HttpsSession`, `NETWORK_CHANGED`,
  `NETWORK_UNKNOWN`, `OkHttpHttpsGetter` and `FaviconFetcher` per design §5.3; `downloadAssetLinks` per §5.4, the
  result chosen by `download.networkChanged` (T6, T7); `FaviconFetcherTest`, `OkHttpHttpsGetterTest` and
  `AssetLinksDownloadTest` per §8. (R2.2, R2.3, R2.6; acceptance criterion 7)
- [ ] 5. **Code comments** — the KDoc of `AddressPolicy` (the reported prefix and the RFC 6052 positions; the sentence
  that an operator's NAT64 prefix is not recognised removed), `CheckingDns`, `HttpClients`, `OkHttpHttpsGetter`,
  `downloadAssetLinks` and `DigitalAssetLinks` per design §7; `grep -rn "not recognised" app/src` finds no statement
  of the old limit. (M2; R4.4)
- [ ] 6. **`TECHNICAL.md`** — *Security model › Site icons* (the new rule, the abort, the failure while the state is
  unknown, the prefixes that stay unrecognised per M10; the `64:ff9b:1::/48` sentences stay), the bullet on browsers
  and apps (the aborted or unstarted app-list download), the bullet *Network state permission* (M11), and the *Specs*
  row, per design §7; the sentence on a prefix that Android reports only after connecting per the answer to Q1. (M2;
  R2.7, R4.1–R4.3, R4.5)
- [ ] 7. **Gate** — `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug`,
  `LOGGING=off ./gradlew --no-daemon assembleDev` and
  `./gradlew --no-daemon assembleInsecure testInsecureUnitTest lintInsecure` pass, including the new unit tests for the
  injected prefix at each RFC 6052 length; no new lint baseline or suppression; CI on the pull request passes. (R5;
  acceptance criterion 8)
- [ ] 8. **Pull request** — its body states that this change has no device check (M6).
