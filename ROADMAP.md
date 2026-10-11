# Roadmap

0. ✅ **Pre-investigation: coexistence with password managers** — users must never have to fall back to remembering passwords because KeltKey is passkey-only. Result: KeltKey runs as an *Additional service* alongside the user's password manager (which stays the *Preferred service*); a proxy is neither possible nor needed. The onboarding guidance is part of goal 1. See [research](docs/research/android-credential-provider.md).
1. **Passkeys on the device itself** — KeltKey acts as an Android Credential Manager provider for apps and browsers on the same phone. Keys are generated in StrongBox (or TEE) and are non-extractable. First version uses `none` attestation.
   - ✅ **1a. Polish from the first device test** — the next step after 1:
     - return the `credProps` extension (`rk: true`), so relying parties see KeltKey passkeys as discoverable;
     - show each passkey's sign counter in KeltKey's passkey list;
     - show KeltKey's own icon on its entries in the system passkey selector (currently the generic passkey icon).
2. **Android key attestation** — support the WebAuthn `android-key` attestation format. This comes directly after 1a, before any other goal.
3. **Security key for a computer** — use the phone as a FIDO2 authenticator for other devices (e.g. hybrid/caBLE via QR code + Bluetooth, Bluetooth HID, or NFC).
4. **Password provider (long term)** — store passwords encrypted with an envelope key kept in StrongBox/TEE, synced via a user-chosen backend (e.g. OneDrive). Adding a phone creates a new hardware key there; an already enrolled device then registers it as an additional envelope key.
