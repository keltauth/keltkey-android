# Tasks: reviewed versions of okhttp and CameraX

Related: [requirements](requirements.md) · [design](design.md)

- [x] 1. **The check** — the block `reviewed-versions` in `.github/workflows/tests/changes.sh` and the job
  `reviewed-versions` in `.github/workflows/tests.yml`, listed in the `needs` of `tests`. (M1–M3; R1)
- [x] 2. **Documentation** — the job in the test workflow's paragraph of `TECHNICAL.md`. (M1, M2, M4)
- [ ] 3. **On the pull request** — the job `reviewed-versions` runs and succeeds, and `tests` succeeds.
