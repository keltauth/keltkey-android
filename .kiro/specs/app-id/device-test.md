# App ID `app.keltkey`: real-device checklist

Manual checks that the debug build installs and works under its new app ID ([design](design.md)).

**Result:** not run yet.

**Prerequisites.** `adb`; the build environment of `keltkey-build-env.md`; the old KeltKey Beta (`net.keltsch.keltkey.dev`) still installed, to see both side by side.

**General rule:** any deviation from an *Expected* line is a defect of this change; leave the check ⬜ and record it under *Findings*. Losing the old build's passkeys and codes is a settled decision (M3), not a defect.

## Checks

- [ ] **228. A new app next to the old one** — `./gradlew --no-daemon installDebug`; `adb shell pm list packages | grep keltkey`.
  *Expected:* both `net.keltsch.keltkey.dev` and `app.keltkey.dev` are listed; the launcher shows two *KeltKey Beta* icons. The new one starts on a fresh install (screen-lock gate or Welcome page).
  **Result:**

- [ ] **229. Passkey provider** — in *Settings › Passwords, passkeys & accounts*, turn the old KeltKey Beta off and the new one on; tap the new entry's settings icon; register and sign in on webauthn.io.
  *Expected:* the settings icon opens the new KeltKey's main screen (`settingsActivity`); registration and sign-in work through the new app.

- [ ] **230. Links and shares** — open an `otpauth://` link, and share a picture of a QR code to KeltKey Beta.
  *Expected:* both offer the new KeltKey Beta (and the old one while it is installed); choosing the new one adds the code in the new app.

- [ ] **231. Uninstall the old build** — `adb uninstall net.keltsch.keltkey.dev`; use the new app.
  *Expected:* the new app keeps working; only one *KeltKey Beta* is left in the launcher and in Android's passkey settings.

## Findings

None yet.
