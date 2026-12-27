# Tasks: release-text-hashes, the SHA-256 values in the Play release text

Related: [requirements](requirements.md) · [design](design.md)

Agent artifacts go to `.agents/`, never into the spec folder. The coding agent starts no run of `prepare-play-hsm`;
checks 471 and 472 are the maintainer's.

- [x] 1. **The spec** — requirements and design, approved by the maintainer before task 2.
- [x] 2. **The release text** — `version.py` with the two placeholders and `version-test.py` (design §3, §8.1).
- [x] 3. **The action's output** — `certificate-sha256` in `action.yml` and `sign-bundle-hsm.mjs`, with its tests (design §4, §8.2).
- [x] 4. **The workflow** — the job output of `sign`; the checks, the replacement and the new row in `release-link` (design §5).
- [x] 5. **Documentation** — `TECHNICAL.md` and `TESTS.md` checks 471 and 472 (design §7).
- [x] 6. **Local checks** — the dry run of the step *Write the release link* (design §8.3) and the test suites.
- [ ] 7. **The pull request** — opened by the agent; the maintainer approves and merges it.
- [ ] 8. **After the merge** — the maintainer's checks 471 and 472, with their results in `TESTS.md`.
