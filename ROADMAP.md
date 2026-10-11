# Roadmap

0. ✅ **Pre-investigation: coexistence with password managers** — users must never have to fall back to remembering passwords because KeltKey is passkey-only. Result: KeltKey runs as an *Additional service* alongside the user's password manager (which stays the *Preferred service*); a proxy is neither possible nor needed. The onboarding guidance is part of goal 1. See [research](docs/research/android-credential-provider.md).
1. ✅ **Passkeys on the device itself** — KeltKey acts as an Android Credential Manager provider for apps and browsers on the same phone. Keys are generated in StrongBox (or TEE) and are non-extractable. First version uses `none` attestation.
   - ✅ **1a. Polish from the first device test** — the next step after 1:
     - return the `credProps` extension (`rk: true`), so relying parties see KeltKey passkeys as discoverable;
     - show each passkey's sign counter in KeltKey's passkey list;
     - show KeltKey's own icon on its entries in the system passkey selector (currently the generic passkey icon).
2. ✅ **Android key attestation** — support the WebAuthn `android-key` attestation format. This comes directly after 1a, before any other goal.
   Implemented: KeltKey answers `android-key` when a site asks for attestation (`indirect`, `direct` or `enterprise`) and `none` otherwise; if the phone cannot attest the key it falls back to `none`. Verified on a Pixel 7 with webauthn.io (StrongBox, also offline; see the [device test](.kiro/specs/android-key-attestation/device-test.md)). A QR-code registration from a computer still gets `none`, because CTAP2 does not pass the attestation preference on.
3. ✅ **Security key for a computer** — use the phone as a FIDO2 authenticator for other devices via hybrid/caBLE (QR code + Bluetooth).
   Works with no extra code: Android / Google Play services handle the QR code and the connection, and KeltKey supplies the passkey. Sign-in verified on a Pixel 7 with demo.yubico.com, bahn.de, github.com and webauthn.io.
   - **3a. Attestation for a computer, and attestation state per passkey** — findings from the goal 2 device test:
     - answer `android-key` for QR-code (hybrid/CTAP2) registrations as well. CTAP2 has no attestation-preference field, so KeltKey currently answers `none`. CTAP2 expects the authenticator to always attest; the computer's browser drops the statement if the site didn't ask for it. Open: how to recognize a hybrid request reliably, and whether the privacy trade-off is acceptable;
     - store an attestation tag with each passkey (new column) and show it in KeltKey's passkey list, with three states. No backfill is needed: KeltKey isn't in production use yet, and the maintainer deletes the passkeys created before 3a.
       - *attestation*: an `android-key` statement was returned on the phone itself;
       - *none*: `none` was returned (not requested, or fallback);
       - *attestation/CTAP2*: an `android-key` statement was created and passed to the computer's browser via CTAP2, but it is not known whether the browser passed it on to the site.
     - add a toggle on KeltKey's info page, **"Send attestation when a site asks for it"**, default **on**. It covers both paths, on the phone and via CTAP2. When off, KeltKey always answers `none`, so sites can't link this phone's passkeys through the attestation key, and new passkeys are tagged *none*. This revises goal 2's "no user setting" decision;
     - show the transparent KeltKey logo on the info page, larger and above the "KeltKey Dev" heading, and on the passkey list left of the "KeltKey Dev" heading.
4. **Password provider (long term)** — store passwords encrypted with an envelope key kept in StrongBox/TEE, synced via a user-chosen backend (e.g. OneDrive). Adding a phone creates a new hardware key there; an already enrolled device then registers it as an additional envelope key.
5. **Optional: Bluetooth HID and NFC** — act as a security key over Bluetooth HID or NFC (HCE) for computers that can't use hybrid. Potentially after 4.
