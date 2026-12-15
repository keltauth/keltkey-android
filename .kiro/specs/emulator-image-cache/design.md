# KeltKey — Design: the emulator's image from a cache, and download errors named

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [emulator-checks design](../emulator-checks/design.md) · [emulator-checks-split design](../emulator-checks-split/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M2**, its technical decisions **T1–T5**. Decisions of
earlier specs are qualified with their spec folder name.

## 0. Decision log (authority)

### Maintainer decisions

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MAY | **The emulator jobs take the emulator and the system image from GitHub's cache**, to save time and to avoid slow or broken downloads. | **emulator-checks T4**, as far as every job downloads the image |
| M2 | MAY | **`apks.sh` names the real cause of a failed artifact download.** | — |

### Technical decisions

| # | Decision | Where |
|---|---|---|
| T1 | **`actions/cache`** (the official action, pinned to a full SHA) restores and saves `$ANDROID_HOME/system-images/android-‹API›/google_apis_playstore/x86_64` and `$ANDROID_HOME/emulator`, before `boot.sh`. | §1 |
| T2 | **The key** holds the API level and the revisions of the image and of the emulator package as `sdkmanager --list` reports them, read in a step before the restore, so a new revision makes a new entry. | §1 |
| T3 | **`boot.sh`** checks whether the restored packages are installed in the expected revision; `sdkmanager` then finds them installed and downloads nothing; on a miss it downloads as today. | §1 |
| T4 | **`apks.sh`'s `download()`** checks each `gh api` and `unzip` itself (a failure inside `$(…)` does not end the script under `set -e`) and fails with `::error::` naming the artifact, the run and the command's message. | §2 |
| T5 | **Facts to verify** (task 1): §3. | §3 |

## 1. The cache

GitHub's cache is per repository, with a size limit (10 GB by default); the cache already holds about 4.7 GB (Gradle
caches of `build-apk`). An entry saved by a run on `main` is readable by runs on every branch; an entry saved on a
branch only by that branch. The emulator suite starts only by hand, by someone with write access, so no foreign run
writes its entries. A restored package is not checked by `sdkmanager` again; the key's revisions (T2) make sure it is
the version `sdkmanager` would install.

## 2. Download errors

Today `id=$(download …)` hides a failure of `gh api` or `unzip` inside `download()`, and the job fails later with "holds
0 APKs, not one", which names neither the artifact's download nor its cause.

## 3. Facts to verify

- F1: the size of one API level's entry, and whether both together, with the existing caches, stay under the
  repository's cache limit without evicting `build-apk`'s Gradle caches. If not, pause and ask.
- F2: a job with a cache hit boots faster than one without, measured in "Boot the emulator".
- F3: 27 jobs restoring the same entry at the same time all succeed.
