# Tasks: the active network's NAT64 prefix in the address rule

Related: [requirements](requirements.md) · [design](design.md)

Every Gradle command runs with `export ANDROID_HOME=/projects/sandbox/.android-sdk ANDROID_USER_HOME=/projects/sandbox/.android
GRADLE_USER_HOME=/projects/sandbox/.gradle; unset APPLICATION_ID` (see [`keltkey-build-env.md`](../../steering/keltkey-build-env.md)).
Agent artifacts go to `.agents/`, never into the spec folder. No task starts before the maintainer has approved the
spec and answered the open questions of design §0 (Q1–Q8); a task that depends on an answer names it.

- [ ] 1. **Prefix and address rule** — `net/Nat64Prefix.kt` per design §3.1 (T1) and `AddressPolicy.allowed(address,
  prefix)` per §3.2 (M1, T2, Q1, Q2); `Nat64PrefixTest` (new) and `AddressPolicyTest` per §8: for an injected prefix
  at each RFC 6052 length (/32, /40, /48, /56, /64, /96) the address embedding `10.0.0.1` refused and the one
  embedding `8.8.8.8` allowed (table *Injected prefixes*), among them `2a02:db8:64::a00:1` refused and
  `2a02:db8:64::808:808` allowed with `2a02:db8:64::/96`; the same addresses allowed without a prefix; an address
  outside the prefix unchanged; every existing case unchanged with `prefix = null`; the Q1 and Q2 cases as answered.
  `CheckingDnsTest` with the injected /96 prefix. (R1.1–R1.5, R1.8; acceptance criteria 1–4)
- [ ] 2. **Network watch** — `net/NetworkWatch.kt` (`NetworkWatch`, `NetworkSnapshot`, `NetworkState`) per design §4.2
  and `net/ConnectivityNetworkWatch.kt` per §4.3 (T3, T8, Q3, Q6); `ACCESS_NETWORK_STATE` in
  `app/src/main/AndroidManifest.xml` (Q5); the wiring in `AppContainer.kt`; `NetworkStateTest` (new) per §8.
  (R1.6, R1.7, R2.1, R2.7; acceptance criterion 5)
- [ ] 3. **Downloads in `HttpClients`** — `startDownload()`, `Download`, `NetworkChangedException`,
  `NetworkUnknownException`, the per-prefix direct clients and the eviction on a change, per design §5.1 and §5.2
  (M3, M4, T4, T5); `forUri` replaced by `Download.newCall`; `HttpClientsTest` per §8. (R1.6, R2.1, R2.4–R2.6;
  acceptance criterion 6)
- [ ] 4. **Icons, pictures and app lists** — `HttpsGetter.open()`, `HttpsSession`, `NETWORK_CHANGED`,
  `NETWORK_UNKNOWN`, `OkHttpHttpsGetter` and `FaviconFetcher` per design §5.3; `downloadAssetLinks` per §5.4 (T6, T7);
  `FaviconFetcherTest`, `OkHttpHttpsGetterTest` and `AssetLinksDownloadTest` per §8. (R2.2, R2.3; acceptance
  criterion 7)
- [ ] 5. **Code comments** — the KDoc of `AddressPolicy` (the reported prefix and the RFC 6052 positions; the sentence
  that an operator's NAT64 prefix is not recognised removed), `CheckingDns`, `HttpClients`, `OkHttpHttpsGetter`,
  `downloadAssetLinks` and `DigitalAssetLinks` per design §7; `grep -rn "not recognised" app/src` finds no statement
  of the old limit. (M2; R3.3)
- [ ] 6. **`TECHNICAL.md`** — *Security model › Site icons* (the new rule, the abort, the operator's remaining
  responsibility per Q4, the `64:ff9b:1::/48` sentences per Q1), the bullet on browsers and apps (the aborted app-list
  download), the permission per Q5, and the *Specs* row, per design §7. (M2; R3.1, R3.2, R3.4, R3.6)
- [ ] 7. **Spec `global-addresses-and-unlisted-origins`** — where it states the old limit (M5, §3.7, Requirement 7.2,
  *Out of scope*), per the answer to Q7: unchanged (overruled by M1 and M2 of this spec), edited, or one pointer line.
  (R3.5)
- [ ] 8. **Gate** — `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug`,
  `LOGGING=off ./gradlew --no-daemon assembleDev` and
  `./gradlew --no-daemon assembleInsecure testInsecureUnitTest lintInsecure` pass, including the new unit tests for the
  injected prefix at each RFC 6052 length; no new lint baseline or suppression; CI on the pull request passes. (R4;
  acceptance criterion 8)
- [ ] 9. **Pull request** — its body states that this change has no device check (M6).
