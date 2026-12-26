# Tasks: cleanup-runs keeps the build-apk runs that emulator-checks can use

Related: [requirements](requirements.md) · [design](design.md)

Agent artifacts go to `.agents/`, never into the spec folder. No other spec changes. The coding agent starts no run
of `cleanup-runs` or `emulator-checks` on GitHub; those are the maintainer's checks (design §12). If a point is not
decided by this spec, stop, report it to the maintainer and wait.

- [ ] 1. **The spec**: this folder's three files on the branch `cleanup-keeps-reference-build`, approved by the
  maintainer before task 2.
- [ ] 2. **The shared module**: `.github/scripts/reference_builds.py` per design §3 and its test per §8.1. (M2, M5,
  T1, T2; R4; acceptance criterion 1)
- [ ] 3. **emulator-checks**: `plan.py` per design §4.1 and §4.2, the comment of `emulator-checks.yml` per §4.3;
  `plan-test.py` and `report-test.py` unchanged and passing. (M2, M6; R4.3; acceptance criterion 2)
- [ ] 4. **cleanup-runs**: `cleanup-runs.yml` per design §5, `cleanup-runs.sh` per §6, its test per §8.2. (M1, M3,
  M4, M7, T1, T3, T4; R1–R3, R5; acceptance criteria 3 and 4)
- [ ] 5. **The test workflow**: `tests.yml` and `changes.sh` per design §7. (T5; R6.1; acceptance criterion 5)
- [ ] 6. **Documentation**: `TECHNICAL.md` per design §9.1 and `TESTS.md` per §9.2. (T6; R6.2, R6.3; acceptance
  criteria 9 and 10)
- [ ] 7. **Local checks**: acceptance criteria 1–12.
- [ ] 8. **The pull request**: push the branch and open the pull request into `main` with
  `gh api repos/keltauth/keltkey-android/pulls -f title=… -f body=… -f head=cleanup-keeps-reference-build -f base=main`;
  do not approve or merge it. Its body lists the maintainer's checks of design §12.
