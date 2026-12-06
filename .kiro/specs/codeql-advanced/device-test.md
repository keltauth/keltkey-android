# CodeQL code scanning with the advanced setup: manual checklist

Checks of the workflow `.github/workflows/codeql.yml` ([design](design.md)). They are `TESTS.md` checks **385–391**.
None needs a phone: they run on GitHub, on this change's pull request (385–388), and after the merge on `main`
(389–391). The evidence comes in the order of design T10 and §8.2: the code scanning endpoints
(`…/code-scanning/analyses`, `…/code-scanning/alerts`) first; the runs and job logs (`gh api …/actions/runs`,
`…/actions/jobs/‹id›/logs`) for the uploads, the builds and the Kotlin counts; where the token is refused, the
implementer records the refusal and the maintainer reads the analyses and alerts in *Security › Code scanning*. Each
result records the run's URL and the jobs' durations.

**The run's commit.** A `pull_request` run builds the pull request's merge commit, the run's `GITHUB_SHA`; the
checkout step of each job logs it (the output of `git log -1 --format=%H`). Checks 385 and 386 refer to this commit.

**Result:** not run yet.

## Before the merge

- [ ] **385 — The three analyses on the pull request.** The pull request's run of *codeql*. **Expected:** the jobs
  *Analyze (actions)*, *Analyze (python)* and *Analyze (java-kotlin)* pass. Each `analyze` step logs a successful
  upload and that the upload's processing is complete, for the categories `/language:actions`, `/language:python`
  and `/language:java-kotlin`. `code-scanning/analyses?ref=refs/pull/‹n›/merge` (or *Security › Code scanning*,
  filtered by the pull request) lists, for the run's `GITHUB_SHA` (`commit_sha` equal to it), one analysis for each
  of the three categories, from CodeQL 2.27.6. Each
  `init` step logs "'tools: linked' was requested, so using CodeQL version 2.27.6, the version shipped with the
  Action." **Result:**
- [ ] **386 — Kotlin compiled under tracing, strictly verified.** The log of *Analyze (java-kotlin)* in the same
  run. **Expected:** *Prepare the debug keystore* runs `./gradlew --no-daemon prepareDebugKeystore` and *Build the
  dev build* runs `./gradlew --no-daemon assembleDev` with `LOGGING: on`; both end with `BUILD SUCCESSFUL`. A search
  of the whole job log for `dependency-verification=`, `dependency.verification=off` and
  `dependency.verification=lenient` finds nothing, and the log has no "Dependency verification must be strict".
  *Build the dev build*, which runs after the `init` step has started CodeQL's tracing, logs the task
  `:app:compileDevKotlin`; the `analyze` step finalizes the database, runs the queries and logs a successful upload
  with its processing complete. The run's `GITHUB_SHA` has no `.java` file (`git fetch origin ‹GITHUB_SHA›`, then
  `git ls-tree -r --name-only ‹GITHUB_SHA› | grep -c '\.java$'` prints 0). On a pull request the action logs no
  file counts ("To speed up pull request analysis, file coverage information is only enabled when analyzing the
  default branch and protected branches."), so the number of scanned Kotlin files is checked in 389. Search the job
  log case-insensitively for lines that contain `kotlin` together with `not supported`, `unsupported` or `version`,
  and copy every matched line into the result. A matched line counts as a warning or an error when it carries one of
  these markers, matched as written: `##[warning]`, `##[error]`, `[WARN]`, `[ERROR]`, `WARNING`, `ERROR`, or Kotlin's
  `w:` or `e:` prefix. The check fails only if one of the expected lines is missing, or if a matched line is a
  warning or an error, or says that the Kotlin version is not supported. Then report the exact lines to the
  maintainer and change nothing in the build (design M14, M15). **Result:**
- [ ] **387 — The required checks stay green.** The pull request's runs of *build-apk* and *tests*. **Expected:**
  `build` and `tests` pass; the CodeQL jobs are not among the checks the ruleset of `main` requires. **Result:**
- [ ] **388 — The alerts of the first analyses.** The alerts of the pull request's three analyses
  (`code-scanning/alerts?ref=refs/pull/‹n›/merge`, or *Security › Code scanning*). **Expected:** the counts are
  recorded per category and by severity (error, warning, note, and the security severity where an alert has one),
  each with its rule id. The conclusion and summary of GitHub's code-scanning check run *CodeQL* on the pull
  request (`commits/‹sha›/check-runs`) are recorded too. That check run is not a required check, and a warning or failure it
  reports because of the recorded alerts or of configurations missing on the pull request fails neither 385 nor this
  check. No alert is fixed or dismissed in this
  change. The check passes when the counts and the check run's conclusion are recorded. **Result:**

## After the merge

GitHub starts a `workflow_dispatch` only for a workflow file on the default branch, so the manual run waits for the
merge. All runs on `main` share the concurrency group `codeql-refs/heads/main`, and a newer run cancels one in
progress (T5). The checks therefore run in their order: 390 starts only after the run of 389 has finished.

- [ ] **389 — The push to `main`.** The merge's run of *codeql* on `main`. **Expected:** the three jobs pass; the
  three analyses for `refs/heads/main` appear in *Security › Code scanning*, and its tool status page shows the
  configurations of `codeql.yml` for the three languages without an error. The `analyze` step of *Analyze
  (java-kotlin)* logs a line that starts "CodeQL scanned". ‹n› and ‹m› are the pair directly before "Kotlin files"
  ("‹n› out of ‹m› Kotlin files"); the line may name other languages before or after it. ‹n› is at least the number
  of `.kt` files under `app/src/main/` at the run's `GITHUB_SHA`, the merge commit on `main` (`git ls-tree -r
  --name-only ‹GITHUB_SHA› app/src/main | grep -c '\.kt$'`; 173 at `ccca717`). ‹m› also counts the unit tests
  (`app/src/test/`) and `tools/test-apps/`, which this build does not compile, so ‹n› below ‹m› is expected. Record
  ‹n›, ‹m› and the expected minimum, and the Java pair if the line has one (the repository has no committed `.java`
  file, so it may have none). If ‹n› is below the minimum, the check fails: report the exact lines to the
  maintainer and change nothing in the build (design M14, M15). Configurations of the default setup
  (`dynamic/github-code-scanning/codeql`) that are still listed are recorded, with their last upload and any error.
  They do not fail the check. The maintainer is told that they can be deleted on that page. **Result:**
- [ ] **390 — A manual run on `main`.** One `workflow_dispatch` of *codeql* on `main`, started only after the
  merge's push run (389) has finished; a dispatch while that run is in progress cancels it (T5). **Expected:** the
  three jobs pass and upload their analyses for `refs/heads/main`, with the same categories as in 385. **Result:**
- [ ] **391 — The weekly run.** The first scheduled run of *codeql* (a Wednesday, 04:17 UTC, GitHub may start it
  later) that a newer run on `main` did not cancel (T5). **Expected:** the event is `schedule`, the run is on
  `main`, and the three jobs pass and upload. **Result:**
