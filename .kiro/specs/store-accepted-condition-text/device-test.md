# Stored acceptance: real-device checklist

Manual checks for storing the accepted condition text ([design](design.md)). They are README maintainer checks **120–127**, with the same numbers and titles. Run them on a Pixel 7 (Android 14 or later) with the debug build `net.keltsch.keltkey.dev` (app name "KeltKey Dev").

**Result:** all pass, run on 2026-10-19 on a Pixel 7; 121 re-run after the layout change (date line above the statement).

**Why a device is needed.** The unit tests pin the rules and the en_US reference hash computed from the resource files. Only a device shows that SharedPreferences holds the three values, that the runtime resolution under `Locale.US` ignores the app language, that the Info page renders the stored values and that the repeated Welcome page is identical to the first one.

**Prerequisites.** `adb`; the build environment of `keltkey-build-env.md` for `./gradlew --no-daemon installDebug` (which replaces the app and keeps its data). The stored record is read with
`adb shell run-as net.keltsch.keltkey.dev cat shared_prefs/app_settings.xml`
("the record" below: the values of `welcome_accepted_at`, `welcome_accepted_text` and `welcome_accepted_reference_hash`). The app language is set with `adb shell cmd locale set-app-locales net.keltsch.keltkey.dev --locales <tag>` and reset with `--locales ""`. From check 121 on, *KeltKey Dev* is turned on under *Settings › Passwords, passkeys & accounts › Additional services* (`installDebug` over an existing install keeps it on).

**Editing the en_US text (checks 123–125).** Change `welcome_confirm` in `app/src/main/res/values/strings.xml`, for example "safe place." → "safe place!", and install with `installDebug` only: the pin test fails while the text is edited, by design. Never commit the edit; restore it with `git checkout app/src/main/res/values/strings.xml`.

**General rule:** any deviation from an *Expected* line is a defect of this change; leave the check ⬜ and record it under *Findings*.

## Checks

- [x] **120. Fresh install shows the gate; acceptance stores three values** — uninstall, `./gradlew --no-daemon installDebug` (do not open the app), `adb shell cmd locale set-app-locales net.keltsch.keltkey.dev --locales de-DE`, open KeltKey; then tick the box and tap *Weiter*.
  *Expected:* the Welcome page with an unticked box and a disabled button; before accepting, the record does not exist. After accepting, the record holds a `long` `welcome_accepted_at`, `welcome_accepted_text` equal to the German checkbox text shown, and `<string name="welcome_accepted_reference_hash">32abd2443e1880ea</string>`; `adb logcat -s KeltKey` shows `MainActivity: welcome accepted (reference 32abd2443e1880ea)` — the pinned debug value, although the app language is German.
  **Result:** passed on 2026-10-19.

- [x] **121. Info page shows the accepted text and date** — after 120, open the Info page and expand *Warnung: …* (the red Warning section). Then turn on *KeltKey Dev* under *Settings › Passwords, passkeys & accounts › Additional services*; on webauthn.io in Chrome on the phone, start *Register* and look under "Save another way", then cancel.
  *Expected:* below the four paragraphs, first the italic line "Bestätigt am" with today's date and a trailing colon (for example "Bestätigt am 19.10.2026:"), starting at the section's left edge, not indented; below it the checkmark and exactly the German statement that was ticked. On webauthn.io, *KeltKey Dev* is listed under "Save another way".
  **Result:** passed on 2026-10-19.

- [x] **122. A locale change leaves the shown text unchanged** — after 121, set `--locales en-US`, then `--locales fr-FR`; reopen KeltKey and the Info page's Warning section each time.
  *Expected:* no Welcome page; the paragraphs and the date line follow the new language, the checkmarked statement stays the German text of check 120, word for word.
  **Result:** passed on 2026-10-19.

- [x] **123. A changed en_US text shows the gate exactly as the first time and keeps the record** — set `--locales de-DE`, note the record; edit the en_US text (see above), `installDebug`, open KeltKey; then on a website try to create a passkey (for example on webauthn.io in Chrome on the phone).
  *Expected:* the Welcome page exactly as in check 120 — the same German texts, unticked box, disabled *Weiter*, no hint that anything changed; the record is byte-for-byte the noted one; KeltKey is not listed under "Save another way" and logcat shows `Service: welcome not accepted; no create entry`.
  **Result:** passed on 2026-10-19.

- [x] **124. The old record still validates until a new acceptance** — after 123, without accepting, restore the en_US text and `installDebug`.
  *Expected:* KeltKey starts past the Welcome page; the Info page shows the statement and date of check 120 unchanged.
  **Result:** passed on 2026-10-19.

- [x] **125. Re-accepting overwrites the record** — edit the en_US text again, `installDebug`, set `--locales en-US`, tick the box and tap *Continue*; open the Info page's Warning section. Afterwards restore the text, `installDebug`, and accept once more.
  *Expected:* before *Continue* the record is the one of check 120; after it, all three values are new: the current time, the edited English statement, and a `welcome_accepted_reference_hash` string other than `32abd2443e1880ea`, with the same value in the logcat line. The Info page shows the edited English statement and today's date. After restoring the text the Welcome page is shown again (the record now matches the edited text), and accepting stores `32abd2443e1880ea` again.
  **Result:** passed on 2026-10-19.

- [x] **126. A translation-only change does not show the gate** — accepted with the unedited en_US text, note the record; edit only `welcome_confirm` in `app/src/main/res/values-de-rDE/strings.xml` (for example one word), `installDebug`, set `--locales de-DE`, open KeltKey and the Info page's Warning section. Restore the file afterwards.
  *Expected:* no Welcome page; the record is byte-for-byte the noted one, and the Info page shows its stored (English) statement.
  **Result:** passed on 2026-10-19.

- [x] **127. TalkBack reads the date line first; right-to-left layout** — with an accepted record, set `--locales en-US`, turn on TalkBack, open the Info page, expand the Warning section and swipe to its end. Then turn TalkBack off, set `--locales ar` and look at the same place; reset with `--locales ""`.
  *Expected:* the date line and the statement are one element, read as "Confirmed on <acceptance date>: Accepted, <stored statement>" — the date line first, no "image" spoken, nothing read twice. Under `ar` the layout is mirrored: the date line "تم التأكيد بتاريخ …:" starts at the right edge of the section, above the statement, and the stored statement with its checkmark follows below it.
  **Result:** passed on 2026-10-19.

## Findings

None yet.
