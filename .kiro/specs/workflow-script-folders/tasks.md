# Tasks: workflow scripts in per-workflow folders

Related: [requirements](requirements.md) · [design](design.md) · [manual checks](device-test.md)

Agent artifacts go to `.agents/`, never into the spec folder. Earlier specs are not modified, also where they name an
old path. The moved scripts change only as design §3 says. Code comments, tests and documents describe the layout as
it is and name no earlier version of it. No secret, no variable and no new action in `tests.yml`; every `uses:` stays
pinned to a full SHA; no `run:` contains `${{`. No file under `.kiro/steering/` changes.

- [ ] 1. **The moves** — on the branch `workflow-script-folders`, the eight `git mv` of design §2; `git diff -M
  --summary main` shows eight renames and no mode change. (M1; R1; acceptance criterion 1)
- [ ] 2. **The spec** — this folder's four files. (M4; R6.1)
- [ ] 3. **Path edits** — `build-apk.yml`, `verification-metadata.yml` and the moved scripts and tests per design §3;
  the local checks of design §8.1 pass, including the check that every script path named in a workflow file exists
  and is executable. (M2, T4, T5; R2, R5.3; acceptance criteria 3, 5)
- [ ] 4. **The proof test's list** — `test-public-suffix-list.dat` per design §3.1, and `check-signing-proof-test.py`
  reading it per design §3; the test passes from the repository and as a copy of its folder outside the repository
  (design §8.1). (T1; R4; acceptance criteria 3, 4)
- [ ] 5. **The test workflow** — the jobs `signing-proof` and `pinned-lists` in `tests.yml` per design §4.1, the two
  blocks and the four-output line in `changes.sh` per design §4.2; the local check of design §8.2 passes. (M3, T1,
  T2; R3; acceptance criterion 6)
- [ ] 6. **The old test steps** — `signing-certificates.yml` per design §5.1 and `update-pinned-lists.yml` per design
  §5.2. (M3, M5, T3; R5.1, R5.2)
- [ ] 7. **Documentation** — `TECHNICAL.md` per design §6.1, `TESTS.md` per design §6.2; the search of acceptance
  criterion 2 finds nothing. (M2, T6; R2.1, R6.2–R6.4; acceptance criteria 2, 9)
- [ ] 8. **Checks on GitHub** — open the pull request into `main`; run checks 371–374 on its runs and check 375 as one
  `workflow_dispatch` of `update-pinned-lists.yml` on the branch. Record the run URLs and outcomes, and what check
  375's run pushed or opened, in `device-test.md` and `TESTS.md`. After opening the pull request, put its number into
  the check-348 note in `TESTS.md` (design §6.2). (acceptance
  criteria 7, 8)
