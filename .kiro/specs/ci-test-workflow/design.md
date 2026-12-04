# KeltKey — Design: a test workflow that runs each test when its files change

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [signing action design](../sign-javascript-action/design.md) · [post-build-signing design](../post-build-signing/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M8**, its technical decisions **T1–T8**. Decisions of
earlier specs are always qualified with their spec folder name.

## 0. Decision log (authority)

### Maintainer decisions

| # | Decision | Overrules |
|---|---|---|
| M1 | **A new workflow `.github/workflows/tests.yml`** runs the repository's script and action tests. It triggers like `build-apk.yml`: pushes to `main`, `pull_request` and `workflow_dispatch`. | — |
| M2 | **The job `changes` lists the changed files with `git diff` on a full clone** (`fetch-depth: 0`) and sets one output per test: on a pull request the pull request's changes against its base (the checkout's merge commit against its first parent), on a push `github.event.before` against `github.event.after`, with `--no-renames` so that the old and the new path of a rename both count. Every test runs on a manual run, when `before` is missing or all zeros, and when `git diff` fails. | — |
| M3 | **The mapping from paths to tests is one `grep -E` regular expression per test** in a short Bash script, `.github/workflows/tests/changes.sh` (roughly 10–20 lines with comments), which writes `sign-action=true\|false` and `sign-helper=true\|false` to `GITHUB_OUTPUT`. The script calls no API and uses no `jq`; no third-party path-filter action. | — |
| M4 | **One job per test, not a matrix:** `sign-action` runs `node --test .github/actions/sign/sign.test.mjs` when something under `.github/actions/sign/` changed; `sign-helper` runs `docs/scripts/sign-dev-apk-test.sh` when `docs/scripts/sign-dev-apk.sh`, `docs/scripts/sign-dev-apk-test.sh` or `docs/scripts/sdk-tools.sh` changed. Both also run when `tests.yml` or something under `.github/workflows/tests/` changed. Each has `needs: changes`, `if: needs.changes.outputs.‹test› == 'true'`, `permissions: contents: read` and no secret. | — |
| M5 | **A last job `tests`** with `if: always()` fails when a job it needs failed or was cancelled; a skipped job is fine. Only `tests` is to become the required check. | — |
| M6 | **`build` runs no test of a script:** the job `build` of `build-apk.yml` has no step that runs `docs/scripts/sign-dev-apk-test.sh` or `.github/actions/sign/sign.test.mjs`; the step *Test the signing helper* goes. | **post-build-signing T10**, as far as the job `build` runs the helper's test before Gradle (its §7.1 step list) |
| M7 | **`changes.sh` has no test script of its own:** its few regular expressions are checked by reading them. The job `changes` has `contents: read` only. | — |
| M8 | **This spec folder** with its four files. No earlier spec changes. | — |

### Technical decisions

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **`changes.sh` takes no argument:** it reads `GITHUB_EVENT_NAME`, `BEFORE`, `AFTER` and `GITHUB_OUTPUT` from the environment, runs `git diff` in the checkout, logs the changed paths and the outputs, and appends the outputs to `GITHUB_OUTPUT`. | — | §4.1 |
| T2 | **The regular expressions** are not anchored at the start, so a path that `git` prints quoted still matches; a path that merely contains a test's path somewhere runs that test too, which can only add a test run. The workflow's own files (`tests.yml`, `.github/workflows/tests/`) are one workflow expression that both tests add to the test's expression. | — | §4.2 |
| T3 | **Every doubt runs every test:** every output starts as `true` and becomes `false` only after `git diff` succeeded and no changed path matches; a failed `git diff` is a warning. | — | §4.3, §5 |
| T4 | **The event's values reach the script through `env:`**, never through `${{ }}` inside `run:`: `BEFORE` and `AFTER` from `github.event`, the event name from the runner's own `GITHUB_EVENT_NAME`. The pull request's range is `HEAD^1 HEAD` in the checkout and needs no event value. | — | §3, §4.3 |
| T5 | **`changes` checks out the full history without credentials** (`fetch-depth: 0`, `persist-credentials: false`); its only other step runs `changes.sh`, with no token. | — | §3 |
| T6 | **`tests` reads `toJSON(needs)` from `env`** and decides with `jq`; it checks out nothing. | — | §3 |
| T7 | **Documentation** as §7. | — | §7 |
| T8 | **Facts to verify** (task 1): §8. | — | §8 |

## 1. Overview

```
tests.yml (push to main, pull_request, workflow_dispatch; no secret, no variable)
  changes      checkout, full history ─► changes.sh: git diff, grep -E ─► outputs sign-action, sign-helper
  sign-action  needs changes, if sign-action == 'true':  node --test .github/actions/sign/sign.test.mjs
  sign-helper  needs changes, if sign-helper == 'true':  docs/scripts/sign-dev-apk-test.sh
  tests        needs all, if always(): fails on a failed or cancelled job        ◄── the required check
```

The test jobs run on the runner image's tools only: `node` for the action's tests and `sh` with core utilities for
the helper's test, which uses stub SDK tools. `changes` uses `bash`, `git`, `grep`, `sed` and `tee`, and `tests` uses `jq`,
which the image also has. `build` of `build-apk.yml` runs no test of a script or an action (M6); the rest of
`build-apk.yml` stays as this spec finds it.

**Technology:** GitHub Actions YAML; Bash with `git`, GNU `grep -E`, `sed` and `tee` for `changes.sh`, and `jq` in `tests`,
as preinstalled on `ubuntu-latest`; `actions/checkout` pinned to the SHA that `build-apk.yml` uses. No new
dependency, no API call.

## 2. Files

| File | Change |
|---|---|
| `.github/workflows/tests.yml` | new (§3) |
| `.github/workflows/tests/changes.sh` | new, mode `755` (§4); the only file in `.github/workflows/tests/` |
| `.github/workflows/build-apk.yml` | `build` without a step that runs a test of a script (§3) |
| `TECHNICAL.md` | §7.1 |
| `TESTS.md` | check 353's note, checks 367–370 (§7.2) |

GitHub reads workflows only from the files directly in `.github/workflows/`, so the folder
`.github/workflows/tests/` holds the script and never starts a workflow.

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
  # One output per test, true or false, from git diff on the full history (ci-test-workflow T5); every test runs
  # when the changed files cannot be listed (T3).
  changes:
    runs-on: ubuntu-latest
    timeout-minutes: 5
    permissions:
      contents: read
    outputs:
      sign-action: ${{ steps.changes.outputs.sign-action }}
      sign-helper: ${{ steps.changes.outputs.sign-helper }}
    steps:
      - uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7
        with:
          fetch-depth: 0
          persist-credentials: false

      - name: List the changed files
        id: changes
        env:
          BEFORE: ${{ github.event.before }}
          AFTER: ${{ github.event.after }}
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
when `changes` fails, the test jobs are skipped, and `tests` fails because `changes` did. `if: always()` makes `tests`
run also after a failure or a cancellation, so the required check always reports. A job skipped by its `if` has the
result `skipped` in `needs`, which `tests` accepts. The output names contain `-`, which GitHub's expression syntax
allows in property names (§8 F3). The job ids equal the test names of `changes.sh`, so a reader finds a test's job,
output and regular expression by one name.

**The checkout of `changes`** (T5). `fetch-depth: 0` fetches every branch, every tag and the pull request's merge
ref with their whole history, so both `HEAD^1` of a merge commit and the `before` of a push to `main` are in the
clone. The test jobs keep the default depth of 1: they only run their test on the checked-out tree.
`persist-credentials: false` leaves no token in `.git/config`, and the step gets no token: `git diff` works on the
local clone.

**Adding a test** (R2.5): one `echo "‹test›=$(run '‹regex›')"` line in `changes.sh`, one line in `outputs` of
`changes`, one job with `needs: changes` and its `if`, and its id in the `needs` of `tests`.

**`build-apk.yml`.** `build` has no step that runs `docs/scripts/sign-dev-apk-test.sh` or
`.github/actions/sign/sign.test.mjs`, and no comment about one; the canary step and everything else stay. The header
comment of `build` does not mention the tests and stays.

## 4. `changes.sh`

### 4.1 Interface (T1)

```
.github/workflows/tests/changes.sh
```

- **Environment:** `GITHUB_EVENT_NAME` and `GITHUB_OUTPUT` (set by the runner), `BEFORE` and `AFTER` (set by the
  step, §3, and possibly empty, for example on a manual run). The script reads `BEFORE` and `AFTER` only on `push`.
  `set -u` stops it with exit status 1 when a variable it reads is unset.
- **Working directory:** the root of the checkout of §3.
- **Output:** one line `‹test›=true` or `‹test›=false` per test, `sign-action` first, appended to `GITHUB_OUTPUT` and
  printed to the log. Before them the log shows either "Every test runs.", or the warning of §5, or one line
  `changed: ‹path›` per changed path.
- **Exit status:** 0, also when `git diff` failed; 1 only when the environment is incomplete or `GITHUB_OUTPUT`
  cannot be written (§5).

The script is the listing below. It starts with `set -euo pipefail` and a header comment that names this spec, M2,
M3 and T1–T4.

```bash
#!/usr/bin/env bash
# Decides which test jobs of tests.yml run (ci-test-workflow M2, M3, T1-T4) and writes sign-action=true|false and
# sign-helper=true|false to GITHUB_OUTPUT. The changed paths come from git diff on the job's full clone; every test
# runs on a manual run, on a push without a before commit and when git diff fails.
set -euo pipefail
case "$GITHUB_EVENT_NAME" in
  pull_request) range=(HEAD^1 HEAD --) ;; # the checked-out merge commit against the base it merges into
  push) [[ "$BEFORE" =~ ^0*$ ]] || range=("$BEFORE" "$AFTER" --) ;;
esac
all=true paths=''
if [ -z "${range+set}" ]; then echo "Every test runs."
elif paths="$(git diff --name-only --no-renames "${range[@]}")"; then all=false; sed -n 's/^./changed: &/p' <<< "$paths"
else echo "::warning::git diff failed; every test runs."; fi
# One regex per test, not anchored at the start, so that a path git quotes matches too; the workflow's files run both.
workflow='\.github/workflows/tests(\.yml$|/)'
run() { if [ "$all" = true ] || grep -qE "$1|$workflow" <<< "$paths"; then echo true; else echo false; fi; }
{ echo "sign-action=$(run '\.github/actions/sign/')"
  echo "sign-helper=$(run 'docs/scripts/(sign-dev-apk|sign-dev-apk-test|sdk-tools)\.sh$')"; } | tee -a "$GITHUB_OUTPUT"
```

### 4.2 The regular expressions (T2)

| Test | Expression | Matches |
|---|---|---|
| `sign-action` | `\.github/actions/sign/` | every path under `.github/actions/sign/`, at any depth; not `.github/actions/signer/x` and not a file `.github/actions/sign` |
| `sign-helper` | `docs/scripts/(sign-dev-apk\|sign-dev-apk-test\|sdk-tools)\.sh$` | exactly the three files; not `docs/scripts/sign-dev-apk.sh.orig` and not `docs/scripts/sdk-tools.sh/x` |
| both (`workflow`) | `\.github/workflows/tests(\.yml$\|/)` | `.github/workflows/tests.yml` and every path under `.github/workflows/tests/` |

In this table `\|` stands for `|`. `run` matches `‹test's expression›|‹workflow expression›` with `grep -qE` against the
list of changed paths, one per line; one matching line is enough.

- **Quoted paths.** `git diff --name-only` prints a path with a byte outside printable ASCII, a `"`, a `\` or a
  control character in double quotes with escapes, for example `".github/actions/sign/\303\244.mjs"`. Such a path
  starts with `"`, so the expressions are not anchored with `^`; the folder or file name inside the quotes still
  matches. A file name in the `sign-helper` list or `tests.yml` has no such character, so the quoted form of one of
  them cannot occur, and `$` stays exact for them.
- **Over-matching.** Without `^`, a path such as `x/docs/scripts/sdk-tools.sh` or `y.github/actions/sign/z` also
  runs the test. That only adds a test run and never skips one (NFR 4), so it is accepted for the shorter expression.
- **One line per path.** Because `git` quotes a path with a newline, every path is exactly one line, and no part of a
  path is read as a second path.

### 4.3 Which paths changed (T3, T4)

| `GITHUB_EVENT_NAME` | Range of `git diff --name-only --no-renames` | Every test runs when |
|---|---|---|
| `pull_request` | `HEAD^1 HEAD --` | `git diff` fails |
| `push` | `"$BEFORE" "$AFTER" --` | `BEFORE` is empty or only zeros (`[[ "$BEFORE" =~ ^0*$ ]]`, the first push of a branch); `git diff` fails |
| `workflow_dispatch`, any other | — | always |

- **Pull request.** For `pull_request`, `actions/checkout` checks out the merge commit of `refs/pull/‹n›/merge`
  (`GITHUB_SHA`). Its first parent `HEAD^1` is the commit of the base branch that GitHub merged the pull request into,
  so `HEAD^1 HEAD` is exactly what the pull request changes in the tree that the test jobs check out, for all its
  commits and not only the last push. A change that the base branch made after the pull request branched off is not
  in this diff, because the base side of the merge already has it. This range is chosen over
  `github.event.pull_request.base.sha` because it needs no event value and always belongs to the checked-out commit.
- **Push.** `BEFORE..AFTER` are the push's old and new tip of `main`. `AFTER` is `GITHUB_SHA`, the checked-out
  commit. After a force push, `BEFORE` may be a commit that no branch holds any more, so it is not in the clone and
  `git diff` fails: every test runs, with the warning.
- **Renames.** `--no-renames` reports a rename as a deletion of the old path and an addition of the new one, so
  moving a file out of a test's folder runs that test.
- **`--` after the range.** It ends the revisions, so a tracked file named like a revision (for example `HEAD^1`)
  never makes the range ambiguous.
- **No changed path.** A pull request or push that changes nothing (for example a pull request whose changes the base
  already has) gives an empty list: both outputs `false`, no `changed:` line, and `tests` passes.

**Validation of the inputs.** `GITHUB_EVENT_NAME` is set by the runner; an unexpected value runs every test.
`BEFORE` and `AFTER` are commit SHAs that GitHub writes into the push event, and a pull request author cannot set
them, so the script does not check their form. A SHA that is not in the clone makes `git diff` fail, which runs every
test. The changed paths can be chosen by a pull request author: they are only matched with `grep` and printed with
the prefix `changed: `, so no path line starts with `::` and none can be read as a workflow command.

## 5. Error handling

| Operation | Failure | Kind | Result | Logged |
|---|---|---|---|---|
| checkout of `changes` | the clone fails | fatal | `changes` fails, the test jobs are skipped, `tests` fails | the action's error |
| `git diff` | non-zero exit: a `BEFORE` or `AFTER` not in the clone (force push), an unexpected `HEAD` without a parent | recoverable: every test runs | exit 0, every output `true` | `git`'s stderr, then the warning "git diff failed; every test runs." |
| `changes.sh` | a variable that the script reads is unset (`set -u`): `GITHUB_EVENT_NAME`, `GITHUB_OUTPUT`, or `BEFORE`/`AFTER` on a `push` | fatal; only a broken workflow or runner | exit 1; `changes` fails, the test jobs are skipped, `tests` fails | Bash's "unbound variable" message |
| `changes.sh` | `GITHUB_OUTPUT` cannot be written (`tee` fails, `pipefail`) | fatal; only a broken runner | exit 1, as above | `tee`'s error |
| `grep` | exit status 2 (an invalid expression) | cannot occur: the expressions are constants, checked by §6.1 | — | — |
| a test job | its test fails | fatal | the job fails, `tests` fails | the test's own output |
| `tests` | a needed job failed or was cancelled | fatal | exit 1, the required check fails | each job's result, then the error "A test job failed or was cancelled." |

The warning is written as `::warning::` with a fixed message. A failure to list the files can only add test jobs
(NFR 4), which is why it is not fatal. The invariant "a failure never skips a test" is owned by `changes.sh` (T3):
`all` starts as `true` and only a successful `git diff` sets it to `false`. The invariant "the required check always
reports" is owned by the `if: always()` of `tests` in `tests.yml`.

## 6. Testing

### 6.1 `changes.sh` (local, once)

Under `.agents/`, not committed: a throwaway Git repository with a few commits, in which `changes.sh` runs with
`GITHUB_EVENT_NAME`, `BEFORE`, `AFTER` and a temporary `GITHUB_OUTPUT` set per case. Each case compares the two
output lines as a whole.

- `push` of `README.md` only → both `false`; of `.github/actions/sign/sign.mjs` → only `sign-action=true`; of each of
  the three helper files → only `sign-helper=true`; of `.github/workflows/tests.yml` or
  `.github/workflows/tests/changes.sh` → both `true`.
- paths next to the expressions (`.github/actions/signer/x`, a file `.github/actions/sign`,
  `docs/scripts/sign-dev-apk.sh.orig`, `docs/scripts/sdk-tools.sh/x`) → both `false`.
- a rename of `.github/actions/sign/x.mjs` to `docs/x.mjs` → only `sign-action=true`.
- a new file with a non-ASCII name under `.github/actions/sign/` (printed quoted) → only `sign-action=true`.
- `pull_request` with a merge commit as `HEAD` whose first parent changed `.github/actions/sign/` after the branch
  point and whose second parent changes only `README.md` → both `false`; whose second parent adds only a file named
  `HEAD^1` → both `false`, no warning.
- `push` with `BEFORE` empty and with 40 zeros, and `workflow_dispatch` → both `true`, "Every test runs.", no
  `changed:` line.
- `push` with a `BEFORE` that is not in the repository → both `true`, the warning, exit status 0.
- `GITHUB_EVENT_NAME` unset, and `GITHUB_OUTPUT` in a missing folder → exit status 1.

`shellcheck` checks `changes.sh` where it is available. On GitHub, checks 367–370 run the script on a real merge
commit, a manual run and a push.

### 6.2 The test jobs

This spec does not change `sign.test.mjs` (spec `sign-javascript-action` §7) or `sign-dev-apk-test.sh` (spec
`post-build-signing` §10.3); they run in `sign-action` and `sign-helper`. Both also pass locally, so a failure in CI
points at the runner image.

### 6.3 The result logic of `tests` (local, once)

Under `.agents/`, not committed: the `run:` script of the job `tests`, with `NEEDS` set to JSON samples in the shape of
the `needs` context, gives exit status 0 for all `success`, for `success` with skipped test jobs, and 1 for a test job
`failure`, a test job `cancelled`, and `changes` `failure` with both test jobs `skipped`; each prints one line per job.
`actionlint` checks `tests.yml` where it is available.

## 7. Documentation (T7)

### 7.1 `TECHNICAL.md`

- In *Dev and release builds*, bullet **CI:**, the sub-bullet of `build` names no test of a script; the tests are
  described in the paragraph below.
- In the paragraph that starts "CI builds no release.", after the sentence on `signing-certificates.yml`, the text
  reads:

  > The workflow `tests.yml` runs the tests of the repository's scripts and actions, each in its own job and only when
  > its files changed (spec `ci-test-workflow`). Its job `changes` checks out the full history, lists the files that
  > the pull request or the push changed with `git diff`, and decides with `.github/workflows/tests/changes.sh` which
  > test jobs run: `sign-action` runs `node --test .github/actions/sign/sign.test.mjs` when `.github/actions/sign/`
  > changed, and `sign-helper` runs `docs/scripts/sign-dev-apk-test.sh` when `docs/scripts/sign-dev-apk.sh`, its test
  > or `docs/scripts/sdk-tools.sh` changed. Both run when `tests.yml` or `.github/workflows/tests/` changed, on a
  > manual run, and whenever the changed files cannot be listed. The job `tests` fails when a test job failed or was
  > cancelled; it is the one check to require. Locally the same commands run the tests (`node --test` with Node.js 22
  > or later).

- In *Rules on the GitHub side*, after the bullet **After the repository is public:**, the bullet:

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
368. ⬜ **A manual run of the test workflow** — a `workflow_dispatch` of `tests` runs every test, and `changes` logs "Every test runs.". *Not run yet (after the merge).*
369. ⬜ **A pull request without test files** — on the first pull request after the merge that changes no test path, `sign-action` and `sign-helper` are skipped and `tests` passes. *Not run yet (after the merge).*
370. ⬜ **A push to main** — the merge's push to `main` lists the files changed between `before` and `after` with `git diff` and runs the tests whose paths changed; `tests` passes. *Not run yet (after the merge).*
```

In the *Summary* paragraph, after the insertion for 363–366, insert "and 367–370 (the test workflow, not run yet; 367
on GitHub before the merge, 368–370 after the merge)".

## 8. Facts to verify (T8)

| # | Fact | How | If it does not hold |
|---|---|---|---|
| F1 | On `pull_request`, the checkout of `changes` with `fetch-depth: 0` has the merge commit as `HEAD` and its first parent in the clone, so `git diff HEAD^1 HEAD` lists the pull request's files. | check 367: the `changed:` lines equal the pull request's *Files changed* | stop and ask the maintainer |
| F2 | On a push to `main`, `github.event.before` is in the full clone, and `git diff "$BEFORE" "$AFTER"` lists the push's files. | check 370 | stop and ask the maintainer |
| F3 | Output and job names with `-` work in `needs.changes.outputs.sign-action` and `steps.changes.outputs.sign-action`. | check 367: the test jobs run | rename the tests with `_` everywhere |
| F4 | A job skipped by its `if` has the result `skipped` in `needs`, and a job with `if: always()` runs after a failed or cancelled job it needs. | check 367 and 369; §6.3 for the logic | stop and ask the maintainer |
| F5 | `docs/scripts/sign-dev-apk-test.sh` passes on `ubuntu-latest` without `setup-java` and `setup-android`, and `node`, `git` and `jq` are on `PATH`. | check 367 | stop and ask the maintainer |

## 9. Manual checks

Checks 367–370 of [device-test.md](device-test.md). The implementer runs 367 on this change's pull request, reading the job
logs through the API (`gh run view`, `gh api …/jobs/‹id›/logs`). 368–370 wait for the merge: 368 as one manual run of
`tests` on `main`, because GitHub starts a manual run only for a workflow on the default branch, then the first pull
request and the first push to `main` after the merge.
