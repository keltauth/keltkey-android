# Design: reviewed versions of okhttp and CameraX

Related: [requirements](requirements.md) ("R*n*") · [tasks](tasks.md) · [manual checks](device-test.md)

## 0. Decision log

| # | Decision | Strength | Overrules |
|---|---|---|---|
| M1 | **okhttp is pinned to the reviewed version 5.5.1.** A different `okhttp = "…"` line in `gradle/libs.versions.toml` fails the job `reviewed-versions` of `.github/workflows/tests.yml` until the new version has been checked for non-standard cryptography (15 CFR 742.15(b)) and the pinned version in the job is updated. If a version brings non-standard cryptography, the notification of 15 CFR 742.15(b)(2) is made before it is merged. | MUST | — |
| M2 | **CameraX is pinned to the reviewed version 1.7.0.** A different `camerax = "…"` line fails the same job until the *Native code* check in `TECHNICAL.md` has been repeated for the new version and the pinned version is updated. | MUST | — |
| M3 | **The versions are read from `gradle/libs.versions.toml` with `grep -qx`**, one line per library, inline in the job. | MAY | — |
| M4 | **A Dependabot update is reviewed in its `deps-verify/…` pull request**, which also updates the pinned version; nothing is pushed onto the `dependabot/…` branch. | MAY | — |

## 1. Design

- `.github/workflows/tests/changes.sh` gets a block `reviewed-versions`: it is `true` when `gradle/libs.versions.toml`
  changed, and in the cases where every test runs (a manual run, the test workflow's own files, a failed `git diff`).
- `.github/workflows/tests.yml` gets the job `reviewed-versions` in the shape of the other test jobs (`needs: changes`,
  its `if`, `contents: read`, a checkout) and lists it in the `needs` of the job `tests`, so a failure fails the
  required check.
- `TECHNICAL.md` names the job in the CI paragraph of the test workflow.

## 2. Testing

The job runs on the pull request of this change, because the test workflow's own files change. There is nothing to
check on a device.
