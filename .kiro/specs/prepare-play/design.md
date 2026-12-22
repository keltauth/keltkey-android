# KeltKey — Design: prepare-play, the Google Play build started by hand

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [open points](requirements.md#open-points-for-the-maintainer) · [spec conventions](../../steering/keltkey-specs.md) · [workflow rules](../../steering/keltkey-workflows.md) · [docs rules](../../steering/keltkey-docs.md) · [play-release-build design](../play-release-build/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M15** and **M8a** (the numbers of the maintainer's
list) and **M16–M22** (the maintainer's answers on the switch-over, the checks and the documentation), its proposals
(technical decisions the maintainer has not confirmed) **T1–T14**. Decisions of earlier specs
are always qualified with their spec folder name. In the workflow, the scripts and the comments of this change, the
first citation in a comment is qualified (`prepare-play M9`), and so is any citation of this spec that follows a
citation of another spec in the same comment.

## 0. Decision log (authority)

### Maintainer decisions

A MAY is a decision the maintainer confirmed without a keyword; this design follows it, and it binds no later change.
A MUST or MUST NOT is checked strictly. The maintainer gave M3, M5, M6 and M14 the strength MUST.

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MAY | **The workflow `play-release` becomes `prepare-play`** (`.github/workflows/prepare-play.yml`), started by hand (`workflow_dispatch`) on a branch. | **play-release-build M1** (only when a GitHub release is published, no manual trigger); **play-release-build M6 and T8**, as far as the scripts lie in `.github/workflows/play-release/`: they move with the renamed workflow (keltkey-workflows.md) |
| M2 | MAY | **The kind of build follows the branch:** `main` gives a release (`LOGGING=off`), `diagnostic/*` a diagnostic build (`LOGGING=on`). | **play-release-build M2**, as far as the tag `vX.Y.Z` decides a release and the workflow checks that its commit is on `main`; **play-release-build M3**, as far as the tag `diagnostic-N` decides a diagnostic build of any commit on any branch |
| M3 | MUST | **The environment `google-play` MUST be bound to the branches `main` and `diagnostic/*`** instead of the tags `v*` and `diagnostic-*`. | **play-release-build M6**, as far as the deployment is restricted to the tags; **play-release-build M12**, as far as the one-time setup creates the environment with tag rules |
| M4 | MUST NOT | **The version is an input of the run.** | — |
| M5 | MUST | **Before the build, the run MUST fail if a tag for the computed name already exists** (read access only). | — |
| M6 | MUST | **No draft release and no job with write access:** the workflow stays read-only, so play-release-build M20 ("no job can write to the repository") stays unchanged. | — |
| M7 | MUST for the summary's content and the link; MAY for the rest | **The run's summary MUST name the run, the built commit, the `versionName`, the `versionCode`, the bundle's file name and its SHA-256, and MUST carry a prominent, pre-filled "create release" link** (GitHub's form `releases/new` with `tag`, `target` = the exact built commit, and `title`). The release created through the link does not need to name the bundle's file name or SHA-256; it references the source code only and carries no bundle. The maintainer publishes the release from the link, which creates the tag, and uploads the run's bundle artifact to Play. | **play-release-build M12**, as far as each release starts with a GitHub release and its tag chosen by hand |
| M8 | MAY | **A bundle after the artifact's retention, or after the run was deleted, MAY be recreated by a new run of the same commit, with new version numbers.** A re-run is not a documented path; `TECHNICAL.md` does not offer it. GitHub cannot switch re-runs off; a re-run produces the same `versionCode` and `versionName` (M11), and after the release was published the tag check (M5) refuses it. The maintainer accepts that a release's exact bundle cannot be rebuilt once `main` has moved on; a diagnostic build of an older release is made from a `diagnostic/*` branch created from that release's commit. Only releases built with `prepare-play` count as older releases: their commits hold `prepare-play.yml` and no `play-release.yml`, so such a branch needs no pull request. Releases from before `prepare-play` (`v0.0.1`, `v0.1.0`) are not supported for diagnostic builds. | — |
| M8a | MUST | **GitHub's release immutability MUST be on for the repository before the first release under `prepare-play`** (*Settings › General › Releases*); `TECHNICAL.md` *One-time setup* names it. The maintainer turned it on on 2026-12-22; `v0.0.1` and `v0.1.0`, published before, stay mutable. | — |
| M9 | MAY | **`versionCode` = code offset + the run number.** It never uses the run offset. Releases and diagnostic builds share the run counter. | **play-release-build M2**, as far as `versionCode` is `(X·10000 + Y·100 + Z)·100`; **play-release-build M3**, as far as a diagnostic build's `versionCode` is the base release's + n; **play-release-build M18** (no longer applies: no version is chosen by hand) |
| M10 | MAY; MUST where stated | **The code offset is the repository variable `PLAY_VERSION_CODE_OFFSET`** (Play-specific in its name; upstream 10000, the `versionCode` of `v0.1.0`). It MUST count as 0 if absent, without a warning. It MUST fail the run if set and not a number, or below 0. The run MUST fail if the resulting `versionCode` is 0 or negative. | — |
| M11 | MAY | **A release's `versionName` is `YYYY.MM.DD.n`;** the date is the run's creation date in UTC, so a re-run keeps it; the job `version` MAY get the read-only permission `actions: read` to read it, and play-release-build M20 counts as unchanged because no job writes. | **play-release-build M2**, as far as the `versionName` is `X.Y.Z` |
| M12 | MAY; MUST where stated | **n = the run number − `VERSION_RUN_OFFSET`,** a repository variable, not in code, so forks do not receive the maintainer's offset. `VERSION_RUN_OFFSET` MUST count as 0 if absent, without a warning. It MUST fail the run if set and not a number, or below 0. The run MUST fail if n is 0 or negative. | — |
| M13 | MAY | **A diagnostic build's `versionName` is `YYYY.MM.DD.n-diagnostic`;** the tags are `v‹versionName›` for releases and `diagnostic-‹YYYY.MM.DD.n›` for diagnostic builds, so the tag patterns `v*` and `diagnostic-*` stay. | **play-release-build M2** and **M3**, as far as the tags are `vX.Y.Z` and `diagnostic-N` and the `versionName` of a diagnostic build is `diagnostic-N` |
| M14 | MUST | **"A number" MUST mean decimal digits only;** the run MUST fail if the resulting `versionCode` is above Play's limit 2100000000. | — |
| M15 | MAY | **The signing action's summary row labelled *Tag* is renamed** (for example to *Ref* or *Branch*), because the run's ref is now a branch. | **play-release-build requirement 4.7**, as far as the summary of `sign` shows "the tag"; **play-release-build design §8.6**, as far as its row is labelled *Tag* |
| M16 | MAY | **The switch-over:** the maintainer sets the repository variables before the merge and changes the environment's deployment branches right after it. | — |
| M17 | MAY | **The checks:** before the merge, offline checks only (the unit tests, `actionlint`, the static checks and the pull request's `tests`); after the merge and the settings, one trial run on a branch `diagnostic/‹topic›`, whose link the maintainer opens to check the form, without publishing. | — |
| M18 | MAY | **Anyone with the role *Write* can start a run, and the approval of `sign` stays the gate.** `TECHNICAL.md` says to approve only a run the maintainer started himself. | — |
| M19 | MAY | **No comparison before the approval:** the step of `TECHNICAL.md` that opens GitHub's comparison of the branch with the tag before `sign` is approved is dropped. | — |
| M20 | MAY | **`TECHNICAL.md` *The first upload* is rewritten for a new app id** (for example a fork's) with `prepare-play` runs. | **play-release-build M9**, as far as the section describes upstream's throwaway draft `v0.0.1` and then `v0.1.0` |
| M21 | MAY; MUST where stated | **The link of a diagnostic build presets *Set as a pre-release*,** so *Latest* is always a release, and every link fills a short release text naming the run, the branch, the commit and the version. `TECHNICAL.md` MUST state that a diagnostic release is marked as a pre-release only so that it is never *Latest*, and that it is not a pre-release in the usual sense (a build before a release). The option was chosen for the maintainer at his request. | — |
| M22 | MUST, as play-release-build M4 | **play-release-build M4 (the documented assumption) stays, worded as "bundles reach Play in run order".** | **play-release-build M4**, as far as its wording "every release tag is uploaded to Google Play before the next diagnostic build" |

### Proposals (technical decisions, not confirmed by the maintainer)

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **Four jobs:** `version`, `build`, `sign` as today, and `release-link`, which writes the "create release" link. Every job works on the run's commit `GITHUB_SHA`, the branch's tip when the run started. | **play-release-build T1** (three jobs) | §4 |
| T2 | **`version.py` is rewritten** in `.github/workflows/prepare-play/`, Python 3.8+ with the standard library only. It reads the ref, the run number, the two variables, the run's creation time and whether the tag exists, and writes `version-code`, `version-name`, `logging`, `tag` and `release-form`. The scripts move with their workflow (keltkey-workflows.md): `check-bundle.sh` and its test move unchanged apart from comments. | **play-release-build T2** (the event payload and the releases list), **T4** (publish order) | §5, §7 |
| T3 | **The run date (M11) is read from the run's `created_at`** in the API, with the permission `actions: read` for `version` (M11). A re-run reads the variables again, so its numbers equal the first attempt's only while both variables are unchanged. | — (play-release-build M20 counts as unchanged, M11) | §3.3, §5.3 |
| T4 | **The tag check** asks `GET /repos/‹repository›/git/ref/tags/‹tag›`: 404 is free, 200 fails the run, anything else fails the run. | — | §5.3 |
| T5 | **The refs:** `refs/heads/main` is a release, `refs/heads/diagnostic/‹topic›` with a non-empty topic without `/` a diagnostic build (the pattern `diagnostic/*` of the environment and of the ruleset `diagnostic branches`); any other ref fails the run. The workflow has no input and no other trigger. | **play-release-build T3** (tag patterns), **T5** (main check) | §3, §5 |
| T6 | **The variables:** an empty value is absent (GitHub gives an unset variable as the empty string); otherwise the whole value must match `[0-9]+` (ASCII), leading zeros allowed; nothing is trimmed. | — | §3.2 |
| T7 | **The job `release-link`** has `permissions: {}`, no checkout and runs no repository code: the pinned `download-artifact`, `sha256sum` and Bash. It checks that the artifact holds exactly one bundle and writes to its job summary the link that `version` prepared (§5.6) and the table of M7 (run, commit, `versionName`, `versionCode`, file name, SHA-256). The link also carries a short `body` naming the run, the branch, the commit and the version (§5.6), and for a diagnostic build ticks *Set as a pre-release* (M21). | — | §6 |
| T8 | **`build` and `sign` are unchanged** apart from the bundle check's path and the comments; the artifacts keep their names and retention (`play-bundle-unsigned` 1 day, `reports-release`, `keltkey-play-‹versionName›` 30 days). The action `.github/actions/sign-bundle` changes only in its comments and in the label of M15 (T14). | — | §4, §7 |
| T9 | **Messages and summaries** as §5.4, §5.5 and §6. | — | §5, §6 |
| T10 | **Tests:** `version-test.py` (`unittest`) as §12.1 in the job `play-version`; `check-bundle-test.sh` in `play-bundle-check`, both from the new folder. | **play-release-build T13**, as far as the paths are under `play-release/` | §8, §12 |
| T11 | **Documentation** as §9, the failure guidance of §9.1 included. | **play-release-build T15**; **play-release-build M19** (with M8), as far as its guidance rests on tags chosen by hand and the counting of published GitHub releases | §9 |
| T12 | **Manual checks** are `TESTS.md` checks 432–441. | **play-release-build T17**, as far as checks 393–399 are the checks of the Play build | §13 |
| T13 | **Facts to verify:** §14. | **play-release-build T16** | §14 |
| T14 | **The label of M15 is *Branch*:** in `renderSummary` of `sign-bundle.mjs` the row reads `\| Branch \| ‹GITHUB_REF_NAME› at ‹sha7› \|`, and the field `tag` becomes `branch`. Only refs `main` and `diagnostic/*` reach `sign` (M3), so the value is always a branch. | **play-release-build design §8.6**, the row's label and field name | §7 |

### Decisions of `play-release-build` this spec revises

In this paragraph, a decision outside the parentheses is one of `play-release-build`, and a decision inside them is
one of this spec. Revised: M1, M2, M3, M12 and M18 (by M1–M3, M7, M9, M11 and M13), M4 in its wording (by M22), M6 (by
M3, and by M1 with keltkey-workflows.md for the scripts' folder), M9 (by M20), M19 (by M8 and T11), requirement 4.7
and design §8.6 (by M15 and T14), and the technical decisions T1–T5, T13, T15, T16 and T17 (by T1, T2, T5, T10–T13)
and T8 (by M1 with keltkey-workflows.md, for its path). Each row above names the part it revises. M5, M7, M8, M10, M11
and M13–M17 stay as they are. M20 stays unchanged (M6): `version` also gets `actions: read` (M11), its
`contents: read` now serves the checkout and the tag check, and the new job `release-link` has `permissions: {}`; by M6 and M11
none of this counts as a change.

## 1. Overview

```
maintainer: Actions › prepare-play › Run workflow, on main or diagnostic/‹topic›   (no input)
  │
  ▼  .github/workflows/prepare-play.yml, from the branch's tip (GITHUB_SHA)
version       checkout → version.py: ref → kind, LOGGING; run number + PLAY_VERSION_CODE_OFFSET → versionCode;
              run number − VERSION_RUN_OFFSET → n; run's created_at → date; name and tag; tag exists? → fail;
              the "create release" link
  │           outputs version-code, version-name, logging, tag, release-form; job summary
  ▼
build         as today: Gradle bundleRelease unsigned, check-bundle.sh, artifact play-bundle-unsigned
  │
  ▼  environment google-play (branches main, diagnostic/*): the maintainer approves
sign          as today: $/.github/actions/sign-bundle → artifact keltkey-play-‹versionName›
  │
  ▼
release-link  permissions {}, no checkout: download the signed bundle → exactly one? → SHA-256
              → summary: "Create the release ‹tag›" link; run, commit, versionName, versionCode, file name, SHA-256
  │
  ▼
maintainer: opens the link, Publish release (creates the tag at the run's commit), downloads the run's artifact,
            uploads the bundle to Play
```

The maintainer starts the run on a protected branch. The branch decides the kind, the run counter the version. The
run builds and signs as `play-release-build` does. A last job, without any permission, writes a link to GitHub's
pre-filled release form into the run's summary. The maintainer publishes the release from it, which creates the tag
on the run's commit, and uploads the run's signed bundle to Play. No job can write to the repository; the release
carries no bundle, and release immutability (M8a) keeps the published tag on its commit.

**Technology stack (locked).** GitHub Actions YAML; Python 3.8+ with the standard library only (`json`, `re`,
`datetime`, `traceback`, `urllib.request`, `urllib.parse`, `urllib.error`, `unittest`) for `version.py` and its
test; `sha256sum` and Bash for the job `release-link`; the existing Bash bundle check and the existing JavaScript
action for `build` and `sign`. Actions: `actions/checkout`, `actions/setup-java`, `android-actions/setup-android`,
`gradle/actions/setup-gradle`, `actions/upload-artifact` and `actions/download-artifact` at the SHAs of today's
`play-release.yml`. No new dependency of the build or of the app; no Gradle, `buildSrc` or app file changes.

## 2. Files

| File | Change |
|---|---|
| `.github/workflows/play-release.yml` | deleted |
| `.github/workflows/prepare-play.yml` | new (§4) |
| `.github/workflows/play-release/version.py` → `.github/workflows/prepare-play/version.py` | moved (`git mv`) and rewritten (§5) |
| `.github/workflows/play-release/version-test.py` → `.github/workflows/prepare-play/version-test.py` | moved and rewritten (§12.1) |
| `.github/workflows/play-release/check-bundle.sh`, `check-bundle-test.sh` → `.github/workflows/prepare-play/` | moved; comments and the usage line only (§7) |
| `.github/workflows/tests.yml`, `.github/workflows/tests/changes.sh` | paths and comments of `play-version` and `play-bundle-check`; the comment of `sign-bundle` (§8) |
| `.github/actions/sign-bundle/action.yml`, `sign-bundle.mjs`, `sign-bundle.test.mjs` | comments: `prepare-play.yml` instead of `play-release.yml`; the summary's row *Tag* becomes *Branch* and its test follows (M15, T14, §7) |
| `TECHNICAL.md`, `FORKING.md`, `TESTS.md`, `.env.example` | §9 |
| `.kiro/specs/prepare-play/` | this spec |

`version.py`, `version-test.py`, `check-bundle.sh` and `check-bundle-test.sh` keep mode `755`, the others `644`.
`README.md` does not change (§9.5). No spec under `.kiro/specs/` other than this one changes.

## 3. Versions (M2, M9–M14, T5, T6)

### 3.1 The rules

| Ref of the run | Kind | `LOGGING` | `versionName` | Tag |
|---|---|---|---|---|
| `refs/heads/main` | release | `off` | `‹date›.‹n›` | `v‹date›.‹n›` |
| `refs/heads/diagnostic/‹topic›` (topic non-empty, no `/`) | diagnostic build | `on` | `‹date›.‹n›-diagnostic` | `diagnostic-‹date›.‹n›` |
| anything else (another branch, `diagnostic/a/b`, a tag) | — | — | — | the run fails |

- `versionCode` = code offset + run number, for both kinds (M9).
- n = run number − run offset, written in decimal without leading zeros (M12).
- ‹date› is `YYYY.MM.DD` of the run's `created_at` in UTC, zero-padded (`2027.01.05`) (M11, T3).

Upstream with `PLAY_VERSION_CODE_OFFSET=10000` and `VERSION_RUN_OFFSET` unset:

| Run | Branch | Created (UTC) | `versionCode` | `versionName` | Tag |
|---|---|---|---|---|---|
| #1 | `main` | 2026-12-23 09:10 | 10001 | `2026.12.23.1` | `v2026.12.23.1` |
| #2 | `diagnostic/camera` | 2026-12-23 14:00 | 10002 | `2026.12.23.2-diagnostic` | `diagnostic-2026.12.23.2` |
| #3 | `main` | 2026-12-24 08:00 | 10003 | `2026.12.24.3` | `v2026.12.24.3` |

With `VERSION_RUN_OFFSET=712` (set when the run number is 712, to start n anew), run #713 on `main` on 2027-01-02 is
`versionCode` 10713, `2027.01.02.1`, `v2027.01.02.1`; run #712 would have n 0 and fails.

The highest possible `versionName`s pass Gradle's rule (1 to 50 letters, digits, `.`, `_`, `-`, starting with a
letter or digit) and the action's: `‹date›.` has 11 characters and `-diagnostic` 11, so n may have up to 28 digits,
far beyond any run number.

### 3.2 The variables (M10, M12, M14, T6)

| Value of `vars.X` | Result |
|---|---|
| unset, so the empty string | 0, no message of any kind |
| `0`, `10000`, `007` | 0, 10000, 7 |
| `-1`, `+5`, `1.5`, `1e3`, ` 5`, `5 `, `0x10`, `abc`, `١٢` (non-ASCII digits), a value with a line break | the run fails (§5.4) |

`-1` fails as "not a number" and as "below 0"; with digits only, no value below 0 can pass. A value of any length
passes the pattern; a code offset too large fails at the limit (§5.4). The run offset has no upper limit; a value
at or above the run number fails at n.

### 3.3 Edge cases

- **Re-run.** A re-run is not a documented path (M8): `TECHNICAL.md` offers only new runs. GitHub cannot switch
  re-runs off. *Re-run all jobs* and *Re-run failed jobs* keep the run number and the run's `created_at`, so they
  compute the same `versionCode`, name and tag (M8, M11), as long as `PLAY_VERSION_CODE_OFFSET` and
  `VERSION_RUN_OFFSET` are unchanged: a re-run of `version` reads the variables again (T3). *Re-run failed jobs*
  keeps `version`'s outputs when `version` passed.
- **A re-run signs anew.** A re-run of `sign` writes a new signed bundle, whose SHA-256 can differ from the earlier
  attempt's; the summary of each attempt names the bundle that attempt downloaded (F8). `TECHNICAL.md` offers no
  re-run (M8), and step 5 of §9.1 has the maintainer compare the uploaded bundle's SHA-256 with the summary.
- **A re-run after the release was published:** the tag exists, so `version` fails (M5, M8) and nothing is built.
  The run's artifact stays for 30 days, so a bundle is needed again only when the artifact or the run was deleted;
  then a new run of the same commit gives a new bundle with new numbers (M8).
- **A release's bundle after `main` has moved on** cannot be rebuilt (M8): a run on `main` builds `main`'s tip, and a
  run on `diagnostic/‹topic›` at the old commit gives a diagnostic build (`LOGGING=on`, `-diagnostic`). The next
  release is built from `main`.
- **The branch's content.** A run uses `prepare-play.yml`, `version.py`, the bundle check and the action from the
  tip of the branch it is started on. A branch without `.github/workflows/prepare-play.yml`, such as a
  `diagnostic/‹topic›` branch created from `v0.1.0` or from any other commit before the merge, is listed under *Run
  workflow*, but GitHub refuses to start the run on it (no run starts, check 440). Releases from before
  `prepare-play` (`v0.0.1`, `v0.1.0`) are not supported for diagnostic builds (M8). A diagnostic build of an older
  release is made from a branch created from the tag of a release published from a `prepare-play` link: that commit
  holds `prepare-play.yml` and no `play-release.yml`, so the branch needs no pull request, it runs that commit's
  `version.py`, and publishing from its link starts no run of any workflow (check 441). `TECHNICAL.md` says to
  create a diagnostic branch from `main`, or from such a tag for a diagnostic build of an older release.
- **The branch moves during the run.** Every job uses `GITHUB_SHA`, the tip at the start; the link's target is that
  commit.
- **Two runs at once.** Each has its own run number, so its own `versionCode`, name and tag.
- **The run offset raised during a day** can repeat a name of the same day with a lower n. A published one is caught by
  the tag check (M5). Two unpublished links with one tag name are possible; the first one published creates the tag,
  and the form of the second then shows the existing tag (§6.3).
- **A tag created between the check and the publishing** (only a maintainer can, through the ruleset `release tags`):
  the form then uses the existing tag, not the target. `TECHNICAL.md` says to check that the published release shows
  the run's commit; with immutability (M8a) a wrong release cannot be corrected by moving the tag, so the check comes
  before *Publish release*: the form shows whether the tag is new.
- **The code offset lowered** can repeat a `versionCode` that Play already has; Play refuses it. `TECHNICAL.md` says
  never to lower it (§9.1).
- **A run that fails or is never published** uses up its run number. The numbers have gaps; Play needs only that
  each upload's `versionCode` is new and, for an update, higher.
- **A link never used** creates nothing. Its bundle is not meant for Play; if it was uploaded anyway, the
  `versionCode` is used up in Play and the release should be published from the link so the record exists.
- **The diagnostic branch deleted before the release is published:** the target commit may no longer be reachable,
  and publishing can fail. `TECHNICAL.md` says to publish before deleting the branch.
- **Old releases** `v0.0.1` and `v0.1.0` stay, mutable (M8a); their tags never collide with the new names (their first
  part is not a year).
- **A fork** has its own run counter and no upstream variables: its first run is `versionCode` 1, n 1.

## 4. The workflow `.github/workflows/prepare-play.yml` (M1–M7, T1, T7, T8)

The jobs `build` and `sign` are those of today's `play-release.yml`, with the changes noted in comments below.

```yaml
name: prepare-play

# The Google Play build, started by hand (prepare-play M1): on main a release without logging, on a branch
# diagnostic/‹topic› a diagnostic build with logging (M2). The version comes from the run number and two repository
# variables, never from an input (M4, M9-M14). Gradle builds the bundle unsigned and never gets the upload key; only
# the job sign has it, in the environment google-play (play-release-build M5, M6; prepare-play M3). No job can write
# to the repository (M6): the job release-link only writes a link to GitHub's release form into the summary, and the
# maintainer publishes the release from it (M7).
on:
  workflow_dispatch:

# Each job sets its own permissions (play-release-build M6, M20; prepare-play M6).
permissions: {}

jobs:
  # versionCode, versionName, LOGGING, tag and the release form link of this run (M2, M5, M7, M9-M14, T2). No Gradle,
  # no secret.
  version:
    runs-on: ubuntu-latest
    timeout-minutes: 5
    permissions:
      contents: read                       # the checkout and the tag check (M5, T4)
      actions: read                        # the run's creation time (M11, T3)
    outputs:
      version-code: ${{ steps.version.outputs.version-code }}
      version-name: ${{ steps.version.outputs.version-name }}
      logging: ${{ steps.version.outputs.logging }}
      tag: ${{ steps.version.outputs.tag }}
      release-form: ${{ steps.version.outputs.release-form }}
    steps:
      - uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7
        with:
          persist-credentials: false

      # An unset variable reaches the script as the empty string, which counts as 0 (M10, M12).
      - name: Compute the version
        id: version
        env:
          GITHUB_TOKEN: ${{ github.token }}
          PLAY_VERSION_CODE_OFFSET: ${{ vars.PLAY_VERSION_CODE_OFFSET }}
          VERSION_RUN_OFFSET: ${{ vars.VERSION_RUN_OFFSET }}
        run: python3 .github/workflows/prepare-play/version.py

  # build: as in play-release.yml, with the bundle check at .github/workflows/prepare-play/check-bundle.sh.

  # sign: as in play-release.yml. Its comment says: GitHub starts it only for a run on main or diagnostic/* (the
  # environment's deployment branches, prepare-play M3) and only after the maintainer approves it.

  # The "create release" link (M7, T7). No permission, no checkout, no repository code: the artifact actions of this
  # run use the runner's own token. It needs sign, so it never runs without the approval.
  release-link:
    needs: [version, sign]
    runs-on: ubuntu-latest
    timeout-minutes: 5
    permissions: {}
    env:
      TAG: ${{ needs.version.outputs.tag }}
      VERSION_CODE: ${{ needs.version.outputs.version-code }}
      VERSION_NAME: ${{ needs.version.outputs.version-name }}
      RELEASE_FORM: ${{ needs.version.outputs.release-form }}
    steps:
      - uses: actions/download-artifact@9000827ccba6bdab643e8b6fd33ac0654aef8333 # v8
        with:
          name: keltkey-play-${{ needs.version.outputs.version-name }}
          path: signed

      # Exactly one bundle with a plain file name, or the step fails (T7); the summary names it and its SHA-256 (M7).
      - name: Write the release link
        run: |
          set -- signed/*.aab
          if [ "$#" -ne 1 ] || [ ! -f "$1" ]; then echo "::error::The artifact must hold exactly one bundle, found: $*"; exit 1; fi
          file=$(basename "$1"); if ! [[ "$file" =~ ^[A-Za-z0-9._-]+\.aab$ ]]; then echo "::error::Unexpected bundle name: $file"; exit 1; fi
          sum=$(sha256sum "$1"); sum=${sum%% *}; if ! [[ "$sum" =~ ^[0-9a-f]{64}$ ]]; then echo "::error::Could not compute the SHA-256 of $file"; exit 1; fi
          printf '## Create the release %s\n\n**[Create the release %s from this run](%s)**\n\nGitHub\047s release form opens filled in: tag `%s` (new), target `%s`, title. Check that the form shows the tag as new, then choose *Publish release* without changing a field. This creates the tag at the run\047s commit. Then download the artifact `keltkey-play-%s` of this run, unzip it and upload `%s` to Google Play.\n\n| | |\n|---|---|\n| Run | prepare-play run #%s |\n| Commit | `%s` |\n| versionName | `%s` |\n| versionCode | %s |\n| Bundle | `%s` |\n| SHA-256 | `%s` |\n' "$TAG" "$TAG" "$RELEASE_FORM" "$TAG" "$GITHUB_SHA" "$VERSION_NAME" "$file" "$GITHUB_RUN_NUMBER" "$GITHUB_SHA" "$VERSION_NAME" "$VERSION_CODE" "$file" "$sum" >> "$GITHUB_STEP_SUMMARY"
```

The step has 5 lines, so the summary of §6.3 goes into one `printf`. Its format is in single quotes, because the text
contains backticks, and `\047` writes the apostrophes. `$RELEASE_FORM` is passed only as an argument, never as the
format, so its `%` escapes stay literal. Notes:

- **Permissions.** `version` `contents: read` and `actions: read`; `build` `contents: read`; `sign` `{}`;
  `release-link` `{}`. No job has a write permission (M6).
- **The approval** works as today: the run waits at `sign` under *Review deployments*. `release-link` starts by
  itself once `sign` has passed.
- **Expressions.** `${{ }}` stands only in `env:`, `with:` and `outputs:`. The values from `needs.version.outputs`
  passed `version.py`'s rules; `release-form` is a complete URL whose query values `version.py` has percent-encoded
  (§5.6), so `release-link` writes it as it is.
- **The shell.** A `run:` without `shell:` runs as `bash -e {0}`, without `pipefail`, and no workflow of the
  repository sets `shell:`. The step therefore takes the hash without a pipe (a failing `sha256sum` then fails the
  assignment, which `-e` stops at) and checks that it has 64 lowercase hex characters, so the summary never shows an
  empty or partial SHA-256 (M7). The step counts the files that match `signed/*.aab` and fails unless there is exactly one regular file; with no match
  the glob stays literal and is not a file, so that fails too. The upload in `sign` writes exactly one bundle, so the
  check guards against a change of `sign`, not against a normal run.
- **Conditional lines.** An optional part is written with `if …; then …; fi`, never as a trailing `[ … ] && …`, which
  would end the step with the false test's status and fail it.
- **No concurrency group.** Runs never share a number, so they need no serialisation.

## 5. `version.py` (M2, M4, M5, M7, M9–M14, T2–T6)

### 5.1 Interface

`python3 .github/workflows/prepare-play/version.py`, no arguments, run from the repository root.

| Input | Source | Use |
|---|---|---|
| `GITHUB_REF` | runner | the kind (§3.1) |
| `GITHUB_RUN_NUMBER` | runner | `versionCode` and n |
| `GITHUB_RUN_ID`, `GITHUB_API_URL`, `GITHUB_SERVER_URL`, `GITHUB_REPOSITORY`, `GITHUB_SHA` | runner | the API requests, the release form, the summary |
| `GITHUB_TOKEN` | the step's `env` | the job's token |
| `PLAY_VERSION_CODE_OFFSET`, `VERSION_RUN_OFFSET` | the step's `env`, from `vars.*` | §3.2; a missing key counts as the empty string |
| `GITHUB_OUTPUT`, `GITHUB_STEP_SUMMARY` | runner | results |

Output on success: `version-code=‹int›`, `version-name=‹name›`, `logging=on|off`, `tag=‹tag›` and
`release-form=‹url›`, one line each, appended to `GITHUB_OUTPUT` after the summary; exit 0. On failure: one line
`::error::‹message›` on stdout, escaped by `escape_data`, nothing in `GITHUB_OUTPUT`, exit 1. The script never writes
a warning or notice.

### 5.2 Functions

Top-level functions; `sys.exit(main(...))` only under `if __name__ == "__main__":`, so the test imports the module.

| Function | Does |
|---|---|
| `kind(ref) -> Kind` | `Kind(name="release", logging="off", branch="main")` or `Kind(name="diagnostic", logging="on", branch="diagnostic/‹topic›")`; raises `VersionError` for any other ref (§5.4) |
| `offset(name, value) -> int` | §3.2: `""` → 0; `re.fullmatch(r"[0-9]+", value)` → `int(value)`; else raises |
| `version_code(code_offset, run_number) -> int` | the sum; raises when it is 0 or below, or above 2100000000 |
| `run_n(run_number, run_offset) -> int` | the difference; raises when it is 0 or below |
| `run_date(created_at) -> str` | `created_at` parsed as `%Y-%m-%dT%H:%M:%SZ` → `YYYY.MM.DD`; raises for another format |
| `names(kind, date, n) -> (version_name, tag)` | §3.1 |
| `release_form(server_url, repository, run_id, run_number, kind, sha, version_name, version_code, tag) -> str` | §5.6 |
| `api_get(url, token, urlopen) -> (status, body)` | one GET with the headers `Accept: application/vnd.github+json`, `Authorization: Bearer ‹token›`, `X-GitHub-Api-Version: 2022-11-28`, `User-Agent: keltkey-prepare-play`, timeout 30 s, no retry; an `HTTPError` gives its status and body, a network error or timeout raises |
| `run_created_at(api_url, repository, run_id, token, urlopen) -> str` | `GET ‹api›/repos/‹repository›/actions/runs/‹run_id›`; 200 and a JSON object with a string `created_at`, else raises |
| `tag_exists(api_url, repository, tag, token, urlopen) -> bool` | `GET ‹api›/repos/‹repository›/git/ref/tags/‹tag, percent-encoded›`; 200 → `True`, 404 → `False`, else raises |
| `summary(...) -> str` | §5.5 |
| `escape_data(text) -> str` | `%` → `%25`, `\r` → `%0D`, `\n` → `%0A` |
| `main(env, urlopen) -> int` | in this order: `kind`; both `offset`s; `GITHUB_RUN_NUMBER` must match `[0-9]+` (else an unexpected error); `version_code`; `run_n`; `run_created_at`; `run_date`; `names`; `tag_exists` (True raises); `release_form`; then the summary and the output. Catches `VersionError` (its message) and every other `Exception` ("The version script failed: ‹message›", traceback on stderr) |

`main` is called with `os.environ` and `urllib.request.urlopen`. The runner's variables are used as given. Every
check that needs no network runs before the first request, so a wrong variable fails without one. `main` accepts the
run number 0, so the test can reach the rule "`versionCode` 0 or below fails" and the rule on n; GitHub never gives 0.

### 5.3 The API requests (T3, T4)

Both go only to `GITHUB_API_URL`, with the job's token. `actions/runs/‹id›` needs `actions: read`; `git/ref/tags/…`
needs `contents: read`. `created_at` is the run's creation, the same for every attempt (M11); `run_started_at` would
change with a re-run and is not used. `git/ref/` (singular) matches the full ref name only; `git/matching-refs/` would
match prefixes and is not used.

### 5.4 Messages

Every message ends with " See TECHNICAL.md, Release procedure (Google Play)." where it says "(→)" below.

| Condition | `VersionError` message |
|---|---|
| another ref | "prepare-play builds a release only on main and a diagnostic build only on a branch diagnostic/‹topic›, not on ‹ref›. (→)" |
| an offset set and not digits only | "‹NAME› is "‹value›"; it must be a whole number of decimal digits, 0 or more, or unset. (→)" |
| `versionCode` 0 or below | "versionCode ‹code› (PLAY_VERSION_CODE_OFFSET ‹o› + run number ‹r›) is not above 0. (→)" |
| `versionCode` above 2100000000 | "versionCode ‹code› (PLAY_VERSION_CODE_OFFSET ‹o› + run number ‹r›) is above Google Play's limit 2100000000. (→)" |
| n 0 or below | "n is ‹n› (run number ‹r› − VERSION_RUN_OFFSET ‹o›); it must be 1 or more. Set VERSION_RUN_OFFSET below ‹r›. (→)" |
| the tag exists | "The tag ‹tag› already exists, so this run's release would not be new. Start a new run (→)." |
| HTTP status other than 200 (and 404 for the tag) | "Could not read ‹the run's creation time / whether the tag ‹tag› exists›: HTTP ‹status›." |
| network error, timeout | "Could not read …: ‹reason›." |
| a body that is not the expected JSON, a `created_at` in another format | "Could not read the run's creation time: ‹what is wrong›." |

A value from a variable or the ref goes through `escape_data` with the whole message, so it cannot start a second
workflow command.

### 5.5 The job summary

```
### Version of run #‹r›
| | |
|---|---|
| Kind | release from main · diagnostic build from `diagnostic/‹topic›` |
| Commit | `‹sha7›` |
| versionCode | ‹code› (PLAY_VERSION_CODE_OFFSET ‹o› + run number ‹r›) |
| versionName | `‹name›` |
| Tag | `‹tag›`, created when the release is published from the link of the job release-link |
| Date | ‹YYYY-MM-DD›, the run's creation (UTC) |
| n | ‹n› (run number ‹r› − VERSION_RUN_OFFSET ‹ro›) |
| LOGGING | off · on |
```

The topic is the only free text; branch names under `diagnostic/` are created only by the maintainers (ruleset
`diagnostic branches`), and a backtick in it is replaced by `'`, here and in the release text (§5.6).

### 5.6 The release form link (M7)

`release_form` returns `‹GITHUB_SERVER_URL›/‹GITHUB_REPOSITORY›/releases/new?` followed by these query parameters,
in this order, each value percent-encoded with `urllib.parse.quote(value, safe="")`:

| Parameter | Value | Source |
|---|---|---|
| `tag` | the tag | M7 |
| `target` | `GITHUB_SHA`, the full 40-character commit | M7 |
| `title` | the tag | M7; the value is a *proposal* |
| `prerelease` | `1`, only for a diagnostic build; absent for a release | M21 |
| `body` | the release text below | M21 |

The release text (M21; its wording is a *proposal*), with ‹branch› the run's branch with a backtick replaced by `'`:

```
Prepared by [prepare-play run #‹r›](‹GITHUB_SERVER_URL›/‹GITHUB_REPOSITORY›/actions/runs/‹GITHUB_RUN_ID›) from `‹branch›` at ‹GITHUB_SHA›: versionName `‹versionName›`, versionCode ‹versionCode›.
A diagnostic build with log messages, for its own testing track only.        ← only for a diagnostic build
```

The release references the source only (M7): the text names no bundle, and the release carries no asset; GitHub
adds the source archives itself. The link to the run lets a reader find the run's summary, with the bundle's file
name and SHA-256, while the run exists.

## 6. The job `release-link` (M6, M7, T7)

### 6.1 Steps

1. Download `keltkey-play-‹versionName›` into `signed/`.
2. Fail unless the artifact holds exactly one regular file `*.aab` whose name matches `^[A-Za-z0-9._-]+\.aab$`
   (§4); compute its SHA-256.
3. Write the summary of §6.3 with the link `release-form` (§5.6) as `version` gave it.

The job has `permissions: {}` and makes no API request; its summary is part of the run and cannot be edited by any
account.

### 6.2 Why a separate job

M7 requires the bundle's file name and SHA-256 in the run's summary. `version` runs before the bundle exists, so it
cannot know them. `sign` holds the upload key, and its summary comes from the action, which this change touches only
in comments and one label (T8, T14). A job without any permission and without repository code keeps M6 and
`play-release-build` M5 as they are.

### 6.3 The summary

```
## Create the release ‹tag›

**[Create the release ‹tag› from this run](‹release-form›)**

GitHub's release form opens filled in: tag `‹tag›` (new), target `‹GITHUB_SHA›`, title. Check that the form shows the
tag as new, then choose *Publish release* without changing a field. This creates the tag at the run's commit. Then
download the artifact `keltkey-play-‹versionName›` of this run, unzip it and upload `‹file›` to Google Play.

| | |
|---|---|
| Run | prepare-play run #‹r› |
| Commit | `‹GITHUB_SHA›` |
| versionName | `‹versionName›` |
| versionCode | ‹versionCode› |
| Bundle | `‹file›` |
| SHA-256 | `‹sha256›` |
```

This summary carries everything M7 requires; the heading and the bold link make it the most prominent part of the
run's summary. No account can edit it: `TECHNICAL.md` says to compare the published release's commit and the
SHA-256 of the bundle uploaded to Play with it.

## 7. Moved and touched files (T2, T8)

- `check-bundle.sh` and `check-bundle-test.sh`: `git mv` to `.github/workflows/prepare-play/`. Their comments name
  `prepare-play.yml` instead of `play-release.yml` and the test's usage line the new path. No other change.
- `.github/actions/sign-bundle/action.yml` (its first comment line) and `sign-bundle.mjs` (its header comment): "the
  job sign of prepare-play.yml" instead of "of play-release.yml".
- `sign-bundle.mjs`, `renderSummary` (M15, T14): the row `| Tag | ‹ref› at ‹sha7› |` becomes
  `| Branch | ‹ref› at ‹sha7› |`; its parameter `tag` becomes `branch`, and the call in the `finally` block passes
  `branch: env.GITHUB_REF_NAME`. The cell keeps `codeCell`, so a backtick or `|` in a branch name stays escaped. A
  comment cites `prepare-play M15`. No other behaviour of the action changes.
- `sign-bundle.test.mjs`: the test `renderSummary` expects `| Branch |` in both cases, with `branch: 'main'` and, for
  the escaping, a branch name with a backtick and a `|`; the tests that set `GITHUB_REF_NAME` use `main` and `diagnostic/camera` instead of tag
  names. The change runs the job `sign-bundle` on the pull request.
- The job `sign`'s comment in the workflow: GitHub starts it only for a run on `main` or `diagnostic/*` and only
  after the approval.

## 8. `tests.yml` and `changes.sh` (T10)

| Job | `run:` | `changes.sh` regex |
|---|---|---|
| `play-version` | `python3 .github/workflows/prepare-play/version-test.py` | `\.github/workflows/prepare-play/version(-test)?\.py$` |
| `play-bundle-check` | `.github/workflows/prepare-play/check-bundle-test.sh` | `\.github/workflows/prepare-play/check-bundle(-test)?\.sh$` |

Their comments name `prepare-play` (with "prepare-play T10" after the existing citation); the comment of `sign-bundle`
names "the job sign of prepare-play.yml". The job ids, outputs and `needs` stay. This change edits `tests.yml`, so
every test job runs on its pull request.

## 9. Documentation (T11, M20–M22)

### 9.1 `TECHNICAL.md`, *Release procedure (Google Play)*

The section is rewritten; the paragraph *Before each release* on the pinned lists, the paragraph on tracks and the
last paragraph on the privacy policy link stay. The new text states:

- **Introduction.** `prepare-play.yml` (spec `prepare-play`) builds and signs the bundle for Google Play and gives a
  link to create the GitHub release. You start it by hand under *Actions › prepare-play › Run workflow* on `main` (a
  release, `LOGGING=off`) or on `diagnostic/‹topic›` (a diagnostic build, `LOGGING=on`); it has no input, and any
  other branch fails. The table of §3.1, the formulas, the upstream example of §3.1 and the run offset example. "A
  number" is decimal digits only. No job can write to the repository; the release carries no bundle and references
  the source; the signed bundle is the run's artifact for 30 days.
- **The two variables**, with what each does, that unset is 0, which values fail, and why they are variables (a fork
  never receives upstream's values). Upstream's `PLAY_VERSION_CODE_OFFSET` is 10000, the `versionCode` of `v0.1.0`.
  Never lower it: Play refuses a `versionCode` it has seen. Raise `VERSION_RUN_OFFSET` to the last run number to start
  n at 1 again, for example once a year; never set it above the next run number.
- **The assumption (play-release-build M4, worded for run order, M22):** bundles reach Play in run order.
  A release that reaches Play only after a later diagnostic build has a lower `versionCode`, and testers on both
  tracks do not get it.
- **The jobs:** `version` (what it computes and checks, its summary), `build` and `sign` as today, `release-link` (the
  link, the file name and the SHA-256).
- ***One-time setup*:** steps 1, 3, 4 and 5 as today (keystore, ruleset `release tags`, diagnostic branches,
  repository variables) and step 2 with *Deployment branches and tags*: *Selected branches and tags*, the rules
  *Branch* `main` and *Branch* `diagnostic/*`, and no tag rule. Step 5 adds `PLAY_VERSION_CODE_OFFSET` (upstream
  10000; a new app id may leave it unset) and, optionally, `VERSION_RUN_OFFSET`. A new step: turn on release
  immutability under *Settings › General › Releases* before the first release under `prepare-play` (M8a); upstream
  did so on 2026-12-22, so `v0.0.1` and `v0.1.0` stay mutable. The rulesets do not change; the ruleset `release
  tags` is why only a maintainer can publish a release from the link (publishing creates the tag).
- ***Each release or diagnostic build*:**
  1. For a release, `main`'s `build` is green. For a diagnostic build, the branch `diagnostic/‹topic›` as today,
     with one addition: the run uses `prepare-play.yml`, `version.py` and the action from the branch's tip, so the
     branch must contain `prepare-play.yml`. Create it from `main`, or, for a diagnostic build of an older release,
     from the tag of a release published from a `prepare-play` link (M8, §3.3). Releases from before `prepare-play`
     (`v0.0.1`, `v0.1.0`) are not supported for diagnostic builds.
  2. *Actions › prepare-play › Run workflow*, choose the branch, *Run workflow*.
  3. The summary of `version` shows the `versionCode`, `versionName` and tag. When `build` has passed, the run waits
     at `sign`: approve only a run you started yourself (M18; the run's page names who started it); *Review
     deployments*, tick `google-play`, *Approve and deploy*, within a day. The comparison page step of today is
     dropped (M19).
  4. When `release-link` has passed, open *Create the release ‹tag›* in the run's summary. Check that the form shows
     the tag as new; then choose *Publish release* without changing a field. Check that the published release shows
     the run's commit, as in the summary's table. For a diagnostic build the form has *Set as a pre-release* ticked
     (M21). This step of `TECHNICAL.md` states, as M21 requires, that a diagnostic release is marked as a pre-release only so that it is
     never *Latest*, and that it is not a pre-release in the usual sense (a build before a release).
  5. Download the artifact `keltkey-play-‹versionName›` from the same run, unzip it, check that the bundle's SHA-256
     equals the summary's, and upload it in Play Console as today. Publish a diagnostic build's release before
     deleting its branch.
- ***When a run fails*:** the section offers only new runs, never a re-run (M8). Every failure of `version` (wrong
  branch, variable, limit, n, existing tag) builds nothing: fix the cause and start a new run. Setup and transient
  failures, a rejected or late approval, and a failing `release-link`: start a new run. A link that is not wanted (a
  wrong commit, a trial): leave it unused, and never upload its bundle. A published release is never deleted; with
  immutability, its tag stays on its commit. A failed run's number is never reused. A bundle needed again after its
  artifact or run is gone: a new run of the same commit, with new numbers (M8); for a release this works only while
  `main`'s tip is still that commit. A release's exact bundle cannot be rebuilt once `main` has moved on: build the
  next release from `main`. A branch `diagnostic/‹topic›` at the old commit (step 1) gives a diagnostic build only.
- ***The first upload* (M20):** rewritten for a new app id, such as a fork's. The steps (*proposal*): the first
  `prepare-play` run on `main` gives the bundle for the Play draft that yields the app signing fingerprints; publish its release from
  the link as usual; then the fingerprint pull request as today; then a second run, whose bundle replaces the first
  in the Play draft. Upstream's first upload is done (`v0.0.1`, `v0.1.0`).

### 9.2 `TECHNICAL.md`, other sections

- *Dev and release builds*, the build table: *Automated CI checks* of *Play without logging* becomes "the workflow
  `prepare-play.yml` on `main`: `checkReleaseNoLogging`, the bundle check and the upload signature", of *Play with
  logging* "… on `diagnostic/‹topic›`: the bundle check and the upload signature".
- *Dev and release builds*, the paragraph on release builds: "the job `sign` of `prepare-play.yml` signs the bundle"
  instead of "of `play-release.yml`".
- The signing table, row *release*: "upload key, by the job `sign` of `prepare-play.yml` (`jarsigner`)".
- The *CI* paragraph: `prepare-play.yml` is started by hand on `main` or `diagnostic/‹topic›`, in four jobs:
  `version`, `build`, `sign` in the environment `google-play`, and `release-link`, which gives the link to create
  the GitHub release; no job can write to the repository. The `tests.yml` list gives `play-version` and
  `play-bundle-check` their new paths, and `sign-bundle` "the job `sign` of `prepare-play.yml`".
- *Developer and signed builds*, *Release check*: "The workflow `prepare-play.yml` sets the version from the run
  number; …".
- *Specs* table, after the row of `play-release-build`: `| — | Google Play build started by hand, with a release
  link | `prepare-play` |`.

### 9.3 `TESTS.md`

- Checks 432–441 of §13 after 431, with ⬜ and *Not run yet* and where they run.
- 392–399 keep their text and status (all are ⬜ *Not run yet* today). Each gets the note "*(play-release.yml was
  replaced by prepare-play.yml in spec `prepare-play`; see checks 432–441.)*" (keltkey-specs.md: the current state
  only in general files).
- The *Summary* paragraph adds "and 432–441 (the Google Play build started by hand, not run yet; 432 on GitHub before
  the merge, 433–441 by the maintainer after it)", and its entry for 392–399 adds "replaced by 432–441".

### 9.4 `FORKING.md` and `.env.example`

- `FORKING.md` step 7: a fork that publishes to Google Play creates its upload keystore, the environment
  `google-play` with the deployment branches `main` and `diagnostic/*`, the rulesets, and turns on release
  immutability, as in the release procedure; it needs no variable (`PLAY_VERSION_CODE_OFFSET` and
  `VERSION_RUN_OFFSET` count as 0 when unset). Without the environment's secrets, a run of `prepare-play` fails in
  `sign`. The table row *release*: "by the job `sign` of `prepare-play.yml`".
- `.env.example`, *Release version*: "The workflow prepare-play.yml sets them from its run number." instead of "The
  workflow play-release.yml sets them from the release's tag."

### 9.5 `README.md`

No change. It names no release workflow, and keltkey-docs.md lets it direct users only to Google Play.

## 10. Inputs and invariants

| Input | Rule | Owner | On failure |
|---|---|---|---|
| the ref | §3.1 | `version.py`; the environment's deployment branches for `sign` | the run fails in `version`; `sign` is refused |
| the two variables | §3.2 | `version.py` | the run fails in `version` |
| the run number | digits, from GitHub | `version.py` | an unexpected error |
| the run's `created_at` | `%Y-%m-%dT%H:%M:%SZ` | `version.py` | the run fails in `version` |
| the tag name | not an existing tag | `version.py` (M5) | the run fails in `version` |
| the signed artifact | exactly one `*.aab` with a plain name | `release-link` (T7) | `release-link` fails, no link |
| `RELEASE_VERSION_*`, the bundle, the secrets | as today | Gradle, `check-bundle.sh`, the action | as today |

| Invariant | Owner | Why there |
|---|---|---|
| The version is never an input (M4) | the workflow text: `workflow_dispatch` without `inputs` | nothing else can add one |
| No job can write to the repository (M6) | the workflow text (top-level `permissions: {}`, no job with a `write` permission) | the token's permissions are fixed by the file |
| A run's numbers are unique, and stable across re-runs while `PLAY_VERSION_CODE_OFFSET` and `VERSION_RUN_OFFSET` are unchanged (T3) | `version.py`, from GitHub's run number and `created_at` | GitHub owns both values; no state of the repository is involved |
| Releases build only from `main`, diagnostic builds only from `diagnostic/*`, both without a foreign commit | the rulesets `approval` and `diagnostic branches` (who can change the branches), the environment (which refs get the key), `version.py` (the kind) | the branch's protection decides what its tip can be; the environment keeps the key from any other ref, also for a changed workflow file |
| Gradle never sees the upload key | the workflow text (only `sign` names the environment and the secrets) | as today |
| The tag points to the bundle's commit | the link's `target` (`GITHUB_SHA`), the maintainer publishing without changes, and immutability (M8a) after publishing | the run cannot create the tag; the maintainer does, from the run's link |

## 11. Error handling

Every failure fails its step and job with an `::error::` annotation (or the tool's own message) and stops the later
jobs; nothing retries automatically. The recovery the documentation offers is a new run, never a re-run (M8).

| Operation | Failure | Kind | What the run shows | Recovery |
|---|---|---|---|---|
| `version`: ref | another branch or a tag | fatal | §5.4 | start the run on `main` or `diagnostic/‹topic›` |
| `version`: variable | not digits only | fatal | §5.4, names the variable and value | fix the variable, new run (§3.3) |
| `version`: `versionCode` | 0 or below, above 2100000000 | fatal | §5.4 | fix `PLAY_VERSION_CODE_OFFSET`, new run |
| `version`: n | 0 or below | fatal | §5.4 | lower `VERSION_RUN_OFFSET`, new run |
| `version`: API | HTTP error, network, timeout, bad body | fatal, mostly transient | §5.4 | new run; if it repeats, report it to the maintainer |
| `version`: tag | exists | fatal | §5.4 | new run |
| `version`: anything else | unexpected | fatal | "The version script failed: …", traceback on stderr | new run; report it |
| `build`, `sign` | as `play-release-build` §13 | as there | as there | a new run instead of a re-run or a "new release" (M8) |
| `sign`: environment | ref not allowed | the job does not run | GitHub's message | the environment's deployment branches (§9.1) |
| `release-link`: download | artifact missing | fatal | the action's message | new run |
| `release-link`: bundle | not exactly one, or an unexpected name | fatal, no link | the step's `::error::` | report it; `sign` was changed |
| `release-link`: SHA-256 | `sha256sum` fails or gives no 64-hex hash | fatal, no link | the step's `::error::` | new run; if it repeats, report it |
| publishing (maintainer) | tag exists, tag creation refused, target gone | — | GitHub's form | as §3.3; do not publish |

No message prints a token. No job of this workflow has a write token.

## 12. Testing

### 12.1 `version-test.py` (`unittest`, next to the script)

The module is imported with `importlib`; `urlopen` is a stub that records each request and answers per URL.

- **Kind (M2, T5):** `refs/heads/main` → release, `off`; `refs/heads/diagnostic/camera` → diagnostic, `on`; fail,
  naming the ref: `refs/heads/diagnostic/`, `refs/heads/diagnostic/a/b`, `refs/heads/mainline`, `refs/heads/feature`,
  `refs/tags/v1.2.3`, `refs/pull/1/merge`.
- **Code offset (M10, M14):** missing key and `""` → 0, and nothing on stdout or stderr (no warning); `0`, `10000`,
  `007`; each failing value of §3.2 fails, names `PLAY_VERSION_CODE_OFFSET`, writes nothing to `GITHUB_OUTPUT` and
  makes no request.
- **Run offset (M12, M14):** the same cases for `VERSION_RUN_OFFSET`.
- **versionCode (M9, M10, M14):** offset 10000 and run 1 → 10001; the run offset leaves it unchanged (run 9, run
  offset 5 → 10009); a release and a diagnostic build with the same run number get the same formula; offset
  2099999999 and run 1 → 2100000000 passes; offset 2100000000 and run 1 fails; a 30-digit offset fails; run 0 and
  offset 0 → 0 fails.
- **n (M12):** run 712, run offset 711 → 1; 712 fails (0); 713 fails (−1); unset → the run number.
- **Names and tags (M11, M13):** `created_at` `2027-01-05T23:59:59Z` → `2027.01.05`; release `2027.01.05.7`, tag
  `v2027.01.05.7`; diagnostic `2027.01.05.7-diagnostic`, tag `diagnostic-2027.01.05.7`; n without leading zeros;
  `created_at` in another format, missing or not a string fails.
- **Re-run (M11, T3):** the same inputs give the same outputs; the date comes only from `created_at` (two calls with
  stubs whose answers are equal give equal names, whatever the local clock).
- **Tag check (M5, T4):** 404 passes; 200 fails naming the tag; 500, a network error and a timeout fail; the URL is
  `‹api›/repos/‹repo›/git/ref/tags/‹tag›`; the run's URL is `‹api›/repos/‹repo›/actions/runs/‹id›`; both carry the
  token only in `Authorization`.
- **Release form (M7, §5.6):** the URL starts with `‹server›/‹repo›/releases/new?`; parsed with
  `urllib.parse.parse_qs`, it gives `tag` and `title` = the tag, `target` = the full `GITHUB_SHA`, and `body` with the
  run's link, the branch, the `versionName` and the `versionCode`; `prerelease=1` only for a diagnostic build; a
  backtick, `&`, `#` and a space in a topic arrive unchanged after decoding (the backtick as `'`); the URL contains no
  character outside the unreserved set, `%`, `&`, `=`, `?`, `/` and `:`.
- **`main`:** the five output lines and the summary for a release and for a diagnostic build; on failure one
  `::error::` line, exit 1, nothing in `GITHUB_OUTPUT`; a variable value with a line break gives one escaped line.

### 12.2 Static checks

- `actionlint` as acceptance criterion 3, if available.
- A Python check with `yaml.safe_load` on `prepare-play.yml`: the triggers are exactly `{workflow_dispatch: None}`
  (no `inputs`); top-level `permissions` `{}`; `version` `{contents: read, actions: read}`, `build` `{contents:
  read}`, `sign` `{}`, `release-link` `{}`; no permission anywhere is `write`; only `sign` has `environment`
  (`google-play`) and `secrets.`; `release-link` has no `actions/checkout` and no `$/`; every job has
  `timeout-minutes`; no `run` contains `${{`; every `run` has at most 5 lines; every `uses:` line ends in
  `@‹40 hex› # v‹n›` except `uses: $/.github/actions/sign-bundle`; the jobs `build` and `sign` equal those of
  `main`'s `play-release.yml` apart from the bundle check's path and the comments.
- The step of `release-link` run locally with `bash -e` (the runner's default for a `run:` without `shell:`) on a
  folder with one, two and no `.aab` files and a file name with a space: one passes and writes the summary of §6.3
  with the six rows of M7 and a 64-hex SHA-256; the others fail. With a stub `sha256sum` earlier in `PATH` that exits
  1, and with one that prints a value that is not 64 hex characters, the step fails and writes no summary.
- `prepare-play.yml` sets no `shell:` on the step, and the step pipes no command into another (no `cmd | cmd`;
  `||` and the `|` of a regular expression or of the `printf` format are not pipes).

### 12.3 What only GitHub can show

The workflow cannot run before its file is on the default branch, so the checks before the merge are offline
only (M17). The release form's handling of the
query parameters, the environment's branch rules, the API answers, the publishing and immutability are checked by
checks 433–441 and the facts of §14.

## 13. Manual checks (T12)

| # | Check | Where |
|---|---|---|
| 432 | **The pull request's checks:** `tests` passes with `play-version`, `play-bundle-check` and `sign-bundle` run and passed; `prepare-play` is not yet listed under *Actions*. | GitHub, before the merge |
| 433 | **The settings:** the environment `google-play` allows the branches `main` and `diagnostic/*` and no tag; reviewer and secrets as before; `PLAY_VERSION_CODE_OFFSET` is 10000; `VERSION_RUN_OFFSET` unset or below the next run number; release immutability is on; the rulesets unchanged. | the maintainer, after the merge |
| 434 | **A release run on `main`:** `version` shows `versionCode` 10000 + run number, `‹date›.‹n›`, tag `v‹date›.‹n›`, `LOGGING` off; `build` passes; `sign` waits for the approval and passes; `release-link`'s summary shows *Create the release ‹tag›* and the run, the commit, the `versionName`, the `versionCode`, the file name and the SHA-256 (M7). | the maintainer |
| 435 | **Publishing from the link:** the form opens with the tag (new), the target the run's commit, the title and the text of §5.6 (no bundle named), *Set as a pre-release* not ticked; *Publish release* without changing a field creates the tag at the run's commit; the release has no asset apart from GitHub's source archives and shows as immutable; no run of any workflow starts. | the maintainer |
| 436 | **The Play upload:** the bundle from the run's artifact has the SHA-256 of the summary, and Play Console accepts it with its `versionCode` above 10000. | the maintainer |
| 437 | **The diagnostic trial run (M17) on `diagnostic/‹topic›`:** `version` shows `‹date›.‹n›-diagnostic`, tag `diagnostic-‹date›.‹n›`, `LOGGING` on; `sign` waits for the approval and passes; `release-link`'s summary shows the link and the table of M7. The maintainer opens the link: the form shows the tag (new), the target the run's commit, the title, the text of §5.6 with its diagnostic line, and *Set as a pre-release* ticked (M21). The maintainer does not publish it, so no tag or release is created; the bundle need not go to Play. | the maintainer |
| 438 | **A refused branch:** a run on a branch other than `main` and `diagnostic/*` fails in `version` with the ref named; nothing else runs. | the maintainer or the coding agent |
| 439 | **A re-run after publishing:** *Re-run all jobs* of 434's run fails in `version` with the tag-exists message (M5, M8). | the maintainer |
| 440 | **A diagnostic branch without the workflow:** for a branch `diagnostic/‹topic›` created from `v0.1.0`, *Actions › prepare-play › Run workflow* lists the branch, but GitHub refuses to start the run on it (no run starts). | the maintainer |
| 441 | **A diagnostic build of an older release (M8):** a branch `diagnostic/‹topic›` created from the tag of a release published from a `prepare-play` link, without any pull request, runs as in 437; publishing from its link creates its tag and starts no run of any workflow. | the maintainer, at the first such build |

The order (M17): 432 before the merge, with the offline checks of §12. After the merge and the settings: 433, then
the trial run 437 without publishing. 434–436 and 439 come with the first real release, whose publishing is the first
under `prepare-play`; 438 and 440 at any time after the merge; 441 at the first diagnostic build of an older release.

## 14. Facts to verify (T13)

| # | Fact | How | If it does not hold |
|---|---|---|---|
| F1 | A new workflow file starts `github.run_number` at 1; a re-run keeps it | check 434, 439 | stop and ask the maintainer |
| F2 | `GET actions/runs/‹id›` answers with `actions: read`; `created_at` is the same for every attempt and has the form `%Y-%m-%dT%H:%M:%SZ` | check 434, 439 | stop and ask |
| F3 | `GET git/ref/tags/‹tag›` answers 404 for a missing tag and 200 for an existing one, with `contents: read` | checks 434, 439 | stop and ask |
| F4 | GitHub's form `releases/new` fills tag, target (a full commit SHA), title, body and the pre-release box from the query parameters `tag`, `target`, `title`, `body` and `prerelease` | checks 435, 437 | stop and ask |
| F5 | Publishing from the form creates the tag at the target commit, for a maintainer under the ruleset `release tags` | check 435 | stop and ask |
| F6 | The environment's branch rule `diagnostic/*` allows `diagnostic/‹topic›` for a `workflow_dispatch` run and refuses other branches | checks 437, 438 | stop and ask |
| F7 | With release immutability on, a published release's tag cannot be moved or deleted | check 435 (the release shows as immutable) | stop and ask |
| F8 | A job with `permissions: {}` downloads an artifact of its own run (as `sign` does today); after a re-run of `sign`, `release-link` gets that attempt's bundle | check 434 | stop and ask |
| F9 | An unset repository variable reaches `env` as the empty string | check 434 with `VERSION_RUN_OFFSET` unset | stop and ask |
| F10 | GitHub refuses to start a `workflow_dispatch` run on a branch whose tip has no file of the workflow | check 440 | stop and ask |

## 15. Security notes

- **Who gets the key.** As today, only `sign` names the environment, and GitHub gives its secrets only after the
  required reviewer approves, now only for runs on `main` and `diagnostic/*`. A run on any other branch, with any
  workflow file, cannot use the environment. A pull request run's ref is never one of them.
- **Who can start a run.** Anyone with *Write* (M18). Starting a run gives no key without the approval, and no
  run gives a write token; `TECHNICAL.md` says to approve only a run the maintainer started himself.
- **No write token (M6).** No job can write to the repository, so no code of the run, built, checked out or
  downloaded, can create a release, a tag or an asset. The release and its tag come only from the maintainer
  publishing the form; the ruleset `release tags` lets only the maintainers create the tag.
- **The link and its reference.** The link and the table of §6.3 (M7) are in the run's summary, which no account can
  edit. The form is filled in the maintainer's browser from the link; what is published is what the maintainer sees.
  Once published, immutability (M8a) keeps the tag on its commit.
- **The bundle** stays a workflow artifact, visible to accounts that can see the run, for 30 days. The release
  carries no bundle (M7), so a public download of the signed bundle does not exist.
