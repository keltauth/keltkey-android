# Tasks: drop-run-base, the Play version from the run number alone

Related: [requirements](requirements.md) · [design](design.md)

Agent artifacts go to `.agents/`, never into the spec folder. No other spec changes. The coding agent changes no
GitHub setting or variable and starts no run; those are the maintainer's steps (design §8). If a point is not
decided by this spec, stop, report it to the maintainer and wait.

- [ ] 1. **The spec**: this folder's three files on the branch `drop-run-base`, approved by the maintainer before
  task 2.
- [ ] 2. **The version script**: `version.py` per design §2 and `version-test.py` per §3. (M1, T1, T2; R1;
  acceptance criterion 1)
- [ ] 3. **The workflow**: `prepare-play-hsm.yml` per design §4. (M1, T3; R1.2; acceptance criterion 7)
- [ ] 4. **Documentation**: `TECHNICAL.md`, `FORKING.md` and `.env.example` per design §5, and `TESTS.md` per §6.
  (M1, M4–M6, T4; R3, R4; acceptance criteria 2, 3 and 8)
- [ ] 5. **Local checks**: design §7, acceptance criteria 1–8.
- [ ] 6. **The pull request**: push the branch and open the pull request into `main`; do not approve or merge it. Its
  body lists the maintainer's steps of design §8.
