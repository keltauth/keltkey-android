# Implementation Plan: KeltKey passkey trash

Related: [requirements](requirements.md) ("R*n*", "AC *n*") · [design](design.md) · [device test](device-test.md). "§N" is a section of design.md. Follow it literally: it prints the column, the pure rules, the DAO queries, the purge, the dispatcher, the composables, the strings and the test list.

**Authority.** [Design §0](design.md#0-decision-log-authority) holds the settled maintainer decisions **M1–M27** and the technical decisions **T1–T22**. It is the authority, and there is no open decision (§0.4). Do not reopen a settled decision during implementation. Earlier specs are cited qualified (`G1b-M15`, `G1d-D5`). A bare `M9` in an existing source comment belongs to the spec that wrote it; leave it alone. Tasks are numbered 1–20; tasks 13–20 are the Recently deleted section. "T*n*" always means a **design** decision, never a task.

**Gaps the design leaves, resolved here.** None of them changes a decision.

- **G1, the explanation dialog (§8.2).** Never render a countdown-taking body without its argument. If `explain` holds a `takesCountdown` entry while `countdownWords == null` (the passkey stopped being a ghost while the dialog was open), close the dialog with `LaunchedEffect(Unit) { explain = null }` and render nothing. Otherwise use `stringResource(state.body, countdownWords!!)` for `takesCountdown` and `stringResource(state.body)` for the rest. No path reaches the closing branch today, so this changes nothing visible. It only removes a branch that would print a raw `%1$s`.
- **G2, the `shownNow` comment (§5.2).** The code comment must give the true reason `items` re-emits. Use: "`items` is a StateFlow of new `CredentialItem` instances on every Room re-query (identity equality), and every committed trash write invalidates `credentials`, so `shownNow` is re-read. Do not give `CredentialItem` content equality without keeping this property." `CredentialItem` stays a plain class.
- **G3, ViewModel failure logs (§7.4).** `Log.w(TAG, "Trash: <verb> of <id8> failed", e)` uses these verbs: `moveToTrash` → `move to trash`, `restore` → `restore`, `removeLeftover` → `leftover removal`, `deleteForGood` → `deletion`.
- **G4, leftovers.** Remove every import the removed code leaves unused. For example, `CredentialDetailScreen.kt` loses `AlertDialog`, `TextButton` and `displayUser` once the confirmation dialog goes. `compileDebugKotlin` must stay free of warnings.

**Conventions**

- Repository `/projects/sandbox/keltkey`, branch `feature/passkey-trash`, which is already checked out. Do not switch branches and never push. Use absolute paths or `git -C /projects/sandbox/keltkey`. Stage files by name. Never commit `local.properties`, the SDK, `build/` or anything under `.agents/`.
- **Plan files.** This file is canonical. `.agents/pipeline/tasks.md` is its verbatim mirror. Tick a task here when it is done (`- [x]`) and copy the file to the mirror in the same step: `cp .kiro/specs/passkey-trash/tasks.md .agents/pipeline/tasks.md`. The same applies to any edit of `design.md`, `requirements.md` or `device-test.md`. None is expected.
- **Gate.** Run it after every code task, from the repository root. The environment comes from [`keltkey-build-env.md`](../../steering/keltkey-build-env.md). The SDK is already installed at `/projects/sandbox/.android-sdk`. If it is missing, install it per that file; do not report the build as unverifiable.

  ```sh
  export ANDROID_HOME=/projects/sandbox/.android-sdk ANDROID_USER_HOME=/projects/sandbox/.android GRADLE_USER_HOME=/projects/sandbox/.gradle
  ./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug
  ```

  A single test class runs with `./gradlew --no-daemon testDebugUnitTest --tests 'net.keltsch.keltkey.data.TrashTest'`. The lint report is `app/build/reports/lint-results-debug.*`.
- **Lint rules.** Lint errors are not allowed. Record each new lint warning with a reason in the task's commit message body. The `VectorPath` warning on `ic_auto_delete.xml` is expected (§13). Every new string and drawable must be referenced in the task that adds it, or lint reports `UnusedResources`. This is why strings and icons are added in the task that uses them, not in a resources-only task.
- **Paths.** Main code is under `app/src/main/java/net/keltsch/keltkey/` and tests under `app/src/test/java/net/keltsch/keltkey/`. Tests are JUnit 4 in the style of `ui/credentials/PillExplanationTest.kt` and `CredentialListOrderTest.kt`: one behaviour per test, descriptive names, `CredentialEntity` built directly. A class under test must not import `android.*`.
- **No new dependency (§2).** `gradle/libs.versions.toml`, `app/build.gradle.kts`, `versionCode` and the database version stay unchanged. Do not add `material-icons-extended`, WorkManager, Robolectric or any UI-test infrastructure.
- **Not changed (§3).** These must have an empty diff: `ui/credentials/CredentialListOrder.kt`, `provider/GetPasskeyActivity.kt`, `provider/CreatePasskeyActivity.kt`, `keystore/HardwareKeyStore.kt`, `favicon/FaviconService.kt`, `provider/ProviderErrors.kt`, and every earlier spec folder under `.kiro/specs/`.
- **No device is available.** Checks 52–65 are maintainer-run. Never claim one as tested or tick it ✅.
- Commit messages follow the existing history (`feat: …`, `docs: …`, `test: …`). One commit per task that names one.

## Tasks

- [x] 1. **Green baseline and commit this plan** (no production change)
  - Make the gate pass on the unchanged code. Record the baseline: number of test classes, number of tests, lint errors and warnings (from `app/build/test-results/testDebugUnitTest/*.xml` and the lint report).
  - Commit `.kiro/specs/passkey-trash/tasks.md`, and only that file. `requirements.md`, `design.md` and `device-test.md` are already committed (`8116912`, `db19f61`). Check that `.agents/pipeline/tasks.md` is identical to it (`cmp`).
  - Verify: the gate passes. `git status --porcelain` is empty after the commit. `git ls-files .kiro/specs/passkey-trash` lists exactly the four spec files.
  - Commit `docs: passkey trash implementation plan`.
  - _Requirements: R8.5_

- [x] 2. **Chevron documentation cleanup** (§12, M19). This is its own commit and is independent of the code.
  - `README.md` feature description (line ~97): replace "…the account name below it, and a chevron that opens the passkey's **detail card** on its own screen." with "…the account name below it; tapping the row opens the passkey's **detail card** on its own screen."
  - Check 29 (line ~180): drop "chevron at the right, " and append *"(The chevron was removed afterwards, in #23.)"*. Keep its ✅.
  - Check 35 (line ~186): replace "a row's site, account and "Open details" as one actionable element" with "a row's site and account as one actionable element", and append the same #23 note. The passkey-trash note for check 35 belongs to task 11, not here.
  - `ROADMAP.md` 1b, the two-line-rows bullet (line ~15): keep the text and append "(The chevron was removed later, in #23.)", following the "(Since 1d …)" convention of the next bullet.
  - Do not touch any earlier spec.
  - Verify: `grep -n -i chevron README.md ROADMAP.md` shows only the two "#23" notes and the historical ROADMAP sentence. `git diff --stat` touches only `README.md` and `ROADMAP.md`. The gate passes (docs only, but run it to keep the branch green).
  - Commit `docs: drop the removed chevron from the README; note its removal in the roadmap`.
  - _Requirements: R8.2; AC 16_

- [x] 3. **The trash column, the time rules and the repository** (§4, T1–T3, M2, M13, M17). Depends on task 1.
  - `data/CredentialEntity.kt`: after `icon`, append `@ColumnInfo(name = "deleted_at") val deletedAt: Long? = null` with §4.1's KDoc.
  - `data/KeltKeyDatabase.kt`: rewrite the KDoc as §4.1 prints it ("…in favicon-display-name (`display_name`, `icon`) and in passkey-trash (`deleted_at`). Builds before the latter must be uninstalled first."). `version = 1` is unchanged.
  - New `data/Trash.kt`, exactly as §4.2 prints it: `TRASH_GRACE_MILLIS`, `FOREGROUND_TICK_MILLIS`, `CredentialEntity.inTrash`, `isExpired`, the sealed `Countdown` (`Days`, `Hours`, `UnderAnHour`) and `scheduledDeletion`. No `android.*` import.
  - `data/CredentialDao.kt`: add §4.3's `moveToTrash(id, now): Int` (`… AND deleted_at IS NULL`), `restore(id): Int` and `findInTrash(): List<CredentialEntity>`.
  - `data/CredentialRepository.kt`: add `moveToTrash`, `restore` and `purgeExpired(now): List<String>` as §4.3 prints them. `purgeExpired` filters in Kotlin with `isExpired` and calls the existing `delete` (T2). Extend the KDocs of `delete` ("Used for every deletion for good: …") and of `insertReplacing` ("— working, broken or in the trash (passkey-trash M12)").
  - `app/schemas/net.keltsch.keltkey.data.KeltKeyDatabase/1.json`: let the build regenerate it. Do not edit it by hand. The diff must show `` `deleted_at` INTEGER `` in `createSql`, the `deletedAt` field with affinity `INTEGER`, a changed `identityHash`, and still `"version": 1`.
  - New `app/src/test/java/net/keltsch/keltkey/data/TrashTest.kt` with exactly §11's cases:
    - `isExpired` at 30 days − 1 ms (false), at exactly 30 days (true) and at 30 days + 1 ms (true);
    - `scheduledDeletion` for `null` → null; `now = deletedAt + 1` → `Days(29)`; `now == deletedAt` → `Days(30)`; exactly 1 day left → `Days(1)`; 1 day − 1 ms → `Hours(23)`; exactly 1 hour → `Hours(1)`; 1 hour − 1 ms → `UnderAnHour`; 0 and negative left → `UnderAnHour`;
    - add one `inTrash` test on a constructed entity, with and without `deletedAt`.
  - Verify: the gate passes. `TrashTest` is green and the test-class count is baseline + 1. `git diff app/schemas` shows the column as described, at version 1.
  - Commit `feat: add the trash column, the 30-day rules and the trash queries`.
  - _Requirements: R1.1–R1.6, R3.3, R3.4, R6.2 (arithmetic), R8.1; AC 1, 15_

- [x] 4. **The purge and the provider's query phase** (§5.1, §5.3, §6.1, T4, T6, T7, M10, M11). Depends on task 3.
  - New `data/TrashPurge.kt`, exactly as §5.1 prints it:
    - `suspend fun run()` on `Dispatchers.IO` under a `Mutex`. It rethrows `CancellationException`, logs any other `Exception` at WARN ("Trash: purge failed; the next run retries") and never throws. On success it logs `Trash: purged <id8>, …` at INFO when anything was purged.
    - `fun runAsync()` launches `run()` on the injected scope. `clock` defaults to `System::currentTimeMillis`.
  - `AppContainer.kt`: add `val trashPurge: TrashPurge by lazy { TrashPurge(repository, appScope) }`. The `appScope` comment becomes "App-lifetime background work (favicon fetch, trash purge). …". Declare `trashPurge` after `appScope`, as `faviconService` is.
  - `provider/KeltKeyCredentialProviderService.kt`:
    - In `onBeginGetCredentialRequest`, the first statement inside `scope.launch { … }`, before its `try`, is §5.3's `runCatching { appContainer.trashPurge.runAsync() }.onFailure { Log.w(TAG, "Service: trash purge not started", it) }`, with its comment.
    - In `entriesFor`, insert `.filter { !it.inTrash }` with §6.1's comment directly after `findByRpId(rpId)` and before the `containsAlias` filter. Ghosts are hidden without a log line.
    - `onBeginCreateCredentialRequest` is unchanged.
  - Verify: the gate passes. `git diff` touches only the three files above. No new log line in `entriesFor`.
  - Commit `feat: purge expired trash and hide trashed passkeys from the system sheet`.
  - _Requirements: R3.1–R3.4, R3.6, R4.1; AC 8 (sheet half), 10 (provider trigger)_

- [x] 5. **Authenticator: exclusion, sign-in refusal, new rows** (§6.2, §6.3, T8, T9, M11, M12). Depends on task 3. It is independent of task 4.
  - New `authenticator/Exclusion.kt` with §6.3's `internal fun isExcluded(row: CredentialEntity?, rpId: String): Boolean` and its KDoc.
  - `authenticator/Authenticator.kt`:
    - In `generateRegistrationKey` (line ~106), replace `options.excludeCredentialIds.any { repository.findById(it)?.rpId == client.rpId }` with `options.excludeCredentialIds.any { isExcluded(repository.findById(it), client.rpId) }`.
    - In the `CredentialEntity(…)` of `completeRegistration` (line ~209), add `deletedAt = null, // a new passkey is never in the trash` after `icon = null`.
    - In `prepareAssertion`, the first statement inside `withContext`, before `requireScreenLock()`: §6.2's `if (row.inTrash) throw AuthenticatorException(Reason.CredentialNotFound, "credential ${row.credentialId.take(8)} is in the trash")`.
    - In `completeAssertion`, the first statements inside `withContext`, before the `sign()` block: re-read with `repository.findById(prepared.row.credentialId)` and throw `CredentialNotFound` ("… deleted or trashed during the prompt") if it is null or `inTrash`.
  - **No replacement code** (T9). `insertReplacing` already deletes the account's ghost after a successful registration. Do not add a ghost-specific delete anywhere.
  - New `app/src/test/java/net/keltsch/keltkey/authenticator/ExclusionTest.kt` with §11's cases: null row (false), other rpId (false), same rpId working (true), same rpId ghost (false), same rpId broken (true). Brokenness is not an entity property, so for the broken case build a working-shaped row and say in the test's comment that exclusion never consults the Keystore.
  - Verify: the gate passes. `ExclusionTest` is green and the test-class count is baseline + 2. `git diff` of `provider/GetPasskeyActivity.kt`, `provider/CreatePasskeyActivity.kt` and `data/CredentialRepository.kt` is empty for this task (their existing error paths carry the refusals).
  - Commit `feat: ignore trashed passkeys for exclusion and refuse to sign with them`.
  - _Requirements: R4.2–R4.4, R8.1; AC 8 (refusal), 9_

- [x] 6. **`BiometricAuth.confirm`** (§7.3, T12, M5). This is independent of tasks 3–5. Task 7 needs `UserConfirmed`.
  - `provider/BiometricAuth.kt`:
    - Extract today's body into a private `suspend fun <T> prompt(activity, title, subtitle, crypto: BiometricPrompt.CryptoObject?, success: (BiometricPrompt.AuthenticationResult) -> T): T`. It keeps the callback, the `cont.isActive` guards, the same `PromptInfo` (`BIOMETRIC_STRONG or DEVICE_CREDENTIAL`, no negative button) and `invokeOnCancellation { prompt.cancelAuthentication() }`. It calls `prompt.authenticate(info, crypto)` when `crypto != null` and `prompt.authenticate(info)` otherwise. An `AuthenticatorException` thrown by `success` resumes the continuation with that exception.
    - `authenticate(activity, crypto, title, subtitle): Signature` keeps its signature and parameter order. Its `success` is `result.cryptoObject?.signature ?: throw AuthenticatorException(Reason.Internal, "prompt returned no CryptoObject")`, so its behaviour is byte-for-byte the same.
    - Add `suspend fun confirm(activity: FragmentActivity, title: String, subtitle: String, credentialId: String): UserConfirmed` and the top-level `class UserConfirmed internal constructor(val credentialId: String)`, both with §7.3's KDocs. `reasonFor` stays shared and unchanged.
  - Update the object's KDoc so that it covers both the CryptoObject-bound prompt and the auth-only confirmation.
  - Verify: the gate passes. The existing callers (`GetPasskeyActivity`, `CreatePasskeyActivity`) compile unchanged (their diff is empty).
  - Commit `feat: add an auth-only biometric confirmation for deleting a passkey for good`.
  - _Requirements: R2.3_

- [x] 7. **The state/action table and the ViewModel's trash API** (§7.1, §7.4, T10, T12, M3–M6, M9, M14). Depends on tasks 3 and 6.
  - New `ui/credentials/PasskeyActions.kt`, exactly as §7.1 prints it: `PasskeyState` (with `isGhost` and `of(hasKey, deletedAt)`), `PasskeyAction`, `ButtonLook`, `CardButton`, `swipeEndToStart`, `swipeStartToEnd`, `cardButtons`, `requiresBiometric`, `canEditName`. No `android.*` and no Compose import.
  - `ui/credentials/CredentialListViewModel.kt`:
    - `CredentialItem` gains `val state: PasskeyState get() = PasskeyState.of(hasKey, entity.deletedAt)` and stays a plain class (G2).
    - The constructor gains `private val wallClock: () -> Long = System::currentTimeMillis` after `clock`. The existing `MainActivity` call stays valid.
    - Add `moveToTrash(entity)`, `restore(entity)`, `removeLeftover(entity)` and `deleteForGood(entity, confirmed: UserConfirmed)`, exactly as §7.4's table specifies. Each is `viewModelScope.launch(Dispatchers.IO)` with try/catch, uses the success and 0-row log lines of §7.4 and the failure verbs of G3. `removeLeftover` refuses (WARN) while `keyStore.containsAlias(alias)`. `deleteForGood` refuses (ERROR) when `confirmed.credentialId != entity.credentialId`. Logs carry the first 8 characters of the credential id only.
    - In `setDisplayName`, return early with `Log.w(TAG, "rename refused: passkey is in the trash")` when `entity.inTrash`, before `DisplayNameRules.resolve`.
    - **Keep `delete(entity)` for now.** `MainActivity` still calls it, and task 9 removes it together with its caller.
  - New `app/src/test/java/net/keltsch/keltkey/ui/credentials/PasskeyActionsTest.kt` with §11's cases:
    - `PasskeyState.of` for all four combinations;
    - both swipes and `cardButtons` (looks, actions and order) for each state;
    - `requiresBiometric` is true only for `DELETE_FOR_GOOD` with a key;
    - for every state, every swipe action needs no biometrics given that state's `hasKey`;
    - the ghost's *Delete now* needs biometrics and the broken ghost's does not;
    - `canEditName` is false exactly for the two ghost states.
  - Verify: the gate passes. `PasskeyActionsTest` is green and the test-class count is baseline + 3.
  - Commit `feat: one table of trash actions per passkey state, and the view model's trash operations`.
  - _Requirements: R2.1, R2.3–R2.6, R8.1; AC 15_

- [x] 8. **Countdown text and the *Deleted* pill explanations** (§8.2 `PillExplanation`, §8.3, T16). Depends on task 3.
  - `res/values/strings.xml`, in the credential-list block: add `deleted_pill`, `explain_deleted`, `explain_deleted_broken`, `countdown_under_an_hour` and the plurals `countdown_days` and `countdown_hours`, with §8.3's texts. Do **not** add the other §8.3 strings yet; tasks 9 and 10 add them with their readers.
  - New `ui/credentials/TrashText.kt`: `@Composable fun countdownText(c: Countdown): String`, exactly as §8.3 prints it (`pluralStringResource` / `stringResource`).
  - `ui/credentials/PillExplanation.kt`:
    - Add the constructor property `takesCountdown: Boolean = false` with its KDoc, the entries `DELETED` and `DELETED_BROKEN` (`takesCountdown = true`, both titled `R.string.deleted_pill`), and the companion `fun ofTrash(hasKey: Boolean)` with §8.2's KDoc.
    - The class KDoc "The six pill states" becomes "The eight pill states".
  - `app/src/test/java/net/keltsch/keltkey/ui/credentials/PillExplanationTest.kt`:
    - Rename `thereAreSixStatesWithSixDistinctTexts` to `thereAreEightStatesWithEightDistinctTexts`, asserting 8.
    - Add tests: `ofTrash(true) == DELETED` and `ofTrash(false) == DELETED_BROKEN`; `takesCountdown` holds exactly for those two; the two share their title.
  - Verify: the gate passes. Lint reports no `UnusedResources` for the new strings: `PillExplanation` and `TrashText` reference all of them. `PillExplanationTest` is green.
  - Commit `feat: countdown wording and the Deleted pill's explanations`.
  - _Requirements: R6.2, R6.3; AC 11 (wording), 15_

- [x] 9. **Dispatcher, foreground loop and the detail screen** (§5.2, §7.2, §8.2, §8.4, T5, T11, T15, T16, T17, M4–M6, M8, M9, M14). Depends on tasks 4, 6, 7 and 8.
  - **Icons.** Download `restore_from_trash` and `delete_forever` from `https://fonts.gstatic.com/s/i/short-term/release/materialsymbolsoutlined/<name>/default/24px.xml` into `app/src/main/res/drawable/ic_<name>.xml` (`curl -fsSL -o …`). Keep each file verbatim, except: remove the `android:tint="?attr/colorControlNormal"` attribute, and put §8.4's licence comment (`<!-- Material Symbols Outlined "<name>" by Google (https://fonts.google.com/icons), Apache License 2.0. -->`) as the first line. Neither file is auto-mirrored. If the download fails, call send_message with severity "warning" and wait for the maintainer. Never hand-draw a substitute, and never add `material-icons-extended`.
  - **Strings.** Add `restore`, `delete_now`, `prompt_delete_title`, `label_scheduled_deletion` and `scheduled_deletion_none` (§8.3). Remove `delete_title` and `delete_confirm`. Keep `delete` and `cancel`; `DisplayNameDialog` still uses `cancel`.
  - **`ui/MainActivity.kt`.**
    - Extend `androidx.fragment.app.FragmentActivity` instead of `ComponentActivity`.
    - Add `private var now by mutableLongStateOf(System.currentTimeMillis())` and `private var confirming: Job? = null`.
    - After `setContent`, add §5.2's `lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { now = System.currentTimeMillis(); container.trashPurge.run(); delay(FOREGROUND_TICK_MILLIS) } } }`.
    - In the list branch, compute `val shownNow = remember(items, now) { System.currentTimeMillis() }` with G2's comment.
    - Call `CredentialsRoute(items, now = shownNow, onAction = { item, action -> perform(vm, item, action) }, onRename = …, onRefreshIcon = …, refreshing = …, onOpenSetup = …)`.
    - Add `perform` and `confirmThenDelete`, exactly as §7.2 prints them. This includes the one-prompt guard, the `AuthenticatorException` → `ProviderErrors.log("MainActivity", e)` path, the `CancellationException` rethrow (`kotlinx.coroutines.CancellationException`), and the generic `Exception` → `ProviderErrors.log` path with `Reason.Internal, "delete-now prompt failed"`. The title is `getString(R.string.prompt_delete_title, entity.displayName)`; the subtitle is `entity.displayUser(getString(R.string.unnamed_account))`.
  - **`ui/credentials/CredentialListViewModel.kt`.** Remove `delete(entity)`; no caller is left.
  - **`ui/credentials/CredentialsRoute.kt`.**
    - `onDelete` is replaced by `now: Long` and `onAction: (CredentialItem, PasskeyAction) -> Unit` (parameter order as §8.2 prints it).
    - Pass `now` and `onAction = { onAction(selected, it) }` to the detail screen. `CredentialListScreen` is **not** changed in this task; task 10 wires it.
    - Rewrite the vanish-effect comment to §8.2's three-routes wording. The effect's code and its "must never gain a hasKey clause" sentence stay unchanged.
  - **`ui/credentials/CredentialDetailScreen.kt`.**
    - The signature becomes `(item, now, onBack, onAction: (PasskeyAction) -> Unit, onRename, refreshing, onRefreshIcon)`. Add `val passkeyState = item.state` and `val countdownWords = scheduledDeletion(item.entity.deletedAt, now)?.let { countdownText(it) }`.
    - **Top bar:** `cardButtons(passkeyState).forEach { b -> IconButton(onClick = { onAction(b.action); if (b.action == PasskeyAction.MOVE_TO_TRASH) onBack() }) { TopBarIcon(b.look) } }`. The private `TopBarIcon` maps the looks as follows. `DELETE` is today's `Icons.Filled.Delete` with `colorScheme.error`; keep the existing tint comment. `RESTORE` is `ic_restore_from_trash` with `R.string.restore` and the default tint. `DELETE_NOW` is `ic_delete_forever` with `R.string.delete_now` and `colorScheme.error`.
    - **Remove** `confirmDelete`, the `AlertDialog` and its comment.
    - **Header:** pass `HeaderTrailing.Edit { editing = true }` if `canEditName(passkeyState)`, else `HeaderTrailing.None`. Show the `DisplayNameDialog` only `if (editing && canEditName(passkeyState))`. `iconAction` is unchanged (it is governed by `hasKey`, G1e-M8).
    - **Pills** gain `countdownWords: String?`. After the attested pill, `if (countdownWords != null)` add an `AssistChip` labelled `deleted_pill`: default colours, `minimumInteractiveComponentSize()`, a `pill_a11y` description with `mergeDescendants`, and `onClick = { onExplain(PillExplanation.ofTrash(item.hasKey)) }`.
    - **Explanation dialog:** implement the body as G1 specifies.
    - **`PropertyTable`** gains `countdownWords`, plus a last row `label_scheduled_deletion` → `countdownWords ?: stringResource(R.string.scheduled_deletion_none)`. Its KDoc "The five properties" becomes "The six properties".
    - The screen KDoc's last sentence becomes "The top bar's actions follow the passkey's state (`cardButtons`)."
  - Verify:
    - The gate passes, with no Kotlin warning and no `UnusedResources`. `grep -rn "delete_title\|delete_confirm\|confirmDelete\|AlertDialog(" app/src/main` finds nothing. `grep -rn "Snackbar\|Toast" app/src/main` finds nothing (R7.1).
    - Read `perform` against §7.2: `requiresBiometric` is consulted only there, and `deleteForGood` is reached only after `BiometricAuth.confirm` returned.
    - The two drawables differ from the downloaded originals only by the removed `android:tint` attribute and the added comment line.
  - Commit `feat: trash, restore and delete-now actions on the detail screen; purge while the app is in the foreground`.
  - _Requirements: R2.1–R2.7, R3.2, R3.5, R6.1, R6.3–R6.6, R7.1, R7.2; AC 3, 6, 7 (detail half), 10, 11, 14_

- [x] 10. **The list row: swipes, ghost dimming, marker, TalkBack** (§8.1, T13, T14, M3, M7, M20). Depends on task 9.
  - **Icon.** Download `auto_delete` into `app/src/main/res/drawable/ic_auto_delete.xml`, with the same procedure and failure rule as task 9.
  - **String.** Add `ghost_row_a11y` (§8.3).
  - **`ui/credentials/CredentialHeader.kt`.** On the name line, replace `Modifier.semantics(mergeDescendants = true) { contentDescription = nameForA11y }` (line ~318) with `Modifier.clearAndSetSemantics { contentDescription = nameForA11y }`, with §8.1's comment. Nothing else in the file changes. Remove the `semantics` import only if it is now unused; `RefreshBadge` at line ~273 still uses it.
  - **`ui/credentials/CredentialListScreen.kt`.**
    - `CredentialListScreen` gains `now: Long` and `onAction: (CredentialItem, PasskeyAction) -> Unit` and calls `CredentialRow(item, now, onOpen = { onOpen(item) }, onAction = { onAction(item, it) })` inside the existing keyed `items(…)`.
    - Replace `CredentialRow` with §8.1's version: `GHOST_ALPHA = 0.6f`; the `rememberUpdatedState` trio; `rememberSwipeToDismissBoxState()` with no arguments; `SwipeToDismissBox` with both enable flags, `gesturesEnabled` and §8.1's `onDismiss`; `Card` → outer `Row` carrying `semantics { customActions = a11yActions }`, `clickable(onClick = onOpen)` and the padding; the header with `Modifier.weight(1f)` and `alpha(GHOST_ALPHA)` only for a ghost; and the `auto_delete` icon at full opacity with `ghostWords` as its description.
    - Add the private `actionLabel` and `RowScope.SwipeBackground` as §8.1 prints them.
    - Rewrite the `CredentialRow` KDoc as §8.1's last bullet says.
    - Non-ghost rows must keep today's geometry.
  - **`ui/credentials/CredentialsRoute.kt`.** Pass `now` and `onAction` to `CredentialListScreen`.
  - Verify:
    - The gate passes, with no `ExperimentalMaterial3Api` opt-in added for the swipe API (§13.1) and no deprecation warning from `rememberSwipeToDismissBoxState`. Expect a lint `VectorPath` warning for `ic_auto_delete.xml`; record it.
    - `grep -n "mergeDescendants" app/src/main/java/net/keltsch/keltkey/ui/credentials/CredentialHeader.kt` now finds only the `RefreshBadge` line.
    - Read `CredentialRow` against §8.1: `onAction` is reached only from the post-reset `finally` and from the custom actions, both taken from `swipeEndToStart` / `swipeStartToEnd`, with no state rule written inline.
  - Commit `feat: swipe to trash and restore in the passkey list; dimmed ghost rows with an auto-delete mark`.
  - _Requirements: R2.1 (swipes), R5.1–R5.6; AC 2, 4, 5, 7 (swipe half), 12, 13_

- [x] 11. **Trash documentation** (§12, M17, M16). Depends on task 10.
  - `README.md`:
    - Feature description: replace "Deleting a passkey is the detail screen's delete action in the top bar, with its confirmation." and the "a **red** delete action at the right" wording with §12's trash paragraph.
    - Check 34: append *"(Superseded by the trash, checks 52–65: there is no confirmation any more.)"* and keep its ✅.
    - Check 35: append *"(For broken and attested rows this holds from the passkey trash on, which merges the name line into the row, §8.1; see also check 63.)"*.
    - Upgrade note (line 59): name goal **1f** as §12 prints it.
    - Checks header paragraph (line ~146): add "Checks 52–65 for the passkey trash (details in the [passkey trash device test](.kiro/specs/passkey-trash/device-test.md)) have not been run yet."
    - Checks 52–65: add one line each, all ⬜, with titles matching `device-test.md`.
    - *License*: add §12's Material Symbols licence line naming the three drawables.
  - `ROADMAP.md`: add item ◩ **1f. Passkey trash** after 1e, in §12's wording, with "52–65 have not been run yet". Do not rewrite earlier items.
  - Verify: the gate passes. README checks run 1–65 without gaps, and 52–65 are all ⬜. Every title of checks 52–65 matches `device-test.md`. `git diff --stat` touches only `README.md` and `ROADMAP.md`.
  - Commit `docs: describe the passkey trash; device checks 52-65`.
  - _Requirements: R8.3; AC 16_

- [x] 12. **Final gate and diff review** (no code change). Depends on tasks 2–11.
  - Run the gate from clean: `./gradlew --no-daemon clean assembleDebug testDebugUnitTest lintDebug` (same exports). Compare the counts with task 1's baseline: test classes + 3 (`TrashTest`, `ExclusionTest`, `PasskeyActionsTest`), more tests, 0 lint errors, and new warnings limited to the recorded ones.
  - Review `git diff main...HEAD`:
    - The §3 "not changed" files and the earlier spec folders have an empty diff.
    - `gradle/libs.versions.toml`, `app/build.gradle.kts`, `versionCode` and `version = 1` are unchanged (R7.2, M17).
    - No `Snackbar`, `Toast` or `AlertDialog` for deletion exists (R7.1, AC 14).
    - `.kiro/specs/passkey-trash/` holds exactly the four files.
    - Nothing under `.agents/` is tracked.
    - Chevron cleanup and trash docs are separate commits (AC 16).
  - Tick every task in this file and mirror it to `.agents/pipeline/tasks.md`. Commit the ticked `tasks.md` (`docs: tick the passkey trash tasks`).
  - Hand over to the maintainer with [device-test.md](device-test.md) for checks 52–65, and claim nothing as device-verified.
  - _Requirements: R7.1, R7.2, R8.5; AC 1, 14, 15, 16_

## Tasks: the Recently deleted section (M21–M26, T14, T18–T21)

The maintainer's device run showed that a ghost staying in its place looks as if the left swipe did nothing. Ghosts therefore move to a collapsible **Recently deleted (N)** section below the main list, and a ghost's swipe towards the start becomes *Delete now*. **UI and pure logic only** (M26): `data/`, `1.json`, the DAO, the repository, `CredentialListViewModel.kt`, `MainActivity.kt`, `provider/BiometricAuth.kt`, `CredentialHeader.kt`, `CredentialDetailScreen.kt` and `CredentialListOrder.kt` keep an empty diff in tasks 13–18. The conventions above apply unchanged (gate, lint rules, test style, no device claims). The mirror of this file for tasks 13–18 is `/projects/sandbox/keltkey/.agents/pipeline-section/tasks.md`; the implementation plan is `/projects/sandbox/keltkey/.agents/pipeline-section/plan.md`. Strings are added in the task that reads them (the `UnusedResources` rule above), so there is no resources-only task. Main code paths below are under `/projects/sandbox/keltkey/app/src/main/java/net/keltsch/keltkey/`, test paths under `/projects/sandbox/keltkey/app/src/test/java/net/keltsch/keltkey/`.

- [x] 13. **Pure section rules and their JVM tests** (§8.1 *Section rules*, T19, M21, M22, M24, T18). Independent of the UI; nothing reads the new file yet.
  - New `/projects/sandbox/keltkey/app/src/main/java/net/keltsch/keltkey/ui/credentials/CredentialListSections.kt`, exactly as §8.1 prints it: `class ListSections` (`main`, `recentlyDeleted`, `noPasskeysOutsideTrash`, `showsTrash`, `trashCount`, `nothingMatches`), `listSections(sorted, query)`, `recentlyDeletedOrder`, `isSearchActive`, `trashSectionExpanded`, `trashHeaderToggles`. The partition reads `it.state.isGhost`; filtering reuses `filterByQuery` and `searchKey` from `CredentialListOrder.kt`, which is not edited. No `android.*` import.
  - New `/projects/sandbox/keltkey/app/src/test/java/net/keltsch/keltkey/ui/credentials/CredentialListSectionsTest.kt` with §11's cases, in the style of `CredentialListOrderTest` (its `item(…)` helper extended by `deletedAt: Long? = null` and `hasKey: Boolean = true`).
  - First, before any edit, run the gate on the unchanged branch and record the baseline in `/projects/sandbox/keltkey/.agents/pipeline-section/baseline.md`: test classes, tests, lint errors and warnings (from `app/build/test-results/testDebugUnitTest/*.xml` and `app/build/reports/lint-results-debug.*`).
  - Verify: `./gradlew --no-daemon testDebugUnitTest --tests 'net.keltsch.keltkey.ui.credentials.CredentialListSectionsTest'` passes; then the gate passes with no new lint warning.
  - Commit `feat: pure rules for the Recently deleted section`.
  - _Requirements: R5.1–R5.4, R5.7–R5.10, R8.1; AC 15_

- [x] 14. **Ghost swipe towards the start = Delete now, with snap-back and the card's biometric path** (§7.1, §7.2, §8.1 *Row*, T14, M3, M5, M25). Independent of task 13.
  - `/projects/sandbox/keltkey/app/src/main/java/net/keltsch/keltkey/ui/credentials/PasskeyActions.kt`: `swipeEndToStart` as §7.1 prints it — return type `PasskeyAction` (non-null), `DELETE_FOR_GOOD` for broken, ghost and broken ghost.
  - `/projects/sandbox/keltkey/app/src/main/java/net/keltsch/keltkey/ui/credentials/CredentialListScreen.kt`, `CredentialRow`: drop the `enableDismissFromEndToStart` and `gesturesEnabled` arguments (their default `true` now always holds; a `!= null` check on a non-null value would be a compiler warning) with §8.1's one-line comment; replace the `onDismiss` comment with §8.1's. The ghost's swipe springs back and then dispatches `DELETE_FOR_GOOD` to `MainActivity.perform` (task 19 limits the snap-back to this swipe), whose `requiresBiometric` → `confirmThenDelete` → `BiometricAuth.confirm` → `deleteForGood` path (and `removeLeftover` for a broken ghost) is reused as is. Rewrite the `CredentialRow` KDoc as §8.1's bullet says.
  - `/projects/sandbox/keltkey/app/src/test/java/net/keltsch/keltkey/ui/credentials/PasskeyActionsTest.kt`: the swipe-towards-the-start test expects `DELETE_FOR_GOOD` for `BROKEN`, `GHOST`, `BROKEN_GHOST` (rename it to say so); replace `noSwipeEverRequiresBiometrics` by tests that exactly the ghost's swipe towards the start requires biometrics, the broken ghost's does not, and no swipe towards the end does.
  - Verify: `./gradlew --no-daemon testDebugUnitTest --tests 'net.keltsch.keltkey.ui.credentials.PasskeyActionsTest'` passes; the gate passes with no Kotlin warning. `git diff` of `ui/MainActivity.kt`, `provider/BiometricAuth.kt` and `ui/credentials/CredentialListViewModel.kt` is empty.
  - Commit `feat: swipe a passkey in the trash towards the start to delete it now`.
  - _Requirements: R2.1, R2.3, R2.4, R2.8, R2.9, R8.1; AC 6, 7_

- [x] 15. **Row accessibility actions from the table** (§7.1 `listRowActions`, §8.1 `lookLabel`, T20, M20). Depends on task 14.
  - `PasskeyActions.kt`: add `listRowActions(state)` and the private `lookOf` exactly as §7.1 prints them.
  - `CredentialListScreen.kt`, `CredentialRow`: `a11yActions` from `listRowActions(item.state)` with `lookLabel(b.look)`; replace `actionLabel` by §8.1's `lookLabel` (`DELETE` → `delete`, `RESTORE` → `restore`, `DELETE_NOW` → the existing `delete_now`).
  - `PasskeyActionsTest.kt`: `listRowActions` per state (working `[DELETE/MOVE_TO_TRASH]`, broken `[DELETE/DELETE_FOR_GOOD]`, ghost `[RESTORE/RESTORE, DELETE_NOW/DELETE_FOR_GOOD]`, broken ghost `[DELETE_NOW/DELETE_FOR_GOOD]`); its actions are exactly `listOfNotNull(swipeStartToEnd, swipeEndToStart)`; it equals `cardButtons(state)` for every state.
  - Verify: `PasskeyActionsTest` passes; the gate passes with no new lint warning and no Kotlin warning (`actionLabel` is gone).
  - Commit `feat: the passkey row's accessibility actions follow the action table, with Delete now for passkeys in the trash`.
  - _Requirements: R5.14, R8.1; AC 12_

- [x] 16. **Route state and the Recently deleted section with collapse** (§8.1 *Route*, *Screen*, *Header*, §8.3, T18, T19, T21, M21–M23). Depends on task 13; follows task 15 because both edit `CredentialListScreen.kt`. `CredentialListViewModel.kt` is not changed (T19): sorting and search already run in the route, and its trash API already serves the swipe.
  - `/projects/sandbox/keltkey/app/src/main/res/values/strings.xml`, in the passkey-trash block: add `recently_deleted_header`, `section_collapsed`, `section_expanded`, `section_show`, `section_hide` with §8.3's texts.
  - `/projects/sandbox/keltkey/app/src/main/java/net/keltsch/keltkey/ui/credentials/CredentialsRoute.kt`: add `trashExpanded` (`rememberSaveable`, `false`) with §8.1's comment; replace `visible` by `sections = remember(sorted, query) { listSections(sorted.orEmpty(), query) }`; pass `sections`, `trashExpanded = trashSectionExpanded(trashExpanded, query)`, `trashToggles = trashHeaderToggles(query)` and `onToggleTrash = { trashExpanded = !trashExpanded }`. The vanish effect, `BackHandler` and the detail branch are unchanged.
  - `CredentialListScreen.kt`: `visible` → `sections: ListSections` plus `trashExpanded`, `trashToggles`, `onToggleTrash`; the `else` branch shows `search_no_match` when `sections.nothingMatches`, otherwise §8.1's `LazyColumn` (empty-text item, main rows, header item, expanded ghost rows; keys `EMPTY_KEY`, `TRASH_HEADER_KEY`, credential ids); add the private `RecentlyDeletedHeader` exactly as §8.1 prints it (`heightIn(min = 48.dp)`, conditional `clickable(onClickLabel = …)`, `semantics(mergeDescendants = true) { heading(); stateDescription }`, `KeyboardArrowDown` / `KeyboardArrowUp` from `material-icons-core`). The spinner and the full-screen `items.isEmpty()` branch are unchanged. Add imports only as needed and remove none still in use.
  - Verify: the gate passes with no new lint warning (in particular no `UnusedResources` for the five strings), no Kotlin warning and no new opt-in. Read the screen against §8.1: it renders `ListSections` and contains no state or order rule of its own.
  - Commit `feat: move passkeys in the trash to a collapsible Recently deleted section`.
  - _Requirements: R5.1–R5.10, R5.16, R7.3; AC 2, 4, 17, 18, 19, 20_

- [x] 17. **README: the trash text and checks 52–65** (§12). Depends on task 16.
  - `/projects/sandbox/keltkey/README.md` feature bullet on the trash (line ~98): rewrite with §12's wording — the passkey leaves the list for a **Recently deleted (N)** section below it, collapsed until its header is tapped, most recently deleted first, covered by the search; swiping it towards the end there or *Restore* undoes it; swiping it towards the start there or *Delete now* on its card deletes it for good after a fingerprint or screen-lock confirmation; a broken passkey is removed at once, in the section too. Keep the rest of the bullet.
  - Checks 53, 55, 56, 62, 63, 64 and 65 (lines ~205–217): rewrite each one-liner to mirror the updated `device-test.md` (section header and collapse in 53; restore into the main list and search in 55; swipe *Delete now* with snap-back in 56; the broken ghost's left swipe in 62; header heading/state and the "Delete now" action in 63; RTL incl. the header in 64; the header in 65). Keep 52, 54, 57–61 in substance, all ⬜ with *Not run yet.* Titles must match `device-test.md`.
  - Verify: README checks still run 1–65 without gaps; every title of 52–65 matches `device-test.md`; `git diff --stat` touches only `README.md`; the gate passes.
  - Commit `docs: describe the Recently deleted section; update device checks 52-65`.
  - _Requirements: R8.3; AC 16_

- [x] 18. **ROADMAP 1f, final gate and diff review.** Depends on tasks 13–17.
  - `/projects/sandbox/keltkey/ROADMAP.md` entry 1f (line ~37): first bullet — the trashed passkey leaves the list for a collapsible **Recently deleted (N)** section below it (collapsed by default, most recently deleted first), shown there as a dimmed **ghost** with an `auto_delete` mark; second bullet — *Delete now* on a ghost's card, or a swipe towards the start in the section, deletes it for good after a fingerprint or screen-lock confirmation. Keep "52–65 have not been run yet". Commit `docs: the Recently deleted section in roadmap entry 1f`.
  - Run the gate from clean: `./gradlew --no-daemon clean assembleDebug testDebugUnitTest lintDebug`. Compare with task 13's baseline: test classes + 1 (`CredentialListSectionsTest`), 0 lint errors, no new lint warning.
  - Review `git diff 4dcbb3c..HEAD`: only the files named in tasks 13–18 and the spec folder changed; `data/`, `app/schemas/`, `CredentialListViewModel.kt`, `MainActivity.kt`, `BiometricAuth.kt`, `CredentialHeader.kt`, `CredentialDetailScreen.kt`, `CredentialListOrder.kt` are unchanged (M26); nothing under `.agents/` is tracked.
  - Tick tasks 13–18 here, copy this file to `/projects/sandbox/keltkey/.agents/pipeline-section/tasks.md`, and commit the ticked `tasks.md` (`docs: tick the Recently deleted section tasks`).
  - Hand over to the maintainer with `device-test.md` checks 53, 55, 56, 62–65 and the flagged default T18; claim nothing as device-verified.
  - _Requirements: R7.2, R7.3, R8.3, R8.5; AC 15, 20_

- [x] 19. **Only the biometric swipe springs back** (§7.1 `swipeSnapsBack`, §8.1 *Row*, T14, T21, M25, M27). Depends on tasks 13–18.
  - `PasskeyActions.kt`: add `swipeSnapsBack(action, hasKey)` as §7.1 prints it. `CredentialListSections.kt`: add `rowKey(item)` as §8.1 prints it.
  - `CredentialListScreen.kt`: both `items(…)` use `key = ::rowKey`; `CredentialRow` gains `currentHasKey` and §8.1's `onDismiss` (reset-then-act only when `swipeSnapsBack`, otherwise act at once and leave the row dismissed); KDoc as §8.1's bullet says.
  - Tests: `PasskeyActionsTest` — snap-back exactly for the ghost's swipe towards the start, never towards the end, equal to `requiresBiometric`; `CredentialListSectionsTest` — `rowKey` differs between the parts and never equals the other list keys.
  - Docs: device checks 53, 55, 61, 62 (the row slides out and does not jump back) and 56 (snap-back unchanged), in `device-test.md` and `README.md`.
  - Verify: the gate passes with no new lint or Kotlin warning.
  - Commit `fix: only the biometric swipe springs back; other swipes slide the row out`.
  - _Requirements: R2.8, R2.10, R2.11, R8.1; AC 2, 4, 6, 7_

- [x] 20. **A swiped row acts once and never flaps between the parts** (§7.1, §8.1 *Row*, T22, M27). Depends on task 19.
  - `PasskeyActions.kt`: add `SwipeDispatch` (`claim`, `release`).
  - `CredentialListScreen.kt`: `CredentialRow` holds `SwipeToDismissBoxState(Settled, SwipeToDismissBoxDefaults.positionalThreshold)` in a plain `remember` instead of `rememberSwipeToDismissBoxState()`, and a remembered `SwipeDispatch`; `onDismiss` acts only if `dispatch.claim()`, and the biometric swipe calls `dispatch.release()` once the row is back at rest. The snap-back rule (`swipeSnapsBack`) is unchanged.
  - Tests: `PasskeyActionsTest` — a dismissal dispatches once, again after `release`, independently per row; `CredentialListSectionsTest` — row keys unique across both parts, a passkey in exactly one part, the count equal to the section's rows.
  - Docs: device check 66 in `device-test.md` and `README.md`, with the finding; the maintainer's results for checks 52–65; ROADMAP 1f's verification sentence.
  - Verify: the gate passes with no new lint or Kotlin warning.
  - _Requirements: R2.12, R8.1, R8.3, R8.4; AC 21_

- [x] 21. **The *Delete now* swipe holds its row out while the prompt is open** (§7.1, §7.2, §7.4, §8.1 *Row*, T14, T23, M28). Depends on task 20.
  - `PasskeyActions.kt`: `swipeSnapsBack` becomes `swipeHeldDuringPrompt`; add `PromptOutcome`, `RowAfterPrompt`, `rowAfterPrompt`, `deleteNowMarksAfter`, `deleteNowMarksListed` as §7.1 prints them.
  - `CredentialListViewModel.kt`: the private *Delete now* marks with `deleteNowStarted`, `deleteNowEnded`, `forgetGoneDeleteNows`, `awaitDeleteNowEnded` (§7.4); `deleteForGood` clears the mark when it refuses or fails; `deleteForGood` and `removeLeftover` log `already gone` when `repository.delete` returns 0. `CredentialRepository.delete` returns `deleteById`'s row count.
  - `MainActivity.kt`: `confirmThenDelete` as §7.2 prints it; `LaunchedEffect(items)` calls `forgetGoneDeleteNows`; `awaitDeleteNowEnded` goes through `CredentialsRoute` and `CredentialListScreen` to `CredentialRow`, whose held swipe acts at once, waits for the mark to end, then resets and releases its `SwipeDispatch` (§8.1). The swipe state stays a plain `remember` (T22).
  - Tests: `PasskeyActionsTest` — held exactly when the prompt opens, never towards the end; the outcome-to-row mapping; the marks cleared on an error and when the passkey is no longer listed, kept on success until then and on an unrecognised finger.
  - Docs: M28 and T23 in the decision log; R2.8, R8.1, R8.4 and AC 6; device check 56 rewritten and reopened in `device-test.md` and `README.md`; ROADMAP 1f's verification sentence.
  - Verify: the gate passes with no new lint or Kotlin warning.
  - Commits `fix: a ghost's Delete now swipe stays swiped out while the prompt is open; deletions of a passkey already gone log it` and `docs: the Delete now swipe holds its row out; device check 56 reopened`.
  - _Requirements: R2.3, R2.8, R2.9, R8.1, R8.3, R8.4; AC 6_
