# Tasks: cloud-hsm-cleanup, the Cloud HSM key as the only Play upload key

Related: [requirements](requirements.md) · [design](design.md)

Agent artifacts go to `.agents/`, never into the spec folder. No other spec changes. Under `infra/`, only the
comment on line 1 of `infra/play-signing/outputs.tf` changes (design §3.4). The jobs, steps, permissions and pins of
`prepare-play-hsm.yml` stay as they are. The coding agent changes no GitHub or Play setting, variable or secret,
runs no `apply` and starts no run against the HSM; those are the maintainer's steps (design §6). When a fact of
design §11 does not hold, or a point is not decided by this spec, stop, report it to the maintainer and wait.

- [ ] 1. **The spec** — this folder's three files on the branch `cloud-hsm-cleanup`, approved by the maintainer
  before task 2.
- [ ] 2. **The keystore path** — `git rm` the nine files of design §3.1. (M1; R1.1; acceptance criterion 1)
- [ ] 3. **Test jobs** — `tests.yml` and `changes.sh` per design §3.2, and the local run of `changes.sh` of §9.1.
  (M1, T3; acceptance criterion 2)
- [ ] 4. **The version script** — `version.py` and `version-test.py` per design §4.2. (M5, T1; R4; acceptance
  criterion 5)
- [ ] 5. **The workflow, the action and the configuration's comment** — the comments and the message of design
  §4.1, the texts of §5 in the action and its test, the header comments of the bundle check, the comment of §3.4 in
  `outputs.tf`. (M3, M4, M9, M10, M11, T2; R2, R3.4, R5.2; acceptance criteria 3, 4 and 6)
- [ ] 6. **Documentation** — `TECHNICAL.md` per design §7.1, `FORKING.md` per §7.2, `.env.example` per §7.3,
  `TESTS.md` per §7.4 and §10. (M4–M9, T4, T5; R1.3, R3.3, R4.3, R5)
- [ ] 7. **Local checks** — acceptance criteria 3–14 and the static checks of design §9.2.
- [ ] 8. **The pull request** — push the branch and open the pull request into `main` with `gh api
  repos/keltauth/keltkey-android/pulls`; do not approve or merge it. Its body lists the maintainer's steps of design
  §6 in order (steps 2–3 recorded as done for upstream, step 1 shown by check 455) and checks 452–455. (R6; acceptance criterion 15)
- [ ] 9. **After the merge** — the maintainer's checks 454, 455 and then 452, with their results in `TESTS.md`.
