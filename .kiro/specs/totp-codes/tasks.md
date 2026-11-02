# Implementation Plan: KeltKey TOTP codes in secure hardware

Related: [requirements](requirements.md) ("R*n*") · [design](design.md) · [device test](device-test.md). "§N" is a section of design.md. Follow it literally: it prints the entity, the DAO, the secret, the Keystore calls, the parsers' rules, the pure rules, the screens, the strings, the test list and the documentation.

**Authority.** [Design §0](design.md#0-decision-log-authority) holds the settled maintainer decisions **M1–M50** and the technical decisions **T1–T35**. It is the authority. Do not reopen a settled decision during implementation. Earlier specs are cited qualified (`G1f-M21`, `G1g-T6`). A bare id in a source comment that this feature did not write (for example `M28`, `T23` in `MainActivity`'s trash code) belongs to the spec that wrote it; leave it alone. "T*n*" always means a **design** decision, never a task.

**Gaps the design leaves, resolved here.** None of them changes a decision.

- **G1, `CodesScreen`.** §7.1 names the enum but no file. Declare `enum class CodesScreen { LIST, DETAIL, CAMERA, TEXT, CHECK, RESULT }` (`RESULT` from task 23) in `ui/codes/CameraRules.kt`, next to `plusTarget` and `useCameraTarget`, which return it. `CodesRoute` keeps the selected id for `DETAIL` in its own `rememberSaveable`.
- **G2, `TotpAlgorithm` without `android.*`.** The digest values are the literals `"SHA-1"`, `"SHA-256"`, `"SHA-512"`, the values of `KeyProperties.DIGEST_SHA1/256/512`, with a comment saying so. The file then imports only `net.keltsch.keltkey.R` and `androidx.annotation.StringRes`, and `TotpAlgorithmTest` runs on the JVM.
- **G3, log lines.** The design fixes `TOTP: StrongBox import failed for <ALG>` and the `Trash: code …` prefix. The other INFO lines are exactly these, with `<a11>` the first 11 characters of an alias (`kt_` and 8 characters of the id) and `<id8>` the first 8 characters of an id: `TOTP: imported <a11> into <LEVEL>` (after each successful import, `LEVEL` the `SecurityLevel` name), `TOTP: saved <id8> (<CHANNEL>, <LEVEL>)` for a checked entry and `TOTP: saved <id8> (<CHANNEL>, IMPORTED, <LEVEL>)` for an imported one (`CHANNEL` the `TotpChannel` name), `TOTP: discarded <id8>`, `TOTP: cleanup removed <n> aliases`, `TOTP: export part <i>/<n>: <saved> saved, <hotp> HOTP, <invalid> invalid`, `Clipboard: cleared`, `Clipboard: not ours; left alone`, and the `Receive:` lines of design §7.7 and §13. Never a secret, a code, an issuer, a username, a marker, a URI or a link.
- **G4, the "+" before the camera exists.** Task 13 adds the text and check screens before task 14 adds the camera. Until task 14, "+" opens the text screen and the text screen has no *Use camera instead* button. Task 14 routes "+" through `plusTarget` and adds the button.
- **G5, a row tap before task 11.** Until task 11 a tap on a code row does nothing; long press and "…" already open management (task 10).
- **G6, the translation device checks.** Check 152 lists, per catalog folder, the folder's actual `nav_codes` and `codes_search_hint` texts, check 164 its `use_picture_instead` and `origin_camera` texts. Tasks 18 and 28 fill those tables from the committed `strings.xml` files, in `device-test.md` only; the README lines stay one sentence each.
- **G7, the order of the picture, share and link work.** Tasks 20–28 change code that tasks 2–18 built: the origin column becomes `channel` and `imported` (task 20), the icons replace the origin text tag and the `🪪` (task 21), then the pictures, shares and links follow (tasks 22–25). Until task 23, the camera and text screens have no *Use a picture instead* button.

**Conventions**

- Repository `/projects/sandbox/keltkey`. Tasks 1–18 ran on branch `spec/totp-codes`; tasks 19–28 run on branch `feat/totp-image-link-sources`, already checked out and created from it. No worktree. Do not switch branches, do not merge, never force-push; pushing is done once, at the end of the run, not by a task. Use absolute paths or `git -C /projects/sandbox/keltkey`. Stage files by name. Never commit `local.properties`, the SDK, `build/` or anything under `.agents/`.
- **Gate.** Run it after every task, from the repository root. The environment comes from [`keltkey-build-env.md`](../../steering/keltkey-build-env.md). If `/projects/sandbox/.android-sdk` is missing, install it per that file and write `local.properties`; do not report the build as unverifiable.

  ```sh
  export ANDROID_HOME=/projects/sandbox/.android-sdk ANDROID_USER_HOME=/projects/sandbox/.android GRADLE_USER_HOME=/projects/sandbox/.gradle
  ./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug
  ```

  A single test class runs with `./gradlew --no-daemon testDebugUnitTest --tests 'net.keltsch.keltkey.totp.Base32Test'`. The lint report is `app/build/reports/lint-results-debug.*`.
- **Lint and warnings.** No lint error. No new lint warning beyond the baseline of task 1, except a `VectorPath` warning on a downloaded icon, recorded in the commit body. From task 19 on the gate allows **no more than 20 lint warnings** in total (the count at `d23a4be`); if a new icon or manifest entry would exceed it, call send_message with severity "warning" and wait; never suppress a warning, except the `PluralsCandidate` ignore that design §12 prescribes for `received_batch_progress`, and never edit an icon's path. No `UnusedResources`: a string or drawable is added in the task that first references it. `compileDebugKotlin` stays free of Kotlin warnings; remove every import a change leaves unused.
- **Strings (`keltkey-i18n.md`).** Every key a task adds or changes goes, in that same task, into `values/strings.xml` (new keys in the section `<!-- TOTP codes (totp-codes §12) -->`, changed keys where they are), into `i18n/TRANSLATION_KEYS.md` (a row with a context that names TOTP codes; the code twins in the subsection *TOTP codes*), and into **every** catalog folder of `i18n/LANGUAGES.md` (34 folders), translated after reading the context, with the folder's register, verb form and quotation marks. Each task updates the catalog's "Currently … keys" line to the true counts; after task 15 it reads "231 translatable keys (222 `<string>`, 9 `<plurals>`) and 10 non-translatable keys", after task 25 "250 translatable keys (238 `<string>`, 12 `<plurals>`) and 8 non-translatable keys". `TranslationCatalogTest` must pass after every task.
- **Paths.** Main code under `app/src/main/java/net/keltsch/keltkey/`, tests under `app/src/test/java/net/keltsch/keltkey/`. Tests are JUnit 4 in the style of `ui/credentials/PillExplanationTest.kt` and `CredentialListOrderTest.kt`: one behaviour per test, descriptive names, entities built directly. A class under test must not import `android.*`.
- **Dependencies (T2).** Only CameraX 1.6.2 and ZXing core 3.5.4, added in task 14. No other library, no Robolectric, no UI-test infrastructure, no `material-icons-extended`.
- **Not changed (§3).** These keep an empty diff: `keystore/HardwareKeyStore.kt`, `keystore/KeyGenerationAttempts.kt`, `keystore/SecurityLevel.kt`, everything under `provider/` except `BiometricAuth.kt`, `data/CredentialEntity.kt`, `CredentialDao.kt`, `CredentialRepository.kt`, `data/Trash.kt`, `data/WelcomeAcceptance.kt`, `data/AppSettings.kt`, `authenticator/Authenticator.kt`, `ui/credentials/CredentialListViewModel.kt`, `PasskeyActions.kt`, `CredentialListOrder.kt`, `CredentialListSections.kt`, `res/xml/*`, `versionCode`, and every earlier spec folder under `.kiro/specs/`.
- **Icons.** Download each Material Symbols XML from `https://fonts.gstatic.com/s/i/short-term/release/materialsymbolsoutlined/<name>/default/24px.xml` into `res/drawable/ic_<name>.xml` (`curl -fsSL -o …`), keep it verbatim except: remove `android:tint="?attr/colorControlNormal"` and put `<!-- Material Symbols Outlined "<name>" by Google (https://fonts.google.com/icons), Apache License 2.0. -->` as the first line. Not auto-mirrored. If a download fails, call send_message with severity "warning" and wait; never hand-draw a substitute.
- **No device is available.** Checks 128–164 are maintainer-run. Never claim one as tested or tick it.
- **Tick** a task here (`- [x]`) when it is done and commit the tick with the task. Commit messages follow the history (`feat: …`, `docs: …`, `test: …`), one commit per task.

## Tasks

### Foundations: pure rules, data and keys (no UI)

- [x] 1. **Green baseline and commit the spec** (no production change)
  - Install the SDK if missing (`keltkey-build-env.md`). Run the gate on the unchanged code and record in `/projects/sandbox/keltkey/.agents/tasks/totp-codes/baseline.md`: test classes, tests, lint errors and warnings (from `app/build/test-results/testDebugUnitTest/*.xml` and `app/build/reports/lint-results-debug.*`).
  - Commit `.kiro/specs/totp-codes/requirements.md`, `design.md`, `tasks.md` and `device-test.md`, and only those.
  - Verify: the gate passes. `git status --porcelain` shows nothing tracked as modified. `git ls-files .kiro/specs/totp-codes` lists exactly the four files.
  - Commit `docs(spec): TOTP codes design, plan and device test`.

- [x] 2. **Pure TOTP core and its tests** (§5.1, §6.1–§6.4, §8.3, T4, T8, T25, M1, M4). Depends on task 1.
  - New `totp/TotpAlgorithm.kt` (`SHA1`, `SHA256`, `SHA512` with `jcaName`, `digest` per G2, `@StringRes labelRes`), `totp/TotpSecret.kt` (the class and `use` exactly as §5.1 prints them), `totp/Base32.kt` (§6.1, index ranges, intermediate buffers zeroed), `totp/TotpCode.kt` (§8.3's six functions), `totp/EntryText.kt` (`clean(text, max)`, `defaultCodeName(issuer, userName)`, `domain(input): DomainCheck` per §6.2 and §10.4; `DomainCheck` = `None`, `Valid(host)`, `Invalid`; reuses `UrlPolicy.allowed(UrlPolicy.root(host))`), `totp/OtpAuthUri.kt` (`TotpSource(secret, issuer, userName, algorithm, digits, periodSeconds, origin)`, `ParsedUri`, every row of §6.2), `totp/MigrationPayload.kt` (§6.3; `MigrationPart(entries, batchSize, batchIndex, batchId)`, `MigrationEntry` with a nullable `secret: TotpSecret?`), `totp/ScannedText.kt` (§6.4). `TotpOrigin` is needed by `TotpSource`: declare it here in `data/TotpEntity.kt` as `enum class TotpOrigin { QR, TYPED, IMPORTED }` only; task 4 adds the entity to that file.
  - `res/values/strings.xml`: `algorithm_sha1`, `algorithm_sha256`, `algorithm_sha512` (`translatable="false"`, "SHA-1", "SHA-256", "SHA-512"). `i18n/TRANSLATION_KEYS.md`: the three rows in *Non-translatable keys* (reason: hash algorithm name, a technical identifier, as `security_level_strongbox`); no catalog folder gets them.
  - Tests, exactly §15's cases: `totp/Base32Test`, `totp/TotpCodeTest`, `totp/OtpAuthUriTest`, `totp/MigrationPayloadTest` (a small protobuf writer in the test builds the payloads), `totp/ScannedTextTest`, `totp/EntryTextTest`, `totp/TotpAlgorithmTest`.
  - Verify: `./gradlew --no-daemon testDebugUnitTest --tests 'net.keltsch.keltkey.totp.*'` passes; the gate passes, `TranslationCatalogTest` included.
  - Commit `feat: pure TOTP parsers, Base32, code computation and name cleaning`.
  - _Requirements: R1.1, R1.2, R2.4, R2.5, R2.9, R3.1, R8.3 (expiry)_

- [x] 3. **Pure flow rules and their tests** (§7.2, §7.5, §7.6, §9, T11, T12, T17, T21, M8, M9, M17, M35). Depends on task 2.
  - New `totp/StrongBoxRules.kt` (§7.5), `totp/ClipRules.kt` (`Pending(marker, clearAt)`, `ClipDecision`, `decide`, §9), `ui/codes/CameraRules.kt` (`CameraPermission`, `cameraPermission`, `plusTarget`, `useCameraTarget`, `launchOnEntry` as §7.2 prints them, and `CodesScreen` per G1), `ui/codes/CheckFlow.kt` (the state and every transition of §7.6's table as pure functions, including `codeShownForKey`, `autoPromptDone`, the stop offer, and `isStale(started, current)`).
  - Tests: `totp/StrongBoxRulesTest`, `totp/ClipRulesTest`, `ui/codes/CameraRulesTest`, `ui/codes/CheckFlowTest`, exactly §15's cases.
  - Verify: the four test classes pass; the gate passes.
  - Commit `feat: pure rules for StrongBox, clipboard clearing, camera permission and the check screen`.
  - _Requirements: R2.8, R4.1–R4.7, R5.1–R5.3, R9.2–R9.4_

- [x] 4. **Data layer and the shared purge** (§4, §10.1, T3, T28, M38). Depends on task 2.
  - `data/TotpEntity.kt`: the entity exactly as §4.1 prints it, next to `TotpOrigin`. New `data/TotpDao.kt` with §4.2's queries. `data/KeltKeyDatabase.kt`: `entities = [CredentialEntity::class, TotpEntity::class]`, `abstract fun totpDao(): TotpDao`, §4.1's KDoc; `version = 1`; no migration, `autoMigrations` or fallback.
  - New `totp/TotpKeyException.kt` (`TotpKeyException(reason)` with `SOFTWARE`, `STRONGBOX_FAILED`, `IMPORT_FAILED`, `KEY_MISSING`, `INTERNAL`, `WELCOME_NOT_ACCEPTED`) and `totp/TotpKeyStore.kt` (§5.2, T5: `import`, `initMac`, `containsAlias`, `delete`, `aliases(prefix)`; the error log in the style of `HardwareKeyStore.code()`).
  - New `data/TotpRepository.kt(db, totpKeyStore)` (§4.2: one-to-one wrappers, `delete` key first then row, `purgeExpired` with `isExpired` from `data/Trash.kt`, `insertImported`, `insertChecked(entity, discardAlias)`, `setIcon`, `setDomain`).
  - `data/TrashPurge.kt`: the constructor gains `totpRepository`; `run()` purges both, each in its own `try` with its WARN line (`Trash: purge failed; the next run retries`, `Trash: code purge failed; the next run retries`) and its INFO line (`Trash: purged …`, `Trash: code purged …`) (T28).
  - `AppContainer.kt`: `totpKeyStore`, `totpRepository`; `trashPurge` gets `totpRepository`.
  - `app/schemas/net.keltsch.keltkey.data.KeltKeyDatabase/1.json`: regenerated by the build, never edited by hand.
  - Verify: the gate passes. `git diff app/schemas` shows the `totp_entries` table with every §4.1 column and the unique `keystore_alias` index, a changed `identityHash`, and still `"version": 1`; `git ls-files app/schemas` lists only `1.json`.
  - Commit `feat: TOTP table, DAO, repository and hardware key store; one purge for both trashes`.
  - _Requirements: R3.5, R3.6, R10.1 (purge)_

- [x] 5. **Importer, cleanup, settings, clipboard, favicon and prompt plumbing** (§5.3, §5.4, §7.5, §9, §10.4, T6, T9, T10, T11, T17, T20, T21, T27, M11, M26). Depends on tasks 3 and 4.
  - New `totp/TotpSettings.kt` (SharedPreferences `totp_settings`: `failures(alg)`, `isStopped(alg)`, `stopped(): List<TotpAlgorithm>` as a `StateFlow`, `recordRetry`, `recordStrongBoxAccepted`, `stop`, `restart`, `cameraAsked`; `commit()`, WARN on failure, in-memory value kept). New `totp/TotpKeyCleanup.kt` (§5.4, `done: CompletableDeferred<Unit>`, `TOTP: cleanup removed <n> aliases`). New `totp/TotpImporter.kt` (§5.3: `importForCheck`, `importExported`, `save`, `discard`, `PendingEntry`, `ImportReport`; the G3 log lines). New `totp/CodeClipboard.kt` (§9: `copy`, `clearSoon`, `tryClear`, `pending: StateFlow<Pending?>`, SharedPreferences `clipboard`, the G3 lines).
  - `favicon/FaviconService.kt` (T20, §10.4): `attempt(host, label, store)`, public `fetchOnce(host, label, store)` and `refresh(host, label, store)`; `fetchAfterRegistration(credentialId, rpId)` and `refresh(credentialId, rpId)` stay as wrappers with unchanged signatures and log labels.
  - `provider/BiometricAuth.kt`: `authenticateMac(activity, crypto, title, subtitle): Mac`, a sibling of `authenticate` on the shared `prompt` (`result.cryptoObject?.mac ?: throw AuthenticatorException(Reason.Internal, "prompt returned no CryptoObject")`); KDoc names both.
  - `AppContainer.kt`: `totpSettings`, `totpKeyCleanup`, `totpImporter` (with `hasStrongBox = packageManager.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE)`), `codeClipboard`; `faviconService` keeps its constructor.
  - Verify: the gate passes with no Kotlin warning. `git diff` of `authenticator/Authenticator.kt` and `ui/credentials/CredentialListViewModel.kt` is empty (their favicon calls are unchanged). `FaviconFetcherTest` still passes.
  - Commit `feat: TOTP importer, startup cleanup, StrongBox settings, code clipboard; favicon writes and Mac prompts for codes`.
  - _Requirements: R3.1–R3.7, R5.1–R5.4, R9.1–R9.4, R11.1, R13.3 (gate)_

- [x] 6. **Pure list rules for codes and their tests** (§8.1, §8.2, T15, T26, M33). Depends on task 4.
  - New `ui/codes/CodeItem.kt` (`class CodeItem(entity: TotpEntity, hasKey: Boolean, icon: ImageBitmap?)` with `state = PasskeyState.of(hasKey, entity.deletedAt)`, a plain class like `CredentialItem`), `ui/codes/CodeListOrder.kt` (`sortCodes`, `sameNameDates`, `filterCodes`, reusing `listCollator` and `searchKey`), `ui/codes/CodeListSections.kt` (`CodeSections`, `codeSections`, `codeRowKey` with `§deleted/<id>` for ghosts and the `§empty` / `§recently-deleted` keys), `ui/codes/OpenRowRules.kt` (`OpenRow`, `TapResult`, `onRowTap` as §8.2 prints them, and `closesOnChange(open, items)` for "the open entry changing its state or vanishing").
  - Tests: `ui/codes/CodeListOrderTest`, `ui/codes/CodeListSectionsTest`, `ui/codes/OpenRowRulesTest`, exactly §15's cases.
  - Verify: the three test classes pass; the gate passes.
  - Commit `feat: pure order, sections and open-row rules for the Codes list`.
  - _Requirements: R7.2, R8.6, R8.7, R10.1, R10.2, R14.4_

### Shared list parts and navigation

- [x] 7. **Shared parts take their texts; code twins and pill entries** (§8.1, §8.4, §10.3, §12, T18, T19, T29). Depends on task 6. The passkey screens must render and read exactly as before.
  - New `ui/credentials/EntryTexts.kt`: `EntryTexts` with the 27 fields of §12, `PASSKEY_TEXTS` (the existing keys), `CODE_TEXTS` (the twins).
  - New `ui/credentials/ListParts.kt`: move `SwipeRow` (the row's swipe wrapper), `RecentlyDeletedHeader` (header text as a parameter), `SwipeBackground`, `ListSearchField` (placeholder, clear text and `onFocused` as parameters), `lookLabel(look, texts)`, `GHOST_ALPHA` and `InfoAction(stopped, onOpenInfo, onTryStrongBox)` (T23) out of `CredentialListScreen.kt`, which uses them with `PASSKEY_TEXTS`.
  - `CredentialHeader.kt`: `EntryHeaderData`, `EntryHeader(data, texts, trailing, iconAction, modifier)` per §8.4; `HeaderIcon(icon, broken, action, texts)`; `CredentialHeader(item, …)` delegates with `PASSKEY_TEXTS`. `brokenCue` and `BrokenChipOverlay` stay the only broken cues.
  - `TrashText.kt`: `countdownText(c, texts)`. `DisplayNameDialog.kt`: `texts: EntryTexts` parameter. `CredentialDetailScreen.kt`: `TopBarIcon(look, texts)` becomes `internal`, pill descriptions use `texts.pillA11y`, the screen passes `PASSKEY_TEXTS`.
  - `PillExplanation.kt`: the nine code entries, `ofCode`, `ofCodeTrash`, `ofAlgorithm` (§10.3); KDoc "seventeen".
  - Strings: the 30 code twins of §12 except `code_error_internal` (task 13), and `explain_code_strongbox`, `explain_code_tee`, `explain_code_unknown_secure`, `explain_code_broken`, with translations in every folder (code grammar, §12). `TRANSLATION_KEYS.md`: the subsection *TOTP codes*; *never translated* gains TOTP, HOTP, QR, SHA-1, SHA-256, SHA-512; *Terms* gains "TOTP code" and "2FA" (§12); the contexts of the shared keys (`back`, `cancel`, `save`, `info_title`, `explain_dismiss`, `explain_a11y`, `section_*`) name the TOTP screens.
  - Tests: new `ui/credentials/EntryTextsTest` (§15); `PillExplanationTest`: 17 states, `ofCode`, `ofCodeTrash`, `ofAlgorithm`, code entries never use the passkey keys.
  - Verify: the gate passes with no new lint warning and no Kotlin warning. Read `CredentialListScreen.kt`, `CredentialHeader.kt`, `CredentialDetailScreen.kt`: every passkey text still comes from the same key as before (`PASSKEY_TEXTS`).
  - Commit `refactor: shared list, header and management parts take their texts; code twins of the passkey texts`.
  - _Requirements: R8.1, R10.4, R13.4, R14.2_

- [x] 8. **Codes list, navigation bar and Info exits** (§8.1, §11.1–§11.3, T13, T14, T23, T24, M12, M13, M36). Depends on tasks 5 and 7.
  - Icons `pin`, `passkey`, `more_horiz` (Conventions).
  - New `ui/codes/CodesViewModel.kt` (activity-scoped; `items` as `CredentialListViewModel.items` does, with `lostKeys`), `ui/codes/CodeRow.kt` (the closed row of §8.1: `EntryHeader` with origin tag and italic same-name date, ghost dimming and `auto_delete` marker, "…" control, `combinedClickable` long press, `SwipeRow` without actions yet), `ui/codes/CodeListScreen.kt` (`Scaffold` with top bar, `InfoAction`, `ListSearchField(codes_search_hint, onFocused)`, sections, `codes_empty`, `codes_search_no_match`, `navigationBar` slot), `ui/codes/CodesRoute.kt` (only `LIST` in this task; tasks 10, 13 and 14 add the other screens).
  - `ui/onboarding/InfoRules.kt`: `AppScreen.MAIN`, `MainView`, `startScreen`, `backTarget` (§11.1). `InfoRulesTest`: `LIST` → `MAIN`, `backTarget(INFO) == MAIN`.
  - `ui/onboarding/InfoScreen.kt`: `onShowCodes`; *Show codes* then *Show passkeys* (§11.2).
  - `ui/MainActivity.kt`: `codesVm` by `viewModels`; above the `when`: `view`, `codesQuery`, `passkeysQuery`, `codesTrashExpanded`, `passkeysTrashExpanded` (`rememberSaveable`); `MAIN` shows `CodesRoute` or `CredentialsRoute` by `view`; the `NavigationBar` (*Codes* `ic_pin`, *Passkeys* `ic_passkey`); Info `onBack`, *Show codes*, *Show passkeys* (§11.1); `onCreate` starts `totpKeyCleanup.start()`; `InfoAction` reads `totpSettings.stopped` and calls `restart`.
  - `ui/credentials/CredentialsRoute.kt` and `CredentialListScreen.kt`: `query`, `onQueryChange`, `trashExpanded`, `onToggleTrash`, `navigationBar`, `stoppedAlgorithms`, `onTryStrongBox` as parameters; the placeholder `search_hint`.
  - Strings: `nav_codes`, `nav_passkeys`, `show_codes`, `codes_search_hint`, `codes_search_no_match`, `codes_empty`, `code_unnamed`, `origin_qr`, `origin_typed`, `origin_imported`, `code_manage`, `try_strongbox_again`; `search_hint` changes to "Search passkeys" (re-translate in every folder).
  - Verify: the gate passes with no `UnusedResources`; `InfoRulesTest` passes. Read `MainActivity`: no pager or horizontal swipe switches views; the bar is a slot of the two list `Scaffold`s only.
  - Commit `feat: Codes view with a bottom navigation bar; the Info page returns to the view it was opened from`.
  - _Requirements: R5.4, R6.1–R6.7, R8.1, R8.6, R8.7, R10.2, R11.2_

### Codes trash, broken entries and management

- [x] 9. **Trash and broken codes** (§10.1, §10.2, T18, T27, M20, M22, M28, M37). Depends on task 8.
  - `CodesViewModel`: `moveToTrash`, `restore`, `removeLeftover`, `deleteForGood(entity, confirmed)`, `deleteNowStarted`, `deleteNowEnded`, `forgetGoneDeleteNows`, `awaitDeleteNowEnded`, mirroring `CredentialListViewModel` with `Trash: code …` lines.
  - `CodeRow`: `swipeEndToStart(state)`, `swipeStartToEnd(state)`, `listRowActions(state)` with `lookLabel(look, CODE_TEXTS)`, the *Delete now* hold (G1f-M28) and `SwipeDispatch`, exactly as `CredentialRow`.
  - `MainActivity`: `performCode(vm, item, action)` and `confirmThenDeleteCode` (§10.1) under the shared `confirming` guard (T27); `LaunchedEffect(codeItems)` calls `forgetGoneDeleteNows`.
  - Strings: `prompt_delete_code_title`, `prompt_delete_code_subtitle`.
  - Verify: the gate passes. Read `performCode` against `perform`: `requiresBiometric` decides, and `deleteForGood` is reached only after `BiometricAuth.confirm` returned.
  - Commit `feat: codes trash with restore and biometric delete-now; broken codes delete at once`.
  - _Requirements: R10.1–R10.4, R10.6, R14.1–R14.3_

- [x] 10. **Management screen, rename, domain and site icons** (§10.3, §10.4, T20, M19, M29, M30). Depends on task 9.
  - New `ui/codes/CodeDetailScreen.kt` (§10.3: top bar with `cardButtons` via `TopBarIcon(look, CODE_TEXTS)`, `EntryHeader` card, pills via `ofCode` / `CODE_BROKEN` / `ofAlgorithm` / `ofCodeTrash`, the explanation dialog as on the passkey card, the property table) and `ui/codes/DomainDialog.kt`. `CodesRoute`: `DETAIL(id)` from long press and "…", back to `LIST`, the vanish effect as `CredentialsRoute`'s.
  - `CodesViewModel`: `setDisplayName` (refuses a ghost; `UseDefault` → `defaultCodeName`), `setDomain` (re-checks with `EntryText.domain`, refuses a ghost, writes domain and clears the icon, then `faviconService.fetchOnce(host, "Favicon code") { totpRepository.setIcon(id, it) }`), `refreshIcon` and `refreshing` with the 450 ms minimum spin.
  - `AndroidManifest.xml`: the INTERNET comment names the favicon fetch for a code's domain (§3).
  - Strings: `label_origin`, `label_algorithm`, `label_digits`, `label_period`, `label_domain`, `domain_none`, `edit_domain`, `edit_domain_title`, `edit_domain_label`, `domain_error_invalid`, `code_period`, `code_digit_count` (non-translatable), `explain_code_sha1`, `explain_code_sha256`, `explain_code_sha512`.
  - Verify: the gate passes with no `UnusedResources`. Read `CodeDetailScreen`: a ghost shows no pencil and no *Edit domain*; refresh appears only with a key and a domain.
  - Commit `feat: code management screen with rename, domain and site icon`.
  - _Requirements: R8.4, R11.1, R11.2, R12.1–R12.3, R14.2_

### Showing a code

- [x] 11. **Showing a code: prompt, open row, countdown, close rules** (§8.2, §8.3, T7, T15, T26, T27, M14, M15, M16, M21, M37). Depends on task 10.
  - `CodesViewModel`: `open: StateFlow<OpenRow?>`, `onRowTap`, `codeShown(item, mac)` (wall clock read after the prompt, HMAC zeroed, `touch`), `openDestroyed`, `closeOpen`, `tapClaimed`, expiry; closes when `closesOnChange`.
  - `MainActivity`: the code prompt under `confirming` (`initMac` on IO, `authenticateMac` with `code_prompt_title`, `KEY_MISSING` → `lostKeys`, `Destroyed`); `onStop` without a configuration change closes the open row; `onLeave` for `CodeListScreen` (§8.2).
  - New `ui/codes/CountdownBar.kt`. `CodeRow`: the three open variants of §8.3's table (working, ghost on `errorContainer` with `code_ghost_warning`, destroyed on `error` with `code_key_destroyed`), `code_a11y`, the click label `code_show_a11y`. `CodeListScreen`: the `PointerEventPass.Final` observer around the whole `Scaffold` (T15); the "…" control and the row claim the tap.
  - Strings: `code_prompt_title`, `code_ghost_warning`, `code_key_destroyed`, `code_a11y`, `code_show_a11y`.
  - Verify: the gate passes. Read the close rules against §8.2: every rule that reacts to the activity checks `!isChangingConfigurations`; a destroyed row opens without a prompt, without `touch` and without a clipboard call.
  - Commit `feat: show a code after a biometric prompt in an open row with a countdown bar`.
  - _Requirements: R7.1–R7.4, R7.6, R8.2, R8.3, R10.5, R14.4, R14.5_

- [x] 12. **Copy, clipboard clearing and `FLAG_SECURE`** (§9, T16, T17, M17, M18). Depends on task 11.
  - Icon `content_copy`. `CodeRow`: the copy `IconButton` (`copy_code`) claims the tap and calls `codeClipboard.copy`.
  - `MainActivity`: `windowFocused` state and `onWindowFocusChanged` → `tryClear`; the `LaunchedEffect(windowFocused, pending?.clearAt)` of §9; `codeShown` calls `clearSoon()`; the `FLAG_SECURE` `DisposableEffect` on T16's expression (`addVm` part arrives in task 13: until then the expression is the codes part only).
  - Strings: `copy_code`.
  - Verify: the gate passes. `grep -rn "clearPrimaryClip" app/src/main` finds exactly one call, in `CodeClipboard.tryClear` behind the marker check.
  - Commit `feat: copy a code as a sensitive clip, clear it one period after expiry; FLAG_SECURE while a code shows`.
  - _Requirements: R7.5, R9.1–R9.4_

### Adding codes

- [x] 13. **Text screen, check screen and the StrongBox stop** (§7.1, §7.4–§7.6, T12, M5, M8, M9, M25, G4). Depends on task 12.
  - New `ui/codes/AddCodeViewModel.kt` (activity-scoped: `generation`, `pending`, `CheckFlow` state, `showsCode`; each import its own job, stale results discarded), `ui/codes/TextScreen.kt` (§7.4's fields, validation order, Show/Hide, secret field cleared after the import), `ui/codes/CheckScreen.kt` (§7.6: hint, code, countdown, copy, verdict buttons with the subtext, *Show code*, *Show new code*, the stop `AlertDialog`).
  - `CodesRoute`: `TEXT` and `CHECK`, back rules of §7.1; the FAB (`Icons.Filled.Add`, `add_code`) on the Codes list opens `TEXT` (G4). `MainActivity`: the check prompt under `confirming`; `onStop` without a configuration change calls `addVm.onBackground()`; `FLAG_SECURE` gains `|| addVm.showsCode`; a typed entry with a domain is fetched after the save.
  - Strings: `add_code`, `code_backup_reminder`, `code_import_description`, `text_title`, `secret_label`, `issuer_label`, `username_label`, `domain_optional_label`, `algorithm_label`, `digits_label`, `period_label`, `continue_add`, `secret_error_empty`, `secret_error_invalid`, `secret_error_length`, `secret_show`, `secret_hide`, `period_error`, `check_title`, `check_hint`, `show_code`, `show_new_code`, `code_accepted`, `code_rejected_retry`, `code_rejected_retry_subtext`, `code_rejected_cancel`, `strongbox_stop_title`, `strongbox_stop_body`, `strongbox_stop`, `strongbox_keep`, `code_error_software`, `code_error_import`, `code_error_save`, and the twin `code_error_internal`.
  - Verify: the gate passes with no `UnusedResources`; `CheckFlowTest` still passes. Read `AddCodeViewModel` against §7.3's *Leaving while an import runs*: back and background bump `generation` and never cancel an import.
  - Commit `feat: add a code by typing, with a check screen before saving and the StrongBox stop offer`.
  - _Requirements: R2.1 (text screen), R2.2–R2.4, R2.6, R2.7, R3.2, R4.1–R4.7, R5.2, R5.3_

- [x] 14. **Camera screen, permission and scanning** (§6.5, §7.2, §7.3, T1, T2, T9, T21, T22, M32, M35, G4). Depends on task 13.
  - `gradle/libs.versions.toml` (`camerax = "1.6.2"`, `zxing = "3.5.4"`, the five libraries) and `app/build.gradle.kts` (`implementation` of each). `AndroidManifest.xml`: `CAMERA` and `<uses-feature android:name="android.hardware.camera" android:required="false"/>`.
  - New `totp/QrAnalyzer.kt` (§6.5, T22) and `ui/codes/CameraScreen.kt` (§6.5, §7.2: the visit flag, automatic request, *Allow camera*, *Open camera settings* as a filled `Button` with the `Settings.ACTION_SETTINGS` fallback, *Use text instead*, `camera_unavailable`, the scan results and the export report of §7.3).
  - `AddCodeViewModel`: scan dispatch by `ScannedText.classify`, `importExported`, the batch state and its lifetime (§7.3). `MainActivity`: the camera state at each "+", in `onResume` and in the launcher result; `cameraAsked` set before each request. `CodesRoute`: `CAMERA`; "+" → `plusTarget`; *Use camera instead* on the text screen → `useCameraTarget`.
  - Strings: `camera_title`, `use_text_instead`, `use_camera_instead`, `camera_permission_needed`, `camera_allow`, `camera_permission_denied`, `open_camera_settings`, `camera_unavailable`, `scan_again`, `scan_next`, `done`, `hotp_unsupported`, `qr_not_totp`, `qr_invalid_code`, `import_done`, `import_skipped_hotp`, `import_skipped_invalid` (plurals), `import_batch_progress`, `import_batch_duplicate`.
  - Verify: the gate passes; lint reports no new error for the camera dependencies or `uses-feature` (record any new warning). `./gradlew --no-daemon :app:dependencies --configuration debugRuntimeClasspath` lists `com.google.zxing:core:3.5.4` and the four CameraX artifacts at 1.6.2, and no `zxing-android-embedded`, ML Kit or Play services barcode artifact.
  - Commit `feat: scan TOTP QR codes and Google Authenticator exports with CameraX and ZXing; camera permission on the camera screen only`.
  - _Requirements: R1.2, R2.1, R2.5, R2.8, R3.3, R3.9_

### Texts, documentation and hand-over

- [x] 15. **Welcome statement and backup note** (§11.4, §12 *Changed*, M24, M26). Independent of tasks 2–14; run after task 14.
  - Strings: `welcome_lose_access`, `welcome_reset`, `welcome_no_backup`, `welcome_confirm` get §12's English texts; re-translate each in every folder; update their catalog rows and contexts.
  - `ConditionReferenceHashPinTest`: set both constants to the values its failure message prints.
  - Verify: the gate passes; `ConditionReferenceHashPinTest` and `WelcomeAcceptanceTest` pass. `git diff` of `data/WelcomeAcceptance.kt` and `data/AppSettings.kt` is empty.
  - Commit `feat: the Welcome statement and the backup note cover TOTP codes`.
  - _Requirements: R13.1–R13.4_

- [x] 16. **Catalog completeness** (§12). Depends on task 15.
  - Check that every key of §12 *Added* and the 31 twins exist in `values/strings.xml`, in `TRANSLATION_KEYS.md` and in each of the 34 folders; that the catalog's count line reads 228 / 218 / 10 / 9; and that each folder's twins use that folder's word for a code (spot-read French, Spanish and German `explain_code_deleted` and `code_ghost_row_a11y`).
  - Verify: the gate passes, `TranslationCatalogTest` included.
  - Commit only if something was fixed: `fix(i18n): complete the TOTP code strings`.
  - _Requirements: R13.4_

- [x] 17. **README and ROADMAP** (§16). Depends on task 16.
  - `README.md`: every change of §16 (tagline, *Why*, *Backups*, *Turning KeltKey on* step 1 with the new `welcome_confirm`, *Status*, the Info-page and passkey-list bullets, *Requirements*, the "TOTP codes" paragraph, *How you can lose your passkeys and TOTP codes*, *Security model and limitations*, the upgrade note in *Dev and release builds*, the italic notes on checks 1, 69, 70, 73, 80 and 82, checks 128–153 all ⬜ with titles equal to `device-test.md`, the checks paragraph sentence "Checks 128–153 for TOTP codes (details in the [TOTP codes device test](.kiro/specs/totp-codes/device-test.md)) have not been run yet.", and *License* naming the four icons, ZXing and CameraX).
  - `ROADMAP.md` goal 7: "…; open points remain." becomes §16's sentence.
  - Verify: the gate passes. README checks run 1–153 without gaps; every title of 128–153 matches `device-test.md`; `git diff --stat` touches only `README.md` and `ROADMAP.md`.
  - Commit `docs: TOTP codes in the README and the roadmap; device checks 128-153`.
  - _Requirements: R13.1 (README backup text)_

- [x] 18. **Final gate and diff review** (no code change). Depends on tasks 2–17.
  - Fill check 152's table in `device-test.md` from the committed `values-*/strings.xml` (G6).
  - Run the gate from clean: `./gradlew --no-daemon clean assembleDebug testDebugUnitTest lintDebug`. Compare with task 1's baseline: the new test classes of §15, 0 lint errors, new warnings limited to the recorded ones.
  - Review `git diff 1f44da8..HEAD`: the *Not changed* files and the earlier spec folders have an empty diff; `versionCode` and `version = 1` are unchanged; no `Migration`; `.kiro/specs/totp-codes/` holds exactly the four files; nothing under `.agents/` is tracked; `grep -rn "Log\.[diwe](.*\(secret\|code\b\|issuer\|userName\|marker\)" app/src/main/java/net/keltsch/keltkey/totp app/src/main/java/net/keltsch/keltkey/ui/codes` shows no line that logs one of these values.
  - Tick every task in this file and commit (`docs: tick the TOTP codes tasks`).
  - Hand over to the maintainer with [device-test.md](device-test.md) for checks 128–153; claim nothing as device-verified.
  - _Requirements: all_

### Pictures, shared images, links and the origin and attestation icons

- [x] 19. **Baseline on the new branch and commit the amended spec** (no production change)
  - On `feat/totp-image-link-sources` (HEAD `d23a4be` or later), run the gate on the unchanged code and record in `/projects/sandbox/keltkey/.agents/tasks/totp-image-link-sources/baseline.md`: test classes, tests, lint errors and warnings (20 warnings expected), Kotlin warnings (none expected).
  - Commit `.kiro/specs/totp-codes/requirements.md`, `design.md`, `tasks.md` and `device-test.md`, and only those.
  - Verify: the gate passes; `git ls-files .kiro/specs/totp-codes` lists exactly the four files; nothing under `.agents/` is tracked.
  - Commit `docs(spec): TOTP codes from pictures, shared images and links; origin channel and imported; Material Symbols icons`.

- [x] 20. **Origin as channel plus imported** (§4.1, §5.3, §6.2, §6.4, §8.1, T3, T35, M3, M38). Depends on task 19.
  - `data/TotpEntity.kt`: `TotpChannel { CAMERA, GALLERY, SHARED_IMAGE, SHARED_LINK, TYPED }` replaces `TotpOrigin`; the `origin` column becomes `channel` and `imported` exactly as §4.1 prints them. `KeltKeyDatabase` stays at `version = 1` with no migration; the build regenerates `1.json`.
  - `totp/OtpAuthUri.kt`: `TotpSource.channel`; `parse(text, channel)`. `totp/ScannedText.kt`: `classify(text, channel)`. `totp/TotpImporter.kt`: `PendingEntry.channel`; `save` stores `imported = false`; `importExported(part, channel)` with `require(channel != TotpChannel.TYPED)` and `imported = true`; the `saved` log lines of G3. `ui/codes/AddCodeViewModel.kt`: the camera classifies with `CAMERA` and imports parts with `CAMERA`. `ui/codes/TextScreen.kt`: `TYPED`.
  - Icons `photo_camera`, `photo_library`, `share`, `keyboard`, `install_mobile` (Conventions). New `ui/codes/OriginRules.kt` (`ShownOrigin`, `shownOrigin`, as §8.1 prints them). `CodeRow` and `CodeDetailScreen` take the tag text and the *Origin:* value from `shownOrigin(…).label` (the icon follows in task 21); `originLabel` is removed.
  - Strings: `origin_qr` removed; `origin_camera`, `origin_gallery`, `origin_shared` added; `origin_typed` and `origin_imported` keep their texts; all five get the contexts of §12 (*Origin, picture and link texts*) and their translations in every folder.
  - Tests: new `ui/codes/OriginRulesTest`; `ScannedTextTest`, `OtpAuthUriTest` for the channel (§15); every existing test that named `TotpOrigin` uses `TotpChannel`.
  - Verify: the gate passes, ≤ 20 lint warnings, no Kotlin warning. `git diff app/schemas` shows `channel` (TEXT, not null) and `imported` (INTEGER, not null) instead of `origin`, a new `identityHash`, and still `"version": 1`. `grep -rn "TotpOrigin\|origin_qr" app/src i18n` finds nothing.
  - Commit `feat: store a TOTP code's channel and whether it was imported; show the origin by both`.
  - _Requirements: R2.6, R15.9, R16.5_

- [x] 21. **Icons after the name, origin pill, plain attestation tag** (§8.4, §10.3, §12, T19, T24, M43, M44). Depends on task 20.
  - Icon `verified` (Conventions). `ui/credentials/CredentialHeader.kt`: `OriginMarker`, `EntryHeaderData.origin` instead of `tag`; `NameCue` loses `markers` and `brokenCue` no longer reads `attestation_marker`; the name `Row` draws `ic_verified` (decorative) when `data.attested`, instead of the `🪪` text; the origin icon after the suffix with `contentDescription` by `spoken`; both sized and tinted as §8.4 says. `CodeRow`: `OriginMarker(…, spoken = true)`. `CodeDetailScreen`: `OriginMarker(…, spoken = false)` and the origin pill after the algorithm pill.
  - `ui/credentials/PillExplanation.kt`: the five `CODE_ORIGIN_*` states and `ofOrigin(ShownOrigin)`; the KDoc's "The seventeen pill states" becomes "The twenty-two pill states", and the `ofAttested` KDoc's `🪪` sentence names the `verified` icon and the plain tag value. `ui/credentials/CredentialDetailScreen.kt`: `tagValue` returns the plain label. `data/AttestationTag.kt`: KDoc only. Comment only: the KDoc of `app/src/test/…/data/AttestationTagTest.kt` (line 9) and the comment of `app/src/test/…/ui/credentials/PillExplanationTest.kt` (line 44) name the `verified` icon and the plain tag value instead of the `🪪`.
  - Strings: `explain_origin_camera`, `explain_origin_gallery`, `explain_origin_shared`, `explain_origin_typed`, `explain_origin_imported` added and translated; `attestation_marker` and `attestation_tag_marked` removed from `values/strings.xml` and from *Non-translatable keys*; the contexts of `name_marker_a11y` and `name_broken_attested_a11y` name the `verified` icon.
  - Tests: `PillExplanationTest` (§15: 22 states, `ofOrigin`).
  - Verify: the gate passes, ≤ 20 lint warnings, no Kotlin warning. `grep -rn "🪪" app/src` finds nothing. Read `CredentialHeader.kt`: the `verified` icon sits inside the semantics node that `nameA11y` sets; the origin icon outside it.
  - Commit `feat: Material Symbols icons for a code's origin and an attested passkey; origin pill; plain attestation tag`.
  - _Requirements: R8.1, R12.1, R17.1–R17.5_

- [x] 22. **Still-picture decoding and the pure receive rules** (§6.6, §7.7 *ReceivedRules*, T30). Depends on task 20.
  - New `totp/QrResults.kt` (`takeText`, `luminance`); `QrAnalyzer` uses `takeText`. New `totp/QrImageReader.kt` exactly as §6.6 describes (`PictureText`, `MAX_PICTURE_SIDE`, the header listener, the row copy, the zeroing, the exceptions). `AppContainer`: `qrImageReader`.
  - New `ui/codes/ReceivedRules.kt` as §7.7 prints it (`MAX_PICTURES`, `MAX_LINK_LENGTH`, `PictureCount`, `pictureCount`, `acceptsShareUri`, `acceptsLink`, `PictureOutcome`, `Reminder`, `reminder`, `severalReport`). `ScanState` gains `TooMany` and the `reminder`, `skippedSingle` and `skippedOther` fields of §7.7 (defaults keep the camera unchanged).
  - Tests: new `totp/QrResultsTest`, `ui/codes/ReceivedRulesTest` (§15).
  - Verify: the gate passes, ≤ 20 lint warnings, no Kotlin warning, no `UnusedResources`. `QrImageReader` logs only exception class names.
  - Commit `feat: decode QR codes in still pictures; pure rules for received pictures and links`.
  - _Requirements: R3.10, R15.3, R15.4, R15.7, R16.4_

- [x] 23. **Gallery, result screen and the delete reminders** (§7.1, §7.3, §7.6, §7.7, T31, T34, M39, M42). Depends on tasks 21 and 22.
  - `AddCodeViewModel`: `received`, `Received`, the constructor parameters `readPicture` and `ownPackage`, `dispatch(text, channel, sink)` (the camera's `onScanned` calls it), `importPart` split into `PartResult`, `importPartAwait(part, channel)` and the screen-state wrapper `importPart(part, channel, sink, reminder)`, `receivePictures` with the one-picture path and the loop for several pictures, all as §7.7 describes; the generation rule of §7.3 for every step; `leave()` clears `received`. `MainActivity`: the view model's factory passes `container.qrImageReader::read` and `packageName`.
  - Move the camera's result content into new `ui/codes/ScanResult.kt` (buttons and batch-progress text as parameters; the skip lines and `TooMany` as §7.3 says). New `ui/codes/ResultScreen.kt` (§7.7: title, message, content card, reminder card, the button table). `CodesRoute`: `CodesScreen.RESULT`; the one `LaunchedEffect(screen, pending, received)` of §7.1 replaces the `LaunchedEffect(screen, pending)`; `RESULT` added to `ADD_SCREENS`; the `PickMultipleVisualMedia` launcher and its `ActivityNotFoundException` handling, *Use a picture instead* on `CameraScreen` and `TextScreen`. `CheckScreen`: the `picture_delete_code` card for `GALLERY` and `SHARED_IMAGE`.
  - Strings: `use_picture_instead`, `received_title`, `picture_no_qr`, `picture_unreadable`, `received_nothing`, `received_too_many` (plurals), `pictures_skipped_single` (plurals), `pictures_skipped_other` (plurals), `received_batch_progress` (with `tools:ignore="PluralsCandidate"` in `values/`, `values-en-rGB/` and `values-en-rCA/`, §12), `picture_delete_code`, `picture_delete_export`, `link_invalid_code` (used by `dispatch` for `SHARED_LINK`); the extended contexts of the reused keys (§12).
  - Verify: the gate passes, ≤ 20 lint warnings, no Kotlin warning, no `UnusedResources`; `CheckFlowTest` and `ReceivedRulesTest` still pass. Read `receivePictures`: one picture at a time, a URI failing `acceptsShareUri` never opened, each part awaited through `importPartAwait` before the next read, a single code's secret destroyed at once, a stale generation stops the loop, the end report built with `codeRead = false`. Read `QrImageReader`: the header listener sets `isMutableRequired = true`.
  - Commit `feat: add TOTP codes and exports from gallery pictures, with a reminder to delete the picture`.
  - _Requirements: R2.1, R2.2, R2.5, R15.1, R15.3, R15.4, R15.8, R15.9_

- [x] 24. **Shared images** (§7.7, §11.1, T32, M40, M26). Depends on task 23.
  - `AndroidManifest.xml`: `MainActivity` gets `android:launchMode="singleTask"` and the `SEND` and `SEND_MULTIPLE` filters for `image/*`, with their comment (§7.7).
  - `MainActivity`: `handleIncoming(intent)` for `SEND` and `SEND_MULTIPLE` (from `onCreate` without saved state, after `acceptance` and `providerState` are read, and from `onNewIntent`; `FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY` ignored; the Welcome and Credential Manager drop), `addVm.receivePictures(uris, SHARED_IMAGE)`; the composition's `LaunchedEffect(received != null || pending != null)` that sets `requested = MAIN` and `view = CODES`.
  - Verify: the gate passes, ≤ 20 lint warnings, no Kotlin warning. `aapt2 dump xmltree` (or the merged manifest in `app/build/intermediates/merged_manifests/debug/`) shows the two filters and `singleTask`. Read `handleIncoming`: nothing reaches `addVm` before the acceptance check; in `onCreate` it runs after `acceptance` and `providerState` are set; no URI is logged.
  - Commit `feat: KeltKey is a share target for images with TOTP QR codes and exports`.
  - _Requirements: R15.2, R15.5, R15.6, R15.7_

- [x] 25. **Links** (§7.7, T33, M41). Depends on task 24.
  - New `ui/ReceivedInbox.kt` (`ReceivedInbox`, `ACTION_RECEIVED_LINK`) and `ui/LinkActivity.kt` (§7.7). `AppContainer`: `receivedInbox`. `AndroidManifest.xml`: `LinkActivity` with its attributes (`autoRemoveFromRecents` included), filter and comment (§7.7).
  - `MainActivity.handleIncoming`: `ACTION_RECEIVED_LINK` takes the inbox's link and calls `addVm.receiveLink(text)`. `AddCodeViewModel.receiveLink` (§7.7), which uses `link_invalid_code` from task 23.
  - Verify: the gate passes, ≤ 20 lint warnings, no Kotlin warning. Read `LinkActivity`: it finishes in `onCreate` on every path and starts `MainActivity` with an intent without data or extras; `grep -rn "dataString" app/src/main` finds only `LinkActivity`. The catalog line reads 250 / 238 / 12 / 8.
  - Commit `feat: open otpauth and otpauth-migration links`.
  - _Requirements: R16.1–R16.5_

- [x] 26. **Catalog completeness for the new texts** (§12). Depends on task 25.
  - Check that every key added or changed in tasks 20–25 exists in `values/strings.xml`, in `TRANSLATION_KEYS.md` with its context and in each of the 34 folders; that `attestation_marker` and `attestation_tag_marked` exist nowhere; spot-read `picture_delete_export`, `explain_origin_imported` and `origin_shared` in German, French, Japanese and Arabic against their contexts.
  - Verify: the gate passes, `TranslationCatalogTest` included.
  - Commit only if something was fixed: `fix(i18n): complete the picture, link and origin strings`.
  - _Requirements: R13.4_

- [x] 27. **README** (§16). Depends on task 26.
  - `README.md`: the feature paragraph names the gallery, shared images, links, the delete reminder and the origin icons; the passkey-list bullet names the `verified` icon and the plain tag; *Security model and limitations* gains the pictures-and-links bullet; the italic notes on checks 29, 35, 36 and 43; check 133's line; checks 154–164 all ⬜ with titles equal to `device-test.md`; the checks paragraph says "Checks 128–164"; *License* names the ten icons.
  - Verify: the gate passes. README checks run 1–164 without gaps; every title of 128–164 matches `device-test.md`; `git diff --stat` touches only `README.md`.
  - Commit `docs: TOTP codes from pictures, shares and links in the README; device checks 154-164`.
  - _Requirements: R15, R16, R17_

- [x] 28. **Final gate and diff review** (no code change). Depends on tasks 20–27.
  - Fill check 164's table in `device-test.md` from the committed `values-*/strings.xml` (G6).
  - Run the gate from clean: `./gradlew --no-daemon clean assembleDebug testDebugUnitTest lintDebug`. Compare with task 19's baseline: the new test classes of §15, 0 lint errors, at most 20 lint warnings, no Kotlin warning.
  - Review `git diff d23a4be..HEAD`: the *Not changed* files and the earlier spec folders have an empty diff; `versionCode` and `version = 1` are unchanged; no `Migration`; `.kiro/specs/totp-codes/` holds exactly the four files; nothing under `.agents/` is tracked; no `Log` call in `ui/codes`, `ui/LinkActivity.kt`, `ui/MainActivity.kt` or `totp/QrImageReader.kt` logs a URI, a link or a decoded text.
  - Tick tasks 19–28 in this file and commit (`docs: tick the picture, share and link tasks`).
  - The run pushes `feat/totp-image-link-sources` once at its end (Conventions). Hand over to the maintainer with [device-test.md](device-test.md) for checks 128–164; claim nothing as device-verified.
  - _Requirements: all_
