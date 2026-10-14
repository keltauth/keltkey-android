# Requirements: KeltKey manual favicon refresh on the credential detail page

Related: [design](design.md) · [tasks](tasks.md) · [device test](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [site icon and display name requirements](../favicon-display-name/requirements.md) ("G1d-R*n*", decisions "G1d-D*n*") · [passkey-list polish requirements](../passkey-list-polish/requirements.md) ("G1b-R*n*", decisions "G1b-M*n*"/"G1b-D*n*")

## Introduction

Today a passkey's site icon is fetched exactly once, in the background, after registration (G1d-D9). There is no retry and no way to fetch it again: a registration made offline, a site that was misconfigured that day, and a site that has since changed its icon all leave the passkey with the wrong picture for ever.

This spec adds the one manual step that covers all three cases. On the credential **detail** page, the icon chip becomes a control: a single tap re-runs the existing favicon fetch for that passkey and stores whatever it finds. The chip carries a small refresh glyph badge so the affordance is visible, and it shows a spinner while the fetch runs. There is no snackbar, no error text and no automatic retry anywhere.

Two things ride along, both maintainer decisions:

- A **broken** passkey (`!item.hasKey`) is excluded from refresh, and instead of the refresh badge its chip carries a **prohibition sign** — a red circle with a diagonal bar.
- That prohibition sign also appears in the **list** rows, where it is a genuine broken-state cue, deliberately louder than today's strike-through.

Nothing about the fetch itself changes: the same sources, the same order, the same HTTPS rules, the same caps and the same 30 s budget (G1d-R5, G1d-R6). This is an "eye candy" plus one new entry point, not a new network feature.

This document is bound to this feature. Where it overrides an earlier feature's spec it says so and cites the earlier decision by id; the earlier spec folders stay exactly as they are.

The maintainer's decisions **M1–M12** are recorded in the [design's decision log](design.md#0-decision-log-authority), which is the authority. There is no open decision left. Where this document and the log differ, the log wins. Reviewers must not re-litigate a settled decision. Requirements marked *[design]* are technical choices the design makes, not maintainer decisions.

## Glossary

- **Icon chip:** the circular element at the left of the two-line header — the stored favicon, or the KeltKey chip when there is none (`CredentialIconChip` / `KeltKeyIconChip`, G1d-R2.4, G1d-R2.5).
- **Refresh badge:** the small refresh glyph in the chip's bottom-end corner that marks the chip as tappable. Detail page only.
- **Prohibition sign:** the red circle with a diagonal bar drawn over a broken passkey's chip. List rows **and** detail page.
- **Manual refresh / refresh:** one run of the existing `FaviconFetcher` for one passkey, started by the user's tap.
- **In flight:** a refresh that has been started for a credential and whose spinner is still showing.
- **Broken passkey:** a passkey whose Keystore key is gone, i.e. `CredentialItem.hasKey == false` (G1b glossary). The signal is unchanged.
- **Outcome:** the `FaviconOutcome` of one fetch — `Found` (an icon was decoded) or `NotFound` (every source failed).

## Requirements

### Requirement 1: The trigger is a single tap on the detail page's icon chip (M2, M3)

**User Story:** As a user, I want to tap a passkey's icon to fetch its site icon again, so that a passkey registered offline or a site that changed its icon can be put right without re-registering.

1. ON the credential detail page, a **single tap** on the icon chip SHALL start one manual refresh for that passkey. No long press, no double tap, no pull-to-refresh, and no new button, table row or top-bar action SHALL be added.
2. THE chip SHALL carry a **refresh glyph badge** in its bottom-end corner, visible in the **idle** state, so that the affordance is marked. "Single tap" names the gesture, not an unmarked control (M3).
3. THE chip SHALL keep its current size, position, drawing and fallback behaviour: the favicon at the full chip size, unclipped, with the dark-theme disc behind it, and the KeltKey chip where there is no icon (G1d-D19–D21, G1d-R2.4, G1d-R2.5). Only the badge, the spinner and the prohibition sign are added on top.
4. THE tappable chip SHALL have a touch target of at least 48 dp and a real content description from `strings.xml`. It SHALL NOT stay decorative while it is a control. *[design: R5.3's alignment rule applies]*
5. THE refresh badge and the tap SHALL exist on the **detail page only**. List rows SHALL NOT gain a badge, a tap target on the chip, or a spinner (R5).
6. ALL display strings SHALL live in `res/values/strings.xml`. No inline literal SHALL be added.

### Requirement 2: What a refresh does, and what it never does (M1, M7)

**User Story:** As a user, I want the refresh to be the one deliberate step that catches temporary failures, server-side fixes and changed icons alike.

1. A refresh SHALL run the **existing** fetch for the passkey's stored `rp_id`: the same sources in the same order, the same HTTPS rules, the same redirect limit, the same size caps, the same time budget and the same decoder (G1d-R5, G1d-R6). None of them SHALL change.
2. ON a `Found` outcome the fetched PNG SHALL replace the stored icon, through the existing single-column `UPDATE` (`setIcon`), and the list row and the detail header SHALL show the new icon without an app restart.
3. ON **any** outcome other than `Found` — `NotFound`, an exception, or a refresh that never completes — the stored icon SHALL be left **exactly** as it was. A refresh SHALL NEVER clear, blank or replace a stored icon with the KeltKey chip (M7).
4. IF the passkey's row no longer exists when the fetch finishes, THE result SHALL be discarded, as it is on the registration path (G1d-R4.4).
5. THERE SHALL be **no** automatic retry, anywhere: not after a failed refresh, not at app start, not when the list or the detail page opens, not on regaining connectivity, and not on a schedule. The manual tap is the only new entry point (M1).
6. WHILE a refresh for a credential is in flight, a further tap on that chip SHALL be ignored (M4). Refreshes of **different** passkeys MAY run at the same time and SHALL NOT affect each other's sources, budget or result (G1d-R5.6).
7. A refresh SHALL NEVER affect a registration, a sign-in, or any stored field other than `icon`.

### Requirement 3: Feedback is the spinner and nothing else (M4, M5, M6)

**User Story:** As a user, I do not want to be bothered with error messages about a picture.

1. WHILE a refresh is in flight, THE chip's content SHALL be replaced by a **spinner** sized to the chip. The badge SHALL NOT be shown at the same time as the spinner.
2. WHEN the refresh ends, THE spinner SHALL stop and the chip SHALL return to showing the stored icon — the new one on success, the unchanged one otherwise.
3. THERE SHALL be **no** snackbar, toast, dialog, inline text, icon-state change or any other user-facing report of the outcome (M5). Offline and a server-side failure SHALL be indistinguishable to the user, deliberately.
4. THE spinner SHALL be **visible** for at least a minimum duration even when the attempt completes almost instantly, so that "the spinner stopped" is real feedback and a failed tap cannot be mistaken for a missed tap (M6). *[design: the chosen value and its justification]*
5. THE outcome SHALL be reported **only** through `Log`, exactly as `FaviconService` already reports the registration-path fetch: hosts only, never paths or queries, `TAG = "KeltKey"`. Logcat is the only diagnosis path. *[design: the manual path is distinguishable in logcat]*
6. A refresh SHALL NOT be cancellable by the user; the existing 30 s budget bounds it (G1d-T16).

### Requirement 4: Broken passkeys are excluded, and carry a prohibition sign (M8, M9, M10)

**User Story:** As a user, I want a dead passkey to look dead at a glance, and I do not want to be offered a refresh that cannot help it.

1. WHERE `item.hasKey == false`, THE detail page's icon chip SHALL NOT be tappable and SHALL NOT carry the refresh badge. No refresh SHALL be startable for it (M8).
2. A broken passkey's chip SHALL carry a **prohibition sign** — a red circle with a diagonal bar — drawn over the chip, in **both** the list row and the detail header (M10).
3. THE prohibition sign is a **broken-state cue**, not a statement about the refresh control. Its purpose is to be **louder** than the strike-through on the display name (M10). *[design: the treatment, judged against that criterion at list-row size, in both themes, over a favicon and over the KeltKey chip]*
4. THE sign SHALL be driven by the data (`!item.hasKey`), not by which screen hosts the header, and SHALL render identically in both hosts. The refresh badge, by contrast, is driven by the host and stays detail-only. The two SHALL be separate mechanisms. *[design]*
5. THE sign SHALL be **decorative and non-interactive**: it SHALL NOT intercept the list row's tap (which opens the detail page), SHALL NOT add a focusable node, and SHALL NOT be announced. Broken is already announced as "*name*, broken" through `nameA11y`; no second announcement of the same fact SHALL be added (M10 made it a **visual** cue for a fact that is already spoken). *[design: §7.6]*
6. ITS colour SHALL come from the Material 3 scheme (`colorScheme.error`), so it is tone-correct in the light and the dark theme. A literal red SHALL NOT be used, and `res/values/colors.xml` SHALL NOT be touched: it is generator-owned (G1b-D10).
7. THE existing broken cues SHALL be **retained**: the struck-through display name, the `broken_pill` in `errorContainer` colours on the detail page, and the a11y words. The prohibition sign is a **supplement**, not a replacement, so a broken passkey carries four cues. This is settled (M11), and the retained strike-through SHALL NOT be treated as a defect.
8. THE single-place invariant that passkey-list-polish's `brokenCue()` KDoc asserts (`G1b-M9`, `G1b-D21` — not `G1d-D21`, which is the dark-theme disc of R1.3) is **feature-local to that spec and is not binding here** (M9). This spec states where broken presentation lives instead, and the code comment that asserts the old invariant SHALL be corrected rather than left standing as a false claim. The earlier spec folders SHALL NOT be edited.

### Requirement 5: List rows keep their settled design (G1b, M10)

**User Story:** As a user, I want my list to look exactly as it does today, apart from broken passkeys becoming obvious.

1. A list row SHALL gain **exactly one** visible change: the prohibition sign on a broken passkey's chip (R4.2). No badge, no spinner, no refresh gesture, and no change to the two-line layout, the chevron, the sort order, the search field or the row's tap behaviour.
2. THE whole padded row SHALL remain the touch target that opens the detail page (G1b-M12), for broken and healthy passkeys alike.
3. THE shared two-line header SHALL remain the **only** copy, used by the list row and the detail header (G1b-M4). The two hosts SHALL differ only through a parameter, following the existing `HeaderTrailing` precedent. *[design]* THE header's own geometry — chip size, gap, line heights — SHALL stay as it is in the list row; where the detail page needs a wider icon column for its 48 dp touch target, the detail card's content indent SHALL be derived from the same value so that the pills and the property table stay aligned with the header text (G1b-R4.7). **For the detail card only, this supersedes `G1b-R4.7`'s** *"width equals the combined height of the two header lines"*: the width becomes `max(that, 48.dp)` and the card's indent follows it, so R4.7's alignment requirement is preserved. The list row keeps R4.7's width exactly (`IconAction.None`). The earlier spec folder SHALL NOT be edited. THE resulting ~4 dp indent shift on the detail card is **accepted** (M12) and SHALL NOT be treated as a defect; what device check 48 judges is the **alignment**, not the shift.

### Requirement 6: Correctness of the refresh path (M1, M4)

**User Story:** As a user, I want the button to tell the truth: if I tap it, the phone really asks the site again.

1. THE design SHALL establish, with quoted code as evidence, whether anything in the fetch path **caches**, such that a refresh could return stale bytes. If it does, the manual path SHALL bypass it. *[design: the finding is a numbered technical decision]*
2. THE in-flight state SHALL be held per credential id, keyed so that it survives rotation and a trip back to the list, rather than living in the composable. *[design]*
3. A refresh that outlives the screen that started it SHALL NOT lose a successfully fetched icon: the write SHALL still happen, and the icon SHALL appear when the passkey is next shown. *[design]*
4. NO new dependency, no Room schema change, no `versionCode` change, and no change to the system passkey picker SHALL be introduced.

### Requirement 7: Verification

1. LOGIC that does not need Android SHALL have JVM unit tests (JUnit 4, as the repo does today). The minimum-spin arithmetic is such logic.
2. BEHAVIOUR that only a device can show — the badge, the spinner, the minimum spin, the touch target, the prohibition sign's loudness, the themes and TalkBack — SHALL be verified by maintainer-run checks in [device-test.md](device-test.md) and listed in README's *Maintainer-verified checks*. A device test is genuinely needed: this is a visual and interaction change, and the repo has **no** instrumented tests and no Compose UI test dependency.
3. `./gradlew assembleDebug testDebugUnitTest lintDebug` SHALL pass, as CI runs it.
4. THE gate SHALL be run, not deferred: the Android SDK is installed and the build works in this sandbox ([build environment](../../steering/keltkey-build-env.md)). Library questions that a compile or an artifact inspection can settle SHALL be settled, with their evidence, rather than left as assumptions; only what needs a *measurement* or a *device* SHALL remain an assumption, and each such item SHALL name the device check that judges it (design §13).

## Acceptance criteria

1. On the detail page of a **healthy** passkey, the icon chip shows a refresh glyph badge in its bottom-end corner in the idle state, in both the light and the dark theme, over a real favicon and over the KeltKey fallback chip (device check 44).
2. A single tap on that chip replaces the chip's content with a spinner; no snackbar, toast, dialog or text appears at any point of the refresh, whatever its outcome (device checks 45, 46, 47).
3. With the device in aeroplane mode, a tap still produces a **visibly** spinning spinner before the chip returns — the attempt fails in tens of milliseconds, and the minimum spin makes it perceptible — and the previously stored icon is **unchanged** afterwards (device check 46).
4. A site whose icon has changed shows the new icon in the detail header **and** in the list row after one refresh, with no app restart (device check 45).
5. A failed refresh never clears an existing icon: after a failed refresh the chip still shows the icon it showed before, and logcat shows the `NotFound` line (device check 46). In code, no API exists that can clear `icon`: `CredentialDao` has only `updateIcon(id, png: ByteArray)` and the `NotFound` branch performs no write (code review).
6. The chip's touch target is at least 48 dp at the default font scale, and the detail card's pills and property table stay aligned with the header text at the default **and** at the largest font scale (device check 48).
7. On a **broken** passkey, the detail page's chip is inert — a tap does nothing, nothing spins, no log line appears — and it shows the prohibition sign instead of the refresh badge (device check 49).
8. A broken passkey's list row shows the prohibition sign over its chip, in both themes, over a favicon and over the KeltKey chip, and the sign is louder than the strike-through at list-row size; tapping anywhere on that row — the chip included — still opens the detail page (device check 49).
9. The prohibition sign's colour comes from `colorScheme.error`; `res/values/colors.xml` has an empty diff, and no literal colour value is added in Kotlin (diff review).
10. With TalkBack on, the detail page's chip is announced as a button with its own content description, the name row still announces "*name*, attested"/"*name*, broken" as one merged element, the list row still announces as one actionable element, and neither the badge nor the prohibition sign is announced (device check 51).
11. Two refreshes of two different passkeys can run at once, and each one's spinner stops on its own; a second tap on a chip whose refresh is in flight is ignored and starts no second fetch: logcat shows exactly one attempt block per **burst** of taps, and an ignored tap logs nothing at all (device check 47).
12. A refresh survives rotation and a trip back to the list: the spinner is still showing when the detail page is reopened while the fetch runs, and the fetched icon still appears if the screen is left during the fetch (device check 47).
13. The minimum-spin arithmetic is unit-tested: zero elapsed gives the full minimum, an elapsed time above the minimum gives zero, and a negative elapsed time (clock jitter) gives the full minimum — never more than the minimum and never a negative result, because a backwards clock must not shorten the spin (unit test).
14. `rp_id`, the fetch sources, order, redirect limit, caps, budget, decoder and the picker are unchanged: `favicon/UrlPolicy.kt`, `IconLinks.kt`, `IconScaling.kt`, `ReadAtMost.kt`, `FaviconFetcher.kt`, `BitmapIconDecoder.kt`, `UrlConnectionHttpsGetter.kt`, `provider/*` and `app/schemas/**` have an empty diff, and `versionCode` is unchanged (diff review).
15. No new dependency: `gradle/libs.versions.toml` and `app/build.gradle.kts` have an empty diff. In particular `material-icons-extended` is **not** added (diff review).
16. Every new string resource lives in `res/values/strings.xml` and is referenced in the same change, so `lintDebug` reports no `UnusedResources` (CI).
17. `./gradlew assembleDebug testDebugUnitTest lintDebug` passes with 0 lint errors and no new warnings beyond those recorded (CI).
18. The four spec files are the only files under `.kiro/specs/favicon-manual-refresh/`, and `.kiro/specs/favicon-display-name/` and `.kiro/specs/passkey-list-polish/` have an empty diff (diff review).

## Assumptions

- **The rpId is the fetch's starting point**, unchanged from G1d. A refresh of a passkey whose site has since moved to a different domain cannot succeed; that is out of scope.
- **The chip is ~44 dp at the default font scale.** `headerIconSize()` is `titleMedium.lineHeight + bodyMedium.lineHeight`, and `KeltKeyTheme` overrides no typography, so this figure is **derived from the Material 3 default type scale, not measured**. A working build does not yield the composed dp, and the project has no instrumented or Compose UI tests to measure it with, so this stays an assumption: **device check 48 is its judge**. It is the premise for needing a widened touch target; at large font scales the chip is already above 48 dp and nothing is widened. The design is correct either way, because the column width is a `max`.
- **The detail header's row is already at least 48 dp tall**, because its trailing pencil is an `IconButton`, which reserves a 48 dp target. On that premise the widened icon column changes no height and the chip keeps its exact position, so the only layout change on the detail page is the 4 dp text indent. **Not measured**; if it is false the detail header's row grows by up to 4 dp, which device check 44 allows explicitly (design §13 item 9).
- **The glyphs are verified, not assumed.** `Icons.Filled.Refresh` is present in the resolved `material-icons-core` artifact, and that set contains **no** prohibition glyph, which is why the sign is drawn (design §13.1 V1, V2). Neither needs a new dependency.
- **Caches outside the app are not controllable.** An origin server, a CDN or a transparent proxy may still answer a refresh with bytes older than the site's current icon. No cache-directive request header is added (that would be a behaviour change beyond this spec).
- **One test device.** Checks are run on the maintainer's Pixel 7 with the debug build; "broken" rows are produced as the G1b device test describes.

## Out of scope

- Any automatic retry, re-fetch or refresh: at app start, on list open, on connectivity change, on a schedule, or after a failure (M1).
- Any refresh affordance in the list row, in the search results, or in the system passkey picker; any new button, menu item, table row, top-bar action, swipe or pull-to-refresh gesture (M2).
- Any user-facing outcome report: snackbar, toast, dialog, inline error, retry prompt or per-attempt detail (M5).
- Letting the user pick, crop, replace or **clear** an icon by hand; an icon history; a "no icon" choice.
- Changing the fetch itself: sources, order, ranking, the HTTPS and host policy, the redirect limit, the size caps, the 30 s budget, the decoder, the stored 128×128 PNG limit, the User-Agent, or adding a `Cache-Control`/`If-None-Match` request header.
- Refreshing many passkeys at once, a "refresh all" action, or refreshing from the list.
- A Room migration, a schema change, a `versionCode` bump, a new dependency, instrumented or Compose UI tests.
- Changing the delete path, the rename dialog, the pills, the property table, the sort order or the search field.
- Removing or changing any existing broken-state cue. All of them stay, by decision (R4.7, M11); the overlay is added alongside them.
