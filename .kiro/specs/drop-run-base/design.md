# Design: drop-run-base, the Play version from the run number alone

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [spec conventions](../../steering/keltkey-specs.md) · [workflow rules](../../steering/keltkey-workflows.md) · [docs rules](../../steering/keltkey-docs.md) · [prepare-play design](../prepare-play/design.md) · [cloud-hsm-signing design](../cloud-hsm-signing/design.md) · [cloud-hsm-cleanup design](../cloud-hsm-cleanup/design.md)

The job `version` of `prepare-play-hsm.yml` stops adding `PLAY_UPLOAD_HSM_RUN_BASE` to the run number. The change
removes one parameter from three functions of `version.py`, drops one row from its summary and one variable from the
workflow step, updates the test's expectations, and removes the base from the documentation. No job, permission, pin
or setting changes. The stack is the existing one: Python 3.8+ standard library for the script and its `unittest`
test, and GitHub Actions YAML. In comments, the first citation of this spec is qualified (`drop-run-base M1`).

## Decision log

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MAY | **`versionCode` = `PLAY_VERSION_CODE_OFFSET` + the run number, and n = the run number − `VERSION_RUN_OFFSET`.** `prepare-play-hsm` neither passes nor reads `PLAY_UPLOAD_HSM_RUN_BASE`. The summary loses its row *Run base*, and the documentation of the run base goes. For `prepare-play-hsm.yml`, prepare-play M9 and M12 apply again as written. | **cloud-hsm-signing M22** (the run base), with its **R4.1** and its **R4.4**, as far as they name the run base; **cloud-hsm-signing T2** and its **R4.2**, as far as the run base; **cloud-hsm-signing M23**, as far as the copy has the run base; **cloud-hsm-cleanup M3**, as far as the run counter continues with the run base 10; **cloud-hsm-cleanup M4**, as far as it lists `PLAY_UPLOAD_HSM_RUN_BASE` among the repository variables; **cloud-hsm-cleanup M5**, as far as the run base stays, is added to the run number and is documented |
| M2 | MAY | **`PLAY_VERSION_CODE_OFFSET` stays 10000 and `VERSION_RUN_OFFSET` stays unset.** Run #6 gets `versionCode` 10006 and n 6. | — |
| M3 | MAY | **The maintainer deletes the repository variable `PLAY_UPLOAD_HSM_RUN_BASE` after the merge.** | — |
| M4 | MAY | **The texts of checks 448 and 455 in `TESTS.md` stay as they are.** | — |
| M5 | MAY | **This change records check 455 as passed**, with the date and time of the run, its branch and commit, and the observed `versionCode` and certificate SHA-256. The entry has no run link, run id or run number, and the expectation text stays as it is. Check 454, whose remainder that run shows, is recorded as passed with it. | — |
| M6 | MAY | **This change adds check 456**, which the maintainer runs after the merge and after he deletes the variable: a run of `prepare-play-hsm` on a branch `diagnostic/‹topic›` created from `main`. Expected: the summary of `version` has the rows *Kind*, *Commit*, *versionCode*, *versionName*, *Tag*, *Date*, *n* and *LOGGING*, `versionCode` is 10000 + the run number (for example 10006 for the next run), n is the run number, `sign` signs, and nothing is uploaded. It shows *Not run yet* until he has run it. | — |
| M7 | MAY | **The maintainer may delete the runs of `prepare-play-hsm` created on 2026-12-26, with their artifacts.** In his words: "To remove ambiguities of today, I would remove today's runs which will remove their artifacts, too." | — |

## Design tasks

| # | Task | Section |
|---|---|---|
| T1 | **`version.py`** | §2 |
| T2 | **`version-test.py`** | §3 |
| T3 | **`prepare-play-hsm.yml`**: one `env` entry and the comments | §4 |
| T4 | **Documentation**, and `TESTS.md` | §5, §6 |
| T5 | **The maintainer's steps** | §8 |

These decisions of earlier specs stay in force and are checked strictly: the tag check (prepare-play M5, MUST); the
MUSTs of prepare-play M12 (an absent `VERSION_RUN_OFFSET` counts as 0 without a warning, a set value that is not a
number fails, n of 0 or below fails); the MUSTs of prepare-play M10 (an absent `PLAY_VERSION_CODE_OFFSET` counts as 0
without a warning, a set value that is not a number fails, a `versionCode` of 0 or below fails) and M14 (a number is
decimal digits only; a `versionCode` above 2100000000 fails). Acceptance criteria 2 and 3 enforce, for this change,
the rule that documents other than specs describe only the current state (cloud-hsm-cleanup M9, MAY).

## 1. Files

| File | Change |
|---|---|
| `.github/workflows/prepare-play-hsm/version.py` | §2 |
| `.github/workflows/prepare-play-hsm/version-test.py` | §3 |
| `.github/workflows/prepare-play-hsm.yml` | §4 |
| `TECHNICAL.md`, `FORKING.md`, `.env.example` | §5 |
| `TESTS.md` | §6 |
| `.kiro/specs/drop-run-base/` | this spec |

No other file changes. `tests.yml` and `changes.sh` already run `play-hsm-version` when `version.py` or its test
changes.

## 2. `version.py` (M1, T1)

- `version_code(code_offset, run_number)` returns `code_offset + run_number`. The limits stay the same. The messages
  are those of prepare-play design §5:
  - `versionCode ‹code› (PLAY_VERSION_CODE_OFFSET ‹o› + run number ‹r›) is not above 0.` + the procedure reference
  - `versionCode ‹code› (PLAY_VERSION_CODE_OFFSET ‹o› + run number ‹r›) is above Google Play's limit 2100000000.` +
    the procedure reference
- `run_n(run_number, run_offset)` returns `run_number − run_offset`. When that is 0 or below, the message is
  `n is ‹n› (run number ‹r› − VERSION_RUN_OFFSET ‹o›); it must be 1 or more. Set VERSION_RUN_OFFSET below ‹r›.` + the
  procedure reference. The minus sign stays U+2212.
- `summary(run_number, kind, sha, code, code_offset, version_name, tag, created_at_date, n, run_offset)` loses the row
  *Run base*. Its other rows are:
  - `| versionCode | ‹code› (PLAY_VERSION_CODE_OFFSET ‹o› + run number ‹r›) |`
  - `| n | ‹n› (run number ‹r› − VERSION_RUN_OFFSET ‹ro›) |`
  - the rest unchanged, in the same order
- `main` drops the line that reads the base and passes the new arguments. The order of the checks stays as it is:
  ref, the two variables, the run number, `versionCode`, n, the API calls, the tag check, the summary, the outputs.
- **The docstrings** describe the current state:
  - The module cites `(prepare-play M2, M5, M7, M9-M14, T2-T6)` and, for the HSM workflow,
    `(cloud-hsm-signing M23; drop-run-base M1)`.
  - It says that `versionCode` is `PLAY_VERSION_CODE_OFFSET` + the run number (M9, M10) and n is the run number −
    `VERSION_RUN_OFFSET` (M12).
  - It says the two variables count as 0 when empty. Its *Inputs* list names only those two.
  - No docstring mentions the run base, cloud-hsm-signing M22 or T2, or cloud-hsm-cleanup M5.

**Error handling.** No failure is added. The failure for a `PLAY_UPLOAD_HSM_RUN_BASE` that is not digits goes,
because nothing reads the variable. Every other failure is unchanged, as in prepare-play design §5: it stops the run
before the build, with one `::error::` annotation, nothing in `GITHUB_OUTPUT` and exit 1.

**Edge cases.**
- A variable `PLAY_UPLOAD_HSM_RUN_BASE` that is still set, even to a value that is not digits, changes nothing. The
  step does not pass it, and a repository variable reaches a step's environment only through `env:`.
- A run started from a branch created before the merge runs that branch's workflow file and script. While the variable
  exists, such a run still adds 10. §8 covers this.

## 3. `version-test.py` (T2)

The test cites `(prepare-play M2, M5, M7, M9-M14, T2-T6, design §12.1; cloud-hsm-signing M23; drop-run-base M1)`.
`BASE` and `env_for`'s parameter `run_base` go, and so does every call that passes them. Expectations change as
follows. All other tests stay as they are.

- **`VersionCodeTest`**:
  - The sums: `(10000, 1)` → 10001, `(0, 1)` → 1, `(10000, 3)` → 10003.
  - The limit: `(2099999999, 1)` → 2100000000. `(2100000000, 1)`, `(9…9 with 30 digits, 1)` and `(2099999999, 2)` are
    above the limit.
  - `test_message_names_the_three_parts` becomes `test_message_names_the_two_parts`.
  - The message: `version_code(2099999999, 2)` contains `versionCode 2100000001 (PLAY_VERSION_CODE_OFFSET 2099999999
    + run number 2) is above`.
  - Zero: `version_code(0, 0)` contains `versionCode 0 (PLAY_VERSION_CODE_OFFSET 0 + run number 0) is not above 0.`
  - Negative: `(0, -1)` fails.
- **`RunNTest`**:
  - `(712, 711)` → 1, `(712, 0)` → 712, `(713, 712)` → 1, `(3, 0)` → 3, `(9, 5)` → 4.
  - `(712, 712)`, `(712, 713)`, `(1, 1000)` and `(3, 3)` fail. Each message contains `(run number ‹r› − VERSION_RUN_OFFSET
    ‹o›)` and `Set VERSION_RUN_OFFSET below ‹r›.`
- **`SummaryTest`**:
  - The exact text for `summary("9", diagnostic/a`b, SHA, 10009, 10000, "2027.01.05.7-diagnostic",
    "diagnostic-2027.01.05.7", "2027.01.05", 7, 2)` has no row *Run base*. It contains `| versionCode | 10009
    (PLAY_VERSION_CODE_OFFSET 10000 + run number 9) |` and `| n | 7 (run number 9 − VERSION_RUN_OFFSET 2) |`.
  - The release-kind test calls `summary` with the new signature. Its assertions stay as they are, except that the
    assertion of the row *Run base* goes. The exact text of `test_summary_rows` shows that the row is absent.
- **`MainTest`** (default run 7, date 2027-01-05):
  - A release with offset 10000 gives `10007`, `2027.01.05.7` and `v2027.01.05.7`. The summary rows are as above, and
    the release-form body ends with `versionCode 10007.`
  - A diagnostic build with run 8 gives `10008` and `2027.01.05.8-diagnostic`.
  - With run offset 5 and run 9, `versionCode` stays `10009`, the name is `2027.01.05.4` and the row is `| n | 4 (run
    number 9 − VERSION_RUN_OFFSET 5) |`.
  - With both variables absent or empty, run 3 gives `3` and `2027.01.05.3`.
  - The example of `TECHNICAL.md`: run offset 712, run 713, date 2027-01-02 give `10713` and `2027.01.02.1`.
  - The limit: offset `2099999999` with run 1 gives `2100000000`. Offset `2099999999` with run 2, offset `9…9` with
    run 1, and offsets `0` and empty with run 0 fail without output, summary or request.
  - n with run 712: run offsets `712` and `713` fail with `Set VERSION_RUN_OFFSET below 712.` Run offset `711` gives
    `2027.01.05.1`.
  - Bad values are checked for the two variables only.
  - The existing-tag and API cases use `v2027.01.05.7` and `diagnostic-2027.01.05.7`.
  - The line-break test uses `code_offset` and `run_offset`.
  - The token test uses `{}`, `{"code_offset": "x"}`, `{"run_offset": "9"}` and `{"run_offset": "x"}`.
  - These tests go: `test_run_base_absent_or_empty_is_zero`, `test_run_base_100_and_run_3` and
    `test_run_base_not_digits_names_it`.
  - `MainTest`'s docstring becomes `main() in a temporary directory, with the environment of env_for.`, and
    `run_in_tmp` no longer sets a default for `run_base`.

The test cannot name the old variable (acceptance criterion 2). It needs no test for it, because the variable no
longer appears in the workflow or the script, and criteria 2 and 7 check that statically.

## 4. `prepare-play-hsm.yml` (T3)

- The step *Compute the version* loses `PLAY_UPLOAD_HSM_RUN_BASE: ${{ vars.PLAY_UPLOAD_HSM_RUN_BASE }}`.
- The header comment reads "The version comes from the run number and two repository variables, never from an input
  (prepare-play M4, M9-M14; drop-run-base M1)."
- The comment of the job `version` ends with "(prepare-play M2, M5, M7, M9-M14, T2). No Gradle, no secret." The text
  "with the run base (cloud-hsm-signing M22, T2)" goes.
- The comment above the step cites "(prepare-play M10, M12)" without cloud-hsm-signing T2.

Nothing else in the file changes.

## 5. Documentation (T4)

Every text below describes only the current state (cloud-hsm-cleanup M9).

**`TECHNICAL.md`**

- In the CI overview, the spec list becomes (specs `prepare-play`, `cloud-hsm-signing`, `drop-run-base`), and
  `version` "computes the version from the run number".
- *Release check*: "The workflow `prepare-play-hsm.yml` sets the version from the run number; locally set
  `RELEASE_VERSION_CODE` and `RELEASE_VERSION_NAME` on the command line, like `LOGGING`."
- *Release procedure (Google Play)*:
  - The opening paragraph's spec list becomes (specs `prepare-play`, `cloud-hsm-signing`, `drop-run-base`).
  - The bullets read: "`versionCode` = `PLAY_VERSION_CODE_OFFSET` + the run number, for both kinds. It never uses the
    run offset." and "n = the run number − `VERSION_RUN_OFFSET`, written without leading zeros."
  - The example reads: "With `PLAY_VERSION_CODE_OFFSET` 10000 and `VERSION_RUN_OFFSET` unset (upstream's values), run
    #15 on `main` on 2026-12-28 gives `versionCode` 10015, `versionName` `2026.12.28.15` and tag `v2026.12.28.15`; run
    #16 on `diagnostic/camera` the same day gives 10016, `2026.12.28.16-diagnostic` and `diagnostic-2026.12.28.16`.
    With `VERSION_RUN_OFFSET` 712, run #713 on `main` on 2027-01-02 gives `versionCode` 10713 and `2027.01.02.1`; run
    #712 would have n 0 and fails."
  - "The three repository variables" becomes "The two repository variables", and the bullet
    `PLAY_UPLOAD_HSM_RUN_BASE` goes.
- *Signing with the Cloud HSM key*:
  - The lead-in becomes "The workflow's input and its settings:", and the bullet *The run base* goes.
  - In the table of the bullet *No secrets*, the row `PLAY_UPLOAD_HSM_RUN_BASE` goes.
- *One-time setup*:
  - Step 5 sets only `PLAY_UPLOAD_HSM_PROVIDER`, `PLAY_UPLOAD_HSM_KEY_RING` and `PLAY_UPLOAD_HSM_KEY` from the outputs.
  - Step 7 reads "`version` shows the version, `sign` signs, …".
- *When a run of `prepare-play-hsm` fails*: the bullet "`version`: `PLAY_UPLOAD_HSM_RUN_BASE` is not digits only" goes.
- *Specs* table: after the row `cloud-hsm-cleanup`, add `| — | The Play version from the run number alone |
  `drop-run-base` |`.

**`FORKING.md`**: the last sentence of the Google Play paragraph ends "…: `PLAY_VERSION_CODE_OFFSET` and
`VERSION_RUN_OFFSET` count as 0 when unset."

**`.env.example`**: "The workflow prepare-play-hsm.yml sets them from its run number. Like LOGGING, set them on the
command line for a local release build:", reflowed to the file's line width.

## 6. `TESTS.md` (M4, M5, M6, T4)

Checks 454, 455 and 456 and the Summary paragraph change. The texts of 448 and 455 stay as they are (M4), and so
does the text of 454 before its result. The results follow `keltkey-docs.md`: a date and time and the observed
values, with no run link, run id or run number.

**Check 455** (M5): `⬜` becomes `✅`, and the result *Not run yet (by the maintainer after the merge).* is replaced
by:

> *Passed (maintainer, run created 2026-12-26 14:06 UTC): on `diagnostic/hsm-trial3` at `8378296`, `version` showed
> the run base 10 and `versionCode` 10015 (`2026.12.26.15-diagnostic`) and read no other workflow's runs; `sign`
> waited for the approval, signed, and its upload certificate SHA-256
> `15:65:F0:15:F5:FE:B1:AA:BB:AC:01:2C:7F:5F:20:2F:B6:DC:7F:BE:90:F0:90:09:6E:8A:AE:3A:04:B4:6F:A4` equals that of
> 446; the bundle was not uploaded and the link was left unused.*

These values come from that run: the bundle check of `build` logged `versionCode 10015, versionName
2026.12.26.15-diagnostic`, `sign` logged the SHA-256 above, the environment `google-play` shows the maintainer's
approval, the commit `8378296` is the merge of cloud-hsm-cleanup (its `version.py` makes no request for other runs),
and the tag `diagnostic-2026.12.26.15` does not exist.

**Check 454** (M5): `◩` becomes `✅`. Its text before the result stays. After the existing result *Partly verified
(maintainer's statement, 2026-12-26): … (455 waits for the approval).*, this sentence is appended:

> *Remainder shown by 455 (2026-12-26 14:06 UTC): `sign` waited for the approval in `google-play`, then signed with
> the four repository variables, with the certificate SHA-256 of 446.*

**The Summary paragraph** (line 11):
- "and 442–451, which ran between 2026-12-24 and 2026-12-26 (442 on the pull request, 443–451 by the maintainer, …)"
  becomes "and 442–451, 454 and 455, which ran between 2026-12-24 and 2026-12-26 (442 on the pull request, 443–451,
  454 and 455 by the maintainer, …)".
- In the partly-verified list, "and 454 (the repository variables and the environment's protection are shown by 455;
  the maintainer states that the environment holds no variable and no secret)" goes, and the comma before 451
  becomes " and", so the list reads "… 422 (…) and 451 (…);".
- "452, 453 and 455 (signing with the Cloud HSM key, not run yet; 453 on the pull request, 452 and 455 by the
  maintainer after the merge)" becomes "452, 453 and 456 (signing with the Cloud HSM key, not run yet; 453 on the pull
  request, 452 and 456 by the maintainer after the merge)".

**Check 456** (M6), new, after 455. It describes the expected state only:

> 456. ⬜ **A run after drop-run-base** — after the merge and the maintainer's steps of drop-run-base, a run of
> `prepare-play-hsm` on a branch `diagnostic/‹topic›` created from `main`: the summary of `version` has the rows
> *Kind*, *Commit*, *versionCode*, *versionName*, *Tag*, *Date*, *n* and *LOGGING*; `versionCode` is 10000 + the run
> number (for example 10006 for the next run), and n is the run number; `sign` signs; nothing is uploaded and the
> link is left unused. *Not run yet (by the maintainer after the merge).*

## 7. Verification

These checks can run without GitHub and without the HSM.

- **Unit tests**: `python3 .github/workflows/prepare-play-hsm/version-test.py` (acceptance criterion 1).
- **Static checks**:
  - acceptance criteria 2–4 and 8 with `git grep` and `git diff`
  - criterion 7: `ruby -ryaml -e 'YAML.load_file(ARGV[0])' .github/workflows/prepare-play-hsm.yml` succeeds, and
    `git grep -n -A6 'name: Compute the version' .github/workflows/prepare-play-hsm.yml` shows the three `env`
    entries and then the `run:` line
  - `git grep -n 'cloud-hsm-signing M22\|cloud-hsm-signing T2\|cloud-hsm-cleanup M5'` finds no hit in `.github/`
- **The other tests** (acceptance criterion 6): the `run:` command of every job of `tests.yml` except `changes`,
  `play-hsm-version`, `play-signing-infra` and `tests`, each where its tool is installed. OpenTofu is not installed in
  the agent's environment. Its job `play-signing-infra` is not affected and runs in the pull request's `tests` job.
  The commands, as in `tests.yml`:
  - `node --version && node --test .github/actions/sign/sign.test.mjs`
  - `type -P jarsigner keytool tar && node --version && node --test .github/actions/sign-bundle-hsm/sign-bundle-hsm.test.mjs`
  - `docs/scripts/sign-dev-apk-test.sh`
  - `python3 .github/workflows/signing-certificates/check-signing-proof-test.py`
  - `.github/workflows/update-pinned-lists/update-pinned-lists-test.sh`
  - `docs/scripts/verification-metadata-test.sh`
  - `.github/workflows/build-apk/push-verification-metadata-test.sh`
  - `.github/workflows/build-apk/verification-canary-test.sh`
  - `.github/workflows/build-apk/build-system-change-test.sh`
  - `.github/workflows/prepare-play-hsm/check-bundle-test.sh`
  - `python3 .github/workflows/emulator-checks/plan-test.py && python3 .github/workflows/emulator-checks/report-test.py`
  - `python3 .github/workflows/codeql-kotlin-hold/check-hold-test.py`
  - the two `grep -qx` lines of the job `reviewed-versions` against `gradle/libs.versions.toml`
- **The Gradle gate** (acceptance criterion 5). The change touches no Gradle input, so the gate shows that the build
  is unaffected.

What remains for GitHub: the pull request's `tests` job, and the maintainer's run of §8.

## 8. The maintainer's steps (T5)

1. Merge the pull request.
2. Delete the repository variable `PLAY_UPLOAD_HSM_RUN_BASE` (M3). Until then, start no run from a branch that does not
   contain this change. Such a run still adds 10, and its numbers would be repeated by later runs.
3. Optionally delete the runs of `prepare-play-hsm` created on 2026-12-26, with their artifacts (M7). `TESTS.md`
   links to none of them.
4. Leave `PLAY_VERSION_CODE_OFFSET` (10000) and `VERSION_RUN_OFFSET` (unset) as they are (M2).
5. Run check 456 and record its result in `TESTS.md` (M6).

**Why Play and the tags see no repeated number.**
- Play has seen `versionCode` 10002 at most, and no bundle of `prepare-play-hsm` was uploaded. The next run, #6, gets
  10006, and every later run gets a higher number than Play has seen.
- The repository's tags are `v0.0.1`, `v0.1.0` and `v2026.12.22.2`. A new tag carries the date of its run, and no run
  can have a date in the past.
- The tag check (prepare-play M5) still stops a run before the build if its tag exists.
- The runs created before the merge computed `versionCode` up to 10015 with the run base. Runs #13–#15 compute
  10013–10015 again, with other version names. Play never received those bundles, so it refuses none of them.

