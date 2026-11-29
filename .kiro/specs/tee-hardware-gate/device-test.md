# TEE hardware gate: device checklist

Checks of the TEE gate, its bypass file and the provider's refusal ([design](design.md)). They are `TESTS.md` checks
**299–304**. Checks 299–302 run on emulators in GitHub Actions (design T11). Checks 303–304 need the maintainer's
Pixel 7.

**Result:** 299–302 passed on emulators in CI (Google Play x86_64 images, profile pixel_6, API 34 / Android 14
`UE1A.230829.036.A4` with Chrome 113, and API 37 / Android 17 `CE2A.260420.051.A2` with Chrome 145), emulator-checks
run [46083305851](https://github.com/jkeltsc/keltkey-android/actions/runs/46083305851) from 2026-11-27 23:35 to
2026-11-28 00:04 UTC, on the throwaway branch `scratch/tee-gate-emulator-checks`, head `271efb3`. That head merges
`small-fixes` at `b4c871f` into the branch; the only changes from `b4c871f` are the workflow file and its scripts
(`.github/workflows/emulator-checks.yml`, `.github/emulator/tee-checks.sh`, `.github/emulator/ui.py`). The branch is
left on origin for the maintainer to delete. That run built, with the dev keystore as `build-apk.yml` builds them:

- D: `app.keltkey.dev-logging.apk`, `app.keltkey.dev`, "KeltKey Dev", versionCode 2, debuggable, 43,604,298 bytes.
- N: `app.keltkey.dev-nolog.apk`, the same package and name, not debuggable (`adb shell run-as app.keltkey.dev true`
  → "run-as: package not debuggable: app.keltkey.dev"), 7,858,789 bytes.
- Both badgings list `uses-feature: name='android.hardware.hardware_keystore'`. Both emulator images report
  `android.hardware.hardware_keystore` (version 300 on API 34, 400 on API 37), and `adb install` installed both
  builds.

Earlier runs of the same app code: run
[46078968398](https://github.com/jkeltsc/keltkey-android/actions/runs/46078968398) (head `2dede2d`, built from
`829a694`) passed 299–302 with the same results. Run
[46075574218](https://github.com/jkeltsc/keltkey-android/actions/runs/46075574218) (head `27f2022`) passed 299–301 on
both images and failed 302 on API 37 on the harness only. Chrome had kept the earlier usernames in the webauthn.io
field, so the typed name grew past webauthn.io's 64 characters. The flow also tapped the launcher icon of KeltKey Dev
after Chrome had left. The fix changed only the script.

Checks 303–304 passed on the maintainer's Pixel 7 on 2026-11-28, with D of pull request #5's CI build (`efb7b9e`).

**Prerequisites.**

- **Emulators:** Google Play x86_64 system images of API 34 (Android 14) and API 37 (Android 17), profile pixel_6,
  in a throwaway workflow on `scratch/tee-gate-emulator-checks` (design §13.3). The checks first run without a screen
  lock where they say so; otherwise a PIN is set (`adb shell locksettings set-pin 1111`).
- **APKs** from the same run, built with the dev keystore as `build-apk.yml` builds them:
  - **D**: the dev build with logging, `app.keltkey.dev-logging.apk` (debuggable).
  - **N**: the dev build without logging, `app.keltkey.dev-nolog.apk` (not debuggable; `run-as` fails).

  Both are `app.keltkey.dev`. Install the one a check names, after `adb uninstall app.keltkey.dev`, unless the check
  says otherwise.
- **The bypass file:** `F=/sdcard/Android/data/app.keltkey.dev/files/bypass_tee_gate`.
  - Set it with `adb shell "mkdir -p /sdcard/Android/data/app.keltkey.dev/files && touch $F"`.
  - Remove it with `adb shell rm $F`.
  - "Start" means `adb shell am force-stop app.keltkey.dev`, then
    `adb shell am start -W -n app.keltkey.dev/app.keltkey.ui.MainActivity`.
- **Log:** clear it with `adb logcat -c` before each start. Read KeltKey's process with
  `adb logcat --pid=$(adb shell pidof app.keltkey.dev)`. Log lines exist only with D.
- **Screens** are read from the accessibility tree (`uiautomator dump`) and recorded as screenshots.

## Emulator checks (GitHub Actions)

- [x] **299 — The gate on the emulator.** Without the bypass file and without a screen lock, install D and start it.
  **Expected:**
  - The first screen is the TEE gate, not the screen-lock gate: the logo, the app name, and the red card "TEE not
    available" with the paragraphs "KeltKey needs this phone's trusted execution environment (TEE) …" and "KeltKey
    runs the test again the next time it starts …". It may briefly show the progress line "Testing this phone's
    trusted execution environment (TEE)…" first.
  - The tree has no button, no clickable link, no Info button and no top bar.
  - Back leaves the app.
  - D's log holds `Probe: TEE PASSKEY FAILED_FINAL (software key, level=0)` and `TeeGate: the TEE test failed for
    PASSKEY; the gate is closed until the next start`, and no `Probe: TEE HMAC_…` line (the run stops at the first
    failure). The StrongBox phase still ran: `Capabilities: PASSKEY unknown -> not supported (probe)`.

  Set a screen lock and start D again. **Expected:** the TEE gate again, and the TEE test lines again (a new process
  tests again).

  Remove the screen lock (`adb shell locksettings clear --old 1111`), uninstall D, install N and start it.
  **Expected:** the same screens as D's first start. (N writes no log lines.)

  **Result:** passed 2026-11-27 (API 34 and API 37, run 46083305851).
  - D without a screen lock (`CredentialType: NONE`), D with the PIN, and N without a screen lock each showed the TEE
    gate as the first screen. The app's nodes held exactly four texts: "KeltKey Dev", "TEE not available", "KeltKey
    needs this phone's trusted execution environment (TEE) …" and "KeltKey runs the test again the next time it starts
    …". The tree had no clickable, long-clickable or checkable node of the app, and no Info button. The dumps, taken
    once the gate showed, never caught the progress line.
  - Back brought the launcher (`NexusLauncherActivity`) to the front each time.
  - D's first start (API 34 pid 5456, API 37 pid 3719) logged `Probe: TEE PASSKEY FAILED_FINAL (software key,
    level=0)`, then `TeeGate: the TEE test failed for PASSKEY; the gate is closed until the next start`, then
    `Capabilities: PASSKEY unknown -> not supported (probe)` and the same for the three HMAC kinds. It logged no
    `Probe: TEE HMAC_…` line.
  - D's start with the PIN (a new process: API 34 pid 5927, API 37 pid 4742) logged both TEE lines again.
  - N wrote no `KeltKey` line.
  - Outside the check, on API 34 only: D's starts log the warning `MainActivity: provider status check failed`, with
    a NullPointerException from `CredentialManager.isEnabledCredentialProviderService` (15 times over the run). The
    app catches it, and the screens were as expected.
- [x] **300 — The bypass file skips the gate, and nothing is remembered.** With D, and then with N, each freshly
  installed, with a screen lock:
  1. Set the bypass file before the first start, then start. **Expected:** the Welcome page, not the TEE gate. D's
     log holds `TeeGate: bypass file found; the TEE gate is skipped`.
  2. Remove the file, then start. **Expected:** the TEE gate.
  3. Set the file again (`touch`, now in the directory the app created), then start. **Expected:** the Welcome page.

  **Result:** passed 2026-11-27 (API 34 and API 37, run 46083305851).
  - `adb shell` set the file before the first start with mode `-rw-rw----`, owner 2000 (shell), group 1078
    (`ext_data_rw`).
  - For D and for N, step 1 opened the Welcome page, with the tagline "KeltKey is a FIDO2 security key and TOTP
    authenticator for Android. …" and no gate. Step 2 (after `adb shell rm`) showed the TEE gate with the same four
    texts and no clickable node as in 299. Step 3 (`touch` alone) opened the Welcome page again.
  - D logged `TeeGate: bypass file found; the TEE gate is skipped` in steps 1 and 3, and not in step 2.
- [x] **301 — Software keys stay refused with the bypass file** (check 289 with the bypass file). With N, then D for
  the log, with the bypass file set and a screen lock with an enrolled fingerprint:
  - Accept the Welcome page and pass the setup step.
  - *Add code* › *Use text instead* with a test key. **Expected:** refused with "This code's key could only be stored
    outside the phone's StrongBox and TEE, so KeltKey rejected it.", and no code added.
  - On API 37 only: register on webauthn.io in Chrome with *Save another way → KeltKey Dev*. **Expected:** refused
    with "The passkey's key could only be stored outside the phone's StrongBox and TEE, so KeltKey rejected it.", and
    no passkey created.
  - D's log holds `refusing key that is not in secure hardware (level=0)` for each refusal.

  **Result:** passed 2026-11-27 (API 34 and API 37, run 46083305851). The screen lock was the PIN only: no
  fingerprint was enrolled, as in release-without-logging check 296's run. The refusals do not depend on one, because
  the keys are software keys either way.
  - N and D, each freshly installed with the bypass file set: the Welcome page was accepted. The setup step passed
    through *Continue* on API 34 and through the provider setting on API 37.
  - *Use text instead* with a test key was refused with "This code's key could only be stored outside the phone's
    StrongBox and TEE, so KeltKey rejected it.", and the list still read "No codes yet. Tap + to add one.".
  - On API 37 the webauthn.io registration through *KeltKey Dev* was refused with "The passkey's key could only be
    stored outside the phone's StrongBox and TEE, so KeltKey rejected it." (N and D).
  - D's log holds `TotpKeyStore: refusing key that is not in secure hardware (level=0)` on both images, and on API 37
    also `HardwareKeyStore: refusing key that is not in secure hardware (level=0)`. N wrote no `KeltKey` line.
- [x] **302 — The provider refuses while the gate is closed** (API 37 only; API 34's Chrome 113 does not offer
  KeltKey, check 289). With D:
  1. With the bypass file and a screen lock, accept the Welcome page and turn KeltKey Dev on under *Settings ›
     Passwords, passkeys & accounts*.
  2. Remove the bypass file and force-stop KeltKey. Do not open it.
  3. On webauthn.io in Chrome, register and choose KeltKey Dev. **Expected:** KeltKey's progress indicator, then
     KeltKey's error dialog "This phone's trusted execution environment (TEE) did not pass KeltKey's test, so KeltKey
     cannot create or use passkeys on this phone. Open KeltKey for details." with *OK*, and no passkey. D's log holds
     `Probe: TEE PASSKEY FAILED_FINAL (software key, level=0)`, `TeeGate: the TEE test failed for PASSKEY; the gate
     is closed until the next start` and `CreatePasskeyActivity: TeeUnavailable: TEE gate closed`.

     If the sheet offers no KeltKey Dev entry and D's log holds `Service: TEE gate closed; no create entry`, the TEE
     test had already failed before this create query (an earlier query started KeltKey's process), so this run did
     not reach the selection phase. Then force-stop KeltKey with the webauthn.io page already
     loaded and the username already filled in, and press *Register* right away. Record which attempt showed the
     dialog.

     After the dialog is dismissed, record `adb shell pidof app.keltkey.dev` as P3.
  4. Record `adb shell pidof app.keltkey.dev` just before registering, then register again. **Expected:** if it
     equals P3, the system sheet offers no KeltKey Dev entry, and D's log holds `Service: TEE gate closed; no create
     entry`. If it is empty or differs from P3 (Android ended the process), step 3's result again.
  5. Open KeltKey. **Expected:** the TEE gate.

  **Result:** passed 2026-11-28 (00:01 UTC) on API 37 (run 46083305851), with D after check 301 (Welcome accepted,
  KeltKey Dev the only and primary provider). API 34: not producible (Chrome 113 does not offer KeltKey).
  - Step 3, first attempt: a query of the page started KeltKey's process (pid 10595) before *Register*. Its
    TEE test failed, and the create query got `Service: TEE gate closed; no create entry`. The system sheet showed
    only "Create passkey on another device?".
  - Step 3, second attempt: KeltKey was force-stopped with the page loaded and the username filled in, and *Register*
    was pressed right away. A query of the page had started pid 11039 before the force-stop, and its TEE test failed
    too. The create query started pid 11232, the sheet offered KeltKey Dev, and choosing it showed KeltKey's dialog
    "This phone's trusted execution environment (TEE) did not pass KeltKey's test, so KeltKey cannot create or use
    passkeys on this phone. Open KeltKey for details." with *OK*. Pid 11232 logged `Probe: TEE PASSKEY
    FAILED_FINAL (software key, level=0)`, `TeeGate: the TEE test failed for PASSKEY; the gate is closed until the
    next start` and `CreatePasskeyActivity: TeeUnavailable: TEE gate closed`, and no `refusing key` line, so no
    passkey was created. P3 = 11232.
  - Step 4: the pid before *Register* was 11232, equal to P3. The system sheet offered no KeltKey Dev entry, only
    "Create passkey on another device?". The log holds `Service: TEE gate closed; no create entry`, and also
    `Service: TEE gate closed; no sign-in entries` from a sign-in query of the page.
  - Step 5: opening KeltKey (still pid 11232) showed the TEE gate, with the same four texts and no clickable node as
    in 299.

## Real-phone checks (maintainer, Pixel 7)

- [x] **303 — The gate never shows on a working phone.** Use D of a CI run of the branch.
  1. `adb install -r` D over the installed developer build, which holds passkeys and codes. Do not open KeltKey.
  2. Clear the log. Sign in to webauthn.io with an existing KeltKey passkey from the system sheet. **Expected:**
     sign-in works, after at most a short progress indicator. The log holds `Capabilities: TEE PASSKEY passed
     (probe)`, `… HMAC_SHA1 …`, `… HMAC_SHA256 …` and `… HMAC_SHA512 passed (probe)`, and no `TeeGate:` line.
  3. Open KeltKey. **Expected:** the start view at once; no TEE gate and no progress line. A code still shows after
     its confirmation.
  4. For a fresh installation, build and install a key-less build of the same commit locally with
     `./gradlew installDev` without the `KELTKEY_DEV_*` variables (`TECHNICAL.md` *Emulator* step 3). It installs as
     a separate app "KeltKey ‹khash7›" and holds no keys. Start it. **Expected:** at most a short progress line "Testing this
     phone's trusted execution environment (TEE)…", then the Welcome page, never the red card. Uninstall it
     afterwards.

  **Result:** passed 2026-11-28 on the maintainer's Pixel 7, with D of pull request #5's CI build (`efb7b9e`). The short progress line of step 4 did not become visible between the splash screen and the Welcome page.
- [x] **304 — A TEE success is persisted.** With D after check 303:
  1. Force-stop, clear the log and start KeltKey. **Expected:** no `Probe: TEE` line and no progress line.
  2. Settings › *Hardware capabilities* › *Retest*. **Expected:** StrongBox probe lines (`Probe: PASSKEY …`) and no
     `Probe: TEE` line.
  3. Restart the phone and start KeltKey. **Expected:** no `Probe: TEE` line and no gate.
  4. If an Android update is installed before this check is closed: after it, the same as step 3.

  **Result:** passed 2026-11-28 on the maintainer's Pixel 7, with D after check 303. The log of steps 1–3 holds no `Probe: TEE` line: step 1 (process 28203) only the probe line and `TOTP: cleanup removed 0 aliases`; *Retest* in step 2 set the four StrongBox states to unknown and the probe tested them again (`PASSKEY`, `HMAC_SHA1`, `HMAC_SHA256` passed; `HMAC_SHA512 FAILED_FINAL`, code 12, not supported as before); after the phone restart in step 3 (process 28494) again only the probe line and the cleanup line. No gate was shown. No Android update was installed before the check was closed, so step 4 did not apply.
