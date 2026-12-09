# Tasks: dependency verification for the test apps

Related: [requirements](requirements.md) · [design](design.md) · [manual checks](device-test.md)

Agent artifacts go to `.agents/`, never into the spec folder. Earlier specs are not modified. Every `uses:` is pinned
to a full SHA; no `run:` contains `${{`.

- [ ] 1. **The test apps' files** — T1: the two metadata files, written by the extended
  `update-verification-metadata.sh`; each test app's settings check and strict mode; both test apps and the probe copy
  2 build strictly. (M1, T1; R1)
- [ ] 2. **`build-apk`** — T2 and §1: `build-system-change.sh`, the write mode's hand-over in `build-apk.yml`,
  `push-verification-metadata.sh` and the canary, with `build-system-change-test.sh`,
  `push-verification-metadata-test.sh` and `verification-canary-test.sh` covering the test apps. (M1, T2; R2)
- [ ] 3. **Documentation** — §2. (T3; R3)
- [ ] 4. **Checks** — 420 and 421 on GitHub before the merge; record the run URLs and outcomes in `device-test.md` and
  `TESTS.md`. 422 after the merge.
