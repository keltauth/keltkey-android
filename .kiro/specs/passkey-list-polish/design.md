# KeltKey — Passkey-list polish design: white icon background, two-line rows, passkey detail card

Related: [requirements](requirements.md) ("R*n*") · [device test](device-test.md) · [Goal 3a design](../ctap2-attestation-state/design.md) ("G3a §*n*") · [Goal 1a design](../device-test-polish/design.md) ("G1a §*n*") · [Goal 1 design](../on-device-passkeys/design.md) ("G1 §*n*") · [roadmap](../../../ROADMAP.md) item 3b · [logo documentation](../../../design/README.md)

## 0. Decision log (authority)

**Standing note.** The contract is the task brief **as amended by this log**. Where they conflict, this log wins. A later maintainer decision overriding the brief is expected and is not a defect; a reviewer must not cite a superseded brief against a settled decision, and must not re-litigate one (see [spec conventions](../../steering/keltkey-specs.md)).

### 0.1 Maintainer decisions (settled, relayed through [requirements.md](requirements.md))

| # | Decision | Maintainer quote (verbatim) | Supersedes |
|---|---|---|---|
| M1 | **White background is a nobrainer.** The generator swaps the background colour to white wherever a background exists; the monochrome layer stays backgroundless. No contrast, edge-visibility or near-white-element analysis is produced, and no border/outline/elevation is added to compensate (§4). | *"the script can simply exchange the background where it exists aganst white. The edges will survive, we had it once white in the past. So this is a real nobrainer."* | The brief's instruction to analyse edge contrast and report near-white brand elements, and its framing of this as a risk item |
| M2 | **The pill explanation has no button.** It vanishes on a tap anywhere: scrim, its own surface, system back (§12). | *"Does it need a dismiss button? Could it not simply vanish if clicked anyhwhere?"* | The brief's "single dismiss button" |
| M3 | **The `>` mark is the Material chevron icon**, not a literal `>` glyph (§8.3, D6). | — (relayed decision) | — |
| M4 | **The two-line block is one shared composable**, used by the list row and the detail header (§8). | — (relayed decision) | — |
| M5 | **The detail view is a separate screen with back navigation**, top-left back arrow. Not an inline expansion, not a bottom sheet, not a dialog (§10). | *"The detail view should simply open a new view with a back navigationi thingy, probably at the top left. It should not simlpy expand the entry to the bottom, if this was the question."* | Brief open question 1 (now closed) and its "dialog / bottom sheet" alternatives |
| M6 | **No database change of any kind.** `rp_name` already exists as `TEXT NOT NULL` in schema version 1; it is **read-only** for this spec. No column, no version bump, no `Migration`/`AutoMigration`, no `2.json`, no destructive fallback, no backfill (§6.1, §17.4). | *"Migration: not needed: great, then everything stays as is"* | The brief's "add rp.name as a NULLABLE column with a non-destructive Room migration 1→2 plus exported 2.json, and make the registration path store it". Also closes brief open question 4 |
| M7 | **The Credential Manager selector is out of scope.** `provider/KeltKeyCredentialProviderService.kt` keeps its entry title, subtitle and icon byte-identical; the normalized name is not applied there, now or as follow-up work (§17.3). | *"provider selector: at least for webauthn.io they only show the KeltKey icon and the username. That's fine for me. I don't know if the system shows different things for sites that use different passkey auth methods"* | The brief's "whether provider/ selector entries … should share the new composable". Closes brief open question 3 |
| M8 | **The broken state must be visible in the list row.** A broken passkey is recognisable from the row alone, by one of exactly two permitted presentations: struck-through text, or an appended `❌` (§8.5, §9.2). | *"We do also have a \"broken\" pill? That should be reflected in the overall list, too. Ideas: display a broken entry in \"strike through\" style, or append \"❌\" in the same way as the assertion is appende."* | The earlier plan (and this design's previous revision) in which a broken row looked like every other row and brokenness lived only in the detail card. Relayed into [requirements.md](requirements.md) as decision 7 / R2.8 |
| M9 | **Presentation settled: strike-through, not `❌`** — the normalized-name text of the top line only, with the `🪪` kept outside the struck span. The cue lives in **one place** so a later flip to `❌` is a one-line change (§8.5, D21). | — (chosen on the maintainer's behalf from the two options M8 permits; the maintainer **may still flip it**) | M8's open half. Reasoning in §8.5. Relayed as decision 9 / R2.8 |
| M10 | ~~**The "Broken – delete" chip keeps today's delete behaviour and gets no explanation.** It is an action chip, not a status pill.~~ **SUPERSEDED BY M13** — see that row; nothing in this design rests on M10 any more. | — (relayed decision 10) | Closed what R5.2 left open, and was itself reversed by the maintainer in the next round (M13) |
| M11 | **The security-level pill and the broken chip stay mutually exclusive** — an if/else on `hasKey`, exactly as today. Never both. Consequence: a broken passkey has no security-level pill, so no security-level explanation is reachable for it (§11.2). | — (relayed decision 11, verified in `CredentialListScreen.kt`) | Any reading of R5.1 that would show both pills on a broken row. R6.1 still forbids *that* behaviour change: M13's override of R6.1 is scoped to the broken pill's `onClick` and label and goes no further, so the if/else stands |
| M12 | **The whole row is the touch target**, not the chevron alone (§9.2, D7). | — (relayed decision 12) | Closes what R2.6 left open; confirms this design's existing D7 |
| M13 | **The broken chip becomes a tappable *status* pill, not an action chip.** Tapping it opens the same buttonless, tap-anywhere-to-dismiss explanation surface as the other pills; it neither deletes nor opens the delete confirmation. There are therefore **five** explanation texts *(raised to six by M16, which splits the attested text per variant)*, and the label drops its promise of deletion: `broken_delete` ("Broken – delete") becomes `broken_pill` ("Broken"), with the `errorContainer`/`onErrorContainer` colours kept (§11.2 chip 2, §12.1, §13). | *"But I think the pill should be ckickable and explain that the name of the key is still registered in the database, but the unexportable key in Strngbox/TEE is missing and hence cannot be used any more."* | **Decision 10, M10 and this design's D14** — all three of which said the opposite. Also deliberately overrides R6.1's no-behaviour-change rule **for this one chip only** (the `onClick` and the label string change), which R5.7 states explicitly. Relayed as [requirements.md](requirements.md) R5.7 |
| M14 | **D13 is accepted: the detail screen's top-bar delete icon is this spec's delete path.** The list row carries no delete affordance, because the chevron takes that slot (R2.1, R2.5); deletion costs two taps from the list to the confirmation and three to the deletion, and that cost is accepted. M13's broken-status-pill behaviour is reaffirmed and tied to this: the broken pill loses its delete behaviour and shows its one-sentence explanation like every other pill, while the delete icon in the **same** screen's top app bar is the delete path (§10.3, §11.2, §11.4, D13). | *"Yes, the pill on the details page looses its \"delete\" functionality, and instead displays an explanation - in accordance with the other pills. The delete can be done through the delete icon, which is reachable on the very same page."* | Closes D13's open objection point: the consequence was put to the maintainer explicitly (today's one-tap list delete is given up) and accepted. Device check 34 is therefore a **confirmation that the accepted path works, not a decision point**. Also definitively voids D14's "an explanation would remove the repair path" objection. **Scoped, and corrected by M15:** M14 settles what this spec builds; it does **not** rule a faster delete path out for the future. Any wording of M14 — in this log or in an earlier relay of it — that read swipe-to-delete or long-press delete as *offered and declined*, as *not follow-up work*, as something that must not be proposed as follow-up work in `tasks.md`, or whose absence must not be raised as a usability gap, is **superseded by M15**: swipe-to-delete was never declined, and is **deferred to its own separate spec**. Everything else in this row stands. Relayed into [requirements.md](requirements.md) as decision 14 |
| M15 | **Swipe-to-delete is deferred to its own separate spec, and the delete confirmation is kept on every row — broken ones included.** Three parts. (a) **Deferral, not refusal.** Swipe-to-delete was an open option, never declined; it belongs to a **future spec of its own** and is legitimate follow-up work there. Nothing for it is designed, built or listed in *this* spec. The reasoning put to the maintainer: this design has been reviewed three times and stands at 0 HIGH findings, so folding a new gesture in now would mean a design addition, a fresh review round, `SwipeToDismissBox` state handling and extra device checks — mid-flight growth of exactly the kind that already destroyed one workflow run — whereas as a follow-up it is a focused change on top of a landed, verified list. (b) **The confirmation is kept for every deletion**, on broken rows exactly as on healthy ones; the maintainer raised suppressing it on broken rows and then rejected the idea. The ground is D13's own: the dialog deliberately shows the real rpId because its purpose is to name the site where the passkey must **also** be removed, and for a broken passkey that pointer is *more* valuable, not less — the key is gone locally while the relying party may still hold a stale registration, so the dialog is the user's last sight of which site still needs cleaning up, the only remaining action available for a broken credential; suppressing it would delete the pointer to the work the user still has to do. A second, independent ground: an accidental swipe while scrolling is easy, and if deletion without a confirmation is ever wanted, the correct pattern is **delete-then-undo via a snackbar**, not silent immediate deletion. (c) **Binding constraint on the future swipe spec:** it must apply **uniformly to every row, broken or not** — a swipe available only on broken rows is explicitly excluded — and the confirmation applies uniformly too, per (b), on the swipe path and on the detail-screen delete-icon path alike (§0.1 notes, §11.1, §11.4, §16.2 check 34, D13). | *"1. defer"* — answering "fold swipe-to-delete into this spec, or defer it to its own small spec?" · *"2. agreed, keep it"* — agreeing with the recommendation against suppressing the confirmation on broken rows · and, earlier: *"Swipe to delete is an option that may be taken, but uniformly for all rows, regardless of broken or not."* · *"The only thing that _could_ differ between normal and broken rows: on broken rows no confirmatoin would be required (regardless whether list-swipe or details-trash-can-icon-click)"* | **M14's finality about swipe-to-delete and long-press delete** — every reading of it as *offered and declined*, as *not follow-up work*, as forbidden in `tasks.md`, or as an absence that must never be raised as a usability gap. They were not declined: swipe-to-delete is **deferred**, and a separate spec for it is expected. The rest of M14 is untouched and still governs. M15 also closes the two questions this log previously recorded as open — the swipe gesture's status, and whether a broken row could skip the confirmation (it may not). Relayed into [requirements.md](requirements.md) as decision 15 |
| M16 | **The attested pill keeps its single "Attested" label; only its *explanation* splits per variant.** `ANDROID_KEY` and `ANDROID_KEY_VIA_CLIENT` both show one pill labelled "Attested" and both open an explanation titled "Attested", but the sentence differs: the direct variant says the statement is part of the registration KeltKey returned, the via-client variant says it was handed to the browser, which may pass it on or drop it. There are therefore **six** explanation texts, not five. Explicitly **unchanged**: the pill label (D16), the `🪪` row marker and the `🪪 ` tag prefix, and `data/isAttested`, which still treats both variants as attested and still drives both markers. No second pill is added (§11.2 chip 3, §12.1, §13). | *"1. agreed. Pill unchanged, explanation text differs."* | R5.2's "**five** texts", §12.1's "Exactly five states, exactly five texts" and M13's count of five — all three now read six. The pill-label and marker rules of D16 / R2.3 / R4.2 are **not** superseded: they stand exactly as written |
| M17 | **The detail screen's top bar shows the passkey's normalized name as its title, and its delete icon is red.** Four parts. (a) The static "Passkey" heading is replaced by `normalizedName()`; `detail_title` is deleted rather than left behind (D17's precedent), since no reader remains and `lintDebug` would report it unused. (b) **Duplication with the two-line header below is intentional and approved** — the name appearing twice on one screen is not a defect. (c) On a broken passkey the **title is not struck through** while the header's name line still is: `brokenCue()` stays `private` in `CredentialHeader.kt`, so the strike-through keeps its single location (M9, D21) and cannot leak into the title; the title uses the default M3 title style. (d) A long name stays on **one line, ellipsized** (`maxLines = 1`, `TextOverflow.Ellipsis` — the M3 title slot sets neither), and the delete icon is tinted `MaterialTheme.colorScheme.error`, which is tone-correct in both of `Theme.kt`'s dynamic schemes; a literal red would be wrong because `colors.xml` is generator-owned (D10). The icon's content description and its `confirmDelete` behaviour are unchanged (§10.3, §13). | *"The left-arrow on the details page is exactly as I wanted it. But the Heading \"Passkey\" should repeat the normalized name instead. And the Trash-can should be red."* · *"2. Duplication is intentional. Broken: Title is not struck through."* | §10.3's static `R.string.detail_title` title, the `detail_title` row of §13, and AC18's silence about the title text and the delete icon's colour. M14's delete path itself is untouched: the icon still opens the same confirmation |
| M18 | **All normalization work is deferred; the known weak cases are accepted as-is for this release.** `Keycloak` for Deutsche Bahn and REWE, and `idcs-<hex>` for Oracle Cloud, ship unchanged. Nothing is added here: no corroboration rule between `rp_name` and the domain, no hex-run rejection, no digit-ratio test, no domain→brand map, no network/favicon lookup, and no `Site name:` row exposing the raw `rp_name`. They are addressed by a **future spec** introducing a user-editable **Display Name** column — populated with today's computed value and then editable — which carries its own migration. **Untouched by this change:** `data/NormalizedName.kt` and `NormalizedNameTest.kt`, D5, the §6.4 trace table, AC8, and M6 (database version 1, `app/schemas` holds exactly `1.json`). | *"OK, I have a simple idea: let's skip 3 entirely now. I will move it to the next change which includes the migration. I will introduce a new database field \"Display Name\" that is populated wit today's value without any changes - but becomes editable."* | The follow-up brief's proposed normalization fixes — the corroboration rule, the hex-run rejection, the domain→brand map and the "Site name:" row — none of which is built. Also closes the question of whether fetching site names at registration time would solve the weak cases: it is deferred together with everything else, into the spec that owns the migration |

**Note on M8's wording.** The maintainer's broken-state correction reached this spec through two relays whose wording differs slightly — the quote above, and the one in [requirements.md](requirements.md) decision 7 (*"Oh, we have a \"broken\" pill too? I think that should be reflected in the main list, too. So either the entry is displayed as strike through, or an ❌ is appended (like the 🪪 for attestation)."*). The substance is identical: broken must be visible in the list; strike-through **or** appended `❌`. This is **one** decision relayed twice, not two, and the difference must not be read as a conflict.

**Note on M13's number — the `requirements.md` edit is now applied.** M13 is relayed by `requirements.md` R5.7, which used to be tagged *[decision 12 — settled; supersedes decision 10 …]*. That number was wrong: item 12 of `requirements.md`'s **Maintainer decisions** list is "The whole row is the touch target" (relayed here as M12 and cited as decision 12 by R2.6 as well), so one number named two decisions, and the broken-pill reversal had no entry in that list at all — the same dangling-reference defect that was closed for decision 9. This design's **M1–M15** scheme is the canonical numbering, so the reversal is **decision 13 / M13**, and `requirements.md` has been edited to agree. The edits, carried out in this revision pass:

- item **13** added to `requirements.md`'s Maintainer decisions list, with the verbatim quote above and the *supersedes decision 10* note;
- R5.7's tag changed from *[decision 12 — settled; supersedes decision 10 and design D14/M10, …]* to *[decision 13 — settled; …]*;
- R2.6 / M12 left as decision 12;
- AC6 and AC15's "Broken – delete" retagged to "Broken" (status pill, no delete action), leaving both criteria otherwise unchanged — for AC15 that label lives in the R4.9 enumeration AC15 verifies against, so the retag is applied there (round 3, finding 6);
- one note added beside the existing note on decision 7's wording, recording that the canonical numbering is this design's M1–M15 and that the pre-reversal label still visible in decisions 7/10/11, the glossary and R2.8 is historical wording naming the same chip, with R5.7 governing;
- and, when **M14** arrived during this same pass, decision **14** added to that list with its verbatim quote, plus one Out-of-scope bullet placing a faster delete gesture outside this spec without forbidding it;
- and, when **M15** arrived after that pass, decision **15** added to the same list with its verbatim quotes, decision 14's over-stated finality corrected, and that Out-of-scope bullet rewritten so the swipe gesture reads as deferred to its own spec rather than rejected.

No requirement's substance is changed by any of it, and the two documents now number M1–M15 / decisions 1–15 identically.

This is a numbering-and-label fix only — **the decision itself is settled and is implemented in full below** — and the two documents now agree on it. Nothing about it is outstanding.

**Note on M9's reversibility.** M9 is the only decision in this log that the maintainer is explicitly expected to possibly flip. The design therefore treats "which cue" as a *configuration point*, not an architecture point: §8.5 puts it in a single function so a flip touches one place and nothing else. A later flip to `❌` is **not** a redesign and must not be processed as one.

**Note on M14's scope and M15's deferral — swipe-to-delete is deferred, not declined.** M14 settles the delete path **this spec builds**; it does not forbid a faster one later. An earlier relay of M14 over-stated the maintainer's position as "swipe-to-delete and long-press delete were offered and declined, are not follow-up work, must not be proposed in `tasks.md`, and their absence is not a usability gap"; that over-statement is **retracted** and replaced by M15. The maintainer's actual position, verbatim: *"Swipe to delete is an option that may be taken, but uniformly for all rows, regardless of broken or not."*, and on where it belongs: *"1. defer"*. So:

- **Status (M15).** Swipe-to-delete is **deferred to its own separate, future spec**. It is not declined and not a rejected idea — it is simply not this spec's work. Nothing for it is implemented, designed or added to *this* spec's `tasks.md`, and the delete design here stays exactly as D13 specifies: the delete icon in the detail screen's top app bar with its confirmation dialog, and no delete affordance on the list row.
- **Why deferred rather than folded in.** This design has been through three review rounds and stands at 0 HIGH findings. A new gesture now would mean a design addition, a fresh review round, `SwipeToDismissBox` state handling and extra device checks — mid-flight scope growth of exactly the kind that already destroyed one workflow run. As a follow-up spec it is a focused change on top of a landed, verified list.
- **Binding constraint on that future spec.** It must apply **uniformly to every row, broken or not**. A swipe gesture offered only on broken rows is explicitly excluded, and the confirmation of the next note applies uniformly as well — on the swipe path and on the detail-screen delete-icon path alike.
- **Not a gap here, and not barred as follow-up work.** The absence of a swipe gesture in *this* spec is a scope boundary, not a defect, so a reviewer must not raise it as a usability gap against this design — but that is no bar to the separate spec M15 defers it to.

**Note on the delete confirmation — required on every row, including broken ones (M15).** The maintainer raised the idea that a broken row could skip it — verbatim: *"The only thing that _could_ differ between normal and broken rows: on broken rows no confirmatoin would be required (regardless whether list-swipe or details-trash-can-icon-click)"* — and then **rejected** it: *"2. agreed, keep it"*. The confirmation therefore stands for every deletion of every passkey, and this is a hard constraint on the implementation:

- **The reason is D13's own.** D13 keeps the confirmation showing the real rpId precisely because the dialog's purpose is to name the site where the passkey must **also** be removed. For a broken passkey that pointer is *more* valuable, not less — the credential is unusable locally, but the relying party may still hold a stale registration, and the dialog is the user's last sight of which site still needs cleaning up, which is the only remaining action available for a broken credential. Suppressing it would delete the pointer to the work the user still has to do.
- **A second, independent ground.** An accidental swipe while scrolling is easy to trigger; if deletion without a confirmation is ever wanted, the correct pattern is **delete-then-undo (a snackbar)** rather than silent immediate deletion.
- **Consequence.** Every delete on every row — broken or not, in this spec and in the future swipe spec alike — keeps today's confirmation dialog (§11.1, §11.4, D13). No implementer or reviewer may treat a broken passkey as safe to delete without one.

### 0.2 Design decisions settled here

Provenance is either *brief default adopted*, *brief default adapted* (with the reason), or *design* (a choice the requirements explicitly left to the design).

| # | Decision | Provenance | Supersedes / note |
|---|---|---|---|
| D1 | **The normalized name is computed at render time** by a pure function `data/NormalizedName.kt`; the derived string is never stored (§6). | Brief default adopted | — |
| D2 | **The derivation keeps the registrable domain *with* its public suffix, lowercase and uncapitalised**: `login.account.example.com` → `example.com`, `login.acme.co.uk` → `acme.co.uk` (§6.3). | Brief default **adapted** | Supersedes the brief's "drop the public suffix, keep the leading label, capitalize → `Acme`". Reasons in §6.3: R3.3 asks for "dropping subdomain labels"; AC8 names `example.com` as the expected value; `acme.com`, `acme.de` and `acme.co.uk` must not all render as the same label in a security tool; and capitalisation is locale-sensitive while R3.4 demands locale independence |
| D3 | **No public-suffix list, no new dependency.** OkHttp is **verified absent** from `app/build.gradle.kts` and `gradle/libs.versions.toml`, so its `PublicSuffixDatabase` is not available; a nine-label heuristic is used and its limitation documented (§6.3, §6.4). | Brief default resolved | The brief's "if OkHttp is already a dependency, use `HttpUrl.topPrivateDomain()`" branch does not apply. R3.4 and AC10 forbid shipping or fetching a PSL in any case |
| D4 | **No IDN decoding.** A punycode rpId (`xn--…`) is shown verbatim (§6.4). | Design (R3.7) | Decoding to Unicode would introduce homograph ambiguity into a security-facing label and would break the invariant that the derived name is a literal suffix of the stored rpId |
| D5 | **"Usable" `rp_name`** = after trimming: non-empty, ≤ 64 chars, no control characters or line breaks, and not equal to the rpId case-insensitively. Otherwise rule 2 applies (§6.2). | Design (R3.4, R6.5) | — |
| D6 | **The chevron is `Icons.AutoMirrored.Filled.KeyboardArrowRight`**, and the back arrow is `Icons.AutoMirrored.Filled.ArrowBack` (§8.3, §10.3). | M3 implemented under a hard constraint | `Icons.Filled.ChevronRight` ships only in `material-icons-extended`, which the project does not depend on (only `material-icons-core`). `KeyboardArrowRight` is the same Material chevron glyph, is in the core artifact, and auto-mirrors in RTL. M3's substance — a real Material vector icon instead of a `>` glyph — is honoured; adding `material-icons-extended` for one glyph is refused |
| D7 | **The whole row is the touch target**; the chevron carries the content description (§8.3, §9.2). | Design (R2.6, R2.10) | — |
| D8 | **The in-app icon chip is composed, not loaded from `R.mipmap.ic_launcher`**: a circular `Box` filled with `colorResource(R.color.ic_launcher_background)` containing `R.drawable.ic_launcher_foreground` scaled by 108/72 (§5). | Design (R1.1, R2.2) | Compose's `painterResource` does not support an `<adaptive-icon>` XML root, and a drawable-painter dependency is refused. Reading the same colour resource makes drift from the launcher background impossible |
| D9 | **The icon size is derived from typography**: `titleMedium.lineHeight + bodyMedium.lineHeight`, converted to dp at the current density and font scale (§8.2). | Design (R4.6, R4.7) | Gives exactly "width = the two header lines' combined height" at every font scale, and guarantees the list row and the detail header use the identical size |
| D10 | **`gen_logo.py` also generates `app/src/main/res/values/colors.xml`**, from the single `BG` constant (§4.2). | Design (R1.2) | Makes "re-running the generator reproduces the committed files byte-for-byte" true for the colour as well. Any future app colour must go into a different values file; documented in `design/README.md` |
| D11 | **Navigation is the existing state-driven pattern, extended**: a new `ui/credentials/CredentialsRoute.kt` owns a `rememberSaveable` selected credential id, the hoisted `LazyListState` and a `BackHandler`. No navigation library (§10.1). | Design (R4.10) | — |
| D12 | **The detail property table is a true two-column layout** whose shared label-column width is measured with `rememberTextMeasurer` and capped at 50 % of the available width; values are left-aligned in the value column and wrap there (§11.3). | Brief default adopted | Not `Arrangement.SpaceBetween`, and not two independent `Column`s (which desynchronise as soon as a value wraps) |
| D13 | **Delete moves to the detail screen's top bar**, together with the confirmation dialog; the list row has no delete affordance. `delete_confirm` keeps showing the **rpId** (§11.1, §11.4). | Design (R3.6, R4.9) | Two taps from the list to the confirmation (row, then the delete action), as AC15 requires. **Today's one-tap list delete is intentionally given up**: R2.1's "exactly two lines of text" row has no room for a trailing icon, so deletion goes from one tap-to-confirmation to two (three to the deletion). **This trade-off has been put to the maintainer explicitly and accepted (M14):** the top-bar icon on the detail screen is sufficient because it sits on the page the user is already on. Device check 34 confirms the accepted path works; it is no longer an objection point. The two alternatives — a swipe-to-delete gesture and a long-press delete — were **offered and are deferred to a separate spec rather than taken now (M15)**, not declined: nothing of either is designed or built here, the list row stays free of any delete affordance, and a future swipe spec must apply the gesture uniformly to every row, broken or not. **The confirmation is required before every deletion, broken rows included (M15):** its purpose is to name the site where the passkey must also be removed, so it keeps showing the verifiable identity rather than a prettified label — and that pointer matters *more* on a broken passkey, whose only remaining remedy is cleaning up the stale registration the relying party may still hold |
| D14 | ~~**The "Broken – delete" chip keeps today's behaviour** and opens the delete confirmation; it is not an explanation pill.~~ **SUPERSEDED BY M13.** The chip is now a status pill with the fifth explanation (§11.2 chip 2, §12.1). | Design (R5.2), reversed by the maintainer | Row kept for traceability. Its rationale — "turning it into an explanation would remove the repair path" — is **void**: D13 had already moved deletion to the detail screen's **top app bar** with its own confirmation, so the repair path survives on the very same screen and is reached without the chip. The second half of the rationale, R6.1, is the rule M13/R5.7 deliberately overrides for this one chip |
| D15 | **The explanation is a `BasicAlertDialog`** with no action buttons and a clickable surface (§12.2). | M2 implemented | `AlertDialog` requires a `confirmButton` slot and would render an empty button row; `Popup` has no scrim and weaker focus handling |
| D16 | **The attestation pill is labelled "Attested"**, without the emoji, and the `🪪` marker stays in the detail header (§11.2, §8.4). | Design (R4.3, R4.5) | The marker's job is the name line and the tag row; repeating it in the pill is noise. Keeping it in the header is required for M4 — the shared composable must render identically in both places |
| D17 | **Five strings are removed, not left behind.** The four combined list strings `created_on`, `last_used_on`, `sign_count` and `attestation_label` are replaced by label-only strings (`label_created` … `label_url`, plus `attestation_tag_marked`), and `broken_delete` is replaced by `broken_pill` under M13 (§13). | Design | The table needs the label separately from the value, and M13's chip no longer promises deletion; keeping either old string would leave an unused resource for `lintDebug` to report |
| D18 | **Roadmap item 3b**, nested under goal 3 after 3a (§16.3). | Design (R7.7) | Follows the repo convention that a polish pass hangs off the goal it follows chronologically (1a after 1, 3a after 3), and this change continues 3a's list and logo work |
| D19 | **No Compose UI test framework is introduced.** Layout, icon rendering, dialog behaviour and screen-reader output are device checks (§15). | Design (R7.4) | The repo has no instrumented tests at all; adding `androidTest` infrastructure for layout is explicitly out of scope |
| D20 | **The list keeps one `Card` per row and today's 12 dp inter-row gap**; the condensation comes entirely from the row's own height (§9.1, §9.2). | Design | Revised: an earlier revision reduced the gap to 8 dp. Nothing in the requirements asks for that — R2's "condense" is about the **number of text lines** and R2.11 keeps the list chrome unchanged — so the gap is left alone and the list rhythm is not silently altered |
| D21 | **The broken cue lives in exactly one function**, `brokenCue()` in `CredentialHeader.kt`, which returns the name's `TextStyle` and the list of appended markers. Flipping to `❌` is an edit to that function alone (§8.5). | M9's one-place requirement implemented | R2.8 demands the cue be expressed in one place and that the design name it. This is that place |
| D22 | **The `🪪` is outside the struck span, and the username is never struck.** Only the normalized name of the top line is struck through (§8.5). | M9 implemented | No `AnnotatedString` is needed at all: §8.3 already renders the name and the marker as two separate `Text`s (for the ellipsis rule of R2.7), so striking the name is a style on one `Text` and the marker stays crisp automatically. The requirement's "if excluding the glyph is disproportionately awkward" escape hatch is therefore not needed |
| D23 | **The strike-through applies in the detail header too**, not only in the list row (§8.5, §11.1). | Design (R4.5) | R4.5 left this open. The same reasoning as D16: the shared composable must render identically in both places (M4), and making the cue caller-dependent would mean a parameter, two visual variants and a divergence risk. The detail card's red "Broken" pill explains the state at length, the strike-through marks it at a glance, and the top bar offers the remedy |
| D24 | **The broken state reaches a screen reader through three explicit combination strings**, not Kotlin concatenation (§8.5, §13). | Design (R2.10) | A strike-through is invisible to TalkBack, so semantics must say "broken" in words. The four cases (neither / attested / broken / both) are covered by the plain name plus three resources, which keeps R5.5's no-hardcoded-strings rule and stays translatable |

There are no open decision points, and nothing is carried out of this step. §17 closes the brief's four open questions, M8–M15 close the broken-row, pill-behaviour, touch-target and delete-path questions that arrived with them — M14 in particular closes the last thing D13 had left for the maintainer to object to, and M15 closes the two that arrived after it, by deferring swipe-to-delete to its own spec and keeping the confirmation on every row — and the documentary follow-up the M13 note used to carry — `requirements.md`'s decision-list numbering, plus the two stale "Broken – delete" labels — has been applied to that document in this pass.

## 1. Overview

This is a presentation-only change. No file under `authenticator/`, `webauthn/`, `verification/`, `keystore/` or `provider/` is touched, the database stays at version 1 with its schema file unchanged, and `versionCode` stays at 2.

Four pieces:

1. **White icon background (§4, §5).** `design/gen_logo.py`'s `BG` constant becomes `#FFFFFF` and the generator additionally emits `values/colors.xml`, so the adaptive launcher icon — and therefore the icons the provider sets on its Credential Manager entries — sit on white. A new composed icon chip reads the same colour resource, so the in-app icon matches the launcher by construction.
2. **Two-line rows (§8, §9).** One shared composable, `CredentialHeader`, renders *icon · normalized name + marker / username · optional chevron*. The list uses it with the chevron, the detail card uses it without. Tapping anywhere on the row opens the detail screen. A **broken** passkey — one whose Keystore key is gone — is recognisable from the row alone: its name is struck through (§8.5), while its red "Broken" status pill stays in the detail card.
3. **Normalized name (§6).** A pure function `normalizedName(rpId, rpName)` in `data/` prefers a usable stored `rp_name` and otherwise reduces the rpId to its registrable domain. It is unit-tested, allocates no `Context`, touches no network and is never stored.
4. **Detail screen (§10, §11, §12).** A second destination inside `MainActivity`'s existing state-driven composition, with a back arrow and a delete action in its top app bar, holding the shared header, the pills and a five-row label/value table. **Every** pill — security level, attestation and, under M13, the red "Broken" status pill — opens a one-sentence explanation that closes on a tap anywhere; deleting a passkey is the top bar's job alone.

## 2. Technology stack (locked)

Unchanged from G1 §2 / G3a §1, **with no new dependency and no catalog entry**: Kotlin 2.4, Compose with the existing BOM (`2026.09.00`) and Material 3, `material-icons-core` (the only icon artifact — see D6), `androidx.activity.compose` (for `BackHandler`), `lifecycle-viewmodel-compose` and `lifecycle-runtime-compose`, Room 2.8.5 at `version = 1` with no migration API in use, JUnit 4.13.2 for JVM unit tests, and `design/gen_logo.py` (cairosvg + pillow, run in an external venv).

Explicitly **not** added: `material-icons-extended`, any navigation library, OkHttp or any other public-suffix source, a drawable-painter/accompanist artifact, and any Compose UI test or instrumentation dependency.

Experimental APIs in use, each with its opt-in marker named, as one-line `@OptIn` annotations in UI files that already opt in to `ExperimentalMaterial3Api` for `TopAppBar`:

| API | Opt-in marker | Used in |
|---|---|---|
| `TopAppBar` | `ExperimentalMaterial3Api` | §10.3 (already in use today) |
| `BasicAlertDialog` | `ExperimentalMaterial3Api` | §12.2 |
| `FlowRow` | `ExperimentalLayoutApi` (`androidx.compose.foundation.layout`) | §11.2 |
| `Modifier.minimumInteractiveComponentSize()` | `ExperimentalMaterial3Api` **if required at all** — see the two-branch decision rule in §11.2, whose fallback replaces this modifier with `Modifier.sizeIn` (no opt-in) | §11.2 |

If an API has become stable in the resolved BOM, the redundant opt-in is a compiler warning only: no Gradle file sets `allWarningsAsErrors` or `-Werror` (verified), so warnings cannot fail this build. The one genuinely unverifiable symbol, `minimumInteractiveComponentSize`, has a two-branch fallback in §11.2 instead of an assumption — both branches decidable by the compiler, and neither of them "add nothing".

## 3. Files to change

Paths under `app/src/main/java/net/keltsch/keltkey/` unless stated otherwise.

| File | Change | § |
|---|---|---|
| new `data/NormalizedName.kt` | pure `normalizedName(rpId, rpName)` + `CredentialEntity.normalizedName()` | 6 |
| `data/AttestationTag.kt` | adds the pure extension `val AttestationTag.isAttested`; the enum constants and their stored names are untouched, so there is no data or schema effect | 7 |
| new `ui/credentials/CredentialHeader.kt` | `CredentialHeader`, `KeltKeyIconChip`, `headerIconSize()`, `HEADER_GAP`, and the broken cue's single home: `NameCue`, `brokenCue()`, `nameA11y()` | 5, 8, 8.5 |
| new `ui/credentials/CredentialsRoute.kt` | selection state, back handling, hoisted `LazyListState` | 10 |
| new `ui/credentials/CredentialDetailScreen.kt` | detail screen, pills, property table, explanation and delete dialogs | 11, 12 |
| new `ui/credentials/PillExplanation.kt` | the six explanation states, the `SecurityLevel` mapping and the `AttestationTag` mapping (M16) | 12 |
| `ui/credentials/CredentialListScreen.kt` | `CredentialCard` → two-line `CredentialRow`; `onDelete` and the delete dialog removed; `listState` and `onOpen` parameters added; the private `AttestationTag.label()` helper moves to the detail screen | 9 |
| `ui/MainActivity.kt` | one call site: `CredentialListScreen(...)` → `CredentialsRoute(...)` | 10.1 |
| `app/src/main/res/values/strings.xml` | 5 strings removed, 23 added (§13) | 13 |
| `app/src/main/res/values/colors.xml` | `#FFFFFF`, and now generated | 4.2 |
| `design/gen_logo.py` | `BG = "#FFFFFF"`; new `write_colors()` | 4 |
| `design/logo.svg` | regenerated (its disc fill follows `BG`) | 4.1 |
| `design/README.md` | no longer names `#E3E4EE`; explains white and the generated `colors.xml` | 16.1 |
| new `app/src/test/java/net/keltsch/keltkey/data/NormalizedNameTest.kt`, `AttestationTagTest.kt` | JVM unit tests | 15 |
| `README.md`, `ROADMAP.md`, `.kiro/specs/passkey-list-polish/tasks.md`, `device-test.md` | docs, roadmap item 3b, device checks 28–36 | 16 |

**Not changed** (diff must be empty): everything under `authenticator/`, `webauthn/`, `verification/`, `keystore/`, `provider/`; `data/CredentialEntity.kt`, `CredentialDao.kt`, `CredentialRepository.kt`, `KeltKeyDatabase.kt`, `DisplayUser.kt`; `app/schemas/net.keltsch.keltkey.data.KeltKeyDatabase/1.json`; `ui/credentials/CredentialListViewModel.kt`; `ui/onboarding/OnboardingScreen.kt`; `ui/theme/Theme.kt`; `drawable/ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`, `ic_logo.xml`; `mipmap-anydpi/ic_launcher.xml`, `ic_launcher_round.xml`; `values/themes.xml`; `design/logo-transparent.svg`; `app/build.gradle.kts`; `gradle/libs.versions.toml`; `AndroidManifest.xml`.

Also not changed, explicitly: **past spec documents keep the colour they were written with.** `#E3E4EE` still occurs in `.kiro/specs/device-test-polish/design.md` (line 163, describing the launcher icon as it was at the time), and that is correct — a historical design record must not be retro-edited to match a later change. R1.4 covers `design/README.md` only; the root `README.md` never names the colour at all (verified), so §16.1's plan for it stands.

## 4. White icon background (R1)

### 4.1 The generator

`design/gen_logo.py` holds the colour once:

```python
BG = "#FFFFFF"        # icon background (generated into values/colors.xml)
```

`BG` is used in exactly one drawing place — `disc = f'<circle cx="54" cy="54" r="36" fill="{BG}"/>'`, the background of `design/logo.svg`, which documents "the logo on the icon background disc, as the launcher shows it". So `logo.svg` is regenerated with a white disc; that is the intended, documented result (M1). `design/logo-transparent.svg`, which is what `README.md` embeds, has no disc and is regenerated byte-identically. The foreground and monochrome layer code paths do not read `BG`: `ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml` and `ic_logo.xml` are regenerated byte-identically (AC2), and the monochrome layer stays backgroundless (R1.3).

One comment in the same file names the colour in words and must change with `BG` in the same edit: `__main__`'s `# README / docs logo: the launcher look (blue disc) and a transparent version` becomes `… the launcher look (white disc) …`. It is the only prose in `gen_logo.py` that describes the colour; the `BG` line's own comment does not name one. R1.4's "documentation that names the old colour" is read to include it.

Per M1 no contrast or edge-visibility analysis is performed, nothing is reported about near-white artwork elements, and no border, outline or elevation is added anywhere to compensate.

### 4.2 `colors.xml` becomes generated (D10)

R1.2 lists "the `ic_launcher_background` colour in `values/colors.xml`" among the resources the generator keeps consistent, and requires that re-running the generator reproduces the committed files. Today that colour is hand-maintained and could silently drift from `BG`. `gen_logo.py` gains:

```python
def write_colors(path):
    with open(path, "w") as fh:
        fh.write('<?xml version="1.0" encoding="utf-8"?>\n'
                 '<!-- Generated by design/gen_logo.py; do not edit by hand. -->\n'
                 '<resources>\n'
                 f'    <color name="ic_launcher_background">{BG}</color>\n'
                 '</resources>\n')
    print("wrote", path)
```

The closing `print("wrote", path)` is not decoration: `write_svg` and `write_vector` both end in `print("wrote", name)` (verified in `design/gen_logo.py`), so without it the generator would write `values/colors.xml` silently and §15's reproducibility step — which records the generator's verbatim output next to a `git status` that *does* list `colors.xml` — would read as a contradiction.

`__main__` today builds only the drawable directory (`res = os.path.join(here, "..", "app", "src", "main", "res", "drawable")`), so it gains a sibling path and one call, placed **after** the three `write_vector` calls so the `print("wrote", …)` order stays stable:

```python
    values = os.path.join(here, "..", "app", "src", "main", "res", "values")
    ...
    write_colors(os.path.join(values, "colors.xml"))
```

The file holds only this one colour today, so the generator can own it whole. Constraint, documented in `design/README.md`: **further app colours must not be added to `colors.xml`** — they belong in a new `values/colors_app.xml`, because `colors.xml` is overwritten on every generator run.

### 4.3 What the white reaches

| Surface | How | Effect |
|---|---|---|
| Launcher icon, both variants | `mipmap-anydpi/ic_launcher.xml` and `ic_launcher_round.xml` reference `@color/ic_launcher_background` (unchanged files) | white disc |
| `CreateEntry` and every `PublicKeyCredentialEntry` | `KeltKeyCredentialProviderService` already passes `R.mipmap.ic_launcher` (unchanged file, AC22) | white disc in the system sheet |
| List row and detail header | `KeltKeyIconChip` reads `R.color.ic_launcher_background` (§5) | identical white by construction |
| Splash screen | `themes.xml` uses only `@drawable/ic_launcher_foreground` (unchanged file) | unaffected |
| Top bar, info page | `drawable/ic_logo` is background-free (unchanged file) | unaffected |

## 5. The in-app icon chip (R1.1, R2.2, R4.6)

`ui/credentials/CredentialHeader.kt`:

```kotlin
import androidx.compose.foundation.layout.requiredSize

/** 108/72: the adaptive-icon canvas over the mask viewport — the disc of design/logo.svg (r = 36 of 108). */
private const val FOREGROUND_SCALE = 108f / 72f

@Composable
fun KeltKeyIconChip(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(colorResource(R.color.ic_launcher_background)),
        contentAlignment = Alignment.Center,
    ) {
        // Decorative: the row announces the site and the account (R2.10).
        Image(
            painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = null,
            modifier = Modifier.requiredSize(size * FOREGROUND_SCALE), // size() would be clamped to `size`
        )
    }
}
```

**`requiredSize`, never `size`, for the foreground.** `Modifier.size()` *enforces* the incoming constraints: the `Box` measures its child with `maxWidth = maxHeight = size`, so a `Modifier.size(size * 1.5f)` child would be coerced straight back down to `size`, rendering the whole 108 × 108 canvas inside the disc — the artwork about a third smaller than the launcher shows it, with a visible margin, which is the exact framing mismatch this chip exists to prevent. `requiredSize` ignores the incoming constraints and is the only variant that produces the intended overscan; the parent's `Modifier.clip` then trims the overflow. Do not "simplify" it back to `size`. Nothing but device check 28/29 would catch the regression.

Why composed rather than `painterResource(R.mipmap.ic_launcher)` (D8): `painterResource` supports `<vector>` and bitmap resources, not an `<adaptive-icon>` root, and the alternative — wrapping `AdaptiveIconDrawable` in a drawable painter — needs a dependency this project refuses. Composing the two layers is five lines, needs no new resource (so AC2's byte-identical list is respected), and reads the **same** colour resource as the launcher background, which is what makes "the same white" a structural guarantee rather than a copied hex value.

The circle (not a rounded square) is chosen because `design/logo.svg` already documents the icon's own look as a disc of diameter 72 on the 108 canvas, and `FOREGROUND_SCALE` reproduces exactly that framing. `Modifier.clip` on the `Box` clips the oversized foreground child. The chip is identical in the list row and the detail header because both get their `size` from `headerIconSize()` (§8.2). In dark theme the disc stays white — that is the point of R1, and no theme-dependent variant is introduced.

## 6. Normalized name (R3)

### 6.1 Data available, verified (R6.4, M6)

Verified while writing this design:

- `data/CredentialEntity.kt` declares `@ColumnInfo(name = "rp_name") val rpName: String` — non-null.
- `app/schemas/net.keltsch.keltkey.data.KeltKeyDatabase/1.json` carries `rp_name` as `TEXT NOT NULL` at `version = 1`. **No migration, no new column, no `2.json`.**
- `authenticator/Authenticator.kt:209` writes `rpName = prepared.options.rpName ?: prepared.client.rpId`, where `CreationOptions.parse` produced `rpName` via `JsonInput.optString(rp, "name")?.let(JsonInput::clean)` — control characters stripped, capped at 128 chars.
- `CredentialDao.observeAll()` is `SELECT * FROM credentials ORDER BY rp_id, created_at` — it returns the whole entity, so the UI already receives `rpName` on every row; `CredentialListViewModel` passes the entity through inside `CredentialItem`. The `ORDER BY` is quoted in full here and discussed in §9.1; it does not change.

The plumbing is intact, so the new code only **reads** `rp_name`. Consequence of the `?: client.rpId` default: a row whose RP sent no name is indistinguishable from one that sent its own rpId as the name — rule 1 therefore rejects a name equal to the rpId (D5), which is why the fallback chain remains mandatory (R6.5).

### 6.2 The function

New file `data/NormalizedName.kt`, a sibling of `data/DisplayUser.kt` and in the same style — pure Kotlin, no `Context`, no `R`, no `android.*`, no I/O, so it is JVM-unit-testable (R7.1) and callable from exactly one place in the UI (AC9).

```kotlin
package net.keltsch.keltkey.data

import java.util.Locale

/** Longest stored rp_name still plausible as a label; longer falls back to the rpId (R3.4). */
private const val MAX_NAME = 64

/**
 * Control (Cc), format (Cf — including the bidi overrides U+202E, U+200F, U+2066–U+2069 and the
 * zero-width U+200B) and the line/paragraph separators are never legitimate label text.
 * Intentionally WIDER than JsonInput.clean's \p{Cc}, which runs at registration: do not "align" them.
 */
private val DISALLOWED = Regex("[\\p{Cc}\\p{Cf}\\u2028\\u2029]")

/**
 * Second-level labels that are public suffixes under a two-letter ccTLD (co.uk, com.au, ac.at, …).
 * A deliberate short list, not a public-suffix list: none is shipped or fetched (R3.4, AC10).
 */
private val SECOND_LEVEL = setOf("co", "com", "org", "net", "gov", "edu", "ac", "gob", "nic")

/** One canonical form for comparison: trimmed, trailing root dot dropped, lower-cased. */
private fun canonicalHost(s: String): String = s.trim().trimEnd('.').lowercase(Locale.ROOT)

/**
 * The display label for a site (R3). Display only: never stored, never sent, never used for lookup.
 * Total function — it never throws and returns [rpId] verbatim when nothing better can be derived.
 */
fun normalizedName(rpId: String, rpName: String): String {
    val host = canonicalHost(rpId)
    val name = rpName.trim()
    if (isUsableName(name, host)) return name          // the untouched trimmed name is what is shown
    return registrableDomain(host).ifBlank { host.ifBlank { rpId } }
}

fun CredentialEntity.normalizedName(): String = normalizedName(rpId, rpName)

private fun isUsableName(name: String, host: String): Boolean =
    name.isNotEmpty() &&
        name.length <= MAX_NAME &&
        !DISALLOWED.containsMatchIn(name) &&
        canonicalHost(name) != host                    // not just equals(host, ignoreCase = true)

/** Drops subdomain labels, keeping two labels, or three under a known ccTLD second level. */
private fun registrableDomain(host: String): String {
    val labels = host.split('.').filter { it.isNotEmpty() }
    if (labels.size < 3) return labels.joinToString(".")
    val keep = if (labels.last().length == 2 && labels[labels.size - 2] in SECOND_LEVEL) 3 else 2
    return labels.takeLast(keep).joinToString(".")
}
```

Two details here are load-bearing rather than cosmetic:

- **Both sides of the "name equals rpId" test are canonicalised** (`canonicalHost` on each), not just the rpId. Comparing a merely `trim()`ed name against a canonicalised host would make that rule — the whole reason the fallback chain is mandatory under R6.5, since `Authenticator`'s `?: client.rpId` default makes "no name sent" indistinguishable from "name == rpId" — defeatable by one trailing dot or a case variation: `rp_name = "Login.Example.COM."` against `host = "login.example.com"` would be judged *different*, pass as usable, and render the raw host string as the site label. The name is canonicalised **only for the comparison**; what is displayed is the untouched trimmed name, so `Acme Corp (EU)` keeps its capitalisation. The final fallback is likewise `registrableDomain(host).ifBlank { host.ifBlank { rpId } }`, so the degenerate path returns the canonical host instead of undoing the canonicalisation by reaching back for the raw `rpId`.
- **`DISALLOWED` is deliberately wider than the cleaning done at registration.** `JsonInput.clean` strips `\p{Cc}` only (verified: `private val control = Regex("\\p{Cc}")`), and Java's `\p{Cntrl}` is narrower still — ASCII `[\x00-\x1F\x7F]`. Neither removes Unicode **format** characters, so an RP-supplied `rp_name` of `"\u202Emoc.elpmaxe"` (a right-to-left override in front of a reversed host) survives both and would render as a convincing `example.com` in the header of a security tool — which is precisely what §6.3's second invariant (an `rp_name` label cannot misrepresent its own reading order or boundaries) exists to rule out. R3.4 requires rejecting a name that is "implausible as a label", and a bidi override is exactly that. So `\p{Cc}`, `\p{Cf}`, U+2028 and U+2029 are all rejected here, and the two filters must stay **unaligned**: widening `JsonInput.clean` instead would change the registration path, which R6.1 forbids.

### 6.3 Why this derivation (D2, D3)

Two shapes were viable for rule 2:

- **Registrable domain, suffix kept** — `login.acme.co.uk` → `acme.co.uk`. **Chosen.** It is literally what R3.3 asks for ("dropping subdomain labels"), it is the value AC8 names, it keeps `acme.com`, `acme.de` and `acme.co.uk` distinguishable — which matters in a security tool whose whole job is to tell the user *which* site a key belongs to — and it needs no case mapping, so it is locale-independent as R3.4 demands.
- **Suffix dropped and capitalised** — `login.acme.co.uk` → `Acme`. Prettier and closer to the maintainer's literal "should become domain", but it collapses different sites to one label, needs the same suffix knowledge anyway (so it is not simpler), and `String.capitalize`-style mapping is locale-sensitive (Turkish dotted/dotless i). Rejected; the maintainer's own "or something equivalent" and "Suggest something" delegate the choice.

The suffix heuristic is used because OkHttp — whose bundled `PublicSuffixDatabase` the brief offered as a shortcut — is **not** a dependency (verified in `app/build.gradle.kts` and `gradle/libs.versions.toml`), and R3.4 and AC10 forbid shipping or fetching a list regardless. Its rule is narrow on purpose: a third label is kept only when the last label is a two-letter ccTLD **and** the second-to-last label is one of nine well-known registry labels.

The security-relevant invariant, stated per branch because the two branches differ and conflating them is how a spoof slips through:

- **Rule 2 (derived from the rpId):** the result is always a **label-aligned suffix of the stored rpId** — never a rearranged, reordered or invented string. Labels are only dropped from the left, never edited.
- **Rule 1 (the stored `rp_name`):** the result is RP-supplied and is therefore *not* a suffix of the rpId — that is the whole point of R3.2's multi-tenant case, where `Acme Corp (EU)` is a better label than `acme.com`. What is guaranteed instead is that the string is **renderable as a plain label and cannot misrepresent its own direction or boundaries**: `DISALLOWED` rejects every control, format and separator character (§6.2), so no bidi override or zero-width character can make the label read as something other than the sequence of visible characters the RP actually sent. A name that merely *claims* to be another site (`google.com` as the `rp_name` of `evil.example`) is still possible and is handled by disclosure, not prevention — see below.

Both branches share the user-facing mitigation: the real rpId is always one row below the label, in the `URL:` row (§11.3), verbatim and never normalized, and in the delete dialog (D13). The label is a convenience; the rpId is the identity.

### 6.4 Cases (R3.7) and limitations

| `rp_id` | `rp_name` | Result | Rule |
|---|---|---|---|
| `login.account.example.com` | `login.account.example.com` | `example.com` | name equals rpId → derive, keep 2 |
| `webauthn.io` | `webauthn.io` | `webauthn.io` | already registrable |
| `login.acme.co.uk` | `login.acme.co.uk` | `acme.co.uk` | ccTLD + `co` → keep 3 |
| `shop.acme.com.au` | `shop.acme.com.au` | `acme.com.au` | ccTLD + `com` → keep 3 |
| `a.b.c.example.co.jp` | same | `example.co.jp` | ccTLD + `co` → keep 3 |
| `tenant.acme.com` | `Acme Corp (EU)` | `Acme Corp (EU)` | usable name wins (the multi-tenant case of R3.2) |
| `example.com` | `   ` | `example.com` | blank → derive |
| `example.com` | `EXAMPLE.COM` | `example.com` | equals rpId ignoring case → derive |
| `example.com` | 65 × `x` | `example.com` | overlong → derive |
| `example.com` | `Acme\nCorp` | `example.com` | control character / line break → derive |
| `example.com` | `\u202Emoc.elpmaxe` | `example.com` | bidi override (`\p{Cf}`) → derive; the spoof never reaches the header |
| `example.com` | `Acme\u200BCorp` | `example.com` | zero-width space (`\p{Cf}`) → derive |
| `xn--bcher-kva.example` | same | `xn--bcher-kva.example` | punycode kept verbatim (D4) |
| `login.example.com` | `Login.Example.COM.` | `example.com` | `canonicalHost` on **both** sides → name equals rpId → derive, keep 2. This is the reachable shape of the case: `RpIdValidator` lower-cases the rpId and rejects a trailing dot, so a case/dot variation can only arrive in the **name** |
| `Login.Example.COM.` | same | `example.com` | *function-level only — unreachable through the validator.* Pins the totality of `canonicalHost(rpId)`: the display path never rejects a row, whatever shape the string has |
| `localhost` | `localhost` | `localhost` | single label returned as is (R3.5) |
| `example.ac` | same | `example.ac` | two labels; ccTLD alone changes nothing |
| `shop.ac.de` | same | `shop.ac.de` | **known limitation**: `ac.de` is not a public suffix, so one extra label is kept |
| `` (empty) | `` | `` | degenerate, see below |

Known limitations, accepted and documented:

- A host whose own registrable label happens to be one of the nine under a two-letter ccTLD that has no second-level registry (e.g. `ac.de`) keeps one label too many. Harmless: the label is still a correct suffix of the rpId, and the exact rpId is one row below it in the detail card.
- Multi-label suffixes outside the pattern (`github.io`, `blogspot.com`, `s3.amazonaws.com`) resolve to the suffix itself — e.g. `user.github.io` → `github.io`. Shortening is never wrong in the "which site" sense, it is only less specific, and again the `URL:` row is authoritative.
- `localhost` and other single-label hosts cannot actually occur: `webauthn/json/RpIdValidator` rejects an rpId with fewer than two labels at registration. The branch exists so the display function stays total.
- An empty `rp_id` cannot occur either (`NOT NULL` plus the validator). The function then returns `""`, which the unit test pins as documented behaviour; no placeholder string is invented, because that would require `R` and break purity.

### 6.5 Where it is used, and where it is not

Called from exactly one place: `CredentialHeader` (§8), which both screens use. Therefore the list row and the detail header cannot disagree (AC9).

Not used — unchanged behaviour (R3.6): credential lookup (`findByRpId`), any WebAuthn response, the provider's entries (M7), and the delete-confirmation text, which keeps `entity.rpId` (D13).

Spoofing note, not a new exposure: `rp_name` is RP-supplied, so a hostile site could set it to `google.com`. The mitigation is structural and already required by R4.8 — the real rpId is always visible in the `URL:` row and in the delete dialog, and `rp_name` is never used for anything but a label, never for lookup. The *typographic* half of the problem is prevented outright rather than disclosed: bidi overrides and zero-width characters are rejected by `DISALLOWED` (§6.2), so the label cannot lie about its own reading order.

## 7. The attestation marker rule (R2.3, R4.2, R4.3)

One exhaustive mapping, in `data/AttestationTag.kt` next to the enum it describes:

```kotlin
/** Whether a passkey was registered with an attestation statement — the `🪪` marker rule (R2.3). */
val AttestationTag.isAttested: Boolean
    get() = when (this) {
        AttestationTag.ANDROID_KEY, AttestationTag.ANDROID_KEY_VIA_CLIENT -> true
        AttestationTag.NONE -> false
    }
```

| Stored tag | `isAttested` | Marker on the name line | Extra pill | `Attestation tag:` value |
|---|---|---|---|---|
| `ANDROID_KEY` | `true` | `🪪` | "Attested" | `🪪 android-key` |
| `ANDROID_KEY_VIA_CLIENT` | `true` | `🪪` | "Attested" | `🪪 android-key (handed to the browser)` |
| `NONE` | `false` | none | none | `none` |

Brokenness is **orthogonal** to this table and deliberately not part of it: it comes from `item.hasKey`, not from the stored tag, and it is expressed as a text style rather than a marker (§8.5). So all six combinations of the three tags with `hasKey` true/false are reachable, and the two cues compose without interacting — a broken attested row is struck through *and* carries `🪪`. R7.1 requires a unit test for all six.

"The same for both variants" (R2.3) is thus structural: marker, pill and prefix all read the one property, so they cannot drift. The `when` is exhaustive without an `else`, so a future fourth tag is a compile error rather than a silently unmarked row. The existing display strings (G3a-R2.8) and the stored enum names are untouched.

## 8. The shared two-line block (R2, R4.5–R4.7, M4)

### 8.1 One composable, two callers

`ui/credentials/CredentialHeader.kt` holds the only copy (AC4). Its contract: takes a `CredentialItem`, renders *chip · (normalized name, struck through when broken, + optional marker) / username · optional chevron*, and takes a `modifier` so the caller decides about clicking, padding and width.

```kotlin
/** Gap between the icon column and the text, reused as the detail card's content indent (R4.7). */
val HEADER_GAP = 12.dp

@Composable
fun CredentialHeader(item: CredentialItem, showChevron: Boolean, modifier: Modifier = Modifier)
```

It takes the **`CredentialItem`, not the bare `CredentialEntity`**. The header needs two facts that live on different objects: the stored columns (`rpId`, `rpName`, `attestation`, the user fields) come from `item.entity`, and the broken state comes from `item.hasKey`, which the view model computes and the entity does not carry. Both call sites already hold a `CredentialItem`, so passing the item is simpler than an `entity` plus a `broken: Boolean` parameter — and it removes the chance of a caller passing a mismatched pair.

### 8.2 The icon column width (D9, R4.7)

```kotlin
/** Width of the icon column = the two header lines' combined height, at the current font scale. */
@Composable
fun headerIconSize(): Dp {
    val type = MaterialTheme.typography
    return with(LocalDensity.current) {
        type.titleMedium.lineHeight.takeOrElse { type.titleMedium.fontSize * 1.2f }.toDp() +
            type.bodyMedium.lineHeight.takeOrElse { type.bodyMedium.fontSize * 1.2f }.toDp()
    }
}
```

With Material 3 typography this is 24 sp + 20 sp, so 44 dp at font scale 1. The text `Column` uses no vertical arrangement spacing, so its height is exactly those two line heights and the square chip spans both lines (R2.2) — and the *same* function gives the detail card its content indent (§11.1), which is what makes R4.7's "column width = the two lines' combined height" true rather than approximated.

Two limits of this approach, stated rather than assumed away:

- **The equality is a close identity, not a proof.** It holds because a single-line `Text`'s measured height equals the style's `lineHeight` under Compose's default `includeFontPadding = false`. That is the documented behaviour of the current stack but is not something this repo can assert in a test, and R4.7/AC14 are judged by device check 31 — which is exactly why that check inspects the icon column against the two text lines rather than trusting the arithmetic. A few dp of deviation at an extreme font scale is cosmetic, not a failure of the design.
- **`lineHeight` must be expressed in `sp`.** `TextUnit.toDp()` throws if the value is an `Em`, and `takeOrElse` does **not** protect against that — it only substitutes an *unspecified* value. The project's `ui/theme/Theme.kt` uses the default Material 3 typography, whose `lineHeight`s are all `sp`, so this is safe today; if a future theme ever introduces `Em` line heights, `headerIconSize()` is the single place that breaks and the fix is to resolve against `fontSize` instead. Noted so the crash would be understood in one step rather than diagnosed. An `IntrinsicSize`-based variant was considered and rejected: it needs the same assumption about single-line texts, costs an extra measurement pass, and gives the detail card no reusable value for its indent.

### 8.3 Layout

Inside `CredentialHeader(item, showChevron, modifier)`, the values the layout reads are derived first — from the pure functions of §6 and §7 and the one cue function of §8.5, so the layout itself holds no logic:

```kotlin
val entity = item.entity
val name = entity.normalizedName()                      // §6.2
val attested = entity.attestation.isAttested            // §7
val broken = !item.hasKey                               // the same signal the list already computes
val cue = brokenCue(MaterialTheme.typography.titleMedium, broken, attested)   // §8.5 — the one place
val nameForA11y = nameA11y(name, attested, broken)      // §8.5 — words, never a style

Row(modifier, verticalAlignment = Alignment.Top) {
    KeltKeyIconChip(headerIconSize())
    Spacer(Modifier.width(HEADER_GAP))
    Column(Modifier.weight(1f)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = if (nameForA11y != null) Modifier.semantics(mergeDescendants = true) {
                contentDescription = nameForA11y       // "<name>, attested", "<name>, broken", or both
            } else Modifier,
        ) {
            Text(
                name,
                Modifier.weight(1f, fill = false),      // shrinks before the marker does
                style = cue.nameStyle,                  // LineThrough iff broken
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            cue.markers.forEach { marker ->
                Spacer(Modifier.width(4.dp))
                Text(marker, style = MaterialTheme.typography.titleMedium)   // never struck (D22)
            }
        }
        Text(
            entity.displayUser(stringResource(R.string.unnamed_account)),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    if (showChevron) {
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = stringResource(R.string.open_details),
            modifier = Modifier.align(Alignment.CenterVertically),
        )
    }
}
```

Points that are deliberate:

- **Markers are their own `Text`s, not part of the name string** (R2.7). With `weight(1f, fill = false)` the name is the only element that shrinks and ellipsizes, so `🪪` stays visible on a long name; a single `Text("$name 🪪")` would have truncated the marker away. Short names keep the marker immediately to their right instead of pushed to the far edge. This pre-existing split is also what makes D22 free: because the name and the marker are already separate `Text`s, striking the name is one style on one `Text` and the glyph stays crisp without any `AnnotatedString`.
- **The marker list is iterated, not hard-coded to one glyph.** `cue.markers` is a `List<String>` even though it holds at most one entry today. That is the seam M9's flip needs: the `❌` variant adds a second entry in `brokenCue()` and this layout renders it unchanged (§8.5).
- **Both lines are `maxLines = 1` with `TextOverflow.Ellipsis`** (R2.1, R2.7): the row can never become three lines, whatever the RP sent or the user's font scale. A strike-through adds no line, so R2.1 is untouched by the broken cue — R2.8 states this explicitly.
- **The username is resolved by the existing `displayUser`** extension, not reimplemented (R6.7), and is **never struck** (D22) — strike-through on two lines of small text costs legibility and buys nothing, since one struck line already marks the row.
- **Top alignment** for the chip (R4.7: the icon lives at the top of its own column), `CenterVertically` for the chevron (R2.5).
- `🪪` (U+1FAAA) is covered by the system emoji font on Android 13+, and `minSdk` is 34.
- **The icon is never struck or dimmed** on a broken row. R2.8 permits exactly one cue and forbids a second; the chip stays the plain white-disc logo (§5).

### 8.4 Markers and the broken cue in the detail header (R4.5, D16, D23)

Both are kept in the detail header, not just in the list row. The shared composable must render identically in both places (M4); making either cue conditional on the caller would mean a parameter, two visual variants and a divergence risk — to remove an emoji the user asked for in the row and never asked to have removed from the card, and to remove a state cue the card also needs.

R4.5 left this open for the `🪪` specifically, on the grounds that the card already carries the extra attestation pill of R4.3 and the red broken pill. The answer for both cues is the same: the pills are *additional* information, not replacements. Each pill explains itself on tap (M13 now includes the broken one); the marker and the strike-through are scannable state. Nothing is duplicated in a misleading way — a struck name and a "Broken" pill say the same true thing at two levels of detail.

### 8.5 The broken cue — the one place (M8, M9, D21–D24)

R2.8 requires the cue to be expressed in **one place** so the maintainer's possible flip to `❌` is a one-line change, and requires the design to name that place. It is this function, in `ui/credentials/CredentialHeader.kt`:

```kotlin
/** What the top line looks like: the name's style, plus the markers appended after it. */
private data class NameCue(val nameStyle: TextStyle, val markers: List<String>)

/**
 * THE single place where the broken state's presentation is expressed (M9, D21).
 *
 * To flip to the `❌` variant (M9 says the maintainer may): delete the `textDecoration`
 * line and uncomment the `broken` marker line. Nothing else in the codebase changes.
 */
@Composable
private fun brokenCue(base: TextStyle, broken: Boolean, attested: Boolean): NameCue = NameCue(
    nameStyle = if (broken) base.copy(textDecoration = TextDecoration.LineThrough) else base,
    markers = buildList {
        if (attested) add(stringResource(R.string.attestation_marker))
        // `❌` variant: if (broken) add(stringResource(R.string.broken_marker))
    },
)
```

**Why strike-through rather than `❌`** (M9's reasoning, recorded so it is not re-argued):

- The row already uses `🪪` as its single emoji vocabulary item. An attested-and-broken row would read "Example 🪪 ❌" — visually noisy, and it forces an arbitrary marker-order rule, which is exactly the question R2.8 would otherwise have had to invent an answer for. Under strike-through, `🪪` is the only appended marker and the order question **dissolves** rather than being decided.
- Strike-through communicates "this entry is unusable" with no legend and no interpretation step. `❌` communicates "something is wrong" and leaves the user to guess what.
- Accessibility does not favour `❌`. R2.10 requires the broken state to reach a screen reader **as words** either way, so both options need identical semantics work and `❌` gains nothing there — it would merely risk being read as an unnamed emoji if the semantics were forgotten.

**Why this is genuinely one place.** The style and the marker list are the *only* two ways the top line can express the cue, and both are returned from this one function. The layout in §8.3 consumes `cue.nameStyle` and iterates `cue.markers` without knowing which variant is active, so the flip needs no change there, none in `CredentialRow` (§9.2), none in the detail card (§11.1), and none in the semantics (below, which is keyed off the `broken` boolean, not off the presentation). The `❌` flip additionally needs one new string, `broken_marker` = `❌`; it is **not** added now, because an unused resource would be flagged by `lintDebug` (§15) — the commented line names it so the flip is still mechanical.

**The screen-reader text (R2.10, D24).** A strike-through is a purely visual attribute: TalkBack announces nothing for it, so without explicit semantics a broken row would be indistinguishable from a healthy one — the one failure mode R2.10 calls out. The `🪪` has the same problem in reverse (an unnamed emoji). Four cases, resolved with the plain name plus three resources and no Kotlin concatenation (R5.5):

```kotlin
/** Words for the two visual cues; null when the plain name already says everything. */
@Composable
private fun nameA11y(name: String, attested: Boolean, broken: Boolean): String? = when {
    attested && broken -> stringResource(R.string.name_broken_attested_a11y, name)  // "<name>, attested, broken"
    broken -> stringResource(R.string.name_broken_a11y, name)                       // "<name>, broken"
    attested -> stringResource(R.string.name_marker_a11y, name)                     // "<name>, attested"
    else -> null                                                                     // no override needed
}
```

Returning `null` in the plain case matters: it leaves the `Text`'s own content as the announcement instead of wrapping every healthy row in a redundant merged semantics node. Three combination strings are used rather than composing two fragments in Kotlin because a translator needs the whole phrase to order it correctly, and because R5.5 forbids assembling display text in composables.

## 9. The list screen (R2, R2.11 chrome)

### 9.1 Signature

```kotlin
@Composable
fun CredentialListScreen(
    items: List<CredentialItem>?,
    listState: LazyListState,
    onOpen: (CredentialItem) -> Unit,
    onOpenSetup: () -> Unit,
)
```

`onDelete`, the `toDelete` state and the delete `AlertDialog` leave this file for the detail screen (D13). The top bar with `ic_logo` and the app name, the info action, the loading spinner and the empty-list text are untouched (R2.11). `LazyColumn` now takes `state = listState` (hoisted in §10.1); its existing `verticalArrangement = Arrangement.spacedBy(12.dp)`, its `contentPadding` and the `key = { it.entity.credentialId }` all stay exactly as they are (D20). The rows get shorter because each one is now two lines instead of a tall card — the spacing between them is **not** touched, since no requirement asks for it and R2.11 keeps the list chrome unchanged.

**Ordering is deliberately untouched.** `CredentialDao.observeAll()` stays `SELECT * FROM credentials ORDER BY rp_id, created_at`. Once the top line shows a normalized name or an RP-supplied `rp_name`, that order will *look* arbitrary — `login.example.com` sorts under "l" but displays "example.com", and `tenant.acme.com` sorts under "t" but may display "Acme Corp (EU)". Re-sorting by the display label is **not** done here: sorting is out of scope for a presentation-only change, it would move a decision into the UI layer that belongs to the DAO (or to a maintainer preference about grouping), and it cannot be done in SQL at all because the label is derived in Kotlin. An implementer must not "fix" it; device check 29 asserts nothing about order. If the maintainer dislikes the result on the device, sorting becomes its own small spec.

### 9.2 The row

```kotlin
@Composable
private fun CredentialRow(item: CredentialItem, onOpen: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        CredentialHeader(
            item,
            showChevron = true,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}
```

`clickable` before `padding`, so the whole padded row — about 64 dp tall at font scale 1, comfortably over the 48 dp minimum of R2.10 — is the touch target (D7). The chevron sits inside that target and carries the content description, so TalkBack announces the site, the account and "Open details" once, as one actionable element; adding an `onClickLabel` to the row as well would duplicate the action announcement. This satisfies R2.10's "the chevron SHALL have a content description" and R2.6's choice of target in one layout.

A broken passkey keeps the row's **structure** — two lines, chevron, openable, tappable on the same terms (M12) — but is **recognisable as broken from the row alone** (M8): its normalized name is struck through (M9, §8.5). This supersedes this design's earlier revision, which left brokenness visible only in the detail card; that would have made a broken passkey indistinguishable in the list once the pills moved to the card, since the red "Broken – delete" chip is today the only cue. The pill itself stays in the card — where, under M13, it explains the state instead of deleting — and the delete action is the card's top bar: the row marks the state, the card explains it and offers the remedy (R2.8). §11.4 keeps the delete path two taps away.

No extra parameter is needed for this: `CredentialRow` passes the whole `item`, so `CredentialHeader` reads `item.hasKey` itself (§8.1). A broken row that is also attested shows the struck name **and** its `🪪`, per §8.5's marker rule.

## 10. Navigation and screen state (R4.10, M5)

### 10.1 Mechanism (D11)

No navigation library is added — the project has none, and three destinations do not justify one. The existing pattern in `MainActivity` (a state value selects the screen) is extended by one composable that owns the credentials area:

```kotlin
// ui/credentials/CredentialsRoute.kt
@Composable
fun CredentialsRoute(
    items: List<CredentialItem>?,
    onDelete: (CredentialEntity) -> Unit,
    onOpenSetup: () -> Unit,
) {
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val selected = items?.firstOrNull { it.entity.credentialId == selectedId }

    // The shown passkey can vanish by exactly two routes: deleted from the detail screen's top
    // bar, or replaced by insertReplacing on re-registration. A vanished Keystore key is NOT one
    // of them — that row stays, with hasKey = false (see the bullet below), so this effect must
    // never gain a hasKey clause.
    LaunchedEffect(items, selectedId) {
        if (selectedId != null && items != null && selected == null) selectedId = null
    }
    BackHandler(enabled = selected != null) { selectedId = null }

    if (selected != null) {
        CredentialDetailScreen(selected, onBack = { selectedId = null }, onDelete = onDelete)
    } else {
        CredentialListScreen(
            items,
            listState,
            onOpen = { selectedId = it.entity.credentialId },
            onOpenSetup = onOpenSetup,
        )
    }
}
```

`MainActivity` changes by one call: `CredentialsRoute(items, onDelete = vm::delete, onOpenSetup = { showOnboarding = true })`. The view model, the repository and the flow are untouched, so the detail card observes the same `observeAll()` source as the list and a sign-in that raises the counter is reflected without a restart (R4.11).

Why this satisfies R4.10 point by point:

- **Rotation and process death.** `MainActivity` declares no `configChanges` (verified in `AndroidManifest.xml` — only the two provider activities do), so it is recreated on rotation; `rememberSaveable` with a `String?` uses the default bundle saver, so the selected id is restored in both cases. To be precise about the precedent: this is **stricter** than what `MainActivity` does today, not a copy of it — its `showOnboarding` is a plain `mutableStateOf` re-initialised from `SharedPreferences` in `onCreate`, so it does not actually survive rotation as state. The state-driven *screen-switching idiom* is what is being reused; the saveability is new and better, and `showOnboarding` is deliberately left alone (R6.1 — not this spec's business).
- **Back.** `BackHandler` (from `activity-compose`, already a dependency) is enabled only while the detail is open, so back from the list still leaves the app as today. The top bar's back arrow calls the same lambda. Gated on `selected`, not on `selectedId`: during the loading window the list screen is on screen, so back must behave as it does on the list (leave the app) rather than silently discarding a retained id.
- **Scroll position.** `rememberLazyListState()` lives in `CredentialsRoute`, which stays in composition while the detail screen is shown, so the list returns to its previous offset. (Leaving the credentials area entirely for the info page still resets it — that is today's behaviour and not a regression.)
- **The passkey disappears.** `selected` is recomputed from the observed list, so a row that is deleted from this screen's top bar, or replaced by `insertReplacing` on re-registration, makes the effect clear the id and the list reappears. Those are the only two routes by which a row leaves `observeAll()` (verified in `CredentialRepository`). No error message: the list *is* the answer to "it is gone".
- **The Keystore key vanishes while the card is open.** The row is **NOT** removed — `CredentialListViewModel` keeps it and sets `hasKey = false`. The detail screen stays open on the same `credentialId` and re-renders as broken: struck name in the shared header (§8.5) and the red "Broken" status pill instead of the security-level pill (§11.2, M11), with delete still in the top bar. The selection is **NOT** cleared for brokenness; `CredentialsRoute`'s `LaunchedEffect` keys off `selectedId` not being in `items` and must **NOT** gain a `hasKey` clause. Timing caveat: `hasKey` is recomputed only on an `observeAll()` emission, so the flip becomes visible on the next emission or after re-entering the credentials area — today's behaviour, deliberately unchanged (R6.1).
- **Still loading.** While `items == null` (first composition, or after process death) a retained id cannot be resolved yet; the list screen's spinner shows, the id is kept, and the detail screen appears as soon as the rows arrive.

### 10.2 Rejected alternatives

An inline expansion, a bottom sheet and a dialog are excluded by M5. `androidx.navigation:navigation-compose` was considered for the back stack and `SaveableStateHolder`; rejected for a new dependency, a `NavHost` rewrite of `MainActivity` and a second screen-switching idiom alongside `showOnboarding`.

### 10.3 Top app bar

```kotlin
TopAppBar(
    title = {
        Text(
            item.entity.normalizedName(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    },
    navigationIcon = {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
        }
    },
    actions = {
        IconButton(onClick = { confirmDelete = true }) {
            Icon(
                Icons.Filled.Delete,
                stringResource(R.string.delete),
                tint = MaterialTheme.colorScheme.error,
            )
        }
    },
)
```

The back arrow is top-left as M5 requires. The list's trick of putting the logo in the `title` slot (to deny it a touch target) is not copied here, because the `navigationIcon` slot is now in use and the card below already shows the chip.

**The title is the normalized name (M17).** `normalizedName()` is the same pure call the shared header makes one line further down (§6.2, §8.1), so the top bar and the header cannot disagree; the name repeated twice on one screen is **intentional and approved**, not a defect. There is no empty-name fallback because there is no empty name: R3.5's fallback chain ends in an `ifBlank`. The static `detail_title` string is deleted rather than left unread, following D17 — an unread string is an `UnusedResources` lint warning, and the gate allows none.

**Not struck through, even when broken (M17).** The title is a plain `Text` in the default M3 title style. The strike-through cue stays where M9/D21 put it: `brokenCue()` is `private` in `CredentialHeader.kt` and stays private, so no struck `TextStyle` or `AnnotatedString` can reach this slot. On a broken passkey the header's name line below is struck and this title is not — that difference is the specified behaviour, not an inconsistency.

**Ellipsis and tint.** The M3 title slot sets neither `maxLines` nor `overflow`, so a long name (up to 64 characters) needs both explicitly, giving one line with a trailing ellipsis. The delete icon takes `tint = MaterialTheme.colorScheme.error`: `Theme.kt` adopts the device's dynamic light and dark schemes wholesale, so the `error` role is tone-correct in both themes from one expression, whereas a hard-coded red would be wrong — `colors.xml` is generator-owned (D10). `IconButtonDefaults.iconButtonColors` would buy nothing, since this button is never disabled. The content description and the `confirmDelete = true` behaviour are unchanged, so M14's delete path is untouched.

## 11. The detail card (R4)

### 11.1 Screen signature, state and structure (R4.7)

`ui/credentials/CredentialDetailScreen.kt` declares the whole screen. It is a stateless-input screen: the `CredentialItem` is passed in from `CredentialsRoute` (§10.1), which recomputes it from the observed flow, so the detail card is live (R4.11); the only state the screen owns is which explanation is open and whether the delete confirmation is up. Both are plain `remember` — a rotation closes either one, which is harmless because neither has a side effect.

```kotlin
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
// ExperimentalMaterial3Api: TopAppBar, BasicAlertDialog. ExperimentalLayoutApi: FlowRow in Pills (§2, §11.2).
@Composable
fun CredentialDetailScreen(
    item: CredentialItem,
    onBack: () -> Unit,
    onDelete: (CredentialEntity) -> Unit,
) {
    var explain by remember { mutableStateOf<PillExplanation?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    Scaffold(topBar = { /* §10.3 — back arrow, title, delete action */ }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
        ) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    CredentialHeader(item, showChevron = false)
                    Spacer(Modifier.height(12.dp))
                    Column(
                        Modifier.padding(start = headerIconSize() + HEADER_GAP),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Pills(item, onExplain = { explain = it })
                        PropertyTable(item)
                    }
                }
            }
        }
    }

    // The delete confirmation, moved verbatim from CredentialListScreen (D13) — same strings,
    // same rpId + user text, same button order. Only the host screen changes.
    // It is shown for EVERY passkey, broken ones included: no !hasKey shortcut here (M15).
    if (confirmDelete) {
        val entity = item.entity
        val user = entity.displayUser(stringResource(R.string.unnamed_account))
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(stringResource(R.string.delete_confirm, entity.rpId, user)) },
            confirmButton = {
                TextButton(onClick = { onDelete(entity); confirmDelete = false; onBack() }) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    explain?.let { /* §12.2 — the explanation dialog */ }
}
```

**The confirmation is unconditional (M15).** `confirmDelete` is the *only* gate in front of `onDelete(entity)`, and it is never bypassed — not for a broken passkey either. The maintainer raised skipping it on broken rows and rejected that (*"2. agreed, keep it"*), so the implementation must contain no `if (!item.hasKey)` branch that deletes straight away, and the dialog keeps naming the real rpId for broken rows as well: the credential is dead locally, but the relying party may still hold a stale registration, and this dialog is the user's last sight of which site still needs cleaning up — the only remaining action a broken credential allows. This screen owns the invariant, because it is the single place that can set `confirmDelete = true` (§10.3's top-bar action) and the single place that calls `onDelete`; `Pills(...)` cannot reach either (M13, §11.2).

The two private children called above, with their signatures fixed here so §11.2 and §11.3 only fill in bodies:

```kotlin
@OptIn(ExperimentalLayoutApi::class)                                           // FlowRow
@Composable
private fun Pills(item: CredentialItem, onExplain: (PillExplanation) -> Unit)   // §11.2

@Composable
private fun PropertyTable(item: CredentialItem)                                // §11.3
```

`Pills` carries its own `@OptIn(ExperimentalLayoutApi::class)` for the `FlowRow` of §11.2 as well, because a declaration-level `@OptIn` on `CredentialDetailScreen` does not cover a sibling top-level declaration; the marker is listed in §2's table and is only a redundant-annotation warning if `FlowRow` has become stable in the resolved BOM (no `-Werror`, verified).

`Pills` takes **no** `onDelete`: under M13 no pill deletes anything, so the only route to `confirmDelete = true` is the top bar's delete action (§10.3). Both functions take the `CredentialItem` and start by unpacking it, so the bodies in §11.2 and §11.3 can read the stored columns directly:

```kotlin
val e = item.entity                                                      // first line of both bodies
val dateFormat = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }   // PropertyTable only
```

`Pills` additionally reads `item.hasKey`, which is why it takes the item rather than the entity (§8.1).

On confirm the screen calls `onDelete(entity)` and then `onBack()`, so it leaves immediately rather than lingering on a row that is about to vanish; `CredentialsRoute`'s `LaunchedEffect` would clear the id anyway (§10.1), so the explicit `onBack()` is belt-and-braces and makes the transition immediate instead of waiting for the next flow emission.

The indent is `headerIconSize() + HEADER_GAP` — the very values the header uses — so the pills and the table line up with the normalized name and the username, not with the icon, and the icon occupies its own column at the top left (R4.7, AC14). The outer `verticalScroll` keeps the card usable at large font scales, where the table grows.

### 11.2 Pills (R4.3, R5.1, R5.4, R5.7, M13, D16)

A `FlowRow` with `horizontalArrangement = Arrangement.spacedBy(8.dp)`, so two chips wrap instead of overflowing at large font scale. Every chip here is a **status pill that explains itself on tap**; none of them performs an action (M13):

1. If `item.hasKey`: an `AssistChip` labelled with `e.securityLevel.label` (*StrongBox* / *TEE* / *Secure hardware*), whose `onClick` is `onExplain(PillExplanation.of(e.securityLevel))`.
2. **Else** (`!item.hasKey`): an `AssistChip` labelled `R.string.broken_pill` ("Broken"), keeping today's `errorContainer` / `onErrorContainer` colours unchanged, whose `onClick` is `onExplain(PillExplanation.BROKEN)`. It **neither deletes nor opens the delete confirmation** — deletion lives in the top app bar (D13, §10.3).
3. `PillExplanation.ofAttested(e.attestation)?.let { attested -> … }`: an `AssistChip` labelled `R.string.attestation_pill` ("Attested"), to the **right** of chip 1 or 2, whose `onClick` is `onExplain(attested)`. For `NONE` the lookup is `null` and the chip is absent.

   **One pill, two explanations (M16).** The label is `attestation_pill` for both attested variants — there is no second pill and no suffixed label — while `ofAttested` returns `ATTESTED` for `ANDROID_KEY` and `ATTESTED_VIA_CLIENT` for `ANDROID_KEY_VIA_CLIENT`, so the *sentence* differs and the *label* does not (§12.1, §13). Routing both the chip's presence and its explanation through that single lookup is what keeps them in step: a hard-coded `PillExplanation.ATTESTED` behind an `isAttested` guard would need two edits to stay consistent. `isAttested` itself is untouched and still covers both variants, so the `🪪` name marker (R2.3) and the `🪪 ` prefix on the `Attestation tag:` value (R4.2) are unchanged; `PillExplanationTest` pins `ofAttested(tag) != null` ⇔ `tag.isAttested` so the presence rule cannot drift from that predicate (§15).

**Chip 2 is the one place where R6.1's no-behaviour-change rule is overridden, deliberately and only here (M13, R5.7).** Two things change from today: the `onClick`, which stops opening the delete confirmation, and the label string, which stops promising deletion (`broken_delete` → `broken_pill`, §13). The error colours, and therefore the severity cue, are untouched. This is a settled maintainer decision; it must not be recorded as a defect, and D14/M10, which said the opposite, are marked superseded in §0.
The repair path is not removed by it: D13 had already moved deletion to this screen's top app bar with its confirmation dialog, so delete is reachable from the same screen without the chip, and §11.4's two-tap count is unaffected.

**Chips 1 and 2 are an if/else, exactly as today — never both (M11).** Verified in `CredentialListScreen.kt`: the security-level chip and the broken chip are already mutually exclusive on `item.hasKey`, so a broken passkey shows the broken pill *instead of* its StrongBox/TEE pill. That replacement is preserved verbatim; showing both would be a behaviour change M11 forbids.

The consequence, stated plainly rather than discovered later: **on a broken passkey there is no security-level pill, so no security-level explanation is reachable for it** — but, under M13, the broken pill now has an explanation of its own, so the slot is not mute. The attestation pill and the whole property table are unaffected: a broken row still shows its "Attested" pill and still lists `Attestation tag:`, `Created:`, `URL:` and the rest. No information that today's card displays is lost (§11.4 accounts for it).

*Non-blocking observation, recorded once and not acted on:* showing the security-level pill **and** the broken pill together would let a user see what the lost key was protected by, which has some forensic value on a device whose lock screen was removed. It is not done, because M11 settles it. This observation is not a finding and must not be raised as one. (M13's explanation text may, as R5.7 explicitly permits, name the stored `securityLevel`; §13 keeps the generic "secure hardware" wording, which is always true — see the note there.)

**Accessibility: resolve strings *outside* the `semantics` lambda.** A `semantics {}` block is a `SemanticsPropertyReceiver.() -> Unit`, **not** a `@Composable` scope, so `stringResource` cannot be called inside it; and `e.securityLevel.label` is a `@StringRes Int` (verified: `keystore/SecurityLevel.kt` declares `enum class SecurityLevel(@param:StringRes val label: Int)`), so it must be resolved before it is formatted into `pill_a11y`. Each pill therefore hoists two values first — the visible label, then the description built from it:

```kotlin
val levelLabel = stringResource(e.securityLevel.label)
val levelDesc = stringResource(R.string.pill_a11y, levelLabel)
AssistChip(
    onClick = { onExplain(PillExplanation.of(e.securityLevel)) },
    label = { Text(levelLabel) },
    modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = levelDesc },
)
```

which announces "StrongBox. Tap to learn what this means." on an element `AssistChip` already exposes with `Role.Button` (R5.6). The **identical two-line hoist** applies to the attestation pill (`stringResource(R.string.attestation_pill)`) and to the broken pill (`stringResource(R.string.broken_pill)`), the latter keeping its `colors = AssistChipDefaults.assistChipColors(containerColor = …errorContainer, labelColor = …onErrorContainer)` from today's code. All three pills thus carry the same `pill_a11y` treatment, as R5.7's last bullet requires.

**Touch target, with a decision rule rather than an assumption.** The target must be ≥ 48 dp (R2.10). The intended expression is `Modifier.minimumInteractiveComponentSize()`, which reserves a 48 dp target without changing the chip's visual height. That symbol's presence and stability in the material3 resolved by BOM `2026.09.00` cannot be verified from this repo, so the implementer applies the first of **two** branches that holds on the first build — both decidable by the compiler:

1. If `Modifier.minimumInteractiveComponentSize()` resolves in the material3 the BOM pulls in and is not deprecated, apply it to **every** pill — it reserves a 48 dp target without changing the chip's 32 dp visual height.
2. Else apply `Modifier.sizeIn(minHeight = 48.dp)` (`androidx.compose.foundation.layout.sizeIn`, no opt-in), noting explicitly that this grows the chip visually to 48 dp rather than only its hit area; accepted as the fallback, not a redesign.

No "add nothing" branch: whether the resolved `AssistChip` already reserves 48 dp cannot be decided from this repo, and getting it wrong silently ships a 32 dp target. (`AssistChip`'s container is 32 dp high, and `minimumInteractiveComponentSize()` exists precisely because chips reserve no 48 dp target — so "it is already handled" is not a premise this design is willing to rest on.) Branch 1 needs `@OptIn(ExperimentalMaterial3Api::class)`, which §11.1's file annotation already carries for `TopAppBar`, only if the compiler demands it.

Whichever branch applies, **device check 32 judges the result against its touch-target clause** (§16.2); the choice between the two is an implementation detail, not a redesign, and does not need to come back for review.

### 11.3 The property table (R4.4, R4.8, R4.12, D12)

Five rows in this order, label then value: `Created:`, `Last used:`, `Sign counter:`, `Attestation tag:`, `URL:`.

```kotlin
val e = item.entity
val dateFormat = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
val rows = listOf(
    stringResource(R.string.label_created) to dateFormat.format(Date(e.createdAt)),
    stringResource(R.string.label_last_used) to
        (e.lastUsedAt?.let { dateFormat.format(Date(it)) } ?: stringResource(R.string.never)),
    stringResource(R.string.label_sign_counter) to e.signCount.toString(),
    stringResource(R.string.label_attestation_tag) to tagValue(e.attestation),
    stringResource(R.string.label_url) to e.rpId,
)
val style = MaterialTheme.typography.bodySmall
val measurer = rememberTextMeasurer()
val density = LocalDensity.current
BoxWithConstraints {
    val widest = remember(rows, style, density) {
        with(density) { rows.maxOf { measurer.measure(it.first, style).size.width }.toDp() }
    }
    val labelWidth = minOf(widest, maxWidth / 2)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        rows.forEach { (label, value) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(label, Modifier.width(labelWidth), style = style,
                     color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, Modifier.weight(1f), style = style)
            }
        }
    }
}
```

This is a true two-column layout: every label occupies the same measured width, so all values start at the same x and are **left**-aligned in a shared value column, and a long value — typically the `URL:` row — wraps inside that column while its label stays put. Two alternatives were rejected: `Arrangement.SpaceBetween` (right-ragged values, not a column), and a labels-`Column` beside a values-`Column` (rows desynchronise as soon as one value wraps). The 50 % cap keeps the value column usable at extreme font scales; a capped label wraps rather than being clipped.

Values follow G1a-R2.1 unchanged (R4.12): `DateFormat.getDateInstance(DateFormat.MEDIUM)` in a `remember`, `never` for a null `last_used_at`, and `signCount.toString()` — `Long.toString` is ASCII digits without grouping in every locale. `tagValue` applies the marker prefix from a resource:

```kotlin
@Composable
private fun tagValue(tag: AttestationTag): String {
    val label = stringResource(tag.label())
    return if (tag.isAttested) stringResource(R.string.attestation_tag_marked, label) else label
}
```

`URL:` shows `e.rpId` verbatim — the real rpId, never the normalized name (R4.8). The private `@StringRes AttestationTag.label()` helper moves here from the list screen; the three display strings are unchanged (G3a-R2.8, AC13).

### 11.4 Where every element of today's card ends up (R4.9, AC15)

| Element today | Row | Detail card | Note |
|---|---|---|---|
| `rpId` (titleMedium) | — | `URL:` table row | Replaced in both headers by the normalized name (R3.1) |
| Username (`displayUser`) | line 2 | header line 2 | Same composable, same fallback chain |
| Normalized name | line 1 | header line 1 | New |
| `🪪` marker | line 1 | header line 1 | New, same rule in both (§7) |
| Security-level pill | — | pill 1 | Tappable now (R5.1); no room in a two-line row (R5.4) |
| "Broken – delete" chip | — | pill 1 (when `!hasKey`, **instead of** the security-level pill), relabelled "Broken" | Becomes a tappable **status** pill that explains itself; it no longer deletes and no longer opens the confirmation (M13, M11). Error colours unchanged. The delete it used to offer is the top bar action one row below in this table, so the remedy is not lost |
| Broken **state** (as distinct from its chip) | line 1, struck-through name | header line 1, struck-through name | New (M8, M9). The state may not move with its chip: it tells the user the passkey cannot sign in at all, so the row must show it (R2.8) |
| Attestation pill "Attested" | — | pill 2 (when attested) | New (R4.3) |
| "Created …" | — | `Created:` row | `:` added, value aligned |
| "Last used …" | — | `Last used:` row | `:` added |
| "Sign counter: N" | — | `Sign counter:` row | Label/value split |
| "Attestation tag: …" | — | `Attestation tag:` row | `🪪 ` prefix when attested; `none` unchanged |
| Trailing delete `IconButton` | — | top bar action | Same icon, same content description |
| Delete confirmation dialog | — | detail screen | Still shows the rpId and the user (D13), and is shown for **every** passkey, broken ones included — never skipped (M15) |
| Chevron | right, centred | — | New (R2.5) |

Nothing is dropped. Deleting any passkey, broken or not, takes two taps from the list — the row, then the **top bar's** delete action (never a pill, M13) — and the confirmation then appears, for a broken passkey exactly as for a healthy one (M15); on confirm the screen calls `onDelete(entity)` and `onBack()`, and the row's disappearance from the observed list is what finally removes it everywhere (§10.1).

## 12. Pill explanations (R5, M2)

### 12.1 States

`ui/credentials/PillExplanation.kt` — in the UI package because `keystore/SecurityLevel.kt` must not change (AC22):

```kotlin
enum class PillExplanation(@param:StringRes val title: Int, @param:StringRes val body: Int) {
    STRONGBOX(R.string.security_level_strongbox, R.string.explain_strongbox),
    TEE(R.string.security_level_tee, R.string.explain_tee),
    SECURE_HARDWARE(R.string.security_level_unknown_secure, R.string.explain_unknown_secure),
    ATTESTED(R.string.attestation_pill, R.string.explain_attested),
    ATTESTED_VIA_CLIENT(R.string.attestation_pill, R.string.explain_attested_via_client),
    BROKEN(R.string.broken_pill, R.string.explain_broken);

    companion object {
        fun of(level: SecurityLevel): PillExplanation = when (level) {
            SecurityLevel.STRONGBOX -> STRONGBOX
            SecurityLevel.TRUSTED_ENVIRONMENT -> TEE
            SecurityLevel.UNKNOWN_SECURE -> SECURE_HARDWARE
        }

        fun ofAttested(tag: AttestationTag): PillExplanation? = when (tag) {
            AttestationTag.ANDROID_KEY -> ATTESTED
            AttestationTag.ANDROID_KEY_VIA_CLIENT -> ATTESTED_VIA_CLIENT
            AttestationTag.NONE -> null
        }
    }
}
```

Exactly six states, exactly six texts (R5.2, M16): StrongBox, TEE, "Secure hardware", attested via an app caller, attested via a WebAuthn client, and broken. The title is the pill's own label resource, reused — so a renamed pill can never disagree with its explanation title. `@param:StringRes` matches the style `SecurityLevel` already uses.

**Why the label is shared but the text is not (M16).** `ATTESTED` and `ATTESTED_VIA_CLIENT` are given the *same* `title` resource, `attestation_pill`, which is precisely what implements "Pill unchanged, explanation text differs": the user sees one "Attested" pill and one explanation headed "Attested", and only the sentence below it depends on the stored tag. Six constants rather than a parameter on one constant keeps the type a plain enum of `(title, body)` pairs, so the shared title is a fact a unit test can assert (`direct.title == viaClient.title`, `direct.body != viaClient.body`) instead of a convention. The split is confined to the explanation **lookup**: `data/isAttested` is not touched, so nothing that keys off "is this attested at all" — the `🪪` marker, the `🪪 ` tag prefix, the chip's presence — can diverge.

`ofAttested(tag)` is total over the three `AttestationTag` values and returns `null` exactly for `NONE`, which is what makes it the single source of both the chip's presence and its explanation (§11.2 chip 3).

**`BROKEN` is a state of its own, and it is maintainer-settled (M13, R5.7).** The broken chip is a **status** pill, not an action chip: tapping it opens the same buttonless explanation surface as the others (§12.2) and does not delete, does not open the delete confirmation and has no other side effect. The earlier position — recorded here as D14 and relayed as M10 — was the opposite, and is superseded; its rationale ("an explanation would remove the repair path") is void, because D13 had already moved deletion to this screen's top app bar, where it stays reachable independently of the pill. R6.1 is deliberately overridden for this one chip, which R5.7 states in terms. Neither the reversal nor R6.1 may be raised against this design.

`of(level)` stays total over the three `SecurityLevel` values and is **not** extended to brokenness: `BROKEN` is selected by the `!item.hasKey` branch in §11.2, not by a security level, which keeps the two signals (a stored column vs. a computed Keystore fact) separate exactly as §7 keeps the attestation marker separate from `hasKey`.

### 12.2 The dialog (M2, D15)

```kotlin
explain?.let { state ->
    val title = stringResource(state.title)
    val body = stringResource(state.body)
    val a11y = stringResource(R.string.explain_a11y, title, body)   // "%1$s. %2$s"
    BasicAlertDialog(onDismissRequest = { explain = null }) {
        Surface(
            shape = AlertDialogDefaults.shape,
            color = AlertDialogDefaults.containerColor,
            tonalElevation = AlertDialogDefaults.TonalElevation,
            modifier = Modifier
                .clickable(
                    onClick = { explain = null },
                    onClickLabel = stringResource(R.string.explain_dismiss),
                )
                .semantics(mergeDescendants = true) { contentDescription = a11y },
        ) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(body, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
```

All three dismiss paths of M2: `onDismissRequest` covers the scrim tap **and** system back; the `clickable` surface covers a tap on the explanation itself. There is **no** button of any kind — which is why `BasicAlertDialog` is used rather than `AlertDialog`, whose required `confirmButton` slot would leave an empty button row. Dismissing sets one state value to `null` and has no other effect (R5.3).

**Accessibility (R5.6).** The requirement is explicit that "the explanation surface SHALL carry a content description, since it has no button to focus", and it is satisfied literally — but composed so that the description *carries* the information rather than hiding it. `Surface` + `clickable` makes the whole explanation one focusable, actionable element; `onClickLabel` announces "Close explanation" as the action. The `contentDescription` on the merged node is `explain_a11y` = `"%1$s. %2$s"` filled with the same title and body resources the surface displays, so TalkBack reads "StrongBox. This passkey's key is kept in this phone's separate security chip (StrongBox)." as one focus stop.

The naive form — a bare `contentDescription` of something like "Explanation" on the surface — is what must be avoided: because the node merges its descendants, such a description would *replace* the title and body in the announcement, leaving a screen-reader user with the fact that an explanation exists and no way to hear it. Composing the description from the two displayed strings avoids that failure mode while still putting a description on the surface. The formatting lives in `strings.xml` (`explain_a11y`, §13) rather than in Kotlin string concatenation, per R5.5, so the sentence separator stays translatable.

The state is `var explain by remember { mutableStateOf<PillExplanation?>(null) }` — plain `remember`, so a rotation closes the explanation. That is harmless (dismissal has no side effect) and avoids a custom `Saver` for an enum.

## 13. Strings (R5.5, R2.10, D17)

No display string is hard-coded in a composable; the `🪪` marker and its prefix are resources too, so the emoji appears in exactly one place per use.

Removed — **five** (D17). Four are replaced by label-only strings: `created_on`, `last_used_on`, `sign_count`, `attestation_label`. The fifth is `broken_delete` ("Broken – delete"), replaced by `broken_pill` under M13: the pill no longer deletes, so its label may not keep promising it. Each is removed rather than left in place, because `lintDebug` reports an unused resource.

**Removed additionally by M17 — a sixth:** `detail_title` ("Passkey"). The detail screen's title is now the normalized name (§10.3), so the string has no reader left, and by the same D17 rule it is deleted rather than kept: an unread string is an `UnusedResources` warning, and the gate allows none.

Added, under the existing *Credential list* comment block:

| Name | Value |
|---|---|
| `back` | `Back` |
| `open_details` | `Open details` |
| `attestation_marker` | `🪪` |
| `name_marker_a11y` | `%1$s, attested` |
| `name_broken_a11y` | `%1$s, broken` |
| `name_broken_attested_a11y` | `%1$s, attested, broken` |
| `attestation_tag_marked` | `🪪 %1$s` |
| `label_created` | `Created:` |
| `label_last_used` | `Last used:` |
| `label_sign_counter` | `Sign counter:` |
| `label_attestation_tag` | `Attestation tag:` |
| `label_url` | `URL:` |
| `attestation_pill` | `Attested` |
| `broken_pill` | `Broken` |
| `pill_a11y` | `%1$s. Tap to learn what this means.` |
| `explain_dismiss` | `Close explanation` |
| `explain_a11y` | `%1$s. %2$s` |
| `explain_strongbox` | `This passkey's key is kept in this phone's separate security chip (StrongBox).` |
| `explain_tee` | `This passkey's key is kept in this phone's trusted execution environment (TEE).` |
| `explain_unknown_secure` | `This passkey's key is kept in this phone's secure hardware, but KeltKey could not tell which kind.` |
| `explain_attested` | `At registration KeltKey attested this passkey's key with a certificate chain from the phone's secure hardware, and that statement is part of the registration KeltKey returned.` |
| `explain_attested_via_client` | `At registration KeltKey attested this passkey's key with a certificate chain from the phone's secure hardware and handed it to the browser, which may pass it on or drop it.` |
| `explain_broken` | `This passkey is still listed in KeltKey, but its key in the phone's secure hardware is gone, so it can no longer sign in.` |

**Twenty-three added, five removed** — the twenty-one of the previous revision plus M13's `broken_pill` and `explain_broken`, against the four label replacements plus `broken_delete`. **M16/M17 then amend that by +1 added, −1 removed and 1 reworded**: `explain_attested_via_client` added, `detail_title` removed, `explain_attested` reworded — so the running total is **twenty-three added, six removed**, which is the table above. `explain_a11y` and `pill_a11y` are format-only and `attestation_tag_marked` is prefix-only: they carry no new wording of their own, which is deliberate — a screen-reader user hears exactly the sentence a sighted user reads, and there is no second copy of a text to fall out of sync (or out of translation).

The three `name_*_a11y` strings are the exception that R2.10 forces: the strike-through and the `🪪` are visual-only, so their meaning exists **nowhere** in the visible text and has to be worded for a screen reader. They are kept as three whole phrases rather than two composable fragments so a translator can order "attested" and "broken" naturally in any language (§8.5, D24). `broken_marker` (`❌`) is deliberately **not** added — it belongs only to the flipped variant M9 allows, and an unused resource would be flagged by `lintDebug`.

`explain_broken` is worded to R5.7's three constraints: it states that the passkey is still recorded in KeltKey but its non-exportable key in secure hardware is gone and can no longer sign in; it does **not** tell the user to delete it (the delete action sits in the same screen's top bar, so an instruction would be both redundant and a second call to action inside an explanation); and it claims nothing about what the relying party still believes, which KeltKey cannot know (R5.5). It uses the generic **"secure hardware"** rather than naming the stored `securityLevel`. R5.7 explicitly permits either; the generic wording is chosen as the default because it is true for all three stored levels, needs one string instead of a per-level set, and does not invite the reading that the key is still *in* StrongBox or the TEE — which is precisely what it is not.

Each explanation is one sentence about the state its pill shows and mentions no other state (R5.2).

**The two attested texts: what each may and may not claim (M16, R5.5, G3a-R3.6).** Both open on the same clause — "At registration KeltKey attested this passkey's key with a certificate chain from the phone's secure hardware" — so the tone matches the other four texts and the shared "Attested" pill reads as one concept with two endings.

- `explain_attested` (`ANDROID_KEY`) ends *"and that statement is part of the registration KeltKey returned."* It speaks only about **KeltKey's own response**, which is the one thing KeltKey knows for certain, and is true for both sub-cases behind this tag (a DAL-verified app caller, and a privileged caller that sent no `clientDataHash`). It still stops short of saying the **site** received anything.
- `explain_attested_via_client` (`ANDROID_KEY_VIA_CLIENT`) ends *"and handed it to the browser, which may pass it on or drop it."* It conveys the real uncertainty — KeltKey supplied the statement, a WebAuthn client took the registration onward, and that client may have removed it — **without** asserting any outcome at the site.

Two hard constraints on the via-client text, both deliberate. (1) It **must not name a device or a transport.** The `ANDROID_KEY_VIA_CLIENT` tag covers the cross-device hybrid/caBLE relay *and* a same-device privileged browser alike, so "on a computer", "by scanning a QR code", "cross-device" and "another device" would all be wrong half the time; the sentence is phrased around *the client passing the registration on*, which holds in both cases. (The long `attestation_explanation` text on the setup screen does mention the QR-code case — that is a different string describing the attestation *setting*, and it is unchanged.) (2) It **must not claim what the site received** (R5.5, G3a-R3.6, device check 25's finding): "may pass it on or drop it" states the possibilities and settles neither.

The word "browser" is reused because the shipped tag value already reads `android-key (handed to the browser)`, so the explanation and the `Attestation tag:` row say the same thing. The privileged-caller allowlist does hold two non-browsers (`com.google.android.gms`, `com.citrix.Receiver`), so "browser" is accurate for every case observed in goal 3a but not for a hypothetical Citrix registration; "the app or browser that registered it" was considered and rejected as longer and less consistent with the shipped tag string. The finer per-sub-case nuance stays where it already lives, in the `Attestation tag:` value. Label capitalisation follows the existing strings — "Sign counter:", not the request's incidental "Sign Counter" / "Attestatioin tag" (requirements assumption).

Unchanged and reused: `unnamed_account`, `security_level_*`, `attestation_tag_*`, `never`, `delete`, `cancel`, `delete_title`, `delete_confirm`, `setup_and_warnings`, `list_empty`, `app_name`. (`broken_delete` is **not** in this list any more — it is removed, see above.)

## 14. Failure behaviour, validation and invariants

### 14.1 External input validation

The only external inputs are two stored columns, both originally RP-supplied.

| Input | Required | Type / limits | Rule on failure |
|---|---|---|---|
| `rp_name` | optional as a *label* (the column is `NOT NULL`, but the value may be the rpId default) | `TEXT`; `JsonInput.clean`ed at registration, which strips `\p{Cc}` **only** and caps at 128 chars — format characters (`\p{Cf}`, incl. bidi overrides) and U+2028/U+2029 survive it | Trim; reject if empty, > 64 chars, containing any `\p{Cc}`/`\p{Cf}`/U+2028/U+2029 character, or equal to the rpId after canonicalising **both** sides → fall back to the rpId derivation (§6.2). Never truncated in the string; the UI ellipsizes |
| `rp_id` | required | lower-case DNS name, 1–253 chars, ≥ 2 labels, not an IPv4 literal — enforced by `webauthn/json/RpIdValidator` at registration | The display path re-trims, strips a trailing dot and lower-cases defensively, and is total: a single-label or empty value yields the value itself (§6.4). It never re-validates and never rejects a row |

### 14.2 Failure behaviour per operation

| Operation | Failure condition | Recoverable? | Caller / user sees | Logged |
|---|---|---|---|---|
| `normalizedName(rpId, rpName)` | none — total pure function, no I/O, no exceptions | — | always a `String`, non-empty for any rpId the validator accepted | no |
| `AttestationTag.isAttested` | none — exhaustive `when` | — | `Boolean` | no |
| Opening the detail screen | the selected id is no longer in the observed list (deleted from this screen's top bar, or replaced by `insertReplacing` on re-registration) | recoverable | the list reappears; no error surface, because the list is the correct answer | no |
| Detail screen open when the key vanishes | `hasKey` flips to `false`; the row stays | not a failure | the same card, now struck-through with the red "Broken" pill and its explanation; delete still in the top bar | no |
| Opening with the list still loading | `items == null` after process death | recoverable | the list's spinner, then the detail screen | no |
| Delete from the detail screen's top bar (the only delete affordance, M13) | `CredentialRepository.delete` already tolerates a failed Keystore delete and still removes the row; a DAO failure propagates in `viewModelScope` | unchanged from today | the row stays in the list; no new error UI | no — unchanged behaviour, deliberately not altered under R6.1. Recorded as an observation, not a change |
| Rendering `KeltKeyIconChip` | a missing or unparseable drawable | fatal, but only reachable as a build/packaging defect | crash on first render; caught immediately by device check 28 | no |
| Label measurement at extreme font scale | the widest label exceeds half the width | recoverable by design | label column capped at 50 % and the label wraps; values never clipped | no |
| Explanation dialog | rotation while open | recoverable | the explanation closes, no side effect | no |
| Hostile `rp_name` claiming another site (e.g. `google.com`) | spoofed label | mitigated, not prevented | the `URL:` row and the delete dialog always show the real rpId | no |
| Hostile `rp_name` using bidi/zero-width characters (e.g. `\u202Emoc.elpmaxe`) | visually reversed or invisibly split label | **prevented** | `DISALLOWED` rejects it, so the rpId derivation is used instead; the user never sees the crafted string (§6.2) | no |

**Logging policy:** this feature adds no `Log` call. Nothing here can fail in a way the maintainer would need to diagnose from logcat, the UI layer logs nothing today, and the `TAG = "KeltKey"` convention belongs to the authenticator and provider paths.

### 14.3 Invariants and their owners

| Invariant | Owner | Why there |
|---|---|---|
| Stored data is never written by this feature; `rp_name` is read-only | the data layer — no new write path exists, and `CredentialEntity`/DAO/repository are untouched | the only way to guarantee M6 is to add no writer at all |
| The rpId is a validated lower-case DNS name | `webauthn/json/RpIdValidator`, at registration | validation belongs at the trust boundary; the display layer must not duplicate or weaken it, so it only degrades gracefully |
| On the rpId branch, the name is always a label-aligned suffix of the rpId (never fabricated) | `data/NormalizedName.kt`, pinned by unit tests | it is a property of the pure function; testing it there is cheap and exact |
| On the `rp_name` branch, the name can never contain a control, format or separator character, so it cannot misrepresent its direction or boundaries | `data/NormalizedName.kt`'s `DISALLOWED`, pinned by the two spoofing tests of §15 | the display layer is the last point before a hostile string reaches a human; `JsonInput.clean` at the trust boundary is `\p{Cc}`-only and R6.1 forbids changing it |
| The normalized name is never empty for a valid rpId | `data/NormalizedName.kt` (final `ifBlank { rpId }`) | R3.5 is a property of the function, not of a screen |
| Marker, pill and tag prefix always agree | `AttestationTag.isAttested`, one exhaustive `when` read by all three | a single source makes disagreement impossible and a new tag a compile error |
| No pill ever performs an action: every chip's `onClick` is `onExplain(…)` and nothing else | `Pills(...)` in `CredentialDetailScreen.kt`, which takes **only** `onExplain` (§11.1) — there is no destructive lambda in scope to call | M13 turned the last action chip into a status pill; removing `onDelete` from the signature makes the invariant structural rather than a convention a later edit could break |
| The broken cue has exactly one presentation, in exactly one place | `brokenCue()` in `CredentialHeader.kt` (§8.5) | M9 is flippable by design; a cue spread across call sites could not be flipped in one line, and could drift between the list and the detail header |
| The visual cue and the screen-reader words never disagree | both are derived from the same `broken = !item.hasKey` in `CredentialHeader` (§8.5) | the style and the semantics are computed side by side from one boolean, so a struck row is always announced as broken |
| Row and detail header look identical | the single `CredentialHeader` composable | M4; there is literally no second copy to drift |
| The in-app white equals the launcher background | `values/colors.xml`, generated from `gen_logo.py`'s `BG`; the chip reads the same resource | one constant upstream of both, so no hex value is ever copied |
| Display strings live only in `strings.xml` | review plus `lintDebug` (`HardcodedText`) and a grep over the composables | the compiler cannot enforce it |

## 15. Testability (R7.1–R7.4, D19)

**JVM unit tests (JUnit 4, no new dependency).**

- `data/NormalizedNameTest.kt` — one test per rule and edge case of §6.4: the **nineteen** rows of that table, including the ccTLD cases, the unusable-`rp_name` rules (blank, rpId-equal, overlong, control character, **bidi override, zero-width space**), punycode, the uppercase/trailing-dot canonical-comparison path in **both** its reachable (name-side) and function-level-only (rpId-side) shapes, the single-label path, the documented `ac.de` limitation, and the degenerate empty input. These cover R3.2–R3.5 and R3.7 and AC8–AC10. Two of them are security tests rather than formatting tests and should be named as such: the `\u202E` and `\u200B` rows prove that a crafted `rp_name` cannot reach the header, which is what makes §6.3's second invariant — an `rp_name` label can never misrepresent its own reading order or boundaries — hold rather than be asserted.
- `data/AttestationTagTest.kt` — `isAttested` for all three tags, which is the rule behind the marker, the pill and the tag prefix (R2.3, R4.2, R4.3, AC5, AC13). R7.1 additionally requires **all six** tag × `hasKey` combinations to be pinned, so this file also asserts the composition the header consumes: for each of the six, the expected `(attested, broken)` pair, which is what decides the `🪪` and the strike-through. The two inputs are independent (`attestation` is a stored column, `hasKey` a computed signal), so the test is a plain truth table over two pure values and needs no Compose runtime. Where R2.8's cue is a style rather than a character, this is exactly the "boolean the composable consumes" that R7.1 asks to be covered.
- `ui/credentials/PillExplanationTest.kt` — the tag → explanation mapping of M16 (§12.1). Four tests pin: `ofAttested` maps `ANDROID_KEY` → `ATTESTED`, `ANDROID_KEY_VIA_CLIENT` → `ATTESTED_VIA_CLIENT` and `NONE` → `null`; the two attested constants **share** their `title` resource and **differ** in their `body` resource, which is M16's "pill unchanged, explanation text differs" expressed as an assertion rather than a convention; for every `AttestationTag`, `ofAttested(tag) != null` equals `tag.isAttested`, so the chip's presence rule cannot drift away from the predicate that also drives the `🪪` marker; and the enum has six constants with six distinct `body` resources. The enum is plain Kotlin holding `@StringRes` ints, so this needs no Android or Compose runtime either. Resource ints are compared with `assertTrue(a != b)` rather than `assertNotEquals`, which would bind to Kotlin's `(long, long)` overload. What it does **not** cover is the wording itself — that the two sentences obey R5.5 is a review and §13 matter, and their rendering is device check 32.

AC13's "unit test for the prefix rule" is satisfied by the `isAttested` truth table — the predicate that decides the prefix. The prefixing itself is a resource format (`attestation_tag_marked` = `🪪 %1$s`) applied in the `@Composable tagValue()` (§11.3), so it carries no testable logic; its rendering is device check 31.

All three files test pure Kotlin with no Android or Compose runtime, which is why §6, §7 and §12.1 put this logic outside the composables. The existing test suite is untouched and must still pass (R7.2); `./gradlew assembleDebug testDebugUnitTest lintDebug` must succeed (R7.3).

**Deliberately not automated** (R7.4): the two-line layout, the icon spanning both lines, the icon-column width of R4.7, the aligned value column, the white disc in light and dark theme and in the system passkey sheet, the chevron, the dialog's three dismiss paths, back navigation, rotation, scroll restoration, TalkBack output, and **the rendering of the strike-through itself** (that `TextDecoration.LineThrough` is drawn on the name and not on the username or the marker). The *rule* behind the cue is unit-tested as the six-case truth table above; only its pixels are a device check (36). Covering these needs `androidTest` plus a Compose UI test artifact and a device or emulator; the repo has no instrumented tests at all and R7.4 forbids introducing a framework for layout. They become device checks (§16.2) with a defined pass/fail outcome each.

**Generator reproducibility check (local, not CI) — owner of R1.2 and AC1.** AC1 calls this a "build check", but it cannot be one: the only CI job (`.github/workflows/build-apk.yml`) runs `./gradlew assembleDebug testDebugUnitTest lintDebug` and nothing else, has no Python step, and has neither `cairosvg` nor `pillow` — both of which `tight_viewbox()` imports. So it is an explicit implementer step, and `tasks.md` carries it as one:

> In the venv with `cairosvg` + `pillow`, run `python3 design/gen_logo.py`, then `git status --porcelain`. It must list **exactly** `design/logo.svg` and `app/src/main/res/values/colors.xml`. `ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`, `ic_logo.xml` and `design/logo-transparent.svg` must be **unchanged** (AC1, AC2). Record the verbatim output in the implementation report.

One caveat to record with that output rather than to debug: `tight_viewbox()` rasterises through cairosvg and pillow, and the versions that produced the committed `ic_logo.xml` viewbox are not pinned anywhere in the repo. A different venv could legitimately shift the cropped viewbox by a fraction and so dirty `ic_logo.xml` through no fault of this change. If that happens it is a **toolchain finding, not a regression of this spec**: report the diff, do not commit it, and do not adjust `BG` or the viewbox to chase it.

**Static checks**: `lintDebug` for `HardcodedText` and unused resources (which is also why D17 removes the four superseded strings), plus a grep for string literals in the new composables (AC16) and a diff review for the byte-identical files of AC2 and AC22.

## 16. Documentation, roadmap, versioning (R7.5–R7.8)

### 16.1 `design/README.md` and `README.md`

`design/README.md`: the `#E3E4EE` mention goes; the icon background is `#FFFFFF`, and the sentence explaining that the colour was "matched to the passkey sheet on a Pixel 7" is replaced by the reason it no longer is — the icon now reads as a clean white disc on the launcher and in the system sheet instead of tracking one phone's sheet colour (R1.4). The table and the regeneration instructions gain `app/src/main/res/values/colors.xml` as a generated file, with the rule that other app colours must go into a different values file (D10). The exact prose to edit, named here as §4.1 names the generator's comment: the sentence *"All three drawables are generated; change `gen_logo.py` and re-run it instead of editing them"* becomes *"All three drawables and `app/src/main/res/values/colors.xml` are generated; change `gen_logo.py` and re-run it instead of editing them"* — it is wrong as it stands once there are four generated files and one of them is not a drawable — and the file table gains an `app/src/main/res/values/colors.xml` row ("The `ic_launcher_background` colour, generated from `BG`; other app colours must go into a different values file").

`README.md`: the passkey-list passage gains the two-line rows, the normalized name, **the struck-through name that marks a broken passkey** (R7.5), the detail card and the tappable pill explanations — including that the red pill now reads "Broken" and explains itself instead of deleting, so a reader of the README is not left expecting the old "Broken – delete" affordance; the icon description gains the white background. Under M16/M17 it also gains the detail screen's top bar carrying the site's normalized name and a red delete action, and the "Attested" pill explaining itself differently depending on whether KeltKey's statement went to an app caller or was handed to the browser. Device checks 28–**36** are appended under *Maintainer-verified checks*, all ⬜. The attestation-tag bullet list stays as it is — the tag states and their display strings are unchanged.

### 16.2 Device checks 28–36 (⬜, appended under *Maintainer-verified checks*)

28 white disc on the launcher, in the system passkey sheet and in the list, light and dark theme · 29 two-line rows: icon spanning both lines, chevron centred at the right, `🪪` exactly on the attested rows, whole row tappable (M12) · 30 normalized name for a subdomain rpId, for a multi-label suffix, and for a site that supplied a name · **31 detail card: icon column, content aligned with the text, label/value table with `:` labels and an aligned value column, `URL:` showing the real rpId; plus (M17) the top app bar's title is the same normalized name as the header line below it — not "Passkey" — on one line and ellipsized when long, and the delete icon at the top right is red in **both** the light and the dark theme. The name appearing twice on the screen is **not** a defect** · **32 each of the six pill explanations — StrongBox / TEE / "Secure hardware", "Attested" in its two variants (M16) and "Broken" (M13) — opens with the pill's own label as its title and one sentence about that state only, has no button at all, and closes on a tap on the scrim, a tap on its own surface and system back, each with no side effect. The "Attested" pill must open **different** sentences on a passkey whose `Attestation tag:` row reads `android-key` and on one that reads `android-key (handed to the browser)` — that row is how the tester tells the two apart — while the pill's label and the explanation's title stay "Attested" on both; neither sentence may mention another device, a computer or a QR code, and neither may claim what the site received (R5.5). Each of the pills is comfortably tappable along its full height — check with Layout Inspector that the chip's semantics node is at least 48 dp tall, or tap just above and just below the visible chip edge and confirm the explanation still opens (§11.2, R2.10)** · 33 back arrow and system back return to the list with its scroll position, survives rotation, counter and "Last used" update after a sign-in · **34 delete a passkey and a broken passkey in two taps from the list — the row, then the top app bar's delete action — and confirm; the confirmation appears for the broken passkey too and is never skipped (M15), and no pill, including the red "Broken" pill, reaches the confirmation (M13). The check confirms that the delete path this spec builds works; what it does *not* judge is the two-tap cost, which is accepted (M14), or the absence of any row-level delete — no delete icon in the row, no swipe, no long-press — which is **deferred to a separate spec by M15**, not settled as never** · 35 TalkBack: site, account and "Open details" announced, icon silent, `🪪` announced as "attested", all three pills announced as actionable with "Tap to learn what this means" · **36 broken row (M8, M9, M13): the normalized name is struck through in the list and in the detail header, the username and the `🪪` are not struck, no `❌` appears anywhere, a broken *and* attested row shows both cues, the row is still tappable, and the detail card shows the red "Broken" pill *instead of* a security-level pill (so no security-level explanation is reachable) while the attestation pill and the table are intact. Tapping the "Broken" pill shows its one-sentence explanation and **deletes nothing** — the list is unchanged after dismissing it. On that detail screen the **top-bar title shows the normalized name unstruck while the header name below it IS struck** (M17); a struck title means the cue leaked out of `brokenCue()`. TalkBack announces the row as broken in words.**

Check 36 needs a broken passkey on purpose. `device-test.md` records how: removing the screen lock invalidates the Keystore keys, which is how a broken row arises in practice (see the `error_key_invalidated` string and the Goal 1 warnings), and the check wants one broken row that also carries an attestation marker so the two cues can be seen together.

`device-test.md` (written with `tasks.md`) details each with its pass condition and a defined outcome for every way it can fail (R7.6).

### 16.3 Roadmap and version

`ROADMAP.md` gains **3b. Passkey-list polish** nested under goal 3 after 3a, in the style of 1a and 3a (D18): white icon background, two-line rows with the normalized name and the attestation marker, the passkey detail card, and the tappable pill explanations. `versionCode` stays 2 (R7.8, AC24).

## 17. The brief's open questions, closed

1. **New navigation destination vs dialog/bottom sheet.** Settled by **M5**: a separate screen with a top-left back arrow. The mechanism is the existing state-driven composition extended with a `rememberSaveable` selected id, a hoisted `LazyListState` and a `BackHandler`, in a new `CredentialsRoute` composable (D11, §10.1). Back navigation, rotation, process death, scroll restoration and the "the passkey vanished while open" case all have defined behaviour in §10.1.
2. **What moves to the detail card.** Enumerated element by element in §11.4. Nothing is lost; delete stays two taps from the list, including for a broken passkey. One thing deliberately does **not** move: the broken *state*, which stays visible in the row as a strike-through even though its chip lives in the card (M8, §8.5).
3. **Do the provider's selector entries render a credential row and share the composable?** Settled by **M7** and verified in code: the sheet is rendered by the **system**. `KeltKeyCredentialProviderService` only supplies a `PublicKeyCredentialEntry` title, display name and `Icon.createWithResource(this, R.mipmap.ic_launcher)` — there is no Compose row to share. The file does not change, the normalized name is not applied there, and this is not follow-up work. The entries do inherit the white disc automatically, because only the colour behind the same drawable changes (§4.3).
4. **`rp.name` backfill vs NULL-plus-fallback.** Neither applies. Settled by **M6** and verified in §6.1: `rp_name` already exists as `TEXT NOT NULL` in schema version 1, the registration path writes it, and the DAO already delivers it to the UI. There is no new column, no migration, no `2.json`, no destructive fallback and no backfill; the column is read-only here. Because a stored name can still be useless as a label — most often because it *is* the rpId, which `Authenticator`'s `?: client.rpId` default makes indistinguishable from "no name sent" — the usability rules of D5 and the derivation of §6.3 remain mandatory (R6.5).

## 18. Maintainer input that arrived after a review

Eleven decisions (M8–M18) reached this design *after* a review was written, so none of them is a review finding. M8–M12 arrived after round 1 and were already folded in before round 2; **M13 arrived with round 2** — it is on disk as `requirements.md` R5.7, and round 2's finding 1 is precisely the report that this document had not yet caught up with it; **M14 arrived during the round-3 revision pass**, directly rather than through `requirements.md`, and is relayed into that document as decision 14; **M15 arrived after that pass**, answering the two questions M14 had left open, and is relayed as decision 15; and **M16, M17 and M18 arrived after the pull request was opened**, as maintainer feedback on the running build, and are relayed as decisions 16, 17 and 18. They are recorded here for sequencing clarity; the review responses follow in §19.

| Decision | What changed in this document |
|---|---|
| **M8** — broken state must be visible in the row | Reverses this design's earlier position that a broken row looks like any other. New §8.5; §9.2's paragraph rewritten; §11.4 gains a "broken state" row; §1 and §17.2 updated |
| **M9** — strike-through, not `❌` | §8.5 records the choice, its reasoning and its one-place implementation (D21); `brokenCue()` is named as that place and the `❌` flip is pre-wired as a commented line plus one unadded string |
| **M10** — broken chip keeps delete, no explanation | Confirmed the existing D14 at the time — and was itself **reversed by M13** in the next round. Both rows are now marked superseded in §0; nothing in this document rests on M10 |
| **M11** — security pill and broken chip stay mutually exclusive | §11.2 states the if/else and, plainly, its consequence: a broken passkey has no security-level pill, so no security-level explanation is reachable for it. One non-blocking observation recorded and not acted on |
| **M12** — whole row is the touch target | **Confirms** the existing D7; §9.2 and R2.6 now both read as settled |
| **M13** — the broken chip becomes a tappable status pill (arrived with round 2, as `requirements.md` R5.7) | **Reverses M10 and D14**, both now marked superseded in §0. `PillExplanation` gains a fifth constant `BROKEN` (§12.1); §11.2 chip 2 becomes a status pill with `onClick = onExplain(PillExplanation.BROKEN)` and the `onDelete` parameter leaves `Pills(...)` (§11.1, §11.2); `broken_delete` is replaced by `broken_pill` = "Broken" with the error colours kept, and `explain_broken` is added (§13 — 23 added, 5 removed); §1, §3, §11.4, §16.1 and device checks 32/34/36 refreshed. R6.1 is overridden for this chip only, by maintainer decision |
| **M14** — D13 accepted as this spec's delete path (arrived during the round-3 pass) | Requires **no design change**: it *closes* a question this design deliberately left open. D13's "stated plainly so the maintainer can object at device check 34" becomes an accepted, confirmed trade-off; §16.2's check 34 is now a confirmation that the path works rather than a decision point; §0.1 gains the M14 row with the verbatim quote; `requirements.md` gains decision 14. M13 is reaffirmed and D14's objection is definitively void. A first relay of M14 also said that no faster delete path may ever exist, that swipe-to-delete and long-press delete had been *offered and declined*, that neither was follow-up work and that their absence was not a usability gap; that was an over-statement, is **retracted**, and is now superseded by **M15** — swipe-to-delete is **deferred to its own separate spec**, uniform across all rows when that spec lands, with nothing designed or built for it here. The related "no confirmation on broken rows" idea is settled by M15 too: the confirmation is **kept**, on every row |
| **M15** — swipe-to-delete deferred to its own spec; the delete confirmation kept on every row, broken ones included (arrived after the round-3 pass) | Changes **nothing this spec builds** — it only replaces finality with deferral and closes one open question. §0.1 gains the M15 row and its two "open question" notes are replaced by settled ones; the M14 row's *offered and declined / not follow-up work / not a usability gap* wording is marked superseded; D13 now reads "offered and deferred to a separate spec (M15)" and states that the confirmation is required on every row, broken ones included, with its reason; §11.1 gains the unconditional-confirmation paragraph and names the screen as the owner of that invariant; §11.4's confirmation row and closing paragraph say the same; device check 34 adds the broken-row confirmation and reads the absent row-level delete, swipe and long-press as *deferred by M15* rather than settled as never; `requirements.md` gains decision 15, has decision 14's permanence corrected and its Out-of-scope bullet rewritten. No requirement, acceptance criterion or composable is affected |
| **M16** — the attested pill keeps one label, its explanation splits per variant (arrived after the PR was opened) | `PillExplanation` gains a **sixth** constant, `ATTESTED_VIA_CLIENT`, carrying the **same** `title` resource as `ATTESTED` so the pill's label stays single (§12.1); the companion gains `ofAttested(tag)`, and §11.2 chip 3 is rewritten around that lookup so the chip's presence and its sentence come from one place; `explain_attested_via_client` is added and `explain_attested` reworded, with §13 gaining the paragraph on what each attested text may and may not claim (no device, no transport, no claim about what the site received — R5.5, G3a-R3.6); §15 gains `PillExplanationTest.kt`; §3's file table, M13's count and §12.1's "exactly five" now read six; device check 32 covers six texts and asserts the two attested sentences differ. `data/isAttested`, the `🪪` marker and the `🪪 ` tag prefix are **untouched** |
| **M17** — the detail top bar shows the normalized name and a red delete icon (arrived with M16) | §10.3's snippet is replaced by the shipped code and gains three paragraphs: the title is `normalizedName()` (with the duplication against the header below recorded as intentional), it is **not** struck through on a broken passkey because `brokenCue()` stays private to `CredentialHeader.kt` (M9, D21), and it is single-line and ellipsized because the M3 title slot sets neither `maxLines` nor `overflow`; the delete icon takes `tint = MaterialTheme.colorScheme.error`, tone-correct in both of `Theme.kt`'s dynamic schemes, with its content description and `confirmDelete` behaviour unchanged, so M14's delete path still holds. `detail_title` is deleted under D17's rule and its §13 row removed; device checks 31 and 36 gain the title, the ellipsis, the icon colour and the unstruck-title-over-struck-header contrast. No requirement about the delete *path* changes |
| **M18** — all normalization work deferred to a future spec with a migration (arrived with M16/M17) | Changes **nothing this spec builds**. The known weak cases — `Keycloak` for Deutsche Bahn and REWE, `idcs-<hex>` for Oracle Cloud — are accepted as-is for this release; no corroboration rule, hex-run rejection, digit-ratio test, domain→brand map, network/favicon lookup or `Site name:` row is added. `data/NormalizedName.kt`, `NormalizedNameTest.kt`, D5, the §6.4 trace table, AC8 and M6 (version 1, exactly `1.json`) are **untouched**. §0.1 gains the M18 row; `requirements.md` gains decision 18 and an Out-of-scope bullet naming the future user-editable **Display Name** column as where this is solved |

Knock-on changes: `CredentialHeader` now takes `CredentialItem` instead of `CredentialEntity` (§8.1, because `hasKey` lives on the item, not the entity); two accessibility strings from M8/M9 and two more from M13 (§13 now adds 23 and removes 5); a sixth-case requirement in the attestation test (§15); device checks **32, 34, 36**; and `requirements.md` R2.3, R2.6, R2.8, R2.10, R5.2, R5.7, the glossary and decisions 9–12 back-ported so the committed requirements no longer read as open. Decision 9 was referenced in R2.8 without being defined in the decisions list; that dangling reference is closed. **One of the same kind existed on the `requirements.md` side and is now closed in this pass:** R5.7 was tagged *decision 12*, a number already taken by the touch-target decision, so the reversal has been added to that document's decisions list as **item 13**, R5.7's tag corrected, and AC6 / R4.9's stale "Broken – delete" label retagged to "Broken" — see the itemised list in the note under §0.1. This design's M1–M15 scheme is the canonical one; both documents now number the reversal 13 and neither has a dangling decision reference left.

None of these conflicts with a review finding; M13 *is* round 2's finding 1. No review fix was undone to accommodate them.

## 19. Responses to the design reviews

Three review rounds have been answered. Round 3 is the current one; the responses to rounds 2 and 1 are kept because their fixes are still load-bearing and a reviewer should be able to see that none of them was undone.

### 19.1 Round 3 (current)

Review: `.agents/tasks/passkey-list-polish/design-review.md` (verdict CHANGES_REQUESTED — 0 HIGH, 2 MEDIUM, 6 NIT; 2 blocking). All eight findings are **addressed as written**; none is backlogged and none is ignored. No settled maintainer decision (M1–M14, the decisions that existed at the time) was re-opened, and the two blocking findings were both factual corrections rather than disagreements about a choice.

One maintainer confirmation also arrived during this pass and is **not** a review finding: **M14**, which accepts D13 as this spec's delete path. It is recorded in §0.1 and §18, D13's wording now reads as an accepted trade-off instead of an open objection point, and device check 34 is a confirmation rather than a decision point. It required no design change. Two adjacent questions arrived with it and have since been answered by **M15**, which likewise changes nothing this spec builds: a uniform swipe-to-delete is **deferred to its own separate spec** — not declined, nothing of it here, and uniform across all rows when that spec lands — and the delete confirmation is **kept on every row, broken ones included**. Both are recorded in §0.1 and §18 as settled decisions, not as findings.

| # | Sev | Response | Where |
|---|---|---|---|
| 1 | MEDIUM (blocking) | **Addressed as proposed.** The claim was simply wrong: `CredentialListViewModel` maps `observeAll()` to `CredentialItem(it, hasKey = keyStore.containsAlias(it.keystoreAlias))`, so a vanished Keystore key **keeps** the row with `hasKey = false`; only an explicit `delete` or `insertReplacing` removes one. The Keystore case is dropped from both disappearance lists — §10.1's "The passkey disappears." bullet and its `LaunchedEffect` comment now name exactly the two real routes, and §14.2's "Opening the detail screen" row reads "(deleted from this screen's top bar, or replaced by `insertReplacing` on re-registration)". §10.1 gains a dedicated bullet for the real behaviour: the detail screen stays open on the same `credentialId` and re-renders as broken (struck name, red "Broken" status pill instead of the security-level pill, delete still in the top bar), the selection is **not** cleared for brokenness, the route's `LaunchedEffect` keys off `selectedId` not being in `items` and must **not** gain a `hasKey` clause (now also stated in the code comment, where an implementer will meet it), plus the timing caveat that `hasKey` is recomputed only on an `observeAll()` emission. §14.2 gains the matching row. R4.10's named case is now the one case the design describes most explicitly. | §10.1, §14.2 |
| 2 | MEDIUM (blocking) | **Addressed as proposed.** The old branch 1 ("recent Material 3 chips already reserve 48 dp → add no modifier") was an unverified premise carrying the *default* branch, and it was the only branch a build could not decide. It is deleted. §11.2 now has two compiler-decidable branches: `Modifier.minimumInteractiveComponentSize()` if it resolves and is not deprecated in the material3 behind BOM `2026.09.00`, else `Modifier.sizeIn(minHeight = 48.dp)` (`androidx.compose.foundation.layout.sizeIn`, no opt-in) with its visual cost stated — the chip grows to 48 dp rather than only its hit area — and an explicit "no 'add nothing' branch", because `AssistChip`'s container is 32 dp and `minimumInteractiveComponentSize()` exists precisely because chips reserve no 48 dp target. The second half of the finding is fixed too: device check 32 now carries a touch-target clause (Layout Inspector ≥ 48 dp semantics node, or a tap just above and just below the visible chip edge), so §11.2 and §16.2 no longer conflict and R2.10's number is verified by something. §2's table and paragraph follow the rule from three branches down to two. | §2, §11.2, §16.2 |
| 3 | NIT | **Addressed as proposed, both halves.** §11.1's annotation is now `@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)` with a note naming which marker serves what, and `Pills(...)` additionally carries `@OptIn(ExperimentalLayoutApi::class) // FlowRow` on its own declaration — a declaration-level `@OptIn` on `CredentialDetailScreen` does not cover a sibling top-level function, so the printed snippet now compiles as printed. | §11.1 |
| 4 | NIT | **Addressed as proposed.** `write_colors()` ends in `print("wrote", path)`, matching `write_svg`/`write_vector`, with one sentence on why it matters: §15's reproducibility step records the generator's verbatim output next to a `git status` that does list `colors.xml`. | §4.2 |
| 5 | NIT | **Addressed as proposed.** §16.1 now names the exact `design/README.md` sentence D10 invalidates — *"All three drawables are generated; …"* → *"All three drawables and `app/src/main/res/values/colors.xml` are generated; …"* — and the `colors.xml` file-table row with its wording, so the edit is mechanical rather than left to judgement, as §4.1 already is for the generator comment. | §16.1 |
| 6 | NIT | **Addressed as proposed, and applied rather than carried forward.** The retag is folded into the §0.1 note's named `requirements.md` edit list, and that whole list — decision item 13, R5.7's tag, R2.6 left at 12, and AC6 / AC15's "Broken – delete" → "Broken" (status pill, no delete action) — is now **applied to `requirements.md` in this pass**, so nothing is left outstanding. AC15 carries no literal label of its own: it verifies against R4.9's enumeration, so the retag lands there, with both criteria otherwise unchanged. | §0.1 note, §18, §19.2 row 4, `requirements.md` decisions list / R4.9 / R5.7 / AC6 |
| 7 | NIT | **Addressed as proposed.** §15 now states, after the `AttestationTagTest` bullet, that AC13's "unit test for the prefix rule" is satisfied by the `isAttested` truth table — the predicate that decides the prefix — while the prefixing itself is a resource format applied in the `@Composable tagValue()` and carries no testable logic, its rendering being device check 31. The test plan is unchanged; only the claim about what it covers is now exact. | §15 |
| 8 | NIT | **Addressed as proposed.** `BackHandler(enabled = selected != null) { selectedId = null }`, with the reason stated in §10.1's **Back.** bullet: during the loading window the list screen is on screen, so back must behave as it does on the list rather than silently discarding a retained id. | §10.1 |

The review's *verifiedAssumptions* list confirms 27 claims this document makes about the repository, including M6's "no database change of any kind" (schema `1.json` is version 1 with `rp_name TEXT NOT NULL`, `KeltKeyDatabase` is `version = 1` with no migration API), so no migration and no `2.json` are introduced. Of its *unverifiedOrWrongAssumptions*, item 1 is finding 1 and items 2–3 are finding 2, both fixed above; the remainder (the two auto-mirrored icons, `TextMeasurer` overload resolution, semantics merging, single-line `Text` height, `BasicAlertDialog`'s dismiss defaults, cairosvg/pillow drift) stay compile-, runtime- or toolchain-time confirmations that this repo cannot settle on paper, each already carrying a stated fallback or a named device check, and the review explicitly requests no design change for them.

### 19.2 Round 2

Review: `.agents/tasks/passkey-list-polish/design-review.md` (verdict CHANGES_REQUESTED — 1 HIGH, 3 MEDIUM, 5 NIT; 4 blocking). All nine findings are **addressed**; none is backlogged and none is ignored. Finding 1 was not a disagreement with a design choice but a report that the maintainer had reversed one (R5.7 / M13) and this document still said the old thing in eight places; it is resolved by following the reversal, not by defending the old position.

| # | Sev | Response | Where |
|---|---|---|---|
| 1 | HIGH | **Addressed in full.** M13 is recorded in §0.1 with the verbatim quote and a *Supersedes* column naming **decision 10, M10 and D14**; M10 and D14 are struck in §0.1/§0.2 with D14's rationale explicitly declared void (D13 had already moved delete to the top app bar, so the repair path survives on the same screen). `PillExplanation` gains `BROKEN(R.string.broken_pill, R.string.explain_broken)` and §12.1 now reads "exactly five states, exactly five texts", with the old "no entry … must not be re-raised" paragraph replaced by the reversal. §11.2 chip 2 is an `AssistChip` labelled `broken_pill` ("Broken") with the `errorContainer`/`onErrorContainer` colours unchanged and `onClick = onExplain(PillExplanation.BROKEN)`; it neither deletes nor confirms, and `onDelete` is dropped from `Pills(...)` in §11.1 and §11.2. §13 removes `broken_delete` (listed under D17's removals so `lintDebug` sees no unused resource) and adds `broken_pill` + `explain_broken` — one sentence, no instruction to delete, no claim about the relying party, generic "secure hardware" wording with the optional `securityLevel` naming declined and the reason given. Counts, §1, §3, §11.4, §16.1, §18's M10 row and device checks 32/34/36 refreshed; check 34 no longer claims the chip reaches the confirmation and check 36 asserts that the pill explains itself and deletes nothing. M11, the strike-through, D7 and D13 are untouched. | §0.1, §0.2, §1, §3, §11.1, §11.2, §11.4, §12.1, §13, §16.1, §16.2, §18 |
| 2 | MEDIUM | **Addressed as proposed.** The modifier could not have compiled: `semantics {}` is a `SemanticsPropertyReceiver.() -> Unit`, not a composable scope, and `securityLevel.label` is a `@StringRes Int` (re-verified in `keystore/SecurityLevel.kt`), so `pill_a11y`'s `%1$s` would have been handed an integer. §11.2 now hoists `val levelLabel = stringResource(e.securityLevel.label)` and `val levelDesc = stringResource(R.string.pill_a11y, levelLabel)` above the chip, shows the corrected `AssistChip`, and states that the same two-line hoist applies to the attestation pill and to the new broken pill. | §11.2 |
| 3 | MEDIUM | **Addressed as proposed.** All ten mis-cited acceptance criteria were corrected against the 24-item list: AC6→AC8, AC8→AC10, AC7→AC9, AC6–AC8→AC8–AC10, AC11→AC13, AC12→AC14, AC13→AC15, AC14→AC16, AC18/AC20→AC22, AC22→AC24. Every remaining `AC`*n* in the document was re-checked against `requirements.md` while editing; AC1, AC2, AC4 and AC5 were already right. | D2, D3, D13, §4.3, §6.2, §6.3, §6.5, §8.2, §11.1, §11.3, §11.4, §12.1, §15, §16.3 |
| 4 | MEDIUM | **Addressed on the design side; the `requirements.md` half is carried out of this step, not dropped.** The reversal is numbered **decision 13 / M13** everywhere in this document, so no number names two decisions here. The one remaining edit belongs to `requirements.md` — add item 13 to its Maintainer decisions list with the verbatim quote and the *supersedes decision 10* note, retag R5.7 from *decision 12* to *decision 13*, leave R2.6 / M12 as decision 12 — and that revision pass was scoped to `design.md` only. §0.1 carried a note stating the collision, the exact edit and its ownership, and §18 repeated it, so the follow-up could not be lost. This is a numbering fix; the decision itself is implemented in full. **Closed in the round-3 pass:** all of those `requirements.md` edits are now applied — see §19.1 finding 6 and the itemised list in the §0.1 note. | §0.1 note, §18 |
| 5 | NIT | **Addressed as proposed.** §11.1 now spells out `val e = item.entity` as the first line of both bodies and `val dateFormat = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }` for `PropertyTable`, and §11.3's code block opens with both lines so the snippet stands on its own. Noted there that `Pills` takes the item because it reads `item.hasKey`. | §11.1, §11.3 |
| 6 | NIT | **Addressed as proposed.** The reachable row is now `rp_id = login.example.com`, `rp_name = Login.Example.COM.` → `example.com`, with a note that `RpIdValidator` lower-cases the rpId and rejects a trailing dot, so only the *name* can carry a case/dot variation. The original row is kept directly below, explicitly labelled "function-level only — unreachable through the validator", because the totality of `canonicalHost(rpId)` is worth pinning. The table is now nineteen rows and §15's test count follows. | §6.4, §15 |
| 7 | NIT | **Addressed as proposed.** §4.1 now names `__main__`'s `# README / docs logo: the launcher look (blue disc) …` comment and requires it to become "white disc" in the same edit as `BG`, noting it is the only prose in the generator that states the colour. | §4.1 |
| 8 | NIT | **Addressed by dropping the change**, which is the cleaner of the two options the review offered. D20 now keeps today's `Arrangement.spacedBy(12.dp)` (verified in `CredentialListScreen.kt`) and says so: the condensation comes from the row's own height, nothing asks for a different gap, and R2.11 keeps the list chrome unchanged. §9.1 states that the spacing, `contentPadding` and the item `key` are all untouched. | D20, §9.1 |
| 9 | NIT | **Addressed as proposed.** §6.1 quotes `observeAll()` in full as `SELECT * FROM credentials ORDER BY rp_id, created_at`, says it returns the whole entity, and points at §9.1 for the ordering discussion. | §6.1 |

The review's *Unverified / wrong assumptions* 1–4 are the same items as findings 1, 2, 3 and 6 and are fixed with them. Items 5–11 remain compile- or device-time confirmations that this repo cannot settle on paper, each already carrying a stated fallback or a named device check (§2's opt-in table, §11.2's touch-target rule — reduced to two branches by round 3's finding 2, see §19.1 — §12.2, §11.3, §8.2, device checks 31, 32, 35, 36, and §15's toolchain-drift caveat for `gen_logo.py`).

### 19.3 Round 1

Verdict CHANGES_REQUESTED — 2 HIGH, 4 MEDIUM, 7 NIT. All thirteen findings were **addressed**; none was backlogged or ignored, no finding re-litigated a maintainer decision, and round 2 confirmed all thirteen as genuinely fixed in the current text. None of these fixes was undone by the round-2 edits.

| # | Sev | Response | Where |
|---|---|---|---|
| 1 | HIGH | **Addressed as proposed.** `Modifier.size(size * FOREGROUND_SCALE)` was a genuine bug: `size()` enforces the incoming constraints, so the oversized foreground was clamped back to the disc and the chip would have rendered the whole 108 canvas ≈33 % under-framed. Changed to `requiredSize`, with the import shown and a paragraph stating why `size` must not be restored. | §5 |
| 2 | HIGH | **Addressed as proposed**, including the secondary defect. Added `canonicalHost()`, applied to **both** sides of the usability comparison, and changed the final fallback to `registrableDomain(host).ifBlank { host.ifBlank { rpId } }`. The `Login.Example.COM.` row now yields `example.com` as its rule claims, and the "name equals rpId" rule is no longer defeatable by a trailing dot or a case variation. The alternative the reviewer offered (weaken the table instead) was rejected for the reason given there — it would contradict the rule the table states. The display value is still the untouched trimmed name, so `Acme Corp (EU)` keeps its capitalisation. | §6.2, §6.4 |
| 3 | MEDIUM | **Addressed as proposed, not escalated.** R5.6 is a SHALL that no maintainer decision supersedes, so dropping it in §12.2 was wrong. The surface now carries a `contentDescription` built from `explain_a11y` = `%1$s. %2$s` filled with the displayed title and body, on the merged node, so the description *carries* the text instead of replacing it. The original technical objection is preserved as the reason the naive form is avoided. New string added. | §12.2, §13 |
| 4 | MEDIUM | **Addressed as proposed.** `\p{Cntrl}` (ASCII-only) → `DISALLOWED = Regex("[\\p{Cc}\\p{Cf}\\u2028\\u2029]")`, with the note that it is deliberately *wider* than `JsonInput.clean`'s `\p{Cc}` and that aligning them would mean changing the registration path, which R6.1 forbids. Added the two table rows and their unit tests. Also corrected the §6.3 invariant, which the finding exposed as overclaimed: it is now stated **per branch** — suffix-of-rpId on the derivation branch, "cannot misrepresent its reading order or boundaries" on the `rp_name` branch — rather than asserting a suffix property that rule 1 never had. | §6.2, §6.3, §6.4, §14.1, §14.3, §15 |
| 5 | MEDIUM | **Addressed as proposed.** §11.1 now declares `CredentialDetailScreen(item, onBack, onDelete)` with its `@OptIn`, both state values, a `Scaffold` hosting §10.3, the `padding` the body consumes, and the delete `AlertDialog` moved verbatim from `CredentialListScreen` (same strings, same rpId + user text, same button order, `onDelete` then `onBack`). `Pills(...)` and `PropertyTable(...)` have signatures; §8.3 derives `name`, `attested` and `nameForA11y`. | §8.3, §11.1 |
| 6 | MEDIUM | **Addressed as proposed.** Confirmed from `.github/workflows/build-apk.yml` that CI runs only the Gradle line and has no Python, so AC1's "build check" cannot be one. §15 now owns it as an explicit local implementer step with the exact `git status --porcelain` expectation, and `tasks.md` will carry it. Also folded in the reviewer's unverified-assumption 10: a cairosvg/pillow version drift that dirties `ic_logo.xml` is a toolchain finding to report, not a regression to chase. | §15 |
| 7 | NIT | **Addressed.** The count was reconciled to 19 (18 from the original table plus `explain_a11y` from finding 3), and §13 gained a note on which strings are format- or prefix-only. It then moved to 21 when M8/M9 added the two broken-state accessibility strings, and to **23 added / 5 removed** when M13 added `broken_pill` and `explain_broken` and removed `broken_delete` (§18); §3 and §13 agree on that figure. | §3, §13 |
| 8 | NIT | **Addressed as proposed.** The `values = os.path.join(...)` path and the `write_colors(...)` call are spelled out, placed after the three `write_vector` calls so the `print` order stays stable. | §4.2 |
| 9 | NIT | **Addressed.** §9.1 now quotes the full `ORDER BY rp_id, created_at`, states that ordering is deliberately unchanged, gives the reasons (out of scope; the label is derived in Kotlin and cannot be sorted in SQL), tells the implementer not to "fix" it, and records that device check 29 asserts nothing about order. | §9.1 |
| 10 | NIT | **Addressed as proposed.** §3's "Not changed" list now says past spec documents keep the colour they were written with, naming `.kiro/specs/device-test-polish/design.md`, and confirms R1.4 covers `design/README.md` only. | §3 |
| 11 | NIT | **Addressed as proposed.** §2 replaced the bundled sentence with a table naming the opt-in marker per API. §11.2 replaced the bare `minimumInteractiveComponentSize()` claim with a three-branch decision rule (already-48 dp → no modifier; symbol available → use it; absent/deprecated → `sizeIn(minHeight = 48.dp)`), so an unverifiable symbol cannot become a build failure. **Round 3's finding 2 later deleted the first of those branches** — its "recent Material 3 chips already reserve 48 dp" premise was unverified and probably wrong — leaving the two compiler-decidable branches now in §11.2, plus a touch-target clause in device check 32. | §2, §11.2 |
| 12 | NIT | **Addressed as proposed.** D13 now states outright that today's one-tap list delete is intentionally given up for R2.1's two-line row — two taps to the confirmation, three to the deletion — so the maintainer can object at device check 34 instead of discovering it. | D13 |
| 13 | NIT | **Addressed as proposed.** The comment now reads "the adaptive-icon canvas over the mask viewport — the disc of `design/logo.svg` (r = 36 of 108)". The number was right; the name was not. | §5 |

Two items from the review's *Unverified / Wrong Assumptions* list were not numbered findings but are fixed because they were inaccuracies in this document rather than open questions:

- **Assumption 4** (single-line `Text` height = typography `lineHeight`). §8.2 now states the limit explicitly instead of relying on it, and adds the `Em` caveat the reviewer identified: `TextUnit.toDp()` throws on an `Em` value and `takeOrElse` does **not** guard against that — it only substitutes an unspecified value. The project's theme uses `sp` throughout, `headerIconSize()` is named as the single place that would break, and device check 31 remains the judge of R4.7/AC14.
- **Assumption 9** (the "consistent with how `MainActivity` already keeps its screen state" claim). Corrected: `showOnboarding` is a plain `mutableStateOf` re-initialised from `SharedPreferences` in `onCreate`, so it is *not* a precedent for saveable state. §10.1 now says the state-driven screen-switching **idiom** is what is reused, that `rememberSaveable` is strictly stricter than what exists, and that `showOnboarding` is deliberately left alone.

The remaining unverified assumptions (5, 6, 7, 8) are compile- or device-time confirmations that this repo cannot settle on paper. Finding 11's decision rule covers 5; 6 and 7 are first-build confirmations with sound fallbacks already stated (`BasicAlertDialog`'s dismiss behaviour follows the default `DialogProperties`; D6's icon-glyph choice is reasoned from the verified artifact list); 8 stays pinned by device check 35, which names announcement *duplication* as a failure mode.
