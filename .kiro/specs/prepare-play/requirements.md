# Requirements: prepare-play, the Google Play build started by hand

Related: [design](design.md) ("M*n*", "T*n*") · [tasks](tasks.md) · [spec conventions](../../steering/keltkey-specs.md) · [workflow rules](../../steering/keltkey-workflows.md) · [docs rules](../../steering/keltkey-docs.md) · [play-release-build design](../play-release-build/design.md)

## Introduction

Today the workflow `play-release.yml` (spec `play-release-build`) starts when a GitHub release is published. The
release's tag decides the build and its version, and the signed bundle is an artifact of the run. The maintainer
creates the GitHub release first and has to choose its tag by hand.

After this change the maintainer starts the workflow `prepare-play.yml` by hand on `main` (a release) or on a branch
`diagnostic/‹topic›` (a diagnostic build). The version comes from the workflow's run counter and two repository
variables, never from an input. The run builds and signs the bundle as today. Its summary names the run, the
commit, the version, the bundle's file name and SHA-256, and carries a prominent link to GitHub's pre-filled release
form. The maintainer publishes the release from that link, which creates the tag on the built commit, and uploads
the run's bundle artifact to Google Play. No job can write to the repository; the release references the source and
carries no bundle; release immutability keeps its tag on its commit.

The maintainer's decisions are M1–M22 and M8a in the [design's decision log](design.md#0-decision-log-authority),
with the strength given there. Everything else in this spec is a proposal (T1–T14 and the text marked *proposal*);
the maintainer has not confirmed it. The points this spec does not decide are listed under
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
- **Run date:** the date, in UTC, on which the run was created (`YYYY.MM.DD`); a re-run keeps it.
- **The link:** the "create release" link in the run's summary, to GitHub's form `releases/new`, pre-filled.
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
5. (M14, MUST) "A number" MUST be decimal digits only. A `versionCode` above Google Play's limit 2100000000 MUST
   fail the run.
6. (M11, MAY) A release's `versionName` is `‹run date›.n`, for example `2026.12.22.7`; the run date is the run's
   creation date in UTC, so a re-run keeps it.
7. (M12, MAY) n is the run number minus the run offset, a repository variable, so a fork does not receive the
   maintainer's offset.
8. (M12, MUST) An absent run offset MUST count as 0, without a warning.
9. (M12, MUST) A run offset that is set and is not a number, or is below 0, MUST fail the run.
10. (M12, MUST) An n of 0 or below MUST fail the run.
11. (M13, MAY) A diagnostic build's `versionName` is `‹run date›.n-diagnostic`. The tag is `v‹versionName›` for a
    release (`v2026.12.22.7`) and `diagnostic-‹run date›.n` for a diagnostic build (`diagnostic-2026.12.22.8`).
12. (M8, M11, MAY) A re-run gives the same `versionCode` and `versionName`; after the release was published, the
    tag check (R3.1) refuses it. A re-run is not a documented path: `TECHNICAL.md` does not offer it.
    *Proposal (T3):* a re-run's numbers equal the first attempt's only while `PLAY_VERSION_CODE_OFFSET` and
    `VERSION_RUN_OFFSET` are unchanged.
13. *Proposal:* every failure of this requirement happens before anything is built, and its message names the
    variable or the value that failed.

### Requirement 3: No second release with one name (M5)

1. (M5, MUST) Before the build, the run MUST fail when a tag with the computed name already exists. That check needs
   only read access.

### Requirement 4: Build and signing

1. *Proposal (T8):* the bundle is built, checked and signed as `play-release-build` specifies (its M5, M7, M14–M17
   and requirements 3 and 4): Gradle never gets the upload key, only the job `sign` references the environment and
   its secrets, and `sign` starts only after the environment's required reviewer approves it.
2. (M3, MUST) The environment MUST let only runs on `main` and `diagnostic/*` use it, instead of the tags `v*` and
   `diagnostic-*`.
3. *Proposal (T1):* every job builds, signs and links the commit the run started on, even when the branch moves
   during the run.
4. (M15, MAY) The row of the signing action's summary labelled *Tag* is renamed, because the run's ref is now a
   branch. *Proposal (T14):* the new label is *Branch*.

### Requirement 5: The summary, the link and the release (M6–M8a, M21)

1. (M6, MUST) The workflow MUST stay read-only: no job has write access to the repository, and the run creates no
   draft release; `play-release-build` M20 stays unchanged. (M11, MAY) The job `version` may get the read-only permission `actions: read` to read the
   run's creation date; M20 counts as unchanged, because no job writes. This design gives it that permission.
2. (M7, MUST) The run's summary MUST name the run, the built commit, the `versionName`, the `versionCode`, the
   bundle's file name and its SHA-256.
3. (M7, MUST) The run's summary MUST carry a prominent "create release" link to GitHub's form `releases/new`,
   pre-filled with the tag, the exact built commit as target, and the title.
4. (M7, MAY) The release created through the link references the source code only and carries no bundle; it need not
   name the bundle's file name or SHA-256. The maintainer publishes it from the link, which creates the tag, and
   uploads the run's bundle artifact to Play.
5. (M8, MAY) A bundle needed after the artifact's retention, or after the run was deleted, may be recreated by a new
   run of the same commit, with new version numbers. A release's exact bundle cannot be rebuilt once `main` has
   moved on; `TECHNICAL.md` says so. A diagnostic build of an older release is made from a branch `diagnostic/‹topic›`
   created from that release's commit. Only releases built with `prepare-play` count as older releases; such a branch
   needs no pull request. Releases from before `prepare-play` (`v0.0.1`, `v0.1.0`) are not supported for diagnostic
   builds.
6. (M8a, MUST) GitHub's release immutability MUST be on for the repository before the first release under
   `prepare-play`; `TECHNICAL.md` *One-time setup* names it.
7. (M21, MAY) The link of a diagnostic build presets *Set as a pre-release*, so *Latest* is always a release, and
   every link fills a short release text naming the run, the branch, the commit and the version.
8. (M21, MUST) `TECHNICAL.md` MUST state that a diagnostic release is marked as a pre-release only so that it is
   never *Latest*, and that it is not a pre-release in the usual sense (a build before a release).
9. *Proposal (T7):* the run shows no link unless the signed artifact holds exactly one bundle.

### Requirement 6: Workflow rules

1. *Proposal:* the workflow keeps the rules of `keltkey-workflows.md` and of `play-release-build` M6: `permissions: {}`
   at the top and the least permissions per job, every `uses:` pinned to a full commit SHA with a version comment
   (apart from `$/.github/actions/sign-bundle`), no `${{` in a `run:`, at most 5 lines per inline script, a
   `timeout-minutes` on every job, and the workflow's scripts in `.github/workflows/prepare-play/` with their tests in
   their own jobs of `tests.yml`.

### Requirement 7: Tests

1. *Proposal:* `version.py`'s own tests cover every rule of M9–M14, each failure case included, and the link of M7
   (design §12.1). They run locally and in the job `play-version` of `tests.yml`.
2. *Proposal:* the bundle check's test runs from its new folder in the job `play-bundle-check`.
3. *Proposal:* the signing action's test checks the renamed label of M15 (design §7), in the job `sign-bundle`.

### Requirement 8: Documentation

1. *Proposal:* `TECHNICAL.md` (*Release procedure (Google Play)* with *One-time setup*, *Each release or diagnostic
   build*, *When a run fails* and *The first upload*, the build table and the paragraph on release builds under
   *Dev and release builds*, the row *release* of the signing table, the CI and `tests.yml` paragraphs, the *Release
   check* sentence and the *Specs* table), `TESTS.md`, `FORKING.md` and `.env.example` describe the new workflow
   (design §9). The settings the coding agent cannot change are written as the maintainer's steps.
2. *Proposal:* `README.md` does not change: it names no release workflow and directs users to Google Play only
   (design §9.5).
3. (M18, MAY) Anyone with the role *Write* can start a run, and the approval of `sign` stays the gate. `TECHNICAL.md`
   says to approve only a run the maintainer started himself.
4. (M19, MAY) `TECHNICAL.md` drops the comparison of the branch with the tag before the approval.
5. (M20, MAY) `TECHNICAL.md` *The first upload* describes the first upload for a new app id (for example a fork's)
   with `prepare-play` runs.
6. (M22, MUST, as `play-release-build` M4) `TECHNICAL.md` states the assumption that bundles reach Play in run order.

### Requirement 10: Switch-over and checks (M16, M17)

1. (M16, MAY) The maintainer sets the repository variables before the merge and changes the environment's deployment
   branches right after it. The pull request body lists the settings in that order.
2. (M17, MAY) Before the merge, the change is checked offline only: the unit tests, `actionlint`, the static checks
   and the pull request's `tests`. After the merge and the settings, one trial run on a branch `diagnostic/‹topic›`,
   whose link the maintainer opens to check the form, without publishing.

### Requirement 9: Spec

1. (play-release-build M10, M11; keltkey-specs.md) The decision log names every decision of `play-release-build`
   that this spec revises. No other spec changes.

## Non-functional requirements

1. **Separation (proposal).** Gradle, its plugins and dependencies and the repository checkout never run in the job
   that holds the upload key. No job can write to the repository (M6).
2. **Unique numbers (proposal).** Two runs never get the same `versionCode`, as long as the code offset is never
   lowered.

## Acceptance criteria

1. `python3 .github/workflows/prepare-play/version-test.py` passes locally and covers each case of design §12.1.
2. `.github/workflows/prepare-play/check-bundle-test.sh` and `node --test
   .github/actions/sign-bundle/sign-bundle.test.mjs` pass locally; the latter expects the row *Branch* (M15).
3. `actionlint -ignore 'specifying action "\$/\.github/actions/sign-bundle" in invalid format'
   .github/workflows/prepare-play.yml .github/workflows/tests.yml` (actionlint 1.7.7 or later, if available) reports
   nothing, and the static checks of design §12.2 pass, among them: no permission in `prepare-play.yml` is `write`.
4. `.github/workflows/play-release.yml` and `.github/workflows/play-release/` no longer exist. Outside
   `.kiro/specs/play-release-build/` and this spec, only the notes of design §9.3 in `TESTS.md` name
   `play-release.yml` or `.github/workflows/play-release/`.
5. On the pull request, `tests` of `tests.yml` passes with `play-version`, `play-bundle-check` and `sign-bundle` run
   and passed (check 432).
6. `git diff main --stat` lists only the files of design §2. No file under `app/`, `buildSrc/` or `gradle/` and no
   Gradle file changes, so the Gradle gate is not needed.
7. After the merge and the maintainer's settings, checks 433–441 (design §13) pass, in the order of design §13
   (M17).
8. `TECHNICAL.md` contains the statement of M21 on diagnostic releases (R5.8), the approval rule of M18 and the
   assumption of M22, and no comparison step before the approval (M19).

## Out of scope

- An automatic upload to Google Play.
- A bundle attached to a GitHub release.
- Changes to the rulesets `release tags`, `diagnostic branches` and `approval`.
- Changes to Gradle, the app and the bundle check's logic.

## Open points for the maintainer

The spec does not decide this point. It needs the maintainer's answer before tasks 8 and 10.

### 1. A Play build through `play-release.yml` before the switch-over is complete

`PLAY_VERSION_CODE_OFFSET` 10000 (M10) rests on `v0.1.0`'s `versionCode` 10000 being the highest in Play. Until the
environment's deployment branches change, right after the merge (M16), a GitHub release published with an old-form
tag still starts `play-release.yml` from its commit and is signed after the approval. Only a maintainer can create
such a tag (the ruleset `release tags`). A `v0.2.0` gets `versionCode` 20000, a `diagnostic-1` 10001. Once such a
bundle is in Play, Play refuses every `prepare-play` bundle whose `versionCode` is not above it; with the offset 10000
that is the first 10000 runs after `v0.2.0`, or the first run after `diagnostic-1`. After the environment change, the
`sign` of such a run is refused and nothing reaches Play.

- **(a) No rule.** The spec and `TECHNICAL.md` stay as they are; the maintainer simply publishes no old-form release.
- **(b) A note.** The pull request body and `TECHNICAL.md` *One-time setup* say: publish no GitHub release while the
  switch-over is in progress; if a bundle built by `play-release.yml` after `v0.1.0` reached Play, set
  `PLAY_VERSION_CODE_OFFSET` to its `versionCode` before the next `prepare-play` run. One note more; no decision
  changes.
- **(c) The environment's deployment branches before the merge too** (a change of M16): no old-form run can be signed
  after that, but no Play build at all is possible until the merge, and a `prepare-play` run is not yet possible
  either.
