# Requirements: CodeQL code scanning with the advanced setup

Related: [design](design.md) ("M*n*", "T*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [workflow rules](../../steering/keltkey-workflows.md) · [docs rules](../../steering/keltkey-docs.md) · [dependency verification design](../dependency-verification/design.md)

## Introduction

KeltKey's repository is public, and GitHub's code scanning with CodeQL is to analyse its GitHub Actions workflows, its
Python scripts and its Java/Kotlin code. GitHub's default setup cannot analyse the Java/Kotlin code: its autobuild
runs Gradle with `-Dorg.gradle.dependency.verification=off`, and the root `settings.gradle.kts` fails every build
whose dependency verification is not strict (dependency-verification M1, M21, T18). The maintainer has turned the
default setup off.

After this change, a workflow of the repository, `.github/workflows/codeql.yml`, runs CodeQL itself (GitHub's
*advanced setup*). It analyses `actions` and `python` without a build, and `java-kotlin` while it runs the key-less
dev build with strict dependency verification, set up like the job `build` of `build-apk.yml`. Each analysis is
uploaded to *Security › Code scanning* under its own category. The CodeQL jobs are not required checks; the required
checks stay `build` and `tests`.

The maintainer's decisions are recorded in the [design's decision log](design.md#0-decision-log-authority), which is
the authority.

## Glossary

- **The workflow:** `.github/workflows/codeql.yml`.
- **CodeQL action:** `github/codeql-action`, its sub-actions `init` and `analyze`.
- **Analysis:** one upload of CodeQL results for one category: `/language:actions`, `/language:python` or
  `/language:java-kotlin`.
- **Default setup:** GitHub's code scanning configuration without a workflow file (*Settings › Code security › Code
  scanning › CodeQL analysis*), now off.
- **Verification option:** the command-line option `--dependency-verification` (also `-F`) and the property
  `org.gradle.dependency.verification`, wherever it is set (command line, `GRADLE_OPTS`, `JAVA_OPTS`, a
  `gradle.properties`).
- **Key-less build:** a dev build without `APPLICATION_ID`, signed by Gradle with the runner's default debug key
  (fork-ready-builds M11).

## Requirements

### Requirement 1: The three analyses (M1, M2)

1. The workflow SHALL analyse the languages `actions`, `python` and `java-kotlin` with the CodeQL action's `init` and
   `analyze`, and SHALL upload each result as one analysis with the category `/language:‹language›`.
2. `actions` and `python` SHALL use build mode `none`.
3. `java-kotlin` SHALL use build mode `manual` and SHALL build with the repository's key-less dev build, under CodeQL's
   tracing, so that CodeQL extracts the Kotlin files the build compiles.
4. The `java-kotlin` job SHALL set up Java and the Android SDK the same way as the job `build` of `build-apk.yml`: the
   same actions at the same SHAs with the same inputs, and the same `sdkmanager` packages.
5. Every `uses:` of the workflow SHALL name an action pinned to a full 40-character commit SHA, with a version comment.

### Requirement 2: Strict dependency verification and no keys (M3, M4)

1. No part of the workflow SHALL set a verification option, in a command, an `env:` block or a file the workflow
   writes. Every Gradle call SHALL therefore run with strict verification, which `settings.gradle.kts` enforces.
2. The workflow SHALL reference no `secrets.*` and no `vars.*`, and SHALL NOT set `APPLICATION_ID`, `DEVELOPER_NAME`
   or `DEVELOPER_EMAIL`.
3. A build that cannot pass strict verification (for example a Dependabot pull request whose new dependencies have no
   checksums yet) SHALL fail the `java-kotlin` job. The job SHALL NOT retry such a build in any other mode.

### Requirement 3: Triggers, permissions and steps (M5–M9)

1. The workflow SHALL run on a push to `main`, on every `pull_request`, once a week on a schedule, and on
   `workflow_dispatch`. It SHALL NOT use `pull_request_target`.
2. The workflow SHALL set `permissions: {}` at the top. Each job SHALL have exactly `contents: read` and
   `security-events: write`, plus `actions: read` only in a job whose run shows that it needs it (M7, design §7).
3. No `run:` value SHALL contain `${{`.
4. Every inline script SHALL have at most 5 lines; a longer one SHALL live in `.github/workflows/codeql/‹script›`.
5. Each job SHALL have a `timeout-minutes`.

### Requirement 4: Failure behaviour

1. A failure in any step of a job SHALL fail that job, and the job's log SHALL show the failing step's own message.
2. A failure of one language's analysis SHALL NOT cancel the analysis of another language.
3. If CodeQL does not extract the project's Kotlin files (for example because it does not support Kotlin 2.4.21), the
   implementer SHALL NOT downgrade Kotlin or change the build. They SHALL report the exact log lines to the maintainer
   and wait for a decision (M14, M15).

### Requirement 5: Spec and documentation (M10–M13)

1. This spec folder SHALL hold `requirements.md`, `design.md`, `tasks.md` and `device-test.md`. No other spec under
   `.kiro/specs/` SHALL change.
2. `TECHNICAL.md` SHALL describe the workflow in the *CI* text of *Dev and release builds*: what it analyses and
   when, how the `java-kotlin` job builds, why the repository uses the advanced setup (the default setup's autobuild
   turns dependency verification off, which `settings.gradle.kts` refuses), that the default setup stays off, and
   that the CodeQL jobs are not required checks. Its *Specs* table SHALL get one row for this spec (design §6.1).
3. `TESTS.md` and `device-test.md` SHALL hold checks 385–391 for the CodeQL runs (design §6.2).
4. Apart from this spec folder, `codeql.yml`, `TECHNICAL.md` and `TESTS.md`, no file SHALL change.

## Acceptance criteria

1. `actionlint .github/workflows/codeql.yml` reports nothing (design §8.1).
2. The static checks of design §8.1 pass: every `uses:` line of the workflow ends in `@`, 40 hexadecimal digits and
   its version comment (`# v‹n›`); no `run:` value contains `${{`; the workflow's parsed YAML (keys and values,
   without comments) contains none of the words `secrets` and `vars` (which covers `secrets.…`, `secrets[…]`,
   `vars.…` and `vars[…]`), `APPLICATION_ID`, `DEVELOPER_`, `dependency-verification`, `dependency.verification`,
   `pull_request_target`, `GRADLE_OPTS`, `JAVA_OPTS`, or the option `-F`; the top-level `permissions` is `{}` and
   each job's permissions are those of R3.2.
3. The setup steps of the `java-kotlin` job (`actions/setup-java`, `android-actions/setup-android`, the `sdkmanager`
   line, `gradle/actions/setup-gradle`) equal those of `build-apk.yml`'s job `build`, SHAs and inputs included.
4. On the pull request, the workflow's three jobs succeed, and each analyze step reports a successful upload for its
   category (check 385).
5. On the pull request, the `java-kotlin` job's log shows both Gradle calls without a verification option,
   `BUILD SUCCESSFUL` for both, the task `:app:compileDevKotlin` under CodeQL's tracing, and the `analyze` step's
   finalized database, queries and upload. No log line that check 386's search matches carries one of the warning
   or error markers that check 386 lists, or says that the Kotlin version is unsupported (check 386).
6. On the pull request, `build` of `build-apk.yml` and `tests` of `tests.yml` succeed (check 387).
7. The alerts that the pull request's analyses raised are recorded, counted by severity per category, and are not
   fixed in this change; the conclusion of GitHub's code-scanning check run *CodeQL* on the pull request is recorded,
   and so is any warning about configurations missing on the pull request (check 388).
8. After the merge, the merge's push run on `main` succeeds with three analyses, and its `java-kotlin` job logs a
   line starting "CodeQL scanned" in which the pair directly before "Kotlin files" ("‹n› out of ‹m› Kotlin files")
   has ‹n› at least the number of `.kt` files under `app/src/main/` at the commit the run built (the run's
   `GITHUB_SHA`); on a pull request CodeQL logs no file counts. Then a `workflow_dispatch` run on `main`, started
   after the push run has finished, succeeds with three analyses (checks 389, 390).
9. `git diff main --stat` lists only `.github/workflows/codeql.yml`, `TECHNICAL.md`, `TESTS.md` and the files of
   `.kiro/specs/codeql-advanced/`.

## Out of scope

- Fixing or dismissing any alert CodeQL raises.
- The `javascript-typescript` analysis (the signing action `.github/actions/sign`), other query suites, custom
  queries and a CodeQL configuration file.
- Making a CodeQL job a required check, and any other change to the rulesets or repository settings.
- A check inside the workflow that fails when CodeQL extracts no Kotlin file.
- Any change to the build, to `settings.gradle.kts`, to the Kotlin, AGP or Gradle versions, or to `build-apk.yml` and
  `tests.yml`.
- `README.md`, `FORKING.md` and `ROADMAP.md`.
