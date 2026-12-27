# Tasks: check-play-signing, a check of the Google Cloud setup of the Play upload signing

Related: [requirements](requirements.md) · [design](design.md)

Agent artifacts go to `.agents/`, never into the spec folder. No other spec changes. In `prepare-play-hsm.yml` only
the environment's name changes; its folder and `.github/actions/` do not change. The coding agent changes no GitHub setting or variable, runs no
`apply` and starts no run against Google Cloud; those are the maintainer's steps (design §9) and checks (design
§11). When a fact of design §13 does not hold, or a point is not decided by this spec, stop, report it to the
maintainer and wait.

- [ ] 1. **The spec** — this folder's three files on the branch `check-play-signing`, approved by the maintainer
  before task 2.
- [ ] 2. **The configuration** — `variables.tf`, `main.tf` and `outputs.tf` per design §4; `tofu fmt` and
  `tofu validate` per §10.2. (M7, M8, M3, M13, M14, T2–T4; R2, R3.2, R5; acceptance criteria 2 and 3)
- [ ] 3. **The script and its test** — `check.py` per design §5.2, §5.3, §6 and §7, `check-test.py` per §10.1, both
  mode `755`. (M2–M5, M10, T5–T8; R3, R4; acceptance criterion 1)
- [ ] 4. **The workflows** — `check-play-signing.yml` per design §5.1; in `prepare-play-hsm.yml`, `environment:
  play-signing` and the comments that name the environment. (M1, M6, M7, M14, T1; R1, R5.4; acceptance criteria 4,
  5 and 7)
- [ ] 5. **Test jobs** — `tests.yml` and `changes.sh` per design §10.3. (T8; R7.2; acceptance criterion 6)
- [ ] 6. **Documentation** — `TECHNICAL.md`, `FORKING.md` and `TESTS.md` per design §8 and §11. (M11, M12, M14, T10,
  T11; R6, R7.1; acceptance criteria 8 and 9)
- [ ] 7. **Local checks** — acceptance criteria 1–11.
- [ ] 8. **The pull request** — push the branch and open the pull request into `main` with
  `gh api repos/keltauth/keltkey-android/pulls -f title=… -f body=… -f head=check-play-signing -f base=main`; do
  not approve or merge it. Its body lists the maintainer's steps of design §9 in order (the first release with the
  HSM key before; the environment `play-signing`; the targeted `apply` from the branch; the variable and
  the trial run; the merge right after it, with no release on `main` between the variable and the merge; the `apply` that removes the old pool; deleting
  `google-play`; the check) and checks 464–470. (M12, M15; acceptance criterion 12)
- [ ] 9. **After the merge** — the maintainer's checks 466–470, with their results in `TESTS.md`.
