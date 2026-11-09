# Requirements: TalkBack's focus after the fingerprint prompt

Related: [design](design.md) · [device test](device-test.md) · [research](../../../docs/research/talkback-focus-after-prompt.md) · [spec conventions](../../steering/keltkey-specs.md) · [StrongBox self-test design](../strongbox-self-test/design.md) ("strongbox-self-test M*n*", "… T*n*") and [its device test](../strongbox-self-test/device-test.md)

## Introduction

After the fingerprint prompt that shows a code, KeltKey announces the code to TalkBack users (strongbox-self-test M16). The device runs of strongbox-self-test checks 222 and 224 showed two defects:

- **Codes list:** TalkBack's focus lands on the (i) button instead of the opened row, and the announcement also reads the row's two buttons ("Copy code", "Manage code"), which are not where the focus is.
- **Check screen:** after the automatic prompt the focus lands on *Back*. After *Show new code* it landed on the code line in those runs; device check 239 (F15) showed that it can land on *Back* too.

The [research](../../../docs/research/talkback-focus-after-prompt.md) explains both from TalkBack's source: how TalkBack restores its focus when KeltKey's window returns, why that fails for a list row whose text changed, why a focus request right after the prompt is ignored, and why the list's announcement reads the buttons. This spec first confirms that explanation on the device, then chooses and implements a fix, and fixes the focus after saving a code (M5). Device check 239 also showed that the opened row's code is spoken only after TalkBack has read the whole closed row, which takes long on a trash row (F17); the opened row reads only the code (M10). Its re-check showed that the opened row's hints still named the closed row's actions; while a row shows a code, its one action is copying (M11). The re-check after that showed the closed row's readout and hints after the opened row's code (F20), and a re-read through input focus did not change it (check 239 (7), F22). So KeltKey now shows the code right after the fingerprint and sets TalkBack's own focus onto the target directly, as soon as its window has focus again, without waiting for TalkBack (M14). At all three places the move comes at the same point: once Compose has sent its next accessibility update after the frame that composed the change, and KeltKey's window has focus again, whichever comes last (M17, F24). The code is heard at least once, from TalkBack's readout of the row or card, and KeltKey announces it only if the move does not land (M4). The opened row and the check screen's card show the code through one element whose tap copies; the card has no copy button (M19).

The maintainer's decisions are recorded in the [design's decision log](design.md#0-decision-log-authority), which is the authority.

## Glossary

- **Case 1:** a row of the Codes list opened by its prompt.
- **Case 2:** the check screen's code after its automatic prompt.
- **Case 3:** the check screen's code after *Show new code* or *Show code*.
- **Restore:** TalkBack putting its focus back on the node it focused last in KeltKey's window, when the window becomes active again.
- **Settled:** the moment TalkBack has placed its own focus after the prompt; KeltKey does not wait for it (M14).
- **Early move:** KeltKey's move of TalkBack's focus once Compose has sent its next accessibility update after the change and KeltKey's window has focus again after the prompt or the after-save dialog, whichever comes last; after a save, once the new row is in the displayed list (design M14, M15, M17). It has no time limit (M16).
- **TalkBack's focus:** the accessibility focus, the one element TalkBack reads and acts on. It is separate from the input focus, which keyboards and text fields use.
- **Announcement:** what TalkBack speaks for an announcement event, also while TalkBack's focus is elsewhere. KeltKey announces the code only when its move did not land (design M4).
- **Focus readout:** what TalkBack speaks for the node its focus lands on.

## Requirements

### Requirement 1: Confirm the explanation first

**User Story:** As the maintainer, I want the research's explanation confirmed on my phone before KeltKey's code changes, so the fix rests on what TalkBack actually does.

1. BEFORE any code change of this spec, THE maintainer SHALL run device check 236 (TalkBack's verbose log for cases 1–3, no code change) and record its result.
2. THE design SHALL choose the approach only after check 236, and SHALL record any part of the explanation that check 236 contradicts. *[done: design M3, check 236 Findings]*

### Requirement 2: Where the focus lands

**User Story:** As a TalkBack user, I want TalkBack's focus on the code I just unlocked, so that what I hear and where I am agree and copying is one double-tap away.

1. AFTER a row's prompt succeeds (case 1), TalkBack's focus SHALL end on the opened row.
2. AFTER the check screen's prompt succeeds (cases 2 and 3), TalkBack's focus SHALL end on the code card, also when TalkBack itself first puts its focus on *Back* (check 239 F15). KeltKey SHALL move it only after the frame that composes the shown code and Compose's next accessibility update after that frame, so TalkBack's readout of the card is the code, not "Unbenannt" (M17, F24, design §4.2).
3. WHEN the user touches the screen after an early move, TalkBack's focus SHALL go where the finger is, and KeltKey SHALL NOT move it back (F16). The early moves and the save's check do not look at touch exploration (M14, M15, M18).
4. THE fix SHALL change nothing for users without TalkBack.
5. ON the check screen, the shown code SHALL be one stop in TalkBack's linear swipe order, between *Enter this code…* and the backup reminder, and a double-tap on it SHALL copy the code (design M9, M19).

### Requirement 3: What is heard

**User Story:** As a TalkBack user, I want to hear the code, and what I hear to be true where my focus is.

1. THE outcomes SHALL be preferred in this order (M1): (a) focus on the row or card, with a readout or announcement that may name its buttons; (b) focus elsewhere, and the announcement says only the code; (c) focus elsewhere, and the announcement names buttons that are not where the focus is. Outcome (c) SHALL NOT remain.
2. THE code SHALL be heard at least once after the prompt, digit by digit (`code_a11y`): from TalkBack's focus readout of the row or card, or, if the move does not land, from KeltKey's announcement (M4). Hearing it twice is acceptable. No live region SHALL announce it when it appears. The row and the card SHALL behave identically.
3. THE window title TalkBack speaks on returning to KeltKey ("KeltKey Beta", "KeltKey" in release builds) is standard TalkBack behaviour and MAY stay; KeltKey does not suppress it, and the focus move (M8) may cut it off.
4. AFTER a row's prompt succeeds (case 1), the opened row SHALL be heard reading only the code (M10): the readout names neither the row's buttons nor its closed content, and the code does not wait until TalkBack has finished reading something else. The start of what TalkBack is reading at that moment MAY be heard before the move cuts it off (M10, M14). Closed content or the closed row's hints heard after the code fail this requirement (F20).
8. AFTER a row's prompt succeeds (case 1), the row SHALL open with its code right after the fingerprint, and KeltKey SHALL set TalkBack's own (accessibility) focus onto the opened row as soon as Compose has sent its next accessibility update after the frame that opened the row and KeltKey's window has regained focus, whichever comes last, without waiting for TalkBack to settle (M14, M17). TalkBack then reads the opened row afresh: only the code and the copy hint ("zum Code kopieren doppeltippen"), with no text of the closed row or of another element; words TalkBack adds for entering the list MAY be heard, and the prompt's speech MAY be cut off. If the move does not land, KeltKey announces the code (R3.2). The check screen (R2.2) and the save (R4.1) get the same early move onto their targets, through the same timing (M17). KeltKey does not move the input focus for this.
5. A closed row SHALL keep its full focus readout (name, origin, account and, in the trash, its trash words) when the user navigates to it (M10).
6. WHILE a row of the Codes list shows a code, it SHALL have exactly one action (M11): a tap or a TalkBack double-tap copies the code, as the copy button did, and the row stays open. It SHALL have no long-press action, no custom actions and no "…" button, and its copy icon SHALL be a symbol only, neither a control nor a TalkBack stop. TalkBack SHALL read only the code and its copy hint; the hint's wording is TalkBack's. A tap outside the row SHALL close it, as before.
7. A closed row SHALL keep its tap (show the code), its long press and "…" (manage) and its custom actions (M11); TalkBack's long-press hint SHALL name managing the code.

### Requirement 4: After saving a code

**User Story:** As a TalkBack user, I want TalkBack's focus on the code I just saved.

1. AFTER a code is saved from the check screen, TalkBack's focus SHALL end on the new row of the Codes list. KeltKey moves it once Compose has sent its next accessibility update after the frame that composed the new list, and KeltKey's window has focus (with the after-save dialog: regained it after *OK*), whichever comes last (M14, M17). In both, the new row must be in the displayed list (R4.3). TalkBack's own focus placement SHALL NOT override the move.
2. NO other screen, dialog or transition of KeltKey SHALL change its focus behaviour (M5).
3. AFTER a save was written, with or without the after-save dialog, KeltKey SHALL wait until the full (unfiltered) Codes list contains the new entry, and then check once whether the new row is in the displayed list (M15). A save that failed or was cancelled SHALL cause no wait and no move. If the row is displayed, KeltKey moves as R4.1 says. If it is not, KeltKey SHALL NOT move and SHALL leave no pending move; it logs `TalkBack: saved row hidden by filter`. The wait and the check SHALL have no timeout and no handling of user interaction; only leaving the Codes list and KeltKey going to the background (`cancelFocusMoves()`) cancel a move that has not run, at any time between the save and the move (design M16).

### Requirement 5: One code element for the row and the card

**User Story:** As a user, I want the code on the check screen to work like the code in an opened row, so I learn one way to copy it.

1. THE opened row of the Codes list and the check screen's card SHALL show the code through one shared element: the name in small type, the code in large type, the copy icon as a symbol only, and the countdown bar (M19). Row and card SHALL behave identically from the user's perspective.
2. A tap, or a TalkBack double-tap, on the check screen's code SHALL copy it, with the same feedback and clipboard-clear timer as the opened row (M11, M19). The check screen SHALL have no *Copy code* button; its copy icon SHALL be neither a control nor a TalkBack stop.
3. WITH TalkBack, the check screen's code SHALL read only the code, then TalkBack's hint for copying (`code_copy_a11y`), as the opened row does (M10, M11).
4. ONLY the row SHALL keep its swipes, its closed state, its long press, "…" and the trash; ONLY the check screen SHALL keep *Show code* / *Show new code*, *Confirm*, *Cancel* and its texts.
5. NO string SHALL be added for this; `copy_code` is removed (`keltkey-i18n.md`).

## Open points

- **Where the focus lands today after *Confirm* without the after-save dialog** (R4.1): *Resolved by check 238 (F14):* TalkBack places its own focus on "KeltKey Beta" about 0.7 s after the save; the early move comes before it, and TalkBack is expected to keep KeltKey's focus, as after a prompt (design §6.3, check 240 (d)).
- **Whether a short cut-off "Info" or "Back" is acceptable**, if TalkBack lands there before KeltKey moves the focus, and how TalkBack's window title ("KeltKey Beta") interacts with the move (check 236 F10). *Resolved by design M8:* both may be cut off.
- **A new row hidden by the search filter or off screen after a save** (R4.1): *Resolved (maintainer, design §9 question 4):* out of scope; it is not TalkBack-specific and goes to a follow-up spec (e.g. clear the filter and scroll to the new row after a save), together with a notice that the new row is hidden by the search filter. Here nothing moves in that case, and nothing is left pending (R4.3).
