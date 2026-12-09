# Tasks: two checkboxes for the manual build-apk run

Related: [requirements](requirements.md) · [design](design.md) · [manual checks](device-test.md)

Agent artifacts go to `.agents/`, never into the spec folder. Earlier specs are not modified. Every `uses:` is pinned
to a full SHA; no `run:` contains `${{`.

- [x] 1. **Facts to verify** — design §4, F1 and F2 locally, F3 on the pull request. Stop and ask the maintainer if one
  fails. (T6)
- [x] 2. **Folder** — `app/signing-certificates/app.keltkey.fakerelease/certificates.txt` with the header comment of
  the other lists and no certificate. (M3; R2.5)
- [x] 3. **`build-apk.yml` and `sign-fakerelease.sh`** — design §1 and §2; `actionlint` and `shellcheck` where
  available. (M1, M2, M4, T1–T4; R1, R2.1–R2.4)
- [x] 4. **Documentation** — design §3. (T5; R3)
- [x] 5. **Checks on GitHub** — checks 414 and 415 on this change's branch; record the run URLs and outcomes in
  `device-test.md` and `TESTS.md`.
