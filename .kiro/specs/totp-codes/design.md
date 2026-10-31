# KeltKey — Design: TOTP codes in secure hardware

Related: [requirements](requirements.md) · [spec conventions](../../steering/keltkey-specs.md) · [passkey trash design](../passkey-trash/design.md) ("G1f-M*n*"/"G1f-T*n*") · [welcome gate and Info page design](../welcome-gate-info-page/design.md) ("G1g-M*n*")

**Citation style.** This spec's maintainer decisions are **M1–M38**, its technical decisions **T1–T29**. Decisions of earlier specs are always qualified (`G1f-M21`).

## 0. Decision log (authority)

### 0.1 Maintainer decisions (settled)

| # | Decision | Overrules |
|---|---|---|
| M1 | **TOTP only** (RFC 6238), SHA-1, SHA-256 and SHA-512, 6, 7 or 8 digits (RFC 4226 §5.3), digits and period from the source, RFC defaults otherwise. **No HOTP**: HOTP URIs and HOTP entries of an import are rejected with a message; the rest of an import still goes in. | — |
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
| M17 | **Copy:** the clip is marked sensitive (`EXTRA_IS_SENSITIVE`) and carries a marker of its own copy. KeltKey's clip is cleared **one period after the code expires** (most sites accept ±1 time step, RFC 6238 §5.2), and earlier, **as soon as the user shows any new code** after a successful prompt: in the list, on the check screen or on a trashed entry. KeltKey clears only when it can check the clip: at the clear time if it has window focus, otherwise as soon as it has focus again, and only if the clip still carries its marker. Only KeltKey's own clip is ever cleared; anything else on the clipboard is left alone. Android's own auto-clear, one hour after the copy or the last paste, is the fallback. | — |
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
| M29 | **Management screen:** the icon with the manual refresh, the editable name (same rename rules as passkeys), the username, the origin, the security level (StrongBox or TEE) as a pill, the algorithm (SHA-1, SHA-256 or SHA-512) as a pill with a one-sentence explanation and as a table row, the digits and the period as table rows of their own (no digits pill), the creation date, the last use (the last time a code was shown), the optional domain and the time to deletion. The name is shown plain. | — |
| M30 | **Optional domain per entry; icons exactly as for passkeys.** With a domain, the favicon fetch and the manual refresh work as for passkeys; without a domain or icon, the KeltKey icon is shown. | — |
| M31 | **Imports take every account** of the export; the user deletes unwanted ones afterwards. **Duplicates are added anyway** (same issuer and username). | — |
| M32 | **The camera permission is asked only by the camera screen** (M35), never for passkeys. Typing a secret works without it. | — |
| M33 | **The TOTP list is sorted alphabetically by name.** **Same name:** in the list, of entries with the same name, every one except the oldest shows its name followed by its creation date in italics. | — |
| M34 | **TOTP list rows have the passkey row format:** two lines, the site name on the first and the username below it. | — |
| M35 | **The add control is a floating "+" button** at the bottom end, above the navigation bar, in the Codes view only. Adding has two screens, both showing the message of M25: the **camera screen** (preview, scanning `otpauth://totp/…` codes and Google Authenticator exports alike, batches included, with no separate import button) with a **Use text instead** button, and the **text screen** (the typing form) with a **Use camera instead** button. **"+"** opens the camera screen, or the text screen if the camera permission is permanently denied. **Use camera instead** always opens the camera screen. **The camera screen** requests the permission while it is not granted and can still be asked for, shows the preview while granted, and, while it is permanently denied, shows an **Open camera settings** button in the same style as the Info page's *Open passkey settings* button, opening Android's App info screen for KeltKey. There is no camera button on the Info page. | — |
| M36 | **Info page exits.** The back arrow and system back return to the view the Info page was opened from; with no such view (a fresh start that opened the Info page) they go to the Codes view. The *Show passkeys* button is replaced by two buttons in the order of the navigation bar: **Show codes** and **Show passkeys**. | **G1g M6** (back shows the passkey list), **G1g M20** (one *Show passkeys* button) |
| M37 | **Broken TOTP entries are handled exactly like broken passkeys.** An entry whose key is gone (for example after the screen lock was removed) is *broken*: struck-through name, red prohibition sign on the icon, *Broken* pill instead of the security-level pill, no icon refresh, swipe end-to-start deletes it for good without a prompt, a broken ghost has no restore and *Delete now* needs no prompt (G1b M8, M9, M11, M13; G1e M8, M10, M11; G1f M3, M5, M9). **A tap opens a broken row without a prompt**, but instead of a code it shows **Key destroyed**, with no copy control and no countdown bar, on the solid red `error` background with `onError` text, one level stronger than an open ghost row's `errorContainer` (M21). Everything else is as for any open row: the same open/close rules, the icon, the small name, the "…" control. This applies to broken ghosts too. | — | — |
| M38 | **Schema: no migration and no version bump.** Database version 1 is redefined in place with the TOTP table, as in passkey-trash and favicon-display-name; the exported `1.json` is regenerated; builds before this goal must be uninstalled first, and the README's upgrade note names this goal. | — |

### 0.2 Consequences recorded explicitly

- **TOTP keys are not device-bound like passkeys.** The site keeps the secret; a typed or imported secret was known elsewhere before. The origin tag (M3) shows this.
- **There is no backup or export.** A lost or reset phone loses every TOTP entry; the user depends on a second device (M25) or the site's recovery codes.
- **Every code costs one biometric prompt**, on the check screen as in the list (M10).
- **Most entries will live in the TEE.** StrongBox is only required to support HMAC-SHA256, and most sites use SHA-1; StrongBox support for SHA-1 and SHA-512 differs by device, which is why it is tried for every algorithm (M5) and why M9 exists.
- **A rejected code is not always StrongBox's fault.** A typo at the site, a wrong account or a wrong device clock also produce "Code rejected"; resetting the counter only on a StrongBox success (M9) keeps such errors from piling up.
- **A scanned secret leaves traces the app cannot wipe.** The camera's own frame buffers are reused by the camera system, not wiped; the decoder's internal copies and the decoded URI, an immutable Java `String`, stay in memory until garbage collection. Every scanner library shares these limits (T1).
- **Every user accepts the Welcome page again** after updating, because the confirmed statement changes (M26) and the gate compares the stored hash with the current en_US text (G1h M4). No version counter is needed.
- **Codes depend on the device clock.** A clock that is off by more than the site's tolerance produces rejected codes.
- **Clearing the clipboard has limits.** Android has no expiry per clip, so a code copied just before KeltKey loses focus for good stays until Android's own auto-clear, one hour after the copy or the last paste. Keyboard clipboard histories may keep their own copy, which neither clearing nor `EXTRA_IS_SENSITIVE` (only a hint how to render the clip) can remove.

### 0.3 Design decisions (technical, made here)

| # | Decision | Overrules |
|---|---|---|
| T1 | **QR scanning with ZXing core (Java) on CameraX `ImageAnalysis`.** ZXing is open source (Apache 2.0), plain Java, without network access, downloaded models or native code, so everything that touches the secret can be audited. It is in maintenance mode but still released. Each frame's luminance is copied into an app-owned array and zeroed after each decode attempt; after the first successful decode the camera is unbound and the result's raw bytes are zeroed. ZXing's internal copies (for example the binarized bit matrix) cannot be zeroed and are left to garbage collection. Rejected: **ML Kit** (closed source, sends usage metrics to Google, which KeltKey's internet permission cannot block), the **Google code scanner** (decodes the secret inside Google Play services, outside KeltKey's process), **zxing-cpp** (actively developed but adds native libraries; no security advantage), the **system camera** (hands the URI to another app). | — |
| T2 | **New dependencies, and only these:** CameraX **1.6.2** (`camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-compose`) and ZXing **core 3.5.4** (`com.google.zxing:core`, no `zxing-android-embedded`). Everything else stays as it is: Kotlin 2.4.21, Compose BOM 2026.09.00, Room 2.8.5, androidx.biometric 1.1.0, coroutines 1.11.0, JUnit 4.13.2. No protobuf library, no Base32 library, no WorkManager, no Robolectric. | — |
| T3 | **One new Room entity, `TotpEntity`, in its own table `totp_entries`** of the existing `KeltKeyDatabase` at version 1 (M38). It never shares a table or a DAO with passkeys. Enums (`TotpAlgorithm`, `TotpOrigin`, `SecurityLevel`) are stored by name, as `SecurityLevel` already is. | — |
| T4 | **The secret is a `TotpSecret`, a `javax.crypto.SecretKey` whose `getEncoded()` returns its own array, not a copy**, so that zeroing it after both imports zeroes the bytes the Keystore SPI read. It is never wrapped in a `SecretKeySpec`, which copies the array and cannot be wiped. It is used only inside `use { }`, which zeroes it in `finally`. | — |
| T5 | **Hardware import with `KeyStore.setEntry(alias, SecretKeyEntry(secret), KeyProtection)`** into `AndroidKeyStore` with `PURPOSE_SIGN`, the algorithm's single digest, `setUserAuthenticationRequired(true)`, `setUserAuthenticationParameters(0, AUTH_BIOMETRIC_STRONG or AUTH_DEVICE_CREDENTIAL)`, `setInvalidatedByBiometricEnrollment(false)` and `setIsStrongBoxBacked(…)`. The level is read with `SecretKeyFactory.getInstance(alg, "AndroidKeyStore").getKeySpec(key, KeyInfo::class.java)`. Aliases are `kt_<id>_sb` and `kt_<id>_tee`; a row names the one it keeps. | — |
| T6 | **When StrongBox is tried:** exactly when the phone reports `FEATURE_STRONGBOX_KEYSTORE`, the entry is scanned or typed, and its algorithm is not stopped (M9). The passkeys' `strongbox_disabled` flag is not consulted for TOTP. | — |
| T7 | **A code is an HMAC in hardware, bound to the prompt:** a `Mac` initialised with the entry's key is the prompt's `CryptoObject`; the time step is read **after** the prompt succeeds, so the code shown is the current one. Truncation, formatting and expiry are pure (`totp/TotpCode.kt`). | — |
| T8 | **Parsers are pure Kotlin, JVM-tested:** `Base32`, `OtpAuthUri` (`otpauth://`), `MigrationPayload` (a hand-written reader for the fields of `MigrationPayload` and `OtpParameters` listed in §6.3) and the classification of a scanned text. Limits: a secret of 8–64 bytes, 6, 7 or 8 digits, a period of 10–300 s, issuer up to 64 and username up to 128 characters after cleaning. | — |
| T9 | **Each QR code of an export is imported as soon as it is decoded.** Its accounts go into the TEE and are saved before the next code is scanned, so no secret waits in memory for a later scan (M4). The camera screen tracks the batch (`batch_id`, `batch_size`, the indices done) and asks for the missing codes; a code already done is ignored. | — |
| T10 | **Startup cleanup is `TotpKeyCleanup`, started once per process by `MainActivity.onCreate`** on the app scope. It deletes every `kt_` alias that no `totp_entries` row names. `TotpImporter` awaits it before it creates an alias, so it never deletes a key of an import in progress. | — |
| T11 | **StrongBox counters and stops live in `TotpSettings`** (SharedPreferences file `totp_settings`, keys `sb_failures_<ALG>` and `sb_stopped_<ALG>`), with the rules in the pure `StrongBoxRules`. They are not backed up, like `app_settings`. | — |
| T12 | **The check screen is a pure state machine, `CheckFlow`, held by `AddCodeViewModel`.** The view model survives a rotation; going to the background is `onStop` with `!isChangingConfigurations`, which discards both aliases and leaves the check screen (M8). | — |
| T13 | **Navigation:** `AppScreen.LIST` becomes `AppScreen.MAIN`, with a separate saveable `MainView` (`CODES`, `PASSKEYS`, initially `CODES`). The Info page's back and *Show codes* / *Show passkeys* set `requested = MAIN`, so back returns to the view it was opened from, and after a fresh start that opened the Info page to Codes (M36). Both search texts and both trash-expansion choices are hoisted into `MainActivity`'s composition, above the `when`, so switching views and the Info page keep them (M13). | **G1g-T6** (the `LIST` destination) |
| T14 | **The navigation bar is a slot of the two list screens' `Scaffold`s**, so it shows on the Codes and Passkeys lists only; detail, management, add and check screens have a back arrow and no bar. The "+" button is the Codes list `Scaffold`'s `floatingActionButton`. | — |
| T15 | **The open row is state in `CodesViewModel`** (`OpenRow`: id, kind, code, expiry, period). "A tap anywhere else" uses a claim flag, not pointer consumption: the `onClick` and `onLongClick` of a row, and the `onClick` of the copy and "…" controls, set `tapClaimed = true`. A pointer observer wraps the whole Codes list `Scaffold` (top bar, search field, list, FAB, navigation bar); in `PointerEventPass.Final` it acts on the up event of a gesture that stayed within touch slop, calls `closeOpen()` if `tapClaimed` is false, and always resets the flag. A row's own tap goes through `onRowTap`. Accessibility click actions produce no pointer events, so under TalkBack only another row, a screen change, expiry, the background and focusing the search field close the open row; other controls leave it open until expiry (§8.2). A configuration change keeps the open row and its countdown; every close rule that reacts to the activity (`onStop`, the list leaving the composition) checks `!isChangingConfigurations` (§8.2). | — |
| T16 | **`FLAG_SECURE` follows one derived boolean in `MainActivity`**: `(screen == MAIN && view == CODES && codesVm.showsCode) || addVm.showsCode`, applied in a `DisposableEffect`. A broken open row and an expired check code do not count. | — |
| T17 | **`CodeClipboard`** writes the clip with a random per-copy marker in the description's extras, keeps the pending clear (marker, clear time) in SharedPreferences `clipboard`, and clears only through `tryClear()`, which `MainActivity` calls while its window has focus: on focus gain, at the clear time, and right after a new code is shown. It reads only `getPrimaryClipDescription()`, which shows no "pasted" toast. Focus gating is required by the platform, not chosen: reading the clip, its description included, needs window focus, while `clearPrimaryClip` does not; Android's own auto-clear timer restarts on every read (§18 item 2). Clearing without the marker check is excluded by M17. | — |
| T18 | **The TOTP list reuses the passkey list's rules and parts.** `PasskeyActions.kt` (states, swipes, buttons, prompts, *Delete now* marks, `SwipeDispatch`) applies to TOTP entries unchanged. The swipe wrapper, the Recently deleted header, the swipe background and the search field move out of `CredentialListScreen.kt` into a shared `ui/credentials/ListParts.kt`, used by both lists, each with its own texts (T29). | — |
| T19 | **One header for both kinds of entry:** `CredentialHeader.kt` gains `EntryHeader(EntryHeaderData, …)`; `CredentialHeader(item, …)` maps a passkey onto it with `PASSKEY_TEXTS` (T29). The broken cues stay in `brokenCue` and `BrokenChipOverlay` only (G1e-T12). | — |
| T20 | **`FaviconService` takes the write as a parameter.** Its private `attempt(host, label, store: suspend (ByteArray) -> Int)` takes the write; new public `fetchOnce(host, label, store)` and `refresh(host, label, store)` use it, and the existing `fetchAfterRegistration(credentialId, rpId)` and `refresh(credentialId, rpId)` stay as wrappers passing `{ repository.setIcon(credentialId, it) }`, so their callers are unchanged. The TOTP paths pass `{ totpRepository.setIcon(id, it) }`. Setting or changing a domain writes the domain and clears the icon in one `UPDATE`, then fetches once; removing it clears both. | — |
| T21 | **Camera permission state is pure:** `cameraPermission(granted, asked, showRationale)` gives `NOT_GRANTED`, `GRANTED` or `PERMANENTLY_DENIED`. Whether KeltKey has asked is a `TotpSettings` flag set just before the request. The camera screen is the authority: it requests automatically once per visit in every state but `GRANTED` (a visit starts when the camera screen is entered from another screen; a rotation continues it, because the flag is held in `rememberSaveable`), also when classified `PERMANENTLY_DENIED` (rationale `false` also follows a dismissed dialog, an expired one-time grant or auto-revoke), and offers *Allow camera* after a denial in a visit that was `NOT_GRANTED`. | — |
| T22 | **The scanner pipeline:** `Preview` into `CameraXViewfinder` and `ImageAnalysis` (`STRATEGY_KEEP_ONLY_LATEST`, YUV_420_888, a `ResolutionSelector` with `ResolutionStrategy(Size(1280, 720), FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)`) on a single-thread executor; `QrAnalyzer` copies the Y plane row by row into one app-owned array, decodes with `QRCodeReader` (`POSSIBLE_FORMATS = QR_CODE`), zeroes the array in `finally`, and after the first decode zeroes `Result.rawBytes` and every `BYTE_SEGMENTS` array, unbinds and delivers the text once. | — |
| T23 | **The (i) control becomes a menu only while an algorithm is stopped.** Otherwise it opens the Info page directly, as today. With a stopped algorithm it opens a `DropdownMenu`: *Info*, then one *Try StrongBox again for ‹algorithm›* per stopped algorithm. | — |
| T24 | **New icons are Material Symbols Outlined XMLs**, copied as in G1f-T17: `pin` (Codes), `passkey` (Passkeys), `content_copy` (copy) and `more_horiz` ("…"). "+" is `Icons.Filled.Add` from `material-icons-core`. | — |
| T25 | **Names:** issuer and username are cleaned at parse time (the characters of `[\p{Cc}\p{Cf}\u2028\u2029]` except U+200C and U+200D removed, the set of `DisplayNameRules`; runs of `Char.isWhitespace` collapsed to one space; trimmed; cut at 64 and 128 UTF-16 units, one unit less if the cut would leave a lone high surrogate). The default name is the issuer, else the username, cut to 64; it may be empty, and an empty name is shown as *Unnamed code*. Renaming uses `DisplayNameRules.check` unchanged; its *Default* stores the default name. | — |
| T26 | **A key found missing at use is broken at once.** When `initMac` finds no key or cannot load it (`UnrecoverableKeyException`), `CodesViewModel` adds the id to `lostKeys`, which overrides `hasKey` for the lifetime of the view model, and the row opens as broken. A code shown broken this way whose alias still exists is deleted for good only after the *Delete now* confirmation: `removeLeftover` finds the alias and hands over to the confirmed path instead of refusing. | — |
| T27 | **One prompt at a time across the app.** `MainActivity`'s `confirming` job guards the passkey *Delete now*, the TOTP *Delete now*, showing a code in the list and on the check screen. `BiometricAuth` gains `authenticateMac`, a sibling of `authenticate` on the shared `prompt`. | — |
| T28 | **One purge for both trashes.** `TrashPurge` purges passkeys and TOTP entries in one run, each in its own `try`, so a failure in one does not stop the other. | — |
| T29 | **TOTP codes have their own string keys.** Every text that names, labels, describes or acts on a TOTP entry has a key of its own, also where its English text equals the passkey key's, so that each catalog folder can translate it with the grammar of its word for "code" (§12). The shared list, header, management and rename parts take their texts as an `EntryTexts` value (`ui/credentials/EntryTexts.kt`: string and plural resource ids) with the two instances `PASSKEY_TEXTS` (the existing keys, so passkey screens render exactly as before) and `CODE_TEXTS` (the code twins). Only app-wide controls that name no entry stay shared (§12). | — |

## 1. Overview

**Data.** A new table `totp_entries` holds each entry's metadata, never its secret. The database stays at version 1 (M38). `TotpRepository` mirrors `CredentialRepository`: key first, then row, for every deletion for good; `moveToTrash`, `restore` and `purgeExpired` reuse `data/Trash.kt`'s rules.

**Keys.** `TotpKeyStore` imports an HMAC key into StrongBox or the TEE with the passkeys' authentication parameters, reads its actual level, refuses software keys and initialises the `Mac` for a prompt. `TotpImporter` owns the Welcome gate, the StrongBox decision, both imports, the zeroing of the secret and the saving of imported entries.

**Adding.** "+" opens the camera screen or, with the permission permanently denied, the text screen. The camera screen scans `otpauth://totp/…` and `otpauth-migration://` codes. A scanned or typed entry goes to the check screen, driven by `CheckFlow`; an export's accounts are saved straight away.

**Showing.** A tap on a row prompts, computes the code in hardware and opens the row. `CodesViewModel` holds the open row, closes it on expiry, on another tap and in the background, and stores the last use. `CodeClipboard` copies and clears.

**Lists.** The Codes view and the Passkeys view share the swipe row, the trash rules, the Recently deleted section, the header and the search field. A bottom navigation bar switches between them.

**Management.** `CodeDetailScreen` follows `CredentialDetailScreen`: header with refresh, rename, pills, property table, domain editor and the per-state top-bar actions.

## 2. Technology stack (locked)

Kotlin 2.4.21, Jetpack Compose (BOM 2026.09.00, Material 3 `NavigationBar`, `FloatingActionButton`, `SwipeToDismissBox`, `DropdownMenu`, `material-icons-core`), Room 2.8.5 with KSP and schema export at version 1, kotlinx-coroutines 1.11.0, androidx.biometric 1.1.0 (`BiometricPrompt.CryptoObject(Mac)`), androidx.activity 1.13.0 (`rememberLauncherForActivityResult(RequestPermission())`), Android Keystore (`KeyProtection`, `KeyInfo`, `javax.crypto.Mac`), `android.content.ClipboardManager`, SharedPreferences, `java.util.Base64`, `java.net.IDN`, JUnit 4.13.2. **Added (T2):** `androidx.camera:camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-compose`, all 1.6.2, and `com.google.zxing:core:3.5.4`, declared in `gradle/libs.versions.toml` (`camerax = "1.6.2"`, `zxing = "3.5.4"`). Nothing else is added.

## 3. Files

Paths below `app/src/main/java/net/keltsch/keltkey/` unless stated.

| File | Change | § |
|---|---|---|
| `gradle/libs.versions.toml`, `app/build.gradle.kts` | CameraX and ZXing (T2) | 2 |
| `app/src/main/AndroidManifest.xml` | `CAMERA` permission; `<uses-feature android:name="android.hardware.camera" android:required="false"/>`; the INTERNET comment names the favicon fetch for a code's domain | 7.2, 10.4 |
| `data/TotpEntity.kt` | **new**: entity, `TotpOrigin` | 4.1 |
| `data/TotpDao.kt` | **new** | 4.2 |
| `data/TotpRepository.kt` | **new** | 4.2 |
| `data/KeltKeyDatabase.kt` | `entities = [CredentialEntity::class, TotpEntity::class]`, `totpDao()`, KDoc names this goal | 4.1 |
| `app/schemas/net.keltsch.keltkey.data.KeltKeyDatabase/1.json` | regenerated by the build; the only schema file | 4.1 |
| `data/TrashPurge.kt` | purges both repositories (T28) | 10.1 |
| `data/WelcomeAcceptance.kt`, `data/AppSettings.kt` | unchanged; the new `welcome_confirm` changes the reference hash | 11.4 |
| `totp/TotpAlgorithm.kt` | **new**, pure: `SHA1`, `SHA256`, `SHA512` with JCA name, digest and `@StringRes labelRes` | 5.1 |
| `totp/TotpSecret.kt` | **new**: the zeroable `SecretKey` (T4) | 5.1 |
| `totp/Base32.kt`, `totp/OtpAuthUri.kt`, `totp/MigrationPayload.kt`, `totp/ScannedText.kt`, `totp/EntryText.kt` | **new**, pure parsers and cleaning (T8, T25) | 6 |
| `totp/TotpCode.kt` | **new**, pure: time step, truncation, formatting, expiry, clear time | 8.3 |
| `totp/TotpKeyStore.kt` | **new**: import, level, `initMac`, delete, aliases (T5) | 5.2 |
| `totp/TotpImporter.kt` | **new**: gate, StrongBox decision, imports, saving (T6, T9) | 5.3 |
| `totp/TotpKeyCleanup.kt` | **new** (T10) | 5.4 |
| `totp/StrongBoxRules.kt` | **new**, pure (T11) | 7.5 |
| `totp/TotpSettings.kt` | **new**: counters, stops, camera-asked flag (T11, T21) | 7.5 |
| `totp/CodeClipboard.kt`, `totp/ClipRules.kt` | **new**; `ClipRules` pure (T17) | 9 |
| `totp/QrAnalyzer.kt` | **new**: CameraX analyzer with ZXing (T22) | 6.5 |
| `AppContainer.kt` | `totpKeyStore`, `totpRepository`, `totpSettings`, `totpImporter`, `totpKeyCleanup`, `codeClipboard`; `trashPurge` gets the TOTP repository; `faviconService` keeps its constructor | 5, 9, 10 |
| `favicon/FaviconService.kt` | `attempt` takes `store`; new `fetchOnce` and `refresh` with `store`; the passkey entry points become wrappers (T20) | 10.4 |
| `provider/BiometricAuth.kt` | `authenticateMac` (T27) | 8.2 |
| `ui/MainActivity.kt` | `MainView`, navigation bar, hoisted search and trash state, Info exits, code prompt, *Delete now* for codes, `FLAG_SECURE`, clipboard focus hooks, background handling, cleanup start | 7, 8, 9, 11 |
| `ui/onboarding/InfoRules.kt` | `AppScreen.MAIN`, `MainView`, `backTarget(INFO) = MAIN`, `startScreen` (T13) | 11.1 |
| `ui/onboarding/InfoScreen.kt` | *Show codes* and *Show passkeys* | 11.2 |
| `ui/credentials/EntryTexts.kt` | **new**: `EntryTexts`, `PASSKEY_TEXTS`, `CODE_TEXTS` (T29) | 12 |
| `ui/credentials/ListParts.kt` | **new**: `SwipeRow`, `RecentlyDeletedHeader` (header text as a parameter), `SwipeBackground`, `ListSearchField` (with `onFocused`), `lookLabel(look, texts)`, `GHOST_ALPHA`, `InfoAction` (T18, T23, T29) | 8.1 |
| `ui/credentials/CredentialListScreen.kt` | uses `ListParts.kt` with `PASSKEY_TEXTS`; `navigationBar` slot; placeholder `search_hint`; (i) as `InfoAction` | 8.1, 11 |
| `ui/credentials/CredentialsRoute.kt` | `query`, `onQueryChange`, `trashExpanded`, `onToggleTrash`, `navigationBar`, `stoppedAlgorithms`, `onTryStrongBox` as parameters | 11.1 |
| `ui/credentials/CredentialHeader.kt` | `EntryHeaderData`, `EntryHeader(…, texts)`; `CredentialHeader` delegates with `PASSKEY_TEXTS` (T19, T29) | 8.4 |
| `ui/credentials/CredentialDetailScreen.kt` | `TopBarIcon(look, texts)` becomes `internal`; the pill descriptions use `texts.pillA11y`; the screen passes `PASSKEY_TEXTS` | 10.3 |
| `ui/credentials/TrashText.kt` | `countdownText(c, texts)` (T29) | 10.3 |
| `ui/credentials/DisplayNameDialog.kt` | `texts: EntryTexts` parameter for its title, label, *Default* and error texts; checks unchanged (T29) | 10.3 |
| `ui/credentials/PillExplanation.kt` | `CODE_STRONGBOX`, `CODE_TEE`, `CODE_SECURE_HARDWARE`, `CODE_BROKEN`, `CODE_DELETED`, `CODE_DELETED_BROKEN`, `ofCode`, `ofCodeTrash`; the KDoc's "The eight pill states" becomes "fourteen" | 10.3 |
| `ui/codes/CodeItem.kt` | **new**: `CodeItem` (entity, `hasKey`, icon, state) | 8.1 |
| `ui/codes/CodeListOrder.kt`, `ui/codes/CodeListSections.kt` | **new**, pure: sort, filter, same-name dates, sections | 8.1 |
| `ui/codes/OpenRowRules.kt` | **new**, pure: open and close transitions (T15) | 8.2 |
| `ui/codes/CameraRules.kt` | **new**, pure: permission state and targets (T21) | 7.2 |
| `ui/codes/CheckFlow.kt` | **new**, pure (T12) | 7.6 |
| `ui/codes/CodesViewModel.kt` | **new** | 8, 10 |
| `ui/codes/AddCodeViewModel.kt` | **new** | 7 |
| `ui/codes/CodesRoute.kt` | **new**: list, management, camera, text and check screens | 7, 8 |
| `ui/codes/CodeListScreen.kt`, `ui/codes/CodeRow.kt` | **new** | 8 |
| `ui/codes/CameraScreen.kt`, `ui/codes/TextScreen.kt`, `ui/codes/CheckScreen.kt` | **new** | 7 |
| `ui/codes/CodeDetailScreen.kt`, `ui/codes/DomainDialog.kt` | **new** | 10.3 |
| `ui/codes/CountdownBar.kt` | **new** | 8.3 |
| `res/drawable/ic_pin.xml`, `ic_passkey.xml`, `ic_content_copy.xml`, `ic_more_horiz.xml` | **new** (T24) | 11.3 |
| `res/values/strings.xml`, every `res/values-*/strings.xml`, `i18n/TRANSLATION_KEYS.md` | §12 | 12 |
| `app/src/test/…` | §15 | 15 |
| `README.md`, `ROADMAP.md` | §16 | 16 |

**Not changed:** `keystore/HardwareKeyStore.kt`, `keystore/KeyGenerationAttempts.kt`, `keystore/SecurityLevel.kt`, the provider service and activities, `data/CredentialEntity.kt`, `CredentialDao.kt`, `CredentialRepository.kt`, `data/Trash.kt`, `authenticator/Authenticator.kt`, `ui/credentials/CredentialListViewModel.kt`, `ui/credentials/PasskeyActions.kt`, `CredentialListOrder.kt`, `CredentialListSections.kt`, `res/xml/*`, `versionCode`, every earlier spec folder.

## 4. Data layer

### 4.1 Entity and schema (T3, M38)

```kotlin
@Entity(tableName = "totp_entries", indices = [Index(value = ["keystore_alias"], unique = true)])
class TotpEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,                    // 16 random bytes, base64url without padding
    @ColumnInfo(name = "keystore_alias") val keystoreAlias: String,         // kt_<id>_sb or kt_<id>_tee
    @ColumnInfo(name = "issuer") val issuer: String,                        // cleaned (T25), may be ""
    @ColumnInfo(name = "user_name") val userName: String,                   // cleaned (T25), may be ""
    @ColumnInfo(name = "display_name") val displayName: String,             // may be "" (shown as "Unnamed code")
    @ColumnInfo(name = "algorithm") val algorithm: TotpAlgorithm,
    @ColumnInfo(name = "digits") val digits: Int,                           // 6, 7 or 8
    @ColumnInfo(name = "period_seconds") val periodSeconds: Int,            // 10..300
    @ColumnInfo(name = "origin") val origin: TotpOrigin,                    // QR, TYPED, IMPORTED
    @ColumnInfo(name = "security_level") val securityLevel: SecurityLevel,
    @ColumnInfo(name = "domain") val domain: String?,                       // ASCII host or null (§10.4)
    @ColumnInfo(name = "icon") val icon: ByteArray?,                        // PNG as for passkeys, null = KeltKey icon
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "last_used_at") val lastUsedAt: Long?,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
)
```

A plain class (it holds a `ByteArray`), as `CredentialEntity`. `TotpOrigin` is an enum in the same file. `KeltKeyDatabase` lists both entities at `version = 1`, keeps `exportSchema = true`, adds `abstract fun totpDao(): TotpDao`, and adds no `Migration`, `autoMigrations` or `fallbackToDestructiveMigration…()`. Its KDoc becomes: "Version 1 was redefined without a version bump, by maintainer decision, in goal 3a (`credentials.attestation`), in favicon-display-name (`display_name`, `icon`), in passkey-trash (`deleted_at`) and in totp-codes (`totp_entries`). Builds before the latter must be uninstalled first." The build regenerates `1.json`: it gains the `totp_entries` table and a new `identityHash`, so an older install crashes with "Room cannot verify the data integrity" at the first database access. The remedy is to uninstall first (README upgrade note, §16; device-test prerequisite).

The ids are `Base64Url.encode(SecureRandom 16 bytes)` (existing `webauthn/Base64Url.kt`); a collision with an existing alias is retried as `Authenticator` does for passkeys.

### 4.2 DAO and repository

`TotpDao`: `findById(id)`, `insert(entity)` (`ABORT`), `deleteById(id): Int`, `touch(id, at)`, `updateDisplayName(id, name): Int`, `updateIcon(id, png): Int`, `updateDomain(id, domain: String?): Int` (`UPDATE totp_entries SET domain = :domain, icon = NULL WHERE id = :id AND deleted_at IS NULL`), `moveToTrash(id, now): Int` (`… WHERE deleted_at IS NULL`, as G1f-T3), `restore(id): Int`, `findInTrash()`, `allAliases(): List<String>`, `observeAll(): Flow<List<TotpEntity>>`.

`TotpRepository(db, totpKeyStore)` wraps them one to one and owns the delete half of the invariant "no usable entry without both a key and a row": `delete(entity)` deletes the key, then the row, and returns the row count; `purgeExpired(now)` filters `findInTrash()` with `isExpired` from `data/Trash.kt` and calls `delete` for each, as `CredentialRepository.purgeExpired` does. `insertImported(entity)` and `insertChecked(entity, discardAlias)` insert the row and then delete `discardAlias` (if any); a failed alias delete leaves a temporary alias that the next start removes (M11).

## 5. Keys and secrets

### 5.1 The secret (M4, R3.1, T4)

```kotlin
class TotpSecret(private val bytes: ByteArray, private val algorithm: TotpAlgorithm) : SecretKey {
    override fun getAlgorithm() = algorithm.jcaName          // "HmacSHA1", "HmacSHA256", "HmacSHA512"
    override fun getFormat() = "RAW"
    override fun getEncoded(): ByteArray = bytes             // the array itself, on purpose
    override fun destroy() = bytes.fill(0)
    override fun isDestroyed() = bytes.all { it == 0.toByte() }
}
inline fun <R> TotpSecret.use(block: (TotpSecret) -> R): R = try { block(this) } finally { destroy() }
```

The parsers return the decoded secret as a fresh `ByteArray` that only a `TotpSecret` takes over. `AndroidKeyStoreSpi.setSecretKeyEntry` calls `getEncoded()` once per import and sends the array to keystore2; the copy in the binder parcel belongs to the system and is outside the app's reach. `TotpAlgorithm` maps `SHA1` → (`HmacSHA1`, `DIGEST_SHA1`, `R.string.algorithm_sha1`), `SHA256` → (`HmacSHA256`, `DIGEST_SHA256`, `R.string.algorithm_sha256`), `SHA512` → (`HmacSHA512`, `DIGEST_SHA512`, `R.string.algorithm_sha512`); the third value is `@StringRes val labelRes`. These non-translatable resources ("SHA-1", "SHA-256", "SHA-512", §12) are the only source of an algorithm's label: the text screen's segmented buttons, the management screen's algorithm pill and `label_algorithm` row, `strongbox_stop_body`, `strongbox_stop` and `try_strongbox_again` all use `stringResource(alg.labelRes)`. Log lines use the enum name (`SHA1`).

A typed secret necessarily passes through the text field's `String`. The text screen sets that field to `""` right after the import, so it is gone from the composition; the `String` itself stays in memory until garbage collection. This is the typed counterpart of the scanned URI in §0.2.

### 5.2 `TotpKeyStore` (M5, M7, M10, T5)

All functions block and run on `Dispatchers.IO`.

- `import(alias, secret, strongBox): SecurityLevel` builds the `KeyProtection` of T5 and calls `setEntry`. It then reads `KeyInfo` and maps `securityLevel` as `HardwareKeyStore.enforceHardware` does: `STRONGBOX`, `TRUSTED_ENVIRONMENT`, `UNKNOWN_SECURE`; anything else, or `!isUserAuthenticationRequirementEnforcedBySecureHardware`, deletes the alias and throws `TotpKeyException(SOFTWARE)`. A StrongBox import whose level is not `STRONGBOX` deletes the alias and throws `TotpKeyException(STRONGBOX_FAILED)`. Any `Exception` from `setEntry` or the `KeyInfo` read deletes the alias and throws `STRONGBOX_FAILED` for a StrongBox import, `IMPORT_FAILED` for a TEE import. The log line names the exception class and the numeric code of the first `android.security.KeyStoreException` in the cause chain, as `HardwareKeyStore.code()` does.
- `initMac(alias): Mac` loads the key; `null` or `UnrecoverableKeyException` throws `TotpKeyException(KEY_MISSING)`; any other failure `INTERNAL`. It returns `Mac.getInstance(alg).apply { init(key) }`.
- `containsAlias(alias)`, `delete(alias)` (logs WARN on failure, never throws, as `HardwareKeyStore.delete`), `aliases(prefix = "kt_")`.

`TotpKeyException(reason)` is a new exception in `totp/`, separate from `AuthenticatorException`, so the provider's error mapping stays untouched. Its log messages never contain the secret, the code, the issuer or the username; aliases are logged as their first 11 characters.

### 5.3 `TotpImporter` (M5, M6, M7, M9, M26, T6, T9)

`TotpImporter(keyStore, repository, settings: AppSettings, totpSettings, cleanup, hasStrongBox: Boolean)` is the only place that creates TOTP keys.

- `importForCheck(source: TotpSource): PendingEntry` (scanned or typed). Its whole body is `source.secret.use { }`, so every exit (gate refusal, cancellation while awaiting cleanup, an id collision that throws, an import failure) zeroes the secret. Inside it, it refuses with `TotpKeyException(WELCOME_NOT_ACCEPTED)` unless `settings.welcomeAccepted` (M26), awaits `cleanup.done`, picks a new id, then: if `StrongBoxRules.tryStrongBox(hasStrongBox, totpSettings.isStopped(alg))`, imports into StrongBox under `kt_<id>_sb`, catching `STRONGBOX_FAILED` (logged WARN `TOTP: StrongBox import failed for <ALG>`, the entry goes on with the TEE only); then imports into the TEE under `kt_<id>_tee`. A TEE failure or `SOFTWARE` deletes both aliases and rethrows. The secret is zeroed by `use` before the function returns, so before the check screen (R3.2). The result names both aliases, the TEE level, whether StrongBox succeeded, and the cleaned metadata.
- `importExported(entries: List<MigrationEntry>): ImportReport` (an export's part). Its body is `try { … } finally { entries.forEach { it.secret?.destroy() } }`, so the secrets of later entries are zeroed when the gate refuses or an earlier step throws. Same gate and cleanup wait; each entry's secret goes into the TEE only under `kt_<id>_tee` inside its own `use { }`, and the row is inserted at once with origin `IMPORTED` (M6). One entry's failure does not stop the others: it is counted in the report and its alias deleted. Entries rejected by the parser (HOTP, invalid) are counted there too.
- `save(pending, keep: StrongBox | Tee, lastShownAt: Long?)`: re-checks the gate, inserts the row with the kept alias and its level, then deletes the other alias (§4.2). `lastUsedAt` is the moment the last check code was shown (R7.6).
- `discard(pending)`: deletes both aliases; never throws.

### 5.4 Startup cleanup (M11, T10)

`TotpKeyCleanup.start()` is idempotent and launches once on the app scope: it reads `keyStore.aliases("kt_")` and `dao.allAliases()` and deletes every alias not in the table, logging INFO with the count. `done` is a `CompletableDeferred<Unit>` completed in `finally`, so an exception (logged WARN) never blocks adding. Passkey aliases start with `kk_` and are never listed.

## 6. Parsing and scanning (T1, T8, T22, M1, M2)

### 6.1 Base32

`Base32.decode(text: CharSequence, start, end): Base32Result` per RFC 4648, with `sealed interface Base32Result { class Ok(val bytes: ByteArray); data object BadCharacter; data object BadLength }`: case-insensitive `A–Z2–7`, spaces and `-` skipped (typed input), trailing `=` allowed, any other character → `BadCharacter`. A number of significant characters that is 1, 3 or 6 modulo 8 → `BadLength`. The text screen maps `BadCharacter` to `secret_error_invalid` and `BadLength`, like a decoded length outside 8–64 bytes, to `secret_error_length`; the URI parser maps both to `Invalid`. Leftover bits are dropped. It works on index ranges, so the secret never becomes a `String` of its own. Intermediate buffers are zeroed.

### 6.2 `otpauth://` URIs

`OtpAuthUri.parse(text): ParsedUri` returns `Totp(TotpSource)`, `Hotp` or `Invalid(reason)`; it is reached only for texts starting with `otpauth://` (case-insensitive). Rules:

| Part | Rule | On failure |
|---|---|---|
| type | `totp` or `hotp`, case-insensitive | `Invalid` |
| label | path after the type, percent-decoded as UTF-8; `+` stays literal; split at the first `:` (or decoded `%3A`) into issuer prefix and username; without `:` the whole label is the username | `Invalid` on a bad `%` sequence |
| `secret` | required; Base32 (§6.1), decoded straight from the URI's index range; a `%` in it is percent-decoded into a `CharArray` that is zeroed afterwards | missing or undecodable → `Invalid` |
| secret length | 8 to 64 bytes | `Invalid` |
| `issuer` | optional, percent-decoded, `+` → space; wins over the label prefix | — |
| `algorithm` | `SHA1`, `SHA256`, `SHA512`, case-insensitive; default `SHA1` | other → `Invalid` |
| `digits` | `6`, `7` or `8`; default 6 | other → `Invalid` |
| `period` | integer 10–300; default 30 | other → `Invalid` |
| other parameters, repeated parameters | ignored; the first occurrence wins | — |

Issuer and username are then cleaned by `EntryText.clean`: remove every match of `[\p{Cc}\p{Cf}\u2028\u2029]` except U+200C and U+200D (the set of `DisplayNameRules.CANDIDATES` and its allowed joiners; U+0020 and other spaces are kept), collapse each run of `Char.isWhitespace` characters to one space, trim, then cut at 64 (issuer) or 128 (username) UTF-16 units, one unit less if the last kept unit is a high surrogate. `Hotp` is returned for a valid `hotp` type before the secret is decoded, so an HOTP secret is never decoded at all.

### 6.3 Google Authenticator exports

`MigrationPayload.parse(text)` accepts `otpauth-migration://offline?data=…`: the `data` parameter is percent-decoded, spaces become `+`, missing `=` padding is added, and it is decoded with `java.util.Base64.getDecoder()`; a decoding error makes the scan `InvalidTotp`. The protobuf reader supports wire types 0 (varint), 1 (64-bit), 2 (length-delimited) and 5 (32-bit), skips unknown fields, and returns `null` on a truncated or malformed message.

| Field | Meaning | Rule |
|---|---|---|
| 1 `otp_parameters` (repeated) | one account | parsed below |
| 2 `version`, 3 `batch_size`, 4 `batch_index`, 5 `batch_id` | batch | a size below 1 or an index outside `0 until size` makes the part a single code |
| account 1 `secret` | bytes | copied into a new array; 8–64 bytes, else the account is `Invalid` |
| account 2 `name`, 3 `issuer` | strings | `name` without its `issuer:` prefix is the username; cleaned (T25) |
| account 4 `algorithm` | 0 unspecified, 1 SHA1, 2 SHA256, 3 SHA512, 4 MD5 | 0 → SHA1; 4 or unknown → `Invalid` |
| account 5 `digits` | 0 unspecified, 1 six, 2 eight | 0 → 6; other → `Invalid` |
| account 6 `type` | 1 HOTP, 2 TOTP | 1 → `Hotp` (secret not copied); 0 or other → `Invalid` |

The period is 30 s (the format has none). An account marked `Invalid` after its secret was copied has that copy zeroed before `parse` returns. The decoded payload array is zeroed when parsing ends.

### 6.4 Classifying a scan

`ScannedText.classify(text)` gives `Totp`, `Hotp`, `Migration(part)`, `InvalidTotp` (an `otpauth://` or `otpauth-migration://` text that failed) or `NotTotp` (anything else). The text is never logged or shown.

### 6.5 `QrAnalyzer` and the camera (T1, T22, R3.9)

`QrAnalyzer(onText: (String) -> Unit) : ImageAnalysis.Analyzer`. For each frame: if a result was delivered, close and return. Otherwise copy the Y plane (`planes[0]`, honouring `rowStride`) into one reused `ByteArray(width * height)`, build `PlanarYUVLuminanceSource(buf, w, h, 0, 0, w, h, false)`, `BinaryBitmap(HybridBinarizer(...))`, decode with `QRCodeReader` and hints `POSSIBLE_FORMATS = listOf(BarcodeFormat.QR_CODE)`. `NotFoundException`, `ChecksumException` and `FormatException` mean "next frame". `finally`: `buf.fill(0)`, `image.close()`. On success it sets an `AtomicBoolean`, zeroes `result.rawBytes` and each array in `result.resultMetadata[BYTE_SEGMENTS]`, and posts the text to the main thread once. QR codes are orientation-free, so frames are not rotated.

`CameraScreen` gets the provider with `ProcessCameraProvider.awaitInstance(context)`, binds `Preview` (its `SurfaceRequest` shown by `CameraXViewfinder`) and `ImageAnalysis` to the composition's `LifecycleOwner` with `DEFAULT_BACK_CAMERA`, and unbinds both when a text is delivered, when it leaves the composition, and in `onDispose`. The executor is shut down in `onDispose`. A new scan (after a message or for a batch's next code) binds again with a fresh `QrAnalyzer`.

## 7. Adding an entry

### 7.1 Screens and routes

`CodesRoute` shows one of `CodesScreen.LIST`, `DETAIL(id)`, `CAMERA`, `TEXT`, `CHECK`, kept in `rememberSaveable` (enum plus id). `CHECK` is shown only while `addVm.pending != null`; after a process restore it falls back to `LIST`. System back: `DETAIL`, `CAMERA`, `TEXT` → `LIST`; `CHECK` → `discard` (§7.6, *back*) → `LIST`. Both add screens have a top bar with a back arrow, the M25 message (`code_add_description`) as body text above their content, and their switch button.

### 7.2 Permission and the camera screen (M32, M35, R2.8, T21)

`AndroidManifest.xml` declares `CAMERA` and `android.hardware.camera` with `required="false"`, so phones without a camera can install KeltKey and use the text screen.

```kotlin
enum class CameraPermission { NOT_GRANTED, GRANTED, PERMANENTLY_DENIED }
fun cameraPermission(granted: Boolean, asked: Boolean, showRationale: Boolean) = when {
    granted -> GRANTED
    asked && !showRationale -> PERMANENTLY_DENIED
    else -> NOT_GRANTED
}
fun plusTarget(p: CameraPermission) = if (p == PERMANENTLY_DENIED) CodesScreen.TEXT else CodesScreen.CAMERA
fun useCameraTarget(p: CameraPermission) = CodesScreen.CAMERA
fun launchOnEntry(p: CameraPermission) = p != CameraPermission.GRANTED    // once per visit, also when PERMANENTLY_DENIED
```

The "+" routing follows M35 with this classification; a user misclassified as permanently denied reaches the camera screen, and with it the request, through *Use camera instead*.

`MainActivity` computes the state from `checkSelfPermission`, `totpSettings.cameraAsked` and `shouldShowRequestPermissionRationale`, at each "+" tap, in `onResume` (so a return from the settings shows the preview), and in the result callback of the `RequestPermission` launcher, which also records that this visit saw a denial. The camera screen therefore gets the new state as soon as the result arrives, without relying on an `onResume` after the dialog (or after a silent request in `PERMANENTLY_DENIED`).

**One visit, one automatic request.** `CameraScreen` holds `var requestedThisVisit by rememberSaveable { mutableStateOf(false) }` and launches the automatic request from a `LaunchedEffect(Unit)` only while it is `false`, setting it to `true` first. `CameraScreen` is composed only in the `CAMERA` branch of `CodesRoute`, so leaving the camera screen disposes the flag and the next entry from another screen starts a new visit with `false`. A rotation restores the flag as `true`, so the request is not launched a second time while Android's permission dialog from the first launch is still up; `ActivityResultRegistry` delivers that pending result to the recreated launcher. The manual *Allow camera* button does not read or change the flag.

The camera screen:

- `NOT_GRANTED`: on the first composition of a visit it sets `cameraAsked = true` and launches the request. After a denial in the same visit it shows `camera_permission_needed` and an *Allow camera* button that requests again; if Android no longer shows the request, the state becomes `PERMANENTLY_DENIED`.
- `GRANTED`: the preview and the scanner (§6.5).
- `PERMANENTLY_DENIED`: the camera screen is the authority on this state, because `shouldShowRequestPermissionRationale` is also `false` after a dismissed first dialog (back or a tap outside), an expired one-time grant and auto-revoke, when Android would still show the dialog. So on the first composition of a visit it still launches the request once, silently: if Android shows no dialog, the result arrives denied at once and the screen keeps showing the settings button; if a dialog appears, the user can grant. Until a grant it shows `camera_permission_denied` and an **Open camera settings** `Button` (filled, as *Open passkey settings*) that starts `Intent(ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri())`; an `ActivityNotFoundException` falls back to `Settings.ACTION_SETTINGS`.
- In every state: *Use text instead* (an `OutlinedButton`) opens the text screen.

Binding failure (no back camera, camera in use by another app): `camera_unavailable`, with *Use text instead* still there; logged WARN.

### 7.3 Scan results

| Classification | Result on the camera screen |
|---|---|
| `Totp` | progress indicator, `importForCheck`, then `CHECK` |
| `Hotp` | `hotp_unsupported` and *Scan again* |
| `Migration(part)` | progress, `importExported`, then the report (below) |
| `InvalidTotp` | `qr_invalid_code` and *Scan again* |
| `NotTotp` | `qr_not_totp` and *Scan again* |

The report shows `import_done` (plural, count of saved entries) and, if any, `import_skipped_hotp` and `import_skipped_invalid` (plurals). For a batch with missing parts it adds `import_batch_progress` ("Code %1$d of %2$d scanned …", the number of parts done and the batch size) and scans on with a fresh analyzer after *Scan next code*; the batch state (`batch_id`, size, the set of indices done) lives in `AddCodeViewModel`. A part already done shows `import_batch_duplicate` and imports nothing. A part of another `batch_id` replaces the tracked batch. When all parts are done, the report has *Done*, which returns to `LIST`. Entries already saved stay saved if the user leaves early.

**Lifetime of the tracked batch.** The batch state is kept until *Done*, until a part of another `batch_id` arrives, or until the process ends; it is a plain field of the activity-scoped `AddCodeViewModel`, not saved state. Leaving the camera screen, going to the background (`onBackground()`) and the stale-generation path do not reset it. So a later visit continues the batch with `import_batch_progress`, and a part already done still shows `import_batch_duplicate` and imports nothing. A single `otpauth://` code scanned in between leaves the tracked batch unchanged. A part without a `batch_id` that is a single code is not tracked: it ends any tracked batch and is imported as it is, so a later export without a `batch_id` is never taken for a duplicate.

**Leaving while an import runs (R4.7).** `AddCodeViewModel` runs each import in its own `viewModelScope` job and keeps a `generation: Int`. Back during the progress indicator returns to the previous screen at once; back and `onBackground()` both increment `generation` and do **not** cancel the job, because cancelling would leave the Keystore call half done. When `importForCheck` returns, a result whose generation is stale is passed straight to `discard(pending)` and never becomes `pending`, so no check screen reappears and no alias outlives it. An `importExported` that finishes with a stale generation keeps its saved entries (they are complete entries, M6) and shows no report.

### 7.4 Text screen

Fields, all single-line `OutlinedTextField`s, plus two segmented button rows:

| Field | Required | Rule | Message on failure |
|---|---|---|---|
| Secret key | yes | Base32 (§6.1), 8–64 bytes; monospace, masked with *Show* / *Hide* (below), `KeyboardType.Password`, `autoCorrect = false`, `KeyboardCapitalization.Characters` | `secret_error_empty`, `secret_error_invalid`, `secret_error_length` |
| Issuer | no | cleaned (T25) | — |
| Username | no | cleaned (T25) | — |
| Domain | no | §10.4 | `domain_error_invalid` |
| Algorithm | preset SHA-1 | SHA-1, SHA-256, SHA-512 | — |
| Digits | preset 6 | 6, 7 or 8 | — |
| Period (seconds) | preset 30 | integer 10–300 | `period_error` |

The errors appear under their field when *Continue* is tapped; no import happens while one is shown. *Continue* validates every non-secret field first and decodes the secret last, only when all other fields are valid; a decoded secret that does not reach `importForCheck` is destroyed in `finally`. *Continue* then runs `importForCheck` with origin `TYPED`, clears the secret field, and opens `CHECK`.

The secret field uses `PasswordVisualTransformation()` by default, with a trailing `TextButton` (*Show* / *Hide*, `secret_show` / `secret_hide`) that toggles it to `VisualTransformation.None` and back; a text button needs no new icon, because `material-icons-core` has no visibility icons. The toggle state is not saved across a rotation; the field is masked again. *Use camera instead* always opens the camera screen. The domain of a typed entry is saved with it and fetched after the save (§10.4).

### 7.5 StrongBox rules (M9, M27, T11)

```kotlin
const val STOP_OFFER_AT = 3
fun tryStrongBox(hasStrongBox: Boolean, stopped: Boolean) = hasStrongBox && !stopped
fun afterRetry(failures: Int) = failures + 1
fun offersStop(failures: Int) = failures >= STOP_OFFER_AT
fun afterStrongBoxAccepted() = 0
```

`TotpSettings` writes with `commit()`; a failed write is logged WARN and the in-memory value used for this run. *Try StrongBox again for ‹algorithm›* calls `totpSettings.restart(alg)`: `stopped = false`, `failures = 0`, nothing else.

### 7.6 The check screen (M8, R4, T12)

`CheckFlow` state: `Showing(key: STRONGBOX | TEE, code: ShownCode?, expired: Boolean, codeShownForKey: Boolean)` plus a pending `stopOffer` flag and `autoPromptDone: Boolean`. `autoPromptDone` is set when an automatic prompt starts; because `CheckFlow` lives in the view model, a rotation that cancels the prompt leaves it set, and the recreated screen shows *Show code* instead of prompting again. **Verdict rule:** *Code accepted* and *Code rejected, retry* are enabled only while `codeShownForKey` is true, that is once a code of the current `key` has been shown in this state; an expired code keeps them enabled. *Code rejected, retry* resets `codeShownForKey` when it switches to the TEE. *Code rejected, cancel* and back are always enabled. So an unchecked StrongBox key is never saved and the failure counter never rises without a shown code. Transitions:

| Event | From | Effect |
|---|---|---|
| enter | — | `key = STRONGBOX` if the StrongBox import succeeded, else `TEE`; prompt once automatically |
| prompt succeeded | any | show the code of `key`; clipboard `clearSoon()` (R9.3); remember `lastShownAt` |
| prompt cancelled or failed | any | no code; a *Show code* button |
| code expired | code shown | hide the code; *Show new code* (prompts again) |
| *Code accepted* | `STRONGBOX` | `save(keep = StrongBox)`; `failures(alg) = 0`; `LIST` |
| *Code rejected, retry* | `STRONGBOX` | delete the StrongBox alias; `failures(alg) + 1`; `key = TEE`, no code; if `offersStop`, the stop dialog first; then one automatic prompt |
| *Code accepted* | `TEE` | `save(keep = Tee)` (deletes any remaining alias); `LIST` |
| *Code rejected, cancel* | `TEE` | `discard`; `LIST` |
| back, background (`onStop`, not a configuration change) | any | `discard`; `LIST` |

The stop dialog (`AlertDialog`): title `strongbox_stop_title`, body `strongbox_stop_body`, confirm *Stop using StrongBox for ‹algorithm›* (`totpSettings.stop(alg)`), dismiss *Keep trying*. Either way the TEE code follows. *Code rejected, retry* shows its subtext `code_rejected_retry_subtext` below its label inside the button. The hint is `check_hint` with the issuer, falling back to the name, then *Unnamed code*. The code, its countdown bar and the copy control look as on an open row (§8.3); the check code can be copied.

## 8. The Codes list and showing a code

### 8.1 Items, order, sections (M33, M34, R8, T18)

`CodeItem(entity, hasKey, icon)` with `state = PasskeyState.of(hasKey, deletedAt)` (T18). `CodesViewModel.items` maps `totpRepository.observeAll()` as `CredentialListViewModel.items` does (`containsAlias` per row on IO, icons decoded off the main thread), with `hasKey && id !in lostKeys` (T26).

- **Order:** `sortCodes(items, unnamed, collator)`: `listCollator(locale)` (case- and accent-insensitive) on the shown name (`displayName.ifBlank { unnamed }`), then `createdAt` ascending.
- **Same name (M33):** `sameNameDates(sorted, collator): Set<String>`: over all entries, ghosts included, the ids of every entry whose shown name compares equal to an older one's. Those rows show the name, then the creation date (`DateFormat.MEDIUM`) in italics, as a second `Text` that does not shrink.
- **Search:** `filterCodes(items, query)` on the shown name, the issuer and the domain via `searchKey`; never the username, as for passkeys.
- **Sections:** `codeSections(sorted, query): CodeSections`, a new class in `CodeListSections.kt`: `CodeSections(main: List<CodeItem>, recentlyDeleted: List<CodeItem>, noCodesOutsideTrash: Boolean)` (`recentlyDeleted` in `deleted_at` descending order) with the same derived properties as `ListSections`. It reuses `trashSectionExpanded`, `trashHeaderToggles` and `searchKey`; `ListSections` stays passkey-typed and unchanged.

The closed row (M34, R8.1): `EntryHeader` with the icon, the name (plus italic date) and the origin tag (`origin_qr`, `origin_typed`, `origin_imported` in a small `labelSmall` surface), the username below (`displayUser`-style fallback to `code_unnamed_account`), then, for a ghost, the `auto_delete` marker at full opacity and the header dimmed (G1f-M7), and at the row's end the "…" `IconButton` (`ic_more_horiz`, `code_manage`) on every row. The "…" control is the only difference from a passkey row, ghosts included; M19 requires it. A long press (`combinedClickable`) also opens management (M19). The row sits in the shared `SwipeRow` (T18) with `swipeEndToStart(state)` and `swipeStartToEnd(state)`, the custom accessibility actions `listRowActions(state)` and the *Delete now* hold of G1f-M28. All texts of the Codes list come from `CODE_TEXTS` (T29): the action words (`lookLabel(look, CODE_TEXTS)`: `code_delete`, `code_restore`, `code_delete_now`), a ghost row's TalkBack words `code_ghost_row_a11y`(`countdownText(c, CODE_TEXTS)`), the header `RecentlyDeletedHeader(text = codes_recently_deleted_header(N), …)`, the broken name's TalkBack words `code_name_broken_a11y` and the search field's `codes_search_clear`. The passkey list passes the existing keys through `PASSKEY_TEXTS`, unchanged.

`LazyColumn` keys: `§empty`, `§recently-deleted`, the id for a main row and `§deleted/<id>` for a ghost row.

### 8.2 Opening and closing (M14, M15, M21, M37, R7, R14, T15, T26, T27)

```kotlin
sealed interface OpenRow { val id: String
    class Code(override val id: String, val code: String, val expiresAt: Long, val periodMillis: Long, val ghost: Boolean) : OpenRow
    class Destroyed(override val id: String) : OpenRow }
sealed interface TapResult { data object Close : TapResult; class Prompt(val id: String) : TapResult; class OpenDestroyed(val id: String) : TapResult }
fun onRowTap(open: OpenRow?, tapped: CodeItem): TapResult = when {
    open?.id == tapped.entity.id -> TapResult.Close
    !tapped.hasKey -> TapResult.OpenDestroyed(tapped.entity.id)
    else -> TapResult.Prompt(tapped.entity.id)
}
```

- **Prompt** (MainActivity, under the one-prompt guard T27): close the open row; `initMac` on IO; `BiometricAuth.authenticateMac(activity, CryptoObject(mac), title = code_prompt_title(name), subtitle = username, else code_unnamed_account)`; on success `codesVm.codeShown(item, mac)` computes the code (§8.3), opens the row, `touch(id, now)` (R7.6) and `codeClipboard.clearSoon()` (R9.3). Cancel or failure: the row stays closed; logged by `ProviderErrors.log`. `KEY_MISSING`: `lostKeys += id`, the row opens as `Destroyed`.
- **OpenDestroyed:** no prompt, no touch, no clipboard change, no `FLAG_SECURE` (R14.5).
- **Close** happens on: a tap on the open row outside its copy and "…" controls; a tap anywhere else in the Codes list `Scaffold` that sets no claim (T15); expiry (`LaunchedEffect(open) { delay(expiresAt − now); close }`); `onStop` without a configuration change (M15); `CodeListScreen` leaving the composition for another screen (`DisposableEffect(Unit) { onDispose { onLeave() } }`, with `onLeave = { if (!isChangingConfigurations) codesVm.closeOpen() }` passed down from `MainActivity` through `CodesRoute`), which covers the Info page, the other view, management and the add screens in one rule; the open entry changing its state (trashed, restored) or vanishing.
- The copy control copies and claims the tap, so the row stays open (M14).
- **TalkBack.** Accessibility click actions produce no pointer events, so under TalkBack only another row, a screen change (the (i) button's Info page, the navigation bar, the FAB, a "…" control), expiry and the background close the open row. Activating a control that keeps the Codes list on screen, such as the *Recently deleted* header, a custom action of another row or the (i) menu while an algorithm is stopped, leaves it open until expiry. This is accepted: the row still closes within one period. The search field also closes it, for touch and TalkBack alike, through `ListSearchField(onFocused = codesVm::closeOpen)`, which applies `Modifier.onFocusChanged { if (it.isFocused) onFocused() }` to its text field; the passkey list passes no-op.
- **A rotation (any configuration change) keeps the open row and its countdown.** The activity is recreated, but `CodesViewModel` is activity-scoped and keeps `open`. Neither close rule fires: `onStop` and `onLeave` both check `isChangingConfigurations`, which is `true` from `onStop` through `onDestroy` of the old activity, so also while its composition is disposed. The recreated composition restarts `LaunchedEffect(open)` with the remaining time, so expiry still closes the row, and `CountdownBar` starts at the remaining fraction. `FLAG_SECURE` follows from the same state (T16) and stays set.

### 8.3 The code, the countdown bar and the open row (M16, M21, M37, R8.2, R8.3)

```kotlin
fun timeStep(nowMillis: Long, periodSeconds: Int): Long = Math.floorDiv(nowMillis / 1000, periodSeconds.toLong())
fun counterBytes(step: Long): ByteArray                    // 8 bytes, big-endian
fun truncate(hmac: ByteArray, digits: Int): String         // RFC 4226 §5.3 dynamic truncation, zero-padded
fun expiresAt(step: Long, periodSeconds: Int): Long = (step + 1) * periodSeconds * 1000
fun grouped(code: String): String                          // "123 456", "1234 5678"
fun clearAt(expiresAt: Long, periodSeconds: Int): Long = expiresAt + periodSeconds * 1000L
```

`codeShown` reads the wall clock once after the prompt, computes the step, `mac.doFinal(counterBytes(step))`, the code, and zeroes the HMAC output.

Open row layout: the icon in its column; beside it the name in `labelMedium` at the top-start edge and the code in `headlineMedium` monospace (`grouped`), with `contentDescription = code_a11y(digits separated by spaces)`; at the end the copy `IconButton` (`ic_content_copy`, `copy_code`) and the "…" control; the countdown bar along the bottom edge. `CountdownBar(expiresAt, periodMillis)` is a 3 dp `Box` whose width fraction animates linearly from `(expiresAt − now) / period` to 0 with an `Animatable` and `tween(remaining, easing = LinearEasing)`, anchored at the start edge, in `primary` (open ghost: `onErrorContainer`), with no text and cleared semantics.

| Open row | Background / content colour | Content |
|---|---|---|
| working | card default | code, copy, "…", bar |
| ghost | `errorContainer` / `onErrorContainer` | `code_ghost_warning` above the code, then as working; no animation (M21) |
| broken or broken ghost | `error` / `onError` | `code_key_destroyed` in place of the code; "…"; no copy, no bar (M37) |

### 8.4 The shared header (T19)

```kotlin
class EntryHeaderData(val name: String, val nameSuffix: String?, val tag: String?, val user: String,
                      val icon: ImageBitmap?, val broken: Boolean, val attested: Boolean)
@Composable fun EntryHeader(data: EntryHeaderData, texts: EntryTexts, trailing: HeaderTrailing, iconAction: IconAction, modifier: Modifier = Modifier)
```

`CredentialHeader(item, …)` builds the data from a passkey (`nameSuffix = null`, `tag = null`) and calls `EntryHeader` with `PASSKEY_TEXTS`, so passkey rows render and read exactly as before; the code rows and the code management card pass `CODE_TEXTS`. `texts` supplies the broken name's TalkBack words, the pencil's and the refresh button's descriptions; `user` arrives with its fallback already applied. The attested variants (`name_marker_a11y`, `name_broken_attested_a11y`) stay passkey keys, because a code is never attested. `HeaderIcon` takes `icon` and `broken` instead of the item. `nameSuffix` is drawn italic after the name and is never struck through; `tag` follows it. TalkBack reads the row as one element, with the broken word from `nameA11y`.

## 9. Clipboard (M17, R9, T17)

`CodeClipboard(context, prefs)`:

- `copy(code, expiresAt, periodSeconds)`: `ClipData.newPlainText(app_name, code)` (digits without the space); description extras `PersistableBundle` with `EXTRA_IS_SENSITIVE = true` and `net.keltsch.keltkey.CLIP_MARKER` = a random UUID; `setPrimaryClip`; stores `Pending(marker, clearAt(expiresAt, period))`, replacing any earlier pending. No toast: Android 13+ shows its own copy confirmation.
- `clearSoon()`: sets the pending clear time to now (R9.3); nothing pending → nothing.
- `tryClear(now, focused)`: decides with the pure `ClipRules.decide` and acts.
- `pending: StateFlow<Pending?>`: updated by `copy`, `clearSoon` and `tryClear`, and collected in `MainActivity`'s `setContent` with `collectAsStateWithLifecycle()`.

`MainActivity` holds `private var windowFocused by mutableStateOf(false)`, set in `onWindowFocusChanged` before it calls `tryClear`, so both effect keys below are Compose state.

```kotlin
sealed interface ClipDecision { data object Wait : ClipDecision; data object ClearIfOurs : ClipDecision; data object Forget : ClipDecision }
fun decide(p: Pending?, now: Long, focused: Boolean): ClipDecision = when {
    p == null -> Forget
    !focused || now < p.clearAt -> Wait
    else -> ClearIfOurs
}
```

`ClearIfOurs` reads `getPrimaryClipDescription()?.extras?.getString(CLIP_MARKER)`: equal to the pending marker → `clearPrimaryClip()`; anything else, including `null`, → nothing is cleared. In both cases the pending entry is dropped. `MainActivity` calls `tryClear` in `onWindowFocusChanged(true)` and from a `LaunchedEffect(windowFocused, pending?.clearAt)` that delays until `clearAt` while the window has focus; `clearSoon()` after a prompt is carried out when the prompt has closed and focus has returned. The pending entry survives process death through SharedPreferences `clipboard` (`marker`, `clear_at`), so a later start with focus still clears. Neither the code nor the marker is logged.

## 10. Trash, broken entries, management and icons

### 10.1 Trash (M20, M21, M22, M28, R10, T28)

`CodesViewModel` mirrors `CredentialListViewModel`: `moveToTrash`, `restore`, `removeLeftover` (re-checks `containsAlias`, refuses if the key exists), `deleteForGood(entity, confirmed: UserConfirmed)` (refuses a token for another id), `deleteNowStarted`, `deleteNowEnded`, `forgetGoneDeleteNows`, `awaitDeleteNowEnded`, with the same log lines prefixed `Trash: code`. `MainActivity.performCode(vm, item, action)` dispatches as `perform` does; `confirmThenDeleteCode` uses `BiometricAuth.confirm` with `prompt_delete_code_title(name)` and the subtitle `prompt_delete_code_subtitle(issuer or name)` (M22). `TrashPurge.run()` calls `repository.purgeExpired(now)` and `totpRepository.purgeExpired(now)`, each in its own `try` with the existing WARN line (`Trash: code purge failed; the next run retries` for codes).

### 10.2 Broken entries (M37, R14)

The state comes from `PasskeyState.of(hasKey, deletedAt)`, so swipes, buttons and prompts follow G1f unchanged: broken → swipe end-to-start deletes for good without a prompt; broken ghost → no restore, *Delete now* without a prompt. The header shows the struck-through name and the prohibition sign through `EntryHeader`; management shows the *Broken* pill (`PillExplanation.CODE_BROKEN`: title `code_broken_pill`, body `explain_code_broken`) instead of the level pill and no refresh.

### 10.3 Management screen (M19, M29, R12)

`CodeDetailScreen(item, now, onBack, onAction, onRename, onSetDomain, refreshing, onRefreshIcon)` follows `CredentialDetailScreen`: top bar with the name and `cardButtons(state)` via `TopBarIcon`; a card with `EntryHeader` (pencil `HeaderTrailing.Edit` unless a ghost; refresh `IconAction.Refresh` only with a key **and** a domain); pills; the property table:

| Label | Value |
|---|---|
| `label_origin` | `origin_qr` / `origin_typed` / `origin_imported` |
| `label_algorithm` | the algorithm label (`alg.labelRes`) → "SHA-1" |
| `label_digits` | `code_digit_count`(digits) → "6" |
| `label_period` | `code_period`(seconds) → "30 s" |
| `code_label_created` | date |
| `code_label_last_used` | date or `code_never` |
| `label_domain` | the domain or `domain_none`; an *Edit domain* `IconButton` at the row's end unless a ghost |
| `code_label_scheduled_deletion` | `countdownText(c, CODE_TEXTS)` or `code_scheduled_deletion_none` |

The username is the header's second line, as on the passkey card. Pills: with a key `PillExplanation.ofCode(level)` (`CODE_STRONGBOX`, `CODE_TEE`, `CODE_SECURE_HARDWARE`), without `CODE_BROKEN`; then always the algorithm pill `PillExplanation.ofAlgorithm(alg)` (`CODE_SHA1`, `CODE_SHA256`, `CODE_SHA512`: title `algorithm_sha1` etc., the same `labelRes`, body `explain_code_sha1` etc.), in the place of a passkey's attestation pill; a ghost adds the *Deleted* pill `PillExplanation.ofCodeTrash(hasKey)`: `CODE_DELETED` (title `code_deleted_pill`, body `explain_code_deleted`, `takesCountdown`) with a key, `CODE_DELETED_BROKEN` (`code_deleted_pill`, `explain_code_deleted_broken`, `takesCountdown`) without. `CODE_STRONGBOX` and `CODE_TEE` take the non-translatable `security_level_strongbox` and `security_level_tee` as titles, `CODE_SECURE_HARDWARE` takes `code_security_level_unknown_secure`. The countdown in a body is `countdownText(c, CODE_TEXTS)`, each pill's TalkBack text is `code_pill_a11y`(title), and the top-bar actions are `TopBarIcon(look, CODE_TEXTS)`. The header's pencil says `code_edit_name` and the refresh `code_refresh_icon` / `code_refresh_icon_busy`. Rename: `DisplayNameDialog(current, CODE_TEXTS, …)` (title `code_edit_name_title`, field `code_edit_name_label`, `code_name_default`, `code_name_error_too_long`, `code_name_error_forbidden`; *Save* and *Cancel* stay shared), then `codesVm.setDisplayName(entity, input)`, which refuses a ghost and resolves `DisplayNameRules.check(input)`: `UseDefault` → `defaultCodeName(issuer, userName)`, `Valid` → the name, otherwise refused (logged WARN, never the input). Domain: `DomainDialog` (field `edit_domain_label`, *Save*, *Cancel*, inline `domain_error_invalid`); an empty field removes the domain.

### 10.4 Domain and icons (M30, R11, T20)

`EntryText.domain(input): DomainCheck` → `None` (blank), `Valid(host)`, `Invalid`. Rule: trim, drop one trailing `.`, `IDN.toASCII(input, 0)` (an `IllegalArgumentException` → `Invalid`), lowercase with `Locale.ROOT`, at most 253 characters, labels of `[a-z0-9-]` 1–63 characters not starting or ending with `-`, at least two labels, and `UrlPolicy.allowed(UrlPolicy.root(host))` (which rejects IP literals). A scheme, path, port or user part is `Invalid`. `codesVm.setDomain` re-checks below the UI and refuses a ghost.

`FaviconService`'s private `attempt(host: String, label: String, store: suspend (ByteArray) -> Int)` takes the write. It gains public `fetchOnce(host, label, store)` (background, as `fetchAfterRegistration`) and `refresh(host, label, store)` (suspending, `NonCancellable`); `fetchAfterRegistration(credentialId, rpId)` and `refresh(credentialId, rpId)` stay as wrappers passing `{ repository.setIcon(credentialId, it) }`, so `Authenticator.kt` (its one `fetchAfterRegistration` call) and `CredentialListViewModel.kt` stay unchanged. The TOTP paths pass `{ totpRepository.setIcon(id, it) }` and the label `Favicon code`. A fetch runs after a typed entry with a domain is saved, and after every domain change that leaves a domain. The manual refresh and its 450 ms minimum spin follow `CredentialListViewModel.refreshIcon`, with `CodesViewModel.refreshing`.

## 11. Navigation, Info page and texts

### 11.1 Rules and `MainActivity` (M12, M13, M36, R6, T13, T14)

```kotlin
enum class AppScreen { NO_CREDENTIAL_MANAGER, WELCOME, INFO, MAIN }
enum class MainView { CODES, PASSKEYS }
fun startScreen(accepted, provider) = … else -> AppScreen.MAIN      // otherwise unchanged
fun backTarget(shown) = … AppScreen.INFO -> AppScreen.MAIN; AppScreen.MAIN -> null
```

`MainActivity.setContent` collects `codeClipboard.pending` and hosts the clear `LaunchedEffect(windowFocused, pending?.clearAt)` of §9, independent of the shown screen. It holds, above the `when`: `requested`, `view` (`rememberSaveable { MainView.CODES }`), `codesQuery`, `passkeysQuery`, `codesTrashExpanded`, `passkeysTrashExpanded` (all `rememberSaveable`, so they survive rotation and the Info round trip and are empty after a fresh start). `MAIN` shows `CodesRoute` or `CredentialsRoute` by `view`. The `navigationBar` slot is a Material 3 `NavigationBar` with *Codes* (`ic_pin`) and *Passkeys* (`ic_passkey`), in that order; selecting one sets `view`. Neither view is reached by a horizontal swipe: there is no pager. Info: `onBack` and system back → `MAIN` (the stored `view` is the one it was opened from, or `CODES`); *Show codes* → `view = CODES`, `MAIN`; *Show passkeys* → `view = PASSKEYS`, `MAIN`. `CredentialsRoute`'s back handler for its detail screen and `CodesRoute`'s for its screens are unchanged by this.

`onCreate` starts `totpKeyCleanup.start()`. `onStop` with `!isChangingConfigurations`: `codesVm.closeOpen()` and `addVm.onBackground()`. `CodesViewModel` and `AddCodeViewModel` are activity properties created with `by viewModels { viewModelFactory { initializer { … } } }`, so `onStop`, the prompts and the `FLAG_SECURE` expression reach them directly; the composition reads the same instances. `CredentialListViewModel` stays as it is.

### 11.2 Info page (M24, M27, M36, R5.4, R13.1)

`InfoScreen` gains `onShowCodes`; the last `OutlinedButton` becomes two full-width `OutlinedButton`s, *Show codes* then *Show passkeys*. The backup note is the shared `WarningParagraphs`, whose texts change (§12), so the Welcome page and the Info page stay identical.

### 11.3 The (i) menu and icons (T23, T24)

`InfoAction(stopped: List<TotpAlgorithm>, onOpenInfo, onTryStrongBox)` in `ListParts.kt`: empty → the `Info` `IconButton` as today; otherwise the same button opens a `DropdownMenu` with *Info* (`info_title`) and one `try_strongbox_again`(`stringResource(alg.labelRes)`) item per stopped algorithm. Both list top bars use it. The four icon XMLs are copied as G1f §8.4 describes, from `https://fonts.gstatic.com/s/i/short-term/release/materialsymbolsoutlined/<name>/default/24px.xml`, with the same licence comment. `ic_content_copy` and `ic_more_horiz` are not mirrored; `ic_pin` and `ic_passkey` neither.

### 11.4 Welcome statement (M26, R13.2, R13.3)

`welcome_confirm` changes (§12), so every user accepts again through the existing gate. `ConditionReferenceHashPinTest`'s two constants are updated to the values its failure message prints. `TotpImporter` refuses before acceptance (§5.3); the add screens are reachable only from `MAIN`, which `shownScreen` shows only after acceptance.

## 12. Strings

Every key below is added to `values/strings.xml` in a new section `<!-- TOTP codes (totp-codes §12) -->` (changed keys stay where they are), to `i18n/TRANSLATION_KEYS.md` with a context, and translated in every catalog folder of `i18n/LANGUAGES.md` in the same change. The catalog's *never translated* list gains TOTP, HOTP, QR, SHA-1, SHA-256 and SHA-512; *Terms* gains "TOTP code" (a time-based one-time password; use the localized Google Authenticator / Android term, often "code" or "verification code") and "2FA". `algorithm_sha1`, `algorithm_sha256` and `algorithm_sha512` ("SHA-1", "SHA-256", "SHA-512") are `translatable="false"`, the only source of the algorithm labels (§5.1); so is `code_digit_count` ("%1$d", the `label_digits` value, a lone placeholder). They are added to the *Non-translatable keys* table of `TRANSLATION_KEYS.md` (reason: hash algorithm name, a technical identifier, as `security_level_strongbox`) and appear in no catalog folder, which `TranslationCatalogTest.catalogListsExactlyTheNonTranslatableKeys` checks. The catalog header becomes "Currently 231 translatable keys (222 `<string>`, 9 `<plurals>`) and 10 non-translatable keys": 111 + 89 added + 31 code twins translatable, of which 3 + 3 + 3 plurals, and 6 + 4 non-translatable.

**Changed:**

| key | New English text |
|---|---|
| `search_hint` | Search passkeys |
| `welcome_lose_access` | %1$s behaves like a physical security key: if it is reset or the phone is lost, you lose access to every passkey and TOTP code in it. |
| `welcome_reset` | However, %1$s is easier to reset by accident than a physical key. Uninstalling %1$s, "Clear storage", a factory reset, a reset by your device administrator, or removing the screen lock permanently destroys all %1$s passkeys and TOTP codes. |
| `welcome_no_backup` | There is no backup. Make sure you can sign in to every account you use with %1$s even without this phone, for example with a passkey or TOTP code on another device or with recovery codes kept in a safe place. %1$s adds convenience on this phone, but it must never be your only way to sign in. |
| `welcome_confirm` | I do not rely on %1$s alone: I make sure I can sign in to every account I use with %1$s passkeys or TOTP codes even without this phone, for example with a passkey or TOTP code on another device or with recovery codes kept in a safe place. |

**Added:**

| key | English text |
|---|---|
| `nav_codes` | Codes |
| `nav_passkeys` | Passkeys |
| `show_codes` | Show codes |
| `codes_search_hint` | Search codes |
| `codes_search_no_match` | No codes match "%1$s" |
| `codes_empty` | No codes yet. Tap + to add one. |
| `code_unnamed` | Unnamed code |
| `add_code` | Add code |
| `code_add_description` | KeltKey cannot export this code. Also scan the QR code with another device running KeltKey, or make sure the site gives you recovery codes. |
| `camera_title` | Scan QR code |
| `text_title` | Enter code details |
| `use_text_instead` | Use text instead |
| `use_camera_instead` | Use camera instead |
| `camera_permission_needed` | KeltKey needs the camera to scan the QR code. |
| `camera_allow` | Allow camera |
| `camera_permission_denied` | Camera access is turned off for KeltKey. |
| `open_camera_settings` | Open camera settings |
| `camera_unavailable` | The camera cannot be used right now. |
| `scan_again` | Scan again |
| `scan_next` | Scan next code |
| `done` | Done |
| `hotp_unsupported` | Counter-based codes (HOTP) are not supported. KeltKey only adds time-based codes (TOTP). |
| `qr_not_totp` | This QR code does not contain a TOTP code. |
| `qr_invalid_code` | This QR code contains a TOTP code that KeltKey cannot use. |
| `import_done` (plurals) | one: %d code imported. <br>other: %d codes imported. |
| `import_skipped_hotp` (plurals) | one: %d counter-based code (HOTP) skipped: not supported. <br>other: %d counter-based codes (HOTP) skipped: not supported. |
| `import_skipped_invalid` (plurals) | one: %d code skipped: KeltKey cannot use it. <br>other: %d codes skipped: KeltKey cannot use them. |
| `import_batch_progress` | Code %1$d of %2$d scanned. Scan the next QR code of the export. |
| `import_batch_duplicate` | This QR code was already scanned. |
| `code_error_software` | This phone could not store the key in secure hardware, so KeltKey refused the code. |
| `code_error_import` | KeltKey could not store the key in secure hardware. Please try again. |
| `code_error_save` | KeltKey could not save the code. Please try again. |
| `secret_label` | Secret key |
| `issuer_label` | Issuer |
| `username_label` | Username |
| `domain_optional_label` | Domain (optional) |
| `algorithm_label` | Algorithm |
| `digits_label` | Digits |
| `period_label` | Period (seconds) |
| `continue_add` | Continue |
| `secret_error_empty` | Enter the secret key. |
| `secret_error_invalid` | Use only the letters A–Z and the digits 2–7. |
| `secret_error_length` | The secret key must be 13 to 103 characters long. |
| `secret_show` | Show |
| `secret_hide` | Hide |
| `period_error` | Enter a number from 10 to 300. |
| `domain_error_invalid` | Enter a domain such as example.com. |
| `check_title` | Check the code |
| `check_hint` | Enter this code at %1$s to finish setup. |
| `show_code` | Show code |
| `show_new_code` | Show new code |
| `code_accepted` | Code accepted |
| `code_rejected_retry` | Code rejected, retry |
| `code_rejected_retry_subtext` | KeltKey will store the key differently |
| `code_rejected_cancel` | Code rejected, cancel |
| `strongbox_stop_title` | StrongBox keeps failing |
| `strongbox_stop_body` | Codes from StrongBox keys for %1$s were rejected at least three times in a row. KeltKey can store new %1$s codes in the TEE only. |
| `strongbox_stop` | Stop using StrongBox for %1$s |
| `strongbox_keep` | Keep trying |
| `try_strongbox_again` | Try StrongBox again for %1$s |
| `code_prompt_title` | Show code for %1$s |
| `prompt_delete_code_title` | Delete code for %1$s for good |
| `prompt_delete_code_subtitle` | Turn off 2FA at %1$s first, or you may lose access. |
| `code_ghost_warning` | Deleted. Turn off 2FA at %1$s now, or you may lose access. |
| `code_key_destroyed` | Key destroyed |
| `code_a11y` | Code %1$s |
| `copy_code` | Copy code |
| `code_manage` | Manage code |
| `code_show_a11y` | show code |
| `origin_qr` | QR |
| `origin_typed` | Typed |
| `origin_imported` | Imported |
| `label_origin` | Origin: |
| `label_algorithm` | Algorithm: |
| `label_digits` | Digits: |
| `label_period` | Period: |
| `label_domain` | Domain: |
| `domain_none` | none |
| `edit_domain` | Edit domain |
| `edit_domain_title` | Site domain |
| `edit_domain_label` | Domain |
| `code_period` | %1$d s |
| `explain_code_strongbox` | This code's key is kept in this phone's separate security chip (StrongBox) and cannot be copied out, not even by KeltKey. |
| `explain_code_tee` | This code's key is kept in this phone's trusted execution environment (TEE) and cannot be copied out, not even by KeltKey. |
| `explain_code_unknown_secure` | This code's key is kept in this phone's secure hardware and cannot be copied out, not even by KeltKey. KeltKey could not tell which kind of secure hardware it is. |
| `explain_code_broken` | This code is still listed in KeltKey, but its key in the phone's secure hardware is gone, so it can no longer show codes. |
| `explain_code_sha1` | This code is computed with SHA-1, the algorithm most sites use. The known weaknesses of SHA-1 do not affect its use here. |
| `explain_code_sha256` | This code is computed with SHA-256, a newer algorithm that the site chose for it. |
| `explain_code_sha512` | This code is computed with SHA-512, a newer algorithm that the site chose for it. |

**Added, code twins (T29).** Each twin has the English text of the passkey key it replaces on the TOTP side, its own row in a new catalog subsection *TOTP codes* with a context that names TOTP codes and says where it appears, and a translation in every catalog folder with the grammar of that folder's word for a TOTP code (for example French "code" and Spanish "código", masculine, where `explain_deleted` agrees with "clé d’accès" and "llave de acceso"; German without "Passkey"). The passkey keys keep their texts and translations.

| key | English text | replaces on the TOTP side |
|---|---|---|
| `code_deleted_pill` | Deleted | `deleted_pill` |
| `code_broken_pill` | Broken | `broken_pill` |
| `explain_code_deleted` | Will be deleted for good %1$s. Restore it to keep it. | `explain_deleted` |
| `explain_code_deleted_broken` | Will be removed %1$s. | `explain_deleted_broken` |
| `code_ghost_row_a11y` | deleted, will be removed %1$s | `ghost_row_a11y` |
| `codes_recently_deleted_header` | Recently deleted (%1$d) | `recently_deleted_header` |
| `code_label_created` | Created: | `label_created` |
| `code_label_last_used` | Last used: | `label_last_used` |
| `code_label_scheduled_deletion` | Scheduled deletion: | `label_scheduled_deletion` |
| `code_scheduled_deletion_none` | none | `scheduled_deletion_none` |
| `code_never` | never | `never` |
| `code_unnamed_account` | Unnamed account | `unnamed_account` |
| `code_restore` | Restore | `restore` |
| `code_delete` | Delete | `delete` |
| `code_delete_now` | Delete now | `delete_now` |
| `code_countdown_under_an_hour` | in less than an hour | `countdown_under_an_hour` |
| `code_countdown_days` (plurals) | one: in %d day <br>other: in %d days | `countdown_days` |
| `code_countdown_hours` (plurals) | one: in %d hour <br>other: in %d hours | `countdown_hours` |
| `code_edit_name` | Edit name | `edit_name` |
| `code_edit_name_title` | Edit name | `edit_name_title` |
| `code_edit_name_label` | Name | `edit_name_label` |
| `code_name_default` | Default | `name_default` |
| `code_name_error_too_long` (plurals) | one: Too long: %1$d character, at most %2$d. <br>other: Too long: %1$d characters, at most %2$d. | `name_error_too_long` |
| `code_name_error_forbidden` | Contains a control or invisible formatting character. | `name_error_forbidden` |
| `code_name_broken_a11y` | %1$s, broken | `name_broken_a11y` |
| `code_pill_a11y` | %1$s. Tap to learn what this means. | `pill_a11y` |
| `code_refresh_icon` | Refresh site icon | `refresh_icon` |
| `code_refresh_icon_busy` | Refreshing site icon | `refresh_icon_busy` |
| `codes_search_clear` | Clear filter | `search_clear` |
| `code_security_level_unknown_secure` | Secure hardware | `security_level_unknown_secure` |
| `code_error_internal` | Something went wrong in KeltKey. Please try again. | `error_internal` |

Each twin's English text equals its passkey key's in `values/strings.xml`. `EntryTexts` holds one field per row of this table that a shared part uses (`deletedPill`, `brokenPill`, `ghostRowA11y`, `recentlyDeletedHeader`, `labelCreated`, `labelLastUsed`, `labelScheduledDeletion`, `scheduledDeletionNone`, `never`, `unnamedAccount`, `restore`, `delete`, `deleteNow`, `countdownUnderAnHour`, `countdownDays`, `countdownHours`, `editName`, `editNameTitle`, `editNameLabel`, `nameDefault`, `nameErrorTooLong`, `nameErrorForbidden`, `nameBrokenA11y`, `pillA11y`, `refreshIcon`, `refreshIconBusy`, `searchClear`); `PASSKEY_TEXTS` names the passkey keys, `CODE_TEXTS` the twins.

**Shared keys without a twin.** Only keys that name or describe no entry are used on both sides: `back`, `cancel`, `save`, `info_title`, `explain_dismiss`, `explain_a11y` (the format "%1$s. %2$s"), `section_collapsed`, `section_expanded`, `section_show` and `section_hide` (which already serve the Info page's sections and describe the section, not its entries), and the non-translatable `app_name`, `security_level_strongbox` and `security_level_tee`. Their contexts in `TRANSLATION_KEYS.md` are extended to name the TOTP screens where they appear (the Codes list, the add, check and management screens), and every catalog folder is checked so that these texts read correctly there.

`code_show_a11y` is the row's click label ("Double-tap to show code"). Its catalog context states that it is a TalkBack click-action label like `section_show`, so each language uses its click-action form from the registry row in `keltkey-i18n.md` (*Button Verb Forms*). `code_a11y` gets the digits separated by spaces. `check_hint`, `code_ghost_warning` and `prompt_delete_code_subtitle` get the issuer, else the name, else `code_unnamed`.

## 13. Error handling, per operation

| Operation | Failure | Recoverable? | Caller receives | Logged |
|---|---|---|---|---|
| Scan | no QR in a frame | yes | next frame | — |
| Scan | HOTP, invalid, not TOTP | yes | message and *Scan again* | INFO class name only |
| Camera bind | no camera, in use, `IllegalArgumentException` | yes (text screen) | `camera_unavailable` | WARN |
| Permission request | denied | yes | *Allow camera*, or the settings button when permanent | — |
| Open camera settings | `ActivityNotFoundException` | yes | general Settings | WARN |
| Typed input | validation | yes | inline errors, no import | — |
| `importForCheck` | gate not accepted | no | `code_error_internal` message; back to `LIST` | ERROR |
| `importForCheck` | StrongBox import fails | yes | TEE-only check screen (R4.3) | WARN with exception class and the `android.security.KeyStoreException` code from the cause chain |
| `importForCheck` | TEE import fails / software key | no, for this entry | `code_error_import` / `code_error_software` on the add screen; both aliases deleted | ERROR / ERROR |
| `importExported` | one entry fails | yes, others go on | counted as skipped invalid | WARN |
| `importForCheck` / `importExported` | user left (back, background) before it finished | yes | stale result: `discard(pending)` for a check import, saved entries kept and no report for an export (§7.3) | INFO |
| Cleanup wait | cleanup threw | yes | adding goes on | WARN in the cleanup |
| Check prompt / row prompt | cancel, lockout, timeout, no screen lock | yes | no code, *Show code* (check) or closed row | `ProviderErrors.log` levels |
| `initMac` | key missing | no | row opens broken (T26); on the check screen: `code_error_import`, discard, `LIST` | WARN |
| `initMac`, `doFinal` | other exception | yes | no code | ERROR |
| `save` | DB exception | yes | `code_error_save`; the check screen stays with its aliases | WARN |
| `save` | other alias delete fails | yes (harmless) | saved; alias removed at next start | WARN |
| `discard` | alias delete fails | yes | nothing; removed at next start | WARN |
| `touch` | DB exception | yes | code still shown | WARN |
| Copy | `setPrimaryClip` throws | yes | nothing copied, no pending | WARN |
| `tryClear` | description `null`, marker differs | n/a | nothing cleared; pending dropped | — |
| Settings write | `commit()` false | yes | in-memory value for this run | WARN |
| Trash, restore, delete, purge, rename, domain, icon | as G1f §9 and G1e §9 | — | — | same lines, prefixed `code` |

## 14. Validation and invariants

**External inputs.** Scanned texts (§6.2, §6.3), typed fields (§7.4), the domain (§10.4) and the rename input (`DisplayNameRules`, unchanged) are validated as specified there, in the pure parsers, and re-checked in the view model for rename and domain. `id` values come only from the database.

| Invariant | Owner | Why there |
|---|---|---|
| The secret exists only as bytes until both imports, then is zeroed | `TotpSecret.use` inside `TotpImporter` (T4) | the one place that holds it |
| No TOTP key before the Welcome acceptance | `TotpImporter` (and `shownScreen` for the UI) | the only creator of keys |
| No software key is saved | `TotpKeyStore.import` | it reads `KeyInfo` right after the import |
| StrongBox is tried unless stopped; the counter rules | `StrongBoxRules` + `TotpImporter` / `CheckFlow` | pure and tested |
| Nothing is saved before *Code accepted* | `CheckFlow` + `TotpImporter.save` | the only save path for scanned and typed entries |
| No temporary alias outlives a check screen or a process | `discard` (cancel, reject, back, background) + `TotpKeyCleanup` | every exit, plus the next start |
| Key first, then row | `TotpRepository.delete` | single deletion routine |
| No working key deleted for good without a confirmation | `CodesViewModel` API (`removeLeftover`, `deleteForGood` with `UserConfirmed`) | as G1f-T12 |
| A code is computed only after a successful prompt | `Mac` as `CryptoObject` of a per-use key | enforced by the hardware |
| At most one open row | `CodesViewModel.open` (a single value) | one source |
| `FLAG_SECURE` exactly while a code is shown | the derived boolean (T16) | one expression |
| Only KeltKey's own clip is cleared | `CodeClipboard.tryClear` marker check | the only `clearPrimaryClip` call |
| Camera permission asked only on the camera screen | `CameraScreen` | the only launcher |
| Which actions a state offers | `PasskeyActions.kt` (T18) | one tested table for both lists |

## 15. Testability

JVM unit tests (JUnit 4, no Android runtime):

- `totp/Base32Test`: RFC 4648 vectors ("" … "foobar"), lower case, spaces and hyphens, padding, `BadCharacter`, `BadLength` for 1, 3 and 6 modulo 8.
- `totp/TotpCodeTest`: the RFC 6238 Appendix B vectors for SHA-1, SHA-256 and SHA-512 at T = 59, 1111111109, 1111111111, 1234567890, 2000000000, 20000000000 (8 digits), computed with `javax.crypto.Mac` in the test and passed to `truncate`; `timeStep` at period boundaries; `expiresAt`, `clearAt`, `grouped`.
- `totp/OtpAuthUriTest`: every row of §6.2's table, issuer parameter over prefix, percent and `+` handling, HOTP before secret decoding, limits at 7/8/64/65 bytes, digits 5/6/7/8/9, periods 9/10/300/301; a `TotpSecret` passed to a `use { }` block that throws is `isDestroyed` afterwards.
- `totp/MigrationPayloadTest`: a hand-built payload with two accounts, HOTP, MD5, unspecified values, unknown fields, truncation, batch fields, the `issuer:` prefix, base64 with spaces and missing padding; the copied secret of an account rejected for its length is zeroed.
- `totp/ScannedTextTest`, `totp/EntryTextTest` (cleaning: "Example Corp" keeps its space, ZWJ and ZWNJ kept, U+2028 removed, whitespace runs collapsed, a cut at 64 that would split a surrogate pair backs off one unit; default name; domain rules incl. IDN, IP literals, ports and paths).
- `totp/StrongBoxRulesTest`, `totp/ClipRulesTest` (every branch; a pending clear is kept however late focus returns).
- `ui/codes/CheckFlowTest`: every transition of §7.6 including the stop offer at 3 and beyond, and expiry; *Code accepted* and *Code rejected, retry* disabled before a code of the current key was shown, after a cancelled prompt and right after the switch to the TEE, enabled with an expired code; `autoPromptDone` keeps a second automatic prompt from starting.
- `ui/codes/AddCodeViewModel` generation rule, as a pure function `isStale(started, current)` in `CheckFlow.kt`: a result of an older generation is discarded.
- `ui/codes/OpenRowRulesTest`: tap on open row, on another row, on a broken row, on a broken ghost; closing on state change.
- `ui/codes/CameraRulesTest`: the R2.8 table; asked with no rationale is `PERMANENTLY_DENIED`, `plusTarget` gives `TEXT`, and `launchOnEntry` still launches the request on the camera screen.
- `ui/codes/CodeListOrderTest`, `CodeListSectionsTest`: collator order, ties by creation, same-name dates over ghosts, filter fields, sections and keys.
- `PillExplanationTest`: the code entries, `ofCode` and `ofCodeTrash`; `CODE_DELETED`, `CODE_DELETED_BROKEN`, `CODE_BROKEN` and `CODE_SECURE_HARDWARE` use the code twins, never `deleted_pill`, `explain_deleted`, `explain_deleted_broken`, `broken_pill` or `security_level_unknown_secure`.
- `ui/credentials/EntryTextsTest`: no field of `CODE_TEXTS` equals the same field of `PASSKEY_TEXTS`, and `PASSKEY_TEXTS` names exactly the keys the passkey screens used before.
- `totp/TotpAlgorithmTest`: each `labelRes` is the matching `algorithm_sha*` resource.
- `InfoRulesTest`: `LIST` → `MAIN`, `backTarget(INFO) == MAIN`.
- `ConditionReferenceHashPinTest`: new constants. `TranslationCatalogTest`: unchanged, it checks the catalog and folders.

Not JVM-testable here, covered by the device test: Keystore import levels on StrongBox and TEE, the prompt with `Mac`, CameraX and real QR codes, the permission flows, clipboard clearing with focus changes, `FLAG_SECURE`, the navigation bar and every visual, the Room schema and the upgrade crash.

## 16. Documentation

- **README, existing statements that become false:** the tagline gains TOTP codes ("A FIDO2 security key and TOTP authenticator for Android — passkeys and TOTP keys that are kept in your phone's secure hardware and never leave it."), and *Why* gains a sentence that KeltKey also shows TOTP codes for sites that offer no passkey; *Backups* names TOTP codes ("with a passkey or TOTP code on another device") and says KeltKey asks for this "before it adds any passkey or TOTP code"; *Turning KeltKey on*, step 1: the quoted statement becomes the new en_US `welcome_confirm` text (with KeltKey for `%1$s`), and "Until you do, KeltKey is not offered for new passkeys" becomes "Until you do, KeltKey is not offered for new passkeys and adds no TOTP codes"; *Status* names goal 7 as implemented with its device test outstanding; the Info-page bullet says "the (i) button of either list", "instead of the Codes view" and, for the unknown status, "starts on the Codes view"; the passkey-list bullet says the list is the *Passkeys* view of the bottom navigation bar, with the *Search passkeys* field; *Requirements* says that on an emulator with only software keys KeltKey refuses to create passkeys and to add TOTP codes.
- **README, additions:** a "TOTP codes" paragraph in the feature description (adding by camera or text, the check screen, StrongBox and TEE, one prompt per code, copy and clearing with its limits, trash, broken entries, domain and icons, no backup and no export); *How you can lose your passkeys* becomes *How you can lose your passkeys and TOTP codes*, its list unchanged and its last paragraph naming TOTP codes and the site's recovery codes; *Security model and limitations* gains bullets for the secret handling and its traces (§0.2), the camera permission, the clipboard limits and the favicon fetch for a code's domain; *Dev and release builds* gains the upgrade note "Upgrading from a build older than goal 7 (TOTP codes): uninstall KeltKey first. Goals 3a, 1d, 1f and 7 changed the database schema without a version bump, so installing over an older build crashes at start. Uninstalling deletes every passkey, so delete them at the sites too."; *Maintainer-verified checks* gains checks 128 onward for this goal, all ⬜, mirroring `device-test.md`; *Maintainer-verified checks* 1, 69, 70, 73, 80 and 82 each get a short italic note in the existing style of check 1, for example *(Since goal 7 (TOTP codes), the start screen and the Info page's back go to the Codes view, and the Info page ends with Show codes and Show passkeys.)*, worded per check for what it describes (check 1: the gear opens the Codes view instead of the passkey list; 69, 80: back from the Info page and the next start go to the Codes view; 70: *Show codes* and *Show passkeys*; 73: *Show passkeys* opens the Passkeys view and the gear the Codes view; 82: a fresh start opens the Codes view); their status marks and procedures stay unchanged, and the earlier specs' `device-test.md` files are not touched; *License* names the four new icons and ZXing and CameraX (Apache License 2.0).
- **ROADMAP goal 7:** "…; open points remain." becomes "Implemented in code; the device test is outstanding, so the goal is not claimed as verified (see the [device-test checklist](.kiro/specs/totp-codes/device-test.md))."

## 17. Inputs for `device-test.md`

Prerequisite: uninstall older builds (M38). Checks to cover: StrongBox and TEE imports for SHA-1, SHA-256 and SHA-512 (the level pill on the management screen); the check screen paths of M8, including retry, the stop offer at three, *Try StrongBox again* and expiry; a Google Authenticator export of one and of several QR codes, including a rescanned code and an HOTP entry; each permission state of R2.8, including the return from the settings and a rotation while Android's permission dialog is open (the dialog stays, no second dialog appears, and the answer applies); the open-row rules, expiry and backgrounding, and a rotation with an open row (the row and its countdown stay, and it still closes at expiry); a multi-part export left after its first part and resumed later (the progress continues, a rescanned part shows the duplicate message); `FLAG_SECURE` (screenshot blocked only while a code shows; recents thumbnail blank); the clipboard: clearing one period after expiry with KeltKey in front, a copy and then a return to KeltKey after the clear time clears it (which also shows that the marker extra survives `getPrimaryClipDescription`), nothing cleared after copying something else, clearing on a new code; trash, ghost code, *Delete now* prompt; broken entries after removing the screen lock; rename, domain and icon refresh; navigation bar, search texts kept across views and Info; Info exits; the new Welcome acceptance; TalkBack on an open row (another row, the navigation bar, the FAB, the (i) button's Info page, focusing the search field and expiry close it; the *Recently deleted* header leaves it open until expiry); RTL with ar-XB; one translation spot check per folder of a new string, and in French, Spanish and German the management screen of a trashed code (the *Deleted* pill's explanation reads for a code, not a passkey).

## 18. Verified by evidence, and still to confirm

Settled here from sources:

1. `AndroidKeyStoreSpi.setSecretKeyEntry` (AOSP main) imports any `SecretKey` that is not a Keystore key by calling `getFormat()` (must be `"RAW"`) and `getEncoded()` once, and imports an HMAC key with the digest implied by its algorithm name; `KeyProtection.isStrongBoxBacked()` selects `SecurityLevel.STRONGBOX` (T4, T5).
2. `ClipboardService` (AOSP main): `getPrimaryClip`, `getPrimaryClipDescription` and `hasPrimaryClip` require window focus (`isUidFocused`) for `OP_READ_CLIPBOARD`, while `clearPrimaryClip` uses `OP_WRITE_CLIPBOARD`, allowed without focus; only `getPrimaryClip` shows the access notification; the auto-clear default is `DEFAULT_CLIPBOARD_TIMEOUT_MILLIS = 3600000`, and the auto-clear is rescheduled whenever the clip is read (a paste included), so it runs one hour after the copy or the last paste; clip-changed listeners are notified only if they may read (T17, M17).
3. CameraX 1.6.2 is the latest stable release of `camera-core`, `camera-camera2`, `camera-lifecycle` and `camera-compose` on Google Maven; `camera-compose` depends on `viewfinder-compose`. In 1.6.2, `ProcessCameraProvider.Companion.awaitInstance(Context)` is a suspend extension in `camera-lifecycle`, `CameraXViewfinder(SurfaceRequest, Modifier, ImplementationMode, MutableCoordinateTransformer, Alignment, ContentScale)` is in `camera-compose`, and `ImageAnalysis.Builder.setTargetResolution` is deprecated in favour of `setResolutionSelector` (T22). ZXing `core` 3.5.4 is the latest release on Maven Central, with no runtime dependencies.
4. The four Material Symbols XMLs (`pin`, `passkey`, `content_copy`, `more_horiz`) exist at the URL pattern of §11.3.

Still to confirm at build time: `BiometricPrompt.CryptoObject(Mac)` with `DEVICE_CREDENTIAL` in androidx.biometric 1.1.0 on API 34; lint on `uses-feature` and the camera dependencies. On the device: whether StrongBox accepts HMAC-SHA1 and HMAC-SHA512 imports (it may refuse; the TEE path then applies), that the biometric prompt does not stop the activity (so it does not count as background), the focus timing after the prompt for `clearSoon`, and that `getPrimaryClipDescription` returns the custom marker extra unchanged on Android 14 and later.
