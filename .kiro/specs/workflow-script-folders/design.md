# KeltKey — Design: workflow scripts in per-workflow folders

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [test workflow design](../ci-test-workflow/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M5**, its technical decisions **T1–T6**. Decisions of
earlier specs are always qualified with their spec folder name.

## 0. Decision log (authority)

### Maintainer decisions

| # | Decision | Overrules |
|---|---|---|
| M1 | **A script used by exactly one workflow lives in `.github/workflows/‹workflow name›/`**, the workflow's file name without `.yml`; a test sits next to its script. This change moves the eight scripts of §2. `push-verification-metadata.sh`, its test and `report-verification-metadata.sh` stay; `docs/scripts/` stays as it is (local scripts that CI also runs). | **fork-ready-builds T14**, **post-build-signing T18** and **T20**, **dependency-verification T14** and **T19**, **pinned-list-updates T2**, as far as each places its script or test directly in `.github/workflows/` |
| M2 | **Every reference to a moved script names its new path:** workflows (run steps, path filters, the file list of `update-pinned-lists.yml`), the scripts and tests themselves (usage texts, comments, paths relative to the script), `TECHNICAL.md`, `TESTS.md` and the other current documents. No earlier spec changes, also where it names an old path. | — |
| M3 | **The proof check's test and the pinned-list scripts' test run in `tests.yml`**, each in its own job with a block in `changes.sh`, an output of `changes` and an entry in the `needs` of `tests`: `signing-proof` and `pinned-lists`. They run when their files change, when the test workflow's own files change and on a manual run. `signing-certificates.yml` loses *Test the check*, `update-pinned-lists.yml` loses *Test the scripts* and fetches the test no longer. | **post-build-signing T20**, as far as the test runs in the job before the check; **pinned-list-updates T3**, as far as the job checks out three scripts and runs the test; **pinned-list-updates T12**, as far as the test runs in the job before the update; **ci-test-workflow M3** and **M4**, as far as they name only the tests `sign-action` and `sign-helper` |
| M4 | **This spec folder** with its four files; it describes the target state, without full code listings. | — |
| M5 | **The workflows behave as before**, apart from where the two tests run. | — |

### Technical decisions

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **The new tests' paths are their folders, and the proof check's test reads only files of its folder.** `signing-proof` runs on a change under `.github/workflows/signing-certificates/`: `check-signing-proof.py`, `check-signing-proof-test.py` and the test's fixed list `test-public-suffix-list.dat` (§3.1). It runs on no change to `app/src/main/res/raw/public_suffix_list.dat` or any other input of the check. Every case of the test that reads a list file reads the test list instead of the bundled list: the three cases on every rule read, the public suffixes and the registrable names, the other cases that use the same list, and the fixture repository. `pinned-lists` runs on a change under `.github/workflows/update-pinned-lists/`. Each folder holds exactly the files of its test, so a folder is the shortest exact expression. | **post-build-signing T20**, as far as its test (post-build-signing §10.4) reads the bundled list | §3, §3.1, §4.2 |
| T2 | **The two jobs have the shape of `sign-helper`** (§4.1); their step names are *Test the proof check* and *Test the pinned-list scripts*. | — | §4.1 |
| T3 | **`signing-certificates.yml` runs on the files that can change the proof check's result:** `app/signing-certificates/**`, the workflow and `check-signing-proof.py`. The test, the Public Suffix List and `PublicSuffixListTest.kt` leave its path filter, because they were there only for the test step; a pull request that changes only them has no changed folder, so the check could only pass. | **post-build-signing T17**, as far as its path filter (§8.1) lists the check's test, `public_suffix_list.dat` and `PublicSuffixListTest.kt` | §5.1 |
| T4 | **`update-pinned-lists.sh` takes the clone three folders above itself as its default repository.** | — | §3 |
| T5 | **`verification-canary-test.sh` places the canary at `.github/workflows/build-apk/verification-canary.sh`** in its fixture repository, as in the real one. | — | §3 |
| T6 | **Documentation** as §6. | — | §6 |

## 1. Overview

```
.github/workflows/
  build-apk.yml               build-apk/             check-config.sh, verification-canary.sh, verification-canary-test.sh
  signing-certificates.yml    signing-certificates/  check-signing-proof.py, check-signing-proof-test.py,
                                                     test-public-suffix-list.dat
  update-pinned-lists.yml     update-pinned-lists/   update-pinned-lists.sh, update-pinned-lists-test.sh, compare-pinned-lists.py
  tests.yml                   tests/                 changes.sh                    (already in this layout)
  verification-metadata.yml   push-verification-metadata.sh, push-verification-metadata-test.sh,
                              report-verification-metadata.sh                      (stay, M1)
```

GitHub reads workflows only from the files directly in `.github/workflows/`, so the folders never start a workflow;
`tests/` already relies on this (ci-test-workflow §2).

The test workflow gains `signing-proof` and `pinned-lists`. `signing-certificates.yml` keeps only the proof check,
and `update-pinned-lists.yml` only the fetch and the update. `build-apk.yml` and `verification-metadata.yml` only get
new paths. The proof check's test gets its own list file, so it no longer depends on the bundled list.

**Technology:** GitHub Actions YAML, Bash and Python 3 with the standard library, as on `main`; `actions/checkout`
pinned to the SHA the other jobs of `tests.yml` use. No new dependency, no new action.

## 2. The moves (M1)

| Old path | New path |
|---|---|
| `.github/workflows/check-config.sh` | `.github/workflows/build-apk/check-config.sh` |
| `.github/workflows/verification-canary.sh` | `.github/workflows/build-apk/verification-canary.sh` |
| `.github/workflows/verification-canary-test.sh` | `.github/workflows/build-apk/verification-canary-test.sh` |
| `.github/workflows/check-signing-proof.py` | `.github/workflows/signing-certificates/check-signing-proof.py` |
| `.github/workflows/check-signing-proof-test.py` | `.github/workflows/signing-certificates/check-signing-proof-test.py` |
| `.github/workflows/update-pinned-lists.sh` | `.github/workflows/update-pinned-lists/update-pinned-lists.sh` |
| `.github/workflows/update-pinned-lists-test.sh` | `.github/workflows/update-pinned-lists/update-pinned-lists-test.sh` |
| `.github/workflows/compare-pinned-lists.py` | `.github/workflows/update-pinned-lists/compare-pinned-lists.py` |

All eight are executable on `main`; `git mv` keeps the mode. `verification-canary-test.sh` lies in `build-apk/` next
to its script, although `verification-metadata.yml` runs it.

## 3. Path edits in the moved files and the workflows (M2, T1, T4, T5)

| File | Edit |
|---|---|
| `build-apk.yml` | *Verification canary* runs `.github/workflows/build-apk/verification-canary.sh`; both steps *Check the configuration* (in `build` and `build-nolog`) run `.github/workflows/build-apk/check-config.sh`. |
| `verification-metadata.yml` | *Test the metadata scripts* runs `.github/workflows/build-apk/verification-canary-test.sh`; its other two lines stay. |
| `signing-certificates.yml` | §5.1. |
| `update-pinned-lists.yml` | §5.2. |
| `build-apk/check-config.sh` | none: it names no path. |
| `build-apk/verification-canary.sh` | the usage comment and the usage message name `.github/workflows/build-apk/verification-canary.sh`. It finds the repository root with `git rev-parse --show-toplevel` from its own folder, which works at any depth. |
| `build-apk/verification-canary-test.sh` | the header names the new path; the fixture repository holds the canary at `.github/workflows/build-apk/verification-canary.sh` and runs it from there (T5), so the fixture keeps mirroring the repository and no old path is left. |
| `signing-certificates/check-signing-proof.py` | the usage line of the docstring names the new path. It reads the repository from its working directory, the checkout's root. |
| `signing-certificates/check-signing-proof-test.py` | the docstring names the new paths of the check and the test, and names the test list instead of the bundled Public Suffix List. The test finds the test list next to itself, as it finds the check, and no longer computes the repository root (T1). The fixture repository copies the test list to the check's list path (`proof.PSL_FILE`), so the check reads it there; the class list of `PublicSuffixListTest` is read from the test list. The cases `test_every_rule_of_the_bundled_list_is_read`, `test_public_suffixes_of_the_bundled_list` and `test_registrable_names_of_the_bundled_list` keep their assertions and are named `test_every_rule_of_the_test_list_is_read`, `test_public_suffixes_of_the_test_list` and `test_registrable_names_of_the_test_list`. The docstring of `PublicSuffixListTest` adds that the test list holds the rules of these cases. The docstring of `Repository` says the fixture holds the test list at the check's list path, instead of the bundled list. The comment on `sys.dont_write_bytecode` says "no `__pycache__` next to the scripts when run by hand". |
| `signing-certificates/test-public-suffix-list.dat` | new, §3.1. |
| `update-pinned-lists/update-pinned-lists.sh` | the default of `REPO_DIR` is the folder three levels above the script's folder, and the header says "three folders above it" (T4). `compare-pinned-lists.py` is still found next to the script. |
| `update-pinned-lists/update-pinned-lists-test.sh` | the header says that the test runs in the job `pinned-lists` of `tests.yml` and by hand from any folder, and names the new path. It finds both scripts next to itself and sets `REPO_DIR` for every run of the script. |
| `update-pinned-lists/compare-pinned-lists.py` | none: it names no path. |

Comments that cite earlier spec decisions (for example "post-build-signing T20") keep citing them; a comment that
says where the test runs says where it runs now.

**Why the depth matters.** `update-pinned-lists.sh` works with `git -C "$REPO_DIR"` only, and git commands also work
from a subfolder of a clone. A wrong depth inside the clone would therefore not fail, so the default is checked
directly (§8.1).

### 3.1 The test list (T1)

`.github/workflows/signing-certificates/test-public-suffix-list.dat` is a fixed excerpt of the Public Suffix List, a
regular file (not executable), in UTF-8 and in the format of the bundled list. It is not kept current: the weekly
update changes only the bundled list.

- **Header:** `//` comment lines that say the file is a fixed part of the Public Suffix List for
  `check-signing-proof-test.py`, holding the rules its cases need, and not kept current; then the MPL 2.0 notice
  ("This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0. …") as the bundled list's
  header carries it.
- **Sections:** `// ===BEGIN ICANN DOMAINS===` … `// ===END ICANN DOMAINS===` and
  `// ===BEGIN PRIVATE DOMAINS===` … `// ===END PRIVATE DOMAINS===`, with a `//` comment line above each group of
  rules and an empty line between groups, as in the bundled list.
- **ICANN rules:** `app`; `biz`; `*.ck`, `!www.ck`; `cn`, `com.cn`, `公司.cn`; `中国`; `com`; `io`; `jp`, `ac.jp`,
  `kyoto.jp`, `ide.kyoto.jp`, `*.kobe.jp`, `!city.kobe.jp`; `*.mm`; `uk`, `co.uk`; `us`, `ak.us`, `k12.ak.us`.
- **Private rules:** `blogspot.com`, `uk.com`, `github.io`.

Every rule is a line of the bundled list. Together they hold every kind of rule the reader handles: normal,
wildcard, exception and Unicode rules (`公司.cn`, `中国`), next to comments and empty lines. With them every case of
`check-signing-proof-test.py` passes with its assertions unchanged.

## 4. The test workflow (M3, T1, T2)

### 4.1 The jobs

`signing-proof` and `pinned-lists` follow `sign-helper` exactly: `needs: changes`,
`if: needs.changes.outputs.‹job› == 'true'`, `runs-on: ubuntu-latest`, `timeout-minutes: 10`,
`permissions: contents: read`, no secret, no variable, then two steps: `actions/checkout` at the pinned SHA with
`persist-credentials: false` and the default depth, and one `run:` step.

| Job | Step | Command |
|---|---|---|
| `signing-proof` | *Test the proof check* | `python3 .github/workflows/signing-certificates/check-signing-proof-test.py` |
| `pinned-lists` | *Test the pinned-list scripts* | `.github/workflows/update-pinned-lists/update-pinned-lists-test.sh` |

Each job has a one-line comment above it in the style of the others, naming the test and the decision it comes from
(post-build-signing T20, pinned-list-updates T12) and `workflow-script-folders M3`. The job `changes` gets the outputs
`signing-proof` and `pinned-lists` from `steps.changes.outputs`, after the two existing ones; `tests` needs
`[changes, sign-action, sign-helper, signing-proof, pinned-lists]`. The job ids equal the output names and the test
names in `changes.sh`, as for the existing tests. The header comment of `tests.yml` also cites `workflow-script-folders M3`.
Comments cite this spec as `workflow-script-folders M3`, never as a bare `M3`, because the headers of `tests.yml` and
`changes.sh` already use bare ids for `ci-test-workflow`.

Both tests need only the runner image's `python3`, `git` and core tools, which they already used in their old jobs;
`update-pinned-lists-test.sh` prints the `gh` version when `gh` is installed and runs without it. Neither writes to
the job summary (the pinned-list test checks that itself).

### 4.2 `changes.sh`

Two blocks follow the block of `sign-helper`, in its style: a comment line with the test's name, the value starting as
`$all`, one `grep -qE` on `$paths` that sets it to `true`. The variables are `signing_proof` and `pinned_lists`. The
last line writes all four outputs in the order `sign-action`, `sign-helper`, `signing-proof`, `pinned-lists`, to
`GITHUB_OUTPUT` and to the log. The header comment names the four outputs and cites `workflow-script-folders M3` next
to ci-test-workflow M2 and M3. Nothing else in the script changes.

| Test | Expression | Matches |
|---|---|---|
| `signing-proof` | `\.github/workflows/signing-certificates/` | the three files of the folder and any later file in it; not `.github/workflows/signing-certificates.yml`, not the bundled list |
| `pinned-lists` | `\.github/workflows/update-pinned-lists/` | the three files of the folder and any later file in it; not `.github/workflows/update-pinned-lists.yml` |

The expressions follow ci-test-workflow T2: not anchored at the start, so a path that git prints quoted still
matches, and a longer path that contains one of them only adds a test run.

A change to a workflow file such as `signing-certificates.yml` runs no test, because no test reads it. On this
change's pull request every test runs anyway, because `tests.yml` and `changes.sh` change; `--no-renames` lists the
old paths as deletions, which match no expression, and the new paths as additions.

## 5. The workflows that used to run the tests (M3, M5, T3)

### 5.1 `signing-certificates.yml`

- The path filter of `pull_request` is `app/signing-certificates/**`, `.github/workflows/signing-certificates.yml` and
  `.github/workflows/signing-certificates/check-signing-proof.py` (T3).
- The job *proof of possession* has two steps: the checkout as before (`fetch-depth: 2`) and
  *Check the proof of possession*, which runs
  `python3 .github/workflows/signing-certificates/check-signing-proof.py HEAD^1 HEAD`.
- The header comment stays.

On this change's pull request the workflow runs, because the workflow file changes; no folder under
`app/signing-certificates/` changes, so the check writes "No folder under app/signing-certificates changed." and
passes.

### 5.2 `update-pinned-lists.yml`

- *Fetch the scripts* clones the repository as before and checks out, at `GITHUB_SHA`, only
  `.github/workflows/update-pinned-lists/update-pinned-lists.sh` and
  `.github/workflows/update-pinned-lists/compare-pinned-lists.py`. The update script calls `compare-pinned-lists.py`;
  it does not use the test.
- *Test the scripts* is removed.
- *Update the pinned lists* runs `"$RUNNER_TEMP/repo/.github/workflows/update-pinned-lists/update-pinned-lists.sh"`
  with `GH_TOKEN`, as before. The script's default `REPO_DIR` is then `$RUNNER_TEMP/repo` (T4).
- Triggers, permissions, concurrency, timeout and comments stay.

## 6. Documentation (T6)

### 6.1 `TECHNICAL.md`

- *Dependency verification*, bullet **The canary.**: `.github/workflows/build-apk/verification-canary.sh`.
- *Dev and release builds*, the sub-bullet of `build`, and *Developer and signed builds*, bullet **CI**:
  `.github/workflows/build-apk/check-config.sh`.
- The paragraph that starts "CI builds no release.": its sentence on the test jobs lists all four tests with their
  commands and paths: `sign-action` and `sign-helper` as now; `signing-proof` runs
  `python3 .github/workflows/signing-certificates/check-signing-proof-test.py` when
  `.github/workflows/signing-certificates/` changed, and reads its own fixed test list
  `test-public-suffix-list.dat` from that folder instead of the bundled Public Suffix List; `pinned-lists`
  runs `.github/workflows/update-pinned-lists/update-pinned-lists-test.sh` when `.github/workflows/update-pinned-lists/`
  changed. "Both run when …" becomes "Every test runs when …". The spec reference names `ci-test-workflow` and
  `workflow-script-folders`. The paragraph ends with: "A script that only one workflow uses lies in a folder named
  after that workflow, such as `.github/workflows/build-apk/`, with its test next to it; local scripts that CI also
  runs stay in `docs/scripts/`, and the scripts of `verification-metadata.yml` (`push-verification-metadata.sh`, its
  test and `report-verification-metadata.sh`) still lie directly in `.github/workflows/`."
- *Updating the privileged-browser list*, bullet **The job**: the scripts are
  `.github/workflows/update-pinned-lists/update-pinned-lists.sh` and `compare-pinned-lists.py`; their test,
  `update-pinned-lists-test.sh` in the same folder, runs in the job `pinned-lists` of `tests.yml` when a file in that
  folder changes, and by hand.
- *Updating the Public Suffix List*: the sentence "The proof of possession (see …) uses the same file, so a pull
  request that changes it also runs that check's test." becomes "The proof of possession (see [Developer and signed
  builds](#developer-and-signed-builds)) reads the same file; its test uses a fixed list of its own." The rest of the
  section stays.
- *Specs* table, after the row of `ci-test-workflow`:
  `| — | Workflow scripts in per-workflow folders | `workflow-script-folders` |`.

### 6.2 `TESTS.md`

- Check 348 (passed, spec `pinned-list-updates`) keeps its text and gets the note "*(Since #‹n›, the scripts' test
  runs in the job `pinned-lists` of the workflow `tests` when the scripts change, and update-pinned-lists has no test
  step.)*", where ‹n› is this change's pull request number. The number is known only once the pull request is open,
  so it goes into the note then (task 8).
- Checks 371–375 after 370, with ⬜ and the short forms of [device-test.md](device-test.md), until they are run.
- In the *Summary* paragraph, after the insertion for 367–370, "and 371–375 (the workflow script folders, not run
  yet; on GitHub before the merge)", updated when the checks are run.

`README.md` and `FORKING.md` name no moved script and stay unchanged.

## 7. Error handling

| Operation | Failure | Kind | Result | Logged |
|---|---|---|---|---|
| `signing-proof`, `pinned-lists` | the test fails, or `python3` is missing | fatal | the job fails, `tests` fails | the test's own output, or the shell's "command not found" |
| `signing-proof` | the test list is missing next to the test | fatal | the test fails at import, the job fails | Python's `FileNotFoundError` naming the path |
| `changes.sh` | as ci-test-workflow §5; the two new blocks add no failure, since their expressions are constants checked by §8.2 | — | — | — |
| *Fetch the scripts* of `update-pinned-lists.yml` | a listed path does not exist at `GITHUB_SHA` (`git checkout` fails) | fatal | the step fails before the update; nothing is pushed | git's "pathspec … did not match" |
| *Update the pinned lists* | as pinned-list-updates specifies; a wrong default `REPO_DIR` cannot occur once §8.1 passes | as there | as there | as there |
| *Check the proof of possession* | as post-build-signing §8 specifies | as there | as there | as there |
| a moved script run from an old path | the file does not exist | fatal | the step fails | the shell's "No such file or directory" |

The invariant "no current document names an old path" is owned by the implementation and checked by acceptance
criterion 2. The invariant "a test runs when its files change" is owned by `changes.sh`, as for the existing tests;
for `signing-proof` it holds because the test reads only files of its folder, which acceptance criterion 4 checks.

## 8. Testing

### 8.1 The moved scripts (local)

- `python3 .github/workflows/signing-certificates/check-signing-proof-test.py`,
  `.github/workflows/update-pinned-lists/update-pinned-lists-test.sh` and
  `.github/workflows/build-apk/verification-canary-test.sh` pass from the repository root and from another folder
  (for example `/tmp`, with the absolute path).
- The proof test reads nothing outside its folder: a copy of `.github/workflows/signing-certificates/` in a temporary
  folder outside the repository passes `python3 ‹copy›/check-signing-proof-test.py`, run from `/`.
- `.github/workflows/build-apk/check-config.sh` with `APPLICATION_ID`, `DEVELOPER_NAME` and `DEVELOPER_EMAIL` set
  prints "Repository configuration complete."; without them it prints
  `::error::Missing repository configuration: APPLICATION_ID, DEVELOPER_NAME, DEVELOPER_EMAIL. See FORKING.md.` and
  exits with status 1.
- Every script path that a workflow file names exists and is executable. This covers the step *Check the
  configuration* of `build-nolog`, which runs only on a push to `main` or a manual run with *LOGGING* `off`, so the
  pull request's runs never execute it; it also covers the file list of *Fetch the scripts* before check 375:

  ```bash
  grep -ohE '\.github/workflows/[A-Za-z0-9_./-]+\.(sh|py)' .github/workflows/*.yml | sort -u |
    while read -r f; do [ -x "$f" ] || echo "missing: $f"; done   # prints nothing
  ```
- The default repository of the update script: `bash -x` of `update-pinned-lists.sh` with `REPO_DIR` and
  `GITHUB_REPOSITORY` unset stops at its first input check ("GITHUB_REPOSITORY is not owner/name."), before it
  creates a folder or calls the network, and its trace shows `REPO_DIR=` with the repository root.
- `shellcheck` on the edited shell scripts and `actionlint` on the edited workflows, where available.

### 8.2 `changes.sh` (local)

Under `.agents/`, not committed: a throwaway Git repository with the branch's `changes.sh`, in which each case is one
commit and `changes.sh` runs with `GITHUB_EVENT_NAME=push`, `BEFORE` and `AFTER` around that commit and a temporary
`GITHUB_OUTPUT`. Each case compares the four output lines as a whole.

| Changed file | `sign-action` | `sign-helper` | `signing-proof` | `pinned-lists` |
|---|---|---|---|---|
| `.github/workflows/signing-certificates/check-signing-proof.py` | false | false | true | false |
| `.github/workflows/signing-certificates/check-signing-proof-test.py` | false | false | true | false |
| `.github/workflows/signing-certificates/test-public-suffix-list.dat` | false | false | true | false |
| `.github/workflows/update-pinned-lists/compare-pinned-lists.py` | false | false | false | true |
| `.github/workflows/update-pinned-lists/update-pinned-lists.sh` | false | false | false | true |
| `.github/workflows/update-pinned-lists/update-pinned-lists-test.sh` | false | false | false | true |
| `.github/workflows/signing-certificates.yml`, `.github/workflows/update-pinned-lists.yml`, `README.md` | false | false | false | false |
| `app/src/main/res/raw/public_suffix_list.dat` | false | false | false | false |
| `app/src/test/java/app/keltkey/verification/PublicSuffixListTest.kt` | false | false | false | false |
| `.github/actions/sign/sign.mjs` | true | false | false | false |
| `docs/scripts/sdk-tools.sh` | false | true | false | false |
| `.github/workflows/tests.yml` | true | true | true | true |
| `workflow_dispatch` (no commit range) | true | true | true | true |

### 8.3 On GitHub

Checks 371–375 of [device-test.md](device-test.md), on this change's pull request and its branch, read through the
API (`gh api …/actions/runs`, `gh run view --log`).
