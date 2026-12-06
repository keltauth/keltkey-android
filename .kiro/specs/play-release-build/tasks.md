# Tasks: CI release build for Google Play

Related: [requirements](requirements.md) · [design](design.md) · [manual checks](device-test.md)

Agent artifacts go to `.agents/`, never into the spec folder. No merged spec changes (M11). Gradle never gets the
upload key; only the job `sign` references the environment `google-play` and the secrets `PLAY_UPLOAD_*`; every
`uses:` is pinned to a full SHA, apart from `$/.github/actions/sign-bundle`; no `run:` contains `${{`. When a fact of
design §15 does not hold, or a point is not decided by this spec, stop, report it to the maintainer and wait (M13).

- [ ] 1. **The spec** — this folder's four files, on the branch `play-release-build`, approved by the maintainer
  before task 2. (M10–M12; R9)
- [ ] 2. **Facts** — F1–F3 of design §15 are verified; repeat F1 after task 3 with the real change. F4 and F7 are
  checked first by the job `sign-bundle` of the pull request (check 392); F4–F9 by the first runs (checks 394 and
  398). (T16)
- [ ] 3. **Gradle** — `ReleaseVersion.kt` and `ReleaseVersionTest.kt`; `app/build.gradle.kts` per design §4.2;
  `docs/scripts/update-verification-metadata.sh` per §4.3. (M5, M7, T6, T14; R3)
- [ ] 4. **The version computation** — `.github/workflows/play-release/version.py` and `version-test.py` per design
  §3 and §6, with the cases of §14.1. (M2, M3, M18, T2–T5; R2, R7.1)
- [ ] 5. **The bundle check** — `check-bundle.sh` and `check-bundle-test.sh` per design §7 and §14.1. (T8; R3.7,
  R7.2)
- [ ] 6. **The signing action** — `.github/actions/sign-bundle/` per design §8, with `sign-bundle.test.mjs` per
  §14.1 and PEM constants of throwaway keys only. (M14–M16, T10–T12; R4, R7.3)
- [ ] 7. **The workflow** — `.github/workflows/play-release.yml` per design §5, with its comments. (M1, M5–M8, M20,
  T1, T7, T9; R1, R5, R6)
- [ ] 8. **Test jobs** — `tests.yml` and `changes.sh` per design §9. (M6, T13; R6.4)
- [ ] 9. **Local checks** — the Gradle runs of design §14.2, the unit tests of §14.1, the static checks of §14.3 and
  the one run of the action with the real tools of §14.4 (throwaway key deleted afterwards). (acceptance criteria
  1–7)
- [ ] 10. **Documentation** — `TECHNICAL.md` per design §11.1 and §11.2, `FORKING.md` per §11.3, `.env.example` and
  `keltkey-build-env.md` per §11.4, `TESTS.md` per §11.5. (M4, M9, M12, M17, M19, T15; R8)
- [ ] 11. **The pull request** — commit, push the branch and open the pull request into `main` with `gh api
  repos/keltauth/keltkey-android/pulls`; do not merge. `git diff main --stat` lists only the files of design §2. Run
  check 392 and record it in `device-test.md` and `TESTS.md`. Report the pull request's URL, the run URLs and the
  maintainer's one-time setup steps (design §11.1). If the pull request shows "Commits must have verified
  signatures", report it and change nothing. (acceptance criteria 8, 9)
- [ ] 12. **After the merge** — the maintainer's setup and checks 393–399 of [device-test.md](device-test.md), with
  their results in `device-test.md` and `TESTS.md`. (acceptance criterion 10)
