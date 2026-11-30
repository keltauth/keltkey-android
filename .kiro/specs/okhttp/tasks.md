# Tasks: downloads through OkHttp, no private-network hosts

Related: [requirements](requirements.md) · [design](design.md) · [device test](device-test.md)

Every Gradle command runs with the environment of [`keltkey-build-env.md`](../../steering/keltkey-build-env.md).
Agent artifacts go to `.agents/`, never into the spec folder. Earlier specs are not modified.

- [x] 1. **Address list** — `net/AddressPolicy.kt` per design §3.1 and §4.1, and `AddressPolicyTest` (M1, T1). (R1.1)
- [x] 2. **Port 443** — `UrlPolicy.allowed` per design §3.2; `UrlPolicyTest`, `FaviconFetcherTest` and
  `OtpAuthUriTest` per §7 (M2). (R2)
- [x] 3. **Dependency and the Public Suffix List** — `gradle/libs.versions.toml` and `app/build.gradle.kts` per design
  §5.1 and §5.2, `OkHttpUsageTest`; check that the license list names `okhttp` and `okio` (M9, T8, T9).
  (R5, R6; acceptance criterion 4)
- [x] 4. **Checking lookup and clients** — `net/CheckingDns.kt` and `net/HttpClients.kt` per design §3.3, §4.2 and
  §4.3; `CheckingDnsTest`, `HttpClientsTest` and the test server `TlsTestServer` (M4–M7, M10, T2–T4, T10).
  (R1.1, R1.2, R3, R4.1, R4.5)
- [x] 5. **Icon and picture downloads** — `favicon/OkHttpHttpsGetter.kt` per design §4.4 replaces
  `UrlConnectionHttpsGetter.kt`, which is removed; `PRIVATE_ADDRESS` in `HttpsGetter.kt`; `AppContainer.kt` per §2;
  `OkHttpHttpsGetterTest` (M5, T5, T6). (R1.3, R4.3)
- [x] 6. **App-list download** — `verification/AssetLinksDownload.kt` and `DigitalAssetLinks.kt` per design §4.5;
  `AssetLinksDownloadTest` (M5, T6, T7). (R1.3, R4.4)
- [x] 7. **Resends** — the KDoc of `HttpClients` per design §4.3, and the resend tests of `OkHttpHttpsGetterTest`,
  `AssetLinksDownloadTest` and `HttpClientsTest` per §7 (M8). (R4.2)
- [x] 8. **Documentation** — `TECHNICAL.md` per design §6 (T11). (R7.1)
- [x] 9. **Gate** — the gate of design §7, and `LOGGING=off ./gradlew --no-daemon assembleDev` with
  `checkDevNoLogging` and `checkDevAssets`. (R7.2; acceptance criteria 1–4)
- [x] 10. **Phone checks** — checks 305–311 on the maintainer's phone; record the results in `device-test.md` and
  `TESTS.md`. (acceptance criterion 5)
