---
inclusion: auto
name: keltkey-docs
description: Where KeltKey's documentation lives and what belongs in each file. Use when changing README.md, TECHNICAL.md, TESTS.md or ROADMAP.md, or when a feature or a device-test result needs documenting.
---

# Documentation files

| File | Reader | Contents |
|---|---|---|
| `README.md` | End users | What KeltKey is, how to install, set up and use it, how keys get lost, privacy in plain words. Must link to `TECHNICAL.md`; may link to `TESTS.md`. |
| `TECHNICAL.md` | Developers and maintainers | Building, dev and release builds, the security model, the detailed behaviour reference and screen graphs, translations, the spec index. Must link to `TESTS.md`. |
| `TESTS.md` | Maintainers | The maintainer-verified device checks: the summary per feature and the numbered check list with each check's result. |
| `ROADMAP.md` | Everyone | Planned features only, and what is deliberately not planned. |

- **The roadmap holds features, never test status.** No "implemented", "verified" or check numbers, no device-test links, no ✅/◩ markers. A finished feature leaves the roadmap; it is then described in `README.md` and `TECHNICAL.md`, and its checks are in `TESTS.md`.
- **Test results go to `TESTS.md`** and the feature's `device-test.md`, not to the README or the roadmap.
- **Test results never reference a workflow run.** State that the test ran at a date and time, with the result; no link to a run, and no run id (`run 51868581709`) or run number (`run #4`) either. The workflow name, the date and time, the branch or commit and the observed values (a certificate SHA-256, a `versionCode`) may stay. Links to pull requests, issues, commits and releases are not runs and are fine.
- **Keep the README user-friendly:** short sections, steps a user follows, no implementation detail. The full behaviour belongs in `TECHNICAL.md`'s *Behaviour reference*.
- A new feature with a spec folder gets a row in `TECHNICAL.md`'s *Specs* table.
- **Which build the README offers.** Until KeltKey is in an app store, `README.md` directs normal users to the dev build without logging (`‹application id›-nolog.apk`, CI artifact `keltkey-dev-nolog-apk`). It mentions the dev build with logging only for testers and bug reports. Once KeltKey is in an app store, `README.md` directs normal users only to the store version; the dev builds, with and without logging, are then for developers and testers only and are described in `TECHNICAL.md` and `FORKING.md`.
