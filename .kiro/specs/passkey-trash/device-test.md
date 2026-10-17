# Passkey trash: real-device checklist

These are the manual checks for the passkey trash that cannot run in CI ([requirements](requirements.md) R8.4, [design](design.md) §11). They are README maintainer checks **52–66**. The maintainer runs them on a Pixel 7 with the debug build `net.keltsch.keltkey.dev`.

*Run on the Pixel 7 with the debug build. **The device test is not complete:** thirteen of the fifteen checks were run and passed (52–58, 61–66); checks 59 and 60 were **not tested**. Check 63 (TalkBack) passed on 2026-10-17, and check 64 (RTL) the same day with the ar-XB pseudolocale. Check 56 passed again after the *Delete now* swipe was changed to keep its row swiped out while the prompt is open (design M28). A swipe into the trash sometimes made the row flap between the main list and the Recently deleted section (see [Findings](#findings)); it is fixed, and check 66 confirms it.*

**Why a device is needed.** The swipes, the *Delete now* swipe's row held out during the prompt, the Recently deleted section's toggle, the dimming, the prompt, the system sheet, the purge triggers, TalkBack and RTL are all gestural, visual or platform behaviour. The JVM tests cover the state table, the row's accessibility actions, the section's partition, order, count, search and expansion rules, the biometric rule, the countdown arithmetic, the 30-day boundary and the exclusion predicate; the Room queries, `insertReplacing` and everything on screen are covered only here.

**Prerequisite.** The database schema changed without a version bump (M17): **uninstall** the previous build first (`adb uninstall net.keltsch.keltkey.dev`) and delete its passkeys at the sites. Then register at least three passkeys on https://webauthn.io (different user names), so that one can be trashed, one restored and one kept.

**Logcat.** Keep `adb logcat -s KeltKey AndroidRuntime` running. The trash logs, with the first 8 characters of the credential id:

```
KeltKey  I  Trash: <id8> moved to the trash
KeltKey  I  Trash: <id8> restored
KeltKey  I  Trash: <id8> deleted for good
KeltKey  I  Trash: <id8> leftover removed
KeltKey  I  Trash: <id8> already gone       (deleted for good, but it was purged or replaced first)
KeltKey  I  Trash: purged <id8>, <id8>, …
KeltKey  W  Trash: … failed                 (unexpected: record it verbatim)
```

**Changing the clock.** *Settings › System › Date & time*: turn off *Set time automatically* and set the date forward. Set it back (and turn automatic time on again) after each clock check; a far-off clock breaks TLS to the sites.

**General rule:** any deviation from an *Expected* line is a defect in this PR; leave the check ⬜ and record it under *Findings*. These are **not** defects, because they are settled decisions: no confirmation dialog for any deletion (M4); no Snackbar or other message after an action (M15); no countdown in the list (M7); the ghost's header on the detail card is not dimmed (M8); a broken row's or broken ghost's swipe deletes at once and cannot be undone (M3, M5); a row trashed while the section is collapsed simply vanishes from view (M23); the section starts collapsed after every app start (M23). The section expanding by itself during a search, with a header that does not toggle, is the flagged default T18: record an objection under *Findings* as an observation, not as a defect.

## Checks

- [x] **52. Fresh install.** After uninstalling the old build, install this one.
  *Expected:* the list opens without a crash; a new registration works and signs in.

- [x] **53. Working passkey: swipes, Delete, and the Recently deleted section.** With no ghost present, on a working row swipe towards the right; then towards the left. Open another working passkey and tap the red delete icon. Tap the section header; tap it again; expand it and rotate the phone; open a ghost's card and go back. Close KeltKey (swipe it away from *Recents*) and reopen it. Finally trash every remaining working passkey.
  *Expected:* the right swipe does nothing (the row does not move, no background). The left swipe shows a red background with a trash can at the right while dragging; on release the row slides out towards the left and does not jump back, and it leaves the main list; below the last passkey a header **Recently deleted (1)** appears, with a down arrow, **collapsed** (no ghost row visible). `moved to the trash` is logged. No dialog. The delete icon on the detail card does the same, returns to the list at once, and the header reads **Recently deleted (2)**. A tap on the header expands it: the ghosts appear below it at reduced opacity, each with an `auto_delete` icon at full opacity at its right end, the **most recently deleted first**, and the arrow points up; a second tap collapses it. Rotation and the round trip to a card keep it expanded. After reopening KeltKey it is collapsed again. With only ghosts left, the text "No passkeys yet. …" stands at the top, the search field above it, and the section below it.

- [x] **54. The ghost's detail card.** Expand the Recently deleted section and open a ghost; compare with a working passkey's card. Tap each pill.
  *Expected:* the ghost's header is not dimmed and has **no pencil**. Pills: the security level, *Attested* where applicable, and *Deleted*. Its explanation reads "Will be deleted for good in 29 days. Restore it to keep it." and vanishes on a tap. The table's last row reads `Scheduled deletion: in 29 days`; on a working card it reads `Scheduled deletion: none`. The top bar shows *Restore* and a red *Delete now*, no plain delete icon. The site-icon refresh still works.

- [x] **55. Restore and search.** With at least three ghosts, expand the section. Restore one ghost by swiping its row towards the right, another by *Restore* on its card. Then, with the section collapsed, type a search that matches one ghost and one working passkey; then one that matches only working passkeys; then one that matches nothing; then clear the search.
  *Expected:* the right swipe shows a restore background with the restore icon at the left; on release the row slides out towards the right and does not jump back; it leaves the section and appears at its alphabetical place in the main list, at full opacity without the marker; the header's count goes down by one (the header disappears with the last ghost). *Restore* on the card keeps the card open, which then shows the security-level pill without *Deleted*, `Scheduled deletion: none`, the pencil and the red delete icon; back in the list the passkey is in the main list; it signs in again. Trashing a restored passkey again shows `in 29 days`. With a search matching a ghost, the section is shown **expanded** with **Recently deleted (1)** and the matching ghost only, the header shows no arrow and a tap on it does nothing; with a search matching no ghost the header is hidden; with a search matching nothing, "No passkeys match …" appears. Clearing the search shows the section **collapsed** again, as it was before the search.

- [x] **56. Delete now with biometrics, on the card and by swipe.** On a ghost's card tap *Delete now*; cancel the prompt. Tap *Delete now* again and rotate the phone while the prompt is open; tap *Delete now* once more. Then tap it again and confirm. Back in the list, expand the section and swipe another ghost towards the left; cancel the prompt. Swipe it towards the left again and lock the screen while the prompt is open; unlock. Swipe it towards the left once more and rotate the phone while the prompt is open. Swipe it towards the left a last time and confirm. If available, repeat the swipe, the cancel and the confirmation in landscape or on a non-Pixel phone (e.g. Samsung), where the prompt is a centred dialog that leaves the row visible, and once with the PIN or pattern instead of the fingerprint.
  *Expected:* the system prompt is titled "Delete passkey for <name> for good", with the account below, and offers fingerprint/face and the screen lock. After cancelling, the card stays and the ghost is unchanged. Rotating during the prompt does not crash the app, the ghost stays, and the next *Delete now* opens exactly one prompt. After confirming, the app returns to the list, the row is gone and `deleted for good` is logged. Tapping *Delete now* twice quickly opens one prompt only. The left swipe on a ghost shows a red background with the `delete_forever` icon at the right while dragging; on release the row slides out and **stays swiped out**, showing the red background with `delete_forever`, while the prompt is open — it does not jump back first. An unrecognised finger keeps the prompt open and the row out. After cancelling, the row slides back to rest and is exactly as before. Locking the screen during the prompt closes it; after unlocking, the row has slid back and the ghost is unchanged. After a rotation during the prompt the row is at rest, the ghost stays, and the next swipe opens the prompt again. After confirming, the row disappears without sliding back, the header's count goes down by one, and `deleted for good` is logged.

- [x] **57. The system sheet.** Trash a passkey, then sign in on webauthn.io. Restore it and sign in again.
  *Expected:* while trashed, the passkey is not offered (with no other KeltKey passkey for the site, KeltKey offers nothing). After restoring, it is offered and signs in. *Optional (needs split screen):* trashing the passkey in KeltKey while its sign-in prompt is open makes the sign-in fail with "This passkey is no longer available in KeltKey."

- [x] **58. Re-registration with a ghost present.** Trash the passkey of user *A* on webauthn.io. Register user *A* again with KeltKey and **cancel** the prompt. Then register again and confirm.
  *Expected:* the registration is not refused ("already holds a passkey…" does not appear). After the cancel, the ghost is still in the list. After the confirmed registration, the list shows one working passkey for *A* and no ghost; the new passkey signs in.

- [ ] **59. Purge after 30 days.** Trash a passkey and keep its card open. Leave the app, set the clock 31 days forward, return to the app. Repeat with KeltKey and *Settings* side by side in split screen, so that KeltKey stays in the foreground while the clock changes. Repeat once more with KeltKey closed (swiped away from *Recents*), only starting a sign-in on webauthn.io.
  *Expected:* on return, the card goes back to the list and the ghost is gone, with no prompt, and `purged <id8>` is logged. In the foreground the ghost disappears within about one minute. A sign-in request alone also purges (logged), and the expired ghost was never offered. *Not tested.*

- [ ] **60. Countdown units.** Trash a passkey, then set the clock forward by 29 days and 20 hours, then by 29 days, 23 hours and 30 minutes (relative to the deletion).
  *Expected:* the card and the *Deleted* explanation read `in 4 hours`, then `in less than an hour`; with the card open, the text updates within about a minute of a clock change. *Not tested.*

- [x] **61. Broken passkey.** In a secondary Android user, register two passkeys and remove the screen lock. Swipe one broken row towards the left; open the other and tap the red delete icon.
  *Expected:* both are deleted for good at once — no dialog, no prompt, no ghost — and `leftover removed` is logged; the swiped row slides out and does not jump back. A right swipe on a broken row does nothing.

- [x] **62. Broken ghost.** In the secondary user, register two passkeys, trash both, then remove the screen lock. Expand the section. Swipe the first one's row towards the right, then towards the left. Open the second one's card.
  *Expected:* both rows are in the Recently deleted section, dimmed, struck through, with the prohibition sign and the `auto_delete` icon at full opacity. The right swipe does nothing. The left swipe shows the red background with `delete_forever`; on release the row slides out and does not jump back, and it is removed at once — no prompt, no dialog — and `leftover removed` is logged. The card shows *Broken* and *Deleted*, whose explanation reads "Will be removed in 29 days." (no restore); `Scheduled deletion: in 29 days`; no pencil; only *Delete now*, which deletes at once without a prompt. A broken ghost left alone is still listed until its 30 days are over (clock forward, as in check 59).

- [x] **63. TalkBack.** With TalkBack on, focus the section header and double-tap it twice; then focus a ghost row, a broken ghost row, a working row and a broken row; open the actions menu on each; open a ghost's card.
  *Expected:* the header is one element, read as "Recently deleted (N), collapsed, heading" with the hint to double-tap to show; after the double tap it reads "expanded" and offers "hide". Every row is **one** element, including broken and attested ones. The ghost row is read as "<name>, <account>, deleted, will be removed in 29 days"; a broken ghost as "<name>, broken, <account>, deleted, will be removed in 29 days"; an attested passkey's name is followed by "attested". Actions: a working row offers "Delete", a broken row "Delete", a ghost "Restore" and "Delete now", a broken ghost "Delete now"; each does what the swipe does — the ghost's "Delete now" opens the biometric prompt, the broken ghost's deletes at once. On the card the top-bar buttons read "Restore", "Delete now" or "Delete", and the *Deleted* pill reads "Deleted. Tap to learn what this means."
  **Result (2026-10-17): passed.** The maintainer reports "OK".

- [x] **64. RTL.** *Developer options › Force RTL layout direction* (or an RTL language).
  *Expected:* the gestures mirror: a swipe towards the right moves a working passkey to the trash and deletes a ghost now (with the prompt), a swipe towards the left restores a ghost; the backgrounds' icons sit at the side the row moves away from; the marker sits at the row's left end; the header's text is at the right and its arrow at the left.
  **Result (2026-10-17): passed** with the **ar-XB** pseudolocale set as KeltKey's app language, not with a real RTL language. The maintainer reports every part fulfilled. The app only mirrors since `android:supportsRtl="true"` was added in #31.

- [x] **65. Light and dark theme.** Look at the section header, a ghost row, a broken ghost row, all swipe backgrounds, the detail top bars and the *Deleted* pill in both themes.
  *Expected:* the header and its arrow are clearly readable, the dimmed rows stay readable, the marker and the top-bar icons are clearly visible, the red and the restore backgrounds are tone-correct, and *Delete now* is red in both themes.

- [x] **66. No flapping after a swipe.** Expand the section. Swipe a working passkey towards the left into the trash, swipe it towards the right in the section to restore it, and swipe it into the trash again; repeat several times without leaving KeltKey, also quickly in succession and with two or three passkeys. Restore one by *Restore* on its card and swipe it into the trash again. Repeat everything with the section collapsed.
  *Expected:* every swipe moves the passkey exactly once: it leaves its part and appears, settled and without a swipe background, in the other (out of view while the section is collapsed). No row flaps between the main list and the section, the header's count changes by one per swipe and never jumps back and forth, and each swipe logs exactly one `moved to the trash` or `restored`.

## Findings

### Swiped rows jumped back before moving (fixed; checks 53, 55, 61, 62)

After a swipe that moves a passkey to the trash, restores it or deletes a broken one, the row first sprang back to its place and only then moved or disappeared. Cause: every swipe reset the row before acting. Fixed: no swipe resets its row before it acts (design M27).

### The *Delete now* row sprang back before the prompt (changed; check 56)

On a ghost's swipe towards the start the row sprang back and was visible for a moment before the prompt covered it; on a centred prompt (landscape, other manufacturers) it would stay visible throughout. Changed: the row stays swiped out while the prompt is open, slides back on any ending other than success and disappears on success (design M28).

### A swiped row flapped between the main list and the section (fixed; check 66)

Sometimes, after a working passkey was swiped into the trash, the passkey alternated without end between its old place in the main list, with the red background, and the Recently deleted section, with the restore background, while the header's count jumped up and down by one; locking and unlocking the phone stopped it. Cause: each row's swipe state was saveable, and the list keeps a removed row's saved state until the next `onSaveInstanceState`, so a passkey that had already been swiped both ways came back in each part already dismissed and sent that part's swipe action again (design T22). Fixed: the swipe state is no longer saved, and each dismissal acts once.
