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
| T2 | **The parts** are a table in `plan.py`: group, part, steps, expected minutes. The matrix holds one entry per part and API level; `run.py` gets the part and runs only its steps after the group's setup with the part's options. The boundaries of §2 are a starting point; the implementer sets them by the steps' dependencies (M6) and records the final table in §2. | §2 |
| T3 | **The order** comes from the expected minutes in the table, ascending; ties by group and API level. | §2 |
| T4 | **`adbr` in `boot.sh`** also retries when a read returns nothing while `adb get-state` does not answer `device`, as for a connection error; a command that fails with its own error still ends the script. | §3 |
| T5 | **The report** keeps one line per job, now per part ("G5c API 34"); `report.py`'s tests and `plan.py`'s tests cover parts, the order and the refusal. | §1, §2 |
| T6 | **Facts to verify** (task 1): §4. | §4 |

## 1. The test apps

`keltkey-test-apps` (build-test-apps) holds `app.keltkey.testapp.probe.copy1.apk` to `copy3.apk` and
`app.keltkey.testapp.slots.copy1.apk` to `copy17.apk`. The `apks` job then only downloads: no checkout of Gradle, no
SDK; its run time falls from about 7 minutes to about 1. A started run needs a `build-apk` run with all four
checkboxes ticked (today's three plus *Also build the test apps*).

## 2. Parts, run times and order

Expected minutes per job: about 5 minutes of runner start, boot and setup, plus the steps' measured times (full runs
49421034010, 49488317704, 49395772746). Boundaries for G3, G5 and G9 by time; G6's is open.

| Order | Job | Parts of its group | Steps | Expected min |
|---|---|---|---|---|
| 1 | G1 API 34 | 1 | all | ~4 |
| 2 | G1 API 37 | 1 | all | ~6 |
| 3 | G7 API 34 | 1 | all | ~6 |
| 4 | G4 API 34 | 1 | all | ~9 |
| 5 | G8 API 34 | 1 | all | ~10 |
| 6–7 | G6a API 34, 37 | 2 | open | ~20 |
| 8–9 | G6b API 34, 37 | 2 | open | ~20 |
| 10 | G8 API 37 | 1 | all | ~20 |
| 11 | G9b API 37 | 2 | 7–10 | ~22 |
| 12 | G9a API 37 | 2 | 1–6 | ~23 |
| 13 | G4 API 37 | 1 | all | ~25 |
| 14 | G7 API 37 | 1 | all | ~25 |
| 15 | G2 API 34 | 1 | all | ~25 |
| 16 | G3c API 37 | 3 | 16–20 | ~25 |
| 17–18 | G5d API 34, 37 | 4 | 17–20 | ~26 |
| 19 | G2 API 37 | 1 | all | ~28 |
| 20 | G3a API 37 | 3 | 1–8 | ~29 |
| 21–22 | G5a API 34, 37 | 4 | 1–4 | ~32 |
| 23–24 | G5c API 34, 37 | 4 | 13–16 | ~32 |
| 25–26 | G5b API 34, 37 | 4 | 5–12 | ~33 |
| 27 | G3b API 37 | 3 | 9–15 | ~33 |

27 jobs; GitHub Free runs 20 at once, so jobs 21–27 start when the first ones end (minutes 4–20). A full run is
expected to take about 55 minutes including `plan` and `apks`.

## 3. Boot

Run 49488317704's G8 API 37: the emulator logged "Boot completed", then "device offline"; the last boot check read
nothing and got no connection error, so `adbr` did not retry and `boot.sh` ended with "the emulator did not boot". T4
covers every `adb` call of `boot.sh`, not only that check.

## 4. Facts to verify

- F1: GitHub starts a matrix's jobs in their listed order when more are queued than run.
- F2: check 325 (G4) holds with the occupier copies 1–17.
- F3: the final boundaries keep every part at about 35 minutes or less in a full run.

## 5. Documentation

- `TECHNICAL.md`, *Emulator checks on GitHub*: the `build-apk` run with four checkboxes, the parts and their names, the
  order, the expected run time.
- `TESTS.md`: checks 425 and 426 as not run, and the summary sentence for them.
- `TECHNICAL.md`'s *Specs* table: the row `emulator-checks-split`.
