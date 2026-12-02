# KeltKey — Design: weekly updates of the pinned lists

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [on-device-passkeys design](../on-device-passkeys/design.md) · [public-suffix-list design](../public-suffix-list/design.md) · [dependency-verification design](../dependency-verification/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M10**, its technical decisions **T1–T14**. Decisions of
earlier specs are always qualified with their spec folder name.

## 0. Decision log (authority)

### Maintainer decisions

| # | Decision | Overrules |
|---|---|---|
| M1 | **This spec folder** with its four files and this decision log, written and reviewed before the implementation; one row in `TECHNICAL.md`'s *Specs* table; the manual checks continue the global numbering after the highest number in `TESTS.md`, 347, so they are **348–352**. | — |
| M2 | **A workflow `.github/workflows/update-pinned-lists.yml`** keeps both pinned lists current: triggers `schedule` (weekly) and `workflow_dispatch`; no secret; `permissions: {}` at the top; its one job gets only `contents: write` and `issues: write`, no `pull-requests` permission; the repository setting *Allow GitHub Actions to create and approve pull requests* stays off; no action in the job, only preinstalled tools. | **public-suffix-list M1**, as far as the Public Suffix List is updated by hand and automated updates are a later topic; **on-device-passkeys §5**, as far as `privileged_apps.json` is updated only by hand with `curl` |
| M3 | **The workflow downloads both lists** (`https://www.gstatic.com/gpm-passkeys-privileged-apps/apps.json`; `https://publicsuffix.org/list/public_suffix_list.dat`, ICANN and PRIVATE sections) and compares each byte for byte with its pinned copy. On any difference it pushes **one** branch `list-update/pinned-lists` with **one** commit holding the new file(s) verbatim. | — |
| M4 | **The commit subject is classified;** when both lists change in one commit, the highest class wins. **CRITICAL** when a (package name, SHA-256 fingerprint) pair of the browser list is removed; a changed fingerprint of a listed package counts as a removal plus an addition. Also **CRITICAL** when a pair that production (`user` build) phones accept is no longer accepted by them: a pair is accepted there when at least one of its signature entries has a `build` other than `"userdebug"`, because androidx.credentials skips `userdebug` signatures unless the phone is a `userdebug` build. So CRITICAL = (old pairs − new pairs ≠ ∅) or (prod(old) − prod(new) ≠ ∅), with prod(x) = the (package, fingerprint) pairs of the `android` entries' signatures whose `build` is not `"userdebug"`; the body lists such pairs under *Now userdebug only (refused on production phones)*. **IMPORTANT** when the Public Suffix List gains a rule (ICANN or PRIVATE; comments and whitespace do not count). **Normal** otherwise (browser entries added, rules removed, comment or format changes). The body lists the added and removed entries. | — |
| M5 | **After the push, the workflow opens an issue** with the commit subject as its title, the added and removed entries, and the link that opens the pull request from the branch (GitHub pre-fills the single commit's subject as the pull request's title). It creates no pull request; the maintainer opens it, and the normal CI runs on it. | — |
| M6 | **Existing branch and issue.** If the new download equals the waiting branch's content, the workflow does nothing (no new issue). If it differs, it deletes the branch and pushes it fresh, and updates the title and body of the open update issue instead of opening a second one; if there is none, it opens one. It never pushes to `main` or any other branch and never force-pushes. | — |
| M7 | **A source that cannot be downloaded, or a malformed file** (for example JSON that does not parse, or a Public Suffix List without the ICANN or PRIVATE markers), fails the run with a clear error, and nothing is pushed for that list. | — |
| M8 | **No hash test and no recorded upstream commit.** The pinning dates and SHA-256 values of both lists are removed from `TECHNICAL.md`; the history is in `git log`. The two *Updating the …* sections describe the weekly workflow and the manual `curl` fallback. | **public-suffix-list M1**, as far as the list's date and SHA-256 are stated in `TECHNICAL.md`; **public-suffix-list T1**, as far as the pinned copy is the list of one stated date, size and SHA-256; **public-suffix-list T10**, as far as *Updating the Public Suffix List* states the date and SHA-256; **on-device-passkeys §5**, as far as the download date and SHA-256 of `privileged_apps.json` are recorded |
| M9 | **The release procedure gets a step:** before each release, the pinned lists are current: the last run of the workflow is green and no `list-update/…` branch waits. | — |
| M10 | **`TECHNICAL.md`'s note on the ruleset after the repository is public** says that this workflow's token also has `contents: write` until the ruleset on `main` exists; accepted short-term. | — |

### Technical decisions

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **One combined branch, `list-update/pinned-lists`,** the only ref the workflow writes. Its commit has `main`'s tip at the run as its only parent and `main`'s tree with the changed list file(s) replaced; author and committer `github-actions[bot]`; built with git plumbing in a temporary index. | — | §4 |
| T2 | **Three new files in `.github/workflows/`:** `update-pinned-lists.sh` (Bash: download, git, `gh`, summary), `compare-pinned-lists.py` (Python 3.8+ standard library: validation, classification, texts, finding the issue) and `update-pinned-lists-test.sh` (the test). Bash 3.2 compatible, `LC_ALL=C`, executable. | — | §2, §4, §5 |
| T3 | **The workflow's job has three `run:` steps and no `uses:`:** clone the repository and check out the three scripts of the run's commit (`GITHUB_SHA`); run the test; run the update. Cron `23 5 * * 1`; concurrency group `update-pinned-lists` without cancelling; 15 minutes timeout. | — | §3 |
| T4 | **The downloads** use `curl` with HTTPS only (also for redirects), TLS 1.2 or later, 120 seconds per attempt, three retries and the size limit of the list (1 MiB browser list, 4 MiB Public Suffix List). There is no fallback source. | — | §4 |
| T5 | **A browser list is valid** when it is UTF-8 JSON without a duplicate key or non-finite number, a top-level object whose `apps` is an array of objects with a string `type`, where each `android` entry has an object `info` with an Android package name `package_name` and an array `signatures` of objects with a `cert_fingerprint_sha256` of 32 colon-separated upper-case hex bytes and an optional string `build`, and at least one `android` entry exists. Entries of another type are accepted and ignored, as androidx.credentials 1.6.0 ignores them. | — | §5.1 |
| T6 | **A Public Suffix List is valid** when it is UTF-8 without a NUL byte, has each of the four lines `// ===BEGIN ICANN DOMAINS===`, `// ===END ICANN DOMAINS===`, `// ===BEGIN PRIVATE DOMAINS===`, `// ===END PRIVATE DOMAINS===` exactly once and in that order, and each section holds at least one rule. | — | §5.2 |
| T7 | **The comparison** works on exact strings: pairs from `android` entries only (`build` is not part of a pair; it only decides whether a pair is in prod(x) of M4), rules read like the app's parser (`PublicSuffixList.parseRules`) from the whole file, without IDN conversion. Subjects: `Update the privileged-browser list`, `Update the Public Suffix List`, `Update the privileged-browser list and the Public Suffix List`, prefixed `CRITICAL: ` or `IMPORTANT: `. | — | §5.3, §7 |
| T8 | **Each list is processed on its own.** A failed list keeps its file from `main` in the commit; the other list is still committed and pushed when no update branch exists. When a list failed and an update branch exists, the run leaves the branch and the issue unchanged. A run with a failed list exits 1. | — | §4, §6 |
| T9 | **The update issue** is the open issue with the lowest number that `github-actions[bot]` created and whose body holds `<!-- list-update/pinned-lists -->`; pull requests are skipped. The issue is created with `POST /repos/{repo}/issues` and updated with `PATCH /repos/{repo}/issues/{n}` through `gh api`. Its body is at most 65,536 characters; downloaded entries stand in fenced code blocks. | — | §5.5, §6, §7 |
| T10 | **No difference and no failed list while the update branch exists** pushes nothing and changes no issue; the run ends with a `::warning::` that names the branch and asks to delete it and close the issue. | — | §6 |
| T11 | **Reporting:** the job summary holds the per-list outcome, the report of §7 and the links; failures are `::error::`, outcomes `::notice::`; downloaded content never goes to the log, only to the job summary, the commit and the issue. | — | §4, §7, §8 |
| T12 | **One shell test, `update-pinned-lists-test.sh`,** with inline sample files, a local bare repository as `origin` and stub `curl` and `gh` commands on `PATH`; it runs in the job before the update and by hand, and nothing of its script runs reaches the job's summary or annotations. No Gradle test. | — | §9 |
| T13 | **Documentation:** the two *Updating the …* sections of `TECHNICAL.md` rewritten, the release step as a paragraph *Before each release* ahead of the numbered steps, the M10 sentence at the end of the sub-bullet *After the repository is public*, the *Specs* row, and checks 348–352 in `TESTS.md`. | — | §10 |
| T14 | **Facts to verify first** (task 1): §12 lists what the design relies on and what to do if a fact does not hold. | — | §12 |

## 1. Overview

Every Monday, and whenever the maintainer selects *Run workflow*, the job *update pinned lists* downloads both lists,
checks that each download and each pinned copy on `main` is well formed, and compares them byte for byte. When both
are equal it reports so and stops. When one or both differ, a Python script classifies the change and writes the
commit message and a Markdown report; the Bash script builds one commit on `main`'s tip with the new file(s), pushes
it to `list-update/pinned-lists`, and opens or updates the update issue whose title is the commit subject. The issue
is the maintainer's notification and holds the link that opens the pull request; that pull request is the
maintainer's, so CI runs on it with the dev key as on any other.

The app, its tests and the existing workflows do not change. `TECHNICAL.md` loses the dates and SHA-256 values of
both lists and describes the workflow instead.

**Technology stack (locked):** GitHub Actions on `ubuntu-latest` without any action; Bash compatible with Bash 3.2
and BSD or GNU tools, run with `LC_ALL=C`; Python 3.8 or later, standard library only (`json`, `re`, `argparse`,
`pathlib`); `git`, `curl` and the `gh` CLI (`gh api` only, version 2.48 or later for `--slurp`) as preinstalled on the
runner; the GitHub REST API for issues. No new secret, no PAT or GitHub App, no Gradle change, no new dependency.

## 2. Files

| File | Change |
|---|---|
| `.github/workflows/update-pinned-lists.yml` (new) | the workflow (M2, T3) |
| `.github/workflows/update-pinned-lists.sh` (new, executable) | the update (T1, T4, T8–T11) |
| `.github/workflows/compare-pinned-lists.py` (new, executable) | validation, classification, texts, finding the issue (T5–T7, T9) |
| `.github/workflows/update-pinned-lists-test.sh` (new, executable) | the test (T12) |
| `TECHNICAL.md` | §10 |
| `TESTS.md` | checks 348–352 and the summary line (M1) |

## 3. The workflow (M2, T3)

```yaml
name: update-pinned-lists

# Keeps app/src/main/res/raw/privileged_apps.json and public_suffix_list.dat current (pinned-list-updates M2-M7).
# It pushes only list-update/pinned-lists and opens or updates one issue; it creates no pull request, and the
# setting "Allow GitHub Actions to create and approve pull requests" stays off. No secret, no action.
on:
  schedule:
    - cron: "23 5 * * 1"   # Mondays, 05:23 UTC
  # No inputs. The scripts come from the dispatched branch; the base is always main (T1).
  workflow_dispatch:

# The job sets its own permissions (M2).
permissions: {}

concurrency:
  group: update-pinned-lists
  cancel-in-progress: false

jobs:
  # Its only write permissions are contents: write and issues: write; until the ruleset on main exists (a step after
  # the repository is public), the token could push to main: an accepted short-term risk (M10).
  update-pinned-lists:
    name: update pinned lists
    runs-on: ubuntu-latest
    timeout-minutes: 15
    permissions:
      contents: write
      issues: write
    steps:
      - name: Fetch the scripts
        env:
          GH_TOKEN: ${{ github.token }}
        run: |
          gh auth setup-git
          git clone --quiet --no-checkout --filter=blob:none "$GITHUB_SERVER_URL/$GITHUB_REPOSITORY.git" "$RUNNER_TEMP/repo"
          git -C "$RUNNER_TEMP/repo" checkout --quiet "$GITHUB_SHA" -- .github/workflows/update-pinned-lists.sh .github/workflows/compare-pinned-lists.py .github/workflows/update-pinned-lists-test.sh

      - name: Test the scripts
        run: '"$RUNNER_TEMP/repo/.github/workflows/update-pinned-lists-test.sh"'

      - name: Update the pinned lists
        env:
          GH_TOKEN: ${{ github.token }}
        run: '"$RUNNER_TEMP/repo/.github/workflows/update-pinned-lists.sh"'
```

The test step gets no token. `gh auth setup-git` writes a credential helper into the runner's global git
configuration; the test sets its own `HOME`, so its git commands do not see it. The test also gives every script run
its own job summary, temporary folder and `GITHUB_*` values and captures its output, so the real job summary and the
run's annotations hold nothing from the test (§9). The repository is cloned without
blobs (`--filter=blob:none`), as in dependency-verification T8; the update script fetches the blobs it reads.

A scheduled run starts from `main`. A dispatched run takes the scripts of the dispatched branch, which is how a change
to the scripts is tried before its merge (check 348); its base is still `main` (T1). The workflow takes no input, in
line with dependency-verification M18.

## 4. The update script (T1, T4, T8, T10, T11)

`.github/workflows/update-pinned-lists.sh`, `set -euo pipefail`, `LC_ALL=C`.

**Inputs:** `GITHUB_REPOSITORY`, `GITHUB_SERVER_URL`, `GITHUB_RUN_ID`, `GITHUB_STEP_SUMMARY`, `RUNNER_TEMP`, and
`GH_TOKEN` (read by `gh` and the credential helper). For the test only: `REPO_DIR` (default: the clone the script lies
in, two folders above it).

**Constants:**

| Key | Path | Source | Limit | Label |
|---|---|---|---|---|
| `browser` | `app/src/main/res/raw/privileged_apps.json` | `https://www.gstatic.com/gpm-passkeys-privileged-apps/apps.json` | 1,048,576 bytes | privileged-browser list |
| `psl` | `app/src/main/res/raw/public_suffix_list.dat` | `https://publicsuffix.org/list/public_suffix_list.dat` | 4,194,304 bytes | Public Suffix List |

`branch=list-update/pinned-lists`, `base=main`, `marker='<!-- list-update/pinned-lists -->'`, bot name
`github-actions[bot]`, bot e-mail `41898282+github-actions[bot]@users.noreply.github.com` (as in
`push-verification-metadata.sh`), exported as `GIT_AUTHOR_*` and `GIT_COMMITTER_*`. A work folder from
`mktemp -d "$RUNNER_TEMP/pinned-lists.XXXXXX"`, removed by an `EXIT` trap.

**Steps:**

1. **Inputs.** `GITHUB_REPOSITORY` matches `^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$`, `GITHUB_RUN_ID` `^[0-9]+$`,
   `GITHUB_SERVER_URL` `^https://[A-Za-z0-9.-]+$`; otherwise fatal.
2. **Base.** `git fetch --quiet origin refs/heads/main`, `base_sha` from `FETCH_HEAD`; failure is fatal.
3. **Each list**, `browser` first, sets the list's state to `unchanged`, `changed` or `failed` (with a reason):
   1. `git show "$base_sha:$path"` into `pinned-$key`; a missing file → `failed`.
   2. Download into `new-$key`:
      `curl --fail --silent --show-error --location --proto =https --proto-redir =https --tlsv1.2 --max-time 120 --retry 3 --retry-delay 10 --max-filesize $limit --output "$work/new-$key" "$url"`.
      A non-zero exit → `failed`, with curl's own message from stderr (one line).
   3. `compare-pinned-lists.py check $key pinned-$key`; exit 1 → `failed`, "The pinned copy of the ‹label› on main is
      malformed: ‹reason›."
   4. `compare-pinned-lists.py check $key new-$key`; exit 1 → `failed`, "The downloaded ‹label› is malformed:
      ‹reason›. Nothing is pushed for it."
   5. `cmp -s` of both files → `unchanged` or `changed`.

   Each failure is printed as `::error::` at once; the loop goes on with the next list (T8).
4. **No change.** When no list is `changed`: if no list failed, run
   `git ls-remote origin refs/heads/list-update/pinned-lists`; if the branch exists, emit
   `::warning::list-update/pinned-lists exists although main holds the current lists; delete the branch and close its
   issue.` (T10). If a list failed, do not run that check and emit no warning; the branch stays as it is (T8). Write
   the summary (§7.3) and exit 1 if a list failed, else 0.
5. **Classify.** `compare-pinned-lists.py compare "$work/out" --run-url "$run_url"` with `--browser pinned new` and
   `--psl pinned new` for each list that is not `failed`. It writes `class`, `message` and `report.md` (§5.3, §7).
   An exit other than 0 is fatal.
6. **Tree and commit.** In a temporary index (`GIT_INDEX_FILE`): `read-tree $base_sha`; for each `changed` list
   `hash-object -w new-$key` and `update-index --cacheinfo 100644,$blob,$path`; `write-tree`;
   `commit-tree $tree -p $base_sha -F "$work/out/message"`. The wanted blobs are `rev-parse "$tree:$path"` of both
   paths.
7. **Branch** (§6). `git ls-remote origin refs/heads/list-update/pinned-lists`:
   - exists and a list failed → `::notice::` that the waiting branch is left unchanged because a list failed; summary;
     exit 1 (T8);
   - exists → `git fetch --quiet origin $tip`; the tip's blob of each path is
     `tip_blob=$(git rev-parse --verify --quiet "$tip:$path" || true)` (`--quiet` still exits 1 for a missing path,
     which would end the `set -e` script), empty when the path is missing at the tip, and a missing path counts as
     different; if the tip's blob equals the wanted blob for both paths →
     `::notice::list-update/pinned-lists already holds this update.`; summary; exit 0 (M6);
   - exists and differs → `git push --quiet origin --delete refs/heads/list-update/pinned-lists`, then
     `git push --quiet origin $commit:refs/heads/list-update/pinned-lists`; `recreated=1` (M6);
   - missing → `git push --quiet origin $commit:refs/heads/list-update/pinned-lists`.
8. **Issue** (§6, §7.2). `gh api --paginate --slurp "repos/$GITHUB_REPOSITORY/issues?state=open&per_page=100"`
   piped into `compare-pinned-lists.py find-issue` gives the issue number or nothing. Write the body file, then either
   `gh api --method PATCH "repos/$GITHUB_REPOSITORY/issues/$n" -f title="$subject" -F body=@"$body" --jq .html_url` or
   `gh api --method POST "repos/$GITHUB_REPOSITORY/issues" -f title="$subject" -F body=@"$body" --jq .html_url`.
   `$subject` is the first line of `message`.
9. **Summary** (§7.3), `::notice::` with the branch and the issue URL; exit 1 if a list failed, else 0.

The script pushes to no other ref; the only ref names it writes are the constant above.

## 5. The comparison script (T5–T7, T9)

`.github/workflows/compare-pinned-lists.py`, shebang `#!/usr/bin/env python3`, standard library only, Python 3.8+.
It never prints file content: its error reasons name only positions, entry numbers and fixed texts. Exit status: 0
success, 1 malformed input, 2 usage.

- `check browser|psl FILE`: validates FILE (§5.1, §5.2); on failure prints the reason to stderr and exits 1.
- `compare OUT --run-url URL [--browser OLD NEW] [--psl OLD NEW]`: validates all given files (exit 1 like `check`),
  compares (§5.3) and writes `OUT/class` (`none`, `normal`, `important` or `critical`), `OUT/message` and
  `OUT/report.md` (§7). With class `none`, `message` and `report.md` are empty.
- `find-issue`: reads the JSON of `gh api --paginate --slurp` from stdin (an array of pages, each an array of issues;
  a flat array is accepted too) and prints the number of the update issue of T9, or nothing. JSON that does not parse
  exits 1.

### 5.1 The browser list (T5)

The reasons, checked in this order; entry and signature numbers count from 1:

| Condition | Reason |
|---|---|
| more than 1,048,576 bytes | larger than 1 MiB |
| the file starts with the UTF-8 byte-order mark `EF BB BF` | starts with a byte-order mark |
| not strict UTF-8 | not UTF-8 |
| `json.loads` fails | not valid JSON (line ‹l›, column ‹c›: ‹JSON error message›) |
| a key twice in one object (`object_pairs_hook`) | a duplicate key in an object |
| `NaN`, `Infinity` or `-Infinity` (`parse_constant`) | a non-finite number |
| the top level is not an object, or `apps` is missing or not an array | the top level is not an object with an array apps |
| an entry is not an object, or its `type` is missing or not a string | entry ‹n› is not an object with a string type |
| an `android` entry's `info` is missing or not an object | entry ‹n› has no object info |
| `package_name` missing, not a string, or not matching `^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+$` | entry ‹n› has no valid package_name |
| `signatures` missing or not an array | entry ‹n› has no array signatures |
| a signature is not an object, or `cert_fingerprint_sha256` is missing or not matching `^[0-9A-F]{2}(:[0-9A-F]{2}){31}$` | signature ‹m› of entry ‹n› has no fingerprint of 32 colon-separated upper-case hex bytes |
| `build` present and not a string | signature ‹m› of entry ‹n› has a build that is not a string |
| no entry of type `android` | no entry of type android |

The structure is what androidx.credentials 1.6.0's `PrivilegedApp.extractPrivilegedApps` reads (checked in its
bytecode): `apps` → `getString("type")`, only `"android"` entries → `info` → `getJSONArray("signatures")` →
`getString("cert_fingerprint_sha256")`, `optString("build")`, and a signature with build `userdebug` is skipped
unless the phone itself is a `userdebug` build (`createFromJSONObject(info, true)`; the comparison is exact and
case-sensitive), then `getString("package_name")`. A file that passes is therefore one the app can read. The upper-case form is the form of every fingerprint in the pinned copy; another form
fails the run so the maintainer decides, rather than an update that could stop matching. Unknown keys are ignored.

### 5.2 The Public Suffix List (T6)

| Condition | Reason |
|---|---|
| more than 4,194,304 bytes | larger than 4 MiB |
| not strict UTF-8 | not UTF-8 |
| a NUL byte | a NUL byte |
| a marker line missing (a line equal to it after removing a trailing `\r`) | the line ‹marker› is missing |
| a marker line more than once | the line ‹marker› appears more than once |
| the markers not in the order BEGIN ICANN, END ICANN, BEGIN PRIVATE, END PRIVATE | the section markers are out of order |
| no rule between BEGIN and END ICANN | the ICANN section has no rule |
| no rule between BEGIN and END PRIVATE | the PRIVATE section has no rule |

The marker texts are fixed strings of the script, so naming them prints no file content. An HTML error page fails at
the first missing marker.

### 5.3 Comparison and class (M4, T7)

- **Pairs.** For each entry with `type == "android"` and each of its signatures:
  `(info.package_name, cert_fingerprint_sha256)`, as exact strings. `removed = old − new`, `added = new − old`. A
  fingerprint change of a listed package is one removed and one added pair. `build` is not part of a pair.
- **Production pairs (M4).** `prod(x)` = `{(info.package_name, s.cert_fingerprint_sha256)}` for each `android`
  entry and each signature `s` with `s.get("build") != "userdebug"` (a missing `build` counts as production, as
  `optString` gives `""`). `userdebug_only = (prod(old) − prod(new)) ∩ new_pairs`: pairs still on the list that
  production phones no longer accept, for example a signature whose `build` changed from `release` to `userdebug`.
  Pairs of `prod(old) − prod(new)` that are not in `new_pairs` are already in `removed`. A pair that gains a
  non-`userdebug` signature (`userdebug` to `release`) is accepted on more phones, like an added browser, and is an
  "other" change, as is any other change of `build`, or a change of an entry of another type.
- **Rules.** Lines are `re.split(r"\r\n|\n|\r", text)`, as Kotlin's `lineSequence()`; each is `strip()`ped, then cut
  at its first space or tab, and skipped when empty or starting with `//`. This is `PublicSuffixList.parseRules` of the
  app without its IDN conversion. The set is taken from the whole file,
  so a rule that moves between the sections is neither added nor removed. `!` exception rules and `*.` wildcard rules
  are rules like any other. Comparing the text, not the IDN form, makes a rule rewritten from Unicode to its A-label
  form count as added: an IMPORTANT that is too cautious, never one that is missed.
- **Changed** means the bytes differ. A list that is byte-identical gives no section in the message.
- **Class:** `critical` if the browser list has a removed pair or a `userdebug_only` pair (that is,
  `removed` or `prod(old) − prod(new)` is not empty); else `important` if the PSL has an added rule; else
  `normal` if any list changed; else `none`.

### 5.4 Size of the report

`report.md` is at most 60,000 characters, so the issue body with its fixed parts (§7.2, under 2,000 characters) stays
under GitHub's limit of 65,536. Entry lines are added in the order of §7.1; once the next line would exceed the limit,
every list from there on ends with `… and ‹k› more` and the report ends with "*The report is cut here; the commit
message on `list-update/pinned-lists` lists every entry.*" The commit message is never cut.

### 5.5 Finding the update issue (T9)

An element counts when it is an object without a `pull_request` key, `state` is `open`, `user.login` is
`github-actions[bot]`, and `body` is a string with a line equal to the marker. The lowest `number` wins. Only issues of
the workflow token count, so an issue someone else writes with the marker is never changed.

## 6. Branch and issue rules (M3, M5, M6, T8, T10)

| Lists | Update branch | Push | Issue | Exit |
|---|---|---|---|---|
| all unchanged | missing | none | none | 0 |
| all unchanged | exists | none | none; `::warning::` (T10) | 0 |
| changed, none failed | missing | new branch | update the open update issue, else open one | 0 |
| changed, none failed | exists, both files equal | none | none | 0 |
| changed, none failed | exists, differs | delete, push fresh | update the open update issue, else open one | 0 |
| one changed, the other failed | missing | new branch with the changed list only | update the open update issue, else open one | 1 |
| one failed (the other changed or not) | exists | none | none | 1 |
| unchanged and failed | any | none | none | 1 |

**Why delete and push fresh.** A new commit on `main`'s tip keeps the branch at one commit (M3) and needs no
force-push (M6). Deleting the branch closes a pull request opened from it; the issue body then says to open a new one
from the same link. Commits pushed to the branch by hand are lost when it is recreated; `TECHNICAL.md` says so.
`GITHUB_TOKEN` cannot push a commit that changes `.github/workflows/`, but the commit's parent is `main`'s tip, so the
only new commit changes the list files alone.

**Why a failed list freezes a waiting branch (T8).** The run does not know that list's current content, so a recreated
branch could drop an update an earlier run found. A missing branch loses nothing, so the other list goes ahead.

**Why no issue when the branch already holds the update.** M6 says so; the issue of the earlier run still describes
the branch. If that earlier run pushed but failed to open the issue, its job summary holds the links; deleting the
branch and re-running opens the issue too.

## 7. Texts (M4, M5, T7, T9, T11)

### 7.1 The commit message

```text
‹subject›

Privileged-browser list (app/src/main/res/raw/privileged_apps.json):
Removed (package name, SHA-256 certificate fingerprint):
- com.example.gone 11:22:…
Now userdebug only (refused on production phones):
- com.example.debugged 55:66:…
Added (package name, SHA-256 certificate fingerprint):
- com.example.new 33:44:…

Public Suffix List (app/src/main/res/raw/public_suffix_list.dat):
Added rules:
- new.example
Removed rules:
- old.example

Workflow-Run: ‹server›/‹repository›/actions/runs/‹run id›
```

- The subject is `CRITICAL: `, `IMPORTANT: ` or nothing, followed by `Update the privileged-browser list`,
  `Update the Public Suffix List` or `Update the privileged-browser list and the Public Suffix List`, naming the
  changed lists.
- Only changed lists get a section, the browser list first. Empty *Removed*, *Now userdebug only* or *Added* lists
  are left out. A changed browser list without a removed, `userdebug_only` or added pair gets the line
  `No pair changed; only other parts of the file changed.`; a changed PSL without an added or removed rule gets
  `No rule changed; only other parts of the file changed.`
- Entries are sorted by code point; a pair is printed as package name, one space, fingerprint.

### 7.2 The issue

Title: the subject. Body:

```markdown
<!-- list-update/pinned-lists -->
‹report.md›

‹for a failed list: **The ‹label› could not be checked in this run** (see the run below); it is not part of this update.›

**Next step:** [open the pull request](‹server›/‹repository›/compare/main...list-update/pinned-lists?expand=1) from
the branch `list-update/pinned-lists`; GitHub fills in the commit subject as its title. Review the entries, wait for
CI and merge it. Write `Closes #‹this issue›` into the pull request's description, or close this issue after the merge.

‹when recreated: The branch was deleted and pushed anew with this update. A pull request opened from it before was
closed by that; open a new one with the link above.›

Workflow run: ‹server›/‹repository›/actions/runs/‹run id›
```

`report.md` (written by `compare`): one heading `### ‹label›` per list that was passed to `compare`, with `Unchanged.`
or the class line and the entries. The class line is `**CRITICAL**: a browser package loses a certificate fingerprint, or
keeps it for userdebug builds only; KeltKey on production phones refuses the builds signed with it once the app ships
this list.`, `**IMPORTANT**: new public suffixes; once
the app ships this list, KeltKey refuses them as rpId, except for a website on exactly that host.` or nothing for a
normal update. Entry lists stand in fenced code blocks (info string `text`) whose fence is
one backtick longer than the longest run of backticks in the block, at least three, so no downloaded text renders as
Markdown or mentions anyone.

### 7.3 The job summary

`### Pinned lists`, then one line per list: `unchanged`, `changed`, or `failed: ‹reason›`; then, when something was
committed, `report.md`, the branch name, the link of §7.2 and the issue URL; and the outcome sentence of §6 (for
example "list-update/pinned-lists already holds this update."). Downloaded content reaches the summary only through
`report.md`'s fenced blocks.

## 8. Error handling

Every failure is an `::error::` line in the log, written by the script with fixed text plus the list label, a reason
from §5 or the output of `git`, `curl` or `gh`, and the job ends with exit 1. Nothing is retried within the run apart
from curl's three retries; the next weekly run, or a re-run, starts from scratch.

| Operation | Failure | Recoverable? | Outcome |
|---|---|---|---|
| inputs (step 1) | an environment value does not match | no | fatal before any network access |
| fetch `main` | `git fetch` fails | no | fatal, nothing downloaded |
| pinned copy | `main` lacks the file, or it is malformed | per list | that list `failed`; the other goes on (T8) |
| download | DNS, TLS, HTTP ≥ 400, redirect to non-HTTPS, timeout, size limit | per list | that list `failed` with curl's message |
| validation | a reason of §5.1 or §5.2 | per list | that list `failed` with the reason |
| `compare` | exit other than 0 | no | fatal, nothing pushed |
| tree and commit | a git plumbing command fails | no | fatal, nothing pushed |
| `ls-remote`, fetch of the tip | fails | no | fatal, branch unchanged |
| delete the branch | rejected | no | fatal, branch unchanged |
| push after the delete | rejected | yes, by a re-run | fatal; the branch is gone and the next run pushes it as new; message says so |
| push of a new branch | rejected | no | fatal, nothing on GitHub changed |
| find or write the issue | `gh` fails (for example 403, 410 with issues turned off, a network error) | partly | fatal after the push; the summary holds the branch and the pull-request link; a re-run does nothing while the branch is unchanged (M6), so delete the branch and re-run to get the issue |
| the test step | a test fails | no | the run fails before any download |

## 9. Testing (T12)

`.github/workflows/update-pinned-lists-test.sh` runs in the job (§3) and by hand from any folder. It finds the scripts
through `$(cd "$(dirname "$0")" && pwd)` and does not depend on the working directory, which in the job is the empty
`$GITHUB_WORKSPACE`. It first prints `python3 --version` and the first line of `gh --version`, or `gh: not installed`
(F3; the test itself uses only its stub), then creates a temporary folder (`mktemp -d`, removed by an `EXIT` trap),
sets `HOME` to a folder in it, `GIT_CONFIG_NOSYSTEM=1`, `protocol.file.allow always`, and puts stub `curl` and `gh`
scripts first on `PATH`.

**Isolation from the job.** The test step inherits the job's `GITHUB_STEP_SUMMARY`, `RUNNER_TEMP` and `GITHUB_*`
values and its annotation channel, so:

- for every run of the update script, the test sets `GITHUB_STEP_SUMMARY` (a file of that case), `RUNNER_TEMP`,
  `GITHUB_REPOSITORY=o/r`, `GITHUB_RUN_ID=1`, `GITHUB_SERVER_URL=https://github.com` and `REPO_DIR` to its own values
  in its temporary folder, and unsets `GH_TOKEN`;
- the stdout and stderr of every script run (update script and `compare-pinned-lists.py`) go to a file in the
  temporary folder, and the case asserts on that file and on the case's summary file;
- the test itself prints only `ok ‹case›` or `FAIL ‹case›`, with fixed case names. On `FAIL` it prints the captured
  output between `::stop-commands::‹token›` and `::‹token›::`, where `‹token›` is 32 hex digits from
  `od -An -N16 -tx1 /dev/urandom | tr -d ' \n'`, so no `::error::` or `::warning::` of a fixture becomes an
  annotation, not even on a failing run;
- the last case asserts that the file at the outer `GITHUB_STEP_SUMMARY` (when set) has the same size and `cksum` as
  at the start of the test.

It exits 1 if any case failed, else 0. Sample files
are written by the test from small inline fixtures: a browser list in the real format with three packages (one with
two signatures, one of build `userdebug`) and a PSL with the MPL header, both sections and a few rules each.

- **The `curl` stub** writes the fixture named after the URL's last path segment (`apps.json`,
  `public_suffix_list.dat`) from a fixture folder to the `--output` file, or prints
  `curl: (22) The requested URL returned error: 404` and exits 22 when the fixture is missing. It records its
  arguments, so the test checks `--proto =https` and `--max-filesize`.
- **The `gh` stub** records every call and every `-F body=@file` body; for the issue list it prints a canned JSON file
  (default `[[]]`); for `POST` it prints `https://github.com/o/r/issues/42`, for `PATCH …/issues/‹n›` the URL of
  issue ‹n›; with `GH_STUB_FAIL=1` it prints an error and exits 1.
- **The repository:** a bare `origin` with `main` (both fixtures and a file under `.github/workflows/`) and a branch
  `other`, with `uploadpack.allowFilter true` and `uploadpack.allowAnySHA1InWant true`, and as `REPO_DIR` a clone
  `git clone --no-checkout --filter=blob:none "file://$tmp/origin.git"` (a `file://` URL, since a plain path makes a
  local clone that ignores the filter), so `REPO_DIR` is a real blob-less clone and the blob fetches of §4 run. Every case checks that `main` and `other` keep their tips and that no
  ref other than `list-update/pinned-lists` appeared.

**Classification**, through `compare-pinned-lists.py compare`:

| Case | Expected |
|---|---|
| both lists identical | class `none`, empty message |
| a browser entry removed | `critical`; subject `CRITICAL: Update the privileged-browser list`; the removed pairs listed |
| a fingerprint of a listed package changed | `critical`; the old pair removed, the new pair added |
| a browser entry added | `normal`; subject `Update the privileged-browser list` |
| a signature's `build` changed from `release` to `userdebug` (the package's only non-`userdebug` signature for that fingerprint) | `critical`; the pair listed under *Now userdebug only (refused on production phones)*; no *Removed* or *Added* list |
| a signature's `build` removed (missing counts as production) | `normal`; "No pair changed; …" |
| a signature's `build` changed from `userdebug` to `release`, or an entry of another type added | `normal`; "No pair changed; …" |
| a pair with two signature entries, `release` and `userdebug`, loses the `release` one | `critical`; *Now userdebug only* |
| a rule added to ICANN; one added to PRIVATE; an exception rule added | `important`; subject `IMPORTANT: Update the Public Suffix List` |
| a rule removed | `normal` |
| a comment or blank line changed; text after a rule's whitespace changed | `normal`; "No rule changed; …" |
| a rule moved from PRIVATE to ICANN | `normal` |
| browser entry removed and PSL rule added | `critical`; subject names both lists |
| browser entry added and PSL rule added | `important` |
| browser entry added and PSL rule removed | `normal` |
| a report over 60,000 characters | `report.md` cut with `… and ‹k› more` and the closing sentence; `message` complete |
| an entry holding a run of backticks | the fence is longer than the run |

**Malformed input**, through `check` (exit 1, the reason of §5 on stderr, and a sentinel string placed in the file
does not appear in the output): browser list over 1 MiB, invalid UTF-8, a BOM (reason "starts with a byte-order
mark"), invalid JSON, a duplicate key, `NaN`,
a top-level array, `apps` not an array, an entry without `type`, an `android` entry without `info`, a bad
`package_name`, `signatures` not an array, a lower-case fingerprint, a 31-byte fingerprint, a numeric `build`, no
`android` entry; PSL over 4 MiB, invalid UTF-8, a NUL byte, each marker missing, a marker twice, markers out of
order, an empty ICANN section, an empty PRIVATE section, an HTML page.

**`find-issue`:** no issue; a matching issue; the bot's issue without the marker; the marker in another user's issue;
a pull request with the marker; two matches (the lower number wins); a flat array; invalid JSON (exit 1).

**The update script**, against the bare repository:

| Case | Expected |
|---|---|
| downloads equal `main` | exit 0; no `list-update/pinned-lists`; no `gh` call |
| PSL with an added rule, no branch, no issue | exit 0; the branch has one commit with parent `main`, author `github-actions[bot]`, only the PSL path changed, its blob equal to the download; subject `IMPORTANT: …`; one `POST` with that title and a body holding the marker and the compare link |
| the same downloads again | exit 0; the tip unchanged; no `POST` or `PATCH` |
| another change, branch exists, the bot's update issue #7 open | exit 0; the branch recreated (new tip, one commit on `main`); `PATCH …/issues/7` with the new title; no `POST`; the body says the branch was recreated |
| the same, but #7 lacks the marker | a `POST` |
| browser download fails (stub 404), PSL changed, no branch | exit 1; `::error::` names the privileged-browser list; the branch holds only the PSL change; the issue body names the failed list |
| browser list malformed, PSL changed, branch exists | exit 1; the tip unchanged; no `POST` or `PATCH` |
| downloads equal `main`, branch exists | exit 0; the tip unchanged; `::warning::` names the branch |
| browser download fails, PSL equal to `main`, branch exists | exit 1; `::error::` names the privileged-browser list; no `::warning::`; the tip unchanged; no `gh` call |
| pinned copy on `main` malformed | exit 1; `::error::` names the pinned copy |
| `gh` fails after the push | exit 1; the branch pushed; the summary holds the compare link |
| a commit pushed by hand to the branch, download changed | the branch recreated without it |
| a commit pushed by hand to the branch deletes `public_suffix_list.dat`, then the same downloads as the run that pushed the branch | exit 0; the missing path counts as different; the branch recreated; both paths present at its tip |
| after all cases | the outer `GITHUB_STEP_SUMMARY` is unchanged |

The app's gate does not change: `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug`. A pull request
from the update branch runs it with the new lists, so a list the app's parser or its tests reject (for example
`PublicSuffixListTest`'s "no skipped rule") fails that pull request's CI.

The workflow file is checked with `actionlint` and `check-jsonschema --builtin-schema vendor.github-workflows` where
available, and with the `grep` checks of acceptance criterion 4.

## 10. Documentation (M8–M10, T13)

**`TECHNICAL.md` *Updating the privileged-browser list*** (replaces the section):

> `app/src/main/res/raw/privileged_apps.json` is a verbatim copy of Google's list,
> <https://www.gstatic.com/gpm-passkeys-privileged-apps/apps.json>. Like the Public Suffix List, it is kept current by
> the workflow `update-pinned-lists.yml` (spec `pinned-list-updates`):
>
> - **Every Monday** (and on *Run workflow*) it downloads both lists and compares each byte for byte with the copy on
>   `main`. On a difference it pushes one commit with the new file(s), unchanged, to the branch
>   `list-update/pinned-lists`, based on `main`, and opens an issue with the commit's subject as its title. The issue
>   is the notification: GitHub e-mails it to everyone who watches the repository's issues.
> - **The title tells the urgency.** `CRITICAL:` when a browser's package name and certificate fingerprint are no
>   longer on the list (removed, or the fingerprint changed), or stay on it only for `userdebug` builds (which
>   androidx.credentials ignores on production phones): once the app ships this list, KeltKey refuses that browser. `IMPORTANT:` when the Public Suffix List has new rules. No prefix otherwise (new browsers, removed rules,
>   comments). The issue and the commit message list every added and removed entry.
> - **What to do with the issue:** open the pull request with its link (GitHub fills in the title), review the
>   entries, wait for CI and merge; GitHub deletes the branch after the merge. Write `Closes #‹issue›` into the pull
>   request's description, or close the issue afterwards.
> - **A newer download while the branch waits** deletes the branch and pushes it anew with one commit, and the same
>   issue gets the new title and entries. Deleting the branch closes a pull request opened from it; open a new one.
>   Commits pushed to the branch by hand are lost then. An unchanged download changes nothing.
> - **A failure** (a source that cannot be downloaded, or a file that is not a valid list, such as JSON that does not
>   parse or a Public Suffix List without its section markers) fails the run, and nothing is pushed for that list; the
>   other list is still updated, unless a branch is already waiting, which then stays as it is.
> - **The job** has no secret, runs no action and has only `contents: write` and `issues: write`; it creates no pull
>   request, so *Allow GitHub Actions to create and approve pull requests* stays off. Its scripts are
>   `.github/workflows/update-pinned-lists.sh` and `compare-pinned-lists.py`; their test,
>   `.github/workflows/update-pinned-lists-test.sh`, runs before every update and by hand.
> - In a public repository, GitHub turns off scheduled workflows after 60 days without activity in the repository;
>   turn it on again under *Actions*.
>
> **By hand**, for example when the workflow fails:
>
> ```sh
> curl -fsSL -o app/src/main/res/raw/privileged_apps.json https://www.gstatic.com/gpm-passkeys-privileged-apps/apps.json
> ```
>
> Then commit the file.

**`TECHNICAL.md` *Updating the Public Suffix List*** (replaces the section):

> `app/src/main/res/raw/public_suffix_list.dat` is a verbatim copy of the [Public Suffix List](https://publicsuffix.org/),
> its ICANN and private sections, from <https://publicsuffix.org/list/public_suffix_list.dat>. The weekly workflow of
> [Updating the privileged-browser list](#updating-the-privileged-browser-list) keeps it current; an update with new
> rules is `IMPORTANT:`, because once the app ships it, KeltKey refuses a new public suffix as rpId, except for a
> website on exactly that host (spec `public-suffix-list`). The pull request's
> `./gradlew testDevDebugUnitTest` fails if a rule of the new list cannot be read.
>
> **By hand:**
>
> ```sh
> curl -fsSL -o app/src/main/res/raw/public_suffix_list.dat https://publicsuffix.org/list/public_suffix_list.dat
> ```
>
> Then run `./gradlew testDevDebugUnitTest` and commit the file.

**`TECHNICAL.md` *Release procedure (Google Play)*:** after the paragraph "Until that change exists, steps 2–6 cannot
be carried out, …" and before step 1, the paragraph:

> **Before each release:** check that the pinned lists are current: the last run of the workflow
> *update-pinned-lists* is green and no branch `list-update/pinned-lists` waits. Otherwise merge its pull request
> first (see [Updating the privileged-browser list](#updating-the-privileged-browser-list)).

It stands ahead of the numbered steps, so their numbers, which step 4's re-upload and check 286 cite, stay as they
are.

**`TECHNICAL.md` *Dependency verification*, *Rules on the GitHub side*:** append this sentence to the end of the
existing sub-bullet **After the repository is public:**, after "…the preinstalled `gh` and `git`.":

> The job *update pinned lists* of `update-pinned-lists.yml` also has `contents: write` (with `issues: write`) until
> that ruleset exists, so its token could push to `main` too; this is accepted short-term (spec `pinned-list-updates`
> M10), limited to the scripts of the run's commit and the preinstalled `curl`, `git`, `gh` and `python3`.

**`TECHNICAL.md` *Specs*:** the row "Weekly updates of the pinned lists" with the spec folder `pinned-list-updates`,
after `dependency-verification` (written with this spec).

**`TESTS.md`:** checks 348–352 with ⬜ (§13), and in the summary, after "336–347 (dependency verification, …)",
"and 348–352 (pinned-list updates, not run yet; 348 on GitHub on this change's branch before the merge, 349–351 by the
maintainer on this change's branch or on `main`, 352 after the merge)".

## 11. Security notes

- **Token.** `contents: write` and `issues: write` only. The scripts run from the commit the run was started on
  (`main` for the schedule, the dispatched branch for a manual run, which only someone with write access can start);
  they take no input, check out no pull request code and read the downloads only as data.
- **Refs.** The only ref written is the constant `refs/heads/list-update/pinned-lists`; deletion and push are two
  separate, unforced pushes.
- **Downloaded content** is parsed by Python's `json` and plain string handling, never executed or passed to a shell.
  It never reaches the log, so it cannot inject workflow commands; in the issue and the job summary it stands in
  fenced blocks. In the commit it is the file itself and the plain-text lists.
- **Issue changes** are limited to issues the bot created with the marker (§5.5).

## 12. Facts to verify first (T14)

| # | Fact | How | If it does not hold |
|---|---|---|---|
| F1 | Both sources answer `ubuntu-latest` runners with 200 and a valid list. The build sandbox cannot tell: its proxy refuses both hosts with 403. | the run of check 348 | stop and ask the maintainer; this spec has no fallback source |
| F2 | GitHub runs `workflow_dispatch` for a workflow that exists only on this change's branch, not yet on `main`. | the dispatch of check 348 (`gh api repos/‹repo›/actions/workflows/update-pinned-lists.yml/dispatches -f ref=pinned-list-updates`) | stop and ask the maintainer how to run check 348 before the merge |
| F3 | `ubuntu-latest` has `python3` ≥ 3.8 and `gh` ≥ 2.48 (`--slurp`). | the test step prints both versions | stop and ask |
| F4 | `GITHUB_TOKEN` with `contents: write` can delete and create `list-update/pinned-lists`, and with `issues: write` create and edit issues; issues are turned on in the repository. | checks 348 and 351 | stop and ask |
| F5 | Deleting the head branch closes an open pull request from it. | check 351 | correct §6 and the documentation |

## 13. Manual checks

Checks 348–352 of [device-test.md](device-test.md) run on GitHub; none needs a phone. Check 348 is one dispatched run
on this change's branch before the merge (F2); if it pushes, nobody opens a pull request from the update branch as
part of it. Checks 349–351 open and merge a pull request from the update branch, so the maintainer runs them, on this
change's branch or on `main`. Check 352 needs this change on `main`.
