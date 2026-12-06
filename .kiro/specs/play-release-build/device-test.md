# CI release build for Google Play: manual checklist

Checks of the workflow `.github/workflows/play-release.yml` and of the release procedure ([design](design.md),
`TECHNICAL.md` *Release procedure (Google Play)*). They are `TESTS.md` checks **392–399**. Check 392 runs on this
change's pull request. The workflow can run only after the merge and after the maintainer's one-time setup, so the
maintainer runs 393–399, in this order: each check uses the GitHub releases of the checks before it, and a GitHub
release is never deleted. The evidence is the run's page and its job summaries (`gh api …/actions/runs`,
`…/actions/jobs/‹id›/logs`), the artifact, Play Console and the phone. Each result records the run's URL.

**Result:** not run yet.

## Before the merge

- [ ] **392 — The pull request's checks.** The pull request's runs of *build-apk* and *tests*. **Expected:** `build`
  passes in the strict mode (the change touches `app/build.gradle.kts` and `buildSrc`), so
  `update-verification-metadata.sh --verify` built the release task set with the placeholders of design §4.3. The
  jobs `play-version`, `play-bundle-check` and `sign-bundle` of *tests* ran and passed, and `tests` passed. The log
  of `sign-bundle` shows the paths of `jarsigner`, `keytool`, `zip` and `unzip` (`type -P`).
  `play-release.yml` started no run. **Result:**

## After the merge

- [ ] **393 — The one-time setup.** After steps 1–4 of *One-time setup*. **Expected:** the environment
  `google-play` has the required reviewer (the maintainer) with *Prevent self-review* off, admin bypass off, the
  deployment rules *Tag* `v*` and *Tag* `diagnostic-*` and no branch rule, and the three secrets
  `PLAY_UPLOAD_KEYSTORE_BASE64`, `PLAY_UPLOAD_KEYSTORE_PASSWORD` and `PLAY_UPLOAD_KEY_ALIAS`. No repository secret has
  one of these names. The tag ruleset is active, targets `v*` and `diagnostic-*`, has *Restrict creations*, *Restrict
  updates* and *Restrict deletions*, and lists only the maintainer to bypass. The repository variables
  `APPLICATION_ID`, `DEVELOPER_NAME` and `DEVELOPER_EMAIL` are set. The upload key is an RSA key (`keytool -list -v` shows "Subject
  Public Key Algorithm: 4096-bit RSA key"). The upload certificate's SHA-256 (`keytool -list -v … | grep SHA256:`) is
  recorded, and the keystore and its passphrase are backed up in two places. **Result:**
- [ ] **394 — The release `v0.0.1`.** A GitHub release with the new tag `v0.0.1` on `main`. **Expected:** one run of
  *play-release*. `version` passes; its summary shows *release from main*, `versionName` `0.0.1`, `versionCode` 100,
  `LOGGING` off and the release's commit. `build` passes: `bundleRelease` with `checkReleaseNoLogging` ("0
  android.util.Log calls found" in `reports-release`), and the bundle check's summary shows `app.keltkey`, 100 and
  `0.0.1`. `sign` waits for the approval and, once approved, passes: no checkout and no Gradle in its log; its
  summary shows `app.keltkey-0.0.1.aab`, the version, the tag `v0.0.1` at the commit, and the upload certificate's
  SHA-256, equal to the one of 393; the log has the line "Upload certificate SHA-256 (Play Console format): …" and
  the post step's "Upload keystore removed, if there was one.". The artifact `keltkey-play-0.0.1` holds only
  `app.keltkey-0.0.1.aab`; on a computer, `jarsigner -verify` prints "jar verified." for it and `keytool -printcert
  -jarfile` shows one signer, the upload certificate. The GitHub release `v0.0.1` has no asset besides GitHub's
  source archives. **Result:**
- [ ] **395 — The draft upload.** Steps 2 and 3 of *The first upload*. **Expected:** Play Console accepts
  `app.keltkey-0.0.1.aab` in a draft release of the internal testing track (`versionCode` 100, `versionName`
  0.0.1); the draft is neither sent for review nor rolled out. Play app signing is set up, and the *Upload key
  certificate* SHA-256 equals the one of 394. The app signing fingerprints are copied, one per signing scheme, and
  their number is recorded. **Result:**
- [ ] **396 — The fingerprint pull request.** Step 4 of *The first upload*. **Expected:** the TXT record
  `_keltkey-signing.keltkey.app` holds one entry `app.keltkey=‹fingerprint›` per fingerprint of 395; the pull request
  that adds them to `app/signing-certificates/app.keltkey/certificates.txt` passes *proof of possession*, `build` and
  `tests`, and is merged. No upload key fingerprint is on the list. **Result:**
- [ ] **397 — The release `v0.1.0`.** Step 5 of *The first upload*, after the merge of 396. **Expected:** the run
  passes as in 394, with `versionName` `0.1.0` and `versionCode` 10000, and gives `keltkey-play-0.1.0`. In the
  internal testing draft the bundle of `v0.1.0` replaces that of `v0.0.1`, and Play accepts it; it is rolled out to
  internal testers only. Installed from the internal testing track, the app shows the privacy policy, not the stub,
  and its Info page shows "Build: keltauth/keltkey-android@‹7-character commit of v0.1.0›" and "System log: no
  messages (normal version)". Checks 286 and 287 then run on this build. **Result:**
- [ ] **398 — A diagnostic build from a branch.** A branch other than `main` with one commit on top of `v0.1.0`, and
  a GitHub release with the new tag `diagnostic-1` on that branch, published after 397. **Expected:** `version`
  passes; its summary shows *diagnostic build*, `versionName` `diagnostic-1`, `versionCode` 10001, `LOGGING` on, the
  base release `v0.1.0` (10000) and diagnostic build 1. The main check does not run. `build` passes without
  `checkReleaseNoLogging`; the bundle check shows 10001 and `diagnostic-1`. After the approval `sign` passes and
  gives `keltkey-play-diagnostic-1` with `app.keltkey-diagnostic-1.aab`. Uploaded to the diagnostic testing track
  (its own tester list, not the closed test's) and installed from it, the app's Info page shows "System log: with
  diagnostic messages (version for testing and troubleshooting)" and the branch commit in its build line. For a
  Google account that is a tester on both tracks, it installs as an update over `v0.1.0` and keeps its passkeys and
  codes. **Result:**
- [ ] **399 — A re-run keeps its version.** A GitHub release `diagnostic-2` on the same branch, published after 398,
  then *Re-run all jobs* of 398's run. **Expected:** the run of `diagnostic-2` computes `versionCode` 10002 (base
  `v0.1.0`, diagnostic build 2). The re-run of 398's run computes 10001 and `diagnostic-1` again, as its summary
  shows, and its `sign` waits for a new approval. Neither bundle needs to be uploaded; a rejected approval of the
  re-run is fine once `version` and `build` have passed. **Result:**
