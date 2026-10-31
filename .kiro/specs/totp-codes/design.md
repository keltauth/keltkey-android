# KeltKey — Design: TOTP codes in secure hardware

Related: [requirements](requirements.md) · [spec conventions](../../steering/keltkey-specs.md) · [passkey trash design](../passkey-trash/design.md) ("G1f-M*n*"/"G1f-T*n*") · [welcome gate and Info page design](../welcome-gate-info-page/design.md) ("G1g-M*n*")

**Citation style.** This spec's maintainer decisions are **M1–M37**, its technical decisions **T1**. Decisions of earlier specs are always qualified (`G1f-M21`).

## 0. Decision log (authority)

### 0.1 Maintainer decisions (settled)

| # | Decision | Overrules |
|---|---|---|
| M1 | **TOTP only** (RFC 6238), SHA-1, SHA-256 and SHA-512, digits and period from the source, RFC defaults otherwise. **No HOTP**: HOTP URIs and HOTP entries of an import are rejected with a message; the rest of an import still goes in. | — |
| M2 | **Three ways to add:** scan an `otpauth://totp/…` QR code, type a Base32 secret (with issuer, username, algorithm, digits, period), import a Google Authenticator export (`otpauth-migration://`, including batches over several QR codes). | — |
| M3 | **Origin is recorded and always tagged:** QR, typed or imported. | — |
| M4 | **The secret lives only as bytes in memory** from decoding until the hardware import(s), then is zeroed. Never stored, logged or put on the clipboard. | — |
| M5 | **Scanned or typed: import into StrongBox and the TEE at once**, under temporary aliases, then zero the secret before the check screen. StrongBox is tried for every algorithm unless stopped for it (M9). | — |
| M6 | **Imported entries go straight into the TEE**, without a check screen. | — |
| M7 | **Actual security level is checked and recorded** (`KeyInfo.securityLevel`); a key that landed in software is deleted and the entry refused. | — |
| M8 | **Check screen before saving (scanned or typed only).** Nothing is saved before confirmation. StrongBox import failed → TEE code with **Code accepted** / **Code rejected, cancel**. StrongBox import succeeded → StrongBox code with **Code accepted** (delete the TEE alias, save, reset the counter) / **Code rejected, retry** (subtext "KeltKey will store the key differently"; delete the StrongBox alias, count up, show the TEE code after a new prompt). An expired code offers **Show new code**. Cancel, background or process death discards both aliases. | — |
| M9 | **StrongBox failure counter per hash algorithm**, persisted: up on every *Code rejected, retry*, reset only by *Code accepted* on a StrongBox key of that algorithm. At three, offer **Stop using StrongBox for ‹algorithm›** / **Keep trying**. The stop is undone per algorithm (M27). | — |
| M10 | **Key authentication identical to passkeys:** per use (timeout 0), `AUTH_BIOMETRIC_STRONG or AUTH_DEVICE_CREDENTIAL`, `setInvalidatedByBiometricEnrollment(false)`. Neither passkeys nor TOTP keys may be invalidated by enrolling a biometric or changing the PIN, pattern or password. (Removing the screen lock entirely still deletes every key; Android does that.) | — |
| M11 | **Startup cleanup:** temporary aliases without a database row are deleted at app start. | — |
| M12 | **Bottom navigation bar** with **Codes** (TOTP entries) and **Passkeys**; the app opens on Codes; no swiping between views; (i) stays Info and holds the *Try StrongBox again* entries (M27). | **G1g M16**, the accepted and turned-on or unknown-status case only (it opened the passkey list); the turned-off case still opens the Info page at Setup |
| M13 | **One search field per view**, each with its own placeholder ("Search codes", "Search passkeys") and its own text, kept while the app runs (configuration changes and view switches included), empty after a fresh start. | — |
| M14 | **Tap a row → biometric prompt → the row opens:** it keeps its icon, shows the code in large type and the name in small type at the row's top-start edge. At most one open row. Another row: closes the current, opens the other. The copy control: copies, row stays open. Anywhere else, the open row itself included: closes it. | — |
| M15 | **An open row closes when its code expires**, and every open row closes when the app goes to the background. | — |
| M16 | **Countdown:** a thin bar along the open row's bottom edge, shrinking from full to empty over the period, no numbers. | — |
| M17 | **Copy:** the clip is marked sensitive (`EXTRA_IS_SENSITIVE`). KeltKey's clip is cleared **one period after the code expires** (most sites accept ±1 time step, RFC 6238 §5.2), and earlier, **as soon as the user shows any new code** after a successful prompt: in the list, on the check screen or on a trashed entry. Only KeltKey's own clip is ever cleared; anything else on the clipboard is left alone. | — |
| M18 | **`FLAG_SECURE` only while a code is shown** (an open row or the check screen). | — |
| M19 | **Management** by a long press or the "…" control at the row's end. The open row has room for both the copy control and "…". | — |
| M20 | **Swipe end-to-start moves an entry to the trash; swipe start-to-end restores a ghost.** The TOTP trash is the passkey trash's twin: same handling, same expandable *Recently deleted (N)* header, identical look and feel. | — |
| M21 | **A trashed entry can still show its code** behind the same prompt. Closed ghost rows look exactly like passkey ghost rows; an open ghost row gets the red `errorContainer` background and the warning "Deleted. Turn off 2FA at ‹issuer› now, or you may lose access." above the code. No flashing. | — |
| M22 | ***Delete now*** asks for the biometric prompt titled with the entry's name, with a warning to turn off 2FA at the site first. | — |
| M23 | **No autofill.** Android allows a single autofill service, and Credential Manager has no OTP credential type; copying is the way to hand a code over. | — |
| M24 | **The Info page's backup note** is adjusted to cover TOTP codes as well. | — |
| M25 | **The add control shows a message**, in the role of the passkey sheet's `create_entry_description`: KeltKey cannot export the code; also scan the QR code with another device running KeltKey, or make sure the site provides recovery codes. | — |
| M26 | **The Welcome gate applies to TOTP:** no TOTP entry is added before the Welcome page is accepted, and the confirmed statement (`welcome_confirm`) names TOTP codes as well as passkeys. | — |
| M27 | **No control may destroy keys in bulk.** The app offers no control that deletes several keys at once or resets StrongBox or the TEE. A stopped algorithm (M9) is undone by **Try StrongBox again for ‹algorithm›** in the Info menu, shown only for stopped algorithms; it only makes new entries try StrongBox again and resets the counter, and touches no key. | — |
| M28 | **Each view has its own Recently deleted section.** | — |
| M29 | **Management screen:** the icon with the manual refresh, the editable name (same rename rules as passkeys), the username, the origin, the security level (StrongBox or TEE) as a pill, the algorithm with digits and period, the creation date, the last use (the last time a code was shown), the optional domain and the time to deletion. The name is shown plain. | — |
| M30 | **Optional domain per entry; icons exactly as for passkeys.** With a domain, the favicon fetch and the manual refresh work as for passkeys; without a domain or icon, the KeltKey icon is shown. | — |
| M31 | **Imports take every account** of the export; the user deletes unwanted ones afterwards. **Duplicates are added anyway** (same issuer and username). | — |
| M32 | **The camera permission is asked only by the camera screen** (M35), never for passkeys. Typing a secret works without it. | — |
| M33 | **The TOTP list is sorted alphabetically by name.** **Same name:** in the list, of entries with the same name, every one except the oldest shows its name followed by its creation date in italics. | — |
| M34 | **TOTP list rows have the passkey row format:** two lines, the site name on the first and the username below it. | — |
| M35 | **The add control is a floating "+" button** at the bottom end, above the navigation bar, in the Codes view only. Adding has two screens, both showing the message of M25: the **camera screen** (preview, scanning `otpauth://totp/…` codes and Google Authenticator exports alike, batches included, with no separate import button) with a **Use text instead** button, and the **text screen** (the typing form) with a **Use camera instead** button. **"+"** opens the camera screen, or the text screen if the camera permission is permanently denied. **Use camera instead** always opens the camera screen. **The camera screen** requests the permission while it is not granted and can still be asked for, shows the preview while granted, and, while it is permanently denied, shows an **Open camera settings** button in the same style as the Info page's *Open passkey settings* button, opening Android's App info screen for KeltKey. There is no camera button on the Info page. | — |
| M36 | **Info page exits.** The back arrow and system back return to the view the Info page was opened from; with no such view (a fresh start that opened the Info page) they go to the Codes view. The *Show passkeys* button is replaced by two buttons in the order of the navigation bar: **Show codes** and **Show passkeys**. | **G1g M6** (back shows the passkey list), **G1g M20** (one *Show passkeys* button) |
| M37 | **Broken TOTP entries are handled exactly like broken passkeys.** An entry whose key is gone (for example after the screen lock was removed) is *broken*: struck-through name, red prohibition sign on the icon, *Broken* pill instead of the security-level pill, no icon refresh, swipe end-to-start deletes it for good without a prompt, a broken ghost has no restore and *Delete now* needs no prompt (G1b M8, M9, M11, M13; G1e M8, M10, M11; G1f M3, M5, M9). **A tap opens a broken row without a prompt**, but instead of a code it shows **Key destroyed**, with no copy control and no countdown bar, on the solid red `error` background with `onError` text, one level stronger than an open ghost row's `errorContainer` (M21). Everything else is as for any open row: the same open/close rules, the icon, the small name, the "…" control. This applies to broken ghosts too. | — | — |

### 0.2 Consequences recorded explicitly

- **TOTP keys are not device-bound like passkeys.** The site keeps the secret; a typed or imported secret was known elsewhere before. The origin tag (M3) shows this.
- **There is no backup or export.** A lost or reset phone loses every TOTP entry; the user depends on a second device (M25) or the site's recovery codes.
- **Every code costs one biometric prompt**, on the check screen as in the list (M10).
- **Most entries will live in the TEE.** StrongBox is only required to support HMAC-SHA256, and most sites use SHA-1; StrongBox support for SHA-1 and SHA-512 differs by device, which is why it is tried for every algorithm (M5) and why M9 exists.
- **A rejected code is not always StrongBox's fault.** A typo at the site, a wrong account or a wrong device clock also produce "Code rejected"; resetting the counter only on a StrongBox success (M9) keeps such errors from piling up.
- **A scanned secret leaves traces the app cannot wipe.** The camera's own frame buffers are reused by the camera system, not wiped; the decoder's internal copies and the decoded URI, an immutable Java `String`, stay in memory until garbage collection. Every scanner library shares these limits (T1).
- **Every user accepts the Welcome page again** after updating, because the confirmed statement changes (M26) and the gate compares the stored hash with the current en_US text (G1h M4). No version counter is needed.
- **Codes depend on the device clock.** A clock that is off by more than the site's tolerance produces rejected codes.

### 0.3 Design decisions (technical, made here)

| # | Decision | Overrules |
|---|---|---|
| T1 | **QR scanning with ZXing core (Java) on CameraX `ImageAnalysis`.** ZXing is open source (Apache 2.0), plain Java, without network access, downloaded models or native code, so everything that touches the secret can be audited. It is in maintenance mode but still released. Each frame's luminance is copied into an app-owned array and zeroed after each decode attempt; after the first successful decode the camera is unbound and the result's raw bytes are zeroed. ZXing's internal copies (for example the binarized bit matrix) cannot be zeroed and are left to garbage collection. Rejected: **ML Kit** (closed source, sends usage metrics to Google, which KeltKey's internet permission cannot block), the **Google code scanner** (decodes the secret inside Google Play services, outside KeltKey's process), **zxing-cpp** (actively developed but adds native libraries; no security advantage), the **system camera** (hands the URI to another app). | — |
