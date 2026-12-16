# Tasks: the emulator's image from a cache, and download errors named

Related: [requirements](requirements.md) · [design](design.md) · [manual checks](device-test.md)

Agent artifacts go to `.agents/`, never into the spec folder. Earlier specs are not modified. Every `uses:` is pinned
to a full SHA; no `run:` contains `${{`. Dispatches use `build-apk` run 49594637770.

- [ ] 1. **Facts to verify** — design §3, with the runs of tasks 2 and 5. (T5)
- [ ] 2. **The cache** — T1–T3 in `emulator-checks.yml`, `cache-key.sh`, `fill-cache.sh`, `revisions.sh` and
  `boot.sh`; one run that fills the cache (G1 on both API levels), then check 427. (M1, M3–M5; R1)
- [ ] 3. **The adb retry** — T6 in `boot.sh`, checked with a stub `adb`; G6b on API 37 again for check 427. (M6; R4)
- [ ] 4. **Download errors** — T4; one dispatch with a temporary hook that makes a download fail proves the message;
  the hook is removed again. (M2; R2)
- [ ] 5. **Documentation and checks** — `TECHNICAL.md`; checks 427 and 428; record the run URLs and outcomes in
  `device-test.md` and `TESTS.md`. (R3)
