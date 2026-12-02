# Requirements: weekly updates of the pinned lists

Related: [design](design.md) ("M*n*", "T*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md)

## Introduction

KeltKey ships two lists as pinned files that it never downloads at runtime: Google's privileged-browser list,
`app/src/main/res/raw/privileged_apps.json`, and the Public Suffix List, `app/src/main/res/raw/public_suffix_list.dat`.
Until now both were updated by hand, and `TECHNICAL.md` recorded the date and SHA-256 of each copy. After this change a
scheduled GitHub Actions workflow downloads both lists every week. When either differs from the copy on `main`, the
workflow pushes one commit with the new file(s) to the branch `list-update/pinned-lists` and opens an issue whose title
tells how urgent the update is. The maintainer opens the pull request from the issue's link; the normal CI runs on it.
The app does not change.

The maintainer's decisions are recorded in the [design's decision log](design.md#0-decision-log-authority), which is
the authority.

## Glossary

- **Browser list:** `app/src/main/res/raw/privileged_apps.json`, a verbatim copy of
  <https://www.gstatic.com/gpm-passkeys-privileged-apps/apps.json>.
- **PSL:** `app/src/main/res/raw/public_suffix_list.dat`, a verbatim copy of
  <https://publicsuffix.org/list/public_suffix_list.dat>, its ICANN and PRIVATE sections.
- **Pinned copy:** the file of a list in the tree of `main`'s tip at the time of the run.
- **Pair:** a (package name, SHA-256 certificate fingerprint) pair of an entry of type `android` in the browser list:
  `info.package_name` and one `info.signatures[].cert_fingerprint_sha256` (M4, T7).
- **Production pair:** a pair with at least one signature entry whose `build` is not `"userdebug"` (or missing). Only
  these pairs are accepted on production (`user` build) phones, because androidx.credentials skips `userdebug`
  signatures unless the phone is a `userdebug` build (M4).
- **Rule:** a PSL line as the app's parser reads it: trimmed, cut at its first space or tab, neither empty nor starting
  with `//` (T7).
- **Update branch:** `list-update/pinned-lists`, the only branch the workflow writes (M3, T1).
- **Update issue:** an open issue created by `github-actions[bot]` whose body holds the marker
  `<!-- list-update/pinned-lists -->` (M5, T9).
- **Class:** CRITICAL, IMPORTANT or normal, the urgency of an update (M4).

## Requirements

### Requirement 1: The workflow

1. A new workflow `.github/workflows/update-pinned-lists.yml` SHALL run on a weekly `schedule` and on
   `workflow_dispatch` without inputs (M2).
2. Its default permissions SHALL be `permissions: {}`. Its one job SHALL have exactly `contents: write` and
   `issues: write`, and no other permission (in particular no `pull-requests`) (M2).
3. It SHALL use no secret, and the job SHALL use no action (`uses:`); it runs only `git`, `gh`, `curl`, `python3` and
   the repository's scripts (M2, T3).
4. No `run:` SHALL contain `${{`; inline scripts SHALL stay at about five lines, longer logic SHALL live in files
   under `.github/workflows/` (T2, T3).
5. The scripts' tests SHALL run in the job before the update; a failing test SHALL fail the run before any download.
   The test SHALL not write to the job's summary, SHALL not create annotations from its sample runs, and SHALL not
   depend on the working directory (T3, T12).

### Requirement 2: Download and comparison

1. Each run SHALL download both lists from their sources over HTTPS and compare each, byte for byte, with its pinned
   copy (M3, T4).
2. A list that cannot be downloaded, or whose download or pinned copy is malformed, SHALL fail the run with an error
   naming the list and the reason, and nothing SHALL be pushed for that list; the other list SHALL still be processed
   (M7, T5, T6, T8).
3. A browser list is malformed when it is larger than 1 MiB, is not UTF-8, does not parse as JSON, has a duplicate key
   or a non-finite number, or lacks the structure the app's parser needs (T5).
4. A PSL is malformed when it is larger than 4 MiB, is not UTF-8, holds a NUL byte, does not have each of the four
   section markers exactly once and in order, or has a section without a rule (T6).
5. The workflow SHALL never write the content of a download to the run's log (T11).

### Requirement 3: Classification and commit

1. When at least one list differs, the workflow SHALL build one commit whose parent is `main`'s tip and whose tree is
   `main`'s tree with the differing list file(s) replaced by the downloads, byte for byte (M3, T1).
2. Its subject SHALL be the class prefix followed by the normal subject (M4, T7):
   - `CRITICAL: ` when a pair of the pinned browser list is missing from the new one (an entry removed, or a
     fingerprint of a listed package changed), or when a pair that production phones accept in the pinned list is
     no longer accepted by them in the new one (its only non-`userdebug` signature entries became `userdebug` or
     were removed; see *Production pair*);
   - otherwise `IMPORTANT: ` when the new PSL has a rule that the pinned PSL lacks (ICANN or PRIVATE);
   - otherwise no prefix.
3. The normal subject SHALL be `Update the privileged-browser list`, `Update the Public Suffix List`, or
   `Update the privileged-browser list and the Public Suffix List` (T7).
4. The commit body SHALL list every removed and added pair, every pair that is now accepted on `userdebug` builds
   only (under *Now userdebug only (refused on production phones)*), and every removed and added rule, and say for a
   list that changed without such a difference that only other parts of the file changed (M4, T7).
5. Author and committer SHALL be `github-actions[bot]` (T1).

### Requirement 4: Branch and issue

1. The workflow SHALL push only to `refs/heads/list-update/pinned-lists`, never to `main` or another branch, and never
   force-push (M6, T1).
2. When no list differs, it SHALL push nothing and create or change no issue (M6, T10).
3. When a list differs and the update branch does not exist, it SHALL push the commit to the update branch (M3).
4. When the update branch exists and both list files of its tip equal the files the run would commit, it SHALL do
   nothing: no push, no issue change (M6).
5. When the update branch exists and differs, it SHALL delete it and push the new commit to it (M6).
6. After a push, it SHALL update the title and body of the open update issue, or open one if there is none. The title
   SHALL be the commit subject; the body SHALL hold the changed entries, the link that opens a pull request from the
   update branch, and what to do (M5, M6, T9).
7. When a list failed and the update branch exists, the run SHALL leave the branch and the issue unchanged. When a
   list failed and the branch does not exist, a change of the other list SHALL be pushed and reported as in 3 and 6
   (T8).

### Requirement 5: Reporting

1. The job summary SHALL state per list whether it is unchanged, changed (with the class and the entries) or failed
   (with the reason), and link to the update branch, the issue and the pull-request link when they exist (M5, T11).
2. Every failure SHALL be a `::error::` annotation naming the list or the operation; outcomes without failure SHALL be
   `::notice::` or, for an update branch that waits although no list differs from `main` and no list failed,
   `::warning::`; a run with a failed list gives no such warning (T8, T10, T11).

### Requirement 6: Documentation

1. `TECHNICAL.md` SHALL no longer state a pinning date or a SHA-256 of either list (M8).
2. *Updating the privileged-browser list* and *Updating the Public Suffix List* SHALL describe the weekly workflow,
   the classes, what to do with the issue, and the manual `curl` fallback (M8, T13).
3. *Release procedure (Google Play)* SHALL get the step that the pinned lists are current before each release: the last
   run of *update-pinned-lists* is green and no `list-update/pinned-lists` branch waits (M9).
4. The note on the ruleset after the repository is public SHALL say that this workflow's token also has
   `contents: write` until the ruleset on `main` exists, as an accepted short-term risk (M10).
5. The *Specs* table SHALL have a row for `pinned-list-updates`; `TESTS.md` SHALL list checks 348–352 (M1).

## Non-functional requirements

1. The scripts are written for Bash 3.2 with BSD or GNU tools and Python 3.8 or later with its standard library only,
   with `LC_ALL=C`, so the test runs on the runner and on the maintainer's Mac (T2).
2. A run finishes within 15 minutes; it needs no Android SDK, Java or Gradle.
3. No hash of a list and no upstream version is recorded anywhere in the repository (M8).

## Acceptance criteria

1. `.github/workflows/update-pinned-lists-test.sh` passes on Linux, and on macOS with Bash 3.2 where available.
2. The test covers, with sample files: an entry removed from the browser list → CRITICAL; a fingerprint of a listed
   package changed → CRITICAL; a signature's `build` changed from `release` to `userdebug` → CRITICAL; a rule added to the PSL → IMPORTANT; a browser entry added → normal; a rule removed →
   normal; both lists identical → no commit and no issue; both lists changed → the highest class; every malformed input
   of design §5 → failure with nothing pushed for that list.
3. The test covers the branch and issue rules of Requirement 4 against a local bare repository, including that `main`
   and an unrelated branch keep their tips in every case, that a branch tip lacking a list file counts as different,
   and that the outer job summary is unchanged after the test.
4. `update-pinned-lists.yml` has `permissions: {}` at the top, exactly `contents: write` and `issues: write` on its
   job, no `uses:`, no `secrets.`, no `pull-requests`, and no `run:` containing `${{`.
5. `grep -nE '2026-10-10|2026-11-29|0891ee25|09b3c047' TECHNICAL.md` prints nothing.
6. `TECHNICAL.md` has the release step of M9 and the note of M10; its *Specs* table has the row; `TESTS.md` and
   `device-test.md` hold checks 348–352.
7. `git grep -nE 'FIND-[0-9]+|threat.?model'` prints nothing.
8. The gate `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug` passes unchanged, and the pull
   request's CI (`build-apk`, `verification-metadata`) passes.
9. A `workflow_dispatch` run on this change's branch either reports that both lists are current or pushes one commit
   to `list-update/pinned-lists` with a classified subject and opens the update issue (check 348).

## Out of scope

- Creating a pull request from the workflow; the repository setting *Allow GitHub Actions to create and approve pull
  requests* stays off (M5).
- A hash test, a recorded hash, date or upstream commit of either list (M8).
- A fallback source for either list (T4, design §12 F1).
- Closing a stale update issue or deleting a stale update branch automatically; the maintainer does both (T10).
- The ruleset on `main`; it is a step after the repository is public (dependency-verification M12).
- Any change to the app, to how it reads the lists, or to `FORKING.md`.
