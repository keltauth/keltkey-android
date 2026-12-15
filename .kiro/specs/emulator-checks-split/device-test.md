# Emulator checks in shorter jobs: manual checklist

Checks of `emulator-checks.yml` after this change ([design](design.md)). They are `TESTS.md` checks **425–426** and
run on GitHub, on this change's branch, before the merge, with `build-apk` run 49594637770.

**Result:** run on GitHub on 2026-12-15 at the branch's commit `28aedd5`; 425 and 426 passed.

- [x] **425 — A full run in parts.** A dispatch with every box ticked. **Expected:** 27 emulator jobs, listed shortest
  first (GitHub starts the waiting ones in no fixed order, design §4 F1), named G1 … G9 with the parts G3a–G3c, G5a–G5d, G6a, G6b, G9a, G9b; no job longer than about
  35 minutes; the `apks` job builds nothing and takes the test apps from `keltkey-test-apps`; every step of the groups
  runs in exactly one part, and each step's result is reported with its reason where it is not passed; the report has
  one line per job; no job ends in `boot.sh`. **Result:** ✅ 2026-12-15 — passed,
  [49642592503](https://github.com/keltauth/keltkey-android/actions/runs/49642592503) (harness `28aedd5`, APKs of
  build-apk run 49594637770 at `a3ef403`, every box ticked, 20:42–21:34 UTC, 52 minutes).
  - The plan gave 27 emulator jobs, listed in the order of design §2. `apks` took 0.6 minutes, ran no build and took
    the 20 test apps from `keltkey-test-apps`. Every job's boot passed; each uploaded its result and evidence; the
    report has one line per job.
  - Each numbered step of G3, G5, G6 and G9 ran in exactly one part (G3a 1–9, G3b 10–15, G3c 16–20; G5a 1–5, G5b
    6–12, G5c 13–16, G5d 17–20; G6a 1–2, G6b 3–5; G9a 1–5, G9b 6–10); every part's setup passed. Check 252 (no secret
    in KeltKey's log) runs in every job.
  - Jobs (steps without check 252): G1 34 passed 4, not on this API 1; G1 37 passed 5; G2 34 passed 15, known
    behaviour 6, not on this API 4; G2 37 passed 24, not on this API 1; G3a 37 passed 9; G3b 37 passed 6; G3c 37
    passed 5; G4 34 passed 4, not on this API 7; G4 37 passed 11; G5a 34 and 37 passed 5; G5b 34 and 37 passed 6,
    failed 1 (step 9); G5c 34 and 37 passed 4; G5d 34 and 37 passed 4; G6a 34 and 37 passed 2; G6b 34 passed 2, known
    behaviour 1 (step 3, Android 14); G6b 37 passed 3; G7 34 passed 1, not on this API 2; G7 37 passed 3; G8 34 passed
    2, not on this API 4; G8 37 passed 6; G9a 37 passed 5; G9b 37 passed 5.
  - **G5b step 9 on API 34 and 37: failed, as expected.** Only the two committed static pictures failed:
    `qr-zxing-miss-154.png` ("KeltKey found no QR code in this picture." instead of the check screen with oathtool's
    code) and `qr-zxing-miss-156.png` (the same message instead of "This QR code contains a TOTP code that KeltKey
    cannot use."); the random picture and every other sub-check of step 9 passed. They fail until KeltKey's picture
    reader is fixed (emulator-checks, check 416).
  - Job minutes (first step to end): every job's minutes are in design §2. Three jobs ran a little over 35 minutes,
    counted as about 35 (maintainer decision): G3a API 37 35.9 and G5d API 34 37.7, whose *Boot the emulator* took
    6.1 and 5.2 minutes instead of about 2.2, because sdkmanager took about 4 minutes to download the system image;
    G3b API 37 36.2, whose steps took 33.5 minutes against 32.0 in run
    [49631801635](https://github.com/keltauth/keltkey-android/actions/runs/49631801635).
- [x] **426 — A build-apk run without the test apps is refused.** A dispatch naming a `build-apk` run that has the four
  app artifacts but no `keltkey-test-apps` (e.g. 49035374205). **Expected:** `plan` fails with a message that names
  the missing artifact; no emulator job starts. **Result:** ✅ 2026-12-15 — passed,
  [49652102198](https://github.com/keltauth/keltkey-android/actions/runs/49652102198) (harness `28aedd5`) with
  [build-apk run 49647107581](https://github.com/keltauth/keltkey-android/actions/runs/49647107581) (branch
  `emulator-checks-split` at `28aedd5`, the dev build without logging, the insecure build and the throwaway-key release
  build ticked, the test apps not ticked): `plan` failed with "build-apk run 49647107581 lacks keltkey-test-apps.
  Start build-apk with NOLOG, INSECURE, FAKERELEASE and TEST_APPS ticked and use that run."; `apks` and every emulator
  job were skipped. Run 49035374205, named as the example, no longer exists (the API answers 404): a dispatch with it,
  [49642517942](https://github.com/keltauth/keltkey-android/actions/runs/49642517942), was refused with "Run
  49035374205 is not a run of this repository." and is not counted. A first dispatch of the build-apk run,
  [49642783727](https://github.com/keltauth/keltkey-android/actions/runs/49642783727), was cancelled before it built,
  so that it did not hold up check 425's waiting jobs.
