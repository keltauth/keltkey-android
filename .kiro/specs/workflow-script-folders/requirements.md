# Requirements: workflow scripts in per-workflow folders

Related: [design](design.md) ("M*n*", "T*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [test workflow requirements](../ci-test-workflow/requirements.md)

## Introduction

On `main`, most scripts that only one workflow runs lie directly in `.github/workflows/`, next to the workflow files,
so a reader cannot tell which workflow uses which script. The tests of the proof-of-possession check and of the pinned-list
scripts run inside the workflows that use those scripts: the first before every proof check, the second before every
weekly update.

After this change, the scripts of `build-apk.yml`, `signing-certificates.yml` and `update-pinned-lists.yml` lie in
folders named after those workflows, with their tests next to them. The scripts of `verification-metadata.yml` and
the local scripts in `docs/scripts/` stay where they are. The two tests run in the test workflow `.github/workflows/tests.yml` (spec `ci-test-workflow`), each in
its own job and only when its files changed. The proof check's test reads a fixed test list of its own instead of
the bundled Public Suffix List, so it depends only on the files of its folder.

The workflows behave as before, apart from where these two tests run. The maintainer's decisions are recorded in the
[design's decision log](design.md#0-decision-log-authority), which is the authority.

## Glossary

- **Moved scripts:** the eight files of design §2, each moved from `.github/workflows/` into
  `.github/workflows/build-apk/`, `.github/workflows/signing-certificates/` or `.github/workflows/update-pinned-lists/`.
- **Old paths:** the paths of the moved scripts on `main` at `8b62118`, directly in `.github/workflows/`.
- **Test workflow:** `.github/workflows/tests.yml`, with its job `changes` and the script
  `.github/workflows/tests/changes.sh`.
- **Bundled list:** `app/src/main/res/raw/public_suffix_list.dat`, the Public Suffix List the app and the proof check
  read.
- **Test list:** `.github/workflows/signing-certificates/test-public-suffix-list.dat`, the fixed list of design §3.1.
- **Current documents:** every file of the repository outside `.git/`, `.kiro/specs/` and `.agents/`.

## Requirements

### Requirement 1: The layout (M1)

1. Each moved script SHALL lie in the folder of design §2, with the same content apart from the edits of design §3
   and the same file mode.
2. `push-verification-metadata.sh`, `push-verification-metadata-test.sh` and `report-verification-metadata.sh` SHALL
   stay directly in `.github/workflows/`, and nothing under `docs/scripts/` SHALL move.

### Requirement 2: References to the moved scripts (M2)

1. No current document SHALL name an old path. Every workflow step, path filter, file list, usage text, code comment
   and document that still names a moved script after the removals of Requirement 5 and design T3 SHALL name its
   new path.
2. From its new place, every moved script and test SHALL find the files it uses as it did on `main`: the three tests
   and `verification-canary.sh` from any working folder, `check-signing-proof.py` from the repository root (its
   usage), and `update-pinned-lists.sh` with the clone it lies in as its default repository.
3. No spec under `.kiro/specs/` other than this one SHALL change.

### Requirement 3: The tests in the test workflow (M3)

1. The test workflow SHALL have two more test jobs: `signing-proof`, which runs
   `python3 .github/workflows/signing-certificates/check-signing-proof-test.py`, and `pinned-lists`, which runs
   `.github/workflows/update-pinned-lists/update-pinned-lists-test.sh`. Each SHALL be its own job, in the shape of the
   existing test jobs (ci-test-workflow Requirement 3.3), and SHALL be in the `needs` of the job `tests`.
2. `changes.sh` SHALL set the outputs `signing-proof` and `pinned-lists`, each from one block in the style of the
   existing blocks, and the job `changes` SHALL pass them on.
3. `signing-proof` SHALL run when a file under `.github/workflows/signing-certificates/` changed, that is
   `check-signing-proof.py`, its test or the test list (design T1). It SHALL NOT run because the bundled list or any
   other input of the check changed. `pinned-lists` SHALL run when a file under `.github/workflows/update-pinned-lists/`
   changed.
4. Both SHALL also run in every case in which every test runs (ci-test-workflow Requirement 2.3 and 2.4): a change to
   `tests.yml` or under `.github/workflows/tests/`, a manual run, a branch's first push, and a failed `git diff`.
5. `sign-action` and `sign-helper` SHALL run in exactly the cases in which they ran before.

### Requirement 4: The proof check's test list (T1)

1. `check-signing-proof-test.py` SHALL NOT read the bundled list or any other file outside its own folder, apart from
   the temporary repositories it creates.
2. Every case of the test that reads a list file SHALL read the test list instead of the bundled list: the cases that
   assert that every rule is read, the public suffixes and the registrable names, and the fixture repository, which
   holds the test list where the check reads the bundled list.
3. The test list SHALL hold the rules these cases need, in the format of the bundled list, including wildcard,
   exception and Unicode rules, so the cases keep testing the check's reader of the list (design §3.1).

### Requirement 5: The workflows that used to run the tests (M3, M5)

1. `signing-certificates.yml` SHALL have no step that runs the check's test. It SHALL still run on a pull request that
   changes `app/signing-certificates/`, the workflow itself or the check script, and its job *proof of possession*
   SHALL check the proof as before.
2. `update-pinned-lists.yml` SHALL have no step that runs the scripts' test. Its scheduled and manual runs SHALL run
   no test and no file of the run's commit other than `update-pinned-lists.sh` and the `compare-pinned-lists.py` it
   calls, and SHALL update the lists as before.
3. `build-apk.yml` and `verification-metadata.yml` SHALL run the same steps as before, with the new paths:
   `verification-metadata.yml` keeps running `verification-canary-test.sh`.

### Requirement 6: Spec and documentation (M4)

1. This spec folder SHALL hold `requirements.md`, `design.md`, `tasks.md` and `device-test.md`.
2. `TECHNICAL.md` SHALL name the new paths, describe the two new test jobs and when they run, state the layout rule
   and its current exceptions, say that the proof check's test uses its own test list, and have one row for this spec
   in its *Specs* table (design §6.1).
3. `TESTS.md` and `device-test.md` SHALL hold checks 371–375; `TESTS.md` check 348 SHALL get a short note that names
   this change (design §6.2).
4. `README.md` and `FORKING.md` SHALL stay unchanged; on `main` neither names an old path.

## Acceptance criteria

1. `git diff -M --summary main` lists each of the eight moves of design §2 as a rename and shows no mode change for
   them.
2. This search over the working tree, run from the repository root, prints nothing:

   ```bash
   grep -rnE '\.github/workflows/(check-config\.sh|verification-canary(-test)?\.sh|check-signing-proof(-test)?\.py|update-pinned-lists(-test)?\.sh|compare-pinned-lists\.py)' . \
     --exclude-dir=.git --exclude-dir=.agents | grep -v '^\./\.kiro/specs/'
   ```
3. Locally, from the repository root and from another folder, `python3 .github/workflows/signing-certificates/check-signing-proof-test.py`,
   `.github/workflows/update-pinned-lists/update-pinned-lists-test.sh` and
   `.github/workflows/build-apk/verification-canary-test.sh` pass; `.github/workflows/build-apk/check-config.sh`
   prints "Repository configuration complete." with the three variables set, and without them prints
   `::error::Missing repository configuration: APPLICATION_ID, DEVELOPER_NAME, DEVELOPER_EMAIL. See FORKING.md.` and
   exits with status 1; and every script path that a workflow file names exists and is executable (design §8.1).
4. A copy of the folder `.github/workflows/signing-certificates/` in a temporary folder outside the repository passes
   `python3 ‹copy›/check-signing-proof-test.py` (design §8.1).
5. `update-pinned-lists.sh` takes the clone it lies in as its default repository (design §8.1).
6. The local check of `changes.sh` (design §8.2) gives, for a push of a change to `check-signing-proof.py` only
   `signing-proof=true`; for `test-public-suffix-list.dat` only `signing-proof=true`; for `compare-pinned-lists.py`
   only `pinned-lists=true`; for `public_suffix_list.dat` and for `README.md` all four `false`; and for `tests.yml`
   and a manual run all four `true`.
7. On this change's pull request: the test workflow runs `changes`, `sign-action`, `sign-helper`, `signing-proof`,
   `pinned-lists` and `tests`, all successful (check 371); `build-apk.yml` succeeds, running the canary and the
   configuration check from `.github/workflows/build-apk/`, and `sign` logs the fingerprint
   `19:DB:C6:2D:88:8A:C7:A2:FE:DD:DF:D7:9B:5E:78:BC:89:79:03:E2:E6:C5:A8:4D:AB:2D:5D:44:7E:07:78:6A` (check 372);
   `verification-metadata.yml` succeeds, running `.github/workflows/build-apk/verification-canary-test.sh` (check
   373); `signing-certificates.yml` runs without a test step and succeeds (check 374).
8. A manual run of `update-pinned-lists.yml` on this change's branch succeeds with the steps *Fetch the scripts* and
   *Update the pinned lists* only (check 375).
9. `git diff main --stat -- .kiro/specs` shows only the new folder `workflow-script-folders/`.

## Out of scope

- Moving `push-verification-metadata.sh`, its test and `report-verification-metadata.sh`, and
  running `verification-canary-test.sh` or the verification-metadata tests in the test workflow.
- A rule for a script that several workflows use; no such script exists outside `docs/scripts/`.
- Any change to what the moved scripts and tests do, beyond the edits of design §3 (the new paths, and the proof
  check's test reading the test list).
- Running the pinned-list scripts' test before each weekly update.
- Whether the weekly update should also check that the proof check reads every rule of a new list: a later decision.
- Steering for the workflow layout and spec rules: a separate change. No file under `.kiro/steering/` changes.
- Recording results of earlier specs' checks, such as 368–370.
