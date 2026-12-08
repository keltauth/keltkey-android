# Two checkboxes for the manual build-apk run: manual checklist

Checks of `build-apk.yml`'s manual run ([design](design.md)). They are `TESTS.md` checks **414–415** and run on
GitHub, on this change's branch, before the merge.

**Result:** not run yet.

- [ ] **414 — All three checkboxes.** A manual run of *build-apk* on this change's branch with *Also build the dev
  build without logging*, *INSECURE* and *Also build a release build signed with a throwaway key* ticked.
  **Expected:** the run passes; it uploads `keltkey-dev-logging-apk`, `keltkey-dev-nolog-apk`, `keltkey-dev-apks`,
  `keltkey-dev-insecure-apk` and `keltkey-fakerelease-apk`; `build-fakerelease` ran `checkReleaseVariables` and
  `checkReleaseNoLogging`, references no secret, and its summary shows a SHA-256; the APK in
  `keltkey-fakerelease-apk` has the package `app.keltkey.fakerelease`, is not debuggable, and `apksigner verify
  --print-certs` shows that SHA-256 and no certificate of `app/signing-certificates/`. The pull request's run of
  *signing-certificates* passes with 0 certificates for the new folder. **Result:**
- [ ] **415 — No checkbox.** A manual run with no box ticked. **Expected:** `build` and `sign` run; `build-nolog`,
  `sign-nolog`, `combine`, `build-insecure`, `sign-insecure` and `build-fakerelease` are skipped. **Result:**
