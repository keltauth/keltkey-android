# KeltKey — Design: the test apps from build-apk

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [manual checks](device-test.md) · [spec conventions](../../steering/keltkey-specs.md) · [build-apk-inputs design](../build-apk-inputs/design.md) · [test-app-verification design](../test-app-verification/design.md) · [app-check-on-use design](../app-check-on-use/design.md)

**Citation style.** This spec's maintainer decisions are **M1–M6**, its technical decisions **T1–T5**. Decisions of earlier specs are qualified with their spec folder name.

## 0. Decision log (authority)

### Maintainer decisions

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MAY | **A manual run of `build-apk.yml` offers one checkbox, *Also build the test apps*,** which builds both test apps. | — |
| M2 | MAY | **The copies are the probe 1 to 3 and the slot occupier 1 to 17**, as the emulator suite uses them. | — |
| M3 | MAY | **The slot occupier's folder is renamed from `tools/test-apps/slot-occupier` to `tools/test-apps/slots`;** its application id and label stay. | **app-check-on-use M13** and its file table, **dependency-verification M20**, **test-app-verification T1**, as far as they name the folder `slot-occupier` |
| M4 | MAY | **`build-apk` builds every copy numbered from 1** (`-Pcopy=1` …), so ids and labels are symmetric; the unnumbered originals stay for building by hand. | — |
| M5 | MAY | **One Gradle call per copy**, as the emulator suite does today. | — |
| M6 | MAY | **The rename is merged in one pull request by bypassing the required check `build`:** the base's comparison refuses the moved `tools/test-apps/slot-occupier/gradle/verification-metadata.xml` as missing; the maintainer checks that the moved file's content is unchanged and merges by bypass, as verification-in-build-apk M15 foresees for a deliberate change. | — |

### Technical decisions

| # | Decision | Where |
|---|---|---|
| T1 | **Input `TEST_APPS`** (boolean, default `false`, description *Also build the test apps*), next to `NOLOG`, `INSECURE` and `FAKERELEASE`. | §1 |
| T2 | **The job `build-test-apps`** runs only on a manual run with `inputs.TEST_APPS`, set up like `build-insecure` (checkout without credentials, Java 25, the Android SDK, Gradle with `cache-provider: basic`), `permissions: contents: read`, no secret, no configuration check (no `APPLICATION_ID` is involved). It runs `.github/workflows/build-apk/build-test-apps.sh`. | §1 |
| T3 | **`build-test-apps.sh`** builds, for each app and each copy, `./gradlew --no-daemon -p tools/test-apps/‹folder› assembleDebug -Pcopy=‹n›` with strict verification, reads the APK's package and label with `aapt2 dump badging`, fails if they differ from §2, and copies it to `test-apps/‹application id›.apk`. The upload `keltkey-test-apps` takes `test-apps/*.apk` with `if-no-files-found: error`. No test script: check 423 covers it. | §1, §2 |
| T4 | **Documentation** as §3. | §3 |
| T5 | **Facts to verify** (task 1): §4. | §4 |

## 1. The workflow

```yaml
workflow_dispatch:
  inputs:
    NOLOG: …            # unchanged
    INSECURE: …         # unchanged
    FAKERELEASE: …      # unchanged
    TEST_APPS:
      description: "Also build the test apps"
      type: boolean
      default: false
```

`build-test-apps`: `if: github.event_name == 'workflow_dispatch' && inputs.TEST_APPS`. No signing job: the debug key
of the job's Gradle signs the APKs; a new runner has a new debug key, so the APKs of two runs do not install over each
other, which no use of them needs.

## 2. The APKs

| App | Copies | Application id | Label | File |
|---|---|---|---|---|
| Probe (`tools/test-apps/probe`) | 1–3 | `app.keltkey.testapp.probe.copy‹n›` | Probe ‹n› | `app.keltkey.testapp.probe.copy‹n›.apk` |
| Slot occupier (`tools/test-apps/slots`) | 1–17 | `app.keltkey.testapp.slots.copy‹n›` | Slots ‹n› | `app.keltkey.testapp.slots.copy‹n›.apk` |

The slot occupier's start delay stays "6 s plus the copy number", so copies 1–17 start after 7–23 s (today's original
and copies 2–17: 6 s and 8–23 s); whether check 325 still holds is shown by the emulator suite's change that switches
to these APKs.

## 3. Documentation

- `TECHNICAL.md`: the checkbox, the job, the artifact and the copies where the manual run's checkboxes are described;
  the folder name wherever it appears; the *Specs* table gets the row `build-test-apps`.
- `tools/test-apps/README.md`: the folder name, and that a manual `build-apk` run with *Also build the test apps*
  builds the copies 1–3 and 1–17.
- Every other file that names `tools/test-apps/slot-occupier` (the `build-apk` scripts and their tests,
  `docs/scripts/update-verification-metadata.sh`, `settings.gradle.kts`, the emulator suite's `test-apps.sh`,
  `TESTS.md`) names `tools/test-apps/slots`; merged specs stay unchanged.
- `TESTS.md`: checks 423 and 424 as not run, and the summary sentence for them.

## 4. Facts to verify

- F1: `-Pcopy=1` gives `app.keltkey.testapp.probe.copy1` / *Probe 1* and `app.keltkey.testapp.slots.copy1` /
  *Slots 1*.
- F2: after the folder move, both test apps still build strictly, and `update-verification-metadata.sh --verify`
  passes.
- F3: as M6 describes, the base's comparison refuses the moved file, and only for that reason; every other
  check of the pull request passes.
