# Goal 1d: real-device checklist (site icon, stored and editable display name)

These are the manual checks for the site icon and the stored, editable display name that cannot run in CI ([requirements](requirements.md), [design](design.md) §10, §11, T18). They are README maintainer checks **37–43**. The maintainer runs them on a Pixel 7 with the debug build `net.keltsch.keltkey.dev`.

*Run on the Pixel test device with the debug build on 2026-10-13. **The device test is complete: all seven checks pass.** The tally is **seven of seven passed**. Nothing deviated from an *Expected* line, so this test records **no defect in this PR**. The platform decodes **ICO** files (check 38), so §6.7's `IcoDirectory` contingency is **not needed**. See [Findings](#findings). Check 40 was **re-run the same day** for the full-size favicon chip of design D19–D21 (PR #19), and passed.*

**Why a device is needed.** A JVM test cannot exercise the platform ICO decoder (T1), the real network fetch with its per-site WAF behaviour, the Compose rendering of the icon chip, or the dialog's keyboard, focus and rotation behaviour. The rules behind them — name validation, link extraction, URL policy, source order, size caps, time budget and scaling — are unit-tested (design §10).

**Prerequisite: uninstall the earlier KeltKey build.** This change redefines database schema version 1 in place: it adds `display_name` and `icon` with no version bump and no migration (D17, design §4.3).

1. Delete the passkeys of the earlier build at their sites.
2. Uninstall the earlier build: `adb uninstall net.keltsch.keltkey.dev`, or uninstall it on the phone. This also removes its database and Keystore keys.
3. Side-load this build.

**Symptom of skipping step 2:** installing over the old build (`adb install -r`) makes KeltKey crash at the first database access with `Room cannot verify the data integrity`. That crash is deliberately not caught (design §4.3) and is **not** a defect of this PR.

**Logcat.** Keep `adb logcat -s KeltKey AndroidRuntime` running. Each registration still logs its `Authenticator: registered <id8> for <rpId> …` line, and a few seconds later exactly **one** favicon line:

```
KeltKey  I  Favicon: <rpId> from <FAVICON_ICO|HTML_LINK|REGISTRABLE_ICO>, <w>x<h>, <n> B
KeltKey  I  Favicon: none for <rpId>: <SOURCE>@<host>: <reason>, <SOURCE>@<host>: <reason>, …
KeltKey  I  Favicon: <id8> gone; icon for <rpId> discarded
KeltKey  W  Favicon: fetch for <rpId> failed      (followed by a stack trace)
```

How to read them:
- `FAVICON_ICO` is source 1 (`https://<rpId>/favicon.ico`), `HTML_LINK` is source 2 (an icon linked from `https://<rpId>/`), `REGISTRABLE_ICO` is source 3 (`https://<registrable domain>/favicon.ico`) (D10).
- `<w>x<h>` is the **stored** size: never more than 128 on either side (D12).
- The lines name **hosts only**, never paths or queries.
- A `W … failed` line or a `W … could not start favicon fetch` line is unexpected; record it verbatim under *Findings*.
- A rename logs nothing unless it fails; the typed text is never logged.

**Expected sources per site** (design §6.9; measured from the sandbox, the maintainer's phone may differ):

| rpId | Expected line |
|---|---|
| amazon.de, github.com, google.com, www.paypal.com | `from FAVICON_ICO` |
| godaddy.com | `from FAVICON_ICO` (after a cross-site redirect to img6.wsimg.com) |
| accounts.bahn.de | `from REGISTRABLE_ICO` (bahn.de) |
| account.rewe.de | `from REGISTRABLE_ICO` (rewe.de) |
| login.microsoft.com | `from HTML_LINK` (icon on `aadcdn.msftauth.net` **or** `aadcdn.msauth.net` — Microsoft rotates between them), **or** `from REGISTRABLE_ICO` (microsoft.com) — both are correct, because the icon link sits at ≈57 KB of the 64 KB HTML read |
| webauthn.io | `from HTML_LINK`, 128x128 |
| oraclecloud.com | `from HTML_LINK` expected, but **record whatever happens**: the outcome is user-agent dependent (T2) |

**General rule for every check below:** any deviation from an *Expected* line is a **defect in this PR**. Leave the check ⬜, record the deviation under *Findings*, and fix it before merging. Do not add a backlog item. These are explicitly **not** defects, because they are settled decisions:

- **No icon for a site** whose every source fails on the phone (for example a 403 from a WAF on all three), as long as the row shows the KeltKey chip and no error appears. One attempt, no retry, is D9.
- **No icon after killing KeltKey** within seconds of a registration: a process death cuts the background fetch short (D9, one attempt).
- **The picker keeps the KeltKey icon** for every passkey, including those with a favicon (D14).
- **A Default longer than 64 characters** shows *Too long* when the dialog opens on it: the registration name follows its own rules (D2, D8 note).
- **Re-registering the same account** replaces the row: it gets a fresh computed name and its own fetch, and a custom name is not carried over (requirements, *Assumptions*).
- **An entirely light icon on a transparent background** is weak on the light card (light theme) and on the light disc (dark theme), and parts of an odd-shaped icon reach past the dark-theme disc (design §8.2, D19, known limits; no border is added, G1b M1). Record them as observations only.

## Checks

- [x] **37. Fresh install and the computed name** (R1, R7, AC 1, AC 2). With the prerequisite done, install this build and open KeltKey. Register on **accounts.bahn.de** (bahn.de's login), then on **webauthn.io**.
  - Expected: the list opens, empty, without a crash, and no `AndroidRuntime` line appears. The bahn.de passkey's top line reads **`bahn.de`** if the site sent no usable name of its own (its `rp_name` equal to the rpId), otherwise the name the site supplied — exactly what goal 1b showed for the same site. webauthn.io's row shows the name webauthn.io supplies. The detail screen's `URL:` row still shows the full real rpId. Both passkeys sign in at their sites.
  - **Passes** if all of that holds.
  - **Defined outcomes on failure:** a crash at first database access with the prerequisite done → record `adb shell pm list packages | grep keltkey` under *Findings*; if the old package is still present, redo the prerequisite; if not, a defect. A top line that differs from goal 1b's rule for the same site → a defect (D2: the algorithm must be unchanged). An empty top line → a defect (D3).
  - **Result (2026-10-13): passed.** The maintainer reports "good": the fresh install opened without a crash, and the new passkeys show the computed name.
- [x] **38. Favicons for the maintainer's sites** (R4, R5, R6, AC 15). Register on each site of the table above, one at a time, watching logcat.
  - Expected: within about 30 s of each registration, one `Favicon:` line appears, naming the source the table predicts, with a stored size of at most 128x128. The row's chip shows the site's icon as soon as that line appears, with no app restart. github.com, amazon.de and the login.microsoft.com ICO in particular prove that the platform decodes **ICO** files (T1).
  - **Passes** if every site except oraclecloud.com yields an icon from its expected source (login.microsoft.com from either of its two), and oraclecloud.com's line is recorded.
  - **Defined outcomes on failure:** github.com, amazon.de or google.com logging `undecodable` for `FAVICON_ICO` → the platform does **not** decode ICO; a defect, and the trigger for §6.7's `IcoDirectory` contingency as a follow-up task. A site logging `TimeBudget` or an exception name such as `SSLHandshakeException` for every source on Wi-Fi that otherwise works → record the line; a defect if it repeats on a second try with a new account. A stored size above 128 on either side → a defect (D12). A predicted `FAVICON_ICO` site logging `HTTP 403` on the phone → **not a defect**: a site-side WAF difference; record it, and the check still passes if a later source supplied the icon. An `http` host appearing in any attempt → a defect (D11). A host that is a third-party favicon service → a defect (D10).
  - **Result (2026-10-13): passed.** The maintainer reports "good, even oracle works": the sites got their icons, and **oraclecloud.com**, whose outcome was uncertain beforehand, got one too. ICO decoding works on the device (T1), so the `IcoDirectory` contingency is not triggered. See [Findings](#ico-decoding-works-on-the-device-check-38).
- [x] **39. Registration without a network** (R4.1, R4.3, AC 9). On webauthn.io in Chrome, start a registration **online** (the site needs the network to fetch its options), pick KeltKey Dev, and **while KeltKey's biometric prompt is showing** turn on airplane mode from Quick Settings; then confirm the prompt. Chrome is a privileged browser, so KeltKey itself needs no network for this registration.
  - Expected: KeltKey's part completes **as fast as before** — the prompt closes with no extra wait, the `Authenticator: registered …` line appears, and the new row is in the list with the KeltKey chip. No error, toast or dialog **from KeltKey** appears. Logcat shows `Favicon: none for webauthn.io: …` with an `UnknownHostException` (or similar) per source, within a few seconds.
  - **Passes** if all of that holds.
  - **Defined outcomes on failure:** the prompt hanging, a delay after it, or the registration failing → a defect, and the one D9 exists to prevent. Any user-visible error about the icon → a defect. No `Favicon:` line at all → a defect (the fetch did not start); check for a `could not start favicon fetch` WARN. **webauthn.io** reporting a network error after the prompt → **not a defect**: the site could not post its result offline. Delete that passkey in KeltKey afterwards, since the site never stored it.
  - **Result (2026-10-13): passed.** The maintainer reports "works as expected", with this log:

    ```
    I KeltKey : CreatePasskey: rpId=webauthn.io, caller=com.android.chrome, origin="https://webauthn.io/", clientDataHash=supplied, attestation=present("none")
    I KeltKey : Authenticator: decided for webauthn.io: role=WEBAUTHN_CLIENT, decision=NONE_REQUESTED
    I KeltKey : Authenticator: registered CijonYT8 for webauthn.io (STRONGBOX), credProps=true, requested=NONE, role=WEBAUTHN_CLIENT, decision=NONE_REQUESTED, attestation=none, tag=NONE
    I KeltKey : Favicon: none for webauthn.io: FAVICON_ICO@webauthn.io: UnknownHostException, HTML_LINK@webauthn.io: UnknownHostException
    ```

    The `Favicon: none` line follows the registration line within a few milliseconds and names an `UnknownHostException` per source. Step 3 (`REGISTRABLE_ICO`) is correctly absent: webauthn.io's registrable domain equals the rpId, so there is no separate parent-domain URL to try.
- [x] **40. The favicon chip** (R2.4, R2.5, AC 16). Look at the list with a mix of rows with and without a favicon, then at a detail screen of each kind. Repeat in the **dark** theme (*Settings › Display › Dark theme*).
  - Expected (amended for D19–D21): the favicon **fills the chip**, at the KeltKey chip's size and position, **unclipped** — a square icon (amazon.de) keeps its corners, an odd shape (bahn.de, godaddy.com) may reach past the circle. **Light theme:** nothing behind the favicon; it sits directly on the card. **Dark theme:** a disc in the **text colour** of the name sits behind it; a square icon hides it completely, and no light hairline shows around a round icon. The KeltKey chip keeps its white disc in both themes. Rows with and without a favicon line up exactly. A transparent dark icon (github's) is legible in both themes. A small icon is scaled up for display without breaking the layout. The detail header shows the same icon as its list row.
  - **Passes** if all of that holds.
  - **Defined outcomes on failure:** corners of a square icon cut off by the circle → the icon is still clipped; a defect (D19). Rows not lining up → the chip size differs from `headerIconSize()`; a defect. A disc behind the favicon in the light theme, or a dark-theme disc in a colour other than the name's text colour → a defect (D20, D21). A blurry small icon → **not a defect**; record it as an observation.
  - **Result (2026-10-13): passed.** The maintainer reports "fulfilled" for the original chip (white disc, icon at 0.70, clipped).
  - **Re-run (2026-10-13, PR #19): passed.** After trying the full-size chip in both themes, first with a white dark-theme disc and then with the disc in the text colour, the maintainer reports "I am happy! Now it's perfect!".
- [x] **41. The pencil and the rename dialog** (R3, AC 5, AC 7, AC 8). Open a detail screen.
  - Expected:
    - a **pencil** sits at the right end of the header's two lines, vertically centred, where the chevron sits in a list row; list rows have **no** pencil;
    - tapping it opens a dialog titled *Edit name* with one single-line field labelled *Name*, prefilled with the current name, the **keyboard open and the whole name selected**, and the buttons *Cancel* and *Save*;
    - typing `  Deutsche  Bahn ` and tapping *Save* shows `Deutsche  Bahn` (inner double space kept, ends trimmed) in the header, in the top-bar title and in the list row, with no restart;
    - clearing the field (or leaving only spaces) turns *Save* into **Default**; tapping it restores the computed name;
    - pasting 65 characters shows *Too long: 65 characters, at most 64.* under the field and disables the button; deleting one character re-enables it; the app never shortens the text itself;
    - pasting a name containing a zero-width space (U+200B) or a right-to-left override (U+202E) shows *Contains a control or invisible formatting character.* and disables the button; a ZWJ emoji such as 👨‍👩‍👧 is accepted;
    - a name equal to the rpId (`webauthn.io`) is accepted;
    - *Cancel*, a tap outside the dialog and system back each close it and leave the name unchanged;
    - **rotating** the phone with the dialog open keeps the dialog and the typed text.
  - **Passes** if all of that holds.
  - **Defined outcomes on failure:** a pencil in a list row → a defect (D5). The keyboard not opening or the name not selected → the focus effect is misplaced; a defect (design §8.4). Any text altered by the app while typing → a defect (D8, "never silently strip"). A Default button that stores something other than the computed name → a defect. A dismiss path that writes → a defect. The dialog or its text lost on rotation → a defect. The detail header growing by a few dp to make room for the 48 dp pencil target → **not a defect** (design §8.3).
  - **Result (2026-10-13): passed.** The maintainer reports every sub-item fulfilled. The zero-width space (U+200B) and the right-to-left override (U+202E) cannot be typed on Gboard, so they were pasted from the clipboard: *Save* is greyed out and the warning is displayed.
- [x] **42. The picker is unchanged** (R2.6, AC 17). Start a sign-in on a site where a KeltKey passkey **with a favicon** and a custom name exists.
  - Expected: the system passkey sheet shows the entry exactly as before: the **KeltKey icon**, the username and the same subtitle — **not** the favicon and **not** the custom display name.
  - **Passes** if that holds.
  - **Defined outcomes on failure:** the favicon or the custom name appearing in the sheet → a defect (D14, T11).
  - **Result (2026-10-13): passed.** The maintainer reports "fulfilled".
- [x] **43. Broken passkey with a custom name, and TalkBack** (R2.3, R3.7). Produce a broken row as in the [goal 1b device test](../passkey-list-polish/device-test.md) (*How to produce a broken row on purpose*, in a secondary Android user), from an attested passkey that was first renamed. Then turn TalkBack on.
  - Expected: the **stored custom name** is struck through in the list row and the detail header, with `🪪` intact and not struck; the top-bar title shows it unstruck; the pencil still works and renaming the broken passkey succeeds. With TalkBack, the pencil is announced as **"Edit name"**, the icon chip (favicon or KeltKey) stays silent, and the row announces the stored name.
  - **Passes** if all of that holds.
  - **Defined outcomes on failure:** the computed name shown instead of the stored one → a defect (D4). `🪪` lost or struck → a defect (D7). Renaming refused for a broken passkey → a defect (R3.7). The pencil announced without a label, or the favicon announced → a defect (R2.7, R3.1).
  - **Result (2026-10-13): passed.** The maintainer reports "fulfilled".

## Findings

Every finding below is an **observation, not a defect in this PR**. Nothing deviated from an *Expected* line.

### ICO decoding works on the device (check 38)

The platform decoder behind `BitmapFactory` decodes the sites' `favicon.ico` files (T1). This was the one assumption that no JVM test could cover. The `IcoDirectory` fallback specified in design §6.7 is therefore **not needed** and is not built. Even **oraclecloud.com**, whose outcome was user-agent dependent and uncertain beforehand (T2), yielded an icon.

### Offline registration skips step 3 for a registrable-domain rpId (check 39)

For **webauthn.io** the offline log names only `FAVICON_ICO` and `HTML_LINK`. That is correct: the registrable domain of `webauthn.io` is `webauthn.io` itself, so step 3 (`REGISTRABLE_ICO`) would request the same URL as step 1 and is skipped.

### Invisible characters were pasted, not typed (check 41)

Gboard offers no way to type U+200B or U+202E, so both cases of check 41 were tested by pasting from the clipboard. The dialog rejected both: *Save* greyed out, the warning displayed.
