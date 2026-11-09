# KeltKey: TalkBack's focus and announcement after the BiometricPrompt

Research only, no code changes. Done on 2026-11-07 against the code of `strongbox-self-test` (commit `317ae4f`, merged in #43) and the device runs of checks 222 and 224 recorded in [its device test](../../.kiro/specs/strongbox-self-test/device-test.md). Source of the follow-up spec [talkback-focus-after-prompt](../../.kiro/specs/talkback-focus-after-prompt/requirements.md). The three cases below are: (1) a row opened on the Codes list, (2) the check screen's automatic prompt, (3) the check screen's *Show new code*.

Sources:
- TalkBack: `github.com/google/talkback`, `master` at `229212fd` (2026-03-23). Paths below are relative to that repo.
- Compose: `androidx/androidx`, `androidx-main`. The BOM `2026.09.00` jars were not in a local Gradle cache, so the exact released source could not be compared. Every behaviour used below has been in Compose for several releases. §9 (2026-11-08) uses the released `androidx.compose.ui:ui-android:1.12.1`: the `ui.aar` in the Gradle cache (bytecode) and its sources jar from Google Maven.
- Android framework (§9 only): `platform_frameworks_base`, GitHub mirror `aosp-mirror`, `main` at `1cdfff55`.

Paths are abbreviated:
- `TB/` = `talkback/src/main/java/com/google/android/accessibility/talkback/`
- `TU/` = `utils/src/main/java/com/google/android/accessibility/utils/`
- `CUI/` = `compose/ui/ui/src/`

## Summary

**How TalkBack chooses the focus after the prompt.** When KeltKey's window becomes active again, TalkBack places the focus itself. The app has no API for this, and Compose does not expose any of the inputs. TalkBack tries these steps in order and stops at the first one that finds a focusable node (`TB/focusmanagement/FocusFeedbackMapper.java` `mapWindowChangeToFocusAction`, l. 61–86):

1. **Restore from TalkBack's own focus history.** TalkBack takes the last node it focused in this window and tries to find it again. It first matches by unique id, then refreshes the old node by its id, then matches the node's path (class, index and text of the node and its ancestors).
2. **Follow input focus.** On phones this only applies to editable text fields.
3. **Initial focus.** A node with `requestInitialAccessibilityFocus` (API 34) gets the focus. Compose cannot set this flag. Without such a node, TalkBack takes the first focusable node in reading order whose text is not the window title.

**Q1, why case 3 works.** It is step 1, path matching. The *Show new code* button is removed when the code appears; its id is neither kept nor transferred. TalkBack walks up from the removed button to the closest ancestor that still exists unchanged: the code `Card`. The `Card` is a direct child of the check screen's `verticalScroll` column, which Compose reports as `android.widget.ScrollView`. Since the code arrived, the `Card` contains a non-clickable child with text: the always-composed wrapper with `contentDescription = code`. TalkBack's rules make such a node focusable: a top-level item of a scroll view that has something to speak. So TalkBack restores its focus to the card, which reads the code.

**Q2, why case 1 lands on (i).** The row's clickable `Row` keeps its semantics id. It is the same composable in both states, and its `LazyColumn` key is stable. The id does not help because:
- TalkBack skips the "same node by id" match for nodes inside a collection, and `LazyColumn` sets `collectionInfo`.
- The path match fails because the row's text changed (closed text → code), and its only sibling, the countdown bar, has no text.
- The ancestor that does match, the row's `Card`, is not focusable. Its only content is the clickable `Row`, so it has nothing of its own to speak.

Steps 2 and 3 then pick the first focusable node: the title "KeltKey Beta" is skipped because it equals the window title, so (i) gets the focus. `FLAG_SECURE` is not the cause, and neither are the claim/close rules (see Q2).

**Case 2, auto prompt on the check screen.** TalkBack never focused anything on the check screen before the prompt. The history therefore holds no node in the card, and step 3 picks *Back*, the first node in reading order.

**Why the earlier `FocusRequester` attempt failed.** A focus request makes Compose send `TYPE_VIEW_FOCUSED`. TalkBack drops that event while it considers the windows unstable after a window change (`TB/interpreters/AccessibilityFocusInterpreter.java` `onViewTargeted`, l. 245–257). The window counts as unstable for at least `WINDOW_CHANGE_DELAY_MS = 550` ms (`TU/input/WindowEventInterpreter.java` l. 106). A request made at `onWindowFocusChanged(true)` falls into that period. In addition, the old check-screen version made the code column `focusable()`. That made the column actionable, so the `Card` no longer had a non-clickable child to speak, and the restore described in Q1 could not have worked either.

**Q3, "KeltKey Beta".** This is the window title. TalkBack announces it on every return to the window (`TB/feedbackpolicy/ScreenFeedbackManager.java`, "single window mode"). The title is the activity label `@string/app_name`, which the debug build sets to `"$productName Beta"` (`app/build.gradle.kts:69`). This is standard TalkBack behaviour. A release build says "KeltKey".

**Q4, "Copy code" in the list announcement.** The live region sits on a node that merges its children (the clickable `Row`). For such a node, Compose does not put `contentDescription` on the node's accessibility info; it moves it into a fake child node. TalkBack's live-region speech then finds no description on the node, reads all its children, and for live-region events it includes clickable children too. That adds "Copy code" and, by the same rule, probably "Manage code". The check screen's wrapper does not merge its children, so its description stays on the node and TalkBack reads only the code. That is why the check screen announces only the code.

**Q5/Q6, recommendation.** No supported Compose API makes TalkBack restore onto a chosen node. The working, public mechanism is TalkBack's documented "follow input focus" behaviour, used **after** TalkBack has placed its own focus:
- Wait for the first `TYPE_VIEW_ACCESSIBILITY_FOCUSED` event in KeltKey's window after the prompt. The existing `AccessibilityFocusMoves` delegate already sees these events (check 234). Fall back to a timeout.
- Then request input focus on the target: the open `Row` in the list, the code `Card` on the check screen.

Also move the list's live region onto a non-merging wrapper inside the row, as on the check screen. The device output to expect is listed in §6.

---

## 1. TalkBack's decision after a window change

`TB/focusmanagement/FocusProcessorForScreenStateChange.java` `onScreenStateChangedInternal`:
- If the window already has a valid accessibility focus, TalkBack does nothing (`FAIL_HAS_VALID_FOCUS`). The prompt took the focus into its own window, so this never applies on return.
- Otherwise TalkBack emits `Interpretation.WindowChange`, delayed until `WINDOW_CHANGE_DELAY_MS` has passed. The comment there says TalkBack announces the window title first and hides the delay behind it.

`FocusFeedbackMapper.mapWindowChangeToFocusAction` (l. 73–85) builds the failover list `INITIAL_FOCUS_RESTORE` → `INITIAL_FOCUS_FOLLOW_INPUT` → `INITIAL_FOCUS_FIRST_CONTENT`. All three are implemented in `TB/actor/FocusActorForScreenStateChange.java`:

- **`restoreLastFocusedNode`** looks up `history.getLastFocusActionRecordInWindow(WindowIdentifier)`. The window identifier is window id + window title + pane title (`TB/focusmanagement/record/AccessibilityFocusActionHistory.java` l. 401–436). The lookup then calls `FocusActionRecord.getFocusableNodeFromFocusRecord(root, …)`. The node it finds must pass `shouldFocusNode`, `isVisibleToUser` and `isInWindow`.
- **`syncAccessibilityFocusAndInputFocus`** applies only to editable nodes on non-TV devices (`restrictFocusSyncToEditable() { return !isAndroidTv(); }`). This is why input focus on a row or card does nothing at this step.
- **`focusOnRequestInitialNodeOrFirstFocusableNonTitleNode`** first calls `traversalStrategy.focusInitial(root)`, which looks for `hasRequestInitialAccessibilityFocus` (`TU/traversal/OrderedTraversalController.java` l. 133). Without such a node it takes the first focusable node in reading order whose text is not the window title.

`TB/focusmanagement/record/FocusActionRecord.java` `getFocusableNodeFromFocusRecord` (l. 150–208) tries three matches:
1. **Unique id** (`AccessibilityNodeInfo.getUniqueId`, API 33). Compose never sets it; `AndroidComposeViewAccessibilityDelegateCompat` has no `setUniqueId`.
2. **The recorded node refreshed by its id.** Skipped when `isInCollection(node)`, with the comment "collection reuse views". `TU/AccessibilityNodeInfoUtils.java` `isInCollection` (l. 3034) is true for any ancestor with role list/grid or with `collectionInfo`.
3. **`NodePathDescription.findNodeToRefocus`** (`TB/focusmanagement/record/NodePathDescription.java` l. 96–137):
   - `findUpward` (l. 158–201) walks from the recorded node towards the root. It accepts the first path node for which at least three of {identity, index, content, adjacent text} still match.
   - Identity means `AccessibilityNodeInfo.hashCode()`, which is built from the source id (view id + virtual id) and the window id. For Compose that is the semantics id.
   - Content means class name + text. `NodeDescription.getText` (`…/record/NodeDescription.java` l. 210–228) uses the content description, or, for the end of the path, the descendants' texts.
   - Adjacent means the texts of the previous and next siblings; it needs at least one of them non-empty (`findChildBetweenText`).
   - `findDownward` (l. 288–333) searches below that ancestor for the old end of the path. It prunes every candidate scoring ≤ 1.1, and it returns an inner node only for a score ≥ 3.3.
   - If nothing better is found, the ancestor itself is returned, and it must still pass `shouldFocusNode`.

`TU/AccessibilityNodeInfoUtils.java` `shouldFocusNode` (l. 838 ff.) accepts a node in three cases:
- It is focusable or clickable.
- It is a **top-level scroll item that speaks**. A top-level scroll item is a node whose parent is scrollable or has role list/grid/ScrollView (`isTopLevelScrollItem`/`isScrollItem`, l. 1920 ff.). It speaks if it has text, or has non-clickable children with text (`isSpeakingNode`/`hasNonActionableSpeakingChildren`, l. 1001 ff.).
- It has text and no focusable ancestor.

## 2. Q1: case 3 (*Show new code*) step by step

Semantics tree of the check screen (`app/src/main/java/app/keltkey/ui/codes/CheckScreen.kt`):
- scroll `Column` (l. 110, `verticalScroll`). Compose sets `className = "android.widget.ScrollView"` whenever there is a vertical scroll range and a `ScrollBy` action, also when the content does not scroll (`CUI/androidMain/.../AndroidComposeViewAccessibilityDelegateCompat.android.kt` l. 1048–1057).
  - `Card` (l. 128). The Material3 `Surface` is a semantics node of its own: `semantics(mergeDescendants = false)` (`compose/material3/.../Surface.kt` l. 125).
    - wrapper `Column` (l. 134). Always composed, so the same layout node and the same semantics id in both states.
      - Without a code: the *Show code*/*Show new code* `Button`.
      - With a code: the cleared name/code column (`clearAndSetSemantics {}`), the copy `IconButton` and the cleared `CountdownBar`.

What TalkBack does on return. The recorded node is the `Button`, which no longer exists.

| Step | Node | Result |
|---|---|---|
| `findUpward` p0 | `Button` | Gone; no criterion matches. |
| `findUpward` p1 | wrapper | Identity ✓, index ✓. Content ✗ (none before, the code now). Adjacent ✗ (the `Card` has a single child, so no sibling texts). 2 of 4 → continue. |
| `findUpward` p2 | `Card` | Identity ✓, index ✓, content ✓ (no text before or after) → match. |
| `findDownward` | wrapper below the `Card` | Scores 1.1 (index only) → pruned. |
| Result | `Card` | `findNodeToRefocus` returns the `Card`. |
| `shouldFocusNode(Card)` | `Card` | ✓. Its parent is a ScrollView, and it has a non-clickable child with text (the wrapper with `contentDescription = code`). The copy button is clickable and does not count. |

TalkBack focuses the card and reads the wrapper's description, the code. The speech the user hears:
1. "code …": the live region event, sent while the prompt is closing.
2. "KeltKey Beta": the window title.
3. "code …" again: the focus readout of the restored card.

Q1 answers in short:
- **Not** the id of the last-focused node: the button is removed.
- **Not** input focus.
- **It is** TalkBack's focus history, matched by path. The stable ancestors keep their semantics ids (`SemanticsNode.id = layoutNode.semanticsId`, `CUI/commonMain/.../semantics/SemanticsNode.kt` l. 257), and the code turns the `Card` into a speaking top-level scroll item.

The node to focus is the `Card`, not the wrapper. The wrapper has a focusable ancestor (the `Card`), so it is not focused on its own. Both have the same bounds, so on screen this looks like "focus on the code line".

## 3. Q2: case 1 (Codes list) step by step

`app/src/main/java/app/keltkey/ui/codes/CodeRow.kt` l. 108–145. The clickable `Row` carries `.semantics { customActions; contentDescription/liveRegion while open }` followed by `.combinedClickable(...)`; `combinedClickable` makes the `Row` merge its children. The `Row` itself is outside the `if (open == null)`. Only its children switch (`ClosedContent`/`OpenContent`, l. 128–132), and the copy `IconButton` is added (l. 133–137). The item key is stable (`CodeListScreen.kt` l. 158, `key = ::codeRowKey`). **So the `Row` keeps its layout node and its semantics id.**

The candidate causes, checked one by one:
- **Semantics id changes:** no (see above).
- **Node removed/recreated, LazyColumn item:** no (stable key, same composable).
- **`FLAG_SECURE`** (`MainActivity.kt` l. 271, `DisposableEffect(secure)`): `addFlags` updates the existing window's layout parameters. The window id and title stay the same. The check screen toggles the same flag in case 3, and restoration works there, so the flag is not the cause.
- **Claim/close logic:** `promptCode` calls `codesVm.closeOpen()` before the prompt (`MainActivity.kt` l. 621), but the row is already closed at that point, so this changes nothing. TalkBack's double-tap is delivered as `ACTION_CLICK`, not as touch events, so the `pointerInput` gesture observer that closes rows (`CodeListScreen.kt`) does not run. The row opens once, in `codeShown`, and stays open.
- **The actual cause: TalkBack's match rules.**

| Step | Node | Result |
|---|---|---|
| Match 2 (same node by id) | `Row` | Skipped, because the `LazyColumn` sets `collectionInfo` (`compose/foundation/.../lazy/layout/LazyLayoutSemantics.kt` l. 212) and so `isInCollection(Row)` is true. |
| `findUpward` p0 | `Row` | Identity ✓, index ✓. Content ✗: the text was the closed row's merged text and is now the code. Adjacent ✗: the only sibling is `CountdownBar`, which has `clearAndSetSemantics {}` and no text (`CountdownBar.kt`). 2 of 4 → continue. |
| `findUpward` p1 | `Card` | Identity ✓, index ✓, content ✓ → match. |
| `findDownward` | `Row` below the `Card` | Scores 1.1 → pruned. |
| Result | `Card` | `findNodeToRefocus` returns the `Card`. |
| `shouldFocusNode(Card)` | `Card` | ✗. The `Card`'s only content is the clickable `Row`; the countdown bar has nothing to say. So it has no non-clickable child with text. |

Restoration therefore fails. Step 2 does not apply (not an edit field). Step 3 takes the first focusable non-title node:
- The top bar title is `Image` (no description) + `Text(app_name)` = "KeltKey Beta" (`ui/credentials/ListParts.kt` l. 213–226).
- That text equals the window title, so the title filter in `focusOnRequestInitialNodeOrFirstFocusableNonTitleNode` skips it.
- The next node is the (i) `IconButton` ("Info").

Exact device logs are not available. The TalkBack log lines in §6 confirm this chain on the device.

## 4. Case 2 and Q3: the auto prompt and "KeltKey Beta"

**Case 2.** `CheckScreen` starts the prompt from `LaunchedEffect(state)` as soon as the screen is composed (l. 84). TalkBack's last record in KeltKey's window is a node of the previous screen, which no longer exists. Path matching finds nothing focusable, and step 3 takes the first focusable node. The window title does not appear on screen, and the top bar's `navigationIcon` (*Back*, l. 101) comes before the title "Check the code". So the focus goes to *Back*.

**Q3, the window title.** In `ScreenFeedbackManager.FeedbackComposer.composeFeedback`, when the main windows change in single-window mode, TalkBack speaks `getWindowA().getTitleForFeedback()`. For an activity, the window title is the activity label: `android:label="@string/app_name"` (`AndroidManifest.xml` l. 20, 70). The debug build sets `resValue("string", "app_name", "$productName Beta")` (`app/build.gradle.kts` l. 69); release uses `productName` (l. 78).

This is standard TalkBack feedback for returning to a window. It could only be avoided by changing the activity title. I do not recommend that: TalkBack users rely on the title to know which app they are in, and a release build says "KeltKey".

The user did not report the title in case 1. Whether TalkBack spoke it there and it was cut off, or did not speak it, cannot be told from source; experiment E1 shows it.

## 5. Q4: why the list announcement includes "Copy code"

- Compose sets `info.contentDescription` only when the node does not merge its children, or has no children (`AndroidComposeViewAccessibilityDelegateCompat.android.kt` l. 728–737). For a merging node with children, the description moves into a fake first child (`SemanticsNode.kt` `emitFakeNodes`, l. 884–899, comment "Fake node for contentDescription clobbering issue").
- The `Row` merges its children because of `combinedClickable`. So its accessibility info carries `liveRegion = polite` (l. 819–823) but no content description.
- When the description changes, Compose sends `TYPE_WINDOW_CONTENT_CHANGED` / `CONTENT_CHANGE_TYPE_CONTENT_DESCRIPTION` for the `Row` (l. 2894–2900).
- TalkBack speaks live-region events with `treeNodesDescription.aggregateNodeTreeDescription(node, event)` (`TB/compositor/rule/EventTypeWindowContentChangedFeedbackRule.java` l. 129–132).
- `TB/compositor/roledescription/TreeNodesDescription.java` reads the children when the node has no content description (l. 306–311). For a live-region `TYPE_WINDOW_CONTENT_CHANGED`, `shouldAppendChildNode` is true (l. 175–184), so it **also includes clickable children** (l. 333).
- The `Row`'s children are: the fake node "code …", the cleared `OpenContent` texts, the copy `IconButton` ("Copy code") and the "…" `IconButton` ("Manage code"). By this reading "Manage code" should be spoken as well. The device run reported only "Copy code"; E1 settles it.

The check screen's wrapper `Column` does not merge its children, so its info carries the description itself. TalkBack does not read its children, and the announcement is only the code, as cases 2 and 3 show.

**Fix.** Put `contentDescription = code_a11y` and `liveRegion = Polite` on an **always-composed, non-merging** node inside the row that wraps only the closed/open content, not the two buttons. For example, an inner `Row(Modifier.weight(1f).semantics { if (spoken != null) { contentDescription = spoken; liveRegion = Polite } })` around `ClosedContent`/`OpenContent`. The receivers of those two functions then become this inner `RowScope`.

- It must be always composed: Compose sends no property-change events for new nodes (design T14).
- It must not merge its children, so the description stays on the node and TalkBack does not read the children.
- The row's focus readout does not change. The outer clickable `Row` still merges, and TalkBack reads its non-clickable children, which is now the wrapper's description, "code …".

## 6. Q5: ways to put TalkBack's focus on a chosen node

| Option | Works with TalkBack? | API / status | Verdict |
|---|---|---|---|
| Keep the focused node's identity stable so TalkBack restores it | Check screen: yes, already (Q1). List: **no**, because TalkBack skips the id match inside collections and the path match needs unchanged text or sibling texts. | Restore logic is TalkBack-internal. | Keep for the check screen; it cannot work for list rows without making the row speak different text or adding sibling texts. |
| Compose `FocusRequester.requestFocus()` on a `focusable()` node (input focus) | Yes, **when TalkBack's windows are stable**. Compose sends `TYPE_VIEW_FOCUSED` (`…DelegateCompat.android.kt` l. 3135–3139). `InputFocusInterpreter.handleViewInputFocusedEvent` → `onViewTargeted` → `Interpretation.InputFocus` → focus with `FOCUS_SYNCHRONIZATION` (`TB/Mappers.java` l. 276 ff.). The TalkBack source names this as a supported case ("Developers manually set input focus onto some node", `InputFocusInterpreter.java`). Ignored when the source has role list/grid, when the node fails `shouldFocusNode`, and **while windows are unstable** (`AccessibilityFocusInterpreter.java` l. 249–255). | Public, stable Compose API; any API level. | **Recommended**, made only after TalkBack has placed its post-prompt focus. Risks: TalkBack first focuses (i)/*Back*, so its first words are spoken and cut off; it depends on TalkBack keeping this behaviour; the node must be focusable in touch mode, because clickables are not, hence `focusable()`. |
| Same, right at `onWindowFocusChanged(true)` | No. Inside the unstable period, so dropped. This is the failure already seen on the device (design §15 "Verified"). | — | Rejected. |
| Same, after a fixed delay | Probably yes, if the delay exceeds TalkBack's 550 ms plus processing. | 550 ms is a TalkBack internal constant, not an API. | Only as a fallback timeout for the event-driven trigger. |
| `ACTION_ACCESSIBILITY_FOCUS` via the `ComposeView`'s `AccessibilityNodeProvider.performAction(virtualId, …)` | Yes: Compose sends `TYPE_VIEW_ACCESSIBILITY_FOCUSED`, and TalkBack speaks it as a new focus that flushes its queue (§9). | Needs the semantics id of the target node: reachable through the public `RootForTest.semanticsOwner`, which is documented for tests, and a semantics key of the app's own; the id-to-virtual-id mapping is private but checkable with public API (§9). `AccessibilityNodeInfo.performAction` on unsealed provider infos fails. | First rejected for depending on internals; chosen after check 239 (7) (design M14, §5), with the risk quantified in §9. |
| `View.requestAccessibilityFocus()` | — | `@hide` in `android.view.View`. The public route is `View.performAccessibilityAction(ACTION_ACCESSIBILITY_FOCUS, null)`, and only for real Views, not Compose virtual nodes. | Rejected for Compose. Only usable through an interop `AndroidView`, which would add a second reading stop. |
| `AccessibilityNodeInfo.setRequestInitialAccessibilityFocus(true)` (API 34) | TalkBack honours it in step 3 (`focusInitial`), i.e. only when restoring fails. | Compose has no semantics property for it (none in `SemanticsProperties.kt` or the delegate on `androidx-main`). | Rejected for Compose. Only usable through a View-interop node. |
| `SemanticsActions.RequestFocus` | This is the action an accessibility service performs for `ACTION_FOCUS` (`…DelegateCompat.android.kt` l. 1699). It is not a way for the app to move focus. | Public. | Not applicable. |
| `isTraversalGroup` / `traversalIndex` | Change the reading order, and so which node step 3 picks first. | Public. | Rejected: changes reading order permanently for swipe navigation, a user-visible change. Step 3 also only runs when restoring fails. |
| `paneTitle` | Pane appearance is announced, and the pane title is part of TalkBack's `WindowIdentifier`, so the history lookup misses and initial focus applies. | Public. | Rejected: makes restoring worse and adds speech. |

## 7. Q6: recommended approach

### 7.1 Shared trigger: "TalkBack has settled after the prompt"

`AccessibilityFocusMoves` (`ui/AccessibilityFocusMoves.kt`) already sees every `TYPE_VIEW_ACCESSIBILITY_FOCUSED` of the `ComposeView` (check 234).

- Add a signal to it: a counter, or the time of the last `TYPE_VIEW_ACCESSIBILITY_FOCUSED`.
- After a prompt that showed a code (`codesVm.codeShown` / `addVm.codeShown` returned true), the focus request is pending.
- Make the request when all of these hold:
  - `windowFocused` is true again;
  - touch exploration is on;
  - and either the first `TYPE_VIEW_ACCESSIBILITY_FOCUSED` after the window regained focus has arrived (TalkBack's restore or initial focus), or about 1 s has passed since the window regained focus (fallback).
- Cancel the request if the user explores by touch in between (`TYPE_VIEW_HOVER_ENTER`), if the code closes or expires, or if the screen is left.
- The request is made once per shown code.

TalkBack only places its post-prompt focus after it considers the windows stable. So a request made right after that event is not dropped by `onViewTargeted`.

### 7.2 Codes list: focus on the opened row

- Give the clickable `Row` in `CodeRow` a `focusRequester`, and `focusable()` only while the row is open. Clickables are not focusable in touch mode, and adding the modifier conditionally keeps the layout node.
- When the trigger fires, call `requestFocus()`. Compose sends `TYPE_VIEW_FOCUSED` for the `Row`, which is not a list itself, so TalkBack syncs its focus to the row and reads its merged text: the code.
- Combine this with the live-region fix from §5.

### 7.3 Check screen: focus on the code card

- Put the `focusRequester` and `focusable(enabled = code != null)` on the **`Card`**, not on the wrapper. This keeps the case 3 restore working: a focusable, speaking `Card` still passes `shouldFocusNode`.
- Making the wrapper focusable instead would break it: the `Card` would then have no non-clickable child to speak, the restore would fail, and the focus would jump via *Back*.
- In case 3 TalkBack is already on the card, and the sync is a no-op: `FocusManagerInternal.setAccessibilityFocus` returns early for an already-focused node (`TB/actor/FocusManagerInternal.java` l. 145–155).
- In case 2 the sync moves the focus from *Back* to the card.

### 7.4 Speech to expect after these changes

| Case | Expected TalkBack output |
|---|---|
| 1, list | "code 1 2 3 4 5 6" (live region, no "Copy code"/"Manage code") → "KeltKey Beta" → possibly a cut-off "Info" → "code 1 2 3 4 5 6" (+ "Actions available…" hint) |
| 2, check screen auto prompt | "code …" → "KeltKey Beta" → possibly a cut-off "Back" → "code …" |
| 3, *Show new code* | Unchanged: "code …" → "KeltKey Beta" → "code …" |

The cut-off "Info"/"Back" cannot be avoided with public APIs. TalkBack sets its own focus first; the provider action (§9) also runs only after it, because KeltKey has no earlier signal that TalkBack's placement is done.

These changes reverse the design's current statement "No focus is requested" (T14, §7.2, §8.2, and the "Verified" note in §15). The spec has to be updated, and the reason recorded: the earlier request was dropped because it was made while TalkBack considered the windows unstable.

## 8. Device experiments

**E1. Confirm the mechanism (current build, no code change).**
- Turn on TalkBack's verbose logging: TalkBack settings → Advanced settings → Developer settings → Log output level → Verbose.
- Run `adb logcat -v time | grep -E "FocusProcessor-ScreenStateChange|FocusActorForScreenStateChange|FocusActionRecord|NodePath|AccessibilityFocusInterpreter|TreeNodesDescription"`.
- Case 3 expected:
  - `Screen state changed with result=SUCCESS`
  - `getFocusableNodeFromFocusRecord from nodeAtSamePosition …`
  - no `Do not restore focus`
- Case 1 expected:
  - no `getFocusableNodeFromFocusRecord from …` line, or `Do not restore focus from the invalid node`
  - then the first-content focus on (i)
- The `TreeNodesDescription` verbose lines for the live region list the appended children. Expected for the list: the copy and the manage button. Expected for the check screen: none.
- Note whether "KeltKey Beta" is spoken in case 1.

**E2. Confirm the stability gate (debug build experiment).**
- Request focus on a `focusable()` open row at `onWindowFocusChanged(true)`; the log should show `onViewTargeted return due to windows are not stable…` and the focus lands on (i).
- Repeat with the request about 1 s later: TalkBack should move from (i) to the row and read the code.

**E3. After the §5 live-region fix.**
- List case 1: the live region announces only "code 1 2 3 4 5 6".
- Rotate while the row is open: nothing is announced (T14 behaviour is unchanged).

**E4. After §7.**
- Run cases 1–3. Expected output as in §7.4.
- Then:
  - Touch-explore to another element right after the prompt: the focus must not be pulled back to the code.
  - Let the code expire: nothing is announced, and the focus stays where it is (the row closes; on the check screen *Show new code* appears).
  - Open a row in the Trash: same as case 1.
  - With TalkBack off: no change in behaviour, and no visible focus indication on the row or card.

**E5. Window title.** Install a release build and run case 2. Expected: "KeltKey" instead of "KeltKey Beta".

Cannot be determined without a device: TalkBack's exact timing on the Pixel 7, whether the cut-off "Info"/"Back" is noticeable, and whether "Manage code" is part of today's list announcement. E1, E2 and E4 answer these.

## 9. Setting TalkBack's focus directly (2026-11-08)

Added after device check 239 (7) on build `e719d75` failed ([device test](../../.kiro/specs/talkback-focus-after-prompt/device-test.md) F22): an input-focus request on the node that already has TalkBack's focus changes nothing TalkBack says. The question was whether KeltKey can set TalkBack's accessibility focus itself. The design's §5.1–§5.4 carry the full answer with line references; the short version:

- **Finding the node (Compose 1.12.1).** No public API returns the semantics node of a given composable (`DelegatableNode.requireSemanticsInfo` is `internal`). The public route is `RootForTest.semanticsOwner` on the Compose root view (`AndroidComposeView` implements it), `SemanticsOwner.getAllSemanticsNodes(mergingEnabled = false)`, and a `SemanticsPropertyKey` of KeltKey's own on the target, which Compose never writes into the `AccessibilityNodeInfo`. The node's `id` is its virtual view id for every node but the root (`semanticsNodeIdToAccessibilityVirtualNodeId`, private); the extra `androidx.compose.ui.semantics.id` from `addExtraDataToAccessibilityNodeInfo` confirms it at run time.
- **Performing the action.** `View.getAccessibilityNodeProvider().performAction(id, ACTION_ACCESSIBILITY_FOCUS, null)` reaches Compose's `requestAccessibilityFocus`, which clears the previous node itself, so no `ACTION_CLEAR_ACCESSIBILITY_FOCUS` is needed. Compose refuses it while touch exploration is off and does nothing for a node that already has the focus.
- **TalkBack's reaction.** The focus is system state (`ViewRootImpl`, `AccessibilityWindowManager`), and TalkBack reads it back with `findFocus(FOCUS_ACCESSIBILITY)`. An accessibility-focus event without a TalkBack action record is not "initial focus", so TalkBack speaks it with `QUEUE_MODE_FLUSH_ALL`: interruptible queued speech goes, and the new focus's hint replaces pending hints. TalkBack's own restore readout is queued with `QUEUE_MODE_QUEUE` and is interruptible; an assertive live-region announcement is not. A clear followed by a focus on the same node within 1000 ms is dropped unspoken (`AccessibilityEventProcessor.shouldDropRefocusEvent`), so "clear first" must not be used.
- **Timing.** TalkBack's screen-state step keeps a valid focus it finds (`FAIL_HAS_VALID_FOCUS`), so a move before it is not overwritten by rule. KeltKey still waits for TalkBack's first focus event, because it has no other signal for when the prompt's window is gone and TalkBack's placement is done (design §5.3).
- **Risk.** All calls are public API without opt-in. `RootForTest` is meant for tests, and the root view implementing it and the id mapping are implementation details; if a Compose update changes either, the move returns "unavailable" without touching any node.

