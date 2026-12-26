# KeltKey — Design: cloud-hsm-cleanup, the Cloud HSM key as the only Play upload key

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [spec conventions](../../steering/keltkey-specs.md) · [workflow rules](../../steering/keltkey-workflows.md) · [docs rules](../../steering/keltkey-docs.md) · [cloud-hsm-signing design](../cloud-hsm-signing/design.md) · [prepare-play design](../prepare-play/design.md) · [play-release-build design](../play-release-build/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M11**, its proposals **T1–T8**. Decisions of earlier
specs are always qualified with their spec folder name. In the code and comments of this change, the first citation
of this spec in a comment is qualified (`cloud-hsm-cleanup M5`).

## 0. Decision log (authority)

### Maintainer decisions

A MAY is a decision the maintainer stated or confirmed without a keyword; this design follows it, and it binds no
later change. None of M1–M11 has the strength MUST; the MUSTs of earlier specs that this change keeps are named in §12.

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MAY | **The keystore path goes away with the old workflow:** `prepare-play.yml`, `.github/workflows/prepare-play/` and `.github/actions/sign-bundle/` are deleted, and the old test jobs `play-version`, `play-bundle-check` and `sign-bundle` are removed from `tests.yml` and `changes.sh`. | **cloud-hsm-signing M8**, as far as the old workflow keeps working (the changeover ends with this change); **cloud-hsm-signing M9** (the old workflow's files stay byte for byte unchanged); **prepare-play T2**, as far as the script lies in `.github/workflows/prepare-play/`; **play-release-build M15** (the upload keystore and its three secrets); **play-release-build M16** and **T10–T12** (the action `.github/actions/sign-bundle`, its tool calls and its keystore file); **play-release-build T13** and **prepare-play T10** (the tests in `play-version`, `play-bundle-check` and `sign-bundle`); **play-release-build M6** and **M12**, as far as the environment holds the upload key's secrets, the signing job references them and the one-time setup creates the keystore and the secrets; **prepare-play M1**, as far as the Play workflow is `.github/workflows/prepare-play.yml` (its decisions apply to `prepare-play-hsm.yml` through cloud-hsm-signing T17); **prepare-play T8** and **T14**, as far as they concern `.github/actions/sign-bundle` |
| M2 | MAY | **The three keystore secrets `PLAY_UPLOAD_KEYSTORE_BASE64`, `PLAY_UPLOAD_KEYSTORE_PASSWORD` and `PLAY_UPLOAD_KEY_ALIAS` of the environment `google-play` are deleted now, by the maintainer, as part of this cleanup.** | **play-release-build M15** and **M6**, as far as the environment has these secrets |
| M3 | MAY | **The HSM workflow keeps its name `prepare-play-hsm.yml`, and all HSM names stay** (the folder `.github/workflows/prepare-play-hsm/`, the action `sign-bundle-hsm`, the variables `PLAY_UPLOAD_HSM_*`, the input *certificate*). The Workload Identity provider's attribute condition, which names `prepare-play-hsm.yml`, does not change, and the configuration `infra/play-signing/` needs no change and no `apply`. The HSM workflow continues its own run counter with the run base 10, so no `versionCode` or tag repeats. | **cloud-hsm-signing M21**, as far as the cleanup was to move the HSM workflow to `prepare-play.yml` and change the attribute condition with it (its requirements, *Out of scope*; its design §6.2) |
| M4 | MAY | **All Play-relevant variables live in the repository:** `PLAY_UPLOAD_HSM_PROVIDER`, `PLAY_UPLOAD_HSM_KEY_RING`, `PLAY_UPLOAD_HSM_KEY` and `PLAY_UPLOAD_HSM_CERTIFICATE` become repository variables, like `PLAY_UPLOAD_HSM_RUN_BASE`, `PLAY_VERSION_CODE_OFFSET` and `VERSION_RUN_OFFSET`; their names stay. The environment `google-play` keeps its protection (required reviewer, deployment branches `main` and `diagnostic/*`), and the job `sign` keeps running in it. The documentation and any static check or test that assumes environment variables follow. The maintainer moves the values himself; the spec gives the order. | **cloud-hsm-signing M25**, as far as the certificate and the other HSM settings are variables of the environment; **cloud-hsm-signing T7** and its design §4.3, as far as the settings' kind; **cloud-hsm-signing T6**, as far as the certificate is the environment's; **cloud-hsm-signing M31**, as far as its step sets the environment's variables |
| M5 | MAY | **The check against the old workflow's run number goes:** the job `version` no longer reads the runs of `prepare-play.yml`. `PLAY_UPLOAD_HSM_RUN_BASE` stays and is still added to the run number. `version.py`, its test and every text that names `prepare-play.yml` or "the old workflow" follow. The run base's documentation says only what it does and that it must never be lowered. | **cloud-hsm-signing M22**, as far as `version` fails when the old workflow's latest run number has reached the base (its R4.3), and its R4.4; **cloud-hsm-signing T2**, as far as the check; **cloud-hsm-signing M33**, as far as it concerns R4.4 |
| M6 | MAY | **The old upload keystore (`.p12`) and its copies outside GitHub are deleted, if at all, only after the first release with the HSM key (check 452).** This is outside the repository; the documentation may say so. | — |
| M7 | MAY | **`TECHNICAL.md` *Release procedure (Google Play)*, `FORKING.md` and the notes of `TESTS.md` are rewritten without the changeover text: `prepare-play-hsm` is the only Play workflow.** `TESTS.md` records checks 442–451 (§10.1); 452 stays open. | **cloud-hsm-signing M28** (the documentation during the changeover) and **T12**, as far as its design §9 describes the changeover; **cloud-hsm-signing M31**, as far as releases use `prepare-play` until Play shows the new key as active |
| M8 | MAY | **The reason of the upload key reset is *Other* ("Sonstiger"):** Play offers only fixed reasons and no text field. `TESTS.md` says so (check 451). `TECHNICAL.md` does not mention an upload key reset: its one-time setup describes only the HSM key as the upload key of a new app and the first upload. | **cloud-hsm-signing M5**, as far as the reason is "migration to HSM" |
| M9 | MAY | **`TECHNICAL.md` should always only reference the current state, without any backreferences to previous state. The spec may contain everything about the state before the spec, but other docu shouldn't.** This change applies it to the release sections of `TECHNICAL.md`, to `FORKING.md`, to every passage of the documentation it writes or edits, to the code comments it touches and to the certificate-mode summary: no "migration", "changeover", "replaces", "formerly", "old workflow", "copy of prepare-play", "no longer" or similar. History stays only in `TESTS.md` (the check records) and in the specs and pull requests. The certificate-mode summary names no upload key reset and no reason; its next steps are to set `PLAY_UPLOAD_HSM_CERTIFICATE` to the PEM and to start a trial run. | **cloud-hsm-signing T16**, as far as the certificate-mode summary's step on the upload key reset |
| M10 | MAY | **Every message, input description and summary line that calls one of the four HSM settings a variable of the environment calls it a repository variable.** Texts about `google-play` as the protected environment of the job `sign` stay. | **cloud-hsm-signing T16**, as far as these texts |
| M11 | MAY | **The comment on line 1 of `infra/play-signing/outputs.tf` names the repository variables** instead of the GitHub environment's variables. It is the only change under `infra/`; it changes no resource, variable, output or condition and needs no `apply`. | — |

### Proposals (technical decisions, not confirmed by the maintainer)

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **`version.py`** loses the request for the old workflow's runs and its check; `version` keeps `actions: read`, which the run's creation time needs. | — | §4 |
| T2 | **Comments** that name a deleted file or the changeover describe the target state instead. | — | §3, §4, §5 |
| T3 | **Test jobs:** `tests.yml` and `changes.sh` as §3.2. | — | §3.2 |
| T4 | **`TECHNICAL.md`** as §7.1, the subsection *Signing with the Cloud HSM key* kept under its name. | — | §7.1 |
| T5 | **`FORKING.md`, `TESTS.md`, `.env.example`** as §7.2–§7.4; the new checks 453–455 (§10.2). | — | §7, §10 |
| T6 | **The order of the maintainer's steps** as §6. | — | §6 |
| T7 | **Error handling** as §8: only the old runs' failures go. | — | §8 |
| T8 | **Facts** as §11. | — | §11 |

### Decisions of earlier specs this spec keeps

Every decision of cloud-hsm-signing, prepare-play and play-release-build that the table above does not overrule
holds unchanged, with its strength; among them the MUSTs cloud-hsm-signing M1, M3 (with its documented exception for
the project's owner, M33), M4, M29, prepare-play M3, M5, M6, M14 and M4 (MUST NOT), through cloud-hsm-signing T17,
and play-release-build M5. They are not repeated here.

## 1. Overview

```
before                                         after
prepare-play.yml  ── sign: keystore secrets    (deleted, with its folder, its action and its test jobs)
prepare-play-hsm.yml ─ version: run base       prepare-play-hsm.yml ─ version: run base, run number
                       + old runs < base?                             (no read of other workflows' runs)
                     ─ sign (google-play):                          ─ sign (google-play, approval):
                       vars of the environment                        repository variables PLAY_UPLOAD_HSM_*
infra/play-signing/                            infra/play-signing/: one comment (M11), no apply
TECHNICAL.md: two paths + Changeover           TECHNICAL.md: the HSM path only
```

The change deletes files, removes one check from `version.py`, changes texts and comments, and rewrites the
documentation. Nothing that runs in the job `sign` changes apart from the texts of §5. The move of the four
settings needs no code change: the workflow reads them through the `vars` context, which in a job with an
environment holds the environment's variables and the repository's, the environment's winning on equal names
(§11 item 1). The provider's condition names `prepare-play-hsm.yml`, which keeps its name, so the configuration's
resources and its state stay as they are; only the comment of M11 changes.

**Technology stack (locked).** Unchanged from cloud-hsm-signing: GitHub Actions YAML; Python 3.8+ standard library
for `version.py`; Bash; the JavaScript action on Node.js 24 built-ins; Markdown. No new tool, action or dependency.

## 2. Files

| File | Change |
|---|---|
| `.github/workflows/prepare-play.yml` | deleted (M1) |
| `.github/workflows/prepare-play/check-bundle.sh`, `check-bundle-test.sh`, `version.py`, `version-test.py` | deleted (M1) |
| `.github/actions/sign-bundle/action.yml`, `post.mjs`, `sign-bundle.mjs`, `sign-bundle.test.mjs` | deleted (M1) |
| `.github/workflows/tests.yml`, `.github/workflows/tests/changes.sh` | the three old jobs and blocks removed (§3.2) |
| `.github/workflows/prepare-play-hsm.yml` | comments; the message of *Check the HSM settings* (§4.1, §5) |
| `.github/workflows/prepare-play-hsm/version.py`, `version-test.py` | the old runs' check removed (§4.2) |
| `.github/workflows/prepare-play-hsm/check-bundle.sh`, `check-bundle-test.sh` | header comments only (T2) |
| `.github/actions/sign-bundle-hsm/action.yml`, `sign-bundle-hsm.mjs`, `sign-bundle-hsm.test.mjs` | texts of M9 and M10, comments of T2 (§5) |
| `infra/play-signing/outputs.tf` | the comment on line 1 (M11, §3.4) |
| `TECHNICAL.md`, `FORKING.md`, `TESTS.md`, `.env.example` | §7 |
| `.kiro/specs/cloud-hsm-cleanup/` | this spec |

Unchanged: every other file of `infra/play-signing/` and every other line of `outputs.tf` (M3, M11),
`.github/actions/sign-bundle-hsm/post.mjs`,
`README.md`, `ROADMAP.md`, every other workflow and every other spec.

## 3. The keystore path (M1, M2)

### 3.1 Deletions

`git rm` the nine files of §2. Nothing else in the repository imports or runs them: `sign-bundle-hsm` copies its
helpers instead of importing them (cloud-hsm-signing §7.1), and `prepare-play-hsm.yml` uses its own folder.

### 3.2 `tests.yml` and `changes.sh` (T3)

- `tests.yml`: delete the jobs `play-version`, `play-bundle-check` and `sign-bundle`, their three outputs of the job
  `changes`, and their ids in the `needs` of the job `tests` (its result check reads `needs` as a whole and needs no change). The four HSM
  jobs keep their steps; the comment of `sign-bundle-hsm` stays.
- `changes.sh`: delete the blocks `play-version`, `play-bundle-check` and `sign-bundle`, their names in the header
  comment and their keys and arguments in the final `printf`; the header's citation list drops `play-release-build
  T13; prepare-play T10` and adds `cloud-hsm-cleanup T3`.
- The removed job `sign-bundle` also checked with `type -P` that `zip` and `unzip` are on the runner image, for the
  bundle check. `play-hsm-bundle-check` runs `check-bundle-test.sh`, which itself calls `zip` and `unzip`
  (§11 item 3), so a missing tool still fails a test job; no `type -P` is added.

### 3.3 The secrets

The maintainer deletes the three secrets (§6). No file of the repository references them after §3.1 (acceptance
criterion 7). The environment then holds no secret.

### 3.4 The comment in `outputs.tf` (M11)

Line 1 of `infra/play-signing/outputs.tf` becomes
`# The values that TECHNICAL.md maps to the repository variables PLAY_UPLOAD_HSM_* (cloud-hsm-signing T8; cloud-hsm-cleanup M4).`
No other line under `infra/` changes, so `tofu plan` shows no changes and no `apply` is needed; the job
`play-signing-infra` checks the configuration as before.

## 4. The HSM workflow (M3, M5, T1, T2)

### 4.1 `prepare-play-hsm.yml`

Only comments and one message change:

- The header: the workflow is the Google Play build signed with the upload key in Google Cloud HSM; the words "a
  copy of prepare-play.yml, which keeps working unchanged during the changeover (M8, M9)" go.
- The comment of the step *Check the bundle*: "this workflow's copy of the script" becomes "the script in this
  workflow's folder" (cloud-hsm-signing T3).
- `version`'s permission comment: `actions: read  # the run's creation time (prepare-play M11, T3)`.
- The comments of `build` and `release-link` that say "as in prepare-play.yml" cite the decisions instead
  (`play-release-build M5, M7, T7`; `prepare-play M7, T7`).
- *Check the HSM settings*: the message of §5.

Jobs, steps, `if`s, `needs`, permissions, `environment: google-play`, the `uses:` pins and the inputs of the action
stay as they are (acceptance criterion 4).

Every comment this change writes or edits, here and in §4.2, §5 and §3.2, describes the current state (M9): none
says "migration", "changeover", "replaces", "formerly", "old workflow", "copy of", "no longer" or names a deleted
file.

### 4.2 `version.py` and `version-test.py`

Removed from `version.py`: the constant `OLD_RUNS`, the functions `old_run_number` and `check_old_runs`, and their
call in `main` (the line `check_old_runs(old_run_number(…), run_base)`). The docstring loses the sentence on the old
workflow's runs and the words "the copy of .github/workflows/prepare-play/version.py"; it says that the job's token
needs `contents: read` and `actions: read` (the run's creation time and the tag check). Everything else stays:
`kind`, `offset`, `version_code`, `run_n`, `run_date`, `names`, `release_form`, the API helpers, `run_created_at`,
`tag_exists`, `summary` with its row *Run base*, the order of the remaining checks and every message.

Removed from `version-test.py`: `RUNS_URL`, `OLD_RUN`, `runs_answer`, `reached`, the class `OldRunsCheckTest`, the
tests `test_old_runs_*`, every `RUNS_URL` answer in the stubs and every `RUNS_URL` in an asserted request list (for
example in `test_release`), the `RUNS_URL` cases of the main-level failure test, and the `old` parameter of the test
class's `stub`.
`test_release`'s assertion of the request list, `[RUN_URL, tag_url(…)]`, shows that no request for another
workflow's runs remains; no test is added. The other cases stay, the run base's included.

**Why the numbers do not repeat without the check (R2.4).** `prepare-play.yml` reached run #3 (`versionCode`
10001–10003, n 1–3). The HSM workflow's run h gives `versionCode` 10000 + 10 + h and n 10 + h, with h ≥ 1, so
10011 and n 11 or more; its run #4 gave 10014, and the next run is #5 (§11 item 2). No run of the old workflow starts
after the merge, so no number below the run base can be reached again. A branch `diagnostic/‹topic›` created before
the merge still carries the old `version.py`; its request for the old runs gives run #3 (below 10) or 404 (no run),
and both pass.

## 5. Texts of the four settings and the certificate-mode summary (M9, M10)

New texts, each replacing the old one in full (M10; the row *step 3*: M9):

| File | Old | New |
|---|---|---|
| `prepare-play-hsm.yml`, *Check the HSM settings* | `PLAY_UPLOAD_HSM_PROVIDER of the environment google-play is not a Workload Identity provider name. See TECHNICAL.md, Signing with the Cloud HSM key.` | `The repository variable PLAY_UPLOAD_HSM_PROVIDER is not a Workload Identity provider name. See TECHNICAL.md, Signing with the Cloud HSM key.` |
| `sign-bundle-hsm.mjs` | `PLAY_UPLOAD_HSM_KEY_RING of the environment google-play is not a Cloud KMS key ring name. ‹SEE›` | `The repository variable PLAY_UPLOAD_HSM_KEY_RING is not a Cloud KMS key ring name. ‹SEE›` |
| `sign-bundle-hsm.mjs` | `PLAY_UPLOAD_HSM_KEY of the environment google-play is not a Cloud KMS key id. ‹SEE›` | `The repository variable PLAY_UPLOAD_HSM_KEY is not a Cloud KMS key id. ‹SEE›` |
| `sign-bundle-hsm.mjs` | `PLAY_UPLOAD_HSM_CERTIFICATE of the environment google-play is not set; create it first with a run of prepare-play-hsm with the input certificate. ‹SEE›` | `The repository variable PLAY_UPLOAD_HSM_CERTIFICATE is not set; create it first with a run of prepare-play-hsm with the input certificate. ‹SEE›` |
| `sign-bundle-hsm.mjs` | `PLAY_UPLOAD_HSM_CERTIFICATE of the environment google-play is not one PEM certificate of an RSA 4096 key. ‹SEE›` | `The repository variable PLAY_UPLOAD_HSM_CERTIFICATE is not one PEM certificate of an RSA 4096 key. ‹SEE›` |
| `sign-bundle-hsm.mjs`, certificate-mode summary, step 1 | `1. Set the variable PLAY_UPLOAD_HSM_CERTIFICATE of the environment google-play to the PEM below.` | `1. Set the repository variable PLAY_UPLOAD_HSM_CERTIFICATE to the PEM below.` |
| `sign-bundle-hsm.mjs`, certificate-mode summary, step 3 | `3. For an app that is already on Google Play: in Play Console, Manage Play app signing, Request upload key reset with the reason "migration to HSM", and upload the PEM below as the new upload certificate.` | removed; the next steps are step 1 (above) and step 2, the trial run, unchanged |
| `action.yml`, inputs `KEY_RING`, `KEY`, `CERTIFICATE` | `vars.PLAY_UPLOAD_HSM_‹NAME› of the environment google-play` | `vars.PLAY_UPLOAD_HSM_‹NAME›, a repository variable` (`CERTIFICATE` keeps `(required in bundle mode)`) |

`‹SEE›` stays `See TECHNICAL.md, Signing with the Cloud HSM key.`. `sign-bundle-hsm.test.mjs` changes its constants
`CERT_NOT_SET`, `CERT_RULE`, `KEY_RING_RULE`, `KEY_RULE` and the assertion on step 1 of the summary to these texts;
the assertion on `"migration to HSM"` becomes an assertion that the summary does not contain `upload key reset`; no
test case is added or removed. Comments (T2): `sign-bundle-hsm.mjs` says it imports nothing from
`.github/actions/sign/` and that its helpers are written in the file (play-release-build T10), without naming the
deleted action; the test's comment on its throwaway certificates drops "(from sign-bundle.test.mjs)".
`check-bundle.sh` and `check-bundle-test.sh` lose the words "the copy of .github/workflows/prepare-play/…" and keep
their citations.

## 6. The maintainer's steps and their order (M2, M4, T6)

Upstream state: the maintainer stated on 2026-12-26 that he removed the secrets and the variables from the
environment (steps 2 and 3); step 1 is expected done, and check 455 shows it (§11 item 4). The steps below are the
order for a fork and a later reader; they stand in this design and in the pull request body, and `TECHNICAL.md`
describes only the result (M9).

1. Under *Settings › Secrets and variables › Actions › Variables*, create the four repository variables with the
   same values as the environment's (`gh variable list --env google-play` or the environment's page shows them).
2. Under *Settings › Environments › google-play › Environment variables*, delete the four variables. (While both
   exist, the environment's value wins in `sign`; after step 1 every run has a value, whichever order the runs
   take.)
3. Under the same page's *Environment secrets*, delete `PLAY_UPLOAD_KEYSTORE_BASE64`,
   `PLAY_UPLOAD_KEYSTORE_PASSWORD` and `PLAY_UPLOAD_KEY_ALIAS`. Leave *Required reviewers* and *Deployment branches
   and tags* as they are.
4. Merge the pull request (its `tests`: check 453).
5. A trial run of `prepare-play-hsm` on a branch `diagnostic/‹topic›` created from `main` after the merge (check 455).
6. From 2026-12-28 07:45 UTC: the first release with `prepare-play-hsm` on `main` (check 452).
7. After 452, if at all: delete the old upload keystore and its copies (M6).

Steps 1–3 need no code of this change: the workflow on `main` before the merge reads the same `vars` names, so they
may happen before or after the merge. Deleting the secrets stops `prepare-play.yml` on `main` until the merge; it can
no longer upload anyway.

## 7. Documentation (M4–M9, T4, T5)

### 7.1 `TECHNICAL.md`

Every passage of *Release procedure (Google Play)* and its subsections, and every other passage this change writes
or edits, describes the current state only (M9): `prepare-play-hsm` is the Play workflow, and no passage says
"migration", "changeover", "replaces", "replaced by", "formerly", "old workflow", "copy of", "instead of the
keystore", "no longer", "until the cleanup", names a deleted file, or compares `prepare-play-hsm` with
`prepare-play`. No passage mentions an upload key reset or the old upload keystore (M8, M9).

- ***Release procedure (Google Play)*, introduction:** `prepare-play-hsm.yml` (specs `prepare-play`,
  `cloud-hsm-signing`) builds and signs the bundle with the upload key in Google Cloud HSM and gives the release
  link; *Actions › prepare-play-hsm › Run workflow*, *certificate* off. It has one input, *certificate* (§ *Signing
  with the Cloud HSM key*); a run on another branch fails. The version paragraph: `versionCode` =
  `PLAY_VERSION_CODE_OFFSET` + `PLAY_UPLOAD_HSM_RUN_BASE` + the run number; n = `PLAY_UPLOAD_HSM_RUN_BASE` + the run
  number − `VERSION_RUN_OFFSET`. The example uses upstream's values: offset 10000, run base 10, `VERSION_RUN_OFFSET`
  unset; run #5 on `main` on 2026-12-28 gives 10015, `2026.12.28.15`, `v2026.12.28.15`. The list of the variables
  gets **`PLAY_UPLOAD_HSM_RUN_BASE`**: added to the run number for `versionCode` and n; unset counts as 0; never lower
  it, because Play refuses a `versionCode` it has seen and a tag would repeat; upstream's is 10. The four jobs'
  paragraph describes `sign` with the HSM key (no secret; the post steps remove the library and the credentials
  file).
- ***One-time setup*:** the step that creates the upload keystore goes; the step that creates the environment has no
  *Environment secrets*, says that the environment holds no secret and no variable, and refers to *Signing with the
  Cloud HSM key* for the key and its settings. The step *Turn on release immutability* states the
  current state without a date: turn it on before the first release; a published release's tag cannot be moved or
  deleted; upstream's releases `v0.0.1` and `v0.1.0` are mutable. The other steps stay, renumbered.
- ***Each release or diagnostic build*:** step 1: the branch must contain `.github/workflows/prepare-play-hsm.yml`;
  a diagnostic build of an older release works only from the tag of a release whose commit contains that file;
  other releases, such as `v0.0.1` and `v0.1.0`, give no diagnostic build. Step 2: *Actions › prepare-play-hsm ›
  Run workflow*. Step 5 has no sentence on `***` (the key's id is no secret, so the log hides nothing).
- ***When a run fails*:** "a variable or a secret is missing or wrong" becomes "a variable is missing or wrong".
- ***The first upload*:** written for `prepare-play-hsm`: for a new app id, the one-time setup of *Signing with the
  Cloud HSM key*, then the first upload, which sets up Play app signing and registers the HSM key's certificate as
  the upload certificate. No reference to `prepare-play`; the closing line reads "Upstream's first upload is done."
- ***Signing with the Cloud HSM key*:** the name stays (the action's messages and the configuration's postcondition
  name it). The introduction says that the job `sign` of `prepare-play-hsm.yml` signs with an upload key in Google
  Cloud HSM (Cloud KMS, protection level HSM), without comparing it with a keystore or another workflow; the bullet
  on the token has no sentence on another workflow's `sign`; the action's paragraph describes the result check
  itself (exactly one signer, the upload certificate) without naming `sign-bundle`. The list *How `prepare-play-hsm`
  differs from `prepare-play`* becomes a description of the run base (as above), the input *certificate* (off: the
  four jobs of the release procedure) and the settings. The settings table:

  | Name | Kind | Value |
  |---|---|---|
  | `PLAY_UPLOAD_HSM_PROVIDER` | repository variable | output `workload_identity_provider` of the configuration |
  | `PLAY_UPLOAD_HSM_KEY_RING` | repository variable | output `key_ring` (`projects/‹id›/locations/‹location›/keyRings/‹ring›`) |
  | `PLAY_UPLOAD_HSM_KEY` | repository variable | output `key` (the key's id, for example `upload`) |
  | `PLAY_UPLOAD_HSM_CERTIFICATE` | repository variable | the PEM from the certificate-mode run (step 6 below) |
  | `PLAY_UPLOAD_HSM_RUN_BASE` | repository variable | added to the run number; never lowered; upstream 10, a new app id may leave it unset |

  followed by: none of them is secret; every workflow can read a repository variable, and only `sign`, in the
  environment and after the approval, can obtain the credentials that the values point to. An environment variable
  of the same name overrides a repository variable in `sign`; keep none in the environment (M4).
- ***One-time setup* of the HSM path:** step 5 sets the four settings and the run base under *Settings › Secrets and
  variables › Actions › Variables*, with no link to a changeover; step 6 copies the PEM into the repository variable
  `PLAY_UPLOAD_HSM_CERTIFICATE`; step 7, the trial run, stays; the step on the upload key reset goes, and the setup
  ends with a pointer to *The first upload* (M8).
- ***Changeover*:** deleted, with its anchor; no link to it remains.
- ***When a run of `prepare-play-hsm` fails*:** the two bullets on `prepare-play.yml`'s runs go; the quoted messages
  follow §5; the first line ("Every failure of *When a run fails* applies as well") stays.
- **Other sections:** the build table's rows *Play without logging* and *Play with logging*, the dev/release build
  bullet and the *Release check* paragraph name `prepare-play-hsm.yml`; the table of signers' row *release* reads
  "the HSM key, by the job `sign` of `prepare-play-hsm.yml` (`jarsigner`)"; the *CI* paragraph describes
  `prepare-play-hsm.yml` as the Play workflow (no "copy", nothing on what it replaces) and the `tests.yml` paragraph
  drops `play-version`, `play-bundle-check` and `sign-bundle`; the *Specs* table gets the row
  `| — | The Cloud HSM key as the only Play upload key | `cloud-hsm-cleanup` |`.

### 7.2 `FORKING.md`

Step 7: the one-time setup "sets its values as repository variables" instead of "sets its variables in the
environment `google-play`"; the environment needs no secret and no variable; the words "and you create no upload
keystore" go (M9). The rest stays (it already describes the HSM path only, cloud-hsm-signing M27).

### 7.3 `.env.example`

"The workflow prepare-play.yml sets them from its run number" becomes "The workflow prepare-play-hsm.yml sets them
from its run number and the run base".

### 7.4 `TESTS.md`

- Checks 442–451 get their results (§10.1); 451 is ◩, its remainder being Play showing the key as active, which
  only happens on 2026-12-28 07:45 UTC; 452 stays ⬜.
- The text of 451 reads: the upload key reset requested in Play Console with the PEM of 446 and the reason *Other*
  ("Sonstiger"; Play offers no other fitting reason and no text field); Play shows the new upload certificate as
  active. The sentence "until then a release still works with `prepare-play`" goes. The text of 446 says "the
  variables `PLAY_UPLOAD_HSM_*`" instead of "the environment's variables", with the note *(They were variables of
  the environment `google-play` until cloud-hsm-cleanup.)*. The text of 450 drops "a token of `prepare-play` cannot
  be used …" with the note *(prepare-play.yml was removed in cloud-hsm-cleanup.)*.
- Checks 440 and 441 (open) are worded for `prepare-play-hsm` (*Actions › prepare-play-hsm › Run workflow*; a tag
  of a release published from a `prepare-play-hsm` link), each with the note *(prepare-play.yml was removed in
  cloud-hsm-cleanup; the check runs with prepare-play-hsm.)*. Checks 392–439 stay as they are.
- Check 452 gets the note *(After it, and only then if at all, the old upload keystore and its copies are deleted;
  cloud-hsm-cleanup M6.)*.
- New checks 453–455 (§10.2) in the group *Signing with the Cloud HSM key*, and the summary updated: 442–451 run
  (442 on the pull request, 443–451 by the maintainer, 2026-12-24 to 2026-12-26), 452 and 455 not run yet, 453 on
  the pull request, 454 ◩ from the maintainer's statement (remainder: 455).

## 8. Error handling (T7)

| Operation | Failure | Recoverable? | Caller gets | Logged |
|---|---|---|---|---|
| `version.py` | every failure of cloud-hsm-signing §11 rows *run base* and those of prepare-play §5 | as there | one `::error::`, no output | annotation |
| `version.py`: old runs | — (removed with the check) | — | — | — |
| *Check the HSM settings*, the action's input checks | a setting missing or malformed | yes, fix the repository variable | the `::error::` of §5 | annotation |
| `sign` with an environment variable of the same name left over | the environment's value is used | yes, delete it (§6 step 2) | the run fails or signs with that value; a wrong value fails as above | annotation of the failing check |
| a setting missing in both places (step 2 before step 1) | `vars.‹NAME›` is empty | yes, create the repository variable | the "not set"/"not a …" message of §5 | annotation |
| `sign` referencing a deleted secret | — (no reference remains, §3.3) | — | — | — |

Every other failure of the HSM workflow and its action is unchanged (cloud-hsm-signing §11).

## 9. Testing

### 9.1 Unit tests (run locally and by `tests.yml`)

- `python3 .github/workflows/prepare-play-hsm/version-test.py`: the cases of §4.2.
- `node --test .github/actions/sign-bundle-hsm/sign-bundle-hsm.test.mjs`: the new texts of §5.
- `.github/workflows/prepare-play-hsm/check-bundle-test.sh`: unchanged behaviour.
- `bash -n .github/workflows/tests/changes.sh`, and a local run of it with `GITHUB_EVENT_NAME=workflow_dispatch`
  and a temporary `GITHUB_OUTPUT`: it writes the remaining 15 keys, each `true`, and none of the three removed ones.

### 9.2 Static checks

- The files of §3.1 do not exist; acceptance criteria 7–10 (`git grep`) find nothing.
- `tests.yml`: no `play-version`, `play-bundle-check` or `sign-bundle:` job, output or `needs` entry; every
  `needs.changes.outputs.‹key›` it uses is a key `changes.sh` writes, and every key `changes.sh` writes is an output
  of `changes`.
- `prepare-play-hsm.yml`: `permissions: {}` at the top; the only `write` is `id-token: write` in `sign`; `sign` is
  the only job with `environment: google-play`; no `secrets.`; `version` has `contents: read` and `actions: read`;
  every `uses:` pinned as before; no `${{` inside `run:`.
- `git diff --numstat 03a719a -- infra/` lists only `infra/play-signing/outputs.tf`, with one line added and one
  removed, and the added line is the comment of §3.4.
- `actionlint` 1.7.7 or later, if available, on `prepare-play-hsm.yml` and `tests.yml`: nothing apart from the known
  message on `$/.github/actions/…`.
- The Gradle gate of acceptance criterion 13 (nothing in the app or the build changes; it shows that nothing else
  broke).

### 9.3 What only GitHub and Play can show

The pull request's `tests` (453), the moved settings (454), a signature with them after the merge (455) and Play's
acceptance (452).

## 10. Manual checks

### 10.1 Results of 442–451 (M7)

Recorded in `TESTS.md` as stated by the maintainer and the runs:

- **442** ✅ pull request #93's `tests` run 51856399144, all four new jobs.
- **443** ✅ project `keltkey-play-signing`; bootstrap; first `apply` with 3 imports; second `apply` no changes;
  state in the bucket, no local state.
- **444** ✅ key `upload`, `ASYMMETRIC_SIGN`, HSM, `RSA_SIGN_PKCS1_4096_SHA256`, one version, no `importJob`,
  attestation `CAVIUM_V209`; key ring binding only `playUploadSigner` for the `principalSet` of repository id
  1476348927; no binding on the key; project policy only the owner and the KMS audit config; no service account.
- **445** ✅ the owner's `testIamPermissions` lists `cloudkms.cryptoKeyVersions.useToSign`, as `TECHNICAL.md` says.
- **446** ✅ certificate-mode run #1 (run id 51861990949, 2026-12-25): subject `CN=Joachim Keltsch upload key (Cloud
  HSM)`, valid until 2056-12-25, SHA-256
  `15:65:F0:15:F5:FE:B1:AA:BB:AC:01:2C:7F:5F:20:2F:B6:DC:7F:BE:90:F0:90:09:6E:8A:AE:3A:04:B4:6F:A4`.
- **447** ✅ run #2 (51862832450) refused with the expected message.
- **448** ✅ run #3 (51864042663) failed downloading `libkmsp11` (Node's fetch on the
  runner), fixed by pull request #94 (download with `curl`); run #4 (51868581709) on `diagnostic/hsm-trial2` at
  `03a719a` signed `2026.12.26.14-diagnostic` (`versionCode` 10014) with the HSM key, same certificate SHA-256;
  bundle not uploaded.
- **449** ✅ exactly two `AsymmetricSign` entries (2026-12-25 23:09:34 and 2026-12-26 00:12:32 UTC), both by
  `…/subject/repo:keltauth@362587799/keltkey-android@1476348927:environment:google-play`.
- **450** ✅ the provider's condition as designed (repository id, environment, `job_workflow_ref` of
  `prepare-play-hsm.yml` at the ref, `refs/heads/main` or `refs/heads/diagnostic/…`); the optional refusal tests
  were not run.
- **451** ◩ requested on 2026-12-26 with reason *Other*; Play's mail gives the new certificate's SHA-1
  `4D:11:AA:86:A6:9E:8E:F4:37:12:59:9E:A4:AD:7D:DE:27:62:E8:69` and MD5
  `18:5E:CB:63:EF:A5:02:E3:42:BB:6A:DC:FC:DC:64:21`, valid from 2026-12-28 07:45 UTC; the maintainer verified that
  the PEM's SHA-1 and SHA-256 match Play's mail and the certificate run. Remainder: Play showing the key as active.

### 10.2 New checks (T5)

- **453** — the pull request's `tests` passes; the jobs `play-version`, `play-bundle-check` and `sign-bundle` are not
  in it; `play-hsm-version`, `play-hsm-bundle-check`, `sign-bundle-hsm` and `play-signing-infra` run and pass (the
  change edits `tests.yml`, so every test runs).
- **454** — the settings: the four HSM settings are repository variables with the configuration's outputs and the
  PEM of 446; the environment `google-play` has no variable and no secret; its required reviewer, admin bypass and
  deployment branches `main` and `diagnostic/*` are unchanged. For upstream, 454 is recorded as ◩: no variable and no secret in the
  environment, from the maintainer's statement of 2026-12-26; remainder: the repository variables (shown by 455) and
  the unchanged protection (455 waits for the approval). The agent's account cannot read the variable and secret
  lists.
- **455** — after the merge, a run of `prepare-play-hsm` on a branch `diagnostic/‹topic›` created from `main`:
  `version` shows the run base 10 and a run number of 5 or more, `versionCode` 10010 + the run number, and passes
  without reading another workflow's runs; `sign` waits for the approval, signs, and its summary's SHA-256 equals
  that of 446; the bundle is not uploaded and the link is left unused.

## 11. Facts (T8)

1. **The `vars` context in a job with an environment** holds the environment's variables and the repository's (and
   the organisation's); a name defined at several levels takes the lowest level's value, the environment's
   (GitHub's documentation *Store information in variables*, "Configuration variable precedence"). Hence §6's order.
2. **The run counter belongs to the workflow file's path** (verified via the REST API, 2026-12-26):
   `prepare-play.yml` is workflow 464453210 at run #3, `prepare-play-hsm.yml` workflow 468514518 at run #4.
3. **`check-bundle-test.sh` calls `zip` and `unzip` itself** (its fixture builds the bundle with `zip`, its stub
   `aapt2` reads it with `unzip -l`), so `play-hsm-bundle-check` fails on a runner image without them.
4. **Upstream's settings** (maintainer, 2026-12-26; not verifiable by the agent, the lists answer 403): the
   environment's secrets and variables are removed; the four HSM settings are expected as repository variables;
   `PLAY_UPLOAD_HSM_RUN_BASE` is 10, `PLAY_VERSION_CODE_OFFSET` 10000, `VERSION_RUN_OFFSET` unset.
5. **`version` still needs `actions: read`:** `run_created_at` reads `GET /repos/‹repository›/actions/runs/‹id›`
   (prepare-play M11, T3).
6. **The subsection name *Signing with the Cloud HSM key*** is named by the action's `SEE` text and by the
   postcondition message in `infra/play-signing/main.tf`, which stays unchanged.

## 12. MUSTs kept and how they are checked

| MUST (earlier spec) | Static check (agent) | Real system (maintainer) |
|---|---|---|
| cloud-hsm-signing M3: only the environment's `sign` of `prepare-play-hsm.yml`, with approval, can sign | `infra/` unchanged apart from the comment of M11; `sign` the only job with `environment:` and `id-token: write` (§9.2) | 455 (the run waits for the approval) |
| cloud-hsm-signing M4: `sign` signs with the HSM key, no keystore secret | acceptance criterion 7; no `secrets.` in `prepare-play-hsm.yml` | 455 |
| cloud-hsm-signing M1, M29 | `infra/` unchanged apart from the comment of M11 | — (442–449 stay valid) |
| prepare-play M3, M5, M6; play-release-build M5 | §9.2 (permissions, environment) and the unchanged tag check in `version.py` | 455 |
