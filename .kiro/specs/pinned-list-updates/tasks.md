# Tasks: weekly updates of the pinned lists

Related: [requirements](requirements.md) · [design](design.md) · [manual checks](device-test.md)

Agent artifacts go to `.agents/`, never into the spec folder. Earlier specs are not modified. Every new script is
committed executable; no `run:` contains `${{`; the workflow has no `uses:`.

- [ ] 1. **Facts to verify first** — read design §12; F1–F3 are verified by check 348 on GitHub (task 9), F4 by
  checks 348 and 351 and F5 by check 351 (task 10). Stop and ask the maintainer where §12 says so. (T14)
- [x] 2. **Comparison script** — `.github/workflows/compare-pinned-lists.py` with `check`, `compare` and
  `find-issue` per design §5 and the texts of §7.1 and §7.2 (`report.md`) (M4, M7, T5–T7, T9). (R2.3, R2.4, R3.2–R3.4)
- [x] 3. **Update script** — `.github/workflows/update-pinned-lists.sh` per design §4, §6, §7.2, §7.3 and §8 (M3,
  M5–M7, T1, T4, T8–T11). (R2, R3.1, R3.5, R4, R5)
- [x] 4. **Test** — `.github/workflows/update-pinned-lists-test.sh` per design §9; it passes on Linux, and with Bash
  3.2 where available (T12). (acceptance criteria 1–3)
- [x] 5. **Workflow** — `.github/workflows/update-pinned-lists.yml` as in design §3; `actionlint` and
  `check-jsonschema --builtin-schema vendor.github-workflows` where available; the `grep` checks of acceptance
  criterion 4 (M2, T3). (R1; acceptance criterion 4)
- [x] 6. **Documentation** — `TECHNICAL.md` per design §10: both *Updating the …* sections, the paragraph *Before
  each release*, the sentence appended to the end of the existing sub-bullet **After the repository is public:** (after "…the
  preinstalled `gh` and `git`.") (the *Specs* row is already in); then acceptance
  criterion 5 (M8–M10, T13). (R6.1–R6.4; acceptance criteria 5, 6)
- [x] 7. **Tests log** — checks 348–352 in `TESTS.md` with ⬜ and the summary line of design §10 (M1). (R6.5;
  acceptance criterion 6)
- [x] 8. **Gate and repository checks** — `./gradlew --no-daemon assembleDev testDevDebugUnitTest lintDevDebug` with
  the environment of `keltkey-build-env.md`; `git grep -nE 'FIND-[0-9]+|threat.?model'` prints nothing.
  (acceptance criteria 7, 8)
- [ ] 9. **Check on GitHub before the merge** — after the pull request is open, run check 348 once (one
  `workflow_dispatch` on `pinned-list-updates`) and record its run URL and outcome in `device-test.md` and `TESTS.md`.
  If it pushed, report the branch `list-update/pinned-lists` and the issue URL; do not open a pull request from the
  branch and do not run checks 349–351. The pull request's CI (`build-apk`, `verification-metadata`) passes.
  (acceptance criteria 8, 9)
- [ ] 10. **Maintainer's checks on GitHub** — the maintainer runs checks 349–351 when they choose, before or after
  the merge, and records them.
- [ ] 11. **Check after the merge** — the maintainer runs check 352 once the change is on `main` and records it.
