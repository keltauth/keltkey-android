# Tasks: refuse an rpId that is a public suffix

Related: [requirements](requirements.md) · [design](design.md) · [device test](device-test.md)

Every Gradle command runs with the environment of [`keltkey-build-env.md`](../../steering/keltkey-build-env.md).
Agent artifacts go to `.agents/`, never into the spec folder. Earlier specs are not modified.

- [x] 1. **Pinned copy** — `app/src/main/res/raw/public_suffix_list.dat` per design §4.1; record its date, size and
  SHA-256 (M1, T1). (R1.1, R1.2)
- [x] 2. **Matcher** — `verification/PublicSuffixList.kt` per design §4.2, `BundledPublicSuffixes.kt` and
  `PublicSuffixListTest`; the list as a test input in `app/build.gradle.kts` (M2, T2, T3, T9). (R2)
- [x] 3. **The rule** — `isRpIdAllowed`, `checkBrowserOrigin` and `checkNativeRpId` in `verification/CallerVerifier.kt`
  per design §3 and §4.3; `AppContainer.publicSuffixes`; `CallerVerifierTest` (M3, M4, T3–T6). (R3, R4)
- [x] 4. **Query phase** — `KeltKeyCredentialProviderService.kt` per design §4.3 (M5, T7). (R5)
- [x] 5. **License** — the two files under `app/aboutlibraries/`, `GENERIC_LICENSE_IDS` in `Licenses.kt`, and
  `LicenseDataTest`, `LicensesTest` and `LicenseFilesTest` per design §5 and §7 (M6, T8). (R6; acceptance criterion
  3)
- [x] 6. **Documentation** — `TECHNICAL.md` per design §6 (T10). (R1.3, R7.1; acceptance criterion 4)
- [x] 7. **Gate** — the gate of design §7. (R7.2; acceptance criteria 1, 2)
- [ ] 8. **Phone checks** — checks 312–316 on the maintainer's phone and check 317 on a computer; record the results
  in `device-test.md` and `TESTS.md`. (acceptance criterion 5)
