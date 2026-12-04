# KeltKey — Design: dependency-verification metadata in `build-apk.yml`

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [dependency-verification design](../dependency-verification/design.md) · [post-build-signing design](../post-build-signing/design.md) · [test workflow design](../ci-test-workflow/design.md) · [workflow-script-folders design](../workflow-script-folders/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M16**, its technical decisions **T1–T13**. Decisions of
earlier specs are always qualified with their spec folder name.

## 0. Decision log (authority)

### Maintainer decisions

| # | Decision | Overrules |
|---|---|---|
| M1 | **"Build-system change"** is the term for a change that can alter which external artifacts the build resolves, or how they are verified. It is defined by its file list: `gradle/libs.versions.toml`, `gradle/wrapper/**`, any `*.gradle.kts`, `buildSrc/**`, `gradle.properties`, `gradle/verification-metadata.xml`, `docs/scripts/update-verification-metadata.sh`, `docs/scripts/compare-verification-metadata.sh`, `docs/scripts/aapt2-all-os.init.gradle.kts`. Its counterpart is "a pull request without a build-system change". Names of outputs, steps and variables follow the term. | — |
| M2 | **One workflow.** The regeneration moves into `build-apk.yml`; `verification-metadata.yml` is removed. No workflow-level `paths:` filter, because `build` is a required check. A `git diff` step decides whether a pull request has a build-system change. The required checks are `build` and `tests`. | **dependency-verification T7**, as far as the jobs are a workflow of their own; **dependency-verification T17**, as far as the GitHub-side rules are stated in comments in two workflows; **ci-test-workflow M5**, as far as `tests` is the only required check |
| M3 | **A pull request without a build-system change** gets only today's strict build, with no regeneration: Gradle's strict mode already checks the committed file. | **dependency-verification M9**, as far as the file is regenerated on every pull request |
| M4 | **An own or fork pull request with a build-system change** passes (a) the comparison with the base branch's file as OLD and the pull request's file as NEW, where a refusal fails, and (b) the five task sets of the update script in strict mode (verify, not write), with `--refresh-dependencies` and no trimming, where a missing entry or a mismatch fails Gradle. These runs take the place of the normal build and produce the dev APKs with and without logging, uploaded as usual and signed by the existing signing jobs on own pull requests; fork pull requests stay unsigned. | **dependency-verification M9**, as far as such a pull request is regenerated and offered an artifact; **release-without-logging M28**, as far as the dev build without logging is built only on pushes to the stable branches and on manual runs, and as far as `build` is as fast as before; **post-build-signing M15**, as far as `sign-nolog` needs only `build-nolog`; **post-build-signing T13**, as far as only `build-nolog` uploads `keltkey-dev-nolog-unsigned`, and as far as the upload path is `app/build/outputs/apk/dev/` |
| M5 | **A Dependabot pull request with a build-system change** gets the five task sets in write mode, then the same comparison with the base file as OLD and the written file as NEW. On *accepted*, a separate write job (no checkout of pull request code, no Gradle, no third-party action, only `contents: write` plus what the artifact download needs) pushes the regenerated file to `deps-verify/…` as before. That branch is the only result: no APK, because Dependabot gets no secret and no key. | **dependency-verification M10**, as far as the push job runs after the job *verification metadata* of its own workflow; **dependency-verification M16** and **post-build-signing M17**, as far as a run on a Dependabot pull request uploads an APK, for a Dependabot pull request with a build-system change; **post-build-signing T13**, as far as `build` uploads the unsigned APK whenever `APPLICATION_ID` is set |
| M6 | **A refused comparison or a failed strict run fails the whole workflow** and the required check `build`; nothing is uploaded and no `deps-verify` branch is pushed. | **dependency-verification M9** and **T7**, as far as a refused file is uploaded as an artifact; **dependency-verification T10**, as far as the `reports` artifact of a failed strict run holds Gradle's verification report |
| M7 | **`compare-verification-metadata.sh` is the single comparison** for both paths; there is no second implementation of Gradle's checks. | — |
| M8 | **Scripts:** `push-verification-metadata.sh` and its test move to `.github/workflows/build-apk/`; `report-verification-metadata.sh` moves there too, or is deleted when the design no longer needs it. The tests that `verification-metadata.yml` runs move into `tests.yml`, as jobs with blocks in `tests/changes.sh`; each runs when its script or test changes, plus the rule for `tests.yml`'s own files and manual runs. | **workflow-script-folders M1**, as far as the push script, its test and the report script stay in `.github/workflows/`; **dependency-verification T14**, as far as *verification metadata* runs the three tests; **ci-test-workflow M3** and **M4** and **workflow-script-folders M3**, as far as they list the test jobs of `tests.yml` |
| M9 | **This spec folder** with its four files overrides dependency-verification decisions by id where they change; merged specs are not edited. Specs state results, not mechanisms, without full code listings. No file under `.kiro/steering/` changes. | — |
| M10 | **CI release builds stay out of scope.** | — |
| M11 | **A push to `main` with a build-system change** gets today's strict build only (`build` and `build-nolog`), with no strict runs and no comparison. The strict runs are a prerequisite for merging the pull request; the build on `main` delivers results. | — |
| M12 | **A `workflow_dispatch` run** gets today's strict build only; the workflow gets no new input. | — |
| M13 | **A Dependabot pull request whose regenerated file is accepted:** `build` fails after the file is handed to the write job, with an error to merge the deps-verify pull request instead. The write job still runs; its condition requires *accepted*. *Unchanged* passes; *refused* fails without a push. | — |
| M14 | **The metadata file stays append-only.** The update script and the comparison keep their rules, a removed entry stays refused, and dependency-verification M5 ("only new entries are normal") stays in force. CI has no pruning path: a pull request that removes an entry fails `build`. A one-off manual cleanup is possible as a reviewed commit, verified locally and merged by the maintainer's bypass of the required check. | — |
| M15 | **CI always runs the base branch's `docs/scripts/compare-verification-metadata.sh`**, so a pull request cannot relax the check that checks it. A deliberate change of the allowed head is therefore always refused; the maintainer merges it by bypassing the required check, after review and local verification with the update script. After a refusal the five strict runs do not run. The workflow has no special path for it; `TECHNICAL.md` (*Dependency verification*) documents the procedure. | **dependency-verification M13**, as far as the local script and CI apply the same refusal rules while a pull request changes `compare-verification-metadata.sh` |
| M16 | **A Dependabot branch edited by hand** gets no extra condition in the workflow. The documentation says not to push onto `dependabot/…` branches and, if it happened, to comment `@dependabot recreate`, which rebuilds the pull request and overwrites the edits; closing the pull request or deleting the branch would stop Dependabot from recreating it. The error of `build` on an accepted Dependabot pull request adds "If this branch was edited by hand, comment @dependabot recreate." | — |

### Technical decisions

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **The mode is decided by `.github/workflows/build-apk/build-system-change.sh mode`**, the step *Find build-system changes* right after the checkout of `build`. On a pull request it lists `git diff --name-only --no-renames HEAD^1 HEAD` in the merge commit, which the checkout fetches with `fetch-depth: 2`; it matches the paths of M1 with expressions that are not anchored at the start and allow a closing quote, in the style of `tests/changes.sh`. It writes `build-system-changed` and `mode` (`normal`, `strict`, `write`) to `GITHUB_OUTPUT`. A failed `git diff` counts as a build-system change. On every other event the mode is `normal` and no file is listed. | **dependency-verification T7**, as far as *verification metadata* checks out the pull request's head commit | §3, §4.1 |
| T2 | **`build` runs one step list with conditions on the mode** (§4.1). The canary and *Check the configuration* run in every mode. | — | §4 |
| T3 | **The comparison with the base is `build-system-change.sh compare`:** it runs `HEAD^1:docs/scripts/compare-verification-metadata.sh` (M15) with OLD `HEAD^1:gradle/verification-metadata.xml` and NEW the file in the working tree. It writes `result` (`unchanged`, `accepted`, `refused`), the comparison's lines to the log and the job summary, and an annotation, and exits 1 only for *refused* (exit 1 or 2 of the comparison). The strict mode runs it before the strict runs, the write mode after the write runs. | — | §5 |
| T4 | **`update-verification-metadata.sh` gets two options and loses `--report`.** `--verify` runs the five task sets strictly, keeps the caller's `APPLICATION_ID`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL`, `PR_NUMBER` and `PR_HEAD_SHA` for the dev builds, resolves the three aapt2 jars of every listed aapt2 version, never writes the metadata file and copies the two dev APKs to `build/verification-metadata/apks/logging/` and `…/nolog/`. `--no-compare` runs the write runs as before and leaves the written file in place without comparing it. Without an option it is unchanged. | **dependency-verification T2** and **T3**, as far as the generation is the only use of the task sets and aapt2 is resolved only for missing jars; **dependency-verification T6**, as far as `--report DIR` is the CI mode | §6 |
| T5 | **Signing and combining:** `sign` runs unless the mode is `write`; `sign-nolog` needs `build` and `build-nolog` and runs after a successful `build-nolog` or a successful strict `build`; `combine` runs when both signing jobs succeeded. | **post-build-signing M15**, as far as `sign-nolog` needs only `build-nolog` (with M4) | §4.2 |
| T6 | **The push job is the job `push-verification-metadata` of `build-apk.yml`**, named *push verification metadata*, `needs: build`, with `!cancelled()`, `build`'s output `verification-metadata` equal to `accepted` and the Dependabot test of dependency-verification T8 as its condition, `timeout-minutes: 10`, `contents: write` and `actions: read`, and the one inline step of `main`, which takes `.github/workflows/build-apk/push-verification-metadata.sh` and the comparison from the base commit. | **dependency-verification T8**, as far as the job needs *verification metadata* and its output `changed`, and its script lies in `.github/workflows/` | §7 |
| T7 | **The hand-over in the write mode:** after an *accepted* comparison, `build` uploads the written file as `verification-metadata` (7 days, `overwrite: true`) and then fails in the step *Merge the deps-verify pull request instead*. | — | §4.1 |
| T8 | **`report-verification-metadata.sh` is deleted.** The job summary lists the comparison's lines and no diff. | **dependency-verification T7**, as far as the job reports the diff with that script; **dependency-verification M9**, as far as the job summary holds the diff | §5 |
| T9 | **The push script and its test move unchanged** apart from the paths that depend on their folder (§7.2). | — | §7.2 |
| T10 | **Four test jobs in `tests.yml`** in the shape of `sign-helper`: `metadata-comparison`, `metadata-push`, `verification-canary`, `build-system-change` (§8). `build-system-change.sh` has its own test. | — | §8 |
| T11 | **`build` has `timeout-minutes: 60`.** | — | §4.1 |
| T12 | **Documentation** as §11. | — | §11 |
| T13 | **Facts to verify** as §13. | — | §13 |

## 1. Overview

```
build-apk.yml   push to main · pull_request · workflow_dispatch
  build            checkout (merge commit, fetch-depth 2)
                   Find build-system changes ─► mode
                     normal  push, manual run, pull request without a build-system change
                     strict  own or fork pull request with a build-system change
                     write   Dependabot pull request with a build-system change
                   canary · Check the configuration                         every mode
                   normal: keystore, Build, test and lint, upload logging-unsigned, reports
                   strict: compare base ↔ PR file ─► five strict runs ─► upload logging- and nolog-unsigned, reports
                   write:  five write runs ─► compare base ↔ written file ─► accepted: upload verification-metadata, fail
  build-nolog      push and manual LOGGING=off only                          as on main
  sign             needs build; not in write mode                             signs logging-unsigned
  sign-nolog       needs build, build-nolog; after build-nolog or strict build signs nolog-unsigned
  combine          both signing jobs succeeded                                keltkey-dev-apks
  push verification metadata   needs build; write mode, accepted, Dependabot pull request; no checkout, no Gradle
```

`build` remains the required check and reports on every run. The strict and write runs are steps of `build`, not a
job of their own: a required check that is skipped counts as passed, so the decision and its consequences must happen
inside the job that the check names.

The comparison stays `compare-verification-metadata.sh`, and CI runs the base commit's copy of it (M15); the five task sets stay in
`update-verification-metadata.sh`, which gains a strict mode. The push job keeps its script, its permissions and its
rules; only its place, its `needs` and its condition change. The script tests move to `tests.yml`.

**Technology stack (locked):** GitHub Actions YAML; Bash with `git`, GNU `grep -E` and `sed` for the new script on
`ubuntu-latest`; the Bash 3.2 and BSD-compatible `update-verification-metadata.sh`; Gradle 9.9.2's dependency
verification; the actions already pinned in `build-apk.yml` (`actions/checkout`, `actions/setup-java`,
`android-actions/setup-android`, `gradle/actions/setup-gradle`, `actions/upload-artifact`,
`actions/download-artifact`) at the same SHAs. No new action, secret, variable or permission.

## 2. Files

| File | Change |
|---|---|
| `.github/workflows/build-apk.yml` | the mode, the step conditions, the uploads, the signing conditions, the push job, the timeout (§4, §7) |
| `.github/workflows/verification-metadata.yml` | deleted (M2) |
| `.github/workflows/build-apk/build-system-change.sh` (new, executable) | `mode` and `compare` (§3, §5) |
| `.github/workflows/build-apk/build-system-change-test.sh` (new, executable) | its test (§12) |
| `.github/workflows/push-verification-metadata.sh` → `.github/workflows/build-apk/push-verification-metadata.sh` | moved, paths (§7.2) |
| `.github/workflows/push-verification-metadata-test.sh` → `.github/workflows/build-apk/push-verification-metadata-test.sh` | moved, paths (§7.2) |
| `.github/workflows/report-verification-metadata.sh` | deleted (T8) |
| `docs/scripts/update-verification-metadata.sh` | `--verify`, `--no-compare`, no `--report` (§6) |
| `docs/scripts/compare-verification-metadata.sh`, `docs/scripts/verification-metadata-test.sh`, `.github/workflows/build-apk/verification-canary-test.sh` | header comments only: who runs them (§11) |
| `.github/workflows/tests.yml`, `.github/workflows/tests/changes.sh` | four test jobs (§8) |
| `TECHNICAL.md`, `FORKING.md`, `TESTS.md` | §11 |

## 3. The mode (M1–M5, M11, M12, T1)

`build-system-change.sh mode` reads `GITHUB_EVENT_NAME` and `GITHUB_OUTPUT` from the runner, `GITHUB_REPOSITORY`,
and `PR_AUTHOR`, `HEAD_REF` and `HEAD_REPO`, which the step sets in `env:` from `github.event.pull_request.user.login`,
`.head.ref` and `.head.repo.full_name`. It takes no other argument.

1. **Not a pull request** (`GITHUB_EVENT_NAME` other than `pull_request`): `build-system-changed=false`,
   `mode=normal`, logged as "Not a pull request: the normal build (verification-in-build-apk M11, M12)."; no `git`
   call.
2. **The changed files:** `git diff --name-only --no-renames HEAD^1 HEAD`. The checkout is the merge commit
   `refs/pull/‹n›/merge` with `fetch-depth: 2`, so `HEAD^1` is the base commit it merges into; `signing-certificates.yml`
   relies on the same checkout. When `git diff` fails, the script logs `::warning::git diff failed; this pull request
   is treated as a build-system change.` and counts it as one.
3. **The match:** a path is a build-system change when it matches one of these expressions. They are not anchored at
   the start and allow a closing quote, so that a path that `git` prints quoted (with non-ASCII or special
   characters, between `"`) still matches, and a nested match (for example `tools/test-apps/probe/gradle.properties`)
   can only add strict runs:
   `gradle/libs\.versions\.toml"?$`, `gradle/verification-metadata\.xml"?$`, `gradle/wrapper/`, `\.gradle\.kts"?$`,
   `buildSrc/`, `gradle\.properties"?$`, `docs/scripts/update-verification-metadata\.sh"?$`,
   `docs/scripts/compare-verification-metadata\.sh"?$`, `docs/scripts/aapt2-all-os\.init\.gradle\.kts"?$`. Each matching
   path is logged as `build-system change: ‹path›`; the prefix keeps a crafted path from starting a workflow command.
4. **The Dependabot test:** `PR_AUTHOR` is `dependabot[bot]`, `HEAD_REF` matches `^dependabot/[A-Za-z0-9._/-]+$`,
   and `HEAD_REPO` equals `GITHUB_REPOSITORY`. Anything else is not a Dependabot pull request, so a doubt leads to the
   strict mode, never to the write mode.
5. **The mode:** no build-system change → `normal`; a build-system change and a Dependabot pull request → `write`;
   otherwise → `strict`. The script writes `build-system-changed=true|false` and `mode=…` to `GITHUB_OUTPUT` and logs
   both lines.

The decision runs the pull request's own copy of the script, like every other step of a `pull_request` run. It is not
a security boundary (§9).

## 4. The job `build` (M3–M6, M11–M16, T2, T5, T7, T11)

### 4.1 Steps

`build` gets `timeout-minutes: 60` (the write runs took about 18 minutes on `main`; the strict runs do the same
work without writing) and the job outputs `mode: ${{ steps.mode.outputs.mode }}` and
`verification-metadata: ${{ steps.compare-written.outputs.result }}`. *mode* below is `steps.mode.outputs.mode`.

| Step | Runs | Content |
|---|---|---|
| checkout | always | as on `main`, plus `fetch-depth: 2` |
| *Find build-system changes* (`id: mode`) | always | `build-system-change.sh mode` with `PR_AUTHOR`, `HEAD_REF`, `HEAD_REPO` in `env:` |
| setup-java, setup-android, *Install Android platform and build tools*, setup-gradle | always | as on `main` |
| *Verification canary* | always | as on `main` |
| *Check the configuration* | as on `main` | as on `main` |
| *Prepare the debug keystore* | mode `normal` and `APPLICATION_ID` empty | as on `main` |
| *Build, test and lint* | mode `normal` | as on `main` |
| *Compare the verification metadata with the base* (`id: compare-pr`) | mode `strict` | `build-system-change.sh compare` (§5), with the base commit's comparison |
| *Build every task set strictly* | mode `strict` | `docs/scripts/update-verification-metadata.sh --verify`, with `DEVELOPER_NAME`, `DEVELOPER_EMAIL`, `PR_NUMBER` and `PR_HEAD_SHA` in `env:` as for *Build, test and lint* |
| *Regenerate the verification metadata* | mode `write` | `docs/scripts/update-verification-metadata.sh --no-compare` |
| *Compare the regenerated verification metadata with the base* (`id: compare-written`) | mode `write` | `build-system-change.sh compare` (§5) |
| upload `keltkey-dev-logging-unsigned` from `app/build/outputs/apk/dev/*-unsigned.apk` | mode `normal` and `APPLICATION_ID` set | as on `main` |
| upload `keltkey-dev-logging-unsigned` from `build/verification-metadata/apks/logging/*-unsigned.apk` | mode `strict` and `APPLICATION_ID` set | `retention-days: 1`, `if-no-files-found: error` |
| upload `keltkey-dev-nolog-unsigned` from `build/verification-metadata/apks/nolog/*-unsigned.apk` | mode `strict` and `APPLICATION_ID` set | `retention-days: 1`, `if-no-files-found: error` |
| upload `verification-metadata` from `gradle/verification-metadata.xml` | mode `write` and `steps.compare-written.outputs.result == 'accepted'` | `retention-days: 7`, `overwrite: true`, `if-no-files-found: error` |
| *Merge the deps-verify pull request instead* | the same condition | `::error::` (below), exit 1 |
| upload `reports` | `always()` in mode `normal`; `success()` in mode `strict` | paths as on `main` |

Every condition without a status function has GitHub's implicit `success()`, so a failed step skips every later step
apart from the `reports` upload of the normal mode. That gives M6: after a refused comparison or a failed strict or
write run, the run uploads nothing.

**The error of the write mode** (two lines, `HEAD_REF` in `env:`): `::error::This Dependabot pull request lacks
checksums in gradle/verification-metadata.xml. The job push verification metadata pushes the regenerated file to
deps-verify/$HEAD_REF; merge the pull request from that branch instead of this one (verification-in-build-apk M13). If
this branch was edited by hand, comment @dependabot recreate.` (M16)
`HEAD_REF` matched the Dependabot pattern of §3, which is why the mode is `write`, so it holds only `A–Z a–z 0–9 . _ /
-`.

**Why the dev builds of the strict mode have the configuration variables.** The signing jobs sign only the unsigned
developer build `‹APPLICATION_ID›.dev`, so the strict runs must build what *Build, test and lint* builds. Without
`APPLICATION_ID` (fork pull requests) they build key-less, as the normal build does. Whether the dev builds with
`APPLICATION_ID` resolve anything the key-less generation does not record is F2 of §13.

**The write mode on a Dependabot pull request with a build-system change** builds the merge commit, as every
`pull_request` run of `build` does. Its metadata file is the base file, because Dependabot never changes the file,
so `build`'s comparison sees only the entries that the update needs. The file is append-only (M14): every comparison
refuses a removed entry, so the base file only grows. The written file is therefore a superset of the file of
Dependabot's head commit. The push job's comparison with that file accepts it, and it lists as additions both the
entries that the update needs and the entries that `main` gained since Dependabot's branch was created. The
deps-verify commit carries both. When the base has lost an entry that Dependabot's head commit still has (a one-off
cleanup that the maintainer merged by bypass, M14), or the base changed the allowed head after Dependabot's branch was
created (M15), the push job refuses what `build` accepted (§10).

### 4.2 Signing jobs and `combine` (M4, M5, T5)

| Job | `needs` | `if` |
|---|---|---|
| `sign` | `build` | `vars.APPLICATION_ID != '' && needs.build.outputs.mode != 'write'` (with the implicit `success()`) |
| `sign-nolog` | `[build, build-nolog]` | `!cancelled() && vars.APPLICATION_ID != '' && (needs.build-nolog.result == 'success' \|\| (needs.build.result == 'success' && needs.build.outputs.mode == 'strict'))` |
| `combine` | `[sign, sign-nolog]` | `!cancelled() && needs.sign.result == 'success' && needs.sign-nolog.result == 'success'` |

The steps of all three jobs stay. `sign` is skipped in the write mode, where no APK is uploaded, also when that mode's
`build` passes with *unchanged*. `sign-nolog` downloads `keltkey-dev-nolog-unsigned` by name, which `build-nolog` (push
and manual runs with `LOGGING` off) or the strict `build` uploads; both never happen in the same run, because
`build-nolog` never runs on a pull request. `combine` names the results explicitly instead of relying on the implicit
`success()`, which also takes skipped jobs earlier in the chain of `needs` into account, and `build-nolog` is skipped
on every pull request. The two conditions that start with `!` are written as `${{ … }}`, because YAML reads a
leading `!` as a tag.

On a push and a manual run the jobs behave as on `main`. On an own pull request in the strict mode, both signing jobs
run and `combine` uploads `keltkey-dev-apks`. A fork pull request has no `APPLICATION_ID`, so it uploads no APK and
none of the three runs.

## 5. The comparison with the base (M4–M7, M14, M15, T3, T8)

`build-system-change.sh compare` takes no other argument and reads `GITHUB_OUTPUT` and `GITHUB_STEP_SUMMARY`.

1. Check `git rev-parse --verify --quiet HEAD^1`; when it fails, the base commit is missing from the clone:
   `::error::The base commit is not available.`, `result=refused`, exit 1. Then write
   `git show HEAD^1:docs/scripts/compare-verification-metadata.sh` and `git show HEAD^1:gradle/verification-metadata.xml`
   to two temporary files under `RUNNER_TEMP` (or `TMPDIR`). When the first fails:
   `::error::The base commit has no docs/scripts/compare-verification-metadata.sh.`; when the second fails:
   `::error::The base commit has no gradle/verification-metadata.xml.`; each gives `result=refused` and exit 1. The
   script logs "Comparing with docs/scripts/compare-verification-metadata.sh of the base commit ‹sha›." with the full
   SHA of `HEAD^1`.
2. Run `bash ‹base comparison› ‹base file› gradle/verification-metadata.xml` and keep its output and exit status. The
   comparison holds no path of its own, so its copy runs from the temporary folder. It prints only names that passed
   its format check (dependency-verification T4), so its lines may go to the log and the summary.
3. Act on the status:

| Status | `result` | Log and summary | Annotation | Exit |
|---|---|---|---|---|
| 0 | `unchanged` | "gradle/verification-metadata.xml is unchanged against the base." | `::notice::` with that text | 0 |
| 10 | `accepted` | the comparison's lines: the `added …` lines and, when the schema version differs, `schema version changed` | `::notice::gradle/verification-metadata.xml adds ‹n› checksums to the base. See the job summary.`, where ‹n› is the number of lines that start with `added ` | 0 |
| 1, 2 | `refused` | "Refused (dependency-verification M5):" and the `refused: …` lines (for 2, the comparison's usage message) | `::error::gradle/verification-metadata.xml was refused against the base (reasons: ‹n›). See the job summary.`, where ‹n› is the number of lines that start with `refused: `, or 1 when there is none (the usage message) | 1 |

The script removes its temporary files on exit. It never writes the metadata file.

Because the comparison comes from the base commit (M15), a pull request that changes
`compare-verification-metadata.sh` is judged by the base's rules, and its own rules take effect only after the merge.
Two kinds of pull request are therefore always refused, and the strict runs do not run for them: one that removes an
entry (M14), and one that changes the allowed head, because the base's constant still holds the old head. Both are
merged only by the maintainer's bypass (§11).

In the strict mode NEW is the pull request's file, as merged into the base; an own pull request that changes a
dependency without updating the file passes the comparison as *unchanged* and then fails in the strict runs on the
missing checksums. In the write mode NEW is the file the write runs wrote.

The job summary has no diff of the file: for an own pull request the pull request shows it, and for a Dependabot pull
request the deps-verify pull request does. `report-verification-metadata.sh` therefore has no use and is deleted.

## 6. `update-verification-metadata.sh` (M4, M5, M7, T4)

Usage: `docs/scripts/update-verification-metadata.sh [--verify | --no-compare]`; anything else prints the usage and
exits 2. The script stays Bash 3.2 and BSD compatible and keeps `LC_ALL=C`. Its header comment describes the three
uses. The five task sets are written once and called with one of two Gradle prefixes: `./gradlew --no-daemon
--refresh-dependencies --write-verification-metadata sha256` (write) or `./gradlew --no-daemon --refresh-dependencies`
(strict). Every call is logged with `> ` and its full command line, as now.

| | Without an option (local) | `--no-compare` (CI, write mode) | `--verify` (CI, strict mode; also locally) |
|---|---|---|---|
| Gradle prefix | write | write | strict |
| Build variables | `APPLICATION_ID`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL`, `LOGGING`, `PR_NUMBER`, `PR_HEAD_SHA` unset, as now | the same | only `LOGGING` is unset; the caller's other variables stay set for all five calls, and call 4 overrides `APPLICATION_ID`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL` and `LOGGING` as now |
| Calls 1–4 | as now | as now | as now; after call 2 every `app/build/outputs/apk/dev/*-logging*.apk` is copied to `build/verification-metadata/apks/logging/`, after call 3 every `app/build/outputs/apk/dev/*-nolog*.apk` to `…/nolog/` (both folders are emptied first) |
| Call 4 (release) | `LOGGING=off APPLICATION_ID=app.keltkey DEVELOPER_NAME="Dependency verification" DEVELOPER_EMAIL=placeholder@example.invalid` | the same | the same |
| aapt2 call | only for versions that lack a jar, as now | the same | always, for every aapt2 version the file lists; a file without an aapt2 component fails with "gradle/verification-metadata.xml lists no aapt2 version." and exit 1 |
| Metadata file | compared with the previous file, restored on refusal or failure, as now | left as written, not compared, not restored | never written |
| End | as now | "The verification metadata was regenerated; the caller compares it." exit 0 | "All five task sets passed in strict mode. The dev APKs are in build/verification-metadata/apks/." exit 0 |
| A Gradle call fails | as now | exit with Gradle's status | exit with Gradle's status |

In the strict prefix Gradle verifies every artifact it resolves against the committed file and fails on a missing
or different checksum; `--refresh-dependencies` makes it download and verify POMs, BOMs and parents again, as the
generation does, instead of trusting a warm cache. `resolveAapt2AllOs` in a strict build resolves the three jars of
each listed version, so a missing or wrong macOS or Windows checksum fails the run on Linux. The dev APKs are copied
by their suffix because both dev builds write to the same output folder, and the sign action needs exactly one file
per artifact.

The dev APK with logging comes from call 2 with `LOGGING` unset, which is the dev build with logging (the build's
default for dev builds), named `‹APPLICATION_ID›.dev-logging-unsigned.apk` when `APPLICATION_ID` is set.

`--report DIR` goes: its only user was `verification-metadata.yml`. The local behaviour without an option is
unchanged, so the steering file's instructions stay correct.

## 7. The push job (M5, M8, M13, T6, T9)

### 7.1 The job

```yaml
  # Dependabot pull requests only; no code of the pull request, no Gradle, no action (dependency-verification M10, T8;
  # verification-in-build-apk M5). It runs although build failed, because build fails on purpose after handing over
  # the file (M13).
  push-verification-metadata:
    name: push verification metadata
    needs: build
    if: >-
      !cancelled() &&
      needs.build.outputs.verification-metadata == 'accepted' &&
      github.event_name == 'pull_request' &&
      github.event.pull_request.user.login == 'dependabot[bot]' &&
      startsWith(github.event.pull_request.head.ref, 'dependabot/') &&
      github.event.pull_request.head.repo.full_name == github.repository
```

`timeout-minutes: 10`, `permissions: contents: write, actions: read`, and the one step of `main`'s job with its
`env:` and its four lines; the `git checkout` names `.github/workflows/build-apk/push-verification-metadata.sh` and
`docs/scripts/compare-verification-metadata.sh` from `BASE_SHA` and runs the first from the clone. The comment
about the accepted short-term risk of dependency-verification M12 moves with it, and the job's comment gains the
GitHub-side rules of §11. The workflow's top-level
`permissions: contents: read` stays; only this job raises its token.

The output `verification-metadata` is set only by the write mode's comparison, so it is empty in every other mode.
The job relies on the outputs of a failed `build` being available (F1 of §13).

### 7.2 The moved scripts

`push-verification-metadata.sh` finds the comparison at `../../../docs/scripts/compare-verification-metadata.sh`
relative to itself and takes the clone three folders above itself as its default `REPO_DIR`.
`push-verification-metadata-test.sh` finds the repository root three folders above itself. Their header comments
name their new paths and say that `tests.yml` and the maintainer run the test. Nothing else changes.

**A run whose base commit precedes this change** (a re-run of an older Dependabot run) uses the workflow of its
original run, which still has `verification-metadata.yml`, so it is unaffected. A new run of a Dependabot pull request
whose `github.event.pull_request.base.sha` lacks the new path fails the `git checkout` of the push job and pushes
nothing; `@dependabot rebase` gives a new run on the current `main`.

## 8. `tests.yml` (M8, T10)

Four jobs in the shape of `sign-helper` (`needs: changes`, `if: needs.changes.outputs.‹job› == 'true'`,
`permissions: contents: read`, `timeout-minutes: 10`, checkout without credentials, one step):

| Job | Step | Command | Runs when a path matches |
|---|---|---|---|
| `metadata-comparison` | *Test the comparison* | `docs/scripts/verification-metadata-test.sh` | `docs/scripts/(compare-verification-metadata\|verification-metadata-test)\.sh$` |
| `metadata-push` | *Test the push script* | `.github/workflows/build-apk/push-verification-metadata-test.sh` | `\.github/workflows/build-apk/push-verification-metadata(-test)?\.sh$`, `docs/scripts/compare-verification-metadata\.sh$` |
| `verification-canary` | *Test the canary* | `.github/workflows/build-apk/verification-canary-test.sh` | `\.github/workflows/build-apk/verification-canary(-test)?\.sh$` |
| `build-system-change` | *Test the build-system change script* | `.github/workflows/build-apk/build-system-change-test.sh` | `\.github/workflows/build-apk/build-system-change(-test)?\.sh$`, `docs/scripts/compare-verification-metadata\.sh$` |

The push test and the build-system change test run the real comparison, so they also run when it changes.
`changes.sh` gets one block per job, starting from `$all` like the others, and its output line writes all eight
outputs; its header comment lists them. `changes` gets the four outputs, and `tests` gets the four jobs in its
`needs`. Every new job runs on a manual run and when `tests.yml` or `.github/workflows/tests/` changed, through
`$all`.

## 9. Security properties

- **The push job is the boundary**, as before. It has the only write permission, runs no code of the pull request and
  no Gradle, takes its scripts from the base commit, and treats `build`'s output and the artifact as untrusted: it
  validates the artifact as data and compares it again with the file of Dependabot's head commit (dependency-verification
  §6.3). `build` runs the pull request's Gradle build, so a dependency's code could set the output or change the file
  before the upload; that changes nothing the push job accepts.
- **`build` gets nothing new:** `contents: read`, no secret (post-build-signing M14), the same configuration
  variables. The write mode gives `build` no privilege; it only changes which steps run.
- **The comparison comes from the base commit** in `build` and in the push job (M15), so a pull request that changes
  `compare-verification-metadata.sh` cannot change how its own metadata file is judged.
- **Own and fork pull requests decide their own mode.** A `pull_request` run uses the merge commit's workflow and
  scripts, so a pull request could edit `build-system-change.sh` or `build-apk.yml` and skip the strict mode or the
  comparison. The
  strict mode is a check of honest changes; the maintainer's review of the pull request is the boundary, as for the
  canary and the settings check (dependency-verification §5.5). A Dependabot pull request changes only dependency
  files, so it runs `main`'s scripts.
- **A run the maintainer triggers on a Dependabot pull request with a build-system change** (*Update branch*, a
  re-run) is in the write mode too, because the mode depends on the pull request's author and branch, not on the
  actor: it builds key-less and uploads no APK (M5).
- **Event values** reach scripts only through `env:`; `HEAD_REF` is checked against the Dependabot pattern before
  the write mode, and changed paths are logged only behind a prefix.

## 10. Errors

| Operation | Failure | Kind | Result | Logged |
|---|---|---|---|---|
| mode: `git diff` | fails (for example a missing parent) | recoverable | counted as a build-system change: `strict` or `write` | `::warning::` |
| mode: writing `GITHUB_OUTPUT` | fails | fatal | step and `build` fail, nothing uploaded | the shell's message |
| compare: base commit | `HEAD^1` missing from the clone | fatal | `result=refused`, step and `build` fail, no strict run, nothing uploaded, no push | `::error::The base commit is not available.` |
| compare: base file | missing in `HEAD^1` | fatal | `result=refused`, step and `build` fail | `::error::` |
| compare: base comparison | `docs/scripts/compare-verification-metadata.sh` missing in `HEAD^1` | fatal | `result=refused`, step and `build` fail, no strict run, nothing uploaded, no push | `::error::` |
| compare | refused or usage | fatal | `result=refused`, step and `build` fail, no strict run, nothing uploaded, no push | `::error::` with the count; reasons in log and summary |
| compare, strict mode | a pull request removes an entry or changes the allowed head | fatal (refused, M14, M15) | `build` fails, no strict run; after review and local verification the maintainer merges it by bypassing the required check `build` (§11) | `::error::` with the count; `refused: removed …` or `refused: the configuration of NEW is not the allowed one` in log and summary |
| compare | accepted, strict mode | not a failure | the strict runs follow | `::notice::`; `added` lines in the summary |
| compare | accepted, write mode | deliberate failure (M13) | artifact uploaded, then *Merge the deps-verify pull request instead* fails `build`; push job runs | `::error::` of §4.1 |
| compare | unchanged | not a failure | strict: the strict runs follow; write: `build` passes, nothing uploaded | `::notice::` |
| strict runs | a Gradle call fails (missing or wrong checksum, test, lint, settings check) | fatal | `build` fails, nothing uploaded | Gradle's output |
| strict runs | the file lists no aapt2 version | fatal | `build` fails, nothing uploaded | the script's message |
| write runs | a Gradle call fails | fatal | `build` fails, no comparison, nothing uploaded, no push | Gradle's output |
| upload of an unsigned APK | no file | fatal | `build` fails (`if-no-files-found: error`) | the action's error |
| `sign`, `sign-nolog` | as on `main` (post-build-signing, sign-javascript-action) | as on `main` | as on `main` | as on `main` |
| `combine` | a signing job skipped cleanly on a pull request without the secrets, so one APK is missing | fatal for `combine` only | `combine` fails; `build` is unaffected | *Check both APKs* |
| push job | every failure of dependency-verification §6.4 | as there | as there | as there |
| push job | the base commit lacks `.github/workflows/build-apk/push-verification-metadata.sh` | fatal | job fails, nothing pushed; `@dependabot rebase` repairs | git's message |
| push job | the artifact equals the file of Dependabot's head commit (someone pushed the file onto Dependabot's branch) | not a failure | nothing pushed; `build` stays failed (M13); comment `@dependabot recreate` on the pull request (M16) | the push script's notice "verification-metadata.xml is already current on Dependabot's branch." |
| push job | the artifact is refused against the file of Dependabot's head commit (the base lost an entry, or changed the allowed head, after Dependabot's branch was created) | fatal | job fails, nothing pushed; `build` has already failed with the pointer to the deps-verify branch; `@dependabot rebase` repairs | the push script's `::error::` and summary |

## 11. Documentation (T12)

- **`TECHNICAL.md`, *Dependency verification*:** the bullet *CI: the workflow `verification-metadata.yml`* becomes
  *CI: the modes of `build`*: the definition of a build-system change and its file list (M1); the three modes and
  what each runs (§4.1), including that a push and a manual run always build normally (M11, M12); that an own pull
  request with a build-system change must carry the updated file, because CI no longer offers it as an artifact; the
  push job in `build-apk.yml` and that a Dependabot pull request's `build` fails with the pointer to the deps-verify
  pull request (M13). *Refusal rules* names the local script, `build` and the push job as the users of the
  comparison, and says that CI runs the base commit's copy of it (M15). It adds: "A pull request that removes an entry
  or changes the allowed head fails `build` in the comparison, and the strict runs do not run." It then describes the
  procedure for a deliberate head change: one reviewed pull request changes the constant in
  `compare-verification-metadata.sh` and the head of the file together; it is verified locally with
  `docs/scripts/update-verification-metadata.sh --verify`; the maintainer merges it after review by bypassing the
  required check `build` (M15). It says that the file is append-only and that CI has no pruning path; a one-off manual
  cleanup is possible in the same way, as a reviewed commit verified locally and merged by the maintainer's bypass
  (M14). The bullet *When Dependabot updates its branch* gains: do not push onto `dependabot/…` branches; if it
  happened, comment `@dependabot recreate`, which rebuilds the pull request and overwrites the edits; closing the pull
  request or deleting the branch would stop Dependabot from recreating it (M16). The bullet on required checks becomes: require the jobs `build` of `build-apk.yml` and `tests` of
  `tests.yml`; both report on every push and pull request. The M16 bullet adds that a run on a Dependabot pull request
  with a build-system change uploads no APK (M5). The bullet *A missing checksum* says that CI adds Gradle's report to
  the `reports` artifact of a normal-mode run, and that a failed strict run uploads nothing (M6): the job log holds
  Gradle's failure message, which names each failing artifact. *Updating the file* gains: `--verify` runs the five
  task sets strictly, without writing the file, and fails on a missing or different checksum, as `build` does for a
  pull request with a build-system change; `--no-compare` is for CI.
- **`TECHNICAL.md`, *Getting an APK without building*:** a pull request run with a build-system change from a branch
  of this repository also produces `keltkey-dev-nolog-apk` and `keltkey-dev-apks`. A Dependabot run with a
  build-system change uploads no APK.
- **`TECHNICAL.md`, *Dev and release builds*, CI paragraph:** the sentence on `verification-metadata.yml` goes; the
  sentence "The workflow `build-apk.yml` has five jobs:" says six jobs, and its list gains the push job; the
  description of `build-apk.yml` names the modes, the push job and that a strict pull request run also signs the dev
  build without logging and combines both APKs. The description of `tests.yml` lists the four new jobs with their
  commands and paths (§8). The sentence that ends "it is the one check to require" names `build` of `build-apk.yml`
  and `tests` of `tests.yml` as the checks to require. The layout sentence drops the exception for the scripts of
  `verification-metadata.yml`.
- **`TECHNICAL.md`, *Specs*:** the row "— | Dependency-verification metadata in build-apk.yml |
  `verification-in-build-apk`".
- **`FORKING.md`:** the bullet *A pull request that adds or changes a dependency* says to run
  `docs/scripts/update-verification-metadata.sh` and commit the file, and that CI's `build` fails on missing checksums
  for such a pull request; the artifact `verification-metadata` is no longer mentioned there.
- **Header comments:** `compare-verification-metadata.sh`, `update-verification-metadata.sh`,
  `verification-metadata-test.sh` and `verification-canary-test.sh` name `build` of `build-apk.yml`, the push job and
  `tests.yml` where they now name the job *verification metadata*.
- **`tests.yml`:** the header comment and the comment of the job `tests` say that `tests` and `build` of
  `build-apk.yml` are the required checks (verification-in-build-apk M2).
- **`build-apk.yml`:** the push job's comment also carries the GitHub-side rules of `verification-metadata.yml`'s
  header that `build-apk.yml` does not state yet: *Allow GitHub Actions to create and approve pull requests* stays
  off, and no `workflow_run` checks out pull request code (dependency-verification T17).
- **`TESTS.md`:** checks 376–384 with ⬜, and the summary paragraph's not-run list gains the clause "and 376–384
  (verification metadata in build-apk, not run yet; 376–379 on GitHub before the merge, 380–384 after it)". Checks
  339, 341, 342, 343, 345, 350 and 373 of earlier specs name the workflow `verification-metadata` or its job
  *verification metadata*; each list entry gets a short note. For 342: "*(Since spec verification-in-build-apk,
  `build` refuses a changed checksum in the comparison before any Gradle run and uploads nothing;
  `verification-metadata.yml` is gone.)*". For 339: "*(Since spec verification-in-build-apk, `build` runs the write
  mode and fails with the pointer to the deps-verify branch; the push job is in `build-apk.yml`.)*". For the others:
  "*(Since spec verification-in-build-apk, its work runs in `build-apk.yml`, and `verification-metadata.yml` is
  gone.)*". Their `device-test.md` files stay as they are.

## 12. Testing

| What | How | Where |
|---|---|---|
| `build-system-change.sh mode` | `build-system-change-test.sh`: a temporary git repository with a base commit and a merge commit per case, the script run with fake `GITHUB_*`, `PR_AUTHOR`, `HEAD_REF`, `HEAD_REPO` and a temporary `GITHUB_OUTPUT`. Cases: `push` and `workflow_dispatch` (`normal`, `false`, no `git` call needed: run outside a repository); a pull request changing only `README.md` (`normal`); one case per path of M1, among them `tools/test-apps/probe/gradle.properties` and `app/build.gradle.kts` (`strict`, `true`, the `build-system change:` line); a `*.gradle.kts` path with a non-ASCII character, which `git` prints quoted (`strict`); a Dependabot pull request with a change (`write`) and without one (`normal`); `dependabot[bot]` with the branch `feature/x`, with `dependabot/a b`, and with another head repository (`strict`); a clone without the parent commit (`strict`, the warning) | `tests.yml`, by hand |
| `build-system-change.sh compare` | the same test, with the base and merge commits holding metadata files built from the committed file's head: identical (`unchanged`, exit 0); one new component (`accepted`, exit 0, the `added` line in the summary); a changed checksum (`refused`, exit 1, the reason in the summary); a removed entry (`refused`, exit 1); a merge commit whose own comparison is edited to exit 0 while its file has a changed checksum (`refused`: the base's comparison decides); a base without the file, and a base without the comparison (`refused`, exit 1); a clone without the parent commit (`refused`, exit 1, "The base commit is not available."); an unknown subcommand (exit 2) | `tests.yml`, by hand |
| `update-verification-metadata.sh --verify` | in the sandbox on the change's tree: passes, the two APK folders are filled, `git status --porcelain` is clean; on a scratch branch with one aapt2 `-osx.jar` entry removed, it fails in the aapt2 call (acceptance criterion 4) | the implementation |
| `update-verification-metadata.sh` without an option and with `--no-compare` | without an option twice: "unchanged" (acceptance criterion 5); `--no-compare` once: exit 0, file unchanged | the implementation |
| The moved tests | `verification-metadata-test.sh`, `push-verification-metadata-test.sh`, `verification-canary-test.sh` pass | `tests.yml`, by hand |
| The workflows | `actionlint` and `check-jsonschema --builtin-schema vendor.github-workflows` on `build-apk.yml` and `tests.yml` when available; the `grep` checks of acceptance criteria 1 and 2; a check that every script path named in a workflow exists and is executable | the implementation |
| On GitHub | checks 376–379 before the merge, 380–384 after it (device-test.md) | GitHub |

No Gradle test is added; the scripts need Bash, and the gate also runs on Windows for forks.

## 13. Facts to verify (T13)

| # | Fact | How | If it does not hold |
|---|---|---|---|
| F1 | A job's outputs are available to a dependent job also when the job failed after setting them ([Workflow syntax, `jobs.<job_id>.outputs`](https://docs.github.com/en/actions/reference/workflows-and-actions/workflow-syntax#jobsjob_idoutputs): outputs are evaluated on the runner at the end of each job) | check 381, on the first Dependabot pull request with a build-system change | the push job is skipped and nothing is pushed: stop and ask the maintainer |
| F2 | The strict runs with `APPLICATION_ID` set resolve nothing that the key-less write runs do not record | check 377 on this change's pull request (an own pull request with a build-system change, because it changes `update-verification-metadata.sh`) | the strict runs fail on a missing checksum: stop and ask the maintainer |
| F3 | `resolveAapt2AllOs` resolves in a strict build and fails on a missing macOS or Windows checksum | acceptance criterion 4 in the sandbox | stop and ask the maintainer |
| F4 | `fetch-depth: 2` on the merge commit makes `HEAD^1` available | check 377 (the mode step logs the changed paths) | as `signing-certificates.yml` relies on it, re-check that job; stop and ask the maintainer |
