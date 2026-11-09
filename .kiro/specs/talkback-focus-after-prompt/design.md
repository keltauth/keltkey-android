# KeltKey — Design: TalkBack's focus after the fingerprint prompt

Related: [requirements](requirements.md) · [device test](device-test.md) · [research](../../../docs/research/talkback-focus-after-prompt.md) ("research §*n*") · [spec conventions](../../steering/keltkey-specs.md) · [StrongBox self-test design](../strongbox-self-test/design.md) ("strongbox-self-test M*n*", "… T*n*")

**Citation style.** This spec's maintainer decisions are **M1–M19** (M12 and M13 withdrawn), its technical decisions **T1–T9** (§3; T1 withdrawn). Decisions of earlier specs are always qualified (`strongbox-self-test M16`).

## 0. Decision log (authority)

| # | Decision | Overrules |
|---|---|---|
| M1 | **Preferred outcomes, in this order:** focus on the row or card, with a readout or announcement that may name its buttons; focus elsewhere with an announcement of only the code; focus elsewhere with an announcement naming buttons not where the focus is. The last must not remain. | — |
| M2 | **The explanation is confirmed on the device before the code changes** (check 236). | — |
| M3 | **KeltKey moves TalkBack's focus to the target.** After a row's prompt (case 1), after each of the check screen's prompts (cases 2 and 3), and after a save (M5 (3)), KeltKey moves TalkBack's focus to the target: the opened row, the code card, the new row. It does not wait for TalkBack to place its own focus first. When and how the focus is moved is M14. | strongbox-self-test M16 ("KeltKey does not move TalkBack's focus"), strongbox-self-test R11.1 and R11.3 (no focus move) |
| M4 | **The code is heard at least once; twice is acceptable.** After a row's or the check screen's prompt, the user hears the code from TalkBack's focus readout of the opened row or the card, which KeltKey's move causes (M14, M17). No live region announces the code when it appears, neither on the row nor on the card. If the move does not land (any outcome but `focus moved`: the focus already there, the target not found, the move refused, unavailable or failed, or the move dropped), KeltKey announces the code once, only the code, digit by digit (`code_a11y`), as a safety net, provided the row or card still shows it while KeltKey is in front with TalkBack on (§4.3). The row and the card behave identically. Two consequences are accepted: if the move reports `focus moved` but TalkBack then does not speak the readout, the code goes unheard (a residual risk, checked by check 242, §4.3); and *Show code* moves the focus through the same timing function as *Show new code* (M5, §6.2). | strongbox-self-test M16 ("TalkBack announces it once, politely"); strongbox-self-test R11.1 ("the row SHALL describe the code only once, so TalkBack does not read it twice", and its design note "The announcement is a polite live region") and R11.3 as far as the code is announced when it appears; strongbox-self-test T14 as far as the open row and the check screen's code carry a polite live region |
| M5 | **This spec fixes exactly three focus problems:** (1) the Codes list after a row's prompt (case 1), (2) the check screen after its automatic prompt (case 2) and after *Show new code* or *Show code* (case 3), which behave like case 2 (check 239 F15; *Show code* because without a live region its code would otherwise go unheard, M4), (3) the Codes list after saving a code from the check screen: the focus goes to the new row, with or without the after-save dialog (check 236 F11). Nothing else in KeltKey changes; a further problem the maintainer reports is added here first. | — |
| M6 | **Case 1 order: show, then move; no check where TalkBack's focus is.** The row opens with its code right after the fingerprint, as before this spec. When the timing function of M17 says so, KeltKey always moves TalkBack's focus onto the opened row (M14); when TalkBack's focus is already there, the move does nothing and the code is announced (M4). The check screen does the same with the code card. | — |
| M7 | **The focus move is never skipped for the search field or an expired code.** It also happens while the search field holds input focus; the move sets only TalkBack's focus, so the search field keeps the input focus and the keyboard stays as it is. On the check screen the move is also made when the code has expired; it then lands on *Show new code*, and the log says so (§5, §6.2). | — |
| M8 | **What the move may cut off or repeat is acceptable.** The window title TalkBack speaks on the return ("KeltKey Beta") may stay, but the move may cut it off; a cut-off "Info" or "Back" before the move is fine too. The code may be spoken twice (M4). | — |
| M9 | **The check screen's code is one stop in TalkBack's linear swipe order, and a double-tap copies it.** While the card shows a code, it holds the shared code element (M19), which reads "Code …" and copies on a tap or a TalkBack double-tap (R2 user story "copying is one double-tap away", R2.5); one swipe right from it reaches the backup reminder. Before this spec the card was not in the swipe order (check 237 F12, also in check 236 case 3); this spec fixes it, as a further problem added to M5's list. The fix is §6.4. | — |
| M10 | **The opened row reads the code only.** Navigating to a closed row reads its full content. Activating it starts the fingerprint prompt; then TalkBack's focus readout of the opened row reads only the code, without the row's closed content or buttons (check 239 F17), and the move cuts off what TalkBack is reading at that moment (M14). The opened row announces nothing by itself; the code is heard as M4 says. Reading the full row again after it closes is nice to have, not required, and out of scope (device checks 239–240, 2026-11-07). | — |
| M11 | **A row of the Codes list has one action while it shows a code.** Closed row, behaviour unchanged: a tap shows the code (via the fingerprint), a long press opens the card, and the "…" button and the custom actions stay; the long press gets the TalkBack label `code_manage_a11y` ("Code verwalten"), so TalkBack names it in its long-press hint. Opened row: exactly one action. A tap or a TalkBack double-tap copies the code, with the same feedback and clipboard-clear timer as the copy button had; its TalkBack label is `code_copy_a11y` ("Code kopieren"). No long-press action, no custom actions and no "…" button while it is open. The copy icon stays visible as a symbol only: no control and no TalkBack stop. A tap outside the row closes it, as before. TalkBack on the opened row reads only the code and the copy hint; the hint's wording is TalkBack's. The two labels are new click-action strings in the form of `code_show_a11y`, because the button labels `copy_code` and `code_manage` do not complete TalkBack's "Double-tap to …" phrase in every language (`keltkey-i18n.md`); `code_manage` stays unchanged, and `copy_code` goes with the check screen's copy button (M19). | totp-codes M14 ("The copy control: copies, row stays open. Anywhere else, the open row itself included: closes it") as far as a tap on the open row now copies and the open row has no copy control; totp-codes M19 ("The open row has room for both the copy control and '…'") as far as the open row has neither a "…" control nor a long press |
| M12 | *Withdrawn.* | — |
| M13 | *Withdrawn.* | — |
| M14 | **KeltKey sets TalkBack's focus early and directly.** KeltKey performs the accessibility-focus action on the target's node itself, without waiting for TalkBack to settle. The move comes when the timing function of M17 says so, the same at every site: after a row's prompt (case 1), after each of the check screen's prompts (cases 2 and 3), and after a save, with or without the after-save dialog, once M15's wait and check have found the new row in the displayed list. The targets are the opened row, the code card or, if the code has expired, *Show new code* (M7), and the new row. KeltKey finds the target by an unpublished test tag (`Modifier.testTag`, no `testTagsAsResourceId`). The move ignores touch exploration: with no wait there is nothing for a touch to interrupt. A finger left on the in-screen sensor that TalkBack later counts as touch exploration takes TalkBack's focus to what is under it, and KeltKey does not fight a user's touch (F16). The move cuts off the prompt's speech, TalkBack reads the target afresh, and TalkBack's later screen-state step keeps KeltKey's focus (check 239 (8), F23). KeltKey does not move the input focus and does not clear and request a focus. If the move does not land, KeltKey announces the code (M4). M9, M11 and the move in case 3 (F15) stay. | — |
| M15 | **The save waits for its row in the full list, then checks the displayed list once.** This applies only when a save was written; a cancelled or failed save has no wait and no move. From the save on, with or without the after-save dialog, KeltKey waits until the full (unfiltered) Codes list contains the new id (§6.3). Once the insert is written that is guaranteed, also when a filter hides the row, so the wait is an event, not a timer, and it cannot hang. Then KeltKey checks the displayed list. If the new row is in it, KeltKey moves when the timing function of M17 says so (M14). If it is not, KeltKey does not move and logs `TalkBack: saved row hidden by filter`. There is no timeout and no handling of user interaction. Only the existing `cancelFocusMoves()` (leaving the Codes list, `onStop`) still cancels the wait. *Reason:* the list takes a few tens of ms to include the save, so there is nothing to cancel, and a row hidden by an active filter must not leave a pending move that fires later. A notice that the new row is hidden by the search filter is not part of this spec; it goes to the follow-up spec of §9 question 4. *Known limitation:* a new row that is listed but outside the visible part of the list gets no update of its own from Compose, so its wait (M17) may end at a later, unrelated update, for example a scroll, and then move TalkBack's focus to the new row if it is composed by then. Accepted, because the follow-up change of §9 question 4 (scroll to the new row) removes the case. | — |
| M16 | **The early moves have no time limit.** A move that waits for KeltKey's window to regain focus waits as long as another window has it. Only `cancelFocusMoves()` (KeltKey in the background, the Codes list left, `onStop`) or a newer move ends it. *Reason:* while the move waits, another window has the focus, so the user cannot move TalkBack's focus in KeltKey's window. When the user comes back, KeltKey's window regains focus and the move lands on the row or card it was meant for. Whether the move comes just before the other window takes the focus or just after it gives the focus back makes no difference to the user, so a time limit adds nothing. *Accepted:* in split screen or a floating window TalkBack can explore KeltKey's window without the window getting focus, so a late move can pull TalkBack's focus back to the target; the same trade-off as the early move ignoring touches (M14). *Accepted:* `cancelFocusMoves()` ends only the waits that exist when it runs, and the timing function registers its waits when the result is delivered (M17). A cancel between a prompt's success and the delivery, while `codeShown` (in case 2 with its self-test) still runs, finds none. The save has no such gap, because M15's wait runs from the save until the delivery. The delivery then comes after the cancel, and the move registers its waits at that point. KeltKey's window has no focus while KeltKey is stopped, so the move waits for the focus and for the first accessibility update after its frame. So it runs after the return and lands where it was meant to go. In case 1 it normally lands on the opened row, which is composed right after the return: `codeShown` opens the row after `onStop`'s `closeOpen()`, so the row is open after the return. TalkBack itself restores its focus to that same row after a return (TalkBack's log of build `d949675` at 20:18:18, after the lock screen: `getFocusableNodeFromFocusRecord`). On the check screen it lands on the card, or on *Show new code* if the code expired: the check screen survives the background (strongbox-self-test M13), and `backgrounded` does not leave it while the prompt's `confirming` job runs. If the Codes list was left (`onLeave`) instead, the opened row is not composed, the move ends with `focus target row not found`, and the safety net announces the code (§4.3). For the user this is the same as a move just before leaving, the same trade-off as the early move ignoring touches (M14) and the window-focus argument above. No cancellation epoch or other mechanism guards it. | — |
| M17 | **One timing function decides when every move runs.** At all three sites (the opened row after its prompt, the check screen's card after its prompts, the new row after a save) the routine that delivers the result starts the same function right after handing the change to Compose: `codeShown` returning true, or the save's first list state with the new row that M15's check found displayed. Nothing is started earlier, neither at a prompt's success nor at the save. The function is a chain: it waits the one frame that composes the change, then Compose's next accessibility update in KeltKey's window after that frame, and then reads KeltKey's window-focus flag. If the window has focus, the move follows (M14); otherwise the function waits for the window focus first. The flag holds every focus change, so a gain during the frame or the update wait is not missed, and no wait is registered for the window focus unless it is needed. It matches no text and no other content, and it has no timer and no timeout; only `cancelFocusMoves()` or a newer move ends it (M16). The targets stay the opened row, the card or, after an expired code, *Show new code* (M7), and the new row. *Reason:* Compose reports its changes to TalkBack in batches, and a move before the batch that carries the change makes TalkBack read the node as it was before ("Unbenannt", F24); every update Compose sends after the frame comes from the composed tree (§4.2). | — |
| M18 | **No settle wait, no input-focus move, no re-read and no touch abort.** KeltKey has no wait for TalkBack to settle, no fallback timeout for it, no input-focus move onto a row or the card, no clear-then-request of the input focus, and no re-read of the opened row through the input focus. R2.3 (a touch ends the wait and stops the move) is replaced by the rule that a touch after the move keeps the user's focus (R2.3, F16). *Reasons:* the early move (M14) does not wait for TalkBack, so there is no wait to settle or for a touch to abort; an input-focus change on the node TalkBack already focuses is a no-op for TalkBack (F20, F22); the re-read through the input focus failed on the device (check 239 (7), F22). | — |
| M19 | **One code element for the opened row and the check screen's card.** Both show the code through the same composable: the name in small type, the code in large type, its TalkBack description (only the code, M10), the copy icon as a symbol only (no control, no TalkBack stop), the countdown bar, and one action: a tap or a TalkBack double-tap copies the code, with the copy feedback and clipboard-clear timer of the opened row and the TalkBack label `code_copy_a11y` (M11). The check screen's card loses its *Copy code* button; tapping the card's code copies, exactly like the opened row. Only the row keeps its swipes, its closed state, its long press and the trash; only the check screen keeps *Show new code*, *Confirm*, *Cancel* and its texts. Row and card behave identically from the user's perspective. The string `copy_code` is removed. | totp-codes §7.6 ("The code, its countdown bar and the copy control look as on an open row (§8.3); the check code can be copied") as far as the check screen has a copy control of its own; strongbox-self-test T14 and §7.2 as far as "the copy control stays a node of its own after it" |

**Touch exploration and the early move (R2.3).** The early moves and the save's check do not look at touch exploration (M14, M15). A touch after a move takes TalkBack's focus where the finger is, and KeltKey does not move it back (R2.3, F16). *Reason:* with no wait for TalkBack there is nothing for a touch to interrupt. A rule that a touch ends the wait existed only because of a 2500 ms fallback timeout, which could end the wait while the user was already exploring by touch, so that a move would have pulled the focus away from under the finger (M18).

## 1. Candidate approaches

From research §5–§7. They can be combined.

| # | Approach | Covers | Known costs |
|---|---|---|---|
| A | **Code-only announcement in the list:** move the live region from the clickable row to an always-composed, non-merging wrapper around the row's content (research §5) | M1 outcome (b) for case 1 | Focus still on (i) |
| B | **Focus request once TalkBack has settled:** after the first accessibility-focus event in KeltKey's window after the prompt (or a fallback timeout at the latest), request input focus on the row / the code card; cancelled by touch exploration or leaving; also made when the check screen's code has expired (M7) | Cases 1 and 2 | TalkBack lands on (i) / *Back* first, which may be heard and cut off; depends on TalkBack following input focus |
| C | **Delayed open in the list (TalkBack only):** keep the row closed until TalkBack has settled, so TalkBack restores its focus to the unchanged row; then move the focus to the closed row as in B and open it | Case 1 | The code appears about 0.8–1.2 s later with TalkBack on (check 236 F9), 2.5 s when TalkBack sends no focus event (a 2500 ms fallback timeout); relies on the closed row's text not changing during the prompt |
| D | **Unique id:** wrap Compose's accessibility delegate on the `ComposeView` and set `AccessibilityNodeInfo.setUniqueId` (API 33) from a per-row test tag, so TalkBack's restore matches the row by id | Cases 1 and 2 | Hooks into Compose's accessibility layer, which a Compose update may change |
| E | **Early accessibility-focus action:** once Compose has sent its next accessibility update after the frame that composed the change, and KeltKey's window has focus again after the prompt or the after-save dialog, whichever comes last (M17), KeltKey performs `ACTION_ACCESSIBILITY_FOCUS` on the target's node through the Compose view's `AccessibilityNodeProvider`; the row opens right after the fingerprint (§4, §5) | Cases 1–3 and the save | Finds the node through `RootForTest`, a public Compose interface meant for tests (§5.1); cuts off the prompt's speech; a finger resting on the in-screen sensor can take TalkBack's focus afterwards (F16) |

In every candidate the focusable code card stays a speaking item of the scroll view (research §2, §7.3). The design uses E for cases 1–3 and the save (M3, M14), and A's non-merging wrapper for the code's description (M10, T5). B and C were implemented first; check 239 (7) showed that an input-focus request on the node TalkBack already focuses changes nothing TalkBack says (F22), which E avoids. Check 239 (8) showed that TalkBack keeps E's early move for case 1 (F23).

## 2. Device experiments

Check 236 (E1 in research §8) ran on the current build; its findings F1–F11 are the basis of M3. Research E2 is not run separately: check 237 is the gate of the implementation ([tasks](tasks.md) task 3). It answers the question E2 left open, whether TalkBack follows an input-focus request made once it has settled. Check 238 records today's focus after *Confirm* without the after-save dialog. Checks 239–241 verify the fix. Check 239 (8) passed M14 for case 1 (F23); check 239 (9) and check 240 (c) and (d) passed it for cases 2 and 3 and the save on build `a5919dd`, with the findings F24 (fixed by M17) and F25 (§9 question 4). Check 239 (10) passed the card's move on build `d949675`, on which the card read the code twice and the row once (§4.3). Check 242 verifies M17 and M4 at all three sites, check 243 the shared code element (M9, M19).

## 3. Design

KeltKey moves TalkBack's focus early (M14). One function, `moveAccessibilityFocus`, sets TalkBack's focus onto a target by performing the accessibility-focus action on the target's node, which it finds by an unpublished test tag in the Compose view's semantics tree (§5). One timing function in `MainActivity`, `awaitFocusMoveReady`, decides when, the same at all three sites (M17, T6, T7, §4.1). The routine that delivers the result starts it right after handing the change to Compose, and nothing is started before that. It is a chain: the frame that composes the change, then Compose's next accessibility update in KeltKey's window after that frame, then KeltKey's window focus, awaited only if the window-focus flag is not set at that update. `moveFocusEarly` runs it, moves the focus in the first frame in which the target is composed, and, if the move did not land, announces the code as the safety net (M4, T9, §4.3). Three call sites use `moveFocusEarly`: the Codes list after a row's prompt (case 1), the check screen after each of its prompts (cases 2 and 3), and the Codes list after a save, with or without the after-save dialog (M5 (3)). After a save, `focusSavedRow` first waits for the first state of the Codes list's data (`CodesViewModel.items`) that contains the new id and checks once whether the new row is in the displayed list (M15); that state is the result it hands on. KeltKey does not check where TalkBack's focus is (M6), and it does not touch the input focus. No wait has a time limit (M16).

The opened row and the check screen's card show the code through one composable, `CodeDisplay` (M19, T8, §6.9). It carries the code's description on a non-merging wrapper, so TalkBack's focus readout is only the code (M10, T5), and its one action, a tap or a TalkBack double-tap, copies. Its clickable node is a stop of TalkBack's swipe order, so the card is in it (M9, §6.4). Neither the row nor the card has a live region (M4). With TalkBack off nothing changes, except that the check screen's code now copies on a tap and has no copy button (M19).

Stack: Kotlin, Jetpack Compose (BOM 2026.09.00, `androidx.compose.ui` 1.12.1, Material3 1.4.0), kotlinx.coroutines 1.11.0 (with `kotlinx-coroutines-android`, already a dependency, for `awaitFrame`), Android `Handler.postAtFrontOfQueue` (API 1, for `awaitFrameEnd`), Android `AccessibilityNodeProvider` (API 16) and its `addExtraDataToAccessibilityNodeInfo` (API 26), and `AccessibilityEvent(int)` (API 30) with `TYPE_ANNOUNCEMENT` for the safety net; minSdk 34, compileSdk 37. No new dependency and no new string. The open row's one action, copying, is §6.7 (M11), with its two strings `code_copy_a11y` and `code_manage_a11y`; `copy_code` is removed (M19, §6.9).

### Technical decisions

| # | Decision | Overrules | Section |
|---|---|---|---|
| T1 | *Withdrawn.* | — | — |
| T2 | **A focus move is an accessibility-focus action on the target's node, found by its test tag.** The target carries a Compose test tag of KeltKey's (`Modifier.testTag`); `testTagsAsResourceId` is not set. `moveAccessibilityFocus` finds the node with that tag in the Compose view's unmerged semantics tree (`RootForTest.semanticsOwner`), checks that its id is the node's virtual view id, and calls `AccessibilityNodeProvider.performAction(id, ACTION_ACCESSIBILITY_FOCUS, null)` on the Compose view. Compose then moves its accessibility focus and sends `TYPE_VIEW_ACCESSIBILITY_FOCUSED`; the system and TalkBack treat that as the new TalkBack focus (§5.2). The targets are the clickable `Row` of a closed code row and the clickable node of `CodeDisplay` in a row that shows a code (both `row:<entry id>`), the clickable node of `CodeDisplay` in the check screen's card while it shows a code (`card`), and the `Button` inside the card while it shows none (`card-button`: *Show new code* after an expired code, M7). KeltKey requests no input focus, and it never clears TalkBack's focus first: Compose clears the previous node itself, and a clear followed by a focus on the same node within 1 s is dropped by TalkBack (§5.2). | strongbox-self-test T14 as far as "No focus is requested" | §5 |
| T3 | **`AddCodeViewModel.saved` names the new row after a save**: the id of the entry that *Confirm* saved, set after the after-save dialog's state. | — | §6.3 |
| T4 | **In case 1 the row opens right after the fingerprint**, through the unchanged `CodesViewModel.codeShown`, which computes the code and opens the row as before this spec. The move (M14) follows when the timing function says so (M17). The `confirming` guard stays active until the move has run or been dropped, so a second prompt cannot start meanwhile. | — | §6.1 |
| T5 | **The code's description sits on a non-merging wrapper inside `CodeDisplay`'s clickable node.** The wrapper around the name and the code carries `contentDescription = code_a11y` and nothing else; the clickable node carries no description. Non-merging keeps the description on the wrapper's own node, so TalkBack's focus readout of the clickable node reads only the code (research §1; check 239 (8) and (10), where the row's and the card's readout came from the wrapper node). Neither node is a live region (M4). | strongbox-self-test T14 as far as the open row's clickable `Row` carries the code's description | §6.6, §6.9 |
| T6 | **The window focus is read from the window-focus flag at Compose's update.** After Compose's update (T7) the timing function reads `windowFocused`, which `onWindowFocusChanged` keeps (M17). If the window has focus, KeltKey logs `TalkBack: window focused at the update` and the move may run; otherwise it registers a wait that `onWindowFocusChanged(true)` completes with the time of the gain. Both run on the main thread, so no gain can fall between reading the flag and registering the wait, and a gain before the update is in the flag. After a prompt (cases 1–3), the prompt is a system window that holds the window focus until it closes; its closing gave it back 59–75 ms after the success in check 239 (8), and `codeShown` may return before or after that. After a save with the after-save dialog, the dialog is a `ComponentDialog` window (`DialogWrapper`, compose-ui `window/AndroidDialog.android.kt` l. 271–276 and l. 512–520), shown while `afterSave` is set and dismissed when *OK* clears it, and until then it holds the window focus. It is shown before `saved` is set (T3): `afterSave` is set first, the dialog is composed in the next frame, and the list includes the save only after Room's invalidation and the IO mapping of `CodesViewModel.items` (§6.3; 217–240 ms without the dialog, check 240 (d)). So at Compose's update the dialog's window is expected to hold the focus, and the gain after *OK* ends the wait. No device run has measured this order yet; check 242 (d) does. After a save without the dialog the window normally has focus at the update; if another window holds it (the notification shade pulled down), the move waits for it. The wait has no time limit (M16): only `cancelFocusMoves()` or a newer move ends it. | — | §4.1 |
| T7 | **Compose's next accessibility update is the next `TYPE_WINDOW_CONTENT_CHANGED` event of the Compose view.** `AccessibilityFocusMoves` reports each one to `MainActivity.onComposeContentChanged` (named so because `Activity.onContentChanged` exists), in the content view's `onRequestSendAccessibilityEvent`, before the event goes on to the system. The timing function registers its wait at the call and arms it in the message right after the frame that composes the change handed to Compose (`awaitFrame()`, then `awaitFrameEnd()`); events before that do not count, and the first such event after it ends the wait, whatever node it names. Compose sends these events only from steps that read the current semantics tree after the frame, and each step sends all its events at once. Every target is a new node that TalkBack fetches afresh with the move's focus event (§4.2). The move always runs in a later frame, never inside the callback, so the event reaches TalkBack before the move's focus event. | — | §4.2 |
| T8 | **`CodeDisplay` (`ui/codes/CodeDisplay.kt`) is the one composable for a shown code.** `CodeRow` uses it for a row that shows a code, `CheckScreen` for the card's code. It holds the name, the code, the description wrapper (T5), the copy icon as a symbol, the countdown bar and the one click action (M19); the callers keep their `Card`, its colours, the swipes, the closed and destroyed row, and the check screen's buttons. `spokenDigits` in the same file builds the digits that `code_a11y` reads, for `CodeDisplay` and for the safety net. | — | §6.9 |
| T9 | **The safety-net announcement is one `TYPE_ANNOUNCEMENT` event sent through the Compose view's parent**, with the text `code_a11y`. `View.announceForAccessibility`, which sends the same event, and the constant `TYPE_ANNOUNCEMENT` itself are deprecated since API 36 (`android.jar` of compileSdk 37); the event is still dispatched and spoken (§4.3), so `announceCode` suppresses the deprecation warning for this one use. A live region switched on only for the safety net would be a second mechanism inside the composables. | — | §4.3 |

### Files

| File | Change |
|---|---|
| `ui/AccessibilityFocusMoves.kt` | `onContentChanged` callback for every `TYPE_WINDOW_CONTENT_CHANGED` event (T7, §4.2), in place of `onDescribed` |
| `ui/AccessibilityFocus.kt` | `rowFocusTarget`, `CARD_FOCUS_TARGET`, `CARD_BUTTON_FOCUS_TARGET`, `FocusMove`, `moveAccessibilityFocus` (§5); KDoc of `CARD_FOCUS_TARGET` and `rowFocusTarget` names `CodeDisplay`'s clickable node |
| `ui/MainActivity.kt` | `composeRoot`, `codesQueryNow`, `windowFocusBack` (completed with the time of the gain), `contentUpdate`, `contentUpdateArmed`, `onComposeContentChanged`, `awaitFocusMoveReady`, `mainHandler`, `awaitFrameEnd` (M17, T6, T7, §4.1, §4.2), `moveFocusEarly` and `moveInFrames` with the frame search and the safety net, `announceCode` (M4, T9, §4.3), `rowCode`, `cardCode`, `cardTarget`, `cancelFocusMoves`; the move in `promptCode` and in `promptCheck` for every check prompt; the collector of `addVm.saved` and `focusSavedRow` with `awaitSavedList`, `savedRowStop` and `stopSavedRowWait` (M15); `onWindowFocusChanged` completes `windowFocusBack`; `cancelFocusMoves()` in `onStop` and `onLeave` (§4–§6). `codeDisplayed`, `expectCodeDisplayed`, `forgetCodeDisplayed`, `onDescribed`, `awaitCodeDisplayed`, `expectWindowFocus`, `forgetWindowFocus`, `windowFocusAfterOk`, `movesFocus`, the window-focus waits started at a prompt's success and at the save, and the `PromptButton` import go. |
| `ui/codes/CodeDisplay.kt` (new) | `CodeDisplay`, `spokenDigits` (T8, §6.9) |
| `app/src/test/.../ui/codes/CodeDisplayTest.kt` (new) | one test of `spokenDigits` (§8) |
| `ui/codes/CodeListSections.kt` | `SavedRow` and `savedRowPlace`, the check of M15 (§6.3) |
| `app/src/test/.../ui/codes/CodeListSectionsTest.kt` | three tests of `savedRowPlace` (§8) |
| `ui/codes/CodesRoute.kt` | `onCheckPrompt: (auto: Boolean) -> Unit`; KDoc of `onCheckPrompt` (every check prompt moves the focus, §6.2), of `onCopyCheck` (a tap on the check screen's code copies it, M19) and of `onCopy` (a click of the open row copies, §6.7) |
| `ui/codes/CodeRow.kt` | a row that shows a code shows `CodeDisplay` with `rowFocusTarget(entity.id)` (§6.9); a closed or destroyed row keeps its clickable `Row` with `testTag(rowFocusTarget(entity.id))` (§5), its actions and labels (§6.7) and the "…" button; the wrapper with the description and the assertive live region goes from `CodeRow`, and `OpenContent` keeps only the destroyed row |
| `ui/codes/CodeListScreen.kt` | KDoc of `onCopy`: a click of the open row copies (§6.7) |
| `res/values*/strings.xml` (`values/` and the 34 catalog folders), `i18n/TRANSLATION_KEYS.md` | `code_copy_a11y`, `code_manage_a11y` with their translations and catalog rows (M11, §6.7); `copy_code` and its catalog row removed; the contexts of `code_a11y` and `code_copy_a11y` name the check screen's card and the safety net (M19, §6.9) |
| `ui/codes/CheckScreen.kt` | the card shows `CodeDisplay` with `CARD_FOCUS_TARGET` while it shows a code (§5, §6.9); the card's `semantics(mergeDescendants = …)`, the wrapper with the polite live region and the copy `IconButton` go; `Modifier.testTag(CARD_BUTTON_FOCUS_TARGET)` on the card's `Button`, which exists only while the card shows no code (M7, §5); KDoc (§6.2) |
| `ui/codes/AddCodeViewModel.kt` | `saved`, `savedSeen()` (§6.3) |
| `README.md` | *TOTP codes*: the TalkBack sentence and a new sentence on the check screen's tap-to-copy (task 22); *Maintainer-verified checks* entries 222 and 224 (current wording plus a note naming this spec); the summary for checks 236–243 (task 25) |

KDoc that says KeltKey does not move the focus (`CodeRow`, `CheckScreen`, `AccessibilityFocusMoves`, `MainActivity.touchExploration`) is rewritten to cite this spec and describes the early move (M14, M17, §4.1, §5). The KDoc of `CheckScreen`, `CodesRoute`'s `onCheckPrompt` and `MainActivity.promptCheck` says that the focus moves after every check prompt (§6.2). No KDoc or comment names a live region on a row or the card, an announcement when the code appears, a settle wait, an input-focus move, a focus request or the matching of a description (M4, M17, M18). `CodesRoute`, `CodeListScreen`, `CodeRow` and `CheckScreen` get no focus-request parameter, no `FocusRequester` and no `focusable` (M18). `AfterSaveDialog.kt`, `BiometricAuth.kt`, `CodesViewModel.kt`, `CountdownBar.kt`, `ListParts.kt` and every other file stay unchanged.

## 4. When the move runs (M17, T6, T7)

### 4.1 The timing function

`MainActivity` holds the two triggers of one move at a time:

```kotlin
/** Completed with the time of onWindowFocusChanged(true), with null by cancelFocusMoves or a newer move; null while none waits (T6). */
private var windowFocusBack: CompletableDeferred<Long?>? = null

/** Completed with the time of the first content change Compose sends while armed, with null by cancelFocusMoves or a newer move; null while none waits (T7). */
private var contentUpdate: CompletableDeferred<Long?>? = null

/** False until the frame that composes the change has ended: content changes before that do not count (T7, §4.2). */
private var contentUpdateArmed = false

/** A TYPE_WINDOW_CONTENT_CHANGED event of the Compose view, reported by AccessibilityFocusMoves before it goes on (T7). */
private fun onComposeContentChanged() {
    if (!contentUpdateArmed) return
    val wait = contentUpdate ?: return
    contentUpdate = null
    contentUpdateArmed = false
    wait.complete(SystemClock.elapsedRealtime())
}
```

`onWindowFocusChanged(hasFocus)` sets `windowFocused` as before and, when `hasFocus` is true, completes `windowFocusBack` with `SystemClock.elapsedRealtime()` and clears it. `cancelFocusMoves()` (in `onStop`, not on a configuration change, and in the Codes list's `onLeave`) completes both waits with null, clears them and `contentUpdateArmed`, and calls `stopSavedRowWait()` (§6.3). `AccessibilityFocusMoves(onContentChanged = ::onComposeContentChanged)` replaces `AccessibilityFocusMoves(onDescribed = ::onDescribed)`.

The timing function, the same for all three sites (M17):

```kotlin
/**
 * When TalkBack's focus may move (talkback-focus-after-prompt M17, T6, T7, §4.1, §4.2). Called when the result is
 * delivered, right after the change was handed to Compose. A chain: the frame that composes the change, then
 * Compose's next accessibility update in KeltKey's window, then the window focus, awaited only if windowFocused
 * is not set at that update. True when the move may run; false when cancelFocusMoves or a newer move ended a
 * wait. No matching, no timer, no timeout. [since]: the prompt's success or the save, for the log.
 */
private suspend fun awaitFocusMoveReady(since: Long): Boolean {
    windowFocusBack?.complete(null)                             // one move at a time; the older one is dropped
    windowFocusBack = null
    contentUpdate?.complete(null)
    val update = CompletableDeferred<Long?>()
    contentUpdate = update
    contentUpdateArmed = false
    try {
        awaitFrame()                                            // the frame that composes the change (§4.2)
        awaitFrameEnd()                                         // ... has ended: its composition, layout and draw
        if (contentUpdate === update) contentUpdateArmed = true // from now on an update counts
        val at = update.await() ?: return false
        Log.d(TAG, "TalkBack: accessibility update after ${at - since} ms")
    } finally {
        if (contentUpdate === update) {
            contentUpdate = null
            contentUpdateArmed = false
        }
    }
    if (windowFocused) {                                        // main thread: no gain can slip between check and wait
        Log.d(TAG, "TalkBack: window focused at the update")
        return true
    }
    val focusBack = CompletableDeferred<Long?>()
    windowFocusBack = focusBack
    try {
        val back = focusBack.await() ?: return false
        Log.d(TAG, "TalkBack: window focus back after ${back - since} ms")
        return true
    } finally {
        if (windowFocusBack === focusBack) windowFocusBack = null
    }
}

private val mainHandler = Handler(Looper.getMainLooper())

/**
 * Resumes in the main-thread message right after the one in progress, ahead of every message queued meanwhile
 * (talkback-focus-after-prompt §4.2). Called inside a Choreographer frame callback, it resumes when that frame has ended.
 */
private suspend fun awaitFrameEnd() = suspendCancellableCoroutine { c ->
    val resume = Runnable { c.resume(Unit) }
    mainHandler.postAtFrontOfQueue(resume)
    c.invokeOnCancellation { mainHandler.removeCallbacks(resume) }
}
```

The chain needs no early window-focus wait: `contentUpdate` exists from the call and is armed after the frame, and the flag holds every window-focus gain, so reading it after the update and waiting only if it is not set ends when both have happened, in whichever order. Each line logs the time its event happened. A cancel at any point after the call completes the wait that exists then and drops the move. The move and the safety net:

```kotlin
/**
 * Moves TalkBack's focus early (talkback-focus-after-prompt M4, M14, M16, M17, §4). Called when the result is
 * delivered; waits for [awaitFocusMoveReady], then moves the focus in the first frame in which the target is composed, at most
 * [FOCUS_TARGET_FRAMES] frames. [target] gives the test tag and the log label, or null when the target no
 * longer applies. If the move did not land, announces the code that [shownCode] still gives (the safety net,
 * §4.3; null for the save, whose row shows no code). [since] and [sinceWall]: the prompt's success or the save.
 * [what] names the target in the drop lines. No touch check (M14).
 */
private suspend fun moveFocusEarly(
    what: String,
    since: Long,
    sinceWall: Long,
    shownCode: (() -> String?)?,
    target: () -> Pair<String, String>?,
) {
    val landed = if (awaitFocusMoveReady(since)) {
        moveInFrames(what, since, sinceWall, target)
    } else {
        Log.d(TAG, "TalkBack: early move to $what dropped (cancelled)")
        false
    }
    if (!landed) announceCode(what, shownCode)                  // the one safety-net decision (M4)
}

/** The frame search: true only when TalkBack's focus was moved onto the target (FocusMove.MOVED). */
private suspend fun moveInFrames(what: String, since: Long, sinceWall: Long, target: () -> Pair<String, String>?): Boolean {
    var frames = 0
    while (true) {
        awaitFrame()
        frames++
        if (!touchExploration || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            Log.d(TAG, "TalkBack: early move to $what dropped")
            return false
        }
        val (tag, label) = target() ?: run {
            Log.d(TAG, "TalkBack: early move to $what dropped (target gone)")
            return false
        }
        val at = SystemClock.elapsedRealtime() - since
        val before = (focusMoves.lastMoveAt ?: 0L) >= sinceWall    // read before the move, whose own event sets it
        val move = try {
            composeRoot?.let { moveAccessibilityFocus(it, tag) } ?: FocusMove.UNAVAILABLE
        } catch (e: RuntimeException) {
            Log.w(TAG, "TalkBack: focus move to $label failed (${e.javaClass.simpleName})")
            return false
        }
        if (move == FocusMove.NOT_FOUND && frames < FOCUS_TARGET_FRAMES) continue   // not composed yet
        Log.d(TAG, "TalkBack: early move to $label after $at ms")
        Log.d(TAG, "TalkBack: focus event in KeltKey's window before the early move: ${if (before) "yes" else "no"}")
        when (move) {
            FocusMove.MOVED -> Log.d(TAG, "TalkBack: focus moved to $label")
            FocusMove.ALREADY_THERE -> Log.d(TAG, "TalkBack: focus already on $label")
            FocusMove.NOT_FOUND -> Log.d(TAG, "TalkBack: focus target $label not found")
            FocusMove.REFUSED -> Log.d(TAG, "TalkBack: focus move to $label refused")
            FocusMove.UNAVAILABLE -> Log.w(TAG, "TalkBack: focus move to $label unavailable")
        }
        return move == FocusMove.MOVED
    }
}
```

with `FOCUS_TARGET_FRAMES = 10` in the companion object. `announceCode` is §4.3. The call sites are §6.1–§6.3; none of them starts a wait of its own, and every site logs the same lines of `awaitFocusMoveReady`. A `CancellationException` (a rotation cancels `lifecycleScope`) passes through both functions: no move and no announcement.

- **Started by the routine that delivers the result.** `promptCode` and `promptCheck` call `moveFocusEarly` right after `codeShown` has returned true, in the same main-thread step in which `codeShown` set the view model's state (§6.1, §6.2). `focusSavedRow` calls it right after `awaitSavedList` has returned the first list state with the new id and `savedRowPlace` has found the row displayed (§6.3). In each case the update wait is registered after the change was handed to Compose and before anything is awaited, so its update cannot pass unseen, and a window-focus gain is in the flag. Nothing is registered at a prompt's success or at the save (M17).
- **Why one frame first, and why its end.** The Choreographer frame in which `awaitFrame()` resumes is the one in which Compose composes the change; inside that frame, KeltKey's callback can run before or after Compose's (§4.2, *The frame that composes the change*). `awaitFrameEnd()` therefore arms the update trigger in the message right after that frame. By then the change is composed and laid out, the closed row's or the button's node has left the semantics tree, and every event Compose sends from then on comes from a message after the frame. An event sent inside the frame before the recomposition does not count.
- **Why the update.** TalkBack builds a readout from the node infos it last received, and Compose sends them in batches, so a move before the batch that carries the change reads the stale node (F24, §4.2). The first `TYPE_WINDOW_CONTENT_CHANGED` after the frame comes from a step that reads the composed tree, and the target is a node TalkBack has not seen before, so the move's readout is the composed content (§4.2). Which node the event names does not matter (T7), and neither do the countdown bar's own updates. The opened row and the saved row wait for it exactly like the card (M17).
- **Why window focus, and why from the flag.** `onWindowFocusChanged(true)` is the first point at which KeltKey's window is the focused window again after the prompt or the dialog. The prompt's success callback comes while the prompt's window is still on screen (§5.3), and the delivery may come before or after the gain. `windowFocused` holds the result of every `onWindowFocusChanged` so far, so a gain before the delivery is not lost, and a wait registered at the delivery sees every gain after it (T6). Compose's update may come before or after the gain; the move waits for whichever is last.
- **Why frames after that, and why at most 10.** The move never runs inside `AccessibilityFocusMoves`' callback, so the update reaches TalkBack before the move's focus event: `lifecycleScope` resumes on `Dispatchers.Main.immediate`, so `update.await()` may resume inside `onComposeContentChanged`, but `moveInFrames` awaits a frame before it moves. After the composing frame every target is composed if it is going to be: the opened row and the card's code are composed in that frame, and so is a new row in the visible part of the list, because a lazy list composes its visible items in its measure pass, which runs in that frame's traversal. A target that is not in the semantics tree is looked for again in the next frame instead of being given up; ten frames end the search for a target that is never composed (off screen, hidden by the search, F19).
- **No matching, no timer.** The function compares no text and no content and has no time limit (M17). It ends at the two events, or by `cancelFocusMoves()` or a newer move.
- **Why no time limit (M16).** The window regains focus 50–110 ms after the prompt's success or *OK* (checks 239 (8) and (10), check 240 (c)). If another window keeps the focus (the notification shade pulled down, a system dialog), the user cannot move TalkBack's focus in KeltKey's window meanwhile, and when KeltKey's window regains focus the move lands where it was meant to. `cancelFocusMoves()` drops it when KeltKey goes to the background or the Codes list is left after the delivery. A cancel between a prompt's success and the delivery finds no wait and is lost; that move waits for the window focus after the return (M16's accepted limitation). The save has no such gap: M15's wait is cancelled the same way until the delivery. The `confirming` guard stays active while it waits, so no second prompt starts meanwhile. The update wait has no time limit either. The opened row and the card replace composed nodes on screen (the closed row's content by `CodeDisplay`, the card's button by `CodeDisplay`), so their layout changes and Compose sends an update after the frame (§4.2). A new row in the visible part of the list does the same. A new row that is listed but outside the visible part changes no composed node, and nothing in Compose guarantees an update for it (§4.2); its wait may then end at a later, unrelated update, the known limitation of M15.
- **No touch check.** The move does not look at touch exploration (M14), and neither does the save's check (M15).

### 4.2 Compose's accessibility update (T7, F24)

Sources: `androidx.compose.ui:ui-android:1.12.1` sources jar (§5.1), `androidMain/…/platform/AndroidComposeViewAccessibilityDelegateCompat.android.kt` ("delegate"); `androidx.compose.runtime:runtime-android:1.12.1`, `androidx.lifecycle:lifecycle-runtime-android:2.11.0`, `lifecycle-runtime-compose-android:2.11.0` and `org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0` sources jars (Google Maven, Maven Central), the versions the build resolves.

**The frame that composes the change.** Each routine hands its change to Compose by setting a `StateFlow` on the main thread: `codeShown` sets `CodesViewModel._open` or `AddCodeViewModel`'s check, and the save's state is the `codesVm.items` emission that `awaitSavedList` returns. From there:

1. The composition collects the flow with `collectAsStateWithLifecycle`, which collects inside `repeatOnLifecycle` (`FlowExt.kt` l. 176–179), and that runs on `Dispatchers.Main.immediate` (`RepeatOnLifecycle.kt` l. 83). So the collector resumes in the same main-thread message, inline or right after the routine's coroutine suspends in `awaitFrame()`, and writes the value into the composition's snapshot state. This holds while KeltKey is started. While it is stopped, the collector is suspended and the frame clock is paused (`WindowRecomposer.android.kt` l. 388–399), so a delivery during M16's accepted lost cancel is composed only after the return.
2. That global write makes `GlobalSnapshotManager` send the apply notifications on `AndroidUiDispatcher.Main` (`GlobalSnapshotManager.android.kt` l. 42–56). `AndroidUiDispatcher.dispatch` posts its task both as a handler message and as a Choreographer frame callback (`AndroidUiDispatcher.android.kt` l. 133–145), and runs it at whichever comes first.
3. The apply notification puts the Recomposer into pending work (`Recomposer.kt` l. 1052–1075). The Recomposer then requests a frame through the same dispatcher's frame clock (l. 626; `AndroidUiFrameClock.android.kt` l. 49–51, `AndroidUiDispatcher` l. 113–121).
4. In the dispatcher's frame callback, its tasks run first and then the frame requests (l. 66–70). So a frame request made by a task in that same callback still runs in that frame. The Recomposer recomposes and applies the change inside it (`Recomposer.kt` l. 626).

`awaitFrame()` posts its Choreographer callback in the routine's message too, and it resumes inside that callback (`HandlerDispatcher.kt` l. 207–210). Both callbacks are posted before the next vsync, so the change is composed in the frame in which `awaitFrame()` resumes. Their order within that frame is not fixed:

- If KeltKey's callback runs first, the dispatcher's tasks that run after it, inside the same frame and before the recomposition, can include the delegate's batch loop. That loop would then send events about the tree before the change.
- If Compose's callback runs first, the semantics check that the recomposition posts is queued before anything KeltKey posts later.

`awaitFrameEnd()` covers both orders. `Handler.postAtFrontOfQueue` puts its message at the head of the main queue, so it runs as soon as the frame's message has ended, ahead of the posted semantics check. Every event Compose sends after it comes from a message after the composing frame. The frame's traversal also measures the lazy list, which composes a new visible row there. KeltKey's own `Recomposer.awaitIdle()` would not do the job: a Recomposer stays in pending work while any frame awaiter exists (`Recomposer.kt` l. 377–386), and the countdown bar's `Animatable.animateTo` awaits frames for as long as the code shows (`CountdownBar.kt` l. 35–39).

Compose sends `TYPE_WINDOW_CONTENT_CHANGED` from two steps, both on the main thread and both after the frame in which the semantics changed:

- **Semantics checks.** A semantics change calls `onSemanticsChange`, which posts `semanticsChangeChecker` to the view's handler unless a check is already pending (delegate l. 2295–2306). The checker first runs `measureAndLayout`, then `checkForSemanticsChanges`, which compares the current semantics tree with its copy and sends the property-change events of every changed node, with the new content description in the event, in one run (l. 2289–2293, l. 2452–2468, `sendSemanticsPropertyChangeEvents` from l. 2510). A node that gains or loses children is not reported there but queued as a subtree change (`notifySubtreeAccessibilityStateChangedIfNeeded`, l. 2374–2378).
- **Subtree batches.** `boundsUpdatesEventLoop` sends a `CONTENT_CHANGE_TYPE_SUBTREE` event for every layout node queued since its last run, then posts a semantics check, then waits `SendRecurringAccessibilityEventsIntervalMillis = 100` ms (l. 273, l. 2313–2359). A layout change of a node queues it too (`onLayoutChange`, from l. 2361). A subtree event makes the accessibility services drop their cached node infos of that subtree.

The lazy list sends nothing for an item added outside its visible part. Its semantics node (`foundation-android:1.12.1` sources, `commonMain/…/lazy/layout/LazyLayoutSemantics.kt`) has `shouldAutoInvalidate = false` (l. 121–122), and `update` invalidates its semantics only when the orientation or the scroll flags change (l. 150–176). So its `collectionInfo` (l. 194) is not re-read for a new item count, and no visible node moves. Whether some other update follows is then a matter of chance; this is the known limitation of M15.

Each event goes out at once through `sendEvent` (l. 1313–1330) to the content view, whose delegate is `AccessibilityFocusMoves`. So every event after the frame describes the composed tree, and each step sends all of its events in one run: the first event of a step is followed by the others before the main thread does anything else. When KeltKey's move follows in a later frame, the first update may be a property change of another node, because a node that gains or loses children is reported only in the next subtree batch (delegate l. 3003–3035, l. 2313–2359). The move is still read with current content because every target is a node TalkBack has never seen: `CodeDisplay` replaces the closed row and the card's button in another branch of the composition, and a saved row is a new item, so each gets a new semantics id and virtual view id (§5.1). TalkBack fetches such a node, and the children its readout reads, from Compose's provider when the focus event arrives. F24 happened because the old card target was the same merging `Card` node before and after the code appeared.

**What went wrong before (F24).** On build `a5919dd` the card's move came one frame after the window focus. `codeShown` had set the code and the card carried its tag, but Compose had not yet sent the update that carried it: TalkBack read the card at 19:05:28.150 as "Unbenannt", and the card's code reached TalkBack at .184. The move had come between the composition and Compose's update. The opened row and the saved row passed by timing on that build, not by design.

### 4.3 Hearing the code (M4, T9)

**Why the card read the code twice and the row once (build `d949675`).** Both had a live region on their code's wrapper: the card a polite one (strongbox-self-test T14), the row an assertive one. TalkBack queues a live region's announcement as uninterruptible by new speech: polite gives `QUEUE_MODE_UNINTERRUPTIBLE_BY_NEW_SPEECH`, assertive `QUEUE_MODE_INTERRUPT_AND_UNINTERRUPTIBLE_BY_NEW_SPEECH` (`TB/compositor/rule/EventTypeWindowContentChangedFeedbackRule.java` l. 401–407, `TU/output/SpeechController.java` l. 50–108). A focus readout gets `QUEUE_MODE_FLUSH_ALL` (`EventTypeViewAccessibilityFocusedFeedbackRule.java` l. 378–380), which removes only items that are interruptible by new speech (`TU/output/SpeechControllerImpl.java` l. 1369–1386, predicate l. 2712–2721). The order in which the two reached TalkBack decided the rest:

- **Card.** The card's move waited for Compose's report of the code, and that report was the live region's event itself. TalkBack queued the announcement first (wrapper node 47470, 20:18:36.061) and the focus readout after it (card node 47408, .066). The readout's flush could not remove the announcement, so both were spoken in full: the code twice.
- **Row.** The move came before Compose sent the row's change. TalkBack queued the readout first (row node 43998, 20:17:40.283; also 19:04:48.400 on `a5919dd`) and received the assertive announcement 16 ms later (wrapper node 44029, .299). Its interrupt bit stopped the readout, which is interruptible, and the announcement was spoken; the same text again at .303 is dropped by TalkBack's duplicate check (`setTtsSkipDuplicate(true)`, l. 213; `SpeechControllerImpl.java` l. 1340). So on the row the announcement cut off the readout, and only because the move happened to come first.

The timing function makes the update come before the move at every site (M17). With any live region, all three sites would then speak the announcement in full and the readout after it, and no TalkBack path lets a readout cut off a live-region announcement. A `TYPE_ANNOUNCEMENT` sent when the code appears would not help either: TalkBack queues an announcement of up to 30 characters as uninterruptible too (`EventTypeAnnouncementFeedbackRule.java` l. 61–69 with `QUEUE_MODE_INTERRUPTIBLE_IF_LONG`, `TB/compositor/Compositor.java` l. 274 and l. 531–536).

**The fix (M4).** Neither the row nor the card announces the code when it appears: `CodeDisplay` has no live region (§6.9). The code is heard from TalkBack's focus readout of the target, which the move causes (§5.2): once, at all three sites, and always with the current content (M17). Only if the move did not land does KeltKey announce the code:

```kotlin
/**
 * The safety net (talkback-focus-after-prompt M4, T9, §4.3): announces the code that [shownCode] still gives, once,
 * if KeltKey is in front with TalkBack on. Never logs the code.
 */
@Suppress("DEPRECATION")                                        // TYPE_ANNOUNCEMENT, deprecated since API 36 (T9)
private fun announceCode(what: String, shownCode: (() -> String?)?) {
    val code = shownCode?.invoke() ?: return
    if (!touchExploration || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
    val root = composeRoot ?: return
    val event = AccessibilityEvent(AccessibilityEvent.TYPE_ANNOUNCEMENT)
    root.onInitializeAccessibilityEvent(event)
    event.text.add(getString(R.string.code_a11y, spokenDigits(code)))
    root.parent?.requestSendAccessibilityEvent(root, event)
    Log.d(TAG, "TalkBack: code announced on $what")
}
```

- **When.** For every outcome of `moveFocusEarly` but `focus moved`: `focus already on …` (TalkBack's focus was on the target already, so Compose sends no focus event and TalkBack reads nothing), `not found`, `refused`, `unavailable`, `failed`, and every `dropped` line. This is the one decision at the end of `moveFocusEarly`.
- **What.** `shownCode` reads the state at that moment: for the row, the code of `codesVm.open` while it is this row's (`rowCode`, §6.1); for the card, the code of `addVm.check` while the check is the one the prompt started (`cardCode`, §6.2); for the save, null, because the new row is closed and shows no code. So nothing is announced for a row that closed, for a check that was left or confirmed or shows *Show new code* after an expiry, while KeltKey is in the background, or with TalkBack off. In practice `dropped (cancelled)` announces nothing: `onStop` and `onLeave` close the row, and on the check screen KeltKey is no longer started.
- **How it is spoken.** TalkBack speaks a `TYPE_ANNOUNCEMENT` from its text (`EventTypeAnnouncementFeedbackRule.java` l. 56–69), and the system always dispatches the type (`AccessibilitySecurityPolicy.canDispatchAccessibilityEventLocked`, l. 182–184). "Code 1 2 3 4 5 6" has fewer than 30 characters, so it is queued as uninterruptible and spoken after what TalkBack is saying. The event goes through `AccessibilityFocusMoves` like every event of the window; it is no content change, so it ends no wait.
- **What the safety net cannot see.** `MOVED` means that Compose performed the action, not that TalkBack spoke the readout. If TalkBack drops or replaces the focus event after a `focus moved` (its event filter, a later placement of its own as in §9 question 6, a jump as in F21), nothing says the code. This residual case is accepted (M4); check 242 fails a run in which the code was not heard after `focus moved` and records TalkBack's log for it.
- **Heard at least once.** If the move landed, TalkBack reads the code once; if not, the announcement says it once. TalkBack may read it again later when its own focus reaches the target; that is acceptable (M4). The row and the card run the same code, so they behave identically.

## 5. Moving TalkBack's focus (T2, M14)

`ui/AccessibilityFocus.kt`:

```kotlin
fun rowFocusTarget(id: String): String = "row:$id"    // the test tag of a row of the Codes list, main list or trash
const val CARD_FOCUS_TARGET = "card"                   // the check screen's code card while it shows a code
const val CARD_BUTTON_FOCUS_TARGET = "card-button"     // the button inside the card while it shows no code (M7)

enum class FocusMove { MOVED, ALREADY_THERE, NOT_FOUND, REFUSED, UNAVAILABLE }

/** Sets TalkBack's focus onto the node tagged [tag] in the composition of [root], a Compose root view. Main thread. */
fun moveAccessibilityFocus(root: View, tag: String): FocusMove
```

`moveAccessibilityFocus` does, in this order:

1. `val owner = (root as? RootForTest)?.semanticsOwner ?: return UNAVAILABLE` and `val provider = root.accessibilityNodeProvider ?: return UNAVAILABLE`.
2. `val id = owner.getAllSemanticsNodes(mergingEnabled = false).firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == tag }?.id ?: return NOT_FOUND`. The unmerged tree is used, so the tag is read from the target's own node, also when the node merges its descendants.
3. `val info = provider.createAccessibilityNodeInfo(id) ?: return NOT_FOUND`. Then `provider.addExtraDataToAccessibilityNodeInfo(id, info, SEMANTICS_ID_EXTRA, null)` with `SEMANTICS_ID_EXTRA = "androidx.compose.ui.semantics.id"`, and `if (info.extras.getInt(SEMANTICS_ID_EXTRA, -1) != id) return UNAVAILABLE`. This checks that the semantics id is the node's virtual view id, which Compose does not promise (§5.1); without the check, a Compose change could put TalkBack's focus on another node.
4. `if (info.isAccessibilityFocused) return ALREADY_THERE`.
5. `return if (provider.performAction(id, AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)) MOVED else REFUSED`.

It has no state. A `RuntimeException` from Compose (for example while a node detaches during the walk) is not caught here; the caller catches it.

**The targets.** `CodeRow` applies `.testTag(rowFocusTarget(entity.id))` to the clickable `Row` of a closed or destroyed row, right after its `semantics { customActions = … }`, and passes the same tag to `CodeDisplay` for a row that shows a code, in the main list and in the trash. `CheckScreen` passes `CARD_FOCUS_TARGET` to the card's `CodeDisplay`, so the card's code is a target while it shows one. `CodeDisplay` puts the tag on its clickable, merging node, the one TalkBack focuses (§6.9). The `Button` in the card's `else` branch, which exists only while the card shows no code, carries `CARD_BUTTON_FOCUS_TARGET`, so after an expired code the move lands on *Show new code* (M7):

```kotlin
Button(
    onClick = onPrompt,
    modifier = Modifier.testTag(CARD_BUTTON_FOCUS_TARGET),   // M7: no code → the button
) { Text(stringResource(label)) }
```

`Button` passes `modifier.semantics { role = Button }` to its clickable `Surface`, which applies it to one `Box` together with `surface`, `clickable` and `childSemantics` (Material3 1.4.0 bytecode, `material3-android/1.4.0/…/material3.aar`, `ButtonKt.Button` and `SurfaceKt$Surface$2`, checked with `javap`). So the tag sits on the button's own semantics node, the one TalkBack focuses. The two check-screen tags exist under opposite conditions (`code != null`, `code == null`). `MainActivity` chooses the tag from `AddCodeViewModel.check`, which is ahead of the composition: while the view model has a code and the composition does not show it yet, the card's tag is not found and the next frame looks again (§4.1). So the move never lands on a button that the next composition replaces.

**What a test tag publishes.** A test tag is not the node's resource id, because `testTagsAsResourceId` is not set (`AndroidComposeViewAccessibilityDelegateCompat.android.kt` l. 741–760). A service gets it only if it asks for the extra data `androidx.compose.ui.semantics.testTag` (l. 180, l. 936–938, l. 1879–1887), and content capture passes it on as a resource id (`androidMain/…/contentcapture/AndroidContentCaptureManager.android.kt` l. 380–383). TalkBack does not read it, so it changes nothing TalkBack says and nothing in the swipe order. The row's tag holds the entry's id, a random Base64url string (`TotpImporter.newId`) with no name, account or secret; the card's tags are constants. No `focusable()`, no `FocusRequester` and no `testTagsAsResourceId`.

**The move in `MainActivity`** is `moveFocusEarly` (§4.1). It uses

```kotlin
private var composeRoot: View? = null       // set in setContent from LocalView.current, cleared on dispose
```

`composeRoot` is set at the top of `setContent { … }` by `val root = LocalView.current; DisposableEffect(root) { composeRoot = root; onDispose { if (composeRoot === root) composeRoot = null } }`. `LocalView` is the Compose view of the activity's window (`AndroidComposeView`), not a dialog's.

- **No touch check.** The move runs also while the user touches the screen (M14). TalkBack turned off, or KeltKey in the background, drop it. Every drop is logged.
- **Outcomes.** All are recoverable, and TalkBack's focus stays where TalkBack put it unless the outcome is `MOVED`; every other outcome ends with the safety net of §4.3. `NOT_FOUND`, after ten frames: the target is not composed (off screen, hidden by the search, the entry vanished). A check screen left or confirmed before the move gives `dropped (target gone)` (§6.2). `REFUSED`: Compose's provider refused (the node is no longer in its current tree, or touch exploration was turned off meanwhile). `UNAVAILABLE` is logged as WARN because it means that a Compose update changed what §5.1 relies on; KeltKey then behaves as before this spec. The exception path is WARN for the same reason.
- **Never cleared first.** KeltKey does not perform `ACTION_CLEAR_ACCESSIBILITY_FOCUS`. Compose's own focus action clears the previous node (§5.1), and `ALREADY_THERE` makes no second event, because TalkBack drops a clear and focus of the same node within 1 s (§5.2).

**Why no input focus.** TalkBack syncs its focus to an input-focus event only when the node does not already have TalkBack's focus (`TB/actor/FocusManagerInternal.java` l. 140–156, with `forceRefocus = false` from `TB/Mappers.java` l. 276–286 and `TB/Feedback.java` l. 1798). Check 239 (7) hit exactly that case (F22). An accessibility-focus action needs neither a focusable target nor any rule about who holds the input focus, so the search field and the keyboard stay as they are (M7), and keyboard and D-pad users without TalkBack are not affected.

**No announcement from the move.** The move sends `TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED` and `TYPE_VIEW_ACCESSIBILITY_FOCUSED`, no content change, so it ends no wait of §4.1. Neither target nor any node inside it is a live region (M4). The move's own focus event passes through `AccessibilityFocusMoves` like any other, and `lastMoveAt` silences the tones as for TalkBack's own moves.

### 5.1 Finding the node and performing the action (question 1)

Sources: `androidx.compose.ui:ui-android:1.12.1` in the Gradle cache (`/projects/sandbox/.gradle/caches/modules-2/files-2.1/androidx.compose.ui/ui-android/1.12.1/…/ui.aar`, bytecode checked with `javap`) and its sources jar from Google Maven (`ui-android-1.12.1-sources.jar`, the same release). Paths below are relative to that jar.

- **The action exists and is public on the Android side.** `View.getAccessibilityNodeProvider()` and `AccessibilityNodeProvider.performAction(int, int, Bundle)` are public Android API. Compose installs its delegate on `AndroidComposeView` (`androidMain/…/platform/AndroidComposeView.android.kt` l. 1093), whose `getAccessibilityNodeProvider` returns Compose's provider (`androidMain/…/platform/AndroidComposeViewAccessibilityDelegateCompat.android.kt` l. 2261–2263). `ComposeAccessibilityNodeProvider.performAction` calls `performActionHelper` (l. 3285–3287), which handles `ACTION_ACCESSIBILITY_FOCUS` with `requestAccessibilityFocus(virtualViewId)` (l. 1412–1427). That function returns false unless touch exploration is on, and does nothing for a node that already has the focus; otherwise it sends `TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED` for the previous node, sets the new one and sends `TYPE_VIEW_ACCESSIBILITY_FOCUSED` (l. 1239–1265). So no clear is needed first. `performActionHelper` refuses only nodes outside its current tree and nodes with `IsSensitiveData` (l. 1413–1420), which KeltKey does not set.
- **The node's id.** The semantics id is public: `SemanticsNode.id`, documented as matching the extra `androidx.compose.ui.semantics.id` (`commonMain/…/semantics/SemanticsNode.kt` l. 108–112), and `LayoutInfo.semanticsId` (`commonMain/…/layout/LayoutInfo.kt` l. 62–63). No public API returns the `SemanticsNode` of a given composable: `DelegatableNode.requireSemanticsInfo()` and `requireLayoutNode()` are `internal` (`commonMain/…/node/DelegatableNode.kt` l. 365–371; public only in bytecode), and `SemanticsListener` is `internal` (`commonMain/…/semantics/SemanticsListener.kt` l. 20). The public route is the semantics tree: `RootForTest.semanticsOwner` (`commonMain/…/node/RootForTest.kt` l. 27–35, no opt-in annotation), `SemanticsOwner.getAllSemanticsNodes(mergingEnabled, skipDeactivatedNodes)` (`commonMain/…/semantics/SemanticsOwner.kt` l. 92–103), `SemanticsNode.config` (unmerged in the unmerged tree, `SemanticsNode.kt` l. 242–255), and `SemanticsProperties.TestTag` (public, with the receiver property `testTag`, `SemanticsProperties.kt` l. 1173). `AndroidComposeView` implements `ViewRootForTest`, which extends `RootForTest` (`AndroidComposeView.android.kt` l. 259–263), and `LocalView` provides it (`androidMain/…/platform/ComposeViewContext.android.kt` l. 500).
- **Id to virtual view id.** Compose maps a semantics id to the same virtual view id, except the root, which becomes `HOST_VIEW_ID` (`semanticsNodeIdToAccessibilityVirtualNodeId`, delegate l. 3037–3042, `private`; the provider's node map says the same, l. 363–366). KeltKey's targets are never the root. Step 3 of `moveAccessibilityFocus` checks the mapping with public API: `addExtraDataToAccessibilityNodeInfo` with the key `androidx.compose.ui.semantics.id` looks the node up by its virtual view id and writes its semantics id (delegate l. 1836–1842 and l. 1888–1889).
- **Rejected routes.** `testTagsAsResourceId`: it would publish the tag as the node's resource id, and the lookup needs `RootForTest` either way, because no public API maps a resource id to a semantics node. A `SemanticsPropertyKey` of KeltKey's own instead of a test tag: it would stay out of the extra data and content capture, but the tag holds nothing secret (§5), and a test tag is Compose's standard marker. `AccessibilityNodeInfo.performAction` on a node info the app created itself: the framework requires a sealed node, which only the system makes. Walking the provider's node infos from the host: the child ids are hidden API (`AccessibilityNodeInfo.getChildId`). An interop `View` with `View.performAccessibilityAction`: a second TalkBack stop (research §6).

**Risk.** Every call is public, non-experimental API, and no opt-in is needed. Two points are outside Compose's documented contract: `RootForTest` is documented as "to be used in tests", and the root view implementing it is an implementation detail (true since Compose 1.0); the semantics id being the virtual view id is private behaviour, though `SemanticsNode.id`'s KDoc relies on it. If a Compose update breaks the first, the move returns `UNAVAILABLE`; if it breaks the second, step 3 returns `UNAVAILABLE` before any action. Both are logged as WARN, no wrong node gets the focus, nothing crashes, and TalkBack's focus stays where TalkBack put it, as before this spec. Check 239 (8) and every later device run show the line. A Compose update is a maintainer-reviewed dependency change in this project, so the line is seen before a release.

### 5.2 How TalkBack reacts (question 2)

Sources: TalkBack `github.com/google/talkback` at `229212f` (as the research), paths abbreviated as in the research (`TB/`, `TU/`); Android framework `platform_frameworks_base` (GitHub mirror `aosp-mirror`, `main` at `1cdfff55`).

- **TalkBack follows it.** Accessibility focus is one state of the system, not TalkBack's own. When an app's view sends `TYPE_VIEW_ACCESSIBILITY_FOCUSED` for a virtual node, `ViewRootImpl` makes it the window's focused node (`core/java/android/view/ViewRootImpl.java` l. 10991–11002), and the accessibility manager moves the focused window and node (`services/accessibility/…/AccessibilityWindowManager.java` l. 1675–1686). The event reaches TalkBack because it comes from a window the accessibility layer reports (`AccessibilitySecurityPolicy.canDispatchAccessibilityEventLocked`, l. 176–209). TalkBack reads the focus from the system (`TB/focusmanagement/AccessibilityFocusMonitor.java` l. 100–106, `findFocusCompat(FOCUS_ACCESSIBILITY)`), so its next swipe or double-tap starts from KeltKey's target.
- **TalkBack keeps it.** After a prompt the move comes before TalkBack's screen-state step for the window change. That step runs once per change, at least `WINDOW_CHANGE_DELAY_MS = 550` ms after it, and keeps a valid accessibility focus it finds in the window instead of placing its own (`TB/focusmanagement/FocusProcessorForScreenStateChange.java` l. 87–116, l. 147–149, l. 172–185). Check 239 (8) logged that step with `FAIL_HAS_VALID_FOCUS` and no TalkBack focus event after the move (F23). The after-save dialog's closing is a window change of the same kind. After a save without the dialog no window changes; TalkBack placed its own focus about 0.7 s after *Confirm* (check 238 F14), and which of its processors did that is not in the check 238 log. KeltKey's move comes once the list's data includes the save and the timing function has seen Compose's update and the window focus (M17, T6, §6.3); on build `a5919dd`, which moved once the row was composed, check 240 (d) measured (`list updated after 217–238 ms`, the move 42–50 ms later). TalkBack kept it there too: on build `a5919dd` no TalkBack focus event followed the move, and TalkBack read the new row (check 240 (d)).
- **It is spoken as a new focus.** `TB/compositor/EventFilter.java` l. 90–115 passes every accessibility-focus event to the compositor; it drops one only after a granularity move, cursor control or a closed IME, or when TalkBack muted its own action. `TB/interpreters/AccessibilityFocusInterpreter.java` `interpret` (l. 264–304) looks for TalkBack's own action record of the event; it matches only the same node within 300 ms (`TB/focusmanagement/record/AccessibilityFocusActionHistory.java` l. 129, l. 294–327). TalkBack has made no focus action on KeltKey's target, and when the target already has the focus, Compose sends no event (`ALREADY_THERE`). So the event has no record, and `isInitialFocus` is false.
- **It interrupts and replaces queued speech.** For a focus event that is not TalkBack's initial focus after a screen change, the queue mode is `QUEUE_MODE_FLUSH_ALL` (`TB/compositor/rule/EventTypeViewAccessibilityFocusedFeedbackRule.java` l. 378–380; TalkBack's own restore gets `QUEUE_MODE_QUEUE`). `FLUSH_ALL` contains the interrupt bit (`TU/output/SpeechController.java` l. 50–80), and with it `SpeechControllerImpl` removes every queued item that can be interrupted and stops the current one if it can be (`TU/output/SpeechControllerImpl.java` l. 1369–1386, predicate l. 2712–2721). What TalkBack is still speaking from the prompt, its own readouts queued with `QUEUE_MODE_QUEUE` and the window title are interruptible, so they go: check 239 (8) heard the prompt's "Fingerabdr…" cut off mid-word (F23). A live-region announcement would not be removed: TalkBack queues it as uninterruptible by new speech, which is why the card read the code twice (§4.3); KeltKey has none (M4). The new focus's hint replaces every pending focus hint (`TB/eventprocessor/ProcessorAccessibilityHints.java` l. 234–238, `Feedback.interrupt(HINT, 2)`), so the hints of the element TalkBack had focused first are not spoken.
- **What it reads.** The readout is `treeNodesDescription.aggregateNodeTreeDescription(node, event)` of the target (`EventTypeViewAccessibilityFocusedFeedbackRule.java` l. 181–235). For the opened row that is its non-actionable children: the wrapper's description, "Code 1 2 3 4 5 6" (T5, research §1); the copy icon has no semantics (M11), and the row has no role. The hint names the row's one click action, `code_copy_a11y` ("zum Code kopieren doppeltippen"); there is no long click and no custom action to hint (M11, §6.7). TalkBack adds its own words when the focus enters the list, such as the list's name or size (`getCollectionItemTransitionDescription`, l. 249; "In der Liste. 10 Einträge" in check 239 (8)); they are TalkBack's and are only recorded. The card's code element reads the same as the opened row, "Code …" and the copy hint (M19, §6.9); the new row after a save reads its closed content.
- **What would not work.** A clear followed by a focus on the same node within `CLEAR_SET_A11Y_FOCUS_WINDOW = 1000` ms is dropped unspoken, when the cleared node was the last one TalkBack spoke (`TB/eventprocessor/AccessibilityEventProcessor.java` l. 137, l. 308–357). So "clear first" on the node TalkBack already focuses would be silent, which is why KeltKey never clears (§5).

### 5.3 Why the move need not wait for TalkBack (question 3)

The move comes about 0.1 s after the prompt's success (check 239 (8) and (10)), before TalkBack's screen-state step, which then finds KeltKey's focus valid and keeps it (§5.2, F23). So there is nothing to wait for from TalkBack: TalkBack's own first focus event is not needed as a sign that TalkBack is done, because TalkBack does not replace a valid focus. The move waits only for two events of KeltKey's own window (M17, §4.1). The window focus is needed because the prompt's success callback comes while the prompt is still shown. Compose's update is needed because the window focus can come back before Compose has sent any update from the composed tree (F24, §4.2). The move cuts off the prompt's remaining speech, which is what the maintainer wants: the prompt is closed, and the code is what the user needs next (M14). After the after-save dialog the same holds with *OK* in place of the success. Without the dialog no window changes; the move needs the list's data to include the save, then the timing function (Compose's update and the window focus, normally there already at the delivery, T6) and the frame search (§6.3).

TalkBack's restore no longer has to find the row unchanged. The row opens right after the fingerprint, its text changes, and TalkBack's restore would land on (i) (research §3, check 236 case 1), but KeltKey's move comes first. The code is computed and shown right after the fingerprint.

### 5.4 What KeltKey does without (question 4)

The early moves need only the timing function of §4.1, the frame search and, after a save, the single list check of M15. KeltKey has none of the following (M4, M17, M18):

| Not in KeltKey | Why |
|---|---|
| A wait for TalkBack to settle, its 2500 ms fallback timeout and its log line `settled after …` | The early move does not wait for TalkBack (M14): TalkBack keeps a valid focus it finds after the return (§5.2, F23), so there is nothing to settle. |
| Touch handling of that wait (an *explored* result, an `explored` flag, an `onExplored` callback) and R2.3's old rule that a touch ends the wait | With no wait for TalkBack there is nothing for a touch to abort. The early moves and the save's check ignore touches (M14, M15); a touch after the move keeps the user's focus (R2.3, F16). `lastMoveAt` still counts hover events for the tones (strongbox-self-test T18). |
| An input-focus move onto a row or the card (`FocusRequester`, `focusable`, a focus request with an expiry) | An input-focus event on the node TalkBack already focuses is a no-op for TalkBack (§5, "Why no input focus"; F20, F22). |
| A clear-then-request of the input focus, and M13's re-read of the opened row through it | It did not make TalkBack read the opened row again (check 239 (7), F22), and a clear and focus of the same node within 1 s is dropped by TalkBack (§5.2). |
| A match of the code's description text before the card's move, or a wait for the saved row to be composed before the move | Any update Compose sends after the frame reflects the change (M17, §4.2); the frame search covers the composition of a new row (§4.1). |
| A live region on the opened row or on the check screen's code | TalkBack does not let a focus readout cut off a live-region announcement, so the code would be read twice in full (§4.3). The code is heard through the readout and announced only when the move does not land (M4). |
| A time limit on the window-focus wait or the update wait | The user cannot move TalkBack's focus in KeltKey's window while another window has the focus, so the move lands right when the window is back (M16, §4.1). The opened row, the card and a visible new row are followed by an update (§4.2); a listed new row outside the visible part is M15's known limitation. |

## 6. Call sites

### 6.1 Codes list after a row's prompt (case 1, M3, M6, M14, M17)

In `promptCode`, after `authenticateMac` returns:

```kotlin
val successAt = SystemClock.elapsedRealtime()               // for the log lines only; nothing starts here (M17)
val successWall = System.currentTimeMillis()
if (codesVm.codeShown(item, authorized)) {                  // the row opens with its code at once (M6, T4)
    appContainer.codeClipboard.clearSoon()
    if (touchExploration) {
        moveFocusEarly("row", successAt, successWall, { rowCode(entity.id) }) { rowFocusTarget(entity.id) to "row" }   // the delivery: M17, §4.1
    }
}

/** The code the opened row of [id] still shows, for the safety net (M4, §4.3); null once it closed or another row opened. */
private fun rowCode(id: String): String? = (codesVm.open.value as? OpenRow.Code)?.takeIf { it.id == id }?.code
```

`codeShown` computes the code on IO and opens the row, as before this spec; that is the change handed to Compose. Right after it, `moveFocusEarly` starts the timing function (M17): it waits one frame, then for Compose's next update, and then for KeltKey's window focus only if the prompt has not given it back by then. Then KeltKey sets TalkBack's focus onto the opened row (§5), before TalkBack has placed its own focus in the window. TalkBack drops what it is still saying from the prompt and reads the opened row: the code and the copy hint (§5.2, §6.8). Nothing is announced before it (M4).

The outcomes:

- **Moved:** `TalkBack: focus moved to row`; TalkBack reads the row.
- **Not moved:** `focus already on row`, `focus target row not found`, `refused`, `unavailable` or `failed` leave TalkBack's focus where it is (§5), and the safety net announces the code while the row still shows it (`TalkBack: code announced on row`, §4.3).
- **`onStop` or `onLeave` after the delivery, before the move:** `early move to row dropped (cancelled)`; `onStop` and `onLeave` close the row as they always did, so nothing is announced.
- **`onStop` while `codeShown` still computes:** the cancel finds no wait and is lost, and `codeShown` then opens the row after `onStop`'s `closeOpen()`. The move registers its triggers while KeltKey is stopped; it runs after the return, once the window has focus again and Compose has sent its update, and lands on the opened row, which TalkBack itself restores its focus to after a return. `onLeave` in that time gives `focus target row not found` and the safety net's announcement (M16's accepted limitation).
- **Another window keeps the focus:** the move waits, with the row open, until KeltKey's window has focus again, and then runs (M16).

If `codeShown` returns false (the entry vanished, the computation failed), nothing opens and nothing moves. The `confirming` guard stays active until `moveFocusEarly` returns, so a double-tap on another row meanwhile starts no second prompt; a double-tap on the opened row copies (M11). Without TalkBack nothing changes: no wait, no move.

**Search field (M7).** The move sets only TalkBack's focus. If the search field holds input focus, it keeps it, and KeltKey neither opens nor closes the keyboard; the query and the filtered list stay. The same holds for the move after a save (§6.3).

### 6.2 Check screen after its prompts (cases 2 and 3, M3, M5, M14, M17)

`promptCheck(auto: Boolean)`: `CheckScreen`'s `onAutoPrompt` passes `true`, *Show code* and *Show new code* pass `false`. Every check prompt moves the focus: the automatic prompt (case 2), the automatic prompt for the TEE key after a failed StrongBox self-test (strongbox-self-test R2.6), *Show new code* and *Show code* (case 3). *Show code*, which appears after the automatic prompt was cancelled or failed, moves too, because without a live region its code would otherwise be heard only if TalkBack's own focus happened to reach the card (M4, M5). `auto` still tells `addVm.autoPromptStarted()` apart in `CodesRoute`; `promptCheck` no longer reads it for the move, and `movesFocus` goes.

Case 3 needs the move because TalkBack's own focus after the return is not reliably the card: in check 239 F15 it put its focus on *Back* and kept it there. TalkBack's log has no `FocusActionRecord` line for that return, so why it chose *Back* is not visible; the move makes case 3 independent of it. `CodesRoute`, `CheckScreen` and `CheckFlow` keep their signatures. When the card already has TalkBack's focus, the move logs `focus already on card`, and the safety net announces the code (§4.3).

Nothing is set up at the prompt's success. The self-test (case 2) runs inside `codeShown`, and a window-focus gain while it runs is in `windowFocused` when the delivery reads it (T6). The code shows at once, as before:

```kotlin
val successAt = SystemClock.elapsedRealtime()               // for the log lines only; nothing starts here (M17)
val successWall = System.currentTimeMillis()
if (addVm.codeShown(alias, started, authorized)) {
    appContainer.codeClipboard.clearSoon()
    if (touchExploration && addVm.generation == started) {
        moveFocusEarly("card", successAt, successWall, { cardCode(started) }) { cardTarget(started) }   // the delivery: M17, §4.1
    }
}                                                           // false: a TEE retry, a refusal or a stale result, no move

/** The check screen's target (M7): the card while it shows a code, else the button inside it; null once the check is over. */
private fun cardTarget(started: Int): Pair<String, String>? {
    if (addVm.generation != started) return null
    val check = addVm.check.value ?: return null
    return if (check.code != null) CARD_FOCUS_TARGET to "card" else CARD_BUTTON_FOCUS_TARGET to "card (Show new code)"
}

/** The code the check screen still shows for the prompt of [started], for the safety net (M4, §4.3); null otherwise. */
private fun cardCode(started: Int): String? = if (addVm.generation == started) addVm.check.value?.code?.code else null
```

`moveInFrames` calls `cardTarget` once per frame, so the tag follows the view model's state at the moment of the move (§5). The move does not check whether the code is still shown (M7). If it expired before the move, the card shows *Show new code*, the button carries `CARD_BUTTON_FOCUS_TARGET`, and the move lands on it and logs `TalkBack: early move to card (Show new code) after <n> ms` and `TalkBack: focus moved to card (Show new code)`. With the move about 0.1 s after the success this is rare. If the user leaves the check screen (Back increments `generation`) or confirms (`check` becomes `null`) before the move, `cardTarget` returns null and the log says `early move to card dropped (target gone)`; `cardCode` is null then, so nothing is announced. The target is the clickable node of the card's `CodeDisplay` (§6.9), which reads "Code …" like the opened row (M19).

### 6.3 After saving from the check screen (M5 (3), M15, M17, T3)

`AddCodeViewModel` gets `val saved: StateFlow<String?>`, set to `p.id` in `confirm()` right after `showAfterSave(…)` and before `onSaved(p)`, and `fun savedSeen()`, which sets it to null. Like `afterSave` it is not saved state, and it is set also when the user left during the save.

`MainActivity.onCreate`, after `setContent`, collects it:

```kotlin
lifecycleScope.launch {
    addVm.saved.filterNotNull().collect { id ->
        addVm.savedSeen()
        if (touchExploration) {
            val savedAt = SystemClock.elapsedRealtime()
            val savedWall = System.currentTimeMillis()
            lifecycleScope.launch { focusSavedRow(id, savedAt, savedWall) }
        }
    }
}

/**
 * After a save (talkback-focus-after-prompt M15, M17, §6.3): the first list state with [id], the check of the
 * displayed list, and for a displayed row the delivery to the timing function. Nothing waits for the window focus
 * before the delivery; with the after-save dialog the timing function's window-focus trigger waits for the gain
 * after *OK* (T6). [savedAt] and [savedWall]: the save, for the log lines.
 */
private suspend fun focusSavedRow(id: String, savedAt: Long, savedWall: Long) {
    val list = awaitSavedList(id) ?: run {
        Log.d(TAG, "TalkBack: early move to row (save) dropped (cancelled)")
        return
    }
    Log.d(TAG, "TalkBack: list updated after ${SystemClock.elapsedRealtime() - savedAt} ms")
    when (savedRowPlace(list, id, codesQueryNow())) {              // the check of the displayed list (M15)
        SavedRow.LISTED ->
            moveFocusEarly("row (save)", savedAt, savedWall, null) { rowFocusTarget(id) to "row (save)" }   // the delivery: M17, §4.1
        SavedRow.HIDDEN_BY_FILTER -> Log.d(TAG, "TalkBack: saved row hidden by filter")
        SavedRow.NOT_FOUND -> Log.d(TAG, "TalkBack: saved row not found")   // defensive: the wait ensures the id
    }
}

/**
 * The first state of the Codes list's full data that contains [id] (M15): the current state if it holds the row,
 * otherwise the first later one that does; null if cancelFocusMoves ended the wait. No timeout.
 */
private suspend fun awaitSavedList(id: String): List<CodeItem>? {
    stopSavedRowWait()                                            // one wait at a time
    val stop = CompletableDeferred<Unit>()
    savedRowStop = stop
    return try {
        coroutineScope {
            val next = async { codesVm.items.filterNotNull().first { l -> l.any { it.entity.id == id } } }
            select<List<CodeItem>?> {
                next.onAwait { it }
                stop.onAwait { null }
            }.also { next.cancel() }
        }
    } finally {
        if (savedRowStop === stop) savedRowStop = null
    }
}

/** The pending wait of [awaitSavedList], or null (M15). */
private var savedRowStop: CompletableDeferred<Unit>? = null

/** Ends a pending wait of [awaitSavedList] with no move: cancelFocusMoves or a newer wait (M15). */
private fun stopSavedRowWait() {
    savedRowStop?.complete(Unit)
    savedRowStop = null
}

/** The Codes list's search text, for the check of M15; set in setContent, "" outside it. */
private var codesQueryNow: () -> String = { "" }
```

In `setContent`, right after `var codesQuery by rememberSaveable { mutableStateOf("") }`:

```kotlin
DisposableEffect(Unit) {
    codesQueryNow = { codesQuery }                                // reads the saveable state at call time (M15)
    onDispose { codesQueryNow = { "" } }
}
```

The check, in `ui/codes/CodeListSections.kt` next to `codeSections`, pure and unit-tested (§8):

```kotlin
/** Where a just saved entry's row is (talkback-focus-after-prompt M15). */
enum class SavedRow { LISTED, HIDDEN_BY_FILTER, NOT_FOUND }

/**
 * [id] in [items], the full list: in the main list that [query] keeps, only in the full list, or in neither.
 * After awaitSavedList the id is in [items], so NOT_FOUND only follows a defect.
 */
fun savedRowPlace(items: List<CodeItem>, id: String, query: String): SavedRow = when {
    codeSections(items, query).main.any { it.entity.id == id } -> SavedRow.LISTED
    items.any { it.entity.id == id } -> SavedRow.HIDDEN_BY_FILTER
    else -> SavedRow.NOT_FOUND
}
```

`codeSections` is the split the Codes list displays (`CodesRoute.kt` l. 115, with `MainActivity`'s `codesQuery`, l. 272 and l. 433). A saved row is never a ghost (its `deleted_at` is null), so it is displayed exactly when it is in `main`; order does not matter for membership, so `sortCodes` is not needed.

`select` is `kotlinx.coroutines.selects.select`, stable in kotlinx.coroutines 1.11.0, so no new dependency. `CodeItem` is `ui/codes/CodeItem.kt`'s, already imported by `MainActivity`'s Codes code.

**The result and the timing function.** The result of a save is the first list state that contains the new row and keeps it displayed. `awaitSavedList` returns it in the step in which `codesVm.items` emits it, the same emission the Codes list collects; right after `savedRowPlace` has found the row displayed, `moveFocusEarly` starts the timing function (M17). With and without the dialog the wait and the check start at the save, and the timing function at the delivery, because that is when the list changes: at *OK*, KeltKey's window has nothing new to report, so an update trigger registered there could see no update. With the dialog the update comes while the dialog is shown; the dialog's window holds the focus at the delivery, so the window-focus trigger waits for the gain after *OK* (T6). The new row is a node that TalkBack has not seen yet, so it fetches it afresh. `awaitSavedList` and the composition's collector receive the same emission in the same main-thread message, so the frame in which `awaitFrame()` resumes is the one that composes the new list, and the lazy list composes a visible new row in that frame's measure pass (§4.2). The frame search therefore finds it in its first frame. `shownCode` is null: the new row is closed and shows no code, so the save has no safety net (M4).

**Which list state includes the save (verified from the code).** The insert has finished before `saved` is set: `confirm()` awaits `importer.save(p, …)` (`AddCodeViewModel.kt` l. 636), which runs `repository.insertChecked` → `dao.insert` (`TotpImporter.kt` l. 302–310, `TotpRepository.kt` l. 51–54, a suspending Room `@Insert` that returns after its transaction has committed), and only then sets `_saved.value = p.id` (l. 664). The list's data does not keep step with the insert, though. `CodesViewModel.items` is `repository.observeAll()` (a Room query flow, Room 2.8.5) mapped on `Dispatchers.IO` with `keyStore.containsAlias` and `decodeIcon` per row, then `combine(lostKeys)` and `stateIn` (`CodesViewModel.kt` l. 81–87). Room re-runs the query only after its invalidation tracker has seen the commit, asynchronously. So the state the collector sees with `saved` is, in practice, still the list before the save. `awaitSavedList` therefore waits for the first state of `items` whose full list contains the new id. `StateFlow` replays its current value, so a state that holds the row already (a late collector after a rotation) ends the wait at once. `items` is the whole table (`TotpDao.observeAll`, `SELECT * FROM totp_entries ORDER BY created_at`, trashed rows included), with no search applied, so the commit's own invalidation starts a re-query whose state contains the row also when the search hides it. The wait is an event, not a timer, and it cannot hang once the insert is written. A state without the new row (a re-query Room started before the commit, or a `lostKeys` change that re-emits the old rows) is skipped; the state of the commit's re-query ends the wait.

`saved` is set only after `importer.save` has returned; a failed save returns from `confirm()` before it (`AddCodeViewModel.kt` l. 636–649), and *Cancel* never sets it. So a save that was not written has no wait and no move (M15).

`codesVm.items.filterNotNull().first { … }` subscribes to the `StateFlow` itself, so its `SharingStarted.WhileSubscribed(5_000)` does not matter: the upstream runs while the wait does. Every `<n>` of the save's lines counts from the collector seeing `saved`; with the dialog, `window focus back`, `accessibility update` and `early move` therefore include the time until *OK*.

**The check and its outcomes.** `savedRowPlace` checks that state once against the displayed list, with the search text at that moment. While the after-save dialog is shown, the search text cannot change, so the check gives what it would give at *OK*:

| Outcome | Log | Next |
|---|---|---|
| The row is in the displayed list (`LISTED`) | `TalkBack: list updated after <n> ms`, then the lines of `moveFocusEarly` (§4.1) | The timing function (with the dialog: until the window has focus again after *OK*), then the move; at most ten frames if the row is not composed yet |
| In the full list, not in the displayed one (`HIDDEN_BY_FILTER`) | `TalkBack: list updated after <n> ms`, `TalkBack: saved row hidden by filter` | Nothing; no move, nothing pending |
| In neither (`NOT_FOUND`); defensive, the wait ensures the id is in the full list, so this only follows a defect | `TalkBack: list updated after <n> ms`, `TalkBack: saved row not found` | Nothing; no move, nothing pending |
| `cancelFocusMoves()` (the Codes list left, `onStop`) before the state is there, or a newer save's wait | `TalkBack: early move to row (save) dropped (cancelled)` | Nothing |

There is no timeout and no handling of user interaction (M15): touches, TalkBack gestures and keys neither end nor delay the check. `focusSavedRow` registers no window-focus wait of its own; the timing function's `finally` clears its triggers, so none outlives the save's move. Rotation cancels the activity's `lifecycleScope`, and the `finally` blocks clear `savedRowStop` and the triggers.

The after-save dialog appears only for a code from a picture (the reminder) or with an icon offer (`showAfterSave`). The new row is closed and reads its closed content.

- **With the dialog**, `afterSave` is set before `saved` (T3), so the collector finds the dialog shown. `confirm()` clears the check, `CodesRoute` composes the Codes list below the dialog, and the list's data includes the save a few hundred ms later (217–240 ms without the dialog in check 240 (d); with the dialog not measured yet). The check and the delivery run then, while the dialog's window holds the focus; Compose's update for the new row comes while the dialog is shown, so at the update the flag is not set and the timing function waits for the window focus. *OK* ends the wait: `afterSaveAnswered` clears `afterSave`, the next composition removes `AfterSaveDialog`, whose `DisposableEffect` dismisses the dialog window (compose-ui `window/AndroidDialog.android.kt` l. 271–276), and the activity's window regains focus. The move follows when the timing function ends (M17), then the frame search. If *OK* comes before Compose's update, the window has focus at the update and the move follows it. The dialog is shown before `saved` is set (T3), so its window is expected to hold the focus at the update; a `window focused at the update` line while the dialog is still shown would mean that it did not, and check 242 (d) records it as a finding. TalkBack's focus events inside the dialog's window do not reach `AccessibilityFocusMoves`, which is installed on the activity's content view only (`MainActivity.onCreate`, §3 *Files*).
- **Without the dialog** no window changes; the save happens in KeltKey's own window, and the window normally has focus at the update (`window focused at the update`). With `check` null, `CodesRoute` composes `CodeListScreen` in place of `CheckScreen` in its next composition (its `else` branch is taken as soon as `checkPending` is null, before the `LaunchedEffect` sets `screen = LIST`). The new row is not in that list yet: `importer.save` returns before Room's invalidation tracker has re-run the query. `focusSavedRow` waits for the first state that contains the new id, logged as `list updated after <n> ms`, checks it once (M15), and if the row is displayed, the timing function waits a frame and for Compose's update, and the frame search moves in the first frame in which the row is composed (§4.1). TalkBack placed its own focus on the Codes list's title "KeltKey Beta" about 0.7 s after the save (check 238 F14); the move comes before that, and TalkBack keeps it, as after a prompt (§5.2, check 240 (d)). A row hidden by the search never gets to the timing function (`saved row hidden by filter`). A displayed row outside the visible part of the list is not composed, and Compose need not send an update for it (§4.2), so the wait ends at the next, unrelated update (a scroll, a changed row); the frame search then moves to the row if it is composed by then, or logs `focus target row (save) not found` (F25). Known limitation of M15.

The Codes list is not composed while the check screen shows, so its `onLeave` does not run during the save. `onStop` at any time between the save and the move drops the move (`dropped (cancelled)`): before the delivery it ends M15's wait, and from the delivery on the timing function's triggers, which `awaitSavedList`'s return and `moveFocusEarly`'s call register in the same main-thread step. So the save has no lost cancel. That includes `onStop` while the after-save dialog is still shown after the delivery: the dialog survives (totp-codes M42), and after the return and *OK* no move follows; TalkBack places its own focus as before this spec. The dialog itself survives app switches and rotations (totp-codes M42); a rotation cancels the activity's `lifecycleScope` with `focusSavedRow`, and `saved` has been seen by then, so no move follows after the rotation.

### 6.4 The code card in the swipe order (M9)

**Why the card was out of order.** TalkBack's linear navigation follows the `traversalBefore`/`traversalAfter` links that Compose sets on each node (`AndroidComposeViewAccessibilityDelegateCompat`, `setTraversalValues`). Compose builds that chain in `subtreeSortedByGeometryGrouping` (`semantics/SemanticsSort.kt`). A depth-first search collects every visible node that is a traversal group (`isTraversalGroup`) or passes `isScreenReaderFocusable`: not hidden, and either merging its descendants or a speaking node without semantics children (`isUnmergedLeafNode`). The collected nodes are then grouped into rows of vertically overlapping bounds and sorted start to end within each row. Before this spec neither node of the code was collected: the `Card` is a Material3 `Surface`, which sets `semantics(mergeDescendants = false) { isContainer = true }`, and `isContainer` is not read by the sort; the wrapper carried the code's description but did not merge and had semantics children. Only the copy `IconButton` was collected, and from the uncollected card TalkBack's next node was the start of the window, *Back* (check 237 F12, check 236 case 3). Compose 1.12.1 and Material3 1.4.0 were inspected for these rules.

**Now.** While the card shows a code, it holds `CodeDisplay` (§6.9), whose clickable `Row` merges its descendants (`clickable` sets `mergeDescendants`) and so passes `isScreenReaderFocusable`; the search collects it. It is the card's only collected node: the copy icon has no semantics, the countdown bar clears its own, and the wrapper below the merging node is not collected. The forward order is *Back*, *Check the code*, *Enter this code…* (and, after a failed StrongBox self-test, `prompt_strongbox_failed`), the code (`Code …`, double-tap to copy), *Remember…*, *Confirm*, *Cancel*, in left-to-right and right-to-left layouts. Without a code the card holds only *Show code* or *Show new code*, a `Button` that merges, in the same place, as before this spec.

- The focus move of §5 targets the same clickable node; TalkBack reads it as "Code …" with the copy hint, like the opened row (§5.2, M19).
- The card itself is no node TalkBack stops on, and the code element is no live region (M4).
- Without TalkBack nothing changes in the order; a tap on the code copies (M19).

The card's former `semantics(mergeDescendants = code != null)` goes: with the copy button gone, `CodeDisplay`'s clickable node is the card's one stop, and a merging card around it would add a node without changing what TalkBack reads.

### 6.5 What stays as it is

- While *Show code* or *Show new code* is shown, the button carries `CARD_BUTTON_FOCUS_TARGET` and the code element is not composed (§5); a move uses the button's tag only when the code has expired before the move (M7).
- A closed row's focus readout: its content and its semantics are unchanged (R3.5, §6.6).
- With TalkBack off: no wait, no move, no announcement; the row opens at once. The only change a sighted user sees is the check screen's code: it copies on a tap, and its copy button is gone (M19).
- Every other screen and dialog, the text fields and the input focus (M7), delete, trash and restore, the clipboard handling of a copy, and navigation.

### 6.6 The opened row reads only the code (M10, T5)

**What check 239 showed (F17).** On build `3e2a88b`, which kept the row closed until TalkBack had settled, TalkBack's focus was on the closed row after a row's prompt, by its own restore or by KeltKey's move. TalkBack read the closed row's focus readout, on a trash row for example "TestIssuer3. Imported. test3@example.com. moved to bin, will be removed in 29 days" (22:27:51.406). The row's announcement, "Code 2 7 1 9 2 9. Copy code. Button. Manage code. Button" (22:27:51.559), came only after that readout and named both buttons, because the description and the live region sat on the merging clickable `Row`: Compose moves a merging node's description into a fake child, and TalkBack's readout of a node without a description of its own reads all its children, the clickable ones too (research §5).

**Now.** The early move (M14, M17) puts TalkBack's focus on the opened row before TalkBack builds a readout of the closed row (F23), and the opened row is `CodeDisplay` (§6.9). Its non-merging wrapper carries the code's description (T5):

- **Not merging.** The description stays on the wrapper's own node, and TalkBack's readout of the clickable node reads its non-actionable children: only "Code …" (the name and code texts clear their semantics, the copy icon has none, research §1). Check 239 (8) and (10) read the opened row and the card this way (wrapper node 44029, card node 47408 reading child 47470).
- **Not a stop of its own.** Its ancestor, the clickable `Row`, merges, so Compose does not collect it for the swipe order, and TalkBack does not focus it, because it has a focusable ancestor and is not clickable. An open row is one stop with nothing after it (§6.7).
- **No live region (M4).** Opening the row announces nothing; the code is heard from the move's readout, or from the safety net (§4.3).
- **Closed:** the closed row is `CodeRow`'s own clickable `Row` with `ClosedContent`, as before; it reads the same children as before this spec (R3.5).
- **Closing** replaces `CodeDisplay` with the closed row; nothing is announced, as before.
- A destroyed row (*Key destroyed*) has no code; its semantics are unchanged.

**What is heard after a row's prompt.** The row opens right after the fingerprint (§6.1). KeltKey's move follows about 0.1 s after the success, before TalkBack places a focus of its own; it drops what TalkBack still has queued from the prompt, and TalkBack reads the opened row: "Code …" and "zum Code kopieren doppeltippen" (§5.2, §6.8). A cut-off "KeltKey Beta" is acceptable (M8). A finger on the screen right after the prompt does not stop the move (M14); TalkBack may then move its focus to what the finger touches (F16). Usage hints, if they are on in TalkBack's settings, are TalkBack's own.

**Rejected alternatives:**

- **The description on the clickable node.** Compose moves it into a fake child; the readout would still be "Code …", but the wrapper is the structure checks 239 (8) and (10) verified, at no extra cost.
- **Keeping a live region and letting the readout cut it off.** TalkBack does not interrupt a live-region announcement for a focus readout (§4.3).

### 6.7 The opened row's one action (M11)

**What check 239's re-check showed.** After the fingerprint, the opened row was read as "Code 586593, zum Code anzeigen doppeltippen, zum lange drücken doppeltippen und halten, Aktionen verfügbar, …" (build `e0a1611`). The opened row kept the closed row's click label (`code_show_a11y`), its long click and its custom actions, and TalkBack named each of them in its hints.

**Change in `CodeRow`.** `shows = open is OpenRow.Code`. On the clickable `Row`:

| | Closed row, destroyed row | Row that shows a code |
|---|---|---|
| `onClick` | `onClaim(); onTap()`, unchanged | `onClaim(); onCopy()` |
| `onClickLabel` | closed: `code_show_a11y`; destroyed: none, as before | `code_copy_a11y` |
| `onLongClick` | `onClaim(); onManage()`, unchanged | `null` |
| `onLongClickLabel` | `code_manage_a11y` | `null` |
| `customActions` | `listRowActions(item.state)`, unchanged | empty |
| After the content | the "…" `IconButton` (`code_manage`), unchanged | the copy `Icon` with `contentDescription = null` in a 48 dp `Box` (in `CodeDisplay`, §6.9) |

- **Copy is reused.** `onCopy` is the copy button's callback as it was: `CodeListScreen` passes the open row to `CodesRoute`'s `onCopy`, and `MainActivity` calls `codeClipboard.copy(…)` with the code, its expiry and period. So the feedback and the clipboard-clear timer are the copy button's. The row stays open (totp-codes M14's "row stays open").
- **The tap is claimed.** The row's click still calls `onClaim()` first (totp-codes T15), so the Codes list's observer does not close the row. A tap elsewhere closes it, as before. `OpenRowRules.onRowTap` is unchanged; for an open code row it is no longer reached from the row's click.
- **The copy icon is a symbol.** Without a description and without a click it has no semantics, so it adds nothing to the merged row and is no stop. The `Box` keeps the 48 dp of the former `IconButton`, so the code keeps its width. While a code shows, the "…" button is not composed; the row's content takes its place.
- **TalkBack.** The open row's merged node has one click action with the label `code_copy_a11y`, no long click and no custom actions, so TalkBack's hint names only copying; its wording is TalkBack's ("zum Code kopieren doppeltippen" in German). The focus readout is the wrapper's "Code …" (§6.6); what else says the code when the row opens is M4. A closed row's hint now names its long press with `code_manage_a11y` ("zum Code verwalten doppeltippen und halten").
- **Strings.** `code_copy_a11y` and `code_manage_a11y` are TalkBack action labels in the form of `code_show_a11y`. In the languages whose registry row records the click-action exception they complete TalkBack's localized "Double-tap to …" phrase; elsewhere they match `code_show_a11y`'s form of the same verb. `code_manage` stays the "…" button's label; `copy_code` is removed with the check screen's copy button (M19, §6.9).
- **Unchanged:** the swipes of `SwipeRow`, a destroyed row, the wrapper's description (§6.6), the focus move (§5, §6.1). A row that shows a code renders this column through `CodeDisplay`, which gives the check screen's code the same one action (M19, §6.9).

### 6.8 What TalkBack reads after the move (M4, M14, M17)

**What the input-focus moves left behind (F20, F22).** On builds that kept the row closed until TalkBack had settled, TalkBack restored its focus onto the still closed row and built that row's readout and hints. The row then opened, and its assertive announcement of the code was spoken in front of the queued text, which followed it (F20, build `600d642`). Clearing and requesting the input focus on the opened row did not change that (F22, build `e719d75`, check 239 (7)): TalkBack built the readout with the closed row's content, spoke the announcement and never read the opened row again. TalkBack's source explains the last part: an input-focus event on the node that already has TalkBack's focus is a no-op for TalkBack (§5, "Why no input focus").

**Why M14 and M17 differ.** Before KeltKey's move, the row is open and composed, and Compose has sent an update from the composed tree; the opened row is a node TalkBack has not seen (§4.2). The move comes before TalkBack places any focus in the window, so TalkBack builds no readout of the closed row or of (i). KeltKey's move is a real change of TalkBack's focus to the opened row. TalkBack speaks it as a new focus with `QUEUE_MODE_FLUSH_ALL`: it drops and stops what it still has from the prompt, and reads the opened row as it is at that moment (§5.2). Nothing else is queued for the code, because no live region announces it (M4). TalkBack's later screen-state step keeps the focus (F23). The card and the saved row behave the same way.

**Expected speech, case 1.** The prompt's speech cut off, then "Code 1 2 3 4 5 6" and "zum Code kopieren doppeltippen" (the move's readout and its hint), with TalkBack's list words ("In der Liste. 10 Einträge"). The code once. No text of the closed row, no "Info", no "Aktionen verfügbar".

**Expected speech, cases 2 and 3.** The prompt's speech cut off, then "Code …" (the card's readout) and "zum Code kopieren doppeltippen", exactly as in case 1 but without list words. The code once. No "Back", no "Unbenannt" (F24), no "Code kopieren. Schaltfläche".

**After a save**, the new row's closed readout (name, origin, account) and its hints; with the dialog, a cut-off "KeltKey Beta" may come first.

**When the move did not land** (§4.3), the code is heard once from KeltKey's announcement, after what TalkBack is saying at that moment; for the save nothing is announced.

**Failures.** All are recoverable and change nothing else: the row stays open with its code, and TalkBack's focus stays where it is (§5).

### 6.9 One code element for the row and the card (M19, T5, T8)

`ui/codes/CodeDisplay.kt` (new):

```kotlin
/** The digits of [code] separated by spaces, which `code_a11y` reads one by one (strongbox-self-test M16). */
fun spokenDigits(code: String): String = code.toList().joinToString(" ")

/**
 * A shown TOTP code (talkback-focus-after-prompt M19, T5, T8, §6.9): an opened row of the Codes list and the check
 * screen's card. The name in small type, the code in large type, the copy icon as a symbol only and the countdown
 * bar; one action, a tap or a TalkBack double-tap, which copies ([onCopy]) with the label `code_copy_a11y`.
 * TalkBack reads only the code, from a non-merging wrapper; no live region (M4). [focusTarget] is the test tag of
 * the early focus move (M14, T2). The caller holds the `Card` and its colours.
 */
@Composable
fun CodeDisplay(
    name: String,
    code: String,
    expiresAt: Long,
    periodMillis: Long,
    focusTarget: String,
    barColor: Color,
    onCopy: () -> Unit,
    /** Shown above the code and not read: the open ghost's warning (totp-codes §8.3); null on the check screen. */
    warning: String? = null,
    /** Before the name and the code: the row's icon (totp-codes M14); null on the check screen. */
    leading: (@Composable () -> Unit)? = null,
) {
    val spoken = stringResource(R.string.code_a11y, spokenDigits(code))
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .testTag(focusTarget)                                       // M14, T2, §5
                .clickable(onClickLabel = stringResource(R.string.code_copy_a11y), onClick = onCopy)
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Only the code, from this non-merging wrapper (T5); no live region (M4).
            Row(Modifier.weight(1f).semantics { contentDescription = spoken }, verticalAlignment = Alignment.Top) {
                if (leading != null) {
                    leading()
                    Spacer(Modifier.width(HEADER_GAP))
                }
                Column(Modifier.weight(1f).clearAndSetSemantics { }) {
                    Text(name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (warning != null) Text(warning, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        grouped(code),
                        style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Monospace),
                        maxLines = 1,
                    )
                }
            }
            // A symbol only: the whole element copies (M11, M19); the box keeps the former button's size.
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_content_copy), contentDescription = null)
            }
        }
        CountdownBar(expiresAt, periodMillis, barColor)
    }
}
```

**`CodeRow`.** `if (open is OpenRow.Code)` the `Card` inside `SwipeRow` holds

```kotlin
CodeDisplay(
    name = shownName(item, stringResource(R.string.code_unnamed)),
    code = open.code,
    expiresAt = open.expiresAt,
    periodMillis = open.periodMillis,
    focusTarget = rowFocusTarget(entity.id),
    barColor = if (open.ghost) scheme.onErrorContainer else scheme.primary,
    onCopy = { onClaim(); onCopy() },                                   // the tap is claimed (totp-codes T15)
    warning = if (open.ghost) stringResource(R.string.code_ghost_warning, entity.issuer.ifBlank { name }) else null,
    leading = { HeaderIcon(item.icon, broken = !item.hasKey, IconAction.None, CODE_TEXTS) },
)
```

with the colours of today (`errorContainer` for an open ghost). Otherwise (closed or destroyed) it holds the clickable `Row` as before: `semantics { customActions = a11yActions }`, `testTag(rowFocusTarget(entity.id))`, `combinedClickable` with `code_show_a11y` (closed) or no label (destroyed), the long click with `code_manage_a11y`, then `ClosedContent` or the destroyed content directly in the `Row` (their `RowScope` children keep `weight(1f)`), the "…" `IconButton`, and, for a closed row with a key, the `StepCountdownBar`. `OpenContent` keeps only the destroyed case; the wrapper `Row` with the description and `LiveRegionMode.Assertive`, `shows`, `spoken` and the open row's `CountdownBar` call leave `CodeRow`. `SwipeRow`, its swipes and its custom actions stay outside `CodeDisplay`, so only the row has them.

**`CheckScreen`.** The code `Card` is `Card(Modifier.fillMaxWidth())` again. While `code != null` it holds

```kotlin
CodeDisplay(
    name = name,
    code = code.code,
    expiresAt = code.expiresAt,
    periodMillis = code.periodMillis,
    focusTarget = CARD_FOCUS_TARGET,
    barColor = MaterialTheme.colorScheme.primary,
    onCopy = { onCopy(code) },
)
```

and otherwise the `Column` with *Show code* or *Show new code* and its `CARD_BUTTON_FOCUS_TARGET`, as before. The `Card`'s `semantics(mergeDescendants = …) { testTag = … }`, the wrapper `Column` with the polite live region, the cleared name and code `Column` and the copy `IconButton` with `copy_code` go, with the imports that become unused: `LiveRegionMode`, `liveRegion`, `contentDescription`, `semantics`, `semantics.testTag`, `clearAndSetSemantics`, `FontFamily`, `TextOverflow` and `app.keltkey.totp.grouped`. `IconButton` (the Back button) and `CARD_FOCUS_TARGET` (passed to `CodeDisplay`) stay. `onCopy: (ShownCode) -> Unit` and `CodesRoute`'s `onCopyCheck` keep their signatures; `MainActivity` passes the same `codeClipboard.copy(…)` call as for the row, so the feedback and the clipboard-clear timer are the row's (totp-codes M17).

**Rule.** `CodeDisplay` must stay in its own branch (`if (open is OpenRow.Code)` in `CodeRow`, `if (code != null)` in `CheckScreen`), so that its clickable node is a new node whenever a code appears. No modifier that carries the focus tag may sit on a node that exists both with and without the code (§4.2, F24).

**What the user sees and hears.** The opened row and the card look the same apart from the row's icon, the ghost warning and the card's colours: the card's code moves 4 dp to the start (the row's padding), and its copy icon is no button any more. Both copy on a tap, with the row's ripple over the whole element. With TalkBack, both read "Code …" and the copy hint, and both are one stop. The check screen keeps its hint, *Show new code*, *Confirm*, *Cancel* and the backup reminder; the row keeps its swipes, its closed state, its long press, "…" and the trash.

**Strings (`keltkey-i18n.md`).** `copy_code` was used only by the check screen's copy button. It is removed from `values/strings.xml` and from the 34 catalog folders, and its row from `i18n/TRANSLATION_KEYS.md` ("Remove a key"). The context of `code_copy_a11y` names the check screen's code as a second place and no longer refers to `copy_code`; the context of `code_a11y` says that it is also read for the check screen's code and announced once when TalkBack's focus could not be moved to the code ("Change only where or how a text is used"). Both texts keep their meaning, so no translation changes. No string is added.

**Rejected alternatives:**

- **Only removing the card's copy button.** The card would still have its own layout and semantics, and the row and the card could drift apart again (M19).
- **The whole row in one composable with a "card mode".** The row's swipes, closed content, long press and trash would need switches that the card never uses; the shared part is the shown code.

## 7. Edge cases

| Situation | Behaviour |
|---|---|
| The user touches the screen right after the prompt or the save, or a finger rests on the in-screen sensor | The move runs anyway (M14). TalkBack may then move its focus to what the finger touches (F16); KeltKey does not move it back. The save's check ignores touches too (M15, §6.3). |
| Background (Home, lock) or the Codes list left (a TalkBack back gesture, a tab) after the delivery, before the move | `cancelFocusMoves()` completes the triggers with null: `early move to <what> dropped (cancelled)`; `onStop`/`onLeave` close the open row as they always did. During the frames, the move is dropped (`early move to <what> dropped`) because the activity is no longer started, or it finds no target. No announcement: the row is closed, or KeltKey is not started (§4.3). |
| Background (Home, lock) or the Codes list left after a prompt's success, while `codeShown` (in case 2 with its self-test) still runs | *Accepted limitation (M16):* the cancel finds no wait. The move registers its triggers after it and runs after the return: in case 1 onto the opened row, which `codeShown` opened after `onStop`'s `closeOpen()`; on the check screen onto the card, or *Show new code* if the code expired, because the check screen survives the background (strongbox-self-test M13). After `onLeave`, case 1 ends with `focus target row not found` and the safety net's announcement. A save has no such gap (§6.3). |
| Another window keeps the focus after the prompt or *OK* (the notification shade, a system dialog) | The move waits without a time limit and runs once KeltKey's window has focus again (M16). |
| Split screen or a floating window: TalkBack explores KeltKey's window while it has no window focus | The move still waits for the window focus; when it comes, the move can pull TalkBack's focus back to the target. Accepted (M16). |
| Compose's update comes before the window focus | The move waits for the window focus (`accessibility update after <n> ms` is logged after `window focus back`, with the earlier time), then moves in the next frame (M17). |
| The window focus comes before Compose's update | The move waits for the update, then moves in the next frame (M17, §4.2). |
| The window has focus at Compose's update (after a prompt whose window has closed, after *OK* that came before the update, or after a save without the dialog) | `window focused at the update`; the move follows at once. |
| The after-save dialog's window does not hold the focus at Compose's update | Not expected: the dialog is shown before `saved` is set (T3), and the list needs Room's re-query first (§6.3); the order is checked by check 242 (d). The move runs at the update while the dialog is shown. Check 242 (d) records a `window focused at the update` line before *OK* as a finding. |
| The move did not land (`focus already on`, `not found`, `refused`, `unavailable`, `failed`, `dropped`) while the row or card still shows the code, KeltKey is in front and TalkBack is on | `code announced on <what>`: TalkBack says the code once (M4, §4.3). |
| Rotation before the move | The activity's `lifecycleScope` is cancelled, as during a prompt: the move is dropped, and nothing is announced. Case 1's row stays open across the rotation (totp-codes T15). After a save, a `saved` not yet seen (it lives in the activity-scoped ViewModel) is handled by the new activity's collector. |
| TalkBack turned off before the move | The move is dropped (`touchExploration` is false); Compose would refuse it anyway (§5.1). Nothing is announced. |
| The entry vanished before the move | `focus target row not found` after ten frames; the row is closed, so nothing is announced. |
| The code computation fails | Case 1: `codeShown` returns false, nothing opens, no move. Cases 2 and 3: `codeShown` returns false, no move. No trigger was registered. |
| The check screen's code expires before the move | The move is still made (M7); it lands on *Show new code*, which carries `CARD_BUTTON_FOCUS_TARGET`, and logs `focus moved to card (Show new code)` (§5, §6.2). |
| The view model shows the code, the composition not yet | The target is not found; the next frame looks again (§4.1). |
| The check screen is left or confirmed before the move | `early move to card dropped (target gone)`; nothing is announced. |
| The target already has TalkBack's focus | `focus already on <what>`; no focus event, so the safety net announces the code (§4.3). |
| TalkBack places its own focus after the move | KeltKey does nothing more; TalkBack's log shows it. It did not happen in checks 239 (9) and (10) and 240 (c), (d) (§9 question 6). |
| A keyboard or D-pad user without TalkBack | No wait, no move, no announcement. The code element is one clickable node, so the D-pad reaches it and Enter copies (M19). |
| After a save, the search text hides the new row | `list updated after <n> ms`, `saved row hidden by filter`; no move and nothing pending, so clearing the search later moves nothing (M15, §6.3). |
| A save that failed or was cancelled | `saved` is not set: no wait, no move (M15, §6.3). |
| Home, another app, Recents, screen off or leaving the Codes list at any time after the save and before the move | `early move to row (save) dropped (cancelled)` (§6.3): before the delivery `cancelFocusMoves()` ends M15's wait, after it the timing function's triggers. Also while the after-save dialog is still shown: the dialog survives (totp-codes M42), and after the return and *OK* no move follows. |
| The new row is displayed but not composed (outside the visible part of the list) | Compose need not send an update for it (§4.2). The wait ends at the next unrelated update (for example a scroll); then the row gets TalkBack's focus if it is composed by then, otherwise `focus target row (save) not found` after ten frames. Known limitation, accepted until §9 question 4's follow-up (M15). |
| The search field holds input focus during case 1 or a save | It keeps it; KeltKey moves only TalkBack's focus (M7, §6.1). |
| The check screen's code expires while TalkBack's focus is on it | `CodeDisplay` leaves the composition and the card shows *Show new code*; TalkBack handles the changed card as before this spec. |
| *Show code* after a cancelled or failed automatic prompt | Its prompt moves the focus like *Show new code* (§6.2). |
| A newer move starts before an older one has its window focus or its update | `awaitFocusMoveReady` completes the older triggers with null: `dropped (cancelled)`; the older code's row has closed or the check moved on, so nothing is announced for it. With `confirming` and the modal dialog this does not happen in practice. |
| A Compose update changes the root view or the id mapping that §5.1 relies on | `focus move to <what> unavailable` (WARN); no move, no wrong node (§5.1); the safety net announces the code. |
| A tap or double-tap on the open row or the check screen's code | It copies the code; the row stays open (M11, M19, §6.7, §6.9). A tap elsewhere closes the row. |

## 8. Testing

- **Unit (JVM):** `CodeListSectionsTest` keeps its three tests of `savedRowPlace` (a row the query keeps is `LISTED`; a row the query does not keep is `HIDDEN_BY_FILTER`; an id not in the list is `NOT_FOUND`). The new `CodeDisplayTest` checks that `spokenDigits("123456")` is `"1 2 3 4 5 6"`. 627 tests in total (626 before).
- **Not unit-tested:** `moveAccessibilityFocus` needs a live Compose view whose accessibility manager reports touch exploration (Compose refuses the action otherwise, §5.1), and the project has no Compose UI or Robolectric test setup (`keltkey-build-env.md`). `awaitFocusMoveReady`, `moveFocusEarly`, `moveInFrames`, `announceCode`, `onComposeContentChanged`, `cardTarget`, `cardCode`, `rowCode`, `focusSavedRow`, `awaitSavedList` and `stopSavedRowWait` depend on the activity's window focus, Compose's accessibility events, the Choreographer, `AddCodeViewModel` and `CodesViewModel`. `CodeDisplay` is a composable. Their decisions are the outcomes of §4 and §5, each with its own log line, so a device run shows which one happened. `rowFocusTarget` is a one-line string template.
- **Device:** check 242 verifies the timing function at all three sites, its log lines and that the code is heard (M4, M17); check 243 the shared code element, sighted and with TalkBack (M9, M19). Checks 239–241 verified the earlier builds of this spec. The DEBUG lines of §4 make each step visible in `adb logcat -s KeltKey`, and TalkBack's verbose `viewAccessibilityFocused` line shows `isInitialFocus=false` for KeltKey's move (§5.2).

## 9. Open questions for the maintainer

1. **Fallback timeout.** How long should KeltKey wait for TalkBack to settle before it moves the focus? *Answered (maintainer):* not at all. The early move does not wait for TalkBack, so there is no fallback timeout (M14, M18, §5.4).
2. **Cut-off "Info"/"Back" and the window title.** TalkBack speaks "KeltKey Beta" together with its first focus after the return (check 236 F10). When that first focus is on (i) or *Back*, the move follows it at once, so it may cut off the title, a short "Info" or "Back", or both. R3.3 required the title to stay. In case 1 the row opens right after the fingerprint, before TalkBack's focus returns, and the code is heard from the move's readout (M4). *Resolved by M8:* all of this is acceptable, and R3.3 now says the title may stay. Check 239 still records it and counts the readings of the code.
3. **What the device checks may change.** If check 237 shows that TalkBack does not follow the input focus, B fails on this phone and tasks 4–8 stop. If check 238 shows TalkBack placing its own focus some time after *Confirm* without the dialog, the no-dialog case is affected. *Answered (2026-11-07):* there is no plan in advance; if a check fails, the maintainer discusses it then. Check 237 passed (F13). Check 238 showed TalkBack's own placement about 0.7 s after *Confirm* (F14); the early move after a save without the dialog comes before it (§6.3), and check 240 (d) shows whether TalkBack keeps it.
4. **New row not visible.** If the new row is outside the visible part of the list or hidden by the search, nothing moves. Should the list scroll to it? *Out of scope (maintainer):* a new row hidden by the search filter or off screen is not TalkBack-specific and goes to a follow-up spec (e.g. clear the filter and scroll to the new row after a save); here nothing moves in that case, and the move keeps its `focus target row (save) not found` line. Check 240 (c) hit the off-screen case once on build `a5919dd` (F25); it goes to that follow-up spec. KeltKey logs `saved row hidden by filter` for a row the search hides (M15); a notice to the user ("hidden by the search filter") belongs to that follow-up spec.
5. ***Show code* after a cancelled automatic prompt.** The button sits in the code card in the place of *Show new code*, so TalkBack's focus may land on *Back* after its prompt as in F15. Should it move the focus like case 3? *Answered (maintainer, 2026-11-08, M4, M5):* yes. Without a live region its code would be heard only if TalkBack's own focus reached the card, so every check prompt moves the focus through the same timing function (§6.2).
6. **If TalkBack overwrites an early move.** If a check showed TalkBack placing its own focus after KeltKey's move, the maintainer would decide how to go on; there is no plan in advance. *Answered by the checks:* TalkBack kept every early move in check 239 (8) and (9) and check 240 (c) and (d) (F23; build `a5919dd` for (9), (c) and (d)).
7. **The bounds of the early move.** Should a move that waits for the window focus be dropped after a time? *Answered (maintainer, 2026-11-08, M15, M16):* no. The window-focus wait and the save's wait for its row have no time limit; only `cancelFocusMoves()` or a newer wait ends them. `FOCUS_TARGET_FRAMES = 10` stays: it ends the search for a target that is never composed, once its data is there (§4.1).
8. **Live region or "heard once".** Once the move comes after Compose's update (M17), a live region's announcement reaches TalkBack before the move's focus readout. TalkBack queues it as uninterruptible by new speech (`EventTypeWindowContentChangedFeedbackRule.java` l. 401–407), and the readout's `QUEUE_MODE_FLUSH_ALL` removes only interruptible items (`SpeechControllerImpl.java` l. 1369–1386, l. 2712–2721), so a live region would make every site read the code twice in full (§4.3). *Answered (maintainer, 2026-11-08, M4, M10):* no live region in `CodeDisplay`, for the row and the card; one `TYPE_ANNOUNCEMENT` from `moveFocusEarly` only when the move did not land (§4.3, T9). Accepted: a `focus moved` that TalkBack does not speak leaves the code unheard (§4.3, check 242), and *Show code* moves the focus too (question 5).
9. **A listed new row outside the visible part of the list.** Compose need not send any update for a new row that the lazy list does not compose (§4.2). With no time limit (M16, M17), the save's wait then ends at the next unrelated update, for example a scroll, and the move may pull TalkBack's focus to the new row. *Answered (maintainer, 2026-11-08, M15):* accepted as a known limitation, with no extra check whether the target is composed; the follow-up change of question 4 (scroll to the new row) removes the case.
