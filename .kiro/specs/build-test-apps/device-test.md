# The test apps from build-apk: manual checklist

Checks of `build-apk.yml`'s manual run ([design](design.md)). They are `TESTS.md` checks **423–424** and run on
GitHub, on this change's branch, before the merge.

**Result:** 423 and 424 passed on GitHub on 2026-12-15, on branch `build-test-apps` at `846195b`.

- [x] **423 — The test apps are built.** A manual run of *build-apk* on this change's branch with *Also build the test
  apps* ticked. **Expected:** `build-test-apps` passes and references no secret; the artifact `keltkey-test-apps`
  holds exactly 20 APKs, `app.keltkey.testapp.probe.copy1.apk` to `….copy3.apk` and
  `app.keltkey.testapp.slots.copy1.apk` to `….copy17.apk`; `aapt2 dump badging` of each shows the package of its file
  name and the label *Probe ‹n›* or *Slots ‹n›*; `apksigner verify` passes for each. The log shows strict dependency
  verification for both test apps. **Result:** passed on 2026-12-15
  ([build-apk run 49580367915](https://github.com/keltauth/keltkey-android/actions/runs/49580367915)): `build-test-apps`
  passed in about 8 minutes, and its definition references no secret (the only masked values in its log are the
  default `github.token` inputs of `actions/checkout` and `gradle/actions/setup-gradle`). `keltkey-test-apps` held
  exactly the 20 named APKs. `aapt2 dump badging` (build tools 37.0.0) showed for each the package of its file name
  and the label *Probe 1*–*Probe 3* or *Slots 1*–*Slots 17*; `apksigner verify` passed for each, signed with the
  runner's Android Debug certificate. The log shows 20 Gradle builds, 3 in `tools/test-apps/probe` and 17 in
  `tools/test-apps/slots`, each `BUILD SUCCESSFUL`; each ran with the test app's own `gradle.properties`
  (`org.gradle.dependency.verification=strict`) and `settings.gradle.kts`, which fails any build whose effective mode
  is not strict, so every build was strict. The log has no line that names the mode itself. The first attempt,
  [run 49578938197](https://github.com/keltauth/keltkey-android/actions/runs/49578938197), was cancelled by the
  dispatch for check 424 through the workflow's concurrency group (`build-apk-‹ref›`, `cancel-in-progress`) and is not
  counted.
- [x] **424 — Without the checkbox.** A manual run with no box ticked. **Expected:** `build-test-apps` is skipped and
  no `keltkey-test-apps` is uploaded. **Result:** passed on 2026-12-15
  ([build-apk run 49579014940](https://github.com/keltauth/keltkey-android/actions/runs/49579014940)):
  `build-test-apps` was skipped; `build` and `sign` passed; the run uploaded `keltkey-dev-logging-apk`,
  `keltkey-dev-logging-unsigned` and `reports`, and no `keltkey-test-apps`.
