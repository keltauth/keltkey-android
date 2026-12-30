# The warnings in the build: phone checklist

Checks on a phone for the secret field ([design](design.md) §2, §8). The emulator group G5 covers the rest of the
secret field; the shrunk builds are checked in 497 (design §8).

**Result:** not run yet.

**Prerequisites.** A phone with Android 17 (API 37) and a screen lock; the dev build with logging D of this branch,
signed as `TECHNICAL.md` describes; `adb`. Open the text screen with "+" and *Use text instead*. Test secret:
`JBSWY3DPEHPK3PXP`.

**General rule:** a deviation from an *Expected* line is a defect of this change; leave the check ⬜ and record it
under *Findings*. Not a defect, because decided: copy and cut are offered in neither state (M3); with Android's
*Show passwords* on, the last typed character may show briefly (M5); while shown, TalkBack may announce a password
field and not read the characters (M6).

## Checks

- [ ] **137. Typing an entry** (again, as in totp-codes) — the procedure of totp-codes check 137.
  *Expected:* as there: the secret masked and monospace; *Show* shows it as typed, *Hide* masks it; masked again
  after a rotation; every error under its field on *Continue* and gone after an edit; the entry saved as *Typed*.
  **Result:**

- [ ] **154. A code from the gallery** (again, the text-screen part) — on the text screen type an issuer and the
  test secret, tap *Use a picture instead* and cancel the picker.
  *Expected:* the form is unchanged, the secret included. **Result:**

- [ ] **494. The last typed character** (API 37) — Android's Settings: turn *Show passwords* off. On the text screen
  type `J`, then `B`, watching the field; take a screenshot right after each. Turn *Show passwords* on and repeat.
  *Expected:* with the setting off, the field shows only dots at every moment, and neither screenshot shows a letter.
  With it on, the last letter may show briefly (M5). Record what was seen. **Result:**

- [ ] **495. TalkBack and the secret field** — TalkBack on. Type the test secret, then swipe to the secret field;
  double-tap *Show*, swipe back to the field; double-tap *Hide*.
  *Expected:* masked, TalkBack announces the label "Secret key" and an edit box for a password and reads no
  characters. Shown, it reads the same and no characters, unless TalkBack's own setting to speak passwords is on.
  *Show* and *Hide* read as their labels. **Result:**

## Findings

None yet.
