# Tasks: CodeQL code scanning with the advanced setup

Related: [requirements](requirements.md) · [design](design.md) · [manual checks](device-test.md)

Agent artifacts go to `.agents/`, never into the spec folder. No earlier spec changes. No verification option, no
secret, no variable and no `APPLICATION_ID` in the workflow; every `uses:` pinned to a full SHA; no `run:` contains
`${{`. The build, `settings.gradle.kts`, the Kotlin, AGP and Gradle versions, `build-apk.yml` and `tests.yml` stay as
they are. When CodeQL cannot extract the Kotlin files, or a point is not decided by this spec, stop, report the exact
log lines or the open point to the maintainer and wait (M14, M15).

- [ ] 1. **The spec** — this folder's four files, on the branch `codeql-advanced`. (M10–M12; R5.1)
- [ ] 2. **The workflow** — `.github/workflows/codeql.yml` per design §2 and §3, with the comments shown there. (M1–M9,
  T1–T8; R1–R4)
- [ ] 3. **Local checks** — the checks of design §8.1: `actionlint`, the Python check of the parsed YAML (including
  its search for forbidden text; PyYAML installed under `.agents/tasks/codeql-advanced/pylib` as §8.1 says), the
  comparison of the setup steps with `build-apk.yml`. (acceptance criteria 1–3)
- [ ] 4. **Documentation** — `TECHNICAL.md` per design §6.1, `TESTS.md` per design §6.2. (M13, T9; R5.2–R5.4)
- [ ] 5. **The pull request** — commit, push the branch and open the pull request into `main` with `gh api
  repos/keltauth/keltkey-android/pulls`; do not merge. `git diff main --stat` lists only the files of R5.4.
  (acceptance criterion 9)
- [ ] 6. **Checks on GitHub before the merge** — run checks 385–388 on the pull request's runs (design §8.2).
  Record the run URLs, the job durations, the evidence of 386 and the alert counts of 388 in `device-test.md`
  and `TESTS.md`, and report them with the pull request's URL. Checks 389–391, with the Kotlin counts of 389, run
  after the merge. (acceptance criteria 4–7)
