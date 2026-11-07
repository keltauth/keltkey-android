# Requirements: StrongBox self-test, countdown on every row, TalkBack after the prompt, countdown tones

Related: [design](design.md) · [spec conventions](../../steering/keltkey-specs.md) · [TOTP codes design](../totp-codes/design.md) ("G7 M*n*", "G7 T*n*") · [setup step, Settings tab and Info tabs design](../setup-settings-info-tabs/design.md) ("G1i M*n*", "G1i T*n*") · [on-device passkeys design](../on-device-passkeys/design.md) ("G1 §*n*") · [android-key attestation requirements](../android-key-attestation/requirements.md) ("G2 R*n*") · [i18n steering](../../steering/keltkey-i18n.md)

## Introduction

KeltKey keeps keys in StrongBox where it can and in the TEE otherwise. Until now, passkeys and TOTP codes decided this differently. A passkey self-tests its first signature, but one failed self-test turns StrongBox off for every future passkey, with no way back. A TOTP code asks the user to judge the hardware: *Code rejected, retry* counts against StrongBox even when the cause is a typo or a wrong site parameter, and the user picks *TEE | StrongBox* per algorithm in Settings. Exports and links go into the TEE without any check.

This spec makes both kinds of key follow one rule. The device tests itself: every new passkey and every new single code is checked by KeltKey against a software computation, and a background probe finds out once per OS build what the phone's StrongBox supports. The user no longer judges the hardware, and the check screen only asks whether to save the code. A code from an `otpauth://` link goes through the same check screen as a scanned code, because a code scanned with the camera app arrives as a link.

It also shows the countdown on every code row, so the user can see whether to confirm now or wait for the next code. For TalkBack users it announces the code, and only the code, when it appears after the fingerprint on the opened row or the check screen, and it replaces a spoken time left, which is stale by the time TalkBack reaches it, with three short countdown tones.

`FLAG_SECURE` (G7 M18) is unchanged.

The maintainer's decisions **M1–M21** are recorded in the [design's decision log](design.md#0-decision-log-authority), which is the authority. Where this document and the log differ, the log wins. Requirements marked *[design]* are technical choices the design makes.

## Glossary

- **Key kind:** one of the four kinds of hardware key KeltKey creates: **passkey** (EC P-256, signing), **HMAC-SHA1**, **HMAC-SHA256** and **HMAC-SHA512** (TOTP codes).
- **StrongBox state:** per key kind, one of **unknown**, **supported** or **not supported**. *Supported* and *not supported* are **frozen**: *Retest* sets either back to *unknown*, and an OS change sets *not supported* back to *unknown*.
- **Definite result:** a StrongBox outcome that may freeze a state: a passed self-test, a failed self-test, or a final StrongBox error.
- **Self-test:** KeltKey's check of a new key's first result against a software computation: for a passkey, the signature verified against its public key; for a code, the hardware HMAC compared with the software HMAC over the same time step, computed from the secret.
- **Transient error:** a Keystore error for which any `android.security.KeyStoreException` in the exception's cause chain reports `isTransientFailure()`. Every other StrongBox error, and every failed self-test, is **final**.
- **Probe:** the background test, without user authentication, that sets the StrongBox states.
- **OS build:** the value of `Build.FINGERPRINT`.
- **Single code:** a code added by the camera, by typing, from a picture or from a link, as opposed to an entry of an export.

## Requirements

### Requirement 1: StrongBox states

**User Story:** As a user, I want KeltKey to use StrongBox wherever my phone supports it for that kind of key, without one failure turning it off for everything.

1. THE app SHALL keep one StrongBox state for each key kind, persisted per device and excluded from backup and device transfer.
2. A new installation SHALL start with all four states *unknown*.
3. WHEN a key kind's state is *unknown* AND a definite result arrives for that kind, THE app SHALL set the state to *supported* for a passed self-test, and to *not supported* for a failed self-test or a final StrongBox error.
4. WHILE a state is *supported* or *not supported*, no result SHALL change it. *Retest* (R7) SHALL set either back to *unknown*. An OS change (R4.3) SHALL set *not supported* back to *unknown* and SHALL leave *supported* as it is, because a newer OS is expected to support at least what the older one did.
5. A transient error SHALL NOT change a state.
6. An attestation failure of a passkey SHALL NOT change a state, as G2 R5.5 already requires for the StrongBox flag.
7. THE app SHALL log every state change at INFO with the key kind, the old and new state and the cause (probe, self-test, import or generation error, OS change, *Retest*).

### Requirement 2: Where a new key goes, and the self-test

**User Story:** As a user, I want every new key to be checked by the phone itself, so a broken StrongBox can never leave me with a key that gives wrong results.

1. FOR every new passkey and every new single code, THE app SHALL try StrongBox first while the key kind's state is *unknown* or *supported*, and SHALL use the TEE directly while it is *not supported*.
2. THE app SHALL self-test every new passkey and every new single code, whatever the state, before it is saved or returned.
3. IF the StrongBox key cannot be created or imported, or fails its self-test, THEN THE app SHALL delete that key, apply R1.3–R1.5, and create the key in the TEE.
4. WHEN a StrongBox key fails while the state is *supported*, THE app SHALL log it at WARN as a hardware defect and SHALL leave the state *supported*.
5. WHEN the self-test of a TEE key fails, THE app SHALL delete the key and refuse the passkey or the code with a message.
6. WHEN a StrongBox self-test fails, THE app SHALL NOT show the code or return the passkey from that key. It SHALL tell the user that StrongBox failed for this key and ask for the confirmation (biometric or screen lock) again, for the TEE key.
7. FOR a passkey, the second confirmation of R2.6 SHALL happen in the same registration, without asking the user to start again. *[design]* The design verifies that a second prompt is possible within one Credential Manager create request (G1 §15 item 16 chose a retry because of this).
8. THE key levels recorded with each entry (G7 M7, G1i M33) SHALL stay as they are: the level of the key that passed its self-test.

### Requirement 3: The secret of a single code

**User Story:** As a user, I want the secret to stay in memory only as long as KeltKey needs it to prove the key works.

1. FOR a single code, THE app SHALL keep the secret in memory, as bytes and never as a `String`, from decoding until a key passed its self-test, and SHALL then overwrite it with zeros.
2. THE app SHALL also overwrite it with zeros when the prompt is cancelled, when the user leaves the screen, when KeltKey goes to the background while no prompt is open, and when the import is abandoned in any other way; the entry is then discarded. No timeout SHALL wipe it while the prompt is open, and the screen-lock prompt, which Android shows as an activity of its own, SHALL NOT count as going to the background.
3. THE app SHALL import the secret only where R2.1 says, and into the TEE only after StrongBox failed (R2.3). It SHALL NOT import into StrongBox and the TEE at the same time.
4. THE secret SHALL still never be written to storage, logs or the clipboard (G7 M4).

### Requirement 4: The probe

**User Story:** As a user, I want KeltKey to find out on its own what my phone's StrongBox supports, without waiting for me to add a key.

1. THE app SHALL run the probe in the background, off the main thread, at the first start, after an OS change (R4.3) and after *Retest* (R7), for every key kind whose state is *unknown*.
2. FOR the passkey kind, the probe SHALL create an EC P-256 key in StrongBox without user authentication, sign a random message, and verify the signature in software. FOR each HMAC kind, it SHALL import a random secret into StrongBox without user authentication, compute an HMAC over a random message, and compare it with the software HMAC. *[design]* The secret length per algorithm.
3. WHEN the stored OS build differs from the current one at start, THE app SHALL set every *not supported* state to *unknown*, leave every *supported* state as it is, store the current OS build, and run the probe.
4. THE probe SHALL set states by R1.3–R1.5. A kind whose probe ended with a transient error SHALL stay *unknown* and SHALL be probed again at the next start.
5. THE probe SHALL delete every key it created, also when it fails or is interrupted. *[design]* Probe aliases are recognisable, so the startup cleanup (G7 T10) also removes leftovers.
6. Probe keys SHALL never be used for a passkey or a code.

### Requirement 5: Running before the probe has finished

**User Story:** As a user, I want to add a passkey or a code at once, even while the probe still runs.

1. WHILE a state is *unknown*, a new passkey or single code SHALL proceed by R2 without waiting for the probe, and its self-test SHALL set the state (R1.3).
2. WHEN the probe gets a result for a kind whose state a self-test has already frozen, THE app SHALL log the probe's result and leave the state unchanged.
3. WHILE the probe runs and any state is *unknown*, THE app SHALL show a banner "Testing StrongBox support" with its progress on the main tabs. The banner SHALL block nothing.

### Requirement 6: Exports

**User Story:** As a user importing many codes at once, I want each one to end up where my phone's hardware works for it, without a confirmation per code.

1. FOR each entry of an export, THE app SHALL import its key into StrongBox while the entry's key kind is *supported*, and into the TEE while it is *not supported*, with no self-test per entry and no prompt.
2. AN export part SHALL start importing only when the state of every key kind among its entries is not *unknown*. Until then, THE app SHALL show on the result screen that it is waiting for the StrongBox test, and SHALL continue on its own when the states are set.
3. IF the probe ends while a key kind of the part is still *unknown* (R4.4), THEN THE app SHALL import nothing of that part and SHALL say on the result screen that the StrongBox test could not finish and the export can be added again later.
4. THE secrets of a waiting export part SHALL be wiped when the user leaves the result screen, as for a single code (R3.2).
5. AN export entry whose StrongBox import throws SHALL go into the TEE; a final error of that import SHALL NOT change a *supported* state (R1.4).

### Requirement 7: Hardware capabilities and *Retest*

**User Story:** As a user, I want to let KeltKey test my phone's StrongBox again, for example after a firmware update.

1. THE Settings tab SHALL have a section **Hardware capabilities** as its last section, after *Start view*, which shows the four StrongBox states, read-only, each as where new keys of that kind go: *StrongBox* for *supported*, *TEE* for *not supported*, and *Not tested yet* or *Testing…* for *unknown*, and a button **Retest** (German **Neu testen**), with the TalkBack label "Test StrongBox support again".
2. THE section SHALL be enabled whether TOTP codes are on or off, and SHALL show all four states in both cases.
3. THE section *Key storage for codes* SHALL be removed; the Settings sections are *Passkey provider*, *Attestation*, *TOTP codes*, *Start view* and *Hardware capabilities*, in this order.
4. WHEN the user taps *Retest*, THE app SHALL set all four states to *unknown* and start the probe at once.
5. *Retest* SHALL touch no existing key: passkeys and codes stay where they are (G7 M27).
6. THE per-algorithm *TEE | StrongBox* choice, the rejection counter, the automatic switch to *TEE* and the passkey's `strongbox_disabled` flag SHALL be removed. Their stored values SHALL get no handling: after the app ID change (app-id M3) no installation holds them.

### Requirement 8: The check screen

**User Story:** As a user, I want the check screen to ask me only whether to keep the code, since KeltKey has already tested the hardware.

1. THE check screen SHALL show the code from the key that passed its self-test, with **Confirm** and **Cancel**.
2. *Confirm* SHALL save the entry. *Cancel* SHALL delete the key and save nothing. Nothing SHALL be saved before *Confirm*.
3. THE check screen SHALL show no StrongBox panel and no retry.
4. AN expired code SHALL still offer *Show new code*, and once a code has been shown, switching to another app SHALL still keep the check screen (G7 M8).

### Requirement 9: Links

**User Story:** As a user opening an `otpauth://` link, also one that the camera app made from a QR code, I want the code to behave exactly as if I had scanned it in KeltKey.

1. A single code from an `otpauth://` link SHALL go to the check screen and follow R2, R3 and R8 exactly as a code scanned with the in-app camera: the prompt, the self-test, the backup reminder on the check screen, *Confirm* and *Cancel*. Its channel stays *shared link*.
2. A cancelled prompt SHALL offer *Show code* on the check screen, as for a scanned code; *Cancel* and leaving the screen SHALL save nothing and wipe the secret (R3.2).
3. AFTER *Confirm*, THE app SHALL behave as for a scanned code: the after-save dialog SHALL appear only when a scanned code would show one (the site icon questions of G7 M48), it SHALL contain no backup reminder, and no row and no management screen SHALL open.

### Requirement 10: Countdown on every row

**User Story:** As a user, I want to see how long the current code still lasts before I confirm, so I can decide whether to wait for the next one.

1. EVERY code row with a key SHALL show the countdown bar of G7 M16 along its bottom edge, also while closed, also in the trash.
2. A closed row's bar SHALL use a muted colour; the open row's bar keeps its colour.
3. A row whose key is destroyed SHALL show no bar.
4. THE bar SHALL be updated at least once per second.

### Requirement 11: TalkBack

**User Story:** As a TalkBack user, I want to hear the code, and nothing but the code, right after my fingerprint, wherever TalkBack's focus is.

1. AFTER the prompt of a row succeeds, THE app SHALL have TalkBack announce the opened row's code, also in the trash, without a swipe by the user, reading only the code as in R11.2. It SHALL announce it once: not again on a recomposition, a rotation or a countdown update; and the row SHALL describe the code only once, so TalkBack does not read it twice when its focus later reaches the row. THE app SHALL NOT move the accessibility focus; TalkBack's focus stays where Android puts it. *[design]* The announcement is a polite live region.
2. THE open row SHALL read only the code, digit by digit (`code_a11y`): not the name, not a time left and, in the trash, not the trash warning.
3. AFTER the check screen's prompt succeeds, also after *Show new code*, THE app SHALL announce the new code once, as in R11.1, without moving the accessibility focus; the code SHALL read only the code when focused, as in R11.2.
4. A closed row SHALL read its existing content and no time left.
5. WHEN a code expires, THE app SHALL say nothing.

### Requirement 12: Countdown tones

**User Story:** As a TalkBack user, I want to hear roughly how long the code lasts without TalkBack reading a number that is already out of date when it is spoken.

1. THE app SHALL play countdown tones only while TalkBack's touch exploration is on and KeltKey is in the foreground. Without TalkBack it SHALL play none. There SHALL be no setting. *[design]* "In the foreground" means that KeltKey's main window has the focus, so a prompt, a dialog or the notification shade silences the tones.
2. THERE SHALL be three tones, each with the same meaning everywhere: **HIGH** (about 1200 Hz, about 60 ms) for 20 s or more left, **MEDIUM** (about 900 Hz, about 60 ms) for 10 s left, **LOW** (about 600 Hz, about 150 ms) for the end of the period. Each SHALL fade in and out so that it does not click. THE app SHALL generate them in code, without sound files, and play them at the accessibility volume, which silent mode does not mute.
3. WHILE a code is shown (an open row of the Codes list or the check screen's code), THE app SHALL play, at every full 10 s before that code's expiry that lies within its period, the tone for the time left: HIGH for 20 s or more, MEDIUM for 10 s, LOW at expiry. A 60 s code SHALL give HIGH at 50, 40, 30 and 20 s left, MEDIUM at 10 s and LOW at 0 s; a 30 s code HIGH, MEDIUM, LOW; a 15 s code MEDIUM, LOW; a 10 s code LOW.
4. WHILE the Codes list is shown and no code is shown, THE app SHALL play the tones on a 30 s wall-clock grid: HIGH at :10 and :40, MEDIUM at :20 and :50, LOW at :00 and :30 of every minute.
5. WHILE a code is shown, only that code's tones SHALL play; the list grid SHALL NOT. The LOW at a code's expiry SHALL play once, also when the row or the check screen's code closes at that moment. The check screen without a shown code, and every other screen, SHALL be silent.
6. A tone SHALL be skipped, never delayed, when TalkBack's focus moved inside KeltKey's window within the 5 s before the tone. *[design]* The focus moves are detected by an accessibility delegate on the activity's content view; whether it sees them is confirmed on the device.
7. *[design]* Which tone plays at which remaining time or grid position, and the skip rule, SHALL be pure Kotlin with JVM unit tests.
