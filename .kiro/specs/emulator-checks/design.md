# KeltKey — Design: a permanent emulator suite for KeltKey's device checks

Related: [requirements](requirements.md) ("R*n*") · [spec conventions](../../steering/keltkey-specs.md) · [workflow scripts](../../steering/keltkey-workflows.md) · [build-apk-inputs design](../build-apk-inputs/design.md) · [insecure-build design](../insecure-build/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M26**, its technical decisions **T1–T13**. Decisions of earlier specs are qualified with their spec folder name.

## 0. Decision log (authority)

### Maintainer decisions

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MUST | **One permanent workflow on `main` runs the emulator checks**, so that no throw-away branch is needed for them. | — |
| M2 | MUST | **It starts only by hand**, because a run takes long. | — |
| M3 | MUST | **The checks are grouped by the device state they need; a run takes any set of groups, or all.** | — |
| M4 | MUST | **API 34 and API 37 are selectable at the start, both ticked by default.** | — |
| M5 | MUST | **Only the current target state is checked:** security gates, refusals and blocking messages, what a user needs to use the app, no data loss, TalkBack's spoken text; no comparison with an earlier state, no per-spec "keeps working" check, nothing that needs real key protection, a real phone, a signed build or a matter of taste. The suite's checks are those of §3. | — |
| M6 | MUST | **TalkBack's spoken text is read from logcat;** if that is not possible, the suite has no TalkBack checks. | — |
| M7 | MAY | **webauthn.io is the test site;** when it is down, the run reports it. | — |
| M8 | MUST | **Texts are checked in English; each page is checked once in a right-to-left language** for the positions of menus and controls. | — |
| M9 | MUST | **The clock-dependent checks are in the suite** (59, 60, 81). | — |
| M10 | MUST | **Check 122:** the Welcome page is accepted under Arabic, and the Info page is checked under English. | — |
| M11 | MAY | **Check 325 is a trial:** if keystore2 does not prune the insecure build's software-key operations, it is removed. | — |
| M12 | MAY | **The groups and their order are those of §3.** | — |
| M13 | MUST | **One job per group and API level, all in parallel;** every group runs a small setup of its own, so no group depends on another. | — |
| M14 | MUST | **The APKs come from a `build-apk` run** named at the start. | — |
| M15 | MUST | **A last job combines the jobs' results into one message.** | — |
| M16 | MAY | **One shared setup for all groups.** | — |
| M17 | MAY | **The UI is driven by Python scripts (standard library only) over `adb`, `uiautomator dump` and Chrome's DevTools socket**, reusing the throw-away harness of the insecure-build checks. | — |
| M18 | MAY | **Elements are found by their string's resource name:** the harness reads `strings.xml` (and `values-ar/` for the RTL pass) of the checked-out commit and looks for the current text. **Where that fails** (an element without its own text, a merged row or button, the same text twice on a screen), **the app gets a `testTag`**, named after the resource name where there is one, with `testTagsAsResourceId` on at the root. Users see and hear no difference. | — |
| M19 | MAY | **The test apps get their own dependency verification** before CI builds them, as their README plans; `build-apk` covers it as M26 says. | — |
| M20 | MAY | **A stub `emulator-checks.yml` is merged first**, so that GitHub dispatches the workflow on the change's branch during development. | — |
| M21 | MAY | **The parts of the scripts that need no device** (the inputs to the matrix, the combined report) **get unit tests in `tests.yml`.** | — |
| M22 | MAY | **`TESTS.md` results are recorded by hand** from the run's report; the summary names the suite and the checks it covers. | — |
| M23 | MAY | **Any successful `build-apk` run of this repository is accepted;** the report names its branch and commit. | — |
| M24 | MAY | **Each emulator job has a time limit of 120 minutes.** | — |
| M25 | MAY | **The suite's own checks are 416–419** (§7). | — |
| M26 | SHOULD | **The dependency verification covers the test apps as it covers the app.** Each test app has its own metadata file with the app's rules (allowed head, only new entries, aapt2 for Linux, macOS and Windows), its own settings check and a canary. `build-apk`'s strict mode compares both test apps' files with the base and builds both apps strictly; its write mode regenerates them, and the push job pushes them to the `deps-verify` branch together with the root file. | **dependency-verification M4**, **M13** and **T2**, as far as the generation and the local script cover only the app's build; **dependency-verification M20**, as far as the test apps' verification is out of scope and the documentation says that they are not verified; **dependency-verification M10** and **T9**, as far as the push job validates and pushes one file; **dependency-verification M21**, **T18** and **T19**, as far as the settings check and the canary cover only the root build; **verification-in-build-apk M4**, **T3** and **T4**, as far as the comparison with the base and the strict runs cover only the root file and the app's five task sets; **verification-in-build-apk M5** and **T7**, as far as the write mode regenerates, compares and hands over only the root file |

### Technical decisions

| # | Decision | Where |
|---|---|---|
| T1 | **Inputs:** `BUILD_RUN` (string, required), `API_34` and `API_37` (boolean, default `true`), `G1` … `G9` (boolean, default `true`), each with the group's name as description; 12 of the 25 inputs GitHub allows. | §1 |
| T2 | **Jobs:** `plan` checks the inputs and the `build-apk` run and writes the matrix; `apks` downloads D, N, R and I and builds the test apps once; `run` is the matrix of (group, API); `report` runs with `if: always()`. No secret; permissions as §2. | §1, §2 |
| T3 | **R is the release build of `build-apk-inputs`,** the artifact `keltkey-fakerelease-apk`; the `build-apk` run needs all three checkboxes of that spec ticked. | §1 |
| T4 | **The emulator** is booted as in the throw-away runs: the Google Play x86_64 image of the API level, a `pixel_6` AVD with a 6 GB data partition, 4 GB RAM and no hardware keyboard, headless with KVM and SwiftShader. | §4 |
| T5 | **Step results** as the requirements' glossary; a step lists its checks; `blocked` names the step it waited for. | §4 |
| T6 | **Evidence per job:** `report.json`, `report.md`, screenshots (black where FLAG_SECURE applies, as expected), UI dumps, the emulator's log and logcat; the artifact `evidence-‹group›-api‹n›`. | §4 |
| T7 | **RTL** uses Arabic (`ar`), which KeltKey ships, set as the app language. | §3 |
| T8 | **Scripts** in `.github/workflows/emulator-checks/` (keltkey-workflows). | §4 |
| T9 | **Feasibility points** F1–F6 (§5) are checked in the suite's first run; a failed point makes its steps `not feasible`, and the maintainer decides whether they leave the suite. | §5 |
| T10 | **The stub** (M20) is `.github/workflows/emulator-checks.yml` with the inputs of T1 and one job that prints that the suite is not implemented yet, with `permissions: {}`; it is merged with this spec folder in a first pull request. | §1 |
| T11 | **The test apps' verification** (M19, M26): `tools/test-apps/probe/gradle/verification-metadata.xml` and `tools/test-apps/slot-occupier/gradle/verification-metadata.xml`, created once with the root file's allowed head and an empty `<components>`, then written by `docs/scripts/update-verification-metadata.sh` with the same rules as the app's file (`assembleDebug` of each test app, and the aapt2 jars of the three systems); each test app's `settings.gradle.kts` has the root's settings check and its `gradle.properties` sets strict mode; the `apks` job builds the test apps (and the probe copies 2 and 3, the occupier copies the checks need) with strict verification. | §4.1 |
| T13 | **`build-apk` and the test apps** (M26): the comparison, the strict runs, the write runs, the hand-over and the push cover the three files; a test app's file the base lacks is compared against the allowed head with an empty `<components>`, a removed one is refused; the existing tests of the changed scripts cover the test apps. | §4.1 |
| T12 | **Facts to verify** (task 2): §5, F7–F9. | §5 |

## 1. Workflow

```
emulator-checks.yml (workflow_dispatch only; no secret)
  plan      inputs, the build-apk run and its artifacts ─► matrix [(group, api)], refusal with its reason
  apks      D, N, R, I from the run; Probe (+ copies 2, 3) and Occupier (+ copies) built ─► artifact, 1 day
  run       matrix, fail-fast off: boot ─► setup --group G‹n› ─► the group's steps ─► evidence
  report    if: always(): every job's report.json ─► step summary and artifact emulator-report
```

API 37 only: G3 and G9. On API 34 the steps marked "37" in §3 are `not on this API`, because API 34's Chrome 113
does not offer KeltKey (TESTS.md 289, 302) and API 34 has no TalkBack (TESTS.md 405).

## 2. Permissions

Workflow level `permissions: {}`. `plan` and `apks`: `actions: read` (the other run and its artifacts) and
`contents: read`; `run`: `contents: read`; `report`: none. No `pull_request` or `pull_request_target` trigger, so only
someone with write access starts a run.

## 3. Groups

Builds: D, N, R, I and the test apps as the requirements' glossary. "Ready" means: I installed and past its notice, a
PIN and a fingerprint set, the Welcome page accepted, setup done, KeltKey turned on as passkey provider, notifications
allowed, the probe installed; on API 37 also one passkey for webauthn.io.

| Group | Content | Setup builds | API | Checks |
|---|---|---|---|---|
| G1 | Gate builds D, N, R | nothing (fresh emulator) | both | 4 |
| G2 | First start of I and every gate up to a set-up app | D installed, the probe installed | both | 22 |
| G3 | Passkeys | ready | 37 | 34 |
| G4 | App checks (probe) | ready + passkeys for 4 sites (37) | both | 12 |
| G5 | TOTP codes | ready | both | 46 |
| G6 | Settings and Info | ready | both | 9 |
| G7 | Clock | ready + a passkey in the trash (37) | both | 3 |
| G8 | Broken entries (removing the screen lock) | ready + passkeys (37, one renamed, one in the trash) and codes (one in the trash) | both | 8 |
| G9 | TalkBack | a screen lock and a fingerprint; TalkBack on with verbose logging | 37 | 15 |

Where a check expects *StrongBox* or *TEE*, the suite expects *Software* (I's keys); where it reads an attestation
decision, it reads I's log line, because a software key always answers `none`.

### G1 — Gate builds (D, N, R)

Setup: none. The group starts on the freshly booted emulator: no screen lock, none of KeltKey's builds installed.

| Step | Check | What happens |
|---|---|---|
| 1 | 299 | Install D, N and R in turn, without a screen lock: each shows the TEE gate as its first screen; back leaves; D's log holds the TEE failure lines |
| 2 | 293 | N and R write no `KeltKey` line and no library line up to the gate |
| 3 | 410 | A file of the former bypass file's name: D and N still show the gate, and D logs nothing about it |
| 4 | 299 | Set a PIN: D, N and R still show the gate |
| 5 | new (from 68 / 302) | 37: turn D on as passkey provider in Android's settings; webauthn.io offers no KeltKey create entry |

### G2 — First start and the gates (I)

Setup: install D (for 404) and the probe; no screen lock, I not installed. In the maintainer's order:
lock, try a passkey, turn passkeys on, try again, use an app, turn notifications on, use the app again.

| Step | Check | What happens |
|---|---|---|
| 1 | 404 | Install I next to D: its own app, "Insecure KeltKey", red disc, diagnostic System-log line, stub. Then uninstall D |
| 2 | 405 | The red notice at every process start: back, *Continue*, rotation, a new process, dark mode |
| 3 | 411 | RTL pass of the notice in `ar` |
| 4 | 170 | Without a screen lock only the screen-lock gate; back leaves; reopening shows it again |
| 5 | 171 | *Set screen lock*: returning without a lock keeps the gate; setting a PIN leads to the Welcome page. Enrol a fingerprint (setup) |
| 6 | 67 | Welcome page; back and a force-stop store nothing; *Clear storage* brings the notice and the Welcome page back |
| 7 | 160 | Before acceptance, a shared picture and an `otpauth://` link show the Welcome page and save nothing |
| 8 | 68 | 37: turn I on as provider in Android's settings; webauthn.io gets no KeltKey create entry; the log line. Then turn I off again |
| 9 | 69, 75 | The checkbox and its label toggle; Continue enabled only while ticked; the tick and the page survive a rotation |
| 10 | 122 (part) | Switch the app language to `ar` (RTL pass of the Welcome page), tick and *Continue* |
| 11 | 174, 202 (part) | The setup step with KeltKey turned off: status line, steps, *Open passkey settings* (RTL pass, still `ar`); then the app language back to English |
| 12 | 175 | No way past the setup step: back, reopening, rotation, a fresh start |
| 13 | 1 | The settings gear under *Additional services* opens the setup step |
| 14 | 176 | 37: webauthn.io with KeltKey still off (no KeltKey entry); turn KeltKey on and return: the notifications step comes first |
| 15 | 328 | *Not now*: the red dot on *Settings* |
| 16 | 2 (first passkey) | 37: register on webauthn.io through KeltKey (the home check of 2 is G3; here it only provides the passkey) |
| 17 | 322 (part) | Probe asks for webauthn.io while notifications are off: nothing is counted |
| 18 | 328 | *Turn on notifications*: the permission dialog; after two denials Android's notification settings; turning off only the channel *Passkey requests from apps* shows the dot; then allow |
| 19 | 320 (part) | Probe asks again: the notification *"Probe" wants to use passkeys for 1 site.* |
| 20 | 177 | A fresh start opens the start view, with KeltKey on and off |
| 21 | 1 | The settings gear now opens the start view |
| 22 | 188, 189, 190 | KeltKey turned off after setup: badge and card; a dismissed card stays gone until a fresh start; turned on again, badge and card go |
| 23 | 202 | The status row on the Settings tab |
| 24 | 121, 122 | In English, the Info page's Warning section shows "Confirmed on" with today's date and the Arabic statement that was accepted |

Steps 16, 17 and 19 need a stored passkey, so they run on 37 only; on API 34 the group goes from 15 to 18 and skips 19.

### G3 — Passkeys (37 only)

Setup: ready. Registrations go through Chrome on webauthn.io. The Snackbar checks (266, 267) use the registrations of
this group as they come.

| Step | Check | What happens |
|---|---|---|
| 1 | 277 | Attestation is off after installation |
| 2 | 406, 2, 3, 13 | Register and sign in: one prompt, "Software" pill, red chip, the sign counter goes up in the list and the detail screen |
| 3 | 265, 330 | No `Favicon` line, the KeltKey chip; the browser titles; no app-list download |
| 4 | 266, 267 | The Snackbar after a new passkey, *Missing site icons*, its choices and end conditions |
| 5 | 6, 12 | webauthn.io shows "device bound credential" and "device-bound passkey" |
| 6 | 4 | Registering the same account again is refused |
| 7 | 26, 181 | With attestation off, direct gives `decision=SETTING_OFF`; switch and label toggle; survives a force-stop |
| 8 | 407 | With attestation on, direct and none answer `none` with the all-zero AAGUID; no *Attested* pill. Then off again |
| 9 | 29, 31, 32, 33 | List rows, the detail card, pill explanations (*Software*), back and scroll position, rotation, live update |
| 10 | 41 | Rename |
| 11 | 268, 45 | A tap on the chip asks; *Cancel* downloads nothing; *Download* brings the icon into the header and the list |
| 12 | 47, 48 | In-flight behaviour; the whole chip is the touch target; the largest font size |
| 13 | 46 | Airplane mode: a refresh fails and leaves the icon unchanged |
| 14 | 269 | The confirmation off and on again |
| 15 | 53, 54, 55 | Move to the trash, the trashed passkey's card, restore, search with trashed passkeys |
| 16 | 56 | *Delete now* with the fingerprint: cancel, lock during the prompt, rotation, confirm |
| 17 | 57 | A passkey in the trash is not offered for sign-in; restored, it is |
| 18 | 58 | Re-registering a trashed passkey's account: cancelled keeps the trashed passkey, confirmed replaces it |
| 19 | 66 | Repeated quick swipes: no flapping |
| 20 | 64 | RTL pass of the list, the detail screen and the trash |

### G4 — App checks (probe)

Setup: ready + passkeys for four sites (on 37). Steps that count sites KeltKey holds a passkey for run on 37 only; on
API 34 the group runs 319 (b), 402, 324 and 326.

| Step | Check | What happens |
|---|---|---|
| 1 | 319 | The silent probe gets `false` for a held and for an unheld rpId, with no sheet |
| 2 | 320 | N sites, an alert on every request, a repeat keeps N, an unheld site changes nothing, the warning icon from 2 sites, a second probe copy gets its own notification, a silenced channel stays silent after a restart |
| 3 | 334 | The hint at 2–3 sites, the severe warning from 4; a burst leaves the final N |
| 4 | 321 | *Check*: the dialog and *Download* with "does not name …" per site; offline the sites stay pending; a forged `APP_CHECK` intent opens nothing |
| 5 | 322 | A swiped notification returns at the next request; back and outside tap change nothing; *Reject* starts again at 1 |
| 6 | 335 | A site that arrives while the dialog is open stays pending |
| 7 | 401 | The probe with an origin (a browser not on the list): no result, one notification per request |
| 8 | 402 | A create request from such a browser is refused before any prompt |
| 9 | 324 | Create in the probe: the prompt title, the download, the refusal, the key deleted, also with an excluded passkey |
| 10 | 326 | An unreachable site refuses; *Cancel* during the download signs nothing and deletes the key |
| 11 | 325 | Trial: the occupier holds the slots; a pruned operation prompts again without a second download |
| — | 331 | Covered by running this group on API 34 and 37 |

### G5 — TOTP codes

Setup: ready. Pictures are pushed to the emulator; links and shares are sent with `adb`; codes are compared with
`oathtool`.

| Step | Check | What happens |
|---|---|---|
| 1 | 408, 134 | Typed codes for SHA-1, SHA-256 and SHA-512 are saved in software and match `oathtool` |
| 2 | 137, 274 | The typing form's validation; a typed domain downloads nothing |
| 3 | 141, 221 | Showing a code: open and close rules, *Last used*, a bar on every row |
| 4 | 142, 143, 144 | Rotation and Home with an open row; FLAG_SECURE; the clipboard cleared |
| 5 | 130 | Each view keeps its own search text; empty after a force-stop |
| 6 | 132 (part), 133, 215 | The camera permission asked at once; a scanned code reaches the check screen; *Confirm* saves it |
| 7 | 247 | Camera, multi-part export |
| 8 | 132 (rest) | Permission denied for good: "+" opens the text screen, the camera screen offers *Open camera settings*; then granted again |
| 9 | 154, 156, 140 | From the gallery; refused pictures; refused QR codes |
| 10 | 157, 158 | One shared image; several; 21 refused |
| 11 | 159, 219 | Links; a link code through the check screen |
| 12 | 136, 218 | Expiry, cancelled prompt, cancel, back, Home, force-stop; the PIN instead of the fingerprint; a switch to the browser |
| 13 | 245, 246, 138 | The import screen from a link; nothing to import; a Google Authenticator export |
| 14 | 248, 250, 251 | Pictures and shares into one import; rotation and Home during the prompt; replaced exports |
| 15 | 278, 275, 147 | *Code saved* with an `image` parameter; *Edit domain*; the management screen |
| 16 | 306, 307, 308, 400 | Private hosts, a port other than 443, a private `image` host, hosts that are not globally reachable (IPv4) |
| 17 | 161, 166, 148, 244 | Origins and pills, the copies box, sorting and duplicates, the saved code in view |
| 18 | 145 | The codes trash |
| 19 | 182, 183, 184 | TOTP codes off and on; shares and links while off; *Start view* |
| 20 | 150 | RTL pass of the Codes view, open rows, the check screen |
| — | 252 | Home check of log privacy (also at the end of every group) |

### G6 — Settings and Info

Setup: ready.

| Step | Check | What happens |
|---|---|---|
| 1 | 178 | Tabs, the one top bar, (i), state across tab switches and rotation |
| 2 | 179, 195, 205 | Info tabs, the *KeltKey* tab's headings, the Settings link in the Codes intro |
| 3 | 180, 329 | Six sections, collapsible, the provider status and button by status |
| 4 | 225, 409, 212 | *Hardware capabilities* shows "Software" four times, no tap action; *Retest* |
| 5 | — | RTL pass of Info and Settings |

### G7 — Clock

Setup: ready + a passkey in the trash (on 37). The clock is set through the Settings app with automatic time off.

| Step | Check | What happens |
|---|---|---|
| 1 | 60 | 37: near the end of the 30 days the card reads "in 4 hours", then "in less than an hour", updating within a minute |
| 2 | 59 | 37: 31 days forward, the passkey in the trash is purged at return to the app, in the foreground and on a sign-in request |
| 3 | 81 | The confirmation date stays the acceptance day after a restart on a later day |

### G8 — Broken entries

Setup: ready + passkeys (on 37, one with a custom name, one in the trash) and codes (one in the trash).

| Step | Check | What happens |
|---|---|---|
| 1 | 172 | Removing the screen lock shows the gate with *Keys destroyed*; a new PIN opens the start view |
| 2 | 36, 49, 206 | 37: the broken passkey's cues, the inert chip with the prohibition sign, *Recovering this passkey* |
| 3 | 32 (part), 43 | 37: the *Broken* pill explanation; a broken passkey with a custom name can be renamed |
| 4 | 62 | 37: the broken passkey in the trash: both pills, no restore, removed at once |
| 5 | 61 | 37: a broken passkey is deleted at once |
| 6 | 146, 221 (part) | Broken codes: cues, *Key destroyed*, no bar, deleted at once |

### G9 — TalkBack (37 only)

Setup: a screen lock and a fingerprint, I installed, TalkBack on with verbose logging. The group builds its app state
itself with TalkBack on, reading TalkBack's spoken text from logcat (F1).

| Step | Check | What happens |
|---|---|---|
| 1 | 405 (part) | The notice's heading is read as a heading |
| 2 | 76 | Welcome: (i) "Info", the checkbox row with its state, the disabled Continue; accept |
| 3 | 202 (part), 191, 199 | The status row reads only its text; Settings, Info tabs, headings, switches and segmented buttons |
| 4 | 127 | The date line and the statement as one element |
| 5 | 212 (part), 205 (part) | *Retest*'s label; the Settings link announced as a link |
| 6 | 35, 51, 63 | A passkey row, the chip button, the trash header and its row actions |
| 7 | 149, 161 (part) | Code rows, what closes an open row, origins read with the name |
| 8 | 222, 223, 224 | Focus and reading after the prompt, on a closed row, on the check screen |
| 9 | 232, 233, 234, 235 | Tones by their `Tones:` log lines: on the list, for a shown code, while navigating, none without TalkBack |
| 10 | 43 (part), 35 (part) | After removing the screen lock: "Edit name" on a broken passkey; a broken row read as broken |

## 4. Harness

Scripts in `.github/workflows/emulator-checks/` (T8): booting the emulator, the shared setup with options per group,
one module per group, the helpers that read the screen, drive Chrome and compare codes with `oathtool`, and the report
(M17, M18). The throw-away harness of the insecure-build checks (`checks.py` and `ui.py` of branch
`emulator-checks/insecure-build`, run 48019143514, commit 879371c) is the starting point; nothing in it is binding.
`plan.py` (inputs to matrix) and `report.py` (combined report) have unit tests next to them, run by a job of `tests.yml`
(M21, keltkey-workflows).

App changes (M18) are only `testTag`s, the root's `testTagsAsResourceId` and nothing that changes what a user sees or
hears; each tag is added with the step that needs it.

### 4.1 Dependency verification of the test apps (M19, M26, T11, T13)

The three metadata files are the root `gradle/verification-metadata.xml` and the two test apps' files of T11. All
three have the same allowed head and are checked by the same `docs/scripts/compare-verification-metadata.sh`, of the
base commit in CI (verification-in-build-apk M7, M15).

- **Detection:** unchanged. `build-system-change.sh`'s expressions already match a test app's metadata file,
  `*.gradle.kts` and `gradle.properties`, so such a pull request is a build-system change.
- **Comparison with the base** (`build-system-change.sh compare`): each of the three files against the same file of
  the base commit. A test app's file the base lacks is compared against the allowed head with an empty
  `<components>`, so it may only add entries; a file the base has and the working tree lacks is refused. The result
  is `refused` when one file is refused, else `accepted` when one file adds entries, else `unchanged`; the log and the
  job summary list the lines per file.
- **Strict runs** (`update-verification-metadata.sh --verify`): after the app's five task sets, `assembleDebug` of each
  test app with `--refresh-dependencies`, and `resolveAapt2AllOs` for every aapt2 version the test app's file lists.
- **Write runs** (local and `--no-compare`): the same calls with `--write-verification-metadata sha256`, each writing
  its own build's file; locally, a refusal of any file restores all three.
- **Hand-over and push:** the artifact `verification-metadata` holds the three files under their repository paths; the
  push job accepts exactly those three regular files, compares each with the file of Dependabot's head commit as
  above, and replaces all three in the deps-verify commit.
- **Settings check and canary:** each test app's `settings.gradle.kts` fails a build whose mode is not strict, as the
  root's does; the canary also zeroes the Android Gradle plugin's checksums in each test app's file of its temporary
  copy and requires each test app's `help` to fail with a verification error.
- **Tests:** `build-system-change-test.sh`, `push-verification-metadata-test.sh` and `verification-canary-test.sh` cover
  the test apps' files: an added, a changed and a removed entry, a file the base lacks, a removed file, and a canary
  that fails for one test app only.

## 5. Feasibility points

| # | Point | Steps that depend on it |
|---|---|---|
| F1 | TalkBack is on the API 37 image, can be turned on with `adb`, and its verbose log has `Speaking fragment text=` lines (tag `SpeechControllerImpl`) | G9, and TalkBack parts elsewhere |
| F2 | The date can be set through the Settings app with automatic time off (no root on Play images) | G7 |
| F3 | Removing the screen lock destroys I's software keys, so entries become broken | G8 |
| F4 | The emulator's camera can show a QR code (virtual scene image or a fed image) | 132, 133, 215, 247 |
| F5 | `adb` can read the clipboard on API 34 and 37 | 144 |
| F6 | keystore2 prunes I's software-key operations when the occupier holds the slots | 325 |
| F7 | Once the stub is on `main`, a dispatch on another branch runs that branch's workflow file with its inputs | development (M20) |
| F8 | Gradle writes each test app's metadata file with `--write-verification-metadata sha256` and verifies the test app's build (also a copy) strictly with it | M19, M26 |
| F9 | Chrome on the API 37 image offers KeltKey and reaches webauthn.io, as in run 48019143514 | G2–G4, G7, G8 |

## 6. Documentation

- `TECHNICAL.md`: a section on the emulator suite: starting it, the `build-apk` run it needs, the groups, the results.
- `TESTS.md`: the summary names the suite and which checks it covers; the suite's own checks 416–419 as not run.
- `TECHNICAL.md`'s *Specs* table: the row `emulator-checks`.
- `TECHNICAL.md`, *Dependency verification*, and `tools/test-apps/README.md`: the test apps are verified like the app,
  with their own files, in `build-apk` and in the suite's `apks` job (M19, M26).

## 7. The suite's own checks

416–419 in `device-test.md`: a run with every group on both API levels; a run with one group; refused starts; the
report after a failed job.
