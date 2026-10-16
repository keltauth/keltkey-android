# KeltKey — Design: passkey trash (soft delete with a 30-day grace period)

Related: [requirements](requirements.md) · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [on-device passkeys](../on-device-passkeys/requirements.md) ("G1-R*n*") · [passkey-list polish design](../passkey-list-polish/design.md) ("G1b §*n*", decisions "G1b-M*n*"/"G1b-D*n*") · [site icon and display name design](../favicon-display-name/design.md) ("G1d-D*n*") · [manual favicon refresh design](../favicon-manual-refresh/design.md) ("G1e-M*n*"/"G1e-T*n*")

**Citation style.** This spec's maintainer decisions are **M1–M28**, its technical decisions **T1–T23**. Decisions of earlier specs are always qualified (`G1b-M15`, `G1d-D5`). A bare `M9` in an existing source comment belongs to the spec that wrote it and is left as it is.

## 0. Decision log (authority)

### 0.1 Maintainer decisions (settled)

| # | Decision | Overrules |
|---|---|---|
| M1 | **Deleting a working passkey moves it to a trash** instead of destroying it: a nullable `deleted_at` timestamp marks it as a **ghost**, its Keystore key stays. The ghost leaves the main list for the **Recently deleted** section (M21), is found by the search and opens its detail screen on a tap. | **G1-R12.2** (a confirmed delete removes key and metadata at once) |
| M2 | **Grace period: fixed 30 days** from `deleted_at`, not configurable. | — |
| M3 | **Swipe gestures on list rows.** End-to-start ("left"): a working passkey becomes a ghost (and moves to the Recently deleted section); a broken passkey is deleted for good without biometrics; a ghost is deleted now **with the biometric prompt** (M5, M25); a broken ghost is deleted now without biometrics. Start-to-end ("right"): restores a ghost (back to the main list); does nothing on any other state. List and card are symmetric: a ghost offers *Restore* and *Delete now* in both. | **G1b-D13** and **G1b-M14** (the list row has no delete affordance; the detail top bar is the whole delete path); **G1b-M15 (a)** (swipe deferred) and **(c)** (the confirmation applies on the swipe path) |
| M4 | **No confirmation dialog for any deletion.** The trash is the undo. *Delete now* on a ghost whose key exists asks for biometrics instead of an OK button. | **G1b-M15 (b)** (confirmation kept for every deletion, broken ones included, and "delete-then-undo via a snackbar" as the pattern for dropping it); **G1b-D13**'s confirmation dialog; **G1-R12.2** ("and confirms") |
| M5 | **Biometric rule: deleting a working key for good requires biometrics; removing a broken key's leftover entry does not.** *Delete now* on a ghost with a key — from the card or by the row's swipe end-to-start — uses the same authenticator kind as creation (`BIOMETRIC_STRONG or DEVICE_CREDENTIAL`), auth-only, titled "Delete passkey for <name> for good"; cancel or failure leaves the ghost unchanged. Broken passkeys and broken ghosts are deleted without a prompt (without a screen lock every key is broken anyway). | — |
| M6 | **Detail top-bar actions per state:** working → *Delete* (existing red `Icons.Filled.Delete`) → ghost, back to the list; broken → *Delete* → deleted for good, back to the list; ghost → *Restore* (`restore_from_trash`) and *Delete now* (`delete_forever`); broken ghost → only *Delete now*. | — |
| M7 | **Ghost list row** (in the Recently deleted section): row content at **60 % opacity**, struck through if broken, an `auto_delete` icon at **full opacity** at the row's end, **no countdown** in the list. The relocation, not the row's look, makes the deletion visible. | — |
| M8 | **Ghost detail card:** a *Deleted* pill is the card's only visual ghost cue — the header is **not** dimmed and carries no icon. The pill explains itself in one sentence: ghost "Will be deleted for good in N days. Restore it to keep it."; broken ghost "Will be removed in N days.". A new table row `Scheduled deletion:` reads `none` for non-ghosts and a relative time for ghosts (`in 29 days`), self-implemented with plurals resources: ≥ 1 day → whole days, < 1 day → whole hours, < 1 hour → `in less than an hour`. | **G1b-M13 / G1b-M16** count of pill explanations (six; now eight) |
| M9 | **A broken ghost lives out its 30 days** like any ghost (it is not removed early), shows a date in `Scheduled deletion:`, and has **no** restore: no swipe right, no *Restore* button. | — |
| M10 | **Final purge without a background scheduler:** at app start, at return to the foreground, by a foreground scheduler while the app is open, and in the credential provider service. It removes every expired ghost, broken or not, without biometrics, Keystore key first, then row, both steps idempotent. | — |
| M11 | **Ghosts are never offered in the system passkey sheet**, independently of whether a purge has run; the sign-in re-checks the trash state before signing and refuses a ghost. | — |
| M12 | **Re-registering an account with a ghost (option b):** the ghost is ignored by KeltKey's "already holds a passkey for this account" check (the *exclude credentials* match). After the new passkey is created **successfully**, the account's ghost is deleted for good; if creation fails or is cancelled, the ghost survives. The creation's prompt covers it; no extra prompt. | — |
| M13 | **Restore clears `deleted_at` entirely**; a later deletion starts a fresh 30 days. | — |
| M14 | **On a ghost's detail card the display name cannot be edited.** If the ghost is purged while its card is open, the app returns to the list. | **G1d-D5** (the pencil on every detail header), for ghosts only |
| M15 | **No Snackbar** anywhere in this feature. | — |
| M16 | **Icons:** `restore_from_trash`, `delete_forever` and `auto_delete` are copied from **Material Symbols Outlined** as vector drawables; `material-icons-extended` is not added. | — |
| M17 | **Schema:** no migration, no version bump; version 1 is redefined in place, and the README's upgrade note names this goal. | — |
| M18 | **JVM unit tests** for the extracted pure logic; no instrumented or Compose UI tests. | — |
| M19 | **Chevron documentation cleanup** (PR #23 removed the chevron) is its own task. | — |
| M20 | **Accessibility:** a ghost row's TalkBack sentence gains "deleted, will be removed in N days"; swipe actions are also custom accessibility actions — working and broken rows "Delete", a ghost "Restore" and "Delete now", a broken ghost "Delete now"; `SwipeToDismissBox` with start/end semantics so RTL mirrors. | — |
| M21 | **Recently deleted section** below the main list, holding every ghost (working and broken ghosts). It is shown only if at least one ghost is shown after search filtering. The search applies to both parts. With no passkey outside the trash, the existing empty-list text stays at the top and the section follows below it. | — |
| M22 | **Header:** `Recently deleted (N)`, N = the ghost rows shown after search filtering; no subtitle. | — |
| M23 | **Collapsible, collapsed by default.** A tap on the header toggles it; the header shows an expand/collapse affordance and tells TalkBack whether it is expanded or collapsed. The state survives configuration changes (`rememberSaveable`) and is not persisted across app starts. | — |
| M24 | **Order inside the section:** most recently deleted first (`deleted_at` descending), ties in the main list's order. The main list's order is unchanged. | — |
| M25 | *Superseded by **M28**: the row no longer springs back before the prompt.* **Delete now by swipe:** on the ghost's swipe end-to-start the row springs back and stays while the biometric prompt is shown; it disappears only after a successful confirmation and deletion; cancel or failure leaves it as it was. The swipe reuses the card's *Delete now* path (`BiometricAuth.confirm`, `deleteForGood` / `removeLeftover`), no second implementation. | — |
| M26 | **UI only.** The section changes neither the database, the schema, the DAO nor the repository; `deleted_at` decides the section. The detail card is unchanged. | — |
| M27 | *Partly superseded by **M28**: the biometric swipe no longer springs back either; the rest of M27 still holds.* **Only the biometric swipe springs back.** The ghost's swipe end-to-start, which opens the prompt, springs back (M25). Moving a working passkey to the trash and restoring a ghost by swipe do **not** jump back: the row slides out, stays dismissed, and the passkey appears in its new place. Swipes without an action in a state stay disabled (the row does not move). | — |
| M28 | **The *Delete now* swipe holds its row out.** On a ghost's swipe end-to-start the row does not spring back: it stays swiped out — the red background with `delete_forever` — while the biometric prompt is open, the visible mark of a pending deletion. Success deletes the passkey for good and the row disappears without sliding back; any terminal error (cancel, back, touch outside, lockout, the app sent to the background or the screen locked, no hardware, …) slides the row back to rest, and a later swipe acts again; an unrecognised finger, which keeps the prompt open, changes nothing. | **M25** (the row springs back and stays at rest while the prompt is shown) and the spring-back of the biometric swipe in **M27** |

### 0.2 Consequences recorded explicitly

- **The deletion dialog's reminder disappears.** `delete_confirm` told the user to also remove the passkey at the site (G1b-M15 (b)). With no dialog (M4) that sentence is gone; the strings `delete_title` and `delete_confirm` are deleted.
- **A swipe on a broken row or a broken ghost deletes at once and cannot be undone.** It removes only a leftover row whose key is already gone (M3, M5).
- **A swipe on a ghost can delete a key for good**, after the biometric prompt, with no undo — the same as the card's *Delete now* (M3, M25).
- **A rotation during a *Delete now* prompt closes the prompt**, as before M28: the prompt's coroutine belongs to the activity (§7.2). The swiped row comes back at rest after the rotation and the ghost stays; it is not held out again, because no prompt is left to wait for.
- **Trashing a row while the section is collapsed** makes it vanish from view; the header's appearing, or its count going up, is the only cue (M23, M15: no snackbar).
- **The main list and the section are one scrolling list.** The section is not pinned; with many passkeys it is reached by scrolling to the end.
- **Wall clock.** `deleted_at`, the countdown and the expiry use `System.currentTimeMillis()`. Setting the clock forward expires ghosts early (the device test relies on that); setting it back lengthens the countdown, which may then read more than 30 days.
- **Expiry wins a race with Restore.** A purge that has already selected an expired ghost deletes it even if *Restore* is tapped in the same instant.
- **The `Scheduled deletion:` label is the table's longest**, so the shared label column of every detail card widens (still capped at 50 %, G1b-D12).
- **A failed Keystore delete leaves an unreachable key**, exactly as today's delete and `insertReplacing` do: `HardwareKeyStore.delete` logs at WARN and never throws, and the row is deleted anyway. No row means the key is never offered or used.

### 0.3 Design decisions (technical, made here)

| # | Decision | Overrules | § |
|---|---|---|---|
| T1 | **`deleted_at INTEGER` (nullable) on `credentials`**, entity property `deletedAt: Long? = null`. The default keeps every existing constructor call (tests included) compiling; `Authenticator` still passes `deletedAt = null` explicitly. `1.json` is regenerated by the build. | — | §4.1 |
| T2 | **All time rules live in one pure file, `data/Trash.kt`**: the grace period, `isExpired`, the `Countdown` type and `scheduledDeletion`. The purge filters expired ghosts **in Kotlin** with `isExpired`, not in SQL, so the one rule that decides a final deletion is the one that is unit-tested. | — | §4.2 |
| T3 | **`moveToTrash` is `UPDATE … WHERE deleted_at IS NULL`**, so a second deletion of a ghost (a double tap, a stale lambda) never restarts its clock. | — | §4.3 |
| T4 | **`TrashPurge`**, a small service in `data/` following the `FaviconService` pattern: a `suspend fun run()` that never throws, serialised by a `Mutex`, and a fire-and-forget `runAsync()` on the container's app-lifetime scope. | — | §5.1 |
| T5 | **One foreground loop drives purge and clock.** `MainActivity` runs `repeatOnLifecycle(STARTED) { while (true) { now = clock(); purge.run(); delay(60 s) } }`. It covers start, return to the foreground and the foreground scheduler of M10. The countdown texts read one value, `shownNow`, which re-reads the wall clock on every tick **and on every list emission**, so they refresh every minute while visible, never while stopped, and are never older than a `deleted_at` just written. | — | §5.2 |
| T6 | **The provider purges from the sign-in query phase only**, via `runAsync()` from inside its existing IO coroutine, so the purge outlives the service's own scope and no container is initialised on the binder thread. `onBeginCreateCredentialRequest` stays IO-free. | — | §5.3 |
| T7 | **The sheet filter is a Kotlin filter in `entriesFor`**, placed before the `containsAlias` filter, so a ghost costs no Keystore lookup and logs no "key missing" warning. The DAO stays generic. | — | §6.1 |
| T8 | **The ghost refusal lives in `Authenticator`**, the layer that owns the credential invariants: `prepareAssertion` refuses a ghost before the sign counter is incremented, and `completeAssertion` re-reads the row after the prompt and refuses before signing if it is gone or in the trash. Both raise `CredentialNotFound`, so `GetPasskeyActivity` reports it through its existing path. | — | §6.2 |
| T9 | **Exclusion as a pure predicate** `isExcluded(row, rpId)` in `authenticator/Exclusion.kt`. **Replacement needs no new code:** `insertReplacing` already deletes every older row of the same (rpId, user handle) after the new row commits, ghosts included, and runs only at the end of a successful `completeRegistration`. | — | §6.3 |
| T10 | **The per-state actions are a pure table** in `ui/credentials/PasskeyActions.kt` (`PasskeyState`, `PasskeyAction`, `swipeEndToStart`, `swipeStartToEnd`, `listRowActions`, `cardButtons`, `requiresBiometric`, `swipeHeldDuringPrompt`, `rowAfterPrompt`, `deleteNowMarksAfter`, `deleteNowMarksListed`, `canEditName`). Every UI surface reads it; nothing re-derives a state rule inline. | — | §7.1 |
| T11 | **One dispatcher turns an action into effects**: `MainActivity.perform(vm, item, action)`, reached by both the list and the detail screen through one `onAction` lambda. It is the only place that consults `requiresBiometric`, because the prompt needs the `FragmentActivity`. `MainActivity` becomes a `FragmentActivity` (a `ComponentActivity` subclass, dependency already present). | — | §7.2 |
| T12 | **`BiometricAuth.confirm`**, an auth-only sibling of `authenticate` sharing its callback and error mapping, returns a `UserConfirmed` token bound to the credential id named in the prompt. `CredentialListViewModel.deleteForGood(entity, confirmed)` requires a token for that id. The un-prompted path, `removeLeftover(entity)`, re-checks `containsAlias` on IO and refuses if the key exists. Together these make "no working key is deleted for good without a confirmation" a property of the ViewModel's API: a caller cannot delete a key for good without a token, and only `BiometricAuth.confirm` constructs one (by convention; the `internal` constructor is visible module-wide). | — | §7.3, §7.4 |
| T13 | **The ghost row dims the header, not the card**: `Modifier.alpha(0.6f)` on `CredentialHeader`, with the marker outside it. A translucent `Card` would dim the marker as well (alpha multiplies), which M7 forbids. The click, the custom actions and the padding move from the header's modifier to a new outer `Row`, so non-ghost rows render exactly as today. The header's name line uses `clearAndSetSemantics` instead of a `mergeDescendants` boundary, so a ghost, broken or attested row is one TalkBack element. | — | §8.1 |
| T14 | **Swipe = `SwipeToDismissBox` from material3 1.4.0** (stable, `onDismiss` callback, called once the row has settled off-screen). No swipe springs back before it acts. Whether a swipe's row is held out during the prompt is the pure `swipeHeldDuringPrompt(action, hasKey)` (T10), true exactly when the swipe opens the biometric prompt (`requiresBiometric`). That swipe dispatches its action at once and its row stays dismissed until the passkey's *Delete now* mark ends (T23); then it animates back with `state.reset()`, unless the deletion's Room emission has removed it (M28). Every other completed swipe dispatches its action at once and its row **stays dismissed**: the next Room emission moves the passkey to the other section, where it is a new, settled item (T21), or removes it (M27). A broken passkey's and a broken ghost's swipe, which need no prompt, likewise slide out and disappear (orchestrator default, flagged to the maintainer, §0.4). | — | §8.1 |
| T15 | **Detail navigation per action:** *Delete* (move to trash) calls `onBack()` at once; *Delete* / *Delete now* (for good) rely on the route's existing "selected row vanished" effect, so a cancelled prompt leaves the card open and a success closes it; *Restore* stays on the card, which re-renders as working. Icon refresh stays governed by `hasKey` (G1e-M8) and is unchanged on ghosts. | — | §8.2 |
| T16 | **The *Deleted* pill** is the last pill, in default `AssistChip` colours (the error colours stay reserved for *Broken*), with two `PillExplanation` entries whose bodies take the countdown as `%1$s`. `Scheduled deletion:` is the table's last row. | — | §8.2 |
| T17 | **Icons are the official Android vector XMLs** of Material Symbols Outlined (fonts.gstatic.com), copied verbatim except that `android:tint` is dropped (Compose's `Icon` tints), with a source-and-licence comment in each file and a licence line in the README. | — | §8.4 |
| T18 | **Search expands the section** (orchestrator default, flagged to the maintainer, §0.4). While a search is active — `searchKey(query.trim())` non-empty, the rule by which `filterByQuery` filters at all — the section is shown expanded whenever a ghost matches, and its header does not toggle (no click, no arrow, no state description), so that a tap cannot appear to do nothing. The user's own choice is kept untouched and applies again once the query is cleared. | — | §8.1 |
| T19 | **The section rules are pure functions** in a new `ui/credentials/CredentialListSections.kt` (`ListSections`, `listSections`, `rowKey`, `recentlyDeletedOrder`, `isSearchActive`, `trashSectionExpanded`, `trashHeaderToggles`), JVM-tested. The partition reads `PasskeyState.isGhost` (T10). They reuse `filterByQuery` and `searchKey` from `CredentialListOrder.kt`, which stays unchanged. They run in `CredentialsRoute`, next to today's sort and search (which need the composition's locale and the "Unnamed account" string), so `CredentialListViewModel` is unchanged. The user's expansion choice is a `rememberSaveable` in `CredentialsRoute`, beside `query`, so it survives rotation and a detail round trip, not an app start (M23). | — | §8.1 |
| T20 | **The row's accessibility actions are `listRowActions(state)`**: exactly the row's swipes, start-to-end first, each with the `ButtonLook` the card uses for the same action (a ghost's `DELETE_FOR_GOOD` looks `DELETE_NOW`). For every state the result equals `cardButtons(state)` — the symmetry of M3, pinned by a test. | — | §7.1, §8.1 |
| T21 | **One `LazyColumn` for both parts**, keyed items in this order: the empty-list text if no passkey outside the trash exists (key `§empty`), the main rows, the header (key `§recently-deleted`), and — if expanded — the ghost rows. Row keys are `rowKey(item)` (T19): the credential id for a main row, `§deleted/<id>` for a ghost row, so a row moving between the parts is a new item that starts settled, while its old, dismissed row is removed (M27). The `§` keys cannot collide with a base64url credential id. The header's arrow is `Icons.Filled.KeyboardArrowDown` / `KeyboardArrowUp` from `material-icons-core`. The count is a format argument (`Recently deleted (%1$d)`), not a plural: no word depends on it. | — | §8.1, §8.3 |
| T22 | **A row's swipe state belongs to its item alone and acts once per dismissal.** `CredentialRow` holds its `SwipeToDismissBoxState` in a plain `remember`, not `rememberSwipeToDismissBoxState()`: that one is a `rememberSaveable`, and the `LazyColumn`'s saveable-state holder keeps a removed key's saved values until the next `onSaveInstanceState`. A row that left dismissed would then come back under the same key already dismissed, and its `onDismiss` would act again — a passkey swiped into the trash and back would flap between the two parts, each dismissed row re-sending its action (the main row *move to trash*, the section row *Restore*). With `remember`, every (id, part) item starts settled. `SwipeToDismissBox` calls `onDismiss` from a `LaunchedEffect` keyed on the settled value and the callback, so a pure `SwipeDispatch` (`PasskeyActions.kt`) lets the action through once per dismissal; the biometric swipe releases it once the row is back at rest after its prompt. The Room `Flow` stays the only source of a row's part: no optimistic state. | — | §7.1, §8.1 |
| T23 | **A pending *Delete now* is a mark in `CredentialListViewModel`**: a private `MutableStateFlow<Set<String>>` of credential ids, not saved state (T22), so it outlives a rotation but not the process. `MainActivity.confirmThenDelete` sets it (`deleteNowStarted`) before it opens the prompt and reports the outcome (`deleteNowEnded(id, PromptOutcome)`): an error, including the coroutine's cancellation with the activity, clears it; a success keeps it, so the held row cannot slide back before the deletion's emission removes it. `deleteForGood` clears it when it refuses or fails (the ghost stays). `MainActivity` drops the marks of passkeys no longer listed (`forgetGoneDeleteNows`) from a `LaunchedEffect(items)`, i.e. after the list without them has been composed — this ends a confirmed mark, and the mark of a passkey purged or replaced while its prompt is open. The held row waits in `awaitDeleteNowEnded(id)` (`first { id !in it }`), which returns at once for an id that is not marked (a second prompt refused by the one-prompt guard, or a prompt that failed at once), so no row stays out. The transitions are the pure `rowAfterPrompt`, `deleteNowMarksAfter` and `deleteNowMarksListed` (T10). The card's and TalkBack's *Delete now* set the same mark, but no row is swiped out for them, so nothing moves. `repository.delete` returns `deleteById`'s row count, and `deleteForGood` / `removeLeftover` log `already gone` for 0. | — | §7.2, §7.4, §8.1 |

### 0.4 Open decisions

None. **T18** and, in **T14**, the slide-out of a broken passkey's and a broken ghost's swipe are orchestrator defaults, flagged to the maintainer for confirmation; they stand unless the maintainer decides otherwise.

## 1. Overview

**Data.** `credentials` gains `deleted_at`. The repository gains `moveToTrash`, `restore` and `purgeExpired`; its `delete` (key first, then row) is reused for every deletion for good. The pure `data/Trash.kt` holds the 30-day rule and the countdown arithmetic.

**Purge.** `TrashPurge` runs from `MainActivity`'s lifecycle-bound loop (immediately on every start and then every 60 s while started) and from the provider's sign-in query phase. No WorkManager, no alarm.

**Provider and authenticator.** The query phase hides ghosts; `Authenticator` refuses to sign with one, before and after the prompt; the exclude-credentials match ignores ghosts; `insertReplacing` already replaces the account's ghost after a successful registration.

**Actions.** A pure table maps the four states (working, broken, ghost, broken ghost) to the two swipes and the top-bar buttons. Both screens emit `PasskeyAction`s through one lambda to `MainActivity.perform`, which calls the ViewModel directly or, for *Delete now* on a key that still exists, first runs `BiometricAuth.confirm`.

**UI.** The list splits into the main list and a collapsible **Recently deleted (N)** section below it, collapsed by default, most recently deleted first; pure functions decide the parts, the order, the count and the expansion. List rows are wrapped in `SwipeToDismissBox`; ghost rows are dimmed with an `auto_delete` marker and announce their countdown to TalkBack; a ghost's swipe towards the start is *Delete now*, through the same dispatcher and prompt as the card's. The detail screen loses its confirmation dialog, shows per-state top-bar actions, a *Deleted* pill and a `Scheduled deletion:` row, and hides the pencil on ghosts.

## 2. Technology stack (locked)

Unchanged, with **no additions**: Kotlin 2.4.21, Jetpack Compose BOM `2026.09.00` (resolves material3 **1.4.0**, ui **1.12.1**), `material-icons-core`, androidx.lifecycle 2.11.0 (`repeatOnLifecycle`, `lifecycleScope`, ViewModel), androidx.fragment 1.9.1 (`FragmentActivity`), androidx.biometric 1.1.0, Room 2.8.5 with KSP and schema export, kotlinx-coroutines 1.11.0 (`Mutex`), JUnit 4.13.2. **Not added:** `material-icons-extended`, WorkManager, Robolectric, any Compose UI-test or instrumentation dependency. `gradle/libs.versions.toml`, `app/build.gradle.kts`, `versionCode` and the database version are untouched.

## 3. Files

| File | Change | § |
|---|---|---|
| `data/CredentialEntity.kt` | `deletedAt: Long? = null` (`deleted_at`) | 4.1 |
| `data/Trash.kt` | **new**, pure: grace period, `inTrash`, `isExpired`, `Countdown`, `scheduledDeletion`, `FOREGROUND_TICK_MILLIS` | 4.2 |
| `data/CredentialDao.kt` | `moveToTrash`, `restore`, `findInTrash` | 4.3 |
| `data/CredentialRepository.kt` | `moveToTrash`, `restore`, `purgeExpired`; KDoc of `insertReplacing` and `delete`; `delete` returns the deleted row count (T23) | 4.3 |
| `data/KeltKeyDatabase.kt` | KDoc names this redefinition of version 1 | 4.1 |
| `data/TrashPurge.kt` | **new** | 5.1 |
| `AppContainer.kt` | `val trashPurge` | 5.1 |
| `app/schemas/net.keltsch.keltkey.data.KeltKeyDatabase/1.json` | regenerated by the build | 4.1 |
| `authenticator/Exclusion.kt` | **new**, pure: `isExcluded` | 6.3 |
| `authenticator/Authenticator.kt` | exclusion via `isExcluded`; ghost refusal in `prepareAssertion` / `completeAssertion`; `deletedAt = null` on the new row | 6.2, 6.3 |
| `provider/KeltKeyCredentialProviderService.kt` | ghost filter; `trashPurge.runAsync()` | 5.3, 6.1 |
| `provider/BiometricAuth.kt` | `confirm`, `UserConfirmed`; shared callback | 7.3 |
| `ui/MainActivity.kt` | `FragmentActivity`; foreground loop and `now`; `perform` dispatcher; the *Delete now* mark around the prompt (T23) | 5.2, 7.2 |
| `ui/credentials/PasskeyActions.kt` | **new**, pure: state/action table | 7.1 |
| `ui/credentials/TrashText.kt` | **new**: `@Composable countdownText` | 8.3 |
| `ui/credentials/CredentialListViewModel.kt` | `CredentialItem.state`; `moveToTrash`, `restore`, `removeLeftover`, `deleteForGood`; `delete` removed; rename refused for ghosts; the *Delete now* marks (T23) | 7.4 |
| `ui/credentials/CredentialListSections.kt` | **new**, pure: `ListSections`, `listSections`, `recentlyDeletedOrder`, `isSearchActive`, `trashSectionExpanded`, `trashHeaderToggles` | 8.1 |
| `ui/credentials/CredentialsRoute.kt` | `now`, `onAction` replace `onDelete`; effect comment; `sections` and the saveable expansion choice; `awaitDeleteNowEnded` passed to the list (T23) | 8.1, 8.2 |
| `ui/credentials/CredentialListScreen.kt` | main list and Recently deleted section with its header; swipe row (the *Delete now* swipe held out, M28), ghost dimming and marker, custom actions | 8.1 |
| `ui/credentials/CredentialHeader.kt` | name-line semantics: `clearAndSetSemantics` instead of `semantics(mergeDescendants = true)` | 8.1 |
| `ui/credentials/CredentialDetailScreen.kt` | per-state top bar, dialog removed, pencil hidden on ghosts, *Deleted* pill, `Scheduled deletion:` row | 8.2 |
| `ui/credentials/PillExplanation.kt` | `DELETED`, `DELETED_BROKEN`, `takesCountdown`, `ofTrash` | 8.2 |
| `res/values/strings.xml` | new strings and plurals; `delete_title`, `delete_confirm` removed | 8.3 |
| `res/drawable/ic_restore_from_trash.xml`, `ic_delete_forever.xml`, `ic_auto_delete.xml` | **new** | 8.4 |
| `app/src/test/…/data/TrashTest.kt`, `ui/credentials/PasskeyActionsTest.kt`, `ui/credentials/CredentialListSectionsTest.kt`, `authenticator/ExclusionTest.kt` | **new** | 11 |
| `app/src/test/…/ui/credentials/PillExplanationTest.kt` | eight states, `ofTrash` | 11 |
| `README.md`, `ROADMAP.md` | chevron cleanup (own task); trash docs; checks 52–65 | 10 |

The Recently deleted section touches only `CredentialListSections.kt`, `PasskeyActions.kt`, `CredentialsRoute.kt`, `CredentialListScreen.kt`, `strings.xml` and their tests; the data layer, `CredentialListViewModel.kt`, `MainActivity.kt`, `BiometricAuth.kt`, `CredentialHeader.kt` and `CredentialDetailScreen.kt` are as the rest of this table describes (M26, T19).

**Not changed:** `CredentialListOrder.kt` (ghosts sort and search like any row; the sections reuse its sort and filter, T19), `GetPasskeyActivity.kt` and `CreatePasskeyActivity.kt` (their existing error paths carry the new refusals), `HardwareKeyStore.kt`, `FaviconService.kt`, `ProviderErrors.kt`, every earlier spec folder.

## 4. Data layer

### 4.1 Column and schema (T1, M17)

```kotlin
    /** Epoch millis when the passkey was moved to the trash (passkey-trash M1); null = not in the trash. */
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
```

appended after `icon`. Room's KSP processor calls the full primary constructor, so the default value is irrelevant to Room and only spares existing call sites. The build regenerates `1.json` (`exportSchema = true`, `room { schemaDirectory(...) }`): the `createSql` gains `` `deleted_at` INTEGER ``, `fields` gains `{"fieldPath": "deletedAt", "columnName": "deleted_at", "affinity": "INTEGER"}`, and `identityHash` changes — which is exactly why an older install crashes with "Room cannot verify the data integrity" (README upgrade note, §10). The `KeltKeyDatabase` KDoc becomes: "…in goal 3a (`credentials.attestation`), in favicon-display-name (`display_name`, `icon`) and in passkey-trash (`deleted_at`). Builds before the latter must be uninstalled first."

No index on `deleted_at`: the table holds a handful of rows and `findInTrash` runs at most once a minute.

### 4.2 The time rules (T2)

`data/Trash.kt`:

```kotlin
package net.keltsch.keltkey.data

private const val HOUR_MILLIS = 60L * 60 * 1000
private const val DAY_MILLIS = 24 * HOUR_MILLIS

/** The fixed grace period (passkey-trash M2). */
const val TRASH_GRACE_MILLIS = 30 * DAY_MILLIS

/** How often the foreground loop purges and refreshes the countdown texts (T5). */
const val FOREGROUND_TICK_MILLIS = 60_000L

/** A ghost (passkey-trash M1). */
val CredentialEntity.inTrash: Boolean get() = deletedAt != null

/** Expired from exactly [TRASH_GRACE_MILLIS] after [deletedAt] on. The only rule a purge applies. */
fun isExpired(deletedAt: Long, now: Long): Boolean = now - deletedAt >= TRASH_GRACE_MILLIS

/** Time left until the purge, in the units the UI shows (M8). */
sealed interface Countdown {
    data class Days(val days: Int) : Countdown     // ≥ 1
    data class Hours(val hours: Int) : Countdown   // 1..23
    data object UnderAnHour : Countdown            // < 1 h, including an overdue ghost awaiting its purge
}

/** null = not in the trash (`Scheduled deletion: none`); otherwise the floor of the time left. */
fun scheduledDeletion(deletedAt: Long?, now: Long): Countdown? {
    if (deletedAt == null) return null
    val left = deletedAt + TRASH_GRACE_MILLIS - now
    return when {
        left >= DAY_MILLIS -> Countdown.Days((left / DAY_MILLIS).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
        left >= HOUR_MILLIS -> Countdown.Hours((left / HOUR_MILLIS).toInt())
        else -> Countdown.UnderAnHour
    }
}
```

Every list emission re-reads the clock (§5.2), so a ghost trashed a moment ago reads `in 29 days`. At exactly `now == deletedAt` the value is `Days(30)`. The `coerceAtMost` only matters for a clock set back by millions of years. `isExpired` and `scheduledDeletion` agree at the boundary: at `left == 0` the ghost is expired and the countdown reads `in less than an hour`.

### 4.3 DAO and repository (T3)

```kotlin
    @Query("UPDATE credentials SET deleted_at = :now WHERE credential_id = :id AND deleted_at IS NULL")
    suspend fun moveToTrash(id: String, now: Long): Int

    @Query("UPDATE credentials SET deleted_at = NULL WHERE credential_id = :id")
    suspend fun restore(id: String): Int

    @Query("SELECT * FROM credentials WHERE deleted_at IS NOT NULL")
    suspend fun findInTrash(): List<CredentialEntity>
```

`CredentialRepository`:

```kotlin
    /** Marks the passkey as a ghost; 0 = gone or already a ghost (its clock is kept, T3). The key is untouched. */
    suspend fun moveToTrash(id: String, now: Long): Int = dao.moveToTrash(id, now)

    /** Clears deleted_at (M13); 0 = row gone. */
    suspend fun restore(id: String): Int = dao.restore(id)

    /**
     * Deletes every ghost that [isExpired] at [now], key first, then row (M10). Both steps are
     * idempotent, so a run interrupted between them is completed by the next. Returns the deleted ids.
     */
    suspend fun purgeExpired(now: Long): List<String> {
        val expired = dao.findInTrash().filter { row -> row.deletedAt?.let { isExpired(it, now) } == true }
        expired.forEach { delete(it) }
        return expired.map { it.credentialId }
    }
```

`delete(entity)` returns `dao.deleteById`'s row count (0 = already gone, T23); its KDoc gains "Used for every deletion for good: *Delete*/*Delete now*, a broken row's swipe, and the purge." `insertReplacing`'s KDoc gains "— working, broken or in the trash (passkey-trash M12)". The repository's class KDoc ("Owns the delete half of the invariant…") stays true: a ghost has both key and row, it is merely not offered.

## 5. Purge

### 5.1 `TrashPurge` (T4)

```kotlin
/** Final deletion of expired ghosts (passkey-trash M10). Never throws; logs. */
class TrashPurge(
    private val repository: CredentialRepository,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val lock = Mutex()

    suspend fun run(): Unit = withContext(Dispatchers.IO) {
        lock.withLock {
            try {
                val ids = repository.purgeExpired(clock())
                if (ids.isNotEmpty()) Log.i(TAG, "Trash: purged ${ids.joinToString { it.take(8) }}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Trash: purge failed; the next run retries", e)
            }
        }
    }

    /** Fire-and-forget on the app-lifetime scope. */
    fun runAsync() {
        scope.launch { run() }
    }

    private companion object { const val TAG = "KeltKey" }
}
```

`AppContainer` gains `val trashPurge: TrashPurge by lazy { TrashPurge(repository, appScope) }`, and the `appScope` comment becomes "App-lifetime background work (favicon fetch, trash purge)". The `Mutex` makes the activity loop and the provider never purge at the same time (both live in the app's one process); concurrent runs would be harmless, because every step is idempotent, but would log twice.

### 5.2 The foreground loop (T5)

In `MainActivity.onCreate`, after `setContent`:

```kotlin
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    now = System.currentTimeMillis()
                    container.trashPurge.run()
                    delay(FOREGROUND_TICK_MILLIS)
                }
            }
        }
```

with `private var now by mutableLongStateOf(System.currentTimeMillis())` beside the other state fields. The tick alone would be stale for up to a minute after a deletion: `moveToTrash` stamps `deleted_at` later than the last tick, so `left` would exceed 30 days and read `in 30 days`. The composition therefore derives the value the screens show from both the tick and the list:

```kotlin
                    val items by vm.items.collectAsStateWithLifecycle()
                    // A list emission follows every trash write, so the shown time is never older than a deleted_at (passkey-trash §5.2).
                    val shownNow = remember(items, now) { System.currentTimeMillis() }
                    CredentialsRoute(items, now = shownNow, onAction = { item, action -> perform(vm, item, action) }, …)
```

`items` is a `StateFlow`, which emits only unequal values; a trash write or restore changes the row's `deletedAt`, so it always emits, and the emission comes after the write's commit. `shownNow` is the only clock the countdown texts read. `repeatOnLifecycle` restarts the block on every `onStart` (app start, return from the background, return from the device-credential screen of a *Delete now* prompt) and cancels it on `onStop`. A cancellation inside `run()` can at worst stop between a Keystore delete and its row delete; the next run finishes the job. It runs while the onboarding screen shows too, which is harmless.

### 5.3 The provider (T6)

In `onBeginGetCredentialRequest`, the first statement inside the existing `scope.launch { … }`, before its `try`, wrapped on its own:

```kotlin
            // Never lets the purge break the listing (passkey-trash M10, §5.3).
            runCatching { appContainer.trashPurge.runAsync() }
                .onFailure { Log.w(TAG, "Service: trash purge not started", it) }
```

The service's `SupervisorJob` scope has no exception handler, so an exception from the lazy `trashPurge` initialisation outside this wrapper would kill the process with `callback` unanswered; inside the listing's `try` it would suppress the listing. `runAsync` only launches, so no `CancellationException` can be swallowed here. The listing does not wait for the purge — the filter of §6.1 already hides every ghost.

## 6. Provider and authenticator

### 6.1 The system sheet (T7, M11)

```kotlin
            val rows = container.repository.findByRpId(rpId)
                .filter { !it.inTrash } // ghosts are never offered, purge or not (passkey-trash M11)
                .filter { row -> container.keyStore.containsAlias(row.keystoreAlias).also { … unchanged … } }
                .filter { parsed.allowCredentialIds.isEmpty() || it.credentialId in parsed.allowCredentialIds }
```

Ghosts are a normal state, so they are hidden without a log line.

### 6.2 Sign-in refusal (T8)

`prepareAssertion`, first statement inside `withContext`:

```kotlin
            if (row.inTrash) throw AuthenticatorException(Reason.CredentialNotFound, "credential ${row.credentialId.take(8)} is in the trash")
```

before `requireScreenLock()` and before `nextSignCount`, so a refused ghost leaves no counter gap. `completeAssertion`, first statement inside `withContext`, before `sign()`:

```kotlin
            val current = repository.findById(prepared.row.credentialId)
            if (current == null || current.inTrash) {
                throw AuthenticatorException(Reason.CredentialNotFound, "credential ${prepared.row.credentialId.take(8)} deleted or trashed during the prompt")
            }
```

`GetPasskeyActivity.fail` maps `CredentialNotFound` to `NoCredentialException`, logs at WARN and shows "This passkey is no longer available in KeltKey." — no change there. The second check closes the window in which the user trashes the passkey in KeltKey while the sign-in prompt is open; a failure of `findById` itself becomes the activity's existing `Reason.Internal` path.

### 6.3 Registration (T9, M12)

`authenticator/Exclusion.kt`:

```kotlin
/** A stored credential blocks a registration iff it is for [rpId] and not in the trash (passkey-trash M12). */
internal fun isExcluded(row: CredentialEntity?, rpId: String): Boolean = row != null && row.rpId == rpId && !row.inTrash
```

and in `generateRegistrationKey`: `if (options.excludeCredentialIds.any { isExcluded(repository.findById(it), client.rpId) })`.

The ghost's final deletion is the existing `insertReplacing` in `completeRegistration`: it runs after the prompt succeeded and the self-test passed, deletes all older rows of the same (rpId, user handle) inside the insert's transaction, then deletes their keys. Every earlier failure — prompt cancelled (`abortRegistration`), self-test failure, store failure — deletes only the *new* key, so the ghost survives (R4.4). A ghost of the same site under a **different** user handle is a different account and is left to expire (requirements, *Assumptions*). The new row is built with `deletedAt = null, // a new passkey is never in the trash`.

## 7. Actions

### 7.1 The state table (T10)

`ui/credentials/PasskeyActions.kt`:

```kotlin
enum class PasskeyState {
    WORKING, BROKEN, GHOST, BROKEN_GHOST;

    val isGhost: Boolean get() = this == GHOST || this == BROKEN_GHOST

    companion object {
        fun of(hasKey: Boolean, deletedAt: Long?): PasskeyState = when {
            deletedAt == null -> if (hasKey) WORKING else BROKEN
            hasKey -> GHOST
            else -> BROKEN_GHOST
        }
    }
}

enum class PasskeyAction { MOVE_TO_TRASH, RESTORE, DELETE_FOR_GOOD }

/** What a top-bar button looks like; the action is separate because two looks share it. */
enum class ButtonLook { DELETE, RESTORE, DELETE_NOW }

data class CardButton(val look: ButtonLook, val action: PasskeyAction)

/** Swipe towards the start ("left" in LTR). On a ghost it is Delete now (M3, M25); requiresBiometric decides the prompt. */
fun swipeEndToStart(state: PasskeyState): PasskeyAction = when (state) {
    PasskeyState.WORKING -> PasskeyAction.MOVE_TO_TRASH
    PasskeyState.BROKEN, PasskeyState.GHOST, PasskeyState.BROKEN_GHOST -> PasskeyAction.DELETE_FOR_GOOD
}

/** Swipe towards the end ("right" in LTR). */
fun swipeStartToEnd(state: PasskeyState): PasskeyAction? =
    if (state == PasskeyState.GHOST) PasskeyAction.RESTORE else null

/**
 * The row's TalkBack custom actions (M20, T20): exactly its swipes, start-to-end first, each with the
 * look the card uses for the same action. Equals [cardButtons] for every state (M3's symmetry).
 */
fun listRowActions(state: PasskeyState): List<CardButton> =
    listOfNotNull(swipeStartToEnd(state), swipeEndToStart(state)).map { CardButton(lookOf(state, it), it) }

private fun lookOf(state: PasskeyState, action: PasskeyAction): ButtonLook = when (action) {
    PasskeyAction.MOVE_TO_TRASH -> ButtonLook.DELETE
    PasskeyAction.RESTORE -> ButtonLook.RESTORE
    PasskeyAction.DELETE_FOR_GOOD -> if (state.isGhost) ButtonLook.DELETE_NOW else ButtonLook.DELETE
}

/** The detail top bar's actions, in display order (the last one sits at the end). */
fun cardButtons(state: PasskeyState): List<CardButton> = when (state) {
    PasskeyState.WORKING -> listOf(CardButton(ButtonLook.DELETE, PasskeyAction.MOVE_TO_TRASH))
    PasskeyState.BROKEN -> listOf(CardButton(ButtonLook.DELETE, PasskeyAction.DELETE_FOR_GOOD))
    PasskeyState.GHOST -> listOf(
        CardButton(ButtonLook.RESTORE, PasskeyAction.RESTORE),
        CardButton(ButtonLook.DELETE_NOW, PasskeyAction.DELETE_FOR_GOOD),
    )
    PasskeyState.BROKEN_GHOST -> listOf(CardButton(ButtonLook.DELETE_NOW, PasskeyAction.DELETE_FOR_GOOD))
}

/** M5: deleting a key for good needs a confirmation; removing a leftover row does not. */
fun requiresBiometric(action: PasskeyAction, hasKey: Boolean): Boolean =
    action == PasskeyAction.DELETE_FOR_GOOD && hasKey

/**
 * M28: the swipe that opens the biometric prompt keeps its row swiped out while the prompt is open,
 * the mark of a pending deletion; it never goes back to rest before the prompt. Every other swipe's row
 * stays dismissed until its emission moves it or removes it (M27). Either way no row springs back
 * before it acts.
 */
fun swipeHeldDuringPrompt(action: PasskeyAction, hasKey: Boolean): Boolean = requiresBiometric(action, hasKey)

/** How a *Delete now* prompt ended (M28). */
enum class PromptOutcome {
    /** Confirmed: the passkey is deleted for good. */
    SUCCEEDED,

    /** Any terminal error: cancel, back, touch outside, lockout, the activity stopped or destroyed, no hardware, … */
    ERROR,

    /** One unrecognised finger (`onAuthenticationFailed`): not an end, the prompt stays open. */
    FAILED,
}

/** What a held row does on a prompt's outcome (M28). */
enum class RowAfterPrompt { REMOVED, BACK_TO_REST, STAYS_OUT }

fun rowAfterPrompt(outcome: PromptOutcome): RowAfterPrompt = when (outcome) {
    PromptOutcome.SUCCEEDED -> RowAfterPrompt.REMOVED
    PromptOutcome.ERROR -> RowAfterPrompt.BACK_TO_REST
    PromptOutcome.FAILED -> RowAfterPrompt.STAYS_OUT
}

/**
 * The *Delete now* marks (credential ids) after [id]'s prompt ended with [outcome] (M28, T23). Only a
 * row going back to rest loses its mark here; a confirmed one keeps it until the deletion has removed
 * the passkey from the list ([deleteNowMarksListed]), so its row never slides back first.
 */
fun deleteNowMarksAfter(marks: Set<String>, id: String, outcome: PromptOutcome): Set<String> =
    if (rowAfterPrompt(outcome) == RowAfterPrompt.BACK_TO_REST) marks - id else marks

/** The marks of passkeys still listed: a passkey that is gone (deleted, purged, replaced) loses its mark (T23). */
fun deleteNowMarksListed(marks: Set<String>, listedIds: Set<String>): Set<String> = marks intersect listedIds

/** M14. */
fun canEditName(state: PasskeyState): Boolean = !state.isGhost
```

`CredentialItem` gains `val state: PasskeyState get() = PasskeyState.of(hasKey, entity.deletedAt)`.

### 7.2 The dispatcher (T11)

`MainActivity` extends `FragmentActivity` and passes `onAction = { item, action -> perform(vm, item, action) }` to `CredentialsRoute`:

```kotlin
    private var confirming: Job? = null

    private fun perform(vm: CredentialListViewModel, item: CredentialItem, action: PasskeyAction) {
        when (action) {
            PasskeyAction.MOVE_TO_TRASH -> vm.moveToTrash(item.entity)
            PasskeyAction.RESTORE -> vm.restore(item.entity)
            PasskeyAction.DELETE_FOR_GOOD ->
                if (requiresBiometric(action, item.hasKey)) confirmThenDelete(vm, item.entity)
                else vm.removeLeftover(item.entity)
        }
    }

    private fun confirmThenDelete(vm: CredentialListViewModel, entity: CredentialEntity) {
        if (confirming?.isActive == true) return                        // one prompt at a time
        val id = entity.credentialId
        vm.deleteNowStarted(id)                                         // a swiped row stays out (M28)
        confirming = lifecycleScope.launch {
            val confirmed = try {
                BiometricAuth.confirm(
                    this@MainActivity,
                    title = getString(R.string.prompt_delete_title, entity.displayName),
                    subtitle = entity.displayUser(getString(R.string.unnamed_account)),
                    credentialId = id,
                )
            } catch (e: AuthenticatorException) {
                ProviderErrors.log("MainActivity", e)                    // cancel → DEBUG; the ghost stays
                vm.deleteNowEnded(id, PromptOutcome.ERROR)
                return@launch
            } catch (e: CancellationException) {
                vm.deleteNowEnded(id, PromptOutcome.ERROR)              // the activity is destroyed (rotation)
                throw e
            } catch (e: Exception) {
                // PromptInfo.Builder.build() / BiometricPrompt.authenticate reject an invalid configuration
                // with IllegalArgumentException / IllegalStateException; never let that crash the activity.
                ProviderErrors.log("MainActivity", AuthenticatorException(Reason.Internal, "delete-now prompt failed", e))
                vm.deleteNowEnded(id, PromptOutcome.ERROR)
                return@launch
            }
            vm.deleteNowEnded(id, PromptOutcome.SUCCEEDED)
            vm.deleteForGood(entity, confirmed)
        }
    }
```

`item.hasKey` is the value of the list's last emission. If the key vanished since, the user gets one prompt too many — harmless; a key cannot reappear, so the opposite error cannot happen, and `removeLeftover` re-checks anyway (§7.4). If the activity is destroyed during the prompt (rotation), `lifecycleScope` cancels the coroutine, `invokeOnCancellation` cancels the prompt (biometric 1.1.0 never ignores a cancel from the client), the cancellation clears the *Delete now* mark (T23), and the ghost stays, its row at rest in the new activity; the user swipes or taps *Delete now* again. `MainActivity`, unlike `GetPasskeyActivity`, does not finish on recreation, and biometric 1.1.0 keeps its `BiometricFragment` across configuration changes, so this is confirmed on the device (check 56) rather than assumed. `CancellationException` is `kotlinx.coroutines.CancellationException`; `Reason` is `AuthenticatorException.Reason`.

The ghost's swipe and custom action *Delete now* arrive here as the same `DELETE_FOR_GOOD` the card sends (M25): the same `requiresBiometric` decision, the same one-prompt guard, the same `confirm` and the same `deleteForGood` / `removeLeftover`. The list knows of the prompt only through the mark (T23): `confirmThenDelete` sets it before the prompt opens and ends it with the outcome. A second swipe while the prompt is open is dropped by the guard; its row, never marked, goes back to rest at once.

### 7.3 `BiometricAuth.confirm` (T12)

```kotlin
/** Proof that the user just passed [BiometricAuth.confirm] for [credentialId]. Only `BiometricAuth.confirm` constructs it (by convention; `internal` is module-wide). */
class UserConfirmed internal constructor(val credentialId: String)

    /** Auth-only prompt (no CryptoObject: the key to be deleted cannot be bound). Same authenticators as [authenticate]. */
    suspend fun confirm(activity: FragmentActivity, title: String, subtitle: String, credentialId: String): UserConfirmed =
        prompt(activity, title, subtitle, crypto = null) { UserConfirmed(credentialId) }
```

`authenticate` and `confirm` share one private `prompt(activity, title, subtitle, crypto: CryptoObject?, success: (AuthenticationResult) -> T): T` that holds today's callback, `PromptInfo` (`BIOMETRIC_STRONG or DEVICE_CREDENTIAL`, no negative button) and `invokeOnCancellation`, and calls `authenticate(info, crypto)` or `authenticate(info)`. `authenticate`'s `success` is `result.cryptoObject?.signature ?: throw AuthenticatorException(Reason.Internal, "prompt returned no CryptoObject")`, and an `AuthenticatorException` thrown by `success` resumes the continuation with that exception — `authenticate`'s behaviour is unchanged. `reasonFor` is shared as is.

### 7.4 ViewModel (T12)

`delete(entity)` is removed. New, each `viewModelScope.launch(Dispatchers.IO)` with `try`/`catch (e: Exception) { Log.w(TAG, "Trash: <verb> of <id8> failed", e) }`:

| Function | Body | Log on success |
|---|---|---|
| `moveToTrash(entity)` | `repository.moveToTrash(id, wallClock())`; 0 → `Log.i("Trash: <id8> gone or already in the trash")` | `Log.i("Trash: <id8> moved to the trash")` |
| `restore(entity)` | `repository.restore(id)`; 0 → `Log.i("Trash: <id8> gone")` | `Log.i("Trash: <id8> restored")` |
| `removeLeftover(entity)` | if `keyStore.containsAlias(alias)` → `Log.w("Trash: <id8> still has its key; not deleted without confirmation")` and return; else `repository.delete(entity)`; 0 → `Log.i("Trash: <id8> already gone")` | `Log.i("Trash: <id8> leftover removed")` |
| `deleteForGood(entity, confirmed)` | if `confirmed.credentialId != entity.credentialId` → `Log.e("Trash: confirmation for another passkey; refused")`, clear the *Delete now* mark and return; else `repository.delete(entity)`; 0 → `Log.i("Trash: <id8> already gone")` (purged or replaced during the prompt); on an exception the mark is cleared too (T23) | `Log.i("Trash: <id8> deleted for good")` |

The constructor gains `private val wallClock: () -> Long = System::currentTimeMillis` (the existing `clock` is the monotonic spinner clock). `setDisplayName` returns early with `Log.w("rename refused: passkey is in the trash")` when `entity.inTrash`, backing M14 below the UI. Logs carry the first 8 characters of the credential id only, never names.

The *Delete now* marks (T23), all on a private `MutableStateFlow<Set<String>>`, updated atomically: `deleteNowStarted(id)` adds the id; `deleteNowEnded(id, outcome)` applies `deleteNowMarksAfter`; `forgetGoneDeleteNows(items)` applies `deleteNowMarksListed` with the listed ids; `suspend fun awaitDeleteNowEnded(id)` returns once the id is not marked.

## 8. UI

### 8.1 List screen, Recently deleted section and row (T13, T14, T18–T21, T23, M3, M7, M20–M25, M28)

**Section rules** (T19), `ui/credentials/CredentialListSections.kt`, pure, no `android.*` import:

```kotlin
/** The list split by trash state (passkey-trash M21): what the screen shows after the search. */
class ListSections(
    /** Non-ghosts matching the query, in the list order. */
    val main: List<CredentialItem>,
    /** Ghosts matching the query, most recently deleted first (M24). */
    val recentlyDeleted: List<CredentialItem>,
    /** No passkey outside the trash at all, whatever the query: the empty-list text stays on top (M21). */
    val noPasskeysOutsideTrash: Boolean,
) {
    /** The header is shown only with a ghost to show (M21); its count is the rows shown (M22). */
    val showsTrash: Boolean get() = recentlyDeleted.isNotEmpty()
    val trashCount: Int get() = recentlyDeleted.size
    /** The query matches nothing in either part: "No passkeys match". */
    val nothingMatches: Boolean get() = main.isEmpty() && recentlyDeleted.isEmpty()
}

/** [sorted] is `sortForList`'s output; the query is applied to both parts with `filterByQuery`. */
fun listSections(sorted: List<CredentialItem>, query: String): ListSections {
    val (ghosts, live) = sorted.partition { it.state.isGhost }
    return ListSections(
        main = filterByQuery(live, query),
        recentlyDeleted = recentlyDeletedOrder(filterByQuery(ghosts, query)),
        noPasskeysOutsideTrash = live.isEmpty(),
    )
}

/**
 * The row's `LazyColumn` key: the credential id plus its part (T21), so a row moving to the other part
 * is a new item that starts settled, while its old, dismissed row is removed (M27). `§` never occurs
 * in a base64url id.
 */
fun rowKey(item: CredentialItem): String =
    if (item.state.isGhost) "§deleted/${item.entity.credentialId}" else item.entity.credentialId

/** deleted_at descending; the sort is stable, so ties keep the list order (M24). */
fun recentlyDeletedOrder(ghosts: List<CredentialItem>): List<CredentialItem> =
    ghosts.sortedByDescending { it.entity.deletedAt ?: Long.MIN_VALUE }

/** The rule by which `filterByQuery` filters at all (T18). */
fun isSearchActive(query: String): Boolean = searchKey(query.trim()).isNotEmpty()

/** Shown expanded: the user's choice, or forced while a search is active (T18). */
fun trashSectionExpanded(userExpanded: Boolean, query: String): Boolean = userExpanded || isSearchActive(query)

/** The header toggles only while no search forces it open (T18). */
fun trashHeaderToggles(query: String): Boolean = !isSearchActive(query)
```

`ListSections` is a plain class (like `CredentialItem`), recomputed by `remember(sorted, query)`.

**Route** (`CredentialsRoute.kt`): beside `query`,

```kotlin
    // Collapsed by default; survives rotation and a detail round trip, never an app start (M23, T19).
    var trashExpanded by rememberSaveable { mutableStateOf(false) }
    val sections = remember(sorted, query) { listSections(sorted.orEmpty(), query) }
```

replacing `visible`, and calls `CredentialListScreen(sorted, sections, query, onQueryChange, listState, now, trashExpanded = trashSectionExpanded(trashExpanded, query), trashToggles = trashHeaderToggles(query), onToggleTrash = { trashExpanded = !trashExpanded }, onOpen, onAction, onOpenSetup)`. The route outlives the detail screen, which is why the choice lives here and not in `CredentialListScreen`.

**Screen** (`CredentialListScreen.kt`): `visible` is replaced by `sections: ListSections`, plus `trashExpanded: Boolean`, `trashToggles: Boolean`, `onToggleTrash: () -> Unit`. The loading spinner and the full-screen empty text (`items.isEmpty()`) are unchanged. Below the pinned search field, `sections.nothingMatches` shows today's `search_no_match` box; otherwise one `LazyColumn` (T21):

```kotlin
                        if (sections.noPasskeysOutsideTrash) item(key = EMPTY_KEY) {
                            Text(stringResource(R.string.list_empty, stringResource(R.string.app_name)), style = MaterialTheme.typography.bodyLarge)
                        }
                        items(sections.main, key = ::rowKey) { item -> CredentialRow(…) }
                        if (sections.showsTrash) {
                            item(key = TRASH_HEADER_KEY) { RecentlyDeletedHeader(sections.trashCount, trashExpanded, trashToggles, onToggleTrash) }
                            if (trashExpanded) items(sections.recentlyDeleted, key = ::rowKey) { item -> CredentialRow(…) }
                        }
```

with `private const val EMPTY_KEY = "§empty"` and `TRASH_HEADER_KEY = "§recently-deleted"`. No item-placement animation is added: a swiped row has settled off-screen before its emission moves or removes it, and the *Delete now* swipe's row stays there until its prompt ends (T14, T23).

**Header:**

```kotlin
/** "Recently deleted (N)", one TalkBack heading; toggles unless a search forces it open (M22, M23, T18). */
@Composable
private fun RecentlyDeletedHeader(count: Int, expanded: Boolean, toggles: Boolean, onToggle: () -> Unit) {
    val stateWords = stringResource(if (expanded) R.string.section_expanded else R.string.section_collapsed)
    val clickLabel = stringResource(if (expanded) R.string.section_hide else R.string.section_show)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .then(if (toggles) Modifier.clickable(onClickLabel = clickLabel, onClick = onToggle) else Modifier)
            .semantics(mergeDescendants = true) { heading(); if (toggles) stateDescription = stateWords }
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.recently_deleted_header, count),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f),
        )
        if (toggles) Icon(if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null)
    }
}
```

TalkBack reads e.g. "Recently deleted (2), collapsed, heading, double-tap to show". Its colour is the default `onSurface`, at full opacity.

**Row.** `CredentialListScreen` calls `CredentialRow(item, now, onOpen = { onOpen(item) }, onAction = { onAction(item, it) }, awaitDeleteNowEnded)` for both parts; `awaitDeleteNowEnded` is `CredentialListViewModel::awaitDeleteNowEnded`, passed from `MainActivity` through `CredentialsRoute` (T23). `CredentialRow`:

```kotlin
private const val GHOST_ALPHA = 0.6f // M7

@Composable
private fun CredentialRow(
    item: CredentialItem,
    now: Long,
    onOpen: () -> Unit,
    onAction: (PasskeyAction) -> Unit,
    awaitDeleteNowEnded: suspend (String) -> Unit,
) {
    val endToStart = swipeEndToStart(item.state)
    val startToEnd = swipeStartToEnd(item.state)
    val currentEndToStart by rememberUpdatedState(endToStart)
    val currentStartToEnd by rememberUpdatedState(startToEnd)
    val currentOnAction by rememberUpdatedState(onAction)
    val currentHasKey by rememberUpdatedState(item.hasKey)
    val currentAwaitDeleteNowEnded by rememberUpdatedState(awaitDeleteNowEnded)
    val id = item.entity.credentialId // the item's key (T21): fixed for this row
    val threshold = SwipeToDismissBoxDefaults.positionalThreshold
    val swipe = remember { SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled, threshold) } // not saveable (T22)
    val dispatch = remember { SwipeDispatch() }
    val scope = rememberCoroutineScope()
    val countdown = scheduledDeletion(item.entity.deletedAt, now)
    val ghostWords = countdown?.let { stringResource(R.string.ghost_row_a11y, countdownText(it)) }
    val a11yActions = listRowActions(item.state).map { b ->
        CustomAccessibilityAction(stringResource(lookLabel(b.look))) { onAction(b.action); true }
    }

    SwipeToDismissBox(
        state = swipe,
        backgroundContent = { SwipeBackground(swipe.dismissDirection, endToStart, startToEnd) },
        enableDismissFromStartToEnd = startToEnd != null,
        // End-to-start is enabled for every state (M3), so it and gesturesEnabled keep their default `true`.
        onDismiss = { value ->
            val action = when (value) {
                SwipeToDismissBoxValue.EndToStart -> currentEndToStart
                SwipeToDismissBoxValue.StartToEnd -> currentStartToEnd
                SwipeToDismissBoxValue.Settled -> null
            }
            // Called once the row has settled off-screen (T14). No swipe springs back before it acts. The
            // swipe that opens the prompt stays out, red with `delete_forever`, while the prompt is open:
            // `MainActivity.perform` marks the passkey in the view model before it opens the prompt, and
            // the row waits for that mark to end (M28, T23). A confirmed deletion keeps the mark until the
            // passkey is gone, so the row leaves with it; any other end (cancel, error, lockout, the
            // activity stopped or destroyed) clears it and the row goes back to rest. A mark that never
            // started — a second prompt refused — ends at once, so the row cannot stay out. Every other
            // swipe acts at once and its row stays dismissed until its Room emission moves it to the other
            // section (a new key, settled, T21) or removes it. `dispatch`: a repeated call for the same
            // dismissal does nothing (T22).
            when {
                action == null -> scope.launch { swipe.reset() }
                !dispatch.claim() -> Unit
                swipeHeldDuringPrompt(action, currentHasKey) -> {
                    currentOnAction(action)
                    scope.launch {
                        try {
                            currentAwaitDeleteNowEnded(id)
                            swipe.reset()
                        } finally {
                            dispatch.release()
                        }
                    }
                }
                else -> currentOnAction(action)
            }
        },
    ) {
        Card(Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .semantics { customActions = a11yActions }
                    .clickable(onClick = onOpen)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CredentialHeader(
                    item, HeaderTrailing.None, IconAction.None,
                    modifier = Modifier.weight(1f).then(if (countdown != null) Modifier.alpha(GHOST_ALPHA) else Modifier),
                )
                if (ghostWords != null) {
                    Spacer(Modifier.width(8.dp))
                    Icon(painterResource(R.drawable.ic_auto_delete), contentDescription = ghostWords) // full opacity (M7)
                }
            }
        }
    }
}

/** The words of a custom action; the same strings as the card's top-bar actions (T20). */
@StringRes
private fun lookLabel(look: ButtonLook): Int = when (look) {
    ButtonLook.DELETE -> R.string.delete
    ButtonLook.RESTORE -> R.string.restore
    ButtonLook.DELETE_NOW -> R.string.delete_now
}
```

- **Click, merge and padding** move from the header's modifier to the outer `Row`; the header fills the row with `weight(1f)`. A non-ghost row is pixel-identical to today. `clickable` merges the header's texts and the marker's description into one node, and the `semantics` modifier on the same layout node adds the custom actions to that node.
- **One TalkBack element per row (`CredentialHeader.kt`).** Compose's `mergeConfig` skips a child that merges its own descendants, so the name line's current `Modifier.semantics(mergeDescendants = true) { contentDescription = nameForA11y }` (attested or broken passkeys) would stay a separate focus stop and split the row in two. It becomes

  ```kotlin
  Modifier.clearAndSetSemantics { contentDescription = nameForA11y }   // not a merge boundary: merges into the row (passkey-trash §8.1)
  ```

  `clearAndSetSemantics` still hides the two inner `Text`s behind the description but is not a merge boundary, so the words merge into the row's clickable node. TalkBack then reads, in tree order, e.g. "example.com, broken, alice, deleted, will be removed in 29 days" (R5.6). In the detail header there is no merging ancestor, so the name line stays its own text node, as today. This also makes pre-existing README check 35 ("one actionable element") hold for broken and attested rows.
- **Swipe.** The state is a `SwipeToDismissBoxState(Settled, positionalThreshold)` in a plain `remember`, so it lives exactly as long as its `LazyColumn` item (`rowKey`, T21) and is never restored for a later item under the same key; `rememberSwipeToDismissBoxState()` is not used, because it is saveable (T22). `SwipeDispatch` lets each dismissal act once (T22). No completed swipe springs back before it acts. A completed swipe that opens the biometric prompt (`swipeHeldDuringPrompt`, M28) performs its action at once and its row stays swiped out — the red background with `delete_forever` — while the prompt is open: it waits in `awaitDeleteNowEnded` for the passkey's mark to end (T23), then goes back to rest with `reset()` and releases its `SwipeDispatch`. A confirmed deletion keeps the mark until the passkey is no longer listed, so its row leaves the list without sliding back; an error clears the mark and the row slides back, with the ghost unchanged. Every other completed swipe performs its action at once and the row stays dismissed (M27): a trashed row reappears in the Recently deleted section (out of view while it is collapsed), a restored row at its place in the main list — each under its new key, so it starts settled — and a broken passkey's or broken ghost's row simply disappears. A dismissed row takes no further drag (`SwipeToDismissBox` enables gestures only while settled). A held row takes no drag; a second prompt requested by another row while one is open is refused by the one-prompt guard, and that row, never marked, goes back to rest at once. The custom accessibility actions call `onAction` directly (there is no animation). The default positional threshold applies.
- **Background**, drawn only for an enabled direction while dragging:

  ```kotlin
  @Composable
  private fun RowScope.SwipeBackground(direction: SwipeToDismissBoxValue, endToStart: PasskeyAction?, startToEnd: PasskeyAction?) {
      val action = when (direction) {
          SwipeToDismissBoxValue.EndToStart -> endToStart
          SwipeToDismissBoxValue.StartToEnd -> startToEnd
          SwipeToDismissBoxValue.Settled -> null
      } ?: return
      val restore = action == PasskeyAction.RESTORE
      val scheme = MaterialTheme.colorScheme
      Box(
          Modifier.fillMaxSize().clip(CardDefaults.shape)
              .background(if (restore) scheme.secondaryContainer else scheme.errorContainer)
              .padding(horizontal = 20.dp),
          contentAlignment = if (direction == SwipeToDismissBoxValue.EndToStart) Alignment.CenterEnd else Alignment.CenterStart,
      ) {
          Icon(
              when (action) {
                  PasskeyAction.MOVE_TO_TRASH -> rememberVectorPainter(Icons.Filled.Delete)
                  PasskeyAction.DELETE_FOR_GOOD -> painterResource(R.drawable.ic_delete_forever)
                  PasskeyAction.RESTORE -> painterResource(R.drawable.ic_restore_from_trash)
              },
              contentDescription = null,                                   // the custom actions carry the words
              tint = if (restore) scheme.onSecondaryContainer else scheme.onErrorContainer,
          )
      }
  }
  ```

- **RTL.** `StartToEnd` / `EndToStart` and `CenterStart` / `CenterEnd` are layout-direction relative, so everything mirrors.
- A ghost's and a broken ghost's swipe towards the start draw the same `delete_forever` on `errorContainer` as a broken row's: all three are deletions for good. A working row's shows the trash can.
- The `CredentialRow` KDoc is rewritten to say: the row is the header plus, for a ghost, the `auto_delete` marker; the whole padded row is the touch target; the swipes and custom actions come from `PasskeyActions.kt`; no swipe springs back before it acts: the swipe that opens the biometric prompt stays swiped out while the prompt is open and goes back to rest only when its *Delete now* mark ends without a deletion, every other swipe's row stays dismissed (T14, T23, M27, M28).
- **Not changed by the section:** the row's look, `CredentialHeader.kt`, the detail screen (M26), `MainActivity.perform` and `confirmThenDelete` (§7.2).

### 8.2 Detail screen and route (T15, T16, M6, M8, M14)

`CredentialDetailScreen(item, now, onBack, onAction: (PasskeyAction) -> Unit, onRename, refreshing, onRefreshIcon)`; `confirmDelete` state and the `AlertDialog` are removed. With `val passkeyState = item.state` (not `state`: the explanation dialog's existing `explain?.let { state -> … }` already uses that name) and `val countdownWords = scheduledDeletion(item.entity.deletedAt, now)?.let { countdownText(it) }`:

- **Top bar actions**: `cardButtons(passkeyState).forEach { b -> IconButton(onClick = { onAction(b.action); if (b.action == PasskeyAction.MOVE_TO_TRASH) onBack() }) { TopBarIcon(b.look) } }` with
  `DELETE` → `Icon(Icons.Filled.Delete, stringResource(R.string.delete), tint = colorScheme.error)` (today's icon and tint);
  `RESTORE` → `Icon(painterResource(R.drawable.ic_restore_from_trash), stringResource(R.string.restore))` (default top-bar tint);
  `DELETE_NOW` → `Icon(painterResource(R.drawable.ic_delete_forever), stringResource(R.string.delete_now), tint = colorScheme.error)`.
- **Navigation**: *Delete* on a working passkey goes back at once (the row stays, so the vanish effect would not fire). Every deletion for good goes back through the route's existing effect once the row is gone — at once for a broken passkey, after a successful prompt for a ghost, never after a cancelled one. *Restore* stays (T15).
- **Header**: `HeaderTrailing.Edit { editing = true }` if `canEditName(passkeyState)`, else `HeaderTrailing.None`; the dialog is shown only `if (editing && canEditName(passkeyState))`. `iconAction` stays `if (item.hasKey) Refresh(…) else None`.
- **Pills** gain `countdownWords: String?`; after the attested pill, `if (countdownWords != null)` an `AssistChip` labelled `deleted_pill`, default colours, `minimumInteractiveComponentSize()`, `pill_a11y` description, `onClick = { onExplain(PillExplanation.ofTrash(item.hasKey)) }`. The KDoc's "every `onClick` is `onExplain(…)`" stays true.
- **Explanation dialog**: `val body = if (state.takesCountdown && countdownWords != null) stringResource(state.body, countdownWords) else stringResource(state.body)` (`state` is the shown `PillExplanation`, as today).
- **PropertyTable** gains `countdownWords` and a last row `label_scheduled_deletion` → `countdownWords ?: stringResource(R.string.scheduled_deletion_none)`.
- The screen KDoc's "Deleting is this screen's top-bar action and nothing else" becomes "The top bar's actions follow the passkey's state (`cardButtons`)".

`PillExplanation`:

```kotlin
enum class PillExplanation(
    @param:StringRes val title: Int,
    @param:StringRes val body: Int,
    /** The body takes the countdown text (e.g. "in 29 days") as %1$s. */
    val takesCountdown: Boolean = false,
) {
    …existing six…
    DELETED(R.string.deleted_pill, R.string.explain_deleted, takesCountdown = true),
    DELETED_BROKEN(R.string.deleted_pill, R.string.explain_deleted_broken, takesCountdown = true),
    ;
    companion object {
        …
        /** The Deleted pill's sentence: a broken ghost cannot be restored (M9). */
        fun ofTrash(hasKey: Boolean): PillExplanation = if (hasKey) DELETED else DELETED_BROKEN
    }
}
```

KDoc "The six pill states" → "The eight pill states".

`CredentialsRoute(items, now, onAction: (CredentialItem, PasskeyAction) -> Unit, onRename, onRefreshIcon, refreshing, onOpenSetup)` passes `now` and `onAction` to the list, and `now` and `{ onAction(selected, it) }` to the detail screen. The vanish effect is unchanged; its comment becomes: "The shown passkey can vanish by three routes: deleted for good (*Delete* on a broken passkey, *Delete now*), purged after its 30 days, or replaced by `insertReplacing` on re-registration. Moving to the trash and restoring keep the row. A vanished Keystore key is NOT one of them — that row stays, with hasKey = false … (rest unchanged)". This is what returns a card to the list when its ghost is purged (M14).

### 8.3 Strings

Added to `strings.xml` (credential list section):

```xml
    <string name="restore">Restore</string>
    <string name="delete_now">Delete now</string>
    <string name="prompt_delete_title">Delete passkey for %1$s for good</string>
    <string name="deleted_pill">Deleted</string>
    <string name="explain_deleted">Will be deleted for good %1$s. Restore it to keep it.</string>
    <string name="explain_deleted_broken">Will be removed %1$s.</string>
    <string name="label_scheduled_deletion">Scheduled deletion:</string>
    <string name="scheduled_deletion_none">none</string>
    <string name="countdown_under_an_hour">in less than an hour</string>
    <string name="ghost_row_a11y">deleted, will be removed %1$s</string>
    <plurals name="countdown_days">
        <item quantity="one">in %d day</item>
        <item quantity="other">in %d days</item>
    </plurals>
    <plurals name="countdown_hours">
        <item quantity="one">in %d hour</item>
        <item quantity="other">in %d hours</item>
    </plurals>
    <string name="recently_deleted_header">Recently deleted (%1$d)</string>
    <string name="section_collapsed">collapsed</string>
    <string name="section_expanded">expanded</string>
    <string name="section_show">show</string>
    <string name="section_hide">hide</string>
```

Removed: `delete_title`, `delete_confirm` (no reader left; lint would report them unused). `delete` stays (top bar, custom action). `delete_now` is also the ghost row's custom action (T20). The header's count is a format argument, not a plural (T21). The four `section_*` strings are TalkBack's state description and click label (§8.1).

`ui/credentials/TrashText.kt`:

```kotlin
@Composable
fun countdownText(c: Countdown): String = when (c) {
    is Countdown.Days -> pluralStringResource(R.plurals.countdown_days, c.days, c.days)
    is Countdown.Hours -> pluralStringResource(R.plurals.countdown_hours, c.hours, c.hours)
    Countdown.UnderAnHour -> stringResource(R.string.countdown_under_an_hour)
}
```

### 8.4 Icons (T17, M16)

Three files in `app/src/main/res/drawable/`, each the Android vector XML published for Material Symbols Outlined (weight 400, fill 0, grade 0, 24 dp), downloaded from `https://fonts.gstatic.com/s/i/short-term/release/materialsymbolsoutlined/<name>/default/24px.xml` for `<name>` = `restore_from_trash`, `delete_forever`, `auto_delete`, saved as `ic_<name>.xml`. Kept verbatim (`viewportWidth/Height="960"`, the `pathData`) except that the `android:tint="?attr/colorControlNormal"` attribute is removed — Compose's `Icon` applies `LocalContentColor` or the given tint. Each file starts with

```xml
<!-- Material Symbols Outlined "<name>" by Google (https://fonts.google.com/icons), Apache License 2.0. -->
```

None is auto-mirrored: none of the three has a direction.

## 9. Error handling, per operation

| Operation | Failure | Recoverable? | Caller receives | Logged |
|---|---|---|---|---|
| Move to trash / restore (VM) | DB exception | yes, retry by the user | nothing; the row keeps its old state, visibly | WARN `Trash: … failed` |
| Move to trash / restore | row gone, or already a ghost | n/a | nothing | INFO |
| Delete for good (`repository.delete`) | Keystore delete fails | yes (harmless) | row deleted anyway; key orphaned and unreachable (§0.2) | WARN by `HardwareKeyStore` |
| Delete for good | DB delete fails | yes | row stays — now possibly broken; the user can delete again | WARN `Trash: … failed` |
| `removeLeftover` | key exists | yes | nothing deleted | WARN `still has its key` |
| `deleteForGood` | token for another id | no (programming error) | nothing deleted | ERROR |
| `BiometricAuth.confirm` (card or row swipe) | cancel, lockout, timeout, no credential, other | yes | `AuthenticatorException`; the ghost stays, a swiped row slides back to rest in the section (M28); the system prompt shows its own error text, KeltKey shows nothing (M15) | `ProviderErrors.log` levels: DEBUG for cancel, INFO for lockout / timeout / no screen lock, ERROR with stack trace for `Internal` |
| `BiometricAuth.confirm` | unexpected exception (e.g. `IllegalArgumentException` / `IllegalStateException` from `PromptInfo.Builder.build()` or `authenticate`) | yes | caught in `confirmThenDelete`; the ghost stays; no crash | ERROR with stack trace via `Reason.Internal` |
| Provider purge start (`runCatching { trashPurge.runAsync() }`) | lazy container / purge initialisation throws | yes, next request | nothing; the listing proceeds | WARN `Service: trash purge not started` |
| Purge | DB exception | yes, next tick or start | nothing (never throws) | WARN `Trash: purge failed` |
| Purge | cancelled between key and row | yes, next run | row remains, broken and expired, removed next run | — |
| Query phase | ghost row | n/a | not listed | — |
| Sign-in with a ghost (either check) | in trash / gone | no, for this request | `NoCredentialException`, dialog "This passkey is no longer available in KeltKey." | WARN by `ProviderErrors.log` |
| Registration | excluded working credential | no | unchanged `CredentialExcluded` path | INFO (unchanged) |

## 10. Validation and invariants

**Inputs.** No new user-entered input. `deleted_at` is written only by `moveToTrash` with the device clock; a value in the future (clock set back) is valid and only lengthens the countdown. `now` comes from `System.currentTimeMillis()` in `MainActivity`, `TrashPurge` and the ViewModel. Credential ids arrive from intents and the list exactly as today.

| Invariant | Owner | Why there |
|---|---|---|
| A ghost is never offered in the system sheet | provider query phase (§6.1) | it builds the sheet's entries |
| A ghost never signs | `Authenticator` (§6.2) | it owns the credential invariants and is the last step before `sign()` |
| A ghost does not block a registration; it is replaced only after success | `isExcluded` + `insertReplacing` (§6.3) | the existing exclusion and replacement points |
| A second deletion does not restart the clock | DAO `WHERE deleted_at IS NULL` (T3) | atomic in SQL, independent of stale UI state |
| Expiry is exactly 30 days | `isExpired`, the only rule `purgeExpired` applies (T2) | one tested function |
| Key first, then row | `CredentialRepository.delete` | the single deletion routine |
| No working key is deleted for good without a confirmation | `CredentialListViewModel` API (T12): `removeLeftover` re-checks the key, `deleteForGood` needs a `UserConfirmed` for that id, which only `BiometricAuth.confirm` constructs (by convention) | the only UI path to the repository; the prompt itself needs the activity (T11) |
| Which actions a state offers | `PasskeyActions.kt` (T10, T20) | one tested table for list, detail and TalkBack |
| Which part a passkey is shown in, in which order, and when the section is shown or expanded | `CredentialListSections.kt` (T19) | pure and tested; the screen only renders `ListSections` |
| A swipe acts once, and a row's part comes only from Room | `CredentialRow`'s non-saveable swipe state and `SwipeDispatch` (T22) | a row never comes back dismissed, so no action is re-sent and no passkey flaps between the parts |
| A ghost's swiped row is held out exactly while its *Delete now* is pending, and disappears only after its deletion | the *Delete now* mark in `CredentialListViewModel` (T23), set and ended by `MainActivity.confirmThenDelete` (§7.2), awaited by `CredentialRow` (`swipeHeldDuringPrompt`, T14) | one non-saved source for the held state; a confirmed mark ends only once the passkey is no longer listed, so only a Room emission removes the row |
| A ghost's name is not edited | detail screen (pencil hidden) and `setDisplayName` guard | UI rule, backed below the UI |

## 11. Testability

JVM unit tests, in the style of `PillExplanationTest` and `CredentialListOrderTest` (plain JUnit 4, no Android runtime; `CredentialEntity` is constructed directly as `CredentialListOrderTest` already does):

- **`data/TrashTest`**: `isExpired` at 30 days − 1 ms (false), exactly 30 days (true), 30 days + 1 ms (true); `scheduledDeletion` for `null` (null), a fresh deletion (`now = deletedAt + 1` → `Days(29)`), `now == deletedAt`, i.e. remaining exactly 30 days (`Days(30)`), exactly 1 day (`Days(1)`), 1 day − 1 ms (`Hours(23)`), exactly 1 hour (`Hours(1)`), 1 hour − 1 ms (`UnderAnHour`), 0 and negative (`UnderAnHour`).
- **`ui/credentials/PasskeyActionsTest`**: `PasskeyState.of` for all four combinations; both swipes and `cardButtons` (looks, actions and order) for each state — the swipe towards the start is `DELETE_FOR_GOOD` for broken, ghost and broken ghost; `requiresBiometric` true only for `DELETE_FOR_GOOD` with a key; among all swipes exactly the ghost's swipe towards the start needs biometrics, the broken ghost's does not, and no swipe towards the end does; the ghost's card *Delete now* needs it, the broken ghost's does not; `listRowActions` per state (working and broken "Delete", ghost Restore then Delete now, broken ghost Delete now only), its actions are exactly the state's swipes, and it equals `cardButtons` for every state; `swipeHeldDuringPrompt` true exactly for the ghost's swipe towards the start, false for every swipe towards the end, and equal to `requiresBiometric` for every action and key (no swipe springs back before it acts); `rowAfterPrompt` — success removes the row, an error sends it back to rest, an unrecognised finger leaves it out; `deleteNowMarksAfter` clears only an error's mark, keeping a confirmed one, and `deleteNowMarksListed` drops the marks of passkeys no longer listed; `canEditName` false exactly for the two ghost states; `SwipeDispatch` claims once per dismissal, again after `release`, and independently per row.
- **`ui/credentials/CredentialListSectionsTest`**: the partition (working and broken in `main`, ghost and broken ghost in `recentlyDeleted`); `main` keeps the input order; `recentlyDeleted` is `deleted_at` descending, with equal `deleted_at` in input order; the query filters both parts (display name and domain), with a blank or whitespace query keeping all; `showsTrash` / `trashCount` follow the filtered ghosts (hidden with no ghost or no matching ghost); `noPasskeysOutsideTrash` true with only ghosts, also under a query, false otherwise; `nothingMatches`; `isSearchActive` false for "" and "   "; `trashSectionExpanded` follows the user without a search and is true with one, either way; `trashHeaderToggles` only without a search; `rowKey` is the credential id in the main list and a different key, never `§empty` or `§recently-deleted`, in the section; row keys are unique across both parts; a passkey is in exactly one part and the count is the section's rows.
- **`authenticator/ExclusionTest`**: null row, other rpId, same rpId working (excluded), same rpId ghost (not excluded), same rpId broken (excluded — brokenness is a Keystore fact the exclusion never consulted).
- **`PillExplanationTest`**: eight entries with eight distinct bodies; `ofTrash(true) == DELETED`, `ofTrash(false) == DELETED_BROKEN`; `takesCountdown` exactly for those two; the two share their title.

Not JVM-testable here, and covered by device checks instead: the Room queries and `insertReplacing` (no Robolectric, M18), the purge triggers, the prompt, the swipe, its held row and the absence of flapping (check 66), the header's toggle and `rememberSaveable`, and every visual (§README checks 52–66, [device test](device-test.md)). The ghost-replacement rule (R4.4) is structural (§6.3) and verified by check 58.

## 12. Documentation

**Chevron cleanup (own task and commit, M19).** README feature description: "…the account name below it, and a chevron that opens the passkey's **detail card** on its own screen." → "…the account name below it; tapping the row opens the passkey's **detail card** on its own screen." Check 29: drop "chevron at the right, " and append *"(The chevron was removed afterwards, in #23.)"*. Check 35: "a row's site, account and "Open details" as one actionable element" → "a row's site and account as one actionable element", plus the same note. In the trash commit (not the chevron commit), check 35 gains *"(For broken and attested rows this holds from the passkey trash on, which merges the name line into the row, §8.1; see also check 63.)"*. ROADMAP 1b, the two-line-rows bullet: keep the text, append "(The chevron was removed later, in #23.)", following the "(Since 1d …)" note convention of the next bullet. Earlier specs are not touched.

**Trash docs.**
- README feature description: replace "Deleting a passkey is the detail screen's delete action in the top bar, with its confirmation." and the top-bar wording ("a **red** delete action at the right") by a paragraph: deleting moves a passkey to the **trash** — by the red delete action or by swiping the row towards the start — with no confirmation; it leaves the list of passkeys for a **Recently deleted (N)** section below it — collapsed until its header is tapped, most recently deleted first, covered by the search — where it is shown dimmed, with an `auto_delete` mark, and it stops being offered for sign-in; swiping it towards the end there, or *Restore*, undoes it; after **30 days** KeltKey deletes it for good the next time it runs (start, foreground, or a sign-in request), and swiping it towards the start in the section, or *Delete now* on its card, does so at once after a fingerprint or screen-lock confirmation; a broken passkey is removed at once by either deletion, in the section too; the detail card shows a *Deleted* pill and `Scheduled deletion:`; registering the same account again replaces its passkey in the trash.
- Check 34 gets *"(Superseded by the trash, checks 52–65: there is no confirmation any more.)"*; its ✅ stays, as it records that run.
- Upgrade note: "Upgrading from a build older than goal **1f**: … Goals 3a, 1d (site icon and editable display name) and 1f (passkey trash) changed the database schema without a version bump …".
- The checks header paragraph gains "Checks 52–66 for the passkey trash (details in the [passkey trash device test](.kiro/specs/passkey-trash/device-test.md)) are …", followed by the checks' state.
- Checks 52–66, one line each, with the maintainer's results (✅ pass, ⬜ not run or not tested), mirroring [device-test.md](device-test.md).
- *License*: "The trash icons (`app/src/main/res/drawable/ic_auto_delete.xml`, `ic_delete_forever.xml`, `ic_restore_from_trash.xml`) are [Material Symbols](https://github.com/google/material-design-icons) by Google, under the [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0)."
- ROADMAP, after 1e: "◩ **1f. Passkey trash** — deleting a working passkey moves it to a trash for 30 days instead of destroying it: …(swipes, the collapsible Recently deleted section with its count and order, ghost row, Restore, Delete now with biometrics on the card and by swipe, purge without a background scheduler, ghosts never offered for sign-in, re-registration replaces the ghost)… Implemented in code; the Pixel 7 device test is **partly complete**, so the goal is not claimed as verified", followed by the checks that pass and those still open (see the [device-test checklist](.kiro/specs/passkey-trash/device-test.md)).

## 13. Verified by evidence

Settled in this sandbox against the resolved dependencies of a successful `assembleDebug` (SDK installed per [build environment](../../steering/keltkey-build-env.md)):

1. The Compose BOM resolves **material3 1.4.0**. `SwipeToDismissBox(state, backgroundContent, modifier, enableDismissFromStartToEnd, enableDismissFromEndToStart, gesturesEnabled, onDismiss: (SwipeToDismissBoxValue) -> Unit, content)` exists; the overload without `onDismiss` is `HIDDEN`, and `rememberSwipeToDismissBoxState(initialValue, confirmValueChange, positionalThreshold)` is deprecated (`WARNING`), so the design uses `onDismiss` and, for the state, the plain constructor (T22). `SwipeToDismissBoxState` has `reset()`, `dismissDirection`; `SwipeToDismissBoxValue` has `StartToEnd`, `EndToStart`, `Settled`. In its source `onDismiss(dismissDirection)` runs from a `LaunchedEffect(state.settledValue, onDismiss)` once the settled value is not `Settled`, i.e. after the row has settled at the dismissed anchor, and `anchoredDraggable` is enabled only while `settledValue == Settled`. None of these classes references `ExperimentalMaterial3Api`, so no opt-in is needed. `rememberSwipeToDismissBoxState` is a `rememberSaveable` whose saver stores `currentValue`, and the public constructor `SwipeToDismissBoxState(initialValue, positionalThreshold)` needs no opt-in (T22).
2. Compose ui **1.12.1**: `pluralStringResource` is in `StringResources_android.kt` without `ExperimentalComposeUiApi`; `Modifier.alpha` and `CustomAccessibilityAction` exist. `SemanticsNode.mergeConfig` skips a child whose config `isMergingSemanticsOfDescendants`, and `AndroidComposeViewAccessibilityDelegateCompat` sets a node's own `contentDescription` only when the node does not merge descendants that it replaces — so a `mergeDescendants` name line is a separate TalkBack stop, while a `clearAndSetSemantics` one is read as part of the row (§8.1).
3. androidx.biometric **1.1.0**: `BiometricPrompt.authenticate(PromptInfo)` (no `CryptoObject`) exists next to `authenticate(PromptInfo, CryptoObject)`; the constructor takes a `FragmentActivity`.
4. lifecycle-runtime **2.11.0** contains `RepeatOnLifecycleKt`.
5. The three Material Symbols XMLs download from the URLs in §8.4 (viewport 960 × 960, `android:tint` attribute present, hence its removal).
6. `material-icons-core` **1.7.8** (the resolved artefact) contains `Icons.Filled.KeyboardArrowDown` and `Icons.Filled.KeyboardArrowUp`; Compose ui 1.12.1's `SemanticsPropertiesKt` has `heading`, `setStateDescription`, `expand` and `collapse`. Kotlin's `sortedByDescending` on a `List` is stable (on the JVM it sorts an array copy with `java.util.Arrays.sort(array, comparator)`, a stable TimSort), which gives M24's tie-break.
7. foundation **1.12.1**: `LazySaveableStateHolder` keeps the saved values of a disposed item key and drops them only in `performSave` (`onSaveInstanceState`), so a key that returns before that restores its `rememberSaveable` values (T22).

Still to confirm on the device: everything visual and gestural (checks 52–66), in particular that the trash, restore and broken-deletion swipes slide the row out without jumping back (checks 53, 55, 61, 62), the row held out while the *Delete now* prompt opened by a swipe is open, its slide back on a cancel or a screen lock and its removal on success (check 56), that no swiped row flaps between the two parts (check 66), the header's toggle and its TalkBack state (checks 53, 63), the TalkBack reading order (check 63) and a rotation during the *Delete now* prompt (check 56). `lintDebug` may warn about the long `auto_delete` vector path (`VectorPath`, a warning, not an error).
