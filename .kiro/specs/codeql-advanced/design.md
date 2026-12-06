# KeltKey — Design: CodeQL code scanning with the advanced setup

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [workflow rules](../../steering/keltkey-workflows.md) · [docs rules](../../steering/keltkey-docs.md) · [dependency verification design](../dependency-verification/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M15**, its technical decisions **T1–T10**. Decisions
of earlier specs are always qualified with their spec folder name. In `codeql.yml`, the first citation of this spec
is qualified (`codeql-advanced M1`), and so is any citation of this spec that follows a citation of another spec in
the same comment; every other bare M‹n› or T‹n› there is this spec's.

## 0. Decision log (authority)

### Maintainer decisions

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MUST | **A workflow `.github/workflows/codeql.yml` analyses `actions`, `python` and `java-kotlin`** with `github/codeql-action` (`init` and `analyze`), every action pinned to a full commit SHA, as everywhere in this repository. | — |
| M2 | MUST | **`actions` and `python` use build mode `none`; `java-kotlin` uses build mode `manual`** and runs the repository's normal key-less dev build with strict dependency verification. Java and the Android SDK are set up the same way as in the job `build` of `build-apk.yml`. | — |
| M3 | MUST NOT | **Relax or bypass dependency verification for CodeQL:** no `--dependency-verification` option and no `org.gradle.dependency.verification` property anywhere. | — |
| M4 | MUST NOT | **Use secrets, or variables that hold keys;** no `APPLICATION_ID`: the build is key-less. | — |
| M5 | MUST | **Triggers:** push to `main`, `pull_request`, a weekly schedule, `workflow_dispatch`. | — |
| M6 | MUST NOT | **`pull_request_target`.** | — |
| M7 | MUST | **`permissions: {}` at workflow level;** each job gets only what it needs: `contents: read`, `security-events: write`, and `actions: read` only if needed. | — |
| M8 | MUST NOT | **`${{ }}` inside `run:`.** | — |
| M9 | MUST | **An inline script of more than 5 lines lives in `.github/workflows/codeql/‹script›`.** | — |
| M10 | MUST | **This spec folder** with its four files, as keltkey-specs.md prescribes, with decision strengths. | — |
| M11 | MAY | **This spec cites the merged spec `dependency-verification`.** | — |
| M12 | MUST NOT | **Edit a merged spec.** | — |
| M13 | MUST | **Documentation:** `TECHNICAL.md`'s CI text describes the CodeQL workflow and why the repository uses the advanced setup (the default setup's autobuild turns dependency verification off), and says that the default setup stays off; `TESTS.md` gets new checks for the CodeQL runs. | — |
| M14 | MUST NOT | **Downgrade Kotlin or change the build when CodeQL cannot extract Kotlin 2.4.21.** | — |
| M15 | MUST | **Report such a failure with the exact log lines and wait for the maintainer's decision;** the same holds for any other point this spec leaves undecided. | — |

### Technical decisions

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **Two jobs:** `analyze`, a matrix over `actions` and `python` with build mode `none`, and `analyze-java-kotlin`, which sets up the build. Display names `Analyze (actions)`, `Analyze (python)` and `Analyze (java-kotlin)`. | — | §2, §3 |
| T2 | **`github/codeql-action` v4.39.5 at `915412ff23e8b7659517e607487dbeae018f2934`** for `init` and `analyze`. Each `init` sets `tools: linked`, so the run uses the CodeQL bundle 2.27.6 of `defaults.json` at this commit, and the CodeQL version changes only with the pinned SHA. No `queries`, no `config`: the default query suite. No `dependency-caching`. Each `analyze` sets `category: /language:‹language›`. | — | §2.2 |
| T3 | **The `java-kotlin` steps** are, in this order: checkout, `setup-java`, `setup-android`, *Install Android platform and build tools*, `setup-gradle`, `init`, *Prepare the debug keystore*, *Build the dev build*, `analyze`. `init` comes before the first Gradle call, so that every JVM the build starts runs under CodeQL's tracer. | — | §3 |
| T4 | **The build** is `./gradlew --no-daemon prepareDebugKeystore`, then `./gradlew --no-daemon assembleDev` with `LOGGING: "on"`, without `PR_NUMBER`, `PR_HEAD_SHA` and the developer variables. | — | §3.2 |
| T5 | **Schedule `17 4 * * 3`** (Wednesdays, 04:17 UTC). `push` only on `main`; `pull_request` and `workflow_dispatch` without filters and without inputs. Concurrency group `codeql-${{ github.ref }}` with `cancel-in-progress: true`. | — | §2.1 |
| T6 | **Each job has `contents: read` and `security-events: write`**, and nothing else: `actions: read` is needed only in private repositories. If a run fails for lack of it, that job gets `actions: read` (M7, §7). | — | §2.1, §7 |
| T7 | **`timeout-minutes`:** 15 for `analyze`, 60 for `analyze-java-kotlin`; `fail-fast: false` for the matrix. | — | §2, §3 |
| T8 | **No script:** every `run:` is one line, so the folder `.github/workflows/codeql/` is not created and `tests.yml` does not change. | — | §2 |
| T9 | **Documentation** as §6. | — | §6 |
| T10 | **Where the checks read their evidence:** the code scanning API first, where the token may read it; the job logs for the uploads, the builds and the Kotlin counts; otherwise *Security › Code scanning*, read by the maintainer. | — | §8.2 |

## 1. Overview

```
.github/workflows/codeql.yml
  analyze               (matrix: actions, python)   checkout → init (none) → analyze
  analyze-java-kotlin                                checkout → setup-java 25 → setup-android → sdkmanager
                                                     → setup-gradle (basic) → init (manual)
                                                     → gradlew prepareDebugKeystore → gradlew assembleDev
                                                     → analyze
```

The workflow is new; no other workflow changes. The `java-kotlin` job builds the key-less dev build with logging
that `build` of `build-apk.yml` builds, without the pull request number, and without unit tests and lint. The strict mode is not
a property of the workflow: the root `settings.gradle.kts` reads the mode Gradle runs with and fails the build unless
it is strict (dependency-verification M21, T18), and `gradle.properties` sets `strict`. The workflow sets no
verification option, so both Gradle calls run strictly, and a build that is not strict cannot succeed.

**Technology:** GitHub Actions YAML only. Actions: `actions/checkout`, `actions/setup-java`,
`android-actions/setup-android` and `gradle/actions/setup-gradle` at the SHAs of `build-apk.yml`; `github/codeql-action`
at the SHA of T2. Runner `ubuntu-latest`. No new script, no new dependency of the build.

**Why the advanced setup.** The default setup's run of 2026-12-05 (run 47578313975, job *Analyze (java-kotlin)*) ran
the autobuild as `./gradlew --no-daemon --init-script ".../setup-proxy.gradle" -S
-Dorg.gradle.dependency.verification=off -Dorg.gradle.warning.mode=none --init-script ".../init.gradle"
-Dorg.gradle.java.home=/usr/lib/jvm/temurin-17-jdk-amd64 clean`, and `settings.gradle.kts` refused it with
"Dependency verification must be strict (dependency-verification M1), but this build runs with
--dependency-verification=off. …". The default setup has no option to drop that property. Its *Analyze (actions)*
and *Analyze (python)* passed.

## 2. The workflow file

### 2.1 Header, triggers, permissions

```yaml
name: codeql

# CodeQL code scanning, advanced setup (codeql-advanced M1). The default setup stays off: its autobuild runs Gradle
# with dependency verification off, which settings.gradle.kts refuses (dependency-verification M21). No secret, no
# variable (codeql-advanced M4). Not a required check.
on:
  push:
    branches: [main]
  # Never pull_request_target (signed-build-policy M12; codeql-advanced M6).
  pull_request:
  schedule:
    - cron: "17 4 * * 3"   # Wednesdays, 04:17 UTC (T5)
  workflow_dispatch:

# Each job sets its own permissions (M7).
permissions: {}

concurrency:
  group: codeql-${{ github.ref }}
  cancel-in-progress: true
```

The schedule analyses `main` once a week also when nothing was pushed, so new CodeQL queries reach the code; it
avoids the minute of `update-pinned-lists.yml` (Mondays, 05:23 UTC). A newer run for the same ref cancels the older
one, as in `build-apk.yml`; the newer analysis replaces the older one in code scanning anyway.

Each job has `permissions: { contents: read, security-events: write }` (T6): `contents: read` for the checkout,
`security-events: write` for the upload. GitHub's CodeQL starter workflow marks `actions: read` as "only required for
workflows in private repositories" and `packages: read` as needed only for private CodeQL packs; the repository is
public and uses no packs.

### 2.2 The job `analyze` (T1, T2, T7)

```yaml
  analyze:
    name: Analyze (${{ matrix.language }})
    runs-on: ubuntu-latest
    timeout-minutes: 15
    permissions:
      contents: read
      security-events: write
    strategy:
      fail-fast: false
      matrix:
        language: [actions, python]
    steps:
      - uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7
        with:
          persist-credentials: false

      - uses: github/codeql-action/init@915412ff23e8b7659517e607487dbeae018f2934 # v4
        with:
          tools: linked   # the CodeQL bundle of this commit (T2)
          languages: ${{ matrix.language }}
          build-mode: none

      - uses: github/codeql-action/analyze@915412ff23e8b7659517e607487dbeae018f2934 # v4
        with:
          category: /language:${{ matrix.language }}
```

The commit `915412ff23e8b7659517e607487dbeae018f2934` is the tag `v4.39.5` and, on 2026-12-05, also `v4`; its
`src/defaults.json` names `codeql-bundle-v2.27.6`, the version the default setup's run used. With `tools: linked`,
`init` uses that bundle (`setup-codeql.ts` takes `defaults.cliVersion` and logs "'tools: linked' was requested, so
using CodeQL version 2.27.6, the version shipped with the Action."). Without the input, GitHub's feature flags
would choose the CLI version on github.com, independently of the pin. So the CodeQL version changes only with the
pinned SHA, which Dependabot's `github-actions` updates move (with the version comment `# v4`, in the style of the
other pins).
`dependency-caching` stays at its default, off: for `java-kotlin`, `setup-gradle` already caches the Gradle user
home (§3.1), and two caches of the same folder would overwrite each other.

`actions` analyses the workflows in `.github/workflows/` and the action `.github/actions/sign/action.yml`; `python`
analyses the repository's `.py` files. Neither needs a build or a tool on the runner.

## 3. The job `analyze-java-kotlin` (M2–M4, T1–T4, T7)

### 3.1 Setup

```yaml
  analyze-java-kotlin:
    name: Analyze (java-kotlin)
    runs-on: ubuntu-latest
    timeout-minutes: 60
    permissions:
      contents: read
      security-events: write
    env:
      BUILD_TOOLS_VERSION: "37.0.0"          # as in build-apk.yml's job build (M2); change both together
    steps:
      - uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7
        with:
          persist-credentials: false

      - uses: actions/setup-java@d1374f8ac74474200d16ef8ecee22c7ae7a51880 # v6
        with:
          distribution: temurin
          java-version: 25

      - uses: android-actions/setup-android@be39fa834029ff78f1a44aa3bb0819b8fc2bd8fd # v4

      - name: Install Android platform and build tools
        run: sdkmanager "platforms;android-37.1" "build-tools;$BUILD_TOOLS_VERSION"

      # basic, as in build-apk.yml: the open-source cache, no proprietary caching library.
      - uses: gradle/actions/setup-gradle@8da46b539cd8fe6ab27ca75128919a18d757604c # v6
        with:
          cache-provider: basic
```

These four steps equal those of `build` (R1.4). The checkout takes the default depth: the job does not compare
commits. `setup-gradle` keeps its defaults otherwise (wrapper validation on; the cache written only on `main`). The
basic cache's key depends only on the build files and the runner's OS and architecture, so on `main` this job,
`build` and `build-nolog` use the same entry. A job that restored it skips the save. When none of them found it, the
first job to save writes it, and the others log setup-gradle's warning "Basic caching failed to save entry …", which
fails nothing. The project does not set `org.gradle.caching`,
so no Gradle build cache exists, and on a fresh checkout every compile task runs and is traced.

CodeQL 2.27.6 supports builds on Java 7 to 26 and Kotlin "1.8.0 to 2.4.2*x*" (CodeQL's
`supported-versions-compilers.rst` at `codeql-cli/v2.27.6`). Its Kotlin extractor list
`java/tools/kotlin-versions.list` ends with `2.4.20`, the highest version not above 2.4.21 (the selection rule that
`pick-kotlin-version.py` also applies). So temurin 25 and Kotlin 2.4.21 are within its range. If a run shows otherwise, M14 and M15 apply.

### 3.2 Init, build, analyze

```yaml
      # Before the first Gradle call: every JVM the build starts gets CodeQL's agent (T3).
      - uses: github/codeql-action/init@915412ff23e8b7659517e607487dbeae018f2934 # v4
        with:
          tools: linked   # the CodeQL bundle of this commit (T2)
          languages: java-kotlin
          build-mode: manual

      # Key-less (M4; fork-ready-builds M11): the build takes its app id from the debug keystore this creates.
      - name: Prepare the debug keystore
        run: ./gradlew --no-daemon prepareDebugKeystore

      # The key-less dev build with logging, strictly verified: no verification option anywhere (M2, M3).
      - name: Build the dev build
        env:
          LOGGING: "on"
        run: ./gradlew --no-daemon assembleDev

      - uses: github/codeql-action/analyze@915412ff23e8b7659517e607487dbeae018f2934 # v4
        with:
          category: /language:java-kotlin
```

**Tracing.** The bundle's `java/tools/tracing-config.lua` injects `-javaagent:‹codeql-java-agent.jar›` into every
process that boots a JVM while tracing is on. That covers Gradle's single-use daemon (`--no-daemon` with the
project's `org.gradle.jvmargs` forks one), the Kotlin compiler daemon it starts, and KSP's generated sources, which
the same compiler compiles. `init` therefore precedes both Gradle calls: a Kotlin daemon started before `init` would
outlive its Gradle call untraced and compile the app without extraction. The setup steps before `init` start no
Gradle and no Kotlin compiler. The first call also compiles `buildSrc`, which is extracted with the app.

**The build (T4).** It is the key-less build that `build` runs when `APPLICATION_ID` is empty: first
`prepareDebugKeystore`, because a key-less build without the debug keystore stops after creating it
(fork-ready-builds M11), then `assembleDev` with `LOGGING: "on"`, as `build` sets it. It compiles the code that
ships in the dev APK, and `buildSrc`. Unit tests and lint are left out: they add no shipped code and only lengthen
the traced build. `PR_NUMBER` and `PR_HEAD_SHA` are not passed: they only change names, the key-less app
id and app name (`localhost.keltkey.pr‹n›.k‹khash7›`) and the build id. This job uploads no APK. Without them, the
build id is `‹GITHUB_REPOSITORY›@‹GITHUB_SHA›` on every event. `GITHUB_SHA` and `GITHUB_REPOSITORY` come from the runner's default environment, not from `${{ }}`.

**Strict verification (M3).** No step sets a verification option, `GRADLE_OPTS` or `JAVA_OPTS`, and no step writes a
`gradle.properties`. CodeQL's `init` in build mode `manual` passes no Gradle option; only the autobuild adds
`-Dorg.gradle.dependency.verification=off`, and this job does not use the autobuild. If anything still set another
mode, the settings check would fail the build with its message. A successful *Build the dev build* is the evidence
that both calls ran strictly.

## 4. Edge cases

- **A Dependabot Gradle pull request** whose new artifacts have no checksums fails *Prepare the debug keystore* or
  *Build the dev build* with "Dependency verification failed …" before any new artifact is used; the job fails,
  which blocks nothing because it is not required. Its deps-verify pull request, with the checksums, passes. The same
  strictness keeps unverified build code out of this job, whose token has `security-events: write`.
- **A pull request from a fork** gets a read-only token and no secrets, as every `pull_request` run from a fork; the
  workflow references no secret, so nothing differs. Whether GitHub accepts its upload is GitHub's rule; a refused
  upload fails only this non-required check.
- **The default setup turned on again:** GitHub refuses uploads from a workflow while the default setup is on, and
  `analyze` fails with code scanning's message. TECHNICAL.md says the default setup stays off.
- **A newer Kotlin than the bundle supports:** the extractor skips the Kotlin files, `analyze` may still pass with
  the Java files alone (such as the generated `BuildConfig.java`), and the log reports fewer scanned Kotlin files
  than `app/src/main/` holds, down to "0 out of ‹m› Kotlin files". The action logs these counts only for runs on
  `main` (on a pull request it skips file coverage), so check 389 catches it for this change, on the merge's push
  run; afterwards the tool status page shows it. M14 and M15 apply.
- **Cancellation:** a newer run for the same ref cancels the older one; the cancelled job uploads nothing. On
  `main`, the push, schedule and `workflow_dispatch` runs share one group, so a manual run started while a push run
  is in progress cancels the push run. Checks 389–391 run in an order that avoids this.
- **The default setup's analyses on `main`.** The default setup's run of 2026-12-05 uploaded to `refs/heads/main`
  under the analysis key `dynamic/github-code-scanning/codeql:analyze`: `/language:actions`, `/language:python` and
  a failed upload for Java/Kotlin. The uploads of `codeql.yml` form other configurations. On the pull request,
  GitHub's code-scanning check run *CodeQL* may report the default setup's configurations as missing, or list alerts
  as new; it is not a required check (check 388). After the merge, the default setup's configurations stay on the
  tool status page until the maintainer deletes them there (check 389). Deleting them is a repository action outside
  this change. None of this affects the jobs of `codeql.yml`.
- **A pull request that changes only documents** runs all three jobs; there is no path filter, so every pull
  request has an analysis to compare with `main`.

## 5. Inputs and invariants

The workflow takes no `workflow_dispatch` input and uses no event value in a step: the only `${{ }}` expressions are
`github.ref` in the concurrency group and `matrix.language` in `name:`, `languages:` and `category:`, none in a
`run:` (M8). Untrusted input is the code of a pull request, which runs in the build with a token that has
`contents: read` and `security-events: write` and with no secret; Gradle resolves only artifacts whose checksums are in
the committed `gradle/verification-metadata.xml`.

| Invariant | Owner | Why there |
|---|---|---|
| Dependency verification is strict in every Gradle call | `settings.gradle.kts` (dependency-verification M21, T18), unchanged | It covers every way of setting the mode; the workflow only has to set none, which §8.1 checks |
| No secret, no variable, no `APPLICATION_ID` | the workflow text | Nothing else can pass them to the jobs; §8.1 checks it |
| Each job only `contents: read` and `security-events: write` | the workflow's `permissions` | The top-level `permissions: {}` grants nothing else |
| Actions pinned to full SHAs | the workflow text; Dependabot keeps the pins current | §8.1 checks it |

## 6. Documentation (M13, T9)

### 6.1 `TECHNICAL.md`

- *Dev and release builds*, bullet **CI:**, a new paragraph after the one that starts "Caching and the Gradle
  daemon:":

  "Code scanning: the workflow `codeql.yml` runs GitHub's CodeQL (`github/codeql-action`, pinned like every action;
  with `tools: linked`, the CodeQL version is the bundle of the pinned commit) on pushes to `main`, on every pull request, every Wednesday
  at 04:17 UTC and on manual runs, and uploads three analyses to *Security › Code scanning*: `/language:actions` (the
  workflows and `.github/actions/sign`), `/language:python` (the Python scripts), both without a build, and
  `/language:java-kotlin`. For that one, the job *Analyze (java-kotlin)* sets up Java, the Android SDK and Gradle as
  `build` does, starts CodeQL's tracing and runs the key-less dev build with logging, `./gradlew --no-daemon
  prepareDebugKeystore` and then `./gradlew --no-daemon assembleDev`, without unit tests and lint; CodeQL extracts
  the Kotlin and Java files that build compiles, `buildSrc` included. The build runs with strict dependency
  verification like every other build: the workflow sets no verification option, and the check in
  `settings.gradle.kts` fails any other mode. This is why the repository uses this workflow (GitHub's *advanced
  setup*) instead of the default setup: the default setup's autobuild runs Gradle with
  `-Dorg.gradle.dependency.verification=off`, which `settings.gradle.kts` refuses. The default setup (*Settings ›
  Code security › Code scanning › CodeQL analysis*) stays off; while it is on, GitHub refuses this workflow's
  uploads. The jobs have `contents: read` and `security-events: write` and no secret or variable. They are not
  required checks; a Dependabot Gradle pull request without checksums fails *Analyze (java-kotlin)* like `build`.
  Alerts are triaged in *Security › Code scanning*; the tool status page there shows how many Kotlin files each run
  scanned (spec `codeql-advanced`)."
- *Specs* table, after the row of `verification-in-build-apk`:
  `| — | Code scanning with CodeQL, advanced setup | `codeql-advanced` |`.

### 6.2 `TESTS.md`

- Checks 385–391 after 384, with ⬜ and the short forms of [device-test.md](device-test.md), until they are run;
  then with their results and, for 388, the alert counts. The short forms keep the order of the runs on `main`: 390
  is started only after the push run of 389 has finished, and 391 is the first scheduled run that a newer run did
  not cancel.
- In the *Summary* paragraph, after the insertion for 376–384, "and 385–391 (CodeQL code scanning, not run yet;
  385–388 on GitHub before the merge, 389–391 after it)", updated when the checks are run.

`README.md`, `FORKING.md` and `ROADMAP.md` do not change.

## 7. Error handling

Every failure below fails its step and job, is logged by the failing tool in the job log (an `::error::` annotation
where the action writes one), and is recovered by fixing the cause and re-running the job. None is retried
automatically, and none affects `build` or `tests`.

| Operation | Failure | Kind | What the run shows |
|---|---|---|---|
| checkout, `setup-java`, `setup-android`, `sdkmanager` | network or download error | fatal for the job; transient | the action's or `sdkmanager`'s message |
| `setup-gradle` | wrapper validation fails | fatal | the action names the unknown wrapper checksum |
| `init` | bundle download or language resolution fails | fatal | the action's error |
| *Prepare the debug keystore*, *Build the dev build* | missing or wrong checksum | fatal | "Dependency verification failed …" and the report path |
| the same | verification mode not strict | fatal | the message of `settings.gradle.kts` (§1) |
| the same | compile error, invalid `LOGGING` | fatal | Gradle's message, `BUILD FAILED` |
| `analyze` | no Java or Kotlin file extracted at all | fatal | CodeQL's error that the database holds no source code |
| `analyze` | Kotlin not or only partly extracted | not a job failure | a line starting "CodeQL scanned" whose pair directly before "Kotlin files" ("‹n› out of ‹m› Kotlin files") has ‹n› below the number of `.kt` files under `app/src/main/` (logged on `main` only), or an extractor warning or error that the Kotlin version is unsupported; check 389 or 386 fails and M14 and M15 apply |
| `init`, `analyze` | "Resource not accessible by integration" on a call to the Actions API | fatal | the action's error; the fix is `actions: read` for that job (M7), with T6, R3.2 and the expected permissions of §8.1 updated to match |
| `analyze` (upload) | default setup on, upload refused, processing failed | fatal | code scanning's message; `analyze` waits for processing, so a rejected SARIF fails the step |
| any job | `timeout-minutes` reached | fatal | GitHub's message that the job exceeded its maximum execution time |
| any job | cancelled by a newer run of the same ref | cancelled | the run is marked cancelled; nothing uploaded |

## 8. Testing

There is no script, so there is no unit test and `tests.yml` gets no job. The workflow is checked statically before
the push and by its runs on GitHub.

### 8.1 Local

- `actionlint .github/workflows/codeql.yml` (actionlint 1.7.7 or later) reports nothing. A binary is under
  `.agents/tasks/keltkey-android-post-build-signing/scratch/actionlint`; otherwise a release of
  `rhysd/actionlint` checked against its published checksum, kept under `.agents/`.
- A Python check with `yaml.safe_load` on the workflow (`on` is read as `True` in YAML 1.1): every `uses:` matches
  `@[0-9a-f]{40}`; every `github/codeql-action/init` step has `tools: linked`; no step's `run` contains `${{`; every
  `run` has at most 5 lines; the top-level `permissions` is `{}`; each job's `permissions` equals `{contents: read,
  security-events: write}`; each job has `timeout-minutes`; the triggers are exactly `push` (branches `[main]`),
  `pull_request`, `schedule` and `workflow_dispatch`. The same check searches the parsed document, which holds keys
  and values but no comments, for forbidden text, including the short option `-F` and the index forms `secrets[…]`
  and `vars[…]`, and checks on the raw file that every `uses:` line ends in its SHA and version comment (R1.5):

  ```python
  import json, re, yaml
  wf = yaml.safe_load(open(".github/workflows/codeql.yml"))
  text = json.dumps(wf)
  bad = re.findall(r"\bsecrets\b|\bvars\b|APPLICATION_ID|DEVELOPER_|dependency-verification|dependency\.verification|"
                   r"pull_request_target|GRADLE_OPTS|JAVA_OPTS|(?<!\S)-F(?!\S)", text)
  assert not bad, bad
  raw = open(".github/workflows/codeql.yml").read().splitlines()
  uses = [l for l in raw if re.match(r"\s*-?\s*uses:", l)]
  assert uses and all(re.search(r"@[0-9a-f]{40} # v\d+$", l) for l in uses), uses
  ```

  The comments of §2 and §3 name `dependency-verification` and `pull_request_target`, so the search for forbidden
  text runs on the parsed document, not on the raw file. PyYAML is not installed in the sandbox: install it with `pip3 install --target
  .agents/tasks/codeql-advanced/pylib pyyaml`, then run the check with
  `PYTHONPATH=.agents/tasks/codeql-advanced/pylib`.
- The four setup steps of `analyze-java-kotlin` are equal to those of `build` in `build-apk.yml` as parsed YAML
  (keys and values; comments aside) (R1.4).
- Optional, before the push: the key-less build of §3.2 with the sandbox environment of `keltkey-build-env.md`
  passes (`./gradlew --no-daemon prepareDebugKeystore`, then `LOGGING=on ./gradlew --no-daemon assembleDev`).

### 8.2 On GitHub (T10)

Checks 385–391 of [device-test.md](device-test.md), read through `gh api` (`…/actions/runs`, `…/actions/jobs/‹id›/logs`,
`…/commits/‹sha›/check-runs`). The code scanning endpoints (`…/code-scanning/analyses`, `…/code-scanning/alerts`)
are tried first; on 2026-12-05 the sandbox token got HTTP 403 from both. Where they are refused, the implementer
records the refusal, takes the upload evidence from the `analyze` step's log, and asks the maintainer to read the
analyses and the alert counts in *Security › Code scanning*.
