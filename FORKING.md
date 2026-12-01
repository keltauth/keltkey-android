# Starting a fork of KeltKey

This file is for developers who build and give out their own version of KeltKey. KeltKey shows its privacy policy only in versions signed with a certificate listed for their app id; every other version shows a short notice instead, the stub. To give out a version that shows a policy, take the steps below in this order. The full behaviour of the build is in the [technical README](TECHNICAL.md), sections [Dev and release builds](TECHNICAL.md#dev-and-release-builds) and [Developer and signed builds](TECHNICAL.md#developer-and-signed-builds).

You do not need any of this to try KeltKey on an emulator: a build without configuration is a key-less build, which installs as its own app and shows the stub (see [Emulator](TECHNICAL.md#emulator)).

## 1. Choose your app id

Your version needs its own app id, for example `org.example.keltkey`, in a domain you control. Upstream uses `app.keltkey`; do not reuse it. The build reads it from the variable `APPLICATION_ID`:

- two or more segments separated by dots, each starting with a letter, with only letters, digits and `_`;
- not starting with `localhost.` or `invalid.`: those are the app ids of builds signed with the default debug key.

Your dev builds get `‹APPLICATION_ID›.dev`, your release builds `‹APPLICATION_ID›`. Set it locally (`export APPLICATION_ID=org.example.keltkey`) and as a repository variable of your fork (step 6). A build signed with your own key and every release build fail without it.

## 2. Check the privacy policy

The privacy policy in the app describes what upstream's code does, under upstream's jurisdiction. Check that it matches your code and the law that applies to you, and adjust it where needed. It is made of the `app_privacy_*` strings in `app/src/main/res/values/strings.xml` and in every translation folder `app/src/main/res/values-*/strings.xml`; only the German version (`values-de-rDE`) is legally binding. Change every language, update `app_privacy_updated` and the catalog [`i18n/TRANSLATION_KEYS.md`](i18n/TRANSLATION_KEYS.md) in the same change, following [the translation rules](.kiro/steering/keltkey-i18n.md) and [the language registry](i18n/LANGUAGES.md). `TranslationCatalogTest` fails the build when they drift apart.

## 3. Set your developer details

The policy's *Developer* section reads "This version is developed by ‹name›. Contact: ‹e-mail›". The build takes them from `DEVELOPER_NAME` and `DEVELOPER_EMAIL`, as plain text. A release build fails without them; a dev build injects them as empty and logs which are missing. Set them locally and as repository variables (step 6).

## 4. Create your own keystore

Create one key for your dev builds and keep it outside the repository. Back it up privately: with another key, your builds install as a new app and can no longer update the old one.

```sh
keytool -genkeypair -v -keystore keltkey-dev.jks -alias keltkey-dev -keyalg EC -groupname secp256r1 \
  -validity 10000 -storetype PKCS12                                              # for PKCS12 the key password is the store password
keytool -list -v -keystore keltkey-dev.jks -alias keltkey-dev | grep 'SHA256:'   # line for debug.txt
```

Never use the default debug key (`~/.android/debug.keystore`, alias `androiddebugkey`). A build signed with it is always key-less, also when you name it in the `KELTKEY_DEV_*` variables: it has no certificate list and shows the stub.

Locally, export the four variables (all four or none):

```sh
export KELTKEY_DEV_KEYSTORE_FILE=/path/to/keltkey-dev.jks
export KELTKEY_DEV_KEYSTORE_PASSWORD=…
export KELTKEY_DEV_KEY_ALIAS=keltkey-dev
export KELTKEY_DEV_KEY_PASSWORD=…
```

## 5. List your certificate

Create the folder `app/signing-certificates/‹your app id›/` with two files, modelled on upstream's [`app/signing-certificates/app.keltkey/`](app/signing-certificates/app.keltkey/debug.txt):

- `debug.txt`: your keystore's SHA-256 fingerprint in Play Console format, one line. With your keystore and `APPLICATION_ID` set, `./gradlew assembleDev` fails and prints the line to add: "The signing certificate ‹AA:BB:…› is not on app/signing-certificates/‹your app id›/debug.txt. Add this line there if this is your key (see FORKING.md)." `keytool -list -v -keystore keltkey-dev.jks -alias keltkey-dev` prints the same value on its `SHA256:` line.
- `release.txt`: only comment lines (starting with `#`) until your first Play upload; then the Play app signing certificates, as in the [release procedure](TECHNICAL.md#release-procedure-google-play).

A build reads only its own app id's folder, so upstream's `app.keltkey/` folder has no effect on your builds, and yours none on upstream's. Every folder is still checked in every build: its name must be a valid app id and it must hold both files.

## 6. Configure your fork's GitHub Actions

In your fork, under *Settings › Secrets and variables › Actions*:

- **Secrets:** `KELTKEY_DEV_KEYSTORE_BASE64` (the keystore as one line of Base64: `base64 -w0 keltkey-dev.jks` on Linux, `base64 < keltkey-dev.jks` on macOS), `KELTKEY_DEV_KEYSTORE_PASSWORD`, `KELTKEY_DEV_KEY_ALIAS` (`keltkey-dev`), `KELTKEY_DEV_KEY_PASSWORD`.
- **Variables:** `APPLICATION_ID`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL`.

Until all seven are set, every push, manual run and pull request from a branch of your fork fails at the step *Check the configuration* with "Missing repository configuration: ‹names›. See FORKING.md."

## 7. What to expect

| Build | Signing | App id | Name | Privacy policy section | Warning |
|---|---|---|---|---|---|
| local, no `KELTKEY_DEV_*` | default debug key | `localhost.keltkey.k‹khash7›` | KeltKey ‹khash7› | stub | yes |
| fork or Dependabot pull request in CI | the runner's default debug key | `invalid.keltkey.pr‹n›.k‹khash7›` | KeltKey PR #‹n› | stub (APK not uploaded) | yes |
| `KELTKEY_DEV_*` with alias `androiddebugkey` | that keystore | as the two rows above | as above | stub | yes |
| own key, on `‹APPLICATION_ID›/debug.txt` (upstream's CI, a fork's CI, local) | own key | `‹APPLICATION_ID›.dev` | KeltKey Dev (the developer build) | policy | no |
| own key, not on the list | — | — | — | no build | — |
| own key, `APPLICATION_ID` unset or invalid | — | — | — | no build | — |
| release | upload key (later release change) | `‹APPLICATION_ID›` | KeltKey | per `‹APPLICATION_ID›/release.txt` | no |
| release without `APPLICATION_ID`, `DEVELOPER_NAME`, `DEVELOPER_EMAIL` or `LOGGING` | — | — | — | no build | — |
| first key-less run without `debug.keystore` | — | — | — | no build; the keystore now exists | — |

‹khash7› is the key hash, the first 7 hex characters of the signing certificate's SHA-256; ‹n› is the pull request number.

- **An unlisted own key fails the build**, locally and in CI, with the message of step 5.
- **Pull requests to upstream** come from a fork, so upstream's CI builds them key-less: it builds, tests and lints them and uploads the reports, but no APK.
- **A pull request that adds or changes a dependency** must also update `gradle/verification-metadata.xml`: run `docs/scripts/update-verification-metadata.sh`, or take the file from the artifact `verification-metadata` of the pull request's CI run (see [TECHNICAL.md, Dependency verification](TECHNICAL.md#dependency-verification)). Without it, the build fails with "Dependency verification failed".
- **The first key-less build on a new machine stops** after creating the default debug keystore, within seconds and without an APK: "Created the default debug keystore. Run the build again; it now gets its app id from this key. (Or run ./gradlew prepareDebugKeystore first.)" Run the build again.
- **A key-less build that packaged an APK ends with a warning** (the task `packageDev` ran; not when it was up to date) that its APK is for an emulator only (see [Emulator](TECHNICAL.md#emulator)).
