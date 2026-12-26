# Requirements: cloud-hsm-cleanup, the Cloud HSM key as the only Play upload key

Related: [design](design.md) ("M*n*", "T*n*") · [tasks](tasks.md) · [spec conventions](../../steering/keltkey-specs.md) · [workflow rules](../../steering/keltkey-workflows.md) · [docs rules](../../steering/keltkey-docs.md) · [cloud-hsm-signing design](../cloud-hsm-signing/design.md) · [prepare-play design](../prepare-play/design.md) · [play-release-build design](../play-release-build/design.md)

## Introduction

Google Play's upload key is being reset to the certificate of the Cloud HSM key (spec `cloud-hsm-signing`). The
reset was requested on 2026-12-26; Play accepts uploads signed with the HSM key from 2026-12-28 07:45 UTC, and the
upload keystore can no longer be used for uploads. Two Play workflows are in the repository today:
`prepare-play.yml`, which signs with the keystore in three secrets of the environment `google-play`, and
`prepare-play-hsm.yml`, which signs with the HSM key.

After this change `prepare-play-hsm` is the only Play workflow. The keystore path, its secrets and its tests are
gone. The HSM workflow keeps its name and its HSM names. Its four settings are repository variables instead of
variables of the environment. It no longer reads the old workflow's runs. The documentation describes the HSM path
only and records the checks of the switch-over.

The maintainer's decisions are M1–M8 in the [design's decision log](design.md#0-decision-log-authority), with the
strength given there. Everything else in this spec is a proposal (T1–T9 and the text marked *proposal*); the
maintainer has not confirmed it. One point awaits the maintainer's answer at the approval of this spec: T1 (whether
the texts of the HSM workflow, its action and the action's test call the four settings repository variables and name
the reason *Other*). The comment on line 1 of `infra/play-signing/outputs.tf` stays as it is, because
`infra/play-signing/` stays unchanged.

## Glossary

- **The HSM workflow:** `.github/workflows/prepare-play-hsm.yml`, with `.github/workflows/prepare-play-hsm/` and the
  action `.github/actions/sign-bundle-hsm/`.
- **The keystore path:** `.github/workflows/prepare-play.yml`, `.github/workflows/prepare-play/`, the action
  `.github/actions/sign-bundle/`, and the environment's secrets `PLAY_UPLOAD_KEYSTORE_BASE64`,
  `PLAY_UPLOAD_KEYSTORE_PASSWORD` and `PLAY_UPLOAD_KEY_ALIAS`.
- **The four HSM settings:** `PLAY_UPLOAD_HSM_PROVIDER`, `PLAY_UPLOAD_HSM_KEY_RING`, `PLAY_UPLOAD_HSM_KEY` and
  `PLAY_UPLOAD_HSM_CERTIFICATE`.
- **The environment:** the GitHub environment `google-play`.
- **Run base:** the repository variable `PLAY_UPLOAD_HSM_RUN_BASE`.
- **The configuration:** the OpenTofu/Terraform configuration in `infra/play-signing/`.

## Requirements

Each line names its decision and the decision's strength. A MAY line says what this design does; it is never
enforced.

### Requirement 1: The keystore path is gone

1. (M1, MAY) The repository holds no workflow, script, action or test that signs with the upload keystore:
   `prepare-play.yml`, `.github/workflows/prepare-play/` and `.github/actions/sign-bundle/` do not exist, and
   `tests.yml` runs no test of them.
2. (M2, MAY) The environment holds none of the three keystore secrets. The maintainer deletes them.
3. (M6, MAY) The old upload keystore (`.p12`) and its copies outside GitHub are deleted, if at all, only after the
   first release with the HSM key (check 452). *Proposal (T5):* `TECHNICAL.md` says so.

### Requirement 2: The HSM workflow keeps its names

1. (M3, MAY) The HSM workflow keeps the name `prepare-play-hsm.yml`, and all HSM names stay: the folder
   `.github/workflows/prepare-play-hsm/`, the action `sign-bundle-hsm`, the variables `PLAY_UPLOAD_HSM_*` and the
   input *certificate*.
2. (M3, MAY) The Workload Identity provider's attribute condition does not change, and the configuration needs no
   change and no `apply`. `infra/play-signing/` stays unchanged.
3. (M3, MAY) The HSM workflow's run counter continues (GitHub ties it to the file path), and with the run base 10 no
   `versionCode` and no tag repeats one of either workflow's earlier runs.

### Requirement 3: The settings are repository variables

1. (M4, MAY) The four HSM settings are repository variables, like `PLAY_UPLOAD_HSM_RUN_BASE`,
   `PLAY_VERSION_CODE_OFFSET` and `VERSION_RUN_OFFSET`. Their names stay. The maintainer moves the values himself.
2. (M4, MAY) The environment keeps its protection (required reviewer, deployment branches `main` and
   `diagnostic/*`), and the job `sign` keeps running in it, so only that job, after the approval, can obtain the
   credentials (cloud-hsm-signing M3, MUST, unchanged).
3. (M4, MAY) The documentation (`TECHNICAL.md`'s table of settings and its one-time setup, `FORKING.md`) and every
   static check or test that assumes environment variables follow. The documentation gives an order of the move in
   which no run is without the values, and says that in a job with an environment, an environment variable
   overrides a repository variable of the same name.
4. *Proposal (T1), awaiting the maintainer's answer:* every message, input description and summary of the HSM workflow and its action that calls one
   of the four HSM settings a variable of the environment calls it a repository variable. Texts about the
   environment as the protected environment of the job `sign` stay.

### Requirement 4: Versions

1. (M5, MAY) The job `version` of the HSM workflow no longer reads the runs of `prepare-play.yml`, and no run fails
   because of them.
2. (M5, MAY) The run base stays and is still added to the run number:
   `versionCode` = `PLAY_VERSION_CODE_OFFSET` + run base + run number, n = run base + run number − `VERSION_RUN_OFFSET`.
3. (M5, MAY) The run base's documentation says only what it does and that it must never be lowered.
4. (M5, MAY) `version.py`, its test and every text that names `prepare-play.yml` or "the old workflow" follow.
   Whether `version` keeps `actions: read` follows from what else uses it (*proposal (T2):* it keeps it for the run's
   creation time).

### Requirement 5: Documentation

1. (M7, MAY) `TECHNICAL.md` *Release procedure (Google Play)*, `FORKING.md` and the notes of `TESTS.md` describe
   `prepare-play-hsm` as the only Play workflow, without the changeover text.
2. (M8, MAY) `TECHNICAL.md` and `TESTS.md` name the reason of the upload key reset as *Other* ("Sonstiger"): Play
   offers only fixed reasons and no text field.
3. (M7, MAY) `TESTS.md` records checks 442–451 as in design §10, with 451 requested and active from
   2026-12-28 07:45 UTC; 452 stays open.
4. *Proposal (T6):* `TESTS.md` lists the checks of this change (design §10), the *Specs* table of `TECHNICAL.md`
   gets a row for this spec, and no text outside `.kiro/specs/` and the historical checks of `TESTS.md` names a file
   of the keystore path.

### Requirement 6: The maintainer's steps

1. (M2, M4, MAY) The maintainer creates the four repository variables, deletes the four environment variables and
   deletes the three keystore secrets. For upstream he stated on 2026-12-26 that the environment's variables and
   secrets are removed; the spec records these two steps as done for upstream, the repository variables are expected
   and check 455 shows them, and the documentation keeps the order of all three steps for forks and later readers.
2. *Proposal (T7):* after the merge, a trial run of `prepare-play-hsm` on a branch `diagnostic/‹topic›` shows the
   same certificate SHA-256 as check 446. The steps and the checks are listed in `TESTS.md` and in the pull request
   body, in the order of design §6.

## Non-functional requirements

1. **Unchanged security boundary.** cloud-hsm-signing M1, M3, M4 and M29 (MUST) and prepare-play M3, M5 and M6
   (MUST) hold unchanged for the HSM workflow; this change removes code and settings and changes texts only.
2. **Separation (play-release-build M5, MUST).** Gradle never runs in the job that can sign.

## Acceptance criteria

1. `.github/workflows/prepare-play.yml`, `.github/workflows/prepare-play/` and `.github/actions/sign-bundle/` do not
   exist (M1).
2. `tests.yml` and `changes.sh` have no job, output or block `play-version`, `play-bundle-check` or `sign-bundle`;
   the jobs `play-hsm-version`, `play-hsm-bundle-check`, `sign-bundle-hsm` and `play-signing-infra` are unchanged
   apart from comments (M1).
3. `git diff 03a719a -- infra/` is empty (M3).
4. `git diff 03a719a -- .github/workflows/prepare-play-hsm.yml` changes comments and the one error message of the
   step *Check the HSM settings* only; the step names, jobs, permissions, `if`s, `uses:` and inputs are unchanged
   (M3, M4, T1).
5. `python3 .github/workflows/prepare-play-hsm/version-test.py` passes; `version.py` contains no
   `actions/workflows` request and no `prepare-play.yml`, and its test has no case for the old runs (M5).
6. `node --test .github/actions/sign-bundle-hsm/sign-bundle-hsm.test.mjs` and
   `.github/workflows/prepare-play-hsm/check-bundle-test.sh` pass.
7. `git grep -n -E 'PLAY_UPLOAD_KEYSTORE|PLAY_UPLOAD_KEY_ALIAS' -- ':!.kiro/specs'` finds nothing (M1, M2).
8. `git grep -n -E 'prepare-play\.yml|workflows/prepare-play/|actions/sign-bundle/|sign-bundle\.(mjs|test)' --
   ':!.kiro/specs' ':!TESTS.md'` finds nothing; `TESTS.md` names these files only in checks 392–439 and in notes
   that say they were removed in `cloud-hsm-cleanup` (M1, M5, M7).
9. `git grep -n -E 'PLAY_UPLOAD_HSM_[A-Z_]+ of the environment|variable of the environment|migration to HSM' --
   ':!.kiro/specs'` finds nothing (M4, M8, T1).
10. `TECHNICAL.md` has no subsection *Changeover*, still has the subsection *Signing with the Cloud HSM key* (named by
    the action's messages and the configuration's postcondition), and its table of settings lists the four HSM
    settings and the run base as repository variables (M4, M7).
11. `actionlint` (if available) reports nothing new for `prepare-play-hsm.yml` and `tests.yml`, and the static checks
    of design §9.2 pass.
12. The Gradle gate `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug` (with `APPLICATION_ID`
    unset) passes.
13. `git diff 03a719a --stat` lists only the files of design §2.
14. On the pull request, `tests` of `tests.yml` passes (check 453); after the merge, checks 454 and 455 pass.

## Out of scope

- Any change of the configuration, of the provider's attribute condition, or an `apply`.
- A rename of the HSM workflow, its folder, its action, its input or its variables.
- Changes to Gradle, the app, the rulesets and the environment's protection rules.
- Changing GitHub settings, variables or secrets, or starting runs against the HSM: these are the maintainer's steps.
