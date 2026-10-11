# Goal 1: real-device test results

Manual checks that could not run in CI (no emulator or device with StrongBox). Implementation tested: PR #4 (commit `2a15f19`). Device: Pixel 7, debug build `net.keltsch.keltkey.dev`.

- [x] **Provider settings:** after turning on *KeltKey Dev* under *Additional services*, its settings gear opens KeltKey.
- [x] **StrongBox key generation:** StrongBox for all keys.
  - Not tested: TEE fallback, the StrongBox-retry dialog and refusal of software-only keystores (no such device; the emulator check has not been run).
- [x] **User verification on every use:** a fresh fingerprint/PIN confirmation for each registration and sign-in.
- [x] **Chrome / webauthn.io end-to-end:**
  - registration and sign-in work;
  - `signatureCounter` increases by 1 per sign-in (1 → 2, checked on a site that shows the parsed authenticator data);
  - `BE: false`, `BS: false` (webauthn.io: "device bound credential");
  - a second registration for the same account is rejected: "KeltKey already holds a passkey for this account on this website" (excludeCredentials);
  - a deleted passkey is no longer offered;
  - the Chrome-supplied `clientDataHash` path is the one exercised.
- [x] **Digital Asset Links with a native app:** accepted for Deutsche Bahn *DB Navigator*; Chrome recognised as a privileged browser.
  - Not tested: rejection of an unlinked or mismatched app.
- [x] **Dev signing:** with the `KELTKEY_DEV_*` secrets set in GitHub, a CI-built APK installs over the previous one with `adb install -r`.
- [x] **Onboarding status line** (`isEnabledCredentialProviderService`): shows a green checkmark once KeltKey is turned on in the provider settings.
- [ ] **Samsung / One UI:** not tested, no device available.

Findings that became roadmap goal 1a: webauthn.io shows "unknown discoverability" (no `credProps`) and "Provider name: (Unavailable)" (AAGUID not in the community list); the sign counter is not visible in the app; the passkey selector shows a generic icon for KeltKey entries. Goal 1a addresses all but the AAGUID finding; its re-verification checklist is in [device-test-polish/device-test.md](../device-test-polish/device-test.md).
