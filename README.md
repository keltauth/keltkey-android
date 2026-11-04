<p align="center">
  <img src="design/logo-transparent.svg" width="240" alt="KeltKey logo: a trinity knot woven through the bow of a key">
</p>

# KeltKey

**A FIDO2 security key and TOTP authenticator for Android — passkeys and TOTP keys that are kept in your phone's StrongBox or TEE and never leave it.**

## Why

Synced passkeys (e.g. Google Password Manager, iCloud Keychain) are convenient, but the private keys can be copied to other devices and live in a cloud account. KeltKey takes the opposite approach and behaves like a physical security key:

- Passkeys are generated in the phone's **StrongBox** (security chip) where available, otherwise in its **TEE** (trusted execution environment), through Android Keystore.
- Private keys are **non-extractable** — no export, no cloud sync, no backup file.
- Lose the phone, lose the keys.

KeltKey also shows TOTP codes for sites that offer no passkey: the secret key of each code is imported into the same StrongBox or TEE and never leaves it.

## Backups

Just like with a hardware security key, there is no backup. **Make sure you can sign in to every account you use with KeltKey even without this phone**, for example with a passkey or TOTP code on another device or with recovery codes kept in a safe place. KeltKey adds convenience on this phone, but it must never be your only way to sign in. KeltKey asks you to confirm this on its welcome page before it adds any passkey or TOTP code, and again whenever the English wording of that confirmation changes.

## Status

Goals 1, 1a and 3 done and tested by the maintainer on a Pixel 7: passkeys for apps and websites on the phone, and for signing in on a computer by scanning a QR code. Goal 2 (`android-key` attestation) is done and tested on a Pixel 7 as well. Goal 3a (attestation for QR-code registrations, an attestation tag per passkey, an attestation setting, the logo in the app) is done and tested on a Pixel 7 as well. Goal 7 (TOTP codes in secure hardware) is implemented; its device test is outstanding, so it is not claimed as verified. See the [roadmap](ROADMAP.md).

## Requirements

- An Android phone with **Android 14 or newer** and a **screen lock** (PIN, pattern or password).
- Ideally a phone with a **StrongBox** secure chip (for example Pixel 3 or newer with Titan M). Other phones use the TEE.
- Emulators may not work: if the emulator only offers software keys, KeltKey refuses to create passkeys and to add TOTP codes. Use a real phone.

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

   `-r` replaces an existing install; Android accepts it only if the APK is signed with the same key.

## Turning KeltKey on

KeltKey only handles passkeys. It cannot fill passwords, so **keep your password manager as the Preferred service**.

1. Open KeltKey. On a phone without Android's Credential Manager, KeltKey shows only a blocking screen. Otherwise, if the phone has no screen lock, KeltKey shows only its screen-lock gate: KeltKey stores all keys in the phone's StrongBox or TEE, and they require a screen lock. **Set screen lock** opens Android's screen-lock settings; once a lock is set and you return, KeltKey goes on, otherwise the gate stays. Then its welcome page explains that there is no backup; tick **I do not rely on KeltKey alone: I make sure I can sign in to every account I use with KeltKey passkeys or TOTP codes even without this phone, for example with a passkey or TOTP code on another device or with recovery codes kept in a safe place.** and tap **Continue**. Until you do, KeltKey is not offered for new passkeys and adds no TOTP codes. The setup step follows; it has no skip and stays, also after closing and reopening KeltKey, until KeltKey is turned on as a passkey provider. Tap **Open passkey settings** there (or go to *Settings › Passwords, passkeys & accounts*). After you have turned KeltKey on and returned, KeltKey opens on its start view, the *Passkeys* tab unless you chose *Codes* on the Settings tab; it never opens the Info page on its own. If Android does not tell KeltKey whether it is turned on, a **Continue** button appears on the setup step once you have opened the passkey settings, and it leads to the start view.
2. Leave your password manager as *Preferred service*.
3. Turn on **KeltKey** (debug builds: **KeltKey Beta**) under *Additional services*. Android limits how many services can be on at once (usually 5).

## Trying it on webauthn.io

1. In Chrome on the phone, open https://webauthn.io, enter a user name and tap **Register**.
2. Android offers your Preferred service first. Tap **Save another way → KeltKey**, then confirm with your fingerprint, face or screen lock.
3. Tap **Authenticate** and pick the KeltKey entry. Each sign-in asks for your fingerprint, face or screen lock again.

## Signing in on a computer

You can also use a KeltKey passkey to sign in on a computer. The QR-code connection (hybrid / caBLE) is handled by Android and Google Play services; KeltKey supplies the passkey.

1. In the computer's browser, choose to sign in with a passkey. When the browser offers a phone or another device, pick it; it shows a QR code.
2. Scan the QR code with the phone's camera. Bluetooth must be on on both devices.
3. Pick the KeltKey entry on the phone and confirm with your fingerprint, face or screen lock.

## TOTP codes

A bottom navigation bar has three items, **Passkeys**, **Codes** and **Settings**. KeltKey opens on its **start view**, *Passkeys* after installation; the Settings section *Start view* switches it to *Codes*. **Enable TOTP codes in KeltKey**, in the Settings section *TOTP codes* and on after installation, turns TOTP codes off and on: while it is off, the *Codes* tab is hidden, KeltKey opens on *Passkeys*, shared pictures and links are dropped, and the stored codes and their keys stay untouched until you turn it on again. The round **+** button opens the camera screen, which scans a site's `otpauth://totp/…` QR code or a Google Authenticator export (also one spread over several QR codes); *Use text instead* opens a form for typing the secret key, issuer, username, an optional domain, algorithm (SHA-1, SHA-256, SHA-512), digits and period. *Use a picture instead*, on the camera and the text screen, opens Android's photo picker, which needs no permission, for a screenshot or photo of such a QR code or for the pictures of an export (up to 20 at once). KeltKey also takes pictures that another app shares with it (*Share* › KeltKey) and opens tapped `otpauth://` and `otpauth-migration://` links. After a code or an export read from a picture, KeltKey reminds you to delete the picture, because it still holds the secret key. The camera permission is asked for only on the camera screen; while it is permanently denied, "+" opens the form and the camera screen offers *Open camera settings*. Counter-based codes (HOTP) are refused. A scanned or typed secret is imported right away into StrongBox (where the phone has it, tried for every algorithm) and into the TEE, then wiped from KeltKey's memory; nothing is saved until you have entered the code shown on the **check screen** at the site and tapped *Code accepted*. *Code rejected, retry* switches from the StrongBox key to the TEE key. The Settings section **Key storage for codes** has a choice *TEE* | *StrongBox* for each algorithm, SHA-1, SHA-256 and SHA-512, all on *StrongBox* after installation; while one is on *TEE*, new codes of that algorithm go into the TEE only. KeltKey switches an algorithm to *TEE* by itself when a StrongBox import of that algorithm fails and after three *Code rejected, retry* in a row on StrongBox codes of that algorithm; the check screen then says so in a panel below its hint, without a dialog, and the TEE key's code follows. You can switch back to *StrongBox* at any time; no choice touches an existing code's key. Entries from an export go straight into the TEE, without a check screen. An icon after each entry's name shows where it came from: a camera (*Camera*), a picture (*Gallery*), the share symbol (*Shared*, for a shared picture and for a link alike), a keyboard (*Typed*), or two arrows (*Imported*) for every entry from an export, whichever way the export arrived; the management screen shows the same origin as a pill and in its *Origin* row. **Every code needs its own fingerprint, face or screen-lock confirmation**: tapping a row asks for it and then shows the code in that row, with a thin bar that shrinks until the code expires; the row closes at expiry, on a tap elsewhere and when KeltKey goes to the background. The copy button puts the code on the clipboard as a sensitive clip; KeltKey clears its own clip one period after the code expired, or as soon as you show another code, but only while KeltKey is in front (see *Security model and limitations*). Deleted codes go to the Codes view's own *Recently deleted* section and can still show their code there, with a warning to turn off 2FA at the site first; *Delete now* asks for a confirmation. A code whose key is gone (for example after removing the screen lock) is shown as broken like a passkey, and tapping it shows *Key destroyed*. A long press or "…" opens the code's management screen: rename, security level, origin, parameters, dates, and an optional domain from which the site's icon is fetched. **There is no backup and no export of TOTP codes**: also add the code to another device while the site still shows its QR code, or keep the site's recovery codes.

## Screens

KeltKey shows the first gate that applies, and only after the last one the start view:

```mermaid
flowchart TD
    open["KeltKey opens"] --> cm{"Credential Manager?"}
    cm -->|"no"| blocked["Blocking screen"]
    cm -->|"yes"| lock{"Screen lock set?"}
    lock -->|"no"| lockGate["Screen-lock gate"]
    lockGate -->|"Set screen lock, return"| lock
    lock -->|"yes"| welcome{"Welcome accepted?"}
    welcome -->|"no"| welcomePage["Welcome page"]
    welcomePage -->|"Continue"| setup
    welcome -->|"yes"| setup{"Setup done or turned on?"}
    setup -->|"no"| setupStep["Setup step"]
    setupStep -->|"turned on"| start
    setupStep -->|"Continue, status unknown"| start
    setup -->|"yes"| start{"Start view"}
    start -->|"Passkeys, also while TOTP codes are off"| passkeys["Passkeys tab"]
    start -->|"Codes"| codes["Codes tab"]
    gateNote>"Back on a gate screen leaves the app"]
```

The navigation bar switches between the main tabs; (i), the Info buttons and the "turned off" card lead between them and the Info page:

```mermaid
flowchart TD
    subgraph tabs ["Navigation bar: Passkeys · Codes (only while TOTP codes are on) · Settings"]
        P["Passkeys tab"]
        C["Codes tab"]
        S["Settings tab"]
    end
    subgraph info ["Info page"]
        IP["Info: Passkeys tab"]
        IC["Info: Codes tab"]
    end
    P -->|"(i)"| IP
    S -->|"(i)"| IP
    C -->|"(i)"| IC
    IP <-->|"tab"| IC
    info -->|"back"| origin["The tab (i) was tapped on"]
    info -->|"Show passkeys"| P
    info -->|"Show codes, only while TOTP codes are on"| C
    P --> card["“Turned off” card on Passkeys and Codes"]
    C --> card
    card -->|"Open passkey settings"| android["Android's passkey settings"]
    android -->|"return with KeltKey turned on"| gone["Card and badge removed"]
    card -->|"close"| hidden["Card hidden until the next fresh start"]
    P -->|"passkey row"| detail["Passkey detail"]
    detail -->|"back"| P
    C -->|"long press or “…”"| manage["Code management"]
    manage -->|"back"| C
    tabs -->|"back"| leave["Leave the app"]
```

A code reaches KeltKey by the camera, typed text, a picture, a share or a link; a single code is saved only after the check screen:

```mermaid
flowchart TD
    list["Codes list"] -->|"+"| cam["Camera screen"]
    list -->|"+, camera permanently denied"| text["Text screen"]
    cam -->|"Use text instead"| text
    text -->|"Use camera instead"| cam
    cam -->|"Use a picture instead"| picker["Android's photo picker"]
    text -->|"Use a picture instead"| picker
    cam -->|"single code scanned"| check["Check screen"]
    text -->|"single code typed"| check
    cam -->|"export part scanned"| part["Part saved at once"]
    part -->|"next part"| cam
    part -->|"Done"| list
    picker -->|"pictures picked"| result["Result screen"]
    share["Share › KeltKey"] -->|"pictures shared"| result
    migration["otpauth-migration:// link"] --> result
    result -->|"a single code from one picture"| check
    otpauth["otpauth:// link"] -->|"saved at once into the TEE"| manage["Code management"]
    check -->|"Code accepted"| after["Reminder or icon offer"]
    after --> list
    check -->|"Code rejected, retry on the StrongBox key"| checkTee["Check screen with the TEE key"]
    check -->|"Code rejected, cancel"| list
    anyAdd["Any add screen"] -->|"back"| list
    dropNote>"Shares and links are dropped while a gate is shown or TOTP codes are off"]
```

## Tested with

Tested by the maintainer on a **Pixel 7**:

- **On the phone:** https://webauthn.io in Chrome, and the Deutsche Bahn *DB Navigator* app.
- **On a computer via QR code:** [Yubico demo](https://demo.yubico.com), [Deutsche Bahn](https://www.bahn.de), [GitHub](https://github.com), [webauthn.io](https://webauthn.io).

## Security model and limitations

- Each passkey is a new **EC P-256 (ES256)** key in StrongBox or the TEE. Keys in software are refused.
- Every use needs user verification (strong biometric or screen lock), enforced by the StrongBox or TEE.
- Credentials are **device-bound**: backup flags are always BE=0, BS=0. Nothing is synced or backed up; app backup and device transfer are disabled.
- Attestation: `none` by default. When a site asks for attestation (`indirect`, `direct` or `enterprise`), KeltKey answers with `android-key`: the Android Keystore certificate chain proves that the key was made in, and cannot leave, the phone's StrongBox or TEE. It does not prove that KeltKey is a FIDO-certified authenticator. If the phone cannot attest the key, KeltKey answers `none` and the registration still works. KeltKey includes `android-key` in its answer when a WebAuthn client's request carries no attestation preference. For QR registration this is now confirmed on a Pixel 7 at demo.yubico.com: the statement reached the computer's browser, and a site that asked for attestation received and verified it. KeltKey cannot tell whether the site then receives it, and for a site that asks for `none` the computer's browser drops it — also confirmed at demo.yubico.com.
- The setting **Send attestation when a site asks for it** on the Settings tab is on by default. When it is off, KeltKey answers `none` for every request and tags every new passkey *none*.
- The **Info** page, opened by the (i) button in the top bar of every main tab, is help only. Its top tabs *Passkeys* and *Codes* follow the order of the navigation bar, and it opens on the tab of the view it was opened from (*Passkeys* from the Settings tab); back returns to that view. *Passkeys* holds the passkey intro, the *Creating a passkey* steps with webauthn.io for a first try and a collapsed *Creating a passkey from a computer* section; *Codes* holds the codes intro and *Adding a code*, and stays while TOTP codes are off. Each tab ends with the red *Warning: there is no backup* section: collapsed, with *Accepted* in its header and the welcome page's warning inside, ending in the date you confirmed it on, followed by the statement you confirmed, with a checkmark, exactly as you accepted it and in the language you accepted it in; then come *Show passkeys* and *Show codes*, the latter only while TOTP codes are on. On a phone without Android's Credential Manager, KeltKey shows only a message that it cannot be used at the moment.
- The **Settings** tab, the third item of the navigation bar, has five sections, *Passkey provider*, *Attestation*, *TOTP codes*, *Key storage for codes* and *Start view*. Each is one collapsible header showing its heading: tapping it expands or collapses the section's explanation, and the section's controls always follow below the header. *Passkey provider*: the explanation holds the setup steps and hints; below the header, a check-circle icon with *KeltKey is turned on* while KeltKey is turned on, and *Open passkey settings* then moves to the end of the explanation; a warning icon with *KeltKey is turned off* and *Open passkey settings* while it is turned off; only *Open passkey settings* while its status is unknown. *Attestation*: the explanation holds the two attestation paragraphs; the control is the *Send attestation when a site asks for it* switch. *TOTP codes*: a very brief explanation and the *Enable TOTP codes in KeltKey* switch. *Key storage for codes*: a *TEE* | *StrongBox* choice for each of SHA-1, SHA-256 and SHA-512. *Start view*: *Passkeys* | *Codes*. The controls of *Key storage for codes* and *Start view* are shown disabled while TOTP codes are off; their headers still expand.
- Without a screen lock KeltKey shows only its **screen-lock gate** (on a phone without Android's Credential Manager, the blocking screen comes first), checked at every start and every return to KeltKey, because all its keys require a screen lock. While KeltKey still holds a passkey or a TOTP code, the gate adds a red note that Android destroyed all KeltKey keys when the lock was removed, so the existing passkeys and codes no longer work (see *How you can lose your passkeys and TOTP codes*).
- While KeltKey is turned off as a passkey provider after the setup, the *Settings* item of the navigation bar carries a red badge, and the *Passkeys* and *Codes* views show a red card above the list with **Open passkey settings**, which opens Android's passkey settings, as the button on the setup step and the Settings tab does. Closing the card hides it until the next fresh start of KeltKey; the badge stays until KeltKey is turned on again.
- The passkey list, the *Passkeys* view of the bottom navigation bar, shows one **two-line row** per passkey: the site's icon at full size — straight on the card in the light theme, over a disc in the text colour in the dark theme, so the icon's own transparency decides its shape — or the KeltKey icon on its white disc where none was found, and the passkey's **display name** with the `verified` icon after it where that passkey was registered with an attestation statement, the account name below it; tapping the row opens the passkey's **detail card** on its own screen. The display name is computed once at registration (`login.example.com` reads as `example.com`, or the name the site supplied, which keeps the tenant visible for multi-tenant services) and stored with the passkey. It can be changed with the **pencil** on the detail screen; an empty name restores the computed default. A passkey whose key in secure hardware is gone — see *How you can lose your passkeys and TOTP codes* — is recognisable in the list alone: its name is **struck through**. On the detail screen a **tap on the site icon** fetches it again, and a broken passkey also shows a red **prohibition sign** over its icon in the list. The list is sorted alphabetically by display name, ignoring case and accents, then by account name, then by creation time. Once there is at least one passkey, a **search field**, *Search passkeys*, sits between the top bar and the list and stays put while the list scrolls: it filters as you type, from the first character, on the display name and the site's domain only — not the account name — ignoring case and accents; the ✕ clears it, and a search without hits says *No passkeys match "…"*. The detail card holds everything else: the status pills, and a table of *Created*, *Last used*, *Sign counter*, *Attestation tag* (the plain tag) and the real *URL* (the full rpId, not the shortened name). The detail screen's top bar carries the display name as its heading, with a back arrow at the left and the actions for the passkey's state at the right. Each **pill is tappable** and explains, in a sentence or two, what the state it shows means; the explanation has no button and vanishes on a tap anywhere. The **Attested** pill keeps one label but explains itself differently depending on whether KeltKey's statement went to an app caller on the phone or was handed to the browser, which may or may not have passed it on to the site. The red pill of a destroyed passkey reads **Broken** and explains itself — it no longer deletes anything.
- Deleting a passkey moves it to the **trash** — by the **red** delete action in the detail screen's top bar or by swiping its row towards the start — with no confirmation. It leaves the list of passkeys for a **Recently deleted (N)** section below them — collapsed until you tap its header, most recently deleted first, and covered by the search — where it is shown dimmed, with an `auto_delete` mark at the row's end; it is no longer offered for sign-in. Swiping it towards the end there, or *Restore* on its card, undoes this. After **30 days** KeltKey deletes it for good the next time it runs (at start, in the foreground, or on a sign-in request); swiping it towards the start in that section, or *Delete now* on its card, does so at once, after a fingerprint or screen-lock confirmation; a swiped row stays swiped out while the confirmation is open and slides back if it is cancelled. A broken passkey is removed at once by either deletion, in that section too, because only its leftover entry remains. The detail card of a passkey in the trash shows a *Deleted* pill and no pencil, and its `Scheduled deletion:` row says when it goes (`none` for every other passkey). Registering the same account again replaces its passkey in the trash.
- The passkey list shows an attestation tag per passkey, recording what that registration returned:
  - *android-key* — an `android-key` statement was returned to an app on the phone, which passes it on to the site unchanged;
  - *none* — `none` was returned (not requested, a fallback, or the setting was off);
  - *android-key (handed to the browser)* — an `android-key` statement was created and handed to the caller that is acting as the WebAuthn client: a browser on the phone, or, for a QR-code registration, the relaying service, which does forward it to the computer's browser. Whether the site receives it depends on what the site asked for: a site that asked for attestation gets it, a site that asked for `none` does not, because the browser strips the statement. KeltKey cannot see that preference on the QR-code path, so it cannot know which of the two happened for a given registration.
- Attestation privacy: no device identifiers (serial, IMEI, model ID attestation) are ever included. A site that asks for attestation still learns from the certificate chain: the attestation key's issuer chain, the security level (StrongBox or TEE), the OS version and patch levels, the verified-boot state, and the attesting app (`net.keltsch.keltkey` or `.dev`, its version and signing-certificate digest). With factory-provisioned attestation keys the chain identifies a batch of at least 100,000 devices. With Remote Key Provisioning (RKP), the default on phones that launched with Android 13 or later such as the Pixel 7, the attestation key is unique to your phone and is rotated every few days to weeks. Until it rotates, sites that ask for attestation can tell that several passkeys come from the same phone, even across sites. Sites that ask for `none` receive none of this. When a browser's request carries no preference, KeltKey hands the attestation to that browser, as described above. Turning off *Send attestation when a site asks for it* on the Settings tab stops all attestation, but it cannot retract attestation that was already sent.
- Passkeys work for apps and websites on this phone, and on a computer through the QR-code sign-in that Android provides (see [Signing in on a computer](#signing-in-on-a-computer)). Using the phone as a Bluetooth HID or NFC security key for a computer is an optional later goal (see the [roadmap](ROADMAP.md)).
- AAGUID: `a3b129e7-c506-4636-93af-f263c305f1dd` (fixed).
- Browsers are trusted only if they are on a pinned copy of Google's privileged-browser list. Native apps are checked with Digital Asset Links, which needs a network connection; offline, KeltKey refuses the request.
- **Site icons.** After each registration KeltKey tries once, in the background, to download the site's icon over HTTPS: first `https://<site>/favicon.ico`, then an icon linked from the site's start page, then `/favicon.ico` of the parent domain (`accounts.example.com` → `example.com`). This contacts the site, and any redirect or icon host it names, from the phone, so those hosts learn the phone's IP address and the time of the registration. The request carries a fixed, generic User-Agent and no cookies. No third-party favicon service is used. Besides this one-time fetch after registration, you can trigger the same single HTTPS fetch for a passkey by tapping its icon on the detail screen: the same hosts are contacted, with the same exposure of the phone's IP address and the time, and still no third-party service. There is no automatic retry; if the download fails, the passkey simply shows the KeltKey icon, and a refresh that fails keeps the icon the passkey already has. Icons appear only in KeltKey's own list, not in the system passkey sheet.
- **TOTP secrets.** A TOTP secret exists in KeltKey only as bytes in memory, from decoding until its import into StrongBox and the TEE, and is then zeroed; it is never stored, logged or put on the clipboard. Each code is computed in the secure hardware after a fingerprint, face or screen-lock confirmation, with the same key settings as passkeys. TOTP keys are not device-bound like passkeys: the site keeps the secret too, and a typed or imported secret was known elsewhere before (the *Typed* and *Imported* origins show this). A scanned secret leaves traces KeltKey cannot wipe: the camera system reuses its frame buffers without wiping them, and the QR decoder's internal copies and the decoded text stay in memory until garbage collection. Codes depend on the phone's clock; a clock that is off by more than the site allows produces rejected codes.
- **Camera permission.** KeltKey asks for the camera only on the camera screen for adding a TOTP code, never at start or for passkeys; typing a code works without it. QR codes are decoded with ZXing inside KeltKey's own process, without network access and without Google Play services.
- **Pictures and links.** KeltKey is a share target for pictures and opens `otpauth://` and `otpauth-migration://` links, so any app or web page can hand it a picture or a link; the Welcome gate and KeltKey's checks of the QR code's content are the only barriers. A single code is never saved without the check screen, but an export is saved at once, so an app or a page can add entries whose secret it knows; such entries give it access to no account, and you delete them like any other entry. A picture keeps the secret until you delete it, together with any copy your gallery app synced elsewhere; KeltKey cannot delete it. A link's secret travels as text through Android and stays wherever the link came from, for example in the browser's history. The decoded text of a picture or a link stays in memory until garbage collection, as a camera scan's does.
- **Clipboard limits.** A copied code is marked as sensitive, which only tells Android and keyboards how to show the clip. KeltKey clears its own clip, recognised by a marker, one period after the code expired, or as soon as you show another code; anything else on the clipboard is left alone. Android lets KeltKey check the clipboard only while its window has focus, so a code copied just before you leave KeltKey stays until you return to KeltKey or until Android's own clear, one hour after the copy or the last paste. A keyboard's clipboard history may keep its own copy, which KeltKey cannot remove. Screenshots and the recents thumbnail are blocked while a code is shown.
- **Site icons for TOTP codes.** A TOTP code has a site icon only if you give it a domain (when typing it or on its management screen). KeltKey then fetches the icon once, exactly as after a passkey registration, from that domain, and again when you tap the refresh; the same hosts learn the phone's IP address and the time. Without a domain nothing is fetched.
- On-device behaviour is checked manually by the maintainer (see below); there are no instrumented tests.

## ⚠️ How you can lose your passkeys and TOTP codes

All KeltKey passkeys and TOTP codes are **permanently destroyed** if you:

- uninstall KeltKey,
- use *Clear storage* on it,
- factory-reset the phone,
- have the phone wiped by your device administrator,
- have your screen lock reset by a device administrator or work-profile policy, or
- **remove the screen lock**.

There is no backup. **Make sure you can sign in to every account you use with KeltKey even without this phone**, for example with a passkey or TOTP code on another device or with recovery codes kept in a safe place. For a TOTP code, keep the site's recovery codes, or add the same code to another device while the site still shows its QR code: KeltKey cannot export it.

## Updating the privileged-browser list

`app/src/main/res/raw/privileged_apps.json` is a verbatim copy of Google's list, pinned on 2026-10-10 (SHA-256 `0891ee2507894999ead3eb4f42e17936a2e8ed8f8fd95592535c9811ef319481`). To update it:

```sh
curl -fsSL -o app/src/main/res/raw/privileged_apps.json https://www.gstatic.com/gpm-passkeys-privileged-apps/apps.json
```

Then commit the file.

## Dev and release builds

- Debug builds are a **separate app**: `net.keltsch.keltkey.dev`, labelled *KeltKey Beta*; every `adb` command keeps the `.dev` package. It has its own keys and passkeys; treat them as throwaway test credentials. Release builds (`net.keltsch.keltkey`) have no signing configuration.
- The app name `app_name` derives from the non-translatable `product_name` "KeltKey" in `values/strings.xml`: Gradle generates "KeltKey" for release builds and "KeltKey Beta" for debug builds. The texts say "KeltKey" in the debug build too, except the logo headings and the texts that quote what Android shows, such as *Save another way → KeltKey Beta* or *Additional services*.
- Installing KeltKey Beta over an older KeltKey Dev (`adb install -r`, signed with the same key) keeps its passkeys, codes and settings, because the package stays `net.keltsch.keltkey.dev`; the launcher label changes to "KeltKey Beta". It asks once for the Welcome acceptance again, because the confirmed statement now names "KeltKey".
- By default, debug builds are signed with the standard Android debug key. So that builds from different machines and from CI can be installed over each other (`adb install -r` accepts only an APK signed with the same key), create one dev key and keep it **outside the repository**, backed up privately:

  ```sh
  keytool -genkeypair -v -keystore keltkey-dev.jks -alias keltkey-dev -keyalg EC -groupname secp256r1 \
    -validity 10000 -storetype PKCS12      # for PKCS12 the key password is the store password
  base64 -w0 keltkey-dev.jks               # value for the KELTKEY_DEV_KEYSTORE_BASE64 secret
  ```

- Upgrading from a build older than goal 7 (TOTP codes): uninstall KeltKey first. Goals 3a, 1d, 1f and 7 changed the database schema without a version bump, so installing over an older build crashes at start. Uninstalling deletes every passkey, so delete them at the sites too.
- **CI:** add four repository secrets: `KELTKEY_DEV_KEYSTORE_BASE64`, `KELTKEY_DEV_KEYSTORE_PASSWORD`, `KELTKEY_DEV_KEY_ALIAS`, `KELTKEY_DEV_KEY_PASSWORD`. Without them (for example on fork pull requests) CI uses the default debug key.
- **Local:** export `KELTKEY_DEV_KEYSTORE_FILE` (path to the `.jks`), `KELTKEY_DEV_KEYSTORE_PASSWORD`, `KELTKEY_DEV_KEY_ALIAS` and `KELTKEY_DEV_KEY_PASSWORD`. Set all four or none; a partial setup or a missing file fails the build.

## Translations

KeltKey is available in English (United States, the default; United Kingdom, Canada), German (Germany, Switzerland), French (France, Canada), Italian, Spanish (Spain, Latin America), Catalan, Portuguese (Portugal, Brazil), Norwegian Bokmål, Danish, Swedish, Dutch, Finnish, Polish, Czech, Slovak, Ukrainian, Romanian, Hungarian, Turkish, Greek, Japanese, Korean, Chinese (Simplified; Traditional, Taiwan; Traditional, Hong Kong), Indonesian, Vietnamese, Arabic and Hebrew. Other regions of these languages get the closest variant (for example Austrian German the German (Germany) texts, Argentine Spanish the Latin American Spanish texts, Singapore Chinese the Simplified Chinese texts); see [`i18n/LANGUAGES.md`](i18n/LANGUAGES.md). Choose the language per app under *Settings → Apps → KeltKey → Language*.

- [`i18n/TRANSLATION_KEYS.md`](i18n/TRANSLATION_KEYS.md) — the message catalog: every user-visible message with its English text and the context a translator needs.
- [`i18n/LANGUAGES.md`](i18n/LANGUAGES.md) — the registry of maintained languages and their conventions.
- [`.kiro/steering/keltkey-i18n.md`](.kiro/steering/keltkey-i18n.md) — how to add a language and how to add, change or remove a string.

## Maintainer-verified checks

No emulator or StrongBox device was available during development, so these are checked by hand on an Android 14+ phone with a screen lock. Last run on a Pixel 7: checks 1–11 for goal 1 (details in [device-test.md](.kiro/specs/on-device-passkeys/device-test.md)), of which 11 is withdrawn; checks 12–14 for goal 1a (details in the [goal 1a device test](.kiro/specs/device-test-polish/device-test.md)), check 15 for sign-in on a computer, checks 16–19 for goal 2 (details in the [goal 2 device test](.kiro/specs/android-key-attestation/device-test.md)), of which 19 is withdrawn; checks 20–27 for goal 3a (details in the [goal 3a device test](.kiro/specs/ctap2-attestation-state/device-test.md)) all pass, run on 2026-10-12 with check 22's second Autofill-services mode added on 2026-10-13. Checks 28–36 for goal 3b (details in the [goal 3b device test](.kiro/specs/passkey-list-polish/device-test.md)) were run on 2026-10-13, with the broken-row checks added the same day in a secondary Android user, and are **partly complete**: 28, 29, 31 and 33–36 pass, 35 (TalkBack) on 2026-10-17; 30 and 32 are **partly verified**, marked **◩** — the part that could be exercised was correct, while a named remainder could not be exercised at all, so a ◩ is **not** a pass. Nothing deviated from an expected result, so no check failed. Checks 37–43 for goal 1d (details in the [goal 1d device test](.kiro/specs/favicon-display-name/device-test.md)) all pass, run on 2026-10-13. Checks 44–51 for the manual icon refresh (details in the [manual icon refresh device test](.kiro/specs/favicon-manual-refresh/device-test.md)) were run on 2026-10-14 and all pass: 44–51, 49 also after the sign's translucent red backdrop was removed, and 51 (TalkBack) on 2026-10-17. Nothing deviated from an expected result, so no check failed. Checks 52–66 for the passkey trash (details in the [passkey trash device test](.kiro/specs/passkey-trash/device-test.md)) are **partly complete**: 52–58 and 61–66 pass, 63 (TalkBack) and 64 (RTL, with the ar-XB pseudolocale) on 2026-10-17; 59 (purge after 30 days) and 60 (countdown units) were not tested. Three deviations found during the run were fixed and their checks passed afterwards: rows jumped back before moving to the other section (53, 55, 61, 62), the *Delete now* row sprang back before the prompt covered it (56), and a swiped row flapped between the list and the Recently deleted section (66). Checks 67–83 for the welcome gate and Info page (details in the [welcome gate device test](.kiro/specs/welcome-gate-info-page/device-test.md)) were run on 2026-10-16 on Android 17 (build CP3A.261005.002.A1) and are **partly complete**: 67–81 pass, 76 (TalkBack) on 2026-10-17; 82 (unknown status) and 83 (no Credential Manager) are not producible on this phone; for 83 the shell may not change the Credential Manager flag. Nothing deviated from an expected result, so no check failed. Checks 84–86 for translations (details in the [translations device test](.kiro/specs/i18n/device-test.md)) were run on 2026-10-17 and all pass. Checks 87–99 for the thirteen further language variants (details in the [language variants device test](.kiro/specs/i18n-add-languages/device-test.md)): all were run on 2026-10-18 and pass. Checks 100–119 for the twenty more language variants (details in the [more language variants device test](.kiro/specs/i18n-more-languages/device-test.md)) were run on 2026-10-18 and all pass; each confirms with one or two texts on the Info page that Android picks the variant's folder. Checks 120–127 for the stored acceptance (details in the [stored acceptance device test](.kiro/specs/store-accepted-condition-text/device-test.md)) were run on 2026-10-19 and all pass, 121 again after the date line moved above the statement. Checks 128–164 for TOTP codes (details in the [TOTP codes device test](.kiro/specs/totp-codes/device-test.md)) have not been run yet. Checks 170–194 for the screen-lock gate, the setup step, the start view, the Settings tab, the Info tabs, the key-storage choice, the product name and the dark splash screen (details in the [setup step device test](.kiro/specs/setup-settings-info-tabs/device-test.md)) have not been run yet. *(Since 1i, the debug build is shown as "KeltKey Beta"; its package is still `net.keltsch.keltkey.dev`.)*

1. ✅ Install the dev APK, turn on *KeltKey Dev* under *Additional services*, and tap its settings gear: KeltKey must open. The onboarding screen then shows a green checkmark. *(Since 1g the gear opens the passkey list, the Info page or the Welcome page by the start rule, and the Setup header reads "KeltKey Dev is turned on" without a checkmark; see checks 71 and 73.)* *(Since goal 7 (TOTP codes), the gear opens the Codes view instead of the passkey list.)* *(Since 1i, the gear opens the setup step until setup is done and the start view after it, and the status line is on the Settings tab; see checks 174, 177 and 180.)*
2. ✅ On https://webauthn.io in Chrome, register via *Save another way → KeltKey Dev* and the biometric prompt.
3. ✅ Authenticate: the KeltKey entry appears, and the sign counter increases by 1 on a second sign-in. webauthn.io doesn't show the counter; use a site that shows the parsed authenticator data (`signatureCounter`).
4. ✅ Registering the same username again with KeltKey must be refused ("KeltKey already holds a passkey for this account on this website"). webauthn.io sends the existing passkey as *exclude credentials* on its own; there is no setting for it.
5. ✅ Delete the credential in the app: it must disappear from the system sheet.
6. ✅ BE=0 and BS=0: webauthn.io shows "device bound credential"; sites that show the authenticator data show `BE: false`, `BS: false`.
7. ⬜ Emulator (API 34+ Google APIs image with a PIN): note the reported security level, or whether creation is refused as software. *Not run yet.*
8. ✅ The security level in the list matches the device (*StrongBox* on StrongBox phones, otherwise *TEE*). If the "Secure-chip storage failed" dialog appears, the retry must succeed and show *TEE*. *StrongBox confirmed on Pixel 7; the dialog and TEE fallback have not occurred yet.*
9. ✅ A native app linked to its website via Digital Asset Links can use KeltKey passkeys (tested with Deutsche Bahn *DB Navigator*).
10. ✅ With the `KELTKEY_DEV_*` secrets set in GitHub, a CI-built APK installs over the previous one with `adb install -r`.
11. *Withdrawn: not needed.*
12. ✅ webauthn.io shows a newly registered KeltKey passkey as a "device-bound passkey", not "unknown discoverability" (`credProps`).
13. ✅ The KeltKey list shows each passkey's sign counter.
14. ✅ KeltKey entries in the system passkey selector show the KeltKey icon instead of the generic passkey icon.
15. ✅ On a computer, sign in by scanning the browser's passkey QR code with the phone and picking the KeltKey entry (tested with demo.yubico.com, bahn.de, github.com and webauthn.io).
16. ✅ On webauthn.io in Chrome with attestation **direct**: `fmt` is `android-key`, webauthn.io verifies the registration, and `credProps` still shows "device-bound passkey". Record the security level in the KeltKey list, the `attestationSecurityLevel` from webauthn.io's attestation details if shown, and the `requested=` and `x5c=` values from `adb logcat -s KeltKey` (details in the [goal 2 device test](.kiro/specs/android-key-attestation/device-test.md)). *Pixel 7: `android-key` with 5 certificates, StrongBox, verified by webauthn.io; also offline. A QR-code registration from a computer gets `none`, because CTAP2 does not pass the preference on.*
    - If the result is `none`, record the WARN reason. If logcat shows `requested=NONE`, the browser rewrote the preference and KeltKey behaved correctly.
    - Linkability: register twice with `direct` (two usernames) and record whether `x5c[1]` is byte-identical in both, from the raw registration response the RP shows. KeltKey never logs certificates.
    - Latency and network: note the time from tapping KeltKey to the biometric prompt for `direct` vs `none`; repeat `direct` once in airplane mode and record the format and any WARN.
    - RP-side rejection: if webauthn.io rejects the registration, record its error text and the subject and issuer of the last `x5c` certificate (`openssl x509 -inform DER -noout -subject -issuer`), then retry with another RP that shows attestation details.
17. ✅ With attestation **none**: `fmt` is `none`, and logcat shows `attestation=none` with no WARN line.
18. ✅ For the check-16 registration, the leaf certificate key equals the credential key and `attestationChallenge` equals `clientDataHash` (implied by a successful webauthn.io verification; optionally confirm with a certificate decoder). *Also confirmed with a certificate decoder.*
19. *Withdrawn: it checked a passkey created by an earlier build, and KeltKey has no upgrade path.*
20. ✅ A fresh install opens the list without a crash, and a new registration shows an "Attestation tag: …" line that matches its `tag=` and signs in. *Run 2026-10-12 on a Pixel 7.*
21. ✅ On webauthn.io in Chrome on the phone with attestation **direct**: `fmt` is `android-key`, logcat shows `clientDataHash=supplied`, `attestation=present("direct")`, `role=WEBAUTHN_CLIENT` and `tag=ANDROID_KEY_VIA_CLIENT`, and the list shows "android-key (handed to the browser)". *Phone side confirmed. webauthn.io never surfaced an `fmt` value, so the site-side evidence comes from demo.yubico.com instead (checks 24 and 25).*
22. ✅ The same with attestation **none**: the site receives `fmt` `none`, logcat shows `attestation=present("none")`, `decision=NONE_REQUESTED` and `tag=NONE`, with no WARN. Repeat checks 21 and 22 in both of Chrome's *Autofill services* modes. *Phone side confirmed, no WARN. The mode in use was "Autofill using another service"; check 21 was repeated under "Autofill using Google" with identical routing (`caller=com.android.chrome`, the `attestation` member present), so the mode does not change the routing. The `none` variant was not repeated, because the routing was the only variable at risk.*
23. ✅ A native-app registration (an app linked by Digital Asset Links, as in check 9) logs `clientDataHash=absent` and `role=APP`, and follows the RP's preference. *Confirmed with the PayPal app: `origin=null`, `clientDataHash=absent`, `role=APP`, `decision=NONE_REQUESTED`, `tag=NONE`. No app available to the maintainer requests `direct`, so the app path that attests is covered by unit tests only.*
24. ✅ **The decisive check.** A QR-code registration from a computer with attestation **direct** logs `clientDataHash=supplied` and `attestation=absent`, returns `fmt` `android-key` to the computer, and the list shows "android-key (handed to the browser)". Every other observed combination has a defined outcome in the device test. *Confirmed at demo.yubico.com, which shows the raw response: the site received `attestationFmt` `android-key` with a decodable StrongBox certificate chain and KeltKey's own AAGUID.*
25. ✅ The same with attestation **none**: KeltKey still attests (logcat), but the computer reports `fmt` `none`, because the remote browser dropped the statement. *Confirmed at demo.yubico.com: the phone logged `attestation=android-key`, `tag=ANDROID_KEY_VIA_CLIENT`, while the site received `attestationFmt` `none` with an empty `attStmt`.*
26. ✅ With *Send attestation when a site asks for it* off, a phone **direct** and a QR-code **direct** registration both give `none` and tag *none*, with no fallback WARN; the setting survives a force-stop. *Both gave `decision=SETTING_OFF`, `attestation=none`, `tag=NONE`, and demo.yubico.com received no statement. The app, the stored passkeys and the switch's own state all survive a force-stop (confirmed 2026-10-13).*
27. ✅ The info page shows the logo above the "KeltKey Dev" heading, larger than in the list; the list shows it left of the heading. Check both the light and the dark theme. *Both logos in place; the info-page logo and heading were centred afterwards at the maintainer's request. The logo is fine in dark mode too.*
28. ✅ The KeltKey icon sits on a plain **white** disc on the launcher, in the system passkey sheet and in the list row, in both the light and the dark theme.
29. ✅ Each list row is exactly two lines: icon spanning both lines, normalized name with 🪪 only on attested passkeys, username, no delete icon — and tapping anywhere on the row opens the detail screen. *(The chevron was removed afterwards, in #23.)* *(Since goal 7 (TOTP codes), the `verified` icon after the name replaces the 🪪.)*
30. ◩ The normalized name is right for a subdomain rpId, for a multi-label suffix (`login.acme.co.uk` → `acme.co.uk`) and for a site that supplied its own name. *Partly verified: every site the maintainer registered with supplies its own name, and all those rows are correct, so the derivation from a subdomain rpId was never exercised and rests on its unit tests.*
31. ✅ The detail card shows the icon in its own left column, all other content aligned with the name, and a label/value table whose labels end in `:` with the values sharing one column, including `URL:` with the real rpId; its top bar titles the screen with the same normalized name, on one line and ellipsized when long, and its delete icon is red in both the light and the dark theme.
32. ◩ Each of the six pill explanations (*StrongBox* / *TEE* / *Secure hardware*, *Attested* in its two variants, *Broken*) opens with its pill's label as the title and one sentence about that state only, has no button at all, closes on a scrim tap, a tap on itself and system back, and every pill is tappable over at least 48 dp; the *Attested* pill opens a different sentence depending on the passkey's attestation tag while keeping one "Attested" label, and neither sentence names another device or claims what the site received. *Partly verified: five of the six texts are confirmed, including the attested split and the broken pill, which is correct on a broken row with and without attestation and deletes nothing. The one text still unreachable is the direct attested variant, since every registration went through Chrome, a privileged caller, which always yields the "handed to the browser" tag.* *(Since 1g the via-client explanation has two sentences and the direct one says "attested to the site"; see check 74.)*
33. ✅ The back arrow and the system back gesture both return to the list with its scroll position intact, the detail screen survives rotation, and the sign counter and "Last used" update after a sign-in without an app restart.
34. ✅ A passkey — healthy or broken — is deleted in two taps from the list (row, then the top bar's delete action) plus the confirmation, which appears for a broken passkey too; no pill reaches the confirmation. *(Superseded by the trash, checks 52–66: there is no confirmation any more.)*
35. ✅ TalkBack announces a row's site and account as one actionable element, stays silent on the icon, reads 🪪 as "attested", announces a broken row as broken in words, and reads each explanation's own text. *Passed on 2026-10-17.* *(The chevron was removed afterwards, in #23.)* *(For broken and attested rows this holds from the passkey trash on, which merges the name line into the row, §8.1; see also check 63.)* *(Since goal 7 (TOTP codes), the `verified` icon replaces the 🪪; TalkBack still says "attested".)*
36. ✅ A broken passkey's name is struck through in the list and in the detail header, the username and 🪪 are not struck, no ❌ appears, a broken *and* attested row shows both cues, the detail screen's top-bar title shows the name unstruck while the header below it is struck, and the detail card shows the red *Broken* pill instead of a security-level pill while tapping it deletes nothing. *Broken rows were produced in a secondary Android user, where only throwaway passkeys are at risk — removing the screen lock there deletes each key's Keystore entry, so the rows go struck through at once and stay so after a new lock is set. The TalkBack sentence above belongs to check 35, which has since passed.* *(Since goal 7 (TOTP codes), the `verified` icon replaces the 🪪 and is not struck either.)*
37. ✅ A fresh install opens the list without a crash, and a new passkey shows the computed name.
38. ✅ Favicons appear for the maintainer's sites from the expected source, with logcat `Favicon:` lines naming the source, and ICO files decode. *ICO decoding is confirmed on the device, so no ICO parser of KeltKey's own is needed; oraclecloud.com, uncertain beforehand, got an icon too.*
39. ✅ A registration in airplane mode is as fast as before, shows the KeltKey icon and no error. *Logcat shows `Favicon: none for webauthn.io` with an `UnknownHostException` per source.*
40. ✅ The favicon chip matches the KeltKey chip's size and position in the list and the detail header, in the light and the dark theme. *Re-run after the full-size change: the favicon fills the chip, unclipped; no disc in the light theme, a disc in the text colour in the dark theme.*
41. ✅ The pencil and the rename dialog: the keyboard opens with the whole name selected; renaming, whitespace → "Default", both error texts, Cancel, outside tap, back, and rotation keeping the text. *The zero-width space and the right-to-left override cannot be typed on Gboard, so they were pasted.*
42. ✅ The system passkey sheet is unchanged: KeltKey icon and username, never the favicon or the custom name.
43. ✅ A broken passkey with a custom name is struck through around the stored name with 🪪 intact, and it can be renamed; TalkBack reads the pencil as "Edit name". *(Since goal 7 (TOTP codes), the `verified` icon replaces the 🪪 and stays intact.)*
44. ✅ **The refresh badge** — on a healthy passkey's detail page a small refresh glyph sits in the chip's bottom-end corner, over a favicon and over the KeltKey chip, in both themes; the chip itself does not move, and list rows show no badge.
45. ✅ **A refresh that finds a new icon** — a tap on the chip shows a spinner, logs one `Favicon refresh:` line, and the new icon then appears in the detail header and in the list row without an app restart or any message. *Logcat shows `Favicon refresh: webauthn.io from HTML_LINK, 128x128`.*
46. ✅ **The minimum visible spin, and a failure that changes nothing** — in airplane mode a tap still shows a clearly visible spin, logs `Favicon refresh: none for …`, and leaves the stored icon exactly as it was, with no message. *Logcat shows `Favicon refresh: none for webauthn.io` with an `UnknownHostException` per source; the icon was unchanged.*
47. ✅ **In-flight behaviour: further taps, rotation, leaving the screen, two at once** — taps during the spin are ignored, the spinner survives rotation and a trip to the list, two passkeys refresh independently, and a fetched icon still arrives after leaving the app.
48. ✅ **Touch target, alignment and font scale** — a tap anywhere on the chip starts the refresh, and at the default and the largest font size the pills and the table stay aligned under the name while list rows are unchanged.
49. ✅ **The broken passkey: inert chip, and a prohibition sign that is loud** — a broken passkey's chip carries a red prohibition sign, a ring and a diagonal bar only, in the list and on the detail page, louder than the strike-through; the row still opens, and on the detail page the chip does nothing. *Passed with a translucent red backdrop behind the sign, and again after the backdrop was removed as not needed.*
50. ✅ **The registration path is unchanged** — registration is as fast as before, still logs the bare `Favicon:` prefix, and nothing retries automatically.
51. ✅ **TalkBack on the tappable chip** — on a healthy passkey's detail page the chip is one button, "Refresh site icon" (while in flight "Refreshing site icon", disabled); list rows and a broken passkey's chip are unchanged and say "broken" once. *Passed on 2026-10-17.*
52. ✅ **Fresh install** — a fresh install opens its list without a crash, and a new registration works and signs in.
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
63. ✅ **TalkBack** — the section header is one heading that reads "collapsed" or "expanded" and toggles on a double tap; every row is one element, a ghost row adds "deleted, will be removed in 29 days", and the swipes are also offered as actions: "Delete" on working and broken rows, "Restore" and "Delete now" on a ghost, "Delete now" on a broken ghost. *Passed on 2026-10-17.*
64. ✅ **RTL** — with a right-to-left layout the gestures, the swipe backgrounds, the mark and the section header (text and arrow) mirror. *Passed on 2026-10-17 with the ar-XB pseudolocale, not a real RTL language; the app mirrors only since `android:supportsRtl` was added in #31.*
65. ✅ **Light and dark theme** — the section header and its arrow are clearly readable, the dimmed rows stay readable, the mark and the top-bar icons are clearly visible, and the swipe backgrounds and *Delete now* are tone-correct in both themes.
66. ✅ **No flapping after a swipe** — swiping working passkeys into the trash and back again and again, also quickly in succession and with the section expanded and collapsed, never makes a row flap between the main list and the Recently deleted section, and the header's count never jumps back and forth. *Passed after the fix in 1169277.*
67. ✅ **Fresh install and Clear storage** — after a fresh install, and again after *Clear storage*, KeltKey opens on the Welcome page without a top bar: logo, app name, the unchanged intro, the red card with its four paragraphs, an unticked checkbox and a disabled Continue; system back leaves the app without storing the acceptance, and after a force-stop the box is unticked again.
68. ✅ **No create target before acceptance** — before acceptance KeltKey is not listed under *Save another way* on the phone nor on the phone's sheet for a QR-code registration from a computer, and each create request logs `Service: welcome not accepted; no create entry`.
69. ✅ **Accepting** — the box and its label both toggle the checkbox, Continue is enabled exactly while it is ticked, and the tick survives a rotation; Continue opens the Info page with "← Info", whose back arrow and system back show the passkey list; the next start opens the list, and a registration offers KeltKey and succeeds without a restart. *(Since goal 7 (TOTP codes), back from the Info page and the next start go to the Codes view.)* *(Since 1i, Continue leads to the setup step while KeltKey is turned off and to the start view otherwise; see checks 174 and 176.)*
70. ✅ **Warning section and no way back** — at the bottom of the Info page, before *Show passkeys*, the red *Warning: there is no backup* section is collapsed with "Accepted" in its header; expanded, it shows the welcome page's four paragraphs without repeating the heading, then a checkmark and "I have another security key and do not rely on KeltKey Dev alone" with "confirmed on" and the date in italics below it, and no checkbox; no control withdraws the acceptance. *(Since the stored acceptance, the italic line "Confirmed on …:" stands above the statement, start-aligned; see check 121.)* *(Since goal 7 (TOTP codes), the Info page ends with Show codes and Show passkeys.)* *(Since 1i, both Info tabs end with the Warning section and the two buttons; see check 179.)*
71. ✅ **Setup section default** — Setup is collapsed with "KeltKey Dev is turned on" in its header while KeltKey is on and expanded with "Not turned on yet" while it is off, also after changing the status in the system settings with the Info page open; a tap toggles it and a manual toggle survives a rotation. *(Since 1i, the Info page has no Setup section; the status and the setup content are on the setup step and the Settings tab, and the off status reads "KeltKey is turned off"; see checks 174 and 180.)*
72. ✅ **Creating a passkey and Attestation** — *Creating a passkey* is the first section, always open, in plain text like the intro with its heading, its three steps and webauthn.io for a first try as plain text; Attestation, directly below Setup, is collapsed with "On" or "Off" in its header, its switch comes after the two explanation paragraphs and updates the header at once, and the choice survives a force-stop. *(Since 1i, Attestation is a section of the Settings tab with a collapsed explanation and its switch, and *Creating a passkey* is on the Info page's Passkeys tab; see checks 179 and 181.)*
73. ✅ **Entry points** — (i) opens the Info page, *Show passkeys* shows the list, and the system's settings gear opens the list while accepted and turned on, the Info page while accepted and turned off, and the Welcome page while not accepted. *(Since goal 7 (TOTP codes), Show passkeys opens the Passkeys view and the gear the Codes view.)* *(Since 1i, the gear opens the setup step while setup is pending and the start view once it is done, also while KeltKey is turned off; see checks 175 and 177.)*
74. ✅ **Texts** — every Welcome and Info text and both *Attested* pill explanations read as in design §8.1 with "KeltKey Dev" filled in, the Warning section's paragraphs are word for word the welcome page's, its checkmarked statement is the welcome checkbox's label and its date line reads "confirmed on" and a date, and the claim that registering the same account again replaces an earlier passkey appears nowhere in the app or the README. *(Since the stored acceptance, the date line reads "Confirmed on …:" above the statement; see check 121.)*
75. ✅ **Rotation** — every screen keeps its screen, the checkbox and the section expansion states across a rotation.
76. ✅ **TalkBack** — the (i) button reads "Info", the checkbox row is one element with its state, a disabled Continue is announced as disabled, the Setup, *Creating a passkey from a computer*, Attestation and Warning headers are headings reading their summary and "collapsed" / "expanded", and the Warning section's checkmarked statement with its date is one element read as "Accepted, I have another security key …, confirmed on …". *Passed on 2026-10-17. (Since the stored acceptance, it is read as "Confirmed on …: Accepted, …"; see check 127.)* *(Since 1i, the Info page has no Setup and no Attestation header; see check 191.)*
77. ✅ **Light and dark theme** — the red Welcome card and the red Warning section with its checkmark and date line, the plain *Creating a passkey* text, the outlined sections and the disabled Continue are readable and tone-correct in both themes.
78. ✅ **Creating a passkey from a computer** — between *Creating a passkey* and Setup, the section is collapsed with "Scan a QR code with this phone" in its header; expanded, it shows three steps, and following them for a registration from a computer creates a KeltKey passkey; how the phone's sheet offers KeltKey (directly or under *Save another way*) is recorded. *(Since 1i, the section is on the Info page's Passkeys tab, followed by the Warning section; see check 179.)*
79. ✅ **Scrolling to Setup and back to the top** — opened while KeltKey is turned off, right after *Continue* and by (i), the Info page shows Setup expanded with its top directly below the top bar, once: neither a rotation nor scrolling by hand brings it back; returning from the system settings with KeltKey turned on collapses Setup and scrolls to the top, returning with it still off keeps the position, and opened while KeltKey is on the page starts at the top. *(Part (h) run with Animator duration scale 10x: at normal speed the scroll is too fast for a tap or drag.)* *(Since 1i, the Info page never scrolls on its own; see check 179.)*
80. ✅ **Start screen on a fresh start** — accepted, KeltKey starts on the Info page with Setup expanded at the top while KeltKey is turned off and on the passkey list while it is on; back from that Info page shows the list, and returning to the open app from the system settings without turning KeltKey on stays on the list. *(Since goal 7 (TOTP codes), back from that Info page and the next start go to the Codes view.)* *(Since 1i, an accepted start opens the setup step until setup is done and the start view after it, also while KeltKey is turned off; see checks 175 and 177.)*
81. ✅ **Confirmation date** — the date line is italic, starts where the statement's text starts (not under the checkmark), shows the day of the confirmation without a time in the phone's date format, follows a change of the phone's language, and keeps the same date after a restart on a later day.
82. ⬜ **Unknown status** — if Android does not answer whether KeltKey is turned on, Setup's header reads "Status unknown" in the normal colour, Setup is expanded on the Info page without the page scrolling to it and shows no extra button or hint, and a fresh start opens the passkey list; probably not producible on the Pixel 7. *Not producible on the Pixel 7 (Android 17).* *(Since goal 7 (TOTP codes), a fresh start with unknown status opens the Codes view.)* *(Since 1i, an unknown status before setup is done shows the setup step; see check 192.)*
83. ⬜ **No Credential Manager** — on a phone without Android's Credential Manager, KeltKey shows only its logo, its name and a red message that it cannot be used at the moment, with a suggestion to restart the phone or check for an update, before any Welcome page, with no action but leaving the app; probably not producible on the Pixel 7. *Not producible on the Pixel 7 (Android 17): the shell may not change the `enable_credential_manager` flag.*
84. ✅ **German texts by locale resolution** — with the system language *Deutsch (Österreich)*, and separately with the app language `de` without a region, KeltKey shows its German texts on every screen, in the biometric prompt and in its entry in the passkey sheet, addressing the user as "du", with the quoted Android labels as the phone shows them and no truncated text.
85. ✅ **Per-app language picker** — *Settings → Apps → KeltKey → Language* offers English and Deutsch, Deutsch with all its regions; switching between them changes KeltKey's texts, including those in the passkey sheets and the biometric prompt.
86. ✅ **`ar-XB` only for developers** — the debug build's per-app picker offers `ar-XB` (mirrored pseudo-text) only with Developer options on; it is not offered with Developer options off.
87. ✅ **French (France)** — as system language, as app language (`fr-FR`) and from the per-app picker, KeltKey shows its French (France) texts for `fr`, `fr-BE` and `fr-CH`, and the Android labels it quotes match the phone's UI in that language.
88. ✅ **French (Canada)** — as system language, as app language (`fr-CA`) and from the per-app picker, KeltKey shows its French (Canada) texts for `fr-CA` (a bare `fr` gives French (France)), and the Android labels it quotes match the phone's UI in that language.
89. ✅ **German (Switzerland)** — as system language, as app language (`de-CH`) and from the per-app picker, KeltKey shows its German (Switzerland) texts for `de-CH`, with no "ß" and «…» (`de`, `de-AT` and `de-LI` give German (Germany)), and the Android labels it quotes match the phone's UI in that language.
90. ✅ **English (UK)** — as system language, as app language (`en-GB`) and from the per-app picker, KeltKey shows its English (UK) texts for `en-GB` and `en-AU` (a bare `en` gives US English), and the Android labels it quotes match the phone's UI in that language. *(Since the twenty more language variants added `values-en-rCA/`, a bare `en` gives English (Canada); confirmed in check 100.)*
91. ✅ **Italian** — as system language, as app language (`it-IT`) and from the per-app picker, KeltKey shows its Italian texts for `it` and `it-CH`, and the Android labels it quotes match the phone's UI in that language.
92. ✅ **Spanish (Spain)** — as system language, as app language (`es-ES`) and from the per-app picker, KeltKey shows its Spanish (Spain) texts for `es` (`es-MX` and the other Latin American regions give Spanish (Latin America), check 99), and the Android labels it quotes match the phone's UI in that language.
93. ✅ **Catalan** — as system language, as app language (`ca-ES`) and from the per-app picker, KeltKey shows its Catalan texts for `ca`, and the Android labels it quotes match the phone's UI in that language.
94. ✅ **Portuguese (Portugal)** — as system language, as app language (`pt-PT`) and from the per-app picker, KeltKey shows its Portuguese (Portugal) texts for `pt-PT` (a bare `pt` gives Portuguese (Brazil)), and the Android labels it quotes match the phone's UI in that language.
95. ✅ **Portuguese (Brazil)** — as system language, as app language (`pt-BR`) and from the per-app picker, KeltKey shows its Portuguese (Brazil) texts for `pt` and `pt-BR`, and the Android labels it quotes match the phone's UI in that language.
96. ✅ **Norwegian Bokmål** — as system language, as app language (`nb-NO`) and from the per-app picker, KeltKey shows its Norwegian Bokmål texts for `nb` (`nn` and a bare `no` give US English), and the Android labels it quotes match the phone's UI in that language.
97. ✅ **Danish** — as system language, as app language (`da-DK`) and from the per-app picker, KeltKey shows its Danish texts for `da`, and the Android labels it quotes match the phone's UI in that language.
98. ✅ **Swedish** — as system language, as app language (`sv-SE`) and from the per-app picker, KeltKey shows its Swedish texts for `sv` and `sv-FI`, and the Android labels it quotes match the phone's UI in that language.
99. ✅ **Spanish (Latin America)** — as system language, as app language (`es-US`) and from the per-app picker, KeltKey shows its Spanish (Latin America) texts for `es-MX`, `es-US`, `es-AR` and `es-419` (a bare `es` and `es-ES` give Spanish (Spain)), and the Android labels it quotes match the phone's UI in that language.
100. ✅ **English (Canada)** — with the app language `en-CA` and with a bare `en`, the Info page shows “Save another way” in curly double quotes and "account’s" with a curly apostrophe; `en-US` gives US English (straight quotes), and `en-GB`, `en-IN` and `en-AU` give English (UK) (‘…’ and a spaced en dash).
101. ✅ **Dutch** — with the app language `nl-NL`, the Info page heading reads "Een toegangssleutel maken" and step 3 ‘Op een andere manier opslaan’.
102. ✅ **Finnish** — with the app language `fi-FI`, the Info page heading reads "Avainkoodin luominen" and step 3 ”Tallenna eri tavalla”.
103. ✅ **Polish** — with the app language `pl-PL`, the Info page heading reads "Tworzenie klucza dostępu" and step 3 „Zapisz w inny sposób”.
104. ✅ **Czech** — with the app language `cs-CZ`, the Info page heading reads "Vytvoření přístupového klíče" and step 3 „Uložit jinak“.
105. ✅ **Slovak** — with the app language `sk-SK`, the Info page heading reads "Vytvorenie prístupového kľúča" and step 3 „Uložiť inak“.
106. ✅ **Ukrainian** — with the app language `uk-UA`, the Info page heading reads "Створення ключа доступу" and step 3 «Зберегти інший спосіб».
107. ✅ **Romanian** — with the app language `ro-RO`, the Info page heading reads "Crearea unei chei de acces" and step 3 „Salvează altfel”.
108. ✅ **Hungarian** — with the app language `hu-HU`, the Info page heading reads "Azonosítókulcs létrehozása" and step 3 „Mentés más módon”.
109. ✅ **Turkish** — with the app language `tr-TR`, the Info page heading reads "Geçiş anahtarı oluşturma" and step 3 “Başka şekilde kaydet”.
110. ✅ **Greek** — with the app language `el-GR`, the Info page heading reads "Δημιουργία κλειδιού πρόσβασης" and step 3 «Αποθ. με άλλο τρόπο».
111. ✅ **Japanese** — with the app language `ja-JP`, the Info page heading reads "パスキーの作成" and step 3 「別の方法を保存」.
112. ✅ **Korean** — with the app language `ko-KR`, the Info page heading reads "패스키 만들기" and step 3 ‘다른 방법으로 저장하기’.
113. ✅ **Chinese (Simplified)** — with the app language `zh-CN`, the Info page heading reads "创建通行密钥" and step 3 “换一种方式保存” (Traditional Chinese: "建立密碼金鑰" / "建立密鑰" and 「…」).
114. ✅ **Chinese (Traditional, Taiwan)** — with the app language `zh-TW`, the Info page heading reads "建立密碼金鑰", step 3 "輕觸" and the introduction "安全硬體" (Hong Kong: "建立密鑰", "輕按", "安全硬件").
115. ✅ **Chinese (Traditional, Hong Kong)** — with the app language `zh-HK`, the Info page heading reads "建立密鑰", step 3 "輕按" and the introduction "安全硬件" (Taiwan: "建立密碼金鑰", "輕觸", "安全硬體").
116. ✅ **Indonesian** — with the app language `id-ID`, the Info page heading reads "Membuat kunci sandi" and step 3 “Simpan dengan cara lain”.
117. ✅ **Vietnamese** — with the app language `vi-VN`, the Info page heading reads "Tạo khoá truy cập" and step 3 “Lưu theo cách khác”.
118. ✅ **Arabic** — with the app language `ar`, the Info page heading reads "إنشاء مفتاح مرور", step 3 «الحفظ بطريقة أخرى», and the layout is mirrored (back arrow on the right).
119. ✅ **Hebrew** — with the app language `he-IL`, the Info page heading reads "יצירת מפתח גישה", step 3 "שמירה בדרך אחרת", and the layout is mirrored (back arrow on the right).
120. ✅ **Fresh install shows the gate; acceptance stores three values** — after accepting under German, the record holds the time, the German checkbox text and the debug reference hash `32abd2443e1880ea`, also in the logcat line.
121. ✅ **Info page shows the accepted text and date** — the Warning section ends in the line "Bestätigt am" with today's date and a colon, start-aligned, and below it exactly the German statement that was ticked, checkmarked; *KeltKey Dev* is offered under "Save another way".
122. ✅ **A locale change leaves the shown text unchanged** — under English and French the checkmarked statement stays the German text that was accepted.
123. ✅ **A changed en_US text shows the gate exactly as the first time and keeps the record** — the Welcome page looks like the first visit, the record is unchanged and no create entry is offered.
124. ✅ **The old record still validates until a new acceptance** — after restoring the en_US text without accepting, KeltKey starts past the Welcome page with the old statement and date.
125. ✅ **Re-accepting overwrites the record** — accepting after an en_US change stores a new time, text and reference hash, shown on the Info page.
126. ✅ **A translation-only change does not show the gate** — editing only the German translation keeps the record and shows no Welcome page.
127. ✅ **TalkBack reads the date line first; right-to-left layout** — TalkBack reads the date line and the statement as one element, "Confirmed on …: Accepted, …"; under Arabic the date line starts at the right edge above the statement.
128. ⬜ **Fresh install, Welcome statement and backup note** — installing over an older build crashes at start as the upgrade note says; a fresh install shows the Welcome texts and the statement naming TOTP codes, and the Info page's Warning section shows them word for word with today's date.
129. ⬜ **Navigation bar and start screen** — KeltKey opens on the Codes view with *Search codes*, the empty text, "+" and the bar (*Codes*, *Passkeys*); a horizontal swipe never switches views; with KeltKey turned off a fresh start opens the Info page, whose back shows the Codes view. *(Since 1i, the bar reads *Passkeys*, *Codes*, *Settings*, KeltKey opens on the start view, *Passkeys* by default, and with KeltKey turned off a fresh start opens the setup step until setup is done; see checks 176, 177 and 178.)*
130. ⬜ **Search fields per view** — each view keeps its own search text through view switches, rotation, the Info page and management, filters only its own list, and is empty after a force-stop.
131. ⬜ **Info page exits and the two buttons** — back returns to the view the Info page was opened from; the page ends with *Show codes* above *Show passkeys*; there is no camera button. *(Since 1i, each Info tab ends with *Show passkeys* above *Show codes*; see check 179.)*
132. ⬜ **Camera permission** — "+" opens the camera screen and asks at once; a rotation keeps the one dialog; a permanent denial makes "+" open the text screen and the camera screen offer *Open camera settings*; the permission is asked nowhere else.
133. ⬜ **Scanning a TOTP QR code and the check screen** — a scanned code shows the prompt and the check code matching `oathtool`; *Code accepted* saves it with the camera icon after its name and the pills *StrongBox* and *Camera*.
134. ⬜ **StrongBox and TEE per algorithm** — SHA-256 and SHA-512 codes match `oathtool`; record whether StrongBox accepted each import; no entry is saved as software.
135. ⬜ **Code rejected, retry; the stop offer; Try StrongBox again** — a retry shows the TEE code; the third offers *Stop using StrongBox for SHA-1* / *Keep trying*; the (i) menu's *Try StrongBox again for SHA-1* makes the next add use StrongBox. *(Since 1i, there is no stop offer: the third rejection switches SHA-1 to *TEE* in the Settings section *Key storage for codes* and the check screen says so; see checks 185 and 186.)*
136. ⬜ **Check screen: expiry, cancelled prompt, cancel, back, background and process death** — expiry offers *Show new code*; a cancelled prompt offers *Show code*; cancel, back, Home and a force-stop save nothing and discard the keys.
137. ⬜ **Typing an entry** — the form validates on *Continue* with the listed errors, accepts lower case, spaces and hyphens, masks the secret again after a rotation, and saves a *Typed* entry whose site icon arrives from its domain.
138. ⬜ **Importing a Google Authenticator export** — an export is imported without check screen or prompt, into the TEE, with the report of imported and skipped HOTP accounts; duplicates are added.
139. ⬜ **Multi-part export, left and resumed** — each part imports at once, a rescanned part shows the duplicate message, and a batch left after its first part continues later until every account is in the list once.
140. ⬜ **QR codes KeltKey refuses** — HOTP, an invalid TOTP and a plain URL each show their message with *Scan again*; nothing is saved and the scanned text is never logged.
141. ⬜ **Showing a code: open and close rules** — a confirmed tap opens the row with the code and the countdown bar; at most one row is open; a tap elsewhere and expiry close it; *Last used* records the time.
142. ⬜ **Rotation and background with an open row** — rotations keep the open row and its countdown; Home, the Info page and the view switch close it.
143. ⬜ **FLAG_SECURE** — screenshots and the recents thumbnail are blocked exactly while a code is shown.
144. ⬜ **Copying and clearing the clipboard** — KeltKey clears its own clip one period after expiry while in front, on return from the background, and when a new code is shown; another app's clip is left alone.
145. ⬜ **Codes trash** — swipes and the delete icon trash codes into the Codes view's own *Recently deleted* section; an open ghost row shows the red warning; restore and *Delete now* with its prompt work as for passkeys.
146. ⬜ **Broken codes** — after removing the screen lock, codes show the broken cues; a tap opens *Key destroyed* without a prompt, copy or bar; swipes delete them at once.
147. ⬜ **Management screen: rename, domain and site icon** — the management screen shows the pills and properties; rename and *Default* work; invalid domains are refused, an IDN is stored as punycode, a domain fetches its icon, and clearing it restores the KeltKey icon.
148. ⬜ **Order and same names** — the list is sorted case- and accent-insensitively, and every same-named entry but the oldest shows its creation date in italics.
149. ⬜ **TalkBack** — rows, the code, copy and "…" read as specified; another row, the bar, "+", (i) and focusing the search field close an open row; the *Recently deleted* header leaves it open until expiry.
150. ⬜ **RTL** — under ar-XB the Codes view, open rows, the countdown bar, swipes and back arrows are mirrored.
151. ⬜ **Light and dark theme** — every Codes screen is readable in both themes, and the ghost and broken open rows' reds are distinguishable.
152. ⬜ **Translations** — in every catalog folder the navigation bar's *Codes* item and the code search field show that folder's texts (table in the device test).
153. ⬜ **Code grammar in French, Spanish and German** — a trashed code's *Deleted* explanation and TalkBack words agree with the language's word for a code, not for a passkey.
154. ⬜ **A code from the gallery** — *Use a picture instead* on the camera and the text screen opens Android's photo picker without asking for a permission; a cancelled picker changes nothing; a picked code reaches the check screen with the card to delete the picture and is saved with the gallery icon and the pill *Gallery*.
155. ⬜ **An export from several pictures** — the pictures of a multi-part export are imported without a check screen, with the skipped pictures and the progress in the report and the red card to delete every picture, until every account is in the list once with the imported icon.
156. ⬜ **Pictures KeltKey refuses** — a picture without a QR code, an HOTP code and an invalid TOTP each show their message with *Done*; there is no reminder card and nothing is saved.
157. ⬜ **A shared image from Chrome** — *Share image* opens KeltKey's own window on the check screen from any screen, with the card to delete the picture; the code is saved with the share icon and the pill *Shared*; reopening from the recents screen does not read the share again.
158. ⬜ **Several shared images** — an export shared from the Files app is imported as from the gallery; 21 pictures give "KeltKey reads at most 20 pictures at once." and none is read; a rotation keeps the result.
159. ⬜ **Links** — `otpauth://` and `otpauth-migration://` links open KeltKey: a code reaches the check screen, an export is imported, HOTP and an invalid link show their message; logcat never shows the link, and the recents screen shows no extra KeltKey entry.
160. ⬜ **The Welcome gate for shares and links** — before acceptance a share or a link shows the Welcome page, and nothing is read or saved.
161. ⬜ **The five origins in the list and on the management screen** — each entry shows its origin icon after its name (camera, gallery, share, keyboard, and `install_mobile` for every imported entry) and the matching pill and *Origin* row; TalkBack reads name, origin and username, for example "Alpha, Camera, alice@example.com".
162. ⬜ **The passkey `verified` icon** — an attested passkey shows the `verified` icon after its name in the list and the detail header, no 🪪 appears anywhere, *Attestation tag:* shows the plain tag, and TalkBack still says "attested".
163. ⬜ **Icons in both themes and in RTL** — every icon is clearly visible in the light and the dark theme and about as tall as the name's letters; under ar-XB the icons sit to the left of the name and are not mirrored.
164. ⬜ **Translations of the new texts** — in every catalog folder the *Use a picture instead* button and the *Camera* origin pill show that folder's texts (table in the device test).
165. ⬜ **Same-phone check screen, reminder after the save, link without a check** — the check screen survives a switch to the browser; the delete-the-picture reminder appears after *Code accepted* and stays until *OK*; a single code from a link is saved without a check screen and its management screen opens.
166. ⬜ **Origin pills, table texts and the copies box** — each origin pill shows its icon before its word, *Origin:* spells the origin out, and the collapsed *Where copies of this key may exist* box lists the copies for that origin.
167. ⬜ **Site icon offer** — a code with an `image` parameter (created on [verifyr.com](https://www.verifyr.com/en/otp/check)) or a domain-like issuer offers *Download the icon* and *Set the domain to …* after the save, both unticked; only what is ticked happens.
168. ⬜ **Where the advice appears** — no advice text on the camera and text screens; the backup reminder with a warning sign sits directly above *Code accepted* and at the top of a link code's dialog; an import report is followed by its advice.
169. ⬜ **StrongBox or TEE instead of "secure hardware"** — every text that said "secure hardware" names the phone's StrongBox or TEE, with the long forms where there is room; the unknown-level pill reads *StrongBox or TEE*.
170. ⬜ **Screen-lock gate on a fresh install** — without a screen lock, a fresh install shows only the screen-lock gate: logo and app name, *Screen lock needed*, the StrongBox-or-TEE text and *Set screen lock*, no red note; back leaves the app and reopening shows the gate again. On a phone without a Credential Manager the blocking screen comes first instead.
171. ⬜ **Setting the screen lock from the gate** — *Set screen lock* opens Android's screen-lock picker; returning without a lock keeps the gate, returning with one shows the Welcome page without a tap.
172. ⬜ **Keys destroyed by removing the lock** — with entries stored, removing the lock shows the gate with the red note *Keys destroyed*; after setting a lock again the start view opens with the entries shown as broken.
173. ⬜ **Splash screen in both themes** — the splash screen's background is black in the dark theme and unchanged in the light theme.
174. ⬜ **Setup step after the Welcome page** — after acceptance with KeltKey Beta turned off, the setup step shows logo, app name, *Setup*, the intro, "KeltKey is turned off", the steps, *Open passkey settings* and both hints, without back arrow, skip or navigation bar.
175. ⬜ **No way past the setup step** — back leaves the app; reopening, rotating and a fresh start show the setup step again.
176. ⬜ **Finishing setup** — after turning KeltKey Beta on and returning, the *Passkeys* tab opens without a tap, never the Info page, and the setup flag is stored; back leaves the app.
177. ⬜ **Start once set up** — a fresh start opens *Passkeys* with KeltKey Beta turned on and turned off, never the setup step, Info or Settings.
178. ⬜ **Tabs and one top bar** — *Passkeys*, *Codes*, *Settings* in that order, each with the same top bar with "KeltKey Beta" and (i), which opens Info directly; search texts and *Recently deleted* expansion survive tab switches, Info and rotation.
179. ⬜ **Info tabs** — *Passkeys* and *Codes* tabs with logo and "KeltKey Beta", opening on the tab of the view (i) was tapped on (*Passkeys* from Settings), with symmetric intros without "also", each ending with the collapsed red Warning and *Show passkeys* above *Show codes*; no Setup, no Attestation, no automatic scrolling; back returns to that tab.
180. ⬜ **Settings tab: section headers and Passkey provider** — five sections, *Passkey provider*, *Attestation*, *TOTP codes*, *Key storage for codes*, *Start view*, each one collapsible header with its heading (no *Explanation* row), its controls always below; turned on, a check-circle with "KeltKey is turned on" and *Open passkey settings* as the explanation's last item; turned off, a warning icon with "KeltKey is turned off" and *Open passkey settings* below the header; expansions survive rotation, tab switches and Info, not a fresh start.
181. ⬜ **Settings tab: Attestation** — the explanation shows both attestation paragraphs, the switch stays below the collapsed header, the label and the switch both toggle it, and with it off a new passkey is tagged *none*.
182. ⬜ **Turning TOTP codes off and on** — off, the bar reads *Passkeys*, *Settings*, Info keeps the *Codes* tab without *Show codes*, and the controls of *Key storage for codes* and *Start view* are disabled while their headers still expand; on again, every code is back unchanged.
183. ⬜ **Shares and links while TOTP codes are off** — a shared picture, an `otpauth://` and an `otpauth-migration://` link each open the start view of KeltKey Beta and add nothing, with `Receive: dropped (TOTP codes turned off)` in the log.
184. ⬜ **Start view** — the explanation of the *Start view* section and the segmented button *Passkeys* | *Codes* with *Passkeys* selected after installation; with *Codes*, a fresh start opens *Codes*, with TOTP codes off *Passkeys*.
185. ⬜ **Key storage for codes by hand** — SHA-1, SHA-256 and SHA-512 each on *StrongBox* after installation; with SHA-1 on *TEE* a new SHA-1 code uses the TEE key, tapping the selected option changes nothing, on *StrongBox* again the StrongBox key; existing codes keep their security level.
186. ⬜ **Automatic switch to TEE after three rejections** — no dialog; after the third *Code rejected, retry* the check screen's panel says KeltKey no longer tries StrongBox for SHA-1 and that it can be switched back in Settings, the TEE prompt follows by itself, and SHA-1 shows *TEE* in *Key storage for codes* until switched back.
187. ⬜ **Direct StrongBox import failure** — not producible on a Pixel 7; on a phone whose StrongBox rejects an import, the check screen opens on the TEE key with its panel and the algorithm shows *TEE*.
188. ⬜ **Badge and card** — with KeltKey Beta turned off after setup, a red dot on *Settings* on all three tabs and a red card with *Open passkey settings* and a close button on *Passkeys* and *Codes*; *Open passkey settings* opens Android's passkey settings directly, not the Settings tab.
189. ⬜ **Dismissing the card** — a closed card stays gone on both lists across rotation and Info, the badge stays; it is back after a fresh start.
190. ⬜ **Back on** — the card's *Open passkey settings*, turning KeltKey Beta on and returning remove the badge and the card, and *Settings* shows the check-circle with "KeltKey is turned on" and no button below the header.
191. ⬜ **TalkBack** — the Settings item reads "Settings" with "KeltKey is turned off", the close button reads "Dismiss", the Info tabs read as tabs, each Settings section header reads its heading as a heading with its state and "show" / "hide", switch rows and segmented buttons read their state, the algorithm label comes before its options.
192. ⬜ **Unknown status before setup** — not producible on Android 17; with an unknown status the setup step shows *Continue* only after *Open passkey settings*, and it leads to the start view; the Settings tab then shows no status text, only *Open passkey settings*.
193. ⬜ **Product name and app name** — "KeltKey Beta" in the launcher, the top bars, the large headers, the system sheet, *Additional services* and the texts quoting them; "KeltKey" in every other text; "KeltKey Dev" nowhere.
194. ⬜ **Upgrade keeps the data** — run first: installing the new KeltKey Beta over the KeltKey Dev from before this change keeps every passkey, code and setting, changes the launcher label to "KeltKey Beta", asks once for the Welcome acceptance and then opens the start view without the setup step; SHA-256, stopped before, shows *TEE*.

## License

[MIT](LICENSE) © 2026 Joachim Keltsch

The trash icons (`app/src/main/res/drawable/ic_auto_delete.xml`, `ic_delete_forever.xml`, `ic_restore_from_trash.xml`) and the ten icons for TOTP codes and passkeys (`ic_pin.xml`, `ic_passkey.xml`, `ic_content_copy.xml`, `ic_more_horiz.xml`, `ic_photo_camera.xml`, `ic_photo_library.xml`, `ic_share.xml`, `ic_keyboard.xml`, `ic_install_mobile.xml`, `ic_verified.xml`) are [Material Symbols](https://github.com/google/material-design-icons) by Google, under the [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0).

QR codes are decoded with [ZXing](https://github.com/zxing/zxing) (`com.google.zxing:core`) and the camera is driven by [CameraX](https://developer.android.com/jetpack/androidx/releases/camera), both under the [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0).

## AI assistance

This project is developed with AI assistance ([Kiro](https://kiro.dev)).
