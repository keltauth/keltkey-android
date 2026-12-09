# KeltKey — Design: dependency verification for the test apps

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [dependency-verification design](../dependency-verification/design.md) · [verification-in-build-apk design](../verification-in-build-apk/design.md)

**Citation style.** This spec's maintainer decision is **M1**, its technical decisions **T1–T3**. Decisions of
earlier specs are qualified with their spec folder name.

## 0. Decision log (authority)

### Maintainer decisions

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | SHOULD | **The dependency verification covers the test apps as it covers the app.** Each test app has its own metadata file with the app's rules (allowed head, only new entries, aapt2 for Linux, macOS and Windows), its own settings check and a canary. `build-apk`'s strict mode compares both test apps' files with the base and builds both apps strictly; its write mode regenerates them, and the push job pushes them to the `deps-verify` branch together with the root file. | **dependency-verification M4**, **M13** and **T2**, as far as the generation and the local script cover only the app's build; **dependency-verification M20**, as far as the test apps' verification is out of scope and the documentation says that they are not verified; **dependency-verification M10** and **T9**, as far as the push job validates and pushes one file; **dependency-verification M21**, **T18** and **T19**, as far as the settings check and the canary cover only the root build; **verification-in-build-apk M4**, **T3** and **T4**, as far as the comparison with the base and the strict runs cover only the root file and the app's five task sets; **verification-in-build-apk M5** and **T7**, as far as the write mode regenerates, compares and hands over only the root file |

### Technical decisions

| # | Decision | Where |
|---|---|---|
| T1 | **The test apps' verification**: `tools/test-apps/probe/gradle/verification-metadata.xml` and `tools/test-apps/slot-occupier/gradle/verification-metadata.xml`, created once with the root file's allowed head and an empty `<components>`, then written by `docs/scripts/update-verification-metadata.sh` with the same rules as the app's file (`assembleDebug` of each test app, and the aapt2 jars of the three systems); each test app's `settings.gradle.kts` has the root's settings check and its `gradle.properties` sets strict mode. | §1 |
| T2 | **`build-apk` and the test apps**: the comparison, the strict runs, the write runs, the hand-over and the push cover the three files; a test app's file the base lacks is compared against the allowed head with an empty `<components>`, a removed one is refused; the existing tests of the changed scripts cover the test apps. | §1 |
| T3 | **Documentation** as §2. | §2 |

## 1. Dependency verification of the test apps (M1, T1, T2)

The three metadata files are the root `gradle/verification-metadata.xml` and the two test apps' files of T1. All
three have the same allowed head and are checked by the same `docs/scripts/compare-verification-metadata.sh`, of the
base commit in CI (verification-in-build-apk M7, M15).

- **Detection:** unchanged. `build-system-change.sh`'s expressions already match a test app's metadata file,
  `*.gradle.kts` and `gradle.properties`, so such a pull request is a build-system change.
- **Comparison with the base** (`build-system-change.sh compare`): each of the three files against the same file of
  the base commit. A test app's file the base lacks is compared against the allowed head with an empty
  `<components>`, so it may only add entries; a file the base has and the working tree lacks is refused. The result
  is `refused` when one file is refused, else `accepted` when one file adds entries, else `unchanged`; the log and the
  job summary list the lines per file.
- **Strict runs** (`update-verification-metadata.sh --verify`): after the app's five task sets, `assembleDebug` of each
  test app with `--refresh-dependencies`, and `resolveAapt2AllOs` for every aapt2 version the test app's file lists.
- **Write runs** (local and `--no-compare`): the same calls with `--write-verification-metadata sha256`, each writing
  its own build's file; locally, a refusal of any file restores all three.
- **Hand-over and push:** the artifact `verification-metadata` holds the three files under their repository paths; the
  push job accepts exactly those three regular files, compares each with the file of Dependabot's head commit as
  above, and replaces all three in the deps-verify commit.
- **Settings check and canary:** each test app's `settings.gradle.kts` fails a build whose mode is not strict, as the
  root's does; the canary also zeroes the Android Gradle plugin's checksums in each test app's file of its temporary
  copy and requires each test app's `help` to fail with a verification error.
- **Tests:** `build-system-change-test.sh`, `push-verification-metadata-test.sh` and `verification-canary-test.sh` cover
  the test apps' files: an added, a changed and a removed entry, a file the base lacks, a removed file, and a canary
  that fails for one test app only.

## 2. Documentation

- `TECHNICAL.md`, *Dependency verification*: the three files, the test apps' strict mode and settings check, the
  comparison, the strict and write runs and the push of all three; the *Specs* table gets the row
  `test-app-verification`.
- `tools/test-apps/README.md`: the test apps are verified like the app; how to update their files.
- `TESTS.md`: checks 420–422 as not run, and the summary sentence for them.
