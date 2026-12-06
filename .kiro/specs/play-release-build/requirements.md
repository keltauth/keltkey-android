# Requirements: CI release build for Google Play

Related: [design](design.md) ("M*n*", "T*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [workflow rules](../../steering/keltkey-workflows.md) · [docs rules](../../steering/keltkey-docs.md) · [build environment](../../steering/keltkey-build-env.md) · [release-without-logging design](../release-without-logging/design.md) · [signed-build-policy design](../signed-build-policy/design.md) · [post-build-signing design](../post-build-signing/design.md)

## Introduction

KeltKey has an empty app entry in Google Play Console. No CI workflow builds a release yet: `TECHNICAL.md` only lists
the requirements that a later release change must meet, and Gradle builds every release unsigned with a fixed
`versionCode` 2 and `versionName` 0.1.0.

After this change, publishing a GitHub release starts a new workflow, `.github/workflows/play-release.yml`. The
release's tag decides what it builds. A tag `vX.Y.Z` builds a release from `main` without logging. A tag
`diagnostic-N` builds a diagnostic build with logging from any commit. The `versionCode` and `versionName` follow from
the tag and from the order in which GitHub releases were published. Gradle gets the version from the environment and
builds the Android App Bundle unsigned. A separate job, the only one with the upload key, signs the bundle with
`jarsigner`. It runs in the GitHub environment `google-play`, which only the maintainer can approve. The signed
bundle is an artifact of the run, which the maintainer uploads to Google Play by hand.

`TECHNICAL.md` gets a new *Release procedure (Google Play)*: the maintainer's one-time setup, the steps for each
release, what to do when a run fails, and the first upload. The first upload is a throwaway draft `v0.0.1` that
yields the app signing fingerprints, followed by the pull request that lists them and the release `v0.1.0`.

The maintainer's decisions are recorded in the [design's decision log](design.md#0-decision-log-authority), which is
the authority.

## Glossary

- **The workflow:** `.github/workflows/play-release.yml`.
- **Release tag:** a tag `vX.Y.Z` whose parts X, Y and Z are each 0 to 99, written without leading zeros.
- **Diagnostic tag:** a tag `diagnostic-N` whose N is a whole number from 1 upwards, written without leading zeros.
  N only names the build; it is not part of the `versionCode`.
- **Release:** the Play build of a release tag, with `LOGGING=off`.
- **Diagnostic build:** the Play build of a diagnostic tag, with `LOGGING=on` (release-without-logging M4).
- **GitHub release:** a release on the repository's *Releases* page. It is *published* when it is not a draft; its
  pre-release flag plays no part here.
- **Publish order:** the published GitHub releases sorted by their publish time (`published_at`), and by their id when
  two have the same time.
- **Counted releases:** for one run, the published GitHub releases in publish order up to and including the run's own
  GitHub release.
- **Base release:** for a diagnostic build, the last counted release before the run's own one whose tag is a release
  tag. A diagnostic build may have none.
- **Upload key:** the key in the upload keystore that signs the bundle for Play Console. Google Play re-signs the app
  with its app signing key.
- **The environment:** the GitHub environment `google-play`, which holds the upload key's secrets.

## Requirements

### Requirement 1: The trigger (M1)

1. The workflow SHALL run only when a GitHub release is published (`release` with `types: [published]`). It SHALL have
   no `push`, `pull_request`, `schedule` or `workflow_dispatch` trigger, and SHALL NOT use `pull_request_target`.

### Requirement 2: The version from the tag (M2, M3, M18)

1. For a release tag `vX.Y.Z` the run SHALL build with `LOGGING=off`, `versionName` `X.Y.Z` and `versionCode`
   `(X·10000 + Y·100 + Z) · 100`.
2. For a release tag, the run SHALL fail before anything is built when the tagged commit is not on `main`, that is,
   not an ancestor of, or equal to, the tip of `main`.
3. For a diagnostic tag `diagnostic-N` the run SHALL build the tagged commit from any branch, with `LOGGING=on`,
   `versionName` `diagnostic-N` and `versionCode` `b + n`. b is the base release's `versionCode` (0 without a base
   release). n is the number of counted releases with a diagnostic tag after the base release (from the first counted
   release when there is none), the run's own release included.
4. When n is more than 99, the run SHALL fail before anything is built.
5. A re-run of a run SHALL compute the same `versionCode` and `versionName`, whatever GitHub releases were published
   after the run's own one.
6. For any other tag, and for the release tag `v0.0.0` (whose `versionCode` 0 Android does not accept), the run SHALL
   fail before anything is built, naming the tag.
7. Draft GitHub releases and GitHub releases whose tag is neither a release tag nor a diagnostic tag SHALL NOT be
   counted towards n and SHALL NOT be a base release.
8. A release tag MAY have a lower version than an earlier GitHub release's; the run does not compare them (M18).

### Requirement 3: The release bundle in Gradle (M5, M7)

1. A release build (`assembleRelease`, `bundleRelease`) SHALL take its `versionCode` from `RELEASE_VERSION_CODE` and
   its `versionName` from `RELEASE_VERSION_NAME`.
2. A release build SHALL fail at `checkReleaseVariables` when one of them is not set or invalid, and the message SHALL
   name every missing or invalid variable together with the ones the check already names (design §4.2).
3. Dev builds SHALL keep `versionCode` 2 and `versionName` 0.1.0, whether or not the two variables are set.
4. Gradle SHALL NOT get the upload key or any of its secrets. The release bundle SHALL be built unsigned.
5. The workflow's release build SHALL get `APPLICATION_ID`, `DEVELOPER_NAME` and `DEVELOPER_EMAIL` from the repository
   variables (`vars.*`) and SHALL fail without them, as every release build does (signed-build-policy M10).
6. A release built with `LOGGING=off` SHALL pass `checkReleaseNoLogging`, as every release build without logging does
   (release-without-logging M3).
7. Before the bundle leaves the build job, the job SHALL check that the bundle's manifest has the package
   `APPLICATION_ID`, the computed `versionCode` and the computed `versionName`, and SHALL fail otherwise.

### Requirement 4: Signing (M5, M6, M14–M17)

1. A job `sign` SHALL sign the bundle with `jarsigner`, and SHALL NOT check out the repository or run Gradle (M5).
   It MAY use the runner's preinstalled JDK with `-sigalg SHA256withRSA -digestalg SHA-256` and no `setup-java` (M14),
   which this design does; it uses no cache.
2. `sign` SHALL be the only job that references the environment `google-play`, and the only job that references the
   secrets `PLAY_UPLOAD_KEYSTORE_BASE64`, `PLAY_UPLOAD_KEYSTORE_PASSWORD` and `PLAY_UPLOAD_KEY_ALIAS`.
3. The signing logic MAY be a JavaScript action of the repository (M16); this design makes it
   `.github/actions/sign-bundle`, referenced as `uses: $/.github/actions/sign-bundle`, with Node.js built-ins only and
   tools started without a shell. Passwords SHALL reach the tools only through the environment, never as an argument
   or in a log.
4. The action SHALL fail, naming the missing secrets but never a value, when one of the three secrets is blank.
5. The action SHALL leave a signed bundle only when it verifies: `jarsigner -verify` reports "jar verified.", and the
   bundle has exactly one signing certificate, the one in the upload keystore.
6. The action's post step SHALL remove the decoded keystore, also after a failure or a cancellation.
7. The job summary of `sign` SHALL show the bundle's file name, its `versionName` and `versionCode`, the tag and
   commit, the upload certificate's CN and SHA-256 fingerprint in Play Console format, and whether the bundle was
   signed. The job log SHALL show the fingerprint line also when a check fails after the certificate was read.
8. The upload key MAY be on a certificate list in `app/signing-certificates/`; nothing compares the upload
   certificate with the lists (M17).

### Requirement 5: The result (M8)

1. The result MAY be the signed bundle as a workflow artifact, which the maintainer uploads to Google Play by hand
   (M8). This design does that: a run that passes uploads the signed bundle `‹APPLICATION_ID›-‹versionName›.aab` as
   the artifact `keltkey-play-‹versionName›`.
2. The bundle MAY also be attached to the GitHub release or uploaded to Google Play automatically (M8). This design
   does neither.

### Requirement 6: Workflow rules (M6, M20)

1. The workflow SHALL set `permissions: {}` at the top. The jobs `version` and `build` SHALL have only
   `contents: read`; `sign` SHALL have `permissions: {}`.
2. Every `uses:` SHALL name an action pinned to a full 40-character commit SHA with a version comment, apart from the
   repository's own `$/.github/actions/sign-bundle`.
3. No `run:` value SHALL contain `${{`.
4. Every inline script SHALL have at most 5 lines. Longer scripts SHALL live in `.github/workflows/play-release/`, and
   each script's test SHALL run in its own job of `.github/workflows/tests.yml`, with a block in
   `.github/workflows/tests/changes.sh` (keltkey-workflows.md).
5. Every job SHALL have a `timeout-minutes`.

### Requirement 7: Tests

1. Unit tests of the version computation SHALL cover release tags, the diagnostic n (including the example of
   design §3.3 and the stability of a re-run), the base 0, the limit of 99, invalid tags, a release tag not on `main`,
   drafts, ties in publish time and a lower version after a higher one. They SHALL run locally and in the job
   `play-version` of `tests.yml`.
2. The bundle check SHALL have a test with a stub `aapt2`, run in the job `play-bundle-check`.
3. The action SHALL have `node:test` tests of its pure functions, of `run()` with stub tools and of both entry files,
   run in the job `sign-bundle`.
4. `buildSrc`'s rules for the two Gradle variables SHALL have JVM unit tests that run with `testDevDebugUnitTest`.

### Requirement 8: Documentation (M4, M9, M11, M19)

1. `TECHNICAL.md` *Release procedure (Google Play)* SHALL be rewritten as design §11.1 says: the tag rules and the
   version scheme, the documented assumption of M4, the jobs, the maintainer's one-time setup step by step, the steps
   for each release, what to do when a run fails (M19), the first upload (`v0.0.1` draft, the fingerprint pull
   request, `v0.1.0`) without a re-upload step, that the upload key must be an RSA key, and the recommendation to keep the upload key
   separate.
2. The rest of `TECHNICAL.md`, `FORKING.md`, `.env.example`, `.kiro/steering/keltkey-build-env.md` and `TESTS.md`
   SHALL change as design §11 says. `README.md` and `ROADMAP.md` SHALL NOT change.
3. `TESTS.md` and `device-test.md` SHALL hold checks 392–399.

### Requirement 9: Spec (M10, M11)

1. This spec folder SHALL hold `requirements.md`, `design.md`, `tasks.md` and `device-test.md`.
2. The decision log SHALL name every decision of a merged spec that this change overrides. No spec under
   `.kiro/specs/` other than this one SHALL change.

## Non-functional requirements

1. **Supply chain.** The build job SHALL run Gradle with strict dependency verification and without the Gradle cache
   of other runs, so the release bundle depends on no state that another run wrote.
2. **Separation.** Gradle, its plugins and dependencies, the Gradle cache and the repository checkout SHALL never run
   in the job that holds the upload key.
3. **Reproducible numbering.** The `versionCode` of a run SHALL depend only on the run's tag and the counted
   releases.

## Acceptance criteria

1. The gate of `keltkey-build-env.md` passes: `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug`
   and `LOGGING=off ./gradlew --no-daemon assembleDev`.
2. `LOGGING=off` `bundleRelease` with `APPLICATION_ID=app.keltkey`, both developer variables,
   `RELEASE_VERSION_CODE=1020300` and `RELEASE_VERSION_NAME=1.2.3` builds an unsigned bundle that passes
   `checkReleaseNoLogging`. `check-bundle.sh` passes on it with those values, and `jarsigner -verify` reports it as
   unsigned.
3. The same build without `RELEASE_VERSION_CODE`, without `RELEASE_VERSION_NAME`, and with `RELEASE_VERSION_CODE=0`,
   fails at `checkReleaseVariables`, naming the variable.
4. `assembleDev` with both variables set gives an APK with `versionCode` 2 and `versionName` 0.1.0 (`aapt2 dump
   badging`).
5. `ReleaseVersionTest`, `python3 .github/workflows/play-release/version-test.py`,
   `.github/workflows/play-release/check-bundle-test.sh` and `node --test
   .github/actions/sign-bundle/sign-bundle.test.mjs` pass locally.
6. The action, run once locally on the bundle of criterion 2 with a throwaway PKCS12 RSA key, the real `jarsigner` and
   the real `keytool`, writes a bundle that `jarsigner -verify` reports as "jar verified." and whose one certificate is
   the throwaway key's (design §14.4).
7. `actionlint -ignore 'specifying action "\$/\.github/actions/sign-bundle" in invalid format'
   .github/workflows/play-release.yml .github/workflows/tests.yml` (actionlint 1.7.7 or later) reports nothing. The
   ignored message is actionlint's only complaint about `$/`, a syntax newer than actionlint 1.7.7; no other `-ignore`
   is allowed. The static check of design §14.3 passes: the
   trigger, the permissions, the pins, no `${{` in `run:`, at most 5 lines per `run:`, `environment` and `secrets.`
   only in the job `sign`, and every job with a `timeout-minutes`.
8. On the pull request, `build` of `build-apk.yml` (in the strict mode, since the change touches the build system) and
   `tests` of `tests.yml` pass, with the jobs `play-version`, `play-bundle-check` and `sign-bundle` run and passed
   (check 392).
9. `git diff main --stat` lists only the files of design §2.
10. After the merge and the maintainer's setup, checks 393–399 of [device-test.md](device-test.md) pass:
    `v0.0.1` as a Play draft, the fingerprint pull request, `v0.1.0`, a diagnostic build and its re-run.

## Out of scope

- An automatic upload to Google Play (a service account).
- Attaching the bundle to the GitHub release.
- F-Droid.
- A release build in `build-apk.yml` on `main`.
