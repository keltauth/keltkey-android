# Tasks: dependency-verification metadata in `build-apk.yml`

Related: [requirements](requirements.md) · [design](design.md) · [manual checks](device-test.md)

Every Gradle command runs with the environment of [`keltkey-build-env.md`](../../steering/keltkey-build-env.md).
Agent artifacts go to `.agents/`, never into the spec folder. Earlier specs are not modified. No file under
`.kiro/steering/` changes. Every new script is committed executable; no `run:` contains `${{`; an inline `run:` has at
most 5 lines; every `uses:` stays pinned to a full commit SHA; no job gains a permission, a secret or a variable.

- [ ] 1. **The spec** — this folder's four files. (M9)
- [ ] 2. **`update-verification-metadata.sh`** — `--verify` and `--no-compare`, `--report` removed, the header
  comment, per design §6. In the sandbox: `--verify` passes on the change's tree, fills
  `build/verification-metadata/apks/logging/` and `…/nolog/` and leaves `git status --porcelain` clean; with one
  aapt2 `-osx.jar` entry removed on a scratch branch it fails in the aapt2 call (F3); without an option, run twice, the
  second run reports "unchanged"; `--no-compare` exits 0. (M4, M5, T4; R4.3, R8.3; acceptance criteria 4, 5)
- [ ] 3. **`build-system-change.sh` and its test** — `mode` per design §3 and `compare`, which runs the base commit's
  comparison, per design §5 in `.github/workflows/build-apk/`, and `build-system-change-test.sh` per design §12; the
  test passes. (M1, M4, M5, M7, M14, M15, T1, T3; R2, R4.2, R5.2; acceptance criterion 3)
- [ ] 4. **The moves** — `git mv` of `push-verification-metadata.sh` and its test into `.github/workflows/build-apk/`,
  the path edits of design §7.2; `git rm` of `report-verification-metadata.sh`; the header comments of design §11;
  `push-verification-metadata-test.sh`, `verification-metadata-test.sh` and `verification-canary-test.sh` pass. (M8,
  T8, T9; R8.2; acceptance criteria 1, 3)
- [ ] 5. **`build-apk.yml`** — the checkout depth, the mode step, the step conditions, the uploads, the error step
  and its text, the outputs and the timeout of design §4.1; the signing and `combine` conditions of design §4.2; the
  push job of design §7.1. `git rm .github/workflows/verification-metadata.yml`. (M2–M6, M11–M16, T2, T5–T7, T11; R1, R3–R7)
- [ ] 6. **`tests.yml`** — the four jobs, the `changes` outputs, the `needs` of `tests` and the four blocks of
  `changes.sh` per design §8. (M8, T10; R8.4)
- [ ] 7. **Workflow checks** — design §12, row *The workflows*: `actionlint` and `check-jsonschema` when available,
  the `grep` checks of acceptance criteria 1 and 2, every script path named in a workflow exists and is executable.
  (R9; acceptance criteria 1, 2)
- [ ] 8. **Documentation** — `TECHNICAL.md`, `FORKING.md` and `TESTS.md` per design §11, including checks 376–384
  with ⬜, the summary paragraph's clause for them and the notes on checks 339, 341, 342, 343, 345, 350 and 373;
  in `TECHNICAL.md` also the sentence "it is the one check to require", the bullet *A missing checksum*, *Getting an
  APK without building*, the append-only file, the head-change procedure and the advice on Dependabot branches edited
  by hand (M14–M16); the required-check comments of `tests.yml`; the GitHub-side rules in the push job's comment of
  `build-apk.yml`.
  (T12; R10; acceptance criterion 8)
- [ ] 9. **Checks on GitHub before the merge** — push the branch, open the pull request into `main`, and run checks
  376–379 of `device-test.md`: the pull request's own runs (376, 377), then a throwaway pull request without a
  build-system change (378) and one that changes a checksum (379), each closed and its branch deleted afterwards.
  Record run URLs, outcomes and durations in `device-test.md` and `TESTS.md`. If 377 fails on a missing checksum,
  stop and ask the maintainer (F2, F4). (acceptance criteria 6, 7)
- [ ] 10. **Checks after the merge** — the maintainer runs checks 380–384 on the merge's push, the next Dependabot
  pull requests and a fork pull request, and records the results in `device-test.md` and `TESTS.md`. If 381 finds the
  push job skipped, stop and ask the maintainer (F1).
