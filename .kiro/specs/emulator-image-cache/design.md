# KeltKey — Design: the emulator's image from a cache, and download errors named

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [emulator-checks design](../emulator-checks/design.md) · [emulator-checks-split design](../emulator-checks-split/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M6**, its technical decisions **T1–T6**. Decisions of
earlier specs are qualified with their spec folder name.

## 0. Decision log (authority)

### Maintainer decisions

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MAY | **The emulator jobs take the emulator and the system image from GitHub's cache**, to save time and to avoid slow or broken downloads. | **emulator-checks T4**, as far as every job downloads the image |
| M2 | MAY | **`apks.sh` names the real cause of a failed artifact download.** | — |
| M3 | MAY | **The job `apks` fills the cache before any emulator job starts.** For each API level of the run's matrix it looks up the entry under the key the emulator jobs use (a lookup only, on a hit); on a miss it downloads the emulator package and the level's system image with `sdkmanager` and saves them. It then looks the entry up again; when the entry is missing or the download failed, `apks` fails and no emulator job starts. | — |
| M4 | MAY | **No fallback in the emulator jobs:** they only restore the entry, with `fail-on-cache-miss`; a miss fails the job at once with a clear message, and `boot.sh` downloads neither the emulator nor the image. | — |
| M5 | MAY | **GitHub's eviction is accepted:** when the cache outgrows the repository's limit, GitHub removes the least recently used entries; no entry is deleted by hand. | — |
| M6 | MAY | **`boot.sh`'s `adb` retry decides by the device's state**, completing emulator-checks-split M3: when an `adb` call fails, whatever its exit code and output, and `adb get-state` does not answer `device`, the call is tried again after a wait for the device, up to 3 tries in all; when the device is connected, the call's error ends the job. | **emulator-checks-split T4**, as far as `adbr` retries a failed call only on a connection error message |

### Technical decisions

| # | Decision | Where |
|---|---|---|
| T1 | **`actions/cache`** (the official action, pinned to a full SHA) holds `$ANDROID_HOME/system-images/android-‹API›/google_apis_playstore/x86_64` and `$ANDROID_HOME/emulator` per API level. In `apks`, per API level of the matrix: `actions/cache/restore` with `lookup-only`; on a miss `fill-cache.sh`, `actions/cache/save` and `actions/cache/restore` with `lookup-only` and `fail-on-cache-miss`. In each emulator job: `actions/cache/restore` with `fail-on-cache-miss` before `boot.sh`, and on its failure a step whose `::error::` names the key and says to re-run all jobs. | §1 |
| T2 | **The key** holds the API level and the revisions of the image and of the emulator package as `sdkmanager --list` reports them, so a new revision makes a new entry. `cache-key.sh` reads it, in `apks` for each API level and in each emulator job before the restore. | §1 |
| T3 | **`revisions.sh`** checks that the emulator and the image are installed in the key's revisions. `fill-cache.sh` downloads both with `sdkmanager` and fails with `::error::` naming `sdkmanager`'s message when the download fails, or when `revisions.sh` finds other revisions. `boot.sh` fails when `revisions.sh` finds the restored packages in other revisions, and installs only `platform-tools` with `sdkmanager`, which the cache does not hold. | §1 |
| T4 | **`apks.sh`'s `download()`** checks each `gh api` and `unzip` itself (a failure inside `$(…)` does not end the script under `set -e`) and fails with `::error::` naming the artifact, the run and the command's message. | §2 |
| T5 | **Facts to verify** (task 1): §3. | §3 |
| T6 | **`adbr` in `boot.sh`** asks `adb get-state` after every call that exits with a code other than 0 and after a shell call that exits 0 with no output. Unless it answers `device`, `adbr` logs the try, waits for the device (at most 60 s) and tries again, up to 3 tries in all; when it answers `device`, the call's exit code and error output end the script under `set -e`. | §4 |

## 1. The cache

GitHub's cache is per repository, with a size limit (10 GB by default); the cache already holds about 4.9 GB (Gradle
caches of `build-apk`, §3). When it outgrows the limit, GitHub removes the least recently used entries (M5). An entry
saved by a run on `main` is readable by runs on every branch; an entry saved on a branch only by that branch. The
emulator suite starts only by hand, by someone with write access, so no foreign run writes its entries. A restored
package is not checked by `sdkmanager` again; the key's revisions (T2) make sure it is the version `sdkmanager` would
install.

Only `apks` writes entries (M3). It reads the key of each API level of the matrix with the same `cache-key.sh` as the
emulator jobs, on the same `ubuntu-latest` runner image and so with the same folders. `actions/cache/save` reports a
failed save only as a warning, so the second lookup with `fail-on-cache-miss` is what fails `apks` then. The emulator
jobs only restore (M4). They read the key again; when a new revision of the image or the emulator comes out between
`apks` and a job's start, that job's key names an entry `apks` did not fill, and the job fails at its restore;
re-running all jobs lets `apks` fill it. The `platform-tools` that `boot.sh` installs are small and not part of the
entry.

## 2. Download errors

Today `id=$(download …)` hides a failure of `gh api` or `unzip` inside `download()`, and the job fails later with "holds
0 APKs, not one", which names neither the artifact's download nor its cause.

## 3. Facts to verify

- F1: the size of one API level's entry, and the cache's total with both entries and the existing caches against the
  repository's limit (M5). **Measured** after run
  [49669484581](https://github.com/keltauth/keltkey-android/actions/runs/49669484581) (2026-12-15, G1 on API 34 and
  37), which saved both entries: `emulator-checks-api34-image14-emulator37.3.10` holds 1,815,542,934 bytes (1.82 GB),
  `emulator-checks-api37-image8-emulator37.3.10` 2,581,207,909 bytes (2.58 GB), 4.40 GB together. With the 7 Gradle
  entries of `build-apk` (4,883,586,191 bytes) the cache held 9 entries with 9,280,337,034 bytes, under the default
  limit of 10 GB; the repository's own limit cannot be read (`actions/cache/storage-limit` answers HTTP 402). No Gradle
  entry was evicted, and the totals were the same after check 427's run 49683068411. The entries were saved on a
  branch and so serve only that branch's runs; the first run on `main` saves its own pair, the total then exceeds
  10 GB, and GitHub removes the least recently used entries (M5).
- F2: 27 jobs restoring the same entry at the same time all succeed. **Holds**, in check 427's run
  [49683068411](https://github.com/keltauth/keltkey-android/actions/runs/49683068411): 20 jobs, as many as GitHub runs
  at once, started their restore within 50 s (00:25:30–00:26:20 UTC) and ran them side by side; the other 7 restored
  as runners freed up (00:27:56–00:42:47 UTC). All 27 hit their API level's entry and restored it in 19–41 s.

## 4. adb after the boot

In run [49683068411](https://github.com/keltauth/keltkey-android/actions/runs/49683068411), G6b API 37's emulator
logged "Boot completed in 30341 ms", then "adb: device offline" and "adb: device 'emulator-5554' not found". The next
call, `adb shell getprop ro.build.fingerprint`, exited with code 255 and no error output, which is none of the
connection error messages `adbr` retried on, so `boot.sh` ended without a named reason. `adb get-state` tells a lost
connection from a real error whatever the failed call printed (T6).
