# Tasks: check an app against the site's app list when it uses a passkey

Related: [requirements](requirements.md) · [design](design.md) · [device test](device-test.md)

Every Gradle command runs with the environment of [`keltkey-build-env.md`](../../steering/keltkey-build-env.md).
Agent artifacts go to `.agents/`, never into the spec folder. Earlier specs are not modified. Translations of the
new and changed strings run on model `claude-opus-5.5` and cover every catalog folder in the same change.

- [x] 1. **Cache** — `verification/AppListCache.kt` with `AppListStorage` and `SharedPreferencesAppListStorage` over
  `app_lists` per design §3.1 (T1); `AppListCacheTest`. (R2)
- [x] 2. **App check and its source** — `verification/AppCheck.kt` (`AppListSource`, `AppCheck`, `AppCheckOutcome`,
  `appNotLinked`) per §3.2; `DigitalAssetLinks` implements `AppListSource` with `appEntries` and the companion
  `entriesOf`, `verify`/`fetch`/`unavailable`/`matches` removed, per §3.3 (T2); the `onCall` parameter of
  `downloadAssetLinks` and the cancellation of the call (T3); `AppCheckTest`, `DigitalAssetLinksEntriesTest`, the
  cancellation case in `AssetLinksDownloadTest`. (R2, R3.3, R3.7)
- [x] 3. **CallerVerifier** — drop the download, the consent and `AppCheckPermissions`; `singleSignerSha256`;
  `VerifiedClient.certSha256`; `CallerVerifier(allowlist, publicSuffixes)` per §6 (T4). Delete
  `AppCheckPermissions.kt`, `AppCheckStore.kt`, `AppCheckConsent` and `AppCheckPermissionsTest` (T12). (R2.3, R3)
- [x] 4. **Pruned operation and the create helpers** — `Reason.OperationExpired`, `expiredInChain` in
  `StrongBoxStates.kt`, `HardwareKeyStore.isOperationExpired`, the detection in `completeAssertion` /
  `completeRegistration` before the StrongBox branch with `keepKey`, the `ok`/`keepKey` `finally` of
  `completeRegistration` outside its `withContext`, `reopenRegistration`, `checkExclusion` and
  `prepareRegistration(…, checkExclusion)`; remove `Reason.AppCheckDeclined`; `ProviderErrors` per §5.2 (T6, T12);
  the `expiredInChain` cases in `StrongBoxStatesTest`; `ProviderErrorsTest`. (R3.2, R3.5)
- [x] 5. **Selection flows** — the sign-in and create loops of §5.1 (post-prompt order, `AppCheck.refresh`, the
  exclusion check after `Linked`, the prune re-prompt and the StrongBox round each at most once, `abortRegistration`
  on every other outcome before `completeRegistration` starts, and no abort once it has started (`completing`)),
  `cancelRequest()`, the native titles, and `ProviderStatus.Downloading(site, onCancel)`
  with its rendering, in `GetPasskeyActivity` / `CreatePasskeyActivity` / `ProviderStatusScreen` per §5.1–§5.3
  (T5, T6); remove
  `ProviderStatus.AskAppCheck` and `provider/AppCheckPrompt.kt`, moving `appLabel` to `provider/AppLabel.kt` (T12).
  (R3)
- [x] 6. **Query phase** — `provider/QueryListing.kt` and `QueryListingTest`; in `KeltKeyCredentialProviderService`
  the classification, the answer before any row read for an unnamed caller, the hand-off to the notifier after
  `onResult`, and the M9 invariant at the entry builder, per §4 (M1, M2, M9, T7). (R1)
- [x] 7. **Pending lists and the notification** — `verification/AppCheckNotifications.kt` (pure: `PendingApp`,
  `Recorded`, `NotificationStateStorage`, `AppCheckNotifications` with its lock, `record`, `pending`,
  `pendingByToken`, `resolve`, the caps of 64 sites and 256 apps and the per-list token, `PostQueue`,
  `notificationsOn`) and `verification/NotificationStateStorage.kt` (the SharedPreferences layout) per §7.2 (T9);
  `provider/AppCheckNotifier.kt` with the channel (created in `KeltKeyApplication.onCreate`, never changed
  afterwards), `afterUnnamedQuery` (returning first while notifications are off), the poster with its 250 ms spacing,
  and the per-app notification (plural text, warning icon at N > 1, `setSilent(!alert)` with an alert at every app request, no auto-cancel,
  `VISIBILITY_PRIVATE`, the token intent) per §7.1 (T8); `POST_NOTIFICATIONS` in the manifest;
  `AppCheckNotificationsTest` including the parallel case. (R1.4, R4.1–R4.9)
- [x] 8. **Check dialog** — `ui/appcheck/AppCheckDialogModel.kt` (pure: `warningFor`, the states, `leaving`),
  `AppCheckViewModel.kt` (the snapshot, *Download* with at most 4 downloads at a time, *Reject*, `resolve` and the
  silent update afterwards), `AppCheckDialog.kt` (the list, the hint, the severe warning, the per-site results), and
  the `ACTION_APP_CHECK` branch in `MainActivity.handleIncoming` with the token lookup and the one-dialog rule per §7.3
  (M12, T10); `AppCheckDialogModelTest`. (R4.10–R4.15)
- [x] 9. **Notifications step and Settings** — `AppScreen.NOTIFICATIONS`, `notificationsStepPending`, `afterGates`,
  the new `isGate` / `startScreen` / `shownScreen` / `showSettingsBadge`, `notificationsAction`,
  `NotificationsStepScreen`, the permission request, `AppSettings.notificationsPrompted` and
  `notificationsRequested`, the gate effect in `MainActivity`; the *Passkey provider* layout of §8 with
  `NotificationStatusRow`, *Turn on notifications*, *Open notification settings* and the settings intents, the badge
  and its TalkBack label, and the removal of the *App checks* section, per §7.4 and §8 (T11, M7, M8);
  `InfoRulesTest`. (R5, R6)
- [x] 10. **Wiring** — `AppContainer`: `appListCache`, `appCheck`, `appCheckNotifications`, `appCheckNotifier` (on the
  application scope); `CallerVerifier(allowlist, publicSuffixes)`; drop `appCheckPermissions` (§2). (R1–R5)
- [x] 11. **Strings and the privacy policy** — the §9.1 group in `values/` and every folder, the removed keys, the
  three changed status lines (§9.1 *Changed keys*), the three changed policy texts with the German binding version per §9.2, the catalog section, contexts and count, and
  the ownership sentences in `TRANSLATION_KEYS.md` per §9.3 (M10); translate on `claude-opus-5.5`;
  `PrivacyPolicyTest`, `TranslationCatalogTest`. (R7, R8.3; acceptance criteria 1, 4, 5)
- [x] 12. **Documentation** — the `AndroidManifest.xml` comments, `TECHNICAL.md` (*Security model*, *Behaviour
  reference* with *Start and gates*, the badge and Settings bullets, and the *Start and gates* screen graph),
  `README.md` (including the *Setting up* steps 4 and 5 with the notifications question and the badge sentence), and the notes on the outdated
  earlier checks in `TESTS.md` (including 176, 177 and 190), and the *Building* paragraph on the test apps, per §10.
  The *Specs* row is already in `TECHNICAL.md`. (R6, R8.1, R8.2)
- [x] 13. **Gate** — `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug`, with no new lint baseline
  or suppression; confirm the dev APK declares `POST_NOTIFICATIONS` and writes no `app_checks` file. (R8.4; acceptance
  criteria 2, 3)
- [x] 14. **Test apps** — `tools/test-apps/README.md`, the probe test app `tools/test-apps/probe/` and the slot
  occupier app `tools/test-apps/slot-occupier/`, each a standalone Gradle build outside the root
  `settings.gradle.kts`, with the behaviour and build setup of design §15.1–§15.3; build each once on demand to confirm
  it builds. (R8.5, M13)
- [ ] 15. **Phone checks** — checks 318–335 per `device-test.md` (checks 319, 320, 321 (b), (c), 322, 324 (c), 334 and
  335 need the probe test app and 325 the slot occupier app of task 14; 331 needs phones with Android 14 and Android 16
  and stays open until they are available, design §14); record the results in `device-test.md` and `TESTS.md`.
  (acceptance criterion 6)
