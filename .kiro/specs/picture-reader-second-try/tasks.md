# Tasks: the picture reader's second try

Related: [requirements](requirements.md) · [design](design.md)

Every Gradle command runs with the environment of [`keltkey-build-env.md`](../../steering/keltkey-build-env.md).
Agent artifacts go to `.agents/`, never into the spec folder. Earlier specs are not modified.

- [ ] 1. **`QrResults.takeFirstText`** — `QrResults.kt` per design §3.2 and its two tests in `QrResultsTest` per
  design §7 (M2, T2). (R1.5; acceptance criterion 3)
- [ ] 2. **The second try** — `decodeLuminance` and the KDocs in `QrImageReader.kt` per design §3.1, and the two new
  tests and the class KDoc in `QrImageReaderTest` per design §7 (M1, T1, T3). (R1.1–R1.4, R2.1; acceptance criteria
  1, 2)
- [ ] 3. **Documentation** — the *Specs* row in `TECHNICAL.md` and the comments and `job.info` text in `g5.py` per
  design §6; `plan-test.py` and `report-test.py` pass. (R2.4)
- [ ] 4. **Gate** — the three commands of design §7; no dependency, string or translation-key change. (R2.2, R2.3,
  R2.5; acceptance criteria 4, 5)
- [ ] 5. **Emulator checks** — an `emulator-checks` run of part G5 on API 34 and 37 on the change's branch; sub-checks
  154 and 156 of G5b pass on both, and the pull request links the run or says why it could not be made.
  (acceptance criterion 6)
