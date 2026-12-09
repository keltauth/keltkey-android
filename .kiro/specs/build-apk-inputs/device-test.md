# Two checkboxes for the manual build-apk run: manual checklist

Checks of `build-apk.yml`'s manual run ([design](design.md)). They are `TESTS.md` checks **414–415** and run on
GitHub, on this change's branch, before the merge.

**Result:** 414 and 415 passed on 2026-12-09 on GitHub.

- [x] **414 — All three checkboxes.** A manual run of *build-apk* on this change's branch with *Also build the dev
  build without logging*, *INSECURE* and *Also build a release build signed with a throwaway key* ticked.
  **Expected:** the run passes; it uploads `keltkey-dev-logging-apk`, `keltkey-dev-nolog-apk`, `keltkey-dev-apks`,
  `keltkey-dev-insecure-apk` and `keltkey-fakerelease-apk`; `build-fakerelease` ran `checkReleaseVariables` and
  `checkReleaseNoLogging`, references no secret, and its summary shows a SHA-256; the APK in
  `keltkey-fakerelease-apk` has the package `app.keltkey.fakerelease`, is not debuggable, and `apksigner verify
  --print-certs` shows that SHA-256 and no certificate of `app/signing-certificates/`. The pull request's run of
  *signing-certificates* passes with 0 certificates for the new folder. **Result:** Passed on 2026-12-09 ([run 48243397562](https://github.com/keltauth/keltkey-android/actions/runs/48243397562), `workflow_dispatch` on `build-apk-inputs` at `6c8f38a`, attempt 2): every job passed and the run uploaded the five artifacts. In attempt 1, `build-fakerelease` failed because Gradle could not download the Kotlin plugin of `buildSrc` from Maven Central; the job passed unchanged when re-run. `build-fakerelease` ran `checkReleaseVariables` and `checkReleaseNoLogging`, uses no secret, and its summary shows `5C:B9:59:98:12:5C:39:E8:14:0A:7C:7C:9A:8F:EA:14:D8:BC:5B:2B:28:F3:B3:4A:7F:B0:EE:E7:33:FC:B0:54`. `keltkey-fakerelease-apk` holds `app.keltkey.fakerelease-nolog.apk`: package `app.keltkey.fakerelease` (version 1, 0.0.0), no `debuggable` in the manifest, and `apksigner verify --print-certs` shows one signer, CN=app.keltkey.fakerelease throwaway key, with that SHA-256, which is in no list of `app/signing-certificates/`. The pull request's *signing-certificates* run ([run 48177945287](https://github.com/keltauth/keltkey-android/actions/runs/48177945287), attempt 2) passed after keltkey.app published `app.keltkey.fakerelease=-`; attempt 1 had failed because there was no proof yet.
- [x] **415 — No checkbox.** A manual run with no box ticked. **Expected:** `build` and `sign` run; `build-nolog`,
  `sign-nolog`, `combine`, `build-insecure`, `sign-insecure` and `build-fakerelease` are skipped. **Result:** Passed on 2026-12-09 ([run 48242672756](https://github.com/keltauth/keltkey-android/actions/runs/48242672756), `workflow_dispatch` on `build-apk-inputs` at `6c8f38a`): `build` and `sign` passed; `build-nolog`, `sign-nolog`, `combine`, `build-insecure`, `sign-insecure` and `build-fakerelease` were skipped.
