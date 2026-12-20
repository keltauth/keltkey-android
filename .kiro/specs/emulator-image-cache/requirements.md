# Requirements: the emulator's image from a cache, and download errors named

Related: [design](design.md) ("M*n*", "T*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md)

## Introduction

Every job of `.github/workflows/emulator-checks.yml` downloads the emulator and the Google Play system image of its API
level with `sdkmanager` in `boot.sh`. Usually that takes seconds, but in check 425 (run 49642592503) it took about
4 minutes in two jobs, which pushed them over 35 minutes; earlier a download ended with "Premature EOF" (run
49620103969). After this change the job `apks` makes sure GitHub's cache holds the emulator and the images before any
emulator job starts, and the emulator jobs take them only from the cache.
Separately, `apks.sh` names the real cause when an artifact cannot be downloaded, instead of a later, misleading
error. And `boot.sh` tries a failed `adb` call again whenever the emulator has lost its connection.

The decisions are in the [design's decision log](design.md#0-decision-log-authority), which is the authority.

## Requirements

### Requirement 1: The cache (M1, M3–M5, T1–T3)

1. Before any emulator job starts, the job `apks` SHALL make sure that the cache holds, for each API level of the
   run's matrix, the emulator package and that level's system image in the revisions `sdkmanager` would install. When
   the cache holds the entry, `apks` SHALL only look it up and download nothing; otherwise it SHALL download both with
   `sdkmanager` and save them under the key the emulator jobs use.
2. When that download fails or the saved entry cannot be found afterwards, `apks` SHALL fail, so that no emulator job
   starts.
3. An emulator job SHALL take the emulator package and its API level's system image only from the cache and SHALL
   download neither; when the cache does not hold them, the job SHALL fail at once with an error that names the
   missing entry.
4. Entries saved by a run SHALL stay in the cache for later runs, until GitHub removes them.

### Requirement 2: Download errors (M2, T4)

1. When `apks.sh` cannot download or unpack an artifact, the job SHALL fail with an error that names the artifact and
   the cause.

### Requirement 3: Documentation

1. `TECHNICAL.md` (*Emulator checks on GitHub*) SHALL mention the cache; `TESTS.md` SHALL list checks 427 and 428 with
   their results.

### Requirement 4: Boot (M6, T6)

1. When an `adb` call in `boot.sh` fails while the emulator is not connected, the job SHALL wait for the emulator and
   try the call again, up to 3 tries in all; when the emulator is connected, the call's error SHALL end the job.
