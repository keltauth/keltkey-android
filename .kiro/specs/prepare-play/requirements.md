# Requirements: prepare-play, the Google Play build started by hand

Related: [design](design.md) ("M*n*", "T*n*") · [tasks](tasks.md) · [spec conventions](../../steering/keltkey-specs.md) · [workflow rules](../../steering/keltkey-workflows.md) · [docs rules](../../steering/keltkey-docs.md) · [play-release-build design](../play-release-build/design.md)

## Introduction

Today the workflow `play-release.yml` (spec `play-release-build`) starts when a GitHub release is published. The
release's tag decides the build and its version, and the signed bundle is an artifact of the run that goes away with
the run. After every Play build the maintainer still has to remember the GitHub release, and nothing ties the GitHub
release to the bundle that went to Play.

After this change the maintainer starts the workflow `prepare-play.yml` by hand on `main` (a release) or on a branch
`diagnostic/‹topic›` (a diagnostic build). The version comes from the workflow's run counter and two repository
variables, never from an input. The run builds and signs the bundle as today and ends with a draft GitHub release that
carries the signed bundle. The run's summary links to it; the maintainer publishes it without changing a field, which
creates the tag, and uploads the attached bundle to Google Play. The published release is the lasting record of the
bundle.

The maintainer's decisions are M1–M14 in the [design's decision log](design.md#0-decision-log-authority), with the
strength given there. Everything else in this spec is a proposal (T1–T14 and the text marked *proposal*); the
maintainer has not confirmed it. The points this spec does not decide are listed under
[Open points for the maintainer](#open-points-for-the-maintainer).

## Glossary

- **The workflow:** `.github/workflows/prepare-play.yml`.
- **Run number:** the workflow's run counter (`github.run_number`). It starts at 1 for the workflow's first run,
  grows by one with every run and stays the same when a run is re-run.
- **Code offset:** the repository variable `PLAY_VERSION_CODE_OFFSET`.
- **Run offset:** the repository variable `VERSION_RUN_OFFSET`.
- **n:** the run number minus the run offset.
- **Release:** a Play build of `main`, without logging.
- **Diagnostic build:** a Play build of a branch `diagnostic/‹topic›`, with logging.
- **Run date:** the date, in UTC, on which the run started (`YYYY.MM.DD`).
- **The draft:** the draft GitHub release the run creates.
- **The environment:** the GitHub environment `google-play`, which holds the upload key's secrets.

## Requirements

Each line names its decision and the decision's strength. A MAY line says what this design does; it is never
enforced.

### Requirement 1: Start (M1, M2, M4)

1. (M1, MAY) The workflow is `prepare-play`, started by hand on a branch. *Proposal (T5):* the workflow has no other
   trigger.
2. (M2, MAY) A run on `main` builds a release (`LOGGING=off`); a run on `diagnostic/‹topic›` builds a diagnostic
   build (`LOGGING=on`).
3. (M4, MUST NOT) The version MUST NOT be an input of the run. *Proposal (T5):* the run has no input at all.
4. *Proposal (T5):* a run on any other branch, or on a tag, fails before anything is built and names the ref.

### Requirement 2: The version (M9–M14)

1. (M9, MAY) `versionCode` = code offset + run number. The run offset never changes it. Releases and diagnostic
   builds share the run counter.
2. (M10, MUST) An absent code offset MUST count as 0, without a warning.
3. (M10, MUST) A code offset that is set and is not a number, or is below 0, MUST fail the run.
4. (M10, MUST) A `versionCode` of 0 or below MUST fail the run.
5. (M14, MAY) "A number" is decimal digits only. A `versionCode` above Google Play's limit 2100000000 fails the run.
6. (M11, MAY) A release's `versionName` is `‹run date›.n`, for example `2026.12.22.7`.
7. (M12, MAY) n is the run number minus the run offset, a repository variable, so a fork does not receive the
   maintainer's offset.
8. (M12, MUST) An absent run offset MUST count as 0, without a warning.
9. (M12, MUST) A run offset that is set and is not a number, or is below 0, MUST fail the run.
10. (M12, MUST) An n of 0 or below MUST fail the run.
11. (M13, MAY) A diagnostic build's `versionName` is `‹run date›.n-diagnostic`. The tag is `v‹versionName›` for a
    release (`v2026.12.22.7`) and `diagnostic-‹run date›.n` for a diagnostic build (`diagnostic-2026.12.22.8`).
12. *Proposal (T3):* a re-run of a run gets the same `versionCode`, `versionName` and tag as the run's first attempt,
    also on a later day, as long as `PLAY_VERSION_CODE_OFFSET` and `VERSION_RUN_OFFSET` are unchanged.
13. *Proposal:* every failure of this requirement happens before anything is built, and its message names the
    variable or the value that failed.

### Requirement 3: No second release with one name (M5)

1. (M5, MAY) Before the build, the run fails when a tag with the computed name already exists. That check needs only
   read access.
2. *Proposal (T7):* the final job fails, without creating anything, when a release (published or draft) with the
   computed tag name already exists, and names it.

### Requirement 4: Build and signing

1. *Proposal (T8):* the bundle is built, checked and signed as `play-release-build` specifies (its M5, M7, M14–M17
   and requirements 3 and 4): Gradle never gets the upload key, only the job `sign` references the environment and
   its secrets, and `sign` starts only after the environment's required reviewer approves it.
2. (M3, MAY) The environment lets only runs on `main` and `diagnostic/*` use it, instead of the tags `v*` and
   `diagnostic-*`.
3. *Proposal (T1):* every job builds, signs and targets the commit the run started on, even when the branch moves
   during the run.

### Requirement 5: The draft release (M6–M8)

1. (M6, MAY) One final job after `sign`, the only one with `contents: write` and without build code, creates the
   draft: its tag name is the computed tag, its target the run's exact commit, its text names the run, the
   `versionCode` and the signed bundle's SHA-256, and the signed bundle is attached.
2. (M7, MAY) The run's summary links to the draft. The maintainer publishes it without changing any field, which
   creates the tag, and uploads the attached bundle to Google Play.
3. (M8, MAY) Release assets are public; the published release with the signed bundle is the lasting record.
4. *Proposal (T7):* a diagnostic build's draft is marked as a pre-release, so it never becomes the repository's
   *Latest* release.

### Requirement 6: Workflow rules

1. *Proposal:* the workflow keeps the rules of `keltkey-workflows.md` and of `play-release-build` M6: `permissions: {}`
   at the top and the least permissions per job, every `uses:` pinned to a full commit SHA with a version comment
   (apart from `$/.github/actions/sign-bundle`), no `${{` in a `run:`, at most 5 lines per inline script, a
   `timeout-minutes` on every job, and the workflow's scripts in `.github/workflows/prepare-play/` with their tests in
   their own jobs of `tests.yml`.

### Requirement 7: Tests

1. `version.py`'s own tests cover every rule of M9–M14, each failure case included (design §12.1). They run locally
   and in the job `play-version` of `tests.yml`.
2. *Proposal:* the bundle check's test runs from its new folder in the job `play-bundle-check`.

### Requirement 8: Documentation

1. *Proposal:* `TECHNICAL.md` (*Release procedure (Google Play)* with *One-time setup*, *Each release or diagnostic
   build*, *When a run fails* and *The first upload*, the build table and the paragraph on release builds under
   *Dev and release builds*, the row *release* of the signing table, the CI and
   `tests.yml` paragraphs, the *Release check* sentence and the *Specs* table), `TESTS.md`, `FORKING.md` and
   `.env.example` describe the new workflow (design §9). The settings the coding agent cannot change are written as
   the maintainer's steps.
2. *Proposal:* `README.md` does not change: it names no release workflow and directs users to Google Play only
   (design §9.5).

### Requirement 9: Spec

1. The decision log names every decision of `play-release-build` that this spec revises. No other spec changes.

## Non-functional requirements

1. **Separation (proposal).** Gradle, its plugins and dependencies and the repository checkout never run in the job
   that holds the upload key, and none of them runs in the job that can write to the repository.
2. **Unique numbers (proposal).** Two runs never get the same `versionCode`, as long as the code offset is never
   lowered.

## Acceptance criteria

1. `python3 .github/workflows/prepare-play/version-test.py` passes locally and covers each case of design §12.1.
2. `.github/workflows/prepare-play/check-bundle-test.sh` and `node --test
   .github/actions/sign-bundle/sign-bundle.test.mjs` pass locally.
3. `actionlint -ignore 'specifying action "\$/\.github/actions/sign-bundle" in invalid format'
   .github/workflows/prepare-play.yml .github/workflows/tests.yml` (actionlint 1.7.7 or later, if available) reports
   nothing, and the static check of design §12.2 passes.
4. `.github/workflows/play-release.yml` and `.github/workflows/play-release/` no longer exist. Outside
   `.kiro/specs/play-release-build/` and this spec, only the notes of design §9.3 in `TESTS.md`, and a note in
   `TECHNICAL.md` if open point 3.7 asks for one, name `play-release.yml` or `.github/workflows/play-release/`.
5. On the pull request, `tests` of `tests.yml` passes with `play-version`, `play-bundle-check` and `sign-bundle` run
   and passed (check 432).
6. `git diff main --stat` lists only the files of design §2. No file under `app/`, `buildSrc/` or `gradle/` and no
   Gradle file changes, so the Gradle gate is not needed.
7. After the merge and the maintainer's settings, checks 433–440 (design §13) pass.

## Out of scope

- An automatic upload to Google Play.
- Changes to the rulesets `release tags`, `diagnostic branches` and `approval`.
- Changes to Gradle, the app and the bundle check's logic.

## Open points for the maintainer

The spec does not decide these. Each needs the maintainer's answer before the task named with it.

### 1. The order of the switch-over (task 10, the pull request body)

The settings are the environment's deployment branches (`main` and `diagnostic/*` instead of the tags `v*` and
`diagnostic-*`), `PLAY_VERSION_CODE_OFFSET` (upstream 10000) and, if wanted, `VERSION_RUN_OFFSET`. Only the
maintainer can change them.

- **(a) Settings before the merge.** The variables do no harm before the merge: no workflow on `main` reads them. The
  environment's new rules, though, stop `play-release.yml` at once: a GitHub release published before the merge
  still starts it (from the tagged commit, which has the old file), its `version` and `build` pass, and its `sign`
  is refused because a tag is no longer an allowed ref. Nothing is signed; the GitHub release stays published, with a
  tag in the old form. Between the change and the merge, no Play build is possible.
- **(b) Settings after the merge.** While the environment still allows only the tags, every `prepare-play` run is
  refused at `sign`; it uses up a run number and creates no draft. When the environment is changed before
  `PLAY_VERSION_CODE_OFFSET` is set, a run gets the code offset 0, so its `versionCode` is the run number (1, 2, …),
  below the 10000 already in Play: Play refuses that bundle, and its draft must be deleted, not published. Between
  the merge and the change of the environment, a GitHub release published on a commit from before the merge still
  starts `play-release.yml` with the old rules and is signed after approval.
- **(c) Mixed:** the variables before the merge, the environment's rules right after it. No window in which a run
  gets a wrong `versionCode`; the old workflow keeps working until the merge and the new one works once the rules are
  changed.

In every option, a GitHub release published after the merge on a commit that has `prepare-play.yml` starts no run of
`play-release.yml`, because that commit no longer has the file. That includes the publishing of a draft that
`prepare-play` created. A GitHub release published on an older commit, with an old-form tag such as `v0.2.0`, still
starts `play-release.yml` from that commit; with the environment's new rules its `sign` is refused. Old-form tags need
the maintainer's bypass of `release tags`, so only a maintainer can start such a run.

### 2. How the change is checked before and after the merge (tasks 9, 11 and 12)

GitHub lists a `workflow_dispatch` workflow, and lets anyone start it, only once its file is on the default branch.
Before the merge, `prepare-play` cannot run in this repository.

- **(a) Only offline checks before the merge** (the unit tests, `actionlint`, the static check, and the pull
  request's `tests`). The first real run is the maintainer's, after the merge and the settings. A failure of a fact
  of design §14 shows only then, and a fix needs another pull request.
- **(b) A trial in a scratch repository or fork before the merge**, with a throwaway RSA upload key, its own
  environment and rulesets: the whole run, the draft and the publishing can be tried without touching upstream's
  counter, variables or Play. It costs the maintainer the setup of that repository; the coding agent cannot create
  it with its role.
- **(c) A first trial run after the merge on a branch `diagnostic/‹topic›`**, whose draft the maintainer deletes
  instead of publishing. It uses up one run number (harmless: the numbers only need to grow) and needs the
  maintainer for the approval. Its bundle need not go to Play.

### 3. Other points that change risk, behaviour or a decision

- **3.1 The strength of the decisions without a keyword.** M1–M3, M5–M9, M11, M13, M14 and the parts of M10 and M12
  without a keyword are recorded as MAY, as `keltkey-specs.md` says for a confirmed proposal. A MAY binds no later
  change. Options: keep them as MAY; or name the ones that are to be MUST (for example M5, the tag check, or M14, the
  limit).
- **3.2 Who can start a run (risk).** Today only a maintainer can start a Play build, because only the team
  `keltkey-maintainers` may create the tags. A `workflow_dispatch` run can be started by anyone with the role *Write*,
  the coding agent's account included. Such a run uses up a run number and waits at `sign` for the approval; it
  never gets the key without it. Options: (a) accept that, and the approval stays the gate; `TECHNICAL.md` says to
  approve only a run you started yourself (the run's page names who started it) (*proposal*); (b) let `version` fail
  unless the run was started by an account named in a repository variable; (c) another rule of the maintainer's.
- **3.3 The comparison before the approval.** `TECHNICAL.md` step 3 of *Each release or diagnostic build* tells the
  maintainer to open GitHub's comparison of `main` (or the diagnostic branch) with the tag before approving `sign`,
  because the old workflow came from the tagged commit, which could be anywhere. Now the run's commit is the tip of a
  protected branch at the start. Options: (a) drop the comparison (*proposal*); (b) keep a comparison of the branch
  with the run's commit (it shows the commits added to the branch after the start, not a foreign commit).
- **3.4 The run date of a re-run.** "The run's start date" can be read as the start of the run's first attempt or
  of the attempt that runs. Options: (a) the first attempt, so a re-run keeps the name and the tag; `version` needs
  the permission `actions: read` to read it (*proposal*, T3); (b) the attempt, read from the runner's clock, without
  that permission; a re-run of *all jobs* on a later day then gets another `versionName` with the same `versionCode`.
- **3.5 A re-run after the draft exists.** Options: (a) the final job fails and names the existing release; the
  maintainer deletes a draft by hand if a new one is wanted (*proposal*, T7); (b) the final job replaces an existing
  draft with the same tag name; that needs no manual step, but it deletes a release.
- **3.6 The label *Tag* in the summary of `sign`.** The action `.github/actions/sign-bundle` shows the run's ref under
  *Tag* (`play-release-build` requirement 4.7). With `prepare-play` that ref is `main` or `diagnostic/‹topic›`.
  Options: (a) leave the action's behaviour unchanged; the row then shows the branch under *Tag* (*proposal*); (b)
  change the label to *Branch*, a change of the action and its tests.
- **3.7 *The first upload* in `TECHNICAL.md`** (`play-release-build` M9, MUST). Upstream's first upload (`v0.0.1`,
  then `v0.1.0`) is done. Options: (a) rewrite the section for a new app id, such as a fork's, with `prepare-play`
  runs: the first run's bundle as the Play draft that yields the app signing fingerprints, the fingerprint pull
  request, then a second run (*proposal*); (b) keep the section as the record of upstream's first upload and add a
  note that `play-release.yml` no longer exists; (c) remove it.
- **3.8 Diagnostic drafts as pre-releases** (T7). Options: (a) mark them as pre-releases, so *Latest* is always a
  release (*proposal*); (b) leave them as ordinary releases.
- **3.9 The documented assumption of `play-release-build` M4** (MUST: every release reaches Play before the next
  diagnostic build). With one counter, a later run always gets a higher `versionCode`, so the assumption becomes:
  bundles reach Play in run order. Options: (a) keep M4 with that wording (*proposal*); (b) revise it in another
  way.
- **3.10 A draft can be changed before it is published (risk).** Any account with *Write*, the coding agent's
  account included, can edit a draft release: its target commit, its text (the only place of the bundle's SHA-256)
  and its assets. Publishing an edited draft creates the tag on whatever commit the target names, and the release
  then records whatever bundle is attached. A swapped bundle must still be signed with the upload key for Play to
  accept it, for example one from another run. Options: (a) `release` also writes the bundle's SHA-256, its file name
  and the target commit into its job summary, which no account can edit, and `TECHNICAL.md` says to compare the
  published release's commit and the SHA-256 of the downloaded asset with the run's summary instead of the release
  text; (b) accept the risk as it is, together with 3.2, since only maintainers and trusted accounts hold *Write*;
  (c) another rule of the maintainer's, for example GitHub's immutable releases, which protect a release only after
  it is published.
