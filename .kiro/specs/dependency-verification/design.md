# KeltKey — Design: dependency verification and repository filtering

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [fork-ready-builds design](../fork-ready-builds/design.md) · [signed-build-policy design](../signed-build-policy/design.md) · [release-without-logging design](../release-without-logging/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M21**, its technical decisions **T1–T19**. Decisions of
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
| M11 | **When Dependabot updates its branch**, the job runs again and updates the deps-verify branch with a merge or a new commit. When a normal push is not possible, the job either deletes the old deps-verify branch and pushes a fresh one (which closes a pull request opened from it; the summary says to open a new one) or fails with the guidance to delete the branch and re-run, whichever is less complex to implement, and deletes and recreates if both are equally complex. Nothing is force-pushed. | — |
| M12 | **Enabled now.** The workflow token with `contents: write` could push to `main` until a ruleset forbids it; this is an accepted short-term risk. After the repository is public, a ruleset on `main` requires one approval with only the maintainer as bypass actor. | — |
| M13 | **A local script, `docs/scripts/update-verification-metadata.sh`,** regenerates the file for the maintainer's own dependency changes, with the same generation and refusal rules as CI. There is no separate apply script. | — |
| M14 | **Dependabot waits 7 days** before it proposes a new version (`cooldown`); security updates are not delayed. | — |
| M15 | **The workflow passes secrets directly; GitHub's rules decide who gets them.** A `pull_request` run from a fork never gets repository secrets, also not after approval or on a re-run; a run Dependabot triggers gets only Dependabot secrets, and that store stays empty. | **fork-ready-builds M15**, as far as the workflow itself detects fork and Dependabot pull requests; **fork-ready-builds T13**, the condition computed from the pull request's head repository and author |
| M16 | **A run the maintainer triggers on a Dependabot pull request** (*Update branch*, a manual run on its branch, and a re-run of such a run) gets the dev key, builds with it and uploads its APK: accepted as a deliberate human action, like opening the pull request from the deps-verify branch. | **fork-ready-builds M15**, as far as Dependabot pull requests never get the keystore secrets and never upload an APK |
| M17 | **One job-level flag, derived from the presence of the keystore secret,** decides the steps that must know whether the key is available: *Check the configuration*, *Prepare the debug keystore*, the APK upload and *Check the signing certificate*. A step can overwrite job-level `env` through `$GITHUB_ENV`; that is acceptable because the flag gates no secret. | **fork-ready-builds T13**, as far as the flag; **fork-ready-builds T14**, as far as *Check the configuration* runs on every run that is not a fork or Dependabot pull request |
| M18 | **No workflow accepts a ref, a SHA or a pull request number as input and checks it out.** `workflow_dispatch` runs only on branches and tags of this repository, and the build checks out exactly the dispatched ref. | — |
| M19 | **This spec folder**, with this decision log, written and reviewed before the implementation; one row in `TECHNICAL.md`'s *Specs* table; the manual checks continue the global numbering at **336**. | — |
| M20 | **The test apps** `tools/test-apps/probe` and `tools/test-apps/slot-occupier` get the same repository filters in their `settings.gradle.kts`. Dependency verification of the test apps is out of scope; a later change adds it when CI builds them. The documentation says that they are filtered but not verified. | — |
| M21 | **Strict mode is enforced by the build, not by reading files.** The root `settings.gradle.kts` reads the mode Gradle runs with and fails the build unless it is strict, wherever and however the mode was set, locally, in Android Studio and in CI; there is no lenient escape. The generation with `--write-verification-metadata` still works. A CI canary builds with a deliberately wrong checksum in a temporary copy of the metadata file, never committed, and succeeds only when that build fails with a verification error. The data checks of the metadata file (M5) stay; the repository's files are not scanned for ways of setting the mode. | — |

### Technical decisions

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **The metadata file** starts with a header comment, which Gradle keeps, and has exactly this `<configuration>`: `verify-metadata` true, `verify-signatures` false, and the two trust rules of M2. It is created once by hand with an empty `<components>` and schema version 1.4, which is what Gradle 9.9.2 writes, and then filled by the script. `gradle.properties` sets `org.gradle.dependency.verification=strict`. | — | §4 |
| T2 | **The generation** (`update-verification-metadata.sh`) runs key-less, with the build variables unset, as five Gradle calls with `--no-daemon --refresh-dependencies --write-verification-metadata sha256`: `prepareDebugKeystore`; `help assembleDev testDevDebugUnitTest lintDevDebug`; `LOGGING=off assembleDev`; `LOGGING=off assembleRelease bundleRelease` with placeholder release variables; the aapt2 call of T3 when needed. It is written for Bash 3.2 and BSD tools, with `LC_ALL=C`. | — | §5.1 |
| T3 | **aapt2 for all three systems** comes from Gradle itself: the committed init script `docs/scripts/aapt2-all-os.init.gradle.kts` registers `resolveAapt2AllOs`, which resolves `com.android.tools.build:aapt2:‹version›:{linux,osx,windows}@jar` for every aapt2 version in the file that lacks one of them, so Gradle records their checksums like every other entry. | — | §5.2 |
| T4 | **One comparison, `docs/scripts/compare-verification-metadata.sh OLD NEW`,** in Bash and POSIX awk with `LC_ALL=C`, decides for all three users. It reads and checks both files line by line against Gradle's format before it compares them, so byte-identical files are *unchanged* only when both pass every check, requires everything up to `<components>` in **both** files to equal the one allowed head that the script holds as a constant (only the schema version in the root element is variable), requires every old entry to be unchanged in the new file, refuses every `also-trust`, and accepts only new entries with one SHA-256 and the origin "Generated by Gradle". Exit status 0 unchanged, 10 accepted, 1 refused, 2 usage. It never prints file content other than names that passed the format check. | — | §5.3 |
| T5 | **The filters** are written as in §3, the same `google()` block in both places; `buildSrc/settings.gradle.kts` holds only `pluginManagement { repositories { mavenCentral() } }`. The two test apps' `settings.gradle.kts` get the same blocks as the root `settings.gradle.kts`, unchanged, including the Plugin Portal block (M20). | — | §3 |
| T6 | **Locally, a refused update restores the previous file**, keeps the refused one as `build/verification-metadata/refused.xml` and exits 1; a failed Gradle call restores it too. With `--report DIR` (CI) the script keeps the generated file and writes its result to `DIR`. | — | §5.4 |
| T7 | **The two jobs are a new workflow, `.github/workflows/verification-metadata.yml`,** with `permissions: {}` at the top and per job. *verification metadata* checks out the pull request's head commit, so the file fits the commit the push job builds on; it tests the scripts, regenerates, reports (`report-verification-metadata.sh`), uploads the artifact `verification-metadata` (7 days, `overwrite: true`) when the files differ, and fails after the upload when the update is refused. | — | §6.1 |
| T8 | **The push job** runs when `needs.verification-metadata.outputs.changed` is true, the author is `dependabot[bot]`, the head branch starts with `dependabot/` and the head repository is this repository. Its permissions are `contents: write` and `actions: read` (the artifact download needs it in a private repository). It has no `uses:`; one inline step clones the repository and runs `push-verification-metadata.sh` and the comparison from the pull request's base commit. | — | §6.2 |
| T9 | **The push** builds the commit with git plumbing: the tree of Dependabot's head commit with the metadata file replaced. On a new deps-verify branch its parent is Dependabot's head commit; on an existing one, made by this job, its parents are the branch's tip and, unless already contained, Dependabot's new head commit, so the push is a fast-forward and never forced. When that update would change a file under `.github/workflows/`, which `GITHUB_TOKEN` cannot push, the job deletes the deps-verify branch and pushes it fresh, with Dependabot's head commit as the parent (M11). A tip this job did not create, or a Dependabot branch that has moved on, stops the job. | — | §6.3 |
| T10 | **`build-apk.yml`:** the job-level `HAS_DEV_KEY` in `build` and `build-nolog`; *Check the configuration* when `github.event_name != 'pull_request' \|\| env.HAS_DEV_KEY == 'true'`; *Prepare the debug keystore* when the flag is not true; the APK upload when it is true; every secret passed directly; Gradle's verification report added to the `reports` artifact; the step *Verification canary* of T19. | **fork-ready-builds M14**, as far as a pull request from a branch of this repository fails without the keystore secrets: a pull request run without the keystore secret builds key-less | §7.1 |
| T11 | **`check-signing.sh` reads `HAS_DEV_KEY`:** `true` requires the decoded keystore and then checks as before; anything else is the key-less path. | — | §7.2 |
| T12 | **`check-config.sh`** is unchanged except its header comment, which names the new condition. | — | §7.2 |
| T13 | **`cooldown: default-days: 7`** on both entries of `.github/dependabot.yml`. | — | §8 |
| T14 | **The scripts are tested by three shell tests** (`docs/scripts/verification-metadata-test.sh` for the comparison, `.github/workflows/push-verification-metadata-test.sh` for the push, `.github/workflows/verification-canary-test.sh` for the canary with a stub `gradlew`) with inline fixtures and local git repositories, run by *verification metadata* before the generation and by hand; no Gradle test, so the gate stays the same on Windows. | — | §10 |
| T15 | **Documentation:** a new `TECHNICAL.md` subsection *Dependency verification* under *Building*, the CI texts of *Getting an APK without building*, *Dev and release builds* and *Developer and signed builds*, `FORKING.md`, `keltkey-build-env.md` and `tools/test-apps/README.md`. | — | §9 |
| T16 | **Facts to verify first** (task 1): §11 lists what the design relies on and what to do if a fact does not hold. | — | §11 |
| T17 | **The GitHub-side rules** of M10, M15 and M18 are documented in `TECHNICAL.md` and in comments in both workflows; the evidence for GitHub's behaviour is in §7.4. | — | §7.3, §7.4 |
| T18 | **The settings check:** the root `settings.gradle.kts`, right after `pluginManagement`, compares `gradle.startParameter.dependencyVerificationMode` with `DependencyVerificationMode.STRICT` and throws a `GradleException` naming the mode otherwise. `--write-verification-metadata` leaves the mode at strict, so the generation passes the check without an exception for it. `buildSrc` and the test apps get no check of their own. | — | §5.5 |
| T19 | **The canary** is the step *Verification canary* in `build-apk.yml`'s job `build`, after `setup-gradle` and before *Check the configuration*, running `.github/workflows/verification-canary.sh`: it extracts the checked-out commit with `git archive` into a temporary folder, sets every SHA-256 of the Android Gradle plugin's jar in that copy's metadata file to 64 zeros, runs `./gradlew --no-daemon help` there, and succeeds only when that build fails and its output contains `Dependency verification failed` and `(com.android.tools.build:gradle:`. | — | §5.6 |

## 1. Overview

Gradle checks the SHA-256 of every artifact, POM and Gradle module file it resolves, for the app, `buildSrc` and every
plugin, against `gradle/verification-metadata.xml`, in strict mode; a missing or different checksum fails the build.
The root `settings.gradle.kts` fails every build that Gradle would run with another mode, and a canary step in CI
shows on every build run that a wrong checksum fails the build.
Each group comes from one repository: AndroidX and Android tooling only from Google Maven, the two AboutLibraries
plugin groups only from the Plugin Portal, everything else only from Maven Central.

The file changes only through one script, which regenerates it with Gradle and passes it through one comparison that
accepts nothing but new entries. On every pull request, CI regenerates it and offers the result as an artifact. For a
Dependabot pull request, a second job, which runs no code of the pull request, pushes the accepted file to a
deps-verify branch; the maintainer opens the pull request from it, reviews the new checksums and merges it like any
other pull request.

`build-apk.yml` stops withholding secrets itself: the condition that #6 repeated in every step that reads a secret
goes, and GitHub's rules decide which run gets the secrets. A job-level flag tells the steps whether the run has the
dev key. The app does not change. The two test apps under `tools/test-apps/` get the same repository filters, but
no verification yet (M20).

**Technology stack (locked):** Gradle 9.9.2's built-in dependency verification and repository content filtering
(Kotlin DSL), Bash scripts compatible with Bash 3.2 and BSD tools (`awk`, `diff`, `sort`, `cmp`, `grep`, `sed`
without GNU-only options, run with `LC_ALL=C`), `git` and the `gh` CLI preinstalled on GitHub-hosted runners, GitHub Actions with the
actions already pinned in `build-apk.yml`, Dependabot configuration version 2. No new Gradle plugin, no new action,
no new secret, no PAT or GitHub App.

## 2. Files

| File | Change |
|---|---|
| `gradle/verification-metadata.xml` (new) | the metadata file (T1) |
| `gradle.properties` | `org.gradle.dependency.verification=strict` (T1) |
| `settings.gradle.kts` | the filters (M6, T5) and the settings check (T18) |
| `buildSrc/settings.gradle.kts` (new) | Maven Central for `buildSrc`'s plugins (M7, T5) |
| `tools/test-apps/probe/settings.gradle.kts`, `tools/test-apps/slot-occupier/settings.gradle.kts` | the same filters (M20, T5) |
| `docs/scripts/update-verification-metadata.sh` (new, executable) | the generation (T2, T6) |
| `docs/scripts/aapt2-all-os.init.gradle.kts` (new) | the aapt2 resolution (T3) |
| `docs/scripts/compare-verification-metadata.sh` (new, executable) | the comparison (T4) |
| `docs/scripts/verification-metadata-test.sh` (new, executable) | the test of the comparison (T14) |
| `.github/workflows/verification-metadata.yml` (new) | both jobs (T7, T8) |
| `.github/workflows/report-verification-metadata.sh` (new, executable) | outputs, summary and annotations of *verification metadata* (T7) |
| `.github/workflows/push-verification-metadata.sh` (new, executable) | the push (T9) |
| `.github/workflows/push-verification-metadata-test.sh` (new, executable) | its test (T14) |
| `.github/workflows/verification-canary.sh` (new, executable) | the canary (T19) |
| `.github/workflows/verification-canary-test.sh` (new, executable) | its test (T14) |
| `.github/workflows/build-apk.yml` | secrets, the flag and the canary step (T10, T19) |
| `.github/workflows/check-signing.sh` | `HAS_DEV_KEY` (T11) |
| `.github/workflows/check-config.sh` | header comment (T12) |
| `.github/dependabot.yml` | cooldown (T13) |
| `TECHNICAL.md`, `FORKING.md`, `.kiro/steering/keltkey-build-env.md`, `tools/test-apps/README.md`, `TESTS.md` | §9, §12 |

## 3. Repository filtering (M6–M8, M20, T5)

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

Between the two blocks, `settings.gradle.kts` has the settings check of §5.5; it is not part of the filters and is not
copied to the test apps. A comment above the first block says that a new group that exists only on Google Maven (such as
`com.google.android.material`) needs a line in both `google()` filters, here and in the two test apps' settings files
(M8, M20). `buildSrc/settings.gradle.kts`:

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

**The test apps (M20).** `tools/test-apps/probe/settings.gradle.kts` and `tools/test-apps/slot-occupier/settings.gradle.kts`
replace their unfiltered `repositories` lists with the `pluginManagement` and `dependencyResolutionManagement`
blocks above, unchanged; their `FAIL_ON_PROJECT_REPOS`, `versionCatalogs`, `rootProject.name` and `include` stay.
The Plugin Portal block is copied too, although the test apps apply only the Android application plugin: the three
files then carry identical blocks, a filter change is copied as it is, and the block only routes the two
AboutLibraries groups that the shared version catalog declares. Their header comment gains: "The repository filters
are the same as in the root settings.gradle.kts (dependency-verification M6, M20). Dependency verification is not
enabled for this build: Gradle reads gradle/verification-metadata.xml and gradle.properties from this folder, not
from the repository root." Each test app is a separate build (`./gradlew -p tools/test-apps/…`), so the root
`gradle/verification-metadata.xml` and the root `gradle.properties` do not apply to it, and the generation (§5.1)
does not build it.

## 4. The metadata file (M1, M2, T1)

The implementation creates it once by hand, then fills it with the script:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<!--
  Dependency verification (spec dependency-verification). Change this file only with
  docs/scripts/update-verification-metadata.sh, which refuses a changed checksum and any new trust rule.
  See TECHNICAL.md, Dependency verification.
-->
<verification-metadata xmlns="https://schema.gradle.org/dependency-verification" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:schemaLocation="https://schema.gradle.org/dependency-verification https://schema.gradle.org/dependency-verification/dependency-verification-1.4.xsd">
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

The **head** is every line up to and including `<components>`: lines 1–16 above. It is the one allowed head, and the
comparison holds it as a constant (§5.3), with the `1.4` of the schema file name as the only variable part. Gradle
9.9.2 keeps the header comment and `<configuration>` byte for byte when it regenerates the file and writes schema
version 1.4 (§11, F1), so the seed is already what Gradle produces. `verify-metadata` true means POMs and Gradle
module files are checked as well as jars and AARs. Gradle keeps comments before the root element when it rewrites
the file ([Gradle: dependency verification, "Using generation for incremental updates"](https://docs.gradle.org/current/userguide/dependency_verification.html)).

A deliberate change of the head, for example a new Gradle version that writes it differently, is one reviewed commit
that changes the constant in `compare-verification-metadata.sh` and the head of the file together. `TECHNICAL.md`
says so.

`gradle.properties` gets, with a comment naming M1 and the settings check, `org.gradle.dependency.verification=strict`.
It is Gradle's default when the file exists; the line documents it where Gradle users look for it. The settings check
(§5.5) enforces the mode, so a changed line fails every build instead of weakening it.

## 5. Generation and comparison

### 5.1 `update-verification-metadata.sh` (M4, M13, T2)

`#!/usr/bin/env bash`, `set -euo pipefail`, `export LC_ALL=C`, Bash 3.2 compatible (no associative arrays, no
`mapfile`, no `${var,,}`), no GNU-only options. Usage: `docs/scripts/update-verification-metadata.sh [--report DIR]`; any other argument prints
the usage and exits 2.

1. Change to the repository root (`git rev-parse --show-toplevel` from the script's directory). If
   `gradle/verification-metadata.xml` does not exist, print "gradle/verification-metadata.xml is missing. It is
   created once by hand (dependency-verification design §4)." and exit 2. The script does not check the
   verification mode itself: every Gradle call below passes the settings check of §5.5, which fails it unless the
   mode is strict, and the script then ends as for any failed Gradle call (§5.4).
2. Copy it to `build/verification-metadata/old.xml` (`build/` is ignored by git).
3. Unset `KELTKEY_DEV_KEYSTORE_FILE`, `KELTKEY_DEV_KEYSTORE_PASSWORD`, `KELTKEY_DEV_KEY_ALIAS`,
   `KELTKEY_DEV_KEY_PASSWORD`, `APPLICATION_ID`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL`, `LOGGING`, `PR_NUMBER` and
   `PR_HEAD_SHA` for the script's own process, so every call is a key-less build and no signing secret reaches Gradle.
4. Run, each with `./gradlew --no-daemon --refresh-dependencies --write-verification-metadata sha256`
   (`--refresh-dependencies`, because with a warm Gradle cache Gradle reuses the POMs it parsed before and reads no
   imported BOM or parent POM again, so the file would lack entries that a build from an empty Gradle home needs; in
   the sandbox, the gate from an empty Gradle home failed on `kotlinx-coroutines-bom-1.8.0.pom` until the generation
   used it):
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
with logging is gone and only the one without logging is left; the script says so at the end. The builds run tests
and lint, so a failing test or a lint error fails the generation (§5.4).

### 5.2 aapt2 for all three systems (M3, T3)

AGP resolves aapt2 only for the system it runs on (`aapt2-‹version›-linux.jar` on Linux, `-osx.jar` on macOS,
`-windows.jar` on Windows). After step 4.4 the script lists, with `awk` over the new file, every `version` of
`<component group="com.android.tools.build" name="aapt2" …>` that lacks one of the three jars. If any, it runs

```sh
./gradlew --no-daemon --refresh-dependencies --write-verification-metadata sha256 \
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

The one place that decides whether an update is accepted. Bash plus one POSIX `awk` program, `sort`, `grep` and `cmp`,
all run with `LC_ALL=C`, so the order of the output is the same on macOS and Linux. The awk program uses no interval
expressions (`{n}`), which older BSD awk and mawk do not support.

**The allowed head.** The script holds the head of §4 as a constant: the 16 lines from the XML declaration to
`<components>`, byte for byte, with leading whitespace. In the root element, the schema file name
`dependency-verification-1.‹n›.xsd` is the only variable part, where `‹n›` is one or more digits. A file whose head
differs from the constant in any other way is refused: a new or removed trust rule, `verify-metadata` or
`verify-signatures` changed, a key server, ignored keys, a keyring format, a changed or new header comment, other
whitespace. A deliberate head change is a reviewed commit of the constant and the file together (§4).

**Reading a file.** The awk program reads the file as lines (a `\r` anywhere makes the line invalid) in three parts:

- **Head:** every line up to and including the first line `<components>` (ignoring leading whitespace). It must
  equal the allowed head.
- **Body:** the lines between `<components>` and `</components>`. Each must match exactly one of these forms, with
  any leading whitespace:
  - `<component group="G" name="N" version="V">`
  - `<artifact name="F">`
  - `<sha256 value="H" origin="O"/>`
  - `</artifact>`
  - `</component>`

  where `G`, `N`, `V` and `F` match `^[A-Za-z0-9._+-]+$`, `H` is a checksum (exactly 64 characters, checked as
  `length(h) == 64 && h ~ /^[0-9a-f]+$/`) and `O` matches `^[^"<>&]*$`. The forms must nest: an `artifact` inside a
  `component`, `sha256` lines inside an `artifact`.

  One more construct is recognised, and it is always refused: **also-trust**, which Gradle writes when an existing
  entry's artifact now has another checksum. It is the line `<sha256 value="H" origin="O">` (or `<sha256 value="H">`),
  then one or more lines `<also-trust value="H"/>`, then `</sha256>`, inside an `artifact`. It gives the reason
  `refused: changed checksum G:N:V F (Gradle added also-trust)` when it is in NEW, and `refused: also-trust for G:N:V F
  in OLD` when it is in OLD.

  Every other line in the body is invalid. That includes `<pgp …>`, `<ignored-key …>`, `<md5 …>`, `<sha1 …>`,
  `<sha512 …>`, comments and a `reason` attribute.
- **Tail:** exactly the lines `</components>` and `</verification-metadata>`, with any leading whitespace, then
  nothing but an optional final newline.

The program emits one record per `sha256` line, `G|N|V|F|H|O`, whose key is `G:N:V F`, and fails the file on: an
invalid line (reported by line number only), a component `G:N:V` that occurs twice, a file `F` twice in one
component, or an artifact with more than one `sha256` line. It reports only the first of these errors of a file and
reads no further line of it, so a crafted file gives at most one such reason. A file that ends before its tail is
complete is invalid at the line after its last one. The program compares checksums as strings (`h ""`), because
awk compares two strings of digits as numbers.

**Comparing.** The program reads and checks both files completely, as above, before it compares them; when
either file has one of the errors above, it compares no records, and the result is refused with the reasons found. Identical
files get no shortcut: a trust rule, `verify-metadata` false, ignored keys or an also-trust that is already in the
committed file is in the regenerated one too, because Gradle keeps the head and the body byte for byte (§11, F1), and
it is refused like a new one. The result is:

| Result | Exit | When |
|---|---|---|
| unchanged | 0 | both files are valid, both heads equal the allowed head, neither has an also-trust, and the files are byte for byte identical |
| accepted | 10 | both files are valid, both heads equal the allowed head (their schema versions may differ from each other), every record of OLD is in NEW, and every record only in NEW has the origin `Generated by Gradle` and a key (`G:N:V F`) not in OLD |
| refused | 1 | anything else: an invalid file; a head of OLD or of NEW that is not the allowed head; an also-trust in either file; a key (`G:N:V F`) of OLD whose checksum or origin changed or that is missing in NEW; a new record with another origin; files that differ only in order or whitespace. This holds also when the files are byte for byte identical |
| usage | 2 | not exactly two arguments (prints `usage: compare-verification-metadata.sh OLD NEW`), or a file that cannot be read (prints `refused: OLD cannot be read` or `refused: NEW cannot be read`) |

Output on standard output, one line each, only with names that passed the format check:

- accepted: `added G:N:V F` for each new record, sorted, plus `schema version changed` if the root element differs;
- refused: one `refused: ‹reason›` line per reason, from this list:
  - `refused: the configuration of OLD is not the allowed one`, `refused: the configuration of NEW is not the allowed
    one` (both, when both heads differ from the constant);
  - `refused: changed checksum G:N:V F (Gradle added also-trust)`, `refused: also-trust for G:N:V F in OLD`;
  - `refused: changed checksum G:N:V F` (a `value` that differs without also-trust), `refused: changed origin G:N:V F`,
    `refused: removed G:N:V F`;
  - `refused: line 812 of NEW does not match the format`, `refused: two checksums for G:N:V F`, `refused: G:N:V twice
    in NEW`, `refused: G:N:V F twice in NEW`;
  - `refused: new checksum for G:N:V F without the origin "Generated by Gradle"`;
  - `refused: the files differ only in order or whitespace`.

The comparison never prints a line of either file, so a crafted file cannot write workflow commands (`::…`) or
markup into a log; names are limited to `[A-Za-z0-9._+-]` before they are printed. Because Gradle writes one element
per line in a fixed order and keeps existing entries (§11, F1), a real update is always a set of whole new
`component` or `artifact` blocks, which this reading accepts.

### 5.4 Results of the script (M5, M13, T6)

| Situation | Local (no option) | `--report DIR` (CI) |
|---|---|---|
| a Gradle call fails (also the settings check of §5.5) | restores `old.xml`, prints "Generation failed; gradle/verification-metadata.xml is unchanged.", exits with Gradle's status | exits with Gradle's status; the job fails without an artifact |
| unchanged | prints "gradle/verification-metadata.xml is unchanged.", exits 0 | `DIR/result` = `unchanged`, exits 0 |
| accepted | prints the `added …` lines and "Review the new checksums with git diff gradle/verification-metadata.xml, then commit the file.", exits 0 | `DIR/result` = `accepted`; `DIR/additions.txt`; `DIR/diff.txt` (`diff -u`, labels `committed` and `generated`); exits 0 |
| refused | copies the new file to `build/verification-metadata/refused.xml`, restores `old.xml`, prints the `refused: …` lines and "The update was refused (dependency-verification M5). gradle/verification-metadata.xml is unchanged; the refused file is build/verification-metadata/refused.xml.", exits 1 | `DIR/result` = `refused`; `DIR/reasons.txt`; `DIR/diff.txt`; the generated file stays in place for the upload; exits 0 |
| comparison usage error | as refused, with the comparison's message | `DIR/result` = `refused`; that reason in `DIR/reasons.txt`; `DIR/diff.txt` as for refused when both files exist, otherwise an empty one; exits 0 |

`DIR/result` = `refused` always comes with `DIR/diff.txt`.

In local mode, a `trap` on `EXIT`, set after step 2, restores `old.xml` whenever the script ends before step 5 has
a result (a failed Gradle call, an interrupt); the results above then decide. Checksums generated locally come from the maintainer's Gradle cache; CI's build of the resulting pull request
downloads with an empty cache whenever the build files changed (the cache key of `setup-gradle` hashes them), so a
local artifact that differs from the repository's fails that build.

### 5.5 The settings check (M1, M21, T18)

The root `settings.gradle.kts` reads the mode Gradle runs the build with and fails unless it is strict:

```kotlin
import org.gradle.api.artifacts.verification.DependencyVerificationMode

pluginManagement {
    // … the filters of §3
}

// Dependency verification is strict in every build: on the command line, in Android Studio and in CI
// (dependency-verification M1, M21, T18). Gradle's effective mode covers every way of setting it.
// --write-verification-metadata keeps the mode strict, so the generation passes this check.
val dependencyVerificationMode = gradle.startParameter.dependencyVerificationMode
if (dependencyVerificationMode != DependencyVerificationMode.STRICT) {
    throw GradleException(
        "Dependency verification must be strict (dependency-verification M1), but this build runs with " +
            "--dependency-verification=${dependencyVerificationMode.name.lowercase()}. Remove the option or the " +
            "property org.gradle.dependency.verification wherever it is set (command line, gradle.properties of " +
            "the project or of the Gradle user home, GRADLE_OPTS, JAVA_OPTS) and run again."
    )
}

dependencyResolutionManagement {
    // … the filters of §3
}
```

`StartParameter.getDependencyVerificationMode()` is public API since Gradle 6.2 and returns
`org.gradle.api.artifacts.verification.DependencyVerificationMode` (`STRICT`, `LENIENT`, `OFF`)
([Gradle 9.9.2 Javadoc, `StartParameter`](https://docs.gradle.org/9.9.2/javadoc/org/gradle/StartParameter.html)).

**When it runs.** Gradle evaluates `pluginManagement` first and then the rest of the settings script. The root
settings file has no `plugins {}` block, so the check runs before `buildSrc` is built and before any project's
plugins are resolved: a failing check resolves no plugin and no dependency. It runs on every build of the app's
build: every Gradle task, an Android Studio sync, and each Gradle call of the generation.

**The generation.** `--write-verification-metadata` does not change the mode. Gradle keeps it at strict and, for
that run, writes the metadata file instead of failing on missing or different checksums. The generation therefore
needs no exception: it passes the check with the default mode, and it fails like any build when someone adds
`-F lenient` or sets the property.

**What it covers.** Verified with Gradle 9.9.2 in the sandbox on a small build with a metadata file, printing the
mode from the settings script:

| How the mode is set | Effective mode | Result with the check |
|---|---|---|
| nothing (the metadata file exists) | `STRICT` | passes |
| `--write-verification-metadata sha256` | `STRICT` | passes; a wrong checksum gets an `also-trust`, the build passes |
| `--dependency-verification=lenient`, `-F off`, and `-F lenient` together with `--write-verification-metadata sha256` | `LENIENT`, `OFF` | fails with the error above |
| `-Dorg.gradle.dependency.verification=lenient` on the command line, in `GRADLE_OPTS`; `=off` in `JAVA_OPTS` | `LENIENT`, `OFF` | fails |
| `org.gradle.dependency.verification=lenient` and `org.gradle.dependency.verification lenient` in the root `gradle.properties`; `=lenient` in the Gradle user home's `gradle.properties` | `LENIENT` | fails |
| `systemProp.org.gradle.dependency.verification=lenient` or `-Dorg.gradle.dependency.verification=lenient` in `org.gradle.jvmargs` of `gradle.properties`; `-Porg.gradle.dependency.verification=lenient`; `=lenient` in `buildSrc/gradle.properties` | `STRICT` | passes: these do not set the mode; with the first two, a wrong checksum still failed the build |

`buildSrc` runs with the root build's mode (with `-F lenient` its settings script saw `LENIENT` too), so it needs no
check of its own. With `--configuration-cache`, a run with another mode evaluated the settings script again and
failed. The two test apps are separate builds without verification (M20) and get no check.

**Errors.** A mode other than strict is fatal and not recoverable by the build: Gradle stops at the settings file
with the message above, before any task runs, and exits non-zero. The caller gets a failed build: the command line
and Android Studio show "What went wrong" with the message, a CI step fails with Gradle's log, and the generation
restores the previous file (§5.4). Nothing else is logged. The settings check, like the canary of §5.6, guards
against losing verification by mistake; a pull request that removes either is visible in its review.

### 5.6 The canary (M21, T19)

The step in `build-apk.yml` (§7.1):

```yaml
      # A wrong checksum must fail the build (dependency-verification M21, T19). Before the dev keystore is decoded.
      - name: Verification canary
        run: .github/workflows/verification-canary.sh
```

`verification-canary.sh` (`#!/usr/bin/env bash`, `set -euo pipefail`, `export LC_ALL=C`; runs on Linux and macOS).
Its header comment names M21 and T19 and says that it changes nothing in the checked-out tree. No arguments; any
argument prints the usage and exits 2. Inputs: `RUNNER_TEMP` (optional; otherwise `TMPDIR` or `/tmp`).

1. Change to the repository root (`git rev-parse --show-toplevel` from the script's directory). Create a work folder
   with `mktemp -d "${RUNNER_TEMP:-${TMPDIR:-/tmp}}/verification-canary.XXXXXX"`; a `trap` on `EXIT` removes it.
2. **The copy.** `mkdir "$work/tree"`, then `git archive --format=tar HEAD | tar -xf - -C "$work/tree"`. The copy is the checked-out commit
   (in CI, the working tree equals it; locally, uncommitted changes are not in it). The checked-out tree, its
   `gradle/verification-metadata.xml` and its `build/` folders are never written.
3. **The wrong checksum.** One `awk` program over `$work/tree/gradle/verification-metadata.xml` writes a new file in
   the work folder, which then replaces the copy's file: inside
   `<component group="com.android.tools.build" name="gradle" version="…">`, in every `<artifact name="gradle-….jar">`,
   the `value` of the `sha256` line becomes 64 zeros. Every other line stays as it is, also the POM and the module
   file of the plugin. The program counts the replaced values. Every build resolves the Android Gradle plugin's jar
   when it configures the root project (the root `build.gradle.kts` declares it with `apply false`), so the wrong
   value is on the path of every build, whichever versions the file lists. If the file is missing or the count is 0: `::error::The verification canary found no SHA-256 of
   the Android Gradle plugin's jar (com.android.tools.build:gradle) in gradle/verification-metadata.xml.`, exit 1,
   Gradle does not run.
4. **The build.** `./gradlew --no-daemon help` in `$work/tree`, standard output and error into `$work/gradle.log`,
   with its exit status kept. The log is then printed between `::group::Gradle output of the canary build` and
   `::endgroup::`. The step's environment has no secret; the job's `HAS_DEV_KEY` and `APPLICATION_ID` are not
   secrets.
5. **The result:**

   | Build | Output | Result |
   |---|---|---|
   | failed | contains `Dependency verification failed` and `(com.android.tools.build:gradle:` (`grep -qF` each) | `::notice::The verification canary passed: Gradle refused a wrong checksum of the Android Gradle plugin.`, exit 0 |
   | passed | — | `::error::The verification canary failed: a build with a wrong checksum of the Android Gradle plugin passed, so Gradle does not verify dependencies.`, exit 1 |
   | failed | anything else | `::error::The verification canary failed: the build with a wrong checksum failed for another reason. See the Gradle output above.`, exit 1 |

   Gradle 9.9.2 reports the wrong checksum as "Dependency verification failed for configuration 'classpath'" and
   "One artifact failed verification: gradle-9.5.3.jar (com.android.tools.build:gradle:9.5.3) from repository
   Google" (checked in the sandbox on a scratch copy of this change's tree with a generated metadata file,
   `./gradlew --offline --no-daemon help`).

**A plugin version the file lacks.** When the commit updates the Android Gradle plugin and its checksums are not in
the file yet (a Dependabot pull request before the deps-verify branch), the copy's build fails on the missing
checksum of the new jar, with both texts. The canary then passes, which is right, because Gradle did verify; the real
build fails on the same missing checksum.

**Errors.** Every failure of the canary is fatal for the job `build`: the step fails, the later steps do not run, so
the run uploads no APK; the `reports` upload still runs (`if: always()`). A build that fails for another reason, for
example a network error while downloading the plugin, is reported as such and not as a passed canary; a re-run
repairs a transient one. A failure of `git archive`, `tar`, `mktemp` or `awk` ends the script through `set -e` with
the tool's message, exit status non-zero.

**Cost.** The canary builds `buildSrc` once more, in the copy, and resolves the plugin, which the real build then
finds in the Gradle home. In the sandbox, with a warm Gradle home, it took 12 seconds.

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
          docs/scripts/verification-metadata-test.sh
          .github/workflows/push-verification-metadata-test.sh
          .github/workflows/verification-canary-test.sh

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
        env:
          PR_AUTHOR: ${{ github.event.pull_request.user.login }}
          HEAD_REF: ${{ github.event.pull_request.head.ref }}
          HEAD_REPO: ${{ github.event.pull_request.head.repo.full_name }}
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

`report-verification-metadata.sh DIR` (`set -euo pipefail`, `export LC_ALL=C`). Its header comment lists the inputs
`GITHUB_OUTPUT`, `GITHUB_STEP_SUMMARY`, `GITHUB_REPOSITORY`, `PR_AUTHOR`, `HEAD_REF` and `HEAD_REPO`. The pull
request is a **Dependabot pull request** when `PR_AUTHOR` is `dependabot[bot]`, `HEAD_REF` starts with `dependabot/`
and `HEAD_REPO` equals `GITHUB_REPOSITORY`: the same test as the push job's `if:` without the `changed` output.

| `DIR/result` | Outputs | Summary (only into `GITHUB_STEP_SUMMARY`) | Annotation | Exit |
|---|---|---|---|---|
| `unchanged` | `changed=false` | "verification-metadata.xml is current." | `::notice::` with that text | 0 |
| `accepted` | `changed=true` | the `added …` lines; the artifact name; for a Dependabot pull request "The job push verification metadata pushes it to a deps-verify branch."; otherwise "Commit it, or run docs/scripts/update-verification-metadata.sh."; then the diff | `::warning::verification-metadata.xml is not current: ‹n› new checksums. See the job summary.` | 0 |
| `refused` | `changed=true` | "Refused (dependency-verification M5):" and the `refused: …` lines, then the diff | `::error::The generated verification-metadata.xml was refused: ‹n› reasons. See the job summary.` | 1 |
| missing or other | none | — | `::error::No result from the generation.` | 1 |

The diff goes only into the summary file, never to the log. It is fenced with a run of backticks one longer than the
longest run of backticks in the diff (at least three), and cut after 3,000 lines or 900 KiB, whichever comes first,
at a line boundary, with a last line "… ‹n› more lines; download the artifact verification-metadata.". That keeps
the summary under GitHub's 1 MiB limit also for a crafted file with long lines.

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
     If the tip's tree equals the new tree: notice "deps-verify/‹branch› is up to date.", exit 0.
   - **It exists, and the update would change workflow files:** `git diff --name-only ‹tip› ‹new tree›` names a path
     under `.github/workflows/`. This happens when `main`'s workflow files changed before Dependabot rebased.
     `GITHUB_TOKEN` cannot push a commit that creates or updates a workflow file, so the branch is **recreated**: the
     commit's only parent is `HEAD_SHA`, as for a new branch, and step 10 deletes the old branch first.
   - **It exists, otherwise:** the parents are the tip and, unless `git merge-base --is-ancestor "$HEAD_SHA" ‹tip›`,
     also `HEAD_SHA`.
9. **The commit,** with `git commit-tree`, message:

   ```
   build(deps): verification metadata for ‹HEAD_REF›

   Adds the checksums that Dependabot's update needs (spec dependency-verification).

   Dependabot-Head: ‹HEAD_SHA›
   Dependabot-PR: #‹PR_NUMBER›
   Workflow-Run: ‹GITHUB_SERVER_URL›/‹GITHUB_REPOSITORY›/actions/runs/‹GITHUB_RUN_ID›
   ```

10. **Push** `git push --quiet origin "‹commit›:$target"`, without `--force`: a new branch, or a fast-forward because
    the old tip is a parent. When step 8 chose to recreate, the script first runs `git push --quiet origin --delete
    "$target"`; if that fails, error with git's message, exit 1, nothing changed. If the push after a successful
    delete fails, the error says "deps-verify/‹branch› was deleted but not recreated: ‹git's message›. Re-run this
    job; it creates the branch anew.", exit 1. Any other rejected push (a race with another run, a rule) is an error
    with git's message, exit 1.
11. **Summary:** the branch, the `added …` lines, and the link "Open a pull request" to
    `‹GITHUB_SERVER_URL›/‹GITHUB_REPOSITORY›/compare/‹BASE_REF›...deps-verify/‹HEAD_REF›?expand=1`, plus one of:
    - after an update: "If a pull request from this branch is already open, it now has this commit; GitHub holds its
      new runs until someone with write access selects *Approve workflows to run*, because the push was made with
      GITHUB_TOKEN.";
    - after a recreation: "deps-verify/‹branch› was deleted and pushed anew, because main's workflow files changed and
      GITHUB_TOKEN cannot push that change as an update. Deleting the branch closed any pull request opened from it.
      Open a new one with the link."

**Why a merge and no force-push (M11).** Dependabot usually rebases, so its new head is not a descendant of the
deps-verify branch. A commit whose tree is Dependabot's new head plus the new file, with the old tip as a parent,
gives the branch exactly the content a rebase would, keeps an open pull request's review history, and is a
fast-forward. The pull request's diff against `main` shows Dependabot's change and the metadata file. Merged with
*Squash and merge*, as #10–#16 were, `main` gets one commit; a merge commit would keep Dependabot's superseded commit
in the history, which changes nothing in the tree. A force-push is therefore never needed, and the script has no
`--force`.

**Why delete and recreate when the update would change workflow files (M11).** M11 allows two behaviours when a
normal push is not possible: delete the branch and push it fresh, or fail and tell the maintainer to delete it and
re-run. Both need the same check in step 8, decided before any push, because git's message for a refused push is not
a stable interface. Recreating then adds one delete push and reuses the commit of a new branch, which step 8 already
builds; failing adds an error text and leaves the delete and the re-run to the maintainer. The two are equally
complex to implement, so the job deletes and recreates, as M11 prescribes for that case. The recreated branch's only
new commit changes only the metadata file, which is the same push as the first one for a Dependabot pull request
(§11, F6). The check compares the tip with the new tree, so it also recreates when GitHub would have accepted the
merge; that costs the maintainer a new pull request and nothing else.

**What the maintainer then does.** Opens the pull request with the link, reviews the new checksums, waits for CI
(which runs as the maintainer's pull request, with the dev key, M10), and merges. Dependabot then closes its own pull
request once `main` has the versions; if it does not, the maintainer closes it. The maintainer deletes the
deps-verify branch with the merge (or GitHub does, if *Automatically delete head branches* is on).

### 6.4 Errors of the CI jobs

| Operation | Failure | Kind | Result | Logged |
|---|---|---|---|---|
| script tests (job 1) | a test fails | fatal | job 1 fails; push job skipped | the test's message |
| generation (job 1) | Gradle fails (build, tests, lint, resolution, a missing filter group, the settings check of §5.5) | fatal | job 1 fails, no artifact | Gradle's output |
| report (job 1) | refused | fatal, after the upload | job 1 red, artifact uploaded, push job skipped | `::error::` count; reasons in the summary |
| report (job 1) | accepted | not a failure | job 1 green with a warning; artifact | `::warning::` |
| clone or checkout of the base scripts (job 2) | network, auth | fatal | job fails, nothing pushed | git's message |
| artifact download | missing, no permission | fatal | job fails, nothing pushed | `::error::` with `gh`'s message |
| artifact validation, input validation | anything outside §6.3 steps 1 and 3 | fatal | job fails, nothing pushed | `::error::` naming the rule, never the content |
| Dependabot branch moved or deleted | stale run | recoverable | job green, nothing pushed; the newer run pushes | `::notice::` |
| comparison | unchanged | not a failure | job green, nothing pushed | `::notice::` |
| comparison | refused or usage | fatal | job fails, nothing pushed | `::error::` count; reasons in the summary |
| deps-verify tip not made by this job | maintainer pushed to it | fatal | job fails, branch unchanged | `::error::` with the text of step 8 |
| update would change workflow files | `main`'s workflow files changed | recoverable | branch deleted and recreated, job green | `::notice::` with the recreation text of step 11 |
| delete of the deps-verify branch | rejected | fatal | job fails, branch unchanged | `::error::` with git's message |
| push after the delete | rejected | fatal | job fails, branch gone; a re-run creates it | `::error::` with the text of step 10 |
| push | rejected | fatal | job fails | `::error::` with git's message |

A fatal error of job 2 leaves at most one half-done state: a deps-verify branch deleted for recreation and not
pushed again, which a re-run of the job repairs. Every other write is the final push of one ref.

## 7. Secrets in `build-apk.yml` (M15–M18, T10–T12, T17)

### 7.1 `build-apk.yml` (M15–M17, M21, T10, T19)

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
  - *Verification canary* (§5.6), new, right after `setup-gradle` and before *Check the configuration*, so it runs on
    every push, pull request and manual run, and before the dev keystore is decoded into `RUNNER_TEMP`. Only `build`
    has it: `build-nolog` builds the same commit in the same run.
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
| `GITHUB_TOKEN` cannot be given the *Workflows* permission, which a token needs to create or update a file under `.github/workflows/` | [Workflow syntax, `permissions`](https://docs.github.com/en/actions/reference/workflows-and-actions/workflow-syntax#permissions): the list of `GITHUB_TOKEN` scopes has no `workflows`; [Permissions required for GitHub Apps, "Workflows"](https://docs.github.com/en/rest/authentication/permissions-required-for-github-apps#repository-permissions-for-workflows) |
| Deleting a branch closes the open pull requests whose head it is | [Creating and deleting branches within your repository, "Deleting a branch"](https://docs.github.com/en/pull-requests/collaborating-with-pull-requests/proposing-changes-to-your-work-with-pull-requests/creating-and-deleting-branches-within-your-repository#deleting-a-branch) |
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
  what is verified (SHA-256 of every artifact, POM and module file, the app's build including `buildSrc`, strict
  everywhere; sources and javadoc trusted) and what is not (the Android SDK packages, the Gradle distribution, pinned
  by `distributionSha256Sum`, the Java toolchain, and the two test apps under `tools/test-apps/`, which have the same
  repository filters but no verification yet, M20); what a missing checksum looks like (Gradle's "Dependency
  verification failed" and the report under `build/reports/dependency-verification/`); the repository filters and the
  rule for a new Google-only group, which needs a line in the root and in both test apps' settings files (M8, M20);
  how to update (`docs/scripts/update-verification-metadata.sh`, its five calls, review with `git diff`, commit) and
  the refusal rules, including the allowed head and that changing it is one reviewed commit of the constant in
  `compare-verification-metadata.sh` and the file together; the settings check (every build fails unless the mode is
  strict, however it was set, also locally and in Android Studio; there is no lenient escape) and the canary; the CI
  jobs, the Dependabot flow (deps-verify branch, "Open a pull request", approval of runs after an update, recreation
  of the branch when `main`'s workflow files changed); and the rules of §7.3 including the step after the repository
  is public.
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
  environment of this file; the build fails when the verification mode is `lenient` or `off`, so neither is a way
  around a missing checksum.
- **`tools/test-apps/README.md`, *Building and installing*:** one paragraph: the test apps use the same repository
  filters as the app (dependency-verification M20), but Gradle does not verify their dependencies, because the root
  `gradle/verification-metadata.xml` does not apply to a separate build; verification follows when CI builds them.
- **`TESTS.md`:** checks 336–347 with ⬜ and a summary line for this feature.

## 10. Testing (T14)

| What | How | Where |
|---|---|---|
| The comparison | `docs/scripts/verification-metadata-test.sh`: fixtures written inline with `cat <<'EOF'`, each case runs the comparison and checks exit status and output. Cases: identical, valid (0); a new component (10, its `added` lines); a new artifact in an existing component (10); only the root element's schema version (10, `schema version changed`); a changed checksum `value` (1, `refused: changed checksum G:N:V F`); a removed entry (1); `also-trust` in NEW, in Gradle's three-line form (1, `refused: changed checksum G:N:V F (Gradle added also-trust)`); `<pgp>` (1); a new `<trust>` rule in NEW only (1, `…of NEW is not the allowed one`); with **byte-identical** OLD and NEW fixtures, each exit 1 with the reasons for both files: the same `<trust group=".*" regex="true"/>` rule (both configuration reasons), `verify-metadata` false (both configuration reasons), `<ignored-keys>` (both configuration reasons), and an `also-trust` (`refused: changed checksum G:N:V F (Gradle added also-trust)` and `refused: also-trust for G:N:V F in OLD`); `verify-signatures` true (1); a new header comment (1); a new checksum with another origin (1); a duplicated component (1); two `sha256` lines for one file (1); a `\r` (1); a reordered file (1); a line starting with `::` (1, and the output does not contain `::`); a 63- and a 65-character checksum (1); one argument (2) | job 1, and by hand on Linux and macOS |
| The settings check | the commands of acceptance criterion 10 on the change's tree: `-F lenient`, `--dependency-verification=off` and `-Dorg.gradle.dependency.verification=lenient` fail with the message of §5.5 before `buildSrc` is built; `--write-verification-metadata sha256 help` passes; the generation (§5.1) runs through it | the implementation (task 1, task 5), check 338 |
| The canary | `.github/workflows/verification-canary-test.sh`: a temporary git repository with a committed metadata fixture (an aapt2 component and an Android Gradle plugin component with its jar, POM and module file) and a committed, executable stub `gradlew`. The stub checks in the copy that the plugin jar's `sha256` is 64 zeros and the POM's and the module file's are unchanged (otherwise it exits 0), then acts by `CANARY_STUB`. Cases: the stub prints both texts and exits 1 (0, the notice; the repository's file and `git status --porcelain` unchanged; the work folder removed); the stub exits 0 (1, the "passed" error); the stub prints `Could not resolve` and exits 1 (1, "another reason"); the stub prints only `Dependency verification failed` and exits 1 (1, "another reason"); a fixture without the plugin component (1, "found no SHA-256", the stub not started); an argument (2) | job 1, and by hand |
| The canary on the real build | `.github/workflows/verification-canary.sh` on the change's tree (acceptance criterion 11) | the implementation (task 1), every *build* run |
| The push | `.github/workflows/push-verification-metadata-test.sh`: a bare repository as `origin` in a temporary folder, with `main` holding a metadata file and a `dependabot/gradle/test` branch; the script runs with `REPO_DIR`, `ARTIFACT_DIR` and fake `GITHUB_*` values. Cases: new branch (one commit, parent = Dependabot's head, only the metadata file changed); the same run again (up to date, no new commit); Dependabot rebased (fast-forward with two parents, tree = new head plus the file); Dependabot rebased onto a `main` whose `.github/workflows/` changed (the branch is deleted and recreated: one commit, parent = the new head, the recreation text in the summary); a tip by another author (exit 1, branch unchanged); Dependabot's branch moved (exit 0, nothing pushed); a refused artifact (exit 1, nothing pushed); an artifact folder with two files (exit 1); an invalid `HEAD_REF` (exit 1) | job 1, and by hand |
| The generation and the filters | the gate below from an empty Gradle home, and the script run twice (acceptance criteria 1, 2) | the implementation, CI's *build* job |
| The workflows | `actionlint` and `check-jsonschema --builtin-schema vendor.github-workflows` on both workflows, when available; the checks of acceptance criteria 6 and 7 with `grep` | the implementation |
| GitHub behaviour, Android Studio, macOS | checks 336–347 | GitHub, the maintainer's Mac |

The gate is the project's: `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug`, now with
verification on. No Gradle test is added: the scripts need Bash, and the gate also runs on Windows for forks.

## 11. Facts to verify first (T16)

| # | Fact | If it does not hold |
|---|---|---|
| F1 | With an existing file, `--write-verification-metadata sha256` does not fail on missing checksums, keeps the header comment and `<configuration>` byte for byte and writes schema version 1.4, keeps entries the build no longer uses, and gives a byte-identical file when nothing is new | if Gradle removes unused entries or writes another head than the allowed one, every update would be refused: stop and ask the maintainer |
| F2 | The filters of §3 resolve every configuration of §5.1 and of the gate, `buildSrc`'s `kotlin("jvm")` plugin and its dependencies resolve from Maven Central, and both test apps' `assembleDebug` resolves with the same filters | a group used by the build or by a test app that exists only on Google Maven, or only on the Plugin Portal, needs a filter line that M6 does not list: stop and ask the maintainer |
| F3 | `resolveAapt2AllOs` makes Gradle record the `-osx.jar` and `-windows.jar` in the aapt2 component, and the root project resolves through the settings repositories | if Gradle does not record detached configurations of an init script, register the task in `app/build.gradle.kts` behind the same property instead, with the same name and checks |
| F4 | The AboutLibraries plugins' own dependencies (other groups) resolve from Maven Central | as F2 |
| F5 | `gh auth setup-git` with `GH_TOKEN` lets `git clone`, `fetch` and `push` authenticate, `git push --delete` deletes a branch, and `gh run download` finds an artifact of the same, still running run | verified only on GitHub, in checks 339 and 340; if `setup-git` fails, use `git -c credential.helper='!gh auth git-credential'` on each command instead |
| F6 | GitHub accepts a `GITHUB_TOKEN` push of a new or recreated deps-verify branch whose only new commit changes only the metadata file | verified only on GitHub, in checks 339 and 340 (b); if GitHub refuses it, the job fails with git's message: stop and ask the maintainer |
| F7 | On the change's tree, with the filters and the generated file, the settings check lets the gate and every Gradle call of §5.1 pass, `-F lenient help` fails at the check, and the canary passes with the two texts of §5.6 | if the canary's build fails with other texts for the wrong checksum, or the check stops a call of §5.1: stop and ask the maintainer |

## 12. Manual checks

Checks 336–347 of [device-test.md](device-test.md) need GitHub, a Dependabot pull request and the maintainer's Mac;
none needs a phone. Checks 336–338 run on the maintainer's Mac on this change's branch before the merge; the others
need this change on `main`.
