# KeltKey — Design: two checkboxes for the manual build-apk run

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md)

**Citation style.** This spec's maintainer decisions are **M1–M4**, its technical decisions **T1–T6**. Decisions of
earlier specs are qualified with their spec folder name.

## 0. Decision log (authority)

### Maintainer decisions

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MUST | **A manual run of `build-apk.yml` offers the checkbox *Also build a release build signed with a throwaway key*** (R). | — |
| M2 | MUST | **R's app id is `‹APPLICATION_ID›.fakerelease`.** | — |
| M3 | MUST | **R gets the list folder `app/signing-certificates/app.keltkey.fakerelease/` with an empty list**; `checkReleaseVariables` is unchanged. | — |
| M4 | MUST | **The *LOGGING* choice of the manual run becomes the checkbox *Also build the dev build without logging*.** | **release-without-logging M28**, as far as a manual run builds the dev build without logging with *LOGGING* set to `off` |

### Technical decisions

| # | Decision | Where |
|---|---|---|
| T1 | **Inputs:** the boolean inputs `NOLOG` (*Also build the dev build without logging*) and `FAKERELEASE` (*Also build a release build signed with a throwaway key*), both default `false`; `LOGGING` is gone. `build-nolog` runs on a push or on a manual run with `inputs.NOLOG`. *INSECURE* is unchanged. | §1 |
| T2 | **The job `build-fakerelease`** runs only on a manual run with `inputs.FAKERELEASE`, with no secret, set up as `build-insecure`. It runs `check-config.sh` with the repository variables, then `./gradlew --no-daemon assembleRelease` with `APPLICATION_ID` = `vars.APPLICATION_ID` + `.fakerelease`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL`, `LOGGING=off`, `RELEASE_VERSION_CODE=1` and `RELEASE_VERSION_NAME=0.0.0` (the placeholders of `update-verification-metadata.sh`). | §2 |
| T3 | **Signing in the same job:** `.github/workflows/build-apk/sign-fakerelease.sh` creates an RSA key with `keytool` under `$RUNNER_TEMP`, signs `app/build/outputs/apk/release/*-unsigned.apk` (F1) with `apksigner` of `BUILD_TOOLS_VERSION` as `‹APPLICATION_ID›.fakerelease-nolog.apk`, runs `apksigner verify`, writes the certificate's SHA-256 to the step summary and deletes the keystore. The key is no secret and is never stored. No test script: check 414 covers it. | §2 |
| T4 | **The artifact `keltkey-fakerelease-apk`** holds only the signed R, with the default retention; `combine` does not take it. | §2 |
| T5 | **Documentation** as §3. | §3 |
| T6 | **Facts to verify** (task 1): §4. | §4 |

## 1. The inputs

```yaml
workflow_dispatch:
  inputs:
    NOLOG:
      description: "Also build the dev build without logging"
      type: boolean
      default: false
    INSECURE:   # unchanged
    FAKERELEASE:
      description: "Also build a release build signed with a throwaway key"
      type: boolean
      default: false
```

`build-nolog`: `if: github.event_name == 'push' || (github.event_name == 'workflow_dispatch' && inputs.NOLOG)`. The
comments of `build-apk.yml` that name *LOGGING* `off` name the checkbox instead.

## 2. The job `build-fakerelease`

Steps: checkout without credentials, Java 25, the Android SDK with `platforms;android-37.1` and
`build-tools;$BUILD_TOOLS_VERSION`, Gradle with `cache-provider: basic`, *Check the configuration*, *Build the release
APK* (T2), *Sign with a throwaway key* (T3), the upload (T4). Every value reaches a `run:` through `env:`; every action
is pinned to the SHA the other jobs use. The comment of `checkReleaseVariables` in `app/build.gradle.kts` ("a release
build exists only for the Play upload") names R as the second use.

R shows the stub (its list is empty) and, as every release build, no log messages. A fork with another
`APPLICATION_ID` needs its own folder `‹APPLICATION_ID›.fakerelease/`; without it, `checkReleaseVariables` fails with
its existing message, which names the folder.

## 3. Documentation

- `TECHNICAL.md`: *Getting an APK without building* and the CI section say "with *Also build the dev build without
  logging* ticked" where they say "with *LOGGING* set to `off`", and describe the third checkbox, R, its app id, its
  artifact and its folder. The *Specs* table gets the row `build-apk-inputs`.
- `FORKING.md`: the folder `‹APPLICATION_ID›.fakerelease/` for forks that use the checkbox.
- `TESTS.md`: checks 414 and 415 as not run, and the summary sentence for them.

## 4. Facts to verify

- F1: Gradle writes R as `app/build/outputs/apk/release/app-release-unsigned.apk`, because `app/build.gradle.kts`
  names only the dev and insecure APKs after their app id. The APK is already aligned for 16 KB pages (`zipalign -c -P
  16 4` passes), so `apksigner` signs it without `zipalign`. Verified locally.
- F2: `assembleRelease` with the suffixed app id needs no `.dev` folder, only `app.keltkey.fakerelease/`; it runs
  `checkReleaseVariables` and `checkReleaseNoLogging`. Verified locally.
- F3: *proof of possession* of `signing-certificates.yml` passes for a new folder with 0 certificates.
