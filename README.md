<p align="center">
  <img src="design/logo-transparent.svg" width="240" alt="KeltKey logo: a trinity knot woven through the bow of a key">
</p>

# KeltKey

**KeltKey is a FIDO2 security key and TOTP authenticator for Android. It keeps your passkeys and the secret keys of your TOTP codes in your phone's security chip (StrongBox) or in its trusted execution environment (TEE).**

KeltKey is in development and not yet in an app store. For how it is built and how it works inside, see the [technical README](TECHNICAL.md).

## Why

This way, KeltKey protects your keys about as well as a physical security key, without you having to buy one: your keys cannot leave StrongBox or the TEE.

This security comes at a price: because your keys cannot leave the hardware, you **cannot export**, sync or back them up.

## How

KeltKey gives your keys the highest protection your phone's hardware can offer:

- Each key is kept at least in the phone's trusted execution environment (**TEE**), and in its security chip (**StrongBox**) where possible. StrongBox is a separate chip built to resist even physical attacks; the TEE is a protected area of the main processor.
- StrongBox and the TEE never release a key, not even to KeltKey or to Android backup.

KeltKey does not store passwords. Keep using your password manager for them; KeltKey works next to it.

## No backup

Just like with a physical security key or a hardware security token, your keys cannot be backed up. **Make sure you can sign in to every account you use with KeltKey even without the phone KeltKey is installed on**, for example with a physical security key or a hardware security token, with KeltKey on another device, or with recovery codes kept in a safe place. KeltKey adds convenience on that phone, but it must never be your only way to sign in.

If you want your passkeys synced, use the password manager that comes with your phone instead, and for synced TOTP codes an authenticator app that syncs. KeltKey deliberately keeps every key locked in your phone's hardware, so no key can ever be shared, just like with a physical security key or a hardware security token.

KeltKey asks you to confirm this on its Welcome page before it adds any passkey or TOTP code, and again whenever the wording of that confirmation changes. See also [how you can lose your passkeys and TOTP codes](#how-you-can-lose-your-passkeys-and-totp-codes).

## What you need

- An Android phone with **Android 14 or newer** and a **screen lock** (PIN, pattern or password).
- Ideally a phone with a **StrongBox** security chip, for example a Pixel 3 or newer. Other phones use the TEE.
- A phone whose trusted execution environment (TEE) works as Android requires. On other phones KeltKey shows only a screen saying that it cannot be used.
- A real phone. Emulators usually only offer keys in software, and KeltKey refuses those.

## Getting KeltKey

Until KeltKey is in an app store, you install the developer build without logging, which Android shows as **KeltKey Dev**:

1. **Download the APK.** On GitHub, open this repository's *Actions* tab and choose the *build-apk* workflow. Pick the latest successful run on the branch `main`, download the `keltkey-dev-nolog-apk` artifact from *Artifacts* and unzip it. It holds `app.keltkey.dev-nolog.apk`. You need to be signed in to GitHub to download it.
2. **Turn on developer options** on the phone: *Settings › About phone*, tap *Build number* 7 times.
3. **Turn on debugging:** *Settings › System › Developer options › USB debugging* (or *Wireless debugging*, then `adb pair` on your computer).
4. Connect the phone and run:

   ```sh
   adb install -r app.keltkey.dev-nolog.apk
   ```

   `-r` updates an existing install and keeps your passkeys and codes. Android accepts the update only if the APK is signed with the same key as the installed one.

## Setting up

1. **Open KeltKey.** If the phone has no screen lock, KeltKey asks you to set one first: all its keys need a screen lock. Tap **Set screen lock**, set one and return.
2. **Welcome page.** Read the warning that your keys cannot be backed up. Tick **I do not rely on KeltKey alone: …** and tap **Continue**. Until you do, KeltKey creates no passkeys and adds no TOTP codes.
3. **Setup step.** Tap **Open passkey settings** (or go to *Settings › Passwords, passkeys & accounts*).
   - Leave your password manager as the *Preferred service*.
   - Turn on **KeltKey Dev** under *Additional services*. Android limits how many services can be on at once, usually 5.
4. **Return to KeltKey.** If notifications are off, KeltKey asks for them once: tap **Allow** so KeltKey can tell you when an app wants a passkey (or **Not now**).
5. KeltKey then opens on the **Passkeys** tab.

If you later turn KeltKey off in Android's settings, a red card on the Passkeys and Codes tabs and a badge on the Settings tab remind you, with a button to turn it on again, and the badge also shows while KeltKey's notifications are off.

## Creating your first passkey

Try it on webauthn.io:

1. In Chrome on the phone, open https://webauthn.io, enter a user name and tap **Register**.
2. Android offers your password manager first. Tap **Save another way → KeltKey Dev**, then confirm with your fingerprint, face or screen lock.
3. Tap **Authenticate** and pick the KeltKey entry. Every sign-in asks for your fingerprint, face or screen lock again.

Apps and other websites work the same way: when a site offers to create a passkey, choose KeltKey.

## Using a passkey in an app

When you sign in to an app (not a browser) with a passkey, or create one in an app, KeltKey checks that the app belongs to the site: right after your fingerprint, face or screen lock it downloads the site's list of allowed apps, while it shows *Downloading the list of allowed apps from …* with **Cancel**. If the list does not name the app, KeltKey does not hand over the passkey.

An app that the site's stored list does not name yet is offered nothing. If you have a passkey for that site, KeltKey shows one notification per app, *‹App› wants to use passkeys for N sites.*, with **Check**. **Check** lists the sites and offers:

- **Download:** KeltKey downloads the list of allowed apps from every listed site and shows, per site, whether the app may now use your passkey there.
- **Reject:** KeltKey removes the listed sites from the app's request and downloads nothing.

Apps rarely ask for more than one site, and the dialog says so; from four sites on it warns that the app may be probing which accounts you have.

A browser that is not on KeltKey's list of trusted browsers is offered nothing. If you have a passkey for the site, KeltKey shows a notification that it does not accept passkey requests from that browser.

You can make these notifications silent in Android's notification settings: long-press the notification, or tap **Open notification settings** in the Settings tab.

## Signing in on a computer

You can also use a KeltKey passkey to sign in on a computer. Android and Google Play services handle the connection; KeltKey supplies the passkey.

1. In the computer's browser, choose to sign in with a passkey. When the browser offers a phone or another device, pick it. It shows a QR code.
2. Scan the QR code with the phone's camera. Bluetooth must be on, on both devices.
3. Pick the KeltKey entry on the phone and confirm with your fingerprint, face or screen lock.

Creating a passkey from a computer works the same way.

## Your passkeys

The **Passkeys** tab lists your passkeys, sorted by name. Each row shows the site's icon, its name and your account name. A verified badge (a rosette with a checkmark) after the name means the passkey was created with proof that its key is kept in StrongBox or the TEE (attestation). Use *Search passkeys* to filter by site.

Tap a row to open the passkey's details: when it was created and last used, its sign counter and the site's address. There you can:

- **rename** it with the pencil (an empty name restores the original one);
- **fetch the site's icon again** by tapping the icon (KeltKey asks for confirmation first unless *Confirm before downloading a site icon* is off);
- **move it to the trash** with the red trash icon.

Tap any coloured label (pill) to see what it means.

A passkey whose key is gone, for example after the screen lock was removed, has its name **struck through** and is marked *Broken*. It cannot be used any more. Its details show how to set up a new passkey at the site.

## TOTP codes

The **Codes** tab holds your TOTP codes: the short one-time codes that many sites ask for when you sign in.

### Adding a code

Tap **+**. KeltKey opens the camera to scan the QR code the site shows. Instead you can:

- tap *Use text instead* and type the secret key and the account details;
- tap *Use a picture instead* and pick a screenshot or photo of the QR code;
- share a picture with KeltKey from another app (*Share › KeltKey*), or tap an `otpauth://` link.

KeltKey then shows the first code of the new key. Enter it at the site to finish turning on two-factor authentication; most sites ask for such a code. When the site accepts it, tap **Confirm** to save the code in KeltKey. If the site rejects it, tap **Cancel**, and nothing is saved. If the code expires before you have entered it, tap *Show new code*. After adding a code from a picture, delete the picture: it still contains the secret key.

To move codes from **Google Authenticator**, export them there and scan every QR code of the export. KeltKey lists the codes it will import, and the ones it cannot import with the reason. One confirmation imports them all.

KeltKey supports time-based codes (TOTP) only, not counter-based ones (HOTP).

### Showing a code

Tap a code's row and confirm with your fingerprint, face or screen lock: **every code needs its own confirmation**. The code appears in the row, with a bar that shrinks until it expires. Tap the code to copy it. While KeltKey is open, it clears the copied code from the clipboard soon after the code expires.

Long-press a row, or tap "…", to rename the code or give it a website domain. Tap its icon on the code's details to download the site's icon, or tick *Download the icon from …* in the domain dialog.

With TalkBack on, KeltKey plays short tones so you can follow the remaining time without having it read out: a high blip means 20 seconds or more are left, a medium blip means 10 seconds, and a low beep means the code has expired.

### Turning codes off

If you only want passkeys, turn off *Enable TOTP codes in KeltKey* on the Settings tab. The Codes tab disappears; your codes are kept until you turn it on again.

## The trash

Swiping a passkey or a code towards the start of the row, or tapping its trash icon, moves it to the **Trash (N)** section below the list, without asking. From there:

- swipe it back, or tap *Restore*, to keep it;
- tap *Delete now* to delete it for good, after confirming with your fingerprint, face or screen lock.

KeltKey deletes everything in the trash for good **after 30 days**. Passkeys in the trash are not offered for sign-in. Before you delete a TOTP code for good, turn off two-factor authentication for it at the site, or you may lose access.

## Settings

The **Settings** tab has these sections:

- **Passkey provider:** whether KeltKey is turned on in Android, and a button to Android's passkey settings; also whether KeltKey's notifications are on, with **Turn on notifications** while they are off.
- **Attestation:** *Send attestation when a site asks for it*, off by default. See [Privacy](#privacy).
- **Site icons:** *Confirm before downloading a site icon*, on by default, and how many passkeys have no site icon, with *Show*.
- **TOTP codes:** turn the Codes tab on or off.
- **Start view:** whether KeltKey opens on Passkeys or Codes.
- **Hardware capabilities:** which kinds of key the phone's StrongBox can keep. KeltKey tests this by itself at the first start.

The **(i)** button at the top of every tab opens the Info page with help on KeltKey, passkeys and codes.

## How you can lose your passkeys and TOTP codes

⚠️ All KeltKey passkeys and TOTP codes are **permanently destroyed** if:

- you uninstall KeltKey,
- you use *Clear storage* on it,
- you factory-reset the phone,
- your device administrator wipes the phone,
- a device administrator or work-profile policy resets your screen lock, or
- you **remove the screen lock**.

Adding a fingerprint or changing the PIN, pattern or password of the screen lock, on the other hand, is safe: your passkeys and TOTP codes keep working.

Your keys cannot be backed up. **Make sure you can sign in to every account you use with KeltKey even without the phone KeltKey is installed on**, for example with a physical security key or a hardware security token, with KeltKey on another device, or with recovery codes kept in a safe place. For a TOTP code, keep the site's recovery codes, or add the same code to KeltKey on another device while the site still shows its QR code: KeltKey cannot export it.

## Privacy

- **Privacy policy.** The full privacy policy is in the app: Info › *KeltKey* › *Legal* › *Privacy policy*. Only the German version is legally binding; *Show German version* shows it.
- **Copies from someone else.** If your copy of KeltKey is not signed by a developer KeltKey recognises, the app shows a short notice instead of the policy: please ask whoever gave you that copy for their privacy policy.
- **Site icons.** KeltKey downloads a site's icon directly from the site, and only when you ask: when you tap the icon on a passkey's or code's details (KeltKey asks for confirmation first unless you turned *Confirm before downloading a site icon* off in the Settings tab), when you tap *Download* in the list of missing site icons (KeltKey points out new passkeys without one, and *Show* in the Settings section *Site icons* opens the list too), or when you tick the download box of a code's domain dialog or of the dialog *Code saved*. The site learns your phone's IP address and the time. No third-party icon service is used.
- **App checks.** When an app (not a browser) creates or uses a passkey, KeltKey downloads that site's list of allowed apps (Digital Asset Links) after your fingerprint, face or screen lock. It keeps each site's list on the phone and uses it to decide which apps it offers a site's passkeys to. When an app the stored list does not name asks for a passkey you have, KeltKey stores which app asked, for which sites and when, until you check or reject it, and shows you a notification with the app's name; it downloads those sites' lists only when you tap **Check** and then **Download**. The app's name is shown only, never stored.
- **Attestation.** Some sites ask for proof that a passkey's key is kept in secure hardware. If *Send attestation when a site asks for it* is on in the Settings tab (it is off by default), KeltKey then sends a certificate chain from Android. It contains no serial number or other device identifier, but on newer phones (such as the Pixel 7) sites that ask for it can tell that several passkeys come from the same phone for a while. Turn off *Send attestation when a site asks for it* on the Settings tab to stop this for new passkeys.
- **Camera.** KeltKey asks for the camera only when you scan a code. QR codes are read on the phone, without network access.
- **Screenshots** are blocked while a code is shown.
- **System log.** The developer build without logging, which [Getting KeltKey](#getting-keltkey) tells you to install, writes no messages to Android's system log. Neither does the version from Google Play. The developer build with logging (the `keltkey-dev-logging-apk` artifact) is only for testers and for bug reports. It writes diagnostic messages, which can contain the addresses of the sites and the package names of the apps you use passkeys with. It installs over the build without logging and back, and keeps your passkeys and codes. Info › *KeltKey* › *Version* shows which one you have.

The [technical README](TECHNICAL.md#security-model) has the details. To report a security vulnerability, see the [security policy](SECURITY.md).

## Tested with

Tested by the maintainer on a **Pixel 7**:

- **On the phone:** https://webauthn.io in Chrome, and the Deutsche Bahn *DB Navigator* app.
- **On a computer via QR code:** [Yubico demo](https://demo.yubico.com), [Deutsche Bahn](https://www.bahn.de), [GitHub](https://github.com), [webauthn.io](https://webauthn.io).

The results of every manual check are in the [tests log](TESTS.md).

## Languages

KeltKey is available in English (United States, United Kingdom, Canada), German (Germany, Switzerland), French (France, Canada), Italian, Spanish (Spain, Latin America), Catalan, Portuguese (Portugal, Brazil), Norwegian Bokmål, Danish, Swedish, Dutch, Finnish, Polish, Czech, Slovak, Ukrainian, Romanian, Hungarian, Turkish, Greek, Japanese, Korean, Chinese (Simplified; Traditional, Taiwan; Traditional, Hong Kong), Indonesian, Vietnamese, Arabic and Hebrew. Other regions of these languages get the closest variant. To choose KeltKey's language, go to *Settings › Apps › KeltKey › Language*.

## License

[MIT](LICENSE) © 2026 Joachim Keltsch. The third-party components and their licenses are listed in the [technical README](TECHNICAL.md#third-party-components) and on the Info page under *Open-source licenses*.

## AI assistance

This project is developed with AI assistance ([Kiro](https://kiro.dev)).
