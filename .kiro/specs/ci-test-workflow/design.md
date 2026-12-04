# KeltKey — Design: a test workflow that runs each test when its files change

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [signing action design](../sign-javascript-action/design.md) · [post-build-signing design](../post-build-signing/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M8**, its technical decisions **T1–T8**. Decisions of
earlier specs are always qualified with their spec folder name.

## 0. Decision log (authority)

### Maintainer decisions

| # | Decision | Overrules |
|---|---|---|
| M1 | **A new workflow `.github/workflows/tests.yml`** runs the repository's script and action tests. It triggers like `build-apk.yml`: pushes to `main`, `pull_request` and `workflow_dispatch`. | — |
| M2 | **The job `changes` lists the changed files** and sets one output per test: on a pull request the pull request's files from the REST API, on a push the comparison of `before` and `after`. On a manual run, on a new branch's first push and when an API limit is reached, every test runs. | — |
| M3 | **The mapping from paths to tests is one script, `.github/workflows/tests/changes.sh`,** written so that a later change can call it from `build-apk.yml` to decide whether a build is needed. No third-party path-filter action. | — |
| M4 | **One job per test, not a matrix:** `sign-action` runs `node --test .github/actions/sign/sign.test.mjs` when `.github/actions/sign/**` changed; `sign-helper` runs `docs/scripts/sign-dev-apk-test.sh` when `docs/scripts/sign-dev-apk.sh`, `docs/scripts/sign-dev-apk-test.sh` or `docs/scripts/sdk-tools.sh` changed. Both also run when `tests.yml` or `.github/workflows/tests/**` changed. Each has `needs: changes`, `if: needs.changes.outputs.‹test› == 'true'`, `permissions: contents: read` and no secret. | — |
| M5 | **A last job `tests`** with `if: always()` fails when a job it needs failed or was cancelled; a skipped job is fine. Only `tests` is to become the required check. | — |
| M6 | **`build` runs no test of a script:** the job `build` of `build-apk.yml` has no step that runs `docs/scripts/sign-dev-apk-test.sh` or `.github/actions/sign/sign.test.mjs`; the step *Test the signing helper* goes. | **post-build-signing T10**, as far as the job `build` runs the helper's test before Gradle (its §7.1 step list) |
| M7 | **`changes.sh` has a test**, with lists of changed files in and outputs out. | — |
| M8 | **This spec folder** with its four files. No earlier spec changes. | — |

### Technical decisions

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **`changes.sh` is a Bash script with two modes:** `--files` maps paths from standard input to output lines on standard output, without any API call; without an argument it lists the event's changed files with `gh api` and appends the output lines to `GITHUB_OUTPUT`. | — | §4 |
| T2 | **The table** is one literal in `changes.sh`, one row per pattern, `‹test› ‹pattern›`, a Bash `case` pattern matched against the whole path; the test name `*` means every test. The outputs are the test names of the table in the order of their first row. | — | §4.2 |
| T3 | **Every doubt runs every test:** a manual run, a zero `before` or `after`, an API limit, a failed `gh api` call and an unknown event all give `true` for every test; only a failed call is a warning. | — | §4.3, §5 |
| T4 | **Event values come from the event file** `GITHUB_EVENT_PATH`, read with `jq`, not from `${{ }}` expressions; the only `env` of the step is `GH_TOKEN`. | — | §3, §4.3 |
| T5 | **`changes` runs `changes-test.sh` before `changes.sh`**, so the mapping that decides is always the tested one. | — | §3 |
| T6 | **`tests` reads `toJSON(needs)` from `env`** and decides with `jq`; it checks out nothing. | — | §3 |
| T7 | **Documentation** as §7. | — | §7 |
| T8 | **Facts to verify** (task 1): §8. | — | §8 |

## 1. Overview

```
tests.yml (push to main, pull_request, workflow_dispatch; no secret, no variable)
  changes      checkout ─► changes-test.sh ─► changes.sh ─► outputs sign-action, sign-helper (true|false)
  sign-action  needs changes, if sign-action == 'true':  node --test .github/actions/sign/sign.test.mjs
  sign-helper  needs changes, if sign-helper == 'true':  docs/scripts/sign-dev-apk-test.sh
  tests        needs all, if always(): fails on a failed or cancelled job        ◄── the required check
```

The test jobs run on the runner image's tools only: `node` for the action's tests and `sh` with core utilities for
the helper's test, which uses stub SDK tools. `changes` and its test use `bash`, `jq` and `gh`, which the image also
has. `build` of `build-apk.yml` runs no test of a script or an action (M6); the rest of `build-apk.yml` stays as
this spec finds it.

**Technology:** GitHub Actions YAML; Bash for `changes.sh` and `changes-test.sh`; `jq` and the GitHub CLI `gh` as
preinstalled on `ubuntu-latest`; the REST API endpoints *List pull request files* and *Compare two commits*;
`actions/checkout` pinned to the SHA that `build-apk.yml` uses. No new dependency.

## 2. Files

| File | Change |
|---|---|
| `.github/workflows/tests.yml` | new (§3) |
| `.github/workflows/tests/changes.sh` | new, mode `755` (§4) |
| `.github/workflows/tests/changes-test.sh` | new, mode `755` (§6.1) |
| `.github/workflows/build-apk.yml` | `build` without a step that runs a test of a script (§3) |
| `TECHNICAL.md` | §7.1 |
| `TESTS.md` | check 353's note, checks 367–370 (§7.2) |

GitHub reads workflows only from the files directly in `.github/workflows/`, so the folder
`.github/workflows/tests/` holds scripts and never starts a workflow.

## 3. The workflow

```yaml
name: tests

# The tests of the repository's scripts and actions, each in its own job and only when its files changed
# (ci-test-workflow M1, M4). Which tests run is decided by .github/workflows/tests/changes.sh (M2, M3); the job tests
# is the one required check (M5). No secret, no variable.
on:
  push:
    branches: [main]
  # Never pull_request_target (signed-build-policy M12).
  pull_request:
  workflow_dispatch:

permissions: {}

jobs:
  # One output per test, true or false; every test runs when the changed files cannot be listed (ci-test-workflow
  # T3). The mapping is tested before it decides (T5).
  changes:
    runs-on: ubuntu-latest
    timeout-minutes: 5
    permissions:
      contents: read
      pull-requests: read
    outputs:
      sign-action: ${{ steps.changes.outputs.sign-action }}
      sign-helper: ${{ steps.changes.outputs.sign-helper }}
    steps:
      - uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7
        with:
          persist-credentials: false

      - name: Test the change detection
        run: .github/workflows/tests/changes-test.sh

      - name: List the changed files
        id: changes
        env:
          GH_TOKEN: ${{ github.token }}
        run: .github/workflows/tests/changes.sh

  # The signing action's tests (sign-javascript-action T10), on the runner image's Node.js; the action itself runs on
  # the runner's node24.
  sign-action:
    needs: changes
    if: needs.changes.outputs.sign-action == 'true'
    runs-on: ubuntu-latest
    timeout-minutes: 10
    permissions:
      contents: read
    steps:
      - uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7
        with:
          persist-credentials: false

      - name: Test the signing action
        run: node --version && node --test .github/actions/sign/sign.test.mjs

  # The local signing helper with stub tools (post-build-signing T10).
  sign-helper:
    needs: changes
    if: needs.changes.outputs.sign-helper == 'true'
    runs-on: ubuntu-latest
    timeout-minutes: 10
    permissions:
      contents: read
    steps:
      - uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7
        with:
          persist-credentials: false

      - name: Test the signing helper
        run: docs/scripts/sign-dev-apk-test.sh

  # The one required check (ci-test-workflow M5): fails when a job it needs failed or was cancelled; a test job that
  # was skipped because its files did not change is fine.
  tests:
    needs: [changes, sign-action, sign-helper]
    if: always()
    runs-on: ubuntu-latest
    timeout-minutes: 5
    permissions: {}
    steps:
      - name: Check the results
        env:
          NEEDS: ${{ toJSON(needs) }}
        run: |
          jq -r 'to_entries[] | "\(.key): \(.value.result)"' <<< "$NEEDS"
          if jq -e 'any(.[]; .result == "failure" or .result == "cancelled")' <<< "$NEEDS" > /dev/null; then
            echo "::error::A test job failed or was cancelled."
            exit 1
          fi
```

**Why each part is so.** The tests are separate jobs, not a matrix (M4): the `matrix` context is not available in
`jobs.‹id›.if`, so every entry of a matrix would start a runner, and a dynamic matrix would force one job shape on all
tests and need a guard for an empty matrix. A test job's `if` has no status function, so GitHub adds `success()`:
when `changes` fails, the test jobs are skipped, and `tests` fails because `changes` did. `if: always()` makes `tests` run also after a
failure or a cancellation, so the required check always reports. A job skipped by its `if` has the result `skipped`
in `needs`, which `tests` accepts. The output names contain `-`, which GitHub's expression syntax
allows in property names (§8 F3). The job ids equal the test names of `changes.sh`, so a reader finds a test's job,
output and table rows by one name.

**Adding a test** (R2.5): one row (or several, one per pattern) in the table of `changes.sh`, one line in `outputs` of
`changes`, one job with `needs: changes` and its `if`, and its id in the `needs` of `tests`; plus one case in
`changes-test.sh`.

**`build-apk.yml`.** `build` has no step that runs `docs/scripts/sign-dev-apk-test.sh` or
`.github/actions/sign/sign.test.mjs`, and no comment about one; the canary step and everything else stay. The header
comment of `build` does not mention the tests and stays.

## 4. `changes.sh`

### 4.1 Interface (T1)

```
.github/workflows/tests/changes.sh --files
.github/workflows/tests/changes.sh
```

- `--files`: reads changed paths from standard input, one per line (empty lines ignored), and prints one line
  `‹test›=true` or `‹test›=false` per test, in table order, to standard output. Exit status 0. No network, no
  environment variable needed.
- No argument (CI): needs `GITHUB_EVENT_NAME`, `GITHUB_EVENT_PATH`, `GITHUB_REPOSITORY` and `GITHUB_OUTPUT`, and `gh`
  with `GH_TOKEN` for `push` and `pull_request`. It lists the changed files (§4.3) or decides to run every test,
  prints to the log why and which, and appends the same `‹test›=…` lines to `GITHUB_OUTPUT`. Exit status 0, also when
  the files could not be listed.
- Any other argument: "Usage: changes.sh [--files]" on stderr, exit status 2.

The script starts with `set -euo pipefail` and a header comment that names this spec, M2, M3 and T1–T4, and says
that `tests.yml` calls it and that a later caller uses `--files` or the CI mode in the same way.

### 4.2 The table (T2)

```bash
# ‹test› ‹pattern›: a test runs when a changed path matches one of its patterns. A pattern is a Bash case pattern
# matched against the whole path; * also matches /. The test * means every test.
readonly TABLE='
sign-action .github/actions/sign/*
sign-helper docs/scripts/sign-dev-apk.sh
sign-helper docs/scripts/sign-dev-apk-test.sh
sign-helper docs/scripts/sdk-tools.sh
* .github/workflows/tests.yml
* .github/workflows/tests/*
'
```

- **Tests:** the distinct first words other than `*`, in the order of their first row: `sign-action`, `sign-helper`.
- **Reading the table:** `while read -r test pattern; do … done <<< "$TABLE"`, skipping empty lines, so neither field
  is split further or expanded as a file name glob (the test name `*` stays `*`).
- **Matching:** for each path (read with `IFS= read -r`) and each row, `case "$path" in $pattern) …;; esac`, with
  `$pattern` unquoted so Bash treats it as a pattern. A row of `*` marks every test. A path that matches no row marks
  nothing.
- `.github/actions/sign/*` matches every path under that folder, at any depth, and nothing next to it such as
  `.github/actions/signer/x`; `docs/scripts/sign-dev-apk.sh` matches only that path.
- A path that contains a newline arrives as two lines. Its first line still starts with the real path's folder, so
  such a path can make more tests run, never fewer.

### 4.3 Listing the changed files (T3, T4)

The event values come from `jq -r … "$GITHUB_EVENT_PATH"`. "Every test" means the output line `‹test›=true` for each
test, with the log line "Every test runs: ‹reason›."

| `GITHUB_EVENT_NAME` | Changed files | Every test runs when |
|---|---|---|
| `workflow_dispatch` | — | always: "a manual run" |
| `push` | `gh api "repos/$GITHUB_REPOSITORY/compare/$before...$after"`, then `jq -r '.files[]? \| .filename, (.previous_filename // empty)'` | `before` or `after` (`.before`, `.after`) is `0000000000000000000000000000000000000000`: "the first push of a branch"; `(.files // []) \| length` is 300 or more: "the comparison lists 300 files or more, the API's limit" |
| `pull_request` | `gh api --paginate "repos/$GITHUB_REPOSITORY/pulls/$number/files?per_page=100"`, then `jq -r '.[] \| .filename, (.previous_filename // empty)'` over the concatenated pages | `.pull_request.changed_files` is 3000 or more: "the pull request changes 3000 files or more, the API's limit" (checked before the call) |
| any other | — | always: "the event ‹name›" |

In this table `\|` stands for `|`. `number` is `.pull_request.number`. `gh api` writes the response to a temporary
file (`mktemp`, removed by a `trap`), so a failure of `gh` is seen by its exit status and not hidden by the pipe.
`--paginate` follows the `Link` headers and prints the pages one after the other, which `jq` reads as a stream of
arrays. A renamed file contributes its new and its old path (`previous_filename`), so moving a file out of a test's
folder runs that test.

The log shows "Changed files: ‹n›" and then the paths inside `::group::Changed files` / `::endgroup::`, then one line
per test, "‹test›: runs" or "‹test›: skipped".

The pull request's files are those of the whole pull request against its base, not only of the last push, so every
run of a pull request decides from all its changes. The comparison of a push uses the three-dot form, the changes of
`after` since the merge base with `before`.

## 5. Error handling

| Operation | Failure | Kind | Result | Logged |
|---|---|---|---|---|
| `changes.sh` CI mode | `gh api` exits non-zero (network, permission, a `before` that no longer exists after a force push) | recoverable: every test runs | exit 0, every output `true` | `gh`'s stderr in the log, then the warning "Could not list the changed files: gh api exited with status ‹n›; every test runs." |
| `changes.sh` CI mode | the response is not JSON (`jq` fails) | recoverable: every test runs | exit 0, every output `true` | the warning "Could not read the list of changed files; every test runs." |
| `changes.sh` CI mode | `GITHUB_EVENT_PATH`, `GITHUB_OUTPUT` or `GITHUB_REPOSITORY` not set (`set -u`), or `GITHUB_OUTPUT` not writable | fatal; only a broken runner | exit 1; `changes` fails, the test jobs are skipped, `tests` fails | Bash's error message |
| `changes.sh` | an unknown argument | fatal, a caller's error | exit 2 | the usage line |
| `changes-test.sh` | a case fails | fatal | exit 1; `changes` fails, so `tests` fails | the case's name, the expected and the actual output |
| a test job | its test fails | fatal | the job fails, `tests` fails | the test's own output |
| `tests` | a needed job failed or was cancelled | fatal | exit 1, the required check fails | each job's result, then the error "A test job failed or was cancelled." |

The warnings are written as `::warning::` with a fixed message, so no API text reaches a workflow command. `gh`
prints no token. A failure to list the files can only add test jobs (NFR 4); that is why it is not fatal.

## 6. Testing

### 6.1 `changes-test.sh` (M7)

`.github/workflows/tests/changes-test.sh`, Bash, `set -euo pipefail`, runs `changes.sh` from its own folder, with a
temporary folder removed by a `trap`. Exit status 0 when every case passes, 1 otherwise; each failing case prints its
name, the expected and the actual output.

- **`--files`:** each pattern of the table with a matching path (`.github/actions/sign/sign.mjs`,
  `.github/actions/sign/a/b.txt`, each of the three helper files) → only its test `true`; `.github/workflows/tests.yml`
  and `.github/workflows/tests/changes.sh` → both `true`; paths next to the patterns (`.github/actions/signer/x`,
  `.github/actions/sign`, `docs/scripts/sign-dev-apk.sh.orig`, `docs/scripts/sdk-tools.sh/x`, `README.md`) → both
  `false`; no input and only empty lines → both `false`; several paths of different tests → both `true`. The output
  is compared as a whole: exactly `sign-action=…` and `sign-helper=…`, in that order.
- **CI mode**, with a stub `gh` first on `PATH` that logs its arguments and prints a JSON file of the case (or exits
  1), an event file of the case as `GITHUB_EVENT_PATH`, and a temporary `GITHUB_OUTPUT`:
  - `workflow_dispatch` → both `true`, `gh` not called, "Every test runs: a manual run.";
  - `push` with a zero `before` → both `true`, `gh` not called;
  - `push` → `gh` called with `api repos/o/r/compare/‹before›...‹after›`, a comparison with one helper file → only
    `sign-helper=true`; a comparison with 300 files → both `true`;
  - `pull_request` → `gh` called with `api --paginate repos/o/r/pulls/7/files?per_page=100`, two pages of which the
    second holds `.github/actions/sign/action.yml` → `sign-action=true`; a pull request whose only file is
    `README.md` → both `false`, "sign-action: skipped" and "sign-helper: skipped", exit status 0; a renamed file
    whose old path is under `.github/actions/sign/` → `sign-action=true`; `changed_files` 3000 → both `true`, `gh` not called;
  - `gh` exiting 1 → both `true`, the warning on stdout, exit status 0; `gh` printing something other than JSON →
    both `true`, the other warning;
  - an unknown event (`schedule`) → both `true`.
- **Usage:** an unknown argument → exit status 2 and the usage line.

It needs `bash` and `jq`, no network and no token; it never calls the real `gh`, because the stub is first on `PATH`.

### 6.2 The test jobs

This spec does not change `sign.test.mjs` (spec `sign-javascript-action` §7) or `sign-dev-apk-test.sh` (spec
`post-build-signing` §10.3); they run in `sign-action` and `sign-helper`. Both also pass locally, so a failure in CI points at the
runner image.

### 6.3 The result logic of `tests` (local, once)

Under `.agents/`, not committed: the `run:` script of the job `tests`, with `NEEDS` set to JSON samples in the shape of
the `needs` context, gives exit status 0 for all `success`, for `success` with skipped test jobs, and 1 for a test job
`failure`, a test job `cancelled`, and `changes` `failure` with both test jobs `skipped`; each prints one line per job.
`actionlint` checks `tests.yml` where it is available.

## 7. Documentation (T7)

### 7.1 `TECHNICAL.md`

- In *Dev and release builds*, bullet **CI:**, the sub-bullet of `build` names no test of a script; the tests are
  described in the paragraph below.
- In the paragraph that starts "CI builds no release.", after the sentence on `signing-certificates.yml`, add:

  > The workflow `tests.yml` runs the tests of the repository's scripts and actions, each in its own job and only when
  > its files changed (spec `ci-test-workflow`). Its job `changes` lists the changed files of the pull request or the
  > push with the GitHub API and decides with `.github/workflows/tests/changes.sh` which test jobs run: `sign-action`
  > runs `node --test .github/actions/sign/sign.test.mjs` when `.github/actions/sign/` changed, and `sign-helper`
  > runs `docs/scripts/sign-dev-apk-test.sh` when `docs/scripts/sign-dev-apk.sh`, its test or
  > `docs/scripts/sdk-tools.sh` changed. Both run when `tests.yml` or `.github/workflows/tests/` changed, on a manual
  > run, and whenever the changed files cannot be listed. The job `tests` fails when a test job failed or was
  > cancelled; it is the one check to require. Locally the same commands run the tests (`node --test` with Node.js 22
  > or later).

- In *Rules on the GitHub side*, after the bullet **After the repository is public:**, add:

  > - When `main` gets required status checks, require only the job `tests` of `tests.yml`: it reports on every push
  >   and pull request, also when its test jobs are skipped, and adding a test does not change the rule.

- *Specs* table, after the row of `sign-javascript-action`:

  ```
  | — | A test workflow that runs each test when its files change | `ci-test-workflow` |
  ```

### 7.2 `TESTS.md`

Check 353 (spec `post-build-signing`, not run yet) in its current wording, with a note on the change:

```
353. ⬜ **The build job has no secret** — `build` references no secret and uploads `keltkey-dev-logging-unsigned` (1 day), which `apksigner verify` rejects. *(The helper's test, which `build` also ran, moved to the workflow `tests` in #25.)* *Not run yet.*
```

Checks 367–370 after 366, with ⬜ and the short forms of [device-test.md](device-test.md):

```
367. ⬜ **The test workflow on its pull request** — the run of `tests` on #25 runs `changes`, `sign-action`, `sign-helper` and `tests`, all pass; `changes` lists the pull request's files; `build` of `build-apk` runs no test step. *Not run yet.*
368. ⬜ **A manual run of the test workflow** — a `workflow_dispatch` of `tests` runs every test, and `changes` logs "Every test runs: a manual run.". *Not run yet (after the merge).*
369. ⬜ **A pull request without test files** — on the first pull request after the merge that changes no test path, `sign-action` and `sign-helper` are skipped and `tests` passes. *Not run yet (after the merge).*
370. ⬜ **A push to main** — the merge's push to `main` lists its files with the comparison API and runs the tests whose paths changed; `tests` passes. *Not run yet (after the merge).*
```

In the *Summary* paragraph, after the insertion for 363–366, insert "and 367–370 (the test workflow, not run yet; 367
on GitHub before the merge, 368–370 after the merge)".

## 8. Facts to verify (T8)

| # | Fact | How | If it does not hold |
|---|---|---|---|
| F1 | *List pull request files* works with a job token of `contents: read` and `pull-requests: read` in this private repository, also on a Dependabot pull request, returns at most 3000 files, and `gh api --paginate` follows its pages. | check 367 (the file list in the log); the limit from the REST API documentation | without the permission: stop and ask the maintainer; another limit: change the constant and the test |
| F2 | *Compare two commits* returns at most 300 entries in `files`, with `previous_filename` for a rename. | the REST API documentation; check 370 | change the constant and the test |
| F3 | Output and job names with `-` work in `needs.changes.outputs.sign-action` and `steps.changes.outputs.sign-action`. | check 367: the test jobs run | rename the tests with `_` everywhere |
| F4 | A job skipped by its `if` has the result `skipped` in `needs`, and a job with `if: always()` runs after a failed or cancelled job it needs. | check 367 and 369; §6.3 for the logic | stop and ask the maintainer |
| F5 | `docs/scripts/sign-dev-apk-test.sh` passes on `ubuntu-latest` without `setup-java` and `setup-android`, and `node`, `jq` and `gh` are on `PATH`. | check 367 | stop and ask the maintainer |

## 9. Manual checks

Checks 367–370 of [device-test.md](device-test.md). The implementer runs 367 on this change's pull request, reading the job
logs through the API (`gh run view`, `gh api …/jobs/‹id›/logs`). 368–370 wait for the merge: 368 as one manual run of
`tests` on `main`, because GitHub starts a manual run only for a workflow on the default branch, then the first pull
request and the first push to `main` after the merge.
