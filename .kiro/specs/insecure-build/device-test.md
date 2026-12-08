# The insecure test build: device checklist

Checks of the insecure build and of the dev build without the bypass file ([design](design.md)). They are
`TESTS.md` checks **404–413**. Checks 404–411 run on emulators, checks 412–413 on the maintainer's phone. Results
are recorded with each check and in `TESTS.md`.

**Result:** 404 and 406–411 passed on emulators in CI on 2026-12-08 ([run 48019143514](https://github.com/keltauth/keltkey-android/actions/runs/48019143514)); 405 is partly verified, with two points left to the maintainer; 412 and 413 passed on the maintainer's Pixel 7 (Android 17) on 2026-12-07.

**Prerequisites.**

- **Emulators:** Google Play x86_64 system images of API 34 (Android 14) and API 37 (Android 17), profile pixel_6. A
  PIN is set (`adb shell locksettings set-pin 1111`) and, where a check needs biometrics, a fingerprint enrolled
  (`adb -e emu finger touch 1` for each touch). Passkey steps run on API 37 only, because API 34's Chrome 113 does not
  offer KeltKey (check 289).
- **APKs** of one commit:
  - **I**: the insecure build: the CI artifact `keltkey-dev-insecure-apk` of a manual run with *INSECURE*, signed
    with the dev key (`‹APPLICATION_ID›.dev.insecure`, "Insecure KeltKey"), or a key-less build
    (`localhost.keltkey.k‹khash7›.insecure`, "Insecure KeltKey ‹khash7›"). ‹pkg› below is its package.
  - **D**: the dev build with logging, `app.keltkey.dev-logging.apk`; **N**: the dev build without logging,
    `app.keltkey.dev-nolog.apk`.
- "Start" means `adb shell am force-stop ‹pkg›`, then `adb shell am start -W -n ‹pkg›/app.keltkey.ui.MainActivity`.
- **Log:** `adb logcat -c` before each start; read the app's process with `adb logcat --pid=$(adb shell pidof ‹pkg›)`.
- **Screens** are read from the accessibility tree (`uiautomator dump`) and recorded as screenshots.

## Emulator checks

- [x] **404 — The insecure build installs as its own app.** Install D, then I. **Expected:**
  - Both are installed side by side (`adb shell pm list packages | grep keltkey` lists `app.keltkey.dev` and ‹pkg›);
    the launcher shows "KeltKey Dev" with the logo on white and the name of I, which starts with "Insecure", with the
    logo on a red disc.
  - `aapt2 dump badging` of I shows ‹pkg›, its label and `application-debuggable`; `adb shell run-as ‹pkg› true`
    succeeds.
  - I's *KeltKey* tab shows "System log: with diagnostic messages (version for testing and troubleshooting)" and the
    privacy-policy section holds only the stub paragraphs; the log holds `PolicyAccess: stub (NO_LIST)`.

  **Result:** ✅ 2026-12-08 — passed (emulators in CI, API 34 and 37, [run 48019143514](https://github.com/keltauth/keltkey-android/actions/runs/48019143514)); see `TESTS.md` 404.

- [ ] **405 — The notice at every start.** Start I. **Expected:**
  - The first screen is the red notice: the screen between the status bar and the navigation bar in the theme's
    error red (the bars themselves may keep the app's usual colours); a crossed-out padlock; the heading "TEST
    VERSION without hardware key protection"; the paragraphs "This version of KeltKey is for tests only. …" and "Its
    passkeys have the all-zero AAGUID …"; one button "Continue". There is no TEE gate and no progress line "Testing
    this phone's trusted execution environment (TEE)…". The status-bar icons are readable, as on every other screen.
  - TalkBack (or the accessibility tree) reads the heading as a heading, then the paragraphs, then the button.
  - Back leaves the app; starting it from the launcher while its process lives shows the notice again, because it
    was not dismissed.
  - *Continue* opens the Welcome page (first start) and logs `InsecureNotice: dismissed for this process`. A
    rotation afterwards does not bring the notice back; leaving with Home and returning does not either.
  - After `adb shell am force-stop ‹pkg›` and a start, the notice shows again.
  - The same in dark mode, with the dark theme's error red, and after switching the mode while the notice shows.
  - The same on API 34 and on API 37.

  **Result:** ◩ 2026-12-08 — partly verified (emulators in CI, API 34 and 37, [run 48019143514](https://github.com/keltauth/keltkey-android/actions/runs/48019143514)): everything passed except two points left to the maintainer: whether TalkBack reads the heading as a heading, and whether the status-bar icons are readable over the notice. See `TESTS.md` 405.

- [x] **406 — A passkey in software.** On API 37, with I set up and turned on as a passkey service: register on
  webauthn.io through "Insecure KeltKey", then sign in with it. **Expected:**
  - Registration and sign-in succeed after the biometric prompt.
  - The log holds `HardwareKeyStore: accepting a key outside secure hardware (level=0, auth in secure hardware=false);
    insecure build` and `Authenticator: registered … (SOFTWARE)`.
  - The passkey's detail screen shows the level pill "Software" with a red crossed-out padlock before the label.
    Tapping it opens the explanation "Software" with the text "This passkey's key is kept in software, outside this
    phone's StrongBox and TEE, …"; TalkBack reads the pill as "Software. Tap to learn what this means."
  - A second sign-in increases the sign counter.
  - In the passkey list and in the passkey's detail header, the passkey (webauthn.io has no stored favicon yet)
    shows KeltKey's logo on a red disc, in light and dark mode. Check 412 shows the white disc of the dev build on a
    phone.

  **Result:** ✅ 2026-12-08 — passed (emulator in CI, API 37, [run 48019143514](https://github.com/keltauth/keltkey-android/actions/runs/48019143514)); see `TESTS.md` 406.

- [x] **407 — The all-zero AAGUID, and no attestation for a software key.** On API 37 with I, with *Send attestation
  when a site asks for it* on, register on webauthn.io with attestation **direct**, and once with **none**.
  **Expected:**
  - Both registrations answer the format `none`; the AAGUID in the response the site shows (webauthn.io's
    registration details, or another site that shows the attested credential data) is
    `00000000-0000-0000-0000-000000000000`.
  - For **direct**, the log holds `Authenticator: android-key unavailable (‹reason›) for webauthn.io; answering none`
    with ‹reason› any `AttestationFallback` (on Google Play images usually `SOFTWARE_ATTESTATION`; record which
    one), and
    `decision=RP_REQUESTED, attestation=none`; for **none**, `decision=NONE_REQUESTED, attestation=none`. Both have
    `tag=NONE`, and neither passkey shows the *Attested* pill.
  - Settings shows *Send attestation when a site asks for it* as in the dev build.

  **Result:** ✅ 2026-12-08 — passed (emulator in CI, API 37, [run 48019143514](https://github.com/keltauth/keltkey-android/actions/runs/48019143514)); see `TESTS.md` 407.

- [x] **408 — A TOTP code in software.** On API 34 and API 37 with I: *Add code* › *Use text instead* with the test
  key `JBSWY3DPEHPK3PXP` (SHA-1, 6 digits, 30 s), confirm, then open the code. **Expected:**
  - The code is saved; the log holds `TotpKeyStore: accepting a key outside secure hardware (level=0, …); insecure
    build` at WARN, followed by `TOTP: imported … into SOFTWARE` at INFO.
  - After the prompt, the shown code equals `oathtool --totp -b JBSWY3DPEHPK3PXP` for the same time step.
  - The code's detail screen shows the level pill "Software" with the red crossed-out padlock; tapping it opens the
    explanation "This code's key is kept in software, …".

  **Result:** ✅ 2026-12-08 — passed (emulators in CI, API 34 and 37, [run 48019143514](https://github.com/keltauth/keltkey-android/actions/runs/48019143514)); see `TESTS.md` 408.

- [x] **409 — "Software" in Hardware capabilities.** With I on API 37, after the probe has finished, open Settings ›
  *Hardware capabilities*. **Expected:**
  - All four rows (Passkeys, Codes (SHA-1), Codes (SHA-256), Codes (SHA-512)) show the red crossed-out padlock and
    "Software"; no row shows "TEE".
  - The log holds one `Probe: TEE … FAILED_FINAL (software key, level=0)` line for each of the four kinds (the
    insecure build does not stop at the first failure) and four `TeeGate: the TEE test failed for ‹kind›; the
    insecure build tests on` lines.
  - The rows have no tap action. *Retest* runs and the rows show "Software" again.

  **Result:** ✅ 2026-12-08 — passed (emulators in CI, API 34 and 37, [run 48019143514](https://github.com/keltauth/keltkey-android/actions/runs/48019143514)); see `TESTS.md` 409.

- [x] **410 — No way around the gate in the dev builds.** Install D, create
  `/sdcard/Android/data/app.keltkey.dev/files/bypass_tee_gate` with `adb shell "mkdir -p … && touch …"`, and start D;
  then the same with N. **Expected:** both show the TEE gate as the first screen, exactly as check 299 describes; D's
  log holds no line with "bypass". (In `TESTS.md` the short form says "a file of the former bypass file's name".)

  **Result:** ✅ 2026-12-08 — passed (emulators in CI, API 34 and 37, [run 48019143514](https://github.com/keltauth/keltkey-android/actions/runs/48019143514)); see `TESTS.md` 410.

- [x] **411 — German and right to left.** With I in `de-DE`: the notice reads „TESTVERSION ohne Hardware-Schutz der
  Schlüssel“, its button „Weiter“, the level pill of a software passkey „Software“, and its explanation „Der
  Schlüssel dieses Passkeys liegt in Software, …“. With I in `ar`: the notice is mirrored (the padlock and the texts
  start on the right, the button follows the text) and its texts are Arabic.

  **Result:** ✅ 2026-12-08 — passed (emulators in CI, API 34 and 37, [run 48019143514](https://github.com/keltauth/keltkey-android/actions/runs/48019143514)); see `TESTS.md` 411.

## Phone checks (maintainer)

- [x] **412 — The dev build keeps its real behaviour.** On the maintainer's Pixel 7 with D of the pull request's CI
  build, with *Send attestation when a site asks for it* turned on in Settings: register on webauthn.io with
  attestation **direct**. **Expected:** the format is `android-key`, the AAGUID
  is `a3b129e7-c506-4636-93af-f263c305f1dd`, the level pill is "StrongBox" (or "TEE"), no notice shows, and
  *Hardware capabilities* shows "StrongBox" or "TEE" in every row, never "Software". The launcher icon of D is the
  logo on white, and a passkey without a stored favicon shows the logo on a white disc in the list.

  **Result:** ✅ 2026-12-07 — passed on the maintainer's Pixel 7 (Android 17); see `TESTS.md` 412.

- [x] **413 — The insecure build on a working phone.** On the same phone, install I (the CI artifact) next to D.
  **Expected:**
  - The notice shows at every start; D's passkeys and codes do not appear in I, and I's do not appear in D.
  - A passkey of I has the level pill "StrongBox" (or "TEE") and the AAGUID `00000000-0000-0000-0000-000000000000`;
    with *Send attestation when a site asks for it* turned on in I's Settings and attestation **direct**, its
    format is `android-key` with the phone's chain, and it shows the *Attested* pill.
  - *Hardware capabilities* shows "StrongBox" or "TEE", as D does.
  - The passkey sheet names "Insecure KeltKey" for I's entries.
  - A later CI artifact of I installs over the first with `adb install -r` and keeps its passkeys (the same dev key).

  **Result:** ✅ 2026-12-07 — passed on the maintainer's Pixel 7 (Android 17); see `TESTS.md` 413.
