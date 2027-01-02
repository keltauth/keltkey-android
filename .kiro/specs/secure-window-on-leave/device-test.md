# No secret in a frame after leaving: checks

Checks of [design](design.md) §5. 511 and 512 run in the emulator suite (G5e, API 34 and 37); 513 on the maintainer's phone.

**Result:** 511 and 512 passed on both emulators on 2027-01-02, 513 on the phone on 2027-01-01.

**Prerequisites.** Emulator: the insecure build I, as the suite sets it up. Phone: Android 17, a screen lock, the dev build with logging D of this branch; `adb logcat -v time -s KeltKey`. Test secret `JBSWY3DPEHPK3PXP`. Screenshots under `FLAG_SECURE` are black, so the checks read the window flag (`dumpsys window`), raw `screencap` frames taken in one shell command with the key or tap, and the log.

**General rule:** a deviation from *Expected* is a defect; leave the check ⬜ and note it under the result.

**Reproduction (before the fix).** Run 511 (a)–(c) once on a build of `main` 0068d7b and record under 511 which cases show the gap: the flag off in `dumpsys window` while a raw frame still shows the old screen (that build has no `Secure:` log). Check 500 is the phone reproduction for the text screen.

## Checks

- [x] **511. Leaving a secret screen (emulator)** — for each case, take raw frames right after the action, then a settled frame 2 s later.
  - (a) Text screen, secret shown (*Show*), Back.
  - (b) Open row, tap elsewhere on the list.
  - (c) Check screen with its code shown, Back.

  *Expected:* every frame is black or equals the settled frame (the middle of the screen, status bar excluded); `dumpsys window` lists `SECURE` until the log has `Secure: off after a committed frame`; the settled frame shows the screen left to, and the flag is off. The check passes on the `dumpsys window` and log order; the frames are extra evidence. **Result:** **Result:** passed on 2027-01-02 on both emulators.

- [x] **512. Opening a secret screen (emulator)**
  - (a) Tap a closed row: while the prompt is open, the flag is on. Cancel: the flag is off again, `Secure: off after a committed frame`.
  - (b) Tap it again, touch the fingerprint: every frame after the touch is black until the row closes.
  - (c) "+" › *Use text instead*: every frame after the tap is black or shows the camera screen; the text screen then has the flag.

  **Result:** passed on 2027-01-02 on both emulators.

- [x] **513. Screen recording (phone)** — start Android's screen recording, then run 511 (a)–(c) and 512 (b), (c); with *Show*, type the test secret before Back. Look at the recording frame by frame around each step.
  *Expected:* no frame shows the text screen, the secret or a code; KeltKey's window is black while a secret screen is open, the screens before and after are visible. **Result:** passed on 2027-01-01 on the Android 17 phone (db91e18): stepped through frame by frame, no frame showed the text screen, a secret or a code.
