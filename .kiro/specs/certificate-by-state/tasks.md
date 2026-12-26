# Tasks: certificate-by-state, the upload certificate decided by the variable's state

Related: [requirements](requirements.md) · [design](design.md)

Agent artifacts go to `.agents/`, never into the spec folder. No other spec changes. The coding agent changes no
GitHub setting or variable and starts no run against the HSM; those are the maintainer's checks (design §12). If a
point is not decided by this spec, stop, report it to the maintainer and wait.

- [ ] 1. **The spec**: this folder's three files on the branch `certificate-by-state`, approved by the maintainer
  before task 2.
- [ ] 2. **The action**: `action.yml` per design §5.1, `sign-bundle-hsm.mjs` per §3 and §5.2–§5.4, its test per
  §10.1. (M1–M8, T1–T3, T5, T7; R2–R5; acceptance criteria 1 and 3)
- [ ] 3. **The workflow**: `prepare-play-hsm.yml` per design §4. (M1, M2, T4; R1, R5, R7; acceptance criteria 2, 4
  and 8)
- [ ] 4. **Documentation**: `TECHNICAL.md` per design §6 and `TESTS.md` per §7. (M9, T6; R6; acceptance criteria 5, 6
  and 9)
- [ ] 5. **Local checks**: design §10.1–§10.3, acceptance criteria 1–11.
- [ ] 6. **The pull request**: push the branch and open the pull request into `main` with
  `gh api repos/keltauth/keltkey-android/pulls -f title=… -f body=… -f head=certificate-by-state -f base=main`; do
  not approve or merge it. Its body lists the maintainer's checks of design §12.
