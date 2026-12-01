# Requirements: dependency verification and repository filtering

Related: [design](design.md) · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md)

## Introduction

Before this change, Gradle took every dependency and plugin from whichever repository answered first
(`google()`, `mavenCentral()`, the Gradle Plugin Portal) and checked none of them. After this change, Gradle checks the
SHA-256 of every artifact, POM and Gradle module file the build resolves against a committed file,
`gradle/verification-metadata.xml`, in strict mode, and each group comes from one repository only. The build itself
fails when Gradle runs with another verification mode, and a CI step proves on every build run that a wrong checksum
fails the build. Because Dependabot changes versions but not that file, CI regenerates the file on every pull
request and offers it as an artifact; for a Dependabot pull request a separate job, which runs no code of the pull
request, pushes it to a branch from which the maintainer opens a pull request. The workflow stops withholding secrets itself and leaves that to GitHub's rules.
Nothing changes in the app.

The maintainer's decisions are recorded in the [design's decision log](design.md#0-decision-log-authority), which is
the authority.

## Glossary

- **Metadata file:** `gradle/verification-metadata.xml`, the dependency verification file of the app's build,
  including `buildSrc`; the test apps under `tools/test-apps/` are separate builds that it does not cover (M1, M20).
- **Entry:** one checksum in the metadata file: group, name, version, file name and SHA-256.
- **Generation:** running `docs/scripts/update-verification-metadata.sh`, which runs Gradle with
  `--refresh-dependencies --write-verification-metadata sha256` for the task sets of M4 and adds the aapt2 jars of all three operating
  systems (M3, M4, T2, T3).
- **Accepted update:** a generated file that differs from the previous one only by new entries (and, at most, the
  schema version in the root element) (M5, T4).
- **Allowed head:** the lines of the metadata file up to `<components>`: the header comment, the root element and the
  `<configuration>` of T1. The comparison holds it as a constant; only the schema version is variable (T1, T4).
- **Refused update:** any other difference: a changed or removed checksum (including Gradle's `also-trust`), a second
  checksum for a file, a head other than the allowed head in the previous or the generated file (a trust rule, ignored
  keys, signature verification), or any line outside the format (M5, T4).
- **Dependabot pull request:** a pull request whose author is `dependabot[bot]` and whose head branch starts with
  `dependabot/` in this repository (M10, T8).
- **deps-verify branch:** `deps-verify/‹Dependabot's branch›`, the branch the push job writes (M10, T9).
- **Effective mode:** the dependency verification mode Gradle runs the build with,
  `gradle.startParameter.dependencyVerificationMode`, whichever way it was set (M21, T18).
- **Canary:** the step *Verification canary* of `build-apk.yml`'s job `build`, which builds a temporary copy of the
  repository with a deliberately wrong checksum (M21, T19).
- **Key flag:** `HAS_DEV_KEY`, a job-level value in `build-apk.yml` that is `true` when the run has the
  `KELTKEY_DEV_KEYSTORE_BASE64` secret (M17, T10).

## Requirements

### Requirement 1: Verification

1. THE build SHALL verify the SHA-256 of every resolved artifact, POM and Gradle module file against the metadata
   file, with no PGP signature verification (M1, T1).
2. Verification SHALL be strict in every environment: on the command line, in Android Studio and in CI. There SHALL
   be no lenient escape, also not locally (M1, M21, T1, T18).
3. THE root `settings.gradle.kts` SHALL fail every build of the app's build (including `buildSrc`, an Android Studio
   sync and the generation's `--write-verification-metadata` calls) WHEN the effective mode is not strict, with an
   error that names the mode, before any plugin of the build is resolved (M1, M21, T18).
4. `-sources.jar` and `-javadoc.jar` files SHALL be trusted without a checksum; THE metadata file SHALL contain no
   other trust rule, no ignored key and no key server (M2, T1).
5. THE metadata file SHALL hold the checksums of the aapt2 jars for Linux, macOS and Windows of every aapt2 version it
   lists (M3, T3).
6. THE job `build` of `build-apk.yml` SHALL run the canary on every run, before the dev keystore is decoded. THE
   canary SHALL build a temporary copy of the commit in which the checksum of the Android Gradle plugin's jar is
   wrong, SHALL never change the checked-out tree, and SHALL succeed only WHEN that build fails with Gradle's
   dependency verification error for that jar (M21, T19).

### Requirement 2: Repository filtering

1. In `pluginManagement` and in `dependencyResolutionManagement` of `settings.gradle.kts`, groups matching
   `androidx\..*` or `com\.android(\..*)?` SHALL come only from `google()`, and `google()` SHALL serve nothing else
   (M6, T5).
2. In `pluginManagement` only, the groups `com.mikepenz.aboutlibraries.plugin` and
   `com.mikepenz.aboutlibraries.plugin.android` SHALL come only from the Gradle Plugin Portal, and the portal SHALL
   serve nothing else (M6, T5).
3. Every other group SHALL come from `mavenCentral()`. `FAIL_ON_PROJECT_REPOS` SHALL stay (M6, T5).
4. `buildSrc` SHALL take its plugins from `mavenCentral()` through a new `buildSrc/settings.gradle.kts` (M7, T5).
5. THE filters SHALL name only groups the build uses, and `TECHNICAL.md` SHALL state that a new group that exists only
   on Google Maven needs a filter line when it is added (M8, T15).
6. THE `settings.gradle.kts` of `tools/test-apps/probe` and of `tools/test-apps/slot-occupier` SHALL have the same
   filter blocks as the root `settings.gradle.kts`; `TECHNICAL.md` and `tools/test-apps/README.md` SHALL state that
   the test apps are filtered but not verified (M20, T5, T15).

### Requirement 3: Generation and refusal

1. `docs/scripts/update-verification-metadata.sh` SHALL regenerate the metadata file for the task sets `help`,
   `assembleDev`, `testDevDebugUnitTest`, `lintDevDebug`, `LOGGING=off assembleDev` and `LOGGING=off assembleRelease
   bundleRelease`, plus the aapt2 jars of all three operating systems (M3, M4, M13, T2, T3).
2. THE script SHALL accept an accepted update and refuse a refused update (M5, M13, T4).
   A head other than the allowed head, or an also-trust, SHALL be refused also when the previous file already has it,
   including when the previous and the generated file are byte for byte identical (T4).
   Gradle's `also-trust` SHALL be reported as a changed checksum that names the entry (M5, T4).
3. On a refused update, run locally, THE script SHALL restore the previous file, keep the refused one under
   `build/verification-metadata/`, name every reason and exit with status 1 (M5, T6).
4. THE same comparison SHALL decide in the local script, in the job *verification metadata* and in the job *push
   verification metadata* (M5, M13, T4).
5. THE comparison SHALL print no content of the compared files other than names that passed its format check (T4).
6. There SHALL be no separate apply script (M13).

### Requirement 4: The job *verification metadata*

1. THE job SHALL run on every `pull_request` event, with a token that can only read contents and with no secret
   (M9, T7).
2. THE job SHALL regenerate the metadata file on the pull request's head commit and compare it with that commit's file
   (M9, T7).
3. WHEN the files differ, THE job SHALL upload the generated file as the artifact `verification-metadata` and write the
   diff to its job summary (M9, T7).
4. WHEN the update is refused, THE job SHALL fail with an error annotation that names the number of reasons, after the
   upload, and list every reason in its summary (M5, M9, T7).
5. WHEN the files are equal, THE job SHALL pass without an artifact (T7).

### Requirement 5: The job *push verification metadata*

1. THE job SHALL run only for a Dependabot pull request of this repository, only after *verification metadata*
   succeeded and only when that job reported a difference (M10, T8).
2. THE job's token SHALL have `contents: write` as its only write permission, plus `actions: read` to download the
   artifact; the job SHALL reference no secret other than its token and SHALL have no `pull-requests` permission
   (M10, T8).
3. THE job SHALL run no code of the pull request, no Gradle and no action; its scripts SHALL come from the pull
   request's base commit (M10, T8).
4. THE job SHALL treat the artifact as data: exactly one regular file named `verification-metadata.xml`, at most
   16 MiB, and an accepted update against the file of Dependabot's head commit; anything else SHALL fail the job
   without a push (M10, T9).
5. THE job SHALL push one commit that changes only the metadata file, on the deps-verify branch, based on Dependabot's
   head commit, and SHALL NOT create a pull request (M10, T9).
6. THE job's summary SHALL link to GitHub's page for opening a pull request from the deps-verify branch (M10, T9).
7. WHEN Dependabot has updated its branch, THE job SHALL update the deps-verify branch with a new commit that keeps
   the previous tip as a parent; WHEN that update would change a file under `.github/workflows/`, THE job SHALL
   instead delete the deps-verify branch and push it anew, based on Dependabot's head commit, and its summary SHALL say
   that a pull request from the old branch was closed. THE job SHALL never force-push (M11, T9).
8. WHEN the deps-verify branch's tip was not created by this job, THE job SHALL leave the branch unchanged and fail
   (T9).
9. WHEN Dependabot's branch no longer points at the run's head commit, THE job SHALL push nothing and pass (T9).

### Requirement 6: Secrets in `build-apk.yml`

1. THE workflow SHALL pass the secrets directly, without the pull-request condition that withheld them (M15, T10).
2. THE steps *Check the configuration*, *Prepare the debug keystore*, *Check the signing certificate* and the APK
   upload SHALL decide by the key flag (M17, T10, T11).
3. *Check the configuration* SHALL run on every push and manual run, and on a pull request run that has the keystore
   secret (M17, T10).
4. A pull request run without the keystore secret SHALL build key-less, test, lint, upload the reports and upload no
   APK (M15, T10).
5. THE reports artifact SHALL include Gradle's dependency verification report (T10).

### Requirement 7: Rules and settings

1. No workflow SHALL accept a ref, a SHA or a pull request number as input and check it out; `workflow_dispatch`
   SHALL run only on branches and tags of this repository and the build SHALL check out exactly the dispatched ref
   (M18, T17).
2. THE Dependabot secrets store SHALL stay empty; THE repository setting *Allow GitHub Actions to create and approve
   pull requests* SHALL stay off; while the repository is private, the fork pull request settings *Send write tokens
   to workflows from pull requests* and *Send secrets to workflows from pull requests* SHALL stay off (M10, M15, T17).
3. `TECHNICAL.md` SHALL state these rules, the accepted risks of M12 and M16, and the step for after the repository is
   public: a ruleset on `main` that requires one approval with only the maintainer as bypass actor (M12, T15, T17).

### Requirement 8: Dependabot

1. Both update entries of `.github/dependabot.yml` SHALL have a cooldown of 7 days for version updates; security
   updates SHALL not be delayed (M14, T13).

### Requirement 9: Documentation and gate

1. `TECHNICAL.md`, `FORKING.md` and `.kiro/steering/keltkey-build-env.md` SHALL be updated per design §9 (T15).
2. THE gate of design §10 SHALL pass with the metadata file in place, with no lint baseline or suppression added.

## Non-functional requirements

1. THE local scripts SHALL run with the Bash 3.2 and the BSD tools of macOS as well as with GNU tools on Linux (T2,
   T4).
2. A build whose dependencies are all listed SHALL not need network access for verification (M1).

## Acceptance criteria

1. With the metadata file committed, `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug`,
   `LOGGING=off ./gradlew --no-daemon assembleDev` and the release command of design §5.1 pass from an empty Gradle
   home (`GRADLE_USER_HOME` pointing to a new folder).
2. A second run of `docs/scripts/update-verification-metadata.sh` right after the first reports "unchanged" and
   leaves the file byte for byte as it was.
3. The metadata file lists `aapt2-‹version›-linux.jar`, `-osx.jar` and `-windows.jar` for the build's aapt2 version.
4. The `<configuration>` section of the metadata file holds `verify-metadata` true, `verify-signatures` false and
   exactly the two trust rules of M2.
5. `docs/scripts/verification-metadata-test.sh`, `.github/workflows/push-verification-metadata-test.sh` and
   `.github/workflows/verification-canary-test.sh` pass.
6. `build-apk.yml` no longer contains `github.event.pull_request.head.repo.full_name` or
   `github.event.pull_request.user.login`; `verification-metadata.yml` has no `uses:` in the job
   `push-verification-metadata`; no `run:` of either workflow contains `${{`.
7. Every `uses:` in the workflows is pinned to a full commit SHA.
8. Checks 336–347 are in `device-test.md` and `TESTS.md`.
9. `./gradlew --no-daemon -p tools/test-apps/probe assembleDebug` and the same for `tools/test-apps/slot-occupier`
   pass from an empty Gradle home.
10. `./gradlew --no-daemon -F lenient help`, `./gradlew --no-daemon --dependency-verification=off help` and
    `./gradlew --no-daemon -Dorg.gradle.dependency.verification=lenient help` each fail with the error of design §5.5
    before `buildSrc` is built; `./gradlew --no-daemon --write-verification-metadata sha256 help` passes the check.
11. `.github/workflows/verification-canary.sh`, run from the repository root of the change's tree, exits 0 and
    leaves `git status --porcelain` empty.

## Out of scope

- PGP signature verification and a committed keyring (M1).
- Verification of the Android SDK, platform and build tools, of the Gradle distribution (already pinned by
  `distributionSha256Sum`) and of the Java toolchain download.
- Removing entries that the build no longer uses; the metadata file only grows until someone prunes it by hand in a
  reviewed commit.
- Creating pull requests from a workflow, and any PAT or GitHub App key (M10).
- The ruleset on `main` itself; it is a step after the repository is public (M12).
- Deleting stale deps-verify branches; the maintainer deletes them by hand. (The push job deletes a deps-verify branch
  only to recreate it, M11.)
- Dependency verification of the test apps under `tools/test-apps/`; a later change adds it when CI builds them
  (M20).
