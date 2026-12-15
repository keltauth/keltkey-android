# Tasks: the test apps from build-apk

Related: [requirements](requirements.md) · [design](design.md) · [manual checks](device-test.md)

Agent artifacts go to `.agents/`, never into the spec folder. Earlier specs are not modified. Every `uses:` is pinned
to a full SHA; no `run:` contains `${{`.

- [ ] 1. **Facts to verify** — design §4, F1 and F2 locally, F3 on the pull request. Stop and ask the maintainer if
  one fails. (T5)
- [ ] 2. **The folder** — move `tools/test-apps/slot-occupier` to `tools/test-apps/slots` with `git mv`, and update
  every reference of design §3. (M3; R3)
- [ ] 3. **`build-apk.yml` and `build-test-apps.sh`** — design §1 and §2; `actionlint` and `shellcheck` where
  available. (M1, M2, M4, M5, T1–T3; R1, R2)
- [ ] 4. **Documentation** — design §3. (T4; R4)
- [ ] 5. **Checks on GitHub** — checks 423 and 424 on this change's branch; record the run URLs and outcomes in
  `device-test.md` and `TESTS.md`.
