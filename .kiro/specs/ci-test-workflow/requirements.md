# Requirements: a test workflow that runs each test when its files change

Related: [design](design.md) ("M*n*", "T*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [signing action](../sign-javascript-action/requirements.md) · [post-build-signing requirements](../post-build-signing/requirements.md)

## Introduction

On `main`, the job `build` of `.github/workflows/build-apk.yml` runs the signing helper's test
`docs/scripts/sign-dev-apk-test.sh` on every push and pull request (post-build-signing T10), before Gradle. The test
has nothing to do with the build: it needs no SDK, no JDK and no Gradle, and its result depends only on three files.
The signing action of spec `sign-javascript-action` brings a second such test,
`.github/actions/sign/sign.test.mjs`.

After this change a new workflow, `.github/workflows/tests.yml`, runs these tests, each in its own job and only when
one of its files changed. A first job, `changes`, lists the changed files with `git diff` and decides which test jobs
run; the mapping from paths to tests is one short script, `.github/workflows/tests/changes.sh`, with one regular
expression per test. A last job, `tests`, sums up the results and is the one check that branch protection will
require. `build` no longer runs a test of a script.

The maintainer's decisions are recorded in the [design's decision log](design.md#0-decision-log-authority), which is
the authority.

## Glossary

- **Test workflow:** `.github/workflows/tests.yml`.
- **Test:** a named test of the test workflow with its job: `sign-action` (the signing action's tests) and
  `sign-helper` (the signing helper's test).
- **Paths of a test:** the paths whose change makes the test run (design §4.2).
- **Changed files:** for a pull request, the files that the checkout's merge commit changes against its first parent,
  the base commit GitHub merged the pull request into; for a push, the files changed between the push's `before` and
  `after` commits. A renamed file counts with its old and its new path.
- **Run every test:** every test job runs, whatever changed.

## Requirements

### Requirement 1: The workflow (M1, M5)

1. The test workflow SHALL run on pushes to `main`, on `pull_request` and on `workflow_dispatch` without inputs, as
   `build-apk.yml` does, and SHALL never use `pull_request_target`.
2. It SHALL have the jobs `changes`, one job per test, and `tests`. It SHALL reference no secret and no repository
   variable, and SHALL use no third-party action and no path-filter action; its only action SHALL be
   `actions/checkout`, pinned to a full commit SHA.
3. The workflow's default token SHALL have no permission (`permissions: {}`); `changes` and every test job SHALL get
   `contents: read` only, and `tests` none.

### Requirement 2: Which tests run (M2, M3)

1. `changes` SHALL set one output per test, `true` or `false`, computed by `.github/workflows/tests/changes.sh`.
2. `changes` SHALL check out the full history (`fetch-depth: 0`), and the changed files SHALL be the output of
   `git diff --name-only --no-renames`: on a `pull_request` run between the first parent of the checked-out merge
   commit and that commit; on a `push` run between the push's `before` and `after`. The script SHALL call no API.
3. A test SHALL run when a changed file matches its regular expression, or when a changed file is
   `.github/workflows/tests.yml` or lies under `.github/workflows/tests/`.
4. Every test SHALL run on a `workflow_dispatch` run, on a push whose `before` is empty or the zero SHA, and when
   `git diff` fails. The last case SHALL give a warning annotation.
5. The mapping from paths to tests SHALL be one `grep -E` regular expression per test in `changes.sh`, and adding a
   test SHALL need one line there, one output of `changes`, one job and its id in the `needs` of `tests`.

### Requirement 3: The test jobs (M4)

1. The job `sign-action` SHALL check out the commit and run `node --version` and then
   `node --test .github/actions/sign/sign.test.mjs`; its paths SHALL be everything under `.github/actions/sign/`.
2. The job `sign-helper` SHALL check out the commit and run `docs/scripts/sign-dev-apk-test.sh`; its paths SHALL be
   `docs/scripts/sign-dev-apk.sh`, `docs/scripts/sign-dev-apk-test.sh` and `docs/scripts/sdk-tools.sh`.
3. Each test job SHALL have `needs: changes` and `if: needs.changes.outputs.‹test› == 'true'`, and be its own job, not
   an entry of a matrix.

### Requirement 4: The result (M5)

1. The job `tests` SHALL need `changes` and every test job and run with `if: always()`.
2. It SHALL fail when any job it needs failed or was cancelled, and pass when every job it needs passed or was
   skipped. It SHALL print each needed job's result.

### Requirement 5: The build job (M6)

1. The job `build` of `build-apk.yml` SHALL run no test of a script or an action: no step SHALL run
   `docs/scripts/sign-dev-apk-test.sh` or `.github/actions/sign/sign.test.mjs` there. This spec changes nothing else
   in `build-apk.yml`.

### Requirement 6: A script short enough to read (M7)

1. `changes.sh` SHALL be about 10–20 lines including comments, so that its regular expressions are checked by reading
   them; it SHALL have no test script of its own, and `.github/workflows/tests/` SHALL hold only `changes.sh`.
2. The job `changes` SHALL have two steps: the checkout and `changes.sh`.

### Requirement 7: Spec and documentation (M8)

1. This spec folder SHALL hold `requirements.md`, `design.md`, `tasks.md` and `device-test.md`; no earlier spec SHALL
   change.
2. `TECHNICAL.md` SHALL describe the test workflow, its jobs, how `changes` lists the changed files, and the required
   check `tests` (design §7); its description of `build` SHALL name no test of a script, and its *Specs* table SHALL
   have one row for this spec.
3. `TESTS.md` and `device-test.md` SHALL hold checks 367–370. `TESTS.md` check 353 SHALL use the current wording,
   without *Test the signing helper* in `build`, plus a short note that names this change (design §7.2); the
   device-test file of `post-build-signing` SHALL stay unchanged.

## Non-functional requirements

1. No secret, no write permission and no `${{` inside a `run:`. The step that runs `changes.sh` gets no token, and
   event values reach the script through `env`.
2. A run that changes no test path finishes `changes` and `tests` within a few minutes and starts no test job.
3. `changes.sh` is a Bash script that needs only `bash`, `git`, `grep`, `sed` and `tee`, all preinstalled on GitHub's Ubuntu
   runner image.
4. A failure to list the changed files never skips a test.

## Acceptance criteria

1. The local check of design §6.1 gives the expected outputs for every case it lists, and `changes.sh` is at most
   20 lines.
2. On this change's pull request (check 367): the test workflow runs `changes`, `sign-action`, `sign-helper` and
   `tests`, all pass, and `build` of `build-apk.yml` runs no test of a script.
3. A `workflow_dispatch` of the test workflow (check 368) runs every test, and `changes` logs "Every test runs.".
4. After the merge, the first pull request that changes no test path (check 369) skips both test jobs and `tests`
   passes; the first push to `main` (check 370) lists the files changed between `before` and `after` and runs the
   tests whose paths changed.
5. The local check of design §6.3 shows that `tests` fails for a needed job that failed or was cancelled and passes
   for jobs that passed or were skipped.
6. A pull request whose only changed file is `README.md` gives `sign-action=false` and `sign-helper=false` (design
   §6.1 and check 369), so both test jobs are skipped, and the check of design §6.3 shows that `tests` then passes.
7. `git grep -n 'sign-dev-apk-test\|sign.test.mjs' -- .github/workflows/build-apk.yml` finds nothing;
   `grep -n 'secrets\.\|vars\.' .github/workflows/tests.yml` finds nothing; the job `changes` has
   `permissions: contents: read` as its only permission, and the `env` of its step holds only `BEFORE` and `AFTER`;
   `git ls-files .github/workflows/tests/` lists only `.github/workflows/tests/changes.sh`.

## Out of scope

- The tests of the other workflows (`verification-metadata.yml`, `update-pinned-lists.yml`,
  `signing-certificates.yml`) and the canary in `build`; they stay where they are.
- Skipping `build` of `build-apk.yml` when no build-relevant file changed.
- Setting `tests` as a required check; the maintainer does it in the repository's branch protection.
- Moving the other workflow scripts into subfolders.
