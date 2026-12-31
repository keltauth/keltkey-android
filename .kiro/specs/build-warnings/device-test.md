# The warnings in the build: phone checklist

Checks on a phone for the secret field, the text screen's secure window and the shrunk builds ([design](design.md)
§2, §2a, §5, §8). The emulator group
G5 covers the rest of the secret field.

**Result:** 494, 495, 497 and 500 pass (run 2026-12-30 on the maintainer's Android 17 phone, with builds of this branch); 137, 154 and 294–297 not run yet.

**Prerequisites.** A phone with Android 17 (API 37) and a screen lock; `adb`. For 137, 154, 494, 495 and 500: the dev build with
logging D of this branch, signed as `TECHNICAL.md` describes. For 294–297 and 497 also: the dev build without logging N and the
release build R of this branch, R signed with a throwaway key, both signed as `TECHNICAL.md` describes. Open the text screen with "+" and *Use text instead*. Test secret:
`JBSWY3DPEHPK3PXP`.

**General rule:** a deviation from an *Expected* line is a defect of this change; leave the check ⬜ and record it
under *Findings*. Not a defect, because decided: while shown, the field offers copy and cut and TalkBack reads its
characters, as on `main` (M3 and M6 permit otherwise); with Android's *Show passwords* on, the field shows no typed
letter either (M5 permits a brief one). Screenshots of the text screen are blocked (M17), so its checks are watched,
not photographed.

## Checks

- [ ] **137. Typing an entry** (again, as in totp-codes) — the procedure of totp-codes check 137.
  *Expected:* as there: the secret masked and monospace; *Show* shows it as typed, *Hide* masks it; masked again
  after a rotation; every error under its field on *Continue* and gone after an edit; the entry saved as *Typed*.
  **Result:**

- [ ] **154. A code from the gallery** (again, the text-screen part) — on the text screen type an issuer and the
  test secret, tap *Use a picture instead* and cancel the picker.
  *Expected:* the form is unchanged, the secret included. **Result:**

- [x] **494. No typed character is revealed** (API 37) — in Android's Settings turn *Show passwords* **off**. On
  the text screen, masked, type `J`, then `B`, watching the field (a screenshot is blocked; to keep evidence, film
  the screen with a second camera). Then clear the field, turn *Show passwords* on and repeat.
  *Expected:* in both settings the field shows only one dot per typed character at every moment (M4, M19). Record
  what was seen. **Result:** passed on 2026-12-30: with *Show passwords* on and off the masked field showed only dots; no typed character was revealed, not even briefly (M4 holds; M5's brief reveal did not happen).

- [x] **495. TalkBack and the secret field** — TalkBack on. Type the test secret, then swipe to the secret field;
  double-tap *Show*, swipe back to the field; double-tap *Hide*.
  *Expected:* masked, TalkBack announces the label "Secret key" and an edit box for a password and reads no
  characters (M19). Shown, it reads the field and its characters, as on `main`.
  *Show* and *Hide* read as their labels. **Result:** passed on 2026-12-30: masked, TalkBack read only the number of characters and announced an edit box for a password with the label "Secret key"; shown, it read the characters; *Show* and *Hide* read as on the build before this change (*Hide* announces the replaced text, as before).

- [x] **500. The text screen's secure window** — on the Codes list with no code shown, take a screenshot
  (Power + Volume down): it is saved and shows the list. Open the text screen, type the test secret and take a
  screenshot, masked and then after *Show*. Open Recents (swipe up and hold) and look at KeltKey's thumbnail; return
  to KeltKey. Start Android's screen recorder (Quick Settings › *Screen record*), record a few seconds of the text
  screen with the secret shown, stop and open the recording. Then go back to the Codes list and take a screenshot.
  *Expected:* on the text screen, masked and shown, Android refuses the screenshot or saves a black one; KeltKey's
  Recents thumbnail is blank; the recording shows KeltKey's window black (the keyboard, a separate window, may show).
  Back on the Codes list, the screenshot is saved and shows the list. **Result:** passed on 2026-12-30: the screenshot on the Codes list was saved and shows the list; on the text screen, masked and shown, the screenshot is black; KeltKey's Recents thumbnail is blank (plain white); the screen recording shows KeltKey's window black while the text screen is open; back on the Codes list the screenshot was saved and shows the list. One remark, under *Findings*.

- [ ] **294–297. The builds without logging and the release build** (again) — the procedures of
  release-without-logging's [device test](../release-without-logging/device-test.md) checks 294–297, with N and R of
  this branch (293 runs on the emulator, G1 step 2).
  *Expected:* as there. **Result:**

- [x] **497. The shrunk builds work** — install N, then R (after uninstalling N). In each: the walkthrough of check
  296; then *Info*: the license list and one license text; the privacy policy's *Show German version*; the logo on
  the Info page and in the passkey list; a link to a site whose favicon is downloaded.
  *Expected:* no crash, and the same texts and images as in D. **Result:** passed on 2026-12-30: in N and in R the walkthrough, the license list and a license text, the German privacy policy, the logos and a downloaded favicon showed as in D, without a crash; R, signed with a throwaway key, shows the policy stub, as signed-build-policy M3 and M4 expect.

## Findings

- **500, leaving the text screen** (an observation for a later change, not a defect of this change): When the text screen is left with Back, FLAG_SECURE is cleared while the text screen is still drawn, so one frame of the recording shows the text screen; the secret was masked at that moment, and whether a shown secret would appear in that frame was not tried.
