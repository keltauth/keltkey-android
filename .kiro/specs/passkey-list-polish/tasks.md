# Implementation Plan: KeltKey passkey-list polish — white icon background, two-line rows, passkey detail card

Related: [requirements](requirements.md) ("R*n*", "AC *n*") · [design](design.md) · [device test](device-test.md). "§N" means a section of design.md; follow it literally — it prints the composables, the derivation, the string table and the test list.

**Authority.** The contract is the task brief **as amended by** [design §0](design.md#0-decision-log-authority), which records the settled maintainer decisions M1–M14 and the design decisions D1–D24. Where they conflict, §0 wins, and a settled decision is not reopened during implementation. The ones that shape this plan most:

- **No database change of any kind** (M6). `rp_name` already exists as `TEXT NOT NULL` in schema version 1 and is **read-only** here: no column, no `version` bump, no `Migration`/`AutoMigration`, no `2.json`, no destructive fallback, no backfill.
- **Nothing under `authenticator/`, `webauthn/`, `verification/`, `keystore/` or `provider/` changes** (R6.1, M7, AC 22). The Credential Manager selector keeps its entries byte-identical; it inherits the white disc because only the colour behind the same drawable changes.
- **The icon background simply becomes white** (M1). No contrast or edge-visibility analysis, and no border, outline or elevation to compensate.
- **The two-line block is one shared composable** used by the list row and the detail header (M4), and **the whole row is the touch target** (M12).
- **A broken passkey is recognisable from the row alone, as a strike-through on the normalized name** (M8, M9), expressed in exactly one function, `brokenCue()` (D21), so a later flip to the `❌` variant is a one-line change.
- **Every pill is a status pill that explains itself on tap, including the red "Broken" pill** (M13): `broken_delete` ("Broken – delete") becomes `broken_pill` ("Broken"), the error colours stay, and no pill performs an action. Deleting a passkey is the detail screen's **top app bar** action with its confirmation dialog (D13), reached in two taps from the list.
- **The detail card is a separate destination** inside the existing state-driven composition, with a top-left back arrow; no navigation library, no new dependency (M5, D11).

**Conventions**

- Worktree `/projects/sandbox/keltkey/.worktrees/passkey-list-polish`, branch `passkey-list-polish`, base `main` at `7d4a33b`. Use absolute paths or `git -C`; a relative path lands in the parent workspace. Never touch `main`.
- Commit locally after each task that names a commit; **never push**. Stage files by name. Never commit `local.properties`, the SDK, the logo venv, keystores or `.agents/`.
- **Gate** (from task 1 on, after every code task): `./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug` (R7.3). Lint uses the AGP defaults (`abortOnError`, no baseline). Errors are not allowed; new warnings are recorded. No Gradle file sets `-Werror`, so a redundant `@OptIn` is a warning only.
- Main code under `app/src/main/java/net/keltsch/keltkey/`, tests under `app/src/test/java/net/keltsch/keltkey/` (JUnit 4).
- `data/NormalizedName.kt` must not import `android.*` or `net.keltsch.keltkey.R` and must not call `Log` — it is pure so it is JVM-unit-testable (§6.2). This feature adds **no** `Log` call anywhere (§14.2).
- No new dependency, no Gradle, catalog or manifest change, `versionCode` stays 2 (R7.8). Explicitly not added: `material-icons-extended`, any navigation library, any public-suffix source, a drawable-painter artifact, any Compose UI test or instrumentation dependency (§2).
- **Not changed** (diff must be empty): everything under `authenticator/`, `webauthn/`, `verification/`, `keystore/`, `provider/`; `data/CredentialEntity.kt`, `CredentialDao.kt`, `CredentialRepository.kt`, `KeltKeyDatabase.kt`, `DisplayUser.kt`; `app/schemas/net.keltsch.keltkey.data.KeltKeyDatabase/1.json`; `ui/credentials/CredentialListViewModel.kt`; `ui/onboarding/OnboardingScreen.kt`; `ui/theme/Theme.kt`; `drawable/ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`, `ic_logo.xml`; `mipmap-anydpi/ic_launcher.xml`, `ic_launcher_round.xml`; `values/themes.xml`; `design/logo-transparent.svg`; `app/build.gradle.kts`; `gradle/libs.versions.toml`; `AndroidManifest.xml`. Past spec documents keep the colour they were written with — `#E3E4EE` in `.kiro/specs/device-test-polish/design.md` stays (§3).
- **No device is available.** Device checks 28–36 are maintainer-run and are never claimed as tested or ticked ✅.
- **Review loop.** After each implementation pass the coder stops and a semantic reviewer writes `.agents/tasks/passkey-list-polish/code-review.json` with a top-level `"verdict"` of `"APPROVED"` or `"CHANGES_REQUESTED"`; `CHANGES_REQUESTED` findings are fixed and the pass repeats. Review artifacts live in gitignored `.agents/` and are never copied into this spec folder (`.kiro/steering/keltkey-specs.md`).

## Tasks

- [x] 1. **Android SDK, logo venv, and a green baseline** (outside the repo, no commit)
  - Install the SDK as goal 3a did: cmdline-tools `16111833`, then `platforms;android-37.0`, `build-tools;37.0.0`, `platform-tools` under `/projects/android-sdk`. Write `local.properties` with `sdk.dir` (gitignored, never committed). Neither exists on this machine yet.
  - Create a Python venv **outside the repo** with `cairosvg` and `pillow` (task 3 needs it: `tight_viewbox()` imports both, and the generator cannot run without them). Record its path.
  - Verify: the gate passes on unchanged code; record the test-class count, the test count and the lint warning count as the baseline (the goal 3a record says 14 classes / 96 tests, lint 0 errors / 11 warnings). `git diff --exit-code app/schemas` is clean, and `git status --porcelain` shows only the untracked spec folder.
  - _Requirements: 7.2, 7.3_

- [x] 2. **Commit the spec documents**
  - Commit `requirements.md`, `design.md` and this `tasks.md` from `.kiro/specs/passkey-list-polish/`. `device-test.md`, the fourth and last committed spec file, arrives with task 8.
  - Verify: the gate still passes (no code change); `git status --porcelain .kiro/specs/passkey-list-polish` is empty; no review or plan artifact is inside the spec folder.
  - Commit `docs: add the passkey-list polish spec (white icon background, two-line rows, detail card)`.
  - _Requirements: 7.6 (spec folder hygiene per `.kiro/steering/keltkey-specs.md`)_

- [x] 3. **White icon background: generator, generated `colors.xml`, and the logo documentation** (§4, §16.1)
  - `design/gen_logo.py`: `BG = "#FFFFFF"` with its comment updated to say the colour is generated into `values/colors.xml`, and `__main__`'s comment `# README / docs logo: the launcher look (blue disc) and a transparent version` → `… (white disc) …` in the same edit — it is the only prose in the generator naming the colour (§4.1).
  - Add `write_colors(path)` exactly as §4.2 prints it, including the closing `print("wrote", path)` so the generator's output matches `write_svg`/`write_vector`; add the `values = os.path.join(here, "..", "app", "src", "main", "res", "values")` path and the `write_colors(...)` call **after** the three `write_vector` calls, so the "wrote" order stays stable.
  - Run the generator in the venv and commit the regenerated `design/logo.svg` and the generated `app/src/main/res/values/colors.xml` (`#FFFFFF`). Do not hand-edit either file.
  - `design/README.md` (R1.4): drop `#E3E4EE` and the "matched to the passkey sheet on a Pixel 7" reason, state `#FFFFFF` and why the colour no longer tracks one phone's sheet; change *"All three drawables are generated; change `gen_logo.py` and re-run it instead of editing them"* to *"All three drawables and `app/src/main/res/values/colors.xml` are generated; …"*; add the file-table row `app/src/main/res/values/colors.xml` — "The `ic_launcher_background` colour, generated from `BG`; other app colours must go into a different values file".
  - Verify: in the venv, `python3 design/gen_logo.py` then `git status --porcelain` lists **exactly** `design/logo.svg` and `app/src/main/res/values/colors.xml` as modified; `git diff --exit-code -- app/src/main/res/drawable design/logo-transparent.svg app/src/main/res/values/themes.xml` is clean (AC 2); the gate passes. Record the generator's verbatim output in the verification record (§15).
  - Caveat, not a defect to chase: `tight_viewbox()` rasterises through cairosvg/pillow and those versions are not pinned, so a different venv could shift the cropped viewbox and dirty `ic_logo.xml`. If that happens, report the diff as a **toolchain finding**, do not commit it, and do not adjust `BG` or the viewbox (§15).
  - Commit `feat: white icon background, generated from the logo generator`.
  - _Requirements: 1.1–1.5, 7.3; AC 1–3_

- [x] 4. **The pure logic and its unit tests: normalized name and the attestation predicate** (§6.2–§6.4, §7, §15)
  - New `data/NormalizedName.kt`, exactly as §6.2 prints it: `MAX_NAME = 64`, `DISALLOWED = Regex("[\\p{Cc}\\p{Cf}\\u2028\\u2029]")` (deliberately **wider** than `JsonInput.clean`'s `\p{Cc}` — do not "align" them, that would change the registration path), the nine-label `SECOND_LEVEL` set, `canonicalHost`, `normalizedName(rpId, rpName)`, `CredentialEntity.normalizedName()`, `isUsableName` (canonicalising **both** sides of the name-equals-rpId test) and `registrableDomain`. No public-suffix list is shipped or fetched (AC 10).
  - `data/AttestationTag.kt` gains the pure extension `val AttestationTag.isAttested` with the exhaustive `when` of §7. The enum constants and their stored names are untouched, so there is no data or schema effect.
  - New `app/src/test/java/net/keltsch/keltkey/data/NormalizedNameTest.kt`: one assertion per row of §6.4's **nineteen**-row table — the ccTLD cases, blank / rpId-equal / overlong / control-character / bidi-override / zero-width `rp_name`, punycode kept verbatim, the uppercase-and-trailing-dot case in both its reachable (name-side) and function-level-only (rpId-side) shapes, `localhost`, the documented `ac.de` limitation and the degenerate empty input. Name the `\u202E` and `\u200B` cases as security tests: they prove a crafted `rp_name` cannot reach the header.
  - New `app/src/test/java/net/keltsch/keltkey/data/AttestationTagTest.kt`: `isAttested` for all three tags, plus the **six** tag × `hasKey` combinations asserting the expected `(attested, broken)` pair the header consumes (R7.1) — a plain truth table over two pure values, no Compose runtime.
  - Verify: the gate passes; both new classes are green and the suite goes from 14 to **16** test classes with every existing test unchanged (R7.2).
  - Commit `feat: derive a normalized site name; mark which attestation tags are attested`.
  - _Requirements: 3.1–3.7, 6.2, 6.4, 6.5, 7.1, 7.2; AC 8–10, 13 (the predicate half)_

- [x] 5. **The shared two-line header and the white icon chip** (§5, §8). Depends on task 4.
  - New `ui/credentials/CredentialHeader.kt` with, in one file: `KeltKeyIconChip(size, modifier)` (circular `Box` filled with `colorResource(R.color.ic_launcher_background)` holding `R.drawable.ic_launcher_foreground` at `Modifier.requiredSize(size * FOREGROUND_SCALE)`), `headerIconSize()` (`titleMedium.lineHeight + bodyMedium.lineHeight` in dp), `HEADER_GAP = 12.dp`, the cue's single home `NameCue` / `brokenCue()` / `nameA11y()`, and `CredentialHeader(item: CredentialItem, showChevron: Boolean, modifier: Modifier = Modifier)` laid out as §8.3 prints it.
  - `requiredSize`, **never** `size`, for the foreground: `size()` would be clamped back to the disc and render the artwork a third too small. Do not "simplify" it (§5, round-1 finding 1).
  - The header takes the `CredentialItem`, not the entity, because `hasKey` lives on the item (§8.1). Markers are their own `Text`s so the name ellipsizes and `🪪` survives (R2.7); both lines are `maxLines = 1`; the chip is top-aligned, the chevron `CenterVertically` and is `Icons.AutoMirrored.Filled.KeyboardArrowRight` with `open_details` as its content description (D6); the username comes from the existing `displayUser` and is never struck (D22).
  - `brokenCue()` is **the** place the broken presentation lives (D21): the strike-through on the name style, the marker list iterated rather than hard-coded, and the commented `❌` line naming `broken_marker`, which is **not** added as a string (an unused resource would be reported by `lintDebug`).
  - Add 5 strings under the *Credential list* comment block (§13): `open_details`, `attestation_marker`, `name_marker_a11y`, `name_broken_a11y`, `name_broken_attested_a11y`. No display string is hard-coded in the composable (R5.5).
  - Verify: the gate passes with 0 lint errors — the new file compiles before it has a caller, and no string is unused because all 5 are referenced here. Record any new lint warnings.
  - Commit `feat: add the shared two-line passkey header with the white icon chip`.
  - _Requirements: 1.1, 2.1–2.5, 2.7–2.10, 4.5–4.7, 6.7; AC 4, 6, 7, 23 (the strings half)_

- [x] 6. **The detail screen: header, pills, explanations and the property table** (§10.3, §11, §12, §13). Depends on task 5.
  - New `ui/credentials/PillExplanation.kt`: the enum with its **five** constants (`STRONGBOX`, `TEE`, `SECURE_HARDWARE`, `ATTESTED`, `BROKEN`), each `(@param:StringRes title, @param:StringRes body)`, and `of(level)` total over the three `SecurityLevel` values. It lives in the UI package because `keystore/SecurityLevel.kt` must not change (AC 22).
  - New `ui/credentials/CredentialDetailScreen.kt` as §11.1 prints it: the `@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)` file annotation, `CredentialDetailScreen(item, onBack, onDelete)`, the two `remember` state values, a `Scaffold` with the §10.3 top app bar (back arrow at the top left, `Icons.Filled.Delete` action), a `Card` holding `CredentialHeader(item, showChevron = false)` and, indented by `headerIconSize() + HEADER_GAP`, `Pills` then `PropertyTable` — so all non-header content aligns with the header text, not the icon (R4.7).
  - `Pills(item, onExplain)` carries its own `@OptIn(ExperimentalLayoutApi::class)` for `FlowRow` (a declaration-level opt-in does not cover a sibling top-level function). Chips 1 and 2 are an **if/else on `item.hasKey`** — never both (M11); chip 2 is `broken_pill` with today's `errorContainer`/`onErrorContainer` colours and `onClick = onExplain(PillExplanation.BROKEN)`, and it neither deletes nor opens the confirmation; chip 3 is `attestation_pill` ("Attested") to the right, present only when `isAttested`. `Pills` takes **no** `onDelete`, which makes "no pill performs an action" structural (§14.3).
  - Accessibility per pill: hoist `val label = stringResource(...)` and `val desc = stringResource(R.string.pill_a11y, label)` **above** the chip and set `contentDescription` on a merged node — `semantics {}` is not a composable scope and `securityLevel.label` is a `@StringRes Int` (§11.2).
  - Touch target: apply the first of §11.2's **two** branches that holds on the first build — `Modifier.minimumInteractiveComponentSize()` if it resolves and is not deprecated in the material3 behind BOM `2026.09.00`, else `Modifier.sizeIn(minHeight = 48.dp)` (accepting that the chip grows visually to 48 dp). There is no "add nothing" branch. Record which branch was taken; the choice is an implementation detail, not a redesign, and device check 32 judges the result.
  - `PropertyTable(item)` is the measured two-column layout of §11.3: `Created:`, `Last used:`, `Sign counter:`, `Attestation tag:`, `URL:`, label width from `rememberTextMeasurer` capped at 50 % of `maxWidth`, values left-aligned in a shared column and wrapping there. Formatting is unchanged (medium date, `never`, `signCount.toString()`), `tagValue()` applies `attestation_tag_marked` only when `isAttested`, and `URL:` shows `e.rpId` verbatim — never the normalized name (R4.8).
  - The delete confirmation dialog moves here **verbatim** from `CredentialListScreen.kt` — same strings, same rpId + user text, same button order — and on confirm calls `onDelete(entity)` then `onBack()` (D13). The dialog keeps showing the rpId, not the normalized name (R3.6).
  - Move the private `@StringRes AttestationTag.label()` helper out of `CredentialListScreen.kt` into this file (§3). Declare it **`internal`** for this task only, so the still-present old list card keeps compiling; task 7 flips it to `private` once its last external caller is gone.
  - Add the remaining 18 strings of §13: `detail_title`, `back`, `attestation_tag_marked`, `label_created`, `label_last_used`, `label_sign_counter`, `label_attestation_tag`, `label_url`, `attestation_pill`, `broken_pill`, `pill_a11y`, `explain_dismiss`, `explain_a11y`, `explain_strongbox`, `explain_tee`, `explain_unknown_secure`, `explain_attested`, `explain_broken` — values exactly as the §13 table gives them (5 + 18 = the 23 additions).
  - The explanation surface is the `BasicAlertDialog` of §12.2: **no button of any kind**, dismiss on the scrim, on its own clickable surface and on system back, `onClickLabel = explain_dismiss`, and a `contentDescription` built from `explain_a11y` filled with the displayed title and body so TalkBack reads the explanation itself rather than replacing it.
  - Verify: the gate passes with 0 lint errors and no unused-resource warning for the 18 new strings (all are referenced here). Record the touch-target branch taken and any new warnings.
  - Commit `feat: add the passkey detail screen with tappable pill explanations`.
  - _Requirements: 4.1–4.4, 4.8, 4.9, 4.11, 4.12, 5.1–5.7, 6.1, 6.7; AC 11–13, 16, 17_

- [x] 7. **Two-line list rows, the credentials route, and the old card retired** (§9, §10.1). Depends on tasks 5 and 6.
  - `ui/credentials/CredentialListScreen.kt`: signature becomes `CredentialListScreen(items, listState, onOpen, onOpenSetup)`; `CredentialCard` becomes the two-line `CredentialRow(item, onOpen)` of §9.2 — a `Card` wrapping `CredentialHeader(item, showChevron = true)` with `clickable` **before** `padding`, so the whole padded row is the touch target (D7, M12) and the chevron alone carries the content description. `onDelete`, the `toDelete` state, the delete `AlertDialog`, the trailing delete `IconButton` and the now-unused imports go.
  - The list chrome is untouched (R2.11): the top bar with `ic_logo` and the app name, the info action, the spinner and the empty-list text. `LazyColumn` gains `state = listState`; its `verticalArrangement = Arrangement.spacedBy(12.dp)`, its `contentPadding` and its `key = { it.entity.credentialId }` stay exactly as they are (D20).
  - Row order is deliberately **not** changed: `observeAll()` stays `SELECT * FROM credentials ORDER BY rp_id, created_at`. Once the top line shows a normalized name the order will look arbitrary; do not "fix" it — sorting is out of scope and device check 29 asserts nothing about order (§9.1).
  - New `ui/credentials/CredentialsRoute.kt` exactly as §10.1 prints it: `rememberSaveable` `selectedId`, `rememberLazyListState()`, `selected` recomputed from the observed list, the `LaunchedEffect(items, selectedId)` that clears a vanished id — with the comment naming the only two routes by which a row leaves `observeAll()` (top-bar delete, `insertReplacing`) and stating that it must **never** gain a `hasKey` clause — and `BackHandler(enabled = selected != null)`.
  - A vanished Keystore key does **not** close the detail screen: the row stays with `hasKey = false` and the card re-renders as broken — struck name plus the red "Broken" status pill instead of the security-level pill, delete still in the top bar (§10.1, §14.2).
  - `ui/MainActivity.kt`: one call site, `CredentialListScreen(...)` → `CredentialsRoute(items, onDelete = vm::delete, onOpenSetup = { showOnboarding = true })`. `showOnboarding` is deliberately left alone (R6.1). The view model, repository and flow are untouched, so the detail card observes the same source as the list (R4.11).
  - Remove the five superseded strings (D17): `created_on`, `last_used_on`, `sign_count`, `attestation_label`, `broken_delete` — the last readers disappear in this task — and flip the moved `AttestationTag.label()` helper from `internal` to `private` in `CredentialDetailScreen.kt`.
  - Verify: the gate passes with 0 lint errors, no `UnusedResources` warning for the five removals and no unresolved reference to them; the list → detail → back path compiles as one composition. Record new warnings.
  - Commit `feat: condense the passkey list to two-line rows that open a detail screen`.
  - _Requirements: 2.1–2.11, 3.1, 3.6, 4.1, 4.5, 4.10, 4.11, 6.1, 6.6, 6.7; AC 4, 6, 7, 18, 19_

- [x] 8. **Device-test checklist, README and ROADMAP** (§15, §16). Depends on task 7.
  - New `.kiro/specs/passkey-list-polish/device-test.md` — the fourth committed spec file — holding checks **28–36** as §16.2 words them, each with its pass condition and a defined outcome for **every** way it can fail (R7.6): 28 white disc (launcher, system passkey sheet, list; light and dark theme) · 29 two-line rows · 30 normalized name for a subdomain rpId, a multi-label suffix and a site that supplied a name · 31 detail card layout, icon column and the aligned `:` table with the real `URL:` · 32 the five pill explanations, no button, three dismiss paths, and the ≥ 48 dp touch target · 33 back arrow, system back, scroll position, rotation, live counter · 34 delete in two taps from the list through the top app bar's action, with no pill reaching the confirmation · 35 TalkBack · 36 the broken row. Record that check 29 asserts nothing about row order, and how to produce a broken row on purpose — removing the screen lock destroys the Keystore keys (see `error_key_invalidated` and the goal 1 warnings) — including one broken row that also carries `🪪`, so both cues are visible together.
  - `README.md`: the passkey-list passage gains the two-line rows, the normalized name, the struck-through name that marks a broken passkey, the detail card and the tappable pill explanations — including that the red pill now reads "Broken" and explains itself instead of deleting, so no reader expects the old affordance; the icon description gains the white background. Append checks 28–36 under *Maintainer-verified checks*, all ⬜ *Not run yet*, and extend that section's intro sentence with the new range. The attestation-tag bullets stay as they are.
  - `ROADMAP.md`: add **3b. Passkey-list polish** nested under goal 3 after 3a, in the style of items 1a and 3a (D18), naming the white icon background, the two-line rows with the normalized name and the attestation marker, the detail card and the tappable pill explanations.
  - Verify: the gate still passes (documentation only); README check numbers run 1–36 with 28–36 all ⬜ and none claimed as passed; `device-test.md` exists with a pass condition and failure outcomes per check; the spec folder holds exactly the four committed files.
  - Commit `docs: document the passkey-list polish; device checks 28–36`.
  - _Requirements: 7.5–7.7; AC 24 (documentation half)_

- [x] 9. **Final verification and this record**
  - From `./gradlew --no-daemon clean`: `assembleDebug` (APK present), `lintDebug` and `lint` (0 errors), `testDebugUnitTest` (16 test classes, 0 failures).
  - Data and scope checks: `app/schemas/net.keltsch.keltkey.data.KeltKeyDatabase/` holds exactly `1.json`, byte-identical to `main`; `KeltKeyDatabase` is still `version = 1`; a grep for `AutoMigration`, `Migration` and `fallbackToDestructiveMigration` prints nothing; `CredentialEntity` gains no field and no new write to `rp_name` exists (AC 20). `git diff main --name-only` touches **no** file under `authenticator/`, `webauthn/`, `verification/`, `keystore/`, `provider/` and none of the "Not changed" list above, and otherwise only the files §3 names (AC 2, 21, 22).
  - Static checks: `versionCode` is still 2; `app/build.gradle.kts` and `gradle/libs.versions.toml` are unchanged, so no dependency was added (AC 10, 24); no hard-coded display string in the new composables (AC 16); no `❌` anywhere in `app/src`, and no `broken_marker` resource (AC 6); re-running the generator in the venv leaves the tree clean, which is what makes AC 1 reproducible.
  - Fill in the *Verification record* below — baseline and final gate output, test counts, the lint warning delta with a reason per new warning, the generator's verbatim output and `git status` after it, the touch-target branch taken, and the list of checks 28–36 as **not run** — and commit `docs: record the passkey-list-polish verification`.
  - _Requirements: 6.1–6.7, 7.2, 7.3, 7.8; AC 2, 20–22, 24_

- [x] 10. **Maintainer follow-up: attested-variant explanations (M16), the detail top bar (M17), and the normalization deferral (M18)** (§0.1, §10.3, §11.2, §12.1, §13, §15, §16.2). Folded onto the open pull request after tasks 1–9 had landed; depends on tasks 6 and 8.
  - **Supersedes, in this document:** task 6's "five constants" (`PillExplanation` now has **six**) and the `detail_title` entry in its 18-string list (that string is **removed**, its last reader gone); and the *Verification record*'s final row of **16** test classes / 117 tests, which this task takes to **17** classes / 121 tests. Tasks 1–9 are otherwise left exactly as they were: they are the historical record of what was built and verified then, and rewriting them would falsify it. Where they disagree with this task, the decision log in [design.md](design.md) §0.1 and the decision list in [requirements.md](requirements.md) are the authority.
  - **M16 — code.** `strings.xml`: `explain_attested` reworded to end "…, and that statement is part of the registration KeltKey returned."; new `explain_attested_via_client` added after it, ending "… and handed it to the browser, which may pass it on or drop it." Neither names a device, a computer or a transport, and neither claims what the site received (R5.5, G3a-R3.6). `PillExplanation.kt`: KDoc "five" → "six"; new constant `ATTESTED_VIA_CLIENT(R.string.attestation_pill, R.string.explain_attested_via_client)` carrying the **same** title resource as `ATTESTED`, so the pill's label stays a single "Attested"; new companion function `ofAttested(tag): PillExplanation?` returning `ATTESTED` / `ATTESTED_VIA_CLIENT` / `null`. `CredentialDetailScreen.kt`: the `if (e.attestation.isAttested)` pill block becomes `PillExplanation.ofAttested(e.attestation)?.let { attested -> … }` with `onClick = { onExplain(attested) }`, every other attribute of the chip unchanged. **Not touched:** `data/AttestationTag.kt`, `isAttested`, the `🪪` name marker and `tagValue()`'s `🪪 ` prefix.
  - **M16 — test.** New `app/src/test/java/net/keltsch/keltkey/ui/credentials/PillExplanationTest.kt` (JUnit 4, no new dependency): the three-way mapping; the two attested constants share `title` and differ in `body`; `ofAttested(tag) != null` equals `tag.isAttested` for every tag; six constants with six distinct `body` resources.
  - **M17 — code.** `CredentialDetailScreen.kt`'s `TopAppBar`: the title becomes `Text(item.entity.normalizedName(), maxLines = 1, overflow = TextOverflow.Ellipsis)` — plain title style, so it is **not** struck through on a broken passkey while the header below it still is (`brokenCue()` stays private in `CredentialHeader.kt`); the delete `Icon` gains `tint = MaterialTheme.colorScheme.error`, keeping its content description and `confirmDelete = true` behaviour. Two imports added in sorted position (`androidx.compose.ui.text.style.TextOverflow`, `net.keltsch.keltkey.data.normalizedName`). `strings.xml`: `detail_title` deleted. The header's name line, `navigationIcon`, the pills, the table and both dialogs are untouched.
  - **M18 — nothing built.** Normalization is deferred in full: `data/NormalizedName.kt` and `NormalizedNameTest.kt` are **unchanged**, no corroboration / hex-run / digit-ratio rule, no brand map, no network or favicon lookup, no `Site name:` row, and no database change (still `version = 1`, `app/schemas` holds exactly `1.json`).
  - **Docs.** `design.md`: §0.1 gains rows M16/M17/M18 with their verbatim quotes and what each supersedes; §3, §10.3, §11.2 chip 3, §12.1, §13, §15, §16.1 and §16.2 checks 31/32/36 updated; §18 gains one row per decision. `requirements.md`: decisions 16/17/18 added, decision 13's count annotated, R5.2 rewritten to six texts, AC16 and AC18 extended, and an *Out of scope* bullet recording the deferral. `device-test.md` and `README.md`: checks 31, 32 and 36 extended **in place** — no new check number, 28–36 all still ⬜.
  - **Gate.** `assembleDebug testDebugUnitTest lintDebug` → `BUILD SUCCESSFUL`; **17 test classes, 121 tests, 0 failures / 0 errors**; lint `0 errors, 11 warnings` — the same 11 as the baseline, with **no** `UnusedResources` (the new string is read by the new enum constant, and the removed `detail_title` has no readers left).
  - **Commits:** `feat: explain the two attested variants with their own sentences` · `feat: title the detail screen with the site name and redden its delete action` · `docs: record the attested-variant and detail top-bar decisions; defer normalization (M16-M18)`.
  - _Requirements: 5.2, 5.5; AC 16, 18; decisions 16, 17, 18_

## Verification record (implementation)

Factual record of what was run on the implementation machine and what it printed. **Device checks 28–36 were not run and are not claimed: no device or emulator was available.** They stay ⬜ in `README.md` and in [device-test.md](device-test.md) until the maintainer reports them.

### Toolchain provisioned (task 1, outside the repo, not committed)

- Android SDK at `/projects/android-sdk`: `cmdline-tools` `16111833`, then `platforms;android-37.0`, `build-tools;37.0.0`, `platform-tools`. Neither the SDK nor a `local.properties` existed on this machine before. `local.properties` holds `sdk.dir=/projects/android-sdk` and is gitignored (verified: `.gitignore:19`), so it is not committed.
- JDK: `openjdk version "25.0.2" 2026-01-20`. Gradle `9.8.1` from the committed wrapper.
- Logo venv **outside the repo** at `/projects/logo-venv` with `cairosvg 2.8.2` and `pillow 11.3.0`.

### Gate: baseline and final

The gate is `./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug` (R7.3), run after every code task; all runs were `BUILD SUCCESSFUL`.

| | Test classes | Tests | Failures / errors | Lint |
|---|---|---|---|---|
| Baseline (no Kotlin change; only the generated colour change present) | 14 | 96 | 0 / 0 | `0 errors, 11 warnings` |
| Final | **16** | **117** | **0 / 0** | `0 errors, 11 warnings` |

The baseline matches the goal 3a record (14 classes / 96 tests, lint 0 errors / 11 warnings) exactly, so the starting point was green and unchanged. The final suite adds the two new classes (`NormalizedNameTest`, `AttestationTagTest`) and 21 tests; **every existing test still passes unchanged** (R7.2).

**Lint warning delta: zero.** The same 11 warnings appear before and after — 9 × `VectorPath` (long vector paths in the generated drawables), 1 × `NewerVersionAvailable` (`org.json`), 1 × `UseKtx` (`SharedPreferences.edit` in `MainActivity.onResume`'s neighbourhood). None is new, so there is no new warning to give a reason for. In particular there is **no** `UnusedResources` warning: all 23 added strings are referenced, and the 5 removed ones (`created_on`, `last_used_on`, `sign_count`, `attestation_label`, `broken_delete`) have no readers left.

### Task 9's final run, from `clean`

Run separately after `./gradlew --no-daemon clean`:

- `assembleDebug` → `BUILD SUCCESSFUL`; APK present: `app/build/outputs/apk/debug/app-debug.apk` (34,343,078 bytes).
- `testDebugUnitTest` → `BUILD SUCCESSFUL`; 16 classes, 117 tests, 0 failures, 0 errors.
- `lintDebug lint` → `BUILD SUCCESSFUL`; `lint-results-debug.txt` ends in `0 errors, 11 warnings`.

### Generator reproducibility (R1.2, AC1) — no toolchain drift

`python3 design/gen_logo.py` in the venv printed, verbatim:

```
wrote …/design/logo.svg
wrote …/design/logo-transparent.svg
wrote …/app/src/main/res/drawable/ic_launcher_foreground.xml
wrote …/app/src/main/res/drawable/ic_launcher_monochrome.xml
wrote …/app/src/main/res/drawable/ic_logo.xml
wrote …/app/src/main/res/values/colors.xml
```

(The paths print with the generator's `…/design/../app/…` shape; abbreviated here only at the repository root.) On the **first** run after the `BG` edit, `git status --porcelain` listed exactly `design/logo.svg` and `app/src/main/res/values/colors.xml` as modified, and `git diff --exit-code -- app/src/main/res/drawable design/logo-transparent.svg app/src/main/res/values/themes.xml` was **clean** (AC2). Re-running the generator on the committed tree leaves `git status --porcelain` **empty**, which is what makes AC1 reproducible. The cairosvg/pillow drift caveat §15 warns about did **not** occur: `ic_logo.xml`'s cropped viewbox is unchanged.

### Data and scope checks (AC2, AC20–AC22, AC24)

- `app/schemas/net.keltsch.keltkey.data.KeltKeyDatabase/` holds exactly `1.json`, and `git diff main --stat -- app/schemas` is empty, so it is byte-identical to `main`.
- `KeltKeyDatabase` is still `@Database(…, version = 1, exportSchema = true)`.
- A grep over `app/src/main/java/` for `AutoMigration`, `: Migration`, `androidx.room.migration` and `fallbackToDestructiveMigration` prints **nothing**.
- `CredentialEntity` gains no field, and the only write to `rp_name` is the pre-existing `Authenticator.kt:209` (`rpName = prepared.options.rpName ?: prepared.client.rpId`) — no new writer exists; the new code only reads it (AC20).
- `git diff main --name-only` touches **21** files and **none** under `authenticator/`, `webauthn/`, `verification/`, `keystore/`, `provider/`, nor any file on the "Not changed" list (`CredentialEntity.kt`, `CredentialDao.kt`, `CredentialRepository.kt`, `KeltKeyDatabase.kt`, `DisplayUser.kt`, `1.json`, `CredentialListViewModel.kt`, `OnboardingScreen.kt`, `ui/theme/Theme.kt`, the three drawables, both mipmaps, `themes.xml`, `design/logo-transparent.svg`, `app/build.gradle.kts`, `gradle/libs.versions.toml`, `AndroidManifest.xml`) — verified by grepping the diff list for all of them (AC2, AC21, AC22).
- `versionCode = 2` unchanged; `app/build.gradle.kts` and `gradle/libs.versions.toml` are not in the diff, so **no dependency was added** (AC10, AC24).
- No hard-coded display string in the new composables: a grep for `"` over the five `ui/credentials/` files returns only four **trailing comments** that quote the a11y phrasing, and no string literal in code (AC16).
- `broken_marker` exists as **no resource**. `❌` appears nowhere in rendered output; it occurs twice in `CredentialHeader.kt` as **comment text only**, in the KDoc and the commented marker line that design §8.5 prints verbatim so M9's flip stays mechanical. This is the one literal deviation from task 9's "no `❌` anywhere in `app/src`": design §8.5 and task 5 explicitly require that commented line, and a comment reaches no screen (AC6 is about the row).

### Implementation choices that the design left to the first build

- **Touch target — §11.2's branch 1 applies.** `Modifier.minimumInteractiveComponentSize()` **resolves** in the material3 behind Compose BOM `2026.09.00` and is **not deprecated** there: probed by compiling it, which produced no error and no deprecation warning (`compileDebugKotlin --rerun-tasks`, grep for `deprecat`/`minimumInteractive` → nothing). All three pills therefore reserve a 48 dp target without growing beyond the chip's 32 dp visual height; the `Modifier.sizeIn(minHeight = 48.dp)` fallback was **not** needed. Device check 32 judges the result.
- **The chevron and back arrow resolve from `material-icons-core`.** `Icons.AutoMirrored.Filled.KeyboardArrowRight` and `Icons.AutoMirrored.Filled.ArrowBack` both compile with no added dependency (D6); `material-icons-extended` was not added.
- **`FlowRow`, `BasicAlertDialog`, `TopAppBar`, `minimumInteractiveComponentSize`**: the `@OptIn` markers of §2 compile with no redundant-annotation warning.

### What was *not* verified here

- **Everything visual.** No device and no emulator were available, and no Compose UI test framework was introduced (D19, R7.4). The two-line layout, the icon spanning both lines, the icon-column width, the aligned value column, the white disc in both themes and in the system passkey sheet, the chevron, the three dismiss paths, back navigation, rotation, scroll restoration, TalkBack output and the rendering of the strike-through are **device checks 28–36**, all ⬜ and none claimed.
- The *rules* behind those renderings are unit-tested: the 19 normalized-name rows of §6.4 (including the two `\u202E` / `\u200B` security tests and the degenerate empty input), and `isAttested` across all three tags plus the six tag × `hasKey` combinations that decide the `🪪` and the strike-through.
