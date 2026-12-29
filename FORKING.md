# Starting a fork of KeltKey

This file is for developers who build and give out their own version of KeltKey. KeltKey shows its privacy policy only in versions signed with a certificate listed for their app id; every other version shows a short notice instead, the stub. To give out a version that shows a policy, take the steps below in this order. The full behaviour of the build is in the [technical README](TECHNICAL.md), sections [Dev and release builds](TECHNICAL.md#dev-and-release-builds) and [Developer and signed builds](TECHNICAL.md#developer-and-signed-builds).

You do not need any of this to try KeltKey on an emulator: build the key-less insecure test build, `./gradlew assembleInsecure` without configuration, which installs as its own app, accepts the emulator's software keys and shows the stub (see [Emulator](TECHNICAL.md#emulator)). A key-less dev build installs there too, but stops at the TEE gate. Key-less builds need none of the steps below. A build that shows your policy needs an app id that names a domain you control (step 1) and the proof of possession published there (step 6).

A fork that does not publish, and only runs KeltKey on your own phones, may stay with the dev build, if you consciously decide so. Its app id may then name a domain that is not registered (step 1), and it needs no Google Cloud and no HSM, which only publishing to Google Play needs (step 7).

## 1. Choose your app id

Your version needs its own app id that names a domain you control, for example `org.example.keltkey` for `example.org`; step 6 publishes its proof there. Upstream uses `app.keltkey`; do not reuse it. Write the domain's labels in reverse order and replace each `-` with `_`: `my-site.com` gives `com.my_site.keltkey`. The proof covers app ids, so a domain that cannot be written as an app id cannot be used for one. The build reads the app id from the variable `APPLICATION_ID`:

- two or more segments separated by dots, each starting with a letter, with only letters, digits and `_`;
- not starting with `localhost.`: those are the app ids of builds signed with the default debug key.

For a fork that does not publish and stays with the dev build (see the top), you may use a name that can never be registered, for example under `.internal`: `internal.example.keltkey` names `example.internal`. Its own proof-of-possession check (step 6) then fails, because nobody can publish a proof for that name, and you may merge your pull request in your fork anyway. Such a folder cannot be sent upstream.

Your dev builds get `‹APPLICATION_ID›.dev`, your release builds `‹APPLICATION_ID›`. Set it locally (`export APPLICATION_ID=org.example.keltkey`) and as a repository variable of your fork (step 7). Without it, dev builds are key-less builds, and release builds fail.

## 2. Check the privacy policy

The privacy policy in the app describes what upstream's code does, under upstream's jurisdiction. Check that it matches your code and the law that applies to you, and adjust it where needed. It is made of the `app_privacy_*` strings in `app/src/main/res/values/strings.xml` and in every translation folder `app/src/main/res/values-*/strings.xml`; only the German version (`values-de-rDE`) is legally binding. Change every language, update `app_privacy_updated` and the catalog [`i18n/TRANSLATION_KEYS.md`](i18n/TRANSLATION_KEYS.md) in the same change, following [the translation rules](.kiro/steering/keltkey-i18n.md) and [the language registry](i18n/LANGUAGES.md). `TranslationCatalogTest` fails the build when they drift apart.

## 3. Set your developer details

The policy's *Developer* section reads "This version is developed by ‹name›. Contact: ‹e-mail›". The build takes them from `DEVELOPER_NAME` and `DEVELOPER_EMAIL`, as plain text. A release build fails without them; a dev build injects them as empty and logs which are missing. Set them locally and as repository variables (step 7).

## 4. Create your own keystore

Create one key for your dev builds and keep it outside the repository. Back it up privately: with another key, your builds install as a new app and can no longer update the old one. Gradle never gets this key: a separate step signs your builds with it (step 8).

```sh
keytool -genkeypair -v -keystore keltkey-dev.jks -alias keltkey-dev -keyalg EC -groupname secp256r1 \
  -validity 10000 -storetype PKCS12                                              # for PKCS12 the key password is the store password
keytool -list -v -keystore keltkey-dev.jks -alias keltkey-dev | grep 'SHA256:'   # line for certificates.txt
```

Never use the default debug key (`~/.android/debug.keystore`, alias `androiddebugkey`) as your dev key: Gradle signs key-less builds with it, so it would reach Gradle.

For the helper, set the keystore file and alias (no password):

```sh
export KELTKEY_DEV_KEYSTORE_FILE=/path/to/keltkey-dev.jks
export KELTKEY_DEV_KEY_ALIAS=keltkey-dev
```

Type the passphrase at the helper's prompt (apksigner asks for it), or pipe it through standard input; never store it in `.env` or the shell environment.

## 5. List your certificate

Create two folders, each holding only the file `certificates.txt`, modelled on upstream's [`app/signing-certificates/app.keltkey.dev/`](app/signing-certificates/app.keltkey.dev/certificates.txt) and [`app/signing-certificates/app.keltkey/`](app/signing-certificates/app.keltkey/certificates.txt):

- `app/signing-certificates/‹your app id›.dev/certificates.txt`: your keystore's SHA-256 fingerprint in Play Console format, one line. When it is missing, the signing helper (step 8) deletes the APK it signed and prints the line to add: "‹your app id›.dev is signed with ‹AA:BB:…›, which is not on app/signing-certificates/‹your app id›.dev/certificates.txt."; the signing job in CI names the same fingerprint. `keytool -list -v -keystore keltkey-dev.jks -alias keltkey-dev` prints the same value on its `SHA256:` line.
- `app/signing-certificates/‹your app id›/certificates.txt`: only comment lines (starting with `#`) until your first Play upload; then the Play app signing certificates, as in the [release procedure](TECHNICAL.md#release-procedure-google-play).
- Only if you use the checkbox *Also build a release build signed with a throwaway key* of a manual *build-apk* run: `app/signing-certificates/‹your app id›.fakerelease/certificates.txt` with only comment lines, modelled on upstream's [`app.keltkey.fakerelease/`](app/signing-certificates/app.keltkey.fakerelease/certificates.txt). That release build has the app id `‹your app id›.fakerelease` and a key that exists only during the run, so its list stays empty and it shows the stub. Without the folder, its job fails in `checkReleaseVariables`, naming the folder.

With `APPLICATION_ID` set, a dev build fails without the `.dev` folder, and a release build without the other one. A build compiles in only its own app id's list, so upstream's folders have no effect on your builds, and yours none on upstream's. Every folder is still checked in every build: its name must be a valid app id, it must hold `certificates.txt` and nothing else, and no fingerprint may be on both `‹your app id›/` and `‹your app id›.dev/`.

## 6. Publish the proof of possession

A pull request that adds, changes or deletes a folder in `app/signing-certificates/` must show that the owner of the folder's app id controls the domain that app id names. The check *proof of possession* reads the proof when the pull request arrives. The domain is the app id without a final `.dev`, its labels in reverse order with each `_` read as `-`, cut to the registrable domain by the Public Suffix List: `org.example.keltkey` and `org.example.keltkey.dev` name `example.org`, `io.github.jane.keltkey` names `jane.github.io`.

Publish one entry `‹full app id›=‹fingerprint›` for every fingerprint of every folder of the pull request, and `‹full app id›=-` for a folder that is empty or that the pull request deletes:

- **DNS TXT record** at `_keltkey-signing.‹domain›`, for example:

  ```
  _keltkey-signing.example.org.  TXT  "org.example.keltkey.dev=AA:BB:…"
  _keltkey-signing.example.org.  TXT  "org.example.keltkey=-"
  ```

  Each TXT string holds one entry; put several entries in separate strings or records, not in one string.
- **Or a file**, read only when that name has no TXT record: `https://‹domain›/.well-known/keltkey-signing.txt`, one entry per line, lines starting with `#` ignored. The file is read without following redirects, so serve it at exactly `https://‹domain›/.well-known/keltkey-signing.txt`. On GitHub Pages, add an empty `.nojekyll` file (Jekyll skips folders starting with `.`).

The published fingerprints of each app id must equal its `certificates.txt` exactly; otherwise the check fails and says what differs. The check runs only at pull request time: you may remove the records after the merge, and nothing checks them again. It is not a security boundary, because a pull request runs its own version of the workflow; the maintainer's review is.

## 7. Configure your fork's GitHub Actions

In your fork, under *Settings › Secrets and variables › Actions*:

- **Secrets:** `KELTKEY_DEV_KEYSTORE_BASE64` (the keystore as one line of Base64: `base64 -w0 keltkey-dev.jks` on Linux, `base64 < keltkey-dev.jks` on macOS), `KELTKEY_DEV_KEYSTORE_PASSWORD`, `KELTKEY_DEV_KEY_ALIAS` (`keltkey-dev`), `KELTKEY_DEV_KEY_PASSWORD`. Only the signing jobs `sign`, `sign-nolog` and `sign-insecure` get them; the build jobs, and so Gradle, never do.
- **Variables:** `APPLICATION_ID`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL`.

Until the three variables are set, every push and manual run fails at the step *Check the configuration* with "Missing repository configuration: ‹names›. See FORKING.md.", and a pull request from a branch of your fork fails there too when `APPLICATION_ID` is set but `DEVELOPER_NAME` or `DEVELOPER_EMAIL` is not. Until the four secrets are set, the signing jobs `sign` and `sign-nolog` fail on pushes and manual runs, and `sign-insecure` on manual runs with *INSECURE*, with "Missing repository secrets: ‹names›. See FORKING.md."; on pull requests they skip signing with a notice.

To publish to Google Play, sign with your own key in Google Cloud HSM: take the one-time setup of [Signing with the Cloud HSM key](TECHNICAL.md#signing-with-the-cloud-hsm-key) in TECHNICAL.md, which creates your Google Cloud project's HSM key with the configuration `infra/play-signing/` and sets its values as repository variables. Create the environment `play-signing` with the deployment branches `main` and `diagnostic/*`, create the rulesets, and turn on release immutability, as in the [release procedure](TECHNICAL.md#release-procedure-google-play); the environment needs no secret and no variable. Optionally, set the repository variables and secrets that step 8 of the one-time setup names and start `check-play-signing` on `main` to check your Google Cloud setup (see [Checking the Google Cloud setup](TECHNICAL.md#checking-the-google-cloud-setup)); a fork that never starts it needs none of them. You publish with the workflow `prepare-play-hsm`, and your first upload registers the HSM key's certificate (see [The first upload](TECHNICAL.md#the-first-upload)), so you need no upload key reset. It needs no repository variable for the version: `PLAY_VERSION_CODE_OFFSET` and `VERSION_RUN_OFFSET` count as 0 when unset.

## 8. Sign your builds

With `APPLICATION_ID` set, `./gradlew assembleDev` writes the unsigned `app/build/outputs/apk/dev/‹APPLICATION_ID›.dev-logging-unsigned.apk` (`-nolog-unsigned.apk` with `LOGGING=off`), which Android does not install. Sign it with the helper:

```sh
docs/scripts/sign-dev-apk.sh           # signs the APK of the last assembleDev: ‹APPLICATION_ID›.dev-logging.apk or -nolog.apk
docs/scripts/sign-dev-apk.sh --phone   # the same, then installs it on the phone connected by USB (adb -d install -r)
docs/scripts/sign-dev-apk.sh --insecure   # signs the insecure test build of the last assembleInsecure: ‹APPLICATION_ID›.dev.insecure-logging.apk
```

The helper signs with `apksigner`, checks that the signed APK has exactly one signer and that its certificate is on `‹APPLICATION_ID›.dev/certificates.txt`, and deletes the signed APK otherwise; the insecure build's signer is checked against the same `.dev` list. `docs/scripts/sign-dev-apk.sh ‹file›-unsigned.apk` signs a named file, for example an unsigned CI artifact, next to it. Signing needs the SDK's build-tools 37.0.0 (`sdkmanager "build-tools;37.0.0"`, or Studio's SDK Manager); key-less builds do not.

In Android Studio, the shared run configurations *Phone, with logging* and *Phone, without logging* build, sign in the Terminal tool window and install on the phone. Studio's Gradle sees `APPLICATION_ID` only when Studio has it in its environment (see [TECHNICAL.md, Building](TECHNICAL.md#building)). Studio's plain *Run ▶* installs Gradle's output directly, so it works only for key-less builds.

## 9. What to expect

| Build | Signing | App id | Name | Privacy policy section | Warning |
|---|---|---|---|---|---|
| local, no `APPLICATION_ID` | default debug key, by Gradle | `localhost.keltkey.k‹khash7›` | KeltKey ‹khash7› | stub | yes |
| fork pull request in CI, or a Dependabot one whose run gets no `vars` | the runner's default debug key, by Gradle | `localhost.keltkey.pr‹n›.k‹khash7›` | KeltKey PR #‹n› | stub (APK not uploaded) | yes |
| `APPLICATION_ID` set: Gradle's output (local; CI's `build`; a Dependabot pull request whose run gets `vars` stops here) | none: `…-unsigned.apk`, not installable | `‹APPLICATION_ID›.dev` | KeltKey Dev | — | no |
| the same, signed by `docs/scripts/sign-dev-apk.sh` or CI's `sign` / `sign-nolog` with a key on `‹APPLICATION_ID›.dev/certificates.txt` | that key | `‹APPLICATION_ID›.dev` | KeltKey Dev | policy | no |
| the same, key not on that list (also: the list is empty) | — | — | — | not signed: the signing step refuses and names the fingerprint | — |
| local, no `APPLICATION_ID`, `assembleInsecure` | default debug key, by Gradle | `localhost.keltkey.k‹khash7›.insecure` | Insecure KeltKey ‹khash7› | stub | yes |
| `APPLICATION_ID` set, `assembleInsecure`: Gradle's output (local; CI's `build-insecure`) | none: `…-unsigned.apk`, not installable | `‹APPLICATION_ID›.dev.insecure` | Insecure KeltKey | — | yes: the insecure warning |
| the same, signed by `docs/scripts/sign-dev-apk.sh --insecure` or CI's `sign-insecure` with a key on `‹APPLICATION_ID›.dev/certificates.txt` | that key | `‹APPLICATION_ID›.dev.insecure` | Insecure KeltKey | stub | yes: the insecure warning, at its Gradle build |
| `APPLICATION_ID` invalid, or `app/signing-certificates/‹APPLICATION_ID›.dev/` missing | — | — | — | no dev build | — |
| release | the HSM key, by the job `sign` of `prepare-play-hsm.yml` | `‹APPLICATION_ID›` | KeltKey | per `‹APPLICATION_ID›/certificates.txt` | no |
| release without `APPLICATION_ID`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL`, `LOGGING`, `RELEASE_VERSION_CODE` or `RELEASE_VERSION_NAME`, or without the folder `‹APPLICATION_ID›/` | — | — | — | no build | — |
| first key-less run without `debug.keystore` | — | — | — | no build; the keystore now exists | — |

‹khash7› is the key hash, the first 7 hex characters of the signing certificate's SHA-256; ‹n› is the pull request number.

- **An unlisted key never gives a signed APK:** the build succeeds, but the signing job refuses before signing, and the helper deletes its signed output, both with the message of step 5.
- **Pull requests to upstream** come from a fork, so upstream's CI builds them key-less: it builds, tests and lints them and uploads the reports, but no APK. A pull request that changes `app/signing-certificates/` also needs the proof of step 6.
- **A pull request that adds or changes a dependency** must also update `gradle/verification-metadata.xml`: run `docs/scripts/update-verification-metadata.sh` and commit the file (see [TECHNICAL.md, Dependency verification](TECHNICAL.md#dependency-verification)). Without it, CI's `build` fails on the missing checksums for such a pull request, with "Dependency verification failed".
- **The first key-less build on a new machine stops** after creating the default debug keystore, within seconds and without an APK: "Created the default debug keystore. Run the build again; it now gets its app id from this key. (Or run ./gradlew prepareDebugKeystore first.)" Run the build again.
- **A key-less build that packaged an APK ends with a warning** (the task `packageDev` or `packageInsecure` ran; not when it was up to date): "Use it for tests only, never with real accounts.", and that its key can change. A developer build that packaged an insecure APK ends with the insecure warning instead: it accepts keys that the phone's hardware does not protect, for tests only (see [Emulator](TECHNICAL.md#emulator)).
