# Tasks: cloud-hsm-signing, the upload key in Google Cloud HSM

Related: [requirements](requirements.md) · [design](design.md)

Agent artifacts go to `.agents/`, never into the spec folder. No other spec changes. `prepare-play.yml`,
`.github/workflows/prepare-play/` and `.github/actions/sign-bundle/` stay byte for byte unchanged (M9). The only
`write` permission of `prepare-play-hsm.yml` is `id-token: write` in `sign`; every `uses:` is pinned to a full SHA,
apart from `$/.github/actions/sign-bundle-hsm`; no `run:` contains `${{`. The coding agent creates no Google Cloud
resource, runs no `apply`, starts no run against the HSM and changes no GitHub or Play setting; those are the
maintainer's checks (design §13). When a fact of design §14 does not hold, or a point is not decided by this spec,
stop, report it to the maintainer and wait.

- [ ] 1. **The spec** — this folder's three files on the branch `cloud-hsm-signing`, approved by the maintainer
  before task 2. (R10)
- [ ] 2. **The version script** — copy `version.py` and `version-test.py` to `.github/workflows/prepare-play-hsm/`
  and change them per design §5 and §12.1. (M22, M23, T2, T17; R4, acceptance criterion 2)
- [ ] 3. **The bundle check** — copy `check-bundle.sh` and `check-bundle-test.sh` to
  `.github/workflows/prepare-play-hsm/`, comments and usage line only. (T3; acceptance criterion 3)
- [ ] 4. **The action** — `.github/actions/sign-bundle-hsm/` per design §7, with the tests of §12.3, in variant A
  of design §4.2 (`auth`) unless the implementation chooses variant B; the pull request body names the variant and
  why. (M19, M20, M24–M26, M33, T4–T6, T16; R3.4–R3.8, R5; acceptance criterion 4)
- [ ] 5. **The workflow** — `.github/workflows/prepare-play-hsm.yml` per design §4, with comments citing this spec.
  (M8, M18, M21, M24, T1, T7, T11, T17; R2.5, R3, R4.6)
- [ ] 6. **The configuration** — `infra/play-signing/` per design §6, with the `import` blocks of §6.4, the lock file per §6.5 (from a filesystem
  mirror of the provider's GitHub release, checked against its `SHA256SUMS`), and `.gitignore` per §6.6. Run
  `tofu fmt -check -recursive` and `tofu validate` locally with OpenTofu 1.13.13 downloaded outside the repository,
  and `terraform fmt -check` and `terraform validate` with Terraform 1.10 or later (provider from
  `releases.hashicorp.com` in a filesystem mirror; Terraform's lock file change is not committed).
  (M10–M17, M29, M32, T8–T10; R1, R2, R6; acceptance criteria 6 and 12)
- [ ] 7. **Test jobs** — `tests.yml` and `changes.sh` per design §8. (M30, T13; acceptance criterion 9)
- [ ] 8. **Local checks** — acceptance criteria 1–8, 12 and 13 and the static checks of design §12.2 and §17.
- [ ] 9. **Documentation** — `TECHNICAL.md` per design §9.1, `FORKING.md` per §9.2, `TESTS.md` checks 442–452 per
  §9.3 and §13. (M7, M27, M28, T12, T14; R8, R9)
- [ ] 10. **Scope** — `git diff 9a02ed5 --stat` lists only the files of design §2. (acceptance criterion 10)
- [ ] 11. **The pull request** — push the branch and open the pull request into `main` with `gh api
  repos/keltauth/keltkey-android/pulls`; do not approve or merge it. Its body lists the maintainer's steps and
  checks 442–452 in the order of M31. (R10; acceptance criterion 9)
- [ ] 12. **After the merge** — the maintainer's checks 442–452 in the order of design §13, with their results in
  `TESTS.md`. (acceptance criterion 11)
