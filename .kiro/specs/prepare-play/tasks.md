# Tasks: prepare-play, the Google Play build started by hand

Related: [requirements](requirements.md) · [design](design.md) · [open points](requirements.md#open-points-for-the-maintainer)

Agent artifacts go to `.agents/`, never into the spec folder. No other spec changes. Gradle never gets the upload key;
only the job `sign` references the environment `google-play` and the secrets `PLAY_UPLOAD_*`; only the job `release`
has `contents: write`; every `uses:` is pinned to a full SHA, apart from `$/.github/actions/sign-bundle`; no `run:`
contains `${{`. The rulesets and the repository's settings are not changed by the coding agent. When a fact of design
§14 does not hold, or a point is not decided by this spec, stop, report it to the maintainer and wait.

- [ ] 1. **The spec** — this folder's three files on the branch `prepare-play`, approved by the maintainer before
  task 3. (R9)
- [ ] 2. **Open points** — the maintainer's answers to the [open points](requirements.md#open-points-for-the-maintainer)
  are recorded in the decision log with their strength, and the design follows them. Open point 1 before task 10,
  2 before tasks 11 and 12, each point 3.x before the task it touches.
- [ ] 3. **The version computation** — `git mv` `version.py` and `version-test.py` to
  `.github/workflows/prepare-play/`, then rewrite them per design §3 and §5, with the cases of §12.1. (M2, M4, M5,
  M9–M14, T2–T6, T9; R1, R2, R3.1, R7.1)
- [ ] 4. **The bundle check** — `git mv` `check-bundle.sh` and `check-bundle-test.sh` to
  `.github/workflows/prepare-play/`; comments and the usage line per design §7. (T2; R7.2)
- [ ] 5. **The workflow** — `.github/workflows/prepare-play.yml` per design §4 and §6, with its comments; delete
  `.github/workflows/play-release.yml`. (M1–M8, T1, T7, T8; R1, R3.2, R4, R5, R6)
- [ ] 6. **Test jobs and the action's comments** — `tests.yml` and `changes.sh` per design §8; the comments of
  `.github/actions/sign-bundle/action.yml` and `sign-bundle.mjs` per §7. (T8, T10; R6)
- [ ] 7. **Local checks** — `version-test.py`, `check-bundle-test.sh` and `sign-bundle.test.mjs` pass; `actionlint`
  if available and the static check of design §12.2. (acceptance criteria 1–4)
- [ ] 8. **Documentation** — `TECHNICAL.md` per design §9.1 and §9.2, `TESTS.md` per §9.3, `FORKING.md` and
  `.env.example` per §9.4; `README.md` unchanged (§9.5). The settings are written as the maintainer's steps. (T11,
  T12, T14; R8)
- [ ] 9. **Scope** — `git diff main --stat` lists only the files of design §2; `play-release.yml` and
  `.github/workflows/play-release/` are named only where acceptance criterion 4 allows. (acceptance
  criteria 4, 6)
- [ ] 10. **The pull request body** — lists the maintainer's settings (the environment's deployment branches `main`
  and `diagnostic/*`, `PLAY_VERSION_CODE_OFFSET` 10000, `VERSION_RUN_OFFSET` if wanted) in the order of open point 1,
  and the checks after the merge (433–439). (R8.1)
- [ ] 11. **The pull request** — push the branch and open the pull request into `main` with `gh api
  repos/keltauth/keltkey-android/pulls`; do not approve or merge it. Run check 432 and record it in `TESTS.md`. If the
  pull request shows "Commits must have verified signatures", report it and change nothing. (acceptance criterion 5)
- [ ] 12. **After the merge** — the maintainer's settings and checks 433–439 as open point 2 decides, with their
  results in `TESTS.md`. (acceptance criterion 7)
