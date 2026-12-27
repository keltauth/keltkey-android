# Design: cleanup-runs keeps the build-apk runs that emulator-checks can use

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [spec conventions](../../steering/keltkey-specs.md) · [workflow rules](../../steering/keltkey-workflows.md) · [docs rules](../../steering/keltkey-docs.md) · [emulator-checks design](../emulator-checks/design.md) · [emulator-checks-run-number design](../emulator-checks-run-number/design.md) · [emulator-checks-split design](../emulator-checks-split/design.md)

The definition of a suitable `build-apk` run moves out of `plan.py` into a new shared module,
`.github/scripts/reference_builds.py`, together with the run listing and the API helper it needs. `plan.py` imports
it and behaves exactly as before. Run as a command, the module prints the id of every suitable run. `cleanup-runs.yml`
replaces the checkbox *Delete succeeded runs* with a dropdown; `cleanup-runs.sh` runs the module when *Yes, keep the
reference builds* is chosen, skips those runs while deleting, and lists them in its summary. Both scripts get tests
in `tests.yml`; `TECHNICAL.md` gets a section on `cleanup-runs`, and `TESTS.md` gets checks 460–463.

**Technology stack (locked).** GitHub Actions YAML; Bash with `gh`, `jq` and GNU `date` of the runner image for
`cleanup-runs.sh` and its test; Python 3.8+ with the standard library only (`urllib`, `json`, `unittest`) for the
shared module, `plan.py` and the module's test; Markdown. No new action, pin, tool, permission, secret or variable.

**Citation style.** This spec's maintainer decisions are **M1–M7**, its proposals **T1–T6**. Decisions of earlier
specs are qualified with their spec folder name. In code comments, the first citation of this spec in a file is
qualified (`cleanup-keeps-reference-build M1`).

## 0. Decision log

### Maintainer decisions

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MAY | **`cleanup-runs` keeps the `build-apk` runs that `emulator-checks` can use**, as long as their artifacts exist; a run whose needed artifacts expired is deleted normally. | — |
| M2 | MAY | **Shared logic:** `cleanup-runs` and `emulator-checks` decide which `build-apk` runs are suitable with the same code, from one shared script, so the two cannot drift apart. | **emulator-checks-run-number T1**, as far as `plan.py` itself lists `build-apk`'s runs and checks their artifacts |
| M3 | MAY | **The form:** the checkbox *Delete succeeded runs* becomes a dropdown with the options *No* / *Yes, keep the reference builds* / *Yes, including the reference builds*. | — |
| M4 | MAY | **The dropdown's default is *No*.** | — |
| M5 | MAY | **"Suitable"** is a successful `build-apk` run that contains at least the artifacts an `emulator-checks` run needs; the shared code uses exactly this definition for both workflows. | — |
| M6 | MUST NOT | **`emulator-checks` changes in its results.** It may change in code; for every start form and every state of the runs, `plan` picks the same `build-apk` run, writes the same outputs and summary, and refuses with the same messages. | — |
| M7 | MAY | **The summary:** only with *Yes, keep the reference builds* does it list the runs that would have been deleted but were kept, as skipped. With the other options it does not mention reference builds. | — |

### Proposals (technical decisions, not confirmed by the maintainer)

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **Every suitable run is kept**, on any branch and of any age; there is no newest-per-branch choice and no branch lookup. `emulator-checks` keeps choosing among the suitable runs as before. | — | §3, §6 |
| T2 | **The shared module is `.github/scripts/reference_builds.py`:** the run listing, the artifact list, the predicate and the API helper; `plan.py` imports it, `cleanup-runs.sh` runs it as a command. It lives outside every workflow folder because two workflows use it. | **emulator-checks T8**, as far as the code that decides which `build-apk` runs are suitable is in `.github/workflows/emulator-checks/` | §3, §4 |
| T3 | **`cleanup-runs.sh` lists the reference builds before it deletes anything,** and fails without deleting when the list cannot be read or is malformed. | — | §6 |
| T4 | **Texts** of the form, the log, the annotations and the summary as §5 and §6.4. | — | §5, §6 |
| T5 | **Tests** as §7 and §8. | — | §7, §8 |
| T6 | **Documentation** as §9. | — | §9 |

### Decisions of earlier specs this spec keeps

Every decision of emulator-checks, emulator-checks-split and emulator-checks-run-number that the tables above do not
overrule holds unchanged, with its strength; among them emulator-checks M2 (MUST: started only by hand),
emulator-checks-run-number M1 and M2 (the run by its number on any branch, or the newest suitable one on the suite's
branch only) and emulator-checks-split M1 (the test apps from `keltkey-test-apps`). emulator-checks T8 still holds
for every other script of the suite. workflow-script-folders M1 (a script used by exactly one workflow lives in that
workflow's folder) holds for `cleanup-runs.sh` and its test; the shared module is used by two workflows. `cleanup-runs`
has no earlier spec.

## 1. Overview

```
cleanup-runs (Run workflow)
  inputs: succeeded = No | Yes, keep the reference builds | Yes, including the reference builds
          aborted, failed, min_age_days (unchanged)
  │
  cleanup-runs.sh
    ├─ validate min_age_days and succeeded                  → error: exit 1, nothing deleted
    ├─ no outcome selected                                  → notice, exit 0
    ├─ "Yes, keep the reference builds":
    │    python3 .github/scripts/reference_builds.py       → ids of every suitable build-apk run
    │                                                       → failure or bad output: exit 1, nothing deleted
    ├─ list the finished runs of every workflow, old enough, with a selected outcome
    ├─ delete each; a succeeded run whose id is in the list is kept and logged instead
    └─ summary: the table; with "keep" also "Skipped: reference builds"

emulator-checks, job plan
  plan.py ── imports ── reference_builds.py (ARTIFACTS, RUNS, NotFound, artifacts_of, gh_api, missing, runs, suitable; `# noqa: E402`)
```

## 2. Files

| File | Change |
|---|---|
| `.github/scripts/reference_builds.py` | new: the shared module and its command (§3) |
| `.github/scripts/reference-builds-test.py` | new: its test (§8.1) |
| `.github/workflows/emulator-checks/plan.py` | imports the shared module instead of its own copies; docstring (§4) |
| `.github/workflows/emulator-checks.yml` | the comment at the top names the shared module (§4.3) |
| `.github/workflows/cleanup-runs.yml` | the dropdown, the sparse checkout, comments (§5) |
| `.github/workflows/cleanup-runs/cleanup-runs.sh` | the dropdown's three options, the reference builds, the summary (§6) |
| `.github/workflows/cleanup-runs/cleanup-runs-test.sh` | new, executable (mode 755, like `cleanup-runs.sh`): its test with a stub `gh` (§8.2) |
| `.github/workflows/tests.yml` | jobs `reference-builds` and `cleanup-runs` (§7.1) |
| `.github/workflows/tests/changes.sh` | outputs `reference-builds` and `cleanup-runs`; `emulator-checks` also on the module (§7.2) |
| `TECHNICAL.md` | §9.1 |
| `TESTS.md` | §9.2 |
| `.kiro/specs/cleanup-keeps-reference-build/` | this spec |

Unchanged: `plan-test.py`, `report-test.py`, `run.py`, `apks.sh` and every other file of
`.github/workflows/emulator-checks/`; `build-apk.yml`; `README.md`, `FORKING.md`, `ROADMAP.md`; every other spec.

## 3. The shared module `reference_builds.py` (M2, M5, T1, T2)

### 3.1 Contents

The module holds the code that `plan.py` has today for listing and checking `build-apk` runs, moved without a change
of behaviour, plus one predicate and a command:

| Name | What it is |
|---|---|
| `RUNS` | `"actions/workflows/build-apk.yml/runs?event=workflow_dispatch&status=success&per_page=100"`, as in `plan.py` today |
| `ARTIFACTS` | the five names, in `plan.py`'s order: `keltkey-dev-logging-apk`, `keltkey-dev-nolog-apk`, `keltkey-fakerelease-apk`, `keltkey-dev-insecure-apk`, `keltkey-test-apps` |
| `NotFound` | the exception for a 404, as in `plan.py` today |
| `gh_api(api_url, token)` | the GET helper of `plan.py`, unchanged |
| `runs(fetch, repository, branch=None)` | `plan.runs`, unchanged: all pages, newest first, `&branch=` URL-quoted when given |
| `artifacts_of(fetch, repository, run)` | `plan.artifacts_of`, unchanged |
| `missing(artifacts)` | `plan.missing`, unchanged: the names of `ARTIFACTS` not present unexpired, an expired one marked `(expired)` |
| `suitable(fetch, repository, run)` | new: `not missing(artifacts_of(fetch, repository, run))`. A run is suitable when it is in `runs()` (successful, manual, `build-apk`) and this is true. |
| `main(env, fetch)` | new: the command (§3.2) |

The module docstring defines a suitable run in these words: "a successful manual (workflow_dispatch) run of
build-apk with the artifacts of D, N, R and I and the test apps' artifact keltkey-test-apps, none expired: the runs
emulator-checks can use, which cleanup-runs keeps as reference builds", and names its two users (`plan.py`,
`cleanup-runs.sh`) with this spec's M2 and M5. The comment on `ARTIFACTS` keeps the citations it has in `plan.py`
(emulator-checks T3, emulator-checks-split M1).

The filter `event=workflow_dispatch` stays part of the definition: it is what `emulator-checks` uses (M6), and a
`build-apk` run of another event never has `keltkey-fakerelease-apk`, `keltkey-dev-insecure-apk` or
`keltkey-test-apps`, whose jobs run only on `workflow_dispatch` (`build-apk.yml`). It therefore excludes no run that
has the five artifacts.

### 3.2 The command

`python3 .github/scripts/reference_builds.py`, no arguments.

| Input (environment) | Rule | On failure |
|---|---|---|
| `REPOSITORY` | required, `owner/name` | missing: the error path below |
| `GH_TOKEN` | required; `actions: read` or more | an API error: the error path below |
| `GITHUB_API_URL` | optional, default `https://api.github.com` | — |

It goes through `runs(fetch, repository)` without a branch and prints the id of every run for which `suitable()` is
true, one decimal id per line, newest first, on standard output, and nothing else there. It exits 0, also when no run
is suitable (empty output). It asks for each listed run's artifacts once: one request per successful manual
`build-apk` run plus one per page of 100 runs.

**Errors.** Any exception (a missing variable, an HTTP or network error, JSON that does not parse) ends the command:
it prints exactly one line `::error::Could not list the reference builds: ‹error›` on standard error, the error
escaped as `plan.py`'s `escape_data` does (`%`, CR, LF), then the traceback on standard error, and exits 1. Standard
output then holds nothing, or the ids printed before the failure; the caller ignores it on a non-zero exit. Errors go
to standard error because standard output is the result, as in `apks.sh`'s `download`. The module has its own
three-line `escape_data`, since `plan.py` imports the module and not the other way round.

`if __name__ == "__main__":` calls `sys.exit(main(os.environ, gh_api(os.environ.get("GITHUB_API_URL",
"https://api.github.com"), os.environ.get("GH_TOKEN", ""))))`, as `plan.py` does. Importing the module has no side
effects. A `__pycache__` folder that an import leaves in `.github/scripts/` is ignored by `.gitignore`.

## 4. `plan.py` (M2, M6)

### 4.1 The import

`plan.py` adds `from pathlib import Path` to its standard-library imports and removes `import urllib.error`,
`import urllib.parse` and `import urllib.request`, which only `runs` and `gh_api` used and which move to the module.
`json`, `os`, `re`, `sys` and `traceback` stay, because `main`, `parse_inputs` and the outputs still use them. Right
after the standard-library imports, `plan.py` adds the module's folder to `sys.path` and imports from it:

```python
sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "scripts"))
from reference_builds import ARTIFACTS, RUNS, NotFound, artifacts_of, gh_api, missing, runs, suitable  # noqa: E402
```

`parents[2]` of `.github/workflows/emulator-checks/plan.py` is `.github`. The path is computed from the file, so it
works when `plan.py` runs as a script in the job `plan`, when `run.py` imports it in the emulator jobs (they check out
the whole repository), and when `plan-test.py` loads it with `spec_from_file_location`. `plan.py` deletes its own
definitions of these names. The imported names stay attributes of `plan`, so `plan.NotFound`, which `plan-test.py`
raises from its stub, is the class `differs()` catches.

### 4.2 `find_run`

The branch without a number becomes
`next((r for r in runs(fetch, repository, branch) if suitable(fetch, repository, r)), None)`. The branch with a number
keeps `missing(artifacts_of(…))`, because its refusal names the missing artifacts. Every refusal text, the summary,
the outputs, `differs()`, `matrix()`, `parse_inputs()` and `steps_of()` stay byte for byte as they are. `plan-test.py`
does not change and must pass unchanged (M6, acceptance criterion 2).

The docstring's paragraph "Suitable is a successful manual …" keeps its content and adds that the definition and the
run listing are in `.github/scripts/reference_builds.py`, shared with `cleanup-runs` (cleanup-keeps-reference-build
M2).

### 4.3 `emulator-checks.yml`

The comment at the top keeps its text and changes the end of its last sentence to: "the scripts are in
.github/workflows/emulator-checks/ (emulator-checks T8), the definition of a suitable build-apk run in
.github/scripts/reference_builds.py, shared with cleanup-runs (cleanup-keeps-reference-build M2)." Nothing else in the
workflow changes: the job `plan` already checks out the whole repository.

## 5. `cleanup-runs.yml` (M3, M4, T4)

The input `succeeded` keeps its id and becomes:

```yaml
      succeeded:
        description: "Delete succeeded runs (reference builds: the build-apk runs that emulator-checks can use)"
        type: choice
        options:
          - "No"
          - "Yes, keep the reference builds"
          - "Yes, including the reference builds"
        default: "No"
```

Every option and the default are quoted: an unquoted `No` is a boolean in YAML 1.1 parsers.

The checkout adds the module's folder:

```yaml
          sparse-checkout: |
            .github/workflows/cleanup-runs
            .github/scripts
```

The step's `env:` keeps its names; `DELETE_SUCCEEDED: ${{ inputs.succeeded }}` now carries the option's text. The
comment at the top becomes: "Started by hand. Deletes finished runs of all workflows of this repository that have one
of the selected outcomes and are at least min_age_days old. Runs that have not finished are never deleted. With "Yes,
keep the reference builds", the build-apk runs that emulator-checks can use are kept (cleanup-keeps-reference-build
M1, M3)." `permissions: {}`, the job's `contents: read` and `actions: write`, the concurrency group, the timeout, the
pinned checkout and the other inputs do not change (R5).

## 6. `cleanup-runs.sh` (M1, M3, M7, T1, T3, T4)

### 6.1 Inputs

| Variable | Rule | On failure |
|---|---|---|
| `REPO` | required | `: "${REPO:?…}"` as today, exit 1 |
| `MIN_AGE_DAYS` | required, `^[0-9]+$` | as today: `::error::min_age_days must be a whole number >= 0, got '‹value›'`, exit 1 |
| `DELETE_SUCCEEDED` | unset or empty is `No`; otherwise exactly one of the three options | `::error::Delete succeeded runs must be "No", "Yes, keep the reference builds" or "Yes, including the reference builds", got '‹value›'`, exit 1 |
| `DELETE_ABORTED`, `DELETE_FAILED` | `true` selects, anything else does not, as today | — |
| `REFERENCE_BUILDS` | optional: the path of the command that lists the reference builds; default `$(dirname "$0")/../../scripts/reference_builds.py`. Only the test sets it. | — |
| `GH_TOKEN` | passed through to `gh` and the command | an API error, below |

Every check of this table runs before any API call. *No* adds no category; both *Yes* options add `succeeded`; *Yes,
keep the reference builds* also sets `keep=true`. The header comment lists the three options and `REFERENCE_BUILDS`.

### 6.2 The flow

1. Validate the inputs (§6.1). No outcome selected: the notice `No outcome selected, nothing to delete.` and exit 0,
   as today.
2. With `keep=true`, list the reference builds: `REPOSITORY="$REPO" python3 "$REFERENCE_BUILDS"` into a variable.
   - The command fails: `::error::Nothing was deleted, because the reference builds could not be listed.` and exit 1.
     The command's own annotation names the cause.
   - A non-empty line is not `^[0-9]+$`: `::error::Nothing was deleted: the list of reference builds holds a line
     that is not a run id: '‹line›'` and exit 1.
   - Otherwise the ids go into an associative array, and the log says `Reference builds (kept): ‹n›`.
3. The existing cutoff and the log line `Deleting runs with outcome [‹selected›] created before ‹cutoff›`.
4. The candidates, with the existing `jq` filter, now emitting `id, category, created_at, run_number, html_url, name,
   head_branch`. `name` and `head_branch` are emitted as `-` when null or empty, because `read` with a tab separator
   merges empty fields. Collecting all candidates before deleting stays, as today.
5. For each candidate: when its category is `succeeded`, `keep=true` and its id is a reference build, it is not
   deleted; the log says `Kept run ‹id› (succeeded, ‹created›, ‹name› #‹number›, branch ‹branch›): a reference build`,
   and the candidate is added to the skipped list. Every other candidate is deleted as today, with the existing log
   line and warning.
6. The summary (§6.4), then exit 0, or 1 when a deletion failed, as today.

A reference build that is younger than the cutoff is not a candidate and is therefore neither deleted nor listed.
With *Yes, including the reference builds* the command is not run and nothing is skipped: the script behaves as the
checkbox `succeeded` ticked did.

### 6.3 Errors

| Operation | Failure | Recoverable? | What happens | Logged |
|---|---|---|---|---|
| input validation | a value of §6.1 is wrong | fatal | exit 1 before any API call | one `::error::` |
| listing the reference builds | the command fails or prints a line that is not an id | fatal: without the list a reference build could be deleted | exit 1, nothing deleted, no summary | the command's `::error::` and the script's |
| listing the runs | `gh api --paginate` fails | fatal | `set -e` and `pipefail` end the script, nothing deleted, as today | `gh`'s message |
| deleting one run | `gh api -X DELETE` fails | recoverable | the next run is tried; the summary counts the failures; exit 1 at the end, as today | `::warning::Could not delete run …` |

### 6.4 The summary

The heading, the cutoff line, the table `| Outcome | Deleted |` with one row per selected category and the failure
line stay as they are; the row of *Yes, keep the reference builds* is `succeeded`, like that of *Yes, including the
reference builds*. With `keep=true` only, after the table and before the failure line:

```markdown

### Skipped: reference builds

These succeeded runs are old enough to delete but were kept, because emulator-checks can use them:

- build-apk run [#178](https://github.com/keltauth/keltkey-android/actions/runs/50601578701), branch `main`, created `2026-12-20T09:41:12Z`
```

Each line is `- ‹name› run [#‹run_number›](‹html_url›), branch \`‹head_branch›\`, created \`‹created_at›\``, in the
order of the candidates (newest first). When the skipped list is empty, the paragraph and the list are replaced by
the line `None: no succeeded run that is old enough to delete is a reference build.` With *No* and with *Yes,
including the reference builds* the summary has no such section and no other word on reference builds (M7). The
branch comes from the API and is shown as code, as in `plan.py`'s summary.

## 7. `tests.yml` and `changes.sh` (T5)

### 7.1 The jobs

Two jobs of the shape of `codeql-kotlin-hold` (`needs: changes`, an `if:` on the output, `ubuntu-latest`,
`timeout-minutes: 5`, `contents: read`, the pinned checkout with `persist-credentials: false`, one step), placed
after the job `emulator-checks`, both added to the `needs` of `tests` and to the `outputs` of `changes`:

| Job | Comment | Step name | `run:` |
|---|---|---|---|
| `reference-builds` | `# The test of the shared definition of a suitable build-apk run (cleanup-keeps-reference-build M2, T5).` | *Test the reference builds* | `python3 .github/scripts/reference-builds-test.py` |
| `cleanup-runs` | `# The test of cleanup-runs.sh with a stub gh (cleanup-keeps-reference-build T5).` | *Test cleanup-runs* | `.github/workflows/cleanup-runs/cleanup-runs-test.sh` |

### 7.2 `changes.sh`

Two blocks in the style of the others, after the block `emulator-checks`, and the `emulator-checks` expression
extended; the header comment adds `cleanup-keeps-reference-build T5` and the two output names, and the final
`printf` the two outputs.

```bash
# reference-builds: its test also checks that plan.py imports the shared definition.
reference_builds=$all
if grep -qE '\.github/scripts/(reference_builds|reference-builds-test)\.py$|\.github/workflows/emulator-checks/plan\.py$' <<< "$paths"; then
  reference_builds=true
fi

# cleanup-runs: its test also reads the workflow's options.
cleanup_runs=$all
if grep -qE '\.github/workflows/cleanup-runs(\.yml$|/)' <<< "$paths"; then
  cleanup_runs=true
fi
```

The `emulator-checks` expression becomes
`'\.github/workflows/emulator-checks/((plan|report)(-test)?|g[1-9])\.py$|\.github/scripts/reference_builds\.py$'`,
because `plan-test.py` exercises the shared module through `plan.py`.

| Changed path | `reference-builds` | `cleanup-runs` | `emulator-checks` |
|---|---|---|---|
| `.github/scripts/reference_builds.py` | true | false | true |
| `.github/scripts/reference-builds-test.py` | true | false | false |
| `.github/workflows/cleanup-runs.yml` | false | true | false |
| `.github/workflows/cleanup-runs/cleanup-runs.sh` | false | true | false |
| `.github/workflows/emulator-checks/plan.py` | true | false | true |

## 8. Testing (T5)

### 8.1 `reference-builds-test.py` (`unittest`, a stub fetch)

It loads the module with `spec_from_file_location`, sets `sys.dont_write_bytecode`, and uses a stub `fetch` in the
style of `plan-test.py` (run pages of 100 filtered by `&branch=`, artifacts by run id). Cases:

1. `ARTIFACTS` is exactly the five names of §3.1.
2. `suitable()`: true with the five artifacts and others; false when one of the five is missing; false when one is
   expired.
3. `runs()`: 250 runs are read in three pages and stop after the short page; with a branch, the query has
   `&branch=` with the name URL-quoted (`a/b` as `a%2Fb`).
4. `main()`: with runs on two branches, some suitable, it prints the ids of exactly the suitable ones, on every
   branch, newest first, one per line, and returns 0; with no suitable run it prints nothing and returns 0.
5. `main()` with a fetch that raises, and with `REPOSITORY` missing: standard output is empty, standard error starts
   with one `::error::Could not list the reference builds: ` line, and it returns 1.
6. `plan.py` uses the module: the test puts `.github/scripts` on `sys.path`, imports `reference_builds`, then loads
   `plan.py` by path; `plan.suitable`, `plan.runs`, `plan.missing`, `plan.ARTIFACTS` and `plan.RUNS` are the
   module's own objects (`is`), so `plan.py` has no copy of its own.

### 8.2 `cleanup-runs-test.sh` (Bash, a stub `gh` on `PATH`)

The test creates a temporary folder with a stub `gh` and a stub Python script in place of `reference_builds.py`, runs `cleanup-runs.sh` with
`REPO`, `MIN_AGE_DAYS=2`, the `DELETE_*` values of the case, `REFERENCE_BUILDS` pointing at the stub and
`GITHUB_STEP_SUMMARY` set to a file, and checks the exit code, the deleted ids, the log and the summary. The stub `gh`
answers `api --paginate repos/‹repo›/actions/runs?per_page=100` with a fixture, records every `api -X DELETE …/runs/‹id›`
in a file and fails for one id the case names; the stub script prints fixed ids, or fails, and records that it ran.
The fixture holds old runs (created `2020-01-01T…`) and young runs (`2999-01-01T…`): a reference build, a succeeded
`build-apk` run that is not one, a succeeded run of another workflow, a cancelled run, a failed run, a run in
progress, a young reference build, and one run with a null `head_branch`. Cases:

1. *No*, aborted and failed off: exit 0, the notice, no `gh` call, the stub script not run.
2. *No*, failed on: only the failed run is deleted; the summary has no `succeeded` row and no `reference`.
3. *Yes, keep the reference builds*: every old succeeded run except the old reference build is deleted; the old
   reference build is in the log line `Kept run …` and in the section *Skipped: reference builds* with its number,
   link, branch and creation time; the young reference build is neither deleted nor listed; the run in progress is
   not deleted.
4. *Yes, keep the reference builds* with no old reference build: the section holds the `None: …` line.
5. *Yes, including the reference builds*: every old succeeded run is deleted, the reference build too;
   the stub script did not run; the summary has no `reference`.
6. *Yes, keep the reference builds* with a failing stub script, and with one that prints `abc`: exit 1, the
   matching `::error::`, no `DELETE` call.
7. `DELETE_SUCCEEDED=true` (a value of the old checkbox) and `DELETE_SUCCEEDED=yes`: exit 1 with the `::error::` of
   §6.1, no `gh` call. Unset `DELETE_SUCCEEDED`: behaves as *No*.
8. A failed deletion: the warning, the count in the summary, exit 1; the other runs are still deleted.
9. A run with a null `head_branch` is read with its other fields in place (its id is deleted, not `-`).
10. The workflow file: `cleanup-runs.yml` has `type: choice` for `succeeded`, the three option lines of §5 in this
    order, exactly as the script compares them, and `default: "No"` (checked with `grep -F` on the lines of §5).

### 8.3 What only GitHub can show

The dropdown on the *Run workflow* form, the deletions on the real repository, the summary as GitHub renders it, and
`emulator-checks` with the moved code on a real run. These are the maintainer's checks 460–463 (§9.2).

## 9. Documentation (T6)

### 9.1 `TECHNICAL.md`

In *Emulator checks on GitHub*, paragraph **The build-apk run it needs.**, after the sentence "A run whose artifacts
have expired is refused.", add: "*cleanup-runs* keeps these runs unless asked to delete them too (see [Deleting old
workflow runs](#deleting-old-workflow-runs))."

A new section before `## Specs`:

```markdown
## Deleting old workflow runs

The workflow *cleanup-runs* deletes finished runs of every workflow of this repository. It starts only by hand: in the *Actions* tab, choose *cleanup-runs* and *Run workflow*. It deletes the runs that are at least *Minimum age of a run in days* old (2 by default) and have one of the chosen outcomes; a run that has not finished is never deleted. It has the permissions `contents: read` and `actions: write` and uses no secret.

- *Delete succeeded runs*: *No* (the default) deletes no succeeded run; *Yes, keep the reference builds* deletes the succeeded runs except the reference builds; *Yes, including the reference builds* deletes every succeeded run.
- *Delete aborted (cancelled) runs*, on by default.
- *Delete failed runs*, on by default: every finished run that neither succeeded nor was aborted.

A reference build is a *build-apk* run that [emulator-checks](#emulator-checks-on-github) can use: a successful manual run with the five artifacts the suite takes, none of them expired. Both workflows decide this with the same code, [`.github/scripts/reference_builds.py`](.github/scripts/reference_builds.py); *emulator-checks* then takes the run its number names, or the newest one on its branch. *cleanup-runs* keeps every reference build, on any branch and of any age. When GitHub deletes a run's artifacts at the end of their retention period (90 days by default), the run stops being a reference build and is deleted like any other succeeded run. With *Yes, keep the reference builds*, the summary lists under *Skipped: reference builds* the runs that were old enough to delete and were kept. When the reference builds cannot be listed, the run fails before it deletes anything.
```

The *Specs* table gets, after its last row: `| — | cleanup-runs keeps the build-apk runs that emulator-checks can use | \`cleanup-keeps-reference-build\` |`.

### 9.2 `TESTS.md`

After check 459 and its closing paragraph, the checks below, all ⬜. In the Summary's list of checks not run, after
"457–459 (… 458 and 459 optional)", add: "and 460–463 (cleanup-runs keeps the reference builds, not run yet; by the
maintainer on the branch `cleanup-keeps-reference-build` or after the merge, 462 optional)". The sentence "The suite's
own checks are 416–419 and 425–431." becomes "The suite's own checks are 416–419, 425–431 and 463."

```markdown
460. ⬜ **No succeeded run deleted** — *Actions › cleanup-runs › Run workflow*: *Delete succeeded runs* is a dropdown with *No*, *Yes, keep the reference builds* and *Yes, including the reference builds*, and *No* is chosen. A run with *No*: no succeeded run is deleted; the summary's table has no row *succeeded*, and the summary does not mention reference builds. *Not run yet (by the maintainer).*
461. ⬜ **The reference builds kept** — with at least one reference build older than *Minimum age of a run in days* (a successful manual *build-apk* run with *NOLOG*, *INSECURE*, *FAKERELEASE* and *TEST_APPS* ticked whose artifacts have not expired), a run with *Yes, keep the reference builds*: the succeeded runs old enough are deleted, except the reference builds; the summary lists each kept reference build under *Skipped: reference builds* with its run number, branch and creation time, and these runs still exist. Then *emulator-checks* with the number of one listed run as `BUILD_RUN` and only G1 and API 37 ticked: `plan` passes and names that run. *Not run yet (by the maintainer).*
462. ⬜ **The reference builds deleted too** *(optional)* — a run with *Yes, including the reference builds* and the same minimum age as 461: the reference builds that 461 listed are deleted; the summary does not mention reference builds. Afterwards *emulator-checks* needs a new *build-apk* run. *Not run yet (optional, by the maintainer).*
463. ⬜ **emulator-checks unchanged** — on the branch `cleanup-keeps-reference-build`, after a *build-apk* run with the four boxes ticked on that branch: *emulator-checks* with `BUILD_RUN` empty and only G1 and API 37 ticked names that run in its report; with `BUILD_RUN` set to a number that no *build-apk* run has (for example `99999`), `plan` refuses with the message that the number names no successful manual run of *build-apk* in this repository, and no emulator job starts. *Not run yet (by the maintainer).*
```

## 10. Edge cases

- **A reference build younger than the cutoff** is not a candidate, so it is neither deleted nor listed as skipped.
- **A reference build whose artifacts expired** between two `cleanup-runs` runs is deleted by the later one with
  *Yes, keep the reference builds*; `emulator-checks` would refuse it too.
- **A `build-apk` run with only some of the five artifacts** (for example without *TEST_APPS*) is not a reference
  build and is deleted; `emulator-checks` refuses it too.
- **A successful `build-apk` run of a push or pull request** is not a reference build: it is not in the listing and
  never has the last three artifacts (§3.1).
- **`min_age_days` = 0** makes every finished run a candidate; the reference builds are still kept.
- **An `emulator-checks` run in progress** whose reference build is deleted by *Yes, including the reference builds*
  fails in `apks`; that is the option's purpose and is not guarded.
- **A `build-apk` run that finishes between step 2 and step 4** of §6.2 is not in the list of reference builds. It
  can be a candidate only with `min_age_days` = 0, and is then deleted. This window is accepted.
- **A branch name with Markdown characters** is shown as code in the summary, as `plan.py` does; it can only affect
  the summary's rendering.
- **The option texts** are compared exactly; GitHub sends the option's text. A start through the API with another
  value is refused by §6.1.

## 11. Invariants and their owners

| Invariant | Owner | Why there |
|---|---|---|
| The definition of a suitable run is the same for both workflows (M2, M5) | `reference_builds.py`, the only place with `RUNS`, `ARTIFACTS` and `suitable` | both workflows call it; the test of §8.1 case 6 fails when `plan.py` gets its own copy |
| `emulator-checks` picks the same run as before (M6) | `plan.py` with the module; `plan-test.py` unchanged | the existing tests describe today's choice and refusals |
| No reference build is deleted with *Yes, keep the reference builds* (M1) | `cleanup-runs.sh` | it is the only code that deletes; it reads the full list before the first deletion and fails without it (T3) |
| The dropdown's texts match the script's (M3) | `cleanup-runs-test.sh` case 10 | the workflow and the script are separate files |
| The permissions stay `contents: read`, `actions: write` (R5) | `cleanup-runs.yml`; acceptance criterion 4 | the token's scope is set there |

## 12. The maintainer's checks (for the pull request body)

`TESTS.md` 460–463 on GitHub: the form and *No* (460), *Yes, keep the reference builds* and `emulator-checks` with a
kept run (461), *Yes, including the reference builds* (462, optional), and `emulator-checks` after the change with an
empty `BUILD_RUN` and with a number that no `build-apk` run has (463).

## 13. How the MUST NOT is checked

M6: acceptance criterion 2 (`plan-test.py` and `report-test.py` pass and are unchanged) and the review of §4.2
(every refusal text, the summary and the outputs of `plan.py` unchanged in `git diff main... -- plan.py`); on GitHub,
check 463.
