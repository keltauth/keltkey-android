<p align="center">
  <img src="design/logo-transparent.svg" width="240" alt="KeltKey logo: a trinity knot woven through the bow of a key">
</p>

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

Goals 1, 1a and 3 done and tested by the maintainer on a Pixel 7: passkeys for apps and websites on the phone, and for signing in on a computer by scanning a QR code. Goal 2 (`android-key` attestation) is done and tested on a Pixel 7 as well. See the [roadmap](ROADMAP.md).

## Requirements

- An Android phone with **Android 14 or newer** and a **screen lock** (PIN, pattern or password).
- Ideally a phone with a **StrongBox** secure chip (for example Pixel 3 or newer with Titan M). Other phones use the TEE.
- Emulators may not work: if the emulator only offers software keys, KeltKey refuses to create passkeys. Use a real phone.

## Building

You need either **Android Studio** (latest stable) or **JDK 17+ plus the Android SDK**.

- **Android Studio:** *File › Open* the repository folder, wait for the Gradle sync, then *Run ▶*.
- **Command line:** tell Gradle where the SDK is, either with `ANDROID_HOME` or a `local.properties` file (never committed) containing `sdk.dir=/path/to/android-sdk`. Then:

  ```sh
  ./gradlew assembleDebug        # builds app/build/outputs/apk/debug/app-debug.apk
  ./gradlew testDebugUnitTest    # runs the JVM unit tests (WebAuthn/CBOR encoding, attestation checks, request/response JSON)
  ```

### Getting an APK without building

Every push and pull request is built on GitHub. Open the *Actions* tab, pick a run, download the `keltkey-dev-apk` artifact from *Artifacts*, and unzip it.

## Installing on a Pixel (no root needed)

1. **Turn on developer options:** *Settings › About phone*, tap *Build number* 7 times.
2. **Turn on debugging:** *Settings › System › Developer options › USB debugging* (or *Wireless debugging*, then `adb pair` on your computer).
3. Connect the phone and run:

   ```sh
   adb install -r app-debug.apk
   ```

   `-r` updates an existing install and keeps its passkeys, but only if the new APK is signed with the same key.

## Turning KeltKey on

KeltKey only handles passkeys. It cannot fill passwords, so **keep your password manager as the Preferred service**.

1. Open KeltKey and tap **Open passkey settings** (or go to *Settings › Passwords, passkeys & accounts*; Samsung: *General management › Passwords, passkeys, and autofill*).
2. Leave your password manager as *Preferred service*.
3. Turn on **KeltKey** (debug builds: **KeltKey Dev**) under *Additional services*. Android limits how many services can be on at once (usually 5).

## Trying it on webauthn.io

1. In Chrome on the phone, open https://webauthn.io, enter a user name and tap **Register**.
2. Android offers your Preferred service first. Tap **Save another way → KeltKey**, then confirm with your fingerprint, face or screen lock.
3. Tap **Authenticate** and pick the KeltKey entry. Each sign-in asks for your fingerprint, face or screen lock again.

## Signing in on a computer

You can also use a KeltKey passkey to sign in on a computer. The QR-code connection (hybrid / caBLE) is handled by Android and Google Play services; KeltKey supplies the passkey.

1. In the computer's browser, choose to sign in with a passkey. When the browser offers a phone or another device, pick it; it shows a QR code.
2. Scan the QR code with the phone's camera. Bluetooth must be on on both devices.
3. Pick the KeltKey entry on the phone and confirm with your fingerprint, face or screen lock.

## Tested with

Tested by the maintainer on a **Pixel 7**:

- **On the phone:** https://webauthn.io in Chrome, and the Deutsche Bahn *DB Navigator* app.
- **On a computer via QR code:** [Yubico demo](https://demo.yubico.com), [Deutsche Bahn](https://www.bahn.de), [GitHub](https://github.com), [webauthn.io](https://webauthn.io).

## Security model and limitations

- Each passkey is a new **EC P-256 (ES256)** key in StrongBox or the TEE. Keys in software are refused.
- Every use needs user verification (strong biometric or screen lock), enforced by the secure hardware.
- Credentials are **device-bound**: backup flags are always BE=0, BS=0. Nothing is synced or backed up; app backup and device transfer are disabled.
- Attestation: `none` by default. When a site asks for attestation (`indirect`, `direct` or `enterprise`), KeltKey answers with `android-key`: the Android Keystore certificate chain proves that the key was made in, and cannot leave, the phone's StrongBox or TEE. It does not prove that KeltKey is a FIDO-certified authenticator. If the phone cannot attest the key, KeltKey answers `none` and the registration still works.
- Attestation privacy: no device identifiers (serial, IMEI, model ID attestation) are ever included. A site that asks for attestation still learns from the certificate chain: the attestation key's issuer chain, the security level (StrongBox or TEE), the OS version and patch levels, the verified-boot state, and the attesting app (`net.keltsch.keltkey` or `.dev`, its version and signing-certificate digest). With factory-provisioned attestation keys the chain identifies a batch of at least 100,000 devices. With Remote Key Provisioning (RKP), the default on phones that launched with Android 13 or later such as the Pixel 7, the attestation key is unique to your phone and is rotated every few days to weeks. Until it rotates, sites that ask for attestation can tell that several passkeys come from the same phone, even across sites. Sites that ask for `none` (or for nothing) receive none of this.
- Passkeys work for apps and websites on this phone, and on a computer through the QR-code sign-in that Android provides (see [Signing in on a computer](#signing-in-on-a-computer)). Using the phone as a Bluetooth HID or NFC security key for a computer is an optional later goal (see the [roadmap](ROADMAP.md)).
- AAGUID: `a3b129e7-c506-4636-93af-f263c305f1dd` (fixed).
- Browsers are trusted only if they are on a pinned copy of Google's privileged-browser list. Native apps are checked with Digital Asset Links, which needs a network connection; offline, KeltKey refuses the request.
- On-device behaviour is checked manually by the maintainer (see below); there are no instrumented tests.

## ⚠️ How you can lose your passkeys

All KeltKey passkeys are **permanently destroyed** if you:

- uninstall KeltKey,
- use *Clear storage* on it,
- factory-reset the phone, or
- **remove the screen lock**.

There is no backup. **Register a second authenticator for every account.** Registering the same account again on KeltKey replaces the previous KeltKey passkey for it.

## Updating the privileged-browser list

`app/src/main/res/raw/privileged_apps.json` is a verbatim copy of Google's list, pinned on 2026-10-10 (SHA-256 `0891ee2507894999ead3eb4f42e17936a2e8ed8f8fd95592535c9811ef319481`). To update it:

```sh
curl -fsSL -o app/src/main/res/raw/privileged_apps.json https://www.gstatic.com/gpm-passkeys-privileged-apps/apps.json
```

Then commit the file.

## Dev and release builds

- Debug builds are a **separate app**: `net.keltsch.keltkey.dev`, labelled *KeltKey Dev*. It has its own keys and passkeys; treat them as throwaway test credentials. Release builds (`net.keltsch.keltkey`) have no signing configuration.
- By default, debug builds are signed with the standard Android debug key. To update test installs from different machines or CI without uninstalling (which would delete the passkeys), create one dev key and keep it **outside the repository**, backed up privately:

  ```sh
  keytool -genkeypair -v -keystore keltkey-dev.jks -alias keltkey-dev -keyalg EC -groupname secp256r1 \
    -validity 10000 -storetype PKCS12      # for PKCS12 the key password is the store password
  base64 -w0 keltkey-dev.jks               # value for the KELTKEY_DEV_KEYSTORE_BASE64 secret
  ```

- **CI:** add four repository secrets: `KELTKEY_DEV_KEYSTORE_BASE64`, `KELTKEY_DEV_KEYSTORE_PASSWORD`, `KELTKEY_DEV_KEY_ALIAS`, `KELTKEY_DEV_KEY_PASSWORD`. Without them (for example on fork pull requests) CI uses the default debug key.
- **Local:** export `KELTKEY_DEV_KEYSTORE_FILE` (path to the `.jks`), `KELTKEY_DEV_KEYSTORE_PASSWORD`, `KELTKEY_DEV_KEY_ALIAS` and `KELTKEY_DEV_KEY_PASSWORD`. Set all four or none; a partial setup or a missing file fails the build.

## Maintainer-verified checks

No emulator or StrongBox device was available during development, so these are checked by hand on an Android 14+ phone with a screen lock. Last run on a Pixel 7: checks 1–11 for goal 1 (details in [device-test.md](.kiro/specs/on-device-passkeys/device-test.md)), checks 12–14 for goal 1a (details in the [goal 1a device test](.kiro/specs/device-test-polish/device-test.md)), check 15 for sign-in on a computer, checks 16–19 for goal 2 (details in the [goal 2 device test](.kiro/specs/android-key-attestation/device-test.md)).

1. ✅ Install the dev APK, turn on *KeltKey Dev* under *Additional services*, and tap its settings gear: KeltKey must open. The onboarding screen then shows a green checkmark.
2. ✅ On https://webauthn.io in Chrome, register via *Save another way → KeltKey Dev* and the biometric prompt.
3. ✅ Authenticate: the KeltKey entry appears, and the sign counter increases by 1 on a second sign-in. webauthn.io doesn't show the counter; use a site that shows the parsed authenticator data (`signatureCounter`).
4. ✅ Registering the same username again with KeltKey must be refused ("KeltKey already holds a passkey for this account on this website"). webauthn.io sends the existing passkey as *exclude credentials* on its own; there is no setting for it.
5. ✅ Delete the credential in the app: it must disappear from the system sheet.
6. ✅ BE=0 and BS=0: webauthn.io shows "device bound credential"; sites that show the authenticator data show `BE: false`, `BS: false`.
7. ⬜ Emulator (API 34+ Google APIs image with a PIN): note the reported security level, or whether creation is refused as software. *Not run yet.*
8. ✅ The security level in the list matches the device (*StrongBox* on StrongBox phones, otherwise *TEE*). If the "Secure-chip storage failed" dialog appears, the retry must succeed and show *TEE*. *StrongBox confirmed on Pixel 7; the dialog and TEE fallback have not occurred yet.*
9. ✅ A native app linked to its website via Digital Asset Links can use KeltKey passkeys (tested with Deutsche Bahn *DB Navigator*).
10. ✅ With the `KELTKEY_DEV_*` secrets set in GitHub, a CI-built APK installs over the previous one with `adb install -r`.
11. ⬜ Samsung / One UI: enabling and selecting KeltKey next to Samsung Pass. *Not run yet (no device).*
12. ✅ webauthn.io shows a newly registered KeltKey passkey as a "device-bound passkey", not "unknown discoverability" (`credProps`).
13. ✅ The KeltKey list shows each passkey's sign counter, including the sign-ins of passkeys created before goal 1a.
14. ✅ KeltKey entries in the system passkey selector show the KeltKey icon instead of the generic passkey icon.
15. ✅ On a computer, sign in by scanning the browser's passkey QR code with the phone and picking the KeltKey entry (tested with demo.yubico.com, bahn.de, github.com and webauthn.io).
16. ✅ On webauthn.io in Chrome with attestation **direct**: `fmt` is `android-key`, webauthn.io verifies the registration, and `credProps` still shows "device-bound passkey". Record the security level in the KeltKey list, the `attestationSecurityLevel` from webauthn.io's attestation details if shown, and the `requested=` and `x5c=` values from `adb logcat -s KeltKey` (details in the [goal 2 device test](.kiro/specs/android-key-attestation/device-test.md)). *Pixel 7: `android-key` with 5 certificates, StrongBox, verified by webauthn.io; also offline. A QR-code registration from a computer gets `none`, because CTAP2 does not pass the preference on.*
    - If the result is `none`, record the WARN reason. If logcat shows `requested=NONE`, the browser rewrote the preference and KeltKey behaved correctly.
    - Linkability: register twice with `direct` (two usernames) and record whether `x5c[1]` is byte-identical in both, from the raw registration response the RP shows. KeltKey never logs certificates.
    - Latency and network: note the time from tapping KeltKey to the biometric prompt for `direct` vs `none`; repeat `direct` once in airplane mode and record the format and any WARN.
    - RP-side rejection: if webauthn.io rejects the registration, record its error text and the subject and issuer of the last `x5c` certificate (`openssl x509 -inform DER -noout -subject -issuer`), then retry with another RP that shows attestation details.
17. ✅ With attestation **none**: `fmt` is `none`, and logcat shows `attestation=none` with no WARN line.
18. ✅ For the check-16 registration, the leaf certificate key equals the credential key and `attestationChallenge` equals `clientDataHash` (implied by a successful webauthn.io verification; optionally confirm with a certificate decoder). *Also confirmed with a certificate decoder.*
19. ✅ A passkey created before goal 2 still signs in.

## License

[MIT](LICENSE) © 2026 Joachim Keltsch

## AI assistance

This project is developed with AI assistance ([Kiro](https://kiro.dev)).
