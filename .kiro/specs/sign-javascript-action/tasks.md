# Tasks: the signing jobs as a JavaScript action

Related: [requirements](requirements.md) · [design](design.md) · [manual checks](device-test.md)

Agent artifacts go to `.agents/`, never into the spec folder. Earlier specs are not modified. No npm package, no
`package.json`, no bundle; every import names a `node:` module, and only `sign.test.mjs` also imports `./sign.mjs`. No
`run:` contains `${{`; every `uses:` other than `$/.github/actions/sign` is pinned to a full SHA. No keystore,
password or token is written to the repository or the log; the test certificates are public certificates of
throwaway keys. `docs/scripts/sign-dev-apk.sh` and its test are not touched. Code comments, tests and documents
describe the action as it is and name no earlier version of it. The spec changes are committed before the code they
describe.

- [ ] 1. **Facts to verify first** — read design §10; F6 is checked in task 5, F9 locally before task 2 and again by
  check 363, F1–F4, F7 and F8 on the pull request and the manual run (task 9), F5 by check 365. Stop and ask the
  maintainer where §10 says so; when `keytool` is not on `PATH` in a signing job (F8), stop and report to the
  maintainer instead of adding a fallback. (T13)
- [ ] 2. **The module** — `.github/actions/sign/sign.mjs` per design §4.2–§4.10 and §5: the pure functions,
  `MissingToolError`, `call` on `promisify(execFile)`, `readList`, `checks`, `run()` with the module's only
  `try`/`catch`/`finally`, and the entry guard; `X509Certificate` for every certificate; no checks of the runner's
  variables and of `VARIANT`, `BUILD_TOOLS` and `TOKEN`; the keystore written with `flag: 'wx'`; the comments of §8.3.
  (M1–M3, M6, M7, M11–M14, T2–T8; R1.2–R1.7, R3, R4.2)
- [ ] 3. **`post.mjs` and `action.yml`** — `.github/actions/sign/post.mjs` per design §4.2 and §4.7, importing only
  `node:fs` and `node:path`; `action.yml` per §4.1. (M1, M6, T1, T2; R1.1, R4)
- [ ] 4. **The tests** — `.github/actions/sign/sign.test.mjs` with the cases of design §7.1 and §7.2 and the test
  certificates A–D of §7.1, made with `keytool` from throwaway keystores under `.agents/` that are deleted afterwards;
  `node --test .github/actions/sign/sign.test.mjs` passes locally with Node.js 22. (M8, T10; R5.1, R5.2; acceptance
  criterion 1)
- [ ] 5. **Differential check** — design §7.4, all three parts, under `.agents/`, not committed: every compared case
  equal, the reference case byte for byte the expected summary, the real-tool run signing; note which `awk` and
  locale ran (F6). Fix the module, not the expectations, on a difference in a compared case. (T11; R3; acceptance
  criterion 3)
- [x] 6. **`build-apk.yml`** — the signing jobs per design §3.1, including the comment of the step *Sign and check*;
  `actionlint` where available (a complaint about `$/` alone is expected, because the syntax is newer than the linter
  may be); the `grep` checks of acceptance criterion 4. (M4, M5, M11, T9; R2; acceptance criterion 4)
- [ ] 7. **Documentation** — `TECHNICAL.md` per design §8.1, together with ci-test-workflow design §7.1;
  `FORKING.md` and `README.md` unchanged. (M10, T12; R6.2, R6.4)
- [ ] 8. **Tests log and repository checks** — checks 363–366 in `TESTS.md` with ⬜ as design §8.2 gives them, and its
  *Summary* insertion; then acceptance criteria 2 and 7. No Gradle input changes, so the local Gradle gate is not
  needed; `build` runs it on the pull request. (R6.1, R6.3, R6.6; acceptance criteria 2, 7)
- [ ] 9. **Checks on GitHub before the merge** — on the pull request's run: checks 363 and 365 (F1–F5, F7–F9); then
  one `workflow_dispatch` of *build-apk* on this change's branch with *LOGGING* `off` for check 364. The REST API
  returns no job summary, so compare what it does return with the reference run: the job log lines of 363
  (`gh api repos/keltauth/keltkey-android/actions/jobs/‹job id›/logs`) and the annotations by `annotation_level` and
  `message` only
  (`gh api repos/keltauth/keltkey-android/check-runs/‹job id›/annotations --jq '.[] | {annotation_level, message}'`;
  for the reference `sign` job exactly one notice, "The release list is empty; release builds show the stub.").
  Byte equality of the summary text rests on task 5. Download the signed artifacts and verify them with
  `apksigner verify --print-certs` and `zipalign -c -P 16 -v 4`. Record the run URLs and outcomes in `device-test.md`
  and `TESTS.md`, with "summary not compared yet (maintainer)" in each *Result* until the maintainer has compared the
  summaries on the run pages with the expected summary. (acceptance criteria 5, 6)
- [ ] 10. **After the merge** — check 366 on the first Dependabot pull request.
