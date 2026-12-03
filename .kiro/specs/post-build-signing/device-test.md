# Post-build signing: manual checklist

Checks of the signing change ([design](design.md)). They are `TESTS.md` checks **353–362**.

- **Before the merge, 353–356:** run by the implementer on this change's pull request. 356 waits until the maintainer
  has published the TXT record of design §8.7.
- **357–361:** run by the maintainer on his phone, an emulator and Android Studio, before or after the merge.
- **After the merge, 362:** the first fork and Dependabot pull requests.

**Result:** not run yet.

## Before the merge

- [ ] **353 — The build job has no secret.** `grep -n 'secrets\.' .github/workflows/build-apk.yml` shows matches only
  inside the jobs `sign` and `sign-nolog`. **Expected:** the pull request run's `build` job has no step *Decode dev
  keystore* or *Check the signing certificate*, runs *Test the signing helper*, and uploads
  `keltkey-dev-logging-unsigned` with a retention of 1 day, holding `app.keltkey.dev-logging-unsigned.apk`;
  `apksigner verify` rejects that file. Record the run URL. **Result:**
- [ ] **354 — The signing job signs with the dev key.** Same run. **Expected:** `sign` has no checkout and no Gradle
  step; its log line and summary show the SHA-256
  `19:DB:C6:2D:88:8A:C7:A2:FE:DD:DF:D7:9B:5E:78:BC:89:79:03:E2:E6:C5:A8:4D:AB:2D:5D:44:7E:07:78:6A`, the CN of the
  dev keystore, "On the list …: yes", "Release list: empty: …" and "Developer variables: both set"; it uploads
  `keltkey-dev-logging-apk`, whose `app.keltkey.dev-logging.apk` has exactly one signer with that fingerprint
  (`apksigner verify --print-certs`) and passes `zipalign -c -P 16 -v 4`. Record the run URL. **Result:**
- [ ] **355 — The dev build without logging.** One `workflow_dispatch` of *build-apk* on this change's branch with
  *LOGGING* `off`. **Expected:** `build`, `build-nolog`, `sign`, `sign-nolog` and `combine` pass; `sign-nolog`
  uploads `keltkey-dev-nolog-apk` with `app.keltkey.dev-nolog.apk` signed by the same fingerprint; `combine` uploads
  `keltkey-dev-apks` with both signed APKs and no unsigned one. Record the run URL. **Result:**
- [ ] **356 — The proof of possession.** **Expected:** before the TXT record exists, *proof of possession* fails for
  `app.keltkey` and `app.keltkey.dev`, naming `_keltkey-signing.keltkey.app` and
  `https://keltkey.app/.well-known/keltkey-signing.txt`. After the maintainer has published the record of design §8.7,
  a re-run passes: the summary lists both folders with the source "the TXT record _keltkey-signing.keltkey.app",
  `app.keltkey.dev` with 1 listed and 1 published, `app.keltkey` with 0 and `-`. Record both run URLs. **Result:**

## The maintainer's checks

- [ ] **357 — Installing over the previous build.** On the maintainer's phone with the previous *KeltKey Dev*
  installed, `adb install -r app.keltkey.dev-nolog.apk` from 355 (and the logging APK from 354). **Expected:** the
  install succeeds and keeps passkeys and codes; the Info page shows the privacy policy and the build line
  "Build: keltauth/keltkey-android@‹chash7›" (or "…#‹n› (‹chash7›)" for 354) without a key. **Result:**
- [ ] **358 — The local helper with the dev key.** `APPLICATION_ID=app.keltkey ./gradlew assembleDev`, then
  `docs/scripts/sign-dev-apk.sh --phone` with `KELTKEY_DEV_KEYSTORE_FILE` and `KELTKEY_DEV_KEY_ALIAS` in `.env` and
  the two password variables deleted from `.env` and the shell profile. **Expected:** no warning about a password
  variable; apksigner asks for the passphrase once and does not echo it; the helper prints "Signed
  app/build/outputs/apk/dev/app.keltkey.dev-logging.apk with 19:DB:…:6A." and installs it over the CI build on the
  phone, keeping its data; no `.idsig` file is left. A wrong passphrase fails without a signed file. **Result:**
- [ ] **359 — The Phone run configurations.** Android Studio started with `APPLICATION_ID=app.keltkey` in its
  environment; *Phone, with logging*, then *Phone, without logging*. **Expected:** each builds, opens the Terminal
  tool window with apksigner's prompt, signs and installs on the phone; the Info line "System log:" matches the build.
  Restarted without `APPLICATION_ID`, the same configuration installs a key-less build without a prompt. **Result:**
- [ ] **360 — The Emulator run configurations.** With an emulator running and Studio started with `APPLICATION_ID`:
  *Emulator, with logging, with bypass file* and *Emulator, without logging, without bypass file*. **Expected:** the
  prompt appears in the Terminal tool window; `app.keltkey.dev` is installed on the emulator only, the bypass file is
  set or removed, and KeltKey restarts. Restarted without `APPLICATION_ID`, the configurations install the key-less
  build without a prompt, as before this change, also while the signed developer APK of the first run is still in
  `app/build/outputs/apk/dev/`. The key-less runs need no build-tools 37.0.0 (the helper's test covers an SDK
  without them). **Result:**
- [ ] **361 — The build line of a stub build.** On the emulator, an `APPLICATION_ID=app.keltkey` build signed by hand
  with `apksigner sign` and a throwaway key (not through the helper), installed after uninstalling `app.keltkey.dev`.
  **Expected:** the Info page shows the stub, and the build line reads "Build: local, key ‹khash7›" with the first 7
  hex characters of the throwaway key's SHA-256. A key-less build still reads "Build: local, key ‹khash7›" with its
  own key hash. **Result:**

## After the merge

- [ ] **362 — Fork and Dependabot pull requests.** **Expected:** a fork's pull request builds key-less as
  `localhost.keltkey.pr‹n›.k‹khash7›`, uploads no APK, and `sign` is skipped; a Dependabot pull request's `build`
  passes, and `sign` is skipped or ends with the notice "This pull request run has no dev key …" without uploading.
  **Result:**
