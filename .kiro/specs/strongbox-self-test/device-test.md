# StrongBox self-test, countdown on every row, TalkBack after the prompt: real-device checklist

Manual checks for the StrongBox states, the probe, the self-test and its fallback for passkeys and codes, exports, links, the check screen, the countdown on every row, TalkBack after the prompt and the *Hardware capabilities* section ([design](design.md)).

**Result:** not run yet.

**Why a device is needed.** The unit tests pin the state rules, the check flow and the time-left arithmetic. Only a device shows what its StrongBox accepts, how Keystore reports a refusal, whether a second prompt works inside a passkey registration, and what TalkBack reads and where its focus goes.

**Prerequisites.** `adb`; the build environment of `keltkey-build-env.md` for `./gradlew --no-daemon installDebug`; `oathtool`; [webauthn.io](https://webauthn.io) in Chrome; [verifyr.com's OTP check](https://www.verifyr.com/en/otp/check) for SHA-1, SHA-256 and SHA-512 test codes; a Google Authenticator export on a second phone. `<pkg>` is the debug package: `net.keltsch.keltkey.dev`, or `app.keltkey.dev` once the app ID change is in. Logs: `adb logcat -s KeltKey`. **Fault switch (T16):** `adb shell run-as <pkg> touch files/fault_strongbox_selftest` turns it on, `adb shell run-as <pkg> rm files/fault_strongbox_selftest` off. **Editing the states:** `adb shell run-as <pkg> cat shared_prefs/hardware_capabilities.xml` shows them.

**General rule:** any deviation from an *Expected* line is a defect of this change; leave the check ⬜ and record it under *Findings*. Settled decisions are not defects: a frozen *supported* state stays after a StrongBox failure (M2); an OS change keeps *supported* (M8); exports get no self-test (M12).

## Checks

- [ ] **208. Probe on a fresh install** — uninstall, `installDebug`, open KeltKey and go through the gates.
  *Expected:* a banner "Testing StrongBox support: 1 of 4" … "4 of 4" on the main tab, then no banner. The log shows `Capabilities: <KIND> unknown -> …` for all four kinds with cause `probe`. On the Pixel 7: PASSKEY, HMAC_SHA1 and HMAC_SHA256 *supported*, HMAC_SHA512 *not supported*. Settings › *Hardware capabilities* shows the same.
  **Result:**

- [ ] **209. No probe keys left** — after 208, force-stop and open KeltKey.
  *Expected:* `TOTP: cleanup removed 0 aliases`; no probe runs (no banner, no `Capabilities:` line).

- [ ] **210. How the SHA-512 refusal is reported** — in the log of 208, read the probe's line for HMAC_SHA512.
  *Expected:* the exception class, its `numericErrorCode` and `transient=false`; the state *not supported*. Record the class and code. If `transient=true`, record it as a finding: the design needs a rule for it (design §13).
  **Result:**

- [ ] **211. Passkey in StrongBox** — register on webauthn.io with *Save another way → KeltKey Beta*.
  *Expected:* one prompt; the passkey shows *StrongBox*; the log shows the self-test passing and no state change (already *supported*).

- [ ] **212. Retest** — in Settings, tap *Retest*; with TalkBack on, focus the button first.
  *Expected:* TalkBack reads "Test StrongBox support again". After the tap all four rows read *Testing…* or *Not tested yet*, the button is disabled, the banner appears, and the states return as in 208. No passkey or code changes. German: the button reads *Neu testen*.

- [ ] **213. Passkey fallback inside one registration** — turn the fault switch on; register a new passkey on webauthn.io.
  *Expected:* after the first prompt, a second prompt whose description says that StrongBox failed and to confirm again for the TEE; after it the registration completes, and the passkey shows *TEE*. Log: a WARN that StrongBox failed for supported PASSKEY with the state kept. Turn the switch off; the next passkey goes to StrongBox again.

- [ ] **214. Cancel the second passkey prompt** — fault switch on; register; cancel the second prompt.
  *Expected:* the registration ends as any cancelled registration; no passkey is listed; nothing is left in Keystore (the next start logs no orphan). Turn the switch off.

- [ ] **215. Scanned SHA-256 code in StrongBox** — scan a SHA-256 code from verifyr.com.
  *Expected:* a progress indicator, the check screen, one prompt, the code equals `oathtool`'s; no StrongBox line; *Confirm* and *Cancel* only. *Confirm* saves it; its pill reads *StrongBox*.

- [ ] **216. SHA-512 code goes to the TEE directly** — scan a SHA-512 code.
  *Expected:* one prompt, no StrongBox line, a correct code; after *Confirm* the pill reads *TEE*. The log shows no StrongBox import attempt.

- [ ] **217. Code fallback** — fault switch on; scan a SHA-256 code.
  *Expected:* after the first prompt no code; the line "StrongBox failed for this key. Confirm again …" and a second prompt with the same description; then a correct code from the TEE key. *Confirm* saves it with *TEE*. The state stays *supported* (WARN). Turn the switch off.

- [ ] **218. Cancel, back and the secret's lifetime** — (a) scan a code, cancel the prompt, tap *Cancel*; (b) scan, cancel the prompt, press Home, return; (c) scan, confirm with the screen-lock PIN instead of the fingerprint; (d) scan, let the code show, switch to the browser and back.
  *Expected:* (a) nothing saved, back on the list. (b) the check screen is gone, nothing saved. (c) the code shows after the PIN, as with a fingerprint. (d) the check screen with the code (or *Show new code*) is still there.

- [ ] **219. Link code** — open an `otpauth://` link to a SHA-1 code from verifyr.com; then open it again and cancel the prompt.
  *Expected:* a progress indicator, one prompt, then the Codes list with the new row open, its code equal to `oathtool`'s, its countdown and copy control, and on top the after-save dialog with *Keep a backup* and, if the code has an icon offer, the icon questions. After *OK* the row is still open until it expires. The cancelled second attempt shows "The code was not saved. Open the link again to add it." and adds nothing.

- [ ] **220. Export by state** — import a Google Authenticator export (SHA-1 accounts) with the camera; then tap *Retest* and import another export part at once.
  *Expected:* the entries are saved without a prompt and show *StrongBox* (SHA-1 *supported*). After *Retest*, the result shows "Waiting for the StrongBox test…" until the probe is done, then the report. If the probe finished first, the waiting text is not producible: record that.

- [ ] **221. Countdown on every row** — with several codes, one in the trash and one broken (remove and set the screen lock with a code whose key is gone, or keep a broken one from earlier checks), look at the list; open one row.
  *Expected:* every row with a key has a moving muted bar, also the trashed one; rows with the same period move together and restart at each step end; the broken row has none. The open row's bar has today's colour.

- [ ] **222. TalkBack after the prompt** — TalkBack on; double-tap a closed row; confirm; wait until the code expires.
  *Expected:* the focus lands on the opened row, which reads the code digit by digit, then "N seconds left", then the name; the next swipe reaches *Copy code*. Nothing is said on expiry. Record whether focus landed without a swipe.

- [ ] **223. TalkBack on a closed row** — TalkBack on; focus a closed row and wait 5 s.
  *Expected:* it reads its content and then "N seconds left" last, once; it does not read again while the seconds change. If it re-reads every second, record it as a finding (T14 fallback).

- [ ] **224. TalkBack on the check screen and the dialog** — TalkBack on; scan a code; confirm; then open a link code and confirm.
  *Expected:* on the check screen the focus lands on the code, read as in 222. For the link, the focus is in the after-save dialog first; after *OK* it is on the new row.

- [ ] **225. Hardware capabilities section** — open Settings with TOTP codes on, then off.
  *Expected:* the sections *Passkey provider*, *Attestation*, *TOTP codes*, *Start view*, *Hardware capabilities*, no *Key storage for codes*. The last one lists *Passkeys*, *Codes (SHA-1)*, *Codes (SHA-256)*, *Codes (SHA-512)* with their states and *Retest*, all enabled in both cases; its header expands the explanation.

- [ ] **226. OS change** — edit `os_build` in `hardware_capabilities.xml` to another value with `run-as`, force-stop, open KeltKey.
  *Expected:* `Capabilities: OS changed; HMAC_SHA512 not supported -> unknown` (and no line for the *supported* kinds); the banner shows one kind; HMAC_SHA512 ends *not supported* again.

- [ ] **227. Update over the previous build** — only while both builds have the same package, i.e. before the app ID change; otherwise record it as not producible. On a phone with the build of `main` before this change, with passkeys and codes and SHA-256 set to *TEE* in *Key storage for codes*, `adb install -r` this build.
  *Expected:* every passkey and code still works; Settings shows *Hardware capabilities* instead of *Key storage for codes*; the probe runs once; `shared_prefs/totp_settings.xml` no longer has `sb_` keys and `keystore_prefs.xml` no `strongbox_disabled`.

## Findings

None yet.
