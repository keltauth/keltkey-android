# TOTP codes: real-device checklist

These are the manual checks for TOTP codes that cannot run in CI ([requirements](requirements.md), [design](design.md) §15, §17). They are README maintainer checks **128–169**, with the same numbers and titles. The maintainer runs them on a Pixel 7 (StrongBox) with the debug build `net.keltsch.keltkey.dev` (app name "KeltKey Dev").

**Result:** run on 2026-11-06 on the Pixel 7, judged by the behaviour since goal 1i: **41 of 42 checks pass** (128–138, 140–169); 139 has not been run yet. 158 passed without its limit of 20 pictures. 129, 131 and 135 were judged by the behaviour since goal 1i, and since 1i the section of 145 is named *Trash*.

**Why a device is needed.** The JVM tests cover Base32, the RFC 6238 vectors, the `otpauth://` and export parsers, the name and domain rules, the StrongBox counter rules, the check screen's state machine, the camera-permission table, the open-row rules, the clipboard decision, the list order, same-name dates and sections, the pill and text tables, the start and back rules, the shown origin, and the rules for received pictures and links (counts, addresses, link checks, reminders, the report). Everything else is covered only here: the Keystore imports and their security levels, the prompt bound to a `Mac`, CameraX and real QR codes, decoding real pictures, the photo picker, the share sheet and link intents, the permission dialogs, clipboard clearing with focus changes, `FLAG_SECURE`, the navigation bar and every visual (the icons included), the Room schema, TalkBack, RTL and the translations.

**Prerequisites.**
- **Uninstall every older build first** (`adb uninstall net.keltsch.keltkey.dev`) and delete its passkeys at the sites (M38). Check 128 shows why.
- A screen lock with a fingerprint.
- A computer with `oathtool` and `qrencode` (Debian/Ubuntu packages `oathtool`, `qrencode`), its clock set automatically. A QR code is shown with `qrencode -t ANSIUTF8 '<uri>'`; the expected code is `oathtool --totp[=sha256|=sha512] [-d 8] [-s <period>s] -b <secret>`.
- A second phone with Google Authenticator for checks 138, 139 and 155.
- **Test pictures and a test page.** On the computer, in an empty folder: `qrencode -o A1.png '<A1>'`, the same for *A256*, *HOTP* and *BAD*, and `cat.png` (any picture without a QR code); a file `links.html` with one link per line: `<p><a href="<A1>">A1</a></p>`, the same for *A512*, *HOTP*, *BAD* and *MIG* (escape each `&` as `&amp;`). Serve the folder with `python3 -m http.server 8000` and open `http://<computer-ip>:8000/` in Chrome on the phone (same network). Copy the PNGs to the phone with `adb push *.png /sdcard/Pictures/KeltKeyTest/`; they appear in the photo picker and in the Files app.
- A secondary Android user on the phone for check 146.

**Test URIs.** The secret `JBSWY3DPEHPK3PXP` is 10 bytes.

| Name | URI |
|---|---|
| *A1* | `otpauth://totp/Alpha:alice@example.com?secret=JBSWY3DPEHPK3PXP&issuer=Alpha` |
| *A256* | `otpauth://totp/Beta:bob?secret=JBSWY3DPEHPK3PXP&issuer=Beta&algorithm=SHA256` |
| *A512* | `otpauth://totp/Gamma:carol?secret=JBSWY3DPEHPK3PXP&issuer=Gamma&algorithm=SHA512&digits=8&period=60` |
| *HOTP* | `otpauth://hotp/Delta:dave?secret=JBSWY3DPEHPK3PXP&counter=0` |
| *BAD* | `otpauth://totp/Eps:eve?secret=JBSWY3DPEHPK3PXP&digits=9` |
| *MIG* | an `otpauth-migration://offline?data=…` link: export one TOTP account from Google Authenticator on the second phone, photograph its QR code, and decode the photo on the computer with `zbarimg -q --raw photo.jpg` (Debian/Ubuntu package `zbar-tools`) |
| *URL* | `https://example.com/` |

**Logcat.** Keep `adb logcat -s KeltKey AndroidRuntime` running. The lines of this feature (`<a11>` is the first 11 characters of a key alias, `<id8>` the first 8 of an entry id):

```
KeltKey  I  TOTP: imported <a11> into STRONGBOX | TRUSTED_ENVIRONMENT | UNKNOWN_SECURE
KeltKey  W  TOTP: StrongBox import failed for SHA1 | SHA256 | SHA512
KeltKey  I  TOTP: saved <id8> (CAMERA | GALLERY | SHARED_IMAGE | SHARED_LINK | TYPED, <LEVEL>)
KeltKey  I  TOTP: saved <id8> (CAMERA | GALLERY | SHARED_IMAGE | SHARED_LINK, IMPORTED, TRUSTED_ENVIRONMENT)
KeltKey  I  TOTP: discarded <id8>
KeltKey  I  TOTP: cleanup removed <n> aliases
KeltKey  I  TOTP: export part <i>/<n>: <saved> saved, <hotp> HOTP, <invalid> invalid
KeltKey  I  Trash: code <id8> moved to the trash | restored | deleted for good | leftover removed
KeltKey  I  Receive: <n> pictures (GALLERY | SHARED_IMAGE)
KeltKey  I  Receive: link
KeltKey  I  Receive: dropped (Welcome not accepted)
KeltKey  I  Receive: left; <k> pictures not read
KeltKey  I  Icon offer: image from <host>, <w>x<h>, <n> B | no image from <host>: <reasons>
KeltKey  I  Icon offer: <host> from <SOURCE>, …   (issuer favicon)
KeltKey  I  Clipboard: cleared
KeltKey  I  Clipboard: not ours; left alone
KeltKey  E  …                                  (any ERROR line: record it verbatim)
```

No line may contain a secret, a code, an issuer, a username, the clipboard marker, a picture's address or a link. Check this in every check.

**Reading the clipboard.** Paste by a long press in a text field of another app (for example a new note) and *Paste*. Do not use the keyboard's clipboard history: keyboards may keep their own copy, which KeltKey cannot remove (§0.2).

**General rule:** any deviation from an *Expected* line is a defect in this PR; leave the check ⬜ and record it under *Findings*. These are **not** defects, because they are settled decisions: every code needs its own prompt, also on the check screen (M10); there is no backup, no export and no autofill (M23, §0.2); an import has no check screen and goes into the TEE only (M6); duplicates are added (M31); a code copied just before KeltKey loses focus stays on the clipboard until KeltKey has focus again or Android's own one-hour clear (M17); the views do not switch by a horizontal swipe (M12); under TalkBack, controls that keep the Codes list on screen leave an open row open until it expires (T15); a scanned secret leaves traces in memory until garbage collection (§0.2); the photo picker cannot open the Screenshots album (M39); KeltKey reminds the user to delete a picture but cannot delete it (M42); an export from a picture or a link is saved without a check screen (M6); several pictures are read as an export, so a single code among them is skipped (T34); a share before the Welcome acceptance is dropped (M26).

**Test codes:** [verifyr.com's OTP check](https://www.verifyr.com/en/otp/check) creates TOTP secrets with a chosen label, issuer, algorithm, period and digits, shows them as a QR code and an `otpauth://` URL (optionally with the FreeOTP `image` parameter), and checks a generated code. Use it for codes from the camera, a screenshot, a shared image and a link.

## Checks

- [x] **128. Fresh install, Welcome statement and backup note.** (a) Optional, only on a phone that still has an older build installed: install this build over it (`adb install -r app-debug.apk`) and open it; then uninstall. (b) Install this build on a phone without KeltKey and open it. (c) Accept; open the Info page and expand the Warning section.
  *Expected:* (a) KeltKey crashes at start (`AndroidRuntime` shows "Room cannot verify the data integrity"), as the README's upgrade note says. (b) The Welcome page's red card reads, among its paragraphs, "KeltKey Dev behaves like a physical security key: if it is reset or the phone is lost, you lose access to every passkey and TOTP code in it.", "…removing the screen lock permanently destroys all KeltKey Dev passkeys and TOTP codes." and "There is no backup. Make sure you can sign in to every account you use with KeltKey Dev even without this phone, for example with a passkey or TOTP code on another device or with recovery codes kept in a safe place. …"; the checkbox reads "I do not rely on KeltKey Dev alone: I make sure I can sign in to every account I use with KeltKey Dev passkeys or TOTP codes even without this phone, for example with a passkey or TOTP code on another device or with recovery codes kept in a safe place." (c) The Warning section shows the same paragraphs word for word and, checkmarked, exactly that statement with today's date.
  **Result:** ✅ 2026-11-06 — passed.

- [x] **129. Navigation bar and start screen.** KeltKey Dev turned on as an Additional service, accepted. Force-stop and open KeltKey. Tap *Passkeys* in the bottom bar, then *Codes*. On each view swipe horizontally across an empty area of the list. Open a passkey's card, go back. Turn KeltKey Dev **off**, force-stop and open KeltKey; press system back.
  *Expected:* KeltKey opens on the **Codes** view: top bar with the logo, "KeltKey Dev" and (i); the field "Search codes"; "No codes yet. Tap + to add one."; a round "+" button at the bottom end above the bar; the bar with **Codes** (selected, `pin` icon) and **Passkeys** (`passkey` icon), in that order. *Passkeys* shows the passkey list with "Search passkeys", no "+" and the same bar. A horizontal swipe never switches the view. The passkey card, and later the add, check and management screens, have a back arrow and no bar. With KeltKey Dev off a fresh start opens the Info page with Setup expanded (as check 80), and back from it shows the **Codes** view.
  **Result:** ✅ 2026-11-06 — passed, judged by the behaviour since goal 1i.

- [x] **130. Search fields per view.** With at least two codes and two passkeys: type "al" in *Search codes*; switch to *Passkeys* and type "web"; switch back; rotate; open the Info page with (i) and go back; open a code's management screen and go back. Force-stop and reopen.
  *Expected:* each field keeps its own text through view switches, the rotation, the Info round trip and management; each list is filtered by its own field only ("No codes match "xyz"" for a code search without a match). The code search matches name, issuer and domain, never the username. After the force-stop both fields are empty.
  **Result:** ✅ 2026-11-06 — passed.

- [x] **131. Info page exits and the two buttons.** From the Codes view tap (i) and press system back; from the Passkeys view tap (i) and tap the back arrow. On the Info page scroll to the end and tap *Show codes*; reopen it and tap *Show passkeys*. Look for a camera button on the Info page.
  *Expected:* back returns to the view the Info page was opened from (Codes, then Passkeys). The page ends with two full-width outlined buttons, **Show codes** above **Show passkeys**; each opens its view. There is no camera button on the Info page.
  **Result:** ✅ 2026-11-06 — passed, judged by the behaviour since goal 1i.

- [x] **132. Camera permission.** Fresh install (camera never asked). (a) Tap "+". Deny. (b) Tap *Allow camera*; rotate the phone while the dialog is open; deny. (c) Go back, tap "+" again. (d) Tap *Use camera instead*. (e) Tap *Open camera settings*, allow *Camera* in App info › Permissions, return with system back. (f) In App info set Camera to *Don't allow*, return to KeltKey on the camera screen. (g) Optional: with another app holding the camera (a video call), open the camera screen.
  *Expected:* (a) "+" opens the camera screen ("Scan QR code", no advice text, *Use text instead* and *Use a picture instead*), and Android's permission dialog opens at once. After denying: "KeltKey needs the camera to scan the QR code." and *Allow camera*. (b) The dialog opens again; after the rotation the same dialog is still there, no second dialog appears, and the denial applies. (c) With the permission now permanently denied, "+" opens the **text** screen ("Enter code details", the same message, *Use camera instead* and *Use a picture instead*). (d) The camera screen shows "Camera access is turned off for KeltKey." and a filled **Open camera settings** button that looks like the Info page's *Open passkey settings*; no dialog appears. (e) The button opens Android's App info for KeltKey Dev; after allowing and returning, the camera preview shows. (f) The camera screen shows the request or the settings button again, never a black preview. (g) "The camera cannot be used right now." with *Use text instead*, and a WARN line. The permission is never asked for anywhere else, at start or for passkeys.
  **Result:** ✅ 2026-11-06 — passed.

- [x] **133. Scanning a TOTP QR code and the check screen.** Show *A1* on the computer. Tap "+" and scan it. Confirm the prompt. Compare the code with `oathtool --totp -b JBSWY3DPEHPK3PXP`. Tap *Code accepted*. Open the entry's management screen.
  *Expected:* a progress indicator, then the check screen "Check the code": the prompt opens by itself; after it, a 6-digit code in large type (grouped "123 456"), the countdown bar, the copy control and the hint "Enter this code at Alpha to finish setup."; the code equals `oathtool`'s for the same 30 s window. The prompt does not close the check screen. With StrongBox, the buttons are **Code accepted** and **Code rejected, retry** with the subtext "KeltKey will store the key differently" below its label. Logcat shows `imported kt_… into STRONGBOX` and `imported kt_… into TRUSTED_ENVIRONMENT`, then `saved <id8> (CAMERA, STRONGBOX)`. The list shows "Alpha" followed by the camera icon (`photo_camera`) and "alice@example.com" below it. Management shows the pills *StrongBox*, *SHA-1* and *Camera*, and the rows Origin "Camera", Algorithm "SHA-1", Digits "6" and Period "30 s". The check screen shows no reminder to delete a picture.
  **Result:** ✅ 2026-11-06 — passed.

- [x] **134. StrongBox and TEE per algorithm.** Scan *A256* and *A512*, accepting each code after comparing it with `oathtool --totp=sha256 -b JBSWY3DPEHPK3PXP` and `oathtool --totp=sha512 -d 8 -s 60s -b JBSWY3DPEHPK3PXP`. Open each entry's management screen.
  *Expected:* each check code matches `oathtool`; *A512* shows 8 digits ("1234 5678") and a bar that runs 60 s. Record for SHA-256 and SHA-512 whether StrongBox accepted the import (a `StrongBox import failed for …` WARN and the buttons *Code accepted* / *Code rejected, cancel* mean it did not) and the pill shown (*StrongBox* or *TEE*). The rows read Algorithm "SHA-256", Digits "6", Period "30 s" and Algorithm "SHA-512", Digits "8", Period "60 s". No entry is ever saved as software.
  **Result:** ✅ 2026-11-06 — passed.

- [x] **135. Code rejected, retry; the stop offer; Try StrongBox again.** On a StrongBox phone, scan *A1* and tap *Code rejected, retry* three times in three separate adds (scanning *A1* each time), accepting the TEE code each time. At the third, try both *Keep trying* (once more, a fourth add) and *Stop using StrongBox for SHA-1*. Scan *A1* again. Then tap (i) on the Codes view and choose *Try StrongBox again for SHA-1*; scan *A1* again and accept the StrongBox code.
  *Expected:* *Code rejected, retry* hides the code and shows the prompt again; the next code is the TEE key's (same digits, it is the same secret) with *Code accepted* / *Code rejected, cancel*, and the saved entry shows *TEE*. At the third retry a dialog "StrongBox keeps failing" with "Codes from StrongBox keys for SHA-1 were rejected at least three times in a row. …" appears before the TEE code, with **Stop using StrongBox for SHA-1** and **Keep trying**; *Keep trying* offers it again on the next retry. After *Stop…*, the next *A1* shows no StrongBox WARN, no StrongBox import and the TEE buttons. While SHA-1 is stopped, (i) opens a menu with *Info* and *Try StrongBox again for SHA-1*; with no stopped algorithm (i) opens the Info page directly. *Try StrongBox again…* changes no existing entry, and the next *A1* uses StrongBox again. No control anywhere deletes several keys or resets StrongBox or the TEE.
  **Result:** ✅ 2026-11-06 — passed, judged by the behaviour since goal 1i.

- [x] **136. Check screen: expiry, cancelled prompt, cancel, back, background and process death.** Scan *A1* and: (a) wait for the code to expire; tap *Show new code*. (b) Cancel the automatic prompt; rotate; tap *Show code*. (c) Tap *Code rejected, retry*, then *Code rejected, cancel*. (d) Scan again and press system back on the check screen. (e) Scan again and press Home on the check screen; return. (f) Scan again; while the check screen shows, run `adb shell am force-stop net.keltsch.keltkey.dev`; open KeltKey.
  *Expected:* (a) at expiry the code disappears and *Show new code* appears; it prompts again and shows the next code; the verdict buttons stay enabled. (b) After the cancel there is no code and a *Show code* button; the verdict buttons are disabled; the rotation does not prompt again; *Show code* prompts. (c) Nothing is saved; `discarded <id8>`. (d), (e) Back and Home discard: `discarded <id8>`, nothing saved, and on return the Codes list shows, not the check screen. (f) At the next start `cleanup removed 2 aliases` (1 without StrongBox); nothing was saved.
  **Result:** ✅ 2026-11-06 — passed.

- [x] **137. Typing an entry.** Tap "+" (camera granted), then *Use text instead*. Tap *Continue* with an empty form. Enter the secret `jbsw y3dp-ehpk 3pxp`, tap *Show* and *Hide*; set Period to 5 and tap *Continue*; set it to 30. Enter the secret `JBSWY3DPEHPK3PX1`, then `JBSWY3DP`, tapping *Continue* each time. Enter `JBSWY3DPEHPK3PXP`, Issuer "Zeta", Username "zed", Domain "https://github.com/x", tap *Continue*; change the domain to "github.com", keep SHA-1 / 6 / 30 and tap *Continue*; accept the code. Rotate on the form once.
  *Expected:* the form shows Secret key (masked, monospace), Issuer, Username, Domain (optional), Algorithm (SHA-1 selected), Digits (6 selected) and Period (seconds) 30. Errors appear under their fields only on *Continue*: "Enter the secret key.", "Enter a number from 10 to 300.", "Use only the letters A–Z and the digits 2–7.", "The secret key must be 13 to 103 characters long.", "Enter a domain such as example.com."; no import happens while one is shown. Lower case, spaces and hyphens are accepted. After the rotation the secret is masked again. The accepted entry is saved as `(TYPED, …)` with the keyboard icon (`keyboard`) after its name and the pill *Typed*, its site icon appears shortly after (the GitHub icon), and management shows Domain "github.com".
  **Result:** ✅ 2026-11-06 — passed.

- [x] **138. Importing a Google Authenticator export.** On the second phone, in Google Authenticator, add three TOTP accounts (two scanned from *A1* and *A256*, one typed) and one *Counter based* account; export the four (*Transfer accounts › Export accounts*). Scan the export with KeltKey.
  *Expected:* no check screen and no prompt. The report reads "3 codes imported." and "1 counter-based code (HOTP) skipped: not supported." with *Done*. Logcat shows `export part 1/1: 3 saved, 1 HOTP, 0 invalid` and three `saved <id8> (CAMERA, IMPORTED, TRUSTED_ENVIRONMENT)`; there is no StrongBox import. The three entries show the imported icon (`install_mobile`) after their names, and the pills *TEE* and *Imported*; their codes match those of Google Authenticator. The *A1* entry exists twice now (duplicates are added).
  **Result:** ✅ 2026-11-06 — passed.

- [ ] **139. Multi-part export, left and resumed.** In Google Authenticator create enough accounts for an export of at least two QR codes (about 15). Scan the first QR code; tap *Scan next code* and scan the **first** one again; go back to the Codes list. Reopen the camera screen and scan the second code (and any further ones).
  *Expected:* after the first part the report shows the imported count and "Code 1 of 2 scanned. Scan the next QR code of the export." with *Scan next code*. The repeated first code shows "This QR code was already scanned." and imports nothing. The entries of part 1 stay saved after going back. After reopening, the second part continues the same batch: its report shows its imported count and *Done* instead of *Scan next code* (with more than two parts, "Code 2 of N scanned. …" until the last), and every account of the export is in the list exactly once (apart from duplicates of earlier checks).

- [x] **140. QR codes KeltKey refuses.** Scan *HOTP*, tap *Scan again*; scan *BAD*; scan *URL*.
  *Expected:* *HOTP*: "Counter-based codes (HOTP) are not supported. KeltKey only adds time-based codes (TOTP)."; *BAD*: "This QR code contains a TOTP code that KeltKey cannot use."; *URL*: "This QR code does not contain a TOTP code."; each with *Scan again*, which scans anew. Nothing is saved and no key is imported. The scanned text never appears in logcat.
  **Result:** ✅ 2026-11-06 — passed.

- [x] **141. Showing a code: open and close rules.** With *Alpha*, *Beta* and *Zeta* in the list: tap *Alpha* and cancel the prompt. Tap *Alpha* and confirm. Tap the copy control. Tap *Beta*, confirm. Tap on *Beta* outside its controls. Open *Alpha* again and tap the search field; open it again and tap the top bar's title, the navigation bar's *Codes* item and an empty area. Open it and wait for expiry. Open *Zeta*'s management afterwards.
  *Expected:* after the cancel the row stays closed. Confirmed: the row opens in place, keeps its icon, shows "Alpha" in small type at the top-start edge, the code in large monospace type, the copy control and "…" at the end, and a thin bar along the bottom edge that shrinks to empty over the period, with no numbers; the code matches `oathtool`. Copy leaves the row open. Tapping *Beta* closes *Alpha* and opens *Beta* after its prompt; at most one row is ever open. A tap on the open row outside copy and "…", on the search field, the title, the bar item or an empty area closes it. At expiry the row closes by itself. The management screen's *Last used* shows the time the code was last shown.
  **Result:** ✅ 2026-11-06 — passed.

- [x] **142. Rotation and background with an open row.** Open a row; rotate the phone twice. Open a row and press Home; return. Open a row and open the Info page with (i); go back. Open a row and tap *Passkeys*; go back to *Codes*.
  *Expected:* the rotations keep the row open with the code and the bar at its remaining length, and it still closes at expiry. Home, the Info page and the view switch close it; on return every row is closed.
  **Result:** ✅ 2026-11-06 — passed.

- [x] **143. FLAG_SECURE.** Take a screenshot (Power + Volume down) of the Codes list with all rows closed; open a row and take one; open the recents overview while it is open. Repeat both on the check screen with a code and after its code expired.
  *Expected:* screenshots of the closed list and of the expired check screen work. With an open row or a check code, the screenshot is refused (Android reports that the app does not allow it) and the recents thumbnail is blank. A broken entry's open row (check 146) does not block screenshots.
  **Result:** ✅ 2026-11-06 — passed.

- [x] **144. Copying and clearing the clipboard.** Use *Alpha* (30 s). (a) Open it, copy, paste in another app; return to KeltKey and keep it in front until about one minute after the code expired; paste again. (b) Copy, switch to another app at once and wait two minutes; paste; return to KeltKey, go back to the other app and paste. (c) Copy, then copy some other text in another app; return to KeltKey after the clear time; paste. (d) Copy *Alpha*'s code, then open *Beta*; paste. (e) Copy a check-screen code, then show a new one (*Show new code*); paste. (f) Copy a trashed entry's code (check 145), then open another row; paste.
  *Expected:* Android shows its own copy confirmation; no KeltKey toast. (a) The first paste gives the code without a space; one period after expiry, with KeltKey in front, `Clipboard: cleared` is logged and the second paste gives nothing of KeltKey. (b) While KeltKey is in the background the code stays (expected, M17); after returning `Clipboard: cleared`, and the paste gives nothing. (c) The other text stays, `Clipboard: not ours; left alone`. (d), (e), (f) Right after the new code is shown the earlier code is gone from the clipboard. The clip preview of Android 13+ hides the code (sensitive clip).
  **Result:** ✅ 2026-11-06 — passed.

- [x] **145. Codes trash.** With at least three codes: swipe one towards the left; open another's management and tap the red delete icon. Expand the Codes view's *Recently deleted (2)* header; switch to *Passkeys* and back. Tap a ghost and confirm the prompt; compare the code with `oathtool`. Swipe a ghost towards the right. On the other ghost's management tap *Delete now*, cancel, tap it again and confirm. Swipe a third into the trash and then towards the left in the section, confirming the prompt.
  *Expected:* the swipe and the delete icon move the code to the trash without a dialog (`Trash: code <id8> moved to the trash`); the Codes view gets its own collapsed **Recently deleted (N)** section below its list, the Passkeys view keeps its own, separate one; both look and behave exactly like the passkey section (dimmed ghosts, `auto_delete` icon, most recently deleted first). An open ghost row has the red `errorContainer` background and "Deleted. Turn off 2FA at Alpha now, or you may lose access." above the code, with copy, "…" and the bar, without flashing or animation. The right swipe restores (`restored`) to the alphabetical place. *Delete now* opens the prompt titled "Delete code for <name> for good" with "Turn off 2FA at <issuer> first, or you may lose access." below; cancelling keeps the ghost; confirming deletes it (`deleted for good`). The ghost's management shows *Deleted*, "Will be deleted for good in 29 days. Restore it to keep it.", `Scheduled deletion: in 29 days`, *Restore* and a red *Delete now*, no pencil and no *Edit domain*.
  **Result:** ✅ 2026-11-06 — passed; since goal 1i the section is named *Trash*.

- [x] **146. Broken codes.** In the secondary Android user, add three codes by typing (*A1*'s secret), trash one, then remove the screen lock. Open KeltKey. Tap a broken row; tap another; tap the broken ghost. Open a broken row's management. Swipe one broken row towards the left, and the broken ghost towards the left.
  *Expected:* broken rows show the struck-through name and the red prohibition sign on the icon, in the list and in the section. A tap opens the row **without a prompt**: on a solid red `error` background with light `onError` text, the icon, the small name, **Key destroyed** in place of the code and "…", with no copy control and no countdown bar, one level stronger than an open ghost row; tapping another row closes it, and it stays open until another tap or leaving the view. Management shows the *Broken* pill ("This code is still listed in KeltKey, but its key in the phone's StrongBox or TEE is gone, so it can no longer show codes.") instead of the level pill and no icon refresh; the broken ghost shows *Broken* and *Deleted* ("Will be removed in 29 days.") and only *Delete now*. The swipes delete at once without a prompt (`leftover removed`); a broken ghost cannot be restored.
  **Result:** ✅ 2026-11-06 — passed.

- [x] **147. Management screen: rename, domain and site icon.** Open *Alpha*'s management. Tap each pill. Tap the pencil, clear the name and tap *Default*; rename to "Alpha work". Tap *Edit domain*, enter "192.168.1.1", then "example.com:443", then "bücher.de", then "gitlab.com"; refresh the icon; then clear the domain.
  *Expected:* the screen shows, below the header (icon, name, "alice@example.com"): the camera icon after the name in the header; the pills *StrongBox* or *TEE*, *SHA-1* (its explanation: "The site uses SHA-1 for its codes, as most sites do. The known weaknesses of SHA-1 do not affect this use.") and *Camera* ("This code was added by scanning its QR code with the camera."); Origin "Camera", Algorithm "SHA-1", Digits "6", Period "30 s", Created, Last used, Domain "none" with an *Edit domain* button, Scheduled deletion "none". *Default* restores "Alpha"; the rename shows at the new alphabetical place. "192.168.1.1" and "example.com:443" are refused with "Enter a domain such as example.com."; "bücher.de" is accepted as `xn--bcher-kva.de`; "gitlab.com" fetches the GitLab icon once; the refresh spins and keeps or updates it. Clearing the domain brings back the KeltKey icon and hides the refresh.
  **Result:** ✅ 2026-11-06 — passed.

- [x] **148. Order and same names.** Add (by typing) entries named "beta" (issuer), "Äpfel", "alpha", and two more with issuer "Alpha" a minute apart. Trash one "Alpha".
  *Expected:* the list is sorted case- and accent-insensitively ("alpha", "Alpha", "Alpha", "Äpfel", "beta", …), ties by creation date. Of the entries named "Alpha"/"alpha", every one except the oldest shows its creation date in italics after the name, also when the oldest is in the trash. An entry with neither issuer nor username shows "Unnamed code" and "Unnamed account".
  **Result:** ✅ 2026-11-06 — passed.

- [x] **149. TalkBack.** With TalkBack on: focus a closed row, a ghost row and a broken row; double-tap a closed row; on the open row focus the code, the copy control and "…"; open the actions menu of each row kind. Then, with a row open, (a) double-tap another row, (b) the *Passkeys* bar item, (c) "+", (d) (i), (e) focus the search field, (f) double-tap the *Recently deleted* header, (g) wait for expiry. Focus the bar items and the camera screen's buttons.
  *Expected:* every row is one element that reads the name, the origin ("Camera", "Typed", "Imported", …) and the username, with the action "show code"; on the management screen the header's origin icon is silent and the origin pill reads "Camera. Tap to learn what this means."; a ghost adds "deleted, will be removed in 29 days"; a broken row says "<name>, broken". The code reads digit by digit ("Code 1 2 3 4 5 6"), the copy control "Copy code", "…" "Manage code". Actions: working "Delete"; broken "Delete"; ghost "Restore" and "Delete now"; broken ghost "Delete now". (a)–(e) close the open row; (f) leaves it open until (g) closes it (T15). The bar items read "Codes" and "Passkeys" with their selection state.
  **Result:** ✅ 2026-11-06 — passed.

- [x] **150. RTL.** Set KeltKey's app language to the ar-XB pseudolocale.
  *Expected:* the layout mirrors: the "+" button sits at the bottom left; the origin icon sits to the left of the name, unmirrored; the bar's *Codes* item is on the right; on an open row the small name is at the top right and the copy control and "…" are at the left end; the countdown bar is anchored at the right edge and shrinks towards it; a swipe towards the right trashes, a swipe towards the left restores a ghost; the back arrows point right.
  **Result:** ✅ 2026-11-06 — passed.

- [x] **151. Light and dark theme.** Look at the Codes list, an open row, an open ghost row, an open broken row, the camera, text and check screens, the stop dialog, management and the navigation bar in both themes.
  *Expected:* every text, the countdown bar, the origin icons, the passkey `verified` icon and the "…" and copy icons are clearly readable; the open ghost row's `errorContainer` and the broken row's stronger `error` red are tone-correct and distinguishable in both themes.
  **Result:** ✅ 2026-11-06 — passed.

- [x] **152. Translations.** For each catalog folder, set KeltKey's app language to its tag (`adb shell cmd locale set-app-locales net.keltsch.keltkey.dev --locales <tag>`) and look at the Codes view.
  *Expected:* the navigation bar's first item and the search field read the folder's texts in this table, never English (except the English variants); under `ar` and `he-IL` the layout is mirrored.
  **Result:** ✅ 2026-11-06 — passed.

  | Folder | Tag | `nav_codes` | `codes_search_hint` |
  |---|---|---|---|
  | `values-en-rGB/` | `en-GB` | Codes | Search codes |
  | `values-de-rDE/` | `de-DE` | Codes | Codes suchen |
  | `values-de-rCH/` | `de-CH` | Codes | Codes suchen |
  | `values-fr-rFR/` | `fr-FR` | Codes | Rechercher des codes |
  | `values-fr-rCA/` | `fr-CA` | Codes | Rechercher des codes |
  | `values-it-rIT/` | `it-IT` | Codici | Cerca codici |
  | `values-es-rES/` | `es-ES` | Códigos | Buscar códigos |
  | `values-es-rUS/` | `es-US` | Códigos | Buscar códigos |
  | `values-ca-rES/` | `ca-ES` | Codis | Cerca codis |
  | `values-pt-rPT/` | `pt-PT` | Códigos | Pesquisar códigos |
  | `values-pt-rBR/` | `pt-BR` | Códigos | Pesquisar códigos |
  | `values-nb-rNO/` | `nb-NO` | Koder | Søk i koder |
  | `values-da-rDK/` | `da-DK` | Koder | Søg i koder |
  | `values-sv-rSE/` | `sv-SE` | Koder | Sök efter koder |
  | `values-en-rCA/` | `en-CA` | Codes | Search codes |
  | `values-nl-rNL/` | `nl-NL` | Codes | Codes zoeken |
  | `values-fi-rFI/` | `fi-FI` | Koodit | Hae koodeja |
  | `values-pl-rPL/` | `pl-PL` | Kody | Szukaj kodów |
  | `values-cs-rCZ/` | `cs-CZ` | Kódy | Hledat kódy |
  | `values-sk-rSK/` | `sk-SK` | Kódy | Hľadať kódy |
  | `values-uk-rUA/` | `uk-UA` | Коди | Шукати коди |
  | `values-ro-rRO/` | `ro-RO` | Coduri | Caută coduri |
  | `values-hu-rHU/` | `hu-HU` | Kódok | Kódok keresése |
  | `values-tr-rTR/` | `tr-TR` | Kodlar | Kodlarda ara |
  | `values-el-rGR/` | `el-GR` | Κωδικοί | Αναζήτηση κωδικών |
  | `values-ja-rJP/` | `ja-JP` | コード | コードを検索 |
  | `values-ko-rKR/` | `ko-KR` | 코드 | 코드 검색 |
  | `values-zh-rCN/` | `zh-CN` | 验证码 | 搜索验证码 |
  | `values-zh-rTW/` | `zh-TW` | 驗證碼 | 搜尋驗證碼 |
  | `values-zh-rHK/` | `zh-HK` | 驗證碼 | 搜尋驗證碼 |
  | `values-in-rID/` | `id-ID` | Kode | Telusuri kode |
  | `values-vi-rVN/` | `vi-VN` | Mã | Tìm mã |
  | `values-ar/` | `ar` | الرموز | البحث في الرموز |
  | `values-iw-rIL/` | `he-IL` | קודים | חיפוש קודים |

- [x] **153. Code grammar in French, Spanish and German.** Under `fr-FR`, `es-ES` and `de-DE`, open a trashed code's management screen and tap the *Deleted* pill; open a trashed code row with TalkBack on.
  *Expected:* the pill's explanation and the row's TalkBack words agree with that language's word for a code (French and Spanish masculine "code" / "código", German without "Passkey"), not with the word for a passkey; the passkey card's *Deleted* explanation still reads as before.
  **Result:** ✅ 2026-11-06 — passed.

- [x] **154. A code from the gallery.** Tap "+", then *Use a picture instead*; cancel the picker. Tap *Use a picture instead* again and pick `A1.png`; accept the code. Repeat from the text screen: type an issuer and a secret, tap *Use a picture instead* and cancel the picker; tap it again, pick `A256.png`, and press back on the check screen. Open the *A1* entry's management screen.
  *Expected:* the picker is Android's photo picker, opens on its Photos tab with the newest pictures first, and asks for no permission; KeltKey never asks for a storage or media permission. Cancelling leaves the camera screen as it was, with a live preview that still scans. After the cancelled picker on the text screen, the form is unchanged, the secret included. Picking `A1.png` here and `cat.png` in check 156 both reach their next screen without a crash. After picking, a progress indicator, then the check screen, which shows above the hint the card "Delete the picture of this QR code once the code is set up: it holds the secret key." Logcat: `Receive: 1 pictures (GALLERY)`, then `saved <id8> (GALLERY, …)`. Back discards the *A256* entry (`discarded <id8>`). The list shows the gallery icon (`photo_library`) after "Alpha"; management shows the pill *Gallery* ("This code was added from a picture of its QR code in the gallery.") and Origin "Gallery".
  **Result:** ✅ 2026-11-06 — passed.

- [x] **155. An export from several pictures.** With the test phone's camera app, photograph each QR code of a Google Authenticator export of at least two parts (check 139) from the second phone. (a) Pick only the first photo. (b) Pick the first photo again together with `cat.png`. (c) Pick all photos of the export together with `A1.png`.
  *Expected:* (a) the result screen "Add code": the message about exporting, then "N codes imported." and "1 of 2 QR codes of the export are imported. Add the missing ones with the camera or from pictures.", a red card "Now delete every picture of this export: together they hold the secret keys of all its accounts, and anyone who gets them can create the same codes.", and the buttons *Scan next code* and *Use a picture instead*. No check screen and no prompt. (b) "0 codes imported." and "2 pictures skipped: no new export QR code in them.", the red card again, then "1 of 2 QR codes of the export are imported. Add the missing ones with the camera or from pictures." with *Scan next code* and *Use a picture instead*. (c) The remaining part is imported once; the report adds "1 picture skipped: it holds a single code. Add it on its own." (for `A1.png`) and "1 picture skipped: no new export QR code in it." (for the first part, already imported), and offers *Done*, which ends the batch. Every account of the export is in the list exactly once with the imported icon (`install_mobile`); logcat shows `(GALLERY, IMPORTED, TRUSTED_ENVIRONMENT)`.
  **Result:** ✅ 2026-11-06 — passed.

- [x] **156. Pictures KeltKey refuses.** Pick `cat.png`, then `HOTP.png`, then `BAD.png`, one at a time.
  *Expected:* the result screen shows "KeltKey found no QR code in this picture.", "Counter-based codes (HOTP) are not supported. KeltKey only adds time-based codes (TOTP).", "This QR code contains a TOTP code that KeltKey cannot use.", each with *Done*, which returns to the Codes list. No reminder card, nothing saved, no key imported.
  **Result:** ✅ 2026-11-06 — passed.

- [x] **157. A shared image from Chrome.** Force-stop KeltKey. In Chrome open `http://<computer-ip>:8000/A1.png`, long-press the picture, *Share image*, choose KeltKey Dev; accept the code. Then open KeltKey on the *Passkeys* view, switch to Chrome and share `A256.png`; cancel with back on the check screen. Open the Info page, switch to Chrome and share `A1.png` again; accept. Press Home, run `adb shell am kill net.keltsch.keltkey.dev`, and reopen KeltKey from the recents screen.
  *Expected:* each share opens KeltKey's own window (not inside Chrome's) on the Codes view's check screen, from any screen it was on, with the reminder card to delete the picture. Logcat: `Receive: 1 pictures (SHARED_IMAGE)`, `saved <id8> (SHARED_IMAGE, …)`. The list shows the share icon (`share`) after the name and management the pill *Shared* ("This code was added from a picture or a link that another app shared with KeltKey.") and Origin "Shared". Reopening from the recents screen does not read the old share again (no new `Receive:` line).
  **Result:** ✅ 2026-11-06 — passed.

- [x] **158. Several shared images.** In the Files app open *Images › KeltKeyTest* (with the export photos of check 155 copied there), select every photo of the export and share them to KeltKey Dev. Then select 21 pictures and share them. Rotate the phone while a share of several pictures is read.
  *Expected:* the first share imports the whole export as in check 155 (c), with `Receive: <n> pictures (SHARED_IMAGE)` and `(SHARED_IMAGE, IMPORTED, TRUSTED_ENVIRONMENT)`, and the red reminder card. The 21 pictures give "KeltKey reads at most 20 pictures at once." with *Done*; nothing is read. A rotation keeps the result screen and its outcome.
  **Result:** ✅ 2026-11-06 — passed, except the limit of 20 pictures, which was not tested.

- [x] **159. Links.** On the test page in Chrome tap *A1*, accept; tap *MIG*; tap *HOTP*; tap *BAD*. Then run `adb shell am start -a android.intent.action.VIEW -d 'otpauth://totp/Zeta:z?secret=JBSWY3DPEHPK3PXP'`.
  *Expected:* each link opens KeltKey (Chrome may ask first whether to open it in KeltKey Dev). *A1*: the check screen, without a reminder card; saved as `(SHARED_LINK, …)` with the share icon and Origin "Shared". *MIG*: the result screen with "1 code imported." and *Done*, no reminder card; the entry shows the imported icon and `(SHARED_LINK, IMPORTED, TRUSTED_ENVIRONMENT)`. *HOTP*: the HOTP message; *BAD*: "This link does not contain a TOTP code that KeltKey can use."; each with *Done*. The `adb` link works the same way as *A1*. Logcat shows `Receive: link` and never the link itself; the recents screen shows no extra KeltKey entry.
  **Result:** ✅ 2026-11-06 — passed.

- [x] **160. The Welcome gate for shares and links.** In the secondary Android user of check 146, uninstall KeltKey Dev and install it again (`adb install --user <id> app-debug.apk`) without opening it, so the Welcome page is not accepted. Share `A1.png` from Chrome to KeltKey Dev; then tap the *A1* link on the test page.
  *Expected:* each time KeltKey shows the Welcome page, reads nothing (`Receive: dropped (Welcome not accepted)`), and saves nothing; no `TOTP:` line appears. After accepting, the Info page shows as after any acceptance, and a new share works.
  **Result:** ✅ 2026-11-06 — passed.

- [x] **161. The five origins in the list and on the management screen.** With entries from checks 133 (camera), 154 (gallery), 157 (shared image), 159 (shared link), 137 (typed), 138, 155 and 159 (imported), look at the Codes list and open each entry's management screen; tap each origin pill. Trash one entry of each origin and look at the *Recently deleted* section. Turn on TalkBack and focus each row.
  *Expected:* after each name, in the list and in the management header: camera `photo_camera`, gallery `photo_library`, shared `share` (both the shared image and the shared link), typed `keyboard`, imported `install_mobile` for every imported entry whatever its channel. Each management screen shows the matching pill and Origin row: "Camera", "Gallery", "Shared", "Typed", "Imported" ("This code was imported from a Google Authenticator export, so another app still holds a copy of it."). Ghost rows show the icon dimmed with the row. A broken entry (check 146) keeps its icon, unstruck. TalkBack reads each row as "<name>, <origin>, <username>", for example "Alpha, Camera, alice@example.com".
  **Result:** ✅ 2026-11-06 — passed.

- [x] **162. The passkey `verified` icon.** With one attested passkey (attestation *direct* on webauthn.io in Chrome) and one with tag *none*: look at the Passkeys list and both detail screens; tap the *Attested* pill. In the secondary user of check 146, look at a broken attested passkey. Turn on TalkBack and focus the attested row and its detail header.
  *Expected:* the attested passkey shows the `verified` icon after its name in the list row and in the detail header, in the place where `🪪` was; the *none* passkey shows none. No `🪪` appears anywhere in KeltKey. The *Attested* pill and its explanation are unchanged. *Attestation tag:* reads "android-key (handed to the browser)" (or "android-key") without any prefix, and "none" for the other. A broken attested passkey shows the struck name and the icon, unstruck. TalkBack reads "<name>, attested" (and "<name>, attested, broken"), never an icon name.
  **Result:** ✅ 2026-11-06 — passed.

- [x] **163. Icons in both themes and in RTL.** Look at the Codes list with all five origins and the Passkeys list with an attested passkey, in the light and the dark theme, and under ar-XB.
  *Expected:* every icon is clearly visible in both themes (the origin icons in the secondary text colour, `verified` in the primary colour), about as tall as the name's letters, also at the largest font size. Under ar-XB the icons sit to the left of the name and are not mirrored.
  **Result:** ✅ 2026-11-06 — passed.

- [x] **164. Translations of the new texts.** For each catalog folder, set KeltKey's app language to its tag and open the camera screen and a camera code's management screen.
  *Expected:* the button *Use a picture instead* and the origin pill read the folder's texts in this table, never English (except the English variants).
  **Result:** ✅ 2026-11-06 — passed.

  | Folder | Tag | `use_picture_instead` | `origin_camera` |
  |---|---|---|---|
  | `values-en-rGB/` | `en-GB` | Use a picture instead | Camera |
  | `values-de-rDE/` | `de-DE` | Stattdessen Bild verwenden | Kamera |
  | `values-de-rCH/` | `de-CH` | Stattdessen Bild verwenden | Kamera |
  | `values-fr-rFR/` | `fr-FR` | Utiliser une image à la place | Appareil photo |
  | `values-fr-rCA/` | `fr-CA` | Utiliser une image à la place | Appareil photo |
  | `values-it-rIT/` | `it-IT` | Usa invece un’immagine | Fotocamera |
  | `values-es-rES/` | `es-ES` | Usar una imagen en su lugar | Cámara |
  | `values-es-rUS/` | `es-US` | Usar una imagen en su lugar | Cámara |
  | `values-ca-rES/` | `ca-ES` | Utilitza una imatge en lloc seu | Càmera |
  | `values-pt-rPT/` | `pt-PT` | Usar uma imagem em alternativa | Câmara |
  | `values-pt-rBR/` | `pt-BR` | Usar uma imagem em vez disso | Câmera |
  | `values-nb-rNO/` | `nb-NO` | Bruk et bilde i stedet | Kamera |
  | `values-da-rDK/` | `da-DK` | Brug et billede i stedet | Kamera |
  | `values-sv-rSE/` | `sv-SE` | Använd en bild i stället | Kamera |
  | `values-en-rCA/` | `en-CA` | Use a picture instead | Camera |
  | `values-nl-rNL/` | `nl-NL` | In plaats daarvan afbeelding gebruiken | Camera |
  | `values-fi-rFI/` | `fi-FI` | Käytä sen sijaan kuvaa | Kamera |
  | `values-pl-rPL/` | `pl-PL` | Zamiast tego użyj obrazu | Aparat |
  | `values-cs-rCZ/` | `cs-CZ` | Použít místo toho obrázek | Fotoaparát |
  | `values-sk-rSK/` | `sk-SK` | Použiť namiesto toho obrázok | Fotoaparát |
  | `values-uk-rUA/` | `uk-UA` | Натомість використати зображення | Камера |
  | `values-ro-rRO/` | `ro-RO` | Folosește o imagine în schimb | Cameră |
  | `values-hu-rHU/` | `hu-HU` | Kép használata helyette | Kamera |
  | `values-tr-rTR/` | `tr-TR` | Bunun yerine görüntü kullan | Kamera |
  | `values-el-rGR/` | `el-GR` | Χρήση εικόνας αντί αυτού | Κάμερα |
  | `values-ja-rJP/` | `ja-JP` | 代わりに画像を使用 | カメラ |
  | `values-ko-rKR/` | `ko-KR` | 대신 사진 사용 | 카메라 |
  | `values-zh-rCN/` | `zh-CN` | 改用图片 | 相机 |
  | `values-zh-rTW/` | `zh-TW` | 改用圖片 | 相機 |
  | `values-zh-rHK/` | `zh-HK` | 改用圖片 | 相機 |
  | `values-in-rID/` | `id-ID` | Gunakan gambar saja | Kamera |
  | `values-vi-rVN/` | `vi-VN` | Dùng hình ảnh thay thế | Máy ảnh |
  | `values-ar/` | `ar` | استخدام صورة بدلاً من ذلك | الكاميرا |
  | `values-iw-rIL/` | `he-IL` | שימוש בתמונה במקום | מצלמה |

- [x] **165. Same-phone check screen, reminder after the save, link without a check.** (a) Add a code by camera or typing for a site opened in Chrome on the same phone; on the check screen show the code, switch to Chrome, enter it there, and switch back. (b) Add a code from a screenshot in the gallery and tap *Code accepted*; switch to the gallery and back. (c) Tap an `otpauth://totp/…` link in Chrome.
  *Expected:* (a) the check screen is still there with *Code accepted* (the code may have expired: *Show new code*); confirming saves the code. (b) the check screen shows no reminder; after *Code accepted* a dialog "Delete the picture of this QR code …" appears and stays after the app switch until *OK*. (c) no check screen: the code's management screen opens with the *Shared* origin and the *TEE* pill; logcat `TOTP: saved … (SHARED_LINK, direct, TRUSTED_ENVIRONMENT)`.
  **Result:** ✅ 2026-11-06 — passed.

- [x] **166. Origin pills, table texts and the copies box.** Open the management screen of one code of each origin (camera, gallery, shared picture, shared link, typed, imported) and of an attested passkey.
  *Expected:* the origin pill shows its icon before its word (the imported icon is `install_mobile`, a phone with a down arrow); the passkey's *Attested* pill shows `verified` before its word. *Origin:* reads *Camera*, *Picture from the gallery*, *Picture passed to KeltKey by another app*, *Link passed to KeltKey by another app*, *Typed in by hand* or *Imported from another authenticator app*. Tapping the pill shows only how the code was added (Shared: "…another app passed to KeltKey.", Typed: "This code was added by typing its secret key.", Imported: "…an export of another authenticator app."). Below the table, a box in a neutral (not red) colour, *Where copies of this key may exist*, collapsed on every opening of the screen; tapping its header expands it (TalkBack: "collapsed"/"expanded"), and a rotation keeps it expanded. Expanded it shows first "KeltKey keeps this key in the phone's StrongBox or TEE. …", then for the imported code one paragraph "The key was imported from another authenticator app, … The export came as …" (no second sentence starting with "The key"), for the others the channel's sentence (typed adds the clipboard history sentence), then "If you are unsure, set up the code again at the site: …" and last "The site also knows this key. …"; the second paragraph is the semi-bold "However, the key may still exist elsewhere:".
  **Result:** ✅ 2026-11-06 — passed.

- [x] **167. Site icon offer.** On verifyr.com create a TOTP code with issuer "Example", label "alice" and an `image` URL of an HTTPS picture (for example `https://www.google.com/favicon.ico`); add it (a) by camera and (b) by tapping its `otpauth://` link. Repeat (a) once with nothing ticked, once with only *Set the domain*, once with both. Then create one without `image` and with issuer "github.com", and one with `image=http://…`.
  *Expected:* (a) after *Code accepted*, (b) right after the save over the management screen: a dialog *Site icon*, "This code names a picture at www.google.com as its icon.", two unticked checkboxes *Download the icon* and *Set the domain to google.com*, and *OK*. Nothing ticked: no icon, Domain "none", logcat shows no `Icon offer` fetch. Only the domain: Domain "google.com", no icon until a manual refresh. Both: Domain "google.com" and the downloaded picture as the icon (logcat `Icon offer: image from www.google.com`). The issuer "github.com" code shows the dialog with *Download the icon of github.com* and *Set the domain to github.com*. The `http://` image code shows no dialog (camera, no picture) and is saved normally. For a screenshot code the delete-the-picture sentence is in the same dialog.
  **Result:** ✅ 2026-11-06 — passed.

- [x] **168. Where the advice appears.** Open the camera screen and the text screen; add a camera code and a typed code; add a code from an `otpauth://` link; import an export by camera and by a shared picture.
  *Expected:* the camera and text screens show no advice text. The check screen shows a red warning sign, centred on the first text line (also at the largest font size and in Arabic), and "Remember to also scan the QR code or enter the secret key on another device running KeltKey, or save the site's recovery codes." directly above *Code accepted*; a camera or typed code without an image gets no dialog after the save. The link's code shows a dialog without a title over its management screen: the heading *Keep a backup* with the same line, then (if any) the heading *Site icon* with the offer, and *OK*. Each import shows the report first, then "KeltKey keeps the imported codes in your phone's StrongBox or TEE. … leave them in your other authenticator app, add them to another device running KeltKey, or save the sites' recovery codes."
  **Result:** ✅ 2026-11-06 — passed.

- [x] **169. StrongBox or TEE instead of "secure hardware".** Open the Welcome or Info page, the passkey sheet ("Save another way" → KeltKey), an attested passkey's *Attested* pill, and, if available, a passkey or code whose pill reads *StrongBox or TEE*; add a code and import an export.
  *Expected:* no text says "secure hardware". The intro reads "… created in the phone's StrongBox (security chip) or TEE (trusted execution environment) …"; the passkey sheet "… stores the passkey in this phone's StrongBox or TEE. …"; the attested explanation "… stored in this phone's StrongBox or TEE …"; the unknown-level pill *StrongBox or TEE* and its explanation ends "KeltKey could not tell which one."; the copies box starts "KeltKey keeps this key in the phone's StrongBox or TEE."; the import advice "… in your phone's StrongBox or TEE. …". In German the passkey sheet still shows its whole text (Android's 300-character limit).
  **Result:** ✅ 2026-11-06 — passed.

## Findings

None yet.
