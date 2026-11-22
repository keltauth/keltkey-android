# The privacy policy belongs to the signed build: real-device checklist

Manual checks of the policy, the stub and the build line for each kind of build, in English, German and Arabic, on
Android 17 and on an older Android version ([design](design.md)). They are `TESTS.md` checks **279–287**.

**Result:** 7 of 9 passed on 2026-11-22: 279, 280, 283 and 284 on the maintainer's Android 17 phone (CI beta A,
and for 284's pull-request format the APK of PR #2); 281, 282 and 285 on an Android 14 (API 34) emulator in GitHub
Actions (emulator-checks run 45068375026 on the test PR #2). 286 and 287 wait for the later release change.

**Prerequisites.**

- The repository variables `DEVELOPER_NAME` and `DEVELOPER_EMAIL` are set in GitHub, and the debug list holds the dev
  keystore's fingerprint.
- **Phone:** the maintainer's Android 17 device with `app.keltkey.dev` installed, past the Welcome page and setup.
- **Emulator:** an Android Virtual Device with a *Google Play* system image of an older Android version (Android 14 or
  15, at least API 34), with KeltKey past the Welcome page. No passkey is created there: the emulator has no
  hardware-backed keystore.
- APKs:
  - **A** — the `keltkey-dev-apk` artifact of a CI run of the implementation branch with the dev keystore and both
    variables: the pull request's run, or a `workflow_dispatch` run of the branch
    (`gh workflow run build-apk.yml --ref <branch>`). Its job summary says "dev keystore", "On the debug list: yes" and
    "Developer variables: both set".
  - **B** — a local build without the `KELTKEY_DEV_*` variables and without `DEVELOPER_NAME` and `DEVELOPER_EMAIL`
    (fallback key, no variables).
  - **C** — a local build with `DEVELOPER_NAME` and `DEVELOPER_EMAIL` set and without the `KELTKEY_DEV_*` variables
    (fallback key, variables set).
  - B and C cannot be installed over A (different keys). Install them on the emulator, or uninstall
    `app.keltkey.dev` on the phone first, which deletes the beta's passkeys and codes. B and C, built on the same
    machine, share its local debug key, so C installs over B.
- Keep `adb logcat -s KeltKey` running. Set the app language with
  `adb shell cmd locale set-app-locales app.keltkey.dev --locales <tag>`; `en-US` unless a check says otherwise.
- "The section" means: Info page, *KeltKey* tab, *Legal*, expand *Privacy policy*.

The checks do not cover updating from an earlier build: only one test device runs this change.

Logcat lines named below:

```
KeltKey  I  PolicyAccess: policy (matched <i, j> of <n>)
KeltKey  I  PolicyAccess: stub (NOT_LISTED, 0 of <n> matched)
```

- [x] **279 — Listed beta.** On the phone, install A and open the section. **Expected:** the binding notice,
  *Show German version* and the AI notice, then the policy; *Developer* reads "KeltKey is developed by
  ‹DEVELOPER_NAME›. Contact: ‹DEVELOPER_EMAIL›" with the repository variables' values, plain text, not tappable, no
  final period. Logcat: `PolicyAccess: policy (matched 1 of 1)`. **Result:** passed 2026-11-22 (Android 17 phone, CI beta A); logcat `PolicyAccess: policy (matched 1 of 1)`.
- [x] **280 — German and the German screen.** With A: (a) `de-DE`: the section starts without notices with „Diese
  Datenschutzerklärung …“; *Entwickler* reads „KeltKey wird von ‹name› entwickelt. Kontakt: ‹e-mail›“ without a final
  period; the build line is the one of A in check 284, also with „Build:“. (b) `en-US`: *Show German version* opens the German
  screen, whose *Entwickler* paragraph reads exactly as in (a). **Result:** passed 2026-11-22 (Android 17 phone, CI beta A).
- [x] **281 — No variables, fallback key.** Install B (on the emulator, or on the phone after uninstalling the beta)
  and open the section. **Expected:** the section holds only the paragraph "This build of KeltKey is not signed by a
  publisher that KeltKey recognizes. Please ask whoever gave you this build for their privacy policy."
  No notice, no *Show German version*, no part of the policy, no name, no e-mail address, nothing tappable. TalkBack
  reads the paragraph as one text. Logcat: `PolicyAccess: stub (NOT_LISTED, 0 of 1 matched)`. With `de-DE`: only
  „Dieser Build von KeltKey ist nicht von einem Herausgeber signiert, den KeltKey kennt. Bitte frag, wer dir diesen
  Build gegeben hat, nach der Datenschutzerklärung.“ The copyright line "© 2026 Joachim Keltsch · MIT License" stays
  above the section. **Result:** passed 2026-11-22 (Android 14 / API 34 emulator in CI, B built in that job; English and German stub, logcat `PolicyAccess: stub (NOT_LISTED, 0 of 1 matched)`). TalkBack not exercised. B built in CI shows the CI build line, not "Build: local" (see 284).
- [x] **282 — Variables set, fallback key.** Uninstall B, install C and open the section. **Expected:** only the stub
  of check 281, although C was built with the variables; logcat `PolicyAccess: stub (NOT_LISTED, 0 of 1 matched)`.
  **Result:** passed 2026-11-22 (Android 14 / API 34 emulator in CI, C built in that job; only the stub, same logcat line).
- [x] **283 — Right to left.** With A on the phone, `ar`. **Expected:** the section is mirrored like the rest of the
  tab; in the *Developer* paragraph the name and the e-mail address each read left to right, complete and in one
  piece; in the build line the repository and commit read left to right in one piece. **Result:** passed 2026-11-22 (Android 17 phone, CI beta A, `ar`).
- [x] **284 — Build line.** With A, `en-US`: directly above the heading *Legal*, "Build: ‹owner›/‹repo›#‹number›
  (‹first 7 characters of the head commit›)" for a pull request's APK, or "Build: ‹owner›/‹repo›@‹first 7 characters
  of the commit›" for a `workflow_dispatch` APK, in the smaller grey text of the tab. With B and C (checks 281, 282)
  the line reads "Build: local". **Result:** passed 2026-11-22: "Build: jkeltsc/keltkey-android@‹commit›" for a `workflow_dispatch` APK and "Build: jkeltsc/keltkey-android#2 (59be6e0)" for a pull request's APK on the Android 17 phone; "#2 (442e86c)" on the CI emulator. "Build: local" was not shown on a device (B and C were built in CI); a build outside GitHub Actions generates an empty `BUILD_ID`, which `InfoScreen` shows as `info_build_local`.
- [x] **285 — Older Android.** On the emulator: install A and open the section, then uninstall it, install B, open the
  section. **Expected:** A shows the policy with the variables' name as in check 279 and logs
  `PolicyAccess: policy (matched 1 of 1)`; B shows only the stub and logs
  `PolicyAccess: stub (NOT_LISTED, 0 of 1 matched)`. Record the emulator's Android version. **Result:** passed 2026-11-22 on an Android 14 (API 34) emulator in CI (Google APIs image): A shows the policy, `matched 1 of 1`; B the stub, `NOT_LISTED, 0 of 1 matched`.
- [ ] **286 — Play build on Android 17.** At step 5 of the release procedure (`TECHNICAL.md`), which needs the later
  release change (design M20), with every Play app
  signing fingerprint on the release list: install `app.keltkey` from the internal testing track on the phone and open
  the section; `adb logcat -s KeltKey` as above, for package `app.keltkey`. **Expected:** the policy with the
  maintainer's name, not the stub. Record the logcat line and which release-list entries (classical, ML-DSA) the
  matched numbers are: this answers which certificate `hasSigningCertificate` matches under APK signature scheme v3.2.
  **Result:**
- [ ] **287 — Play build on the older Android.** The same release on the emulator, installed from the internal testing
  track with a tester account. **Expected:** the policy, not the stub. Record the logcat line and the matched entries.
  **Result:**
