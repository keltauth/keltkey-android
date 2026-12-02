# Weekly updates of the pinned lists: manual checklist

Checks of the workflow `update-pinned-lists.yml` ([design](design.md)). They are `TESTS.md` checks **348–352**. None
needs a phone: they run on GitHub.

- **Before the merge, 348:** run by the implementer, once: a manual run (*Run workflow*, or
  `gh api repos/keltauth/keltkey-android/actions/workflows/update-pinned-lists.yml/dispatches -f ref=pinned-list-updates`)
  on this change's branch, `pinned-list-updates`. It relies on design §12 F2; if GitHub refuses the dispatch, stop and
  ask the maintainer. If it pushes, report the branch and the issue; do not open a pull request from the branch.
- **349–351:** run by the maintainer, on this change's branch or on `main`, since they open and merge a pull request
  from the update branch.
- **After the merge, 352:** the first scheduled run on `main`.

Checks 349–351 need an update: if 348 reports both lists as current, they wait for the next upstream change of either
list.

**Result:** 348 passed on 2026-12-02, on `main` after the merge; 349–352 not run yet.

## Before the merge

- [x] **348 — The first run.** Run the workflow on `pinned-list-updates`. **Expected:** the step *Test the scripts*
  prints the Python and `gh` versions (Python 3.8 or later, `gh` 2.48 or later) and passes, the run shows no
  annotation from that step, and the job summary holds nothing of the test's sample runs. Then either the job summary
  says that both lists are unchanged and nothing is pushed, or:
  - the branch `list-update/pinned-lists` has exactly one commit on top of `main`'s tip, by `github-actions[bot]`,
    that changes only `app/src/main/res/raw/privileged_apps.json` and/or `app/src/main/res/raw/public_suffix_list.dat`;
  - its subject is `CRITICAL: …`, `IMPORTANT: …` or unprefixed as design §5.3 requires for the entries its body lists;
  - an issue by `github-actions[bot]` with that subject as its title lists the same entries and links to opening the
    pull request; no pull request was created;
  - `main` and every other branch kept their tips, and the job summary names the branch and the issue.

  If a source answers with an error (F1), the run fails naming that list: stop and ask the maintainer. Record the run
  URL and the outcome. **Result:** passed on 2026-12-02. GitHub refused the dispatch on `pinned-list-updates` with
  HTTP 404, because the workflow was not on `main` yet (design §12 F2 does not hold), so the maintainer started the
  run on `main` after the merge: [run 46984641522](https://github.com/keltauth/keltkey-android/actions/runs/46984641522)
  (`workflow_dispatch` on `main`, success). *Test the scripts* printed Python 3.14.4 and `gh` 2.105.0 and passed. The
  run pushed `list-update/pinned-lists` at `3b5b07d`, one commit by `github-actions[bot]` on `main`'s tip that changes
  only `public_suffix_list.dat`, and opened
  [issue #21](https://github.com/keltauth/keltkey-android/issues/21) "IMPORTANT: Update the Public Suffix List" with
  15 added rules and the pull-request link; the browser list was unchanged and no pull request was created.

## The maintainer's checks (before or after the merge)

- [ ] **349 — An unchanged download.** Right after a run that pushed an update (348 or a later one), run the workflow
  again, before upstream changes either list. **Expected:** the summary says "list-update/pinned-lists already holds
  this update."; the branch's tip, the issue's title and body and its *updated* time are unchanged; there is no second
  issue. **Result:**
- [ ] **350 — The pull request from the issue.** Open the link in the issue. **Expected:** GitHub's compare page
  fills in the commit subject as the title and the commit body as the description. Open the pull request, but do not
  merge it yet. **Expected:** `build-apk` and `verification-metadata` run on it, `build` with the dev key, and pass;
  a failing `testDevDebugUnitTest` means the new list breaks a test of the app: record which. **Result:**
- [ ] **351 — A changed download while the branch waits.** With the pull request of 350 open, push a commit by hand to
  `list-update/pinned-lists` that changes a comment line of `public_suffix_list.dat`, then run the workflow.
  **Expected:** the branch is deleted and pushed anew: one commit on `main`'s tip, without the hand-made commit;
  GitHub closed the pull request of 350 (F5); the same issue has the current title and entries and says that the
  branch was recreated; there is no second issue. Then open a new pull request from the issue's link, with
  `Closes #‹issue›` in its description, and merge it once CI passes. **Expected:** the issue is closed and GitHub
  deleted the branch. **Result:**

## After the merge

- [ ] **352 — The scheduled run.** After the first Monday on which this change is on `main`, open the workflow's runs.
  **Expected:** a run with the event `schedule` on `main`, green, with an outcome as in 348 or 349. **Result:**
