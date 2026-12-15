# Tasks: the test apps from build-apk

Related: [requirements](requirements.md) · [design](design.md) · [manual checks](device-test.md)

Agent artifacts go to `.agents/`, never into the spec folder. Earlier specs are not modified. Every `uses:` is pinned
to a full SHA; no `run:` contains `${{`.

- [x] 1. **Facts to verify** — design §4, F1 and F2 locally. Stop and ask the maintainer if one fails. (T5)
- [x] 2. **`build-apk.yml` and `build-test-apps.sh`** — design §1 and §2; `actionlint` and `shellcheck` where
  available. (M1–M4, T1–T3; R1, R2)
- [x] 3. **Documentation** — design §3. (T4; R3)
- [ ] 4. **Checks on GitHub** — checks 423 and 424 on this change's branch; record the run URLs and outcomes in
  `device-test.md` and `TESTS.md`.
