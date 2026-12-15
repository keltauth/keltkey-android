# Requirements: the emulator's image from a cache, and download errors named

Related: [design](design.md) ("M*n*", "T*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md)

## Introduction

Every job of `.github/workflows/emulator-checks.yml` downloads the emulator and the Google Play system image of its API
level with `sdkmanager` in `boot.sh`. Usually that takes seconds, but in check 425 (run 49642592503) it took about
4 minutes in two jobs, which pushed them over 35 minutes; earlier a download ended with "Premature EOF" (run
49620103969). After this change the jobs take the emulator and the image from GitHub's cache when it holds them.
Separately, `apks.sh` names the real cause when an artifact cannot be downloaded, instead of a later, misleading
error.

The decisions are in the [design's decision log](design.md#0-decision-log-authority), which is the authority.

## Requirements

### Requirement 1: The cache (M1, T1–T3)

1. An emulator job SHALL take the emulator package and its API level's system image from the cache when the cache
   holds the same versions, and SHALL download them with `sdkmanager` otherwise.
2. A run that downloaded them SHALL leave them in the cache for later runs.
3. A job SHALL work the same whether the cache hit or missed.

### Requirement 2: Download errors (M2, T4)

1. When `apks.sh` cannot download or unpack an artifact, the job SHALL fail with an error that names the artifact and
   the cause.

### Requirement 3: Documentation

1. `TECHNICAL.md` (*Emulator checks on GitHub*) SHALL mention the cache; `TESTS.md` SHALL list checks 427 and 428 as
   not run.
