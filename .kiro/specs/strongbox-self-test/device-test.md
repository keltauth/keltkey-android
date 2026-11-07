# StrongBox self-test, countdown on every row, TalkBack after the prompt, countdown tones: real-device checklist

Manual checks for the StrongBox states, the probe, the self-test and its fallback for passkeys and codes, exports, links, the check screen, the countdown on every row, TalkBack after the prompt, the countdown tones and the *Hardware capabilities* section ([design](design.md)).

**Result:** two runs on 2026-11-07 on the Pixel 7 with the debug build `app.keltkey.dev`, in a secondary Android user: 208–221, 223, 225, 226 and 232–235 pass, 220 for the import only, since its waiting state is not producible. 222 and 224 were rewritten after their second run and pass only in part in their third run (see *Findings*); the rest goes to a follow-up spec.

**Why a device is needed.** The unit tests pin the state rules, the check flow and the tone schedule. Only a device shows what its StrongBox accepts, how Keystore reports a refusal, whether a second prompt works inside a passkey registration, what TalkBack reads and announces and where its focus goes, and how the tones sound and when they are skipped.

**Prerequisites.** `adb`; the build environment of `keltkey-build-env.md` for `./gradlew --no-daemon installDebug`; `oathtool`; [webauthn.io](https://webauthn.io) in Chrome; [verifyr.com's OTP check](https://www.verifyr.com/en/otp/check) for SHA-1, SHA-256 and SHA-512 test codes with periods of 30 s and 60 s; a Google Authenticator export on a second phone. The debug package is `app.keltkey.dev`. `<id>` is the Android user the tests run in: `adb shell am get-current-user` prints it (0 for the primary user). `run-as` reaches that user's app data only with the user flag **after** the package name: `adb shell "run-as app.keltkey.dev --user <id> …"`; without it, the commands act on the primary user's app. Logs: `adb logcat -s KeltKey` (`adb logcat -v time -s KeltKey` for the tone checks, whose `Tones:` lines show when each tone played).

- **Fault switch (T16) on:** `adb shell "run-as app.keltkey.dev --user <id> sh -c 'mkdir -p files && touch files/fault_strongbox_selftest'"`
- **Fault switch off:** `adb shell "run-as app.keltkey.dev --user <id> rm files/fault_strongbox_selftest"`
- **Reading the states:** `adb shell "run-as app.keltkey.dev --user <id> cat shared_prefs/hardware_capabilities.xml"`

**General rule:** any deviation from an *Expected* line is a defect of this change; leave the check ⬜ and record it under *Findings*. Settled decisions are not defects: a frozen *supported* state stays after a StrongBox failure (M2); an OS change keeps *supported* (M8); exports get no self-test (M12).

## Checks

- [x] **208. Probe on a fresh install** — uninstall, `installDebug`, open KeltKey and go through the gates.
  *Expected:* a banner "Testing StrongBox support: 1 of 4" … "4 of 4" on the main tab, then no banner. The log shows `Capabilities: <KIND> unknown -> …` for all four kinds with cause `probe`. On the Pixel 7: PASSKEY, HMAC_SHA1 and HMAC_SHA256 *supported*, HMAC_SHA512 *not supported*. Settings › *Hardware capabilities* shows the same.
  **Result:** ✅ 2026-11-07 — passed. The probe finished in about 130 ms, long before the gates were passed, so the banner was not seen; the log and the states in Settings were as expected (the banner is seen in check 212).

- [x] **209. No probe keys left** — after 208, force-stop and open KeltKey.
  *Expected:* `TOTP: cleanup removed 0 aliases`; no probe runs (no banner, no `Capabilities:` line).
  **Result:** ✅ 2026-11-07 — passed.

- [x] **210. How the SHA-512 refusal is reported** — in the log of 208, read the probe's line for HMAC_SHA512.
  *Expected:* the exception class, its `numericErrorCode` and `transient=false`; the state *not supported*. Record the class and code. If `transient=true`, record it as a finding.
  **Result:** ✅ 2026-11-07 — passed: `Probe: HMAC_SHA512 FAILED_FINAL (KeyStoreException, code=12, transient=false)`, then `Capabilities: HMAC_SHA512 unknown -> not supported (probe)`. The Titan M2's refusal is final (design §13).

- [x] **211. Passkey in StrongBox** — register on webauthn.io with *Save another way → KeltKey Beta*.
  *Expected:* one prompt; the passkey shows *StrongBox*; the log shows the self-test passing and no state change (already *supported*).
  **Result:** ✅ 2026-11-07 — passed.

- [x] **212. Retest** — in Settings, tap *Retest*; with TalkBack on, focus the button first.
  *Expected:* TalkBack reads "Test StrongBox support again". After the tap all four rows read *Testing…* or *Not tested yet*, the button is disabled, the banner appears, and the states return as in 208. No passkey or code changes. German: the button reads *Neu testen*.
  **Result:** ✅ 2026-11-07 — passed.

- [x] **213. Passkey fallback inside one registration** — turn the fault switch on: `adb shell "run-as app.keltkey.dev --user <id> sh -c 'mkdir -p files && touch files/fault_strongbox_selftest'"`; register a new passkey on webauthn.io.
  *Expected:* after the first prompt, a second prompt whose description says that StrongBox failed and to confirm again for the TEE; after it the registration completes, and the passkey shows *TEE*. Log: a WARN that StrongBox failed for supported PASSKEY with the state kept. Turn the switch off (`adb shell "run-as app.keltkey.dev --user <id> rm files/fault_strongbox_selftest"`); the next passkey goes to StrongBox again.
  **Result:** ✅ 2026-11-07 — passed with the user flag after the package name (see *Findings*).

- [x] **214. Cancel the second passkey prompt** — fault switch on (as in 213); register; cancel the second prompt.
  *Expected:* the registration ends as any cancelled registration; no passkey is listed; nothing is left in Keystore (the next start logs no orphan). Turn the switch off.
  **Result:** ✅ 2026-11-07 — passed.

- [x] **215. Scanned SHA-256 code in StrongBox** — scan a SHA-256 code from verifyr.com.
  *Expected:* a progress indicator, the check screen, one prompt, the code equals `oathtool`'s; no StrongBox line; *Confirm* and *Cancel* only. *Confirm* saves it; its pill reads *StrongBox*.
  **Result:** ✅ 2026-11-07 — passed. A code scanned with the camera app instead arrives as a link (see *Findings*).

- [x] **216. SHA-512 code goes to the TEE directly** — scan a SHA-512 code.
  *Expected:* one prompt, no StrongBox line, a correct code; after *Confirm* the pill reads *TEE*. The log shows no StrongBox import attempt.
  **Result:** ✅ 2026-11-07 — passed.

- [x] **217. Code fallback** — turn the fault switch on: `adb shell "run-as app.keltkey.dev --user <id> sh -c 'mkdir -p files && touch files/fault_strongbox_selftest'"`; scan a SHA-256 code.
  *Expected:* after the first prompt no code; the line "StrongBox failed for this key. Confirm again …" and a second prompt with the same description; then a correct code from the TEE key. *Confirm* saves it with *TEE*. The state stays *supported* (WARN). Turn the switch off (`adb shell "run-as app.keltkey.dev --user <id> rm files/fault_strongbox_selftest"`).
  **Result:** ✅ 2026-11-07 — passed with the user flag after the package name (see *Findings*).

- [x] **218. Cancel, back and the secret's lifetime** — (a) scan a code, cancel the prompt, tap *Cancel*; (b) scan, cancel the prompt, press Home, return; (c) scan, confirm with the screen-lock PIN instead of the fingerprint; (d) scan, let the code show, switch to the browser and back.
  *Expected:* (a) nothing saved, back on the list. (b) the check screen is gone, nothing saved. (c) the code shows after the PIN, as with a fingerprint. (d) the check screen with the code (or *Show new code*) is still there.
  **Result:** ✅ 2026-11-07 — passed.

- [x] **219. Link code like a scanned code** — (a) open an `otpauth://` link to a SHA-1 code from verifyr.com, confirm, tap *Confirm*; (b) scan a SHA-1 code from verifyr.com with the camera app, open the link it offers, cancel the prompt, tap *Show code*, confirm, tap *Cancel*; (c) open a link once more, let the code show, switch to the browser and back.
  *Expected:* (a) a progress indicator, then the check screen exactly as for a code scanned in KeltKey: the hint, the code after one prompt, equal to `oathtool`'s, the backup reminder above *Confirm*, *Confirm* and *Cancel*. *Confirm* saves it with the share symbol after its name and the origin *Shared*; the Codes list shows its row closed; an after-save dialog appears only if the code has a site icon offer, and it has no *Keep a backup* part. (b) the same check screen; the cancelled prompt leaves *Show code*; *Cancel* saves nothing and returns to the list. (c) the check screen with the code (or *Show new code*) is still there, as in 218 (d).
  **Result:** ✅ 2026-11-07 — passed (second run, in this form).

- [x] **220. Export by state** — import a Google Authenticator export (SHA-1 accounts) with the camera; then tap *Retest* and import another export part at once.
  *Expected:* the entries are saved without a prompt and show *StrongBox* (SHA-1 *supported*). After *Retest*, the result shows "Waiting for the StrongBox test…" until the probe is done, then the report. If the probe finished first, the waiting text is not producible: record that.
  **Result:** ✅ 2026-11-07 — passed for the import: the export's entries were imported correctly. The waiting state is not producible: the probe after *Retest* finishes before an export part can be scanned (the first probe took about 130 ms, check 208). No debug slow-down is provided for it.

- [x] **221. Countdown on every row** — with several codes, one in the trash and one broken (remove and set the screen lock with a code whose key is gone, or keep a broken one from earlier checks), look at the list; open one row.
  *Expected:* every row with a key has a moving muted bar, also the trashed one; rows with the same period move together and restart at each step end; the broken row has none. The open row's bar has today's colour.
  **Result:** ✅ 2026-11-07 — passed.

- [ ] **222. TalkBack after the prompt** — TalkBack on; double-tap a closed row; confirm with the fingerprint; do not swipe; wait until the code expires. Rotate the phone once while a row is open. Repeat with a row in the *Trash* section, and then swipe to the open row.
  *Expected:* after the prompt, without a swipe, TalkBack announces the opened row's code once, only the code, digit by digit ("Code 1 2 3 4 5 6"): no name, no time left, and on the trashed row no trash warning. Its focus stays where Android puts it (for example on (i) in the top bar); KeltKey does not move it. The code is not announced again while the row stays open: not while the bar runs down, not after the rotation, and not when the focus lands on (i) or elsewhere. Swiping to the open row reads the code once ("Code 1 2 3 4 5 6", not twice), and the next swipe reaches *Copy code*. Nothing is said on expiry.
  **Result:** ◩ 2026-11-07 — partly passed (third run). Right after the prompt TalkBack announces the code, digit by digit, but the announcement also reads "Copy code" and "Manage code", the row's two buttons, while TalkBack's focus lands on (i). The rotation, the trashed row and swiping to the row were not reported. See *Findings*.

- [x] **223. TalkBack on a closed row** — TalkBack on; focus a closed row and wait 15 s; then focus a closed row in the *Trash* section.
  *Expected:* each reads its existing content (name, account, origin, and for the trashed row its trash countdown) and no time left; neither is read again while the row stays focused.
  **Result:** ✅ 2026-11-07 — passed (second run, in this form).

- [ ] **224. TalkBack on the check screen** — TalkBack on; scan a code with the in-app camera; confirm with the fingerprint; do not swipe; wait until the code expires, tap *Show new code* and confirm again. Then open an `otpauth://` link to a code and confirm.
  *Expected:* in each case, after the prompt, TalkBack announces the new code once, only the code, digit by digit, with no name and no time left, also after *Show new code*. Its focus stays where Android puts it (for example on *Back*); KeltKey does not move it. The code is not announced again while it is shown, and nothing is said on expiry. Swiping to the code reads it once, and the next swipe reaches *Copy code*.
  **Result:** ◩ 2026-11-07 — partly passed (third run). Right after the prompt TalkBack announces only the code, digit by digit, then "KeltKey Beta" (the window title) and "Back": the focus lands on *Back*. After *Show new code* the focus lands on the code line, as wanted: the code, "KeltKey Beta", then the code again. The link part was not reported. See *Findings*.

- [x] **225. Hardware capabilities section** — open Settings with TOTP codes on, then off.
  *Expected:* the sections *Passkey provider*, *Attestation*, *TOTP codes*, *Start view*, *Hardware capabilities*, no *Key storage for codes*. The last one lists *Passkeys*, *Codes (SHA-1)*, *Codes (SHA-256)*, *Codes (SHA-512)* with their states (on the Pixel 7: *StrongBox*, *StrongBox*, *StrongBox*, *TEE*; never "Supported" or "Not supported") and *Retest*, all enabled in both cases; its header expands the explanation.
  **Result:** ✅ 2026-11-07 — passed.

- [x] **226. OS change** — set `os_build` in `hardware_capabilities.xml` to another value, then force-stop and open KeltKey:
  `adb shell "run-as app.keltkey.dev --user <id> sh -c 'sed -i -E \"s/(name=.os_build.>)[^<]*/\\1changed/\" shared_prefs/hardware_capabilities.xml'"`, then `adb shell am force-stop app.keltkey.dev`. Check the edit with the *Reading the states* command first.
  *Expected:* `Capabilities: OS changed; HMAC_SHA512 not supported -> unknown` (and no line for the *supported* kinds); the banner shows one kind; HMAC_SHA512 ends *not supported* again.
  **Result:** ✅ 2026-11-07 — passed: `Capabilities: OS changed; HMAC_SHA512 not supported -> unknown`, then `Probe: HMAC_SHA512 FAILED_FINAL (KeyStoreException, code=12, transient=false)` and `Capabilities: HMAC_SHA512 unknown -> not supported (probe)`; with the user flag after the package name (see *Findings*).

- [x] **232. Tones on the Codes list** — TalkBack on, the accessibility volume audible, the media and ring volume at zero, silent mode on; open the Codes list with every row closed and lift the finger; wait two minutes with `adb logcat -v time -s KeltKey` running.
  *Expected:* a short high blip at :10 and :40, a short medium blip at :20 and :50, and a longer low beep at :00 and :30 of every minute, at the accessibility volume despite silent mode; each tone starts and ends without a click. The log shows one `Tones: played <TONE>` line per tone, within about 100 ms of those seconds. No two tones play at the same second.
  **Result:** ✅ 2026-11-07 — passed.

- [x] **233. Tones for a shown code** — TalkBack on; (a) open a row of a 30 s code and wait until it expires and a further 30 s; (b) the same with a 60 s code; (c) scan a code with the in-app camera, let the check screen show its code and wait until it expires and a further 20 s; then go back to the check screen before its prompt (scan again, cancel the prompt) and wait 30 s.
  *Expected:* (a) after the open: HIGH at 20 s left (if still ahead), MEDIUM at 10 s, LOW at the expiry, no list tones in between; after the row closed, the list grid again from the next :10 or :40, with no second LOW at the expiry. (b) HIGH at 50, 40, 30 and 20 s left (those still ahead), MEDIUM at 10 s, LOW at 0 s. (c) the same tones for the check screen's code, LOW at its expiry, then silence while *Show new code* is shown; before the prompt (only *Show code*) silence. Tones within 5 s after TalkBack's focus landed in KeltKey's window when the prompt closed are skipped (`Tones: skipped`).
  **Result:** ✅ 2026-11-07 — passed.

- [x] **234. Tones skipped while navigating** — TalkBack on, the Codes list with several rows; swipe from row to row about every 3 s for 40 s; then stop and wait 30 s. Repeat by exploring the rows by touch (dragging a finger over them).
  *Expected:* while swiping or exploring, no tone plays and the log shows `Tones: skipped <TONE>` at the grid times; no tone is played late. Once the focus has rested for 5 s, the next grid tone plays. This confirms that the accessibility delegate sees TalkBack's focus moves (design T18); if tones play while swiping, record it as a finding.
  **Result:** ✅ 2026-11-07 — passed: no tone played while swiping or exploring, so the accessibility delegate sees TalkBack's focus moves (T18).

- [x] **235. No tones without TalkBack** — TalkBack off; open the Codes list for a minute, open a row until it expires, scan a code and let the check screen show it. Then turn TalkBack on, open the Passkeys tab and the Settings tab for a minute each, and put KeltKey in the background for a minute with the Codes list open.
  *Expected:* no tone and no `Tones:` line without TalkBack; with TalkBack on, none on the Passkeys and Settings tabs and none in the background. Back on the Codes list with TalkBack on, the grid tones resume.
  **Result:** ✅ 2026-11-07 — passed.

## Findings

### Links behaved differently from scanned codes (checks 215 and 219, run 2026-11-07)

A code scanned with the camera app arrives in KeltKey as an `otpauth://` link. As a link it skipped the check screen: it was saved right after its prompt and opened its row on the Codes list with the after-save dialog on top, while the same code scanned in KeltKey went through the check screen. Check 219 passed against its old text, but the difference was not good UX.

**Resolved** by design M14: a link's single code now takes the scanned code's path through the check screen. Check 219 was rewritten for it and passed in the second run.

### TalkBack's focus and the spoken time left (checks 222–224, two runs on 2026-11-07)

First run:

- **222:** after the fingerprint, TalkBack's focus landed on the (i) button in the Codes list's top bar instead of the opened row.
- **223:** the closed row was read, but "N seconds left" was never read.
- **224:** on the check screen the focus landed on *Back*, so the code was read only after navigating to it. The spoken seconds were those from when TalkBack started the text, and the text before them took 4–6 s, so the number read was 4–6 s too high. The link part was not run, as its behaviour was about to change.

The countdown tones M18–M21 replaced the spoken time left; 223 was rewritten and passed in the second run, and 232–235 were added and passed. For the focus, the second run requested it only after KeltKey's window had focus again, on an explicitly focusable node:

- **222:** after the fingerprint, TalkBack's focus still landed on (i).
- **224:** the focus still landed on *Back*, for a scanned code and for a link code.

So a focus request from KeltKey after the prompt does not move TalkBack's focus on the Pixel 7. **Resolved** by design M16 and T14: KeltKey no longer requests the focus and instead announces the code, digit by digit and nothing else, with a polite live region when it appears after the prompt; TalkBack's focus stays where Android puts it. Checks 222 and 224 were rewritten for it.

### TalkBack after the prompt, third run (checks 222 and 224, 2026-11-07)

With the live-region announcement the code is spoken right after the prompt, but:

- **222:** the announcement also reads "Copy code" and "Manage code", and TalkBack's focus lands on (i), so the buttons it names are not where the focus is.
- **224:** after the automatic prompt the focus lands on *Back*; after *Show new code* it lands on the code line. "KeltKey Beta" is TalkBack's announcement of the window title on returning to KeltKey.

An investigation of TalkBack's source explains both: on returning to a window, TalkBack restores its last focus by matching the remembered node, skips the id match inside lists, and needs the node's text unchanged, which a row that just opened its code does not have; on the check screen it restores to the code card only when its focus was on the *Show new code* button before the prompt. The investigation also explains why a focus request right after the prompt is ignored (TalkBack drops it while it considers the windows unstable, about 550 ms) and why the list's announcement reads the buttons.

**Open:** where TalkBack's focus lands after the prompt, and the buttons in the list's announcement, are left to a follow-up spec, which starts from that investigation and confirms it on the device first.

### Commands in a secondary Android user (checks 213, 217 and 226, run 2026-11-07)

The tests ran in a secondary Android user. `adb shell run-as <package> …` without a user flag acted on the primary user's app data: the fault switch did not make StrongBox fail, and the edited `os_build` had no effect. With `--user <id>` after the package name, and `mkdir -p files` before the fault switch's `touch`, 213, 217 and 226 passed. The *Prerequisites* and the commands of 213, 214, 217 and 226 use this form.
