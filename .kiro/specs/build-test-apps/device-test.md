# The test apps from build-apk: manual checklist

Checks of `build-apk.yml`'s manual run ([design](design.md)). They are `TESTS.md` checks **423–424** and run on
GitHub, on this change's branch, before the merge.

**Result:** not run yet.

- [ ] **423 — The test apps are built.** A manual run of *build-apk* on this change's branch with *Also build the test
  apps* ticked. **Expected:** `build-test-apps` passes and references no secret; the artifact `keltkey-test-apps`
  holds exactly 20 APKs, `app.keltkey.testapp.probe.copy1.apk` to `….copy3.apk` and
  `app.keltkey.testapp.slots.copy1.apk` to `….copy17.apk`; `aapt2 dump badging` of each shows the package of its file
  name and the label *Probe ‹n›* or *Slots ‹n›*; `apksigner verify` passes for each. The log shows strict dependency
  verification for both test apps. **Result:**
- [ ] **424 — Without the checkbox.** A manual run with no box ticked. **Expected:** `build-test-apps` is skipped and
  no `keltkey-test-apps` is uploaded. **Result:**
