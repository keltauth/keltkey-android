# KeltKey

**A FIDO2 security key for Android — passkeys that are generated in your phone's secure hardware and never leave it.**

## Why

Synced passkeys (e.g. Google Password Manager, iCloud Keychain) are convenient, but the private keys can be copied to other devices and live in a cloud account. KeltKey takes the opposite approach and behaves like a physical security key:

- Passkeys are generated inside the phone's secure hardware (Android Keystore, backed by **StrongBox** where available, otherwise the **TEE**).
- Private keys are **non-extractable** — no export, no cloud sync, no backup file.
- Lose the phone, lose the keys.

## Backups

Just like with hardware security keys: **if you want a backup, you need two.** Register a second authenticator (another phone running KeltKey or a hardware security key) with every account you care about.

## Status

🚧 Early stage — not yet usable. Architecture and first implementation are in progress. See the [roadmap](ROADMAP.md).

## License

[MIT](LICENSE) © 2026 Joachim Keltsch

## AI assistance

This project is developed with AI assistance ([Kiro](https://kiro.dev)).
