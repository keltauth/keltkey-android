# The signing jobs as a JavaScript action: manual checklist

Checks of the signing action ([design](design.md)). They are `TESTS.md` checks **363–366**. None needs a phone: they
run on GitHub.

- **Before the merge, 363–365:** run by the implementer on this change's pull request (363, 365) and one manual run on
  its branch (364). The maintainer compares the job summaries of 363 and 364 on the run pages.
- **After the merge, 366:** the first Dependabot pull request.

The reference is run [47166127271](https://github.com/keltauth/keltkey-android/actions/runs/47166127271), a push to
`main` at `ade2807`, whose `sign` and `sign-nolog` ran the Bash steps.

**Expected summary** of `sign` for the dev keystore, byte for byte; for `sign-nolog` the same with
`app.keltkey.dev-nolog.apk` in the heading:

```
### Signing certificate of app.keltkey.dev-logging.apk
| | |
|---|---|
| Certificate CN | `app.keltkey.dev` |
| SHA-256 (Play Console format) | `19:DB:C6:2D:88:8A:C7:A2:FE:DD:DF:D7:9B:5E:78:BC:89:79:03:E2:E6:C5:A8:4D:AB:2D:5D:44:7E:07:78:6A` |
| Signed with | dev keystore |
| On the list app/signing-certificates/app.keltkey.dev/certificates.txt | yes |
| Release list | empty: release builds show the stub until the Play app signing fingerprints are added (TECHNICAL.md, *Release procedure*) |
| Developer variables | both set |
```

**Result:** not run yet.

## Before the merge

- [ ] **363 — The signing job runs the action.** The pull request's run of *build-apk*. **Expected:** `sign` passes
  with three steps and a post step: the download of `keltkey-dev-logging-unsigned`, *Sign and check* running
  `$/.github/actions/sign`, the upload, and *Post Sign and check*; it has no checkout and no `run:` step. The log of
  *Sign and check* shows "Read app/signing-certificates/app.keltkey.dev/certificates.txt at ‹sha›." and the same for
  `app.keltkey`, "Dev keystore decoded.", the notice "The release list is empty; release builds show the stub.",
  "Signed signed/app.keltkey.dev-logging.apk." and "Signing certificate SHA-256 (Play Console format):
  19:DB:C6:2D:88:8A:C7:A2:FE:DD:DF:D7:9B:5E:78:BC:89:79:03:E2:E6:C5:A8:4D:AB:2D:5D:44:7E:07:78:6A"; the post step
  shows "Dev keystore removed, if there was one.". A successful *Sign and check* also shows that `keytool` is on
  `PATH` in the job and that `keytool -exportcert -rfc` and `apksigner verify --print-certs-pem` work on the runner;
  when it fails with "keytool is missing on this runner image (not on PATH).", the check fails and the implementer
  reports to the maintainer without adding a fallback. The job's annotations' `annotation_level` and `message`
  (`gh api repos/keltauth/keltkey-android/check-runs/‹job id›/annotations --jq '.[] | {annotation_level, message}'`)
  equal the reference run's `sign` annotations': exactly one notice, "The release list is empty; release builds show
  the stub."; their file and line may differ. The artifact `keltkey-dev-logging-apk` holds
  `app.keltkey.dev-logging.apk`, whose `apksigner verify --print-certs` shows exactly one signer with that
  fingerprint and which passes `zipalign -c -P 16 -v 4`. The REST API returns no job summary, so the maintainer
  compares it on the run page with the expected summary above. Record the run URL, and "summary not compared yet
  (maintainer)" until then. **Result:**
- [ ] **364 — The action without logging.** One `workflow_dispatch` of *build-apk* on this change's branch with
  *LOGGING* `off`. **Expected:** `build`, `build-nolog`, `sign`, `sign-nolog` and `combine` pass; `sign-nolog` shows
  what 363 lists, for `app.keltkey.dev-nolog.apk`, and its annotations' `annotation_level` and `message` equal the
  reference run's `sign-nolog` annotations'; `keltkey-dev-nolog-apk` holds `app.keltkey.dev-nolog.apk` with the same
  single signer, aligned; `keltkey-dev-apks` holds both signed APKs. The maintainer confirms on the run page that the
  summary is the expected summary for `app.keltkey.dev-nolog.apk`. Record the run URL, and "summary not compared yet
  (maintainer)" until then. **Result:**
- [ ] **365 — The action's tests in CI.** The pull request's run of *tests*. **Expected:** the job `sign-action` prints
  a Node.js version (`v24.…` on image 20261122), and `node --test` reports every test passed and none failed.
  **Result:**

## After the merge

- [ ] **366 — A pull request without the dev key.** The first Dependabot pull request after the merge. **Expected:**
  `sign` is skipped when the run gets no variables; when it gets them, it downloads the unsigned artifact, *Sign and
  check* ends with the notice "This pull request run has no dev key (‹names›); its APK stays unsigned." and succeeds,
  the upload is skipped, and the post step logs "Dev keystore removed, if there was one.". **Result:**
