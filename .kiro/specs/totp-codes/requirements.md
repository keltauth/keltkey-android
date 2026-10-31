# Requirements: KeltKey TOTP codes in secure hardware

Related: [design](design.md) · [spec conventions](../../steering/keltkey-specs.md) · [passkey trash requirements](../passkey-trash/requirements.md) ("G1f-R*n*", decisions "G1f-M*n*") · [welcome gate and Info page requirements](../welcome-gate-info-page/requirements.md) ("G1g-R*n*") · [on-device passkeys requirements](../on-device-passkeys/requirements.md) ("G1-R*n*")

## Introduction

KeltKey keeps passkeys in the phone's secure hardware, where they can never be copied out. This spec adds **TOTP codes** (time-based one-time passwords, RFC 6238), the six- or eight-digit codes that sites ask for as a second factor, with nearly the same protection.

The TOTP secret is known to the app only for the moment between scanning the QR code (or typing or importing the secret) and importing it into secure hardware as a non-extractable HMAC key. From then on each code is computed inside the hardware, after a biometric or screen-lock confirmation for every single code. StrongBox is tried for every hash algorithm; when it fails or the user reports that its code was rejected, the key lives in the TEE.

A site also keeps the secret, and a secret that was typed or imported has been somewhere else before. TOTP codes are therefore not device-bound the way a passkey is. Every entry is tagged with how it was added, so the user can see which ones were also known elsewhere.

The app gains a bottom navigation bar with **TOTP** and **Passkeys** views and opens on TOTP, because passkeys are used through Android's passkey sheet and their view is needed only for management. TOTP entries are deleted into the same kind of trash as passkeys.

The maintainer's decisions **M1–M25** are recorded in the [design's decision log](design.md#0-decision-log-authority), which is the authority. Where this document and the log differ, the log wins. Requirements marked *[design]* are technical choices the design makes. [Open points](#open-points) still need a maintainer decision.

## Glossary

- **TOTP entry:** one stored TOTP account: its metadata row and its hardware key.
- **Secret:** the shared TOTP key from the `otpauth://` URI, the typed text or the import, as bytes.
- **Code:** the current one-time password of an entry.
- **Period:** the validity window of a code (from the URI; default 30 s).
- **Origin:** how an entry was added: **QR** (scanned `otpauth://totp/…` QR code), **typed** (secret entered by hand) or **imported** (Google Authenticator export, `otpauth-migration://`).
- **Temporary alias:** a Keystore alias created during the check screen, not yet backed by a database row.
- **Check screen:** the screen after scanning or typing that shows a code for the user to verify at the site before the entry is saved.
- **StrongBox failure counter:** a per-hash-algorithm count of "Code rejected, retry" choices.
- **Open row:** a TOTP list row that currently shows its code instead of its name.
- **Ghost, trash, Recently deleted section, grace period, purge, Delete now:** as in the passkey trash (G1f glossary), applied to TOTP entries.
- **Swipe end-to-start / start-to-end:** as in G1f; in a left-to-right layout end-to-start is a swipe to the left.

## Requirements

### Requirement 1: Scope (M1, M23)

1. THE app SHALL support TOTP per RFC 6238 with the hash algorithms SHA-1, SHA-256 and SHA-512, the digits (6 or 8) and the period given by the source, and the RFC defaults (SHA-1, 6 digits, 30 s) where the source gives none.
2. THE app SHALL NOT support HOTP (RFC 4226). WHEN an `otpauth://hotp/…` URI is scanned, or an import contains an HOTP entry, THE app SHALL reject that entry with a message saying that counter-based codes are not supported. Other entries of the same import SHALL still be imported.
3. THE app SHALL NOT offer TOTP codes through autofill. Copying (R9) is the only way to hand a code to another app.

### Requirement 2: Adding an entry (M2, M3, M25)

1. THE TOTP view SHALL offer a control to add an entry, with three ways: scan a QR code, type a secret, import a Google Authenticator export.
2. THE add control SHALL show a message, in the same role as the passkey sheet's description (`create_entry_description`), saying that KeltKey cannot export the code and that the user should also scan the QR code with another device running KeltKey, or make sure the site provides recovery codes.
3. Typing SHALL accept the Base32 secret plus issuer and account name, and SHALL let the user choose algorithm, digits and period, preset to the RFC defaults.
4. Importing SHALL accept `otpauth-migration://` QR codes, including exports split over several QR codes (batches), and SHALL collect every QR code of a batch before importing.
5. EVERY entry SHALL store its origin (QR, typed, imported) and SHALL show it as a tag, for all three origins.

### Requirement 3: Secret handling (M4, M5, M6, M7)

1. THE secret SHALL exist in app memory only as bytes, from the moment it is decoded until the hardware imports of R3.2 or R3.3 are done, and SHALL then be overwritten with zeros. It SHALL never be written to storage, logs or the clipboard. *[design]* Avoid holding it in a `String` wherever the decoding allows it.
2. FOR a scanned or typed entry, THE app SHALL import the secret as an HMAC key into StrongBox **and** into the TEE at the same time, under two temporary aliases, and SHALL zero the secret right after both imports, before the check screen is shown.
3. FOR an imported entry, THE app SHALL import the key into the TEE only, with no check screen, and SHALL save the entry directly.
4. THE StrongBox import SHALL be tried for every hash algorithm, unless the user has stopped StrongBox for that algorithm (R5.3).
5. AFTER an import, THE app SHALL read the key's actual security level (`KeyInfo.securityLevel`). IF a key landed in software, THEN the app SHALL delete it and refuse the entry with a message. THE app SHALL record the actual security level of every saved entry.
6. EVERY TOTP key SHALL require user authentication for every single use (timeout 0) with `AUTH_BIOMETRIC_STRONG or AUTH_DEVICE_CREDENTIAL`, and SHALL be created with `setInvalidatedByBiometricEnrollment(false)`, identical to passkeys (M10).
7. AT app start, THE app SHALL delete every temporary alias that has no database row.

### Requirement 4: The check screen (M8)

1. AFTER scanning or typing, THE app SHALL show the check screen with a code, the countdown bar (R8.3) and the hint "Enter this code at ‹issuer› to finish setup." Showing each code SHALL require the biometric prompt (R3.6).
2. NOTHING SHALL be saved until the user confirms on the check screen.
3. IF the StrongBox import failed, THEN the check screen SHALL show the TEE key's code with the buttons **Code accepted** and **Code rejected, cancel**.
4. IF the StrongBox import succeeded, THEN the check screen SHALL show the StrongBox key's code with the buttons **Code accepted** and **Code rejected, retry**, the latter with the subtext "KeltKey will store the key differently".
   1. ON **Code accepted**, THE app SHALL delete the TEE alias, save the entry with the StrongBox key and reset that algorithm's StrongBox failure counter.
   2. ON **Code rejected, retry**, THE app SHALL delete the StrongBox alias, increase that algorithm's counter, and show the TEE key's code (after a new biometric prompt) as in R4.3.
5. ON **Code accepted** for a TEE key, THE app SHALL delete any remaining temporary alias and save the entry with the TEE key. ON **Code rejected, cancel**, THE app SHALL delete every temporary alias and save nothing.
6. WHEN the shown code expires on the check screen, THE screen SHALL offer **Show new code**, which asks for the biometric prompt again.
7. WHEN the user cancels the check screen, the app goes to the background, or the app process ends, THE app SHALL discard both temporary aliases (in the last case at the next start, R3.7).

### Requirement 5: StrongBox failure counter (M9)

1. THE app SHALL keep one StrongBox failure counter per hash algorithm, persisted across app starts.
2. THE counter SHALL increase by one on every **Code rejected, retry** for that algorithm, and SHALL be reset only by **Code accepted** on a StrongBox key of that algorithm.
3. WHEN a counter reaches three, THE app SHALL offer **Stop using StrongBox for ‹algorithm›** and **Keep trying**. AFTER **Stop using StrongBox…**, new entries of that algorithm SHALL be imported into the TEE only, and the check screen SHALL behave as in R4.3.
4. THE Info menu SHALL offer an entry that resets every stopped algorithm and every counter.

### Requirement 6: Navigation and search (M12, M13)

1. THE app SHALL show a bottom navigation bar (Material 3 `NavigationBar`) with the destinations **TOTP** and **Passkeys**.
2. ON every fresh start, THE app SHALL open on the TOTP view.
3. THE views SHALL NOT be switched by a horizontal swipe, because row swipes delete and restore.
4. THE (i) control SHALL stay the Info entry and SHALL hold the reset of R5.4.
5. EACH view SHALL have its own search field with its own placeholder ("Search codes", "Search passkeys"). Each field SHALL keep its text while the app runs, including across configuration changes and switching views, and SHALL start empty after a fresh start.

### Requirement 7: Showing a code (M14, M15, M18)

1. WHEN the user taps a closed TOTP row, THE app SHALL show the biometric prompt, compute the code in hardware and show the code in the row instead of the name. IF the prompt is cancelled or fails, THEN the row SHALL stay closed.
2. AT most one row SHALL be open. WHILE a row is open:
   1. a tap on another row SHALL close the open row and open the tapped one (R7.1);
   2. a tap on the open row's copy control SHALL copy the code (R9) and leave the row open;
   3. a tap anywhere else, including elsewhere on the open row, SHALL close the open row.
3. WHEN the open row's code expires, THE row SHALL close.
4. WHEN the app goes to the background, EVERY open row SHALL close.
5. WHILE a code is shown (an open row, or the check screen), THE window SHALL have `FLAG_SECURE` set, and SHALL NOT have it otherwise.

### Requirement 8: The TOTP list row (M16, M19, M20)

1. A closed row SHALL show the entry's name and its origin tag (R2.5).
2. An open row SHALL show the code, a copy control and the countdown bar.
3. THE countdown bar SHALL be a thin bar along the row's bottom edge that shrinks from full to empty over the period, with no numbers.
4. A long press on a row, or the "…" control at the row's end (right in a left-to-right layout), SHALL open the entry's management screen.
5. A swipe end-to-start on a row SHALL move the entry to the trash (R10).

### Requirement 9: Copying (M17, M23)

1. THE copy control SHALL put the code on the clipboard marked as sensitive (`ClipDescription.EXTRA_IS_SENSITIVE`).
2. WHEN the copied code expires, THE app SHALL clear the clipboard. *[design]* Clear it only if it still holds KeltKey's clip.

### Requirement 10: Trash (M20, M21, M22)

1. THE TOTP trash SHALL behave as the passkey trash (G1f): the same 30-day grace period, the same purge, the same collapsible **Recently deleted (N)** section, the same order, and an identical look and feel.
2. A swipe start-to-end on a ghost SHALL restore it, as for passkeys.
3. A closed ghost row SHALL look exactly like a passkey ghost row.
4. A tap on a ghost SHALL show its code behind the same biometric prompt as R7.1. AN open ghost row SHALL have the red `errorContainer` background and, above the code, the warning "Deleted. Turn off 2FA at ‹issuer› now, or you may lose access." It SHALL NOT flash or animate for attention.
5. *Delete now* on a ghost SHALL show the biometric prompt titled with the entry's name and carrying a warning to turn off 2FA at the site first. IF the prompt is cancelled or fails, THEN the ghost SHALL stay unchanged.

### Requirement 11: Texts on the Info page (M24)

1. THE backup note on the Info page SHALL be adjusted so that it covers TOTP codes as well as passkeys, including that removing the screen lock deletes every key.
2. Every new or changed text SHALL follow `keltkey-i18n.md`: catalog, contexts and every catalog folder in the same change.

## Open points

These need a maintainer decision before the design is final.

1. **Welcome gate.** Creating a passkey is refused until the Welcome page is accepted (G1g). Does the same apply to adding a TOTP entry? Does the confirmed statement (`welcome_confirm`) change to name TOTP codes, given that 1h stores the accepted text and its hash?
2. **Management screen.** Which fields does it show (for example issuer, account, algorithm, digits, period, security level, origin, created), and can the name be edited as for passkeys?
3. **Icons.** Should TOTP rows show a site icon? The issuer is a name, not a domain, so the passkey favicon fetch does not apply directly.
4. **Duplicates.** What happens when an entry with the same issuer and account already exists?
5. **Import selection.** Does a Google Authenticator import take every account in the export, or does the user pick?
6. **Trash sections.** Does each view have its own Recently deleted section (TOTP ghosts in the TOTP view, passkey ghosts in the Passkeys view)?
7. **List order.** In which order are TOTP entries listed?
8. **QR scanning.** Which scanner (for example ZXing or ML Kit's bundled model), given the new `CAMERA` permission and that no image may leave the device?
