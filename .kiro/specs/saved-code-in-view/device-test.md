# The saved code in view: real-device checklist

Manual check of the behaviour after a save ([design](design.md)).

**Result:** check 244 run on 2026-11-09 on build `bb0751f`: passed.

**Prerequisites.** `adb`; the debug build `app.keltkey.dev` of this branch; at least 15 codes, so that the list scrolls. Logs: `adb logcat -v time -s KeltKey`, whose `Codes:` and `TalkBack:` lines show each step. For a code to add, use a QR code whose issuer sorts after all existing codes (for example "zzz"), and one whose issuer sorts before them (for example "aaa"). A code from a picture shows the after-save dialog; a code from the camera does not.

## Checks

- [x] **244. The new row in view after a save (task 1)** — TalkBack off unless stated.
  - (a) List scrolled to the top, add "zzz" with the camera, *Confirm*: the list jumps without an animation and shows the new row at the end of the list. Log: `Codes: list updated after <n> ms`, `Codes: jump to saved row`.
  - (b) List scrolled to the end, add "aaa": the new row is at the top of the list. Log as (a).
  - (c) Type a search text that matches existing codes but not the new one, add "zzz": after *Confirm* the search field is empty, no keyboard is open, no message is shown, and the new row is in view. Log: `Codes: saved row hidden by filter, search cleared`, then `Codes: jump to saved row` or `Codes: saved row in view`.
  - (d) A code whose row lands in the visible part of the list (for example with only a few codes): no jump. Log: `Codes: saved row in view`.
  - (e) A code from a picture (after-save dialog), as (a): after *OK* the new row is in view.
  - (f) TalkBack on, (a), (c), (d) and (e) again: TalkBack's focus lands on the new row and TalkBack reads it, with nothing said about the search. Log: after the `Codes:` lines, `TalkBack: accessibility update after <n> ms` (in (e) then `window focus back after <n> ms`), `TalkBack: focus moved to row (save)`; no `focus target row (save) not found`, no `dropped`.
  - (g) Press Home right after *Confirm* on a list of many codes (fast, may need a few tries; TalkBack on or off): after the return nothing jumps and TalkBack's focus does not move. Log: `Codes: saved row dropped (cancelled)`, `TalkBack: early move to row (save) dropped (cancelled)`, or nothing after `list updated`.
  **Result:** 2026-11-09, build `bb0751f` (maintainer's report), **passed**, (a)–(g). The surviving log covers runs with TalkBack off and no after-save dialog: `saved row in view` at 17:28:38 and 17:33:07, `jump to saved row` at 17:30:28, 17:31:30 and 17:33:56 (14–23 ms after `list updated`), and at 17:32:43 `saved row hidden by filter, search cleared` followed by `jump to saved row` 66 ms later. No `dropped` or `not shown` line. The logs of (e)–(g) were not kept.
