---
inclusion: auto
name: keltkey-build-env
description: How to get a working Android build in a fresh Kiro sandbox. Use before running any Gradle task, or when a Gradle invocation fails with a missing SDK or an unwritable Gradle home.
---

# Build environment

A fresh Kiro sandbox ships **no Android SDK**, and `$HOME` (`/root`) is **read-only**. Gradle
therefore fails twice over until the SDK is installed and redirected: once for the missing SDK,
once for the default `~/.gradle`. Install the SDK before running any Gradle task — do not report
a build as unverifiable.

## Install the SDK

```sh
SDK=/projects/sandbox/.android-sdk
mkdir -p "$SDK/cmdline-tools"
curl -sL -o /tmp/clt.zip \
  https://dl.google.com/android/repository/commandlinetools-linux-15859902_latest.zip
unzip -q /tmp/clt.zip -d /tmp/cltx && mv /tmp/cltx/cmdline-tools "$SDK/cmdline-tools/latest"

export ANDROID_HOME="$SDK" ANDROID_USER_HOME=/projects/sandbox/.android
yes | "$SDK/cmdline-tools/latest/bin/sdkmanager" --licenses
"$SDK/cmdline-tools/latest/bin/sdkmanager" --install \
  "platform-tools" "platforms;android-37.1" "build-tools;37.0.0"

echo "sdk.dir=$SDK" > local.properties   # in the repository root
```

Notes:

- Keep the package versions in step with `compileSdk` in `app/build.gradle.kts`.
- **AGP 9 uses minor-versioned platforms.** `compileSdk = 37` resolves to `platforms;android-37.0`;
  there is no plain `platforms;android-37`. The app sets API 37.1 with
  `compileSdk { version = release(37) { minorApiLevel = 1 } }`, which resolves to
  `platforms;android-37.1`. Run `sdkmanager --list | grep "platforms;android-37"` if unsure.
- If the download URL 404s, the command line tools build number has moved. Find the current one
  on <https://developer.android.com/studio> — the `commandlinetools-linux-<build>_latest.zip` link.
- `sdkmanager` prints a notice that it is deprecated in favour of `android sdk`. It still works.

## Environment for every Gradle invocation

```sh
export ANDROID_HOME=/projects/sandbox/.android-sdk
export ANDROID_USER_HOME=/projects/sandbox/.android
export GRADLE_USER_HOME=/projects/sandbox/.gradle
```

`GRADLE_USER_HOME` is **not optional** — the default `~/.gradle` is on the read-only filesystem.
Each shell starts fresh, so export these in every command that runs Gradle.

Nothing here is committable: the SDK and the Gradle home live outside the repo, and both
`local.properties` and `.gradle/` are already in `.gitignore`.

## Gate

```sh
./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug
./gradlew --no-daemon assembleInsecure testInsecureUnitTest lintInsecure
```

The second line is the insecure test build (spec `insecure-build`), which always writes log messages: with
`LOGGING=off` every insecure task fails ("The insecure build always writes log messages; run it with LOGGING unset or
on."). The dev build without logging: `LOGGING=off ./gradlew --no-daemon assembleDev`. Release builds need `LOGGING=off`
(or `on`) with the release variables `APPLICATION_ID`, `DEVELOPER_NAME` and `DEVELOPER_EMAIL` and `RELEASE_VERSION_CODE`
and `RELEASE_VERSION_NAME`.

Use `--no-daemon`. Verified working in this sandbox with AGP 9.4.1, Gradle 9.8.1, JDK 25,
platform `android-37.1` and build-tools `37.0.0`: `assembleDev` reaches `BUILD SUCCESSFUL`
(~1m40s cold, ~30s warm) and `compileDevKotlin` emits no Kotlin warnings.

## Signing

The gate builds key-less. With `APPLICATION_ID` set, `assembleDev` writes an unsigned APK
(`‹APPLICATION_ID›.dev-logging-unsigned.apk`), which `apksigner verify` rejects and Android does not install. To check
signing, create a throwaway PKCS12 key with `keytool` under `build/` and a scratch folder
`app/signing-certificates/‹scratch id›.dev/` with its fingerprint, build with `APPLICATION_ID=‹scratch id›`, and sign
with `docs/scripts/sign-dev-apk.sh` (`--insecure` for `assembleInsecure`, whose `‹scratch id›.dev.insecure` is checked
against the same `.dev` folder), its passphrase piped to the helper's standard input from a file under `build/`.
Delete the key and the scratch folder afterwards and never commit either. Gradle names no `KELTKEY_DEV_*` variable, and
no password is put into an environment variable.

## Dependency verification

Gradle verifies every dependency against `gradle/verification-metadata.xml` in strict mode (spec
`dependency-verification`). A build fails on a dependency without a checksum ("Dependency verification failed").
After changing a dependency (`gradle/libs.versions.toml`, a plugin, `buildSrc`), run
`docs/scripts/update-verification-metadata.sh` with the environment above, review `git diff
gradle/verification-metadata.xml` and commit the file. The script refuses a changed checksum or a new trust rule; do
not edit the file by hand. The build fails when the verification mode is `lenient` or `off` (`-F`,
`--dependency-verification`, `org.gradle.dependency.verification`), so neither is a way around a missing checksum.

## Settling "needs a compile" questions

A build means library questions are answerable here rather than deferred to CI. To check whether a
symbol exists in a resolved dependency without writing throwaway code, inspect the resolved
artifact:

```sh
find /projects/sandbox/.gradle -path "*material-icons-core*" -name "*.jar" \
  -exec unzip -l {} \; | grep -i "filled/RefreshKt"
```

There is no `androidTest` / Compose UI test infrastructure in this project, so UI behaviour is
still verified only by build + `lintDevDebug` + a physical device check.
