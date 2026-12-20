# KeltKey — Design: no verification canary in the write mode

Related: [requirements](requirements.md) ("R*n*") · [spec conventions](../../steering/keltkey-specs.md) · [dependency-verification design](../dependency-verification/design.md) · [verification-in-build-apk design](../verification-in-build-apk/design.md)

**Citation style.** This spec's maintainer decision is **M1**. Decisions of earlier specs are qualified with their
spec folder name.

## 0. Decision log (authority)

| # | Strength | Decision | Overrules |
|---|---|---|---|
| M1 | MAY | **The job `build` skips the step *Verification canary* in the write mode**, with `if: steps.mode.outputs.mode != 'write'`. | **dependency-verification** requirement 1.6 and **T19**, and **verification-in-build-apk** requirement 5.1, **T2** and the step table of §4.1, as far as the canary runs on every run and in every mode |

## 1. What changes

- `.github/workflows/build-apk.yml`: the condition on *Verification canary* and its comment.
- `TECHNICAL.md`: the canary's paragraph and a row in the *Specs* table.
- `TESTS.md`: a note on check 339.
- Not changed: `verification-canary.sh` and its test; merged specs.

## 2. Verification

- This pull request's `build-apk` run (normal mode: no build-system change) runs the canary and passes.
- After the merge, `@dependabot recreate` on #65: its run logs `mode=write`, skips *Verification canary*, regenerates
  the metadata, and the job *push verification metadata* pushes `deps-verify/‹Dependabot's branch›` (check 339).
