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

Goals 1, 1a and 3 done and tested by the maintainer on a Pixel 7: passkeys for apps and websites on the phone, and for signing in on a computer by scanning a QR code. Goal 2 (`android-key` attestation) is done and tested on a Pixel 7 as well. Goal 3a (attestation for QR-code registrations, an attestation tag per passkey, an attestation setting, the logo in the app) is done and tested on a Pixel 7 as well. See the [roadmap](ROADMAP.md).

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

**Upgrading from a build older than goal 1f:** uninstall it first (`adb uninstall net.keltsch.keltkey.dev`), and delete its passkeys at the sites. Goals 3a, 1d (site icon and editable display name) and 1f (passkey trash) changed the database schema without a version bump, so installing over an older build with `adb install -r` makes KeltKey crash when it opens its database (`Room cannot verify the data integrity`). Uninstalling deletes the old passkeys.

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
- Attestation: `none` by default. When a site asks for attestation (`indirect`, `direct` or `enterprise`), KeltKey answers with `android-key`: the Android Keystore certificate chain proves that the key was made in, and cannot leave, the phone's StrongBox or TEE. It does not prove that KeltKey is a FIDO-certified authenticator. If the phone cannot attest the key, KeltKey answers `none` and the registration still works. KeltKey includes `android-key` in its answer when a WebAuthn client's request carries no attestation preference. For QR registration this is now confirmed on a Pixel 7 at demo.yubico.com: the statement reached the computer's browser, and a site that asked for attestation received and verified it. KeltKey cannot tell whether the site then receives it, and for a site that asks for `none` the computer's browser drops it — also confirmed at demo.yubico.com.
- The setting **Send attestation when a site asks for it** on KeltKey's info page is on by default. When it is off, KeltKey answers `none` for every request and tags every new passkey *none*.
- The passkey list shows one **two-line row** per passkey: the site's icon at full size — straight on the card in the light theme, over a disc in the text colour in the dark theme, so the icon's own transparency decides its shape — or the KeltKey icon on its white disc where none was found, and the passkey's **display name** with a 🪪 appended where that passkey was registered with an attestation statement, the account name below it; tapping the row opens the passkey's **detail card** on its own screen. The display name is computed once at registration (`login.example.com` reads as `example.com`, or the name the site supplied, which keeps the tenant visible for multi-tenant services) and stored with the passkey. It can be changed with the **pencil** on the detail screen; an empty name restores the computed default. A passkey whose key in secure hardware is gone — see *How you can lose your passkeys* — is recognisable in the list alone: its name is **struck through**. On the detail screen a **tap on the site icon** fetches it again, and a broken passkey also shows a red **prohibition sign** over its icon in the list. The list is sorted alphabetically by display name, ignoring case and accents, then by account name, then by creation time. Once there is at least one passkey, a **search field** sits between the top bar and the list and stays put while the list scrolls: it filters as you type, from the first character, on the display name and the site's domain only — not the account name — ignoring case and accents; the ✕ clears it, and a search without hits says *No passkeys match "…"*. The detail card holds everything else: the status pills, and a table of *Created*, *Last used*, *Sign counter*, *Attestation tag* and the real *URL* (the full rpId, not the shortened name). The detail screen's top bar carries the display name as its heading, with a back arrow at the left and the actions for the passkey's state at the right. Each **pill is tappable** and explains, in one sentence, what the state it shows means; the explanation has no button and vanishes on a tap anywhere. The **Attested** pill keeps one label but explains itself differently depending on whether KeltKey's statement went to an app caller on the phone or was handed to the browser, which may pass it on or drop it. The red pill of a destroyed passkey reads **Broken** and explains itself — it no longer deletes anything.
- Deleting a passkey moves it to the **trash** — by the **red** delete action in the detail screen's top bar or by swiping its row towards the start — with no confirmation. It leaves the list of passkeys for a **Recently deleted (N)** section below them — collapsed until you tap its header, most recently deleted first, and covered by the search — where it is shown dimmed, with an `auto_delete` mark at the row's end; it is no longer offered for sign-in. Swiping it towards the end there, or *Restore* on its card, undoes this. After **30 days** KeltKey deletes it for good the next time it runs (at start, in the foreground, or on a sign-in request); swiping it towards the start in that section, or *Delete now* on its card, does so at once, after a fingerprint or screen-lock confirmation; a swiped row stays swiped out while the confirmation is open and slides back if it is cancelled. A broken passkey is removed at once by either deletion, in that section too, because only its leftover entry remains. The detail card of a passkey in the trash shows a *Deleted* pill and no pencil, and its `Scheduled deletion:` row says when it goes (`none` for every other passkey). Registering the same account again replaces its passkey in the trash.
- The passkey list shows an attestation tag per passkey, recording what that registration returned:
  - *android-key* — an `android-key` statement was returned to an app on the phone, which passes it on to the site unchanged;
  - *none* — `none` was returned (not requested, a fallback, or the setting was off);
  - *android-key (handed to the browser)* — an `android-key` statement was created and handed to the caller that is acting as the WebAuthn client: a browser on the phone, or, for a QR-code registration, the relaying service, which does forward it to the computer's browser. Whether the site receives it depends on what the site asked for: a site that asked for attestation gets it, a site that asked for `none` does not, because the browser strips the statement. KeltKey cannot see that preference on the QR-code path, so it cannot know which of the two happened for a given registration.
- Attestation privacy: no device identifiers (serial, IMEI, model ID attestation) are ever included. A site that asks for attestation still learns from the certificate chain: the attestation key's issuer chain, the security level (StrongBox or TEE), the OS version and patch levels, the verified-boot state, and the attesting app (`net.keltsch.keltkey` or `.dev`, its version and signing-certificate digest). With factory-provisioned attestation keys the chain identifies a batch of at least 100,000 devices. With Remote Key Provisioning (RKP), the default on phones that launched with Android 13 or later such as the Pixel 7, the attestation key is unique to your phone and is rotated every few days to weeks. Until it rotates, sites that ask for attestation can tell that several passkeys come from the same phone, even across sites. Sites that ask for `none` receive none of this. When a browser's request carries no preference, KeltKey hands the attestation to that browser, as described above. Turning off *Send attestation when a site asks for it* on KeltKey's info page stops all attestation, but it cannot retract attestation that was already sent.
- Passkeys work for apps and websites on this phone, and on a computer through the QR-code sign-in that Android provides (see [Signing in on a computer](#signing-in-on-a-computer)). Using the phone as a Bluetooth HID or NFC security key for a computer is an optional later goal (see the [roadmap](ROADMAP.md)).
- AAGUID: `a3b129e7-c506-4636-93af-f263c305f1dd` (fixed).
- Browsers are trusted only if they are on a pinned copy of Google's privileged-browser list. Native apps are checked with Digital Asset Links, which needs a network connection; offline, KeltKey refuses the request.
- **Site icons.** After each registration KeltKey tries once, in the background, to download the site's icon over HTTPS: first `https://<site>/favicon.ico`, then an icon linked from the site's start page, then `/favicon.ico` of the parent domain (`accounts.example.com` → `example.com`). This contacts the site, and any redirect or icon host it names, from the phone, so those hosts learn the phone's IP address and the time of the registration. The request carries a fixed, generic User-Agent and no cookies. No third-party favicon service is used. Besides this one-time fetch after registration, you can trigger the same single HTTPS fetch for a passkey by tapping its icon on the detail screen: the same hosts are contacted, with the same exposure of the phone's IP address and the time, and still no third-party service. There is no automatic retry; if the download fails, the passkey simply shows the KeltKey icon, and a refresh that fails keeps the icon the passkey already has. Icons appear only in KeltKey's own list, not in the system passkey sheet.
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

No emulator or StrongBox device was available during development, so these are checked by hand on an Android 14+ phone with a screen lock. Last run on a Pixel 7: checks 1–11 for goal 1 (details in [device-test.md](.kiro/specs/on-device-passkeys/device-test.md)), checks 12–14 for goal 1a (details in the [goal 1a device test](.kiro/specs/device-test-polish/device-test.md)), check 15 for sign-in on a computer, checks 16–19 for goal 2 (details in the [goal 2 device test](.kiro/specs/android-key-attestation/device-test.md)); checks 20–27 for goal 3a (details in the [goal 3a device test](.kiro/specs/ctap2-attestation-state/device-test.md)) all pass, run on 2026-10-12 with check 22's second Autofill-services mode added on 2026-10-13. Checks 28–36 for goal 3b (details in the [goal 3b device test](.kiro/specs/passkey-list-polish/device-test.md)) were run on 2026-10-13, with the broken-row checks added the same day in a secondary Android user, and are **partly complete**: 28, 29, 31, 33, 34 and 36 pass; 30 and 32 are **partly verified**, marked **◩** — the part that could be exercised was correct, while a named remainder could not be exercised at all, so a ◩ is **not** a pass; 35 (TalkBack) was not run. Nothing deviated from an expected result, so no check failed. Checks 37–43 for goal 1d (details in the [goal 1d device test](.kiro/specs/favicon-display-name/device-test.md)) all pass, run on 2026-10-13. Checks 44–51 for the manual icon refresh (details in the [manual icon refresh device test](.kiro/specs/favicon-manual-refresh/device-test.md)) were run on 2026-10-14 and are **partly complete**: 44–50 pass, 49 also after the sign's translucent red backdrop was removed; 51 (TalkBack) was not run. Nothing deviated from an expected result, so no check failed. Checks 52–66 for the passkey trash (details in the [passkey trash device test](.kiro/specs/passkey-trash/device-test.md)) are **partly complete**: 52–58, 61, 62, 65 and 66 pass; 59 (purge after 30 days), 60 (countdown units), 63 (TalkBack) and 64 (RTL) were not tested. Three deviations found during the run were fixed and their checks passed afterwards: rows jumped back before moving to the other section (53, 55, 61, 62), the *Delete now* row sprang back before the prompt covered it (56), and a swiped row flapped between the list and the Recently deleted section (66).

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
20. ✅ After uninstalling the pre-3a build, a fresh install opens the list without a crash, and a new registration shows an "Attestation tag: …" line that matches its `tag=` and signs in. *Run 2026-10-12 on a Pixel 7.*
21. ✅ On webauthn.io in Chrome on the phone with attestation **direct**: `fmt` is `android-key`, logcat shows `clientDataHash=supplied`, `attestation=present("direct")`, `role=WEBAUTHN_CLIENT` and `tag=ANDROID_KEY_VIA_CLIENT`, and the list shows "android-key (handed to the browser)". *Phone side confirmed. webauthn.io never surfaced an `fmt` value, so the site-side evidence comes from demo.yubico.com instead (checks 24 and 25).*
22. ✅ The same with attestation **none**: the site receives `fmt` `none`, logcat shows `attestation=present("none")`, `decision=NONE_REQUESTED` and `tag=NONE`, with no WARN. Repeat checks 21 and 22 in both of Chrome's *Autofill services* modes. *Phone side confirmed, no WARN. The mode in use was "Autofill using another service"; check 21 was repeated under "Autofill using Google" with identical routing (`caller=com.android.chrome`, the `attestation` member present), so the mode does not change the routing. The `none` variant was not repeated, because the routing was the only variable at risk.*
23. ✅ A native-app registration (an app linked by Digital Asset Links, as in check 9) logs `clientDataHash=absent` and `role=APP`, and follows the RP's preference. *Confirmed with the PayPal app: `origin=null`, `clientDataHash=absent`, `role=APP`, `decision=NONE_REQUESTED`, `tag=NONE`. No app available to the maintainer requests `direct`, so the app path that attests is covered by unit tests only.*
24. ✅ **The decisive check.** A QR-code registration from a computer with attestation **direct** logs `clientDataHash=supplied` and `attestation=absent`, returns `fmt` `android-key` to the computer, and the list shows "android-key (handed to the browser)". Every other observed combination has a defined outcome in the device test. *Confirmed at demo.yubico.com, which shows the raw response: the site received `attestationFmt` `android-key` with a decodable StrongBox certificate chain and KeltKey's own AAGUID.*
25. ✅ The same with attestation **none**: KeltKey still attests (logcat), but the computer reports `fmt` `none`, because the remote browser dropped the statement. *Confirmed at demo.yubico.com: the phone logged `attestation=android-key`, `tag=ANDROID_KEY_VIA_CLIENT`, while the site received `attestationFmt` `none` with an empty `attStmt`.*
26. ✅ With *Send attestation when a site asks for it* off, a phone **direct** and a QR-code **direct** registration both give `none` and tag *none*, with no fallback WARN; the setting survives a force-stop. *Both gave `decision=SETTING_OFF`, `attestation=none`, `tag=NONE`, and demo.yubico.com received no statement. The app, the stored passkeys and the switch's own state all survive a force-stop (confirmed 2026-10-13).*
27. ✅ The info page shows the logo above the "KeltKey Dev" heading, larger than in the list; the list shows it left of the heading. Check both the light and the dark theme. *Both logos in place; the info-page logo and heading were centred afterwards at the maintainer's request. The logo is fine in dark mode too.*
28. ✅ The KeltKey icon sits on a plain **white** disc on the launcher, in the system passkey sheet and in the list row, in both the light and the dark theme.
29. ✅ Each list row is exactly two lines: icon spanning both lines, normalized name with 🪪 only on attested passkeys, username, no delete icon — and tapping anywhere on the row opens the detail screen. *(The chevron was removed afterwards, in #23.)*
30. ◩ The normalized name is right for a subdomain rpId, for a multi-label suffix (`login.acme.co.uk` → `acme.co.uk`) and for a site that supplied its own name. *Partly verified: every site the maintainer registered with supplies its own name, and all those rows are correct, so the derivation from a subdomain rpId was never exercised and rests on its unit tests.*
31. ✅ The detail card shows the icon in its own left column, all other content aligned with the name, and a label/value table whose labels end in `:` with the values sharing one column, including `URL:` with the real rpId; its top bar titles the screen with the same normalized name, on one line and ellipsized when long, and its delete icon is red in both the light and the dark theme.
32. ◩ Each of the six pill explanations (*StrongBox* / *TEE* / *Secure hardware*, *Attested* in its two variants, *Broken*) opens with its pill's label as the title and one sentence about that state only, has no button at all, closes on a scrim tap, a tap on itself and system back, and every pill is tappable over at least 48 dp; the *Attested* pill opens a different sentence depending on the passkey's attestation tag while keeping one "Attested" label, and neither sentence names another device or claims what the site received. *Partly verified: five of the six texts are confirmed, including the attested split and the broken pill, which is correct on a broken row with and without attestation and deletes nothing. The one text still unreachable is the direct attested variant, since every registration went through Chrome, a privileged caller, which always yields the "handed to the browser" tag.*
33. ✅ The back arrow and the system back gesture both return to the list with its scroll position intact, the detail screen survives rotation, and the sign counter and "Last used" update after a sign-in without an app restart.
34. ✅ A passkey — healthy or broken — is deleted in two taps from the list (row, then the top bar's delete action) plus the confirmation, which appears for a broken passkey too; no pill reaches the confirmation. *(Superseded by the trash, checks 52–66: there is no confirmation any more.)*
35. ⬜ TalkBack announces a row's site and account as one actionable element, stays silent on the icon, reads 🪪 as "attested", announces a broken row as broken in words, and reads each explanation's own text. *Not run: TalkBack was not switched on in either run.* *(The chevron was removed afterwards, in #23.)* *(For broken and attested rows this holds from the passkey trash on, which merges the name line into the row, §8.1; see also check 63.)*
36. ✅ A broken passkey's name is struck through in the list and in the detail header, the username and 🪪 are not struck, no ❌ appears, a broken *and* attested row shows both cues, the detail screen's top-bar title shows the name unstruck while the header below it is struck, and the detail card shows the red *Broken* pill instead of a security-level pill while tapping it deletes nothing. *Broken rows were produced in a secondary Android user, where only throwaway passkeys are at risk — removing the screen lock there deletes each key's Keystore entry, so the rows go struck through at once and stay so after a new lock is set. The TalkBack sentence above belongs to check 35.*
37. ✅ After uninstalling the old build, a fresh install opens the list without a crash, and a new passkey shows the computed name.
38. ✅ Favicons appear for the maintainer's sites from the expected source, with logcat `Favicon:` lines naming the source, and ICO files decode. *ICO decoding is confirmed on the device, so no ICO parser of KeltKey's own is needed; oraclecloud.com, uncertain beforehand, got an icon too.*
39. ✅ A registration in airplane mode is as fast as before, shows the KeltKey icon and no error. *Logcat shows `Favicon: none for webauthn.io` with an `UnknownHostException` per source.*
40. ✅ The favicon chip matches the KeltKey chip's size and position in the list and the detail header, in the light and the dark theme. *Re-run after the full-size change: the favicon fills the chip, unclipped; no disc in the light theme, a disc in the text colour in the dark theme.*
41. ✅ The pencil and the rename dialog: the keyboard opens with the whole name selected; renaming, whitespace → "Default", both error texts, Cancel, outside tap, back, and rotation keeping the text. *The zero-width space and the right-to-left override cannot be typed on Gboard, so they were pasted.*
42. ✅ The system passkey sheet is unchanged: KeltKey icon and username, never the favicon or the custom name.
43. ✅ A broken passkey with a custom name is struck through around the stored name with 🪪 intact, and it can be renamed; TalkBack reads the pencil as "Edit name".
44. ✅ **The refresh badge** — on a healthy passkey's detail page a small refresh glyph sits in the chip's bottom-end corner, over a favicon and over the KeltKey chip, in both themes; the chip itself does not move, and list rows show no badge.
45. ✅ **A refresh that finds a new icon** — a tap on the chip shows a spinner, logs one `Favicon refresh:` line, and the new icon then appears in the detail header and in the list row without an app restart or any message. *Logcat shows `Favicon refresh: webauthn.io from HTML_LINK, 128x128`.*
46. ✅ **The minimum visible spin, and a failure that changes nothing** — in airplane mode a tap still shows a clearly visible spin, logs `Favicon refresh: none for …`, and leaves the stored icon exactly as it was, with no message. *Logcat shows `Favicon refresh: none for webauthn.io` with an `UnknownHostException` per source; the icon was unchanged.*
47. ✅ **In-flight behaviour: further taps, rotation, leaving the screen, two at once** — taps during the spin are ignored, the spinner survives rotation and a trip to the list, two passkeys refresh independently, and a fetched icon still arrives after leaving the app.
48. ✅ **Touch target, alignment and font scale** — a tap anywhere on the chip starts the refresh, and at the default and the largest font size the pills and the table stay aligned under the name while list rows are unchanged.
49. ✅ **The broken passkey: inert chip, and a prohibition sign that is loud** — a broken passkey's chip carries a red prohibition sign, a ring and a diagonal bar only, in the list and on the detail page, louder than the strike-through; the row still opens, and on the detail page the chip does nothing. *Passed with a translucent red backdrop behind the sign, and again after the backdrop was removed as not needed.*
50. ✅ **The registration path is unchanged** — registration is as fast as before, still logs the bare `Favicon:` prefix, and nothing retries automatically.
51. ⬜ **TalkBack on the tappable chip** — on a healthy passkey's detail page the chip is one button, "Refresh site icon" (while in flight "Refreshing site icon", disabled); list rows and a broken passkey's chip are unchanged and say "broken" once. *Not run yet.*
52. ✅ **Fresh install** — after uninstalling the old build, this one opens its list without a crash, and a new registration works and signs in.
53. ✅ **Working passkey: swipes, Delete, and the Recently deleted section** — a swipe towards the start or the red delete action moves a working passkey to the trash with no dialog; the row slides out and does not jump back, and the passkey leaves the list for a **Recently deleted (N)** header below it, collapsed; a tap on the header expands it (dimmed ghosts with the `auto_delete` mark, most recently deleted first) and collapses it again; rotation and a card round trip keep it expanded, an app restart collapses it; with only ghosts left, the empty-list text stands above the section; a swipe towards the end does nothing.
54. ✅ **The ghost's detail card** — the header is not dimmed and has no pencil; the *Deleted* pill explains "Will be deleted for good in 29 days. Restore it to keep it."; `Scheduled deletion:` reads `in 29 days`, and `none` on a working passkey.
55. ✅ **Restore and search** — a swipe towards the end in the section (the row slides out and does not jump back) or *Restore* on the card brings the passkey back to its place in the main list at full opacity without the mark, and the header's count goes down; a search matching a ghost shows the section expanded with only the matches and a header that does not toggle, a search matching no ghost hides the header, and clearing the search restores the previous collapse state.
56. ✅ **Delete now with biometrics, on the card and by swipe** — *Delete now* on the card, or a swipe towards the start on a ghost in the section, asks for a fingerprint or the screen lock, titled "Delete passkey for <name> for good"; the swiped row stays swiped out with the red background while the prompt is open, also where the prompt is a centred dialog (landscape, non-Pixel phones); cancelling makes it slide back, locking the screen during the prompt makes it slide back, rotating keeps the ghost, confirming deletes it (the card returns to the list, the swiped row disappears without sliding back). *Passed in this form: the swiped row stays out while the prompt is open.*
57. ✅ **The system sheet** — a passkey in the trash is not offered for sign-in; after restoring it, it is offered and signs in.
58. ✅ **Re-registration with a ghost present** — registering the account of a ghost again is not refused; a cancelled registration keeps the ghost, a confirmed one replaces it.
59. ⬜ **Purge after 30 days** — with the clock 31 days forward, the ghost is deleted for good at return to the app, within about a minute in the foreground, and on a sign-in request, with no prompt. *Not tested.*
60. ⬜ **Countdown units** — near the end of the grace period the card reads `in 4 hours`, then `in less than an hour`, and updates within about a minute. *Not tested.*
61. ✅ **Broken passkey** — a swipe towards the start or the red delete action deletes a broken passkey for good at once, with no dialog, no prompt and no ghost; the swiped row slides out and does not jump back.
62. ✅ **Broken ghost** — a passkey that broke in the trash is listed in the Recently deleted section, shows the *Broken* and *Deleted* pills, explains "Will be removed in 29 days.", has no swipe towards the end and no *Restore*; its swipe towards the start slides the row out, without jumping back, and removes it at once, and *Delete now* removes it, both without a prompt.
63. ⬜ **TalkBack** — the section header is one heading that reads "collapsed" or "expanded" and toggles on a double tap; every row is one element, a ghost row adds "deleted, will be removed in 29 days", and the swipes are also offered as actions: "Delete" on working and broken rows, "Restore" and "Delete now" on a ghost, "Delete now" on a broken ghost. *Not tested.*
64. ⬜ **RTL** — with a right-to-left layout the gestures, the swipe backgrounds, the mark and the section header (text and arrow) mirror. *Not tested.*
65. ✅ **Light and dark theme** — the section header and its arrow are clearly readable, the dimmed rows stay readable, the mark and the top-bar icons are clearly visible, and the swipe backgrounds and *Delete now* are tone-correct in both themes.
66. ✅ **No flapping after a swipe** — swiping working passkeys into the trash and back again and again, also quickly in succession and with the section expanded and collapsed, never makes a row flap between the main list and the Recently deleted section, and the header's count never jumps back and forth. *Passed after the fix in 1169277.*

## License

[MIT](LICENSE) © 2026 Joachim Keltsch

The trash icons (`app/src/main/res/drawable/ic_auto_delete.xml`, `ic_delete_forever.xml`, `ic_restore_from_trash.xml`) are [Material Symbols](https://github.com/google/material-design-icons) by Google, under the [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0).

## AI assistance

This project is developed with AI assistance ([Kiro](https://kiro.dev)).
