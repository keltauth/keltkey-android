# KeltKey — Design: the saved code in view

Related: [requirements](requirements.md) · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [TalkBack focus design](../talkback-focus-after-prompt/design.md) ("talkback-focus-after-prompt M*n*", "… §*n*") · [TOTP codes design](../totp-codes/design.md) ("totp-codes M*n*")

**Citation style.** This spec's maintainer decisions are **M1–M7**, its technical decisions **T1–T4** (§2). Decisions of earlier specs are always qualified.

## 0. Decision log (authority)

| # | Decision | Overrules |
|---|---|---|
| M1 | **After a save the new row is in view, for every user.** It applies with TalkBack on or off, with or without the after-save dialog. A cancelled or failed save changes nothing. | talkback-focus-after-prompt M15, as far as a new row hidden by the search or off screen stays out of view and only a log line follows |
| M2 | **A search that hides the new row is cleared.** KeltKey empties the Codes search text. It shows no notice, no snackbar and no action to clear the search. | totp-codes M13 ("its own text, kept while the app runs"), as far as a save clears the Codes search text; talkback-focus-after-prompt M15 (`saved row hidden by filter`, no move) |
| M3 | **Scroll only when needed, to the top, without animation.** If the new row is not fully visible, the list jumps so the row is at the top of its viewport; near the end of the list it stops where the list ends. A fully visible row is not scrolled to. | — |
| M4 | **Display first, then the TalkBack timing.** The display is the same for every user: the search cleared if needed, the list with the row composed and laid out, and, if needed, the jump. Only then does the save start TalkBack's timing function (talkback-focus-after-prompt M17), which therefore follows the last change of the display, as at the row and the card. The timing function is TalkBack-only and handles no display. The jump does not wait for *OK* in the after-save dialog; the move still waits for KeltKey's window focus after *OK*. | talkback-focus-after-prompt M15 and M17, as far as the save's delivery was the first list state with the row |
| M5 | **No announcement of the cleared search.** TalkBack's reading of the new row after the move is enough. | — |
| M6 | **Input focus and keyboard unchanged.** KeltKey does not touch them. During a save the check screen replaces the Codes list, so the search field is not composed, holds no input focus and has no keyboard open. | — |
| M7 | **Dropped, never late.** Background or leaving the Codes list before the jump check drops the jump and the move, through the existing `cancelFocusMoves()`. No timeout. A newer save replaces a pending one. | — |

## 1. Today's behaviour

`MainActivity`'s collector of `AddCodeViewModel.saved` runs `focusSavedRow` only while TalkBack is on (talkback-focus-after-prompt §6.3). It waits for the first `codesVm.items` state with the new id (`awaitSavedList`) and checks once with `savedRowPlace`:

- `LISTED`: `moveFocusEarly` to `rowFocusTarget(id)`. If the row is outside the composed part of the lazy list, the frame search ends after `FOCUS_TARGET_FRAMES = 10` with `focus target row (save) not found` (F25).
- `HIDDEN_BY_FILTER`: the line `TalkBack: saved row hidden by filter`, nothing else.

With TalkBack off nothing happens after a save.

The `LazyListState` lives in `CodesRoute` (`rememberLazyListState()`); it survives the check screen, which replaces `CodeListScreen` in `CodesRoute`'s branch. The Codes search text is `MainActivity`'s saveable `codesQuery`; `codesQueryNow` reads it for the check.

## 2. Design

The save splits into the display, which runs for every user, and the TalkBack timing, which follows it (M4). The display is done by the caller, `MainActivity.revealSavedRow`. The timing function is the one of talkback-focus-after-prompt M17, used at all three sites. Its only addition is the `composed` flag (T4).

### Technical decisions

| # | Decision |
|---|---|
| T1 | **The jump check lives in `CodesRoute`, the order in `MainActivity`.** `CodesRoute` owns the `LazyListState` and the displayed sections. While it is composed, it registers a jump check `(id) -> SavedJump` with `MainActivity` (`registerSavedRowJump`, null on dispose), the way `codesQueryNow` is passed. The check reads the composed sections and the shown screen through `rememberUpdatedState`. `MainActivity` calls it at one point, right after the frame that laid out the list with the row. No request state, no deferred and no effect are involved. |
| T2 | **Visibility from the laid-out list, the jump handed to Compose.** The check reads `listState.layoutInfo`. The row is fully visible when its `LazyListItemInfo` (key = the id, `codeRowKey`) satisfies `offset >= viewportStartOffset` and `offset + size <= viewportEndOffset` (`IN_VIEW`). Otherwise it calls `listState.requestScrollToItem(index)` (`JUMP_REQUESTED`). That call does not scroll at once. It sets the requested position and invalidates the list's measure scope, so the jump is laid out in the next frame, without an animation and with the item at the top (M3; `foundation-android:1.12.1` sources, `LazyListState.kt` l. 419–456: `snapToItemIndexInternal(…, forceRemeasure = false)` → `measurementScopeInvalidator.invalidateScope()`). So the jump is a change handed to Compose, like `codeShown`'s state. If the Codes list is not shown or its sections do not hold the row, the check returns `NOT_SHOWN` and changes nothing. |
| T3 | **The index from the sections.** `savedRowIndex(sections, id)` is the row's index in the `LazyColumn`: its position in `sections.main`, plus one while `noCodesOutsideTrash` puts the empty-list item first (always false after a save, kept so the index stays correct). Null while the sections do not hold the id. |
| T4 | **The timing function starts after the display, with `composed` when there was no jump.** `awaitFocusMoveReady` and `moveFocusEarly` get `composed: Boolean = false`. The row and the card call them as before. The save calls them after the jump check (see the list after this table). |

**How the save calls the timing function (T4):**
- **Jump requested:** `composed = false`. The timing function's own frame is the frame that lays out the jump, and it arms the update wait when that frame ends (talkback-focus-after-prompt §4.2). A jump always moves visible nodes, so Compose sends an update after it. This removes the known limitation of talkback-focus-after-prompt M15.
- **No jump:** `composed = true`. The frame that composed and laid out the list has just ended, and the caller runs in the message right after it (`awaitFrameEnd`). The timing function therefore skips its frame wait and arms at once. Armed later, at the end of a further frame in which nothing changes, it could miss the insert's update, which Compose sends in a message right after the list's frame.

In both cases the update the move waits for comes after the last frame that changed the display. The saved row is a node TalkBack has not seen, so the move reads its current content (talkback-focus-after-prompt §4.2).

### 2.1 `MainActivity`

- The collector of `saved` runs `revealSavedRow(id, savedAt, savedWall)` for every save, not only while TalkBack is on (M1). It replaces `focusSavedRow`.
- `revealSavedRow`:
  1. Takes a ticket from `savedRowRun`.
  2. `awaitSavedList(id)`, unchanged; null (cancelled) logs `Codes: saved row dropped (cancelled)`.
  3. Logs `Codes: list updated after <n> ms`.
  4. `savedRowPlace(list, id, codesQueryNow())`:
     - `HIDDEN_BY_FILTER` clears the search through `codesQueryClear()` and logs `Codes: saved row hidden by filter, search cleared` (M2). The clear is composed in the same frame as the new list.
     - `NOT_FOUND` logs `Codes: saved row not found` and ends (defensive, as before).
  5. `awaitFrame()` and `awaitFrameEnd()`: the frame that composes and lays out the list with the row (talkback-focus-after-prompt §4.2), then the message right after it.
  6. If the ticket is no longer current, logs `Codes: saved row dropped (cancelled)` and ends (M7).
  7. Calls `savedRowJump(id)` and logs `Codes: saved row in view`, `Codes: jump to saved row` or `Codes: saved row not shown`.
  8. While TalkBack is on, the delivery: `moveFocusEarly("row (save)", …, composed = jump != JUMP_REQUESTED)`.
- `codesQueryClear` is set next to `codesQueryNow` in `setContent`'s `DisposableEffect`, and is a no-op outside it.
- `savedRowRun` counts saves and `cancelFocusMoves()` calls. `onLeave` and `onStop` call `cancelFocusMoves()` already, so a save that is still waiting for its frame is dropped before the jump (M7). After the jump check, the timing function's own waits are ended by `cancelFocusMoves()` as before.

### 2.2 `CodesRoute`

- New parameter `registerSavedRowJump: (((String) -> SavedJump)?) -> Unit` (T1).
- `listShown`: the same condition as the branch that composes `CodeListScreen` (no detail, text, camera, check or result screen).
- `DisposableEffect(listState)` registers `jumpToSavedRow` with the composed `listShown` and `sections` (`rememberUpdatedState`), and unregisters it on dispose.
- `jumpToSavedRow(id, listShown, sections, listState)`: T2 and T3.

### 2.3 `CodeListSections.kt`

- `enum class SavedJump { IN_VIEW, JUMP_REQUESTED, NOT_SHOWN }` (T2).
- `savedRowIndex(sections: CodeSections, id: String): Int?` (T3).
- `fullyVisible(offset: Int, size: Int, viewportStart: Int, viewportEnd: Int): Boolean` (T2).
- `SavedRow` and `savedRowPlace` stay; their KDoc points at this spec.

### Files

`ui/MainActivity.kt`, `ui/codes/CodesRoute.kt`, `ui/codes/CodeListSections.kt`, the KDoc of `AddCodeViewModel.saved`; after check 244, `README.md` (task 3). No strings, no resources, no database change.

## 3. Edge cases

| Situation | Behaviour |
|---|---|
| New row fully visible | No jump; `Codes: saved row in view`. With TalkBack the timing function arms at once (`composed`) and catches the insert's update. |
| New row below or above the visible part | Jump to the row at the top, or to the end of the list for one of the last rows; `Codes: jump to saved row`. With TalkBack the timing function's frame is the jump's. |
| Search text hides the new row | Search cleared, then as the two rows above. The whole list shows again, from the position the jump gives. |
| After-save dialog | Clear and jump happen under the dialog; after *OK* the list shows the row. With TalkBack the move follows the window focus after *OK*. |
| First code ever | The list appears with one row; no jump. |
| Background or Codes list left before the jump check | `cancelFocusMoves()`: no jump, no move; the search, if already cleared, stays empty. |
| Codes list not shown at the jump check | `Codes: saved row not shown`; no jump. With TalkBack the move ends with `focus target row (save) not found`. |
| A failed or cancelled save | `saved` is not set: nothing happens. |
