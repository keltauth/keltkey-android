# Tasks: a test workflow that runs each test when its files change

Related: [requirements](requirements.md) · [design](design.md) · [manual checks](device-test.md)

Agent artifacts go to `.agents/`, never into the spec folder. Earlier specs are not modified. No secret, no repository
variable and no third-party action in `tests.yml`; every `uses:` is pinned to a full SHA; no `run:` contains `${{`.
`docs/scripts/sign-dev-apk.sh`, its test and `.github/actions/sign/sign.test.mjs` are not changed by this spec. Code
comments, tests and documents describe the workflow as it is and name no earlier version of it.

- [ ] 1. **Facts to verify** — read design §8; F1–F5 on GitHub (tasks 6 and 7). Stop and ask the maintainer where §8
  says so. (T8)
- [x] 2. **`changes.sh`** — `.github/workflows/tests/changes.sh` as the listing of design §4.1, mode `755`, at most 20
  lines; `.github/workflows/tests/` holds no other file; the local check of design §6.1 passes, `shellcheck` where
  available. (M2, M3, M7, T1–T4; R2, R6.1; acceptance criteria 1, 6)
- [x] 3. **`tests.yml`** — `.github/workflows/tests.yml` as design §3, with its comments: `changes` with
  `contents: read` only, the checkout with `fetch-depth: 0`, and the one step that runs `changes.sh` with `BEFORE` and
  `AFTER` in `env`; `actionlint` where available; the result logic of `tests` checked locally per design §6.3. (M1,
  M4, M5, M7, T3–T6; R1, R2.2, R3, R4, R6.2; acceptance criteria 5, 6, 7)
- [x] 4. **`build-apk.yml`** — `build` per design §3: no step that runs `sign-dev-apk-test.sh` or `sign.test.mjs`, and
  no comment about one; nothing else changes; the `git grep` of acceptance criterion 7. (M6; R5; acceptance
  criterion 7)
- [x] 5. **Documentation** — `TECHNICAL.md` per design §7.1; `TESTS.md` per design §7.2. (T7; R7.2, R7.3)
- [ ] 6. **Checks on GitHub before the merge** — check 367 on this change's pull request; read the jobs and logs with
  `gh run list`, `gh run view` and `gh api …/actions/jobs/‹id›/logs`. Record the run URLs and outcomes in
  `device-test.md` and `TESTS.md`. (acceptance criterion 2)
- [ ] 7. **After the merge** — check 368 as one `workflow_dispatch` of `tests` on `main`, then checks 369 and 370.
  (acceptance criteria 3, 4)
