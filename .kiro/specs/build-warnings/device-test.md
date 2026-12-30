# The warnings in the build: phone checklist

Checks on a phone for the secret field, the text screen's secure window and the shrunk builds ([design](design.md)
§2, §2a, §5, §8). The emulator group
G5 covers the rest of the secret field.

**Result:** not run yet.

**Prerequisites.** A phone with Android 17 (API 37) and a screen lock; `adb`. For 137, 154, 494, 495 and 500: the dev build with
logging D of this branch, signed as `TECHNICAL.md` describes. For 294–297 and 497 also: the dev build without logging N and the
release build R of this branch, R signed with a throwaway key, both signed as `TECHNICAL.md` describes. Open the text screen with "+" and *Use text instead*. Test secret:
`JBSWY3DPEHPK3PXP`.

**General rule:** a deviation from an *Expected* line is a defect of this change; leave the check ⬜ and record it
under *Findings*. Not a defect, because decided: copy and cut are offered in neither state (M3); with Android's
*Show passwords* on, the last typed character may show briefly (M5); while shown, TalkBack may announce a password
field and not read the characters (M6). Screenshots of the text screen are blocked (M17), so its checks are watched,
not photographed.

## Checks

- [ ] **137. Typing an entry** (again, as in totp-codes) — the procedure of totp-codes check 137.
  *Expected:* as there: the secret masked and monospace; *Show* shows it as typed, *Hide* masks it; masked again
  after a rotation; every error under its field on *Continue* and gone after an edit; the entry saved as *Typed*.
  **Result:**

- [ ] **154. A code from the gallery** (again, the text-screen part) — on the text screen type an issuer and the
  test secret, tap *Use a picture instead* and cancel the picker.
  *Expected:* the form is unchanged, the secret included. **Result:**

- [ ] **494. The last typed character** (API 37) — first the positive control: in Android's Settings turn *Show
  passwords* **on**. On the text screen type `J`, then `B`, watching the field (a screenshot is blocked; to keep
  evidence, film the screen with a second camera). Then clear the field, turn *Show passwords* off and repeat.
  *Expected:* with the setting on, the last letter shows briefly (M5) and is seen at least once; if it is never
  seen, the check is ◩ (inconclusive), not passed. With the setting off, the field shows only dots at every moment
  (M4). Record what was seen. **Result:**

- [ ] **495. TalkBack and the secret field** — TalkBack on. Type the test secret, then swipe to the secret field;
  double-tap *Show*, swipe back to the field; double-tap *Hide*.
  *Expected:* masked, TalkBack announces the label "Secret key" and an edit box for a password and reads no
  characters. Shown, it reads the same and no characters, unless TalkBack's own setting to speak passwords is on.
  *Show* and *Hide* read as their labels. **Result:**

- [ ] **500. The text screen's secure window** — on the Codes list with no code shown, take a screenshot
  (Power + Volume down): it is saved and shows the list. Open the text screen, type the test secret and take a
  screenshot, masked and then after *Show*. Open Recents (swipe up and hold) and look at KeltKey's thumbnail; return
  to KeltKey. Start Android's screen recorder (Quick Settings › *Screen record*), record a few seconds of the text
  screen with the secret shown, stop and open the recording. Then go back to the Codes list and take a screenshot.
  *Expected:* on the text screen, masked and shown, Android refuses the screenshot or saves a black one; KeltKey's
  Recents thumbnail is blank; the recording shows KeltKey's window black (the keyboard, a separate window, may show).
  Back on the Codes list, the screenshot is saved and shows the list. **Result:**

- [ ] **294–297. The builds without logging and the release build** (again) — the procedures of
  release-without-logging's [device test](../release-without-logging/device-test.md) checks 294–297, with N and R of
  this branch (293 runs on the emulator, G1 step 2).
  *Expected:* as there. **Result:**

- [ ] **497. The shrunk builds work** — install N, then R (after uninstalling N). In each: the walkthrough of check
  296; then *Info*: the license list and one license text; the privacy policy's *Show German version*; the logo on
  the Info page and in the passkey list; a link to a site whose favicon is downloaded.
  *Expected:* no crash, and the same texts and images as in D. **Result:**

## Findings

None yet.
