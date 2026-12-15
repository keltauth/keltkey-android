# A permanent emulator suite for KeltKey's device checks: manual checklist

Checks of the workflow `emulator-checks` ([design](design.md)). They are `TESTS.md` checks **416–419** and run on
GitHub, on this change's branch, before the merge, with a `build-apk` run of this branch's head that has all
three checkboxes ticked.

**Result:** run on GitHub between 2026-12-12 and 2026-12-15 with [build-apk run
49035374205](https://github.com/keltauth/keltkey-android/actions/runs/49035374205) (`emulator-checks` at `0b0e9a3`, all
three checkboxes ticked; the app code is the same at every later commit of the branch). 417, 418 and 419 passed; 416 is
partly verified (G8 on API 37 did not get past its boot) and found an app defect of the picture reader (see 416).
Commits named below are the runs' head commits; the branch was later rebased onto `main`, which changed their ids but
not the harness. The harness of the branch head equals `2f68784`'s except for one later fix in `g3.py` (G3 step 19,
`d0214e4`), which G3 on API 37 passed in [run 49511063580](https://github.com/keltauth/keltkey-android/actions/runs/49511063580) (see 416).

- [ ] **416 — Every group on both API levels.** A dispatch with every box ticked. **Expected:** 16 emulator jobs (G3
  and G9 only on API 37) and the report run; every step is `passed` or has a named reason (`not on this API`,
  `not feasible` with its feasibility point, `site unavailable`); the report names the `build-apk` run, its branch and
  commit, has one line per job and lists every step that is not `passed`; each job uploads its evidence.
  **Result:** ◩ 2026-12-15 — partly verified, [49488317704](https://github.com/keltauth/keltkey-android/actions/runs/49488317704) (harness `2f68784`,
  APKs of build-apk run 49035374205 at `0b0e9a3`, every box ticked, 07:28–09:23 UTC). The plan gave 16 emulator jobs;
  all 16 and the report ran, each uploaded its evidence artifact, and the report names the build-apk run, branch
  `emulator-checks` and commit `0b0e9a3`, has one line per job and lists every step that is not `passed`.
  - Jobs: G1 34 passed 5, not on this API 1; G1 37 passed 6; G2 34 passed 16, known behaviour 6 (13, 14, 18, 21, 22,
    23: Android 14), not on this API 4; G2 37 passed 25, not on this API 1; G3 37 passed 21; G4 34 passed 5, not on
    this API 7; G4 37 passed 12; G5 34 passed 20, failed 1 (step 9); G5 37 passed 20, failed 1 (step 9); G6 34 passed
    5, known behaviour 1 (3); G6 37 passed 6; G7 34 passed 2, not on this API 2; G7 37 passed 4; G8 34 passed 3, not on
    this API 4; G9 37 passed 11. In no job did the harness repeat a missed input or restart Chrome.
  - **G8 API 37: not run (suite problem, deferred).** The job stopped in `boot.sh` ("the emulator did not boot") 54 s
    after the emulator started: the emulator logged "Boot completed in 50727 ms", then "adb: device offline", and
    the last boot check read an answer that was neither "1" nor a connection error, so `boot.sh`'s adb retry did not
    apply. Its evidence artifact holds the boot logs only; its report row reads "no report". G8's steps on API 37
    passed in the earlier runs below.
  - **G5 step 9 (154, 156) on API 34 and 37: failed, a known app defect.** KeltKey's still-picture reader
    (`QrImageReader`: ZXing core 3.5.4, `QRCodeReader`, `HybridBinarizer`, `TRY_HARDER`) does not read some valid QR
    codes and answers "KeltKey found no QR code in this picture.". Two committed pictures make the suite fail until the
    app is fixed (maintainer decision; follow-up app fix, for example a second try with `PURE_BARCODE`):
    - 154 static, `.github/workflows/emulator-checks/qr-zxing-miss-154.png` (SHA-256
      `5d4d0d8756f761e86f40cd7c03e4de1b25ffbb687f5ef27bd40979cb5ac744b3`), the valid TOTP code
      `otpauth://totp/G5Miss:g5-miss-0036?secret=4QPQ7O7QCMD4LUJB734QBEHLPJDT3CUQ&issuer=G5Miss`: expected the check
      screen with oathtool's code; ZXing 3.5.4 throws NotFoundException.
    - 156 static, `qr-zxing-miss-156.png` (SHA-256 `7dac50cf2dc95f293d632ab6e9b4dfd5db03ccd3f4036290e0a9e9f4676dfc1c`),
      `otpauth://totp/G5Bad:g5-b-2957a0?secret=1`, the picture that failed in run 49421034010: expected "This QR code
      contains a TOTP code that KeltKey cannot use."; ZXing 3.5.4 throws FormatException.
    - On API 34 the random picture of step 9 (`otpauth://totp/G5Bad:g5-b-3321c1?secret=1`) hit the same defect
      (NotFoundException locally). ZXing's Decoder on the same matrix and ZXing with `PURE_BARCODE` read all three; of
      800 random valid TOTP links at 480 px, 9 failed locally.
  - Feasibility: F1 (G9), F2 (G7 34, 37), F3 (G8 34), F4 and F5 (G5 34, 37), F6 (G4 37) and F9 (G3, G4, G5, G6 on 37)
    hold; F3 on API 37 held in the earlier runs (G8 37 below). F7 and F8 were settled in task 2.
  - G3 step 19 fix after 49488317704 (`d0214e4`): the step's result variable `moved` hid the function `moved()`
    that its effect check calls when the list still shows the row, so a missed quick swipe would have failed the step
    with a Python error instead of the one recorded repeat. G3 on API 37 with the fix, [run
    49511063580](https://github.com/keltauth/keltkey-android/actions/runs/49511063580) (BUILD_RUN 49035374205, 09:45–11:07
    UTC): passed 21 of 21, F9 holds; no input was repeated, so the fixed path was not taken in that run.
  - Accepted limit (maintainer decision, design M30): G3 step 12's extra taps during a download, which must be
    ignored, are not proven to have arrived.
  - Runs before it on every box, each with what it found and the fix (harness commit, then the fix's commit):
    [49035860863](https://github.com/keltauth/keltkey-android/actions/runs/49035860863) (`0b0e9a3`; G3 19 and 20: a missed quick swipe; `c4c6e90`), [49079614237](https://github.com/keltauth/keltkey-android/actions/runs/49079614237) (`c4c6e90`;
    G7 37 boot, G3 20's English-only header; `4a0c5d8`), [49090378949](https://github.com/keltauth/keltkey-android/actions/runs/49090378949) (`4a0c5d8`; G2 37 step 8: an update of
    Google Play services killed Chrome; Chrome retry and Play Store off, M29, `1789390`), [49157972681](https://github.com/keltauth/keltkey-android/actions/runs/49157972681) (`7fa2ca2`;
    G8 34 step 6: a missed swipe; the shared repeat, `0e68c58`), [49187092720](https://github.com/keltauth/keltkey-android/actions/runs/49187092720) (`0e68c58`; G6 37 step 3's control
    lookup; `92cf105`), [49241035455](https://github.com/keltauth/keltkey-android/actions/runs/49241035455) (`e993d00`; G3 19: short `input swipe` missed; every row swipe a console
    flick, `0a1630f`), [49345655213](https://github.com/keltauth/keltkey-android/actions/runs/49345655213) (`5d7a182`; G4 37 step 5's notification swipe; every gesture through the
    console, `4dcc2e0`), [49372622890](https://github.com/keltauth/keltkey-android/actions/runs/49372622890) (`4dcc2e0`; G6 37's header under the top bar; console taps, `95dea85`),
    [49395772746](https://github.com/keltauth/keltkey-android/actions/runs/49395772746) (`95dea85`; G3 37 step 20: a row under the search field; `ef9e52d`), [49421034010](https://github.com/keltauth/keltkey-android/actions/runs/49421034010)
    (`ef9e52d`; G5 34 step 9, the picture reader's miss; the static pictures, `2f68784`).
  - Follow-up, trial and probe runs: Chrome retry and Play Store [49104368364](https://github.com/keltauth/keltkey-android/actions/runs/49104368364), [49107819672](https://github.com/keltauth/keltkey-android/actions/runs/49107819672),
    [49119710698](https://github.com/keltauth/keltkey-android/actions/runs/49119710698), [49131968239](https://github.com/keltauth/keltkey-android/actions/runs/49131968239), [49143748734](https://github.com/keltauth/keltkey-android/actions/runs/49143748734); the shared repeat [49172763211](https://github.com/keltauth/keltkey-android/actions/runs/49172763211), [49175427532](https://github.com/keltauth/keltkey-android/actions/runs/49175427532);
    the delivery proof of swipes that must change nothing [49218917934](https://github.com/keltauth/keltkey-android/actions/runs/49218917934); swipe trials [49290690472](https://github.com/keltauth/keltkey-android/actions/runs/49290690472) and
    [49307903595](https://github.com/keltauth/keltkey-android/actions/runs/49307903595) (20 jobs, 9,500 swipes: `input swipe … 150` missed 2.11 %, the console flick 0 %, `input swipe …
    250` 0.06 %); the console flick in G3, G5, G7, G8, G9 [49320305230](https://github.com/keltauth/keltkey-android/actions/runs/49320305230); `boot.sh`'s adb retry with a dropped
    connection [49327239861](https://github.com/keltauth/keltkey-android/actions/runs/49327239861); key probes [49377419592](https://github.com/keltauth/keltkey-android/actions/runs/49377419592), [49380417792](https://github.com/keltauth/keltkey-android/actions/runs/49380417792), [49383527769](https://github.com/keltauth/keltkey-android/actions/runs/49383527769) (the console's key
    events reach no input device, so keys use `input keyevent`, M30).
- [x] **417 — One group.** A dispatch with only G6 and only API 34 ticked. **Expected:** one emulator job, which runs
  the shared setup and G6's steps, and the report. **Result:** passed on 2026-12-12,
  [run 49040205530](https://github.com/keltauth/keltkey-android/actions/runs/49040205530) (harness `0b0e9a3`, [build-apk run 49035374205](https://github.com/keltauth/keltkey-android/actions/runs/49035374205) (`emulator-checks` at `0b0e9a3`)):
  `plan` gave one job, *G6 API 34*; it ran the shared setup and G6's steps (passed 5: 1, 2, 4, 5, 252; known
  behaviour 1: step 3, Android 14 reads a turned-on KeltKey's status as unknown); the report listed that one job. The
  run before it, [49035965572](https://github.com/keltauth/keltkey-android/actions/runs/49035965572), had the same
  shape but failed step 3 once, because a tap on a section header did not arrive; G6's header taps now repeat a tap
  without effect once.
- [x] **418 — Refused starts.** Three dispatches: no group ticked; no API level ticked; the number of a run of another
  workflow, or of a `build-apk` run without `keltkey-fakerelease-apk`. **Expected:** `plan` fails each with a message
  that names the reason; no emulator job starts. **Result:** passed on 2026-12-12 (harness `0b0e9a3`): no group,
  [run 49035891591](https://github.com/keltauth/keltkey-android/actions/runs/49035891591): "No group is ticked: tick at
  least one of G1 to G9."; no API level, [run 49035913945](https://github.com/keltauth/keltkey-android/actions/runs/49035913945):
  "No API level is ticked: tick API 34, API 37 or both."; another workflow's run (emulator-checks run 49025664674; no
  `tests.yml` run and no `build-apk` run without `keltkey-fakerelease-apk` exists any more),
  [run 49035937085](https://github.com/keltauth/keltkey-android/actions/runs/49035937085): "Run 49025664674 is a run of
  .github/workflows/emulator-checks.yml, not of .github/workflows/build-apk.yml.". In each, `apks` and every emulator
  job were skipped and the report said that `plan` refused the start.
- [x] **419 — The report after a failed job.** A dispatch in which one job fails (for example one cancelled by hand
  while it runs). **Expected:** the report still runs and shows that job as failed or cancelled, with the other jobs'
  results. **Result:** passed on 2026-12-12,
  [run 49040152601](https://github.com/keltauth/keltkey-android/actions/runs/49040152601) (harness `0b0e9a3`, [build-apk run 49035374205](https://github.com/keltauth/keltkey-android/actions/runs/49035374205) (`emulator-checks` at `0b0e9a3`)):
  G1 and G6 on API 34; the run was cancelled by hand once *G1 API 34* had finished. *G6 API 34* ended cancelled; the
  `report` job still ran and showed *G1 API 34* finished (passed 5, not on this API 1) and *G6 API 34* "did not finish
  (failed or cancelled)".
