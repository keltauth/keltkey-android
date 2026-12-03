# KeltKey — Design: the signing jobs as a JavaScript action

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [post-build-signing design](../post-build-signing/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M10**, its technical decisions **T1–T13**. Decisions of
earlier specs are always qualified with their spec folder name.

## 0. Decision log (authority)

### Maintainer decisions

| # | Decision | Overrules |
|---|---|---|
| M1 | **The signing logic is a JavaScript action of the repository** at `.github/actions/sign/`: `action.yml` and one plain-JavaScript module, `runs.using: node24`. No TypeScript. | **post-build-signing M15**, as far as the signing jobs' logic is inline in the workflow with a comment saying why (its Requirement 8.2); **post-build-signing T14**, as far as the shared step list consists of inline Bash steps |
| M2 | **Node.js built-ins only:** no npm package, no `@actions/core`, no committed bundle, no `package.json` dependencies. The action reads its inputs from `INPUT_*`, writes its output to `GITHUB_OUTPUT` and the summary to `GITHUB_STEP_SUMMARY` itself, with correct workflow-command escaping, and calls the GitHub API with the built-in `fetch` and the run's token. | — |
| M3 | **External tools run through `child_process.execFile`, never through a shell.** The passwords reach `apksigner` and `keytool` through the environment (`env:…`, `-storepass:env`), never as an argument or in a log. | — |
| M4 | **Both signing jobs reference the action as `uses: $/.github/actions/sign`**, which resolves to the workflow's own repository at the running commit without a checkout (runner 2.336.0 or later). The signing jobs keep no checkout, no Gradle, no cache and no third-party action besides the SHA-pinned `actions/download-artifact` and `actions/upload-artifact`, and stay the only jobs that reference the four `KELTKEY_DEV_*` secrets. | — |
| M5 | **Download and upload stay workflow steps** before and after the action. So the download runs before the secrets check, and the upload runs only when the action's output says that it signed. | **post-build-signing T14**, as far as every step after the secrets check depends on its output `skip` (its §7.2) |
| M6 | **The keystore is removed by the action's `post:` step**, with `post-if: always()`. | **post-build-signing M15**, as far as a workflow step removes the keystore |
| M7 | **The behaviour stays:** the same checks in the same order, the same job summary, the same artifact names, the same log and annotation messages, the same skip and failure rules for missing secrets. | — |
| M8 | **`node:test` unit tests** (built-ins only) cover the pure parts: the DN and CN parsing, the list line rule, the fingerprint parsing, the Markdown code-cell escaping, the summary rendering, the secrets check and the like. CI runs them in a job other than the signing jobs. The existing tests and checks stay unchanged. | — |
| M9 | **This spec folder** with its four files, written before the implementation. It replaces post-build-signing Requirement 8.2 (M1). No earlier spec changes. | — |
| M10 | **Documentation:** the current documents that describe the signing jobs, and the workflow comment that says why the logic is where it is, are updated. `docs/scripts/sign-dev-apk.sh` and its test stay untouched. | — |

### Technical decisions

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **The inputs carry the names of the values they hold:** `VARIANT`, `BUILD_TOOLS`, `APPLICATION_ID`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL`, the four `KELTKEY_DEV_*` secret names, and `TOKEN` with the default `${{ github.token }}`. The run's context comes from the runner's default variables; `GITHUB_EVENT_NAME` replaces the job variable `EVENT_NAME`. The action names the secrets in its messages, so the three secret names also appear in `.github/actions/sign/`. | **post-build-signing M24**, as far as `KELTKEY_DEV_KEYSTORE_PASSWORD`, `KELTKEY_DEV_KEY_PASSWORD` and `KELTKEY_DEV_KEYSTORE_BASE64` appear only in the jobs `sign` and `sign-nolog` and in `FORKING.md` and `TECHNICAL.md` (its Requirement 10.5) | §4.1, §4.3 |
| T2 | **Main and post are the same module.** Before any phase the main step creates the start marker `$RUNNER_TEMP/keltkey-sign-started` and appends `isPost=true` to `GITHUB_STATE`, which the runner passes to the post step as `STATE_isPost`; when it cannot do both, it fails and runs no phase. A start is a post step when `STATE_isPost` is `true` or the start marker exists; the post step only removes the keystore. | — | §4.2 |
| T3 | **The module exports pure functions, `run()` and `post()`,** and runs `main()` only when Node.js started it as its entry file, so `sign.test.mjs` can import it. `run()` gets the environment, `fetch` and the log writers as arguments. | — | §4.2 |
| T4 | **Runner files and workflow commands** are written by small functions: `escapeData` for annotation messages, `appendFileSync` for `GITHUB_OUTPUT`, `GITHUB_STATE` and `GITHUB_STEP_SUMMARY`. | — | §4.4 |
| T5 | **The lists come from the contents API through `fetch`** with the raw media type, the token, a 30-second timeout and no retry, decoded with `Buffer.toString('utf8')`. | **post-build-signing T14**, as far as the lists are read with `gh api` | §4.6 |
| T6 | **Every tool call goes through one `execFile` wrapper** that never throws, with the workspace as working directory, the relative paths of the Bash steps, and a child environment without `INPUT_*`, `ACTIONS_*` and `STATE_*` variables plus only the password variables that call needs. | — | §4.8 |
| T7 | **The keystore** is `$RUNNER_TEMP/keltkey-dev.jks`, written with mode `0600` after a strict Base64 check. | **post-build-signing M15**, as far as the keystore is decoded with `umask 077` (its Requirement 8.5) | §4.7 |
| T8 | **Two kinds of failure:** a check failure sets the summary's reason and gives the check's annotation; an unexpected failure gives one annotation and leaves the reason empty ("the job failed"). `run()` and `post()` return an exit code and never throw. The differences from the Bash steps are exactly those of §6. | — | §5, §6 |
| T9 | **The shared step list has three steps:** download, *Sign and check* (`id: sign`) and upload with `if: steps.sign.outputs.signed == 'true'`. The job `env` keeps only `VARIANT` and `BUILD_TOOLS`; `defaults.run` goes, because no `run:` step is left. The secrets are inputs of the one action step. | **post-build-signing T14**, as far as the secrets are `env` values of several steps | §3.1 |
| T10 | **The tests** are `.github/actions/sign/sign.test.mjs`: unit tests of the pure functions and flow tests of `run()` with stub tools and a stub `fetch`. The job `build` runs them in the step *Test the signing action* after *Test the signing helper*, on the runner image's `node`, which the step prints first. | — | §3.2, §7 |
| T11 | **A one-off differential check**, run locally before the pull request and not committed, runs the Bash steps and the action on the same stub tools and compares their output. | — | §7.4 |
| T12 | **Documentation** as §8. | — | §8 |
| T13 | **Facts to verify first** (task 1): §10. | — | §10 |

## 1. Overview

Today the signing jobs `sign` and `sign-nolog` run six inline Bash steps (post-build-signing §7.2). After this change
each job has three steps: the pinned `actions/download-artifact`, the repository's action `.github/actions/sign` as the
step *Sign and check*, and the pinned `actions/upload-artifact`. The action does what the Bash steps did between the
download and the upload, in the same order and with the same messages. Its post step removes the keystore.

```
sign / sign-nolog (no checkout, no Gradle, no cache)
  download-artifact keltkey-dev-‹variant›-unsigned ─► unsigned/
  Sign and check: uses $/.github/actions/sign  (main)
      inputs and runner variables ─► secrets ─► tools, app id ─► lists (API) ─► keystore ─► sign phase
      ─► summary, log line, output signed=true|false
  upload-artifact signed/*.apk as keltkey-dev-‹variant›-apk   (only if signed == 'true')
  Post Sign and check  (post, always): rm $RUNNER_TEMP/keltkey-dev.jks
```

`uses: $/…` makes GitHub take the action from the workflow's repository at the running commit, so the jobs still check
out nothing. The action runs on the runner's own Node.js 24 (`node24`), not the image's.

**Technology:** JavaScript ES modules (`.mjs`) on Node.js 24, `node:` built-in modules only (`node:fs`, `node:path`,
`node:child_process`, `node:url`, `node:os` in tests, `node:test`, `node:assert/strict`), the global `fetch`; the SDK's
build-tools 37.0.0 (`apksigner`, `zipalign`, `aapt2`) preinstalled on the runner image and the JDK's `keytool`; GitHub
Actions YAML. No new dependency, no `package.json`.

## 2. Files

| File | Change |
|---|---|
| `.github/actions/sign/action.yml` | new (§4.1) |
| `.github/actions/sign/sign.mjs` | new, an estimated 300–350 lines (§4) |
| `.github/actions/sign/sign.test.mjs` | new (§7) |
| `.github/workflows/build-apk.yml` | signing jobs (§3.1), test step in `build` (§3.2) |
| `TECHNICAL.md` | §8.1 |
| `TESTS.md` | checks 363–366 (§8.2) |

`FORKING.md` and `README.md` stay unchanged: they name the signing jobs, their secrets, their messages and the
artifacts, and all of these stay. `docs/scripts/sign-dev-apk.sh` and `docs/scripts/sign-dev-apk-test.sh` stay
unchanged (M10). The files are created with mode `644`; neither module is run directly as a program.

## 3. The workflow

### 3.1 The signing jobs (M4, M5, T9)

```yaml
  # Signs the developer build of build (post-build-signing M15). The only jobs with the dev key: no checkout, no
  # Gradle, no cache and no third-party action, so no build code runs where the key is. The signing logic is the
  # repository's own JavaScript action .github/actions/sign (sign-javascript-action M1); $/ takes it from the run's
  # commit without a checkout (sign-javascript-action M4), so this workflow and that action are the only files of the
  # commit that take effect here. The lists come from the run's commit through the API, never from the build's
  # artifact.
  sign:
    needs: build
    if: vars.APPLICATION_ID != ''
    runs-on: ubuntu-latest
    timeout-minutes: 10
    permissions:
      contents: read
    env:
      VARIANT: logging
      BUILD_TOOLS: /usr/local/lib/android/sdk/build-tools/37.0.0   # preinstalled on the runner image; pinned
    steps: &sign-steps
      # Runs before the secrets check, which is part of the action (sign-javascript-action M5).
      - uses: actions/download-artifact@9000827ccba6bdab643e8b6fd33ac0654aef8333 # v8
        with:
          name: keltkey-dev-${{ env.VARIANT }}-unsigned
          path: unsigned

      # The checks of post-build-signing M15 and M16 in their order (sign-javascript-action M7). Only this step gets
      # the four secrets; its post step removes the dev keystore, also after a failure or a cancellation
      # (sign-javascript-action M6).
      - name: Sign and check
        id: sign
        uses: $/.github/actions/sign
        with:
          VARIANT: ${{ env.VARIANT }}
          BUILD_TOOLS: ${{ env.BUILD_TOOLS }}
          APPLICATION_ID: ${{ vars.APPLICATION_ID }}
          DEVELOPER_NAME: ${{ vars.DEVELOPER_NAME }}
          DEVELOPER_EMAIL: ${{ vars.DEVELOPER_EMAIL }}
          KELTKEY_DEV_KEYSTORE_BASE64: ${{ secrets.KELTKEY_DEV_KEYSTORE_BASE64 }}
          KELTKEY_DEV_KEYSTORE_PASSWORD: ${{ secrets.KELTKEY_DEV_KEYSTORE_PASSWORD }}
          KELTKEY_DEV_KEY_ALIAS: ${{ secrets.KELTKEY_DEV_KEY_ALIAS }}
          KELTKEY_DEV_KEY_PASSWORD: ${{ secrets.KELTKEY_DEV_KEY_PASSWORD }}

      # Only an APK that passed every check (sign-javascript-action M5).
      - uses: actions/upload-artifact@cf430e030ddbb5b0abf93d22962f4752f3646cd9 # v7
        if: steps.sign.outputs.signed == 'true'
        with:
          name: keltkey-dev-${{ env.VARIANT }}-apk
          path: signed/*.apk
          if-no-files-found: error

  # The dev build without logging, signed in the same way (post-build-signing M15).
  sign-nolog:
    needs: build-nolog
    if: vars.APPLICATION_ID != ''
    runs-on: ubuntu-latest
    timeout-minutes: 10
    permissions:
      contents: read
    env:
      VARIANT: nolog
      BUILD_TOOLS: /usr/local/lib/android/sdk/build-tools/37.0.0   # preinstalled on the runner image; pinned
    steps: *sign-steps
```

`TOKEN` is not passed: its default `${{ github.token }}` in `action.yml` is the job's token with `contents: read`. The
step *Sign and check* has no `if:` of its own; whenever it runs, the runner registers its post step, which runs with
`post-if: always()` also after a failure or a cancellation. When the download fails, the action does not run and there
is no keystore to remove. When the action fails, the upload's implicit `success()` skips it; when the action skips signing, `signed` is `false`. `combine` stays as it is: it needs `sign` and
`sign-nolog` and downloads `keltkey-dev-*-apk`. The header comment above `build` (post-build-signing M14, M15) stays
true and stays unchanged, and so do the `BUILD_TOOLS_VERSION` comments.

The run types of post-build-signing §7.3 stay, with one difference: a pull request run that gets `vars` but no secrets
(Dependabot) now downloads the unsigned artifact before the action skips signing with the notice.

### 3.2 The test step in `build` (M8, T10)

After *Test the signing helper*, before *Check the configuration*:

```yaml
      # The signing action's tests (sign-javascript-action T10), on the runner image's Node.js; the action itself
      # runs on the runner's node24.
      - name: Test the signing action
        run: node --version && node --test .github/actions/sign/sign.test.mjs
```

The tests run in `build`, not in a job of their own, for the same reason as the helper's test (post-build-signing T10):
`build` has the checkout, and a failing test fails `build`, so `sign` does not run. The image's Node.js is used rather
than `actions/setup-node`, which would add an action for one command; image 20261122 ships Node.js 24.22.3, and the
module uses no API that Node.js 22 lacks (non-functional requirement 4), so a later image or a developer's Node.js
22 runs the same tests. `build-nolog` does not run them: it builds the same commit in the same run.

## 4. The action

### 4.1 `action.yml` (T1)

```yaml
# Signs the developer build in the signing jobs of build-apk.yml (sign-javascript-action M1). Node.js built-ins only
# (sign-javascript-action M2). Reads unsigned/ in the workspace and writes signed/‹APPLICATION_ID›.dev-‹VARIANT›.apk.
name: Sign the developer build
description: Checks and signs the unsigned developer build with the dev keystore (post-build-signing M15, M16).
inputs:
  VARIANT:
    description: logging or nolog
    required: true
  BUILD_TOOLS:
    description: Absolute path of the build-tools folder with apksigner, zipalign and aapt2
    required: true
  APPLICATION_ID:
    description: vars.APPLICATION_ID; the developer build's app id is ‹APPLICATION_ID›.dev
    required: true
  DEVELOPER_NAME:
    description: vars.DEVELOPER_NAME (blank gives the warning of check 7)
    required: false
  DEVELOPER_EMAIL:
    description: vars.DEVELOPER_EMAIL (blank gives the warning of check 7)
    required: false
  KELTKEY_DEV_KEYSTORE_BASE64:
    description: secrets.KELTKEY_DEV_KEYSTORE_BASE64; blank on a pull request skips signing
    required: false
  KELTKEY_DEV_KEYSTORE_PASSWORD:
    description: secrets.KELTKEY_DEV_KEYSTORE_PASSWORD; blank on a pull request skips signing
    required: false
  KELTKEY_DEV_KEY_ALIAS:
    description: secrets.KELTKEY_DEV_KEY_ALIAS; blank on a pull request skips signing
    required: false
  KELTKEY_DEV_KEY_PASSWORD:
    description: secrets.KELTKEY_DEV_KEY_PASSWORD; blank on a pull request skips signing
    required: false
  TOKEN:
    description: Token that reads the certificate lists (contents read)
    default: ${{ github.token }}
outputs:
  signed:
    description: "true when the APK is signed and passed every check, false when a pull request run skipped signing"
runs:
  using: node24
  main: sign.mjs
  post: sign.mjs
  post-if: always()
```

The four secrets are `required: false` because their absence is a case the action handles (§4.5 phase 2). The runner does not enforce `required`; the action checks what it needs.

### 4.2 Module layout and entry (T2, T3)

`sign.mjs` has three parts, in this order: the pure functions, the effectful `run()` and `post()`, and the entry.

The pure functions, all exported:

| Function | Returns |
|---|---|
| `isBlank(value)` | `true` when `value` is `undefined` or holds only the characters space, `\t`, `\n`, `\r`, `\v`, `\f` (the ASCII whitespace of `[[:space:]]`; the action does not depend on the locale, §6.7) |
| `escapeData(text)` | `text` with `%` → `%25`, `\r` → `%0D`, `\n` → `%0A`, in that order |
| `command(kind, message)` | `` `::${kind}::${escapeData(message)}\n` `` for `error`, `warning`, `notice` |
| `secretsDecision(inputs, eventName)` | `inputs` is an object keyed by the names of `SECRET_NAMES` (missing keys count as `undefined`). Returns `{ missing, skip, kind, message }`: `missing` the names of the blank secrets in the order of `SECRET_NAMES`; `skip` `true` only when `missing` is not empty and `eventName` is `pull_request`; `kind` `'notice'`, `'error'` or `null` (none missing); `message` the bare annotation text of §4.5 phase 2 without `::…::` and newline, or `null` |
| `isAppId(value)` | `/^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+$/.test(value)` |
| `listLines(text)` | the list line rule: `text.split('\n')`, each line with leading and trailing characters of the `isBlank` set removed, without lines that are empty or start with `#` |
| `releaseRow(text)` | `"no folder"` for `null`; for zero lines `"empty: release builds show the stub until the Play app signing fingerprints are added (TECHNICAL.md, *Release procedure*)"`; otherwise `` `${n} fingerprints` `` (also for 1, as before) |
| `developerRow(name, email)` | `{ unset, cell }`: `unset` the blank ones of `DEVELOPER_NAME`, `DEVELOPER_EMAIL`; `cell` `"both set"` or `` `not set: ${unset.join(', ')}` `` |
| `keytoolFingerprint(output)` | capture 1 of the first line matching `/^[ \t\n\r\v\f]*SHA256: ([0-9A-F]{2}(?::[0-9A-F]{2}){31})$/`, or `null` |
| `signerCerts(output)` | `{ digests, dns }`: the distinct captures of `/^(?:Signer #[0-9]+\|V[0-9.]+ Signer:) certificate SHA-256 digest: ([0-9a-f]{64})$/` and of `/^(?:Signer #[0-9]+\|V[0-9.]+ Signer:) certificate DN: (.*)$/s` over the lines, empty captures left out (as `grep -c .` did) |
| `playFormat(hex)` | uppercase, a `:` between every two characters |
| `dnCns(dn)` | the CN values of the DN (§4.9) |
| `codeCell(value)` | the value as a Markdown code span in a table cell (§4.9) |
| `cnCell(dn)` | `dnCns(dn).map(codeCell).join(', ')`, or `"— (the DN has no CN)"` when that list is empty |
| `renderSummary(row)` | the summary (§4.10) |
| `decodeBase64(text)` | a `Buffer`, or `null` when `text` without its `\n` characters does not match `/^(?:[A-Za-z0-9+/]{4})*(?:[A-Za-z0-9+/]{2}==\|[A-Za-z0-9+/]{3}=)?$/` (canonical padded Base64 with optional line feeds; GNU `base64 --decode` also accepts concatenated padded groups, which `base64 -w0` never produces, §6.3) |
| `childEnv(env, extra)` | a copy of `env` without the keys matching `/^(INPUT\|ACTIONS\|STATE)_/`, with `extra` added |

In this table `\|` stands for `|` inside the patterns. Lines are split on `\n` only, as `sed` and `grep` do; the `s`
flag of the DN pattern makes `.` match every character of the line, also `\r`, U+2028 and U+2029. Every pattern is
anchored with `^…$` on one line and has no `m` flag.

`export const SECRET_NAMES = ['KELTKEY_DEV_KEYSTORE_BASE64', 'KELTKEY_DEV_KEYSTORE_PASSWORD', 'KELTKEY_DEV_KEY_ALIAS',
'KELTKEY_DEV_KEY_PASSWORD']`, the order of the Bash step.

The effectful functions:

- `export async function run({ env, fetch, out })` runs the main step's phases (§4.5) and returns `0` or `1`. `env` is
  the process environment, `fetch` the global `fetch`, `out` an object with `stdout(text)` and `stderr(text)`, by
  default `(text) => process.stdout.write(text)` and `(text) => process.stderr.write(text)`. It catches every
  exception (§5).
- `export function post({ env, out })` removes the keystore (§4.7) and returns `0` or `1`.
- `export function markStart({ env, out })` leaves the two marks of the main step's start (R4.2) and returns `true`
  when both are written. It always attempts both, in this order, each in its own `try`:
  1. the start marker: `RUNNER_TEMP` blank → error "The runner did not set RUNNER_TEMP."; else
     `writeFileSync(join(RUNNER_TEMP, STARTED), '', { flag: 'wx', mode: 0o600 })`;
  2. the post-step marker: `GITHUB_STATE` blank → error "The runner did not set GITHUB_STATE."; else
     `appendFileSync(GITHUB_STATE, 'isPost=true\n')`.

  A write that throws gives the error "The sign action could not mark its start: ‹error.message›". `export const
  STARTED = 'keltkey-sign-started'`.
- `export function isPostStart(env)`: `env.STATE_isPost === 'true'`, or `RUNNER_TEMP` is not blank and
  `existsSync(join(RUNNER_TEMP, STARTED))`.
- `async function main()`: `isPostStart(process.env)` → return `post(…)`. Otherwise `markStart(…)`; `false` → return
  `1` without running any phase; `true` → return `run(…)`.

Why two marks: the post step must never sign (R4.2), also when one channel fails. The runner empties `RUNNER_TEMP`
at the start of each job, so in a job that uses the action once, only a post step can find the start marker. When the
main step leaves both marks, the post step finds at least the file, even if the runner did not pass `STATE_isPost`.
When the main step leaves only one mark, it runs no phase and writes no keystore, and its post step finds that mark.
When it leaves neither, its post step finds none, tries to leave both itself and fails without a phase, unless both
writes that just failed in the main step now succeed, which needs the runner's files or variables to change between
two steps. The signing jobs use the
action once per job; a second use in one job would find the first one's marker and only remove the keystore. The
`wx` flag makes the write fail instead of reusing a marker that appeared after `isPostStart` looked. The post step
leaves the marker in place; the runner empties `RUNNER_TEMP`.

The entry: `if (process.argv[1] && realpathSync(process.argv[1]) === fileURLToPath(import.meta.url)) process.exitCode
= await main();`. The module has no other top-level side effect, so importing it in a test runs nothing, and the post
step, which starts the same file, never runs a main phase.

### 4.3 Inputs and the runner's variables (T1)

The action reads input `X` from `env['INPUT_X']`; the runner upper-cases the names. It never trims a value, as the
Bash steps did not. Validation, all in phase 1 of §4.5 except where noted:

| Value | Rule | On failure |
|---|---|---|
| `GITHUB_WORKSPACE`, `GITHUB_OUTPUT`, `GITHUB_STEP_SUMMARY`, `RUNNER_TEMP`, `GITHUB_API_URL`, `GITHUB_REPOSITORY`, `GITHUB_SHA`, `GITHUB_EVENT_NAME` | set and not blank | error "The runner did not set ‹NAME›.", exit 1 |
| `VARIANT` | `logging` or `nolog` | error "The input VARIANT is ‹value›, not logging or nolog.", exit 1 |
| `BUILD_TOOLS` | an absolute path (`path.isAbsolute`) | error "The input BUILD_TOOLS is not an absolute path.", exit 1 |
| `TOKEN` | not blank | error "The input TOKEN is empty.", exit 1 |
| the four secrets | not blank | phase 2 |
| `APPLICATION_ID` | `isAppId` | phase 3: error "APPLICATION_ID is not an app id.", exit 1 |
| `DEVELOPER_NAME`, `DEVELOPER_EMAIL` | optional | blank ones go into the summary row and the warning |

The rows for the runner variables, `VARIANT`, `BUILD_TOOLS` and `TOKEN` guard values that were job constants before;
the workflow of §3.1 always satisfies them. No value is ever printed in these messages except `VARIANT`.

### 4.4 Runner files and workflow commands (T4)

- Annotations: `out.stdout(command(kind, message))`. Every message of §4.5 goes through `escapeData`, so a newline in
  a package name or an API message cannot start a second workflow command. There are no command properties
  (`title`, `file`), so property escaping is not needed.
- Output: `appendFileSync(GITHUB_OUTPUT, 'signed=true\n')` or `'signed=false\n'`. Only these two fixed lines are
  written, so the heredoc form is not needed.
- State: `appendFileSync(GITHUB_STATE, 'isPost=true\n')` and the empty start marker file in `RUNNER_TEMP`, both by
  `markStart` (§4.2).
- Summary: `appendFileSync(GITHUB_STEP_SUMMARY, renderSummary(…))`, once, at the end of the sign phase.
- Log lines: `out.stdout(line + '\n')`.

### 4.5 The phases of the main step (M7)

With `id = APPLICATION_ID + '.dev'`, `input = id + '-' + VARIANT + '-unsigned.apk'`, `output = 'signed/' + id + '-' +
VARIANT + '.apk'` and `devList = 'app/signing-certificates/' + id + '/certificates.txt'`. Paths in messages and tool
arguments are relative to `GITHUB_WORKSPACE`, as in the Bash steps; every file system call joins them with
`GITHUB_WORKSPACE` (`join(GITHUB_WORKSPACE, …)`), so a flow test that runs in-process touches only its temporary
workspace.

1. **Inputs** (§4.3).
2. **Secrets** (post-build-signing M16). `secretsDecision` with the four `INPUT_KELTKEY_DEV_*` values keyed by their
   names; when `kind` is not `null`, `out.stdout(command(kind, message))`. None blank → go on. Some blank and
   `GITHUB_EVENT_NAME` is `pull_request` → notice "This pull request run has no dev key (‹names›); its APK stays
   unsigned.", output `signed=false`, return `0`. Otherwise → error "Missing repository secrets: ‹names›. See
   FORKING.md.", return `1`. ‹names› is `missing.join(', ')`. No value is printed.
3. **Tools and app id.** For `apksigner`, `zipalign`, `aapt2` in this order: `accessSync(BUILD_TOOLS + '/' + tool,
   X_OK)`, else error "‹BUILD_TOOLS›/‹tool› is missing on this runner image.". Then `keytool`: the first entry `dir`
   of `env.PATH` (split on `:`, empty entries skipped) where `statSync(dir + '/keytool').isFile()` (which follows
   symlinks, as `command -v` does, so an alternatives link is found) and `accessSync(…, X_OK)` both succeed; else
   `(JAVA_HOME || '/nonexistent') + '/bin/keytool'` with `X_OK`; else error "keytool is missing on this runner image
   (neither on PATH nor in $JAVA_HOME/bin)." (with a literal `$JAVA_HOME`). The found path is used in phase 6. Then
   `isAppId(APPLICATION_ID)`, else error "APPLICATION_ID is not an app id.".
4. **Lists** (§4.6), first `id`'s list, then `APPLICATION_ID`'s.
5. **Keystore** (§4.7): "Dev keystore decoded.".
6. **Sign phase.** First `release = releaseRow(releaseText)` and `developer = developerRow(…)`; then `fingerprint =
   null`, `cn = '—'`, `onList = '—'`, `signedWith = ''`, `reason = ''`. Then, in `try`, the checks; a check failure
   is `fail(message)`: `reason = message`, error annotation, end of the checks.
   1. The entries of `readdirSync(join(GITHUB_WORKSPACE, 'unsigned'))` whose names do not start with `.` (none when
      the folder does not exist) are exactly
      `[input]`, else "The artifact does not hold exactly ‹input›.". `aapt2 dump packagename unsigned/‹input›`; when
      it fails, unexpected failure "aapt2 could not read unsigned/‹input›."; its first stdout line (up to the first
      `\n`) is `package`; `package !== id` → "‹input›'s package is ‹package›, not ‹id›.".
   2. `keytool -list -v -keystore ‹keystore› -alias ‹alias› -storepass:env KELTKEY_DEV_KEYSTORE_PASSWORD`; when it
      fails → "keytool could not read the dev keystore.". `fingerprint = keytoolFingerprint(stdout + '\n' + stderr)`;
      `null` → "keytool printed no SHA-256 fingerprint for the dev keystore.".
      `listLines(devText).includes(fingerprint)` → `onList = 'yes'`; else `onList = 'no'` and "‹id› would be signed with
      ‹fingerprint›, which is not on ‹devList›; add the fingerprint there (with its proof) or use the right key.".
      keytool's output is never printed.
   3. `zipalign -c -P 16 -v 4 unsigned/‹input›`; when it fails → "‹input› is not aligned for 16 KB pages (zipalign -c
      -P 16 -v 4).".
   4. `mkdirSync(join(GITHUB_WORKSPACE, 'signed'), { recursive: true })`; `apksigner sign --ks ‹keystore›
      --ks-key-alias ‹alias› --ks-pass env:KELTKEY_DEV_KEYSTORE_PASSWORD --key-pass env:KELTKEY_DEV_KEY_PASSWORD
      --v1-signing-enabled false --v2-signing-enabled true --v3-signing-enabled true --v4-signing-enabled false
      --alignment-preserved --out ‹output› unsigned/‹input›` (post-build-signing T15); when it fails → "apksigner could
      not sign ‹input›.". Then `signedWith = 'dev keystore'`.
   5. `apksigner verify --print-certs ‹output›`; when it fails, its stdout and then its stderr go to the log and →
      "apksigner could not verify ‹output›.". `signerCerts(stdout + '\n' + stderr)`: `digests.length !== 1` →
      "‹output› has ‹n› signing certificates; expected one."; `playFormat(digests[0]) !== fingerprint` → "‹output› is
      not signed with the dev keystore's certificate."; `dns.length !== 1` → "Expected one signing certificate DN in
      ‹output›.". Then `cn = cnCell(dns[0])`.
   6. `zipalign -c -P 16 -v 4 ‹output›`; when it fails → "‹output› is not aligned for 16 KB pages (zipalign -c -P 16
      -v 4).".
   7. When `developer.unset` is not empty: warning "The APK is signed with the dev keystore, but ‹unset joined by
      ', '› is not set; its privacy policy names no developer.". When `release` starts with `empty`: notice "The
      release list is empty; release builds show the stub.". Then the log line "Signed ‹output›.".

   In `catch (error)`, before the `finally`: the error annotation "The sign action failed: ‹error.message›" and
   `error.stack` to `out.stderr`; `reason` stays empty and the phase returns `1` after the `finally`. So an unexpected
   exception in the sign phase (for example a failing `mkdirSync`) is printed inside phase 6, not by the outer `catch`
   of `run()`.

   In `finally`: when the checks did not all pass, `rmSync(join(GITHUB_WORKSPACE, 'signed'), { recursive: true,
   force: true })`; then the
   summary with `signedWith || '— (not signed: ' + (reason || 'the job failed') + ')'`; then, when `fingerprint` is
   known, the log line "Signing certificate SHA-256 (Play Console format): ‹fingerprint›". So every failure of the
   sign phase, a check's or an exception's, prints in the order of the Bash trap: annotation, summary, fingerprint
   line. An exception thrown by the `finally` itself (the summary cannot be written) reaches the outer `catch` of
   `run()` (§5).
7. **Output** `signed=true`, return `0`.

A failure in phases 1–5 writes no summary, as before. ‹keystore› is the absolute path of §4.7, ‹alias› the input
`KELTKEY_DEV_KEY_ALIAS`; the alias is a secret, so the runner masks it in the log, as it did in the Bash steps.

### 4.6 The lists (T5)

For `name` of `[id, APPLICATION_ID]`, with `path = 'app/signing-certificates/' + name + '/certificates.txt'`:

```js
const response = await fetch(`${GITHUB_API_URL}/repos/${GITHUB_REPOSITORY}/contents/${path}?ref=${GITHUB_SHA}`, {
  headers: {
    Accept: 'application/vnd.github.raw+json',
    Authorization: `Bearer ${TOKEN}`,
    'X-GitHub-Api-Version': '2022-11-28',
    'User-Agent': 'keltkey-sign-action',
  },
  signal: AbortSignal.timeout(30_000),
});
```

- `200`: the text is `Buffer.from(await response.arrayBuffer()).toString('utf8')`, which keeps a byte order mark as
  the Bash steps did; log "Read ‹path› at ‹GITHUB_SHA›.".
- `404` for `APPLICATION_ID`'s list: `null`; log "No folder app/signing-certificates/‹name› at ‹GITHUB_SHA›.".
- Any other status, also `404` for `id`'s list: error "Could not read ‹path› at ‹GITHUB_SHA›: HTTP ‹status›" plus
  ": ‹message›" when the body is JSON with a string `message`; return `1`. A body that is not JSON (its `JSON.parse` error
  is caught here), or JSON without a string `message`, gives "HTTP ‹status›" only.
- `fetch` throws (network error, timeout): error "Could not read ‹path› at ‹GITHUB_SHA›: ‹error.message›" plus
  " (‹error.cause.message›)" when there is a cause; return `1`.

The whole request counts as one operation, including reading the body: one `try` covers the `fetch` call and
`response.arrayBuffer()` (or the error body's `response.text()`), so an exception while reading the body (a timeout
or a broken connection after the headers) gives the same "Could not read ‹path› at ‹GITHUB_SHA›: ‹error.message›"
message as a throwing `fetch`, never "The sign action failed".

`APPLICATION_ID` passed `isAppId` and `GITHUB_SHA` is hex, so the URL needs no encoding. `fetch` follows redirects and
drops `Authorization` on a redirect to another origin. There is no retry, as with `gh api`. The token appears only in
the header.

### 4.7 The keystore (T7)

The path is `path.join(RUNNER_TEMP, 'keltkey-dev.jks')`.

- **Decode** (phase 5): `decodeBase64(KELTKEY_DEV_KEYSTORE_BASE64)`; `null` → error "KELTKEY_DEV_KEYSTORE_BASE64 is
  not valid Base64.", return `1`, nothing written. Else `writeFileSync(path, buffer, { mode: 0o600 })` and
  `chmodSync(path, 0o600)`, the effect of `umask 077`; log "Dev keystore decoded.".
- **Remove** (`post()`): `RUNNER_TEMP` unset → error "The runner did not set RUNNER_TEMP.", return `1`. The file does
  not exist → log "No dev keystore to remove.", return `0`. Else `rmSync(path, { force: true })`, log "Dev keystore
  removed.", return `0`. An exception → error "Could not remove the dev keystore: ‹error.message›", return `1`, which
  fails the job.

### 4.8 Tool calls (M3, T6)

```js
function tool(file, args, { cwd, env }) // → Promise<{ ok, stdout, stderr }>
```

wraps `execFile(file, args, { cwd, env, encoding: 'utf8', maxBuffer: 64 * 1024 * 1024 }, callback)`; `ok` is `true`
when the callback's `error` is `null`. A non-zero exit, a signal, a failed start (`ENOENT`, `EACCES`) and an exceeded
buffer all give `ok: false`; the wrapper never throws. There is no `shell` option. `cwd` is `GITHUB_WORKSPACE`. There
is no timeout of its own; the job's `timeout-minutes: 10` stops a hung tool, and the post step still removes the
keystore.

| Call | `extra` of `childEnv` | Printed |
|---|---|---|
| `aapt2 dump packagename …` | — | stderr |
| `keytool -list -v …` | `KELTKEY_DEV_KEYSTORE_PASSWORD` | nothing |
| `zipalign -c -P 16 -v 4 …` (both) | — | stderr; stdout dropped |
| `apksigner sign …` | `KELTKEY_DEV_KEYSTORE_PASSWORD`, `KELTKEY_DEV_KEY_PASSWORD` | stdout, then stderr |
| `apksigner verify --print-certs …` | — | stdout, then stderr, only when it fails |

This is what the Bash steps printed. Tool output is written unchanged with `out.stdout`, after the tool exits, stdout
then stderr, so its order relative to the annotations, which also go to `out.stdout`, is fixed (§6.8).
`apksigner` is a shell script of the build-tools that starts Java; `execFile`
starts it through its `#!` line, which is not a shell of the action's. The child environment drops every input
(they hold the secrets and the token) and `ACTIONS_*` (the runtime token the runner gives JavaScript actions), so
`aapt2` and `zipalign` see no secret at all, where in the Bash step *Sign and check* they saw all three.

### 4.9 DN parser and code cell (R3.7)

`dnCns(dn)` is the `awk` program of the Bash step, translated statement by statement. With `s = dn`, `n = s.length`,
`i = 0` and `ch(k) = s.charAt(k)`, which is `''` beyond the end like `awk`'s `substr`:

```
while i < n:
  key = '';  while i < n and ch(i) != '=': key += ch(i); i++
  i++                                           # the '='
  while i < n and ch(i) == ' ': i++
  val = ''
  if ch(i) == '"':
    i++
    while i < n and ch(i) != '"':
      if ch(i) == '\\': i++                    # the escaped character, '' at the end
      val += ch(i); i++
    while i < n and ch(i) != ',' and ch(i) != '+': i++
  else:
    while i < n and ch(i) != ',' and ch(i) != '+':
      if ch(i) == '\\': i++
      val += ch(i); i++
    val = val without trailing ' '
  i++                                           # the separator
  key = key without leading and trailing ' '
  if key.toUpperCase() == 'CN': result.push(val)
```

So an unquoted escaped space at the end is removed with the other trailing spaces, as in `awk`, and a CN without `=`
gives an empty value. The characters it treats specially are all ASCII, so treating a UTF-16 string by code units gives
the result `awk` gives on UTF-8 bytes; no character other than `c`, `n`, `C`, `N` upper-cases to `C` or `N`.

`codeCell(value)` is the Bash function `code_cell`:

```js
let fence = '`';
while (value.includes(fence)) fence += '`';
const span = fence.length === 1 ? fence + value + fence : `${fence} ${value} ${fence}`;
return span.replaceAll('|', '\\|');
```

Only the CN values are escaped; the other cells are written as the Bash step wrote them.

### 4.10 The summary (R3.3)

`renderSummary({ file, cn, fingerprint, signedWith, onList, devList, release, developer })` returns these lines, each
ending in `\n`, with no blank line (as the Bash `echo`s wrote them):

```
### Signing certificate of ‹file›
| | |
|---|---|
| Certificate CN | ‹cn› |
| SHA-256 (Play Console format) | `‹fingerprint›` or — |
| Signed with | ‹signedWith› |
| On the list ‹devList› | ‹onList› |
| Release list | ‹release› |
| Developer variables | ‹developer› |
```

`file` is `path.basename(output)`.

## 5. Error handling

| Operation | Failure | Kind | Caller gets | Logged |
|---|---|---|---|---|
| entry (`markStart`) | `RUNNER_TEMP` or `GITHUB_STATE` unset, or the start marker or the state append cannot be written | fatal | exit 1, no phase runs; the other mark is still attempted | one error annotation per failed mark (§4.2) |
| phase 1 | runner variable or input invalid (§4.3) | fatal, configuration | exit 1 | error annotation |
| phase 2 | secrets blank on `pull_request` | expected | exit 0, `signed=false`; the upload is skipped | notice |
| phase 2 | secrets blank otherwise | fatal | exit 1 | error naming the secrets |
| phase 3 | tool missing, `keytool` missing, app id invalid | fatal | exit 1 | error annotation |
| phase 4 | HTTP status other than 200 (and 404 for the release list), network error, timeout, also while the body is read | fatal; a re-run may pass | exit 1 | error with the detail of §4.6 |
| phase 5 | invalid Base64 | fatal | exit 1, no file | error annotation |
| phase 5 | write fails | unexpected | exit 1 | error "The sign action failed: ‹message›" |
| phase 6 | a check of §4.5 fails | fatal | exit 1; `signed/` deleted; summary and fingerprint line written | the check's error annotation |
| phase 6 | `aapt2` fails, or any exception | unexpected | exit 1; `signed/` deleted; summary with "— (not signed: the job failed)" unless signed | first the error annotation ("aapt2 could not read …" with `aapt2`'s stderr, or "The sign action failed: ‹message›" from phase 6's `catch` with the stack to stderr), then the summary and the fingerprint line |
| any phase | any other exception | unexpected | exit 1 | error "The sign action failed: ‹message›"; the stack to stderr |
| post | `RUNNER_TEMP` unset, or the removal fails | fatal | exit 1; the job fails | error annotation |

`run()` catches everything with one outer `try`. Phase 6 has its own `catch` and `finally` (§4.5), so an exception
there is annotated before the summary is written; only an exception of the `finally` itself reaches the outer `catch`. An exception message
never contains a password: no password is in an argument, and the wrapper of §4.8 does not throw. The stack trace
holds only file paths and function names.

## 6. Differences from the Bash steps

These are the only differences of the log, the annotations and the workflow's steps; the summary, the artifacts and
every other message stay (M7).

1. **Step layout.** The six Bash steps become one step *Sign and check*, whose header lists its inputs, the secrets as
   `***`, and a post step *Post Sign and check* with "Dev keystore removed." or "No dev keystore to remove.". The
   download runs first (M5).
2. **Error detail of the lists:** "HTTP ‹status›: ‹message›" or the `fetch` error's message, where `gh` printed its own
   text such as "gh: Not Found (HTTP 404)".
3. **Failures that the Bash steps left to `set -e`** now give one error annotation: `aapt2` failing ("aapt2 could not
   read unsigned/‹input›."), invalid Base64 ("KELTKEY_DEV_KEYSTORE_BASE64 is not valid Base64."), and any other
   exception ("The sign action failed: ‹message›"). Bash printed the tool's own error and the runner's exit status
   line. The summary of such a failure in the sign phase is "— (not signed: the job failed)" as before. Concatenated
   padded Base64 groups such as `YQ==YQ==`, which GNU `base64 --decode` accepted, count as invalid; `base64 -w0`
   never produces them.
4. **Guards for former job constants** (§4.3), which the workflow always satisfies.
5. **Lists in memory.** The lists are no longer written to `lists/` in the workspace.
6. **Child environment.** `aapt2`, `zipalign` and `apksigner verify` get no secret in their environment (§4.8).
7. **Whitespace is ASCII only.** The Bash steps' `[[:space:]]` followed the runner's locale; under a UTF-8 locale it
   also matched U+1680, U+2000–U+2006, U+2008–U+200A, U+2028, U+2029, U+205F and U+3000. The action treats these as
   ordinary characters in the secrets check, the developer variables, the list line rule and the `SHA256:` line of
   `keytool` (§4.2).
8. **Output timing and escaping.** Tool output appears after the tool exits instead of streaming, stdout before
   stderr (§4.8). Annotation messages are escaped (§4.4), so a literal `%0A` in a message stays literal where the
   Bash `echo` made it a line break. The annotations' file and line, which the runner chooses, can differ from the
   reference run's. Empty `PATH` entries are not searched for `keytool`, where `command -v` read them as the current
   folder.
9. **Cancellation.** A cancelled run ends the action without its summary and fingerprint line, where the Bash trap
   still wrote them, because Node.js runs no `finally` when the runner's SIGINT or SIGTERM ends it. The upload does
   not run in either case, and the post step removes the keystore.

## 7. Testing

### 7.1 Unit tests (`sign.test.mjs`, pure functions)

- `escapeData` and `command`: `%`, CR, LF and `%0A` itself (`%250A`).
- `isBlank`: `undefined`, `''`, `' \t\n\r\v\f'` blank; `'a'`, `' a '`, `'\u2003'`, `'\u00a0'` not (§6.7).
- `secretsDecision`: none blank → `missing` empty, `skip` `false`, `kind` and `message` `null`; two blank on
  `pull_request` → `kind` `'notice'`, the exact bare message with "KELTKEY_DEV_KEYSTORE_PASSWORD,
  KELTKEY_DEV_KEY_PASSWORD" and `skip` `true`; the same on `push` and `workflow_dispatch` → `kind` `'error'`, the
  exact bare message, `skip` `false`; a secret of whitespace only and a missing key count as blank.
- `isPostStart`: `STATE_isPost` `true` → `true`; the start marker in `RUNNER_TEMP` → `true`; neither, or `RUNNER_TEMP`
  unset → `false`.
- `markStart`: writes the empty marker with mode `0600` and appends `isPost=true\n`; with `RUNNER_TEMP` unset it
  still appends the state line, gives "The runner did not set RUNNER_TEMP." and returns `false`; with `GITHUB_STATE`
  unset it still writes the marker and returns `false`; with an existing marker it gives "The sign action could not
  mark its start: …" and returns `false`.
- `isAppId`: `app.keltkey`, `a_b.c1` valid; `app`, `1a.b`, `a-b.c`, `a..b`, `a.b\n` invalid.
- `listLines`: comments, blank lines, leading and trailing spaces and tabs, CRLF lines, `  # x` as a comment, a last
  line without `\n`, a non-breaking space kept.
- `releaseRow` for `null`, comments only, one line ("1 fingerprints"), two lines; `developerRow` for both set, one
  whitespace-only, both unset.
- `keytoolFingerprint`: a `keytool -list -v` sample with `SHA1:` and `SHA256:` lines; leading tab; lowercase hex not
  matched; the first of two; none.
- `signerCerts` and `playFormat`: a v2 and v3 sample whose lines repeat one digest and one DN (one each); two signers;
  the `V3.1 Signer:` form; an empty DN not counted; a DN with `\u2028` matched.
- `dnCns`, at least: `C=US, O=Android, CN=Android Debug`; `CN=app.keltkey.dev`; `cn=a`; ` CN =x`;
  `CN="a, \"b\" \\ c", O=x`; `CN=a\, b`; `CN=a+CN=b`; `CN=a  , O=b` (trailing spaces cut); `CN=a\` followed by a
  space (cut as well); `O=x` (none); `CN` (empty value); `CN="unterminated`; `CN=` followed by a lone backslash.
- `codeCell`: `a` gets a one-backtick fence without spaces; a value with one backtick a two-backtick fence with a
  space on each side; a value with two backticks in a row a three-backtick fence; `a|b` gets its `|` escaped as `\|`.
- `cnCell`: no CN → "— (the DN has no CN)"; two CNs joined by ", ".
- `renderSummary`: the exact text of a success and of a failure before signing (fingerprint `—`, "— (not signed:
  ‹reason›)").
- `decodeBase64`: a valid value with line feeds; with a space, a CR, a missing `=`, a `-` → `null`.
- `childEnv`: drops `INPUT_X`, `ACTIONS_RUNTIME_TOKEN`, `STATE_isPost`; keeps `PATH`, `JAVA_HOME`; adds `extra`.

### 7.2 Flow tests (`run()` and `post()`)

Each case makes a temporary workspace, `RUNNER_TEMP`, `GITHUB_OUTPUT`, `GITHUB_STEP_SUMMARY` and a build-tools folder
with `#!/bin/sh` stubs `aapt2`, `zipalign`, `apksigner`, plus a stub `keytool` in a separate stub folder. The stubs
read their behaviour from files in the temporary folder (package name, exit statuses, the `verify` lines, the
`SHA256:` line), append their arguments to a log, and record whether their environment holds a variable matching
`KELTKEY_DEV_` or `INPUT_`. `apksigner sign` copies the input to `--out` and checks that both password variables hold
the test passwords. `fetch` is a stub that returns given responses per path and records the request headers. `out`
collects stdout and stderr.

The tests never pass `process.env` through, so a `keytool` or `JAVA_HOME` of the machine (in `build`, `setup-java`
puts `$JAVA_HOME/bin` on `PATH`) cannot leak into a case. Each case builds its `env` from scratch: the runner
variables and inputs it needs, `PATH` set to the stub folder alone, and `JAVA_HOME` unset or a temporary folder. The
stubs therefore call other programs only by absolute path (`/bin/cat`, `/bin/cp`) or use POSIX `sh` built-ins
(`printf`, `test`, `read`, redirections). In the `keytool` cases of phase 3, `PATH` is a folder without `keytool`;
"only in `JAVA_HOME/bin`" puts the stub into `‹temp›/jdk/bin` with `JAVA_HOME=‹temp›/jdk`; "neither" sets
`JAVA_HOME` to an empty temporary folder, and a second case leaves it unset; a third puts a symlink to the stub on
`PATH`, which is found.

- **Success:** the exact summary, the log lines in order (notice for the empty release list, "Signed
  signed/x.y.dev-logging.apk.", the fingerprint line), `signed=true`, `signed/x.y.dev-logging.apk` present, the
  keystore's mode `0600`, `Authorization: Bearer ‹token›` and the raw `Accept` header sent, no password in any stub's
  argument log, `aapt2`, `zipalign` and `apksigner verify` without `KELTKEY_DEV_*` and `INPUT_*` variables.
- **Phase 1:** `VARIANT` `x` → "The input VARIANT is x, not logging or nolog.", exit 1, no `GITHUB_OUTPUT` line;
  `BUILD_TOOLS` relative → "The input BUILD_TOOLS is not an absolute path."; `GITHUB_SHA` unset → "The runner did
  not set GITHUB_SHA."; in each case no tool and no `fetch` called.
- **No secrets** on `pull_request` → the notice, `signed=false`, exit 0, no tool and no `fetch` called, no summary; on
  `push` → the error, exit 1.
- **Phase 3:** `zipalign` not executable → its message; `keytool` neither on `PATH` nor in `JAVA_HOME` → its message;
  `keytool` only in `JAVA_HOME/bin` → used; `APPLICATION_ID` `x` → its message.
- **Phase 4:** the release list `404` → "No folder …" and the row "no folder"; the dev list `404` → "Could not read
  … HTTP 404: Not Found", no summary; `fetch` throwing → its message; a `500` whose body is not JSON → "Could not
  read … HTTP 500" with nothing after the status; a `200` whose `arrayBuffer()` rejects → "Could not read …:
  ‹error.message›", not "The sign action failed".
- **Phase 5:** invalid Base64 → its message, no keystore file.
- **Phase 6:** two files in `unsigned/` (a dot-file alone is ignored); a package mismatch; `aapt2` failing ("— (not
  signed: the job failed)"); an unlisted key (`onList` "no", `apksigner` never called, the fingerprint line written
  after the summary); a misaligned input; `apksigner sign` failing; `verify` failing (its output printed); two
  signers and a different signer (`signed/` deleted, "Signed with" "dev keystore"); two DNs; a misaligned output; a
  DN without CN; one developer variable blank → the warning; a release list with two fingerprints → no notice; a
  file named `signed` in the workspace, so `mkdirSync` throws → "The sign action failed: …" printed before the summary
  ("— (not signed: the job failed)") and the fingerprint line, exit 1.
- **`post()`:** removes an existing keystore and logs "Dev keystore removed."; logs "No dev keystore to remove."
  when there is none; `RUNNER_TEMP` unset → "The runner did not set RUNNER_TEMP.", exit 1.
- **Entry:** `sign.mjs` started as a child process with `process.execPath` and an `env` built from scratch as above.
  With `STATE_isPost=true` it removes the keystore in its `RUNNER_TEMP` and touches nothing else. Without
  `STATE_isPost` while `$RUNNER_TEMP/keltkey-sign-started` exists, it only removes the keystore and appends nothing to
  `GITHUB_STATE`. Without both, it creates the marker and appends `isPost=true` to its `GITHUB_STATE` first (the run
  then fails at phase 1 for the missing variables). With `GITHUB_STATE` unset, it writes the marker, gives "The runner
  did not set GITHUB_STATE.", exits 1 and calls no tool; a second start with the same `RUNNER_TEMP` then only removes
  the keystore.

### 7.3 In CI

The step *Test the signing action* (§3.2) runs §7.1 and §7.2 in `build` on every push and pull request (check 365).
The signing jobs' real run on the pull request and the manual run are checks 363 and 364.

### 7.4 Differential check (T11)

Once, locally, before the pull request, in a folder under `.agents/` that is never committed. A harness takes the
Bash bodies of *Check the signing secrets*, *Check the tools and the app id* and *Sign and check* from
`git show main:.github/workflows/build-apk.yml`, runs them with `bash -eo pipefail` as the runner does and with
`LC_ALL=C.UTF-8` for Bash, `sed` and `awk` alike, with the lists
written to `lists/` and the keystore file put in place, and runs `run()` with the same inputs, the same stub tools of
§7.2 and a `fetch` that serves the same lists. Bash gets the stub `keytool` folder first on the normal `PATH`, because
it needs `sed`, `awk` and `grep`; `run()` gets the `env` of §7.2. Both find the same stub `keytool`. For each case it
compares the summary file byte for byte, the annotation lines, the "Signed …" and fingerprint lines, and whether
`signed/` exists. Cases: the success case; each failure of §4.5 phase 6 that the Bash code reports with a message; a DN
with quoted and escaped CN values that hold `|`, backticks and `+`; the release list missing, empty and with two lines;
each developer variable blank; the secrets check for each blank secret on `pull_request` and `push`. Separately it feeds
a corpus of at least 30 DNs, the cases of §7.1 plus generated combinations of `"`, `\`, `,`, `+`, spaces and non-ASCII
letters, to the `awk` program (with the system `awk`, and with `mawk` and `gawk` where installed) and to `dnCns`, and
compares the CN lists. No case, in either part, contains non-ASCII whitespace (§6.7). Expected differences are only
those of §6.

## 8. Documentation (M10, T12)

### 8.1 `TECHNICAL.md`

- In *Dev and release builds*, bullet **CI:** (the one that lists the five jobs of `build-apk.yml`), the sub-bullet of
  `build`: append
  "Before the build it also runs the signing action's tests, `node --test .github/actions/sign/sign.test.mjs`, on the
  runner image's Node.js (locally the same command with Node.js 22 or later)."
- The sub-bullet of `sign` and `sign-nolog` becomes:

  > `sign` and `sign-nolog` run after their build job when `APPLICATION_ID` is set. They check out nothing and run no
  > Gradle and no cache. Each downloads the unsigned APK and runs the repository's own JavaScript action
  > [`.github/actions/sign`](.github/actions/sign/action.yml) as `uses: $/.github/actions/sign`: GitHub takes it from
  > the run's own commit without a checkout and runs it on the runner's Node.js 24, with Node's built-in modules only
  > and no npm package (spec `sign-javascript-action`). The action reads both certificate lists of `APPLICATION_ID` at
  > the run's commit through the GitHub API, decodes the keystore, checks that its certificate is on
  > `‹APPLICATION_ID›.dev/certificates.txt` before signing, signs with `apksigner` of the runner's preinstalled
  > build-tools 37.0.0 and checks the result (see *CI* under [Developer and signed builds](#developer-and-signed-builds));
  > the job then uploads `keltkey-dev-logging-apk` or `keltkey-dev-nolog-apk`. The action's post step removes the
  > keystore, also after a failure. A pull request run without all four secrets skips signing with a notice; a push or
  > manual run without them fails with "Missing repository secrets: ‹names›. See FORKING.md."

- In *Developer and signed builds*, bullet **CI**: "The signing job `sign`, and `sign-nolog` for the build without
  logging, then signs the developer build and checks it:" becomes "The signing job `sign`, and `sign-nolog` for the
  build without logging, then signs the developer build with the action `.github/actions/sign` and checks it:".
- *Specs* table, after the row of `post-build-signing`:

  ```
  | — | The signing jobs as a JavaScript action | `sign-javascript-action` |
  ```

Nothing else in `TECHNICAL.md` describes the signing steps' implementation; the rest stays true.

### 8.2 `TESTS.md`

Checks 363–366 after 362, with ⬜ and the short forms of [device-test.md](device-test.md):

```
363. ⬜ **The signing job runs the action** — `sign` downloads, runs `$/.github/actions/sign` and uploads, with no checkout and no `run:` step; its log shows `19:DB:C6:2D:88:8A:C7:A2:FE:DD:DF:D7:9B:5E:78:BC:89:79:03:E2:E6:C5:A8:4D:AB:2D:5D:44:7E:07:78:6A` and its annotations' levels and messages equal those of the run before the change; its summary, compared by the maintainer, shows the CN, that fingerprint, "On the list …: yes" and the release list row, as in the run before the change; `keltkey-dev-logging-apk` has exactly that signer and is aligned; the post step removes the keystore. *Not run yet.*
364. ⬜ **The action without logging** — a `workflow_dispatch` with *LOGGING* `off`: `sign-nolog` does the same for `keltkey-dev-nolog-apk` (its summary also compared by the maintainer), and `combine` passes. *Not run yet.*
365. ⬜ **The action's tests in CI** — `build` runs *Test the signing action*, which prints the Node.js version and passes every test. *Not run yet.*
366. ⬜ **A pull request without the dev key** — on the first Dependabot pull request after the merge, `sign` is skipped or downloads, gives the notice "This pull request run has no dev key …", uploads nothing and logs "No dev keystore to remove.". *Not run yet (after the merge).*
```

In the *Summary* paragraph, after "and 353–362 (post-build signing, not run yet; 353–356 on GitHub before the merge,
357–361 by the maintainer, 362 after the merge)", insert "and 363–366 (the signing action, not run yet; 363–365 on
GitHub before the merge, 366 after the merge)".

### 8.3 Comments

The comments of §3.1 and §3.2 and the header of `action.yml` (§4.1). `sign.mjs` starts with a comment that names this
spec, M1–M3 and M6, and says that it runs as both the main and the post step; each phase has a one-line comment citing
the post-build-signing decision it implements (M15, M16, T15).

## 9. Security notes

- Where the key is, only the workflow file and the action of the run's commit take effect, as only the workflow file
  did before. Someone who can push a branch could already change the inline Bash; the action adds no new party. No
  build code, no dependency and no npm package runs in the signing jobs.
- The secrets reach only the step *Sign and check*, as inputs, which the runner masks like `env` values. Inside the
  action the passwords go only to `keytool` and `apksigner sign` through their environment; the Base64 value is
  decoded in memory and written only to the keystore file; no child process gets the other inputs (§4.8).
- The token has `contents: read` and appears only in the `Authorization` header of the two API requests.
- Annotation messages are escaped (§4.4). An APK built from a branch can choose its package name, which reaches the
  message of check 1; the escaping keeps it inside that one annotation. Tool output that the Bash steps printed raw is
  printed raw as before.
- The keystore file has mode `0600`, and the post step removes it whenever the main step ran, also on failure and
  cancellation.

## 10. Facts to verify first (T13)

| # | Fact | How | If it does not hold |
|---|---|---|---|
| F1 | `uses: $/.github/actions/sign` resolves on GitHub-hosted runners (2.338.2 in the reference run) for `push`, `pull_request` and `workflow_dispatch` runs of this private repository, with `permissions: contents: read` and no checkout. | the pull request's first run (check 363) and check 364 | stop and ask the maintainer |
| F2 | The runner passes the inputs as `INPUT_‹NAME›` with the name upper-cased and the value unchanged. | check 363: no "Missing repository secrets" and a successful signing | adjust the names the action reads (T1); if the values are changed, stop and ask |
| F3 | The runner passes `isPost` from `GITHUB_STATE` to the post step as `STATE_isPost`, and shows the post step in the job log. | check 363: "Dev keystore removed." in the post step | stop and ask the maintainer |
| F4 | `fetch` with the raw media type and the job token reads `certificates.txt` at `GITHUB_SHA`, also at a pull request's merge commit, and answers `404` for the missing folder. | check 363 ("Read …" twice); the `404` path by §7.2 | stop and ask the maintainer |
| F5 | The runner image has `node` on `PATH` (image 20261122: Node.js 24.22.3), and `node --test` runs the file. | check 365 | stop and ask the maintainer (`actions/setup-node` is out of scope) |
| F6 | `bash`, the `C.UTF-8` locale and at least one `awk` are available locally for §7.4. | the differential check | run §7.4 where they are, and report which `awk` and locale it used |
| F7 | `main: sign.mjs` and `post: sign.mjs` start as ES modules on `node24`: the runner starts `node ‹file›`, and Node.js picks ESM by the `.mjs` extension without a `package.json`. | check 363: the main step's log lines and the post step's "Dev keystore removed." | stop and ask the maintainer (the fallback, a CommonJS module, would change R1.1 and the tests' `import`) |
| F8 | Each job starts with an empty `RUNNER_TEMP` (GitHub-hosted runners give every job a fresh machine), so only the post step of the same job can find the start marker (§4.2). | checks 363 and 364: the main step runs its phases and the post step logs "Dev keystore removed." | stop and ask the maintainer |

## 11. Manual checks

Checks 363–366 of [device-test.md](device-test.md). The implementer runs 363 and 365 on this change's pull request and
364 as one manual run on its branch, comparing the job logs, the annotations and the artifacts with the reference run
through the API; the maintainer compares the job summaries of 363 and 364 on the run pages, because the REST API
returns no job summary. 366 waits for the first Dependabot pull request after the merge.
