# Requirements: KeltKey passkey trash — soft delete with a 30-day grace period

Related: [design](design.md) · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [on-device passkeys requirements](../on-device-passkeys/requirements.md) ("G1-R*n*") · [passkey-list polish requirements](../passkey-list-polish/requirements.md) ("G1b-R*n*", decisions "G1b-M*n*"/"G1b-D*n*") · [manual favicon refresh requirements](../favicon-manual-refresh/requirements.md) ("G1e-R*n*")

## Introduction

Deleting a passkey today removes its Keystore key and its row at once, after a confirmation dialog. An accidental deletion cannot be undone, and the dialog is the only protection.

This spec replaces that with a **trash**. Deleting a working passkey marks it as deleted (a **ghost**) instead of destroying it. The ghost leaves the list of passkeys for a collapsible **Recently deleted** section below it, where it is shown dimmed and marked, can be restored for 30 days, and is then deleted for good — key and row — the next time KeltKey runs. Because every deletion of a working key can now be undone, the confirmation dialog goes. Deleting a working key *for good* before the 30 days are over ("Delete now") is security relevant, like creating one, so it asks for the same biometric or screen-lock confirmation as passkey creation. Removing the leftover row of a **broken** passkey (its key is already gone) needs no confirmation at all.

The list gains swipe gestures: swiping a row towards the start ("left" in left-to-right layouts) deletes it — a passkey in the list moves to the trash, a ghost in the Recently deleted section is deleted now — and swiping a ghost towards the end ("right") restores it. List and card are symmetric: both offer *Restore* and *Delete now* for a ghost.

The maintainer's decisions **M1–M26** are recorded in the [design's decision log](design.md#0-decision-log-authority), which is the authority. Where this document and the log differ, the log wins. Requirements marked *[design]* are technical choices the design makes.

## Glossary

- **Ghost:** a passkey whose `deleted_at` timestamp is set. It is in the trash.
- **Broken:** a passkey whose Keystore key is gone, i.e. `CredentialItem.hasKey == false` (unchanged meaning, G1b glossary).
- **Working passkey:** neither broken nor a ghost.
- **Broken ghost:** a ghost whose key was destroyed after it was moved to the trash.
- **Grace period:** 30 days from `deleted_at`.
- **Expired ghost:** a ghost whose grace period is over.
- **Purge:** the final deletion of every expired ghost — Keystore key first, then row.
- **Delete for good:** remove a passkey's Keystore key and row.
- **Main list:** the list's passkeys that are not ghosts, in the list order.
- **Recently deleted section:** the part of the list below the main list that holds the ghosts, under a header with their count.
- **Active search:** a search query that is not blank after trimming (the same rule by which the search filters at all).
- **Swipe end-to-start / start-to-end:** the two horizontal swipe directions of a list row. In a left-to-right layout end-to-start is a swipe to the left; in a right-to-left layout the directions mirror.

## Requirements

### Requirement 1: The trash state (M1, M2, M13, M17)

1. THE credentials table SHALL gain a nullable column `deleted_at` (epoch milliseconds). A row with `deleted_at` set SHALL be a ghost.
2. THE schema SHALL stay at version 1, redefined in place, with no migration and no version bump; the exported `1.json` SHALL be regenerated (M17).
3. WHEN a working passkey is moved to the trash, THE app SHALL set `deleted_at` to the current time and SHALL NOT touch its Keystore key.
4. WHEN a passkey that is already a ghost is moved to the trash again, THE app SHALL keep its existing `deleted_at`.
5. WHEN a ghost is restored, THE app SHALL clear `deleted_at`; a later deletion SHALL start a fresh grace period (M13).
6. THE grace period SHALL be fixed at 30 days and SHALL NOT be configurable (M2). A ghost SHALL be expired from exactly 30 days after `deleted_at` on.

### Requirement 2: What each state offers (M3–M6, M9, M25, M27, M28)

1. THE actions SHALL be exactly:

   | State | Shown in | Swipe end-to-start | Swipe start-to-end | Detail top-bar actions |
   |---|---|---|---|---|
   | Working | main list | move to trash (the row moves to the Recently deleted section) | nothing | *Delete* → move to trash, back to the list |
   | Broken | main list | delete for good, no biometrics | nothing | *Delete* → delete for good, back to the list |
   | Ghost | Recently deleted | *Delete now* → biometric confirmation, then delete for good | restore (the row moves back to the main list) | *Restore*; *Delete now* → biometric confirmation, then delete for good |
   | Broken ghost | Recently deleted | *Delete now* → delete for good, no biometrics | nothing | *Delete now* → delete for good |

2. NO deletion SHALL show a confirmation dialog (M4).
3. WHEN *Delete now* is used on a ghost whose key exists — on its card or by its swipe end-to-start — THE app SHALL first show a biometric / screen-lock prompt of the same authenticator kind as passkey creation, titled with the passkey's name; IF the prompt is cancelled or fails, THEN the ghost SHALL stay unchanged (M5).
4. Deleting a broken passkey or a broken ghost for good SHALL NOT ask for biometrics (M5).
5. A broken ghost SHALL offer neither a swipe to restore nor a *Restore* action (M9).
6. THE detail screen of a ghost SHALL NOT offer editing the display name (M14).
7. *[design]* WHEN *Restore* is used on the detail screen, THE detail screen SHALL stay open and re-render as a working passkey.
8. WHEN a ghost's swipe end-to-start completes, THE row SHALL NOT spring back before the prompt: it SHALL stay swiped out, showing the red background with the `delete_forever` icon, for as long as the prompt is open — the mark of a pending deletion (M28). IF the prompt succeeds, THEN the passkey SHALL be deleted for good and the row SHALL disappear without sliding back. IF the prompt ends with any terminal error (cancel, back, touch outside, lockout, the app sent to the background or the screen locked, no hardware, …), THEN the row SHALL slide back to rest, the ghost SHALL stay unchanged, and a later swipe SHALL act again. An unrecognised finger, which keeps the prompt open, SHALL change nothing.
   - *[design]* THE pending mark SHALL be held by the view model, keyed by credential id, and SHALL NOT be saved state: it is not restored after a process restart. A rotation while the prompt is open SHALL leave the ghost and its row at rest, with nothing stuck. IF the passkey disappears while the prompt is open (purged, replaced), THEN its mark SHALL be dropped, and a later confirmation SHALL delete nothing and fail nothing.
9. THE swipe's *Delete now* SHALL use the same path as the card's *Delete now*: the same prompt, the same confirmation token and the same deletion (M25).
10. WHEN any other swipe that performs an action completes — a working passkey moved to the trash, a ghost restored, a broken passkey or a broken ghost deleted — THE row SHALL slide out and stay dismissed, SHALL NOT jump back to its original position, and the passkey SHALL appear in its new place or disappear (M27).
11. A swipe that has no action in a state SHALL stay disabled: the row SHALL NOT move (M27).
12. EACH completed swipe SHALL perform its action exactly once, and a passkey SHALL be shown in exactly one part, the one its `deleted_at` decides: a row SHALL NOT appear already swiped, and SHALL NOT flap between the main list and the Recently deleted section, however often and however quickly passkeys are swiped back and forth (M27).

### Requirement 3: Final deletion (M10)

1. THERE SHALL be no background scheduler (no WorkManager, no alarm, no job).
2. THE app SHALL purge expired ghosts when its main screen starts, when it returns to the foreground, periodically while it stays in the foreground, and in the credential provider service's sign-in query phase.
3. A purge SHALL delete every expired ghost, broken or not, without biometrics: the Keystore key first, then the row. A missing key or a missing row SHALL NOT be an error, so that an interrupted purge is completed by the next one.
4. A broken ghost SHALL NOT be purged before its grace period is over.
5. IF a ghost is purged while its detail screen is open, THEN the app SHALL return to the list (M14).
6. A purge failure SHALL be logged and SHALL be retried by the next purge; it SHALL NOT be shown to the user.

### Requirement 4: Sign-in and registration (M11, M12)

1. THE provider's query phase SHALL NOT offer a ghost in the system passkey sheet, independently of whether a purge has run.
2. A sign-in with a ghost SHALL be refused, both when the ghost is already in the trash as the sign-in starts and when it is moved to the trash while the sign-in's biometric prompt is open.
3. A ghost SHALL NOT count as "KeltKey already holds a passkey for this account" when a site's *exclude credentials* list names it.
4. AFTER a new passkey has been created successfully for an account (same rpId and user handle) that has a ghost, THE ghost SHALL be deleted for good (key and row). IF the creation fails or is cancelled, THEN the ghost SHALL survive. No extra prompt SHALL be shown; the creation's own prompt covers it.

### Requirement 5: List presentation (M7, M20–M24)

1. THE main list SHALL hold every passkey that is not a ghost, in the existing list order (G1b), which this spec does not change. A ghost SHALL NOT appear in the main list.
2. BELOW the main list THE list SHALL show a **Recently deleted** section holding every ghost, working and broken ghosts alike (M21). Tapping a ghost's row SHALL open its detail screen.
3. THE section SHALL be shown only if at least one ghost is shown in it, after search filtering; otherwise neither its header nor its rows SHALL be shown (M21).
4. THE section's header SHALL read `Recently deleted (N)`, where N is the number of ghost rows the section shows after search filtering, whether the section is expanded or collapsed. THE header SHALL have no subtitle (M22).
5. THE section SHALL be collapsible and SHALL be collapsed by default. Tapping the header SHALL toggle it between collapsed (header only) and expanded (header and rows). THE header SHALL show an expand/collapse affordance (M23).
6. THE expansion state SHALL survive configuration changes (rotation) and a round trip to a detail screen; it SHALL NOT be persisted, so every app start begins collapsed (M23).
7. THE search SHALL apply to both the main list and the section, with the existing search rules (display name and domain, case- and accent-insensitive) (M21).
8. *[design]* WHILE a search is active, THE section SHALL be shown expanded whenever it is shown, and its header SHALL NOT toggle; WHEN the search is cleared, THE section SHALL return to the expansion state the user last chose (T18). This is a default flagged to the maintainer, not a maintainer decision.
9. INSIDE the section THE ghosts SHALL be ordered most recently deleted first (`deleted_at` descending); ghosts with the same `deleted_at` SHALL keep the main list's order relative to each other (M24).
10. WHEN no passkey outside the trash exists but at least one ghost does, THE existing empty-list text SHALL be shown at the top, with the section below it (M21). WHEN a search matches neither a main-list row nor a ghost, THE existing "No passkeys match" text SHALL be shown.
11. A ghost's row content SHALL be shown at 60 % opacity, with an `auto_delete` icon at full opacity at the row's end. A broken ghost SHALL additionally keep the broken cues (struck-through name, prohibition sign).
12. THE list SHALL NOT show a countdown.
13. THE swipe gestures SHALL use Compose `SwipeToDismissBox` with start/end semantics, so that they mirror in right-to-left layouts.
14. EACH swipe action available on a row SHALL also be exposed as a TalkBack custom action, labelled like the card's top-bar action for the same thing: a working row "Delete"; a broken row "Delete"; a ghost "Restore" and "Delete now"; a broken ghost "Delete now" (M20).
15. TalkBack SHALL read a ghost row with the words "deleted, will be removed" followed by the relative time (e.g. "in 29 days").
16. TalkBack SHALL read the section header as one heading element with its text, SHALL announce whether it is expanded or collapsed while it toggles, and SHALL announce the toggle as "Show" or "Hide" (M23).

### Requirement 6: Detail-screen presentation (M8, M16)

1. THE property table SHALL gain a row `Scheduled deletion:`. Its value SHALL be `none` for working and broken passkeys and a relative time for ghosts and broken ghosts.
2. THE relative time SHALL be: remaining ≥ 1 day → `in N days` / `in 1 day` (whole days, rounded down); remaining < 1 day → `in N hours` / `in 1 hour` (whole hours, rounded down); remaining < 1 hour (including an overdue ghost waiting for its purge) → `in less than an hour`. It SHALL be computed by a pure, unit-tested function and rendered with Android plurals resources, not `DateUtils`.
3. THE detail card of a ghost or broken ghost SHALL show a *Deleted* pill in addition to its existing pills. Like the other pills it SHALL be tappable and open a one-sentence explanation without a button that vanishes on a tap: for a ghost "Will be deleted for good in N days. Restore it to keep it.", for a broken ghost "Will be removed in N days.", with the same relative time as the table.
4. THE header of a ghost SHALL NOT be dimmed; the pill is the card's only ghost cue apart from the table row and the top-bar actions.
5. THE top-bar icons SHALL be the existing red `Icons.Filled.Delete` for *Delete*, and `restore_from_trash` (*Restore*) and `delete_forever` (*Delete now*) copied from Material Symbols Outlined as vector drawables. `material-icons-extended` SHALL NOT be added (M16).
6. THE relative times shown on an open screen SHALL be refreshed while the app is in the foreground.
7. THE Recently deleted section SHALL NOT change the detail screen in any way (M26).

### Requirement 7: No snackbar, no new dependency (M15, M16, M26)

1. THE feature SHALL NOT show a Snackbar, toast or other outcome message anywhere.
2. NO library dependency SHALL be added.
3. THE Recently deleted section SHALL be a UI change only: it SHALL NOT change the database, the schema, the DAO or the repository (M26).

### Requirement 8: Tests and documentation (M18, M19)

1. JVM unit tests SHALL cover: the actions per state (both swipes, the row's accessibility actions and the top-bar actions); whether biometrics are required for each deletion path, including the ghost's and the broken ghost's swipe end-to-start; which swipe is held out during the biometric prompt (only the one that opens it; no swipe springs back before it acts); what the prompt's outcome does to the held row (success removes it, an error sends it back to rest, an unrecognised finger changes nothing) and when its pending mark is cleared (an error, a failed deletion, the passkey's disappearance); that a dismissal dispatches its action only once; that row keys are unique across both parts and the section's count is its rows; the partition into main list and Recently deleted section by state; the section's order (`deleted_at` descending, tie-break by list order); search filtering across both sections, the section's visibility and its count; the expansion rule with an active search; the `Scheduled deletion` value (none vs relative, including the day / hour / under-an-hour boundaries); ghost expiry before, exactly at and after 30 days; that ghosts are ignored by the exclude-credentials match. No instrumented or Compose UI test infrastructure SHALL be added.
2. THE README SHALL no longer claim a chevron on list rows (feature description, check 29, check 35); ROADMAP's historical 1b text SHALL get a note instead of a rewrite. This SHALL be its own task and commit (M19).
3. THE README SHALL describe the trash, including the Recently deleted section, in its feature description, extend the upgrade note to name this goal, record the Material Symbols icons and their licence, and add device checks 52–66 with their results. ROADMAP SHALL gain item 1f in the style of the existing entries, not claimed as verified.
4. `device-test.md` SHALL cover: the Recently deleted section (header and count, collapsed by default, toggling, rotation, order, search, the empty main list); both swipes in all four states, including the ghost's swipe *Delete now* with its prompt, its row held out while the prompt is open, cancellation and locking the screen during the prompt; *Delete*, *Restore*, *Delete now*; the biometric prompt and its cancellation; the ghost's absence from the system sheet; re-registration with a ghost present; purge after expiry by setting the device clock forward; the broken ghost; TalkBack; RTL; light and dark theme.
5. THE gate `./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug` SHALL pass.

## Acceptance criteria

1. A fresh install (after uninstalling an older build) opens the list without a crash, and `1.json` contains the nullable `deleted_at` column at version 1.
2. Swiping a working row end-to-start turns it into a ghost with no dialog: the row slides out without jumping back, it leaves the main list and the header `Recently deleted (N)` appears below it, or its count goes up by one; its key still exists (it can be restored and then signs in).
3. The working passkey's *Delete* action turns it into a ghost and returns to the list, with no dialog.
4. Swiping a ghost start-to-end, or its *Restore* action, clears `deleted_at`; after the swipe the row slides out without jumping back; the passkey returns to its place in the main list at full opacity without the marker, and the section's count goes down by one (the section disappears with its last ghost).
5. Swiping a working or broken row start-to-end does nothing; a broken ghost does nothing on a swipe start-to-end.
6. A ghost's *Delete now*, on its card or by its swipe end-to-start, shows the biometric prompt; after the swipe the row stays swiped out, red with the `delete_forever` icon, while the prompt is open; cancelling, or locking the screen during the prompt, leaves the ghost and slides the row back; confirming removes key and row (the swiped row disappears without sliding back; from the card, the app returns to the list).
7. A broken passkey's swipe end-to-start and its *Delete* action, and a broken ghost's swipe end-to-start and its *Delete now*, delete for good at once, without prompt or dialog; after the swipe the row slides out without jumping back.
8. A ghost never appears in the system passkey sheet, and a sign-in started for a passkey that is a ghost by the time of signing is refused with "This passkey is no longer available in KeltKey."
9. With a ghost for the account present, a site that lists it as *exclude credentials* still lets KeltKey register; after success the ghost is gone; after a cancelled prompt it remains.
10. A ghost whose 30 days are over is removed at the next app start or foreground return, or within one minute while the app is in the foreground, without a prompt; its open detail screen returns to the list.
11. `Scheduled deletion:` reads `none` for non-ghosts and `in 29 days` right after a deletion; the *Deleted* pill opens the state's sentence with the same time.
12. TalkBack reads a ghost row with "deleted, will be removed in N days" and offers the custom actions matching the row's swipes ("Restore" and "Delete now" on a ghost, "Delete now" on a broken ghost, "Delete" on working and broken rows); it reads the section header as a heading with its expanded / collapsed state.
13. In a right-to-left layout the swipe directions mirror.
14. No Snackbar, no dialog other than the pill explanations and the display-name editor, and no new dependency exist in the diff.
15. The JVM tests of R8.1 exist and pass; the gate passes.
16. README, ROADMAP and `device-test.md` are updated as R8.2–R8.4 require; the chevron cleanup is its own commit.
17. After every app start the Recently deleted section is collapsed; a tap on its header expands it, a second tap collapses it, and rotation keeps the chosen state. Its ghosts are listed most recently deleted first.
18. A search filters both the main list and the section; while it is active and a ghost matches, the section is shown expanded with the matching count; when no ghost matches, the section is hidden; clearing the search restores the user's expansion state.
19. With only ghosts left, the list shows the empty-list text at the top and the section below it.
20. The detail card, the database schema, the DAO and the repository are unchanged by the Recently deleted section.
21. Swiping working passkeys into the trash and back again and again, also quickly in succession and with the section expanded or collapsed, moves each passkey once per swipe: no row flaps between the two parts and the header's count never jumps back and forth.

## Assumptions

- "Same account" for the re-registration rule is the existing replacement key (rpId, user handle) used by `insertReplacing`. A ghost of the same site with a different user handle is a different account; it is not replaced and expires normally.
- `deleted_at` and expiry use the device's wall clock. Changing the clock changes the countdown accordingly; that is what the device test relies on to check the purge.
- The Material Symbols icons are redistributed under the Apache License 2.0, which the README records.

## Out of scope

- "Empty trash", a configurable grace period, or a countdown in the list.
- Persisting the Recently deleted section's expansion state across app starts.
- Any change to the detail card or to the database for the Recently deleted section.
- Any background scheduling.
- Restoring a broken ghost; repairing a broken key.
- Undo for "Delete now", for a broken passkey's deletion, or for the replacement of a ghost by a new registration.
- Removing a passkey at the relying party.
