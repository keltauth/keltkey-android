# KeltKey — Design: dependency verification and repository filtering

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [fork-ready-builds design](../fork-ready-builds/design.md) · [signed-build-policy design](../signed-build-policy/design.md) · [release-without-logging design](../release-without-logging/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M19**, its technical decisions **T1–T17**. Decisions of
earlier specs are always qualified with their spec folder name.

## 0. Decision log (authority)

### Maintainer decisions

| # | Decision | Overrules |
|---|---|---|
| M1 | **Gradle dependency verification with SHA-256 checksums only**, no PGP signatures, in `gradle/verification-metadata.xml`, in strict mode everywhere: command line, Android Studio and CI. | — |
| M2 | **`-sources.jar` and `-javadoc.jar` files are trusted** without a checksum (Android Studio's sync downloads them; they never reach the app). | — |
| M3 | **The aapt2 checksums cover Linux, macOS and Windows**, whatever system the generation runs on. | — |
| M4 | **The generation covers every configuration the builds use:** `help`, `assembleDev`, `testDevDebugUnitTest`, `lintDevDebug`, `LOGGING=off assembleDev`, `LOGGING=off assembleRelease bundleRelease`, plus the aapt2 jars of M3. | — |
| M5 | **A generated update is refused, loudly,** when an existing checksum changes or a trust-everything rule is added (trusted artifacts beyond M2, ignored keys, lenient). Only new entries are normal. | — |
| M6 | **Repository filtering in `settings.gradle.kts`**, in `pluginManagement` and in `dependencyResolutionManagement`: `google()` exclusively for `androidx\..*` and `com\.android(\..*)?`; in `pluginManagement` only, the Gradle Plugin Portal exclusively for `com.mikepenz.aboutlibraries.plugin` and `com.mikepenz.aboutlibraries.plugin.android`; then `mavenCentral()` for everything else. `FAIL_ON_PROJECT_REPOS` stays. | — |
| M7 | **A new `buildSrc/settings.gradle.kts`** takes `buildSrc`'s plugins from `mavenCentral()`. | — |
| M8 | **The filters name only groups in use.** A group added later that exists only on Google Maven needs a filter line when it is added; `TECHNICAL.md` says so. | — |
| M9 | **The job *verification metadata*** runs on every pull request with a read-only token and no secret. It regenerates the metadata file on the pull request's code and compares it with the committed file; if they differ, it uploads the generated file as an artifact, puts the diff in its job summary, and warns loudly when an existing checksum changed. | — |
| M10 | **The job *push verification metadata*** runs only for Dependabot pull requests (author `dependabot[bot]`, head branch starting with `dependabot/`), after *verification metadata*. Its token's only write permission is `contents: write`. It runs no code of the pull request, no Gradle and no third-party action, only preinstalled tools such as `gh` and `git`. It downloads the artifact, validates it as data (only that one file, only new entries, no changed checksum, no trust-everything rule), and pushes it as one commit on a new branch `deps-verify/‹Dependabot's branch›`, based on Dependabot's head commit. It creates no pull request: no `pull-requests: write`, and the repository setting *Allow GitHub Actions to create and approve pull requests* stays off. Its run summary links to opening the pull request; the maintainer opens it, so the pull request is the maintainer's and its CI runs with the dev key. | — |
| M11 | **When Dependabot updates its branch**, the job runs again and updates the deps-verify branch with a merge or a new commit. Nothing is force-pushed, except, if unavoidable, the deps-verify branch itself. | — |
| M12 | **Enabled now.** The workflow token with `contents: write` could push to `main` until a ruleset forbids it; this is an accepted short-term risk. After the repository is public, a ruleset on `main` requires one approval with only the maintainer as bypass actor. | — |
| M13 | **A local script, `docs/scripts/update-verification-metadata.sh`,** regenerates the file for the maintainer's own dependency changes, with the same generation and refusal rules as CI. There is no separate apply script. | — |
| M14 | **Dependabot waits 7 days** before it proposes a new version (`cooldown`); security updates are not delayed. | — |
| M15 | **The workflow passes secrets directly; GitHub's rules decide who gets them.** A `pull_request` run from a fork never gets repository secrets, also not after approval or on a re-run; a run Dependabot triggers gets only Dependabot secrets, and that store stays empty. | **fork-ready-builds M15**, as far as the workflow itself detects fork and Dependabot pull requests; **fork-ready-builds T13**, the condition computed from the pull request's head repository and author |
| M16 | **A run the maintainer triggers on a Dependabot pull request** (*Update branch*, a manual run on its branch, and a re-run of such a run) gets the dev key, builds with it and uploads its APK: accepted as a deliberate human action, like opening the pull request from the deps-verify branch. | **fork-ready-builds M15**, as far as Dependabot pull requests never get the keystore secrets and never upload an APK |
| M17 | **One job-level flag, derived from the presence of the keystore secret,** decides the steps that must know whether the key is available: *Check the configuration*, *Prepare the debug keystore*, the APK upload and *Check the signing certificate*. A step can overwrite job-level `env` through `$GITHUB_ENV`; that is acceptable because the flag gates no secret. | **fork-ready-builds T13**, as far as the flag; **fork-ready-builds T14**, as far as *Check the configuration* runs on every run that is not a fork or Dependabot pull request |
| M18 | **No workflow accepts a ref, a SHA or a pull request number as input and checks it out.** `workflow_dispatch` runs only on branches and tags of this repository, and the build checks out exactly the dispatched ref. | — |
| M19 | **This spec folder**, with this decision log, written and reviewed before the implementation; one row in `TECHNICAL.md`'s *Specs* table; the manual checks continue the global numbering at **336**. | — |

### Technical decisions

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **The metadata file** starts with a header comment, which Gradle keeps, and has exactly this `<configuration>`: `verify-metadata` true, `verify-signatures` false, and the two trust rules of M2. It is created once by hand with an empty `<components>` and then filled by the script. `gradle.properties` sets `org.gradle.dependency.verification=strict`. | — | §4 |
| T2 | **The generation** (`update-verification-metadata.sh`) runs key-less, with the build variables unset, as five Gradle calls with `--no-daemon --write-verification-metadata sha256`: `prepareDebugKeystore`; `help assembleDev testDevDebugUnitTest lintDevDebug`; `LOGGING=off assembleDev`; `LOGGING=off assembleRelease bundleRelease` with placeholder release variables; the aapt2 call of T3 when needed. It is written for Bash 3.2 and BSD tools. | — | §5.1 |
| T3 | **aapt2 for all three systems** comes from Gradle itself: the committed init script `docs/scripts/aapt2-all-os.init.gradle.kts` registers `resolveAapt2AllOs`, which resolves `com.android.tools.build:aapt2:‹version›:{linux,osx,windows}@jar` for every aapt2 version in the file that lacks one of them, so Gradle records their checksums like every other entry. | — | §5.2 |
| T4 | **One comparison, `docs/scripts/compare-verification-metadata.sh OLD NEW`,** in Bash and POSIX awk, decides for all three users. It reads the file line by line against Gradle's format, requires everything up to `<components>` to be unchanged (except the schema version in the root element) and every old entry to be unchanged in the new file, and accepts only new entries with one SHA-256 and the origin "Generated by Gradle". Exit status 0 unchanged, 10 accepted, 1 refused, 2 usage. It never prints file content other than names that passed the format check. | — | §5.3 |
| T5 | **The filters** are written as in §3, the same `google()` block in both places; `buildSrc/settings.gradle.kts` holds only `pluginManagement { repositories { mavenCentral() } }`. | — | §3 |
| T6 | **Locally, a refused update restores the previous file**, keeps the refused one as `build/verification-metadata/refused.xml` and exits 1; a failed Gradle call restores it too. With `--report DIR` (CI) the script keeps the generated file and writes its result to `DIR`. | — | §5.4 |
| T7 | **The two jobs are a new workflow, `.github/workflows/verification-metadata.yml`,** with `permissions: {}` at the top and per job. *verification metadata* checks out the pull request's head commit, so the file fits the commit the push job builds on; it tests the scripts, regenerates, reports (`report-verification-metadata.sh`), uploads the artifact `verification-metadata` (7 days, `overwrite: true`) when the files differ, and fails after the upload when the update is refused. | — | §6.1 |
| T8 | **The push job** runs when `needs.verification-metadata.outputs.changed` is true, the author is `dependabot[bot]`, the head branch starts with `dependabot/` and the head repository is this repository. Its permissions are `contents: write` and `actions: read` (the artifact download needs it in a private repository). It has no `uses:`; one inline step clones the repository and runs `push-verification-metadata.sh` and the comparison from the pull request's base commit. | — | §6.2 |
| T9 | **The push** builds the commit with git plumbing: the tree of Dependabot's head commit with the metadata file replaced. On a new deps-verify branch its parent is Dependabot's head commit; on an existing one, made by this job, its parents are the branch's tip and, unless already contained, Dependabot's new head commit, so the push is a fast-forward and never forced. A tip this job did not create, or a Dependabot branch that has moved on, stops the job. | — | §6.3 |
| T10 | **`build-apk.yml`:** the job-level `HAS_DEV_KEY` in `build` and `build-nolog`; *Check the configuration* when `github.event_name != 'pull_request' \|\| env.HAS_DEV_KEY == 'true'`; *Prepare the debug keystore* when the flag is not true; the APK upload when it is true; every secret passed directly; Gradle's verification report added to the `reports` artifact. | **fork-ready-builds M14**, as far as a pull request from a branch of this repository fails without the keystore secrets: a pull request run without the keystore secret builds key-less | §7.1 |
| T11 | **`check-signing.sh` reads `HAS_DEV_KEY`:** `true` requires the decoded keystore and then checks as before; anything else is the key-less path. | — | §7.2 |
| T12 | **`check-config.sh`** is unchanged except its header comment, which names the new condition. | — | §7.2 |
| T13 | **`cooldown: default-days: 7`** on both entries of `.github/dependabot.yml`. | — | §8 |
| T14 | **The scripts are tested by two shell tests** with inline fixtures and a local bare repository, run by *verification metadata* before the generation and by hand; no Gradle test, so the gate stays the same on Windows. | — | §10 |
| T15 | **Documentation:** a new `TECHNICAL.md` subsection *Dependency verification* under *Building*, the CI texts of *Getting an APK without building*, *Dev and release builds* and *Developer and signed builds*, `FORKING.md`, and `keltkey-build-env.md`. | — | §9 |
| T16 | **Facts to verify first** (task 1): §11 lists what the design relies on and what to do if a fact does not hold. | — | §11 |
| T17 | **The GitHub-side rules** of M10, M15 and M18 are documented in `TECHNICAL.md` and in comments in both workflows; the evidence for GitHub's behaviour is in §7.4. | — | §7.3, §7.4 |

## 1. Overview

Gradle checks the SHA-256 of every artifact, POM and Gradle module file it resolves, for the app, `buildSrc` and every
plugin, against `gradle/verification-metadata.xml`, in strict mode; a missing or different checksum fails the build.
Each group comes from one repository: AndroidX and Android tooling only from Google Maven, the two AboutLibraries
plugin groups only from the Plugin Portal, everything else only from Maven Central.

The file changes only through one script, which regenerates it with Gradle and passes it through one comparison that
accepts nothing but new entries. On every pull request, CI regenerates it and offers the result as an artifact. For a
Dependabot pull request, a second job, which runs no code of the pull request, pushes the accepted file to a
deps-verify branch; the maintainer opens the pull request from it, reviews the new checksums and merges it like any
other pull request.

`build-apk.yml` stops withholding secrets itself: the condition that #6 repeated in every step that reads a secret
goes, and GitHub's rules decide which run gets the secrets. A job-level flag tells the steps whether the run has the
dev key. The app does not change.

**Technology stack (locked):** Gradle 9.9.2's built-in dependency verification and repository content filtering
(Kotlin DSL), Bash scripts compatible with Bash 3.2 and BSD tools (`awk`, `diff`, `sort`, `comm`, `grep`, `sed`
without GNU-only options), `git` and the `gh` CLI preinstalled on GitHub-hosted runners, GitHub Actions with the
actions already pinned in `build-apk.yml`, Dependabot configuration version 2. No new Gradle plugin, no new action,
no new secret, no PAT or GitHub App.

## 2. Files

| File | Change |
|---|---|
| `gradle/verification-metadata.xml` (new) | the metadata file (T1) |
| `gradle.properties` | `org.gradle.dependency.verification=strict` (T1) |
| `settings.gradle.kts` | the filters (M6, T5) |
| `buildSrc/settings.gradle.kts` (new) | Maven Central for `buildSrc`'s plugins (M7, T5) |
| `docs/scripts/update-verification-metadata.sh` (new, executable) | the generation (T2, T6) |
| `docs/scripts/aapt2-all-os.init.gradle.kts` (new) | the aapt2 resolution (T3) |
| `docs/scripts/compare-verification-metadata.sh` (new, executable) | the comparison (T4) |
| `docs/scripts/compare-verification-metadata-test.sh` (new, executable) | its test (T14) |
| `.github/workflows/verification-metadata.yml` (new) | both jobs (T7, T8) |
| `.github/workflows/report-verification-metadata.sh` (new, executable) | outputs, summary and annotations of *verification metadata* (T7) |
| `.github/workflows/push-verification-metadata.sh` (new, executable) | the push (T9) |
| `.github/workflows/push-verification-metadata-test.sh` (new, executable) | its test (T14) |
| `.github/workflows/build-apk.yml` | secrets and the flag (T10) |
| `.github/workflows/check-signing.sh` | `HAS_DEV_KEY` (T11) |
| `.github/workflows/check-config.sh` | header comment (T12) |
| `.github/dependabot.yml` | cooldown (T13) |
| `TECHNICAL.md`, `FORKING.md`, `.kiro/steering/keltkey-build-env.md`, `TESTS.md` | §9, §12 |

## 3. Repository filtering (M6–M8, T5)

`settings.gradle.kts`:

```kotlin
pluginManagement {
    repositories {
        // dependency-verification M6: these groups only from Google Maven, and Google Maven only for them.
        exclusiveContent {
            forRepository { google() }
            filter {
                includeGroupByRegex("androidx\\..*")
                includeGroupByRegex("com\\.android(\\..*)?")
            }
        }
        // The AboutLibraries plugins are only on the Gradle Plugin Portal.
        exclusiveContent {
            forRepository { gradlePluginPortal() }
            filter {
                includeGroup("com.mikepenz.aboutlibraries.plugin")
                includeGroup("com.mikepenz.aboutlibraries.plugin.android")
            }
        }
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        exclusiveContent {
            forRepository { google() }
            filter {
                includeGroupByRegex("androidx\\..*")
                includeGroupByRegex("com\\.android(\\..*)?")
            }
        }
        mavenCentral()
    }
}
```

A comment above the first block says that a new group that exists only on Google Maven (such as
`com.google.android.material`) needs a line in both `google()` filters (M8). `buildSrc/settings.gradle.kts`:

```kotlin
// buildSrc's kotlin("jvm") plugin from Maven Central instead of the Plugin Portal (dependency-verification M7).
pluginManagement {
    repositories {
        mavenCentral()
    }
}
```

`buildSrc/build.gradle.kts` keeps its `repositories { mavenCentral() }`. Exclusive content in `pluginManagement`
forbids `buildscript { repositories }` in project scripts; there are none. The groups of the build and where they
live were checked for the options report: `com.google.*` groups such as `com.google.devtools.ksp`, Guava and
Protobuf are on Maven Central, so they are deliberately not routed to `google()`.

## 4. The metadata file (M1, M2, T1)

The implementation creates it once by hand, then fills it with the script:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<!--
  Dependency verification (spec dependency-verification). Change this file only with
  docs/scripts/update-verification-metadata.sh, which refuses a changed checksum and any new trust rule.
  See TECHNICAL.md, Dependency verification.
-->
<verification-metadata xmlns="https://schema.gradle.org/dependency-verification" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:schemaLocation="https://schema.gradle.org/dependency-verification https://schema.gradle.org/dependency-verification/dependency-verification-1.3.xsd">
   <configuration>
      <verify-metadata>true</verify-metadata>
      <verify-signatures>false</verify-signatures>
      <trusted-artifacts>
         <trust file=".*-javadoc[.]jar" regex="true"/>
         <trust file=".*-sources[.]jar" regex="true"/>
      </trusted-artifacts>
   </configuration>
   <components>
   </components>
</verification-metadata>
```

Gradle may lay out the head (everything up to `<components>`) differently from this seed, which the comparison would
refuse. So the implementation first runs `./gradlew --no-daemon --write-verification-metadata sha256 help` once on
the seed, checks that `<configuration>` still holds exactly the content above, and only then runs the script; from
then on the comparison holds the head fixed. `verify-metadata` true means
POMs and Gradle module files are checked as well as jars and AARs. Gradle keeps comments before the root element when
it rewrites the file ([Gradle: dependency verification, "Using generation for incremental updates"](https://docs.gradle.org/current/userguide/dependency_verification.html)).

`gradle.properties` gets, with a comment naming M1, `org.gradle.dependency.verification=strict`. It is Gradle's
default when the file exists; the line documents it, and a `--dependency-verification` option on the command line
still wins, which is why `TECHNICAL.md` forbids `lenient` and `off` as a rule rather than claiming they cannot be set.

## 5. Generation and comparison

### 5.1 `update-verification-metadata.sh` (M4, M13, T2)

`#!/usr/bin/env bash`, `set -euo pipefail`, Bash 3.2 compatible (no associative arrays, no `mapfile`, no `${var,,}`),
no GNU-only options. Usage: `docs/scripts/update-verification-metadata.sh [--report DIR]`; any other argument prints
the usage and exits 2.

1. Change to the repository root (`git rev-parse --show-toplevel` from the script's directory). If
   `gradle/verification-metadata.xml` does not exist, print "gradle/verification-metadata.xml is missing. It is
   created once by hand (dependency-verification design §4)." and exit 2.
2. Copy it to `build/verification-metadata/old.xml` (`build/` is ignored by git).
3. Unset `KELTKEY_DEV_KEYSTORE_FILE`, `KELTKEY_DEV_KEYSTORE_PASSWORD`, `KELTKEY_DEV_KEY_ALIAS`,
   `KELTKEY_DEV_KEY_PASSWORD`, `APPLICATION_ID`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL`, `LOGGING`, `PR_NUMBER` and
   `PR_HEAD_SHA` for the script's own process, so every call is a key-less build and no signing secret reaches Gradle.
4. Run, each with `./gradlew --no-daemon --write-verification-metadata sha256`:
   1. `prepareDebugKeystore` (a key-less build without `debug.keystore` stops after creating it; fork-ready-builds
      M11);
   2. `help assembleDev testDevDebugUnitTest lintDevDebug`;
   3. `assembleDev` with `LOGGING=off`;
   4. `assembleRelease bundleRelease` with `LOGGING=off APPLICATION_ID=app.keltkey DEVELOPER_NAME="Dependency
      verification" DEVELOPER_EMAIL=placeholder@example.invalid` (an unsigned release build; `app.keltkey` has its
      list folder, so `checkReleaseVariables` and the list checks pass);
   5. the aapt2 call of §5.2, only when needed.
5. Compare `old.xml` with the new file (§5.3) and act on the result (§5.4).

The order matters only for the APKs: each dev build deletes the previous dev APK, so after the script the dev build
without logging is gone; the script says so at the end. The builds run tests and lint, so a failing test or a lint
error fails the generation (§5.4).

### 5.2 aapt2 for all three systems (M3, T3)

AGP resolves aapt2 only for the system it runs on (`aapt2-‹version›-linux.jar` on Linux, `-osx.jar` on macOS,
`-windows.jar` on Windows). After step 4.4 the script lists, with `awk` over the new file, every `version` of
`<component group="com.android.tools.build" name="aapt2" …>` that lacks one of the three jars. If any, it runs

```sh
./gradlew --no-daemon --write-verification-metadata sha256 \
  --init-script docs/scripts/aapt2-all-os.init.gradle.kts -PkeltkeyAapt2Versions=‹v1›,‹v2› resolveAapt2AllOs
```

`aapt2-all-os.init.gradle.kts`, with a header comment naming M3 and T3, adds to the root project only a task
`resolveAapt2AllOs`. It reads `keltkeyAapt2Versions`, fails with "keltkeyAapt2Versions must be a comma-separated list
of aapt2 versions." unless every item matches `^[0-9A-Za-z.+-]+$`, and resolves one detached configuration with
`com.android.tools.build:aapt2:‹v›:linux@jar`, `:osx@jar` and `:windows@jar` for each version. The root project uses
the repositories of `dependencyResolutionManagement`, so the jars come from `google()` through the filter, and
Gradle records their SHA-256 in the aapt2 component with the origin "Generated by Gradle". No `curl`, no checksum
computed by the script.

### 5.3 `compare-verification-metadata.sh OLD NEW` (M5, T4)

The one place that decides whether an update is accepted. Bash plus one POSIX `awk` program, `sort` and `comm`.

**Reading a file.** The awk program reads the file as lines (a `\r` anywhere makes the line invalid) in three parts:

- **Head:** every line up to and including the line `<components>` (ignoring leading whitespace).
- **Body:** the lines between `<components>` and `</components>`. Each must match exactly one of these forms, with
  any leading whitespace:
  - `<component group="G" name="N" version="V">`
  - `<artifact name="F">`
  - `<sha256 value="H" origin="O"/>`
  - `</artifact>`
  - `</component>`

  where `G`, `N`, `V` and `F` match `[A-Za-z0-9._+-]+`, `H` matches `[0-9a-f]{64}` and `O` matches `[^"<>&]*`. The
  forms must nest: an `artifact` inside a `component`, `sha256` lines inside an `artifact`. Every other
  line in the body is invalid. That includes `<sha256 …>` with children (`also-trust`), `<pgp …>`, `<ignored-key …>`,
  `<md5 …>`, `<sha1 …>`, `<sha512 …>`, comments and a `reason` attribute.
- **Tail:** exactly `</components>` and `</verification-metadata>`, then nothing but an optional final newline.

The program emits one record per `sha256` line, `G|N|V|F|H|O`, whose key is `G:N:V F`, and fails the file on: an
invalid line (reported by line number only), a component `G:N:V` that occurs twice, a file `F` twice in one
component, or an artifact with more than one `sha256` line.

**Comparing.** Both files are read. The result is:

| Result | Exit | When |
|---|---|---|
| unchanged | 0 | the files are byte for byte identical |
| accepted | 10 | both files are valid; the heads are identical except that the root element's `dependency-verification-1.‹n›.xsd` may differ; every record of OLD is in NEW; every record only in NEW has the origin `Generated by Gradle` and a key (`G:N:V F`) not in OLD |
| refused | 1 | anything else: an invalid file; a changed head (a new or removed trust rule, `verify-metadata` or `verify-signatures` changed, a key server, ignored keys, a keyring format, a changed or new header comment); a key (`G:N:V F`) of OLD whose checksum or origin changed or that is missing in NEW; a new record with another origin; files that differ only in order or whitespace |
| usage | 2 | not exactly two arguments, or a file that cannot be read |

Output on standard output, one line each, only with names that passed the format check:

- accepted: `added G:N:V F` for each new record, sorted, plus `schema version changed` if the root element differs;
- refused: `refused: ‹reason›`, for example `refused: changed checksum G:N:V F`, `refused: changed origin G:N:V F`,
  `refused: removed G:N:V F`,
  `refused: the configuration changed`, `refused: line 812 of NEW does not match the format`, `refused: two
  checksums for G:N:V F`, `refused: new checksum for G:N:V F without the origin "Generated by Gradle"`,
  `refused: the files differ only in order or whitespace`.

The comparison never prints a line of either file, so a crafted file cannot write workflow commands (`::…`) or
markup into a log; names are limited to `[A-Za-z0-9._+-]` before they are printed. Because Gradle writes one element
per line in a fixed order and keeps existing entries (§11, F1), a real update is always a set of whole new
`component` or `artifact` blocks, which this reading accepts.

### 5.4 Results of the script (M5, M13, T6)

| Situation | Local (no option) | `--report DIR` (CI) |
|---|---|---|
| a Gradle call fails | restores `old.xml`, prints "Generation failed; gradle/verification-metadata.xml is unchanged.", exits with Gradle's status | exits with Gradle's status; the job fails without an artifact |
| unchanged | prints "gradle/verification-metadata.xml is unchanged.", exits 0 | `DIR/result` = `unchanged`, exits 0 |
| accepted | prints the `added …` lines and "Review the new checksums with git diff gradle/verification-metadata.xml, then commit the file.", exits 0 | `DIR/result` = `accepted`; `DIR/additions.txt`; `DIR/diff.txt` (`diff -u`, labels `committed` and `generated`); exits 0 |
| refused | copies the new file to `build/verification-metadata/refused.xml`, restores `old.xml`, prints the `refused: …` lines and "The update was refused (dependency-verification M5). gradle/verification-metadata.xml is unchanged; the refused file is build/verification-metadata/refused.xml.", exits 1 | `DIR/result` = `refused`; `DIR/reasons.txt`; `DIR/diff.txt`; the generated file stays in place for the upload; exits 0 |
| comparison usage error | as refused, with the comparison's message | `DIR/result` = `refused` with that reason |

In local mode, a `trap` on `EXIT`, set after step 2, restores `old.xml` whenever the script ends before step 5 has
a result (a failed Gradle call, an interrupt); the results above then decide. Checksums generated locally come from the maintainer's Gradle cache; CI's build of the resulting pull request
downloads with an empty cache whenever the build files changed (the cache key of `setup-gradle` hashes them), so a
local artifact that differs from the repository's fails that build.

## 6. CI: `verification-metadata.yml` (M9–M12, T7–T9)

```yaml
name: verification-metadata

on:
  pull_request:

# Every job sets its own permissions (dependency-verification M9, M10).
permissions: {}

concurrency:
  group: verification-metadata-${{ github.event.pull_request.number }}
  cancel-in-progress: true

jobs:
  # Read-only, no secrets, on every pull request (dependency-verification M9, T7).
  verification-metadata:
    name: verification metadata
    runs-on: ubuntu-latest
    timeout-minutes: 60
    permissions:
      contents: read
    outputs:
      changed: ${{ steps.report.outputs.changed }}
    env:
      BUILD_TOOLS_VERSION: "37.0.0"
    steps:
      # The head commit, not the merge commit: the push job builds on Dependabot's head commit.
      - uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7
        with:
          ref: ${{ github.event.pull_request.head.sha }}
          persist-credentials: false

      - name: Test the metadata scripts
        run: |
          docs/scripts/compare-verification-metadata-test.sh
          .github/workflows/push-verification-metadata-test.sh

      - uses: actions/setup-java@d1374f8ac74474200d16ef8ecee22c7ae7a51880 # v6
        with:
          distribution: temurin
          java-version: 25

      - uses: android-actions/setup-android@be39fa834029ff78f1a44aa3bb0819b8fc2bd8fd # v4

      - name: Install Android platform and build tools
        run: sdkmanager "platforms;android-37.1" "build-tools;$BUILD_TOOLS_VERSION"

      # basic, as in build-apk.yml. On a pull request the cache is read-only (setup-gradle's default).
      - uses: gradle/actions/setup-gradle@8da46b539cd8fe6ab27ca75128919a18d757604c # v6
        with:
          cache-provider: basic

      - name: Regenerate the verification metadata
        run: docs/scripts/update-verification-metadata.sh --report "$RUNNER_TEMP/verification-metadata"

      # Sets changed, writes the summary, and fails on a refused update (M5).
      - name: Report
        id: report
        run: .github/workflows/report-verification-metadata.sh "$RUNNER_TEMP/verification-metadata"

      - uses: actions/upload-artifact@cf430e030ddbb5b0abf93d22962f4752f3646cd9 # v7
        if: ${{ !cancelled() && steps.report.outputs.changed == 'true' }}
        with:
          name: verification-metadata
          path: gradle/verification-metadata.xml
          if-no-files-found: error
          retention-days: 7
          overwrite: true

  # Dependabot pull requests only; no code of the pull request, no Gradle, no action (dependency-verification M10, T8).
  push-verification-metadata:
    name: push verification metadata
    needs: verification-metadata
    if: >-
      needs.verification-metadata.outputs.changed == 'true' &&
      github.event.pull_request.user.login == 'dependabot[bot]' &&
      startsWith(github.event.pull_request.head.ref, 'dependabot/') &&
      github.event.pull_request.head.repo.full_name == github.repository
    runs-on: ubuntu-latest
    timeout-minutes: 10
    permissions:
      contents: write
      actions: read
    steps:
      - name: Push the verification metadata
        env:
          GH_TOKEN: ${{ github.token }}
          BASE_SHA: ${{ github.event.pull_request.base.sha }}
          BASE_REF: ${{ github.event.pull_request.base.ref }}
          HEAD_SHA: ${{ github.event.pull_request.head.sha }}
          HEAD_REF: ${{ github.event.pull_request.head.ref }}
          PR_NUMBER: ${{ github.event.pull_request.number }}
        run: |
          gh auth setup-git
          git clone --quiet --no-checkout --filter=blob:none "$GITHUB_SERVER_URL/$GITHUB_REPOSITORY.git" "$RUNNER_TEMP/repo"
          git -C "$RUNNER_TEMP/repo" checkout --quiet "$BASE_SHA" -- .github/workflows/push-verification-metadata.sh docs/scripts/compare-verification-metadata.sh
          "$RUNNER_TEMP/repo/.github/workflows/push-verification-metadata.sh"
```

The action SHAs are the ones `build-apk.yml` pins at implementation time; `overwrite: true` needs
`upload-artifact` v4.2 or later, which v7 is.

### 6.1 *verification metadata* (M9, T7)

The job runs the pull request's code (its scripts and Gradle build) with a token that can only read contents and
without secrets, so it can do nothing a pull request could not do anyway. Its cache is read-only, and it influences
the push job only through the output `changed` and the artifact, both of which the push job treats as untrusted.

`report-verification-metadata.sh DIR` (`set -euo pipefail`; inputs `GITHUB_OUTPUT`, `GITHUB_STEP_SUMMARY`):

| `DIR/result` | Outputs | Summary (only into `GITHUB_STEP_SUMMARY`) | Annotation | Exit |
|---|---|---|---|---|
| `unchanged` | `changed=false` | "verification-metadata.xml is current." | `::notice::` with that text | 0 |
| `accepted` | `changed=true` | the `added …` lines; the artifact name; for a Dependabot pull request "The job push verification metadata pushes it to a deps-verify branch."; otherwise "Commit it, or run docs/scripts/update-verification-metadata.sh."; then the diff | `::warning::verification-metadata.xml is not current: ‹n› new checksums. See the job summary.` | 0 |
| `refused` | `changed=true` | "Refused (dependency-verification M5):" and the `refused: …` lines, then the diff | `::error::The generated verification-metadata.xml was refused: ‹n› reasons. See the job summary.` | 1 |
| missing or other | none | — | `::error::No result from the generation.` | 1 |

The diff goes only into the summary file, never to the log. It is fenced with a run of backticks one longer than the
longest run of backticks in the diff (at least three), and cut after 3,000 lines with a last line "… ‹n› more lines;
download the artifact verification-metadata.", which keeps the summary under GitHub's 1 MiB limit.

### 6.2 *push verification metadata* (M10, M12, T8)

**Why it runs no code of the pull request.** For a `pull_request` event the workflow file itself comes from the merge
commit. A Gradle update from Dependabot changes only Gradle files, and a `github-actions` update changes only `uses:`
lines; this job has no `uses:`, so its single `run:` is always `main`'s. That `run:` takes both scripts from the base
commit (`github.event.pull_request.base.sha`), not from the pull request. It never starts Gradle and never checks out
the pull request's files; it reads Dependabot's commit only as git objects.

**Condition.** The author and branch tests are M10's; the head repository test is a second guard that costs nothing,
because Dependabot's branches are always in this repository. `needs` makes the job wait for *verification
metadata* and skip it when that job failed, which includes every refused update.

**Permissions.** `contents: write` is the only write permission. `actions: read` is required because the repository
is private: GitHub's REST endpoints for listing and downloading a run's artifacts need the *Actions* repository
permission (read) for an installation token such as `GITHUB_TOKEN`
([REST API: artifacts](https://docs.github.com/en/rest/actions/artifacts#download-an-artifact)).

### 6.3 `push-verification-metadata.sh` (M10, M11, T9)

`#!/usr/bin/env bash`, `set -euo pipefail`. Inputs: `GH_TOKEN`, `GITHUB_REPOSITORY`, `GITHUB_RUN_ID`,
`GITHUB_SERVER_URL`, `GITHUB_STEP_SUMMARY`, `RUNNER_TEMP`, `BASE_REF`, `HEAD_SHA`, `HEAD_REF`, `PR_NUMBER`; for the
test only, `REPO_DIR` (default: the clone the script lies in, two folders above it) and `ARTIFACT_DIR` (if set, the
download is skipped and that folder is used). Every git command runs as `git -C "$REPO_DIR"`, against the remote
`origin`. The commit identity is `github-actions[bot] <41898282+github-actions[bot]@users.noreply.github.com>`, set
through `GIT_AUTHOR_*` and `GIT_COMMITTER_*`.

1. **Validate the inputs.** `HEAD_SHA` matches `^[0-9a-f]{40}$`; `HEAD_REF` matches `^dependabot/[A-Za-z0-9._/-]+$`
   and `git check-ref-format "refs/heads/deps-verify/$HEAD_REF"` passes; `git check-ref-format
   "refs/heads/$BASE_REF"` passes; `PR_NUMBER` and `GITHUB_RUN_ID` match `^[0-9]+$`.
2. **Download the artifact** with `gh run download "$GITHUB_RUN_ID" --repo "$GITHUB_REPOSITORY" --name
   verification-metadata --dir "$RUNNER_TEMP/artifact"`. `overwrite: true` in the upload keeps one artifact of that
   name per run, also on a re-run.
3. **Validate the artifact as data.** The folder holds exactly one entry, `verification-metadata.xml`, a regular file
   (not a link), of at most 16 MiB, a limit far above what this build's file needs.
4. **Check Dependabot's branch.** `git ls-remote origin "refs/heads/$HEAD_REF"` must print `HEAD_SHA`. If the branch
   is gone or points elsewhere, the run is stale: notice "Dependabot's branch has moved on; the run for its new head
   commit pushes instead.", same text in the summary, exit 0.
5. **The previous file.** `git fetch --quiet origin "$HEAD_SHA"`, then `git show "$HEAD_SHA:gradle/verification-metadata.xml"`
   into a temporary file; without it, error and exit 1.
6. **Compare** that file with the artifact (§5.3, the base commit's script). 0: notice "verification-metadata.xml is
   already current on Dependabot's branch.", exit 0. 1 or 2: error with the number of reasons, the `refused: …` lines
   in the summary, exit 1. 10: go on.
7. **The tree.** With a temporary `GIT_INDEX_FILE`: `git read-tree "$HEAD_SHA"`; `git hash-object -w` the artifact;
   `git update-index --cacheinfo 100644,‹blob›,gradle/verification-metadata.xml`; `git write-tree`. The tree is
   Dependabot's head commit with only the metadata file replaced.
8. **The branch.** `target=refs/heads/deps-verify/$HEAD_REF`; `git ls-remote origin "$target"`.
   - **It does not exist:** the commit's parent is `HEAD_SHA`.
   - **It exists:** fetch its tip. The tip must be a commit of this job: author email
     `41898282+github-actions[bot]@users.noreply.github.com`, a trailer `Dependabot-Head: ‹sha›`, and `git diff
     --name-only ‹that sha› ‹tip›` naming only `gradle/verification-metadata.xml`. Otherwise: error "deps-verify/‹branch›
     has a commit this workflow did not create; it is left unchanged. Update it with
     docs/scripts/update-verification-metadata.sh, or delete the branch so the next run recreates it.", exit 1.
     If the tip's tree equals the new tree: notice "deps-verify/‹branch› is up to date.", exit 0. Otherwise the
     parents are the tip and, unless `git merge-base --is-ancestor "$HEAD_SHA" ‹tip›`, also `HEAD_SHA`.
9. **The commit,** with `git commit-tree`, message:

   ```
   build(deps): verification metadata for ‹HEAD_REF›

   Adds the checksums that Dependabot's update needs (spec dependency-verification).

   Dependabot-Head: ‹HEAD_SHA›
   Dependabot-PR: #‹PR_NUMBER›
   Workflow-Run: ‹GITHUB_SERVER_URL›/‹GITHUB_REPOSITORY›/actions/runs/‹GITHUB_RUN_ID›
   ```

10. **Push** `git push --quiet origin "‹commit›:$target"`, without `--force`: a new branch, or a fast-forward because
    the old tip is a parent. A rejected push (a race with another run, a rule, or GitHub refusing a commit that
    changes workflow files without the `workflows` permission) is an error with git's message, exit 1.
11. **Summary:** the branch, the `added …` lines, and the link "Open a pull request" to
    `‹GITHUB_SERVER_URL›/‹GITHUB_REPOSITORY›/compare/‹BASE_REF›...deps-verify/‹HEAD_REF›?expand=1`, plus: "If a pull
    request from this branch is already open, it now has this commit; GitHub holds its new runs until someone with
    write access selects *Approve workflows to run*, because the push was made with GITHUB_TOKEN."

**Why a merge and no force-push (M11).** Dependabot usually rebases, so its new head is not a descendant of the
deps-verify branch. A commit whose tree is Dependabot's new head plus the new file, with the old tip as a parent,
gives the branch exactly the content a rebase would, keeps an open pull request's review history, and is a
fast-forward. The pull request's diff against `main` shows Dependabot's change and the metadata file. Merged with
*Squash and merge*, as #10–#16 were, `main` gets one commit; a merge commit would keep Dependabot's superseded commit
in the history, which changes nothing in the tree. A force-push is therefore never needed, and the script has no
`--force`.

**What the maintainer then does.** Opens the pull request with the link, reviews the new checksums, waits for CI
(which runs as the maintainer's pull request, with the dev key, M10), and merges. Dependabot then closes its own pull
request once `main` has the versions; if it does not, the maintainer closes it. The maintainer deletes the
deps-verify branch with the merge (or GitHub does, if *Automatically delete head branches* is on).

### 6.4 Errors of the CI jobs

| Operation | Failure | Kind | Result | Logged |
|---|---|---|---|---|
| script tests (job 1) | a test fails | fatal | job 1 fails; push job skipped | the test's message |
| generation (job 1) | Gradle fails (build, tests, lint, resolution, a missing filter group) | fatal | job 1 fails, no artifact | Gradle's output |
| report (job 1) | refused | fatal, after the upload | job 1 red, artifact uploaded, push job skipped | `::error::` count; reasons in the summary |
| report (job 1) | accepted | not a failure | job 1 green with a warning; artifact | `::warning::` |
| clone or checkout of the base scripts (job 2) | network, auth | fatal | job fails, nothing pushed | git's message |
| artifact download | missing, no permission | fatal | job fails, nothing pushed | `::error::` with `gh`'s message |
| artifact validation, input validation | anything outside §6.3 steps 1 and 3 | fatal | job fails, nothing pushed | `::error::` naming the rule, never the content |
| Dependabot branch moved or deleted | stale run | recoverable | job green, nothing pushed; the newer run pushes | `::notice::` |
| comparison | unchanged | not a failure | job green, nothing pushed | `::notice::` |
| comparison | refused or usage | fatal | job fails, nothing pushed | `::error::` count; reasons in the summary |
| deps-verify tip not made by this job | maintainer pushed to it | fatal | job fails, branch unchanged | `::error::` with the text of step 8 |
| push | rejected | fatal | job fails | `::error::` with git's message |

A fatal error of job 2 never leaves a half-done state: the only write is the final push of one ref.

## 7. Secrets in `build-apk.yml` (M15–M18, T10–T12, T17)

### 7.1 `build-apk.yml` (M15–M17, T10)

- The comment block above `build` that explains the condition is replaced by: "Secrets are passed directly; GitHub
  decides which run gets them (dependency-verification M15): a pull_request run from a fork gets none, also after
  approval and on a re-run; a run Dependabot triggers gets only Dependabot secrets, and that store stays empty. A run
  the maintainer triggers on a Dependabot pull request gets the dev key (M16); a re-run keeps the privileges of the
  run's original actor. HAS_DEV_KEY tells the steps whether this run has the keystore secret (M17); a step can
  overwrite it through GITHUB_ENV, which is acceptable because it gates no secret."
- Job-level `env` of `build` and of `build-nolog`, after `APPLICATION_ID`:
  `HAS_DEV_KEY: ${{ secrets.KELTKEY_DEV_KEYSTORE_BASE64 != '' }}`. GitHub does not allow `secrets` in a step's `if:`,
  but allows it in job-level `env` ([contexts reference, context availability](https://docs.github.com/en/actions/reference/workflows-and-actions/contexts#context-availability)).
- `build`:
  - *Check the configuration*: `if: github.event_name != 'pull_request' || env.HAS_DEV_KEY == 'true'`. A push and a
    manual run always check; a pull request run checks when it has the keystore secret, so a partial configuration
    still fails it.
  - *Decode dev keystore*: `KEYSTORE_BASE64: ${{ secrets.KELTKEY_DEV_KEYSTORE_BASE64 }}`.
  - *Prepare the debug keystore*: `if: env.HAS_DEV_KEY != 'true'`.
  - *Build, test and lint* and *Check the signing certificate*: each secret as `${{ secrets.‹NAME› }}`.
  - The `keltkey-dev-logging-apk` upload: `if: env.HAS_DEV_KEY == 'true'`.
  - The `reports` upload adds the path `build/reports/dependency-verification/`, where Gradle writes its report of a
    failed verification.
  - The comment "Configuration variables; empty on fork pull requests, which build key-less and upload no APK
    (fork-ready-builds M15)" becomes "…; empty on fork pull requests, which build key-less and upload no APK
    (dependency-verification M15)."
- `build-nolog` only gets `HAS_DEV_KEY` (for *Check the signing certificate*); its steps already pass secrets
  directly, and it never runs on pull requests.
- The comment above `workflow_dispatch:` gains: "It takes no ref, SHA or pull request number; the build checks out
  exactly the dispatched branch or tag (dependency-verification M18)."
- No `${{ }}` in any `run:`; `pull_request_target` stays absent (signed-build-policy M12).

After the change, `build-apk.yml` contains neither `github.event.pull_request.head.repo.full_name` nor
`github.event.pull_request.user.login`.

### 7.2 The scripts (T11, T12)

- **`check-signing.sh`:** new input `HAS_DEV_KEY`, listed in the header comment. When it is `true`, the decoded
  keystore (`KELTKEY_DEV_KEYSTORE_FILE`) must exist, or the script fails with "::error::This run has the keystore
  secret, but the dev keystore was not decoded." before any other check; then step 3 decides as before, including the
  `androiddebugkey` alias. Any other value takes the key-less path without reading a keystore. The key-less texts are
  unchanged.
- **`check-config.sh`:** the header comment "Not run for pull requests from forks or Dependabot, which get no secrets
  (M15)." becomes "Runs on every push and manual run, and on a pull request run that has the keystore secret
  (dependency-verification M17, T10)." The checks are unchanged.
- **`decode-keystore.sh`** is unchanged: an empty `KEYSTORE_BASE64` already builds key-less.

### 7.3 Rules on the GitHub side (M10, M12, M15, M18, T17)

`TECHNICAL.md` states these as rules of the repository:

- The **Dependabot secrets** store (*Settings › Secrets and variables › Dependabot*) stays empty.
- *Settings › Actions › General*: **Allow GitHub Actions to create and approve pull requests** stays off.
- While the repository is private: under **Fork pull request workflows**, *Send write tokens to workflows from pull
  requests* and *Send secrets to workflows from pull requests* stay off. For a private repository GitHub would otherwise
  pass secrets to fork pull requests; for a public one these options do not exist.
- No workflow accepts a ref, a SHA or a pull request number as input and checks it out (M18).
- No `pull_request_target`, no `workflow_run` that checks out pull request code.
- **After the repository is public:** a ruleset on `main` that requires one approval, with only the maintainer as
  bypass actor, so the workflow token can neither push to nor merge into `main`. Until it exists, a job with
  `contents: write` could push to `main`; this is the accepted short-term risk of M12. The job's exposure is limited
  to the base commit's scripts and the preinstalled `gh` and `git`.

### 7.4 Evidence: GitHub's behaviour (checked 2026-12-01)

| Claim the design relies on | Source |
|---|---|
| A `pull_request` run that Dependabot triggers gets a read-only `GITHUB_TOKEN` by default, and the `permissions` key can raise it, for example to `contents: write` | [Troubleshooting Dependabot on GitHub Actions, "Changing GITHUB_TOKEN permissions"](https://docs.github.com/en/code-security/reference/supply-chain-security/troubleshoot-dependabot/dependabot-on-actions#changing-github_token-permissions): "You can use the `permissions` key in your workflow to increase the access for the token"; the auto-merge example in [Automating Dependabot with GitHub Actions](https://docs.github.com/en/code-security/tutorials/secure-your-dependencies/automate-dependabot-with-actions#enabling-automerge-on-a-pull-request) sets `contents: write` on `pull_request` |
| A run Dependabot triggers gets only Dependabot secrets, no Actions secrets | [same page, "Accessing secrets"](https://docs.github.com/en/code-security/reference/supply-chain-security/troubleshoot-dependabot/dependabot-on-actions#accessing-secrets) |
| A re-run of a Dependabot run keeps its privileges; any re-run uses the privileges of the actor who triggered the original run | [same page, "Manually re-running a workflow"](https://docs.github.com/en/code-security/reference/supply-chain-security/troubleshoot-dependabot/dependabot-on-actions#manually-re-running-a-workflow); [Re-running workflows and jobs](https://docs.github.com/en/actions/how-tos/manage-workflow-runs/re-run-workflows-and-jobs) |
| A run triggered from a fork gets no secret other than `GITHUB_TOKEN`, which is read-only | [Events that trigger workflows, `pull_request`, "Workflows in forked repositories"](https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows#workflows-in-forked-repositories); [Using secrets in GitHub Actions](https://docs.github.com/en/actions/how-tos/write-workflows/choose-what-workflows-do/use-secrets#using-secrets-in-a-workflow) |
| Approving a fork's run only starts it; it stays a run from a fork | [Approving workflow runs from forks](https://docs.github.com/en/actions/how-tos/manage-workflow-runs/approve-runs-from-forks) together with the two rows above |
| For a private repository, settings can send secrets and write tokens to fork pull requests | [Managing GitHub Actions settings for a repository, "Enabling workflows for forks of private repositories"](https://docs.github.com/en/repositories/managing-your-repositorys-settings-and-features/enabling-features-for-your-repository/managing-github-actions-settings-for-a-repository#enabling-workflows-for-forks-of-private-repositories) |
| A push with `GITHUB_TOKEN` starts no run, except that updating a pull request creates runs that wait for approval | [GITHUB_TOKEN, "When GITHUB_TOKEN triggers workflow runs"](https://docs.github.com/en/actions/concepts/security/github_token#when-github_token-triggers-workflow-runs) |
| Downloading or listing a run's artifacts needs the *Actions* permission (read) | [REST API: artifacts](https://docs.github.com/en/rest/actions/artifacts#download-an-artifact) |
| An uploaded artifact is available through the REST API at once, before the run ends | [actions/toolkit, `@actions/artifact`](https://github.com/actions/toolkit/blob/main/packages/artifact/README.md): "Artifacts are immediately available in the UI and REST API" |
| `secrets` cannot be used in a step's `if:`, but in job-level `env` | [Using secrets in GitHub Actions](https://docs.github.com/en/actions/how-tos/write-workflows/choose-what-workflows-do/use-secrets#using-secrets-in-a-workflow); [contexts reference](https://docs.github.com/en/actions/reference/workflows-and-actions/contexts#context-availability) |
| `cooldown` delays version updates only, not security updates; `default-days` works for Gradle and GitHub Actions | [Dependabot options reference, `cooldown`](https://docs.github.com/en/code-security/reference/supply-chain-security/dependabot-options-reference#cooldown-) |

## 8. Dependabot (M14, T13)

Both entries of `.github/dependabot.yml` get

```yaml
    cooldown:
      default-days: 7
```

with a comment: "A new version is proposed 7 days after its release; security updates are not delayed
(dependency-verification M14)." The schedules and groups stay.

## 9. Documentation (T15)

- **`TECHNICAL.md`, *Building*, new subsection *Dependency verification*** (after *Getting an APK without building*):
  what is verified (SHA-256 of every artifact, POM and module file, the whole build including `buildSrc`, strict
  everywhere; sources and javadoc trusted) and what is not (the Android SDK packages, the Gradle distribution, pinned
  by `distributionSha256Sum`, and the Java toolchain); what a missing checksum looks like (Gradle's "Dependency
  verification failed" and the report under `build/reports/dependency-verification/`); the repository filters and the
  rule for a new Google-only group (M8); how to update (`docs/scripts/update-verification-metadata.sh`, its five
  calls, review with `git diff`, commit) and the refusal rules; the CI jobs, the Dependabot flow (deps-verify branch,
  "Open a pull request", approval of runs after an update); the rules of §7.3 including the step after the repository
  is public; and that `lenient` and `off` must never be set.
- **`TECHNICAL.md`, *Getting an APK without building*:** "Fork and Dependabot pull requests upload no APK." becomes
  "Pull request runs without the dev key, from forks or triggered by Dependabot, upload no APK."
- **`TECHNICAL.md`, *Dev and release builds*, CI bullet:** "Fork and Dependabot pull requests get none of them" becomes
  a statement of GitHub's rules (M15), M16's accepted case, and `HAS_DEV_KEY`; the description of the workflow names
  the new workflow `verification-metadata` and its two jobs.
- **`TECHNICAL.md`, *Developer and signed builds*:** the two places "except on fork and Dependabot pull requests" become
  "except on pull request runs without the keystore secret (fork pull requests, runs triggered by Dependabot)".
- **`TECHNICAL.md`, *Specs*:** the row "— | Dependency verification and repository filtering |
  `dependency-verification`".
- **`FORKING.md`:** under the pull request bullets, that a pull request which adds or changes a dependency must also
  update `gradle/verification-metadata.xml` with the script, or take the file from the artifact
  `verification-metadata` of its CI run.
- **`.kiro/steering/keltkey-build-env.md`:** a section *Dependency verification*: a build fails on a dependency
  without a checksum; after changing a dependency run `docs/scripts/update-verification-metadata.sh` with the
  environment of this file; never set `lenient`.
- **`TESTS.md`:** checks 336–346 with ⬜ and a summary line for this feature.

## 10. Testing (T14)

| What | How | Where |
|---|---|---|
| The comparison | `docs/scripts/compare-verification-metadata-test.sh`: fixtures written inline with `cat <<'EOF'`, each case runs the comparison and checks exit status and output. Cases: identical (0); a new component (10, its `added` lines); a new artifact in an existing component (10); only the root element's schema version (10, `schema version changed`); a changed checksum (1); a removed entry (1); `also-trust` (1); `<pgp>` (1); a new `<trust>` rule (1); `<ignored-key>` (1); `verify-metadata` false (1); `verify-signatures` true (1); a new header comment (1); a new checksum with another origin (1); a duplicated component (1); two `sha256` lines for one file (1); a `\r` (1); a reordered file (1); a line starting with `::` (1, and the output does not contain `::`); one argument (2) | job 1, and by hand on Linux and macOS |
| The push | `.github/workflows/push-verification-metadata-test.sh`: a bare repository as `origin` in a temporary folder, with `main` holding a metadata file and a `dependabot/gradle/test` branch; the script runs with `REPO_DIR`, `ARTIFACT_DIR` and fake `GITHUB_*` values. Cases: new branch (one commit, parent = Dependabot's head, only the metadata file changed); the same run again (up to date, no new commit); Dependabot rebased (fast-forward with two parents, tree = new head plus the file); a tip by another author (exit 1, branch unchanged); Dependabot's branch moved (exit 0, nothing pushed); a refused artifact (exit 1, nothing pushed); an artifact folder with two files (exit 1); an invalid `HEAD_REF` (exit 1) | job 1, and by hand |
| The generation and the filters | the gate below from an empty Gradle home, and the script run twice (acceptance criteria 1, 2) | the implementation, CI's *build* job |
| The workflows | `actionlint` and `check-jsonschema --builtin-schema vendor.github-workflows` on both workflows, when available; the checks of acceptance criteria 6 and 7 with `grep` | the implementation |
| GitHub behaviour | checks 336–346 | GitHub, the maintainer's Mac |

The gate is the project's: `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug`, now with
verification on. No Gradle test is added: the scripts need Bash, and the gate also runs on Windows for forks.

## 11. Facts to verify first (T16)

| # | Fact | If it does not hold |
|---|---|---|
| F1 | With an existing file, `--write-verification-metadata sha256` does not fail on missing checksums, keeps the header comment and `<configuration>` unchanged, keeps entries the build no longer uses, and gives a byte-identical file when nothing is new | if Gradle removes unused entries or rewrites the head, every update would be refused: stop and ask the maintainer |
| F2 | For an existing entry whose artifact now has another checksum, Gradle writes `also-trust` or a different `value` | either is refused by §5.3; record which in the comparison test's comment |
| F3 | The filters of §3 resolve every configuration of §5.1 and of the gate, and `buildSrc`'s `kotlin("jvm")` plugin and its dependencies resolve from Maven Central | a group used by the build that exists only on Google Maven, or only on the Plugin Portal, needs a filter line that M6 does not list: stop and ask the maintainer |
| F4 | `resolveAapt2AllOs` makes Gradle record the `-osx.jar` and `-windows.jar` in the aapt2 component, and the root project resolves through the settings repositories | if Gradle does not record detached configurations of an init script, register the task in `app/build.gradle.kts` behind the same property instead, with the same name and checks |
| F5 | The AboutLibraries plugins' own dependencies (other groups) resolve from Maven Central | as F3 |
| F6 | `gh auth setup-git` with `GH_TOKEN` lets `git clone`, `fetch` and `push` authenticate, and `gh run download` finds an artifact of the same, still running run | verified only on GitHub, in check 336; if `setup-git` fails, use `git -c credential.helper='!gh auth git-credential'` on each command instead |

## 12. Manual checks

Checks 336–346 of [device-test.md](device-test.md) need GitHub, a Dependabot pull request and the maintainer's Mac;
none needs a phone.
