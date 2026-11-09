# Requirements: the saved code in view

Related: [design](design.md) · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [TalkBack focus design](../talkback-focus-after-prompt/design.md) ("talkback-focus-after-prompt M*n*", "… §*n*") · [TOTP codes design](../totp-codes/design.md) ("totp-codes M*n*")

## Introduction

After *Confirm* on the check screen saves a code, KeltKey returns to the Codes list. The new row is not always visible there:

- **Off screen:** the row sorts outside the visible part of the list. With TalkBack, the focus move then ends with `focus target row (save) not found` (talkback-focus-after-prompt check 240 (c), F25), and the user hears nothing about the new code.
- **Hidden by the search:** the search text from before the add does not match the new code. KeltKey logs `TalkBack: saved row hidden by filter` and does nothing else (talkback-focus-after-prompt M15).

Neither case is specific to TalkBack: a sighted user does not see the code they just saved either. talkback-focus-after-prompt §9 question 4 moved both to this spec.

The maintainer's decisions are recorded in the [design's decision log](design.md#0-decision-log-authority), which is the authority.

## Glossary

- **Save:** *Confirm* on the check screen writes the new code (`AddCodeViewModel.saved` is set). A cancelled or failed save is not a save.
- **New row:** the Codes list row of the code the save wrote.
- **Fully visible:** the new row lies entirely inside the list's viewport.
- **In view:** the search no longer hides the new row, the list holds it, and the row is fully visible, either already or after the scroll.
- **The move:** KeltKey's move of TalkBack's focus to the new row (talkback-focus-after-prompt M14).

## Requirements

### Requirement 1: The new row is shown after a save

**User Story:** As a user, I want to see the code I just saved, so I know it is there and can use it.

1. AFTER a save, KeltKey SHALL bring the new row in view, with TalkBack on or off (M1).
2. IF the Codes search text hides the new row, KeltKey SHALL clear the search text (M2). It SHALL show no notice, snackbar or other message about it.
3. IF the new row is not fully visible, KeltKey SHALL scroll the list so the new row is at the top of the list's viewport, or as near to it as the end of the list allows (M3). IF the new row is fully visible already, KeltKey SHALL NOT scroll.
4. THE scroll SHALL jump to its position without an animation (M3).
5. KeltKey SHALL NOT change the input focus or the keyboard for this (M6).
6. With the after-save dialog, the list SHALL be in view when the dialog closes; KeltKey does not wait for *OK* to clear the search or to scroll (M4).
7. A cancelled or failed save SHALL clear nothing and scroll nothing.

### Requirement 2: TalkBack after a save

**User Story:** As a TalkBack user, I want TalkBack's focus on the code I just saved, also when it was off screen or hidden by the search.

1. WHILE TalkBack is on, THE move SHALL run only once the new row is in view (M4); the rest of talkback-focus-after-prompt R4.1 stays as it is.
2. AFTER a save whose new row was off screen or hidden by the search, TalkBack's focus SHALL end on the new row, with no `focus target row (save) not found` line.
3. KeltKey SHALL NOT announce that the search was cleared; TalkBack's reading of the new row is enough (M5).

### Requirement 3: No pending work

1. IF KeltKey goes to the background or the Codes list is left before the new row is in view, KeltKey SHALL drop the scroll and the move (M7). Nothing SHALL scroll or move later.
2. A newer save SHALL replace a pending one.
3. The wait for the new row SHALL have no timeout (M7).

### Requirement 4: Verification

1. `./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug` SHALL pass, with no new lint warning.
2. THE maintainer SHALL run device check 244 and record its result.
