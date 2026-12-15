# Test apps for the device checks

Two small apps that some device checks of [`app-check-on-use`](../../.kiro/specs/app-check-on-use/device-test.md)
(design §15) and of [`global-addresses-and-unlisted-origins`](../../.kiro/specs/global-addresses-and-unlisted-origins/device-test.md)
(design §8.2) need. They are **not part of the app build**: the root `settings.gradle.kts` does not include them, so
the gate and the release builds never build them; `build-apk` builds them strictly for a pull request with a
build-system change (see *Dependency verification* below) and on a manual run with *Also build the test apps* (see
*From GitHub without building* below). Build them yourself only when you run those checks. Both
are debug-signed and never published.

| App | Folder | Application id | Device checks |
|---|---|---|---|
| Probe test app, label *Probe* | [`probe/`](probe/) | `app.keltkey.testapp.probe` | 319, 320, 321 (b), (c), 322, 324 (c), 334, 335, 401, 402 |
| Slot occupier app, label *Slots* | [`slots/`](slots/) | `app.keltkey.testapp.slots` | 325 |

## Building and installing

Each folder is a standalone Gradle build with its own `settings.gradle.kts`. It reads the app's version catalog
(`gradle/libs.versions.toml`) and is built with the repository's Gradle wrapper, from the repository root, with the
same environment as the app (`ANDROID_HOME` or a `local.properties` in the test app's folder; see `TECHNICAL.md`,
*Building*):

```sh
./gradlew -p tools/test-apps/probe assembleDebug
adb install -r tools/test-apps/probe/app/build/outputs/apk/debug/app-debug.apk

./gradlew -p tools/test-apps/slots assembleDebug
adb install -r tools/test-apps/slots/app/build/outputs/apk/debug/app-debug.apk
```

**Copies.** The Gradle property `copy=‹n›` appends `.copy‹n›` to the application id and ` ‹n›` to the label
(*Probe 2*, *Slots 3*, …). Build and install one copy at a time, because every build writes the same APK path:

```sh
for n in 2 3; do
  ./gradlew -p tools/test-apps/probe assembleDebug -Pcopy=$n
  adb install -r tools/test-apps/probe/app/build/outputs/apk/debug/app-debug.apk
done
```

Remove them afterwards with `adb uninstall app.keltkey.testapp.probe`, `adb uninstall app.keltkey.testapp.probe.copy2`
and so on.

**From GitHub without building.** A manual run of *build-apk* (*Run workflow*, any branch) with *Also build the test
apps* ticked builds the probe as copies 1 to 3 and the slot occupier as copies 1 to 17, each with `-Pcopy=‹n›` and strict
dependency verification, and uploads them as the artifact `keltkey-test-apps`. Each APK is named after its application
id, `app.keltkey.testapp.probe.copy1.apk` to `app.keltkey.testapp.probe.copy3.apk` and
`app.keltkey.testapp.slots.copy1.apk` to `app.keltkey.testapp.slots.copy17.apk`, with the labels *Probe 1* … *Probe 3*
and *Slots 1* … *Slots 17*. The unnumbered originals are not in it. The APKs are signed with the run's debug key, which
is new on every run, so uninstall the copies of an earlier run before installing those of another (spec
`build-test-apps` M1–M4).

## Dependency verification

The test apps take their dependencies from the same repositories as the app, with the same filters
(dependency-verification M20), and are verified like the app (test-app-verification M1). The root
`gradle/verification-metadata.xml` does not apply to a separate build, so each test app has its own file,
[`probe/gradle/verification-metadata.xml`](probe/gradle/verification-metadata.xml) and
[`slots/gradle/verification-metadata.xml`](slots/gradle/verification-metadata.xml), with the app's
rules: the same allowed head, only new entries, and aapt2 for Linux, macOS and Windows. As in the app's build, each
test app's `settings.gradle.kts` fails a build whose verification mode is not strict, and its `gradle.properties` sets
strict mode.

**Updating their files.** Do not edit them by hand. After changing a dependency, run
`docs/scripts/update-verification-metadata.sh` from the repository root: it writes the app's file and both test apps'
files, accepts only new entries, and restores all three when it refuses one. Review the new checksums with
`git diff`, and commit the files together. `docs/scripts/update-verification-metadata.sh --verify` builds the app and
both test apps strictly without writing a file. In `build-apk`, a pull request with a build-system change compares each
file with the base and builds both test apps strictly, and a Dependabot update gets the regenerated files on its
`deps-verify` branch together with the app's. See `TECHNICAL.md`, *Dependency verification*.

## The probe test app

It stands in for an app that probes silently which sites the user has passkeys for. It declares
`CREDENTIAL_MANAGER_QUERY_CANDIDATE_CREDENTIALS`, `CREDENTIAL_MANAGER_SET_ALLOWED_PROVIDERS` and
`CREDENTIAL_MANAGER_SET_ORIGIN` (a normal permission, so it can set an origin like a browser) and calls
`CredentialManager.prepareGetCredential` with one `GetPublicKeyCredentialOption` per rpId, with `allowedProviders` set
to KeltKey's provider service (`‹KeltKey package›/app.keltkey.provider.KeltKeyCredentialProviderService`). No system
sheet appears. No site's `assetlinks.json` names it.

- **KeltKey package:** the application id of the KeltKey build under test. A dev build's id depends on
  `APPLICATION_ID` and, for a key-less build, on its signing key; find it with `adb shell pm list packages | grep -i keltkey`.
- **rpIds:** one per line.
- **Origin:** when not empty, every request sets it as typed (`setOrigin`, and the create request's origin). With it
  the probe counts as a browser that is not on KeltKey's list of trusted browsers (checks 401, 402). Leave it empty
  for the checks of `app-check-on-use`.
- **One after another** sends the requests in turn; **Burst** sends them all at once (checks 320, 334). Tap a button
  again to repeat a request for an rpId already asked for (checks 320, 322).
- **After 15 s** starts a short foreground service that waits 15 s and then sends the requests one after another, so
  the probe asks while KeltKey's Check dialog is in front (check 335).
- **Sign in with the sheet** sends a sign-in request through `getCredential` for the first rpId of the list. Android
  shows the system sheet only when KeltKey offers an entry; otherwise the call ends with an error and no sheet
  appears (check 401).
- **Create with excludeCredentials** sends a create request for the rpId of its field, with a generated user and
  `excludeCredentials` set to the credential id of its field (base64url; the id of a passkey KeltKey holds, check
  324 (c)). When the id field is empty, the request has no `excludeCredentials` (check 402).

Each request adds a result line, `‹rpId›: hasCredentialResults=true|false` or `‹rpId›: error …`, `sign-in ‹rpId›: ok`
or `sign-in ‹rpId›: error …`, and `create ‹rpId›: ok` or `create ‹rpId›: error …`, on screen and in the log
(`adb logcat -s KeltKeyProbe`).

## The slot occupier app

It occupies Keystore operation slots so that keystore2 prunes KeltKey's operation (check 325). On **Start** it waits
the start delay, then creates its own EC P-256 key **without** user authentication, on StrongBox or in the TEE as
chosen, and calls `Signature.initSign` on it without finishing, so it holds one operation until **Stop** (or until
Android ends its short foreground service after about three minutes). The status line and the log
(`adb logcat -s KeltKeySlots`) say whether the operation is held or why it failed.

keystore2 prunes the operation with the highest malus (its owner's operation count plus an age step), so KeltKey's
single operation is chosen only when the other slots are held by several apps with one young operation each. Install
at least the backend's slot count plus one copies (StrongBox typically 3–4, the TEE 15–16). The start delay is 6 s
plus the copy's number, so copies started together begin one after another: tap **Start** in each copy, then start
KeltKey's flow; more than 5 s after KeltKey's prompt succeeded, while its slow download still runs, the copies open
their operations. To free the slots for sure afterwards, tap **Stop** or force-stop the copies
(`adb shell am force-stop app.keltkey.testapp.slots.copy2`, …).
