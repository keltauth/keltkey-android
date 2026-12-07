# Tasks: globally reachable addresses only; no passkeys for browsers not on the list

Related: [requirements](requirements.md) · [design](design.md) · [device test](device-test.md)

Every Gradle command runs with the environment of [`keltkey-build-env.md`](../../steering/keltkey-build-env.md).
Agent artifacts go to `.agents/`, never into the spec folder. Earlier specs are not modified. No task starts before
the maintainer has approved the spec.

- [ ] 1. **Address blocks** — `net/AddressPolicy.kt` per design §3.2–§3.5 (M1–M4, T1–T4), the KDoc of
  `net/CheckingDns.kt`; `AddressPolicyTest` and `CheckingDnsTest` per §7. (R1; acceptance criteria 1–5)
- [ ] 2. **Query phase** — `OriginCheck`, `originCheck`, the fourth `Listing` and the new `queryListing` in
  `provider/QueryListing.kt` per design §4.2 and §4.3; `entriesFor`, the call after the answer and the KDoc of
  `KeltKeyCredentialProviderService` per §4.3, with the log lines of T9; the create query stays unchanged (T10);
  `QueryListingTest` per §7 (M7, M10, T5–T7, T9). (R2, R4.3, R4.4; non-functional 1; acceptance criterion 6)
- [ ] 3. **The untrusted-browser notification** — `PostQueue.requestBrowser` and `takeBrowser`, and in
  `AppCheckNotifier` `afterUntrustedBrowserQuery`, the poster's order and `postBrowser`, per design §4.4 (M8, T8);
  `AppCheckNotificationsTest` per §7. No string is added or changed. (R3; acceptance criterion 7)
- [ ] 4. **Catalog contexts** — on model `claude-opus-5.5`: the contexts of `error_untrusted_browser` and
  `app_check_notification_channel` in `i18n/TRANSLATION_KEYS.md` per design §4.6, and the check that every catalog
  folder's translation of both keys fits; a translation that does not fit is put to the maintainer before it is
  changed (T14). (R5; acceptance criterion 8)
- [ ] 5. **Probe test app** — design §8.2: manifest, *Origin* field, the origin through `Probe.ask` and
  `DelayedProbeService` (`EXTRA_ORIGIN`), *Sign in with the sheet*, the create request without
  `excludeCredentials`, and `tools/test-apps/README.md`; build it with `./gradlew -p tools/test-apps/probe
  assembleDebug` (M12, T11). (R6.1, R6.2, R7.5, R8.2)
- [ ] 6. **Documentation** — `TECHNICAL.md` (*Security model*, *Site icons*, *Behaviour reference › Passkeys in
  apps* with the new bullet and the channel bullet, *Specs*), `README.md` and `TESTS.md` per design §6; checks
  400–403 in `TESTS.md` as not run, the summary updated, the note on 319 (M3, M5, M8, M13, T12). (R6.3, R7;
  acceptance criterion 10)
- [ ] 7. **Gate** — `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug` and
  `LOGGING=off ./gradlew --no-daemon assembleDev`; CI on the pull request. (R8; acceptance criterion 9)
- [ ] 8. **Pull request** — its body lists checks 400–403, and 319 to run right before 401, as the device checks
  the maintainer still has to run on a phone. (acceptance criterion 11)
- [ ] 9. **Phone checks** — checks 400–403 on the maintainer's phone, with merged check 319 right before 401; record
  the results of 400–403 in this spec's `device-test.md` and `TESTS.md`, and 319's in app-check-on-use's
  `device-test.md` (box, *Result* line and tally only) and `TESTS.md`.
