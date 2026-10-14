# Manual favicon refresh: real-device checklist

These are the manual checks for the manual icon refresh and the broken-passkey prohibition sign that cannot run in CI ([requirements](requirements.md) R7.2, [design](design.md) §12). They are README maintainer checks **44–51**. The maintainer runs them on a Pixel 7 with the debug build `net.keltsch.keltkey.dev`.

*Run on the Pixel test device with the debug build on 2026-10-14. **The device test is not complete:** seven of the eight checks were run and all seven pass (44–50); check 51 (TalkBack) was **not run**. Check 49 passed both on a build whose sign still had a translucent red backdrop and, after the backdrop was removed, on the ring-and-bar-only sign. Nothing deviated from an *Expected* line, so this test records **no defect in this PR**. See [Findings](#findings).*

**Why a device is needed.** Every part of this feature is visual or gestural: a badge, a spinner, a minimum spin that is about perception, a 48 dp touch target, a prohibition sign whose whole purpose is to be *loud*, two themes, two font scales and TalkBack. The repository has **no** instrumented tests and no Compose UI-test dependency, and adding one would be a new dependency (AC 15). The only logic that a JVM test covers is the minimum-spin arithmetic (`MinSpinTest`). The build itself **does** run and is part of the implementer's gate, and the library questions it can answer are already answered with evidence ([design §13.1](design.md#131-settled-here-by-evidence)) — so what is left for these checks is genuinely only what a phone can show. The one measurement nobody could make without a device is the **≈44 dp chip size** behind check 48 ([design §13.2](design.md#132-still-to-confirm--at-build-time-or-on-the-device) item 2).

**No prerequisite.** There is no schema change, no migration and no `versionCode` change (AC 14): install this build over the previous one as usual. Keep the passkeys you already have — several of the checks need a passkey that **has** an icon and one that does **not**.

**Logcat.** Keep `adb logcat -s KeltKey AndroidRuntime` running. A manual refresh produces exactly **one** of these lines per refresh that actually starts, prefixed `Favicon refresh` — the registration path keeps the bare `Favicon` prefix, so the two paths are tellable apart (design T4):

```
KeltKey  I  Favicon refresh: <rpId> from <FAVICON_ICO|HTML_LINK|REGISTRABLE_ICO>, <w>x<h>, <n> B
KeltKey  I  Favicon refresh: none for <rpId>: <SOURCE>@<host>: <reason>, <SOURCE>@<host>: <reason>, …
KeltKey  I  Favicon refresh: <id8> gone; icon for <rpId> discarded
KeltKey  W  Favicon refresh: fetch for <rpId> failed      (followed by a stack trace)
```

How to read them:
- The lines name **hosts only**, never paths or queries, exactly as the registration path does.
- `<w>x<h>` is the **stored** size: never more than 128 on either side.
- A `W … failed` line is unexpected; record it verbatim under *Findings*.
- A tap that is **ignored** (a refresh of that passkey is already in flight) logs **nothing at all**. That is deliberate (design §9, AC 11): one *started* refresh, one block of lines — so a burst of taps on a spinning chip produces one block, not one per tap.
- A tap on a **broken** passkey logs nothing either, because there is no control to tap (M8).

**General rule for every check below:** any deviation from an *Expected* line is a **defect in this PR**. Leave the check ⬜, record the deviation under *Findings*, and fix it before merging. These are explicitly **not** defects, because they are settled decisions:

- **No feedback beyond the spinner.** No snackbar, toast, dialog or text appears for any outcome, success or failure (M5). Offline and a server-side 403 look identical to the user, on purpose.
- **A refresh that finds nothing changes nothing.** The old icon stays; it is never blanked to the KeltKey chip (M7).
- **A spinner that runs for up to ~30 s** on a site that times out, with no way to cancel it (R3.6; the existing 30 s budget bounds it).
- **An icon that is still the old one** after a successful-looking refresh, where the site's own server or CDN serves a cached favicon. The app adds no cache-busting header (design T1); record it as an observation.
- **A ~4 dp wider text indent on the detail page** than before, while the chip itself is unmoved and the list row is untouched (design §7.2). At the largest font scale even that disappears, because the chip is then already wider than 48 dp. This is **settled** (M12) — a deliberate consequence of the 48 dp touch target, not a defect and not a judgement this test asks for. What check 48 does judge is whether anything is **misaligned**.
- **The strike-through still on a broken name**, and the *Broken* pill still on the detail page, next to the new prohibition sign. All of them stay, by decision (M11): a broken passkey carries four cues on purpose.

## Checks

- [x] **44. The refresh badge** (R1.2, R1.3, AC 1). Open the detail page of a passkey that **has** a favicon, then of one that shows the **KeltKey** chip. Repeat both in the **dark** theme (*Settings › Display › Dark theme*).
  - Expected: a small refresh glyph (≈16 dp) sits in the **bottom-end corner** of the chip, on a disc in the card's own colour, in all four combinations. It is clearly visible over a light favicon, over a dark one and over the KeltKey chip. The chip itself is unchanged from before this build: same size, **same position** — the widened 48 dp icon column grows towards the row's end and bottom, and the chip is pinned at its top-start (design §7.2) — favicon at full size and unclipped, no disc in the light theme and a disc in the name's text colour in the dark theme. The list rows show **no** badge. Compare the detail page against a screenshot of the previous build if you can: apart from the body text and table starting ~4 dp further in, nothing should have moved.
  - **Passes** if all of that holds.
  - **Defined outcomes on failure:** no badge at all → a defect (M3: the affordance is marked). A badge in a list row → a defect (R1.5). The **existing** dark-theme disc behind the favicon looking different from the previous build — another colour, another inset, or present in the light theme / absent in the dark one → a defect: this spec adds the badge's own disc and changes `CredentialIconChip`'s disc in no way (`G1d-D21`; design §7.3, §10). A badge that disappears over a particular favicon → a defect of the **badge's** disc colour (design §7.3); a badge whose *edge* is merely hard to make out over a busy favicon is **not** a defect — record it, and §7.3's one-line remedy is a 1 dp `outlineVariant` rim. The chip moved sideways or down **by ~2 dp**, i.e. it looks centred in the icon column → a defect: the outer `Box` was given `Alignment.Center` instead of `Alignment.TopStart` (design §7.2). The chip resized or became clipped → a defect (R1.3, G1d-D19). The **header row** ~4 dp taller than in the previous build, with the chip still at the top-start and nothing misaligned → **not a defect**: design §13 item 9's premise (the pencil's `IconButton` already reserves 48 dp) did not hold; record it and say whether you accept it. A glyph that is not a refresh symbol → a defect: `Icons.Filled.Refresh` is verified present in `material-icons-core` (design §13.1 V1), so there is no fallback glyph to account for.
  - **Result (2026-10-14): passed.** The maintainer reports "all good".

- [x] **45. A refresh that finds a new icon** (R2.1, R2.2, AC 4). Pick a passkey whose site icon you can see is wrong or outdated — or make one: register on a site, then let it serve a different icon, or register while its icon fetch fails (check 46's method) and refresh once you are online. Tap the chip, online, and watch logcat.
  - Expected: the chip's content becomes a spinner, logcat shows one `Favicon refresh: <rpId> from <SOURCE>, <w>x<h>, <n> B` line, and when the spinner stops the chip shows the **new** icon. Going back to the list shows the new icon in the **row** as well, with no app restart. No snackbar, toast, dialog or text appears at any point.
  - **Passes** if all of that holds.
  - **Defined outcomes on failure:** the icon changing only on the detail page and not in the list → a defect (the Room flow should carry it to both). Needing an app restart → a defect. Any user-visible message → a defect (M5). A stored size above 128 on either side → a defect. The same old icon with a `from …` line that reports a new byte count → **not a defect**: an upstream cache; record it as an observation. The new icon appearing a **moment after** the spinner stops, rather than in the same instant → **not a defect**: the spinner's end and the icon's arrival are independent by design (§6.2), and what this check requires is that the new icon appears without an app restart.
  - **Result (2026-10-14): passed.** The maintainer reports "all good", with this log:

    ```
    10-14 22:38:03.770   739 18304 I KeltKey : Favicon refresh: webauthn.io from HTML_LINK, 128x128, 8539 B
    ```

    One `Favicon refresh:` line, from `HTML_LINK`, stored at 128×128. See [Findings](#the-refreshed-icon-came-from-html_link-check-45).

- [x] **46. The minimum visible spin, and a failure that changes nothing** (R2.3, R3.1–R3.4, AC 2, AC 3, AC 5). Pick a passkey that **has** an icon. Turn on **aeroplane mode** — this is the QR-code-mode case, where the phone has no connectivity at all — then tap the chip. Repeat the tap two or three times to judge the feel. Then leave aeroplane mode.
  - Expected: every tap produces a spinner that is **clearly visible as spinning** before the chip returns, even though the attempt fails in tens of milliseconds (the 450 ms minimum spin). It never looks as if the tap had missed. Logcat shows one `Favicon refresh: none for <rpId>: …` line per tap **that actually starts a refresh** — let the spinner stop before tapping again; a tap during the spin is ignored and logs nothing (AC 11) — naming an `UnknownHostException` (or similar) per source and **hosts only**. Afterwards the chip shows the **same icon as before**, in the detail header and in the list row. No message of any kind appears.
  - **Passes** if all of that holds.
  - **Defined outcomes on failure:** a flash too short to perceive, or no perceptible spinner → the minimum spin is not working; a defect (M6). The icon gone, blank, or replaced by the KeltKey chip → a defect, and the one M7 exists to prevent — record it and stop. Any error message → a defect (M5). A spinner that never stops → a defect. A `W … failed` line instead of the `none for …` line → record it verbatim: an exception escaped where an outcome was expected. **Fewer log lines than taps, because you tapped again while the spinner was still running → not a defect**; that is the ignore-further-taps state (M4), and check 47 tests it on purpose.
  - **Also judge the duration.** If 450 ms feels too short to register, or long enough to feel sluggish, say which: the value is one constant in one file (`MIN_SPIN_MS`), and the acceptable band is 400–500 ms.
  - **Result (2026-10-14): passed.** The maintainer reports "all good", with this log:

    ```
    10-14 22:39:15.910   739 18638 I KeltKey : Favicon refresh: none for webauthn.io: FAVICON_ICO@webauthn.io: UnknownHostException, HTML_LINK@webauthn.io: UnknownHostException
    ```

    Hosts only, an `UnknownHostException` per source, and the icon unchanged. See [Findings](#offline-refresh-fails-with-unknownhostexception-and-keeps-the-icon-check-46).

- [x] **47. In-flight behaviour: further taps, rotation, leaving the screen, two at once** (R2.6, R6.2, R6.3, AC 11, AC 12). Use a site that takes a moment (a slow or timing-out site is ideal; otherwise tap and act fast).
  - Expected:
    - while the spinner runs, further taps on the chip do **nothing**: no second spinner, and logcat shows **one** attempt block for the whole burst, not one per tap;
    - **rotating** the phone while the spinner runs keeps the spinner running, and the outcome still arrives;
    - pressing **back** to the list while the spinner runs shows a normal list row with **no** spinner and no badge; reopening the detail page shows the spinner again if the fetch is still running, and the new icon if it has finished;
    - refreshing passkey A, going back, then opening passkey B and refreshing it too, keeps **both** fetches running: returning to A shows A's chip still spinning if its fetch is still running, and the two outcomes produce **two independent log blocks**. (You never see two spinners at once — only one detail screen exists at a time, and a list row shows no spinner by R5.1 — so judge this by the two chips in turn and by logcat.)
    - leaving KeltKey entirely (home button) while a fetch runs and returning later shows the fetched icon.
  - **Passes** if all of that holds.
  - **Defined outcomes on failure:** two attempt blocks from one burst of taps → the re-entrancy guard is broken; a defect (R2.6). The spinner lost on rotation → the state is in the composable instead of the ViewModel; a defect (R6.2). A spinner appearing in a **list row** → a defect (R5.1). A successful fetch whose icon never appears after leaving the screen → a defect (R6.3). A fetch lost because the app was force-stopped or the process was killed → **not a defect**: tap again (M1).
  - **Result (2026-10-14): passed.** The maintainer reports "all good".

- [x] **48. Touch target, alignment and font scale** (R1.4, R5.3, AC 6). On the detail page of a healthy passkey, tap the chip near each of its edges and corners. Then set *Settings › Display › Display size and text › Font size* to the **largest** value and look at the detail page and the list again. Return to the default afterwards.
  - Expected: a tap anywhere on the chip, including near its edges and corners, starts the refresh — the target is a full 48 dp square, so it extends ~4 dp past the chip's **end** and **bottom** edges (not its start or top, where the chip is pinned to the column; design §7.2). At **both** font scales, the detail card's pills and the property table still start exactly under the header's **name**, the two header lines are intact, nothing is clipped or wrapped oddly, and the badge grows with the chip. The list rows look exactly as they did before this build at both scales.
  - **Passes** if all of that holds.
  - **Defined outcomes on failure:** taps near an edge missing → the target is too small; a defect. Pills or table rows no longer aligned with the name → a defect (R5.3: the indent must follow the icon column). The badge overflowing the chip or the row → a defect. A list row's geometry changed from before → a defect (R5.1). The detail page's text sitting ~4 dp further right than in the previous build, with everything still aligned → **not a defect, and not a question**: it is settled (M12). What this check judges is the **alignment**, not the shift.
  - **Result (2026-10-14): passed.** The maintainer reports "all good".

- [x] **49. The broken passkey: inert chip, and a prohibition sign that is loud** (R4.1–R4.6, AC 7, AC 8). Produce a broken row as in the [passkey-list polish device test](../passkey-list-polish/device-test.md) (*How to produce a broken row on purpose*, in a secondary Android user). Make **two** if you can: one with a favicon and one showing the KeltKey chip. Look at the list, then at each detail page, in the **light** and the **dark** theme.
  - Expected:
    - in the **list row**, a red circle with a diagonal bar is drawn over the chip, in both themes;
    - **the sign is the ring and the bar only, and the same over both chip kinds** (design §7.4): over a **favicon** and over the **KeltKey** chip, the chip itself looks as it does on a healthy passkey — nothing tints or dims it — and nothing is drawn on the card outside the chip. Look at both specifically;
    - it is **louder** than the struck-through name: a broken row is recognisable at a glance, from across the list, without reading;
    - tapping **anywhere** on that row — the chip included — still opens the detail page;
    - on the **detail page** the same sign is on the chip, there is **no** refresh badge, and tapping the chip does **nothing**: nothing spins and logcat stays silent;
    - the other broken cues are unchanged: the name struck through, the red *Broken* pill on the detail page, no security-level pill, the top-bar title not struck through;
    - a healthy passkey shows no sign anywhere.
  - **Passes** if all of that holds.
  - **Defined outcomes on failure:** the chip's tap being swallowed so the row no longer opens → a defect (R4.5: the overlay must be non-interactive). A refresh starting on a broken passkey → a defect (M8). The sign missing in the list → a defect (M10). A tint over the chip, or error-coloured corners or patches on the card around it → a defect: the sign is the ring and the bar only (design §7.4). A sign that is hard to see over a busy favicon, or weak in one theme → a defect of the treatment; record which theme and which icon, as the stroke width is a single constant (design §7.4). A sign no louder than the strike-through → a defect against M10's own purpose; say what would be louder. The strike-through and the *Broken* pill still present → **not a defect**; they are retained by decision (M11).
  - **Result (2026-10-14): passed, on the earlier build.** The maintainer reports that it "holds true": the sign reads louder than the strike-through. That build still drew a translucent red backdrop behind the ring and the bar; the maintainer judged it not needed, and it was removed afterwards (design §7.4). See [Findings](#the-signs-translucent-backdrop-was-removed-check-49).
  - **Re-check of the ring-and-bar-only sign (2026-10-14): passed.** The maintainer reports "all good".

- [x] **50. The registration path is unchanged** (R2.5, R2.7, AC 14). Register a new passkey on any site, online, and watch logcat. Then register one in aeroplane mode as the [site-icon device test](../favicon-display-name/device-test.md) check 39 describes.
  - Expected: registration is as fast as before, with no extra wait and no new prompt; logcat shows the familiar `Favicon: …` line — the bare prefix, **not** `Favicon refresh:` — and the offline registration shows `Favicon: none for <rpId>: …` within a few seconds. No automatic retry follows: no second `Favicon` or `Favicon refresh` line appears later, on reopening the list, on reopening the detail page, or on leaving aeroplane mode.
  - **Passes** if all of that holds.
  - **Defined outcomes on failure:** a `Favicon refresh:` line appearing without a tap → something retries automatically; a defect, and the thing M1 exists to prevent. A slower registration → a defect. A second attempt after connectivity returns → a defect (R2.5).
  - **Result (2026-10-14): passed.** The maintainer reports "all good".

- [ ] **51. TalkBack on the tappable chip** (R1.4, R4.5, AC 10). Turn TalkBack on (*Settings › Accessibility › TalkBack*). Explore a list row, then the detail page of a healthy passkey, then of a broken one.
  - Expected:
    - in the **list row** nothing changed: the row is announced as **one** actionable element with the site, the account and "Open details"; the chip stays silent; `🪪` reads as "attested"; a broken row is announced as broken in words; the prohibition sign adds **no** announcement;
    - on the **detail page** the chip is a focusable **button** announced as "Refresh site icon"; activating it starts the refresh, and while the refresh runs it announces as "Refreshing site icon" (and as disabled);
    - the name row still announces "*name*, attested" / "*name*, broken" / both as one merged element, exactly as before — the new button neither swallows it nor is swallowed by it;
    - on a **broken** passkey's detail page the chip is **not** focusable and has no announcement; "broken" is still said once, on the name row;
    - the pencil still reads "Edit name".
  - **Passes** if all of that holds.
  - **Defined outcomes on failure:** the chip announced without a label, or as an image → a defect (R1.4). "broken" announced twice, or the prohibition sign announced at all → a defect (R4.5, design §7.6). The name row's merged announcement changed or split → a defect (design §7.6). The list row's chip becoming focusable → a defect (R5.1). A broken chip announced as a button → a defect (M8).
  - **Result:** ⬜ *Not run yet.*

## Findings

Every finding below is an **observation, not a defect in this PR**. Nothing deviated from an *Expected* line.

### The refreshed icon came from `HTML_LINK` (check 45)

For **webauthn.io** the manual refresh stored the icon from the page's `<link rel="icon">` (`HTML_LINK`), at 128×128 and 8539 bytes, so the stored size is at the cap and not above it. The log line carries the `Favicon refresh` prefix, so it is tellable apart from the registration path's bare `Favicon` lines.

### Offline refresh fails with `UnknownHostException` and keeps the icon (check 46)

In aeroplane mode the refresh logged `none for webauthn.io` with an `UnknownHostException` for both sources, `FAVICON_ICO` and `HTML_LINK`, and the chip kept the icon it showed before. Step 3 (`REGISTRABLE_ICO`) is correctly absent: webauthn.io's registrable domain equals the rpId.

### The sign's translucent backdrop was removed (check 49)

The build check 49 ran on drew a translucent red backdrop over the chip behind the ring and the bar. The maintainer found the sign louder than the strike-through, and judged the backdrop not needed, so it was removed: the sign is now the ring and the bar only (design §7.4). This is a maintainer decision, not a defect. The re-check on the ring-and-bar-only sign passed the same day.
