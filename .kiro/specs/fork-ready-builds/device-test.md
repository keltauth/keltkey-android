# Fork-ready builds: device checklist

Manual checks of key-less builds, the new policy texts and the refusal of software keys, on an emulator and on the
maintainer's Android 17 phone ([design](design.md)). They are `TESTS.md` checks **288–292**.

**Result:** 5 of 5 passed on 2026-11-24: 290 on the maintainer's Android 17 phone (A installed over the previous
beta), with every part also on the emulators; the others on emulators in CI (Google Play x86_64 images, API 34 / Android 14 and API 37 /
Android 17; emulator-checks run 45462117146 on the throwaway branch `scratch/fork-ready-emulator-checks`, and run
45456651511 for 289 (a)): 288, 289 and 292, and 291 in the re-run after the fix `df4578e` (emulator-checks run
45475960496 on the throwaway branch `scratch/fork-ready-291-rerun`). K and K2 were built in those runs with `GITHUB_ACTIONS` cleared for their Gradle steps,
so their build line reads "local"; A was built there with the dev keystore and the repository variables.

**Prerequisites.**

- **Emulator:** an Android Virtual Device with a *Google Play* x86_64 system image of API 34 or newer, with a screen
  lock and an enrolled fingerprint (`adb -e emu finger touch 1`), as in `TECHNICAL.md` *Emulator*.
- **Phone:** the maintainer's Android 17 device.
- APKs:
  - **A** — the `keltkey-dev-apk` artifact of a push or manual CI run of the implementation branch (listed,
    `app.keltkey.dev`).
  - **K** — a local key-less build (`./gradlew installDebug` without the `KELTKEY_DEV_*` variables).
  - **K2** — a second key-less build with another `ANDROID_USER_HOME`, so another default debug key.
- Keep `adb logcat -s KeltKey` running. Set the app language with
  `adb shell cmd locale set-app-locales <package> --locales <tag>`; `en-US` unless a check says otherwise.
- "The section" means: Info page, *KeltKey* tab, *Legal*, expand *Privacy policy*.

- [x] **288 — Key-less build.** On the emulator, install K. **Expected:** the launcher shows "KeltKey ‹khash7›";
  `adb shell pm list packages | grep keltkey` shows `localhost.keltkey.k‹khash7›`, with the same ‹khash7›. The build
  line reads "Build: local, key ‹khash7›". The section holds exactly three paragraphs: "KeltKey is open source, so
  anyone can change it and build their own version.", "KeltKey shows its privacy policy only in versions signed by a
  developer it recognizes. This version is not, so please ask whoever gave it to you for their privacy policy.",
  "If you built it yourself: check that the privacy policy matches your code and adjust it if needed, set your
  developer details, then add your signing certificate to app/signing-certificates. See FORKING.md." No notice, no
  *Show German version*, nothing tappable. With `de-DE`: „KeltKey ist Open Source: Jeder kann den Code ändern und
  eigene Versionen der App bauen.“, „KeltKey zeigt die Datenschutzerklärung nur in Versionen, die von einem
  Entwickler signiert sind, den KeltKey kennt. Bei dieser Version ist das nicht der Fall. Bitte frag die Person oder
  Stelle, von der du sie hast, nach ihrer Datenschutzerklärung.“ and the German developer paragraph; the build line
  reads „Build: lokal, Schlüssel ‹khash7›“. Logcat: `PolicyAccess: stub (NO_LIST)`. **Result:** passed 2026-11-24 (emulator in CI, API 34 and API 37, run
  45462117146; K built in that run with `GITHUB_ACTIONS` cleared): `adb install` printed `Success`; the app drawer shows
  "KeltKey 8092730" and `pm list packages | grep keltkey` `package:localhost.keltkey.k8092730`; the build line reads
  "Build: local, key 8092730", in `de-DE` „Build: lokal, Schlüssel 8092730“; the section holds exactly the three English
  paragraphs, in `de-DE` the three German ones, no node in it is clickable; logcat `PolicyAccess: stub (NO_LIST)`.
- [x] **289 — Software keys are refused.** With K on the emulator, KeltKey turned on as a passkey provider: (a) in
  Chrome on webauthn.io, register a passkey and choose KeltKey; (b) in KeltKey, add a TOTP code by entering a key.
  **Expected:** (a) KeltKey shows "The passkey's key could only be stored outside the phone's StrongBox and TEE, so
  KeltKey rejected it." and no passkey is created; (b) "This code's key could only be stored outside the phone's
  StrongBox and TEE, so KeltKey rejected it." and no code is added. Logcat: `refusing key that is not in secure
  hardware (level=0)` for each. **Result:** passed 2026-11-24 (emulator in CI, K). (b) on API 34 and API 37 (run
  45462117146): *Add code* › *Use text instead*, key, issuer and username entered, *Continue*: the dialog "This code's
  key could only be stored outside the phone's StrongBox and TEE, so KeltKey rejected it.", logcat `TotpKeyStore:
  refusing key that is not in secure hardware (level=0)`, the Codes list still "No codes yet. Tap + to add one.". (a) on
  API 37 (run 45456651511, Chrome 145.0.7632.218, KeltKey turned on through the secure setting `credential_service`):
  *Register* on webauthn.io opened the sheet "Create passkey to sign in to webauthn.io?" with KeltKey's entry;
  *Continue* showed "The passkey's key could only be stored outside the phone's StrongBox and TEE, so KeltKey rejected
  it.", logcat `HardwareKeyStore: refusing key that is not in secure hardware (level=0)`, the Passkeys list still "No
  passkeys yet. …". (a) cannot be exercised on API 34: its Chrome 113.0.5672.136 shows its own sheet "Choose a device
  for your passkey", which offers only "Use another device" and "More options", never KeltKey. Neither part can be run
  on the phone, whose StrongBox and TEE store the keys.
- [x] **290 — Listed beta.** On the phone, install A. **Expected:** "KeltKey Beta"; the build line as before
  (signed-build-policy check 284); in the section, *Developer* reads "KeltKey is open source, so anyone can change it
  and build their own version." and then "This version is developed by ‹DEVELOPER_NAME›. Contact:
  ‹DEVELOPER_EMAIL›", plain text, no final period. With `de-DE` the section starts without notices, *Entwickler* reads
  „KeltKey ist Open Source: Jeder kann den Code ändern und eigene Versionen der App bauen.“ and „Diese Version wird von
  ‹name› entwickelt. Kontakt: ‹e-mail›“, and *Zuletzt aktualisiert* shows the implementation date. Logcat:
  `PolicyAccess: policy (matched 1 of 1)`. **Result:** passed 2026-11-24 on the maintainer's Android 17 phone: A (the
  CI `keltkey-dev-apk`) installed cleanly over the previously installed KeltKey Beta (`app.keltkey.dev`) and shows the
  expected texts (maintainer's report). Every part was also verified on the emulators in CI (API 34 and API 37,
  run 45462117146; A built in that run with the dev keystore and the repository variables): "KeltKey Beta" in the app
  drawer; the build line "Build: keltauth/keltkey-android@‹commit›"; *Developer* followed directly by "KeltKey is open
  source, so anyone can change it and build their own version." and "This version is developed by ‹DEVELOPER_NAME›.
  Contact: ‹DEVELOPER_EMAIL›", neither clickable, no final period; in `de-DE` no binding notice, no *Show German
  version* and no AI notice, the section starts with „Diese Datenschutzerklärung beschreibt die Android-App KeltKey.“,
  *Entwickler* is followed by „KeltKey ist Open Source: Jeder kann den Code ändern und eigene Versionen der App bauen.“
  and „Diese Version wird von ‹name› entwickelt. Kontakt: ‹e-mail›“, and „Zuletzt aktualisiert: 24. November 2026“ is
  shown; logcat `PolicyAccess: policy (matched 1 of 1)`.
- [x] **291 — Right to left.** With K on the emulator, `ar`. **Expected:** the three stub paragraphs are mirrored like
  the rest of the tab; `app/signing-certificates` and `FORKING.md` read left to right in one piece; in the build line
  ‹khash7› reads left to right in one piece. **Result:** passed 2026-11-24 (emulator in CI, API 34 and API 37, run
  45475960496, K `localhost.keltkey.k1898a24` built from `df4578e`, in `ar`), judged from the screenshots
  `K-ar/20-build-line.png`, `K-ar/301-section.png` and `K-ar/302-section.png` of both APIs: the tab is mirrored (back
  arrow on the right, the *KeltKey* tab rightmost, bounds 838–963 against 141–219 for الرموز) and so are the three stub
  paragraphs, none of them tappable; `app/signing-certificates` now stays whole and starts the last line of the third
  paragraph, followed by "راجِع FORKING.md", and both read left to right in one piece on the 1080-pixel-wide screen; in
  the build line "الإصدار: محلي، مفتاح التوقيع 1898a24" ‹khash7› reads left to right in one piece. The first run
  (45462117146, before the fix) broke the line after `app/`.
- [x] **292 — Side by side.** On the emulator with K installed, install K2, then A. **Expected:** three apps, "KeltKey
  ‹khash7 of K›", "KeltKey ‹khash7 of K2›" and "KeltKey Beta", each installed without an error and without replacing
  another; each shows its own build line. **Result:** passed 2026-11-24 (emulator in CI, API 34 and API 37, run
  45462117146): with K installed, `adb install` of K2 and then of A each printed `Success`; K's `firstInstallTime` did not
  change; `pm list packages` lists `app.keltkey.dev`, `localhost.keltkey.k331e2cc` and `localhost.keltkey.k8092730`; the
  app drawer shows "KeltKey 8092730", "KeltKey 331e2cc" and "KeltKey Beta"; their build lines read "Build: local, key
  8092730", "Build: local, key 331e2cc" and "Build: keltauth/keltkey-android@‹commit›".
