# Roadmap 

Planned features only. What KeltKey already does is described in the [README](README.md) and the [technical README](TECHNICAL.md); the results of the device checks are in the [tests log](TESTS.md).

## Planned

1. **Register a developer account** for publishing KeltKey.
2. **Register KeltKey's AAGUID** (`a3b129e7-c506-4636-93af-f263c305f1dd`) with its name and icon in the public registry of passkey providers, so that sites can show "KeltKey" next to a passkey. The community list [passkey-authenticator-aaguids](https://github.com/passkeydeveloper/passkey-authenticator-aaguids) stopped taking new entries on 2026-11-01 and points passkey providers to FIDO's Metadata Service (MDS) instead.
3. **Publish the app.**

## Not planned

- **Passwords.** KeltKey will not store passwords; another app handles them. Passwords must be exportable to be useful, and KeltKey's keys deliberately cannot be exported.
- **Bluetooth HID and NFC.** KeltKey will not act as a security key over Bluetooth HID or NFC. Computers use it through the QR-code sign-in that Android provides.
