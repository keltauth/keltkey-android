# KeltKey — Design: emulator checks in shorter jobs, with the test apps from build-apk

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [emulator-checks design](../emulator-checks/design.md) · [build-test-apps design](../build-test-apps/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M9**, its technical decisions **T1–T6**. Decisions of
earlier specs are qualified with their spec folder name.

## 0. Decision log (authority)

### Maintainer decisions

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MAY | **The suite takes the test apps from the `build-apk` run's artifact `keltkey-test-apps`** (build-test-apps) and builds none itself. | **emulator-checks T2**, as far as `apks` builds the test apps, and **emulator-checks T11**, as far as the `apks` job builds them with strict verification |
| M2 | MAY | **The suite uses the copies numbered from 1**; the slot occupier's start delay stays "6 s plus the copy number", and check 325 is shown to hold with it. | — |
| M3 | MAY | **The boot problem is fixed:** a brief loss of the emulator's `adb` connection right after "Boot completed" no longer ends the job. | — |
| M4 | MAY | **No job is expected to run longer than about 35 minutes**, setup and steps together. | — |
| M5 | MAY | **G3 runs as 3 parts, G5 as 4, G6 and G9 as 2 each;** G1, G2, G4, G7 and G8 stay whole. | **emulator-checks M13**, as far as there is one job per group and API level |
| M6 | MAY | **A part's setup creates the state that the group's earlier steps would have created**, so no part depends on another. | — |
| M7 | MAY | **The start form stays as it is: one checkbox per group;** a ticked group runs all its parts. | — |
| M8 | MAY | **The jobs are listed shortest first**, so the first results arrive after a few minutes. | — |
| M9 | MAY | **Parts are named after their group and a letter** (G3a, G3b, G3c; G5a–G5d; G6a, G6b; G9a, G9b), in the job names, the report and the evidence. | — |

### Technical decisions

| # | Decision | Where |
|---|---|---|
| T1 | **`apks.sh`** downloads `keltkey-test-apps` with the four app artifacts, checks that it holds the 20 copies, and records each as `probe-‹n›` and `slots-‹n›` in `apks.json`; `test-apps.sh` and the `apks` job's Java, SDK and Gradle setup are removed. `plan` refuses a run without the artifact (R1.2). The harness's names `probe` / `probe-2` / … become `probe-1` / `probe-2` / … | §1 |
| T2 | **The parts** are a table in `plan.py` (`PARTS`): group, part, first and last step, expected minutes per API level. The matrix holds one entry per part and API level; `run.py` gets the part and runs only its steps, after the group's setup and the part's own setup (`PART_SETUP` in the group's module), which creates the state the part's steps read (M6). The boundaries are §2's. | §2 |
| T3 | **The order** comes from the expected minutes in the table, ascending; ties by group, part and API level. The minutes are §2's measured job minutes, rounded up. | §2 |
| T4 | **`adbr` in `boot.sh`** also retries when a read returns nothing while `adb get-state` does not answer `device`, as for a connection error; a command that fails with its own error still ends the script. | §3 |
| T5 | **The report** keeps one line per job, now per part ("G5c API 34"); `report.py`'s tests and `plan.py`'s tests cover parts, the order and the refusal. | §1, §2 |
| T6 | **Facts to verify** (task 1): §4. | §4 |

## 1. The test apps

`keltkey-test-apps` (build-test-apps) holds `app.keltkey.testapp.probe.copy1.apk` to `copy3.apk` and
`app.keltkey.testapp.slots.copy1.apk` to `copy17.apk`. The `apks` job then only downloads: no checkout of Gradle, no
SDK; its run time falls from about 7 minutes to about 1. A started run needs a `build-apk` run with all four
checkboxes ticked (today's three plus *Also build the test apps*).

## 2. Parts, run times and order

The boundaries follow the steps' dependencies (their `depends` and the state they read), so that a part's setup
recreates as little as possible (M6), and by the measured minutes, so that no part runs over about 35 minutes
(M4). Each part's setup runs after the group's setup (§3 of the emulator-checks design) and adds what the table
names; the passkeys and codes are made as the group's earlier steps make them. Minutes are job minutes (runner start,
boot, setup and steps) of run [49620103969](https://github.com/keltauth/keltkey-android/actions/runs/49620103969)
for the whole groups, G6 and G9, run [49631801635](https://github.com/keltauth/keltkey-android/actions/runs/49631801635)
for G3 and G5, and run [49605850492](https://github.com/keltauth/keltkey-android/actions/runs/49605850492) for G2;
`PARTS` holds them rounded up, which gives the order. *Check 425 min* are the job minutes of check 425's full run
[49642592503](https://github.com/keltauth/keltkey-android/actions/runs/49642592503) (first step to end); G3a API 37,
G3b API 37 and G5d API 34 took 35.9, 36.2 and 37.7 minutes, counted as about 35 (M4; [checks](device-test.md), 425).

| Order | Job | Steps | The part's setup adds | Measured min | Check 425 min |
|---|---|---|---|---|---:|
| 1 | G1 API 34 | all | — | 4.4 | 4.2 |
| 2 | G1 API 37 | all | — | 5.6 | 6.3 |
| 3 | G7 API 34 | all | — | 6.8 | 6.0 |
| 4 | G4 API 34 | all | — | 9.4 | 9.2 |
| 5 | G8 API 34 | all | — | 10.9 | 11.3 |
| 6 | G6a API 34 | 1–2 | nothing | 16.3 | 16.7 |
| 7 | G6a API 37 | 1–2 | nothing | 18.0 | 16.8 |
| 8 | G9a API 37 | 1–5 | nothing | 18.2 | 18.3 |
| 9 | G8 API 37 | all | — | 19.6 | 19.5 |
| 10 | G6b API 37 | 3–5 | nothing (no step of G6 reads another's state) | 22.0 | 22.9 |
| 11 | G6b API 34 | 3–5 | nothing | 22.3 | 21.3 |
| 12 | G2 API 34 | all | — | 24.7 | 25.3 |
| 13 | G7 API 37 | all | — | 24.6 | 24.6 |
| 14 | G4 API 37 | all | — | 26.4 | 30.1 |
| 15 | G2 API 37 | all | — | 27.4 | 29.3 |
| 16 | G5a API 34 | 1–5 | nothing | 30.0 | 34.1 |
| 17 | G9b API 37 | 6–10 | I accepted and set up as by step 2, with TalkBack paused; F1 probed (step 10 reads only step 6's passkeys) | 29.2 | 27.6 |
| 18 | G5b API 34 | 6–12 | step 1's device state: the camera granted and showing no code, no picture of the group | 30.3 | 30.7 |
| 19 | G5b API 37 | 6–12 | as G5b API 34 | 30.9 | 31.2 |
| 20 | G3a API 37 | 1–9 | nothing | 31.1 | 35.9 |
| 21 | G3c API 37 | 16–20 | webauthn.io passkeys a, b, c, d, e, f with webauthn.io's icon; b and d renamed Ghostb and Workd, b in the trash (as step 15 leaves them) | 31.9 | 33.9 |
| 22 | G5c API 34 | 13–16 | step 1's device state (steps 13–16 read no earlier code) | 31.1 | 31.1 |
| 23 | G5c API 37 | 13–16 | as G5c API 34 | 32.1 | 32.0 |
| 24 | G5a API 37 | 1–5 | nothing | 33.6 | 31.5 |
| 25 | G5d API 34 | 17–20 | step 1's device state and typed codes G5SHA1, G5SHA256, G5SHA512; one code each from the camera, the gallery, a shared image and a link, and an export link with the imported-link code and 12 further codes (20 codes, as by step 17 of a whole run) | 33.7 | 37.7 |
| 26 | G3b API 37 | 10–15 | webauthn.io passkeys a, b, c, d, then webauthn.io's icon through Settings; e registered with `direct` while attestation is off; f (`direct`) and g (`none`) while it is on; attestation off again | 34.7 | 36.2 |
| 27 | G5d API 37 | 17–20 | as G5d API 34 | 34.7 | 34.3 |

27 jobs; GitHub Free runs 20 at once, so 7 jobs wait until the first ones end. GitHub starts the waiting jobs in no
controlled order (F1), so a part of about 35 minutes may start only when the seventh-shortest running job ends (about
18 minutes after the start). A full run is therefore expected to take about 55 minutes including `plan`, `apks` and
`report`; the 25-job run 49620103969 took 53 minutes.

## 3. Boot

Run 49488317704's G8 API 37: the emulator logged "Boot completed", then "device offline"; the last boot check read
nothing and got no connection error, so `adbr` did not retry and `boot.sh` ended with "the emulator did not boot". T4
covers every `adb` call of `boot.sh`, not only that check.

## 4. Facts to verify

- F1: GitHub starts a matrix's jobs in their listed order when more are queued than run. **Does not hold:** in run
  [49620103969](https://github.com/keltauth/keltkey-android/actions/runs/49620103969) (25 jobs, listed shortest
  first) G1 API 34 and G1 API 37, listed first and second, waited while G3b and G5b, listed last, started; the waiting
  jobs then started as G6a API 37, G1 API 34, G1 API 37, G5c API 34, G5d API 37 (listed 7, 1, 2, 23, 18). The jobs
  stay listed shortest first (M8); §2's run time allows for any start order.
- F2: check 325 (G4) holds with the occupier copies 1–17. **Holds:** G4 API 37 step 11 passed with 17 of 17 copies
  holding their slots in runs [49605850492](https://github.com/keltauth/keltkey-android/actions/runs/49605850492)
  and [49612205006](https://github.com/keltauth/keltkey-android/actions/runs/49612205006).
- F3: the final boundaries keep every part at about 35 minutes or less in a full run. **Holds:** every job of §2 took
  34.7 minutes or less (runs 49620103969 and
  [49631801635](https://github.com/keltauth/keltkey-android/actions/runs/49631801635)), every part's setup passed, and
  every step passed or ended with its named reason; G5b step 9 fails on both API levels on its two static pictures,
  as expected until KeltKey's picture reader is fixed.

## 5. Documentation

- `TECHNICAL.md`, *Emulator checks on GitHub*: the `build-apk` run with four checkboxes, the parts and their names, the
  order, the expected run time.
- `TESTS.md`: checks 425 and 426 as not run, and the summary sentence for them.
- `TECHNICAL.md`'s *Specs* table: the row `emulator-checks-split`.
