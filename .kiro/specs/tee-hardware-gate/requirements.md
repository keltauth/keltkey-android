# KeltKey — Requirements: TEE hardware gate

Related: [design](design.md) ("M*n*", "T*n*") · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [strongbox-self-test design](../strongbox-self-test/design.md)

## Summary

KeltKey keeps every key in StrongBox or the TEE and refuses software keys. Today, a phone whose TEE does not work
shows this only later, when a passkey or code is refused. With this change, the background startup probe also tests
the TEE for all four key kinds. If one TEE test fails, KeltKey shows a gate screen as its first screen, before
any other, and the passkey provider refuses requests. A TEE success is stored per phone, so the test runs only until
it has passed once. A flag file in the app's external files directory skips the gate, so the app can be used on
emulators for UI work and for the check that software keys are refused. Software keys stay refused in every build.
The manifest declares `android.hardware.hardware_keystore` as required, so Google Play shows KeltKey only to phones
that declare a TEE-backed Keystore.

## Functional requirements

**R1 — TEE probe**

1. The startup probe tests the TEE for each of the four key kinds (passkey: EC P-256 signing key; HMAC-SHA1,
   HMAC-SHA256, HMAC-SHA512: imported HMAC keys). Its keys need no user authentication and are deleted afterwards,
   like the StrongBox probe's keys (M1).
2. A TEE test passes only when the key is in secure hardware and works: the signature verifies in software, or the
   HMAC equals the software HMAC (M1, T4).
3. The TEE tests run before the StrongBox tests in the same run. The first failed TEE test ends the TEE tests of this
   run (M3, T3).
4. The StrongBox tests, their states and their persistence are unchanged (M2).

**R2 — Persistence**

1. Each passed TEE test is stored per phone and per key kind. It stays across OS changes, *Retest* and app updates
   (M2).
2. A failed TEE test, transient or final, is never stored. The next process start tests again every kind that has
   not passed (M2, M3).

**R3 — The gate**

1. The gate applies until all four kinds have passed in the TEE, unless the bypass file exists (M4, M8).
2. The gate is the first screen of the app, before the Credential Manager blocking screen, the screen-lock gate and
   the Welcome page (M4).
3. While the TEE tests are still running, the gate screen shows that the test is running. After a failed test it
   shows why KeltKey cannot be used (M3, T8).
4. The gate screen has no button, no link to the Info page and no *Test again* action. Back leaves the app (M3, M6).
5. Shared pictures and links are dropped while the gate applies, as for the other gates.

**R4 — Passkey provider**

1. While the gate is closed (a TEE test failed in this process, and there is no bypass file), the create query offers
   no KeltKey entry and the get query lists no KeltKey passkey (M5).
2. No passkey is created or used before the gate is open. A request that reaches the selection phase while the TEE
   test has not finished waits for its result, and is refused with an error dialog if the test failed (M5, T9).
3. While the gate is open, the provider works as today.

**R5 — Bypass file**

1. The bypass is a file named `bypass_tee_gate` in the app's external files directory,
   `/sdcard/Android/data/‹package›/files/`. KeltKey checks only that it exists, at every start of the main activity,
   in every get query, in every create query for a well-formed passkey request, and at the start of every provider
   selection activity. Nothing is remembered (M8, T5, T6).
2. The bypass works in every build: both dev builds and both Play builds (M11).
3. The bypass skips only the gate. Software keys stay refused (M7).

**R6 — Manifest**

1. `AndroidManifest.xml` declares `<uses-feature android:name="android.hardware.hardware_keystore"
   android:required="true" />` (M9).

**R7 — Texts and documentation**

1. The gate texts and the provider's error text are in `values/strings.xml`, in all 35 catalog folders and in
   `i18n/TRANSLATION_KEYS.md`.
2. `TECHNICAL.md`: the *Emulator* section explains the bypass file (M10); the behaviour reference, the screen graph
   and the security model describe the gate; the *Specs* table has a row for `tee-hardware-gate`.
3. `README.md`'s *What you need* says that KeltKey needs a working TEE.
4. `TESTS.md` lists checks 299–304 with their results, and notes that emulator checks now need the bypass file.

## Non-functional requirements

- **N1:** On a phone whose TEE works, the gate screen shows only once, for the length of the TEE test (four key
  operations), at the first start after installation or after the update to this version. After that the gate
  never shows.
- **N2:** The app never opens, reads, writes or creates the bypass file.
- **N3:** Builds without logging still pass `checkDevNoLogging` and `checkReleaseNoLogging`.

## Acceptance criteria

1. `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug` and `LOGGING=off ./gradlew --no-daemon
   assembleDev` both reach `BUILD SUCCESSFUL` in the sandbox (env from `keltkey-build-env.md`).
2. Unit tests cover the gate state rule, the kinds a TEE run tests, the gate order with the TEE gate first, the create
   offer with the closed gate, and the provider error of `Reason.TeeUnavailable`.
3. `aapt2 dump badging` of both dev APKs lists `uses-feature: name='android.hardware.hardware_keystore'`.
4. Check 299 (emulator, API 34 and 37, both dev builds): without the bypass file, the gate is the first screen, also
   without a screen lock, and has no button and no Info link.
5. Check 300 (emulator, API 34 and 37, both dev builds): with the bypass file the app starts past the gate. After
   `adb shell rm` of the file, the next start shows the gate again.
6. Check 301 (emulator, API 34 and 37): with the bypass file, check 289 still holds. A TOTP code entered by key is
   refused on both API levels, and a webauthn.io passkey registration is refused on API 37.
7. Check 302 (emulator, API 37): without the bypass file, a registration in the selection phase is refused with
   `error_tee_unavailable`, and the next create query offers no KeltKey entry.
8. Checks 299–302 are recorded in `device-test.md` and `TESTS.md`. Checks 303–304 (Pixel 7: the gate never shows,
   and a TEE success is persisted) are written into `device-test.md` for the maintainer and left unticked.
9. `TranslationCatalogTest` and lint's translation checks pass with the new keys in all 35 folders.

## Out of scope

- Accepting software keys, and any new security level (M7).
- A *Test again* button, a link to Info, or any other action on the gate (M3, M6).
- Showing the TEE state in the Settings section *Hardware capabilities*.
- Any other bypass mechanism than the external flag file (M8).
- Changing `HardwareKeyStore.enforceHardware`, `TotpKeyStore.import` or the debug fault switch
  `fault_strongbox_selftest` (strongbox-self-test T16).
- Announcing the gate's result to TalkBack: TalkBack reads the gate screen when the user explores it.

## Assumptions

- "App start" means a new process for the TEE test (a failure is held in memory until the process ends), and every
  start of the main activity for reading the bypass file (T3, T6).
- The probe's keys need no user authentication, so it cannot check that authentication is enforced by secure
  hardware. That stays the job of the existing checks when a real key is created.
