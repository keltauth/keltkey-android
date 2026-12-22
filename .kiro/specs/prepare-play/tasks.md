# Tasks: prepare-play, the Google Play build started by hand

Related: [requirements](requirements.md) · [design](design.md) · [open points](requirements.md#open-points-for-the-maintainer)

Agent artifacts go to `.agents/`, never into the spec folder. No other spec changes. Gradle never gets the upload key;
only the job `sign` references the environment `google-play` and the secrets `PLAY_UPLOAD_*`; no job has a `write`
permission; every `uses:` is pinned to a full SHA, apart from `$/.github/actions/sign-bundle`; no `run:` contains
`${{`. The rulesets and the repository's settings are not changed by the coding agent. When a fact of design §14 does
not hold, or a point is not decided by this spec, stop, report it to the maintainer and wait.

- [ ] 1. **The spec** — this folder's three files on the branch `prepare-play`, approved by the maintainer before
  task 3. (R9)
- [ ] 2. **Open point** — the maintainer's answer to the [open point](requirements.md#open-points-for-the-maintainer)
  is recorded in the decision log with its strength, and the design follows it, before tasks 8 and 10.
- [ ] 3. **The version computation** — `git mv` `version.py` and `version-test.py` to
  `.github/workflows/prepare-play/`, then rewrite them per design §3 and §5, the release form link of §5.6 included,
  with the cases of §12.1. (M2, M4, M5, M7, M9–M14, M21, T2–T6, T9; R1, R2, R3.1, R5.1, R5.3, R5.7, R7.1)
- [ ] 4. **The bundle check** — `git mv` `check-bundle.sh` and `check-bundle-test.sh` to
  `.github/workflows/prepare-play/`; comments and the usage line per design §7. (T2; R7.2)
- [ ] 5. **The workflow** — `.github/workflows/prepare-play.yml` per design §4 and §6, the job `release-link` and its
  summary included, with its comments; delete `.github/workflows/play-release.yml`. (M1–M7, T1, T7, T8; R1, R4, R5,
  R6)
- [ ] 6. **Test jobs and the signing action** — `tests.yml` and `changes.sh` per design §8; the comments of
  `.github/actions/sign-bundle/action.yml` and `sign-bundle.mjs`, the summary's row *Branch* instead of *Tag* and
  `sign-bundle.test.mjs` per §7. (M15, T8, T10, T14; R4.4, R6, R7.3)
- [ ] 7. **Local checks** — `version-test.py`, `check-bundle-test.sh` and `sign-bundle.test.mjs` pass; `actionlint`
  if available and the static checks of design §12.2, the local run of the `release-link` step included.
  (acceptance criteria 1–4)
- [ ] 8. **Documentation** — `TECHNICAL.md` per design §9.1 and §9.2 (release immutability in *One-time setup*,
  M8a), `TESTS.md` per §9.3, `FORKING.md` and `.env.example` per §9.4; `README.md` unchanged (§9.5). The settings are
  written as the maintainer's steps; *When a run fails* offers new runs only and states the limit of M8; step 4 of
  *Each release or diagnostic build* carries the statement of M21 on diagnostic releases. (M8, M8a, T11, T12,
  M18–M22; R2.12, R5.5, R5.6, R5.8, R8)
- [ ] 9. **Scope** — `git diff main --stat` lists only the files of design §2; `play-release.yml` and
  `.github/workflows/play-release/` are named only where acceptance criterion 4 allows. (acceptance
  criteria 4, 6)
- [ ] 10. **The pull request body** — lists the maintainer's settings (the environment's deployment branches `main`
  and `diagnostic/*`, `PLAY_VERSION_CODE_OFFSET` 10000, `VERSION_RUN_OFFSET` if wanted; release immutability, already
  on) in the order of M16 (the variables before the merge, the environment right after it), and the checks after
  the merge (433–441) in the order of design §13 (M17). (R8.1, R10)
- [ ] 11. **The pull request** — push the branch and open the pull request into `main` with `gh api
  repos/keltauth/keltkey-android/pulls`; do not approve or merge it. Run check 432 and record it in `TESTS.md`. If the
  pull request shows "Commits must have verified signatures", report it and change nothing. (acceptance criterion 5)
- [ ] 12. **After the merge** — the maintainer's settings (M16) and checks 433–441 in the order of design §13 (433, then
  the diagnostic trial run 437 without publishing, M17), with their results in `TESTS.md`. (acceptance criterion 7)
