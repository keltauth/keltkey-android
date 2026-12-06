# KeltKey — Design: CI release build for Google Play

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [workflow rules](../../steering/keltkey-workflows.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [release-without-logging design](../release-without-logging/design.md) · [signed-build-policy design](../signed-build-policy/design.md) · [post-build-signing design](../post-build-signing/design.md) · [sign-javascript-action design](../sign-javascript-action/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M20**, its technical decisions **T1–T17**. Decisions of
earlier specs are always qualified with their spec folder name. In the workflow, the scripts and the action of this
change, the first citation in a comment is qualified (`play-release-build M5`), and so is any citation of this spec
that follows a citation of another spec in the same comment.

## 0. Decision log (authority)

### Maintainer decisions

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MUST | **A new workflow `.github/workflows/play-release.yml` runs only when a GitHub release is published** (`release: published`). It has no push, pull request, schedule or manual trigger, and no `pull_request_target`. | **release-without-logging M28** and **T11**, as far as CI builds no release; **release-without-logging M16**, as far as the release pipeline, Play tracks and `versionCode` are left to a later change; **signed-build-policy M20**, as far as the release build pipeline is a later change and this spec does not say where `versionCode` lives |
| M2 | MUST | **A tag `vX.Y.Z` (each part 0–99) is a release:** the tagged commit must be on `main` (the workflow checks it and fails otherwise); `LOGGING=off`; `versionName` `X.Y.Z`; `versionCode` `(X·10000 + Y·100 + Z) · 100`. | **release-without-logging M5**, as far as its (a) proposes `versionCode = version × 100 + n` with re-uploads at `n ≥ 1` |
| M3 | MUST | **A tag `diagnostic-N` (N a global counter, only a unique name) is a diagnostic build of any commit on any branch:** `LOGGING=on`; `versionName` `diagnostic-N`; `versionCode` = the `versionCode` of the base release + n. The base release is the most recently published GitHub release with a tag `vX.Y.Z` before this run's release; without one, its `versionCode` counts as 0. n counts the GitHub releases with a tag `diagnostic-*` published after the base release, in publish order, this one included. Only releases published up to this run's release count, for the base release and for n, so a re-run gives the same `versionCode`. n ≥ 1; more than 99 fails. Example: `v1.2.3` → `diagnostic-1` = 1020301, `diagnostic-2` = 1020302, `v1.2.4`, `diagnostic-3` = 1020401. Any other tag form fails. | **release-without-logging M4**, as far as a diagnostic build is a release build of the same commit as its release; **release-without-logging M5**, as far as its (a) requires a diagnostic build's `versionCode` to be below the next release's and the diagnostic build to share the release's `versionName` |
| M4 | MUST | **The assumption is documented:** every release tag is uploaded to Google Play before the next diagnostic build. Diagnostic builds after it get higher `versionCode`s, so a release uploaded only after them has a lower `versionCode`, and testers who installed one of them do not get it. | — |
| M5 | MUST | **Gradle takes the version from the CI environment for release builds**, and a release build fails without it, as without `LOGGING`; dev builds keep their fixed `versionCode` and `versionName`. **Gradle never gets the upload key:** it builds the bundle unsigned, and a separate job signs it, with no checkout of the repository and no Gradle, as the dev signing jobs do (post-build-signing pattern). | **release-without-logging M23**, as far as `checkReleaseVariables` names four variables |
| M6 | MUST | **The signing job uses the GitHub environment `google-play`**, which the maintainer creates: deployment restricted to the tags `v*` and `diagnostic-*`, required reviewer the maintainer, and the upload key's secrets. Only that job references the environment and the secrets. Workflow-level `permissions: {}`, minimal permissions per job, every action pinned to a SHA, no `${{ }}` in `run:`, scripts over 5 lines in `.github/workflows/play-release/` with their tests in `tests.yml` (keltkey-workflows.md). | — |
| M7 | MUST | **`APPLICATION_ID`, `DEVELOPER_NAME` and `DEVELOPER_EMAIL` come from the repository variables (`vars.*`)**; the release build fails without them (the existing rule of `checkReleaseVariables`). | — |
| M8 | MAY | **The result is the signed `.aab` as a workflow artifact, which the maintainer uploads to Google Play by hand;** this design does that. The bundle may also be published elsewhere, for example as an asset of the GitHub release or by an automatic upload to Google Play; this design does neither. | — |
| M9 | MUST | **The first Play upload is a throwaway draft `v0.0.1`** that yields the app signing fingerprints; then the fingerprint pull request; then `v0.1.0`. `TECHNICAL.md` *Release procedure (Google Play)* is rewritten accordingly, without a re-upload step. | **signed-build-policy M16**, as far as its step 4 builds the same release again with a higher `versionCode`: the throwaway `v0.0.1` is replaced in the draft by the release `v0.1.0`; **signed-build-policy M20**, as far as its (c) names the re-upload of M16 step 4 |
| M10 | MUST | **This spec overrides decisions of merged specs by id** in this log, among them release-without-logging M4 and M5 (a) and every other merged decision it changes. | — |
| M11 | MUST NOT | **Edit a merged spec.** | — |
| M12 | MUST | **The spec documents the maintainer's one-time setup step by step:** create and back up the upload keystore; create the environment `google-play` with its tag rules, reviewer and secrets; create a tag ruleset so that only the maintainer can create, move or delete tags `v*` and `diagnostic-*`. It documents the steps for each release: create the GitHub release with the right tag, approve the run, download the artifact, upload it to Play. | — |
| M13 | MUST | **A point this spec leaves undecided is put to the maintainer**, and the implementation waits for the answer. | — |
| M14 | MAY | **`jarsigner` of the runner's preinstalled JDK** signs, with `-sigalg SHA256withRSA -digestalg SHA-256`; no `setup-java` in the signing job. | — |
| M15 | MAY | **The upload keystore is PKCS12 with an RSA 4096 key, valid for 10000 days, alias `upload`**, and the environment has three secrets: `PLAY_UPLOAD_KEYSTORE_BASE64`, `PLAY_UPLOAD_KEYSTORE_PASSWORD`, `PLAY_UPLOAD_KEY_ALIAS`. In PKCS12 the key password is the store password. | — |
| M16 | MAY | **The signing logic is a JavaScript action `.github/actions/sign-bundle`,** used as `uses: $/.github/actions/sign-bundle` and built like `.github/actions/sign`: Node.js built-ins only, `execFile` without a shell, a post step that removes the keystore, `node:test` tests in `tests.yml`. | — |
| M17 | MAY | **Nothing compares the upload certificate with a certificate list.** The upload key may be on a list, for example when one RSA key signs dev builds and uploads. The documentation recommends separate keys. | **signed-build-policy M6**, as far as the upload key never goes on a list; **signed-build-policy M20**, as far as its (b) says the upload key is never on the release list |
| M18 | MAY | **A release tag is not compared with earlier GitHub releases;** a lower version after a higher one builds (for example the correct release after a tag with a wrong future version that never reached Play). | — |
| M19 | MAY | **Failures are documented, with no code for them:** "published" means the GitHub release, not Play; a run can fail for its code, its configuration, a missing approval, an outage or a wrong tag; setup and transient failures are re-run (same `versionCode`), code and tag problems get a new GitHub release with a new tag; a published GitHub release is never deleted or published a second time; a release whose run failed still counts as the base release; a tag with a wrong future version is corrected by publishing the correct lower release, its run is not approved, and the diagnostic builds made while it was the newest release are never uploaded. | — |
| M20 | MAY | **Permissions:** `version` `contents: read` (the releases API and the main check on the full history); `build` `contents: read`; `sign` `permissions: {}`. | — |

### Technical decisions

| # | Decision | Overrules | Where |
|---|---|---|---|
| T1 | **Three jobs:** `version` (checkout, Python, no Gradle, no secret), `build` (Gradle, no secret) and `sign` (the environment; no checkout, no Gradle, no cache, no `setup-java`), in this order. | — | §5 |
| T2 | **The version computation is `.github/workflows/play-release/version.py`**, Python 3.8+ with the standard library only. It reads the event payload, lists the releases with `urllib` and checks `main` with `git`, both behind injectable functions, and writes `version-code`, `version-name` and `logging` to `GITHUB_OUTPUT`. | — | §6 |
| T3 | **Tag patterns:** `^v(0\|[1-9][0-9]?)\.(0\|[1-9][0-9]?)\.(0\|[1-9][0-9]?)$` and `^diagnostic-[1-9][0-9]{0,8}$`. Leading zeros fail, so two tags never name one version. `v0.0.0` fails, because its `versionCode` would be 0. | — | §3.1 |
| T4 | **Publish order:** the releases with `draft` false and a `published_at`, sorted by `published_at` and then by `id`. The counted releases end with the release whose `id` is the event's; when it is missing from the list, the run fails. | — | §3.2, §6.3 |
| T5 | **The main check** is `git merge-base --is-ancestor ‹GITHUB_SHA› refs/remotes/origin/main` after a checkout with `fetch-depth: 0`. | — | §6.4 |
| T6 | **The Gradle variables are `RELEASE_VERSION_CODE` and `RELEASE_VERSION_NAME`**, read with `buildVariable`. Their rules are pure Kotlin in `buildSrc` (`ReleaseVersion.kt`, tested by `ReleaseVersionTest`). The release variant's outputs get them through the variant API; `defaultConfig` keeps `versionCode` 2 and `versionName` "0.1.0" for dev builds. | — | §4 |
| T7 | **The build job** sets up Java, the Android SDK and Gradle as `build` of `build-apk.yml` does, but with the Gradle cache disabled, and runs `./gradlew --no-daemon bundleRelease`. | — | §5 |
| T8 | **The bundle check `.github/workflows/play-release/check-bundle.sh`** puts the bundle's `base/manifest/AndroidManifest.xml` and `base/resources.pb` into a zip and reads package, `versionCode` and `versionName` with `aapt2 dump badging`. | — | §7 |
| T9 | **Artifacts:** `play-bundle-unsigned` (kept 1 day), `reports-release` (the scan and asset reports), and the signed `keltkey-play-‹versionName›` with `‹APPLICATION_ID›-‹versionName›.aab` (kept 30 days). | — | §5 |
| T10 | **The action `.github/actions/sign-bundle/`** is `action.yml`, `sign-bundle.mjs`, `post.mjs` and `sign-bundle.test.mjs`. It imports nothing from `.github/actions/sign/`; the few helpers both need are written in each, so a change to one action never changes the other job that holds a key. | — | §8 |
| T11 | **Tool calls:** `keytool -exportcert -rfc` reads the upload certificate; `jarsigner` signs with `-storepass:env` and `-keypass:env`; `jarsigner -verify` must exit 0 and print the line "jar verified." (it exits 0 for an unsigned file too); `keytool -printcert -rfc -jarfile` must give exactly one certificate, the keystore's. | — | §8.5 |
| T12 | **The keystore** is `$RUNNER_TEMP/play-upload.p12`, written after a strict Base64 check with `writeFileSync(…, { flag: 'wx', mode: 0o600 })`; `post.mjs` removes it. | — | §8.4, §8.7 |
| T13 | **Tests:** `version-test.py` (`unittest`), `check-bundle-test.sh` and `sign-bundle.test.mjs`, in the jobs `play-version`, `play-bundle-check` and `sign-bundle` of `tests.yml`. | — | §9, §14 |
| T14 | **`update-verification-metadata.sh`** gives its release build the placeholders `RELEASE_VERSION_CODE=1 RELEASE_VERSION_NAME=0.0.0`, as it does for the other release variables. | — | §4.3 |
| T15 | **Documentation** as §11. | — | §11 |
| T16 | **Facts to verify first** (task 2): §15. | — | §15 |
| T17 | **Manual checks** are `TESTS.md` checks 392–399. | — | §16 |

## 1. Overview

```
GitHub release published (tag vX.Y.Z or diagnostic-N)
  │
  ▼  .github/workflows/play-release.yml, from the tagged commit
version   checkout (full history) → version.py: tag → versionCode, versionName, LOGGING;
          release tag: on main?  diagnostic tag: releases API → base release, n
  │       outputs version-code, version-name, logging; job summary
  ▼
build     checkout → setup-java 25 → setup-android → sdkmanager → setup-gradle (cache disabled)
          → ./gradlew --no-daemon bundleRelease  (APPLICATION_ID, DEVELOPER_* from vars; LOGGING, RELEASE_VERSION_*)
          → check-bundle.sh → artifact play-bundle-unsigned (1 day), reports-release
  │
  ▼  environment google-play: the maintainer approves
sign      download play-bundle-unsigned → uses $/.github/actions/sign-bundle
          (keystore → keytool → jarsigner → verify; post step removes the keystore)
          → artifact keltkey-play-‹versionName› with ‹APPLICATION_ID›-‹versionName›.aab (30 days)
  │
  ▼
maintainer downloads the artifact and uploads the .aab in Play Console
```

The tag decides the build. A release tag `vX.Y.Z` on `main` gives a release without logging. A diagnostic tag
`diagnostic-N` on any commit gives a build with logging whose `versionCode` sits above the newest release. Gradle
builds the bundle unsigned, as every release build is today (post-build-signing M3). It only learns the version
through two new variables, which a release build requires like `LOGGING`. The job `sign` is the only job with the
upload key. It runs in the environment `google-play`: GitHub starts it only for a tag `v*` or `diagnostic-*`, and
only after the maintainer approves it. It checks out nothing and runs the repository's action from the run's commit
through `$/`, as the dev signing jobs do (sign-javascript-action M4). The signed bundle is an artifact of the run
(M8). No job has a write permission (M20), so the run attaches nothing to the release.

**Technology stack (locked).** GitHub Actions YAML; Python 3.8+ with the standard library only (`json`, `re`,
`subprocess`, `urllib.request`, `datetime`, `traceback`, `unittest`) and `git` for the version job; Bash with `unzip`, `zip` and
`aapt2` of build-tools 37.0.0 for the bundle check; JavaScript ES modules on Node.js 24 with `node:` built-ins only
(`node:fs`, `node:path`, `node:child_process`, `node:util`, `node:url`, `node:crypto`, `node:test`,
`node:assert/strict`, `node:os` in tests) for the action, with the runner's preinstalled JDK's `keytool` and
`jarsigner`; Gradle Kotlin DSL and `buildSrc` Kotlin (AGP 9.5.3, Gradle 9.9.3, Kotlin 2.4.21) for the build. Actions:
`actions/checkout`, `actions/setup-java`, `android-actions/setup-android`, `gradle/actions/setup-gradle`,
`actions/upload-artifact` and `actions/download-artifact` at the SHAs of `build-apk.yml`. No new dependency of the
build or of the app.

## 2. Files

| File | Change |
|---|---|
| `.github/workflows/play-release.yml` | new (§5) |
| `.github/workflows/play-release/version.py`, `version-test.py` | new (§6, §14.1) |
| `.github/workflows/play-release/check-bundle.sh`, `check-bundle-test.sh` | new (§7, §14.1) |
| `.github/actions/sign-bundle/action.yml`, `sign-bundle.mjs`, `post.mjs`, `sign-bundle.test.mjs` | new (§8, §14.1) |
| `.github/workflows/tests.yml`, `.github/workflows/tests/changes.sh` | three test jobs (§9) |
| `buildSrc/src/main/kotlin/app/keltkey/buildlogic/ReleaseVersion.kt` | new (§4.1) |
| `app/src/test/java/app/keltkey/buildlogic/ReleaseVersionTest.kt` | new (§14.1) |
| `app/build.gradle.kts` | the two variables, `checkReleaseVariables`, the release variant's version (§4.2) |
| `docs/scripts/update-verification-metadata.sh` | release placeholders (§4.3) |
| `TECHNICAL.md`, `FORKING.md`, `.env.example`, `.kiro/steering/keltkey-build-env.md`, `TESTS.md` | §11 |
| `.kiro/specs/play-release-build/` | this spec |

The files are created with mode `644`, the shell scripts and `version.py` and `version-test.py` with `755`.
`README.md` and `ROADMAP.md` do not change: KeltKey is not in an app store until the maintainer's first rollout, and
keltkey-docs.md lets the README point to the store only then. `build-apk.yml`, `codeql.yml`, `.github/actions/sign/`
and `docs/scripts/sign-dev-apk.sh` do not change.

## 3. Versions (M2, M3, M18, T3, T4)

### 3.1 Tags

| Tag | Kind | `LOGGING` | `versionName` | `versionCode` | Commit |
|---|---|---|---|---|---|
| `vX.Y.Z`, `^v(0\|[1-9][0-9]?)\.(0\|[1-9][0-9]?)\.(0\|[1-9][0-9]?)$` | release | `off` | `X.Y.Z` | `(X·10000 + Y·100 + Z) · 100` | on `main` |
| `diagnostic-N`, `^diagnostic-[1-9][0-9]{0,8}$` | diagnostic build | `on` | `diagnostic-N` | base + n (§3.3) | any |
| anything else, and `v0.0.0` | — | — | — | — | the run fails |

In this table `\|` stands for `|`. The patterns are matched against the event's `release.tag_name`, whole and
case-sensitive. `v1.02.3`, `V1.2.3`, `v1.2`, `v100.0.0`, `diagnostic-0`, `diagnostic-01` and `diagnostic-x` fail.
`v0.0.0` fails because Android requires a positive `versionCode`. The highest release, `v99.99.99`, is 99999900, and
its last diagnostic build 99999999, far below Play's limit of 2100000000. N has at most 9 digits; it is never part of
a number.

### 3.2 Publish order and counted releases

The version job lists every release of the repository (§6.3) and keeps those with `draft` false and a non-null
`published_at`. It sorts them by `published_at`, parsed as `%Y-%m-%dT%H:%M:%SZ`, and then by `id`, so two releases
published in the same second keep a fixed order. The counted releases are this list up to and including the entry
whose `id` is the event's `release.id`. Releases after it are ignored, so a re-run, which keeps its event payload,
counts the same releases (R2.5). The pre-release flag is ignored. A release whose tag matches neither pattern is not
counted towards n and is never a base release.

### 3.3 The versionCode of a diagnostic build

The base release is the last counted release before the run's own one whose tag matches the release pattern; its
`versionCode` is b, and b is 0 without one. n is the number of counted releases after the base release (from the
first counted release when there is none) whose tag matches the diagnostic pattern; the run's own release is one of
them, so n ≥ 1. The `versionCode` is b + n. With n > 99 the run fails.

| Published, in this order | `versionCode` |
|---|---|
| `v1.2.3` | 1020300 |
| `diagnostic-1` | 1020301 |
| `diagnostic-2` | 1020302 |
| `v1.2.4` | 1020400 |
| `diagnostic-3` | 1020401 |

A base release counts whether or not its own run passed (M19), and its `versionCode` is computed from its tag, also
for `v0.0.0` (0). A release tag is never compared with earlier releases (M18): `v9.0.0` followed by `v1.2.4` gives
1020400 for `v1.2.4`, and the diagnostic builds after it count from `v1.2.4`.

### 3.4 Edge cases

- **Re-run.** *Re-run all jobs* and *Re-run failed jobs* keep the event payload, so `release.id` and the counted
  releases stay. Releases published in the meantime come after the run's own one and are not counted.
- **Two releases published at once.** Each run counts up to its own release in the same order, so the two get
  different n.
- **A release whose tagged commit has no `play-release.yml`** (a commit from before this change, or a branch that
  lacks it) starts no run, because GitHub takes the workflow from the tagged commit. A diagnostic one still counts
  towards n of later runs, which leaves a gap in the numbers; a release one still becomes the base release.
- **A deleted release, or one turned back into a draft and published again,** changes the counted releases of later
  runs and of re-runs. The documentation forbids both (M19); nothing detects them.
- **The run's own release missing from the list** (deleted or turned back into a draft before the run listed the
  releases): the run fails (§6.3).
- **The first release.** Diagnostic builds before any release get b = 0, so `diagnostic-1` is 1. `v0.0.1` is 100 and
  `v0.1.0` 10000.
- **The workflow and its scripts come from the tagged commit.** For a diagnostic tag on a branch, that branch's
  `play-release.yml`, `version.py` and action run. The tag ruleset and the environment's reviewer make this the
  maintainer's choice (§12).

## 4. Gradle (M5, M7, T6, T14)

### 4.1 `buildSrc/src/main/kotlin/app/keltkey/buildlogic/ReleaseVersion.kt`

```kotlin
package app.keltkey.buildlogic

/** Google Play's highest versionCode. */
const val MAX_VERSION_CODE = 2_100_000_000

/** null, or "RELEASE_VERSION_CODE ‹value› is not a versionCode: a whole number from 1 to 2100000000, without leading zeros." */
fun releaseVersionCodeProblem(value: String): String?

/** null, or "RELEASE_VERSION_NAME ‹value› is not a version name: 1 to 50 letters, digits, ., _ and -, starting with a letter or digit." */
fun releaseVersionNameProblem(value: String): String?
```

`releaseVersionCodeProblem` accepts `^[1-9][0-9]{0,9}$` whose value as a `Long` is at most `MAX_VERSION_CODE`.
`releaseVersionNameProblem` accepts `^[A-Za-z0-9][A-Za-z0-9._-]{0,49}$`. Both match ASCII only (`[0-9]`, not `\d`),
and both take the value as `buildVariable` returns it, trimmed and not blank. They know nothing of the tag scheme:
the version job owns it (§10), and a local release build may use any valid version. The file is JDK and stdlib only,
like `AppIds.kt`, so the unit tests compile it (the `sourceSets` entry of `app/build.gradle.kts` already adds
`buildSrc/src/main/kotlin`).

### 4.2 `app/build.gradle.kts`

After the `LOGGING` block:

```kotlin
// The release version (play-release-build M5, T6): from the environment, for release builds only. Dev builds keep
// defaultConfig's versionCode and versionName; a release build fails without both (checkReleaseVariables). The rules
// are in buildSrc's ReleaseVersion.kt.
val releaseVersionCodeVariable: String? = buildVariable("RELEASE_VERSION_CODE")
val releaseVersionNameVariable: String? = buildVariable("RELEASE_VERSION_NAME")
val releaseVersionCodeInvalid: String? = releaseVersionCodeVariable?.let(::releaseVersionCodeProblem)
val releaseVersionNameInvalid: String? = releaseVersionNameVariable?.let(::releaseVersionNameProblem)
val releaseVersionCode: Int? = releaseVersionCodeVariable?.takeIf { releaseVersionCodeInvalid == null }?.toInt()
val releaseVersionName: String? = releaseVersionNameVariable?.takeIf { releaseVersionNameInvalid == null }
```

`checkReleaseVariables`:

- `missing` adds `"RELEASE_VERSION_CODE"` and `"RELEASE_VERSION_NAME"` when unset, after `LOGGING`.
- The problems after the app id and folder problems are `releaseVersionCodeInvalid` and `releaseVersionNameInvalid`.
- The message becomes "A release build needs APPLICATION_ID, DEVELOPER_NAME, DEVELOPER_EMAIL, LOGGING,
  RELEASE_VERSION_CODE and RELEASE_VERSION_NAME. ‹problems› See TECHNICAL.md, Developer and signed builds.", where
  ‹problems› is "Not set: ‹names›." followed by the invalid-value and folder texts, as today.
- Its comment and `description` add "play-release-build M5" and the two variables.

In `androidComponents.onVariants`, the `else` branch (the release build type) gets:

```kotlin
// play-release-build M5, T6: the release's version; without a valid one checkReleaseVariables fails before anything
// is packaged, and defaultConfig's values stay.
if (releaseVersionCode != null && releaseVersionName != null) {
    variant.outputs.forEach { output ->
        output.versionCode.set(releaseVersionCode)
        output.versionName.set(releaseVersionName)
    }
}
```

`defaultConfig` keeps `versionCode = 2` and `versionName = "0.1.0"`, with a comment that they are the dev builds'
values and that release builds take theirs from the variables (play-release-build M5). A local check on 2026-12-06
(§15 F1) built `bundleRelease assembleRelease` with this variant code and `RELEASE_VERSION_CODE=1020300`,
`RELEASE_VERSION_NAME=1.2.3`: `aapt2 dump badging` of the release APK and of the bundle's manifest (§7) both showed
`versionCode='1020300' versionName='1.2.3'`, and the bundle had no signature (`jarsigner -verify`: "jar is
unsigned.").

`BuildConfig` gets no version field; the app shows no version. In CI the build line of the release is
`keltauth/keltkey-android@‹7-character commit›` (signed-build-policy M19): the workflow sets no `PR_NUMBER`.

### 4.3 `docs/scripts/update-verification-metadata.sh` (T14)

Its release build line becomes

```sh
LOGGING=off APPLICATION_ID=app.keltkey DEVELOPER_NAME="Dependency verification" \
  DEVELOPER_EMAIL=placeholder@example.invalid RELEASE_VERSION_CODE=1 RELEASE_VERSION_NAME=0.0.0 \
  gradle assembleRelease bundleRelease
```

and the comment above it says "placeholder release variables" as before. The `unset` lines stay: the dev builds
ignore the two variables, and the release line sets them. Without this change the script's release task set, and
with it the strict and write modes of `build-apk.yml`'s `build`, would fail at `checkReleaseVariables`.

## 5. The workflow `.github/workflows/play-release.yml` (M1, M5–M8, M20, T1, T7, T9)

```yaml
name: play-release

# The Google Play release build (play-release-build M1): only when a GitHub release is published, never on a push, a
# pull request, a schedule or by hand, and never pull_request_target. The release's tag decides the build (M2, M3):
# vX.Y.Z is a release from main, diagnostic-N a diagnostic build of any commit. Gradle builds the bundle unsigned and
# never gets the upload key (M5); only the job sign has it, in the environment google-play (M6). The signed bundle is
# an artifact of this run, uploaded to Play by hand (M8). No job can write to the repository (M20), so the release
# gets no asset.
on:
  release:
    types: [published]

# Each job sets its own permissions (M6, M20).
permissions: {}

jobs:
  # versionCode, versionName and LOGGING of the release's tag (M2, M3, T2). No Gradle, no secret.
  version:
    runs-on: ubuntu-latest
    timeout-minutes: 5
    permissions:
      contents: read
    outputs:
      version-code: ${{ steps.version.outputs.version-code }}
      version-name: ${{ steps.version.outputs.version-name }}
      logging: ${{ steps.version.outputs.logging }}
    steps:
      # The tagged commit with every branch and tag, for the check that a release tag is on main (T5).
      - uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7
        with:
          fetch-depth: 0
          persist-credentials: false

      # Reads the event payload and lists the releases with the job's token (contents: read).
      - name: Compute the version
        id: version
        env:
          GITHUB_TOKEN: ${{ github.token }}
        run: python3 .github/workflows/play-release/version.py

  # The unsigned release bundle (M5, M7, T7). No secret: Gradle never runs where the upload key is.
  build:
    needs: version
    runs-on: ubuntu-latest
    timeout-minutes: 60
    permissions:
      contents: read
    env:
      BUILD_TOOLS_VERSION: "37.0.0"          # as in build-apk.yml's job build; change both together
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

      # basic, as in build-apk.yml, and no cache at all: the release bundle depends on nothing another run wrote (T7).
      - uses: gradle/actions/setup-gradle@8da46b539cd8fe6ab27ca75128919a18d757604c # v6
        with:
          cache-provider: basic
          cache-disabled: true

      # With LOGGING=off, bundleRelease runs the code scan checkReleaseNoLogging (release-without-logging M3).
      # checkReleaseVariables fails without any of these variables (M5, M7).
      - name: Build the release bundle
        env:
          APPLICATION_ID: ${{ vars.APPLICATION_ID }}
          DEVELOPER_NAME: ${{ vars.DEVELOPER_NAME }}
          DEVELOPER_EMAIL: ${{ vars.DEVELOPER_EMAIL }}
          LOGGING: ${{ needs.version.outputs.logging }}
          RELEASE_VERSION_CODE: ${{ needs.version.outputs.version-code }}
          RELEASE_VERSION_NAME: ${{ needs.version.outputs.version-name }}
        run: ./gradlew --no-daemon bundleRelease

      # The bundle carries the app id and the version the job version computed (T8).
      - name: Check the bundle
        env:
          APPLICATION_ID: ${{ vars.APPLICATION_ID }}
          RELEASE_VERSION_CODE: ${{ needs.version.outputs.version-code }}
          RELEASE_VERSION_NAME: ${{ needs.version.outputs.version-name }}
        run: .github/workflows/play-release/check-bundle.sh

      # The unsigned bundle for sign: internal, kept one day (T9).
      - uses: actions/upload-artifact@cf430e030ddbb5b0abf93d22962f4752f3646cd9 # v7
        with:
          name: play-bundle-unsigned
          path: app/build/outputs/bundle/release/app-release.aab
          retention-days: 1
          if-no-files-found: error

      - uses: actions/upload-artifact@cf430e030ddbb5b0abf93d22962f4752f3646cd9 # v7
        if: always()
        with:
          name: reports-release
          path: |
            app/build/reports/checkReleaseNoLogging.txt
            app/build/reports/checkReleaseAssets.txt
          if-no-files-found: ignore

  # Signs the bundle with the upload key (M5, M6). The only job with the environment google-play and its secrets:
  # GitHub starts it only for a tag v* or diagnostic-* and only after the maintainer approves it. No checkout, no
  # Gradle, no cache and no setup-java; the signing logic is the repository's action .github/actions/sign-bundle,
  # which $/ takes from the run's commit without a checkout (M16), as in build-apk.yml's signing jobs. No permission:
  # the artifact actions of this run use the runner's own token (M20).
  sign:
    needs: [version, build]
    runs-on: ubuntu-latest
    timeout-minutes: 10
    environment: google-play
    permissions: {}
    steps:
      - uses: actions/download-artifact@9000827ccba6bdab643e8b6fd33ac0654aef8333 # v8
        with:
          name: play-bundle-unsigned
          path: unsigned

      # Only this step gets the three secrets; its post step removes the upload keystore, also after a failure or a
      # cancellation (T12).
      - name: Sign and check
        uses: $/.github/actions/sign-bundle
        with:
          APPLICATION_ID: ${{ vars.APPLICATION_ID }}
          VERSION_CODE: ${{ needs.version.outputs.version-code }}
          VERSION_NAME: ${{ needs.version.outputs.version-name }}
          PLAY_UPLOAD_KEYSTORE_BASE64: ${{ secrets.PLAY_UPLOAD_KEYSTORE_BASE64 }}
          PLAY_UPLOAD_KEYSTORE_PASSWORD: ${{ secrets.PLAY_UPLOAD_KEYSTORE_PASSWORD }}
          PLAY_UPLOAD_KEY_ALIAS: ${{ secrets.PLAY_UPLOAD_KEY_ALIAS }}

      # The result (M8): an artifact of this run, uploaded to Play by hand.
      - uses: actions/upload-artifact@cf430e030ddbb5b0abf93d22962f4752f3646cd9 # v7
        with:
          name: keltkey-play-${{ needs.version.outputs.version-name }}
          path: signed/*.aab
          retention-days: 30
          if-no-files-found: error
```

Notes:

- **Why the cache is off.** A release event runs on a tag ref, and a tag ref can restore caches that runs on `main`
  saved. Those are trusted, but a release is rare, and a cold build, slower as it is, keeps the bundle free of any
  state another run wrote. Strict dependency verification still runs (`settings.gradle.kts`). The verification
  canary and `check-config.sh` are scripts of `build-apk.yml` (keltkey-workflows.md) and are not called here:
  `settings.gradle.kts` refuses any non-strict mode, and `checkReleaseVariables` names every missing variable.
- **Approval.** GitHub queues `sign` once `build` has passed, and the run then waits for the maintainer under
  *Review deployments*. The maintainer can read `version`'s summary before approving. A job waiting for approval is
  cancelled after 30 days.
- **`environment: google-play` before the environment exists.** GitHub creates a missing environment without
  protection rules or secrets when a job references it. The first run before the setup then fails in `sign` with the
  missing-secrets error, and the setup (§11.1) adds the rules. The setup comes before the first release.
- **The upload artifact's retention** is 30 days, enough for the manual upload. The signed bundle holds no secret.
- **Expressions.** `${{ }}` stands only in `env:`, `with:` and `outputs:`; no `run:` has one (M6). The values from
  `needs.version.outputs` are validated by `version.py` before they are written (§6), and again by Gradle and the
  action.

## 6. `version.py` (M2, M3, T2–T5)

### 6.1 Interface

`python3 .github/workflows/play-release/version.py`, no arguments, run from the repository root of the checkout.

| Input | Source | Use |
|---|---|---|
| `GITHUB_EVENT_PATH` | runner | the JSON payload: `release.id` (int), `release.tag_name` (str) |
| `GITHUB_SHA` | runner | the tagged commit (40 hex characters) |
| `GITHUB_API_URL`, `GITHUB_REPOSITORY` | runner | the releases API |
| `GITHUB_TOKEN` | the step's `env` | the job's token (`contents: read`) |
| `GITHUB_OUTPUT`, `GITHUB_STEP_SUMMARY` | runner | results |

The runner's variables are used as given. A payload without `release.id` or `release.tag_name` of the right type
fails as an unexpected error (§13).

Output, on success only: `version-code=‹int›`, `version-name=‹name›` and `logging=on|off`, one line each, appended
to `GITHUB_OUTPUT`; the job summary of §6.5; exit 0. On failure: one line `::error::‹message›` on stdout, the message
escaped by `escape_data` (§6.2), nothing in `GITHUB_OUTPUT`, exit 1.

### 6.2 Functions

All are top-level functions of the module, which runs `sys.exit(main(...))` only under `if __name__ == "__main__":`,
so the test imports it with `importlib`.

| Function | Does |
|---|---|
| `parse_tag(tag) -> Tag \| None` | `Tag(kind="release", code=…, name="X.Y.Z")` for a release tag, `Tag(kind="diagnostic", code=None, name=tag)` for a diagnostic tag, `None` otherwise (§3.1). `code` may be 0 (`v0.0.0`). |
| `published_order(releases) -> list` | §3.2: drops drafts and entries without `published_at`, sorts by (`published_at` parsed, `id`). A `published_at` in another format raises `VersionError("Release ‹id› has a publish time in an unknown format: ‹value›.")`. |
| `compute(release_id, tag, releases) -> Version` | `Version(code, name, logging, base, n)`. A release tag: its code, `"off"`; `releases` is not read. A diagnostic tag: §3.3 on `published_order(releases)`, `"on"`; `base` the base release's tag or `None`. Raises `VersionError` for the cases of §13. |
| `on_main(sha, git) -> bool` | §6.4 |
| `list_releases(api_url, repository, token, urlopen) -> list` | §6.3 |
| `summary(tag, sha, version) -> str` | §6.5 |
| `escape_data(text) -> str` | `%` → `%25`, `\r` → `%0D`, `\n` → `%0A`, so a message stays one workflow command |
| `main(env, urlopen, git) -> int` | reads the payload; `parse_tag`; for a release tag `on_main`, for a diagnostic tag `list_releases`; `compute`; writes the output and the summary. Catches `VersionError` (its message) and every other `Exception` ("The version script failed: ‹message›", and prints the traceback to stderr with `traceback.print_exc()`), writes the message as `::error::` with `escape_data`, and returns 1. |

`main` is called with `os.environ`, `urllib.request.urlopen` and a `git` function that runs
`subprocess.run(["git", *args], capture_output=True, text=True)`; the tests pass stubs or a temporary repository.

### 6.3 The releases API

Only a diagnostic tag lists the releases. `list_releases` requests
`‹GITHUB_API_URL›/repos/‹GITHUB_REPOSITORY›/releases?per_page=100` with the headers `Accept:
application/vnd.github+json`, `Authorization: Bearer ‹token›`, `X-GitHub-Api-Version: 2022-11-28` and `User-Agent:
keltkey-play-release`, a timeout of 30 seconds and no retry. It follows the `Link` header's `rel="next"` URL while one
exists, at most 100 pages (10,000 releases), and returns every page's array concatenated. A `next` URL that does not
start with `GITHUB_API_URL` is never requested; it fails the run, because the pages after it hold the oldest
releases, and a list without them could give a wrong base release or n. Each entry needs `id`, `tag_name`, `draft` and `published_at`. A published release is readable with
`contents: read`; drafts may be missing from the answer, and they are dropped anyway.

| Failure | `VersionError` message |
|---|---|
| HTTP status other than 200 | "Could not list the releases of ‹repository›: HTTP ‹status›." |
| network error, timeout | "Could not list the releases of ‹repository›: ‹reason›." |
| body not a JSON array | "Could not list the releases of ‹repository›: the answer is not a list." |
| more than 100 pages | "Could not list the releases of ‹repository›: more than 100 pages." |
| a `rel="next"` URL that does not start with `GITHUB_API_URL` | "Could not list the releases of ‹repository›: the next page is not on ‹GITHUB_API_URL›." |

`compute` fails when no published entry has the event's `release.id`: "Release ‹id› (‹tag›) is not among the
published releases of ‹repository›. If it was published just now, re-run the job; otherwise it was deleted or turned
back into a draft (TECHNICAL.md, Release procedure (Google Play))."

### 6.4 The main check (T5)

Only a release tag is checked. The checkout with `fetch-depth: 0` fetches every branch as `refs/remotes/origin/*`.
`on_main` runs `git merge-base --is-ancestor ‹GITHUB_SHA› refs/remotes/origin/main`: exit 0 is on `main` (an ancestor
of its tip, or the tip), exit 1 is not on `main`, any other exit raises `VersionError("Could not check whether
‹sha7› is on main: ‹first line of git's stderr›")`. Not on `main` raises "‹tag› points to ‹sha7›, which is not on
main. A release tag must be on main; publish a new release with a new tag on main (TECHNICAL.md, Release procedure
(Google Play))." The tip is `main` at the time of the run; a commit that was on `main` stays on it, because `main`
takes no force push.

### 6.5 The job summary

```
### Version of ‹tag›
| | |
|---|---|
| Kind | release from main · diagnostic build |
| Commit | `‹sha7›` |
| versionName | `‹name›` |
| versionCode | ‹code› |
| LOGGING | off · on |
| Base release | `‹base tag›` (‹b›) · none (0) |
| Diagnostic build after it | ‹n› of at most 99 |
```

The last two rows only for a diagnostic build. Every value has passed a pattern, so it needs no escaping.

### 6.6 Messages of the tag and of n

| Condition | `VersionError` message |
|---|---|
| the tag matches neither pattern | "‹tag› is not a release tag vX.Y.Z (each part 0 to 99, without leading zeros) or a diagnostic tag diagnostic-N (N from 1, without leading zeros). See TECHNICAL.md, Release procedure (Google Play)." |
| `v0.0.0` | "v0.0.0 gives versionCode 0, which Android does not accept." |
| n > 99 | "‹tag› would be diagnostic build ‹n› after ‹base tag›; at most 99 fit before the next release. Publish a release vX.Y.Z first.", with "before the first release" in place of "after ‹base tag›" when there is no base release |

The tag in the first message comes from the payload; `escape_data` (§6.2) keeps it from starting a second workflow
command.

## 7. `check-bundle.sh` (R3.7, T8)

`.github/workflows/play-release/check-bundle.sh`, Bash, run from the repository root after `bundleRelease`.

- Inputs: `APPLICATION_ID`, `RELEASE_VERSION_CODE`, `RELEASE_VERSION_NAME` (step `env`), `ANDROID_HOME` (set by
  `setup-android`), `BUILD_TOOLS_VERSION` (job `env`), `GITHUB_STEP_SUMMARY`.
- `aapt2` is `$ANDROID_HOME/build-tools/$BUILD_TOOLS_VERSION/aapt2`; the bundle is
  `app/build/outputs/bundle/release/app-release.aab`.
- Steps: `set -euo pipefail`; a temporary folder from `mktemp -d`, removed by a trap; `unzip -q ‹bundle›
  base/manifest/AndroidManifest.xml base/resources.pb -d ‹tmp›`; both files moved to the folder's top; `(cd ‹tmp› &&
  zip -q -X manifest.zip AndroidManifest.xml resources.pb)`; `aapt2 dump badging ‹tmp›/manifest.zip`; from its first
  line `package: name='…' versionCode='…' versionName='…'` the three values with `sed`; each compared with its input.
- On success: the summary

  ```
  ### Release bundle
  | | |
  |---|---|
  | Package | `‹package›` |
  | versionCode | ‹code› |
  | versionName | `‹name›` |
  ```

  and the log line "The bundle is ‹package›, versionCode ‹code›, versionName ‹name›."; exit 0.
- On failure: `::error::‹message›`, exit 1:

| Condition | Message |
|---|---|
| the bundle is missing | "app/build/outputs/bundle/release/app-release.aab is missing." |
| `unzip` fails | "app-release.aab has no base/manifest/AndroidManifest.xml or base/resources.pb." |
| `aapt2` fails, or its first line has no `package:` | "aapt2 could not read the bundle's manifest." (`aapt2`'s stderr stays in the log) |
| package differs | "The bundle's package is ‹package›, not ‹APPLICATION_ID›." |
| `versionCode` differs | "The bundle's versionCode is ‹code›, not ‹RELEASE_VERSION_CODE›." |
| `versionName` differs | "The bundle's versionName is ‹name›, not ‹RELEASE_VERSION_NAME›." |

`aapt2` reads a zip as a proto-format APK when it holds `resources.pb`, which a bundle's module has; it does not read
the bundle itself ("could not identify format of APK"). A local check on 2026-12-06 read an AGP bundle this way (§15
F2).

## 8. The action `.github/actions/sign-bundle` (M5, M14–M16, T10–T12)

### 8.1 `action.yml`

```yaml
# Signs the release bundle in the job sign of play-release.yml (play-release-build M5, M16). Node.js built-ins only.
# Reads unsigned/app-release.aab in the workspace and writes signed/‹APPLICATION_ID›-‹VERSION_NAME›.aab.
name: Sign the release bundle
description: Signs the unsigned release bundle with the upload key and checks its signature (play-release-build M5).
inputs:
  APPLICATION_ID:
    description: vars.APPLICATION_ID; names the signed file
    required: true
  VERSION_CODE:
    description: The versionCode of the job version, for the summary
    required: true
  VERSION_NAME:
    description: The versionName of the job version; names the signed file
    required: true
  PLAY_UPLOAD_KEYSTORE_BASE64:
    description: secrets.PLAY_UPLOAD_KEYSTORE_BASE64 of the environment google-play
    required: false
  PLAY_UPLOAD_KEYSTORE_PASSWORD:
    description: secrets.PLAY_UPLOAD_KEYSTORE_PASSWORD of the environment google-play
    required: false
  PLAY_UPLOAD_KEY_ALIAS:
    description: secrets.PLAY_UPLOAD_KEY_ALIAS of the environment google-play
    required: false
runs:
  using: node24
  main: sign-bundle.mjs
  post: post.mjs
  post-if: always()
```

The secrets are `required: false` because the action checks them itself and names the missing ones. There is no
output and no token input: the workflow's upload step runs only when the action passed, and the action calls no API.

### 8.2 Module layout

`sign-bundle.mjs` exports its pure functions and `run()`, and runs `run()` only when Node.js started it as its entry
file (the entry guard of `sign.mjs`). It has no other top-level side effect.

| Function | Returns |
|---|---|
| `isBlank(value)` | `true` when `value` is `undefined` or `value.trim()` is `''` |
| `escapeData(text)` | `%` → `%25`, `\r` → `%0D`, `\n` → `%0A` |
| `command(kind, message)` | `` `::${kind}::${escapeData(message)}\n` `` |
| `missingSecrets(inputs)` | the names of `SECRET_NAMES` whose value is blank, in that order |
| `isAppId(value)` | the app id pattern of `AppIds.kt` |
| `isVersionCode(value)` | `/^[1-9][0-9]{0,9}$/` and at most 2100000000 |
| `isVersionName(value)` | `/^[A-Za-z0-9][A-Za-z0-9._-]{0,49}$/` |
| `decodeBase64(text)` | a `Buffer`, or `null` for anything but canonical padded Base64 with optional line feeds (the rule of `sign.mjs`) |
| `childEnv(env, extra)` | `env` without the keys matching `/^(INPUT\|ACTIONS)_/`, plus `extra` |
| `pemBlocks(text)` | the PEM certificate blocks of `text`, in order |
| `jarVerified(stdout)` | `true` when a line of `stdout`, trimmed, is exactly `jar verified.` |
| `codeCell(value)`, `cnCell(cn)` | as in `sign.mjs` |
| `renderSummary(row)` | §8.6 |

`SECRET_NAMES = ['PLAY_UPLOAD_KEYSTORE_BASE64', 'PLAY_UPLOAD_KEYSTORE_PASSWORD', 'PLAY_UPLOAD_KEY_ALIAS']`. The
effectful parts are `class MissingToolError extends Error {}`, `async function call(file, args, { cwd, env })` (§8.5)
and `export async function run({ env, out })`, which holds the module's only `try`/`catch`/`finally` and returns 0 or
1. `out` has `stdout(text)` and `stderr(text)`, by default the process's streams.

### 8.3 Inputs

The action reads input `X` from `env['INPUT_X']` and never trims a value.

| Value | Rule | On failure |
|---|---|---|
| the three secrets | not blank | error "Missing secrets of the environment google-play: ‹names›. See TECHNICAL.md, Release procedure (Google Play).", exit 1, no value printed |
| `APPLICATION_ID` | `isAppId` | error "APPLICATION_ID is not an app id.", exit 1 |
| `VERSION_CODE` | `isVersionCode` | error "VERSION_CODE is not a versionCode.", exit 1 |
| `VERSION_NAME` | `isVersionName` | error "VERSION_NAME is not a version name.", exit 1 |

The runner's variables (`GITHUB_WORKSPACE`, `GITHUB_STEP_SUMMARY`, `RUNNER_TEMP`, `GITHUB_REF_NAME`, `GITHUB_SHA`) are
used as given (sign-javascript-action M12).

### 8.4 Phases of the main step

With `input = 'unsigned/app-release.aab'`, `file = APPLICATION_ID + '-' + VERSION_NAME + '.aab'` and `output =
'signed/' + file`. Paths are relative to `GITHUB_WORKSPACE`, which is the tools' working directory; every file system
call joins them with it. The keystore is `join(RUNNER_TEMP, 'play-upload.p12')`, the alias the input
`PLAY_UPLOAD_KEY_ALIAS`, which the runner masks in the log because it is a secret. Because the alias `upload` is a
secret, the log of `sign` shows every lowercase "upload" as `***`, for example `play-***.p12`.

1. **Secrets** (§8.3).
2. **Inputs** (§8.3).
3. **Keystore** (T12): `decodeBase64(PLAY_UPLOAD_KEYSTORE_BASE64)`; `null` → error "PLAY_UPLOAD_KEYSTORE_BASE64 is not
   valid Base64.", exit 1, nothing written. Else `writeFileSync(keystore, buffer, { flag: 'wx', mode: 0o600 })` and
   the log line "Upload keystore decoded.".
4. **Sign phase.** `run()` sets `row = { fingerprint: null, cn: '—', signed: '', reason: '', passed: false }`; from
   then on its `finally` writes the summary. Then `row.passed = await checks(row, context)`; a failed check sets
   `row.reason`, gives the error annotation and returns `false`.
   1. `unsigned/` holds exactly `['app-release.aab']`, every entry counted; else "The artifact does not hold exactly
      app-release.aab.".
   2. `keytool -exportcert -rfc -keystore ‹keystore› -storetype PKCS12 -alias ‹alias› -storepass:env
      PLAY_UPLOAD_KEYSTORE_PASSWORD`; fails → "keytool could not read the upload certificate from the keystore; check
      PLAY_UPLOAD_KEY_ALIAS and PLAY_UPLOAD_KEYSTORE_PASSWORD."; no PEM block → "keytool printed no certificate for the
      upload keystore.". Else `row.fingerprint = new X509Certificate(block).fingerprint256` and `row.cn =
      cnCell(certificate.toLegacyObject().subject.CN)`. keytool's output is never printed.
   3. `mkdirSync(join(GITHUB_WORKSPACE, 'signed'), { recursive: true })`; `jarsigner -keystore ‹keystore› -storetype
      PKCS12 -storepass:env PLAY_UPLOAD_KEYSTORE_PASSWORD -keypass:env PLAY_UPLOAD_KEYSTORE_PASSWORD -sigalg
      SHA256withRSA -digestalg SHA-256 -signedjar ‹output› ‹input› ‹alias›`; its stdout and then its stderr go to
      the log; fails → "jarsigner could not sign app-release.aab. The upload key must be an RSA key (TECHNICAL.md,
      Release procedure (Google Play)).". With `-sigalg SHA256withRSA`, jarsigner refuses any other key, such as the EC
      dev key ("key algorithm not compatible with signature algorithm"). `-keypass:env` stops jarsigner from asking
      for a key password on standard input.
   4. `jarsigner -verify ‹output›`; its stdout and stderr go to the log; a non-zero exit or `!jarVerified(stdout)` →
      "jarsigner could not verify ‹output›.". Its warnings that the certificate is self-signed and that the
      signature has no timestamp are expected; Play does not need either.
   5. `keytool -printcert -rfc -jarfile ‹output›`; fails → "keytool could not read the signers of ‹output›.". The
      distinct `fingerprint256` of its PEM blocks: not exactly one → "‹output› has ‹n› signing certificates;
      expected one."; not `row.fingerprint` → "‹output› is not signed with the upload keystore's certificate.". An
      input that was already signed by another key fails here.
   6. `row.signed = 'yes, with jarsigner (SHA256withRSA, SHA-256)'`; the log line "Signed ‹output›."; `return true`.

   The `catch` of `run()` gives a `MissingToolError` with its bare message and any other exception as "The sign
   action failed: ‹message›", with the stack to stderr, and returns 1. The `finally` does nothing while `row` is
   unset. Once it is set: when `row.passed` is not `true`, `rmSync(join(GITHUB_WORKSPACE, 'signed'), { recursive:
   true, force: true })`; then the summary (§8.6); then, when `row.fingerprint` is known, the log line "Upload
   certificate SHA-256 (Play Console format): ‹fingerprint›".
5. **Exit** 0.

### 8.5 Tool calls (T11)

`call` is the function of `sign.mjs` (sign-javascript-action §4.8): the promisified `execFile` without a shell, the
workspace as `cwd`, `encoding: 'utf8'`, `maxBuffer` 64 MiB, `{ ok, stdout, stderr }` for a tool that started (also
when it failed), and `MissingToolError` for `ENOENT` and `EACCES` with the message "‹tool› is missing on this runner
image (not on PATH).". `keytool` and `jarsigner` are bare names, found on the job's `PATH`. The child environment is
`childEnv(env, extra)`:

| Call | `extra` | Printed |
|---|---|---|
| `keytool -exportcert -rfc …` | `PLAY_UPLOAD_KEYSTORE_PASSWORD` | nothing |
| `jarsigner … -signedjar …` | `PLAY_UPLOAD_KEYSTORE_PASSWORD` | stdout, then stderr |
| `jarsigner -verify …` | — | stdout, then stderr |
| `keytool -printcert -rfc -jarfile …` | — | nothing |

No password is an argument: `-storepass:env` and `-keypass:env` name the variable. The inputs and `ACTIONS_*` never
reach a tool. A local run on 2026-12-06 with JDK 25 signed an AGP bundle in 1.7 seconds and `jarsigner -verify`
printed "jar verified." (§15 F3).

### 8.6 The summary

```
### Upload signature of ‹file›
| | |
|---|---|
| Version | `‹VERSION_NAME›`, versionCode ‹VERSION_CODE› |
| Tag | `‹GITHUB_REF_NAME›` at `‹GITHUB_SHA, 7 characters›` |
| Upload certificate CN | ‹cn› |
| Upload certificate SHA-256 (Play Console format) | `‹fingerprint›` or — |
| Signed | ‹signed› or — (not signed: ‹reason or 'the job failed'›) |
```

Each line ends in `\n`. `GITHUB_REF_NAME` is the tag, which the environment's rule limits to `v*` and
`diagnostic-*`; it is written with `codeCell`.

### 8.7 `post.mjs`

A header comment, the imports of `rmSync` and `join`, and two statements:
`rmSync(join(process.env.RUNNER_TEMP, 'play-upload.p12'), { force: true });` and `console.log('Upload keystore
removed, if there was one.');`. It imports nothing from `sign-bundle.mjs` (sign-javascript-action M6).

## 9. `tests.yml` and `changes.sh` (M6, T13)

Three jobs in the style of the existing ones: `needs: changes`, `if:` on their output, `ubuntu-latest`,
`timeout-minutes: 10`, `permissions: contents: read`, the pinned checkout with `persist-credentials: false`, one
`run:` line, and a comment naming this spec:

| Job | `run:` | `changes.sh` regex |
|---|---|---|
| `play-version` | `python3 .github/workflows/play-release/version-test.py` | `\.github/workflows/play-release/version(-test)?\.py$` |
| `play-bundle-check` | `.github/workflows/play-release/check-bundle-test.sh` | `\.github/workflows/play-release/check-bundle(-test)?\.sh$` |
| `sign-bundle` | `type -P jarsigner keytool zip unzip && node --version && node --test .github/actions/sign-bundle/sign-bundle.test.mjs` | `\.github/actions/sign-bundle/` |

Each job gets a block in `changes.sh` (`play_version=$all`, then the `grep -qE`), an output line in the job
`changes`, a field in the final `printf`, and its id in the `needs` of `tests`. The header comments of `tests.yml` and
`changes.sh` name the new outputs. `type -P` in `sign-bundle`, a Bash builtin that fails when one of the names is
not on `PATH`, checks on `ubuntu-latest` without `setup-java` that the tools of `sign` and of the bundle check are
there (§15 F4, F7), so a missing tool shows on the pull request and not first in a release run. This change edits `tests.yml`, so every test job runs on its pull request.

## 10. Inputs and invariants

| Input | Rule | Owner | On failure |
|---|---|---|---|
| the tag | §3.1 patterns | `version.py` | the run fails in `version` |
| the tagged commit of a release tag | on `main` | `version.py` | the run fails in `version` |
| the releases list | §3.2, own release present, at most 99 | `version.py` | the run fails in `version` |
| `RELEASE_VERSION_CODE`, `RELEASE_VERSION_NAME` | §4.1 | Gradle (`checkReleaseVariables`) | the release build fails |
| `APPLICATION_ID`, `DEVELOPER_*`, `LOGGING` | as today | Gradle (`checkReleaseVariables`) | the release build fails |
| the bundle's package and version | equal to the computed ones | `check-bundle.sh` | `build` fails, nothing uploaded |
| the secrets, `VERSION_*`, `APPLICATION_ID` in `sign` | §8.3 | the action | `sign` fails |

| Invariant | Owner | Why there |
|---|---|---|
| A tag gives exactly one `versionCode`, the same on a re-run | `version.py` | the only place that knows the tag scheme and the releases; Gradle stays usable for local builds with any version |
| A release is built from `main` without logging | `version.py` (main check, `LOGGING`), Gradle (`checkReleaseNoLogging`) | the version job fails before the build; the scan proves the removal of log calls in the bundle |
| The bundle carries the computed version | `check-bundle.sh` | it reads Gradle's output, so a wiring error in Gradle cannot reach Play, where a used `versionCode` is lost |
| Gradle never sees the upload key | the workflow text (only `sign` has the environment and the secrets) | environment secrets reach only jobs that name the environment |
| Only the maintainer's tags reach the key | the tag ruleset, the environment's tag rules and reviewer (GitHub settings, §11.1) | the workflow comes from the tagged commit, so only GitHub's settings can decide who may run it with the key |
| The signed bundle has one signer, the keystore's | the action (§8.4 steps 4–5) | it runs where the result is made, before the upload |
| No job writes to the repository: no release asset, no tag change | the permissions (M6, M20: no job has `contents: write`) | the jobs need no write, and a token without it can change nothing |

## 11. Documentation (M4, M9, M12, M17, M19, T15)

### 11.1 `TECHNICAL.md`, *Release procedure (Google Play)*

The section is replaced by this text (the paragraph on the pinned lists and the last paragraph on the privacy policy
link stay, as shown):

~~~markdown
## Release procedure (Google Play)

The workflow `play-release.yml` builds and signs the bundle for Google Play when a GitHub release is published (spec
`play-release-build`). It never runs on a push, a pull request, a schedule or by hand. The release's tag decides what
it builds:

- **`vX.Y.Z`** (each part 0 to 99, without leading zeros) is a **release**. The tagged commit must be on `main`, or
  the run fails. It builds with `LOGGING=off`, `versionName` `X.Y.Z` and `versionCode` `(X·10000 + Y·100 + Z)·100`:
  `v1.2.3` is 1020300. `v0.0.0` fails, because its `versionCode` would be 0.
- **`diagnostic-N`** (N from 1, without leading zeros; the next unused number, which only names the build) is a
  **diagnostic build** of any commit on any branch. It builds with `LOGGING=on`, `versionName` `diagnostic-N` and
  `versionCode` = the newest release's `versionCode` + n. The newest release is the GitHub release with a tag
  `vX.Y.Z` published most recently before this one (none: 0). n counts the GitHub releases with a tag `diagnostic-*`
  published after it, this one included. Only GitHub releases published up to this one count, so a re-run gives the
  same `versionCode`. More than 99 fails. Example, in publish order: `v1.2.3` 1020300, `diagnostic-1` 1020301,
  `diagnostic-2` 1020302, `v1.2.4` 1020400, `diagnostic-3` 1020401.
- Any other tag fails the run.

"Published" means the GitHub release, not Google Play. The order is that of the GitHub releases' publish times. Drafts
do not count, the *pre-release* flag is ignored, and a GitHub release whose tag has another form counts for nothing. A
release tag is not compared with earlier ones, so a lower version after a higher one builds.

**Assumption: every release is uploaded to Google Play before the next diagnostic build.** A diagnostic build gets a
`versionCode` above the newest release's. A release that reaches Play only after diagnostic builds made after it has
a lower `versionCode` than they, and testers who installed one of them do not get it: Play gives each user the
highest `versionCode` of their tracks.

The run has three jobs. `version` computes the version from the tag, checks that a release tag is on `main` and shows
the result in its summary. `build` builds the bundle with `./gradlew --no-daemon bundleRelease`, unsigned, with
`APPLICATION_ID`, `DEVELOPER_NAME` and `DEVELOPER_EMAIL` from the repository variables, `LOGGING` and the version from
`version`, and without the Gradle cache. It checks that the bundle carries that app id and version. `sign` signs it
with the upload key. It runs in the environment `google-play`, only for a tag `v*` or `diagnostic-*` and only after
the maintainer approves it. It checks out nothing and runs no Gradle. It signs with `jarsigner` of the runner's JDK
(`-sigalg SHA256withRSA -digestalg SHA-256`) through the repository's action `.github/actions/sign-bundle`. It checks
that the bundle has exactly one signer, the upload certificate. Its summary shows the version and the upload
certificate's SHA-256, and the action's post step removes the keystore. The result is the artifact
`keltkey-play-‹versionName›` with `‹APPLICATION_ID›-‹versionName›.aab`, kept for 30 days, which you upload to Google
Play by hand. The workflow attaches nothing to the GitHub release and uploads nothing to Google Play.

Tracks: diagnostic builds go only to a testing track of their own with their own tester list, never to production
(release-without-logging M4, M5b). The closed test before production (12 testers, 14 days) uses releases, and its
testers are never on the diagnostic track, because a user on several tracks gets the highest `versionCode`
(release-without-logging M5c).

### One-time setup

1. **Create the upload keystore** on your computer, outside the repository:

   ```sh
   keytool -genkeypair -v -keystore keltkey-upload.p12 -storetype PKCS12 -alias upload \
     -keyalg RSA -keysize 4096 -validity 10000          # asks for the passphrase and your name
   keytool -list -v -keystore keltkey-upload.p12 -alias upload | grep 'SHA256:'   # the upload certificate
   base64 -w0 keltkey-upload.p12                       # Linux: the value of PLAY_UPLOAD_KEYSTORE_BASE64
   base64 < keltkey-upload.p12                         # macOS: the same value
   ```

   In PKCS12 the key password is the passphrase. Back up the file and its passphrase in two places of your own, for
   example an encrypted offline copy and a password manager; never commit either. If the key is lost, Play Console
   lets you request a reset of the upload key; Google keeps the app signing key, but no upload is possible until the
   reset. The upload key must be an RSA key: `sign` signs with `SHA256withRSA`, so the EC key of [Developer
   and signed builds](#developer-and-signed-builds) cannot be used. A separate upload key is recommended; nothing
   compares the upload certificate with the certificate lists, so an RSA key that is also on a list still signs.
2. **Create the environment `google-play`** under *Settings › Environments › New environment*:
   - *Required reviewers*: on, with yourself. Leave *Prevent self-review* off, or you cannot approve your own runs.
     Turn *Allow administrators to bypass configured protection rules* off, so every run waits for the approval.
   - *Deployment branches and tags*: *Selected branches and tags*; add the rules *Tag* `v*` and *Tag*
     `diagnostic-*`, and no branch rule.
   - *Environment secrets*: `PLAY_UPLOAD_KEYSTORE_BASE64` (the one-line Base64 of step 1),
     `PLAY_UPLOAD_KEYSTORE_PASSWORD` and `PLAY_UPLOAD_KEY_ALIAS` (`upload`). Never as repository secrets, which
     every workflow could reference.
3. **Create a tag ruleset** under *Settings › Rules › Rulesets › New ruleset › New tag ruleset*: name `release tags`,
   *Enforcement status* *Active*; *Bypass list*: yourself, as the role *Repository admin* if you are the only admin
   (otherwise a team that holds only you), *Always allow*; *Target tags*: *Include by pattern* `v*` and
   `diagnostic-*`; rules *Restrict creations*, *Restrict updates* and *Restrict deletions*. Then only you can create,
   move or delete these tags, also through a GitHub release that creates its tag.
4. **Check the repository variables** `APPLICATION_ID` (`app.keltkey`), `DEVELOPER_NAME` and `DEVELOPER_EMAIL` (see
   [Developer and signed builds](#developer-and-signed-builds)).

**Before each release:** check that the pinned lists are current: the last run of the workflow *update-pinned-lists*
is green and no branch `list-update/pinned-lists` waits. Otherwise merge its pull request first (see [Updating the
privileged-browser list](#updating-the-privileged-browser-list)).

### Each release or diagnostic build

1. For a release, the commit is on `main` and its `build` is green. For a diagnostic build, push its branch.
2. *Releases › Draft a new release*: *Choose a tag*, type the new tag (`vX.Y.Z`, or `diagnostic-N` with the next
   unused N) and choose *Create new tag on publish*; *Target*: `main` for a release, the branch or commit for a
   diagnostic build; *Publish release*. The commit must contain `play-release.yml`, or no run starts.
3. *Actions › play-release*, the run of this release: the summary of `version` shows the `versionName` and
   `versionCode`. When `build` has passed, the run waits at `sign`: *Review deployments*, tick `google-play`,
   *Approve and deploy*. Approve within a day: the unsigned bundle is kept for one day; after that, *Re-run all
   jobs*.
4. When `sign` has passed, download the artifact `keltkey-play-‹versionName›` from the run's page and unzip it. The
   summary of `sign` shows the upload certificate's SHA-256; it equals the *Upload key certificate* in Play Console.
   Because the alias `upload` is a secret, the log of `sign` shows every lowercase "upload" as `***`.
5. Play Console, on the track: *Create new release*, upload `‹APPLICATION_ID›-‹versionName›.aab`, then roll it out as
   the track needs. A release goes to internal testing, the closed test and production; a diagnostic build only to
   its own testing track.

### When a run fails

The GitHub release stays published; the workflow cannot tell that its run failed. A run fails when the release build
fails (`build-apk.yml` builds release bundles only on pull requests that change the build system, so R8 or
`checkReleaseNoLogging` can fail here first), when a variable or a secret is missing or wrong, when the approval is
rejected or not given within 30 days, when GitHub or a download fails, or when the tag is wrong (another form, a release tag not on `main`, more than 99
diagnostic builds).

- **Setup and transient failures:** fix the cause, then *Re-run all jobs* or *Re-run failed jobs*. A re-run gets the
  same `versionCode`.
- A run can be re-run only within 30 days of its start. After that, and when the approval was not given within 30
  days, publish a new GitHub release with a new tag.
- **Code or tag problems:** publish a new GitHub release with a new tag, such as `v1.2.5` after a failed `v1.2.4`.
- **Never delete a published GitHub release, and never turn one back into a draft and publish it again.** Either
  changes the counting, and a re-run or a later diagnostic build could repeat a `versionCode` Play already has, which
  Play refuses.
- **A release whose run failed still counts as the newest release** for later diagnostic builds. That is harmless:
  their `versionCode`s are above everything in Play and below the next release.
- **A release tag with a wrong future version** (such as `v9.0.0` instead of `v1.2.4`): do not approve its run, or
  reject it, and publish the correct release; a lower version after a higher one builds. Diagnostic builds made while
  the wrong release was the newest get its `versionCode` as their base: never upload them to Play. After such a tag,
  publish the correct release first, then new diagnostic builds.
- **A release whose tagged commit has no `play-release.yml`** starts no run, but it still counts.

### The first upload

The app is not yet in Play Console, so no app signing key exists yet.

1. Publish the release `v0.0.1` on `main` and download its bundle (`versionCode` 100), as above.
2. Upload it to a **draft** release on the internal testing track; neither send it for review nor roll it out. This
   upload sets up Play app signing and registers the upload key: check that the *Upload key certificate* SHA-256
   equals the one in the summary of `sign`.
3. Copy every app signing SHA-256 fingerprint Play Console shows under *Protected with Play › Play Store protection ›
   Manage Play app signing*, *App signing key certificate*: one per signing scheme Play shows (for a new app with
   hybrid signing, classical and ML-DSA). Never copy the *Upload key certificate*.
4. Publish the proof for them, one entry `app.keltkey=‹fingerprint›` per fingerprint in the TXT record
   `_keltkey-signing.keltkey.app` (see *Proof of possession* under [Developer and signed
   builds](#developer-and-signed-builds)); then add them to `app/signing-certificates/app.keltkey/certificates.txt` in
   a pull request and merge it.
5. Publish the release `v0.1.0` on `main` after that merge (`versionCode` 10000), so that its bundle has the list. In
   the internal testing draft, replace the bundle of `v0.0.1` with that of `v0.1.0`; `v0.0.1` is never rolled out.
   Roll it out to internal testers only, then install it from the internal testing track (not internal app sharing,
   which uses a different key and shows the stub) and check that the policy, not the stub, appears: device checks
   286 and 287 in the [tests log](TESTS.md).
6. Then send for review and roll out to the next track.

Google Play accepts the privacy policy as text within the app; the Play Console field for the privacy policy link
takes the website's URL.
~~~

### 11.2 `TECHNICAL.md`, other sections

- *Building*: the sentence on the command line winning over `.env` names `LOGGING`, `RELEASE_VERSION_CODE` and
  `RELEASE_VERSION_NAME`, and its example becomes
  `LOGGING=off RELEASE_VERSION_CODE=10000 RELEASE_VERSION_NAME=0.1.0 dotenvx run -- ./gradlew bundleRelease`.
- *Dev and release builds*:
  - The build table's rows *Play without logging* and *Play with logging*: the column *Automated CI checks* becomes
    "the workflow `play-release.yml` for a tag `vX.Y.Z`: the main check, `checkReleaseNoLogging`, the bundle check and
    the upload signature" and "… for a tag `diagnostic-N`: the bundle check and the upload signature". The command
    column adds `RELEASE_VERSION_CODE` and `RELEASE_VERSION_NAME`.
  - The sentence "Release builds (`‹APPLICATION_ID›`, upstream `app.keltkey`) have no signing configuration." gains
    "; the job `sign` of `play-release.yml` signs the bundle (see [Release procedure (Google
    Play)](#release-procedure-google-play))".
  - The *CI* bullet: "CI builds no release." becomes a sentence naming `play-release.yml`, its trigger and its
    three jobs with a link to the release procedure; the description of `tests.yml` adds the jobs `play-version`,
    `play-bundle-check` and `sign-bundle` with their paths, in the style of the existing list.
- *Developer and signed builds*:
  - *Release check*: the variables become `APPLICATION_ID`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL`, `LOGGING`,
    `RELEASE_VERSION_CODE` and `RELEASE_VERSION_NAME`, with the new message (§4.2) and the rules of §4.1. A sentence
    adds: "The workflow `play-release.yml` sets the version from the tag; locally set both on the command line, like
    `LOGGING`. Dev builds keep `versionCode` 2 and `versionName` 0.1.0."
  - *Certificate lists*: "the upload key never goes on a list either" becomes "the upload key must be an RSA key, so
    the EC dev key above cannot be it; an RSA upload key may be on a list, but a separate upload key is recommended
    (see [Release procedure (Google Play)](#release-procedure-google-play))".
    Upstream's release list remains "for only the Play app signing certificates".
  - The build table: the row *release* gets signing "upload key, by the job `sign` of `play-release.yml`
    (`jarsigner`)"; the row of failing release builds adds `RELEASE_VERSION_CODE` and `RELEASE_VERSION_NAME`.
- *Specs* table, after the row of `codeql-advanced`: `| — | CI release build for Google Play | `play-release-build` |`.

### 11.3 `FORKING.md`

The build table's rows *release* and *release without …* change as in `TECHNICAL.md`. Step 7 (*Configure your fork's
GitHub Actions*) gets one paragraph: a fork that publishes to Google Play creates its own upload keystore,
environment `google-play` and tag ruleset as in `TECHNICAL.md`'s *Release procedure (Google Play)*; without them,
publishing a GitHub release in the fork fails in `sign`. The upload key must be an RSA key, so the EC key of step 4
(*Create your own keystore*) cannot be used; a separate upload key is recommended.

### 11.4 `.env.example` and `.kiro/steering/keltkey-build-env.md`

- `.env.example`, *Logging*: the example command `(LOGGING=off dotenvx run -- ./gradlew bundleRelease)` becomes
  `(see Release version below for the full command)`.
- `.env.example` gets a group after *Logging*:

  ```
  # --- Release version ---
  # Release builds only; dev builds ignore them. The workflow play-release.yml sets them from the release's tag. Like
  # LOGGING, set them on the command line for a local release build:
  #   LOGGING=off RELEASE_VERSION_CODE=10000 RELEASE_VERSION_NAME=0.1.0 dotenvx run -- ./gradlew bundleRelease
  # RELEASE_VERSION_CODE=
  # RELEASE_VERSION_NAME=
  ```

- `keltkey-build-env.md`, *Gate*: "Release builds need `LOGGING=off` (or `on`) with the release variables
  `APPLICATION_ID`, `DEVELOPER_NAME` and `DEVELOPER_EMAIL`" adds "and `RELEASE_VERSION_CODE` and
  `RELEASE_VERSION_NAME`".

### 11.5 `TESTS.md`

- Checks 392–399 after 391, with ⬜ and the short forms of [device-test.md](device-test.md), until they are run.
- The *Summary* paragraph adds, after the insertion for 385–391, "and 392–399 (the CI release build, not run yet;
  392 on GitHub before the merge, 393–399 by the maintainer after it)". The note on 286 and 287 ("they wait for the
  later release change") becomes "they wait for the first upload (`v0.1.0`, check 397)".
- In checks 286 and 287, "needs the later release change" becomes "waits for the first upload (`v0.1.0`, check
  397)".

## 12. Security notes

- **Who can use the upload key.** GitHub gives the environment's secrets only to a job that names `google-play`, only
  for a ref that its deployment rules allow (the tags `v*` and `diagnostic-*`), and only after the required reviewer
  approved the run. A push or pull request run of a branch that names the environment is refused, because a branch
  is not an allowed ref. The tag ruleset lets only the maintainer create, move or delete those tags.
- **The workflow comes from the tagged commit.** A diagnostic tag runs that commit's `play-release.yml`,
  `version.py` and action, which could have been changed on that branch. The approval is where the maintainer
  decides that the commit may use the key.
- **Gradle and the key.** `build` has no secret and no environment. `sign` has no checkout, no Gradle, no cache and
  no third-party action besides the pinned artifact actions. The action passes passwords only through the
  environment of the tools that need them.
- **The bundle `sign` gets** comes from `build` of the same run, over the artifact store. The action checks its name
  and signs it; the bundle check in `build` compared its manifest with the computed version.
- **Permissions.** No job can write to the repository, so the release gets no asset and no tag changes. `version` and
  `build` read the repository; `sign` has no token permission.
- **The signed bundle** is public in the run's artifacts for 30 days. It holds no secret; only the Play developer
  account can upload it.

## 13. Error handling

Every failure fails its step and job, writes the message as an `::error::` annotation (or the tool's own message), and
stops the run before the later jobs; nothing retries. "Re-run" means *Re-run all jobs* or *Re-run failed jobs*, which
gives the same version; "new release" means a new GitHub release with a new tag (§11.1).

| Operation | Failure | Kind | What the run shows | Recovery |
|---|---|---|---|---|
| `version`: tag | another form, `v0.0.0` | fatal | §6.6 messages | new release |
| `version`: main check | not on `main` | fatal | §6.4 message | new release |
| `version`: main check | `git` fails | fatal | "Could not check whether ‹sha7› is on main: …" | re-run |
| `version`: releases API | HTTP error, network, timeout, not a list, more than 100 pages, a `next` page outside `GITHUB_API_URL` | fatal, transient for the first two | §6.3 messages | re-run; if it repeats, stop and ask the maintainer (M13) |
| `version`: releases | own release missing | fatal | §6.3 message | re-run once; else new release |
| `version`: n | more than 99 | fatal | §6.6 message | publish a release, then a new diagnostic release |
| `version`: payload, output files | unexpected | fatal | "The version script failed: ‹message›" and the traceback on stderr | re-run |
| `build`: setup | download or wrapper validation | fatal, transient | the action's message | re-run |
| `build`: Gradle | missing or invalid variable | fatal | the message of §4.2 | set the variable, re-run |
| `build`: Gradle | dependency verification, compile, R8, `checkReleaseNoLogging`, `checkReleaseAssets` | fatal | Gradle's message, `BUILD FAILED`; the reports in `reports-release` | fix the code on `main`, new release |
| `build`: bundle check | §7 conditions | fatal | §7 messages | fix the cause, new release |
| `sign`: approval | rejected | the job does not run | GitHub's message | *Re-run failed jobs* and approve within a day of the build (the unsigned bundle is kept one day), else *Re-run all jobs*; either only within 30 days of the run's start |
| `sign`: approval | not given in 30 days | the job does not run | GitHub's message | new release (a run cannot be re-run after 30 days) |
| `sign`: download | artifact missing or expired | fatal | the action's message | re-run all jobs |
| `sign`: action | §8.3 inputs | fatal | §8.3 messages, no summary | fix the secrets or variables, re-run |
| `sign`: action | invalid Base64 | fatal | "PLAY_UPLOAD_KEYSTORE_BASE64 is not valid Base64." | fix the secret, re-run |
| `sign`: action | a check of §8.4 step 4 | fatal | the check's message; summary; the fingerprint line once known; `signed/` deleted | fix the secret or the alias, re-run |
| `sign`: action | `jarsigner` refuses a key that is not RSA (§8.4 step 4.3) | fatal | "jarsigner could not sign app-release.aab. The upload key must be an RSA key (TECHNICAL.md, Release procedure (Google Play))." and jarsigner's own message | replace the keystore secrets with an RSA upload key, re-run |
| `sign`: action | `keytool` or `jarsigner` not on `PATH` | fatal | "‹tool› is missing on this runner image (not on PATH)." | stop and ask the maintainer (M13) |
| `sign`: action | any other exception | fatal | "The sign action failed: ‹message›", stack on stderr | re-run; if it repeats, stop and ask |
| `sign`: post | `RUNNER_TEMP` unset or removal fails | fatal | Node.js's error on stderr | GitHub-hosted runners discard the machine anyway; report it |
| `sign`: upload | no `signed/*.aab` | fatal | "No files were found …" | cannot happen after a passing action; report it |

No message prints a password, the Base64 value or the alias: the action prints only secret names, and the runner
masks the secrets' values in the log.

## 14. Testing

### 14.1 Unit tests

- **`ReleaseVersionTest`** (`app/src/test/java/app/keltkey/buildlogic/`, JUnit 4, runs with `testDevDebugUnitTest`):
  codes `1`, `10000`, `2100000000` pass; `0`, `01`, `2100000001`, `99999999999`, `-1`, `1.0`, `1e3`, `١` fail with
  the message of §4.1; names `1.2.3`, `diagnostic-3`, `a`, 50 characters pass; 51 characters, `.1`, `-x`, `1 2`,
  `1/2`, `ä` fail.
- **`version-test.py`** (`unittest`, next to the script):
  - `parse_tag`: `v1.2.3` → 1020300; `v0.0.1` → 100; `v0.1.0` → 10000; `v99.99.99` → 99999900; `v0.0.0` → code 0;
    `diagnostic-1`, `diagnostic-123456789`; `None` for `v1.02.3`, `V1.2.3`, `v1.2`, `v1.2.3.4`, `v100.0.0`,
    `v1.2.3 `, `diagnostic-0`, `diagnostic-01`, `diagnostic-`, `diagnostic-1234567890`, `diagnostic-x`, `release-1`.
  - `compute` for a release tag: values and `logging` `off`; `v0.0.0` raises.
  - The example of §3.3, each row computed with the releases published up to it.
  - Re-run stability: the same `diagnostic-2` with later releases in the list (`v1.2.4`, `diagnostic-3`) gives
    1020302.
  - No release before: `diagnostic-1` → 1, `diagnostic-2` → 2.
  - Drafts and entries without `published_at` are ignored; a pre-release counts like any release; a tag of another
    form counts for nothing and is never a base release.
  - Ties: two releases with the same `published_at` are ordered by `id`, and each gets its own n.
  - The 99th diagnostic build after `v1.2.3` is 1020399; the 100th raises.
  - A lower version after a higher one: `v9.0.0`, `v1.2.4`, `diagnostic-1` → 1020401.
  - A failed release still counts: the list's order alone decides.
  - The own release missing from the list raises; a malformed `published_at` raises.
  - `on_main` on a temporary repository (`git init`, commits with `-c user.name=… -c user.email=…`, a branch `main`
    pushed to a bare clone and fetched as `refs/remotes/origin/main`): the tip and an ancestor are on main; a commit
    of another branch is not; an unknown SHA raises.
  - `list_releases` with a stub `urlopen`: two pages joined through `Link`, a `next` URL outside `GITHUB_API_URL` raises
    without being requested, HTTP 500, a timeout, a body that is not a list, the 101st page.
  - `main` with a temporary event file, `GITHUB_OUTPUT` and `GITHUB_STEP_SUMMARY`: the output lines and the summary
    for a release and a diagnostic build; on failure one `::error::` line, exit 1, nothing in `GITHUB_OUTPUT`; a
    message with a newline is escaped.
- **`check-bundle-test.sh`** (Bash, next to the script): a temporary repository root with a zip at
  `app/build/outputs/bundle/release/app-release.aab` holding `base/manifest/AndroidManifest.xml` and
  `base/resources.pb`, and a stub `aapt2` under `$ANDROID_HOME/build-tools/37.0.0/` that checks with `unzip -l` that
  its zip holds both files at the top and prints `$STUB_BADGING` (or exits with `$STUB_EXIT`). Cases: all equal
  (exit 0, the summary and log line); package, `versionCode` and `versionName` differ (each its message); the bundle
  missing; `resources.pb` missing; `aapt2` failing; `aapt2` printing no `package:` line.
- **`sign-bundle.test.mjs`** (`node:test`): the pure functions of §8.2; `run()` with a temporary workspace, a stub
  `keytool` and `jarsigner` (shell scripts on a temporary `PATH` that record their arguments and environment and
  print PEM constants), covering the secrets check (no value printed), the three input checks, invalid Base64, the
  keystore's mode `0600` and `wx`, each check of §8.4 step 4, the summary for success and failure, the fingerprint
  line, `signed/` deleted after a failure, a missing tool, that no password is an argument, and that `INPUT_*` and
  `ACTIONS_*` never reach a tool; `sign-bundle.mjs` and `post.mjs` started as child processes (the entry guard, the
  removal of the keystore, a missing file). The PEM constants are certificates of throwaway keys made once with
  `keytool`; no key is committed.

### 14.2 Gradle runs (local, with the environment of keltkey-build-env.md)

1. The gate: `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug`, then `LOGGING=off ./gradlew
   --no-daemon assembleDev`.
2. `LOGGING=off APPLICATION_ID=app.keltkey DEVELOPER_NAME=… DEVELOPER_EMAIL=… RELEASE_VERSION_CODE=1020300
   RELEASE_VERSION_NAME=1.2.3 ./gradlew --no-daemon bundleRelease assembleRelease`: passes `checkReleaseNoLogging`;
   `aapt2 dump badging` of the release APK shows the version; `check-bundle.sh` with `ANDROID_HOME`,
   `BUILD_TOOLS_VERSION=37.0.0` and the three values passes on the bundle; `jarsigner -verify` reports "jar is
   unsigned.".
3. The same without `RELEASE_VERSION_CODE`, without `RELEASE_VERSION_NAME`, with `RELEASE_VERSION_CODE=0` and with
   `RELEASE_VERSION_NAME=a/b`: each fails at `checkReleaseVariables` with §4.2's message naming the variable.
4. `RELEASE_VERSION_CODE=1020300 RELEASE_VERSION_NAME=1.2.3 ./gradlew --no-daemon assembleDev`: `aapt2 dump badging`
   shows `versionCode='2' versionName='0.1.0'`.
5. `docs/scripts/update-verification-metadata.sh --verify` passes (or its release line alone, run as the script runs
   it); the pull request's `build` runs it in the strict mode in any case.

### 14.3 Static checks

- With actionlint 1.7.7 or later, a release binary checked against its published checksum,
  `actionlint -ignore 'specifying action "\$/\.github/actions/sign-bundle" in invalid format'
  .github/workflows/play-release.yml .github/workflows/tests.yml` reports nothing. The ignored message is
  actionlint's only complaint about `$/`, a syntax newer than actionlint 1.7.7. No other `-ignore` is allowed.
- A Python check with PyYAML's `yaml.safe_load` (`on` is read as `True`) on `play-release.yml`: the triggers are exactly `{release: {types: [published]}}`; the top-level `permissions` is
  `{}`; `version` and `build` have `{contents: read}`, `sign` `{}`; only `sign` has `environment`, and it is
  `google-play`; `secrets` occurs only in `sign`'s steps (searched in the parsed document as JSON); every job has
  `timeout-minutes`; no `run` contains `${{`; every `run` has at most 5 lines; on the raw file every `uses:` line
  ends in `@‹40 hex› # v‹n›` except `uses: $/.github/actions/sign-bundle`; the steps `setup-java`, `setup-android`,
  *Install Android platform and build tools* and `setup-gradle` of `build` equal those of `build-apk.yml`'s `build`
  as parsed YAML, apart from `cache-disabled`.
- The same pin check and `actionlint` cover the three new jobs of `tests.yml`.

### 14.4 The action once with the real tools (local, not committed)

With the bundle of §14.2 step 2 in a temporary workspace as `unsigned/app-release.aab`, a throwaway PKCS12 RSA key
made with `keytool` in a temporary folder outside the repository, and the environment variables the runner would set (`INPUT_*`,
`GITHUB_WORKSPACE`, `GITHUB_STEP_SUMMARY`, `RUNNER_TEMP`, `GITHUB_REF_NAME`, `GITHUB_SHA`), `node sign-bundle.mjs`
then `node post.mjs`: exit 0; `signed/app.keltkey-1.2.3.aab` exists; `jarsigner -verify` prints "jar verified.";
`keytool -printcert -rfc -jarfile` gives one certificate, the throwaway key's; the summary shows the fingerprint; the
keystore is gone. The key is deleted afterwards.

### 14.5 On GitHub

Check 392 on the pull request. The workflow itself can run only after the merge and the maintainer's setup: checks
393–399.

## 15. Facts to verify first (T16)

| # | Fact | Status or how | If it does not hold |
|---|---|---|---|
| F1 | AGP 9.5.3's `variant.outputs[].versionCode` and `versionName` reach the release APK and the bundle's manifest | verified on 2026-12-06 in a scratch copy (§4.2) | — |
| F2 | `aapt2` 37.0.0 `dump badging` reads a zip of a bundle's `AndroidManifest.xml` and `resources.pb` | verified on 2026-12-06 with an AGP bundle | — |
| F3 | `jarsigner` signs an AGP bundle with `-storepass:env`, `-keypass:env`, `-sigalg SHA256withRSA -digestalg SHA-256`; `jarsigner -verify` prints "jar verified." for it and "jar is unsigned." with exit 0 for an unsigned bundle; `keytool -printcert -rfc -jarfile` prints one block per signer | verified on 2026-12-06 with JDK 25 | — |
| F4 | `jarsigner` and `keytool` are on `PATH` in a job of `ubuntu-latest` without `setup-java` | the job `sign-bundle` of the pull request (`type -P`, §9, check 392), then the first `sign` run (check 394) | stop and ask the maintainer (M13) |
| F5 | `actions/download-artifact` and `actions/upload-artifact` work in a job with `permissions: {}` | the first `sign` run | stop and ask the maintainer |
| F6 | `uses: $/…` resolves in a `release` run in a job with `permissions: {}` | the first `sign` run | stop and ask the maintainer |
| F7 | `zip` and `unzip` are on the runner image | the job `sign-bundle` of the pull request (`type -P`, §9, check 392), then the first `build` run | stop and ask the maintainer |
| F8 | The releases API answers with `contents: read`, and the payload's `release.id` is in its list | check 398 | stop and ask the maintainer |
| F9 | A checkout with `fetch-depth: 0` in a `release` run has `refs/remotes/origin/main` | check 394 | stop and ask the maintainer |

## 16. Manual checks (T17)

`TESTS.md` checks **392–399**, written out in [device-test.md](device-test.md). The implementer runs 392 on the pull
request. After the merge the maintainer does the setup of §11.1 and runs 393–399: the setup itself (393), `v0.0.1` as
a Play draft (394, 395), the fingerprint pull request (396), `v0.1.0` (397), a diagnostic build from a branch (398)
and the stability of a re-run (399).
