# Requirements: the signing jobs as a JavaScript action

Related: [design](design.md) ("M*n*", "T*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [post-build-signing requirements](../post-build-signing/requirements.md)

## Introduction

The CI signing jobs `sign` and `sign-nolog` of `.github/workflows/build-apk.yml` (spec `post-build-signing`, M15 and
M16) run their logic as six inline Bash steps, about 300 lines, including an `awk` parser for the signer's DN. They
are inline because the jobs check out nothing. After this change the logic is a JavaScript action of the repository,
`.github/actions/sign/`, that runs on the runner's Node.js 24 with its built-in modules only. Both jobs reference it
with the self-repository syntax `uses: $/.github/actions/sign`, which GitHub resolves to the workflow's own repository
at the running commit, without a checkout. The jobs keep downloading the unsigned APK and uploading the signed one with
the pinned `actions/download-artifact` and `actions/upload-artifact`. The action's post step removes the keystore.

What the jobs check, log, annotate, summarise and upload stays as it is. The pure parts of the action get `node:test`
unit tests, which the job `build` runs.

This spec replaces post-build-signing Requirement 8.2 ("Their logic SHALL be inline in the workflow, with a comment
that says why"), which implements post-build-signing M15's sentence "Their logic is inline in the workflow, with a
comment saying why." It also changes post-build-signing Requirement 10.5: the names `KELTKEY_DEV_KEYSTORE_PASSWORD`,
`KELTKEY_DEV_KEY_PASSWORD` and `KELTKEY_DEV_KEYSTORE_BASE64` also appear in `.github/actions/sign/`, which reads them
as inputs and names them in its messages (design T1, Requirement 6.5). Of post-build-signing Requirement 8.5 it
replaces only the mechanism of "decode the keystore into `$RUNNER_TEMP` with `umask 077`": the action writes the file
with mode `0600`, which gives the same permissions (design T7, Requirement 3.1).

It is the first of three planned changes to the workflows. Moving the workflow scripts into subfolders and merging
`verification-metadata.yml` into `build-apk.yml` are separate later changes.

The maintainer's decisions are recorded in the [design's decision log](design.md#0-decision-log-authority), which is
the authority.

## Glossary

- **Action:** `.github/actions/sign/`, with `action.yml`, the module `sign.mjs` and its test `sign.test.mjs`.
- **Signing jobs:** `sign` (needs `build`, variant `logging`) and `sign-nolog` (needs `build-nolog`, variant `nolog`).
- **Bash steps:** the steps of the signing jobs on `main` at `ade2807`: *Check the signing secrets*, *Check the tools
  and the app id*, *Read the certificate lists*, *Decode the dev keystore*, *Sign and check* and *Remove the dev
  keystore*.
- **Sign phase:** the part of the action that corresponds to the Bash step *Sign and check*: from the first check of
  the artifact to the last warning.
- **Reference run:** run [47166127271](https://github.com/keltauth/keltkey-android/actions/runs/47166127271) of
  `build-apk.yml`, a push to `main` at `ade2807`, whose `sign` and `sign-nolog` ran the Bash steps.

## Requirements

### Requirement 1: The action (M1–M3, T1–T6)

1. `.github/actions/sign/` SHALL hold exactly `action.yml`, `sign.mjs` and `sign.test.mjs`. `action.yml` SHALL declare
   `runs.using: node24`, `main: sign.mjs`, `post: sign.mjs` and `post-if: always()`.
2. `sign.mjs` SHALL be plain JavaScript that imports only `node:` built-in modules. There SHALL be no `package.json`,
   no `node_modules`, no committed bundle and no TypeScript under `.github/actions/`.
3. The action SHALL read its inputs only from the `INPUT_*` environment variables, write its output to the file named
   by `GITHUB_OUTPUT`, its post-step marker to `GITHUB_STATE`, its start marker to a file in `RUNNER_TEMP` and the
   job summary to `GITHUB_STEP_SUMMARY`. Every
   annotation SHALL be a workflow command whose message has `%`, CR and LF escaped as `%25`, `%0D` and `%0A`.
4. It SHALL run `aapt2`, `zipalign`, `apksigner` and `keytool` with `child_process.execFile`, never through a shell.
   The two passwords SHALL reach `keytool` (`-storepass:env`) and `apksigner` (`--ks-pass env:`, `--key-pass env:`)
   only through environment variables of that one child process, never as an argument and never in the log. No child
   process SHALL get an `INPUT_*`, `ACTIONS_*` or `STATE_*` variable.
5. It SHALL read the certificate lists from the GitHub contents API with the built-in `fetch` and the run's
   `github.token`.

### Requirement 2: The signing jobs (M4, M5)

1. Each signing job SHALL have three steps, shared through the YAML anchor `&sign-steps`: `actions/download-artifact`
   of `keltkey-dev-‹variant›-unsigned` into `unsigned/`; the step *Sign and check* with
   `uses: $/.github/actions/sign`; and `actions/upload-artifact` of `signed/*.apk` as `keltkey-dev-‹variant›-apk` with
   `if-no-files-found: error`, which runs only when the action's output `signed` is `true`.
2. The jobs SHALL keep `needs`, `if: vars.APPLICATION_ID != ''`, `timeout-minutes: 10`, `permissions: contents: read`
   and the pinned build-tools path. They SHALL have no checkout, no Gradle, no cache, no `run:` step and no action
   other than the two pinned artifact actions and the repository's own action. They SHALL stay the only jobs that
   reference the four `KELTKEY_DEV_*` secrets, and only the step *Sign and check* SHALL get them.
3. The comment above `sign` SHALL say that the signing logic is the repository's own action, taken from the run's
   commit without a checkout, and that no build code runs where the key is.
4. `build`, `build-nolog` and `combine` SHALL stay as they are, except the new test step of Requirement 5.3 in
   `build`.

### Requirement 3: Unchanged behaviour (M7)

1. The action SHALL run the checks of the Bash steps in their order: the four secrets; `apksigner`, `zipalign` and
   `aapt2` in the build-tools folder, then `keytool`, then the app id pattern; the two lists at `GITHUB_SHA`; the
   keystore decoded into `$RUNNER_TEMP/keltkey-dev.jks`, readable only by its owner; then the sign phase's seven
   numbered checks of post-build-signing design §7.2 step 6.
2. These annotations and log lines of the Bash steps SHALL stay word for word: the secrets notice and error, the tool
   and app id errors, "Read … at …." and "No folder … at ….", "Dev keystore decoded.", every check's error, the
   developer variables' warning, the empty release list's notice, "Signed ‹output›." and "Signing certificate SHA-256
   (Play Console format): ‹fingerprint›". The only other differences in the log and the annotations are those of
   design §6.
3. The job summary SHALL be byte for byte what the Bash step *Sign and check* wrote for the same inputs, including
   when a check fails, and SHALL be written only in the sign phase, as before.
4. The artifact names `keltkey-dev-logging-unsigned`, `keltkey-dev-nolog-unsigned`, `keltkey-dev-logging-apk` and
   `keltkey-dev-nolog-apk`, and the file names `‹APPLICATION_ID›.dev-‹variant›.apk`, SHALL stay.
5. WHEN a check of the sign phase fails, THEN the action SHALL delete `signed/`, write the summary and then the
   fingerprint's log line when the fingerprint is known, and fail the step, so the upload does not run.
6. WHEN a `pull_request` run lacks any of the four secrets, THEN the action SHALL give the notice, set `signed` to
   `false` and succeed; WHEN any other run lacks any, THEN it SHALL fail with the error naming them (post-build-signing
   M16). The download runs before this check (M5).
7. The DN parser, the list line rule, the fingerprint parsing and the Markdown code-cell escaping SHALL give the same
   results as the Bash and `awk` code for every input whose whitespace characters are ASCII, including quoted values,
   backslash escapes, `+` separators, a DN without CN and a CN with backticks or `|`. The action's whitespace is the
   ASCII set of design §4.2 in every locale (design §6).

### Requirement 4: Keystore removal (M6)

1. The action's post step SHALL remove `$RUNNER_TEMP/keltkey-dev.jks` whenever the main step ran, also after a failure
   or a cancellation, and SHALL log "Dev keystore removed." or "No dev keystore to remove.".
2. The post step SHALL do nothing else; in particular it SHALL never sign or check. Before any phase, the main step
   SHALL leave two independent marks of its start, the post-step marker in `GITHUB_STATE` and a start marker file in
   `RUNNER_TEMP`, and SHALL fail without running a phase when it cannot leave both. A start that finds either mark
   SHALL be a post step.
3. WHEN the removal fails, THEN the post step SHALL fail with an error annotation, which fails the job.

### Requirement 5: Tests (M8)

1. `sign.test.mjs` SHALL use only `node:test`, `node:assert` and other `node:` modules.
2. It SHALL cover the pure parts (Requirement 3.7, the secrets decision, the release and developer rows, the signer
   parsing, the summary rendering, the Base64 check, the workflow-command escaping and the child environment) and the
   flow of the action with stub tools and a stub `fetch`, including the failure paths that CI cannot reach with the
   real key.
3. The job `build` SHALL run it in a step *Test the signing action*, which first prints the Node.js version
   (`node --version`) and then runs `node --test .github/actions/sign/sign.test.mjs`, after *Test the signing helper*
   and before *Check the configuration*. The signing jobs SHALL not run it.
4. The existing tests and checks SHALL stay unchanged, in particular `docs/scripts/sign-dev-apk.sh` and
   `docs/scripts/sign-dev-apk-test.sh`.

### Requirement 6: Spec and documentation (M9, M10, T1)

1. This spec folder SHALL hold `requirements.md`, `design.md`, `tasks.md` and `device-test.md`; no earlier spec under
   `.kiro/specs/` SHALL change.
2. `TECHNICAL.md` SHALL describe the action, how the jobs reference it, its post step and the new test step, as design
   §8 gives, and its *Specs* table SHALL have one row for this spec.
3. `TESTS.md` and `device-test.md` SHALL hold checks 363–366.
4. `FORKING.md` and `README.md` stay unchanged, because what they say about the signing jobs stays true.
5. Outside `.kiro/specs/` and `TESTS.md`, the names `KELTKEY_DEV_KEYSTORE_PASSWORD`, `KELTKEY_DEV_KEY_PASSWORD` and
   `KELTKEY_DEV_KEYSTORE_BASE64` SHALL appear only in the step *Sign and check* of `sign`, in `.github/actions/sign/`,
   in the lists of repository secrets in `FORKING.md` and `TECHNICAL.md` and in the `base64` comment of
   `TECHNICAL.md`'s keytool block (replacing post-build-signing Requirement 10.5 for these names).

## Non-functional requirements

1. No password, keystore content or token is printed, written to the repository or passed on a command line.
2. Every `uses:` of a third-party or GitHub action is pinned to a full commit SHA; no `run:` contains `${{`.
3. The action needs the GitHub runner 2.336.0 or later for `$/`; GitHub-hosted runners have it (2.338.2 in the
   reference run).
4. `sign.mjs` is one module of roughly 300–350 lines and uses no API that Node.js 22 lacks, so its tests also run on
   a machine with Node.js 22.

## Acceptance criteria

1. `node --test .github/actions/sign/sign.test.mjs` passes locally and in the step *Test the signing action* of
   `build` (check 365).
2. Every `import` of `sign.mjs` and `sign.test.mjs` names a `node:` module or `./sign.mjs`;
   `git ls-files .github/actions` lists exactly the three files of Requirement 1.1.
3. The local differential check of design §7.4 shows the same summary, the same annotations and log lines (apart from
   design §6) and the same presence of `signed/` for the Bash steps and the action in every case it lists, and the
   same CN lists from `awk` and `dnCns` for its DN corpus.
4. In `.github/workflows/build-apk.yml`, the jobs `sign` and `sign-nolog` have no `run:` and no `actions/checkout`;
   `grep -n 'secrets\.' .github/workflows/build-apk.yml` shows matches only in the step *Sign and check* of `sign`;
   `git grep -nE 'KELTKEY_DEV_(KEYSTORE_PASSWORD|KEY_PASSWORD|KEYSTORE_BASE64)' -- ':!.kiro/specs' ':!TESTS.md'`
   matches only where Requirement 6.5 allows.
5. On the pull request (check 363): `sign` passes; its log shows
   `19:DB:C6:2D:88:8A:C7:A2:FE:DD:DF:D7:9B:5E:78:BC:89:79:03:E2:E6:C5:A8:4D:AB:2D:5D:44:7E:07:78:6A` and the log
   lines of check 363; its annotations' `annotation_level` and `message` equal the reference run's `sign`
   annotations' (design §6.8); `keltkey-dev-logging-apk` holds `app.keltkey.dev-logging.apk` with exactly that
   signer, aligned (`apksigner verify --print-certs`, `zipalign -c -P 16 -v 4`); the log shows the post step with
   "Dev keystore removed."; and the maintainer confirms on the run page that the summary, with the CN, that
   fingerprint, "On the list …: yes" and the release list row, matches the reference run's `sign` summary.
6. A `workflow_dispatch` of `build-apk.yml` on the branch with *LOGGING* `off` (check 364): `sign-nolog` does the same
   for `keltkey-dev-nolog-apk`, its annotations' `annotation_level` and `message` equal the reference run's
   `sign-nolog` annotations', the maintainer confirms that its summary matches the reference run's `sign-nolog`
   summary, and `combine` passes.
7. `git diff main --stat` shows no change under `docs/scripts/` and, under `.kiro/specs/`, only the new folder
   `sign-javascript-action/`.

## Out of scope

- Moving the workflow scripts into subfolders, and merging `verification-metadata.yml` into `build-apk.yml` (the two
  later changes).
- Any change to what the signing jobs check, or to their messages beyond design §6.
- Any change to the local helper `docs/scripts/sign-dev-apk.sh` and its test.
- npm packages, `@actions/core`, TypeScript, a bundle, `actions/setup-node`.
- A GitHub environment for the signing jobs; it belongs to the branch protection set up after the repository is public.
