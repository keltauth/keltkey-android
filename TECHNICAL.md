# KeltKey technical README

This file is for developers and maintainers: how KeltKey is built, how it works and why. For installing and using KeltKey, see the [README](README.md). The results of every manual device check are in the [tests log](TESTS.md).

## Building

You need either **Android Studio** (latest stable) or **JDK 17+ plus the Android SDK**. The build itself runs on Java 25, set in `gradle/gradle-daemon-jvm.properties`: Gradle uses an installed Java 25, or downloads one through foojay.io on the first build if none is installed.

- **Android Studio:** *File › Open* the repository folder, wait for the Gradle sync, then *Run ▶* (the dev build with logging). Plain *Run ▶* installs Gradle's output directly, so it works only for key-less builds, without `APPLICATION_ID`. The two shared run configurations in `.run/`, *Phone, with logging* and *Phone, without logging*, run `assembleDev` with `LOGGING` set to `on` or `off` as their *Before launch* task, then `docs/scripts/sign-dev-apk.sh --phone` in the Terminal tool window, which signs a developer build (apksigner asks for the passphrase there) or passes a key-less build through unsigned, and installs the build on the one phone connected by USB (`adb -d install -r`). They are *Shell Script* run configurations: they need the *Shell Script* plugin, which is bundled and on by default (*Settings › Plugins*), and Android Studio Panda 1 | 2025.3.1 or newer, because older versions ignore the `LOGGING` variable of the *Before launch* task and build the dev build with logging. There is no shared run configuration for the emulator or the insecure test build (spec `insecure-build` M21); see [Emulator](#emulator). Studio's Gradle sees `APPLICATION_ID` only in Studio's own environment: start Studio from a shell where it is exported (on macOS `"/Applications/Android Studio.app/Contents/MacOS/studio"`, on Linux `studio.sh`), or export it in your shell profile, which Studio loads at startup also when it is started from the Dock or a launcher. Either way, a change needs a restart of Studio.
- **Command line:** tell Gradle where the SDK is, either with `ANDROID_HOME` or a `local.properties` file (never committed) containing `sdk.dir=/path/to/android-sdk`. Then:

  ```sh
  ./gradlew assembleDev               # the dev build with logging: app/build/outputs/apk/dev/‹application id›-logging.apk, with APPLICATION_ID ‹APPLICATION_ID›.dev-logging-unsigned.apk
  LOGGING=off ./gradlew assembleDev   # the dev build without logging: …-nolog.apk, with APPLICATION_ID …-nolog-unsigned.apk
  docs/scripts/sign-dev-apk.sh        # signs the developer build of the last assembleDev (see Dev and release builds, Local)
  ./gradlew assembleInsecure          # the insecure test build, which accepts software keys (see Emulator): app/build/outputs/apk/insecure/‹application id›-logging.apk
  docs/scripts/sign-dev-apk.sh --insecure   # signs the insecure developer build of the last assembleInsecure
  ./gradlew testDevDebugUnitTest      # runs the JVM unit tests (WebAuthn/CBOR encoding, attestation checks, request/response JSON)
  ./gradlew lintDevDebug              # runs lint
  ```

  Unit tests and lint run only on the dev build with logging and on the insecure test build, as `testInsecureUnitTest` and `lintInsecure` (see [Dev and release builds](#dev-and-release-builds)). Both dev builds write to the same folder, so the second build deletes the first one's APK; copy it out first if you need both. The build variables can be kept in a `.env` file (start from [`.env.example`](.env.example)) and loaded with `dotenvx run -- ./gradlew …`. A variable set on the command line wins over the file, so a release build sets `LOGGING`, `RELEASE_VERSION_CODE` and `RELEASE_VERSION_NAME` there: `LOGGING=off RELEASE_VERSION_CODE=10000 RELEASE_VERSION_NAME=0.1.0 dotenvx run -- ./gradlew bundleRelease`.

The two small test apps that some device checks need (a probe app that asks for passkeys silently, and an app that occupies Keystore operation slots) are in [`tools/test-apps/`](tools/test-apps/README.md), outside the app build: the root `settings.gradle.kts` does not include them, and the gate and the release builds never build them; `build-apk.yml` builds them strictly for a pull request with a build-system change (see [Dependency verification](#dependency-verification)) and, on a manual run with *Also build the test apps* ticked, in the numbered copies the device checks use (see [Getting an APK without building](#getting-an-apk-without-building)). [`tools/test-apps/README.md`](tools/test-apps/README.md) says how to build and install them (spec `app-check-on-use` M13).

### Getting an APK without building

These builds are for developing KeltKey; users get KeltKey from Google Play (see [Getting KeltKey](README.md#getting-keltkey)). Every push and pull request is built on GitHub. Open the *Actions* tab, pick a run, download the `keltkey-dev-logging-apk` artifact (the dev build with logging, signed by the job `sign`) from *Artifacts*, and unzip it. Pull request runs without the dev key upload no signed APK: a run of a fork's pull request uploads no APK at all, and a run Dependabot triggers uploads at most the unsigned `keltkey-dev-logging-unsigned`. The `…-unsigned` artifacts are internal: they are kept for one day, and Android installs them only once they are signed. Pushes to `main` and manual runs with *Also build the dev build without logging* ticked (*Run workflow* on the *build-apk* workflow, any branch) also build the dev build without logging: `keltkey-dev-nolog-apk` holds it, and `keltkey-dev-apks` holds both APKs. A pull request run with a build-system change (see [Dependency verification](#dependency-verification)) from a branch of this repository also produces `keltkey-dev-nolog-apk` and `keltkey-dev-apks`. A Dependabot run with a build-system change uploads no APK. A manual run with *INSECURE* ticked also uploads `keltkey-dev-insecure-apk`, the insecure test build signed with the dev key; nothing else builds it (spec `insecure-build` M10). A manual run with *Also build a release build signed with a throwaway key* ticked also uploads `keltkey-fakerelease-apk`: a release build without logging with the app id `‹APPLICATION_ID›.fakerelease` (`app.keltkey.fakerelease-nolog.apk`), so it installs next to the Play version and never stands in its way. It is signed with a key the run creates and then deletes, whose SHA-256 the run's summary shows; its list `app/signing-certificates/‹APPLICATION_ID›.fakerelease/` is empty, so it shows the privacy-policy stub (spec `build-apk-inputs` M1–M3). Nothing else builds it. A manual run with *Also build the test apps* ticked also uploads `keltkey-test-apps`: the probe as copies 1 to 3 and the slot occupier as copies 1 to 17 of [`tools/test-apps/`](tools/test-apps/README.md), each named after its application id, from `app.keltkey.testapp.probe.copy1.apk` to `app.keltkey.testapp.probe.copy3.apk` and from `app.keltkey.testapp.slots.copy1.apk` to `app.keltkey.testapp.slots.copy17.apk`, with the labels *Probe 1* … *Probe 3* and *Slots 1* … *Slots 17*. They are built with strict dependency verification and signed with the job's debug key, which is new on every runner, so the APKs of two runs do not install over each other (spec `build-test-apps` M1–M4).

### Dependency verification

Gradle checks the SHA-256 of every artifact, POM and Gradle module file it resolves for the app's build, including `buildSrc` and every plugin, against [`gradle/verification-metadata.xml`](gradle/verification-metadata.xml), in strict mode: on the command line, in Android Studio and in CI (spec `dependency-verification` M1). A missing or different checksum fails the build. `-sources.jar` and `-javadoc.jar` files are trusted without a checksum, because Android Studio's sync downloads them and they never reach the app (M2). The file has no PGP signatures, no other trust rule and no ignored key. Not verified: the Android SDK packages, the Gradle distribution (pinned by `distributionSha256Sum` in `gradle/wrapper/gradle-wrapper.properties`), and the Java toolchain.

The two test apps under `tools/test-apps/` are separate builds, to which the root file does not apply, so each has its own file, [`tools/test-apps/probe/gradle/verification-metadata.xml`](tools/test-apps/probe/gradle/verification-metadata.xml) and [`tools/test-apps/slots/gradle/verification-metadata.xml`](tools/test-apps/slots/gradle/verification-metadata.xml), with the app's rules: the same allowed head, only new entries, and aapt2 for Linux, macOS and Windows. Each test app has the root's settings check and strict mode, and the canary, the local script and `build-apk` cover its file as they cover the app's (spec `test-app-verification` M1). Below, "the three files" are the root file and these two.

The insecure test build has no dependency of its own: it resolves only artifacts the dev build also resolves, and it is in no task set of `docs/scripts/update-verification-metadata.sh`, in any mode. It is verified strictly against the checksums the existing task sets write, like every build. A dependency of its own would need the script's task sets extended first (spec `insecure-build` M15).

- **A missing checksum** looks like "Dependency verification failed for configuration '…'", naming each artifact, such as "gradle-9.5.3.jar (com.android.tools.build:gradle:9.5.3) from repository Google", and a report under `build/reports/dependency-verification/`. CI adds that report to the `reports` artifact of a run in the normal mode (see *CI: the modes of `build`* below). A failed strict run uploads nothing (spec `verification-in-build-apk` M6): its job log holds Gradle's failure message, which names each failing artifact.
- **Strict everywhere.** The root `settings.gradle.kts` reads the mode Gradle runs with and fails every build, including an Android Studio sync, unless it is strict: "Dependency verification must be strict (dependency-verification M1), but this build runs with --dependency-verification=lenient. …" This covers every way of setting the mode (`-F` or `--dependency-verification`, `org.gradle.dependency.verification` in a `gradle.properties` or as a system property in `GRADLE_OPTS` or `JAVA_OPTS`), so `lenient` and `off` are no way around a missing checksum; there is no lenient escape, also not locally (M21). `gradle.properties` states the default, `org.gradle.dependency.verification=strict`. The `settings.gradle.kts` and `gradle.properties` of each test app do the same (spec `test-app-verification` T1).
- **The canary.** On every run except in the write mode (spec `canary-not-in-write-mode`), the job `build` of `build-apk.yml` runs the step *Verification canary* (`.github/workflows/build-apk/verification-canary.sh`): it extracts the checked-out commit with `git archive` into a temporary folder, sets every SHA-256 of the Android Gradle plugin's jar in that copy's three files to zeros and runs `./gradlew --no-daemon help` there, once for the app's build and once with `-p tools/test-apps/‹app›` for each test app. The step passes only when each of the three builds fails with "Dependency verification failed" for `com.android.tools.build:gradle`, and names each build that does not; it never changes the checked-out tree (M21; spec `test-app-verification` T2).
- **Repositories.** `settings.gradle.kts` takes every group from one repository (M6): groups matching `androidx\..*` and `com\.android(\..*)?` only from Google Maven, which serves nothing else; in `pluginManagement` only, the two AboutLibraries plugin groups `com.mikepenz.aboutlibraries.plugin` and `com.mikepenz.aboutlibraries.plugin.android` only from the Gradle Plugin Portal, which serves nothing else; everything else from Maven Central. `buildSrc/settings.gradle.kts` takes `buildSrc`'s `kotlin("jvm")` plugin from Maven Central (M7). The filters name only groups in use: **a new group that exists only on Google Maven** (such as `com.google.android.material`) needs a line in both `google()` filters of the root `settings.gradle.kts` and of the `settings.gradle.kts` of `tools/test-apps/probe` and `tools/test-apps/slots` when it is added (M8, M20); otherwise Gradle does not find it.
- **Updating the files.** After changing a dependency, run `docs/scripts/update-verification-metadata.sh` (with the environment of `.kiro/steering/keltkey-build-env.md`), review the new checksums with `git diff` of the three files and commit them. The script runs Gradle key-less, with the build variables unset, five times for the app's build with `--refresh-dependencies --write-verification-metadata sha256` (so that it also records the BOM and parent POMs that only a build from an empty Gradle home reads): `prepareDebugKeystore`; `help assembleDev testDevDebugUnitTest lintDevDebug`; `LOGGING=off assembleDev`; `LOGGING=off assembleRelease bundleRelease` with placeholder release variables; and, when an aapt2 version lacks the jar of Linux, macOS or Windows, `resolveAapt2AllOs` from `docs/scripts/aapt2-all-os.init.gradle.kts`, so the file holds aapt2 for all three systems whatever system ran it (M3, M4, M13). Then it runs, with the same options, `-p tools/test-apps/‹app› assembleDebug` for each test app and, in the same way, `resolveAapt2AllOs` for that test app, each writing its own build's file (spec `test-app-verification` T1). It takes a few minutes, because it builds, tests and lints; a failing test or lint error fails it. A second run right after the first prints "… is unchanged." for each of the three files. `docs/scripts/update-verification-metadata.sh --verify` runs the same builds strictly, without writing a file, and fails on a missing or different checksum, as `build` does for a pull request with a build-system change; it keeps `APPLICATION_ID`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL`, `PR_NUMBER` and `PR_HEAD_SHA` for the dev builds, resolves the aapt2 jars of all three systems for every aapt2 version each build's file lists, and copies both dev APKs to `build/verification-metadata/apks/logging/` and `…/nolog/`. `--no-compare` is for CI: it writes the three files like the local run and leaves the comparison to its caller (spec `verification-in-build-apk` T4). Checksums made locally come from your Gradle cache; CI's build of the pull request downloads with an empty cache when the build files changed, so an artifact that differs from the repository's fails there.
- **Refusal rules (M5).** `docs/scripts/compare-verification-metadata.sh` decides, the same in the local script, in the job `build` of `build-apk.yml` and in its job *push verification metadata*. CI always runs the copy of the pull request's base commit, so a pull request cannot relax the check that checks it (spec `verification-in-build-apk` M15). It accepts only new entries with one SHA-256 and the origin "Generated by Gradle". It refuses a changed or removed checksum, Gradle's `also-trust` (which Gradle writes when an existing artifact now has another checksum), a new checksum with another origin, any line outside the format Gradle writes, and any difference in the **allowed head**, everything up to `<components>`: the header comment, the root element and the `<configuration>` with exactly the two trust rules above. Only the schema version in the root element may change. A trust rule, ignored keys or an `also-trust` that is already in the committed file is refused too, also when the regenerated file is byte for byte the same. The same rules apply to each of the three files. Locally, a refusal of any file restores all three previous files, keeps a refused one as `build/verification-metadata/refused.xml` (the app's) or `build/verification-metadata/refused-‹test app›.xml`, names every reason and exits 1. A pull request that removes an entry or changes the allowed head of any of the three files fails `build` in the comparison, and the strict runs do not run. A deliberate change of the head, for example because a new Gradle version writes it differently, is one reviewed pull request that changes the constant in `compare-verification-metadata.sh` and the head of the file together; verify it locally with `docs/scripts/update-verification-metadata.sh --verify`, and the maintainer merges it after review by bypassing the required check `build`, because the base's comparison still holds the old head (spec `verification-in-build-apk` M15). The files are append-only: entries the build no longer uses stay, a pull request that deletes a test app's file is refused, and CI has no pruning path (spec `verification-in-build-apk` M14; spec `test-app-verification` T2). A one-off manual cleanup is possible in the same way, as a reviewed commit verified locally and merged by the maintainer's bypass.
- **CI: the modes of `build`** (spec `verification-in-build-apk`). The job `build` of `build-apk.yml` decides in its step *Find build-system changes* (`.github/workflows/build-apk/build-system-change.sh mode`) how it builds. A **build-system change** is a change that can alter which external artifacts the build resolves, or how they are verified: a pull request has one when it changes `gradle/libs.versions.toml`, `gradle/verification-metadata.xml`, `gradle/wrapper/**`, any `*.gradle.kts`, `buildSrc/**`, `gradle.properties`, `docs/scripts/update-verification-metadata.sh`, `docs/scripts/compare-verification-metadata.sh` or `docs/scripts/aapt2-all-os.init.gradle.kts`, wherever these lie (M1). The step lists the files that the pull request's merge commit changes against the base commit; when that fails, it warns and counts a build-system change. **normal:** a push, a manual run and a pull request without a build-system change get the usual build, tests and lint; Gradle's strict mode checks the committed file, and nothing is regenerated (M3, M11, M12). After either of these two builds the step *List newer dependency versions* writes the newer dependency versions of lint's report to the job summary as a table and as notices (spec `build-warnings` M16). **strict:** an own or fork pull request with a build-system change first runs the base commit's comparison for each of the three files, with the base commit's file as OLD and the pull request's file as NEW; a test app's file the base commit lacks is compared against the allowed head with an empty `<components>`, so it may only add entries, and a file the pull request lacks is refused. The result is *refused* when one file is refused (which fails `build`), else *accepted* when one file adds entries, else *unchanged*; the log and the job summary list the lines of each file. Then `build` runs `docs/scripts/update-verification-metadata.sh --verify`, the five task sets and both test apps in strict mode, in place of the normal build (spec `test-app-verification` M1, T2); with `APPLICATION_ID` set it uploads both dev builds, which `sign` and `sign-nolog` sign and `combine` puts into `keltkey-dev-apks` (M4). Such a pull request must carry the updated file: CI does not offer a regenerated one, and a missing checksum fails the strict runs. **write:** a Dependabot pull request with a build-system change runs `docs/scripts/update-verification-metadata.sh --no-compare` key-less, then the same comparison with the written files as NEW; it uploads no APK and no `reports` (M5). *Unchanged* passes; *refused* fails `build` and pushes nothing; *accepted* uploads the three written files under their repository paths as the artifact `verification-metadata` and then fails `build` with "This Dependabot pull request lacks checksums in the verification metadata files. The job push verification metadata pushes the regenerated files to deps-verify/‹branch›; merge the pull request from that branch instead of this one …" (M13). The job summary lists the comparison's `added …` lines or its `refused: …` reasons. A refused comparison or a failed strict or write run fails `build` and uploads nothing (M6). *push verification metadata*, a job of `build-apk.yml`, runs only after an *accepted* write mode on a Dependabot pull request of this repository, also though `build` failed (spec `dependency-verification` M10; spec `verification-in-build-apk` M13). Its token can write contents and read actions and nothing else; it runs no code of the pull request, no Gradle and no action, only `git` and `gh` with the scripts of the pull request's base commit (`.github/workflows/build-apk/push-verification-metadata.sh` and the comparison). It validates the artifact as data (exactly the three files under their repository paths, each a regular file of at most 16 MiB, each an accepted or unchanged update against the same file of Dependabot's head commit, or, for a test app's file that commit lacks, against the allowed head with an empty `<components>`) and pushes them as one commit by `github-actions[bot]` to `deps-verify/‹Dependabot's branch›`, based on Dependabot's head commit, which replaces the three files (spec `test-app-verification` T2). It creates no pull request: its job summary links to "Open a pull request", and the maintainer opens it, so its CI runs as the maintainer's pull request in the strict mode, and its signing jobs get the dev key. Review the new checksums, wait for CI and merge; Dependabot then closes its own pull request (or close it by hand), and delete the deps-verify branch.
- **When Dependabot updates its branch**, the push job adds a commit to the deps-verify branch with the previous tip and Dependabot's new head commit as parents, so the push is a fast-forward and nothing is force-pushed (M11). A pull request already open from that branch then gets the commit, and GitHub holds its new runs until someone with write access selects *Approve workflows to run*, because the push was made with `GITHUB_TOKEN`. When `main`'s workflow files changed before Dependabot rebased, `GITHUB_TOKEN` cannot push that change as an update, so the job deletes the deps-verify branch and pushes it anew; deleting it closes a pull request opened from it, and the job summary says to open a new one. A deps-verify branch with a commit the job did not create is left unchanged and the job fails; update it with the script, or delete it so the next run recreates it. Do not push onto `dependabot/…` branches. If it happened, comment `@dependabot recreate` on the pull request: Dependabot rebuilds it and overwrites the edits; closing the pull request or deleting the branch would stop Dependabot from recreating it (spec `verification-in-build-apk` M16).
- **Rules on the GitHub side** (M10, M12, M15, M18):
  - The **Dependabot secrets** store (*Settings › Secrets and variables › Dependabot*) stays empty: a run Dependabot triggers gets only those secrets.
  - *Settings › Actions › General › Allow GitHub Actions to create and approve pull requests* stays off.
  - While the repository is private, under *Fork pull request workflows*, *Send write tokens to workflows from pull requests* and *Send secrets to workflows from pull requests* stay off. For a private repository GitHub would otherwise pass secrets to fork pull requests; for a public one these options do not exist.
  - No workflow accepts a ref, a SHA or a pull request number as input and checks it out. `workflow_dispatch` runs only on branches and tags of this repository, and the build checks out exactly the dispatched ref.
  - No `pull_request_target`, and no `workflow_run` that checks out pull request code.
  - **After the repository is public:** add a ruleset on `main` that requires one approval, with only the maintainer as bypass actor, so the workflow token can neither push to nor merge into `main`. Until it exists, the push job's token with `contents: write` could push to `main`; this is an accepted short-term risk (M12), limited to the base commit's scripts and the preinstalled `gh` and `git`. The job *update pinned lists* of `update-pinned-lists.yml` also has `contents: write` (with `issues: write`) until that ruleset exists, so its token could push to `main` too; this is accepted short-term (spec `pinned-list-updates` M10), limited to the scripts of the run's commit and the preinstalled `curl`, `git`, `gh` and `python3`.
  - When `main` gets required status checks, require the jobs `build` of `build-apk.yml` and `tests` of `tests.yml`: both report on every push and pull request, `tests` also when its test jobs are skipped, and adding a test does not change the rule (spec `verification-in-build-apk` M2).
  - A run the maintainer triggers on a Dependabot pull request (*Update branch*, a manual run on its branch, a re-run of such a run) gets the dev key in its signing jobs, which sign its build and upload the signed APK. This is accepted as a deliberate human action (M16). A run on a Dependabot pull request with a build-system change runs in the write mode and uploads no APK, whoever triggers it (spec `verification-in-build-apk` M5).

## Emulator

The emulator serves UI work and tests with the **insecure test build** (spec `insecure-build`). Everything that checks KeltKey's real key protection or attestation needs a real phone with the dev build (insecure-build M11).

1. Create an Android Virtual Device with a *Google Play* x86_64 system image of API 34 or newer: in Android Studio's *Device Manager*, or on the command line:

   ```sh
   sdkmanager "emulator" "platform-tools" "system-images;android-35;google_apis_playstore;x86_64"
   avdmanager create avd -n keltkey -k "system-images;android-35;google_apis_playstore;x86_64" -d pixel_7
   emulator -avd keltkey
   ```

2. In the emulator's *Settings › Security*, set a screen lock and enrol a fingerprint. Each time the enrolment, or later a biometric prompt, asks for a touch, run `adb -e emu finger touch 1`.
3. Build the insecure build and install it on the emulator:
   - **Key-less:** `./gradlew assembleInsecure` without `APPLICATION_ID`, then `adb -e install -r app/build/outputs/apk/insecure/‹app id›-logging.apk`; or in Android Studio choose the variant `insecure` under *Build Variants* and click *Run ▶*. On a new machine the first run only creates the default debug keystore and stops with "Created the default debug keystore. Run the build again; it now gets its app id from this key. (Or run ./gradlew prepareDebugKeystore first.)"; run it again (fork-ready-builds M11). The app is "Insecure KeltKey ‹khash7›", package `localhost.keltkey.k‹khash7›.insecure` (`adb shell pm list packages | grep keltkey`).
   - **Developer build:** with `APPLICATION_ID` set, `./gradlew assembleInsecure`, then `docs/scripts/sign-dev-apk.sh --insecure`, which signs `‹APPLICATION_ID›.dev.insecure-logging-unsigned.apk` with the dev key and checks the signer against `app/signing-certificates/‹APPLICATION_ID›.dev/certificates.txt`; then `adb -e install -r app/build/outputs/apk/insecure/‹APPLICATION_ID›.dev.insecure-logging.apk`. Or download the artifact `keltkey-dev-insecure-apk` of a manual run with *INSECURE* (see [Getting an APK without building](#getting-an-apk-without-building)).
4. Start it and dismiss the red notice *TEST VERSION without hardware key protection* with *Continue*; it shows again at every start of the app's process.
5. Turn "Insecure KeltKey" (or "Insecure KeltKey ‹khash7›") on under *Settings › Passwords, passkeys & accounts*.

**Dev and Play builds on the emulator** (insecure-build M1). They show only the TEE gate there, because the emulator's keys are software keys and KeltKey's start-up TEE test fails, and there is no way around it: no file, setting or build flag of theirs skips the gate. A key-less dev build (`./gradlew assembleDev` without `APPLICATION_ID`) still installs on an emulator, but stops at the TEE gate. The insecure build accepts the emulator's software keys, shows "Software" for them, and gives every passkey the all-zero AAGUID; a software passkey answers `none` to a site that asks for attestation. So it cannot check KeltKey's real key protection or attestation.

**Limitations** (verified 2026-11-24, fork-ready-builds M21):

- On Google Play x86_64 images of API 34, 35, 36 and 37, Android Keystore reports passkey and TOTP keys as `SOFTWARE`, with authentication not enforced by secure hardware. The dev and Play builds therefore refuse both: a new passkey fails with `error_software_key_refused` ("The passkey's key could only be stored outside the phone's StrongBox and TEE, so KeltKey rejected it."), a new TOTP code with `code_error_software`. The insecure build accepts what they refuse and records such keys as *Software*.
- There is no StrongBox: `FEATURE_STRONGBOX_KEYSTORE` is false and creating a StrongBox key fails.
- For the same reason as the software keys, KeltKey's start-up TEE test fails on these images, so the dev and Play builds show only the TEE gate there.
- The attestation chain has the security level *Software* and a root that real sites do not trust: "Android Keystore Software Attestation Root" on API 34, "Droid Unregistered Device CA" of Google Test LLC from API 35.

Every key-less build that packaged a dev or insecure APK (the task `packageDev` or `packageInsecure` ran) ends with this warning, directly before `BUILD SUCCESSFUL` (fork-ready-builds M12; insecure-build M22):

```
==============================================================================
==  WARNING: This APK is signed with a debug key of this build environment. ==
==  Use it for tests only, never with real accounts. The key can change,    ==
==  for example on another computer. Later builds then install as a new     ==
==  app, and this one can never be updated again; uninstalling it           ==
==  deletes all its passkeys and codes for good.                            ==
==============================================================================
```

A developer build (`APPLICATION_ID` set) that packaged an insecure APK ends with this warning instead:

```
==============================================================================
==  WARNING: This is the insecure test build. It accepts keys that the      ==
==  phone's hardware does not protect. Use it for tests only, never with    ==
==  real accounts.                                                          ==
==============================================================================
```

### Emulator checks on GitHub

The workflow *emulator-checks* (specs `emulator-checks`, `emulator-checks-split` and `emulator-checks-run-number`) runs 152 of the [device checks](TESTS.md#summary) on Android 14 (API 34) and Android 17 (API 37) emulators in GitHub Actions. It starts only by hand and uses no secret. The scripts are in [`.github/workflows/emulator-checks/`](.github/workflows/emulator-checks/): Python 3 with the standard library only, driving the emulator over `adb` and `uiautomator`, and Chrome over its DevTools socket.

**Starting it.** In the *Actions* tab, choose *emulator-checks* and *Run workflow*. Choose the branch whose workflow file and scripts should run, enter the number of a *build-apk* run as the run list shows it (`164` or `#164`), or leave the field empty for the newest suitable run on the chosen branch, and untick the groups and API levels that should not run; every box is ticked by default. Each ticked group runs on each ticked API level, all its parts with it: G1, G2, G4, G7 and G8 each as one job, G3 as G3a–G3c, G5 as G5a–G5e, G6 as G6a and G6b, and G9 as G9a and G9b, each part a job of its own with a part of the group's steps (spec `emulator-checks-split` M4–M7). Every job runs on its own emulator, all in parallel; G3 and G9 run only on API 37. With every box ticked that is 29 jobs. The job `plan` refuses the start and names the reason in its log when no group or no API level is ticked, when the number names no successful manual *build-apk* run with the five artifacts below ("build-apk run #‹n› …"), or, with the field empty, when the chosen branch has no such run ("No suitable build-apk run on branch ‹branch›"). Ticked boxes that give no job (only G3 or G9, with only API 34) are not refused: no emulator starts, and the report says that no job matched.

**The build-apk run it needs.** A successful manual run of *build-apk* of this repository with all four checkboxes ticked: *Also build the dev build without logging*, *INSECURE*, *Also build a release build signed with a throwaway key* and *Also build the test apps* (see [Getting an APK without building](#getting-an-apk-without-building)). The suite takes five artifacts from it: D, the dev build with logging (`keltkey-dev-logging-apk`); N, the dev build without logging (`keltkey-dev-nolog-apk`); R, the release build with a throwaway key (`keltkey-fakerelease-apk`); I, the insecure test build (`keltkey-dev-insecure-apk`); and the test apps (`keltkey-test-apps`), the probe's copies 1 to 3 and the slot occupier's copies 1 to 17 of [`tools/test-apps/`](tools/test-apps/README.md). A run without `keltkey-test-apps` is refused (spec `emulator-checks-split` M1, M2). A run whose artifacts have expired is refused. *cleanup-runs* keeps these runs unless asked to delete them too (see [Deleting old workflow runs](#deleting-old-workflow-runs)). A number may name a run on any branch; an empty field takes the newest such run on the branch the suite runs on, and never one of another branch (spec `emulator-checks-run-number` M1, M2). The report names the run's number, branch and commit, and warns that the build is older than the code under test when `app/`, `gradle/`, `build.gradle.kts`, `settings.gradle.kts` or `gradle.properties` differ between the run's commit and the suite's, a changed comment included (M3). The scripts find the app's elements by the texts of `strings.xml` of the branch they run on, so use a *build-apk* run with the same app code. The job `apks` builds nothing: it downloads the five artifacts and hands them to the emulator jobs. When it cannot download or unpack an artifact, it fails with an error that names the artifact, the *build-apk* run and the cause (spec `emulator-image-cache` M2).

**The groups** (the steps of each are in [design §3](.kiro/specs/emulator-checks/design.md#3-groups) of spec `emulator-checks`, their parts in [design §2](.kiro/specs/emulator-checks-split/design.md#2-parts-run-times-and-order) of spec `emulator-checks-split`):

| Group | Content | API levels |
|---|---|---|
| G1 | The gate builds D, N and R | 34, 37 |
| G2 | The first start of I and every gate up to a set-up app | 34, 37 |
| G3 | Passkeys on webauthn.io in Chrome | 37 |
| G4 | App checks with the probe and the slot occupier | 34, 37 |
| G5 | TOTP codes | 34, 37 |
| G6 | Settings and Info | 34, 37 |
| G7 | The clock (the date set in the Settings app) | 34, 37 |
| G8 | Broken entries after the screen lock is removed | 34, 37 |
| G9 | TalkBack's spoken text, read from its log | 37 |

Each job takes the emulator and its API level's system image only from GitHub's cache, under a key of the API level and the revisions that `sdkmanager` would install. Before any emulator job starts, the job `apks` looks up the entry of each API level of the run; when the cache does not hold it, `apks` downloads both packages with `sdkmanager`, saves them in the cache and checks that the entry is there. When the download or the save fails, `apks` fails and no emulator job starts. An emulator job whose entry is missing all the same (for example after a new revision came out during the run) fails at once and names the key; *Re-run all jobs* then fills the new entry (spec `emulator-image-cache` M1, M3, M4). An entry saved by a run on `main` serves the runs of every branch, one saved on another branch only that branch's runs; a new revision of either package gives a new entry. When the cache outgrows the repository's limit, GitHub removes the least recently used entries (M5). Each job boots a fresh Google Play x86_64 emulator of its API level, turns its Play Store off (so no app updates itself during the job), runs the shared setup that brings it to its group's start state (for example I installed and past its notice, a PIN and a fingerprint set, the Welcome page accepted, KeltKey turned on as passkey provider), then, for a later part that needs it, the part's own setup, which creates the state the group's earlier steps would have created (for example G3c's passkeys a to f, renamed and trashed as step 15 leaves them), then the job's steps in order, and at the end its own check 252: no log line of KeltKey holds an account name, issuer, secret or link the job used. A job has a time limit of 120 minutes; no job is expected to take more than about 35 minutes. The jobs are listed shortest first, by the expected minutes in `plan.py`'s parts table; GitHub runs 20 jobs at once and starts the waiting ones in no fixed order, so a full run with every box ticked takes about 55 minutes (spec `emulator-checks-split` M8, design §2 and §4). On API 34, the steps that need Chrome to offer KeltKey or need TalkBack are `not on this API`: API 34's Chrome 113 does not offer KeltKey, and API 34 has no TalkBack. Where a check expects *StrongBox* or *TEE*, the suite expects *Software*, the level of I's keys; where a check reads an attestation decision, the suite reads I's log line, because a software key always answers `none`. The test site is webauthn.io; when it does not answer, the setup goes on without its passkeys, and the steps that need them report `site unavailable`. G4 also uses example.com, example.org and github.com, and G7, G8 and G9 use example.com: Chrome only loads a light page of the site, and the scripts make the passkey call in Chrome themselves; they never sign in, submit a form or send a created passkey to the site (spec `emulator-checks` M26, M28).

**The results.** Each job's summary shows its own steps. The last job, `report`, runs also after failed, cancelled or refused jobs, and combines every job's results into its summary and the artifact `emulator-report` (`report.md` and `report.json`): the *build-apk* run with its number, branch and commit and the warning above, one line per job (for example *G5c API 34*) with its status and the number of steps per result, every step that did not pass with its checks and reason, and the feasibility points of design §5 the jobs checked. A job's status is *finished*, *setup failed* (with its reason and no step results), *did not finish* (it failed, was cancelled or timed out once its setup had begun; the steps it finished are shown, none when it stopped during the setup) or *no report* (the job failed or was cancelled before its setup began, for example while booting the emulator, or did not start). Each step has one of these results:

- `passed`;
- `known behaviour`: the step deviated only where the Android version behaves as its reason names, not the app;
- `failed`: the reason is the first observation that failed, or the error;
- `blocked`: an earlier step it depends on did not pass, and the reason names that step;
- `not feasible`: a feasibility point of design §5 failed, and the reason names it;
- `site unavailable`: webauthn.io or another test site did not answer;
- `not on this API`.

A job fails when its setup failed or a step failed or was blocked. Each job uploads the artifact `evidence-‹job›-api‹n›` (for example `evidence-G5c-api34`, `evidence-G1-api37`): its `report.json` and `report.md`, screenshots (black where KeltKey's screen is secure), UI dumps, logcat and the emulator's log. The suite does not change [`TESTS.md`](TESTS.md): the maintainer records the results there by hand from the report (spec `emulator-checks` M22).

## Dev and release builds

- Dev builds are a **separate app** from release builds. Their app id and name depend on `APPLICATION_ID` (specs `fork-ready-builds`, `post-build-signing`): with it, a dev build is the **developer build** `‹APPLICATION_ID›.dev`, labelled *KeltKey Dev* (upstream: `app.keltkey.dev`), which Gradle writes unsigned and a separate step signs (see *Local* and *CI* below); without it, a dev build is a **key-less build**, signed by Gradle with the default debug key, `localhost.keltkey.k‹khash7›`, labelled *KeltKey ‹khash7›*, and on a GitHub Actions pull request `localhost.keltkey.pr‹n›.k‹khash7›`, labelled *KeltKey PR #‹n›*. ‹khash7› is the key hash, the first 7 hex characters of the signing certificate's SHA-256, so builds from different keys install side by side. `adb` commands take the installed package name (`adb shell pm list packages | grep keltkey`). A dev build has its own keys and passkeys; treat them as throwaway test credentials. The **insecure test build** (`assembleInsecure`, spec `insecure-build`) is a third app: `‹APPLICATION_ID›.dev.insecure`, labelled *Insecure KeltKey*, for a developer build, and `localhost.keltkey[.pr‹n›].k‹khash7›.insecure`, labelled *Insecure KeltKey ‹khash7›* or *Insecure KeltKey PR #‹n›*, for a key-less one. Its launcher icon and its in-app KeltKey chip show the logo on a red disc. It is signed like the dev build: key-less by Gradle with the default debug key, or written unsigned with `APPLICATION_ID` and signed with the dev key by `docs/scripts/sign-dev-apk.sh --insecure` or CI's `sign-insecure` (M13, M14). It never compiles a certificate list, so it always shows the stub (M8). Release builds (`‹APPLICATION_ID›`, upstream `app.keltkey`) have no signing configuration; the job `sign` of `prepare-play-hsm.yml` signs the bundle (see [Release procedure (Google Play)](#release-procedure-google-play)). All builds keep the namespace `app.keltkey`.
- The app name `app_name` derives from the non-translatable `product_name` "KeltKey" in `values/strings.xml`: Gradle generates "KeltKey" for release builds, "KeltKey Dev" for the developer build, "KeltKey ‹khash7›" or "KeltKey PR #‹n›" for key-less builds, and the same names with "Insecure " in front for the insecure build ("Insecure KeltKey", "Insecure KeltKey ‹khash7›", "Insecure KeltKey PR #‹n›"). The texts say "KeltKey" in the dev build too, except the logo headings and the texts that quote what Android shows, such as *Save another way → KeltKey Dev* or *Additional services*.
- **Log messages (spec `release-without-logging`).** The build variable `LOGGING` (`on` or `off`) decides whether a build writes log messages, for dev and release builds alike; `BuildConfig.LOGGING` tells the app. Unset means on for dev builds; a release build fails without it (see *Release check* under [Developer and signed builds](#developer-and-signed-builds)), so a Play build never takes its logging from a default. Any other value fails every build ("LOGGING must be on or off."). At every app start the app also writes `Log.i("KeltKey", "Build with diagnostic messages (version for testing and troubleshooting)")` and keeps its result (the probe); the Info line reads "no messages" only when `LOGGING` is off and that call returned 0 or less, which it does in a build without logging because R8 removes it. The probe is a spot check; the code scan is the proof.
  - **Five builds.** The build type `dev` replaces AGP's `debug` build type (AGP's `debug` variant is disabled; the default debug key still signs key-less builds), and `assembleDev` builds both dev builds. The build type `insecure` (`assembleInsecure`) is the **insecure test build**: always debuggable, never minified and always with logging; `LOGGING=off` fails every task of it with "The insecure build always writes log messages; run it with LOGGING unset or on." (`checkInsecureLogging`). The **dev build with logging** (`LOGGING` unset or `on`) is debuggable and not minified. The **dev build without logging** (`LOGGING=off`) is built like a release without logging: not debuggable, because since AGP 8.4 R8 only shrinks a debuggable build and would leave every `Log` call, and minified with R8. `BuildConfig.DEBUG` follows the build: `true` only in the dev build with logging and the insecure build; where it is `false`, R8 removes the StrongBox self-test fault switch it guards.
  - **R8.** Release builds and the dev build without logging use R8 (`isMinifyEnabled`, `proguard-android-optimize.txt` and `app/proguard-rules.pro` with `-dontobfuscate`, so stack traces stay readable; with resource shrinking, `isShrinkResources`, which needs no keep file because every resource is referenced through `R`). A build without logging also applies `app/proguard-no-logging.pro`, which removes every `android.util.Log` call from KeltKey and its libraries.
  - **Languages in the Play bundle.** The bundle has no language splits (`bundle { language { enableSplit = false } }`), so every install has every language, including the German texts of the privacy policy and the en_US reference text of the acceptance. Measured with bundletool 1.18.3 on 2026-12-30 (`build-apks --mode=default`, `get-size total --dimensions=LANGUAGE`), the download size for one language (English) grew from 2,606 KB to 3,097 KB, by 491 KB, against a bundle of `main` that still had language splits and no resource shrinking (the new bundle shrinks resources, so the language splits alone cost more).
  - **Warnings fail the build** (spec `build-warnings`). Kotlin's `allWarningsAsErrors` and lint's `warningsAsErrors` are on, so a deprecation or a lint warning fails the build. `app/lint.xml` holds every exception with its reason: `Typos` is ignored for the Swiss German and Norwegian Bokmål strings, `UnusedTranslation` is off (the legacy folder codes `in` and `iw`), `VectorPath` is ignored for the three generated logo files, and `GradleDependency` and `NewerVersionAvailable` are informational, so a newer version is reported but does not fail the build; the one for `org.jetbrains.kotlin.plugin.compose` is ignored while Kotlin is held (see *Code scanning* below). The job `build` lists the other version findings in its summary and as notices at their lines in `gradle/libs.versions.toml` (step *List newer dependency versions*, `.github/workflows/build-apk/dependency-updates.py`, tested by the job `dependency-updates` of `tests.yml`); Dependabot proposes the updates. Two suppressions stay in the code with their reasons: the secret field of the text screen keeps its deprecated `OutlinedTextField`, and the eight `commit()` writes of `AppSettings` stay (`@SuppressLint("UseKtx")`) because their result is logged or returned.
  - **Code scan.** A build without logging then runs the code scan, `checkReleaseNoLogging` for `assembleRelease` and `bundleRelease`, `checkDevNoLogging` for `assembleDev`: it runs `dexdump -d` from the build-tools AGP uses over every `classes*.dex` of the APK (and of the release bundle) and fails, naming the class and method, on any call of `android.util.Log` other than `getStackTraceString` ("android.util.Log is still called in a release build without logging: ‹class›.‹method› (‹n› more). See release-without-logging M2.", or "… in a dev build without logging: …"; report in `app/build/reports/checkReleaseNoLogging.txt` or `checkDevNoLogging.txt`). A release build with `LOGGING=on` is a **diagnostic build**: it keeps its log calls and skips the scan.
  - **Native code.** R8 and the code scan cover only the dex code, not the native libraries in the APK. Checked on 2026-11-27 with the CI APK of `main` at 5c2c051 (CameraX 1.6.2), the builds without logging still write no messages, as the privacy policy says. Checked again on 2026-12-01 with the CI APK of `main` at aade9ac (CameraX 1.7.0), dev build without logging: the same three native libraries, no new one; only `libimage_processing_util_jni.so` contains log calls, the same three fixed error messages in `nativeWriteJpegToSurface`, which KeltKey never reaches, because it writes no JPEG to a surface. Check this again when a dependency adds a native library, or when the camera code adds `ImageCapture` or a camera effect.
    - `libandroidx.graphics.path.so` (Compose) and `libsurface_util_jni.so` (CameraX) do not link Android's log library.
    - `libimage_processing_util_jni.so` (CameraX `camera-core`) calls `__android_log_print` directly, with the tag `YuvToRgbJni` and three fixed messages that hold no data: "Failed to get ANativeWindow", "Failed to lock window." and "Failed to get JPEG bytes array pointer.". All three are in `nativeWriteJpegToSurface`, which CameraX calls only when it writes a JPEG photo (`ImageCapture`, also through a camera effect). KeltKey's scanner uses only `Preview` and `ImageAnalysis` in `YUV_420_888` without rotation and no `ImageCapture`, so this code never runs.
  - **Tests and lint** run only on the dev build with logging, as `testDevDebugUnitTest` and `lintDevDebug` (aliases of AGP's `testDevUnitTest` and `lintDev`, which Android Studio uses), and on the insecure build, as `testInsecureUnitTest` and `lintInsecure`. With `LOGGING=off` all of them fail before they run: "Unit tests and lint run only on the dev build with logging; run them with LOGGING unset or on.", for the insecure build "The insecure build always writes log messages; run it with LOGGING unset or on."
  - **Installing over each other.** Both dev builds have the same app id, signing key, name and `versionCode`, so `adb install -r` of one over the other keeps its passkeys, codes and data (check 298 in the [tests log](TESTS.md)). The insecure build has its own app id, so it never installs over another build and never shares data with one.

  | Build | Command | Logging | Debug build (DEBUG, debuggable) | R8 | Automated CI checks |
  |---|---|---|---|---|---|
  | Dev with logging | `assembleDev` | yes | true | no | configuration check (check-config.sh); unit tests (`testDevDebugUnitTest`); lint (`lintDevDebug`); signing and its certificate check (job `sign`) |
  | Dev without logging | `LOGGING=off assembleDev` | no | false | yes, with proguard-no-logging.pro | configuration check; `checkDevNoLogging` scan (part of the build); signing and its certificate check (job `sign-nolog`) |
  | Play without logging | `LOGGING=off RELEASE_VERSION_CODE=‹code› RELEASE_VERSION_NAME=‹name› assembleRelease` / `bundleRelease` | no | false | yes, with proguard-no-logging.pro | the workflow `prepare-play-hsm.yml` on `main`: `checkReleaseNoLogging`, the bundle check and the upload signature |
  | Play with logging | `LOGGING=on RELEASE_VERSION_CODE=‹code› RELEASE_VERSION_NAME=‹name› assembleRelease` / `bundleRelease` | yes | false | yes, without proguard-no-logging.pro | the workflow `prepare-play-hsm.yml` on `diagnostic/‹topic›`: the bundle check and the upload signature |
  | Insecure (test) | `assembleInsecure` | yes, always | true | no | on demand: the job `build-insecure` (unit tests, lint) and `sign-insecure` |

  The Info line "System log:" reads "no messages (normal version)" in the two builds without logging and "with diagnostic messages (version for testing and troubleshooting)" in the builds with logging.
  Android's own messages about the app (a start, the camera, a crash) are written in every build.
- Without `APPLICATION_ID`, dev builds are signed by Gradle with the default Android debug key of the machine and are key-less. So that builds from different machines and from CI can be installed over each other (`adb install -r` accepts only an APK signed with the same key) and show the policy, set `APPLICATION_ID` and create one dev key, kept **outside the repository** and backed up privately. Gradle never gets it; a separate step signs with it (post-build-signing M1):

  ```sh
  keytool -genkeypair -v -keystore keltkey-dev.jks -alias keltkey-dev -keyalg EC -groupname secp256r1 \
    -validity 10000 -storetype PKCS12                                              # for PKCS12 the key password is the store password
  keytool -list -v -keystore keltkey-dev.jks -alias keltkey-dev | grep 'SHA256:'   # line for certificates.txt
  base64 -w0 keltkey-dev.jks                                                       # Linux: value for the KELTKEY_DEV_KEYSTORE_BASE64 secret
  base64 < keltkey-dev.jks                                                         # macOS: the same value
  ```

  The secret must be one line. GNU `base64` on Linux wraps its output at 76 columns unless given `-w0`; macOS `base64` writes one line by default and has no `-w` option.

- **CI:** add four repository secrets, `KELTKEY_DEV_KEYSTORE_BASE64`, `KELTKEY_DEV_KEYSTORE_PASSWORD`, `KELTKEY_DEV_KEY_ALIAS` (`keltkey-dev`), `KELTKEY_DEV_KEY_PASSWORD`, and the repository variables `APPLICATION_ID`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL` (see [Developer and signed builds](#developer-and-signed-builds)). Only the signing jobs `sign`, `sign-nolog` and `sign-insecure` reference the secrets; the build jobs, `build-insecure` included, reference none, so Gradle never runs where the dev key is (post-build-signing M14, M15; insecure-build M14). GitHub's rules decide which run gets them (dependency-verification M15): a pull request run from a fork gets no secrets and no variables, also after approval and on a re-run, and a run Dependabot triggers gets only the Dependabot secrets, a store that stays empty. A run the maintainer triggers on a Dependabot pull request, such as after *Update branch*, gets them in its signing jobs (dependency-verification M16). `vars.APPLICATION_ID` decides whether a run builds the developer build. The workflow `build-apk.yml` has ten jobs:
  - `build` builds, tests and lints the dev build with logging on every push and pull request, in one of three modes (see *CI: the modes of `build`* under [Dependency verification](#dependency-verification)): normal; strict, for an own or fork pull request with a build-system change, which builds both dev builds; write, for a Dependabot pull request with a build-system change, which regenerates the metadata file and uploads no APK. A push, a manual run and a pull request run with `APPLICATION_ID` fail first at the step *Check the configuration* (`.github/workflows/build-apk/check-config.sh`) when `APPLICATION_ID`, `DEVELOPER_NAME` or `DEVELOPER_EMAIL` is missing: "Missing repository configuration: ‹names›. See FORKING.md." With `APPLICATION_ID`, `build` uploads the unsigned developer build as the internal artifact `keltkey-dev-logging-unsigned`, kept for one day; in the strict mode also `keltkey-dev-nolog-unsigned`. Without it (a fork's pull request), it creates the default debug keystore (`./gradlew prepareDebugKeystore`), builds key-less, tests and lints, uploads the reports and uploads no APK.
  - `build-nolog` runs in parallel on pushes to the stable branches, listed once in the workflow's `on.push.branches` (now only `main`), and on manual runs with *Also build the dev build without logging* ticked: it checks the configuration, builds the dev build without logging with its code scan and uploads `keltkey-dev-nolog-unsigned`.
  - `sign` and `sign-nolog` run after their build job when `APPLICATION_ID` is set: `sign` after `build` unless it ran in the write mode, `sign-nolog` after `build-nolog` or after a strict `build`. They check out nothing and run no Gradle and no cache. Each downloads the unsigned APK and runs the repository's own JavaScript action [`.github/actions/sign`](.github/actions/sign/action.yml) as `uses: $/.github/actions/sign`: GitHub takes it from the run's own commit without a checkout and runs it on the runner's Node.js 24, with Node's built-in modules only and no npm package (spec `sign-javascript-action`). The action reads both certificate lists of `APPLICATION_ID` at the run's commit through the GitHub API, decodes the keystore, checks that its certificate is on `‹APPLICATION_ID›.dev/certificates.txt` before signing, signs with `apksigner` of the runner's preinstalled build-tools 37.0.0 and checks the result (see *CI* under [Developer and signed builds](#developer-and-signed-builds)); the job then uploads `keltkey-dev-logging-apk` or `keltkey-dev-nolog-apk`. The action's post step removes the keystore, also after a failure. A pull request run without all four secrets skips signing with a notice; a push or manual run without them fails with "Missing repository secrets: ‹names›. See FORKING.md."
  - `build-insecure` and `sign-insecure` run only on a manual run with *INSECURE* ticked, never on a push or a pull request (spec `insecure-build` M10): `build-insecure` checks the configuration, builds, tests and lints the insecure developer build (`assembleInsecure testInsecureUnitTest lintInsecure`) without a secret and uploads `keltkey-dev-insecure-unsigned`; `sign-insecure` signs it as `sign` does, checks that its package is `‹APPLICATION_ID›.dev.insecure` and its signer on `‹APPLICATION_ID›.dev/certificates.txt`, and uploads `keltkey-dev-insecure-apk`.
  - `build-fakerelease` runs only on a manual run with *Also build a release build signed with a throwaway key* ticked, never on a push or a pull request, and references no secret (spec `build-apk-inputs` M1, T2–T4): it checks the configuration, builds the release APK with `APPLICATION_ID` set to `‹APPLICATION_ID›.fakerelease`, `LOGGING` `off` and the placeholder version `1` / `0.0.0` (`assembleRelease`, which runs `checkReleaseVariables` and `checkReleaseNoLogging`), and signs it with `.github/workflows/build-apk/sign-fakerelease.sh`. The script creates an RSA key with `keytool` under `$RUNNER_TEMP`, signs `app-release-unsigned.apk` with `apksigner` as `‹APPLICATION_ID›.fakerelease-nolog.apk` (Gradle's release APK is already aligned for 16 KB pages), checks it with `apksigner verify`, writes the certificate's SHA-256 to the job summary and deletes the key. The job uploads only the signed APK as `keltkey-fakerelease-apk`; `combine` does not take it.
  - `build-test-apps` runs only on a manual run with *Also build the test apps* ticked, never on a push or a pull request, and references no secret and no configuration variable (spec `build-test-apps` M1, T2, T3). `.github/workflows/build-apk/build-test-apps.sh` runs one Gradle call per copy, `./gradlew --no-daemon -p tools/test-apps/‹probe|slots› assembleDebug -Pcopy=‹n›`, for the probe's copies 1 to 3 and the slot occupier's copies 1 to 17, each in strict mode; it reads each APK's package and label with `aapt2 dump badging`, fails when they are not `app.keltkey.testapp.‹probe|slots›.copy‹n›` and *Probe ‹n›* or *Slots ‹n›*, and copies the APK to `test-apps/‹application id›.apk`. The job uploads the 20 APKs as `keltkey-test-apps`, with the default retention.
  - `combine` uploads both signed APKs as `keltkey-dev-apks` whenever both signing jobs succeeded: on pushes to the stable branches, manual runs with *Also build the dev build without logging* ticked and strict pull request runs. It downloads `keltkey-dev-logging-apk` and `keltkey-dev-nolog-apk` by name, so the insecure APK never joins them.
  - *push verification metadata* pushes the regenerated metadata file of a Dependabot pull request to `deps-verify/‹Dependabot's branch›` (see [Dependency verification](#dependency-verification)).

  The workflow `prepare-play-hsm.yml` (specs `prepare-play`, `cloud-hsm-signing`, `drop-run-base`, `certificate-by-state`, `release-text-hashes`) builds the release bundle for Google Play. The maintainer starts it by hand on `main` or `diagnostic/‹topic›`, in four jobs: `version` computes the version from the run number, `build` builds the unsigned bundle and checks it, `sign` signs it with the upload key in Google Cloud HSM, through Workload Identity Federation and without a secret, in the environment `play-signing`, and `release-link` writes the link that creates the GitHub release into the run's summary, with a release text that names the bundle's and the upload certificate's SHA-256; no job can write to the repository. When the repository variable `PLAY_UPLOAD_HSM_CERTIFICATE` is empty or does not hold the HSM key's upload certificate, `sign` creates that certificate instead and the run fails (see [Release procedure (Google Play)](#release-procedure-google-play) and [Signing with the Cloud HSM key](#signing-with-the-cloud-hsm-key)). The workflow `check-play-signing.yml` (specs `check-play-signing`, `play-signing-organisation`, `check-organisation-reads`) runs by hand on `main` and weekly, and checks the Google Cloud setup of the Play upload signing and the organisation's policies, without static credentials in GitHub secrets and without a right to sign or change anything; its two secrets hold only addresses (the alert address and the reviewer's token creators), for `tofu plan` (see [Checking the Google Cloud setup](#checking-the-google-cloud-setup)). The workflow `signing-certificates.yml` checks the proof of possession of a pull request that changes `app/signing-certificates/` (see [Developer and signed builds](#developer-and-signed-builds)). The workflow `tests.yml` runs the tests of the repository's scripts and actions, each in its own job and only when its files changed (specs `ci-test-workflow`, `workflow-script-folders` and `verification-in-build-apk`). Its job `changes` checks out the full history, lists the files that the pull request or the push changed with `git diff`, and decides with `.github/workflows/tests/changes.sh` which test jobs run: `sign-action` runs `node --test .github/actions/sign/sign.test.mjs` when `.github/actions/sign/` changed; `sign-helper` runs `docs/scripts/sign-dev-apk-test.sh` when `docs/scripts/sign-dev-apk.sh`, its test or `docs/scripts/sdk-tools.sh` changed; `signing-proof` runs `python3 .github/workflows/signing-certificates/check-signing-proof-test.py` when `.github/workflows/signing-certificates/` changed, and reads its own fixed test list `test-public-suffix-list.dat` from that folder instead of the bundled Public Suffix List; `pinned-lists` runs `.github/workflows/update-pinned-lists/update-pinned-lists-test.sh` when `.github/workflows/update-pinned-lists/` changed; `metadata-comparison` runs `docs/scripts/verification-metadata-test.sh` when `docs/scripts/compare-verification-metadata.sh` or that test changed; `metadata-push` runs `.github/workflows/build-apk/push-verification-metadata-test.sh` when the push script, that test or the comparison changed; `verification-canary` runs `.github/workflows/build-apk/verification-canary-test.sh` when `.github/workflows/build-apk/verification-canary.sh` or that test changed; `build-system-change` runs `.github/workflows/build-apk/build-system-change-test.sh` when `.github/workflows/build-apk/build-system-change.sh`, that test or the comparison changed; `play-hsm-version` runs `python3 .github/workflows/prepare-play-hsm/version-test.py` when `.github/workflows/prepare-play-hsm/version.py` or that test changed; `play-hsm-bundle-check` runs `.github/workflows/prepare-play-hsm/check-bundle-test.sh` when `.github/workflows/prepare-play-hsm/check-bundle.sh` or that test changed; `sign-bundle-hsm` runs `type -P jarsigner keytool tar` and `node --test .github/actions/sign-bundle-hsm/sign-bundle-hsm.test.mjs` when `.github/actions/sign-bundle-hsm/` changed, and so checks that the tools of the job `sign` of `prepare-play-hsm.yml` are on the runner image; `play-signing-infra` sets up OpenTofu 1.13.13 with `opentofu/setup-opentofu` and runs `tofu fmt -check -recursive`, `tofu init -backend=false -lockfile=readonly -input=false` and `tofu validate` in `infra/play-signing/` when that folder changed, so a lock file that does not match the configuration fails it; `check-play-signing` runs `python3 .github/workflows/check-play-signing/check-test.py` when `.github/workflows/check-play-signing/`, `.github/workflows/check-play-signing.yml` or `infra/play-signing/main.tf` changed, and so compares the conditions that the check expects with the ones in `main.tf`. Every test runs when `tests.yml` or `.github/workflows/tests/` changed, on a manual run, and whenever the changed files cannot be listed. The job `tests` fails when a test job failed or was cancelled; it and the job `build` of `build-apk.yml` are the checks to require. Locally the same commands run the tests (`node --test` with Node.js 22 or later). A script that only one workflow uses lies in a folder named after that workflow, such as `.github/workflows/build-apk/`, with its test next to it; local scripts that CI also runs stay in `docs/scripts/`. The job `reviewed-versions` of `tests.yml` (spec `reviewed-versions`) fails when `gradle/libs.versions.toml` names another version of okhttp or CameraX than the one reviewed: a new okhttp is checked for non-standard cryptography, a new CameraX by repeating the *Native code* check under [Dev and release builds](#dev-and-release-builds); then the version in the job is updated in the same pull request (for a Dependabot update, in its `deps-verify/…` pull request).

  Caching and the Gradle daemon: `build` and `build-nolog` set up Gradle with `gradle/actions/setup-gradle` and `cache-provider: basic`, the action's open-source cache, which saves and restores `~/.gradle/caches` and `~/.gradle/wrapper` in the GitHub Actions cache. The cache key is a hash of the build files, so a change to them, such as to `libs.versions.toml`, starts with an empty cache. The action's default provider, `enhanced`, loads the closed-source library `gradle-actions-caching`, which is licensed under the Gradle Technologies Terms of Use and forbids reverse engineering. No build job has a secret, and code that cannot be checked does not run in CI. Wrapper validation stays on; the dependency graph and build scans stay off, as by default. Every `./gradlew` call in both jobs runs with `--no-daemon`: Gradle forks a single-use daemon, which stops at the end of the build, so no Gradle process is left running when the later steps run. The signing jobs use no cache.

  Code scanning: the workflow `codeql.yml` runs GitHub's CodeQL (`github/codeql-action`, pinned like every action; with `tools: linked`, the CodeQL version is the bundle of the pinned commit) on pushes to `main`, on every pull request, every Wednesday at 04:17 UTC and on manual runs, and uploads three analyses to *Security › Code scanning*: `/language:actions` (the workflows and `.github/actions/sign`), `/language:python` (the Python scripts), both without a build, and `/language:java-kotlin`. For that one, the job *Analyze (java-kotlin)* sets up Java, the Android SDK and Gradle as `build` does, starts CodeQL's tracing and runs the key-less dev build with logging, `./gradlew --no-daemon prepareDebugKeystore` and then `./gradlew --no-daemon assembleDev`, without unit tests and lint; CodeQL extracts the Kotlin and Java files that build compiles, `buildSrc` included; so it analyses `src/hardwareOnly/` and not `src/insecure/`, the insecure build's own source set. The build runs with strict dependency verification like every other build: the workflow sets no verification option, and the check in `settings.gradle.kts` fails any other mode. This is why the repository uses this workflow (GitHub's *advanced setup*) instead of the default setup: the default setup's autobuild runs Gradle with `-Dorg.gradle.dependency.verification=off`, which `settings.gradle.kts` refuses. The default setup (*Settings › Code security › Code scanning › CodeQL analysis*) stays off; while it is on, GitHub refuses this workflow's uploads. The jobs have `contents: read` and `security-events: write` and no secret or variable. They are not required checks; a Dependabot Gradle pull request without checksums fails *Analyze (java-kotlin)* like `build`. Alerts are triaged in *Security › Code scanning*; the tool status page there shows how many Kotlin files each run scanned (spec `codeql-advanced`). CodeQL supports Kotlin only up to a version its bundle lists, so `.github/dependabot.yml` holds Kotlin below 2.5.0 (an `ignore` rule for `org.jetbrains.kotlin.plugin.compose`, whose version is the catalog's `kotlin`). Every Monday the workflow `codeql-kotlin-hold.yml` checks whether the bundle of the pinned codeql-action commit supports the held version and then opens one issue saying to remove the rule, which also removes the `NewerVersionAvailable` entry for that plugin from `app/lint.xml`; the workflow stays and does nothing without a rule (spec `codeql-kotlin-hold`). The pin it checks is the one in `codeql.yml` at run time, so a merged Dependabot update of codeql-action counts from the next run on.
- **Local:** Gradle never gets the dev key (post-build-signing M1). With `APPLICATION_ID` set, `./gradlew assembleDev` writes the unsigned developer build. Sign it with `docs/scripts/sign-dev-apk.sh`: it takes the APK that the last `assembleDev` wrote, signs it with `apksigner`, checks that its one signer is on `app/signing-certificates/‹APPLICATION_ID›.dev/certificates.txt` and deletes the signed file otherwise, and writes `‹APPLICATION_ID›.dev-logging.apk` or `-nolog.apk`; with `--phone` it then installs it with `adb -d install -r`. With `--insecure` it takes the APK of the last `assembleInsecure` instead, `‹APPLICATION_ID›.dev.insecure-logging-unsigned.apk`, and checks its signer against the dev build's list `‹APPLICATION_ID›.dev/certificates.txt` (`--insecure --phone` also installs it). `docs/scripts/sign-dev-apk.sh ‹file›-unsigned.apk` signs a named file; a file `‹APPLICATION_ID›.dev.insecure-logging-unsigned.apk` is checked against the `.dev` list too. The helper reads only `KELTKEY_DEV_KEYSTORE_FILE` (path to the `.jks`) and `KELTKEY_DEV_KEY_ALIAS` (`keltkey-dev`), from the environment or else from `.env`. Type the passphrase at the helper's prompt (apksigner asks for it), or pipe it through standard input; never store it in `.env` or the shell environment. Signing needs the SDK's build-tools 37.0.0 (`sdkmanager "build-tools;37.0.0"`, or Studio's SDK Manager); key-less builds do not. With an invalid `APPLICATION_ID`, or without the folder `app/signing-certificates/‹APPLICATION_ID›.dev/`, every task that compiles, tests, lints or packages the dev build or the insecure build fails at `checkDevVariables`. Without `APPLICATION_ID`, the build is key-less.

## Security model

- Each passkey is a new **EC P-256 (ES256)** key, kept in StrongBox or in the TEE. Keys in software are refused, in every build but the insecure test build. KeltKey tries StrongBox unless the *Passkeys* state in *Hardware capabilities* is *Not supported*, and self-tests every new passkey by verifying its first signature in software. When the StrongBox key cannot be created or fails its self-test, KeltKey deletes it and creates the key in the TEE within the same registration; if the StrongBox key failed only after your confirmation, a second prompt says that StrongBox failed and asks you to confirm again for the TEE key; a failure affects only that registration, not later passkeys. A failing TEE key is deleted and the registration refused.
- **TEE gate (spec `tee-hardware-gate`).** At every start, until it has passed once, the background probe tests the TEE for all four key kinds (passkeys and codes with SHA-1, SHA-256 and SHA-512), with test keys that need no confirmation and are deleted afterwards. A key passes only when Android reports it in secure hardware and it works. Each success is stored per phone, excluded from backup and device transfer, and stays across Android updates and *Retest*; once all four have passed, the test never runs again. A failure is never stored: it shows the TEE gate instead of the whole app and makes the passkey provider refuse requests until the process ends, and the next start tests again. Every build except the insecure test build runs the test and shows the gate when it fails, with no way around it: no file, setting or intent skips it (spec `insecure-build` M1). The gate is not a security barrier but an early notice: it tells the owner of a phone with a broken TEE at once that KeltKey cannot work there, instead of letting every passkey and code fail later. What protects the keys is the refusal of software keys at every key creation. The manifest requires `android.hardware.hardware_keystore` (a Keystore backed by a TEE), so Google Play shows KeltKey only to phones that declare one; this hides some phones that launched before Android 12 and were upgraded to Android 14. Android does not check this at a sideload install, so the gate stays.
- **The insecure test build (spec `insecure-build`)** is a separate build type for emulators and phones with a broken TEE. Its software-key path, the `BuildSecurity` in `app/src/insecure/`, is compiled into no other build; the dev and release builds compile the hardware-only one in `app/src/hardwareOnly/`, and a variant with both or neither does not compile. At every start of its process it first shows a red full-screen notice, *TEST VERSION without hardware key protection*, until *Continue*; then it never shows the TEE gate and accepts a key that Keystore puts into software, recording it as *Software* and logging a warning. Every passkey it creates has the all-zero AAGUID. Its software keys never get an `android-key` attestation, because KeltKey refuses an attestation chain at the *Software* level and answers `none`. It has its own app id and always shows the stub.
- Every use needs user verification (strong biometric or screen lock), enforced by the StrongBox or TEE.
- Credentials are **device-bound**: backup flags are always BE=0, BS=0. Nothing is synced or backed up; app backup and device transfer are disabled.
- Attestation: `none` by default. When a site asks for attestation (`indirect`, `direct` or `enterprise`), KeltKey answers with `android-key`: the Android Keystore certificate chain proves that the key is kept in the phone's StrongBox or TEE and cannot be exported. It does not prove that KeltKey is a FIDO-certified authenticator. If the phone cannot attest the key, KeltKey answers `none` and the registration still works. KeltKey includes `android-key` in its answer when a WebAuthn client's request carries no attestation preference. For a QR-code registration, the relaying service forwards the statement to the computer's browser: a site that asked for attestation receives it, and for a site that asked for `none` the computer's browser drops it. KeltKey cannot tell which of the two happened.
- The setting **Send attestation when a site asks for it** on the Settings tab is off by default (network-on-request M11). When it is off, KeltKey answers `none` for every request and tags every new passkey *none*.
- The passkey list shows an attestation tag per passkey, recording what that registration returned:
  - *android-key* — an `android-key` statement was returned to an app on the phone, which passes it on to the site unchanged;
  - *none* — `none` was returned (not requested, a fallback, or the setting was off);
  - *android-key (handed to the browser)* — an `android-key` statement was created and handed to the caller that is acting as the WebAuthn client: a browser on the phone, or, for a QR-code registration, the relaying service, which does forward it to the computer's browser. Whether the site receives it depends on what the site asked for: a site that asked for attestation gets it, a site that asked for `none` does not, because the browser strips the statement. KeltKey cannot see that preference on the QR-code path, so it cannot know which of the two happened for a given registration.
- Attestation privacy: no device identifiers (serial, IMEI, model ID attestation) are ever included. A site that asks for attestation still learns from the certificate chain: the attestation key's issuer chain, the security level (StrongBox or TEE), the OS version and patch levels, the verified-boot state, and the attesting app (`app.keltkey` or `.dev`, its version and signing-certificate digest). With factory-provisioned attestation keys the chain identifies a batch of at least 100,000 devices. With Remote Key Provisioning (RKP), the default on phones that launched with Android 13 or later such as the Pixel 7, the attestation key is unique to your phone and is rotated every few days to weeks. Until it rotates, sites that ask for attestation can tell that several passkeys come from the same phone, even across sites. Sites that ask for `none` receive none of this. When a browser's request carries no preference, KeltKey hands the attestation to that browser, as described above. Turning off *Send attestation when a site asks for it* on the Settings tab stops all attestation, but it cannot retract attestation that was already sent.
- AAGUID: `a3b129e7-c506-4636-93af-f263c305f1dd` (fixed); the insecure test build uses `00000000-0000-0000-0000-000000000000` instead. It is not yet listed in the public passkey provider registry (see the [roadmap](ROADMAP.md)).
- Browsers are trusted only if they are on a pinned copy of Google's privileged-browser list. A caller that sets a web origin is a browser, and it is trusted only if its package and signing certificate are on that list; any app can set an origin, because `CREDENTIAL_MANAGER_SET_ORIGIN` is a normal permission. In the query phase a browser not on the list gets no entry, exactly as for a site without a passkey, answered before KeltKey looks at the site's passkeys; afterwards, only if KeltKey holds a passkey the request could use, KeltKey posts a notification with the text of the untrusted-browser error, one per request, on the channel of the app notifications, without a button (global-addresses-and-unlisted-origins M7, M8). A native app is checked against the site's list of allowed apps (Digital Asset Links) **when it uses or creates a passkey** (spec `app-check-on-use`): right after the biometric confirmation KeltKey downloads the site's current `assetlinks.json` and signs only if it names the app's package and signing-certificate SHA-256; on create a refusal deletes the generated key, and the exclusion check (`excludeCredentials`) runs only after the app check passed, so an app the site does not name never learns whether one of its credential ids exists. While the download runs, the transparent activity shows *Downloading the list of allowed apps from ‹site›…* with **Cancel**; there is no overall time limit, *Cancel* or back cancels the download, and nothing is signed or created afterwards. A download failure refuses the request with the error for a list that cannot be downloaded (retry later). In the query phase KeltKey lists a site's passkeys to a native app only when the site's **cached** list names its package and signing certificate; otherwise it returns nothing, exactly as for a site without a passkey, answers before it looks at the site's passkeys, and only if it holds one the request could use adds the site to that app's pending list, shown as one notification per app with the number of sites; its *Check* lists the sites and *Download* downloads their lists. The list is cached per site with no expiry, replaced on every use and on *Check*, so a list that no longer names an app removes it and a second app of the same site passes once the list is stored; a reinstall resets it. The download uses the same fixed, generic User-Agent as the site icons and no cookies, follows the same proxy and address rule, with the same automatic resends, as the site icons (see *Site icons*) and no redirect, and is capped at 256 KiB; a site whose name resolves to an address the address rule refuses (see *Site icons*) gets the error for a list that cannot be downloaded, and so does a site for which KeltKey cannot determine the network's NAT64 prefixes. Four facts follow from this: **an app without `CallingAppInfo` cannot use KeltKey** (no entry, no notification); **an app without a passkey for the site falls back to its other sign-in** (KeltKey offers it nothing); **creating a passkey in an app also checks the app**; and **`assetlinks.json` comes from the rpId host, which may differ from the app's backend**. The use-time check relies on KeltKey's entries setting neither `isAutoSelectAllowed` nor the single-tap biometric flow (`BiometricPromptData`), so the selection activity always runs; if that changes, the check must be re-evaluated. If the downloaded list does not name the app, the error names its package name and the site; if the list cannot be downloaded, the error names the site. In the selection phase, a browser not on the allowlist (which names each browser by package name and signing certificate), a browser's website outside the passkey's site and an app with several signers each get their own error, naming the browser or app by package name or the website and the site; several signers are refused because no standard defines which signer's hash goes into the `android:apk-key-hash` origin. The former per-(site, app) permission with its question and the Settings section *App checks* are gone (app-check-on-use M1, M2, M4, M6, M8, M9, M10; network-on-request M13, M14).
- **Public suffixes.** An rpId that is a public suffix, an entry of the ICANN or private section of a pinned copy of the [Public Suffix List](https://publicsuffix.org/) such as `co.uk` or `github.io`, may be used only by a website whose host is that suffix itself, as WebAuthn allows (`https://github.io` with `github.io`). A website below it (`https://evil.github.io` with `github.io`) gets the error for a website outside the passkey's site, and an app gets the error for an invalid request. KeltKey offers no entry in the passkey sheet for such a request.
- **Site icons.** KeltKey downloads a site's icon only on the user's request (network-on-request): never after a registration. A **tap on the site icon** on a passkey's detail screen asks *Confirm download*, naming the site, while *Confirm before downloading a site icon* (Settings, *Site icons*, on by default) is on: *Download* downloads this icon, and with *Skip this confirmation on future icon taps* ticked also turns the setting off; with the setting off, the tap downloads at once. After passkeys were created, a Snackbar *New passkeys without a site icon* when KeltKey next resumes, and the row *Passkeys without a site icon* in the expanded Settings section *Site icons*, open with *Show* the list *Missing site icons*: one checkbox per site of the passkeys without an icon (not in the trash, key present), all ticked, *All* above them; *Download (n)* downloads the icons of the ticked sites, *Cancel* nothing. Each download is a single HTTPS fetch: first `https://<site>/favicon.ico`, then an icon linked from the site's start page, then `/favicon.ico` of the parent domain (`accounts.example.com` → `example.com`). Every address KeltKey opens for an icon or for a code's `image` picture, including each redirect, must be `https` on port 443 with a host name, not an IP address. The connection for each address, and for each redirect, follows the system's proxy setting for that address (Wi-Fi proxy, PAC, VPN, work profile). **Without a proxy**, KeltKey looks the name up once and refuses it if any of its addresses is refused by the address rule (global-addresses-and-unlisted-origins M1–M4, nat64-network-prefix M1): every block that the IANA IPv4 and IPv6 Special-Purpose Address Registries (as last updated on 2025-10-09) mark as not globally reachable, for example private (RFC 1918, `fc00::/7`), loopback, unspecified, link-local, CGNAT (`100.64.0.0/10`), `0.0.0.0/8`, documentation, benchmarking (`198.18.0.0/15`), reserved (`240.0.0.0/4`, with broadcast) and `192.0.0.0/24` except its two anycast addresses `192.0.0.9` and `192.0.0.10`, and also multicast and site-local (`fec0::/10`). An IPv6 address that embeds an IPv4 address at a fixed position (IPv4-mapped, IPv4-compatible, NAT64 `64:ff9b::/96`, 6to4 `2002::/16`) is decided by that IPv4 address; the whole NAT64 local-use prefix `64:ff9b:1::/48` is refused, because the position of the IPv4 address inside it is not fixed; a Teredo address (`2001::/32`) is refused when its server or its client address is refused. KeltKey also recognises the network's own NAT64 prefixes, of any RFC 6052 length (/32, /40, /48, /56, /64 or /96): the prefix Android reports for the active network, and the prefixes that the network's DNS shows in its answer to KeltKey's query for the AAAA records of `ipv4only.arpa` (RFC 7050). An address inside such a prefix is refused when the IPv4 address it embeds at the RFC 6052 position for that length is refused. KeltKey checks at every lookup of a name, a redirect's included: first the rule above and the prefix Android reports, and only when they allow the name, the `ipv4only.arpa` query. When KeltKey cannot determine the prefixes, for example without an active network, or when the `ipv4only.arpa` query gets neither AAAA records nor an empty answer within 5 seconds (name not found, server failure, no answer), it makes no connection and the download fails. On a network whose DNS server, for example a home router's, does not answer that query, every download without a proxy therefore fails. KeltKey then connects only to the addresses it checked, trying IPv4 and IPv6 in parallel. On a network whose DNS64 uses a prefix inside `64:ff9b:1::/48`, icons, code pictures and app checks therefore fail for every site that has no IPv6 address of its own. A NAT64 prefix that Android does not report and that the `ipv4only.arpa` answer does not show is not recognised. **With an HTTP or SOCKS proxy**, KeltKey neither looks up nor checks the name, and makes no `ipv4only.arpa` query: the proxy receives the host name, and resolving it and protecting internal hosts are the proxy's job. The proxy's own address is not checked. In both cases the connection uses HTTP/1.1 with the platform's TLS versions and cipher suites, and the certificate is checked against the host name. A refused address counts as a failed download. This contacts the site, and any redirect or icon host it names, from the phone, so those hosts learn the phone's IP address and the time. The request carries a fixed, generic User-Agent and no cookies. No third-party favicon service is used. OkHttp resends the same request by itself in three cases. It resends once after a `408` response unless it carries a `Retry-After` above 0, and once after a `503` with `Retry-After: 0`. After a connection failure it can recover from, such as a kept-alive connection the server has closed, it resends on a new connection, even if the request may already have reached the server. It does not resend after a certificate or protocol error, a timeout once the request was sent, or a cancel. A resend goes to the same URL under the same proxy and address rule, and it stays within the download's time limit. KeltKey itself does not retry. If the download fails, the passkey simply shows the KeltKey icon, and a refresh that fails keeps the icon the passkey already has. Icons appear only in KeltKey's own list, not in the system passkey sheet.
- **Site icons for TOTP codes.** A TOTP code's domain alone downloads nothing (network-on-request M7). Its icon is downloaded from that domain by a tap on the icon on its management screen, under the same confirmation rule as a passkey's, by the *Download the icon from …* tick of the *Edit domain* dialog (unticked each time it opens; its button then reads *Download*), or by the ticks of the dialog *Code saved*; the same hosts learn the phone's IP address and the time. Without a domain nothing is fetched.
- **TOTP secrets.** A TOTP secret exists in KeltKey only as bytes in memory, from decoding until a key passed KeltKey's self-test (for an export, until you confirmed the import and its keys are imported; every QR code of a multi-part export is held until then), and is then zeroed; it is also zeroed when the code or the export is abandoned; it is never stored, logged or put on the clipboard. Each code is computed by StrongBox or the TEE after a fingerprint, face or screen-lock confirmation, with the same key settings as passkeys. TOTP keys are not device-bound like passkeys: the site keeps the secret too, and a typed or imported secret was known elsewhere before (the *Typed* and *Imported* origins show this). A scanned secret leaves traces KeltKey cannot wipe: the camera system reuses its frame buffers without wiping them, and the QR decoder's internal copies and the decoded text stay in memory until garbage collection. Codes depend on the phone's clock; a clock that is off by more than the site allows produces rejected codes.
- **Camera permission.** KeltKey asks for the camera only on the camera screen for adding a TOTP code, never at start or for passkeys; typing a code works without it. QR codes are decoded with ZXing inside KeltKey's own process, without network access and without Google Play services.
- **Network state permission.** KeltKey declares `ACCESS_NETWORK_STATE`, which Android grants at install without asking, only to read the NAT64 prefix Android reports for the active network when it checks a name for a download without a proxy (see *Site icons*). KeltKey stores and logs neither the prefix nor any other network information.
- **Pictures and links.** KeltKey is a share target for pictures and opens `otpauth://` and `otpauth-migration://` links, so any app or web page can hand it a picture or a link; the Welcome gate, KeltKey's checks of the QR code's content and your confirmation are the barriers. A single code is never saved without the check screen, and an export never without the import screen, which lists the names of its codes, and one confirmation for the whole export. Check those names: an app or a page can hand KeltKey an export whose secrets it knows. Such entries give it access to no account, and you delete them like any other entry. A picture keeps the secret until you delete it, together with any copy your gallery app synced elsewhere; KeltKey cannot delete it. A link's secret travels as text through Android and stays wherever the link came from, for example in the browser's history. The decoded text of a picture or a link stays in memory until garbage collection, as a camera scan's does.
- **Clipboard limits.** A copied code is marked as sensitive, which only tells Android and keyboards how to show the clip. KeltKey clears its own clip, recognised by a marker, one period after the code expired, or as soon as you show another code; anything else on the clipboard is left alone. Android lets KeltKey check the clipboard only while its window has focus, so a code copied just before you leave KeltKey stays until you return to KeltKey or until Android's own clear, one hour after the copy or the last paste. A keyboard's clipboard history may keep its own copy, which KeltKey cannot remove. Clearing the clip is a convenience, not a protection: wherever Android allows it, KeltKey keeps the clipboard free of expired numbers. What protects a copied code is its expiry, and a code is copied only when you tap it a second time, never when it is shown. This is by design. Screenshots and the recents thumbnail are blocked while a code is shown and while the text screen for typing a secret key is open.
- Every key, of a passkey and of a TOTP code, is created with `setUserAuthenticationParameters(0, AUTH_BIOMETRIC_STRONG | AUTH_DEVICE_CREDENTIAL)` and `setInvalidatedByBiometricEnrollment(false)`. So adding a fingerprint and changing the PIN, pattern or password keep every key. Removing the screen lock deletes each key's Keystore entry; KeltKey shows such a passkey as *Broken* and keeps it out of the system passkey sheet by a query-phase `containsAlias` check.
- Passkeys work for apps and websites on this phone, and on a computer through the QR-code sign-in that Android provides (hybrid / caBLE, handled by Android and Google Play services). KeltKey does not act as a Bluetooth HID or NFC security key, and this is not planned.
- KeltKey handles passkeys and TOTP codes only. It runs as an *Additional service* next to the user's password manager, which stays the *Preferred service* (see the [research on coexistence with password managers](docs/research/android-credential-provider.md)). KeltKey will not store passwords: passwords must be exportable to be useful, and KeltKey's keys deliberately are not.

## Developer and signed builds

The app's privacy policy names its developer, and the app shows the policy only in a build signed with a certificate listed for its app id (specs `signed-build-policy`, `fork-ready-builds`). The policy's *Developer* section reads "KeltKey is open source, so anyone can change it and build their own version." and then "This version is developed by ‹name›. Contact: ‹e-mail›". Every other build shows a short notice instead, the **stub**, in three paragraphs:

1. "KeltKey is open source, so anyone can change it and build their own version."
2. "KeltKey shows its privacy policy only in versions signed by a developer it recognizes. This version is not, so please ask whoever gave it to you for their privacy policy."
3. "If you built it yourself: check that the privacy policy matches your code and adjust it if needed, set your developer details, then add your signing certificate to app/signing-certificates. See FORKING.md."

The stub names nobody and holds no link. How to start a fork that shows its own policy is in [FORKING.md](FORKING.md).

- **Developer variables.** The build reads `DEVELOPER_NAME` and `DEVELOPER_EMAIL` and puts them into the policy's developer sentence, as plain text. They are not validated: outer whitespace is trimmed, a blank value counts as unset, and any other value is injected as given. Every build other than a release build injects missing ones as empty and logs one line naming them. A dev build signed with a listed key and built without them shows the policy with an empty developer sentence. Local example:

  ```sh
  DEVELOPER_NAME='Jane Doe' DEVELOPER_EMAIL=jane@example.org ./gradlew assembleDev
  ```

- **`APPLICATION_ID`** is the app id, a build variable without a default (upstream sets `app.keltkey`). It must have two or more segments, each starting with a letter, with only letters, digits and `_`, and must not start with `localhost.`, which belongs to key-less builds. It chooses the developer build: with it, dev builds are `‹APPLICATION_ID›.dev` and unsigned, and an invalid value fails every dev build at `checkDevVariables` ("APPLICATION_ID ‹value› is not an app id: …"); without it, dev builds are key-less. A release build fails without it.
- **Release check.** A release build (`assembleRelease`, `bundleRelease`) fails at the task `checkReleaseVariables` unless `APPLICATION_ID` is set and valid, the folder `app/signing-certificates/‹APPLICATION_ID›/` exists, `DEVELOPER_NAME`, `DEVELOPER_EMAIL` and `LOGGING` are set, and `RELEASE_VERSION_CODE` and `RELEASE_VERSION_NAME` are set and valid. `RELEASE_VERSION_CODE` is a whole number from 1 to 2100000000 without leading zeros; `RELEASE_VERSION_NAME` has 1 to 50 letters, digits, `.`, `_` and `-` and starts with a letter or digit. The message names every missing or invalid one: "A release build needs APPLICATION_ID, DEVELOPER_NAME, DEVELOPER_EMAIL, LOGGING, RELEASE_VERSION_CODE and RELEASE_VERSION_NAME. Not set: ‹names›. … See TECHNICAL.md, Developer and signed builds." An invalid version adds "RELEASE_VERSION_CODE ‹value› is not a versionCode: a whole number from 1 to 2100000000, without leading zeros." or "RELEASE_VERSION_NAME ‹value› is not a version name: 1 to 50 letters, digits, ., _ and -, starting with a letter or digit." A missing folder adds "APPLICATION_ID is ‹id›, but app/signing-certificates/‹id›/ does not exist. Create it with certificates.txt (see FORKING.md)." Set `LOGGING` on the command line, not in `.env`, so a dev setting there never turns a release into one with logging. The workflow `prepare-play-hsm.yml` sets the version from the run number; locally set `RELEASE_VERSION_CODE` and `RELEASE_VERSION_NAME` on the command line, like `LOGGING`. Dev builds keep `versionCode` 2 and `versionName` 0.1.0.
- **In GitHub,** create the repository variables `APPLICATION_ID`, `DEVELOPER_NAME` and `DEVELOPER_EMAIL` under *Settings › Secrets and variables › Actions › Variables*. They are configuration variables, not secrets. Pushes and manual runs require them, and so does a pull request run with `APPLICATION_ID`; a fork's pull request gets no variables and builds key-less, uploading no APK. The four keystore secrets reach only the signing jobs (see [Dev and release builds](#dev-and-release-builds)).
- **Certificate lists.** One list per effective app id: `app/signing-certificates/‹APPLICATION_ID›.dev/certificates.txt` lists the certificates whose developer builds (`‹APPLICATION_ID›.dev`) show the policy, `app/signing-certificates/‹APPLICATION_ID›/certificates.txt` those of release builds (`‹APPLICATION_ID›`). Upstream's are `app/signing-certificates/app.keltkey.dev/certificates.txt`, holding only the dev keystore's certificate, and `app/signing-certificates/app.keltkey/certificates.txt`, for only the Play app signing certificates (see [Release procedure (Google Play)](#release-procedure-google-play)). A build compiles in only the list of its own effective app id, so a fork's folders have no effect on upstream's builds. One SHA-256 fingerprint per line in Play Console format (32 uppercase hex bytes separated by colons, `AB:CD:…`); lines starting with `#` are comments. A list may be empty, holding only comments: the build then compiles in an empty set and shows the stub, and for a developer build the signing steps refuse every key, naming its fingerprint. Every folder is checked in every build: a file directly in `app/signing-certificates/` (entries whose name starts with `.`, such as `.DS_Store`, are skipped), a folder not named after a valid app id, a folder without `certificates.txt` or with another file, a line in another format, a fingerprint twice in one file, or a fingerprint on both `‹X›/certificates.txt` and `‹X›.dev/certificates.txt` fails the build. A fingerprint may be in several folders otherwise. A listed certificate always comes from a keystore you create and back up, never from the default debug key; the upload key must be an RSA key, so the EC dev key above cannot be it; an RSA upload key may be on a list, but a separate upload key is recommended (see [Release procedure (Google Play)](#release-procedure-google-play)). A change to a folder needs the proof of possession (below).
- **Build kinds.** `APPLICATION_ID` decides what a dev build is. The insecure build has the same kinds, with `.insecure` appended to the app id and "Insecure " before the name, and never compiles a list:
  - **Key-less**, without `APPLICATION_ID`: Gradle signs it with the default debug key. It has no certificate list, so it always shows the stub, and its app id and name carry the key hash ‹khash7› (see [Dev and release builds](#dev-and-release-builds)). `BuildConfig.SIGNING_KEY_ID` holds ‹khash7›. A key-less build that packaged an APK ends with the key-less warning shown under [Emulator](#emulator).
  - **Developer**, with `APPLICATION_ID`: Gradle writes `‹APPLICATION_ID›.dev`, *KeltKey Dev*, unsigned, as `‹APPLICATION_ID›.dev-logging-unsigned.apk` or `-nolog-unsigned.apk`, with the list of `‹APPLICATION_ID›.dev/` compiled in. Android installs it only once it is signed. The signing steps, `docs/scripts/sign-dev-apk.sh` locally and the jobs `sign` and `sign-nolog` in CI, sign it only with a key on that list. They refuse an unlisted key, or any key while the list is empty, and name its fingerprint: "‹app id› is signed with ‹AA:BB:…›, which is not on app/signing-certificates/‹app id›/certificates.txt." (the helper, which deletes its signed output) or "‹app id› would be signed with ‹AA:BB:…›, which is not on app/signing-certificates/‹app id›/certificates.txt; add the fingerprint there (with its proof) or use the right key." (CI, before signing). Gradle has no unlisted build kind, because it never sees the key.
  - **First run.** A key-less build on a machine without `debug.keystore` runs only AGP's signing validation, which creates the keystore, and stops within seconds without an APK: "Created the default debug keystore. Run the build again; it now gets its app id from this key. (Or run ./gradlew prepareDebugKeystore first.)" The task `prepareDebugKeystore` creates the keystore the same way and succeeds. Gradle never creates or writes a keystore itself.
- **At run time** the app asks Android whether it is signed with a listed certificate (`PackageManager.hasSigningCertificate`, which also accepts earlier certificates after a key rotation), once per process, and logs the result as `PolicyAccess: policy (matched … of …)` or `PolicyAccess: stub (…)` under the tag `KeltKey`. The developer variables never decide between policy and stub. The app never refuses to run because of its signer; only the signing steps check the signer (post-build-signing M8).
- **CI** checks its configuration first (step *Check the configuration*, `.github/workflows/build-apk/check-config.sh`): on pushes and manual runs, and on pull request runs with `APPLICATION_ID`, the run fails when one of `APPLICATION_ID`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL` is missing, naming them and never a value. The signing job `sign`, `sign-nolog` for the build without logging, and `sign-insecure` for the insecure build on a manual run with *INSECURE*, then signs the developer build with the action `.github/actions/sign` and checks it: the APK's package is `‹APPLICATION_ID›.dev` (`‹APPLICATION_ID›.dev.insecure` for `sign-insecure`); the keystore's certificate is on `app/signing-certificates/‹APPLICATION_ID›.dev/certificates.txt` before anything is signed; the signed APK has exactly one signer, the keystore's, with exactly one signer DN; input and output are aligned for 16 KB pages. The job prints the certificate in Play Console format to the job log ("Signing certificate SHA-256 (Play Console format): ‹fingerprint›", readable with `gh run view --log`) and writes the job summary, also when a check fails. The summary's first row is the certificate's CN (Common Name), such as `app.keltkey.dev`; the other rows say whether the APK was signed, whether the certificate is on the dev list, the size of the release list and whether both developer variables are set. A failed check stops the job before the upload; an empty release list gives a notice, and missing developer variables give a warning. A fork's pull request builds key-less, signed by Gradle with the runner's default debug key, and gets no signing job and no signing check.
- **Reading a fingerprint locally:** `apksigner verify --print-certs app/build/outputs/apk/dev/‹application id›-logging.apk` (from the SDK's `build-tools`; it prints lowercase hex without colons) or `keytool -list -v -keystore keltkey-dev.jks -alias keltkey-dev` (the `SHA256:` line, already in Play Console format).
- **Build line.** The Info page's *KeltKey* tab shows "Build: …" in the block *Version* above *Legal*: `<owner>/<repo>@<7-character commit>` for a push or a manual run, `<owner>/<repo>#<number> (<7-character head commit>)` for a pull request, and "local" for a build outside GitHub Actions. A build that shows the stub adds the key hash of the certificate that signed it: "Build: local, key 2a56d07", on a pull request "Build: ‹owner›/‹repo›#‹n› (‹chash7›), key ‹khash7›" (fork-ready-builds M13, post-build-signing M9). That is every key-less build, and a developer or release build signed with a key not on its list. A build that shows the policy names no key.

| Build | Signing | App id | Name | Privacy policy section | Warning |
|---|---|---|---|---|---|
| local, no `APPLICATION_ID` | default debug key, by Gradle | `localhost.keltkey.k‹khash7›` | KeltKey ‹khash7› | stub | yes |
| fork pull request in CI, or a Dependabot one whose run gets no `vars` | the runner's default debug key, by Gradle | `localhost.keltkey.pr‹n›.k‹khash7›` | KeltKey PR #‹n› | stub (APK not uploaded) | yes |
| `APPLICATION_ID` set: Gradle's output (local; CI's `build`; a Dependabot pull request whose run gets `vars` stops here) | none: `…-unsigned.apk`, not installable | `‹APPLICATION_ID›.dev` | KeltKey Dev | — | no |
| the same, signed by `docs/scripts/sign-dev-apk.sh` or CI's `sign` / `sign-nolog` with a key on `‹APPLICATION_ID›.dev/certificates.txt` | that key | `‹APPLICATION_ID›.dev` | KeltKey Dev | policy | no |
| the same, key not on that list (also: the list is empty) | — | — | — | not signed: the signing step refuses and names the fingerprint | — |
| local, no `APPLICATION_ID`, `assembleInsecure` | default debug key, by Gradle | `localhost.keltkey.k‹khash7›.insecure` | Insecure KeltKey ‹khash7› | stub | yes |
| `APPLICATION_ID` set, `assembleInsecure`: Gradle's output (local; CI's `build-insecure`) | none: `…-unsigned.apk`, not installable | `‹APPLICATION_ID›.dev.insecure` | Insecure KeltKey | — | yes: the insecure warning (see [Emulator](#emulator)) |
| the same, signed by `docs/scripts/sign-dev-apk.sh --insecure` or CI's `sign-insecure` with a key on `‹APPLICATION_ID›.dev/certificates.txt` | that key | `‹APPLICATION_ID›.dev.insecure` | Insecure KeltKey | stub | yes: the insecure warning, at its Gradle build |
| `APPLICATION_ID` invalid, or `app/signing-certificates/‹APPLICATION_ID›.dev/` missing | — | — | — | no dev build | — |
| release | upload key, the HSM key, by the job `sign` of `prepare-play-hsm.yml` (`jarsigner`) | `‹APPLICATION_ID›` | KeltKey | per `‹APPLICATION_ID›/certificates.txt` | no |
| release without `APPLICATION_ID`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL`, `LOGGING`, `RELEASE_VERSION_CODE` or `RELEASE_VERSION_NAME`, or without the folder `‹APPLICATION_ID›/` | — | — | — | no build | — |
| first key-less run without `debug.keystore` | — | — | — | no build; the keystore now exists | — |

Whose name the policy shows follows from the developer variables, not from the key: a build signed with an own, listed certificate shows whatever `DEVELOPER_NAME` it was built with. A foreign build with its own certificate added and the maintainer's name is therefore possible; it is a deliberate act, documented by the changed list and their signature.

**Proof of possession** (spec `post-build-signing`). A pull request that adds, changes or deletes a folder in `app/signing-certificates/` runs the job *proof of possession* of the workflow `signing-certificates.yml`, read-only and without secrets. The proof is about app ids: does the owner of an app id control the DNS domain that app id names? For each changed folder the check takes the base app id (the folder name without a final `.dev`), writes its labels in reverse order with every `_` as `-`, and takes the registrable domain of that name by the bundled Public Suffix List (`app.keltkey` → `keltkey.app`, `io.github.jane.keltkey` → `jane.github.io`, `com.my_site.keltkey` → `my-site.com`). It reads the DNS TXT record `_keltkey-signing.‹domain›` and, only when that name has no TXT record, `https://‹domain›/.well-known/keltkey-signing.txt`, without following a redirect. Each entry is `‹full app id›=‹fingerprint›`, one per TXT string or per line of the file, several allowed; `‹full app id›=-` says that the app id has no certificates, and an empty or deleted folder needs it. The folder's resulting `certificates.txt` must equal the published fingerprints of its full app id as a set; otherwise the check fails, naming the folder, the domain and the source. The check runs only at pull request time: owners may remove the record after the merge, and nothing checks it again. It is not a security boundary, because a pull request runs its own version of the workflow; the maintainer's review is. [FORKING.md](FORKING.md), step 6, says how to publish a proof.

### What developer builds are for

A developer build is a tool for review. It lets a developer install and test a branch before it is approved, so building and signing every branch is part of the review process. A developer build is not trusted, is no proof that its code was reviewed, and is not for users.

- It must be signed with this repository's dev key, so that a developer's phone accepts only builds from this repository.
- The run a developer downloads it from must show its commit. GitHub shows the commit of every run. The APK's file name and the *Build* line on the Info page are no proof of it.
- It is tested when it is downloaded and has no value later. To test a branch again, run the workflow again: it builds the APK anew. Deleting runs, their logs or their artifacts therefore loses nothing.
- A developer installation should not hold user payload: no real passkeys and no TOTP secrets of real accounts.

## Release procedure (Google Play)

The workflow `prepare-play-hsm.yml` (specs `prepare-play`, `cloud-hsm-signing`, `drop-run-base`,
`certificate-by-state`, `release-text-hashes`) builds the bundle for Google Play, signs it with the upload key in Google Cloud HSM (see [Signing with the Cloud HSM key](#signing-with-the-cloud-hsm-key))
and gives a link to create the GitHub release. You start it by hand under *Actions › prepare-play-hsm › Run workflow*,
on `main` (a **release**, `LOGGING=off`) or on a branch `diagnostic/‹topic›` (a **diagnostic build**, `LOGGING=on`). It
has no input, and a run on any other branch fails. The repository variable `PLAY_UPLOAD_HSM_CERTIFICATE` must hold the
upload certificate of the HSM key; otherwise the run creates that certificate and fails (see [Signing with the Cloud HSM
key](#signing-with-the-cloud-hsm-key)). It never runs on a push, a pull request or a schedule. The branch decides the kind, the run counter the version:

| Branch | Kind | `versionName` | Tag |
|---|---|---|---|
| `main` | release | `‹date›.‹n›` | `v‹date›.‹n›` |
| `diagnostic/‹topic›` (no `/` in the topic) | diagnostic build | `‹date›.‹n›-diagnostic` | `diagnostic-‹date›.‹n›` |

- `versionCode` = `PLAY_VERSION_CODE_OFFSET` + the run number, for both kinds. It never uses the run offset.
- n = the run number − `VERSION_RUN_OFFSET`, written without leading zeros.
- ‹date› is `YYYY.MM.DD`, the date of the run's creation in UTC.

With `PLAY_VERSION_CODE_OFFSET` 10000 and `VERSION_RUN_OFFSET` unset (upstream's values), run #15 on `main` on
2026-12-28 gives `versionCode` 10015, `versionName` `2026.12.28.15` and tag `v2026.12.28.15`; run #16 on
`diagnostic/camera` the same day gives 10016, `2026.12.28.16-diagnostic` and `diagnostic-2026.12.28.16`. With
`VERSION_RUN_OFFSET` 712, run #713 on `main` on 2027-01-02 gives `versionCode` 10713 and
`2027.01.02.1`; run #712 would have n 0 and fails.

The two repository variables are not in the code, so a fork never receives upstream's values:

- **`PLAY_VERSION_CODE_OFFSET`** is specific to Google Play. Upstream's is 10000, the `versionCode` of `v0.1.0`. Never
  lower it: Play refuses a `versionCode` it has seen.
- **`VERSION_RUN_OFFSET`** restarts n. Set it to the last run number to start n at 1 again, for example once a year;
  never set it to the next run number or above.

An unset variable counts as 0, without a warning. A value that is set must be decimal digits only (`0`, `10000`, `007`);
`-1`, `+5`, `1.5`, `1e3`, a value with a space or anything else fails the run. The run also fails when the `versionCode`
is 0 or below, or above Play's limit 2100000000, and when n is 0 or below.

The run fails before the build when the tag of the computed name already exists. No job can write to the repository:
the release carries no bundle and references the source code only, and the signed bundle is the run's artifact, kept
for 30 days. Once published, the release's tag stays on its commit, because release immutability is on (step 5 of
[One-time setup](#one-time-setup)).

**Assumption: bundles reach Play in run order.** A bundle that reaches Play only after a bundle of a later run has a
lower `versionCode` than it, and testers who installed the later one do not get it: Play gives each user the highest
`versionCode` of their tracks.

The run has four jobs; `version`, `build` and `release-link` run only when `PLAY_UPLOAD_HSM_CERTIFICATE` is set. `version` computes the version, checks that the tag is free and shows the result in its
summary. `build` builds the bundle with `./gradlew --no-daemon bundleRelease`, unsigned, with `APPLICATION_ID`,
`DEVELOPER_NAME` and `DEVELOPER_EMAIL` from the repository variables, `LOGGING` and the version from `version`, and
without the Gradle cache. It checks that the bundle carries that app id and version. `sign` signs it with the upload
key. It runs in the environment `play-signing`, only for a run on `main` or `diagnostic/*` and only after the
maintainer approves it. It checks out nothing and runs no Gradle. It holds no secret: the action
`.github/actions/sign-bundle-hsm` signs with `jarsigner` of the runner's JDK through Google's PKCS #11 library, and the
key stays in Cloud HSM. It checks that the bundle has exactly one signer, the upload certificate. Its summary shows the
version and the upload certificate's SHA-256, and the post steps remove the library and the credentials file. The result is the artifact
`keltkey-play-‹versionName›` with `‹APPLICATION_ID›-‹versionName›.aab`, kept for 30 days, which you upload to Google
Play by hand. `release-link` has no permission and runs no repository code: it checks that the artifact holds exactly
one bundle and computes its SHA-256. It writes into the run's summary the link *Create the release ‹tag›*, whose release
text names the run, the branch, the commit, the version, the bundle's SHA-256 and the upload certificate's SHA-256
that `sign` signed with, and a table with the run, the commit, the `versionName`, the `versionCode`, the bundle's file
name, its SHA-256 and the upload certificate's SHA-256 (Play Console format). The workflow uploads nothing to Google
Play and creates no release.

Tracks: diagnostic builds go only to a testing track of their own with their own tester list, never to production
(release-without-logging M4, M5b). The closed test before production (12 testers, 14 days) uses releases, and its
testers are never on the diagnostic track, because a user on several tracks gets the highest `versionCode`
(release-without-logging M5c).

### One-time setup

The maintainers are the team `keltkey-maintainers` of the organisation. It is the code owner (`.github/CODEOWNERS`),
the required reviewer of the environment `play-signing` and the only bypass of the rulesets `release tags` and
`diagnostic branches`, so a change of maintainers is a change of the team's members only. Create it under the
organisation's *Teams › New team*: *Visible* (`CODEOWNERS` ignores a secret team), with only the maintainers as
members, and give it the role *Write* on this repository (`CODEOWNERS` ignores a team without write access). Never add
the coding agent's account to it. The bypasses name the team, not the role *Repository admin*, so an account that
holds the admin role, for example for a read-only check of the settings, can still not create or move release tags
or diagnostic branches.

1. **Create the environment `play-signing`** under *Settings › Environments › New environment*:
   - *Required reviewers*: on, with the team `keltkey-maintainers`. Leave *Prevent self-review* off, or you cannot
     approve your own runs.
     Turn *Allow administrators to bypass configured protection rules* off, so every run waits for the approval.
   - *Deployment branches and tags*: *Selected branches and tags*; add the rules *Branch* `main` and *Branch*
     `diagnostic/*`, and no tag rule. Then only a run on `main` or on a branch `diagnostic/‹topic›` can use the
     environment and obtain the credentials of the upload key.
   - The environment holds no secret and no variable: the settings of the upload key are repository variables (see
     [Signing with the Cloud HSM key](#signing-with-the-cloud-hsm-key)).
2. **Create a tag ruleset** under *Settings › Rules › Rulesets › New ruleset › New tag ruleset*: name `release tags`,
   *Enforcement status* *Active*; *Bypass list*: the team `keltkey-maintainers`, *Always allow*; *Target tags*:
   *Include by pattern* `v*` and `diagnostic-*`; rules *Restrict creations*, *Restrict updates* and *Restrict
   deletions*. Then only the maintainers can create, move or delete these tags, also through a GitHub release that
   creates its tag, so only a maintainer can publish a release from the link of a run.
3. **Protect the diagnostic branches.** Create a branch ruleset under *Settings › Rules › Rulesets › New ruleset ›
   New branch ruleset*: name `diagnostic branches`, *Enforcement status* *Active*; *Bypass list* as in step 2;
   *Target branches*: *Include by pattern* `diagnostic/*`; rules *Restrict creations* and *Restrict deletions*. Then
   add *Include by pattern* `diagnostic/*` to the targets of the ruleset that requires the code owner's approval on
   `main` (`approval`). So only the maintainers can create or delete a `diagnostic/*` branch, and every change to
   it needs an approved pull request, as on `main`.
4. **Check the repository variables** `APPLICATION_ID` (`app.keltkey`), `DEVELOPER_NAME` and `DEVELOPER_EMAIL` (see
   [Developer and signed builds](#developer-and-signed-builds)), and set `PLAY_VERSION_CODE_OFFSET` (upstream: 10000; a
   new app id may leave it unset) and, if you want n to start again, `VERSION_RUN_OFFSET`. Both are described at the top
   of this section. The upload key's settings follow in *Signing with the Cloud HSM key*.
5. **Turn on release immutability** under *Settings › General › Releases*, before the first release. The tag of a
   published release cannot be moved or deleted. Upstream's releases `v0.0.1` and `v0.1.0` are mutable.

**Before each release:** check that the pinned lists are current: the last run of the workflow *update-pinned-lists*
is green and no branch `list-update/pinned-lists` waits. Otherwise merge its pull request first (see [Updating the
privileged-browser list](#updating-the-privileged-browser-list)).

### Each release or diagnostic build

1. For a release, `main`'s `build` is green. For a diagnostic build, create the branch `diagnostic/‹topic›` from
   `main`, or, for a diagnostic build of an older release, from the tag of a release whose commit contains
   `.github/workflows/prepare-play-hsm.yml`, and bring the diagnostic changes in by pull requests that you approve. A
   run uses `prepare-play-hsm.yml`, `version.py` and the action from the tip of its branch, so the branch must contain
   that file: GitHub lists a branch without it under *Run workflow* but refuses to start the run. Other releases, such
   as `v0.0.1` and `v0.1.0`, give no diagnostic build.
2. *Actions › prepare-play-hsm › Run workflow*, choose the branch, *Run workflow*.
3. The summary of `version` shows the `versionCode`, the `versionName` and the tag. When `build` has passed, the run
   waits at `sign`. Approve only a run that you started yourself: anyone with the role *Write* can start a run, and the
   run's page names who did. *Review deployments*, tick `play-signing`, *Approve and deploy*. Approve within a day: the
   unsigned bundle is kept for one day; after that, start a new run.
4. When `release-link` has passed, open the link *Create the release ‹tag›* in the run's summary. The form opens with the
   tag, the target (the run's commit), the title and a short text filled in: the run, the branch, the commit, the version, the bundle's SHA-256 and the upload certificate's SHA-256. Check that the form shows the tag as new,
   then choose *Publish release* without changing a field. This creates the tag at the run's commit. Check that the
   published release shows the run's commit, as in the summary's table. For a diagnostic build the form has *Set as a
   pre-release* ticked: a diagnostic release is marked as a pre-release only so that it is never *Latest*, and it is
   not a pre-release in the usual sense (a build before a release). Leave it ticked.
5. Download the artifact `keltkey-play-‹versionName›` from the same run and unzip it. Check that `sha256sum` of the bundle
   equals the bundle's SHA-256 in the release text, and that the upload certificate's SHA-256 in the release text equals
   the *Upload key certificate* in Play Console. Then, in Play Console, on the track: *Create new release*, upload
   `‹APPLICATION_ID›-‹versionName›.aab`, and roll it out as the track needs. Play Console then shows the same SHA-256
   for the bundle's original file (German: *Originaldatei*) as the release text. A release goes to internal testing, the
   closed test and production; a diagnostic build only to its own testing track. Publish a diagnostic build's release
   before deleting its branch.

### When a run fails

Offer only new runs, never a re-run: a re-run keeps the run number and computes the same version, and once the release
is published the tag check refuses it. A run fails when the release build fails (`build-apk.yml` builds release
bundles only on pull requests that change the build system, so R8 or `checkReleaseNoLogging` can fail here first),
when a variable is missing or wrong, when the approval is rejected or not given, when GitHub or a
download fails, or in `version`: a wrong branch, a variable that is not digits only, a `versionCode` or n out of
range, or a tag that already exists.

- **Every failure of `version` builds nothing.** Fix the cause (the branch, `PLAY_VERSION_CODE_OFFSET`,
  `VERSION_RUN_OFFSET`) and start a new run.
- **Setup and transient failures, a rejected or late approval, a failing `release-link`:** start a new run. A failed
  run's number is never reused, so the numbers have gaps; Play needs only that each upload's `versionCode` is new and,
  for an update, higher.
- **A link that is not wanted** (a wrong commit, a trial): leave it unused, and never upload its bundle. An unused link
  creates nothing.
- **Never delete a published release.** With release immutability its tag stays on its commit.
- **A bundle needed again after its artifact or run is gone:** a new run of the same commit, with new version numbers.
  For a release this works only while `main`'s tip is still that commit. A release's exact bundle cannot be rebuilt
  once `main` has moved on: build the next release from `main`. A branch `diagnostic/‹topic›` at the old commit
  (step 1) gives a diagnostic build only.

### The first upload

For a new app id, such as a fork's, no app signing key exists yet in Play Console. Do the one-time setup of [Signing
with the Cloud HSM key](#signing-with-the-cloud-hsm-key) first; the first upload then sets up Play app signing and
registers the HSM key's certificate as the upload certificate.

1. Run `prepare-play-hsm` on `main`, publish its release from the link and download its bundle, as above.
2. Upload it to a **draft** release on the internal testing track; neither send it for review nor roll it out. This
   upload sets up Play app signing and registers the upload key: check that the *Upload key certificate* SHA-256
   equals the one in the summary of `sign`.
3. Copy every app signing SHA-256 fingerprint Play Console shows under *Protected with Play › Play Store protection ›
   Manage Play app signing*, *App signing key certificate*: one per key Play shows (for a new app with quantum-ready
   hybrid signing three: a classical key for Android 16 and lower, a classical and an ML-DSA key for Android 17 and
   higher). Never copy the *Upload key certificate*.
4. Publish the proof for them, one entry `‹APPLICATION_ID›=‹fingerprint›` per fingerprint in the TXT record
   `_keltkey-signing.‹domain›` (see *Proof of possession* under [Developer and signed
   builds](#developer-and-signed-builds)); then add them to `app/signing-certificates/‹APPLICATION_ID›/certificates.txt`
   in a pull request and merge it.
5. Run `prepare-play-hsm` on `main` again after that merge, so that its bundle has the list, and publish its release from
   the link. In the internal testing draft, replace the first bundle with this one; the first is never rolled out. Roll
   it out to internal testers only, then install it from the internal testing track (not internal app sharing, which
   uses a different key and shows the stub) and check that the policy, not the stub, appears: device checks 286 and 287
   in the [tests log](TESTS.md).
6. Then send for review and roll out to the next track.

Upstream's first upload is done.

Google Play accepts the privacy policy as text within the app; the Play Console field for the privacy policy link
takes the website's URL.

### Signing with the Cloud HSM key

The job `sign` of `prepare-play-hsm.yml` (spec `cloud-hsm-signing`) signs the bundle with an upload key in Google
Cloud HSM (Cloud KMS, protection level HSM).

- **The key cannot be exported.** Its material never leaves the HSM, so it cannot be stolen, only used to sign.
- **Of all GitHub jobs, only `sign` of `prepare-play-hsm` can sign,** in the environment `play-signing`, so only on
  `main` or `diagnostic/*` and only after the maintainer's approval. The job asks GitHub for an OIDC token, and
  Google Cloud exchanges it for short-lived credentials only when the repository id, the environment `play-signing`,
  the workflow file `prepare-play-hsm.yml` and the ref `main` or `diagnostic/*` all match (Workload Identity
  Federation, no service account). The signing right, a custom role with the four permissions Google's library
  needs, is bound on the key ring to that federated identity only.
- **The configuration grants the signing right to no person, but the project's owner can sign.** The basic role
  *Owner* includes `cloudkms.cryptoKeyVersions.useToSign` on every key of the project and the right to change the
  key ring's IAM policy, so the owner can also grant the signing right to anyone. The basic role *Editor* cannot
  sign. The owner is an account of the project's organisation that does nothing else (see [The
  organisation](#the-organisation)); the organisation's super admin can grant itself any role and so can sign too.
  The Google account that owns the Play developer account holds no role in Google Cloud. Each signature by anyone
  but the signing workflow sends an alert (see [Alerts](#alerts)).
- **The check can only read.** The workflow `check-play-signing` gets its credentials through a pool of its own,
  `github-check`, whose provider admits only `check-play-signing.yml` on `main` of this repository; the pool's identity
  can only impersonate the check's service account `play-signing-checker`, whose two roles, `playSigningChecker` on the
  project and `playSigningOrganizationChecker` at the organisation, hold only read permissions. The signing role is
  bound to the pool `play-signing`, so the check's credentials cannot sign. The job `sign` is the only job of `prepare-play-hsm` with
  `id-token: write`; the job `check` of `check-play-signing` has it too, for its own pool. The reviewer's service account can only read
  too, and has no key (see [Reviewer access](#reviewer-access)).
- **Each signature is in the audit log,** the workflow's and the owner's: *Logging › Logs Explorer* of the project,
  service `cloudkms.googleapis.com`, method `AsymmetricSign`. The configuration turns on the data-access audit logs
  of Cloud KMS. `_Default` keeps them 30 days; a log bucket of its own, `upload-signatures`, keeps the entries of the
  key `upload` 400 days (see [The signature log](#the-signature-log)). A change of the audit configuration or of the provider's condition is in the Admin Activity audit
  log, which is always on, and the next `plan` shows it as drift. The alerts mail each signature and each change of the
  project (see [Alerts](#alerts)).

`sign` gets the credentials from `google-github-actions/auth` and runs the repository's action
`.github/actions/sign-bundle-hsm`. The action first reads the public key of the HSM key's one enabled version through
Cloud KMS and compares it with the certificate in `PLAY_UPLOAD_HSM_CERTIFICATE`. When the certificate belongs to the
key, it downloads Google's PKCS #11 library `libkmsp11` 1.9 and checks its SHA-256 against the value in the action, checks that the key ring offers exactly one key, `PLAY_UPLOAD_HSM_KEY`, with
the certificate `PLAY_UPLOAD_HSM_CERTIFICATE`, signs with `jarsigner` of the runner's JDK through the JDK's SunPKCS11
provider (`-sigalg SHA256withRSA -digestalg SHA-256`) and checks the result: exactly one signer, the upload
certificate. Cloud KMS makes the bundle's one signature in the HSM. The summary of `sign` shows the
version, the upload certificate's CN and SHA-256 and the HSM key. The post steps remove the library and the
credentials file.

The upload certificate and the settings:

- **`PLAY_UPLOAD_HSM_CERTIFICATE` decides what a run does.**

  | `PLAY_UPLOAD_HSM_CERTIFICATE` | The run |
  |---|---|
  | empty | Only `sign` runs, in the environment and after the approval. It creates the upload certificate of the HSM key and fails; its summary gives the reason, the fix and the certificate. |
  | wrong content: not one PEM certificate of an RSA 4096 key, or the certificate of another key | `version` and `build` run. `sign` signs nothing, creates a new upload certificate of the HSM key, offers it and fails; its summary gives the reason, the fix and the certificate. |
  | the upload certificate of the HSM key | the four jobs of [Release procedure (Google Play)](#release-procedure-google-play) |

  The certificate is self-signed with the HSM key through Cloud KMS's REST method `asymmetricSign`: subject
  `CN=‹DEVELOPER_NAME› upload key (Cloud HSM)`, valid 30 years. The summary shows its subject, its validity, its
  SHA-256 in Play Console format, the key version and the PEM. A run that creates a certificate has no artifact and
  no release link. Each such run creates another certificate of the same key, with its own serial number, validity
  and SHA-256. Once Play has registered a certificate, only that certificate is the right one for the variable.
- **No secrets.** `sign` references no secret; it reads these repository variables:

  | Name | Kind | Value |
  |---|---|---|
  | `PLAY_UPLOAD_HSM_PROVIDER` | repository variable | output `workload_identity_provider` of the configuration |
  | `PLAY_UPLOAD_HSM_KEY_RING` | repository variable | output `key_ring` (`projects/‹id›/locations/‹location›/keyRings/‹ring›`) |
  | `PLAY_UPLOAD_HSM_KEY` | repository variable | output `key` (the key's id, for example `upload`) |
  | `PLAY_UPLOAD_HSM_CERTIFICATE` | repository variable | the PEM of the HSM key's upload certificate (step 6 below) |

  None of them is secret. Every workflow can read a repository variable; only `sign`, in the environment and after the
  approval, can obtain the credentials that the values point to. An environment variable of the same name overrides a
  repository variable in `sign`; keep none in the environment. `APPLICATION_ID` and `DEVELOPER_NAME` are repository
  variables too.

A release or a diagnostic build with `prepare-play-hsm` follows [Each release or diagnostic
build](#each-release-or-diagnostic-build), under *Actions › prepare-play-hsm › Run workflow*;
the branch must contain `.github/workflows/prepare-play-hsm.yml`, and the release form's text names `prepare-play-hsm
run #‹r›`. Its log of `sign` does not hide the word "upload", because the key's id is no secret.

#### One-time setup

The configuration [`infra/play-signing/`](infra/play-signing/) is plain HCL that both OpenTofu and Terraform accept;
CI checks it with OpenTofu only. It creates everything inside the project: the APIs, the state bucket's settings, a
key ring with one HSM key (`RSA_SIGN_PKCS1_4096_SHA256`, purpose `ASYMMETRIC_SIGN`), two Workload Identity pools:
`play-signing` with the GitHub provider of `sign` and the condition above, and `github-check` with the provider of the
check (see [Checking the Google Cloud setup](#checking-the-google-cloud-setup)), the custom roles `playUploadSigner`, bound on the key ring to the signing pool's identity, and
`playSigningChecker`, bound on the project to the check's service account, the data-access audit logs of Cloud KMS, the
reviewer's service account `play-signing-reviewer` with four predefined read roles and without a key (see [Reviewer
access](#reviewer-access)), the check's service account `play-signing-checker`, also without a key, which only the
check pool's identity can impersonate (see [Checking the Google Cloud setup](#checking-the-google-cloud-setup)), a log bucket and a sink for the signature log (see [The signature log](#the-signature-log)), and an e-mail notification channel with three alert policies (see [Alerts](#alerts)). It creates no other service
account. Its state lies in the bucket from the first `apply` on.

1. **Create the project in the organisation and link billing.** *(organisation)* After step 1 of [The
   organisation](#the-organisation): in the Google Cloud console, signed in as the owner account, create the project under the organisation and link the
   organisation's billing account. The owner account becomes the project's owner. A fork without an organisation
   creates the project with a Google account of its own, which becomes the owner, and leaves out the steps marked
   *(organisation)*. An existing project moves as [Moving a project into an
   organisation](#moving-a-project-into-an-organisation) says.
2. **Install OpenTofu or Terraform, and `gcloud`.** OpenTofu 1.10 or later is the tool CI tests (with 1.13.13);
   Terraform 1.10 or later also works but is not tested by CI. `gcloud` is the Google Cloud CLI.
3. **Write `terraform.tfvars`** in `infra/play-signing/` from `terraform.tfvars.example` (both tools read it; it is
   not committed): `project_id`; `location`, the key ring's location (upstream `europe`); `state_bucket`, a globally
   unique bucket name (upstream for example `‹project_id›-tfstate`); `state_bucket_location` (upstream `EU`);
   `github_repository` exactly as `gh api repos/‹owner›/‹name› --jq .full_name` prints it, because the condition
   compares it case-sensitively and another case refuses every token; `github_repository_id`, as
   `gh api repos/‹owner›/‹name› --jq .id` prints it. `alert_email`, the address the alerts go to (it stays in
   this file, the state and the repository secret of step 8 only); `organization_domain`, the organisation's domain
   (without an organisation, the domain of the owner's account); `reviewer_token_creators`, the members that may
   create tokens for the reviewer's account, as `user:` members of `organization_domain`, for example
   `["user:‹owner account›"]` (it stays in this file, the state and the repository secret of step 8 only).
   `key_ring` (`play-signing`), `key` (`upload`), `pool_id` (`play-signing`), `provider_id` (`github-actions`),
   `check_pool_id` (`github-check`) and `check_provider_id` (`github-actions`) have defaults.
4. **The bootstrap.** The state bucket has to exist before the state can be kept there, so three things are done by
   hand once; the first `apply` then imports them and manages them from then on. With the owner account:

   ```sh
   gcloud auth login ‹owner account›
   gcloud services enable serviceusage.googleapis.com cloudresourcemanager.googleapis.com --project ‹project_id›
   gcloud storage buckets create gs://‹state_bucket› --project ‹project_id› \
     --location ‹state_bucket_location› --uniform-bucket-level-access --public-access-prevention
   export GOOGLE_OAUTH_ACCESS_TOKEN="$(gcloud auth print-access-token)"
   ```

   The bucket command has no versioning flag; the first `apply` turns versioning on. If it reports that the Cloud
   Storage API is off, run `gcloud services enable storage.googleapis.com --project ‹project_id›` and repeat it; the
   configuration then takes that API over without an import.

   **OpenTofu's credentials.** The last command gives OpenTofu (and Terraform) the owner account's access token,
   which the Google provider and the state backend read from `GOOGLE_OAUTH_ACCESS_TOKEN`. It is the preferred way:
   one sign-in, no second stored credential, and the token ends after one hour by itself. Set it in each new shell
   and again after an hour: `gcloud auth login ‹owner account›`, then the `export` above. A run that takes longer
   than the token's hour fails partway; the state keeps what was done, and the next `apply` continues. Afterwards,
   `unset GOOGLE_OAUTH_ACCESS_TOKEN`.

   *Option:* application-default credentials, a second stored credential that both tools find by themselves:
   `gcloud auth application-default login`, then, after the two APIs are enabled (setting it checks the right to use
   the project's services), `gcloud auth application-default set-quota-project ‹project_id›`; afterwards
   `gcloud auth application-default revoke`. With the organisation's session control both ways need a new sign-in
   with the security key after one hour; without it, application-default credentials stay valid until they are
   revoked.

   Then, in `infra/play-signing/`, the same commands for both tools:

   | Step | OpenTofu | Terraform |
   |---|---|---|
   | first `init` | `tofu init -backend-config=bucket=‹state_bucket›` | `terraform init -backend-config=bucket=‹state_bucket›` |
   | first `apply` (imports) | `tofu apply` | `terraform apply` |
   | later changes | `tofu init -backend-config=bucket=‹state_bucket›`, then `tofu apply` | `terraform init -backend-config=bucket=‹state_bucket›`, then `terraform apply` |
   | the values for the variables | `tofu output` | `terraform output` |

   A change of the configuration is applied from its branch before the merge. First read the diff of
   `infra/play-signing/` against `main`, including `.terraform.lock.hcl`: a new provider, a module, an `external` data
   source or a `local-exec` runs code on your computer with your credentials. Then pull the branch, `init`, `plan`, read
   the plan, `apply`; merge it and start `check-play-signing` on `main`, which shows that Google Cloud matches `main`.

   The first plan shows *3 to import* (the two APIs and the bucket) and creates the rest. It also sets on the bucket
   what the manual step left out or got wrong: versioning, the lifecycle rule, uniform bucket-level access and public
   access prevention. A second `apply` right after it shows no changes. The state is the object
   `play-signing/default.tfstate` in the bucket; no `terraform.tfstate` is written to `infra/play-signing/`. The
   `import` blocks stay in the code: once a resource is in the state they import nothing.

   **What the import cannot correct.** The bucket's location and its project are fixed when it is created.
   - *Location:* a `state_bucket_location` that differs from the real bucket plans a replacement of the bucket,
     which the protection refuses, so the plan fails and nothing changes. Set the variable to the bucket's real
     location, or start again.
   - *Project:* the import does not notice a bucket in another project. The bucket therefore has a postcondition,
     which fails at the first plan with "The state bucket is not in the project var.project_id; create it there
     (TECHNICAL.md, Signing with the Cloud HSM key)."; then start again.
   - *Name:* the bucket's name is the backend's; `init` and `state_bucket` must name the same bucket.

   **Starting again.** The backend writes an empty state object `play-signing/default.tfstate` at the first `init`.
   As long as `tofu state list` (or `terraform state list`) prints nothing, no `apply` has managed anything. Then:
   - If `gcloud storage ls --all-versions --recursive gs://‹state_bucket›` lists only `play-signing/default.tfstate`,
     the bucket is the one of the bootstrap and may be deleted: `gcloud storage rm --recursive gs://‹state_bucket›`,
     then the bucket command again with the right location and project, then `init` and `apply`. The name is free
     again within seconds, but a bucket of the same name in another location may answer 404 for up to 10 minutes:
     after a change of location, wait 10 minutes after the deletion before `init`.
   - If it lists anything else, the bucket belongs to something else: do not delete it. Remove only
     `gs://‹state_bucket›/play-signing/default.tfstate` (and `default.tflock`, if present) and continue with a new
     name in `state_bucket`; then run `init -reconfigure -backend-config=bucket=‹state_bucket›`.

   As soon as the state lists resources, do not delete the bucket; for a wrong location, set `state_bucket_location`
   to the bucket's real location.

   **When `init` or `apply` fails.** `init` cannot read the bucket (missing, wrong name, no access): nothing changed;
   fix the bucket command or the login and run it again. The plan cannot import (bucket or API not found, API not
   enabled): nothing changed; repeat the `gcloud services enable` or the bucket command. `apply` fails partway, for
   example because billing is not linked: the state in the bucket keeps what was created; fix the cause and run
   `apply` again. With the access token, HTTP 401 or `invalid_grant` after an hour means the token or the session ended:
   sign in again, set the token again and repeat. A provider error that asks for a quota project:
   `export GOOGLE_BILLING_PROJECT=‹project_id› USER_PROJECT_OVERRIDE=true` and repeat.
5. **Set the variables.** Under *Settings › Secrets and variables › Actions › Variables*:
   `PLAY_UPLOAD_HSM_PROVIDER`, `PLAY_UPLOAD_HSM_KEY_RING` and `PLAY_UPLOAD_HSM_KEY` from the outputs
   `workload_identity_provider`, `key_ring` and `key`.
6. **Create the upload certificate.** Leave `PLAY_UPLOAD_HSM_CERTIFICATE` unset. *Actions › prepare-play-hsm › Run
   workflow* on `main`, *Run workflow*, and approve the run. Only `sign` runs; it fails on purpose, and its summary
   shows the certificate. Copy the PEM from the summary, with its `BEGIN` and `END` lines, into the repository variable
   `PLAY_UPLOAD_HSM_CERTIFICATE`.
7. **A trial run** on a branch `diagnostic/‹topic›` that contains `prepare-play-hsm.yml`:
   `version` shows the version, `sign` signs, and its summary's SHA-256 equals that of step 6. Do not upload its bundle,
   and leave its release link unused.
8. **Optional: the check.** Set the repository variables (*Settings › Secrets and variables › Actions ›
   Variables*) `PLAY_SIGNING_CHECK_PROVIDER`, `PLAY_SIGNING_STATE_BUCKET` and `PLAY_SIGNING_ORGANIZATION_DOMAIN`
   from the outputs `check_workload_identity_provider`, `state_bucket` and `organization_domain`;
   and `PLAY_SIGNING_ORGANIZATION` to `‹org_id›` *(organisation)*. Set the repository
   secrets (*Settings › Secrets and variables › Actions › Secrets*) `PLAY_SIGNING_ALERT_EMAIL` to the value of
   `alert_email` and `PLAY_SIGNING_REVIEWER_TOKEN_CREATORS` to the value of `reviewer_token_creators` as a JSON list
   on one line, for example `["user:‹owner account›"]`. They are secrets because GitHub masks a secret's value in
   the log, and the log can be read by any signed-in GitHub account in a public repository; a variable is not
   masked. They are addresses, not credentials. When you change `alert_email` or `reviewer_token_creators` in
   `terraform.tfvars`, change the secret
   too. Write `PLAY_SIGNING_ALERT_EMAIL` in exactly the case of `alert_email` in `terraform.tfvars`: the configuration
   uses the address as it is, so another case shows as drift. A fork sets its own. Then start `check-play-signing` on `main` (see [Checking the Google Cloud
   setup](#checking-the-google-cloud-setup)).

The first upload registers the upload certificate with Play (see [The first upload](#the-first-upload)).

#### The signature log

The bucket `upload-signatures` (location `global`, no analytics) keeps for 400 days the data-access entries of Cloud KMS
for the key `upload` and its versions: who signed and when. The sink `upload-signatures` routes exactly these entries
into it, through its own writer identity, which holds `roles/logging.logWriter` and `roles/logging.bucketWriter` on the
project. `_Default` is not managed and keeps its own copies for 30 days, so the alerts are unchanged.

1. **First `apply`:** creates the bucket and the sink, the bucket unlocked (`locked = false` in `main.tf`).
2. **Test signature, then lock.** Start a run of `sign` on a branch `diagnostic/‹topic›` (step 7 of the one-time setup),
   then in the Logs Explorer read the bucket `upload-signatures`: only entries of the key `upload` are there. Then set
   `locked = true` in `main.tf`, commit it and run a second `apply`.

A locked bucket's retention can never be changed and the bucket cannot be deleted, not even with the project; it is
billed for its storage until the project is deleted. Until step 2 the row *The signature log* of the check fails with
"the bucket is not locked"; that is expected.

**The lock file.** `infra/play-signing/.terraform.lock.hcl` is OpenTofu's, with the provider's hashes for
`linux_amd64`, `darwin_amd64`, `darwin_arm64` and `windows_amd64`. Terraform's `init` changes it to its own entry; do
not commit that change, undo it with `git restore infra/play-signing/.terraform.lock.hcl`. To update the provider,
run `tofu init -upgrade`, then `tofu providers lock -platform=linux_amd64 -platform=darwin_amd64
-platform=darwin_arm64 -platform=windows_amd64`, and commit the file.

**Protection.** The key and the state bucket have `prevent_destroy`, so neither `apply` nor `destroy` can delete them;
the bucket also has `force_destroy` off, and its versioning keeps the earlier states. A key version that is destroyed
anyway, for example in the console, is kept for 30 days before Cloud KMS deletes it, and can be restored until then.

#### The organisation

Upstream's project lies in a Cloud Identity Free organisation of its own, which holds the project, its owner,
its billing account and the audit log of its changes. Its accounts are the super admin, used only for the
organisation's settings, and the owner account, which owns the project and nothing else; both sign in with
security keys or passkeys. The Google account that owns the Play developer account holds no role in Google Cloud.

- **Session control.** *Admin console › Security › Access and data control › Google Cloud session control*, on the
  top-level unit: *Require reauthentication* every 1 hour with *Security key*, trusted apps not exempt. After at
  most an hour, `gcloud`, the application-default credentials and the Cloud console need a new sign-in with the
  key. `gcloud`'s own prompt in the terminal does not accept the key; sign in again with
  `gcloud auth login ‹owner account›`.
- **Sign-in.** A Chrome profile for the owner account only, and a `gcloud` configuration of its own:
  `gcloud config configurations create play-signing`, `gcloud auth login ‹owner account›`,
  `gcloud config set project ‹project_id›`. `gcloud auth revoke` ends the login and every access token printed from
  it.
- **Billing.** The organisation's own billing account pays for the project; its payments profile belongs to the
  super admin. The owner account has *Billing Account User* on it, to link the project.
- **No creator roles for the domain.** Google grants the whole domain *Project Creator* and *Billing Account
  Creator* when it creates an organisation; this organisation grants neither. The super admin grants a role when
  it is needed.
- **No service-account keys.** The organisation policies `iam.disableServiceAccountKeyCreation` and
  `iam.disableServiceAccountKeyUpload` are enforced.
- **The check's role.** `playSigningOrganizationChecker`, a custom role of the organisation with three read
  permissions, held only by the check's service account `play-signing-checker`. The super admin creates and binds it by
  hand (see [Checking the Google Cloud setup](#checking-the-google-cloud-setup)); OpenTofu does not manage it.
- **Changes of the organisation are not alerted.** The alerts watch the project's audit logs. The organisation's
  changes are in its own Admin Activity audit log, which a reviewer token reads (see [Reviewer
  access](#reviewer-access)): `gcloud logging read 'log_id("cloudaudit.googleapis.com/activity")'
  --organization=‹org_id› --access-token-file=‹file›`. A right on the key that the organisation grants shows when it
  is used: each signature and each refused attempt outside the signing workflow mails *Play upload key used outside
  the signing workflow*. A change of the project, including the IAM policies of its key ring and its key, mails
  *Change in the Play signing project*.

The super admin's steps *(organisation)*, once, in this order (`‹org_id›` is the number `gcloud organizations list`
prints):

0. **Organization Administrator.** `gcloud organizations get-iam-policy ‹org_id›` shows
   `roles/resourcemanager.organizationAdmin` for `user:‹super admin›`. If it does not, grant it to the super admin
   in the Cloud console, *IAM & Admin › IAM*, with the organisation selected (a super admin may grant it to
   itself), then continue.
1. **The billing account.** *Billing › Create account* in the Cloud console, in the organisation. Then
   `gcloud billing accounts add-iam-policy-binding ‹billing_account› --member=user:‹owner account› --role=roles/billing.user`.
2. **The project,** by the owner account: step 1 of the one-time setup, or the move.
3. **A temporary role** for the next step: `gcloud organizations add-iam-policy-binding ‹org_id›
   --member=user:‹super admin› --role=roles/orgpolicy.policyAdmin`.
4. **No service-account keys.** `gcloud org-policies describe iam.disableServiceAccountKeyCreation
   --organization=‹org_id› --effective`, and the same for `iam.disableServiceAccountKeyUpload`. For each that does
   not show `enforce: true`: `gcloud resource-manager org-policies enable-enforce ‹constraint› --organization=‹org_id›`.
5. **The reviewer's organisation roles,** once the first `apply` has created the account:
   `gcloud organizations add-iam-policy-binding ‹org_id›
   --member=serviceAccount:play-signing-reviewer@‹project_id›.iam.gserviceaccount.com --role=roles/iam.securityReviewer`,
   and the same with `--role=roles/orgpolicy.policyViewer`. Then the owner account (a token creator, see [Reviewer
   access](#reviewer-access)) creates a reviewer token and runs `gcloud billing accounts get-iam-policy
   ‹billing_account› --access-token-file=‹file›`. If that is refused with `billing.accounts.getIamPolicy`, the super
   admin runs `gcloud billing accounts add-iam-policy-binding ‹billing_account›
   --member=serviceAccount:play-signing-reviewer@‹project_id›.iam.gserviceaccount.com --role=roles/billing.viewer`.
   *Billing Account Viewer* only reads, but it shows the billing account's costs, transactions and budgets too. This
   change of the billing account sends no mail: it is written to the billing account's own audit log.
6. **No creator roles for the domain,** once the project is in the organisation:
   `gcloud organizations remove-iam-policy-binding ‹org_id› --member=domain:‹domain› --role=roles/resourcemanager.projectCreator`,
   and the same with `--role=roles/billing.creator`. If `gcloud` answers that the binding is not found, the domain
   never held that role; continue.
7. **The temporary roles removed:** the command of step 3 with `remove-iam-policy-binding`, and, if it was granted
   during a move, the same for `--member=user:‹owner account› --role=roles/resourcemanager.projectCreator`.

For a new project: steps 0–2, then the one-time setup up to its first `apply`, then steps 3–7.

Steps 0, 1 and 3–7 send no mail: they change the organisation or its billing account, not the project.

#### Moving a project into an organisation

A project created with a personal Google account moves into the organisation with its key, its pools and its
state; nothing is created anew, and signing keeps working. In this order (‹personal account› is the account that
created the project):

1. **(super admin)** Steps 0 and 1 of [The organisation](#the-organisation): *Organization Administrator*, the
   billing account, and *Billing Account User* for the owner account.
2. **(personal account)** *IAM & Admin › IAM › Grant access* in the project: the owner account, role *Owner*.
   Google mails it an invitation.
3. **(owner account)** Accept the invitation.
4. **(owner account)** `gcloud billing projects link ‹project_id› --billing-account=‹billing_account›`.
5. **(owner account)** *IAM & Admin › IAM*: remove every role of the personal account. `gcloud projects
   get-iam-policy ‹project_id›` then names only the owner account as a user.
6. **(owner account)** *IAM & Admin › Settings › Migrate*, to the organisation. `gcloud projects describe
   ‹project_id› --format='value(parent)'` then shows the organisation.
7. **(owner account)** The new variables into `terraform.tfvars` (step 3 of the one-time setup), then `init`,
   `plan`, `apply`.
8. **(super admin; in step 5 also the owner account)** Steps 3–7 of [The organisation](#the-organisation).
9. Set the repository variables and secrets (step 8 of the one-time setup), merge the change and start
   `check-play-signing` on `main`.
10. **(personal account)** *Billing › Account management* of the old billing account: *Close billing account*,
    once it lists no project.

#### Alerts

Three alert policies of Cloud Monitoring mail `alert_email` through the notification channel *Play signing
alerts*. Each watches the project's audit logs as they arrive and mails at most once in 5 minutes per alert
policy; further matches in that time are in the incident and the audit log.

| Alert policy | Mails when |
|---|---|
| *Play upload key used by the signing workflow* | `AsymmetricSign` by the signing pool's identity: a release or certificate run of `prepare-play-hsm`. A mail you did not expect means a run you did not approve. |
| *Play upload key used outside the signing workflow* | `AsymmetricSign` by any other principal: the owner, the super admin after granting itself a role, or anyone else, also when it was refused. The entry's status tells them apart: a status code other than 0, for example 7 (`PERMISSION_DENIED`), signed nothing; without one, the key signed, and a signature you did not make is a misuse: request an upload key reset in Play Console. |
| *Change in the Play signing project* | Any entry of the Admin Activity audit log of the project: a change of an IAM policy (also the key ring's and the key's), the audit configuration, a pool or provider, a role, a key or key version, a service account, an alert policy or the channel, a log sink, or the project's place. An `apply` that changes something sends one too. Changes of the organisation are not alerted (see [The organisation](#the-organisation)). |

The address is the variable `alert_email`, which lies only in `terraform.tfvars`, the state and the repository
secret `PLAY_SIGNING_ALERT_EMAIL`. It is `sensitive`, so `plan` shows it as `(sensitive value)`; this hides it only
in OpenTofu's display: `tofu show -json` and the state contain it in plain text. Share a plan's text, never its
JSON. A changed address of the channel is drift that `tofu plan` and `check-play-signing` show.

The mails name the principal. Cloud Monitoring bills log-based alert policies per condition and month; read the
current price on Google's *Google Cloud Observability pricing* page before the first `apply`. A disabled or deleted
alert policy or a changed channel is drift that `tofu plan` and `check-play-signing` show; the change itself mails
*Change in the Play signing project* first.

#### Reviewer access

A reviewer can read the Google Cloud setup, without any right to sign or change, through the service account
`play-signing-reviewer` of the project. It has no key. Only the members of `reviewer_token_creators`, all user
accounts of the organisation, can create its access tokens, and each token is valid for one hour.

| Where | Role | What the reviewer reads with it |
|---|---|---|
| project | *Security Reviewer* (`roles/iam.securityReviewer`) | the IAM policies of the project, the key ring, the key and the reviewer's account; the custom roles; the Workload Identity pools and providers |
| project | *Cloud KMS Viewer* (`roles/cloudkms.viewer`) | the key ring, the key and its versions |
| project | *Private Logs Viewer* (`roles/logging.privateLogViewer`) | the audit logs, including the data-access logs of Cloud KMS |
| project | *Monitoring Viewer* (`roles/monitoring.viewer`) | the alert policies and the notification channel |
| organisation | *Security Reviewer* | the organisation's IAM policy |
| organisation | *Organization Policy Viewer* (`roles/orgpolicy.policyViewer`) | the organisation policies |
| billing account (only if the organisation's roles do not suffice) | *Billing Account Viewer* (`roles/billing.viewer`) | the billing account's IAM policy; also its costs, transactions, budgets and prices |

The project roles include `resourcemanager.projects.get`, which also shows the project's billing link. With its organisation roles the reviewer also reads the organisation's Admin Activity audit log, which holds the organisation's changes.

**A token,** signed in as a token creator:

```sh
gcloud auth print-access-token --impersonate-service-account=play-signing-reviewer@‹project_id›.iam.gserviceaccount.com
```

Hand it to the reviewer over a channel that only the reviewer reads. The reviewer sends it as
`Authorization: Bearer ‹token›` to Google's REST APIs, or uses it with `gcloud --access-token-file=‹file›`. It ends
after one hour. To stop all access at once, disable the account:
`gcloud iam service-accounts disable play-signing-reviewer@‹project_id›.iam.gserviceaccount.com`; the check's row
*The project's service accounts* then fails until `gcloud iam service-accounts enable …` turns it on again.
To stop further tokens of one member, remove it from `reviewer_token_creators` and from the secret, and `apply`.

The configuration sets the account's IAM policy to exactly the token creators: a member added by hand shows in
`tofu plan` and in the check's row *The project's service accounts*. `reviewer_token_creators` is `sensitive`
and lies only in `terraform.tfvars`, the state and the repository secret `PLAY_SIGNING_REVIEWER_TOKEN_CREATORS`.

#### Checking the Google Cloud setup

The workflow `check-play-signing` (spec `check-play-signing`) checks that the Google Cloud setup of the Play upload
signing and of the organisation is as `infra/play-signing/` and this document describe it. It is optional: a fork that
never starts it has nothing to set up. It changes nothing, has no environment, and can only read: it reads as its own
key-less service account, `play-signing-checker`. Its only secrets are
`PLAY_SIGNING_ALERT_EMAIL` and `PLAY_SIGNING_REVIEWER_TOKEN_CREATORS`, which only its step *Check the Google Cloud
setup* gets, for `tofu plan`.

**Start it** under *Actions › check-play-signing › Run workflow*, with the branch `main`. It also runs every Saturday at
04:38 UTC, on `main`, without inputs; where the check is not set up (`PLAY_SIGNING_CHECK_PROVIDER` is empty), a
scheduled run is skipped and does not fail. Google accepts its token only from `main`; a run on another branch fails at *Check the settings* and requests no token. GitHub turns off scheduled workflows of a public
repository after 60 days without activity in the repository; turn it on again under *Actions*. A failed scheduled run
is mailed by GitHub to the account that last changed the `cron` line or last enabled the workflow, which is the agent
account that changed it last. To receive the mail on his own account, the maintainer disables and enables the workflow
under *Actions › check-play-signing*, with e-mail for failed workflows on under *Settings › Notifications › Actions*;
the same again after the 60-day disable or after another account changes the schedule. Set the repository
variables and secrets first (step 8 of the one-time setup): `PLAY_SIGNING_CHECK_PROVIDER` (output
`check_workload_identity_provider`), `PLAY_SIGNING_STATE_BUCKET` (output `state_bucket`) and
`PLAY_SIGNING_ORGANIZATION_DOMAIN` (output `organization_domain`); with an organisation also `PLAY_SIGNING_ORGANIZATION`; and the secrets `PLAY_SIGNING_ALERT_EMAIL` and `PLAY_SIGNING_REVIEWER_TOKEN_CREATORS`. The check also reads
`PLAY_UPLOAD_HSM_PROVIDER`, `PLAY_UPLOAD_HSM_KEY_RING` and `PLAY_UPLOAD_HSM_KEY`. Do not start it while an `apply` runs:
it can show changes that the `apply` is making; start it again afterwards, also after a scheduled run that overlapped an
`apply`.

**The organisation's side, by the super admin,** once, before the first run, in this order (`‹org_id›` is the number
`gcloud organizations list` prints, `‹project_id›` the project's id):

1. The owner runs `tofu apply` from the change's branch. It creates `play-signing-checker` and its policy and moves
   `playSigningChecker` from the check pool's identity to the account; alert C mails the changes. Until the change is
   merged, `check-play-signing` on `main` fails, because its token step does not yet impersonate the account; do not
   start it.
2. The super admin grants itself the role to create a role:
   `gcloud organizations add-iam-policy-binding ‹org_id› --member=user:‹super admin› --role=roles/iam.organizationRoleAdmin`
3. `gcloud iam roles create playSigningOrganizationChecker --organization=‹org_id› --title="Play signing organization checker" --stage=GA --permissions=resourcemanager.organizations.getIamPolicy,orgpolicy.policy.get,iam.roles.get`
   If Google answers `PERMISSION_DENIED` right after step 2, wait two minutes and run it again; step 2's role takes time
   to take effect.
4. `gcloud organizations add-iam-policy-binding ‹org_id› --member=serviceAccount:play-signing-checker@‹project_id›.iam.gserviceaccount.com --role=organizations/‹org_id›/roles/playSigningOrganizationChecker`
5. Step 2 again with `remove-iam-policy-binding`, so that the super admin holds `roles/resourcemanager.organizationAdmin`
   and no other role.

Steps 2 to 5 change the organisation, not the project, and send no mail. A run while a temporary role of the super
admin exists fails *The organisation's IAM policy*, as intended. If Google refuses one of the three permissions in a
custom role, stop and decide with the maintainer; if a call is refused after the merge, the 403 reason names the
permission (see *When it fails*).

**What it does.** The job `check` asks GitHub for an OIDC token. Google exchanges it through the pool `github-check`
only when the repository id matches and the token's workflow is `check-play-signing.yml` on `main` of this repository,
and the step *Get the federated Google credentials* then impersonates `play-signing-checker`: Google's Organizations API
does not accept a federated token, so every call and `tofu` use the account's access token. The pool's identity holds no
role in the project and can only impersonate this account. The service account has the custom role `playSigningChecker`
on the project (26 read permissions: `resourcemanager.projects.get`, `resourcemanager.projects.getIamPolicy`,
`serviceusage.services.get`, `serviceusage.services.list`, `storage.buckets.get`, `storage.objects.get`,
`storage.objects.list`, `cloudkms.keyRings.get`, `cloudkms.keyRings.getIamPolicy`, `cloudkms.cryptoKeys.get`,
`cloudkms.cryptoKeys.list`, `cloudkms.cryptoKeys.getIamPolicy`, `cloudkms.cryptoKeyVersions.list`, `logging.buckets.get`, `logging.sinks.get`, `iam.roles.get`,
`iam.workloadIdentityPools.get`, `iam.workloadIdentityPools.getAttestationRules`, `iam.workloadIdentityPoolProviders.get`,
`iam.workloadIdentityPoolProviders.list`, `iam.serviceAccounts.list`, `monitoring.alertPolicies.get`,
`monitoring.notificationChannels.get`, `iam.serviceAccounts.get`, `iam.serviceAccounts.getIamPolicy` and `iam.serviceAccountKeys.list`) and `playSigningOrganizationChecker` at the organisation (three read permissions:
`resourcemanager.organizations.getIamPolicy`, `orgpolicy.policy.get` and `iam.roles.get`), and nothing else. It can read the state object, so `tofu plan` works; the values of `alert_email` and
`reviewer_token_creators` come from the two secrets, which GitHub masks in the log, and the plan shows them as
`(sensitive value)`; the plan runs with `-lock=false` and
the check never runs `apply`. Every row below runs, whatever another row returned, so one run lists every reason.

| Row of the job summary | What it checks |
|---|---|
| The settings | The variables are set and well formed, and the project number in `PLAY_UPLOAD_HSM_PROVIDER` is the project's. |
| No changes pending (`tofu plan`) | `tofu plan` against the state in the bucket shows no changes. |
| The project's organisation | The project lies directly in the organisation `PLAY_SIGNING_ORGANIZATION`, or in none when the variable is not set. |
| The organisation's IAM policy | The organisation's policy has only these bindings, none with a condition: `roles/resourcemanager.organizationAdmin` for exactly one user account of the organisation's domain (the super admin), `roles/iam.securityReviewer` and `roles/orgpolicy.policyViewer` for the reviewer's account, and `playSigningOrganizationChecker` for the check's service account. Any other role or member fails the row, for example the domain's creator roles, a temporary role of the super admin or a custom role. No allow-listed role holds `cloudkms.cryptoKeyVersions.useToSign`, so nothing at the organisation can sign. Skipped (➖) without `PLAY_SIGNING_ORGANIZATION`. |
| The organisation policies | `iam.disableServiceAccountKeyCreation` and `iam.disableServiceAccountKeyUpload` are enforced for the project, as its effective policy shows (an enforcing rule without a condition and no rule that does not enforce). Skipped (➖) without `PLAY_SIGNING_ORGANIZATION`. |
| The HSM key | The key has the purpose `ASYMMETRIC_SIGN`, protection level HSM and `RSA_SIGN_PKCS1_4096_SHA256`, is not import-only, and has exactly one enabled version, generated in the HSM. Other versions may exist when they are disabled, scheduled for destruction or destroyed. |
| The keys of the key ring | The key ring holds exactly the one key. |
| The key ring's policy | Exactly one binding: `playUploadSigner` for the signing pool's identity, without a condition. |
| The key's policy | The key has no binding of its own. |
| The project's policy | Roles go only to the owner (a user account of the organisation's domain), to Google's service agents of the project (`service-‹number›@gcp-sa-cloudkms.iam.gserviceaccount.com` with `roles/cloudkms.serviceAgent`, `‹number›@cloudservices.gserviceaccount.com` with `roles/editor`, `service-‹number›@gcp-sa-monitoring-notification.iam.gserviceaccount.com` with `roles/monitoring.notificationServiceAgent` and `service-‹number›@gcp-sa-logging.iam.gserviceaccount.com` with `roles/logging.serviceAgent`, each may be absent), to the signature log sink's writer (`p‹number›-‹n›@gcp-sa-logging.iam.gserviceaccount.com`) with `roles/logging.logWriter` and `roles/logging.bucketWriter`, to the check's service account with `playSigningChecker` and to nothing for the check pool's identity, and to the reviewer's account with exactly its four roles; no binding has a condition; Cloud KMS logs `DATA_READ` and `DATA_WRITE` without exempted members. |
| The project's service accounts | The project's only service accounts are `play-signing-reviewer` and `play-signing-checker`, each enabled and without a user-managed key; the reviewer's IAM policy grants only `roles/iam.serviceAccountTokenCreator`, without a condition, only to user accounts of the organisation's domain (the plan compares them with `PLAY_SIGNING_REVIEWER_TOKEN_CREATORS`); the check's grants only `roles/iam.workloadIdentityUser`, without a condition, only to the check pool's identity. |
| The signature log | The bucket `upload-signatures` keeps 400 days, is locked and active; the sink `upload-signatures` is enabled, has no exclusion, routes to that bucket and has the filter for the key `upload`'s data-access entries. Fails until the second step of [The signature log](#the-signature-log). |
| The signing pool `play-signing` | The pool is active and holds exactly one provider, `github-actions`, with the expected attribute condition and mapping and no `jwksJson` or `allowedAudiences`. |
| The check pool `github-check` | The same for the check pool and its provider. |
| The check's own rights | `testIamPermissions` shows that the check's identity holds none of a list of signing and write permissions, on the key, the key ring, the project and the two service accounts. With an organisation, `playSigningOrganizationChecker` holds exactly its three permissions and is not deleted; together with the allow-list this shows that the check holds no right to change anything at the organisation, where the check does not call `testIamPermissions`. Without one, the row says that the organisation was skipped. |

**What `plan` cannot see** and the rows therefore assert: `plan` compares only what the configuration manages. It does
not see an IAM member added by hand next to the managed ones (`…_iam_member` adds, it does not replace), the project's
owner binding or its place in the organisation, a second key version or a second key created by hand, a second service
account or a key of the reviewer's or the check's account, a right that the organisation grants (it reaches the key by inheritance, leaves no trace in the project's policies and is not alerted by alert C), or a third provider in a pool.
The expected conditions and mappings are constants in the check's script, which its test keeps equal to `main.tf`; a
condition changed in `main.tf` and applied passes the plan but fails its pool row until the script's constants change
too.

**What the log shows.** The log and the summary show the project's id and number, the pool, provider, key ring and key
names, the roles of the project's and the organisation's policies and the e-mail addresses of service accounts, unmasked, as the log of `sign`
does. They show no person's address (a policy's member is named by its type only), no token and not the plan's diff:
the pending changes appear as a list of addresses and actions. The plan's full output stays on the runner. The log and
the summary of a scheduled run are public like every run's. The check's identity can read the organisation's IAM
policy, which names the super admin, as it can read the project's, which names the owner. The check prints neither. A
changed `check.py` on `main` could print them, which is information, not a right to change anything.

**When it fails.** A failed run has the reasons in the job summary, one row each, and one annotation. A failed
scheduled run is also mailed by GitHub, as *Start it* says; no other notification exists.
- **"The repository variable ‹NAME› is not set."** Set it as the one-time setup says: step 5 for `PLAY_UPLOAD_HSM_*`,
  step 8 for `PLAY_SIGNING_*`.
- **"The repository variable ‹NAME› is not ‹what›: ‹value›."** Set it to the output the message names.
- **"The repository variable PLAY_SIGNING_ORGANIZATION is not an organisation id: …"** Set it to the number that
  `gcloud organizations list` prints, or delete it for a project without an organisation.
- **"Start check-play-signing on main: …"** Start the workflow with the branch `main`.
- **"PLAY_SIGNING_CHECK_PROVIDER must name the check pool's provider …"** The variable names the signing provider or a
  provider in another project; set it to the output `check_workload_identity_provider`.
- **"Google refused the check's token, so nothing was checked."** Check `PLAY_SIGNING_CHECK_PROVIDER` and that the last
  `apply` of the configuration passed; the service account `play-signing-checker` must exist and allow the check pool,
  which the last `apply` sets up. The log of *Get the federated Google credentials* shows Google's answer.
- **"The step Get the federated Google credentials did not run (‹outcome›), so nothing was checked."** Start the run again.
- **"‹n› changes pending: …"** The list names the addresses and actions. Run `tofu plan` with the configuration and
  apply the change from its branch, or undo the change that was made outside it. A variable that names something other
  than the configuration's resources shows here too.
- **"the repository secret PLAY_SIGNING_ALERT_EMAIL is not set"**, or **"the repository secret
  PLAY_SIGNING_REVIEWER_TOKEN_CREATORS is not set"**: set the secret as step 8 of the one-time setup says, then start the
  check again.
- **"1 changes pending" with `google_monitoring_notification_channel.email: update` or
  `google_service_account_iam_policy.reviewer: update`**: the channel's address or the reviewer account's token creators
  differ from the secret. If you changed `terraform.tfvars`, set the secret to the same value; otherwise someone changed
  the channel or the account's policy outside OpenTofu: read the entry in the Logs Explorer, then `apply`.
- **"tofu init failed", "tofu plan failed" or "tofu was not found: the step Set up OpenTofu failed"** The message gives
  the tool's last lines. When *Set up OpenTofu* failed, its log shows why, often a failed download; start a new run.
- **"changes are pending, but tofu show failed"** The plan found changes, but its list could not be read; run `tofu plan` yourself.
- **"‹METHOD› ‹URL› failed with HTTP 403; the check's service account needs ‹permission› at the organisation …"**
  The organisation role or its binding is missing or lacks the named permission: repeat the super admin's steps 3 and 4
  above, or update the role with
  `gcloud iam roles update playSigningOrganizationChecker --organization=‹org_id› --permissions=‹the three›`, with step 2
  before and step 5 after. Google's message after "failed with HTTP 403" can also name a refused consumer project or a
  disabled service; then the fix is another one, and the maintainer decides.
- **"‹METHOD› ‹URL› failed with HTTP 403"** (without that addition) The role lacks a permission or an API is off: compare the role with the list
  above and the last `apply`. **HTTP 404** means that the resource does not exist, for example a variable names a key
  that is not there.
- **A row of an assertion fails.** Its reasons say what differs. Undo the change that was made by hand (for example
  delete the extra binding, provider or service account), or, when it was meant, change the configuration and the
  script's constants together.

#### When a run of `prepare-play-hsm` fails

Every failure of [When a run fails](#when-a-run-fails) applies as well; these are new:

- **`sign`: "The repository variable PLAY_UPLOAD_HSM_PROVIDER is not a Workload Identity provider name."**, or
  the same for `PLAY_UPLOAD_HSM_KEY_RING` (a key ring name) or `PLAY_UPLOAD_HSM_KEY` (a key id): set the variable to
  the output of step 5.
- **`sign`: "The repository variable PLAY_UPLOAD_HSM_CERTIFICATE is empty, …":** the run created the upload
  certificate of the HSM key, as in step 6. Follow the fix in the summary of `sign`.
- **`sign`: "PLAY_UPLOAD_HSM_CERTIFICATE has the wrong content: …":** nothing was signed. Replace the variable as
  the summary of `sign` says: with the upload key certificate that Play Console shows, if a certificate of this key
  is registered there, or, if nothing is registered in Play yet, with the offered certificate, which the first
  upload then registers. `openssl x509 -noout -fingerprint -sha256 -in ‹file›` prints a certificate's SHA-256 in
  Play Console format, to compare them. If Play Console gives the certificate as a DER file,
  `openssl x509 -inform DER -in ‹file› -out upload.pem` converts it to PEM.
- **`sign` fails at *Get the federated Google credentials*:** Google's token service refused the token, because the
  run is not on `main` or `diagnostic/*`, or the configuration's condition does not match (`github_repository`,
  `github_repository_id`, the workflow file's name), or `PLAY_UPLOAD_HSM_PROVIDER` names another provider. Fix the
  variable or `terraform.tfvars`, run `apply`, and start a new run.
- **"Could not download libkmsp11: …":** a network or GitHub failure; start a new run.
- **"libkmsp11 has SHA-256 ‹x›, expected ‹y›; nothing was signed.":** the downloaded file is not the reviewed
  release. A new run does not help; a new release of the library needs a review and a change of the action.
- **"Could not reach the HSM key; check the settings PLAY_UPLOAD_HSM_* and the configuration's permissions.":** the
  output of `keytool` above it names the cause: the credentials, the role on the key ring, the key ring's name, or
  the network. Check the variables against the outputs and that the last `apply` passed, then start a new run.
- **"The HSM key ‹KEY› in ‹KEY_RING› does not match PLAY_UPLOAD_HSM_CERTIFICATE.":** the certificate belongs to
  the key, but Google's library does not offer the key with it. Check that the key ring is the configuration's and holds only its key, and report it.
- **"jarsigner could not sign …":** a Cloud KMS error or a timeout; start a new run.
- **A failed check of the signed bundle** (not verified, not exactly one signer, another signer): a defect. `signed/`
  is deleted, so no artifact exists; report it.
- **"‹method› ‹URL› failed with HTTP ‹status›: ‹Google's message›":** usually a missing permission
  or a wrong key ring or key; fix the variables or the configuration and start a new run.
- **The key has not exactly one enabled version, or another algorithm or protection level:** the
  key is not the configuration's; fix it with `apply` or set the variables to the configuration's key.
- **Creating the upload certificate: "DEVELOPER_NAME is not set; …" or a subject CN over 64 characters:** set the repository
  variable `DEVELOPER_NAME` (shorter).

## Behaviour reference

The detailed behaviour of the app, screen by screen.

### Start and gates

- Open KeltKey. In the insecure test build, first comes its red **insecure notice** *TEST VERSION without hardware key protection*, at every start of the app's process, until *Continue*; back leaves the app, and the insecure build never shows the TEE gate. In every other build, first comes the **TEE gate**, until KeltKey's start-up test of the phone's trusted execution environment (TEE) has passed once: while the test runs, the screen shows the logo, the app name and the line *Testing this phone's trusted execution environment (TEE)…*; on a working phone this happens once, for a second or two, after installation or the update to this version. If the test fails, a red card *TEE not available* explains that KeltKey cannot be used on this phone and that it tests again at its next start, for example after a restart of the phone; it stays until the process ends. The gate has no button and no Info link, and back leaves the app. Meanwhile the passkey provider offers no entries, and a passkey request that reaches KeltKey waits for the test and is refused with an error dialog if it failed. Otherwise, on a phone without Android's Credential Manager, KeltKey shows only a blocking screen. Otherwise, if the phone has no screen lock, KeltKey shows only its screen-lock gate: all KeltKey keys are kept in the phone's StrongBox or TEE, and they require a screen lock. **Set screen lock** opens Android's screen-lock settings; once a lock is set and you return, KeltKey goes on, otherwise the gate stays. Then its welcome page shows the same intro as the Info page's *KeltKey* tab (the tagline and the *Why* section) and the red no-backup warning; tick **I do not rely on KeltKey alone: I make sure I can sign in to every account I use with KeltKey passkeys or TOTP codes even without this phone, for example with KeltKey on another device, with a physical security key, with a hardware security token or with recovery codes kept in a safe place.** and tap **Continue**. Until you do, KeltKey is not offered for new passkeys and adds no TOTP codes. The setup step follows; it has no skip and stays, also after closing and reopening KeltKey, until KeltKey is turned on as a passkey provider. Tap **Open passkey settings** there (or go to *Settings › Passwords, passkeys & accounts*). After you have turned KeltKey on and returned, KeltKey opens on its start view, the *Passkeys* tab unless you chose *Codes* on the Settings tab; it never opens the Info page on its own. If Android does not tell KeltKey whether it is turned on, a **Continue** button appears on the setup step once you have opened the passkey settings, and it leads to the start view. While notifications are off, the one-time **notifications step** comes after the setup step (and on a fresh start with no gate while it is pending), before the start view: *Allow notifications so KeltKey can tell you when an app wants a passkey.* with **Allow**, which asks Android for the notification permission, and **Not now**; *Not now* or back continues without asking, and the step does not return once it was answered (spec `app-check-on-use`).

### Main screens

- Without a screen lock KeltKey shows only its **screen-lock gate** (the TEE gate comes first, then, on a phone without Android's Credential Manager, the blocking screen), checked at every start and every return to KeltKey, because all its keys require a screen lock. While KeltKey still holds a passkey or a TOTP code, the gate adds a red note that Android destroyed all KeltKey keys when the lock was removed, so the existing passkeys and codes no longer work (see [How you can lose your passkeys and TOTP codes](README.md#how-you-can-lose-your-passkeys-and-totp-codes)).
- While KeltKey is turned off as a passkey provider after the setup, **and while KeltKey's notifications are off** (no card for that), the *Settings* item of the navigation bar carries a red badge, and while KeltKey is turned off the *Passkeys* and *Codes* views show a red card above the list with **Open passkey settings**, which opens Android's passkey settings, as the button on the setup step and the Settings tab does. Closing the card hides it until the next fresh start of KeltKey; the badge stays until KeltKey is turned on again and its notifications are on.
- The **Info** page, opened by the (i) button in the top bar of every main tab, is help only. Its title shows the (i) icon before "Info". Its top tabs are *KeltKey*, *Passkeys* and *Codes*; (i) always opens *KeltKey*, and back returns to the main tab (i) was tapped on. Every tab shows the logo, its intro, then the red *Warning: no backup* section, collapsed, with only its heading in the header and the welcome page's warning inside (no backup, what destroys the keys, what is safe, and where to go for syncing), ending in the date you confirmed it on, followed by the statement you confirmed, with a checkmark, exactly as you accepted it and in the language you accepted it in; then the rest of its content. The intro of *KeltKey* is the welcome page's: the tagline and the *Why* section (that KeltKey thereby protects the keys about as well as a physical security key, because they cannot leave StrongBox or the TEE, and that they therefore cannot be exported, synced or backed up); after the warning come the plain headings *Passkeys* and *Codes*, each with a short text that ends in a link to that tab. *Passkeys* goes on with *Creating a passkey on this phone* (the steps, with webauthn.io for a first try) and *Creating a passkey from a computer*, both plain text with a heading; *Codes* goes on with *Adding a code*; the word *Settings* in the *Codes* intro is a link that opens the Settings tab. *KeltKey* ends with the block *Version*: the heading, the build line "Build: …" (see [Developer and signed builds](#developer-and-signed-builds)) and the line "System log: no messages (normal version)" or "System log: with diagnostic messages (version for testing and troubleshooting)" (see [Dev and release builds](#dev-and-release-builds)); in the *Privacy policy* the quoted "Version" of the *System log* section is a link that scrolls to this block; then the heading *Legal*: the copyright line "© 2026 Joachim Keltsch · MIT License", the collapsed *Privacy policy* (the full policy in the app's language, with the binding-version notice except on the German version; *Show German version* opens the German text on its own screen; in a build not signed with a listed certificate, only the stub) and the collapsed *Open-source licenses* section. The *Codes* tab and the *Codes* section stay while TOTP codes are off. There are no *Show passkeys* or *Show codes* buttons. On a phone without Android's Credential Manager, KeltKey shows only a message that it cannot be used at the moment.
- The **Settings** tab, the third item of the navigation bar, has six sections, *Passkey provider*, *Attestation*, *Site icons*, *TOTP codes*, *Start view* and *Hardware capabilities*. Each is one collapsible header showing its heading: tapping it expands or collapses the section's explanation, and the section's controls always follow below the header. *Passkey provider*: below the header, the provider status row, the same as on the setup step: a check-circle icon with *Passkeys turned on.* while KeltKey is turned on; a warning icon with *Passkeys turned off. Turn on KeltKey in Android's passkey settings.* and then **Open passkey settings** while it is turned off; a question-mark icon with *Passkeys: status unknown. Make sure KeltKey is turned on in Android's passkey settings.* and then **Open passkey settings** while its status is unknown (the developer build says *KeltKey Dev* in the last two); then, after a gap while that button is shown, the notification status row: a check-circle icon with *Notifications turned on.* or a warning icon with *Notifications turned off. KeltKey cannot tell you when an app wants a passkey.* and then **Turn on notifications**, which shows Android's permission dialog while Android still allows it and otherwise opens Android's notification settings for KeltKey. The explanation holds a short introduction, the setup steps, the service-limit hint and why KeltKey needs notifications, and ends with **Open passkey settings** while KeltKey is turned on and **Open notification settings** while notifications are on. *Attestation*: the explanation holds the two attestation paragraphs; the control is the *Send attestation when a site asks for it* switch, off after installation. *Site icons*: the explanation says what the *Confirm before downloading a site icon* switch does, followed by the row *Passkeys without a site icon* with their number and **Show**, hidden while no passkey lacks an icon; the control is that switch. *TOTP codes*: a very brief explanation and the *Enable TOTP codes in KeltKey* switch. *Start view*: *Passkeys* | *Codes*. *Hardware capabilities*: the explanation says how KeltKey tests what the phone's StrongBox can keep (*Retest* does not repeat the TEE test); below the header, read-only rows *Passkeys*, *Codes (SHA-1)*, *Codes (SHA-256)* and *Codes (SHA-512)*, each with its state (*Supported*, *Not supported*, *Not tested yet* or, while the probe runs, *Testing…*), and the **Retest** button (TalkBack: "Test StrongBox support again"), disabled while the probe runs. In the insecure test build, a row whose TEE test key Android put into software shows a red crossed-out padlock and *Software*; the rows have no tap action. Each section is an outlined card holding the collapsible header with its controls below. Only the *Start view* control is shown disabled while TOTP codes are off, and its header still expands; *Hardware capabilities* is never disabled and shows all four states also while TOTP codes are off.
- The passkey list, the *Passkeys* view of the bottom navigation bar, shows one **two-line row** per passkey: the site's icon at full size — straight on the card in the light theme, over a disc in the text colour in the dark theme, so the icon's own transparency decides its shape — or the KeltKey icon on its white disc where none was found, and the passkey's **display name** with the `verified` icon after it where that passkey was registered with an attestation statement, the account name below it; tapping the row opens the passkey's **detail card** on its own screen. The display name is computed once at registration (`login.example.com` reads as `example.com`, or the name the site supplied, which keeps the tenant visible for multi-tenant services) and stored with the passkey. It can be changed with the **pencil** on the detail screen; an empty name restores the computed default. A passkey whose key, kept in the phone's StrongBox or TEE, is gone — see [How you can lose your passkeys and TOTP codes](README.md#how-you-can-lose-your-passkeys-and-totp-codes) — is recognisable in the list alone: its name is **struck through**. On the detail screen a **tap on the site icon** downloads it again, after a confirmation unless *Confirm before downloading a site icon* is off (network-on-request M3); after passkeys were created, a Snackbar when KeltKey next resumes opens the list of missing site icons (M2), and a broken passkey also shows a red **prohibition sign** over its icon in the list. The list is sorted alphabetically by display name, ignoring case and accents, then by account name, then by creation time. Once there is at least one passkey, a **search field**, *Search passkeys*, sits between the top bar and the list and stays put while the list scrolls: it filters as you type, from the first character, on the display name and the site's domain only — not the account name — ignoring case and accents; the ✕ clears it, and a search without hits says *No passkeys match "…"*. The detail card holds everything else: the status pills, and a table of *Created*, *Last used*, *Sign counter*, *Attestation tag* (the plain tag) and the real *URL* (the full rpId, not the shortened name). The detail screen's top bar carries the display name as its heading, with a back arrow at the left and the actions for the passkey's state at the right. Each **pill is tappable** and explains, in a sentence or two, what the state it shows means; the explanation has no button and vanishes on a tap anywhere. The **Attested** pill keeps one label but explains itself differently depending on whether KeltKey's statement went to an app caller on the phone or was handed to the browser, which may or may not have passed it on to the site. In the insecure test build, the level pill of a key kept in software reads **Software**, with a red crossed-out padlock, and explains that the phone's hardware does not protect the key, on a passkey's and a code's detail screen alike. The red pill of a destroyed passkey reads **Broken** and explains itself; below the card, the detail screen of such a passkey shows the open box *Recovering this passkey* with the recovery steps.
- Moving a passkey to the **trash** — by the red *Move to trash* icon in the detail screen's top bar or by swiping its row towards the start — needs no confirmation. It leaves the list of passkeys for a **Trash (N)** section below them — collapsed until you tap its header, most recently deleted first, and covered by the search — where it is shown dimmed, with an `auto_delete` mark at the row's end; it is not offered for sign-in. Swiping it towards the end there, or *Restore* on its card, undoes this. After **30 days** KeltKey deletes it for good the next time it runs (at start, in the foreground, or on a sign-in request); swiping it towards the start in that section, or *Delete now* on its card, does so at once, after a fingerprint or screen-lock confirmation; a swiped row stays swiped out while the confirmation is open and slides back if it is cancelled. A broken passkey is removed at once, by its *Delete now* icon or a swipe towards the start, in that section too, because only its leftover entry remains. The detail card of a passkey in the trash shows an *In trash* pill and no pencil, and its `Scheduled deletion:` row says when it goes (`none` for every other passkey). Registering the same account again replaces its passkey in the trash.

### Passkeys in apps

- When an app (not a browser) signs in with a passkey, the biometric prompt reads *Sign in and download list of allowed apps for ‹site›*; when it creates one, *Create passkey and download list of allowed apps for ‹site›*. After the confirmation the transparent activity shows *Downloading the list of allowed apps from ‹site›…* with **Cancel** while it downloads the site's list, then signs or creates only if the list names the app; *Cancel* or back ends the request and nothing is signed or created. Browsers keep their prompt titles and download nothing. If keystore2 dropped the confirmed operation while the download ran (a pruned operation), KeltKey asks for the fingerprint or screen lock once more, without a second download.
- An app that the site's stored list does not name is offered nothing. If KeltKey holds a passkey for that site, it adds the site to that app's pending list and shows **one notification per app**: *‹App› wants to use passkeys for N sites.* with **Check** (*more than 64* beyond the 64 sites it keeps). The text is the same for every N; from 2 sites the notification's small icon is a warning sign. It alerts (sound and vibration as the channel says, and the pop-up) at every request of the app, also for a site already counted and when it comes back after a swipe; only the update after the Check dialog is silent. A swiped-away notification comes back, with N unchanged, at the app's next request. While notifications are off, nothing is counted, stored or shown.
- A browser that is not on the trusted-browser list is offered nothing. If KeltKey holds a passkey the request could use, it shows a notification with the text of the untrusted-browser error (*KeltKey does not accept passkey requests from the browser "‹package›", …*): one per request, alerting like the per-app notification, with no button; it has no tap action; it can be swiped away. While notifications are off, nothing is shown.
- **Check** (or a tap on the notification) opens the Check dialog over the main screen: the app's name, the list of its sites, what an app check downloads, from 2 sites a hint that apps rarely ask for more than one site, and from 4 sites, instead of the hint, the warning that the app may be probing which accounts you have. **Download** downloads the list of allowed apps from every listed site (at most 4 at a time) and shows one result per site: the app can now use the passkey there, the site does not name the app, or the list could not be downloaded; a site whose list could not be downloaded stays pending and is in the app's next notification. **Reject** removes the listed sites from the app's pending list, with no stored rejection, so the app's next request starts a new notification at 1. Back or a tap outside changes nothing. **Download** and **Reject** act only on the sites listed when the dialog opened: a site that an app asks for while the dialog is open stays pending and is notified again.
- The notification channel *Passkey requests from apps* belongs to the user: it is created with high importance (sound, and the notification pops up over the open app), and KeltKey never changes it afterwards. It carries both the per-app notification and the notification for a browser not on the list, so lowering, silencing or turning it off applies to both. Lower it (no pop-up), make it silent or turn it off in Android's notification settings (long-press the notification, or **Open notification settings** on the Settings tab); a turned-off channel counts as notifications off.

### TOTP codes

A bottom navigation bar has three items, **Passkeys**, **Codes** and **Settings**. KeltKey opens on its **start view**, *Passkeys* after installation; the Settings section *Start view* switches it to *Codes*. **Enable TOTP codes in KeltKey**, in the Settings section *TOTP codes* and on after installation, turns TOTP codes off and on: while it is off, the *Codes* tab is hidden, KeltKey opens on *Passkeys*, shared pictures and links are dropped, and the stored codes and their keys stay untouched until you turn it on again. The round **+** button opens the camera screen, which scans a site's `otpauth://totp/…` QR code or a Google Authenticator export (also one spread over several QR codes); *Use text instead* opens a form for typing the secret key, issuer, username, an optional domain, algorithm (SHA-1, SHA-256, SHA-512), digits and period. *Use a picture instead*, on the camera and the text screen, opens Android's photo picker, which needs no permission, for a screenshot or photo of such a QR code or for the pictures of an export (up to 20 at once). KeltKey also takes pictures that another app shares with it (*Share* › KeltKey) and opens tapped `otpauth://` and `otpauth-migration://` links. After a code or an export read from a picture, KeltKey reminds you to delete the picture, because it still holds the secret key. For a single code, that reminder stands in the dialog *Code saved*, which also offers, where the code names a picture address or a domain-like issuer, *Set the domain to …* and then *Download the icon from …*, both unticked, with *Skip* and an action button that reads *Apply*, or *Download* while the icon is ticked (network-on-request M15). The camera permission is asked for only on the camera screen; while it is permanently denied, "+" opens the form and the camera screen offers *Open camera settings*. Counter-based codes (HOTP) are refused. For each of the four kinds of key, passkeys and codes with SHA-1, SHA-256 and SHA-512, KeltKey keeps a **StrongBox state**: *Not tested yet* after installation, then *Supported* or *Not supported*. The first passed self-test sets *Supported*; the first failed self-test or final StrongBox error sets *Not supported*. After that no result changes the state, and a temporary Keystore error never does. At the first start a **background probe** finds the states with test keys that need no confirmation and are deleted afterwards; a banner *Testing StrongBox support: 1 of 4* on the main tabs shows its progress and blocks nothing. After an Android update the probe tests again every kind that was *Not supported*; a kind whose test ended with a temporary error is tested again at the next start. The Settings section **Hardware capabilities** lists the four states and has **Retest**, which sets all four to *Not tested yet* and runs the probe again; it touches no existing key. A single code (scanned, typed, from a picture or from a link) goes into StrongBox unless its algorithm is *Not supported*, otherwise into the TEE, never into both. After your fingerprint, face or screen-lock confirmation KeltKey **self-tests** the new key: it compares the key's code with one it computes in software from the secret, which it keeps in memory only until a key passed this test and then wipes. If a StrongBox key fails, KeltKey deletes it, shows no code from it, says *StrongBox failed for this key. Confirm again so that the key is kept in the TEE instead.* and asks for a second confirmation for a new TEE key; if a TEE key fails, the code is refused. The secret is also wiped, and nothing is saved, when you cancel the prompt, leave the screen, or KeltKey goes to the background while no prompt is open. The **check screen** shows the tested key's code with **Confirm**, which saves the entry, and **Cancel**, which deletes the key and saves nothing; an expired code offers *Show new code*. Tapping the shown code copies it, exactly as on an open row; there is no separate copy button. A code from an `otpauth://` link, also one scanned with the camera app, goes through the check screen exactly like a scanned code, with *Confirm* and *Cancel*. An export is added only after the **import screen**: KeltKey first reads every QR code of the export, from the camera, pictures, shares or links, and shows how many are still missing; then it lists the names of the codes it will import and of the entries it will not import, with the reason (HOTP, unknown type, unsupported algorithm or number of digits, invalid secret key). *Import N codes* asks for one fingerprint, face or screen-lock confirmation for the whole export, and only then are the keys created: each goes into StrongBox while its algorithm is *Supported* and into the TEE while it is *Not supported*, with no self-test. *Cancel*, back, a cancelled confirmation or going back to the Codes list adds nothing and wipes the secrets. If an algorithm of the export is still *Not tested yet*, *Waiting for the StrongBox test…* shows before the import screen; if the probe ends without a state for it, KeltKey adds nothing from the export and asks you to add it again later. An icon after each entry's name shows where it came from: a camera (*Camera*), a picture (*Gallery*), the share symbol (*Shared*, for a shared picture and for a link alike), a keyboard (*Typed*), or two arrows (*Imported*) for every entry from an export, whichever way the export arrived; the management screen shows the same origin as a pill and in its *Origin* row. **Every code needs its own fingerprint, face or screen-lock confirmation**: tapping a row asks for it and then shows the code in that row. Every row with a key shows a thin bar along its bottom edge that shrinks until the current code expires, in a muted colour while the row is closed and also in the trash, in its full colour on the open row; a row whose key is destroyed has none; with TalkBack, the row opens with its code at once, and as soon as the code is on screen and KeltKey's window is back, KeltKey moves TalkBack's focus to the opened row, and to the check screen's code after each of its prompts, so TalkBack reads the code; if the move does not land, KeltKey announces the code; after a save the list shows the new row, clearing a search that hides it and jumping to the row if it is off screen, and TalkBack's focus moves to it; an open row and the check screen's code read only the code; closed rows read no time left. The row closes at expiry, on a tap elsewhere and when KeltKey goes to the background. Tapping the open row copies its code, the row's only action while it is open (its copy icon is a symbol, and a long press and "…" work on the closed row); the code goes on the clipboard as a sensitive clip; KeltKey clears its own clip one period after the code expired, or as soon as you show another code, but only while KeltKey is in front (see [Security model](#security-model)). Codes moved to the trash go to the Codes view's own *Trash* section and can still show their code there, with a warning to turn off 2FA at the site first; *Delete now* asks for a confirmation. A code whose key is gone (for example after removing the screen lock) is shown as broken like a passkey, and tapping it shows *Key destroyed*; its management screen shows the open box *Recovering this code* with the recovery steps instead of *Where copies of this key may exist*. A long press or "…" opens the code's management screen: rename, security level, origin, parameters, dates, and an optional domain; its site icon is downloaded only by a tap on the icon (network-on-request M3) or with the *Edit domain* dialog's *Download the icon from …* tick (M7). When several codes share both name and account, each of them, the oldest included, shows its creation time in local time as `20261109T22:16:05`: in the list at the end of the account line, on the management screen on its own line below the account; TalkBack reads it as a date and time. **There is no backup and no export of TOTP codes**: also add the code to another device while the site still shows its QR code, or keep the site's recovery codes.

**Countdown tones** help TalkBack users follow a code's time without having it read out. There are three tones with the same meaning everywhere: a short high blip means 20 s or more left, a short medium blip means 10 s left, and a longer low beep means the period is over. On the Codes list they follow a 30 s grid (high at :10 and :40, medium at :20 and :50, low at :00 and :30); while a code is shown, on an open row or the check screen, they play at each full 10 s before that code's own expiry instead, so a 60 s code gives high at 50, 40, 30 and 20 s. A tone that cannot play on time is skipped, never delayed. The tones play only while TalkBack is on and KeltKey is in front, at the accessibility volume, which silent mode does not mute; sighted users hear nothing.

### Screen graphs

KeltKey shows the first gate that applies, and only after the last one the start view:

```mermaid
flowchart TD
    open["KeltKey opens"] --> insecure{"Insecure build, notice not dismissed?"}
    insecure -->|"yes"| notice["Insecure notice"]
    insecure -->|"no"| tee{"Insecure build or TEE test passed?"}
    notice -->|"Continue"| tee
    tee -->|"testing"| teeTesting["TEE gate: testing"]
    teeTesting -->|"passed"| cm
    teeTesting -->|"failed"| teeGate["TEE gate"]
    tee -->|"failed in this process"| teeGate
    tee -->|"yes"| cm{"Credential Manager?"}
    cm -->|"no"| blocked["Blocking screen"]
    cm -->|"yes"| lock{"Screen lock set?"}
    lock -->|"no"| lockGate["Screen-lock gate"]
    lockGate -->|"Set screen lock, return"| lock
    lock -->|"yes"| welcome{"Welcome accepted?"}
    welcome -->|"no"| welcomePage["Welcome page"]
    welcomePage -->|"Continue"| setup
    welcome -->|"yes"| setup{"Setup done or turned on?"}
    setup -->|"no"| setupStep["Setup step"]
    setupStep -->|"turned on"| notif
    setupStep -->|"Continue, status unknown"| notif
    setup -->|"yes"| notif{"Notifications step answered or notifications on?"}
    notif -->|"no"| notifStep["Notifications step"]
    notifStep -->|"Allow / Not now / back"| start
    notif -->|"yes"| start{"Start view"}
    start -->|"Passkeys, also while TOTP codes are off"| passkeys["Passkeys tab"]
    start -->|"Codes"| codes["Codes tab"]
    gateNote>"Back on a gate screen leaves the app"]
```

The navigation bar switches between the main tabs; (i) opens the Info page, and the "turned off" card leads to Android's passkey settings:

```mermaid
flowchart TD
    subgraph tabs ["Navigation bar: Passkeys · Codes (only while TOTP codes are on) · Settings"]
        P["Passkeys tab"]
        C["Codes tab"]
        S["Settings tab"]
    end
    subgraph info ["Info page"]
        IK["Info: KeltKey tab"]
        IP["Info: Passkeys tab"]
        IC["Info: Codes tab"]
    end
    GP["German privacy policy"]
    P -->|"(i)"| IK
    C -->|"(i)"| IK
    S -->|"(i)"| IK
    IK <-->|"tab"| IP
    IP <-->|"tab"| IC
    IK <-->|"tab"| IC
    IK -->|"Passkeys heading"| IP
    IK -->|"Codes heading, also while TOTP codes are off"| IC
    IK -->|"Show German version"| GP
    GP -->|"back"| IK
    info -->|"back"| origin["The tab (i) was tapped on"]
    P --> card["“Turned off” card on Passkeys and Codes"]
    C --> card
    card -->|"Open passkey settings"| android["Android's passkey settings"]
    android -->|"return with KeltKey turned on"| gone["Card and badge removed"]
    card -->|"close"| hidden["Card hidden until the next fresh start"]
    P -->|"passkey row"| detail["Passkey detail"]
    detail -->|"back"| P
    C -->|"long press or “…”"| manage["Code management"]
    manage -->|"back"| C
    tabs -->|"back"| leave["Leave the app"]
```

A code reaches KeltKey by the camera, typed text, a picture, a share or a link; a single code is saved only after the check screen, an export only after the import screen:

```mermaid
flowchart TD
    list["Codes list"] -->|"+"| cam["Camera screen"]
    list -->|"+, camera permanently denied"| text["Text screen"]
    cam -->|"Use text instead"| text
    text -->|"Use camera instead"| cam
    cam -->|"Use a picture instead"| picker["Android's photo picker"]
    text -->|"Use a picture instead"| picker
    cam -->|"single code scanned"| check["Check screen"]
    text -->|"single code typed"| check
    cam -->|"part of an export, more missing"| cam
    cam -->|"last part of an export"| import["Import screen"]
    picker -->|"pictures picked"| result["Result screen"]
    share["Share › KeltKey"] -->|"pictures shared"| result
    migration["otpauth-migration:// link"] --> result
    result -->|"a single code from one picture"| check
    result -->|"last part of an export"| import
    import -->|"Import, confirmation"| report["Import report"]
    report -->|"Done"| list
    import -->|"Cancel, back or confirmation cancelled"| list
    otpauth["otpauth:// link"] -->|"single code"| check
    check -->|"StrongBox self-test failed, second prompt"| checkTee["Check screen with the TEE key"]
    check -->|"Confirm"| after["Code saved"]
    checkTee -->|"Confirm"| after
    after --> list
    check -->|"Cancel"| list
    checkTee -->|"Cancel"| list
    anyAdd["Any add screen"] -->|"back"| list
    dropNote>"Shares and links are dropped while a gate is shown or TOTP codes are off"]
```

## Updating the privileged-browser list

`app/src/main/res/raw/privileged_apps.json` is a verbatim copy of Google's list, <https://www.gstatic.com/gpm-passkeys-privileged-apps/apps.json>. Like the Public Suffix List, it is kept current by the workflow `update-pinned-lists.yml` (spec `pinned-list-updates`):

- **Every Monday** (and on *Run workflow*) it downloads both lists and compares each byte for byte with the copy on `main`. On a difference it pushes one commit with the new file(s), unchanged, to the branch `list-update/pinned-lists`, based on `main`, and opens an issue with the commit's subject as its title. The issue is the notification: GitHub e-mails it to everyone who watches the repository's issues.
- **The title tells the urgency.** `CRITICAL:` when a browser's package name and certificate fingerprint are no longer on the list (removed, or the fingerprint changed), or stay on it only for `userdebug` builds (which androidx.credentials ignores on production phones): once the app ships this list, KeltKey refuses that browser. `IMPORTANT:` when the Public Suffix List has new rules. No prefix otherwise (new browsers, removed rules, comments). The issue and the commit message list every added and removed entry.
- **What to do with the issue:** someone other than the code owner who will approve the pull request, for example another maintainer or a coding agent, opens it with the issue's link (GitHub fills in the title) and writes `Closes #‹issue›` into its description. A pull request's author cannot approve it, and every change to `main` needs a code owner's approval (`.github/CODEOWNERS`), so a pull request that the only code owner opens cannot be merged. A code owner then reviews the entries, approves once CI is green, and merges; GitHub deletes the branch after the merge. Without `Closes #‹issue›`, close the issue afterwards.
- **A newer download while the branch waits** deletes the branch and pushes it anew with one commit, and the same issue gets the new title and entries. Deleting the branch closes a pull request opened from it; open a new one. Commits pushed to the branch by hand are lost then. An unchanged download changes nothing.
- **A failure** (a source that cannot be downloaded, or a file that is not a valid list, such as JSON that does not parse or a Public Suffix List without its section markers) fails the run, and nothing is pushed for that list; the other list is still updated, unless a branch is already waiting, which then stays as it is.
- **The job** has no secret, runs no action and has only `contents: write` and `issues: write`; it creates no pull request, so *Allow GitHub Actions to create and approve pull requests* stays off. Its scripts are `.github/workflows/update-pinned-lists/update-pinned-lists.sh` and `compare-pinned-lists.py`; their test, `update-pinned-lists-test.sh` in the same folder, runs in the job `pinned-lists` of `tests.yml` when a file in that folder changes, and by hand.
- In a public repository, GitHub turns off scheduled workflows after 60 days without activity in the repository; turn it on again under *Actions*.

**By hand**, for example when the workflow fails:

```sh
curl -fsSL -o app/src/main/res/raw/privileged_apps.json https://www.gstatic.com/gpm-passkeys-privileged-apps/apps.json
```

Then commit the file.

## Updating the Public Suffix List

`app/src/main/res/raw/public_suffix_list.dat` is a verbatim copy of the [Public Suffix List](https://publicsuffix.org/), its ICANN and private sections, from <https://publicsuffix.org/list/public_suffix_list.dat>. The proof of possession (see [Developer and signed builds](#developer-and-signed-builds)) reads the same file; its test uses a fixed list of its own. The weekly workflow of [Updating the privileged-browser list](#updating-the-privileged-browser-list) keeps it current; an update with new rules is `IMPORTANT:`, because once the app ships it, KeltKey refuses a new public suffix as rpId, except for a website on exactly that host (spec `public-suffix-list`). The pull request's `./gradlew testDevDebugUnitTest` fails if a rule of the new list cannot be read.

**By hand:**

```sh
curl -fsSL -o app/src/main/res/raw/public_suffix_list.dat https://publicsuffix.org/list/public_suffix_list.dat
```

Then run `./gradlew testDevDebugUnitTest` and commit the file.

## Translations

- [`i18n/TRANSLATION_KEYS.md`](i18n/TRANSLATION_KEYS.md) — the message catalog: every user-visible message with its English text and the context a translator needs.
- [`i18n/LANGUAGES.md`](i18n/LANGUAGES.md) — the registry of maintained languages and their conventions.
- [`.kiro/steering/keltkey-i18n.md`](.kiro/steering/keltkey-i18n.md) — how to add a language and how to add, change or remove a string.

`TranslationCatalogTest` fails the build when the catalog, the registry or a translation drifts from `values/strings.xml`.

## Testing

`./gradlew testDevDebugUnitTest` runs the JVM unit tests (WebAuthn/CBOR encoding, attestation checks, request/response JSON, public-suffix matching, the translation catalog): the shared tests in `app/src/test/` and the dev build's in `app/src/testDev/`. `./gradlew testInsecureUnitTest` runs the shared tests and the insecure build's in `app/src/testInsecure/`. There are no instrumented tests: on-device behaviour is checked by hand by the maintainer on a Pixel 7, and a part of it also by the emulator suite (see [Emulator checks on GitHub](#emulator-checks-on-github)). Every check and its latest result is in the [tests log](TESTS.md); the full procedure of each check is in the `device-test.md` of its spec folder.

## Deleting old workflow runs

The workflow *cleanup-runs* deletes finished runs of every workflow of this repository. It starts only by hand: in the *Actions* tab, choose *cleanup-runs* and *Run workflow*. It deletes the runs that are at least *Minimum age of a run in days* old (2 by default) and have one of the chosen outcomes; a run that has not finished is never deleted. It has the permissions `contents: read` and `actions: write` and uses no secret.

- *Delete succeeded runs*: *No* (the default) deletes no succeeded run; *Yes, keep the reference builds* deletes the succeeded runs except the reference builds; *Yes, including the reference builds* deletes every succeeded run.
- *Delete aborted (cancelled) runs*, on by default.
- *Delete failed runs*, on by default: every finished run that neither succeeded nor was aborted.

A reference build is a *build-apk* run that [emulator-checks](#emulator-checks-on-github) can use: a successful manual run with the five artifacts the suite takes, none of them expired. Both workflows decide this with the same code, [`.github/scripts/reference_builds.py`](.github/scripts/reference_builds.py); *emulator-checks* then takes the run its number names, or the newest one on its branch. *cleanup-runs* keeps every reference build, on any branch and of any age. When GitHub deletes a run's artifacts at the end of their retention period (90 days by default), the run stops being a reference build and is deleted like any other succeeded run. With *Yes, keep the reference builds*, the summary lists under *Skipped: reference builds* the runs that were old enough to delete and were kept. When the reference builds cannot be listed, the run fails before it deletes anything.

## Specs

Each feature was specified and built from a spec folder under [`.kiro/specs/`](.kiro/specs/): requirements, a design with its decision log, tasks and, where needed, a device test. Specs and checks refer to features by these goal numbers:

| Goal | Feature | Spec folder |
|---|---|---|
| 0 | Coexistence with password managers (research) | [`docs/research/android-credential-provider.md`](docs/research/android-credential-provider.md) |
| 1 | Passkeys on the phone (Credential Manager provider) | `on-device-passkeys` |
| 1a | `credProps`, sign counter, KeltKey icon in the passkey sheet | `device-test-polish` |
| 1b (3b in the tests log) | Two-line passkey rows, detail card, tappable pills | `passkey-list-polish` |
| 1d | Site icon and editable display name | `favicon-display-name` |
| 1e | Manual site-icon refresh | `favicon-manual-refresh` |
| 1f | Passkey trash | `passkey-trash` |
| 1g | Welcome gate and Info page | `welcome-gate-info-page` |
| 1h | Stored acceptance | `store-accepted-condition-text` |
| 1i | Setup step, Settings tab and Info tabs | `setup-settings-info-tabs` |
| 2 | `android-key` attestation | `android-key-attestation` |
| 3 | Security key for a computer (hybrid; no code of its own) | — |
| 3a | Attestation for a computer, attestation tag per passkey | `ctap2-attestation-state` |
| 6, 6a, 6b | Translations | `i18n`, `i18n-add-languages`, `i18n-more-languages` |
| 7 | TOTP codes in StrongBox or the TEE | `totp-codes` |
| 7a | Confirm every import | `import-confirmation` |
| — | App ID `app.keltkey` | `app-id` |
| — | StrongBox self-test, probe, countdown on every row | `strongbox-self-test` |
| — | TalkBack's focus after the prompt | `talkback-focus-after-prompt` |
| — | The saved code in view | `saved-code-in-view` |
| — | Status bar contrast | `status-bar-contrast` |
| — | App privacy policy in the app | `app-privacy-policy` |
| — | Internet access only on request | `network-on-request` |
| — | The privacy policy only in a signed build | `signed-build-policy` |
| — | Fork-ready builds | `fork-ready-builds` |
| — | Builds with and without logging | `release-without-logging` |
| — | TEE hardware gate | `tee-hardware-gate` |
| — | Downloads through OkHttp, no private-network hosts | `okhttp` |
| — | Refuse an rpId that is a public suffix | `public-suffix-list` |
| — | App checks on use | `app-check-on-use` |
| — | Dependency verification and repository filtering | `dependency-verification` |
| — | Weekly updates of the pinned lists | `pinned-list-updates` |
| — | Post-build signing: Gradle never gets the dev key | `post-build-signing` |
| — | The signing jobs as a JavaScript action | `sign-javascript-action` |
| — | A test workflow that runs each test when its files change | `ci-test-workflow` |
| — | Workflow scripts in per-workflow folders | `workflow-script-folders` |
| — | Dependency-verification metadata in build-apk.yml | `verification-in-build-apk` |
| — | Reviewed versions of okhttp and CameraX | `reviewed-versions` |
| — | Code scanning with CodeQL, advanced setup | `codeql-advanced` |
| — | CI release build for Google Play | `play-release-build` |
| — | Google Play build started by hand, with a release link | `prepare-play` |
| — | The Cloud HSM key as the only Play upload key | `cloud-hsm-cleanup` |
| — | The Play version from the run number alone | `drop-run-base` |
| — | The upload certificate decided by the state of PLAY_UPLOAD_HSM_CERTIFICATE | `certificate-by-state` |
| — | Globally reachable addresses only; no passkeys for browsers not on the list | `global-addresses-and-unlisted-origins` |
| — | The insecure test build | `insecure-build` |
| — | Two checkboxes for the manual build-apk run | `build-apk-inputs` |
| — | Dependency verification for the test apps | `test-app-verification` |
| — | A permanent emulator suite for the device checks | `emulator-checks` |
| — | The slot occupier's folder is `tools/test-apps/slots` | `rename-slots-folder` |
| — | The test apps from build-apk | `build-test-apps` |
| — | No verification canary in the write mode | `canary-not-in-write-mode` |
| — | Kotlin stays below 2.5 until CodeQL supports it | `codeql-kotlin-hold` |
| — | Emulator checks in shorter jobs, with the test apps from build-apk | `emulator-checks-split` |
| — | The emulator's image from a cache, and download errors named | `emulator-image-cache` |
| — | The build-apk run of the emulator checks by its number, or the newest one | `emulator-checks-run-number` |
| — | The picture reader's second try | `picture-reader-second-try` |
| — | The network's NAT64 prefixes in the address rule | `nat64-network-prefix` |
| — | The Play upload key in Google Cloud HSM | `cloud-hsm-signing` |
| — | cleanup-runs keeps the build-apk runs that emulator-checks can use | `cleanup-keeps-reference-build` |
| — | A check of the Google Cloud setup of the Play upload signing | `check-play-signing` |
| — | The SHA-256 values in the Play release text | `release-text-hashes` |
| — | The Play signing project in its own Google Cloud organisation, with alerts and reviewer access | `play-signing-organisation` |
| — | The check of the Play signing setup also reads the organisation, weekly | `check-organisation-reads` |
| — | The warnings in the build handled: lint and Kotlin warnings fail the build, the secret field's masking, resource shrinking, the text screen's secure window | `build-warnings` |

## Third-party components

The trash icons (`app/src/main/res/drawable/ic_auto_delete.xml`, `ic_delete_forever.xml`, `ic_restore_from_trash.xml`), the ten icons for TOTP codes and passkeys (`ic_pin.xml`, `ic_passkey.xml`, `ic_content_copy.xml`, `ic_more_horiz.xml`, `ic_photo_camera.xml`, `ic_photo_library.xml`, `ic_share.xml`, `ic_keyboard.xml`, `ic_install_mobile.xml`, `ic_verified.xml`) the warning icon `ic_warning.xml`, the question-mark icon `ic_help.xml` and the crossed-out padlock `ic_no_encryption.xml` are [Material Symbols](https://github.com/google/material-design-icons) by Google, under the [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0).

QR codes are decoded with [ZXing](https://github.com/zxing/zxing) (`com.google.zxing:core`) and the camera is driven by [CameraX](https://developer.android.com/jetpack/androidx/releases/camera), both under the [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0); CameraX's `camera-core` includes code from libyuv under the BSD 3-Clause License.

Downloads (site icons, code pictures, lists of allowed apps) use [OkHttp](https://square.github.io/okhttp/) (`com.squareup.okhttp3:okhttp`) with [Okio](https://square.github.io/okio/), both under the [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0). KeltKey uses OkHttp because, unlike `HttpsURLConnection`, it lets KeltKey supply the name lookup, so a connection without a proxy goes only to the addresses KeltKey checked (address pinning, against DNS rebinding). OkHttp's copy of the Public Suffix List is left out of the APK, because KeltKey uses no OkHttp feature that reads it; `checkDevAssets`, `checkInsecureAssets` and `checkReleaseAssets` fail the build if it is packaged.

The Public Suffix List (`app/src/main/res/raw/public_suffix_list.dat`, [publicsuffix.org](https://publicsuffix.org/)) is under the [Mozilla Public License 2.0](https://www.mozilla.org/MPL/2.0/); it is shipped unchanged, so the file is its own source form.

The Info page's *KeltKey* tab shows, under *Open-source licenses*, the license texts, every open-source component the app ships with its license, and the contents of their NOTICE files. The list is generated at build time by the [AboutLibraries](https://github.com/mikepenz/AboutLibraries) Gradle plugin; the app contains no AboutLibraries library.

- **Licenses with a copyright line of their own** (MIT and the BSD licenses, whose text names the copyright holder of a single product): every component under such a license gets its own entry, headed "‹license› · ‹component›", with the original license file from its artifact (`.jar`, `.aar` or a `.jar` inside an `.aar`). The build copies the file byte for byte into the raw resource `third_party_licenses.json`, next to `third_party_notices.json`, and fails when such a component's artifact has no such file. The texts for these licenses under `app/aboutlibraries/licenses/` exist only for AboutLibraries' offline mode and are never shown.
- **The one exception is libyuv in `camera-core`:** camera-core's artifact contains no libyuv license file. libyuv's license is checked in as `app/aboutlibraries/licenses/BSD-3-Clause.json` and shown in its own line, "libyuv (in Camera Core)".
- **The Apache License 2.0** text is shown once for all its components.
- **The Mozilla Public License 2.0** text, like the Apache License's, names no product's copyright holder and is shown once.

The collecting logic is in `buildSrc` (`LicenseFiles.kt`); the app's unit tests compile and test it too.
