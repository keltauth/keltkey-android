# Workflow scripts in per-workflow folders: manual checklist

Checks of the moved workflow scripts and the two new test jobs ([design](design.md)). They are `TESTS.md` checks
**371–375**. None needs a phone: they run on GitHub, before the merge, on this change's pull request (371–374) and as
one manual run on its branch (375). The implementer runs them and reads the logs through the API (`gh api …/actions/…`,
`gh run view --log`).

**Result:** not run yet.

## Before the merge

- [ ] **371 — The test workflow with the new tests.** The pull request's run of *tests*. **Expected:** `changes` logs
  one "changed: ‹path›" line per file of the pull request, among them the old paths and the new paths of the moved
  scripts and `.github/workflows/tests.yml`, then "sign-action=true", "sign-helper=true", "signing-proof=true" and
  "pinned-lists=true". The jobs `sign-action`, `sign-helper`, `signing-proof` and `pinned-lists` run and pass:
  `signing-proof` runs `.github/workflows/signing-certificates/check-signing-proof-test.py` and `unittest` reports
  "OK"; `pinned-lists` runs `.github/workflows/update-pinned-lists/update-pinned-lists-test.sh`, prints the Python and
  `gh` versions and "All tests of update-pinned-lists.sh and compare-pinned-lists.py passed.". `tests` prints one line
  per job, each `success`, and passes. **Result:**
- [ ] **372 — The build from the new paths.** The pull request's run of *build-apk*. **Expected:** `build` passes; its
  step *Verification canary* runs `.github/workflows/build-apk/verification-canary.sh` and passes, and *Check the
  configuration* runs `.github/workflows/build-apk/check-config.sh` and logs "Repository configuration complete.".
  `sign` passes and logs "Signing certificate SHA-256 (Play Console format):
  19:DB:C6:2D:88:8A:C7:A2:FE:DD:DF:D7:9B:5E:78:BC:89:79:03:E2:E6:C5:A8:4D:AB:2D:5D:44:7E:07:78:6A". **Result:**
- [ ] **373 — The verification metadata job.** The pull request's run of *verification-metadata*. **Expected:**
  *verification metadata* passes; its step *Test the metadata scripts* runs
  `.github/workflows/build-apk/verification-canary-test.sh` and logs "All tests of verification-canary.sh passed.".
  *push verification metadata* is skipped. **Result:**
- [ ] **374 — The proof check without its test.** The pull request's run of *signing-certificates*, which starts
  because the pull request changes `.github/workflows/signing-certificates.yml`. **Expected:** *proof of possession*
  has the checkout and *Check the proof of possession* and no test step; the check runs
  `.github/workflows/signing-certificates/check-signing-proof.py`, its summary says "No folder under
  app/signing-certificates changed.", and the job passes. **Result:**
- [ ] **375 — A manual run of update-pinned-lists.** One `workflow_dispatch` of *update-pinned-lists* on this change's
  branch. **Expected:** the job has the steps *Fetch the scripts* and *Update the pinned lists* and no test step;
  *Fetch the scripts* checks out only `update-pinned-lists.sh` and `compare-pinned-lists.py` from
  `.github/workflows/update-pinned-lists/`; the run passes. Its summary reports both lists, with one of the outcomes
  that spec `pinned-list-updates` specifies: both lists unchanged and nothing pushed, or `list-update/pinned-lists`
  pushed with one commit on `main`'s tip and the update issue opened or updated (as in check 348). Record which, with
  the branch's commit and the issue's link if there are any. **Result:**
