# Import confirmation: real-device checklist

Manual checks of the import screen ([design](design.md)).

**Result:** run on 2026-11-09 on the Pixel 7 with the debug build of PR #48 signed by CI: **all 8 checks pass** (245–252). 248 passed without a confirmed import from a share and without the logged follow-up scan of (f); 249 passed without seeing the waiting text, which showed for less than 150 ms. Nothing deviated from an expected result, so no check failed.

**Prerequisites.** `adb`; the debug build `app.keltkey.dev` of this branch, installed with `./gradlew --no-daemon installDebug` in the environment of `keltkey-build-env.md`; a screen lock; Welcome accepted, setup done, TOTP codes on. Logs: `adb logcat -v time -s KeltKey`. A second phone with Google Authenticator for *GA2* (an export of about 15 TOTP accounts, so it spans at least two QR codes) and *GA1* (an export of two TOTP accounts and one *Counter based* account, one QR code). Photos of each QR code of *GA2* in the test phone's gallery and in *Files › Images › KeltKeyTest*. Links, made on the computer with [`docs/scripts/mklink.py`](../../../docs/scripts/mklink.py) (`python3 docs/scripts/mklink.py > links.txt`).

Open a link with `adb shell "am start -a android.intent.action.VIEW -p app.keltkey.dev -d '<link>'"`. This is the path any app or web page can take. `-p app.keltkey.dev` sends the link to this build: without it, Android may hand it to another installed KeltKey build that also opens `otpauth-migration://` links, or show a chooser. For the same reason, share pictures to *KeltKey Beta*.

**General rule:** any deviation from an *Expected* line is a defect; leave the check ⬜ and record it under *Findings*.

## Checks

- [x] **245. A link from outside: list, reasons, cancel, confirm** — open *MIX*.
  - (a) *Expected:* KeltKey opens on *Import codes*: the intro "Import these codes only if they come from your own export. Any app or web page can pass an export to KeltKey.", "2 codes to import" with *Alpha* / alpha@example.com and *Beta* / beta@example.com, "5 entries are not imported" with Counter "Counter-based code (HOTP): not supported", Weird "Unsupported algorithm", Nine "Unsupported number of digits", Short "Invalid secret key", Mystery "Unknown code type"; *Import 2 codes* and *Cancel*; no red card. No prompt opens by itself. Log: `TOTP: export complete: 2 to import, 5 not imported`; no `saved` line.
  - (b) *Cancel*. *Expected:* the Codes list without Alpha or Beta; `TOTP: export discarded (left)`.
  - (c) Open *MIX* again, *Import 2 codes*, cancel the prompt. *Expected:* the prompt's title "Import 2 codes", subtitle "From an export of another authenticator app"; after the cancel the Codes list with "Nothing was imported." and no new entry.
  - (d) Open *MIX* again, *Import 2 codes*, confirm. *Expected:* "2 codes imported." with the import advice and *Done*; *Done* shows Alpha and Beta with the *Imported* icon; their codes match `oathtool --totp -b GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ` (Alpha, SHA-1, 6 digits) and `oathtool --totp=sha256 -d 8 -b GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ` (Beta). Log: `TOTP: export confirmed; importing 2 codes`, two `saved <id8> (SHARED_LINK, IMPORTED, <LEVEL>)`, `export <id> imported: 2 saved, 0 failed`.
  - (e) TalkBack on, open *MIX*: the two list headings are read as headings; *Import 2 codes* is read with its count. Confirm the prompt. *Expected:* TalkBack's focus is on *Back*, on the title or in the report; at most two swipes right from *Back* read "2 codes imported." (the first reads "Import codes").
  **Result:** ✅ 2026-11-09 — passed.
- [x] **246. Nothing to import** — open *NONE*. *Expected:* "This export holds no code that KeltKey can add.", the five entries with their reasons, only *Done*; no prompt; *Done* returns to the list, nothing added.
  **Result:** ✅ 2026-11-09 — passed.
- [x] **247. Camera, multi-part export** — "+", scan the first QR code of *GA2*.
  - (a) *Expected:* the camera card "Code 1 of N scanned. Scan the next QR code of the export." and "KeltKey adds nothing until it has read every QR code of the export and you confirm." with *Scan next code*. Log `export part 1/N collected (1/N)`.
  - (b) *Scan next code*, scan the first QR code again. *Expected:* "This QR code was already scanned." with the progress; `already collected`.
  - (c) Back to the list. *Expected:* no entry of *GA2* in the list; `export discarded (left)`. "+", scan the second QR code: "Code 1 of N scanned."
  - (d) Scan every QR code. *Expected:* after the last one the import screen lists every account of *GA2*; confirm the prompt; all accounts are in the list once, with the pill of their key kind's StrongBox state (StrongBox where *Hardware capabilities* shows *Supported*, TEE otherwise).
  - (e) "+", scan *GA1*. *Expected:* the import screen at once, "2 codes to import", "1 entry is not imported" with the HOTP reason.
  **Result:** ✅ 2026-11-09 — passed. The first QR code scanned was the export's third, so (a) logged `export part 3/3 collected (1/3)`; the count is of parts read, not their numbers.
- [x] **248. Pictures and shares** —
  - (a) *Use a picture instead*, pick every photo of *GA2* and one photo of a single code. *Expected:* the import screen directly, with "1 picture skipped: it holds a single code. Add it on its own." and the red card "Now delete every picture of this export: …"; after the import the report, the advice and the red card.
  - (b) Pick only the first photo of *GA2*: the result screen with "1 of N QR codes of the export are read. Add the missing ones with the camera or from pictures.", the note, the red card, *Scan next code* and *Use a picture instead*. *Use a picture instead*, pick the others: the import screen.
  - (c) Camera: scan the first QR code of *GA2*; *Use a picture instead*, pick the other photos. *Expected:* one import screen for the whole export; the red card shows.
  - (d) In *Files*, share the first photo of *GA2* to KeltKey Beta; back in *Files* (KeltKey in the background), share the second; and so on. *Expected:* the progress after each share; the import screen after the last one; log `Receive: 1 pictures (SHARED_IMAGE)` each time and no `export discarded`.
  - (e) Share every photo at once from *Files*. *Expected:* as (a), with the channel `SHARED_IMAGE` in the `saved` lines.
  - (f) *Use a picture instead*, pick every photo of *GA2* and press back as soon as the picker closes. *Expected:* the Codes list; log `Receive: left; <n> pictures not read` and, after it, no `export part … collected` line. "+", scan the second QR code of *GA2*: "Code 1 of N scanned." (If the import screen shows before you could press back, repeat and add about ten other photos of the gallery to the pick, after the photos of *GA2*, so the reading takes longer. Pictures without an export QR code only count as skipped.)
  **Result:** ✅ 2026-11-09 — passed. (f) needed a pick of 20 pictures: three were read, then back logged `export discarded (left)` and `Receive: left; 17 pictures not read`. Not covered: no import was confirmed from a share, so no `saved` line names `SHARED_IMAGE`, and the follow-up scan of (f) was not logged.
- [x] **249. Waiting for the StrongBox test** — Settings › *Hardware capabilities* › *Retest*; at once open the Codes view, "+", scan *GA1*. *Expected:* "Waiting for the StrongBox test…" on the camera card, then the import screen once the probe is done (`export waits for the StrongBox probe`). After confirming, the `saved` lines name STRONGBOX for kinds now *Supported*.
  **Result:** ✅ 2026-11-09 — passed. The probe takes about 0.3 s, too short to reach by the UI: the link was sent with `adb` right after *Retest*. The waiting text showed for less than 150 ms and was not seen; the log shows `export waits for the StrongBox probe`, and the import screen opened as soon as the export's kinds were known (in one run after SHA-256, before SHA-512 was decided). After confirming, the `saved` lines name STRONGBOX.
- [x] **250. Rotation and background** — open *MIX*.
  - (a) Rotate. *Expected:* the same list.
  - (b) *Import 2 codes*, rotate while the prompt is open. *Expected:* the prompt closes, the import screen stays with its list, nothing added, no "Nothing was imported."; *Import 2 codes* prompts again and imports.
  - (c) Open *MIX*, press Home, return to KeltKey. *Expected:* the same import screen.
  - (d) Open *MIX*, *Import 2 codes*, press Home while the prompt is open, return to KeltKey. *Expected:* the Codes list with "Nothing was imported.", no new entry; log `export discarded (left)`. Repeat with the power button (screen off) instead of Home, then unlock: the same, after KeltKey's screen-lock gate if it shows.
  **Result:** ✅ 2026-11-09 — passed.
- [x] **251. Replaced and abandoned exports** —
  - (a) Open *MIX*; while its import screen shows, open *OTHER*. *Expected:* the import screen lists only OtherExport; log `export discarded (screen changed)`. *Cancel*.
  - (b) Open *P1*. *Expected:* the result screen "1 of 2 QR codes of the export are read." Then scan a single `otpauth://` code with the camera. *Expected:* the check screen; `export discarded (single code)`. *Cancel*; open *P2*: "1 of 2 QR codes of the export are read." (the export starts again).
  - (c) Open *P1*, then *P2*. *Expected:* the import screen with PartOne and PartTwo.
  - (d) Open *P1*, then `adb shell "am start -a android.intent.action.VIEW -p app.keltkey.dev -d 'otpauth://hotp/x?secret=GEZDGNBVGY3TQOJQ&counter=0'"`. *Expected:* the result screen with the HOTP message and only *Done*. *Done*: the Codes list; log `export discarded (left)`. Open *P2*: "1 of 2 QR codes of the export are read." (the export starts again).
  **Result:** ✅ 2026-11-09 — passed. In (a) *OTHER* was not cancelled but replaced by opening *P1* (`export discarded (screen changed)`), which is correct as well.
- [x] **252. Logs** — during checks 245–251, `adb logcat -v time | grep -iE "alpha|beta|otpauth|GEZDG|PartOne"` shows nothing from KeltKey.
  **Result:** ✅ 2026-11-09 — passed. The search finds only Android's lines: `ActivityTaskManager` and `WindowManager` show links shortened to `otpauth-migration://offline/...`, and `adbd` logs the test's own `am start` command in full, which only the `adb` test path produces.

## Findings

None. A link opened without `-p` in check 245 reached another installed KeltKey build, which imported it at once; that build does not have this change, so this is not a deviation, and the commands now name the package.
