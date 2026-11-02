# Requirements: KeltKey TOTP codes in secure hardware

Related: [design](design.md) · [spec conventions](../../steering/keltkey-specs.md) · [passkey trash requirements](../passkey-trash/requirements.md) ("G1f-R*n*", decisions "G1f-M*n*") · [welcome gate and Info page requirements](../welcome-gate-info-page/requirements.md) ("G1g-R*n*") · [site icon and display name requirements](../favicon-display-name/requirements.md) ("G1d-R*n*") · [manual favicon refresh requirements](../favicon-manual-refresh/requirements.md) ("G1e-R*n*") · [on-device passkeys requirements](../on-device-passkeys/requirements.md) ("G1-R*n*")

## Introduction

KeltKey keeps passkeys in the phone's secure hardware, where they can never be copied out. This spec adds **TOTP codes** (time-based one-time passwords, RFC 6238), the six- to eight-digit codes that sites ask for as a second factor, with nearly the same protection.

The TOTP secret is known to the app only for the moment between scanning the QR code (or typing or importing the secret) and importing it into secure hardware as a non-extractable HMAC key. From then on each code is computed inside the hardware, after a biometric or screen-lock confirmation for every single code. StrongBox is tried for every hash algorithm; when it fails or the user reports that its code was rejected, the key lives in the TEE.

A code can be added with the camera, by typing, from a picture in the gallery, from an image another app shares, or from an `otpauth://` link. A site also keeps the secret, and a secret that was typed, imported or read from a picture has been somewhere else before. TOTP codes are therefore not device-bound the way a passkey is. Every entry records how it was added and whether it was imported, and shows it with an icon, so the user can see which ones were also known elsewhere. The same kind of icon, `verified`, replaces the `🪪` emoji of attested passkeys.

The app gains a bottom navigation bar with **Codes** and **Passkeys** views and opens on Codes, because passkeys are used through Android's passkey sheet and their view is needed only for management. TOTP entries are deleted into the same kind of trash as passkeys, and get site icons the same way as passkeys once the user gives them a domain.

The maintainer's decisions **M1–M50** are recorded in the [design's decision log](design.md#0-decision-log-authority), which is the authority. Where this document and the log differ, the log wins. Requirements marked *[design]* are technical choices the design makes.

## Glossary

- **TOTP entry:** one stored TOTP account: its metadata row and its hardware key.
- **Secret:** the shared TOTP key from the `otpauth://` URI (scanned, read from a picture or opened as a link), the typed text or the import, as bytes.
- **Code:** the current one-time password of an entry.
- **Period:** the validity window of a code (from the source; default 30 s).
- **Issuer, username:** the two parts of an `otpauth://` label (`Issuer:username`, the URI calls the second part *account*) or of an import entry; typed in by hand for a typed entry.
- **Name:** the entry's editable display name.
- **Domain:** an optional site domain of an entry, used only for its site icon.
- **Channel:** how an entry reached KeltKey: **camera** (a QR code scanned with the camera), **gallery** (a picture picked in the photo picker), **shared image** (a picture another app shared with KeltKey), **shared link** (an `otpauth://` or `otpauth-migration://` link KeltKey opened) or **typed** (secret entered by hand).
- **Imported:** whether an entry came from a Google Authenticator export (`otpauth-migration://`), through any channel but typing.
- **Origin (shown):** what the UI shows for an entry: **Imported** for every imported entry; otherwise its channel, with shared image and shared link both shown as **Shared**. So there are five shown origins: Camera, Gallery, Shared, Typed, Imported.
- **Photo picker:** Android's system picture picker (`MediaStore.ACTION_PICK_IMAGES`), which needs no permission.
- **Result screen:** the screen that shows the outcome of reading pictures or a link.
- **Delete reminder:** the note asking the user to delete a picture KeltKey read a code or an export from.
- **Verified icon:** the Material Symbols `verified` icon shown after an attested passkey's name.
- **Temporary alias:** a Keystore alias created during the check screen, not yet backed by a database row.
- **Check screen:** the screen after a single code was scanned, typed, or read from a picture or a link, that shows a code for the user to verify at the site before the entry is saved.
- **StrongBox failure counter:** a per-hash-algorithm count of "Code rejected, retry" choices.
- **Stopped algorithm:** a hash algorithm for which the user chose not to try StrongBox any more (R5.3).
- **Broken entry:** a TOTP entry whose Keystore key is gone, the same meaning as a broken passkey (G1b glossary).
- **Codes view, Passkeys view:** the two destinations of the bottom navigation bar; the Codes view lists the TOTP entries.
- **Open row:** a TOTP list row that currently shows its code.
- **Ghost, trash, Recently deleted section, grace period, purge, Delete now:** as in the passkey trash (G1f glossary), applied to TOTP entries.
- **Swipe end-to-start / start-to-end:** as in G1f; in a left-to-right layout end-to-start is a swipe to the left.

## Requirements

### Requirement 1: Scope (M1, M23)

1. THE app SHALL support TOTP per RFC 6238 with the hash algorithms SHA-1, SHA-256 and SHA-512, the digits (6, 7 or 8, as RFC 4226 §5.3 allows) and the period given by the source, and the RFC defaults (SHA-1, 6 digits, 30 s) where the source gives none.
2. THE app SHALL NOT support HOTP (RFC 4226). WHEN an `otpauth://hotp/…` URI is scanned, read from a picture or opened as a link, or an import contains an HOTP entry, THE app SHALL reject that entry with a message saying that counter-based codes are not supported. Other entries of the same import SHALL still be imported.
3. THE app SHALL NOT offer TOTP codes through autofill. Copying (R9) is the only way to hand a code to another app.

### Requirement 2: Adding an entry (M2, M3, M25, M26, M30, M31, M32, M35)

1. THE Codes view, and only the Codes view, SHALL offer a floating "+" button at the bottom end, above the navigation bar. Adding by camera or by typing SHALL have two screens:
   1. the **camera screen**: the camera preview, which scans both an `otpauth://totp/…` code and a Google Authenticator export, recognising which one it is, and a **Use text instead** button that opens the text screen. There SHALL be no separate import button;
   2. the **text screen**: the typing form of R2.4 and a **Use camera instead** button that opens the camera screen.

   *[design]* Both screens also have a **Use a picture instead** button that opens the photo picker (R15).
2. THE camera and text screens SHALL show no advice text. THE check screen SHALL show, with a warning sign, directly above **Code accepted**: "Remember to also scan the QR code or enter the secret key on another device running KeltKey, or save the site's recovery codes.", the sign aligned with the first line. A code saved from a link SHALL show the same line at the top of its after-save dialog, under the heading *Keep a backup* (R18). AN import report SHALL be followed by advice that names keeping the codes in the other authenticator app, adding them to another device running KeltKey, or saving the sites' recovery codes.
3. WHILE the Welcome page has not been accepted (G1g), THE app SHALL NOT add a TOTP entry, as it refuses to create a passkey.
4. Typing SHALL accept the Base32 secret, the issuer, the username and an optional domain, and SHALL let the user choose algorithm, digits and period, preset to the RFC defaults.
5. Importing SHALL accept `otpauth-migration://` QR codes from the camera, from pictures (R15) and as links (R16), including exports split over several QR codes (batches), SHALL collect every QR code of a batch, also across several pictures and across camera and pictures, and SHALL import every account of the export. The user deletes unwanted entries afterwards.
6. EVERY entry SHALL store two separate fields: its **channel** (camera, gallery, shared image, shared link, typed) and whether it was **imported**. THE app SHALL show every entry's origin (R17): **Imported** for every imported entry whatever its channel, otherwise the channel, with shared image and shared link both shown as **Shared**.
7. WHEN an entry with the same issuer and username already exists, THE app SHALL add the new entry anyway (R12.4).
8. THE app SHALL request the `CAMERA` permission only on the camera screen, never at start, never for passkeys, and never for pictures or links, which need no permission. The screens SHALL depend on the permission state as follows, where *not granted* means it can still be requested and *permanently denied* means Android no longer shows the request:

   | Permission | "+" opens | *Use camera instead* opens | The camera screen |
   |---|---|---|---|
   | not granted | the camera screen | the camera screen | requests the permission |
   | granted | the camera screen | the camera screen | shows the preview |
   | permanently denied | the text screen | the camera screen | shows an **Open camera settings** button |

   THE **Open camera settings** button SHALL have the same style as the Info page's *Open passkey settings* button and SHALL open Android's App info screen for KeltKey (`ACTION_APPLICATION_DETAILS_SETTINGS`). THE Info page SHALL NOT get a camera button.

   *[design]* Android does not report "never asked" apart from "permanently denied", so the app has to track whether it has asked. When the user returns from the settings with the permission granted, the camera screen shows the preview.
9. *[design]* The default name of a new entry is derived from the issuer, falling back to the username.

### Requirement 3: Secret handling (M4, M5, M6, M7, M11, M27, T1)

1. THE secret SHALL exist in app memory only as bytes, from the moment it is decoded until the hardware imports of R3.2 or R3.3 are done, and SHALL then be overwritten with zeros. It SHALL never be written to storage, logs or the clipboard. *[design]* Avoid holding it in a `String` wherever the decoding allows it.
2. FOR a single code (scanned, typed, or read from a picture or a link), THE app SHALL import the secret as an HMAC key into StrongBox **and** into the TEE at the same time, under two temporary aliases, and SHALL zero the secret right after both imports, before the check screen is shown.
3. FOR an imported entry, THE app SHALL import the key into the TEE only, with no check screen, and SHALL save the entry directly.
4. THE StrongBox import SHALL be tried for every hash algorithm, unless that algorithm is stopped (R5.3).
5. AFTER an import, THE app SHALL read the key's actual security level (`KeyInfo.securityLevel`). IF a key landed in software, THEN the app SHALL delete it and refuse the entry with a message. THE app SHALL record the actual security level of every saved entry.
6. EVERY TOTP key SHALL require user authentication for every single use (timeout 0) with `AUTH_BIOMETRIC_STRONG or AUTH_DEVICE_CREDENTIAL`, and SHALL be created with `setInvalidatedByBiometricEnrollment(false)`, identical to passkeys (M10).
7. AT app start, THE app SHALL delete every temporary alias that has no database row.
8. THE app SHALL NOT offer any control that deletes several keys at once, neither TOTP keys nor passkeys, nor any control that resets or clears StrongBox or the TEE. Keys are deleted one entry at a time, through the trash (R10).
9. THE QR scanner SHALL decode on the device only, SHALL copy each camera frame into a buffer owned by the app and zero it after each decode attempt, and SHALL stop the camera and zero the decoder's raw result right after the first successful decode (T1). The decoder's internal copies are left to garbage collection.
10. A picture SHALL be decoded on the device only, with the same QR decoder (ZXing). THE app SHALL copy its pixels into buffers owned by the app, SHALL zero those buffers and the decoder's raw result after decoding, and SHALL erase the decoded bitmap. It SHALL NOT store, send or log a picture, its address or its text. *[design]* T30.

### Requirement 4: The check screen (M8, M42, M45)

1. AFTER a single code was scanned, typed, or read from a picture, THE app SHALL show the check screen with a code, the countdown bar (R8.3) and the hint "Enter this code at ‹issuer› to finish setup." Showing each code SHALL require the biometric prompt (R3.6).
2. NOTHING SHALL be saved until the user confirms on the check screen.
3. IF the StrongBox import failed, THEN the check screen SHALL show the TEE key's code with the buttons **Code accepted** and **Code rejected, cancel**.
4. IF the StrongBox import succeeded, THEN the check screen SHALL show the StrongBox key's code with the buttons **Code accepted** and **Code rejected, retry**, the latter with the subtext "KeltKey will store the key differently".
   1. ON **Code accepted**, THE app SHALL delete the TEE alias, save the entry with the StrongBox key and reset that algorithm's StrongBox failure counter.
   2. ON **Code rejected, retry**, THE app SHALL delete the StrongBox alias, increase that algorithm's counter, and show the TEE key's code (after a new biometric prompt) as in R4.3.
5. ON **Code accepted** for a TEE key, THE app SHALL delete any remaining temporary alias and save the entry with the TEE key. ON **Code rejected, cancel**, THE app SHALL delete every temporary alias and save nothing.
6. WHEN the shown code expires on the check screen, THE screen SHALL offer **Show new code**, which asks for the biometric prompt again.
7. WHEN the user cancels the check screen, or the app process ends, THE app SHALL discard both temporary aliases (in the last case at the next start, R3.7).
8. WHEN the app goes to the background while the check screen shows, THE check screen SHALL stay, with its keys, so that the user can enter the code in another app on the same phone and come back to confirm it.

### Requirement 5: StrongBox failure counter (M9, M27)

1. THE app SHALL keep one StrongBox failure counter per hash algorithm, persisted across app starts.
2. THE counter SHALL increase by one on every **Code rejected, retry** for that algorithm, and SHALL be reset only by **Code accepted** on a StrongBox key of that algorithm.
3. WHEN a counter reaches three, THE app SHALL offer **Stop using StrongBox for ‹algorithm›** and **Keep trying**. AFTER **Stop using StrongBox…**, the algorithm is stopped: new entries of that algorithm SHALL be imported into the TEE only, and the check screen SHALL behave as in R4.3.
4. FOR each stopped algorithm, THE Info menu SHALL offer **Try StrongBox again for ‹algorithm›**, which only makes new entries of that algorithm try StrongBox again and resets its counter. It SHALL NOT delete, move or change any key. With no stopped algorithm, no such entry SHALL be shown.

### Requirement 6: Navigation, Info page and search (M12, M13, M36)

1. THE app SHALL show a bottom navigation bar (Material 3 `NavigationBar`) with the destinations **Codes** (TOTP entries) and **Passkeys**.
2. ON a fresh start, THE app SHALL open on the Codes view wherever it opened the passkey list before. The other start screens stay: the Welcome page while not accepted, and the Info page at Setup while KeltKey is turned off (G1g M16).
3. THE views SHALL NOT be switched by a horizontal swipe, because row swipes delete and restore.
4. THE (i) control SHALL stay the Info entry and SHALL hold the entries of R5.4.
5. EACH view SHALL have its own search field with its own placeholder ("Search codes", "Search passkeys"). Each field SHALL keep its text while the app runs, including across configuration changes and switching views, and SHALL start empty after a fresh start.
6. THE Info page's back arrow and system back SHALL return to the view the Info page was opened from, or to the Codes view when it was not opened from a view.
7. THE Info page's *Show passkeys* button SHALL be replaced by two buttons in the order of the navigation bar: **Show codes**, which opens the Codes view, and **Show passkeys**.

### Requirement 7: Showing a code (M14, M15, M18)

1. WHEN the user taps a closed TOTP row, THE app SHALL show the biometric prompt, compute the code in hardware and open the row (R8.2). IF the prompt is cancelled or fails, THEN the row SHALL stay closed.
2. AT most one row SHALL be open. WHILE a row is open:
   1. a tap on another row SHALL close the open row and open the tapped one (R7.1);
   2. a tap on the open row's copy control SHALL copy the code (R9) and leave the row open;
   3. a tap anywhere else, including elsewhere on the open row, SHALL close the open row.
3. WHEN the open row's code expires, THE row SHALL close.
4. WHEN the app goes to the background, EVERY open row SHALL close.
5. WHILE a code is shown (an open row, or the check screen), THE window SHALL have `FLAG_SECURE` set, and SHALL NOT have it otherwise.
6. EACH time a code is shown, THE app SHALL store that moment as the entry's last use.

### Requirement 8: The TOTP list (M14, M16, M19, M20, M33, M34)

1. A closed row SHALL have the passkey row format: the entry's icon (R11), its name on the first line followed by its origin icon (R17), and its username on the second line.
2. An open row SHALL keep the icon, SHALL show the code in large type and the name in small type at the row's top-start edge, and SHALL show a copy control, the "…" control and the countdown bar.
3. THE countdown bar SHALL be a thin bar along the row's bottom edge that shrinks from full to empty over the period, with no numbers.
4. A long press on a row, or the "…" control at the row's end (right in a left-to-right layout), SHALL open the entry's management screen (R12).
5. A swipe end-to-start on a row SHALL move the entry to the trash (R10).
6. THE list SHALL be sorted alphabetically by name. *[design]* Locale-aware and case-insensitive, ties by creation date.
7. WHEN two or more entries have the same name, EVERY one of them except the oldest SHALL show, in the list, its name followed by its creation date in italics.

### Requirement 9: Copying (M17, M23)

1. THE copy control SHALL put the code on the clipboard marked as sensitive (`ClipDescription.EXTRA_IS_SENSITIVE`).
2. ONE period after the copied code expires, THE app SHALL clear KeltKey's clip from the clipboard. Android lets an app read the clipboard only while it has window focus, so THE app SHALL clear at that time if it has focus, and otherwise as soon as KeltKey has focus again, in both cases only if the clip still carries KeltKey's marker. Android's own auto-clear, one hour after the copy or the last paste, is the fallback.
3. WHEN the user shows a new code after a successful prompt (an open row, the check screen or a trashed entry), THE app SHALL clear KeltKey's earlier clip at once.
4. THE app SHALL clear the clipboard only while it still holds KeltKey's clip, recognised by a marker that KeltKey puts on each copy, and SHALL leave any other content alone.

### Requirement 10: Trash (M20, M21, M22, M28)

1. THE TOTP trash SHALL behave as the passkey trash (G1f): the same 30-day grace period, the same purge, the same collapsible **Recently deleted (N)** section, the same order, and an identical look and feel.
2. EACH view SHALL have its own Recently deleted section: TOTP ghosts in the Codes view, passkey ghosts in the Passkeys view.
3. A swipe start-to-end on a ghost SHALL restore it, as for passkeys.
4. A closed ghost row SHALL look exactly like a passkey ghost row.
5. A tap on a ghost SHALL show its code behind the same biometric prompt as R7.1. AN open ghost row SHALL have the red `errorContainer` background and, above the code, the warning "Deleted. Turn off 2FA at ‹issuer› now, or you may lose access." It SHALL NOT flash or animate for attention.
6. *Delete now* on a ghost SHALL show the biometric prompt titled with the entry's name and carrying a warning to turn off 2FA at the site first. IF the prompt is cancelled or fails, THEN the ghost SHALL stay unchanged.

### Requirement 11: Site icons (M30)

1. AN entry with a domain SHALL get its site icon exactly as a passkey does (G1d, G1e): one HTTPS fetch after the domain is set or changed, the manual refresh on the management screen, and the same display rules.
2. AN entry without a domain, or without a fetched icon, SHALL show the KeltKey icon.

### Requirement 12: The management screen (M19, M29, M30)

1. THE management screen SHALL show the entry's icon with the manual refresh (R11.1), the plain name with the same rename dialog and rules as passkeys (G1d), the username, the origin as R17.2 places it, the security level (StrongBox or TEE) as a pill, the algorithm (SHA-1, SHA-256 or SHA-512) both as a pill with a one-sentence explanation and as a table row, the digits and the period each as a table row of their own (for example "Digits: 6", "Period: 30 s"; no digits pill), the creation date, the last use (R7.6), the optional domain (editable) and the time to deletion (`Scheduled deletion:` as in G1f).
2. *[design]* The domain is checked with the same URL rules as the favicon fetch; an invalid domain is refused with a message.
3. A ghost's management screen SHALL offer *Restore* and *Delete now*, and SHALL NOT allow renaming or changing the domain, as for passkeys (G1f).

### Requirement 13: Texts and acceptance (M24, M26)

1. THE backup note on the Info page SHALL be adjusted so that it covers TOTP codes as well as passkeys, including that removing the screen lock deletes every key.
2. THE confirmed Welcome statement (`welcome_confirm`) SHALL name TOTP codes as well as passkeys.
3. BECAUSE the en_US statement changes, THE existing gate (G1h M4) SHALL ask every user to accept again and SHALL store the new text and date. No version counter SHALL be added.
4. Every new or changed text SHALL follow `keltkey-i18n.md`: catalog, contexts and every catalog folder in the same change.

### Requirement 14: Broken entries (M37)

1. A TOTP entry whose Keystore key is gone SHALL be broken, detected the same way as a broken passkey.
2. A broken entry SHALL be presented exactly like a broken passkey, in the list and on the management screen: struck-through name, the red prohibition sign on its icon, the *Broken* pill with its explanation instead of the security-level pill, and no icon refresh.
3. A broken entry SHALL be deleted exactly like a broken passkey: a swipe end-to-start or *Delete* deletes it for good without a prompt; a broken ghost offers no restore, and its *Delete now* needs no prompt.
4. A tap on a broken entry SHALL open its row without a biometric prompt. INSTEAD of a code, the open row SHALL show **Key destroyed**, with no copy control and no countdown bar, on the solid red `error` background with `onError` text, one level stronger than an open ghost row (R10.5). This SHALL apply to broken ghosts too.
5. EVERYTHING else SHALL be as for any open row: the open and close rules of R7.2 and R7.4, the icon, the name in small type and the "…" control. Opening a broken row SHALL NOT change the last use, SHALL NOT set `FLAG_SECURE` and SHALL NOT clear the clipboard, because no code is shown.

### Requirement 15: Pictures from the gallery and shared images (M2, M39, M40, M42, M26)

1. THE camera screen and the text screen SHALL open Android's photo picker, which needs no permission, for pictures only. It opens on its Photos tab, newest first; THE app SHALL NOT ask for a storage or media permission. *[design]* The user can pick up to 20 pictures at once (T31). Android offers no way to open the Screenshots album directly.
2. KeltKey SHALL be a share target for images, for one image and for several images in one share.
3. EVERY picture SHALL be decoded with the same QR decoder as the camera (R3.10), and its text SHALL go through the same parsers and the same recognition as a camera scan (R1, R2.5): a single TOTP code goes to the check screen (R4); an export part is imported straight into the TEE (R3.3); HOTP is rejected (R1.2).
4. WHEN several pictures arrive at once, THE app SHALL treat them as one export: it SHALL import the export part of each picture, one picture after the other, and SHALL report the pictures it skipped, those holding a single code and those without a new export QR code. *[design]* A single code is added from one picture at a time (T34).
5. WHEN a share arrives, THE app SHALL show its outcome on the result screen of the Codes view, from any screen it was on.
6. WHILE the Welcome page has not been accepted, or the phone has no Credential Manager, THE app SHALL NOT read a shared picture; it SHALL show the Welcome page or the blocking screen as usual (M26).
7. A shared picture SHALL be read only from a `content://` address of another app. *[design]* More than 20 shared pictures are refused as a whole, with a message (T34).
8. AFTER a single code read from a picture was saved (*Code accepted*), THE app SHALL remind the user in a dialog to delete that picture; the dialog SHALL stay until its **OK** is tapped, also across app switches, and SHALL NOT appear on the check screen. AFTER an export was read from pictures, THE result screen SHALL remind the user more emphatically to delete every picture of the export, because they hold every account. There SHALL be no reminder after the camera, typing or a link. KeltKey SHALL NOT delete a picture itself.
9. THE entry's channel SHALL be *gallery* for a picture from the photo picker and *shared image* for a shared picture, imported or not (R2.6).

### Requirement 16: Links (M2, M41, M45, M26)

1. KeltKey SHALL open `otpauth://` and `otpauth-migration://` links, for example a link on a web page.
2. THE link's text SHALL go through the same parsers and the same recognition as a camera scan. A single TOTP code SHALL be saved at once into the TEE, without the check screen (M45), and its management screen SHALL open as the feedback; an export part is imported straight into the TEE, HOTP is rejected, and those outcomes show on the result screen of the Codes view.
3. THE Welcome gate of R15.6 SHALL apply to links.
4. THE app SHALL NOT put the link's text into any intent it creates, and SHALL NOT log it. *[design]* T33.
5. THE entry's channel SHALL be *shared link*, imported or not (R2.6).

### Requirement 17: Origin and attestation icons (M3, M43, M44, M46, M47)

1. THE symbols for origin and attestation SHALL be Material Symbols Outlined icons copied into the app as vector drawables, never emoji and never the `material-icons-extended` library: *Camera* `photo_camera`, *Gallery* `photo_library`, *Shared* `share`, *Typed* `keyboard`, *Imported* `install_mobile`, attested passkey `verified`.
2. FOR codes and passkeys alike: the list row SHALL show the icon after the name; the management screen SHALL show the icon after the name in its header, a tappable text pill whose tap shows a one-sentence explanation, and the property as plain text in the property table. Each of the five shown origins (Camera, Gallery, Shared, Typed, Imported) SHALL have its own explanation, which says only how the code was added; the *Imported* explanation SHALL name no particular authenticator app.
3. AN attested passkey SHALL show the `verified` icon wherever it showed the `🪪` emoji: after its name in the list row and in the detail header. ITS *Attested* pill SHALL show the `verified` icon in front of its word. THE *Attestation tag:* value SHALL be the plain display string, without an emoji prefix ("android-key", "android-key (handed to the browser)", "none").
4. TalkBack: an icon SHALL be decorative where the spoken sentence of its row already says what it means, and SHALL have a spoken label otherwise. *[design]* The `verified` icon stays silent, because the passkey row already says "attested"; a code row's origin icon speaks its label ("Camera"); on the management screen the origin icon is silent, because its pill and its table row say it (§8.4).
5. A broken entry SHALL keep its origin or `verified` icon; the icon SHALL NOT be struck through.
6. EACH origin pill SHALL show the origin's icon in front of its word, so the icon after the name is explained. THE *Origin:* row of the property table SHALL spell the origin out so that it reads correctly without context: *Camera*, *Picture from the gallery*, *Picture passed to KeltKey by another app*, *Link passed to KeltKey by another app*, *Typed in by hand*, *Imported from another authenticator app*.
7. BELOW the property table, EVERY code's management screen SHALL show a neutral, collapsible information box *Where copies of this key may exist*, collapsed whenever the screen opens: that KeltKey's copy cannot be copied out; then, emphasized, that the key may still exist elsewhere; for an imported code, in one paragraph, that the export app still holds the key and where the export itself may still exist (its picture or link holds the keys of all its accounts); otherwise, where else the key may exist for its channel (camera, gallery, shared image, shared link, typed, the last with the keyboard's clipboard history); that setting the code up again at the site makes every old copy useless; and last, that the site also knows the key and KeltKey cannot tell how well it is protected.

### Requirement 18: Site icon offer (M48)

1. THE parser SHALL read the `image` parameter of an `otpauth://totp` URI and SHALL keep it only if it is an HTTPS address that passes the favicon URL rules (at most 2048 characters); otherwise it SHALL ignore it and still accept the code. THE address SHALL NOT be stored.
2. RIGHT after a single code from the camera, a picture or a link was saved, IF it had an image address, THE app SHALL show a dialog with the part *Site icon* that names the image's host and offers two checkboxes, both unticked: *Download the icon* and *Set the domain to ‹registrable domain of the image's host›*, and one **OK** button.
3. IF the code had no image address, no domain yet, and its issuer is a usable domain, THE same dialog SHALL offer *Download the icon of ‹issuer›* and *Set the domain to ‹issuer›*.
4. ON **OK**, THE app SHALL do only what is ticked: write the domain first, then download the picture (or the issuer's favicon) once and store it as the icon. With both ticked, the downloaded picture SHALL win over the new domain's favicon. NOTHING SHALL be fetched or written when nothing is ticked.
5. THE domain field SHALL NOT be filled without the user ticking it. THE manual icon refresh SHALL still need a domain (R11.1). A domain set by hand later SHALL replace the icon with its favicon.
6. FOR a code from a picture, THE delete-the-picture reminder (R15.8) SHALL be shown in the same dialog.

## Out of scope

- Sharing text (`text/plain`) to KeltKey; links are opened, not shared as text.
- Deleting a picture from KeltKey (R15.8), and opening the photo picker on a particular album (M39).
- Reading more than one QR code from one picture, and more than 20 pictures at once.
- Telling *shared image* and *shared link* apart in the UI, or showing the channel of an imported entry; both are stored for later versions (M3).
