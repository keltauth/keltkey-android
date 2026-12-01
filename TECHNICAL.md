# KeltKey technical README

This file is for developers and maintainers: how KeltKey is built, how it works and why. For installing and using KeltKey, see the [README](README.md). The results of every manual device check are in the [tests log](TESTS.md).

## Building

You need either **Android Studio** (latest stable) or **JDK 17+ plus the Android SDK**. The build itself runs on Java 25, set in `gradle/gradle-daemon-jvm.properties`: Gradle uses an installed Java 25, or downloads one through foojay.io on the first build if none is installed.

- **Android Studio:** *File › Open* the repository folder, wait for the Gradle sync, then *Run ▶* (the dev build with logging). The shared run configurations *Phone, with logging* and *Phone, without logging* (in `.run/`) install the dev build with or without logging on every connected device and leave the TEE gate's bypass file alone. The four shared *Emulator, …* run configurations, also in `.run/`, install the dev build with or without logging and set or remove the TEE gate's bypass file on the emulator (see [Emulator](#emulator), step 4).
- **Command line:** tell Gradle where the SDK is, either with `ANDROID_HOME` or a `local.properties` file (never committed) containing `sdk.dir=/path/to/android-sdk`. Then:

  ```sh
  ./gradlew assembleDev               # the dev build with logging: app/build/outputs/apk/dev/‹application id›-logging.apk
  LOGGING=off ./gradlew assembleDev   # the dev build without logging: app/build/outputs/apk/dev/‹application id›-nolog.apk
  ./gradlew testDevDebugUnitTest      # runs the JVM unit tests (WebAuthn/CBOR encoding, attestation checks, request/response JSON)
  ./gradlew lintDevDebug              # runs lint
  ```

  Unit tests and lint run only on the dev build with logging (see [Dev and release builds](#dev-and-release-builds)). Both dev builds write to the same folder, so the second build deletes the first one's APK; copy it out first if you need both. The build variables can be kept in a `.env` file (start from [`.env.example`](.env.example)) and loaded with `dotenvx run -- ./gradlew …`. A variable set on the command line wins over the file, so a release build sets `LOGGING` there: `LOGGING=off dotenvx run -- ./gradlew bundleRelease`.

### Getting an APK without building

Every push and pull request is built on GitHub. Open the *Actions* tab, pick a run, download the `keltkey-dev-logging-apk` artifact (the dev build with logging) from *Artifacts*, and unzip it. Fork and Dependabot pull requests upload no APK. Pushes to `main` and manual runs with *LOGGING* set to `off` (*Run workflow* on the *build-apk* workflow, any branch) also build the dev build without logging: `keltkey-dev-nolog-apk` holds it, and `keltkey-dev-apks` holds both APKs.

## Emulator

The emulator serves UI work and the check that KeltKey refuses software keys. Everything with real keys needs a real phone; no build flag makes KeltKey accept software keys (spec `fork-ready-builds` M17).

1. Create an Android Virtual Device with a *Google Play* x86_64 system image of API 34 or newer: in Android Studio's *Device Manager*, or on the command line:

   ```sh
   sdkmanager "emulator" "platform-tools" "system-images;android-35;google_apis_playstore;x86_64"
   avdmanager create avd -n keltkey -k "system-images;android-35;google_apis_playstore;x86_64" -d pixel_7
   emulator -avd keltkey
   ```

2. In the emulator's *Settings › Security*, set a screen lock and enrol a fingerprint. Each time the enrolment, or later a biometric prompt, asks for a touch, run `adb -e emu finger touch 1`.
3. Build and install a key-less build: `./gradlew installDev` without the `KELTKEY_DEV_*` variables. On a new machine the first run only creates the default debug keystore and stops with "Created the default debug keystore. Run the build again; it now gets its app id from this key. (Or run ./gradlew prepareDebugKeystore first.)"; run it again (fork-ready-builds M11). The app is "KeltKey ‹khash7›", package `localhost.keltkey.k‹khash7›` (`adb shell pm list packages | grep keltkey`).
4. Create the TEE gate's bypass file and start KeltKey, in one of three ways:

   - **Android Studio:** choose one of the four shared *Emulator, …* run configurations from `.run/` in the run configuration list and click *Run ▶*: *Emulator, with logging, with bypass file*, *Emulator, without logging, with bypass file*, or one of the two *… without bypass file*, which remove the file so that the TEE gate shows. Each runs `installDev` with `LOGGING` set to `on` or `off` as its *Before launch* task, then the script below. They are *Shell Script* run configurations: they need the *Shell Script* plugin, which is bundled and on by default (*Settings › Plugins*), and Android Studio Panda 1 | 2025.3.1 or newer, because older versions ignore the `LOGGING` variable of the *Before launch* task and install the build with logging. `installDev` installs on every connected device, as *Run ▶* does; the bypass file goes to the emulator only.
   - **Script:** after `./gradlew installDev`, run `docs/scripts/emulator-tee-bypass.sh set`; `remove` deletes the file. The script changes only the emulator (`adb -e`) and finds `adb` even when it is not on `PATH`: in `$ANDROID_HOME/platform-tools`, then under `sdk.dir` of `local.properties`, then in `~/Library/Android/sdk` (macOS) and `~/Android/Sdk` (Linux), then on `PATH`. It acts on every KeltKey dev build installed on the emulator (`localhost.keltkey.k‹khash7›`, `invalid.keltkey.pr‹n›.k‹khash7›`, and `‹APPLICATION_ID›.dev` for each folder in `app/signing-certificates/`), or on the package given as second argument (`… set ‹package›`). Then it force-stops and starts each package and prints what it did. Without an emulator, `adb` or a dev build it exits with status 1.
   - **By hand** (replace ‹package› with the installed package):

     ```sh
     adb shell "mkdir -p /sdcard/Android/data/‹package›/files && touch /sdcard/Android/data/‹package›/files/bypass_tee_gate"
     adb shell am force-stop ‹package›   # the next start reads it
     ```

5. Turn KeltKey on under *Settings › Passwords, passkeys & accounts*.

**The bypass file** (spec `tee-hardware-gate` M8, M10). Without it, the emulator shows only the TEE gate, because its keys are software keys and KeltKey's start-up TEE test fails. The file skips the gate only: software keys stay refused (fork-ready-builds M17), so check 289 still holds with it. KeltKey checks only that the file exists, at every start; nothing is remembered, so `adb shell rm /sdcard/Android/data/‹package›/files/bypass_tee_gate` brings the gate back at the next start, and uninstalling the app or *Clear storage* removes the file. It works in every build, also in the dev build without logging, where `run-as` does not work. The shell creates it with mode 0660, so KeltKey cannot read its content, and never tries to.

**Limitations** (verified 2026-11-24, fork-ready-builds M21):

- On Google Play x86_64 images of API 34, 35, 36 and 37, Android Keystore reports passkey and TOTP keys as `SOFTWARE`, with authentication not enforced by secure hardware. KeltKey therefore refuses both: a new passkey fails with `error_software_key_refused` ("The passkey's key could only be stored outside the phone's StrongBox and TEE, so KeltKey rejected it."), a new TOTP code with `code_error_software`.
- There is no StrongBox: `FEATURE_STRONGBOX_KEYSTORE` is false and creating a StrongBox key fails.
- For the same reason as the software keys, KeltKey's start-up TEE test fails on these images, so the emulator needs the bypass file (step 4).
- The attestation chain has the security level *Software* and a root that real sites do not trust: "Android Keystore Software Attestation Root" on API 34, "Droid Unregistered Device CA" of Google Test LLC from API 35.

Every key-less build that packaged an APK (the task `packageDev` ran) ends with this warning, directly before `BUILD SUCCESSFUL` (fork-ready-builds M12):

```
==============================================================================
==  WARNING: This APK is signed with a debug key of this build environment. ==
==  Use it in an emulator only, never on a real phone. The key can change,  ==
==  for example on another computer. Later builds then install as a new     ==
==  app, and this one can never be updated again; uninstalling it           ==
==  deletes all its passkeys and codes for good.                            ==
==============================================================================
```

## Dev and release builds

- Dev builds are a **separate app** from release builds. Their app id and name depend on the signing key (spec `fork-ready-builds`): a build signed with an own key on its list is the **developer build** `‹APPLICATION_ID›.dev`, labelled *KeltKey Dev* (upstream: `app.keltkey.dev`); a **key-less build**, signed with the default debug key, is `localhost.keltkey.k‹khash7›`, labelled *KeltKey ‹khash7›*, and on a GitHub Actions pull request `invalid.keltkey.pr‹n›.k‹khash7›`, labelled *KeltKey PR #‹n›*. ‹khash7› is the key hash, the first 7 hex characters of the signing certificate's SHA-256, so builds from different keys install side by side. `adb` commands take the installed package name (`adb shell pm list packages | grep keltkey`). A dev build has its own keys and passkeys; treat them as throwaway test credentials. Release builds (`‹APPLICATION_ID›`, upstream `app.keltkey`) have no signing configuration. All builds keep the namespace `app.keltkey`.
- The app name `app_name` derives from the non-translatable `product_name` "KeltKey" in `values/strings.xml`: Gradle generates "KeltKey" for release builds, "KeltKey Dev" for the developer build (listed dev builds) and "KeltKey ‹khash7›" or "KeltKey PR #‹n›" for key-less builds. The texts say "KeltKey" in the dev build too, except the logo headings and the texts that quote what Android shows, such as *Save another way → KeltKey Dev* or *Additional services*.
- **Log messages (spec `release-without-logging`).** The build variable `LOGGING` (`on` or `off`) decides whether a build writes log messages, for dev and release builds alike; `BuildConfig.LOGGING` tells the app. Unset means on for dev builds; a release build fails without it (see *Release check* under [Developer and signed builds](#developer-and-signed-builds)), so a Play build never takes its logging from a default. Any other value fails every build ("LOGGING must be on or off."). At every app start the app also writes `Log.i("KeltKey", "Build with diagnostic messages (version for testing and troubleshooting)")` and keeps its result (the probe); the Info line reads "no messages" only when `LOGGING` is off and that call returned 0 or less, which it does in a build without logging because R8 removes it. The probe is a spot check; the code scan is the proof.
  - **Four builds.** The build type `dev` replaces AGP's `debug` build type (AGP's `debug` variant is disabled; the default debug key still signs key-less builds), and `assembleDev` builds both dev builds. The **dev build with logging** (`LOGGING` unset or `on`) is debuggable and not minified. The **dev build without logging** (`LOGGING=off`) is built like a release without logging: not debuggable, because since AGP 8.4 R8 only shrinks a debuggable build and would leave every `Log` call, and minified with R8. `BuildConfig.DEBUG` follows the build: `true` only in the dev build with logging; where it is `false`, R8 removes the StrongBox self-test fault switch it guards.
  - **R8.** Release builds and the dev build without logging use R8 (`isMinifyEnabled`, `proguard-android-optimize.txt` and `app/proguard-rules.pro` with `-dontobfuscate`, so stack traces stay readable; no resource shrinking). A build without logging also applies `app/proguard-no-logging.pro`, which removes every `android.util.Log` call from KeltKey and its libraries.
  - **Code scan.** A build without logging then runs the code scan, `checkReleaseNoLogging` for `assembleRelease` and `bundleRelease`, `checkDevNoLogging` for `assembleDev`: it runs `dexdump -d` from the build-tools AGP uses over every `classes*.dex` of the APK (and of the release bundle) and fails, naming the class and method, on any call of `android.util.Log` other than `getStackTraceString` ("android.util.Log is still called in a release build without logging: ‹class›.‹method› (‹n› more). See release-without-logging M2.", or "… in a dev build without logging: …"; report in `app/build/reports/checkReleaseNoLogging.txt` or `checkDevNoLogging.txt`). A release build with `LOGGING=on` is a **diagnostic build**: it keeps its log calls and skips the scan.
  - **Native code.** R8 and the code scan cover only the dex code, not the native libraries in the APK. Checked on 2026-11-27 with the CI APK of `main` at 5c2c051 (CameraX 1.6.2), the builds without logging still write no messages, as the privacy policy says. Checked again on 2026-12-01 with the CI APK of `main` at aade9ac (CameraX 1.7.0), dev build without logging: the same three native libraries, no new one; only `libimage_processing_util_jni.so` contains log calls, the same three fixed error messages in `nativeWriteJpegToSurface`, which KeltKey never reaches, because it writes no JPEG to a surface. Check this again when a dependency adds a native library, or when the camera code adds `ImageCapture` or a camera effect.
    - `libandroidx.graphics.path.so` (Compose) and `libsurface_util_jni.so` (CameraX) do not link Android's log library.
    - `libimage_processing_util_jni.so` (CameraX `camera-core`) calls `__android_log_print` directly, with the tag `YuvToRgbJni` and three fixed messages that hold no data: "Failed to get ANativeWindow", "Failed to lock window." and "Failed to get JPEG bytes array pointer.". All three are in `nativeWriteJpegToSurface`, which CameraX calls only when it writes a JPEG photo (`ImageCapture`, also through a camera effect). KeltKey's scanner uses only `Preview` and `ImageAnalysis` in `YUV_420_888` without rotation and no `ImageCapture`, so this code never runs.
  - **Tests and lint** run only on the dev build with logging, as `testDevDebugUnitTest` and `lintDevDebug` (aliases of AGP's `testDevUnitTest` and `lintDev`, which Android Studio uses). With `LOGGING=off` all of them fail before they run: "Unit tests and lint run only on the dev build with logging; run them with LOGGING unset or on."
  - **Installing over each other.** Both dev builds have the same app id, signing key, name and `versionCode`, so `adb install -r` of one over the other keeps its passkeys, codes and data (check 298 in the [tests log](TESTS.md)).

  | Build | Command | Logging | Debug build (DEBUG, debuggable) | R8 | Automated CI checks |
  |---|---|---|---|---|---|
  | Dev with logging | `assembleDev` | yes | true | no | configuration check (check-config.sh); unit tests (`testDevDebugUnitTest`); lint (`lintDevDebug`); signing certificate check (check-signing.sh) |
  | Dev without logging | `LOGGING=off assembleDev` | no | false | yes, with proguard-no-logging.pro | configuration check; `checkDevNoLogging` scan (part of the build); signing certificate check |
  | Play without logging | `LOGGING=off assembleRelease` / `bundleRelease` | no | false | yes, with proguard-no-logging.pro | none: CI doesn't build releases (out of scope) |
  | Play with logging | `LOGGING=on assembleRelease` / `bundleRelease` | yes | false | yes, without proguard-no-logging.pro | none: CI doesn't build releases (out of scope) |

  The Info line "System log:" reads "no messages (normal version)" in the two builds without logging and "with diagnostic messages (version for testing and troubleshooting)" in the two with logging.
  Android's own messages about the app (a start, the camera, a crash) are written in every build.
- Without the `KELTKEY_DEV_*` variables, dev builds are signed with the default Android debug key of the machine and are key-less. So that builds from different machines and from CI can be installed over each other (`adb install -r` accepts only an APK signed with the same key) and show the policy, create one dev key and keep it **outside the repository**, backed up privately:

  ```sh
  keytool -genkeypair -v -keystore keltkey-dev.jks -alias keltkey-dev -keyalg EC -groupname secp256r1 \
    -validity 10000 -storetype PKCS12                                              # for PKCS12 the key password is the store password
  keytool -list -v -keystore keltkey-dev.jks -alias keltkey-dev | grep 'SHA256:'   # line for debug.txt
  base64 -w0 keltkey-dev.jks                                                       # Linux: value for the KELTKEY_DEV_KEYSTORE_BASE64 secret
  base64 < keltkey-dev.jks                                                         # macOS: the same value
  ```

  The secret must be one line. GNU `base64` on Linux wraps its output at 76 columns unless given `-w0`; macOS `base64` writes one line by default and has no `-w` option.

- **CI:** add four repository secrets, `KELTKEY_DEV_KEYSTORE_BASE64`, `KELTKEY_DEV_KEYSTORE_PASSWORD`, `KELTKEY_DEV_KEY_ALIAS` (`keltkey-dev`), `KELTKEY_DEV_KEY_PASSWORD`, and the repository variables `APPLICATION_ID`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL` (see [Developer and signed builds](#developer-and-signed-builds)). A push, a manual run and a pull request from a branch of the repository fail at the step *Check the configuration* (`.github/workflows/check-config.sh`) when one of the seven is missing: "Missing repository configuration: ‹names›. See FORKING.md." Fork and Dependabot pull requests get none of them: they create the default debug keystore (`./gradlew prepareDebugKeystore`), build key-less, test and lint, upload the reports and upload no APK (fork-ready-builds M14, M15). The workflow `build-apk.yml` has three jobs. `build` builds, tests and lints the dev build with logging on every push and pull request and uploads `keltkey-dev-logging-apk`; its job summary and artifact are there as soon as it finishes. `build-nolog` runs in parallel on pushes to the stable branches, listed once in the workflow's `on.push.branches` (now only `main`), and on manual runs with *LOGGING* set to `off`: it checks the configuration, builds the dev build without logging with its code scan, checks the signing certificate and uploads `keltkey-dev-nolog-apk`. Whenever both ran, `combine` uploads both APKs as `keltkey-dev-apks`. CI builds no release.

  Caching and the Gradle daemon: `build` and `build-nolog` set up Gradle with `gradle/actions/setup-gradle` and `cache-provider: basic`, the action's open-source cache, which saves and restores `~/.gradle/caches` and `~/.gradle/wrapper` in the GitHub Actions cache. The cache key is a hash of the build files, so a change to them, such as to `libs.versions.toml`, starts with an empty cache. The action's default provider, `enhanced`, loads the closed-source library `gradle-actions-caching`, which is licensed under the Gradle Technologies Terms of Use and forbids reverse engineering. Both jobs later get the signing secrets, so code that cannot be checked does not run in them. Wrapper validation stays on; the dependency graph and build scans stay off, as by default. Every `./gradlew` call in both jobs runs with `--no-daemon`: Gradle forks a single-use daemon, which stops at the end of the build, so no Gradle process with the signing passwords in its environment is left running when the later steps run.
- **Local:** export `KELTKEY_DEV_KEYSTORE_FILE` (path to the `.jks`), `KELTKEY_DEV_KEYSTORE_PASSWORD`, `KELTKEY_DEV_KEY_ALIAS` (`keltkey-dev`), `KELTKEY_DEV_KEY_PASSWORD` and `APPLICATION_ID`. Set all four `KELTKEY_DEV_*` or none; a partial setup or a missing file fails the build. With them, `APPLICATION_ID` must be set and valid and the key's certificate on its list, or the build fails. Without them, the build is key-less and ignores `APPLICATION_ID`, logging "APPLICATION_ID is ignored by the debug build: it is signed with the default debug key (see FORKING.md)." when it is set.

## Security model

- Each passkey is a new **EC P-256 (ES256)** key, kept in StrongBox or in the TEE. Keys in software are refused. KeltKey tries StrongBox unless the *Passkeys* state in *Hardware capabilities* is *Not supported*, and self-tests every new passkey by verifying its first signature in software. When the StrongBox key cannot be created or fails its self-test, KeltKey deletes it and creates the key in the TEE within the same registration; if the StrongBox key failed only after your confirmation, a second prompt says that StrongBox failed and asks you to confirm again for the TEE key; a failure affects only that registration, not later passkeys. A failing TEE key is deleted and the registration refused.
- **TEE gate (spec `tee-hardware-gate`).** At every start, until it has passed once, the background probe tests the TEE for all four key kinds (passkeys and codes with SHA-1, SHA-256 and SHA-512), with test keys that need no confirmation and are deleted afterwards. A key passes only when Android reports it in secure hardware and it works. Each success is stored per phone, excluded from backup and device transfer, and stays across Android updates and *Retest*; once all four have passed, the test never runs again. A failure is never stored: it shows the TEE gate instead of the whole app and makes the passkey provider refuse requests until the process ends, and the next start tests again. A file `bypass_tee_gate` in the app's external files directory skips the gate (see [Emulator](#emulator)); only the shell (`adb`), root and KeltKey itself can create it there, and KeltKey never does. It does not weaken any key, because software keys stay refused in every build. The manifest requires `android.hardware.hardware_keystore` (a Keystore backed by a TEE), so Google Play shows KeltKey only to phones that declare one; this hides some phones that launched before Android 12 and were upgraded to Android 14. Android does not check this at a sideload install, so the gate stays.
- Every use needs user verification (strong biometric or screen lock), enforced by the StrongBox or TEE.
- Credentials are **device-bound**: backup flags are always BE=0, BS=0. Nothing is synced or backed up; app backup and device transfer are disabled.
- Attestation: `none` by default. When a site asks for attestation (`indirect`, `direct` or `enterprise`), KeltKey answers with `android-key`: the Android Keystore certificate chain proves that the key is kept in the phone's StrongBox or TEE and cannot be exported. It does not prove that KeltKey is a FIDO-certified authenticator. If the phone cannot attest the key, KeltKey answers `none` and the registration still works. KeltKey includes `android-key` in its answer when a WebAuthn client's request carries no attestation preference. For a QR-code registration, the relaying service forwards the statement to the computer's browser: a site that asked for attestation receives it, and for a site that asked for `none` the computer's browser drops it. KeltKey cannot tell which of the two happened.
- The setting **Send attestation when a site asks for it** on the Settings tab is off by default (network-on-request M11). When it is off, KeltKey answers `none` for every request and tags every new passkey *none*.
- The passkey list shows an attestation tag per passkey, recording what that registration returned:
  - *android-key* — an `android-key` statement was returned to an app on the phone, which passes it on to the site unchanged;
  - *none* — `none` was returned (not requested, a fallback, or the setting was off);
  - *android-key (handed to the browser)* — an `android-key` statement was created and handed to the caller that is acting as the WebAuthn client: a browser on the phone, or, for a QR-code registration, the relaying service, which does forward it to the computer's browser. Whether the site receives it depends on what the site asked for: a site that asked for attestation gets it, a site that asked for `none` does not, because the browser strips the statement. KeltKey cannot see that preference on the QR-code path, so it cannot know which of the two happened for a given registration.
- Attestation privacy: no device identifiers (serial, IMEI, model ID attestation) are ever included. A site that asks for attestation still learns from the certificate chain: the attestation key's issuer chain, the security level (StrongBox or TEE), the OS version and patch levels, the verified-boot state, and the attesting app (`app.keltkey` or `.dev`, its version and signing-certificate digest). With factory-provisioned attestation keys the chain identifies a batch of at least 100,000 devices. With Remote Key Provisioning (RKP), the default on phones that launched with Android 13 or later such as the Pixel 7, the attestation key is unique to your phone and is rotated every few days to weeks. Until it rotates, sites that ask for attestation can tell that several passkeys come from the same phone, even across sites. Sites that ask for `none` receive none of this. When a browser's request carries no preference, KeltKey hands the attestation to that browser, as described above. Turning off *Send attestation when a site asks for it* on the Settings tab stops all attestation, but it cannot retract attestation that was already sent.
- AAGUID: `a3b129e7-c506-4636-93af-f263c305f1dd` (fixed). It is not yet listed in the public passkey provider registry (see the [roadmap](ROADMAP.md)).
- Browsers are trusted only if they are on a pinned copy of Google's privileged-browser list. Native apps are checked with Digital Asset Links, which needs a network connection; offline, KeltKey refuses the request. Before the first check of an app for a site, KeltKey asks *Download the app list of ‹site›?* in the passkey flow, naming the app by its label (a `<queries>` entry for launcher apps makes it visible; otherwise the package name), before the fetch and before the biometric prompt; *Allow* is stored per rpId, package name and signing-certificate SHA-256, so another app that reuses the package name is asked again, and one permission covers creating and signing in. *Cancel* ends the request with `NotAllowedError`. Every request still fetches `assetlinks.json` (no cache), with the same fixed, generic User-Agent as the site icons and no cookies. The download follows the same proxy and address rule, with the same automatic resends, as the site icons (see *Site icons*) and no redirect; a site whose name resolves to a private address gets the error for a list that cannot be downloaded. If the downloaded list does not name the app, the error names its package name and the site; if the list cannot be downloaded, the error names the site. A browser not on the allowlist (which names each browser by package name and signing certificate), a browser's website outside the passkey's site and an app with several signers each get their own error, naming the browser or app by package name or the website and the site; several signers are refused because no standard defines which signer's hash goes into the `android:apk-key-hash` origin. The Settings section *App checks* shows how many checks are allowed and resets them (network-on-request M4, M5, M6, M13, M14).
- **Public suffixes.** An rpId that is a public suffix, an entry of the ICANN or private section of a pinned copy of the [Public Suffix List](https://publicsuffix.org/) such as `co.uk` or `github.io`, may be used only by a website whose host is that suffix itself, as WebAuthn allows (`https://github.io` with `github.io`). A website below it (`https://evil.github.io` with `github.io`) gets the error for a website outside the passkey's site, and an app gets the error for an invalid request. KeltKey offers no entry in the passkey sheet for such a request.
- **Site icons.** KeltKey downloads a site's icon only on the user's request (network-on-request): never after a registration. A **tap on the site icon** on a passkey's detail screen asks *Confirm download*, naming the site, while *Confirm before downloading a site icon* (Settings, *Site icons*, on by default) is on: *Download* downloads this icon, and with *Skip this confirmation on future icon taps* ticked also turns the setting off; with the setting off, the tap downloads at once. After passkeys were created, a Snackbar *New passkeys without a site icon* when KeltKey next resumes, and the row *Passkeys without a site icon* in the expanded Settings section *Site icons*, open with *Show* the list *Missing site icons*: one checkbox per site of the passkeys without an icon (not in the trash, key present), all ticked, *All* above them; *Download (n)* downloads the icons of the ticked sites, *Cancel* nothing. Each download is a single HTTPS fetch: first `https://<site>/favicon.ico`, then an icon linked from the site's start page, then `/favicon.ico` of the parent domain (`accounts.example.com` → `example.com`). Every address KeltKey opens for an icon or for a code's `image` picture, including each redirect, must be `https` on port 443 with a host name, not an IP address. The connection for each address, and for each redirect, follows the system's proxy setting for that address (Wi-Fi proxy, PAC, VPN, work profile). **Without a proxy**, KeltKey looks the name up once and refuses it if any of its addresses is a loopback, unspecified, link-local, private (RFC 1918, `fc00::/7`), CGNAT (`100.64.0.0/10`), multicast or broadcast address, an address in `0.0.0.0/8`, or an IPv6 form of one of these; it then connects only to the addresses it checked, trying IPv4 and IPv6 in parallel. **With an HTTP or SOCKS proxy**, KeltKey neither looks up nor checks the name: the proxy receives the host name, and resolving it and protecting internal hosts are the proxy's job. The proxy's own address is not checked. In both cases the connection uses HTTP/1.1 with the platform's TLS versions and cipher suites, and the certificate is checked against the host name. A refused address counts as a failed download. This contacts the site, and any redirect or icon host it names, from the phone, so those hosts learn the phone's IP address and the time. The request carries a fixed, generic User-Agent and no cookies. No third-party favicon service is used. OkHttp resends the same request by itself in three cases. It resends once after a `408` response unless it carries a `Retry-After` above 0, and once after a `503` with `Retry-After: 0`. After a connection failure it can recover from, such as a kept-alive connection the server has closed, it resends on a new connection, even if the request may already have reached the server. It does not resend after a certificate or protocol error, a timeout once the request was sent, or a cancel. A resend goes to the same URL under the same proxy and address rule, and it stays within the download's time limit. KeltKey itself does not retry. If the download fails, the passkey simply shows the KeltKey icon, and a refresh that fails keeps the icon the passkey already has. Icons appear only in KeltKey's own list, not in the system passkey sheet.
- **Site icons for TOTP codes.** A TOTP code's domain alone downloads nothing (network-on-request M7). Its icon is downloaded from that domain by a tap on the icon on its management screen, under the same confirmation rule as a passkey's, by the *Download the icon from …* tick of the *Edit domain* dialog (unticked each time it opens; its button then reads *Download*), or by the ticks of the dialog *Code saved*; the same hosts learn the phone's IP address and the time. Without a domain nothing is fetched.
- **TOTP secrets.** A TOTP secret exists in KeltKey only as bytes in memory, from decoding until a key passed KeltKey's self-test (for an export, until you confirmed the import and its keys are imported; every QR code of a multi-part export is held until then), and is then zeroed; it is also zeroed when the code or the export is abandoned; it is never stored, logged or put on the clipboard. Each code is computed by StrongBox or the TEE after a fingerprint, face or screen-lock confirmation, with the same key settings as passkeys. TOTP keys are not device-bound like passkeys: the site keeps the secret too, and a typed or imported secret was known elsewhere before (the *Typed* and *Imported* origins show this). A scanned secret leaves traces KeltKey cannot wipe: the camera system reuses its frame buffers without wiping them, and the QR decoder's internal copies and the decoded text stay in memory until garbage collection. Codes depend on the phone's clock; a clock that is off by more than the site allows produces rejected codes.
- **Camera permission.** KeltKey asks for the camera only on the camera screen for adding a TOTP code, never at start or for passkeys; typing a code works without it. QR codes are decoded with ZXing inside KeltKey's own process, without network access and without Google Play services.
- **Pictures and links.** KeltKey is a share target for pictures and opens `otpauth://` and `otpauth-migration://` links, so any app or web page can hand it a picture or a link; the Welcome gate, KeltKey's checks of the QR code's content and your confirmation are the barriers. A single code is never saved without the check screen, and an export never without the import screen, which lists the names of its codes, and one confirmation for the whole export. Check those names: an app or a page can hand KeltKey an export whose secrets it knows. Such entries give it access to no account, and you delete them like any other entry. A picture keeps the secret until you delete it, together with any copy your gallery app synced elsewhere; KeltKey cannot delete it. A link's secret travels as text through Android and stays wherever the link came from, for example in the browser's history. The decoded text of a picture or a link stays in memory until garbage collection, as a camera scan's does.
- **Clipboard limits.** A copied code is marked as sensitive, which only tells Android and keyboards how to show the clip. KeltKey clears its own clip, recognised by a marker, one period after the code expired, or as soon as you show another code; anything else on the clipboard is left alone. Android lets KeltKey check the clipboard only while its window has focus, so a code copied just before you leave KeltKey stays until you return to KeltKey or until Android's own clear, one hour after the copy or the last paste. A keyboard's clipboard history may keep its own copy, which KeltKey cannot remove. Screenshots and the recents thumbnail are blocked while a code is shown.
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

- **`APPLICATION_ID`** is the app id, a build variable without a default (upstream sets `app.keltkey`). It must have two or more segments, each starting with a letter, with only letters, digits and `_`, and must not start with `localhost.` or `invalid.`, which belong to key-less builds. A build signed with an own key fails without it ("APPLICATION_ID is not set. A build signed with your own key needs it (see FORKING.md).") or with an invalid value; a key-less build ignores it.
- **Release check.** A release build (`assembleRelease`, `bundleRelease`) fails at the task `checkReleaseVariables` unless `APPLICATION_ID` is set and valid and `DEVELOPER_NAME`, `DEVELOPER_EMAIL` and `LOGGING` are set. The message names every missing or invalid one: "A release build needs APPLICATION_ID, DEVELOPER_NAME, DEVELOPER_EMAIL and LOGGING. Not set: ‹names›. … See TECHNICAL.md, Developer and signed builds." Set `LOGGING` on the command line, not in `.env`, so a dev setting there never turns a release into one with logging.
- **In GitHub,** create the repository variables `APPLICATION_ID`, `DEVELOPER_NAME` and `DEVELOPER_EMAIL` under *Settings › Secrets and variables › Actions › Variables*. They are configuration variables, not secrets. CI requires them, with the four keystore secrets, except on fork and Dependabot pull requests, which build key-less and upload no APK (see [Dev and release builds](#dev-and-release-builds)).
- **Certificate lists.** The lists are keyed by app id: `app/signing-certificates/‹APPLICATION_ID›/debug.txt` lists the certificates whose dev builds (`‹APPLICATION_ID›.dev`) show the policy, `app/signing-certificates/‹APPLICATION_ID›/release.txt` those of release builds (`‹APPLICATION_ID›`). Upstream's are `app/signing-certificates/app.keltkey/debug.txt`, holding only the dev keystore's certificate, and `app/signing-certificates/app.keltkey/release.txt`, for only the Play app signing certificates, empty until the first Play upload (see [Release procedure (Google Play)](#release-procedure-google-play)). A build reads only its own app id's folder, so a fork's folder has no effect on upstream's builds. One SHA-256 fingerprint per line in Play Console format (32 uppercase hex bytes separated by colons, `AB:CD:…`); lines starting with `#` are comments. Every folder is checked in every build: a file directly in `app/signing-certificates/` (entries whose name starts with `.`, such as `.DS_Store`, are skipped), a folder not named after a valid app id, a missing file, a line in another format, a fingerprint twice in one file or a fingerprint on both lists of a folder fails the build. A fingerprint may be in several folders. A listed certificate always comes from a keystore you create and back up, never from the default debug key; the upload key never goes on a list either.
- **Build kinds.** The build decides from the signing key what a dev build is:
  - **Key-less**, signed with the default debug key: without the `KELTKEY_DEV_*` variables, or with a keystore whose alias is `androiddebugkey`. It has no certificate list, so it always shows the stub, and its app id and name carry the key hash ‹khash7› (see [Dev and release builds](#dev-and-release-builds)). `BuildConfig.SIGNING_KEY_ID` holds ‹khash7›. A key-less build that packaged an APK ends with the warning shown under [Emulator](#emulator).
  - **Listed**, signed with an own key whose certificate is on `‹APPLICATION_ID›/debug.txt`: `‹APPLICATION_ID›.dev`, the developer build *KeltKey Dev*, the policy.
  - **Unlisted**, signed with an own key not on that list: the build fails, locally and in CI, with "The signing certificate ‹AA:BB:…› is not on app/signing-certificates/‹APPLICATION_ID›/debug.txt. Add this line there if this is your key (see FORKING.md)."
  - **First run.** A key-less build on a machine without `debug.keystore` runs only AGP's signing validation, which creates the keystore, and stops within seconds without an APK: "Created the default debug keystore. Run the build again; it now gets its app id from this key. (Or run ./gradlew prepareDebugKeystore first.)" The task `prepareDebugKeystore` creates the keystore the same way and succeeds. Gradle never creates or writes a keystore itself.
- **At run time** the app asks Android whether it is signed with a listed certificate (`PackageManager.hasSigningCertificate`, which also accepts earlier certificates after a key rotation), once per process, and logs the result as `PolicyAccess: policy (matched … of …)` or `PolicyAccess: stub (…)` under the tag `KeltKey`. The developer variables never decide between policy and stub.
- **CI** first checks its configuration (step *Check the configuration*, `.github/workflows/check-config.sh`): except on fork and Dependabot pull requests, the run fails when one of the four keystore secrets or one of `APPLICATION_ID`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL` is missing, naming them and never a value. After the build it prints the dev APK's certificate in Play Console format to the job log (readable with `gh run view --log`) and the job summary (step *Check the signing certificate*, `.github/workflows/check-signing.sh`), with which key signed it, and whether both developer variables are set. The summary's first row is the certificate's CN (Common Name), such as `app.keltkey.dev` or, key-less, `Android Debug`; the run fails when the APK does not have exactly one signer DN. For the dev keystore it also shows whether the certificate is on `app/signing-certificates/‹APPLICATION_ID›/debug.txt` and the size of that folder's release list; the run fails before the APK is uploaded when the certificate is not on the debug list (Gradle has already failed such a build) or is on the release list, an empty release list gives a notice, and missing developer variables give a warning. A key-less APK is reported as "default debug key: a key-less build (fork-ready-builds M8), it has no certificate list", without a list check, with the notice "Key-less build; the APK shows the privacy policy stub."
- **Reading a fingerprint locally:** `apksigner verify --print-certs app/build/outputs/apk/dev/‹application id›-logging.apk` (from the SDK's `build-tools`; it prints lowercase hex without colons) or `keytool -list -v -keystore keltkey-dev.jks -alias keltkey-dev` (the `SHA256:` line, already in Play Console format).
- **Build line.** The Info page's *KeltKey* tab shows "Build: …" in the block *Version* above *Legal*: `<owner>/<repo>@<7-character commit>` for a push or a manual run, `<owner>/<repo>#<number> (<7-character head commit>)` for a pull request, and "local" for a build outside GitHub Actions. A key-less build adds its key hash: "Build: local, key 2a56d07", on a pull request "Build: ‹owner›/‹repo›#‹n› (‹chash7›), key ‹khash7›" (fork-ready-builds M13).

| Build | Signing | App id | Name | Privacy policy section | Warning |
|---|---|---|---|---|---|
| local, no `KELTKEY_DEV_*` | default debug key | `localhost.keltkey.k‹khash7›` | KeltKey ‹khash7› | stub | yes |
| fork or Dependabot pull request in CI | the runner's default debug key | `invalid.keltkey.pr‹n›.k‹khash7›` | KeltKey PR #‹n› | stub (APK not uploaded) | yes |
| `KELTKEY_DEV_*` with alias `androiddebugkey` | that keystore | as the two rows above | as above | stub | yes |
| own key, on `‹APPLICATION_ID›/debug.txt` (upstream's CI, a fork's CI, local) | own key | `‹APPLICATION_ID›.dev` | KeltKey Dev | policy | no |
| own key, not on the list | — | — | — | no build | — |
| own key, `APPLICATION_ID` unset or invalid | — | — | — | no build | — |
| release | upload key (later release change) | `‹APPLICATION_ID›` | KeltKey | per `‹APPLICATION_ID›/release.txt` | no |
| release without `APPLICATION_ID`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL` or `LOGGING` | — | — | — | no build | — |
| first key-less run without `debug.keystore` | — | — | — | no build; the keystore now exists | — |

Whose name the policy shows follows from the developer variables, not from the key: a build signed with an own, listed certificate shows whatever `DEVELOPER_NAME` it was built with. A foreign build with its own certificate added and the maintainer's name is therefore possible; it is a deliberate act, documented by the changed list and their signature.

## Release procedure (Google Play)

Building and signing the release bundle is defined by a later release change, which runs in CI. That change must meet these requirements:

- The release build gets `DEVELOPER_NAME` and `DEVELOPER_EMAIL` from the repository variables (`vars.*`) and fails without them.
- It sets `LOGGING` on the command line: `LOGGING=off` for the release, `LOGGING=on` for a diagnostic build; it fails without it.
- It is signed with the upload key, which never goes on the release list.
- `versionCode` increases for every upload, including the re-upload of step 4 below.
- The upload order below applies.
- A **diagnostic build** is a release build of the same commit with `LOGGING=on`: the same app id and signing, delivered only through a Google Play testing track of its own, never to production (release-without-logging M4).
- A diagnostic build has a higher `versionCode` than the release it is built from and a lower one than the next release; a proposal is `versionCode = version × 100 + n`, the release with `n = 0`, its diagnostic builds and re-uploads with `n ≥ 1`, all sharing the `versionName` (M5a).
- Diagnostic builds go to their own testing track with their own tester list (M5b).
- The closed test before production (12 testers, 14 days) uses the normal release build, and its testers are never on the diagnostic track, because a user on several tracks gets the highest `versionCode` (M5c).

Until that change exists, steps 2–6 cannot be carried out, and the release list stays empty, so a release build shows the stub.

1. The app is not yet in Play Console, so no app signing key exists yet.
2. Upload a bundle to a **draft** release on the internal testing track; neither send it for review nor roll it out.
3. Copy every app signing SHA-256 fingerprint Play Console shows under *Protected with Play › Play Store protection › Manage Play app signing*, *App signing key certificate*: one per signing scheme Play shows (for a new app with hybrid signing, classical and ML-DSA). Never copy the *Upload key certificate*.
4. Add them to `app/signing-certificates/app.keltkey/release.txt`, build again with a higher `versionCode` (an uploaded `versionCode` cannot be reused) and replace the bundle in the draft.
5. Roll out the replaced bundle to internal testers only, then install it from the internal testing track (not internal app sharing, which uses a different key and shows the stub) and check that the policy, not the stub, appears: device checks 286 and 287 in the [tests log](TESTS.md).
6. Then send for review and roll out to the next track.

Google Play accepts the privacy policy as text within the app; the Play Console field for the privacy policy link takes the website's URL.

## Behaviour reference

The detailed behaviour of the app, screen by screen.

### Start and gates

- Open KeltKey. First comes the **TEE gate**, until KeltKey's start-up test of the phone's trusted execution environment (TEE) has passed once: while the test runs, the screen shows the logo, the app name and the line *Testing this phone's trusted execution environment (TEE)…*; on a working phone this happens once, for a second or two, after installation or the update to this version. If the test fails, a red card *TEE not available* explains that KeltKey cannot be used on this phone and that it tests again at its next start, for example after a restart of the phone; it stays until the process ends. The gate has no button and no Info link, and back leaves the app. Meanwhile the passkey provider offers no entries, and a passkey request that reaches KeltKey waits for the test and is refused with an error dialog if it failed. Otherwise, on a phone without Android's Credential Manager, KeltKey shows only a blocking screen. Otherwise, if the phone has no screen lock, KeltKey shows only its screen-lock gate: all KeltKey keys are kept in the phone's StrongBox or TEE, and they require a screen lock. **Set screen lock** opens Android's screen-lock settings; once a lock is set and you return, KeltKey goes on, otherwise the gate stays. Then its welcome page shows the same intro as the Info page's *KeltKey* tab (the tagline and the *Why* section) and the red no-backup warning; tick **I do not rely on KeltKey alone: I make sure I can sign in to every account I use with KeltKey passkeys or TOTP codes even without this phone, for example with a physical security key or a hardware security token, with KeltKey on another device, or with recovery codes kept in a safe place.** and tap **Continue**. Until you do, KeltKey is not offered for new passkeys and adds no TOTP codes. The setup step follows; it has no skip and stays, also after closing and reopening KeltKey, until KeltKey is turned on as a passkey provider. Tap **Open passkey settings** there (or go to *Settings › Passwords, passkeys & accounts*). After you have turned KeltKey on and returned, KeltKey opens on its start view, the *Passkeys* tab unless you chose *Codes* on the Settings tab; it never opens the Info page on its own. If Android does not tell KeltKey whether it is turned on, a **Continue** button appears on the setup step once you have opened the passkey settings, and it leads to the start view.

### Main screens

- Without a screen lock KeltKey shows only its **screen-lock gate** (the TEE gate comes first, then, on a phone without Android's Credential Manager, the blocking screen), checked at every start and every return to KeltKey, because all its keys require a screen lock. While KeltKey still holds a passkey or a TOTP code, the gate adds a red note that Android destroyed all KeltKey keys when the lock was removed, so the existing passkeys and codes no longer work (see [How you can lose your passkeys and TOTP codes](README.md#how-you-can-lose-your-passkeys-and-totp-codes)).
- While KeltKey is turned off as a passkey provider after the setup, the *Settings* item of the navigation bar carries a red badge, and the *Passkeys* and *Codes* views show a red card above the list with **Open passkey settings**, which opens Android's passkey settings, as the button on the setup step and the Settings tab does. Closing the card hides it until the next fresh start of KeltKey; the badge stays until KeltKey is turned on again.
- The **Info** page, opened by the (i) button in the top bar of every main tab, is help only. Its title shows the (i) icon before "Info". Its top tabs are *KeltKey*, *Passkeys* and *Codes*; (i) always opens *KeltKey*, and back returns to the main tab (i) was tapped on. Every tab shows the logo, its intro, then the red *Warning: no backup* section, collapsed, with only its heading in the header and the welcome page's warning inside (no backup, what destroys the keys, what is safe, and where to go for syncing), ending in the date you confirmed it on, followed by the statement you confirmed, with a checkmark, exactly as you accepted it and in the language you accepted it in; then the rest of its content. The intro of *KeltKey* is the welcome page's: the tagline and the *Why* section; after the warning it has the plain headings *Passkeys* and *Codes*, each with a short text that ends in a link to that tab. *Passkeys* goes on with *Creating a passkey on this phone* (the steps, with webauthn.io for a first try) and *Creating a passkey from a computer*, both plain text with a heading; *Codes* goes on with *Adding a code*; the word *Settings* in the *Codes* intro is a link that opens the Settings tab. *KeltKey* ends with the block *Version*: the heading, the build line "Build: …" (see [Developer and signed builds](#developer-and-signed-builds)) and the line "System log: no messages (normal version)" or "System log: with diagnostic messages (version for testing and troubleshooting)" (see [Dev and release builds](#dev-and-release-builds)); in the *Privacy policy* the quoted "Version" of the *System log* section is a link that scrolls to this block; then the heading *Legal*: the copyright line "© 2026 Joachim Keltsch · MIT License", the collapsed *Privacy policy* (the full policy in the app's language, with the binding-version notice except on the German version; *Show German version* opens the German text on its own screen; in a build not signed with a listed certificate, only the stub) and the collapsed *Open-source licenses* section. The *Codes* tab and the *Codes* section stay while TOTP codes are off. There are no *Show passkeys* or *Show codes* buttons. On a phone without Android's Credential Manager, KeltKey shows only a message that it cannot be used at the moment.
- The **Settings** tab, the third item of the navigation bar, has seven sections, *Passkey provider*, *Attestation*, *Site icons*, *App checks*, *TOTP codes*, *Start view* and *Hardware capabilities*. Each is one collapsible header showing its heading: tapping it expands or collapses the section's explanation, and the section's controls always follow below the header. *Passkey provider*: the explanation holds a short introduction, the setup steps and the service-limit hint; below the header, the provider status row, the same as on the setup step: a check-circle icon with *Turned on.* while KeltKey is turned on, and *Open passkey settings* then moves to the end of the explanation; a warning icon with *Turned off. Turn on KeltKey in Android's passkey settings.* and then *Open passkey settings* while it is turned off; a question-mark icon with *Status unknown: make sure KeltKey is turned on in Android's passkey settings.* and then *Open passkey settings* while its status is unknown (the developer build says *KeltKey Dev* in both lines). *Attestation*: the explanation holds the two attestation paragraphs; the control is the *Send attestation when a site asks for it* switch, off after installation. *Site icons*: the explanation says what the *Confirm before downloading a site icon* switch does, followed by the row *Passkeys without a site icon* with their number and **Show**, hidden while no passkey lacks an icon; the control is that switch. *App checks*: the explanation says what an app check downloads, followed by **Reset** while the number is above 0; the control is the row *Allowed app checks* with their number. *TOTP codes*: a very brief explanation and the *Enable TOTP codes in KeltKey* switch. *Start view*: *Passkeys* | *Codes*. *Hardware capabilities*: the explanation says how KeltKey tests what the phone's StrongBox can keep (*Retest* does not repeat the TEE test); below the header, read-only rows *Passkeys*, *Codes (SHA-1)*, *Codes (SHA-256)* and *Codes (SHA-512)*, each with its state (*Supported*, *Not supported*, *Not tested yet* or, while the probe runs, *Testing…*), and the **Retest** button (TalkBack: "Test StrongBox support again"), disabled while the probe runs. Each section is an outlined card holding the collapsible header with its controls below. Only the *Start view* control is shown disabled while TOTP codes are off, and its header still expands; *Hardware capabilities* is never disabled and shows all four states also while TOTP codes are off.
- The passkey list, the *Passkeys* view of the bottom navigation bar, shows one **two-line row** per passkey: the site's icon at full size — straight on the card in the light theme, over a disc in the text colour in the dark theme, so the icon's own transparency decides its shape — or the KeltKey icon on its white disc where none was found, and the passkey's **display name** with the `verified` icon after it where that passkey was registered with an attestation statement, the account name below it; tapping the row opens the passkey's **detail card** on its own screen. The display name is computed once at registration (`login.example.com` reads as `example.com`, or the name the site supplied, which keeps the tenant visible for multi-tenant services) and stored with the passkey. It can be changed with the **pencil** on the detail screen; an empty name restores the computed default. A passkey whose key, kept in the phone's StrongBox or TEE, is gone — see [How you can lose your passkeys and TOTP codes](README.md#how-you-can-lose-your-passkeys-and-totp-codes) — is recognisable in the list alone: its name is **struck through**. On the detail screen a **tap on the site icon** downloads it again, after a confirmation unless *Confirm before downloading a site icon* is off (network-on-request M3); after passkeys were created, a Snackbar when KeltKey next resumes opens the list of missing site icons (M2), and a broken passkey also shows a red **prohibition sign** over its icon in the list. The list is sorted alphabetically by display name, ignoring case and accents, then by account name, then by creation time. Once there is at least one passkey, a **search field**, *Search passkeys*, sits between the top bar and the list and stays put while the list scrolls: it filters as you type, from the first character, on the display name and the site's domain only — not the account name — ignoring case and accents; the ✕ clears it, and a search without hits says *No passkeys match "…"*. The detail card holds everything else: the status pills, and a table of *Created*, *Last used*, *Sign counter*, *Attestation tag* (the plain tag) and the real *URL* (the full rpId, not the shortened name). The detail screen's top bar carries the display name as its heading, with a back arrow at the left and the actions for the passkey's state at the right. Each **pill is tappable** and explains, in a sentence or two, what the state it shows means; the explanation has no button and vanishes on a tap anywhere. The **Attested** pill keeps one label but explains itself differently depending on whether KeltKey's statement went to an app caller on the phone or was handed to the browser, which may or may not have passed it on to the site. The red pill of a destroyed passkey reads **Broken** and explains itself; below the card, the detail screen of such a passkey shows the open box *Recovering this passkey* with the recovery steps.
- Moving a passkey to the **trash** — by the red *Move to trash* icon in the detail screen's top bar or by swiping its row towards the start — needs no confirmation. It leaves the list of passkeys for a **Trash (N)** section below them — collapsed until you tap its header, most recently deleted first, and covered by the search — where it is shown dimmed, with an `auto_delete` mark at the row's end; it is not offered for sign-in. Swiping it towards the end there, or *Restore* on its card, undoes this. After **30 days** KeltKey deletes it for good the next time it runs (at start, in the foreground, or on a sign-in request); swiping it towards the start in that section, or *Delete now* on its card, does so at once, after a fingerprint or screen-lock confirmation; a swiped row stays swiped out while the confirmation is open and slides back if it is cancelled. A broken passkey is removed at once, by its *Delete now* icon or a swipe towards the start, in that section too, because only its leftover entry remains. The detail card of a passkey in the trash shows an *In trash* pill and no pencil, and its `Scheduled deletion:` row says when it goes (`none` for every other passkey). Registering the same account again replaces its passkey in the trash.

### TOTP codes

A bottom navigation bar has three items, **Passkeys**, **Codes** and **Settings**. KeltKey opens on its **start view**, *Passkeys* after installation; the Settings section *Start view* switches it to *Codes*. **Enable TOTP codes in KeltKey**, in the Settings section *TOTP codes* and on after installation, turns TOTP codes off and on: while it is off, the *Codes* tab is hidden, KeltKey opens on *Passkeys*, shared pictures and links are dropped, and the stored codes and their keys stay untouched until you turn it on again. The round **+** button opens the camera screen, which scans a site's `otpauth://totp/…` QR code or a Google Authenticator export (also one spread over several QR codes); *Use text instead* opens a form for typing the secret key, issuer, username, an optional domain, algorithm (SHA-1, SHA-256, SHA-512), digits and period. *Use a picture instead*, on the camera and the text screen, opens Android's photo picker, which needs no permission, for a screenshot or photo of such a QR code or for the pictures of an export (up to 20 at once). KeltKey also takes pictures that another app shares with it (*Share* › KeltKey) and opens tapped `otpauth://` and `otpauth-migration://` links. After a code or an export read from a picture, KeltKey reminds you to delete the picture, because it still holds the secret key. For a single code, that reminder stands in the dialog *Code saved*, which also offers, where the code names a picture address or a domain-like issuer, *Set the domain to …* and then *Download the icon from …*, both unticked, with *Skip* and an action button that reads *Apply*, or *Download* while the icon is ticked (network-on-request M15). The camera permission is asked for only on the camera screen; while it is permanently denied, "+" opens the form and the camera screen offers *Open camera settings*. Counter-based codes (HOTP) are refused. For each of the four kinds of key, passkeys and codes with SHA-1, SHA-256 and SHA-512, KeltKey keeps a **StrongBox state**: *Not tested yet* after installation, then *Supported* or *Not supported*. The first passed self-test sets *Supported*; the first failed self-test or final StrongBox error sets *Not supported*. After that no result changes the state, and a temporary Keystore error never does. At the first start a **background probe** finds the states with test keys that need no confirmation and are deleted afterwards; a banner *Testing StrongBox support: 1 of 4* on the main tabs shows its progress and blocks nothing. After an Android update the probe tests again every kind that was *Not supported*; a kind whose test ended with a temporary error is tested again at the next start. The Settings section **Hardware capabilities** lists the four states and has **Retest**, which sets all four to *Not tested yet* and runs the probe again; it touches no existing key. A single code (scanned, typed, from a picture or from a link) goes into StrongBox unless its algorithm is *Not supported*, otherwise into the TEE, never into both. After your fingerprint, face or screen-lock confirmation KeltKey **self-tests** the new key: it compares the key's code with one it computes in software from the secret, which it keeps in memory only until a key passed this test and then wipes. If a StrongBox key fails, KeltKey deletes it, shows no code from it, says *StrongBox failed for this key. Confirm again so that the key is kept in the TEE instead.* and asks for a second confirmation for a new TEE key; if a TEE key fails, the code is refused. The secret is also wiped, and nothing is saved, when you cancel the prompt, leave the screen, or KeltKey goes to the background while no prompt is open. The **check screen** shows the tested key's code with **Confirm**, which saves the entry, and **Cancel**, which deletes the key and saves nothing; an expired code offers *Show new code*. Tapping the shown code copies it, exactly as on an open row; there is no separate copy button. A code from an `otpauth://` link, also one scanned with the camera app, goes through the check screen exactly like a scanned code, with *Confirm* and *Cancel*. An export is added only after the **import screen**: KeltKey first reads every QR code of the export, from the camera, pictures, shares or links, and shows how many are still missing; then it lists the names of the codes it will import and of the entries it will not import, with the reason (HOTP, unknown type, unsupported algorithm or number of digits, invalid secret key). *Import N codes* asks for one fingerprint, face or screen-lock confirmation for the whole export, and only then are the keys created: each goes into StrongBox while its algorithm is *Supported* and into the TEE while it is *Not supported*, with no self-test. *Cancel*, back, a cancelled confirmation or going back to the Codes list adds nothing and wipes the secrets. If an algorithm of the export is still *Not tested yet*, *Waiting for the StrongBox test…* shows before the import screen; if the probe ends without a state for it, KeltKey adds nothing from the export and asks you to add it again later. An icon after each entry's name shows where it came from: a camera (*Camera*), a picture (*Gallery*), the share symbol (*Shared*, for a shared picture and for a link alike), a keyboard (*Typed*), or two arrows (*Imported*) for every entry from an export, whichever way the export arrived; the management screen shows the same origin as a pill and in its *Origin* row. **Every code needs its own fingerprint, face or screen-lock confirmation**: tapping a row asks for it and then shows the code in that row. Every row with a key shows a thin bar along its bottom edge that shrinks until the current code expires, in a muted colour while the row is closed and also in the trash, in its full colour on the open row; a row whose key is destroyed has none; with TalkBack, the row opens with its code at once, and as soon as the code is on screen and KeltKey's window is back, KeltKey moves TalkBack's focus to the opened row, and to the check screen's code after each of its prompts, so TalkBack reads the code; if the move does not land, KeltKey announces the code; after a save the list shows the new row, clearing a search that hides it and jumping to the row if it is off screen, and TalkBack's focus moves to it; an open row and the check screen's code read only the code; closed rows read no time left. The row closes at expiry, on a tap elsewhere and when KeltKey goes to the background. Tapping the open row copies its code, the row's only action while it is open (its copy icon is a symbol, and a long press and "…" work on the closed row); the code goes on the clipboard as a sensitive clip; KeltKey clears its own clip one period after the code expired, or as soon as you show another code, but only while KeltKey is in front (see [Security model](#security-model)). Codes moved to the trash go to the Codes view's own *Trash* section and can still show their code there, with a warning to turn off 2FA at the site first; *Delete now* asks for a confirmation. A code whose key is gone (for example after removing the screen lock) is shown as broken like a passkey, and tapping it shows *Key destroyed*; its management screen shows the open box *Recovering this code* with the recovery steps instead of *Where copies of this key may exist*. A long press or "…" opens the code's management screen: rename, security level, origin, parameters, dates, and an optional domain; its site icon is downloaded only by a tap on the icon (network-on-request M3) or with the *Edit domain* dialog's *Download the icon from …* tick (M7). When several codes share both name and account, each of them, the oldest included, shows its creation time in local time as `20261109T22:16:05`: in the list at the end of the account line, on the management screen on its own line below the account; TalkBack reads it as a date and time. **There is no backup and no export of TOTP codes**: also add the code to another device while the site still shows its QR code, or keep the site's recovery codes.

**Countdown tones** help TalkBack users follow a code's time without having it read out. There are three tones with the same meaning everywhere: a short high blip means 20 s or more left, a short medium blip means 10 s left, and a longer low beep means the period is over. On the Codes list they follow a 30 s grid (high at :10 and :40, medium at :20 and :50, low at :00 and :30); while a code is shown, on an open row or the check screen, they play at each full 10 s before that code's own expiry instead, so a 60 s code gives high at 50, 40, 30 and 20 s. A tone that cannot play on time is skipped, never delayed. The tones play only while TalkBack is on and KeltKey is in front, at the accessibility volume, which silent mode does not mute; sighted users hear nothing.

### Screen graphs

KeltKey shows the first gate that applies, and only after the last one the start view:

```mermaid
flowchart TD
    open["KeltKey opens"] --> tee{"TEE test passed or bypass file?"}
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
    setupStep -->|"turned on"| start
    setupStep -->|"Continue, status unknown"| start
    setup -->|"yes"| start{"Start view"}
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

`app/src/main/res/raw/privileged_apps.json` is a verbatim copy of Google's list, pinned on 2026-10-10 (SHA-256 `0891ee2507894999ead3eb4f42e17936a2e8ed8f8fd95592535c9811ef319481`). To update it:

```sh
curl -fsSL -o app/src/main/res/raw/privileged_apps.json https://www.gstatic.com/gpm-passkeys-privileged-apps/apps.json
```

Then commit the file.

## Updating the Public Suffix List

`app/src/main/res/raw/public_suffix_list.dat` is a verbatim copy of the [Public Suffix List](https://publicsuffix.org/), its ICANN and private sections, pinned on 2026-11-29 (SHA-256 `09b3c047888590d40e413a2e8a80beeb7a482c3c3b17be93d70210bcfec5a6c4`). To update it:

```sh
curl -fsSL -o app/src/main/res/raw/public_suffix_list.dat https://publicsuffix.org/list/public_suffix_list.dat
```

Then run `./gradlew testDevDebugUnitTest`, which fails if a rule of the new list cannot be read, update the date and SHA-256 above, and commit the file.

## Translations

- [`i18n/TRANSLATION_KEYS.md`](i18n/TRANSLATION_KEYS.md) — the message catalog: every user-visible message with its English text and the context a translator needs.
- [`i18n/LANGUAGES.md`](i18n/LANGUAGES.md) — the registry of maintained languages and their conventions.
- [`.kiro/steering/keltkey-i18n.md`](.kiro/steering/keltkey-i18n.md) — how to add a language and how to add, change or remove a string.

`TranslationCatalogTest` fails the build when the catalog, the registry or a translation drifts from `values/strings.xml`.

## Testing

`./gradlew testDevDebugUnitTest` runs the JVM unit tests (WebAuthn/CBOR encoding, attestation checks, request/response JSON, public-suffix matching, the translation catalog). There are no instrumented tests: on-device behaviour is checked by hand by the maintainer on a Pixel 7. Every check and its latest result is in the [tests log](TESTS.md); the full procedure of each check is in the `device-test.md` of its spec folder.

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

## Third-party components

The trash icons (`app/src/main/res/drawable/ic_auto_delete.xml`, `ic_delete_forever.xml`, `ic_restore_from_trash.xml`), the ten icons for TOTP codes and passkeys (`ic_pin.xml`, `ic_passkey.xml`, `ic_content_copy.xml`, `ic_more_horiz.xml`, `ic_photo_camera.xml`, `ic_photo_library.xml`, `ic_share.xml`, `ic_keyboard.xml`, `ic_install_mobile.xml`, `ic_verified.xml`) the warning icon `ic_warning.xml` and the question-mark icon `ic_help.xml` are [Material Symbols](https://github.com/google/material-design-icons) by Google, under the [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0).

QR codes are decoded with [ZXing](https://github.com/zxing/zxing) (`com.google.zxing:core`) and the camera is driven by [CameraX](https://developer.android.com/jetpack/androidx/releases/camera), both under the [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0); CameraX's `camera-core` includes code from libyuv under the BSD 3-Clause License.

Downloads (site icons, code pictures, app lists) use [OkHttp](https://square.github.io/okhttp/) (`com.squareup.okhttp3:okhttp`) with [Okio](https://square.github.io/okio/), both under the [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0). KeltKey uses OkHttp because, unlike `HttpsURLConnection`, it lets KeltKey supply the name lookup, so a connection without a proxy goes only to the addresses KeltKey checked (address pinning, against DNS rebinding). OkHttp's copy of the Public Suffix List is left out of the APK, because KeltKey uses no OkHttp feature that reads it; `checkDevAssets` and `checkReleaseAssets` fail the build if it is packaged.

The Public Suffix List (`app/src/main/res/raw/public_suffix_list.dat`, [publicsuffix.org](https://publicsuffix.org/)) is under the [Mozilla Public License 2.0](https://www.mozilla.org/MPL/2.0/); it is shipped unchanged, so the file is its own source form.

The Info page's *KeltKey* tab shows, under *Open-source licenses*, the license texts, every open-source component the app ships with its license, and the contents of their NOTICE files. The list is generated at build time by the [AboutLibraries](https://github.com/mikepenz/AboutLibraries) Gradle plugin; the app contains no AboutLibraries library.

- **Licenses with a copyright line of their own** (MIT and the BSD licenses, whose text names the copyright holder of a single product): every component under such a license gets its own entry, headed "‹license› · ‹component›", with the original license file from its artifact (`.jar`, `.aar` or a `.jar` inside an `.aar`). The build copies the file byte for byte into the raw resource `third_party_licenses.json`, next to `third_party_notices.json`, and fails when such a component's artifact has no such file. The texts for these licenses under `app/aboutlibraries/licenses/` exist only for AboutLibraries' offline mode and are never shown.
- **The one exception is libyuv in `camera-core`:** camera-core's artifact contains no libyuv license file. libyuv's license is checked in as `app/aboutlibraries/licenses/BSD-3-Clause.json` and shown in its own line, "libyuv (in Camera Core)".
- **The Apache License 2.0** text is shown once for all its components.
- **The Mozilla Public License 2.0** text, like the Apache License's, names no product's copyright holder and is shown once.

The collecting logic is in `buildSrc` (`LicenseFiles.kt`); the app's unit tests compile and test it too.
