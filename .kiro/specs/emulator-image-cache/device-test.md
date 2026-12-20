# The emulator's image from a cache: manual checklist

Checks of `emulator-checks.yml` after this change ([design](design.md)). They are `TESTS.md` checks **427–428** and
run on GitHub, on this change's branch, before the merge, with `build-apk` run 49594637770.

**Result:** run on GitHub on 2026-12-16 at the branch's commits `4504653`, `06bb540` and `a792c2d`; 427 and 428
passed.

**Filling the cache** (task 2): run [49669484581](https://github.com/keltauth/keltkey-android/actions/runs/49669484581)
on 2026-12-15 (harness `050da65`, G1 on API 34 and 37, 23:02–23:08 UTC) found no entry, downloaded the emulator
37.3.10 and each API level's image (API 34 revision 14 in 71 s, API 37 revision 8 in 44 s) and saved both entries
(sizes in design §3, F1); *Boot the emulator* took 149 s on API 34 and 126 s on API 37, the download included. G1 API
34 and G1 API 37 passed; the run's conclusion was success.

- [x] **427 — The image from the cache.** A dispatch with every box ticked. **Expected:** the `apks` job fills the
  cache for API 34 and API 37 or finds it filled; then every emulator job restores both packages, the emulator and its
  API level's system image, from the cache and downloads neither; every job passes or has its named reason, as in
  check 425. **Result:** ✅ 2026-12-16 — passed, with two runs:
  [49683068411](https://github.com/keltauth/keltkey-android/actions/runs/49683068411) (harness `4504653`, APKs of
  build-apk run 49594637770 at `a3ef403`, every box ticked, 00:24–01:17 UTC, 53 minutes) and, for G6b API 37,
  [49747125518](https://github.com/keltauth/keltkey-android/actions/runs/49747125518) (harness `06bb540`, only G6 and
  API 37 ticked, 07:48–08:12 UTC).
  - `apks` found both entries in the cache, `emulator-checks-api34-image14-emulator37.3.10` (1,815,542,934 bytes) and
    `emulator-checks-api37-image8-emulator37.3.10` (2,581,207,909 bytes), with a lookup only, and so ran no download
    and no save; in run 49747125518 it found the API 37 entry the same way.
  - Every one of the 27 emulator jobs of run 49683068411, and G6a and G6b API 37 of run 49747125518, logged a cache hit
    and "Cache restored successfully" (19–41 s), then in `boot.sh` the emulator 37.3.10 and its image's revision as
    installed; `sdkmanager` installed only `platform-tools`, and no job downloaded the emulator or an image. 20 of the
    27 jobs restored at the same time (design §3, F2). *Boot the emulator* took 78–101 s on API 34 and 81–106 s on API
    37.
  - Jobs of run 49683068411 (steps with check 252): G1 34 passed 5, not on this API 1; G1 37 passed 6; G2 34 passed
    16, known behaviour 6, not on this API 4; G2 37 passed 25, not on this API 1; G3a 37 passed 10; G3b 37 passed 7;
    G3c 37 passed 6; G4 34 passed 5, not on this API 7; G4 37 passed 12; G5a 34 and 37 passed 6; G5b 34 and 37 passed
    7, failed 1 (step 9); G5c 34 and 37 passed 5; G5d 34 and 37 passed 5; G6a 34 and 37 passed 3; G6b 34 passed 3,
    known behaviour 1 (step 3, Android 14); G7 34 passed 2, not on this API 2; G7 37 passed 4; G8 34 passed 3, not on
    this API 4; G8 37 passed 7; G9a 37 passed 6; G9b 37 passed 6.
  - **G5b step 9 on API 34 and 37: failed, as expected.** Only the two committed static pictures failed, as in check
    425: `qr-zxing-miss-154.png` and `qr-zxing-miss-156.png` ("KeltKey found no QR code in this picture.").
  - **G6b API 37 failed in run 49683068411 in `boot.sh`**, after its cache hit: the emulator logged "Boot completed",
    then lost its `adb` connection, and `adb shell getprop ro.build.fingerprint` exited with code 255 and no error
    output, which `adbr` did not retry (design §4). With M6 (T6, `adbr` decides by `adb get-state`) G6b API 37 passed
    in run 49747125518: passed 4 (G6a API 37 passed 3); neither job needed an `adbr` retry.
- [x] **428 — A failed download is named.** A dispatch with a temporary hook that makes one artifact's download fail.
  **Expected:** `apks` fails with an error that names the artifact, the `build-apk` run and the cause; no emulator job
  starts. **Result:** ✅ 2026-12-16 — passed, with run
  [49751439708](https://github.com/keltauth/keltkey-android/actions/runs/49751439708) (harness `a792c2d`, APKs of
  build-apk run 49594637770, G1 and API 34 ticked, 08:15–08:16 UTC).
  - The hook, one line in `apks.sh`'s `download()` (commit `a792c2d`), gave the download of `keltkey-dev-nolog-apk`
    the artifact id 1, which does not exist, so GitHub answered the zip download with its real HTTP 404. Commit
    `b7bae47` removed it again; nothing of it remains.
  - `apks` downloaded D, then failed at N with "keltkey-dev-nolog-apk of build-apk run 49594637770: gh api (the
    artifact 1's zip) failed: gh: Not Found (HTTP 404)", as its log line and its annotation; it downloaded neither R,
    I nor the test apps, and its later steps, among them the cache lookup, were skipped.
  - `plan` passed; the emulator job was skipped, none started; `report` ran. The run's conclusion was failure, as
    expected.
