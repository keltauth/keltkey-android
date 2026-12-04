# KeltKey — Design: the signing jobs as a JavaScript action

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [post-build-signing design](../post-build-signing/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M14**, its technical decisions **T1–T13**. Decisions of
earlier specs are always qualified with their spec folder name.

## 0. Decision log (authority)

### Maintainer decisions

| # | Decision | Overrules |
|---|---|---|
| M1 | **The signing logic is a JavaScript action of the repository** at `.github/actions/sign/`: `action.yml` and one plain-JavaScript module, `runs.using: node24`. No TypeScript. | **post-build-signing M15**, as far as the signing jobs' logic is inline in the workflow with a comment saying why (its Requirement 8.2); **post-build-signing T14**, as far as the shared step list consists of inline Bash steps |
| M2 | **Node.js built-ins only:** no npm package, no `@actions/core`, no committed bundle, no `package.json` dependencies. The action reads its inputs from `INPUT_*`, writes its output to `GITHUB_OUTPUT` and the summary to `GITHUB_STEP_SUMMARY` itself, with correct workflow-command escaping, and calls the GitHub API with the built-in `fetch` and the run's token. | — |
| M3 | **External tools run through `execFile` of `node:child_process`, promisified with `promisify` of `node:util`, never through a shell**; `stdout`, `stderr` and `code` come from the resolved value or the rejected error. The passwords reach `apksigner` and `keytool` through the environment (`env:…`, `-storepass:env`), never as an argument or in a log. | — |
| M4 | **Both signing jobs reference the action as `uses: $/.github/actions/sign`**, which resolves to the workflow's own repository at the running commit without a checkout (runner 2.336.0 or later). The signing jobs keep no checkout, no Gradle, no cache and no third-party action besides the SHA-pinned `actions/download-artifact` and `actions/upload-artifact`, and stay the only jobs that reference the four `KELTKEY_DEV_*` secrets. | — |
| M5 | **Download and upload stay workflow steps** before and after the action. So the download runs before the secrets check, and the upload runs only when the action's output says that it signed. | **post-build-signing T14**, as far as every step after the secrets check depends on its output `skip` (its §7.2) |
| M6 | **Separate entry points:** `action.yml` has `main: sign.mjs` and `post: post.mjs` with `post-if: always()`. `post.mjs` stands alone: it imports nothing from `sign.mjs`, removes `$RUNNER_TEMP/keltkey-dev.jks` with `rmSync(…, { force: true })` and prints one line; it never signs or checks. The main step needs no detection of main or post: it writes nothing to `GITHUB_STATE` and no file to `RUNNER_TEMP` other than the keystore. | **post-build-signing M15**, as far as a workflow step removes the keystore |
| M7 | **The behaviour stays:** what post-build-signing §7.2 and §7.3 specify for the signing jobs (the checks and their order, the job summary, the artifact names, the messages it gives, the skip and failure rules for missing secrets) stays, apart from the changes §6 lists. | — |
| M8 | **`node:test` unit tests** (built-ins only) cover the pure parts: the list line rule, the PEM blocks and the CN cell, the Markdown code-cell escaping, the summary rendering, the secrets check and the like. CI runs them in a job other than the signing jobs. The existing tests stay unchanged; `TESTS.md` checks of earlier specs change only as ci-test-workflow Requirement 7.3 says. | — |
| M9 | **This spec folder** with its four files, written before the implementation. It replaces post-build-signing Requirement 8.2 (M1). No earlier spec changes. | — |
| M10 | **Documentation:** the current documents that describe the signing jobs, and the workflow comment that says why the logic is where it is, are updated. `docs/scripts/sign-dev-apk.sh` and its test stay untouched. | — |
| M11 | **No up-front tool checks.** `keytool` is called by its bare name, found by `execFile` on the `PATH` of the environment it gets; `aapt2`, `zipalign` and `apksigner` are called by their absolute path under `BUILD_TOOLS`. When a tool cannot be started (`ENOENT`, `EACCES`), the tool call throws a dedicated error, and the one `catch` of the main step (T8) gives it as the error "‹path› is missing on this runner image." or, for `keytool`, "keytool is missing on this runner image (not on PATH).", without the prefix "The sign action failed:", and the step fails at that point. So a missing tool is found at its first use, and there is no `$JAVA_HOME/bin/keytool` fallback. When `keytool` is not on `PATH` in the signing jobs, the implementer stops and reports to the maintainer; no fallback is added (§10 F8). | **post-build-signing M15**, as far as its §7.2 step 2 checks the tools before the lists are read and its F6 takes `keytool` also from `$JAVA_HOME/bin` |
| M12 | **No checks of values that the runner and the workflow always set:** the runner's variables (`GITHUB_WORKSPACE`, `GITHUB_OUTPUT`, `GITHUB_STEP_SUMMARY`, `RUNNER_TEMP`, `GITHUB_API_URL`, `GITHUB_REPOSITORY`, `GITHUB_SHA`, `GITHUB_EVENT_NAME`) and the inputs `VARIANT`, `BUILD_TOOLS` and `TOKEN` are used as given. | — |
| M13 | **Whitespace is that of `String.prototype.trim()`:** a value is blank when it is empty after `trim()`, and a list line is `trim()`med. The build reads the same lists with Kotlin's `trim()` (`buildSrc/…/SigningCertificates.kt`) and checks them in every build. | — |
| M14 | **Node.js reads the certificates with `crypto.X509Certificate`.** The keystore's certificate comes from `keytool -exportcert -rfc`, its fingerprint is `fingerprint256`. The signer certificates are the PEM blocks of `apksigner verify --print-certs-pem`: exactly one distinct certificate by `fingerprint256`, equal to the keystore's. The CN values are `toLegacyObject().subject.CN`. keytool's output is never printed. | **post-build-signing M15**, as far as the signer check runs `apksigner verify --print-certs`, and as far as its §7.2 step 6 reads the key's fingerprint from the `SHA256:` line of `keytool -list -v`, checks exactly one DN and takes the CN values with `dn_cns` |

### Technical decisions

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **The inputs carry the names of the values they hold:** `VARIANT`, `BUILD_TOOLS`, `APPLICATION_ID`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL`, the four `KELTKEY_DEV_*` secret names, and `TOKEN` with the default `${{ github.token }}`. The run's context comes from the runner's default variables; `GITHUB_EVENT_NAME` replaces the job variable `EVENT_NAME`. The action names the secrets in its messages, so the three secret names also appear in `.github/actions/sign/`. | **post-build-signing M24**, as far as `KELTKEY_DEV_KEYSTORE_PASSWORD`, `KELTKEY_DEV_KEY_PASSWORD` and `KELTKEY_DEV_KEYSTORE_BASE64` appear only in the jobs `sign` and `sign-nolog` and in `FORKING.md` and `TECHNICAL.md` (its Requirement 10.5) | §4.1, §4.3 |
| T2 | **`post.mjs` is two statements** after its imports of `node:fs` and `node:path`: `rmSync` of the keystore with `force: true`, and the log line "Dev keystore removed, if there was one.". It has no `try`: a failure ends Node.js with a non-zero exit code. | — | §4.2, §4.7 |
| T3 | **`sign.mjs` exports its pure functions and `run()`,** and runs `run()` only when Node.js started it as its entry file. It has this entry guard because `sign.test.mjs` imports it; `post.mjs` does not. `run()` gets the environment, `fetch` and the log writers as arguments. | — | §4.2 |
| T4 | **Runner files and workflow commands** are written by small functions: `escapeData` for annotation messages, `appendFileSync` for `GITHUB_OUTPUT` and `GITHUB_STEP_SUMMARY`. | — | §4.4 |
| T5 | **The lists come from the contents API through `fetch`** with the raw media type, the token, a 30-second timeout and no retry, decoded with `Buffer.toString('utf8')`. A status other than 200 (and 404 for the release list) is reported as "HTTP ‹status›" alone; the body of such a response is not read. | **post-build-signing T14**, as far as the lists are read with `gh api` | §4.6 |
| T6 | **Every tool call goes through one function `call` around the promisified `execFile`**, with the workspace as working directory, the relative paths of the Bash steps, and a child environment without `INPUT_*` and `ACTIONS_*` variables plus only the password variables that call needs. For a tool that started it returns `{ ok, stdout, stderr }`, also when the tool failed; for `ENOENT` and `EACCES` it throws `MissingToolError` with the message of M11. | — | §4.8 |
| T7 | **The keystore** is `$RUNNER_TEMP/keltkey-dev.jks`, created after a strict Base64 check with `writeFileSync(…, { flag: 'wx', mode: 0o600 })`, so the file is new and has mode `0600`. | **post-build-signing M15**, as far as the keystore is decoded with `umask 077` (its Requirement 8.5) | §4.7 |
| T8 | **One error-handling level:** `run()` has the module's only `try`/`catch`/`finally`. A check failure sets the summary's reason and gives the check's annotation where it fails; a missing tool (M11) and any other exception reach the `catch`, give one annotation and leave the reason empty ("the job failed"). The `finally` writes the summary and the fingerprint line once the sign phase has started, so the order is always annotation, summary, fingerprint line. `run()` returns an exit code. | — | §4.5, §5 |
| T9 | **The shared step list has three steps:** download, *Sign and check* (`id: sign`) and upload with `if: steps.sign.outputs.signed == 'true'`. The job `env` keeps only `VARIANT` and `BUILD_TOOLS`; `defaults.run` goes, because no `run:` step is left. The secrets are inputs of the one action step. | **post-build-signing T14**, as far as the secrets are `env` values of several steps | §3.1 |
| T10 | **The tests** are `.github/actions/sign/sign.test.mjs`: unit tests of the pure functions, flow tests of `run()` with stub tools and a stub `fetch`, and the two entry files started as child processes. The certificates they need are PEM constants in the test file, made once with `keytool` from throwaway keys that were never kept; no key is committed. They run in the job `sign-action` of `.github/workflows/tests.yml` (ci-test-workflow M4), on the runner image's `node`, which the job prints first. | — | §3.2, §7 |
| T11 | **A one-off differential check**, run locally before the push and not committed, runs the Bash steps of `main` and the action on the same stub tools and compares their output, checks the expected summary of check 363 with the dev keystore's public certificate, and runs the action once with the real build-tools and `keytool`. | — | §7.4 |
| T12 | **Documentation** as §8. | — | §8 |
| T13 | **Facts to verify first** (task 1): §10. | — | §10 |

## 1. Overview

Today the signing jobs `sign` and `sign-nolog` run six inline Bash steps (post-build-signing §7.2). After this change
each job has three steps: the pinned `actions/download-artifact`, the repository's action `.github/actions/sign` as the
step *Sign and check*, and the pinned `actions/upload-artifact`. The action does what the Bash steps did between the
download and the upload, with the messages and in the order that post-build-signing specifies, apart from the
changes of §6, such as each tool being found when it is first called (M11). Its post step, a separate entry file,
removes the keystore.

```
sign / sign-nolog (no checkout, no Gradle, no cache)
  download-artifact keltkey-dev-‹variant›-unsigned ─► unsigned/
  Sign and check: uses $/.github/actions/sign  (main: sign.mjs)
      secrets ─► app id ─► lists (API) ─► keystore
      ─► sign phase (aapt2, keytool, zipalign, apksigner, each found at its first call;
         certificates read with crypto.X509Certificate)
      ─► summary, log line, output signed=true|false
  upload-artifact signed/*.apk as keltkey-dev-‹variant›-apk   (only if signed == 'true')
  Post Sign and check  (post: post.mjs, always): rmSync $RUNNER_TEMP/keltkey-dev.jks (force), one log line
```

`uses: $/…` makes GitHub take the action from the workflow's repository at the running commit, so the jobs still check
out nothing. The action runs on the runner's own Node.js 24 (`node24`), not the image's.

**Technology:** JavaScript ES modules (`.mjs`, `import` only; `require` is not available) on Node.js 24, `node:`
built-in modules only (`node:fs`, `node:path`, `node:child_process`, `node:util`, `node:url`, `node:crypto`, `node:os`
in tests, `node:test`, `node:assert/strict`), the global `fetch`; the SDK's build-tools 37.0.0 (`apksigner`, `zipalign`,
`aapt2`) preinstalled on the runner image and the JDK's `keytool` on the runner's `PATH`; GitHub Actions YAML. No new
dependency, no `package.json`.

## 2. Files

| File | Change |
|---|---|
| `.github/actions/sign/action.yml` | new (§4.1) |
| `.github/actions/sign/sign.mjs` | new, the main step, about 350 lines (§4) |
| `.github/actions/sign/post.mjs` | new, the post step: a header comment, two imports and two statements (§4.2) |
| `.github/actions/sign/sign.test.mjs` | new (§7) |
| `.github/workflows/build-apk.yml` | signing jobs (§3.1) |
| `TECHNICAL.md` | §8.1 |
| `TESTS.md` | checks 363–366 (§8.2) |

`TECHNICAL.md`'s sentence "the signed APK has exactly one signer, the keystore's, with exactly one signer DN" holds
with M14, because one certificate has one subject DN.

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
is no keystore to remove. When the action fails, the upload's implicit `success()` skips it; when the action skips
signing, `signed` is `false`. `combine` stays as it is: it needs `sign` and `sign-nolog` and downloads
`keltkey-dev-*-apk`. The header comment above `build` (post-build-signing M14, M15) stays
true and stays unchanged, and so do the `BUILD_TOOLS_VERSION` comments.

The run types of post-build-signing §7.3 stay, with one difference: a pull request run that gets `vars` but no secrets
(Dependabot) now downloads the unsigned artifact before the action skips signing with the notice.

### 3.2 Where CI runs the tests (M8, T10)

The job `sign-action` of `.github/workflows/tests.yml` (spec `ci-test-workflow`) runs
`node --version && node --test .github/actions/sign/sign.test.mjs` when its paths changed or in the other cases of
ci-test-workflow M2 and M4. The signing
jobs and `build` do not run them. The image's Node.js is used rather than `actions/setup-node`; image 20261122 ships
Node.js 24.22.3, and the module uses no API that Node.js 22 lacks (non-functional requirement 4).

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

The four secrets are `required: false` because their absence is a case the action handles (§4.5 phase 1). The runner
does not enforce `required`; the action checks the secrets and `APPLICATION_ID` and uses the other inputs as given
(M12, §4.3).

### 4.2 Module layout and entry (T2, T3)

`sign.mjs` has three parts, in this order: the pure functions, the effectful functions with `run()`, and the entry.

The pure functions, all exported:

| Function | Returns |
|---|---|
| `isBlank(value)` | `true` when `value` is `undefined` or `value.trim()` is `''` (M13) |
| `escapeData(text)` | `text` with `%` → `%25`, `\r` → `%0D`, `\n` → `%0A`, in that order |
| `command(kind, message)` | `` `::${kind}::${escapeData(message)}\n` `` for `error`, `warning`, `notice` |
| `secretsDecision(inputs, eventName)` | `inputs` is an object keyed by the names of `SECRET_NAMES` (missing keys count as `undefined`). Returns `{ missing, skip, kind, message }`: `missing` the names of the blank secrets in the order of `SECRET_NAMES`; `skip` `true` only when `missing` is not empty and `eventName` is `pull_request`; `kind` `'notice'`, `'error'` or `null` (none missing); `message` the bare annotation text of §4.5 phase 1 without `::…::` and newline, or `null` |
| `isAppId(value)` | `/^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+$/.test(value)` |
| `listLines(text)` | the list line rule: `text.split('\n')`, each line `trim()`med, without lines that are empty or start with `#` (M13) |
| `releaseRow(text)` | `"no folder"` for `null`; for zero lines `"empty: release builds show the stub until the Play app signing fingerprints are added (TECHNICAL.md, *Release procedure*)"`; otherwise `` `${n} fingerprints` `` (also for 1, as the Bash step wrote it) |
| `developerRow(name, email)` | `{ unset, cell }`: `unset` the blank ones of `DEVELOPER_NAME`, `DEVELOPER_EMAIL`; `cell` `"both set"` or `` `not set: ${unset.join(', ')}` `` |
| `pemBlocks(text)` | the matches of `/-----BEGIN CERTIFICATE-----[\s\S]*?-----END CERTIFICATE-----/g` in `text`, in order, or `[]` (§4.9) |
| `codeCell(value)` | the value as a Markdown code span in a table cell (§4.9) |
| `cnCell(cn)` | `cn` is the `CN` property of a certificate's `toLegacyObject().subject`: a string, an array of strings, or `undefined`. The values as `codeCell`s joined by `", "`, or `"— (the DN has no CN)"` when there is none (§4.9) |
| `renderSummary(row)` | the summary (§4.10) |
| `decodeBase64(text)` | a `Buffer`, or `null` when `text` without its `\n` characters does not match `/^(?:[A-Za-z0-9+/]{4})*(?:[A-Za-z0-9+/]{2}==\|[A-Za-z0-9+/]{3}=)?$/` (canonical padded Base64 with optional line feeds) |
| `childEnv(env, extra)` | a copy of `env` without the keys matching `/^(INPUT\|ACTIONS)_/`, with `extra` added |

In this table `\|` stands for `|` inside the patterns.

`export const SECRET_NAMES = ['KELTKEY_DEV_KEYSTORE_BASE64', 'KELTKEY_DEV_KEYSTORE_PASSWORD', 'KELTKEY_DEV_KEY_ALIAS',
'KELTKEY_DEV_KEY_PASSWORD']`, the order of the Bash step.

**The list line rule (M13).** The build reads every list with `parseCertificateList` of
`buildSrc/src/main/kotlin/app/keltkey/buildlogic/SigningCertificates.kt`: Kotlin's `lines()` and `trim()`, and every
line that is neither blank nor a `#` comment must be a fingerprint in Play Console format, or the build fails. `sign`
needs `build`, which builds the same commit, and every build checks every list, so every list the action reads passed
that rule. For such a list `listLines` gives the fingerprints the build reads, with two exceptions: a line padded with
U+001C–U+001F, which Kotlin's `trim()` removes and `String.prototype.trim()` keeps, and a file with lone `\r` line
breaks, which Kotlin's `lines()` splits and `split('\n')` does not. Both fail closed: the fingerprint is not found,
check 2 fails and nothing is signed; only the release row's count can be off for them.

The effectful parts, not exported except `run()`:

- `export async function run({ env, fetch, out })` runs the main step's phases (§4.5) and returns `0` or `1`. `env` is
  the process environment, `fetch` the global `fetch`, `out` an object with `stdout(text)` and `stderr(text)`, by
  default `(text) => process.stdout.write(text)` and `(text) => process.stderr.write(text)`. It holds the module's
  only `try`/`catch`/`finally` (T8, §5).
- `class MissingToolError extends Error {}`, thrown by `call` (§4.8) and recognised by the `catch` of `run()`.
- `async function call(file, args, { cwd, env })` (§4.8).
- `async function readList(name, optional, { env, fetch, out, token })` (§4.6) returns `{ ok: true, text }`, with
  `text` `null` for an optional list that answers `404`, or, after giving the error annotation, `{ ok: false }`.
  Phase 3 calls it with `optional` `false` for `id` and `true` for `APPLICATION_ID`, and returns `1` on `ok: false`.
- `async function checks(row, context)` (§4.5 phase 5). `context` is `{ env, out, buildTools, keystore, secrets, id,
  input, output, devList, devText, release, developer }`: `buildTools` the input `BUILD_TOOLS`, `keystore` the path
  of §4.7, `secrets` the four secret inputs keyed by their names, `devText` the text of `id`'s list, and the other
  names as in §4.5.

The entry of `sign.mjs`: `if (process.argv[1] && realpathSync(process.argv[1]) === fileURLToPath(import.meta.url))
process.exitCode = await run({ env: process.env, fetch: globalThis.fetch });`. The module has no other top-level side
effect, so importing it runs nothing. `sign.mjs` has this guard because `sign.test.mjs` imports it for its pure
functions and `run()`; without the guard that import would run the main step on the test process's environment.
`post.mjs` imports nothing from `sign.mjs`, so the post step does not need the guard.

`post.mjs`, the post step (M6, T2), is a header comment, two imports and two statements:

```js
import { rmSync } from 'node:fs';
import { join } from 'node:path';

rmSync(join(process.env.RUNNER_TEMP, 'keltkey-dev.jks'), { force: true });
console.log('Dev keystore removed, if there was one.');
```

`force: true` makes a missing file no error, so the one line covers a run that decoded the keystore and one that
stopped before (missing secrets, a failed list read). The file name `keltkey-dev.jks` is written in both files;
`sign.mjs` has it as the constant `KEYSTORE`. When the runner starts `post.mjs`, no code of `sign.mjs` is loaded, so
the post step can only remove the keystore. The main step writes nothing to `GITHUB_STATE` and no file to
`RUNNER_TEMP` other than the keystore; the runner alone decides which file it starts, from `action.yml`. The tests
start `post.mjs` as a child process (§7.2).

### 4.3 Inputs and the runner's variables (T1, M12)

The action reads input `X` from `env['INPUT_X']`; the runner upper-cases the names. It never trims a value, as the
Bash steps did not. Validation:

| Value | Rule | On failure |
|---|---|---|
| the four secrets | not blank (`isBlank`) | phase 1 of §4.5 |
| `APPLICATION_ID` | `isAppId` | phase 2: error "APPLICATION_ID is not an app id.", exit 1 |
| `DEVELOPER_NAME`, `DEVELOPER_EMAIL` | optional | blank ones go into the summary row and the warning |

The runner's variables (`GITHUB_WORKSPACE`, `GITHUB_OUTPUT`, `GITHUB_STEP_SUMMARY`, `RUNNER_TEMP`, `GITHUB_API_URL`,
`GITHUB_REPOSITORY`, `GITHUB_SHA`, `GITHUB_EVENT_NAME`) and the inputs `VARIANT`, `BUILD_TOOLS` and `TOKEN` are used
as given (M12): the runner sets its variables for every JavaScript action, the workflow of §3.1 sets `VARIANT` and
`BUILD_TOOLS` as job constants, and `TOKEN` has the default `${{ github.token }}`. Only an edit of the workflow or of
`action.yml` can make one of them wrong, and the step then fails at the first operation that uses it: a wrong
`VARIANT` at the download or at check 1 ("The artifact does not hold exactly ‹input›."), a wrong `BUILD_TOOLS` with
the missing-tool error of `aapt2`, an empty `TOKEN` with "Could not read … HTTP 401", a missing `GITHUB_EVENT_NAME`
like a push (missing secrets fail), and another missing runner variable with a failed request or a `TypeError` of
`node:path` or `node:fs` (§5).

### 4.4 Runner files and workflow commands (T4)

- Annotations: `out.stdout(command(kind, message))`. Every message of §4.5 goes through `escapeData`, so a newline in
  a package name or an error message cannot start a second workflow command. There are no command properties
  (`title`, `file`), so property escaping is not needed.
- Output: `appendFileSync(GITHUB_OUTPUT, 'signed=true\n')` or `'signed=false\n'`. Only these two fixed lines are
  written, so the heredoc form is not needed.
- State: none. The action writes nothing to `GITHUB_STATE` (M6).
- Summary: `appendFileSync(GITHUB_STEP_SUMMARY, renderSummary(…))`, once, in the `finally` of `run()` (§4.5 phase 5).
- Log lines: `out.stdout(line + '\n')`.

### 4.5 The phases of the main step (M7)

With `id = APPLICATION_ID + '.dev'`, `input = id + '-' + VARIANT + '-unsigned.apk'`, `output = 'signed/' + id + '-' +
VARIANT + '.apk'` and `devList = 'app/signing-certificates/' + id + '/certificates.txt'`. Paths in messages and tool
arguments are relative to `GITHUB_WORKSPACE`, as in the Bash steps; every file system call joins them with
`GITHUB_WORKSPACE` (`join(GITHUB_WORKSPACE, …)`), so a flow test that runs in-process touches only its temporary
workspace. All phases run inside the `try` of `run()`.

1. **Secrets** (post-build-signing M16). `secretsDecision` with the four `INPUT_KELTKEY_DEV_*` values keyed by their
   names; when `kind` is not `null`, `out.stdout(command(kind, message))`. None blank → go on. Some blank and
   `GITHUB_EVENT_NAME` is `pull_request` → notice "This pull request run has no dev key (‹names›); its APK stays
   unsigned.", output `signed=false`, return `0`. Otherwise → error "Missing repository secrets: ‹names›. See
   FORKING.md.", return `1`. ‹names› is `missing.join(', ')`. No value is printed.
2. **App id.** `isAppId(APPLICATION_ID)`, else error "APPLICATION_ID is not an app id.". The tools are not checked
   here: each is found when phase 5 first calls it (M11, §4.8).
3. **Lists** (§4.6), first `id`'s list, then `APPLICATION_ID`'s.
4. **Keystore** (§4.7): "Dev keystore decoded.".
5. **Sign phase.** `run()` sets `row = { fingerprint: null, cn: '—', onList: '—', signedWith: '', reason: '',
   passed: false }`, with `release = releaseRow(releaseText)` and `developer = developerRow(…)`; from then on its
   `finally` writes the summary. Then `row.passed = await checks(row, context)`. `checks` runs the checks in order
   and returns `true` when all pass; a check failure is `fail(message)`: `row.reason = message`, the error
   annotation, `return false`. Every tool call goes through `call` (§4.8). A missing tool throws `MissingToolError`
   out of `checks` to the `catch` of `run()`, before the check prints the tool's output or gives its own message, and
   `row.reason` stays empty, as for an unexpected failure. The first calls are `aapt2` in check 1, `keytool` in check
   2, `zipalign` in check 3 and `apksigner` in check 4.
   1. With `dir = join(GITHUB_WORKSPACE, 'unsigned')`, `existsSync(dir) ? readdirSync(dir) : []` is exactly `[input]`,
      every entry counted, also one whose name starts with `.`; else "The artifact does not hold exactly ‹input›.".
      `aapt2 dump packagename unsigned/‹input›`; its stderr goes to the log; when it fails, the error annotation
      "aapt2 could not read unsigned/‹input›." follows, `return false` with `row.reason` empty; its first stdout line
      (up to the first `\n`) is `package`; `package !== id` → "‹input›'s package is ‹package›, not ‹id›.".
   2. `keytool -exportcert -rfc -keystore ‹keystore› -alias ‹alias› -storepass:env KELTKEY_DEV_KEYSTORE_PASSWORD`,
      with `keytool` as the bare file name; when it fails → "keytool could not read the dev keystore.". The first
      block of `pemBlocks(stdout)`; none → "keytool printed no certificate for the dev keystore.". Else
      `row.fingerprint = new X509Certificate(block).fingerprint256` (M14, §4.9).
      `listLines(devText).includes(row.fingerprint)` → `row.onList = 'yes'`; else `row.onList = 'no'` and "‹id›
      would be signed with ‹fingerprint›, which is not on ‹devList›; add the fingerprint there (with its proof) or use
      the right key.". keytool's output is never printed.
   3. `zipalign -c -P 16 -v 4 unsigned/‹input›`; when it fails → "‹input› is not aligned for 16 KB pages (zipalign -c
      -P 16 -v 4).".
   4. `mkdirSync(join(GITHUB_WORKSPACE, 'signed'), { recursive: true })`; `apksigner sign --ks ‹keystore›
      --ks-key-alias ‹alias› --ks-pass env:KELTKEY_DEV_KEYSTORE_PASSWORD --key-pass env:KELTKEY_DEV_KEY_PASSWORD
      --v1-signing-enabled false --v2-signing-enabled true --v3-signing-enabled true --v4-signing-enabled false
      --alignment-preserved --out ‹output› unsigned/‹input›` (post-build-signing T15); when it fails → "apksigner could
      not sign ‹input›.". Then `row.signedWith = 'dev keystore'`.
   5. `apksigner verify --print-certs-pem ‹output›`; when it fails, its stdout and then its stderr go to the log and →
      "apksigner could not verify ‹output›.". `signers` is a `Map` from `fingerprint256` to the `X509Certificate` of
      each block of `pemBlocks(stdout)`, so a certificate printed twice counts once (M14, §4.9). `signers.size !== 1`
      → "‹output› has ‹n› signing certificates; expected one."; its one key `!== row.fingerprint` → "‹output› is not
      signed with the dev keystore's certificate.". Then `row.cn = cnCell(certificate.toLegacyObject().subject.CN)`.
      One certificate has exactly one subject DN, so the DN needs no check of its own.
   6. `zipalign -c -P 16 -v 4 ‹output›`; when it fails → "‹output› is not aligned for 16 KB pages (zipalign -c -P 16
      -v 4).".
   7. When `developer.unset` is not empty: warning "The APK is signed with the dev keystore, but ‹unset joined by
      ', '› is not set; its privacy policy names no developer.". When `release` starts with `empty`: notice "The
      release list is empty; release builds show the stub.". Then the log line "Signed ‹output›." and `return true`.

   The `catch` of `run()` gives a `MissingToolError` as the error annotation with its bare message, and any other
   exception as "The sign action failed: ‹error.message›" with `error.stack` to `out.stderr`; then `run()` returns
   `1`. The `finally` of `run()` does nothing while `row` is not set (phases 1–4). Once it is set: when `row.passed`
   is not `true`, `rmSync(join(GITHUB_WORKSPACE, 'signed'), { recursive: true, force: true })`; then the summary,
   `renderSummary({ file: basename(output), cn: row.cn, fingerprint: row.fingerprint, signedWith: row.signedWith ||
   '— (not signed: ' + (row.reason || 'the job failed') + ')', onList: row.onList, devList, release, developer:
   developer.cell })` (with `fingerprint` `null` the cell is `—`, §4.10); then, when `row.fingerprint` is known, the
   log line "Signing certificate SHA-256 (Play Console format): ‹fingerprint›". A check's annotation is given where
   it fails and an exception's in the `catch`, both before the `finally`, so every failure of the sign phase prints
   annotation, summary, fingerprint line, in the order of the Bash trap. When `row.passed` is `false`,
   `run()` returns `1`.
6. **Output** `signed=true`, return `0`; the `finally` then writes the summary and the fingerprint line.

A failure in phases 1–4 writes no summary, as in the Bash steps. ‹keystore› is the absolute path of §4.7, ‹alias› the input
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

- `200`: the text is `Buffer.from(await response.arrayBuffer()).toString('utf8')`; log "Read ‹path› at
  ‹GITHUB_SHA›.".
- `404` for `APPLICATION_ID`'s list (`optional` `true`): `text` `null`; log "No folder
  app/signing-certificates/‹name› at ‹GITHUB_SHA›.".
- Any other status, also `404` for `id`'s list: error "Could not read ‹path› at ‹GITHUB_SHA›: HTTP ‹status›", with
  nothing after the status; `{ ok: false }`. The body is not read.
- `fetch` throws (network error, timeout): error "Could not read ‹path› at ‹GITHUB_SHA›: ‹error.message›" plus
  " (‹error.cause.message›)" when there is a cause; `{ ok: false }`.

The request counts as one operation, including reading the body: one `try` in `readList` covers the `fetch` call and
`response.arrayBuffer()`, so an exception while reading the body (a timeout or a broken connection after the headers)
gives the same "Could not read ‹path› at ‹GITHUB_SHA›: ‹error.message›" message as a throwing `fetch`, never "The
sign action failed". Besides the `try`/`catch`/`finally` of `run()`, only `readList` (a failed request) and `call` (a
failed tool start or exit, §4.8) have a `catch`; neither handles any other error. A failed response's unread body
keeps nothing open: `run()` returns right after, and a local check with a `500` response whose body was not read
ended Node.js at once.

`APPLICATION_ID` passed `isAppId` and `GITHUB_SHA` is hex, so the URL needs no encoding. `fetch` follows redirects and
drops `Authorization` on a redirect to another origin. There is no retry, as with `gh api`. The token appears only in
the header.

### 4.7 The keystore (T7)

The path is `join(RUNNER_TEMP, KEYSTORE)` with `KEYSTORE = 'keltkey-dev.jks'`.

- **Decode** (phase 4): `decodeBase64(KELTKEY_DEV_KEYSTORE_BASE64)`; `null` → error "KELTKEY_DEV_KEYSTORE_BASE64 is
  not valid Base64.", return `1`, nothing written. Else `writeFileSync(path, buffer, { flag: 'wx', mode: 0o600 })`;
  log "Dev keystore decoded.". The flag `wx` creates the file and fails with `EEXIST` when it exists, so the file is
  always new and its mode is `0600` (a umask can only remove bits from it), the effect of `umask 077`. The runner
  empties `RUNNER_TEMP` at the start of every job, so `EEXIST` cannot happen on GitHub-hosted runners; it and any
  other write error reach the `catch` of `run()` as "The sign action failed: ‹message›", whose message names only the
  path.
- **Remove** (`post.mjs`, §4.2): `rmSync(join(process.env.RUNNER_TEMP, 'keltkey-dev.jks'), { force: true })`, then
  the log line "Dev keystore removed, if there was one.". `force: true` ignores a missing file. Any other error (the
  path is a folder, no permission) and an unset `RUNNER_TEMP` (`join` throws a `TypeError`) are not caught: Node.js
  prints the error with its stack to stderr and exits with code 1, so the post step fails, which fails the job, and
  the log line is not printed.

### 4.8 Tool calls (M3, M11, T6)

```js
import { execFile } from 'node:child_process';
import { promisify } from 'node:util';

const execFileAsync = promisify(execFile);

class MissingToolError extends Error {}

async function call(file, args, { cwd, env }) {
  try {
    const { stdout, stderr } = await execFileAsync(file, args,
      { cwd, env, encoding: 'utf8', maxBuffer: 64 * 1024 * 1024 });
    return { ok: true, stdout, stderr };
  } catch (error) {
    if (error.code === 'ENOENT' || error.code === 'EACCES') {
      throw new MissingToolError(file === 'keytool' ? 'keytool is missing on this runner image (not on PATH).'
        : `${file} is missing on this runner image.`);
    }
    return { ok: false,
      stdout: typeof error.stdout === 'string' ? error.stdout : '',
      stderr: typeof error.stderr === 'string' ? error.stderr : `${messageOf(error)}\n` };
  }
}
```

The promisified `execFile` resolves with `{ stdout, stderr }` when the tool exits with status 0, and rejects with an
error that carries `stdout`, `stderr` and `code` otherwise. `code` is the exit status (a number) for a non-zero exit,
`null` with `error.signal` set for a signal, the system error code for a failed start (`'ENOENT'` when the file or
its `#!` interpreter does not exist or, for a bare name, when no `PATH` entry has it; `'EACCES'` when it is not
executable), and `'ERR_CHILD_PROCESS_STDIO_MAXBUFFER'` for an exceeded buffer. Only `ENOENT` and `EACCES` throw
`MissingToolError`; every other rejection gives `ok: false`. An argument that `execFile` refuses (such as a NUL byte)
throws synchronously inside the `await`, so the same `catch` takes it; such an error has no `stdout` or `stderr`, and
its message becomes `stderr`. `messageOf(error)` is `String(error?.message ?? error)`. There is no `shell` option.
There is no timeout of its own; the job's `timeout-minutes: 10` stops a hung tool, and the post step still removes
the keystore.

`checks` calls the tools only through
`tool = (name, args, extra) => call(name === 'keytool' ? 'keytool' : `${buildTools}/${name}`, args, { cwd:
GITHUB_WORKSPACE, env: childEnv(env, extra) })`, where `buildTools` is the input `BUILD_TOOLS`. So the error of M11
names the path that was called. `aapt2`, `zipalign` and `apksigner` are absolute paths, so `execFile` starts them
without a `PATH` lookup. `keytool` is a bare name, so `execFile` looks it up in the `PATH` of the child environment,
which is the job's `PATH` (`childEnv` keeps it); Node.js uses `options.env.PATH` for the lookup when `env` is given.
A `keytool` that is only in `$JAVA_HOME/bin` is not found. Every call checks for `ENOENT` and `EACCES`, so also a
later call of the same tool (the second `zipalign`, `apksigner verify`) gives the missing-tool error when the tool
disappeared in between. The workspace exists whenever a tool is called: check 1 reads `unsigned/` in it before the
first call, so an `ENOENT` of a missing `cwd` cannot be mistaken for a missing tool.

| Call | `extra` of `childEnv` | Printed |
|---|---|---|
| `aapt2 dump packagename …` | — | stderr |
| `keytool -exportcert -rfc …` | `KELTKEY_DEV_KEYSTORE_PASSWORD` | nothing |
| `zipalign -c -P 16 -v 4 …` (both) | — | stderr; stdout dropped |
| `apksigner sign …` | `KELTKEY_DEV_KEYSTORE_PASSWORD`, `KELTKEY_DEV_KEY_PASSWORD` | stdout, then stderr |
| `apksigner verify --print-certs-pem …` | — | stdout, then stderr, only when it fails |

Tool output is written unchanged with `out.stdout`, after the tool exits, stdout then stderr, so its order relative
to the annotations, which also go to `out.stdout`, is fixed. `apksigner` is a shell script of the build-tools that
starts Java; `execFile` starts it through its `#!` line, which is not a shell of the action's. The child environment
drops every input (they hold the secrets and the token) and `ACTIONS_*` (the runtime token the runner gives
JavaScript actions), so `aapt2` and `zipalign` see no secret at all.

### 4.9 Certificates, CN cell and code cell (M14, R3.8)

The certificates are read with `X509Certificate` of `node:crypto`, which Node.js 22 and 24 document (not deprecated):

- **The keystore's certificate** is the first block of `pemBlocks` of the stdout of `keytool -exportcert -rfc`, which
  prints the certificate as one PEM block; keytool's warnings go to stderr, which is not read. `fingerprint256` is the
  SHA-256 fingerprint as uppercase hex bytes separated by `:`, the Play Console format of the lists and of keytool's
  `SHA256:` line.
- **The signer certificates** are the blocks of `pemBlocks` of the stdout of `apksigner verify --print-certs-pem`,
  which prints the lines of `--print-certs` (`V3.0 Signer: certificate DN: …` and the digests) and one PEM block per
  signer; the text lines are ignored.
- **The CN values** are `toLegacyObject().subject.CN`. `subject` has one property per attribute type of the subject
  DN, named by its short name (`CN`, `O`, …), with the values as stored in the certificate, without the escaping of a
  printed DN; a type that occurs several times gives an array, and a DN without CN has no `CN` property.

`new X509Certificate(block)` throws for a block that is not a valid certificate; that reaches the `catch` of `run()`
as "The sign action failed: ‹message›" (§5). §10 F9 gives the local evidence for the formats above.

```js
export function cnCell(cn) {
  const values = [cn ?? []].flat();
  return values.length === 0 ? '— (the DN has no CN)' : values.map(codeCell).join(', ');
}
```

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

`file` is `basename(output)`.

## 5. Error handling

| Operation | Failure | Kind | Caller gets | Logged |
|---|---|---|---|---|
| phase 1 | secrets blank on `pull_request` | expected | exit 0, `signed=false`; the upload is skipped | notice |
| phase 1 | secrets blank otherwise | fatal | exit 1 | error naming the secrets |
| phase 2 | app id invalid | fatal | exit 1 | error annotation |
| phase 3 | HTTP status other than 200 (and 404 for the release list) | fatal; a re-run may pass | exit 1 | error "Could not read ‹path› at ‹GITHUB_SHA›: HTTP ‹status›" |
| phase 3 | network error or timeout, also while the body is read | fatal; a re-run may pass | exit 1 | error "Could not read ‹path› at ‹GITHUB_SHA›: ‹message›", plus the cause |
| phase 4 | invalid Base64 | fatal | exit 1, no file | error annotation |
| phase 4 | the file exists, or the write fails | unexpected | exit 1, no summary | error "The sign action failed: ‹message›"; the stack to stderr |
| phase 5 | a check of §4.5 fails | fatal | exit 1; `signed/` deleted; summary and fingerprint line written | the check's error annotation |
| phase 5 | a tool cannot be started (`ENOENT`, `EACCES`) at any call | fatal; the runner image lacks the tool | exit 1; `signed/` deleted; summary with "— (not signed: the job failed)" unless signed; the fingerprint line when known (from check 3 on) | the error of M11, "‹BUILD_TOOLS›/‹tool› is missing on this runner image." or "keytool is missing on this runner image (not on PATH).", without prefix and stack, then the summary and the fingerprint line |
| phase 5 | `aapt2` fails | unexpected | exit 1; `signed/` deleted; summary with "— (not signed: the job failed)" | `aapt2`'s stderr, "aapt2 could not read unsigned/‹input›.", then the summary |
| phase 5 | `X509Certificate` refuses a PEM block, or any other exception | unexpected | exit 1; `signed/` deleted; summary with "— (not signed: the job failed)" unless signed | "The sign action failed: ‹message›" with the stack to stderr, then the summary and the fingerprint line |
| phases 1–4, 6 | any other exception (for example `GITHUB_OUTPUT` cannot be written) | unexpected | exit 1 | error "The sign action failed: ‹message›"; the stack to stderr |
| `finally` of `run()` | the summary cannot be written | unexpected | `run()` rejects; the entry's top-level `await` ends Node.js with exit code 1 | the error and its stack on stderr, no annotation |
| post | `RUNNER_TEMP` unset, or the removal fails | fatal | exit 1; the post step and the job fail | the error and its stack on stderr; no log line |

`run()` has the module's only `try`/`catch`/`finally` (T8). Besides it, only `readList` (a failed request, §4.6) and
`call` (a failed tool start or exit, §4.8) have a `catch`; neither handles any other error. The `catch` of `run()`
gives the annotation, and the `finally` then writes the summary and the fingerprint line once the sign phase has
started. An exception of the `finally` itself is not caught: the runner's
summary file is missing or not writable, which only a broken runner causes; the step fails, and when `signed=true` was
already written, the upload's implicit `success()` still skips it. An exception message never contains a password:
no password is in an argument, and `call` throws only `MissingToolError`, whose message names the tool. The stack trace
holds only file paths and function names.

A missing tool is a failure of the runner image, not of the APK, so it leaves `row.reason` empty like `aapt2`
failing: the annotation names the tool, and the summary says only that the job failed. It is not recoverable within
the run; a re-run passes only on an image that has the tool.

## 6. Differences from the Bash steps on main

These are the only differences of the steps, the log, the annotations and the summary from the Bash steps of the
signing jobs on `main` (post-build-signing design §7.2 and §7.3). The artifacts, the summary (apart from the one item 6
adds for a missing tool) and every other message stay (M7).

1. **Step layout.** The six Bash steps become one step *Sign and check*, whose header lists its inputs, the secrets as
   `***`, and a post step *Post Sign and check*, which replaces *Remove the dev keystore* and logs "Dev keystore
   removed, if there was one.", where the Bash step printed nothing. The download runs first, before the secrets
   check (M5).
2. **Lists in memory.** The lists are no longer written to `lists/` in the workspace.
3. **Secrets per tool.** In the Bash step *Sign and check* every tool saw the three secrets of its `env`. Now only
   `keytool` gets `KELTKEY_DEV_KEYSTORE_PASSWORD` and only `apksigner sign` both passwords; `aapt2`, `zipalign` and
   `apksigner verify` get no secret (§4.8).
4. **Keystore file.** The keystore is created new with mode `0600` instead of decoded under `umask 077` (T7). A file
   that already exists at `$RUNNER_TEMP/keltkey-dev.jks` makes the step fail with "The sign action failed: EEXIST: …"
   instead of being overwritten.
5. **Cancellation.** A cancelled run ends the action without its summary and fingerprint line, where the Bash trap
   still wrote them, because Node.js runs no `finally` when the runner's SIGINT or SIGTERM ends it. The upload does
   not run in either case, and the post step removes the keystore.
6. **A missing tool is found at its first use, not up front** (M11). The Bash step *Check the tools and the app id*
   checked `apksigner`, `zipalign`, `aapt2` and `keytool` before the app id, the lists and the keystore. The action
   checks only the app id there and finds each tool when it first calls it in the sign phase: `aapt2` in check 1,
   `keytool` in check 2, `zipalign` in check 3, `apksigner` in check 4. So a run with a missing tool first reads both
   lists and decodes the keystore, and fails in the sign phase: after the checks that ran before that call, with the
   tool's error (for a build tool the message of post-build-signing §7.2 step 2, "‹BUILD_TOOLS›/‹tool› is missing
   on this runner image."), then the summary with "— (not signed: the job failed)", where the Bash steps wrote no
   summary, and, from check 3 on, the fingerprint line. A build tool that exists but is not executable gives the
   same message, as `[ -x ]` did; a tool whose `#!` interpreter is missing gives it too, where the Bash check passed
   and the call failed later.
7. **No `$JAVA_HOME/bin/keytool` fallback** (M11). `keytool` is found only on the job's `PATH`, by `execFile`'s own
   lookup instead of `command -v`; a `keytool` only in `$JAVA_HOME/bin` counts as missing. Its error is "keytool is
   missing on this runner image (not on PATH).", where the Bash step said "keytool is missing on this runner image
   (neither on PATH nor in $JAVA_HOME/bin)." (§4.8).
8. **Certificates read by Node.js** (M14). The key's fingerprint is `fingerprint256` of the certificate that
   `keytool -exportcert -rfc` prints, instead of the `SHA256:` line of `keytool -list -v`. The signer check runs
   `apksigner verify --print-certs-pem` and counts distinct certificates, instead of the SHA-256 digests of
   `apksigner verify --print-certs`; the count, its message and the comparison with the key's fingerprint stay. When
   the verification fails, the log shows the output of `--print-certs-pem`. The check of exactly one DN is gone,
   because one certificate has one subject DN, and with it the error "Expected one signing certificate DN in
   ‹output›.". The CN values are the values stored in the certificate's subject instead of `dn_cns`'s reading of the
   printed DN; `code_cell` stays. When `keytool` prints no certificate, the error is "keytool printed no certificate
   for the dev keystore.", where the Bash step said "keytool printed no SHA-256 fingerprint for the dev keystore."
   (§4.5 check 2).
9. **Error detail of the lists.** A failed response gives "HTTP ‹status›" alone, and a failed `fetch` gives its
   message plus its cause, where the Bash step appended the text that `gh api` printed, such as "gh: Not Found (HTTP
   404)" (§4.6).
10. **Failures that the Bash steps left to `set -e`** give one error annotation of the action: "aapt2 could not read
    unsigned/‹input›." (§4.5 check 1), "KELTKEY_DEV_KEYSTORE_BASE64 is not valid Base64." (§4.7) and "The sign action
    failed: ‹message›" for an unexpected exception (§5). The Bash steps printed the tool's own error, and the step
    ended with the tool's exit status.
11. **Dot-files in `unsigned/` count.** A file whose name starts with `.` next to the input fails check 1 with "The
    artifact does not hold exactly ‹input›.", where the Bash glob `unsigned/*` skipped it (§4.5 check 1).
12. **Whitespace is that of `trim()`** (M13). Characters such as U+00A0 and U+3000 make a secret or a developer
    variable blank and are trimmed from list lines, where the Bash steps' `[[:space:]]` depended on the locale (§4.2).
13. **Output timing and escaping.** Tool output appears after the tool exits, stdout before stderr (§4.8), where the
    Bash steps printed it while the tool ran. Annotation messages are escaped (§4.4), where the Bash steps' `echo`
    wrote them raw.

## 7. Testing

### 7.1 Unit tests (`sign.test.mjs`, pure functions)

- `escapeData` and `command`: `%`, CR, LF and `%0A` itself (`%250A`).
- `isBlank`: `undefined`, `''`, `' \t\n\r\v\f'`, `'\u00a0'` and `'\u3000'` blank; `'a'` and `' a '` not (M13).
- `secretsDecision`: none blank → `missing` empty, `skip` `false`, `kind` and `message` `null`; two blank on
  `pull_request` → `kind` `'notice'`, the exact bare message with "KELTKEY_DEV_KEYSTORE_PASSWORD,
  KELTKEY_DEV_KEY_PASSWORD" and `skip` `true`; the same on `push` and `workflow_dispatch` → `kind` `'error'`, the
  exact bare message, `skip` `false`; a secret of whitespace only and a missing key count as blank.
- `isAppId`: `app.keltkey`, `a_b.c1` valid; `app`, `1a.b`, `a-b.c`, `a..b`, `a.b\n` invalid.
- `listLines`: comments, blank lines, leading and trailing spaces and tabs, CRLF lines, `  # x` as a comment, a last
  line without `\n`, a fingerprint padded with a non-breaking space returned without it.
- `releaseRow` for `null`, comments only, one line ("1 fingerprints"), two lines; `developerRow` for both set, one
  whitespace-only, both unset.
- `pemBlocks`: no block; one block between text lines, as `apksigner verify --print-certs-pem` prints it; two blocks
  in order.
- The test certificates (T10): `new X509Certificate(A).fingerprint256` equals the constant recorded from keytool's
  `SHA256:` line when A was made, and `toLegacyObject().subject.CN` is `'x.y.dev'`; for C it has no `CN`; for D it is
  an array that holds both CN values, compared in any order.
- `codeCell`: `a` gets a one-backtick fence without spaces; a value with one backtick a two-backtick fence with a
  space on each side; a value with two backticks in a row a three-backtick fence; `a|b` gets its `|` escaped as `\|`.
- `cnCell`: `undefined` and `[]` → "— (the DN has no CN)"; `'a'` → `` `a` ``; `['a', 'b|c']` → `` `a`, `b\|c` ``.
- `renderSummary`: the exact text of a success and of a failure before signing (fingerprint `—`, "— (not signed:
  ‹reason›)").
- `decodeBase64`: a valid value with line feeds; with a space, a CR, a missing `=`, a `-` → `null`.
- `childEnv`: drops `INPUT_X` and `ACTIONS_RUNTIME_TOKEN`; keeps `PATH` and `JAVA_HOME`; adds `extra`.

The test certificates are PEM constants in `sign.test.mjs`, each made once with `keytool -genkeypair` and
`keytool -exportcert -rfc` from a throwaway PKCS12 keystore that was deleted afterwards: **A** `CN=x.y.dev, O=Test`,
the dev keystore of the flow tests; **B** `CN=other.dev`, another signer; **C** `O=No CN`, without CN; **D** with two
CN attributes, `CN=one` and `CN=two`. With A goes the constant of its `SHA256:` line from `keytool -list -v`. No key
is in the repository.

### 7.2 Flow tests (`run()`) and the entry files

Each case makes a temporary workspace, `RUNNER_TEMP`, `GITHUB_OUTPUT`, `GITHUB_STEP_SUMMARY` and a build-tools folder
with `#!/bin/sh` stubs `aapt2`, `zipalign`, `apksigner`, plus a stub `keytool` in a separate stub folder. The stubs
read their behaviour from files in the temporary folder (package name, exit statuses, the certificate that `keytool
-exportcert` prints, the lines and PEM blocks that `apksigner verify --print-certs-pem` prints), append their
arguments to a log, and record whether their environment holds a variable matching `KELTKEY_DEV_` or `INPUT_`.
`apksigner sign` copies the input to `--out` and checks that both password variables hold the test passwords. By
default `keytool` prints certificate A and `apksigner verify` prints `V3.0 Signer: certificate DN: CN=x.y.dev, O=Test`,
its digest lines and A's block, and the dev list holds A's fingerprint. `fetch` is a stub that returns given
responses per path and records the request headers and whether a body was read. `out` collects stdout and stderr.

The tests never pass `process.env` through, so a `keytool` or `JAVA_HOME` of the machine (the runner image's JDK
puts `keytool` on `PATH`) cannot leak into a case. Each case builds its `env` from scratch: the runner
variables and inputs it needs, `PATH` set to the stub folder alone, and `JAVA_HOME` unset or a temporary folder. The
stubs therefore call other programs only by absolute path (`/bin/cat`, `/bin/cp`) or use POSIX `sh` built-ins
(`printf`, `test`, `read`, redirections). In the missing-`keytool` cases, `PATH` is a folder without `keytool`; one
case also puts a working stub into `‹temp›/jdk/bin` with `JAVA_HOME=‹temp›/jdk`, which must not be called; another
puts a symlink to the stub on `PATH`, which is found.

- **Success:** the exact summary with CN `` `x.y.dev` `` and A's fingerprint, the log lines in order (notice for the
  empty release list, "Signed signed/x.y.dev-logging.apk.", the fingerprint line), `signed=true`,
  `signed/x.y.dev-logging.apk` present, the keystore's mode `0600`, `Authorization: Bearer ‹token›` and the raw
  `Accept` header sent, `keytool` called with `-exportcert -rfc` and `apksigner verify` with `--print-certs-pem`, no
  password in any stub's argument log, `aapt2`, `zipalign` and `apksigner verify` without `KELTKEY_DEV_*` and
  `INPUT_*` variables.
- **No secrets** on `pull_request` → the notice, `signed=false`, exit 0, no tool and no `fetch` called, no summary; on
  `push` → the error, exit 1.
- **Phase 2:** `APPLICATION_ID` `x` → its message, no tool and no `fetch` called.
- **Missing tools (M11)**, each with both lists fetched and the keystore written first, exit 1, no `signed/`, no
  `signed=true`, the missing tool's error as the last annotation before the summary "— (not signed: the job
  failed)", without the prefix "The sign action failed:" and with nothing on stderr:
  - `aapt2` absent from the build-tools folder → "‹bt›/aapt2 is missing on this runner image.", no other tool
    called, no fingerprint line;
  - `keytool` not on `PATH` while a stub is in `‹temp›/jdk/bin` and `JAVA_HOME=‹temp›/jdk` → "keytool is missing on
    this runner image (not on PATH).", that stub never called, `zipalign` and `apksigner` never called, no
    fingerprint line; `keytool` as a symlink on `PATH` → found and the run signs;
  - `zipalign` present but mode `644` (`EACCES`) → "‹bt›/zipalign is missing on this runner image.", `apksigner`
    never called, the fingerprint line after the summary;
  - `apksigner` absent → "‹bt›/apksigner is missing on this runner image." after `zipalign`'s first call, the
    fingerprint line after the summary.

  A tool that starts and exits non-zero keeps its own message (the phase 5 cases), so these cases show that only a
  failed start gives the missing-tool error.
- **Phase 3:** the release list `404` → "No folder …" and the row "no folder"; the dev list `404` → "Could not read
  … HTTP 404" with nothing after the status, no summary; a `500` with the JSON body `{"message":"Server Error"}` →
  "Could not read … HTTP 500" with nothing after the status and no body read; `fetch` throwing an error with a
  `cause` → "Could not read …: ‹message› (‹cause›)"; a `200` whose `arrayBuffer()` rejects → "Could not read …:
  ‹error.message›", not "The sign action failed".
- **Phase 4:** invalid Base64 → its message, no keystore file; a keystore file already in `RUNNER_TEMP` → "The sign
  action failed: EEXIST: …", exit 1, no summary, the file's content unchanged.
- **Phase 5:** two files in `unsigned/`, and a dot-file next to the input, each → "The artifact does not hold exactly
  ‹input›."; a package mismatch; `aapt2` failing ("— (not signed: the job failed)"); `keytool` failing; `keytool`
  printing no certificate → "keytool printed no certificate for the dev keystore.", no fingerprint line; an unlisted
  key (`onList` "no", `apksigner` never called, the fingerprint line written after the summary); a dev list whose
  fingerprint line is padded with a non-breaking space → "yes"; a misaligned input; `apksigner sign` failing;
  `verify` failing (its output printed); A and B as two blocks → "… has 2 signing certificates; expected one."; A
  twice → one signer, the run signs; no block → "… has 0 signing certificates; expected one."; B alone → "… is not
  signed with the dev keystore's certificate." (`signed/` deleted, "Signed with" "dev keystore"); a misaligned
  output; a signer with C's subject (`keytool` and `verify` both print C, the dev list holds C's fingerprint) → "— (the
  DN has no CN)"; the same with D → the CN row equals
  `cnCell(new X509Certificate(D).toLegacyObject().subject.CN)` and holds `` `one` `` and `` `two` ``, joined by
  ", "; a broken PEM block from `verify` → "The sign action failed: …" before the summary; one developer variable
  blank → the warning; a release list with two fingerprints → no notice and "2 fingerprints"; a file named `signed` in the workspace, so `mkdirSync` throws →
  "The sign action failed: …" printed before the summary ("— (not signed: the job failed)") and the fingerprint line,
  exit 1.
- **Entry files**, each started as a child process with `process.execPath` and an `env` built from scratch as above,
  with `GITHUB_STATE` set to an empty temporary file:
  - `post.mjs` with the full `env` of the success case and a keystore in `RUNNER_TEMP` → "Dev keystore removed, if
    there was one.", exit 0, the keystore gone, no stub tool called, `GITHUB_OUTPUT`, `GITHUB_STEP_SUMMARY` and
    `GITHUB_STATE` empty; without a keystore → the same line, exit 0; without `RUNNER_TEMP` → exit code 1, the line
    not printed.
  - `sign.mjs` on `pull_request` without the secrets → the notice, `signed=false`, exit 0; `GITHUB_STATE` stays
    empty and `RUNNER_TEMP` stays empty.

### 7.3 In CI

The job `sign-action` of `tests.yml` runs §7.1 and §7.2 (check 365). The signing jobs' real run on the pull request
and the manual run are checks 363 and 364.

### 7.4 Differential check (T11)

Once, locally, before the push, in a folder under `.agents/` that is never committed. Three parts:

1. **The Bash steps against the action.** A harness takes the Bash bodies of *Check the signing secrets*, *Check the
   tools and the app id* and *Sign and check* from `git show main:.github/workflows/build-apk.yml`, runs them with
   `bash -eo pipefail` as the runner does and with `LC_ALL=C.UTF-8`, with the lists written to `lists/` and the
   keystore file put in place, and runs `run()` with the same inputs and a `fetch` that serves the same lists. The
   stub tools of §7.2 answer both forms: `keytool -list -v` prints a listing with the `SHA256:` line of the case's
   certificate and `keytool -exportcert -rfc` its PEM block; `apksigner verify --print-certs` prints the DN and digest
   lines and `--print-certs-pem` the same lines plus the PEM block. Bash gets the stub `keytool` folder first on the
   normal `PATH`, because it needs `sed`, `awk` and `grep`; `run()` gets the `env` of §7.2. For each case the harness
   compares the summary file byte for byte, the annotation lines, the "Signed …" and fingerprint lines, and whether
   `signed/` exists. Cases: the success case; each check failure that post-build-signing §7.2 step 6 names (a package
   mismatch, an unlisted key, a misaligned input or output, `apksigner sign` failing, two signers, another signer); a
   certificate whose one CN holds `|`, a backtick and `+`, made with `keytool` under `.agents/`, for which the stub
   prints the DN line and the PEM block that the real `apksigner verify --print-certs-pem` of part 3's build-tools
   prints for an APK signed with that keystore; the release list
   missing, empty and with two lines; each developer variable blank; the secrets check for each blank secret on
   `pull_request` and `push`. Every compared case must be equal. Not compared, because the action does what this
   design specifies where the Bash steps did otherwise: an existing keystore file and a cancellation (§6 items 4 and
   5), a missing tool (§6 items 6 and 7), `keytool` printing no certificate (§6 item 8), a failed list read (§6 item
   9), `aapt2` failing, invalid Base64 and an unexpected exception (§6 item 10), dot-files in `unsigned/` (§6 item
   11), and whitespace that `trim()` and `[[:space:]]` treat differently (§6 item 12). Tool output is not compared,
   because its timing differs (§6 item 13). Also not compared: a certificate with several
   CNs, whose order this spec does not fix.
2. **The reference summary.** One case with `APPLICATION_ID` `app.keltkey`, `VARIANT` `logging`, both developer
   variables set, the stub `fetch` serving `app/signing-certificates/app.keltkey.dev/certificates.txt` and
   `app/signing-certificates/app.keltkey/certificates.txt` of the branch, and the dev keystore's public certificate as
   the stubs' certificate, taken with `apksigner verify --print-certs-pem` from a `keltkey-dev-logging-apk` artifact
   signed with the dev keystore. The log must show "Signing certificate SHA-256 (Play Console format):
   19:DB:C6:2D:88:8A:C7:A2:FE:DD:DF:D7:9B:5E:78:BC:89:79:03:E2:E6:C5:A8:4D:AB:2D:5D:44:7E:07:78:6A", and the summary
   must be byte for byte the expected summary of check 363:

   ```
   ### Signing certificate of app.keltkey.dev-logging.apk
   | | |
   |---|---|
   | Certificate CN | `app.keltkey.dev` |
   | SHA-256 (Play Console format) | `19:DB:C6:2D:88:8A:C7:A2:FE:DD:DF:D7:9B:5E:78:BC:89:79:03:E2:E6:C5:A8:4D:AB:2D:5D:44:7E:07:78:6A` |
   | Signed with | dev keystore |
   | On the list app/signing-certificates/app.keltkey.dev/certificates.txt | yes |
   | Release list | empty: release builds show the stub until the Play app signing fingerprints are added (TECHNICAL.md, *Release procedure*) |
   | Developer variables | both set |
   ```

   The certificate is public; it stays under `.agents/` all the same.
3. **The real tools.** One run of the action with `aapt2`, `zipalign` and `apksigner` of
   `/projects/sandbox/.android-sdk/build-tools/37.0.0` and the local `keytool` instead of the stubs: a throwaway
   PKCS12 keystore made with `keytool -genkeypair` under `.agents/`, a minimal APK of the package `x.y.dev` made with
   `aapt2 link` (a manifest with `minSdkVersion` 28, the `android.jar` of `platforms;android-37.1`) and aligned with
   `zipalign -P 16 -f 4`, and a stub `fetch` whose dev list holds the keystore's fingerprint. The run must sign, write
   the summary with the keystore's CN, and log the fingerprint that `keytool -list -v` prints on its `SHA256:` line.
   The keystore is deleted afterwards.

## 8. Documentation (M10, T12)

### 8.1 `TECHNICAL.md`

- In *Dev and release builds*, bullet **CI:** (the one that lists the five jobs of `build-apk.yml`), the sub-bullet of
  `sign` and `sign-nolog` becomes:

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
363. ⬜ **The signing job runs the action** — `sign` downloads, runs `$/.github/actions/sign` and uploads, with no checkout and no `run:` step; its log shows `19:DB:C6:2D:88:8A:C7:A2:FE:DD:DF:D7:9B:5E:78:BC:89:79:03:E2:E6:C5:A8:4D:AB:2D:5D:44:7E:07:78:6A` and its annotations' levels and messages equal those of the run before the change; its summary, compared by the maintainer, is exactly the expected summary of check 363 in the spec's device-test.md; `keltkey-dev-logging-apk` has exactly that signer and is aligned; the post step logs "Dev keystore removed, if there was one.". *Not run yet.*
364. ⬜ **The action without logging** — a `workflow_dispatch` with *LOGGING* `off`: `sign-nolog` does the same for `keltkey-dev-nolog-apk` (its summary also compared by the maintainer), and `combine` passes. *Not run yet.*
365. ⬜ **The action's tests in CI** — the job `sign-action` of `tests` prints the Node.js version and passes every test. *Not run yet.*
366. ⬜ **A pull request without the dev key** — on the first Dependabot pull request after the merge, `sign` is skipped or downloads, gives the notice "This pull request run has no dev key …", uploads nothing and logs "Dev keystore removed, if there was one.". *Not run yet (after the merge).*
```

In the *Summary* paragraph, after "and 353–362 (post-build signing, not run yet; 353–356 on GitHub before the merge,
357–361 by the maintainer, 362 after the merge)", insert "and 363–366 (the signing action, not run yet; 363–365 on
GitHub before the merge, 366 after the merge)".

### 8.3 Comments

The comment of §3.1 and the header of `action.yml` (§4.1). `sign.mjs` starts with a comment that names this spec,
M1–M3, M11 and M14, and says that it is the main step and that `post.mjs` is the post step; each phase has a one-line
comment citing the post-build-signing decision it implements (M15, M16, T15). `call` has a comment that a tool which
cannot be started is missing (M11); the entry guard has a comment that it lets the tests import the module.
`post.mjs` starts with a comment that names this spec and M6 and says that it only removes the keystore. Comments
describe the code as it is; they name no earlier version of it.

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
  printed raw by the action too.
- The keystore file has mode `0600`, and the post step removes it whenever the main step ran, also on failure and
  cancellation. The flag `wx` makes the step create the file itself, so it never writes the keystore into a file
  that already existed with other permissions (§4.7). The post step is its own file, which loads no code of the
  signing module (§4.2).
- `keytool`, which gets the keystore password, is found on the job's `PATH`, as `command -v` found it before. That
  `PATH` comes from the runner image; the job's only earlier step is the SHA-pinned `actions/download-artifact`. The
  build tools are called by absolute path.

## 10. Facts to verify first (T13)

| # | Fact | How | If it does not hold |
|---|---|---|---|
| F1 | `uses: $/.github/actions/sign` resolves on GitHub-hosted runners (2.338.2 in the reference run) for `push`, `pull_request` and `workflow_dispatch` runs of this private repository, with `permissions: contents: read` and no checkout. | the pull request's first run (check 363) and check 364 | stop and ask the maintainer |
| F2 | The runner passes the inputs as `INPUT_‹NAME›` with the name upper-cased and the value unchanged. | check 363: no "Missing repository secrets" and a successful signing | adjust the names the action reads (T1); if the values are changed, stop and ask |
| F3 | The runner starts `post.mjs` as the post step after the main step, also after a failure (`post-if: always()`), and shows it in the job log. | check 363: "Dev keystore removed, if there was one." in the post step | stop and ask the maintainer |
| F4 | `fetch` with the raw media type and the job token reads `certificates.txt` at `GITHUB_SHA`, also at a pull request's merge commit, and answers `404` for the missing folder. | check 363 ("Read …" twice); the `404` path by §7.2 | stop and ask the maintainer |
| F5 | The runner image has `node` on `PATH` (image 20261122: Node.js 24.22.3), and `node --test` runs the file in the job `sign-action` of `tests.yml`. | check 365 | stop and ask the maintainer (`actions/setup-node` is out of scope) |
| F6 | `bash`, the `C.UTF-8` locale, at least one `awk`, `keytool` and build-tools 37.0.0 with `platforms;android-37.1` are available locally for §7.4. | the differential check | run §7.4 where they are, and report which `awk` and locale it used |
| F7 | `main: sign.mjs` and `post: post.mjs` start as ES modules on `node24`: the runner starts `node ‹file›`, and Node.js picks ESM by the `.mjs` extension without a `package.json`, so both files can `import`. | check 363: the main step's log lines and the post step's "Dev keystore removed, if there was one." | stop and ask the maintainer (the fallback, a CommonJS module, would change R1.1 and the tests' `import`) |
| F8 | `keytool` is on `PATH` in the signing jobs, which run no `actions/setup-java` (the runner image's JDK). | checks 363 and 364: no "keytool is missing on this runner image (not on PATH)." and a successful signing | stop and report to the maintainer; add no fallback (M11) |
| F9 | `keytool -exportcert -rfc … -storepass:env …` prints one PEM block on stdout; `apksigner verify --print-certs-pem` of build-tools 37.0.0 prints the `--print-certs` lines and one PEM block per signer on stdout; `fingerprint256` equals keytool's `SHA256:` line; `toLegacyObject().subject` gives unescaped values, an array for a repeated CN and no `CN` for a DN without CN. | checked locally with build-tools 37.0.0, keytool 25 and Node.js 22 on a throwaway key and an APK made with `aapt2 link`; §7.1 tests the `X509Certificate` part on every run; check 363 on the runner | stop and ask the maintainer |

## 11. Manual checks

Checks 363–366 of [device-test.md](device-test.md). The implementer runs 363 and 365 on this change's pull request and
364 as one manual run on its branch, comparing the job logs, the annotations and the artifacts with the reference run
through the API; the maintainer compares the job summaries of 363 and 364 on the run pages, because the REST API
returns no job summary. 366 waits for the first Dependabot pull request after the merge.
