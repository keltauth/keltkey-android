# KeltKey — Design: the signing jobs as a JavaScript action

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [post-build-signing design](../post-build-signing/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M11**, its technical decisions **T1–T13**. Decisions of
earlier specs are always qualified with their spec folder name.

## 0. Decision log (authority)

### Maintainer decisions

| # | Decision | Overrules |
|---|---|---|
| M1 | **The signing logic is a JavaScript action of the repository** at `.github/actions/sign/`: `action.yml` and one plain-JavaScript module, `runs.using: node24`. No TypeScript. | **post-build-signing M15**, as far as the signing jobs' logic is inline in the workflow with a comment saying why (its Requirement 8.2); **post-build-signing T14**, as far as the shared step list consists of inline Bash steps |
| M2 | **Node.js built-ins only:** no npm package, no `@actions/core`, no committed bundle, no `package.json` dependencies. The action reads its inputs from `INPUT_*`, writes its output to `GITHUB_OUTPUT` and the summary to `GITHUB_STEP_SUMMARY` itself, with correct workflow-command escaping, and calls the GitHub API with the built-in `fetch` and the run's token. | — |
| M3 | **External tools run through `execFile` of `node:child_process`, promisified with `promisify` of `node:util`, never through a shell** and without a hand-written Promise wrapper; `stdout`, `stderr` and `code` come from the resolved value or the rejected error. The passwords reach `apksigner` and `keytool` through the environment (`env:…`, `-storepass:env`), never as an argument or in a log. | — |
| M4 | **Both signing jobs reference the action as `uses: $/.github/actions/sign`**, which resolves to the workflow's own repository at the running commit without a checkout (runner 2.336.0 or later). The signing jobs keep no checkout, no Gradle, no cache and no third-party action besides the SHA-pinned `actions/download-artifact` and `actions/upload-artifact`, and stay the only jobs that reference the four `KELTKEY_DEV_*` secrets. | — |
| M5 | **Download and upload stay workflow steps** before and after the action. So the download runs before the secrets check, and the upload runs only when the action's output says that it signed. | **post-build-signing T14**, as far as every step after the secrets check depends on its output `skip` (its §7.2) |
| M6 | **Separate entry points:** `action.yml` has `main: sign.mjs` and `post: post.mjs` with `post-if: always()`. `post.mjs` only removes `$RUNNER_TEMP/keltkey-dev.jks`; it never signs or checks. The main step needs no detection of main or post: it writes nothing to `GITHUB_STATE` and no marker file. | **post-build-signing M15**, as far as a workflow step removes the keystore |
| M7 | **The behaviour stays:** the same checks in the same order apart from the tools (M11), the same job summary, the same artifact names, the same log and annotation messages apart from `keytool`'s (M11), the same skip and failure rules for missing secrets. | — |
| M8 | **`node:test` unit tests** (built-ins only) cover the pure parts: the DN and CN parsing, the list line rule, the fingerprint parsing, the Markdown code-cell escaping, the summary rendering, the secrets check and the like. CI runs them in a job other than the signing jobs. The existing tests and checks stay unchanged. | — |
| M9 | **This spec folder** with its four files, written before the implementation. It replaces post-build-signing Requirement 8.2 (M1). No earlier spec changes. | — |
| M10 | **Documentation:** the current documents that describe the signing jobs, and the workflow comment that says why the logic is where it is, are updated. `docs/scripts/sign-dev-apk.sh` and its test stay untouched. | — |
| M11 | **No up-front tool checks.** `keytool` is called by its bare name, found by `execFile` on the `PATH` of the environment it gets; `aapt2`, `zipalign` and `apksigner` are called by their absolute path under `BUILD_TOOLS`. When a tool cannot be started (`ENOENT`, `EACCES`), the action gives the error "‹path› is missing on this runner image." or, for `keytool`, "keytool is missing on this runner image (not on PATH)." and fails at that point. So a missing tool is found at its first use, and there is no `$JAVA_HOME/bin/keytool` fallback. When `keytool` is not on `PATH` in the signing jobs, the implementer stops and reports to the maintainer; no fallback is added (§10 F8). | **post-build-signing M15**, as far as its §7.2 step 2 checks the tools before the lists are read and its F6 takes `keytool` also from `$JAVA_HOME/bin` |

### Technical decisions

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **The inputs carry the names of the values they hold:** `VARIANT`, `BUILD_TOOLS`, `APPLICATION_ID`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL`, the four `KELTKEY_DEV_*` secret names, and `TOKEN` with the default `${{ github.token }}`. The run's context comes from the runner's default variables; `GITHUB_EVENT_NAME` replaces the job variable `EVENT_NAME`. The action names the secrets in its messages, so the three secret names also appear in `.github/actions/sign/`. | **post-build-signing M24**, as far as `KELTKEY_DEV_KEYSTORE_PASSWORD`, `KELTKEY_DEV_KEY_PASSWORD` and `KELTKEY_DEV_KEYSTORE_BASE64` appear only in the jobs `sign` and `sign-nolog` and in `FORKING.md` and `TECHNICAL.md` (its Requirement 10.5) | §4.1, §4.3 |
| T2 | **`post.mjs` is two statements:** it imports `post` from `./sign.mjs` and sets `process.exitCode` to its result. `sign.mjs` runs its main step only when Node.js started `sign.mjs` itself, so importing it from `post.mjs` runs no phase. | — | §4.2 |
| T3 | **`sign.mjs` exports pure functions, `run()` and `post()`,** and runs `run()` only when Node.js started it as its entry file, so `sign.test.mjs` and `post.mjs` can import it. `run()` gets the environment, `fetch` and the log writers as arguments. | — | §4.2 |
| T4 | **Runner files and workflow commands** are written by small functions: `escapeData` for annotation messages, `appendFileSync` for `GITHUB_OUTPUT` and `GITHUB_STEP_SUMMARY`. | — | §4.4 |
| T5 | **The lists come from the contents API through `fetch`** with the raw media type, the token, a 30-second timeout and no retry, decoded with `Buffer.toString('utf8')`. | **post-build-signing T14**, as far as the lists are read with `gh api` | §4.6 |
| T6 | **Every tool call goes through one wrapper around the promisified `execFile`** that never throws and returns the error's `code`, with the workspace as working directory, the relative paths of the Bash steps, and a child environment without `INPUT_*`, `ACTIONS_*` and `STATE_*` variables plus only the password variables that call needs. One helper of the sign phase turns `ENOENT` and `EACCES` into the missing-tool error of M11. | — | §4.8 |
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
download and the upload, with the same messages and in the same order, except that each tool is found when it is
first called (M11). Its post step, a separate entry file, removes the keystore.

```
sign / sign-nolog (no checkout, no Gradle, no cache)
  download-artifact keltkey-dev-‹variant›-unsigned ─► unsigned/
  Sign and check: uses $/.github/actions/sign  (main: sign.mjs)
      inputs and runner variables ─► secrets ─► app id ─► lists (API) ─► keystore
      ─► sign phase (aapt2, keytool, zipalign, apksigner, each found at its first call)
      ─► summary, log line, output signed=true|false
  upload-artifact signed/*.apk as keltkey-dev-‹variant›-apk   (only if signed == 'true')
  Post Sign and check  (post: post.mjs, always): rm $RUNNER_TEMP/keltkey-dev.jks
```

`uses: $/…` makes GitHub take the action from the workflow's repository at the running commit, so the jobs still check
out nothing. The action runs on the runner's own Node.js 24 (`node24`), not the image's.

**Technology:** JavaScript ES modules (`.mjs`, `import` only; `require` is not available) on Node.js 24, `node:`
built-in modules only (`node:fs`, `node:path`, `node:child_process`, `node:util`, `node:url`, `node:os` in tests,
`node:test`, `node:assert/strict`), the global `fetch`; the SDK's build-tools 37.0.0 (`apksigner`, `zipalign`,
`aapt2`) preinstalled on the runner image and the JDK's `keytool` on the runner's `PATH`; GitHub Actions YAML. No new
dependency, no `package.json`.

## 2. Files

| File | Change |
|---|---|
| `.github/actions/sign/action.yml` | new (§4.1) |
| `.github/actions/sign/sign.mjs` | new, the main step, about 450 lines (§4) |
| `.github/actions/sign/post.mjs` | new, the post step, a header comment and two statements (§4.2) |
| `.github/actions/sign/sign.test.mjs` | new (§7) |
| `.github/workflows/build-apk.yml` | signing jobs (§3.1), test step in `build` (§3.2) |
| `TECHNICAL.md` | §8.1 |
| `TESTS.md` | checks 363–366 (§8.2) |

`FORKING.md` and `README.md` stay unchanged: they name the signing jobs, their secrets, their messages and the
artifacts, and all of these stay. `docs/scripts/sign-dev-apk.sh` and `docs/scripts/sign-dev-apk-test.sh` stay
unchanged (M10). The files are created with mode `644`; no module is run directly as a program.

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

      # The checks of post-build-signing M15 and M16 (sign-javascript-action M7); a missing tool fails at its first
      # use (sign-javascript-action M11). Only this step gets the four secrets; its post step removes the dev
      # keystore, also after a failure or a cancellation (sign-javascript-action M6).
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
  post: post.mjs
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
| `missingToolMessage(file)` | for `file` `'keytool'`: `"keytool is missing on this runner image (not on PATH)."`; otherwise `` `${file} is missing on this runner image.` `` (`file` is `BUILD_TOOLS + '/' + tool`) |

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
- `export function post({ env, out })` removes the keystore (§4.7) and returns `0` or `1`; `out` has the same
  default as for `run()`. It touches nothing but that one file and the log.

The entry of `sign.mjs`: `if (process.argv[1] && realpathSync(process.argv[1]) === fileURLToPath(import.meta.url))
process.exitCode = await run({ env: process.env, fetch: globalThis.fetch, out: defaultOut });`. The module has no
other top-level side effect, so importing it runs nothing.

`post.mjs`, the post step (M6, T2), is a header comment and these two statements:

```js
import { post } from './sign.mjs';

process.exitCode = post({ env: process.env });
```

When the runner starts `post.mjs`, `process.argv[1]` is the path of `post.mjs`, so the entry condition of `sign.mjs`
is false and no phase runs: the post step can only remove the keystore. The main step writes nothing to
`GITHUB_STATE` and no file to `RUNNER_TEMP` other than the keystore; the runner alone decides which file it starts,
from `action.yml`. `post.mjs` is not imported by the tests, because importing it would run `post()`; the entry tests
of §7.2 start it as a child process.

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
- State: none. The action writes nothing to `GITHUB_STATE` (M6).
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
3. **App id.** `isAppId(APPLICATION_ID)`, else error "APPLICATION_ID is not an app id.". The tools are not checked
   here: each is found when phase 6 first calls it (M11, §4.8).
4. **Lists** (§4.6), first `id`'s list, then `APPLICATION_ID`'s.
5. **Keystore** (§4.7): "Dev keystore decoded.".
6. **Sign phase.** First `release = releaseRow(releaseText)` and `developer = developerRow(…)`; then `fingerprint =
   null`, `cn = '—'`, `onList = '—'`, `signedWith = ''`, `reason = ''`. Then, in `try`, the checks; a check failure
   is `fail(message)`: `reason = message`, error annotation, end of the checks. Every tool call goes through the
   helper `call` of §4.8. When `call` reports a missing tool (`missing: true`), it has already given the error of
   M11; the check ends at once, before it prints the tool's output or gives its own message, and `reason` stays
   empty, as for an unexpected failure. The first calls are `aapt2` in check 1, `keytool` in check 2, `zipalign` in
   check 3 and `apksigner` in check 4.
   1. The entries of `readdirSync(join(GITHUB_WORKSPACE, 'unsigned'))` whose names do not start with `.` (none when
      the folder does not exist) are exactly
      `[input]`, else "The artifact does not hold exactly ‹input›.". `aapt2 dump packagename unsigned/‹input›`; when
      it fails, unexpected failure "aapt2 could not read unsigned/‹input›."; its first stdout line (up to the first
      `\n`) is `package`; `package !== id` → "‹input›'s package is ‹package›, not ‹id›.".
   2. `keytool -list -v -keystore ‹keystore› -alias ‹alias› -storepass:env KELTKEY_DEV_KEYSTORE_PASSWORD`, with
      `keytool` as the bare file name; when it fails → "keytool could not read the dev keystore.".
      `fingerprint = keytoolFingerprint(stdout + '\n' + stderr)`; `null` → "keytool printed no SHA-256 fingerprint for the dev keystore.".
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
import { execFile } from 'node:child_process';
import { promisify } from 'node:util';

const execFileAsync = promisify(execFile);

// Never throws.
async function tool(file, args, { cwd, env }) {
  try {
    const { stdout, stderr } = await execFileAsync(file, args,
      { cwd, env, encoding: 'utf8', maxBuffer: 64 * 1024 * 1024 });
    return { ok: true, code: 0, stdout, stderr };
  } catch (error) {
    return { ok: false, code: error.code ?? null,
      stdout: typeof error.stdout === 'string' ? error.stdout : '',
      stderr: typeof error.stderr === 'string' ? error.stderr : `${messageOf(error)}\n` };
  }
}
```

The promisified `execFile` resolves with `{ stdout, stderr }` when the tool exits with status 0, and rejects with an
error that carries `stdout`, `stderr` and `code` otherwise. `code` is the exit status (a number) for a non-zero exit,
`null` with `error.signal` set for a signal, the system error code for a failed start (`'ENOENT'` when the file or
its `#!` interpreter does not exist or, for a bare name, when no `PATH` entry has it; `'EACCES'` when it is not
executable), and `'ERR_CHILD_PROCESS_STDIO_MAXBUFFER'` for an exceeded buffer. An argument that `execFile` refuses
(such as a NUL byte) throws synchronously inside the `await`, so the same `catch` takes it; such an error has no
`stdout` or `stderr`, and its message becomes `stderr`. `messageOf(error)` is `String(error?.message ?? error)`. There
is no `shell` option. `cwd` is `GITHUB_WORKSPACE`. There is no timeout of its own; the job's `timeout-minutes: 10`
stops a hung tool, and the post step still removes the keystore.

The sign phase calls the tools only through this helper:

```js
const call = async (name, args, extra) => {
  const file = name === 'keytool' ? 'keytool' : `${buildTools}/${name}`;
  const result = await tool(file, args, { cwd: env.GITHUB_WORKSPACE, env: childEnv(env, extra) });
  const missing = result.code === 'ENOENT' || result.code === 'EACCES';
  if (missing) out.stdout(command('error', missingToolMessage(file)));
  return { ...result, missing };
};
```

`aapt2`, `zipalign` and `apksigner` are absolute paths, so `execFile` starts them without a `PATH` lookup.
`keytool` is a bare name, so `execFile` looks it up in the `PATH` of the child environment, which is the job's `PATH`
(`childEnv` keeps it); Node.js uses `options.env.PATH` for the lookup when `env` is given. A `keytool` that is only in
`$JAVA_HOME/bin` is not found. Every call checks for `ENOENT` and `EACCES`, so also a later call of the same tool
(the second `zipalign`, `apksigner verify`) gives the missing-tool error when the tool disappeared in between. The
workspace exists whenever a tool is called: check 1 reads `unsigned/` in it before the first call, so an `ENOENT` of
a missing `cwd` cannot be mistaken for a missing tool.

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

### 4.9 DN parser and code cell (R3.8)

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

### 4.10 The summary (R3.4)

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
| phase 1 | runner variable or input invalid (§4.3) | fatal, configuration | exit 1 | error annotation |
| phase 2 | secrets blank on `pull_request` | expected | exit 0, `signed=false`; the upload is skipped | notice |
| phase 2 | secrets blank otherwise | fatal | exit 1 | error naming the secrets |
| phase 3 | app id invalid | fatal | exit 1 | error annotation |
| phase 4 | HTTP status other than 200 (and 404 for the release list), network error, timeout, also while the body is read | fatal; a re-run may pass | exit 1 | error with the detail of §4.6 |
| phase 5 | invalid Base64 | fatal | exit 1, no file | error annotation |
| phase 5 | write fails | unexpected | exit 1 | error "The sign action failed: ‹message›" |
| phase 6 | a check of §4.5 fails | fatal | exit 1; `signed/` deleted; summary and fingerprint line written | the check's error annotation |
| phase 6 | a tool cannot be started (`ENOENT`, `EACCES`) at any call | fatal; the runner image lacks the tool | exit 1; `signed/` deleted; summary with "— (not signed: the job failed)" unless signed; the fingerprint line when known (from check 3 on) | the error of M11, "‹BUILD_TOOLS›/‹tool› is missing on this runner image." or "keytool is missing on this runner image (not on PATH).", then the summary and the fingerprint line |
| phase 6 | `aapt2` fails, or any exception | unexpected | exit 1; `signed/` deleted; summary with "— (not signed: the job failed)" unless signed | first the error annotation ("aapt2 could not read …" with `aapt2`'s stderr, or "The sign action failed: ‹message›" from phase 6's `catch` with the stack to stderr), then the summary and the fingerprint line |
| any phase | any other exception | unexpected | exit 1 | error "The sign action failed: ‹message›"; the stack to stderr |
| post | `RUNNER_TEMP` unset, or the removal fails | fatal | exit 1; the job fails | error annotation |

`run()` catches everything with one outer `try`. Phase 6 has its own `catch` and `finally` (§4.5), so an exception
there is annotated before the summary is written; only an exception of the `finally` itself reaches the outer `catch`. An exception message
never contains a password: no password is in an argument, and the wrapper of §4.8 does not throw. The stack trace
holds only file paths and function names.

A missing tool is a failure of the runner image, not of the APK, so it leaves `reason` empty like `aapt2` failing:
the annotation names the tool, and the summary says only that the job failed. It is not recoverable within the run;
a re-run passes only on an image that has the tool.

## 6. Differences from the Bash steps

These are the only differences of the log, the annotations and the workflow's steps; the summary (apart from the
summary that item 10 adds for a missing tool), the artifacts and every other message stay (M7).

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
   reference run's.
9. **Cancellation.** A cancelled run ends the action without its summary and fingerprint line, where the Bash trap
   still wrote them, because Node.js runs no `finally` when the runner's SIGINT or SIGTERM ends it. The upload does
   not run in either case, and the post step removes the keystore.
10. **A missing tool is found at its first use, not up front** (M11). The Bash step *Check the tools and the app id*
    checked `apksigner`, `zipalign`, `aapt2` and `keytool` before the app id, the lists and the keystore. The action
    checks only the app id there and finds each tool when it first calls it in the sign phase: `aapt2` in check 1,
    `keytool` in check 2, `zipalign` in check 3, `apksigner` in check 4. So a run with a missing tool first reads both
    lists and decodes the keystore, and fails in the sign phase: after the checks that ran before that call, with the
    tool's error (for a build tool the message of the Bash step, "‹BUILD_TOOLS›/‹tool› is missing on this runner
    image."), then the summary with "— (not signed: the job failed)", where the Bash steps wrote no summary, and,
    from check 3 on, the fingerprint line. A build tool that exists but is not executable gives the same message, as
    `[ -x ]` did; a tool whose `#!` interpreter is missing gives it too, where the Bash check passed and the call
    failed later.
11. **No `$JAVA_HOME/bin/keytool` fallback** (M11). `keytool` is found only on the job's `PATH`, by `execFile`'s own
    lookup instead of `command -v`; a `keytool` only in `$JAVA_HOME/bin` counts as missing. Its error is "keytool is
    missing on this runner image (not on PATH).", where the Bash step said "(neither on PATH nor in
    $JAVA_HOME/bin)".

## 7. Testing

### 7.1 Unit tests (`sign.test.mjs`, pure functions)

- `escapeData` and `command`: `%`, CR, LF and `%0A` itself (`%250A`).
- `isBlank`: `undefined`, `''`, `' \t\n\r\v\f'` blank; `'a'`, `' a '`, `'\u2003'`, `'\u00a0'` not (§6.7).
- `secretsDecision`: none blank → `missing` empty, `skip` `false`, `kind` and `message` `null`; two blank on
  `pull_request` → `kind` `'notice'`, the exact bare message with "KELTKEY_DEV_KEYSTORE_PASSWORD,
  KELTKEY_DEV_KEY_PASSWORD" and `skip` `true`; the same on `push` and `workflow_dispatch` → `kind` `'error'`, the
  exact bare message, `skip` `false`; a secret of whitespace only and a missing key count as blank.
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
- `childEnv`: drops `INPUT_X`, `ACTIONS_RUNTIME_TOKEN`, `STATE_X`; keeps `PATH`, `JAVA_HOME`; adds `extra`.
- `missingToolMessage`: `'keytool'` → "keytool is missing on this runner image (not on PATH)."; `/bt/zipalign` →
  "/bt/zipalign is missing on this runner image.".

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
(`printf`, `test`, `read`, redirections). In the missing-`keytool` cases, `PATH` is a folder without `keytool`; one
case also puts a working stub into `‹temp›/jdk/bin` with `JAVA_HOME=‹temp›/jdk`, which must not be called; another
puts a symlink to the stub on `PATH`, which is found.

- **Success:** the exact summary, the log lines in order (notice for the empty release list, "Signed
  signed/x.y.dev-logging.apk.", the fingerprint line), `signed=true`, `signed/x.y.dev-logging.apk` present, the
  keystore's mode `0600`, `Authorization: Bearer ‹token›` and the raw `Accept` header sent, no password in any stub's
  argument log, `aapt2`, `zipalign` and `apksigner verify` without `KELTKEY_DEV_*` and `INPUT_*` variables.
- **Phase 1:** `VARIANT` `x` → "The input VARIANT is x, not logging or nolog.", exit 1, no `GITHUB_OUTPUT` line;
  `BUILD_TOOLS` relative → "The input BUILD_TOOLS is not an absolute path."; `GITHUB_SHA` unset → "The runner did
  not set GITHUB_SHA."; in each case no tool and no `fetch` called.
- **No secrets** on `pull_request` → the notice, `signed=false`, exit 0, no tool and no `fetch` called, no summary; on
  `push` → the error, exit 1.
- **Phase 3:** `APPLICATION_ID` `x` → its message, no tool and no `fetch` called.
- **Missing tools (M11)**, each with both lists fetched and the keystore written first, exit 1, no `signed/`, no
  `signed=true`, and the missing tool's error as the last annotation before the summary "— (not signed: the job
  failed)":
  - `aapt2` absent from the build-tools folder → "‹bt›/aapt2 is missing on this runner image.", no other tool
    called, no fingerprint line;
  - `keytool` not on `PATH` while a stub is in `‹temp›/jdk/bin` and `JAVA_HOME=‹temp›/jdk` → "keytool is missing on
    this runner image (not on PATH).", that stub never called, `zipalign` and `apksigner` never called, no
    fingerprint line; `keytool` as a symlink on `PATH` → found and the run signs;
  - `zipalign` present but mode `644` (`EACCES`) → "‹bt›/zipalign is missing on this runner image.", `apksigner`
    never called, the fingerprint line after the summary;
  - `apksigner` absent → "‹bt›/apksigner is missing on this runner image." after `zipalign`'s first call, the
    fingerprint line after the summary.

  A tool that starts and exits non-zero keeps its own message (the phase 6 cases), so these cases show that only a
  failed start gives the missing-tool error.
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
- **Entry files**, each started as a child process with `process.execPath` and an `env` built from scratch as above,
  with `GITHUB_STATE` set to an empty temporary file:
  - `post.mjs` with the full `env` of the success case and a keystore in `RUNNER_TEMP` → "Dev keystore removed.",
    exit 0, the keystore gone, no stub tool called, `GITHUB_OUTPUT`, `GITHUB_STEP_SUMMARY` and `GITHUB_STATE` empty;
    without a keystore → "No dev keystore to remove.", exit 0.
  - `sign.mjs` on `pull_request` without the secrets → the notice, `signed=false`, exit 0; `GITHUB_STATE` stays
    empty and `RUNNER_TEMP` stays empty.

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
compares the CN lists. No case, in either part, contains non-ASCII whitespace (§6.7). Every case has all four stub
tools; a missing tool is compared by no case, because it differs by §6 items 10 and 11, and §7.2 covers it. Expected
differences are only those of §6.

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
spec, M1–M3 and M11, and says that it is the main step and that `post.mjs` is the post step; each phase has a
one-line comment citing the post-build-signing decision it implements (M15, M16, T15). The helper `call` has a
comment that a tool which cannot be started is missing (M11). `post.mjs` starts with a comment that names this spec
and M6 and says that it only removes the keystore.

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
  cancellation. The post step is its own file, which loads the signing module but cannot start its main step (§4.2).
- `keytool`, which gets the keystore password, is found on the job's `PATH`, as `command -v` found it before. That
  `PATH` comes from the runner image; the job's only earlier step is the SHA-pinned `actions/download-artifact`. The
  build tools are called by absolute path.

## 10. Facts to verify first (T13)

| # | Fact | How | If it does not hold |
|---|---|---|---|
| F1 | `uses: $/.github/actions/sign` resolves on GitHub-hosted runners (2.338.2 in the reference run) for `push`, `pull_request` and `workflow_dispatch` runs of this private repository, with `permissions: contents: read` and no checkout. | the pull request's first run (check 363) and check 364 | stop and ask the maintainer |
| F2 | The runner passes the inputs as `INPUT_‹NAME›` with the name upper-cased and the value unchanged. | check 363: no "Missing repository secrets" and a successful signing | adjust the names the action reads (T1); if the values are changed, stop and ask |
| F3 | The runner starts `post.mjs` as the post step after the main step, also after a failure (`post-if: always()`), and shows it in the job log. | check 363: "Dev keystore removed." in the post step | stop and ask the maintainer |
| F4 | `fetch` with the raw media type and the job token reads `certificates.txt` at `GITHUB_SHA`, also at a pull request's merge commit, and answers `404` for the missing folder. | check 363 ("Read …" twice); the `404` path by §7.2 | stop and ask the maintainer |
| F5 | The runner image has `node` on `PATH` (image 20261122: Node.js 24.22.3), and `node --test` runs the file. | check 365 | stop and ask the maintainer (`actions/setup-node` is out of scope) |
| F6 | `bash`, the `C.UTF-8` locale and at least one `awk` are available locally for §7.4. | the differential check | run §7.4 where they are, and report which `awk` and locale it used |
| F7 | `main: sign.mjs` and `post: post.mjs` start as ES modules on `node24`: the runner starts `node ‹file›`, and Node.js picks ESM by the `.mjs` extension without a `package.json`, so `post.mjs` can `import` from `./sign.mjs`. | check 363: the main step's log lines and the post step's "Dev keystore removed." | stop and ask the maintainer (the fallback, a CommonJS module, would change R1.1 and the tests' `import`) |
| F8 | `keytool` is on `PATH` in the signing jobs, which run no `actions/setup-java` (the runner image's JDK). | checks 363 and 364: no "keytool is missing on this runner image (not on PATH)." and a successful signing | stop and report to the maintainer; add no fallback (M11) |

## 11. Manual checks

Checks 363–366 of [device-test.md](device-test.md). The implementer runs 363 and 365 on this change's pull request and
364 as one manual run on its branch, comparing the job logs, the annotations and the artifacts with the reference run
through the API; the maintainer compares the job summaries of 363 and 364 on the run pages, because the REST API
returns no job summary. 366 waits for the first Dependabot pull request after the merge.
