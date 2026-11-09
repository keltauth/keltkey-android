# Design: confirm every import of a Google Authenticator export

Related: [requirements](requirements.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [TOTP codes design](../totp-codes/design.md) ("totp-codes M*n*") · [StrongBox self-test design](../strongbox-self-test/design.md) ("strongbox-self-test M*n*") · [passkey trash design](../passkey-trash/design.md) ("passkey-trash M*n*")

**Citation style.** This spec's maintainer decisions are **M1–M5**, its technical decisions **T1–T12**. Decisions of earlier specs are always qualified.

## 0. Decision log (authority)

| # | Decision | Overrules |
|---|---|---|
| M1 | **Every import is confirmed before any key exists.** Before KeltKey creates a key from an export, the import screen lists the names of the entries it will import and of the entries it will not import, each with its reason. The user confirms with one fingerprint, face or screen-lock prompt; only after it succeeded are the keys created and the entries saved. *Cancel*, back, leaving the add screens and a cancelled or failed prompt store nothing and zero the secrets. | totp-codes M6 and R3.3 (saved directly, without a check screen); totp-codes M2 and R2.5 as far as an export is imported at once and "the user deletes unwanted entries afterwards"; totp-codes R15.3 and R16.2 as far as an export part is imported at once; strongbox-self-test R6.1 as far as an export is imported with no prompt |
| M2 | **No self-test for imported entries.** An entry passes when the export parser accepts it as a valid TOTP account (TOTP type, SHA-1, SHA-256 or SHA-512, 6 or 8 digits, a secret of 8 to 64 bytes). Every other entry is listed as not imported, with its reason. | — |
| M3 | **One confirmation and one prompt per export.** All parts of an export are collected in memory first, across all channels; the import screen appears once the last part is read. The secrets stay in memory only until their keys are imported, and are zeroed on every way out. | totp-codes T9 (each QR code imported as soon as it is decoded, no secret waits in memory); totp-codes M4 and R3.1 as far as an export's secrets now live until the import after the confirmation; strongbox-self-test M12 and R6.2 as far as each part starts on its own (the wait applies to the whole export); strongbox-self-test T11 (the waiting part) |
| M4 | **The same flow for every channel:** camera, gallery, shared image and shared link. | — |
| M5 | **Imported codes go into StrongBox while the state of their key kind is *supported*, otherwise into the TEE** (strongbox-self-test M12, unchanged). The storage behaviour does not change. | — |

### Technical decisions

| # | Decision | Overrules | Section |
|---|---|---|---|
| T1 | **The import screen is a screen of its own, `CodesScreen.IMPORT` (`ImportScreen.kt`),** driven by `AddCodeViewModel.importState`, as `CHECK` is driven by `pending`. It serves all four channels with one layout and scrolls a list of any length (`LazyColumn`). The camera card and the result screen keep showing only the progress while parts are missing. Rejected: extending the result screen (the camera shows its results in a square card, so the list would need a second layout there). | — | §5.1 |
| T2 | **An explicit *Import* button starts the prompt; there is no automatic prompt,** because the list must be read first. The prompt is the auth-only `BiometricAuth.confirm` (no key exists yet that could be bound), run by `MainActivity.promptImport` under the one-prompt guard `confirming`. Its `UserConfirmed` carries the collection id. | — | §4 |
| T3 | **`ExportCollection` (pure Kotlin, `totp/ExportCollection.kt`) holds the parts and owns the secrets until the import.** It replaces `AddCodeViewModel`'s `Batch` and `waiting`. `ExportCollection.collect` holds the batch rules, zeroes the secrets of a duplicate part and of a replaced collection, and never adds a part to a complete collection, so the confirmed set cannot change. | totp-codes §7.3 *Lifetime of the tracked batch* | §2 |
| T4 | **`TotpImporter.importConfirmed(collection, confirmed: UserConfirmed)` replaces `importExported(part, channel)`.** It requires `confirmed.credentialId == collection.id`, so no code path can create an imported key without a passed prompt for exactly that collection. It is the only writer of `imported = true`. Its `finally` zeroes the collection. | strongbox-self-test §6.4 as far as it names `importExported(part, channel)` | §3 |
| T5 | **Progress while parts are missing:** `ScanState.Report` is replaced by `ScanState.Collected` (parts read, size), shown with `import_batch_progress` on the camera card and `received_batch_progress` on the result screen, each followed by `import_collect_note`. `ScanState.Skipped` shows only the skip lines of several pictures without any export part. | totp-codes M49 as far as the camera and the result screen show an import report after each part | §5.3 |
| T6 | **Abandoning a collection.** Back to the Codes list from any add screen (`leave()`), *Cancel*, a cancelled or failed prompt, a single code reaching the check screen, a part of another export, the screen-lock gate and an unfinished StrongBox test zero it. Switching between add screens (`changeAddScreen()`) keeps an incomplete collection and zeroes a complete one. The background keeps it, so an export can be shared picture by picture from another app. | totp-codes §7.3 (the batch survives leaving the camera screen and is continued by a later visit) | §4.2 |
| T7 | **The StrongBox wait runs once, when the collection is complete, before the import screen.** At the import the states are known, because they cannot return to *unknown* while an add screen shows (*Retest* is on the Settings tab, which the add screens do not reach; an OS change needs a new process). | strongbox-self-test T11 | §4.3 |
| T8 | **Several pictures are collected first and judged at the end** by the pure `severalEnd`: the import screen when the current collection is complete, `Collected` (with the skip counts) while the current collection has parts missing, `Skipped` when there is no current collection. The progress screen's red reminder comes from the collection's channels, not from the pick. | totp-codes §7.7 *The loop for several pictures* as far as each part is imported in the loop | §4.4 |
| T9 | **The reasons come from `MigrationEntry.Kind`,** which replaces `INVALID` by `UNKNOWN_TYPE`, `UNSUPPORTED_ALGORITHM`, `UNSUPPORTED_DIGITS` and `BAD_SECRET`, in the parser's existing check order. | — | §2.1 |
| T10 | **A rotation during the prompt keeps the import screen.** The prompt's coroutine is cancelled with the destroyed activity (`CancellationException`); that is not a failed prompt, so nothing is zeroed and *Import* prompts again. | — | §4 |
| T11 | **A confirmation is bound to its collection id,** `"export-<n>"` from a counter in `AddCodeViewModel`. A share or link that arrives while the import screen shows goes through `changeAddScreen()`, which zeroes the complete collection; a prompt that then succeeds finds another id or none and imports nothing. | — | §4.5 |
| T12 | **A JVM test guards the importer's API** by reflection: no public function of `TotpImporter` takes a `MigrationPart`, and every public function that takes an `ExportCollection` also takes a `UserConfirmed`. | — | §9 |

## 1. Today's behaviour

`AddCodeViewModel.dispatch` sends an `otpauth-migration://` text from every channel to `importPart` → `importPartAwait`, which tracks the batch (`Batch`: id, size, indices done), waits for the StrongBox states of the part's key kinds (`waiting`, strongbox-self-test T11) and calls `TotpImporter.importExported(part, channel)`. That function imports every TOTP account of the part at once (StrongBox while *supported*, else the TEE) and saves it with `imported = true`. The camera card or the result screen then shows a `ScanState.Report` with saved, HOTP and invalid counts, and the batch progress. Several pictures run the same `importPartAwait` per picture. No step asks the user.

## 2. The collection (`totp/ExportCollection.kt`, new, pure)

No `android.*` import; JVM-tested.

```kotlin
/** One entry of a collected part, with the channel its part came through (saved with the entry, totp-codes T35). */
class CollectedEntry(val entry: MigrationEntry, val channel: TotpChannel)

/** What `collect` did with a part. */
sealed interface Collect {
    val collection: ExportCollection
    /** The part was added; [replaced] is true when it replaced another collection (whose secrets are zeroed). */
    class Added(override val collection: ExportCollection, val replaced: Boolean) : Collect
    /** The part's index was already read; the part's secrets are zeroed, the collection is unchanged. */
    class Duplicate(override val collection: ExportCollection) : Collect
}

class ExportCollection private constructor(
    val id: String,
    val batchId: Int,
    val size: Int,
    private val trackable: Boolean,
) {
    private val parts = java.util.TreeMap<Int, Pair<MigrationPart, TotpChannel>>()
    var destroyed: Boolean = false; private set

    val done: Int get() = parts.size
    val complete: Boolean get() = parts.size >= size
    val channels: Set<TotpChannel>                   // of every part
    val entries: List<CollectedEntry>                // part index order, then the part's order
    val importable: List<CollectedEntry>             // kind TOTP with a secret
    val ignored: List<MigrationEntry>                // every other entry, same order
    val kinds: Set<KeyKind>                          // KeyKind.of(algorithm) of `importable`

    /** Zeroes every secret of every part; idempotent. */
    fun destroy()

    companion object {
        fun collect(current: ExportCollection?, part: MigrationPart, channel: TotpChannel, newId: () -> String): Collect
    }
}
```

**`collect` rules** (the batch rules of totp-codes §7.3, now without an import):

1. `require(channel != TotpChannel.TYPED)`: an export is never typed (programming error, as totp-codes T35).
2. A `current` that is `destroyed` counts as null.
3. If `part.isTrackable`, `current` is trackable, and `current.batchId == part.batchId && current.size == part.batchSize`: an index already in `parts` → zero the part's secrets, return `Duplicate(current)`; otherwise add it, return `Added(current, replaced = false)`.
4. Otherwise: `current?.destroy()`, create `ExportCollection(newId(), part.batchId, part.batchSize, part.isTrackable)` with the part, return `Added(new, replaced = current != null)`. An untrackable part is a complete collection of one part.

A complete collection holds every index `0 until size`, so rule 3 returns `Duplicate` for every matching part: the set of entries is closed once complete (invariant I2). A `MigrationPart`'s index is always inside its size (the parser turns an out-of-range index into a single code).

### 2.1 Reasons (`totp/MigrationPayload.kt`)

`MigrationEntry.Kind` becomes `TOTP, HOTP, UNKNOWN_TYPE, UNSUPPORTED_ALGORITHM, UNSUPPORTED_DIGITS, BAD_SECRET`. `readAccount` keeps its check order and returns: type 1 → `HOTP`; type other than 2 → `UNKNOWN_TYPE`; algorithm not 0–3 → `UNSUPPORTED_ALGORITHM`; digits not 0–2 → `UNSUPPORTED_DIGITS`; no secret or a length outside 8–64 bytes → `BAD_SECRET`. Only `TOTP` carries a secret, as today. The KDoc of `MigrationEntry` names the reasons.

## 3. The importer (`totp/TotpImporter.kt`)

`importExported` is deleted. `ImportReport` becomes `class ImportReport(val saved: Int, val failed: Int)`.

```kotlin
/**
 * The confirmed export (import-confirmation M1, M5, T4): every entry of [collection].importable goes into StrongBox
 * while its kind's state is *supported*, else into the TEE (strongbox-self-test M12), with no self-test, and is
 * saved with its part's channel and `imported = true`. Only after the prompt of [confirmed], which must be for this
 * collection. One entry's failure does not stop the others; it counts as failed. The `finally` zeroes every
 * secret of the collection, on every path.
 */
suspend fun importConfirmed(collection: ExportCollection, confirmed: UserConfirmed): ImportReport
```

The `require`s sit inside the `try`, so a mismatching id still zeroes the secrets (as `importExported` does today):

```kotlin
suspend fun importConfirmed(collection: ExportCollection, confirmed: UserConfirmed): ImportReport {
    try {
        require(confirmed.credentialId == collection.id) { "confirmation for another collection" }
        require(collection.complete && !collection.destroyed) { "collection not importable" }
        require(collection.channels.none { it == TotpChannel.TYPED }) { "an export is never typed" }
        return withContext(Dispatchers.IO) {
            requireWelcome()
            cleanup.done.await()
            var saved = 0; var failed = 0
            for (e in collection.importable) {
                if (importOne(e.entry, e.entry.secret!!, e.channel)) saved++ else failed++
            }
            Log.i(TAG, "TOTP: export ${collection.id} imported: $saved saved, $failed failed")
            ImportReport(saved, failed)
        }
    } finally {
        collection.destroy()
    }
}
```

`importOne` is unchanged: StrongBox while `hasStrongBox && state == SUPPORTED`, a StrongBox failure recorded and the same secret into the TEE, inside one `secret.use { }`, the alias deleted on failure and on cancellation, the row inserted with `insertImported`. It returns `true` on success and `false` after logging WARN `TOTP: export entry failed (<class>)`, and rethrows `CancellationException`, as today.

## 4. `AddCodeViewModel`

### 4.1 State

- `private var collection: ExportCollection?` replaces `batch` and `waiting`. Main thread only.
- `private var collectionCount = 0`; `newCollectionId() = "export-${++collectionCount}"`.
- `private val _importState = MutableStateFlow<ImportState?>(null)`; `val importState: StateFlow<ImportState?>`. The import screen shows while it is set.

`ImportState` and its rules are pure (`ui/codes/ImportFlow.kt`, new, JVM-tested):

```kotlin
/** One row of the import screen: the name the entry will be saved with (empty → `code_unnamed`) and its username. */
class ImportName(val name: String, val userName: String)
enum class IgnoreReason { HOTP, UNKNOWN_TYPE, ALGORITHM, DIGITS, SECRET }
class IgnoredName(val name: String, val userName: String, val reason: IgnoreReason)

sealed interface ImportState {
    /** The list and the question (M1). */
    class Confirm(
        val id: String,
        val toImport: List<ImportName>,
        val ignored: List<IgnoredName>,
        val reminder: Reminder,
        val skippedSingle: Int,
        val skippedOther: Int,
    ) : ImportState
    /** The prompt passed; the keys are being imported. */
    class Importing(val count: Int, val reminder: Reminder) : ImportState
    /** The report. */
    class Done(val saved: Int, val failed: Int, val reminder: Reminder) : ImportState
}

/** What `MainActivity` prompts for. */
class ImportPrompt(val id: String, val count: Int)

object ImportFlow {
    /** The import screen of [c]: names by `EntryText.defaultCodeName(issuer, userName)`, reasons by [reason], [reminder] of its channels. */
    fun confirm(c: ExportCollection, skippedSingle: Int, skippedOther: Int): ImportState.Confirm
    /** null for `TOTP`; HOTP, UNKNOWN_TYPE, ALGORITHM, DIGITS, SECRET for the other kinds. */
    fun reason(kind: MigrationEntry.Kind): IgnoreReason?
    /** `EXPORT` when any channel is `GALLERY` or `SHARED_IMAGE`, else `NONE` (totp-codes M42). */
    fun reminder(channels: Set<TotpChannel>): Reminder
    /** Only for a `Confirm` with at least one entry to import, while nothing is busy. */
    fun promptRequest(state: ImportState?, busy: Boolean): ImportPrompt?
    /** A prompt for [confirmedId] still applies: [state] is a `Confirm` of that id and [collectionId] is that id. */
    fun accepts(state: ImportState?, collectionId: String?, confirmedId: String): Boolean
}
```

The import screen shows the username line only when it is not blank and differs from the name (the name falls back to the username when the issuer is empty).

### 4.2 Leaving and switching (T6)

`leave()` today serves two purposes. It is split:

- **`changeAddScreen()`** (public): `generation++`, `_busy = false`, `_scan`, `_received` and `_importState` cleared, `secretText = ""`, the pending entry discarded (as today), and a **complete** collection dropped (`dropCollection("screen changed")`). An incomplete collection stays.
- **`leave()`**: `changeAddScreen()`, then `dropCollection("left")`.
- **`dropCollection(why)`** (private): `collection?.destroy()`, `collection = null`, and INFO `TOTP: export discarded (<why>)` if there was one.

Callers:

| Caller | Call |
|---|---|
| `CodesRoute` back on an add screen, *Done* on the result screen, *Cancel* and *Done* on the import screen, `MainActivity`'s screen-lock gate, the check screen's `cancel`, `codeShown` → `Refused`, `checkKeyMissing`, `backgrounded` | `leave()` (unchanged) |
| `CodesRoute` *Use camera instead*, *Use text instead*, the result screen's *Scan next code*; `receivePictures`, `receiveLink` | `changeAddScreen()` (was `leave()`) |
| `importForCheck` on success, before `_pending` is set | `dropCollection("single code")`; also `_importState = null` |
| `importForCheck` on a non-stale failure whose `AddError` has `toList = true` (today only `WELCOME_NOT_ACCEPTED` → `code_error_internal`), before `onFailed` is called; this covers `dispatch`'s `Totp` branch (camera, picture, link) and `startTyped` | `dropCollection("left")` |
| `importPromptFailed` | `leave()` |

**Rule:** every `AddError(toList = true)` the view model sets is accompanied, in the same main-thread step, by `leave()` or `dropCollection("left")`, because `CodesRoute`'s error effect switches to the list without calling `leave()`. The setters are: `importForCheck`'s `toList` failure (row above), `codeShown` → `Refused` and `checkKeyMissing` (both call `leave()` today), `importPromptFailed` (`leave()`), and §4.5's import failures (the importer already owns the collection and zeroes it in its `finally`; `collection` is null since the confirmation). `importForCheck`'s other failures (`toList = false`) keep an incomplete collection, because the message shows on an add screen.

**`onCleared()`** (new override): `dropCollection("cleared")`, so a collection does not outlive its view model with its secrets intact (I3); a running import job is cancelled by `viewModelScope` and zeroes its own collection in the importer's `finally`.

`backgrounded(promptRunning)` is unchanged: it ends only a pending single entry that still holds its secret, which never coexists with a collection (a single code drops it). `batchDone()` is deleted (its *Done* button is gone).

### 4.3 One part: camera, one picture, a link

`dispatch` → `ScannedText.Migration` → `collectPart(part, channel, sink)` (replaces `importPart`):

```
r = ExportCollection.collect(collection, part, channel, ::newCollectionId); collection = r.collection
logCollect(part, r):   // private helper, also used by §4.4
     Added → "TOTP: export part <i+1>/<n> collected (<done>/<n>)" (+ "TOTP: export replaced by another export" if replaced)
     Duplicate → "TOTP: export part <i+1>/<n> already collected"
c = r.collection
if c.complete: viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) { confirmWhenKnown(c, sink, 0, 0, started = generation) }
else sink(Added → ScanState.Collected(c.done, c.size, ImportFlow.reminder(c.channels)),
          Duplicate → ScanState.Duplicate(c.done, c.size, ImportFlow.reminder(c.channels)))
```

The reminder comes from the collection's channels, so the red card does not depend on which channel delivered the last part (a part from a picture keeps it on for the whole export). The existing `reminder(channel, exportRead, codeRead)` stays for the single-code and non-export results.

**`confirmWhenKnown(c, sink, skippedSingle, skippedOther, started)`** (private suspend, T7; the one path for §4.3 and §4.4). With `UNDISPATCHED`, the known-states path runs synchronously inside `collectPart`:

```
if (capabilities.statesKnown(c.kinds)) { showConfirm(c, skips); return }
_busy = true; sink(ScanState.WaitingForStrongBox)
Log.i "TOTP: export waits for the StrongBox probe"
val known = try { capabilities.awaitKnown(c.kinds, probeRunning) }
            catch (e: CancellationException) { c.destroy(); if (collection === c) collection = null; throw e }
when {
    CheckFlow.isStale(started, generation) || collection !== c -> return   // whoever moved the generation or replaced the collection has zeroed it (T6)
    !known -> { val rem = ImportFlow.reminder(c.channels); dropCollection("probe unfinished"); _busy = false
                sink(ScanState.Message(R.string.export_strongbox_unfinished, rem)) }
    else -> showConfirm(c, skips)
}
```

The wait line is logged only when something actually waits, and the camera card or result screen shows *Waiting for the StrongBox test…* during the wait.

**`showConfirm(c, skips)`**: `_busy = false`, `_scan = null`, `_received = null`, `_importState = ImportFlow.confirm(c, skips)`; INFO `TOTP: export complete: <t> to import, <x> not imported`.

### 4.4 Several pictures (T8)

The loop of `receiveSeveral` keeps its order and its outcomes, but a `Migration` part goes through `ExportCollection.collect` (synchronous) instead of `importPartAwait`. Today's loop checks the generation only before each read and after the loop; `readAccepted` suspends while the picture is decoded, so a picture that finishes after the user left would still reach `collect` and create or extend a collection after `leave()` or `changeAddScreen()`. The loop therefore checks again **after the read, before anything is parsed**:

```kotlin
for ((i, uri) in uris.withIndex()) {
    if (CheckFlow.isStale(started, generation)) {
        Log.i(TAG, "Receive: left; ${uris.size - i} pictures not read"); return@launch
    }
    val picture = readAccepted(uri)
    if (CheckFlow.isStale(started, generation)) {               // new: before ScannedText.classify, so no TotpSecret exists yet
        Log.i(TAG, "Receive: left; ${uris.size - i} pictures not read"); return@launch
    }
    val outcome = if (picture !is PictureText.Text) PictureOutcome.OTHER else when (val s = ScannedText.classify(picture.text, channel)) {
        is ScannedText.Totp -> { s.source.secret.destroy(); PictureOutcome.SINGLE_CODE }
        is ScannedText.Migration -> {
            val r = ExportCollection.collect(collection, s.part, channel, ::newCollectionId)
            collection = r.collection
            logCollect(s.part, r)                                // §4.3's lines: collected / already collected / replaced
            if (r is Collect.Added) PictureOutcome.COLLECTED else PictureOutcome.OTHER
        }
        ScannedText.Hotp, ScannedText.InvalidTotp, ScannedText.NotTotp -> PictureOutcome.OTHER
    }
    outcomes += outcome
}
if (CheckFlow.isStale(started, generation)) { Log.i(TAG, "Receive: left; 0 pictures not read"); return@launch }
```

The picture read last before the stop counts among the pictures not read, because its text is dropped unparsed. Between the second check and `collect` nothing suspends, so a part is collected only while the generation it started with still holds. `logCollect(part, r)` is a private helper shared with §4.3's `collectPart`, which writes the same lines (`TOTP: export part <i+1>/<n> collected (<done>/<n>)`, `TOTP: export replaced by another export`, `TOTP: export part <i+1>/<n> already collected`). `PictureOutcome.IMPORTED` is renamed `COLLECTED`. After the loop, `severalEnd(progress, outcomes)` (pure, `ReceivedRules.kt`) decides:

```kotlin
class Progress(val done: Int, val size: Int, val reminder: Reminder) { val complete get() = done >= size }
sealed interface SeveralEnd {
    class Confirm(val skippedSingle: Int, val skippedOther: Int) : SeveralEnd
    class Show(val state: ScanState) : SeveralEnd
}
fun severalEnd(progress: Progress?, outcomes: List<PictureOutcome>): SeveralEnd
    // progress complete     → Confirm(counts)
    // progress incomplete   → Show(Collected(done, size, progress.reminder, skippedSingle, skippedOther))
    // no progress           → Show(Skipped(skippedSingle, skippedOther))
```

`progress` is `collection?.let { Progress(it.done, it.size, ImportFlow.reminder(it.channels)) }`, the **current** collection's, or null without one. So a pick without any export part, while an earlier incomplete collection exists (part 1 by camera, then two pictures of single codes), shows that collection's progress with the skip lines, and keeps the red card when an earlier part came from a picture. A collection is never complete at the start of a pick, because `receivePictures` calls `changeAddScreen()`, which zeroes a complete one. `Confirm` → `confirmWhenKnown(c, sink, skippedSingle, skippedOther, started)` inline (the loop is already a job). `severalReport` is deleted.

### 4.5 The prompt and the import (T2, T4, T10, T11)

- **`importPrompt(): ImportPrompt?`** = `ImportFlow.promptRequest(_importState.value, _busy.value)`.
- **`importConfirmed(confirmed: UserConfirmed)`**: if `!ImportFlow.accepts(_importState.value, collection?.id, confirmed.credentialId)` → INFO `TOTP: export confirmation no longer applies`, return. Otherwise: `val c = collection!!`; **`collection = null` first**, so no later `leave()` can zero secrets the importer is reading (I4); `_importState = Importing(count, reminder)`, `_busy = true`, `started = generation`; INFO `TOTP: export confirmed; importing <t> codes`; in a `viewModelScope.launch(start = CoroutineStart.UNDISPATCHED)` job, so the importer's `try/finally` is entered before anything can cancel the job (as the existing imports do; after `collection = null` the importer's `finally` is the only thing left that zeroes the secrets), `importer.importConfirmed(c, confirmed)`:
  - success, stale → INFO `TOTP: export import finished after the user left; no report`;
  - success → `_busy = false`, `_importState = Done(saved, failed, reminder)`;
  - `TotpKeyException` or `Exception` (not `CancellationException`):
    - stale → log only: ERROR `TOTP: export import failed (<class>)` for a non-`TotpKeyException` (the importer logs a `TotpKeyException`'s cause itself); nothing else;
    - not stale → `_busy = false`, `_importState = null`, `_error = if (e is TotpKeyException && e.reason == WELCOME_NOT_ACCEPTED) importError(e.reason) else AddError(R.string.code_error_import, toList = true)`, plus the ERROR line for a non-`TotpKeyException`;
  - `CancellationException` → rethrow (the importer zeroed everything).

  Every non-stale path resets `_busy`, so the camera's `onScanned` and the text screen's *Continue* work again after a failure (the route's error effect switches to the list without calling `leave()`).
- **`importPromptFailed(id)`**: if the state is the `Confirm` of `id` → `leave()` (which logs `TOTP: export discarded (left)`), then `_error = AddError(import_cancelled, toList = true)`. Otherwise ignored.

## 5. Screens

### 5.1 `ImportScreen.kt` (new, T1)

`ImportScreen(state: ImportState, busy: Boolean, snackbarHostState, onBack, onImport, onCancel, onDone)`. A `Scaffold` with a `TopAppBar` (`import_title`, back arrow → `onBack`) and a snackbar host, no navigation bar. The body is a `LazyColumn` with `contentPadding = 16.dp` and `spacedBy(16.dp)`:

**`Confirm`:**
1. `import_confirm_intro` (`bodyLarge`).
2. If `toImport` is not empty: heading `import_list_heading`(n) (`titleMedium`, `Modifier.semantics { heading() }`), then one Material 3 `ListItem` per entry: headline the name or `code_unnamed`, supporting text the username (§4.1 rule). Else `import_nothing`.
3. If `ignored` is not empty: heading `import_ignored_heading`(n) (same style), then one `ListItem` per entry: headline the name or `code_unnamed`, supporting text the username (same rule) and the reason (`import_ignored_hotp`, `_type`, `_algorithm`, `_digits`, `_secret`) on its own line.
4. `pictures_skipped_single` and `pictures_skipped_other` (`bodyMedium`) when non-zero.
5. `PictureReminder(reminder)`.
6. If `toImport` is not empty: `Button` `import_confirm_button`(n), full width, enabled while `!busy` → `onImport`; `OutlinedButton` `cancel` → `onCancel`. Else `Button` `done` → `onDone`.

**`Importing`:** a centred `CircularProgressIndicator`, then `PictureReminder(reminder)`; no buttons (back leaves, §4.5).

**`Done`:** a `Card` with `import_done`(saved) and, if `failed > 0`, `import_failed`(failed), as `Notice` lines; then `code_import_description` (totp-codes M49); `PictureReminder(reminder)`; `Button` `done` → `onDone`.

TalkBack reads the headings as headings and each `ListItem` as one node.

**TalkBack after the import prompt:** no focus is moved and no live region is added. TalkBack's focus returns to *Back* after the prompt (talkback-focus-after-prompt's finding); the `TopAppBar` title *Import codes* is its own stop after *Back* (as `check_title` on the check screen, talkback-focus-after-prompt check 239), and the report card is the first item after the title, so two swipes right from *Back* read "2 codes imported." (the first reads "Import codes"). A polite live region on the `Done` card was considered and rejected: Compose sends live-region events only for property changes of a node that already existed in the previous semantics snapshot (strongbox-self-test T14), and the card is new; an always-composed status node across `Importing` → `Done` would announce only if the `Importing` state survived at least one semantics check (about 100 ms), which a one-code TEE import may not. talkback-focus-after-prompt's delivery rules (M5) apply only to codes, so this spec adds no focus move. Device check 245(e) checks that the report is reached by at most two swipes.

### 5.2 `CodesRoute.kt`, `CameraRules.kt`

- `CodesScreen` gains `IMPORT`; `ADD_SCREENS` gains it.
- `val importState by addVm.importState.collectAsStateWithLifecycle()`. The derive effect becomes `LaunchedEffect(screen, pending, importState, received)`:

  ```kotlin
  when {
      pending != null -> if (screen != CodesScreen.CHECK) { screen = CodesScreen.CHECK; selectedId = null }
      importState != null -> if (screen != CodesScreen.IMPORT) { screen = CodesScreen.IMPORT; selectedId = null }
      received != null -> if (screen != CodesScreen.RESULT) { screen = CodesScreen.RESULT; selectedId = null }
      screen == CodesScreen.CHECK || screen == CodesScreen.RESULT || screen == CodesScreen.IMPORT -> screen = CodesScreen.LIST
  }
  ```

  So a share or link that completes an export while the DETAIL screen shows leaves no selected code behind.
- `importShown = importState?.takeIf { screen == CodesScreen.IMPORT }`; the branch after the check screen composes `ImportScreen(importShown, addBusy, snackbarHostState, onBack = leaveAdd, onImport = onImportPrompt, onCancel = leaveAdd, onDone = leaveAdd)`; `listShown` also requires `importShown == null`.
- *Use camera instead*, *Use text instead* and *Scan next code* call `addVm.changeAddScreen()` instead of `addVm.leave()`. The camera's `onDone` and `ResultScreen`'s `onBatchDone` are removed.
- New parameter `onImportPrompt: () -> Unit`.

### 5.3 Camera and result screens

- **`ScanState`**: `Report` is removed. New: `class Collected(val done: Int, val size: Int, val reminder: Reminder = Reminder.NONE, val skippedSingle: Int = 0, val skippedOther: Int = 0)` and `class Skipped(val skippedSingle: Int, val skippedOther: Int)`.
- **`ScanResult`**: `Collected` → lines: the skip lines when non-zero, `batchProgress`(done, size), `import_collect_note`. `Duplicate` → `import_batch_duplicate`, `batchProgress`, `import_collect_note`. `Skipped` → the skip lines.
- **`CameraScreen`**: the exhaustive `when (scan)` in `CameraResult` becomes: `Message` → *Scan again* (unchanged); `Collected` and `Duplicate` → *Scan next code* (`onScanAgain`); `Importing`, `WaitingForStrongBox`, `TooMany`, `Skipped` → no button (the camera never produces the last two). `onDone`, the `Report` branch, `val imported = scan is ScanState.Report` and the `code_import_description` line are removed.
- **`ResultScreen`**: the exhaustive `when (state)`: `Importing`, `WaitingForStrongBox` → no button (back leaves); `Message`, `TooMany`, `Skipped` → *Done*; `Collected`, `Duplicate` → `NextButtons`. The `code_import_description` line and `onBatchDone` are removed. `reminderOf`: `Message`, `Duplicate`, `Collected` → their reminder; `Importing`, `WaitingForStrongBox`, `TooMany`, `Skipped` → `NONE`.

### 5.4 `MainActivity.kt`

- The view switch keys on `received != null || pending != null || importState != null`, so a share or link that completes an export opens the Codes view.
- **`promptImport()`**, passed as `onImportPrompt`:

```kotlin
private fun promptImport() {
    if (confirming?.isActive == true) return                        // one prompt at a time
    val request = addVm.importPrompt() ?: return
    confirming = lifecycleScope.launch {
        val confirmed = try {
            BiometricAuth.confirm(
                this@MainActivity,
                title = resources.getQuantityString(R.plurals.prompt_import_title, request.count, request.count),
                subtitle = getString(R.string.prompt_import_subtitle),
                credentialId = request.id,
            )
        } catch (e: AuthenticatorException) {
            ProviderErrors.log("MainActivity", e)                    // cancel → DEBUG
            addVm.importPromptFailed(request.id)
            return@launch
        } catch (e: CancellationException) {
            throw e                                                  // rotation: the import screen stays (T10)
        } catch (e: Exception) {
            ProviderErrors.log("MainActivity", AuthenticatorException(Reason.Internal, "import prompt failed", e))
            addVm.importPromptFailed(request.id)
            return@launch
        }
        addVm.importConfirmed(confirmed)
    }
}
```

- `onStop` is unchanged.

### 5.5 `provider/BiometricAuth.kt`

Only the KDoc of `UserConfirmed` changes: the proof is for a passkey, a code or an export's collection id (`credentialId`).

## 6. Strings

Literal "KeltKey" as in the neighbouring add-screen texts. Every key in every catalog folder of `i18n/LANGUAGES.md` and in `i18n/TRANSLATION_KEYS.md` (*TOTP codes* section), each with a context per `keltkey-i18n.md`.

**New**

| Key | English |
|---|---|
| `import_title` | Import codes |
| `import_confirm_intro` | Import these codes only if they come from your own export. Any app or web page can pass an export to KeltKey. |
| `import_list_heading` (plurals) | one: %d code to import · other: %d codes to import |
| `import_ignored_heading` (plurals) | one: %d entry is not imported · other: %d entries are not imported |
| `import_ignored_hotp` | Counter-based code (HOTP): not supported |
| `import_ignored_type` | Unknown code type |
| `import_ignored_algorithm` | Unsupported algorithm |
| `import_ignored_digits` | Unsupported number of digits |
| `import_ignored_secret` | Invalid secret key |
| `import_nothing` | This export holds no code that KeltKey can add. |
| `import_confirm_button` (plurals) | one: Import %d code · other: Import %d codes |
| `prompt_import_title` (plurals) | one: Import %d code · other: Import %d codes |
| `prompt_import_subtitle` | From an export of another authenticator app |
| `import_cancelled` | Nothing was imported. |
| `import_collect_note` | KeltKey adds nothing until it has read every QR code of the export and you confirm. |
| `import_failed` (plurals) | one: %d code could not be imported. · other: %d codes could not be imported. |

**Changed text:** `received_batch_progress` → "%1$d of %2$d QR codes of the export are read. Add the missing ones with the camera or from pictures."; `export_strongbox_unfinished` → "The StrongBox test could not finish, so KeltKey added nothing from this export. Add it again later."

**Changed context only:** `import_done` (now on the import screen after the import), `import_batch_progress`, `import_batch_duplicate`, `pictures_skipped_single`, `pictures_skipped_other` (also on the import screen; drop the reference to `import_skipped_invalid`), `export_waiting_strongbox` (shown once the export is complete, before the import screen), `code_import_description` (on the import screen after the import, no longer on the camera and result screens), `picture_delete_export` (also on the import screen), `done`, `cancel`, `code_unnamed` (also on the import screen).

**Removed:** `import_skipped_hotp`, `import_skipped_invalid`.

## 7. Error handling, per operation

| Operation | Failure | Recoverable? | What the user gets | Log |
|---|---|---|---|---|
| Parse an export text | malformed payload | yes, scan or share again | `qr_invalid_code` / `link_invalid_code` (unchanged) | INFO `TOTP: scanned InvalidTotp` |
| `ExportCollection.collect` | `TYPED` channel | fatal, programming error | crash (`IllegalArgumentException`), never reached from the VM | — |
| StrongBox wait | probe ends with a state still *unknown* | yes, add the export again later | `export_strongbox_unfinished`; collection zeroed | INFO `TOTP: export discarded (probe unfinished)` |
| StrongBox wait | view model cleared (`CancellationException`) | — | nothing; collection zeroed | none |
| Import prompt | `AuthenticatorException` (user cancel, lockout, no screen lock, internal) | yes, read the export again | Codes list, snackbar `import_cancelled`; collection zeroed | `ProviderErrors.log` (DEBUG for a cancel); INFO `TOTP: export discarded (left)` |
| Import prompt | other `Exception` from `BiometricPrompt` | as above | as above | ERROR via `ProviderErrors.log(Internal)` |
| Import prompt | `CancellationException` (activity destroyed, rotation) | yes | the import screen stays; *Import* prompts again | none |
| Prompt result | collection replaced or ended meanwhile | — | nothing imported; the screen shows whatever replaced it | INFO `TOTP: export confirmation no longer applies` |
| Single code's `importForCheck` while parts are collected | Welcome not accepted (`toList = true`) | fatal for this code and the collection | Codes list, snackbar `code_error_internal`; collection zeroed | existing ERROR line; INFO `TOTP: export discarded (left)` |
| Picture read in the several-pictures loop | user left during the read (stale generation) | — | nothing; the picture is not parsed, no collection is touched | INFO `Receive: left; <n> pictures not read` (existing) |
| `importConfirmed` | Welcome not accepted | fatal for this export | Codes list, snackbar `code_error_internal`; collection zeroed | ERROR `TOTP: import refused; the Welcome page is not accepted` (existing) |
| `importConfirmed` | one entry's Keystore import or row insert fails | per entry | counted in `import_failed`; its alias deleted | WARN `TOTP: export entry failed (<class>)` (existing) |
| `importConfirmed` | id mismatch, incomplete or destroyed collection | fatal, programming error | Codes list, snackbar `code_error_import` | ERROR `TOTP: export import failed (IllegalArgumentException)` |
| `importConfirmed` | cancelled (view model cleared) | — | entries saved so far stay; the current alias is deleted; all secrets zeroed | none |
| `importConfirmed` failure after the user left (stale generation) | any of the above | — | nothing shown; `_busy` already reset by `leave()`/`changeAddScreen()` | the ERROR line for a non-`TotpKeyException` only |
| View model cleared while a collection is held | — | — | nothing; collection zeroed in `onCleared` | INFO `TOTP: export discarded (cleared)` |
| Import after the user left | — | — | entries saved; no report | INFO `TOTP: export import finished after the user left; no report` |
| Process death at any point | — | — | nothing pending survives; aliases without a row are removed at the next start (totp-codes M11) | INFO `TOTP: cleanup removed <n> aliases` (existing) |

## 8. Validation, invariants and their owners

**External input** (all channels; unchanged rules, listed because the import screen now shows their results): a link is read only when `acceptsLink` (at most 8192 characters, scheme `otpauth-migration://` or `otpauth://`, any case); a picture only from a `content://` URI of another app (`acceptsShareUri`), at most 20 per pick or share, decoded within 2560 px. `MigrationPayload.parse` requires the `data` parameter, valid base64 and a well-formed protobuf, else the whole text is `InvalidTotp`. Per account: §2.1's checks; issuer cleaned to at most 64, username to at most 128 UTF-16 units (`EntryText.clean`). `batch_size < 1` or an index outside it makes a single-part export. `batch_size` has no upper limit: an export claiming more parts than it has never completes, shows its progress, and the user leaves it with back.

| # | Invariant | Owner | Why there |
|---|---|---|---|
| I1 | No imported key exists without a passed prompt for exactly its collection. | `TotpImporter.importConfirmed` (requires the `UserConfirmed` of the collection id); `AddCodeViewModel.importConfirmed` (`ImportFlow.accepts`) | The importer is the only place that creates TOTP keys, for every channel. The signature makes a call without a `UserConfirmed` a compile error; only `BiometricAuth.confirm` constructs one (by convention, as passkey-trash M5; the constructor is `internal`, so module code could construct one); T12 guards the importer's API. The view model's check drops a stale prompt before anything runs. |
| I2 | The imported set is the listed set. | `ExportCollection.collect` | A complete collection never grows; a different export is a new object with a new id. |
| I3 | Every secret of a collection is zeroed on every way out. | `ExportCollection.destroy` (idempotent), called by `AddCodeViewModel` on every abandonment (§4.2, including `onCleared`) and by the importer's `finally` (entered at once through `CoroutineStart.UNDISPATCHED`) | One object holds all secrets of an export, so one call zeroes them. |
| I4 | One owner of a collection at a time. | `AddCodeViewModel.importConfirmed` (sets `collection = null` before the call) | Otherwise a `leave()` during the import would zero a secret the Keystore is still reading. |
| I5 | An imported key goes into StrongBox while its kind is *supported*, else into the TEE. | `TotpImporter.importOne` (unchanged) | strongbox-self-test M12. |
| I6 | No add screen outlives the screen-lock gate. | `MainActivity` (unchanged `addVm.leave()`) | `leave()` now also zeroes the collection. |

## 9. Testability

**JVM unit tests** (JUnit 4, no new dependency):

- `totp/ExportCollectionTest.kt` (new): a trackable part starts a collection; further parts of the same batch raise `done`; a duplicate index returns `Duplicate` and zeroes that part's secrets (`TotpSecret.isDestroyed`); a part of another batch returns `Added(replaced = true)` and zeroes the old collection; an untrackable part is complete at once and replaces a tracked one; a complete collection returns `Duplicate` for every part of its batch and never changes `entries`; `importable` and `ignored` split by kind, in index order; `kinds`; `destroy` zeroes all and is idempotent; `TYPED` throws.
- `ui/codes/ImportFlowTest.kt` (new): `confirm` names via `defaultCodeName` (issuer, else username, empty kept); one reason per kind; `reminder` is `EXPORT` exactly when a picture channel is among the channels; `promptRequest` is null without a `Confirm`, with nothing to import, or while busy; `accepts` only when the state's id, the collection's id and the confirmed id are equal.
- `ui/codes/ReceivedRulesTest.kt`: the `severalReport` tests become `severalEnd` tests: complete → `Confirm` with the skip counts; incomplete → `Collected` with `done`, `size`, the skip counts and the **progress's** reminder (an `EXPORT` reminder passes through even when the pick held no export part); no progress → `Skipped`; and the case "incomplete collection, pick without an export part" (outcomes only `SINGLE_CODE`/`OTHER`) → `Collected`, not `Skipped`.
- `totp/MigrationPayloadTest.kt`: the `INVALID` assertions name their new kinds (MD5 → `UNSUPPORTED_ALGORITHM`, digits 3 → `UNSUPPORTED_DIGITS`, type 0 and 3 → `UNKNOWN_TYPE`, wrong secret lengths → `BAD_SECRET`).
- `totp/ScannedTextTest.kt`: the same export text gives `Migration` for `CAMERA`, `GALLERY`, `SHARED_IMAGE` and `SHARED_LINK`.
- `totp/TotpImporterApiTest.kt` (new, T12): by reflection over `TotpImporter::class.java.methods`.
- `i18n/TranslationCatalogTest` (existing) for the strings.

Together these show that every channel's export ends in a collection, that a collection only leads to a key through `importConfirmed`, and that `importConfirmed` needs the prompt's token for the same collection.

**Not unit-testable here:** `AddCodeViewModel`'s coroutines (no coroutine-test or Robolectric dependency; the project tests only pure rules), the Compose screens and the prompt. They are covered by build, lint and device checks 245–252.

## 10. Edge cases

| Situation | Behaviour |
|---|---|
| Export with only HOTP or unsupported entries, or with no entries | Import screen with `import_nothing`, the not-imported list, *Done*; no prompt. |
| Several pictures, two different exports | The export read last wins; the earlier one is zeroed (`replaced`). |
| A single code scanned while parts of an export are collected | The check screen opens; the collection is zeroed (`single code`). |
| Back to the list after part 1 of 3 | Zeroed; a later scan of any part starts a new collection at 1 of 3. |
| Part 1 by camera, *Use a picture instead* for parts 2 and 3 | One collection, one import screen; entries saved with their own channel; the red reminder card shows because a part came from a picture. |
| Export shared picture by picture from another app | KeltKey goes to the background between the shares; the collection stays (T6). |
| A share or link arrives while the import screen shows | `changeAddScreen()` zeroes the shown collection; the new input is read; a prompt still open for the old one imports nothing (T11). |
| Rotation on the import screen | The view model keeps the state; same list. |
| Rotation during the prompt | Prompt gone, screen stays, nothing zeroed (T10). |
| Background on the import screen, return | Same screen, same list. |
| Home or screen off while the prompt is open | androidx `BiometricFragment` cancels the authentication when the activity stops without a configuration change: `ERROR_CANCELED` → `UserCancelled` → `importPromptFailed`. Codes list, "Nothing was imported.", collection zeroed (R1.7). Unlike T6's background rule, which applies while no prompt is open. |
| Part 1 by camera, then a pick of only single-code pictures | The result screen shows the collection's progress with "1 picture skipped…" (T8); the collection stays. |
| Back, a share or a link while a picture of several is being read | The loop stops before that picture is parsed (§4.4); nothing is added to any collection. After back, the collection `leave()` zeroed stays gone; after a share or link, the newer input's collection is not touched by the old loop. |
| One picture without an export part (no QR code, unreadable, a single HOTP code, not TOTP), or a link that is not an export, while parts are collected | Intended: the message on the result screen with *Done*; *Done* or back ends the collection (R3.6), so the export is read again from its first part. The camera instead shows the message with *Scan again* and keeps the collection, because the camera screen stays an add screen. A single TOTP code reaching the check screen ends it anyway (`single code`). |
| A single code's import fails with a `toList` error (Welcome not accepted) while parts are collected | Codes list with `code_error_internal`; the collection is zeroed (`dropCollection("left")`, §4.2). |
| Import fails (Welcome not accepted, programming error) | Codes list with the snackbar; `_busy` reset, so the next "+" scans normally. |
| Back during *Importing* | List at once; the import runs to its end and saves; no report. |
| Two taps on *Import* | `confirming` lets one prompt run. |
| A very long list | `LazyColumn`. |
| Names that look like real services | Shown as they are, cleaned of control and formatting characters; the intro says to import only the user's own export. |
| Entries already stored | Imported again as further entries (unchanged). |

## 11. Logging

INFO, never with names, secrets, URIs or link texts: `TOTP: export part <i>/<n> collected (<done>/<n>)`, `TOTP: export part <i>/<n> already collected`, `TOTP: export replaced by another export`, `TOTP: export waits for the StrongBox probe`, `TOTP: export complete: <t> to import, <x> not imported`, `TOTP: export confirmed; importing <t> codes`, `TOTP: export <id> imported: <saved> saved, <failed> failed`, `TOTP: export discarded (<left | screen changed | single code | probe unfinished | cleared>)`, `TOTP: export confirmation no longer applies`, `TOTP: export import finished after the user left; no report`. ERROR `TOTP: export import failed (<class>)`. The existing `TOTP: saved <id8> (<CHANNEL>, IMPORTED, <LEVEL>)` and `TOTP: export entry failed (<class>)` stay. The line `TOTP: export part <i>/<n>: <saved> saved, …` is gone.

## 12. Documentation

- **README**, paragraph *Codes*: replace "Entries from an export get no check screen, no prompt and no self-test: each goes into StrongBox while its algorithm is *Supported* and into the TEE while it is *Not supported*. An export part with an algorithm that is still *Not tested yet* waits, with *Waiting for the StrongBox test…* on the result screen, and continues on its own; if the probe ends without a state for it, KeltKey adds nothing from that QR code and asks you to add it again later." by: "An export is added only after the **import screen**: KeltKey first reads every QR code of the export, from the camera, pictures, shares or links, and shows how many are still missing; then it lists the names of the codes it will import and of the entries it will not import, with the reason (HOTP, unknown type, unsupported algorithm or number of digits, invalid secret key). *Import N codes* asks for one fingerprint, face or screen-lock confirmation for the whole export, and only then are the keys created: each goes into StrongBox while its algorithm is *Supported* and into the TEE while it is *Not supported*, with no self-test. *Cancel*, back, a cancelled confirmation or going back to the Codes list adds nothing and wipes the secrets. If an algorithm of the export is still *Not tested yet*, *Waiting for the StrongBox test…* shows before the import screen; if the probe ends without a state for it, KeltKey adds nothing from the export and asks you to add it again later."
- **README**, flowchart: replace the `part` node and its two edges by `cam -->|"part of an export, more missing"| cam`, `cam -->|"last part of an export"| import["Import screen"]`, `result -->|"last part of an export"| import`, `import -->|"Import, confirmation"| report["Import report"]`, `report -->|"Done"| list`, `import -->|"Cancel, back or confirmation cancelled"| list`; the sentence above it ends "…; a single code is saved only after the check screen, an export only after the import screen:".
- **README**, *Pictures and links*: replace "the Welcome gate and KeltKey's checks of the QR code's content are the only barriers. A single code is never saved without the check screen, but an export is saved at once, so an app or a page can add entries whose secret it knows; such entries give it access to no account, and you delete them like any other entry." by "the Welcome gate, KeltKey's checks of the QR code's content and your confirmation are the barriers. A single code is never saved without the check screen, and an export never without the import screen, which lists the names of its codes, and one confirmation for the whole export. Check those names: an app or a page can hand KeltKey an export whose secrets it knows. Such entries give it access to no account, and you delete them like any other entry."
- **README**, *TOTP secrets*: "(for an export entry, until its key is imported)" → "(for an export, until you confirmed the import and its keys are imported; every QR code of a multi-part export is held until then)"; "when the code is abandoned" → "when the code or the export is abandoned".
- **README**, *Maintainer-verified checks*: checks 245–252 after they ran.
- **ROADMAP**, below goal 7: "   - **7a. Confirm every import** — a Google Authenticator export, from the camera, a picture, a share or a link, is added only after a screen lists the names of the codes to import and of the entries that are not imported, with the reason, and one fingerprint, face or screen-lock confirmation for the whole export; all QR codes of a multi-part export are collected in memory first, and cancelling stores nothing and wipes the secrets. Imported codes go into StrongBox where its test found it supported, otherwise into the TEE. Specified in [requirements](.kiro/specs/import-confirmation/requirements.md) and the [decision log](.kiro/specs/import-confirmation/design.md). Implemented in code; the device test is outstanding (see the [device-test checklist](.kiro/specs/import-confirmation/device-test.md))."
- **KDoc**: every comment that cites totp-codes T9 or strongbox-self-test T11 for the export flow (`AddCodeViewModel`, `TotpImporter`, `ScanResult`, `ResultScreen`, `CameraScreen`, `ReceivedRules`) cites this spec instead.

## 13. Files

Main: `totp/MigrationPayload.kt`, `totp/ExportCollection.kt` (new), `totp/TotpImporter.kt`, `provider/BiometricAuth.kt` (KDoc), `ui/codes/ImportFlow.kt` (new), `ui/codes/ImportScreen.kt` (new), `ui/codes/AddCodeViewModel.kt`, `ui/codes/ReceivedRules.kt`, `ui/codes/ScanResult.kt`, `ui/codes/ResultScreen.kt`, `ui/codes/CameraScreen.kt`, `ui/codes/CameraRules.kt` (`CodesScreen.IMPORT`), `ui/codes/CodesRoute.kt`, `ui/MainActivity.kt`; `res/values/strings.xml` and the `strings.xml` of all 34 catalog folders; `i18n/TRANSLATION_KEYS.md`.
Tests: as §9.
Docs: `README.md`, `ROADMAP.md`, `.kiro/specs/import-confirmation/`.
No database, manifest, dependency or Gradle change. The totp-codes and strongbox-self-test specs are not edited (`keltkey-specs.md`: never modify an earlier spec); this decision log carries the overrides.
